package io.github.trapnouz.deadwake.difficulty;

import io.github.trapnouz.deadwake.Deadwake;
import io.github.trapnouz.deadwake.noise.NoiseSystem;
import io.github.trapnouz.deadwake.spawn.ZombieSpawner;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/**
 * What a player's day HUD needs from the server: the tier, how many zombies may be around them now
 * and what share that is of tonight's full amount (which the threat meter shows), and how stirred up
 * their area is by noise. The day and the time the client reads from its own clock.
 */
public record HudState(int tier, int limit, float pressure, float alarm) {
	public static final HudState NONE = new HudState(0, 0, 0.0F, 0.0F);

	public static final StreamCodec<RegistryFriendlyByteBuf, HudState> STREAM_CODEC = StreamCodec.composite(
		ByteBufCodecs.VAR_INT, HudState::tier,
		ByteBufCodecs.VAR_INT, HudState::limit,
		ByteBufCodecs.FLOAT, HudState::pressure,
		ByteBufCodecs.FLOAT, HudState::alarm,
		HudState::new);

	/** Sent only to the player it belongs to; not saved. */
	public static final AttachmentType<HudState> ATTACHMENT = AttachmentRegistry.<HudState>builder()
		.syncWith(STREAM_CODEC, AttachmentSyncPredicate.targetOnly())
		.buildAndRegister(Deadwake.id("hud"));

	public static void init() {
		// Loads the attachment type.
	}

	/** Once a second, brings each player's HUD up to date (only sending when something changed). */
	public static void onServerTick(MinecraftServer server) {
		if (server.getTickCount() % 20 != 5) {
			return;
		}
		long clock = server.overworld().getOverworldClockTime();
		double day = Threat.exactDay(clock);
		double nightLimit = Math.max(1.0, Threat.nightLimit(day));
		int tier = DayTracker.getTierIndex((long) Math.floor(day));
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			int limit = ZombieSpawner.limitFor(player);
			float pressure = Math.round(limit / nightLimit * 100) / 100.0F;
			float alarm = Math.round(NoiseSystem.alarm(player) * 50) / 50.0F;
			HudState state = new HudState(tier, limit, pressure, alarm);
			if (!state.equals(player.getAttached(ATTACHMENT))) {
				player.setAttached(ATTACHMENT, state);
			}
		}
	}
}
