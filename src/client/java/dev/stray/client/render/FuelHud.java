package dev.stray.client.render;

import dev.stray.client.config.StrayConfig;
import dev.stray.client.mining.MiningInfo;
import dev.stray.client.ui.Theme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.util.Locale;

/** Drill fuel: its own small HUD, shown while holding an item with a "Fuel: x/y" line (a drill). */
public final class FuelHud {
	private static final float WIDTH = 110;
	private static final float PAD = 4;

	private FuelHud() {
	}

	public static float width() {
		return WIDTH;
	}

	public static float height() {
		return PAD * 2 + 9 + 4;
	}

	public static void extract(GuiGraphicsExtractor graphics) {
		Minecraft client = Minecraft.getInstance();
		boolean editor = HudLayout.editorOpen();
		if (client.player == null || client.gui.hud.isHidden() || !StrayConfig.get().fuelOn() || MiningInfo.fuel() < 0 && !editor) {
			return;
		}
		Font font = client.font;
		StrayConfig config = StrayConfig.get();
		long fuel = Math.max(0, MiningInfo.fuel());
		long max = MiningInfo.fuelMax();
		float f = max > 0 && MiningInfo.fuel() >= 0 ? Math.min(1f, fuel / (float) max) : 0f;
		HudLayout.apply(graphics, font, HudLayout.Id.FUEL, () -> {
			HudChrome.panel(graphics, 0, 0, WIDTH, height(), 4, Theme.WINDOW, Theme.LINE);
			GuiDraw.small(graphics, font, "Fuel", PAD, PAD, Theme.TEXT);
			String value = MiningInfo.fuel() >= 0 ? String.format(Locale.ROOT, "%,d/%,d", fuel, max) : "-";
			GuiDraw.small(graphics, font, value, WIDTH - PAD - GuiDraw.smallWidth(font, value), PAD, Theme.MUTED);
			float barW = WIDTH - PAD * 2;
			float barY = PAD + 10;
			HudChrome.rounded(graphics, PAD, barY, barW, 2.4f, 1.2f, Theme.HUD_TRACK);
			if (barW * f > 0.5f) {
				HudChrome.rounded(graphics, PAD, barY, Math.max(2f, barW * f), 2.4f, 1.2f, f < 0.2f ? config.mineColorMissing : config.mineColorWorking);
			}
		});
	}
}
