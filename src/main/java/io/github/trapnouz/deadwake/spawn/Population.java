package io.github.trapnouz.deadwake.spawn;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.github.trapnouz.deadwake.Deadwake;
import io.github.trapnouz.deadwake.config.DeadwakeConfig;
import io.github.trapnouz.deadwake.difficulty.DayTracker;
import io.github.trapnouz.deadwake.difficulty.Threat;
import io.github.trapnouz.deadwake.registry.ModEntities;
import io.github.trapnouz.deadwake.zombie.variant.ZombieKind;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BiomeTags;
import net.minecraft.tags.StructureTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Project Zomboid-style spawning: the world is already full of the dead.
 * <ul>
 * <li>The first time a chunk is loaded (and nobody is close), it gets its zombies from what is there:
 * many in villages and around other buildings, a fair few on open ground, few in forests and on
 * mountains, none on water, and groups down in the caves.</li>
 * <li>They are residents: they never despawn, they are saved with the world, and a place you clear
 * stays cleared.</li>
 * <li>Every 72 in-game hours, each 64x64 region no player has been near for 16 hours gets back up
 * to 10% of its first population (never more than it started with).</li>
 * <li>New populations and respawns grow from 1x on day 1 to 1.5x on day 28.</li>
 * </ul>
 */
public final class Population {
	/** How far around a player (in chunks) loaded chunks are looked at. */
	private static final int SCAN_CHUNKS = 10;
	/** At most this many chunks are populated per player per second, so loading never stutters. */
	private static final int CHUNKS_PER_PASS = 12;
	/** A region counts as seen while a player is within this many blocks of its center. */
	private static final double SEEN_RANGE = 128.0;

	/** Set on a chunk once it has had its zombies. */
	public static final AttachmentType<Boolean> POPULATED = AttachmentRegistry.<Boolean>builder()
		.persistent(Codec.BOOL)
		.buildAndRegister(Deadwake.id("populated"));

	/** A resident zombie's home region; residents never despawn. */
	public static final AttachmentType<Long> HOME = AttachmentRegistry.<Long>builder()
		.persistent(Codec.LONG)
		.buildAndRegister(Deadwake.id("home_region"));

	/** Every region's numbers, kept with the overworld. */
	public static final AttachmentType<Regions> REGIONS = AttachmentRegistry.<Regions>builder()
		.persistent(Regions.CODEC)
		.initializer(Regions::new)
		.buildAndRegister(Deadwake.id("regions"));

	private Population() {
	}

	public static void init() {
		// Loads the attachment types.
	}

	/** One 64x64 region: how many it started with, how many of them are still around, and when it was last seen. */
	public static final class Region {
		public final long key;
		public int original;
		public int alive;
		public int pending;
		public long lastSeen;

		public Region(long key, int original, int alive, int pending, long lastSeen) {
			this.key = key;
			this.original = original;
			this.alive = alive;
			this.pending = pending;
			this.lastSeen = lastSeen;
		}

		static final Codec<Region> CODEC = RecordCodecBuilder.create(i -> i.group(
			Codec.LONG.fieldOf("key").forGetter(r -> r.key),
			Codec.INT.fieldOf("original").forGetter(r -> r.original),
			Codec.INT.fieldOf("alive").forGetter(r -> r.alive),
			Codec.INT.optionalFieldOf("pending", 0).forGetter(r -> r.pending),
			Codec.LONG.fieldOf("last_seen").forGetter(r -> r.lastSeen)
		).apply(i, Region::new));
	}

	public static final class Regions {
		public final Map<Long, Region> regions = new HashMap<>();
		/** The clock time of the last respawn round (-1: none yet). */
		public long lastRespawn = -1;

		public Regions() {
		}

		Regions(List<Region> list, long lastRespawn) {
			for (Region region : list) {
				this.regions.put(region.key, region);
			}
			this.lastRespawn = lastRespawn;
		}

		static final Codec<Regions> CODEC = RecordCodecBuilder.create(i -> i.group(
			Region.CODEC.listOf().fieldOf("regions").forGetter(r -> List.copyOf(r.regions.values())),
			Codec.LONG.optionalFieldOf("last_respawn", -1L).forGetter(r -> r.lastRespawn)
		).apply(i, Regions::new));

		public Region get(long key, long clock) {
			return this.regions.computeIfAbsent(key, k -> new Region(k, 0, 0, 0, clock));
		}
	}

	public static boolean enabled() {
		return DeadwakeConfig.get().zomboidSpawning();
	}

	public static Regions regions(ServerLevel level) {
		return level.getServer().overworld().getAttachedOrCreate(REGIONS);
	}

	/** The region a block column belongs to. */
	public static long regionKey(int blockX, int blockZ) {
		return ChunkPos.pack(blockX >> 6, blockZ >> 6);
	}

	public static long regionKey(ChunkPos chunk) {
		return ChunkPos.pack(chunk.x() >> 2, chunk.z() >> 2);
	}

	/** 1.0 on day 1, growing to the peak (1.5) on the peak day (28), then staying there. */
	public static double growth(double day) {
		DeadwakeConfig config = DeadwakeConfig.get();
		double t = Math.clamp((day - 1.0) / Math.max(1.0, config.populationPeakDay - 1.0), 0.0, 1.0);
		return 1.0 + (config.populationPeak - 1.0) * t;
	}

	public static boolean isResident(Zombie zombie) {
		return zombie.hasAttached(HOME);
	}

	public static void onLevelTick(ServerLevel level) {
		if (level.dimension() != Level.OVERWORLD || !enabled() || level.getGameTime() % 20 != 11) {
			return;
		}
		long clock = level.getServer().overworld().getOverworldClockTime();
		Regions regions = regions(level);
		List<ServerPlayer> players = level.players().stream().filter(p -> !p.isSpectator()).toList();
		for (ServerPlayer player : players) {
			markSeen(regions, player, clock);
		}
		respawnRound(level, regions, clock);
		if (level.getDifficulty() == Difficulty.PEACEFUL || !level.getGameRules().get(GameRules.SPAWN_MOBS)) {
			return;
		}
		for (ServerPlayer player : players) {
			scan(level, regions, player, players, clock);
		}
	}

	private static void markSeen(Regions regions, ServerPlayer player, long clock) {
		int rx = Mth.floor(player.getX()) >> 6;
		int rz = Mth.floor(player.getZ()) >> 6;
		for (int dx = -2; dx <= 2; dx++) {
			for (int dz = -2; dz <= 2; dz++) {
				double cx = ((rx + dx) << 6) + 32.0;
				double cz = ((rz + dz) << 6) + 32.0;
				double ddx = cx - player.getX();
				double ddz = cz - player.getZ();
				if (ddx * ddx + ddz * ddz <= SEEN_RANGE * SEEN_RANGE) {
					Region region = regions.regions.get(ChunkPos.pack(rx + dx, rz + dz));
					if (region != null) {
						region.lastSeen = clock;
					}
				}
			}
		}
	}

	/**
	 * Every {@code respawnHours} in-game hours, each region nobody has been near for
	 * {@code respawnUnseenHours} gets some of its dead back: a share of what it started with
	 * (times today's growth), never more than its first population.
	 */
	public static int respawnRound(ServerLevel level, Regions regions, long clock) {
		DeadwakeConfig config = DeadwakeConfig.get();
		if (config.respawnHours <= 0 || config.respawnShare <= 0.0) {
			return 0;
		}
		long every = config.respawnHours * 1000L;
		if (regions.lastRespawn < 0 || clock < regions.lastRespawn) {
			regions.lastRespawn = clock;
			return 0;
		}
		if (clock - regions.lastRespawn < every) {
			return 0;
		}
		regions.lastRespawn = clock;
		return respawnNow(regions, clock);
	}

	/** One respawn round right now. Returns how many zombies were queued to come back. */
	public static int respawnNow(Regions regions, long clock) {
		DeadwakeConfig config = DeadwakeConfig.get();
		double growth = growth(Threat.exactDay(clock));
		long unseen = config.respawnUnseenHours * 1000L;
		int total = 0;
		for (Region region : regions.regions.values()) {
			if (region.original <= 0 || clock - region.lastSeen < unseen) {
				continue;
			}
			int room = region.original - region.alive - region.pending;
			int add = Math.min(room, (int) Math.ceil(region.original * config.respawnShare * growth));
			if (add > 0) {
				region.pending += add;
				total += add;
			}
		}
		return total;
	}

	/** Looks at the loaded chunks around a player and fills the new ones (and regions owed a respawn). */
	private static void scan(ServerLevel level, Regions regions, ServerPlayer player, List<ServerPlayer> players, long clock) {
		ChunkPos center = player.chunkPosition();
		int done = 0;
		double minDist = DeadwakeConfig.get().populationMinDistance;
		for (int ring = 0; ring <= SCAN_CHUNKS && done < CHUNKS_PER_PASS; ring++) {
			for (int dx = -ring; dx <= ring && done < CHUNKS_PER_PASS; dx++) {
				for (int dz = -ring; dz <= ring && done < CHUNKS_PER_PASS; dz++) {
					if (Math.max(Math.abs(dx), Math.abs(dz)) != ring) {
						continue;
					}
					int cx = center.x() + dx;
					int cz = center.z() + dz;
					LevelChunk chunk = level.getChunkSource().getChunkNow(cx, cz);
					if (chunk == null || !level.areEntitiesLoaded(ChunkPos.pack(cx, cz))) {
						continue;
					}
					ChunkPos pos = chunk.getPos();
					if (nearPlayer(players, pos.getMiddleBlockX(), pos.getMiddleBlockZ(), minDist + 8)) {
						continue;
					}
					Region region = regions.get(regionKey(pos), clock);
					if (!Boolean.TRUE.equals(chunk.getAttached(POPULATED))) {
						populate(level, chunk, region, players);
						done++;
					} else if (region.pending > 0) {
						int n = Math.min(region.pending, 1 + level.getRandom().nextInt(3));
						spawnIn(level, chunk, n, kindOf(level, chunk), players, region, false);
						// Spent even if no spot was found, so a region never keeps a debt it can't pay.
						region.pending = Math.max(0, region.pending - n);
						done++;
					}
				}
			}
		}
	}

	/** What a chunk is, for how many zombies it holds. */
	public enum Terrain {
		TOWN, BUILDINGS, OPEN, FOREST, MOUNTAIN, WATER
	}

	public static Terrain kindOf(ServerLevel level, LevelChunk chunk) {
		Registry<Structure> structures = level.registryAccess().lookupOrThrow(Registries.STRUCTURE);
		boolean buildings = false;
		for (Map.Entry<Structure, it.unimi.dsi.fastutil.longs.LongSet> entry : chunk.getAllReferences().entrySet()) {
			if (entry.getValue().isEmpty()) {
				continue;
			}
			Holder<Structure> holder = structures.wrapAsHolder(entry.getKey());
			if (holder.is(StructureTags.VILLAGE)) {
				return Terrain.TOWN;
			}
			buildings = true;
		}
		if (buildings) {
			return Terrain.BUILDINGS;
		}
		ChunkPos pos = chunk.getPos();
		int x = pos.getMiddleBlockX();
		int z = pos.getMiddleBlockZ();
		int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
		Holder<Biome> biome = level.getBiome(new BlockPos(x, y, z));
		if (biome.is(BiomeTags.IS_OCEAN) || biome.is(BiomeTags.IS_RIVER) || biome.is(BiomeTags.IS_DEEP_OCEAN)) {
			return Terrain.WATER;
		}
		if (biome.is(BiomeTags.IS_MOUNTAIN) || biome.is(BiomeTags.IS_HILL) || y > level.getSeaLevel() + 50) {
			return Terrain.MOUNTAIN;
		}
		if (biome.is(BiomeTags.IS_FOREST) || biome.is(BiomeTags.IS_TAIGA) || biome.is(BiomeTags.IS_JUNGLE)) {
			return Terrain.FOREST;
		}
		return Terrain.OPEN;
	}

	/** Zombies per chunk on day 1, on average. */
	public static double density(Terrain terrain) {
		DeadwakeConfig config = DeadwakeConfig.get();
		return switch (terrain) {
			case TOWN -> config.townDensity;
			case BUILDINGS -> config.buildingDensity;
			case OPEN -> config.openDensity;
			case FOREST -> config.forestDensity;
			case MOUNTAIN -> config.mountainDensity;
			case WATER -> 0.0;
		};
	}

	/** Gives a chunk its first zombies. Returns how many spawned. */
	public static int populate(ServerLevel level, LevelChunk chunk, Region region, List<ServerPlayer> players) {
		DeadwakeConfig config = DeadwakeConfig.get();
		RandomSource random = level.getRandom();
		chunk.setAttached(POPULATED, true);
		chunk.markUnsaved();
		Terrain terrain = kindOf(level, chunk);
		double growth = growth(Threat.exactDay(level.getServer().overworld().getOverworldClockTime()));
		double expected = density(terrain) * growth;
		// The first day's spawn point is a little quieter, so a new world isn't a death trap.
		BlockPos worldSpawn = level.getRespawnData().pos();
		ChunkPos pos = chunk.getPos();
		double sdx = pos.getMiddleBlockX() - worldSpawn.getX();
		double sdz = pos.getMiddleBlockZ() - worldSpawn.getZ();
		if (sdx * sdx + sdz * sdz < (double) config.populationQuietSpawnRadius * config.populationQuietSpawnRadius) {
			expected *= 0.25;
		}
		int count = (int) Math.floor(expected + random.nextDouble());
		int spawned = count > 0 ? spawnIn(level, chunk, count, terrain, players, region, true) : 0;
		// Down in the caves they gather in groups.
		if (terrain != Terrain.WATER && random.nextDouble() < config.caveGroupChance * growth) {
			BlockPos cave = findCaveFloor(level, chunk, players);
			if (cave != null) {
				int size = Mth.nextInt(random, 2, 4);
				for (Zombie zombie : ZombieSpawner.spawnGroup(level, cave, size, false, config.populationMinDistance)) {
					makeResident(zombie, region, true);
					spawned++;
				}
			}
		}
		return spawned;
	}

	private static int spawnIn(ServerLevel level, LevelChunk chunk, int count, Terrain terrain, List<ServerPlayer> players, Region region,
								boolean fresh) {
		RandomSource random = level.getRandom();
		ChunkPos pos = chunk.getPos();
		boolean town = terrain == Terrain.TOWN || terrain == Terrain.BUILDINGS;
		boolean sburgTaken = false;
		int spawned = 0;
		int minDist = DeadwakeConfig.get().populationMinDistance;
		for (int i = 0; i < count; i++) {
			BlockPos spot = null;
			for (int attempt = 0; attempt < 10 && spot == null; attempt++) {
				int x = pos.getMinBlockX() + random.nextInt(16);
				int z = pos.getMinBlockZ() + random.nextInt(16);
				BlockPos candidate = surfaceSpot(level, x, z, town && random.nextBoolean());
				if (candidate != null && !nearPlayer(players, candidate.getX() + 0.5, candidate.getZ() + 0.5, minDist)) {
					spot = candidate;
				}
			}
			if (spot == null) {
				continue;
			}
			ZombieKind kind = ZombieSpawner.pickKind(level, random, sburgTaken);
			sburgTaken |= kind == ZombieKind.SBURG;
			Zombie zombie = spawnKind(level, spot, kind);
			if (zombie != null) {
				makeResident(zombie, region, fresh);
				spawned++;
			}
		}
		return spawned;
	}

	public static @Nullable Zombie spawnKind(ServerLevel level, BlockPos pos, ZombieKind kind) {
		EntityType<? extends Zombie> type = switch (kind) {
			case CRAWLER -> ModEntities.CRAWLER;
			case RUNNER -> ModEntities.RUNNER;
			case SBURG -> ModEntities.SBURG;
			case BREACHER -> ModEntities.BREACHER;
			case ROTCAP -> ModEntities.ROTCAP;
			case WALKER -> level.getBiome(pos).is(Biomes.DESERT) ? EntityTypes.HUSK : EntityTypes.ZOMBIE;
		};
		return type.spawn(level, pos, EntitySpawnReason.NATURAL);
	}

	/** Makes a zombie a resident of a region; {@code fresh} counts it in the region's first population. */
	public static void makeResident(Zombie zombie, Region region, boolean fresh) {
		zombie.setAttached(HOME, region.key);
		if (fresh) {
			region.original++;
		}
		region.alive++;
	}

	/**
	 * A spot to stand on: the ground, or in a town, sometimes a floor inside a building (searched
	 * down from the roof).
	 */
	private static @Nullable BlockPos surfaceSpot(ServerLevel level, int x, int z, boolean indoors) {
		int top = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
		if (!indoors) {
			BlockPos pos = new BlockPos(x, top, z);
			return isGround(level, pos, true) ? pos : null;
		}
		for (int y = top; y > top - 12; y--) {
			BlockPos pos = new BlockPos(x, y, z);
			if (isGround(level, pos, true)) {
				return pos;
			}
		}
		return null;
	}

	/** Two blocks of air over something solid and dry. In towns, floors and paths count as well as natural ground. */
	private static boolean isGround(ServerLevel level, BlockPos feet, boolean anyFloor) {
		if (!level.isInWorldBounds(feet) || !level.hasChunkAt(feet)) {
			return false;
		}
		BlockPos below = feet.below();
		BlockState ground = level.getBlockState(below);
		if (!ground.isFaceSturdy(level, below, Direction.UP) || !ground.getFluidState().isEmpty()
			|| ground.is(net.minecraft.tags.BlockTags.LEAVES)) {
			return false;
		}
		if (!anyFloor && !ground.is(ZombieSpawner.SPAWNABLE_ON)) {
			return false;
		}
		return isClear(level, feet) && isClear(level, feet.above());
	}

	private static boolean isClear(ServerLevel level, BlockPos pos) {
		BlockState state = level.getBlockState(pos);
		return state.getCollisionShape(level, pos).isEmpty() && state.getFluidState().isEmpty();
	}

	private static @Nullable BlockPos findCaveFloor(ServerLevel level, LevelChunk chunk, List<ServerPlayer> players) {
		RandomSource random = level.getRandom();
		ChunkPos pos = chunk.getPos();
		int bottom = level.getMinY() + 6;
		for (int attempt = 0; attempt < 16; attempt++) {
			int x = pos.getMinBlockX() + random.nextInt(16);
			int z = pos.getMinBlockZ() + random.nextInt(16);
			int top = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z) - 12;
			if (top <= bottom) {
				continue;
			}
			int y = Mth.nextInt(random, bottom, top);
			for (int dy = 0; dy < 12; dy++) {
				BlockPos feet = new BlockPos(x, y - dy, z);
				if (ZombieSpawner.isValidSpot(level, feet) && !level.canSeeSky(feet)
					&& level.getBrightness(LightLayer.BLOCK, feet) <= 7
					&& !nearPlayer(players, x + 0.5, z + 0.5, DeadwakeConfig.get().populationMinDistance)) {
					return feet;
				}
			}
		}
		return null;
	}

	private static boolean nearPlayer(List<ServerPlayer> players, double x, double z, double dist) {
		for (ServerPlayer player : players) {
			double dx = player.getX() - x;
			double dz = player.getZ() - z;
			if (dx * dx + dz * dz < dist * dist) {
				return true;
			}
		}
		return false;
	}

	/** A resident died: its home region has one fewer. */
	public static void afterDeath(LivingEntity entity, DamageSource source) {
		if (entity instanceof Zombie zombie && entity.level() instanceof ServerLevel level) {
			Long home = zombie.getAttached(HOME);
			if (home != null) {
				Region region = regions(level).regions.get(home);
				if (region != null) {
					region.alive = Math.max(0, region.alive - 1);
				}
			}
		}
	}

	/** Zombies within a radius of a player (for the day panel). */
	public static int nearby(ServerPlayer player, double radius) {
		return ZombieSpawner.countZombies((ServerLevel) player.level(), player.position(), radius);
	}

	/** For tests and the debug command: forget which chunks near a spot were populated. */
	public static List<ChunkPos> forgetAround(ServerLevel level, BlockPos center, int chunks) {
		List<ChunkPos> forgotten = new ArrayList<>();
		ChunkPos c = ChunkPos.containing(center);
		for (int dx = -chunks; dx <= chunks; dx++) {
			for (int dz = -chunks; dz <= chunks; dz++) {
				LevelChunk chunk = level.getChunkSource().getChunkNow(c.x() + dx, c.z() + dz);
				if (chunk != null) {
					chunk.removeAttached(POPULATED);
					forgotten.add(chunk.getPos());
				}
			}
		}
		return forgotten;
	}

	public static Vec3 regionCenter(long key) {
		return new Vec3((ChunkPos.getX(key) << 6) + 32.0, 0.0, (ChunkPos.getZ(key) << 6) + 32.0);
	}
}
