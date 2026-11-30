package io.github.trapnouz.deadwake.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import io.github.trapnouz.deadwake.client.gun.GunFirstPerson;
import io.github.trapnouz.deadwake.gun.GunItem;
import net.minecraft.client.renderer.FirstPersonHandsAndItemsRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.state.level.FirstPersonHandsAndItemsRenderState;
import net.minecraft.client.renderer.state.level.PlayerRenderState;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A gun in the main hand is held in both hands and animated by Deadwake; the off hand's item is put away. */
@Mixin(value = FirstPersonHandsAndItemsRenderer.class, priority = 600)
public abstract class FirstPersonGunMixin {
	@Inject(method = "submitArmWithItem", at = @At("HEAD"), cancellable = true)
	private void deadwake$gun(PlayerRenderState playerState, FirstPersonHandsAndItemsRenderState state, float partialTicks, float xRot,
		InteractionHand hand, float attack, ItemStack itemStack, float inverseArmHeight, PoseStack poseStack, SubmitNodeCollector collector,
		int lightCoords, CallbackInfo ci) {
		AvatarRenderState avatar = playerState.avatarRenderState;
		if (avatar == null || !(state.mainHandItem.getItem() instanceof GunItem gun)) {
			return;
		}
		if (hand == InteractionHand.MAIN_HAND) {
			GunFirstPerson.render(avatar, state.mainHandItem, gun, partialTicks, poseStack, collector, lightCoords);
		}
		ci.cancel();
	}
}
