package io.github.trapnouz.deadwake.difficulty;

import io.github.trapnouz.deadwake.config.DeadwakeConfig;
import io.github.trapnouz.deadwake.zombie.ZombieTweaks;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

import java.util.List;

/**
 * Tracks the current in-game day (from the overworld clock) and the difficulty tier it maps to.
 */
public final class DayTracker {
	private static final String[] DAY_MESSAGES = {
		"The dead are slow. For now.",
		"They are getting restless.",
		"The hordes are growing.",
		"They can smell you.",
		"There is no safe place left.",
	};

	private static long lastDay = -1;
	private static int lastNight = -1;

	private DayTracker() {
	}

	/** Day number, starting at 1 on a new world. */
	public static long getDay(MinecraftServer server) {
		ServerLevel overworld = server.overworld();
		return overworld.getOverworldClockTime() / 24000L + 1L;
	}

	public static int getTierIndex(long day) {
		List<DeadwakeConfig.Tier> tiers = DeadwakeConfig.get().tiers;
		int index = 0;
		for (int i = 0; i < tiers.size(); i++) {
			if (day >= tiers.get(i).startDay) {
				index = i;
			}
		}
		return index;
	}

	public static DeadwakeConfig.Tier getTier(MinecraftServer server) {
		return DeadwakeConfig.get().tiers.get(getTierIndex(getDay(server)));
	}

	/** Radius around world spawn where zombies may not spawn today. */
	public static int getSafeZoneRadius(MinecraftServer server) {
		List<Integer> radii = DeadwakeConfig.get().spawnSafeZoneByDay;
		long day = getDay(server);
		return day - 1 < radii.size() ? radii.get((int) (day - 1)) : 0;
	}

	/** Dark in the overworld: from dusk to dawn. */
	public static boolean isNight(MinecraftServer server) {
		return server.overworld().isDarkOutside();
	}

	public static void onServerTick(MinecraftServer server) {
		if (server.getTickCount() % 40 != 0) {
			return;
		}
		int night = isNight(server) ? 1 : 0;
		if (night != lastNight) {
			boolean first = lastNight == -1;
			lastNight = night;
			if (!first) {
				ZombieTweaks.refreshAll(server);
			}
		}
		long day = getDay(server);
		if (day == lastDay) {
			return;
		}
		boolean firstCheck = lastDay == -1;
		int oldTier = firstCheck ? -1 : getTierIndex(lastDay);
		lastDay = day;
		int tier = getTierIndex(day);

		if (oldTier != tier) {
			ZombieTweaks.refreshAll(server);
		}
		if (firstCheck) {
			return;
		}
		String flavour = DAY_MESSAGES[Math.min(tier, DAY_MESSAGES.length - 1)];
		Component message = Component.literal("Day " + day + ". " + flavour)
			.withStyle(tier > oldTier ? ChatFormatting.DARK_RED : ChatFormatting.GRAY);
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			player.sendOverlayMessage(message);
		}
	}

	public static void reset() {
		lastNight = -1;
		lastDay = -1;
	}
}
