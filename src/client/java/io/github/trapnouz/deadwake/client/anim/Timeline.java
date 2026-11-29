package io.github.trapnouz.deadwake.client.anim;

import net.minecraft.util.Mth;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.List;

/**
 * A first-person animation: where each hand is over time, and what happens to each separate part
 * (a cap, a pill, the plunger...). Positions are in camera space (x right, y up, z towards the
 * camera, in blocks); angles are in degrees.
 * <p>
 * A hand's frame: the arm runs from the hand back along +Z (towards the shoulder); yaw turns it
 * about Y, pitch about X, roll about the arm's own length.
 */
public final class Timeline {
	public enum Hand { RIGHT, LEFT }

	/** A hand (or part) placement. {@code sy} stretches a part along its height. */
	public record Pose(float x, float y, float z, float yaw, float pitch, float roll, float sy) {
		public Pose(float x, float y, float z, float yaw, float pitch, float roll) {
			this(x, y, z, yaw, pitch, roll, 1.0F);
		}

		Pose lerp(Pose o, float t) {
			return new Pose(Mth.lerp(t, this.x, o.x), Mth.lerp(t, this.y, o.y), Mth.lerp(t, this.z, o.z), Mth.lerp(t, this.yaw, o.yaw),
				Mth.lerp(t, this.pitch, o.pitch), Mth.lerp(t, this.roll, o.roll), Mth.lerp(t, this.sy, o.sy));
		}

		/** The same placement for the other side of the body (left-handed players). */
		Pose mirrored() {
			return new Pose(-this.x, this.y, this.z, -this.yaw, this.pitch, -this.roll, this.sy);
		}

		Matrix4f matrix() {
			return new Matrix4f().translate(this.x, this.y, this.z).rotateY(this.yaw * Mth.DEG_TO_RAD).rotateX(this.pitch * Mth.DEG_TO_RAD)
				.rotateZ(this.roll * Mth.DEG_TO_RAD).scale(1.0F, this.sy, 1.0F);
		}
	}

	/** Poses at ticks, eased smoothly from one to the next. */
	public static final class Track {
		private final List<Float> ticks = new ArrayList<>();
		private final List<Pose> poses = new ArrayList<>();

		public Track at(float tick, Pose pose) {
			this.ticks.add(tick);
			this.poses.add(pose);
			return this;
		}

		public Pose sample(float t) {
			if (this.poses.isEmpty()) {
				return ZERO;
			}
			if (t <= this.ticks.getFirst()) {
				return this.poses.getFirst();
			}
			for (int i = 1; i < this.ticks.size(); i++) {
				if (t <= this.ticks.get(i)) {
					float a = this.ticks.get(i - 1);
					float k = (t - a) / Math.max(1.0E-4F, this.ticks.get(i) - a);
					return this.poses.get(i - 1).lerp(this.poses.get(i), k * k * (3 - 2 * k));
				}
			}
			return this.poses.getLast();
		}
	}

	public static final Pose ZERO = new Pose(0, 0, 0, 0, 0, 0);

	/** How a part moves during one stretch of time. */
	sealed interface Segment permits Held, Grabbed, Thrown, Hidden, OnPart {
		float start();
	}

	/**
	 * Carried by a hand, at an animated offset from it. When {@code upright}, the offset follows the
	 * hand but the part keeps its own angle on screen (the pose's angles are then in camera space):
	 * a bottle stays standing whichever way the arm points, and tips only when the animation says.
	 */
	record Held(float start, Hand hand, Track local, boolean upright) implements Segment {
	}

	/**
	 * Picked up by a hand where it already is: from then on it moves with that hand, plus an
	 * optional extra motion (a twist of the fingers).
	 */
	record Grabbed(float start, Hand hand, Track extra) implements Segment {
	}

	/** Let go with a velocity (blocks per tick) and spin (degrees per tick); falls under gravity. */
	record Thrown(float start, float vx, float vy, float vz, float spinX, float spinZ) implements Segment {
	}

	record Hidden(float start) implements Segment {
	}

	/** Fixed to another part at an animated offset (the plunger inside the syringe). */
	record OnPart(float start, Part parent, Track local) implements Segment {
	}

	/** A separate piece drawn with its own model. */
	public static final class Part {
		final String model;
		final List<Segment> segments = new ArrayList<>();

		Part(String model) {
			this.model = model;
		}

		/** Moves rigidly with the hand. */
		public Part held(float start, Hand hand, Track local) {
			this.segments.add(new Held(start, hand, local, false));
			return this;
		}

		/** Follows the hand, but keeps its own on-screen angle (camera space). */
		public Part carried(float start, Hand hand, Track local) {
			this.segments.add(new Held(start, hand, local, true));
			return this;
		}

		public Part grabbed(float start, Hand hand) {
			return this.grabbed(start, hand, new Track().at(start, ZERO));
		}

		public Part grabbed(float start, Hand hand, Track extra) {
			this.segments.add(new Grabbed(start, hand, extra));
			return this;
		}

		public Part thrown(float start, float vx, float vy, float vz, float spinX, float spinZ) {
			this.segments.add(new Thrown(start, vx, vy, vz, spinX, spinZ));
			return this;
		}

		public Part on(float start, Part parent, Track local) {
			this.segments.add(new OnPart(start, parent, local));
			return this;
		}

		public Part hidden(float start) {
			this.segments.add(new Hidden(start));
			return this;
		}
	}

	private static final float GRAVITY = 0.012F;

	public final int length;
	final Track right = new Track();
	final Track left = new Track();
	final List<Part> parts = new ArrayList<>();

	public Timeline(int length) {
		this.length = length;
	}

	public Timeline right(float tick, Pose pose) {
		this.right.at(tick, pose);
		return this;
	}

	public Timeline left(float tick, Pose pose) {
		this.left.at(tick, pose);
		return this;
	}

	public Part part(String model) {
		Part part = new Part(model);
		this.parts.add(part);
		return part;
	}

	// ------------------------------------------------------------------ evaluation

	/** The hand's placement at a time, mirrored for left-handed players. */
	public Pose hand(Hand hand, float t, boolean mirror) {
		if (mirror) {
			// The left hand plays the right hand's part, mirrored.
			return (hand == Hand.RIGHT ? this.left : this.right).sample(t).mirrored();
		}
		return (hand == Hand.RIGHT ? this.right : this.left).sample(t);
	}

	/** Where a part is (camera space) at a time, or null while it isn't shown. */
	public Matrix4f partMatrix(Part part, float t, boolean mirror) {
		int index = -1;
		for (int i = 0; i < part.segments.size(); i++) {
			if (part.segments.get(i).start() <= t) {
				index = i;
			}
		}
		return index < 0 ? null : this.matrixIn(part, index, t, mirror);
	}

	private Matrix4f matrixIn(Part part, int index, float t, boolean mirror) {
		Segment segment = part.segments.get(index);
		return switch (segment) {
			case Hidden h -> null;
			case OnPart o -> {
				Matrix4f parent = this.partMatrix(o.parent(), t, mirror);
				if (parent == null) {
					yield null;
				}
				Pose local = mirror ? o.local().sample(t).mirrored() : o.local().sample(t);
				yield parent.mul(local.matrix());
			}
			case Held h -> {
				Pose local = mirror ? h.local().sample(t).mirrored() : h.local().sample(t);
				Matrix4f hand = this.hand(h.hand(), t, mirror).matrix();
				if (!h.upright()) {
					yield hand.mul(local.matrix());
				}
				org.joml.Vector3f at = hand.transformPosition(new org.joml.Vector3f(local.x(), local.y(), local.z()));
				yield new Pose(at.x, at.y, at.z, local.yaw(), local.pitch(), local.roll(), local.sy()).matrix();
			}
			case Grabbed g -> {
				Matrix4f before = index > 0 ? this.matrixIn(part, index - 1, g.start(), mirror) : null;
				if (before == null) {
					yield null;
				}
				// Keep the offset it had from the hand at the moment of the grab.
				Matrix4f grip = this.hand(g.hand(), g.start(), mirror).matrix().invert().mul(before);
				Pose extra = mirror ? g.extra().sample(t).mirrored() : g.extra().sample(t);
				yield this.hand(g.hand(), t, mirror).matrix().mul(extra.matrix()).mul(grip);
			}
			case Thrown th -> {
				Matrix4f release = index > 0 ? this.matrixIn(part, index - 1, th.start(), mirror) : null;
				if (release == null) {
					yield null;
				}
				float dt = t - th.start();
				float vx = mirror ? -th.vx() : th.vx();
				Matrix4f flight = new Matrix4f().translate(vx * dt, th.vy() * dt - 0.5F * GRAVITY * dt * dt, th.vz() * dt);
				float spinZ = mirror ? -th.spinZ() : th.spinZ();
				yield flight.mul(release).rotateX(th.spinX() * dt * Mth.DEG_TO_RAD).rotateZ(spinZ * dt * Mth.DEG_TO_RAD);
			}
		};
	}
}
