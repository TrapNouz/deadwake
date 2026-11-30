package io.github.trapnouz.deadwake.client;

import com.mojang.blaze3d.vertex.PoseStack;
import io.github.trapnouz.deadwake.client.zombie.KindRenderState;
import io.github.trapnouz.deadwake.client.zombie.KindZombieRenderer;
import io.github.trapnouz.deadwake.zombie.Injuries;
import io.github.trapnouz.deadwake.zombie.variant.ZombieKind;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.ZombieRenderState;
import net.minecraft.resources.Identifier;

/**
 * Blood soaking into a zombie as it is hurt, and raw stumps where parts have been lost. Crawlers,
 * runners and sburgs have their own blood and stump textures, painted for their own bodies.
 */
public class BloodLayer<S extends ZombieRenderState, M extends EntityModel<? super S>> extends RenderLayer<S, M> {
	public BloodLayer(RenderLayerParent<S, M> parent) {
		super(parent);
	}

	@Override
	public void submit(PoseStack poseStack, SubmitNodeCollector collector, int light, S state, float yRot, float xRot) {
		ZombieKind kind = state instanceof KindRenderState k ? k.kind : ZombieKind.WALKER;
		int wounds = state.getDataOrDefault(ZombieVisuals.WOUNDS, 0);
		if (wounds > 0) {
			int level = Math.min(wounds, 3);
			Identifier blood = kind == ZombieKind.WALKER ? ZombieVisuals.BLOOD[level - 1] : KindZombieRenderer.texture(kind, "blood_" + level);
			coloredCutoutModelCopyLayerRender(this.getParentModel(), blood, poseStack, collector, light, state, -1, 1);
		}
		Injuries injuries = state.getDataOrDefault(ZombieVisuals.INJURIES, Injuries.NONE);
		if (injuries.headless()) {
			this.stump(kind, ZombieVisuals.STUMP_HEAD, "stump_head", poseStack, collector, light, state);
		}
		if (injuries.noLeftArm()) {
			this.stump(kind, ZombieVisuals.STUMP_LEFT_ARM, "stump_left_arm", poseStack, collector, light, state);
		}
		if (injuries.noRightArm()) {
			this.stump(kind, ZombieVisuals.STUMP_RIGHT_ARM, "stump_right_arm", poseStack, collector, light, state);
		}
	}

	private void stump(ZombieKind kind, Identifier walker, String name, PoseStack poseStack, SubmitNodeCollector collector, int light, S state) {
		Identifier texture = kind == ZombieKind.WALKER ? walker : KindZombieRenderer.texture(kind, name);
		coloredCutoutModelCopyLayerRender(this.getParentModel(), texture, poseStack, collector, light, state, -1, 2);
	}
}
