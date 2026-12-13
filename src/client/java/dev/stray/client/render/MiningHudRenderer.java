package dev.stray.client.render;

import dev.stray.client.config.StrayConfig;
import dev.stray.client.mining.MiningTracker;
import dev.stray.client.mining.ScathaTimer;
import dev.stray.client.ui.Anim;
import dev.stray.client.ui.MenuFont;
import dev.stray.client.ui.Theme;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

import java.util.List;

public final class MiningHudRenderer {
	public static final float WIDTH = 148;
	private static final float PAD = 5;
	private static final float SCATHA_LINE = 10;
	private static final float HEAD = 12;
	private static final float BAR = 2.2f;
	private static final float COMM_BAR = 2.4f;
	private static final float ROW = 16;
	private static final float RATE_ROW = 11;
	private static final int PROGRESS_LOW = 0xF87171;
	private static final int PROGRESS_MID = 0xF5C16C;

	private MiningHudRenderer() {
	}

	public static void init() {
	}

	public static float drawWidth() {
		return WIDTH;
	}

	public static float scathaWidth(Font font) {
		return GuiDraw.smallWidth(font, ScathaTimer.label()) + PAD * 2f + 2f;
	}

	public static float scathaHeight() {
		return PAD * 2f + SCATHA_LINE;
	}

	public static float drawHeight() {
		MiningTracker.Snapshot snap = MiningTracker.snapshot();
		if (!snap.present() && !HudLayout.editorOpen()) {
			return 0;
		}
		return heightOf(snap);
	}

	static void extract(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker) {
		Minecraft client = Minecraft.getInstance();
		if (client.player == null || client.gui.hud.isHidden()) {
			return;
		}
		drawScatha(graphics, client.font);
		MiningTracker.Snapshot snap = MiningTracker.snapshot();
		if (snap.alertT() > 0f) {
			drawAlert(graphics, client.font, graphics.guiWidth(), graphics.guiHeight(), snap);
		}
		StrayConfig config = StrayConfig.get();
		if (!config.miningHudOn()) {
			return;
		}
		if (!snap.present() && !HudLayout.editorOpen()) {
			return;
		}
		HudLayout.Box box = HudLayout.box(HudLayout.Id.MINING, client.font, graphics.guiWidth(), graphics.guiHeight());
		HudChrome.element(HudLayout.Id.MINING);
		draw(graphics, client.font, box.x(), box.y(), HudLayout.scale(HudLayout.Id.MINING), snap);
	}

	public static void draw(GuiGraphicsExtractor graphics, Font font, float x, float y, float scale, MiningTracker.Snapshot snap) {
		float h = heightOf(snap);
		graphics.pose().pushMatrix();
		graphics.pose().translate(x, y);
		if (scale != 1.0f) {
			graphics.pose().scale(scale, scale);
		}

		HudChrome.panel(graphics, 0, 0, WIDTH, h, 5, Theme.WINDOW, Theme.LINE);
		String ability = clip(font, snap.ability(), WIDTH - PAD * 2 - 36);
		GuiDraw.small(graphics, font, ability, PAD + 2, PAD, Theme.TEXT);
		int readyColor = snap.abilityReady() ? Theme.ACCENT : Theme.MUTED;
		GuiDraw.small(
			graphics,
			font,
			snap.abilityLabel(),
			WIDTH - PAD - GuiDraw.smallWidth(font, snap.abilityLabel()),
			PAD,
			readyColor
		);
		float barX = PAD + 2;
		float barW = WIDTH - PAD * 2 - 2;
		float barY = PAD + HEAD;
		HudChrome.rounded(graphics, barX, barY, barW, BAR, 1.1f, Theme.HUD_TRACK);
		float filled = Math.max(snap.abilityReady() ? barW : 0f, barW * snap.abilityProgress());
		if (filled > 0.4f) {
			HudChrome.rounded(graphics, barX, barY, filled, BAR, 1.1f, snap.abilityReady() ? Theme.ACCENT : Theme.ACCENT_DIM);
		}

		List<MiningTracker.Commission> commissions = snap.commissions();
		float rowY = PAD + HEAD + BAR + 4;
		if (commissions.isEmpty()) {
			GuiDraw.small(graphics, font, "No commissions", PAD + 2, rowY, Theme.MUTED);
		} else {
			for (MiningTracker.Commission commission : commissions) {
				int progressColor = progressColor(commission);
				String name = clip(font, commission.name(), WIDTH - PAD * 2 - 28);
				GuiDraw.small(graphics, font, name, PAD + 2, rowY, commission.done() ? Theme.ACCENT : Theme.TEXT);
				String progress = MiningTracker.shown(commission);
				GuiDraw.small(
					graphics,
					font,
					progress,
					WIDTH - PAD - GuiDraw.smallWidth(font, progress),
					rowY,
					progressColor
				);
				float commBarY = rowY + 10;
				HudChrome.rounded(graphics, barX, commBarY, barW, COMM_BAR, 1.2f, Theme.HUD_TRACK);
				float amount = Math.max(commission.fraction() > 0f ? 2f : 0f, barW * commission.fraction());
				if (amount > 0.5f) {
					HudChrome.rounded(graphics, barX, commBarY, amount, COMM_BAR, 1.2f, progressColor);
				}
				rowY += ROW;
			}
		}
		if (ratesShown()) {
			// SBO-style rows: name, count, rate per hour; then playtime (Paused when stopped).
			HudChrome.rounded(graphics, barX, rowY + 1, barW, 0.6f, 0.3f, Theme.LINE);
			rowY += 4;
			dev.stray.client.mining.CommissionRates.View rates = dev.stray.client.mining.CommissionRates.view();
			rateRow(graphics, font, rowY, "Commissions", dev.stray.client.mining.CommissionRates.number(rates.commissions()),
				dev.stray.client.mining.CommissionRates.rate(rates.perHour(rates.commissions())));
			rowY += RATE_ROW;
			rateRow(graphics, font, rowY, "HOTM XP", dev.stray.client.mining.CommissionRates.number(rates.xp()),
				dev.stray.client.mining.CommissionRates.rate(rates.perHour(rates.xp())));
			rowY += RATE_ROW;
			rateRow(graphics, font, rowY, "Playtime", dev.stray.client.mining.CommissionRates.time(rates.playMs()), rates.paused() ? "Paused" : "");
		}
		graphics.pose().popMatrix();
	}

	private static void drawScatha(GuiGraphicsExtractor graphics, Font font) {
		StrayConfig config = StrayConfig.get();
		if (!config.scathaOn() || (!ScathaTimer.active() && !HudLayout.editorOpen())) {
			return;
		}
		boolean live = ScathaTimer.active();
		String text = ScathaTimer.label();
		int color = live && ScathaTimer.secondsLeft() <= 10 ? 0xFFFF5A4A : Theme.ACCENT;
		float width = scathaWidth(font);
		float height = scathaHeight();
		HudLayout.Box box = HudLayout.box(HudLayout.Id.SCATHA, font, graphics.guiWidth(), graphics.guiHeight());
		HudChrome.element(HudLayout.Id.SCATHA);
		graphics.pose().pushMatrix();
		graphics.pose().translate(box.x(), box.y());
		float scale = HudLayout.scale(HudLayout.Id.SCATHA);
		if (scale != 1f) {
			graphics.pose().scale(scale, scale);
		}
		HudChrome.panel(graphics, 0, 0, width, height, 5, Theme.HUD_WINDOW, Theme.HUD_LINE);
		GuiDraw.small(graphics, font, text, PAD + 1, PAD, color);
		graphics.pose().popMatrix();
	}

	private static void drawAlert(GuiGraphicsExtractor graphics, Font font, int guiW, int guiH, MiningTracker.Snapshot snap) {
		float t = snap.alertT();
		float fade = t > 0.75f ? 1f : t / 0.75f;
		Component title = alertLine("READY");
		Component name = alertLine(snap.alertName());
		float w = Math.max(132, GuiDraw.hudWidth(font, name) + 24);
		float h = 36;
		float x = (guiW - w) * 0.5f;
		float y = guiH * 0.28f;
		int pane = Anim.fade(Theme.HUD_WINDOW, fade);
		int accent = Anim.fade(Theme.ACCENT, fade);
		graphics.pose().pushMatrix();
		HudChrome.rounded(graphics, x, y, w, h, 6, pane);
		GuiDraw.hud(graphics, font, title, x + (w - GuiDraw.hudWidth(font, title)) * 0.5f, y + 6, accent);
		GuiDraw.hud(graphics, font, name, x + (w - GuiDraw.hudWidth(font, name)) * 0.5f, y + 18, accent);
		graphics.pose().popMatrix();
	}

	private static Component alertLine(String value) {
		return MenuFont.body(value == null ? "" : value).copy().withStyle(style -> style.withBold(true));
	}

	private static float heightOf(MiningTracker.Snapshot snap) {
		int rows = Math.max(1, snap.commissions().size());
		return PAD + HEAD + BAR + 4 + rows * ROW + (ratesShown() ? 4 + RATE_ROW * 3 - 2 : 0) + PAD;
	}

	private static boolean ratesShown() {
		return dev.stray.client.config.StrayConfig.get().commissionRates;
	}

	private static void rateRow(GuiGraphicsExtractor graphics, Font font, float y, String name, String value, String rate) {
		GuiDraw.small(graphics, font, name, PAD + 2, y, Theme.TEXT);
		float right = WIDTH - PAD;
		if (!rate.isEmpty()) {
			right -= GuiDraw.smallWidth(font, rate);
			GuiDraw.small(graphics, font, rate, right, y, Theme.MUTED);
			right -= 5;
		}
		GuiDraw.small(graphics, font, value, right - GuiDraw.smallWidth(font, value), y, Theme.ACCENT);
	}

	private static int progressColor(MiningTracker.Commission commission) {
		if (commission.done() || commission.fraction() >= 0.999f) {
			return Theme.ACCENT;
		}
		float t = Math.max(0f, Math.min(1f, commission.fraction()));
		int rgb;
		if (t < 0.5f) {
			rgb = Theme.mix(PROGRESS_LOW, PROGRESS_MID, t / 0.5f);
		} else {
			rgb = Theme.mix(PROGRESS_MID, Theme.ACCENT & 0xFFFFFF, (t - 0.5f) / 0.5f);
		}
		return 0xFF000000 | rgb;
	}

	private static String clip(Font font, String value, float max) {
		return GuiDraw.ellipsize(font, value, max, true);
	}
}
