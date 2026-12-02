package io.github.trapnouz.deadwake.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import io.github.trapnouz.deadwake.Deadwake;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.resources.Identifier;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * All tunable numbers for the mod. Loaded from {@code config/deadwake.json};
 * missing fields keep their defaults and the file is rewritten with every field present.
 */
public class DeadwakeConfig {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static DeadwakeConfig instance = new DeadwakeConfig();

	public static DeadwakeConfig get() {
		return instance;
	}

	// --- Zombies ---
	/** If false, zombies never burn in sunlight. */
	public boolean zombiesBurnInDaylight = false;

	// --- Spawning ---
	/**
	 * How zombies come into the world. "gradual" (default): none at first, then they arrive around each
	 * player hour by hour, more as the days pass and at night, out of sight. "zomboid": like Project
	 * Zomboid, the world is already full of them, more in towns, and they stay where they are.
	 * "around_player": the older spawner, which keeps a set number around each player from the start.
	 */
	public String spawnMode = "gradual";

	// --- The abandoned bunker: new worlds start in one, a safe zone with no zombies ---
	public boolean bunkerSpawn = true;
	/** No zombie is placed within this many blocks of the bunker. */
	public int bunkerSafeRadius = 40;

	// --- Gradual spawning ---
	/** In-game hours (from the first morning) until zombies arrive at full strength: 48 = two days. */
	public int gradualRampHours = 48;
	/** How strong the dead are from the start, as a share of full strength (0.35: day 1 is dangerous but survivable). */
	public double gradualStartShare = 0.35;
	/** In-game hours of quiet at the very start (1 = 50 real seconds to look round the bunker). */
	public int gradualGraceHours = 1;
	/** At dusk on day 1, a horde roams somewhere 60 to 110 blocks from each player: it doesn't know where you are. */
	public boolean firstNightHorde = true;
	public int firstNightHordeMin = 6;
	public int firstNightHordeMax = 9;
	/**
	 * Realistic: only the dead that could plausibly exist (walkers, crawlers and the freshly turned runners).
	 * No sburgs, rotcaps or breachers, whatever their own chances say.
	 */
	public boolean realistic = false;
	/** At full strength, by day, about this many new zombies arrive near each player every in-game hour. */
	public double gradualPerHour = 8.0;
	/** At night this many times more arrive (1.0 = twice as many). */
	public double gradualNightBoost = 1.0;
	/** The most that arrive together. */
	public int gradualMaxGroup = 2;
	public boolean replaceVanillaZombieSpawns = true;

	// --- Zomboid spawning: zombies per chunk (16x16 blocks) on day 1, on average ---
	public double townDensity = 2.4;
	public double buildingDensity = 1.2;
	public double openDensity = 0.35;
	public double forestDensity = 0.15;
	public double mountainDensity = 0.1;
	/** Chance a chunk also has a group of 2 to 4 down in its caves. */
	public double caveGroupChance = 0.2;
	/** Zombies are never placed closer than this to a player. */
	public int populationMinDistance = 28;
	/** Within this radius of the world spawn, the population is a quarter as dense. */
	public int populationQuietSpawnRadius = 40;
	/** The population grows from 1x on day 1 to this on populationPeakDay, for new places and respawns. */
	public double populationPeak = 1.5;
	public int populationPeakDay = 28;
	/** Every respawnHours in-game hours, regions nobody has been near for respawnUnseenHours get back this share of their first population. 0 hours turns respawn off. */
	public int respawnHours = 72;
	public int respawnUnseenHours = 16;
	public double respawnShare = 0.1;

	// --- The helicopter: once, between two days, it circles over a player and draws every zombie around ---
	public boolean helicopterEvent = true;
	public int helicopterFirstDay = 6;
	public int helicopterLastDay = 9;
	/** How long it circles (ticks; 3600 = 3 minutes). */
	public int helicopterDurationTicks = 3600;
	/** Zombies hear it from this far. */
	public double helicopterNoiseRadius = 150.0;
	/** How often (ticks) the custom spawner runs for each player. */
	public int spawnIntervalTicks = 100;
	/** Radius (blocks) around a player used to count nearby zombies against the cap. */
	public int capCheckRadius = 64;
	public int minSpawnDistance = 20;
	public int maxSpawnDistance = 56;
	/** Spawn safe-zone radius around world spawn, indexed by day (day 1 = first entry). Days past the end use 0. */
	public List<Integer> spawnSafeZoneByDay = new ArrayList<>(List.of(32, 16));

	// --- Caves: underground means no sky above and at least caveDepth blocks below the surface ---
	public int caveDepth = 8;
	public int caveMinSpawnDistance = 16;
	public int caveMaxSpawnDistance = 40;
	/** Zombies deep underground are faster, hit harder and take more killing. */
	/** How much faster zombies really move underground (2.0 = twice the walking speed, not twice the stat). */
	public double caveSpeedMultiplier = 2.0;
	public double caveDamageMultiplier = 2.0;
	public double caveHealthMultiplier = 1.5;

	// --- Injuries: blood, head kills take the head off, hard arm hits can sever the arm ---
	public boolean zombieInjuries = true;
	/** Client: dead zombies fall as ragdolls (physics bodies that collapse and land on the blocks around them). */
	public boolean ragdolls = true;
	/** Baby zombies are turned into adults (spawning or loading). */
	public boolean noBabyZombies = true;
	/** Health bars with a danger rating over mobs (client side). */
	public boolean healthBars = true;
	/** A small panel in the corner with the day, the time and how dangerous it is now (client side). */
	public boolean dayHud = true;
	/** A new day is announced in the middle of the screen, then flies into the corner panel (client side). */
	public boolean newDayAnimation = true;
	/** Blood creeps in from the screen's edges when you're badly hurt, and green when the infection takes hold (client side). */
	public boolean bloodVignette = true;
	/** How far away health bars show, in blocks. */
	public double healthBarRange = 24.0;
	/** Show bars on passive animals only after they've been hurt. */
	public boolean healthBarsOnHurtAnimalsOnly = true;
	/** Minimum damage for an arm hit to be able to sever it. */
	public double severMinDamage = 5.0;
	public double headDropChance = 0.25;

	// --- Hordes ---
	public boolean nightHordes = true;
	public int hordeMinDistance = 40;
	public int hordeMaxDistance = 56;
	/** Extra follow range given to horde zombies so they keep tracking their target. */
	public double hordeFollowRangeBonus = 48.0;

	// --- Noise (radius in blocks; sneaking halves the noise you make) ---
	public boolean noiseEnabled = true;
	public double sprintNoiseRadius = 12.0;
	public double blockBreakNoiseRadius = 14.0;
	public double combatNoiseRadius = 16.0;
	public double doorNoiseRadius = 10.0;
	/** Zombies pounding on a door draw in others from this far away. */
	public double doorPoundingNoiseRadius = 24.0;

	// --- Doors ---
	public int woodenDoorMinZombies = 10;
	public double woodenDoorHp = 200.0;
	public int ironDoorMinZombies = 20;
	public double ironDoorHp = 600.0;
	/** Damage healed per second on a door nobody is hitting. */
	public double doorHealPerSecond = 5.0;
	/** Zombies attacking a door count as pushing on it while within this radius of it. */
	public double doorPressRadius = 5.0;
	public boolean doorDebugLogging = false;

	// --- Infection (one Minecraft day = 24000 ticks = 20 real minutes) ---
	public boolean infectionEnabled = true;
	/** Chance a zombie hit leaves a scratch (before armour). */
	public double scratchChance = 0.45;
	/** Chance a zombie hit leaves a laceration (before armour). */
	public double lacerationChance = 0.15;
	public double scratchInfectionChance = 0.07;
	public double lacerationInfectionChance = 0.25;
	/** Bites always infect. Bite chance per hit comes from the current tier. */
	public int lacerationBleedTicks = 900;
	public int biteBleedTicks = 600;
	/** Ticks between each point of bleeding damage. */
	public int bleedDamageInterval = 100;
	public int infectionFeverStartTicks = 12000;
	/** How long a scratch, laceration or bite stays open (and can be disinfected): half a day. */
	public int woundOpenTicks = 12000;
	public int infectionSicknessStartTicks = 36000;
	public int infectionTerminalStartTicks = 60000;
	public int infectionDeathTicks = 72000;
	/** When an infected player dies, a zombie rises in their place wearing their armour. */
	public boolean infectedPlayersRise = true;
	/** Chance a zombie killed by a player drops a zombie blood sample. */
	public double zombieBloodDropChance = 0.08;
	/** Zombies drop what they carried when they turned, fitting who they were (a nurse a bandage, a soldier arrows...). */
	public boolean zombieLoot = true;
	public boolean addMedicalLoot = true;

	// --- Kinds of zombie: how often each spawns (chance per zombie spawned) and its stats as multiples of the day's walkers ---
	public Variant crawler = new Variant(1, 0.12, 0.22, 10, 1.35, 0.6, 0.8);
	public Variant runner = new Variant(3, 0.06, 0.20, 12, 2.4, 0.75, 0.9);
	public Variant sburg = new Variant(6, 0.025, 0.07, 20, 0.75, 4.0, 1.7);
	/** The breacher: from day 20, rare at night. Its chance is per check (every 10 s at night, per player), growing with the days. */
	public Variant breacher = new Variant(20, 0.002, 0.006, 40, 0.7, 15.0, 3.0);
	/** The rotcap (fungal, blind, hunts by sound): from day 4, mostly at night. */
	public Variant rotcap = new Variant(4, 0.03, 0.08, 16, 1.6, 1.6, 2.2);
	/** Chance its spore burst on death infects a player standing in it. */
	public double rotcapSporeInfectionChance = 0.25;
	/** Breachers smash through blocks up to this hardness (iron is 5, obsidian 50). Needs the mobGriefing game rule. */
	public boolean breacherBreaksBlocks = true;
	public double breacherMaxHardness = 5.0;
	/** Sburgs spit molten bile at targets in this range (blocks). */
	public double sburgSpitRange = 16.0;
	public double sburgSpitDamage = 4.0;
	public int sburgSpitCooldownTicks = 70;
	/** The spit sets the ground where it lands on fire (only with the mobGriefing game rule on). */
	public boolean sburgSpitStartsFires = true;
	/** A crawler that hits you grabs your ankles and slows you this long. */
	public int crawlerGrabTicks = 40;

	// --- Days and the time of day ---
	/** Stats grow smoothly between the tier days (false: they jump on each tier's first day). */
	public boolean gradualDays = true;
	/**
	 * The daily rhythm: how many zombies may be around you, as a share of that day's night limit,
	 * at 06:00, 09:00, 12:00, 15:00, 18:00, 21:00, 00:00 and 03:00. It slides smoothly in between.
	 */
	public List<Double> dailyRhythm = new ArrayList<>(List.of(0.45, 0.35, 0.40, 0.55, 0.80, 1.0, 1.0, 0.80));
	/** At night (fading in from 18:00 to 21:00 and out from 06:00 to 09:00) zombies really move this much faster and hit this much harder. */
	public double nightSpeedMultiplier = 1.12;
	public double nightDamageMultiplier = 1.2;
	/** In full daylight, runners and sburgs are this much as common as at night. */
	public double daylightSpecialChanceMultiplier = 0.3;
	/** Between 06:00 and 09:00, far, unseen, idle zombies drift away: this share of them is gone by 09:00. */
	public boolean morningThinning = true;
	public double morningThinningShare = 0.7;

	// --- Airdrops: every few days a cargo plane drops a supply crate on a parachute, somewhere out from a player ---
	public boolean airdrops = true;
	public int airdropFirstDay = 2;
	/** Days between drops. */
	public int airdropEveryDays = 3;
	/** How far from the player it comes down (blocks). */
	public int airdropMinDistance = 120;
	public int airdropMaxDistance = 300;
	/** Zombies hear it land from this far. */
	public double airdropNoiseRadius = 64.0;
	/** About this many of the dead are round it when it lands (more as the days pass; 0 for none). */
	public int airdropGuards = 4;

	// --- Starting sidearm: with Timeless and Classics Zero (TaCZ) installed, a loaded pistol and spare rounds on first joining a world ---
	public boolean starterPistol = true;
	/** TaCZ gun id (any pistol from an installed gun pack). */
	public String starterGun = "tacz:glock_17";
	/** TaCZ ammo id that gun takes. */
	public String starterAmmo = "tacz:9mm";
	/** Rounds already in the magazine (plus one in the chamber when above 0). */
	public int starterMagazine = 17;
	/** Spare rounds in the inventory (two more magazines). */
	public int starterSpareRounds = 34;

	// --- Voice: your microphone's loudness (measured on your own computer; no sound is sent) draws zombies ---
	/** Each player turns it on for themselves in the settings (client side). Off by default. */
	public boolean voiceDrawsZombies = false;
	/** How loud you have to be before it counts, from 0 (any sound) to 1 (only shouting). Client side. */
	public double voiceThreshold = 0.25;
	/** Server: whether players' voices may draw zombies at all. */
	public boolean voiceAllowed = true;
	/** Server: with Simple Voice Chat installed, what players say over voice chat draws zombies (instead of Deadwake's own microphone). */
	public boolean voiceChatDrawsZombies = true;
	/** Server: how far a voice just over the threshold carries, and a shout. */
	public double voiceMinRadius = 4.0;
	public double voiceMaxRadius = 24.0;

	// --- Blood scent: a bleeding or badly hurt player leaves a trail zombies can follow ---
	public boolean bloodScent = true;
	/** Zombies pick up the trail from this far away. */
	public double bloodScentRange = 20.0;
	/** How long the trail stays fresh enough to follow (ticks): bleeding, and just badly hurt. */
	public int bloodScentBleedingTicks = 1800;
	public int bloodScentHurtTicks = 600;
	/** Below this share of health, a player leaves a (fainter) trail even without bleeding. */
	public double bloodScentHealth = 0.5;

	// --- Loud noises (gunfire from any mod, explosions) ---
	/** Gunshots from any mod's guns: zombies hear them from this far. */
	public double gunshotNoiseRadius = 48.0;
	/** Lots of noise near you raises the limit of zombies around you by up to this much, for about an in-game hour. */
	public double noiseRaisesLimit = 0.5;
	/** Gunfire pulls a wandering horde within this range toward it. */
	public double gunshotHordeRange = 96.0;

	// --- Horde night: every few days, from 22:00 to 04:00, they come for you in waves ---
	/** Every this many days (7: day 7, 14, 21...). 0 (the default) turns horde nights off. */
	public int hordeNightEvery = 0;
	/** How many may be coming at you at once on the first horde night, and how many more each one after. */
	public int hordeNightAlive = 10;
	public int hordeNightAliveGrowth = 2;
	public int hordeNightMaxAlive = 24;
	/** How many come in all over the first horde night, and how many more each one after. */
	public int hordeNightTotal = 30;
	public int hordeNightTotalGrowth = 15;
	public int hordeNightMaxTotal = 150;

	// --- Wandering hordes: a big group appears somewhere in the area and roams it ---
	public boolean wanderingHordes = true;
	public int wanderingHordeStartDay = 2;
	/** On average how many wandering hordes appear per in-game day near each player. */
	public double wanderingHordesPerDay = 0.6;
	/** Never two within this many ticks of each other for the same player (half a day). */
	public int wanderingHordeCooldownTicks = 12000;
	/** How long a wandering horde roams together before it breaks up (half a day). */
	public int wanderingHordeLifetimeTicks = 12000;
	public int wanderingHordeMinDistance = 40;
	public int wanderingHordeMaxDistance = 140;

	// --- Looks ---
	/** Hits leave a mark shaped like the weapon: axes cut a wedge, blunt weapons cave in, arrows punch holes. */
	public boolean weaponWounds = true;
	/** A door broken by a horde falls flat and stays on the floor (it can be picked back up). */
	public boolean brokenDoorsFall = true;

	// --- Difficulty tiers (sorted by startDay) ---
	public List<Tier> tiers = defaultTiers();

	/** Bumped when default numbers change, so old config files can be upgraded once. */
	public static final int CURRENT_VERSION = 7;
	/** The config format version this file was written with (0 = before versioning). */
	public int configVersion = 0;

	public static List<Tier> defaultTiers() {
		return new ArrayList<>(List.of(
			// Speed is the movement-speed stat. Real walking speed is about 44 x speed^2 blocks/s:
			// 0.21 = 1.9 b/s, 0.23 (vanilla) = 2.3 b/s, 0.27 = 3.2 b/s; a walking player does 4.3.
			new Tier(1, 0.21, 20, 4, 13, 1, 3, 0.06, 0.0, 0.0, 0, 0),
			new Tier(4, 0.22, 22, 4, 16, 2, 3, 0.08, 0.25, 0.15, 10, 14),
			new Tier(8, 0.23, 26, 5, 19, 2, 4, 0.12, 0.5, 0.25, 12, 18),
			new Tier(15, 0.25, 30, 6, 23, 2, 5, 0.15, 0.75, 0.35, 14, 22),
			new Tier(30, 0.27, 34, 7, 30, 3, 6, 0.20, 1.0, 0.5, 16, 25)
		));
	}

	/** The tier table shipped in versions 2 and 3 (3.0 to 3.9), before day 1 got busier. */
	private static List<Tier> version3Tiers() {
		return List.of(
			new Tier(1, 0.21, 20, 4, 10, 1, 3, 0.06, 0.0, 0.0, 0, 0),
			new Tier(4, 0.22, 22, 4, 13, 1, 3, 0.08, 0.25, 0.15, 10, 14),
			new Tier(8, 0.23, 26, 5, 16, 2, 4, 0.12, 0.5, 0.25, 12, 18),
			new Tier(15, 0.25, 30, 6, 20, 2, 5, 0.15, 0.75, 0.35, 14, 22),
			new Tier(30, 0.27, 34, 7, 26, 3, 6, 0.20, 1.0, 0.5, 16, 25)
		);
	}

	private static boolean sameTiers(List<Tier> a, List<Tier> b) {
		if (a == null || a.size() != b.size()) {
			return false;
		}
		for (int i = 0; i < b.size(); i++) {
			if (a.get(i) == null || !a.get(i).sameAs(b.get(i))) {
				return false;
			}
		}
		return true;
	}

	/** The tier table shipped before version 2 (day 1 at 0.15 speed). */
	private static List<Tier> version1Tiers() {
		return List.of(
			new Tier(1, 0.15, 20, 3, 8, 1, 2, 0.05, 0.0, 0.0, 0, 0),
			new Tier(4, 0.17, 22, 4, 12, 1, 3, 0.08, 0.25, 0.15, 10, 14),
			new Tier(8, 0.19, 26, 5, 16, 2, 4, 0.12, 0.5, 0.25, 12, 18),
			new Tier(15, 0.21, 30, 6, 20, 2, 5, 0.15, 0.75, 0.35, 14, 22),
			new Tier(30, 0.23, 34, 7, 26, 3, 6, 0.20, 1.0, 0.5, 16, 25)
		);
	}

	/** How often a kind of zombie spawns and how strong it is. */
	public static class Variant {
		/** First day it can appear. */
		public int startDay;
		/** Chance each spawned zombie is this kind, on its first day... */
		public double chance;
		/** ...rising to this over rampDays days. */
		public double maxChance;
		public int rampDays;
		/** Multiples of the day's walker: real movement speed, health and damage. */
		public double speed;
		public double health;
		public double damage;

		public Variant() {
		}

		public Variant(int startDay, double chance, double maxChance, int rampDays, double speed, double health, double damage) {
			this.startDay = startDay;
			this.chance = chance;
			this.maxChance = maxChance;
			this.rampDays = rampDays;
			this.speed = speed;
			this.health = health;
			this.damage = damage;
		}

		/** Chance on a given day (0 before it starts). */
		public double chanceOn(long day) {
			if (day < this.startDay) {
				return 0.0;
			}
			double ramp = this.rampDays <= 0 ? 1.0 : Math.min(1.0, (day - this.startDay) / (double) this.rampDays);
			return this.chance + (this.maxChance - this.chance) * ramp;
		}
	}

	public static class Tier {
		public int startDay;
		public double speed;
		public double health;
		public double damage;
		public int capPerPlayer;
		public int groupMin;
		public int groupMax;
		/** Used by the infection system (later phase). */
		public double biteChance;
		/** Multiplier on vanilla "call reinforcements" chance. 0 disables it. */
		public double reinforcementScale;
		/** Chance per night, per player, of a horde. */
		public double hordeChance;
		public int hordeMin;
		public int hordeMax;

		public Tier() {
		}

		boolean sameAs(Tier o) {
			return startDay == o.startDay && speed == o.speed && health == o.health && damage == o.damage
				&& capPerPlayer == o.capPerPlayer && groupMin == o.groupMin && groupMax == o.groupMax && biteChance == o.biteChance
				&& reinforcementScale == o.reinforcementScale && hordeChance == o.hordeChance && hordeMin == o.hordeMin && hordeMax == o.hordeMax;
		}

		public Tier(int startDay, double speed, double health, double damage, int capPerPlayer, int groupMin, int groupMax,
					double biteChance, double reinforcementScale, double hordeChance, int hordeMin, int hordeMax) {
			this.startDay = startDay;
			this.speed = speed;
			this.health = health;
			this.damage = damage;
			this.capPerPlayer = capPerPlayer;
			this.groupMin = groupMin;
			this.groupMax = groupMax;
			this.biteChance = biteChance;
			this.reinforcementScale = reinforcementScale;
			this.hordeChance = hordeChance;
			this.hordeMin = hordeMin;
			this.hordeMax = hordeMax;
		}
	}

	public static Path path() {
		return FabricLoader.getInstance().getConfigDir().resolve("deadwake.json");
	}

	public static void load() {
		Path path = path();
		DeadwakeConfig config = null;
		if (Files.exists(path)) {
			try {
				config = fromJson(Files.readString(path));
			} catch (IOException | RuntimeException e) {
				Deadwake.LOGGER.error("Could not read {}, using defaults", path, e);
			}
		}
		if (config == null) {
			config = new DeadwakeConfig();
			config.configVersion = CURRENT_VERSION;
			config.validate();
		}
		instance = config;
		save();
	}

	/** Checks the current settings and writes them to {@code config/deadwake.json}. */
	public static void save() {
		instance.validate();
		Path path = path();
		try (Writer writer = Files.newBufferedWriter(path)) {
			GSON.toJson(instance, writer);
		} catch (IOException e) {
			Deadwake.LOGGER.error("Could not write {}", path, e);
		}
	}

	/** Reads a config file's contents, upgrading it from older versions. Returns null for an empty file. */
	public static DeadwakeConfig fromJson(String json) {
		DeadwakeConfig loaded = GSON.fromJson(json, DeadwakeConfig.class);
		if (loaded == null) {
			return null;
		}
		loaded.upgrade();
		loaded.validate();
		return loaded;
	}

	/**
	 * Brings an older config file up to date. Values the player changed are kept; tables still at
	 * an old default move to the new default.
	 */
	private void upgrade() {
		if (configVersion < 2 && tiers != null) {
			List<Tier> old = version1Tiers();
			boolean untouched = tiers.size() == old.size();
			for (int i = 0; untouched && i < old.size(); i++) {
				untouched = tiers.get(i) != null && tiers.get(i).sameAs(old.get(i));
			}
			List<Tier> current = defaultTiers();
			boolean alreadyNew = tiers.size() == current.size();
			for (int i = 0; alreadyNew && i < current.size(); i++) {
				alreadyNew = tiers.get(i) != null && tiers.get(i).sameAs(current.get(i));
			}
			if (untouched) {
				tiers = current;
				Deadwake.LOGGER.info("Updated the difficulty tiers in deadwake.json to the new defaults (tougher day 1)");
			} else if (!alreadyNew) {
				Deadwake.LOGGER.info("Kept your customised difficulty tiers in deadwake.json; the new defaults raise day 1 zombie speed to 0.21");
			}
		}
		if (configVersion < 3) {
			Deadwake.LOGGER.info("deadwake.json: the day and night zombie limits are now a smooth daily rhythm (dailyRhythm)");
		}
		if (configVersion < 4) {
			// Day 1 got busier: move settings still at the old defaults to the new ones.
			if (sameTiers(tiers, version3Tiers())) {
				tiers = defaultTiers();
			}
			if (List.of(0.40, 0.25, 0.30, 0.45, 0.70, 1.0, 1.0, 0.75).equals(dailyRhythm)) {
				dailyRhythm = new DeadwakeConfig().dailyRhythm;
			}
			if (List.of(48, 32, 16).equals(spawnSafeZoneByDay)) {
				spawnSafeZoneByDay = new DeadwakeConfig().spawnSafeZoneByDay;
			}
			if (minSpawnDistance == 24) {
				minSpawnDistance = 20;
			}
			Deadwake.LOGGER.info("deadwake.json: updated settings still at their old defaults for a busier day 1");
		}
		if (configVersion < 5) {
			Deadwake.LOGGER.info("deadwake.json: zombies now populate the world like Project Zomboid (spawnMode \"zomboid\"); set it to \"around_player\" for the old spawner");
		}
		if (configVersion < 6 && "zomboid".equals(spawnMode)) {
			// Zomboid spawning was the default, and too much from the first minute: the new default eases in.
			spawnMode = "gradual";
			Deadwake.LOGGER.info("deadwake.json: zombies now arrive gradually, hour by hour (spawnMode \"gradual\"); set it to \"zomboid\" for a world full of them from the start");
		}
		if (configVersion < 7 && gradualRampHours == 72) {
			// Day 1 got its teeth back: full strength by the third morning.
			gradualRampHours = 48;
		}
		configVersion = CURRENT_VERSION;
	}

	/** True when the world is populated Project Zomboid style. */
	public boolean zomboidSpawning() {
		return "zomboid".equals(spawnMode);
	}

	/** True when zombies arrive around players hour by hour (the default). */
	public boolean gradualSpawning() {
		return !zomboidSpawning() && !"around_player".equals(spawnMode);
	}

	private void validate() {
		if (tiers == null || tiers.isEmpty()) {
			tiers = new DeadwakeConfig().tiers;
		}
		tiers.sort((a, b) -> Integer.compare(a.startDay, b.startDay));
		if (spawnSafeZoneByDay == null) {
			spawnSafeZoneByDay = new ArrayList<>();
		}
		maxSpawnDistance = Math.max(maxSpawnDistance, minSpawnDistance + 1);
		hordeMaxDistance = Math.max(hordeMaxDistance, hordeMinDistance + 1);
		caveMaxSpawnDistance = Math.max(caveMaxSpawnDistance, caveMinSpawnDistance + 1);
		caveDepth = Math.max(0, caveDepth);
		DeadwakeConfig defaults = null;
		if (crawler == null || runner == null || sburg == null || breacher == null || rotcap == null) {
			defaults = new DeadwakeConfig();
			crawler = crawler == null ? defaults.crawler : crawler;
			runner = runner == null ? defaults.runner : runner;
			sburg = sburg == null ? defaults.sburg : sburg;
			breacher = breacher == null ? defaults.breacher : breacher;
			rotcap = rotcap == null ? defaults.rotcap : rotcap;
		}
		rotcapSporeInfectionChance = Math.clamp(rotcapSporeInfectionChance, 0.0, 1.0);
		for (Variant v : List.of(crawler, runner, sburg, breacher, rotcap)) {
			v.chance = Math.clamp(v.chance, 0.0, 1.0);
			v.maxChance = Math.clamp(v.maxChance, 0.0, 1.0);
			// The first-day chance never exceeds the most it can reach.
			v.chance = Math.min(v.chance, v.maxChance);
			v.startDay = Math.max(1, v.startDay);
			v.speed = Math.max(0.05, v.speed);
			v.health = Math.max(0.05, v.health);
			v.damage = Math.max(0.0, v.damage);
		}
		wanderingHordeMaxDistance = Math.max(wanderingHordeMaxDistance, wanderingHordeMinDistance + 1);
		wanderingHordeCooldownTicks = Math.max(0, wanderingHordeCooldownTicks);
		wanderingHordeLifetimeTicks = Math.max(1200, wanderingHordeLifetimeTicks);
		hordeNightEvery = Math.max(0, hordeNightEvery);
		hordeNightAlive = Math.max(1, hordeNightAlive);
		hordeNightMaxAlive = Math.max(hordeNightAlive, hordeNightMaxAlive);
		hordeNightTotal = Math.max(1, hordeNightTotal);
		hordeNightMaxTotal = Math.max(hordeNightTotal, hordeNightMaxTotal);
		List<Double> rhythm = new DeadwakeConfig().dailyRhythm;
		if (dailyRhythm == null || dailyRhythm.size() != 8) {
			dailyRhythm = rhythm;
		}
		dailyRhythm.replaceAll(v -> v == null ? 1.0 : Math.clamp(v, 0.0, 2.0));
		morningThinningShare = Math.clamp(morningThinningShare, 0.0, 1.0);
		if (!"around_player".equals(spawnMode) && !"zomboid".equals(spawnMode)) {
			spawnMode = "gradual";
		}
		bunkerSafeRadius = Math.clamp(bunkerSafeRadius, 0, 256);
		gradualRampHours = Math.max(1, gradualRampHours);
		gradualStartShare = Math.clamp(gradualStartShare, 0.0, 1.0);
		gradualGraceHours = Math.clamp(gradualGraceHours, 0, Math.max(0, gradualRampHours - 1));
		firstNightHordeMin = Math.clamp(firstNightHordeMin, 1, 40);
		firstNightHordeMax = Math.clamp(firstNightHordeMax, firstNightHordeMin, 60);
		gradualPerHour = Math.clamp(gradualPerHour, 0.0, 200.0);
		gradualNightBoost = Math.clamp(gradualNightBoost, 0.0, 10.0);
		gradualMaxGroup = Math.clamp(gradualMaxGroup, 1, 8);
		townDensity = Math.max(0, townDensity);
		buildingDensity = Math.max(0, buildingDensity);
		openDensity = Math.max(0, openDensity);
		forestDensity = Math.max(0, forestDensity);
		mountainDensity = Math.max(0, mountainDensity);
		caveGroupChance = Math.clamp(caveGroupChance, 0.0, 1.0);
		populationMinDistance = Math.max(8, populationMinDistance);
		populationQuietSpawnRadius = Math.max(0, populationQuietSpawnRadius);
		populationPeak = Math.max(0.1, populationPeak);
		populationPeakDay = Math.max(2, populationPeakDay);
		respawnHours = Math.max(0, respawnHours);
		respawnUnseenHours = Math.max(0, respawnUnseenHours);
		respawnShare = Math.clamp(respawnShare, 0.0, 1.0);
		helicopterFirstDay = Math.max(1, helicopterFirstDay);
		helicopterLastDay = Math.max(helicopterFirstDay, helicopterLastDay);
		helicopterDurationTicks = Math.max(200, helicopterDurationTicks);
		helicopterNoiseRadius = Math.max(16.0, helicopterNoiseRadius);
		voiceThreshold = Math.clamp(voiceThreshold, 0.0, 1.0);
		airdropFirstDay = Math.max(1, airdropFirstDay);
		airdropEveryDays = Math.max(1, airdropEveryDays);
		airdropMinDistance = Math.max(16, airdropMinDistance);
		airdropMaxDistance = Math.max(airdropMinDistance + 1, airdropMaxDistance);
		airdropNoiseRadius = Math.max(0.0, airdropNoiseRadius);
		airdropGuards = Math.max(0, airdropGuards);
		if (starterGun == null || Identifier.tryParse(starterGun) == null) {
			starterGun = "tacz:glock_17";
		}
		if (starterAmmo == null || Identifier.tryParse(starterAmmo) == null) {
			starterAmmo = "tacz:9mm";
		}
		starterMagazine = Math.clamp(starterMagazine, 0, 200);
		starterSpareRounds = Math.clamp(starterSpareRounds, 0, 640);
		voiceMinRadius = Math.max(0.0, voiceMinRadius);
		voiceMaxRadius = Math.max(voiceMinRadius, voiceMaxRadius);
		noiseRaisesLimit = Math.max(0.0, noiseRaisesLimit);
		sburgSpitCooldownTicks = Math.max(10, sburgSpitCooldownTicks);
		spawnIntervalTicks = Math.max(20, spawnIntervalTicks);
		bleedDamageInterval = Math.max(20, bleedDamageInterval);
		infectionFeverStartTicks = Math.max(1, infectionFeverStartTicks);
		woundOpenTicks = Math.max(20, woundOpenTicks);
		infectionSicknessStartTicks = Math.max(infectionFeverStartTicks + 1, infectionSicknessStartTicks);
		infectionTerminalStartTicks = Math.max(infectionSicknessStartTicks + 1, infectionTerminalStartTicks);
		infectionDeathTicks = Math.max(infectionTerminalStartTicks + 1, infectionDeathTicks);
	}
}
