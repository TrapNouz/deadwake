package io.github.trapnouz.deadwake.airdrop;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.github.trapnouz.deadwake.Deadwake;
import io.github.trapnouz.deadwake.config.DeadwakeConfig;
import io.github.trapnouz.deadwake.difficulty.Threat;
import io.github.trapnouz.deadwake.noise.NoiseSystem;
import io.github.trapnouz.deadwake.registry.ModSounds;
import io.github.trapnouz.deadwake.spawn.Population;
import io.github.trapnouz.deadwake.spawn.WanderingHordes;
import io.github.trapnouz.deadwake.spawn.ZombieSpawner;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.fabricmc.fabric.api.object.builder.v1.block.entity.FabricBlockEntityTypeBuilder;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Registry;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * Airdrops: every few days, in daylight, a cargo plane flies over and drops a supply crate on a
 * parachute, somewhere 120 to 300 blocks from a player. You hear the plane coming, you're told
 * roughly where it came down, and a tall column of smoke rises from it for several minutes. The
 * crate holds supplies: medicine, food, armour and weapons, tools and materials. But the landing
 * is loud: the dead in earshot head for it, and a few are already round it when you get there.
 */
public final class Airdrops {
	public static final ResourceKey<Block> CRATE_KEY = ResourceKey.create(Registries.BLOCK, Deadwake.id("supply_crate"));
	public static final Block CRATE = Registry.register(BuiltInRegistries.BLOCK, CRATE_KEY,
		new SupplyCrateBlock(BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_GREEN).strength(2.5F).sound(SoundType.WOOD).ignitedByLava()
			.setId(CRATE_KEY)));
	public static final Item CRATE_ITEM = Registry.register(BuiltInRegistries.ITEM, Deadwake.id("supply_crate"),
		new BlockItem(CRATE, new Item.Properties().setId(ResourceKey.create(Registries.ITEM, Deadwake.id("supply_crate"))).useBlockDescriptionPrefix()));
	public static final BlockEntityType<SupplyCrateBlockEntity> CRATE_ENTITY = Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE,
		Deadwake.id("supply_crate"), FabricBlockEntityTypeBuilder.create(SupplyCrateBlockEntity::new, CRATE).build());

	public static final ResourceKey<EntityType<?>> PLANE_KEY = ResourceKey.create(Registries.ENTITY_TYPE, Deadwake.id("cargo_plane"));
	public static final EntityType<AirdropPlane> PLANE = Registry.register(BuiltInRegistries.ENTITY_TYPE, PLANE_KEY,
		EntityType.Builder.<AirdropPlane>of(AirdropPlane::new, MobCategory.MISC).sized(8.0F, 3.0F).clientTrackingRange(24).updateInterval(2)
			.noLootTable().noSave().build(PLANE_KEY));
	public static final ResourceKey<EntityType<?>> FALLING_KEY = ResourceKey.create(Registries.ENTITY_TYPE, Deadwake.id("falling_crate"));
	public static final EntityType<FallingCrate> FALLING_CRATE = Registry.register(BuiltInRegistries.ENTITY_TYPE, FALLING_KEY,
		EntityType.Builder.<FallingCrate>of(FallingCrate::new, MobCategory.MISC).sized(1.0F, 1.0F).clientTrackingRange(16).updateInterval(1)
			.noLootTable().noSave().build(FALLING_KEY));

	public static final ResourceKey<LootTable> LOOT = ResourceKey.create(Registries.LOOT_TABLE, Deadwake.id("chests/supply_drop"));

	/** How high over the ground the crate is let go. */
	private static final int DROP_HEIGHT = 60;
	/** How long the smoke rises (ticks): about six minutes. */
	public static final int SMOKE_TICKS = 7200;

	/** A crate on its way down, or landed and smoking. */
	public record Drop(BlockPos pos, long landAt, boolean landed, long smokeUntil) {
		static final Codec<Drop> CODEC = RecordCodecBuilder.create(i -> i.group(
			BlockPos.CODEC.fieldOf("pos").forGetter(Drop::pos),
			Codec.LONG.fieldOf("land_at").forGetter(Drop::landAt),
			Codec.BOOL.fieldOf("landed").forGetter(Drop::landed),
			Codec.LONG.fieldOf("smoke_until").forGetter(Drop::smokeUntil)
		).apply(i, Drop::new));
	}

	/** When the next drop comes (clock time; -1 until planned), and the drops still smoking. */
	public record State(long next, List<Drop> drops) {
		static final Codec<State> CODEC = RecordCodecBuilder.create(i -> i.group(
			Codec.LONG.fieldOf("next").forGetter(State::next),
			Drop.CODEC.listOf().fieldOf("drops").forGetter(State::drops)
		).apply(i, State::new));
	}

	public static final AttachmentType<State> STATE = AttachmentRegistry.<State>builder()
		.persistent(State.CODEC)
		.buildAndRegister(Deadwake.id("airdrops"));

	private Airdrops() {
	}

	public static void init() {
		CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.FUNCTIONAL_BLOCKS).register(output -> output.accept(CRATE_ITEM));
	}

	public static State state(ServerLevel level) {
		State s = level.getAttached(STATE);
		return s == null ? new State(-1, List.of()) : s;
	}

	private static void save(ServerLevel level, State state) {
		level.setAttached(STATE, state);
	}

	// ------------------------------------------------------------------ the schedule

	public static void onLevelTick(ServerLevel level) {
		if (level.dimension() != Level.OVERWORLD) {
			return;
		}
		long time = level.getGameTime();
		if (time % 10 == 3) {
			smoke(level);
		}
		if (time % 20 != 13) {
			return;
		}
		State state = state(level);
		// Crates whose fall nobody watched (or that were left mid-air) come down on time.
		for (Drop drop : state.drops()) {
			if (!drop.landed() && time > drop.landAt() + 40) {
				land(level, drop.pos());
				state = state(level);
			} else {
				showFalling(level, drop, time);
			}
		}
		// Smoke that has burnt out is forgotten.
		List<Drop> live = state.drops().stream().filter(d -> !d.landed() || d.smokeUntil() > time).toList();
		if (live.size() != state.drops().size()) {
			state = new State(state.next(), live);
			save(level, state);
		}
		DeadwakeConfig config = DeadwakeConfig.get();
		if (!config.airdrops) {
			return;
		}
		long clock = level.getServer().overworld().getOverworldClockTime();
		if (state.next() < 0) {
			save(level, new State(plan(level.getRandom(), clock, true), state.drops()));
			return;
		}
		if (clock < state.next()) {
			return;
		}
		List<ServerPlayer> players = level.players().stream().filter(p -> !p.isSpectator() && p.isAlive()).toList();
		if (players.isEmpty()) {
			return;
		}
		start(level, players.get(level.getRandom().nextInt(players.size())));
		State now = state(level);
		save(level, new State(plan(level.getRandom(), clock, false), now.drops()));
	}

	/** When the next drop comes: some time between 09:00 and 17:00, every few days (the first from day 2). */
	public static long plan(RandomSource random, long clock, boolean first) {
		DeadwakeConfig config = DeadwakeConfig.get();
		long day = clock / 24000L + 1;
		long targetDay = first ? Math.max(day, config.airdropFirstDay) : day + config.airdropEveryDays;
		long hour = 3000 + random.nextInt(8000);   // 09:00 to 17:00
		long at = (targetDay - 1) * 24000L + hour;
		return at <= clock ? at + 24000L * Math.max(1, config.airdropEveryDays) : at;
	}

	// ------------------------------------------------------------------ a drop

	/** Sends the plane over a player and drops a crate somewhere out from them. Returns where. */
	public static @Nullable BlockPos start(ServerLevel level, ServerPlayer player) {
		DeadwakeConfig config = DeadwakeConfig.get();
		RandomSource random = level.getRandom();
		BlockPos target = null;
		double angle = 0;
		for (int attempt = 0; attempt < 12 && target == null; attempt++) {
			angle = random.nextDouble() * Math.PI * 2;
			double dist = config.airdropMinDistance + random.nextDouble() * (config.airdropMaxDistance - config.airdropMinDistance);
			target = landingSpot(level, Mth.floor(player.getX() + Math.cos(angle) * dist), Mth.floor(player.getZ() + Math.sin(angle) * dist));
		}
		if (target == null) {
			return null;
		}
		Vec3 heading = new Vec3(Math.cos(angle), 0, Math.sin(angle));
		flyOver(level, player, heading);
		long time = level.getGameTime();
		double distance = Math.sqrt(target.distToCenterSqr(player.position()));
		long fall = Math.round(DROP_HEIGHT / FallingCrate.SINK);
		if (level.isPositionEntityTicking(target)) {
			// Close enough to watch: it comes down on its parachute.
			parachute(level, target, DROP_HEIGHT);
		}
		State state = state(level);
		List<Drop> drops = new ArrayList<>(state.drops());
		drops.add(new Drop(target, time + fall, false, 0));
		save(level, new State(state.next(), drops));
		String direction = WanderingHordes.compass(heading);
		Component message = Component.translatable("message.deadwake.airdrop", direction, (int) Math.round(distance / 10.0) * 10)
			.withStyle(ChatFormatting.GOLD);
		for (ServerPlayer p : level.players()) {
			p.sendOverlayMessage(message);
		}
		return target;
	}

	/** A crate on its parachute, this high over where it lands. */
	private static void parachute(ServerLevel level, BlockPos target, double height) {
		FallingCrate crate = new FallingCrate(FALLING_CRATE, level);
		crate.target(target);
		crate.setPos(target.getX() + 0.5, target.getY() + height, target.getZ() + 0.5);
		level.addFreshEntity(crate);
	}

	/**
	 * A drop still in the air over ground that has just come into range (a player walking towards it,
	 * or the area loading late): its crate appears on its parachute at the height it has fallen to.
	 */
	private static void showFalling(ServerLevel level, Drop drop, long time) {
		long left = drop.landAt() - time;
		if (drop.landed() || left < 20 || !level.isPositionEntityTicking(drop.pos())) {
			return;
		}
		AABB column = new AABB(drop.pos()).inflate(4, 0, 4).expandTowards(0, DROP_HEIGHT + 8, 0);
		if (level.getEntitiesOfClass(FallingCrate.class, column).isEmpty()) {
			parachute(level, drop.pos(), Math.min(DROP_HEIGHT, left * FallingCrate.SINK));
		}
	}

	/** The plane: in from behind the player and over them, heading the way the crate fell. */
	private static void flyOver(ServerLevel level, ServerPlayer player, Vec3 heading) {
		AirdropPlane plane = new AirdropPlane(PLANE, level);
		Vec3 start = player.position();
		for (double back = 140; back >= 30; back -= 10) {
			Vec3 at = player.position().subtract(heading.scale(back));
			if (level.isPositionEntityTicking(BlockPos.containing(at))) {
				start = at;
				break;
			}
		}
		int ground = level.getHeight(Heightmap.Types.MOTION_BLOCKING, Mth.floor(player.getX()), Mth.floor(player.getZ()));
		plane.setPos(start.x, Math.max(ground, player.getY()) + 80, start.z);
		plane.fly(heading);
		level.addFreshEntity(plane);
	}

	/** Dry, open ground to land on near a column (not water, not in a tree), or null. */
	static @Nullable BlockPos landingSpot(ServerLevel level, int x, int z) {
		// Loads the chunk there if it isn't (once, for the landing).
		level.getChunk(x >> 4, z >> 4);
		for (int i = 0; i < 6; i++) {
			int px = x + (i == 0 ? 0 : level.getRandom().nextInt(17) - 8);
			int pz = z + (i == 0 ? 0 : level.getRandom().nextInt(17) - 8);
			BlockPos top = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING, new BlockPos(px, 0, pz));
			BlockState below = level.getBlockState(top.below());
			if (below.getFluidState().isEmpty() && below.isFaceSturdy(level, top.below(), Direction.UP)
				&& !below.is(net.minecraft.tags.BlockTags.LEAVES) && level.getBlockState(top).isAir()) {
				return top;
			}
		}
		return null;
	}

	/**
	 * The crate touches down: it becomes a crate block full of supplies, with a heavy thud and a cloud
	 * of dust; the noise carries; and a few of the dead are drawn to it.
	 */
	public static void land(ServerLevel level, BlockPos pos) {
		State state = state(level);
		List<Drop> drops = new ArrayList<>();
		boolean known = false;
		for (Drop d : state.drops()) {
			if (d.pos().equals(pos) && !d.landed()) {
				known = true;
				drops.add(new Drop(pos, d.landAt(), true, level.getGameTime() + SMOKE_TICKS));
			} else {
				drops.add(d);
			}
		}
		if (!known) {
			drops.add(new Drop(pos, level.getGameTime(), true, level.getGameTime() + SMOKE_TICKS));
		}
		save(level, new State(state.next(), drops));
		level.getChunk(pos.getX() >> 4, pos.getZ() >> 4);
		RandomSource random = level.getRandom();
		BlockState crate = CRATE.defaultBlockState().setValue(SupplyCrateBlock.FACING, Direction.Plane.HORIZONTAL.getRandomDirection(random));
		level.setBlockAndUpdate(pos, crate);
		if (level.getBlockEntity(pos) instanceof SupplyCrateBlockEntity entity) {
			entity.setLootTable(LOOT, random.nextLong());
		}
		Vec3 at = Vec3.atBottomCenterOf(pos);
		level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, level.getBlockState(pos.below())), at.x, at.y + 0.1, at.z, 40, 0.8, 0.1, 0.8, 0.15);
		level.sendParticles(ParticleTypes.POOF, at.x, at.y + 0.3, at.z, 12, 0.6, 0.2, 0.6, 0.02);
		level.playSound(null, at.x, at.y, at.z, ModSounds.CRATE_LAND.value(), SoundSource.BLOCKS, 4.0F, 0.9F + random.nextFloat() * 0.2F);
		DeadwakeConfig config = DeadwakeConfig.get();
		NoiseSystem.loudNoise(level, at, config.airdropNoiseRadius, 0.2);
		WanderingHordes.attract(level, at, config.airdropNoiseRadius * 1.5);
		gather(level, pos);
	}

	/** A few of the dead were nearby and heard it come down: they're round it now. */
	private static void gather(ServerLevel level, BlockPos crate) {
		DeadwakeConfig config = DeadwakeConfig.get();
		if (config.airdropGuards <= 0 || level.getDifficulty() == net.minecraft.world.Difficulty.PEACEFUL) {
			return;
		}
		RandomSource random = level.getRandom();
		double day = Threat.exactDay(level.getServer().overworld().getOverworldClockTime());
		int count = (int) Math.round(config.airdropGuards * Population.growth(day)) + random.nextInt(3);
		for (int i = 0; i < count; i++) {
			double a = random.nextDouble() * Math.PI * 2;
			double d = 8 + random.nextDouble() * 14;
			int x = Mth.floor(crate.getX() + Math.cos(a) * d);
			int z = Mth.floor(crate.getZ() + Math.sin(a) * d);
			BlockPos spot = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, new BlockPos(x, 0, z));
			for (Zombie zombie : ZombieSpawner.spawnGroup(level, spot, 1, false, 20)) {
				NoiseSystem.investigate(zombie, crate, level.getGameTime() + 1200);
				if (Population.enabled()) {
					Population.makeResident(zombie, Population.regions(level).get(Population.regionKey(spot.getX(), spot.getZ()),
						level.getServer().overworld().getOverworldClockTime()), false);
				}
			}
		}
	}

	/** A tall column of smoke over every crate that's still smoking, seen from far away. */
	private static void smoke(ServerLevel level) {
		State state = state(level);
		long time = level.getGameTime();
		for (Drop drop : state.drops()) {
			if (!drop.landed() || drop.smokeUntil() < time) {
				continue;
			}
			Vec3 at = Vec3.atBottomCenterOf(drop.pos()).add(0, 1.1, 0);
			for (ServerPlayer player : level.players()) {
				if (player.distanceToSqr(at) < 600.0 * 600.0) {
					level.sendParticles(player, ParticleTypes.CAMPFIRE_SIGNAL_SMOKE, true, true, at.x, at.y, at.z, 2, 0.15, 0.1, 0.15, 0.03);
				}
			}
		}
	}

	public static void clear() {
		// Nothing kept outside the world.
	}
}
