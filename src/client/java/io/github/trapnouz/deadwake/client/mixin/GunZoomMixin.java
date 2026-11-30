package io.github.trapnouz.deadwake.client.mixin;

import io.github.trapnouz.deadwake.client.gun.GunClient;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The view narrows as you raise a gun's sights (a scope zooms right in). */
@Mixin(AbstractClientPlayer.class)
public abstract class GunZoomMixin {
	@Inject(method = "getFieldOfViewModifier", at = @At("RETURN"), cancellable = true)
	private void deadwake$aimZoom(boolean firstPerson, float effectScale, CallbackInfoReturnable<Float> cir) {
		if (firstPerson && (Object) this instanceof LocalPlayer player) {
			float zoom = GunClient.aimZoom(player, Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false));
			if (zoom != 1.0F) {
				cir.setReturnValue(cir.getReturnValueF() * zoom);
			}
		}
	}
}
