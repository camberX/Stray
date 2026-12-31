package dev.stray.client.render;

import dev.stray.client.ui.SignatureLook;
import dev.stray.client.ui.Theme;
import dev.stray.client.util.Text;
import dev.stray.client.config.StrayConfig;
import dev.stray.client.ui.MenuFont;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class WatermarkRenderer {
	public static final float HEIGHT = 18;

	private WatermarkRenderer() {
	}

	public static float occupiedHeight() {
		return StrayConfig.get().watermarkEnabled ? HEIGHT * HudLayout.scale(HudLayout.Id.WATERMARK) + 8 : 0;
	}

	static void extract(GuiGraphicsExtractor graphics) {
		if (!HudLayout.hudOff() && StrayConfig.get().watermarkEnabled) {
			Font font = Minecraft.getInstance().font;
			HudLayout.begin(graphics, font, HudLayout.Id.WATERMARK);
			drawPanels(graphics, font);
			HudLayout.end(graphics);
		}
	}

	/**
	 * Width for a live stat (fps, ping, time) that doesn't jump around: every digit is measured
	 * as a 0, so 87 and 91 fps take the same room, and when the digit count does change
	 * (99 to 100 fps) the width eases there instead of snapping.
	 */
	private static final Map<String, double[]> STABLE = new HashMap<>();

	/**
	 * Measured every call on purpose. A cache here froze widths taken before the TTF glyphs
	 * were ready, so pills stayed the wrong size and never eased.
	 */
	private static float measuredWidth(Font font, Component text) {
		return font.width(Component.literal(Text.zeroDigits(text.getString())).withStyle(text.getStyle()));
	}

	static float stableWidth(Font font, Component text, String key) {
		float target = measuredWidth(font, text);
		long now = System.nanoTime();
		double[] state = STABLE.get(key);
		if (state == null) {
			STABLE.put(key, new double[] {target, now});
			return target;
		}
		double dt = Math.min(0.25, (now - state[1]) / 1_000_000_000.0);
		if (dt > 0) {
			state[0] += (target - state[0]) * (1.0 - Math.exp(-dt * 8.0));
			if (Math.abs(target - state[0]) < 0.02) {
				state[0] = target;
			}
			state[1] = now;
		}
		return (float) state[0];
	}

	/** The watermark's stats, in order: fps, ping, time, name (each when switched on). */
	private static List<String> shadowParts() {
		StrayConfig config = StrayConfig.get();
		List<String> parts = new ArrayList<>();
		if (config.watermarkFps) {
			parts.add(HudStats.fps() + " fps");
		}
		if (config.watermarkPing) {
			parts.add(HudStats.pingLabel());
		}
		if (config.watermarkTime) {
			parts.add(HudStats.time());
		}
		if (config.watermarkName) {
			parts.add(HudStats.playerName());
		}
		return parts;
	}

	private static final String[] PART_KEYS = {"shadow:0", "shadow:1", "shadow:2", "shadow:3"};

	// ---- Panels: a flat grey box, "stray" in the accent, the stats in white with
	// one-pixel rules between them.

	private static final String BRAND = "stray.";
	private static final float PN_PAD = 7f;
	private static final float PN_GAP = 13f;

	private static float panelsWidth(Font font) {
		float w = PN_PAD + font.width(MenuFont.shadow(BRAND));
		List<String> parts = shadowParts();
		for (int i = 0; i < parts.size(); i++) {
			w += PN_GAP + stableWidth(font, MenuFont.shadow(parts.get(i)), PART_KEYS[i]);
		}
		return w + PN_PAD;
	}

	private static void drawPanels(GuiGraphicsExtractor graphics, Font font) {
		List<String> parts = shadowParts();
		Component brand = MenuFont.shadow(BRAND);
		float w = panelsWidth(font);
		if (HudChrome.background()) {
			HudGlow.around(graphics, 0, 0, w, HEIGHT, SignatureLook.WINDOW_R, 1f);
			SignatureLook.panel(graphics, 0, 0, w, HEIGHT, Theme.HUD_WINDOW);
		}
		float textY = Math.round(GuiDraw.middle(0, HEIGHT));
		// "stray" in the text colour, the dot in the accent.
		Component word = MenuFont.shadow("stray");
		GuiDraw.text(graphics, font, word, PN_PAD, textY, SignatureLook.TEXT, false);
		GuiDraw.text(graphics, font, MenuFont.shadow("."), PN_PAD + font.width(word), textY, SignatureLook.accent(), false);
		float x = PN_PAD + font.width(brand);
		for (int i = 0; i < parts.size(); i++) {
			Component text = MenuFont.shadow(parts.get(i));
			GuiDraw.fillSmooth(graphics, x + PN_GAP * 0.5f - 0.5f, 5f, 1f, HEIGHT - 10f, SignatureLook.LINE);
			x += PN_GAP;
			GuiDraw.text(graphics, font, text, x, textY, SignatureLook.SOFT, false);
			x += stableWidth(font, text, PART_KEYS[i]);
		}
	}

	private static int widthTick = Integer.MIN_VALUE;
	private static float widthCache;

	public static float width(Font font) {
		Minecraft client = Minecraft.getInstance();
		int tick = client.player == null ? -1 : client.player.tickCount;
		if (tick == widthTick && widthCache > 0f) {
			return widthCache;
		}
		float w = panelsWidth(font);
		widthTick = tick;
		widthCache = w;
		return w;
	}
}
