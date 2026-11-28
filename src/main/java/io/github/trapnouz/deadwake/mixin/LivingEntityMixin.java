package io.github.trapnouz.deadwake.mixin;

import io.github.trapnouz.deadwake.zombie.ZombieInjuries;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.zombie.Zombie;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Dead zombies lie on the ground for a few seconds instead of vanishing after one. */
@Mixin(LivingEntity.class)
public abstract class LivingEntityMixin {
	@Inject(method = "tickDeath", at = @At("HEAD"), cancellable = true)
	private void deadwake$corpse(CallbackInfo ci) {
		if (!((Object) this instanceof Zombie zombie)) {
			return;
		}
		ci.cancel();
		zombie.deathTime++;
		if (zombie.deathTime >= ZombieInjuries.CORPSE_TICKS && !zombie.level().isClientSide() && !zombie.isRemoved()) {
			zombie.level().broadcastEntityEvent(zombie, (byte) 60);
			zombie.remove(Entity.RemovalReason.KILLED);
		}
	}
}
