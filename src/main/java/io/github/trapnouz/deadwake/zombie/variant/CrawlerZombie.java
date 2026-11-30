package io.github.trapnouz.deadwake.zombie.variant;

import io.github.trapnouz.deadwake.config.DeadwakeConfig;
import io.github.trapnouz.deadwake.registry.ModSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

/**
 * A zombie that lost its legs. It drags itself along on its arms, keeps low (it fits under a
 * one-block gap and is easy to miss in tall grass), and when it reaches you it grabs your ankles.
 */
public class CrawlerZombie extends SpecialZombie {
	public CrawlerZombie(EntityType<? extends CrawlerZombie> type, Level level) {
		super(type, level);
	}

	@Override
	public ZombieKind kind() {
		return ZombieKind.CRAWLER;
	}

	@Override
	public boolean doHurtTarget(ServerLevel level, Entity target) {
		boolean hit = super.doHurtTarget(level, target);
		if (hit && target instanceof LivingEntity living) {
			// It has hold of your legs: you can barely move until you shake it off.
			living.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, DeadwakeConfig.get().crawlerGrabTicks, 2, false, true), this);
		}
		return hit;
	}

	@Override
	protected SoundEvent getAmbientSound() {
		return ModSounds.CRAWLER_AMBIENT.value();
	}

	@Override
	protected void playStepSound(BlockPos pos, BlockState state) {
		// Not footsteps: a body being dragged.
		if (this.tickCount % 2 == 0) {
			this.playSound(ModSounds.CRAWLER_DRAG.value(), 0.35F, 0.9F + this.random.nextFloat() * 0.2F);
		}
	}
}
