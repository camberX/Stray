package dev.stray.client.ui;

import dev.stray.client.config.StrayConfig;
import dev.stray.client.render.GuiDraw;
import dev.stray.client.render.TitleBackdrop;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.GenericMessageScreen;
import net.minecraft.client.gui.screens.LevelLoadingScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.multiplayer.ServerReconfigScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

import java.util.Locale;

/**
 * The screens on the way into a world (connecting, joining, loading terrain) in the style of the
 * picked main menu: its background, one line of text and a bar.
 */
public final class LoadingLook {
	/** A loading screen that doesn't keep its text in its title, or knows how far it is. */
	public interface Status {
		Component stray$status();

		/** 0 to 1, or below 0 when nobody knows. */
		float stray$progress();
	}

	private static final float SWEEP_MS = 1400f;

	private LoadingLook() {
	}

	public static boolean is(Screen screen) {
		return screen instanceof LevelLoadingScreen || screen instanceof ConnectScreen || screen instanceof ServerReconfigScreen || screen instanceof GenericMessageScreen;
	}

	/** Whether this screen is drawn here instead of by the game. */
	public static boolean applies(Screen screen) {
		return is(screen) && MenuLayouts.active();
	}

	/**
	 * A loading screen with a background that is part of the GUI, over a world that's still loaded:
	 * glass would show that world through the background.
	 */
	static boolean hidesWorld() {
		Minecraft client = Minecraft.getInstance();
		return client != null && client.level != null && StrayConfig.get().mainMenuBackground < TitleBackdrop.MOLTEN && applies(client.gui.screen());
	}

	public static void background(GuiGraphicsExtractor graphics, Screen screen) {
		TitleBackdrop.draw(graphics, screen.width, screen.height);
	}

	static float scale(Screen screen) {
		return Math.min(1f, Math.min(screen.width / 640f, screen.height / 400f));
	}

	/** Where a screen's only button goes: under the bar. */
	static float buttonY(Screen screen, int style) {
		float s = scale(screen);
		return style == StrayTitleScreen.MOLTEN ? moltenY(screen) + 62 * s : screen.height * 0.46f + (style == StrayTitleScreen.CARDS ? 40 * s : 34);
	}

	private static float moltenY(Screen screen) {
		return screen.height - 118 * scale(screen);
	}

	static void draw(GuiGraphicsExtractor graphics, Screen screen, int style) {
		Theme.refresh();
		Status status = screen instanceof Status own ? own : null;
		Component message = status == null ? screen.getTitle() : status.stray$status();
		String text = message == null ? "" : message.getString().replaceAll("[.\u2026\\s]+$", "");
		float progress = status == null ? -1f : status.stray$progress();
		float s = scale(screen);
		if (style == StrayTitleScreen.MOLTEN) {
			float x = 58 * s;
			float w = Math.min(300 * s, screen.width - x * 2);
			float y = moltenY(screen);
			float size = big(text, 2.9f * s, screen.width - x * 2);
			dotted(graphics, text, x, y, size);
			bar(graphics, x, y + 40 * s, w, 2f, progress);
			return;
		}
		float cx = screen.width * 0.5f;
		float cy = screen.height * 0.46f;
		if (style == StrayTitleScreen.CARDS) {
			float size = big(text, 2.2f * s, screen.width - 40);
			dotted(graphics, text, cx - width(text, size) * 0.5f, cy - 26 * s, size);
			float w = Math.min(240, screen.width - 40);
			ShadowLook.shadow(graphics, cx - w * 0.5f, cy + 8 * s, w, 14, 7, 12, 0x60);
			MenuLayouts.glass(graphics, cx - w * 0.5f, cy + 8 * s, w, 14, 7, 0f, 1f);
			bar(graphics, cx - w * 0.5f + 7, cy + 8 * s + 5.5f, w - 14, 3f, progress);
			return;
		}
		float w = Math.min(210, screen.width - 20);
		float x = cx - w * 0.5f;
		SignatureLook.window(graphics, x, cy - 20, w, 44, 1f);
		float right = 0f;
		if (progress >= 0f) {
			String percent = Math.round(Mth.clamp(progress, 0f, 1f) * 100f) + "%";
			right = MenuLayouts.width(percent, 1f, false) + 8;
			MenuLayouts.label(graphics, percent, x + w - 4 - right, cy - 9, 1f, SignatureLook.MUTED, false);
		}
		MenuLayouts.label(graphics, MenuLayouts.cut(text, w - 24 - right), x + 12, cy - 9, 1f, SignatureLook.TEXT, false);
		bar(graphics, x + 12, cy + 10, w - 24, 2f, progress);
	}

	private static float big(String text, float size, float room) {
		return Math.min(size, size * room / Math.max(1f, width(text, size)));
	}

	private static String lower(String text) {
		return text.toLowerCase(Locale.ROOT);
	}

	private static float width(String text, float size) {
		return MenuLayouts.width(lower(text) + ".", size, true);
	}

	/** Like the menus' titles: small letters with the accent dot. */
	private static void dotted(GuiGraphicsExtractor graphics, String text, float x, float y, float size) {
		if (text.isEmpty()) {
			return;
		}
		String shown = lower(text);
		MenuLayouts.label(graphics, shown, x, y, size, SignatureLook.TEXT, true);
		MenuLayouts.label(graphics, ".", x + MenuLayouts.width(shown, size, true), y, size, SignatureLook.accent(), true);
	}

	/** Filled as far as it is, or a piece of light running through when nobody knows. */
	private static void bar(GuiGraphicsExtractor graphics, float x, float y, float w, float h, float progress) {
		float r = h * 0.5f;
		GuiDraw.roundedFine(graphics, x, y, w, h, r, 0x33FFFFFF);
		float from = 0f;
		float to = Mth.clamp(progress, 0f, 1f);
		if (progress < 0f) {
			if (ExMotion.reduced()) {
				from = 0.35f;
				to = 0.65f;
			} else {
				float at = (System.nanoTime() / 1_000_000L) % (long) SWEEP_MS / SWEEP_MS;
				float eased = at * at * (3f - 2f * at);
				from = Math.max(0f, eased * 1.35f - 0.35f);
				to = Math.min(1f, eased * 1.35f);
			}
		}
		if ((to - from) * w > h) {
			GuiDraw.roundedFine(graphics, x + from * w, y, (to - from) * w, h, r, SignatureLook.accent());
		}
	}
}
