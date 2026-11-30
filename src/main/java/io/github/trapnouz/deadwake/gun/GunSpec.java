package io.github.trapnouz.deadwake.gun;

import java.util.List;

/**
 * Everything that makes one gun different from another. Times are in ticks (20 a second). The
 * reload timings here are shared with the client, whose animations are cut to the same beats.
 *
 * @param magazine         rounds it holds
 * @param fireDelay        ticks between shots
 * @param action           how it cycles between shots
 * @param pellets          projectiles per shot (a shotgun fires several)
 * @param damage           damage per pellet up to the effective range
 * @param headshot         damage multiplier for a hit to the head
 * @param hipSpread        spread in degrees from the hip
 * @param aimSpread        spread in degrees aiming down the sights
 * @param effectiveRange   full damage up to here; falls to half by maxRange
 * @param maxRange         how far bullets go
 * @param recoil           upward camera kick in degrees
 * @param aimZoom          field of view while aiming (lower is more zoom; 0.5 or less is a scope)
 * @param noiseRadius      how far zombies hear it
 * @param volume           sound volume (also how far players hear it: 16 blocks per 1.0)
 * @param fireSound        the shot
 * @param tactical         reloading with rounds still in it (whole-magazine guns)
 * @param empty            reloading when empty (whole-magazine guns)
 * @param start            opening up before loading round by round (per-round guns)
 * @param perRound         loading one round (per-round guns)
 * @param end              closing up after loading round by round (per-round guns)
 * @param cycle            working the action after each shot (pump, bolt), or null
 */
public record GunSpec(
	String id,
	int magazine,
	int fireDelay,
	Action action,
	int pellets,
	float damage,
	float headshot,
	float hipSpread,
	float aimSpread,
	double effectiveRange,
	double maxRange,
	float recoil,
	float aimZoom,
	double noiseRadius,
	float volume,
	String fireSound,
	Clip tactical,
	Clip empty,
	Clip start,
	Clip perRound,
	Clip end,
	Clip cycle
) {
	public enum Action {
		/** One shot per pull; the slide cycles itself. */
		SEMI,
		/** Keeps firing while the trigger is held. */
		AUTO,
		/** Double action revolver: one shot per pull, the cylinder turns. */
		REVOLVER,
		/** Pump the forend after each shot; loaded shell by shell. */
		PUMP,
		/** Work the bolt after each shot; loaded round by round. */
		BOLT
	}

	/** A timed piece of handling with sounds on its beats. */
	public record Clip(int ticks, List<Cue> cues) {
		public static Clip of(int ticks, Cue... cues) {
			return new Clip(ticks, List.of(cues));
		}
	}

	/** A sound (by its deadwake: name, e.g. "gun.mag_out") at a tick into a clip. */
	public record Cue(int tick, String sound) {
	}

	public static Cue cue(int tick, String sound) {
		return new Cue(tick, sound);
	}

	/** Loaded one round at a time (shotgun, bolt rifle) rather than a whole magazine or cylinder. */
	public boolean perRoundReload() {
		return this.action == Action.PUMP || this.action == Action.BOLT;
	}

	public boolean hasScope() {
		return this.aimZoom <= 0.5F;
	}

	public boolean automatic() {
		return this.action == Action.AUTO;
	}
}
