package io.github.trapnouz.deadwake.client;

import com.mojang.blaze3d.vertex.PoseStack;
import io.github.trapnouz.deadwake.zombie.Injuries;
import net.minecraft.client.model.monster.zombie.ZombieModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.ZombieRenderState;

/** Blood soaking into a zombie as it is hurt, and raw stumps where parts have been lost. */
public class BloodLayer extends RenderLayer<ZombieRenderState, ZombieModel<ZombieRenderState>> {
	public BloodLayer(RenderLayerParent<ZombieRenderState, ZombieModel<ZombieRenderState>> parent) {
		super(parent);
	}

	@Override
	public void submit(PoseStack poseStack, SubmitNodeCollector collector, int light, ZombieRenderState state, float yRot, float xRot) {
		int wounds = state.getDataOrDefault(ZombieVisuals.WOUNDS, 0);
		if (wounds > 0) {
			coloredCutoutModelCopyLayerRender(this.getParentModel(), ZombieVisuals.BLOOD[Math.min(wounds, 3) - 1], poseStack, collector, light,
				state, -1, 1);
		}
		Injuries injuries = state.getDataOrDefault(ZombieVisuals.INJURIES, Injuries.NONE);
		if (injuries.headless()) {
			coloredCutoutModelCopyLayerRender(this.getParentModel(), ZombieVisuals.STUMP_HEAD, poseStack, collector, light, state, -1, 2);
		}
		if (injuries.noLeftArm()) {
			coloredCutoutModelCopyLayerRender(this.getParentModel(), ZombieVisuals.STUMP_LEFT_ARM, poseStack, collector, light, state, -1, 2);
		}
		if (injuries.noRightArm()) {
			coloredCutoutModelCopyLayerRender(this.getParentModel(), ZombieVisuals.STUMP_RIGHT_ARM, poseStack, collector, light, state, -1, 2);
		}
	}
}
