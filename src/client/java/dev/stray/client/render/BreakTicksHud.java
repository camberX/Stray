package dev.stray.client.render;

import dev.stray.client.config.StrayConfig;
import dev.stray.client.mining.BreakTicks;
import dev.stray.client.ui.Theme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/** Break progress HUD: ticks you've been breaking the block / ticks it takes, e.g. "3/9". */
public final class BreakTicksHud {
	private static final float PAD = 4;

	private BreakTicksHud() {
	}

	private static String text() {
		if (HudLayout.editorOpen() && BreakTicks.broken() <= 0) {
			return "3/9";
		}
		int needed = BreakTicks.needed();
		String goal = needed < 0 ? "?" : needed == 0 ? "-" : String.valueOf(needed);
		return BreakTicks.broken() + "/" + goal;
	}

	private static String label() {
		return BreakTicks.needed() == 0 && BreakTicks.broken() > 0 ? "Too weak" : "Ticks";
	}

	public static float width(Font font) {
		return PAD * 3 + GuiDraw.smallWidth(font, "Too weak") + GuiDraw.smallWidth(font, "000/000");
	}

	public static float height() {
		return PAD * 2 + 9;
	}

	public static void extract(GuiGraphicsExtractor graphics) {
		Minecraft client = Minecraft.getInstance();
		StrayConfig config = StrayConfig.get();
		boolean editor = HudLayout.editorOpen();
		if (client.player == null || client.gui.hud.isHidden() || !config.breakProgress || !config.breakTicksHud || BreakTicks.broken() <= 0 && !editor) {
			return;
		}
		Font font = client.font;
		String value = text();
		int needed = BreakTicks.needed();
		int color = needed > 0 && BreakTicks.broken() >= needed ? 0xFF55FF55 : needed == 0 ? 0xFFFF5555 : Theme.TEXT;
		float w = width(font);
		HudLayout.apply(graphics, font, HudLayout.Id.BREAK_TICKS, () -> {
			HudChrome.panel(graphics, 0, 0, w, height(), 4, Theme.WINDOW, Theme.LINE);
			GuiDraw.small(graphics, font, label(), PAD, PAD, Theme.MUTED);
			GuiDraw.small(graphics, font, value, w - PAD - GuiDraw.smallWidth(font, value), PAD, color);
		});
	}
}
