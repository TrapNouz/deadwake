package io.github.trapnouz.deadwake.client.backpack;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.trapnouz.deadwake.Deadwake;
import io.github.trapnouz.deadwake.backpack.BackpackTier;
import io.github.trapnouz.deadwake.backpack.Backpacks;
import io.github.trapnouz.deadwake.client.zombie.JsonModels;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.LivingEntityRenderLayerRegistrationCallback;
import net.fabricmc.fabric.api.client.rendering.v1.ModelLayerRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.resources.Identifier;

/** The backpack on the client: the key that opens it, and the pack seen on players' backs. */
public final class BackpackClient {
	public static final KeyMapping OPEN = new KeyMapping(Backpacks.KEY_NAME, InputConstants.KEY_B,
		KeyMapping.Category.INVENTORY);
	/** The tier of backpack a player is seen wearing (absent for none). */
	public static final RenderStateDataKey<BackpackTier> WORN = RenderStateDataKey.create(() -> "deadwake:backpack");
	public static final ModelLayerLocation LAYER = new ModelLayerLocation(Deadwake.id("backpack"), "main");
	/** The slot frame drawn behind the back slot in the inventory screens. */
	public static final Identifier SLOT_FRAME = Deadwake.id("container/back_slot");
	/** Where the back slot goes in the creative inventory tab: mirroring the offhand slot, right of the armour. */
	public static final int CREATIVE_X = 127;
	public static final int CREATIVE_Y = 20;

	private BackpackClient() {
	}

	public static void init() {
		KeyMappingHelper.registerKeyMapping(OPEN);
		ModelLayerRegistry.registerModelLayer(LAYER, () -> JsonModels.load("backpack"));
		LivingEntityRenderLayerRegistrationCallback.EVENT.register((type, renderer, helper, context) -> {
			if (renderer instanceof AvatarRenderer<?> avatar) {
				helper.register(new BackpackLayer(avatar, context.getModelSet()));
			}
		});
		ClientTickEvents.END_CLIENT_TICK.register(mc -> {
			while (OPEN.consumeClick()) {
				if (mc.player != null && mc.gui.screen() == null) {
					ClientPlayNetworking.send(Backpacks.OpenPayload.INSTANCE);
				}
			}
		});
		// The same key works from the inventory screen, to look in the pack while sorting things.
		ScreenEvents.AFTER_INIT.register((mc, screen, width, height) -> {
			if (screen instanceof InventoryScreen || screen instanceof CreativeModeInventoryScreen) {
				ScreenKeyboardEvents.afterKeyPress(screen).register((s, key) -> {
					boolean inventoryTab = !(s instanceof CreativeModeInventoryScreen creative) || creative.isInventoryOpen();
					if (inventoryTab && OPEN.matches(key) && Minecraft.getInstance().player != null) {
						ClientPlayNetworking.send(Backpacks.OpenPayload.INSTANCE);
					}
				});
			}
		});
	}

	public static Identifier texture(BackpackTier tier) {
		return Deadwake.id("textures/entity/backpack/" + tier.id() + ".png");
	}
}
