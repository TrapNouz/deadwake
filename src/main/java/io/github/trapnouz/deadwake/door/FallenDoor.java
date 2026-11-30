package io.github.trapnouz.deadwake.door;

import io.github.trapnouz.deadwake.registry.ModEntities;
import io.github.trapnouz.deadwake.registry.ModSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;

/**
 * A door a horde broke down. It topples off its frame away from them, pivoting on its bottom edge
 * faster and faster, slams onto the floor with a small bounce and stays there. Hit it to pick the
 * door back up.
 */
public class FallenDoor extends Entity {
	private static final EntityDataAccessor<BlockState> DATA_DOOR = SynchedEntityData.defineId(FallenDoor.class, EntityDataSerializers.BLOCK_STATE);
	private static final EntityDataAccessor<BlockPos> DATA_FRAME = SynchedEntityData.defineId(FallenDoor.class, EntityDataSerializers.BLOCK_POS);
	/** Which way it falls: 0 = +Z (south), 1 = -X (west), 2 = -Z (north), 3 = +X (east). */
	private static final EntityDataAccessor<Integer> DATA_DIRECTION = SynchedEntityData.defineId(FallenDoor.class, EntityDataSerializers.INT);
	/** Ticks since it started to fall (capped once it is lying still), so a reloaded door stays down. */
	private static final EntityDataAccessor<Integer> DATA_AGE = SynchedEntityData.defineId(FallenDoor.class, EntityDataSerializers.INT);

	public static final int SETTLED = 40;

	public FallenDoor(EntityType<? extends FallenDoor> type, Level level) {
		super(type, level);
		this.noPhysics = true;
	}

	/** A fallen door for the door whose lower half was at {@code frame}, falling toward {@code direction}. */
	public static FallenDoor create(ServerLevel level, BlockPos frame, BlockState lower, int direction) {
		FallenDoor door = new FallenDoor(ModEntities.FALLEN_DOOR, level);
		BlockState closed = lower.hasProperty(DoorBlock.OPEN) ? lower.setValue(DoorBlock.OPEN, false).setValue(DoorBlock.HALF, DoubleBlockHalf.LOWER) : lower;
		door.entityData.set(DATA_DOOR, closed);
		door.entityData.set(DATA_FRAME, frame);
		door.entityData.set(DATA_DIRECTION, direction);
		// It ends up lying on the floor one block out from its frame: that is where it can be hit.
		Vec3 dir = direction(direction);
		door.setPos(frame.getX() + 0.5 + dir.x, frame.getY(), frame.getZ() + 0.5 + dir.z);
		return door;
	}

	public static Vec3 direction(int index) {
		return switch (index & 3) {
			case 0 -> new Vec3(0, 0, 1);
			case 1 -> new Vec3(-1, 0, 0);
			case 2 -> new Vec3(0, 0, -1);
			default -> new Vec3(1, 0, 0);
		};
	}

	public BlockState door() {
		return this.entityData.get(DATA_DOOR);
	}

	public BlockPos frame() {
		return this.entityData.get(DATA_FRAME);
	}

	public int fallDirection() {
		return this.entityData.get(DATA_DIRECTION);
	}

	public int age() {
		return this.entityData.get(DATA_AGE);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		builder.define(DATA_DOOR, Blocks.OAK_DOOR.defaultBlockState());
		builder.define(DATA_FRAME, BlockPos.ZERO);
		builder.define(DATA_DIRECTION, 0);
		builder.define(DATA_AGE, 0);
	}

	@Override
	public void tick() {
		super.tick();
		int age = this.age();
		if (age < SETTLED) {
			this.entityData.set(DATA_AGE, age + 1);
			if (this.level() instanceof ServerLevel level && age + 1 == landingTick()) {
				// The slam: a thud, dust and splinters along where it lands.
				Vec3 dir = direction(this.fallDirection());
				for (int i = 0; i < 3; i++) {
					Vec3 at = Vec3.atBottomCenterOf(this.frame()).add(dir.scale(0.4 + i * 0.6));
					level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, this.door()), at.x, at.y + 0.1, at.z, 8, 0.3, 0.05, 0.3, 0.1);
					level.sendParticles(ParticleTypes.POOF, at.x, at.y + 0.1, at.z, 2, 0.3, 0.02, 0.3, 0.01);
				}
				level.playSound(null, this.getX(), this.getY(), this.getZ(), ModSounds.DOOR_FALL.value(), SoundSource.BLOCKS, 1.0F,
					0.9F + this.random.nextFloat() * 0.2F);
			}
		}
	}

	/** How far over it has tipped (radians from upright) a given time after it started to fall. */
	public static float angle(float ticks) {
		// A plank pivoting on its edge: gravity tips it faster and faster, then it bounces.
		float angle = 0.04F;
		float speed = 0.0F;
		float time = Math.min(ticks, SETTLED);
		final float step = 0.25F;
		for (float t = 0.0F; t < time; t += step) {
			speed += 0.045F * (float) Math.sin(angle) * step;
			angle += speed * step;
			if (angle >= Mth.HALF_PI) {
				angle = Mth.HALF_PI;
				speed = Math.abs(speed) > 0.04F ? -speed * 0.28F : 0.0F;
			}
		}
		return angle;
	}

	/** The tick it first hits the floor. */
	public static int landingTick() {
		for (int t = 1; t < SETTLED; t++) {
			if (angle(t) >= Mth.HALF_PI - 1.0E-3F) {
				return t;
			}
		}
		return SETTLED;
	}

	@Override
	public boolean isPickable() {
		return !this.isRemoved();
	}

	@Override
	public boolean hurtServer(ServerLevel level, DamageSource source, float damage) {
		if (this.isRemoved() || !(source.getEntity() instanceof Player player)) {
			return false;
		}
		if (!player.getAbilities().instabuild) {
			this.spawnAtLocation(level, new ItemStack(this.door().getBlock().asItem()));
		}
		level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, this.door()), this.getX(), this.getY() + 0.1, this.getZ(), 12, 0.4, 0.05, 0.4, 0.1);
		level.playSound(null, this.getX(), this.getY(), this.getZ(), this.door().getSoundType().getBreakSound(), SoundSource.BLOCKS, 1.0F, 1.0F);
		this.discard();
		return true;
	}

	@Override
	protected void readAdditionalSaveData(ValueInput input) {
		input.read("door", BlockState.CODEC).ifPresent(state -> this.entityData.set(DATA_DOOR, state));
		input.read("frame", BlockPos.CODEC).ifPresent(pos -> this.entityData.set(DATA_FRAME, pos));
		this.entityData.set(DATA_DIRECTION, input.getIntOr("direction", 0));
		this.entityData.set(DATA_AGE, input.getIntOr("age", SETTLED));
	}

	@Override
	protected void addAdditionalSaveData(ValueOutput output) {
		output.store("door", BlockState.CODEC, this.door());
		output.store("frame", BlockPos.CODEC, this.frame());
		output.putInt("direction", this.fallDirection());
		output.putInt("age", this.age());
	}

	@Override
	public boolean shouldBeSaved() {
		return !this.isRemoved();
	}
}
