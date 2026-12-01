package io.github.trapnouz.deadwake.zombie.variant;

import io.github.trapnouz.deadwake.config.DeadwakeConfig;
import net.minecraft.world.entity.Entity;

/**
 * The kinds of infected. Walkers are vanilla zombies (and husks); the others are Deadwake's own,
 * each with stats relative to the day's walkers.
 */
public enum ZombieKind {
	WALKER,
	/** Lost its legs: drags itself along the ground on its arms, low and quick, and grabs ankles. */
	CRAWLER,
	/** Recently turned: sprints, lunges at you, but goes down more easily. */
	RUNNER,
	/** A huge bloated corpse: slow, very hard to kill, and spits burning molten bile. */
	SBURG,
	/** A rare giant of the late days: smashes through walls to get at you. */
	BREACHER,
	/** Taken over by a fungus, its head split into shelf-fungus plates: blind, hunts by sound, bursts into spores. */
	ROTCAP;

	public static ZombieKind of(Entity entity) {
		return entity instanceof DeadwakeZombie special ? special.kind() : WALKER;
	}

	public DeadwakeConfig.Variant settings() {
		DeadwakeConfig config = DeadwakeConfig.get();
		return switch (this) {
			case CRAWLER -> config.crawler;
			case RUNNER -> config.runner;
			case SBURG -> config.sburg;
			case BREACHER -> config.breacher;
			case ROTCAP -> config.rotcap;
			case WALKER -> null;
		};
	}

	/** How much faster it really moves than a walker (blocks per second, not the speed stat). */
	public double realSpeed() {
		return this == WALKER ? 1.0 : this.settings().speed;
	}

	public double health() {
		return this == WALKER ? 1.0 : this.settings().health;
	}

	public double damage() {
		return this == WALKER ? 1.0 : this.settings().damage;
	}
}
