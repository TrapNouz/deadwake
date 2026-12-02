package io.github.trapnouz.deadwake.client.backpack;

import com.mojang.blaze3d.vertex.PoseStack;
import io.github.trapnouz.deadwake.backpack.BackpackTier;
import net.minecraft.client.model.geom.EntityModelSet;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;

/**
 * The backpack on a player's back, following the body as it leans and turns. Bigger tiers are bigger
 * packs: a small leather daypack grows into a tall netherite expedition pack.
 */
public class BackpackLayer extends RenderLayer<AvatarRenderState, PlayerModel> {
	/** The pack's front sits on the body's back, 2 model units behind its middle. */
	private static final float BACK = 2.0F / 16.0F;
	/** Pushed out this far over a chestplate. */
	private static final float OVER_ARMOUR = 1.1F / 16.0F;

	private final ModelPart model;

	public BackpackLayer(RenderLayerParent<AvatarRenderState, PlayerModel> parent, EntityModelSet models) {
		super(parent);
		this.model = models.bakeLayer(BackpackClient.LAYER);
	}

	@Override
	public void submit(PoseStack poseStack, SubmitNodeCollector collector, int light, AvatarRenderState state, float yRot, float xRot) {
		BackpackTier tier = state.getData(BackpackClient.WORN);
		if (tier == null || state.isInvisible) {
			return;
		}
		poseStack.pushPose();
		PlayerModel parent = this.getParentModel();
		parent.root().translateAndRotate(poseStack);
		parent.body.translateAndRotate(poseStack);
		if (!state.chestEquipment.isEmpty()) {
			poseStack.translate(0.0F, 0.0F, OVER_ARMOUR);
		}
		// Grow the pack upward from the shoulders' line and outward from the back.
		poseStack.translate(0.0F, 0.0F, BACK);
		poseStack.scale(width(tier), height(tier), depth(tier));
		poseStack.translate(0.0F, 0.0F, -BACK);
		collector.submitModelPart(this.model, poseStack, RenderTypes.entityCutout(BackpackClient.texture(tier)), light,
			OverlayTexture.NO_OVERLAY, null);
		poseStack.popPose();
	}

	static float width(BackpackTier tier) {
		return switch (tier) {
			case LEATHER -> 0.92F;
			case IRON -> 0.96F;
			case GOLD -> 1.0F;
			case DIAMOND -> 1.02F;
			case NETHERITE -> 1.05F;
		};
	}

	static float height(BackpackTier tier) {
		return switch (tier) {
			case LEATHER -> 0.84F;
			case IRON -> 0.92F;
			case GOLD -> 1.0F;
			case DIAMOND -> 1.06F;
			case NETHERITE -> 1.12F;
		};
	}

	static float depth(BackpackTier tier) {
		return switch (tier) {
			case LEATHER -> 0.78F;
			case IRON -> 0.9F;
			case GOLD -> 1.0F;
			case DIAMOND -> 1.1F;
			case NETHERITE -> 1.2F;
		};
	}
}
