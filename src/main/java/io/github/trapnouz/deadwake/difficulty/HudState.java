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
 * their area is by noise; how many days until the next horde night (0 on the day), and while one is
 * on, how many are left. The day and the time the client reads from its own clock.
 */
public record HudState(int tier, int limit, float pressure, float alarm, int hordeIn, int hordeLeft) {
	public static final HudState NONE = new HudState(0, 0, 0.0F, 0.0F, -1, -1);

	public static final StreamCodec<RegistryFriendlyByteBuf, HudState> STREAM_CODEC = StreamCodec.composite(
		ByteBufCodecs.VAR_INT, HudState::tier,
		ByteBufCodecs.VAR_INT, HudState::limit,
		ByteBufCodecs.FLOAT, HudState::pressure,
		ByteBufCodecs.FLOAT, HudState::alarm,
		ByteBufCodecs.VAR_INT, s -> s.hordeIn() + 1,
		ByteBufCodecs.VAR_INT, s -> s.hordeLeft() + 1,
		(tier, limit, pressure, alarm, in, horde) -> new HudState(tier, limit, pressure, alarm, in - 1, horde - 1));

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
			int hordeIn = io.github.trapnouz.deadwake.spawn.HordeNight.daysUntil((long) Math.floor(day));
			int hordeLeft = io.github.trapnouz.deadwake.spawn.HordeNight.left(server);
			if (hordeLeft >= 0) {
				// The ones still to come plus the ones still coming at you.
				hordeLeft += io.github.trapnouz.deadwake.spawn.HordeNight.aliveNear(player);
			}
			HudState state = new HudState(tier, limit, pressure, alarm, hordeIn, hordeLeft);
			if (!state.equals(player.getAttached(ATTACHMENT))) {
				player.setAttached(ATTACHMENT, state);
			}
		}
	}
}
