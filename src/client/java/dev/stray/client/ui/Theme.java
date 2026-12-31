package dev.stray.client.ui;

import dev.stray.client.config.StrayConfig;

public final class Theme {
	public static int ACCENT = 0xFF2FB5FF;
	public static int ACCENT_DIM = 0xFF1A6FA8;
	public static int WINDOW = 0xFF0B0E14;
	public static int WINDOW_SOLID = 0xFF0B0E14;
	public static int SHEET = 0xEB0B0E14;
	public static int CARD = 0xFF12151C;
	public static int CARD_HOVER = 0xFF171B24;
	public static int LINE = 0xFF1C2430;
	public static int TRACK = 0xFF1A222C;
	public static int PANEL = 0xFF0B1118;
	public static int HUD_WINDOW = 0xFF0B0E14;
	public static int HUD_LINE = 0xFF1C2430;
	/** HUD line before accent outlines recolor it. */
	public static int HUD_LINE_NEUTRAL = 0xFF1C2430;
	public static int HUD_TRACK = 0xFF1A222C;
	public static int HUD_CARD = 0xFF12151C;
	public static int HUD_CARD_HOVER = 0xFF171B24;
	public static int TEXT = 0xFFF2F4F7;
	public static int MUTED = 0xFF8A9AAB;
	public static int HEADER = 0xFFC4CED8;
	public static int OFF = 0xFF3D4A58;
	public static int DANGER = 0xFFE8B86D;
	public static int WARN = 0xFFF5C16C;

	private Theme() {
	}

	/** Stray: near-black, hairlines, warm off-white text, the chosen accent. */
	public static void refresh() {
		StrayConfig config = StrayConfig.get();
		int accent = SignatureLook.accent();
		int hudA = Math.round(StrayConfig.clamp(config.hudOpacity, 0.20f, 1f) * 255);
		ACCENT = accent;
		ACCENT_DIM = withAlpha(accent, 0x66);
		WINDOW = withAlpha(SignatureLook.BG, 0xF5);
		WINDOW_SOLID = SignatureLook.BG;
		SHEET = SignatureLook.RAISED;
		CARD = SignatureLook.RAISED;
		CARD_HOVER = SignatureLook.PICKED;
		LINE = SignatureLook.LINE;
		TRACK = SignatureLook.TRACK;
		PANEL = 0xFF0A0A0A;
		HUD_WINDOW = withAlpha(SignatureLook.BG, hudA);
		HUD_LINE = SignatureLook.LINE;
		HUD_LINE_NEUTRAL = SignatureLook.LINE;
		HUD_TRACK = SignatureLook.TRACK;
		HUD_CARD = SignatureLook.RAISED;
		HUD_CARD_HOVER = SignatureLook.PICKED;
		TEXT = SignatureLook.TEXT;
		MUTED = SignatureLook.MUTED;
		HEADER = SignatureLook.TEXT;
		OFF = SignatureLook.FAINT;
		ShadowLook.look();
		if (config.accentOutlines) {
			LINE = withAlpha(accent, Math.max(LINE >>> 24, 150));
			HUD_LINE = withAlpha(accent, Math.max(HUD_LINE >>> 24, 150));
		}
	}

	public static int withAlpha(int color, int alpha) {
		return (alpha << 24) | (color & 0x00FFFFFF);
	}

	public static int mix(int fromRgb, int toRgb, float t) {
		t = StrayConfig.clamp(t, 0f, 1f);
		int r = lerp((fromRgb >> 16) & 0xFF, (toRgb >> 16) & 0xFF, t);
		int g = lerp((fromRgb >> 8) & 0xFF, (toRgb >> 8) & 0xFF, t);
		int b = lerp(fromRgb & 0xFF, toRgb & 0xFF, t);
		return (r << 16) | (g << 8) | b;
	}

	private static int lerp(int from, int to, float t) {
		return Math.round(from + (to - from) * t);
	}
}
