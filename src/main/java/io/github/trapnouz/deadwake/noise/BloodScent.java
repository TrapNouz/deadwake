package io.github.trapnouz.deadwake.noise;

import io.github.trapnouz.deadwake.config.DeadwakeConfig;
import io.github.trapnouz.deadwake.registry.ModEffects;
import io.github.trapnouz.deadwake.zombie.ZombieTweaks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * They smell your blood. A player who is bleeding (or badly hurt) leaves drops of blood on the
 * ground every couple of seconds. An idle zombie that comes within range of the trail follows it,
 * always on to the freshest drop near it, so it tracks you down step by step even where it never
 * saw or heard you. A bleeding trail stays fresh for 90 seconds, a hurt one for 30. A bandage stops
 * the bleeding, and with it the trail.
 */
public final class BloodScent {
	private static final int DROP_TICKS = 40;
	private static final int MAX_DROPS = 60;

	private record Drop(Vec3 pos, long at, long freshUntil) {
	}

	private static final Map<UUID, Deque<Drop>> TRAILS = new HashMap<>();

	private BloodScent() {
	}

	public static void onServerTick(MinecraftServer server) {
		DeadwakeConfig config = DeadwakeConfig.get();
		if (!config.bloodScent || server.getTickCount() % DROP_TICKS != 0) {
			return;
		}
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			if (!(player.level() instanceof ServerLevel level) || player.isSpectator() || player.isCreative() || !player.isAlive()) {
				continue;
			}
			long now = level.getGameTime();
			Deque<Drop> trail = TRAILS.computeIfAbsent(player.getUUID(), id -> new ArrayDeque<>());
			trail.removeIf(d -> d.freshUntil() < now);
			int fresh = bleeding(player) ? config.bloodScentBleedingTicks
				: player.getHealth() < player.getMaxHealth() * config.bloodScentHealth ? config.bloodScentHurtTicks : 0;
			if (fresh > 0 && player.onGround()) {
				Vec3 at = player.position();
				trail.addLast(new Drop(at, now, now + fresh));
				while (trail.size() > MAX_DROPS) {
					trail.removeFirst();
				}
				// The drops show: a few dark spots on the ground.
				level.sendParticles(new DustParticleOptions(0x6E0404, 1.1F), at.x, at.y + 0.05, at.z, 3, 0.15, 0.0, 0.15, 0.0);
			}
			follow(level, trail, now, config.bloodScentRange);
		}
	}

	/** Idle zombies near the trail head for the freshest drop within their reach. */
	private static void follow(ServerLevel level, Deque<Drop> trail, long now, double range) {
		if (trail.isEmpty()) {
			return;
		}
		Drop newest = trail.peekLast();
		AABB area = new AABB(newest.pos(), newest.pos()).inflate(range * 3);
		for (Drop d : trail) {
			area = area.minmax(new AABB(d.pos(), d.pos()).inflate(range));
		}
		List<Zombie> zombies = level.getEntitiesOfClass(Zombie.class, area,
			z -> ZombieTweaks.isAffected(z) && z.isAlive() && !z.isNoAi() && z.getTarget() == null);
		for (Zombie zombie : zombies) {
			Drop best = null;
			for (Drop d : trail) {
				if (d.pos().distanceToSqr(zombie.position()) <= range * range && (best == null || d.at() > best.at())) {
					best = d;
				}
			}
			if (best != null && best.pos().distanceToSqr(zombie.position()) > 2.0) {
				NoiseSystem.investigate(zombie, BlockPos.containing(best.pos()), now + 200);
			}
		}
	}

	private static boolean bleeding(ServerPlayer player) {
		return player.hasEffect(ModEffects.BLEEDING) || player.hasEffect(ModEffects.LACERATED) || player.hasEffect(ModEffects.BITTEN);
	}

	/** Test hook: how many fresh drops a player's trail has. */
	public static int trailLength(ServerPlayer player) {
		Deque<Drop> trail = TRAILS.get(player.getUUID());
		return trail == null ? 0 : trail.size();
	}

	public static void clear() {
		TRAILS.clear();
	}
}
