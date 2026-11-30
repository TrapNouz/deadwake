package io.github.trapnouz.deadwake.zombie;

import io.github.trapnouz.deadwake.Deadwake;
import io.github.trapnouz.deadwake.config.DeadwakeConfig;
import io.github.trapnouz.deadwake.difficulty.DayTracker;
import net.minecraft.core.Holder;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.zombie.Drowned;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.entity.monster.zombie.ZombifiedPiglin;
import net.minecraft.world.level.entity.EntityTypeTest;
import io.github.trapnouz.deadwake.zombie.variant.ZombieKind;

/**
 * Applies the current difficulty tier's stats to zombies with attribute modifiers.
 * Modifiers use fixed IDs, so re-applying replaces instead of stacking.
 */
public final class ZombieTweaks {
	private static final double VANILLA_SPEED = 0.23;
	private static final double VANILLA_HEALTH = 20.0;
	private static final double VANILLA_DAMAGE = 3.0;

	public static final Identifier SPEED_ID = Deadwake.id("tier_speed");
	public static final Identifier HEALTH_ID = Deadwake.id("tier_health");
	public static final Identifier DAMAGE_ID = Deadwake.id("tier_damage");
	public static final Identifier REINFORCEMENT_ID = Deadwake.id("tier_reinforcements");
	public static final Identifier HORDE_FOLLOW_ID = Deadwake.id("horde_follow_range");
	public static final Identifier NIGHT_SPEED_ID = Deadwake.id("night_speed");
	public static final Identifier NIGHT_DAMAGE_ID = Deadwake.id("night_damage");

	private ZombieTweaks() {
	}

	/** Zombies this mod changes: zombies, husks, zombie villagers and drowned, but not zombified piglins. */
	public static boolean isAffected(Entity entity) {
		return entity instanceof Zombie && !(entity instanceof ZombifiedPiglin);
	}

	public static void onEntityLoad(Entity entity, ServerLevel level) {
		if (isAffected(entity)) {
			apply((Zombie) entity, DayTracker.getTier(level.getServer()));
			applyNight((Zombie) entity, DayTracker.nightStrength(level.getServer()));
		}
	}

	public static void apply(Zombie zombie, DeadwakeConfig.Tier tier) {
		boolean wasAtFullHealth = zombie.getHealth() >= zombie.getMaxHealth() - 0.01F;

		// Crawlers, runners and sburgs are scaled from the day's walker. Real speed goes with the
		// square of the speed stat, so the stat takes the square root of the speed multiplier.
		ZombieKind kind = ZombieKind.of(zombie);
		// Drowned keep their vanilla swim speed so they still work in water.
		if (!(zombie instanceof Drowned)) {
			set(zombie, Attributes.MOVEMENT_SPEED, SPEED_ID, tier.speed * Math.sqrt(kind.realSpeed()) - VANILLA_SPEED, AttributeModifier.Operation.ADD_VALUE);
		}
		set(zombie, Attributes.MAX_HEALTH, HEALTH_ID, tier.health * kind.health() - VANILLA_HEALTH, AttributeModifier.Operation.ADD_VALUE);
		set(zombie, Attributes.ATTACK_DAMAGE, DAMAGE_ID, tier.damage * kind.damage() - VANILLA_DAMAGE, AttributeModifier.Operation.ADD_VALUE);
		// Only walkers call for help (or a sburg could summon more sburgs).
		set(zombie, Attributes.SPAWN_REINFORCEMENTS_CHANCE, REINFORCEMENT_ID, kind == ZombieKind.WALKER ? tier.reinforcementScale - 1.0 : -1.0,
			AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);

		if (wasAtFullHealth) {
			zombie.setHealth(zombie.getMaxHealth());
		} else if (zombie.getHealth() > zombie.getMaxHealth()) {
			zombie.setHealth(zombie.getMaxHealth());
		}
	}

	/**
	 * After dark every zombie is a little quicker and hits a little harder; {@code night} runs from 0
	 * (daylight) to 1 (night), fading in at dusk and out at dawn.
	 */
	public static void applyNight(Zombie zombie, double night) {
		DeadwakeConfig config = DeadwakeConfig.get();
		double speed = 1.0 + (config.nightSpeedMultiplier - 1.0) * night;
		if (!(zombie instanceof Drowned)) {
			set(zombie, Attributes.MOVEMENT_SPEED, NIGHT_SPEED_ID, Math.sqrt(speed) - 1.0, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
		}
		set(zombie, Attributes.ATTACK_DAMAGE, NIGHT_DAMAGE_ID, (config.nightDamageMultiplier - 1.0) * night,
			AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
	}

	public static void makeHordeMember(Zombie zombie) {
		set(zombie, Attributes.FOLLOW_RANGE, HORDE_FOLLOW_ID, DeadwakeConfig.get().hordeFollowRangeBonus,
			AttributeModifier.Operation.ADD_VALUE);
	}

	private static void set(Zombie zombie, Holder<Attribute> attribute, Identifier id, double amount,
							AttributeModifier.Operation operation) {
		AttributeInstance instance = zombie.getAttribute(attribute);
		if (instance == null) {
			return;
		}
		instance.removeModifier(id);
		if (amount != 0.0) {
			instance.addPermanentModifier(new AttributeModifier(id, amount, operation));
		}
	}

	/** Re-applies the current tier to every loaded zombie (called when the tier changes). */
	public static void refreshAll(MinecraftServer server) {
		DeadwakeConfig.Tier tier = DayTracker.getTier(server);
		double night = DayTracker.nightStrength(server);
		for (ServerLevel level : server.getAllLevels()) {
			for (Zombie zombie : level.getEntities(EntityTypeTest.forClass(Zombie.class), ZombieTweaks::isAffected)) {
				apply(zombie, tier);
				applyNight(zombie, night);
			}
		}
	}
}
