package dev.stray.client.util;

import dev.stray.client.render.GuiDraw;
import net.minecraft.client.gui.Font;

/** Cutting labels and text-field contents down to the width they have on screen. */
public final class TextFit {
	private TextFit() {
	}

	/** The label cut to {@code maxWidth} in the small font, ending in ".." when something was cut. */
	public static String small(Font font, String value, int maxWidth) {
		if (GuiDraw.smallWidth(font, value) <= maxWidth) {
			return value;
		}
		String trimmed = value;
		while (trimmed.length() > 1 && GuiDraw.smallWidth(font, trimmed + "..") > maxWidth) {
			trimmed = trimmed.substring(0, trimmed.length() - 1);
		}
		return trimmed + "..";
	}
}
