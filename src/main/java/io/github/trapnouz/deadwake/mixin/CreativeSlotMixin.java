package io.github.trapnouz.deadwake.mixin;

import io.github.trapnouz.deadwake.backpack.BackSlot;
import net.minecraft.network.protocol.game.ServerboundSetCreativeModeSlotPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Lets the creative inventory fill and empty the back slot (vanilla only accepts its own slots). */
@Mixin(ServerGamePacketListenerImpl.class)
public abstract class CreativeSlotMixin {
	@Shadow
	public ServerPlayer player;

	@ModifyVariable(method = "handleSetCreativeModeSlot", at = @At("STORE"), ordinal = 1)
	private boolean deadwake$allowBackSlot(boolean valid, ServerboundSetCreativeModeSlotPacket packet) {
		if (valid) {
			return true;
		}
		int slot = packet.slotNum();
		return slot >= 0 && slot < this.player.inventoryMenu.slots.size() && this.player.inventoryMenu.slots.get(slot) instanceof BackSlot back
			&& (packet.itemStack().isEmpty() || back.mayPlace(packet.itemStack()));
	}
}
