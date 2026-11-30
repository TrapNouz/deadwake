package io.github.trapnouz.deadwake.mixin;

import io.github.trapnouz.deadwake.config.DeadwakeConfig;
import io.github.trapnouz.deadwake.zombie.ZombieTweaks;
import net.minecraft.world.entity.Mob;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Mob.class)
public abstract class MobMixin {
	/**
	 * Daylight burning is driven by the burn_in_daylight entity tag in Mob#aiStep.
	 * Stop it for our zombies (configurable) so daytime is still dangerous.
	 */
	@Inject(method = "burnUndead", at = @At("HEAD"), cancellable = true)
	private void deadwake$noSunBurn(CallbackInfo ci) {
		if (!DeadwakeConfig.get().zombiesBurnInDaylight && ZombieTweaks.isAffected((Mob) (Object) this)) {
			ci.cancel();
		}
	}

	/** A wandering horde that is still roaming doesn't fade away zombie by zombie, and residents (zomboid spawning) stay put. */
	@Inject(method = "checkDespawn", at = @At("HEAD"), cancellable = true)
	private void deadwake$hordeStaysTogether(CallbackInfo ci) {
		if ((Object) this instanceof net.minecraft.world.entity.monster.zombie.Zombie zombie
			&& (io.github.trapnouz.deadwake.spawn.WanderingHordes.keepsTogether(zombie)
				|| io.github.trapnouz.deadwake.spawn.Population.isResident(zombie))
			&& zombie.level().getDifficulty() != net.minecraft.world.Difficulty.PEACEFUL) {
			ci.cancel();
		}
	}
}
