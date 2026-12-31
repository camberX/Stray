package dev.stray.client.menu;

import dev.stray.client.config.StrayConfig;
import dev.stray.client.util.Text;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;

import java.util.Locale;

/**
 * Keeps the cursor where it was when a chest menu is replaced by another one.
 * The clock stays fresh while a screen is open, and for a short time after it closes.
 */
public final class NoCursorReset {
	private static long clock = System.currentTimeMillis();
	private static boolean wasNotNull;

	private NoCursorReset() {
	}

	public static void tick(Minecraft client) {
		boolean open = client.gui.screen() != null;
		if (open || wasNotNull) {
			clock = System.currentTimeMillis();
		}
		wasNotNull = open;
	}

	/** Menus the cursor should reset in anyway (the leap menus), when that toggle is on. */
	public static boolean skipped(Screen screen) {
		if (screen == null || !StrayConfig.get().noCursorResetSkipLeap) {
			return false;
		}
		String title = Text.strip(screen.getTitle().getString()).toLowerCase(Locale.ROOT);
		return title.contains("spirit leap") || title.contains("teleport to player");
	}

	public static boolean shouldHookMouse() {
		StrayConfig config = StrayConfig.get();
		return config.noCursorReset && System.currentTimeMillis() - clock < config.noCursorResetTimeout;
	}
}
