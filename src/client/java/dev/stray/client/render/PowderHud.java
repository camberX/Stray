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
	static final float WIDTH = 96;
	private static final float PAD = 4;
	private static final float LINE = 10f;
	private static final float ICON = 8f;

	/** A powder by its name in {@link MiningInfo#powders()}. */
	private record Powder(String name, int color, Supplier<ItemStack> dye) {
		Powder(String name, int color, DyeColor dye) {
			this(name, color, SafeStacks.lazy(() -> Items.DYE.pick(dye)));
		}
	}

	private static final Powder[] POWDERS = {
		new Powder("Mithril", 0xFF55FF55, DyeColor.LIME),
		new Powder("Gemstone", 0xFFFF55FF, DyeColor.PINK),
		new Powder("Glacite", 0xFF55FFFF, DyeColor.LIGHT_BLUE)
	};
	static final float HEIGHT = PAD * 2 + POWDERS.length * LINE - 1;

	private PowderHud() {
	}

	public static void extract(GuiGraphicsExtractor graphics) {
		if (HudLayout.hudOff() || !StrayConfig.get().powdersOn() || !MiningTracker.inMiningIsland() && !HudLayout.editorOpen()) {
			return;
		}
		Minecraft client = Minecraft.getInstance();
		Font font = client.font;
		Map<String, Long> amounts = MiningInfo.powders();
		HudLayout.apply(graphics, font, HudLayout.Id.POWDERS, () -> {
			HudChrome.panel(graphics, 0, 0, WIDTH, HEIGHT);
			float y = PAD;
			for (int i = 0; i < POWDERS.length; i++) {
				Powder powder = POWDERS[i];
				HudChrome.item(graphics, client.player, powder.dye.get(), PAD, y - 0.5f, ICON / 16f, 91 + i);
				GuiDraw.small(graphics, font, powder.name, PAD + ICON + 3, y, Theme.TEXT);
				Long amount = amounts.get(powder.name);
				HudChrome.right(graphics, font, amount == null ? "?" : compact(amount), WIDTH - PAD, y, amount == null ? Theme.MUTED : powder.color);
				y += LINE;
			}
		});
	}

	static String compact(long value) {
		return value >= 1_000_000 ? String.format(Locale.ROOT, "%.2fm", value / 1_000_000.0)
			: value >= 10_000 ? String.format(Locale.ROOT, "%.1fk", value / 1_000.0)
			: String.format(Locale.ROOT, "%,d", value);
	}
}
