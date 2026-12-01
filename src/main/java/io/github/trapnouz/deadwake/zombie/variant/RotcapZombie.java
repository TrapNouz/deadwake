package io.github.trapnouz.deadwake.zombie.variant;

import io.github.trapnouz.deadwake.config.DeadwakeConfig;
import io.github.trapnouz.deadwake.infection.InfectionManager;
import io.github.trapnouz.deadwake.noise.NoiseSystem;
import io.github.trapnouz.deadwake.registry.ModSounds;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.Nullable;

/**
 * Taken over by a fungus: its skull has split open into layered shelf-fungus plates and it is blind.
 * It can't see you past a few blocks (less if you sneak), but it hears everything: gunfire, sprinting,
 * breaking blocks, your voice. Once it has you it rushes, grabs (you're slowed while it holds on) and
 * bites hard. When it dies it bursts in a cloud of spores that sickens anyone right next to it, and
 * can infect them.
 */
public class RotcapZombie extends SpecialZombie {
	/** It finds you without hearing you only this close (blocks)... */
	public static final double SENSE_RANGE = 4.5;
	/** ...or this close if you're sneaking. */
	public static final double SNEAK_SENSE_RANGE = 1.6;
	/** Spores reach this far when it bursts. */
	public static final double SPORE_RADIUS = 3.0;

	private int alertCooldown;

	public RotcapZombie(EntityType<? extends RotcapZombie> type, Level level) {
		super(type, level);
	}

	@Override
	public ZombieKind kind() {
		return ZombieKind.ROTCAP;
	}

	/** Whether it can tell where this player is: close enough, or they're making noise. */
	public static boolean senses(RotcapZombie rotcap, ServerPlayer player) {
		double range = player.isShiftKeyDown() ? SNEAK_SENSE_RANGE : SENSE_RANGE;
		if (rotcap.distanceToSqr(player) <= range * range) {
			return true;
		}
		return player.isSprinting() || NoiseSystem.alarm(player) > 0.05;
	}

	@Override
	public void setTarget(@Nullable LivingEntity target) {
		boolean found = target != null && this.getTarget() == null;
		super.setTarget(target);
		if (found && this.alertCooldown <= 0 && !this.level().isClientSide()) {
			this.playSound(ModSounds.ROTCAP_ALERT.value(), 2.2F, this.getVoicePitch());
			this.alertCooldown = 160;
		}
	}

	@Override
	public void tick() {
		super.tick();
		if (this.alertCooldown > 0) {
			this.alertCooldown--;
		}
		// Blind: a quiet player out of reach is lost as soon as they stop giving themselves away.
		if (!this.level().isClientSide() && this.tickCount % 10 == 0 && this.getTarget() instanceof ServerPlayer player
			&& !senses(this, player)) {
			this.setTarget(null);
			this.getNavigation().stop();
		}
	}

	@Override
	public boolean doHurtTarget(ServerLevel level, Entity target) {
		boolean hit = super.doHurtTarget(level, target);
		if (hit && target instanceof LivingEntity living) {
			// It grabs hold: you can barely pull away for a moment.
			living.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 30, 2, false, true), this);
		}
		return hit;
	}

	@Override
	public void die(DamageSource source) {
		super.die(source);
		if (this.level() instanceof ServerLevel level) {
			burst(level);
		}
	}

	/** The spore cloud: a dusty puff, and anyone in it sickens and may be infected. */
	private void burst(ServerLevel level) {
		double y = this.getY() + this.getBbHeight() * 0.7;
		level.sendParticles(new DustParticleOptions(0xB5A26E, 1.6F), this.getX(), y, this.getZ(), 70, 0.9, 0.7, 0.9, 0.02);
		level.sendParticles(ParticleTypes.SPORE_BLOSSOM_AIR, this.getX(), y, this.getZ(), 40, 1.2, 0.8, 1.2, 0.01);
		level.playSound(null, this.getX(), y, this.getZ(), ModSounds.ROTCAP_SPORES.value(), SoundSource.HOSTILE, 1.2F, 0.9F + this.random.nextFloat() * 0.2F);
		double chance = DeadwakeConfig.get().rotcapSporeInfectionChance;
		for (ServerPlayer player : level.getEntitiesOfClass(ServerPlayer.class, this.getBoundingBox().inflate(SPORE_RADIUS))) {
			if (player.isCreative() || player.isSpectator()) {
				continue;
			}
			player.addEffect(new MobEffectInstance(MobEffects.NAUSEA, 140, 0), this);
			if (this.random.nextDouble() < chance && !InfectionManager.get(player).infected()) {
				InfectionManager.forceInfect(player, 0);
			}
		}
	}

	@Override
	protected SoundEvent getAmbientSound() {
		return ModSounds.ROTCAP_AMBIENT.value();
	}

	@Override
	protected SoundEvent getDeathSound() {
		return ModSounds.ROTCAP_DEATH.value();
	}
}
