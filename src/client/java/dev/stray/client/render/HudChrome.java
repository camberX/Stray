package dev.stray.client.render;

import dev.stray.client.ui.ShadowLook;
import dev.stray.client.ui.SignatureLook;
import dev.stray.client.ui.Theme;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.item.ItemStack;

public final class HudChrome {

	private static boolean hudPass;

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

	/** Sizes and colours are the same for every panel now, so the last four arguments do nothing. */
	public static void panel(GuiGraphicsExtractor graphics, float x, float y, float w, float h, float radius, int fill, int outline) {
		panel(graphics, x, y, w, h);
	}

	public static void panel(GuiGraphicsExtractor graphics, float x, float y, float w, float h) {
		if (background()) {
			HudGlow.around(graphics, x, y, w, h, SignatureLook.WINDOW_R, 1f);
			ShadowLook.panel(graphics, x, y, w, h, ShadowLook.HUD_R, Theme.HUD_WINDOW);
		}
	}

	/** Sharp transparent-black box with a half-pixel outline, matching the click GUI. */
	public static void box(GuiGraphicsExtractor graphics, float x, float y, float w, float h, int fill) {
		if (w >= 1f && h >= 1f) {
			SignatureLook.panel(graphics, x, y, w, h, Theme.withAlpha(0, Math.max(0xC8, (fill >>> 24) & 0xFF)));
		}
	}

	/** Small text that ends at {@code right}. */
	static void right(GuiGraphicsExtractor graphics, Font font, String text, float right, float y, int color) {
		GuiDraw.small(graphics, font, text, right - GuiDraw.smallWidth(font, text), y, color);
	}

	/** An item, smaller than its usual 16 pixels. */
	static void item(GuiGraphicsExtractor graphics, LocalPlayer player, ItemStack stack, float x, float y, float scale, int seed) {
		graphics.pose().pushMatrix();
		graphics.pose().translate(x, y);
		graphics.pose().scale(scale, scale);
		graphics.item(player, stack, 0, 0, seed);
		graphics.pose().popMatrix();
	}

	/** How wide {@link #line} is with this text. */
	static float lineWidth(Font font, String text, float pad) {
		return GuiDraw.smallWidth(font, text) + pad * 2f + 2f;
	}

	/** A panel with one line of text in it. */
	static void line(GuiGraphicsExtractor graphics, Font font, String text, float pad, int color) {
		panel(graphics, 0, 0, lineWidth(font, text, pad), pad * 2f + 10f);
		GuiDraw.small(graphics, font, text, pad + 1, pad, color);
	}

	/** Somewhere to click, in screen coordinates. */
	record Rect(float x, float y, float w, float h) {
		static final Rect EMPTY = new Rect(0, 0, 0, 0);

		boolean contains(double mx, double my) {
			return w > 0 && h > 0 && mx >= x && mx <= x + w && my >= y && my <= y + h;
		}
	}
}
