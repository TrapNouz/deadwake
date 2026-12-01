package io.github.trapnouz.deadwake.client;

import io.github.trapnouz.deadwake.Deadwake;
import io.github.trapnouz.deadwake.zombie.Injuries;
import net.fabricmc.fabric.api.client.rendering.v1.LivingEntityRenderLayerRegistrationCallback;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.minecraft.client.model.monster.zombie.ZombieModel;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.state.ZombieRenderState;
import net.minecraft.world.entity.EntityTypes;

/** Client side of zombie injuries: render-state data plus the blood and stump overlay layer. */
public final class ZombieVisuals {
	/** Lost body parts (synced from the server). */
	public static final RenderStateDataKey<Injuries> INJURIES = RenderStateDataKey.create(() -> "deadwake:injuries");
	/** 0 = unhurt .. 3 = badly torn up, from the zombie's remaining health. */
	public static final RenderStateDataKey<Integer> WOUNDS = RenderStateDataKey.create(() -> "deadwake:wounds");
	/** 0..1, how hard the zombie is flinching from the last hit. */
	public static final RenderStateDataKey<Float> FLINCH = RenderStateDataKey.create(() -> "deadwake:flinch");
	/** Weapon marks carved into the head and torso (synced from the server). */
	public static final RenderStateDataKey<java.util.List<io.github.trapnouz.deadwake.zombie.WoundMarks.Mark>> MARKS =
		RenderStateDataKey.create(() -> "deadwake:wound_marks");
	/** Picks the zombie's walker skin (from its UUID). */
	public static final RenderStateDataKey<Integer> SKIN_SEED = RenderStateDataKey.create(() -> "deadwake:skin_seed");
	/** World direction (degrees, atan2(x, z)) a dying zombie falls toward. */
	public static final RenderStateDataKey<Float> FALL_YAW = RenderStateDataKey.create(() -> "deadwake:fall_yaw");

	public static final net.minecraft.resources.Identifier[] BLOOD = {
		Deadwake.id("textures/entity/zombie/blood_1.png"),
		Deadwake.id("textures/entity/zombie/blood_2.png"),
		Deadwake.id("textures/entity/zombie/blood_3.png"),
	};
	public static final net.minecraft.resources.Identifier STUMP_HEAD = Deadwake.id("textures/entity/zombie/stump_head.png");
	public static final net.minecraft.resources.Identifier STUMP_LEFT_ARM = Deadwake.id("textures/entity/zombie/stump_left_arm.png");
	public static final net.minecraft.resources.Identifier STUMP_RIGHT_ARM = Deadwake.id("textures/entity/zombie/stump_right_arm.png");

	private ZombieVisuals() {
	}

	/**
	 * How far a falling body has tipped over (radians, 0 = upright, pi/2 = flat on the ground) a given
	 * number of ticks after death. Simulated as a rigid body pivoting on its feet: gravity tips it
	 * faster and faster, then it hits the ground and bounces once or twice before lying still.
	 */
	public static float fallAngle(float ticks) {
		float angle = 0.06F;
		float speed = 0.05F;
		float time = Math.min(ticks, 30.0F);
		final float step = 0.25F;
		for (float t = 0.0F; t < time; t += step) {
			speed += 0.03F * (float) Math.sin(angle) * step;
			angle += speed * step;
			if (angle >= (float) (Math.PI / 2)) {
				angle = (float) (Math.PI / 2);
				speed = Math.abs(speed) > 0.03F ? -speed * 0.35F : 0.0F;
			}
		}
		return angle;
	}

	@SuppressWarnings("unchecked")
	public static void init() {
		net.fabricmc.fabric.api.client.rendering.v1.ModelLayerRegistry.registerModelLayer(BodyPartModel.LAYER, BodyPartModel::createLayer);
		net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry.register(
			io.github.trapnouz.deadwake.registry.ModEntities.BODY_PART, BodyPartRenderer::new);
		// Crawlers, runners and sburgs, and the sburg's spit.
		io.github.trapnouz.deadwake.client.zombie.KindZombieRenderer.registerLayers();
		net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry.register(io.github.trapnouz.deadwake.registry.ModEntities.CRAWLER,
			c -> new io.github.trapnouz.deadwake.client.zombie.KindZombieRenderer(c, io.github.trapnouz.deadwake.zombie.variant.ZombieKind.CRAWLER));
		net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry.register(io.github.trapnouz.deadwake.registry.ModEntities.RUNNER,
			c -> new io.github.trapnouz.deadwake.client.zombie.KindZombieRenderer(c, io.github.trapnouz.deadwake.zombie.variant.ZombieKind.RUNNER));
		net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry.register(io.github.trapnouz.deadwake.registry.ModEntities.SBURG,
			c -> new io.github.trapnouz.deadwake.client.zombie.KindZombieRenderer(c, io.github.trapnouz.deadwake.zombie.variant.ZombieKind.SBURG));
		net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry.register(io.github.trapnouz.deadwake.registry.ModEntities.BREACHER,
			c -> new io.github.trapnouz.deadwake.client.zombie.KindZombieRenderer(c, io.github.trapnouz.deadwake.zombie.variant.ZombieKind.BREACHER));
		net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry.register(io.github.trapnouz.deadwake.registry.ModEntities.ROTCAP,
			c -> new io.github.trapnouz.deadwake.client.zombie.KindZombieRenderer(c, io.github.trapnouz.deadwake.zombie.variant.ZombieKind.ROTCAP));
		net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry.register(io.github.trapnouz.deadwake.registry.ModEntities.LAVA_SPIT,
			io.github.trapnouz.deadwake.client.zombie.LavaSpitRenderer::new);
		net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry.register(io.github.trapnouz.deadwake.registry.ModEntities.FALLEN_DOOR,
			io.github.trapnouz.deadwake.client.door.FallenDoorRenderer::new);
		// The helicopter event.
		net.fabricmc.fabric.api.client.rendering.v1.ModelLayerRegistry.registerModelLayer(
			io.github.trapnouz.deadwake.client.heli.HelicopterModel.LAYER,
			() -> io.github.trapnouz.deadwake.client.zombie.JsonModels.load("helicopter"));
		net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry.register(io.github.trapnouz.deadwake.registry.ModEntities.HELICOPTER,
			io.github.trapnouz.deadwake.client.heli.HelicopterRenderer::new);
		net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientEntityEvents.ENTITY_LOAD.register((entity, level) -> {
			if (entity instanceof io.github.trapnouz.deadwake.spawn.Helicopter heli) {
				net.minecraft.client.Minecraft.getInstance().getSoundManager().play(new io.github.trapnouz.deadwake.client.heli.HelicopterSound(heli));
			}
		});
		LivingEntityRenderLayerRegistrationCallback.EVENT.register((type, renderer, helper, context) -> {
			if (type == EntityTypes.ZOMBIE || type == EntityTypes.HUSK || type == EntityTypes.DROWNED) {
				var parent = (RenderLayerParent<ZombieRenderState, ZombieModel<ZombieRenderState>>) (LivingEntityRenderer<?, ?, ?>) renderer;
				var living = (LivingEntityRenderer<?, ZombieRenderState, ?>) renderer;
				helper.register(new BloodLayer<>(parent));
				helper.register(new WoundLayer<>(parent, living::getTextureLocation));
			}
		});
	}
}
