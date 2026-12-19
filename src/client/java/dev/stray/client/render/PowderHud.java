package dev.stray.client.render;

import dev.stray.client.config.StrayConfig;
import dev.stray.client.item.SafeStacks;
import dev.stray.client.mining.MiningInfo;
import dev.stray.client.mining.MiningTracker;
import dev.stray.client.ui.Theme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.Locale;
import java.util.Map;
import java.util.function.Supplier;

/** Powders: its own small HUD on mining islands, one line per powder with its dye (lime, pink, light blue). */
public final class PowderHud {
	private static final float WIDTH = 96;
	private static final float PAD = 4;
	private static final float LINE = 10f;
	private static final float ICON = 8f;

	private static final String[] NAMES = {"Mithril", "Gemstone", "Glacite"};
	private static final int[] COLORS = {0xFF55FF55, 0xFFFF55FF, 0xFF55FFFF};
	private static final DyeColor[] DYES = {DyeColor.LIME, DyeColor.PINK, DyeColor.LIGHT_BLUE};
	@SuppressWarnings("unchecked")
	private static final Supplier<ItemStack>[] ICONS = new Supplier[DYES.length];

	static {
		for (int i = 0; i < DYES.length; i++) {
			DyeColor dye = DYES[i];
			ICONS[i] = SafeStacks.lazy(() -> Items.DYE.pick(dye));
		}
	}

	private PowderHud() {
	}

	public static float width() {
		return WIDTH;
	}

	public static float height() {
		return PAD * 2 + NAMES.length * LINE - 1;
	}

	public static void extract(GuiGraphicsExtractor graphics) {
		Minecraft client = Minecraft.getInstance();
		StrayConfig config = StrayConfig.get();
		boolean editor = HudLayout.editorOpen();
		if (client.player == null || client.gui.hud.isHidden() || !config.powdersOn() || !MiningTracker.inMiningIsland() && !editor) {
			return;
		}
		Font font = client.font;
		Map<String, Long> powders = MiningInfo.powders();
		HudLayout.apply(graphics, font, HudLayout.Id.POWDERS, () -> {
			HudChrome.panel(graphics, 0, 0, WIDTH, height(), 4, Theme.WINDOW, Theme.LINE);
			float y = PAD;
			for (int i = 0; i < NAMES.length; i++) {
				graphics.pose().pushMatrix();
				graphics.pose().translate(PAD, y - 0.5f);
				graphics.pose().scale(ICON / 16f, ICON / 16f);
				graphics.item(client.player, ICONS[i].get(), 0, 0, 91 + i);
				graphics.pose().popMatrix();
				GuiDraw.small(graphics, font, NAMES[i], PAD + ICON + 3, y, Theme.TEXT);
				Long amount = powders.get(NAMES[i]);
				String value = amount == null ? "?" : compact(amount);
				GuiDraw.small(graphics, font, value, WIDTH - PAD - GuiDraw.smallWidth(font, value), y, amount == null ? Theme.MUTED : COLORS[i]);
				y += LINE;
			}
		});
	}

	private static String compact(long value) {
		if (value >= 1_000_000) {
			return String.format(Locale.ROOT, "%.2fm", value / 1_000_000.0);
		}
		if (value >= 10_000) {
			return String.format(Locale.ROOT, "%.1fk", value / 1_000.0);
		}
		return String.format(Locale.ROOT, "%,d", value);
	}
}
