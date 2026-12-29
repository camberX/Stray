package dev.stray.client.hud;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

/**
 * Stray's one title, in the style of Zyryon's {@code title()}: plain centred text (no box), the
 * title {@code offset} pixels above the crosshair and the subtitle {@code offset} below it, half a
 * size smaller, with colour codes ({@code &} or {@code §}) and an optional shadow, for a set time.
 * A new title replaces the current one. Every alert title in Stray goes through here.
 */
public final class StrayTitle {
	/** Defaults for callers that don't pick their own. */
	public static final int OFFSET = 25;
	public static final float SCALE = 2.5f;
	public static final boolean SHADOW = true;

	private record Shown(Component title, Component subtitle, int color, long until, int offset, float scale, boolean shadow) {
	}

	private static volatile Shown shown;

	private StrayTitle() {
	}

	/**
	 * Same arguments as Zyryon's {@code title(title, subtitle, Duration, CrosshairOffset, Scale, Shadow)}.
	 *
	 * @param durationMs how long it shows, in milliseconds
	 * @param offset     pixels from the crosshair: title above, subtitle below
	 * @param scale      title scale; the subtitle is {@code scale - 0.5}
	 */
	public static void show(String title, String subtitle, int durationMs, int offset, float scale, boolean shadow) {
		show(codes(title), codes(subtitle), 0xFFFFFF, durationMs, offset, scale, shadow);
	}

	/** Title and subtitle with colour codes, default offset, scale and shadow. */
	public static void show(String title, String subtitle, int durationMs) {
		show(title, subtitle, durationMs, OFFSET, SCALE, SHADOW);
	}

	/** A title in one colour (0xRRGGBB), no subtitle. */
	public static void show(String title, int rgb, int durationMs) {
		show(codes(title), Component.empty(), rgb, durationMs, OFFSET, SCALE, SHADOW);
	}

	/** Already-built components (their own styles and colours win). */
	public static void show(Component title, Component subtitle, int durationMs) {
		show(title, subtitle, 0xFFFFFF, durationMs, OFFSET, SCALE, SHADOW);
	}

	public static void show(Component title, Component subtitle, int rgb, int durationMs, int offset, float scale, boolean shadow) {
		shown = new Shown(title == null ? Component.empty() : title, subtitle == null ? Component.empty() : subtitle,
			0xFF000000 | rgb, System.currentTimeMillis() + Math.max(0, durationMs), offset, scale, shadow);
	}

	public static void clear() {
		shown = null;
	}

	/** The title showing now, to take down later with {@link #clear(Object)}; null when none is. */
	public static Object current() {
		return shown;
	}

	/** Takes down this one title, unless another has replaced it. */
	public static void clear(Object title) {
		if (title != null && shown == title) {
			shown = null;
		}
	}

	/** True while a title is showing (vanilla titles are hidden meanwhile so they don't overlap). */
	public static boolean active() {
		Shown current = shown;
		return current != null && System.currentTimeMillis() < current.until;
	}

	public static void extract(GuiGraphicsExtractor graphics) {
		Shown current = shown;
		if (current == null) {
			return;
		}
		if (System.currentTimeMillis() >= current.until) {
			shown = null;
			return;
		}
		Font font = Minecraft.getInstance().font;
		float cx = graphics.guiWidth() / 2f;
		float cy = graphics.guiHeight() / 2f;
		draw(graphics, font, current.title, cx, cy - current.offset, current.scale, current.color, current.shadow);
		draw(graphics, font, current.subtitle, cx, cy + current.offset, current.scale - 0.5f, current.color, current.shadow);
	}

	/** Centred on {@code x}, top at {@code y}, like ChatTriggers' Text with align CENTER. */
	private static void draw(GuiGraphicsExtractor graphics, Font font, Component text, float x, float y, float scale, int color, boolean shadow) {
		if (text.getString().isEmpty() || scale <= 0f) {
			return;
		}
		graphics.pose().pushMatrix();
		graphics.pose().translate(x, y);
		graphics.pose().scale(scale, scale);
		Component shown = dev.stray.client.ui.MenuFont.hudText(text);
		graphics.text(font, shown, -font.width(shown) / 2, 0, color, shadow);
		graphics.pose().popMatrix();
	}

	/** {@code &} colour codes as Minecraft's {@code §}. */
	private static Component codes(String text) {
		if (text == null || text.isEmpty()) {
			return Component.empty();
		}
		return Component.literal(text.replaceAll("&(?=[0-9a-fk-orA-FK-OR])", "\u00a7"));
	}
}
