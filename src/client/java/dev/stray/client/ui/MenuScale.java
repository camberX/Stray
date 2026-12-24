package dev.stray.client.ui;

import dev.stray.client.config.StrayConfig;
import dev.stray.client.config.UnloadState;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;

/**
 * How big Stray's menus are. They follow the window height instead of Minecraft's GUI scale, so
 * a menu takes the same share of the screen on 1080p, 1440p and 4K whatever GUI scale the player
 * picked: one menu unit is a 480th of the window height (1440p at GUI scale 3), times the
 * "GUI scale" option in the Look card.
 */
public final class MenuScale {
	public static final String[] LABELS = {"50%", "75%", "85%", "90%", "100%", "125%", "150%", "200%"};
	private static final float[] STEPS = {0.5f, 0.75f, 0.85f, 0.9f, 1f, 1.25f, 1.5f, 2f};
	/** Window height in menu units at 100 %. */
	private static final double ROWS = 480.0;

	private MenuScale() {
	}

	public static int index() {
		return Mth.clamp(StrayConfig.get().guiScale, 0, STEPS.length - 1);
	}

	public static void set(int index) {
		StrayConfig.get().guiScale = Mth.clamp(index, 0, STEPS.length - 1);
		UnloadState.markDirty();
	}

	/** The GUI scale option: 1 at 100 %. */
	public static float option() {
		return STEPS[index()];
	}

	private static double gui() {
		Minecraft client = Minecraft.getInstance();
		return client == null || client.getWindow() == null ? 2.0 : Math.max(1.0, client.getWindow().getGuiScale());
	}

	private static int windowHeight() {
		Minecraft client = Minecraft.getInstance();
		int height = client == null || client.getWindow() == null ? 0 : client.getWindow().getHeight();
		return height > 0 ? height : 1080;
	}

	/** Screen pixels per menu unit (fractional). */
	public static double pixels() {
		return windowHeight() / ROWS * option();
	}

	/** Screen pixels per menu unit, whole, for menus in the game's bitmap font. */
	public static long wholePixels() {
		return Math.max(1, Math.round(pixels()));
	}

	/** GUI units per menu unit, for a pose scale. */
	public static float unit() {
		return (float) (pixels() / gui());
	}

	/** {@link #unit()} on whole screen pixels. */
	public static float wholeUnit() {
		return (float) (wholePixels() / gui());
	}

	/**
	 * The view scale of the menus that are drawn at 75 % (profile viewer, wardrobe, loadouts):
	 * that size at 1440p GUI scale 3, kept on every screen, but never bigger than the screen.
	 */
	public static float view(float windowW, float windowH, float screenW, float screenH) {
		return view(windowW, windowH, screenW, screenH, 0.75f);
	}

	/** {@link #view(float, float, float, float)} at {@code size} of the menu scale instead of 75 %. */
	public static float view(float windowW, float windowH, float screenW, float screenH, float size) {
		float want = size * unit();
		float fit = Math.min((screenW - 8f) / Math.max(1f, windowW), (screenH - 8f) / Math.max(1f, windowH));
		return Math.max(0.2f, Math.min(want, fit));
	}

	/**
	 * A window's left (or top) edge, moved so the window, drawn at {@code scale} around its
	 * centre, stays on screen; centred when it can't.
	 */
	public static float keepOnScreen(float pos, float size, float screen, float scale) {
		float half = size * scale * 0.5f;
		float lo = 4f + half;
		float hi = screen - 4f - half;
		float centre = lo > hi ? screen * 0.5f : Mth.clamp(pos + size * 0.5f, lo, hi);
		return centre - size * 0.5f;
	}

	/** A {@link ScaledScreen}'s size in its own units, from the game's GUI-scaled size. */
	public static int screenSize(int guiSize) {
		return Math.max(1, Math.round(guiSize / wholeUnit()));
	}
}
