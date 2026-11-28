package io.github.trapnouz.deadwake.registry;

import io.github.trapnouz.deadwake.Deadwake;
import io.github.trapnouz.deadwake.zombie.BodyPartEntity;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;

public final class ModEntities {
	public static final ResourceKey<EntityType<?>> BODY_PART_KEY = ResourceKey.create(Registries.ENTITY_TYPE, Deadwake.id("body_part"));
	public static final EntityType<BodyPartEntity> BODY_PART = Registry.register(BuiltInRegistries.ENTITY_TYPE, BODY_PART_KEY,
		EntityType.Builder.<BodyPartEntity>of(BodyPartEntity::new, MobCategory.MISC)
			.sized(0.3F, 0.3F)
			.clientTrackingRange(6)
			.updateInterval(2)
			.noLootTable()
			.build(BODY_PART_KEY));

	private ModEntities() {
	}

	public static void init() {
		// Loads the class, registering the entity types.
	}
}
