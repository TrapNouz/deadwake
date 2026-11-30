package io.github.trapnouz.deadwake.mixin;

import io.github.trapnouz.deadwake.noise.Gunfire;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Listens to every sound the server plays, to hear gunshots from any mod. */
@Mixin(ServerLevel.class)
public abstract class ServerLevelSoundMixin {
	@Inject(method = "playSeededSound(Lnet/minecraft/world/entity/Entity;DDDLnet/minecraft/core/Holder;Lnet/minecraft/sounds/SoundSource;FFJ)V",
		at = @At("HEAD"))
	private void deadwake$hearAt(@Nullable Entity except, double x, double y, double z, Holder<SoundEvent> sound, SoundSource source, float volume,
		float pitch, long seed, CallbackInfo ci) {
		Gunfire.onSound((ServerLevel) (Object) this, except, null, x, y, z, sound.value().location());
	}

	@Inject(method = "playSeededSound(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/entity/Entity;Lnet/minecraft/core/Holder;Lnet/minecraft/sounds/SoundSource;FFJ)V",
		at = @At("HEAD"))
	private void deadwake$hearFrom(@Nullable Entity except, Entity from, Holder<SoundEvent> sound, SoundSource source, float volume, float pitch,
		long seed, CallbackInfo ci) {
		Gunfire.onSound((ServerLevel) (Object) this, except, from, from.getX(), from.getY(), from.getZ(), sound.value().location());
	}
}
