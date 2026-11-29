package io.github.trapnouz.deadwake.client;

import com.mojang.blaze3d.Blaze3D;
import io.github.trapnouz.deadwake.config.DeadwakeConfig;
import io.github.trapnouz.deadwake.zombie.ZombieTweaks;
import net.minecraft.client.Minecraft;
import net.minecraft.client.OptionInstance;
import net.minecraft.client.Options;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.layouts.LinearLayout;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.OptionsSubScreen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;

import java.util.function.Consumer;
import java.util.function.IntFunction;

/**
 * In-game settings for Deadwake, opened from Mod Menu (or any mod list that uses its API). It edits
 * {@code config/deadwake.json}: changes are saved when the screen closes and apply right away in a
 * world you host. Rarely changed numbers (the day tier table, infection timings) stay in the file,
 * which the "Open config folder" button opens.
 */
public class DeadwakeConfigScreen extends OptionsSubScreen {
	private static final String KEY = "config.deadwake.";

	public DeadwakeConfigScreen(Screen parent) {
		super(parent, Minecraft.getInstance().options, Component.translatable(KEY + "title"));
	}

	@Override
	protected void addOptions() {
		DeadwakeConfig c = DeadwakeConfig.get();

		this.list.addHeader(Component.translatable(KEY + "section.zombies"));
		this.list.addSmall(
			bool("noBabyZombies", c.noBabyZombies, v -> c.noBabyZombies = v),
			bool("zombiesBurnInDaylight", c.zombiesBurnInDaylight, v -> c.zombiesBurnInDaylight = v),
			bool("zombieInjuries", c.zombieInjuries, v -> c.zombieInjuries = v),
			number("severMinDamage", 1, 20, (int) Math.round(c.severMinDamage), v -> c.severMinDamage = v, v -> v + " dmg"),
			percent("headDropChance", c.headDropChance, v -> c.headDropChance = v));

		this.list.addHeader(Component.translatable(KEY + "section.caves"));
		this.list.addSmall(
			multiplier("caveSpeedMultiplier", c.caveSpeedMultiplier, v -> c.caveSpeedMultiplier = v),
			multiplier("caveDamageMultiplier", c.caveDamageMultiplier, v -> c.caveDamageMultiplier = v),
			multiplier("caveHealthMultiplier", c.caveHealthMultiplier, v -> c.caveHealthMultiplier = v),
			number("caveDepth", 0, 32, c.caveDepth, v -> c.caveDepth = v, v -> v + " blocks"));

		this.list.addHeader(Component.translatable(KEY + "section.spawning"));
		this.list.addSmall(
			number("minSpawnDistance", 8, 64, c.minSpawnDistance, v -> c.minSpawnDistance = v, v -> v + " blocks"),
			number("maxSpawnDistance", 16, 128, c.maxSpawnDistance, v -> c.maxSpawnDistance = v, v -> v + " blocks"),
			percent("daytimeCapMultiplier", c.daytimeCapMultiplier, v -> c.daytimeCapMultiplier = v),
			bool("replaceVanillaZombieSpawns", c.replaceVanillaZombieSpawns, v -> c.replaceVanillaZombieSpawns = v));

		this.list.addHeader(Component.translatable(KEY + "section.hordes"));
		this.list.addSmall(
			bool("nightHordes", c.nightHordes, v -> c.nightHordes = v),
			bool("noiseEnabled", c.noiseEnabled, v -> c.noiseEnabled = v),
			number("woodenDoorMinZombies", 1, 40, c.woodenDoorMinZombies, v -> c.woodenDoorMinZombies = v, v -> v + " zombies"),
			number("ironDoorMinZombies", 1, 60, c.ironDoorMinZombies, v -> c.ironDoorMinZombies = v, v -> v + " zombies"));

		this.list.addHeader(Component.translatable(KEY + "section.infection"));
		this.list.addSmall(
			bool("infectionEnabled", c.infectionEnabled, v -> c.infectionEnabled = v),
			bool("infectedPlayersRise", c.infectedPlayersRise, v -> c.infectedPlayersRise = v),
			percent("scratchInfectionChance", c.scratchInfectionChance, v -> c.scratchInfectionChance = v),
			percent("lacerationInfectionChance", c.lacerationInfectionChance, v -> c.lacerationInfectionChance = v),
			percent("zombieBloodDropChance", c.zombieBloodDropChance, v -> c.zombieBloodDropChance = v),
			bool("addMedicalLoot", c.addMedicalLoot, v -> c.addMedicalLoot = v));

		this.list.addHeader(Component.translatable(KEY + "section.display"));
		this.list.addSmall(
			bool("healthBars", c.healthBars, v -> c.healthBars = v),
			bool("healthBarsOnHurtAnimalsOnly", c.healthBarsOnHurtAnimalsOnly, v -> c.healthBarsOnHurtAnimalsOnly = v),
			number("healthBarRange", 8, 64, (int) Math.round(c.healthBarRange), v -> c.healthBarRange = v, v -> v + " blocks"));
	}

	@Override
	protected void addFooter() {
		LinearLayout footer = this.layout.addToFooter(LinearLayout.horizontal().spacing(8));
		footer.addChild(Button.builder(Component.translatable(KEY + "openFolder"), b -> Blaze3D.openPath(DeadwakeConfig.path().getParent()))
			.tooltip(Tooltip.create(Component.translatable(KEY + "openFolder.tooltip")))
			.width(150).build());
		footer.addChild(Button.builder(CommonComponents.GUI_DONE, b -> this.onClose()).width(150).build());
	}

	@Override
	public void removed() {
		super.removed();
		DeadwakeConfig.save();
		// In a world you host, the server runs in this game: apply the changes to it right away.
		MinecraftServer server = Minecraft.getInstance().getSingleplayerServer();
		if (server != null) {
			server.execute(() -> ZombieTweaks.refreshAll(server));
		}
	}

	// ------------------------------------------------------------------ option builders

	private static OptionInstance<Boolean> bool(String name, boolean value, Consumer<Boolean> set) {
		return OptionInstance.createBoolean(KEY + name, tooltip(name), value, set::accept);
	}

	private static OptionInstance<Integer> number(String name, int min, int max, int value, IntConsumer set, IntFunction<String> label) {
		return new OptionInstance<>(KEY + name, tooltip(name),
			(caption, v) -> Options.genericValueLabel(caption, Component.literal(label.apply(v))),
			new OptionInstance.IntRange(min, max, false), Math.clamp(value, min, max), set::accept);
	}

	private static OptionInstance<Integer> percent(String name, double value, DoubleConsumer set) {
		return number(name, 0, 100, (int) Math.round(value * 100), v -> set.accept(v / 100.0), v -> v + "%");
	}

	/** 1.0x to 4.0x in steps of 0.1. */
	private static OptionInstance<Integer> multiplier(String name, double value, DoubleConsumer set) {
		return number(name, 10, 40, (int) Math.round(value * 10), v -> set.accept(v / 10.0), v -> String.format(java.util.Locale.ROOT, "%.1fx", v / 10.0));
	}

	private static <T> OptionInstance.TooltipSupplier<T> tooltip(String name) {
		return OptionInstance.cachedConstantTooltip(Component.translatable(KEY + name + ".tooltip"));
	}

	@FunctionalInterface
	private interface IntConsumer {
		void accept(int value);
	}

	@FunctionalInterface
	private interface DoubleConsumer {
		void accept(double value);
	}
}
