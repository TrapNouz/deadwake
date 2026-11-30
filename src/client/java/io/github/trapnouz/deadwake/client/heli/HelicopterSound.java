package io.github.trapnouz.deadwake.client.heli;

import io.github.trapnouz.deadwake.registry.ModSounds;
import io.github.trapnouz.deadwake.spawn.Helicopter;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundSource;

/**
 * The rotor's thudding, following the helicopter. Its volume sets how far it carries: about 220
 * blocks, fading with distance.
 */
public class HelicopterSound extends AbstractTickableSoundInstance {
	private static final float RANGE_VOLUME = 14.0F;
	private final Helicopter helicopter;

	public HelicopterSound(Helicopter helicopter) {
		super(ModSounds.HELICOPTER.value(), SoundSource.NEUTRAL, SoundInstance.createUnseededRandom());
		this.helicopter = helicopter;
		this.looping = true;
		this.delay = 0;
		this.volume = RANGE_VOLUME;
		this.x = helicopter.getX();
		this.y = helicopter.getY();
		this.z = helicopter.getZ();
	}

	@Override
	public boolean canStartSilent() {
		return true;
	}

	@Override
	public void tick() {
		if (this.helicopter.isRemoved()) {
			this.stop();
			return;
		}
		this.x = this.helicopter.getX();
		this.y = this.helicopter.getY();
		this.z = this.helicopter.getZ();
	}
}
