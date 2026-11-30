package io.github.trapnouz.deadwake.door;

import io.github.trapnouz.deadwake.Deadwake;
import io.github.trapnouz.deadwake.config.DeadwakeConfig;
import io.github.trapnouz.deadwake.zombie.ZombieTweaks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.LevelEvent;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * Server-side damage for doors under attack. Once a second, each door being pounded counts the
 * zombies pushing on it. Below the threshold the door holds (shakes, no damage, slowly heals);
 * at or above it, the door takes damage equal to the number of zombies. The crack overlay shows
 * the door's damage, and when it reaches the door's HP the door bursts apart.
 */
public final class DoorDamageTracker {
	private static final int POUND_TIMEOUT_TICKS = 40;
	private static final Map<ResourceKey<Level>, Map<BlockPos, DoorState>> DOORS = new HashMap<>();

	private DoorDamageTracker() {
	}

	private static final class DoorState {
		double damage;
		long lastPounded;
		int shownStage = -1;
		/** Zombies committed to this door: entity id to the last tick they pressed on it. */
		final Map<Integer, Long> pressers = new HashMap<>();
	}

	/** Called by a zombie every tick it is committed to attacking the door at {@code lowerPos}. */
	public static void press(ServerLevel level, BlockPos lowerPos, net.minecraft.world.entity.Mob zombie) {
		DoorState state = DOORS.computeIfAbsent(level.dimension(), k -> new HashMap<>())
			.computeIfAbsent(lowerPos.immutable(), k -> new DoorState());
		long now = level.getGameTime();
		state.lastPounded = now;
		state.pressers.put(zombie.getId(), now);
	}

	/** The nearest door within {@code maxDist} that zombies are currently attacking, if any. */
	public static @Nullable BlockPos findActiveDoorNear(ServerLevel level, BlockPos from, double maxDist) {
		Map<BlockPos, DoorState> doors = DOORS.get(level.dimension());
		if (doors == null) {
			return null;
		}
		long now = level.getGameTime();
		BlockPos best = null;
		double bestDist = maxDist * maxDist;
		for (Map.Entry<BlockPos, DoorState> entry : doors.entrySet()) {
			if (now - entry.getValue().lastPounded >= POUND_TIMEOUT_TICKS) {
				continue;
			}
			double dist = entry.getKey().distSqr(from);
			if (dist <= bestDist) {
				bestDist = dist;
				best = entry.getKey();
			}
		}
		return best;
	}

	public static void onLevelTick(ServerLevel level) {
		if (level.getGameTime() % 20 != 0) {
			return;
		}
		Map<BlockPos, DoorState> doors = DOORS.get(level.dimension());
		if (doors == null || doors.isEmpty()) {
			return;
		}
		DeadwakeConfig config = DeadwakeConfig.get();
		Iterator<Map.Entry<BlockPos, DoorState>> it = doors.entrySet().iterator();
		while (it.hasNext()) {
			Map.Entry<BlockPos, DoorState> entry = it.next();
			BlockPos pos = entry.getKey();
			DoorState door = entry.getValue();
			BlockState blockState = level.getBlockState(pos);

			if (!(blockState.getBlock() instanceof DoorBlock doorBlock) || blockState.getValue(DoorBlock.OPEN)) {
				clearCracks(level, pos);
				it.remove();
				continue;
			}

			boolean wooden = doorBlock.type().canOpenByHand();
			int minZombies = wooden ? config.woodenDoorMinZombies : config.ironDoorMinZombies;
			double hp = wooden ? config.woodenDoorHp : config.ironDoorHp;
			boolean active = level.getGameTime() - door.lastPounded < POUND_TIMEOUT_TICKS;

			if (active) {
				// The banging carries: it draws more of them in.
				io.github.trapnouz.deadwake.noise.NoiseSystem.loudNoise(level, net.minecraft.world.phys.Vec3.atCenterOf(pos),
					config.doorPoundingNoiseRadius, 0.03);
				int pushing = countPushing(level, pos, door, config.doorPressRadius);
				if (pushing >= minZombies) {
					door.damage += pushing;
				} else {
					shake(level, pos, blockState);
				}
				if (config.doorDebugLogging) {
					long near = level.getEntitiesOfClass(Zombie.class, new AABB(pos).inflate(16), ZombieTweaks::isAffected).size();
					Deadwake.LOGGER.info("Door {} : {} zombies pushing (need {}), damage {}/{}, {} zombies within 16 blocks",
						pos.toShortString(), pushing, minZombies, door.damage, hp, near);
				}
			} else {
				door.damage -= config.doorHealPerSecond;
				if (door.damage <= 0) {
					clearCracks(level, pos);
					it.remove();
					continue;
				}
			}

			if (door.damage >= hp) {
				breakDoor(level, pos, blockState, wooden);
				it.remove();
				continue;
			}

			int stage = door.damage <= 0 ? -1 : Math.min(9, (int) (door.damage / hp * 10.0));
			if (stage != door.shownStage) {
				door.shownStage = stage;
				level.destroyBlockProgress(crackId(pos, false), pos, stage);
				level.destroyBlockProgress(crackId(pos, true), pos.above(), stage);
			}
		}
	}

	/** Committed zombies that pressed on the door recently and are standing close to it. */
	private static int countPushing(ServerLevel level, BlockPos pos, DoorState door, double radius) {
		long now = level.getGameTime();
		door.pressers.values().removeIf(last -> now - last >= POUND_TIMEOUT_TICKS);
		double radiusSqr = radius * radius;
		int count = 0;
		for (int id : door.pressers.keySet()) {
			if (level.getEntity(id) instanceof Zombie zombie && zombie.isAlive()
				&& zombie.distanceToSqr(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5) <= radiusSqr) {
				count++;
			}
		}
		return count;
	}

	/** Visual feedback while the door holds: a few wood/metal chips fly off. */
	private static void shake(ServerLevel level, BlockPos pos, BlockState state) {
		level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, state),
			pos.getX() + 0.5, pos.getY() + 1.0, pos.getZ() + 0.5, 4, 0.3, 0.6, 0.3, 0.05);
	}

	private static void breakDoor(ServerLevel level, BlockPos lower, BlockState state, boolean wooden) {
		clearCracks(level, lower);
		int stateId = Block.getId(state);
		level.levelEvent(LevelEvent.SOUND_ZOMBIE_DOOR_CRASH, lower, 0);
		level.levelEvent(LevelEvent.PARTICLES_AND_SOUND_DESTROY_BLOCK, lower, stateId);
		level.levelEvent(LevelEvent.PARTICLES_AND_SOUND_DESTROY_BLOCK, lower.above(), stateId);
		level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, state),
			lower.getX() + 0.5, lower.getY() + 1.0, lower.getZ() + 0.5, 40, 0.4, 0.8, 0.4, 0.15);

		// Removing the lower half makes the upper half drop away too.
		level.removeBlock(lower.above(), false);
		level.removeBlock(lower, false);

		int direction = DeadwakeConfig.get().brokenDoorsFall ? fallDirection(level, lower, state) : -1;
		if (direction >= 0) {
			// The door comes off its hinges and falls flat, away from the zombies that broke it.
			level.addFreshEntity(FallenDoor.create(level, lower, state, direction));
		} else if (wooden) {
			Block.popResource(level, lower, new ItemStack(Items.STICK, 2 + level.getRandom().nextInt(3)));
		} else {
			Block.popResource(level, lower, new ItemStack(Items.IRON_NUGGET, 3 + level.getRandom().nextInt(4)));
		}
		Deadwake.LOGGER.info("A horde broke through a door at {}", lower.toShortString());
	}

	/**
	 * Which way the door falls: away from the zombies that pushed it in, across its own plane. Needs
	 * two clear blocks on that side to lie in; tries the other side if not. -1 if there's no room.
	 */
	private static int fallDirection(ServerLevel level, BlockPos lower, BlockState state) {
		net.minecraft.core.Direction facing = state.hasProperty(DoorBlock.FACING) ? state.getValue(DoorBlock.FACING) : net.minecraft.core.Direction.NORTH;
		net.minecraft.core.Direction.Axis axis = facing.getAxis();
		net.minecraft.world.phys.Vec3 centre = net.minecraft.world.phys.Vec3.atCenterOf(lower);
		double push = 0;
		for (Zombie zombie : level.getEntitiesOfClass(Zombie.class, new AABB(lower).inflate(4), ZombieTweaks::isAffected)) {
			push += axis == net.minecraft.core.Direction.Axis.X ? centre.x - zombie.getX() : centre.z - zombie.getZ();
		}
		net.minecraft.core.Direction away = net.minecraft.core.Direction.fromAxisAndDirection(axis,
			push >= 0 ? net.minecraft.core.Direction.AxisDirection.POSITIVE : net.minecraft.core.Direction.AxisDirection.NEGATIVE);
		for (net.minecraft.core.Direction dir : new net.minecraft.core.Direction[] {away, away.getOpposite()}) {
			BlockPos a = lower.relative(dir);
			BlockPos b = a.relative(dir);
			if (clear(level, a) && clear(level, b)) {
				return switch (dir) {
					case SOUTH -> 0;
					case WEST -> 1;
					case NORTH -> 2;
					default -> 3;
				};
			}
		}
		return -1;
	}

	private static boolean clear(ServerLevel level, BlockPos pos) {
		return level.getBlockState(pos).getCollisionShape(level, pos).isEmpty();
	}

	private static void clearCracks(ServerLevel level, BlockPos lower) {
		level.destroyBlockProgress(crackId(lower, false), lower, -1);
		level.destroyBlockProgress(crackId(lower, true), lower.above(), -1);
	}

	/** Stable fake breaker IDs per door half (negative, so they never match a real entity). */
	private static int crackId(BlockPos lower, boolean upper) {
		int base = -1000 - Math.floorMod(lower.hashCode(), 1_000_000) * 2;
		return upper ? base - 1 : base;
	}

	public static double getDamage(ServerLevel level, BlockPos lower) {
		Map<BlockPos, DoorState> doors = DOORS.get(level.dimension());
		DoorState state = doors == null ? null : doors.get(lower);
		return state == null ? 0 : state.damage;
	}

	public static void clear() {
		DOORS.clear();
	}
}
