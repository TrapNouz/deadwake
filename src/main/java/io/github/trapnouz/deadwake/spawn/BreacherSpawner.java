package io.github.trapnouz.deadwake.spawn;

import io.github.trapnouz.deadwake.Deadwake;
import io.github.trapnouz.deadwake.config.DeadwakeConfig;
import io.github.trapnouz.deadwake.difficulty.DayTracker;
import io.github.trapnouz.deadwake.registry.ModEntities;
import io.github.trapnouz.deadwake.registry.ModSounds;
import io.github.trapnouz.deadwake.zombie.variant.BreacherZombie;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.List;

/**
 * Breachers turn up rarely, at night, from day 20: a small chance every 10 seconds near each
 * player (growing with the days), never two near the same player. You hear one before you see it.
 */
public final class BreacherSpawner {
	private static final int CHECK = 200;

	private BreacherSpawner() {
	}

	public static void onLevelTick(ServerLevel level) {
		DeadwakeConfig config = DeadwakeConfig.get();
		if (level.dimension() != Level.OVERWORLD || level.getGameTime() % CHECK != 150 || level.getDifficulty() == Difficulty.PEACEFUL
			|| !level.getGameRules().get(GameRules.SPAWN_MOBS)) {
			return;
		}
		long day = DayTracker.getDay(level.getServer());
		if (day < config.breacher.startDay || config.realistic || DayTracker.nightStrength(level.getServer()) < 0.9) {
			return;
		}
		double chance = config.breacher.chanceOn(day);
		for (ServerPlayer player : List.copyOf(level.players())) {
			if (!player.isSpectator() && !player.isCreative() && level.getRandom().nextDouble() < chance) {
				spawnNear(level, player, false);
			}
		}
	}

	/** Spawns a breacher 40-60 blocks from the player, unless one is already about. */
	public static @Nullable BreacherZombie spawnNear(ServerLevel level, ServerPlayer player, boolean hunting) {
		if (!level.getEntitiesOfClass(BreacherZombie.class, player.getBoundingBox().inflate(160)).isEmpty()) {
			return null;
		}
		BlockPos at = ZombieSpawner.findSpawnPos(level, player, 40, 60, true);
		if (at == null) {
			return null;
		}
		BreacherZombie breacher = ModEntities.BREACHER.spawn(level, at, EntitySpawnReason.EVENT);
		if (breacher == null) {
			return null;
		}
		if (hunting) {
			breacher.setTarget(player);
		}
		// A distant roar from its direction.
		Vec3 dir = Vec3.atCenterOf(at).subtract(player.position()).multiply(1, 0, 1).normalize();
		Vec3 sound = player.getEyePosition().add(dir.scale(14));
		player.connection.send(new ClientboundSoundPacket(ModSounds.BREACHER_ROAR, SoundSource.HOSTILE, sound.x, sound.y, sound.z, 1.0F, 0.7F,
			player.getRandom().nextLong()));
		player.sendOverlayMessage(Component.literal("Something huge is moving out there, to the " + WanderingHordes.compass(dir) + "...")
			.withStyle(ChatFormatting.DARK_RED));
		Deadwake.LOGGER.info("A breacher appeared near {}", player.getName().getString());
		return breacher;
	}
}
