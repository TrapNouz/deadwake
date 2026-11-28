package io.github.trapnouz.deadwake.infection;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/**
 * Per-player infection and wound state, saved with the player.
 *
 * @param infected   whether the player carries the zombie infection
 * @param ticks      game ticks since infection (only counted while the player is in survival/adventure)
 * @param bleedTicks remaining ticks of bleeding from a laceration or bite
 * @param shownStage the last stage the player was told about (for one-time messages)
 * @param wound      worst open wound: {@link #NO_WOUND}, {@link #SCRATCH}, {@link #LACERATION} or {@link #BITE}
 * @param woundTicks ticks until that wound closes (while open, disinfectant can still clean it)
 */
public record InfectionData(boolean infected, int ticks, int bleedTicks, int shownStage, int wound, int woundTicks) {
	public static final int NO_WOUND = 0;
	public static final int SCRATCH = 1;
	public static final int LACERATION = 2;
	public static final int BITE = 3;

	public static final InfectionData HEALTHY = new InfectionData(false, 0, 0, 0, NO_WOUND, 0);

	public static final Codec<InfectionData> CODEC = RecordCodecBuilder.create(instance -> instance.group(
		Codec.BOOL.optionalFieldOf("infected", false).forGetter(InfectionData::infected),
		Codec.INT.optionalFieldOf("ticks", 0).forGetter(InfectionData::ticks),
		Codec.INT.optionalFieldOf("bleed_ticks", 0).forGetter(InfectionData::bleedTicks),
		Codec.INT.optionalFieldOf("shown_stage", 0).forGetter(InfectionData::shownStage),
		Codec.INT.optionalFieldOf("wound", NO_WOUND).forGetter(InfectionData::wound),
		Codec.INT.optionalFieldOf("wound_ticks", 0).forGetter(InfectionData::woundTicks)
	).apply(instance, InfectionData::new));

	public InfectionData withInfection(boolean infected, int ticks) {
		return new InfectionData(infected, ticks, this.bleedTicks, infected ? InfectionStage.of(ticks).ordinal() : 0, this.wound, this.woundTicks);
	}

	public InfectionData withBleedTicks(int bleedTicks) {
		return new InfectionData(this.infected, this.ticks, Math.max(0, bleedTicks), this.shownStage, this.wound, this.woundTicks);
	}

	public InfectionData withTicks(int ticks) {
		return new InfectionData(this.infected, ticks, this.bleedTicks, this.shownStage, this.wound, this.woundTicks);
	}

	public InfectionData withShownStage(int shownStage) {
		return new InfectionData(this.infected, this.ticks, this.bleedTicks, shownStage, this.wound, this.woundTicks);
	}

	/** Sets the open wound; a worse wound replaces a lighter one, and any new wound restarts the clock. */
	public InfectionData withWound(int wound, int woundTicks) {
		int ticksLeft = Math.max(0, woundTicks);
		return new InfectionData(this.infected, this.ticks, this.bleedTicks, this.shownStage, ticksLeft == 0 ? NO_WOUND : wound, ticksLeft);
	}

	public InfectionStage stage() {
		return this.infected ? InfectionStage.of(this.ticks) : InfectionStage.HEALTHY;
	}
}
