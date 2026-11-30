package io.github.trapnouz.deadwake.zombie;

import io.github.trapnouz.deadwake.Deadwake;
import io.github.trapnouz.deadwake.config.DeadwakeConfig;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.Optional;

/**
 * Where a zombie was hit, and what that does to it. Every hit sprays blood from the spot that was
 * struck. A killing blow to the head takes the head off; a hard hit to an arm can sever it, which
 * makes the zombie drop what it holds and hit more weakly. Head hits also stagger it briefly.
 */
public final class ZombieInjuries {
	public static final AttachmentType<Injuries> INJURIES = AttachmentRegistry.<Injuries>builder()
		.persistent(Injuries.CODEC)
		.syncWith(Injuries.STREAM_CODEC, AttachmentSyncPredicate.all())
		.initializer(() -> Injuries.NONE)
		.buildAndRegister(Deadwake.id("injuries"));

	/**
	 * The world direction (degrees, as atan2(x, z)) a dead zombie's body falls toward: away from the
	 * blow that killed it. Only needed while the corpse is on screen, so it isn't saved.
	 */
	public static final AttachmentType<Float> DEATH_FALL = AttachmentRegistry.<Float>builder()
		.syncWith(net.minecraft.network.codec.ByteBufCodecs.FLOAT, AttachmentSyncPredicate.all())
		.buildAndRegister(Deadwake.id("death_fall"));

	/** How long a dead zombie lies on the ground before it disappears (vanilla is 20). */
	public static final int CORPSE_TICKS = 80;

	private static final Identifier NO_LEFT_ARM_ID = Deadwake.id("missing_left_arm");
	private static final Identifier NO_RIGHT_ARM_ID = Deadwake.id("missing_right_arm");

	public enum Zone { HEAD, LEFT_ARM, RIGHT_ARM, BODY }

	private ZombieInjuries() {
	}

	public static void init() {
		// Loads the attachment type.
	}

	public static Injuries get(Zombie zombie) {
		return zombie.getAttachedOrElse(INJURIES, Injuries.NONE);
	}

	/** After a zombie survives a hit. */
	public static void afterDamage(LivingEntity entity, DamageSource source, float damage) {
		if (!(entity instanceof Zombie zombie) || !ZombieTweaks.isAffected(zombie) || damage <= 0
			|| !(zombie.level() instanceof ServerLevel level) || !DeadwakeConfig.get().zombieInjuries) {
			return;
		}
		Optional<Vec3> hit = hitPoint(zombie, source);
		Zone zone = hit.map(p -> zoneOf(zombie, p)).orElse(Zone.BODY);
		Vec3 at = hit.orElse(zombie.position().add(0, zombie.getBbHeight() * 0.6, 0));
		bleed(level, at, Mth.clamp((int) (damage * 2), 3, 14));
		if (hit.isPresent()) {
			WoundMarks.onHit(zombie, source, zone, at);
		}

		switch (zone) {
			case HEAD -> zombie.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 20, 3, false, false));
			case LEFT_ARM, RIGHT_ARM -> {
				Injuries injuries = get(zombie);
				boolean left = zone == Zone.LEFT_ARM;
				boolean alreadyGone = left ? injuries.noLeftArm() : injuries.noRightArm();
				double chance = Math.min(0.9, (damage - DeadwakeConfig.get().severMinDamage + 1) * 0.12);
				if (!alreadyGone && damage >= DeadwakeConfig.get().severMinDamage && zombie.getRandom().nextDouble() < chance) {
					severArm(level, zombie, left, at, pushDirection(zombie, source));
				}
			}
			default -> {
			}
		}
	}

	/** When a zombie dies: a killing blow to the head takes it off. */
	public static void afterDeath(LivingEntity entity, DamageSource source) {
		if (!(entity instanceof Zombie zombie) || !(zombie.level() instanceof ServerLevel level)) {
			return;
		}
		Vec3 push = pushDirection(zombie, source);
		zombie.setAttached(DEATH_FALL, (float) (Mth.atan2(push.x, push.z) * Mth.RAD_TO_DEG));
		if (!ZombieTweaks.isAffected(zombie) || !DeadwakeConfig.get().zombieInjuries) {
			return;
		}
		Optional<Vec3> hit = hitPoint(zombie, source);
		if (hit.isEmpty()) {
			return;
		}
		Vec3 at = hit.get();
		Zone zone = zoneOf(zombie, at);
		if (zone == Zone.HEAD) {
			decapitate(level, zombie, push);
		} else {
			bleed(level, at, 10);
			WoundMarks.onHit(zombie, source, zone, at);
		}
	}

	public static void decapitate(ServerLevel level, Zombie zombie) {
		decapitate(level, zombie, Vec3.directionFromRotation(0.0F, zombie.getYRot() + 180.0F));
	}

	public static void decapitate(ServerLevel level, Zombie zombie, Vec3 push) {
		Injuries injuries = get(zombie);
		if (injuries.headless()) {
			return;
		}
		zombie.setAttached(INJURIES, new Injuries(true, injuries.noLeftArm(), injuries.noRightArm()));
		Vec3 neck = zombie.position().add(0, zombie.getBbHeight() * 0.82, 0);
		bleed(level, neck, 16);
		level.sendParticles(new DustParticleOptions(0x6E0000, 2.0F), neck.x, neck.y + 0.2, neck.z, 8, 0.1, 0.3, 0.1, 0.05);
		level.playSound(null, neck.x, neck.y, neck.z, SoundEvents.SLIME_SQUISH, SoundSource.HOSTILE, 1.0F, 0.6F);
		// The helmet falls off with the head, and sometimes the head itself rolls away.
		ItemStack helmet = zombie.getItemBySlot(EquipmentSlot.HEAD);
		if (!helmet.isEmpty()) {
			zombie.spawnAtLocation(level, helmet.copy());
			zombie.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);
		}
		if (zombie.getRandom().nextFloat() < DeadwakeConfig.get().headDropChance) {
			zombie.spawnAtLocation(level, new ItemStack(Items.ZOMBIE_HEAD));
		}
		throwPart(level, zombie, BodyPartEntity.HEAD, neck, push, 0.3);
	}

	public static void severArm(ServerLevel level, Zombie zombie, boolean left, Vec3 at) {
		severArm(level, zombie, left, at, Vec3.directionFromRotation(0.0F, zombie.getYRot() + 180.0F));
	}

	public static void severArm(ServerLevel level, Zombie zombie, boolean left, Vec3 at, Vec3 push) {
		Injuries injuries = get(zombie);
		Injuries updated = left
			? new Injuries(injuries.headless(), true, injuries.noRightArm())
			: new Injuries(injuries.headless(), injuries.noLeftArm(), true);
		zombie.setAttached(INJURIES, updated);
		bleed(level, at, 20);
		level.playSound(null, at.x, at.y, at.z, SoundEvents.SLIME_SQUISH, SoundSource.HOSTILE, 1.0F, 0.8F);
		// The arm flies off to its own side as well as away from the blow.
		float yaw = zombie.yBodyRot * Mth.DEG_TO_RAD;
		Vec3 side = new Vec3(-Mth.cos(yaw), 0, -Mth.sin(yaw)).scale(left ? -1.0 : 1.0);
		throwPart(level, zombie, left ? BodyPartEntity.LEFT_ARM : BodyPartEntity.RIGHT_ARM,
			zombie.position().add(side.scale(0.35 * zombie.getScale())).add(0, zombie.getBbHeight() * 0.6, 0), push.add(side.scale(0.6)).normalize(), 0.22);
		// The arm takes whatever it was holding with it.
		EquipmentSlot slot = left == (zombie.getMainArm() == net.minecraft.world.entity.HumanoidArm.LEFT) ? EquipmentSlot.MAINHAND : EquipmentSlot.OFFHAND;
		ItemStack held = zombie.getItemBySlot(slot);
		if (!held.isEmpty()) {
			zombie.spawnAtLocation(level, held.copy());
			zombie.setItemSlot(slot, ItemStack.EMPTY);
		}
		AttributeInstance damage = zombie.getAttribute(Attributes.ATTACK_DAMAGE);
		if (damage != null) {
			Identifier id = left ? NO_LEFT_ARM_ID : NO_RIGHT_ARM_ID;
			damage.removeModifier(id);
			damage.addPermanentModifier(new AttributeModifier(id, -0.35, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
		}
	}

	/** Launches a severed part: away from the blow, up into the air, with a little randomness. */
	private static void throwPart(ServerLevel level, Zombie zombie, byte part, Vec3 at, Vec3 push, double up) {
		BodyPartEntity entity = BodyPartEntity.create(level, zombie, part);
		var random = zombie.getRandom();
		entity.snapTo(at.x, at.y - 0.15, at.z, random.nextFloat() * 360.0F, 0.0F);
		double speed = 0.12 + random.nextDouble() * 0.08;
		entity.setDeltaMovement(push.x * speed + (random.nextDouble() - 0.5) * 0.08, up + random.nextDouble() * 0.12,
			push.z * speed + (random.nextDouble() - 0.5) * 0.08);
		level.addFreshEntity(entity);
	}

	/** Horizontal unit vector pointing away from whatever dealt the damage (random if unknown). */
	public static Vec3 pushDirection(Zombie zombie, DamageSource source) {
		Vec3 from = source.getSourcePosition();
		if (source.getDirectEntity() instanceof Projectile projectile && projectile.getDeltaMovement().horizontalDistanceSqr() > 1.0E-4) {
			Vec3 motion = projectile.getDeltaMovement();
			return new Vec3(motion.x, 0, motion.z).normalize();
		}
		if (from != null) {
			Vec3 away = new Vec3(zombie.getX() - from.x, 0, zombie.getZ() - from.z);
			if (away.lengthSqr() > 1.0E-4) {
				return away.normalize();
			}
		}
		float angle = zombie.getRandom().nextFloat() * Mth.TWO_PI;
		return new Vec3(Mth.sin(angle), 0, Mth.cos(angle));
	}

	private static void bleed(ServerLevel level, Vec3 at, int amount) {
		level.sendParticles(new DustParticleOptions(0x8A0303, 1.3F), at.x, at.y, at.z, amount, 0.12, 0.12, 0.12, 0.02);
		level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.NETHER_WART_BLOCK.defaultBlockState()),
			at.x, at.y, at.z, Math.max(2, amount / 3), 0.08, 0.08, 0.08, 0.15);
	}

	/** Where the blow landed: where the projectile struck, or along the attacker's line of sight. */
	public static Optional<Vec3> hitPoint(Zombie zombie, DamageSource source) {
		Optional<Vec3> bullet = io.github.trapnouz.deadwake.gun.GunLogic.bulletHit(zombie);
		if (bullet.isPresent()) {
			return bullet;
		}
		Entity direct = source.getDirectEntity();
		AABB box = zombie.getBoundingBox().inflate(0.15);
		if (direct instanceof Projectile projectile) {
			Vec3 pos = projectile.position();
			Vec3 motion = projectile.getDeltaMovement();
			Optional<Vec3> clip = box.clip(pos.subtract(motion.scale(2)), pos.add(motion.scale(2)));
			return Optional.of(clip.orElse(new Vec3(Mth.clamp(pos.x, box.minX, box.maxX), Mth.clamp(pos.y, box.minY, box.maxY),
				Mth.clamp(pos.z, box.minZ, box.maxZ))));
		}
		if (direct instanceof LivingEntity attacker && direct == source.getEntity()) {
			Vec3 eye = attacker.getEyePosition();
			Vec3 end = eye.add(attacker.getLookAngle().scale(8));
			return box.clip(eye, end).or(() -> Optional.of(zombie.position().add(0, Mth.clamp(eye.y - zombie.getY(), 0.2, zombie.getBbHeight() - 0.1), 0)));
		}
		return Optional.empty();
	}

	/** Splits the body the way the model is built: head is the top quarter, arms beside the torso. */
	public static Zone zoneOf(Zombie zombie, Vec3 hit) {
		if (zombie instanceof io.github.trapnouz.deadwake.zombie.variant.CrawlerZombie) {
			// Lying flat: the head is at the front, the arms out to either side of it.
			float yaw = zombie.yBodyRot * Mth.DEG_TO_RAD;
			Vec3 offset = hit.subtract(zombie.position());
			double forward = offset.x * -Mth.sin(yaw) + offset.z * Mth.cos(yaw);
			double lateral = offset.dot(new Vec3(-Mth.cos(yaw), 0, -Mth.sin(yaw)));
			if (forward > 0.12 && Math.abs(lateral) < 0.22) {
				return Zone.HEAD;
			}
			if (forward > -0.1 && Math.abs(lateral) >= 0.22) {
				return lateral > 0 ? Zone.RIGHT_ARM : Zone.LEFT_ARM;
			}
			return Zone.BODY;
		}
		double h = (hit.y - zombie.getY()) / zombie.getBbHeight();
		if (h > 0.75) {
			return Zone.HEAD;
		}
		if (h > 0.37) {
			float yaw = zombie.yBodyRot * Mth.DEG_TO_RAD;
			// The zombie's right-hand direction for its body rotation.
			Vec3 right = new Vec3(-Mth.cos(yaw), 0, -Mth.sin(yaw));
			double lateral = hit.subtract(zombie.position()).dot(right) / zombie.getScale();
			if (lateral > 0.22) {
				return Zone.RIGHT_ARM;
			}
			if (lateral < -0.22) {
				return Zone.LEFT_ARM;
			}
		}
		return Zone.BODY;
	}
}
