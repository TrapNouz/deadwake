package io.github.trapnouz.deadwake.client.mixin;

import io.github.trapnouz.deadwake.client.gun.GunClient;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** With a gun in hand, the attack button fires instead of punching or mining. */
@Mixin(Minecraft.class)
public abstract class GunAttackMixin {
	@Shadow
	public @Nullable LocalPlayer player;

	@Inject(method = "startAttack", at = @At("HEAD"), cancellable = true)
	private void deadwake$noPunchWithGun(CallbackInfoReturnable<Boolean> cir) {
		if (GunClient.isHoldingGun(this.player)) {
			cir.setReturnValue(false);
		}
	}

	@Inject(method = "continueAttack", at = @At("HEAD"), cancellable = true)
	private void deadwake$noMiningWithGun(boolean down, CallbackInfo ci) {
		if (GunClient.isHoldingGun(this.player)) {
			ci.cancel();
		}
	}
}
