package dev.stray.client.render;

import dev.stray.client.config.StrayConfig;
import dev.stray.client.location.SkyblockLocation;
import dev.stray.client.mining.Crystals;
import dev.stray.client.ui.Theme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/** Crystals: its own small HUD in the Crystal Hollows, one "Jade: Placed / Collected / Missing" line each (NEU's layout). */
public final class CrystalHud {
	static final float WIDTH = 96;
	private static final float PAD = 4;
	private static final float LINE = 9.5f;
	static final float HEIGHT = PAD * 2 + Crystals.NAMES.length * LINE - 1;

	private CrystalHud() {
	}

	public static void extract(GuiGraphicsExtractor graphics) {
		StrayConfig config = StrayConfig.get();
		if (HudLayout.hudOff() || !config.crystalsOn() || !SkyblockLocation.inCrystalHollows() && !HudLayout.editorOpen()) {
			return;
		}
		Font font = Minecraft.getInstance().font;
		boolean known = Crystals.known();
		HudLayout.apply(graphics, font, HudLayout.Id.CRYSTALS, () -> {
			HudChrome.panel(graphics, 0, 0, WIDTH, HEIGHT);
			float y = PAD;
			for (int i = 0; i < Crystals.NAMES.length; i++) {
				Crystals.State state = Crystals.state(i);
				String word = !known ? "?" : switch (state) {
					case PLACED -> "Placed";
					case FOUND -> "Collected";
					default -> "Missing";
				};
				int color = !known ? Theme.MUTED : switch (state) {
					case PLACED -> config.mineColorPlaced;
					case FOUND -> config.mineColorFound;
					default -> config.mineColorMissing;
				};
				String name = Crystals.NAMES[i] + ": ";
				GuiDraw.small(graphics, font, name, PAD, y, Theme.TEXT);
				GuiDraw.small(graphics, font, word, PAD + GuiDraw.smallWidth(font, name), y, color);
				y += LINE;
			}
		});
	}
}
