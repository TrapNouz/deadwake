package io.github.trapnouz.deadwake.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import io.github.trapnouz.deadwake.client.ZombieVisuals;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.util.Mth;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * A dying zombie topples over like a real body instead of vanilla's stiff sideways flip: it pivots on
 * its feet, falls away from the blow faster and faster, thuds onto the ground with a small bounce and
 * stays lying there.
 */
@Mixin(LivingEntityRenderer.class)
public abstract class LivingEntityRendererMixin {
	@Shadow
	protected abstract boolean isShaking(LivingEntityRenderState state);

	@Inject(method = "setupRotations", at = @At("HEAD"), cancellable = true)
	private void deadwake$topple(LivingEntityRenderState state, PoseStack poseStack, float bodyRot, float entityScale, CallbackInfo ci) {
		if (state.deathTime <= 0.0F) {
			return;
		}
		if (state.getData(io.github.trapnouz.deadwake.client.ragdoll.Ragdolls.POSE) != null) {
			// The ragdoll places every part in the world itself: the body isn't turned or tipped.
			ci.cancel();
			return;
		}
		Float fallYaw = state.getData(ZombieVisuals.FALL_YAW);
		if (fallYaw == null) {
			return;
		}
		if (state instanceof io.github.trapnouz.deadwake.client.zombie.KindRenderState kind
			&& kind.kind == io.github.trapnouz.deadwake.zombie.variant.ZombieKind.CRAWLER) {
			// Already on the ground: it just goes limp where it lies.
			poseStack.rotateDegrees(Axis.YP, 180.0F - bodyRot);
			ci.cancel();
			return;
		}
		if (this.isShaking(state)) {
			bodyRot += (float) (Math.cos(Mth.floor(state.ageInTicks) * 3.25F) * Math.PI * 0.4F);
		}
		poseStack.rotateDegrees(Axis.YP, 180.0F - bodyRot);
		float angle = ZombieVisuals.fallAngle(state.deathTime);
		float progress = angle / Mth.HALF_PI;
		// Direction of the fall in this rotated frame (0 = onto its back).
		float relative = fallYaw - 180.0F + bodyRot;
		// Lift by half the body's depth so it lies on the ground rather than in it.
		poseStack.translate(0.0F, 0.125F * progress, 0.0F);
		poseStack.rotateDegrees(Axis.YP, relative);
		poseStack.rotateDegrees(Axis.XP, angle * Mth.RAD_TO_DEG);
		poseStack.rotateDegrees(Axis.YP, -relative);
		ci.cancel();
	}

	@Inject(method = "extractRenderState(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;F)V",
		at = @At("TAIL"))
	private void deadwake$healthBar(net.minecraft.world.entity.LivingEntity entity, LivingEntityRenderState state, float partialTicks, CallbackInfo ci) {
		io.github.trapnouz.deadwake.client.HealthBars.extract(entity, state);
	}

	@Inject(method = "submit(Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/level/CameraRenderState;)V",
		at = @At("TAIL"))
	private void deadwake$drawHealthBar(LivingEntityRenderState state, PoseStack poseStack, net.minecraft.client.renderer.SubmitNodeCollector collector,
		net.minecraft.client.renderer.state.level.CameraRenderState camera, CallbackInfo ci) {
		io.github.trapnouz.deadwake.client.HealthBars.submit(state, poseStack, collector, camera);
	}
}
