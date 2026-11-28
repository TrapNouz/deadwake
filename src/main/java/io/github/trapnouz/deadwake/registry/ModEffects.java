package io.github.trapnouz.deadwake.registry;

import io.github.trapnouz.deadwake.Deadwake;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;

/**
 * Status effects used as on-screen indicators. They do nothing on their own; the infection system
 * keeps them in sync with the player's real state (so drinking milk can't cure you).
 */
public final class ModEffects {
	public static final Holder<MobEffect> INFECTED = register("infected", new IndicatorEffect(MobEffectCategory.HARMFUL, 0x5A7A2B));
	public static final Holder<MobEffect> BLEEDING = register("bleeding", new IndicatorEffect(MobEffectCategory.HARMFUL, 0x9E1B1B));
	public static final Holder<MobEffect> SCRATCHED = register("scratched", new IndicatorEffect(MobEffectCategory.HARMFUL, 0xC9853A));
	public static final Holder<MobEffect> LACERATED = register("lacerated", new IndicatorEffect(MobEffectCategory.HARMFUL, 0xB0402A));
	public static final Holder<MobEffect> BITTEN = register("bitten", new IndicatorEffect(MobEffectCategory.HARMFUL, 0x6B0F0F));

	private ModEffects() {
	}

	private static Holder<MobEffect> register(String name, MobEffect effect) {
		return Registry.registerForHolder(BuiltInRegistries.MOB_EFFECT, Deadwake.id(name), effect);
	}

	public static void init() {
	}

	private static final class IndicatorEffect extends MobEffect {
		private IndicatorEffect(MobEffectCategory category, int color) {
			super(category, color);
		}
	}
}
