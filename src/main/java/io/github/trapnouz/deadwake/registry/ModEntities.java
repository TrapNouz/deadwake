package io.github.trapnouz.deadwake.registry;

import io.github.trapnouz.deadwake.Deadwake;
import io.github.trapnouz.deadwake.zombie.BodyPartEntity;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.zombie.Zombie;
import io.github.trapnouz.deadwake.zombie.variant.CrawlerZombie;
import io.github.trapnouz.deadwake.zombie.variant.LavaSpit;
import io.github.trapnouz.deadwake.zombie.variant.RunnerZombie;
import io.github.trapnouz.deadwake.zombie.variant.SburgZombie;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;

public final class ModEntities {
	public static final ResourceKey<EntityType<?>> BODY_PART_KEY = ResourceKey.create(Registries.ENTITY_TYPE, Deadwake.id("body_part"));
	public static final EntityType<BodyPartEntity> BODY_PART = Registry.register(BuiltInRegistries.ENTITY_TYPE, BODY_PART_KEY,
		EntityType.Builder.<BodyPartEntity>of(BodyPartEntity::new, MobCategory.MISC)
			.sized(0.3F, 0.3F)
			.clientTrackingRange(6)
			.updateInterval(2)
			.noLootTable()
			.build(BODY_PART_KEY));

	public static final EntityType<CrawlerZombie> CRAWLER = zombie("crawler", CrawlerZombie::new, 0.8F, 0.7F, 0.5F);
	public static final EntityType<RunnerZombie> RUNNER = zombie("runner", RunnerZombie::new, 0.6F, 1.95F, 1.74F);
	public static final EntityType<SburgZombie> SBURG = zombie("sburg", SburgZombie::new, 1.25F, 2.7F, 2.35F);
	public static final EntityType<io.github.trapnouz.deadwake.zombie.variant.BreacherZombie> BREACHER = zombie("breacher",
		io.github.trapnouz.deadwake.zombie.variant.BreacherZombie::new, 1.6F, 3.3F, 3.0F);
	public static final EntityType<io.github.trapnouz.deadwake.zombie.variant.RotcapZombie> ROTCAP = zombie("rotcap",
		io.github.trapnouz.deadwake.zombie.variant.RotcapZombie::new, 0.6F, 1.95F, 1.74F);

	public static final ResourceKey<EntityType<?>> LAVA_SPIT_KEY = ResourceKey.create(Registries.ENTITY_TYPE, Deadwake.id("lava_spit"));
	public static final EntityType<LavaSpit> LAVA_SPIT = Registry.register(BuiltInRegistries.ENTITY_TYPE, LAVA_SPIT_KEY,
		EntityType.Builder.<LavaSpit>of(LavaSpit::new, MobCategory.MISC)
			.sized(0.35F, 0.35F)
			.clientTrackingRange(4)
			.updateInterval(10)
			.noLootTable()
			.build(LAVA_SPIT_KEY));

	public static final ResourceKey<EntityType<?>> FALLEN_DOOR_KEY = ResourceKey.create(Registries.ENTITY_TYPE, Deadwake.id("fallen_door"));
	public static final EntityType<io.github.trapnouz.deadwake.door.FallenDoor> FALLEN_DOOR = Registry.register(BuiltInRegistries.ENTITY_TYPE, FALLEN_DOOR_KEY,
		EntityType.Builder.<io.github.trapnouz.deadwake.door.FallenDoor>of(io.github.trapnouz.deadwake.door.FallenDoor::new, MobCategory.MISC)
			.sized(1.0F, 0.25F)
			.clientTrackingRange(10)
			.updateInterval(20)
			.noLootTable()
			.build(FALLEN_DOOR_KEY));

	public static final ResourceKey<EntityType<?>> HELICOPTER_KEY = ResourceKey.create(Registries.ENTITY_TYPE, Deadwake.id("helicopter"));
	public static final EntityType<io.github.trapnouz.deadwake.spawn.Helicopter> HELICOPTER = Registry.register(BuiltInRegistries.ENTITY_TYPE, HELICOPTER_KEY,
		EntityType.Builder.<io.github.trapnouz.deadwake.spawn.Helicopter>of(io.github.trapnouz.deadwake.spawn.Helicopter::new, MobCategory.MISC)
			.sized(4.0F, 3.0F)
			.clientTrackingRange(20)
			.updateInterval(1)
			.noLootTable()
			.noSave()
			.build(HELICOPTER_KEY));

	private ModEntities() {
	}

	private static <T extends Zombie> EntityType<T> zombie(String name, EntityType.EntityFactory<T> factory, float width, float height, float eyes) {
		ResourceKey<EntityType<?>> key = ResourceKey.create(Registries.ENTITY_TYPE, Deadwake.id(name));
		return Registry.register(BuiltInRegistries.ENTITY_TYPE, key, EntityType.Builder.of(factory, MobCategory.MONSTER)
			.sized(width, height)
			.eyeHeight(eyes)
			.clientTrackingRange(8)
			.notInPeaceful()
			.build(key));
	}

	public static void init() {
		// Registering the entity types happens as the class loads; their attributes are a zombie's.
		FabricDefaultAttributeRegistry.register(CRAWLER, Zombie.createAttributes());
		FabricDefaultAttributeRegistry.register(RUNNER, Zombie.createAttributes());
		// It hunts by sound across a wide area.
		FabricDefaultAttributeRegistry.register(ROTCAP, Zombie.createAttributes().add(Attributes.FOLLOW_RANGE, 48.0));
		FabricDefaultAttributeRegistry.register(SBURG, Zombie.createAttributes()
			.add(Attributes.KNOCKBACK_RESISTANCE, 0.8)
			.add(Attributes.ATTACK_KNOCKBACK, 1.5)
			.add(Attributes.STEP_HEIGHT, 1.0));
		FabricDefaultAttributeRegistry.register(BREACHER, Zombie.createAttributes()
			.add(Attributes.KNOCKBACK_RESISTANCE, 1.0)
			.add(Attributes.ATTACK_KNOCKBACK, 2.0)
			.add(Attributes.STEP_HEIGHT, 1.5)
			.add(Attributes.FOLLOW_RANGE, 48.0));
	}
}
