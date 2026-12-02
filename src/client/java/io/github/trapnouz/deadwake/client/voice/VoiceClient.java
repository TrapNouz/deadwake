package io.github.trapnouz.deadwake.client.voice;

import io.github.trapnouz.deadwake.Deadwake;
import io.github.trapnouz.deadwake.config.DeadwakeConfig;
import io.github.trapnouz.deadwake.voice.Voice;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.ChatFormatting;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

/**
 * Turns the microphone on and off with the setting, sends the loudness while you're making noise,
 * and shows a small level meter by the day panel.
 */
public final class VoiceClient {
	/** Test hook: when 0 or more, used instead of the microphone's loudness. */
	public static float testLoudness = -1;
	private static int sinceSent;
	private static boolean warned;
	private static float shown;

	private VoiceClient() {
	}

	public static void init() {
		ClientTickEvents.END_CLIENT_TICK.register(VoiceClient::tick);
		// Its own layer on top, not tied to a vanilla element: HUD mods that hide or redraw vanilla parts (the effects, the hotbar) don't take it with them.
		HudElementRegistry.addLast(Deadwake.id("voice_meter"), VoiceClient::render);
	}

	private static final boolean VOICE_CHAT = net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("voicechat");

	private static void tick(Minecraft mc) {
		DeadwakeConfig config = DeadwakeConfig.get();
		// With Simple Voice Chat installed, the server hears voices through it: the microphone stays its alone.
		boolean wanted = config.voiceDrawsZombies && mc.player != null && !VOICE_CHAT;
		if (wanted && !Microphone.running() && testLoudness < 0) {
			if (!Microphone.start()) {
				// No microphone: turn it off and say why, once.
				config.voiceDrawsZombies = false;
				DeadwakeConfig.save();
				if (mc.player != null && !warned) {
					warned = true;
					mc.player.sendSystemMessage(Component.translatable("message.deadwake.voice_unavailable", Microphone.problem())
						.withStyle(ChatFormatting.GRAY));
				}
				return;
			}
			if (mc.player != null) {
				mc.player.sendSystemMessage(Component.translatable("message.deadwake.voice_on").withStyle(ChatFormatting.GRAY));
			}
		} else if (!wanted && Microphone.running()) {
			Microphone.stop();
		}
		float loudness = current(config);
		shown = Math.max(loudness, shown - 0.08F);
		sinceSent++;
		if (wanted && loudness >= 0 && sinceSent >= 5 && ClientPlayNetworking.canSend(Voice.LoudnessPayload.TYPE)) {
			ClientPlayNetworking.send(new Voice.LoudnessPayload(loudness));
			sinceSent = 0;
		}
	}

	/** How loud you are right now, 0 to 1, or -1 when it's under the threshold (or off). */
	public static float current(DeadwakeConfig config) {
		if (testLoudness >= 0) {
			return testLoudness;
		}
		if (!Microphone.running()) {
			return -1;
		}
		return Microphone.loudness(Microphone.level(), config.voiceThreshold);
	}

	/** A small microphone and a level bar under the day panel: grey when quiet, then green, amber, red. */
	private static void render(GuiGraphicsExtractor g, DeltaTracker delta) {
		Minecraft mc = Minecraft.getInstance();
		if (!DeadwakeConfig.get().voiceDrawsZombies || mc.gui.hud.isHidden() || (!Microphone.running() && testLoudness < 0)) {
			return;
		}
		// A little steel plate under the day panel.
		int x = io.github.trapnouz.deadwake.client.DayHud.X;
		int y = io.github.trapnouz.deadwake.client.DayHud.Y + io.github.trapnouz.deadwake.client.DayHud.H + 5;
		io.github.trapnouz.deadwake.client.HudArt.plate(g, x, y, 60, 13);
		// The microphone: a capsule on a stand.
		g.fill(x + 6, y + 3, x + 9, y + 8, 0xFFE8DCC6);
		g.fill(x + 5, y + 7, x + 10, y + 8, 0xFFE8DCC6);
		g.fill(x + 7, y + 8, x + 8, y + 10, 0xFFE8DCC6);
		float level = Math.max(0, shown);
		int w = (int) (40 * level);
		int color = shown < 0 ? 0xFF606870 : level < 0.4F ? 0xFF6CC04A : level < 0.75F ? 0xFFE0B040 : 0xFFE04838;
		g.fill(x + 13, y + 5, x + 53, y + 8, 0xFF120E0C);
		if (shown >= 0) {
			g.fill(x + 13, y + 5, x + 13 + Math.max(1, w), y + 8, color);
		}
	}
}
