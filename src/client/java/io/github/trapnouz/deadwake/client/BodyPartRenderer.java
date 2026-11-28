package io.github.trapnouz.deadwake.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import io.github.trapnouz.deadwake.Deadwake;
import io.github.trapnouz.deadwake.zombie.BodyPartEntity;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;

/** Draws a tumbling severed head or arm in the skin of the zombie it came from. */
public class BodyPartRenderer extends EntityRenderer<BodyPartEntity, BodyPartRenderState> {
	private static final Identifier[] SKINS = {
		Identifier.withDefaultNamespace("textures/entity/zombie/zombie.png"),
		Identifier.withDefaultNamespace("textures/entity/zombie/husk.png"),
		Identifier.withDefaultNamespace("textures/entity/zombie/drowned.png"),
	};
	private static final Identifier STUMP = Deadwake.id("textures/entity/zombie/gib_stump.png");

	private final BodyPartModel model;

	public BodyPartRenderer(EntityRendererProvider.Context context) {
		super(context);
		this.model = new BodyPartModel(context.bakeLayer(BodyPartModel.LAYER));
		this.shadowRadius = 0.15F;
	}

	@Override
	public BodyPartRenderState createRenderState() {
		return new BodyPartRenderState();
	}

	@Override
	public void extractRenderState(BodyPartEntity entity, BodyPartRenderState state, float partialTicks) {
		super.extractRenderState(entity, state, partialTicks);
		state.part = entity.part();
		state.texture = SKINS[Mth.clamp(entity.variant(), 0, SKINS.length - 1)];
		state.rotX = Mth.lerp(partialTicks, entity.rotXO, entity.rotX);
		state.rotZ = Mth.lerp(partialTicks, entity.rotZO, entity.rotZ);
		state.yaw = entity.getYRot();
		state.scale = entity.isBabyPart() ? 0.6F : 1.0F;
		state.sink = entity.sink(partialTicks);
	}

	@Override
	public void submit(BodyPartRenderState state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
		poseStack.pushPose();
		// Keep the lowest point of the part on the ground whichever way it is turned.
		float cx = Mth.cos(state.rotX * Mth.DEG_TO_RAD);
		float cz = Mth.cos(state.rotZ * Mth.DEG_TO_RAD);
		float halfUp = state.part == BodyPartEntity.HEAD ? 4.0F : 2.0F + 4.0F * Math.abs(cx * cz);
		poseStack.translate(0.0F, (halfUp / 16.0F) * state.scale - state.sink * 0.35F * state.scale, 0.0F);
		poseStack.rotateDegrees(Axis.YP, state.yaw);
		poseStack.rotateDegrees(Axis.XP, state.rotX);
		poseStack.rotateDegrees(Axis.ZP, state.rotZ);
		poseStack.scale(-state.scale, -state.scale, state.scale);
		state.stumpPass = false;
		collector.submitModel(this.model, state, poseStack, state.texture, state.lightCoords, OverlayTexture.NO_OVERLAY, state.outlineColor);
		BodyPartRenderState stump = new BodyPartRenderState();
		stump.part = state.part;
		stump.stumpPass = true;
		collector.order(1).submitModel(this.model, stump, poseStack, STUMP, state.lightCoords, OverlayTexture.NO_OVERLAY, state.outlineColor);
		poseStack.popPose();
		super.submit(state, poseStack, collector, camera);
	}
}
