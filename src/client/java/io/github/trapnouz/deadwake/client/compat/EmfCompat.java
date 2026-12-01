package io.github.trapnouz.deadwake.client.compat;

import io.github.trapnouz.deadwake.Deadwake;
import io.github.trapnouz.deadwake.client.ragdoll.Ragdolls;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.world.entity.monster.zombie.Zombie;

import java.util.function.Function;

/**
 * Entity Model Features (and packs that use it, like Fresh Animations) animates zombies with its own
 * models, and skips posing far-away mobs on some frames (its level of detail). Either would stop a
 * dying zombie's ragdoll from being built or drawn, so while a zombie goes down as a ragdoll EMF is
 * asked to draw it with the plain model and leave its pose alone. Living zombies keep EMF's look and
 * animations. Done through reflection, so Deadwake needs nothing from EMF to build or run.
 */
public final class EmfCompat {
	private EmfCompat() {
	}

	public static void init() {
		if (!FabricLoader.getInstance().isModLoaded("entity_model_features")) {
			return;
		}
		try {
			Class<?> api = Class.forName("traben.entity_model_features.EMFAnimationApi");
			Function<Object, Boolean> ragdolling = EmfCompat::isRagdolling;
			api.getMethod("registerVanillaModelCondition", Function.class).invoke(null, ragdolling);
			api.getMethod("registerPauseCondition", Function.class).invoke(null, ragdolling);
			Deadwake.LOGGER.info("Entity Model Features found: dying zombies are drawn as ragdolls with the plain model");
		} catch (ReflectiveOperationException | RuntimeException e) {
			Deadwake.LOGGER.warn("Couldn't set up Entity Model Features compatibility; ragdolls may not show on EMF-animated zombies", e);
		}
	}

	/** EMF hands over its entity (Minecraft's own entity, wearing EMF's interface). */
	public static boolean isRagdolling(Object entity) {
		return entity instanceof Zombie zombie && zombie.deathTime > 0 && Ragdolls.handles(zombie);
	}
}
