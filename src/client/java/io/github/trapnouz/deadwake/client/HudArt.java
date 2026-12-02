package io.github.trapnouz.deadwake.client;

import io.github.trapnouz.deadwake.Deadwake;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

/**
 * The HUD's look: battered steel plates, duct tape and dried blood, painted by
 * tools/generate_hud_art.py at twice the GUI's pixel density.
 */
public final class HudArt {
	public static final Identifier DAY_PANEL = Deadwake.id("textures/gui/hud/day_panel.png");
	public static final Identifier PLATE = Deadwake.id("textures/gui/hud/plate.png");
	public static final Identifier TAPE = Deadwake.id("textures/gui/hud/tape.png");
	public static final Identifier SKULL = Deadwake.id("textures/gui/hud/skull.png");
	public static final Identifier VIGNETTE = Deadwake.id("textures/gui/hud/vignette.png");

	/** Texture pixels per GUI pixel. */
	public static final int DENSITY = 2;
	/** The plate texture's size and the width of its rim (GUI pixels): the rim is drawn as is, the rest tiled. */
	private static final int PLATE_SIZE = 32;
	private static final int RIM = 6;
	/** The text colours: old bone, rust and dried blood. */
	public static final int BONE = 0xFFE8DCC6;
	public static final int AMBER = 0xFFCDB27E;
	public static final int DRIED_BLOOD = 0xFF5C0E0C;
	public static final int FRESH_BLOOD = 0xFFD83A2E;

	private HudArt() {
	}

	/** A steel plate of any size: its corners (with their screws) and rim as painted, its middle tiled. */
	public static void plate(GuiGraphicsExtractor g, int x, int y, int w, int h) {
		int inner = PLATE_SIZE - 2 * RIM;
		int far = PLATE_SIZE - RIM;
		piece(g, x, y, 0, 0, RIM, RIM);
		piece(g, x + w - RIM, y, far, 0, RIM, RIM);
		piece(g, x, y + h - RIM, 0, far, RIM, RIM);
		piece(g, x + w - RIM, y + h - RIM, far, far, RIM, RIM);
		for (int ex = RIM; ex < w - RIM; ex += inner) {
			int ew = Math.min(inner, w - RIM - ex);
			piece(g, x + ex, y, RIM, 0, ew, RIM);
			piece(g, x + ex, y + h - RIM, RIM, far, ew, RIM);
			for (int ey = RIM; ey < h - RIM; ey += inner) {
				piece(g, x + ex, y + ey, RIM, RIM, ew, Math.min(inner, h - RIM - ey));
			}
		}
		for (int ey = RIM; ey < h - RIM; ey += inner) {
			int eh = Math.min(inner, h - RIM - ey);
			piece(g, x, y + ey, 0, RIM, RIM, eh);
			piece(g, x + w - RIM, y + ey, far, RIM, RIM, eh);
		}
	}

	private static void piece(GuiGraphicsExtractor g, int x, int y, int u, int v, int w, int h) {
		if (w > 0 && h > 0) {
			g.blit(RenderPipelines.GUI_TEXTURED, PLATE, x, y, u * DENSITY, v * DENSITY, w, h, w * DENSITY, h * DENSITY,
				PLATE_SIZE * DENSITY, PLATE_SIZE * DENSITY);
		}
	}

	/** A strip of duct tape (22 by 7), turned by this many degrees about its middle. */
	public static void tape(GuiGraphicsExtractor g, float cx, float cy, float degrees) {
		g.pose().pushMatrix();
		g.pose().translate(cx, cy);
		g.pose().rotate((float) Math.toRadians(degrees));
		g.blit(RenderPipelines.GUI_TEXTURED, TAPE, -11, -3, 0, 0, 22, 7, 44, 14, 44, 14);
		g.pose().popMatrix();
	}

	public static void skull(GuiGraphicsExtractor g, int x, int y) {
		g.blit(RenderPipelines.GUI_TEXTURED, SKULL, x, y, 0, 0, 9, 9, 9, 9);
	}

	/** Text stamped on the plate: a dark, blood-brown shadow under it rather than the usual black. */
	public static void stamped(GuiGraphicsExtractor g, Font font, Component text, int x, int y, int color) {
		g.text(font, text, x + 1, y + 1, DRIED_BLOOD, false);
		g.text(font, text, x, y, color, false);
	}
}
