package io.github.trapnouz.deadwake.backpack;

import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;

/**
 * An open backpack. It's laid out as a chest of the backpack's size, so players see the familiar
 * chest screen; only the server knows it's a backpack, which keeps backpacks (and anything else that
 * can't go in a container item) out of it.
 */
public class BackpackMenu extends ChestMenu {
	public BackpackMenu(int containerId, Inventory inventory, Contents contents, BackpackTier tier) {
		super(type(tier.rows()), containerId, inventory, contents, tier.rows());
	}

	static MenuType<ChestMenu> type(int rows) {
		return switch (rows) {
			case 1 -> MenuType.GENERIC_9x1;
			case 2 -> MenuType.GENERIC_9x2;
			case 3 -> MenuType.GENERIC_9x3;
			case 4 -> MenuType.GENERIC_9x4;
			case 5 -> MenuType.GENERIC_9x5;
			default -> MenuType.GENERIC_9x6;
		};
	}

	@Override
	protected Slot addSlot(Slot slot) {
		// Called by the chest constructor for every slot; the backpack's own get the stricter slot.
		if (slot.container instanceof Contents) {
			return super.addSlot(new Slot(slot.container, slot.getContainerSlot(), slot.x, slot.y) {
				@Override
				public boolean mayPlace(ItemStack stack) {
					return stack.getItem().canFitInsideContainerItems();
				}
			});
		}
		return super.addSlot(slot);
	}

	/**
	 * The open backpack's slots. Every change is written straight back onto the backpack item, so
	 * nothing can be lost however the screen closes.
	 */
	public static class Contents extends SimpleContainer {
		private final ServerPlayer player;
		private final ItemStack backpack;

		public Contents(ServerPlayer player, ItemStack backpack, BackpackTier tier) {
			super(tier.slots());
			this.player = player;
			this.backpack = backpack;
			backpack.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY).copyInto(this.getItems());
		}

		@Override
		public void setChanged() {
			super.setChanged();
			this.backpack.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(this.getItems()));
		}

		/** Open only while it's still the backpack on their back. */
		@Override
		public boolean stillValid(Player player) {
			return player == this.player && player.isAlive() && Backpacks.worn(this.player) == this.backpack;
		}

		@Override
		public void stopOpen(net.minecraft.world.entity.ContainerUser user) {
			super.stopOpen(user);
			this.setChanged();
			Backpacks.playRustle(this.player, 0.9F);
		}
	}
}
