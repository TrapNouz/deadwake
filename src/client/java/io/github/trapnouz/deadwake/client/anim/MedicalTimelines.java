package io.github.trapnouz.deadwake.client.anim;

import io.github.trapnouz.deadwake.client.MedicalAnimations;
import io.github.trapnouz.deadwake.client.anim.Timeline.Part;
import io.github.trapnouz.deadwake.client.anim.Timeline.Pose;
import io.github.trapnouz.deadwake.client.anim.Timeline.Track;

import static io.github.trapnouz.deadwake.client.anim.Timeline.Hand.LEFT;
import static io.github.trapnouz.deadwake.client.anim.Timeline.Hand.RIGHT;

/**
 * The two-handed first-person animation for each medical item, step by step. Times are in ticks
 * from the start of use and match the items' use times and the sound cues in MedicalItem.
 * Positions are in blocks in camera space; angles in degrees.
 */
public final class MedicalTimelines {
	/** Model units to blocks. */
	private static final float U = 1.0F / 16.0F;

	// Below the screen, where the hands come from and go back to.
	private static final Pose R_LOW = p(0.42F, -0.95F, -0.85F, 28, 45, 0);
	private static final Pose L_LOW = p(-0.42F, -0.95F, -0.85F, -28, 45, 0);
	/** The left forearm held out across the view, the "wound" side up. */
	private static final Pose L_FOREARM = p(0.00F, -0.30F, -0.86F, -62, 24, 0);

	private MedicalTimelines() {
	}

	public static Timeline of(MedicalAnimations.Kind kind) {
		return switch (kind) {
			case ANTIBIOTICS -> ANTIBIOTICS;
			case DISINFECTANT -> DISINFECTANT;
			case BANDAGE -> BANDAGE;
			case SERUM -> SERUM;
		};
	}

	private static Pose p(float x, float y, float z, float yaw, float pitch, float roll) {
		return new Pose(x, y, z, yaw, pitch, roll);
	}

	private static Pose shifted(Pose pose, float dx, float dy, float dz, float droll) {
		return new Pose(pose.x() + dx, pose.y() + dy, pose.z() + dz, pose.yaw(), pose.pitch(), pose.roll() + droll);
	}

	/** Turns the hand about the vertical: what twisting a cap off looks like from above. */
	private static Pose twisted(Pose pose, float dyaw) {
		return new Pose(pose.x(), pose.y(), pose.z(), pose.yaw() + dyaw, pose.pitch(), pose.roll());
	}

	// ------------------------------------------------------------------ antibiotics, 50 ticks
	// Bring the bottle up, twist the cap off with the other hand and flick it away, shake two pills
	// into the palm, put the bottle down, pills to the mouth.

	static final Timeline ANTIBIOTICS = new Timeline(50);

	static {
		Timeline t = ANTIBIOTICS;
		Pose hold = p(0.16F, -0.38F, -0.86F, 26, 32, 0);
		Pose pour = p(0.08F, -0.27F, -0.86F, 26, 28, 0);
		t.right(0, R_LOW).right(6, hold).right(17, hold).right(21, pour)
			.right(24, shifted(pour, 0, 0.02F, 0, 0)).right(26, pour).right(28, shifted(pour, 0, 0.02F, 0, 0)).right(30, pour)
			.right(36, R_LOW).right(50, R_LOW);

		Pose atCap = p(0.05F, -0.20F, -0.87F, -40, 34, 0);
		Pose palm = p(-0.02F, -0.40F, -0.86F, -22, 34, 0);
		Pose mouth = p(0.03F, -0.21F, -0.50F, -10, 48, 0);
		t.left(0, L_LOW).left(6, shifted(atCap, -0.05F, 0, 0, 0)).left(8, atCap)
			.left(10, twisted(atCap, 35)).left(12, twisted(atCap, -5)).left(14, twisted(atCap, 35))
			.left(16, shifted(atCap, -0.01F, 0.06F, 0, 0)).left(18, shifted(atCap, -0.13F, 0.05F, 0, -25))
			.left(22, palm).left(33, palm).left(39, mouth).left(43, mouth).left(50, L_LOW);

		t.part("antibiotics_bottle").carried(0, RIGHT, new Track()
			.at(0, p(0, 0.06F, -0.04F, 0, 0, 0)).at(18, p(0, 0.06F, -0.04F, 0, 0, 0))
			.at(21, p(0, 0.06F, -0.04F, 0, 0, 118)).at(30, p(0, 0.06F, -0.04F, 0, 0, 118))
			.at(33, p(0, 0.06F, -0.04F, 0, 0, 0)));
		t.part("antibiotics_cap")
			.carried(0, RIGHT, new Track().at(0, p(0, 0.21F, -0.04F, 0, 0, 0)))
			.grabbed(8, LEFT)
			.thrown(18, -0.065F, 0.05F, 0.004F, 30, 38);
		// Two pills tumble out into the palm, ride up to the mouth and are gone.
		t.part("pill").hidden(0)
			.carried(23, LEFT, new Track().at(23, p(0.01F, 0.15F, -0.03F, 20, 0, 40)).at(26, p(0.01F, 0.035F, -0.03F, 10, 0, 90)))
			.hidden(42);
		t.part("pill").hidden(0)
			.carried(27, LEFT, new Track().at(27, p(-0.012F, 0.15F, -0.02F, -30, 0, 10)).at(30, p(-0.012F, 0.035F, -0.02F, -15, 0, 80)))
			.hidden(42);
	}

	// ------------------------------------------------------------------ disinfectant, 60 ticks
	// Bring the bottle up, twist the cap off and toss it, hold the left forearm out, tip the bottle
	// and pour over it (the arm flinches at the sting), stand the bottle up and put both away.

	static final Timeline DISINFECTANT = new Timeline(60);

	static {
		Timeline t = DISINFECTANT;
		Pose hold = p(0.17F, -0.39F, -0.86F, 26, 32, 0);
		Pose over = p(0.12F, -0.16F, -0.88F, 26, 22, 0);
		t.right(0, R_LOW).right(6, hold).right(19, hold).right(26, over)
			.right(32, shifted(over, 0.01F, 0.01F, 0, 0)).right(38, shifted(over, -0.01F, 0, 0, 0)).right(44, over)
			.right(50, hold).right(58, R_LOW).right(60, R_LOW);

		Pose atCap = p(0.06F, -0.17F, -0.87F, -40, 34, 0);
		t.left(0, L_LOW).left(6, shifted(atCap, -0.05F, 0, 0, 0)).left(8, atCap)
			.left(10, twisted(atCap, 35)).left(12, twisted(atCap, -5)).left(14, twisted(atCap, 35))
			.left(16, shifted(atCap, 0, 0.05F, 0, 0)).left(18, shifted(atCap, -0.10F, 0.06F, 0, -20))
			.left(25, L_FOREARM).left(31, L_FOREARM).left(32, shifted(L_FOREARM, 0, -0.012F, 0, 6)).left(34, L_FOREARM)
			.left(48, L_FOREARM).left(57, L_LOW).left(60, L_LOW);

		t.part("disinfectant_bottle").carried(0, RIGHT, new Track()
			.at(0, p(0, 0.07F, -0.04F, 0, 0, 0)).at(24, p(0, 0.07F, -0.04F, 0, 0, 0))
			.at(29, p(0, 0.07F, -0.04F, 0, 0, 105)).at(46, p(0, 0.07F, -0.04F, 0, 0, 105))
			.at(50, p(0, 0.07F, -0.04F, 0, 0, 0)));
		t.part("disinfectant_cap")
			.carried(0, RIGHT, new Track().at(0, p(0, 0.245F, -0.04F, 0, 0, 0)))
			.grabbed(8, LEFT)
			.thrown(18, -0.06F, 0.055F, 0.0F, -30, 36);
	}

	// ------------------------------------------------------------------ bandage, 70 ticks
	// Hold the left forearm out, put the end of the roll on the wrist and wind it round three
	// times, working up the arm, then pull it tight.

	static final Timeline BANDAGE = new Timeline(70);

	static {
		Timeline t = BANDAGE;
		// The forearm runs from the left hand along its +Z; points along it, for the winding.
		float dirX = (float) Math.sin(Math.toRadians(-62));
		float dirZ = (float) Math.cos(Math.toRadians(-62));
		Pose start = p(0.10F, -0.33F, -0.86F, 26, 26, 0);
		t.right(0, R_LOW).right(8, start);
		int loops = 3;
		float from = 12;
		float to = 52;
		int steps = loops * 8;
		for (int i = 0; i <= steps; i++) {
			float k = i / (float) steps;
			float angle = (float) (k * loops * Math.PI * 2);
			float along = 0.12F + 0.14F * k;
			float cx = L_FOREARM.x() + dirX * along;
			float cz = L_FOREARM.z() + dirZ * along;
			float r = 0.095F;
			// Round the arm: over the top, down the far side, under, back up the near side.
			Pose at = p(cx + 0.04F, L_FOREARM.y() + 0.06F + (float) Math.cos(angle) * r, cz + (float) Math.sin(angle) * r * 0.8F, 26, 26, 0);
			t.right(from + (to - from) * k, at);
		}
		Pose end = p(L_FOREARM.x() + dirX * 0.26F + 0.04F, L_FOREARM.y() + 0.155F, L_FOREARM.z() + dirZ * 0.26F, 26, 26, 0);
		t.right(53, end).right(56, shifted(end, 0.13F, 0.03F, 0, 0)).right(58, shifted(end, 0.10F, 0.02F, 0, 0))
			.right(66, R_LOW).right(70, R_LOW);
		t.left(0, L_LOW).left(8, L_FOREARM).left(55, L_FOREARM).left(56, shifted(L_FOREARM, 0.01F, 0.01F, 0, -8))
			.left(59, L_FOREARM).left(67, L_LOW).left(70, L_LOW);

		// The roll spins as it's wound, shrinking a little each turn; gone once it's used up.
		Track roll = new Track().at(0, new Pose(0, 0.01F, -0.05F, 0, 0, 0, 1.0F)).at(12, new Pose(0, 0.01F, -0.05F, 0, 0, 0, 1.0F));
		for (int i = 1; i <= loops; i++) {
			float tick = from + (to - from) * i / loops;
			roll.at(tick, new Pose(0, 0.01F, -0.05F, 0, -360 * i, 0, 1.0F - 0.17F * i));
		}
		t.part("bandage_roll").carried(0, RIGHT, roll).hidden(58);
		// The wrapping appears on the forearm turn by turn.
		for (int i = 0; i <= loops; i++) {
			float tick = i == 0 ? 13 : from + (to - from) * i / loops;
			t.part("bandage_wrap").hidden(0).held(tick, LEFT, new Track().at(0, p(0, 0, 0.12F + 0.045F * i, 0, 0, 0)));
		}
	}

	// ------------------------------------------------------------------ serum, 70 ticks
	// Bring the syringe up needle-first, pull the needle cap off and throw it, flick out the
	// bubbles, hold the left forearm out, inject and press the plunger down, pull it out.

	static final Timeline SERUM = new Timeline(70);

	static {
		Timeline t = SERUM;
		Pose hold = p(0.17F, -0.40F, -0.86F, 26, 32, 0);
		Pose aim = p(0.16F, -0.19F, -0.88F, 26, 22, 0);
		Pose in = shifted(aim, -0.03F, -0.035F, 0, 0);
		t.right(0, R_LOW).right(6, hold).right(26, hold).right(29, aim).right(34, in).right(55, in)
			.right(59, aim).right(66, R_LOW).right(70, R_LOW);

		Pose atCap = p(0.08F, -0.08F, -0.88F, -40, 34, 0);
		Pose tap = p(0.05F, -0.27F, -0.87F, -40, 24, 0);
		t.left(0, L_LOW).left(6, shifted(atCap, -0.05F, -0.02F, 0, 0)).left(9, atCap)
			.left(12, shifted(atCap, 0, 0.07F, 0, 0)).left(14, shifted(atCap, -0.12F, 0.05F, 0, -20))
			.left(17, shifted(tap, -0.04F, 0, 0, 0)).left(18, tap).left(20, shifted(tap, -0.04F, 0, 0, 0)).left(22, tap)
			.left(24, shifted(tap, -0.04F, 0, 0, 0)).left(30, L_FOREARM).left(34, L_FOREARM)
			.left(35, shifted(L_FOREARM, 0, -0.01F, 0, 6)).left(37, L_FOREARM).left(58, L_FOREARM).left(67, L_LOW).left(70, L_LOW);

		// Needle up while it's readied, then angled down into the forearm.
		Part body = t.part("syringe_body").carried(0, RIGHT, new Track()
			.at(0, p(0, 0.09F, -0.04F, 0, 0, 180)).at(26, p(0, 0.09F, -0.04F, 0, 0, 180))
			.at(29, p(0, 0.04F, -0.04F, 0, 0, 322)).at(31, p(0, 0.04F, -0.04F, 0, 0, 322)).at(31.01F, p(0, 0.04F, -0.04F, 0, 0, -38)).at(59, p(0, 0.04F, -0.04F, 0, 0, -38))
			.at(64, p(0, 0.09F, -0.04F, 0, 0, 0)));
		// The serum empties and the plunger follows it down (in the syringe's own frame: needle at -Y).
		float bottom = -2.9F * U;
		float full = 5.2F * U;
		float empty = 0.3F * U;
		t.part("syringe_serum").on(0, body, new Track()
			.at(36, new Pose(0, bottom + full / 2, 0, 0, 0, 0, full / U)).at(54, new Pose(0, bottom + empty / 2, 0, 0, 0, 0, empty / U)));
		t.part("syringe_plunger").on(0, body, new Track()
			.at(36, p(0, bottom + full + 0.2F * U, 0, 0, 0, 0)).at(54, p(0, bottom + empty + 0.2F * U, 0, 0, 0, 0)));
		t.part("needle_cap")
			.on(0, body, new Track().at(0, p(0, -5.2F * U, 0, 0, 0, 0)))
			.grabbed(9, LEFT)
			.thrown(14, -0.035F, 0.03F, 0.0F, 30, -25);
	}
}
