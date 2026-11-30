package io.github.trapnouz.deadwake.gun;

import io.github.trapnouz.deadwake.Deadwake;
import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;

import java.util.List;
import java.util.function.Function;
import java.util.function.Supplier;

import static io.github.trapnouz.deadwake.gun.GunSpec.Clip;
import static io.github.trapnouz.deadwake.gun.GunSpec.cue;

/** Deadwake's guns and their ammunition. */
public final class Guns {
	public static final Item AMMO_9MM = item("ammo_9mm", Item::new, new Item.Properties());
	public static final Item AMMO_357 = item("ammo_357", Item::new, new Item.Properties());
	public static final Item SHOTGUN_SHELL = item("shotgun_shell", Item::new, new Item.Properties().stacksTo(32));
	public static final Item AMMO_308 = item("ammo_308", Item::new, new Item.Properties().stacksTo(32));
	public static final Item AMMO_556 = item("ammo_556", Item::new, new Item.Properties());

	public static final GunSpec PISTOL_SPEC = new GunSpec("pistol", 15, 3, GunSpec.Action.SEMI, 1, 6.0F, 2.0F,
		2.5F, 0.5F, 24, 80, 3.0F, 0.88F, 48, 4.0F, "gun.pistol.fire",
		Clip.of(32, cue(3, "gun.mag_out"), cue(17, "gun.mag_in")),
		Clip.of(42, cue(3, "gun.mag_out"), cue(17, "gun.mag_in"), cue(30, "gun.slide_release")),
		null, null, null, null);
	public static final GunSpec REVOLVER_SPEC = new GunSpec("revolver", 6, 7, GunSpec.Action.REVOLVER, 1, 11.0F, 2.0F,
		2.0F, 0.35F, 32, 90, 6.5F, 0.86F, 56, 4.5F, "gun.revolver.fire",
		Clip.of(64, cue(5, "gun.cylinder_open"), cue(13, "gun.ejector"), cue(30, "gun.speedloader"), cue(46, "gun.cylinder_close")),
		Clip.of(64, cue(5, "gun.cylinder_open"), cue(13, "gun.ejector"), cue(30, "gun.speedloader"), cue(46, "gun.cylinder_close")),
		null, null, null, null);
	public static final GunSpec PUMP_SHOTGUN_SPEC = new GunSpec("pump_shotgun", 6, 17, GunSpec.Action.PUMP, 8, 3.5F, 1.5F,
		6.0F, 4.5F, 10, 36, 9.0F, 0.92F, 80, 5.0F, "gun.shotgun.fire",
		null, null,
		Clip.of(8),
		Clip.of(11, cue(7, "gun.shell_insert")),
		Clip.of(14, cue(5, "gun.pump")),
		Clip.of(16, cue(4, "gun.pump")));
	public static final GunSpec HUNTING_RIFLE_SPEC = new GunSpec("hunting_rifle", 5, 26, GunSpec.Action.BOLT, 1, 18.0F, 2.5F,
		4.0F, 0.05F, 100, 180, 10.0F, 0.3F, 96, 6.0F, "gun.rifle.fire",
		null, null,
		Clip.of(12, cue(3, "gun.bolt_open")),
		Clip.of(12, cue(8, "gun.round_insert")),
		Clip.of(12, cue(5, "gun.bolt_close")),
		Clip.of(22, cue(5, "gun.bolt_open"), cue(14, "gun.bolt_close")));
	public static final GunSpec ASSAULT_RIFLE_SPEC = new GunSpec("assault_rifle", 30, 2, GunSpec.Action.AUTO, 1, 6.0F, 2.0F,
		3.0F, 0.9F, 48, 120, 1.8F, 0.78F, 80, 5.0F, "gun.assault_rifle.fire",
		Clip.of(40, cue(4, "gun.rifle_mag_out"), cue(22, "gun.rifle_mag_in")),
		Clip.of(52, cue(4, "gun.rifle_mag_out"), cue(22, "gun.rifle_mag_in"), cue(40, "gun.charging_handle")),
		null, null, null, null);

	public static final Item PISTOL = gun(PISTOL_SPEC, 500, () -> AMMO_9MM);
	public static final Item REVOLVER = gun(REVOLVER_SPEC, 700, () -> AMMO_357);
	public static final Item PUMP_SHOTGUN = gun(PUMP_SHOTGUN_SPEC, 450, () -> SHOTGUN_SHELL);
	public static final Item HUNTING_RIFLE = gun(HUNTING_RIFLE_SPEC, 550, () -> AMMO_308);
	public static final Item ASSAULT_RIFLE = gun(ASSAULT_RIFLE_SPEC, 900, () -> AMMO_556);

	public static final List<Item> ALL = List.of(PISTOL, REVOLVER, PUMP_SHOTGUN, HUNTING_RIFLE, ASSAULT_RIFLE);

	private Guns() {
	}

	private static Item gun(GunSpec spec, int durability, Supplier<Item> ammo) {
		return item(spec.id(), p -> new GunItem(spec, ammo, p), new Item.Properties().stacksTo(1).durability(durability).rarity(Rarity.UNCOMMON));
	}

	private static Item item(String name, Function<Item.Properties, Item> factory, Item.Properties properties) {
		ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, Deadwake.id(name));
		return Registry.register(BuiltInRegistries.ITEM, key, factory.apply(properties.setId(key)));
	}

	public static void init() {
		GunComponents.init();
		GunNetworking.init();
		GunLoot.init();
		CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.COMBAT).register(output -> {
			for (Item gun : ALL) {
				output.accept(gun);
			}
			output.accept(AMMO_9MM);
			output.accept(AMMO_357);
			output.accept(SHOTGUN_SHELL);
			output.accept(AMMO_308);
			output.accept(AMMO_556);
		});
	}
}
