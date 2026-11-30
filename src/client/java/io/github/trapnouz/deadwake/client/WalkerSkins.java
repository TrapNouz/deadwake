package io.github.trapnouz.deadwake.client;

import io.github.trapnouz.deadwake.Deadwake;
import net.fabricmc.fabric.api.resource.v1.ResourceLoader;
import net.fabricmc.fabric.api.resource.v1.pack.PackActivationType;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The "Deadwake Walkers" resource pack, built into the mod and on by default: many different skins
 * for regular zombies and husks. Vanilla gives every zombie the same skin, so the variant is picked
 * here, from each zombie's UUID: it keeps the same one for good. Turn the pack off in the Resource
 * Packs screen to go back to vanilla's look; other packs can add or replace skins
 * (assets/deadwake/textures/entity/walker/zombie_N.png and husk_N.png, counting up from 1).
 */
public final class WalkerSkins {
	private static final int MAX = 64;
	private static List<String> packs = List.of();
	private static final Map<String, Integer> COUNTS = new HashMap<>();

	private WalkerSkins() {
	}

	public static void init() {
		FabricLoader.getInstance().getModContainer(Deadwake.MOD_ID).ifPresent(mod ->
			ResourceLoader.registerBuiltinPack(Deadwake.id("walkers"), mod, Component.literal("Deadwake Walkers"), PackActivationType.DEFAULT_ENABLED));
	}

	/** The skin for a zombie ("zombie") or husk ("husk") with this seed, or null if no pack provides any. */
	public static @Nullable Identifier skin(String kind, int seed) {
		int count = count(kind);
		if (count == 0) {
			return null;
		}
		return Deadwake.id("textures/entity/walker/" + kind + "_" + (Math.floorMod(seed, count) + 1) + ".png");
	}

	/** A seed from a UUID, the same on every client. */
	public static int seed(java.util.UUID uuid) {
		// Shared with the server, which uses it to know who the walker was (see WalkerLoot).
		return io.github.trapnouz.deadwake.zombie.WalkerLoot.seed(uuid);
	}

	private static int count(String kind) {
		Minecraft mc = Minecraft.getInstance();
		List<String> selected = new ArrayList<>(mc.getResourcePackRepository().getSelectedIds());
		if (!selected.equals(packs)) {
			// The packs changed: count the skins again.
			packs = selected;
			COUNTS.clear();
		}
		return COUNTS.computeIfAbsent(kind, k -> {
			int n = 0;
			while (n < MAX && mc.getResourceManager().getResource(Deadwake.id("textures/entity/walker/" + k + "_" + (n + 1) + ".png")).isPresent()) {
				n++;
			}
			return n;
		});
	}
}
