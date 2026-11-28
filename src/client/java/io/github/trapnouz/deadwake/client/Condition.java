package io.github.trapnouz.deadwake.client;

import io.github.trapnouz.deadwake.config.DeadwakeConfig;
import io.github.trapnouz.deadwake.registry.ModEffects;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;

import java.util.List;

/** Player-facing text for wounds and infection: what it is, what it does, how to treat it. */
public final class Condition {
	/** The order rows appear in the HUD panel: most urgent first. */
	public static final List<Holder<MobEffect>> EFFECTS = List.of(
		ModEffects.INFECTED, ModEffects.BITTEN, ModEffects.BLEEDING, ModEffects.LACERATED, ModEffects.SCRATCHED);

	private Condition() {
	}

	public static boolean isOurs(Holder<MobEffect> effect) {
		return EFFECTS.contains(effect);
	}

	/** Short label shown in the panel, e.g. "Infected: Fever". */
	public static Component title(MobEffectInstance instance) {
		Holder<MobEffect> effect = instance.getEffect();
		if (effect.equals(ModEffects.INFECTED)) {
			return Component.translatable("condition.deadwake.infected." + stage(instance)).withStyle(ChatFormatting.DARK_GREEN);
		}
		ChatFormatting color = effect.equals(ModEffects.SCRATCHED) ? ChatFormatting.GOLD : ChatFormatting.RED;
		return effect.value().getDisplayName().copy().withStyle(color);
	}

	/** What the timer counts down to. */
	public static Component timerLabel(MobEffectInstance instance) {
		Holder<MobEffect> effect = instance.getEffect();
		if (effect.equals(ModEffects.INFECTED)) {
			return Component.translatable(instance.getAmplifier() >= 2 ? "condition.deadwake.timer.death" : "condition.deadwake.timer.worse");
		}
		if (effect.equals(ModEffects.BLEEDING)) {
			return Component.translatable("condition.deadwake.timer.bleeding");
		}
		return Component.translatable("condition.deadwake.timer.closes");
	}

	/** What to do about it. */
	public static Component hint(MobEffectInstance instance) {
		Holder<MobEffect> effect = instance.getEffect();
		String key;
		if (effect.equals(ModEffects.INFECTED)) {
			key = "condition.deadwake.hint.infected." + stage(instance);
		} else if (effect.equals(ModEffects.BITTEN)) {
			key = "condition.deadwake.hint.bitten";
		} else if (effect.equals(ModEffects.BLEEDING)) {
			key = "condition.deadwake.hint.bleeding";
		} else if (effect.equals(ModEffects.LACERATED)) {
			key = "condition.deadwake.hint.lacerated";
		} else {
			key = "condition.deadwake.hint.scratched";
		}
		return Component.translatable(key).withStyle(ChatFormatting.GRAY);
	}

	/** Longer description for the inventory tooltip. */
	public static Component description(MobEffectInstance instance) {
		Holder<MobEffect> effect = instance.getEffect();
		DeadwakeConfig config = DeadwakeConfig.get();
		if (effect.equals(ModEffects.INFECTED)) {
			return Component.translatable("condition.deadwake.desc.infected." + stage(instance)).withStyle(ChatFormatting.WHITE);
		}
		if (effect.equals(ModEffects.SCRATCHED)) {
			return Component.translatable("condition.deadwake.desc.scratched", percent(config.scratchInfectionChance)).withStyle(ChatFormatting.WHITE);
		}
		if (effect.equals(ModEffects.LACERATED)) {
			return Component.translatable("condition.deadwake.desc.lacerated", percent(config.lacerationInfectionChance)).withStyle(ChatFormatting.WHITE);
		}
		if (effect.equals(ModEffects.BITTEN)) {
			return Component.translatable("condition.deadwake.desc.bitten").withStyle(ChatFormatting.WHITE);
		}
		return Component.translatable("condition.deadwake.desc.bleeding").withStyle(ChatFormatting.WHITE);
	}

	private static String stage(MobEffectInstance instance) {
		return switch (instance.getAmplifier()) {
			case 0 -> "fever";
			case 1 -> "sickness";
			default -> "terminal";
		};
	}

	private static String percent(double chance) {
		return Math.round(chance * 100) + "%";
	}
}
