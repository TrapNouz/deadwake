package io.github.trapnouz.deadwake.client.mixin;

import io.github.trapnouz.deadwake.client.WalkerSkins;
import io.github.trapnouz.deadwake.client.ZombieVisuals;
import net.minecraft.client.renderer.entity.HuskRenderer;
import net.minecraft.client.renderer.entity.state.ZombieRenderState;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Husks wear one of the sun-dried walker skins (when the Deadwake Walkers pack is on). */
@Mixin(HuskRenderer.class)
public abstract class HuskSkinMixin {
	private static final Identifier VANILLA_HUSK = Identifier.withDefaultNamespace("textures/entity/zombie/husk.png");

	@Inject(method = "getTextureLocation(Lnet/minecraft/client/renderer/entity/state/ZombieRenderState;)Lnet/minecraft/resources/Identifier;",
		at = @At("RETURN"), cancellable = true)
	private void deadwake$huskSkin(ZombieRenderState state, CallbackInfoReturnable<Identifier> cir) {
		if (VANILLA_HUSK.equals(cir.getReturnValue())) {
			Integer seed = state.getData(ZombieVisuals.SKIN_SEED);
			Identifier skin = seed == null ? null : WalkerSkins.skin("husk", seed);
			if (skin != null) {
				cir.setReturnValue(skin);
			}
		}
	}
}
