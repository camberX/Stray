package dev.stray.client.render;

import dev.stray.client.config.StrayConfig;
import dev.stray.client.ui.MenuFont;
import dev.stray.client.ui.Theme;
import java.util.Collection;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.LerpingBossEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.BossEvent;

/** Themed boss bar: the bars at the top of the screen drawn in Stray's style instead of the vanilla sprites. */
public final class ThemedBossBar {
	private static final int WIDTH = 182;
	private static final int HEIGHT = 6;

	private ThemedBossBar() {
	}

	public static void render(GuiGraphicsExtractor graphics, Collection<LerpingBossEvent> events) {
		Font font = Minecraft.getInstance().font;
		int screenW = graphics.guiWidth();
		int x = screenW / 2 - WIDTH / 2;
		int y = 12;
		boolean bossColor = StrayConfig.get().themedBossBarBossColor;
		for (LerpingBossEvent event : events) {
			float progress = Math.max(0f, Math.min(1f, event.getProgress()));
			int fill = bossColor ? 0xFF000000 | rgb(event.getColor()) : Theme.ACCENT;
			GuiDraw.roundedFine(graphics, x, y, WIDTH, HEIGHT, 3, Theme.HUD_TRACK);
			if (progress > 0f) {
				GuiDraw.roundedFine(graphics, x, y, Math.max(HEIGHT, WIDTH * progress), HEIGHT, 3, fill);
			}
			int notches = notches(event.getOverlay());
			for (int i = 1; i < notches; i++) {
				float nx = x + WIDTH * i / (float) notches;
				GuiDraw.fillSmooth(graphics, nx, y + 1, 1, HEIGHT - 2, Theme.withAlpha(Theme.HUD_WINDOW, 0xB0));
			}
			Component name = MenuFont.hudText(event.getName());
			GuiDraw.text(graphics, font, name, screenW / 2f - font.width(name) / 2f, y - 9, 0xFFFFFFFF, true);
			y += 10 + font.lineHeight;
			if (y >= graphics.guiHeight() / 3) {
				break;
			}
		}
	}

	private static int notches(BossEvent.BossBarOverlay overlay) {
		return switch (overlay) {
			case PROGRESS -> 0;
			case NOTCHED_6 -> 6;
			case NOTCHED_10 -> 10;
			case NOTCHED_12 -> 12;
			case NOTCHED_20 -> 20;
		};
	}

	private static int rgb(BossEvent.BossBarColor color) {
		return switch (color) {
			case PINK -> 0xEC4FC2;
			case BLUE -> 0x2FB5FF;
			case RED -> 0xEC3B3B;
			case GREEN -> 0x4FEC4F;
			case YELLOW -> 0xECD94F;
			case PURPLE -> 0x9B4FEC;
			case WHITE -> 0xECECEC;
		};
	}
}
