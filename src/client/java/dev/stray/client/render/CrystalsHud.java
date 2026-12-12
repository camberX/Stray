package dev.stray.client.render;

import dev.stray.client.config.StrayConfig;
import dev.stray.client.location.SkyblockLocation;
import dev.stray.client.mining.Crystals;
import dev.stray.client.ui.Theme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/** Crystal overlay: which of the five crystals you have (found or placed), in the Crystal Hollows. */
public final class CrystalsHud {
	private static final float PAD = 6;
	private static final float LINE = 11;
	private static final float WIDTH = 112;

	private CrystalsHud() {
	}

	private static boolean shown() {
		return StrayConfig.get().crystalsOn() && (SkyblockLocation.inCrystalHollows() || HudLayout.editorOpen());
	}

	public static float width() {
		return WIDTH;
	}

	public static float height() {
		return PAD * 2 + 12 + Crystals.NAMES.length * LINE;
	}

	public static void extract(GuiGraphicsExtractor graphics) {
		Minecraft client = Minecraft.getInstance();
		if (client.player == null || client.gui.hud.isHidden() || !shown()) {
			return;
		}
		Font font = client.font;
		HudLayout.apply(graphics, font, HudLayout.Id.CRYSTALS, () -> {
			HudChrome.panel(graphics, 0, 0, WIDTH, height(), 6, Theme.WINDOW, Theme.LINE);
			String head = "CRYSTALS";
			GuiDraw.small(graphics, font, head, PAD + 2, PAD, Theme.ACCENT);
			String tally = Crystals.known() ? Crystals.have() + "/5" : "?";
			GuiDraw.small(graphics, font, tally, WIDTH - PAD - GuiDraw.smallWidth(font, tally), PAD, Theme.MUTED);
			float y = PAD + 12;
			for (int i = 0; i < Crystals.NAMES.length; i++) {
				Crystals.State state = Crystals.state(i);
				boolean have = state != Crystals.State.MISSING;
				GuiDraw.small(graphics, font, (have ? Crystals.COLORS[i] : "§8") + "◆ " + Crystals.NAMES[i], PAD + 2, y, Theme.TEXT);
				String mark = !Crystals.known() ? "§8?" : switch (state) {
					case PLACED -> "§bPlaced";
					case FOUND -> "§a✔ Found";
					default -> "§c✖";
				};
				GuiDraw.small(graphics, font, mark, WIDTH - PAD - GuiDraw.smallWidth(font, mark), y, Theme.TEXT);
				y += LINE;
			}
		});
	}
}
