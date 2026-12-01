package io.github.trapnouz.deadwake.zombie.variant;

import io.github.trapnouz.deadwake.config.DeadwakeConfig;
import io.github.trapnouz.deadwake.registry.ModSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * The breacher: a rare giant of the late days. Slow, enormously strong and very hard to kill. When
 * a wall stands between it and what it's hunting, it doesn't go round: it raises both fists and
 * smashes through (anything up to iron hardness, with the mobGriefing game rule on). Its blows
 * send everything near them flying.
 */
public class BreacherZombie extends SpecialZombie {
	/** Ticks a smash takes: the fists go up, then come down at the halfway mark. */
	public static final int SMASH_TICKS = 16;
	private static final EntityDataAccessor<Integer> DATA_SMASH = SynchedEntityData.defineId(BreacherZombie.class, EntityDataSerializers.INT);

	private Vec3 lastCheck = Vec3.ZERO;
	private int stuck;
	private int roarCooldown;
	/** Who it was last after, and when: losing sight of them behind a wall doesn't make it forget. */
	private @Nullable LivingEntity hunted;
	private int huntedAt;
	private static final int REMEMBER_TICKS = 300;

	public BreacherZombie(EntityType<? extends BreacherZombie> type, Level level) {
		super(type, level);
	}

	@Override
	public ZombieKind kind() {
		return ZombieKind.BREACHER;
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		super.defineSynchedData(builder);
		builder.define(DATA_SMASH, 0);
	}

	/** Ticks left of a smash (0 when not smashing), synced for the animation. */
	public int smashTicks() {
		return this.entityData.get(DATA_SMASH);
	}

	@Override
	public void tick() {
		super.tick();
		if (!(this.level() instanceof ServerLevel level)) {
			return;
		}
		if (this.roarCooldown > 0) {
			this.roarCooldown--;
		}
		int smash = this.smashTicks();
		if (smash > 0) {
			this.entityData.set(DATA_SMASH, smash - 1);
			this.getNavigation().stop();
			if (smash - 1 == SMASH_TICKS / 2) {
				this.breakThrough(level);
			}
			return;
		}
		// Every second and a half: if it's after someone but has hardly moved, there's a wall in the way.
		LivingEntity target = this.getTarget();
		if (target != null) {
			this.hunted = target;
			this.huntedAt = this.tickCount;
		} else if (this.hunted != null && (!this.hunted.isAlive() || this.hunted.isRemoved() || this.tickCount - this.huntedAt > REMEMBER_TICKS)) {
			this.hunted = null;
		}
		target = this.hunted;
		if (target == null || this.tickCount % 30 != 0) {
			return;
		}
		double moved = this.position().distanceTo(this.lastCheck);
		this.lastCheck = this.position();
		double dist = Math.sqrt(this.distanceToSqr(target));
		this.stuck = moved < 0.5 && dist > 2.5 && dist < 40 ? this.stuck + 1 : 0;
		if (this.stuck >= 2 && this.canBreakBlocks(level)) {
			this.stuck = 0;
			this.entityData.set(DATA_SMASH, SMASH_TICKS);
			this.playSound(ModSounds.BREACHER_ROAR.value(), 2.0F, this.getVoicePitch());
		}
	}

	private boolean canBreakBlocks(ServerLevel level) {
		return DeadwakeConfig.get().breacherBreaksBlocks && level.getGameRules().get(GameRules.MOB_GRIEFING);
	}

	/** Smashes a hole 3 wide, 4 high and 3 deep in front of it, toward its target. Returns blocks broken. */
	public int breakThrough(ServerLevel level) {
		LivingEntity target = this.getTarget() != null ? this.getTarget() : this.hunted;
		if (target != null && this.getTarget() == null && target.isAlive()) {
			// Through the wall, it picks the chase back up.
			this.setTarget(target);
		}
		Vec3 toward = target != null ? target.position().subtract(this.position()) : Vec3.directionFromRotation(0, this.getYRot());
		toward = new Vec3(toward.x, 0, toward.z);
		if (toward.lengthSqr() < 1.0E-4) {
			return 0;
		}
		toward = toward.normalize();
		Vec3 side = new Vec3(-toward.z, 0, toward.x);
		double max = DeadwakeConfig.get().breacherMaxHardness;
		int broken = 0;
		for (int depth = 1; depth <= 3; depth++) {
			for (int across = -1; across <= 1; across++) {
				for (int up = 0; up <= 3; up++) {
					Vec3 at = this.position().add(toward.scale(depth + this.getBbWidth() * 0.4)).add(side.scale(across));
					BlockPos pos = BlockPos.containing(at.x, this.getY() + up, at.z);
					BlockState state = level.getBlockState(pos);
					float hardness = state.getDestroySpeed(level, pos);
					if (state.isAir() || hardness < 0 || hardness > max || !state.getFluidState().isEmpty()
						|| io.github.trapnouz.deadwake.bunker.Bunker.isProtected(level, pos)) {
						continue;
					}
					level.destroyBlock(pos, this.random.nextFloat() < 0.25F, this);
					broken++;
				}
			}
		}
		Vec3 front = this.position().add(toward.scale(1.5));
		level.sendParticles(ParticleTypes.EXPLOSION, front.x, this.getY() + 1.0, front.z, 2, 0.6, 0.6, 0.6, 0.0);
		level.playSound(null, front.x, this.getY() + 1, front.z, ModSounds.BREACHER_SMASH.value(), SoundSource.HOSTILE, 2.0F, 0.9F + this.random.nextFloat() * 0.2F);
		return broken;
	}

	@Override
	public boolean doHurtTarget(ServerLevel level, Entity target) {
		boolean hit = super.doHurtTarget(level, target);
		if (hit) {
			// The blow's shockwave throws everything near it.
			Vec3 at = target.position();
			for (LivingEntity near : level.getEntitiesOfClass(LivingEntity.class, new AABB(at, at).inflate(3.0),
				e -> e != this && e != target && e.isAlive() && !(e instanceof BreacherZombie))) {
				Vec3 push = near.position().subtract(at).normalize().scale(1.2);
				near.push(push.x, 0.5, push.z);
				near.hurtServer(level, this.damageSources().mobAttack(this), (float) this.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE) * 0.4F);
			}
			level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, level.getBlockState(target.blockPosition().below())),
				at.x, at.y + 0.1, at.z, 30, 1.2, 0.1, 1.2, 0.2);
			this.playSound(ModSounds.BREACHER_SMASH.value(), 1.6F, 1.1F);
		}
		return hit;
	}

	@Override
	public void setTarget(@Nullable LivingEntity target) {
		boolean spotted = target != null && this.getTarget() == null;
		super.setTarget(target);
		if (spotted && this.roarCooldown <= 0 && !this.level().isClientSide()) {
			this.playSound(ModSounds.BREACHER_ROAR.value(), 3.0F, this.getVoicePitch());
			this.roarCooldown = 300;
		}
	}

	@Override
	protected void playStepSound(BlockPos pos, BlockState state) {
		this.playSound(ModSounds.BREACHER_STEP.value(), 1.2F, 0.8F + this.random.nextFloat() * 0.2F);
	}

	@Override
	protected SoundEvent getAmbientSound() {
		return ModSounds.BREACHER_AMBIENT.value();
	}

	@Override
	public float getVoicePitch() {
		return 0.5F + (this.random.nextFloat() - 0.5F) * 0.1F;
	}

	@Override
	protected float getSoundVolume() {
		return 2.0F;
	}

	@Override
	public boolean isPushable() {
		return false;
	}

	@Override
	public boolean removeWhenFarAway(double distSqr) {
		return distSqr > 160 * 160;
	}

	/** Test hook: start a smash now. */
	public void smashNow() {
		this.entityData.set(DATA_SMASH, SMASH_TICKS);
	}

	static float ease(float t) {
		return Mth.clamp(t, 0, 1);
	}
}
