package io.github.trapnouz.deadwake.zombie;

import io.github.trapnouz.deadwake.Deadwake;
import io.github.trapnouz.deadwake.config.DeadwakeConfig;
import io.github.trapnouz.deadwake.spawn.ZombieSpawner;
import net.minecraft.core.Holder;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.zombie.Drowned;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.entity.EntityTypeTest;

/**
 * Zombies deep underground are far more dangerous: faster, harder hitting and tougher. The bonus
 * is applied while a zombie is in a cave and removed when it comes back up to the surface.
 */
public final class CaveZombies {
	public static final Identifier SPEED_ID = Deadwake.id("cave_speed");
	public static final Identifier DAMAGE_ID = Deadwake.id("cave_damage");
	public static final Identifier HEALTH_ID = Deadwake.id("cave_health");

	private CaveZombies() {
	}

	/**
	 * How dangerous a zombie is, for its health bar: the day tier (1-5), plus {@link #CAVE_THREAT_BIT}
	 * while it has the cave boost.
	 */
	public static final net.fabricmc.fabric.api.attachment.v1.AttachmentType<Integer> THREAT =
		net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry.<Integer>builder()
			.syncWith(net.minecraft.network.codec.ByteBufCodecs.VAR_INT, net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate.all())
			.buildAndRegister(Deadwake.id("threat"));
	public static final int CAVE_THREAT_BIT = 8;

	/** Registers the synced threat attachment at startup, before any player connects. */
	public static void init() {
	}

	public static void onLevelTick(ServerLevel level) {
		if (level.dimension() != Level.OVERWORLD || level.getGameTime() % 20 != 7) {
			return;
		}
		DeadwakeConfig config = DeadwakeConfig.get();
		int tier = io.github.trapnouz.deadwake.difficulty.DayTracker.getTierIndex(
			io.github.trapnouz.deadwake.difficulty.DayTracker.getDay(level.getServer())) + 1;
		for (Zombie zombie : level.getEntities(EntityTypeTest.forClass(Zombie.class), ZombieTweaks::isAffected)) {
			update(level, zombie, ZombieSpawner.isUnderground(level, zombie.blockPosition(), config.caveDepth), config);
			int threat = tier + (isCaveZombie(zombie) ? CAVE_THREAT_BIT : 0);
			Integer old = zombie.getAttached(THREAT);
			if (old == null || old != threat) {
				zombie.setAttached(THREAT, threat);
			}
		}
	}

	public static boolean isCaveZombie(Zombie zombie) {
		AttributeInstance damage = zombie.getAttribute(Attributes.ATTACK_DAMAGE);
		return damage != null && damage.hasModifier(DAMAGE_ID);
	}

	/**
	 * A mob's real walking speed grows with the square of its speed stat (the stat is applied twice),
	 * so "2x faster" needs the stat raised by the square root of 2.
	 */
	public static double speedModifier(DeadwakeConfig config) {
		return Math.sqrt(Math.max(0.0, config.caveSpeedMultiplier)) - 1.0;
	}

	private static void update(ServerLevel level, Zombie zombie, boolean underground, DeadwakeConfig config) {
		if (underground && isCaveZombie(zombie) && !(zombie instanceof Drowned)) {
			// Keeps zombies saved with an older boost in line with the current setting.
			AttributeInstance speed = zombie.getAttribute(Attributes.MOVEMENT_SPEED);
			var modifier = speed == null ? null : speed.getModifier(SPEED_ID);
			if (modifier != null && Math.abs(modifier.amount() - speedModifier(config)) > 1.0E-6) {
				add(zombie, Attributes.MOVEMENT_SPEED, SPEED_ID, speedModifier(config));
			}
		}
		if (underground == isCaveZombie(zombie)) {
			return;
		}
		boolean wasAtFullHealth = zombie.getHealth() >= zombie.getMaxHealth() - 0.01F;
		if (underground) {
			if (!(zombie instanceof Drowned)) {
				add(zombie, Attributes.MOVEMENT_SPEED, SPEED_ID, speedModifier(config));
			}
			add(zombie, Attributes.ATTACK_DAMAGE, DAMAGE_ID, config.caveDamageMultiplier - 1.0);
			add(zombie, Attributes.MAX_HEALTH, HEALTH_ID, config.caveHealthMultiplier - 1.0);
			if (wasAtFullHealth) {
				zombie.setHealth(zombie.getMaxHealth());
			}
		} else {
			remove(zombie, Attributes.MOVEMENT_SPEED, SPEED_ID);
			remove(zombie, Attributes.ATTACK_DAMAGE, DAMAGE_ID);
			remove(zombie, Attributes.MAX_HEALTH, HEALTH_ID);
			if (zombie.getHealth() > zombie.getMaxHealth()) {
				zombie.setHealth(zombie.getMaxHealth());
			}
		}
	}

	private static void add(Zombie zombie, Holder<Attribute> attribute, Identifier id, double amount) {
		AttributeInstance instance = zombie.getAttribute(attribute);
		if (instance != null) {
			instance.removeModifier(id);
			// Multiplies the zombie's final value (after the day tier), e.g. 1.0 = twice as much.
			instance.addPermanentModifier(new AttributeModifier(id, amount, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
		}
	}

	private static void remove(Zombie zombie, Holder<Attribute> attribute, Identifier id) {
		AttributeInstance instance = zombie.getAttribute(attribute);
		if (instance != null) {
			instance.removeModifier(id);
		}
	}
}
