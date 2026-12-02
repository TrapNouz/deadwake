package io.github.trapnouz.deadwake.client.mixin;

import io.github.trapnouz.deadwake.backpack.BackSlot;
import io.github.trapnouz.deadwake.client.backpack.BackpackClient;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Places the back slot in the creative inventory tab, right of the armour (vanilla would put it over the hotbar). */
@Mixin(CreativeModeInventoryScreen.class)
public abstract class CreativeInventoryMixin {
	private static final String WRAPPER = "Lnet/minecraft/client/gui/screens/inventory/CreativeModeInventoryScreen$SlotWrapper;<init>(Lnet/minecraft/world/inventory/Slot;III)V";

	@ModifyArg(method = "selectTab", at = @At(value = "INVOKE", target = WRAPPER), index = 2)
	private int deadwake$backSlotX(Slot target, int index, int x, int y) {
		return target instanceof BackSlot ? BackpackClient.CREATIVE_X : x;
	}

	@ModifyArg(method = "selectTab", at = @At(value = "INVOKE", target = WRAPPER), index = 3)
	private int deadwake$backSlotY(Slot target, int index, int x, int y) {
		return target instanceof BackSlot ? BackpackClient.CREATIVE_Y : y;
	}

	@Inject(method = "extractBackground", at = @At("TAIL"))
	private void deadwake$backSlotFrame(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a, CallbackInfo ci) {
		if (((CreativeModeInventoryScreen) (Object) this).isInventoryOpen()) {
			AbstractContainerScreenAccessor screen = (AbstractContainerScreenAccessor) this;
			graphics.blitSprite(RenderPipelines.GUI_TEXTURED, BackpackClient.SLOT_FRAME, screen.deadwake$leftPos() + BackpackClient.CREATIVE_X - 1,
				screen.deadwake$topPos() + BackpackClient.CREATIVE_Y - 1, 18, 18);
		}
	}
}
