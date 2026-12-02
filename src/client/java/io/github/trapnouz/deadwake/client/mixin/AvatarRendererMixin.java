package io.github.trapnouz.deadwake.client.mixin;

import io.github.trapnouz.deadwake.backpack.BackpackTier;
import io.github.trapnouz.deadwake.backpack.Backpacks;
import io.github.trapnouz.deadwake.client.backpack.BackpackClient;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.world.entity.Avatar;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Notes which backpack a player wears for {@link io.github.trapnouz.deadwake.client.backpack.BackpackLayer}; a cape would go through it, so it's hidden. */
@Mixin(AvatarRenderer.class)
public abstract class AvatarRendererMixin {
	@Inject(method = "extractRenderState(Lnet/minecraft/world/entity/Avatar;Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;F)V",
		at = @At("TAIL"))
	private void deadwake$backpack(Avatar entity, AvatarRenderState state, float partialTicks, CallbackInfo ci) {
		BackpackTier tier = Backpacks.wornTier(entity);
		state.setData(BackpackClient.WORN, tier);
		if (tier != null) {
			state.showCape = false;
		}
	}
}
