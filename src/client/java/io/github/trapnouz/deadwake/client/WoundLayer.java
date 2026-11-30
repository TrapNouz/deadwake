package io.github.trapnouz.deadwake.client;

import com.mojang.blaze3d.vertex.PoseStack;
import io.github.trapnouz.deadwake.Deadwake;
import io.github.trapnouz.deadwake.client.zombie.KindRenderState;
import io.github.trapnouz.deadwake.client.zombie.KindZombieRenderer;
import io.github.trapnouz.deadwake.zombie.WoundMarks;
import io.github.trapnouz.deadwake.zombie.variant.ZombieKind;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.ZombieRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;
import java.util.function.Function;

/**
 * Draws a zombie's head and torso with the weapon marks carved into them (see {@link WoundMesh}),
 * in place of the plain boxes, which are hidden while they are marked.
 */
public class WoundLayer<S extends ZombieRenderState, M extends HumanoidModel<S>> extends RenderLayer<S, M> {
	public static final Identifier FLESH = Deadwake.id("textures/entity/wound_flesh.png");
	/** The models this layer draws for (their armour models share the class but must keep their boxes). */
	static final Set<Object> MAIN_MODELS = Collections.newSetFromMap(new IdentityHashMap<>());

	private final Function<S, Identifier> texture;

	public WoundLayer(RenderLayerParent<S, M> parent, Function<S, Identifier> texture) {
		super(parent);
		this.texture = texture;
		MAIN_MODELS.add(parent.getModel());
	}

	public static boolean isMainModel(Object model) {
		return MAIN_MODELS.contains(model);
	}

	/** Whether a part has a box of its own to carve the marks into. */
	public static boolean canCarve(ModelPart part) {
		return firstCube(part) != null;
	}

	public static boolean isMarked(List<WoundMarks.Mark> marks, byte part) {
		return marked(marks, part);
	}

	/** Marks on the given part. */
	static boolean marked(List<WoundMarks.Mark> marks, byte part) {
		for (WoundMarks.Mark mark : marks) {
			if (mark.part() == part) {
				return true;
			}
		}
		return false;
	}

	@Override
	public void submit(PoseStack poseStack, SubmitNodeCollector collector, int light, S state, float yRot, float xRot) {
		List<WoundMarks.Mark> marks = state.getData(ZombieVisuals.MARKS);
		if (marks == null || marks.isEmpty() || state.isInvisible) {
			return;
		}
		M model = this.getParentModel();
		Identifier skin = this.texture.apply(state);
		ZombieKind kind = state instanceof KindRenderState k ? k.kind : ZombieKind.WALKER;
		int wounds = state.getDataOrDefault(ZombieVisuals.WOUNDS, 0);
		Identifier blood = wounds <= 0 ? null : kind == ZombieKind.WALKER ? ZombieVisuals.BLOOD[Math.min(wounds, 3) - 1]
			: KindZombieRenderer.texture(kind, "blood_" + Math.min(wounds, 3));
		int overlay = LivingEntityRenderer.getOverlayCoords(state, 0.0F);
		if (model.head.visible && marked(marks, WoundMarks.HEAD)) {
			this.draw(poseStack, collector, light, overlay, model.head, marks, WoundMarks.HEAD, skin, blood);
		}
		if (model.body.visible && marked(marks, WoundMarks.BODY)) {
			this.draw(poseStack, collector, light, overlay, model.body, marks, WoundMarks.BODY, skin, blood);
		}
	}

	private void draw(PoseStack poseStack, SubmitNodeCollector collector, int light, int overlay, ModelPart part, List<WoundMarks.Mark> marks,
		byte which, Identifier skin, Identifier blood) {
		ModelPart.Cube cube = firstCube(part);
		if (cube == null) {
			return;
		}
		WoundMesh mesh = WoundMesh.get(marks, which, cube);
		poseStack.pushPose();
		this.getParentModel().root().translateAndRotate(poseStack);
		part.translateAndRotate(poseStack);
		collector.submitCustomGeometry(poseStack, RenderTypes.entityCutout(skin), (pose, buffer) -> mesh.emitSkin(pose, buffer, light, overlay, -1));
		collector.submitCustomGeometry(poseStack, RenderTypes.entityCutout(FLESH), (pose, buffer) -> mesh.emitFlesh(pose, buffer, light, overlay));
		if (blood != null) {
			collector.order(1).submitCustomGeometry(poseStack, RenderTypes.entityCutout(blood),
				(pose, buffer) -> mesh.emitSkin(pose, buffer, light, overlay, -1));
		}
		poseStack.popPose();
	}

	private static ModelPart.Cube firstCube(ModelPart part) {
		ModelPart.Cube[] found = new ModelPart.Cube[1];
		part.visit(new PoseStack(), (pose, path, index, cube) -> {
			if (found[0] == null && path.isEmpty()) {
				found[0] = cube;
			}
		});
		return found[0];
	}
}
