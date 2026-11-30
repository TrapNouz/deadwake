package io.github.trapnouz.deadwake.client.heli;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import io.github.trapnouz.deadwake.Deadwake;
import io.github.trapnouz.deadwake.spawn.Helicopter;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;

/** Draws the helicopter at twice its model size, nose down and leaning into the turn. */
public class HelicopterRenderer extends EntityRenderer<Helicopter, HelicopterRenderState> {
	private static final Identifier TEXTURE = Deadwake.id("textures/entity/helicopter.png");
	private final HelicopterModel model;

	public HelicopterRenderer(EntityRendererProvider.Context context) {
		super(context);
		this.model = new HelicopterModel(context.bakeLayer(HelicopterModel.LAYER));
		this.shadowRadius = 0.0F;
	}

	@Override
	public HelicopterRenderState createRenderState() {
		return new HelicopterRenderState();
	}

	@Override
	public void extractRenderState(Helicopter entity, HelicopterRenderState state, float partialTicks) {
		super.extractRenderState(entity, state, partialTicks);
		state.yRot = Mth.rotLerp(partialTicks, entity.yRotO, entity.getYRot());
		state.bank = entity.bank();
		state.pitch = entity.nosePitch();
	}

	@Override
	public void submit(HelicopterRenderState state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
		poseStack.pushPose();
		poseStack.translate(0.0F, 2.8F, 0.0F);
		poseStack.rotateDegrees(Axis.YP, 180.0F - state.yRot);
		poseStack.rotateDegrees(Axis.XP, -state.pitch);
		poseStack.rotateDegrees(Axis.ZP, -state.bank);
		poseStack.scale(-2.0F, -2.0F, 2.0F);
		collector.submitModel(this.model, state, poseStack, RenderTypes.entityCutout(TEXTURE), state.lightCoords, OverlayTexture.NO_OVERLAY,
			state.outlineColor);
		poseStack.popPose();
		super.submit(state, poseStack, collector, camera);
	}
}
