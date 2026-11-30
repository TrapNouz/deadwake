package io.github.trapnouz.deadwake.gun;

import io.github.trapnouz.deadwake.config.DeadwakeConfig;
import net.fabricmc.fabric.api.loot.v3.LootTableEvents;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.storage.loot.BuiltInLootTables;
import net.minecraft.world.level.storage.loot.LootPool;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.entries.EmptyLootItem;
import net.minecraft.world.level.storage.loot.entries.LootItem;
import net.minecraft.world.level.storage.loot.entries.LootPoolEntryContainer;
import net.minecraft.world.level.storage.loot.functions.SetItemCountFunction;
import net.minecraft.world.level.storage.loot.functions.SetItemDamageFunction;
import net.minecraft.world.level.storage.loot.providers.number.floats.ContextFloatProviders;
import net.minecraft.world.level.storage.loot.providers.number.ints.ContextIntProviders;

import java.util.Map;

/**
 * Ammunition in chests, and (rarely, and worn) guns. Police officers and soldiers among the dead
 * carry rounds too (see WalkerLoot).
 */
public final class GunLoot {
	/** How armed each kind of chest is: 1 = a few rounds now and then, 3 = a real cache. */
	private static final Map<ResourceKey<LootTable>, Integer> CHESTS = Map.ofEntries(
		Map.entry(BuiltInLootTables.VILLAGE_WEAPONSMITH, 3),
		Map.entry(BuiltInLootTables.VILLAGE_TOOLSMITH, 2),
		Map.entry(BuiltInLootTables.PILLAGER_OUTPOST, 3),
		Map.entry(BuiltInLootTables.WOODLAND_MANSION, 3),
		Map.entry(BuiltInLootTables.SIMPLE_DUNGEON, 2),
		Map.entry(BuiltInLootTables.ABANDONED_MINESHAFT, 2),
		Map.entry(BuiltInLootTables.STRONGHOLD_CROSSING, 2),
		Map.entry(BuiltInLootTables.SHIPWRECK_SUPPLY, 2),
		Map.entry(BuiltInLootTables.BURIED_TREASURE, 2),
		Map.entry(BuiltInLootTables.DESERT_PYRAMID, 2),
		Map.entry(BuiltInLootTables.JUNGLE_TEMPLE, 2),
		Map.entry(BuiltInLootTables.RUINED_PORTAL, 1),
		Map.entry(BuiltInLootTables.IGLOO_CHEST, 1),
		Map.entry(BuiltInLootTables.VILLAGE_PLAINS_HOUSE, 1),
		Map.entry(BuiltInLootTables.VILLAGE_DESERT_HOUSE, 1),
		Map.entry(BuiltInLootTables.VILLAGE_TAIGA_HOUSE, 1),
		Map.entry(BuiltInLootTables.VILLAGE_SNOWY_HOUSE, 1),
		Map.entry(BuiltInLootTables.VILLAGE_SAVANNA_HOUSE, 1),
		Map.entry(BuiltInLootTables.ANCIENT_CITY, 2)
	);

	private GunLoot() {
	}

	private static LootPoolEntryContainer.Builder<?> ammo(Item item, int weight, int min, int max) {
		return LootItem.lootTableItem(item).setWeight(weight).apply(SetItemCountFunction.setCount(ContextIntProviders.between(min, max)));
	}

	private static LootPoolEntryContainer.Builder<?> worn(Item item, int weight) {
		return LootItem.lootTableItem(item).setWeight(weight).apply(SetItemDamageFunction.setDamage(ContextFloatProviders.between(0.25F, 0.85F)));
	}

	public static void init() {
		LootTableEvents.MODIFY.register((key, table, source, registries) -> {
			if (!source.isBuiltin() || !DeadwakeConfig.get().addWeaponLoot) {
				return;
			}
			Integer level = CHESTS.get(key);
			if (level == null) {
				return;
			}
			table.withPool(LootPool.lootPool()
				.setRolls(ContextIntProviders.exactly(1))
				.add(EmptyLootItem.emptyItem().setWeight(Math.max(10, 70 - level * 20)))
				.add(ammo(Guns.AMMO_9MM, 30, 4, 12))
				.add(ammo(Guns.SHOTGUN_SHELL, 20, 2, 6))
				.add(ammo(Guns.AMMO_357, 12, 3, 8))
				.add(ammo(Guns.AMMO_556, 10, 5, 15))
				.add(ammo(Guns.AMMO_308, 8, 2, 5)));
			table.withPool(LootPool.lootPool()
				.setRolls(ContextIntProviders.exactly(1))
				.add(EmptyLootItem.emptyItem().setWeight(400 - level * 100))
				.add(worn(Guns.PISTOL, 20))
				.add(worn(Guns.REVOLVER, 10))
				.add(worn(Guns.PUMP_SHOTGUN, 10))
				.add(worn(Guns.HUNTING_RIFLE, 5))
				.add(worn(Guns.ASSAULT_RIFLE, 2)));
		});
	}
}
