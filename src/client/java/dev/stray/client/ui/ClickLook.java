package dev.stray.client.ui;

import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * Shared click-GUI chrome: a black hairline around a flat fill.
 * Hover and focus pass the accent as the outline and pick up the accent wash.
 */
public final class ClickLook {
	public static final int OUTLINE = 0xFF000000;
	public static final int FILL = 0x88000000;
	public static final int PANEL = 0x99000000;

	private ClickLook() {
	}

	public static void panel(GuiGraphicsExtractor graphics, float x, float y, float w, float h, float radius, int fill, int outline) {
		shadowBox(graphics, x, y, w, h, accentOutline(outline));
	}

	/**
	 * Black fill with an accent stroke. For screens outside the click GUI.
	 * The click GUI itself keeps the accent fill and black outline.
	 */
	public static void outside(GuiGraphicsExtractor graphics, float x, float y, float w, float h, float radius, int fill, int outline) {
		solid(graphics, x, y, w, h, fill, accentOutline(outline) ? Theme.ACCENT : OUTLINE);
	}

	/** Flat fill with a real stroke. Does not turn an accent outline into a fill. */
	public static void solid(GuiGraphicsExtractor graphics, float x, float y, float w, float h, int fill, int stroke) {
		shadowBox(graphics, x, y, w, h, (stroke & 0xFFFFFF) != 0);
	}

	/** Slots and small controls become cards, anything bigger a frosted window. */
	private static void shadowBox(GuiGraphicsExtractor graphics, float x, float y, float w, float h, boolean hover) {
		if (w < 2f || h < 2f) {
			return;
		}
		float shortSide = Math.min(w, h);
		float longSide = Math.max(w, h);
		boolean slot = shortSide <= 20f && longSide <= shortSide * 1.25f;
		boolean widget = !slot && h <= 24f;
		if (slot || widget) {
			SignatureLook.control(graphics, x, y, w, h, hover, false);
		} else {
			SignatureLook.window(graphics, x, y, w, h, 1f);
		}
	}

	private static boolean accentOutline(int outline) {
		return (outline & 0xFFFFFF) == (Theme.ACCENT & 0xFFFFFF);
	}
}
