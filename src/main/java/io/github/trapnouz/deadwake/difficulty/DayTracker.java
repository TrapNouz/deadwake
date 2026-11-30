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
	public static final String[] DAY_MESSAGES = {
		"The dead are slow. For now.",
		"They are getting restless.",
		"The hordes are growing.",
		"They can smell you.",
		"There is no safe place left.",
	};

	private static long lastDay = -1;
	/** The night strength zombies were last updated for (in steps of 1/20). */
	private static int lastNight = -1;
	private static long lastHour = -1;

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

	/** Today's difficulty numbers, smoothly between the tier days (see {@link Threat}). */
	public static DeadwakeConfig.Tier getTier(MinecraftServer server) {
		return Threat.tierAt(Threat.exactDay(server));
	}

	/** Radius around world spawn where zombies may not spawn today. */
	public static int getSafeZoneRadius(MinecraftServer server) {
		List<Integer> radii = DeadwakeConfig.get().spawnSafeZoneByDay;
		long day = getDay(server);
		return day - 1 < radii.size() ? radii.get((int) (day - 1)) : 0;
	}

	/** Dark in the overworld: from dusk to dawn. */
	/** How far into night it is: 0 in daylight, 1 at night, fading at dusk and dawn. */
	public static double nightStrength(MinecraftServer server) {
		return Threat.nightStrength(Threat.hour(server.overworld().getOverworldClockTime()));
	}

	public static void onServerTick(MinecraftServer server) {
		if (server.getTickCount() % 40 != 0) {
			return;
		}
		// The night boost fades in and out: keep every zombie up to date as it does, and their
		// day's stats each in-game hour (they grow a little all the time).
		int night = (int) Math.round(nightStrength(server) * 20);
		long hour = server.overworld().getOverworldClockTime() / 1000L;
		if (night != lastNight || (hour != lastHour && DeadwakeConfig.get().gradualDays)) {
			boolean first = lastNight == -1;
			lastNight = night;
			lastHour = hour;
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
		// The new day is announced by each player's HUD (see DayHud), which shows the flavour line.
	}

	public static void reset() {
		lastNight = -1;
		lastHour = -1;
		lastDay = -1;
	}
}
