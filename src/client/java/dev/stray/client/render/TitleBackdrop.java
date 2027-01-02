package dev.stray.client.render;

import com.mojang.blaze3d.platform.NativeImage;
import dev.stray.Stray;
import dev.stray.client.config.StrayConfig;
import dev.stray.client.ui.ExMotion;
import dev.stray.client.ui.MenuLayouts;
import dev.stray.client.ui.MoltenMenu;
import dev.stray.client.ui.PanelLook;
import dev.stray.client.ui.SignatureLook;
import dev.stray.client.ui.StrayTitleScreen;
import dev.stray.client.ui.Theme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.resources.Identifier;
import org.joml.Matrix3x2f;

/** The backdrop of the title screen and the out-of-world menus, in the look in use. */
public final class TitleBackdrop {
	private TitleBackdrop() {
	}

	/** When the grid started, so it moves on clock time at any frame rate. */
	private static final long START = System.nanoTime();
	/** The main menu backgrounds, in the order of the Look card's dropdown. */
	public static final String[] BACKGROUNDS = {"Light rain", "Horizon grid", "Molten haze", "Panorama"};

	public static final int MOLTEN = 2;
	public static final int PANORAMA = 3;

	// How far the panorama is dimmed: 26.3's is a bright forest, 26.2's a dark cave already.
	//? if >=26.3 {
	private static final int DIM = 0x38000000;
	private static final int DIM_TOP = 0x90000000;
	private static final int DIM_SCREENS = 0xA0000000;
	//?} else {
	/*private static final int DIM = 0x00000000;
	private static final int DIM_TOP = 0x50000000;
	private static final int DIM_SCREENS = 0x60000000;*///?}

	/** Depth groups: every drop in a group shares one tail and one glow draw. */
	private static final int GROUPS = 3;
	private static final Identifier TAIL = Stray.id("dynamic/rain_tail");
	private static final Identifier GLOW = Stray.id("dynamic/rain_glow");
	/** A light without the rain's bright core. */
	private static final Identifier SOFT = Stray.id("dynamic/soft_glow");
	private static boolean rainTextures;

	/**
	 * Light rain: thin streaks falling at different depths (nearer ones longer, brighter and
	 * faster), each with a soft glow on its tip. Drops have no state: where each one is comes
	 * from the clock and its number, and every pass down the screen gives it a new column.
	 * All drops are drawn as six batches (a tail and a glow per depth group) from two small
	 * textures, not as hundreds of separate shapes.
	 */
	private static void rain(GuiGraphicsExtractor graphics, int width, int height) {
		rainTextures();
		int accent = SignatureLook.accent() & 0xFFFFFF;
		float t = time();
		float px = GuiDraw.pixel() / GuiDraw.poseScale(graphics);
		int drops = Math.max(24, Math.round(width / 11f));
		float[][] tails = new float[GROUPS][drops * 8];
		float[][] glows = new float[GROUPS][drops * 8];
		int[] count = new int[GROUPS];
		float lenScale = Math.max(0.6f, height / 360f);
		for (int i = 0; i < drops; i++) {
			float d = hash(i, 7);
			int group = Math.min(GROUPS - 1, (int) (d * GROUPS));
			// Depth of the group's middle, so every drop in a group looks alike.
			float z = 0.3f + 0.7f * (group + 0.5f) / GROUPS;
			float speed = 0.13f + 0.33f * (0.3f + 0.7f * d);
			// 1.3 screens per pass: starts above the top, ends below the bottom.
			float pass = hash(i, 11) * 1.3f + t * speed;
			int cycle = (int) Math.floor(pass / 1.3f);
			float y = (pass - cycle * 1.3f - 0.15f) * height;
			float x = hash(i * 31 + cycle, 3) * width;
			float len = (10f + 30f * z) * lenScale;
			float line = px * (group == GROUPS - 1 ? 2f : 1f);
			float glow = (1.5f + 2.5f * z) * 2f;
			int o = count[group] * 8;
			put(tails[group], o, x - line * 0.5f, y - len, x + line * 0.5f, y);
			put(glows[group], o, x - glow, y - glow, x + glow, y + glow);
			count[group]++;
		}
		Matrix3x2f pose = new Matrix3x2f(graphics.pose());
		for (int g = 0; g < GROUPS; g++) {
			float z = 0.3f + 0.7f * (g + 0.5f) / GROUPS;
			GuiDraw.quads(graphics, TAIL, pose, tails[g], count[g], RenderCompat.argb(accent, 0.12f + 0.6f * z * z));
			GuiDraw.quads(graphics, GLOW, pose, glows[g], count[g], RenderCompat.argb(accent, 0.35f + 0.65f * z));
		}
	}

	/** One soft light. */
	public static void glow(GuiGraphicsExtractor graphics, float x0, float y0, float x1, float y1, int color) {
		rainTextures();
		float[] quad = new float[8];
		put(quad, 0, x0, y0, x1, y1);
		GuiDraw.quads(graphics, SOFT, new Matrix3x2f(graphics.pose()), quad, 1, color);
	}

	/**
	 * Sparks rising out of the molten haze: like the rain they have no state, only the clock and
	 * their number. They sway, flicker, and burn out on the way up.
	 */
	private static void sparks(GuiGraphicsExtractor graphics, int width, int height) {
		if (ExMotion.reduced()) {
			return;
		}
		rainTextures();
		float t = time();
		float risen = MoltenMenu.haze()[0];
		int sparks = Math.max(14, Math.round(width / 22f));
		float[][] quads = new float[GROUPS][sparks * 8];
		int[] count = new int[GROUPS];
		for (int i = 0; i < sparks; i++) {
			int group = i % GROUPS;
			float pass = hash(i, 23) + t * (0.045f + 0.07f * hash(i, 5));
			int cycle = (int) Math.floor(pass);
			float life = pass - cycle;
			float top = 0.45f + 0.55f * hash(i * 17 + cycle, 9);
			float y = height * (1.03f - life * top);
			float x = hash(i * 31 + cycle, 3) * width + (float) Math.sin(t * (0.5f + hash(i, 13)) + i) * (6f + 14f * life);
			// Comes up out of the edge, and is burnt out before it gets where it was going.
			float size = (2.2f + 1.5f * group) * Math.min(1f, life * 12f) * (1f - life) * risen;
			size *= 0.8f + 0.2f * (float) Math.sin(t * (7f + 5f * hash(i, 19)) + i * 2.4f);
			if (size > 0.15f) {
				put(quads[group], count[group]++ * 8, x - size * 5f, y - size * 5f, x + size * 5f, y + size * 5f);
			}
		}
		Matrix3x2f pose = new Matrix3x2f(graphics.pose());
		int hot = PanelLook.lerp(SignatureLook.accent(), 0xFFFFFFFF, 0.45f) & 0xFFFFFF;
		for (int g = 0; g < GROUPS; g++) {
			GuiDraw.quads(graphics, GLOW, pose, quads[g], count[g], (0x90 + 0x30 * g << 24) | hot);
		}
	}

	/** Seconds the animation has been running; it stands still with reduced motion. */
	private static float time() {
		return ExMotion.reduced() ? 0f : (System.nanoTime() - START) / 1.0e9f;
	}

	/** The backgrounds drawn behind the GUI, dimmed as far as the screen on top needs to stay readable. */
	private static boolean scene(GuiGraphicsExtractor graphics, int width, int height, int background, int layout) {
		boolean title = Minecraft.getInstance().gui.screen() instanceof StrayTitleScreen;
		if (background == MOLTEN) {
			if (!TitleScene.show(TitleScene.Scene.MOLTEN, title && layout == StrayTitleScreen.MOLTEN || MenuLayouts.leftShade() ? 1f : 0f)) {
				return false;
			}
			if (!title) {
				GuiDraw.fill(graphics, 0, 0, width, height, MenuLayouts.leftShade() ? 0x58000000 : 0x80000000);
			}
			return true;
		}
		if (!TitleScene.show(TitleScene.Scene.PANORAMA, 0f)) {
			return false;
		}
		if (title) {
			GuiDraw.fill(graphics, 0, 0, width, height, DIM);
			GuiDraw.fillGradient(graphics, 0, 0, width, height * 0.6f, DIM_TOP, 0x00000000);
			if (layout == StrayTitleScreen.MOLTEN) {
				leftShade(graphics, width, height);
			}
		} else {
			GuiDraw.fill(graphics, 0, 0, width, height, DIM_SCREENS);
		}
		return true;
	}

	/** Darker behind the text on the left: a gradient turned on its side. */
	private static void leftShade(GuiGraphicsExtractor graphics, int width, int height) {
		graphics.pose().pushMatrix();
		graphics.pose().translate(0f, height);
		graphics.pose().rotate((float) (-Math.PI / 2));
		GuiDraw.fillGradient(graphics, 0, 0, height, width * 0.55f, 0xB0000000, 0x00000000);
		graphics.pose().popMatrix();
	}

	/** Behind Minecraft's menus in a world: the world, dimmed. */
	public static void overWorld(GuiGraphicsExtractor graphics, int width, int height) {
		if (MenuLayouts.leftShade()) {
			GuiDraw.fill(graphics, 0, 0, width, height, 0x8C000000);
			leftShade(graphics, width, height);
		} else {
			GuiDraw.fill(graphics, 0, 0, width, height, 0x99000000);
		}
	}

	private static void put(float[] q, int o, float x0, float y0, float x1, float y1) {
		q[o] = x0;
		q[o + 1] = y0;
		q[o + 2] = x1;
		q[o + 3] = y1;
		q[o + 4] = 0f;
		q[o + 5] = 0f;
		q[o + 6] = 1f;
		q[o + 7] = 1f;
	}

	/**
	 * The two white textures the rain is tinted from: a tail that fades in from the top, and a
	 * tip that is a bright point inside a soft halo. Made once.
	 */
	private static void rainTextures() {
		if (rainTextures) {
			return;
		}
		NativeImage tail = new NativeImage(1, 128, false);
		for (int y = 0; y < 128; y++) {
			float f = (y + 0.5f) / 128f;
			tail.setPixel(0, y, (channel(f * f * 255f) << 24) | 0xFFFFFF);
		}
		int n = 64;
		NativeImage glow = new NativeImage(n, n, false);
		NativeImage soft = new NativeImage(n, n, false);
		for (int y = 0; y < n; y++) {
			for (int x = 0; x < n; x++) {
				float dx = (x + 0.5f) / n * 2f - 1f;
				float dy = (y + 0.5f) / n * 2f - 1f;
				float d = (float) Math.sqrt(dx * dx + dy * dy);
				float core = (float) Math.exp(-(d / 0.07f) * (d / 0.07f));
				float halo = 0.09f * (float) Math.exp(-(d / 0.28f) * (d / 0.28f)) + 0.035f * (float) Math.exp(-(d / 0.6f) * (d / 0.6f));
				float a = d >= 1f ? 0f : Math.min(1f, core + halo);
				glow.setPixel(x, y, (channel(a * 255f) << 24) | 0xFFFFFF);
				float s = d >= 1f ? 0f : (float) Math.exp(-(d / 0.5f) * (d / 0.5f)) * (1f - d * d);
				soft.setPixel(x, y, (channel(s * 255f) << 24) | 0xFFFFFF);
			}
		}
		TextureManager textures = Minecraft.getInstance().getTextureManager();
		textures.register(TAIL, new DynamicTexture(() -> "stray-rain-tail", tail));
		textures.register(GLOW, new DynamicTexture(() -> "stray-rain-glow", glow));
		textures.register(SOFT, new DynamicTexture(() -> "stray-soft-glow", soft));
		rainTextures = true;
	}

	/** Width of the backdrop texture; it is tiled across the screen. */
	private static final int TILE = 64;
	private static final Identifier BACKDROP = Stray.id("dynamic/title_backdrop");
	/** What the backdrop texture was made for: window height, accent and haze; -1 when none. */
	private static long backdropKey = -1L;

	/**
	 * The near-black gradient (and, for the rain, a faint accent haze along the bottom) baked
	 * into a texture one screen pixel per texel, with noise dithering. Drawn as a plain gradient
	 * it only has six shades from top to bottom, which showed as wide bands; dithered, the
	 * steps blend into each other. The texture is {@link #TILE} wide and as tall as the window,
	 * tiled across. False when it couldn't be drawn (no window yet).
	 */
	private static boolean smoothBackdrop(GuiGraphicsExtractor graphics, int width, boolean haze) {
		Minecraft client = Minecraft.getInstance();
		int rows = client.getWindow() == null ? 0 : client.getWindow().getHeight();
		if (rows <= 0 || rows > 8192) {
			return false;
		}
		int accent = SignatureLook.accent() & 0xFFFFFF;
		long key = ((long) rows << 32) | ((long) accent << 1) | (haze ? 1L : 0L);
		if (key != backdropKey) {
			NativeImage image = new NativeImage(TILE, rows, false);
			float ar = (accent >> 16) & 0xFF;
			float ag = (accent >> 8) & 0xFF;
			float ab = accent & 0xFF;
			for (int y = 0; y < rows; y++) {
				float f = rows == 1 ? 0f : y / (float) (rows - 1);
				float base = 15f + (9f - 15f) * f;
				// The haze: from nothing at 78 % down to 1/16 of the accent at the bottom.
				float a = haze && f > 0.78f ? (f - 0.78f) / 0.22f * (16f / 255f) : 0f;
				float cr = base + (ar - base) * a;
				float cg = base + (ag - base) * a;
				float cb = base + (ab - base) * a;
				for (int x = 0; x < TILE; x++) {
					float d = hash(x * 0x1F123BB5 ^ y * 0x5F356495, 5) - 0.5f;
					image.setPixel(x, y, 0xFF000000 | (channel(cr + d) << 16) | (channel(cg + d) << 8) | channel(cb + d));
				}
			}
			client.getTextureManager().register(BACKDROP, new DynamicTexture(() -> "stray-title-backdrop", image));
			backdropKey = key;
		}
		// One texel per screen pixel: the tile is TILE screen pixels wide, the window tall.
		float px = GuiDraw.pixel() / GuiDraw.poseScale(graphics);
		float tw = TILE * px;
		int tiles = (int) Math.ceil(width / tw);
		float[] q = new float[tiles * 8];
		for (int i = 0; i < tiles; i++) {
			put(q, i * 8, i * tw, 0f, (i + 1) * tw, rows * px);
		}
		GuiDraw.quads(graphics, BACKDROP, new Matrix3x2f(graphics.pose()), q, tiles, 0xFFFFFFFF);
		return true;
	}

	private static int channel(float v) {
		return Math.clamp(Math.round(v), 0, 255);
	}

	/** A steady 0..1 number for drop {@code i} and a salt. */
	private static float hash(int i, int salt) {
		int h = i * 0x27D4EB2D + salt * 0x165667B1;
		h ^= h >>> 15;
		h *= 0x85EBCA6B;
		h ^= h >>> 13;
		return (h & 0xFFFFFF) / (float) 0x1000000;
	}

	/** Lines across the floor, scrolling toward you. */
	private static final int ROWS = 10;
	/** Which rays carry a streak of light, and how far along each one starts. */
	private static final int[] STREAK_RAYS = {-9, -4, -1, 2, 5, 10};
	private static final float[] STREAK_PHASE = {0.10f, 0.55f, 0.30f, 0.80f, 0.05f, 0.45f};
	/** Length of a streak, in the 0..1 run down its ray. */
	private static final float STREAK_LEN = 0.16f;
	private static final int STREAK_STEPS = 10;

	/**
	 * A perspective floor grid: rays fanning out from the horizon (enough to fill the floor out to
	 * both sides), rows scrolling toward you (farther ones fainter), a soft glow along the horizon
	 * and thin streaks of light running down some rays. Every line is one screen pixel, every
	 * colour the accent.
	 */
	private static void horizon(GuiGraphicsExtractor graphics, int width, int height) {
		int accent = SignatureLook.accent() & 0xFFFFFF;
		float t = time();
		float px = GuiDraw.pixel();
		float hz = Math.round(height * 0.48f);
		float cx = width * 0.5f;
		float floor = height - hz;
		float topStep = width * 0.018f;
		float bottomStep = width * 0.17f;
		// Enough rays that the outermost start past the screen edge at the horizon.
		int rays = (int) Math.ceil(cx / topStep) + 1;

		// Glow rising off the horizon.
		GuiDraw.fillGradient(graphics, 0, hz - height * 0.16f, width, height * 0.16f, accent, (0x1F << 24) | accent);
		GuiDraw.fillGradient(graphics, 0, hz, width, height * 0.10f, (0x14 << 24) | accent, accent);

		for (int i = -rays; i <= rays; i++) {
			GuiDraw.stroke(graphics, cx + i * topStep, hz, cx + i * bottomStep, height, px, (0x24 << 24) | accent);
		}
		// Rows: evenly spaced in depth, squared so they bunch up at the horizon like a real floor.
		for (int k = 0; k < ROWS; k++) {
			float f = (k / (float) ROWS + t * 0.08f) % 1f;
			float y = hz + floor * f * f;
			GuiDraw.fillSmooth(graphics, 0, y, width, px, RenderCompat.argb(accent, 0.04f + 0.22f * f));
		}
		// Streaks: a bright head with a tail fading back up the ray, fading in off the horizon
		// and out before the edge.
		for (int n = 0; n < STREAK_RAYS.length; n++) {
			int i = STREAK_RAYS[n];
			float head = ((t * 0.22f + STREAK_PHASE[n]) % 1f) * (1f + STREAK_LEN);
			float life = Math.min(1f, head * 4f) * Math.min(1f, (1f + STREAK_LEN - head) * 6f);
			for (int k = 0; k < STREAK_STEPS; k++) {
				float a = head - STREAK_LEN * (k + 1) / STREAK_STEPS;
				float b = head - STREAK_LEN * k / STREAK_STEPS;
				if (b <= 0f || a >= 1f) {
					continue;
				}
				a = Math.max(0f, a);
				b = Math.min(1f, b);
				float fade = 1f - k / (float) STREAK_STEPS;
				int alpha = Math.round(0xE0 * fade * fade * life);
				if (alpha < 4) {
					continue;
				}
				GuiDraw.stroke(graphics, rayX(cx, i, topStep, bottomStep, a), hz + floor * a * a,
					rayX(cx, i, topStep, bottomStep, b), hz + floor * b * b, px * (k == 0 ? 1.5f : 1f), (alpha << 24) | accent);
			}
		}
		GuiDraw.fillSmooth(graphics, 0, hz, width, px, (0x80 << 24) | accent);
	}

	/** Where ray {@code i} is at depth {@code q} (0 at the horizon, 1 at the bottom edge). */
	private static float rayX(float cx, int i, float topStep, float bottomStep, float q) {
		return cx + i * topStep + i * (bottomStep - topStep) * q * q;
	}

	public static void draw(GuiGraphicsExtractor graphics, int width, int height) {
		if (graphics == null || width <= 0 || height <= 0) {
			return;
		}
		background(graphics, width, height);
		if (StrayConfig.get().mainMenuLayout == StrayTitleScreen.MOLTEN && (MenuLayouts.leftShade() || Minecraft.getInstance().gui.screen() instanceof StrayTitleScreen)) {
			sparks(graphics, width, height);
		}
	}

	private static void background(GuiGraphicsExtractor graphics, int width, int height) {
		Theme.refresh();
		// Stray: the menu's near-black with the picked animation in the accent colour.
		StrayConfig config = StrayConfig.get();
		int background = config.mainMenuBackground;
		if (background >= MOLTEN && scene(graphics, width, height, background, config.mainMenuLayout)) {
			return;
		}
		boolean grid = background == 1;
		if (!smoothBackdrop(graphics, width, !grid)) {
			GuiDraw.fillGradient(graphics, 0, 0, width, height, 0xFF0F0F0F, 0xFF090909);
		}
		if (grid) {
			horizon(graphics, width, height);
		} else {
			rain(graphics, width, height);
		}
	}
}
