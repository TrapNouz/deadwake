package io.github.trapnouz.deadwake.noise;

import io.github.trapnouz.deadwake.config.DeadwakeConfig;
import io.github.trapnouz.deadwake.spawn.WanderingHordes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Gunshots from any mod's guns are very loud. Guns are recognised without knowing the mod, two ways:
 * <ul>
 * <li>a sound from a mod, played right by a player, whose name says it's a shot ("rifle.shoot",
 * "gunshot", "pistol_fire"...), but not a reload, a dry click or an ambient sound;</li>
 * <li>a projectile from a mod fired by a player that isn't an arrow, a bolt or something thrown
 * (the bullet entities many gun mods use).</li>
 * </ul>
 * A shot alerts every idle zombie in a wide radius, raises how many may be around the players who
 * heard it, and pulls a nearby wandering horde toward it.
 */
public final class Gunfire {
	private static final Set<String> SHOT_WORDS = Set.of("shoot", "shot", "shots", "fire", "firing", "fired", "gun", "gunshot", "gunfire",
		"rifle", "pistol", "revolver", "shotgun", "smg", "sniper", "bang", "blast", "discharge", "muzzle");
	private static final Set<String> QUIET_WORDS = Set.of("ambient", "extinguish", "crackle", "step", "idle", "reload", "reloading", "equip",
		"dry", "empty", "click", "inspect", "holster", "draw", "unholster", "cock", "bolt_back", "magazine", "mag", "aim", "ads", "hit",
		"impact", "ricochet", "whizz", "flyby", "shell", "casing");
	private static final Set<String> QUIET_PROJECTILES = Set.of("arrow", "bolt", "spear", "javelin", "throw", "thrown", "potion", "egg",
		"pearl", "snowball", "hook", "fishing", "boomerang", "dart", "knife", "star", "shuriken", "grenade_pin");

	/** A gun sound often comes with a bullet entity: count one shot per player every few ticks. */
	private static final Map<UUID, Long> LAST_SHOT = new HashMap<>();

	private Gunfire() {
	}

	/** Whether a sound's name reads like a gunshot from a mod. */
	public static boolean isGunSound(Identifier id) {
		String ns = id.getNamespace();
		if (ns.equals("minecraft") || ns.equals("deadwake")) {
			return false;
		}
		String[] words = id.getPath().toLowerCase(java.util.Locale.ROOT).split("[._/\\-]");
		boolean shot = false;
		for (String word : words) {
			if (QUIET_WORDS.contains(word)) {
				return false;
			}
			shot |= SHOT_WORDS.contains(word) || word.endsWith("shot") || word.endsWith("gunfire");
		}
		return shot;
	}

	/** Whether a projectile is a mod's bullet rather than an arrow or something thrown. */
	public static boolean isBullet(Entity entity) {
		return isBulletType(BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()));
	}

	public static boolean isBulletType(Identifier id) {
		if (id.getNamespace().equals("minecraft") || id.getNamespace().equals("deadwake")) {
			return false;
		}
		for (String word : id.getPath().toLowerCase(java.util.Locale.ROOT).split("[._/\\-]")) {
			if (QUIET_PROJECTILES.contains(word)) {
				return false;
			}
		}
		return true;
	}

	/** Called for every sound the server plays. */
	public static void onSound(ServerLevel level, @Nullable Entity except, @Nullable Entity source, double x, double y, double z, Identifier id) {
		if (!isGunSound(id)) {
			return;
		}
		ServerPlayer shooter = source instanceof ServerPlayer p ? p : except instanceof ServerPlayer p ? p : null;
		if (shooter == null) {
			// Mods usually play it at the gun: the shooter is whoever stands right there.
			for (ServerPlayer player : level.players()) {
				if (player.distanceToSqr(x, y, z) < 16.0) {
					shooter = player;
					break;
				}
			}
		}
		if (shooter != null) {
			shot(level, shooter, new Vec3(x, y, z));
		}
	}

	/** Called when an entity is added to a level. */
	public static void onEntityLoad(Entity entity, ServerLevel level) {
		if (entity instanceof Projectile projectile && entity.tickCount == 0 && projectile.getOwner() instanceof ServerPlayer shooter
			&& isBullet(entity)) {
			shot(level, shooter, shooter.getEyePosition());
		}
	}

	/** A shot fired at {@code at}: loud for a long way round. */
	public static void shot(ServerLevel level, ServerPlayer shooter, Vec3 at) {
		long now = level.getGameTime();
		Long last = LAST_SHOT.put(shooter.getUUID(), now);
		if (last != null && now - last < 3 && now >= last) {
			return;
		}
		DeadwakeConfig config = DeadwakeConfig.get();
		NoiseSystem.loudNoise(level, at, config.gunshotNoiseRadius, 0.12);
		WanderingHordes.attract(level, at, config.gunshotHordeRange);
	}

	public static void clear() {
		LAST_SHOT.clear();
	}
}
