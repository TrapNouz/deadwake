package io.github.trapnouz.deadwake.client.mixin;

import io.github.trapnouz.deadwake.backpack.BackSlot;
import io.github.trapnouz.deadwake.client.backpack.BackpackClient;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.renderer.RenderPipelines;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Draws the back slot's frame beside the offhand slot (the vanilla background has no slot there). */
@Mixin(InventoryScreen.class)
public abstract class InventoryScreenMixin {
	@Inject(method = "extractBackground", at = @At("TAIL"))
	private void deadwake$backSlotFrame(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a, CallbackInfo ci) {
		AbstractContainerScreenAccessor screen = (AbstractContainerScreenAccessor) this;
		graphics.blitSprite(RenderPipelines.GUI_TEXTURED, BackpackClient.SLOT_FRAME, screen.deadwake$leftPos() + BackSlot.X - 1,
			screen.deadwake$topPos() + BackSlot.Y - 1, 18, 18);
	}
}
