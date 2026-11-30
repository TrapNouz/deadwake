package io.github.trapnouz.deadwake.zombie.variant;

import io.github.trapnouz.deadwake.config.DeadwakeConfig;
import io.github.trapnouz.deadwake.registry.ModSounds;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;

/**
 * A huge bloated corpse, swollen with something that burns. Slow and very hard to put down; from a
 * distance it heaves and spits a glob of molten bile that sets you, and the ground, alight.
 */
public class SburgZombie extends SpecialZombie {
	/** Ticks a spit takes from the first heave to the glob leaving its mouth. */
	public static final int SPIT_WINDUP = 18;
	private static final EntityDataAccessor<Integer> DATA_SPIT = SynchedEntityData.defineId(SburgZombie.class, EntityDataSerializers.INT);

	private int spitCooldown = 40;

	public SburgZombie(EntityType<? extends SburgZombie> type, Level level) {
		super(type, level);
	}

	@Override
	public ZombieKind kind() {
		return ZombieKind.SBURG;
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		super.defineSynchedData(builder);
		builder.define(DATA_SPIT, 0);
	}

	/** Ticks left until it spits (0 when it isn't about to). Synced for the heaving animation. */
	public int spitWindup() {
		return this.entityData.get(DATA_SPIT);
	}

	@Override
	protected void addBehaviourGoals() {
		this.goalSelector.addGoal(2, new SpitGoal());
		super.addBehaviourGoals();
	}

	@Override
	public void tick() {
		super.tick();
		if (this.spitCooldown > 0) {
			this.spitCooldown--;
		}
	}

	@Override
	public float getVoicePitch() {
		return 0.6F + (this.random.nextFloat() - 0.5F) * 0.1F;
	}

	@Override
	protected float getSoundVolume() {
		return 1.6F;
	}

	@Override
	protected SoundEvent getAmbientSound() {
		return ModSounds.SBURG_AMBIENT.value();
	}

	@Override
	public boolean isPushable() {
		return false;
	}

	/** Spits from the mouth at the target's chest, leading it a little and aiming high for the arc. */
	public void spitAt(LivingEntity target) {
		LavaSpit spit = new LavaSpit(this.level(), this);
		Vec3 aim = target.position().add(target.getDeltaMovement().scale(6)).add(0, target.getBbHeight() * 0.55, 0);
		double dx = aim.x - spit.getX();
		double dy = aim.y - spit.getY();
		double dz = aim.z - spit.getZ();
		double flat = Math.sqrt(dx * dx + dz * dz);
		spit.shoot(dx, dy + flat * 0.16, dz, 1.05F, 3.0F);
		this.level().addFreshEntity(spit);
		this.playSound(ModSounds.SBURG_SPIT.value(), 1.6F, 0.9F + this.random.nextFloat() * 0.2F);
	}

	private class SpitGoal extends Goal {
		private int windup;
		private int recover;

		SpitGoal() {
			this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
		}

		@Override
		public boolean canUse() {
			LivingEntity target = SburgZombie.this.getTarget();
			if (target == null || !target.isAlive() || SburgZombie.this.spitCooldown > 0) {
				return false;
			}
			double range = DeadwakeConfig.get().sburgSpitRange;
			double dist = SburgZombie.this.distanceToSqr(target);
			return dist > 16.0 && dist < range * range && SburgZombie.this.getSensing().hasLineOfSight(target);
		}

		@Override
		public boolean canContinueToUse() {
			return this.windup > 0 || this.recover > 0;
		}

		@Override
		public void start() {
			this.windup = SPIT_WINDUP;
			this.recover = 10;
			SburgZombie.this.getNavigation().stop();
			SburgZombie.this.entityData.set(DATA_SPIT, this.windup);
		}

		@Override
		public boolean requiresUpdateEveryTick() {
			return true;
		}

		@Override
		public void tick() {
			LivingEntity target = SburgZombie.this.getTarget();
			if (target != null) {
				SburgZombie.this.getLookControl().setLookAt(target, 20.0F, 20.0F);
			}
			if (this.windup > 0) {
				this.windup--;
				SburgZombie.this.entityData.set(DATA_SPIT, this.windup);
				if (this.windup == 0 && target != null && target.isAlive()) {
					SburgZombie.this.spitAt(target);
				}
			} else if (this.recover > 0) {
				this.recover--;
			}
		}

		@Override
		public void stop() {
			SburgZombie.this.entityData.set(DATA_SPIT, 0);
			int cooldown = DeadwakeConfig.get().sburgSpitCooldownTicks;
			SburgZombie.this.spitCooldown = cooldown + SburgZombie.this.random.nextInt(Math.max(1, cooldown / 2));
		}
	}
}
