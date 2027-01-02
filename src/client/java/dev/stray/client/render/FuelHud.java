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
	static final float WIDTH = 110;
	private static final float PAD = 4;
	static final float HEIGHT = PAD * 2 + 9 + 4;

	private FuelHud() {
	}

	public static void extract(GuiGraphicsExtractor graphics) {
		StrayConfig config = StrayConfig.get();
		if (HudLayout.hudOff() || !config.fuelOn() || MiningInfo.fuel() < 0 && !HudLayout.editorOpen()) {
			return;
		}
		Font font = Minecraft.getInstance().font;
		long fuel = Math.max(0, MiningInfo.fuel());
		long max = MiningInfo.fuelMax();
		float f = max > 0 && MiningInfo.fuel() >= 0 ? Math.min(1f, fuel / (float) max) : 0f;
		HudLayout.apply(graphics, font, HudLayout.Id.FUEL, () -> {
			HudChrome.panel(graphics, 0, 0, WIDTH, HEIGHT);
			GuiDraw.small(graphics, font, "Fuel", PAD, PAD, Theme.TEXT);
			String value = MiningInfo.fuel() >= 0 ? String.format(Locale.ROOT, "%,d/%,d", fuel, max) : "-";
			HudChrome.right(graphics, font, value, WIDTH - PAD, PAD, Theme.MUTED);
			float barW = WIDTH - PAD * 2;
			float barY = PAD + 10;
			GuiDraw.rounded(graphics, PAD, barY, barW, 2.4f, 1.2f, Theme.HUD_TRACK);
			if (barW * f > 0.5f) {
				GuiDraw.rounded(graphics, PAD, barY, Math.max(2f, barW * f), 2.4f, 1.2f, f < 0.2f ? config.mineColorMissing : config.mineColorWorking);
			}
		});
	}
}
