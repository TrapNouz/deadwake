package io.github.trapnouz.deadwake.client.gun;

import net.minecraft.util.Mth;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * One piece of gun handling, keyframed: how the whole gun moves (camera space: blocks and degrees),
 * how each moving part moves (model units and degrees), where each hand is (held to a point on the
 * gun or on one of its moving parts, or down at the belt), and which parts show when. Between keys
 * everything eases in and out.
 */
public final class GunClip {
	public final float length;
	final List<Key> gun = new ArrayList<>();
	final Map<String, List<Key>> bones = new HashMap<>();
	final List<HandKey> right = new ArrayList<>();
	final List<HandKey> left = new ArrayList<>();
	final Map<String, List<float[]>> shown = new HashMap<>();

	public GunClip(float length) {
		this.length = length;
	}

	/** Six numbers at a time: x, y, z and three angles. */
	public record Key(float t, float x, float y, float z, float a, float b, float c) {
		static Key lerp(Key k0, Key k1, float f) {
			return new Key(0, Mth.lerp(f, k0.x, k1.x), Mth.lerp(f, k0.y, k1.y), Mth.lerp(f, k0.z, k1.z),
				Mth.lerp(f, k0.a, k1.a), Mth.lerp(f, k0.b, k1.b), Mth.lerp(f, k0.c, k1.c));
		}
	}

	/**
	 * A hand held to {@code anchor} on {@code bone} (or on the gun itself when bone is null; or
	 * at the belt when anchor is "belt"), offset by (x, y, z) model units in the gun's frame, the
	 * wrist turned by {@code roll} degrees.
	 */
	public record HandKey(float t, String bone, String anchor, float x, float y, float z, float roll) {
	}

	public GunClip gun(float t, float x, float y, float z, float yaw, float pitch, float roll) {
		this.gun.add(new Key(t, x, y, z, yaw, pitch, roll));
		return this;
	}

	public GunClip bone(String bone, float t, float x, float y, float z, float xRot, float yRot, float zRot) {
		this.bones.computeIfAbsent(bone, k -> new ArrayList<>()).add(new Key(t, x, y, z, xRot, yRot, zRot));
		return this;
	}

	public GunClip right(float t, String bone, String anchor, float x, float y, float z, float roll) {
		this.right.add(new HandKey(t, bone, anchor, x, y, z, roll));
		return this;
	}

	public GunClip left(float t, String bone, String anchor, float x, float y, float z, float roll) {
		this.left.add(new HandKey(t, bone, anchor, x, y, z, roll));
		return this;
	}

	/** Shows a part (normally hidden, or normally shown) from t0 to t1; hides it otherwise. */
	public GunClip show(String bone, float t0, float t1) {
		this.shown.computeIfAbsent(bone, k -> new ArrayList<>()).add(new float[] {t0, t1});
		return this;
	}

	/** Hides a part from t0 to t1. */
	public GunClip hide(String bone, float t0, float t1) {
		this.shown.computeIfAbsent(bone, k -> new ArrayList<>()).add(new float[] {t1, t0});
		return this;
	}

	// ------------------------------------------------------------------ sampling

	static Key sample(List<Key> keys, float t) {
		if (keys.isEmpty()) {
			return null;
		}
		if (t <= keys.getFirst().t()) {
			return keys.getFirst();
		}
		for (int i = 1; i < keys.size(); i++) {
			Key k1 = keys.get(i);
			if (t <= k1.t()) {
				Key k0 = keys.get(i - 1);
				float f = (t - k0.t()) / Math.max(1.0E-4F, k1.t() - k0.t());
				return Key.lerp(k0, k1, f * f * (3 - 2 * f));
			}
		}
		return keys.getLast();
	}

	/** The two hand keys either side of {@code t} and how far between them (eased). */
	static Object[] handAt(List<HandKey> keys, float t) {
		if (keys.isEmpty()) {
			return null;
		}
		if (t <= keys.getFirst().t()) {
			return new Object[] {keys.getFirst(), keys.getFirst(), 0.0F};
		}
		for (int i = 1; i < keys.size(); i++) {
			HandKey k1 = keys.get(i);
			if (t <= k1.t()) {
				HandKey k0 = keys.get(i - 1);
				float f = (t - k0.t()) / Math.max(1.0E-4F, k1.t() - k0.t());
				return new Object[] {k0, k1, f * f * (3 - 2 * f)};
			}
		}
		return new Object[] {keys.getLast(), keys.getLast(), 0.0F};
	}

	/** Whether this clip says a part shows at {@code t}: null if it says nothing about it. */
	Boolean shown(String bone, float t) {
		List<float[]> windows = this.shown.get(bone);
		if (windows == null) {
			return null;
		}
		for (float[] w : windows) {
			boolean hideWindow = w[0] > w[1];
			float a = Math.min(w[0], w[1]);
			float b = Math.max(w[0], w[1]);
			if (t >= a && t < b) {
				return !hideWindow;
			}
		}
		// Outside its windows: a part the clip shows is hidden, a part it hides is shown.
		return windows.getFirst()[0] > windows.getFirst()[1];
	}
}
