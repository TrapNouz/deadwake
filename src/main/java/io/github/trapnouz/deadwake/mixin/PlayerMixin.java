package io.github.trapnouz.deadwake.mixin;

import io.github.trapnouz.deadwake.backpack.Backpacks;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The backpack on your back is dropped on death along with your inventory. */
@Mixin(Player.class)
public abstract class PlayerMixin {
	@Inject(method = "dropEquipment", at = @At("TAIL"))
	private void deadwake$dropBackpack(ServerLevel level, CallbackInfo ci) {
		Backpacks.dropOnDeath((Player) (Object) this, level);
	}
}
