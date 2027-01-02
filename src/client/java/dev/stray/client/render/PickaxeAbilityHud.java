package dev.stray.client.render;

import dev.stray.client.config.StrayConfig;
import dev.stray.client.mining.MiningTracker;
import dev.stray.client.ui.MenuFont;
import dev.stray.client.util.Text;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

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
		return Minecraft.getInstance().font.width(MenuFont.hudText("00,00")) - 1 + height() - HEIGHT;
	}

	public static float height() {
		return HEIGHT + (HudLayout.background(HudLayout.Id.PICKAXE_ABILITY) ? 8 : 0);
	}

	public static void extract(GuiGraphicsExtractor graphics) {
		StrayConfig config = StrayConfig.get();
		if (HudLayout.hudOff() || !config.pickaxeAbilityOn()) {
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
		String text = String.format(Locale.ROOT, "%d,%02d", left / 20, left % 20 * 5);
		Font font = Minecraft.getInstance().font;
		HudLayout.apply(graphics, font, HudLayout.Id.PICKAXE_ABILITY, () -> {
			HudChrome.panel(graphics, 0, 0, width(), height());
			// Measured with every digit as 0, so a font with uneven digits doesn't make it wobble.
			float x = (width() - font.width(MenuFont.hudText(Text.zeroDigits(text))) + 1) / 2f;
			GuiDraw.text(graphics, font, MenuFont.hudText(text), x, (height() - HEIGHT) / 2f, config.mineColorWorking, false);
		});
	}
}
