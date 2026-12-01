package io.github.trapnouz.deadwake.client.zombie;

import io.github.trapnouz.deadwake.zombie.variant.ZombieKind;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.monster.zombie.ZombieModel;
import net.minecraft.util.Mth;

/**
 * The crawler, runner and sburg: a zombie body (so injuries, flinching and the death fall all work
 * on it) with each kind's own way of moving.
 */
public class KindModel extends ZombieModel<KindRenderState> {
	private final ZombieKind kind;
	private final ModelPart jaw;
	private final ModelPart belly;

	public KindModel(ModelPart root, ZombieKind kind) {
		super(root);
		this.kind = kind;
		this.jaw = kind == ZombieKind.CRAWLER ? this.head.getChild("jaw") : null;
		this.belly = kind == ZombieKind.SBURG ? this.body.getChild("belly") : null;
	}

	@Override
	public void setupAnim(KindRenderState state) {
		super.setupAnim(state);
		switch (this.kind) {
			case CRAWLER -> this.crawl(state);
			case RUNNER -> this.run(state);
			case SBURG -> this.lumber(state);
			case BREACHER -> this.stomp(state);
			case ROTCAP -> this.stalk(state);
			default -> {
			}
		}
		if (this.kind != ZombieKind.CRAWLER && state.deathTime > 0.0F) {
			io.github.trapnouz.deadwake.client.ragdoll.Ragdolls.pose(this, state, io.github.trapnouz.deadwake.client.WoundLayer.isMainModel(this));
		}
	}

	/**
	 * Flat on its belly, head raised; the arms reach out ahead one after the other, dig in and drag
	 * the body forward. The jaw hangs open and works.
	 */
	private void crawl(KindRenderState state) {
		float t = state.walkAnimationPos * 0.9F;
		float pace = Math.min(1.0F, state.walkAnimationSpeed * 1.6F);
		boolean dead = state.deathTime > 0.0F;
		float pull = Mth.abs(Mth.cos(t)) * pace;

		this.body.setPos(0.0F, 22.0F - pull * 0.5F, -3.0F);
		this.body.xRot = Mth.HALF_PI;
		this.body.yRot = 0.0F;
		this.body.zRot = 0.07F * Mth.sin(t) * pace;

		this.head.setPos(0.0F, 21.0F - pull * 0.5F, -3.5F);
		float look = Mth.clamp(state.xRot * Mth.DEG_TO_RAD, -0.5F, 0.4F);
		this.head.xRot = dead ? 0.55F : look - 0.3F;
		this.head.yRot = Mth.clamp(this.head.yRot, -0.7F, 0.7F);
		this.head.zRot = 0.06F * Mth.sin(t) * pace;

		this.rightArm.setPos(-4.4F, 20.5F - pull * 0.5F, -2.0F);
		this.leftArm.setPos(4.4F, 20.5F - pull * 0.5F, -2.0F);
		if (dead) {
			this.rightArm.xRot = -1.35F;
			this.leftArm.xRot = -1.2F;
			this.rightArm.zRot = 0.9F;
			this.leftArm.zRot = -0.9F;
			this.rightArm.yRot = this.leftArm.yRot = 0.0F;
		} else {
			float reach = Mth.sin(t);
			float grab = state.isAggressive ? 0.25F : 0.0F;
			float swing = state.swingAnimation > 0.0F ? Mth.sin(state.swingAnimation * Mth.PI) * 0.6F : 0.0F;
			this.rightArm.xRot = -1.45F + 0.6F * reach * pace - grab - swing;
			this.leftArm.xRot = -1.45F - 0.6F * reach * pace - grab - swing;
			this.rightArm.yRot = 0.25F * Mth.cos(t) * pace;
			this.leftArm.yRot = 0.25F * Mth.cos(t) * pace;
			this.rightArm.zRot = 0.35F;
			this.leftArm.zRot = -0.35F;
		}
		this.rightLeg.visible = false;
		this.leftLeg.visible = false;
		float chatter = state.isAggressive ? 0.18F * Mth.abs(Mth.sin(state.ageInTicks * 0.9F)) : 0.0F;
		this.jaw.xRot = dead ? 0.5F : 0.18F + 0.1F * Mth.sin(state.ageInTicks * 0.2F) + chatter;
	}

	/**
	 * Leaning into a flat-out sprint with arms pumping, or reaching for you as it closes in; the
	 * head twitches.
	 */
	/**
	 * The rotcap: hunched over, head cocked and jerking from side to side as it listens; the arms
	 * hang loose and twitch, and reach out hooked when it has you.
	 */
	private void stalk(KindRenderState state) {
		if (state.deathTime > 0.0F) {
			return;
		}
		float age = state.ageInTicks;
		float stride = Math.min(1.0F, state.walkAnimationSpeed);
		float t = state.walkAnimationPos * 0.6662F;
		this.body.xRot += 0.32F;
		this.body.y += 1.6F;
		this.head.y += 2.4F;
		this.rightArm.y += 1.6F;
		this.leftArm.y += 1.6F;
		this.rightLeg.z += 2.0F;
		this.leftLeg.z += 2.0F;
		// Listening: sudden twitches of the head, held, then another.
		float twitch = Mth.sin(age * 0.37F) * Mth.sin(age * 2.3F);
		this.head.zRot = 0.45F * twitch + 0.2F;
		this.head.yRot = 0.35F * Mth.sin(age * 0.21F) * Mth.cos(age * 1.3F);
		this.head.xRot = -0.25F + 0.15F * Mth.sin(age * 0.6F);
		float jerk = 0.18F * Mth.sin(age * 3.1F) * Mth.sin(age * 0.53F);
		if (state.isAggressive) {
			this.rightArm.xRot = -1.6F + 0.4F * Mth.cos(t) * stride + jerk;
			this.leftArm.xRot = -1.5F - 0.4F * Mth.cos(t) * stride - jerk;
			this.rightArm.zRot = -0.25F;
			this.leftArm.zRot = 0.25F;
		} else {
			this.rightArm.xRot = -0.35F + Mth.cos(t + Mth.PI) * 0.5F * stride + jerk;
			this.leftArm.xRot = -0.2F + Mth.cos(t) * 0.5F * stride - jerk;
			this.rightArm.zRot = 0.12F + 0.1F * Mth.sin(age * 0.9F);
			this.leftArm.zRot = -0.18F - 0.1F * Mth.sin(age * 0.8F);
		}
		this.rightLeg.xRot *= 0.8F;
		this.leftLeg.xRot *= 0.8F;
	}

	private void run(KindRenderState state) {
		if (state.deathTime > 0.0F) {
			return;
		}
		float run = Mth.clamp((state.walkAnimationSpeed - 0.3F) / 0.5F, 0.0F, 1.0F);
		float k = run * 0.85F;
		this.body.xRot += 0.5F * k;
		this.body.y += 3.2F * k;
		this.head.y += 4.2F * k;
		this.head.xRot -= 0.45F * k;
		this.rightArm.y += 3.2F * k;
		this.leftArm.y += 3.2F * k;
		this.rightLeg.z += 4.0F * k;
		this.leftLeg.z += 4.0F * k;
		this.rightLeg.y += 0.2F * k;
		this.leftLeg.y += 0.2F * k;
		float t = state.walkAnimationPos * 0.6662F;
		float stride = Math.min(1.0F, state.walkAnimationSpeed);
		this.rightLeg.xRot *= 1.0F + 0.35F * run;
		this.leftLeg.xRot *= 1.0F + 0.35F * run;
		if (state.isAggressive) {
			// Clawing at you as it comes.
			this.rightArm.xRot = Mth.lerp(run, this.rightArm.xRot, -1.5F + 0.45F * Mth.cos(t) * stride);
			this.leftArm.xRot = Mth.lerp(run, this.leftArm.xRot, -1.5F - 0.45F * Mth.cos(t) * stride);
		} else {
			this.rightArm.xRot = Mth.lerp(run, this.rightArm.xRot, Mth.cos(t + Mth.PI) * 1.6F * stride - 0.35F);
			this.leftArm.xRot = Mth.lerp(run, this.leftArm.xRot, Mth.cos(t) * 1.6F * stride - 0.35F);
		}
		this.rightArm.zRot += 0.18F * run;
		this.leftArm.zRot -= 0.18F * run;
		this.head.zRot = 0.12F * Mth.sin(state.ageInTicks * 1.7F) * Mth.sin(state.ageInTicks * 0.31F);
	}

	/**
	 * Hunched and heavy: long arms swinging low, a rolling stomp. To smash, both fists go up over
	 * its head, then come down together.
	 */
	private void stomp(KindRenderState state) {
		if (state.deathTime > 0.0F) {
			return;
		}
		float t = state.walkAnimationPos * 0.5F;
		float stride = Math.min(1.0F, state.walkAnimationSpeed);
		this.body.xRot = 0.3F;
		this.head.xRot -= 0.25F;
		this.head.z -= 1.0F;
		this.body.zRot = 0.06F * Mth.sin(t) * stride;
		this.rightLeg.xRot = Mth.cos(t) * 0.7F * stride;
		this.leftLeg.xRot = Mth.cos(t + Mth.PI) * 0.7F * stride;
		this.rightArm.xRot = -0.35F + Mth.cos(t + Mth.PI) * 0.5F * stride;
		this.leftArm.xRot = -0.35F + Mth.cos(t) * 0.5F * stride;
		this.rightArm.zRot = 0.15F;
		this.leftArm.zRot = -0.15F;
		this.rightArm.yRot = 0.0F;
		this.leftArm.yRot = 0.0F;
		if (state.swingAnimation > 0.0F) {
			// A clubbing blow.
			float swing = Mth.sin(state.swingAnimation * Mth.PI);
			this.rightArm.xRot -= 1.6F * swing;
			this.leftArm.xRot -= 1.2F * swing;
		}
		float s = state.smash;
		if (s > 0.0F) {
			float up = s < 0.5F ? s / 0.5F : 1.0F - (s - 0.5F) / 0.2F;
			float raise = Mth.clamp(up, 0.0F, 1.0F);
			this.rightArm.xRot = Mth.lerp(raise, -0.6F, -3.0F);
			this.leftArm.xRot = Mth.lerp(raise, -0.6F, -3.0F);
			this.rightArm.zRot = 0.15F - 0.3F * raise;
			this.leftArm.zRot = -0.15F + 0.3F * raise;
			this.body.xRot = Mth.lerp(raise, 0.55F, 0.0F);
			this.head.xRot -= 0.3F * raise;
		}
	}

	/**
	 * A slow, rolling waddle with the arms held out from the huge body by its own bulk. To spit it
	 * heaves: the belly swells, the head rocks back, then it lurches forward and lets go.
	 */
	private void lumber(KindRenderState state) {
		float breathe = 1.0F + 0.03F * Mth.sin(state.ageInTicks * 0.12F);
		this.belly.xScale = breathe;
		this.belly.yScale = breathe;
		this.belly.zScale = breathe;
		if (state.deathTime > 0.0F) {
			return;
		}
		float t = state.walkAnimationPos * 0.6662F;
		float stride = Math.min(1.0F, state.walkAnimationSpeed);
		this.rightLeg.xRot *= 0.6F;
		this.leftLeg.xRot *= 0.6F;
		this.body.zRot = 0.08F * Mth.sin(t) * stride;
		this.head.zRot = -0.05F * Mth.sin(t) * stride;
		if (!state.isAggressive) {
			this.rightArm.xRot *= 0.5F;
			this.leftArm.xRot *= 0.5F;
		}
		this.rightArm.zRot += 0.22F + 0.06F * Mth.sin(t) * stride;
		this.leftArm.zRot -= 0.22F - 0.06F * Mth.sin(t) * stride;

		float s = state.spit;
		if (s > 0.0F) {
			float swell = Mth.sin(Math.min(1.0F, s) * Mth.PI * 0.95F);
			float bulge = breathe + 0.28F * swell;
			this.belly.xScale = bulge;
			this.belly.zScale = bulge + 0.15F * swell;
			float back = s < 0.7F ? s / 0.7F : 1.0F - (s - 0.7F) / 0.3F * 2.0F;
			this.head.xRot = -0.55F * back;
			this.body.xRot = -0.12F * back;
			this.rightArm.zRot += 0.25F * swell;
			this.leftArm.zRot -= 0.25F * swell;
		}
	}
}
