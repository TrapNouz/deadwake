package io.github.trapnouz.deadwake.client.zombie;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import io.github.trapnouz.deadwake.Deadwake;
import io.github.trapnouz.deadwake.zombie.variant.LavaSpit;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;

/** A glowing glob of molten bile, facing the camera and wobbling as it flies. */
public class LavaSpitRenderer extends EntityRenderer<LavaSpit, EntityRenderState> {
	private static final RenderType TYPE = RenderTypes.entityCutout(Deadwake.id("textures/entity/lava_spit.png"));

	public LavaSpitRenderer(EntityRendererProvider.Context context) {
		super(context);
	}

	@Override
	protected int getBlockLightLevel(LavaSpit entity, BlockPos pos) {
		return 15;
	}

	@Override
	public void submit(EntityRenderState state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
		poseStack.pushPose();
		float wobble = 1.0F + 0.12F * Mth.sin(state.ageInTicks * 1.3F);
		poseStack.scale(0.55F * wobble, 0.55F / wobble, 0.55F);
		poseStack.rotate(camera.orientation);
		collector.submitCustomGeometry(poseStack, TYPE, (pose, buffer) -> {
			vertex(buffer, pose, state.lightCoords, 0, 0, 0, 1);
			vertex(buffer, pose, state.lightCoords, 1, 0, 1, 1);
			vertex(buffer, pose, state.lightCoords, 1, 1, 1, 0);
			vertex(buffer, pose, state.lightCoords, 0, 1, 0, 0);
		});
		poseStack.popPose();
		super.submit(state, poseStack, collector, camera);
	}

	private static void vertex(VertexConsumer buffer, PoseStack.Pose pose, int light, float x, float y, float u, float v) {
		buffer.addVertex(pose, x - 0.5F, y - 0.5F, 0.0F).setColor(-1).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light)
			.setNormal(pose, 0.0F, 1.0F, 0.0F);
	}

	@Override
	public EntityRenderState createRenderState() {
		return new EntityRenderState();
	}
}
