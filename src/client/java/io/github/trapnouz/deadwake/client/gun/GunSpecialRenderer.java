package io.github.trapnouz.deadwake.client.gun;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.special.NoDataSpecialModelRenderer;
import net.minecraft.client.renderer.special.SpecialModelRenderer;
import org.joml.Vector3fc;

import java.util.function.Consumer;

/**
 * Draws a gun's detailed model as an item: in the inventory, on the ground, in another player's
 * hands. (In your own hands in first person, {@link GunFirstPerson} draws and animates it.)
 * The item model's display transforms place it; this draws it at a sixteenth of a block per unit,
 * so the transforms scale it down.
 */
public class GunSpecialRenderer implements NoDataSpecialModelRenderer {
	private final GunModel model;
	private final String gun;
	private final GunModel.Pose pose = new GunModel.Pose();

	public GunSpecialRenderer(GunModel model, String gun) {
		this.model = model;
		this.gun = gun;
	}

	@Override
	public void submit(PoseStack poseStack, SubmitNodeCollector collector, int light, int overlay, boolean foil, int outline) {
		poseStack.pushPose();
		poseStack.translate(0.5F, 0.5F, 0.5F);
		poseStack.scale(-1.0F, -1.0F, 1.0F);
		collector.submitModel(this.model, this.pose, poseStack, foil ? RenderTypes.entitySolidGlint(GunAssets.texture(this.gun))
			: RenderTypes.entityCutout(GunAssets.texture(this.gun)), light, overlay, outline);
		poseStack.popPose();
	}

	@Override
	public void getExtents(Consumer<Vector3fc> output) {
		PoseStack poseStack = new PoseStack();
		poseStack.translate(0.5F, 0.5F, 0.5F);
		poseStack.scale(-1.0F, -1.0F, 1.0F);
		this.model.root().getExtentsForGui(poseStack, output);
	}

	public record Unbaked(String gun) implements NoDataSpecialModelRenderer.Unbaked {
		public static final MapCodec<Unbaked> MAP_CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
			Codec.STRING.fieldOf("gun").forGetter(Unbaked::gun)).apply(i, Unbaked::new));

		@Override
		public MapCodec<Unbaked> type() {
			return MAP_CODEC;
		}

		@Override
		public GunSpecialRenderer bake(SpecialModelRenderer.BakingContext context) {
			return new GunSpecialRenderer(new GunModel(context.entityModelSet().bakeLayer(GunAssets.layer(this.gun))), this.gun);
		}
	}
}
