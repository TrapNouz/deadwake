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
	/** Crawler, runner and sburg parts have their own models, cut from their own bodies. */
	private final BodyPartModel[] kindModels;
	private static final io.github.trapnouz.deadwake.zombie.variant.ZombieKind[] KINDS = {
		io.github.trapnouz.deadwake.zombie.variant.ZombieKind.CRAWLER, io.github.trapnouz.deadwake.zombie.variant.ZombieKind.RUNNER,
		io.github.trapnouz.deadwake.zombie.variant.ZombieKind.SBURG, io.github.trapnouz.deadwake.zombie.variant.ZombieKind.BREACHER,
		io.github.trapnouz.deadwake.zombie.variant.ZombieKind.ROTCAP};

	public BodyPartRenderer(EntityRendererProvider.Context context) {
		super(context);
		this.model = new BodyPartModel(context.bakeLayer(BodyPartModel.LAYER));
		this.kindModels = new BodyPartModel[KINDS.length];
		for (int i = 0; i < KINDS.length; i++) {
			this.kindModels[i] = new BodyPartModel(context.bakeLayer(io.github.trapnouz.deadwake.client.zombie.KindZombieRenderer.partsLayer(KINDS[i])));
		}
		this.shadowRadius = 0.15F;
	}

	private int kindIndex(int variant) {
		return variant - BodyPartEntity.CRAWLER;
	}

	@Override
	public BodyPartRenderState createRenderState() {
		return new BodyPartRenderState();
	}

	@Override
	public void extractRenderState(BodyPartEntity entity, BodyPartRenderState state, float partialTicks) {
		super.extractRenderState(entity, state, partialTicks);
		state.part = entity.part();
		state.variant = entity.variant();
		int kind = this.kindIndex(state.variant);
		state.texture = kind >= 0 && kind < KINDS.length ? io.github.trapnouz.deadwake.client.zombie.KindZombieRenderer.texture(KINDS[kind], "")
			: SKINS[Mth.clamp(entity.variant(), 0, SKINS.length - 1)];
		// A walker's head or arm keeps the skin its zombie wore.
		java.util.UUID owner = entity.owner();
		if (owner != null && (entity.variant() == BodyPartEntity.ZOMBIE || entity.variant() == BodyPartEntity.HUSK) && !entity.isBabyPart()) {
			Identifier walker = WalkerSkins.skin(entity.variant() == BodyPartEntity.HUSK ? "husk" : "zombie", WalkerSkins.seed(owner));
			if (walker != null) {
				state.texture = walker;
			}
		}
		state.rotX = Mth.lerp(partialTicks, entity.rotXO, entity.rotX);
		state.rotZ = Mth.lerp(partialTicks, entity.rotZO, entity.rotZ);
		state.yaw = entity.getYRot();
		state.scale = entity.isBabyPart() ? 0.6F : entity.variant() == BodyPartEntity.SBURG ? 1.35F
			: entity.variant() == BodyPartEntity.BREACHER ? 1.6F : 1.0F;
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
		int kind = this.kindIndex(state.variant);
		if (kind >= 0 && kind < KINDS.length) {
			// The kinds' skins already show the torn ends.
			collector.submitModel(this.kindModels[kind], state, poseStack, state.texture, state.lightCoords, OverlayTexture.NO_OVERLAY, state.outlineColor);
			poseStack.popPose();
			super.submit(state, poseStack, collector, camera);
			return;
		}
		collector.submitModel(this.model, state, poseStack, state.texture, state.lightCoords, OverlayTexture.NO_OVERLAY, state.outlineColor);
		BodyPartRenderState stump = new BodyPartRenderState();
		stump.part = state.part;
		stump.stumpPass = true;
		collector.order(1).submitModel(this.model, stump, poseStack, STUMP, state.lightCoords, OverlayTexture.NO_OVERLAY, state.outlineColor);
		poseStack.popPose();
		super.submit(state, poseStack, collector, camera);
	}
}
