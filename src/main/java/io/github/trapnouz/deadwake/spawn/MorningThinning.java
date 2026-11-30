package io.github.trapnouz.deadwake.spawn;

import io.github.trapnouz.deadwake.config.DeadwakeConfig;
import io.github.trapnouz.deadwake.difficulty.Threat;
import io.github.trapnouz.deadwake.zombie.ZombieTweaks;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.entity.EntityTypeTest;

import java.util.List;

/**
 * As morning comes (06:00 to 09:00), the night's stragglers drift off: a zombie far from every
 * player (40+ blocks), that nobody can see, that isn't hunting anyone and isn't part of a roaming
 * horde, may leave. By 09:00 most of them have (70% by default). Zombies near you or after you never
 * leave this way, so a morning is a chance to loot, not a free pass.
 */
public final class MorningThinning {
	private static final int CHECK_INTERVAL = 200;
	private static final double MIN_DISTANCE = 40.0;
	/** Checks between 06:00 and 09:00 (3000 ticks). */
	private static final int CHECKS = 3000 / CHECK_INTERVAL;

	private MorningThinning() {
	}

	public static void onLevelTick(ServerLevel level) {
		DeadwakeConfig config = DeadwakeConfig.get();
		if (level.dimension() != Level.OVERWORLD || level.getGameTime() % CHECK_INTERVAL != 50 || !config.morningThinning
			|| config.zomboidSpawning()) {
			return;
		}
		double hour = Threat.hour(level.getServer().overworld().getOverworldClockTime());
		if (hour < 6.0 || hour >= 9.0) {
			return;
		}
		thin(level, 1.0 - Math.pow(1.0 - config.morningThinningShare, 1.0 / CHECKS));
	}

	/** Each eligible zombie leaves with this chance. Returns how many left. */
	public static int thin(ServerLevel level, double chance) {
		List<ServerPlayer> players = level.players().stream().filter(p -> !p.isSpectator()).toList();
		int left = 0;
		for (Zombie zombie : level.getEntities(EntityTypeTest.forClass(Zombie.class), z -> eligible(z, players))) {
			if (zombie.getRandom().nextDouble() < chance) {
				zombie.discard();
				left++;
			}
		}
		return left;
	}

	public static boolean eligible(Zombie zombie, List<ServerPlayer> players) {
		if (!ZombieTweaks.isAffected(zombie) || !zombie.isAlive() || zombie.isPersistenceRequired() || zombie.getTarget() != null
			|| WanderingHordes.keepsTogether(zombie)) {
			return false;
		}
		for (ServerPlayer player : players) {
			if (player.distanceToSqr(zombie) < MIN_DISTANCE * MIN_DISTANCE || player.hasLineOfSight(zombie)) {
				return false;
			}
		}
		return true;
	}
}
