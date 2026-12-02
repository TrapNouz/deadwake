package io.github.trapnouz.deadwake.gametest;

import io.github.trapnouz.deadwake.Deadwake;

import io.github.trapnouz.deadwake.config.DeadwakeConfig;
import io.github.trapnouz.deadwake.infection.InfectionData;
import io.github.trapnouz.deadwake.infection.InfectionManager;
import io.github.trapnouz.deadwake.infection.InfectionStage;
import io.github.trapnouz.deadwake.registry.ModEffects;
import io.github.trapnouz.deadwake.registry.ModItems;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * End-to-end tests run in a real client with a singleplayer world. Each check is recorded; the run
 * fails at the end if any check failed, with a summary of every failure.
 */
public class DeadwakeClientGameTest implements FabricClientGameTest {
	private static final Logger LOG = LoggerFactory.getLogger("deadwake-test");
	private final List<String> failures = new ArrayList<>();
	private int passed;

	private ClientGameTestContext context;
	private TestServerContext server;

	@Override
	public void runTest(ClientGameTestContext context) {
		this.context = context;
		// A window losing focus would open the pause menu, which freezes the singleplayer server and
		// with it every timer these checks wait on (this happens on busy CI machines).
		context.runOnClient(mc -> mc.options.pauseOnLostFocus = false);
		// Optionally a resource pack to test with (for example Fresh Animations, with Entity Model Features in compat-mods/).
		String pack = System.getenv("DEADWAKE_TEST_PACK");
		if (pack != null && !pack.isBlank()) {
			context.runOnClient(mc -> {
				java.nio.file.Path source = java.nio.file.Path.of(pack);
				java.nio.file.Path target = mc.getResourcePackDirectory().resolve(source.getFileName());
				try {
					java.nio.file.Files.createDirectories(target.getParent());
					java.nio.file.Files.copy(source, target, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
				} catch (java.io.IOException e) {
					throw new java.io.UncheckedIOException(e);
				}
				mc.getResourcePackRepository().reload();
				java.util.List<String> selected = new java.util.ArrayList<>(mc.getResourcePackRepository().getSelectedIds());
				selected.add("file/" + source.getFileName());
				mc.getResourcePackRepository().setSelected(selected);
				mc.reloadResourcePacks();
				LOG.info("test resource pack {}: selected {}", source.getFileName(), mc.getResourcePackRepository().getSelectedIds());
			});
			context.waitTicks(100);
		}
		// The bunker check builds its own; the other checks were written for a world without one.
		check(DeadwakeConfig.get().bunkerSpawn, "new worlds start in a bunker by default");
		DeadwakeConfig.get().bunkerSpawn = false;
		try (TestSingleplayerContext singleplayer = context.worldBuilder().create()) {
			this.server = singleplayer.getServer();
			singleplayer.getConnection().waitForChunksDownload();
			cmd("difficulty normal");
			cmd("gamerule spawn_mobs false");
			cmd("gamerule advance_time false");
			cmd("time set 1000");
			cmd("gamemode survival @a");
			context.waitTicks(20);
			// Most checks were written for the spawner that keeps zombies around the player, and for
			// horde nights every 7 days; the zomboid and helicopter checks switch to their own settings.
			check(DeadwakeConfig.get().gradualSpawning() && DeadwakeConfig.get().hordeNightEvery == 0 && DeadwakeConfig.get().helicopterEvent,
				"the defaults are gradual spawning, horde nights off and the helicopter on");
			DeadwakeConfig.get().spawnMode = "around_player";
			DeadwakeConfig.get().hordeNightEvery = 7;
			DeadwakeConfig.get().helicopterEvent = false;
			// Drops are sent on purpose by the airdrop check; a scheduled one mustn't land in another check.
			DeadwakeConfig.get().airdrops = false;

			run("recipes are loaded", this::testRecipes);
			run("medical loot appears in chests", this::testChestLoot);
			run("old config files are upgraded, customised tiers are kept", this::testConfigUpgrade);
			run("tier stats follow the day", this::testTiers);
			run("zombies don't burn in daylight", this::testNoSunBurn);
			run("scratch infects and disinfectant cures it", this::testScratchAndDisinfectant);
			run("bleeding hurts and a bandage stops it", this::testBleedingAndBandage);
			run("antibiotics: fever cured, sickness pushed back, terminal useless", this::testAntibiotics);
			run("serum cures terminal infection", this::testSerum);
			run("milk does not cure the infection", this::testMilk);
			run("zombie blood drops when killed by a player", this::testZombieBlood);
			run("noise draws nearby zombies, but not distant ones", this::testNoise);
			run("horde breaks a wooden door (with crack screenshots)", this::testDoorBreak);
			run("spawner respects safe zone, distance and cap", this::testSpawner);
			run("zombies spawn in caves and are twice as fast and strong there", this::testCaves);
			run("zombie injuries: a killing blow to the head decapitates, arms can be cut off", this::testInjuries);
			run("zombie death: the body topples, severed parts fly and land", this::testDeathPhysics);
			run("ragdoll deaths: a body knocked off a ledge falls and lands on the floor below", this::testRagdollLedge);
			run("gradual spawning: none at first, then they arrive hour by hour, more at night", this::testGradualSpawning);
			run("the rotcap: blind, hunts by sound, bites hard, bursts into spores", this::testRotcap);
			run("the abandoned bunker: shattered glass, bunks, a ladder up to a trapdoor hatch in a walled yard, a safe zone nothing gets into", this::testBunker);
			run("backpacks: worn in the back slot, opened with a key, upgraded to netherite with their contents", this::testBackpacks);
			run("ragdoll deaths: a zombie shot from afar (like a gun) goes down as a ragdoll", this::testRagdollFromAfar);
			run("wounds show with timers, tooltips explain them, no baby zombies, health bars", this::testHudAndBars);
			run("Mod Menu lists Deadwake and opens its settings, which save", this::testModMenu);
			run("medical items are 3D and animate when used", this::testMedicalAnimations);
			run("medical sounds play on the animation's beats", this::testMedicalSounds);
			run("settings opened from Mod Menu respond to real clicks", this::testSettingsFromModMenu);
			run("crawlers, runners and sburgs: stats, looks and moves", this::testZombieKinds);
			run("weapons leave marks shaped like the weapon", this::testWeaponWounds);
			run("stronger kinds come later and rarer; nights are harder; wandering hordes roam", this::testSpawnCurveAndHordes);
			run("the daily rhythm, morning thinning and lasting wandering hordes", this::testDailyRhythm);
			run("gunshots from any mod are loud and draw more", this::testGunfire);
			run("the day panel and the new day announcement", this::testDayHud);
			run("walker skins: every variant, with blood, marks and severed parts", this::testWalkerSkins);
			run("horde night every 7 days: waves, no sleeping, the countdown", this::testHordeNight);
			run("blood scent: zombies follow a bleeding player's trail", this::testBloodScent);
			run("zombies drop what they carried, fitting who they were", this::testZombieLoot);
			run("the breacher smashes through walls", this::testBreacher);
			run("zomboid spawning: the world is populated, towns most, and they stay", this::testZomboidPopulation);
			run("zomboid respawn: unseen regions get a little back, growing with the days", this::testZomboidRespawn);
			run("the helicopter circles over you and draws them in", this::testHelicopter);
			run("your voice draws zombies (only its loudness is sent)", this::testVoice);
			run("airdrops: a plane, a crate on a parachute, supplies, smoke, and the dead it draws", this::testAirdrops);
			run("a starting TaCZ pistol with spare rounds (only when TaCZ is installed)", this::testStarterKit);
			run("infected death rises as a zombie without duplicating gear", this::testDeathAndRise);
			if (System.getenv("DEADWAKE_VIDEO") != null) {
				run("video of the 3.7 features", this::recordVideo);
			}
			if (System.getenv("DEADWAKE_ZOMBOID_VIDEO") != null) {
				run("video of the 3.10 features", this::recordZomboidVideo);
			}
			if (System.getenv("DEADWAKE_RAGDOLL_VIDEO") != null) {
				run("video of ragdoll deaths", this::recordRagdollVideo);
			}
			if (System.getenv("DEADWAKE_HUD_VIDEO") != null) {
				run("video of the day panel", this::recordHudVideo);
			}
		}

		// Back on the title screen, with no world: the settings must work there too.
		String only = System.getenv("DEADWAKE_TEST_ONLY");
		if (only == null || only.isBlank() || "settings from the title screen".contains(only)) {
			LOG.info("---- TEST: settings from the title screen");
			try {
				this.testSettingsFromTitleScreen();
				this.passed++;
				LOG.info("PASS: settings from the title screen");
			} catch (Throwable t) {
				this.failures.add("settings from the title screen: " + t.getMessage());
				LOG.error("FAIL: settings from the title screen", t);
			}
		}

		LOG.info("==== Deadwake tests: {} passed, {} failed ====", this.passed, this.failures.size());
		for (String failure : this.failures) {
			LOG.error("FAILED: {}", failure);
		}
		if (!this.failures.isEmpty()) {
			throw new AssertionError(this.failures.size() + " Deadwake test(s) failed: " + this.failures);
		}
	}

	// ------------------------------------------------------------------ helpers

	private interface Check {
		void run() throws Exception;
	}

	private void run(String name, Check check) {
		String only = System.getenv("DEADWAKE_TEST_ONLY");
		if (only != null && !only.isBlank() && !name.contains(only)) {
			return;
		}
		LOG.info("---- TEST: {}", name);
		try {
			check.run();
			this.passed++;
			LOG.info("PASS: {}", name);
		} catch (Throwable t) {
			this.failures.add(name + ": " + t.getMessage());
			LOG.error("state at failure: screen {}, paused {}", (Object) this.context.computeOnClient(mc -> String.valueOf(mc.gui.screen())),
				(Object) this.context.computeOnClient(mc -> mc.isPaused()));
			LOG.error("FAIL: {}", name, t);
		} finally {
			resetPlayer();
		}
	}

	private static void check(boolean condition, String message) {
		if (!condition) {
			throw new AssertionError(message);
		}
	}

	private void cmd(String command) {
		this.server.runCommand(command);
	}

	private static ServerPlayer player(MinecraftServer server) {
		return server.getPlayerList().getPlayers().getFirst();
	}

	private <T> T onServer(java.util.function.Function<MinecraftServer, T> fn) {
		return this.server.computeOnServer(fn::apply);
	}

	private void resetPlayer() {
		// A test that killed the player by accident must not break every test after it.
		boolean dead = this.context.computeOnClient(mc -> mc.gui.screen() instanceof DeathScreen);
		if (dead) {
			LOG.warn("player was dead after a test; respawning");
			// The respawn button only becomes clickable a moment after the death screen opens.
			this.context.waitTicks(30);
			this.context.clickScreenButton("deathScreen.respawn");
			this.context.waitFor(mc -> mc.gui.screen() == null && mc.player != null && mc.player.isAlive(), 600);
		}
		this.context.runOnClient(mc -> {
			if (mc.gui.screen() != null && !(mc.gui.screen() instanceof DeathScreen)) {
				mc.gui.setScreen(null);
			}
		});
		this.server.runOnServer(s -> {
			ServerPlayer p = player(s);
			InfectionManager.cure(p);
			InfectionManager.stopBleeding(p);
			p.removeAllEffects();
			p.setHealth(p.getMaxHealth());
			p.getFoodData().setFoodLevel(20);
			p.getInventory().clearContent();
			io.github.trapnouz.deadwake.backpack.Backpacks.setWorn(p, ItemStack.EMPTY);
			ServerLevel level = p.level();
			for (Zombie z : level.getEntitiesOfClass(Zombie.class, p.getBoundingBox().inflate(256))) {
				z.discard();
			}
			for (ItemEntity item : level.getEntitiesOfClass(ItemEntity.class, p.getBoundingBox().inflate(256))) {
				item.discard();
			}
			for (var part : level.getEntitiesOfClass(io.github.trapnouz.deadwake.zombie.BodyPartEntity.class, p.getBoundingBox().inflate(256))) {
				part.discard();
			}
		});
		cmd("gamemode survival @a");
		waitTicks(5);
	}

	/** Puts an item in the selected hotbar slot and holds right-click until it's used up. */
	private void useItem(Item item, int holdTicks) {
		this.server.runOnServer(s -> {
			ServerPlayer p = player(s);
			p.getInventory().setSelectedSlot(0);
			p.getInventory().setItem(0, new ItemStack(item));
		});
		waitTicks(5);
		this.context.runOnClient(mc -> mc.player.getInventory().setSelectedSlot(0));
		waitTicks(2);
		// Hold right-click until the server has really used the item up (it lags behind the client
		// on slow machines), rather than for a fixed time.
		this.context.getInput().holdKey(options -> options.keyUse);
		try {
			this.server.waitFor(srv -> !player(srv).getInventory().getItem(0).is(item), holdTicks * 6 + 200);
		} finally {
			this.context.getInput().releaseKey(options -> options.keyUse);
		}
		this.waitTicks(5);
	}

	/**
	 * Waits for game ticks on both sides: the client's, and then until the server has also run that
	 * many. The integrated server can fall behind the client on a slow machine, and most checks here
	 * are about things the server does on a timer.
	 */
	private void waitTicks(int ticks) {
		int start = onServer(MinecraftServer::getTickCount);
		this.context.waitTicks(ticks);
		// Singleplayer pauses the server behind pause screens (like the settings screen).
		boolean paused = this.context.computeOnClient(mc -> mc.isPaused());
		if (!paused) {
			this.server.waitFor(srv -> srv.getTickCount() >= start + ticks, ticks * 10 + 400);
		}
	}

	private InfectionData data() {
		return onServer(s -> InfectionManager.get(player(s)));
	}

	private void setPlayerPos(double x, double y, double z) {
		cmd("tp @a " + x + " " + y + " " + z + " 180 15");
		waitTicks(5);
	}

	// ------------------------------------------------------------------ tests

	private void testRecipes() {
		for (String id : List.of("bandage", "bandage_from_wool", "disinfectant", "antibiotics", "zombie_cure_serum")) {
			boolean present = onServer(s -> s.getRecipeManager()
				.byKey(ResourceKey.create(Registries.RECIPE, Identifier.fromNamespaceAndPath("deadwake", id))).isPresent());
			check(present, "missing recipe deadwake:" + id);
		}
	}

	private void testChestLoot() {
		int medical = onServer(s -> {
			ServerPlayer p = player(s);
			int count = 0;
			for (int i = 0; i < 60; i++) {
				var table = s.reloadableRegistries().getLootTable(net.minecraft.world.level.storage.loot.BuiltInLootTables.VILLAGE_PLAINS_HOUSE);
				var params = new net.minecraft.world.level.storage.loot.LootParams.Builder(p.level())
					.withParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.ORIGIN, p.position())
					.create(net.minecraft.world.level.storage.loot.parameters.LootContextParamSets.CHEST);
				for (ItemStack stack : table.getRandomItems(params)) {
					if (stack.is(ModItems.BANDAGE) || stack.is(ModItems.DISINFECTANT) || stack.is(ModItems.ANTIBIOTICS)
						|| stack.is(ModItems.ZOMBIE_CURE_SERUM)) {
						count++;
					}
				}
			}
			return count;
		});
		LOG.info("medical items found in 60 village chests: {}", medical);
		check(medical >= 5, "expected medical items in village chest loot, got " + medical);
	}

	private void testConfigUpgrade() {
		String keys = "\"startDay\":%d,\"speed\":%s,\"health\":%s,\"damage\":%s,\"capPerPlayer\":%d,\"groupMin\":%d,\"groupMax\":%d,"
			+ "\"biteChance\":%s,\"reinforcementScale\":%s,\"hordeChance\":%s,\"hordeMin\":%d,\"hordeMax\":%d";
		String oldTiers = "[" + String.join(",",
			"{" + String.format(java.util.Locale.ROOT, keys, 1, "0.15", "20.0", "3.0", 8, 1, 2, "0.05", "0.0", "0.0", 0, 0) + "}",
			"{" + String.format(java.util.Locale.ROOT, keys, 4, "0.17", "22.0", "4.0", 12, 1, 3, "0.08", "0.25", "0.15", 10, 14) + "}",
			"{" + String.format(java.util.Locale.ROOT, keys, 8, "0.19", "26.0", "5.0", 16, 2, 4, "0.12", "0.5", "0.25", 12, 18) + "}",
			"{" + String.format(java.util.Locale.ROOT, keys, 15, "0.21", "30.0", "6.0", 20, 2, 5, "0.15", "0.75", "0.35", 14, 22) + "}",
			"{" + String.format(java.util.Locale.ROOT, keys, 30, "0.23", "34.0", "7.0", 26, 3, 6, "0.2", "1.0", "0.5", 16, 25) + "}") + "]";

		DeadwakeConfig upgraded = DeadwakeConfig.fromJson("{\"tiers\":" + oldTiers + ",\"minSpawnDistance\":30}");
		check(upgraded.tiers.getFirst().speed == DeadwakeConfig.defaultTiers().getFirst().speed
				&& upgraded.tiers.getFirst().capPerPlayer == DeadwakeConfig.defaultTiers().getFirst().capPerPlayer,
			"an untouched old tier table should move to the new defaults, day 1 speed " + upgraded.tiers.getFirst().speed);
		check(upgraded.minSpawnDistance == 30, "other settings in the file should be kept");
		check(upgraded.configVersion == DeadwakeConfig.CURRENT_VERSION, "the file should be marked as upgraded");

		DeadwakeConfig custom = DeadwakeConfig.fromJson("{\"tiers\":" + oldTiers.replaceFirst("\"speed\":0.15", "\"speed\":0.12") + "}");
		check(custom.tiers.getFirst().speed == 0.12, "a customised tier table should be kept, got " + custom.tiers.getFirst().speed);

		// A 3.9 file (version 4 had no spawn mode or horde night setting) gets gradual spawning, horde nights off.
		DeadwakeConfig v4 = DeadwakeConfig.fromJson("{\"configVersion\":4,\"minSpawnDistance\":22}");
		check(v4.gradualSpawning() && v4.hordeNightEvery == 0 && v4.minSpawnDistance == 22 && v4.configVersion == DeadwakeConfig.CURRENT_VERSION,
			"a 3.9 config moves to gradual spawning and keeps its other settings");
		// A 4.0 to 4.4 file with zomboid spawning (the default then) eases into gradual spawning.
		DeadwakeConfig v5 = DeadwakeConfig.fromJson("{\"configVersion\":5,\"spawnMode\":\"zomboid\"}");
		check(v5.gradualSpawning(), "a 4.4 config with zomboid spawning moves to gradual spawning");
		DeadwakeConfig chosen = DeadwakeConfig.fromJson("{\"configVersion\":6,\"spawnMode\":\"zomboid\"}");
		check(chosen.zomboidSpawning(), "choosing zomboid spawning from 4.5 on is kept");
		DeadwakeConfig older = DeadwakeConfig.fromJson("{\"spawnMode\":\"around_player\"}");
		check(!older.zomboidSpawning() && !older.gradualSpawning(), "choosing the older spawner is kept");

		DeadwakeConfig current = DeadwakeConfig.fromJson("{\"configVersion\":2,\"tiers\":" + oldTiers + "}");
		check(current.tiers.getFirst().speed == 0.15, "an up-to-date file is never rewritten, even with old-looking numbers");
	}

	private void testTiers() {
		// Day 6 at 10:00 lies between the day 4 and day 8 anchors: its stats are in between, smoothly.
		cmd("time set " + (24000L * 5 + 4000));
		waitTicks(60);
		double[] stats = onServer(s -> {
			ServerPlayer p = player(s);
			Zombie z = EntityTypes.ZOMBIE.spawn(p.level(), p.blockPosition().offset(6, 0, 0), EntitySpawnReason.COMMAND);
			z.setBaby(false);
			z.setNoAi(true);
			return new double[] {z.getAttributeValue(Attributes.MOVEMENT_SPEED), z.getMaxHealth(), z.getAttributeValue(Attributes.ATTACK_DAMAGE)};
		});
		List<DeadwakeConfig.Tier> tiers = DeadwakeConfig.get().tiers;
		double t = (6 + 4000 / 24000.0 - tiers.get(1).startDay) / (tiers.get(2).startDay - tiers.get(1).startDay);
		double speed = tiers.get(1).speed + (tiers.get(2).speed - tiers.get(1).speed) * t;
		double health = tiers.get(1).health + (tiers.get(2).health - tiers.get(1).health) * t;
		double damage = tiers.get(1).damage + (tiers.get(2).damage - tiers.get(1).damage) * t;
		LOG.info("day 6 10:00: speed {} (expected {}), health {} ({}), damage {} ({})", stats[0], speed, stats[1], health, stats[2], damage);
		check(Math.abs(stats[0] - speed) < 1e-4, "day 6 speed should be between the day 4 and day 8 values");
		check(Math.abs(stats[1] - health) < 1e-3, "day 6 health should be between the day 4 and day 8 values");
		check(Math.abs(stats[2] - damage) < 1e-3, "day 6 damage should be between the day 4 and day 8 values");

		// The step version: Gradual Days off gives the tier's own numbers.
		DeadwakeConfig.get().gradualDays = false;
		double stepSpeed = onServer(s -> io.github.trapnouz.deadwake.difficulty.Threat.tierAt(6.2).speed);
		DeadwakeConfig.get().gradualDays = true;
		check(Math.abs(stepSpeed - tiers.get(1).speed) < 1e-9, "with gradual days off, day 6 uses tier 2's speed");

		cmd("time set 4000"); // back to day 1: loaded zombies are refreshed
		waitTicks(60);
		double now = onServer(s -> {
			ServerPlayer p = player(s);
			Zombie z = p.level().getEntitiesOfClass(Zombie.class, p.getBoundingBox().inflate(16)).getFirst();
			return z.getAttributeValue(Attributes.MOVEMENT_SPEED);
		});
		double day1 = io.github.trapnouz.deadwake.difficulty.Threat.tierAt(1 + 4000 / 24000.0).speed;
		check(Math.abs(now - day1) < 1e-4, "existing zombie should drop back to day 1's speed " + day1 + ", was " + now);
	}

	private void testNoSunBurn() {
		// Creative, so the zombie (day-1 zombies are quick enough to reach you) leaves the player alone.
		cmd("gamemode creative @a");
		cmd("time set 6000");
		waitTicks(10);
		int id = onServer(s -> {
			ServerPlayer p = player(s);
			Zombie z = EntityTypes.ZOMBIE.spawn(p.level(), p.blockPosition().offset(8, 0, 8), EntitySpawnReason.COMMAND);
			z.setBaby(false);
			return z.getId();
		});
		waitTicks(200);
		boolean ok = onServer(s -> {
			var e = player(s).level().getEntity(id);
			return e instanceof Zombie z && z.isAlive() && !z.isOnFire() && z.getHealth() >= z.getMaxHealth();
		});
		check(ok, "zombie burned or died in daylight");
		cmd("time set 1000");
	}

	private void testScratchAndDisinfectant() {
		DeadwakeConfig config = DeadwakeConfig.get();
		double oldScratch = config.scratchChance, oldInfect = config.scratchInfectionChance, oldLac = config.lacerationChance;
		double oldBite = config.tiers.getFirst().biteChance;
		config.scratchChance = 1.0;
		config.scratchInfectionChance = 1.0;
		config.lacerationChance = 0.0;
		config.tiers.getFirst().biteChance = 0.0;
		try {
			this.server.runOnServer(s -> {
				ServerPlayer p = player(s);
				Zombie z = EntityTypes.ZOMBIE.spawn(p.level(), p.blockPosition().offset(1, 0, 0), EntitySpawnReason.COMMAND);
				z.setBaby(false);
				z.setTarget(p);
			});
			this.server.waitFor(s -> player(s).getHealth() < player(s).getMaxHealth(), 400);
			this.server.runOnServer(s -> {
				for (Zombie z : player(s).level().getEntitiesOfClass(Zombie.class, player(s).getBoundingBox().inflate(16))) {
					z.discard();
				}
			});
		} finally {
			config.scratchChance = oldScratch;
			config.scratchInfectionChance = oldInfect;
			config.lacerationChance = oldLac;
			config.tiers.getFirst().biteChance = oldBite;
		}
		InfectionData data = data();
		check(data.infected(), "scratch with 100% infection chance should infect");
		check(data.stage() == InfectionStage.INCUBATING, "new infection should be incubating, was " + data.stage());
		boolean iconShown = onServer(s -> player(s).hasEffect(ModEffects.INFECTED));
		check(!iconShown, "incubating infection should be hidden (no Infected icon)");

		useItem(ModItems.DISINFECTANT, 45);
		check(!data().infected(), "disinfectant should cure an incubating infection");
		boolean bottle = onServer(s -> player(s).getInventory().getItem(0).is(Items.GLASS_BOTTLE));
		check(bottle, "disinfectant should leave an empty glass bottle");
	}

	private void testBleedingAndBandage() {
		cmd("execute as @p run deadwake bleed");
		waitTicks(30);
		check(data().bleedTicks() > 0, "player should be bleeding");
		check(onServer(s -> player(s).hasEffect(ModEffects.BLEEDING)), "Bleeding icon should show");
		float before = onServer(s -> player(s).getHealth());
		waitTicks(180);
		float after = onServer(s -> player(s).getHealth());
		check(after < before, "bleeding should hurt the player (" + before + " -> " + after + ")");
		this.context.takeScreenshot("bleeding_hud");

		useItem(ModItems.BANDAGE, 55);
		check(data().bleedTicks() == 0, "bandage should stop bleeding");
		check(!onServer(s -> player(s).hasEffect(ModEffects.BLEEDING)), "Bleeding icon should be removed");
		check(onServer(s -> player(s).getInventory().getItem(0).isEmpty()), "bandage should be used up");
	}

	private void testAntibiotics() {
		cmd("execute as @p run deadwake infect fever");
		waitTicks(40);
		check(data().stage() == InfectionStage.FEVER, "should be in fever");
		check(onServer(s -> player(s).hasEffect(ModEffects.INFECTED)), "Infected icon should show during fever");
		check(onServer(s -> player(s).hasEffect(MobEffects.HUNGER)), "fever should cause hunger");
		this.context.takeScreenshot("fever_hud");
		useItem(ModItems.ANTIBIOTICS, 30);
		check(!data().infected(), "antibiotics should cure fever");
		check(!onServer(s -> player(s).hasEffect(ModEffects.INFECTED)), "Infected icon should be removed after cure");

		cmd("execute as @p run deadwake infect sickness");
		waitTicks(40);
		check(data().stage() == InfectionStage.SICKNESS, "should be sick");
		check(onServer(s -> player(s).hasEffect(MobEffects.WEAKNESS)), "sickness should cause weakness");
		useItem(ModItems.ANTIBIOTICS, 30);
		check(data().stage() == InfectionStage.FEVER, "antibiotics should push sickness back to fever, was " + data().stage());

		cmd("execute as @p run deadwake infect terminal");
		waitTicks(40);
		useItem(ModItems.ANTIBIOTICS, 30);
		check(data().stage() == InfectionStage.TERMINAL, "antibiotics should not help a terminal infection");
	}

	private void testSerum() {
		cmd("execute as @p run deadwake infect terminal");
		waitTicks(40);
		check(onServer(s -> player(s).hasEffect(ModEffects.INFECTED)), "terminal infection should show the icon");
		this.context.takeScreenshot("terminal_hud");
		useItem(ModItems.ZOMBIE_CURE_SERUM, 70);
		check(!data().infected(), "serum should cure a terminal infection");
		check(onServer(s -> player(s).hasEffect(MobEffects.WEAKNESS)), "serum should leave the player weak");
		check(onServer(s -> player(s).getInventory().getItem(0).is(Items.GLASS_BOTTLE)), "serum should leave a glass bottle");
	}

	private void testMilk() {
		cmd("execute as @p run deadwake infect sickness");
		waitTicks(40);
		useItem(Items.MILK_BUCKET, 50);
		waitTicks(30);
		check(data().stage() == InfectionStage.SICKNESS, "milk must not cure the infection");
		check(onServer(s -> player(s).hasEffect(ModEffects.INFECTED)), "Infected icon should come back after milk");
	}

	private void testZombieBlood() {
		DeadwakeConfig config = DeadwakeConfig.get();
		double old = config.zombieBloodDropChance;
		// The loot table is built when data loads, so a high count of kills checks the drop exists at all.
		int found = onServer(s -> {
			ServerPlayer p = player(s);
			ServerLevel level = p.level();
			for (int i = 0; i < 80; i++) {
				Zombie z = EntityTypes.ZOMBIE.spawn(level, p.blockPosition().offset(3, 0, 0), EntitySpawnReason.COMMAND);
				z.setNoAi(true);
				z.hurtServer(level, level.damageSources().playerAttack(p), 1000.0F);
			}
			return 0;
		});
		waitTicks(10);
		found = onServer(s -> {
			int n = 0;
			for (ItemEntity item : player(s).level().getEntitiesOfClass(ItemEntity.class, player(s).getBoundingBox().inflate(16))) {
				if (item.getItem().is(ModItems.ZOMBIE_BLOOD)) {
					n += item.getItem().getCount();
				}
			}
			return n;
		});
		config.zombieBloodDropChance = old;
		LOG.info("zombie blood from 80 player kills: {}", found);
		check(found >= 1, "expected at least one zombie blood from 80 player kills (8% each)");
	}

	private void testNoise() {
		cmd("gamemode creative @a");
		int[] ids = onServer(s -> {
			ServerPlayer p = player(s);
			Zombie near = EntityTypes.ZOMBIE.spawn(p.level(), p.blockPosition().offset(16, 0, 0), EntitySpawnReason.COMMAND);
			Zombie far = EntityTypes.ZOMBIE.spawn(p.level(), p.blockPosition().offset(-40, 0, 0), EntitySpawnReason.COMMAND);
			near.setBaby(false);
			far.setBaby(false);
			near.setPersistenceRequired();
			far.setPersistenceRequired();
			return new int[] {near.getId(), far.getId()};
		});
		waitTicks(5);
		this.server.runOnServer(s -> {
			ServerPlayer p = player(s);
			io.github.trapnouz.deadwake.noise.NoiseSystem.makeNoise(p.level(), p.position(), 20.0);
		});
		// Track the closest each zombie gets: once it arrives it looks around and may wander off again.
		double[] dist = {Double.MAX_VALUE, Double.MAX_VALUE};
		for (int i = 0; i < 40; i++) {
			waitTicks(10);
			double[] now = onServer(s -> {
				ServerPlayer p = player(s);
				var near = p.level().getEntity(ids[0]);
				var far = p.level().getEntity(ids[1]);
				return new double[] {near == null ? -1 : near.distanceTo(p), far == null ? -1 : far.distanceTo(p)};
			});
			for (int k = 0; k < 2; k++) {
				dist[k] = now[k] < 0 ? -1 : Math.min(dist[k], now[k]);
			}
		}
		LOG.info("after noise: near zombie got within {} blocks, far zombie within {} blocks", dist[0], dist[1]);
		check(dist[0] >= 0 && dist[1] >= 0, "test zombies disappeared (near=" + dist[0] + ", far=" + dist[1] + ")");
		check(dist[0] < 5.0, "zombie 16 blocks away should walk to the noise, got only within " + dist[0]);
		check(dist[1] > 25.0, "zombie 40 blocks away should not hear a 20-block noise, came within " + dist[1]);
	}

	private void testDoorBreak() {
		cmd("gamemode spectator @a");
		BlockPos base = onServer(s -> player(s).blockPosition());
		// Build the hut 40 blocks east; watch from the south-east.
		BlockPos hut = base.offset(40, 0, 0);
		cmd("execute positioned " + hut.getX() + " " + hut.getY() + " " + hut.getZ() + " run deadwake testdoor 12");
		BlockPos door = hut.offset(0, 0, -5);
		// Watch from inside the hut, facing the door.
		cmd("tp @a " + (door.getX() + 1.5) + " " + door.getY() + " " + (door.getZ() - 3.5) + " 0 10");
		waitTicks(20);
		this.context.getInput().lookAt(door.above());
		waitTicks(160);
		this.context.takeScreenshot("door_cracking_early");
		waitTicks(120);
		this.context.takeScreenshot("door_cracking_late");
		int ticks = 0;
		boolean broken = false;
		while (ticks < 1200) {
			waitTicks(2);
			ticks += 2;
			broken = onServer(s -> !(player(s).level().getBlockState(door).getBlock() instanceof DoorBlock));
			if (broken) {
				break;
			}
		}
		check(broken, "12 zombies should break a wooden door within a minute");
		// Which side the horde was on when it broke through (they pour in straight after).
		double hordeZ = onServer(s -> player(s).level().getEntitiesOfClass(Zombie.class, new AABB(door).inflate(6)).stream()
			.mapToDouble(Zombie::getZ).average().orElse(door.getZ() + 3));
		// It comes off its frame and falls in, away from the horde, then lies flat on the floor.
		cmd("tp @a " + (door.getX() + 2.6) + " " + (door.getY() + 0.4) + " " + (door.getZ() - 2.6) + " facing " + (door.getX() + 0.5) + " "
			+ (door.getY() + 0.5) + " " + (door.getZ() - 0.6));
		waitTicks(io.github.trapnouz.deadwake.door.FallenDoor.landingTick() / 2);
		this.context.takeScreenshot("door_falling");
		waitTicks(io.github.trapnouz.deadwake.door.FallenDoor.landingTick() / 2 + 12);
		this.context.takeScreenshot("door_broken");
		double[] fallen = onServer(s -> {
			var doors = player(s).level().getEntitiesOfClass(io.github.trapnouz.deadwake.door.FallenDoor.class, new AABB(door).inflate(4));
			if (doors.isEmpty()) {
				return new double[0];
			}
			var d = doors.getFirst();
			return new double[] {d.getZ(), hordeZ, d.age(), io.github.trapnouz.deadwake.door.FallenDoor.angle(d.age())};
		});
		check(fallen.length > 0, "the broken door should fall to the floor");
		LOG.info("fallen door at z {} (frame z {}), zombies around z {}, age {}, angle {}", fallen[0], door.getZ() + 0.5, fallen[1], fallen[2], fallen[3]);
		check(Math.signum(fallen[0] - (door.getZ() + 0.5)) != Math.signum(fallen[1] - (door.getZ() + 0.5)),
			"the door should fall away from the zombies that broke it");
		check(Math.abs(fallen[3] - Math.PI / 2) < 0.02, "the door should end up flat on the floor");
		// It stays there, and can be picked back up.
		waitTicks(60);
		int stillThere = onServer(s -> player(s).level().getEntitiesOfClass(io.github.trapnouz.deadwake.door.FallenDoor.class,
			new AABB(door).inflate(4)).size());
		check(stillThere == 1, "the fallen door should stay on the floor");
		this.server.runOnServer(s -> {
			for (var e : player(s).level().getEntitiesOfClass(net.minecraft.world.entity.npc.villager.Villager.class,
				new AABB(hut).inflate(20))) {
				e.discard();
			}
		});
	}

	private void testSpawner() {
		cmd("gamemode creative @a");
		cmd("gamerule spawn_mobs true");
		cmd("time set 18000"); // night, day 1
		BlockPos spawn = onServer(s -> s.overworld().getRespawnData().pos());
		int safe = DeadwakeConfig.get().spawnSafeZoneByDay.getFirst();
		// Near world spawn: nothing should appear inside the safe zone.
		setPlayerPos(spawn.getX() + 0.5, spawn.getY(), spawn.getZ() + 0.5);
		Set<Integer> seen = new HashSet<>();
		List<String> problems = new ArrayList<>();
		int maxNearby = 0;
		// Poll every 2 ticks so a zombie is measured right where it spawned.
		for (int i = 0; i < 300; i++) {
			waitTicks(2);
			int[] result = onServer(s -> {
				ServerPlayer p = player(s);
				List<Zombie> zombies = p.level().getEntitiesOfClass(Zombie.class, p.getBoundingBox().inflate(80));
				int nearby = 0;
				for (Zombie z : zombies) {
					if (z.distanceTo(p) <= 64) {
						nearby++;
					}
					if (seen.add(z.getId())) {
						double fromPlayer = Math.sqrt(z.distanceToSqr(p));
						double dx = z.getX() - spawn.getX(), dz = z.getZ() - spawn.getZ();
						double fromSpawn = Math.sqrt(dx * dx + dz * dz);
						if (fromPlayer < 23) {
							problems.add("zombie spawned " + (int) fromPlayer + " blocks from the player");
						}
						if (fromSpawn < safe - 1) {
							problems.add("zombie spawned " + (int) fromSpawn + " blocks from world spawn (safe zone " + safe + ")");
						}
					}
				}
				return new int[] {nearby};
			});
			maxNearby = Math.max(maxNearby, result[0]);
		}
		LOG.info("spawner: {} zombies seen near spawn, max {} within 64 blocks", seen.size(), maxNearby);
		check(problems.isEmpty(), String.join("; ", problems));
		check(!seen.isEmpty(), "spawner should spawn zombies at night outside the safe zone");
		// The limit at this moment (day 1's night limit has grown a little by midnight).
		int cap = onServer(s -> io.github.trapnouz.deadwake.spawn.ZombieSpawner.limitFor(player(s)));
		check(maxNearby <= cap, "day 1 night limit is " + cap + " per player, saw " + maxNearby);
		cmd("gamerule spawn_mobs false");
		cmd("time set 1000");
	}

	private void testCaves() {
		cmd("gamemode creative @a");
		BlockPos spawn = onServer(s -> s.overworld().getRespawnData().pos());
		// A big dark cave far from world spawn, deep underground.
		setPlayerPos(spawn.getX() + 300.5, 100, spawn.getZ() + 300.5);
		waitTicks(40);
		// Works on flat and normal worlds: the cave sits 25 blocks down when there's room,
		// otherwise it's buried under a thick rock layer.
		BlockPos c = onServer(s -> {
			ServerLevel level = player(s).level();
			int surface = level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
				spawn.getX() + 300, spawn.getZ() + 300);
			return new BlockPos(spawn.getX() + 300, Math.max(level.getMinY() + 2, surface - 25), spawn.getZ() + 300);
		});
		for (int dx = -48; dx < 48; dx += 32) {
			for (int dz = -48; dz < 48; dz += 32) {
				String a = (c.getX() + dx) + " " + (c.getY() - 1) + " " + (c.getZ() + dz);
				String b = (c.getX() + dx + 31) + " " + (c.getY() + 18) + " " + (c.getZ() + dz + 31);
				cmd("fill " + a + " " + b + " stone");
				String a2 = (c.getX() + dx) + " " + c.getY() + " " + (c.getZ() + dz);
				String b2 = (c.getX() + dx + 31) + " " + (c.getY() + 4) + " " + (c.getZ() + dz + 31);
				cmd("fill " + a2 + " " + b2 + " air");
			}
		}
		setPlayerPos(c.getX() + 0.5, c.getY(), c.getZ() + 0.5);
		boolean underground = onServer(s -> io.github.trapnouz.deadwake.spawn.ZombieSpawner.isUnderground(
			player(s).level(), player(s).blockPosition(), DeadwakeConfig.get().caveDepth));
		check(underground, "the test cave should count as underground");
		cmd("gamerule spawn_mobs true");
		cmd("time set 6000"); // midday: caves are dark anyway
		int found = 0;
		for (int i = 0; i < 60 && found == 0; i++) {
			waitTicks(10);
			found = onServer(s -> {
				ServerPlayer p = player(s);
				int n = 0;
				for (Zombie z : p.level().getEntitiesOfClass(Zombie.class, p.getBoundingBox().inflate(48, 20, 48))) {
					if (!p.level().canSeeSky(z.blockPosition())) {
						n++;
					}
				}
				return n;
			});
		}
		cmd("gamerule spawn_mobs false");
		cmd("time set 1000");
		LOG.info("cave: {} zombies spawned underground", found);
		check(found > 0, "zombies should spawn in a dark cave around an underground player");

		// Cave buff: compare a zombie in the cave with one on the surface.
		int[] ids = onServer(s -> {
			ServerPlayer p = player(s);
			Zombie cave = EntityTypes.ZOMBIE.spawn(p.level(), c.offset(6, 0, 6), EntitySpawnReason.COMMAND);
			BlockPos top = p.level().getHeightmapPos(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, c.offset(6, 0, 6));
			Zombie surface = EntityTypes.ZOMBIE.spawn(p.level(), top, EntitySpawnReason.COMMAND);
			for (Zombie z : new Zombie[] {cave, surface}) {
				z.setBaby(false);
				z.setPersistenceRequired();
			}
			return new int[] {cave.getId(), surface.getId()};
		});
		waitTicks(45);
		double[] stats = onServer(s -> {
			ServerLevel level = player(s).level();
			Zombie cave = (Zombie) level.getEntity(ids[0]);
			Zombie surface = (Zombie) level.getEntity(ids[1]);
			return new double[] {
				cave.getAttributeValue(Attributes.MOVEMENT_SPEED), surface.getAttributeValue(Attributes.MOVEMENT_SPEED),
				cave.getAttributeValue(Attributes.ATTACK_DAMAGE), surface.getAttributeValue(Attributes.ATTACK_DAMAGE),
				cave.getMaxHealth(), surface.getMaxHealth(), cave.getHealth(),
				io.github.trapnouz.deadwake.zombie.CaveZombies.isCaveZombie(surface) ? 1 : 0};
		});
		LOG.info("cave zombie speed {} vs {}, damage {} vs {}, health {} vs {} (current {})",
			stats[0], stats[1], stats[2], stats[3], stats[4], stats[5], stats[6]);
		// Real walking speed goes with the square of the speed stat.
		double realRatio = (stats[0] * stats[0]) / (stats[1] * stats[1]);
		check(Math.abs(realRatio - 2.0) < 0.01, "cave zombies should really move 2x as fast, got " + realRatio + "x (stat " + stats[0] + " vs " + stats[1] + ")");
		check(Math.abs(stats[2] / stats[3] - 2.0) < 0.01, "cave zombies should hit 2x as hard, got " + stats[2] + " vs " + stats[3]);
		check(stats[4] > stats[5] && stats[6] == stats[4], "cave zombies should have more health, and start at full");
		check(stats[7] == 0, "a surface zombie should not get the cave buff");

		// Leaving the cave removes the buff.
		this.server.runOnServer(s -> {
			ServerLevel level = player(s).level();
			Zombie cave = (Zombie) level.getEntity(ids[0]);
			Zombie surface = (Zombie) level.getEntity(ids[1]);
			cave.teleportTo(surface.getX() + 1, surface.getY(), surface.getZ());
		});
		waitTicks(45);
		double[] after = onServer(s -> {
			ServerLevel level = player(s).level();
			Zombie cave = (Zombie) level.getEntity(ids[0]);
			Zombie surface = (Zombie) level.getEntity(ids[1]);
			return new double[] {cave.getAttributeValue(Attributes.MOVEMENT_SPEED), surface.getAttributeValue(Attributes.MOVEMENT_SPEED),
				cave.getHealth(), cave.getMaxHealth()};
		});
		check(Math.abs(after[0] - after[1]) < 1e-6, "the cave buff should go away on the surface, speed " + after[0] + " vs " + after[1]);
		check(after[2] <= after[3], "health should be clamped to the normal maximum");
	}

	/** Spawns a frozen zombie 2.5 blocks north of the player, facing the player. */
	/** A clear, flat stone stage 20 blocks east of spawn; returns the floor's top centre. */
	private BlockPos stage(int dx, int dz, int half) {
		BlockPos spawn = onServer(s -> s.overworld().getRespawnData().pos());
		// Creative while hanging in the air over the spot, so the wait for the chunk isn't a fatal fall.
		cmd("gamemode creative @a");
		setPlayerPos(spawn.getX() + dx + 0.5, 120, spawn.getZ() + dz + 0.5);
		waitTicks(20);
		BlockPos top = onServer(s -> s.overworld().getHeightmapPos(
			net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, spawn.offset(dx, 0, dz)));
		cmd("fill " + (top.getX() - half) + " " + (top.getY() - 1) + " " + (top.getZ() - half) + " " + (top.getX() + half) + " "
			+ (top.getY() - 1) + " " + (top.getZ() + half) + " stone");
		cmd("fill " + (top.getX() - half) + " " + top.getY() + " " + (top.getZ() - half) + " " + (top.getX() + half) + " "
			+ (top.getY() + 6) + " " + (top.getZ() + half) + " air");
		cmd("kill @e[type=!player,distance=..40]");
		setPlayerPos(top.getX() + 0.5, top.getY(), top.getZ() + 0.5);
		cmd("gamemode survival @a");
		return top;
	}

	private int spawnFrozen(net.minecraft.world.entity.EntityType<? extends Zombie> type, double x, double y, double z, float yaw) {
		return onServer(s -> {
			Zombie zombie = type.spawn(s.overworld(), BlockPos.containing(x, y, z), EntitySpawnReason.COMMAND);
			zombie.setNoAi(true);
			zombie.setPersistenceRequired();
			zombie.snapTo(x, y, z, yaw, 0.0F);
			zombie.setYHeadRot(yaw);
			zombie.yBodyRot = yaw;
			return zombie.getId();
		});
	}

	/** Strikes a frozen zombie with an item from straight in front, at a height on its body. */
	private void strike(int id, ItemStack weapon, double heightFraction) {
		this.server.runOnServer(s -> {
			ServerPlayer p = player(s);
			Zombie z = (Zombie) p.level().getEntity(id);
			p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, weapon.copy());
			p.snapTo(z.getX(), z.getY(), z.getZ() + 2.0, 180.0F, 0.0F);
			p.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, z.position().add(0, z.getBbHeight() * heightFraction, 0));
			z.setHealth(z.getMaxHealth());
			z.setInvulnerableTime(0);
			p.attack(z);
			z.setHealth(z.getMaxHealth());
		});
		// A full swing each time: wait for the attack to recharge.
		waitTicks(14);
	}

	private List<io.github.trapnouz.deadwake.zombie.WoundMarks.Mark> marks(int id) {
		return onServer(s -> {
			var e = s.overworld().getEntity(id);
			if (e == null) {
				throw new AssertionError("zombie " + id + " is gone");
			}
			return io.github.trapnouz.deadwake.zombie.WoundMarks.get(e);
		});
	}

	private static boolean i_sword_head(int[] ids) {
		return ids.length > 1;
	}

	private void testWeaponWounds() {
		cmd("time set 1000");
		cmd("gamemode survival @a");
		BlockPos top = stage(-24, 0, 9);
		int y = top.getY();
		double cx = top.getX() + 0.5;
		double cz = top.getZ() + 0.5;
		// Each zombie faces south, toward where the player strikes from.
		int axe = spawnFrozen(EntityTypes.ZOMBIE, cx - 6, y, cz - 3, 0.0F);
		int sword = spawnFrozen(io.github.trapnouz.deadwake.registry.ModEntities.RUNNER, cx - 3, y, cz - 3, 0.0F);
		int mace = spawnFrozen(EntityTypes.ZOMBIE, cx, y, cz - 3, 0.0F);
		int pick = spawnFrozen(EntityTypes.HUSK, cx + 3, y, cz - 3, 0.0F);
		int arrow = spawnFrozen(EntityTypes.ZOMBIE, cx + 6, y, cz - 3, 0.0F);
		int sburg = spawnFrozen(io.github.trapnouz.deadwake.registry.ModEntities.SBURG, cx + 1.5, y, cz - 8, 0.0F);
		waitTicks(5);

		strike(axe, new ItemStack(Items.IRON_AXE), 0.9);
		strike(sword, new ItemStack(Items.IRON_SWORD), 0.55);
		strike(sword, new ItemStack(Items.IRON_SWORD), 0.9);
		strike(mace, new ItemStack(Items.MACE), 0.9);
		strike(pick, new ItemStack(Items.IRON_PICKAXE), 0.88);
		strike(sburg, new ItemStack(Items.DIAMOND_AXE), 0.6);
		strike(sburg, new ItemStack(Items.MACE), 0.45);
		cmd("summon arrow " + (cx + 6) + " " + (y + 1.75) + " " + (cz - 1.6) + " {Motion:[0.0d,0.0d,-1.5d]}");
		waitTicks(10);
		this.server.runOnServer(s -> player(s).setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, ItemStack.EMPTY));

		String[] names = {"axe", "sword", "mace", "pickaxe", "arrow", "sburg"};
		int[] ids = {axe, sword, mace, pick, arrow, sburg};
		for (int i = 0; i < ids.length; i++) {
			int id = ids[i];
			String state = onServer(s -> {
				var e = s.overworld().getEntity(id);
				return e == null ? "gone" : e instanceof Zombie z ? "health " + z.getHealth() + (z.isDeadOrDying() ? " dead" : "") : e.toString();
			});
			LOG.info("{}: {}", names[i], state);
		}
		for (int i = 0; i < ids.length; i++) {
			LOG.info("{} marks: {}", names[i], marks(ids[i]));
		}
		java.util.function.BiPredicate<Integer, io.github.trapnouz.deadwake.zombie.WoundMarks.Type> has = (id, type) ->
			marks(id).stream().anyMatch(m -> m.kind() == type);
		check(has.test(axe, io.github.trapnouz.deadwake.zombie.WoundMarks.Type.CHOP) && marks(axe).getFirst().part() == io.github.trapnouz.deadwake.zombie.WoundMarks.HEAD,
			"an axe to the head should leave a chop in the head");
		check(marks(sword).stream().filter(m -> m.kind() == io.github.trapnouz.deadwake.zombie.WoundMarks.Type.SLASH).count() == 2,
			"two sword hits should leave two slashes");
		check(marks(sword).stream().anyMatch(m -> m.part() == io.github.trapnouz.deadwake.zombie.WoundMarks.BODY), "the chest slash should be on the torso");
		check(has.test(mace, io.github.trapnouz.deadwake.zombie.WoundMarks.Type.CRUSH), "a mace should cave the head in");
		check(has.test(pick, io.github.trapnouz.deadwake.zombie.WoundMarks.Type.PIERCE), "a pickaxe should punch a hole");
		check(has.test(arrow, io.github.trapnouz.deadwake.zombie.WoundMarks.Type.HOLE), "an arrow should leave a small hole");
		check(marks(axe).getFirst().face() == 4, "a blow from the front should land on the front of the head, face " + marks(axe).getFirst().face());

		// Close-ups of each.
		this.context.runOnClient(mc -> { if (!mc.gui.hud.isHidden()) mc.gui.hud.toggle(); });
		cmd("gamemode spectator @a");
		double[] heights = {0.9, 0.62, 0.9, 0.9, 0.9};
		for (int i = 0; i < 5; i++) {
			int id = ids[i];
			double h = heights[i];
			double[] at = onServer(s -> {
				var e = s.overworld().getEntity(id);
				return new double[] {e.getX(), e.getY() + e.getBbHeight() * h, e.getZ()};
			});
			// A little to one side, so the depth of the cut shows.
			cmd("tp @a " + (at[0] + 0.45) + " " + (at[1] - 1.62 - 0.35) + " " + (at[2] + 1.05) + " facing " + at[0] + " " + (at[1] - 0.6) + " " + at[2]);
			waitTicks(4);
			this.context.takeScreenshot("wound_" + names[i]);
		}
		if (i_sword_head(ids)) {
			double[] at = onServer(s -> {
				var e = s.overworld().getEntity(sword);
				return new double[] {e.getX(), e.getY() + e.getBbHeight() * 0.9, e.getZ()};
			});
			cmd("tp @a " + (at[0] - 0.5) + " " + (at[1] - 1.62 - 0.35) + " " + (at[2] + 1.0) + " facing " + at[0] + " " + (at[1] - 0.6) + " " + at[2]);
			waitTicks(4);
			this.context.takeScreenshot("wound_sword_head");
		}
		double[] sb = onServer(s -> {
			var e = s.overworld().getEntity(sburg);
			return new double[] {e.getX(), e.getY(), e.getZ()};
		});
		cmd("tp @a " + (sb[0] + 1.0) + " " + (sb[1] + 0.6) + " " + (sb[2] + 2.4) + " facing " + sb[0] + " " + (sb[1] + 1.5) + " " + sb[2]);
		waitTicks(4);
		this.context.takeScreenshot("wound_sburg");
		cmd("tp @a " + cx + " " + (y + 1.3) + " " + (cz + 2.5) + " facing " + cx + " " + (y + 1.2) + " " + (cz - 3));
		waitTicks(4);
		this.context.takeScreenshot("wound_lineup");

		// Marks are saved with the zombie.
		boolean saved = onServer(s -> {
			Zombie z = (Zombie) s.overworld().getEntity(axe);
			var output = net.minecraft.world.level.storage.TagValueOutput.createWithoutContext(net.minecraft.util.ProblemReporter.DISCARDING);
			z.saveWithoutId(output);
			return output.buildResult().toString().contains("wound_marks");
		});
		check(saved, "wound marks should be saved with the zombie");
		cmd("kill @e[type=!player,distance=..40]");
		cmd("gamemode survival @a");
		this.context.runOnClient(mc -> { if (mc.gui.hud.isHidden()) mc.gui.hud.toggle(); });
	}

	private void testSpawnCurveAndHordes() {
		DeadwakeConfig config = DeadwakeConfig.get();
		// Which kinds spawn: sampled straight from the spawner's choice, by day and time of day.
		java.util.function.BiFunction<Long, Boolean, int[]> sample = (day, night) -> {
			cmd("time set " + (24000L * (day - 1) + (night ? 18000 : 6000)));
			waitTicks(5);
			return onServer(s -> {
				ServerLevel level = s.overworld();
				var random = net.minecraft.util.RandomSource.create(42);
				int[] counts = new int[io.github.trapnouz.deadwake.zombie.variant.ZombieKind.values().length];
				for (int i = 0; i < 20000; i++) {
					counts[io.github.trapnouz.deadwake.spawn.ZombieSpawner.pickKind(level, random, false).ordinal()]++;
				}
				return counts;
			});
		};
		int[] day1 = sample.apply(1L, true);
		int[] day1Noon = sample.apply(1L, false);
		int[] day4 = sample.apply(4L, true);
		int[] day10 = sample.apply(10L, true);
		int[] day10Noon = sample.apply(10L, false);
		LOG.info("kinds per 20000 (walker, crawler, runner, sburg, breacher, rotcap): day 1 night {}, day 1 noon {}, day 4 night {}, day 10 night {}, day 10 noon {}",
			java.util.Arrays.toString(day1), java.util.Arrays.toString(day1Noon), java.util.Arrays.toString(day4), java.util.Arrays.toString(day10),
			java.util.Arrays.toString(day10Noon));
		check(day1[1] > 1500 && day1[2] == 0 && day1[3] == 0, "day 1: walkers and crawlers only");
		check(day4[2] > 0 && day4[3] == 0, "runners from day " + config.runner.startDay + ", no sburgs yet");
		check(day10[3] > 0 && day10[3] < day10[2] && day10[2] < day10[0], "by day 10 sburgs appear, rarer than runners, rarer than walkers");
		check(day10Noon[2] < day10[2] * 0.5 && day10Noon[3] < day10[3], "runners and sburgs mostly come out at night");
		int rotcap = io.github.trapnouz.deadwake.zombie.variant.ZombieKind.ROTCAP.ordinal();
		check(day1[rotcap] == 0 && day4[rotcap] > 0 && day10[rotcap] > day4[rotcap] && day10Noon[rotcap] < day10[rotcap] * 0.5,
			"rotcaps from day 4, more as the days pass, mostly at night");

		// Night makes every zombie quicker and stronger; dawn takes it back.
		cmd("time set 6000");
		waitTicks(60);
		BlockPos top = stage(0, 30, 6);
		cmd("time set 6000");
		waitTicks(60);
		int id = spawnFrozen(EntityTypes.ZOMBIE, top.getX() + 0.5, top.getY(), top.getZ() - 3.5, 0.0F);
		java.util.function.Supplier<double[]> stats = () -> onServer(s -> {
			Zombie z = (Zombie) s.overworld().getEntity(id);
			return new double[] {z.getAttributeValue(Attributes.MOVEMENT_SPEED), z.getAttributeValue(Attributes.ATTACK_DAMAGE)};
		});
		double[] noon = stats.get();
		cmd("time set 16000"); // 22:00, full night
		waitTicks(60);
		double[] night = stats.get();
		cmd("time set 13500"); // 19:30, halfway through dusk
		waitTicks(60);
		double[] dusk = stats.get();
		cmd("time set 4000"); // 10:00 the next morning
		waitTicks(60);
		double[] morning = stats.get();
		LOG.info("damage at dusk (19:30) {}: between {} and {}", dusk[1], noon[1], night[1]);
		check(dusk[1] > noon[1] + 0.01 && dusk[1] < night[1] - 0.01, "the night boost should fade in through dusk");
		LOG.info("speed/damage at noon {}/{}, night {}/{}, next morning {}/{}", noon[0], noon[1], night[0], night[1], morning[0], morning[1]);
		// Compared with what that exact time of day 1 should be without the night (they grow all day too).
		double daySpeedAtNight = io.github.trapnouz.deadwake.difficulty.Threat.tierAt(1 + 16000 / 24000.0).speed;
		double daySpeedMorning = io.github.trapnouz.deadwake.difficulty.Threat.tierAt(1 + 4000 / 24000.0).speed;
		double dayDamageAtNight = io.github.trapnouz.deadwake.difficulty.Threat.tierAt(1 + 16000 / 24000.0).damage;
		check(Math.abs(night[0] / daySpeedAtNight - Math.sqrt(config.nightSpeedMultiplier)) < 1e-3, "zombies should be quicker at night");
		check(Math.abs(night[1] / dayDamageAtNight - config.nightDamageMultiplier) < 1e-3, "zombies should hit harder at night");
		check(Math.abs(morning[0] - daySpeedMorning) < 1e-4, "by 10:00 they should be back to their day speed");

		// The chance of a wandering horde: none in the cooldown, then rising the longer it has been.
		double inCooldown = io.github.trapnouz.deadwake.spawn.WanderingHordes.chance(config.wanderingHordeCooldownTicks - 1, config);
		double justAfter = io.github.trapnouz.deadwake.spawn.WanderingHordes.chance(config.wanderingHordeCooldownTicks, config);
		double dayLater = io.github.trapnouz.deadwake.spawn.WanderingHordes.chance(config.wanderingHordeCooldownTicks + 24000, config);
		LOG.info("wandering horde chance per check: cooldown {}, just after {}, a day later {}", inCooldown, justAfter, dayLater);
		check(inCooldown == 0 && justAfter > 0 && dayLater > justAfter * 2.5, "horde chance: cooldown, then rising");

		// One appears, all together, somewhere around the player, and roams as a group.
		cmd("kill @e[type=!player,distance=..200]");
		cmd("time set " + (24000L * 2 + 6000));
		cmd("gamemode survival @a");
		waitTicks(5);
		// Within the test world's ticking range (mobs further out don't move until a player comes near).
		int maxDistance = config.wanderingHordeMaxDistance;
		// (Its zombies can spread a few blocks past where it's placed, so well inside the ticking range.)
		config.wanderingHordeMaxDistance = 64;
		int size = onServer(s -> io.github.trapnouz.deadwake.spawn.WanderingHordes.spawn(s.overworld(), player(s), s.overworld().getRandom()));
		config.wanderingHordeMaxDistance = maxDistance;
		check(size >= 7, "a wandering horde should spawn, got " + size);
		java.util.function.Supplier<double[]> spread = () -> onServer(s -> {
			ServerPlayer p = player(s);
			List<Zombie> horde = p.level().getEntitiesOfClass(Zombie.class, p.getBoundingBox().inflate(160),
				z -> z.getAttached(io.github.trapnouz.deadwake.spawn.WanderingHordes.HORDE) != null);
			double mx = horde.stream().mapToDouble(Zombie::getX).average().orElse(0);
			double mz = horde.stream().mapToDouble(Zombie::getZ).average().orElse(0);
			double radius = horde.stream().mapToDouble(z -> Math.hypot(z.getX() - mx, z.getZ() - mz)).max().orElse(0);
			return new double[] {horde.size(), mx, mz, radius, Math.hypot(mx - p.getX(), mz - p.getZ())};
		});
		double[] start = spread.get();
		LOG.info("wandering horde of {} at {} blocks from the player, spread over {} blocks", (int) start[0], start[4], start[3]);
		check(start[4] >= config.wanderingHordeMinDistance - 8 && start[4] <= 64 + 10,
			"the horde should appear " + config.wanderingHordeMinDistance + "-64 blocks away");
		check(start[3] < 16, "a horde appears together in one area");
		waitTicks(300);
		double[] later = spread.get();
		double moved = Math.hypot(later[1] - start[1], later[2] - start[2]);
		LOG.info("after 15 s the horde's middle moved {} blocks; spread {}", moved, later[3]);
		check(moved > 4, "the horde should roam");
		check(later[3] < 24, "the horde should stay together as it roams");
		cmd("kill @e[type=!player,distance=..200]");
		cmd("time set 1000");
	}

	// ------------------------------------------------------------------ video (only with DEADWAKE_VIDEO)

	private int videoFrame;

	/**
	 * Captures frames: the game runs at a quarter speed so every frame lands on its own tick, and
	 * played back at 20 frames a second the motion is real time.
	 */
	private void film(String scene, int frames, java.util.function.IntPredicate stop) {
		for (int i = 0; i < frames; i++) {
			this.context.takeScreenshot(String.format(java.util.Locale.ROOT, "video_%04d_%s", this.videoFrame++, scene));
			if (stop != null && stop.test(i)) {
				break;
			}
			this.context.waitTicks(1);
		}
	}

	private void recordVideo() {
		cmd("gamerule send_command_feedback false");
		cmd("time set 10500");
		cmd("gamerule advance_time false");
		BlockPos top = stage(24, 24, 12);
		int y = top.getY();
		double cx = top.getX() + 0.5;
		double cz = top.getZ() + 0.5;
		this.context.runOnClient(mc -> { if (!mc.gui.hud.isHidden()) mc.gui.hud.toggle(); });

		// 1. The new kinds coming for a villager, side on.
		int walker = spawnFrozen(EntityTypes.ZOMBIE, cx - 4.5, y, cz - 5, 0.0F);
		int crawler = spawnFrozen(io.github.trapnouz.deadwake.registry.ModEntities.CRAWLER, cx - 1.5, y, cz - 5, 0.0F);
		int runner = spawnFrozen(io.github.trapnouz.deadwake.registry.ModEntities.RUNNER, cx + 1.5, y, cz - 5, 0.0F);
		int sburg = spawnFrozen(io.github.trapnouz.deadwake.registry.ModEntities.SBURG, cx + 5.0, y, cz - 5, 0.0F);
		cmd("gamemode spectator @a");
		// (tp's "facing" aims from the feet, so targets are lowered by the eye height, 1.62.)
		cmd("tp @a " + (cx + 0.3) + " " + (y + 0.1) + " " + (cz + 4) + " facing " + (cx + 0.3) + " " + (y + 1.0 - 1.62) + " " + (cz - 5));
		waitTicks(10);
		cmd("tick rate 5");
		film("lineup", 20, null);
		this.server.runOnServer(s -> {
			ServerLevel level = s.overworld();
			var villager = EntityTypes.VILLAGER.spawn(level, BlockPos.containing(cx + 0.3, y, cz + 10), EntitySpawnReason.COMMAND);
			villager.setNoAi(true);
			villager.addEffect(new net.minecraft.world.effect.MobEffectInstance(MobEffects.RESISTANCE, 6000, 9));
			for (int id : new int[] {walker, crawler, runner}) {
				Zombie z = (Zombie) level.getEntity(id);
				z.setNoAi(false);
				z.setTarget(villager);
			}
		});
		film("charge", 70, null);

		// 2. The sburg heaves and spits.
		cmd("tick rate 20");
		this.server.runOnServer(s -> {
			ServerLevel level = s.overworld();
			for (int id : new int[] {walker, crawler, runner}) {
				level.getEntity(id).discard();
			}
			Zombie z = (Zombie) level.getEntity(sburg);
			z.snapTo(cx + 0.3, y, cz - 5, 0.0F, 0.0F);
			z.setNoAi(false);
			var villager = level.getEntitiesOfClass(net.minecraft.world.entity.npc.villager.Villager.class, new AABB(top).inflate(20)).getFirst();
			z.setTarget(villager);
		});
		cmd("tp @a " + (cx + 6.5) + " " + (y + 0.6) + " " + (cz - 2.5) + " facing " + (cx + 0.5) + " " + (y + 1.6 - 1.62) + " " + (cz + 0.5));
		for (int t = 0; t < 200; t++) {
			int windup = onServer(s -> ((io.github.trapnouz.deadwake.zombie.variant.SburgZombie) s.overworld().getEntity(sburg)).spitWindup());
			if (windup > 0) {
				break;
			}
			waitTicks(1);
		}
		cmd("tick rate 5");
		film("spit", 60, null);
		cmd("tick rate 20");
		cmd("kill @e[type=!player,distance=..40]");
		cmd("fill " + (top.getX() - 12) + " " + y + " " + (top.getZ() - 12) + " " + (top.getX() + 12) + " " + (y + 1) + " " + (top.getZ() + 12) + " air");

		// 3. Weapon marks, first person: an axe to the head, a sword, then a mace.
		cmd("gamemode survival @a");
		int victim = spawnFrozen(EntityTypes.ZOMBIE, cx, y, cz - 2, 0.0F);
		int second = spawnFrozen(io.github.trapnouz.deadwake.registry.ModEntities.RUNNER, cx + 3, y, cz - 2, 0.0F);
		this.server.runOnServer(s -> {
			for (int id : new int[] {victim, second}) {
				Zombie z = (Zombie) s.overworld().getEntity(id);
				z.getAttribute(Attributes.MAX_HEALTH).setBaseValue(400);
				z.setHealth(400);
			}
		});
		this.context.runOnClient(mc -> { if (mc.gui.hud.isHidden()) mc.gui.hud.toggle(); });
		String[][] swings = {{"iron_axe", "0"}, {"iron_sword", "1"}, {"mace", "1"}};
		for (String[] swing : swings) {
			int target = swing[1].equals("0") ? victim : second;
			double tx = swing[1].equals("0") ? cx : cx + 3;
			cmd("tp @a " + tx + " " + y + " " + (cz - 0.1) + " facing " + tx + " " + (y + 1.72 - 1.62) + " " + (cz - 2));
			this.server.runOnServer(s -> player(s).setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,
				new ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.getValue(Identifier.withDefaultNamespace(swing[0])))));
			waitTicks(25);
			this.context.runOnClient(mc -> {
				mc.gui.hud.getChat().clearMessages(false);
				mc.gui.toastManager().clear();
			});
			cmd("tick rate 5");
			film("hit_" + swing[0], 6, null);
			// The game's own attack, as a left click does it (with the swing in first person). The test
			// window never grabs the mouse, so a simulated click doesn't reach it.
			this.context.runOnClient(mc -> {
				try {
					var attack = net.minecraft.client.Minecraft.class.getDeclaredMethod("startAttack");
					attack.setAccessible(true);
					attack.invoke(mc);
				} catch (ReflectiveOperationException e) {
					throw new RuntimeException(e);
				}
			});
			film("hit_" + swing[0], 28, null);
			cmd("tick rate 20");
		}
		this.context.runOnClient(mc -> { if (!mc.gui.hud.isHidden()) mc.gui.hud.toggle(); });
		cmd("kill @e[type=!player,distance=..40]");

		// 4. A horde breaks a door, which falls in and stays down.
		cmd("gamemode spectator @a");
		BlockPos hut = top.offset(0, 0, 40);
		cmd("execute positioned " + hut.getX() + " " + hut.getY() + " " + hut.getZ() + " run deadwake testdoor 12");
		BlockPos door = hut.offset(0, 0, -5);
		cmd("tp @a " + (door.getX() + 2.6) + " " + (door.getY() - 0.4) + " " + (door.getZ() - 2.8) + " facing " + (door.getX() + 0.5) + " "
			+ (door.getY() + 0.7 - 1.62) + " " + (door.getZ() - 0.6));
		for (int t = 0; t < 1400; t += 2) {
			waitTicks(2);
			int stage = onServer(s -> {
				var state = s.overworld().getBlockState(door);
				return state.getBlock() instanceof DoorBlock ? 0 : 1;
			});
			if (stage == 1) {
				break;
			}
			if (t % 40 == 0 && t > 200) {
				this.context.takeScreenshot(String.format(java.util.Locale.ROOT, "video_%04d_door", this.videoFrame++));
			}
		}
		// The villager they came for is out of the way of the shot.
		this.server.runOnServer(s -> {
			for (var e : s.overworld().getEntitiesOfClass(net.minecraft.world.entity.npc.villager.Villager.class, new AABB(hut).inflate(20))) {
				e.discard();
			}
		});
		cmd("tick rate 5");
		film("door", 50, null);
		cmd("tick rate 20");
		cmd("kill @e[type=!player,distance=..60]");
		cmd("gamerule send_command_feedback true");
		cmd("gamerule advance_time false");
		cmd("time set 1000");
		cmd("gamemode survival @a");
		this.context.runOnClient(mc -> { if (mc.gui.hud.isHidden()) mc.gui.hud.toggle(); });
	}

	private void testDailyRhythm() {
		var threat = new Object() {
			int limitAt(long clock) {
				cmd("time set " + clock);
				waitTicks(3);
				return onServer(s -> io.github.trapnouz.deadwake.spawn.ZombieSpawner.limitFor(player(s)));
			}
		};
		// Day 1 and day 10, at each 3-hour mark (clock 0 is 06:00).
		int[] hours = {0, 3000, 6000, 9000, 12000, 15000, 18000, 21000};
		int[] day1 = new int[8];
		int[] day10 = new int[8];
		for (int i = 0; i < 8; i++) {
			day1[i] = threat.limitAt(hours[i]);
			day10[i] = threat.limitAt(24000L * 9 + hours[i]);
		}
		LOG.info("limit at 06 09 12 15 18 21 00 03 - day 1: {}, day 10: {}", java.util.Arrays.toString(day1), java.util.Arrays.toString(day10));
		// (The night limit itself grows through the day, so day 1's night is already a little above 10.)
		check(java.util.Arrays.equals(day1, new int[] {6, 5, 5, 7, 11, 14, 14, 11}), "day 1 rhythm");
		check(java.util.Arrays.equals(day10, new int[] {9, 7, 8, 11, 16, 21, 21, 17}), "day 10 rhythm");
		int midway = threat.limitAt(24000L * 9 + 10500); // 16:30 on day 10: between 15:00 (8) and 18:00 (12)
		check(midway > day10[3] && midway < day10[4], "the limit should slide between the marks, got " + midway);

		// Morning thinning: far, unseen, idle zombies drift off; near or hunting ones stay.
		cmd("time set 1000");
		BlockPos top = stage(0, -40, 4);
		int[] ids = onServer(s -> {
			ServerLevel level = s.overworld();
			ServerPlayer p = player(s);
			int[] out = new int[4];
			// Far and behind a wall of stone.
			for (int i = 0; i < 2; i++) {
				BlockPos at = top.offset(60 + i * 3, 0, 0);
				level.setBlockAndUpdate(at.west(2), net.minecraft.world.level.block.Blocks.STONE.defaultBlockState());
				level.setBlockAndUpdate(at.west(2).above(), net.minecraft.world.level.block.Blocks.STONE.defaultBlockState());
				Zombie z = EntityTypes.ZOMBIE.spawn(level, at, EntitySpawnReason.NATURAL);
				out[i] = z.getId();
			}
			Zombie near = EntityTypes.ZOMBIE.spawn(level, top.offset(6, 0, 0), EntitySpawnReason.NATURAL);
			out[2] = near.getId();
			Zombie hunter = EntityTypes.ZOMBIE.spawn(level, top.offset(-60, 0, 0), EntitySpawnReason.NATURAL);
			hunter.setTarget(p);
			out[3] = hunter.getId();
			return out;
		});
		waitTicks(5);
		boolean[] eligible = onServer(s -> {
			var players = s.overworld().players().stream().filter(pl -> !pl.isSpectator()).toList();
			boolean[] out = new boolean[4];
			for (int i = 0; i < 4; i++) {
				var e = s.overworld().getEntity(ids[i]);
				out[i] = e instanceof Zombie z && io.github.trapnouz.deadwake.spawn.MorningThinning.eligible(z, players);
			}
			return out;
		});
		LOG.info("morning thinning eligible: far {} {}, near {}, hunting {}", eligible[0], eligible[1], eligible[2], eligible[3]);
		check(!eligible[2] && !eligible[3], "zombies near you or hunting you never drift off");
		check(eligible[0] || eligible[1], "far, unseen, idle zombies may drift off");
		int left = onServer(s -> io.github.trapnouz.deadwake.spawn.MorningThinning.thin(s.overworld(), 1.0));
		boolean nearStays = onServer(s -> s.overworld().getEntity(ids[2]) != null && s.overworld().getEntity(ids[3]) != null);
		check(left >= 1 && nearStays, "thinning removes only the eligible ones");
		cmd("kill @e[type=zombie]");

		// A wandering horde doesn't fade away while it roams, and breaks up when its time is up.
		cmd("time set " + (24000L * 2 + 4000));
		waitTicks(5);
		int size = onServer(s -> io.github.trapnouz.deadwake.spawn.WanderingHordes.spawn(s.overworld(), player(s), s.overworld().getRandom()));
		check(size > 0, "a wandering horde should spawn");
		int[] survived = onServer(s -> {
			ServerLevel level = s.overworld();
			ServerPlayer p = player(s);
			List<Zombie> horde = level.getEntitiesOfClass(Zombie.class, p.getBoundingBox().inflate(160),
				z -> z.getAttached(io.github.trapnouz.deadwake.spawn.WanderingHordes.HORDE) != null);
			// An ordinary zombie the same distance away, for comparison.
			Zombie loner = EntityTypes.ZOMBIE.spawn(level, horde.getFirst().blockPosition(), EntitySpawnReason.NATURAL);
			List<Zombie> all = new ArrayList<>(horde);
			all.add(loner);
			try {
				var idle = net.minecraft.world.entity.LivingEntity.class.getDeclaredField("noActionTime");
				idle.setAccessible(true);
				for (int i = 0; i < 6000; i++) {
					for (Zombie z : all) {
						if (!z.isRemoved()) {
							idle.setInt(z, 1000);
							z.checkDespawn();
						}
					}
				}
			} catch (ReflectiveOperationException e) {
				throw new RuntimeException(e);
			}
			int kept = (int) horde.stream().filter(z -> !z.isRemoved()).count();
			return new int[] {horde.size(), kept, loner.isRemoved() ? 0 : 1};
		});
		LOG.info("after 6000 despawn checks far from the player: horde {}/{} still there, ordinary zombie there: {}", survived[1], survived[0], survived[2]);
		check(survived[1] == survived[0], "a roaming horde shouldn't fade away");
		check(survived[2] == 0, "an ordinary zombie that far away would have faded away");
		int brokenUp = onServer(s -> {
			ServerLevel level = s.overworld();
			List<Zombie> horde = level.getEntitiesOfClass(Zombie.class, player(s).getBoundingBox().inflate(160),
				z -> z.getAttached(io.github.trapnouz.deadwake.spawn.WanderingHordes.HORDE) != null);
			for (Zombie z : horde) {
				z.setAttached(io.github.trapnouz.deadwake.spawn.WanderingHordes.HORDE_UNTIL, level.getGameTime());
			}
			io.github.trapnouz.deadwake.spawn.WanderingHordes.upkeep(level);
			return (int) horde.stream().filter(z -> !z.isRemoved() && z.getAttached(io.github.trapnouz.deadwake.spawn.WanderingHordes.HORDE) == null).count();
		});
		check(brokenUp == survived[1], "when its time is up the horde breaks up into ordinary zombies");
		cmd("kill @e[type=zombie]");
		cmd("time set 1000");
	}

	private void testGunfire() {
		// Gun sounds are recognised by name, whatever the mod.
		String[] loud = {"examplegun:item.rifle.shoot", "tacz:gun.ak47.fire", "guns:pistol_shot", "mygun:shotgun.blast", "cgm:item.gunshot"};
		String[] quiet = {"examplegun:item.rifle.reload", "minecraft:entity.blaze.shoot", "mymod:block.fire.ambient", "mygun:pistol.dry_fire",
			"tacz:gun.ak47.inspect", "mymod:entity.villager.ambient"};
		for (String id : loud) {
			check(io.github.trapnouz.deadwake.noise.Gunfire.isGunSound(Identifier.parse(id)), id + " should count as a gunshot");
		}
		for (String id : quiet) {
			check(!io.github.trapnouz.deadwake.noise.Gunfire.isGunSound(Identifier.parse(id)), id + " shouldn't count as a gunshot");
		}
		check(io.github.trapnouz.deadwake.noise.Gunfire.isBulletType(Identifier.parse("tacz:bullet")), "a mod's bullet entity is a shot");
		check(!io.github.trapnouz.deadwake.noise.Gunfire.isBulletType(Identifier.parse("minecraft:arrow"))
			&& !io.github.trapnouz.deadwake.noise.Gunfire.isBulletType(Identifier.parse("mymod:throwing_knife")), "arrows and thrown things aren't");

		// A shot heard 40 blocks away brings zombies, and raises how many may gather round you.
		cmd("time set 4000");
		BlockPos top = stage(40, 40, 4);
		int far = onServer(s -> {
			Zombie z = EntityTypes.ZOMBIE.spawn(s.overworld(), top.offset(40, 0, 0), EntitySpawnReason.COMMAND);
			return z.getId();
		});
		waitTicks(5);
		int before = onServer(s -> io.github.trapnouz.deadwake.spawn.ZombieSpawner.limitFor(player(s)));
		this.server.runOnServer(s -> {
			ServerPlayer p = player(s);
			var sound = net.minecraft.core.Holder.direct(net.minecraft.sounds.SoundEvent.createVariableRangeEvent(Identifier.parse("examplegun:item.rifle.shoot")));
			for (int i = 0; i < 8; i++) {
				p.level().playSeededSound(null, p.getX(), p.getEyeY(), p.getZ(), sound, net.minecraft.sounds.SoundSource.PLAYERS, 1.0F, 1.0F, 0L);
				io.github.trapnouz.deadwake.noise.Gunfire.clear(); // eight separate shots, not one
			}
		});
		waitTicks(5);
		boolean heard = onServer(s -> io.github.trapnouz.deadwake.noise.NoiseSystem.getInvestigation((Zombie) s.overworld().getEntity(far)) != null);
		int after = onServer(s -> io.github.trapnouz.deadwake.spawn.ZombieSpawner.limitFor(player(s)));
		float meter = onServer(s -> (float) io.github.trapnouz.deadwake.noise.NoiseSystem.alarm(player(s)));
		LOG.info("gunshots: zombie 40 blocks away heard it: {}; limit {} -> {}; alarm {}", heard, before, after, meter);
		check(heard, "a zombie 40 blocks away should hear a gunshot");
		check(after > before, "gunfire should raise how many zombies may gather");
		waitTicks(40);
		this.context.runOnClient(mc -> { if (mc.gui.hud.isHidden()) mc.gui.hud.toggle(); });
		this.context.takeScreenshot("hud_alarm");
		cmd("kill @e[type=zombie]");
		this.server.runOnServer(s -> io.github.trapnouz.deadwake.noise.NoiseSystem.clear());
		cmd("time set 1000");
	}

	private void testDayHud() {
		cmd("gamemode survival @a");
		BlockPos top = stage(-40, -40, 6);
		this.context.runOnClient(mc -> {
			if (mc.gui.hud.isHidden()) mc.gui.hud.toggle();
			mc.gui.hud.getChat().clearMessages(false);
		});
		// The panel by day and by night.
		cmd("time set " + (24000L * 5 + 4000));
		waitTicks(100); // past the day's announcement
		this.context.runOnClient(mc -> mc.gui.hud.getChat().clearMessages(false));
		this.context.takeScreenshot("hud_day_morning");
		cmd("time set " + (24000L * 5 + 16000));
		waitTicks(60);
		this.context.takeScreenshot("hud_day_night");
		int hudTier = this.context.computeOnClient(mc -> mc.player.getAttachedOrElse(io.github.trapnouz.deadwake.difficulty.HudState.ATTACHMENT,
			io.github.trapnouz.deadwake.difficulty.HudState.NONE).limit());
		check(hudTier > 0, "the server should send the HUD its numbers");
		// Midnight passes into the next day: the announcement plays and flies into the panel. Day 8
		// starts a new tier, so it comes up in red.
		cmd("time set " + (24000L * 6 + 23000));
		waitTicks(100);
		cmd("time set " + (24000L * 7 + 100));
		waitTicks(10);
		float progress = this.context.computeOnClient(mc -> io.github.trapnouz.deadwake.client.DayHud.announcementProgress());
		check(progress >= 0, "a new day should be announced");
		waitTicks(10);
		this.context.takeScreenshot("hud_new_day");
		waitTicks(52);
		this.context.takeScreenshot("hud_new_day_flying");
		waitTicks(30);
		float done = this.context.computeOnClient(mc -> io.github.trapnouz.deadwake.client.DayHud.announcementProgress());
		check(done < 0, "the announcement should finish");

		// Badly hurt, blood creeps in from the edges of the screen.
		cmd("time set " + (24000L * 7 + 6000));
		this.server.runOnServer(s -> player(s).setHealth(3.0F));
		waitTicks(10);
		this.context.runOnClient(mc -> mc.gui.hud.getChat().clearMessages(false));
		this.context.takeScreenshot("hud_blood");
		this.server.runOnServer(s -> player(s).setHealth(player(s).getMaxHealth()));
		cmd("time set 1000");
	}

	/** Frames of the day panel, its clock stepped 50 ms a frame so it plays back smoothly at 20 fps. */
	/** A short video: a populated village, the helicopter drawing them in, a breacher through a wall. */
	private void recordZomboidVideo() {
		DeadwakeConfig config = DeadwakeConfig.get();
		cmd("gamerule send_command_feedback false");
		this.context.runOnClient(mc -> {
			if (!mc.gui.hud.isHidden()) mc.gui.hud.toggle();
			mc.gui.hud.getChat().clearMessages(false);
		});
		java.util.function.Consumer<String> shot = scene -> {
			this.context.waitTicks(1);
			this.context.takeScreenshot(String.format(java.util.Locale.ROOT, "video_%04d_%s", this.videoFrame++, scene));
		};
		config.spawnMode = "zomboid";
		try {
			// 1. A village, populated like a Project Zomboid town.
			BlockPos spawn = onServer(s -> s.overworld().getRespawnData().pos());
			cmd("gamemode creative @a");
			cmd("time set 3000");
			setPlayerPos(spawn.getX() - 900.5, 140, spawn.getZ() - 700.5);
			this.server.runOnServer(s -> player(s).getAbilities().flying = true);
			waitTicks(60);
			BlockPos village = onServer(s -> s.overworld().getHeightmapPos(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
				spawn.offset(-900, 0, -700)));
			cmd("place structure minecraft:village_plains " + village.getX() + " " + village.getY() + " " + village.getZ());
			waitTicks(20);
			this.server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				var structure = level.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.STRUCTURE)
					.getValueOrThrow(net.minecraft.world.level.levelgen.structure.BuiltinStructures.VILLAGE_PLAINS);
				net.minecraft.world.level.ChunkPos start = net.minecraft.world.level.ChunkPos.containing(village);
				for (int dx = -3; dx <= 3; dx++) {
					for (int dz = -3; dz <= 3; dz++) {
						var chunk = level.getChunk(start.x() + dx, start.z() + dz);
						chunk.addReferenceForStructure(structure, start.pack());
						chunk.removeAttached(io.github.trapnouz.deadwake.spawn.Population.POPULATED);
					}
				}
				// No iron golems in this town.
				for (var golem : level.getEntitiesOfClass(net.minecraft.world.entity.animal.golem.IronGolem.class, new AABB(village).inflate(80))) {
					golem.discard();
				}
			});
			setPlayerPos(village.getX() + 80.5, 150, village.getZ() + 0.5);
			waitTicks(40);
			cmd("gamerule spawn_mobs true");
			for (int i = 0; i < 40; i++) {
				waitTicks(20);
			}
			cmd("gamerule spawn_mobs false");
			cmd("gamemode spectator @a");
			for (int i = 0; i < 100; i++) {
				double a = Math.toRadians(200 + i * 0.9);
				double x = village.getX() + 0.5 + Math.cos(a) * 34;
				double z = village.getZ() + 0.5 + Math.sin(a) * 34;
				cmd("tp @a " + x + " " + (village.getY() + 16) + " " + z + " facing " + (village.getX() + 0.5) + " " + (village.getY() - 2) + " " + (village.getZ() + 0.5));
				shot.accept("village");
			}

			// 2. The helicopter: it circles, and they come from everywhere.
			cmd("gamemode creative @a");
			BlockPos top = stage(-260, -260, 4);
			cmd("gamemode creative @a");
			cmd("time set 6000");
			this.server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				var random = level.getRandom();
				for (int i = 0; i < 14; i++) {
					double a = random.nextDouble() * Math.PI * 2;
					double d = 30 + random.nextDouble() * 30;
					BlockPos at = level.getHeightmapPos(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
						top.offset((int) (Math.cos(a) * d), 0, (int) (Math.sin(a) * d)));
					Zombie z = EntityTypes.ZOMBIE.spawn(level, at, EntitySpawnReason.COMMAND);
					z.setPersistenceRequired();
				}
			});
			int heli = onServer(s -> io.github.trapnouz.deadwake.spawn.Helicopter.start(s.overworld(), player(s)).getId());
			cmd("gamemode spectator @a");
			// Wait for it to arrive, then watch it circle from a little way off.
			waitTicks(140);
			for (int i = 0; i < 90; i++) {
				var p = onServer(s -> {
					var h = s.overworld().getEntity(heli);
					return h == null ? null : h.position();
				});
				if (p != null) {
					cmd("tp @a " + (top.getX() + 0.5) + " " + (top.getY() + 6) + " " + (top.getZ() - 34.5) + " facing " + p.x + " " + (p.y - 1.62 + 1) + " " + p.z);
				}
				shot.accept("heli");
			}
			// They've heard it: give them time to walk in, then look down on them.
			// (It circles over the camera, so they gather under it.)
			cmd("tp @a " + (top.getX() + 0.5) + " " + (top.getY() + 26) + " " + (top.getZ() - 10.5) + " facing " + (top.getX() + 0.5) + " " + (top.getY() - 1.62) + " " + (top.getZ() + 4.5));
			waitTicks(500);
			for (int i = 0; i < 70; i++) {
				shot.accept("converge");
			}
			cmd("kill @e[type=!player,distance=..200]");
		} finally {
			config.spawnMode = "around_player";
			cmd("gamerule spawn_mobs false");
			cmd("gamemode survival @a");
			cmd("gamerule send_command_feedback true");
			cmd("time set 4000");
			this.context.runOnClient(mc -> { if (mc.gui.hud.isHidden()) mc.gui.hud.toggle(); });
		}
	}

	private void recordHudVideo() {
		cmd("gamemode survival @a");
		cmd("gamerule send_command_feedback false");
		BlockPos top = stage(-40, 40, 8);
		this.context.runOnClient(mc -> {
			if (mc.gui.hud.isHidden()) mc.gui.hud.toggle();
			mc.gui.hud.getChat().clearMessages(false);
		});
		long[] clock = {1_000_000};
		java.util.function.BiConsumer<String, Integer> frames = (scene, count) -> {
			for (int i = 0; i < count; i++) {
				clock[0] += 50;
				long c = clock[0];
				this.context.runOnClient(mc -> io.github.trapnouz.deadwake.client.DayHud.clockOverride = c);
				this.context.waitTicks(1);
				this.context.takeScreenshot(String.format(java.util.Locale.ROOT, "video_%04d_%s", this.videoFrame++, scene));
			}
		};
		// A day going by: morning calm, the afternoon stirring, dusk, night. (Jumping to day 7 starts an
		// announcement first: let it finish off camera.)
		cmd("time set " + (24000L * 6));
		waitTicks(5);
		clock[0] += 6000;
		this.context.runOnClient(mc -> io.github.trapnouz.deadwake.client.DayHud.clockOverride = clock[0]);
		waitTicks(5);
		for (int hour = 6; hour <= 24; hour++) {
			cmd("time set " + (24000L * 6 + (hour - 6) * 1000L));
			waitTicks(25);
			frames.accept("day", 4);
		}
		// Midnight into day 8: the announcement, start to finish.
		cmd("time set " + (24000L * 7 + 100));
		waitTicks(2);
		frames.accept("newday", 90);
		// Noon, then gunfire: the meter climbs and pulses red.
		cmd("time set " + (24000L * 7 + 6000));
		waitTicks(40);
		frames.accept("gunfire", 10);
		this.server.runOnServer(s -> {
			ServerPlayer p = player(s);
			var sound = net.minecraft.core.Holder.direct(net.minecraft.sounds.SoundEvent.createVariableRangeEvent(Identifier.parse("examplegun:item.rifle.shoot")));
			for (int i = 0; i < 8; i++) {
				p.level().playSeededSound(null, p.getX(), p.getEyeY(), p.getZ(), sound, net.minecraft.sounds.SoundSource.PLAYERS, 1.0F, 1.0F, 0L);
				io.github.trapnouz.deadwake.noise.Gunfire.clear();
			}
		});
		waitTicks(25);
		frames.accept("gunfire", 50);
		this.context.runOnClient(mc -> io.github.trapnouz.deadwake.client.DayHud.clockOverride = -1);
		this.server.runOnServer(s -> io.github.trapnouz.deadwake.noise.NoiseSystem.clear());
		cmd("gamerule send_command_feedback true");
		cmd("time set 1000");
	}

	/** A UUID whose walker skin is variant {@code index} (0-based) of {@code count}. */
	private static java.util.UUID uuidFor(int index, int count, java.util.Random random) {
		while (true) {
			java.util.UUID id = new java.util.UUID(random.nextLong(), random.nextLong());
			if (Math.floorMod(io.github.trapnouz.deadwake.client.WalkerSkins.seed(id), count) == index) {
				return id;
			}
		}
	}

	private void testWalkerSkins() {
		cmd("time set 4000");
		BlockPos top = stage(0, 60, 12);
		int y = top.getY();
		double cx = top.getX() + 0.5;
		double cz = top.getZ() + 0.5;
		int[] counts = this.context.computeOnClient(mc -> {
			int z = 0;
			int h = 0;
			while (io.github.trapnouz.deadwake.client.WalkerSkins.skin("zombie", z) != null
				&& io.github.trapnouz.deadwake.client.WalkerSkins.skin("zombie", z).getPath().endsWith("_" + (z + 1) + ".png")) {
				z++;
			}
			while (io.github.trapnouz.deadwake.client.WalkerSkins.skin("husk", h) != null
				&& io.github.trapnouz.deadwake.client.WalkerSkins.skin("husk", h).getPath().endsWith("_" + (h + 1) + ".png")) {
				h++;
			}
			return new int[] {z, h};
		});
		LOG.info("walker skins found: {} zombies, {} husks", counts[0], counts[1]);
		check(counts[0] >= 10 && counts[1] >= 3, "the Deadwake Walkers pack should provide the skins");

		// Every variant, in two rows facing the camera; husks at the end of the back row.
		java.util.Random random = new java.util.Random(7);
		List<Integer> ids = new ArrayList<>();
		List<String> expected = new ArrayList<>();
		for (int i = 0; i < counts[0] + counts[1]; i++) {
			boolean husk = i >= counts[0];
			int index = husk ? i - counts[0] : i;
			java.util.UUID uuid = uuidFor(index, husk ? counts[1] : counts[0], random);
			double x = cx - 7.5 + (i % 8) * 2.1;
			double z = cz - 3 - (i / 8) * 2.6;
			int id = onServer(s -> {
				ServerLevel level = s.overworld();
				Zombie zombie = (husk ? EntityTypes.HUSK : EntityTypes.ZOMBIE).create(level, EntitySpawnReason.COMMAND);
				zombie.setUUID(uuid);
				zombie.setBaby(false);
				zombie.setNoAi(true);
				zombie.setPersistenceRequired();
				zombie.snapTo(x, y, z, 0.0F, 0.0F);
				zombie.setYHeadRot(0.0F);
				zombie.yBodyRot = 0.0F;
				for (EquipmentSlot slot : EquipmentSlot.values()) {
					zombie.setItemSlot(slot, ItemStack.EMPTY);
				}
				level.addFreshEntity(zombie);
				return zombie.getId();
			});
			ids.add(id);
			expected.add((husk ? "husk_" : "zombie_") + (index + 1) + ".png");
		}
		waitTicks(10);
		// Each one is drawn with the skin its UUID picks.
		List<String> drawn = this.context.computeOnClient(mc -> {
			List<String> out = new ArrayList<>();
			for (int id : ids) {
				var entity = mc.level.getEntity(id);
				var renderer = mc.getEntityRenderDispatcher().getRenderer(entity);
				@SuppressWarnings("unchecked")
				var living = (net.minecraft.client.renderer.entity.LivingEntityRenderer<net.minecraft.world.entity.LivingEntity,
					net.minecraft.client.renderer.entity.state.LivingEntityRenderState, ?>) (Object) renderer;
				var state = living.createRenderState((net.minecraft.world.entity.LivingEntity) entity, 0.0F);
				out.add(living.getTextureLocation(state).getPath());
			}
			return out;
		});
		for (int i = 0; i < ids.size(); i++) {
			check(drawn.get(i).endsWith(expected.get(i)), "zombie " + i + " should wear " + expected.get(i) + ", wears " + drawn.get(i));
		}

		this.context.runOnClient(mc -> { if (!mc.gui.hud.isHidden()) mc.gui.hud.toggle(); });
		cmd("gamemode spectator @a");
		cmd("tp @a " + (cx - 0.3) + " " + (y + 0.5) + " " + (cz + 6.5) + " facing " + (cx - 0.3) + " " + (y + 1.2 - 1.62) + " " + (cz - 4));
		waitTicks(10);
		this.context.takeScreenshot("walkers_lineup");
		cmd("tp @a " + (cx - 4.5) + " " + (y + 0.3) + " " + (cz + 0.2) + " facing " + (cx - 4.5) + " " + (y + 1.5 - 1.62) + " " + (cz - 3));
		waitTicks(5);
		this.context.takeScreenshot("walkers_close_1");
		cmd("tp @a " + (cx + 3.9) + " " + (y + 0.3) + " " + (cz + 0.2) + " facing " + (cx + 3.9) + " " + (y + 1.5 - 1.62) + " " + (cz - 3));
		waitTicks(5);
		this.context.takeScreenshot("walkers_close_2");
		// The husks are at the end of the back row: shoot from the gap between the rows.
		cmd("tp @a " + (cx + 4.05) + " " + (y + 0.3) + " " + (cz - 3.4) + " facing " + (cx + 4.05) + " " + (y + 1.4 - 1.62) + " " + (cz - 5.6));
		waitTicks(5);
		this.context.takeScreenshot("walkers_close_husks");

		// Damage looks on them: a weapon mark, blood and a lost arm, and a severed head in its skin.
		cmd("gamemode survival @a");
		strike(ids.get(0), new ItemStack(Items.IRON_AXE), 0.9);
		strike(ids.get(2), new ItemStack(Items.MACE), 0.9);
		this.server.runOnServer(s -> {
			ServerLevel level = s.overworld();
			Zombie hurt = (Zombie) level.getEntity(ids.get(3));
			hurt.setHealth(hurt.getMaxHealth() * 0.2F);
			io.github.trapnouz.deadwake.zombie.ZombieInjuries.severArm(level, hurt, false, hurt.position().add(0, 1.2, 0));
			Zombie headless = (Zombie) level.getEntity(ids.get(1));
			io.github.trapnouz.deadwake.zombie.ZombieInjuries.decapitate(level, headless);
		});
		waitTicks(30);
		boolean headSkin = this.context.computeOnClient(mc -> {
			for (var e : mc.level.entitiesForRendering()) {
				if (e instanceof io.github.trapnouz.deadwake.zombie.BodyPartEntity part && part.part() == io.github.trapnouz.deadwake.zombie.BodyPartEntity.HEAD) {
					var renderer = (io.github.trapnouz.deadwake.client.BodyPartRenderer) (Object) mc.getEntityRenderDispatcher().getRenderer(part);
					var state = renderer.createRenderState(part, 0.0F);
					return state.texture.getPath().contains("walker/zombie_");
				}
			}
			return false;
		});
		check(headSkin, "a severed head should keep its zombie's walker skin");
		cmd("gamemode spectator @a");
		cmd("tp @a " + (cx - 5.5) + " " + (y + 0.4) + " " + (cz + 0.3) + " facing " + (cx - 5.5) + " " + (y + 1.4 - 1.62) + " " + (cz - 3));
		waitTicks(5);
		this.context.takeScreenshot("walkers_damaged");
		cmd("kill @e[type=!player,distance=..40]");
		cmd("gamemode survival @a");
		this.context.runOnClient(mc -> { if (mc.gui.hud.isHidden()) mc.gui.hud.toggle(); });
	}

	private void testHordeNight() {
		check(io.github.trapnouz.deadwake.spawn.HordeNight.daysUntil(5) == 2 && io.github.trapnouz.deadwake.spawn.HordeNight.daysUntil(7) == 0
			&& io.github.trapnouz.deadwake.spawn.HordeNight.isHordeDay(14), "horde nights fall on days 7, 14, 21...");
		BlockPos top = stage(80, 0, 10);
		// Day 6 evening: you can sleep. Day 7 evening: you can't.
		cmd("time set " + (24000L * 5 + 13000));
		waitTicks(5);
		boolean sleepDay6 = onServer(s -> io.github.trapnouz.deadwake.spawn.HordeNight.sleepProblem(player(s)) == null);
		cmd("time set " + (24000L * 6 + 13000));
		waitTicks(5);
		boolean sleepDay7 = onServer(s -> io.github.trapnouz.deadwake.spawn.HordeNight.sleepProblem(player(s)) == null);
		check(sleepDay6 && !sleepDay7, "no sleeping on the evening of a horde night");
		// Keep the player alive through it: this checks the waves, not the fight.
		this.server.runOnServer(s -> player(s).addEffect(new net.minecraft.world.effect.MobEffectInstance(MobEffects.RESISTANCE, 20 * 120, 9)));
		// 22:00 on day 7: they come, a set number at a time.
		cmd("gamerule spawn_mobs true");
		cmd("time set " + (24000L * 6 + 16000));
		int cap = io.github.trapnouz.deadwake.spawn.HordeNight.aliveCap(1);
		int[] seen = new int[2];
		for (int i = 0; i < 30; i++) {
			waitTicks(20);
			int alive = onServer(s -> io.github.trapnouz.deadwake.spawn.HordeNight.aliveNear(player(s)));
			seen[0] = Math.max(seen[0], alive);
		}
		int leftBefore = onServer(s -> io.github.trapnouz.deadwake.spawn.HordeNight.left(s));
		this.context.runOnClient(mc -> { if (mc.gui.hud.isHidden()) mc.gui.hud.toggle(); });
		this.context.takeScreenshot("horde_night");
		LOG.info("horde night: up to {} at once (cap {}), {} still to come", seen[0], cap, leftBefore);
		check(seen[0] > 0 && seen[0] <= cap, "the horde should come, no more than " + cap + " at once");
		// Kill them: the next wave comes in.
		cmd("kill @e[type=!player,tag=" + io.github.trapnouz.deadwake.spawn.HordeNight.TAG + "]");
		for (int i = 0; i < 15; i++) {
			waitTicks(20);
		}
		int leftAfter = onServer(s -> io.github.trapnouz.deadwake.spawn.HordeNight.left(s));
		int hudLeft = this.context.computeOnClient(mc -> mc.player.getAttachedOrElse(io.github.trapnouz.deadwake.difficulty.HudState.ATTACHMENT,
			io.github.trapnouz.deadwake.difficulty.HudState.NONE).hordeLeft());
		LOG.info("after killing them: {} still to come (HUD shows {})", leftAfter, hudLeft);
		check(leftAfter < leftBefore, "more should come as they fall");
		check(hudLeft >= 0, "the HUD should show the horde");
		// 04:30: it's over.
		cmd("time set " + (24000L * 6 + 22500));
		waitTicks(40);
		int over = onServer(s -> io.github.trapnouz.deadwake.spawn.HordeNight.left(s));
		check(over < 0, "the horde night should end at 04:00");
		cmd("gamerule spawn_mobs false");
		cmd("kill @e[type=!player,distance=..200]");
		cmd("time set 4000");
	}

	private void testBloodScent() {
		cmd("time set 4000");
		BlockPos top = stage(80, 40, 14);
		int y = top.getY();
		// A zombie 12 blocks off the path the bleeding player will walk, facing away and idle.
		int id = onServer(s -> {
			Zombie z = EntityTypes.ZOMBIE.spawn(s.overworld(), top.offset(-6, 0, 12), EntitySpawnReason.COMMAND);
			z.setPersistenceRequired();
			return z.getId();
		});
		this.server.runOnServer(s -> {
			player(s).addEffect(new net.minecraft.world.effect.MobEffectInstance(ModEffects.BLEEDING, 2000, 0));
			// Bleeding (and the zombie, if it catches up) mustn't kill the player before the check.
			player(s).addEffect(new net.minecraft.world.effect.MobEffectInstance(MobEffects.REGENERATION, 2000, 3));
			player(s).addEffect(new net.minecraft.world.effect.MobEffectInstance(MobEffects.ABSORPTION, 2000, 4));
		});
		// Walk away along a line, leaving drops.
		for (int i = 0; i <= 12; i++) {
			cmd("tp @a " + (top.getX() - 6 + i * 2 + 0.5) + " " + y + " " + (top.getZ() + 0.5));
			waitTicks(40);
		}
		int drops = onServer(s -> io.github.trapnouz.deadwake.noise.BloodScent.trailLength(player(s)));
		boolean following = onServer(s -> io.github.trapnouz.deadwake.noise.NoiseSystem.getInvestigation((Zombie) s.overworld().getEntity(id)) != null);
		double zombieX = onServer(s -> s.overworld().getEntity(id).getX());
		LOG.info("blood trail: {} drops; zombie following: {}, now at x {} (started at {})", drops, following, zombieX, top.getX() - 6);
		check(drops >= 5, "a bleeding player should leave a trail");
		boolean caughtUp = onServer(s -> ((Zombie) s.overworld().getEntity(id)).getTarget() == player(s));
		check((following || caughtUp) && zombieX > top.getX() + 4, "the zombie should follow the trail (it may have caught up by now)");
		// Bandaged (and the zombie dealt with): no more drops.
		this.server.runOnServer(s -> {
			s.overworld().getEntity(id).discard();
			// Its scratches and bites would bleed too: all treated.
			InfectionManager.cure(player(s));
			InfectionManager.stopBleeding(player(s));
			player(s).removeAllEffects();
			player(s).setHealth(player(s).getMaxHealth());
			io.github.trapnouz.deadwake.noise.BloodScent.clear();
		});
		waitTicks(100);
		int after = onServer(s -> io.github.trapnouz.deadwake.noise.BloodScent.trailLength(player(s)));
		check(after == 0, "no trail once the bleeding has stopped");
		cmd("kill @e[type=!player,distance=..60]");
	}

	private void testZombieLoot() {
		cmd("time set 4000");
		BlockPos top = stage(80, 80, 8);
		java.util.Random random = new java.util.Random(11);
		// Nurses: the third walker skin. Their pockets hold medical supplies.
		java.util.UUID nurse = uuidFor(2, 12, random);
		List<String> possible = onServer(s -> {
			Zombie z = EntityTypes.ZOMBIE.create(s.overworld(), EntitySpawnReason.COMMAND);
			z.setUUID(nurse);
			return io.github.trapnouz.deadwake.zombie.WalkerLoot.possible(z);
		});
		LOG.info("a nurse may carry: {}", possible);
		check(possible.contains("bandage") && possible.contains("disinfectant"), "nurses carry medical supplies");
		// Kill 20 of them: some bandages should drop.
		int bandages = 0;
		for (int i = 0; i < 20; i++) {
			java.util.UUID id = uuidFor(2, 12, random);
			bandages += onServer(s -> {
				ServerLevel level = s.overworld();
				ServerPlayer p = player(s);
				Zombie z = EntityTypes.ZOMBIE.create(level, EntitySpawnReason.COMMAND);
				z.setUUID(id);
				z.setNoAi(true);
				z.snapTo(p.getX(), p.getY(), p.getZ() - 2, 0, 0);
				level.addFreshEntity(z);
				z.hurtServer(level, level.damageSources().playerAttack(p), 1000.0F);
				return 0;
			});
			waitTicks(2);
		}
		waitTicks(10);
		bandages = onServer(s -> player(s).level().getEntitiesOfClass(ItemEntity.class, player(s).getBoundingBox().inflate(8),
			e -> e.getItem().is(ModItems.BANDAGE)).stream().mapToInt(e -> e.getItem().getCount()).sum());
		LOG.info("20 dead nurses dropped {} bandages", bandages);
		check(bandages > 0, "some nurses should drop bandages");
		cmd("kill @e[type=!player,distance=..60]");
	}

	private void testBreacher() {
		cmd("time set 4000");
		cmd("gamemode creative @a");
		BlockPos top = stage(120, 0, 12);
		int y = top.getY();
		// A villager shut in a stone box with walls two thick: no way round, only through.
		cmd("fill " + (top.getX() - 3) + " " + y + " " + (top.getZ() - 1) + " " + (top.getX() + 3) + " " + (y + 4) + " " + (top.getZ() + 9) + " stone hollow");
		cmd("fill " + (top.getX() - 2) + " " + y + " " + top.getZ() + " " + (top.getX() + 2) + " " + (y + 3) + " " + (top.getZ() + 8) + " stone hollow");
		int villager = onServer(s -> {
			var v = EntityTypes.VILLAGER.spawn(s.overworld(), top.offset(0, 1, 5), EntitySpawnReason.COMMAND);
			v.setNoAi(true);
			v.addEffect(new net.minecraft.world.effect.MobEffectInstance(MobEffects.RESISTANCE, 6000, 9));
			return v.getId();
		});
		int id = onServer(s -> {
			var b = io.github.trapnouz.deadwake.registry.ModEntities.BREACHER.spawn(s.overworld(), top.offset(0, 0, -4), EntitySpawnReason.COMMAND);
			b.setPersistenceRequired();
			b.snapTo(top.getX() + 0.5, y, top.getZ() - 3.5, 0.0F, 0.0F);
			b.setTarget((net.minecraft.world.entity.LivingEntity) s.overworld().getEntity(villager));
			return b.getId();
		});
		double health = onServer(s -> (double) ((Zombie) s.overworld().getEntity(id)).getMaxHealth());
		double walker = onServer(s -> io.github.trapnouz.deadwake.difficulty.DayTracker.getTier(s).health);
		LOG.info("breacher health {} (walker {})", health, walker);
		check(Math.abs(health / walker - DeadwakeConfig.get().breacher.health) < 0.05, "a breacher has 15 times a walker's health");
		cmd("gamemode spectator @a");
		cmd("tp @a " + (top.getX() + 7.5) + " " + (y + 1.5) + " " + (top.getZ() - 5) + " facing " + (top.getX() + 0.5) + " " + (y + 2.5 - 1.62) + " " + (top.getZ() - 1));
		this.context.runOnClient(mc -> { if (!mc.gui.hud.isHidden()) mc.gui.hud.toggle(); });
		waitTicks(10);
		this.context.takeScreenshot("breacher");
		// How much of the box's stone is left (it's 7 x 5 x 11, two walls thick).
		java.util.function.Supplier<Integer> boxStone = () -> onServer(s -> {
			int n = 0;
			for (BlockPos pos : BlockPos.betweenClosed(top.offset(-3, 0, -1), top.offset(3, 4, 9))) {
				if (s.overworld().getBlockState(pos).is(net.minecraft.world.level.block.Blocks.STONE)) {
					n++;
				}
			}
			return n;
		});
		int full = boxStone.get();
		boolean smashing = false;
		int stone = full;
		for (int i = 0; i < 80 && full - stone < 9; i++) {
			waitTicks(5);
			int ticks = onServer(s -> ((io.github.trapnouz.deadwake.zombie.variant.BreacherZombie) s.overworld().getEntity(id)).smashTicks());
			if (!smashing && ticks > 0 && ticks < io.github.trapnouz.deadwake.zombie.variant.BreacherZombie.SMASH_TICKS / 2 + 3) {
				smashing = true;
				this.context.takeScreenshot("breacher_smash");
			}
			stone = boxStone.get();
		}
		waitTicks(10);
		this.context.takeScreenshot("breacher_through");
		LOG.info("breacher: smashed {}, broke {} of the box's {} stone", smashing, full - stone, full);
		check(smashing && full - stone >= 9, "the breacher should smash a hole through the walls");
		cmd("kill @e[type=!player,distance=..60]");
		cmd("gamemode survival @a");
		this.context.runOnClient(mc -> { if (mc.gui.hud.isHidden()) mc.gui.hud.toggle(); });
	}

	// ------------------------------------------------------------------ zomboid spawning

	private java.util.Set<java.util.UUID> residentIds(BlockPos center, double radius) {
		return onServer(s -> {
			java.util.Set<java.util.UUID> ids = new java.util.HashSet<>();
			for (Zombie z : s.overworld().getEntitiesOfClass(Zombie.class, new net.minecraft.world.phys.AABB(center).inflate(radius),
				z -> z.isAlive() && io.github.trapnouz.deadwake.spawn.Population.isResident(z))) {
				ids.add(z.getUUID());
			}
			return ids;
		});
	}

	private int residentsNear(BlockPos center, double radius) {
		return onServer(s -> s.overworld().getEntitiesOfClass(Zombie.class, new net.minecraft.world.phys.AABB(center).inflate(radius),
			io.github.trapnouz.deadwake.spawn.Population::isResident).size());
	}

	private void testZomboidPopulation() {
		DeadwakeConfig config = DeadwakeConfig.get();
		config.spawnMode = "zomboid";
		check(io.github.trapnouz.deadwake.spawn.Population.density(io.github.trapnouz.deadwake.spawn.Population.Terrain.TOWN)
			> io.github.trapnouz.deadwake.spawn.Population.density(io.github.trapnouz.deadwake.spawn.Population.Terrain.BUILDINGS)
			&& io.github.trapnouz.deadwake.spawn.Population.density(io.github.trapnouz.deadwake.spawn.Population.Terrain.BUILDINGS)
			> io.github.trapnouz.deadwake.spawn.Population.density(io.github.trapnouz.deadwake.spawn.Population.Terrain.OPEN)
			&& io.github.trapnouz.deadwake.spawn.Population.density(io.github.trapnouz.deadwake.spawn.Population.Terrain.OPEN)
			> io.github.trapnouz.deadwake.spawn.Population.density(io.github.trapnouz.deadwake.spawn.Population.Terrain.FOREST)
			&& io.github.trapnouz.deadwake.spawn.Population.density(io.github.trapnouz.deadwake.spawn.Population.Terrain.WATER) == 0.0,
			"towns hold the most, then other buildings, open ground, forests; water none");
		try {
			// The test world is superflat without structures: build a village far out, and record it in its
			// chunks the way world generation does, so the spawner knows it's a town.
			BlockPos spawn = onServer(s -> s.overworld().getRespawnData().pos());
			cmd("gamemode creative @a");
			cmd("time set 4000");
			setPlayerPos(spawn.getX() + 900.5, 140, spawn.getZ() + 600.5);
			this.server.runOnServer(s -> player(s).getAbilities().flying = true);
			waitTicks(60);
			BlockPos village = onServer(s -> s.overworld().getHeightmapPos(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
				spawn.offset(900, 0, 600)));
			cmd("place structure minecraft:village_plains " + village.getX() + " " + village.getY() + " " + village.getZ());
			waitTicks(20);
			this.server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				var structure = level.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.STRUCTURE)
					.getValueOrThrow(net.minecraft.world.level.levelgen.structure.BuiltinStructures.VILLAGE_PLAINS);
				net.minecraft.world.level.ChunkPos start = net.minecraft.world.level.ChunkPos.containing(village);
				for (int dx = -3; dx <= 3; dx++) {
					for (int dz = -3; dz <= 3; dz++) {
						var chunk = level.getChunk(start.x() + dx, start.z() + dz);
						chunk.addReferenceForStructure(structure, start.pack());
						chunk.removeAttached(io.github.trapnouz.deadwake.spawn.Population.POPULATED);
					}
				}
			});
			LOG.info("village at {}", village);
			setPlayerPos(village.getX() + 70.5, 140, village.getZ() + 0.5);
			this.server.runOnServer(s -> player(s).getAbilities().flying = true);
			waitTicks(100);
			cmd("gamerule spawn_mobs true");
			// The chunks fill a dozen a second.
			for (int i = 0; i < 40; i++) {
				waitTicks(20);
			}
			cmd("gamerule spawn_mobs false");
			BlockPos at = onServer(s -> player(s).blockPosition());
			// Count the residents by the kind of chunk they're in.
			int[][] counts = onServer(s -> {
				ServerLevel level = s.overworld();
				int[][] c = new int[io.github.trapnouz.deadwake.spawn.Population.Terrain.values().length][2];
				net.minecraft.world.level.ChunkPos center = net.minecraft.world.level.ChunkPos.containing(at);
				for (int dx = -8; dx <= 8; dx++) {
					for (int dz = -8; dz <= 8; dz++) {
						var chunk = level.getChunkSource().getChunkNow(center.x() + dx, center.z() + dz);
						if (chunk == null || !Boolean.TRUE.equals(chunk.getAttached(io.github.trapnouz.deadwake.spawn.Population.POPULATED))) {
							continue;
						}
						var terrain = io.github.trapnouz.deadwake.spawn.Population.kindOf(level, chunk);
						var pos = chunk.getPos();
						int n = level.getEntitiesOfClass(Zombie.class, new net.minecraft.world.phys.AABB(pos.getMinBlockX(), level.getMinY(), pos.getMinBlockZ(),
							pos.getMaxBlockX() + 1, level.getMaxY(), pos.getMaxBlockZ() + 1), io.github.trapnouz.deadwake.spawn.Population::isResident).size();
						c[terrain.ordinal()][0]++;
						c[terrain.ordinal()][1] += n;
					}
				}
				return c;
			});
			StringBuilder mix = new StringBuilder();
			for (var t : io.github.trapnouz.deadwake.spawn.Population.Terrain.values()) {
				int[] c = counts[t.ordinal()];
				mix.append(t).append(": ").append(c[0]).append(" chunks, ").append(c[1]).append(" zombies; ");
			}
			LOG.info("populated around the village: {}", mix);
			int[] town = counts[io.github.trapnouz.deadwake.spawn.Population.Terrain.TOWN.ordinal()];
			int otherChunks = 0;
			int otherZombies = 0;
			for (var t : List.of(io.github.trapnouz.deadwake.spawn.Population.Terrain.OPEN, io.github.trapnouz.deadwake.spawn.Population.Terrain.FOREST,
				io.github.trapnouz.deadwake.spawn.Population.Terrain.MOUNTAIN)) {
				otherChunks += counts[t.ordinal()][0];
				otherZombies += counts[t.ordinal()][1];
			}
			check(town[0] >= 3 && town[1] > 0, "the village's chunks should be populated");
			double townRate = town[1] / (double) town[0];
			double otherRate = otherChunks == 0 ? 0 : otherZombies / (double) otherChunks;
			LOG.info("{} per town chunk, {} per chunk elsewhere", String.format(java.util.Locale.ROOT, "%.2f", townRate),
				String.format(java.util.Locale.ROOT, "%.2f", otherRate));
			check(townRate > otherRate * 2, "a village is far busier than the land around it");
			// Nothing is placed near the player: the chunks right round them are left for later. (The
			// dead can still wander closer afterwards.)
			int nearPopulated = onServer(s -> {
				ServerLevel level = s.overworld();
				ServerPlayer p = player(s);
				int n = 0;
				net.minecraft.world.level.ChunkPos c = p.chunkPosition();
				for (int dx = -3; dx <= 3; dx++) {
					for (int dz = -3; dz <= 3; dz++) {
						var chunk = level.getChunkSource().getChunkNow(c.x() + dx, c.z() + dz);
						if (chunk == null) {
							continue;
						}
						double ddx = chunk.getPos().getMiddleBlockX() - p.getX();
						double ddz = chunk.getPos().getMiddleBlockZ() - p.getZ();
						if (Math.sqrt(ddx * ddx + ddz * ddz) < config.populationMinDistance
							&& Boolean.TRUE.equals(chunk.getAttached(io.github.trapnouz.deadwake.spawn.Population.POPULATED))) {
							n++;
						}
					}
				}
				return n;
			});
			LOG.info("chunks within {} blocks of the player that were populated: {}", config.populationMinDistance, nearPopulated);
			check(nearPopulated == 0, "none placed right next to the player");

			// A look at the village.
			cmd("tp @a " + (village.getX() + 34.5) + " " + (village.getY() + 14) + " " + (village.getZ() + 0.5) + " facing " + village.getX() + " " + (village.getY() - 4) + " " + village.getZ());
			this.context.runOnClient(mc -> { if (mc.gui.hud.isHidden()) mc.gui.hud.toggle(); });
			waitTicks(60);
			this.context.takeScreenshot("zomboid_village");

			// They stay: a resident never despawns, even far from everyone; a stray does.
			int[] ids = onServer(s -> {
				ServerLevel level = s.overworld();
				BlockPos far = level.getHeightmapPos(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, player(s).blockPosition().offset(0, 0, 136));
				Zombie resident = EntityTypes.ZOMBIE.spawn(level, far, EntitySpawnReason.NATURAL);
				var region = io.github.trapnouz.deadwake.spawn.Population.regions(level).get(
					io.github.trapnouz.deadwake.spawn.Population.regionKey(far.getX(), far.getZ()), s.overworld().getOverworldClockTime());
				io.github.trapnouz.deadwake.spawn.Population.makeResident(resident, region, true);
				Zombie stray = EntityTypes.ZOMBIE.spawn(level, far.east(2), EntitySpawnReason.NATURAL);
				resident.checkDespawn();
				stray.checkDespawn();
				return new int[] {resident.isRemoved() ? 0 : 1, stray.isRemoved() ? 0 : 1};
			});
			LOG.info("130+ blocks from anyone: resident still there {}, stray still there {}", ids[0] == 1, ids[1] == 1);
			check(ids[0] == 1 && ids[1] == 0, "residents stay where they are; others despawn far away");

			// Leave (the chunks unload and are saved) and come back: still populated, the dead still there.
			long key = io.github.trapnouz.deadwake.spawn.Population.regionKey(village.getX(), village.getZ());
			// The same individuals (by their IDs), not just the same count: they wander, but they stay.
			java.util.Set<java.util.UUID> before = residentIds(village, 48);
			setPlayerPos(village.getX() + 2000.5, 160, village.getZ() + 0.5);
			for (int i = 0; i < 10; i++) {
				waitTicks(20);
			}
			int away = residentsNear(village, 48);
			setPlayerPos(village.getX() + 70.5, 140, village.getZ() + 0.5);
			for (int i = 0; i < 10; i++) {
				waitTicks(20);
			}
			java.util.Set<java.util.UUID> after = residentIds(village, 160);
			long kept = before.stream().filter(after::contains).count();
			boolean stillPopulated = onServer(s -> {
				var chunk = s.overworld().getChunkSource().getChunkNow(village.getX() >> 4, village.getZ() >> 4);
				return chunk != null && Boolean.TRUE.equals(chunk.getAttached(io.github.trapnouz.deadwake.spawn.Population.POPULATED));
			});
			LOG.info("village residents: {} before leaving, {} loaded while away, {} of them still there after coming back; chunk still marked {}",
				before.size(), away, kept, stillPopulated);
			check(away == 0, "the village should have unloaded while we were away");
			check(stillPopulated && kept >= before.size() - 2, "the same dead are there when you come back");
			LOG.info("region {} holds {}", key, onServer(s -> {
				var r = io.github.trapnouz.deadwake.spawn.Population.regions(s.overworld()).regions.get(key);
				return r == null ? "nothing" : r.alive + "/" + r.original;
			}));
		} finally {
			config.spawnMode = "around_player";
			cmd("gamerule spawn_mobs false");
			cmd("gamemode survival @a");
		}
	}

	private void testZomboidRespawn() {
		DeadwakeConfig config = DeadwakeConfig.get();
		check(Math.abs(io.github.trapnouz.deadwake.spawn.Population.growth(1.0) - 1.0) < 1e-9
			&& Math.abs(io.github.trapnouz.deadwake.spawn.Population.growth(14.5) - 1.25) < 1e-9
			&& Math.abs(io.github.trapnouz.deadwake.spawn.Population.growth(28.0) - 1.5) < 1e-9
			&& Math.abs(io.github.trapnouz.deadwake.spawn.Population.growth(80.0) - 1.5) < 1e-9, "the population grows from 1x on day 1 to 1.5x on day 28");
		config.spawnMode = "zomboid";
		try {
			cmd("gamemode creative @a");
			cmd("time set 4000");
			BlockPos spawn = onServer(s -> s.overworld().getRespawnData().pos());
			// A fresh patch of land: fill it, then clear one region of its dead.
			int ox = spawn.getX() - 1500;
			int oz = spawn.getZ() + 900;
			setPlayerPos(ox + 0.5, 160, oz + 0.5);
			this.server.runOnServer(s -> player(s).getAbilities().flying = true);
			waitTicks(100);
			cmd("gamerule spawn_mobs true");
			for (int i = 0; i < 40; i++) {
				waitTicks(20);
			}
			cmd("gamerule spawn_mobs false");
			// The fullest region more than 48 blocks off.
			long key = onServer(s -> {
				var regions = io.github.trapnouz.deadwake.spawn.Population.regions(s.overworld());
				return regions.regions.values().stream()
					.filter(r -> {
						double d = io.github.trapnouz.deadwake.spawn.Population.regionCenter(r.key).distanceTo(
							new net.minecraft.world.phys.Vec3(player(s).getX(), 0, player(s).getZ()));
						return r.original > 0 && d > 48 && d < 150;
					})
					.max(java.util.Comparator.comparingInt(r -> r.original)).map(r -> r.key).orElse(Long.MIN_VALUE);
			});
			check(key != Long.MIN_VALUE, "some region nearby should have been populated");
			int original = onServer(s -> io.github.trapnouz.deadwake.spawn.Population.regions(s.overworld()).regions.get(key).original);
			int killed = onServer(s -> {
				int n = 0;
				for (Zombie z : s.overworld().getEntitiesOfClass(Zombie.class, player(s).getBoundingBox().inflate(250),
					z -> Long.valueOf(key).equals(z.getAttached(io.github.trapnouz.deadwake.spawn.Population.HOME)))) {
					z.kill(s.overworld());
					n++;
				}
				return n;
			});
			waitTicks(40);
			int alive = onServer(s -> io.github.trapnouz.deadwake.spawn.Population.regions(s.overworld()).regions.get(key).alive);
			LOG.info("region {}: started with {}, killed {} of its dead, {} counted alive", key, original, killed, alive);
			check(killed > 0 && alive <= original - killed, "killing a region's dead lowers its count");
			// Cleared stays cleared: nothing comes back on its own.
			cmd("gamerule spawn_mobs true");
			for (int i = 0; i < 5; i++) {
				waitTicks(20);
			}
			int back = residentsOf(key);
			// Only chunks of the region that hadn't been filled yet (out of range before) may add any.
			int grown = onServer(s -> io.github.trapnouz.deadwake.spawn.Population.regions(s.overworld()).regions.get(key).original) - original;
			int pendingNow = onServer(s -> io.github.trapnouz.deadwake.spawn.Population.regions(s.overworld()).regions.get(key).pending);
			LOG.info("after clearing: {} in the region, {} of them from chunks filled since", back, grown);
			check(back <= grown && pendingNow == 0, "a cleared region stays cleared until a respawn, found " + back);
			int originalNow = original + grown;
			int aliveNow = onServer(s -> io.github.trapnouz.deadwake.spawn.Population.regions(s.overworld()).regions.get(key).alive);
			// 72 hours later, unseen for 16: it gets 10% of what it had (times the day's growth) back.
			long clock = onServer(s -> s.overworld().getOverworldClockTime());
			int queued = onServer(s -> {
				var regions = io.github.trapnouz.deadwake.spawn.Population.regions(s.overworld());
				var region = regions.regions.get(key);
				region.lastSeen = clock - 20000;
				int n = io.github.trapnouz.deadwake.spawn.Population.respawnNow(regions, clock);
				region.lastSeen = clock - 20000;
				return region.pending;
			});
			int expected = (int) Math.ceil(originalNow * config.respawnShare * io.github.trapnouz.deadwake.spawn.Population.growth(
				io.github.trapnouz.deadwake.difficulty.Threat.exactDay(clock)));
			LOG.info("respawn queued {} (expected {})", queued, expected);
			check(queued == Math.min(expected, originalNow - aliveNow), "a respawn brings back 10% of the first population");
			// A seen region gets nothing.
			int seenQueued = onServer(s -> {
				var regions = new io.github.trapnouz.deadwake.spawn.Population.Regions();
				var r = regions.get(1234L, clock);
				r.original = 40;
				r.alive = 0;
				r.lastSeen = clock - 1000;
				return io.github.trapnouz.deadwake.spawn.Population.respawnNow(regions, clock);
			});
			check(seenQueued == 0, "a region a player has been near lately doesn't respawn");
			// The queued dead appear while the player keeps away.
			for (int i = 0; i < 10; i++) {
				waitTicks(20);
				this.server.runOnServer(s -> io.github.trapnouz.deadwake.spawn.Population.regions(s.overworld()).regions.get(key).lastSeen = clock - 20000);
			}
			int respawned = residentsOf(key) - back;
			int pending = onServer(s -> io.github.trapnouz.deadwake.spawn.Population.regions(s.overworld()).regions.get(key).pending);
			LOG.info("after the respawn: {} of its dead back, {} still to come", respawned, pending);
			check(respawned > 0 && respawned <= queued, "the respawned dead appear in the region");
		} finally {
			config.spawnMode = "around_player";
			cmd("gamerule spawn_mobs false");
			cmd("gamemode survival @a");
		}
	}

	private int residentsOf(long key) {
		return onServer(s -> s.overworld().getEntitiesOfClass(Zombie.class, player(s).getBoundingBox().inflate(250),
			z -> z.isAlive() && Long.valueOf(key).equals(z.getAttached(io.github.trapnouz.deadwake.spawn.Population.HOME))).size());
	}

	private void testHelicopter() {
		DeadwakeConfig config = DeadwakeConfig.get();
		int oldDuration = config.helicopterDurationTicks;
		double oldRadius = config.helicopterNoiseRadius;
		config.helicopterEvent = true;
		config.helicopterDurationTicks = 500;
		config.helicopterNoiseRadius = 60.0;
		try {
			BlockPos top = stage(-300, 200, 6);
			cmd("gamemode creative @a");
			// Day 5: the plan is made, for a day between 6 and 9.
			this.server.runOnServer(s -> s.overworld().removeAttached(io.github.trapnouz.deadwake.spawn.Helicopter.PLAN));
			cmd("time set " + (24000L * 4 + 4000));
			waitTicks(120);
			var plan = onServer(s -> s.overworld().getAttached(io.github.trapnouz.deadwake.spawn.Helicopter.PLAN));
			LOG.info("the helicopter is planned for day {} at {}", plan == null ? -1 : plan.day(), plan == null ? -1 : plan.hour());
			check(plan != null && plan.day() >= 6 && plan.day() <= 9 && !plan.done(), "the helicopter comes once, between day 6 and 9");
			// Two idle zombies: one in earshot, one too far.
			int near = onServer(s -> {
				Zombie z = EntityTypes.ZOMBIE.spawn(s.overworld(), s.overworld().getHeightmapPos(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
					top.offset(45, 0, 0)), EntitySpawnReason.COMMAND);
				z.setPersistenceRequired();
				return z.getId();
			});
			int far = onServer(s -> {
				Zombie z = EntityTypes.ZOMBIE.spawn(s.overworld(), s.overworld().getHeightmapPos(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
					top.offset(-85, 0, 0)), EntitySpawnReason.COMMAND);
				z.setPersistenceRequired();
				return z.getId();
			});
			// Its time comes.
			long due = (plan.day() - 1L) * 24000L + Math.round((plan.hour() - 6.0) * 1000.0);
			cmd("time set " + (due + 50));
			int heli = -1;
			for (int i = 0; i < 20 && heli < 0; i++) {
				waitTicks(10);
				heli = onServer(s -> s.overworld().getEntitiesOfClass(io.github.trapnouz.deadwake.spawn.Helicopter.class, player(s).getBoundingBox().inflate(300))
					.stream().findFirst().map(h -> h.getId()).orElse(-1));
			}
			check(heli >= 0, "the helicopter should come when its time comes");
			int id = heli;
			// It flies in and circles low over the player.
			for (int i = 0; i < 30; i++) {
				waitTicks(10);
			}
			double dist = onServer(s -> {
				var h = s.overworld().getEntity(id);
				return Math.sqrt(Math.pow(h.getX() - player(s).getX(), 2) + Math.pow(h.getZ() - player(s).getZ(), 2));
			});
			double height = onServer(s -> s.overworld().getEntity(id).getY() - player(s).getY());
			LOG.info("helicopter {} blocks out, {} up", String.format(java.util.Locale.ROOT, "%.1f", dist), String.format(java.util.Locale.ROOT, "%.1f", height));
			check(dist < io.github.trapnouz.deadwake.spawn.Helicopter.RADIUS + 8 && height > 15, "it circles low over the player");
			boolean nearHeard = onServer(s -> io.github.trapnouz.deadwake.noise.NoiseSystem.getInvestigation((Zombie) s.overworld().getEntity(near)) != null);
			boolean farHeard = onServer(s -> io.github.trapnouz.deadwake.noise.NoiseSystem.getInvestigation((Zombie) s.overworld().getEntity(far)) != null);
			LOG.info("zombie 45 blocks off heads for it: {}; 85 blocks off (out of earshot here): {}", nearHeard, farHeard);
			check(nearHeard && !farHeard, "zombies in earshot head for it, ones beyond don't");
			// A look at it, from the ground.
			this.context.runOnClient(mc -> { if (!mc.gui.hud.isHidden()) mc.gui.hud.toggle(); });
			for (int i = 0; i < 3; i++) {
				var p = onServer(s -> s.overworld().getEntity(id).position());
				cmd("tp @a " + (top.getX() + 0.5) + " " + top.getY() + " " + (top.getZ() + 0.5) + " facing " + p.x + " " + (p.y + 1.0 - 1.62) + " " + p.z);
				waitTicks(3);
				this.context.takeScreenshot("helicopter_" + i);
				waitTicks(30);
			}
			this.context.runOnClient(mc -> { if (mc.gui.hud.isHidden()) mc.gui.hud.toggle(); });
			// After its time it flies off and is gone; it never comes back.
			boolean gone = false;
			for (int i = 0; i < 60 && !gone; i++) {
				waitTicks(20);
				gone = onServer(s -> s.overworld().getEntity(id) == null);
			}
			check(gone, "the helicopter should leave");
			boolean done = onServer(s -> s.overworld().getAttached(io.github.trapnouz.deadwake.spawn.Helicopter.PLAN).done());
			waitTicks(120);
			int again = onServer(s -> s.overworld().getEntitiesOfClass(io.github.trapnouz.deadwake.spawn.Helicopter.class, player(s).getBoundingBox().inflate(300)).size());
			check(done && again == 0, "it only ever comes once");
		} finally {
			config.helicopterEvent = false;
			config.helicopterDurationTicks = oldDuration;
			config.helicopterNoiseRadius = oldRadius;
			cmd("kill @e[type=!player,distance=..200]");
			cmd("time set 4000");
			cmd("gamemode survival @a");
		}
	}

	private int spawnIdle(BlockPos at) {
		return onServer(s -> {
			BlockPos ground = s.overworld().getHeightmapPos(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, at);
			Zombie z = EntityTypes.ZOMBIE.spawn(s.overworld(), ground, EntitySpawnReason.COMMAND);
			z.setPersistenceRequired();
			return z.getId();
		});
	}

	private void testVoice() {
		DeadwakeConfig config = DeadwakeConfig.get();
		check(!new DeadwakeConfig().voiceDrawsZombies, "voice is off unless you turn it on");
		check(Math.abs(io.github.trapnouz.deadwake.voice.Voice.radius(0) - config.voiceMinRadius) < 1e-6
			&& Math.abs(io.github.trapnouz.deadwake.voice.Voice.radius(1) - config.voiceMaxRadius) < 1e-6, "a whisper carries 4 blocks, a shout 24");
		// The level meter's maths: a full-scale sine is 3 dB under full scale; silence is the floor.
		byte[] sine = new byte[3200];
		for (int i = 0; i < 1600; i++) {
			short v = (short) (Math.sin(i * 2 * Math.PI * 440 / 16000) * 32767);
			sine[2 * i] = (byte) v;
			sine[2 * i + 1] = (byte) (v >> 8);
		}
		float db = io.github.trapnouz.deadwake.client.voice.Microphone.decibels(sine, sine.length);
		float quiet = io.github.trapnouz.deadwake.client.voice.Microphone.decibels(new byte[3200], 3200);
		LOG.info("microphone level of a full-scale sine: {} dB; of silence: {} dB", db, quiet);
		check(Math.abs(db + 3.0F) < 0.5F && quiet <= -89, "the microphone level is measured right");
		check(io.github.trapnouz.deadwake.client.voice.Microphone.loudness(-70, 0.25) < 0
			&& io.github.trapnouz.deadwake.client.voice.Microphone.loudness(-6, 0.25) >= 0.99F, "quiet doesn't count, a shout is full");

		cmd("time set 6000");
		BlockPos top = stage(-200, 60, 6);
		// (In creative, so the zombies stay idle instead of hunting the player.)
		cmd("gamemode creative @a");
		// A whisper isn't heard 10 blocks off; a shout is.
		int zombie = spawnIdle(top.offset(10, 0, 0));
		waitTicks(10);
		this.server.runOnServer(s -> io.github.trapnouz.deadwake.voice.Voice.heard(player(s), 0.05F));
		waitTicks(2);
		boolean whisper = onServer(s -> io.github.trapnouz.deadwake.noise.NoiseSystem.getInvestigation((Zombie) s.overworld().getEntity(zombie)) != null);
		waitTicks(8);
		this.server.runOnServer(s -> io.github.trapnouz.deadwake.voice.Voice.heard(player(s), 0.9F));
		waitTicks(2);
		boolean shout = onServer(s -> io.github.trapnouz.deadwake.noise.NoiseSystem.getInvestigation((Zombie) s.overworld().getEntity(zombie)) != null);
		LOG.info("zombie 10 blocks off: heard a whisper {}, a shout {}", whisper, shout);
		check(!whisper && shout, "a shout draws zombies a whisper doesn't");
		cmd("kill @e[type=!player,distance=..40]");

		// No microphone here: turning it on turns itself back off, with a message, and nothing breaks.
		this.context.runOnClient(mc -> config.voiceDrawsZombies = true);
		waitTicks(10);
		boolean running = this.context.computeOnClient(mc -> io.github.trapnouz.deadwake.client.voice.Microphone.running());
		boolean stillOn = config.voiceDrawsZombies;
		LOG.info("voice switched on with no microphone: listening {}, setting still on {}, reason: {}", running, stillOn,
			io.github.trapnouz.deadwake.client.voice.Microphone.problem());
		boolean voiceChat = net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("voicechat");
		// With Simple Voice Chat installed, Deadwake leaves the microphone to it (and the server listens to voice chat).
		check(voiceChat ? !running : (running || !stillOn), voiceChat ? "with voice chat installed, Deadwake doesn't open the microphone"
			: "with no microphone it turns itself off");
		// The loudness voice chat's audio is measured by: a quiet murmur doesn't count, a shout counts fully.
		short[] murmur = new short[960];
		short[] shoutPcm = new short[960];
		for (int i = 0; i < 960; i++) {
			double wave = Math.sin(i * 2 * Math.PI * 220 / 48000.0);
			murmur[i] = (short) (wave * 120);
			shoutPcm[i] = (short) (wave * 26000);
		}
		float murmurLoudness = io.github.trapnouz.deadwake.voice.Voice.loudness(io.github.trapnouz.deadwake.voice.Voice.decibels(murmur), config.voiceThreshold);
		float loud = io.github.trapnouz.deadwake.voice.Voice.loudness(io.github.trapnouz.deadwake.voice.Voice.decibels(shoutPcm), config.voiceThreshold);
		LOG.info("voice loudness: murmur {}, shout {}", murmurLoudness, loud);
		check(murmurLoudness < 0 && loud > 0.9F, "a murmur doesn't count, a shout counts fully");
		this.context.runOnClient(mc -> io.github.trapnouz.deadwake.client.voice.Microphone.stop());
		if (voiceChat) {
			// Deadwake's own microphone path is off with voice chat; the rest checks that path.
			this.context.runOnClient(mc -> config.voiceDrawsZombies = false);
			return;
		}

		// Talking (a loudness fed in place of the microphone): the client sends it and a zombie comes.
		int listener = spawnIdle(top.offset(0, 0, 12));
		waitTicks(10);
		this.context.runOnClient(mc -> {
			io.github.trapnouz.deadwake.client.voice.VoiceClient.testLoudness = 0.7F;
			config.voiceDrawsZombies = true;
		});
		try {
			waitTicks(20);
			this.context.takeScreenshot("voice_meter");
			boolean heard = onServer(s -> io.github.trapnouz.deadwake.noise.NoiseSystem.getInvestigation((Zombie) s.overworld().getEntity(listener)) != null);
			check(heard, "talking loud enough draws a zombie 12 blocks off");
		} finally {
			this.context.runOnClient(mc -> {
				io.github.trapnouz.deadwake.client.voice.VoiceClient.testLoudness = -1;
				config.voiceDrawsZombies = false;
			});
			cmd("kill @e[type=!player,distance=..40]");
			cmd("gamemode survival @a");
		}
	}

	private void testStarterKit() {
		// TaCZ isn't in the test game: nobody is given anything, and nobody is marked, so adding it later still arms them.
		boolean none = onServer(s -> io.github.trapnouz.deadwake.start.StarterKit.kit().isEmpty());
		Boolean marked = onServer(s -> player(s).getAttached(io.github.trapnouz.deadwake.start.StarterKit.GIVEN));
		check(none && marked == null, "without TaCZ there's no kit and the player isn't marked as having had it");
		// The kit as TaCZ reads it, built on stand-in items: the gun id, a full magazine, one chambered, and the spare rounds.
		DeadwakeConfig config = DeadwakeConfig.get();
		var kit = io.github.trapnouz.deadwake.start.StarterKit.build(net.minecraft.world.item.Items.IRON_INGOT, net.minecraft.world.item.Items.SHEARS, config);
		// (The ammo stand-in doesn't stack, like ammo in some TaCZ builds: the rounds must still come as one pile.)
		var gunTag = kit.getFirst().get(net.minecraft.core.component.DataComponents.CUSTOM_DATA).copyTag();
		int spare = kit.stream().skip(1).mapToInt(net.minecraft.world.item.ItemStack::getCount).sum();
		boolean ammoIds = kit.stream().skip(1).allMatch(st -> "tacz:9mm".equals(st.get(net.minecraft.core.component.DataComponents.CUSTOM_DATA).copyTag().getStringOr("AmmoId", "")));
		LOG.info("starter kit: {} stacks, gun {}, spare rounds {}", kit.size(), gunTag, spare);
		check("tacz:glock_17".equals(gunTag.getStringOr("GunId", "")) && "SEMI".equals(gunTag.getStringOr("GunFireMode", ""))
			&& gunTag.getIntOr("GunCurrentAmmoCount", 0) == 17 && gunTag.getBooleanOr("HasBulletInBarrel", false),
			"the pistol is a loaded semi-automatic Glock 17 with one in the chamber");
		check(spare == 34 && ammoIds, "two magazines of spare 9mm come with it");
		check(kit.size() == 2, "the spare rounds come as one pile, not a slot each (got " + (kit.size() - 1) + " piles)");
		cmd("clear @a");
		int[] given = onServer(s -> {
			io.github.trapnouz.deadwake.start.StarterKit.give(player(s), kit);
			var inventory = player(s).getInventory();
			int slots = 0;
			for (int i = 0; i < inventory.getContainerSize(); i++) {
				if (inventory.getItem(i).is(net.minecraft.world.item.Items.SHEARS)) {
					slots++;
				}
			}
			return new int[] {inventory.countItem(net.minecraft.world.item.Items.SHEARS), slots};
		});
		LOG.info("starter kit given: {} rounds in {} slot(s)", given[0], given[1]);
		check(given[0] == 34 && given[1] == 1, "the kit goes in the inventory, the rounds in a single slot");
		cmd("clear @a");
	}

	private void testAirdrops() {
		DeadwakeConfig config = DeadwakeConfig.get();
		long first = io.github.trapnouz.deadwake.airdrop.Airdrops.plan(net.minecraft.util.RandomSource.create(5), 1000, true);
		check(first >= 24000 + 3000 && first <= 24000 + 11000, "the first drop is planned for day 2, between 09:00 and 17:00, got " + first);
		int oldMin = config.airdropMinDistance;
		int oldMax = config.airdropMaxDistance;
		cmd("time set 6000");
		BlockPos top = stage(320, -320, 6);
		cmd("gamemode creative @a");
		try {
			// Close enough to watch it come down.
			config.airdropMinDistance = 40;
			config.airdropMaxDistance = 50;
			BlockPos target = onServer(s -> io.github.trapnouz.deadwake.airdrop.Airdrops.start(s.overworld(), player(s)));
			check(target != null, "a drop should find somewhere to land");
			// The crate shows on its parachute once the ground under it is in range (at once, or a moment later).
			int planes = 0;
			int falling = 0;
			for (int waited = 0; waited < 120 && (planes != 1 || falling != 1); waited += 10) {
				waitTicks(10);
				planes = onServer(s -> s.overworld().getEntitiesOfClass(io.github.trapnouz.deadwake.airdrop.AirdropPlane.class, player(s).getBoundingBox().inflate(300)).size());
				falling = onServer(s -> s.overworld().getEntitiesOfClass(io.github.trapnouz.deadwake.airdrop.FallingCrate.class, player(s).getBoundingBox().inflate(300)).size());
			}
			LOG.info("airdrop at {}: {} plane overhead, {} crate falling", target, planes, falling);
			check(planes == 1 && falling == 1, "the plane flies over and the crate comes down on its parachute");
			// Look at the plane, then at the crate coming down.
			this.context.runOnClient(mc -> { if (!mc.gui.hud.isHidden()) mc.gui.hud.toggle(); });
			var plane = onServer(s -> s.overworld().getEntitiesOfClass(io.github.trapnouz.deadwake.airdrop.AirdropPlane.class, player(s).getBoundingBox().inflate(300)).getFirst().position());
			cmd("tp @a " + (top.getX() + 0.5) + " " + top.getY() + " " + (top.getZ() + 0.5) + " facing " + plane.x + " " + (plane.y - 1.62) + " " + plane.z);
			waitTicks(3);
			this.context.takeScreenshot("airdrop_plane");
			waitTicks(150);
			var crate = onServer(s -> s.overworld().getEntitiesOfClass(io.github.trapnouz.deadwake.airdrop.FallingCrate.class, player(s).getBoundingBox().inflate(300)).getFirst().position());
			cmd("tp @a " + (target.getX() + 0.5 + 14) + " " + (target.getY() + 6) + " " + (target.getZ() + 0.5) + " facing " + crate.x + " " + (crate.y + 2.5 - 1.62) + " " + crate.z);
			waitTicks(5);
			this.context.takeScreenshot("airdrop_parachute");
			// It lands (60 blocks at 0.15 a tick).
			for (int i = 0; i < 20; i++) {
				waitTicks(20);
			}
			boolean block = onServer(s -> s.overworld().getBlockState(target).is(io.github.trapnouz.deadwake.airdrop.Airdrops.CRATE));
			int items = onServer(s -> {
				var be = (io.github.trapnouz.deadwake.airdrop.SupplyCrateBlockEntity) s.overworld().getBlockEntity(target);
				be.unpackLootTable(player(s));
				int n = 0;
				for (int i = 0; i < be.getContainerSize(); i++) {
					n += be.getItem(i).isEmpty() ? 0 : 1;
				}
				return n;
			});
			int dead = onServer(s -> s.overworld().getEntitiesOfClass(Zombie.class, new net.minecraft.world.phys.AABB(target).inflate(30)).size());
			boolean smoking = onServer(s -> io.github.trapnouz.deadwake.airdrop.Airdrops.state(s.overworld()).drops().stream()
				.anyMatch(d -> d.pos().equals(target) && d.landed() && d.smokeUntil() > s.overworld().getGameTime()));
			LOG.info("landed: crate block {}, {} stacks of supplies, {} of the dead round it, smoking {}", block, items, dead, smoking);
			check(block && items >= 6, "it lands as a supply crate full of supplies");
			check(dead >= config.airdropGuards, "the landing draws some of the dead");
			check(smoking, "it puts up smoke");
			cmd("kill @e[type=!player,distance=..120]");
			cmd("tp @a " + (target.getX() + 0.5 + 7) + " " + (target.getY() + 3) + " " + (target.getZ() + 0.5 + 5) + " facing " + (target.getX() + 0.5) + " " + (target.getY() - 1.0) + " " + (target.getZ() + 0.5));
			waitTicks(80);
			this.context.takeScreenshot("airdrop_crate");
			this.context.runOnClient(mc -> { if (mc.gui.hud.isHidden()) mc.gui.hud.toggle(); });

			// Too far to watch: it lands all the same, on time.
			config.airdropMinDistance = 250;
			config.airdropMaxDistance = 280;
			cmd("tp @a " + (top.getX() + 0.5) + " " + top.getY() + " " + (top.getZ() + 0.5));
			waitTicks(10);
			BlockPos far = onServer(s -> io.github.trapnouz.deadwake.airdrop.Airdrops.start(s.overworld(), player(s)));
			check(far != null, "a far drop should find somewhere to land");
			for (int i = 0; i < 23; i++) {
				waitTicks(20);
			}
			boolean farLanded = onServer(s -> s.overworld().getBlockState(far).is(io.github.trapnouz.deadwake.airdrop.Airdrops.CRATE));
			LOG.info("far drop at {} ({} blocks off): landed {}", far, (int) Math.sqrt(far.distToCenterSqr(top.getX(), top.getY(), top.getZ())), farLanded);
			check(farLanded, "a drop nobody watched still lands");
		} finally {
			config.airdropMinDistance = oldMin;
			config.airdropMaxDistance = oldMax;
			cmd("kill @e[type=!player,distance=..400]");
			cmd("gamemode survival @a");
			this.context.runOnClient(mc -> { if (mc.gui.hud.isHidden()) mc.gui.hud.toggle(); });
		}
	}

	private void testZombieKinds() {
		cmd("time set 4000"); // 10:00: full daylight, no night boost
		BlockPos top = stage(24, 0, 9);
		int y = top.getY();
		double cx = top.getX() + 0.5;
		double cz = top.getZ() + 0.5;
		int walker = spawnFrozen(EntityTypes.ZOMBIE, cx - 4.5, y, cz - 5, 0.0F);
		int crawler = spawnFrozen(io.github.trapnouz.deadwake.registry.ModEntities.CRAWLER, cx - 1.5, y, cz - 5, 0.0F);
		int runner = spawnFrozen(io.github.trapnouz.deadwake.registry.ModEntities.RUNNER, cx + 1.5, y, cz - 5, 0.0F);
		int sburg = spawnFrozen(io.github.trapnouz.deadwake.registry.ModEntities.SBURG, cx + 5.0, y, cz - 5, 0.0F);
		waitTicks(5);

		// Stats are the day's walker scaled by each kind's settings.
		double[] stats = onServer(s -> {
			DeadwakeConfig.Tier tier = io.github.trapnouz.deadwake.difficulty.DayTracker.getTier(s);
			ServerLevel level = s.overworld();
			double[] out = new double[8];
			int i = 0;
			for (int id : new int[] {crawler, runner, sburg, walker}) {
				Zombie z = (Zombie) level.getEntity(id);
				out[i++] = z.getAttributeValue(Attributes.MOVEMENT_SPEED) / tier.speed;
				out[i++] = z.getMaxHealth() / tier.health;
				if (i >= 8) {
					break;
				}
			}
			return out;
		});
		DeadwakeConfig config = DeadwakeConfig.get();
		LOG.info("kinds vs walker: crawler speed x{} health x{}, runner speed x{} health x{}, sburg speed x{} health x{}, walker speed x{} health x{}",
			stats[0], stats[1], stats[2], stats[3], stats[4], stats[5], stats[6], stats[7]);
		check(Math.abs(stats[0] - Math.sqrt(config.crawler.speed)) < 0.01 && Math.abs(stats[1] - config.crawler.health) < 0.01, "crawler stats");
		check(Math.abs(stats[2] - Math.sqrt(config.runner.speed)) < 0.01 && Math.abs(stats[3] - config.runner.health) < 0.01, "runner stats");
		check(Math.abs(stats[4] - Math.sqrt(config.sburg.speed)) < 0.01 && Math.abs(stats[5] - config.sburg.health) < 0.01, "sburg stats");
		check(Math.abs(stats[6] - 1) < 0.01 && Math.abs(stats[7] - 1) < 0.01, "walker stats unchanged");

		// The line-up, from the front and from the side.
		this.context.runOnClient(mc -> { if (!mc.gui.hud.isHidden()) mc.gui.hud.toggle(); });
		cmd("gamemode spectator @a");
		cmd("tp @a " + cx + " " + (y + 1.2) + " " + (cz + 2.5) + " facing " + cx + " " + (y + 1.0) + " " + (cz - 5));
		waitTicks(10);
		this.context.takeScreenshot("kinds_lineup");
		cmd("tp @a " + (cx + 6.5) + " " + (y + 1.6) + " " + (cz - 1.0) + " facing " + (cx - 1) + " " + (y + 0.6) + " " + (cz - 5));
		waitTicks(5);
		this.context.takeScreenshot("kinds_three_quarter");
		cmd("tp @a " + (cx - 1.0) + " " + (y + 0.35) + " " + (cz - 2.6) + " facing " + (cx - 1.5) + " " + (y + 0.45) + " " + (cz - 5));
		waitTicks(5);
		this.context.takeScreenshot("kinds_crawler_close");
		cmd("tp @a " + (cx + 5.0) + " " + (y + 2.2) + " " + (cz - 1.5) + " facing " + (cx + 5.0) + " " + (y + 2.0) + " " + (cz - 5));
		waitTicks(5);
		this.context.takeScreenshot("kinds_sburg_close");

		// Let them loose on a villager behind the camera: crawling, sprinting, lumbering. The sburg
		// would stop to spit at it, so spitting waits until its walk has been measured.
		double spitRange = DeadwakeConfig.get().sburgSpitRange;
		DeadwakeConfig.get().sburgSpitRange = 0;
		this.server.runOnServer(s -> {
			ServerLevel level = s.overworld();
			var villager = EntityTypes.VILLAGER.spawn(level, BlockPos.containing(cx, y, cz + 8), EntitySpawnReason.COMMAND);
			villager.setNoAi(true);
			villager.addEffect(new net.minecraft.world.effect.MobEffectInstance(MobEffects.RESISTANCE, 2000, 9));
			for (int id : new int[] {walker, crawler, runner, sburg}) {
				Zombie z = (Zombie) level.getEntity(id);
				z.setNoAi(false);
				z.setTarget(villager);
			}
		});
		cmd("tp @a " + (cx + 7.5) + " " + (y + 2.0) + " " + (cz + 1.5) + " facing " + cx + " " + (y + 0.8) + " " + (cz - 1));
		waitTicks(12);
		this.context.takeScreenshot("kinds_moving_1");
		waitTicks(6);
		this.context.takeScreenshot("kinds_moving_2");
		// Speeds once they are under way (the runner's lunge is excluded by measuring later).
		java.util.function.Supplier<double[]> zs = () -> onServer(s -> {
			ServerLevel level = s.overworld();
			return new double[] {level.getEntity(walker).getZ(), level.getEntity(crawler).getZ(), level.getEntity(runner).getZ(),
				level.getEntity(sburg).getZ()};
		});
		double[] before = zs.get();
		waitTicks(20);
		double[] after = zs.get();
		double[] moved = new double[4];
		for (int i = 0; i < 4; i++) {
			moved[i] = after[i] - before[i];
		}
		LOG.info("blocks per second: walker {}, crawler {}, runner {}, sburg {}", moved[0], moved[1], moved[2], moved[3]);
		check(moved[2] > moved[0] * 1.3, "the runner should outpace the walker");
		check(moved[1] > moved[0], "the crawler should be quicker than the walker");
		// (Its speed stat against a walker's is checked exactly above; walkers weave through the
		// others here, so they make a poor yardstick.)
		check(moved[3] > 0.3 && moved[3] < moved[1] && moved[3] < moved[2], "the sburg should lumber along, slower than crawlers and runners");
		DeadwakeConfig.get().sburgSpitRange = spitRange;

		// The sburg spits at a target out of reach.
		this.server.runOnServer(s -> {
			ServerLevel level = s.overworld();
			for (int id : new int[] {walker, crawler, runner}) {
				level.getEntity(id).discard();
			}
			Zombie z = (Zombie) level.getEntity(sburg);
			z.snapTo(cx, y, cz - 6, 0.0F, 0.0F);
		});
		int spitTicks = -1;
		boolean heaving = false;
		for (int t = 0; t < 140; t++) {
			waitTicks(1);
			int windup = onServer(s -> ((io.github.trapnouz.deadwake.zombie.variant.SburgZombie) s.overworld().getEntity(sburg)).spitWindup());
			if (windup > 0 && windup < io.github.trapnouz.deadwake.zombie.variant.SburgZombie.SPIT_WINDUP && !heaving) {
				// Frame it from the side as it heaves.
				double[] at = onServer(s -> {
					var e = s.overworld().getEntity(sburg);
					return new double[] {e.getX(), e.getY(), e.getZ()};
				});
				cmd("tp @a " + (at[0] + 4.5) + " " + (at[1] + 1.4) + " " + (at[2] + 2.5) + " facing " + at[0] + " " + (at[1] + 2.0) + " " + (at[2] + 0.5));
				if (windup < io.github.trapnouz.deadwake.zombie.variant.SburgZombie.SPIT_WINDUP / 2) {
					heaving = true;
					this.context.takeScreenshot("kinds_sburg_heave");
				}
			}
			int spits = onServer(s -> s.overworld().getEntitiesOfClass(io.github.trapnouz.deadwake.zombie.variant.LavaSpit.class,
				new AABB(cx - 20, y - 5, cz - 20, cx + 20, y + 10, cz + 20)).size());
			if (spits > 0) {
				spitTicks = t;
				waitTicks(3);
				this.context.takeScreenshot("kinds_sburg_spit");
				break;
			}
		}
		LOG.info("sburg spat after {} ticks (heaved first: {})", spitTicks, heaving);
		check(heaving && spitTicks >= 0, "the sburg should heave and spit at a target out of reach");
		cmd("kill @e[type=!player,distance=..40]");
		cmd("gamemode survival @a");
		this.context.runOnClient(mc -> { if (mc.gui.hud.isHidden()) mc.gui.hud.toggle(); });
	}

	private int frozenZombieInFront() {
		int id = onServer(s -> {
			ServerPlayer p = player(s);
			Zombie z = EntityTypes.ZOMBIE.spawn(p.level(), p.blockPosition().north(3), EntitySpawnReason.COMMAND);
			z.setBaby(false);
			z.setNoAi(true);
			z.setPersistenceRequired();
			z.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
			z.snapTo(p.getX(), p.getY(), p.getZ() - 2.5, 0.0F, 0.0F);
			z.setYHeadRot(0.0F);
			z.yBodyRot = 0.0F;
			return z.getId();
		});
		waitTicks(5);
		return id;
	}

	/** Makes the player look at a point and swing at the zombie from the server. */
	private void hit(int id, double heightFraction, double lateral, float health) {
		hit(id, heightFraction, lateral, health, 15);
	}

	private void hit(int id, double heightFraction, double lateral, float health, int waitAfter) {
		this.server.runOnServer(s -> {
			ServerPlayer p = player(s);
			Zombie z = (Zombie) p.level().getEntity(id);
			z.setHealth(health);
			// The zombie faces south (toward the player); its right hand is to the west (-x).
			net.minecraft.world.phys.Vec3 target = z.position().add(-lateral, z.getBbHeight() * heightFraction, 0);
			p.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, target);
			z.setInvulnerableTime(0);
			p.attack(z);
		});
		// Let the attack cooldown recharge so the next swing lands at full strength.
		waitTicks(waitAfter);
	}

	private void testInjuries() {
		cmd("gamemode survival @a");
		BlockPos spawn = onServer(s -> s.overworld().getRespawnData().pos());
		// Go there first so the chunk is loaded before reading the ground height.
		setPlayerPos(spawn.getX() + 20.5, 120, spawn.getZ() + 0.5);
		waitTicks(20);
		BlockPos top = onServer(s -> s.overworld().getHeightmapPos(
			net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, spawn.offset(20, 0, 0)));
		setPlayerPos(top.getX() + 0.5, top.getY(), top.getZ() + 0.5);
		cmd("fill " + (top.getX() - 3) + " " + (top.getY() - 1) + " " + (top.getZ() - 5) + " " + (top.getX() + 3) + " "
			+ (top.getY() - 1) + " " + (top.getZ() + 1) + " stone");
		cmd("fill " + (top.getX() - 3) + " " + top.getY() + " " + (top.getZ() - 5) + " " + (top.getX() + 3) + " "
			+ (top.getY() + 3) + " " + (top.getZ() + 1) + " air");
		setPlayerPos(top.getX() + 0.5, top.getY(), top.getZ() + 0.5);

		// A body blow that kills does not take the head off.
		int body = frozenZombieInFront();
		hit(body, 0.5, 0.0, 0.1F);
		boolean bodyHeadless = onServer(s -> {
			var e = player(s).level().getEntity(body);
			return !(e instanceof Zombie z) || !z.isDeadOrDying() || io.github.trapnouz.deadwake.zombie.ZombieInjuries.get(z).headless();
		});
		check(!bodyHeadless, "a killing blow to the body should kill without decapitating");
		waitTicks(30);

		// A punch or a shot to the head kills it with its head on (a bullet or an arrow makes a hole, it doesn't behead).
		int punched = frozenZombieInFront();
		hit(punched, 0.9, 0.0, 0.1F);
		boolean punchedHeadless = onServer(s -> player(s).level().getEntity(punched) instanceof Zombie z
			&& io.github.trapnouz.deadwake.zombie.ZombieInjuries.get(z).headless());
		check(!punchedHeadless, "a fist to the head kills without taking the head off");
		waitTicks(30);
		int shot = frozenZombieInFront();
		boolean[] shotResult = onServer(s -> {
			ServerPlayer p = player(s);
			Zombie z = (Zombie) p.level().getEntity(shot);
			var arrow = new net.minecraft.world.entity.projectile.arrow.Arrow(p.level(), p, new ItemStack(Items.ARROW), null);
			net.minecraft.world.phys.Vec3 at = z.position().add(0, z.getBbHeight() * 0.9, 0.35);
			arrow.setPos(at.x, at.y, at.z);
			arrow.setDeltaMovement(0, 0, -2.5);
			z.setInvulnerableTime(0);
			z.hurtServer(p.level(), p.level().damageSources().arrow(arrow, p), 500.0F);
			return new boolean[] {z.isDeadOrDying(), io.github.trapnouz.deadwake.zombie.ZombieInjuries.get(z).headless(),
				io.github.trapnouz.deadwake.zombie.WoundMarks.get(z).stream().anyMatch(m -> m.part() == io.github.trapnouz.deadwake.zombie.WoundMarks.HEAD)};
		});
		LOG.info("head shot with an arrow: dead {}, headless {}, hole in the head {}", shotResult[0], shotResult[1], shotResult[2]);
		check(shotResult[0] && !shotResult[1] && shotResult[2], "a killing shot to the head leaves the head on, with a hole where it went in");
		waitTicks(30);

		// A killing sword blow to the head takes it off, and the helmet falls off.
		int head = frozenZombieInFront();
		this.server.runOnServer(s -> player(s).setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_SWORD)));
		waitTicks(15);
		this.context.runOnClient(mc -> { if (!mc.gui.hud.isHidden()) mc.gui.hud.toggle(); });
		hit(head, 0.9, 0.0, 0.1F, 7);
		this.context.takeScreenshot("zombie_decapitated");
		this.context.runOnClient(mc -> { if (mc.gui.hud.isHidden()) mc.gui.hud.toggle(); });
		boolean[] headResult = onServer(s -> {
			ServerPlayer p = player(s);
			var e = p.level().getEntity(head);
			boolean headless = e instanceof Zombie z && io.github.trapnouz.deadwake.zombie.ZombieInjuries.get(z).headless();
			boolean helmetDropped = !p.level().getEntitiesOfClass(ItemEntity.class, p.getBoundingBox().inflate(6),
				i -> i.getItem().is(Items.IRON_HELMET)).isEmpty();
			return new boolean[] {headless, helmetDropped};
		});
		check(headResult[0], "a killing sword blow to the head should decapitate the zombie");
		this.server.runOnServer(s -> player(s).setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, ItemStack.EMPTY));
		check(headResult[1], "the helmet should fall off with the head");
		waitTicks(40);

		// Hard blows to an arm cut it off (the chance is random, so swing a few times).
		int arms = frozenZombieInFront();
		this.server.runOnServer(s -> {
			ServerPlayer p = player(s);
			p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new ItemStack(Items.DIAMOND_SWORD));
			((Zombie) p.level().getEntity(arms)).setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_SHOVEL));
		});
		waitTicks(3);
		boolean rightGone = false;
		boolean leftGone = false;
		for (int i = 0; i < 40 && !(rightGone && leftGone); i++) {
			hit(arms, 0.6, rightGone ? -0.38 : 0.38, 200.0F);
			boolean[] state = onServer(s -> {
				var inj = io.github.trapnouz.deadwake.zombie.ZombieInjuries.get((Zombie) player(s).level().getEntity(arms));
				return new boolean[] {inj.noRightArm(), inj.noLeftArm(), inj.headless()};
			});
			check(!state[2], "an arm hit should never take the head off");
			rightGone = state[0];
			leftGone = state[1];
		}
		check(rightGone && leftGone, "repeated sword blows to each arm should cut them off (right=" + rightGone + ", left=" + leftGone + ")");
		double[] armResult = onServer(s -> {
			ServerPlayer p = player(s);
			Zombie z = (Zombie) p.level().getEntity(arms);
			boolean shovelDropped = !p.level().getEntitiesOfClass(ItemEntity.class, p.getBoundingBox().inflate(6),
				i -> i.getItem().is(Items.IRON_SHOVEL)).isEmpty();
			return new double[] {z.getMainHandItem().isEmpty() && shovelDropped ? 1 : 0, z.getAttributeValue(Attributes.ATTACK_DAMAGE),
				z.getAttributeBaseValue(Attributes.ATTACK_DAMAGE)};
		});
		check(armResult[0] == 1, "the severed hand should drop what it was holding");
		check(armResult[1] < armResult[2], "an armless zombie should hit weaker");

		// The injuries reach the client, and the zombie looks the part: no arms, bloodied.
		boolean clientSees = this.context.computeOnClient(mc -> {
			var e = mc.level.getEntity(arms);
			return e instanceof Zombie z && z.getAttachedOrElse(io.github.trapnouz.deadwake.zombie.ZombieInjuries.INJURIES,
				io.github.trapnouz.deadwake.zombie.Injuries.NONE).noLeftArm();
		});
		check(clientSees, "injuries should be synced to the client");
		this.server.runOnServer(s -> ((Zombie) player(s).level().getEntity(arms)).setHealth(4.0F));
		cmd("gamemode spectator @a");
		this.server.runOnServer(s -> {
			ServerPlayer p = player(s);
			Zombie z = (Zombie) p.level().getEntity(arms);
			p.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, z.position().add(0, 1.2, 0));
		});
		this.context.runOnClient(mc -> { if (!mc.gui.hud.isHidden()) mc.gui.hud.toggle(); });
		waitTicks(40);
		this.context.takeScreenshot("zombie_armless_bloodied");
		this.context.runOnClient(mc -> { if (mc.gui.hud.isHidden()) mc.gui.hud.toggle(); });
	}


	/**
	 * Fires an arrow-like shot through a zombie from the west (travelling east), at a height on its
	 * body: the shot kills it (the hit point and push come from the shot, like a bullet).
	 */
	private void shootFromWest(int id, double heightFraction, float damage) {
		this.server.runOnServer(s -> {
			ServerPlayer p = player(s);
			Zombie z = (Zombie) p.level().getEntity(id);
			var arrow = new net.minecraft.world.entity.projectile.arrow.Arrow(p.level(), p, new ItemStack(Items.ARROW), null);
			net.minecraft.world.phys.Vec3 at = z.position().add(-0.35 * z.getScale(), z.getBbHeight() * heightFraction, 0);
			arrow.setPos(at.x, at.y, at.z);
			arrow.setDeltaMovement(2.5, 0, 0);
			z.setInvulnerableTime(0);
			z.hurtServer(p.level(), p.level().damageSources().arrow(arrow, p), damage);
		});
	}

	private void recordRagdollVideo() {
		cmd("gamerule send_command_feedback false");
		cmd("time set 6000");
		BlockPos top = stage(60, 60, 9);
		int cx = top.getX();
		int y = top.getY();
		int cz = top.getZ();
		// A step two blocks high along the east side, for a body to go over.
		cmd("fill " + (cx + 3) + " " + y + " " + (cz - 9) + " " + (cx + 9) + " " + (y + 1) + " " + (cz + 9) + " stone");
		this.context.runOnClient(mc -> {
			if (!mc.gui.hud.isHidden()) mc.gui.hud.toggle();
			mc.gui.hud.getChat().clearMessages(false);
		});
		cmd("gamemode spectator @a");
		java.util.function.BiConsumer<String, Integer> frames = (scene, count) -> {
			for (int i = 0; i < count; i++) {
				this.context.waitTicks(1);
				this.context.takeScreenshot(String.format(java.util.Locale.ROOT, "video_%04d_%s", this.videoFrame++, scene));
			}
		};
		// Each scene: the camera to the south looking north at the zombie, which faces west toward the shot.
		java.util.function.BiConsumer<Double, Double> camera = (x, z) ->
			cmd("tp @a " + (x + 0.9) + " " + (y + 1.7) + " " + (z + 4.6) + " facing " + (x + 0.9) + " " + (y + 0.7) + " " + z);

		// 1. Shot in the chest on open ground: it folds and drops.
		int chest = spawnFrozen(EntityTypes.ZOMBIE, cx - 4.5, y, cz - 4.5, 90.0F);
		camera.accept(cx - 4.5, cz - 4.5);
		frames.accept("chest", 8);
		shootFromWest(chest, 0.55, 500.0F);
		frames.accept("chest", 55);
		// 2. Shot in the head: the head stays on, it goes over backwards.
		int head = spawnFrozen(EntityTypes.ZOMBIE, cx - 4.5, y, cz + 0.5, 90.0F);
		camera.accept(cx - 4.5, cz + 0.5);
		frames.accept("head", 8);
		shootFromWest(head, 0.9, 500.0F);
		frames.accept("head", 55);
		// 3. Beheaded with a blade, then down.
		int behead = spawnFrozen(EntityTypes.HUSK, cx - 4.5, y, cz + 5.5, 90.0F);
		camera.accept(cx - 4.5, cz + 5.5);
		frames.accept("behead", 8);
		this.server.runOnServer(s -> {
			Zombie z = (Zombie) s.overworld().getEntity(behead);
			io.github.trapnouz.deadwake.zombie.ZombieInjuries.decapitate(s.overworld(), z, new net.minecraft.world.phys.Vec3(1, 0, 0));
		});
		shootFromWest(behead, 0.6, 500.0F);
		frames.accept("behead", 55);
		// 4. Knocked off the step: over the edge and down onto the ground below it.
		int ledge = spawnFrozen(EntityTypes.ZOMBIE, cx + 3.45, y + 2, cz - 4.5, 270.0F);
		this.server.runOnServer(s -> {
			Zombie z = (Zombie) s.overworld().getEntity(ledge);
			z.snapTo(cx + 3.45, y + 2, cz - 4.5, 90.0F, 0.0F);
			z.yBodyRot = 90.0F;
		});
		cmd("tp @a " + (cx + 1.0) + " " + (y + 2.6) + " " + (cz + 0.5) + " facing " + (cx + 2.6) + " " + (y + 1.2) + " " + (cz - 4.5));
		frames.accept("ledge", 8);
		this.server.runOnServer(s -> {
			ServerPlayer p = player(s);
			Zombie z = (Zombie) p.level().getEntity(ledge);
			var arrow = new net.minecraft.world.entity.projectile.arrow.Arrow(p.level(), p, new ItemStack(Items.ARROW), null);
			net.minecraft.world.phys.Vec3 at = z.position().add(0.35, z.getBbHeight() * 0.7, 0);
			arrow.setPos(at.x, at.y, at.z);
			arrow.setDeltaMovement(-2.5, 0, 0);
			z.setInvulnerableTime(0);
			z.hurtServer(p.level(), p.level().damageSources().arrow(arrow, p), 500.0F);
		});
		frames.accept("ledge", 60);
		// 5. A sburg goes down hard.
		int sburg = spawnFrozen(io.github.trapnouz.deadwake.registry.ModEntities.SBURG, cx - 3.5, y, cz - 0.5, 90.0F);
		cmd("tp @a " + (cx - 2.2) + " " + (y + 2.4) + " " + (cz + 5.4) + " facing " + (cx - 2.4) + " " + (y + 0.8) + " " + (cz - 0.5));
		frames.accept("sburg", 8);
		shootFromWest(sburg, 0.7, 500.0F);
		frames.accept("sburg", 60);
		cmd("gamemode survival @a");
		this.context.runOnClient(mc -> { if (mc.gui.hud.isHidden()) mc.gui.hud.toggle(); });
	}

	private void testRotcap() {
		BlockPos top = stage(-140, 220, 14);
		int x = top.getX();
		int y = top.getY();
		int z = top.getZ();
		cmd("gamemode survival @a");
		cmd("time set 1000");
		setPlayerPos(x + 0.5, y, z + 0.5);
		// A close look first (for the docs).
		int still = spawnFrozen(io.github.trapnouz.deadwake.registry.ModEntities.ROTCAP, x + 0.5, y, z - 2.5, 0.0F);
		this.context.runOnClient(mc -> { if (!mc.gui.hud.isHidden()) mc.gui.hud.toggle(); });
		cmd("gamemode spectator @a");
		cmd("tp @a " + (x + 1.1) + " " + (y - 0.1) + " " + (z + 0.3) + " 167 6");
		waitTicks(10);
		this.context.takeScreenshot("rotcap");
		cmd("tp @a " + (x - 1.1) + " " + (y + 0.1) + " " + (z - 1.0) + " -131 10");
		waitTicks(5);
		this.context.takeScreenshot("rotcap_side");
		cmd("gamemode survival @a");
		this.context.runOnClient(mc -> { if (mc.gui.hud.isHidden()) mc.gui.hud.toggle(); });
		double[] stats = onServer(s -> {
			var r = (Zombie) s.overworld().getEntity(still);
			var w = EntityTypes.ZOMBIE.spawn(s.overworld(), BlockPos.containing(x + 6.5, y, z + 6.5), EntitySpawnReason.COMMAND);
			double[] out = {r.getMaxHealth(), w.getMaxHealth(), r.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE),
				w.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE)};
			w.discard();
			r.discard();
			return out;
		});
		LOG.info("rotcap: health {} (walker {}), damage {} (walker {})", stats[0], stats[1], stats[2], stats[3]);
		check(stats[0] > stats[1] && stats[2] > stats[3] * 1.5, "a rotcap is tougher than a walker and bites much harder");

		// Blind: standing still and quiet ten blocks away, it doesn't find you.
		setPlayerPos(x + 0.5, y, z + 6.5);
		int hunter = onServer(s -> {
			var r = io.github.trapnouz.deadwake.registry.ModEntities.ROTCAP.spawn(s.overworld(), BlockPos.containing(x + 0.5, y, z - 4.5), EntitySpawnReason.COMMAND);
			r.setPersistenceRequired();
			return r.getId();
		});
		waitTicks(80);
		boolean found = onServer(s -> ((Zombie) s.overworld().getEntity(hunter)).getTarget() != null);
		// A loud noise where you stand gives you away.
		this.server.runOnServer(s -> io.github.trapnouz.deadwake.noise.NoiseSystem.loudNoise(s.overworld(), player(s).position(), 32, 0.6));
		boolean heard = false;
		for (int i = 0; i < 12 && !heard; i++) {
			waitTicks(10);
			heard = onServer(s -> ((Zombie) s.overworld().getEntity(hunter)).getTarget() instanceof ServerPlayer);
		}
		LOG.info("rotcap: found a quiet player 11 blocks off: {}; after a loud noise: {}", found, heard);
		check(!found, "a rotcap can't find a quiet player out of reach: it's blind");
		check(heard, "a loud noise gives you away to a rotcap");

		// Its death bursts in spores that sicken anyone right next to it.
		boolean[] spores = onServer(s -> {
			ServerPlayer p = player(s);
			var r = (Zombie) s.overworld().getEntity(hunter);
			r.snapTo(p.getX() + 1.2, p.getY(), p.getZ(), 0, 0);
			r.setInvulnerableTime(0);
			r.hurtServer(s.overworld(), s.overworld().damageSources().playerAttack(p), 500.0F);
			return new boolean[] {r.isDeadOrDying(), p.hasEffect(net.minecraft.world.effect.MobEffects.NAUSEA)};
		});
		LOG.info("rotcap: killed {}, spores made the player sick {}", spores[0], spores[1]);
		check(spores[0] && spores[1], "a dying rotcap bursts in spores that sicken you");
		this.server.runOnServer(s -> {
			player(s).removeAllEffects();
			io.github.trapnouz.deadwake.infection.InfectionManager.cure(player(s));
		});
		cmd("kill @e[type=deadwake:rotcap]");
	}

	@SuppressWarnings("unchecked")
	private void testBackpacks() {
		// Every tier can be made, each from the one before.
		for (String id : List.of("leather_backpack", "iron_backpack", "gold_backpack", "diamond_backpack", "netherite_backpack_smithing")) {
			boolean present = onServer(s -> s.getRecipeManager()
				.byKey(ResourceKey.create(Registries.RECIPE, Identifier.fromNamespaceAndPath("deadwake", id))).isPresent());
			check(present, "missing recipe deadwake:" + id);
		}
		// Upgrading keeps what's inside: leather -> iron (8 ingots) -> gold -> diamond, then netherite at the smithing table.
		String[] upgraded = onServer(s -> {
			ItemStack pack = new ItemStack(ModItems.LEATHER_BACKPACK);
			pack.set(net.minecraft.core.component.DataComponents.CONTAINER, net.minecraft.world.item.component.ItemContainerContents.fromItems(
				List.of(new ItemStack(Items.BREAD, 7), ItemStack.EMPTY, new ItemStack(Items.TORCH, 20))));
			String[] out = new String[5];
			Object[][] steps = {{"iron_backpack", Items.IRON_INGOT, 8}, {"gold_backpack", Items.GOLD_INGOT, 8}, {"diamond_backpack", Items.DIAMOND, 6}};
			for (int i = 0; i < steps.length; i++) {
				var holder = s.getRecipeManager().byKey(ResourceKey.create(Registries.RECIPE, Identifier.fromNamespaceAndPath("deadwake", (String) steps[i][0]))).orElseThrow();
				var recipe = (net.minecraft.world.item.crafting.Recipe<net.minecraft.world.item.crafting.CraftingInput>) holder.value();
				List<ItemStack> grid = new ArrayList<>();
				grid.add(pack);
				for (int k = 0; k < 8; k++) {
					grid.add(k < (int) steps[i][2] ? new ItemStack((net.minecraft.world.item.Item) steps[i][1]) : ItemStack.EMPTY);
				}
				var input = net.minecraft.world.item.crafting.CraftingInput.of(3, 3, grid);
				if (!recipe.matches(input, s.overworld())) {
					out[i] = "no match";
					return out;
				}
				pack = recipe.assemble(input);
				out[i] = BuiltInRegistries.ITEM.getKey(pack.getItem()).getPath() + ":" + io.github.trapnouz.deadwake.backpack.Backpacks.used(pack);
			}
			var smithing = (net.minecraft.world.item.crafting.Recipe<net.minecraft.world.item.crafting.SmithingRecipeInput>) s.getRecipeManager()
				.byKey(ResourceKey.create(Registries.RECIPE, Identifier.fromNamespaceAndPath("deadwake", "netherite_backpack_smithing"))).orElseThrow().value();
			var input = new net.minecraft.world.item.crafting.SmithingRecipeInput(new ItemStack(Items.NETHERITE_UPGRADE_SMITHING_TEMPLATE), pack,
				new ItemStack(Items.NETHERITE_INGOT));
			pack = smithing.matches(input, s.overworld()) ? smithing.assemble(input) : ItemStack.EMPTY;
			out[3] = BuiltInRegistries.ITEM.getKey(pack.getItem()).getPath() + ":" + io.github.trapnouz.deadwake.backpack.Backpacks.used(pack);
			out[4] = String.valueOf(pack.has(net.minecraft.core.component.DataComponents.DAMAGE_RESISTANT));
			return out;
		});
		LOG.info("backpack upgrades: {}", String.join(", ", upgraded));
		check("iron_backpack:2".equals(upgraded[0]) && "gold_backpack:2".equals(upgraded[1]) && "diamond_backpack:2".equals(upgraded[2]),
			"each upgrade gives the next tier with the same contents: " + String.join(", ", upgraded));
		check("netherite_backpack:2".equals(upgraded[3]) && "true".equals(upgraded[4]),
			"the smithing table makes a fireproof netherite backpack, contents kept: " + upgraded[3] + " " + upgraded[4]);

		BlockPos top = stage(-150, 250, 10);
		int x = top.getX();
		int y = top.getY();
		int z = top.getZ();
		cmd("time set 1000");
		setPlayerPos(x + 0.5, y, z + 0.5);

		// Right-click puts it on your back.
		useItemOnce(ModItems.LEATHER_BACKPACK);
		boolean worn = onServer(s -> player(s).getAttached(io.github.trapnouz.deadwake.backpack.Backpacks.BACK) != null
			&& io.github.trapnouz.deadwake.backpack.Backpacks.worn(player(s)).is(ModItems.LEATHER_BACKPACK) && player(s).getMainHandItem().isEmpty());
		check(worn, "right-clicking a backpack puts it on your back");
		this.context.waitFor(mc -> io.github.trapnouz.deadwake.backpack.Backpacks.wornTier(mc.player) != null, 100);
		// The back slot in the inventory shows it, on both sides.
		boolean inSlot = this.context.computeOnClient(mc -> mc.player.inventoryMenu.slots.stream()
			.anyMatch(slot -> slot instanceof io.github.trapnouz.deadwake.backpack.BackSlot && slot.getItem().is(ModItems.LEATHER_BACKPACK)));
		check(inSlot, "the back slot in the client's inventory shows the backpack");

		// B opens it, as a chest the backpack's size.
		this.context.getInput().pressKey(io.github.trapnouz.deadwake.client.backpack.BackpackClient.OPEN);
		this.context.waitFor(mc -> mc.gui.screen() instanceof net.minecraft.client.gui.screens.inventory.ContainerScreen, 100);
		int rows = this.context.computeOnClient(mc -> ((net.minecraft.client.gui.screens.inventory.ContainerScreen) mc.gui.screen()).getMenu().getRowCount());
		boolean[] rules = onServer(s -> {
			var menu = player(s).containerMenu;
			boolean backpackMenu = menu instanceof io.github.trapnouz.deadwake.backpack.BackpackMenu;
			menu.getSlot(0).set(new ItemStack(Items.APPLE, 10));
			menu.getSlot(4).set(new ItemStack(Items.ARROW, 32));
			menu.broadcastChanges();
			return new boolean[] {backpackMenu, menu.getSlot(1).mayPlace(new ItemStack(ModItems.IRON_BACKPACK)),
				menu.getSlot(1).mayPlace(new ItemStack(Items.COBBLESTONE))};
		});
		check(rows == 2, "a leather backpack opens with two rows, got " + rows);
		check(rules[0], "the server opened a backpack menu");
		check(!rules[1] && rules[2], "a backpack takes ordinary things but not another backpack");
		waitTicks(5);
		this.context.takeScreenshot("backpack_open");
		this.context.runOnClient(mc -> mc.player.closeContainer());
		waitTicks(5);
		long inside = onServer(s -> io.github.trapnouz.deadwake.backpack.Backpacks.used(io.github.trapnouz.deadwake.backpack.Backpacks.worn(player(s))));
		check(inside == 2, "what was put in stays in the backpack after closing it, got " + inside + " stacks");

		// The inventory screen's back slot, beside the offhand.
		this.context.runOnClient(mc -> mc.gui.setScreen(new net.minecraft.client.gui.screens.inventory.InventoryScreen(mc.player)));
		waitTicks(5);
		this.context.takeScreenshot("backpack_slot");
		// Shift-click takes it off into the inventory, and puts it back on.
		int backIndex = this.context.computeOnClient(mc -> {
			var slots = mc.player.inventoryMenu.slots;
			for (int i = 0; i < slots.size(); i++) {
				if (slots.get(i) instanceof io.github.trapnouz.deadwake.backpack.BackSlot) {
					return i;
				}
			}
			return -1;
		});
		this.context.runOnClient(mc -> mc.gameMode.handleContainerInput(0, backIndex, 0, net.minecraft.world.inventory.ContainerInput.QUICK_MOVE, mc.player));
		waitTicks(5);
		boolean[] off = onServer(s -> {
			boolean carried = false;
			for (int i = 0; i < 36; i++) {
				carried |= player(s).getInventory().getItem(i).is(ModItems.LEATHER_BACKPACK);
			}
			return new boolean[] {io.github.trapnouz.deadwake.backpack.Backpacks.worn(player(s)).isEmpty(), carried};
		});
		LOG.info("backpack shift-clicked off: back slot empty {}, in inventory {}", off[0], off[1]);
		check(off[0] && off[1], "shift-clicking the back slot moves the backpack into the inventory");
		int packSlot = onServer(s -> {
			var inv = player(s).getInventory();
			for (int i = 0; i < 36; i++) {
				if (inv.getItem(i).is(ModItems.LEATHER_BACKPACK)) {
					return i < 9 ? 36 + i : i;
				}
			}
			return -1;
		});
		this.context.runOnClient(mc -> mc.gameMode.handleContainerInput(0, packSlot, 0, net.minecraft.world.inventory.ContainerInput.QUICK_MOVE, mc.player));
		waitTicks(5);
		boolean on = onServer(s -> io.github.trapnouz.deadwake.backpack.Backpacks.worn(player(s)).is(ModItems.LEATHER_BACKPACK)
			&& io.github.trapnouz.deadwake.backpack.Backpacks.used(io.github.trapnouz.deadwake.backpack.Backpacks.worn(player(s))) == 2);
		check(on, "shift-clicking a backpack in the inventory puts it on, contents and all");
		this.context.runOnClient(mc -> mc.gui.setScreen(null));

		// The creative inventory has the slot too, right of the armour.
		cmd("gamemode creative @a");
		waitTicks(5);
		this.context.runOnClient(mc -> {
			var screen = new net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen(mc.player, mc.player.connection.enabledFeatures(), false);
			mc.gui.setScreen(screen);
			try {
				var select = net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen.class.getDeclaredMethod("selectTab",
					net.minecraft.world.item.CreativeModeTab.class);
				select.setAccessible(true);
				select.invoke(screen, BuiltInRegistries.CREATIVE_MODE_TAB.getValueOrThrow(net.minecraft.world.item.CreativeModeTabs.INVENTORY));
			} catch (ReflectiveOperationException e) {
				throw new IllegalStateException(e);
			}
		});
		waitTicks(5);
		boolean placed = this.context.computeOnClient(mc -> mc.gui.screen() instanceof net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen creative
			&& creative.getMenu().slots.stream().anyMatch(slot -> slot.x == io.github.trapnouz.deadwake.client.backpack.BackpackClient.CREATIVE_X
				&& slot.y == io.github.trapnouz.deadwake.client.backpack.BackpackClient.CREATIVE_Y && slot.getItem().is(ModItems.LEATHER_BACKPACK)));
		this.context.takeScreenshot("backpack_slot_creative");
		this.context.runOnClient(mc -> mc.gui.setScreen(null));
		cmd("gamemode survival @a");
		check(placed, "the creative inventory shows the back slot right of the armour");

		// What everyone sees: the pack on your back, bigger for each tier.
		this.context.runOnClient(mc -> {
			if (!mc.gui.hud.isHidden()) {
				mc.gui.hud.toggle();
			}
			mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK);
		});
		net.minecraft.world.item.Item[] tiers = {ModItems.LEATHER_BACKPACK, ModItems.IRON_BACKPACK, ModItems.GOLD_BACKPACK, ModItems.DIAMOND_BACKPACK,
			ModItems.NETHERITE_BACKPACK};
		String[] names = {"leather", "iron", "gold", "diamond", "netherite"};
		try {
			for (int i = 0; i < tiers.length; i++) {
				net.minecraft.world.item.Item tier = tiers[i];
				this.server.runOnServer(s -> io.github.trapnouz.deadwake.backpack.Backpacks.setWorn(player(s), new ItemStack(tier)));
				cmd("tp @a " + (x + 0.5) + " " + y + " " + (z + 0.5) + " 160 18");
				int index = i;
				this.context.waitFor(mc -> io.github.trapnouz.deadwake.backpack.Backpacks.wornTier(mc.player) != null
					&& io.github.trapnouz.deadwake.backpack.Backpacks.wornTier(mc.player).ordinal() == index, 100);
				waitTicks(5);
				this.context.takeScreenshot("backpack_" + names[i]);
			}
			this.context.runOnClient(mc -> mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_FRONT));
			cmd("tp @a " + (x + 0.5) + " " + y + " " + (z + 0.5) + " 200 10");
			waitTicks(5);
			this.context.takeScreenshot("backpack_front");
			// Held in the hand, it's a real 3D pack.
			this.server.runOnServer(s -> {
				player(s).getInventory().setSelectedSlot(0);
				player(s).getInventory().setItem(0, new ItemStack(ModItems.IRON_BACKPACK));
			});
			this.context.runOnClient(mc -> mc.player.getInventory().setSelectedSlot(0));
			cmd("tp @a " + (x + 0.5) + " " + y + " " + (z + 0.5) + " 150 10");
			waitTicks(5);
			this.context.takeScreenshot("backpack_held_third");
			// (F1's hidden HUD hides the hand too.)
			this.context.runOnClient(mc -> {
				mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
				if (mc.gui.hud.isHidden()) {
					mc.gui.hud.toggle();
				}
			});
			waitTicks(5);
			this.context.takeScreenshot("backpack_held_first");
			this.context.runOnClient(mc -> {
				if (!mc.gui.hud.isHidden()) {
					mc.gui.hud.toggle();
				}
			});

			// Every tier side by side on mannequins (they're drawn like players), from behind and from the front.
			this.server.runOnServer(s -> player(s).getInventory().clearContent());
			for (int i = 0; i < tiers.length; i++) {
				cmd("summon minecraft:mannequin " + (x - 3.5 + i * 1.6) + " " + y + " " + (z + 0.5)
					+ " {immovable:1b,hide_description:1b,Rotation:[0f,0f]}");
			}
			waitTicks(5);
			this.server.runOnServer(s -> {
				var mannequins = s.overworld().getEntitiesOfClass(net.minecraft.world.entity.decoration.Mannequin.class,
					new net.minecraft.world.phys.AABB(top).inflate(8));
				// Seen from behind, +x is on the left: leather on the left, netherite on the right.
				mannequins.sort((a, b) -> Double.compare(b.getX(), a.getX()));
				for (int i = 0; i < mannequins.size() && i < tiers.length; i++) {
					mannequins.get(i).setAttached(io.github.trapnouz.deadwake.backpack.Backpacks.WORN_TIER, i);
				}
			});
			cmd("gamemode spectator @a");
			this.context.runOnClient(mc -> mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON));
			cmd("tp @a " + (x - 0.3) + " " + (y + 1.45) + " " + (z - 3.1) + " 0 16");
			this.context.waitFor(mc -> mc.level.getEntitiesOfClass(net.minecraft.world.entity.decoration.Mannequin.class,
				mc.player.getBoundingBox().inflate(12), m -> io.github.trapnouz.deadwake.backpack.Backpacks.wornTier(m) != null).size() >= tiers.length, 100);
			waitTicks(10);
			this.context.takeScreenshot("backpack_lineup");
			cmd("tp @a " + (x - 5.0) + " " + (y + 1.9) + " " + (z - 1.4) + " -38 18");
			waitTicks(5);
			this.context.takeScreenshot("backpack_close");
			cmd("tp @a " + (x - 0.3) + " " + (y + 1.45) + " " + (z + 3.6) + " 180 12");
			waitTicks(5);
			this.context.takeScreenshot("backpack_lineup_front");
			cmd("kill @e[type=minecraft:mannequin]");
			cmd("gamemode survival @a");
			cmd("tp @a " + (x + 0.5) + " " + y + " " + (z + 0.5) + " 180 10");
			waitTicks(5);
		} finally {
			this.context.runOnClient(mc -> {
				mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
				if (mc.gui.hud.isHidden()) {
					mc.gui.hud.toggle();
				}
			});
		}

		// On death it falls with everything else, contents and all.
		this.server.runOnServer(s -> {
			ItemStack pack = new ItemStack(ModItems.GOLD_BACKPACK);
			pack.set(net.minecraft.core.component.DataComponents.CONTAINER, net.minecraft.world.item.component.ItemContainerContents.fromItems(
				List.of(new ItemStack(Items.IRON_INGOT, 5))));
			io.github.trapnouz.deadwake.backpack.Backpacks.setWorn(player(s), pack);
			player(s).getInventory().clearContent();
		});
		cmd("kill @a");
		this.context.waitFor(mc -> mc.gui.screen() instanceof DeathScreen, 200);
		waitTicks(10);
		long[] dropped = onServer(s -> {
			ServerPlayer p = player(s);
			long count = 0;
			long contents = 0;
			for (ItemEntity item : p.level().getEntitiesOfClass(ItemEntity.class, new net.minecraft.world.phys.AABB(top).inflate(12))) {
				if (item.getItem().is(ModItems.GOLD_BACKPACK)) {
					count++;
					contents = io.github.trapnouz.deadwake.backpack.Backpacks.used(item.getItem());
				}
			}
			return new long[] {count, contents};
		});
		this.context.waitTicks(30);
		this.context.clickScreenButton("deathScreen.respawn");
		this.context.waitFor(mc -> mc.gui.screen() == null && mc.player != null && mc.player.isAlive(), 600);
		boolean bare = onServer(s -> io.github.trapnouz.deadwake.backpack.Backpacks.worn(player(s)).isEmpty());
		LOG.info("backpack on death: {} dropped with {} stacks inside; worn after respawn: {}", dropped[0], dropped[1], !bare);
		check(dropped[0] == 1 && dropped[1] == 1, "the worn backpack drops on death with its contents");
		check(bare, "you respawn without it");
	}

	/** Puts an item in the selected hotbar slot and right-clicks once. */
	private void useItemOnce(Item item) {
		this.server.runOnServer(s -> {
			ServerPlayer p = player(s);
			p.getInventory().setSelectedSlot(0);
			p.getInventory().setItem(0, new ItemStack(item));
		});
		waitTicks(5);
		this.context.runOnClient(mc -> mc.player.getInventory().setSelectedSlot(0));
		waitTicks(2);
		this.context.getInput().pressKey(options -> options.keyUse);
		waitTicks(5);
	}

	private void testGradualSpawning() {
		DeadwakeConfig config = DeadwakeConfig.get();
		String oldMode = config.spawnMode;
		config.spawnMode = "gradual";
		try {
			// The ramp: a quiet first hour, then a third of full strength at once, full by the third morning.
			double start = io.github.trapnouz.deadwake.spawn.ZombieSpawner.ramp(0);
			double half = io.github.trapnouz.deadwake.spawn.ZombieSpawner.ramp(1000);
			double full = io.github.trapnouz.deadwake.spawn.ZombieSpawner.ramp(48000);
			double firstEvening = io.github.trapnouz.deadwake.spawn.ZombieSpawner.perHour(13000);
			double day4Noon = io.github.trapnouz.deadwake.spawn.ZombieSpawner.perHour(3 * 24000 + 6000);
			double day4Night = io.github.trapnouz.deadwake.spawn.ZombieSpawner.perHour(3 * 24000 + 18000);
			LOG.info("gradual: ramp {} / {} / {}; arrivals per hour: first evening {}, day 4 noon {}, day 4 night {}", start, half, full,
				firstEvening, day4Noon, day4Night);
			check(start == 0.0 && Math.abs(half - config.gradualStartShare) < 1.0E-6 && full == 1.0,
				"a quiet first hour, then the dead come at a third of full strength, full by the third morning");
			check(io.github.trapnouz.deadwake.spawn.ZombieSpawner.perHour(0) == 0.0 && firstEvening > 2.0 && firstEvening < 6.0,
				"none in the first hour, a few an hour by the first evening");
			check(day4Night > day4Noon * 1.5 && day4Noon >= config.gradualPerHour, "at full strength more arrive at night than by day");

			// Live: on the first morning nobody comes; on day 4 at night they arrive around you, out of the way.
			BlockPos top = stage(-260, -260, 12);
			cmd("kill @e[type=!player,distance=..120]");
			// Creative, so the ones that arrive don't come straight for the player (where they appear is what's checked).
			cmd("gamemode creative @a");
			cmd("gamerule spawn_mobs true");
			cmd("time set 500");
			waitTicks(400);
			int morning = onServer(s -> io.github.trapnouz.deadwake.spawn.ZombieSpawner.countZombies(s.overworld(), player(s).position(), 64));
			cmd("time set " + (3 * 24000 + 18000));
			waitTicks(400);
			double[] night = onServer(s -> {
				ServerPlayer p = player(s);
				List<Zombie> near = p.level().getEntitiesOfClass(Zombie.class, p.getBoundingBox().inflate(72),
					io.github.trapnouz.deadwake.zombie.ZombieTweaks::isAffected);
				double closest = near.stream().mapToDouble(z -> Math.sqrt(z.distanceToSqr(p))).min().orElse(0);
				return new double[] {near.size(), closest, io.github.trapnouz.deadwake.spawn.ZombieSpawner.limitFor(p)};
			});
			LOG.info("gradual live: first quiet hour {} near you; day 4 night {} arrived in 20 s (closest {} blocks, limit {})", morning, night[0], night[1], night[2]);
			check(morning == 0, "nobody comes in the first quiet hour");
			check(night[0] >= 2 && night[0] <= night[2], "on day 4 at night they arrive, up to the limit (got " + night[0] + ")");
			check(night[1] >= config.minSpawnDistance - 6, "they arrive out of the way, not on top of you");
			cmd("kill @e[type=!player,distance=..160]");

			// Dusk on day 1: a horde roams somewhere 60 to 110 blocks off (once per world). It comes to survival players.
			cmd("gamemode survival @a");
			this.server.runOnServer(s -> s.overworld().removeAttached(io.github.trapnouz.deadwake.spawn.WanderingHordes.FIRST_NIGHT_DONE));
			cmd("time set 13000");
			waitTicks(40);
			double[] horde = onServer(s -> {
				ServerPlayer p = player(s);
				List<Zombie> members = p.level().getEntitiesOfClass(Zombie.class, p.getBoundingBox().inflate(160),
					z -> z.getAttached(io.github.trapnouz.deadwake.spawn.WanderingHordes.HORDE) != null);
				double mx = members.stream().mapToDouble(Zombie::getX).average().orElse(p.getX());
				double mz = members.stream().mapToDouble(Zombie::getZ).average().orElse(p.getZ());
				return new double[] {members.size(), Math.hypot(mx - p.getX(), mz - p.getZ()),
					Boolean.TRUE.equals(s.overworld().getAttached(io.github.trapnouz.deadwake.spawn.WanderingHordes.FIRST_NIGHT_DONE)) ? 1 : 0};
			});
			LOG.info("first night: a horde of {} roaming {} blocks off (done {})", horde[0], horde[1], horde[2]);
			check(horde[0] >= config.firstNightHordeMin && horde[0] <= config.firstNightHordeMax, "a horde of 6 to 9 appears at dusk on day 1");
			check(horde[1] >= 45 && horde[1] <= 125 && horde[2] == 1, "it roams 60 to 110 blocks off, and only once");

			// Realistic: only the dead that could exist.
			config.realistic = true;
			cmd("time set " + (9 * 24000 + 18000));
			waitTicks(5);
			int[] kinds = onServer(s -> {
				var random = net.minecraft.util.RandomSource.create(7);
				int[] counts = new int[io.github.trapnouz.deadwake.zombie.variant.ZombieKind.values().length];
				for (int i = 0; i < 20000; i++) {
					counts[io.github.trapnouz.deadwake.spawn.ZombieSpawner.pickKind(s.overworld(), random, false).ordinal()]++;
				}
				return counts;
			});
			config.realistic = false;
			LOG.info("realistic, day 10 night: {}", java.util.Arrays.toString(kinds));
			check(kinds[io.github.trapnouz.deadwake.zombie.variant.ZombieKind.SBURG.ordinal()] == 0
				&& kinds[io.github.trapnouz.deadwake.zombie.variant.ZombieKind.ROTCAP.ordinal()] == 0
				&& kinds[io.github.trapnouz.deadwake.zombie.variant.ZombieKind.RUNNER.ordinal()] > 0,
				"realistic: no sburgs or rotcaps, but runners and walkers");
		} finally {
			config.realistic = false;
			cmd("gamemode survival @a");
			cmd("gamerule spawn_mobs false");
			cmd("time set 1000");
			cmd("kill @e[type=!player,distance=..160]");
			config.spawnMode = oldMode;
		}
	}

	private void testBunker() {
		BlockPos spawn = onServer(s -> s.overworld().getRespawnData().pos());
		setPlayerPos(spawn.getX() + 300.5, 120, spawn.getZ() + 300.5);
		cmd("gamemode creative @a");
		waitTicks(20);
		io.github.trapnouz.deadwake.bunker.Bunker.Site site = onServer(s -> io.github.trapnouz.deadwake.bunker.Bunker.build(s.overworld(), spawn.offset(300, 0, 300)));
		check(site != null, "a bunker should be built on dry ground");
		try {
			int[] found = onServer(s -> {
				ServerLevel level = s.overworld();
				BlockPos c = site.center();
				int glass = 0;
				int beds = 0;
				for (BlockPos pos : BlockPos.betweenClosed(c.offset(-4, 0, -4), c.offset(4, 2, 4))) {
					var state = level.getBlockState(pos);
					glass += state.is(io.github.trapnouz.deadwake.bunker.Bunker.SHATTERED_GLASS) ? 1 : 0;
					beds += state.getBlock() instanceof net.minecraft.world.level.block.BedBlock ? 1 : 0;
				}
				boolean door = level.getBlockState(site.hatch()).getBlock() instanceof net.minecraft.world.level.block.TrapDoorBlock;
				boolean ladder = level.getBlockState(c.offset(3, 0, -4)).is(net.minecraft.world.level.block.Blocks.LADDER)
					&& level.getBlockState(site.hatch().below()).is(net.minecraft.world.level.block.Blocks.LADDER);
				boolean chest = level.getBlockEntity(c.offset(4, 0, 3)) instanceof net.minecraft.world.level.block.entity.ChestBlockEntity;
				boolean safe = io.github.trapnouz.deadwake.spawn.ZombieSpawner.inSafeZone(level, c.getX() + 20, c.getZ() - 20);
				boolean farOk = !io.github.trapnouz.deadwake.spawn.ZombieSpawner.inSafeZone(level, c.getX() + 120, c.getZ());
				boolean wall = io.github.trapnouz.deadwake.bunker.Bunker.isProtected(level, c.offset(5, 1, 0));
				return new int[] {glass, beds, door ? 1 : 0, ladder ? 1 : 0, chest ? 1 : 0, safe ? 1 : 0, farOk ? 1 : 0, wall ? 1 : 0,
					c.getY(), site.hatch().getY()};
			});
			LOG.info("bunker at {} (hatch {}): {} patches of glass, {} bed blocks, door {}, ladder {}, chest {}, safe zone {}, far away not {}, walls protected {}",
				site.center(), site.hatch(), found[0], found[1], found[2], found[3], found[4], found[5], found[6], found[7]);
			check(found[0] >= 3, "shattered glass lies on the bunker floor");
			check(found[1] == 4 && found[2] == 1 && found[3] == 1 && found[4] == 1, "two bunks, a trapdoor hatch, a ladder all the way up and a supply chest");
			check(found[5] == 1 && found[6] == 1, "no zombie appears within the safe radius, but they do further out");
			check(found[7] == 1, "a breacher can't break the bunker's walls");
			check(found[9] - found[8] >= 5, "the hatch is above the room, the ladder between");

			// A player is put inside; anything hostile that gets in is put back out.
			cmd("gamemode survival @a");
			this.server.runOnServer(s -> io.github.trapnouz.deadwake.bunker.Bunker.putInside(player(s), site));
			this.context.runOnClient(mc -> { if (!mc.gui.hud.isHidden()) mc.gui.hud.toggle(); });
			waitTicks(30);
			this.context.takeScreenshot("bunker_inside");
			int intruder = spawnFrozen(EntityTypes.ZOMBIE, site.center().getX() + 2.5, site.center().getY(), site.center().getZ() + 2.5, 0.0F);
			waitTicks(40);
			boolean[] after = onServer(s -> {
				ServerPlayer p = player(s);
				var z = p.level().getEntity(intruder);
				return new boolean[] {io.github.trapnouz.deadwake.bunker.Bunker.isInside(s.overworld(), p.getX(), p.getY(), p.getZ()),
					z != null && io.github.trapnouz.deadwake.bunker.Bunker.isInside(s.overworld(), z.getX(), z.getY(), z.getZ())};
			});
			LOG.info("bunker: player inside {}, zombie still inside {}", after[0], after[1]);
			check(after[0], "the player is put in the bunker");
			check(!after[1], "a zombie that gets in is put back outside");

			// The way out: the trapdoor opens by hand, and open over the ladder it climbs like one, up onto the
			// collar standing a block above the levelled ground. A wall with a gate keeps the dead out of the yard.
			BlockPos h = site.hatch();
			boolean[] hatch = onServer(s -> {
				ServerLevel level = s.overworld();
				ServerPlayer p = player(s);
				var trapdoor = level.getBlockState(h);
				trapdoor.useWithoutItem(level, p, new net.minecraft.world.phys.BlockHitResult(net.minecraft.world.phys.Vec3.atCenterOf(h),
					net.minecraft.core.Direction.DOWN, h, false));
				boolean open = level.getBlockState(h).getValue(net.minecraft.world.level.block.TrapDoorBlock.OPEN);
				p.teleportTo(h.getX() + 0.5, h.getY() + 0.1, h.getZ() + 0.5);
				boolean climbable = p.onClimbable();
				boolean collar = level.getBlockState(h.east()).isSolid() && level.getBlockState(h.east().above()).isAir()
					&& level.getBlockState(h.east(2)).isAir() && level.getBlockState(h.east(2).below()).isSolid();
				boolean walls = level.getBlockState(h.east(3)).getBlock() instanceof net.minecraft.world.level.block.WallBlock
					&& level.getBlockState(h.west(3).north(2)).getBlock() instanceof net.minecraft.world.level.block.WallBlock
					&& level.getBlockState(h.south(3)).getBlock() instanceof net.minecraft.world.level.block.FenceGateBlock;
				return new boolean[] {open, climbable, collar, walls};
			});
			LOG.info("bunker hatch: trapdoor opens {}, climbs like a ladder {}, collar above levelled ground {}, wall and gate {}",
				hatch[0], hatch[1], hatch[2], hatch[3]);
			check(hatch[0], "the trapdoor opens by hand");
			check(hatch[1], "the open trapdoor over the ladder climbs like a ladder");
			check(hatch[2], "the hatch stands a block above levelled, clear ground");
			check(hatch[3], "a wall with a gate rings the hatch");
			// Walking out of the gate, the ground never drops or rises more than a block at a time.
			int[] walk = onServer(s -> {
				ServerLevel level = s.overworld();
				int worst = 0;
				int previous = h.getY();
				for (int i = 4; i <= 14; i++) {
					int surface = level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, h.getX(), h.getZ() + i);
					worst = Math.max(worst, Math.abs(surface - previous));
					previous = surface;
				}
				return new int[] {worst, h.getY() - previous};
			});
			LOG.info("bunker yard stands {} above the land in front; the biggest step on the way out is {}", walk[1], walk[0]);
			check(walk[0] <= 1, "you can walk out of the gate and back: no step bigger than a block");
			int yardZombie = spawnFrozen(EntityTypes.ZOMBIE, h.getX() + 2.5, h.getY(), h.getZ() + 1.5, 0.0F);
			waitTicks(40);
			boolean outOfYard = onServer(s -> {
				var z = s.overworld().getEntity(yardZombie);
				return z == null || !site.yard().contains(z.position());
			});
			check(outOfYard, "a zombie in the yard is put outside the wall");
			cmd("kill @e[type=zombie]");
			// Looking up the ladder at the open hatch.
			cmd("tp @a " + (h.getX() + 0.5) + " " + (h.getY() - 3.0) + " " + (h.getZ() + 0.6) + " 0 -80");
			waitTicks(10);
			this.context.takeScreenshot("bunker_entrance");

			// Bunkers from before 4.8 get a working button beside their door.
			BlockPos old = h.offset(12, 0, 12);
			boolean repaired = onServer(s -> {
				ServerLevel level = s.overworld();
				var lower = net.minecraft.world.level.block.Blocks.IRON_DOOR.defaultBlockState()
					.setValue(net.minecraft.world.level.block.DoorBlock.FACING, net.minecraft.core.Direction.NORTH);
				level.setBlock(old.south().below(), net.minecraft.world.level.block.Blocks.STONE_BRICKS.defaultBlockState(), 3);
				level.setBlock(old.above().west(), net.minecraft.world.level.block.Blocks.STONE_BRICKS.defaultBlockState(), 3);
				level.setBlock(old.above(), net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 3);
				level.setBlock(old.south(), lower, 18);
				level.setBlock(old.south().above(), lower.setValue(net.minecraft.world.level.block.DoorBlock.HALF,
					net.minecraft.world.level.block.state.properties.DoubleBlockHalf.UPPER), 18);
				io.github.trapnouz.deadwake.bunker.Bunker.repairOldEntrance(level, new io.github.trapnouz.deadwake.bunker.Bunker.Site(site.center(), old));
				return level.getBlockState(old.above()).getBlock() instanceof net.minecraft.world.level.block.ButtonBlock;
			});
			boolean oldOpens = repaired && pressAndOpens(old.above(), old.south());
			LOG.info("old bunker door repaired {}, opens {}", repaired, oldOpens);
			check(repaired && oldOpens, "an old bunker's door gets a button inside that opens it");

			// The hatch and its walled yard from outside.
			cmd("gamemode spectator @a");
			cmd("tp @a " + (h.getX() - 4.5) + " " + (h.getY() + 3.4) + " " + (h.getZ() + 10.5) + " facing " + (h.getX() + 0.5) + " " + (h.getY() + 0.2) + " " + (h.getZ() + 0.5));
			waitTicks(20);
			this.context.takeScreenshot("bunker_hatch");
		} finally {
			this.context.runOnClient(mc -> { if (mc.gui.hud.isHidden()) mc.gui.hud.toggle(); });
			this.server.runOnServer(s -> s.overworld().removeAttached(io.github.trapnouz.deadwake.bunker.Bunker.SITE));
			cmd("gamemode survival @a");
			cmd("kill @e[type=zombie]");
		}
	}

	/** Presses a button the way a player's click does, and says whether the door is open a few ticks later. */
	private boolean pressAndOpens(BlockPos button, BlockPos door) {
		this.server.runOnServer(s -> {
			ServerLevel level = s.overworld();
			var state = level.getBlockState(button);
			state.useWithoutItem(level, player(s), new net.minecraft.world.phys.BlockHitResult(net.minecraft.world.phys.Vec3.atCenterOf(button),
				net.minecraft.core.Direction.UP, button, false));
		});
		waitTicks(4);
		return onServer(s -> {
			var state = s.overworld().getBlockState(door);
			return state.getBlock() instanceof net.minecraft.world.level.block.DoorBlock && state.getValue(net.minecraft.world.level.block.DoorBlock.OPEN);
		});
	}

	/** A gun kill: a bullet-like projectile (not an arrow) from 30 blocks away still leaves a ragdoll. */
	private void testRagdollFromAfar() {
		BlockPos top = stage(-90, 60, 20);
		int x = top.getX();
		int y = top.getY();
		int z = top.getZ();
		setPlayerPos(x + 0.5, y, z + 15.5);
		int id = spawnFrozen(EntityTypes.ZOMBIE, x + 0.5, y, z - 14.5, 0.0F);
		this.server.runOnServer(s -> {
			ServerPlayer p = player(s);
			Zombie zombie = (Zombie) p.level().getEntity(id);
			p.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, zombie.position().add(0, 1.0, 0));
		});
		waitTicks(10);
		this.server.runOnServer(s -> {
			ServerPlayer p = player(s);
			Zombie zombie = (Zombie) p.level().getEntity(id);
			var bullet = new net.minecraft.world.entity.projectile.throwableitemprojectile.Snowball(p.level(), p, new ItemStack(Items.SNOWBALL));
			net.minecraft.world.phys.Vec3 at = zombie.position().add(0, zombie.getBbHeight() * 0.85, 0.3);
			bullet.setPos(at.x, at.y, at.z);
			bullet.setDeltaMovement(0, 0, -6.0);
			zombie.setInvulnerableTime(0);
			zombie.hurtServer(p.level(), p.level().damageSources().thrown(bullet, p), 500.0F);
		});
		waitTicks(25);
		boolean made = this.context.computeOnClient(mc -> io.github.trapnouz.deadwake.client.ragdoll.Ragdolls.get(id) != null);
		LOG.info("ragdoll from a shot 30 blocks away: {}", made);
		check(made, "a zombie shot from 30 blocks away should go down as a ragdoll");
	}

	private void testRagdollLedge() {
		cmd("gamemode survival @a");
		BlockPos spawn = onServer(s -> s.overworld().getRespawnData().pos());
		setPlayerPos(spawn.getX() + 0.5, 120, spawn.getZ() - 39.5);
		waitTicks(20);
		BlockPos top = onServer(s -> s.overworld().getHeightmapPos(
			net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, spawn.offset(0, 0, -40)));
		int x = top.getX();
		int y = top.getY();
		int z = top.getZ();
		cmd("fill " + (x - 6) + " " + (y - 1) + " " + (z - 9) + " " + (x + 6) + " " + (y - 1) + " " + (z + 6) + " stone");
		cmd("fill " + (x - 6) + " " + y + " " + (z - 9) + " " + (x + 6) + " " + (y + 5) + " " + (z + 6) + " air");
		// A ledge two blocks high on the north side; its edge runs along z.
		cmd("fill " + (x - 6) + " " + y + " " + (z - 9) + " " + (x + 6) + " " + (y + 1) + " " + (z - 1) + " stone");
		setPlayerPos(x + 0.5, y + 2, z - 4.5);
		this.context.runOnClient(mc -> { if (!mc.gui.hud.isHidden()) mc.gui.hud.toggle(); });
		// A zombie at the edge, facing the player to the north; a hard blow from the north throws it off.
		int id = onServer(s -> {
			ServerPlayer p = player(s);
			Zombie zombie = EntityTypes.ZOMBIE.spawn(p.level(), BlockPos.containing(x + 0.5, y + 2, z - 0.7), EntitySpawnReason.COMMAND);
			zombie.setBaby(false);
			zombie.setNoAi(true);
			zombie.setPersistenceRequired();
			zombie.snapTo(x + 0.5, y + 2, z - 0.45, 180.0F, 0.0F);
			zombie.setYHeadRot(180.0F);
			zombie.yBodyRot = 180.0F;
			return zombie.getId();
		});
		waitTicks(5);
		this.server.runOnServer(s -> {
			ServerPlayer p = player(s);
			Zombie zombie = (Zombie) p.level().getEntity(id);
			zombie.setHealth(0.1F);
			p.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, zombie.position().add(0, zombie.getBbHeight() * 0.55, 0));
			zombie.setInvulnerableTime(0);
			p.attack(zombie);
		});
		waitTicks(1);
		cmd("gamemode spectator @a");
		cmd("tp @a " + (x + 5.5) + " " + (y + 2.6) + " " + (z + 0.5) + " facing " + (x + 0.5) + " " + (y + 1.0) + " " + (z + 0.2));
		waitTicks(5);
		this.context.takeScreenshot("ragdoll_falling");
		waitTicks(10);
		this.context.takeScreenshot("ragdoll_tumbling");
		waitTicks(30);
		this.context.takeScreenshot("ragdoll_landed");
		double[] body = this.context.computeOnClient(mc -> {
			var ragdoll = io.github.trapnouz.deadwake.client.ragdoll.Ragdolls.get(id);
			if (ragdoll == null) {
				return new double[0];
			}
			double[] range = ragdoll.heightRange();
			return new double[] {range[0], range[1], ragdoll.torso().y, ragdoll.torso().z, ragdoll.worstStretch(), ragdoll.settled() ? 1 : 0};
		});
		check(body.length > 0, "the zombie killed on the ledge should go down as a ragdoll");
		LOG.info("ragdoll off a ledge: from y {} to {} (ledge top {}, floor {}), torso at y {} z {} (edge z {}), stretch {}, settled {}",
			body[0], body[1], y + 2, y, body[2], body[3], z - 1 + 1, body[4], body[5]);
		check(body[0] < y + 0.3, "the body should go over the edge and reach the floor below, lowest point " + (body[0] - y) + " above it");
		check(body[0] > y - 0.05, "the body shouldn't sink into the floor");
		check(body[3] > z, "its torso should end up past the edge");
		check(body[4] < 0.06, "the ragdoll should hold together, stretched " + body[4]);
		this.context.runOnClient(mc -> { if (mc.gui.hud.isHidden()) mc.gui.hud.toggle(); });
		cmd("gamemode survival @a");
		cmd("kill @e[type=zombie]");
	}

	private void testDeathPhysics() {
		cmd("gamemode survival @a");
		BlockPos spawn = onServer(s -> s.overworld().getRespawnData().pos());
		setPlayerPos(spawn.getX() - 19.5, 120, spawn.getZ() + 0.5);
		waitTicks(20);
		BlockPos top = onServer(s -> s.overworld().getHeightmapPos(
			net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, spawn.offset(-20, 0, 0)));
		cmd("fill " + (top.getX() - 6) + " " + (top.getY() - 1) + " " + (top.getZ() - 8) + " " + (top.getX() + 6) + " "
			+ (top.getY() - 1) + " " + (top.getZ() + 4) + " stone");
		cmd("fill " + (top.getX() - 6) + " " + top.getY() + " " + (top.getZ() - 8) + " " + (top.getX() + 6) + " "
			+ (top.getY() + 4) + " " + (top.getZ() + 4) + " air");
		setPlayerPos(top.getX() + 0.5, top.getY(), top.getZ() + 0.5);
		this.context.runOnClient(mc -> { if (!mc.gui.hud.isHidden()) mc.gui.hud.toggle(); });

		// Sword blow to the head from the south; the camera then watches from the east side.
		int id = frozenZombieInFront();
		this.server.runOnServer(s -> player(s).setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_SWORD)));
		waitTicks(15);
		this.server.runOnServer(s -> {
			ServerPlayer p = player(s);
			Zombie z = (Zombie) p.level().getEntity(id);
			z.setHealth(0.1F);
			p.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, z.position().add(0, z.getBbHeight() * 0.9, 0));
			p.attack(z);
		});
		cmd("gamemode spectator @a");
		double[] zp = onServer(s -> {
			var z = player(s).level().getEntity(id);
			return new double[] {z.getX(), z.getY(), z.getZ()};
		});
		cmd("tp @a " + (zp[0] + 4.5) + " " + (zp[1] + 1.2) + " " + (zp[2] - 1.0) + " facing " + zp[0] + " " + (zp[1] + 0.4) + " " + (zp[2] - 1.0));
		waitTicks(5);
		this.context.takeScreenshot("death_falling");
		waitTicks(9);
		this.context.takeScreenshot("death_landed");

		int[] parts = onServer(s -> {
			ServerPlayer p = player(s);
			var e = p.level().getEntity(id);
			List<io.github.trapnouz.deadwake.zombie.BodyPartEntity> heads = p.level().getEntitiesOfClass(
				io.github.trapnouz.deadwake.zombie.BodyPartEntity.class, p.getBoundingBox().inflate(16),
				b -> b.part() == io.github.trapnouz.deadwake.zombie.BodyPartEntity.HEAD);
			return new int[] {e != null && !e.isRemoved() ? ((Zombie) e).deathTime : -1, heads.size()};
		});
		check(parts[1] == 1, "decapitation should throw exactly one head, found " + parts[1]);
		boolean fell = onServer(s -> player(s).level().getEntity(id).getAttached(io.github.trapnouz.deadwake.zombie.ZombieInjuries.DEATH_FALL) != null);
		check(fell, "the fall direction should be recorded");

		waitTicks(40);
		this.context.takeScreenshot("death_corpse");
		this.server.runOnServer(s -> player(s).setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, ItemStack.EMPTY));
		// The body went down as a ragdoll: lying flat on the ground, thrown away from the blow (north), in one piece.
		double[] body = this.context.computeOnClient(mc -> {
			var ragdoll = io.github.trapnouz.deadwake.client.ragdoll.Ragdolls.get(id);
			if (ragdoll == null) {
				return new double[0];
			}
			double[] range = ragdoll.heightRange();
			return new double[] {range[0], range[1], ragdoll.torso().z, ragdoll.worstStretch()};
		});
		check(body.length > 0, "the dead zombie should go down as a ragdoll");
		LOG.info("ragdoll on flat ground: from y {} to {} (ground {}), torso z {} (stood at {}), worst stretch {}", body[0], body[1], zp[1], body[2], zp[2], body[3]);
		check(body[1] - zp[1] < 0.8, "the ragdoll should end up lying down, top " + (body[1] - zp[1]) + " above the ground");
		check(body[0] > zp[1] - 0.05, "the ragdoll shouldn't sink into the ground");
		check(body[2] < zp[2] - 0.2, "the body should fall away from the blow");
		check(body[3] < 0.06, "the ragdoll should hold together, stretched " + body[3]);
		int deathTime = onServer(s -> {
			var e = player(s).level().getEntity(id);
			return e instanceof Zombie z && !z.isRemoved() ? z.deathTime : -1;
		});
		check(deathTime > 20, "the corpse should still lie there after vanilla's 20 ticks, deathTime=" + deathTime);
		double[] head = onServer(s -> {
			ServerPlayer p = player(s);
			var b = p.level().getEntitiesOfClass(io.github.trapnouz.deadwake.zombie.BodyPartEntity.class, p.getBoundingBox().inflate(16)).getFirst();
			return new double[] {b.onGround() ? 1 : 0, b.getDeltaMovement().length(), Math.sqrt(b.distanceToSqr(zp[0], zp[1], zp[2]))};
		});
		LOG.info("head landed={} speed={} distance from body={}", head[0], head[1], head[2]);
		check(head[0] == 1 && head[1] < 0.05, "the head should come to rest on the ground");
		check(head[2] > 0.5, "the head should have flown away from the body, only " + head[2]);
		waitTicks(40);
		boolean gone = onServer(s -> player(s).level().getEntity(id) == null);
		check(gone, "the corpse should disappear after " + io.github.trapnouz.deadwake.zombie.ZombieInjuries.CORPSE_TICKS + " ticks");

		// A severed arm also flies off and lands.
		cmd("gamemode survival @a");
		setPlayerPos(top.getX() + 0.5, top.getY(), top.getZ() + 0.5);
		this.server.runOnServer(s -> {
			for (var b : player(s).level().getEntitiesOfClass(io.github.trapnouz.deadwake.zombie.BodyPartEntity.class,
				player(s).getBoundingBox().inflate(32))) {
				b.discard();
			}
		});
		int armZombie = frozenZombieInFront();
		this.server.runOnServer(s -> {
			ServerPlayer p = player(s);
			Zombie z = (Zombie) p.level().getEntity(armZombie);
			io.github.trapnouz.deadwake.zombie.ZombieInjuries.severArm(p.level(), z, true, z.position().add(0, 1.2, 0));
		});
		waitTicks(60);
		boolean[] arm = onServer(s -> {
			ServerPlayer p = player(s);
			var list = p.level().getEntitiesOfClass(io.github.trapnouz.deadwake.zombie.BodyPartEntity.class, p.getBoundingBox().inflate(16));
			return new boolean[] {list.size() == 1 && list.getFirst().part() == io.github.trapnouz.deadwake.zombie.BodyPartEntity.LEFT_ARM,
				!list.isEmpty() && list.getFirst().onGround()};
		});
		check(arm[0], "cutting off the left arm should throw one left arm");
		check(arm[1], "the arm should land on the ground");
		this.context.runOnClient(mc -> { if (mc.gui.hud.isHidden()) mc.gui.hud.toggle(); });
	}

	private void testHudAndBars() {
		cmd("gamemode survival @a");
		// A scratch shows as an effect with a real timer, and disinfectant cleans it.
		this.server.runOnServer(s -> {
			ServerPlayer p = player(s);
			InfectionManager.set(p, InfectionManager.get(p).withWound(InfectionData.SCRATCH, DeadwakeConfig.get().woundOpenTicks));
			InfectionManager.syncIndicators(p, InfectionManager.get(p));
		});
		waitTicks(5);
		int scratch = this.context.computeOnClient(mc -> {
			var e = mc.player.getEffect(ModEffects.SCRATCHED);
			return e == null ? -1 : e.getDuration();
		});
		check(scratch > DeadwakeConfig.get().woundOpenTicks - 100 && scratch <= DeadwakeConfig.get().woundOpenTicks,
			"a scratch should show with its timer, got " + scratch);
		useItem(ModItems.DISINFECTANT, 60);
		boolean cleaned = this.context.computeOnClient(mc -> !mc.player.hasEffect(ModEffects.SCRATCHED));
		check(cleaned, "disinfectant should clean the scratch");

		// Bleeding and a known infection have timers too.
		this.server.runOnServer(s -> {
			ServerPlayer p = player(s);
			InfectionManager.set(p, InfectionManager.get(p).withWound(InfectionData.LACERATION, DeadwakeConfig.get().woundOpenTicks));
			InfectionManager.forceBleed(p, 900);
			InfectionManager.forceInfect(p, DeadwakeConfig.get().infectionFeverStartTicks + 100);
		});
		waitTicks(5);
		int[] timers = this.context.computeOnClient(mc -> new int[] {
			mc.player.hasEffect(ModEffects.BLEEDING) ? mc.player.getEffect(ModEffects.BLEEDING).getDuration() : -1,
			mc.player.hasEffect(ModEffects.INFECTED) ? mc.player.getEffect(ModEffects.INFECTED).getDuration() : -1,
			mc.player.hasEffect(ModEffects.LACERATED) ? 1 : 0});
		int toSickness = DeadwakeConfig.get().infectionSicknessStartTicks - DeadwakeConfig.get().infectionFeverStartTicks - 100;
		check(timers[0] > 800 && timers[0] <= 900, "bleeding should count down from 45 s, got " + timers[0]);
		check(Math.abs(timers[1] - toSickness) < 60, "the Infected timer should count to the next stage (" + toSickness + "), got " + timers[1]);
		check(timers[2] == 1, "a laceration should show");
		waitTicks(10);
		this.context.takeScreenshot("hud_conditions");

		// Hovering the effect in the inventory explains it.
		this.context.runOnClient(mc -> mc.gui.setScreen(new net.minecraft.client.gui.screens.inventory.InventoryScreen(mc.player)));
		waitTicks(5);
		double[] hover = this.context.computeOnClient(mc -> {
			var screen = mc.gui.screen();
			double scale = mc.getWindow().getGuiScale();
			int left = (screen.width - 176) / 2;
			int top = (screen.height - 166) / 2;
			return new double[] {(left + 176 + 2 + 12) * scale, (top + 12) * scale, (left + 8 + 8) * scale, (top + 142 + 8) * scale};
		});
		this.context.getInput().setCursorPos(hover[0], hover[1]);
		waitTicks(5);
		this.context.takeScreenshot("hud_effect_tooltip");
		this.server.runOnServer(s -> player(s).getInventory().setItem(0, new ItemStack(ModItems.ANTIBIOTICS)));
		waitTicks(5);
		this.context.getInput().setCursorPos(hover[2], hover[3]);
		waitTicks(5);
		this.context.takeScreenshot("hud_item_tooltip");
		this.context.runOnClient(mc -> mc.gui.setScreen(null));

		// Item tooltips say what each medical item does.
		List<String> tips = this.context.computeOnClient(mc -> {
			List<String> out = new ArrayList<>();
			for (Item item : new Item[] {ModItems.BANDAGE, ModItems.DISINFECTANT, ModItems.ANTIBIOTICS, ModItems.ZOMBIE_CURE_SERUM}) {
				var lines = new ItemStack(item).getTooltipLines(Item.TooltipContext.of(mc.level), mc.player,
					net.minecraft.world.item.TooltipFlag.NORMAL);
				out.add(lines.size() > 1 ? lines.get(1).getString() : "");
			}
			return out;
		});
		LOG.info("medical tooltips: {}", tips);
		check(tips.equals(List.of("Stops bleeding", "Cleans an open wound", "Cures the infection up to the fever stage",
			"Cures the infection at any stage")), "medical items should explain themselves, got " + tips);

		// No baby zombies, whether spawned by the game, by command or loaded from a save.
		cmd("gamemode creative @a");
		BlockPos at = onServer(s -> player(s).blockPosition());
		cmd("summon zombie " + (at.getX() + 3) + " " + at.getY() + " " + at.getZ() + " {IsBaby:1b,NoAI:1b}");
		cmd("summon husk " + (at.getX() - 3) + " " + at.getY() + " " + at.getZ() + " {IsBaby:1b,NoAI:1b}");
		boolean anyBaby = onServer(s -> {
			ServerPlayer p = player(s);
			Zombie z = EntityTypes.ZOMBIE.spawn(p.level(), p.blockPosition().offset(0, 0, 4), EntitySpawnReason.COMMAND);
			z.setBaby(true);
			return p.level().getEntitiesOfClass(Zombie.class, p.getBoundingBox().inflate(10)).stream().anyMatch(Zombie::isBaby);
		});
		check(!anyBaby, "there should be no baby zombies");
		this.server.runOnServer(s -> {
			for (Zombie z : player(s).level().getEntitiesOfClass(Zombie.class, player(s).getBoundingBox().inflate(10))) {
				z.discard();
			}
		});

		// Health bars: a row of zombies at different health; the difficulty reaches the client.
		cmd("gamemode spectator @a");
		this.server.runOnServer(s -> {
			ServerPlayer p = player(s);
			InfectionManager.cure(p);
			InfectionManager.stopBleeding(p);
		});
		int[] ids = onServer(s -> {
			ServerPlayer p = player(s);
			int[] out = new int[3];
			float[] health = {1.0F, 0.55F, 0.2F};
			for (int i = 0; i < 3; i++) {
				Zombie z = EntityTypes.ZOMBIE.spawn(p.level(), p.blockPosition().offset(-2 + i * 2, 0, -4), EntitySpawnReason.COMMAND);
				z.setNoAi(true);
				z.setPersistenceRequired();
				z.snapTo(z.getX(), z.getY(), z.getZ(), 0.0F, 0.0F);
				z.setYHeadRot(0.0F);
				z.yBodyRot = 0.0F;
				z.setHealth(z.getMaxHealth() * health[i]);
				out[i] = z.getId();
			}
			EntityTypes.SKELETON.spawn(p.level(), p.blockPosition().offset(-5, 0, -8), EntitySpawnReason.COMMAND).setNoAi(true);
			EntityTypes.CREEPER.spawn(p.level(), p.blockPosition().offset(5, 0, -8), EntitySpawnReason.COMMAND).setNoAi(true);
			return out;
		});
		waitTicks(30);
		Integer threat = this.context.computeOnClient(mc -> mc.level.getEntity(ids[0]).getAttached(io.github.trapnouz.deadwake.zombie.CaveZombies.THREAT));
		check(threat != null && threat == 1, "a day-1 surface zombie should have danger 1 on the client, got " + threat);
		this.context.runOnClient(mc -> { if (!mc.gui.hud.isHidden()) mc.gui.hud.toggle(); });
		this.context.getInput().lookAt(onServer(s -> player(s).blockPosition().offset(0, 2, -5)));
		waitTicks(10);
		this.context.takeScreenshot("health_bars");
		this.context.runOnClient(mc -> { if (mc.gui.hud.isHidden()) mc.gui.hud.toggle(); });
		this.server.runOnServer(s -> {
			for (var e : player(s).level().getEntitiesOfClass(net.minecraft.world.entity.monster.Monster.class, player(s).getBoundingBox().inflate(20))) {
				e.discard();
			}
		});
	}


	private void testModMenu() throws Exception {
		check(net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("modmenu"), "Mod Menu should be loaded in the test client");
		// Mod Menu finds our config screen through its "modmenu" entrypoint, like any mod list using its API.
		Object factory = null;
		for (var container : net.fabricmc.loader.api.FabricLoader.getInstance().getEntrypointContainers("modmenu", Object.class)) {
			if (container.getProvider().getMetadata().getId().equals("deadwake")) {
				Object api = container.getEntrypoint();
				factory = api.getClass().getMethod("getModConfigScreenFactory").invoke(api);
			}
		}
		check(factory != null, "Deadwake should provide a Mod Menu config screen");
		Object screenFactory = factory;
		this.context.runOnClient(mc -> {
			try {
				var create = screenFactory.getClass().getMethod("create", net.minecraft.client.gui.screens.Screen.class);
				create.setAccessible(true);
				mc.gui.setScreen((net.minecraft.client.gui.screens.Screen) create.invoke(screenFactory, (Object) null));
			} catch (ReflectiveOperationException e) {
				throw new RuntimeException(e);
			}
		});
		waitTicks(10);
		boolean open = this.context.computeOnClient(mc -> mc.gui.screen() instanceof io.github.trapnouz.deadwake.client.DeadwakeConfigScreen);
		check(open, "the Deadwake settings screen should open");
		waitTicks(10);
		this.context.takeScreenshot("modmenu_settings");

		// Real mouse input: click a switch, drag a slider, then reset the slider with its arrow.
		DeadwakeConfig cfg = DeadwakeConfig.get();
		boolean babiesBefore = cfg.noBabyZombies;
		double headBefore = cfg.headDropChance;
		double scale = this.context.computeOnClient(mc -> mc.getWindow().getGuiScale());
		int[] toggle = this.context.computeOnClient(mc -> ((io.github.trapnouz.deadwake.client.DeadwakeConfigScreen) mc.gui.screen()).controlBounds("noBabyZombies"));
		check(toggle != null, "the No Baby Zombies switch should be on screen");
		this.context.getInput().setCursorPos((toggle[0] + 12) * scale, toggle[1] * scale);
		this.context.getInput().pressMouse(0);
		waitTicks(10);
		check(cfg.noBabyZombies != babiesBefore, "clicking the switch should flip the setting");
		this.context.getInput().pressMouse(0);
		waitTicks(10);
		check(cfg.noBabyZombies == babiesBefore, "clicking again should flip it back");

		this.context.runOnClient(mc -> ((io.github.trapnouz.deadwake.client.DeadwakeConfigScreen) mc.gui.screen()).scrollTo("headDropChance"));
		waitTicks(15);
		int[] slider = this.context.computeOnClient(mc -> ((io.github.trapnouz.deadwake.client.DeadwakeConfigScreen) mc.gui.screen()).controlBounds("headDropChance"));
		check(slider != null, "the Head Drop slider should be on screen");
		this.context.getInput().setCursorPos((slider[0] + 2) * scale, (slider[1] + 4) * scale);
		this.context.getInput().holdMouse(0);
		waitTicks(2);
		this.context.getInput().setCursorPos((slider[0] + (slider[2] - slider[0]) * 0.75) * scale, (slider[1] + 4) * scale);
		waitTicks(2);
		this.context.getInput().releaseMouse(0);
		waitTicks(15);
		LOG.info("head drop after drag: {}", cfg.headDropChance);
		check(Math.abs(cfg.headDropChance - 0.75) < 0.03, "dragging the slider to 3/4 should set about 75%, got " + cfg.headDropChance);
		this.context.takeScreenshot("modmenu_changed");
		// The reset arrow sits 16px left of the slider track.
		this.context.getInput().setCursorPos((slider[0] - 13) * scale, (slider[1] + 3) * scale);
		this.context.getInput().pressMouse(0);
		waitTicks(5);
		check(Math.abs(cfg.headDropChance - headBefore) < 1e-9, "the reset arrow should restore the default, got " + cfg.headDropChance);

		// Switching category and searching.
		this.context.runOnClient(mc -> ((io.github.trapnouz.deadwake.client.DeadwakeConfigScreen) mc.gui.screen()).selectCategory("caves"));
		waitTicks(15);
		this.context.takeScreenshot("modmenu_caves");
		this.context.getInput().pressKey(options -> options.keyChat); // harmless: no chat opens in a screen
		this.context.runOnClient(mc -> {
			var screen = (io.github.trapnouz.deadwake.client.DeadwakeConfigScreen) mc.gui.screen();
			screen.setFocused(screen.children().getFirst());
		});
		this.context.getInput().typeChars("door");
		waitTicks(15);
		this.context.takeScreenshot("modmenu_search");
		boolean stillOpen = this.context.computeOnClient(mc -> mc.gui.screen() instanceof io.github.trapnouz.deadwake.client.DeadwakeConfigScreen);
		check(stillOpen, "typing in search must not close the screen");

		// Changes are written to config/deadwake.json when the screen closes.
		double before = DeadwakeConfig.get().healthBarRange;
		this.context.runOnClient(mc -> {
			DeadwakeConfig.get().healthBarRange = 31.0;
			mc.gui.screen().onClose();
		});
		waitTicks(5);
		String saved = java.nio.file.Files.readString(DeadwakeConfig.path());
		DeadwakeConfig.get().healthBarRange = before;
		DeadwakeConfig.save();
		check(saved.contains("\"healthBarRange\": 31.0"), "closing the settings screen should save them");

		// Mod Menu's own list shows Deadwake with its icon and description.
		this.context.runOnClient(mc -> {
			try {
				var modsScreen = Class.forName("com.terraformersmc.modmenu.gui.ModsScreen").getConstructor(net.minecraft.client.gui.screens.Screen.class);
				mc.gui.setScreen((net.minecraft.client.gui.screens.Screen) modsScreen.newInstance((Object) null));
			} catch (ReflectiveOperationException e) {
				throw new RuntimeException(e);
			}
		});
		waitTicks(10);
		this.context.getInput().typeChars("deadwake");
		waitTicks(10);
		this.context.takeScreenshot("modmenu_list");
		this.context.runOnClient(mc -> mc.gui.setScreen(null));
	}


	/** Holds right-click on a medical item and takes screenshots at points through its animation. */
	private void animate(Item item, String name, int... shotTicks) {
		this.server.runOnServer(s -> {
			ServerPlayer p = player(s);
			p.getInventory().setSelectedSlot(0);
			p.getInventory().setItem(0, new ItemStack(item, 2));
		});
		waitTicks(5);
		this.context.runOnClient(mc -> mc.player.getInventory().setSelectedSlot(0));
		waitTicks(2);
		this.context.getInput().holdKey(options -> options.keyUse);
		int waited = 0;
		try {
			for (int t : shotTicks) {
				waitTicks(t - waited);
				waited = t;
				this.context.takeScreenshot("medical_" + name + "_" + t);
			}
		} finally {
			this.context.getInput().releaseKey(options -> options.keyUse);
		}
		waitTicks(10);
	}

	private void testMedicalAnimations() {
		cmd("gamemode survival @a");
		cmd("time set 6000");
		try {
			// Held but not in use: the 3D models.
			this.server.runOnServer(s -> player(s).getInventory().setItem(0, new ItemStack(ModItems.ZOMBIE_CURE_SERUM)));
			this.context.runOnClient(mc -> mc.player.getInventory().setSelectedSlot(0));
			waitTicks(10);
			this.context.takeScreenshot("medical_held_serum");

			animate(ModItems.ANTIBIOTICS, "antibiotics", 7, 12, 19, 24, 31, 41);
			animate(ModItems.DISINFECTANT, "disinfectant", 9, 18, 27, 36, 52);
			animate(ModItems.BANDAGE, "bandage", 10, 20, 32, 44, 56);
			animate(ModItems.ZOMBIE_CURE_SERUM, "serum", 9, 15, 19, 30, 40, 52, 60);

			// Third person, from the front.
			this.context.runOnClient(mc -> mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_FRONT));
			animate(ModItems.BANDAGE, "bandage_third_person", 30);
			animate(ModItems.ZOMBIE_CURE_SERUM, "serum_third_person", 45);
		} finally {
			this.context.runOnClient(mc -> {
				mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
			});
		}
		// The inventory keeps the flat icons.
		this.server.runOnServer(s -> {
			ServerPlayer p = player(s);
			p.getInventory().setItem(0, new ItemStack(ModItems.BANDAGE));
			p.getInventory().setItem(1, new ItemStack(ModItems.DISINFECTANT));
			p.getInventory().setItem(2, new ItemStack(ModItems.ANTIBIOTICS));
			p.getInventory().setItem(3, new ItemStack(ModItems.ZOMBIE_CURE_SERUM));
			p.getInventory().setItem(4, new ItemStack(ModItems.ZOMBIE_BLOOD));
		});
		waitTicks(10);
		this.context.takeScreenshot("medical_hotbar");
	}


	/**
	 * Uses one medical item all the way through, taking a screenshot every tick (frames for the
	 * sound demo video), and returns the Deadwake sounds the server played with their use tick.
	 */
	private List<SoundLog.Played> useAndRecord(Item item, String name) {
		this.server.runOnServer(s -> {
			ServerPlayer p = player(s);
			p.getInventory().setSelectedSlot(0);
			p.getInventory().setItem(0, new ItemStack(item));
		});
		waitTicks(10);
		this.context.runOnClient(mc -> mc.player.getInventory().setSelectedSlot(0));
		waitTicks(2);
		SoundLog.PLAYED.clear();
		this.context.getInput().holdKey(options -> options.keyUse);
		try {
			for (int frame = 0; frame < 120; frame++) {
				int useTicks = this.context.computeOnClient(mc -> mc.player.isUsingItem() ? mc.player.getTicksUsingItem() : -1);
				this.context.takeScreenshot("sound_" + name + "_" + String.format(java.util.Locale.ROOT, "%03d", frame));
				LOG.info("FRAME {} {} {}", name, frame, useTicks);
				if (useTicks < 0 && frame > 5) {
					break;
				}
				// One client tick per frame (not waitTicks, which also waits for the server and so
				// lets the client run on), giving a frame for every tick of the animation.
				this.context.waitTicks(1);
			}
		} finally {
			this.context.getInput().releaseKey(options -> options.keyUse);
		}
		waitTicks(5);
		// The silent placeholder stands in for vanilla's repeating eat/drink sound; skip it.
		List<SoundLog.Played> played = new ArrayList<>(SoundLog.PLAYED.stream().filter(p -> !p.id().endsWith(".silent")).toList());
		for (SoundLog.Played p : played) {
			LOG.info("SOUND {} {} {}", name, p.id(), p.useTicks());
		}
		return played;
	}

	/** Checks the sounds came in this order, each within a tick of its beat. */
	private static void checkCues(List<SoundLog.Played> played, String item, Object... cues) {
		check(played.size() == cues.length / 2, item + " should play " + cues.length / 2 + " sounds, played " + played);
		for (int i = 0; i < played.size(); i++) {
			String id = "deadwake:item.medical." + cues[i * 2];
			int tick = (Integer) cues[i * 2 + 1];
			SoundLog.Played p = played.get(i);
			check(p.id().equals(id) && Math.abs(p.useTicks() - tick) <= 1,
				item + " sound " + (i + 1) + " should be " + id + " at tick " + tick + ", was " + p);
		}
	}

	private void testMedicalSounds() {
		cmd("gamemode survival @a");
		cmd("time set 6000");
		checkCues(useAndRecord(ModItems.ANTIBIOTICS, "antibiotics"), "antibiotics",
			"disinfectant_uncap", 10, "antibiotics_rattle", 22, "antibiotics_swallow", 41);
		checkCues(useAndRecord(ModItems.DISINFECTANT, "disinfectant"), "disinfectant",
			"disinfectant_uncap", 10, "disinfectant_pour", 28);
		checkCues(useAndRecord(ModItems.BANDAGE, "bandage"), "bandage",
			"bandage_tear", 9, "bandage_wrap", 18, "bandage_wrap", 31, "bandage_wrap", 45, "bandage_tighten", 55);
		checkCues(useAndRecord(ModItems.ZOMBIE_CURE_SERUM, "serum"), "serum",
			"serum_withdraw", 11, "serum_flick", 18, "serum_flick", 22, "serum_inject", 34, "serum_withdraw", 57);
	}


	private void testSettingsFromModMenu() throws Exception {
		// Open Mod Menu's list first, then the settings from it, as a player does.
		this.context.runOnClient(mc -> {
			try {
				var modsScreen = Class.forName("com.terraformersmc.modmenu.gui.ModsScreen").getConstructor(net.minecraft.client.gui.screens.Screen.class);
				net.minecraft.client.gui.screens.Screen mods = (net.minecraft.client.gui.screens.Screen) modsScreen.newInstance((Object) null);
				mc.gui.setScreen(mods);
				mc.gui.setScreen(new io.github.trapnouz.deadwake.client.DeadwakeConfigScreen(mods));
			} catch (ReflectiveOperationException e) {
				throw new RuntimeException(e);
			}
		});
		this.context.waitTicks(20);
		// Frame rate on different screens, for comparison (each settles for 3 seconds).
		java.util.function.Supplier<Integer> fpsAfterSettling = () -> {
			this.context.waitTicks(60);
			return this.context.computeOnClient(mc -> mc.getFps());
		};
		net.minecraft.client.gui.screens.Screen ours = this.context.computeOnClient(mc -> mc.gui.screen());
		int fpsOurs = fpsAfterSettling.get();
		this.context.runOnClient(mc -> mc.gui.setScreen(new net.minecraft.client.gui.screens.options.OptionsScreen(null, mc.options)));
		int fpsVanilla = fpsAfterSettling.get();
		this.context.runOnClient(mc -> mc.gui.setScreen(null));
		int fpsNone = fpsAfterSettling.get();
		this.context.runOnClient(mc -> mc.gui.setScreen(ours));
		LOG.info("FPS: our settings {}, vanilla options {}, no screen {}", fpsOurs, fpsVanilla, fpsNone);
		this.context.waitTicks(20);
		int fpsBefore = this.context.computeOnClient(mc -> mc.getFps());
		double scale = this.context.computeOnClient(mc -> mc.getWindow().getGuiScale());
		int[] caves = this.context.computeOnClient(mc -> ((io.github.trapnouz.deadwake.client.DeadwakeConfigScreen) mc.gui.screen()).categoryCenter("caves"));
		LOG.info("settings screen: gui scale {}, fps {}, caves row at {},{}", scale, fpsBefore, caves[0], caves[1]);
		this.context.getInput().setCursorPos(caves[0] * scale, caves[1] * scale);
		this.context.getInput().pressMouse(0);
		this.context.waitTicks(15);
		String shown = this.context.computeOnClient(mc -> mc.gui.screen() instanceof io.github.trapnouz.deadwake.client.DeadwakeConfigScreen s
			? s.selectedCategoryId() : String.valueOf(mc.gui.screen()));
		LOG.info("after clicking Caves the screen shows: {}", shown);
		this.context.takeScreenshot("settings_caves_clicked");
		check("caves".equals(shown), "clicking Caves in the sidebar should open it, showing " + shown);

		// A switch on another page, by real click.
		int[] zombies = this.context.computeOnClient(mc -> ((io.github.trapnouz.deadwake.client.DeadwakeConfigScreen) mc.gui.screen()).categoryCenter("zombies"));
		this.context.getInput().setCursorPos(zombies[0] * scale, zombies[1] * scale);
		this.context.getInput().pressMouse(0);
		this.context.waitTicks(15);
		boolean before = DeadwakeConfig.get().zombieInjuries;
		int[] toggle = this.context.computeOnClient(mc -> ((io.github.trapnouz.deadwake.client.DeadwakeConfigScreen) mc.gui.screen()).controlBounds("zombieInjuries"));
		check(toggle != null, "the Dismemberment switch should be on screen");
		this.context.getInput().setCursorPos((toggle[0] + 12) * scale, toggle[1] * scale);
		this.context.getInput().pressMouse(0);
		this.context.waitTicks(10);
		boolean after = DeadwakeConfig.get().zombieInjuries;
		LOG.info("dismemberment switch {} -> {}", before, after);
		DeadwakeConfig.get().zombieInjuries = before;
		check(after != before, "clicking the switch should flip it");
		int fps = this.context.computeOnClient(mc -> mc.getFps());
		LOG.info("settings screen fps after clicking: {}", fps);

		// The same at other GUI scales.
		for (int guiScale : new int[] {1, 3}) {
			this.context.runOnClient(mc -> {
				mc.options.guiScale().set(guiScale);
				mc.resizeGui();
			});
			this.context.waitTicks(10);
			double sc = this.context.computeOnClient(mc -> mc.getWindow().getGuiScale());
			this.context.runOnClient(mc -> ((io.github.trapnouz.deadwake.client.DeadwakeConfigScreen) mc.gui.screen()).selectCategory("zombies"));
			this.context.waitTicks(5);
			int[] row = this.context.computeOnClient(mc -> ((io.github.trapnouz.deadwake.client.DeadwakeConfigScreen) mc.gui.screen()).categoryCenter("caves"));
			int[] size = this.context.computeOnClient(mc -> new int[] {mc.gui.screen().width, mc.gui.screen().height});
			this.context.getInput().setCursorPos(row[0] * sc, row[1] * sc);
			this.context.getInput().pressMouse(0);
			this.context.waitTicks(10);
			String now = this.context.computeOnClient(mc -> ((io.github.trapnouz.deadwake.client.DeadwakeConfigScreen) mc.gui.screen()).selectedCategoryId());
			LOG.info("gui scale {} (screen {}x{}): caves row at {},{} -> showing {}", sc, size[0], size[1], row[0], row[1], now);
			this.context.takeScreenshot("settings_scale_" + guiScale);
			check("caves".equals(now), "at gui scale " + guiScale + " clicking Caves should open it, showing " + now);
		}

		// Clicks that never arrive as events (OneConfig's mod list on macOS swallowed them): the screen
		// reads the button itself and must still switch pages and flip switches.
		this.context.runOnClient(mc -> {
			mc.options.guiScale().set(0);
			mc.resizeGui();
		});
		this.context.waitTicks(10);
		String page = this.context.computeOnClient(mc -> {
			var screen = (io.github.trapnouz.deadwake.client.DeadwakeConfigScreen) mc.gui.screen();
			screen.selectCategory("caves");
			int[] row = screen.categoryCenter("zombies");
			screen.clickWithoutEvents(row[0], row[1]);
			return screen.selectedCategoryId();
		});
		check("zombies".equals(page), "a click without events should open Zombies, showing " + page);
		this.context.waitTicks(15);
		boolean was = DeadwakeConfig.get().zombieInjuries;
		this.context.runOnClient(mc -> {
			var screen = (io.github.trapnouz.deadwake.client.DeadwakeConfigScreen) mc.gui.screen();
			int[] sw = screen.controlBounds("zombieInjuries");
			screen.clickWithoutEvents(sw[0] + 12, sw[1]);
		});
		boolean now = DeadwakeConfig.get().zombieInjuries;
		DeadwakeConfig.get().zombieInjuries = was;
		LOG.info("without click events: page {}, dismemberment switch {} -> {}", page, was, now);
		check(now != was, "a click without events should flip the switch");
		this.context.runOnClient(mc -> {
			mc.options.guiScale().set(0);
			mc.resizeGui();
			mc.gui.setScreen(null);
		});
	}


	private void testSettingsFromTitleScreen() {
		this.context.runOnClient(mc -> {
			try {
				var modsScreen = Class.forName("com.terraformersmc.modmenu.gui.ModsScreen").getConstructor(net.minecraft.client.gui.screens.Screen.class);
				net.minecraft.client.gui.screens.Screen mods = (net.minecraft.client.gui.screens.Screen) modsScreen.newInstance(mc.gui.screen());
				mc.gui.setScreen(mods);
				mc.gui.setScreen(new io.github.trapnouz.deadwake.client.DeadwakeConfigScreen(mods));
			} catch (ReflectiveOperationException e) {
				throw new RuntimeException(e);
			}
		});
		this.context.waitTicks(20);
		double scale = this.context.computeOnClient(mc -> mc.getWindow().getGuiScale());
		int[] caves = this.context.computeOnClient(mc -> ((io.github.trapnouz.deadwake.client.DeadwakeConfigScreen) mc.gui.screen()).categoryCenter("caves"));
		this.context.getInput().setCursorPos(caves[0] * scale, caves[1] * scale);
		this.context.getInput().pressMouse(0);
		this.context.waitTicks(15);
		String shown = this.context.computeOnClient(mc -> mc.gui.screen() instanceof io.github.trapnouz.deadwake.client.DeadwakeConfigScreen s
			? s.selectedCategoryId() : String.valueOf(mc.gui.screen()));
		LOG.info("title screen: after clicking Caves the screen shows: {}, fps {}", shown, this.context.computeOnClient(mc -> mc.getFps()));
		this.context.takeScreenshot("settings_title_caves");
		check("caves".equals(shown), "clicking Caves from the title screen should open it, showing " + shown);
		this.context.runOnClient(mc -> mc.gui.setScreen(null));
	}

	private void testDeathAndRise() {
		cmd("gamemode survival @a");
		this.server.runOnServer(s -> {
			ServerPlayer p = player(s);
			p.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
			p.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.IRON_CHESTPLATE));
			p.getInventory().setSelectedSlot(0);
			p.getInventory().setItem(0, new ItemStack(Items.IRON_SWORD));
			p.getInventory().setItem(5, new ItemStack(Items.BREAD, 3));
		});
		cmd("execute as @p run deadwake infect dying");
		this.context.waitFor(mc -> mc.gui.screen() instanceof DeathScreen, 2400);
		waitTicks(20);
		this.context.takeScreenshot("death_screen");

		net.minecraft.world.phys.Vec3 deathPos = onServer(s -> player(s).position());
		// The death chunk unloads while the player is on the death screen; look after respawning.
		waitTicks(30);
		this.context.clickScreenButton("deathScreen.respawn");
		this.context.waitFor(mc -> mc.gui.screen() == null && mc.player != null && mc.player.isAlive(), 600);
		cmd("gamemode spectator @a");
		cmd("tp @a " + deathPos.x + " " + (deathPos.y + 3) + " " + (deathPos.z + 4) + " 180 30");
		waitTicks(40);
		this.context.takeScreenshot("risen_zombie");
		String[] report = onServer(s -> {
			ServerPlayer p = player(s);
			AABB area = new AABB(deathPos, deathPos).inflate(10);
			List<Zombie> risen = p.level().getEntitiesOfClass(Zombie.class, area,
				z -> z.getCustomName() != null && z.getCustomName().getString().equals(p.getName().getString()));
			int droppedArmor = 0;
			int droppedSword = 0;
			int droppedBread = 0;
			for (ItemEntity item : p.level().getEntitiesOfClass(ItemEntity.class, area)) {
				if (item.getItem().is(Items.IRON_HELMET) || item.getItem().is(Items.IRON_CHESTPLATE)) {
					droppedArmor++;
				}
				if (item.getItem().is(Items.IRON_SWORD)) {
					droppedSword++;
				}
				if (item.getItem().is(Items.BREAD)) {
					droppedBread += item.getItem().getCount();
				}
			}
			Zombie z = risen.isEmpty() ? null : risen.getFirst();
			return new String[] {
				String.valueOf(risen.size()),
				z == null ? "" : z.getItemBySlot(EquipmentSlot.CHEST).getItem().toString(),
				z == null ? "" : z.getItemBySlot(EquipmentSlot.MAINHAND).getItem().toString(),
				String.valueOf(droppedArmor), String.valueOf(droppedSword), String.valueOf(droppedBread)
			};
		});
		LOG.info("death report: risen={}, chest={}, hand={}, droppedArmor={}, droppedSword={}, droppedBread={}", (Object[]) report);
		check(report[0].equals("1"), "exactly one zombie should rise with the player's name, found " + report[0]);
		check(report[1].contains("iron_chestplate"), "risen zombie should wear the chestplate, had " + report[1]);
		check(report[2].contains("iron_sword"), "risen zombie should hold the sword, had " + report[2]);
		check(report[3].equals("0") && report[4].equals("0"), "armor/sword must not also drop (duplication)");
		check(report[5].equals("3"), "the rest of the inventory should still drop normally, bread dropped " + report[5]);

		check(!data().infected(), "respawned player should not be infected");
		check(!onServer(s -> player(s).hasEffect(ModEffects.INFECTED)), "respawned player should not show the Infected icon");
	}
}
