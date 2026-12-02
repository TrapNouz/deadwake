package io.github.trapnouz.deadwake.backpack;

import io.github.trapnouz.deadwake.Deadwake;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.ContainerUser;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/** The slot on your back in the player inventory, beside the offhand slot. Only backpacks go in it. */
public class BackSlot extends Slot {
	/** Where it sits in the player's inventory screen. */
	public static final int X = 77;
	public static final int Y = 44;
	public static final Identifier EMPTY_ICON = Deadwake.id("container/slot/backpack");

	private final Player owner;

	public BackSlot(Player owner) {
		super(new Back(owner), 0, X, Y);
		this.owner = owner;
	}

	@Override
	public boolean mayPlace(ItemStack stack) {
		return Backpacks.isBackpack(stack);
	}

	@Override
	public int getMaxStackSize() {
		return 1;
	}

	@Override
	public void setByPlayer(ItemStack stack, ItemStack previous) {
		super.setByPlayer(stack, previous);
		if (this.owner instanceof ServerPlayer server && !ItemStack.matches(stack, previous)) {
			Backpacks.playRustle(server, 1.0F);
		}
	}

	@Override
	public Identifier getNoItemIcon() {
		return EMPTY_ICON;
	}

	/** The one-slot container behind it: the player's back. */
	static class Back implements Container {
		private final Player player;

		Back(Player player) {
			this.player = player;
		}

		@Override
		public int getContainerSize() {
			return 1;
		}

		@Override
		public boolean isEmpty() {
			return Backpacks.worn(this.player).isEmpty();
		}

		@Override
		public ItemStack getItem(int slot) {
			return slot == 0 ? Backpacks.worn(this.player) : ItemStack.EMPTY;
		}

		@Override
		public ItemStack removeItem(int slot, int count) {
			if (slot != 0 || count <= 0) {
				return ItemStack.EMPTY;
			}
			ItemStack stack = Backpacks.worn(this.player);
			Backpacks.setWorn(this.player, ItemStack.EMPTY);
			return stack;
		}

		@Override
		public ItemStack removeItemNoUpdate(int slot) {
			return this.removeItem(slot, 1);
		}

		@Override
		public void setItem(int slot, ItemStack stack) {
			if (slot == 0) {
				Backpacks.setWorn(this.player, stack);
			}
		}

		@Override
		public int getMaxStackSize() {
			return 1;
		}

		@Override
		public void setChanged() {
		}

		@Override
		public boolean stillValid(Player player) {
			return true;
		}

		@Override
		public void startOpen(ContainerUser user) {
		}

		@Override
		public void stopOpen(ContainerUser user) {
		}

		@Override
		public void clearContent() {
			Backpacks.setWorn(this.player, ItemStack.EMPTY);
		}
	}
}
