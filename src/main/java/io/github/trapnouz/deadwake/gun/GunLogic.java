package io.github.trapnouz.deadwake.gun;

import io.github.trapnouz.deadwake.config.DeadwakeConfig;
import io.github.trapnouz.deadwake.noise.NoiseSystem;
import io.github.trapnouz.deadwake.registry.ModDamageTypes;
import io.github.trapnouz.deadwake.spawn.WanderingHordes;
import net.fabricmc.fabric.api.tag.convention.v2.ConventionalBlockTags;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.stats.Stats;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Server side shooting and reloading. Shots are loud: every zombie within the gun's noise radius
 * comes to look, wandering hordes turn toward it, and the area round the shooter stays stirred up.
 */
public final class GunLogic {
	private static final Map<UUID, Long> LAST_SHOT = new HashMap<>();
	/** Player to the hotbar slot of the gun they are reloading. */
	private static final Map<UUID, Integer> RELOADING = new HashMap<>();
	private static final List<Delayed> DELAYED = new ArrayList<>();

	/** Something that happens a few ticks after a shot: a pump or bolt sound, or casings flying out. */
	private record Delayed(long tick, UUID player, String sound, boolean eject, boolean shotgun) {
	}

	private GunLogic() {
	}

	// ---------------------------------------------------------------- firing

	public static void fire(ServerPlayer player, float yRot, float xRot) {
		ItemStack stack = player.getMainHandItem();
		if (!(stack.getItem() instanceof GunItem gun) || !player.isAlive() || player.isSpectator()) {
			return;
		}
		ServerLevel level = player.level();
		GunSpec spec = gun.spec();
		long now = level.getGameTime();
		Long last = LAST_SHOT.get(player.getUUID());
		// One tick of slack for network timing; anything faster is ignored.
		if (last != null && now >= last && now - last < Math.max(1, spec.fireDelay() - 1)) {
			return;
		}
		int ammo = GunItem.getAmmo(stack);
		if (GunItem.isReloading(stack)) {
			// Loading round by round, you can stop and fire what's already in.
			if (spec.perRoundReload() && ammo > 0) {
				stack.remove(GunComponents.RELOAD);
				RELOADING.remove(player.getUUID());
			} else {
				return;
			}
		}
		LAST_SHOT.put(player.getUUID(), now);
		if (ammo <= 0) {
			play(player, "gun.dry_fire", 0.8F);
			return;
		}
		stack.set(GunComponents.AMMO, ammo - 1);
		if (!Float.isFinite(yRot) || !Float.isFinite(xRot)) {
			yRot = player.getYRot();
			xRot = player.getXRot();
		}
		xRot = Mth.clamp(xRot, -90.0F, 90.0F);

		RandomSource random = player.getRandom();
		float spread = spread(player, stack, spec);
		Vec3 eye = player.getEyePosition();
		for (int i = 0; i < spec.pellets(); i++) {
			float yaw = yRot + (float) random.nextGaussian() * spread * 0.5F;
			float pitch = xRot + (float) random.nextGaussian() * spread * 0.5F;
			shootRay(level, player, spec, eye, Vec3.directionFromRotation(pitch, yaw));
		}
		level.playSound(null, player.getX(), player.getEyeY(), player.getZ(), GunSounds.get(spec.fireSound()), SoundSource.PLAYERS,
			spec.volume(), 0.96F + random.nextFloat() * 0.08F);
		if (spec.cycle() != null) {
			for (GunSpec.Cue cue : spec.cycle().cues()) {
				DELAYED.add(new Delayed(now + cue.tick(), player.getUUID(), cue.sound(), false, false));
			}
			// The empty comes out as the action is worked back.
			int eject = spec.cycle().cues().isEmpty() ? 4 : spec.cycle().cues().getFirst().tick() + 2;
			DELAYED.add(new Delayed(now + eject, player.getUUID(), null, true, spec.action() == GunSpec.Action.PUMP));
		} else if (spec.action() != GunSpec.Action.REVOLVER) {
			// Semi-automatics throw their brass out on every shot; revolvers keep it.
			ejectForOthers(level, player, false, 1);
		}
		makeNoise(level, player, spec);
		muzzleFlashForOthers(level, player, Vec3.directionFromRotation(xRot, yRot));
		stack.hurtAndBreak(1, player, InteractionHand.MAIN_HAND);
		player.awardStat(Stats.ITEM_USED.get(gun));
	}

	/** The noise of a shot: zombies all round come to look, and wandering hordes turn toward it. */
	public static void makeNoise(ServerLevel level, ServerPlayer player, GunSpec spec) {
		NoiseSystem.loudNoise(level, player.position(), spec.noiseRadius(), 0.12);
		WanderingHordes.attract(level, player.position(), Math.max(spec.noiseRadius(), DeadwakeConfig.get().gunshotHordeRange));
	}

	/** Test hook: when 0 or more, every shot goes exactly this far off (degrees). */
	public static float testSpread = -1;

	/** Spread in degrees: tighter aiming or crouching, wider moving, sprinting or in the air. */
	public static float spread(ServerPlayer player, ItemStack stack, GunSpec spec) {
		if (testSpread >= 0) {
			return testSpread;
		}
		boolean aiming = player.isUsingItem() && player.getUseItem() == stack;
		float spread = aiming ? spec.aimSpread() : spec.hipSpread();
		if (player.isSprinting()) {
			spread *= 2.5F;
		} else if (player.getDeltaMovement().horizontalDistanceSqr() > 0.003) {
			spread *= 1.4F;
		}
		if (!player.onGround()) {
			spread *= 2.0F;
		}
		if (player.isShiftKeyDown()) {
			spread *= 0.75F;
		}
		return spread;
	}

	private static void shootRay(ServerLevel level, ServerPlayer player, GunSpec spec, Vec3 eye, Vec3 direction) {
		Vec3 end = eye.add(direction.scale(spec.maxRange()));
		BlockHitResult blockHit = level.clip(new ClipContext(eye, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
		Vec3 stop = blockHit.getType() == HitResult.Type.MISS ? end : blockHit.getLocation();
		AABB search = player.getBoundingBox().expandTowards(stop.subtract(eye)).inflate(1.0);
		EntityHitResult entityHit = ProjectileUtil.getEntityHitResult(player, eye, stop, search,
			e -> e instanceof LivingEntity living && living.isAlive() && !e.isSpectator() && e.isPickable() && e != player,
			eye.distanceToSqr(stop));
		if (entityHit != null) {
			hitEntity(level, player, spec, (LivingEntity) entityHit.getEntity(), entityHit.getLocation(), eye);
		} else if (blockHit.getType() == HitResult.Type.BLOCK) {
			hitBlock(level, player, blockHit);
		}
	}

	private static void hitEntity(ServerLevel level, ServerPlayer player, GunSpec spec, LivingEntity target, Vec3 hit, Vec3 eye) {
		double distance = hit.distanceTo(eye);
		float damage = spec.damage();
		if (distance > spec.effectiveRange()) {
			double t = Math.min(1.0, (distance - spec.effectiveRange()) / Math.max(1.0, spec.maxRange() - spec.effectiveRange()));
			damage *= (float) (1.0 - 0.5 * t);
		}
		boolean headshot = isHeadshot(target, hit);
		if (headshot) {
			damage *= spec.headshot();
		}
		// (The bullet damage type bypasses the cooldown after a hit, so every pellet and every round counts.)
		DamageSource source = level.damageSources().source(ModDamageTypes.BULLET, player, player);
		// Injuries and wound marks go where the bullet went in, not where the shooter happens to look.
		hitTarget = target;
		hitPoint = hit;
		try {
			target.hurtServer(level, source, damage);
		} finally {
			hitTarget = null;
			hitPoint = null;
		}
		level.sendParticles(new DustParticleOptions(0x8A0303, 1.2F), hit.x, hit.y, hit.z, headshot ? 10 : 5, 0.12, 0.12, 0.12, 0.0);
	}

	private static LivingEntity hitTarget;
	private static Vec3 hitPoint;

	/** Where the bullet being dealt with right now went into {@code target}, if one is. */
	public static java.util.Optional<Vec3> bulletHit(LivingEntity target) {
		return target == hitTarget && hitPoint != null ? java.util.Optional.of(hitPoint) : java.util.Optional.empty();
	}

	/** The top fifth or so of a body, where the head is (a little lower for very short mobs). */
	public static boolean isHeadshot(LivingEntity target, Vec3 hit) {
		return hit.y >= target.getEyeY() - target.getBbHeight() * 0.14;
	}

	private static void hitBlock(ServerLevel level, ServerPlayer player, BlockHitResult hit) {
		BlockPos pos = hit.getBlockPos();
		BlockState state = level.getBlockState(pos);
		Vec3 at = hit.getLocation();
		if (state.is(ConventionalBlockTags.GLASS_BLOCKS) || state.is(ConventionalBlockTags.GLASS_PANES)) {
			level.destroyBlock(pos, false, player);
			return;
		}
		level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, state), at.x, at.y, at.z, 6, 0.05, 0.05, 0.05, 0.1);
		level.sendParticles(ParticleTypes.SMOKE, at.x, at.y, at.z, 2, 0.02, 0.02, 0.02, 0.01);
		level.playSound(null, at.x, at.y, at.z, GunSounds.get("gun.impact"), SoundSource.PLAYERS, 0.7F, 0.9F + level.getRandom().nextFloat() * 0.2F);
	}

	/** Other players see a flash and smoke at the muzzle (the shooter's own flash is drawn on their gun). */
	private static void muzzleFlashForOthers(ServerLevel level, ServerPlayer player, Vec3 look) {
		Vec3 right = look.cross(new Vec3(0, 1, 0));
		right = right.lengthSqr() < 1.0E-4 ? new Vec3(1, 0, 0) : right.normalize();
		Vec3 muzzle = player.getEyePosition().add(look.scale(1.1)).add(right.scale(0.3)).add(0, -0.25, 0);
		for (ServerPlayer other : level.players()) {
			if (other != player) {
				level.sendParticles(other, ParticleTypes.SMALL_FLAME, true, false, muzzle.x, muzzle.y, muzzle.z, 2, 0.02, 0.02, 0.02, 0.0);
				level.sendParticles(other, ParticleTypes.SMOKE, true, false, muzzle.x, muzzle.y, muzzle.z, 4, 0.03, 0.03, 0.03, 0.01);
			}
		}
	}

	/** Casings flying out, for other players to see (the shooter's own client throws its own). */
	private static void ejectForOthers(ServerLevel level, ServerPlayer player, boolean shotgun, int count) {
		Vec3 look = player.getLookAngle();
		Vec3 right = look.cross(new Vec3(0, 1, 0));
		right = right.lengthSqr() < 1.0E-4 ? new Vec3(1, 0, 0) : right.normalize();
		Vec3 port = player.getEyePosition().add(look.scale(0.7)).add(right.scale(0.3)).add(0, -0.28, 0);
		RandomSource random = player.getRandom();
		for (ServerPlayer other : level.players()) {
			if (other == player) {
				continue;
			}
			for (int i = 0; i < count; i++) {
				Vec3 v = count > 1 ? new Vec3((random.nextDouble() - 0.5) * 0.06, -0.02, (random.nextDouble() - 0.5) * 0.06)
					: right.scale(0.14 + random.nextDouble() * 0.05).add(0, 0.13 + random.nextDouble() * 0.05, 0).add(look.scale(-0.03));
				level.sendParticles(other, shotgun ? io.github.trapnouz.deadwake.registry.ModParticles.SHOTGUN_HULL
					: io.github.trapnouz.deadwake.registry.ModParticles.BRASS_CASING, true, false, port.x, port.y, port.z, 0, v.x, v.y, v.z, 1.0);
			}
		}
	}

	// ---------------------------------------------------------------- reloading

	public static void startReload(ServerPlayer player) {
		ItemStack stack = player.getMainHandItem();
		if (!(stack.getItem() instanceof GunItem gun) || !player.isAlive() || player.isSpectator() || GunItem.isReloading(stack)) {
			return;
		}
		GunSpec spec = gun.spec();
		int ammo = GunItem.getAmmo(stack);
		if (ammo >= spec.magazine()) {
			return;
		}
		if (countAmmo(player, gun.ammoItem()) <= 0) {
			player.sendOverlayMessage(Component.translatable("message.deadwake.no_ammo", Component.translatable(gun.ammoItem().getDescriptionId()))
				.withStyle(ChatFormatting.RED));
			return;
		}
		if (player.isUsingItem()) {
			player.stopUsingItem();
		}
		int phase = spec.perRoundReload() ? GunComponents.Reload.START : GunComponents.Reload.WHOLE;
		stack.set(GunComponents.RELOAD, new GunComponents.Reload(phase, 0, ammo == 0, 0));
		RELOADING.put(player.getUUID(), player.getInventory().getSelectedSlot());
		playCues(player, clip(spec, phase, ammo == 0), 0);
		if (spec.action() == GunSpec.Action.REVOLVER && spec.magazine() - ammo > 0) {
			// The empties drop out of the cylinder (as the ejector rod is pushed).
			DELAYED.add(new Delayed(player.level().getGameTime() + 13, player.getUUID(), null, true, false));
		}
	}

	/** The clip a reload phase plays. */
	public static GunSpec.Clip clip(GunSpec spec, int phase, boolean empty) {
		return switch (phase) {
			case GunComponents.Reload.START -> spec.start();
			case GunComponents.Reload.ROUND -> spec.perRound();
			case GunComponents.Reload.END -> spec.end();
			default -> empty ? spec.empty() : spec.tactical();
		};
	}

	/** Moves reloads along, loads rounds, and plays delayed action sounds and casings. */
	public static void onServerTick(MinecraftServer server) {
		long now = server.overworld().getGameTime();
		Iterator<Delayed> delayed = DELAYED.iterator();
		while (delayed.hasNext()) {
			Delayed d = delayed.next();
			if (d.tick() > now) {
				continue;
			}
			delayed.remove();
			ServerPlayer player = server.getPlayerList().getPlayer(d.player());
			if (player == null || !player.isAlive()) {
				continue;
			}
			if (d.sound() != null) {
				play(player, d.sound(), 0.9F);
			}
			if (d.eject()) {
				ItemStack held = player.getMainHandItem();
				int count = held.getItem() instanceof GunItem g && g.spec().action() == GunSpec.Action.REVOLVER
					? g.spec().magazine() - GunItem.getAmmo(held) : 1;
				ejectForOthers(player.level(), player, d.shotgun(), Math.max(1, count));
			}
		}
		Iterator<Map.Entry<UUID, Integer>> it = RELOADING.entrySet().iterator();
		while (it.hasNext()) {
			Map.Entry<UUID, Integer> entry = it.next();
			ServerPlayer player = server.getPlayerList().getPlayer(entry.getKey());
			if (player == null) {
				it.remove();
				continue;
			}
			ItemStack stack = player.getInventory().getItem(entry.getValue());
			boolean holding = player.getInventory().getSelectedSlot() == entry.getValue() && player.isAlive();
			if (!(stack.getItem() instanceof GunItem gun) || !GunItem.isReloading(stack) || !holding) {
				// Switched away or dropped it: the reload stops where it was.
				stack.remove(GunComponents.RELOAD);
				it.remove();
				continue;
			}
			if (!step(player, stack, gun)) {
				stack.remove(GunComponents.RELOAD);
				it.remove();
			}
		}
	}

	/** One tick of a reload. Returns false once it's finished. */
	private static boolean step(ServerPlayer player, ItemStack stack, GunItem gun) {
		GunSpec spec = gun.spec();
		GunComponents.Reload reload = stack.get(GunComponents.RELOAD);
		int tick = reload.tick() + 1;
		GunSpec.Clip clip = clip(spec, reload.phase(), reload.empty());
		if (tick < clip.ticks()) {
			playCues(player, clip, tick);
			stack.set(GunComponents.RELOAD, new GunComponents.Reload(reload.phase(), tick, reload.empty(), reload.serial()));
			return true;
		}
		int ammo = GunItem.getAmmo(stack);
		int next;
		switch (reload.phase()) {
			case GunComponents.Reload.WHOLE -> {
				stack.set(GunComponents.AMMO, ammo + takeAmmo(player, gun.ammoItem(), spec.magazine() - ammo));
				return false;
			}
			case GunComponents.Reload.START -> next = GunComponents.Reload.ROUND;
			case GunComponents.Reload.ROUND -> {
				ammo += takeAmmo(player, gun.ammoItem(), 1);
				stack.set(GunComponents.AMMO, ammo);
				boolean more = ammo < spec.magazine() && countAmmo(player, gun.ammoItem()) > 0;
				// A shotgun loaded from empty needs a shell pumped into the chamber; a bolt always closes.
				next = more ? GunComponents.Reload.ROUND
					: spec.action() == GunSpec.Action.BOLT || reload.empty() ? GunComponents.Reload.END : -1;
			}
			default -> next = -1;
		}
		if (next < 0) {
			return false;
		}
		stack.set(GunComponents.RELOAD, new GunComponents.Reload(next, 0, reload.empty(), reload.serial() + 1));
		playCues(player, clip(spec, next, reload.empty()), 0);
		return true;
	}

	private static void playCues(ServerPlayer player, GunSpec.Clip clip, int tick) {
		if (clip == null) {
			return;
		}
		for (GunSpec.Cue cue : clip.cues()) {
			if (cue.tick() == tick) {
				play(player, cue.sound(), 0.9F);
			}
		}
	}

	public static int countAmmo(ServerPlayer player, Item ammo) {
		if (player.hasInfiniteMaterials()) {
			return Integer.MAX_VALUE;
		}
		Inventory inventory = player.getInventory();
		int count = 0;
		for (int i = 0; i < inventory.getContainerSize(); i++) {
			ItemStack stack = inventory.getItem(i);
			if (stack.is(ammo)) {
				count += stack.getCount();
			}
		}
		return count;
	}

	/** Takes up to {@code amount} rounds from the inventory (free in creative); returns how many. */
	private static int takeAmmo(ServerPlayer player, Item ammo, int amount) {
		if (player.hasInfiniteMaterials()) {
			return amount;
		}
		Inventory inventory = player.getInventory();
		int taken = 0;
		for (int i = 0; i < inventory.getContainerSize() && taken < amount; i++) {
			ItemStack stack = inventory.getItem(i);
			if (stack.is(ammo)) {
				int use = Math.min(stack.getCount(), amount - taken);
				stack.shrink(use);
				taken += use;
			}
		}
		return taken;
	}

	private static void play(ServerPlayer player, String sound, float volume) {
		player.level().playSound(null, player.getX(), player.getEyeY(), player.getZ(), GunSounds.get(sound), SoundSource.PLAYERS, volume,
			0.96F + player.getRandom().nextFloat() * 0.08F);
	}

	public static void clear() {
		LAST_SHOT.clear();
		RELOADING.clear();
		DELAYED.clear();
	}
}
