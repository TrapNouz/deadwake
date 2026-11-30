package io.github.trapnouz.deadwake.spawn;

import io.github.trapnouz.deadwake.Deadwake;
import io.github.trapnouz.deadwake.config.DeadwakeConfig;
import io.github.trapnouz.deadwake.difficulty.DayTracker;
import io.github.trapnouz.deadwake.registry.ModSounds;
import io.github.trapnouz.deadwake.zombie.ZombieTweaks;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import com.mojang.serialization.Codec;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Wandering hordes: now and then a big group of the dead appears together somewhere in the area
 * (sometimes close, sometimes far off) and roams it as one, drifting from place to place. They don't
 * know where you are; they come for you only if they get close enough to notice you.
 * <p>
 * The chance is fair: a horde can't follow too soon after the last one (a cooldown), the odds then
 * rise the longer it has been (so a quiet stretch never lasts forever), and the player hears them
 * from the direction they are in when they appear.
 */
public final class WanderingHordes {
	/** Which wandering horde a zombie belongs to (saved, so a horde regroups after a reload). */
	public static final AttachmentType<Integer> HORDE = AttachmentRegistry.<Integer>builder()
		.persistent(Codec.INT)
		.buildAndRegister(Deadwake.id("wandering_horde"));

	private static final int CHECK_INTERVAL = 200;

	/** A horde's shared destination. */
	public static final class Horde {
		public Vec3 destination;
		public long lastMoved;

		Horde(Vec3 destination) {
			this.destination = destination;
		}
	}

	private static final Map<Integer, Horde> HORDES = new HashMap<>();
	private static final Map<UUID, Long> LAST_HORDE = new HashMap<>();
	private static int nextId = 1;

	private WanderingHordes() {
	}

	public static void init() {
		// Loads the attachment type.
	}

	public static void onLevelTick(ServerLevel level) {
		DeadwakeConfig config = DeadwakeConfig.get();
		if (level.dimension() != Level.OVERWORLD || level.getGameTime() % CHECK_INTERVAL != 0 || !config.wanderingHordes
			|| level.getDifficulty() == Difficulty.PEACEFUL || !level.getGameRules().get(GameRules.SPAWN_MOBS)
			|| DayTracker.getDay(level.getServer()) < config.wanderingHordeStartDay) {
			return;
		}
		long now = level.getGameTime();
		for (ServerPlayer player : List.copyOf(level.players())) {
			if (player.isSpectator() || player.isCreative()) {
				continue;
			}
			long last = LAST_HORDE.computeIfAbsent(player.getUUID(), id -> now);
			if (level.getRandom().nextDouble() < chance(now - last, config)) {
				spawn(level, player, level.getRandom());
			}
		}
	}

	/**
	 * Chance per check: none during the cooldown after the last horde, then the configured rate per
	 * day, rising steadily the longer it has been.
	 */
	public static double chance(long sinceLast, DeadwakeConfig config) {
		if (sinceLast < config.wanderingHordeCooldownTicks) {
			return 0.0;
		}
		double base = config.wanderingHordesPerDay * CHECK_INTERVAL / 24000.0;
		double overdue = (sinceLast - config.wanderingHordeCooldownTicks) / 24000.0;
		return Math.min(1.0, base * (1.0 + overdue * 2.0));
	}

	/** Spawns a wandering horde somewhere around the player. Returns how many zombies there are in it. */
	public static int spawn(ServerLevel level, ServerPlayer player, RandomSource random) {
		DeadwakeConfig config = DeadwakeConfig.get();
		int min = config.wanderingHordeMinDistance;
		int max = config.wanderingHordeMaxDistance;
		// Anywhere from close by to far off, equally likely at every distance.
		int distance = Mth.nextInt(random, min, max);
		BlockPos center = ZombieSpawner.findSpawnPos(level, player, distance, distance + 6, false);
		if (center == null) {
			return 0;
		}
		int tier = DayTracker.getTierIndex(DayTracker.getDay(level.getServer()));
		int size = Mth.nextInt(random, 7 + tier * 2, 11 + tier * 4);
		List<Zombie> horde = ZombieSpawner.spawnGroup(level, center, size, true, Math.min(min, 24));
		if (horde.isEmpty()) {
			return 0;
		}
		int id = nextId++;
		HORDES.put(id, new Horde(pickDestination(level, Vec3.atBottomCenterOf(center), random, null)));
		for (Zombie zombie : horde) {
			zombie.setAttached(HORDE, id);
		}
		LAST_HORDE.put(player.getUUID(), level.getGameTime());
		warn(player, Vec3.atCenterOf(center), horde.size());
		Deadwake.LOGGER.info("A wandering horde of {} appeared {} blocks from {}", horde.size(), distance, player.getName().getString());
		return horde.size();
	}

	/** The player hears them, from their direction, and is told roughly where. */
	private static void warn(ServerPlayer player, Vec3 at, int size) {
		Vec3 toward = at.subtract(player.position());
		double distance = Math.sqrt(toward.x * toward.x + toward.z * toward.z);
		Vec3 dir = new Vec3(toward.x, 0, toward.z).normalize();
		Vec3 sound = player.getEyePosition().add(dir.scale(12));
		float volume = (float) Mth.clamp(1.6 - distance / 140.0, 0.4, 1.4);
		player.connection.send(new ClientboundSoundPacket(ModSounds.HORDE_DISTANT, SoundSource.HOSTILE, sound.x, sound.y, sound.z, volume, 1.0F,
			player.getRandom().nextLong()));
		String where = distance < 60 ? "close by" : distance < 100 ? "not far" : "in the distance";
		player.sendOverlayMessage(Component.literal("A horde is moving " + where + ", to the " + compass(dir) + "...")
			.withStyle(ChatFormatting.DARK_RED));
	}

	public static String compass(Vec3 dir) {
		double angle = Math.toDegrees(Math.atan2(dir.x, -dir.z));
		String[] names = {"north", "north-east", "east", "south-east", "south", "south-west", "west", "north-west"};
		return names[Math.floorMod((int) Math.round(angle / 45.0), 8)];
	}

	/** Somewhere 24 to 48 blocks on, mostly carrying on the way it was going. */
	private static Vec3 pickDestination(ServerLevel level, Vec3 from, RandomSource random, @Nullable Vec3 heading) {
		double angle = heading != null && heading.lengthSqr() > 0.01
			? Math.atan2(heading.z, heading.x) + (random.nextDouble() - 0.5) * Math.PI * 0.8
			: random.nextDouble() * Math.PI * 2;
		double dist = 24 + random.nextDouble() * 24;
		double x = from.x + Math.cos(angle) * dist;
		double z = from.z + Math.sin(angle) * dist;
		int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, Mth.floor(x), Mth.floor(z));
		return new Vec3(x, y, z);
	}

	/** The horde a zombie wanders with, if any (re-forming it after a reload). */
	public static @Nullable Horde hordeOf(Zombie zombie) {
		Integer id = zombie.getAttached(HORDE);
		if (id == null || !(zombie.level() instanceof ServerLevel level)) {
			return null;
		}
		nextId = Math.max(nextId, id + 1);
		return HORDES.computeIfAbsent(id, k -> new Horde(pickDestination(level, zombie.position(), zombie.getRandom(), null)));
	}

	/**
	 * Called as members walk: once the horde's middle has reached its destination, it picks the next
	 * one, so the whole group drifts on together.
	 */
	public static void update(Zombie member, Horde horde) {
		if (!(member.level() instanceof ServerLevel level) || level.getGameTime() - horde.lastMoved < 40) {
			return;
		}
		Integer id = member.getAttached(HORDE);
		List<Zombie> members = level.getEntitiesOfClass(Zombie.class, new AABB(member.blockPosition()).inflate(32),
			z -> ZombieTweaks.isAffected(z) && id.equals(z.getAttached(HORDE)));
		if (members.isEmpty()) {
			return;
		}
		Vec3 middle = Vec3.ZERO;
		for (Zombie z : members) {
			middle = middle.add(z.position());
		}
		middle = middle.scale(1.0 / members.size());
		double dx = horde.destination.x - middle.x;
		double dz = horde.destination.z - middle.z;
		if (dx * dx + dz * dz < 36) {
			horde.destination = pickDestination(level, middle, member.getRandom(), new Vec3(dx, 0, dz));
			horde.lastMoved = level.getGameTime();
		}
	}

	/** Where in the horde a member walks: its own spot around the destination, so they spread out. */
	public static Vec3 placeIn(Zombie member, Horde horde) {
		long bits = member.getUUID().getLeastSignificantBits();
		double ox = ((bits & 0xFF) / 255.0 - 0.5) * 9.0;
		double oz = (((bits >> 8) & 0xFF) / 255.0 - 0.5) * 9.0;
		return horde.destination.add(ox, 0, oz);
	}

	public static void clear() {
		HORDES.clear();
		LAST_HORDE.clear();
	}

	/** Test hook: forget when each player last had a horde. */
	public static void resetTimers() {
		LAST_HORDE.clear();
	}
}
