package io.github.trapnouz.deadwake.client.gun;

import io.github.trapnouz.deadwake.gun.GunComponents;
import io.github.trapnouz.deadwake.gun.GunItem;
import io.github.trapnouz.deadwake.gun.GunSpec;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/**
 * What the gun in your hands is doing, tick by tick: being drawn, fired (the kick and the parts that
 * move), its action worked, reloaded (following the server's reload, phase by phase), looked over,
 * raised to the eye, carried at a run. It also sways behind your aim and bobs as you walk.
 */
public final class GunAnimator {
	private static int ticks;
	private static @Nullable ItemStack lastStack;
	private static int lastSlot = -1;
	private static float drawStart = -1000;
	private static float shotTick = -1000;
	private static int shots;
	private static float inspectStart = -1000;
	private static int reloadPhase = -1;
	private static int reloadSerial = -1;
	private static float reloadStart;
	private static float aim;
	private static float aimO;
	private static float sprint;
	private static float sprintO;
	private static float kickZ;
	private static float kickZO;
	private static float kickPitch;
	private static float kickPitchO;
	private static float swayYaw;
	private static float swayYawO;
	private static float swayPitch;
	private static float swayPitchO;
	private static float lastYRot = Float.NaN;
	private static float lastXRot;

	/** Test hook: show this clip ("draw", "fire", "cycle", "tactical", "empty", "start", "round", "end", "inspect") at this time. */
	public static @Nullable String forcedClip;
	public static float forcedTime;
	public static float forcedAim = -1;

	private GunAnimator() {
	}

	public static int ticks() {
		return ticks;
	}

	public static void clientTick(Minecraft mc) {
		ticks++;
		LocalPlayer player = mc.player;
		aimO = aim;
		sprintO = sprint;
		kickZO = kickZ;
		kickPitchO = kickPitch;
		swayYawO = swayYaw;
		swayPitchO = swayPitch;
		if (player == null) {
			lastStack = null;
			return;
		}
		ItemStack stack = player.getMainHandItem();
		int slot = player.getInventory().getSelectedSlot();
		boolean gun = stack.getItem() instanceof GunItem;
		if (gun && (lastStack == null || !ItemStack.isSameItem(lastStack, stack) || slot != lastSlot)) {
			drawStart = ticks;
			inspectStart = -1000;
			shotTick = -1000;
		}
		lastStack = gun ? stack : null;
		lastSlot = slot;
		if (!gun) {
			aim = 0;
			return;
		}
		GunSpec spec = ((GunItem) stack.getItem()).spec();
		GunRigs.Rig rig = GunRigs.get(spec.id());
		GunComponents.Reload reload = stack.get(GunComponents.RELOAD);
		if (reload != null) {
			if (reload.phase() != reloadPhase || reload.serial() != reloadSerial) {
				reloadPhase = reload.phase();
				reloadSerial = reload.serial();
				reloadStart = ticks - reload.tick();
				inspectStart = -1000;
			}
		} else {
			reloadPhase = -1;
			reloadSerial = -1;
		}
		boolean busy = reload != null || ticks - drawStart < rig.draw.length || inspecting(rig)
			|| (rig.cycle != null && ticks - shotTick < rig.cycle.length - 2);
		boolean aiming = player.isUsingItem() && player.getUseItem() == stack;
		aim = Mth.approach(aim, aiming && !busy ? 1.0F : 0.0F, 0.25F);
		sprint = Mth.approach(sprint, player.isSprinting() && aim < 0.1F && reload == null ? 1.0F : 0.0F, 0.15F);
		// The kick springs back.
		kickZ *= 0.55F;
		kickPitch *= 0.6F;
		// The gun lags behind where you turn.
		if (Float.isNaN(lastYRot)) {
			lastYRot = player.getYRot();
			lastXRot = player.getXRot();
		}
		float dy = Mth.wrapDegrees(player.getYRot() - lastYRot);
		float dx = player.getXRot() - lastXRot;
		lastYRot = player.getYRot();
		lastXRot = player.getXRot();
		float swayScale = 1.0F - 0.7F * aim;
		swayYaw = Mth.clamp(swayYaw * 0.7F + dy * 0.18F * swayScale, -6, 6);
		swayPitch = Mth.clamp(swayPitch * 0.7F + dx * 0.15F * swayScale, -5, 5);
	}

	private static boolean inspecting(GunRigs.Rig rig) {
		return ticks - inspectStart < rig.inspect.length;
	}

	/** Called when you fire (predicted on the client, so the kick is immediate). */
	public static void onShot(GunSpec spec) {
		GunRigs.Rig rig = GunRigs.get(spec.id());
		shotTick = ticks;
		shots++;
		inspectStart = -1000;
		float control = 1.0F - 0.35F * aim;
		kickZ += rig.kickBack * control;
		kickPitch += rig.kickUp * control;
	}

	public static void inspect(GunSpec spec) {
		GunRigs.Rig rig = GunRigs.get(spec.id());
		if (reloadPhase < 0 && ticks - drawStart >= rig.draw.length && !inspecting(rig)) {
			inspectStart = ticks;
		}
	}

	public static float aim(float partial) {
		if (forcedAim >= 0) {
			return forcedAim;
		}
		return Mth.lerp(partial, aimO, aim);
	}

	public static float ticksSinceShot(float partial) {
		return ticks + partial - shotTick;
	}

	public static int shots() {
		return shots;
	}

	// ------------------------------------------------------------------ the frame

	/** What to show this frame. */
	public static final class Frame {
		public GunClip clip;
		public float t;
		public @Nullable GunClip fire;
		public float fireT;
		public float aim;
		public float sprint;
		public float kickZ;
		public float kickPitch;
		public float swayYaw;
		public float swayPitch;
		public boolean flash;
		/** How far the gun is brought in for a reload, 0 to 1. */
		public float present;
	}

	/** Brought in over the first few ticks of a reload and back out over the last few (round-by-round loading stays in). */
	private static float present(int phase, float t, float length) {
		float in = Mth.clamp(t / 5.0F, 0, 1);
		float out = Mth.clamp((length - t) / 5.0F, 0, 1);
		return switch (phase) {
			case 1 -> in;
			case 2 -> 1.0F;
			case 3 -> out;
			default -> Math.min(in, out);
		};
	}

	public static Frame frame(GunRigs.Rig rig, GunSpec spec, ItemStack stack, float partial) {
		Frame f = new Frame();
		float now = ticks + partial;
		f.aim = aim(partial);
		f.sprint = Mth.lerp(partial, sprintO, sprint);
		f.kickZ = Mth.lerp(partial, kickZO, kickZ);
		f.kickPitch = Mth.lerp(partial, kickPitchO, kickPitch);
		f.swayYaw = Mth.lerp(partial, swayYawO, swayYaw);
		f.swayPitch = Mth.lerp(partial, swayPitchO, swayPitch);
		if (forcedClip != null) {
			f.clip = switch (forcedClip) {
				case "draw" -> rig.draw;
				case "fire" -> rig.fire;
				case "cycle" -> rig.cycle;
				case "tactical" -> rig.tactical;
				case "empty" -> rig.empty;
				case "start" -> rig.start;
				case "round" -> rig.round;
				case "end" -> rig.end;
				case "inspect" -> rig.inspect;
				default -> null;
			};
			f.t = forcedTime;
			int phase = switch (forcedClip) {
				case "tactical", "empty" -> 0;
				case "start" -> 1;
				case "round" -> 2;
				case "end" -> 3;
				default -> -1;
			};
			if (phase >= 0 && f.clip != null) {
				f.present = present(phase, f.t, f.clip.length);
			}
			if (f.clip == rig.fire) {
				f.fire = rig.fire;
				f.fireT = forcedTime;
				f.clip = null;
				f.flash = forcedTime < 1.2F;
			}
			return f;
		}
		GunComponents.Reload reload = stack.get(GunComponents.RELOAD);
		float sinceShot = now - shotTick;
		if (reload != null && reloadPhase >= 0) {
			f.clip = rig.reload(reload.phase(), reload.empty());
			f.t = Math.min(now - reloadStart, f.clip == null ? 0 : f.clip.length);
			f.present = present(reload.phase(), f.t, f.clip == null ? 1 : f.clip.length);
		} else if (rig.cycle != null && sinceShot < rig.cycle.length) {
			f.clip = rig.cycle;
			f.t = sinceShot;
		} else if (now - drawStart < rig.draw.length) {
			f.clip = rig.draw;
			f.t = now - drawStart;
		} else if (now - inspectStart < rig.inspect.length) {
			f.clip = rig.inspect;
			f.t = now - inspectStart;
		}
		if (sinceShot < rig.fire.length) {
			f.fire = rig.fire;
			f.fireT = sinceShot;
		}
		f.flash = sinceShot < 1.3F;
		return f;
	}
}
