package dev.stray.client.render;

import dev.stray.client.config.StrayConfig;
import dev.stray.client.location.SkyblockLocation;
import dev.stray.client.mining.CorpseProfit;
import dev.stray.client.ui.SignatureLook;
import dev.stray.client.ui.Theme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.util.ArrayList;
import java.util.List;

/** Corpse profit in a Glacite Mineshaft: the best loot, the keys, and what is left. */
public final class CorpseProfitHud {
	private static final float WIDTH = 138f;
	private static final float PAD = 5f;
	private static final float LINE = 10f;
	private static final float GAP = 10f;
	private static final int GAIN = 0xFF6BD58A;
	private static final int LOSS = 0xFFF87171;

	private record Line(String left, int leftColor, String right, int rightColor) {
	}

	private CorpseProfitHud() {
	}

	private static boolean live() {
		return SkyblockLocation.inMineshaft();
	}

	private static List<Line> lines() {
		CorpseProfit.View view = live() ? CorpseProfit.view() : CorpseProfit.sample();
		List<Line> out = new ArrayList<>();
		out.add(new Line("Corpse profit", SignatureLook.accent(), view.corpses() == 1 ? "1 corpse" : view.corpses() + " corpses", Theme.MUTED));
		if (view.corpses() == 0) {
			return out;
		}
		if (!view.ready()) {
			out.add(new Line("Loading prices", Theme.MUTED, "", 0));
			return out;
		}
		int limit = Math.max(0, StrayConfig.get().corpseProfitRows);
		double rest = 0;
		for (int i = 0; i < view.rows().size(); i++) {
			CorpseProfit.Row row = view.rows().get(i);
			if (i < limit) {
				out.add(new Line(row.amount() + "x " + row.name(), Theme.TEXT, row.value() > 0 ? CorpseProfit.coins(row.value()) : "no price", row.value() > 0 ? Theme.TEXT : Theme.MUTED));
			} else {
				rest += row.value();
			}
		}
		if (rest > 0) {
			out.add(new Line(limit == 0 ? "Loot" : "Other loot", Theme.MUTED, CorpseProfit.coins(rest), Theme.MUTED));
		}
		if (view.keys() > 0) {
			out.add(new Line(view.keys() == 1 ? "1 key" : view.keys() + " keys", Theme.MUTED, "-" + CorpseProfit.coins(view.keyCost()), LOSS));
		}
		int color = view.profit() < 0 ? LOSS : GAIN;
		out.add(new Line("Per corpse", Theme.MUTED, CorpseProfit.coins(view.profit() / view.corpses()), color));
		out.add(new Line("Profit", Theme.TEXT, CorpseProfit.coins(view.profit()), color));
		return out;
	}

	public static float width() {
		return width(Minecraft.getInstance().font, lines());
	}

	public static float height() {
		return height(lines());
	}

	private static float width(Font font, List<Line> lines) {
		float width = WIDTH;
		for (Line line : lines) {
			width = Math.max(width, PAD * 2f + GAP + GuiDraw.smallWidth(font, line.left) + GuiDraw.smallWidth(font, line.right));
		}
		return width;
	}

	private static float height(List<Line> lines) {
		return PAD * 2f + LINE * lines.size() - 1f;
	}

	public static void extract(GuiGraphicsExtractor graphics) {
		Minecraft client = Minecraft.getInstance();
		if (client.player == null || client.gui.hud.isHidden() || !CorpseProfit.hudOn() || !live() && !HudLayout.editorOpen()) {
			return;
		}
		List<Line> lines = lines();
		HudLayout.apply(graphics, client.font, HudLayout.Id.CORPSE_PROFIT, () -> draw(graphics, client.font, lines));
	}

	private static void draw(GuiGraphicsExtractor graphics, Font font, List<Line> lines) {
		float width = width(font, lines);
		HudChrome.panel(graphics, 0, 0, width, height(lines), 5, Theme.HUD_WINDOW, Theme.HUD_LINE);
		float y = PAD;
		for (Line line : lines) {
			GuiDraw.small(graphics, font, line.left, PAD, y, line.leftColor);
			if (!line.right.isEmpty()) {
				GuiDraw.small(graphics, font, line.right, width - PAD - GuiDraw.smallWidth(font, line.right), y, line.rightColor);
			}
			y += LINE;
		}
	}
}
