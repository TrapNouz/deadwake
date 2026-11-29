package io.github.trapnouz.deadwake.client.compat;

import io.github.trapnouz.deadwake.Deadwake;
import io.github.trapnouz.deadwake.client.MedicalAnimations;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import java.lang.reflect.Method;
import java.util.function.Predicate;

/**
 * Punchy! (first-person animations and visible hands) draws held items itself. While a medical item
 * is being used, Deadwake asks Punchy! to leave that item to Minecraft's own renderer, so Deadwake's
 * use animation plays instead of the item being drawn twice. The rest of the time Punchy! handles the
 * items as usual. Done through reflection, so Deadwake needs nothing from Punchy! to build or run.
 */
public final class PunchyCompat {
	private PunchyCompat() {
	}

	public static void init() {
		if (!FabricLoader.getInstance().isModLoaded("punchy")) {
			return;
		}
		try {
			Class<?> api = Class.forName("punchy.api.PunchyApi");
			Method leave = api.getMethod("leaveItemsToMinecraft", String.class, Predicate.class);
			Predicate<Object> beingUsed = PunchyCompat::isMedicalItemInUse;
			leave.invoke(null, Deadwake.MOD_ID, beingUsed);
			Deadwake.LOGGER.info("Punchy! found: medical item animations will take over while an item is being used");
		} catch (ReflectiveOperationException | RuntimeException e) {
			Deadwake.LOGGER.warn("Couldn't set up Punchy! compatibility; medical items may be drawn twice while used", e);
		}
	}

	private static boolean isMedicalItemInUse(Object item) {
		if (!(item instanceof ItemStack stack) || MedicalAnimations.kindOf(stack) == null) {
			return false;
		}
		Player player = Minecraft.getInstance().player;
		return player != null && player.isUsingItem() && player.getUseItem().is(stack.getItem());
	}
}
