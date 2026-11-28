package io.github.trapnouz.deadwake.infection;

import io.github.trapnouz.deadwake.Deadwake;
import io.github.trapnouz.deadwake.config.DeadwakeConfig;
import io.github.trapnouz.deadwake.difficulty.DayTracker;
import io.github.trapnouz.deadwake.registry.ModDamageTypes;
import io.github.trapnouz.deadwake.registry.ModEffects;
import io.github.trapnouz.deadwake.zombie.ZombieTweaks;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;

/**
 * Wounds, bleeding and the zombie infection.
 * <p>
 * A zombie hit can leave a scratch, a laceration (bleeds) or a bite (bleeds, always infects).
 * An infection runs through incubation, fever, sickness and a terminal stage, then kills.
 * Cures get harder the further it has gone (see {@link io.github.trapnouz.deadwake.item.MedicalItem}).
 */
public final class InfectionManager {
	public static final AttachmentType<InfectionData> DATA = AttachmentRegistry.<InfectionData>builder()
		.persistent(InfectionData.CODEC)
		.initializer(() -> InfectionData.HEALTHY)
		.buildAndRegister(Deadwake.id("infection"));

	/** Symptom effects are refreshed every second with this duration so they fade soon after a cure. */
	private static final int SYMPTOM_DURATION = 50;

	private InfectionManager() {
	}

	public static void init() {
		// Loads the attachment type.
	}

	public static InfectionData get(ServerPlayer player) {
		return player.getAttachedOrElse(DATA, InfectionData.HEALTHY);
	}

	public static void set(ServerPlayer player, InfectionData data) {
		if (data.equals(InfectionData.HEALTHY)) {
			player.removeAttached(DATA);
		} else {
			player.setAttached(DATA, data);
		}
	}

	// ---------------------------------------------------------------- wounds

	/** Called after any living entity takes damage. */
	public static void afterDamage(LivingEntity entity, DamageSource source, float damageTaken) {
		if (!(entity instanceof ServerPlayer player) || damageTaken <= 0.0F || !player.isAlive()) {
			return;
		}
		DeadwakeConfig config = DeadwakeConfig.get();
		if (!config.infectionEnabled || player.isCreative() || player.isSpectator()) {
			return;
		}
		// Only melee hits from our zombies (not arrows, explosions, etc.).
		if (source.getDirectEntity() == null || source.getDirectEntity() != source.getEntity()
			|| !ZombieTweaks.isAffected(source.getEntity())) {
			return;
		}
		RandomSource random = player.getRandom();
		double armor = Math.min(20, player.getArmorValue());
		double heavyProtection = 1.0 - armor / 25.0;  // up to 80% fewer scratches and lacerations
		double biteProtection = 1.0 - armor / 50.0;   // up to 40% fewer bites
		double biteChance = DayTracker.getTier(player.level().getServer()).biteChance * biteProtection;
		double lacerationChance = config.lacerationChance * heavyProtection;
		double scratchChance = config.scratchChance * heavyProtection;

		double roll = random.nextDouble();
		InfectionData data = get(player);
		if (roll < biteChance) {
			player.sendOverlayMessage(Component.literal("You've been bitten!").withStyle(ChatFormatting.DARK_RED, ChatFormatting.BOLD));
			data = infect(data).withBleedTicks(Math.max(data.bleedTicks(), config.biteBleedTicks))
				.withWound(InfectionData.BITE, config.woundOpenTicks);
		} else if (roll < biteChance + lacerationChance) {
			player.sendOverlayMessage(Component.literal("A zombie tore into you. You're bleeding.").withStyle(ChatFormatting.RED));
			data = data.withBleedTicks(Math.max(data.bleedTicks(), config.lacerationBleedTicks))
				.withWound(Math.max(data.wound(), InfectionData.LACERATION), config.woundOpenTicks);
			if (random.nextDouble() < config.lacerationInfectionChance) {
				data = infect(data);
			}
		} else if (roll < biteChance + lacerationChance + scratchChance) {
			player.sendOverlayMessage(Component.literal("You were scratched.").withStyle(ChatFormatting.GOLD));
			data = data.withWound(Math.max(data.wound(), InfectionData.SCRATCH), config.woundOpenTicks);
			if (random.nextDouble() < config.scratchInfectionChance) {
				data = infect(data);
			}
		} else {
			return;
		}
		set(player, data);
		syncIndicators(player, data);
	}

	private static InfectionData infect(InfectionData data) {
		return data.infected() ? data : data.withInfection(true, 0);
	}

	// ---------------------------------------------------------------- ticking

	public static void onServerTick(MinecraftServer server) {
		if (server.getTickCount() % 20 != 0) {
			return;
		}
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			if (player.isAlive() && player.hasAttached(DATA)) {
				tickPlayer(player, 20);
			}
		}
	}

	private static void tickPlayer(ServerPlayer player, int elapsed) {
		InfectionData data = get(player);
		if (player.isCreative() || player.isSpectator() || !(player.level() instanceof ServerLevel level)) {
			syncIndicators(player, data);
			return;
		}
		DeadwakeConfig config = DeadwakeConfig.get();

		// Bleeding: lose a point of health every few seconds until it stops or is bandaged.
		if (data.bleedTicks() > 0) {
			int before = data.bleedTicks();
			int after = Math.max(0, before - elapsed);
			data = data.withBleedTicks(after);
			if (before / config.bleedDamageInterval != after / config.bleedDamageInterval || after == 0) {
				set(player, data);
				player.hurtServer(level, ModDamageTypes.source(level, ModDamageTypes.BLEEDING), 1.0F);
				if (!player.isAlive()) {
					return;
				}
				data = get(player);
			}
			if (data.bleedTicks() == 0) {
				player.sendOverlayMessage(Component.literal("The bleeding has stopped.").withStyle(ChatFormatting.GRAY));
			}
		}

		// Open wounds close by themselves after a while; after that, disinfectant can't reach them.
		if (data.wound() != InfectionData.NO_WOUND) {
			data = data.withWound(data.wound(), data.woundTicks() - elapsed);
			if (data.wound() == InfectionData.NO_WOUND) {
				player.sendOverlayMessage(Component.literal("Your wound has closed up.").withStyle(ChatFormatting.GRAY));
			}
		}

		if (data.infected()) {
			data = data.withTicks(data.ticks() + elapsed);
			InfectionStage stage = data.stage();
			if (stage.ordinal() > data.shownStage()) {
				data = data.withShownStage(stage.ordinal());
				announce(player, stage);
			}
			set(player, data);
			applySymptoms(player, level, stage, data);
			if (!player.isAlive()) {
				return;
			}
			if (data.ticks() >= config.infectionDeathTicks) {
				player.hurtServer(level, ModDamageTypes.source(level, ModDamageTypes.INFECTION), Float.MAX_VALUE);
				return;
			}
		} else {
			set(player, data);
		}
		syncIndicators(player, data);
	}

	private static void announce(ServerPlayer player, InfectionStage stage) {
		Component message = switch (stage) {
			case FEVER -> Component.literal("You feel feverish. Something is wrong.").withStyle(ChatFormatting.GOLD);
			case SICKNESS -> Component.literal("You feel terrible. The infection is spreading.").withStyle(ChatFormatting.RED);
			case TERMINAL -> Component.literal("You can feel it in your blood. You don't have long.").withStyle(ChatFormatting.DARK_RED);
			default -> null;
		};
		if (message != null) {
			player.sendSystemMessage(message);
		}
	}

	private static void applySymptoms(ServerPlayer player, ServerLevel level, InfectionStage stage, InfectionData data) {
		RandomSource random = player.getRandom();
		switch (stage) {
			case FEVER -> {
				symptom(player, MobEffects.HUNGER, 0);
				if (random.nextInt(45) == 0) {
					player.addEffect(new MobEffectInstance(MobEffects.NAUSEA, 140, 0, false, false, false));
				}
			}
			case SICKNESS -> {
				symptom(player, MobEffects.HUNGER, 0);
				symptom(player, MobEffects.WEAKNESS, 0);
				symptom(player, MobEffects.SLOWNESS, 0);
				if (random.nextInt(30) == 0) {
					player.addEffect(new MobEffectInstance(MobEffects.NAUSEA, 160, 0, false, false, false));
				}
			}
			case TERMINAL -> {
				symptom(player, MobEffects.HUNGER, 1);
				symptom(player, MobEffects.WEAKNESS, 1);
				symptom(player, MobEffects.SLOWNESS, 1);
				symptom(player, MobEffects.MINING_FATIGUE, 0);
				if (random.nextInt(20) == 0) {
					player.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 100, 0, false, false, false));
				}
				// Slow health drain: one point every 10 seconds.
				if ((data.ticks() / 20) % 10 == 0) {
					player.hurtServer(level, ModDamageTypes.source(level, ModDamageTypes.INFECTION), 1.0F);
				}
			}
			default -> {
			}
		}
	}

	private static void symptom(ServerPlayer player, Holder<MobEffect> effect, int amplifier) {
		player.addEffect(new MobEffectInstance(effect, SYMPTOM_DURATION, amplifier, true, false, false));
	}

	/**
	 * Keeps the on-screen indicator effects matching the real state. The Infected icon only shows
	 * once symptoms start, so an incubating infection stays hidden.
	 */
	public static void syncIndicators(ServerPlayer player, InfectionData data) {
		boolean showInfected = data.stage().ordinal() >= InfectionStage.FEVER.ordinal();
		int amplifier = Math.max(0, data.stage().ordinal() - InfectionStage.FEVER.ordinal());
		MobEffectInstance current = player.getEffect(ModEffects.INFECTED);
		// The Infected timer shows how long until it gets worse (or, when terminal, until death).
		indicator(player, ModEffects.INFECTED, showInfected, ticksToNextStage(data), amplifier);

		// Bleeding and open wounds carry real timers, so the effect icons count down.
		indicator(player, ModEffects.BLEEDING, data.bleedTicks() > 0, data.bleedTicks(), 0);
		indicator(player, ModEffects.SCRATCHED, data.wound() == InfectionData.SCRATCH, data.woundTicks(), 0);
		indicator(player, ModEffects.LACERATED, data.wound() == InfectionData.LACERATION, data.woundTicks(), 0);
		indicator(player, ModEffects.BITTEN, data.wound() == InfectionData.BITE, data.woundTicks(), 0);
	}

	/** Ticks until the infection gets worse (or kills, when terminal). */
	public static int ticksToNextStage(InfectionData data) {
		DeadwakeConfig config = DeadwakeConfig.get();
		int next = switch (data.stage()) {
			case HEALTHY -> 0;
			case INCUBATING -> config.infectionFeverStartTicks;
			case FEVER -> config.infectionSicknessStartTicks;
			case SICKNESS -> config.infectionTerminalStartTicks;
			default -> config.infectionDeathTicks;
		};
		return Math.max(0, next - data.ticks());
	}

	/** Shows, refreshes or removes one indicator effect so its timer matches the real state. */
	private static void indicator(ServerPlayer player, Holder<MobEffect> effect, boolean active, int duration, int amplifier) {
		MobEffectInstance current = player.getEffect(effect);
		if (!active || duration <= 0) {
			if (current != null) {
				player.removeEffect(effect);
			}
			return;
		}
		if (current == null || current.getAmplifier() != amplifier || Math.abs(current.getDuration() - duration) > 30) {
			player.removeEffect(effect);
			player.forceAddEffect(new MobEffectInstance(effect, duration, amplifier, false, false, true), null);
		}
	}

	/** Natural health regeneration stops while bleeding and from the sickness stage on. */
	public static boolean blocksNaturalRegen(ServerPlayer player) {
		if (!player.hasAttached(DATA)) {
			return false;
		}
		InfectionData data = get(player);
		return data.bleedTicks() > 0 || data.stage().ordinal() >= InfectionStage.SICKNESS.ordinal();
	}

	// ---------------------------------------------------------------- treatment

	/** Stops bleeding. Returns true if the player was bleeding. */
	public static boolean stopBleeding(ServerPlayer player) {
		InfectionData data = get(player);
		boolean wasBleeding = data.bleedTicks() > 0;
		data = data.withBleedTicks(0);
		set(player, data);
		syncIndicators(player, data);
		return wasBleeding;
	}

	/** Disinfects an open wound so it no longer shows. */
	public static void cleanWound(ServerPlayer player) {
		InfectionData data = get(player).withWound(InfectionData.NO_WOUND, 0);
		set(player, data);
		syncIndicators(player, data);
	}

	/** Removes the infection entirely. */
	public static void cure(ServerPlayer player) {
		InfectionData data = get(player).withInfection(false, 0).withWound(InfectionData.NO_WOUND, 0);
		set(player, data);
		syncIndicators(player, data);
		player.removeEffect(MobEffects.HUNGER);
		player.removeEffect(MobEffects.WEAKNESS);
		player.removeEffect(MobEffects.SLOWNESS);
		player.removeEffect(MobEffects.MINING_FATIGUE);
		player.removeEffect(MobEffects.DARKNESS);
		player.removeEffect(MobEffects.NAUSEA);
	}

	/** Pushes the infection back to the start of the fever stage. */
	public static void setBackToFever(ServerPlayer player) {
		InfectionData data = get(player).withInfection(true, DeadwakeConfig.get().infectionFeverStartTicks);
		set(player, data);
		player.removeEffect(MobEffects.WEAKNESS);
		player.removeEffect(MobEffects.SLOWNESS);
		syncIndicators(player, data);
	}

	/** Infects a player directly (used by /deadwake infect). */
	public static void forceInfect(ServerPlayer player, int ticks) {
		InfectionData data = get(player).withInfection(true, Math.max(0, ticks));
		set(player, data);
		syncIndicators(player, data);
	}

	public static void forceBleed(ServerPlayer player, int ticks) {
		InfectionData data = get(player).withBleedTicks(ticks);
		set(player, data);
		syncIndicators(player, data);
	}

	/** Infection state is not carried over to a respawned player. */
	public static void onRespawn(ServerPlayer newPlayer) {
		newPlayer.removeAttached(DATA);
		newPlayer.removeEffect(ModEffects.INFECTED);
		newPlayer.removeEffect(ModEffects.BLEEDING);
	}
}
