package io.github.trapnouz.deadwake.gun;

import io.github.trapnouz.deadwake.Deadwake;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.sounds.SoundEvent;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Every gun sound, by its name (tools/generate_gun_sounds.py makes the files). */
public final class GunSounds {
	public static final List<String> NAMES = List.of(
		"gun.pistol.fire", "gun.revolver.fire", "gun.shotgun.fire", "gun.rifle.fire", "gun.assault_rifle.fire",
		"gun.dry_fire", "gun.impact", "gun.mag_out", "gun.mag_in", "gun.slide_release", "gun.rifle_mag_out", "gun.rifle_mag_in",
		"gun.charging_handle", "gun.cylinder_open", "gun.cylinder_close", "gun.ejector", "gun.speedloader", "gun.pump",
		"gun.shell_insert", "gun.bolt_open", "gun.bolt_close", "gun.round_insert", "gun.casing", "gun.inspect");
	private static final Map<String, Holder<SoundEvent>> SOUNDS = new HashMap<>();

	static {
		for (String name : NAMES) {
			SOUNDS.put(name, Registry.registerForHolder(BuiltInRegistries.SOUND_EVENT, Deadwake.id(name),
				SoundEvent.createVariableRangeEvent(Deadwake.id(name))));
		}
	}

	private GunSounds() {
	}

	public static Holder<SoundEvent> get(String name) {
		Holder<SoundEvent> sound = SOUNDS.get(name);
		if (sound == null) {
			throw new IllegalArgumentException("No gun sound " + name);
		}
		return sound;
	}

	public static void init() {
		// Loads the class, registering the sounds.
	}
}
