package io.github.trapnouz.deadwake.zombie.variant;

import io.github.trapnouz.deadwake.registry.ModSounds;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.LeapAtTargetGoal;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.Nullable;

/**
 * Recently turned: still fast. It shrieks when it spots you, sprints at you and lunges the last
 * few blocks, but it hasn't the toughness of the older dead.
 */
public class RunnerZombie extends SpecialZombie {
	private int screamCooldown;

	public RunnerZombie(EntityType<? extends RunnerZombie> type, Level level) {
		super(type, level);
	}

	@Override
	public ZombieKind kind() {
		return ZombieKind.RUNNER;
	}

	@Override
	protected void addBehaviourGoals() {
		this.goalSelector.addGoal(2, new LeapAtTargetGoal(this, 0.38F));
		super.addBehaviourGoals();
	}

	@Override
	public void setTarget(@Nullable LivingEntity target) {
		boolean spotted = target != null && this.getTarget() == null;
		super.setTarget(target);
		if (spotted && this.screamCooldown <= 0 && !this.level().isClientSide()) {
			this.playSound(ModSounds.RUNNER_SCREAM.value(), 2.0F, this.getVoicePitch());
			this.screamCooldown = 200;
		}
	}

	@Override
	public void tick() {
		super.tick();
		if (this.screamCooldown > 0) {
			this.screamCooldown--;
		}
	}

	@Override
	protected SoundEvent getAmbientSound() {
		return ModSounds.RUNNER_AMBIENT.value();
	}
}
