package io.github.trapnouz.deadwake.client.door;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import io.github.trapnouz.deadwake.door.FallenDoor;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.block.BlockModelRenderState;
import net.minecraft.client.renderer.block.BlockModelResolver;
import net.minecraft.client.renderer.entity.DisplayRenderer;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.AABB;

/** Draws a fallen door: its two halves, turned about the bottom edge it is falling over. */
public class FallenDoorRenderer extends EntityRenderer<FallenDoor, FallenDoorRenderer.State> {
	private final BlockModelResolver blocks;

	public FallenDoorRenderer(EntityRendererProvider.Context context) {
		super(context);
		this.blocks = context.getBlockModelResolver();
		this.shadowRadius = 0.0F;
	}

	public static class State extends EntityRenderState {
		final BlockModelRenderState lower = new BlockModelRenderState();
		final BlockModelRenderState upper = new BlockModelRenderState();
		BlockState door;
		BlockPos frame = BlockPos.ZERO;
		int direction;
		float angle;
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	@Override
	public void extractRenderState(FallenDoor entity, State state, float partialTicks) {
		super.extractRenderState(entity, state, partialTicks);
		BlockState door = entity.door();
		state.door = door;
		state.frame = entity.frame();
		state.direction = entity.fallDirection();
		state.angle = FallenDoor.angle(Math.min(FallenDoor.SETTLED, entity.age() + partialTicks));
		this.blocks.update(state.lower, door, DisplayRenderer.BLOCK_DISPLAY_CONTEXT);
		BlockState top = door.hasProperty(DoorBlock.HALF) ? door.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER) : door;
		this.blocks.update(state.upper, top, DisplayRenderer.BLOCK_DISPLAY_CONTEXT);
	}

	@Override
	public void submit(State state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
		if (state.door == null) {
			return;
		}
		poseStack.pushPose();
		// From the entity (where the door ends up lying) back to the corner of its frame.
		poseStack.translate(state.frame.getX() - state.x, state.frame.getY() - state.y, state.frame.getZ() - state.z);
		// Pivot on the panel's bottom edge on the side it falls toward.
		AABB panel = state.door.getShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO).bounds();
		double px = 0.5;
		double pz = 0.5;
		switch (state.direction & 3) {
			case 0 -> pz = panel.maxZ;
			case 1 -> px = panel.minX;
			case 2 -> pz = panel.minZ;
			default -> px = panel.maxX;
		}
		poseStack.translate(px, 0.0, pz);
		float degrees = state.angle * Mth.RAD_TO_DEG;
		switch (state.direction & 3) {
			case 0 -> poseStack.rotateDegrees(Axis.XP, degrees);
			case 1 -> poseStack.rotateDegrees(Axis.ZP, degrees);
			case 2 -> poseStack.rotateDegrees(Axis.XP, -degrees);
			default -> poseStack.rotateDegrees(Axis.ZP, -degrees);
		}
		poseStack.translate(-px, 0.0, -pz);
		state.lower.submit(poseStack, collector, state.lightCoords, OverlayTexture.NO_OVERLAY, state.outlineColor);
		poseStack.translate(0.0, 1.0, 0.0);
		state.upper.submit(poseStack, collector, state.lightCoords, OverlayTexture.NO_OVERLAY, state.outlineColor);
		poseStack.popPose();
		super.submit(state, poseStack, collector, camera);
	}
}
