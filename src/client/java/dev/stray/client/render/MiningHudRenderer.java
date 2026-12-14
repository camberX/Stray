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
			rowY += RATE_ROW - 2;
		}
		StrayConfig config = StrayConfig.get();
		for (Line line : extraLines()) {
			if (line.header()) {
				HudChrome.rounded(graphics, barX, rowY + 1, barW, 0.6f, 0.3f, Theme.LINE);
				rowY += 4;
				if (line.left().equals("FUEL")) {
					long max = dev.stray.client.mining.MiningInfo.fuelMax();
					float f = max > 0 ? Math.max(0f, Math.min(1f, dev.stray.client.mining.MiningInfo.fuel() / (float) max)) : 0f;
					HudChrome.rounded(graphics, barX, rowY + 10, barW, COMM_BAR, 1.2f, Theme.HUD_TRACK);
					if (barW * f > 0.5f) {
						HudChrome.rounded(graphics, barX, rowY + 10, Math.max(2f, barW * f), COMM_BAR, 1.2f, f < 0.2f ? config.mineColorMissing : config.mineColorWorking);
					}
					rowY += 5;
				}
				GuiDraw.small(graphics, font, line.left(), PAD + 2, rowY, Theme.ACCENT);
				if (!line.right().isEmpty()) {
					GuiDraw.small(graphics, font, line.right(), WIDTH - PAD - GuiDraw.smallWidth(font, line.right()), rowY, Theme.MUTED);
				}
			} else {
				float rightW = line.right().isEmpty() ? 0 : GuiDraw.smallWidth(font, line.right()) + 5;
				GuiDraw.small(graphics, font, clip(font, line.left(), WIDTH - PAD * 2 - 2 - rightW), PAD + 2, rowY, line.leftColor());
				if (!line.right().isEmpty()) {
					GuiDraw.small(graphics, font, line.right(), WIDTH - PAD - GuiDraw.smallWidth(font, line.right()), rowY, line.rightColor());
				}
			}
			rowY += RATE_ROW;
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
		float h = PAD + HEAD + BAR + 4 + rows * ROW + (ratesShown() ? 4 + RATE_ROW * 3 - 2 : 0);
		for (Line line : extraLines()) {
			h += RATE_ROW + (line.header() ? 4 : 0) + (line.header() && line.left().equals("FUEL") ? 5 : 0);
		}
		return h + PAD;
	}

	private record Line(String left, String right, int leftColor, int rightColor, boolean header) {
		static Line head(String left, String right) {
			return new Line(left, right, Theme.ACCENT, Theme.MUTED, true);
		}

		static Line row(String left, int leftColor, String right, int rightColor) {
			return new Line(left, right, leftColor, rightColor, false);
		}
	}

	private static final int[] POWDER_COLORS = {0xFF55FF55, 0xFFFF55FF, 0xFF55FFFF};
	private static final String[] POWDERS = {"Mithril", "Gemstone", "Glacite"};

	/** The NEU-style sections under the commissions: each one is shown only when its toggle is on and it has something to show. */
	private static List<Line> extraLines() {
		StrayConfig config = StrayConfig.get();
		boolean editor = HudLayout.editorOpen();
		boolean hollows = dev.stray.client.location.SkyblockLocation.inCrystalHollows();
		java.util.ArrayList<Line> out = new java.util.ArrayList<>();
		boolean dwarven = !hollows || editor;
		if (config.miningFuel) {
			long fuel = dev.stray.client.mining.MiningInfo.fuel();
			if (fuel >= 0 || editor) {
				out.add(Line.head("FUEL", fuel >= 0 ? dev.stray.client.mining.CommissionRates.number(fuel) + "/"
					+ dev.stray.client.mining.CommissionRates.number(dev.stray.client.mining.MiningInfo.fuelMax()) : "-"));
			}
		}
		if (config.miningPowders && dwarven) {
			java.util.Map<String, Long> powders = dev.stray.client.mining.MiningInfo.powders();
			boolean any = false;
			for (int i = 0; i < POWDERS.length; i++) {
				Long amount = powders.get(POWDERS[i]);
				if (amount == null) {
					continue;
				}
				if (!any) {
					out.add(Line.head("POWDER", ""));
					any = true;
				}
				out.add(Line.row(POWDERS[i], Theme.TEXT, dev.stray.client.mining.CommissionRates.number(amount), POWDER_COLORS[i]));
			}
		}
		if (config.miningForges && dwarven) {
			java.util.List<dev.stray.client.mining.MiningInfo.Forge> forges = dev.stray.client.mining.MiningInfo.forges();
			java.util.List<Line> rows = new java.util.ArrayList<>();
			long now = System.currentTimeMillis();
			for (dev.stray.client.mining.MiningInfo.Forge forge : forges) {
				if (forge.locked()) {
					continue;
				}
				if (forge.empty()) {
					rows.add(Line.row(forge.slot() + ") Empty", config.mineColorEmpty, "", config.mineColorEmpty));
					continue;
				}
				boolean ready = forge.ready() || forge.readyAt() <= now;
				int color = ready ? config.mineColorReady : config.mineColorWorking;
				rows.add(Line.row(forge.slot() + ") " + forge.item(), color,
					ready ? "Ready" : dev.stray.client.mining.MiningInfo.time(forge.readyAt() - now), color));
			}
			if (!rows.isEmpty()) {
				out.add(Line.head("FORGE", ""));
				out.addAll(rows);
			}
		}
		if ((config.miningStarCult || config.miningSkyMall) && dwarven) {
			java.util.List<Line> rows = new java.util.ArrayList<>();
			if (config.miningStarCult) {
				long cult = dev.stray.client.mining.MiningInfo.starCult();
				rows.add(cult < 0
					? Line.row("Star Cult", config.mineColorReady, "Now (" + dev.stray.client.mining.MiningInfo.time(-cult) + ")", config.mineColorReady)
					: Line.row("Star Cult", Theme.TEXT, dev.stray.client.mining.MiningInfo.time(cult), config.mineColorWorking));
			}
			if (config.miningSkyMall) {
				String buff = dev.stray.client.mining.MiningInfo.skyMall();
				String next = dev.stray.client.mining.MiningInfo.time(dev.stray.client.mining.MiningInfo.skyMallEndsIn());
				rows.add(Line.row("Sky Mall", Theme.TEXT, "next " + next, Theme.MUTED));
				rows.add(Line.row(buff.isEmpty() ? "Buff not seen today" : buff, buff.isEmpty() ? Theme.MUTED : Theme.ACCENT, "", Theme.MUTED));
			}
			out.add(Line.head("EVENTS", ""));
			out.addAll(rows);
		}
		if (config.crystalsHud && (hollows || editor)) {
			boolean known = dev.stray.client.mining.Crystals.known();
			out.add(Line.head("CRYSTALS", known ? dev.stray.client.mining.Crystals.have() + "/5" : "?"));
			for (int i = 0; i < dev.stray.client.mining.Crystals.NAMES.length; i++) {
				dev.stray.client.mining.Crystals.State state = dev.stray.client.mining.Crystals.state(i);
				boolean have = state != dev.stray.client.mining.Crystals.State.MISSING;
				String mark = !known ? "?" : switch (state) {
					case PLACED -> "Placed";
					case FOUND -> "✔ Found";
					default -> "✖ Missing";
				};
				int color = !known ? Theme.MUTED : switch (state) {
					case PLACED -> config.mineColorPlaced;
					case FOUND -> config.mineColorFound;
					default -> config.mineColorMissing;
				};
				out.add(Line.row((have ? dev.stray.client.mining.Crystals.COLORS[i] : "§8") + "◆ " + dev.stray.client.mining.Crystals.NAMES[i], Theme.TEXT, mark, color));
			}
		}
		return out;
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
