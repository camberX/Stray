package dev.stray.client.render;

import dev.stray.client.config.StrayConfig;
import dev.stray.client.ui.Theme;
import net.minecraft.client.gui.GuiGraphicsExtractor;

public final class HudChrome {

	private static boolean hudPass;
	/** This draw skips accent strokes. Inventory HUD minimal uses it. */
	private static boolean neutralOutline;

	private HudChrome() {
	}

	public static void beginHud() {
		hudPass = true;
		element = null;
	}

	public static void endHud() {
		hudPass = false;
		element = null;
	}

	private static boolean measuring;

	/** While on, text is made (and measured) as the HUD draws it. Returns what it was before. */
	public static boolean measure(boolean on) {
		boolean before = measuring;
		measuring = on;
		return before;
	}

	/** Whether text made now is for the HUD, so it follows the HUD font setting. */
	public static boolean hudText() {
		return hudPass || measuring;
	}

	/** The HUD element being drawn, so its background toggle applies. */
	private static HudLayout.Id element;

	public static void element(HudLayout.Id id) {
		element = id;
	}

	/** The element about to be drawn at {@code box}, for those that don't go through {@link HudLayout#apply}. */
	public static void element(GuiGraphicsExtractor graphics, HudLayout.Box box) {
		element = box.id();
		HudGlow.draw(graphics, box);
	}

	public static HudLayout.Id element() {
		return element;
	}

	/** False when the element being drawn has its background turned off. */
	public static boolean background() {
		return element == null || HudLayout.background(element);
	}

	/** HUD text drawn in the Shadow style (Google Sans Flex, no shadow): true while the HUD draws. */
	public static boolean shadowInk() {
		return hudPass;
	}

	public static void neutralOutline(boolean neutral) {
		neutralOutline = neutral;
	}

	/** Black, or the accent color when accent outlines are on. */
	public static int outline() {
		if (neutralOutline) {
			return 0xFF000000;
		}
		return StrayConfig.get().accentOutlines ? Theme.ACCENT : 0xFF000000;
	}

	public static void panel(
		GuiGraphicsExtractor graphics,
		float x,
		float y,
		float w,
		float h,
		float radius,
		int fill,
		int outline,
		int accent
	) {
		if (!background()) {
			return;
		}
		HudGlow.around(graphics, x, y, w, h, dev.stray.client.ui.SignatureLook.WINDOW_R, 1f);
		dev.stray.client.ui.ShadowLook.panel(graphics, x, y, w, h, dev.stray.client.ui.ShadowLook.HUD_R, Theme.HUD_WINDOW);
	}

	public static void panel(
		GuiGraphicsExtractor graphics,
		float x,
		float y,
		float w,
		float h,
		float radius,
		int fill,
		int outline
	) {
		panel(graphics, x, y, w, h, radius, fill, outline, 0);
	}

	/** Sharp transparent-black box with a half-pixel outline, matching the click GUI. */
	public static void box(GuiGraphicsExtractor graphics, float x, float y, float w, float h, int fill) {
		if (w < 1f || h < 1f) {
			return;
		}
		dev.stray.client.ui.SignatureLook.panel(graphics, x, y, w, h, Theme.withAlpha(0, Math.max(0xC8, (fill >>> 24) & 0xFF)));
		return;

		// Skeet: a near-black edge around the dark grey.
	}

	/** Progress bars and chips. */
	public static void rounded(GuiGraphicsExtractor graphics, float x, float y, float w, float h, float radius, int color) {
		GuiDraw.rounded(graphics, x, y, w, h, radius, color);
	}

	public static void slot(GuiGraphicsExtractor graphics, float x, float y, float size, boolean selected) {
		dev.stray.client.ui.SignatureLook.control(graphics, x, y, size, size, false, selected);
		return;
	}
}
