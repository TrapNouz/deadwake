package io.github.trapnouz.deadwake.zombie;

import io.github.trapnouz.deadwake.config.DeadwakeConfig;
import io.github.trapnouz.deadwake.registry.ModItems;
import io.github.trapnouz.deadwake.zombie.variant.ZombieKind;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.List;
import java.util.UUID;

/**
 * Walkers still carry what they had on them when they turned, and it fits who they were (the same
 * person their Deadwake Walkers skin shows): a nurse may have a bandage in her pocket, a soldier
 * arrows and gunpowder, a farmer seeds and bread, a mechanic scrap metal. Dropped when a player
 * kills them. About half carry something worth taking.
 */
public final class WalkerLoot {
	/** One thing a zombie may be carrying: the item, how many, and the chance. */
	private record Find(Item item, int min, int max, double chance) {
	}

	private static Find f(Item item, int min, int max, double chance) {
		return new Find(item, min, max, chance);
	}

	/** In the same order as the zombie skins in the Deadwake Walkers pack. */
	private static final List<List<Find>> WALKERS = List.of(
		List.of(f(Items.PAPER, 1, 3, 0.35), f(Items.BREAD, 1, 1, 0.15), f(Items.BOOK, 1, 1, 0.08), f(Items.COMPASS, 1, 1, 0.03)),        // office worker
		List.of(f(Items.IRON_NUGGET, 2, 5, 0.4), f(Items.TORCH, 2, 4, 0.25), f(Items.IRON_INGOT, 1, 1, 0.08)),                           // builder
		List.of(f(ModItems.BANDAGE, 1, 2, 0.3), f(ModItems.DISINFECTANT, 1, 1, 0.12), f(ModItems.ANTIBIOTICS, 1, 1, 0.05)),            // nurse
		List.of(f(Items.ARROW, 2, 6, 0.35), f(Items.BREAD, 1, 1, 0.15), f(Items.IRON_INGOT, 1, 1, 0.06)),                                // police officer
		List.of(f(Items.WHEAT_SEEDS, 2, 5, 0.35), f(Items.CARROT, 1, 3, 0.2), f(Items.POTATO, 1, 3, 0.2), f(Items.BREAD, 1, 2, 0.15)),  // farmer
		List.of(f(Items.APPLE, 1, 2, 0.3), f(Items.SWEET_BERRIES, 2, 5, 0.2)),                                                           // jogger
		List.of(f(Items.COOKIE, 1, 3, 0.3), f(Items.STRING, 1, 3, 0.2), f(Items.EMERALD, 1, 1, 0.03)),                                  // teenager
		List.of(f(Items.GOLD_NUGGET, 1, 4, 0.3), f(Items.POPPY, 1, 1, 0.15), f(Items.SWEET_BERRIES, 1, 3, 0.15)),                      // summer dress
		List.of(f(Items.ARROW, 4, 8, 0.4), f(Items.GUNPOWDER, 1, 2, 0.25), f(ModItems.BANDAGE, 1, 1, 0.1), f(Items.IRON_HELMET, 1, 1, 0.03)), // soldier
		List.of(f(Items.BREAD, 1, 2, 0.3), f(Items.GOLD_NUGGET, 1, 3, 0.2), f(Items.CLOCK, 1, 1, 0.03)),                                // pensioner
		List.of(f(ModItems.BANDAGE, 1, 2, 0.25), f(ModItems.DISINFECTANT, 1, 1, 0.15), f(ModItems.ANTIBIOTICS, 1, 1, 0.08),
			f(ModItems.ZOMBIE_CURE_SERUM, 1, 1, 0.01)),                                                                                  // surgeon
		List.of(f(Items.IRON_NUGGET, 2, 6, 0.4), f(Items.REDSTONE, 1, 3, 0.2), f(Items.COPPER_INGOT, 1, 2, 0.15), f(Items.FLINT_AND_STEEL, 1, 1, 0.05)) // mechanic
	);

	private static final List<List<Find>> HUSKS = List.of(
		List.of(f(Items.COOKED_BEEF, 1, 2, 0.25), f(Items.TORCH, 2, 4, 0.2), f(Items.LEAD, 1, 1, 0.1), f(Items.COMPASS, 1, 1, 0.05)), // hiker
		List.of(f(Items.LEATHER, 1, 3, 0.3), f(Items.WHEAT, 1, 3, 0.2), f(Items.LEAD, 1, 1, 0.1)),                                     // rancher
		List.of(f(Items.IRON_NUGGET, 2, 6, 0.4), f(Items.REDSTONE, 1, 3, 0.2), f(Items.COPPER_INGOT, 1, 2, 0.15)),                      // mechanic
		List.of(f(Items.GOLD_NUGGET, 1, 4, 0.3), f(Items.COOKIE, 1, 2, 0.2), f(Items.MAP, 1, 1, 0.05))                                 // tourist
	);

	private static final List<Find> RUNNER = List.of(f(Items.COOKIE, 1, 2, 0.2), f(Items.STRING, 1, 2, 0.2), f(ModItems.BANDAGE, 1, 1, 0.05));
	private static final List<Find> SBURG = List.of(f(Items.GUNPOWDER, 2, 4, 0.5), f(Items.BLAZE_POWDER, 1, 1, 0.15));
	private static final List<Find> ROTCAP = List.of(f(Items.BROWN_MUSHROOM, 1, 2, 0.35), f(Items.RED_MUSHROOM, 1, 1, 0.15), f(Items.BONE, 1, 2, 0.3));
	private static final List<Find> BREACHER = List.of(f(Items.IRON_INGOT, 3, 6, 1.0), f(Items.GOLD_INGOT, 1, 3, 0.4), f(Items.DIAMOND, 1, 1, 0.15));

	private WalkerLoot() {
	}

	/** A number from a UUID, the same on every side (it picks the walker's skin on the client, and so who it was). */
	public static int seed(UUID uuid) {
		long bits = uuid.getLeastSignificantBits() ^ uuid.getMostSignificantBits();
		return (int) (bits ^ (bits >>> 32)) & 0x7FFFFFFF;
	}

	/** What this zombie was carrying (may be empty). */
	public static List<Find> findsFor(Zombie zombie) {
		ZombieKind kind = ZombieKind.of(zombie);
		return switch (kind) {
			case RUNNER -> RUNNER;
			case SBURG -> SBURG;
			case BREACHER -> BREACHER;
			case ROTCAP -> ROTCAP;
			case CRAWLER -> List.of();
			default -> {
				if (zombie.isBaby()) {
					yield List.of();
				}
				if (zombie.getType() == EntityTypes.HUSK) {
					yield HUSKS.get(Math.floorMod(seed(zombie.getUUID()), HUSKS.size()));
				}
				if (zombie.getType() == EntityTypes.ZOMBIE) {
					yield WALKERS.get(Math.floorMod(seed(zombie.getUUID()), WALKERS.size()));
				}
				yield List.of();
			}
		};
	}

	/** When a player kills a zombie, it drops what it had on it. */
	public static void afterDeath(LivingEntity entity, DamageSource source) {
		if (!DeadwakeConfig.get().zombieLoot || !(entity instanceof Zombie zombie) || !ZombieTweaks.isAffected(zombie)
			|| !(zombie.level() instanceof ServerLevel level) || !(source.getEntity() instanceof Player)) {
			return;
		}
		for (ItemStack stack : roll(findsFor(zombie), zombie.getRandom())) {
			zombie.spawnAtLocation(level, stack);
		}
	}

	/** Rolls each thing it may carry; at most two kinds of thing. */
	public static List<ItemStack> roll(List<Find> finds, RandomSource random) {
		List<ItemStack> out = new java.util.ArrayList<>();
		for (Find find : finds) {
			if (out.size() < 3 && random.nextDouble() < find.chance()) {
				out.add(new ItemStack(find.item(), find.min() + random.nextInt(find.max() - find.min() + 1)));
			}
		}
		return out;
	}

	/** Test hook: the item ids this zombie may carry. */
	public static List<String> possible(Zombie zombie) {
		return findsFor(zombie).stream().map(f -> net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(f.item()).getPath()).toList();
	}
}
