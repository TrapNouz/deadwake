package io.github.trapnouz.deadwake.door;

import io.github.trapnouz.deadwake.config.DeadwakeConfig;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.LevelEvent;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.pathfinder.Node;
import net.minecraft.world.level.pathfinder.Path;
import org.jspecify.annotations.Nullable;

import java.util.EnumSet;

/**
 * Replaces vanilla's single-zombie door breaking.
 * <p>
 * A zombie hunting a target that bumps into a closed door, or that is near a door other zombies are
 * already hitting, commits to that door: it crowds up against it, pounds on it (sound and arm swing)
 * and reports to {@link DoorDamageTracker}. The tracker only damages the door when enough committed
 * zombies are pushing at once. Committed zombies stay at the door instead of wandering off, so a
 * horde keeps the pressure on until the door gives way.
 */
public class HordeBreakDoorGoal extends Goal {
	/** How far a zombie will come to join a door other zombies are already attacking. */
	private static final double JOIN_DISTANCE = 10.0;
	private static final double POUND_DISTANCE = 2.5;

	private final Mob mob;
	private @Nullable BlockPos doorLower;
	private int repathCooldown;

	public HordeBreakDoorGoal(Mob mob) {
		this.mob = mob;
		this.setFlags(EnumSet.of(Goal.Flag.MOVE, Goal.Flag.LOOK));
	}

	@Override
	public boolean canUse() {
		LivingEntity target = this.mob.getTarget();
		if (target == null || !target.isAlive() || !(this.mob.level() instanceof ServerLevel level)) {
			return false;
		}
		if (!level.getGameRules().get(GameRules.MOB_GRIEFING)) {
			return false;
		}
		// Already close enough to hit the target: fight instead.
		if (this.mob.distanceToSqr(target) < 4.0) {
			return false;
		}
		BlockPos door = this.findBlockingDoor(level);
		if (door == null) {
			door = DoorDamageTracker.findActiveDoorNear(level, this.mob.blockPosition(), JOIN_DISTANCE);
		}
		// Only attack a door that actually stands between us and what we're hunting.
		if (door == null || !isBehindDoor(level, door, target)) {
			return false;
		}
		this.doorLower = door;
		return true;
	}

	@Override
	public boolean canContinueToUse() {
		LivingEntity target = this.mob.getTarget();
		return this.doorLower != null
			&& target != null && target.isAlive()
			&& this.mob.distanceToSqr(target) >= 4.0
			&& isClosedDoor(this.mob.level().getBlockState(this.doorLower))
			&& this.doorLower.closerToCenterThan(this.mob.position(), JOIN_DISTANCE + 2.0)
			&& this.mob.level() instanceof ServerLevel level
			&& isBehindDoor(level, this.doorLower, target);
	}

	@Override
	public void start() {
		this.repathCooldown = 0;
	}

	@Override
	public void stop() {
		this.doorLower = null;
		this.mob.getNavigation().stop();
	}

	@Override
	public boolean requiresUpdateEveryTick() {
		return true;
	}

	@Override
	public void tick() {
		if (this.doorLower == null || !(this.mob.level() instanceof ServerLevel level)) {
			return;
		}
		BlockState state = level.getBlockState(this.doorLower);
		if (!(state.getBlock() instanceof DoorBlock door)) {
			return;
		}
		double cx = this.doorLower.getX() + 0.5;
		double cz = this.doorLower.getZ() + 0.5;
		this.mob.getLookControl().setLookAt(cx, this.doorLower.getY() + 1.0, cz);

		// Keep shoving toward the door; the crowd presses in behind the front row.
		if (--this.repathCooldown <= 0) {
			this.repathCooldown = 10;
			this.mob.getNavigation().moveTo(cx, this.doorLower.getY(), cz, 1.0);
		}

		DoorDamageTracker.press(level, this.doorLower, this.mob);

		if (this.doorLower.closerToCenterThan(this.mob.position(), POUND_DISTANCE)
			&& this.mob.getRandom().nextInt(20) == 0) {
			level.levelEvent(door.type().canOpenByHand() ? LevelEvent.SOUND_ZOMBIE_WOODEN_DOOR : LevelEvent.SOUND_ZOMBIE_IRON_DOOR,
				this.doorLower, 0);
			if (!this.mob.isSwinging()) {
				this.mob.swingForAttack(this.mob.getUsedItemHand());
			}
		}
	}

	/** A closed door on our path, or right in front of us, while we are pushing into something. */
	private @Nullable BlockPos findBlockingDoor(ServerLevel level) {
		if (!this.mob.horizontalCollision) {
			return null;
		}
		Path path = this.mob.getNavigation().getPath();
		if (path != null && !path.isDone()) {
			for (int i = 0; i < Math.min(path.getNextNodeIndex() + 2, path.getNodeCount()); i++) {
				Node node = path.getNode(i);
				BlockPos pos = new BlockPos(node.x, node.y + 1, node.z);
				if (this.mob.distanceToSqr(pos.getX(), this.mob.getY(), pos.getZ()) <= 2.25) {
					BlockPos lower = lowerHalf(level, pos);
					if (lower != null) {
						return lower;
					}
				}
			}
		}
		// Covers iron doors, which the pathfinder routes around rather than through.
		BlockPos feet = this.mob.blockPosition();
		BlockPos ahead = feet.relative(this.mob.getDirection());
		for (BlockPos pos : new BlockPos[] {feet, feet.above(), ahead, ahead.above()}) {
			BlockPos lower = lowerHalf(level, pos);
			if (lower != null) {
				return lower;
			}
		}
		return null;
	}

	private static @Nullable BlockPos lowerHalf(ServerLevel level, BlockPos pos) {
		BlockState state = level.getBlockState(pos);
		if (!isClosedDoor(state)) {
			return null;
		}
		return state.getValue(DoorBlock.HALF) == DoubleBlockHalf.LOWER ? pos.immutable() : pos.below();
	}

	/**
	 * True when the target is within 24 blocks of the door and on the other side of it from us
	 * (the door's facing axis separates us), so breaking it is the way to the target.
	 */
	private boolean isBehindDoor(ServerLevel level, BlockPos doorLower, LivingEntity target) {
		BlockState state = level.getBlockState(doorLower);
		if (!(state.getBlock() instanceof DoorBlock)) {
			return false;
		}
		double cx = doorLower.getX() + 0.5;
		double cz = doorLower.getZ() + 0.5;
		double dx = target.getX() - cx;
		double dz = target.getZ() - cz;
		if (dx * dx + dz * dz > 24.0 * 24.0) {
			return false;
		}
		net.minecraft.core.Direction.Axis axis = state.getValue(DoorBlock.FACING).getAxis();
		double mobSide = axis == net.minecraft.core.Direction.Axis.X ? this.mob.getX() - cx : this.mob.getZ() - cz;
		double targetSide = axis == net.minecraft.core.Direction.Axis.X ? dx : dz;
		return mobSide * targetSide < 0.0;
	}

	static boolean isClosedDoor(BlockState state) {
		return state.getBlock() instanceof DoorBlock && !state.getValue(DoorBlock.OPEN);
	}

	static double pressRadius() {
		return DeadwakeConfig.get().doorPressRadius;
	}
}
