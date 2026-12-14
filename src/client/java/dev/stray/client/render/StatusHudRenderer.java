package dev.stray.client.render;

import dev.stray.client.ui.Theme;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.util.Mth;

public final class StatusHudRenderer {
	public static final float BAR_W = 81;
	public static final float BAR_H = 12;
	public static final float XP_H = 8;
	public static final float XP_BOX_H = 18;

	private StatusHudRenderer() {
	}

	public static float xpWidth() {
		return HotbarHudRenderer.WIDTH;
	}

	public static void extractExperienceLevel(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker) {
		// Level is drawn with the XP bar so both stay in one editor box.
	}

	private static void bar(GuiGraphicsExtractor graphics, Font font, float x, float y, String label, String value, float t, int fill) {
		t = Mth.clamp(t, 0f, 1f);
		HudChrome.panel(graphics, x, y, BAR_W, BAR_H, 4, Theme.WINDOW, Theme.LINE);
		if (t > 0.01f) {
			HudChrome.rounded(graphics, x + 1, y + 1, Math.max(2f, (BAR_W - 2f) * t), BAR_H - 2, 3, fill);
		}
		GuiDraw.small(graphics, font, label, x + 4, y + 2, Theme.TEXT);
		GuiDraw.small(graphics, font, value, x + BAR_W - 4 - GuiDraw.smallWidth(font, value), y + 2, Theme.TEXT);
	}

	private static String format(float value) {
		if (Math.abs(value - Math.round(value)) < 0.05f) {
			return Integer.toString(Math.round(value));
		}
		return String.format(java.util.Locale.ROOT, "%.1f", value);
	}
}
