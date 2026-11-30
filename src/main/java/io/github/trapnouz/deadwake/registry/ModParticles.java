package io.github.trapnouz.deadwake.registry;

import io.github.trapnouz.deadwake.Deadwake;
import net.fabricmc.fabric.api.particle.v1.FabricParticleTypes;
import net.minecraft.core.Registry;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.registries.BuiltInRegistries;

/** Spent brass and shotgun hulls thrown out of guns. */
public final class ModParticles {
	public static final SimpleParticleType BRASS_CASING = Registry.register(BuiltInRegistries.PARTICLE_TYPE, Deadwake.id("brass_casing"),
		FabricParticleTypes.simple(true));
	public static final SimpleParticleType SHOTGUN_HULL = Registry.register(BuiltInRegistries.PARTICLE_TYPE, Deadwake.id("shotgun_hull"),
		FabricParticleTypes.simple(true));

	private ModParticles() {
	}

	public static void init() {
		// Loads the class.
	}
}
