package io.github.trapnouz.deadwake.zombie.variant;

import io.github.trapnouz.deadwake.config.DeadwakeConfig;
import io.github.trapnouz.deadwake.registry.ModEntities;
import io.github.trapnouz.deadwake.registry.ModSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** A glob of molten bile spat by a sburg. Burns what it hits and splashes fire around it. */
public class LavaSpit extends Projectile {
	public LavaSpit(EntityType<? extends LavaSpit> type, Level level) {
		super(type, level);
	}

	public LavaSpit(Level level, SburgZombie owner) {
		this(ModEntities.LAVA_SPIT, level);
		this.setOwner(owner);
		float yaw = owner.yHeadRot * Mth.DEG_TO_RAD;
		double reach = owner.getBbWidth() * 0.6;
		this.setPos(owner.getX() - reach * Mth.sin(yaw), owner.getEyeY() - 0.25, owner.getZ() + reach * Mth.cos(yaw));
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
	}

	@Override
	protected double getDefaultGravity() {
		return 0.05;
	}

	@Override
	public void tick() {
		super.tick();
		Vec3 movement = this.getDeltaMovement();
		HitResult hit = ProjectileUtil.getHitResultOnMoveVector(this, this::canHitEntity);
		this.hitTargetOrDeflectSelf(hit);
		if (this.isRemoved()) {
			return;
		}
		this.updateRotation();
		if (this.isInWater()) {
			this.level().playSound(null, this.getX(), this.getY(), this.getZ(), net.minecraft.sounds.SoundEvents.FIRE_EXTINGUISH, SoundSource.HOSTILE, 0.6F, 1.4F);
			this.discard();
			return;
		}
		this.setDeltaMovement(movement.scale(0.99));
		this.applyGravity();
		this.setPos(this.getX() + movement.x, this.getY() + movement.y, this.getZ() + movement.z);
		if (this.level().isClientSide()) {
			// A dripping, smoking trail.
			this.level().addParticle(ParticleTypes.SMOKE, this.getX(), this.getY() + 0.1, this.getZ(), 0, 0.02, 0);
			if (this.random.nextInt(2) == 0) {
				this.level().addParticle(ParticleTypes.DRIPPING_LAVA, this.getX(), this.getY(), this.getZ(), 0, 0, 0);
			}
			if (this.random.nextInt(3) == 0) {
				this.level().addParticle(ParticleTypes.FLAME, this.getX(), this.getY(), this.getZ(), 0, 0, 0);
			}
		}
		if (this.tickCount > 100) {
			this.discard();
		}
	}

	@Override
	protected void onHitEntity(EntityHitResult result) {
		super.onHitEntity(result);
		if (this.level() instanceof ServerLevel level && this.getOwner() instanceof LivingEntity owner) {
			Entity target = result.getEntity();
			DamageSource source = this.damageSources().mobProjectile(this, owner);
			if (target.hurtServer(level, source, (float) DeadwakeConfig.get().sburgSpitDamage)) {
				target.igniteForSeconds(4.0F);
			}
		}
	}

	@Override
	protected void onHit(HitResult result) {
		super.onHit(result);
		if (!(this.level() instanceof ServerLevel level)) {
			return;
		}
		Vec3 at = result.getLocation();
		level.sendParticles(ParticleTypes.LAVA, at.x, at.y, at.z, 10, 0.25, 0.1, 0.25, 0.0);
		level.sendParticles(ParticleTypes.FLAME, at.x, at.y, at.z, 14, 0.35, 0.15, 0.35, 0.02);
		level.sendParticles(ParticleTypes.LARGE_SMOKE, at.x, at.y + 0.2, at.z, 6, 0.3, 0.2, 0.3, 0.01);
		level.playSound(null, at.x, at.y, at.z, ModSounds.SBURG_SPLAT.value(), SoundSource.HOSTILE, 1.2F, 0.9F + this.random.nextFloat() * 0.2F);
		// The splash burns anyone standing right where it lands.
		for (LivingEntity near : level.getEntitiesOfClass(LivingEntity.class, new AABB(at, at).inflate(1.3), e -> e != this.getOwner() && e.isAlive())) {
			near.igniteForSeconds(2.0F);
		}
		if (result instanceof BlockHitResult blockHit && DeadwakeConfig.get().sburgSpitStartsFires
			&& level.getGameRules().get(GameRules.MOB_GRIEFING)) {
			BlockPos firePos = blockHit.getBlockPos().relative(blockHit.getDirection());
			if (level.getBlockState(firePos).isAir() && BaseFireBlock.canBePlacedAt(level, firePos, blockHit.getDirection().getOpposite())) {
				level.setBlockAndUpdate(firePos, BaseFireBlock.getState(level, firePos));
			}
		}
		this.discard();
	}

	@Override
	protected void onHitBlock(BlockHitResult result) {
		super.onHitBlock(result);
	}

	@Override
	public boolean isOnFire() {
		return false;
	}
}
