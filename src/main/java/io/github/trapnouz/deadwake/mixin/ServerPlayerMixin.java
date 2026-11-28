package io.github.trapnouz.deadwake.mixin;

import io.github.trapnouz.deadwake.infection.Reanimation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerPlayer.class)
public abstract class ServerPlayerMixin {
	/** Runs before death drops, so the risen zombie can take the player's armour instead of duplicating it. */
	@Inject(method = "die", at = @At("HEAD"))
	private void deadwake$riseIfInfected(DamageSource source, CallbackInfo ci) {
		Reanimation.onPlayerDeath((ServerPlayer) (Object) this);
	}
}
