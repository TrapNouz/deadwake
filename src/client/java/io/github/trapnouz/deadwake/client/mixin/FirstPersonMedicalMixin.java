package io.github.trapnouz.deadwake.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import io.github.trapnouz.deadwake.client.MedicalAnimations;
import io.github.trapnouz.deadwake.client.anim.FirstPersonRig;
import io.github.trapnouz.deadwake.client.anim.MedicalTimelines;
import net.minecraft.client.renderer.FirstPersonHandsAndItemsRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.state.level.FirstPersonHandsAndItemsRenderState;
import net.minecraft.client.renderer.state.level.PlayerRenderState;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** While a medical item is being used, both of the player's arms act out its animation instead of vanilla's hand. */
@Mixin(value = FirstPersonHandsAndItemsRenderer.class, priority = 500)
public abstract class FirstPersonMedicalMixin {
	@Inject(method = "submitArmWithItem", at = @At("HEAD"), cancellable = true)
	private void deadwake$medicalUse(PlayerRenderState playerState, FirstPersonHandsAndItemsRenderState state, float partialTicks, float xRot,
		InteractionHand hand, float attack, ItemStack itemStack, float inverseArmHeight, PoseStack poseStack, SubmitNodeCollector collector,
		int lightCoords, CallbackInfo ci) {
		AvatarRenderState avatar = playerState.avatarRenderState;
		if (state.isScoping || avatar == null || !avatar.isUsingItem || state.useItemRemainingTicks <= 0) {
			return;
		}
		ItemStack used = avatar.useItemHand == InteractionHand.MAIN_HAND ? state.mainHandItem : state.offHandItem;
		MedicalAnimations.Kind kind = MedicalAnimations.kindOf(used);
		if (kind == null) {
			return;
		}
		if (avatar.useItemHand != hand) {
			// Both hands are busy with the medical item: the other hand's own item isn't drawn.
			ci.cancel();
			return;
		}
		boolean mainHand = hand == InteractionHand.MAIN_HAND;
		HumanoidArm arm = mainHand ? avatar.mainArm : avatar.mainArm.getOpposite();
		int duration = mainHand ? state.mainHandUseDuration : state.offHandUseDuration;
		float ticks = Mth.clamp(duration - (state.useItemRemainingTicks - partialTicks + 1.0F), 0, duration);
		// Both arms act it out; for an item in the left hand, the whole thing is mirrored.
		FirstPersonRig.render(MedicalTimelines.of(kind), ticks, arm == HumanoidArm.LEFT, avatar, poseStack, collector, lightCoords);
		ci.cancel();
	}
}
