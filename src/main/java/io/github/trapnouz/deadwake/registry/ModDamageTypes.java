package io.github.trapnouz.deadwake.registry;

import io.github.trapnouz.deadwake.Deadwake;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;

/** Damage types are defined in data/deadwake/damage_type/*.json. */
public final class ModDamageTypes {
	public static final ResourceKey<DamageType> BLEEDING = ResourceKey.create(Registries.DAMAGE_TYPE, Deadwake.id("bleeding"));
	public static final ResourceKey<DamageType> INFECTION = ResourceKey.create(Registries.DAMAGE_TYPE, Deadwake.id("infection"));
	public static final ResourceKey<DamageType> BULLET = ResourceKey.create(Registries.DAMAGE_TYPE, Deadwake.id("bullet"));

	private ModDamageTypes() {
	}

	public static DamageSource source(ServerLevel level, ResourceKey<DamageType> type) {
		return level.damageSources().source(type);
	}
}
