package io.github.trapnouz.deadwake.client.mixin;

import io.github.trapnouz.deadwake.client.Condition;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.EffectsInInventory;
import net.minecraft.network.chat.Component;
import net.minecraft.world.effect.MobEffectInstance;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;
import java.util.Optional;

/** Hovering a wound or infection effect in the inventory explains it and how to treat it. */
@Mixin(EffectsInInventory.class)
public abstract class EffectsInInventoryMixin {
	@Inject(method = "extractText", at = @At("TAIL"))
	private void deadwake$explain(GuiGraphicsExtractor graphics, Component effectText, Component duration, Font font, int x0, int y0,
		int textureWidth, int yStep, int mouseX, int mouseY, CallbackInfo ci) {
		if (mouseX < x0 || mouseX > x0 + textureWidth || mouseY < y0 || mouseY > y0 + yStep) {
			return;
		}
		var player = Minecraft.getInstance().player;
		if (player == null) {
			return;
		}
		for (var effect : Condition.EFFECTS) {
			MobEffectInstance instance = player.getEffect(effect);
			if (instance != null && effectText.getString().startsWith(effect.value().getDisplayName().getString())) {
				graphics.setTooltipForNextFrame(font, List.of(Condition.title(instance), duration, Condition.description(instance), Condition.hint(instance)),
					Optional.empty(), mouseX, mouseY);
				return;
			}
		}
	}
}
