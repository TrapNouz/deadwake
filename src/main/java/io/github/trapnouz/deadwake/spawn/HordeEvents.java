package io.github.trapnouz.deadwake.spawn;

import io.github.trapnouz.deadwake.Deadwake;
import io.github.trapnouz.deadwake.config.DeadwakeConfig;
import io.github.trapnouz.deadwake.difficulty.DayTracker;
import io.github.trapnouz.deadwake.zombie.ZombieTweaks;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.gamerules.GameRules;

import java.util.List;

/**
 * Night hordes: when night falls, each player has a tier-based chance of a large group spawning
 * at a distance and hunting them down. These are the groups big enough to break doors.
 */
public final class HordeEvents {
	private static boolean wasDark = false;
	private static boolean initialized = false;

	private HordeEvents() {
	}

	public static void onLevelTick(ServerLevel level) {
		if (level.dimension() != Level.OVERWORLD || level.getGameTime() % 20 != 0) {
			return;
		}
		boolean dark = level.isDarkOutside();
		boolean nightFell = initialized && dark && !wasDark;
		wasDark = dark;
		initialized = true;
		if (!nightFell || !DeadwakeConfig.get().nightHordes || DeadwakeConfig.get().zomboidSpawning()
			|| (DeadwakeConfig.get().gradualSpawning() && ZombieSpawner.ramp(level.getServer().overworld().getOverworldClockTime()) < 1.0) || level.getDifficulty() == Difficulty.PEACEFUL
			|| !level.getGameRules().get(GameRules.SPAWN_MOBS)) {
			return;
		}
		// On a horde night, the horde night is the horde.
		if (HordeNight.isHordeDay(DayTracker.getDay(level.getServer()))) {
			return;
		}
		DeadwakeConfig.Tier tier = DayTracker.getTier(level.getServer());
		for (ServerPlayer player : List.copyOf(level.players())) {
			if (!player.isSpectator() && !player.isCreative() && level.getRandom().nextDouble() < tier.hordeChance) {
				spawnHorde(level, player, Mth.nextInt(level.getRandom(), tier.hordeMin, Math.max(tier.hordeMin, tier.hordeMax)), false);
			}
		}
	}

	/** Spawns a horde that targets the player. Returns how many zombies spawned. */
	public static int spawnHorde(ServerLevel level, ServerPlayer player, int size, boolean close) {
		DeadwakeConfig config = DeadwakeConfig.get();
		int min = close ? 16 : config.hordeMinDistance;
		int max = close ? 24 : config.hordeMaxDistance;
		BlockPos center = ZombieSpawner.findSpawnPos(level, player, min, max, false);
		if (center == null) {
			return 0;
		}
		List<Zombie> horde = ZombieSpawner.spawnGroup(level, center, size, true, min);
		for (Zombie zombie : horde) {
			ZombieTweaks.makeHordeMember(zombie);
			if (!player.isCreative()) {
				zombie.setTarget(player);
			}
		}
		if (!horde.isEmpty()) {
			Deadwake.LOGGER.info("Horde of {} spawned near {}", horde.size(), player.getName().getString());
			player.sendOverlayMessage(Component.literal("You hear a lot of them moving out there...").withStyle(ChatFormatting.DARK_RED));
		}
		return horde.size();
	}

	public static void reset() {
		initialized = false;
		wasDark = false;
	}
}
