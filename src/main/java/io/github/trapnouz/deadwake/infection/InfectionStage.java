package io.github.trapnouz.deadwake.infection;

import io.github.trapnouz.deadwake.config.DeadwakeConfig;

public enum InfectionStage {
	/** Not infected. */
	HEALTHY,
	/** Infected, no symptoms yet. Disinfectant still works. */
	INCUBATING,
	/** Fever: hunger, occasional nausea. Antibiotics cure it. */
	FEVER,
	/** Weakness and slowness. Antibiotics only push it back to fever. */
	SICKNESS,
	/** Heavy debuffs, health drain, vision fading. Only the serum helps. */
	TERMINAL;

	/** Stage for an infection that is {@code ticks} old (never HEALTHY). */
	public static InfectionStage of(int ticks) {
		DeadwakeConfig config = DeadwakeConfig.get();
		if (ticks < config.infectionFeverStartTicks) {
			return INCUBATING;
		} else if (ticks < config.infectionSicknessStartTicks) {
			return FEVER;
		} else if (ticks < config.infectionTerminalStartTicks) {
			return SICKNESS;
		}
		return TERMINAL;
	}
}
