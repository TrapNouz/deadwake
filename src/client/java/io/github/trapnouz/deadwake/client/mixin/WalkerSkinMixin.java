package io.github.trapnouz.deadwake.client.mixin;

import io.github.trapnouz.deadwake.client.WalkerSkins;
import io.github.trapnouz.deadwake.client.ZombieVisuals;
import net.minecraft.client.renderer.entity.AbstractZombieRenderer;
import net.minecraft.client.renderer.entity.state.ZombieRenderState;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Regular zombies wear one of the walker skins (when the Deadwake Walkers pack is on). */
@Mixin(AbstractZombieRenderer.class)
public abstract class WalkerSkinMixin {
	private static final Identifier VANILLA_ZOMBIE = Identifier.withDefaultNamespace("textures/entity/zombie/zombie.png");

	@Inject(method = "getTextureLocation(Lnet/minecraft/client/renderer/entity/state/ZombieRenderState;)Lnet/minecraft/resources/Identifier;",
		at = @At("RETURN"), cancellable = true)
	private void deadwake$walkerSkin(ZombieRenderState state, CallbackInfoReturnable<Identifier> cir) {
		if (VANILLA_ZOMBIE.equals(cir.getReturnValue())) {
			Integer seed = state.getData(ZombieVisuals.SKIN_SEED);
			Identifier skin = seed == null ? null : WalkerSkins.skin("zombie", seed);
			if (skin != null) {
				cir.setReturnValue(skin);
			}
		}
	}
}
