package io.github.trapnouz.deadwake.spawn;

import io.github.trapnouz.deadwake.Deadwake;
import io.github.trapnouz.deadwake.config.DeadwakeConfig;
import io.github.trapnouz.deadwake.difficulty.DayTracker;
import io.github.trapnouz.deadwake.zombie.ZombieTweaks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;
import io.github.trapnouz.deadwake.registry.ModEntities;
import io.github.trapnouz.deadwake.zombie.variant.ZombieKind;

import java.util.ArrayList;
import java.util.List;

/**
 * Custom zombie spawner: keeps a per-player population of zombies that spawn away from players,
 * out of sight when possible, outside the early-game safe zone, and in small spread-out groups.
 */
public final class ZombieSpawner {
	private ZombieSpawner() {
	}

	/** When each player last had a group spawn near them (game time). */
	private static final java.util.Map<java.util.UUID, Long> LAST_SPAWN = new java.util.HashMap<>();

	public static void onLevelTick(ServerLevel level) {
		DeadwakeConfig config = DeadwakeConfig.get();
		if (level.dimension() != Level.OVERWORLD
			|| config.zomboidSpawning()
			|| level.getGameTime() % 20 != 0
			|| level.getDifficulty() == Difficulty.PEACEFUL
			|| !level.getGameRules().get(GameRules.SPAWN_MOBS)) {
			return;
		}
		DeadwakeConfig.Tier tier = DayTracker.getTier(level.getServer());
		long clock = level.getServer().overworld().getOverworldClockTime();
		// A new group at most every 5 seconds at night, every 10 by day: evenings build up.
		int interval = io.github.trapnouz.deadwake.difficulty.Threat.spawnInterval(io.github.trapnouz.deadwake.difficulty.Threat.hour(clock));
		long now = level.getGameTime();
		for (ServerPlayer player : List.copyOf(level.players())) {
			if (player.isSpectator()) {
				continue;
			}
			Long last = LAST_SPAWN.get(player.getUUID());
			if (last != null && now - last < interval && now >= last) {
				continue;
			}
			int cap = limitFor(player);
			int nearby = countZombies(level, player.position(), config.capCheckRadius);
			if (nearby >= cap) {
				continue;
			}
			RandomSource random = level.getRandom();
			int groupSize = Math.min(cap - nearby, Mth.nextInt(random, tier.groupMin, Math.max(tier.groupMin, tier.groupMax)));
			boolean underground = isUnderground(level, player.blockPosition(), config.caveDepth);
			BlockPos center = underground
				? findCaveSpawnPos(level, player, config.caveMinSpawnDistance, config.caveMaxSpawnDistance)
				: findSpawnPos(level, player, config.minSpawnDistance, config.maxSpawnDistance, true);
			if (center != null) {
				spawnGroup(level, center, groupSize, false, config.minSpawnDistance);
				LAST_SPAWN.put(player.getUUID(), now);
			}
		}
	}

	/**
	 * The most zombies that may be around a player right now: the day's night limit, times the daily
	 * rhythm's share for this hour, raised for a while by loud noise near them.
	 */
	public static int limitFor(ServerPlayer player) {
		long clock = player.level().getServer().overworld().getOverworldClockTime();
		double raise = 1.0 + DeadwakeConfig.get().noiseRaisesLimit * io.github.trapnouz.deadwake.noise.NoiseSystem.alarm(player);
		return (int) Math.floor(io.github.trapnouz.deadwake.difficulty.Threat.limit(clock) * raise + 0.5);
	}

	public static void clear() {
		LAST_SPAWN.clear();
	}

	public static int countZombies(ServerLevel level, Vec3 center, double radius) {
		return level.getEntitiesOfClass(Zombie.class,
			new net.minecraft.world.phys.AABB(center, center).inflate(radius),
			ZombieTweaks::isAffected).size();
	}

	/**
	 * Spawns up to {@code size} zombies around {@code center}; returns the ones that spawned.
	 * Every member is checked like the center: natural ground, outside the safe zone and at
	 * least {@code minPlayerDistance} from every player. Members that find no such spot spawn
	 * on the center.
	 */
	public static List<Zombie> spawnGroup(ServerLevel level, BlockPos center, int size, boolean horde, int minPlayerDistance) {
		List<Zombie> spawned = new ArrayList<>();
		RandomSource random = level.getRandom();
		int spread = horde ? 5 : 3;
		BlockPos worldSpawn = level.getRespawnData().pos();
		int safeRadius = DayTracker.getSafeZoneRadius(level.getServer());
		boolean sburgTaken = false;
		for (int i = 0; i < size; i++) {
			BlockPos pos = center;
			for (int attempt = 0; attempt < 6 && i > 0; attempt++) {
				BlockPos candidate = adjustToGround(level, center.offset(
					random.nextInt(spread * 2 + 1) - spread, 0, random.nextInt(spread * 2 + 1) - spread));
				if (candidate != null
					&& !(safeRadius > 0 && horizontalDistSqr(candidate.getX(), candidate.getZ(), worldSpawn) < (double) safeRadius * safeRadius)
					&& !isNearAnyPlayer(level, candidate, minPlayerDistance)) {
					pos = candidate;
					break;
				}
			}
			// At most one sburg in a group: they are the rare, dangerous ones.
			ZombieKind kind = pickKind(level, random, sburgTaken);
			sburgTaken |= kind == ZombieKind.SBURG;
			EntityType<? extends Zombie> type = switch (kind) {
				case CRAWLER -> ModEntities.CRAWLER;
				case RUNNER -> ModEntities.RUNNER;
				case SBURG -> ModEntities.SBURG;
				case BREACHER -> ModEntities.BREACHER;
				case WALKER -> level.getBiome(pos).is(Biomes.DESERT) ? EntityTypes.HUSK : EntityTypes.ZOMBIE;
			};
			Zombie zombie = type.spawn(level, pos, horde ? EntitySpawnReason.EVENT : EntitySpawnReason.NATURAL);
			if (zombie != null) {
				spawned.add(zombie);
			}
		}
		return spawned;
	}

	/**
	 * Which kind of zombie to spawn: the stronger the kind, the rarer and the later it appears (see
	 * the config's crawler, runner and sburg chances). Runners and sburgs mostly come out at night.
	 */
	public static ZombieKind pickKind(ServerLevel level, RandomSource random, boolean noSburg) {
		DeadwakeConfig config = DeadwakeConfig.get();
		long day = DayTracker.getDay(level.getServer());
		// Runners and sburgs come out as night falls, and go back as it ends.
		double night = DayTracker.nightStrength(level.getServer());
		double daylight = config.daylightSpecialChanceMultiplier + (1.0 - config.daylightSpecialChanceMultiplier) * night;
		double roll = random.nextDouble();
		double sburg = noSburg ? 0.0 : config.sburg.chanceOn(day) * daylight;
		if (roll < sburg) {
			return ZombieKind.SBURG;
		}
		roll -= sburg;
		double runner = config.runner.chanceOn(day) * daylight;
		if (roll < runner) {
			return ZombieKind.RUNNER;
		}
		roll -= runner;
		return roll < config.crawler.chanceOn(day) ? ZombieKind.CRAWLER : ZombieKind.WALKER;
	}

	/**
	 * Picks a spawn spot between minDist and maxDist from the player. Rejects spots near any player,
	 * inside the spawn safe zone, and (for the first few attempts) spots the player is looking at.
	 */
	public static @Nullable BlockPos findSpawnPos(ServerLevel level, Player player, int minDist, int maxDist, boolean avoidSight) {
		RandomSource random = level.getRandom();
		BlockPos worldSpawn = level.getRespawnData().pos();
		int safeRadius = DayTracker.getSafeZoneRadius(level.getServer());
		Vec3 look = player.getLookAngle().multiply(1, 0, 1).normalize();

		for (int attempt = 0; attempt < 12; attempt++) {
			double angle = random.nextDouble() * Math.PI * 2;
			double dist = minDist + random.nextDouble() * (maxDist - minDist);
			double dx = Math.cos(angle);
			double dz = Math.sin(angle);
			if (avoidSight && attempt < 8 && look.lengthSqr() > 0.01 && dx * look.x + dz * look.z > 0.35) {
				continue; // in front of the player: try somewhere they aren't looking
			}
			int x = Mth.floor(player.getX() + dx * dist);
			int z = Mth.floor(player.getZ() + dz * dist);
			if (!level.hasChunkAt(new BlockPos(x, 0, z))) {
				continue;
			}
			if (safeRadius > 0 && horizontalDistSqr(x, z, worldSpawn) < (double) safeRadius * safeRadius) {
				continue;
			}

			BlockPos pos = pickY(level, player, x, z);
			if (pos == null || isNearAnyPlayer(level, pos, minDist)) {
				continue;
			}
			return pos;
		}
		return null;
	}

	/** No sky above and well below the surface: in a cave or mine, not just under a roof. */
	public static boolean isUnderground(ServerLevel level, BlockPos pos, int depth) {
		if (level.canSeeSky(pos)) {
			return false;
		}
		int surface = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, pos.getX(), pos.getZ());
		return pos.getY() < surface - depth;
	}

	/**
	 * Caves are cramped and winding, so search closer in, much more often, and over a tall
	 * vertical range around the player's height for a dark cave floor.
	 */
	public static @Nullable BlockPos findCaveSpawnPos(ServerLevel level, Player player, int minDist, int maxDist) {
		RandomSource random = level.getRandom();
		BlockPos worldSpawn = level.getRespawnData().pos();
		int safeRadius = DayTracker.getSafeZoneRadius(level.getServer());
		int playerY = player.getBlockY();
		for (int attempt = 0; attempt < 40; attempt++) {
			double angle = random.nextDouble() * Math.PI * 2;
			double dist = minDist + random.nextDouble() * (maxDist - minDist);
			int x = Mth.floor(player.getX() + Math.cos(angle) * dist);
			int z = Mth.floor(player.getZ() + Math.sin(angle) * dist);
			if (!level.hasChunkAt(new BlockPos(x, 0, z))) {
				continue;
			}
			if (safeRadius > 0 && horizontalDistSqr(x, z, worldSpawn) < (double) safeRadius * safeRadius) {
				continue;
			}
			// Nearest floor to the player's height first: alternate up and down.
			for (int i = 0; i <= 32; i++) {
				int dy = (i % 2 == 0) ? i / 2 : -(i / 2 + 1);
				BlockPos pos = new BlockPos(x, playerY + dy, z);
				if (isValidSpot(level, pos) && !level.canSeeSky(pos) && !isNearAnyPlayer(level, pos, minDist)) {
					return pos;
				}
			}
		}
		return null;
	}

	private static @Nullable BlockPos pickY(ServerLevel level, Player player, int x, int z) {
		int surface = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
		int playerY = player.getBlockY();
		if (playerY >= surface - 12) {
			BlockPos pos = new BlockPos(x, surface, z);
			return isValidSpot(level, pos) ? pos : null;
		}
		// Player is underground: look for a spot near their height.
		for (int dy = 6; dy >= -6; dy--) {
			BlockPos pos = new BlockPos(x, playerY + dy, z);
			if (isValidSpot(level, pos)) {
				return pos;
			}
		}
		return null;
	}

	private static @Nullable BlockPos adjustToGround(ServerLevel level, BlockPos pos) {
		for (int dy = 2; dy >= -3; dy--) {
			BlockPos candidate = pos.above(dy);
			if (isValidSpot(level, candidate)) {
				return candidate;
			}
		}
		return null;
	}

	/** Ground zombies may spawn on (natural terrain, so never on roofs or floors players build). */
	public static final TagKey<Block> SPAWNABLE_ON = TagKey.create(Registries.BLOCK, Deadwake.id("zombie_spawnable_on"));

	/**
	 * Two blocks of empty, dry space on natural ground. Out of the sky's view (caves, buildings)
	 * the spot must also be dark, so zombies don't appear in lit tunnels or rooms.
	 */
	public static boolean isValidSpot(ServerLevel level, BlockPos feet) {
		if (!level.isInWorldBounds(feet) || !level.hasChunkAt(feet)) {
			return false;
		}
		BlockPos below = feet.below();
		BlockState ground = level.getBlockState(below);
		if (!ground.is(SPAWNABLE_ON) || !ground.isFaceSturdy(level, below, Direction.UP) || !ground.getFluidState().isEmpty()) {
			return false;
		}
		if (!isEmpty(level, feet) || !isEmpty(level, feet.above())) {
			return false;
		}
		return level.canSeeSky(feet) || level.getBrightness(LightLayer.BLOCK, feet) <= 7;
	}

	private static boolean isEmpty(ServerLevel level, BlockPos pos) {
		BlockState state = level.getBlockState(pos);
		return state.getCollisionShape(level, pos).isEmpty() && state.getFluidState().isEmpty();
	}

	private static boolean isNearAnyPlayer(ServerLevel level, BlockPos pos, double dist) {
		for (Player player : level.players()) {
			if (!player.isSpectator() && player.distanceToSqr(Vec3.atBottomCenterOf(pos)) < dist * dist) {
				return true;
			}
		}
		return false;
	}

	/** Horizontal distance between block centers, squared. */
	private static double horizontalDistSqr(int x, int z, BlockPos other) {
		double dx = (x + 0.5) - (other.getX() + 0.5);
		double dz = (z + 0.5) - (other.getZ() + 0.5);
		return dx * dx + dz * dz;
	}
}
