package io.github.trapnouz.deadwake.bunker;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.github.trapnouz.deadwake.Deadwake;
import io.github.trapnouz.deadwake.config.DeadwakeConfig;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.RandomizableContainer;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.Relative;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ButtonBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.level.storage.LevelData;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.phys.AABB;
import org.jetbrains.annotations.Nullable;

import java.util.EnumSet;
import java.util.List;

/**
 * The abandoned bunker a new world starts in: a concrete room nine blocks under the ground near the
 * world spawn, reached by a ladder up to a trapdoor in a concrete hatch, inside a walled yard. It was left in a hurry:
 * the lights are broken and their glass lies shattered on the floor, there are cobwebs in the corners,
 * a couple of bunks and some supplies. Players start in it, and come back to it when they die with
 * no bed of their own. It's a safe zone: no zombie appears within {@code bunkerSafeRadius} blocks of
 * it, any hostile mob that gets inside is put back out, and a breacher can't break its walls.
 */
public final class Bunker {
	public static final ResourceKey<Block> GLASS_KEY = ResourceKey.create(Registries.BLOCK, Deadwake.id("shattered_glass"));
	public static final Block SHATTERED_GLASS = Registry.register(BuiltInRegistries.BLOCK, GLASS_KEY,
		new ShatteredGlassBlock(BlockBehaviour.Properties.of().mapColor(MapColor.NONE).strength(0.1F).sound(SoundType.GLASS).noOcclusion()
			.pushReaction(PushReaction.POPPED).setId(GLASS_KEY)));
	public static final Item SHATTERED_GLASS_ITEM = Registry.register(BuiltInRegistries.ITEM, Deadwake.id("shattered_glass"),
		new BlockItem(SHATTERED_GLASS, new Item.Properties().setId(ResourceKey.create(Registries.ITEM, Deadwake.id("shattered_glass"))).useBlockDescriptionPrefix()));
	public static final ResourceKey<LootTable> LOOT = ResourceKey.create(Registries.LOOT_TABLE, Deadwake.id("chests/bunker"));

	/** Where the bunker is: the middle of its floor, and the cell at the top of its ladder (in the hatch house). */
	public record Site(BlockPos center, BlockPos hatch) {
		public static final Codec<Site> CODEC = RecordCodecBuilder.create(i -> i.group(
			BlockPos.CODEC.fieldOf("center").forGetter(Site::center),
			BlockPos.CODEC.fieldOf("hatch").forGetter(Site::hatch)
		).apply(i, Site::new));

		/** Where a player is put: in the room, facing the ladder. */
		public BlockPos spawn() {
			return this.center.south();
		}

		/** Outside, on the ground beyond the hatch house and clear of the room below: where anything hostile found inside is put. */
		public BlockPos outside() {
			return this.hatch.north(4);
		}

		/** The room and its walls, the ladder shaft, the hatch and the walled yard round it. */
		public AABB shell() {
			return new AABB(Math.min(this.center.getX() - HALF - 1, this.hatch.getX() - YARD), this.center.getY() - 1,
				Math.min(this.center.getZ() - HALF - 1, this.hatch.getZ() - YARD),
				Math.max(this.center.getX() + HALF + 2, this.hatch.getX() + YARD + 1), this.hatch.getY() + 4,
				Math.max(this.center.getZ() + HALF + 2, this.hatch.getZ() + YARD + 1));
		}

		/** The room, inside its walls. */
		public AABB room() {
			return new AABB(this.center.getX() - HALF, this.center.getY(), this.center.getZ() - HALF,
				this.center.getX() + HALF + 1, this.center.getY() + HEIGHT, this.center.getZ() + HALF + 1);
		}

		/** The ladder shaft up to the hatch house. */
		public AABB shaft() {
			return new AABB(this.hatch.getX(), this.center.getY(), this.hatch.getZ(), this.hatch.getX() + 1, this.hatch.getY() + 3, this.hatch.getZ() + 1);
		}

		/** The yard inside the wall round the hatch (in a bunker built by 4.8, its entrance room). */
		public AABB yard() {
			return new AABB(this.hatch.getX() - YARD + 1, this.hatch.getY(), this.hatch.getZ() - YARD + 1, this.hatch.getX() + YARD,
				this.hatch.getY() + 3, this.hatch.getZ() + YARD);
		}

		/** Inside: the room, the shaft or the yard (separate boxes, not the ground between them). */
		public boolean inside(double x, double y, double z) {
			return this.room().contains(x, y, z) || this.shaft().contains(x, y, z) || this.yard().contains(x, y, z);
		}

		boolean contains(BlockPos pos) {
			return this.shell().contains(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5);
		}
	}

	/** The world's bunker, on the overworld (saved with it). */
	public static final AttachmentType<Site> SITE = AttachmentRegistry.<Site>builder()
		.persistent(Site.CODEC)
		.buildAndRegister(Deadwake.id("bunker"));
	/** Whether a player has been put in the bunker on first joining (kept through death). */
	public static final AttachmentType<Boolean> ARRIVED = AttachmentRegistry.<Boolean>builder()
		.persistent(Codec.BOOL)
		.copyOnDeath()
		.buildAndRegister(Deadwake.id("bunker_arrived"));

	/** Half the room's width: it is 9 by 9 inside, 3 high. */
	static final int HALF = 4;
	static final int HEIGHT = 3;
	/** The wall round the hatch stands this many blocks out from it; the ground is levelled one block further. */
	static final int YARD = 3;
	/** How deep the floor is under the ground. */
	static final int DEPTH = 10;
	/** A new world is one that has run less than this (ticks) when the server starts. */
	static final long NEW_WORLD_TICKS = 1200;

	private Bunker() {
	}

	public static void init() {
		CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.BUILDING_BLOCKS).register(output -> output.accept(SHATTERED_GLASS_ITEM));
		ServerLifecycleEvents.SERVER_STARTED.register(server -> {
			ServerLevel level = server.overworld();
			Site existing = site(level);
			if (existing != null) {
				repairOldEntrance(level, existing);
			}
			if (DeadwakeConfig.get().bunkerSpawn && existing == null && level.getGameTime() < NEW_WORLD_TICKS) {
				Site site = build(level, level.getRespawnData().pos());
				if (site != null) {
					level.setRespawnData(LevelData.RespawnData.of(Level.OVERWORLD, site.spawn(), 180.0F, 0.0F));
				}
			}
		});
		ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
			ServerPlayer player = handler.player;
			Site site = site(server.overworld());
			if (site != null && !Boolean.TRUE.equals(player.getAttached(ARRIVED))) {
				player.setAttached(ARRIVED, true);
				putInside(player, site);
			}
		});
		ServerPlayerEvents.AFTER_RESPAWN.register((oldPlayer, newPlayer, alive) -> {
			Site site = site(newPlayer.level().getServer().overworld());
			// Died with no bed or anchor of their own: back to the bunker.
			if (!alive && site != null && newPlayer.getRespawnConfig() == null) {
				putInside(newPlayer, site);
			}
		});
	}

	public static @Nullable Site site(ServerLevel level) {
		return level.getServer().overworld().getAttached(SITE);
	}

	/** No zombie is placed within this many blocks of the bunker. */
	public static boolean isSafe(ServerLevel level, int x, int z) {
		Site site = site(level);
		if (site == null || level.dimension() != Level.OVERWORLD) {
			return false;
		}
		int radius = DeadwakeConfig.get().bunkerSafeRadius;
		double dx = x + 0.5 - site.center().getX();
		double dz = z + 0.5 - site.center().getZ();
		return dx * dx + dz * dz < (double) radius * radius;
	}

	/** Part of the bunker's walls, shaft or hatch house: a breacher can't break it. */
	public static boolean isProtected(ServerLevel level, BlockPos pos) {
		Site site = site(level);
		return site != null && level.dimension() == Level.OVERWORLD && site.contains(pos);
	}

	/** Whether a position is inside the bunker (in the room, the shaft or the hatch house). */
	public static boolean isInside(ServerLevel level, double x, double y, double z) {
		Site site = site(level);
		return site != null && level.dimension() == Level.OVERWORLD && site.inside(x, y, z);
	}

	public static void putInside(ServerPlayer player, Site site) {
		BlockPos spawn = site.spawn();
		player.teleportTo(player.level().getServer().overworld(), spawn.getX() + 0.5, spawn.getY(), spawn.getZ() + 0.5,
			EnumSet.noneOf(Relative.class), 180.0F, 0.0F, true);
	}

	/** Once a second: anything hostile that got inside is put back out by the door, and forgets who it was after. */
	public static void onLevelTick(ServerLevel level) {
		if (level.dimension() != Level.OVERWORLD || level.getGameTime() % 20 != 7) {
			return;
		}
		Site site = site(level);
		if (site == null) {
			return;
		}
		List<Mob> intruders = new java.util.ArrayList<>();
		for (AABB box : List.of(site.room(), site.shaft(), site.yard())) {
			intruders.addAll(level.getEntitiesOfClass(Mob.class, box.inflate(0.3), mob -> mob instanceof Enemy && mob.isAlive() && !intruders.contains(mob)));
		}
		BlockPos out = site.outside();
		int ground = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, out.getX(), out.getZ());
		for (Mob mob : intruders) {
			mob.setTarget(null);
			mob.getNavigation().stop();
			mob.teleportTo(out.getX() + 0.5, ground, out.getZ() + 0.5);
		}
	}

	// ------------------------------------------------------------------ building it

	/**
	 * Builds a bunker near {@code near}: under the first patch of dry, solid ground found spiralling
	 * out from it. Returns where, or null if no ground was found (all water, say).
	 */
	public static @Nullable Site build(ServerLevel level, BlockPos near) {
		BlockPos ground = findGround(level, near);
		if (ground == null) {
			Deadwake.LOGGER.warn("No dry ground near {} for the bunker; the world starts without one", near);
			return null;
		}
		// As deep as the ground allows (a flat world has only a few blocks above the bottom).
		int floor = Math.max(level.getMinY() + 2, ground.getY() - DEPTH);
		BlockPos center = new BlockPos(ground.getX(), floor, ground.getZ());
		// The ladder comes down in the north-east corner of the room.
		int sx = center.getX() + 3;
		int sz = center.getZ() - HALF;
		int surface = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, sx, sz);
		BlockPos hatch = new BlockPos(sx, Math.max(surface, floor + HEIGHT + 2), sz);
		Site site = new Site(center, hatch);
		RandomSource random = RandomSource.create(level.getSeed() ^ center.asLong());
		room(level, center, random);
		shaft(level, center, hatch);
		hatchHouse(level, hatch);
		furnish(level, center, random);
		level.setAttached(SITE, site);
		Deadwake.LOGGER.info("Built the abandoned bunker at {} (hatch at {})", center, hatch);
		return site;
	}

	private static @Nullable BlockPos findGround(ServerLevel level, BlockPos near) {
		for (int r = 0; r <= 48; r += 4) {
			for (int i = 0; i < Math.max(1, r * 2); i++) {
				double angle = Math.PI * 2 * i / Math.max(1, r * 2);
				int x = near.getX() + (int) Math.round(Math.cos(angle) * r);
				int z = near.getZ() + (int) Math.round(Math.sin(angle) * r);
				level.getChunk(x >> 4, z >> 4);
				int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
				BlockState top = level.getBlockState(new BlockPos(x, y - 1, z));
				if (top.getFluidState().isEmpty() && top.isSolid()) {
					return new BlockPos(x, y, z);
				}
			}
		}
		return null;
	}

	private static void set(ServerLevel level, BlockPos pos, BlockState state) {
		level.setBlock(pos, state, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
	}

	/** Old, worn stone: mostly plain bricks, some cracked, some mossy. */
	private static BlockState wall(RandomSource random) {
		float r = random.nextFloat();
		return (r < 0.6F ? Blocks.STONE_BRICKS : r < 0.82F ? Blocks.CRACKED_STONE_BRICKS : Blocks.MOSSY_STONE_BRICKS).defaultBlockState();
	}

	private static void room(ServerLevel level, BlockPos c, RandomSource random) {
		for (int x = -HALF - 1; x <= HALF + 1; x++) {
			for (int z = -HALF - 1; z <= HALF + 1; z++) {
				for (int y = -1; y <= HEIGHT; y++) {
					BlockPos pos = c.offset(x, y, z);
					boolean edge = Math.abs(x) == HALF + 1 || Math.abs(z) == HALF + 1;
					if (y == -1) {
						float r = random.nextFloat();
						set(level, pos, (edge ? wall(random) : r < 0.6F ? Blocks.POLISHED_ANDESITE.defaultBlockState()
							: r < 0.85F ? Blocks.STONE_BRICKS.defaultBlockState() : Blocks.CRACKED_STONE_BRICKS.defaultBlockState()));
					} else if (y == HEIGHT) {
						set(level, pos, edge || random.nextFloat() < 0.15F ? wall(random) : Blocks.SMOOTH_STONE.defaultBlockState());
					} else if (edge) {
						set(level, pos, wall(random));
					} else {
						set(level, pos, Blocks.AIR.defaultBlockState());
					}
				}
			}
		}
	}

	private static void shaft(ServerLevel level, BlockPos c, BlockPos hatch) {
		BlockState ladder = Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, Direction.SOUTH);
		RandomSource random = RandomSource.create(hatch.asLong());
		// Up to just under the trapdoor in the hatch.
		for (int y = c.getY(); y < hatch.getY(); y++) {
			BlockPos cell = new BlockPos(hatch.getX(), y, hatch.getZ());
			if (y > c.getY() + HEIGHT - 1 && y < hatch.getY()) {
				// Above the room, the shaft is lined with brick all round.
				for (int dx = -1; dx <= 1; dx++) {
					for (int dz = -1; dz <= 1; dz++) {
						if (dx != 0 || dz != 0) {
							set(level, cell.offset(dx, 0, dz), wall(random));
						}
					}
				}
			}
			set(level, cell, ladder);
		}
	}

	/**
	 * The hatch: a squat concrete collar standing a block proud of a levelled patch of ground, with a
	 * wooden trapdoor on top over the ladder (an open trapdoor right above a ladder climbs like one),
	 * inside a ring of stone wall with a fence gate. The dead can't jump the wall or open the gate.
	 */
	private static void hatchHouse(ServerLevel level, BlockPos hatch) {
		RandomSource random = RandomSource.create(hatch.asLong() * 31);
		int top = hatch.getY();
		levelGround(level, hatch, random);

		// The collar, on a stone brick footing, clear above.
		for (int dx = -1; dx <= 1; dx++) {
			for (int dz = -1; dz <= 1; dz++) {
				BlockPos column = hatch.offset(dx, 0, dz);
				for (int y = 1; y <= 4; y++) {
					set(level, column.above(y), Blocks.AIR.defaultBlockState());
				}
				if (dx != 0 || dz != 0) {
					set(level, column.below(), Blocks.STONE_BRICKS.defaultBlockState());
					set(level, column, Blocks.CONCRETE.gray().defaultBlockState());
				}
			}
		}
		set(level, hatch, Blocks.SPRUCE_TRAPDOOR.defaultBlockState().setValue(TrapDoorBlock.FACING, Direction.SOUTH)
			.setValue(TrapDoorBlock.HALF, Half.TOP));
		set(level, hatch.offset(1, 1, -1), Blocks.LANTERN.defaultBlockState());

		// The wall round it, two high at the corners with lanterns, and a gate on the south side.
		List<BlockPos> ring = new java.util.ArrayList<>();
		for (int dx = -YARD; dx <= YARD; dx++) {
			for (int dz = -YARD; dz <= YARD; dz++) {
				if (Math.abs(dx) != YARD && Math.abs(dz) != YARD) {
					continue;
				}
				BlockPos pos = new BlockPos(hatch.getX() + dx, top, hatch.getZ() + dz);
				if (dx == 0 && dz == YARD) {
					set(level, pos, Blocks.SPRUCE_FENCE_GATE.defaultBlockState().setValue(FenceGateBlock.FACING, Direction.SOUTH));
				} else {
					set(level, pos, (random.nextFloat() < 0.3F ? Blocks.MOSSY_COBBLESTONE_WALL : Blocks.COBBLESTONE_WALL).defaultBlockState());
				}
				ring.add(pos);
				if (Math.abs(dx) == YARD && Math.abs(dz) == YARD) {
					set(level, pos.above(), Blocks.COBBLESTONE_WALL.defaultBlockState());
					ring.add(pos.above());
					if (dz < 0) {
						set(level, pos.above(2), Blocks.LANTERN.defaultBlockState());
					}
				}
			}
		}
		// Walls and the gate join up with their neighbours.
		for (BlockPos pos : ring) {
			set(level, pos, Block.updateFromNeighbourShapes(level.getBlockState(pos), level, pos));
		}
		stepsDown(level, hatch);
	}

	/**
	 * Walking straight out of the gate, wherever the ground falls away by more than a block, stone
	 * steps lead down, so you can always walk out and back in (the yard can stand higher than the land
	 * round it, or a flat world's bunker roof can stick up out of the ground).
	 */
	private static void stepsDown(ServerLevel level, BlockPos hatch) {
		BlockState step = Blocks.STONE_BRICK_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.NORTH);
		int surface = hatch.getY();
		for (int i = YARD + 1; i <= YARD + 16; i++) {
			int x = hatch.getX();
			int z = hatch.getZ() + i;
			int ground = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
			if (ground > surface + 1) {
				break;
			}
			if (ground >= surface - 1) {
				surface = ground;
				continue;
			}
			BlockPos pos = new BlockPos(x, surface - 2, z);
			if (!level.getBlockState(pos).canBeReplaced()) {
				break;
			}
			set(level, pos, step);
			set(level, pos.above(), Blocks.AIR.defaultBlockState());
			set(level, pos.above(2), Blocks.AIR.defaultBlockState());
			surface -= 1;
		}
	}

	/** Flattens the ground round the hatch to one level, out a block past the wall: hollows filled, humps cut away. */
	private static void levelGround(ServerLevel level, BlockPos hatch, RandomSource random) {
		int top = hatch.getY();
		int reach = YARD + 1;
		for (int dx = -reach; dx <= reach; dx++) {
			for (int dz = -reach; dz <= reach; dz++) {
				if (Math.abs(dx) <= 1 && Math.abs(dz) <= 1) {
					continue;
				}
				int x = hatch.getX() + dx;
				int z = hatch.getZ() + dz;
				int ground = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
				for (int y = ground; y < top - 1; y++) {
					set(level, new BlockPos(x, y, z), Blocks.DIRT.defaultBlockState());
				}
				for (int y = top; y <= Math.min(Math.max(ground, top + 3), top + 12); y++) {
					set(level, new BlockPos(x, y, z), Blocks.AIR.defaultBlockState());
				}
				boolean yard = Math.abs(dx) < YARD && Math.abs(dz) < YARD;
				float r = random.nextFloat();
				BlockState surface = yard ? (r < 0.45F ? Blocks.GRAVEL : r < 0.85F ? Blocks.COARSE_DIRT : Blocks.COBBLESTONE).defaultBlockState()
					: (r < 0.6F ? Blocks.COARSE_DIRT : Blocks.DIRT).defaultBlockState();
				set(level, new BlockPos(x, top - 1, z), surface);
			}
		}
	}

	/**
	 * Bunkers built before 4.8 had a one-block hatch house whose inside button wasn't wired to the
	 * door, so you couldn't get out. Put a button right beside the door on the inside.
	 */
	public static void repairOldEntrance(ServerLevel level, Site site) {
		BlockPos door = site.hatch().south();
		BlockPos spot = site.hatch().above();
		if (level.getBlockState(door).is(Blocks.IRON_DOOR) && level.getBlockState(spot).isAir() && level.getBlockState(spot.west()).isSolid()) {
			set(level, spot, Blocks.STONE_BUTTON.defaultBlockState().setValue(ButtonBlock.FACE, AttachFace.WALL).setValue(ButtonBlock.FACING, Direction.EAST));
			Deadwake.LOGGER.info("Repaired the bunker's door at {}: added a button inside", door);
		}
	}

	private static void furnish(ServerLevel level, BlockPos c, RandomSource random) {
		// Two bunks along the west wall.
		for (int x : new int[] {-3, -1}) {
			BlockState bed = Blocks.BED.gray().defaultBlockState().setValue(BedBlock.FACING, Direction.NORTH);
			set(level, c.offset(x, 0, 3), bed.setValue(BedBlock.PART, BedPart.FOOT));
			set(level, c.offset(x, 0, 2), bed.setValue(BedBlock.PART, BedPart.HEAD));
		}
		// Supplies and a work corner along the east wall.
		BlockPos chest = c.offset(HALF, 0, 3);
		set(level, chest, Blocks.CHEST.defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, Direction.WEST));
		RandomizableContainer.setBlockEntityLootTable(level, random, chest, LOOT);
		BlockPos barrel = c.offset(HALF, 0, 2);
		set(level, barrel, Blocks.BARREL.defaultBlockState().setValue(BlockStateProperties.FACING, Direction.UP));
		RandomizableContainer.setBlockEntityLootTable(level, random, barrel, LOOT);
		set(level, c.offset(HALF, 0, 1), Blocks.CRAFTING_TABLE.defaultBlockState());
		set(level, c.offset(HALF, 0, 0), Blocks.FURNACE.defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, Direction.WEST));
		set(level, c.offset(-HALF, 0, -1), Blocks.BOOKSHELF.defaultBlockState());
		set(level, c.offset(-HALF, 1, -1), Blocks.BOOKSHELF.defaultBlockState());
		set(level, c.offset(-HALF, 0, -2), Blocks.CHISELED_BOOKSHELF.defaultBlockState());
		// The lights: two still hang, the third came down and its glass is all over the floor.
		BlockState lantern = Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true);
		set(level, c.offset(-2, HEIGHT - 1, 1), lantern);
		set(level, c.offset(2, HEIGHT - 1, 2), lantern);
		set(level, c.offset(1, HEIGHT - 1, -2), Blocks.IRON_CHAIN.defaultBlockState());
		int[][] shards = {{1, -2}, {0, -2}, {1, -1}, {2, -3}, {0, -3}, {2, -1}, {-1, -2}, {1, -3}};
		for (int[] s : shards) {
			if (s == shards[0] || random.nextFloat() < 0.75F) {
				set(level, c.offset(s[0], 0, s[1]), SHATTERED_GLASS.defaultBlockState());
			}
		}
		for (int i = 0; i < 4; i++) {
			BlockPos spot = c.offset(random.nextInt(2 * HALF - 1) - HALF + 1, 0, random.nextInt(2 * HALF - 1) - HALF + 1);
			if (level.getBlockState(spot).isAir() && !spot.equals(c.south()) && !spot.equals(c)) {
				set(level, spot, SHATTERED_GLASS.defaultBlockState());
			}
		}
		// Cobwebs high in the corners (not the ladder's).
		set(level, c.offset(-HALF, HEIGHT - 1, -HALF), Blocks.COBWEB.defaultBlockState());
		set(level, c.offset(-HALF, HEIGHT - 1, HALF), Blocks.COBWEB.defaultBlockState());
		set(level, c.offset(HALF, HEIGHT - 1, HALF), Blocks.COBWEB.defaultBlockState());
		set(level, c.offset(-HALF + 1, HEIGHT - 1, -HALF), Blocks.COBWEB.defaultBlockState());
	}
}
