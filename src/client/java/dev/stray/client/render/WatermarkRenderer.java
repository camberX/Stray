package dev.stray.client.render;

import dev.stray.client.util.Text;
import dev.stray.client.config.StrayConfig;
import dev.stray.client.ui.MenuFont;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

public final class WatermarkRenderer {
	public static final float HEIGHT = 18;

	private WatermarkRenderer() {
	}

	public static void init() {
	}

	public static float height() {
		return HEIGHT;
	}

	public static float occupiedHeight() {
		StrayConfig config = StrayConfig.get();
		return config.watermarkEnabled ? height() * HudLayout.scale(HudLayout.Id.WATERMARK) + 8 : 0;
	}

	static void extract(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker) {
		Minecraft client = Minecraft.getInstance();
		if (client.player == null || client.gui.hud.isHidden()) {
			return;
		}
		StrayConfig config = StrayConfig.get();
		if (!config.watermarkEnabled) {
			return;
		}
		HudLayout.Box box = HudLayout.box(HudLayout.Id.WATERMARK, client.font, graphics.guiWidth(), graphics.guiHeight());
		HudChrome.element(graphics, box);
		draw(graphics, client.font, box.x(), box.y(), HudLayout.scale(HudLayout.Id.WATERMARK));
	}

	public static void draw(GuiGraphicsExtractor graphics, Font font, float x, float y, float scale) {
		graphics.pose().pushMatrix();
		graphics.pose().translate(x, y);
		if (scale != 1.0f) {
			graphics.pose().scale(scale, scale);
		}
		drawPanels(graphics, font);
		graphics.pose().popMatrix();
	}

	/**
	 * Width for a live stat (fps, ping, time) that doesn't jump around: every digit is measured
	 * as a 0, so 87 and 91 fps take the same room, and when the digit count does change
	 * (99 to 100 fps) the width eases there instead of snapping.
	 */
	private static final java.util.Map<String, double[]> STABLE = new java.util.HashMap<>();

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

	private static final float PN_PAD = 7f;
	private static final float PN_GAP = 13f;

	/** Modern writes the name in lower case; Minecraft as the game writes names. */
	private static String brandText() {
		return "stray.";
	}

	private static float panelsWidth(Font font) {
		float w = PN_PAD + font.width(MenuFont.shadow(brandText()));
		List<String> parts = shadowParts();
		for (int i = 0; i < parts.size(); i++) {
			w += PN_GAP + stableWidth(font, MenuFont.shadow(parts.get(i)), i < PART_KEYS.length ? PART_KEYS[i] : "shadow:" + i);
		}
		return w + PN_PAD;
	}

	private static void drawPanels(GuiGraphicsExtractor graphics, Font font) {
		List<String> parts = shadowParts();
		Component brand = MenuFont.shadow(brandText());
		float w = panelsWidth(font);
		if (HudChrome.background()) {
			HudGlow.around(graphics, 0, 0, w, HEIGHT, dev.stray.client.ui.SignatureLook.WINDOW_R, 1f);
			dev.stray.client.ui.SignatureLook.panel(graphics, 0, 0, w, HEIGHT, dev.stray.client.ui.Theme.HUD_WINDOW);
		}
		float textY = Math.round(GuiDraw.middle(0, HEIGHT));
		// "stray" in the text colour, the dot in the accent.
		Component word = MenuFont.shadow("stray");
		GuiDraw.text(graphics, font, word, PN_PAD, textY, dev.stray.client.ui.SignatureLook.TEXT, false);
		GuiDraw.text(graphics, font, MenuFont.shadow("."), PN_PAD + font.width(word), textY, dev.stray.client.ui.SignatureLook.accent(), false);
		float x = PN_PAD + font.width(brand);
		for (int i = 0; i < parts.size(); i++) {
			Component text = MenuFont.shadow(parts.get(i));
			GuiDraw.fillSmooth(graphics, x + PN_GAP * 0.5f - 0.5f, 5f, 1f, HEIGHT - 10f, dev.stray.client.ui.SignatureLook.LINE);
			x += PN_GAP;
			GuiDraw.text(graphics, font, text, x, textY, dev.stray.client.ui.SignatureLook.SOFT, false);
			x += stableWidth(font, text, i < PART_KEYS.length ? PART_KEYS[i] : "shadow:" + i);
		}
	}

	private static int parseInt(String value) {
		try {
			return Integer.parseInt(value.trim());
		} catch (NumberFormatException e) {
			return Integer.MAX_VALUE;
		}
	}

	// ---- uid?: the classic cheat-menu watermark: a 30 px box of seven 1 px bands, then
	// "stray" with ".gay" in the menu colour and the stats, " | " between them, in sharp DejaVu.

	/** Inside the bands: 16 px tall, text 4 px from the sides (the original's 30 / 11 minus its 7 bands). */
	private static final float UID_INNER_H = 16f;
	private static final float UID_INNER_PAD = 4f;

	/** One grey band in screen pixels: half the scale, at least 1, so the outline stays thin. */
	/** How many screen pixels each half of the uid? colour strip is (the watermark's, for every strip). */
	public static int uidBarPx() {
		return Math.max(1, (int) Math.round(uidScale()));
	}

	/** How many screen pixels one band of the uid? frame is: every uid? frame uses the watermark's. */
	public static int uidBandPx() {
		return band(uidScale());
	}

	private static int band(double s) {
		return Math.max(1, (int) Math.round(s * 0.5));
	}

	/** The bands' total thickness on one side, in watermark pixels. */
	private static float frame(double s) {
		return UID_BANDS.length * band(s) / (float) s;
	}

	private static final int[] UID_BANDS = {10, 60, 40, 40, 40, 60, 20};
	private static final int UID_TEXT = 0xE6FFFFFF;

	/** Screen pixels per watermark pixel: sized for 1080p like the menu (125 % at 1440p). */
	private static double uidScale() {
		Minecraft client = Minecraft.getInstance();
		int h = client.getWindow() == null ? 1080 : client.getWindow().getHeight();
		return net.minecraft.util.Mth.clamp(Math.round(h / 1080.0 * 4.0) / 4.0, 1.0, 3.0);
	}

	// ---- Windows 98: a little taskbar, Start button and a tray with the stats

	private static int widthTick = Integer.MIN_VALUE;
	private static float widthCache;
	private static String widthLook = "";

	public static float width(Font font) {
		Minecraft client = Minecraft.getInstance();
		StrayConfig config = StrayConfig.get();
		int tick = client.player == null ? -1 : client.player.tickCount;
		String look = dev.stray.client.ui.Looks.current();
		if (tick == widthTick && widthCache > 0f && look.equals(widthLook)) {
			return widthCache;
		}
		float w = panelsWidth(font);
		widthTick = tick;
		widthCache = w;
		widthLook = look;
		return w;
	}

}
