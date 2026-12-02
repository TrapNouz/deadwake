package io.github.trapnouz.deadwake.client;

import com.mojang.blaze3d.Blaze3D;
import io.github.trapnouz.deadwake.Deadwake;
import io.github.trapnouz.deadwake.config.DeadwakeConfig;
import io.github.trapnouz.deadwake.zombie.ZombieTweaks;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.DoubleFunction;
import java.util.function.Supplier;

/**
 * Deadwake's settings, opened from Mod Menu (or any mod list using its API).
 * <p>
 * A frosted-glass panel over the blurred game: a sidebar with search and categories on the left, and
 * a card for every setting on the right, with a description, sliding switches and draggable sliders.
 * Everything eases in and out: the panel fades and scales in, the category highlight glides, pages
 * slide in, cards light up on hover, scrolling is smoothed and changed settings show a reset button.
 * Changes are saved when the screen closes and apply right away in a world you host.
 */
public class DeadwakeConfigScreen extends Screen {
	private static final String KEY = "config.deadwake.";
	private static final Identifier ICON = Deadwake.id("icon.png");
	private static final Identifier CATEGORY_ICONS = Deadwake.id("textures/gui/config_icons.png");

	// Palette: dark smoked glass with a blood-red accent.
	private static final int PANEL = 0xC0121418;
	private static final int SIDEBAR = 0x50000000;
	private static final int CARD = 0x16FFFFFF;
	private static final int CARD_HOVER = 0x26FFFFFF;
	private static final int BORDER = 0x30FFFFFF;
	private static final int ACCENT = 0xFFC62828;
	private static final int ACCENT_SOFT = 0x40C62828;
	private static final int TEXT = 0xFFF2F2F5;
	private static final int TEXT_DIM = 0xFFA0A4AE;
	private static final int TEXT_FAINT = 0xFF6E727C;
	private static final int TRACK = 0x40FFFFFF;

	private static final int SIDEBAR_WIDTH = 118;
	private static final int CARD_GAP = 5;
	private static final int CONTROL_WIDTH = 104;

	private final Screen parent;
	private final DeadwakeConfig defaults = new DeadwakeConfig();
	private final List<Category> categories = new ArrayList<>();
	private Category selected;
	private @Nullable EditBox search;

	// Animation state.
	private long lastFrame;
	private final long openedAt = Util.getMillis();
	private long pageChangedAt = Util.getMillis();
	private float selectionY = -1;
	private float scroll;
	private float scrollTarget;
	private final Map<Setting, float[]> hover = new HashMap<>();
	private final Map<Category, float[]> categoryHover = new HashMap<>();
	private float doneHover;
	private float folderHover;
	private float resetHover;

	// Layout of the current frame, used for clicks.
	private int panelX0;
	private int panelY0;
	private int panelX1;
	private int panelY1;
	private int contentX0;
	private int contentX1;
	private int listY0;
	private int listY1;
	private final List<Placed> placed = new ArrayList<>();
	private @Nullable SliderSetting dragging;

	// Clicks that never arrive as events (see pollMouse).
	private double renderMouseX = -1;
	private double renderMouseY = -1;
	private final boolean rawMouse = RawMouse.start();
	private int rawPressesSeen = RawMouse.presses();
	private int eventPresses;
	private int unmatched;
	private int unmatchedFrames;
	private boolean rawDrag;

	public DeadwakeConfigScreen(Screen parent) {
		super(Component.translatable(KEY + "title"));
		this.parent = parent;
		this.buildSettings();
		this.selected = this.categories.getFirst();
	}

	// ------------------------------------------------------------------ settings

	private void buildSettings() {
		DeadwakeConfig c = DeadwakeConfig.get();
		DeadwakeConfig d = this.defaults;

		Category zombies = category("zombies", 0);
		zombies.add(toggle("noBabyZombies", () -> c.noBabyZombies, v -> c.noBabyZombies = v, d.noBabyZombies));
		zombies.add(toggle("zombiesBurnInDaylight", () -> c.zombiesBurnInDaylight, v -> c.zombiesBurnInDaylight = v, d.zombiesBurnInDaylight));
		zombies.add(toggle("zombieInjuries", () -> c.zombieInjuries, v -> c.zombieInjuries = v, d.zombieInjuries));
		zombies.add(toggle("ragdolls", () -> c.ragdolls, v -> c.ragdolls = v, d.ragdolls));
		zombies.add(slider("severMinDamage", 1, 20, 1, () -> c.severMinDamage, v -> c.severMinDamage = v, d.severMinDamage, v -> fmt("%.0f dmg", v)));
		zombies.add(slider("headDropChance", 0, 1, 0.01, () -> c.headDropChance, v -> c.headDropChance = v, d.headDropChance, DeadwakeConfigScreen::pct));
		zombies.add(toggle("weaponWounds", () -> c.weaponWounds, v -> c.weaponWounds = v, d.weaponWounds));
		zombies.add(toggle("bloodScent", () -> c.bloodScent, v -> c.bloodScent = v, d.bloodScent));
		zombies.add(toggle("zombieLoot", () -> c.zombieLoot, v -> c.zombieLoot = v, d.zombieLoot));

		Category days = category("days", 7);
		days.add(toggle("gradualDays", () -> c.gradualDays, v -> c.gradualDays = v, d.gradualDays));
		for (int i = 0; i < 8; i++) {
			int index = i;
			days.add(slider("rhythm" + i, 0, 1.5, 0.05, () -> c.dailyRhythm.get(index), v -> c.dailyRhythm.set(index, v), d.dailyRhythm.get(index),
				DeadwakeConfigScreen::pct));
		}
		days.add(slider("nightSpeedMultiplier", 1, 2, 0.01, () -> c.nightSpeedMultiplier, v -> c.nightSpeedMultiplier = v, d.nightSpeedMultiplier, DeadwakeConfigScreen::times2));
		days.add(slider("nightDamageMultiplier", 1, 3, 0.05, () -> c.nightDamageMultiplier, v -> c.nightDamageMultiplier = v, d.nightDamageMultiplier, DeadwakeConfigScreen::times2));
		days.add(toggle("morningThinning", () -> c.morningThinning, v -> c.morningThinning = v, d.morningThinning));
		days.add(slider("morningThinningShare", 0, 1, 0.05, () -> c.morningThinningShare, v -> c.morningThinningShare = v, d.morningThinningShare, DeadwakeConfigScreen::pct));
		days.add(slider("noiseRaisesLimit", 0, 1, 0.05, () -> c.noiseRaisesLimit, v -> c.noiseRaisesLimit = v, d.noiseRaisesLimit, v -> "+" + pct(v)));

		Category kinds = category("kinds", 6);
		kinds.add(slider("crawlerChance", 0, 0.6, 0.01, () -> c.crawler.maxChance, v -> c.crawler.maxChance = v, d.crawler.maxChance, DeadwakeConfigScreen::pct));
		kinds.add(slider("runnerChance", 0, 0.6, 0.01, () -> c.runner.maxChance, v -> c.runner.maxChance = v, d.runner.maxChance, DeadwakeConfigScreen::pct));
		kinds.add(slider("runnerStartDay", 1, 30, 1, () -> c.runner.startDay, v -> c.runner.startDay = (int) Math.round(v), d.runner.startDay, DeadwakeConfigScreen::day));
		kinds.add(slider("sburgChance", 0, 0.3, 0.005, () -> c.sburg.maxChance, v -> c.sburg.maxChance = v, d.sburg.maxChance, DeadwakeConfigScreen::pct1));
		kinds.add(slider("sburgStartDay", 1, 60, 1, () -> c.sburg.startDay, v -> c.sburg.startDay = (int) Math.round(v), d.sburg.startDay, DeadwakeConfigScreen::day));
		kinds.add(slider("daylightSpecialChanceMultiplier", 0, 1, 0.01, () -> c.daylightSpecialChanceMultiplier, v -> c.daylightSpecialChanceMultiplier = v,
			d.daylightSpecialChanceMultiplier, DeadwakeConfigScreen::pct));
		kinds.add(toggle("sburgSpitStartsFires", () -> c.sburgSpitStartsFires, v -> c.sburgSpitStartsFires = v, d.sburgSpitStartsFires));
		kinds.add(slider("breacherStartDay", 1, 100, 1, () -> c.breacher.startDay, v -> c.breacher.startDay = (int) Math.round(v), d.breacher.startDay,
			DeadwakeConfigScreen::day));
		kinds.add(toggle("breacherBreaksBlocks", () -> c.breacherBreaksBlocks, v -> c.breacherBreaksBlocks = v, d.breacherBreaksBlocks));

		Category caves = category("caves", 1);
		caves.add(slider("caveSpeedMultiplier", 1, 4, 0.1, () -> c.caveSpeedMultiplier, v -> c.caveSpeedMultiplier = v, d.caveSpeedMultiplier, DeadwakeConfigScreen::times));
		caves.add(slider("caveDamageMultiplier", 1, 4, 0.1, () -> c.caveDamageMultiplier, v -> c.caveDamageMultiplier = v, d.caveDamageMultiplier, DeadwakeConfigScreen::times));
		caves.add(slider("caveHealthMultiplier", 1, 4, 0.1, () -> c.caveHealthMultiplier, v -> c.caveHealthMultiplier = v, d.caveHealthMultiplier, DeadwakeConfigScreen::times));
		caves.add(slider("caveDepth", 0, 32, 1, () -> c.caveDepth, v -> c.caveDepth = (int) Math.round(v), d.caveDepth, DeadwakeConfigScreen::blocks));

		Category spawning = category("spawning", 2);
		spawning.add(slider("spawnMode", 0, 2, 1, () -> spawnModeIndex(c), v -> c.spawnMode = SPAWN_MODES[(int) Math.round(v)], spawnModeIndex(d),
			v -> SPAWN_MODE_NAMES[(int) Math.round(v)]));
		spawning.add(slider("gradualRampHours", 12, 240, 12, () -> c.gradualRampHours, v -> c.gradualRampHours = (int) Math.round(v), d.gradualRampHours,
			v -> fmt("%.0f h", v)));
		spawning.add(slider("gradualPerHour", 1, 30, 1, () -> c.gradualPerHour, v -> c.gradualPerHour = v, d.gradualPerHour, v -> fmt("%.0f", v)));
		spawning.add(slider("gradualStartShare", 0, 1, 0.05, () -> c.gradualStartShare, v -> c.gradualStartShare = v, d.gradualStartShare,
			DeadwakeConfigScreen::pct));
		spawning.add(toggle("firstNightHorde", () -> c.firstNightHorde, v -> c.firstNightHorde = v, d.firstNightHorde));
		spawning.add(toggle("realistic", () -> c.realistic, v -> c.realistic = v, d.realistic));
		spawning.add(toggle("bunkerSpawn", () -> c.bunkerSpawn, v -> c.bunkerSpawn = v, d.bunkerSpawn));
		spawning.add(slider("townDensity", 0, 6, 0.1, () -> c.townDensity, v -> c.townDensity = v, d.townDensity, DeadwakeConfigScreen::perChunk));
		spawning.add(slider("openDensity", 0, 2, 0.05, () -> c.openDensity, v -> c.openDensity = v, d.openDensity, DeadwakeConfigScreen::perChunk));
		spawning.add(slider("forestDensity", 0, 2, 0.05, () -> c.forestDensity, v -> c.forestDensity = v, d.forestDensity, DeadwakeConfigScreen::perChunk));
		spawning.add(slider("populationPeak", 1, 3, 0.05, () -> c.populationPeak, v -> c.populationPeak = v, d.populationPeak, DeadwakeConfigScreen::times2));
		spawning.add(slider("populationPeakDay", 2, 100, 1, () -> c.populationPeakDay, v -> c.populationPeakDay = (int) Math.round(v), d.populationPeakDay,
			DeadwakeConfigScreen::day));
		spawning.add(slider("respawnHours", 0, 240, 6, () -> c.respawnHours, v -> c.respawnHours = (int) Math.round(v), d.respawnHours,
			v -> v < 0.5 ? "off" : fmt("%.0f h", v)));
		spawning.add(slider("respawnShare", 0, 1, 0.01, () -> c.respawnShare, v -> c.respawnShare = v, d.respawnShare, DeadwakeConfigScreen::pct));
		spawning.add(toggle("helicopterEvent", () -> c.helicopterEvent, v -> c.helicopterEvent = v, d.helicopterEvent));
		spawning.add(toggle("airdrops", () -> c.airdrops, v -> c.airdrops = v, d.airdrops));
		spawning.add(slider("airdropEveryDays", 1, 14, 1, () -> c.airdropEveryDays, v -> c.airdropEveryDays = (int) Math.round(v), d.airdropEveryDays,
			v -> fmt("%.0f days", v)));
		spawning.add(slider("airdropMaxDistance", 140, 500, 10, () -> c.airdropMaxDistance, v -> c.airdropMaxDistance = (int) Math.round(v),
			d.airdropMaxDistance, DeadwakeConfigScreen::blocks));
		spawning.add(toggle("starterPistol", () -> c.starterPistol, v -> c.starterPistol = v, d.starterPistol));
		spawning.add(slider("starterSpareRounds", 0, 102, 17, () -> c.starterSpareRounds, v -> c.starterSpareRounds = (int) Math.round(v),
			d.starterSpareRounds, v -> fmt("%.0f rounds", v)));
		spawning.add(slider("minSpawnDistance", 8, 64, 1, () -> c.minSpawnDistance, v -> c.minSpawnDistance = (int) Math.round(v), d.minSpawnDistance, DeadwakeConfigScreen::blocks));
		spawning.add(slider("maxSpawnDistance", 16, 128, 1, () -> c.maxSpawnDistance, v -> c.maxSpawnDistance = (int) Math.round(v), d.maxSpawnDistance, DeadwakeConfigScreen::blocks));
		spawning.add(toggle("replaceVanillaZombieSpawns", () -> c.replaceVanillaZombieSpawns, v -> c.replaceVanillaZombieSpawns = v, d.replaceVanillaZombieSpawns).restart());

		Category hordes = category("hordes", 3);
		hordes.add(slider("hordeNightEvery", 0, 30, 1, () -> c.hordeNightEvery, v -> c.hordeNightEvery = (int) Math.round(v), d.hordeNightEvery,
			v -> v < 0.5 ? "off" : fmt("%.0f days", v)));
		hordes.add(slider("hordeNightTotal", 5, 150, 5, () -> c.hordeNightTotal, v -> c.hordeNightTotal = (int) Math.round(v), d.hordeNightTotal,
			v -> fmt("%.0f zombies", v)));
		hordes.add(toggle("nightHordes", () -> c.nightHordes, v -> c.nightHordes = v, d.nightHordes));
		hordes.add(toggle("wanderingHordes", () -> c.wanderingHordes, v -> c.wanderingHordes = v, d.wanderingHordes));
		hordes.add(slider("wanderingHordesPerDay", 0, 3, 0.05, () -> c.wanderingHordesPerDay, v -> c.wanderingHordesPerDay = v, d.wanderingHordesPerDay,
			v -> fmt("%.2f a day", v)));
		hordes.add(slider("wanderingHordeMaxDistance", 48, 120, 1, () -> c.wanderingHordeMaxDistance, v -> c.wanderingHordeMaxDistance = (int) Math.round(v),
			d.wanderingHordeMaxDistance, DeadwakeConfigScreen::blocks));
		hordes.add(slider("wanderingHordeLifetimeTicks", 2000, 24000, 1000, () -> c.wanderingHordeLifetimeTicks,
			v -> c.wanderingHordeLifetimeTicks = (int) Math.round(v), d.wanderingHordeLifetimeTicks, v -> fmt("%.0f h", v / 1000)));
		hordes.add(toggle("noiseEnabled", () -> c.noiseEnabled, v -> c.noiseEnabled = v, d.noiseEnabled));
		hordes.add(toggle("voiceDrawsZombies", () -> c.voiceDrawsZombies, v -> c.voiceDrawsZombies = v, d.voiceDrawsZombies).clientOnly());
		hordes.add(slider("voiceThreshold", 0, 1, 0.05, () -> c.voiceThreshold, v -> c.voiceThreshold = v, d.voiceThreshold, DeadwakeConfigScreen::pct).clientOnly());
		hordes.add(toggle("voiceAllowed", () -> c.voiceAllowed, v -> c.voiceAllowed = v, d.voiceAllowed));
		hordes.add(slider("gunshotNoiseRadius", 16, 128, 1, () -> c.gunshotNoiseRadius, v -> c.gunshotNoiseRadius = v, d.gunshotNoiseRadius, DeadwakeConfigScreen::blocks));
		hordes.add(toggle("brokenDoorsFall", () -> c.brokenDoorsFall, v -> c.brokenDoorsFall = v, d.brokenDoorsFall));
		hordes.add(slider("woodenDoorMinZombies", 1, 40, 1, () -> c.woodenDoorMinZombies, v -> c.woodenDoorMinZombies = (int) Math.round(v), d.woodenDoorMinZombies, v -> fmt("%.0f zombies", v)));
		hordes.add(slider("ironDoorMinZombies", 1, 60, 1, () -> c.ironDoorMinZombies, v -> c.ironDoorMinZombies = (int) Math.round(v), d.ironDoorMinZombies, v -> fmt("%.0f zombies", v)));

		Category infection = category("infection", 4);
		infection.add(toggle("infectionEnabled", () -> c.infectionEnabled, v -> c.infectionEnabled = v, d.infectionEnabled));
		infection.add(toggle("infectedPlayersRise", () -> c.infectedPlayersRise, v -> c.infectedPlayersRise = v, d.infectedPlayersRise));
		infection.add(slider("scratchInfectionChance", 0, 1, 0.01, () -> c.scratchInfectionChance, v -> c.scratchInfectionChance = v, d.scratchInfectionChance, DeadwakeConfigScreen::pct));
		infection.add(slider("lacerationInfectionChance", 0, 1, 0.01, () -> c.lacerationInfectionChance, v -> c.lacerationInfectionChance = v, d.lacerationInfectionChance, DeadwakeConfigScreen::pct));
		infection.add(slider("zombieBloodDropChance", 0, 1, 0.01, () -> c.zombieBloodDropChance, v -> c.zombieBloodDropChance = v, d.zombieBloodDropChance, DeadwakeConfigScreen::pct));
		infection.add(toggle("addMedicalLoot", () -> c.addMedicalLoot, v -> c.addMedicalLoot = v, d.addMedicalLoot).restart());

		Category display = category("display", 5);
		display.add(toggle("dayHud", () -> c.dayHud, v -> c.dayHud = v, d.dayHud).clientOnly());
		display.add(toggle("newDayAnimation", () -> c.newDayAnimation, v -> c.newDayAnimation = v, d.newDayAnimation).clientOnly());
		display.add(toggle("bloodVignette", () -> c.bloodVignette, v -> c.bloodVignette = v, d.bloodVignette).clientOnly());
		display.add(toggle("healthBars", () -> c.healthBars, v -> c.healthBars = v, d.healthBars).clientOnly());
		display.add(toggle("healthBarsOnHurtAnimalsOnly", () -> c.healthBarsOnHurtAnimalsOnly, v -> c.healthBarsOnHurtAnimalsOnly = v, d.healthBarsOnHurtAnimalsOnly).clientOnly());
		display.add(slider("healthBarRange", 8, 64, 1, () -> c.healthBarRange, v -> c.healthBarRange = v, d.healthBarRange, DeadwakeConfigScreen::blocks).clientOnly());
	}

	private Category category(String id, int icon) {
		Category category = new Category(id, icon);
		this.categories.add(category);
		return category;
	}

	private static String perChunk(double v) {
		return fmt("%.2f / chunk", v);
	}

	private static final String[] SPAWN_MODES = {"gradual", "zomboid", "around_player"};
	private static final String[] SPAWN_MODE_NAMES = {"Gradual", "Zomboid", "Around you"};

	private static int spawnModeIndex(DeadwakeConfig config) {
		return config.zomboidSpawning() ? 1 : config.gradualSpawning() ? 0 : 2;
	}

	private static ToggleSetting toggle(String key, Supplier<Boolean> get, Consumer<Boolean> set, boolean def) {
		return new ToggleSetting(key, get, set, def);
	}

	private static SliderSetting slider(String key, double min, double max, double step, Supplier<Number> get, Consumer<Double> set, double def,
		DoubleFunction<String> format) {
		return new SliderSetting(key, min, max, step, () -> get.get().doubleValue(), set, def, format);
	}

	private static String fmt(String pattern, double value) {
		return String.format(Locale.ROOT, pattern, value);
	}

	private static String pct(double value) {
		return Math.round(value * 100) + "%";
	}

	private static String times(double value) {
		return fmt("%.1fx", value);
	}

	private static String times2(double value) {
		return fmt("%.2fx", value);
	}

	private static String pct1(double value) {
		return fmt("%.1f%%", value * 100);
	}

	private static String day(double value) {
		return fmt("day %.0f", value);
	}

	private static String blocks(double value) {
		return fmt("%.0f blocks", value);
	}

	// ------------------------------------------------------------------ lifecycle

	@Override
	protected void init() {
		// Presses made while another screen was shown aren't ours.
		this.rawPressesSeen = RawMouse.presses();
		this.layoutPanel();
		String query = this.search != null ? this.search.getValue() : "";
		this.search = new EditBox(this.font, this.panelX0 + 10, this.panelY0 + 40, SIDEBAR_WIDTH - 24, 12, Component.translatable(KEY + "search"));
		this.search.setBordered(false);
		this.search.setMaxLength(40);
		this.search.setHint(Component.translatable(KEY + "search").withStyle(ChatFormatting.DARK_GRAY));
		this.search.setTextColor(TEXT);
		this.search.setValue(query);
		this.search.setResponder(text -> {
			this.scrollTarget = 0;
			this.scroll = 0;
			this.pageChangedAt = Util.getMillis();
		});
		this.addRenderableWidget(this.search);
	}

	private void layoutPanel() {
		int w = Math.min(this.width - 24, 480);
		int h = Math.min(this.height - 24, 300);
		this.panelX0 = (this.width - w) / 2;
		this.panelY0 = (this.height - h) / 2;
		this.panelX1 = this.panelX0 + w;
		this.panelY1 = this.panelY0 + h;
		this.contentX0 = this.panelX0 + SIDEBAR_WIDTH + 12;
		this.contentX1 = this.panelX1 - 12;
		this.listY0 = this.panelY0 + 44;
		this.listY1 = this.panelY1 - 34;
	}

	@Override
	protected void repositionElements() {
		this.rebuildWidgets();
	}

	@Override
	public void onClose() {
		this.minecraft.gui.setScreen(this.parent);
	}

	@Override
	public void removed() {
		DeadwakeConfig.save();
		// In a world you host, the server runs in this game: apply the changes to it right away.
		MinecraftServer server = Minecraft.getInstance().getSingleplayerServer();
		if (server != null) {
			server.execute(() -> ZombieTweaks.refreshAll(server));
		}
	}

	// ------------------------------------------------------------------ rendering

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
		long now = Util.getMillis();
		float dt = this.lastFrame == 0 ? 0.016F : Math.min(0.1F, (now - this.lastFrame) / 1000.0F);
		this.lastFrame = now;
		this.layoutPanel();
		this.renderMouseX = mouseX;
		this.renderMouseY = mouseY;
		this.pollMouse();

		// Opening: fade in and grow from 96%.
		float open = ease(Mth.clamp((now - this.openedAt) / 260.0F, 0, 1));
		float alpha = open;
		g.pose().pushMatrix();
		float cx = (this.panelX0 + this.panelX1) / 2.0F;
		float cy = (this.panelY0 + this.panelY1) / 2.0F;
		float scale = 0.96F + 0.04F * open;
		g.pose().translate(cx, cy);
		g.pose().scale(scale, scale);
		g.pose().translate(-cx, -cy);

		this.drawPanel(g, alpha);
		this.drawSidebar(g, mouseX, mouseY, dt, alpha);
		this.drawContent(g, mouseX, mouseY, dt, alpha);
		this.drawFooter(g, mouseX, mouseY, dt, alpha);

		if (this.search != null) {
			this.search.setX(this.panelX0 + 27);
			this.search.setY(this.panelY0 + 46);
			this.search.setWidth(SIDEBAR_WIDTH - 35);
			this.search.extractRenderState(g, mouseX, mouseY, partialTick);
		}
		g.pose().popMatrix();
	}

	private void drawPanel(GuiGraphicsExtractor g, float alpha) {
		// A soft shadow, the glass itself, a sheen across the top and a thin bright rim.
		roundRect(g, this.panelX0 - 3, this.panelY0 - 2, this.panelX1 + 3, this.panelY1 + 5, 9, fade(0x40000000, alpha));
		roundRect(g, this.panelX0, this.panelY0, this.panelX1, this.panelY1, 8, fade(PANEL, alpha));
		g.fillGradient(this.panelX0 + 8, this.panelY0, this.panelX1 - 8, this.panelY0 + 40, fade(0x14FFFFFF, alpha), fade(0x00FFFFFF, alpha));
		g.fill(this.panelX0 + 8, this.panelY0, this.panelX1 - 8, this.panelY0 + 1, fade(BORDER, alpha));
		// The sidebar is a slightly darker pane of the same glass.
		roundRect(g, this.panelX0 + 4, this.panelY0 + 4, this.panelX0 + SIDEBAR_WIDTH, this.panelY1 - 4, 6, fade(SIDEBAR, alpha));
	}

	private void drawSidebar(GuiGraphicsExtractor g, int mouseX, int mouseY, float dt, float alpha) {
		int x0 = this.panelX0 + 4;
		int x1 = this.panelX0 + SIDEBAR_WIDTH;
		// Header: icon, name and version.
		g.blit(RenderPipelines.GUI_TEXTURED, ICON, x0 + 8, this.panelY0 + 11, 0, 0, 20, 20, 20, 20, fade(0xFFFFFFFF, alpha));
		g.text(this.font, Component.literal("Deadwake").withStyle(ChatFormatting.BOLD), x0 + 33, this.panelY0 + 12, fade(TEXT, alpha), false);
		String version = FabricLoader.getInstance().getModContainer("deadwake").map(m -> "v" + m.getMetadata().getVersion().getFriendlyString()).orElse("");
		g.text(this.font, version, x0 + 33, this.panelY0 + 23, fade(TEXT_FAINT, alpha), false);

		// Search field.
		boolean searchFocused = this.search != null && this.search.isFocused();
		roundRect(g, x0 + 6, this.panelY0 + 42, x1 - 6, this.panelY0 + 58, 4, fade(searchFocused ? 0x30FFFFFF : 0x1CFFFFFF, alpha));
		if (searchFocused) {
			g.fill(x0 + 10, this.panelY0 + 57, x1 - 10, this.panelY0 + 58, fade(ACCENT, alpha));
		}
		drawMagnifier(g, x0 + 10, this.panelY0 + 46, fade(TEXT_FAINT, alpha));

		// Categories, with a highlight that glides to the selected one.
		int rowY = this.panelY0 + 66;
		boolean searching = this.isSearching();
		for (int i = 0; i < this.categories.size(); i++) {
			Category category = this.categories.get(i);
			int y = rowY + i * 20;
			boolean hovered = mouseX >= x0 + 4 && mouseX < x1 - 4 && mouseY >= y && mouseY < y + 18;
			float[] h = this.categoryHover.computeIfAbsent(category, k -> new float[1]);
			h[0] = approach(h[0], hovered ? 1 : 0, dt, 14);
			if (h[0] > 0.01F) {
				roundRect(g, x0 + 4, y, x1 - 4, y + 18, 4, fade(0x10FFFFFF, alpha * h[0]));
			}
			if (category == this.selected && !searching) {
				if (this.selectionY < 0) {
					this.selectionY = y;
				}
				this.selectionY = approach(this.selectionY, y, dt, 16);
			}
		}
		if (!searching && this.selectionY >= 0) {
			int sy = Math.round(this.selectionY);
			roundRect(g, x0 + 4, sy, x1 - 4, sy + 18, 4, fade(ACCENT_SOFT, alpha));
			g.fill(x0 + 4, sy + 4, x0 + 6, sy + 14, fade(ACCENT, alpha));
		}
		for (int i = 0; i < this.categories.size(); i++) {
			Category category = this.categories.get(i);
			int y = rowY + i * 20;
			boolean active = category == this.selected && !searching;
			int color = active ? TEXT : TEXT_DIM;
			g.blit(RenderPipelines.GUI_TEXTURED, CATEGORY_ICONS, x0 + 12, y + 3, category.icon * 12, 0, 12, 12, 96, 12, fade(active ? 0xFFFFFFFF : 0xFFA0A4AE, alpha));
			g.text(this.font, category.title(), x0 + 30, y + 5, fade(color, alpha), false);
		}
	}

	private void drawContent(GuiGraphicsExtractor g, int mouseX, int mouseY, float dt, float alpha) {
		// Page header.
		boolean searching = this.isSearching();
		Component title = searching ? Component.translatable(KEY + "results") : this.selected.title();
		Component subtitle = searching ? Component.translatable(KEY + "results.hint", this.search.getValue()) : this.selected.description();
		float page = ease(Mth.clamp((Util.getMillis() - this.pageChangedAt) / 220.0F, 0, 1));
		int slide = Math.round((1 - page) * 10);
		g.pose().pushMatrix();
		g.pose().translate(this.contentX0 + slide, this.panelY0 + 12);
		g.pose().scale(1.35F, 1.35F);
		g.text(this.font, title, 0, 0, fade(TEXT, alpha * page), false);
		g.pose().popMatrix();
		String sub = subtitle.getString();
		int room = this.contentX1 - this.contentX0;
		if (this.font.width(sub) > room) {
			sub = this.font.plainSubstrByWidth(sub, room - this.font.width("...")) + "...";
		}
		g.text(this.font, sub, this.contentX0 + slide, this.panelY0 + 27, fade(TEXT_FAINT, alpha * page), false);

		// Cards.
		List<Object> rows = this.rows();
		int width = this.contentX1 - this.contentX0;
		int total = 0;
		for (Object row : rows) {
			total += (row instanceof Setting s ? this.cardHeight(s, width) : 14) + CARD_GAP;
		}
		int maxScroll = Math.max(0, total - (this.listY1 - this.listY0));
		this.scrollTarget = Mth.clamp(this.scrollTarget, 0, maxScroll);
		this.scroll = approach(this.scroll, this.scrollTarget, dt, 18);

		this.placed.clear();
		g.enableScissor(this.contentX0 - 2, this.listY0, this.contentX1 + 2, this.listY1);
		int y = this.listY0 - Math.round(this.scroll);
		int index = 0;
		for (Object row : rows) {
			// Cards arrive one after another when a page opens.
			float arrive = ease(Mth.clamp(((Util.getMillis() - this.pageChangedAt) - index * 25) / 220.0F, 0, 1));
			int dx = Math.round((1 - arrive) * 14);
			float a = alpha * arrive;
			if (row instanceof Category header) {
				g.text(this.font, header.title().copy().withStyle(ChatFormatting.BOLD), this.contentX0 + 2 + dx, y + 3, fade(TEXT_DIM, a), false);
				y += 14 + CARD_GAP;
			} else if (row instanceof Setting setting) {
				int h = this.cardHeight(setting, width);
				if (y + h > this.listY0 && y < this.listY1) {
					this.drawCard(g, setting, this.contentX0 + dx, y, this.contentX1 + dx, y + h, mouseX, mouseY, dt, a);
				}
				y += h + CARD_GAP;
			}
			index++;
		}
		g.disableScissor();

		// Fade the list out at its top and bottom edges, and a slim scrollbar.
		if (maxScroll > 0) {
			int barH = Math.max(18, (this.listY1 - this.listY0) * (this.listY1 - this.listY0) / Math.max(1, total));
			int barY = this.listY0 + Math.round((this.listY1 - this.listY0 - barH) * (this.scroll / maxScroll));
			roundRect(g, this.contentX1 + 4, barY, this.contentX1 + 7, barY + barH, 1, fade(0x50FFFFFF, alpha));
		}
		if (rows.isEmpty()) {
			g.centeredText(this.font, Component.translatable(KEY + "results.none"), (this.contentX0 + this.contentX1) / 2, this.listY0 + 30,
				fade(TEXT_FAINT, alpha));
		}
	}

	private void drawCard(GuiGraphicsExtractor g, Setting setting, int x0, int y0, int x1, int y1, int mouseX, int mouseY, float dt, float alpha) {
		boolean inside = mouseY >= this.listY0 && mouseY < this.listY1;
		boolean hovered = inside && mouseX >= x0 && mouseX < x1 && mouseY >= y0 && mouseY < y1;
		float[] h = this.hover.computeIfAbsent(setting, k -> new float[3]);
		h[0] = approach(h[0], hovered ? 1 : 0, dt, 14);
		roundRect(g, x0, y0, x1, y1, 5, fade(lerpColor(CARD, CARD_HOVER, h[0]), alpha));
		if (h[0] > 0.01F) {
			g.fill(x0 + 5, y0, x1 - 5, y0 + 1, fade(0x22FFFFFF, alpha * h[0]));
		}

		// Name, tags and description.
		int textX = x0 + 9;
		g.text(this.font, setting.name(), textX, y0 + 7, fade(TEXT, alpha), false);
		int tagX = textX + this.font.width(setting.name()) + 5;
		if (setting.restart) {
			tagX = this.drawTag(g, Component.translatable(KEY + "tag.restart"), tagX, y0 + 6, 0xFFE0A030, alpha);
		}
		if (setting.clientOnly) {
			this.drawTag(g, Component.translatable(KEY + "tag.client"), tagX, y0 + 6, 0xFF4FA3E0, alpha);
		}
		int lineY = y0 + 19;
		for (FormattedCharSequence line : this.descriptionLines(setting, x1 - x0)) {
			g.text(this.font, line, textX, lineY, fade(TEXT_DIM, alpha), false);
			lineY += 10;
		}

		// Control on the right, centred vertically.
		int controlX1 = x1 - 10;
		int midY = (y0 + y1) / 2;
		if (setting instanceof ToggleSetting toggle) {
			boolean on = toggle.get.get();
			h[1] = approach(h[1], on ? 1 : 0, dt, 16);
			int sw0 = controlX1 - 24;
			int sy0 = midY - 6;
			roundRect(g, sw0, sy0, controlX1, sy0 + 12, 6, fade(lerpColor(TRACK, ACCENT, h[1]), alpha));
			int knob = Math.round(sw0 + 2 + h[1] * 12);
			roundRect(g, knob, sy0 + 2, knob + 8, sy0 + 10, 4, fade(0xFFFFFFFF, alpha));
			this.placed.add(new Placed(setting, x0, Math.max(y0, this.listY0), x1, Math.min(y1, this.listY1), sw0, controlX1));
		} else if (setting instanceof SliderSetting slider) {
			double value = slider.get.get();
			float target = (float) ((value - slider.min) / (slider.max - slider.min));
			h[1] = this.dragging == slider ? target : approach(h[1], target, dt, 18);
			int tx0 = controlX1 - CONTROL_WIDTH;
			int ty = midY + 4;
			roundRect(g, tx0, ty - 2, controlX1, ty + 2, 2, fade(TRACK, alpha));
			int fill = Math.round(tx0 + h[1] * CONTROL_WIDTH);
			roundRect(g, tx0, ty - 2, Math.max(tx0 + 4, fill), ty + 2, 2, fade(ACCENT, alpha));
			boolean grab = this.dragging == slider || (hovered && mouseX >= tx0 - 4 && mouseX <= controlX1 + 4);
			h[2] = approach(h[2], grab ? 1 : 0, dt, 16);
			int knob = Math.round(2 + h[2] * 1.5F);
			roundRect(g, fill - 3 - knob + 2, ty - 3 - knob + 2, fill + 3 + knob - 2, ty + 3 + knob - 2, 3, fade(0xFFFFFFFF, alpha));
			String label = slider.format.apply(value);
			g.text(this.font, label, controlX1 - this.font.width(label), ty - 13, fade(TEXT, alpha), false);
			this.placed.add(new Placed(setting, x0, Math.max(y0, this.listY0), x1, Math.min(y1, this.listY1), tx0, controlX1));
		}

		// Reset-to-default arrow, faded in once the value differs from the default.
		float changed = setting.isDefault() ? 0 : 1;
		Placed last = this.placed.getLast();
		setting.resetAlpha = approach(setting.resetAlpha, changed, dt, 12);
		if (setting.resetAlpha > 0.02F) {
			int rx = (setting instanceof ToggleSetting ? controlX1 - 24 : controlX1 - CONTROL_WIDTH) - 16;
			int ry = setting instanceof ToggleSetting ? midY - 3 : midY + 1;
			boolean overReset = hovered && mouseX >= rx - 2 && mouseX < rx + 11 && mouseY >= ry - 2 && mouseY < ry + 11;
			if (overReset) {
				roundRect(g, rx - 3, ry - 3, rx + 10, ry + 10, 3, fade(0x20FFFFFF, alpha * setting.resetAlpha));
			}
			drawResetIcon(g, rx, ry, fade(overReset ? 0xFFFF5A4E : TEXT_DIM, alpha * setting.resetAlpha));
			last.resetX = rx;
			last.resetY = ry;
		}
	}

	private int drawTag(GuiGraphicsExtractor g, Component text, int x, int y, int color, float alpha) {
		int w = Math.round(this.font.width(text) * 0.75F) + 6;
		roundRect(g, x, y, x + w, y + 9, 3, fade((color & 0x00FFFFFF) | 0x38000000, alpha));
		g.pose().pushMatrix();
		g.pose().translate(x + 3, y + 2);
		g.pose().scale(0.75F, 0.75F);
		g.text(this.font, text, 0, 0, fade(color, alpha), false);
		g.pose().popMatrix();
		return x + w + 3;
	}

	private void drawFooter(GuiGraphicsExtractor g, int mouseX, int mouseY, float dt, float alpha) {
		int y0 = this.panelY1 - 26;
		int y1 = this.panelY1 - 10;
		// Done (accent), Reset page, Open config folder.
		int doneX0 = this.contentX1 - 70;
		this.doneHover = approach(this.doneHover, over(mouseX, mouseY, doneX0, y0, this.contentX1, y1) ? 1 : 0, dt, 14);
		roundRect(g, doneX0, y0, this.contentX1, y1, 5, fade(lerpColor(0xD0B71C1C, 0xFFD32F2F, this.doneHover), alpha));
		g.centeredText(this.font, Component.translatable("gui.done"), (doneX0 + this.contentX1) / 2, y0 + 4, fade(0xFFFFFFFF, alpha));

		Component resetText = Component.translatable(KEY + (this.isSearching() ? "resetAll" : "resetPage"));
		int resetX1 = doneX0 - 6;
		int resetX0 = resetX1 - this.font.width(resetText) - 16;
		this.resetHover = approach(this.resetHover, over(mouseX, mouseY, resetX0, y0, resetX1, y1) ? 1 : 0, dt, 14);
		roundRect(g, resetX0, y0, resetX1, y1, 5, fade(lerpColor(0x18FFFFFF, 0x30FFFFFF, this.resetHover), alpha));
		g.centeredText(this.font, resetText, (resetX0 + resetX1) / 2, y0 + 4, fade(TEXT_DIM, alpha));

		Component folder = Component.translatable(KEY + "openFolder");
		int fx0 = this.contentX0;
		int fx1 = fx0 + this.font.width(folder) + 16;
		this.folderHover = approach(this.folderHover, over(mouseX, mouseY, fx0, y0, fx1, y1) ? 1 : 0, dt, 14);
		g.text(this.font, folder, fx0 + 8, y0 + 4, fade(lerpColor(TEXT_FAINT, TEXT, this.folderHover), alpha), false);
		g.fill(fx0 + 8, y1 - 2, fx0 + 8 + Math.round(this.font.width(folder) * this.folderHover), y1 - 1, fade(ACCENT, alpha));
	}

	/** A small circular "undo" arrow, 7x7. */
	private static void drawResetIcon(GuiGraphicsExtractor g, int x, int y, int color) {
		String[] rows = {
			"..###.#",
			".#...##",
			"#...###",
			"#......",
			"#.....#",
			".#...#.",
			"..###..",
		};
		for (int row = 0; row < rows.length; row++) {
			for (int col = 0; col < rows[row].length(); col++) {
				if (rows[row].charAt(col) == '#') {
					g.fill(x + col, y + row, x + col + 1, y + row + 1, color);
				}
			}
		}
	}

	private static void drawMagnifier(GuiGraphicsExtractor g, int x, int y, int color) {
		g.fill(x + 1, y, x + 5, y + 1, color);
		g.fill(x + 1, y + 5, x + 5, y + 6, color);
		g.fill(x, y + 1, x + 1, y + 5, color);
		g.fill(x + 5, y + 1, x + 6, y + 5, color);
		g.fill(x + 5, y + 5, x + 7, y + 7, color);
		g.fill(x + 6, y + 6, x + 8, y + 8, color);
	}

	// ------------------------------------------------------------------ rows and sizes

	private boolean isSearching() {
		return this.search != null && !this.search.getValue().isBlank();
	}

	/** The selected category's settings, or search results grouped under category headers. */
	private List<Object> rows() {
		List<Object> rows = new ArrayList<>();
		if (!this.isSearching()) {
			rows.addAll(this.selected.settings);
			return rows;
		}
		String query = this.search.getValue().toLowerCase(Locale.ROOT).trim();
		for (Category category : this.categories) {
			List<Setting> matches = new ArrayList<>();
			for (Setting setting : category.settings) {
				if (setting.name().getString().toLowerCase(Locale.ROOT).contains(query)
					|| setting.description().getString().toLowerCase(Locale.ROOT).contains(query)) {
					matches.add(setting);
				}
			}
			if (!matches.isEmpty()) {
				rows.add(category);
				rows.addAll(matches);
			}
		}
		return rows;
	}

	private List<FormattedCharSequence> descriptionLines(Setting setting, int cardWidth) {
		int textWidth = cardWidth - 18 - (setting instanceof SliderSetting ? CONTROL_WIDTH + 28 : 48);
		return this.font.split(setting.description(), Math.max(60, textWidth));
	}

	private int cardHeight(Setting setting, int width) {
		return Math.max(setting instanceof SliderSetting ? 34 : 30, 24 + this.descriptionLines(setting, width).size() * 10);
	}

	// ------------------------------------------------------------------ input

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		if (event.button() == 0) {
			this.eventPresses++;
			// Use where the event says, and if that hits nothing, where the pointer is drawn: some
			// launchers and mods hand screens click positions in another scale than the drawing.
			if (this.click(event.x(), event.y()) || this.click(this.renderMouseX, this.renderMouseY)) {
				return true;
			}
		}
		return super.mouseClicked(event, doubleClick);
	}

	/** Runs a left click at a position; true if it hit something of ours. */
	private boolean click(double mx, double my) {
		// Sidebar categories.
		int rowY = this.panelY0 + 66;
		for (int i = 0; i < this.categories.size(); i++) {
			int y = rowY + i * 20;
			if (over(mx, my, this.panelX0 + 8, y, this.panelX0 + SIDEBAR_WIDTH - 4, y + 18)) {
				this.select(this.categories.get(i));
				if (this.search != null) {
					this.search.setValue("");
					this.search.setFocused(false);
				}
				return true;
			}
		}
		// Footer buttons.
		int y0 = this.panelY1 - 26;
		int y1 = this.panelY1 - 10;
		if (over(mx, my, this.contentX1 - 70, y0, this.contentX1, y1)) {
			this.onClose();
			return true;
		}
		Component resetText = Component.translatable(KEY + (this.isSearching() ? "resetAll" : "resetPage"));
		int resetX1 = this.contentX1 - 76;
		if (over(mx, my, resetX1 - this.font.width(resetText) - 16, y0, resetX1, y1)) {
			for (Object row : this.isSearching() ? this.allSettings() : new ArrayList<Object>(this.selected.settings)) {
				if (row instanceof Setting setting) {
					setting.reset();
				}
			}
			return true;
		}
		Component folder = Component.translatable(KEY + "openFolder");
		if (over(mx, my, this.contentX0, y0, this.contentX0 + this.font.width(folder) + 16, y1)) {
			Blaze3D.openPath(DeadwakeConfig.path().getParent());
			return true;
		}
		// Cards.
		for (Placed p : this.placed) {
			if (!over(mx, my, p.x0, p.y0, p.x1, p.y1)) {
				continue;
			}
			if (p.setting.resetAlpha > 0.5F && p.resetX != 0 && over(mx, my, p.resetX - 2, p.resetY - 2, p.resetX + 11, p.resetY + 11)) {
				p.setting.reset();
				return true;
			}
			if (p.setting instanceof ToggleSetting toggle) {
				toggle.set.accept(!toggle.get.get());
				return true;
			}
			if (p.setting instanceof SliderSetting slider && mx >= p.controlX0 - 4 && mx <= p.controlX1 + 4) {
				this.dragging = slider;
				this.drag(mx);
				return true;
			}
		}
		// The search box.
		if (this.search != null) {
			boolean inSearch = this.search.isMouseOver(mx, my);
			this.search.setFocused(inSearch);
			if (inSearch) {
				this.setFocused(this.search);
				return true;
			}
		}
		return false;
	}

	private void drag(double mx) {
		for (Placed p : this.placed) {
			if (p.setting == this.dragging) {
				this.dragging.setFromFraction((mx - p.controlX0) / (p.controlX1 - p.controlX0));
				return;
			}
		}
	}

	/**
	 * Some launchers and mods (OneConfig's mod list on macOS, for one) let the pointer reach the
	 * screen but swallow its click events. Each frame, this compares the presses the window saw
	 * ({@link RawMouse}) with the clicks this screen was sent: any press that never arrived clicks
	 * where the pointer is drawn, and drags a slider while the button stays down.
	 */
	private void pollMouse() {
		if (!this.rawMouse) {
			return;
		}
		int raw = RawMouse.presses();
		this.missedPresses(raw - this.rawPressesSeen, RawMouse.leftDown(), this.renderMouseX, this.renderMouseY);
		this.rawPressesSeen = raw;
	}

	/**
	 * Matches the presses the window saw with the clicks this screen was sent. A press still
	 * unmatched a frame later never arrived as an event, so it clicks here instead.
	 */
	private void missedPresses(int rawPresses, boolean down, double mx, double my) {
		this.unmatched = Math.max(0, this.unmatched + rawPresses - this.eventPresses);
		this.eventPresses = 0;
		if (this.unmatched > 0 && ++this.unmatchedFrames >= 2) {
			this.unmatched = 0;
			this.click(mx, my);
			this.rawDrag = this.dragging != null;
		}
		if (this.unmatched == 0) {
			this.unmatchedFrames = 0;
		}
		if (this.rawDrag) {
			if (down && this.dragging != null) {
				this.drag(mx);
			} else {
				this.rawDrag = false;
				this.dragging = null;
			}
		}
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
		if (this.dragging != null) {
			this.drag(event.x());
			return true;
		}
		return super.mouseDragged(event, dx, dy);
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent event) {
		this.dragging = null;
		this.rawDrag = false;
		return super.mouseReleased(event);
	}

	@Override
	public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
		if (over(x, y, this.contentX0, this.listY0, this.contentX1 + 8, this.listY1)) {
			this.scrollTarget -= (float) (scrollY * 28);
			return true;
		}
		if (over(x, y, this.panelX0, this.panelY0 + 60, this.panelX0 + SIDEBAR_WIDTH, this.panelY1) && !this.isSearching()) {
			int i = Mth.clamp(this.categories.indexOf(this.selected) - (int) Math.signum(scrollY), 0, this.categories.size() - 1);
			this.select(this.categories.get(i));
			return true;
		}
		return super.mouseScrolled(x, y, scrollX, scrollY);
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		// Ctrl+F jumps to search.
		if (event.key() == 70 && (event.modifiers() & 2) != 0 && this.search != null) {
			this.setFocused(this.search);
			return true;
		}
		return super.keyPressed(event);
	}

	private List<Object> allSettings() {
		List<Object> all = new ArrayList<>();
		for (Category category : this.categories) {
			all.addAll(category.settings);
		}
		return all;
	}

	private void select(Category category) {
		if (category != this.selected) {
			this.selected = category;
			this.scroll = 0;
			this.scrollTarget = 0;
			this.pageChangedAt = Util.getMillis();
		}
	}

	/** Test hook: where a setting's control is on screen right now (gui coordinates), or null. */
	public int @Nullable [] controlBounds(String key) {
		for (Placed p : this.placed) {
			if (p.setting.key.equals(key)) {
				return new int[] {p.controlX0, (p.y0 + p.y1) / 2, p.controlX1};
			}
		}
		return null;
	}

	/** Scrolls the list so a setting's card is at the top (also used by tests). */
	public void scrollTo(String key) {
		int width = this.contentX1 - this.contentX0;
		int y = 0;
		for (Object row : this.rows()) {
			if (row instanceof Setting setting && setting.key.equals(key)) {
				this.scrollTarget = y;
				return;
			}
			y += (row instanceof Setting setting ? this.cardHeight(setting, width) : 14) + CARD_GAP;
		}
	}

	/**
	 * Test hook: plays a left press and release at a position the way they arrive when click events
	 * are swallowed: seen by the window, never sent to this screen.
	 */
	public void clickWithoutEvents(double x, double y) {
		this.renderMouseX = x;
		this.renderMouseY = y;
		this.missedPresses(1, true, x, y);
		this.missedPresses(0, true, x, y);
		this.missedPresses(0, false, x, y);
	}

	/** Test hook: the id of the category being shown. */
	public String selectedCategoryId() {
		return this.selected.id;
	}

	/** Test hook: the middle of a category's row in the sidebar (gui coordinates). */
	public int[] categoryCenter(String id) {
		for (int i = 0; i < this.categories.size(); i++) {
			if (this.categories.get(i).id.equals(id)) {
				return new int[] {this.panelX0 + SIDEBAR_WIDTH / 2, this.panelY0 + 66 + i * 20 + 9};
			}
		}
		return null;
	}

	/** Test hook: opens a category by its id. */
	public void selectCategory(String id) {
		for (Category category : this.categories) {
			if (category.id.equals(id)) {
				this.select(category);
			}
		}
	}

	// ------------------------------------------------------------------ drawing helpers

	/** A filled rectangle with rounded corners, built from non-overlapping strips so translucency stays even. */
	private static void roundRect(GuiGraphicsExtractor g, int x0, int y0, int x1, int y1, int r, int color) {
		r = Math.max(0, Math.min(r, Math.min((x1 - x0) / 2, (y1 - y0) / 2)));
		if (r == 0) {
			g.fill(x0, y0, x1, y1, color);
			return;
		}
		for (int i = 0; i < r; i++) {
			double dy = r - i - 0.5;
			int inset = (int) Math.round(r - Math.sqrt(Math.max(0, r * r - dy * dy)));
			g.fill(x0 + inset, y0 + i, x1 - inset, y0 + i + 1, color);
			g.fill(x0 + inset, y1 - i - 1, x1 - inset, y1 - i, color);
		}
		g.fill(x0, y0 + r, x1, y1 - r, color);
	}

	private static int fade(int color, float alpha) {
		int a = Math.round(((color >>> 24) & 0xFF) * Mth.clamp(alpha, 0, 1));
		return (a << 24) | (color & 0x00FFFFFF);
	}

	private static int lerpColor(int from, int to, float t) {
		int a = Math.round(Mth.lerp(t, (from >>> 24) & 0xFF, (to >>> 24) & 0xFF));
		int r = Math.round(Mth.lerp(t, (from >> 16) & 0xFF, (to >> 16) & 0xFF));
		int gr = Math.round(Mth.lerp(t, (from >> 8) & 0xFF, (to >> 8) & 0xFF));
		int b = Math.round(Mth.lerp(t, from & 0xFF, to & 0xFF));
		return (a << 24) | (r << 16) | (gr << 8) | b;
	}

	/** Moves toward a target at a rate that doesn't depend on the frame rate. */
	private static float approach(float value, float target, float dt, float speed) {
		float next = value + (target - value) * (1.0F - (float) Math.exp(-speed * dt));
		return Math.abs(target - next) < 0.001F ? target : next;
	}

	/** Ease-out cubic. */
	private static float ease(float t) {
		float u = 1 - t;
		return 1 - u * u * u;
	}

	private static boolean over(double mx, double my, double x0, double y0, double x1, double y1) {
		return mx >= x0 && mx < x1 && my >= y0 && my < y1;
	}

	// ------------------------------------------------------------------ model

	private static final class Category {
		final String id;
		final int icon;
		final List<Setting> settings = new ArrayList<>();

		Category(String id, int icon) {
			this.id = id;
			this.icon = icon;
		}

		void add(Setting setting) {
			this.settings.add(setting);
		}

		Component title() {
			return Component.translatable(KEY + "section." + this.id);
		}

		Component description() {
			return Component.translatable(KEY + "section." + this.id + ".description");
		}
	}

	private abstract static class Setting {
		final String key;
		boolean restart;
		boolean clientOnly;
		float resetAlpha;

		Setting(String key) {
			this.key = key;
		}

		Component name() {
			return Component.translatable(KEY + this.key);
		}

		Component description() {
			return Component.translatable(KEY + this.key + ".tooltip");
		}

		abstract boolean isDefault();

		abstract void reset();

		Setting restart() {
			this.restart = true;
			return this;
		}

		Setting clientOnly() {
			this.clientOnly = true;
			return this;
		}
	}

	private static final class ToggleSetting extends Setting {
		final Supplier<Boolean> get;
		final Consumer<Boolean> set;
		final boolean def;

		ToggleSetting(String key, Supplier<Boolean> get, Consumer<Boolean> set, boolean def) {
			super(key);
			this.get = get;
			this.set = set;
			this.def = def;
		}

		@Override
		boolean isDefault() {
			return this.get.get() == this.def;
		}

		@Override
		void reset() {
			this.set.accept(this.def);
		}
	}

	private static final class SliderSetting extends Setting {
		final double min;
		final double max;
		final double step;
		final Supplier<Double> get;
		final Consumer<Double> set;
		final double def;
		final DoubleFunction<String> format;

		SliderSetting(String key, double min, double max, double step, Supplier<Double> get, Consumer<Double> set, double def, DoubleFunction<String> format) {
			super(key);
			this.min = min;
			this.max = max;
			this.step = step;
			this.get = get;
			this.set = set;
			this.def = def;
			this.format = format;
		}

		void setFromFraction(double fraction) {
			double raw = this.min + Mth.clamp(fraction, 0, 1) * (this.max - this.min);
			double snapped = Math.round(raw / this.step) * this.step;
			// Round off floating-point noise from the step (0.1 * 3 = 0.30000000000000004).
			snapped = Math.round(snapped * 1000.0) / 1000.0;
			this.set.accept(Mth.clamp(snapped, this.min, this.max));
		}

		@Override
		boolean isDefault() {
			return Math.abs(this.get.get() - this.def) < this.step / 2;
		}

		@Override
		void reset() {
			this.set.accept(this.def);
		}
	}

	/** Where a card and its control were drawn this frame. */
	private static final class Placed {
		final Setting setting;
		final int x0;
		final int y0;
		final int x1;
		final int y1;
		final int controlX0;
		final int controlX1;
		int resetX;
		int resetY;

		Placed(Setting setting, int x0, int y0, int x1, int y1, int controlX0, int controlX1) {
			this.setting = setting;
			this.x0 = x0;
			this.y0 = y0;
			this.x1 = x1;
			this.y1 = y1;
			this.controlX0 = controlX0;
			this.controlX1 = controlX1;
		}
	}
}
