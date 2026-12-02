package io.github.trapnouz.deadwake.backpack;

import com.mojang.serialization.Codec;
import io.github.trapnouz.deadwake.Deadwake;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.gamerules.GameRules;

/**
 * The backpack you wear. It sits in its own slot on your back (beside the offhand slot in your
 * inventory), shows on your back for everyone to see, and opens with a key (B unless you change it).
 * It's dropped with everything else when you die, unless the world keeps inventories.
 */
public final class Backpacks {
	public static final String KEY_NAME = "key.deadwake.backpack";

	/** The backpack on this player's back (absent when there's none). */
	public static final AttachmentType<ItemStack> BACK = AttachmentRegistry.<ItemStack>builder()
		.persistent(ItemStack.CODEC)
		.copyOnDeath()
		.buildAndRegister(Deadwake.id("back"));

	/** Which backpack everyone sees on this player's back: the tier's index, absent for none. */
	public static final AttachmentType<Integer> WORN_TIER = AttachmentRegistry.<Integer>builder()
		.persistent(Codec.INT)
		.copyOnDeath()
		.syncWith(ByteBufCodecs.VAR_INT, AttachmentSyncPredicate.all())
		.buildAndRegister(Deadwake.id("back_tier"));

	/** The open-backpack key was pressed. */
	public record OpenPayload() implements CustomPacketPayload {
		public static final OpenPayload INSTANCE = new OpenPayload();
		public static final Type<OpenPayload> TYPE = new Type<>(Deadwake.id("open_backpack"));
		public static final StreamCodec<RegistryFriendlyByteBuf, OpenPayload> CODEC = StreamCodec.unit(INSTANCE);

		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	private static final int RECONCILE_TICKS = 20;

	private Backpacks() {
	}

	public static void init() {
		PayloadTypeRegistry.serverboundPlay().register(OpenPayload.TYPE, OpenPayload.CODEC);
		ServerPlayNetworking.registerGlobalReceiver(OpenPayload.TYPE, (payload, context) -> open(context.player()));
		ServerTickEvents.END_SERVER_TICK.register(Backpacks::reconcile);
	}

	public static boolean isBackpack(ItemStack stack) {
		return stack.getItem() instanceof BackpackItem;
	}

	/** The backpack this player wears, or an empty stack. The stack is the one stored: don't change it. */
	public static ItemStack worn(Player player) {
		ItemStack stack = player.getAttached(BACK);
		return stack == null ? ItemStack.EMPTY : stack;
	}

	/** Puts this backpack on the player's back (an empty stack takes it off). */
	public static void setWorn(Player player, ItemStack stack) {
		if (stack.isEmpty()) {
			player.removeAttached(BACK);
		} else {
			player.setAttached(BACK, stack);
		}
		if (!player.level().isClientSide()) {
			showTier(player, stack);
		}
	}

	/** The tier of the backpack this entity is seen wearing, or null for none. */
	public static BackpackTier wornTier(Entity entity) {
		Integer index = entity.getAttached(WORN_TIER);
		return index == null ? null : BackpackTier.byIndex(index);
	}

	private static void showTier(Player player, ItemStack stack) {
		Integer tier = stack.getItem() instanceof BackpackItem backpack ? backpack.tier().ordinal() : null;
		Integer shown = player.getAttached(WORN_TIER);
		if (tier == null) {
			if (shown != null) {
				player.removeAttached(WORN_TIER);
			}
		} else if (!tier.equals(shown)) {
			player.setAttached(WORN_TIER, tier);
		}
	}

	/** Keeps what others see in step with the slot, whichever way it was filled or emptied. */
	private static void reconcile(MinecraftServer server) {
		if (server.getTickCount() % RECONCILE_TICKS != 0) {
			return;
		}
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			showTier(player, worn(player));
		}
	}

	/** Opens the backpack on this player's back. */
	public static void open(ServerPlayer player) {
		ItemStack stack = worn(player);
		if (!(stack.getItem() instanceof BackpackItem backpack) || !player.isAlive() || player.isSpectator()) {
			player.sendOverlayMessage(Component.translatable("message.deadwake.backpack.none"));
			return;
		}
		BackpackTier tier = backpack.tier();
		player.openMenu(new SimpleMenuProvider(
			(id, inventory, p) -> new BackpackMenu(id, inventory, new BackpackMenu.Contents(player, stack, tier), tier), stack.getHoverName()));
		playRustle(player, 1.15F);
	}

	/** On death the backpack falls with the rest of your things, unless the world keeps inventories. */
	public static void dropOnDeath(Player player, ServerLevel level) {
		ItemStack stack = worn(player);
		if (stack.isEmpty() || level.getGameRules().get(GameRules.KEEP_INVENTORY)) {
			return;
		}
		setWorn(player, ItemStack.EMPTY);
		ItemEntity drop = player.createItemStackToDrop(stack, true, false);
		if (drop != null) {
			level.addFreshEntity(drop);
		}
	}

	/** How many of a backpack's slots hold something. */
	public static long used(ItemStack stack) {
		return stack.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY).nonEmptyItemCopyStream().count();
	}

	static void playRustle(ServerPlayer player, float pitch) {
		player.level().playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.ARMOR_EQUIP_LEATHER.value(),
			SoundSource.PLAYERS, 0.8F, pitch);
	}
}
