package io.github.trapnouz.deadwake.gun;

import io.github.trapnouz.deadwake.Deadwake;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.util.ExtraCodecs;

/** Item data for guns. Neither replays the "pulled out" animation when it changes. */
public final class GunComponents {
	/** Rounds in the gun (saved with the item). */
	public static final DataComponentType<Integer> AMMO = Registry.register(BuiltInRegistries.DATA_COMPONENT_TYPE, Deadwake.id("gun_ammo"),
		DataComponentType.<Integer>builder().persistent(ExtraCodecs.NON_NEGATIVE_INT).networkSynchronized(ByteBufCodecs.VAR_INT)
			.ignoreSwapAnimation().build());

	/** Where a reload is up to. Present only while reloading; drives the reload animation. Not saved. */
	public static final DataComponentType<Reload> RELOAD = Registry.register(BuiltInRegistries.DATA_COMPONENT_TYPE, Deadwake.id("gun_reload"),
		DataComponentType.<Reload>builder().networkSynchronized(Reload.STREAM_CODEC).ignoreSwapAnimation().build());

	/**
	 * A reload in progress.
	 *
	 * @param phase which clip is playing: {@link #WHOLE}, {@link #START}, {@link #ROUND} or {@link #END}
	 * @param tick  ticks into that clip
	 * @param empty the gun was empty when the reload began (the slide was locked back, a shell has to be pumped in...)
	 * @param serial counts the clips played, so the client can tell one round's loading from the next
	 */
	public record Reload(int phase, int tick, boolean empty, int serial) {
		public static final int WHOLE = 0;
		public static final int START = 1;
		public static final int ROUND = 2;
		public static final int END = 3;

		public static final StreamCodec<RegistryFriendlyByteBuf, Reload> STREAM_CODEC = StreamCodec.composite(
			ByteBufCodecs.VAR_INT, Reload::phase,
			ByteBufCodecs.VAR_INT, Reload::tick,
			ByteBufCodecs.BOOL, Reload::empty,
			ByteBufCodecs.VAR_INT, Reload::serial,
			Reload::new);
	}

	private GunComponents() {
	}

	public static void init() {
		// Loads the class.
	}
}
