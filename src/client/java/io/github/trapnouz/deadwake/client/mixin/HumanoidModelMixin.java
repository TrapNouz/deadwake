package io.github.trapnouz.deadwake.client.mixin;

import io.github.trapnouz.deadwake.client.ZombieVisuals;
import io.github.trapnouz.deadwake.zombie.Injuries;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.monster.zombie.ZombieModel;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.util.Mth;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Zombie bodies only (not armour models): hides lost parts and makes the zombie flinch when hit,
 * head snapping back and arms jerking out.
 */
@Mixin(HumanoidModel.class)
public abstract class HumanoidModelMixin {
	@Shadow @Final public ModelPart head;
	@Shadow @Final public ModelPart hat;
	@Shadow @Final public ModelPart rightArm;
	@Shadow @Final public ModelPart leftArm;
	@Shadow @Final public ModelPart body;
	@Shadow @Final public ModelPart rightLeg;
	@Shadow @Final public ModelPart leftLeg;

	@Inject(method = "setupAnim", at = @At("TAIL"))
	private void deadwake$injuries(HumanoidRenderState state, CallbackInfo ci) {
		if (!((Object) this instanceof ZombieModel<?>)) {
			this.deadwake$medicalPose(state);
			return;
		}
		Injuries injuries = state.getData(ZombieVisuals.INJURIES);
		if (injuries == null) {
			return;
		}
		this.head.visible = !injuries.headless();
		this.hat.visible = !injuries.headless();
		this.leftArm.visible = !injuries.noLeftArm();
		this.rightArm.visible = !injuries.noRightArm();
		// A marked head or torso is drawn carved by the wound layer instead (not on armour models).
		java.util.List<io.github.trapnouz.deadwake.zombie.WoundMarks.Mark> marks = state.getData(ZombieVisuals.MARKS);
		boolean main = io.github.trapnouz.deadwake.client.WoundLayer.isMainModel(this);
		// Only hide the plain head when the wound layer can draw the carved one in its place, so a hit
		// never leaves the zombie with no head at all.
		boolean headMarked = main && marks != null && io.github.trapnouz.deadwake.client.WoundLayer.isMarked(marks, io.github.trapnouz.deadwake.zombie.WoundMarks.HEAD)
			&& io.github.trapnouz.deadwake.client.WoundLayer.canCarve(this.head);
		this.head.skipDraw = headMarked;
		if (headMarked) {
			this.hat.visible = false;
		}
		this.body.skipDraw = main && marks != null && io.github.trapnouz.deadwake.client.WoundLayer.isMarked(marks, io.github.trapnouz.deadwake.zombie.WoundMarks.BODY)
			&& io.github.trapnouz.deadwake.client.WoundLayer.canCarve(this.body);

		if (state.deathTime > 0.0F) {
			// A ragdoll poses the body (the kinds' own model does this once its animation has run).
			if ((Object) this instanceof io.github.trapnouz.deadwake.client.zombie.KindModel
				|| !io.github.trapnouz.deadwake.client.ragdoll.Ragdolls.pose((HumanoidModel<?>) (Object) this, state, main)) {
				this.deadwake$fallPose(state);
			}
			return;
		}

		float flinch = state.getDataOrDefault(ZombieVisuals.FLINCH, 0.0F);
		if (flinch > 0.0F) {
			float f = flinch * flinch;
			this.head.xRot -= 0.6F * f;
			this.hat.xRot -= 0.6F * f;
			this.body.xRot -= 0.12F * f;
			this.rightArm.zRot += 0.5F * f;
			this.leftArm.zRot -= 0.5F * f;
			this.rightArm.xRot += 0.4F * f;
			this.leftArm.xRot += 0.4F * f;
		}
	}

	/**
	 * Limbs of a body going down: the arms fling up as it topples (they lag behind the falling torso),
	 * then slap down and splay out on impact; the legs straighten and part, and the head lolls aside.
	 */
	/** Players (and anything else humanoid) using a medical item pose their arms for it. */
	@Unique
	private void deadwake$medicalPose(HumanoidRenderState state) {
		if (!state.isUsingItem) {
			return;
		}
		net.minecraft.world.entity.HumanoidArm arm = state.useItemHand.asArm(state.mainArm);
		net.minecraft.world.item.ItemStack stack = state.getUseItemStackForArm(arm);
		io.github.trapnouz.deadwake.client.MedicalAnimations.Kind kind = io.github.trapnouz.deadwake.client.MedicalAnimations.kindOf(stack);
		if (kind == null) {
			return;
		}
		boolean right = arm == net.minecraft.world.entity.HumanoidArm.RIGHT;
		float progress = Mth.clamp(state.ticksUsingItem / io.github.trapnouz.deadwake.client.MedicalAnimations.duration(stack), 0, 1);
		io.github.trapnouz.deadwake.client.MedicalAnimations.thirdPerson(kind, right ? this.rightArm : this.leftArm, right ? this.leftArm : this.rightArm,
			progress, state.ticksUsingItem, right ? 1 : -1);
	}

	@Unique
	private void deadwake$fallPose(HumanoidRenderState state) {
		float angle = ZombieVisuals.fallAngle(state.deathTime);
		float progress = angle / Mth.HALF_PI;
		// 1 while toppling over, easing to 0 once the body has landed.
		float flail = Mth.sin(Math.min(progress, 1.0F) * Mth.PI);
		float landed = Mth.clamp((state.deathTime - 12.0F) / 5.0F, 0.0F, 1.0F);
		float fallYaw = state.getDataOrDefault(ZombieVisuals.FALL_YAW, 180.0F - state.bodyRot);
		float relative = (fallYaw - 180.0F + state.bodyRot) * Mth.DEG_TO_RAD;
		float backward = Mth.cos(relative);
		float sideways = Mth.sin(relative);
		// The landing jolt: a quick shake that dies away.
		float jolt = landed > 0.0F && landed < 1.0F ? Mth.sin(landed * Mth.PI * 3.0F) * (1.0F - landed) * 0.35F : 0.0F;

		float armUp = -(1.3F + 0.7F * backward) * flail;
		float armRest = -0.15F;
		this.rightArm.xRot = Mth.lerp(landed, armUp, armRest) + jolt;
		this.leftArm.xRot = Mth.lerp(landed, armUp * 0.85F, armRest) - jolt;
		this.rightArm.yRot = 0.0F;
		this.leftArm.yRot = 0.0F;
		this.rightArm.zRot = 0.15F * flail + landed * (0.9F + 0.4F * sideways);
		this.leftArm.zRot = -0.15F * flail - landed * (0.9F - 0.4F * sideways);

		this.rightLeg.xRot = -0.1F * flail * backward;
		this.leftLeg.xRot = 0.1F * flail * backward;
		this.rightLeg.yRot = 0.0F;
		this.leftLeg.yRot = 0.0F;
		this.rightLeg.zRot = 0.08F + 0.12F * progress;
		this.leftLeg.zRot = -0.08F - 0.12F * progress;

		// Whiplash backward against the fall, then the head rolls to one side.
		this.head.xRot = -0.5F * flail * backward + jolt;
		this.head.yRot = landed * (sideways >= 0.0F ? 0.7F : -0.7F);
		this.head.zRot = 0.0F;
		this.hat.xRot = this.head.xRot;
		this.hat.yRot = this.head.yRot;
		this.hat.zRot = this.head.zRot;
	}
}
