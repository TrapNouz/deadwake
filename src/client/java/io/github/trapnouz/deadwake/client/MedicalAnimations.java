package io.github.trapnouz.deadwake.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import io.github.trapnouz.deadwake.registry.ModItems;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.Consumable;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * How each medical item is used, in first person (the hand and item move through the motion) and in
 * third person (the arms pose to match):
 * <ul>
 *   <li>Bandage: brought across to the other arm and wound round it in circles, then pulled tight.</li>
 *   <li>Disinfectant: lifted, tipped over and poured onto the wound, with drips falling.</li>
 *   <li>Antibiotics: the bottle is shaken, then tipped back to the mouth.</li>
 *   <li>Zombie Cure Serum: raised, flicked twice, jabbed in and held while the plunger goes down, then
 *   pulled out (the plunger itself is animated by the item model).</li>
 * </ul>
 */
public final class MedicalAnimations {
	/** How far above the hand the item models are centred (their first-person display lifts them 3.5/16). */
	private static final float CENTER = 3.5F / 16.0F;

	public enum Kind {
		BANDAGE, DISINFECTANT, ANTIBIOTICS, SERUM
	}

	private MedicalAnimations() {
	}

	public static void init() {
		ClientTickEvents.END_CLIENT_TICK.register(MedicalAnimations::spawnPourDrips);
	}

	public static @Nullable Kind kindOf(ItemStack stack) {
		if (stack.is(ModItems.BANDAGE)) {
			return Kind.BANDAGE;
		} else if (stack.is(ModItems.DISINFECTANT)) {
			return Kind.DISINFECTANT;
		} else if (stack.is(ModItems.ANTIBIOTICS)) {
			return Kind.ANTIBIOTICS;
		} else if (stack.is(ModItems.ZOMBIE_CURE_SERUM)) {
			return Kind.SERUM;
		}
		return null;
	}

	/** Total use time in ticks. */
	public static int duration(ItemStack stack) {
		Consumable consumable = stack.get(DataComponents.CONSUMABLE);
		return consumable == null ? 20 : Math.max(1, consumable.consumeTicks());
	}

	// ------------------------------------------------------------------ first person

	/**
	 * Moves the held item for the given use progress (0..1). Called after the hand has been put in
	 * its normal resting place; {@code side} is 1 for the right hand and -1 for the left.
	 */
	public static void firstPerson(Kind kind, PoseStack pose, float progress, float ticks, int side) {
		// Hold the item a little higher and nearer the middle while using it, so the whole motion is on screen.
		float active = smooth(progress, 0.0F, 0.12F) * (1 - smooth(progress, 0.92F, 1.0F));
		pose.translate(-side * 0.06F * active, 0.1F * active, 0);
		switch (kind) {
			case BANDAGE -> {
				float reach = smooth(progress, 0.0F, 0.15F) * (1 - smooth(progress, 0.9F, 1.0F) * 0.6F);
				pose.translate(-side * 0.32F * reach, -0.06F * reach, 0.04F * reach);
				pose.rotateDegrees(Axis.YP, side * 30 * reach);
				// Winding: the roll circles the other arm three times, spinning as it goes.
				float wind = Mth.clamp((progress - 0.15F) / 0.75F, 0, 1);
				float angle = wind * 3 * Mth.TWO_PI;
				float radius = 0.09F * Mth.sin(wind * Mth.PI);
				pose.translate(side * Mth.cos(angle) * radius, Mth.sin(angle) * radius, 0);
				// Spin about the roll's own middle, not the hand.
				pose.translate(0, CENTER, 0);
				pose.rotateDegrees(Axis.XP, wind * 3 * 360);
				pose.translate(0, -CENTER, 0);
				// Pulled tight at the end.
				float tug = smooth(progress, 0.9F, 1.0F);
				pose.translate(side * 0.14F * tug, 0.04F * tug, 0);
				pose.rotateDegrees(Axis.ZP, -side * 25 * tug);
			}
			case DISINFECTANT -> {
				float lift = smooth(progress, 0.0F, 0.25F) * (1 - smooth(progress, 0.85F, 1.0F));
				pose.translate(-side * 0.26F * lift, 0.14F * lift, -0.06F * lift);
				float tilt = smooth(progress, 0.2F, 0.45F) * (1 - smooth(progress, 0.82F, 0.98F));
				float shake = progress > 0.45F && progress < 0.85F ? Mth.sin(ticks * 2.4F) * 3 : 0;
				// Tip over around the middle of the bottle.
				pose.translate(0, CENTER, 0);
				pose.rotateDegrees(Axis.ZP, side * (115 * tilt + shake));
				pose.translate(0, -CENTER, 0);
			}
			case ANTIBIOTICS -> {
				float shakePhase = 1 - smooth(progress, 0.4F, 0.55F);
				float shake = Mth.sin(ticks * 3.2F) * shakePhase;
				pose.translate(side * shake * 0.03F, Mth.abs(shake) * 0.05F, 0);
				pose.rotateDegrees(Axis.ZP, side * shake * 18);
				// Then tipped back to the mouth.
				float raise = smooth(progress, 0.45F, 0.75F);
				pose.translate(-side * 0.3F * raise, 0.26F * raise, -0.12F * raise);
				pose.rotateDegrees(Axis.XP, 60 * raise);
				pose.rotateDegrees(Axis.ZP, -side * 15 * raise);
			}
			case SERUM -> {
				float up = smooth(progress, 0.0F, 0.2F) * (1 - smooth(progress, 0.88F, 1.0F));
				pose.translate(-side * 0.26F * up, 0.1F * up, -0.04F * up);
				// Needle angled down toward the other arm.
				pose.rotateDegrees(Axis.ZP, side * 55 * up);
				pose.rotateDegrees(Axis.XP, -15 * up);
				// Two flicks to clear the bubbles.
				if (progress > 0.2F && progress < 0.36F) {
					float flick = Mth.sin((progress - 0.2F) / 0.16F * Mth.TWO_PI * 2);
					pose.rotateDegrees(Axis.ZP, side * flick * 7);
				}
				// Jab in, hold while the plunger goes down, pull out.
				float jab = smooth(progress, 0.38F, 0.46F) * (1 - smooth(progress, 0.86F, 0.94F));
				pose.translate(0, -0.11F * jab, 0);
			}
		}
	}

	// ------------------------------------------------------------------ third person

	/** Poses both arms of a player using a medical item. {@code side} is 1 if the using arm is the right one. */
	public static void thirdPerson(Kind kind, ModelPart usingArm, ModelPart otherArm, float progress, float ticks, int side) {
		// The other arm is held out, palm up, to be treated.
		otherArm.xRot = -0.85F;
		otherArm.yRot = side * 0.35F;
		otherArm.zRot = 0;
		switch (kind) {
			case BANDAGE -> {
				usingArm.xRot = -0.95F + Mth.sin(ticks * 0.9F) * 0.25F;
				usingArm.yRot = -side * (0.55F + Mth.cos(ticks * 0.9F) * 0.2F);
				usingArm.zRot = 0;
			}
			case DISINFECTANT -> {
				usingArm.xRot = -1.1F;
				usingArm.yRot = -side * 0.5F;
				usingArm.zRot = side * 0.6F * smooth(progress, 0.2F, 0.45F);
			}
			case ANTIBIOTICS -> {
				float raise = smooth(progress, 0.45F, 0.75F);
				usingArm.xRot = Mth.lerp(raise, -0.9F + Mth.sin(ticks * 3.2F) * 0.15F, -1.75F);
				usingArm.yRot = -side * Mth.lerp(raise, 0.3F, 0.45F);
				usingArm.zRot = 0;
				otherArm.xRot = 0;
				otherArm.yRot = 0;
			}
			case SERUM -> {
				float jab = smooth(progress, 0.38F, 0.46F) * (1 - smooth(progress, 0.86F, 0.94F));
				usingArm.xRot = -1.0F + jab * 0.2F;
				usingArm.yRot = -side * 0.65F;
				usingArm.zRot = 0;
			}
		}
	}

	// ------------------------------------------------------------------ effects

	/** Drips of disinfectant falling from the tipped bottle while it pours. */
	private static void spawnPourDrips(Minecraft mc) {
		Player player = mc.player;
		if (player == null || mc.level == null || !player.isUsingItem() || kindOf(player.getUseItem()) != Kind.DISINFECTANT) {
			return;
		}
		int duration = duration(player.getUseItem());
		float progress = 1 - player.getUseItemRemainingTicks() / (float) duration;
		if (progress < 0.45F || progress > 0.85F || player.tickCount % 2 != 0) {
			return;
		}
		Vec3 look = player.getLookAngle();
		Vec3 right = new Vec3(-look.z, 0, look.x).normalize();
		Vec3 at = player.getEyePosition().add(look.scale(0.55)).add(0, -0.32, 0).add(right.scale(-0.05));
		mc.level.addParticle(ParticleTypes.FALLING_WATER, at.x, at.y, at.z, 0, 0, 0);
	}

	/** 0 before {@code from}, 1 after {@code to}, eased in between. */
	private static float smooth(float t, float from, float to) {
		float x = Mth.clamp((t - from) / (to - from), 0, 1);
		return x * x * (3 - 2 * x);
	}
}
