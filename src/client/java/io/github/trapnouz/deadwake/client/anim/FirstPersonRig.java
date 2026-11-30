package io.github.trapnouz.deadwake.client.anim;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import io.github.trapnouz.deadwake.Deadwake;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.joml.Matrix4f;

import java.util.HashMap;
import java.util.Map;

/**
 * Draws a {@link Timeline} in first person: both of the player's own arms (their skin and sleeves)
 * at the timeline's hand placements, and each separate part with its own model.
 */
public final class FirstPersonRig {
	/**
	 * Where the end of each arm (the hand) sits in the player model's arm, in model units. The model
	 * hangs the arm from the shoulder at y=0 down to the hand at about y=12, tilted slightly outwards.
	 */
	private static final float HAND_X = 6.99F;
	private static final float HAND_Y = 11.85F;
	/** How far the animations are raised from the timelines' positions. */
	private static final float LIFT = 0.11F;

	private static final Map<String, ItemStack> STACKS = new HashMap<>();
	private static final Map<String, ItemStackRenderState> STATES = new HashMap<>();

	private FirstPersonRig() {
	}

	/**
	 * Draws one of the player's own arms (skin and sleeve) with its hand at {@code hand}: a camera
	 * space placement whose +Z runs from the hand back toward the shoulder.
	 */
	public static void drawArm(Matrix4f hand, boolean rightArm, AvatarRenderState avatar, PoseStack poseStack, SubmitNodeCollector collector,
		int light) {
		drawArm(hand, rightArm, 1.0F, avatar, poseStack, collector, light);
	}

	/** As above, with the arm made {@code thickness} times as thick (it keeps its length). */
	public static void drawArm(Matrix4f hand, boolean rightArm, float thickness, AvatarRenderState avatar, PoseStack poseStack,
		SubmitNodeCollector collector, int light) {
		Minecraft mc = Minecraft.getInstance();
		AvatarRenderer<?> renderer = mc.getEntityRenderDispatcher().getRenderer(avatar);
		Identifier skin = avatar.skin.body().texturePath();
		poseStack.pushPose();
		poseStack.mulPose(hand);
		poseStack.scale(thickness, thickness, 1.0F);
		poseStack.rotateDegrees(Axis.XP, -90.0F);
		poseStack.translate((rightArm ? HAND_X : -HAND_X) / 16.0F, -HAND_Y / 16.0F, 0.0F);
		if (rightArm) {
			renderer.renderRightHand(poseStack, collector, light, skin, avatar.showRightSleeve);
		} else {
			renderer.renderLeftHand(poseStack, collector, light, skin, avatar.showLeftSleeve);
		}
		poseStack.popPose();
	}

	public static void render(Timeline timeline, float t, boolean mirror, AvatarRenderState avatar, PoseStack poseStack,
		SubmitNodeCollector collector, int light) {
		Minecraft mc = Minecraft.getInstance();
		poseStack.pushPose();
		// The whole scene sits a little above the hotbar and hearts.
		poseStack.translate(0.0F, LIFT, 0.0F);
		AvatarRenderer<?> renderer = mc.getEntityRenderDispatcher().getRenderer(avatar);
		Identifier skin = avatar.skin.body().texturePath();
		for (Timeline.Hand hand : Timeline.Hand.values()) {
			poseStack.pushPose();
			poseStack.mulPose(timeline.hand(hand, t, mirror).matrix());
			// Line the model's arm up so its hand is here and it runs back along +Z to the shoulder.
			poseStack.rotateDegrees(Axis.XP, -90.0F);
			boolean rightArm = hand == Timeline.Hand.RIGHT;
			poseStack.translate((rightArm ? HAND_X : -HAND_X) / 16.0F, -HAND_Y / 16.0F, 0.0F);
			if (rightArm) {
				renderer.renderRightHand(poseStack, collector, light, skin, avatar.showRightSleeve);
			} else {
				renderer.renderLeftHand(poseStack, collector, light, skin, avatar.showLeftSleeve);
			}
			poseStack.popPose();
		}
		for (Timeline.Part part : timeline.parts) {
			Matrix4f matrix = timeline.partMatrix(part, t, mirror);
			if (matrix == null) {
				continue;
			}
			poseStack.pushPose();
			poseStack.mulPose(matrix);
			ItemStackRenderState state = STATES.computeIfAbsent(part.model, k -> new ItemStackRenderState());
			ItemStack stack = STACKS.computeIfAbsent(part.model, k -> {
				ItemStack s = new ItemStack(Items.PAPER);
				s.set(DataComponents.ITEM_MODEL, Deadwake.id("anim/" + k));
				return s;
			});
			mc.getItemModelResolver().updateForTopItem(state, stack, ItemDisplayContext.NONE, mc.level, mc.player, 0);
			state.submit(poseStack, collector, light, OverlayTexture.NO_OVERLAY, 0);
			poseStack.popPose();
		}
		poseStack.popPose();
	}
}
