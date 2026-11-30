package io.github.trapnouz.deadwake.difficulty;

import io.github.trapnouz.deadwake.config.DeadwakeConfig;
import net.minecraft.server.MinecraftServer;

import java.util.List;

/**
 * How dangerous it is right now, from the clock. Two layers:
 * <ul>
 * <li>the days: the tier table's numbers are anchors on their start days, and in between every
 * stat grows smoothly with the exact time (so day 2.5 is halfway from day 2 to day 3);</li>
 * <li>the time of day: a daily rhythm sets what share of that day's night limit may be around you,
 * quiet in the morning and building through the afternoon to the full amount at night, and the night
 * boost fades in at dusk and out at dawn.</li>
 * </ul>
 * Times are in-game: a day runs 06:00 to 06:00 (24000 ticks, 1000 an hour).
 */
public final class Threat {
	/** The hours the daily rhythm's eight values belong to. */
	public static final int[] RHYTHM_HOURS = {6, 9, 12, 15, 18, 21, 0, 3};

	private Threat() {
	}

	/** The day as a number with its fraction: 1.0 when a world starts, 1.5 at 18:00 on day 1. */
	public static double exactDay(long clockTime) {
		return clockTime / 24000.0 + 1.0;
	}

	public static double exactDay(MinecraftServer server) {
		return exactDay(server.overworld().getOverworldClockTime());
	}

	/** The in-game hour, 0..24 (06:00 is the start of a day). */
	public static double hour(long clockTime) {
		return ((clockTime % 24000L) / 1000.0 + 6.0) % 24.0;
	}

	/**
	 * The difficulty numbers at an exact day: the tier table, smoothly in between its days. Night
	 * hordes still only start on the first tier that has them; from there they grow smoothly too.
	 */
	public static DeadwakeConfig.Tier tierAt(double day) {
		List<DeadwakeConfig.Tier> tiers = DeadwakeConfig.get().tiers;
		int index = DayTracker.getTierIndex((long) Math.floor(day));
		DeadwakeConfig.Tier a = tiers.get(index);
		if (!DeadwakeConfig.get().gradualDays || index + 1 >= tiers.size()) {
			return a;
		}
		DeadwakeConfig.Tier b = tiers.get(index + 1);
		double t = Math.clamp((day - a.startDay) / Math.max(1.0, b.startDay - a.startDay), 0.0, 1.0);
		boolean hordes = a.hordeChance > 0;
		return new DeadwakeConfig.Tier(a.startDay,
			lerp(a.speed, b.speed, t),
			lerp(a.health, b.health, t),
			lerp(a.damage, b.damage, t),
			(int) Math.round(lerp(a.capPerPlayer, b.capPerPlayer, t)),
			(int) Math.round(lerp(a.groupMin, b.groupMin, t)),
			(int) Math.round(lerp(a.groupMax, b.groupMax, t)),
			lerp(a.biteChance, b.biteChance, t),
			lerp(a.reinforcementScale, b.reinforcementScale, t),
			hordes ? lerp(a.hordeChance, b.hordeChance, t) : 0.0,
			hordes ? (int) Math.round(lerp(a.hordeMin, b.hordeMin, t)) : a.hordeMin,
			hordes ? (int) Math.round(lerp(a.hordeMax, b.hordeMax, t)) : a.hordeMax);
	}

	/** That day's night limit (most zombies around a player at night), unrounded. */
	public static double nightLimit(double day) {
		List<DeadwakeConfig.Tier> tiers = DeadwakeConfig.get().tiers;
		int index = DayTracker.getTierIndex((long) Math.floor(day));
		DeadwakeConfig.Tier a = tiers.get(index);
		if (!DeadwakeConfig.get().gradualDays || index + 1 >= tiers.size()) {
			return a.capPerPlayer;
		}
		DeadwakeConfig.Tier b = tiers.get(index + 1);
		double t = Math.clamp((day - a.startDay) / Math.max(1.0, b.startDay - a.startDay), 0.0, 1.0);
		return lerp(a.capPerPlayer, b.capPerPlayer, t);
	}

	/** The daily rhythm at an hour: share of the night limit, sliding between the 3-hour marks. */
	public static double share(double hour) {
		List<Double> rhythm = DeadwakeConfig.get().dailyRhythm;
		// Hours since 06:00, 0..24, so the marks are 0, 3, 6 ... 21.
		double since = (hour - 6.0 + 24.0) % 24.0;
		int i = (int) Math.floor(since / 3.0) % 8;
		double t = (since - i * 3.0) / 3.0;
		return lerp(rhythm.get(i), rhythm.get((i + 1) % 8), t);
	}

	/** 0 in daylight, 1 at night: fades in from 18:00 to 21:00 and out from 06:00 to 09:00. */
	public static double nightStrength(double hour) {
		if (hour >= 9.0 && hour < 18.0) {
			return 0.0;
		}
		if (hour >= 18.0 && hour < 21.0) {
			return smooth((hour - 18.0) / 3.0);
		}
		if (hour >= 6.0 && hour < 9.0) {
			return smooth(1.0 - (hour - 6.0) / 3.0);
		}
		return 1.0;
	}

	/** The most zombies that may be around a player now, before any raise from noise. */
	public static double limit(long clockTime) {
		return nightLimit(exactDay(clockTime)) * share(hour(clockTime));
	}

	/** Seconds between new groups: every 5 s at night, every 10 s by day, sliding between. */
	public static int spawnInterval(double hour) {
		int night = DeadwakeConfig.get().spawnIntervalTicks;
		return (int) Math.round(lerp(night * 2.0, night, nightStrength(hour)));
	}

	private static double lerp(double a, double b, double t) {
		return a + (b - a) * t;
	}

	private static double smooth(double t) {
		return t * t * (3 - 2 * t);
	}
}
