package io.github.trapnouz.deadwake.client;

import io.github.trapnouz.deadwake.Deadwake;
import io.github.trapnouz.deadwake.config.DeadwakeConfig;
import io.github.trapnouz.deadwake.registry.ModEffects;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;
import net.minecraft.world.effect.MobEffectInstance;

/**
 * Blood creeping in from the edges of the screen when you're badly hurt, beating with your pulse
 * (and a flash when you're hit), and a sickly green when the infection has its hold on you. Drawn
 * under the hotbar, like vanilla's own overlays.
 */
public final class VignetteHud {
	/** Below this share of your health the blood starts to show. */
	private static final float HURT = 0.4F;
	private static final int BLOOD = 0x8A0C0A;
	private static final int INFECTION = 0x4E7A1E;
	/** How strong the green is at each stage from fever (the infected effect's amplifier). */
	private static final float[] INFECTION_ALPHA = {0.06F, 0.18F, 0.32F, 0.46F};

	private VignetteHud() {
	}

	public static void init() {
		HudElementRegistry.attachElementAfter(VanillaHudElements.MISC_OVERLAYS, Deadwake.id("vignette"), VignetteHud::extract);
	}

	private static void extract(GuiGraphicsExtractor g, DeltaTracker delta) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || mc.gui.hud.isHidden() || !DeadwakeConfig.get().bloodVignette || mc.player.isSpectator()
			|| mc.player.isCreative() || !mc.player.isAlive()) {
			return;
		}
		float seconds = Util.getMillis() / 1000.0F;
		MobEffectInstance infected = mc.player.getEffect(ModEffects.INFECTED);
		if (infected != null) {
			float alpha = INFECTION_ALPHA[Mth.clamp(infected.getAmplifier(), 0, INFECTION_ALPHA.length - 1)];
			draw(g, alpha * (0.85F + 0.15F * Mth.sin(seconds * 1.3F)), INFECTION);
		}
		float health = mc.player.getHealth() / Math.max(1.0F, mc.player.getMaxHealth());
		float hurt = Mth.clamp((HURT - health) / HURT, 0.0F, 1.0F);
		float flash = mc.player.hurtTime > 0 ? mc.player.hurtTime / 10.0F * 0.35F : 0.0F;
		if (hurt > 0 || flash > 0) {
			// A heartbeat: a quick double thump, faster the closer you are to dying.
			float beat = (seconds * (1.1F + hurt * 0.9F)) % 1.0F;
			float thump = Math.max(Mth.clamp(1.0F - beat * 7.0F, 0, 1), Mth.clamp(1.0F - Math.abs(beat - 0.22F) * 9.0F, 0, 1) * 0.7F);
			draw(g, Mth.clamp(hurt * (0.55F + 0.3F * thump) + flash, 0.0F, 0.95F), BLOOD);
		}
	}

	private static void draw(GuiGraphicsExtractor g, float alpha, int rgb) {
		int a = Mth.clamp((int) (alpha * 255), 0, 255);
		if (a < 4) {
			return;
		}
		g.blit(RenderPipelines.GUI_TEXTURED, HudArt.VIGNETTE, 0, 0, 0, 0, g.guiWidth(), g.guiHeight(), 480, 270, 480, 270, a << 24 | rgb);
	}
}
