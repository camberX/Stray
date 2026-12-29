package dev.stray.client.ui;

import dev.stray.client.render.GuiDraw;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

/**
 * Shared look of the wardrobe, loadouts and profile viewer windows, in the main menu's
 * Stray look: a solid window with the accent along its top edge, raised chips with
 * hairlines, an accent edge on the primary button and a dock of slot tiles.
 */
final class StageUi {
	static final int TEXT = SignatureLook.TEXT;
	static final int MUTED = SignatureLook.MUTED;
	static final int FAINT = SignatureLook.FAINT;
	static final int DOT = 0xFF3DDC84;
	static int CHIP = SignatureLook.RAISED;
	static int CHIP_HOVER = SignatureLook.PICKED;
	static int TILE_SEL = SignatureLook.PICKED;
	static float R = SignatureLook.WINDOW_R;
	/** Corners of chips, buttons and tiles. */
	static float CONTROL_R = SignatureLook.CONTROL_R;

	private StageUi() {
	}

	/** Follows the theme (SignatureLook.sync). */
	static void refresh() {
		CHIP = SignatureLook.RAISED;
		CHIP_HOVER = SignatureLook.PICKED;
		TILE_SEL = SignatureLook.PICKED;
		R = SignatureLook.WINDOW_R;
		CONTROL_R = SignatureLook.CONTROL_R;
	}

	/** The window: the main menu's window, the accent along its top edge. */
	static void window(GuiGraphicsExtractor graphics, float x, float y, float w, float h, float appear) {
		SignatureLook.window(graphics, x, y, w, h, appear);
	}

	private static void panel(GuiGraphicsExtractor graphics, float x, float y, float w, float h, float r, float appear) {
		if (appear <= 0.01f) {
			return;
		}
		ShadowLook.shadow(graphics, x, y, w, h, r, 18, Math.round(0x90 * appear));
		SignatureLook.glassBackdrop(graphics, x, y, w, h, r, appear);
		GuiDraw.roundedFine(graphics, x, y, w, h, r, fade(SignatureLook.glassFill(SignatureLook.BG), appear));
		GuiDraw.hairline(graphics, x, y, w, h, r, fade(SignatureLook.LINE, appear));
	}

	/** A soft oval glow with a darker contact shadow under the model's feet. */
	static void floor(GuiGraphicsExtractor graphics, float cx, float cy, float radius) {
		graphics.pose().pushMatrix();
		graphics.pose().translate(cx, cy);
		graphics.pose().scale(1f, 0.26f);
		for (int i = 6; i >= 1; i--) {
			float r = radius * i / 6f;
			GuiDraw.circle(graphics, 0, 0, r, (Math.round(0x10 * (7 - i) / 6f) << 24) | (SignatureLook.accent() & 0xFFFFFF));
		}
		GuiDraw.circle(graphics, 0, 0, radius * 0.42f, 0x55000000);
		GuiDraw.circle(graphics, 0, 0, radius * 0.28f, 0x40000000);
		graphics.pose().popMatrix();
	}

	static void dot(GuiGraphicsExtractor graphics, float cx, float cy) {
		GuiDraw.circle(graphics, cx, cy, 3.2f, 0x333DDC84);
		GuiDraw.circle(graphics, cx, cy, 1.8f, DOT);
	}

	static void label(GuiGraphicsExtractor graphics, Font font, String text, float x, float y, int color) {
		GuiDraw.small(graphics, font, text, x, y, color);
	}

	static int labelWidth(Font font, String text) {
		return GuiDraw.smallWidth(font, text);
	}

	/** Big set or loadout name. */
	static void title(GuiGraphicsExtractor graphics, Font font, Component text, float x, float y, float maxW) {
		float scale = 1.6f;
		float tw = font.width(text) * scale;
		if (tw > maxW) {
			scale = Math.max(1.25f, maxW / Math.max(1f, font.width(text)));
		}
		GuiDraw.text(graphics, font, text, x, y, scale, TEXT, false);
	}

	/** A button in the main menu's look (the primary one with an accent edge); returns its width. */
	static float pill(
		GuiGraphicsExtractor graphics,
		Font font,
		float x,
		float y,
		String label,
		String key,
		boolean primary,
		boolean hover
	) {
		float h = 16f;
		float lw = GuiDraw.menuWidth(font, label);
		float kw = key == null ? 0f : GuiDraw.smallWidth(font, key) + 6f;
		float w = 14f + lw + (key == null ? 0f : kw + 5f) + 14f;
		int ink = primary || hover ? TEXT : SignatureLook.SOFT;
		float[] b = GuiDraw.snap(graphics, x, y, w, h);
		GuiDraw.roundedFine(graphics, b[0], b[1], b[2], b[3], CONTROL_R, hover ? CHIP_HOVER : CHIP);
		GuiDraw.hairline(graphics, b[0], b[1], b[2], b[3], CONTROL_R, primary ? SignatureLook.accent() : hover ? SignatureLook.LINE_HOT : SignatureLook.LINE);
		GuiDraw.menu(graphics, font, label, x + 14f, GuiDraw.middle(y, h), ink);
		if (key != null) {
			float kx = x + 14f + lw + 5f;
			GuiDraw.roundedFine(graphics, kx, y + 3f, kw, 10f, 2f, SignatureLook.PICKED);
			GuiDraw.small(graphics, font, key, kx + 3f, y + 4.5f, ink);
		}
		return w;
	}

	static float pillWidth(Font font, String label, String key) {
		float lw = GuiDraw.menuWidth(font, label);
		float kw = key == null ? 0f : GuiDraw.smallWidth(font, key) + 6f;
		return 14f + lw + (key == null ? 0f : kw + 5f) + 14f;
	}

	static void chip(GuiGraphicsExtractor graphics, float x, float y, float w, float h, boolean hover) {
		SignatureLook.control(graphics, x, y, w, h, hover, false);
	}

	static void well(GuiGraphicsExtractor graphics, float x, float y, float size, boolean hover) {
		SignatureLook.control(graphics, x, y, size, size, hover, false);
	}

	/** The floating dock bar behind the slot tiles. */
	static void dock(GuiGraphicsExtractor graphics, float x, float y, float w, float h) {
		panel(graphics, x, y, w, h, R, 1f);
	}

	static void tile(GuiGraphicsExtractor graphics, float x, float y, float size, boolean selected, boolean hover) {
		if (selected) {
			SignatureLook.control(graphics, x, y, size, size, false, true);
		} else if (hover) {
			GuiDraw.roundedFine(graphics, x, y, size, size, CONTROL_R, CHIP_HOVER);
		}
	}

	static int fade(int argb, float t) {
		int a = Math.round((argb >>> 24) * Math.max(0f, Math.min(1f, t)));
		return (a << 24) | (argb & 0xFFFFFF);
	}
}
