package io.github.trapnouz.deadwake.voice;

import io.github.trapnouz.deadwake.Deadwake;
import io.github.trapnouz.deadwake.config.DeadwakeConfig;
import io.github.trapnouz.deadwake.noise.NoiseSystem;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Your voice draws zombies. A player who turns it on has their own computer measure how loud
 * their microphone is; only that number (0 to 1) ever reaches the server, a few times a second
 * while they're making noise. No sound is recorded or sent. Loud enough, and every idle zombie in
 * earshot comes to look: a whisper carries a few blocks, a shout {@code voiceMaxRadius}. Sneaking
 * halves it, like any noise you make.
 */
public final class Voice {
	/** A loudness from 0 (just above the threshold) to 1 (shouting). */
	public record LoudnessPayload(float loudness) implements CustomPacketPayload {
		public static final Type<LoudnessPayload> TYPE = new Type<>(Deadwake.id("voice_loudness"));
		public static final StreamCodec<RegistryFriendlyByteBuf, LoudnessPayload> CODEC = StreamCodec.composite(
			ByteBufCodecs.FLOAT, LoudnessPayload::loudness, LoudnessPayload::new);

		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	/** No more than one reading a quarter second per player is used. */
	private static final int MIN_TICKS_BETWEEN = 5;
	private static final Map<UUID, Long> LAST = new HashMap<>();

	private Voice() {
	}

	public static void init() {
		PayloadTypeRegistry.serverboundPlay().register(LoudnessPayload.TYPE, LoudnessPayload.CODEC);
		ServerPlayNetworking.registerGlobalReceiver(LoudnessPayload.TYPE, (payload, context) -> heard(context.player(), payload.loudness()));
	}

	/** How far a voice this loud carries (blocks). */
	public static double radius(float loudness) {
		DeadwakeConfig config = DeadwakeConfig.get();
		float l = Mth.clamp(Float.isFinite(loudness) ? loudness : 0.0F, 0.0F, 1.0F);
		return Mth.lerp(l * l, config.voiceMinRadius, config.voiceMaxRadius);
	}

	/** A player made a noise this loud. */
	public static void heard(ServerPlayer player, float loudness) {
		DeadwakeConfig config = DeadwakeConfig.get();
		if (!config.voiceAllowed || !player.isAlive() || player.isSpectator()) {
			return;
		}
		long now = player.level().getGameTime();
		Long last = LAST.get(player.getUUID());
		if (last != null && now >= last && now - last < MIN_TICKS_BETWEEN) {
			return;
		}
		LAST.put(player.getUUID(), now);
		NoiseSystem.playerNoise(player, radius(loudness));
	}

	public static void clear() {
		LAST.clear();
	}

	/** How loud a stretch of 16-bit sound is, in decibels below full scale (-90 for silence). */
	public static float decibels(short[] samples) {
		double sum = 0;
		for (short s : samples) {
			sum += (double) s * s;
		}
		double rms = Math.sqrt(sum / Math.max(1, samples.length)) / 32768.0;
		return (float) Math.max(-90.0, 20.0 * Math.log10(Math.max(rms, 1.0E-9)));
	}

	/**
	 * From decibels to a loudness of 0 (just over the threshold) to 1 (shouting), or -1 below the
	 * threshold. The threshold runs from 0 (any sound counts) to 1 (only shouting).
	 */
	public static float loudness(float decibels, double threshold) {
		float floor = (float) (-60.0 + 40.0 * threshold);
		if (decibels < floor) {
			return -1.0F;
		}
		return Math.min(1.0F, (decibels - floor) / Math.max(1.0F, -6.0F - floor));
	}
}
