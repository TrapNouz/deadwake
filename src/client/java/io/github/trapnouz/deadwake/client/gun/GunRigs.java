package io.github.trapnouz.deadwake.client.gun;

import java.util.HashMap;
import java.util.Map;

/**
 * How each gun is held and handled in first person: where it sits from the hip, how close the
 * sights come to the eye, where the hands rest, and every animation: drawing it, firing it,
 * working the action, each kind of reload (cut to the same beats as the server's sounds) and
 * looking it over.
 * <p>
 * Gun clips: camera space offsets (blocks; yaw, pitch, roll in degrees, pitch up and roll left
 * positive), turning about the grip. Part clips: model units and degrees, in the part's own frame.
 * Hands: held to anchors on the gun or its moving parts, offsets in model units (x to the gun's
 * left, y down, z back).
 */
public final class GunRigs {
	/** How big a model unit is in first person (blocks). */
	public static final float UNIT = 1.0F / 36.0F;

	public static final class Rig {
		public final String gun;
		/** Where the gun's origin (its rear sight) sits from the hip, and how it's turned. */
		public float hipX, hipY, hipZ, hipYaw, hipPitch, hipRoll;
		/** How far in front of the eye the rear sight is when aiming. */
		public float adsDistance;
		/** How much a shot kicks it back (blocks) and up (degrees). */
		public float kickBack, kickUp;
		/** The resting hand holds: anchor, offset and wrist roll. */
		public GunClip.HandKey restRight, restLeft;
		public GunClip draw, fire, cycle, tactical, empty, start, round, end, inspect;

		Rig(String gun) {
			this.gun = gun;
		}

		public GunClip reload(int phase, boolean emptyReload) {
			return switch (phase) {
				case 1 -> this.start;
				case 2 -> this.round;
				case 3 -> this.end;
				default -> emptyReload ? this.empty : this.tactical;
			};
		}
	}

	private static final Map<String, Rig> RIGS = new HashMap<>();

	private GunRigs() {
	}

	public static Rig get(String gun) {
		return RIGS.computeIfAbsent(gun, GunRigs::build);
	}

	/** Forgets the rigs so they're rebuilt (after a resource reload, or from a test). */
	public static void clear() {
		RIGS.clear();
	}

	private static GunClip.HandKey hand(String bone, String anchor, float x, float y, float z, float roll) {
		return new GunClip.HandKey(0, bone, anchor, x, y, z, roll);
	}

	private static Rig build(String gun) {
		return switch (gun) {
			case "pistol" -> pistol();
			case "revolver" -> revolver();
			case "pump_shotgun" -> shotgun();
			case "hunting_rifle" -> rifle();
			default -> assaultRifle();
		};
	}

	/** Brought up from below, turning into place. */
	private static GunClip draw(float length, float dropY, float pitch, float roll) {
		return new GunClip(length)
			.gun(0, 0.04F, -dropY, 0.06F, 10, pitch, roll)
			.gun(length * 0.65F, 0, 0.012F, 0, -2, 4, -3)
			.gun(length, 0, 0, 0, 0, 0, 0);
	}

	/** Turned over to look at the left side, then the right, then back. */
	private static GunClip inspect(float length, float yawL, float rollL, float yawR, float rollR, float lift) {
		return new GunClip(length)
			.gun(0, 0, 0, 0, 0, 0, 0)
			.gun(length * 0.18F, -0.05F, lift, 0.04F, yawL, 10, rollL)
			.gun(length * 0.42F, -0.05F, lift, 0.04F, yawL - 6, 6, rollL - 6)
			.gun(length * 0.58F, -0.02F, lift, 0.04F, yawR, 4, rollR)
			.gun(length * 0.82F, -0.02F, lift, 0.04F, yawR + 6, 8, rollR + 6)
			.gun(length, 0, 0, 0, 0, 0, 0);
	}

	// ------------------------------------------------------------------ pistol

	private static Rig pistol() {
		Rig r = new Rig("pistol");
		r.hipX = 0.34F;
		r.hipY = -0.40F;
		r.hipZ = -1.25F;
		r.hipYaw = 10;
		r.adsDistance = 1.05F;
		r.kickBack = 0.081F;
		r.kickUp = 7;
		r.restRight = hand(null, "grip", 0, 0, 0, -12);
		// The support hand wraps the firing hand from the left.
		r.restLeft = hand(null, "grip", 2.6F, 1.2F, -0.4F, 30);
		r.draw = draw(10, 0.32F, -60, 25);
		r.fire = new GunClip(4)
			.bone("slide", 0, 0, 0, 0, 0, 0, 0).bone("slide", 0.6F, 0, 0, 3.8F, 0, 0, 0).bone("slide", 3, 0, 0, 0, 0, 0, 0)
			.bone("trigger", 0, 0, 0, 0, 0, 0, 0).bone("trigger", 0.3F, 0, 0, 0, 22, 0, 0).bone("trigger", 2.5F, 0, 0, 0, 0, 0, 0);
		// Tactical: thumb the release, the old magazine drops, a fresh one from the belt, seated with a slap.
		r.tactical = new GunClip(32)
			.gun(0, 0, 0, 0, 0, 0, 0).gun(4, 0.01F, 0.03F, 0.03F, 12, 10, -28).gun(22, 0.01F, 0.03F, 0.03F, 12, 12, -30)
			.gun(24, 0.01F, 0.025F, 0.03F, 10, 8, -26).gun(31, 0, 0, 0, 0, 0, 0)
			.bone("magazine", 0, 0, 0, 0, 0, 0, 0).bone("magazine", 3, 0, 0, 0, 0, 0, 0).bone("magazine", 7, 0, 22, 0, 0, 0, 0)
			.bone("magazine", 11, 0, 22, 0, 0, 0, 0).bone("magazine", 15, 0, 3, 0, 0, 0, 0).bone("magazine", 17, 0, 0, 0, 0, 0, 0)
			.hide("magazine", 7, 11)
			.left(0, null, "grip", 2.6F, 1.2F, -0.4F, 30).left(4, null, "belt", 0, 0, 0, 10).left(10, null, "belt", 0, 0, 0, 10)
			.left(12, "magazine", "mag", 0, 0.6F, 0, 0).left(17, "magazine", "mag", 0, 0.6F, 0, 0)
			.left(19, "magazine", "mag", 0, 1.6F, 0, 0).left(25, null, "grip", 2.6F, 1.2F, -0.4F, 30);
		// Empty: the slide is locked back; after the new magazine, rack it with an overhand grab.
		r.empty = new GunClip(42)
			.gun(0, 0, 0, 0, 0, 0, 0).gun(4, 0.01F, 0.03F, 0.03F, 12, 10, -28).gun(22, 0.01F, 0.03F, 0.03F, 12, 12, -30)
			.gun(27, 0.0F, 0.02F, 0.02F, 6, 6, -12).gun(33, 0.0F, 0.02F, 0.02F, 4, 4, -8).gun(41, 0, 0, 0, 0, 0, 0)
			.bone("magazine", 0, 0, 0, 0, 0, 0, 0).bone("magazine", 3, 0, 0, 0, 0, 0, 0).bone("magazine", 7, 0, 22, 0, 0, 0, 0)
			.bone("magazine", 11, 0, 22, 0, 0, 0, 0).bone("magazine", 15, 0, 3, 0, 0, 0, 0).bone("magazine", 17, 0, 0, 0, 0, 0, 0)
			.hide("magazine", 7, 11)
			.bone("slide", 0, 0, 0, 3.8F, 0, 0, 0).bone("slide", 28, 0, 0, 3.8F, 0, 0, 0).bone("slide", 29.5F, 0, 0, 4.6F, 0, 0, 0)
			.bone("slide", 30, 0, 0, 4.6F, 0, 0, 0).bone("slide", 31, 0, 0, 0, 0, 0, 0)
			.left(0, null, "grip", 2.6F, 1.2F, -0.4F, 30).left(4, null, "belt", 0, 0, 0, 10).left(10, null, "belt", 0, 0, 0, 10)
			.left(12, "magazine", "mag", 0, 0.6F, 0, 0).left(17, "magazine", "mag", 0, 0.6F, 0, 0)
			.left(22, null, "slide_rear", 1.5F, -3.5F, 1.5F, 80).left(25, "slide", "slide_rear", 0.5F, -2.5F, 0.5F, 80)
			.left(29.5F, "slide", "slide_rear", 0.5F, -2.5F, 0.5F, 80).left(31, null, "slide_rear", 3, -4, 5, 60)
			.left(37, null, "grip", 2.6F, 1.2F, -0.4F, 30);
		r.inspect = inspect(60, -55, 35, 55, -30, 0.05F);
		return r;
	}

	// ------------------------------------------------------------------ revolver

	private static Rig revolver() {
		Rig r = new Rig("revolver");
		r.hipX = 0.34F;
		r.hipY = -0.39F;
		r.hipZ = -1.25F;
		r.hipYaw = 10;
		r.adsDistance = 1.05F;
		r.kickBack = 0.108F;
		r.kickUp = 13;
		r.restRight = hand(null, "grip", 0, 0, 0, -12);
		r.restLeft = hand(null, "grip", 2.6F, 1.0F, -0.6F, 30);
		r.draw = draw(11, 0.32F, -60, 25);
		r.fire = new GunClip(6)
			.bone("hammer", 0, 0, 0, 0, 0, 0, 0).bone("hammer", 0.5F, 0, 0, 0, 38, 0, 0).bone("hammer", 1.2F, 0, 0, 0, 0, 0, 0)
			.bone("trigger", 0, 0, 0, 0, 0, 0, 0).bone("trigger", 0.5F, 0, 0, 0, 26, 0, 0).bone("trigger", 3, 0, 0, 0, 0, 0, 0);
		// Swing the cylinder out, muzzle up and punch the empties out, muzzle down, speedloader in,
		// twist, close it.
		GunClip reload = new GunClip(64)
			.gun(0, 0, 0, 0, 0, 0, 0).gun(6, -0.02F, 0.03F, 0.03F, -12, 8, 55).gun(10, -0.02F, 0.05F, 0.05F, -6, 55, 40)
			.gun(15, -0.02F, 0.05F, 0.05F, -6, 60, 40).gun(21, -0.02F, 0.0F, 0.03F, -14, -30, 45).gun(44, -0.02F, 0.0F, 0.03F, -14, -26, 45)
			.gun(48, -0.01F, 0.02F, 0.02F, -6, 4, 20).gun(60, 0, 0, 0, 0, 0, 0)
			.bone("crane", 0, 0, 0, 0, 0, 0, 0).bone("crane", 4, 0, 0, 0, 0, 0, 0).bone("crane", 7, 0, 0, 0, 0, 0, 78)
			.bone("crane", 45, 0, 0, 0, 0, 0, 78).bone("crane", 47, 0, 0, 0, 0, 0, 0)
			.bone("ejector", 0, 0, 0, 0, 0, 0, 0).bone("ejector", 11.5F, 0, 0, 0, 0, 0, 0).bone("ejector", 13, 0, 0, 3.2F, 0, 0, 0)
			.bone("ejector", 15, 0, 0, 0, 0, 0, 0)
			.show("speedloader", 22, 36)
			.bone("speedloader", 0, 0, 0, 14, 0, 0, 0).bone("speedloader", 22, 4, 10, 14, 0, 0, 0).bone("speedloader", 27, 0, 0, 4, 0, 0, 0)
			.bone("speedloader", 30, 0, 0, 0, 0, 0, 0).bone("speedloader", 33, 0, 0, 0, 0, 0, 60).bone("speedloader", 36, 0, 0, 8, 0, 0, 60)
			.hide("round0", 13, 30).hide("round1", 13, 30).hide("round2", 13, 30).hide("round3", 13, 30).hide("round4", 13, 30).hide("round5", 13, 30)
			.left(0, null, "grip", 2.6F, 1.0F, -0.6F, 30).left(5, null, "cylinder", 3.0F, 1.0F, 0, 40)
			.left(9, "ejector", "muzzle", 0, 1.8F, 13.0F, 0).left(13, "ejector", "muzzle", 0, 1.8F, 13.0F, 0)
			.left(17, null, "belt", 0, 0, 0, 10).left(21, null, "belt", 0, 0, 0, 10)
			.left(24, "speedloader", "knob", 0, 0, 1.0F, 0).left(35, "speedloader", "knob", 0, 0, 1.0F, 0)
			.left(39, null, "belt", 0, 0, 0, 10).left(43, null, "cylinder", 3.2F, 1.0F, 0, 40).left(46, null, "cylinder", 1.6F, 0.6F, 0, 40)
			.left(54, null, "grip", 2.6F, 1.0F, -0.6F, 30);
		r.tactical = reload;
		r.empty = reload;
		r.inspect = inspect(60, -50, 40, 55, -30, 0.05F);
		return r;
	}

	// ------------------------------------------------------------------ pump shotgun

	private static Rig shotgun() {
		Rig r = new Rig("pump_shotgun");
		r.hipX = 0.36F;
		r.hipY = -0.40F;
		r.hipZ = -0.95F;
		r.hipYaw = 5;
		r.hipPitch = 1;
		r.adsDistance = 0.58F;
		r.kickBack = 0.198F;
		r.kickUp = 11;
		r.restRight = hand(null, "grip", 0, 0, 0, -20);
		r.restLeft = hand("forend", "support", 0, 0.4F, 0, 15);
		r.draw = draw(13, 0.35F, -55, 20);
		r.fire = new GunClip(3).bone("trigger", 0, 0, 0, 0, 0, 0, 0).bone("trigger", 0.3F, 0, 0, 0, 22, 0, 0).bone("trigger", 2.5F, 0, 0, 0, 0, 0, 0);
		// Rack it: forend back and forward, a little cant as it's worked.
		r.cycle = new GunClip(16)
			.gun(0, 0, 0, 0, 0, 0, 0).gun(5, 0, -0.01F, 0.02F, 2, 3, -8).gun(10, 0, 0, 0, 0, 1, -3).gun(15, 0, 0, 0, 0, 0, 0)
			.bone("forend", 0, 0, 0, 0, 0, 0, 0).bone("forend", 3, 0, 0, 0, 0, 0, 0).bone("forend", 5.5F, 0, 0, 9.5F, 0, 0, 0)
			.bone("forend", 6.5F, 0, 0, 9.5F, 0, 0, 0).bone("forend", 9, 0, 0, 0, 0, 0, 0);
		// Turned over to load through the bottom, one shell at a time.
		r.start = new GunClip(8).gun(0, 0, 0, 0, 0, 0, 0).gun(8, -0.03F, 0.04F, 0.06F, -8, 12, 50)
			.left(0, "forend", "support", 0, 0.4F, 0, 15).left(8, null, "belt", 0, 0, 0, 10);
		r.round = new GunClip(11).gun(0, -0.03F, 0.04F, 0.06F, -8, 12, 50).gun(11, -0.03F, 0.04F, 0.06F, -8, 12, 50)
			.show("shell", 0, 8.5F)
			.bone("shell", 0, 8, 22, 6, 30, 0, 0).bone("shell", 4, 0.0F, 6.5F, 2.0F, 6, 0, 0).bone("shell", 6, 0, 3.6F, 1.5F, 0, 0, 0)
			.bone("shell", 8, 0, 1.4F, -4.0F, 0, 0, 0)
			.left(0, null, "belt", 0, 0, 0, 10).left(2, "shell", "shell", 0, 1.0F, 1.0F, -20).left(8, "shell", "shell", 0, 1.0F, 1.0F, -20)
			.left(11, null, "belt", 0, 0, 0, 10);
		r.end = new GunClip(14).gun(0, -0.03F, 0.04F, 0.06F, -8, 12, 50).gun(4, -0.01F, 0.01F, 0.02F, 0, 4, -6).gun(13, 0, 0, 0, 0, 0, 0)
			.bone("forend", 0, 0, 0, 0, 0, 0, 0).bone("forend", 4, 0, 0, 0, 0, 0, 0).bone("forend", 6, 0, 0, 9.5F, 0, 0, 0)
			.bone("forend", 7, 0, 0, 9.5F, 0, 0, 0).bone("forend", 9.5F, 0, 0, 0, 0, 0, 0)
			.left(0, null, "belt", 0, 0, 0, 10).left(3.5F, "forend", "support", 0, 0.4F, 0, 15);
		r.inspect = inspect(64, -40, 30, 45, -25, 0.03F);
		return r;
	}

	// ------------------------------------------------------------------ bolt rifle

	private static Rig rifle() {
		Rig r = new Rig("hunting_rifle");
		r.hipX = 0.36F;
		r.hipY = -0.38F;
		r.hipZ = -0.88F;
		r.hipYaw = 5;
		r.hipPitch = 1;
		r.adsDistance = 0.50F;
		r.kickBack = 0.216F;
		r.kickUp = 9;
		r.restRight = hand(null, "grip", 0, 0, 0, -20);
		r.restLeft = hand(null, "support", 0, 0.2F, 0, 15);
		r.draw = draw(14, 0.35F, -55, 20);
		r.fire = new GunClip(3).bone("trigger", 0, 0, 0, 0, 0, 0, 0).bone("trigger", 0.3F, 0, 0, 0, 22, 0, 0).bone("trigger", 2.5F, 0, 0, 0, 0, 0, 0);
		// Work the bolt: lift, pull back, push forward, turn down.
		r.cycle = new GunClip(22)
			.gun(0, 0, 0, 0, 0, 0, 0).gun(5, 0, 0, 0.01F, 3, 2, -6).gun(14, 0, 0, 0.01F, 3, 2, -6).gun(21, 0, 0, 0, 0, 0, 0)
			.bone("bolt", 0, 0, 0, 0, 0, 0, 0).bone("bolt", 3, 0, 0, 0, 0, 0, 0).bone("bolt", 5, 0, 0, 0, 0, 0, -75)
			.bone("bolt", 8, 0, 0, 7.5F, 0, 0, -75).bone("bolt", 12, 0, 0, 0, 0, 0, -75).bone("bolt", 14, 0, 0, 0, 0, 0, 0)
			.right(0, null, "grip", 0, 0, 0, -20).right(3, "bolt", "bolt_knob", 0, 0.6F, 0.6F, -60).right(14.5F, "bolt", "bolt_knob", 0, 0.6F, 0.6F, -60)
			.right(20, null, "grip", 0, 0, 0, -20);
		r.start = new GunClip(12)
			.gun(0, 0, 0, 0, 0, 0, 0).gun(6, -0.02F, 0.02F, 0.03F, -4, 6, 20).gun(12, -0.02F, 0.02F, 0.03F, -4, 6, 20)
			.bone("bolt", 0, 0, 0, 0, 0, 0, 0).bone("bolt", 2, 0, 0, 0, 0, 0, 0).bone("bolt", 4, 0, 0, 0, 0, 0, -75).bone("bolt", 7, 0, 0, 7.5F, 0, 0, -75)
			.bone("bolt", 12, 0, 0, 7.5F, 0, 0, -75)
			.right(0, null, "grip", 0, 0, 0, -20).right(2, "bolt", "bolt_knob", 0, 0.6F, 0.6F, -60).right(7, "bolt", "bolt_knob", 0, 0.6F, 0.6F, -60)
			.right(11, null, "grip", 0, 0, 0, -20);
		r.round = new GunClip(12)
			.gun(0, -0.02F, 0.02F, 0.03F, -4, 6, 20).gun(12, -0.02F, 0.02F, 0.03F, -4, 6, 20)
			.bone("bolt", 0, 0, 0, 7.5F, 0, 0, -75).bone("bolt", 12, 0, 0, 7.5F, 0, 0, -75)
			.show("round", 0, 9)
			.bone("round", 0, 10, 20, 8, 0, 0, 0).bone("round", 5, 0, -5.0F, 1.0F, 0, 0, 0).bone("round", 8, 0, -1.6F, 1.0F, 0, 0, 0)
			.bone("round", 9, 0, 0.4F, 1.0F, 0, 0, 0)
			.left(0, null, "belt", 0, 0, 0, 10).left(3, "round", "round", -0.6F, -0.6F, 0.4F, -10).left(8.5F, "round", "round", -0.6F, -0.6F, 0.4F, -10)
			.left(12, null, "belt", 0, 0, 0, 10);
		r.end = new GunClip(12)
			.gun(0, -0.02F, 0.02F, 0.03F, -4, 6, 20).gun(11, 0, 0, 0, 0, 0, 0)
			.bone("bolt", 0, 0, 0, 7.5F, 0, 0, -75).bone("bolt", 2, 0, 0, 7.5F, 0, 0, -75).bone("bolt", 4, 0, 0, 0, 0, 0, -75)
			.bone("bolt", 5.5F, 0, 0, 0, 0, 0, 0)
			.right(0, "bolt", "bolt_knob", 0, 0.6F, 0.6F, -60).right(5.5F, "bolt", "bolt_knob", 0, 0.6F, 0.6F, -60).right(10, null, "grip", 0, 0, 0, -20)
			.left(0, null, "belt", 0, 0, 0, 10).left(6, null, "support", 0, 0.2F, 0, 15);
		r.inspect = inspect(64, -40, 30, 45, -25, 0.03F);
		return r;
	}

	// ------------------------------------------------------------------ assault rifle

	private static Rig assaultRifle() {
		Rig r = new Rig("assault_rifle");
		r.hipX = 0.36F;
		r.hipY = -0.40F;
		r.hipZ = -0.92F;
		r.hipYaw = 5;
		r.hipPitch = 1;
		r.adsDistance = 0.64F;
		r.kickBack = 0.045F;
		r.kickUp = 2.2F;
		r.restRight = hand(null, "grip", 0, 0, 0, -20);
		r.restLeft = hand(null, "support", 0, 1.0F, 0, 15);
		r.draw = draw(12, 0.35F, -55, 20);
		r.fire = new GunClip(3)
			.bone("bolt_carrier", 0, 0, 0, 0, 0, 0, 0).bone("bolt_carrier", 0.5F, 0, 0, 4.5F, 0, 0, 0).bone("bolt_carrier", 1.6F, 0, 0, 0, 0, 0, 0)
			.bone("trigger", 0, 0, 0, 0, 0, 0, 0).bone("trigger", 0.3F, 0, 0, 0, 18, 0, 0).bone("trigger", 1.8F, 0, 0, 0, 0, 0, 0);
		GunClip.HandKey support = hand(null, "support", 0, 1.0F, 0, 15);
		r.tactical = new GunClip(40)
			.gun(0, 0, 0, 0, 0, 0, 0).gun(5, -0.01F, 0.02F, 0.03F, 8, 6, -22).gun(26, -0.01F, 0.02F, 0.03F, 8, 7, -24)
			.gun(28, -0.01F, 0.025F, 0.03F, 6, 9, -20).gun(38, 0, 0, 0, 0, 0, 0)
			.bone("magazine", 0, 0, 0, 0, 0, 0, 0).bone("magazine", 4, 0, 0, 0, 0, 0, 0).bone("magazine", 7, 0, 3.0F, 0.6F, -6, 0, 0)
			.bone("magazine", 9, 0, 16, 2, -10, 0, 0).bone("magazine", 14, 0, 16, 2, -10, 0, 0).bone("magazine", 19, 0, 3.5F, 0.6F, -4, 0, 0)
			.bone("magazine", 22, 0, 0, 0, 0, 0, 0)
			.hide("magazine", 9, 14)
			.left(0, null, "support", 0, 1.0F, 0, 15).left(3, "magazine", "mag", 0, -3.0F, 0, 0).left(7, "magazine", "mag", 0, -3.0F, 0, 0)
			.left(10, null, "belt", 0, 0, 0, 10).left(13, null, "belt", 0, 0, 0, 10)
			.left(15, "magazine", "mag", 0, -2.0F, 0, 0).left(22, "magazine", "mag", 0, -2.0F, 0, 0)
			.left(24, "magazine", "mag", 0, 1.0F, 0, 0).left(31, null, "support", 0, 1.0F, 0, 15);
		r.empty = new GunClip(52)
			.gun(0, 0, 0, 0, 0, 0, 0).gun(5, -0.01F, 0.02F, 0.03F, 8, 6, -22).gun(26, -0.01F, 0.02F, 0.03F, 8, 7, -24)
			.gun(32, -0.01F, 0.02F, 0.02F, 4, 4, -14).gun(42, -0.01F, 0.02F, 0.02F, 4, 4, -10).gun(50, 0, 0, 0, 0, 0, 0)
			.bone("magazine", 0, 0, 0, 0, 0, 0, 0).bone("magazine", 4, 0, 0, 0, 0, 0, 0).bone("magazine", 7, 0, 3.0F, 0.6F, -6, 0, 0)
			.bone("magazine", 9, 0, 16, 2, -10, 0, 0).bone("magazine", 14, 0, 16, 2, -10, 0, 0).bone("magazine", 19, 0, 3.5F, 0.6F, -4, 0, 0)
			.bone("magazine", 22, 0, 0, 0, 0, 0, 0)
			.hide("magazine", 9, 14)
			.bone("bolt_carrier", 0, 0, 0, 4.5F, 0, 0, 0).bone("bolt_carrier", 38, 0, 0, 4.5F, 0, 0, 0).bone("bolt_carrier", 40, 0, 0, 5.5F, 0, 0, 0)
			.bone("bolt_carrier", 41, 0, 0, 0, 0, 0, 0)
			.bone("charging_handle", 0, 0, 0, 0, 0, 0, 0).bone("charging_handle", 36, 0, 0, 0, 0, 0, 0)
			.bone("charging_handle", 39, 0, 0, 5.5F, 0, 0, 0).bone("charging_handle", 40.5F, 0, 0, 0, 0, 0, 0)
			.left(0, null, "support", 0, 1.0F, 0, 15).left(3, "magazine", "mag", 0, -3.0F, 0, 0).left(7, "magazine", "mag", 0, -3.0F, 0, 0)
			.left(10, null, "belt", 0, 0, 0, 10).left(13, null, "belt", 0, 0, 0, 10)
			.left(15, "magazine", "mag", 0, -2.0F, 0, 0).left(22, "magazine", "mag", 0, -2.0F, 0, 0)
			.left(24, "magazine", "mag", 0, 1.0F, 0, 0).left(33, "charging_handle", "charging", 0, -1.0F, 1.0F, 90)
			.left(39, "charging_handle", "charging", 0, -1.0F, 1.0F, 90).left(40.5F, null, "charging", 2.0F, -3.0F, 4.0F, 70)
			.left(47, null, "support", 0, 1.0F, 0, 15);
		r.inspect = inspect(64, -45, 32, 48, -26, 0.03F);
		return r;
	}
}
