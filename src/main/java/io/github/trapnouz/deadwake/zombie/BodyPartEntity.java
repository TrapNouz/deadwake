package io.github.trapnouz.deadwake.zombie;

import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;

/**
 * A severed head or arm. It flies off with the blow, tumbles, bounces off the ground and walls,
 * leaves a blood trail, then settles flat and fades away after a while. Purely cosmetic: it can't be
 * hit and is never saved.
 */
public class BodyPartEntity extends Entity {
	public static final byte HEAD = 0;
	public static final byte LEFT_ARM = 1;
	public static final byte RIGHT_ARM = 2;

	public static final byte ZOMBIE = 0;
	public static final byte HUSK = 1;
	public static final byte DROWNED = 2;
	public static final byte CRAWLER = 3;
	public static final byte RUNNER = 4;
	public static final byte SBURG = 5;
	public static final byte BREACHER = 6;
	public static final byte ROTCAP = 7;

	/** How long a part stays before it's removed (ticks); it sinks away over the last second. */
	public static final int LIFETIME = 400;

	private static final EntityDataAccessor<Byte> PART = SynchedEntityData.defineId(BodyPartEntity.class, EntityDataSerializers.BYTE);
	private static final EntityDataAccessor<Byte> VARIANT = SynchedEntityData.defineId(BodyPartEntity.class, EntityDataSerializers.BYTE);
	private static final EntityDataAccessor<Boolean> BABY = SynchedEntityData.defineId(BodyPartEntity.class, EntityDataSerializers.BOOLEAN);
	/** The UUID of the zombie it came from (so it keeps that zombie's skin). */
	private static final EntityDataAccessor<String> OWNER = SynchedEntityData.defineId(BodyPartEntity.class, EntityDataSerializers.STRING);

	// Tumbling, simulated on the client only (degrees).
	public float rotX;
	public float rotZ;
	public float rotXO;
	public float rotZO;
	private float spinX;
	private float spinZ;
	private boolean spinStarted;

	public BodyPartEntity(EntityType<? extends BodyPartEntity> type, Level level) {
		super(type, level);
	}

	public static BodyPartEntity create(ServerLevel level, Zombie zombie, byte part) {
		BodyPartEntity entity = new BodyPartEntity(io.github.trapnouz.deadwake.registry.ModEntities.BODY_PART, level);
		entity.entityData.set(PART, part);
		byte variant = switch (io.github.trapnouz.deadwake.zombie.variant.ZombieKind.of(zombie)) {
			case CRAWLER -> CRAWLER;
			case RUNNER -> RUNNER;
			case SBURG -> SBURG;
			case BREACHER -> BREACHER;
			case ROTCAP -> ROTCAP;
			case WALKER -> zombie.getType() == EntityTypes.HUSK ? HUSK : zombie.getType() == EntityTypes.DROWNED ? DROWNED : ZOMBIE;
		};
		entity.entityData.set(VARIANT, variant);
		entity.entityData.set(BABY, zombie.isBaby());
		entity.entityData.set(OWNER, zombie.getUUID().toString());
		return entity;
	}

	public byte part() {
		return this.entityData.get(PART);
	}

	public byte variant() {
		return this.entityData.get(VARIANT);
	}

	/** The zombie it came from, or null if unknown. */
	public java.util.@org.jspecify.annotations.Nullable UUID owner() {
		String id = this.entityData.get(OWNER);
		try {
			return id.isEmpty() ? null : java.util.UUID.fromString(id);
		} catch (IllegalArgumentException e) {
			return null;
		}
	}

	public boolean isBabyPart() {
		return this.entityData.get(BABY);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		builder.define(PART, HEAD);
		builder.define(VARIANT, ZOMBIE);
		builder.define(BABY, false);
		builder.define(OWNER, "");
	}

	@Override
	protected double getDefaultGravity() {
		return 0.04;
	}

	@Override
	public void tick() {
		super.tick();
		this.xo = this.getX();
		this.yo = this.getY();
		this.zo = this.getZ();
		boolean wet = this.isInWater();
		// Always pulled down, so resting parts keep touching the ground.
		this.applyGravity();
		Vec3 before = this.getDeltaMovement();
		this.move(MoverType.SELF, before);
		Vec3 after = this.getDeltaMovement();
		double x = after.x;
		double y = after.y;
		double z = after.z;
		boolean bounced = false;
		// Bounce off the ground and walls, losing most of the energy each time.
		if (this.verticalCollision && before.y < -0.12) {
			y = -before.y * 0.35;
			bounced = true;
		}
		if (this.horizontalCollision) {
			if (Math.abs(x) < 1.0E-4 && Math.abs(before.x) > 0.02) {
				x = -before.x * 0.3;
				bounced = true;
			}
			if (Math.abs(z) < 1.0E-4 && Math.abs(before.z) > 0.02) {
				z = -before.z * 0.3;
				bounced = true;
			}
		}
		double drag = wet ? 0.8 : 0.98;
		double friction = this.onGround() && !bounced ? 0.55 : drag;
		this.setDeltaMovement(x * friction, y * drag, z * friction);

		if (this.level().isClientSide()) {
			this.clientTumble(bounced);
		} else if (this.tickCount >= LIFETIME) {
			this.discard();
		}
	}

	private void clientTumble(boolean bounced) {
		if (!this.spinStarted) {
			this.spinStarted = true;
			this.spinX = (this.random.nextFloat() - 0.5F) * 60.0F;
			this.spinZ = (this.random.nextFloat() - 0.5F) * 40.0F;
			this.rotX = this.random.nextFloat() * 360.0F;
			this.rotXO = this.rotX;
		}
		this.rotXO = this.rotX;
		this.rotZO = this.rotZ;
		if (bounced) {
			// A hit on the ground knocks the spin around.
			this.spinX = -this.spinX * 0.6F + (this.random.nextFloat() - 0.5F) * 30.0F;
			this.spinZ = (this.random.nextFloat() - 0.5F) * 30.0F;
		}
		if (!this.onGround() || bounced) {
			this.rotX += this.spinX;
			this.rotZ += this.spinZ;
			if (this.tickCount < 40 && this.tickCount % 2 == 0) {
				this.level().addParticle(new DustParticleOptions(0x8A0303, 1.0F), this.getX(), this.getY() + 0.15, this.getZ(), 0, 0, 0);
			}
		} else {
			// Settle flat on a face, like a real block of meat coming to rest.
			float targetX = Math.round(this.rotX / 90.0F) * 90.0F;
			float targetZ = Math.round(this.rotZ / 90.0F) * 90.0F;
			if (this.part() != HEAD && Math.floorMod(Math.round(targetX / 90.0F), 2) == 0 && Math.floorMod(Math.round(targetZ / 90.0F), 2) == 0) {
				// An arm doesn't stand on its end.
				targetX += this.rotX >= targetX ? 90.0F : -90.0F;
			}
			this.rotX += (targetX - this.rotX) * 0.35F;
			this.rotZ += (targetZ - this.rotZ) * 0.35F;
			this.spinX = 0.0F;
			this.spinZ = 0.0F;
		}
	}

	/** 0..1: how far the part has sunk into the ground at the end of its life. */
	public float sink(float partialTicks) {
		return Mth.clamp((this.tickCount + partialTicks - (LIFETIME - 20)) / 20.0F, 0.0F, 1.0F);
	}

	@Override
	public boolean hurtServer(ServerLevel level, DamageSource source, float damage) {
		return false;
	}

	@Override
	public boolean isPickable() {
		return false;
	}

	@Override
	public boolean isAttackable() {
		return false;
	}

	@Override
	public boolean shouldBeSaved() {
		return false;
	}

	@Override
	protected void readAdditionalSaveData(ValueInput input) {
	}

	@Override
	protected void addAdditionalSaveData(ValueOutput output) {
	}
}
