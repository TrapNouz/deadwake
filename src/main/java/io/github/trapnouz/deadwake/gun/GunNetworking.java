package io.github.trapnouz.deadwake.gun;

import io.github.trapnouz.deadwake.Deadwake;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Client to server: "I pulled the trigger" (with where I was looking) and "reload". */
public final class GunNetworking {
	public record FirePayload(float yRot, float xRot) implements CustomPacketPayload {
		public static final Type<FirePayload> TYPE = new Type<>(Deadwake.id("fire"));
		public static final StreamCodec<RegistryFriendlyByteBuf, FirePayload> CODEC = StreamCodec.composite(
			ByteBufCodecs.FLOAT, FirePayload::yRot, ByteBufCodecs.FLOAT, FirePayload::xRot, FirePayload::new);

		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	public record ReloadPayload() implements CustomPacketPayload {
		public static final ReloadPayload INSTANCE = new ReloadPayload();
		public static final Type<ReloadPayload> TYPE = new Type<>(Deadwake.id("reload"));
		public static final StreamCodec<RegistryFriendlyByteBuf, ReloadPayload> CODEC = StreamCodec.unit(INSTANCE);

		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	private GunNetworking() {
	}

	public static void init() {
		PayloadTypeRegistry.serverboundPlay().register(FirePayload.TYPE, FirePayload.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(ReloadPayload.TYPE, ReloadPayload.CODEC);
		ServerPlayNetworking.registerGlobalReceiver(FirePayload.TYPE, (payload, context) -> GunLogic.fire(context.player(), payload.yRot(), payload.xRot()));
		ServerPlayNetworking.registerGlobalReceiver(ReloadPayload.TYPE, (payload, context) -> GunLogic.startReload(context.player()));
	}
}
