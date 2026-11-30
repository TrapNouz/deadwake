package io.github.trapnouz.deadwake.client.mixin;

import io.github.trapnouz.deadwake.client.ZombieVisuals;
import io.github.trapnouz.deadwake.zombie.Injuries;
import io.github.trapnouz.deadwake.zombie.ZombieInjuries;
import net.minecraft.client.renderer.entity.AbstractZombieRenderer;
import net.minecraft.client.renderer.entity.state.ZombieRenderState;
import net.minecraft.world.entity.monster.zombie.Zombie;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Copies a zombie's injuries, wounds and flinch into its render state every frame. */
@Mixin(AbstractZombieRenderer.class)
public abstract class AbstractZombieRendererMixin {
	@Inject(method = "extractRenderState(Lnet/minecraft/world/entity/monster/zombie/Zombie;Lnet/minecraft/client/renderer/entity/state/ZombieRenderState;F)V",
		at = @At("TAIL"))
	private void deadwake$injuries(Zombie zombie, ZombieRenderState state, float partialTicks, CallbackInfo ci) {
		Injuries injuries = zombie.getAttachedOrElse(ZombieInjuries.INJURIES, Injuries.NONE);
		state.setData(ZombieVisuals.INJURIES, injuries);
		state.setData(ZombieVisuals.SKIN_SEED, io.github.trapnouz.deadwake.client.WalkerSkins.seed(zombie.getUUID()));
		state.setData(ZombieVisuals.MARKS, io.github.trapnouz.deadwake.zombie.WoundMarks.get(zombie));
		float health = zombie.getMaxHealth() > 0 ? zombie.getHealth() / zombie.getMaxHealth() : 1.0F;
		int wounds = zombie.isDeadOrDying() ? 3 : health < 0.3F ? 3 : health < 0.6F ? 2 : health < 0.9F ? 1 : 0;
		state.setData(ZombieVisuals.WOUNDS, wounds);
		// Which way the corpse falls: away from the killing blow, or onto its back if unknown.
		Float fallYaw = zombie.getAttached(ZombieInjuries.DEATH_FALL);
		state.setData(ZombieVisuals.FALL_YAW, fallYaw != null ? fallYaw : 180.0F - zombie.yBodyRot);
		// Only flash red as it dies, not the whole time the body lies there.
		state.hasRedOverlay = zombie.hurtTime > 0 || (zombie.deathTime > 0 && zombie.deathTime < 8);
		io.github.trapnouz.deadwake.client.ragdoll.Ragdolls.extract(zombie, state, partialTicks);
		state.setData(ZombieVisuals.FLINCH, zombie.hurtTime > 0 ? Math.max(0.0F, (zombie.hurtTime - partialTicks) / 10.0F) : 0.0F);
	}
}
