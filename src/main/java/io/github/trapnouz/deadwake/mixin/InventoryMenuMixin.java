package io.github.trapnouz.deadwake.mixin;

import io.github.trapnouz.deadwake.backpack.BackSlot;
import io.github.trapnouz.deadwake.backpack.Backpacks;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Adds the back slot to the player's inventory, after every vanilla slot, and shift-clicking into and out of it. */
@Mixin(InventoryMenu.class)
public abstract class InventoryMenuMixin {
	@Inject(method = "<init>", at = @At("TAIL"))
	private void deadwake$addBackSlot(Inventory inventory, boolean active, Player owner, CallbackInfo ci) {
		((AbstractContainerMenuAccessor) this).deadwake$addSlot(new BackSlot(owner));
	}

	@Inject(method = "quickMoveStack", at = @At("HEAD"), cancellable = true)
	private void deadwake$quickMoveBack(Player player, int index, CallbackInfoReturnable<ItemStack> cir) {
		InventoryMenu menu = (InventoryMenu) (Object) this;
		if (index < 0 || index >= menu.slots.size()) {
			return;
		}
		Slot slot = menu.slots.get(index);
		if (!slot.hasItem()) {
			return;
		}
		AbstractContainerMenuAccessor self = (AbstractContainerMenuAccessor) this;
		ItemStack stack = slot.getItem();
		ItemStack clicked = stack.copy();
		boolean moved;
		if (slot instanceof BackSlot) {
			// Off your back into the inventory.
			moved = self.deadwake$moveItemStackTo(stack, InventoryMenu.INV_SLOT_START, InventoryMenu.USE_ROW_SLOT_END, false);
		} else if (index >= InventoryMenu.INV_SLOT_START && index < InventoryMenu.USE_ROW_SLOT_END && Backpacks.isBackpack(stack)) {
			int back = backSlot(menu);
			if (back < 0 || menu.slots.get(back).hasItem()) {
				return;
			}
			moved = self.deadwake$moveItemStackTo(stack, back, back + 1, false);
		} else {
			return;
		}
		if (!moved) {
			cir.setReturnValue(ItemStack.EMPTY);
			return;
		}
		if (stack.isEmpty()) {
			slot.setByPlayer(ItemStack.EMPTY, clicked);
		} else {
			slot.setChanged();
		}
		slot.onTake(player, stack);
		cir.setReturnValue(clicked);
	}

	private static int backSlot(InventoryMenu menu) {
		for (int i = menu.slots.size() - 1; i >= 0; i--) {
			if (menu.slots.get(i) instanceof BackSlot) {
				return i;
			}
		}
		return -1;
	}
}
