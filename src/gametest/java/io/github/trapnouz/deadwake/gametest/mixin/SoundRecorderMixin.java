package io.github.trapnouz.deadwake.gametest.mixin;

import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

/**
 * Test runs only: records every Deadwake sound the server plays, with how long the player had been
 * using their item at that moment, so tests can check each sound lands on its animation beat.
 */
@Mixin(ServerLevel.class)
public abstract class SoundRecorderMixin {
	@Inject(method = "playSeededSound(Lnet/minecraft/world/entity/Entity;DDDLnet/minecraft/core/Holder;Lnet/minecraft/sounds/SoundSource;FFJ)V",
		at = @At("HEAD"))
	private void deadwake$record(@Nullable Entity except, double x, double y, double z, Holder<SoundEvent> sound, SoundSource source, float volume,
		float pitch, long seed, CallbackInfo ci) {
		String id = sound.value().location().toString();
		if (!id.startsWith("deadwake:")) {
			return;
		}
		List<ServerPlayer> players = ((ServerLevel) (Object) this).players();
		int useTicks = players.isEmpty() ? -1 : players.getFirst().getTicksUsingItem();
		io.github.trapnouz.deadwake.gametest.SoundLog.PLAYED.add(new io.github.trapnouz.deadwake.gametest.SoundLog.Played(id, useTicks));
	}
}
