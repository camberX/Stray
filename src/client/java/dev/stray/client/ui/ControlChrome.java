package dev.stray.client.ui;

import dev.stray.client.config.StrayConfig;
import dev.stray.client.render.GuiDraw;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.entity.player.PlayerSkin;

/**
 * Apple Control Center / visionOS glass tokens for the optional click-GUI design.
 */
public final class ControlChrome {
	public static final int TRACK = 0x59FFFFFF;
	public static final int KNOB = 0xFFFFFFFF;
	public static final float WINDOW_R = 24f;
	public static final float RAIL_W = 56f;

	private ControlChrome() {
	}

	public static int paneRgb() {
		int rgb = StrayConfig.get().controlPaneRgb & 0xFFFFFF;
		return rgb == 0 ? 0x181818 : rgb;
	}

	public static float paneOpacity() {
		return StrayConfig.clamp(StrayConfig.get().controlPaneOpacity, 0.12f, 0.78f);
	}

	public static boolean darkText() {
		int rgb = paneRgb();
		int r = (rgb >> 16) & 0xFF;
		int g = (rgb >> 8) & 0xFF;
		int b = rgb & 0xFF;
		return (r * 0.30f + g * 0.59f + b * 0.11f) > 140f;
	}

	public static int cardText() {
		return ShadowLook.TEXT;
	}

	public static int cardMuted() {
		return ShadowLook.MUTED;
	}

	public static int accent() {
		return Theme.ACCENT;
	}

	public static int searchFill() {
		int rgb = Theme.mix(paneRgb(), darkText() ? 0x000000 : 0xFFFFFF, 0.16f);
		return Theme.withAlpha(rgb, Math.round(Math.min(0.70f, paneOpacity() + 0.18f) * 255f));
	}

	public static void face(GuiGraphicsExtractor graphics, float x, float y, float size, PlayerSkin skin) {
		int alpha = Math.round(paneOpacity() * 255f);
		if (skin == null || skin.body() == null) {
			GuiDraw.circle(graphics, x + size * 0.5f, y + size * 0.5f, size * 0.5f, Theme.withAlpha(paneRgb(), Math.min(255, alpha + 48)));
		} else {
			GuiDraw.face(graphics, skin.body().texturePath(), x, y, size, Theme.withAlpha(paneRgb(), alpha));
		}
	}

	public static void slider(GuiGraphicsExtractor graphics, float x, float y, float w, float h, float t) {
		GuiDraw.pill(graphics, x, y, w, h, TRACK);
		GuiDraw.pill(graphics, x, y, Math.max(h, w * t), h, accent());
		GuiDraw.circle(graphics, x + w * t, y + h * 0.5f, h * 0.72f, KNOB);
	}
}
