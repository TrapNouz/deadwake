package io.github.trapnouz.deadwake.client;

import io.github.trapnouz.deadwake.Deadwake;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.Hud;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffectUtil;

import java.util.ArrayList;
import java.util.List;

/**
 * A small panel on the left of the screen listing your wounds and infection: what you have, a
 * countdown (until the wound closes, the bleeding stops, or the infection gets worse) and what to
 * do about it.
 */
public final class ConditionHud {
	private static final int ROW_HEIGHT = 24;
	private static final int PAD = 4;

	private ConditionHud() {
	}

	public static void init() {
		// Its own layer on top, not tied to a vanilla element: HUD mods that hide or redraw vanilla parts (the effects, the hotbar) don't take it with them.
		HudElementRegistry.addLast(Deadwake.id("condition"), ConditionHud::extract);
	}

	private static void extract(GuiGraphicsExtractor graphics, DeltaTracker delta) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || mc.gui.hud.isHidden()) {
			return;
		}
		List<MobEffectInstance> rows = new ArrayList<>();
		for (var effect : Condition.EFFECTS) {
			MobEffectInstance instance = mc.player.getEffect(effect);
			if (instance != null) {
				rows.add(instance);
			}
		}
		if (rows.isEmpty()) {
			return;
		}
		Font font = mc.font;
		float tickrate = mc.level != null ? mc.level.tickRateManager().tickrate() : 20.0F;
		List<Component[]> lines = new ArrayList<>();
		int width = 0;
		for (MobEffectInstance instance : rows) {
			Component title = Condition.title(instance);
			Component timer = Condition.timerLabel(instance).copy().append(" ").append(MobEffectUtil.formatDuration(instance, 1.0F, tickrate));
			Component hint = Condition.hint(instance);
			lines.add(new Component[] {title, timer, hint});
			width = Math.max(width, Math.max(font.width(title) + 6 + font.width(timer), font.width(hint)));
		}
		int panelW = 22 + width + PAD * 2;
		int panelH = rows.size() * ROW_HEIGHT + PAD * 2 - 2;
		int x = 4;
		int y = graphics.guiHeight() / 2 - panelH / 2 - 10;

		// A battered steel plate taped to the side of your view, with a smear of blood down its edge.
		HudArt.plate(graphics, x, y, panelW, panelH);
		graphics.fill(x + 2, y + 6, x + 4, y + panelH - 6, 0xC0681010);
		HudArt.tape(graphics, x + panelW - 6, y + 1, 28);

		for (int i = 0; i < rows.size(); i++) {
			MobEffectInstance instance = rows.get(i);
			Component[] text = lines.get(i);
			int rowY = y + PAD + i * ROW_HEIGHT;
			graphics.blitSprite(RenderPipelines.GUI_TEXTURED, Hud.getMobEffectSprite(instance.getEffect()), x + PAD + 1, rowY + 1, 18, 18);
			int tx = x + PAD + 22;
			graphics.text(font, text[0], tx, rowY + 1, -1, true);
			// Flash the timer when it's nearly out.
			boolean urgent = instance.getDuration() < 20 * 60 && instance.getEffect().equals(io.github.trapnouz.deadwake.registry.ModEffects.INFECTED);
			int timerColor = urgent && (mc.player.tickCount / 10) % 2 == 0 ? 0xFFFF4040 : 0xFFD8C8B8;
			graphics.text(font, text[1], tx + font.width(text[0]) + 6, rowY + 1, timerColor, true);
			graphics.text(font, text[2], tx, rowY + 11, 0xFFA09890, false);
		}
	}
}
