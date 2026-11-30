package io.github.trapnouz.deadwake.client.zombie;

import io.github.trapnouz.deadwake.zombie.variant.ZombieKind;
import net.minecraft.client.renderer.entity.state.ZombieRenderState;

/** A crawler, runner or sburg about to be drawn. */
public class KindRenderState extends ZombieRenderState {
	public ZombieKind kind = ZombieKind.WALKER;
	/** Sburg: 0 at rest, rising to 1 as it heaves up a spit, then the spit. */
	public float spit;
	/** Breacher: 0..1 through a smash (fists up until 0.5, then down). */
	public float smash;
	/** How fast it is moving, 0..1 (for the runner's sprint and the crawler's clawing). */
	public float pace;
}
