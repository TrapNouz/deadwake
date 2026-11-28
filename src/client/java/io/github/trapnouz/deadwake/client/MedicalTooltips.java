package io.github.trapnouz.deadwake.client;

import io.github.trapnouz.deadwake.registry.ModItems;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;

/** Hover text on medical items: what each one treats and when it stops working. */
public final class MedicalTooltips {
	private MedicalTooltips() {
	}

	public static void init() {
		ItemTooltipCallback.EVENT.register((stack, context, flag, lines) -> {
			String name = name(stack.getItem());
			if (name == null) {
				return;
			}
			for (int i = 1; i <= 3; i++) {
				String key = "tooltip.deadwake." + name + "." + i;
				Component line = Component.translatable(key);
				if (line.getString().equals(key)) {
					break;
				}
				lines.add(1 + i - 1, line.copy().withStyle(i == 1 ? ChatFormatting.GREEN : ChatFormatting.GRAY));
			}
		});
	}

	private static String name(Item item) {
		if (item == ModItems.BANDAGE) {
			return "bandage";
		} else if (item == ModItems.DISINFECTANT) {
			return "disinfectant";
		} else if (item == ModItems.ANTIBIOTICS) {
			return "antibiotics";
		} else if (item == ModItems.ZOMBIE_CURE_SERUM) {
			return "zombie_cure_serum";
		} else if (item == ModItems.ZOMBIE_BLOOD) {
			return "zombie_blood";
		}
		return null;
	}
}
