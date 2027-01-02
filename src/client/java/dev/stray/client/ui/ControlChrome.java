package dev.stray.client.ui;

import dev.stray.client.config.StrayConfig;
import dev.stray.client.render.GuiDraw;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.ClientAsset;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.PlayerSkin;

/**
 * Apple Control Center / visionOS glass tokens for the optional click-GUI design.
 */
public final class ControlChrome {
	public static final int TEXT = 0xFF1C1C1E;
	public static final int MUTED = 0x991C1C1E;
	public static final int TRACK = 0x59FFFFFF;
	public static final int KNOB = 0xFFFFFFFF;
	public static final float WINDOW_R = 24f;
	public static final float RAIL_W = 56f;

	private ControlChrome() {
	}

	public static int hudFill() {
		float hud = StrayConfig.clamp(StrayConfig.get().hudOpacity, 0.20f, 1f);
		return Theme.withAlpha(paneRgb(), Math.round(paneOpacity() * hud * 255f));
	}

	public static int paneRgb() {
		int rgb = StrayConfig.get().controlPaneRgb & 0xFFFFFF;
		return rgb == 0 ? 0x181818 : rgb;
	}

	public static int pillRgb() {
		int rgb = StrayConfig.get().controlPillRgb & 0xFFFFFF;
		return rgb == 0 ? 0x808080 : rgb;
	}

	public static float paneOpacity() {
		return StrayConfig.clamp(StrayConfig.get().controlPaneOpacity, 0.12f, 0.78f);
	}

	public static float pillOpacity() {
		return StrayConfig.clamp(StrayConfig.get().controlPillOpacity, 0.12f, 0.78f);
	}

	public static boolean darkText() {
		return darkText(paneRgb());
	}

	private static boolean darkText(int rgb) {
		int r = (rgb >> 16) & 0xFF;
		int g = (rgb >> 8) & 0xFF;
		int b = rgb & 0xFF;
		return (r * 0.30f + g * 0.59f + b * 0.11f) > 140f;
	}

	public static int text() {
		return ShadowLook.TEXT;
	}

	public static int muted() {
		return ShadowLook.MUTED;
	}

	public static int cardText() {
		return ShadowLook.TEXT;
	}

	public static int cardMuted() {
		return ShadowLook.MUTED;
	}

	public static int windowFill() {
		return Theme.withAlpha(paneRgb(), Math.round(paneOpacity() * 255f));
	}

	public static int cardFill() {
		return Theme.withAlpha(pillRgb(), pillAlpha());
	}

	public static int accent() {
		return Theme.ACCENT;
	}

	private static int pillAlpha() {
		return Math.round(pillOpacity() * 255f);
	}

	public static int searchFill() {
		int rgb = darkText()
			? Theme.mix(paneRgb(), 0x000000, 0.16f)
			: Theme.mix(paneRgb(), 0xFFFFFF, 0.16f);
		return Theme.withAlpha(rgb, Math.round(Math.min(0.70f, paneOpacity() + 0.18f) * 255f));
	}

	public static int clipFill() {
		return Theme.withAlpha(paneRgb(), Math.min(255, Math.round(paneOpacity() * 255f) + 48));
	}

	public static void face(GuiGraphicsExtractor graphics, float x, float y, float size, PlayerSkin skin) {
		Identifier id = faceTexture(skin);
		if (id == null) {
			GuiDraw.circle(graphics, x + size * 0.5f, y + size * 0.5f, size * 0.5f, clipFill());
			return;
		}
		if (GuiDraw.circleBlit(graphics, id, x, y, size, 8f, 8f, 8, 8, 64, 64)) {
			GuiDraw.circleBlit(graphics, id, x, y, size, 40f, 8f, 8, 8, 64, 64);
			return;
		}
		GuiDraw.blit(graphics, id, x, y, size, size, 8f, 8f, 8, 8, 64, 64);
		GuiDraw.blit(graphics, id, x, y, size, size, 40f, 8f, 8, 8, 64, 64);
		GuiDraw.circleClip(graphics, x, y, size, windowFill());
	}

	private static Identifier faceTexture(PlayerSkin skin) {
		if (skin == null || skin.body() == null) {
			return null;
		}
		ClientAsset.Texture body = skin.body();
		return body.texturePath();
	}

	public static void slider(GuiGraphicsExtractor graphics, float x, float y, float w, float h, float t) {
		GuiDraw.pill(graphics, x, y, w, h, TRACK);
		GuiDraw.pill(graphics, x, y, Math.max(h, w * t), h, accent());
		GuiDraw.circle(graphics, x + w * t, y + h * 0.5f, h * 0.72f, KNOB);
	}
}
