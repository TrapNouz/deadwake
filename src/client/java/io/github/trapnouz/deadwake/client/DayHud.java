package io.github.trapnouz.deadwake.client;

import io.github.trapnouz.deadwake.Deadwake;
import io.github.trapnouz.deadwake.config.DeadwakeConfig;
import io.github.trapnouz.deadwake.difficulty.DayTracker;
import io.github.trapnouz.deadwake.difficulty.HudState;
import io.github.trapnouz.deadwake.difficulty.Threat;
import io.github.trapnouz.deadwake.registry.ModSounds;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.ChatFormatting;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;
import net.minecraft.world.level.Level;

import java.util.Locale;

/**
 * The day panel: a small plate in the top-left corner with the day number, the time and a threat
 * meter (how many zombies may be around you now, against tonight's full amount; it pulses red while
 * noise has stirred them up). When a new day starts, "DAY 7" rises in the middle of the screen with
 * the day's line, a bell tolls, and the title then shrinks and flies into the panel.
 */
public final class DayHud {
	private static final Identifier ICONS = Deadwake.id("textures/gui/day_icons.png");
	public static final int X = 8;
	public static final int Y = 8;
	public static final int W = 118;
	public static final int H = 30;
	/** The painted panel has this much room round the plate for its tape and blood drips. */
	private static final int MARGIN = 4;
	/** The threat meter: ten cells of a warning light, filling as the danger rises. */
	private static final int CELLS = 10;
	private static final int CELL_W = 4;

	/** The day the panel shows, and the tier it was in (to tell if the new day is harder). */
	private static long shownDay = -1;
	private static Level shownLevel;
	/** The announcement in progress: when it started (ms), for which day, and whether it's the first look on joining. */
	private static long announceStart = -1;
	private static long announceDay;
	private static boolean announceIntro;
	private static boolean announceHarder;
	private static float meter = -1;
	private static long lastFrame;

	/** Test hook: when set (ms), the panel's animations run on this clock instead of the real one (for video frames). */
	public static long clockOverride = -1;

	private DayHud() {
	}

	private static long millis() {
		return clockOverride >= 0 ? clockOverride : Util.getMillis();
	}

	public static void init() {
		// Its own layer on top, not tied to a vanilla element: HUD mods that hide or redraw vanilla parts (the effects, the hotbar) don't take it with them.
		HudElementRegistry.addLast(Deadwake.id("day"), DayHud::extract);
	}

	/** Test hook: start the new-day announcement now, as if the day had just turned. */
	public static void announceForTest(boolean intro, boolean harder) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.level != null) {
			announce(mc, mc.level.getOverworldClockTime() / 24000L + 1L, intro, harder);
		}
	}

	/** Test hook: how far through the announcement we are (0..1), or -1 if none is showing. */
	public static float announcementProgress() {
		if (announceStart < 0) {
			return -1;
		}
		return Math.min(1.0F, (millis() - announceStart) / (float) duration());
	}

	private static long duration() {
		return announceIntro ? 2600 : 4000;
	}

	private static void announce(Minecraft mc, long day, boolean intro, boolean harder) {
		announceStart = millis();
		announceDay = day;
		announceIntro = intro;
		announceHarder = harder;
		if (!intro) {
			mc.getSoundManager().play(SimpleSoundInstance.forUI(ModSounds.NEW_DAY.value(), 1.0F, 0.9F));
		}
	}

	private static void extract(GuiGraphicsExtractor g, DeltaTracker delta) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || mc.level == null || mc.gui.hud.isHidden()) {
			return;
		}
		DeadwakeConfig config = DeadwakeConfig.get();
		HudState state = mc.player.getAttachedOrElse(HudState.ATTACHMENT, HudState.NONE);
		long clock = mc.level.getOverworldClockTime();
		long day = clock / 24000L + 1L;
		if (mc.level != shownLevel) {
			// Joined a world (or changed dimension): a short look at the day, once per world.
			boolean joined = shownLevel == null || shownDay < 0;
			shownLevel = mc.level;
			if (joined) {
				shownDay = day;
				if (config.dayHud && config.newDayAnimation) {
					announce(mc, day, true, false);
				}
			}
		}
		if (day != shownDay) {
			// Harder when the new day starts a new tier (worked out here, so it never waits on the server).
			boolean harder = day > shownDay && DayTracker.getTierIndex(day) > DayTracker.getTierIndex(shownDay);
			shownDay = day;
			if (config.dayHud && config.newDayAnimation) {
				announce(mc, day, false, harder);
			} else {
				mc.gui.hud.setOverlayMessage(Component.literal("Day " + day + ". " + line(DayTracker.getTierIndex(day)))
					.withStyle(harder ? ChatFormatting.DARK_RED : ChatFormatting.GRAY), false);
			}
		}
		if (!config.dayHud) {
			return;
		}
		long now = millis();
		float dt = lastFrame == 0 ? 0.016F : Math.min(0.1F, (now - lastFrame) / 1000.0F);
		lastFrame = now;
		float target = state.hordeLeft() >= 0 ? 1.0F : state.pressure();
		meter = meter < 0 ? target : meter + (target - meter) * Math.min(1.0F, dt * 3.0F);

		float announce = announcementProgress();
		if (announce >= 1.0F) {
			announceStart = -1;
			announce = -1;
		}
		panel(g, mc.font, day, Threat.hour(clock), state, announce);
		if (announce >= 0) {
			announcement(g, mc.font, state, announce);
		}
	}

	// ------------------------------------------------------------------ the corner panel

	private static void panel(GuiGraphicsExtractor g, Font font, long day, double hour, HudState state, float announce) {
		float pulse = state.alarm() > 0.05F ? 0.5F + 0.5F * Mth.sin(millis() / 180.0F) : 0.0F;
		int accent = meterColor(meter, state.alarm(), pulse);
		// A battered steel plate taped to the corner of your view, rusting and smeared with dried blood.
		int d = HudArt.DENSITY;
		g.blit(RenderPipelines.GUI_TEXTURED, HudArt.DAY_PANEL, X - MARGIN, Y - MARGIN, 0, 0, W + 2 * MARGIN, H + 2 * MARGIN,
			(W + 2 * MARGIN) * d, (H + 2 * MARGIN) * d, (W + 2 * MARGIN) * d, (H + 2 * MARGIN) * d);

		// Sun by day, a red sun at dusk and dawn, the moon at night; a skull when it's deadly out there or a horde is on you.
		boolean horde = state.hordeLeft() >= 0;
		if (horde || meter >= 0.9F) {
			HudArt.skull(g, X + 8, Y + 6);
		} else {
			int icon = hour >= 7.0 && hour < 17.5 ? 0 : (hour >= 17.5 && hour < 20.0) || (hour >= 5.0 && hour < 7.0) ? 1 : 2;
			g.blit(RenderPipelines.GUI_TEXTURED, ICONS, X + 8, Y + 6, icon * 9, 0, 9, 9, 27, 9);
		}

		// The day, stamped on: it pops when the announcement lands in the panel.
		String dayText = "DAY " + day;
		float pop = announce > 0.85F ? 1.0F + 0.35F * Mth.sin((announce - 0.85F) / 0.15F * Mth.PI) : 1.0F;
		boolean hidden = announce >= 0 && announce < 0.85F && !announceIntro;
		if (!hidden) {
			g.pose().pushMatrix();
			g.pose().translate(X + 21, Y + 11);
			g.pose().scale(pop, pop);
			HudArt.stamped(g, font, Component.literal(dayText).withStyle(ChatFormatting.BOLD), 0, -4, HudArt.BONE);
			g.pose().popMatrix();
		}
		int minutes = (int) Math.floor((hour - Math.floor(hour)) * 60) / 10 * 10;
		String time = String.format(Locale.ROOT, "%02d:%02d", (int) Math.floor(hour), minutes);
		// On a horde day the clock turns red: it's counting down to 22:00.
		boolean hordeDay = state.hordeIn() == 0;
		int timeColor = hordeDay ? (state.hordeLeft() >= 0 && pulse(400) > 0.5F ? 0xFFFF5040 : 0xFFD03030) : HudArt.AMBER;
		HudArt.stamped(g, font, Component.literal(time), X + W - 8 - font.width(time), Y + 7, timeColor);

		// The threat meter: a row of warning lights, how many may be around you now against tonight's full amount.
		int bx = X + 8;
		int by = Y + 20;
		float lit = Mth.clamp(meter, 0.0F, 1.0F) * CELLS;
		for (int i = 0; i < CELLS; i++) {
			int cx = bx + i * (CELL_W + 1);
			g.fill(cx, by, cx + CELL_W, by + 5, 0xFF120E0C);
			g.fill(cx, by + 4, cx + CELL_W, by + 5, 0x30FFFFFF);
			float fill = Mth.clamp(lit - i, 0.0F, 1.0F);
			if (fill > 0) {
				int on = fill >= 1.0F ? accent : (accent & 0x00FFFFFF) | (int) (fill * 200 + 55) << 24;
				g.fill(cx, by, cx + CELL_W, by + 4, on);
				g.fill(cx, by, cx + CELL_W, by + 1, 0x50FFFFFF);
			}
		}
		if (meter > 1.0F && pulse(300) > 0.4F) {
			// Noise has pushed it past a normal night: the last light burns.
			int cx = bx + (CELLS - 1) * (CELL_W + 1);
			g.fill(cx - 1, by - 1, cx + CELL_W + 1, by + 6, 0xFFFF5040);
		}
		String word = horde ? "HORDE " + state.hordeLeft() : word(meter).toUpperCase(Locale.ROOT);
		int wordColor = horde ? (pulse(300) > 0.5F ? 0xFFFF5040 : 0xFFB02020) : accent | 0xFF000000;
		HudArt.stamped(g, font, Component.literal(word), X + W - 8 - font.width(word), Y + 19, wordColor);
	}

	private static float pulse(float period) {
		return 0.5F + 0.5F * Mth.sin(millis() / period * Mth.TWO_PI);
	}

	/** Green when it's quiet, through amber, to red; brighter in pulses while noise stirs them up. */
	private static int meterColor(float pressure, float alarm, float pulse) {
		float p = Mth.clamp((pressure - 0.25F) / 0.75F, 0.0F, 1.0F);
		int r;
		int gr;
		int b;
		if (p < 0.5F) {
			float t = p / 0.5F;
			r = (int) Mth.lerp(t, 110, 230);
			gr = (int) Mth.lerp(t, 190, 170);
			b = (int) Mth.lerp(t, 90, 60);
		} else {
			float t = (p - 0.5F) / 0.5F;
			r = (int) Mth.lerp(t, 230, 210);
			gr = (int) Mth.lerp(t, 170, 40);
			b = (int) Mth.lerp(t, 60, 40);
		}
		if (alarm > 0.05F) {
			r = (int) Mth.lerp(pulse * 0.6F, r, 255);
			gr = (int) Mth.lerp(pulse * 0.6F, gr, 70);
			b = (int) Mth.lerp(pulse * 0.6F, b, 60);
		}
		return 0xFF000000 | r << 16 | gr << 8 | b;
	}

	private static String word(float pressure) {
		return pressure < 0.36F ? "Calm" : pressure < 0.6F ? "Uneasy" : pressure < 0.9F ? "Danger" : "Deadly";
	}

	private static String line(int tier) {
		return DayTracker.DAY_MESSAGES[Mth.clamp(tier, 0, DayTracker.DAY_MESSAGES.length - 1)];
	}

	// ------------------------------------------------------------------ the announcement

	/**
	 * "DAY 7" fades in large in the middle of the screen, letters drawing together, over a dark band
	 * with the day's line underneath; it holds, then shrinks and flies into the corner panel.
	 */
	private static void announcement(GuiGraphicsExtractor g, Font font, HudState state, float progress) {
		float total = duration();
		float t = progress * total;
		float inEnd = 650;
		float flyStart = total - 900;
		float appear = ease(Mth.clamp(t / inEnd, 0, 1));
		float fly = ease(Mth.clamp((t - flyStart) / 900, 0, 1));
		int cx = g.guiWidth() / 2;
		int cy = g.guiHeight() / 3;

		// The dark band behind it.
		float band = appear * (1 - fly);
		if (band > 0.01F) {
			int a = (int) (130 * band);
			g.fillGradient(0, cy - 40, g.guiWidth(), cy, 0, a << 24);
			g.fillGradient(0, cy, g.guiWidth(), cy + 52, a << 24, 0);
		}

		String title = "DAY " + announceDay;
		int color = announceHarder || state.hordeIn() == 0 ? 0xD03030 : 0xE8DCC6;
		float spacing = Mth.lerp(appear, 6.0F, 1.5F);
		float scale = Mth.lerp(fly, Mth.lerp(appear, 3.3F, 2.8F), 1.0F);
		// Where it flies to: the day text in the panel.
		float tx = Mth.lerp(fly, cx, X + 21 + font.width(Component.literal(title).withStyle(ChatFormatting.BOLD)) / 2.0F);
		float ty = Mth.lerp(fly, cy - 6, Y + 11);
		// It sputters on like a failing light before it holds.
		float alpha = appear * (1 - fly * 0.7F) * flicker(t, inEnd + 400);
		float textWidth = 0;
		for (char c : title.toCharArray()) {
			textWidth += advance(font, c, spacing);
		}
		g.pose().pushMatrix();
		g.pose().translate(tx, ty);
		g.pose().scale(scale, scale);
		float x = -textWidth / 2.0F;
		for (char c : title.toCharArray()) {
			String s = String.valueOf(c);
			g.pose().pushMatrix();
			g.pose().translate(x, -4.0F);
			g.text(font, s, 0, 0, argb(alpha, color), true);
			g.pose().popMatrix();
			x += advance(font, c, spacing);
		}
		g.pose().popMatrix();

		// A ragged stroke of blood drawn out under it, then how long you've lasted and the day's line.
		float rest = appear * (1 - fly);
		if (rest > 0.01F) {
			float reach = ease(Mth.clamp((t - 200) / 600, 0, 1)) * (1 - fly);
			bloodStroke(g, cx, cy + 9, (int) (78 * reach), rest);
			float sub = ease(Mth.clamp((t - 350) / 600, 0, 1)) * (1 - fly);
			int lineY = cy + 17;
			if (announceDay > 1) {
				long nights = announceDay - 1;
				String survived = nights + (nights == 1 ? " NIGHT SURVIVED" : " NIGHTS SURVIVED");
				g.text(font, Component.literal(survived).withStyle(ChatFormatting.BOLD), cx - font.width(Component.literal(survived)
					.withStyle(ChatFormatting.BOLD)) / 2, lineY, argb(sub, 0xB8433A), true);
				lineY += 11;
			}
			if (!announceIntro || announceDay > 1) {
				String text = line(DayTracker.getTierIndex(announceDay));
				g.text(font, Component.literal(text).withStyle(ChatFormatting.ITALIC), cx - font.width(text) / 2, lineY, argb(sub, 0xB8B0A4), true);
				lineY += 12;
			}
			// The horde night countdown.
			String horde = state.hordeIn() == 0 ? "Horde night tonight." : state.hordeIn() > 0 && state.hordeIn() <= 3
				? "Horde night in " + state.hordeIn() + (state.hordeIn() == 1 ? " day." : " days.") : null;
			if (horde != null) {
				g.text(font, Component.literal(horde).withStyle(ChatFormatting.BOLD), cx - font.width(horde) / 2 - 3, lineY,
					argb(sub, state.hordeIn() == 0 ? 0xE03030 : 0xC07060), true);
			}
		}
	}

	/** A dried-blood brush stroke, half-width {@code half}, ragged at its edges and thinning out at the ends. */
	private static void bloodStroke(GuiGraphicsExtractor g, int cx, int y, int half, float alpha) {
		if (half <= 0) {
			return;
		}
		int dark = argb(alpha * 0.9F, announceHarder ? 0x7A0C0A : 0x5C1210);
		int wet = argb(alpha * 0.85F, announceHarder ? 0xB01A14 : 0x8A1E18);
		for (int row = -1; row <= 2; row++) {
			// Each row of the stroke stops short by a ragged, fixed amount, more so at the edges.
			int trimLeft = (int) (hash(row * 31 + 7) * (row == 0 || row == 1 ? 6 : 22));
			int trimRight = (int) (hash(row * 17 + 3) * (row == 0 || row == 1 ? 6 : 22));
			int x0 = cx - half + Math.min(trimLeft, half);
			int x1 = cx + half - Math.min(trimRight, half);
			if (x1 > x0) {
				g.fill(x0, y + row, x1, y + row + 1, row == 0 ? wet : dark);
			}
		}
		// A few spatters off the ends.
		for (int i = 0; i < 6; i++) {
			int sx = cx + (int) ((hash(i * 13 + 1) * 2 - 1) * (half + 8));
			int sy = y - 3 + (int) (hash(i * 7 + 5) * 7);
			if (Math.abs(sx - cx) <= half + 8) {
				g.fill(sx, sy, sx + 1 + (i % 2), sy + 1, dark);
			}
		}
	}

	/** Flickers between dim and full for the first {@code until} milliseconds, like a light on its last legs. */
	private static float flicker(float t, float until) {
		if (t >= until) {
			return 1.0F;
		}
		float n = hash((int) (t / 55.0F) + (int) announceDay * 101);
		return n < 0.35F ? 0.2F + n : 1.0F;
	}

	private static float hash(int i) {
		int h = i * 374761393 + 668265263;
		h = (h ^ (h >>> 13)) * 1274126177;
		return ((h ^ (h >>> 16)) & 0xFFFF) / 65535.0F;
	}

	/** How far a letter moves the pen: the gap between letters widens, the space between words doesn't. */
	private static float advance(Font font, char c, float spacing) {
		return c == ' ' ? font.width(" ") : font.width(String.valueOf(c)) + spacing;
	}

	private static int argb(float alpha, int rgb) {
		int a = Mth.clamp((int) (alpha * 255), 0, 255);
		// Fully transparent text is still drawn by some paths: keep a floor of 4 and skip the rest.
		return Math.max(a, 4) << 24 | (rgb & 0xFFFFFF);
	}

	private static float ease(float t) {
		return t * t * (3 - 2 * t);
	}
}
