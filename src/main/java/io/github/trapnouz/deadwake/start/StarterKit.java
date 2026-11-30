package io.github.trapnouz.deadwake.start;

import com.mojang.serialization.Codec;
import io.github.trapnouz.deadwake.Deadwake;
import io.github.trapnouz.deadwake.config.DeadwakeConfig;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * The first time a player joins a world they start with a sidearm: a loaded pistol from Timeless and
 * Classics Zero (TaCZ) and some spare rounds, when that mod is installed. Deadwake doesn't depend on
 * TaCZ: the gun and ammo are built the way TaCZ stores them (its item ids, and the gun and ammo ids
 * in the item's custom data), so without it nothing is given.
 */
public final class StarterKit {
	/** Whether this player has had their starting kit in this world (kept through death). */
	public static final AttachmentType<Boolean> GIVEN = AttachmentRegistry.<Boolean>builder()
		.persistent(Codec.BOOL)
		.copyOnDeath()
		.buildAndRegister(Deadwake.id("starter_kit_given"));

	static final String TACZ = "tacz";
	static final Identifier GUN_ITEM = Identifier.fromNamespaceAndPath(TACZ, "modern_kinetic_gun");
	static final Identifier AMMO_ITEM = Identifier.fromNamespaceAndPath(TACZ, "ammo");

	private StarterKit() {
	}

	public static void init() {
		ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> onJoin(handler.player));
	}

	static void onJoin(ServerPlayer player) {
		if (Boolean.TRUE.equals(player.getAttached(GIVEN)) || !DeadwakeConfig.get().starterPistol) {
			return;
		}
		List<ItemStack> kit = kit();
		if (kit.isEmpty()) {
			// No TaCZ (yet): don't mark it, so adding the mod later still arms players who haven't had one.
			return;
		}
		give(player, kit);
		player.setAttached(GIVEN, true);
	}

	/** Puts the kit in the player's inventory, dropping at their feet what doesn't fit. */
	public static void give(ServerPlayer player, List<ItemStack> kit) {
		for (ItemStack stack : kit) {
			ItemStack copy = stack.copy();
			if (!player.getInventory().add(copy) && !copy.isEmpty()) {
				player.spawnAtLocation(player.level(), copy);
			}
		}
	}

	/** The pistol and its spare rounds, or nothing when TaCZ isn't installed. */
	public static List<ItemStack> kit() {
		if (!FabricLoader.getInstance().isModLoaded(TACZ)) {
			return List.of();
		}
		Optional<Item> gun = item(GUN_ITEM);
		Optional<Item> ammo = item(AMMO_ITEM);
		if (gun.isEmpty() || ammo.isEmpty()) {
			Deadwake.LOGGER.warn("TaCZ is installed but its gun or ammo item isn't registered; no starting pistol given");
			return List.of();
		}
		return build(gun.get(), ammo.get(), DeadwakeConfig.get());
	}

	/** The kit made from these two items, with the gun and ammo ids TaCZ reads from custom data. */
	public static List<ItemStack> build(Item gunItem, Item ammoItem, DeadwakeConfig config) {
		List<ItemStack> kit = new ArrayList<>();
		ItemStack gun = new ItemStack(gunItem);
		CompoundTag gunTag = new CompoundTag();
		gunTag.putString("GunId", config.starterGun);
		gunTag.putString("GunFireMode", "SEMI");
		gunTag.putInt("GunCurrentAmmoCount", config.starterMagazine);
		gunTag.putBoolean("HasBulletInBarrel", config.starterMagazine > 0);
		gun.set(DataComponents.CUSTOM_DATA, CustomData.of(gunTag));
		kit.add(gun);
		// The rounds come as one pile (or a few of up to 99). Some TaCZ builds register ammo that
		// doesn't stack until it learns its size from the gun pack, which would spread every round over
		// its own slot and fill the inventory: each pile carries its own stack size.
		int left = config.starterSpareRounds;
		while (left > 0) {
			int count = Math.min(left, MAX_PILE);
			ItemStack ammo = new ItemStack(ammoItem, 1);
			if (ammo.getMaxStackSize() < count) {
				ammo.set(DataComponents.MAX_STACK_SIZE, count);
			}
			ammo.setCount(count);
			CompoundTag ammoTag = new CompoundTag();
			ammoTag.putString("AmmoId", config.starterAmmo);
			ammo.set(DataComponents.CUSTOM_DATA, CustomData.of(ammoTag));
			kit.add(ammo);
			left -= count;
		}
		return kit;
	}

	/** The most rounds in one pile (the largest stack the game allows). */
	static final int MAX_PILE = 99;

	private static Optional<Item> item(Identifier id) {
		return BuiltInRegistries.ITEM.getOptional(id).filter(item -> item != Items.AIR);
	}
}
