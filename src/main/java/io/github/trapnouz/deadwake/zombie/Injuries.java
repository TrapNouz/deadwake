package io.github.trapnouz.deadwake.zombie;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/** Body parts a zombie has lost. Saved with the zombie and synced to players so they can see it. */
public record Injuries(boolean headless, boolean noLeftArm, boolean noRightArm) {
	public static final Injuries NONE = new Injuries(false, false, false);

	public static final Codec<Injuries> CODEC = RecordCodecBuilder.create(i -> i.group(
		Codec.BOOL.optionalFieldOf("headless", false).forGetter(Injuries::headless),
		Codec.BOOL.optionalFieldOf("no_left_arm", false).forGetter(Injuries::noLeftArm),
		Codec.BOOL.optionalFieldOf("no_right_arm", false).forGetter(Injuries::noRightArm)
	).apply(i, Injuries::new));

	public static final StreamCodec<RegistryFriendlyByteBuf, Injuries> STREAM_CODEC = StreamCodec.composite(
		ByteBufCodecs.BOOL, Injuries::headless,
		ByteBufCodecs.BOOL, Injuries::noLeftArm,
		ByteBufCodecs.BOOL, Injuries::noRightArm,
		Injuries::new);

	public boolean any() {
		return this.headless || this.noLeftArm || this.noRightArm;
	}
}
