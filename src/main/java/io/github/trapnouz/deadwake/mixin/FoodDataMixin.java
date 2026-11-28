package io.github.trapnouz.deadwake.mixin;

import io.github.trapnouz.deadwake.infection.InfectionManager;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.food.FoodData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(FoodData.class)
public abstract class FoodDataMixin {
	/** No natural regeneration while bleeding or once the infection reaches the sickness stage. */
	@ModifyVariable(method = "tick", at = @At("STORE"), ordinal = 0)
	private boolean deadwake$blockNaturalRegen(boolean naturalRegen, ServerPlayer player) {
		return naturalRegen && !InfectionManager.blocksNaturalRegen(player);
	}
}
