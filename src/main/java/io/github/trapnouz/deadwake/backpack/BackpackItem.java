package io.github.trapnouz.deadwake.backpack;

import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUtils;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.Level;

import java.util.function.Consumer;

/**
 * A survivor's rucksack. It's worn in its own slot on your back (right-click to put it on, or drop it
 * in the slot beside your offhand) and opened with a key, so the room it adds is always with you.
 * Its contents live on the item, so they go wherever it goes: dropped, upgraded or carried in hand.
 */
public class BackpackItem extends Item {
	private final BackpackTier tier;

	public BackpackItem(BackpackTier tier, Properties properties) {
		super(properties);
		this.tier = tier;
	}

	public BackpackTier tier() {
		return this.tier;
	}

	/** Right-click: put it on, swapping with whatever backpack you were wearing. */
	@Override
	public InteractionResult use(Level level, Player player, InteractionHand hand) {
		if (player instanceof ServerPlayer server) {
			ItemStack held = player.getItemInHand(hand);
			ItemStack worn = Backpacks.worn(server);
			Backpacks.setWorn(server, held.copy());
			player.setItemInHand(hand, worn.copy());
			Backpacks.playRustle(server, 1.0F);
		}
		return InteractionResult.SUCCESS;
	}

	@Override
	public boolean canFitInsideContainerItems() {
		// No backpacks in backpacks, shulker boxes or bundles.
		return false;
	}

	/** Burnt or destroyed on the ground: what was inside spills out, as from a shulker box. */
	@Override
	public void onDestroyed(ItemEntity entity) {
		ItemContainerContents contents = entity.getItem().set(DataComponents.CONTAINER, ItemContainerContents.EMPTY);
		if (contents != null) {
			ItemUtils.onContainerDestroyed(entity, contents.nonEmptyItemCopyStream());
		}
	}

	@Override
	@SuppressWarnings("deprecation")
	public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> builder, TooltipFlag flag) {
		ItemContainerContents contents = stack.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY);
		long used = contents.nonEmptyItemCopyStream().count();
		builder.accept(Component.translatable("item.deadwake.backpack.slots", used, this.tier.slots()).withStyle(ChatFormatting.GRAY));
		builder.accept(Component.translatable("item.deadwake.backpack.wear").withStyle(ChatFormatting.DARK_GRAY));
		builder.accept(Component.translatable("item.deadwake.backpack.open", Component.keybind(Backpacks.KEY_NAME))
			.withStyle(ChatFormatting.DARK_GRAY));
	}
}
