package io.github.trapnouz.deadwake.client.gun;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.SingleQuadParticle;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.util.RandomSource;

/**
 * A spent casing: flies out of the ejection port, falls, bounces once and lies on the ground for
 * a few seconds before disappearing.
 */
public class CasingParticle extends SingleQuadParticle {
	private boolean bounced;

	protected CasingParticle(ClientLevel level, double x, double y, double z, double xa, double ya, double za, SpriteSet sprites, float size) {
		super(level, x, y, z, xa, ya, za, sprites.first());
		this.xd = xa;
		this.yd = ya;
		this.zd = za;
		this.gravity = 1.0F;
		this.friction = 0.97F;
		this.hasPhysics = true;
		this.quadSize = size;
		this.lifetime = 100 + this.random.nextInt(40);
		this.rCol = this.gCol = this.bCol = 1.0F;
	}

	@Override
	public void tick() {
		double fallSpeed = this.yd;
		super.tick();
		// A single small bounce when it first hits the ground.
		if (this.onGround && !this.bounced && fallSpeed < -0.08) {
			this.bounced = true;
			this.yd = -fallSpeed * 0.35;
			this.xd *= 0.5;
			this.zd *= 0.5;
		}
		if (this.lifetime - this.age < 15) {
			this.quadSize *= 0.9F;
		}
	}

	@Override
	protected Layer getLayer() {
		return Layer.OPAQUE;
	}

	public static class Provider implements ParticleProvider<SimpleParticleType> {
		private final SpriteSet sprites;
		private final float size;

		public Provider(SpriteSet sprites, float size) {
			this.sprites = sprites;
			this.size = size;
		}

		@Override
		public Particle createParticle(SimpleParticleType options, ClientLevel level, double x, double y, double z, double xAux, double yAux,
									   double zAux, RandomSource random) {
			return new CasingParticle(level, x, y, z, xAux, yAux, zAux, this.sprites, this.size);
		}
	}
}
