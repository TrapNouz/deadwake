package io.github.trapnouz.deadwake.client;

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
 * Medical item use, outside first person (which is client/anim/MedicalTimelines): the third-person
 * arm poses, and the disinfectant's drips. The motions, for reference:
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
		if (progress < 0.48F || progress > 0.77F || player.tickCount % 2 != 0) {
			return;
		}
		Vec3 look = player.getLookAngle();
		Vec3 right = new Vec3(-look.z, 0, look.x).normalize();
		Vec3 at = player.getEyePosition().add(look.scale(0.72)).add(0, -0.27, 0).add(right.scale(-0.04));
		mc.level.addParticle(ParticleTypes.FALLING_WATER, at.x, at.y, at.z, 0, 0, 0);
	}

	/** 0 before {@code from}, 1 after {@code to}, eased in between. */
	private static float smooth(float t, float from, float to) {
		float x = Mth.clamp((t - from) / (to - from), 0, 1);
		return x * x * (3 - 2 * x);
	}
}
