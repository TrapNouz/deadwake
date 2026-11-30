package io.github.trapnouz.deadwake.noise;

import io.github.trapnouz.deadwake.config.DeadwakeConfig;
import io.github.trapnouz.deadwake.zombie.ZombieTweaks;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Noise draws zombies. Sprinting, breaking blocks, fighting, slamming doors and zombies pounding
 * on a door all make noise; idle zombies within earshot walk over to investigate. Sneaking halves
 * the noise you make.
 */
public final class NoiseSystem {
	/** How long a zombie keeps heading for a noise it heard (ticks). */
	private static final int INVESTIGATE_TICKS = 600;
	/** Most zombies one noise can alert (keeps big hordes cheap). */
	private static final int MAX_ALERTED = 48;

	private static final Map<Mob, Investigation> INVESTIGATIONS = new WeakHashMap<>();

	public record Investigation(BlockPos pos, long expiresAt) {
	}

	private NoiseSystem() {
	}

	/** Alerts idle zombies within {@code radius} of {@code pos}. */
	public static void makeNoise(ServerLevel level, Vec3 pos, double radius) {
		if (!DeadwakeConfig.get().noiseEnabled || radius <= 0.0) {
			return;
		}
		List<Zombie> zombies = level.getEntitiesOfClass(Zombie.class, new AABB(pos, pos).inflate(radius),
			z -> ZombieTweaks.isAffected(z) && z.isAlive() && !z.isNoAi() && z.getTarget() == null
				&& z.distanceToSqr(pos) <= radius * radius);
		BlockPos target = BlockPos.containing(pos);
		long expires = level.getGameTime() + INVESTIGATE_TICKS;
		int count = 0;
		for (Zombie zombie : zombies) {
			if (count++ >= MAX_ALERTED) {
				break;
			}
			INVESTIGATIONS.put(zombie, new Investigation(target, expires));
		}
	}

	/** Sends one zombie to look at a spot (used by the blood scent trails). */
	public static void investigate(Mob mob, BlockPos pos, long expiresAt) {
		INVESTIGATIONS.put(mob, new Investigation(pos, expiresAt));
	}

	/** Noise made by a player: halved while sneaking, none in spectator mode. */
	public static void playerNoise(Player player, double radius) {
		if (!(player.level() instanceof ServerLevel level) || player.isSpectator()) {
			return;
		}
		makeNoise(level, player.position(), player.isShiftKeyDown() ? radius * 0.5 : radius);
	}

	// ---------------------------------------------------------------- alarm

	/** How stirred up the area round each player is, 0..1, and when it was last set. */
	private record Alarm(double value, long at) {
	}

	private static final Map<java.util.UUID, Alarm> ALARMS = new java.util.HashMap<>();
	/** The alarm fades from full to nothing over an in-game hour. */
	private static final double ALARM_DECAY_PER_TICK = 1.0 / 1000.0;

	/**
	 * A loud noise: alerts zombies within {@code radius}, and stirs up the area round every player who
	 * heard it, raising how many zombies may gather there for a while.
	 */
	public static void loudNoise(ServerLevel level, Vec3 pos, double radius, double alarm) {
		makeNoise(level, pos, radius);
		for (ServerPlayer player : level.players()) {
			if (!player.isSpectator() && player.distanceToSqr(pos) <= radius * radius) {
				raiseAlarm(player, alarm);
			}
		}
	}

	public static void raiseAlarm(ServerPlayer player, double amount) {
		long now = player.level().getGameTime();
		double value = Math.min(1.0, alarm(player) + amount);
		ALARMS.put(player.getUUID(), new Alarm(value, now));
	}

	/** How stirred up the area round a player is now, 0..1. */
	public static double alarm(ServerPlayer player) {
		Alarm alarm = ALARMS.get(player.getUUID());
		if (alarm == null) {
			return 0.0;
		}
		long elapsed = Math.max(0, player.level().getGameTime() - alarm.at());
		return Math.max(0.0, alarm.value() - elapsed * ALARM_DECAY_PER_TICK);
	}

	public static @Nullable Investigation getInvestigation(Mob mob) {
		Investigation investigation = INVESTIGATIONS.get(mob);
		if (investigation != null && investigation.expiresAt() < mob.level().getGameTime()) {
			INVESTIGATIONS.remove(mob);
			return null;
		}
		return investigation;
	}

	public static void clearInvestigation(Mob mob) {
		INVESTIGATIONS.remove(mob);
	}

	// ---------------------------------------------------------------- noise sources

	/** Sprinting players make noise every second. */
	public static void onServerTick(MinecraftServer server) {
		if (server.getTickCount() % 20 != 0) {
			return;
		}
		double radius = DeadwakeConfig.get().sprintNoiseRadius;
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			if (player.isAlive() && player.isSprinting() && !player.isShiftKeyDown()) {
				playerNoise(player, radius);
			}
		}
	}

	public static void onBlockBroken(Level level, Player player) {
		if (!level.isClientSide()) {
			playerNoise(player, DeadwakeConfig.get().blockBreakNoiseRadius);
		}
	}

	public static InteractionResult onAttack(Player player, Level level) {
		if (!level.isClientSide()) {
			playerNoise(player, DeadwakeConfig.get().combatNoiseRadius);
		}
		return InteractionResult.PASS;
	}

	public static InteractionResult onUseBlock(Player player, Level level, BlockState state) {
		if (!level.isClientSide()
			&& (state.getBlock() instanceof DoorBlock || state.getBlock() instanceof TrapDoorBlock || state.getBlock() instanceof FenceGateBlock)) {
			playerNoise(player, DeadwakeConfig.get().doorNoiseRadius);
		}
		return InteractionResult.PASS;
	}

	public static void clear() {
		INVESTIGATIONS.clear();
		ALARMS.clear();
	}
}
