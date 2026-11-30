package io.github.trapnouz.deadwake.client.mixin;

import io.github.trapnouz.deadwake.gun.GunItem;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Avatar;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Seen from outside, a player with a gun holds it in both hands, up at the shoulder while aiming. */
@Mixin(AvatarRenderer.class)
public abstract class GunArmPoseMixin {
	@Inject(method = "getArmPose(Lnet/minecraft/world/entity/Avatar;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/InteractionHand;)Lnet/minecraft/client/model/HumanoidModel$ArmPose;",
		at = @At("HEAD"), cancellable = true)
	private static void deadwake$gunPose(Avatar avatar, ItemStack item, InteractionHand hand, CallbackInfoReturnable<HumanoidModel.ArmPose> cir) {
		if (hand == InteractionHand.MAIN_HAND && item.getItem() instanceof GunItem) {
			boolean aiming = avatar.getUsedItemHand() == hand && avatar.getUseItemRemainingTicks() > 0;
			cir.setReturnValue(aiming ? HumanoidModel.ArmPose.BOW_AND_ARROW : HumanoidModel.ArmPose.CROSSBOW_HOLD);
		}
	}
}
