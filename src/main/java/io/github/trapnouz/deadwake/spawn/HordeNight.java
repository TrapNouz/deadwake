package io.github.trapnouz.deadwake.spawn;

import io.github.trapnouz.deadwake.Deadwake;
import io.github.trapnouz.deadwake.config.DeadwakeConfig;
import io.github.trapnouz.deadwake.difficulty.DayTracker;
import io.github.trapnouz.deadwake.difficulty.Threat;
import io.github.trapnouz.deadwake.registry.ModSounds;
import io.github.trapnouz.deadwake.zombie.ZombieTweaks;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Horde night. Every few days (7 by default) the dead come for every player from 22:00 to 04:00.
 * It works like a siege rather than one big spawn: a number of them are kept coming at each player
 * at once (10 on the first horde night, more each time), refilled in waves as they fall, until the
 * night's total is used up (30 on the first, 15 more each time). They know where you are. From
 * 18:00 that day you are warned, and you can't sleep the night away.
 */
public final class HordeNight {
	/** Tag on zombies spawned by a horde night. */
	public static final String TAG = "deadwake_horde_night";
	public static final int START_HOUR = 22;
	public static final int END_HOUR = 4;
	public static final int WARN_HOUR = 18;
	private static final int WAVE_TICKS = 80;

	private static long activeDay = -1;
	private static int left;
	private static long warnedDay = -1;
	private static final Map<UUID, Long> LAST_WAVE = new HashMap<>();

	private HordeNight() {
	}

	public static boolean isHordeDay(long day) {
		int every = DeadwakeConfig.get().hordeNightEvery;
		return every > 0 && day > 0 && day % every == 0;
	}

	/** Which horde night this is (1 for the first). */
	public static int number(long day) {
		int every = DeadwakeConfig.get().hordeNightEvery;
		return every > 0 ? (int) (day / every) : 0;
	}

	/** Days until the next horde night (0 on the day of one), or -1 if they're off. */
	public static int daysUntil(long day) {
		int every = DeadwakeConfig.get().hordeNightEvery;
		if (every <= 0) {
			return -1;
		}
		return (int) Math.floorMod(-day, (long) every);
	}

	/** From 22:00 to 04:00 on a horde day (a day runs from 06:00 to 06:00). */
	public static boolean isActive(MinecraftServer server) {
		long clock = server.overworld().getOverworldClockTime();
		double hour = Threat.hour(clock);
		return isHordeDay(clock / 24000L + 1L) && (hour >= START_HOUR || hour < END_HOUR);
	}

	/** You can't sleep from 18:00 on a horde day until it's over. */
	public static boolean forbidsSleep(MinecraftServer server) {
		long clock = server.overworld().getOverworldClockTime();
		double hour = Threat.hour(clock);
		return isHordeDay(clock / 24000L + 1L) && (hour >= WARN_HOUR || hour < END_HOUR);
	}

	/** How many the night still has to send (while it's on), else -1. */
	public static int left(MinecraftServer server) {
		return activeDay >= 0 && isActive(server) ? left : -1;
	}

	public static int aliveCap(int number) {
		DeadwakeConfig c = DeadwakeConfig.get();
		return Math.min(c.hordeNightMaxAlive, c.hordeNightAlive + c.hordeNightAliveGrowth * Math.max(0, number - 1));
	}

	public static int total(int number) {
		DeadwakeConfig c = DeadwakeConfig.get();
		return Math.min(c.hordeNightMaxTotal, c.hordeNightTotal + c.hordeNightTotalGrowth * Math.max(0, number - 1));
	}

	public static Player.BedSleepingProblem sleepProblem(Player player) {
		if (player.level().getServer() != null && forbidsSleep(player.level().getServer())) {
			return new Player.BedSleepingProblem(Component.literal("You can't sleep tonight: the horde is coming.").withStyle(ChatFormatting.DARK_RED));
		}
		return null;
	}

	public static void onLevelTick(ServerLevel level) {
		if (level.dimension() != Level.OVERWORLD || level.getGameTime() % 20 != 0) {
			return;
		}
		MinecraftServer server = level.getServer();
		long clock = server.overworld().getOverworldClockTime();
		long day = clock / 24000L + 1L;
		double hour = Threat.hour(clock);
		if (isHordeDay(day) && hour >= WARN_HOUR && hour < START_HOUR && warnedDay != day) {
			warnedDay = day;
			for (ServerPlayer player : level.players()) {
				player.sendOverlayMessage(Component.literal("Horde night. They come at 22:00. Get ready.").withStyle(ChatFormatting.DARK_RED));
			}
		}
		boolean active = isActive(server) && level.getDifficulty() != Difficulty.PEACEFUL && level.getGameRules().get(GameRules.SPAWN_MOBS);
		if (!active) {
			if (activeDay >= 0) {
				end(level);
			}
			return;
		}
		if (activeDay != day) {
			start(level, day);
		}
		if (left <= 0) {
			return;
		}
		int cap = aliveCap(number(day));
		long now = level.getGameTime();
		for (ServerPlayer player : List.copyOf(level.players())) {
			if (player.isSpectator() || player.isCreative() || left <= 0) {
				continue;
			}
			Long last = LAST_WAVE.get(player.getUUID());
			if (last != null && now - last < WAVE_TICKS && now >= last) {
				continue;
			}
			int alive = level.getEntitiesOfClass(Zombie.class, player.getBoundingBox().inflate(96),
				z -> z.isAlive() && z.entityTags().contains(TAG)).size();
			if (alive >= cap) {
				continue;
			}
			int size = Math.min(Math.min(cap - alive, left), Mth.nextInt(level.getRandom(), 2, 4));
			BlockPos center = ZombieSpawner.findSpawnPos(level, player, 36, 56, true);
			if (center == null) {
				continue;
			}
			List<Zombie> wave = ZombieSpawner.spawnGroup(level, center, size, true, 30);
			for (Zombie zombie : wave) {
				zombie.addTag(TAG);
				ZombieTweaks.makeHordeMember(zombie);
				zombie.setTarget(player);
			}
			left -= wave.size();
			LAST_WAVE.put(player.getUUID(), now);
		}
	}

	private static void start(ServerLevel level, long day) {
		activeDay = day;
		int number = number(day);
		left = total(number) * Math.max(1, (int) level.players().stream().filter(p -> !p.isSpectator()).count());
		LAST_WAVE.clear();
		Deadwake.LOGGER.info("Horde night {} on day {}: {} zombies, up to {} at once", number, day, left, aliveCap(number));
		for (ServerPlayer player : level.players()) {
			// From the third horde night, a breacher may lead it.
			if (number >= 3 && !player.isSpectator() && !player.isCreative() && level.getRandom().nextFloat() < 0.5F) {
				var breacher = BreacherSpawner.spawnNear(level, player, true);
				if (breacher != null) {
					breacher.addTag(TAG);
				}
			}
			player.sendOverlayMessage(Component.literal("HORDE NIGHT. Survive until 04:00.").withStyle(ChatFormatting.DARK_RED, ChatFormatting.BOLD));
			Vec3 at = player.getEyePosition().add(player.getLookAngle().scale(-10));
			player.connection.send(new ClientboundSoundPacket(ModSounds.HORDE_DISTANT, SoundSource.HOSTILE, at.x, at.y, at.z, 1.5F, 0.85F,
				player.getRandom().nextLong()));
		}
	}

	private static void end(ServerLevel level) {
		Deadwake.LOGGER.info("Horde night on day {} is over", activeDay);
		activeDay = -1;
		left = 0;
		for (ServerPlayer player : level.players()) {
			player.sendOverlayMessage(Component.literal("The horde is spent. For now.").withStyle(ChatFormatting.GRAY));
		}
	}

	public static void reset() {
		activeDay = -1;
		left = 0;
		warnedDay = -1;
		LAST_WAVE.clear();
	}

	/** Test hook: how many horde night zombies are near a player. */
	public static int aliveNear(ServerPlayer player) {
		return player.level().getEntitiesOfClass(Zombie.class, new AABB(player.blockPosition()).inflate(96),
			z -> z.isAlive() && z.entityTags().contains(TAG)).size();
	}
}
