package io.github.trapnouz.deadwake.client.ragdoll;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.joml.Matrix3d;
import org.joml.Matrix3f;
import org.joml.Vector3d;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

/**
 * A dead zombie's body as a ragdoll: a skeleton of points joined by bones (Verlet physics), falling
 * under gravity, colliding with the blocks around it and sliding to a stop with friction. The torso is
 * held rigid; the head, arms and legs swing from it, with limits so a neck or hip can't bend further
 * than a real one. Each model part is then drawn along its bones.
 *
 * <p>Built from the pose the zombie was in at the moment it died, so it goes down from there.
 * Everything happens on the client and in world space; positions are in blocks.
 */
public final class Ragdoll {
	// The skeleton's points.
	static final int NECK = 0;
	static final int R_SHOULDER = 1;
	static final int L_SHOULDER = 2;
	static final int R_HIP = 3;
	static final int L_HIP = 4;
	static final int CHEST = 5;
	static final int BACK = 6;
	static final int TORSO = 7;
	static final int HEAD = 8;
	static final int R_HAND = 9;
	static final int L_HAND = 10;
	static final int R_FOOT = 11;
	static final int L_FOOT = 12;
	static final int POINTS = 13;
	/** The points held together as one rigid torso. */
	static final int TORSO_POINTS = 8;

	// The model parts it moves.
	public static final int PART_HEAD = 0;
	public static final int PART_BODY = 1;
	public static final int PART_RIGHT_ARM = 2;
	public static final int PART_LEFT_ARM = 3;
	public static final int PART_RIGHT_LEG = 4;
	public static final int PART_LEFT_LEG = 5;
	public static final int PARTS = 6;

	/** Blocks per tick squared (a little under real gravity at this scale, as it reads best). */
	static final double GRAVITY = 0.04;
	static final int SUBSTEPS = 4;
	static final int ITERATIONS = 8;
	static final double AIR_DAMPING = 0.998;
	/** How much sliding speed a point in contact keeps each substep. */
	static final double FRICTION_KEEP = 0.62;
	/** After this many ticks of lying still it stops simulating. */
	static final int SETTLE_TICKS = 12;
	static final double STILL_SPEED = 0.0015;
	/** The model's offset under the entity's feet (LivingEntityRenderer translates by -1.501). */
	static final double MODEL_DROP = 1.501;

	private final double[] x = new double[POINTS];
	private final double[] y = new double[POINTS];
	private final double[] z = new double[POINTS];
	private final double[] px = new double[POINTS];
	private final double[] py = new double[POINTS];
	private final double[] pz = new double[POINTS];
	// Where the points were at the end of the previous tick, to draw between ticks.
	private final double[] tx = new double[POINTS];
	private final double[] ty = new double[POINTS];
	private final double[] tz = new double[POINTS];
	private final double[] radius = new double[POINTS];
	private final double[] nx = new double[POINTS];
	private final double[] ny = new double[POINTS];
	private final double[] nz = new double[POINTS];
	private final boolean[] touching = new boolean[POINTS];
	private final List<Bone> bones = new ArrayList<>();

	// Per part: its rotation and the model-to-world map when built, its driving frame then, and
	// where its pivot sat relative to its anchor point.
	private final Matrix3d[] startRotation = new Matrix3d[PARTS];
	private final Matrix3d[] startFrame = new Matrix3d[PARTS];
	private final Vector3d[] pivotOffset = new Vector3d[PARTS];
	private final int[] anchor = {NECK, NECK, R_SHOULDER, L_SHOULDER, R_HIP, L_HIP};

	private int age;
	private int stillFor;
	private boolean settled;

	/** A bone: two points kept this far apart, or (for a joint limit) at least this far apart. */
	private record Bone(int a, int b, double length, boolean atLeast) {
	}

	private Ragdoll() {
	}

	// ------------------------------------------------------------------ building it

	/**
	 * A ragdoll in the pose the model is in now. {@code origin} is where the entity is drawn, {@code
	 * bodyYaw} its body rotation, {@code scale} how big the model is drawn (entity scale times the
	 * kind's own), {@code push} the world direction of the killing blow and {@code motion} how the
	 * body was moving (blocks a tick).
	 */
	public static Ragdoll create(HumanoidModel<?> model, Vec3 origin, float bodyYaw, float scale, Vec3 push, Vec3 motion, long seed) {
		Ragdoll r = new Ragdoll();
		Matrix3d toWorld = new Matrix3d().rotationY((180.0F - bodyYaw) * Mth.DEG_TO_RAD).mul(new Matrix3d().scaling(-1, -1, 1));
		ModelPart[] parts = parts(model);
		float[] body = box(model.body, new float[] {-4, 0, -2, 4, 12, 2});
		float[] head = box(model.head, new float[] {-4, -8, -4, 4, 0, 4});
		float[] rArm = box(model.rightArm, new float[] {-3, -2, -2, 1, 10, 2});
		float[] lArm = box(model.leftArm, new float[] {-1, -2, -2, 3, 10, 2});
		float[] rLeg = box(model.rightLeg, new float[] {-2, 0, -2, 2, 12, 2});
		float[] lLeg = box(model.leftLeg, new float[] {-2, 0, -2, 2, 12, 2});
		float midY = (body[1] + body[4]) / 2;
		float midX = (body[0] + body[3]) / 2;
		r.place(NECK, pivot(model.head), toWorld, origin, scale);
		r.place(R_SHOULDER, pivot(model.rightArm), toWorld, origin, scale);
		r.place(L_SHOULDER, pivot(model.leftArm), toWorld, origin, scale);
		r.place(R_HIP, pivot(model.rightLeg), toWorld, origin, scale);
		r.place(L_HIP, pivot(model.leftLeg), toWorld, origin, scale);
		r.place(CHEST, local(model.body, midX, midY, body[2]), toWorld, origin, scale);
		r.place(BACK, local(model.body, midX, midY, body[5]), toWorld, origin, scale);
		r.place(TORSO, local(model.body, midX, midY, (body[2] + body[5]) / 2), toWorld, origin, scale);
		r.place(HEAD, local(model.head, (head[0] + head[3]) / 2, (head[1] + head[4]) / 2, (head[2] + head[5]) / 2), toWorld, origin, scale);
		// Hands and feet sit one limb-radius in from the ends, so their spheres reach the ends.
		r.place(R_HAND, local(model.rightArm, (rArm[0] + rArm[3]) / 2, rArm[4] - 2, (rArm[2] + rArm[5]) / 2), toWorld, origin, scale);
		r.place(L_HAND, local(model.leftArm, (lArm[0] + lArm[3]) / 2, lArm[4] - 2, (lArm[2] + lArm[5]) / 2), toWorld, origin, scale);
		r.place(R_FOOT, local(model.rightLeg, (rLeg[0] + rLeg[3]) / 2, rLeg[4] - 2, (rLeg[2] + rLeg[5]) / 2), toWorld, origin, scale);
		r.place(L_FOOT, local(model.leftLeg, (lLeg[0] + lLeg[3]) / 2, lLeg[4] - 2, (lLeg[2] + lLeg[5]) / 2), toWorld, origin, scale);

		double unit = scale / 16.0;
		double limb = 2.0 * unit;
		r.radius[NECK] = limb;
		r.radius[R_SHOULDER] = limb;
		r.radius[L_SHOULDER] = limb;
		r.radius[R_HIP] = limb;
		r.radius[L_HIP] = limb;
		r.radius[CHEST] = 0.5 * unit;
		r.radius[BACK] = 0.5 * unit;
		r.radius[TORSO] = Math.max(1.0, (body[5] - body[2]) / 2 - 0.5) * unit;
		r.radius[HEAD] = Math.min(head[3] - head[0], head[4] - head[1]) / 2 * unit;
		r.radius[R_HAND] = Math.min(rArm[3] - rArm[0], rArm[5] - rArm[2]) / 2 * unit;
		r.radius[L_HAND] = Math.min(lArm[3] - lArm[0], lArm[5] - lArm[2]) / 2 * unit;
		r.radius[R_FOOT] = Math.min(rLeg[3] - rLeg[0], rLeg[5] - rLeg[2]) / 2 * unit;
		r.radius[L_FOOT] = Math.min(lLeg[3] - lLeg[0], lLeg[5] - lLeg[2]) / 2 * unit;

		r.joints();
		for (int part = 0; part < PARTS; part++) {
			ModelPart p = parts[part];
			r.startRotation[part] = new Matrix3d(toWorld).mul(new Matrix3d().set(new Matrix3f().rotationZYX(p.zRot, p.yRot, p.xRot)));
			r.startFrame[part] = r.frame(part, 0.0F, true);
			Vector3d pivotWorld = toWorld(pivot(p), toWorld, origin, scale);
			int a = r.anchor[part];
			r.pivotOffset[part] = pivotWorld.sub(r.x[a], r.y[a], r.z[a]);
		}
		r.kick(push, motion, seed);
		r.snapshot();
		return r;
	}

	private static ModelPart[] parts(HumanoidModel<?> model) {
		return new ModelPart[] {model.head, model.body, model.rightArm, model.leftArm, model.rightLeg, model.leftLeg};
	}

	/** The part's own box {minX, minY, minZ, maxX, maxY, maxZ} in its local space, or the default. */
	private static float[] box(ModelPart part, float[] fallback) {
		float[][] found = new float[1][];
		part.visit(new com.mojang.blaze3d.vertex.PoseStack(), (pose, path, index, cube) -> {
			if (found[0] == null && path.isEmpty()) {
				found[0] = new float[] {cube.minX, cube.minY, cube.minZ, cube.maxX, cube.maxY, cube.maxZ};
			}
		});
		return found[0] != null ? found[0] : fallback;
	}

	private static Vector3d pivot(ModelPart part) {
		return new Vector3d(part.x, part.y, part.z);
	}

	/** A point in a part's local space, in model space with the part posed as it is now. */
	private static Vector3d local(ModelPart part, float lx, float ly, float lz) {
		Vector3f v = new Matrix3f().rotationZYX(part.zRot, part.yRot, part.xRot).transform(new Vector3f(lx, ly, lz));
		return new Vector3d(part.x + v.x, part.y + v.y, part.z + v.z);
	}

	/** Model space (sixteenths, y down) to world space, the way the renderer draws it. */
	private static Vector3d toWorld(Vector3d model, Matrix3d toWorld, Vec3 origin, float scale) {
		Vector3d v = new Vector3d(model.x / 16.0, model.y / 16.0 - MODEL_DROP, model.z / 16.0);
		toWorld.transform(v);
		return v.mul(scale).add(origin.x, origin.y, origin.z);
	}

	private void place(int i, Vector3d model, Matrix3d toWorld, Vec3 origin, float scale) {
		Vector3d w = toWorld(model, toWorld, origin, scale);
		this.x[i] = w.x;
		this.px[i] = w.x;
		this.y[i] = w.y;
		this.py[i] = w.y;
		this.z[i] = w.z;
		this.pz[i] = w.z;
	}

	/** The bones and the joint limits, from the pose it was built in (a standing body). */
	private void joints() {
		for (int a = 0; a < TORSO_POINTS; a++) {
			for (int b = a + 1; b < TORSO_POINTS; b++) {
				this.bone(a, b);
			}
		}
		// The head on its neck, bending forward, back or sideways only so far.
		this.bone(NECK, HEAD);
		this.bone(TORSO, HEAD);
		this.limit(HEAD, CHEST, 0.8);
		this.limit(HEAD, BACK, 0.8);
		this.limit(HEAD, R_SHOULDER, 0.7);
		this.limit(HEAD, L_SHOULDER, 0.7);
		// Arms swing freely from the shoulders but can't pass through the chest or the head.
		this.bone(R_SHOULDER, R_HAND);
		this.bone(L_SHOULDER, L_HAND);
		this.apart(R_HAND, TORSO, (this.radius[TORSO] + this.radius[R_HAND]) * 0.9);
		this.apart(L_HAND, TORSO, (this.radius[TORSO] + this.radius[L_HAND]) * 0.9);
		this.apart(R_HAND, HEAD, this.radius[HEAD] + this.radius[R_HAND] * 0.5);
		this.apart(L_HAND, HEAD, this.radius[HEAD] + this.radius[L_HAND] * 0.5);
		this.apart(R_HAND, L_HAND, (this.radius[R_HAND] + this.radius[L_HAND]) * 0.9);
		// Legs from the hips: well forward (sitting up), only a little back, and they don't cross.
		this.bone(R_HIP, R_FOOT);
		this.bone(L_HIP, L_FOOT);
		this.limit(R_FOOT, CHEST, 0.62);
		this.limit(L_FOOT, CHEST, 0.62);
		this.limit(R_FOOT, BACK, 0.8);
		this.limit(L_FOOT, BACK, 0.8);
		this.limit(R_FOOT, L_HIP, 0.93);
		this.limit(L_FOOT, R_HIP, 0.93);
		this.apart(R_FOOT, L_FOOT, (this.radius[R_FOOT] + this.radius[L_FOOT]) * 0.9);
	}

	private double distance(int a, int b) {
		return Math.sqrt(sq(this.x[a] - this.x[b]) + sq(this.y[a] - this.y[b]) + sq(this.z[a] - this.z[b]));
	}

	private void bone(int a, int b) {
		this.bones.add(new Bone(a, b, this.distance(a, b), false));
	}

	/** A joint limit: these two points may not come closer than this share of how far apart they start. */
	private void limit(int a, int b, double share) {
		this.bones.add(new Bone(a, b, this.distance(a, b) * share, true));
	}

	private void apart(int a, int b, double distance) {
		this.bones.add(new Bone(a, b, distance, true));
	}

	/**
	 * The blow that killed it carries the body over: the top of it most (a shot to the head throws it
	 * back), the feet a little the other way, the arms and head with some loose randomness.
	 */
	private void kick(Vec3 push, Vec3 motion, long seed) {
		java.util.Random random = new java.util.Random(seed);
		double low = Double.MAX_VALUE;
		double high = -Double.MAX_VALUE;
		for (int i = 0; i < POINTS; i++) {
			low = Math.min(low, this.y[i]);
			high = Math.max(high, this.y[i]);
		}
		double h = Math.max(0.1, high - low);
		double strength = 0.045 + random.nextDouble() * 0.025;
		for (int i = 0; i < POINTS; i++) {
			double up = (this.y[i] - low) / h;
			double s = -0.012 + strength * up * up;
			double loose = i >= HEAD ? 0.025 : 0.0;
			double vx = push.x * s + motion.x + (random.nextDouble() - 0.5) * loose;
			double vy = Math.max(0.0, motion.y) + (i == HEAD ? 0.02 : 0.0) + (random.nextDouble() - 0.5) * loose;
			double vz = push.z * s + motion.z + (random.nextDouble() - 0.5) * loose;
			// Verlet keeps velocity as the step from the last position (per substep).
			this.px[i] = this.x[i] - vx / SUBSTEPS;
			this.py[i] = this.y[i] - vy / SUBSTEPS;
			this.pz[i] = this.z[i] - vz / SUBSTEPS;
		}
	}

	private void snapshot() {
		System.arraycopy(this.x, 0, this.tx, 0, POINTS);
		System.arraycopy(this.y, 0, this.ty, 0, POINTS);
		System.arraycopy(this.z, 0, this.tz, 0, POINTS);
	}

	// ------------------------------------------------------------------ simulating it

	public void tick(ClientLevel level) {
		this.snapshot();
		this.age++;
		if (this.settled) {
			return;
		}
		List<AABB> blocks = this.blocksAround(level);
		double h = 1.0 / SUBSTEPS;
		double fall = GRAVITY * h * h;
		double fastest = 0.0;
		for (int step = 0; step < SUBSTEPS; step++) {
			for (int i = 0; i < POINTS; i++) {
				double vx = (this.x[i] - this.px[i]) * AIR_DAMPING;
				double vy = (this.y[i] - this.py[i]) * AIR_DAMPING;
				double vz = (this.z[i] - this.pz[i]) * AIR_DAMPING;
				this.px[i] = this.x[i];
				this.py[i] = this.y[i];
				this.pz[i] = this.z[i];
				this.x[i] += vx;
				this.y[i] += vy - fall;
				this.z[i] += vz;
				this.touching[i] = false;
			}
			for (int it = 0; it < ITERATIONS; it++) {
				for (Bone bone : this.bones) {
					this.solve(bone);
				}
				for (int i = 0; i < POINTS; i++) {
					this.collide(i, blocks);
				}
			}
			for (int i = 0; i < POINTS; i++) {
				if (this.touching[i]) {
					this.friction(i);
				}
				fastest = Math.max(fastest, Math.sqrt(sq(this.x[i] - this.px[i]) + sq(this.y[i] - this.py[i]) + sq(this.z[i] - this.pz[i])) * SUBSTEPS);
			}
		}
		this.stillFor = fastest < STILL_SPEED ? this.stillFor + 1 : 0;
		if (this.stillFor >= SETTLE_TICKS) {
			this.settled = true;
		}
	}

	private void solve(Bone bone) {
		int a = bone.a();
		int b = bone.b();
		double dx = this.x[b] - this.x[a];
		double dy = this.y[b] - this.y[a];
		double dz = this.z[b] - this.z[a];
		double d = Math.sqrt(dx * dx + dy * dy + dz * dz);
		if (d < 1.0E-7 || (bone.atLeast() && d >= bone.length())) {
			return;
		}
		double diff = (d - bone.length()) / d * 0.5;
		this.x[a] += dx * diff;
		this.y[a] += dy * diff;
		this.z[a] += dz * diff;
		this.x[b] -= dx * diff;
		this.y[b] -= dy * diff;
		this.z[b] -= dz * diff;
	}

	/** Pushes a point's sphere out of any block it has sunk into, and notes the surface it rests on. */
	private void collide(int i, List<AABB> blocks) {
		double r = this.radius[i];
		for (AABB box : blocks) {
			double cx = Mth.clamp(this.x[i], box.minX, box.maxX);
			double cy = Mth.clamp(this.y[i], box.minY, box.maxY);
			double cz = Mth.clamp(this.z[i], box.minZ, box.maxZ);
			double dx = this.x[i] - cx;
			double dy = this.y[i] - cy;
			double dz = this.z[i] - cz;
			double d2 = dx * dx + dy * dy + dz * dz;
			if (d2 >= r * r) {
				continue;
			}
			double d = Math.sqrt(d2);
			double[] normal = d > 1.0E-7 ? new double[] {dx / d, dy / d, dz / d} : this.escape(i, box);
			double push = d > 1.0E-7 ? r - d : 0.0;
			this.x[i] += normal[0] * push;
			this.y[i] += normal[1] * push;
			this.z[i] += normal[2] * push;
			this.touching[i] = true;
			this.nx[i] = normal[0];
			this.ny[i] = normal[1];
			this.nz[i] = normal[2];
		}
	}

	/** Its centre is inside the block: out through the nearest face (up if it's close), returning that face's normal. */
	private double[] escape(int i, AABB box) {
		double r = this.radius[i];
		double up = (box.maxY - this.y[i]) * 0.7;
		double down = this.y[i] - box.minY;
		double west = this.x[i] - box.minX;
		double east = box.maxX - this.x[i];
		double north = this.z[i] - box.minZ;
		double south = box.maxZ - this.z[i];
		double least = Math.min(up, Math.min(down, Math.min(west, Math.min(east, Math.min(north, south)))));
		if (least == up) {
			this.y[i] = box.maxY + r;
			return new double[] {0, 1, 0};
		}
		if (least == down) {
			this.y[i] = box.minY - r;
			return new double[] {0, -1, 0};
		}
		if (least == west) {
			this.x[i] = box.minX - r;
			return new double[] {-1, 0, 0};
		}
		if (least == east) {
			this.x[i] = box.maxX + r;
			return new double[] {1, 0, 0};
		}
		if (least == north) {
			this.z[i] = box.minZ - r;
			return new double[] {0, 0, -1};
		}
		this.z[i] = box.maxZ + r;
		return new double[] {0, 0, 1};
	}

	/** A point against a surface stops moving into it and slides along it less and less. */
	private void friction(int i) {
		double vx = this.x[i] - this.px[i];
		double vy = this.y[i] - this.py[i];
		double vz = this.z[i] - this.pz[i];
		double into = vx * this.nx[i] + vy * this.ny[i] + vz * this.nz[i];
		double keepNormal = into > 0 ? into : 0.0;
		double sx = vx - this.nx[i] * into;
		double sy = vy - this.ny[i] * into;
		double sz = vz - this.nz[i] * into;
		this.px[i] = this.x[i] - (sx * FRICTION_KEEP + this.nx[i] * keepNormal);
		this.py[i] = this.y[i] - (sy * FRICTION_KEEP + this.ny[i] * keepNormal);
		this.pz[i] = this.z[i] - (sz * FRICTION_KEEP + this.nz[i] * keepNormal);
	}

	private List<AABB> blocksAround(ClientLevel level) {
		double minX = Double.MAX_VALUE;
		double minY = Double.MAX_VALUE;
		double minZ = Double.MAX_VALUE;
		double maxX = -Double.MAX_VALUE;
		double maxY = -Double.MAX_VALUE;
		double maxZ = -Double.MAX_VALUE;
		for (int i = 0; i < POINTS; i++) {
			minX = Math.min(minX, this.x[i]);
			minY = Math.min(minY, this.y[i]);
			minZ = Math.min(minZ, this.z[i]);
			maxX = Math.max(maxX, this.x[i]);
			maxY = Math.max(maxY, this.y[i]);
			maxZ = Math.max(maxZ, this.z[i]);
		}
		AABB bounds = new AABB(minX, minY, minZ, maxX, maxY, maxZ).inflate(1.0);
		List<AABB> boxes = new ArrayList<>();
		for (VoxelShape shape : level.getBlockCollisions(null, bounds)) {
			boxes.addAll(shape.toAabbs());
		}
		return boxes;
	}

	// ------------------------------------------------------------------ drawing it

	/** The frame a part is drawn along: its bone, turned about it to follow the torso. */
	private Matrix3d frame(int part, float partial, boolean current) {
		Vector3d side = this.vector(R_SHOULDER, L_SHOULDER, partial, current);
		Vector3d front = this.vector(BACK, CHEST, partial, current);
		Vector3d along = switch (part) {
			case PART_HEAD -> this.vector(NECK, HEAD, partial, current);
			case PART_BODY -> this.vector(TORSO, NECK, partial, current).add(this.vector(R_HIP, R_SHOULDER, partial, current))
				.add(this.vector(L_HIP, L_SHOULDER, partial, current));
			case PART_RIGHT_ARM -> this.vector(R_SHOULDER, R_HAND, partial, current);
			case PART_LEFT_ARM -> this.vector(L_SHOULDER, L_HAND, partial, current);
			case PART_RIGHT_LEG -> this.vector(R_HIP, R_FOOT, partial, current);
			default -> this.vector(L_HIP, L_FOOT, partial, current);
		};
		return orthonormal(along, side, front);
	}

	private Vector3d vector(int from, int to, float partial, boolean current) {
		return this.at(to, partial, current).sub(this.at(from, partial, current));
	}

	private Vector3d at(int i, float partial, boolean current) {
		if (current) {
			return new Vector3d(this.x[i], this.y[i], this.z[i]);
		}
		return new Vector3d(Mth.lerp(partial, this.tx[i], this.x[i]), Mth.lerp(partial, this.ty[i], this.y[i]), Mth.lerp(partial, this.tz[i], this.z[i]));
	}

	/** Columns: the main axis, the second (made square to it), and their cross product. */
	private static Matrix3d orthonormal(Vector3d main, Vector3d second, Vector3d fallback) {
		Vector3d a = new Vector3d(main).normalize();
		Vector3d b = new Vector3d(second).fma(-second.dot(a), a);
		if (b.lengthSquared() < 1.0E-8) {
			b = new Vector3d(fallback).fma(-fallback.dot(a), a);
		}
		b.normalize();
		Vector3d c = new Vector3d(a).cross(b);
		return new Matrix3d(a, b, c);
	}

	/**
	 * Where each part goes this frame, in the model's own space for a renderer that draws it without
	 * turning it to the body's facing: per part, the pivot (x, y, z in sixteenths) and its rotation
	 * (x, y, z, radians, applied Z then Y then X as the model does).
	 */
	public float[][] pose(float partial, Vec3 origin, float scale) {
		float[][] out = new float[PARTS][6];
		Matrix3d flip = new Matrix3d().scaling(-1, -1, 1);
		Vector3d euler = new Vector3d();
		for (int part = 0; part < PARTS; part++) {
			Matrix3d frame = this.frame(part, partial, false);
			// How its frame has turned since it died; the part has turned the same way.
			Matrix3d turn = new Matrix3d(frame).mul(new Matrix3d(this.startFrame[part]).transpose());
			Matrix3d rotation = new Matrix3d(flip).mul(turn).mul(this.startRotation[part]);
			rotation.getEulerAnglesZYX(euler);
			Vector3d pivot = turn.transform(new Vector3d(this.pivotOffset[part])).add(this.at(this.anchor[part], partial, false));
			out[part][0] = (float) (-(pivot.x - origin.x) / scale * 16.0);
			out[part][1] = (float) ((-(pivot.y - origin.y) / scale + MODEL_DROP) * 16.0);
			out[part][2] = (float) ((pivot.z - origin.z) / scale * 16.0);
			out[part][3] = (float) euler.x;
			out[part][4] = (float) euler.y;
			out[part][5] = (float) euler.z;
		}
		return out;
	}

	/** Puts the model's parts where {@link #pose} says. */
	public static void apply(HumanoidModel<?> model, float[][] pose) {
		ModelPart[] parts = parts(model);
		for (int part = 0; part < PARTS; part++) {
			float[] p = pose[part];
			parts[part].setPos(p[0], p[1], p[2]);
			parts[part].xRot = p[3];
			parts[part].yRot = p[4];
			parts[part].zRot = p[5];
		}
		model.hat.xRot = 0.0F;
		model.hat.yRot = 0.0F;
		model.hat.zRot = 0.0F;
	}

	// ------------------------------------------------------------------ for tests

	public int age() {
		return this.age;
	}

	public boolean settled() {
		return this.settled;
	}

	/** Lowest and highest point of the body (including each point's radius), in world y. */
	public double[] heightRange() {
		double low = Double.MAX_VALUE;
		double high = -Double.MAX_VALUE;
		for (int i = 0; i < POINTS; i++) {
			low = Math.min(low, this.y[i] - this.radius[i]);
			high = Math.max(high, this.y[i] + this.radius[i]);
		}
		return new double[] {low, high};
	}

	/** Where the middle of the torso is now. */
	public Vec3 torso() {
		return new Vec3(this.x[TORSO], this.y[TORSO], this.z[TORSO]);
	}

	/** How far the bones have stretched or shrunk at worst (should stay near 0: it holds together). */
	public double worstStretch() {
		double worst = 0.0;
		for (Bone bone : this.bones) {
			if (!bone.atLeast()) {
				worst = Math.max(worst, Math.abs(this.distance(bone.a(), bone.b()) - bone.length()));
			}
		}
		return worst;
	}

	private static double sq(double v) {
		return v * v;
	}
}
