package dev.stray.client.ui;

import dev.stray.client.config.StrayConfig;
import dev.stray.client.render.GuiDraw;
import dev.stray.client.render.TitleBackdrop;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.util.Mth;

import java.lang.ref.WeakReference;
import java.util.HashMap;
import java.util.Map;

/**
 * How the Molten main menu moves: the haze rising when the game starts and giving way to the mouse,
 * the name coming in letter by letter with light running over it, lines that heat up under the mouse,
 * and the small text at the edges. The game's own menus in this style share it. Text is only moved and
 * faded, never scaled: every size would be another set of glyphs. Reduce motion stops all of it.
 */
public final class MoltenMenu {
	/** Seconds the haze takes to fill the screen the first time. */
	private static final float RISE = 1.7f;
	/** The menu comes back quicker than it first came in. */
	private static final float AGAIN = 1.8f;
	/** Seconds between two lights over the name. */
	private static final float SHINE_EVERY = 6.5f;

	private static WeakReference<Screen> shown = new WeakReference<>(null);
	private static long since;
	private static long startedNs;
	private static boolean first;
	private static float pointerX;
	private static float pointerY;
	private static float pointerOn;
	private static long pointerNs;
	private static final Map<String, float[]> STARTS = new HashMap<>();

	private MoltenMenu() {
	}

	/** Called every frame a Molten screen draws; one that wasn't there the frame before comes in anew. */
	static void frame(Screen screen, int mouseX, int mouseY) {
		long now = System.nanoTime();
		if (shown.get() != screen) {
			shown = new WeakReference<>(screen);
			since = now;
			first = startedNs == 0L && screen instanceof StrayTitleScreen;
			if (first) {
				startedNs = now;
			}
		}
		if (first && Minecraft.getInstance().gui.overlay() != null) {
			// Still behind the loading screen: begins when that is gone.
			since = now;
			startedNs = now;
		}
		float dt = Math.min(0.05f, (now - pointerNs) / 1.0e9f);
		pointerNs = now;
		float x = screen.width <= 0 ? 0f : (mouseX - screen.width * 0.5f) / Math.max(1, screen.height);
		float y = screen.height <= 0 ? 0f : 0.5f - mouseY / (float) screen.height;
		if (pointerOn == 0f) {
			pointerX = x;
			pointerY = y;
		}
		pointerX = SignatureLook.exp(pointerX, x, 5f, dt);
		pointerY = SignatureLook.exp(pointerY, y, 5f, dt);
		pointerOn = SignatureLook.exp(pointerOn, 1f, 1.5f, dt);
	}

	/** Seconds since the screen came in, as its parts see it. */
	private static float time() {
		return (System.nanoTime() - since) / 1.0e9f * (first ? 1f : AGAIN);
	}

	private static float clock() {
		return (System.nanoTime() / 1_000_000L % 3_600_000L) / 1000f;
	}

	/** How far something that starts after {@code delay} seconds has come in, 0 to 1. */
	static float in(float delay) {
		return ExMotion.reduced() || StrayTitleScreen.animationOff() ? 1f : SignatureLook.ease((time() - delay) / 0.5f);
	}

	/** The same for the widgets of the game's menus: from top to bottom. */
	static float in(Screen screen, float y) {
		if (!ExMotion.reduced() && shown.get() != screen) {
			return 0f; // asked before its first frame
		}
		return in(0.12f + 0.4f * Mth.clamp(y / Math.max(1f, screen.height), 0f, 1f));
	}

	/** What the haze needs to know: how far it has risen, and the mouse with how much it counts. */
	public static float[] haze() {
		StrayConfig config = StrayConfig.get();
		if (ExMotion.reduced() || config.mainMenuLayout != StrayTitleScreen.MOLTEN) {
			return new float[]{1f, 0f, 0f, 0f};
		}
		if (startedNs == 0L) {
			// The background is asked before the title screen's first frame.
			return new float[]{Minecraft.getInstance().gui.screen() instanceof StrayTitleScreen ? 0f : 1f, 0f, 0f, 0f};
		}
		float t = Mth.clamp((System.nanoTime() - startedNs) / 1.0e9f / RISE, 0f, 1f);
		// The last mouse position is an old one while no Molten screen is open.
		boolean live = System.nanoTime() - pointerNs < 250_000_000L;
		return new float[]{t * t * (3f - 2f * t), pointerX, pointerY, live ? pointerOn : 0f};
	}

	// ------------------------------------------------------------------ the name

	/** The name (or a menu's title): letters rise one after the other, then the dot drops onto the line. */
	static void wordmark(GuiGraphicsExtractor graphics, Font font, String text, float x, float y, float scale) {
		if (ExMotion.reduced()) {
			label(graphics, font, text, x, y, scale, SignatureLook.TEXT, true);
			label(graphics, font, ".", x + end(font, text, scale, true), y, scale, SignatureLook.accent(), true);
			return;
		}
		int accent = SignatureLook.accent();
		float[] starts = starts(font, text, scale, true);
		int n = text.length();
		float each = Math.min(0.06f, 0.36f / Math.max(1, n));
		// Light in the accent colour running from the first letter to past the dot.
		float shine = (clock() % SHINE_EVERY) / 1.1f * (n + 5) - 2.5f;
		for (int i = 0; i < n; i++) {
			float in = in(0.1f + i * each);
			if (in <= 0.01f) {
				continue;
			}
			float glow = in < 1f ? 1f - in : (float) Math.exp(-(shine - i) * (shine - i) * 0.55f) * 0.85f;
			label(graphics, font, text.substring(i, i + 1), x + starts[i], y + (1f - in) * 5f * scale, scale,
				Anim.fade(PanelLook.lerp(SignatureLook.TEXT, accent, glow), in), true);
		}
		float t = time() - 0.1f - n * each - 0.12f;
		if (t <= 0f) {
			return;
		}
		// Falls, and settles with one small bounce.
		float bounce = (float) (Math.exp(-6f * t) * Math.abs(Math.cos(8.5f * t)));
		float fade = Mth.clamp(t / 0.12f, 0f, 1f);
		float dotX = x + starts[n];
		float centre = dotX + end(font, ".", scale, true) * 0.5f;
		float pulse = 0.5f + 0.5f * Mth.sin(clock() * 2.1f);
		float r = scale * (6.5f + 1.5f * pulse);
		float dotY = y + DOT * scale;
		TitleBackdrop.glow(graphics, centre - r, dotY - r, centre + r, dotY + r, Anim.fade(accent, fade * (1f - bounce) * (0.45f + 0.3f * pulse)));
		label(graphics, font, ".", dotX, y - bounce * 6f * scale, scale, Anim.fade(accent, fade), true);
	}

	/** From the top of the title font's line to the middle of its full stop, in font units. */
	private static final float DOT = 4.8f;

	// ------------------------------------------------------------------ lines

	/**
	 * A line of a Molten menu: it slides in with a spark of the accent beside it; under the mouse the
	 * accent bar grows, warmth spreads behind it and its letters light up one after the other.
	 *
	 * @param spring the line's hover spring, which may overshoot
	 * @param slide how far it moves to the right when hovered
	 */
	static void line(GuiGraphicsExtractor graphics, Font font, String text, float x, float y, float middle, float scale, float spring, float slide, float in, boolean enabled, int off) {
		float on = Mth.clamp(spring, 0f, 1f);
		if (in <= 0.01f) {
			return;
		}
		int accent = SignatureLook.accent();
		float width = end(font, text, scale, false);
		float arrive = ExMotion.reduced() ? 0f : 4f * in * (1f - in);
		if (on > 0.02f && !ExMotion.reduced()) {
			float breathe = 0.85f + 0.15f * Mth.sin(clock() * 3f);
			float tall = 24f * scale;
			float wide = (width * 0.5f + 34f * scale) * (0.5f + 0.5f * on);
			float centre = x + 6f * scale + width * 0.42f;
			TitleBackdrop.glow(graphics, centre - wide, middle - tall, centre + wide, middle + tall, Anim.fade(accent, in * on * 0.42f * breathe));
		}
		float bar = 8.5f * scale * Math.max(on, arrive * 0.8f);
		if (bar > 0.3f) {
			GuiDraw.roundedFine(graphics, x - (1f - in) * 26f - arrive * 5f * scale, middle - bar * 0.5f, 2, bar, 1, Anim.fade(accent, Math.max(in * on, arrive)));
		}
		float left = x + spring * slide - (1f - in) * 26f;
		if (!enabled) {
			label(graphics, font, text, left, y, scale, Anim.fade(off, in), false);
			return;
		}
		if (ExMotion.reduced() || on <= 0.001f || on >= 0.999f || !latin(text)) {
			label(graphics, font, text, left, y, scale, Anim.fade(SignatureLook.TEXT, in * (0.68f + 0.32f * on)), false);
			return;
		}
		float[] starts = starts(font, text, scale, false);
		int n = text.length();
		for (int i = 0; i < n; i++) {
			float lit = Mth.clamp(on * 1.7f - 0.7f * i / Math.max(1, n - 1), 0f, 1f);
			float hot = Mth.sin(lit * Mth.PI);
			label(graphics, font, text.substring(i, i + 1), left + starts[i], y - hot * 1.3f * scale, scale,
				Anim.fade(PanelLook.lerp(SignatureLook.TEXT, accent, hot * 0.8f), in * (0.68f + 0.32f * lit)), false);
		}
	}

	/** Small text at an edge that can be clicked: it warms up and is underlined from the left. */
	static void link(GuiGraphicsExtractor graphics, Font font, String text, float x, float y, int rest, boolean hovered, float in) {
		float on = Mth.clamp(SignatureLook.spring("title-link-" + text, hovered), 0f, 1f);
		int accent = SignatureLook.accent();
		GuiDraw.small(graphics, font, text, x, y, Anim.fade(PanelLook.lerp(rest, accent, on), in));
		if (on > 0.02f) {
			GuiDraw.fillSmooth(graphics, x, y + 10f, GuiDraw.smallWidth(font, text) * on, GuiDraw.pixel(), Anim.fade(accent, in * on));
		}
	}

	// ------------------------------------------------------------------ text

	/** Letters drawn one by one only fit together in scripts that are written that way. */
	private static boolean latin(String text) {
		return text.chars().allMatch(c -> c <= 0x24F);
	}

	/** Where each letter starts, and where the text ends. Measured as a whole, so it's spaced like the whole. */
	private static float[] starts(Font font, String text, float scale, boolean title) {
		String key = (title ? "t" : "b") + Minecraft.getInstance().getWindow().getGuiScale() + "|" + scale + "|" + GuiDraw.exactUnits + "|" + text;
		float[] known = STARTS.get(key);
		if (known != null) {
			return known;
		}
		if (STARTS.size() > 256) {
			STARTS.clear();
		}
		float[] starts = new float[text.length() + 1];
		// Measured at the size it's drawn: scaled up from a small one, whole pixels of rounding add up.
		float units = GuiDraw.exactUnits;
		if (units > 0f) {
			GuiDraw.exactUnits = units * scale;
		}
		try {
			for (int i = 1; i <= text.length(); i++) {
				starts[i] = width(font, text.substring(0, i), scale, title);
			}
		} finally {
			GuiDraw.exactUnits = units;
		}
		STARTS.put(key, starts);
		return starts;
	}

	private static float end(Font font, String text, float scale, boolean title) {
		return starts(font, text, scale, title)[text.length()];
	}

	private static float width(Font font, String text, float scale, boolean title) {
		return GuiDraw.width(font, title ? MenuFont.shadowTitle(text) : MenuFont.shadow(text)) * scale;
	}

	private static void label(GuiGraphicsExtractor graphics, Font font, String text, float x, float y, float scale, int color, boolean title) {
		graphics.pose().pushMatrix();
		graphics.pose().translate(x, y);
		graphics.pose().scale(scale, scale);
		if (title) {
			GuiDraw.title(graphics, font, text, 0, 0, color);
		} else {
			GuiDraw.menu(graphics, font, text, 0, 0, color);
		}
		graphics.pose().popMatrix();
	}
}
