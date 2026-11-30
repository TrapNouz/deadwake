package io.github.trapnouz.deadwake.client.ragdoll;

import io.github.trapnouz.deadwake.config.DeadwakeConfig;
import io.github.trapnouz.deadwake.zombie.WoundMarks;
import io.github.trapnouz.deadwake.zombie.ZombieInjuries;
import io.github.trapnouz.deadwake.zombie.variant.ZombieKind;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.entity.state.ZombieRenderState;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.phys.Vec3;

/**
 * Keeps a ragdoll for every zombie dying on screen and steps them each tick. A ragdoll is built the
 * first time the dying zombie's model is posed (so it starts from the pose it died in); from then on
 * the model is drawn from it.
 */
public final class Ragdolls {
	/** This frame's pose for a dying zombie that has its ragdoll. */
	public static final RenderStateDataKey<float[][]> POSE = RenderStateDataKey.create(() -> "deadwake:ragdoll_pose");
	/** What's needed to build the ragdoll, for a dying zombie that doesn't have one yet. */
	public static final RenderStateDataKey<Source> SOURCE = RenderStateDataKey.create(() -> "deadwake:ragdoll_source");

	/** A body stops being simulated (and is dropped) after this long, whatever happens to its entity. */
	static final int MAX_AGE = 20 * 30;
	/** How much of the zombie's own movement (knockback included) the body keeps, and at most how fast (blocks a tick). */
	static final double MOTION_CARRIED = 0.35;
	static final double MAX_CARRIED = 0.1;

	private static final Int2ObjectMap<Ragdoll> ACTIVE = new Int2ObjectOpenHashMap<>();
	private static ClientLevel lastLevel;

	/** Where and how the zombie died. */
	public record Source(int id, Vec3 origin, float bodyYaw, float scale, Vec3 push, Vec3 motion, long seed) {
	}

	private Ragdolls() {
	}

	public static void init() {
		ClientTickEvents.END_CLIENT_TICK.register(Ragdolls::tick);
	}

	private static void tick(Minecraft mc) {
		ClientLevel level = mc.level;
		if (level != lastLevel) {
			ACTIVE.clear();
			lastLevel = level;
		}
		if (level == null || mc.isPaused()) {
			return;
		}
		var it = ACTIVE.int2ObjectEntrySet().iterator();
		while (it.hasNext()) {
			var entry = it.next();
			Entity entity = level.getEntity(entry.getIntKey());
			Ragdoll ragdoll = entry.getValue();
			if (!(entity instanceof LivingEntity living) || !living.isDeadOrDying() || ragdoll.age() > MAX_AGE) {
				it.remove();
				continue;
			}
			ragdoll.tick(level);
		}
	}

	public static boolean enabled() {
		return DeadwakeConfig.get().ragdolls;
	}

	/** Whether this zombie goes down as a ragdoll (not a crawler: it's already on the ground). */
	public static boolean handles(Zombie zombie) {
		return enabled() && ZombieKind.of(zombie) != ZombieKind.CRAWLER;
	}

	/** From the renderer, each frame: the pose to draw a dying zombie in, or what's needed to build its ragdoll. */
	public static void extract(Zombie zombie, ZombieRenderState state, float partialTicks) {
		state.setData(POSE, null);
		state.setData(SOURCE, null);
		if (zombie.deathTime <= 0 || !handles(zombie)) {
			return;
		}
		Vec3 origin = zombie.getPosition(partialTicks);
		float scale = zombie.getScale() * WoundMarks.modelScale(ZombieKind.of(zombie));
		Ragdoll ragdoll = ACTIVE.get(zombie.getId());
		if (ragdoll != null) {
			state.setData(POSE, ragdoll.pose(partialTicks, origin, scale));
			return;
		}
		Float fallYaw = zombie.getAttached(ZombieInjuries.DEATH_FALL);
		// Unknown: it goes over backwards.
		float yaw = (fallYaw != null ? fallYaw : 180.0F - zombie.yBodyRot) * Mth.DEG_TO_RAD;
		Vec3 push = new Vec3(Mth.sin(yaw), 0.0, Mth.cos(yaw));
		// Some of how it was moving (its stagger from the blow, mostly) carries into the fall.
		Vec3 motion = zombie.getDeltaMovement().scale(MOTION_CARRIED);
		motion = new Vec3(Mth.clamp(motion.x, -MAX_CARRIED, MAX_CARRIED), 0.0, Mth.clamp(motion.z, -MAX_CARRIED, MAX_CARRIED));
		state.setData(SOURCE, new Source(zombie.getId(), origin, zombie.yBodyRot, scale, push, motion, zombie.getUUID().getLeastSignificantBits()));
	}

	/**
	 * From the model, once it is posed: draws it from its ragdoll, or builds the ragdoll from this
	 * pose (on the zombie's own model, not its armour's). Returns whether the model is now posed by
	 * a ragdoll.
	 */
	public static boolean pose(HumanoidModel<?> model, LivingEntityRenderState state, boolean mainModel) {
		float[][] pose = state.getData(POSE);
		if (pose != null) {
			Ragdoll.apply(model, pose);
			return true;
		}
		Source source = state.getData(SOURCE);
		if (source == null || !mainModel || ACTIVE.containsKey(source.id())) {
			return false;
		}
		ACTIVE.put(source.id(), Ragdoll.create(model, source.origin(), source.bodyYaw(), source.scale(), source.push(), source.motion(), source.seed()));
		return false;
	}

	/** The ragdoll of this entity, if it has one (for tests). */
	public static Ragdoll get(int id) {
		return ACTIVE.get(id);
	}
}
