package io.github.trapnouz.deadwake.client.gun;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import io.github.trapnouz.deadwake.Deadwake;
import io.github.trapnouz.deadwake.client.anim.FirstPersonRig;
import io.github.trapnouz.deadwake.gun.GunComponents;
import io.github.trapnouz.deadwake.gun.GunItem;
import io.github.trapnouz.deadwake.gun.GunSpec;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;

/**
 * Draws the gun you're holding in first person: the detailed model, posed by {@link GunAnimator},
 * and both of your arms holding it where each animation puts the hands (on the grip, round the
 * forend, on the magazine on its way in, at the bolt...). The arms reach back to the shoulders.
 */
public final class GunFirstPerson {
	private static final Identifier FLASH = Deadwake.id("textures/effect/muzzle_flash.png");
	/** Where each shoulder is, in camera space: the arms reach back to these. */
	private static final Vector3f RIGHT_SHOULDER = new Vector3f(0.46F, -1.00F, -0.30F);
	private static final Vector3f LEFT_SHOULDER = new Vector3f(-0.46F, -1.00F, -0.30F);
	/** Where a hand goes to fetch something from a pouch on the belt (below the view). */
	private static final Vector3f BELT = new Vector3f(-0.40F, -1.15F, -0.85F);

	/** Holding a gun, the arms are drawn slimmer, so they don't fill the view. */
	private static final float ARM_THICKNESS = 0.7F;

	private static final Map<String, GunModel> MODELS = new HashMap<>();
	private static final Map<String, Map<String, Matrix4f>> REST = new HashMap<>();
	private static final GunModel.Pose POSE = new GunModel.Pose();

	private GunFirstPerson() {
	}

	public static void clear() {
		MODELS.clear();
		REST.clear();
	}

	public static GunModel model(String gun) {
		return MODELS.computeIfAbsent(gun, g -> new GunModel(Minecraft.getInstance().getEntityModels().bakeLayer(GunAssets.layer(g))));
	}

	/** Each part's placement (in the model's own 1/16 scale), as posed now. */
	private static Map<String, Matrix4f> partMatrices(GunModel model) {
		Map<String, Matrix4f> out = new HashMap<>();
		model.root().visit(new PoseStack(), (pose, path, index, cube) -> {
			String name = path.substring(path.lastIndexOf('/') + 1);
			out.putIfAbsent(name, new Matrix4f(pose.pose()));
		});
		return out;
	}

	public static void render(AvatarRenderState avatar, ItemStack stack, GunItem gun, float partial, PoseStack poseStack,
		SubmitNodeCollector collector, int light) {
		GunSpec spec = gun.spec();
		String name = spec.id();
		GunRigs.Rig rig = GunRigs.get(name);
		GunModel model = model(name);
		GunAnimator.Frame frame = GunAnimator.frame(rig, spec, stack, partial);

		// Rest placements of the parts, to carry anchors along with them.
		Map<String, Matrix4f> rest = REST.computeIfAbsent(name, k -> {
			POSE.clear();
			model.setupAnim(POSE);
			return partMatrices(model);
		});
		pose(POSE, rig, spec, stack, frame, partial);
		model.setupAnim(POSE);
		Map<String, Matrix4f> posed = partMatrices(model);

		Matrix4f gunMatrix = gunMatrix(rig, frame);
		boolean scoped = spec.hasScope() && frame.aim > 0.85F;
		if (!scoped) {
			poseStack.pushPose();
			poseStack.mulPose(gunMatrix);
			float k = GunRigs.UNIT * 16.0F;
			poseStack.scale(-k, -k, k);
			collector.submitModel(model, POSE, poseStack, RenderTypes.entityCutout(GunAssets.texture(name)), light, OverlayTexture.NO_OVERLAY, 0);
			poseStack.popPose();
			if (frame.flash && frame.clip == null) {
				flash(poseStack, collector, gunMatrix, anchor(name, null, "muzzle", 0, 0, 0, rest, posed));
			}
		}
		// The hands.
		if (!scoped) {
			hand(true, rig.restRight, frame.clip == null ? null : frame.clip.right, frame.t, name, gunMatrix, rest, posed, avatar, poseStack, collector, light);
			hand(false, rig.restLeft, frame.clip == null ? null : frame.clip.left, frame.t, name, gunMatrix, rest, posed, avatar, poseStack, collector, light);
		}
	}

	/** The parts as they are now: the clip's moves, the shot's, and what the gun's state says. */
	private static void pose(GunModel.Pose pose, GunRigs.Rig rig, GunSpec spec, ItemStack stack, GunAnimator.Frame frame, float partial) {
		pose.clear();
		addBones(pose, frame.clip, frame.t);
		addBones(pose, frame.fire, frame.fireT);
		if (frame.clip != null) {
			for (String bone : frame.clip.shown.keySet()) {
				Boolean shown = frame.clip.shown(bone, frame.t);
				if (shown != null) {
					pose.show(bone, shown);
				}
			}
		}
		int ammo = GunItem.getAmmo(stack);
		boolean reloading = stack.has(GunComponents.RELOAD);
		boolean shotNow = frame.fire != null && frame.fireT < 1.0F;
		if (ammo == 0 && !reloading && !shotNow && frame.clip == null) {
			// Locked open on an empty magazine.
			if (spec.id().equals("pistol")) {
				pose.move("slide", 0, 0, 3.8F, 0, 0, 0);
			} else if (spec.id().equals("assault_rifle")) {
				pose.move("bolt_carrier", 0, 0, 4.5F, 0, 0, 0);
			}
		}
		if (spec.action() == GunSpec.Action.REVOLVER) {
			// The cylinder turns a chamber with every shot.
			float since = GunAnimator.ticksSinceShot(partial);
			float turn = GunAnimator.shots() - (since < 1.5F ? 1.0F - Mth.clamp(since / 1.5F, 0, 1) : 0);
			pose.move("cylinder", 0, 0, 0, 0, 0, turn * Mth.PI / 3.0F);
		}
	}

	private static void addBones(GunModel.Pose pose, @Nullable GunClip clip, float t) {
		if (clip == null) {
			return;
		}
		for (Map.Entry<String, java.util.List<GunClip.Key>> e : clip.bones.entrySet()) {
			GunClip.Key k = GunClip.sample(e.getValue(), t);
			if (k != null) {
				pose.move(e.getKey(), k.x(), k.y(), k.z(), k.a() * Mth.DEG_TO_RAD, k.b() * Mth.DEG_TO_RAD, k.c() * Mth.DEG_TO_RAD);
			}
		}
	}

	/**
	 * Where the gun's origin is (camera space) and how it's turned: between the hip and the sights,
	 * lowered at a run, plus the clip's movement, the kick of the last shot and the sway, all turning
	 * about the grip.
	 */
	/** The clips' gun movements were set out for a smaller gun nearer the eye: scaled to match. */
	private static final float CLIP_MOVE = 1.8F;

	public static Matrix4f gunMatrix(GunRigs.Rig rig, GunAnimator.Frame frame) {
		Vector3f sight = toCamera(GunAssets.anchor(rig.gun, "sight"));
		Vector3f grip = toCamera(GunAssets.anchor(rig.gun, "grip"));
		float a = frame.aim * frame.aim * (3 - 2 * frame.aim);
		float x = Mth.lerp(a, rig.hipX, -sight.x);
		float y = Mth.lerp(a, rig.hipY, -sight.y);
		float z = Mth.lerp(a, rig.hipZ, -rig.adsDistance - sight.z);
		float yaw = Mth.lerp(a, rig.hipYaw, 0);
		float pitch = Mth.lerp(a, rig.hipPitch, 0);
		float roll = Mth.lerp(a, rig.hipRoll, 0);
		float s = frame.sprint;
		x += s * 0.03F;
		y += s * -0.06F;
		z += s * 0.04F;
		yaw += s * 28;
		pitch += s * -18;
		roll += s * 12;
		Matrix4f m = new Matrix4f().translate(x, y, z).rotateY(yaw * Mth.DEG_TO_RAD).rotateX(pitch * Mth.DEG_TO_RAD).rotateZ(roll * Mth.DEG_TO_RAD);
		GunClip.Key c = frame.clip == null ? null : GunClip.sample(frame.clip.gun, frame.t);
		if (c != null) {
			m.translate(c.x() * CLIP_MOVE, c.y() * CLIP_MOVE, c.z() * CLIP_MOVE);
		}
		// Reloading, it's brought in toward the middle of the view, where the hands can work on it.
		if (frame.present > 0) {
			float p = frame.present * frame.present * (3 - 2 * frame.present);
			m.translate(-0.24F * p, 0.20F * p, -0.18F * p);
		}
		m.translate(0, 0, frame.kickZ);
		m.translate(grip);
		m.rotateY((frame.swayYaw * -1.0F + (c == null ? 0 : c.a())) * Mth.DEG_TO_RAD);
		m.rotateX((frame.kickPitch + frame.swayPitch * -1.0F + (c == null ? 0 : c.b())) * Mth.DEG_TO_RAD);
		m.rotateZ((c == null ? 0 : c.c()) * Mth.DEG_TO_RAD);
		m.translate(-grip.x, -grip.y, -grip.z);
		return m;
	}

	/** A point in the model (units: x left, y down, z back) in the gun's camera-space frame. */
	public static Vector3f toCamera(Vector3f units) {
		return new Vector3f(-units.x * GunRigs.UNIT, -units.y * GunRigs.UNIT, units.z * GunRigs.UNIT);
	}

	/** An anchor on a part (as the part is posed now), plus an offset, in model units. */
	private static Vector3f anchor(String gun, @Nullable String bone, String anchor, float ox, float oy, float oz,
		Map<String, Matrix4f> rest, Map<String, Matrix4f> posed) {
		Vector3f a = GunAssets.anchor(gun, anchor);
		if (bone != null && rest.containsKey(bone) && posed.containsKey(bone)) {
			Vector3f p = new Vector3f(a).div(16.0F);
			new Matrix4f(rest.get(bone)).invert().transformPosition(p);
			posed.get(bone).transformPosition(p);
			a = p.mul(16.0F);
		}
		return a.add(ox, oy, oz);
	}

	private static void hand(boolean right, GunClip.HandKey restKey, java.util.@Nullable List<GunClip.HandKey> keys, float t, String gun, Matrix4f gunMatrix,
		Map<String, Matrix4f> rest, Map<String, Matrix4f> posed, AvatarRenderState avatar, PoseStack poseStack, SubmitNodeCollector collector, int light) {
		Vector3f at;
		float roll;
		Object[] between = keys == null || keys.isEmpty() ? null : GunClip.handAt(keys, t);
		if (between == null) {
			at = handPoint(restKey, gun, gunMatrix, rest, posed);
			roll = restKey.roll();
		} else {
			GunClip.HandKey k0 = (GunClip.HandKey) between[0];
			GunClip.HandKey k1 = (GunClip.HandKey) between[1];
			float f = (Float) between[2];
			at = handPoint(k0, gun, gunMatrix, rest, posed).lerp(handPoint(k1, gun, gunMatrix, rest, posed), f);
			roll = Mth.lerp(f, k0.roll(), k1.roll());
		}
		Vector3f shoulder = right ? RIGHT_SHOULDER : LEFT_SHOULDER;
		Vector3f d = new Vector3f(shoulder).sub(at).normalize();
		float yaw = (float) Math.atan2(d.x, d.z);
		float pitch = (float) -Math.asin(Mth.clamp(d.y, -1, 1));
		Matrix4f hand = new Matrix4f().translate(at).rotateY(yaw).rotateX(pitch).rotateZ((right ? roll : -roll) * Mth.DEG_TO_RAD);
		FirstPersonRig.drawArm(hand, right, ARM_THICKNESS, avatar, poseStack, collector, light);
	}

	private static Vector3f handPoint(GunClip.HandKey key, String gun, Matrix4f gunMatrix, Map<String, Matrix4f> rest, Map<String, Matrix4f> posed) {
		if ("belt".equals(key.anchor())) {
			return new Vector3f(BELT);
		}
		Vector3f units = anchor(gun, key.bone(), key.anchor(), key.x(), key.y(), key.z(), rest, posed);
		return gunMatrix.transformPosition(toCamera(units));
	}

	/** A bright, ragged flash at the muzzle for a moment after a shot. */
	private static void flash(PoseStack poseStack, SubmitNodeCollector collector, Matrix4f gunMatrix, Vector3f muzzleUnits) {
		Vector3f at = gunMatrix.transformPosition(toCamera(muzzleUnits));
		RenderType type = RenderTypes.eyes(FLASH);
		float size = 0.12F + Minecraft.getInstance().level.getRandom().nextFloat() * 0.05F;
		float spin = Minecraft.getInstance().level.getRandom().nextFloat() * Mth.TWO_PI;
		poseStack.pushPose();
		poseStack.translate(at.x, at.y, at.z - 0.02F);
		poseStack.mulPose(new Matrix4f().rotateZ(spin));
		collector.submitCustomGeometry(poseStack, type, (pose, buffer) -> {
			vertex(buffer, pose, -size, -size, 0, 1);
			vertex(buffer, pose, size, -size, 1, 1);
			vertex(buffer, pose, size, size, 1, 0);
			vertex(buffer, pose, -size, size, 0, 0);
		});
		poseStack.popPose();
	}

	private static void vertex(VertexConsumer buffer, PoseStack.Pose pose, float x, float y, float u, float v) {
		buffer.addVertex(pose, x, y, 0).setColor(-1).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, 0, 0, 1);
	}
}
