package dev.stray.client.hud;

import dev.stray.client.ui.MenuFont;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

/**
 * Stray's one title, in the style of Zyryon's {@code title()}: plain centred text (no box), the
 * title above the crosshair and the subtitle below it, half a size smaller, with colour codes
 * ({@code &} or {@code §}) and a shadow, for a set time.
 * A new title replaces the current one. Every alert title in Stray goes through here.
 */
public final class StrayTitle {
	/** Pixels from the crosshair: title above, subtitle below. */
	private static final int OFFSET = 25;
	private static final float SCALE = 2.5f;

	private record Shown(Component title, Component subtitle, int color, long until) {
	}

	private static volatile Shown shown;

	private StrayTitle() {
	}

	/** Title and subtitle with colour codes, for that many milliseconds. */
	public static void show(String title, String subtitle, int durationMs) {
		show(codes(title), codes(subtitle), durationMs);
	}

	/** A title in one colour (0xRRGGBB), no subtitle. */
	public static void show(String title, int rgb, int durationMs) {
		show(codes(title), Component.empty(), rgb, durationMs);
	}

	/** Already-built components (their own styles and colours win). */
	public static void show(Component title, Component subtitle, int durationMs) {
		show(title, subtitle, 0xFFFFFF, durationMs);
	}

	private static void show(Component title, Component subtitle, int rgb, int durationMs) {
		shown = new Shown(title == null ? Component.empty() : title, subtitle == null ? Component.empty() : subtitle,
			0xFF000000 | rgb, System.currentTimeMillis() + Math.max(0, durationMs));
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
		draw(graphics, font, current.title, cx, cy - OFFSET, SCALE, current.color);
		draw(graphics, font, current.subtitle, cx, cy + OFFSET, SCALE - 0.5f, current.color);
	}

	/** Centred on {@code x}, top at {@code y}, like ChatTriggers' Text with align CENTER. */
	private static void draw(GuiGraphicsExtractor graphics, Font font, Component text, float x, float y, float scale, int color) {
		if (text.getString().isEmpty()) {
			return;
		}
		graphics.pose().pushMatrix();
		graphics.pose().translate(x, y);
		graphics.pose().scale(scale, scale);
		Component shown = MenuFont.hudText(text);
		graphics.text(font, shown, -font.width(shown) / 2, 0, color, true);
		graphics.pose().popMatrix();
	}

	/** {@code &} colour codes as Minecraft's {@code §}. */
	private static Component codes(String text) {
		return text == null ? Component.empty() : Component.literal(text.replaceAll("&(?=[0-9a-fk-orA-FK-OR])", "\u00a7"));
	}
}
