package dev.stray.client.ui;

import dev.stray.client.config.StrayConfig;
import dev.stray.client.render.GuiDraw;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.util.HashMap;
import java.util.Map;

/**
 * The Stray look: near-black panels, one-pixel hairlines, warm off-white text and a single
 * accent colour (orange by default, your pick in Look) that only marks what is on or picked.
 * Switches move on a spring, so they overshoot a little and settle.
 */
public final class SignatureLook {
	// The theme's colours and corners: set by sync() from the Look settings, read everywhere.
	public static int BG = 0xFF0E0E0E;
	public static int RAISED = 0xFF141414;
	public static int PICKED = 0xFF1B1B1B;
	public static int LINE = 0xFF262626;
	public static int LINE_HOT = 0xFF363636;
	public static int TRACK = 0xFF2C2C2C;
	public static final int TEXT = 0xFFEBE8E2;
	public static final int SOFT = 0xFFC9C6C0;
	public static final int MUTED = 0xFF8D8A84;
	public static final int FAINT = 0xFF5B5954;
	public static final int DEFAULT_ACCENT = 0xFF6A3D;
	public static float WINDOW_R = 6f;
	public static float CONTROL_R = 3f;

	public static final String[] THEMES = {"Ember", "Frost", "Moss", "Rose", "Sand", "Mono"};
	/** Per theme: background, raised, picked, line, hot line, track, accent. */
	private static final int[][] PALETTES = {
		{0x0E0E0E, 0x141414, 0x1B1B1B, 0x262626, 0x363636, 0x2C2C2C, 0xFF6A3D},
		{0x0B1014, 0x111920, 0x17222B, 0x1F2C36, 0x2C3D4A, 0x26343F, 0x5BC0EB},
		{0x0D100B, 0x141A10, 0x1A2215, 0x25301E, 0x34422A, 0x2B3624, 0x9BCF53},
		{0x120C0E, 0x1B1215, 0x231719, 0x33232A, 0x45303A, 0x3A2830, 0xF2668B},
		{0x12100C, 0x1B1812, 0x231F17, 0x332D22, 0x453D2E, 0x3A3326, 0xE8B04B},
		{0x0E0E0E, 0x161616, 0x1E1E1E, 0x2A2A2A, 0x3A3A3A, 0x303030, 0xEBE8E2},
	};
	public static final String[] CORNERS = {"Sharp", "Soft", "Round"};
	private static final float[][] RADII = {{2f, 1f}, {6f, 3f}, {10f, 5f}};
	public static final String[] DENSITIES = {"Compact", "Normal", "Roomy"};

	/** Takes the theme, corners and density from the Look settings: call before drawing. */
	public static void sync() {
		StrayConfig config = StrayConfig.get();
		if (config == null) {
			return;
		}
		int[] p = PALETTES[Math.max(0, Math.min(PALETTES.length - 1, config.strayTheme))];
		BG = 0xFF000000 | p[0];
		RAISED = 0xFF000000 | p[1];
		PICKED = 0xFF000000 | p[2];
		LINE = 0xFF000000 | p[3];
		LINE_HOT = 0xFF000000 | p[4];
		TRACK = 0xFF000000 | p[5];
		float[] r = RADII[Math.max(0, Math.min(RADII.length - 1, config.strayCorners))];
		WINDOW_R = r[0];
		CONTROL_R = r[1];
		StageUi.refresh();
	}

	/** Picks a theme; its accent replaces the accent colour (which can still be changed after). */
	public static void theme(int index) {
		StrayConfig config = StrayConfig.get();
		config.strayTheme = Math.max(0, Math.min(PALETTES.length - 1, index));
		config.signatureAccent = PALETTES[config.strayTheme][6];
		dev.stray.client.config.UnloadState.markDirty();
		sync();
	}

	/** 0 compact, 1 normal, 2 roomy. */
	public static int density() {
		StrayConfig config = StrayConfig.get();
		return config == null ? 1 : Math.max(0, Math.min(2, config.strayDensity));
	}

	private SignatureLook() {
	}

	/** Glass, 0..1: how see-through the windows are (the Glass slider). */
	public static float glass() {
		StrayConfig config = StrayConfig.get();
		return config == null || LoadingLook.hidesWorld() ? 0f : Math.max(0, Math.min(100, config.strayGlass)) / 100f;
	}

	/** A window fill made see-through by Glass: at full, 30 % of its own alpha is left. */
	public static int glassFill(int argb) {
		float g = glass();
		if (g <= 0f) {
			return argb;
		}
		int a = Math.round(((argb >>> 24) & 0xFF) * (1f - 0.7f * g));
		return (a << 24) | (argb & 0xFFFFFF);
	}

	/** With Glass on, the frosted world behind a window, drawn before its fill. */
	public static void glassBackdrop(GuiGraphicsExtractor graphics, float x, float y, float w, float h, float r, float alpha) {
		if (glass() > 0f) {
			dev.stray.client.render.GuiFrostBlur.blitGlass(graphics, x, y, w, h, r, alpha);
		}
	}

	/** The accent colour, opaque. */
	public static int accent() {
		StrayConfig config = StrayConfig.get();
		int rgb = config == null ? DEFAULT_ACCENT : config.signatureAccent & 0xFFFFFF;
		return 0xFF000000 | (rgb == 0 ? DEFAULT_ACCENT : rgb);
	}

	/** The knob on an accent track: the accent darkened almost to black, so it reads on any accent. */
	public static int onAccent() {
		return 0xFF000000 | Theme.mix(accent() & 0xFFFFFF, 0x000000, 0.86f);
	}

	/** A window or HUD panel: the fill (its alpha kept, its colour made this look's black), a hairline edge. */
	public static void panel(GuiGraphicsExtractor graphics, float x, float y, float w, float h, int fill) {
		float[] s = GuiDraw.snap(graphics, x, y, w, h);
		x = s[0];
		y = s[1];
		w = s[2];
		h = s[3];
		if (w < 2f || h < 2f) {
			return;
		}
		float r = Math.min(WINDOW_R, Math.min(w, h) * 0.5f);
		int a = (fill >>> 24) & 0xFF;
		int ink = Theme.withAlpha(BG, a == 0 ? 0xF5 : a);
		// Glass: the HUD, chat and tags are see-through and frosted like the windows. A solid fill
		// (0xFE and up) stays solid.
		if (glass() > 0f && a < 0xFE) {
			glassBackdrop(graphics, x, y, w, h, r, Math.max(0f, Math.min(1f, GuiDraw.alphaScale)));
			ink = glassFill(ink);
		}
		GuiDraw.roundedFine(graphics, x, y, w, h, r, ink);
		GuiDraw.hairline(graphics, x, y, w, h, r, LINE);
	}

	/**
	 * A window like the main menu's: a soft shadow, the solid background, the accent along the
	 * top edge and a hairline. {@code appear} (0..1) fades it in.
	 */
	public static void window(GuiGraphicsExtractor graphics, float x, float y, float w, float h, float appear) {
		if (appear <= 0.01f || w < 2f || h < 2f) {
			return;
		}
		float r = Math.min(WINDOW_R, Math.min(w, h) * 0.5f);
		ShadowLook.shadow(graphics, x, y, w, h, r, 18, Math.round(0x90 * appear));
		if (glass() > 0f) {
			// See-through: one fill over the frosted world; the accent is clipped to its 2 px,
			// since a fill over it would no longer hide the rest.
			glassBackdrop(graphics, x, y, w, h, r, appear);
			GuiDraw.roundedFine(graphics, x, y, w, h, r, faded(glassFill(BG), appear));
			boolean clip = GuiDraw.scissor(graphics, x, y, w, 2f);
			GuiDraw.roundedFine(graphics, x, y, w, r * 2f, r, faded(accent(), appear));
			if (clip) {
				GuiDraw.disableScissor(graphics);
			}
			GuiDraw.hairline(graphics, x, y, w, h, r, faded(LINE, appear));
			return;
		}
		GuiDraw.roundedFine(graphics, x, y, w, h, r, faded(BG, appear));
		GuiDraw.roundedFine(graphics, x, y, w, r * 2f, r, faded(accent(), appear));
		GuiDraw.roundedFine(graphics, x, y + 2f, w, r * 2f, r, faded(BG, appear));
		GuiDraw.hairline(graphics, x, y, w, h, r, faded(LINE, appear));
	}

	private static int faded(int argb, float t) {
		int a = Math.round((argb >>> 24) * Math.max(0f, Math.min(1f, t)));
		return (a << 24) | (argb & 0xFFFFFF);
	}

	/** A card, chip or slot: raised, lighter on hover; picked ones get an accent edge. */
	public static void control(GuiGraphicsExtractor graphics, float x, float y, float w, float h, boolean hover, boolean selected) {
		float[] s = GuiDraw.snap(graphics, x, y, w, h);
		x = s[0];
		y = s[1];
		w = s[2];
		h = s[3];
		if (w < 1f || h < 1f) {
			return;
		}
		float r = Math.min(CONTROL_R, Math.min(w, h) * 0.5f);
		GuiDraw.roundedFine(graphics, x, y, w, h, r, selected || hover ? PICKED : RAISED);
		GuiDraw.hairline(graphics, x, y, w, h, r, selected ? accent() : hover ? LINE_HOT : LINE);
	}

	/**
	 * A pill switch. {@code pos} is the knob's place (0 off, 1 on; a spring can take it a little
	 * past either end), the colour follows it.
	 */
	public static void toggle(GuiGraphicsExtractor graphics, float x, float y, float w, float h, float pos) {
		float t = Math.max(0f, Math.min(1f, pos));
		float r = h * 0.5f;
		GuiDraw.roundedFine(graphics, x, y, w, h, r, PanelLook.lerp(TRACK, accent(), t));
		float k = h - 4f;
		float travel = w - 4f - k;
		float kx = x + 2f + travel * Math.max(-0.12f, Math.min(1.12f, pos));
		GuiDraw.roundedFine(graphics, kx, y + 2f, k, k, k * 0.5f, PanelLook.lerp(MUTED, onAccent(), t));
	}

	/** A slider: a hairline track, the accent up to the value, a small light handle. */
	public static void slider(GuiGraphicsExtractor graphics, float x, float cy, float w, float t) {
		t = Math.max(0f, Math.min(1f, t));
		GuiDraw.fillSmooth(graphics, x, cy - 0.75f, w, 1.5f, TRACK);
		GuiDraw.fillSmooth(graphics, x, cy - 0.75f, w * t, 1.5f, accent());
		GuiDraw.roundedFine(graphics, x + (w - 3f) * t, cy - 4f, 3f, 8f, 1f, TEXT);
	}

	/** A field (search, dropdown, key): raised fill, hairline that turns accent when focused. */
	public static void field(GuiGraphicsExtractor graphics, float x, float y, float w, float h, boolean hover, boolean focused) {
		float[] s = GuiDraw.snap(graphics, x, y, w, h);
		x = s[0];
		y = s[1];
		w = s[2];
		h = s[3];
		GuiDraw.roundedFine(graphics, x, y, w, h, CONTROL_R, RAISED);
		GuiDraw.hairline(graphics, x, y, w, h, CONTROL_R, focused ? accent() : hover ? LINE_HOT : LINE);
	}

	// ------------------------------------------------------------------ springs

	private static final class Spring {
		float pos;
		float vel;
		long at;
	}

	private static final Map<String, Spring> SPRINGS = new HashMap<>();
	/** Stiffness and damping: about 12 % overshoot, settled in a quarter second. */
	private static final float K = 380f;
	private static final float D = 22f;

	/**
	 * A spring toward {@code on ? 1 : 0}, stepped by real time since this key was last asked.
	 * New keys start where they belong, so nothing bounces when the menu opens.
	 */
	public static float spring(String key, boolean on) {
		float target = on ? 1f : 0f;
		long now = System.nanoTime();
		Spring s = SPRINGS.get(key);
		if (s == null) {
			if (SPRINGS.size() > 512) {
				SPRINGS.clear();
			}
			s = new Spring();
			s.pos = target;
			s.at = now;
			SPRINGS.put(key, s);
			return target;
		}
		float dt = Math.min(0.05f, (now - s.at) / 1.0e9f);
		s.at = now;
		if (ExMotion.reduced()) {
			s.pos = target;
			s.vel = 0f;
			return target;
		}
		// Small fixed steps keep the spring stable at any frame rate.
		while (dt > 0f) {
			float step = Math.min(dt, 1f / 240f);
			s.vel += (K * (target - s.pos) - D * s.vel) * step;
			s.pos += s.vel * step;
			dt -= step;
		}
		if (Math.abs(target - s.pos) < 0.001f && Math.abs(s.vel) < 0.01f) {
			s.pos = target;
			s.vel = 0f;
		}
		return s.pos;
	}

	/**
	 * Eases {@code current} toward {@code target}. Only Reduce motion stops it: the old
	 * "Animations" setting belongs to the classic menu and is off for most people.
	 */
	public static float exp(float current, float target, float speed, float dt) {
		if (ExMotion.reduced() || Math.abs(target - current) < 0.002f) {
			return target;
		}
		return current + (target - current) * (1f - (float) Math.exp(-speed * dt));
	}

	/** Ease-out cubic. */
	public static float ease(float t) {
		float u = 1f - Math.max(0f, Math.min(1f, t));
		return 1f - u * u * u;
	}
}
