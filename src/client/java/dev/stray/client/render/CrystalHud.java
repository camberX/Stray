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
	private static final float WIDTH = 96;
	private static final float PAD = 4;
	private static final float LINE = 9.5f;

	private CrystalHud() {
	}

	public static float width() {
		return WIDTH;
	}

	public static float height() {
		return PAD * 2 + Crystals.NAMES.length * LINE - 1;
	}

	public static void extract(GuiGraphicsExtractor graphics) {
		Minecraft client = Minecraft.getInstance();
		StrayConfig config = StrayConfig.get();
		boolean editor = HudLayout.editorOpen();
		if (client.player == null || client.gui.hud.isHidden() || !config.crystalsOn() || !SkyblockLocation.inCrystalHollows() && !editor) {
			return;
		}
		Font font = client.font;
		boolean known = Crystals.known();
		HudLayout.apply(graphics, font, HudLayout.Id.CRYSTALS, () -> {
			HudChrome.panel(graphics, 0, 0, WIDTH, height(), 4, Theme.WINDOW, Theme.LINE);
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
