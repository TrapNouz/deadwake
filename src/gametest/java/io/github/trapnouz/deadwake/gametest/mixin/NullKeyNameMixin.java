package io.github.trapnouz.deadwake.gametest.mixin;

import com.mojang.blaze3d.platform.InputConstants;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Test runs only: the game-test harness resets every option before the tests start, and a key
 * binding with no saved name (as some first-person animation mods register) crashes that reset.
 * Treat a missing name as an unbound key so compatibility runs with those mods can start.
 */
@Mixin(InputConstants.class)
public abstract class NullKeyNameMixin {
	@Inject(method = "getKey(Ljava/lang/String;)Lcom/mojang/blaze3d/platform/InputConstants$Key;", at = @At("HEAD"), cancellable = true)
	private static void deadwake$unboundIfMissing(String name, CallbackInfoReturnable<InputConstants.Key> cir) {
		if (name == null) {
			cir.setReturnValue(InputConstants.UNKNOWN);
		}
	}
}
