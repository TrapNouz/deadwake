package io.github.trapnouz.deadwake.infection;

import io.github.trapnouz.deadwake.config.DeadwakeConfig;
import io.github.trapnouz.deadwake.registry.ModItems;
import net.fabricmc.fabric.api.loot.v3.LootTableEvents;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.level.storage.loot.BuiltInLootTables;
import net.minecraft.world.level.storage.loot.LootPool;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.entries.EmptyLootItem;
import net.minecraft.world.level.storage.loot.entries.LootItem;
import net.minecraft.world.level.storage.loot.functions.SetItemCountFunction;
import net.minecraft.world.level.storage.loot.predicates.LootItemKilledByPlayerCondition;
import net.minecraft.world.level.storage.loot.predicates.LootItemRandomChanceCondition;
import net.minecraft.world.level.storage.loot.providers.number.ints.ContextIntProviders;

import java.util.Map;
import java.util.Set;

/** Puts medical supplies into vanilla chests and blood samples into zombie drops. */
public final class MedicalLoot {
	/** Chests worth scavenging, with how likely they are to hold medical supplies (weights out of 100). */
	private static final Map<ResourceKey<LootTable>, Integer> CHESTS = Map.ofEntries(
		Map.entry(BuiltInLootTables.VILLAGE_PLAINS_HOUSE, 45),
		Map.entry(BuiltInLootTables.VILLAGE_DESERT_HOUSE, 45),
		Map.entry(BuiltInLootTables.VILLAGE_TAIGA_HOUSE, 45),
		Map.entry(BuiltInLootTables.VILLAGE_SNOWY_HOUSE, 45),
		Map.entry(BuiltInLootTables.VILLAGE_SAVANNA_HOUSE, 45),
		Map.entry(BuiltInLootTables.VILLAGE_TEMPLE, 70),
		Map.entry(BuiltInLootTables.SIMPLE_DUNGEON, 50),
		Map.entry(BuiltInLootTables.ABANDONED_MINESHAFT, 35),
		Map.entry(BuiltInLootTables.SHIPWRECK_SUPPLY, 40),
		Map.entry(BuiltInLootTables.IGLOO_CHEST, 60),
		Map.entry(BuiltInLootTables.PILLAGER_OUTPOST, 40),
		Map.entry(BuiltInLootTables.DESERT_PYRAMID, 40),
		Map.entry(BuiltInLootTables.JUNGLE_TEMPLE, 40),
		Map.entry(BuiltInLootTables.STRONGHOLD_CROSSING, 50),
		Map.entry(BuiltInLootTables.ANCIENT_CITY, 50)
	);

	private MedicalLoot() {
	}

	public static void init() {
		Set<ResourceKey<LootTable>> zombieTables = Set.of(
			EntityTypes.ZOMBIE.getDefaultLootTable().orElseThrow(),
			EntityTypes.HUSK.getDefaultLootTable().orElseThrow(),
			EntityTypes.ZOMBIE_VILLAGER.getDefaultLootTable().orElseThrow(),
			EntityTypes.DROWNED.getDefaultLootTable().orElseThrow());

		LootTableEvents.MODIFY.register((key, tableBuilder, source, registries) -> {
			if (!source.isBuiltin()) {
				return;
			}
			DeadwakeConfig config = DeadwakeConfig.get();
			Integer chance = CHESTS.get(key);
			if (chance != null && config.addMedicalLoot) {
				// One roll: mostly bandages and disinfectant, sometimes antibiotics, very rarely the serum.
				int found = chance;
				tableBuilder.withPool(LootPool.lootPool()
					.setRolls(ContextIntProviders.exactly(1))
					.add(EmptyLootItem.emptyItem().setWeight(Math.max(1, 100 - found) * 10))
					.add(LootItem.lootTableItem(ModItems.BANDAGE).setWeight(found * 4)
						.apply(SetItemCountFunction.setCount(ContextIntProviders.between(1, 3))))
					.add(LootItem.lootTableItem(ModItems.DISINFECTANT).setWeight(found * 3)
						.apply(SetItemCountFunction.setCount(ContextIntProviders.between(1, 2))))
					.add(LootItem.lootTableItem(ModItems.ANTIBIOTICS).setWeight(found * 2))
					.add(LootItem.lootTableItem(ModItems.ZOMBIE_CURE_SERUM).setWeight(Math.max(1, found / 5))));
			}
			if (zombieTables.contains(key)) {
				tableBuilder.withPool(LootPool.lootPool()
					.setRolls(ContextIntProviders.exactly(1))
					.when(LootItemKilledByPlayerCondition.killedByPlayer())
					.when(LootItemRandomChanceCondition.randomChance((float) config.zombieBloodDropChance))
					.add(LootItem.lootTableItem(ModItems.ZOMBIE_BLOOD)));
			}
		});
	}

}
