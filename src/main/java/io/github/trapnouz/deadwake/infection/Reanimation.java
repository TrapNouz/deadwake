package io.github.trapnouz.deadwake.infection;

import io.github.trapnouz.deadwake.Deadwake;
import io.github.trapnouz.deadwake.config.DeadwakeConfig;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.gamerules.GameRules;

/** An infected player who dies rises as a zombie wearing their armour and holding their weapon. */
public final class Reanimation {
	private static final EquipmentSlot[] SLOTS = {
		EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET, EquipmentSlot.MAINHAND
	};

	private static final java.util.List<Component> PENDING_MESSAGES = new java.util.ArrayList<>();

	private Reanimation() {
	}

	public static void onServerTickEnd(net.minecraft.server.MinecraftServer server) {
		if (PENDING_MESSAGES.isEmpty()) {
			return;
		}
		for (Component message : PENDING_MESSAGES) {
			server.getPlayerList().broadcastSystemMessage(message, false);
		}
		PENDING_MESSAGES.clear();
	}

	/** Called at the start of ServerPlayer#die, before any items drop. */
	public static void onPlayerDeath(ServerPlayer player) {
		InfectionData data = InfectionManager.get(player);
		if (!data.infected() || !DeadwakeConfig.get().infectedPlayersRise || !(player.level() instanceof ServerLevel level)) {
			return;
		}
		Zombie zombie = EntityTypes.ZOMBIE.create(level, EntitySpawnReason.EVENT);
		if (zombie == null) {
			return;
		}
		zombie.snapTo(player.getX(), player.getY(), player.getZ(), player.getYRot(), 0.0F);
		zombie.setCustomName(player.getName().copy().withStyle(ChatFormatting.DARK_GREEN));
		zombie.setCustomNameVisible(true);
		zombie.setPersistenceRequired();
		zombie.setCanPickUpLoot(true);

		// With keepInventory the player keeps their gear, so the zombie just rises empty-handed.
		if (!level.getGameRules().get(GameRules.KEEP_INVENTORY)) {
			for (EquipmentSlot slot : SLOTS) {
				ItemStack stack = player.getItemBySlot(slot);
				if (!stack.isEmpty()) {
					zombie.setItemSlot(slot, stack.copy());
					zombie.setGuaranteedDrop(slot);
					player.setItemSlot(slot, ItemStack.EMPTY);
				}
			}
		}
		level.addFreshEntity(zombie);
		// Sent at the end of the tick so it follows the death message.
		PENDING_MESSAGES.add(Component.literal(player.getName().getString() + " has turned.").withStyle(ChatFormatting.DARK_GREEN));
		Deadwake.LOGGER.info("{} died infected and rose as a zombie", player.getName().getString());
		InfectionManager.set(player, InfectionData.HEALTHY);
	}
}
