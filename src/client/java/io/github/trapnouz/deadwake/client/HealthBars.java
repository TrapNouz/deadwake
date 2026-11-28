package io.github.trapnouz.deadwake.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import io.github.trapnouz.deadwake.Deadwake;
import io.github.trapnouz.deadwake.config.DeadwakeConfig;
import io.github.trapnouz.deadwake.zombie.CaveZombies;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Enemy;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * Rusty, blood-filled health bars over mobs, with a row of skulls beside them for how dangerous the
 * mob is (1-5). Zombies use the current day tier; a zombie with the cave boost gets glowing red eyes
 * on its skulls. Recent damage shows as a pale chunk that drains away.
 */
public final class HealthBars {
	public record Bar(float health, float ghost, int danger, boolean boosted) {
	}

	public static final RenderStateDataKey<Bar> BAR = RenderStateDataKey.create(() -> "deadwake:health_bar");
	public static final Bar NONE = new Bar(0, 0, -1, false);

	private static final Identifier TEXTURE = Deadwake.id("textures/entity/hud/health_bar.png");
	private static final RenderType RENDER_TYPE = RenderTypes.text(TEXTURE);
	private static final float SCALE = 0.03F;
	private static final float TEX_W = 64.0F;
	private static final float TEX_H = 32.0F;

	/** Recently lost health still being drawn: entity -> {ghost fraction, last age}. */
	private static final Map<LivingEntity, float[]> GHOSTS = new WeakHashMap<>();

	private HealthBars() {
	}

	public static void extract(LivingEntity entity, LivingEntityRenderState state) {
		state.setData(BAR, compute(entity, state));
	}

	private static Bar compute(LivingEntity entity, LivingEntityRenderState state) {
		DeadwakeConfig config = DeadwakeConfig.get();
		if (!config.healthBars || !(entity instanceof Mob) || !entity.isAlive() || entity.isInvisible()
			|| state.distanceToCameraSq > config.healthBarRange * config.healthBarRange) {
			GHOSTS.remove(entity);
			return NONE;
		}
		float max = entity.getMaxHealth();
		float health = max > 0 ? Mth.clamp(entity.getHealth() / max, 0.0F, 1.0F) : 0.0F;
		boolean hostile = entity instanceof Enemy;
		if (!hostile && config.healthBarsOnHurtAnimalsOnly && health >= 0.999F) {
			GHOSTS.remove(entity);
			return NONE;
		}
		float[] ghost = GHOSTS.computeIfAbsent(entity, e -> new float[] {health, state.ageInTicks});
		float dt = Math.max(0.0F, state.ageInTicks - ghost[1]);
		ghost[1] = state.ageInTicks;
		ghost[0] = health >= ghost[0] ? health : Math.max(health, ghost[0] - dt * 0.015F);

		int danger;
		boolean boosted = false;
		Integer threat = entity.getAttached(CaveZombies.THREAT);
		if (threat != null) {
			danger = threat & 7;
			boosted = (threat & CaveZombies.CAVE_THREAT_BIT) != 0;
		} else {
			danger = hostile ? dangerOf(entity.getType(), max) : 0;
		}
		return new Bar(health, ghost[0], Mth.clamp(danger, 0, 5), boosted);
	}

	/** A rough 1-5 danger rating for mobs the mod doesn't track itself. */
	private static int dangerOf(EntityType<?> type, float maxHealth) {
		if (type == EntityTypes.WARDEN || type == EntityTypes.WITHER || type == EntityTypes.ENDER_DRAGON) {
			return 5;
		}
		if (type == EntityTypes.RAVAGER || type == EntityTypes.EVOKER || type == EntityTypes.PIGLIN_BRUTE || type == EntityTypes.ELDER_GUARDIAN) {
			return 4;
		}
		if (type == EntityTypes.CREEPER || type == EntityTypes.WITCH || type == EntityTypes.ENDERMAN || type == EntityTypes.VINDICATOR
			|| type == EntityTypes.BLAZE || type == EntityTypes.WITHER_SKELETON || type == EntityTypes.BREEZE) {
			return 3;
		}
		if (maxHealth <= 10) {
			return 1;
		}
		if (maxHealth <= 24) {
			return 2;
		}
		if (maxHealth <= 40) {
			return 3;
		}
		return maxHealth <= 100 ? 4 : 5;
	}

	public static void submit(LivingEntityRenderState state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
		Bar bar = state.getData(BAR);
		if (bar == null || bar.danger() < 0) {
			return;
		}
		poseStack.pushPose();
		float lift = state.nameTag != null ? 0.75F : 0.45F;
		poseStack.translate(0.0F, state.boundingBoxHeight + lift, 0.0F);
		poseStack.rotate(camera.orientation);
		poseStack.scale(SCALE, -SCALE, SCALE);
		int light = state.lightCoords;
		int skulls = bar.danger();
		// Bar (48 wide) plus skulls (8 each) centred over the mob.
		float total = 48 + (skulls > 0 ? 2 + skulls * 8 : 0);
		float left = -total / 2.0F;
		collector.submitCustomGeometry(poseStack, RENDER_TYPE, (pose, buffer) -> {
			// Frame.
			quad(buffer, pose, left, -4, 48, 8, 0, 0, 48, 8, 0.0F, light);
			// Health, then the recent-damage chunk after it.
			float fill = 44 * bar.health();
			float ghost = 44 * Math.max(bar.ghost(), bar.health());
			if (ghost > fill + 0.01F) {
				quad(buffer, pose, left + 2 + fill, -2, ghost - fill, 4, fill, 12, ghost - fill, 4, 0.4F, light);
			}
			if (fill > 0.01F) {
				quad(buffer, pose, left + 2, -2, fill, 4, 0, 8, fill, 4, 0.4F, light);
			}
			// Danger skulls.
			for (int i = 0; i < skulls; i++) {
				float sx = left + 50 + i * 8;
				quad(buffer, pose, sx, -3.5F, 7, 7, bar.boosted() ? 8 : 0, 16, 7, 7, 0.4F, light);
			}
		});
		poseStack.popPose();
	}

	/** One textured quad facing the camera (both windings, so it shows whichever way it's culled). */
	private static void quad(VertexConsumer buffer, PoseStack.Pose pose, float x, float y, float w, float h, float u, float v, float uw, float vh,
		float lift, int light) {
		// Positive z is toward the camera here, so layers drawn later sit in front.
		float z = lift;
		float u0 = u / TEX_W;
		float u1 = (u + uw) / TEX_W;
		float v0 = v / TEX_H;
		float v1 = (v + vh) / TEX_H;
		vertex(buffer, pose, x, y, z, u0, v0, light);
		vertex(buffer, pose, x, y + h, z, u0, v1, light);
		vertex(buffer, pose, x + w, y + h, z, u1, v1, light);
		vertex(buffer, pose, x + w, y, z, u1, v0, light);
		vertex(buffer, pose, x + w, y, z, u1, v0, light);
		vertex(buffer, pose, x + w, y + h, z, u1, v1, light);
		vertex(buffer, pose, x, y + h, z, u0, v1, light);
		vertex(buffer, pose, x, y, z, u0, v0, light);
	}

	private static void vertex(VertexConsumer buffer, PoseStack.Pose pose, float x, float y, float z, float u, float v, int light) {
		buffer.addVertex(pose, x, y, z).setColor(0xFFFFFFFF).setUv(u, v).setLight(light);
	}
}
