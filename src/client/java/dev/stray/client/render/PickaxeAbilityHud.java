package dev.stray.client.render;

import dev.stray.client.config.StrayConfig;
import dev.stray.client.mining.MiningTracker;
import dev.stray.client.ui.Theme;
import dev.stray.client.util.Text;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

import java.util.Locale;

/**
 * Pickaxe ability timer: only the seconds the ability you cast still runs ({@code 12,85}), in server
 * ticks, and nothing at all otherwise. In the game's own font, so a resource pack's font applies.
 * The cooldown is on the Commissions & ability HUD.
 */
public final class PickaxeAbilityHud {
	private static final float HEIGHT = 7;

	private PickaxeAbilityHud() {
	}

	/** Always room for {@code 00,00}, so the box stays put when the number drops below 10. */
	public static float width() {
		// Without the gap after the last digit, plus the background's margins.
		return Minecraft.getInstance().font.width(dev.stray.client.ui.MenuFont.hudText("00,00")) - 1 + height() - HEIGHT;
	}

	public static float height() {
		return HEIGHT + (HudLayout.background(HudLayout.Id.PICKAXE_ABILITY) ? 8 : 0);
	}

	public static void extract(GuiGraphicsExtractor graphics) {
		Minecraft client = Minecraft.getInstance();
		StrayConfig config = StrayConfig.get();
		if (client.player == null || client.gui.hud.isHidden() || !config.pickaxeAbilityOn()) {
			return;
		}
		MiningTracker.Active active = MiningTracker.active();
		// -1 the first time an ability is used: its length is learned when it expires.
		int left = active == null ? 0 : active.ticksLeft();
		if (left <= 0) {
			if (!HudLayout.editorOpen()) {
				return;
			}
			left = 257;
		}
		String text = format(left);
		Font font = client.font;
		HudLayout.apply(graphics, font, HudLayout.Id.PICKAXE_ABILITY, () -> {
			HudChrome.panel(graphics, 0, 0, width(), height(), 4, Theme.WINDOW, Theme.LINE);
			// Measured with every digit as 0, so a font with uneven digits doesn't make it wobble.
			float x = (width() - font.width(dev.stray.client.ui.MenuFont.hudText(Text.zeroDigits(text))) + 1) / 2f;
			GuiDraw.text(graphics, font, dev.stray.client.ui.MenuFont.hudText(text), x, (height() - HEIGHT) / 2f, config.mineColorWorking, false);
		});
	}

	private static String format(int ticks) {
		return String.format(Locale.ROOT, "%d,%02d", ticks / 20, ticks % 20 * 5);
	}
}
