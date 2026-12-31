package dev.stray.client.render;

import dev.stray.client.config.StrayConfig;
import dev.stray.client.mining.CommissionRates;
import dev.stray.client.mining.MiningTracker;
import dev.stray.client.mining.PowderProgress;
import dev.stray.client.ui.Theme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/** Powder mining: the powder being mined with its rate, what is left until it stops giving SkyBlock XP, and that XP. */
public final class PowderMiningHud {
	static final float WIDTH = 138f;
	private static final float PAD = 5f;
	private static final float LINE = 10f;
	private static final float BAR = 3f;
	static final float HEIGHT = PAD * 2f + LINE * 3f + BAR + 4f - 1f;

	private PowderMiningHud() {
	}

	public static void extract(GuiGraphicsExtractor graphics) {
		boolean live = MiningTracker.inMiningIsland();
		if (HudLayout.hudOff() || !StrayConfig.get().powderHudOn() || !live && !HudLayout.editorOpen()) {
			return;
		}
		Font font = Minecraft.getInstance().font;
		PowderProgress.View view = live ? PowderProgress.view() : PowderProgress.sample();
		HudLayout.apply(graphics, font, HudLayout.Id.POWDER_MINING, () -> draw(graphics, font, view));
	}

	private static void draw(GuiGraphicsExtractor graphics, Font font, PowderProgress.View view) {
		HudChrome.panel(graphics, 0, 0, WIDTH, HEIGHT);
		int color = view.kind().color;
		boolean rated = !Double.isNaN(view.perHour());
		String rate = CommissionRates.rate(view.perHour());
		float y = PAD;
		row(graphics, font, y, view.kind().label + " powder", color, rated && view.paused() ? rate + ", paused" : rate, rated && !view.paused() ? Theme.TEXT : Theme.MUTED);
		y += LINE;
		float width = WIDTH - PAD * 2f;
		GuiDraw.rounded(graphics, PAD, y + 1f, width, BAR, 1.5f, 0x40FFFFFF);
		float part = view.known() ? Math.min(1f, view.total() / (float) view.kind().cap) : 0f;
		if (part > 0.005f) {
			GuiDraw.rounded(graphics, PAD, y + 1f, Math.max(BAR, width * part), BAR, 1.5f, color);
		}
		y += BAR + 4f;
		if (!view.known()) {
			row(graphics, font, y, view.loading() ? "Loading your profile" : "Spent powder unknown", Theme.MUTED, "", 0);
			row(graphics, font, y + LINE, "SkyBlock XP", Theme.MUTED, "?", Theme.MUTED);
			return;
		}
		long eta = view.etaMs();
		row(graphics, font, y, view.maxed() ? "Maxed" : PowderHud.compact(view.left()) + " left", view.maxed() ? color : Theme.TEXT,
			eta < 0 ? "" : time(eta), Theme.TEXT);
		row(graphics, font, y + LINE, "SkyBlock XP", Theme.MUTED,
			view.kind().skyblockXp(view.total()) + " / " + view.kind().skyblockXp(view.kind().cap), Theme.TEXT);
	}

	private static void row(GuiGraphicsExtractor graphics, Font font, float y, String left, int leftColor, String right, int rightColor) {
		GuiDraw.small(graphics, font, left, PAD, y, leftColor);
		if (!right.isEmpty()) {
			HudChrome.right(graphics, font, right, WIDTH - PAD, y, rightColor);
		}
	}

	private static String time(long ms) {
		long hours = ms / 3_600_000L;
		return hours >= 100 ? hours / 24 + "d " + hours % 24 + "h" : CommissionRates.time(ms);
	}
}
