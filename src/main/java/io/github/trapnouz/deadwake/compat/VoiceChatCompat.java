package io.github.trapnouz.deadwake.compat;

import de.maxhenkel.voicechat.api.VoicechatConnection;
import de.maxhenkel.voicechat.api.VoicechatPlugin;
import de.maxhenkel.voicechat.api.events.EventRegistration;
import de.maxhenkel.voicechat.api.events.MicrophonePacketEvent;
import de.maxhenkel.voicechat.api.opus.OpusDecoder;
import io.github.trapnouz.deadwake.Deadwake;
import io.github.trapnouz.deadwake.config.DeadwakeConfig;
import io.github.trapnouz.deadwake.voice.Voice;
import net.minecraft.server.level.ServerPlayer;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Simple Voice Chat: when it is installed, what you say over voice chat is what the dead hear. The
 * server decodes each player's voice packets only to measure how loud they are, and draws zombies
 * by that loudness as Deadwake's own microphone would (which then stands aside, so the microphone
 * isn't opened twice). Loaded by Simple Voice Chat itself; nothing here runs without it.
 */
public class VoiceChatCompat implements VoicechatPlugin {
	private final Map<UUID, OpusDecoder> decoders = new ConcurrentHashMap<>();

	@Override
	public String getPluginId() {
		return Deadwake.MOD_ID;
	}

	@Override
	public void registerEvents(EventRegistration registration) {
		registration.registerEvent(MicrophonePacketEvent.class, this::onMicrophone);
		Deadwake.LOGGER.info("Simple Voice Chat found: zombies hear what players say over voice chat");
	}

	private void onMicrophone(MicrophonePacketEvent event) {
		DeadwakeConfig config = DeadwakeConfig.get();
		if (!config.voiceAllowed || !config.voiceChatDrawsZombies) {
			return;
		}
		VoicechatConnection connection = event.getSenderConnection();
		if (connection == null || !(connection.getPlayer().getPlayer() instanceof ServerPlayer player)) {
			return;
		}
		byte[] opus = event.getPacket().getOpusEncodedData();
		if (opus == null || opus.length == 0) {
			// End of a sentence: start fresh next time.
			OpusDecoder old = this.decoders.remove(player.getUUID());
			if (old != null) {
				old.close();
			}
			return;
		}
		short[] pcm = this.decoders.computeIfAbsent(player.getUUID(), id -> event.getVoicechat().createDecoder()).decode(opus);
		float loudness = Voice.loudness(Voice.decibels(pcm), config.voiceThreshold);
		if (loudness >= 0.0F) {
			// Voice packets arrive on Voice Chat's own thread: draw the zombies on the server's.
			player.level().getServer().execute(() -> Voice.heard(player, loudness));
		}
	}
}
