package dev.stray.client.render;

import dev.stray.client.collection.CollectionTracker;
import dev.stray.client.config.StrayConfig;
import dev.stray.client.mining.CommissionRates;
import dev.stray.client.ui.SignatureLook;
import dev.stray.client.ui.Theme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/** The collection picked with /stray collection: its amount, and with a goal how far away that is. */
public final class CollectionHud {
	private static final float WIDTH = 138f;
	private static final float PAD = 5f;
	private static final float LINE = 10f;
	private static final float BAR = 3f;
	private static final float GAP = 10f;

	private CollectionHud() {
	}

	private static CollectionTracker.View shown() {
		return CollectionTracker.active() ? CollectionTracker.view() : CollectionTracker.sample();
	}

	public static float width() {
		CollectionTracker.View view = shown();
		Font font = Minecraft.getInstance().font;
		return Math.max(WIDTH, PAD * 2f + GAP + GuiDraw.smallWidth(font, view.name()) + GuiDraw.smallWidth(font, amount(view)));
	}

	public static float height() {
		return height(shown());
	}

	private static float height(CollectionTracker.View view) {
		float rows = !view.known() ? LINE * 2f : view.goal() <= 0 ? LINE : LINE * 3f + BAR + 4f;
		return PAD * 2f + rows - 1f;
	}

	public static void extract(GuiGraphicsExtractor graphics) {
		Minecraft client = Minecraft.getInstance();
		if (client.player == null || client.gui.hud.isHidden() || !StrayConfig.get().collectionHud) {
			return;
		}
		if (!CollectionTracker.active() && !HudLayout.editorOpen()) {
			return;
		}
		CollectionTracker.View view = shown();
		HudLayout.apply(graphics, client.font, HudLayout.Id.COLLECTION, () -> draw(graphics, client.font, view, width()));
	}

	private static void draw(GuiGraphicsExtractor graphics, Font font, CollectionTracker.View view, float width) {
		HudChrome.panel(graphics, 0, 0, width, height(view), 5, Theme.HUD_WINDOW, Theme.HUD_LINE);
		int accent = SignatureLook.accent();
		float y = PAD;
		row(graphics, font, width, y, view.name(), accent, amount(view), view.known() ? Theme.TEXT : Theme.MUTED);
		y += LINE;
		if (!view.known()) {
			row(graphics, font, width, y, view.loading() ? "Loading your profile" : "Open your Collections menu", Theme.MUTED, "", 0);
			return;
		}
		if (view.goal() <= 0) {
			return;
		}
		float bar = width - PAD * 2f;
		HudChrome.rounded(graphics, PAD, y + 1f, bar, BAR, 1.5f, 0x40FFFFFF);
		float part = (float) Math.min(1d, view.total() / (double) view.goal());
		if (part > 0.005f) {
			HudChrome.rounded(graphics, PAD, y + 1f, Math.max(BAR, bar * part), BAR, 1.5f, accent);
		}
		y += BAR + 4f;
		long eta = view.etaMs();
		row(graphics, font, width, y, view.reached() ? "Goal reached" : CommissionRates.number(view.left()) + " left", view.reached() ? accent : Theme.TEXT,
			eta < 0 ? "" : time(eta), Theme.TEXT);
		boolean rated = !Double.isNaN(view.perHour());
		String rate = !rated ? "" : CommissionRates.rate(view.perHour()) + (view.paused() ? ", paused" : "");
		row(graphics, font, width, y + LINE, "Goal " + CommissionRates.number(view.goal()), Theme.MUTED, rate, view.paused() ? Theme.MUTED : Theme.TEXT);
	}

	private static String amount(CollectionTracker.View view) {
		return view.known() ? CommissionRates.number(view.total()) : "?";
	}

	private static void row(GuiGraphicsExtractor graphics, Font font, float width, float y, String left, int leftColor, String right, int rightColor) {
		GuiDraw.small(graphics, font, left, PAD, y, leftColor);
		if (!right.isEmpty()) {
			GuiDraw.small(graphics, font, right, width - PAD - GuiDraw.smallWidth(font, right), y, rightColor);
		}
	}

	private static String time(long ms) {
		long hours = ms / 3_600_000L;
		return hours >= 100 ? hours / 24 + "d " + hours % 24 + "h" : CommissionRates.time(ms);
	}
}
