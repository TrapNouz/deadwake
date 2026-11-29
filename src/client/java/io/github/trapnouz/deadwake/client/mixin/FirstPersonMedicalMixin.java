package io.github.trapnouz.deadwake.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import io.github.trapnouz.deadwake.client.MedicalAnimations;
import net.minecraft.client.renderer.FirstPersonHandsAndItemsRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.state.level.FirstPersonHandsAndItemsRenderState;
import net.minecraft.client.renderer.state.level.PlayerRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** While a medical item is being used, the hand holding it plays that item's animation instead of vanilla's. */
@Mixin(value = FirstPersonHandsAndItemsRenderer.class, priority = 500)
public abstract class FirstPersonMedicalMixin {
	@Shadow
	protected abstract void applyItemArmTransform(PoseStack poseStack, HumanoidArm arm, float inverseArmHeight);

	@Inject(method = "submitArmWithItem", at = @At("HEAD"), cancellable = true)
	private void deadwake$medicalUse(PlayerRenderState playerState, FirstPersonHandsAndItemsRenderState state, float partialTicks, float xRot,
		InteractionHand hand, float attack, ItemStack itemStack, float inverseArmHeight, PoseStack poseStack, SubmitNodeCollector collector,
		int lightCoords, CallbackInfo ci) {
		AvatarRenderState avatar = playerState.avatarRenderState;
		if (state.isScoping || avatar == null || !avatar.isUsingItem || avatar.useItemHand != hand || state.useItemRemainingTicks <= 0) {
			return;
		}
		MedicalAnimations.Kind kind = MedicalAnimations.kindOf(itemStack);
		if (kind == null) {
			return;
		}
		boolean mainHand = hand == InteractionHand.MAIN_HAND;
		HumanoidArm arm = mainHand ? avatar.mainArm : avatar.mainArm.getOpposite();
		int duration = mainHand ? state.mainHandUseDuration : state.offHandUseDuration;
		float used = duration - (state.useItemRemainingTicks - partialTicks + 1.0F);
		float progress = duration > 0 ? Mth.clamp(used / duration, 0, 1) : 0;

		poseStack.pushPose();
		this.applyItemArmTransform(poseStack, arm, inverseArmHeight);
		MedicalAnimations.firstPerson(kind, poseStack, progress, used, arm == HumanoidArm.RIGHT ? 1 : -1);
		(mainHand ? state.mainHandRenderState : state.offHandRenderState).submit(poseStack, collector, lightCoords, OverlayTexture.NO_OVERLAY, 0);
		poseStack.popPose();
		ci.cancel();
	}
}
