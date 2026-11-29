package io.github.trapnouz.deadwake.registry;

import io.github.trapnouz.deadwake.Deadwake;
import io.github.trapnouz.deadwake.item.MedicalItem;
import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemUseAnimation;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.component.Consumable;

import java.util.function.Function;

public final class ModItems {
	public static final Item BANDAGE = register("bandage",
		p -> new MedicalItem(MedicalItem.Kind.BANDAGE, p),
		new Item.Properties().stacksTo(16).component(net.minecraft.core.component.DataComponents.CONSUMABLE,
			Consumable.builder().consumeSeconds(2.0F).animation(ItemUseAnimation.NONE).sound(SoundEvents.ARMOR_EQUIP_LEATHER).hasConsumeParticles(false).build()));
	public static final Item DISINFECTANT = register("disinfectant",
		p -> new MedicalItem(MedicalItem.Kind.DISINFECTANT, p),
		new Item.Properties().stacksTo(16).craftRemainder(Items.GLASS_BOTTLE).usingConvertsTo(Items.GLASS_BOTTLE)
			.component(net.minecraft.core.component.DataComponents.CONSUMABLE, drink(1.6F)));
	public static final Item ANTIBIOTICS = register("antibiotics",
		p -> new MedicalItem(MedicalItem.Kind.ANTIBIOTICS, p),
		new Item.Properties().stacksTo(16).rarity(Rarity.UNCOMMON)
			.component(net.minecraft.core.component.DataComponents.CONSUMABLE,
				Consumable.builder().consumeSeconds(1.0F).animation(ItemUseAnimation.NONE).sound(SoundEvents.GENERIC_EAT).hasConsumeParticles(false).build()));
	public static final Item ZOMBIE_CURE_SERUM = register("zombie_cure_serum",
		p -> new MedicalItem(MedicalItem.Kind.SERUM, p),
		new Item.Properties().stacksTo(4).rarity(Rarity.RARE).usingConvertsTo(Items.GLASS_BOTTLE)
			.component(net.minecraft.core.component.DataComponents.CONSUMABLE, drink(2.5F)));
	public static final Item ZOMBIE_BLOOD = register("zombie_blood", Item::new, new Item.Properties());

	private ModItems() {
	}

	private static Consumable drink(float seconds) {
		// The client plays Deadwake's own animation for each medical item (MedicalAnimations).
		return Consumable.builder().consumeSeconds(seconds).animation(ItemUseAnimation.NONE).sound(SoundEvents.GENERIC_DRINK)
			.hasConsumeParticles(false).build();
	}

	private static Item register(String name, Function<Item.Properties, Item> factory, Item.Properties properties) {
		ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, Deadwake.id(name));
		return Registry.register(BuiltInRegistries.ITEM, key, factory.apply(properties.setId(key)));
	}

	public static void init() {
		CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.FOOD_AND_DRINKS).register(output -> {
			output.accept(BANDAGE);
			output.accept(DISINFECTANT);
			output.accept(ANTIBIOTICS);
			output.accept(ZOMBIE_CURE_SERUM);
		});
		CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.INGREDIENTS).register(output -> output.accept(ZOMBIE_BLOOD));
	}
}
