package io.github.trapnouz.deadwake.client.gun;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.trapnouz.deadwake.Deadwake;
import io.github.trapnouz.deadwake.gun.GunComponents;
import io.github.trapnouz.deadwake.gun.GunItem;
import io.github.trapnouz.deadwake.gun.GunNetworking;
import io.github.trapnouz.deadwake.gun.GunSpec;
import io.github.trapnouz.deadwake.registry.ModParticles;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.particle.v1.ParticleProviderRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.special.SpecialModelRenderers;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

/**
 * The client side of the guns: the trigger (semi and full auto), the reload and inspect keys, the
 * camera's kick and recovery, spent brass thrown from the port, the ammo counter and the scope.
 */
public final class GunClient {
	public static final KeyMapping.Category CATEGORY = KeyMapping.Category.register(Deadwake.id("deadwake"));
	public static KeyMapping reloadKey;
	public static KeyMapping inspectKey;
	private static final Identifier SCOPE = Deadwake.id("textures/gui/rifle_scope.png");

	private static int fireCooldown;
	private static boolean triggerWasDown;
	private static float pendingUp;
	private static float pendingSide;
	private static float recovery;
	private static int sinceShot = 100;
	private static int lastReloadSerial = -1;
	private static final List<int[]> EJECTS = new ArrayList<>();

	private GunClient() {
	}

	public static void init() {
		SpecialModelRenderers.ID_MAPPER.put(Deadwake.id("gun"), GunSpecialRenderer.Unbaked.MAP_CODEC);
		GunAssets.registerLayers();
		reloadKey = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.deadwake.reload", InputConstants.KEY_R, CATEGORY));
		inspectKey = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.deadwake.inspect", InputConstants.KEY_I, CATEGORY));
		ParticleProviderRegistry.getInstance().register(ModParticles.BRASS_CASING, sprites -> new CasingParticle.Provider(sprites, 0.035F));
		ParticleProviderRegistry.getInstance().register(ModParticles.SHOTGUN_HULL, sprites -> new CasingParticle.Provider(sprites, 0.06F));
		// Before vanilla handles key presses, so a gun's clicks never become punches.
		ClientTickEvents.START_CLIENT_TICK.register(GunClient::tick);
		HudElementRegistry.attachElementAfter(VanillaHudElements.HOTBAR, Deadwake.id("ammo_counter"), GunClient::renderAmmo);
		HudElementRegistry.attachElementBefore(VanillaHudElements.CROSSHAIR, Deadwake.id("rifle_scope"), GunClient::renderScope);
	}

	public static boolean isHoldingGun(LocalPlayer player) {
		return player != null && player.getMainHandItem().getItem() instanceof GunItem;
	}

	private static void tick(Minecraft mc) {
		GunAnimator.clientTick(mc);
		if (fireCooldown > 0) {
			fireCooldown--;
		}
		sinceShot++;
		LocalPlayer player = mc.player;
		applyRecoil(player);
		ejectDue(mc);
		if (player == null || !isHoldingGun(player)) {
			return;
		}
		ItemStack stack = player.getMainHandItem();
		GunSpec spec = ((GunItem) stack.getItem()).spec();
		revolverDump(stack, spec);
		if (mc.gui.screen() != null) {
			return;
		}
		while (inspectKey.consumeClick()) {
			GunAnimator.inspect(spec);
		}
		while (reloadKey.consumeClick()) {
			ClientPlayNetworking.send(GunNetworking.ReloadPayload.INSTANCE);
		}
		int clicks = 0;
		while (mc.options.keyAttack.consumeClick()) {
			clicks++;
		}
		boolean down = mc.options.keyAttack.isDown();
		boolean pressed = clicks > 0 || (down && !triggerWasDown);
		triggerWasDown = down;
		trigger(player, stack, spec, spec.automatic() ? down || pressed : pressed);
	}

	/** Pulls the trigger if it's time: tells the server, and kicks and animates right away. */
	public static void trigger(LocalPlayer player, ItemStack stack, GunSpec spec, boolean pulled) {
		if (!pulled || fireCooldown > 0 || player.isSpectator()) {
			return;
		}
		fireCooldown = spec.fireDelay();
		ClientPlayNetworking.send(new GunNetworking.FirePayload(player.getYRot(), player.getXRot()));
		boolean canFire = GunItem.getAmmo(stack) > 0 && (!GunItem.isReloading(stack) || spec.perRoundReload());
		if (canFire) {
			kick(player, stack, spec);
			GunAnimator.onShot(spec);
			if (spec.cycle() != null) {
				int at = spec.cycle().cues().isEmpty() ? 4 : spec.cycle().cues().getFirst().tick() + 2;
				EJECTS.add(new int[] {GunAnimator.ticks() + at, 1, spec.action() == GunSpec.Action.PUMP ? 1 : 0});
			} else if (spec.action() != GunSpec.Action.REVOLVER) {
				eject(Minecraft.getInstance(), 1, false);
			}
		}
	}

	/** A revolver dumps its empties as the ejector rod is pushed. */
	private static void revolverDump(ItemStack stack, GunSpec spec) {
		GunComponents.Reload reload = stack.get(GunComponents.RELOAD);
		if (spec.action() != GunSpec.Action.REVOLVER || reload == null) {
			lastReloadSerial = -1;
			return;
		}
		if (reload.tick() >= 13 && lastReloadSerial != reload.serial() + 1000) {
			lastReloadSerial = reload.serial() + 1000;
			int spent = spec.magazine() - GunItem.getAmmo(stack);
			EJECTS.add(new int[] {GunAnimator.ticks(), Math.max(1, spent), 0});
		}
	}

	private static void ejectDue(Minecraft mc) {
		EJECTS.removeIf(e -> {
			if (e[0] <= GunAnimator.ticks()) {
				eject(mc, e[1], e[2] == 1);
				return true;
			}
			return false;
		});
	}

	/** Spent cases thrown out of the port: right and up, then they fall and bounce. */
	private static void eject(Minecraft mc, int count, boolean shotgun) {
		LocalPlayer player = mc.player;
		if (player == null || mc.level == null || !(player.getMainHandItem().getItem() instanceof GunItem gun)) {
			return;
		}
		GunRigs.Rig rig = GunRigs.get(gun.spec().id());
		GunAnimator.Frame frame = GunAnimator.frame(rig, gun.spec(), player.getMainHandItem(), 0.0F);
		Vector3f port = GunFirstPerson.gunMatrix(rig, frame).transformPosition(GunFirstPerson.toCamera(GunAssets.anchor(rig.gun, "port")));
		Vec3 look = player.getLookAngle();
		Vec3 right = look.cross(new Vec3(0, 1, 0));
		right = right.lengthSqr() < 1.0E-4 ? new Vec3(1, 0, 0) : right.normalize();
		Vec3 up = right.cross(look).normalize();
		Vec3 at = player.getEyePosition().add(right.scale(port.x)).add(up.scale(port.y)).add(look.scale(-port.z));
		for (int i = 0; i < count; i++) {
			Vec3 v = count > 1
				? new Vec3((player.getRandom().nextDouble() - 0.5) * 0.05, -0.04, (player.getRandom().nextDouble() - 0.5) * 0.05)
				: right.scale(0.11 + player.getRandom().nextDouble() * 0.05).add(up.scale(0.1 + player.getRandom().nextDouble() * 0.05))
					.add(look.scale(-0.02)).add(player.getDeltaMovement());
			mc.level.addParticle(shotgun ? ModParticles.SHOTGUN_HULL : ModParticles.BRASS_CASING, at.x, at.y, at.z, v.x, v.y, v.z);
		}
	}

	/**
	 * A shot's kick on your aim: sharp and up with some randomness and drift (full auto pulls up and
	 * a little right), less aiming or crouching. Part of the climb comes back when you stop.
	 */
	private static void kick(LocalPlayer player, ItemStack stack, GunSpec spec) {
		boolean aiming = player.isUsingItem() && player.getUseItem() == stack;
		float control = (aiming ? 0.7F : 1.0F) * (player.isShiftKeyDown() ? 0.8F : 1.0F);
		float up = spec.recoil() * control * (0.85F + player.getRandom().nextFloat() * 0.3F);
		float side = (float) player.getRandom().nextGaussian() * spec.recoil() * 0.22F * control;
		if (spec.automatic()) {
			side += spec.recoil() * 0.12F * control;
		}
		pendingUp += up;
		pendingSide += side;
		recovery += up * 0.6F;
		sinceShot = 0;
	}

	private static void applyRecoil(LocalPlayer player) {
		if (player == null) {
			pendingUp = pendingSide = recovery = 0;
			return;
		}
		if (pendingUp > 0.01F || Math.abs(pendingSide) > 0.01F) {
			float up = pendingUp * 0.65F;
			float side = pendingSide * 0.65F;
			pendingUp -= up;
			pendingSide -= side;
			player.setXRot(Math.max(-90.0F, player.getXRot() - up));
			player.setYRot(player.getYRot() + side);
		}
		if (sinceShot > 3 && recovery > 0.01F) {
			float back = recovery * 0.25F;
			recovery -= back;
			player.setXRot(Math.min(90.0F, player.getXRot() + back));
		} else if (recovery <= 0.01F) {
			recovery = 0;
		}
	}

	/** "12 / 15  (45)" beside the hotbar: in the gun, its capacity, and spare rounds carried. */
	private static void renderAmmo(GuiGraphicsExtractor graphics, DeltaTracker delta) {
		Minecraft mc = Minecraft.getInstance();
		LocalPlayer player = mc.player;
		if (player == null || !isHoldingGun(player)) {
			return;
		}
		ItemStack stack = player.getMainHandItem();
		GunItem gun = (GunItem) stack.getItem();
		int ammo = GunItem.getAmmo(stack);
		int spare = countSpare(player, gun.ammoItem());
		boolean reloading = GunItem.isReloading(stack);
		String text = reloading ? "Reloading..." : ammo + " / " + gun.spec().magazine() + (player.hasInfiniteMaterials() ? "" : "  (" + spare + ")");
		int color = reloading ? 0xFFFFD24A : ammo == 0 ? 0xFFFF5555 : 0xFFFFFFFF;
		graphics.text(mc.font, text, graphics.guiWidth() / 2 + 96, graphics.guiHeight() - 20, color, true);
	}

	/** Through a telescopic sight the whole view is the scope. */
	private static void renderScope(GuiGraphicsExtractor graphics, DeltaTracker delta) {
		Minecraft mc = Minecraft.getInstance();
		LocalPlayer player = mc.player;
		if (player == null || !mc.options.getCameraType().isFirstPerson() || !(player.getMainHandItem().getItem() instanceof GunItem gun)
			|| !gun.spec().hasScope() || GunAnimator.aim(delta.getGameTimeDeltaPartialTick(false)) <= 0.85F) {
			return;
		}
		int size = Math.min(graphics.guiWidth(), graphics.guiHeight());
		int left = (graphics.guiWidth() - size) / 2;
		int top = (graphics.guiHeight() - size) / 2;
		graphics.blit(RenderPipelines.GUI_TEXTURED, SCOPE, left, top, 0.0F, 0.0F, size, size, size, size);
		int black = 0xFF000000;
		graphics.fill(0, 0, left, graphics.guiHeight(), black);
		graphics.fill(left + size, 0, graphics.guiWidth(), graphics.guiHeight(), black);
		graphics.fill(left, 0, left + size, top, black);
		graphics.fill(left, top + size, left + size, graphics.guiHeight(), black);
	}

	private static int countSpare(LocalPlayer player, Item ammo) {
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

	/** The field of view while raising the sights (a scope zooms right in). */
	public static float aimZoom(LocalPlayer player, float partial) {
		if (player.getMainHandItem().getItem() instanceof GunItem gun) {
			return Mth.lerp(GunAnimator.aim(partial), 1.0F, gun.spec().aimZoom());
		}
		return 1.0F;
	}
}
