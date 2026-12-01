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
	/** When the zombie's horde breaks up (game time; saved with it). */
	public static final AttachmentType<Long> HORDE_UNTIL = AttachmentRegistry.<Long>builder()
		.persistent(Codec.LONG)
		.buildAndRegister(Deadwake.id("wandering_horde_until"));
	/** If every player is this far from a horde, the whole horde leaves at once. */
	private static final double LEAVE_DISTANCE = 160.0;

	private static final int CHECK_INTERVAL = 200;

	/** A horde's shared destination. */
	public static final class Horde {
		public Vec3 destination;
		public long lastMoved;
		public long until;
		public @Nullable UUID player;

		Horde(Vec3 destination, long until) {
			this.destination = destination;
			this.until = until;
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
		if (level.dimension() == Level.OVERWORLD && level.getGameTime() % CHECK_INTERVAL == 100) {
			upkeep(level);
		}
		DeadwakeConfig config = DeadwakeConfig.get();
		if (level.dimension() == Level.OVERWORLD && level.getGameTime() % 20 == 9) {
			firstNight(level, config);
		}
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
			// One at a time: never while this player's last one is still roaming.
			if (hasActiveHorde(player, now)) {
				continue;
			}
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

	/** The day-1 horde has come (saved with the world, so it comes once). */
	public static final AttachmentType<Boolean> FIRST_NIGHT_DONE = AttachmentRegistry.<Boolean>builder()
		.persistent(com.mojang.serialization.Codec.BOOL)
		.buildAndRegister(Deadwake.id("first_night_horde"));

	/**
	 * At dusk on day 1 (19:00 to 20:00), a horde appears somewhere 60 to 110 blocks from each player
	 * and roams: the first real test, before anyone has had time to dig in.
	 */
	private static void firstNight(ServerLevel level, DeadwakeConfig config) {
		long clock = level.getServer().overworld().getOverworldClockTime();
		if (!config.firstNightHorde || !config.wanderingHordes || clock < 13000 || clock >= 14000
			|| Boolean.TRUE.equals(level.getAttached(FIRST_NIGHT_DONE))
			|| level.getDifficulty() == Difficulty.PEACEFUL || !level.getGameRules().get(GameRules.SPAWN_MOBS)) {
			return;
		}
		level.setAttached(FIRST_NIGHT_DONE, true);
		for (ServerPlayer player : List.copyOf(level.players())) {
			if (!player.isSpectator() && !player.isCreative()) {
				spawn(level, player, level.getRandom(), 60, 110, config.firstNightHordeMin, config.firstNightHordeMax);
			}
		}
	}

	/** Spawns a wandering horde somewhere around the player. Returns how many zombies there are in it. */
	public static int spawn(ServerLevel level, ServerPlayer player, RandomSource random) {
		DeadwakeConfig config = DeadwakeConfig.get();
		int tier = DayTracker.getTierIndex(DayTracker.getDay(level.getServer()));
		return spawn(level, player, random, config.wanderingHordeMinDistance, config.wanderingHordeMaxDistance, 7 + tier * 2, 11 + tier * 4);
	}

	/** Spawns a wandering horde of this size, this far from the player. Returns how many zombies there are in it. */
	public static int spawn(ServerLevel level, ServerPlayer player, RandomSource random, int min, int max, int sizeMin, int sizeMax) {
		DeadwakeConfig config = DeadwakeConfig.get();
		// Anywhere from close by to far off, equally likely at every distance.
		int distance = Mth.nextInt(random, min, max);
		BlockPos center = ZombieSpawner.findSpawnPos(level, player, distance, distance + 6, false);
		if (center == null) {
			return 0;
		}
		int size = Mth.nextInt(random, sizeMin, sizeMax);
		List<Zombie> horde = ZombieSpawner.spawnGroup(level, center, size, true, Math.min(min, 24));
		if (horde.isEmpty()) {
			return 0;
		}
		int id = nextId++;
		long until = level.getGameTime() + config.wanderingHordeLifetimeTicks;
		Horde group = new Horde(pickDestination(level, Vec3.atBottomCenterOf(center), random, null), until);
		group.player = player.getUUID();
		HORDES.put(id, group);
		for (Zombie zombie : horde) {
			zombie.setAttached(HORDE, id);
			zombie.setAttached(HORDE_UNTIL, until);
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
		long until = zombie.getAttachedOrElse(HORDE_UNTIL, level.getGameTime() + DeadwakeConfig.get().wanderingHordeLifetimeTicks);
		if (level.getGameTime() >= until) {
			return null;
		}
		return HORDES.computeIfAbsent(id, k -> new Horde(pickDestination(level, zombie.position(), zombie.getRandom(), null), until));
	}

	/** Whether this zombie is in a horde that is still roaming (and so mustn't fade away). */
	public static boolean keepsTogether(Zombie zombie) {
		Long until = zombie.getAttached(HORDE_UNTIL);
		return until != null && zombie.getAttached(HORDE) != null && zombie.level().getGameTime() < until;
	}

	private static boolean hasActiveHorde(ServerPlayer player, long now) {
		for (Horde horde : HORDES.values()) {
			if (player.getUUID().equals(horde.player) && now < horde.until) {
				return true;
			}
		}
		return false;
	}

	/**
	 * Every so often: a horde nobody is anywhere near leaves all together, and a horde whose time is
	 * up breaks up (its members become ordinary zombies and drift off like any other).
	 */
	public static void upkeep(ServerLevel level) {
		long now = level.getGameTime();
		Map<Integer, List<Zombie>> members = new HashMap<>();
		for (Zombie zombie : level.getEntities(net.minecraft.world.level.entity.EntityTypeTest.forClass(Zombie.class), z -> z.getAttached(HORDE) != null)) {
			members.computeIfAbsent(zombie.getAttached(HORDE), k -> new java.util.ArrayList<>()).add(zombie);
		}
		for (Map.Entry<Integer, List<Zombie>> entry : members.entrySet()) {
			List<Zombie> group = entry.getValue();
			long until = group.getFirst().getAttachedOrElse(HORDE_UNTIL, 0L);
			if (now >= until) {
				for (Zombie zombie : group) {
					zombie.removeAttached(HORDE);
					zombie.removeAttached(HORDE_UNTIL);
				}
				HORDES.remove(entry.getKey());
				continue;
			}
			Vec3 middle = Vec3.ZERO;
			for (Zombie zombie : group) {
				middle = middle.add(zombie.position());
			}
			middle = middle.scale(1.0 / group.size());
			if (level.getNearestPlayer(middle.x, middle.y, middle.z, LEAVE_DISTANCE, false) == null) {
				group.forEach(Zombie::discard);
				HORDES.remove(entry.getKey());
			}
		}
		HORDES.values().removeIf(horde -> now >= horde.until);
	}

	/** A loud noise (gunfire) pulls any wandering horde within {@code range} toward it. */
	public static void attract(ServerLevel level, Vec3 at, double range) {
		for (Zombie zombie : level.getEntitiesOfClass(Zombie.class, new AABB(BlockPos.containing(at)).inflate(range), WanderingHordes::keepsTogether)) {
			Horde horde = hordeOf(zombie);
			if (horde != null) {
				horde.destination = at;
				horde.lastMoved = level.getGameTime();
			}
		}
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
