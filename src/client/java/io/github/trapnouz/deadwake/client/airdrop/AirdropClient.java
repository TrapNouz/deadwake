package io.github.trapnouz.deadwake.client.airdrop;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import io.github.trapnouz.deadwake.Deadwake;
import io.github.trapnouz.deadwake.airdrop.AirdropPlane;
import io.github.trapnouz.deadwake.airdrop.Airdrops;
import io.github.trapnouz.deadwake.airdrop.FallingCrate;
import io.github.trapnouz.deadwake.client.zombie.JsonModels;
import io.github.trapnouz.deadwake.registry.ModSounds;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientEntityEvents;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.ModelLayerRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.DisplayRenderer;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.block.BlockModelResolver;
import net.minecraft.client.renderer.block.BlockModelRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;

/** How airdrops look and sound: the cargo plane overhead and the crate under its parachute. */
public final class AirdropClient {
	static final ModelLayerLocation PLANE_LAYER = new ModelLayerLocation(Deadwake.id("cargo_plane"), "main");
	static final Identifier PLANE_TEXTURE = Deadwake.id("textures/entity/cargo_plane.png");
	static final Identifier CHUTE_TEXTURE = Deadwake.id("textures/entity/parachute.png");

	private AirdropClient() {
	}

	public static void init() {
		ModelLayerRegistry.registerModelLayer(PLANE_LAYER, () -> JsonModels.load("cargo_plane"));
		EntityRendererRegistry.register(Airdrops.PLANE, PlaneRenderer::new);
		EntityRendererRegistry.register(Airdrops.FALLING_CRATE, CrateRenderer::new);
		ClientEntityEvents.ENTITY_LOAD.register((entity, level) -> {
			if (entity instanceof AirdropPlane plane) {
				Minecraft.getInstance().getSoundManager().play(new PlaneSound(plane));
			}
		});
	}

	// ------------------------------------------------------------------ the plane

	public static class PlaneState extends EntityRenderState {
		float yRot;
	}

	static class PlaneModel extends Model<PlaneState> {
		private final ModelPart[] props;

		PlaneModel(ModelPart root) {
			super(root, RenderTypes::entityCutout);
			var lookup = root.createPartLookup();
			this.props = new ModelPart[] {lookup.apply("engine_l1_prop"), lookup.apply("engine_l2_prop"), lookup.apply("engine_r1_prop"),
				lookup.apply("engine_r2_prop")};
		}

		@Override
		public void setupAnim(PlaneState state) {
			super.setupAnim(state);
			for (ModelPart p : this.props) {
				if (p != null) {
					p.zRot = state.ageInTicks * 1.9F;
				}
			}
		}
	}

	static class PlaneRenderer extends EntityRenderer<AirdropPlane, PlaneState> {
		private final PlaneModel model;

		PlaneRenderer(EntityRendererProvider.Context context) {
			super(context);
			this.model = new PlaneModel(context.bakeLayer(PLANE_LAYER));
			this.shadowRadius = 0.0F;
		}

		@Override
		public PlaneState createRenderState() {
			return new PlaneState();
		}

		@Override
		public void extractRenderState(AirdropPlane entity, PlaneState state, float partial) {
			super.extractRenderState(entity, state, partial);
			state.yRot = entity.getYRot();
		}

		@Override
		public void submit(PlaneState state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
			poseStack.pushPose();
			poseStack.rotateDegrees(Axis.YP, 180.0F - state.yRot);
			// Model units are a quarter block.
			poseStack.scale(-4.0F, -4.0F, 4.0F);
			collector.submitModel(this.model, state, poseStack, RenderTypes.entityCutout(PLANE_TEXTURE), state.lightCoords, OverlayTexture.NO_OVERLAY, 0);
			poseStack.popPose();
			super.submit(state, poseStack, collector, camera);
		}
	}

	/** The drone of four engines, following the plane; it carries about 250 blocks. */
	static class PlaneSound extends AbstractTickableSoundInstance {
		private final AirdropPlane plane;

		PlaneSound(AirdropPlane plane) {
			super(ModSounds.CARGO_PLANE.value(), SoundSource.NEUTRAL, SoundInstance.createUnseededRandom());
			this.plane = plane;
			this.looping = true;
			this.delay = 0;
			this.volume = 16.0F;
			this.x = plane.getX();
			this.y = plane.getY();
			this.z = plane.getZ();
		}

		@Override
		public boolean canStartSilent() {
			return true;
		}

		@Override
		public void tick() {
			if (this.plane.isRemoved()) {
				this.stop();
				return;
			}
			this.x = this.plane.getX();
			this.y = this.plane.getY();
			this.z = this.plane.getZ();
		}
	}

	// ------------------------------------------------------------------ the crate on its parachute

	public static class CrateState extends EntityRenderState {
		final BlockModelRenderState crate = new BlockModelRenderState();
		float age;
	}

	static class CrateRenderer extends EntityRenderer<FallingCrate, CrateState> {
		private final BlockModelResolver blocks;

		CrateRenderer(EntityRendererProvider.Context context) {
			super(context);
			this.blocks = context.getBlockModelResolver();
			this.shadowRadius = 0.6F;
		}

		@Override
		public CrateState createRenderState() {
			return new CrateState();
		}

		@Override
		public void extractRenderState(FallingCrate entity, CrateState state, float partial) {
			super.extractRenderState(entity, state, partial);
			state.age = entity.age() + partial;
			this.blocks.update(state.crate, Airdrops.CRATE.defaultBlockState(), DisplayRenderer.BLOCK_DISPLAY_CONTEXT);
		}

		@Override
		public void submit(CrateState state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
			poseStack.pushPose();
			// The whole rig rocks gently under the canopy, pivoting about the canopy.
			float rock = (float) FallingCrate.sway(state.age) * 22.0F;
			poseStack.translate(0.0F, 6.0F, 0.0F);
			poseStack.rotateDegrees(Axis.ZP, rock);
			poseStack.rotateDegrees(Axis.XP, rock * 0.4F);
			poseStack.translate(0.0F, -6.0F, 0.0F);
			poseStack.pushPose();
			poseStack.translate(-0.5F, 0.0F, -0.5F);
			state.crate.submit(poseStack, collector, state.lightCoords, OverlayTexture.NO_OVERLAY, state.outlineColor);
			poseStack.popPose();
			canopy(poseStack, collector, state.lightCoords, state.age);
			poseStack.popPose();
			super.submit(state, poseStack, collector, camera);
		}

		/**
		 * The canopy: a shallow dome of eight gores, 2.5 blocks across, 5 blocks up, breathing a little;
		 * and the rigging lines from its rim down to the crate's top corners.
		 */
		private static void canopy(PoseStack poseStack, SubmitNodeCollector collector, int light, float age) {
			float breathe = 1.0F + 0.03F * Mth.sin(age * 0.25F);
			float radius = 2.5F * breathe;
			float rim = 5.0F;
			float crown = 6.0F;
			int gores = 8;
			collector.submitCustomGeometry(poseStack, RenderTypes.entityCutout(CHUTE_TEXTURE), (pose, buffer) -> {
				for (int i = 0; i < gores; i++) {
					float a0 = i * Mth.TWO_PI / gores;
					float a1 = (i + 1) * Mth.TWO_PI / gores;
					// Two rings: the rim and halfway up, so the dome bulges.
					float midR = radius * 0.72F;
					float midY = crown - 0.35F;
					quad(buffer, pose, light,
						Mth.cos(a0) * radius, rim, Mth.sin(a0) * radius, Mth.cos(a1) * radius, rim, Mth.sin(a1) * radius,
						Mth.cos(a1) * midR, midY, Mth.sin(a1) * midR, Mth.cos(a0) * midR, midY, Mth.sin(a0) * midR, i * 0.125F, (i + 1) * 0.125F, 1.0F, 0.5F);
					quad(buffer, pose, light,
						Mth.cos(a0) * midR, midY, Mth.sin(a0) * midR, Mth.cos(a1) * midR, midY, Mth.sin(a1) * midR,
						0, crown, 0, 0, crown, 0, i * 0.125F, (i + 1) * 0.125F, 0.5F, 0.0F);
				}
			});
			// Rigging lines: thin dark quads from the rim to the crate's top corners.
			collector.submitCustomGeometry(poseStack, RenderTypes.entityCutout(CHUTE_TEXTURE), (pose, buffer) -> {
				for (int i = 0; i < gores; i++) {
					float a = i * Mth.TWO_PI / gores;
					float rx = Mth.cos(a) * radius;
					float rz = Mth.sin(a) * radius;
					float cx = Math.signum(Mth.cos(a + 0.4F)) * 0.45F;
					float cz = Math.signum(Mth.sin(a + 0.4F)) * 0.45F;
					float w = 0.02F;
					quad(buffer, pose, light, rx - w, rim, rz, rx + w, rim, rz, cx + w, 1.0F, cz, cx - w, 1.0F, cz, 0.06F, 0.07F, 0.5F, 0.51F);
					quad(buffer, pose, light, rx, rim, rz - w, rx, rim, rz + w, cx, 1.0F, cz + w, cx, 1.0F, cz - w, 0.06F, 0.07F, 0.5F, 0.51F);
				}
			});
		}

		private static void quad(VertexConsumer b, PoseStack.Pose pose, int light, float x0, float y0, float z0, float x1, float y1, float z1,
			float x2, float y2, float z2, float x3, float y3, float z3, float u0, float u1, float v0, float v1) {
			v(b, pose, light, x0, y0, z0, u0, v0);
			v(b, pose, light, x1, y1, z1, u1, v0);
			v(b, pose, light, x2, y2, z2, u1, v1);
			v(b, pose, light, x3, y3, z3, u0, v1);
			// And the other side, so it shows from below and above.
			v(b, pose, light, x3, y3, z3, u0, v1);
			v(b, pose, light, x2, y2, z2, u1, v1);
			v(b, pose, light, x1, y1, z1, u1, v0);
			v(b, pose, light, x0, y0, z0, u0, v0);
		}

		private static void v(VertexConsumer b, PoseStack.Pose pose, int light, float x, float y, float z, float u, float vv) {
			b.addVertex(pose, x, y, z).setColor(-1).setUv(u, vv).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, 0, 1, 0);
		}
	}
}
