package dev.stray.client.render;

import dev.stray.client.config.StrayConfig;
import dev.stray.client.location.SkyblockLocation;
import dev.stray.client.mining.CommissionRates;
import dev.stray.client.mining.MiningInfo;
import dev.stray.client.mining.MiningTracker;
import dev.stray.client.mining.ScathaTimer;
import dev.stray.client.ui.Theme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.util.ArrayList;
import java.util.List;

public final class MiningHudRenderer {
	public static final float WIDTH = 148;
	private static final float PAD = 4;
	private static final float LINE = 9.5f;
	private static final float GAP = 3;
	static final float SCATHA_HEIGHT = PAD * 2f + 10;
	private static final float BAR = 2f;
	private static final int PROGRESS_LOW = 0xF87171;
	private static final int PROGRESS_MID = 0xF5C16C;

	/** Everything the panel can show, for its Hide list. */
	public static final String[] PARTS = {"Pickaxe ability", "Commissions", "Finished commissions", "\"No commissions\" line", "Per hour", "Forge slots", "Empty forges",
		"Star Cult", "Sky Mall", "Sky Mall buff"};
	private static final int ABILITY = 0;
	private static final int COMMISSIONS = 1;
	private static final int FINISHED = 2;
	private static final int NO_COMMISSIONS = 3;
	private static final int PER_HOUR = 4;
	private static final int FORGES = 5;
	private static final int EMPTY_FORGES = 6;
	private static final int STAR_CULT = 7;
	private static final int SKY_MALL = 8;
	private static final int SKY_MALL_BUFF = 9;

	/** Whether the panel leaves a part out. Four of them already had a switch and keep their field. */
	public static boolean hidden(int part) {
		StrayConfig config = StrayConfig.get();
		return switch (part) {
			case PER_HOUR -> !config.commissionRates;
			case FORGES -> !config.miningForges;
			case STAR_CULT -> !config.miningStarCult;
			case SKY_MALL -> !config.miningSkyMall;
			default -> (config.miningHudHide & 1 << part) != 0;
		};
	}

	public static void flip(int part) {
		StrayConfig config = StrayConfig.get();
		switch (part) {
			case PER_HOUR -> config.commissionRates = !config.commissionRates;
			case FORGES -> config.miningForges = !config.miningForges;
			case STAR_CULT -> config.miningStarCult = !config.miningStarCult;
			case SKY_MALL -> config.miningSkyMall = !config.miningSkyMall;
			default -> config.miningHudHide ^= 1 << part;
		}
	}

	private MiningHudRenderer() {
	}

	static float scathaWidth(Font font) {
		return HudChrome.lineWidth(font, ScathaTimer.label(), PAD);
	}

	public static float drawHeight() {
		MiningTracker.Snapshot snap = MiningTracker.snapshot();
		return snap.present() || HudLayout.editorOpen() ? heightOf(rows(snap)) : 0;
	}

	static void extract(GuiGraphicsExtractor graphics) {
		if (HudLayout.hudOff()) {
			return;
		}
		Font font = Minecraft.getInstance().font;
		StrayConfig config = StrayConfig.get();
		boolean editor = HudLayout.editorOpen();
		if (config.scathaOn() && (ScathaTimer.active() || editor)) {
			HudLayout.begin(graphics, font, HudLayout.Id.SCATHA);
			HudChrome.line(graphics, font, ScathaTimer.label(), PAD, ScathaTimer.active() && ScathaTimer.secondsLeft() <= 10 ? 0xFFFF5A4A : Theme.ACCENT);
			HudLayout.end(graphics);
		}
		MiningTracker.Snapshot snap = MiningTracker.snapshot();
		List<Row> rows = config.miningHudOn() && (snap.present() || editor) ? rows(snap) : List.of();
		if (!rows.isEmpty()) {
			HudLayout.begin(graphics, font, HudLayout.Id.MINING);
			draw(graphics, font, rows);
			HudLayout.end(graphics);
		}
	}

	private static void draw(GuiGraphicsExtractor graphics, Font font, List<Row> rows) {
		HudChrome.panel(graphics, 0, 0, WIDTH, heightOf(rows));
		float rowY = PAD;
		for (Row row : rows) {
			if (row.divider()) {
				GuiDraw.rounded(graphics, PAD, rowY + 0.5f, WIDTH - PAD * 2, 0.6f, 0.3f, Theme.LINE);
				rowY += GAP;
			}
			float rightW = width(font, row.right());
			float rightX = WIDTH - PAD - rightW;
			float leftEnd = segments(graphics, font, row.left(), PAD, rowY, rightX - PAD - (rightW > 0 ? 4 : 0));
			segments(graphics, font, row.right(), rightX, rowY, rightW);
			float bx = leftEnd + 4;
			float bw = rightX - 4 - bx;
			if (row.fraction() >= 0f && bw > 10) {
				float by = rowY + 3.2f;
				GuiDraw.rounded(graphics, bx, by, bw, BAR, 1.1f, Theme.HUD_TRACK);
				float fill = bw * Math.min(1f, row.fraction());
				if (fill > 0.4f) {
					GuiDraw.rounded(graphics, bx, by, Math.max(2f, fill), BAR, 1.1f, row.barColor());
				}
			}
			rowY += LINE;
		}
	}

	// ------------------------------------------------------------------ compact rows

	private record Seg(String text, int color) {
	}

	/** One line: coloured text on the left and right, an optional bar filling the gap between them. */
	private record Row(List<Seg> left, List<Seg> right, float fraction, int barColor, boolean divider) {
		static Row of(List<Seg> left, List<Seg> right) {
			return new Row(left, right, -1f, 0, false);
		}

		Row divided() {
			return new Row(left, right, fraction, barColor, true);
		}
	}

	private static List<Seg> seg(String text, int color) {
		return List.of(new Seg(text, color));
	}

	private static float width(Font font, List<Seg> segs) {
		float w = 0;
		for (Seg seg : segs) {
			w += GuiDraw.smallWidth(font, seg.text());
		}
		return w;
	}

	private static float segments(GuiGraphicsExtractor graphics, Font font, List<Seg> segs, float x, float y, float max) {
		float end = x + max;
		for (Seg seg : segs) {
			if (x >= end) {
				break;
			}
			String text = GuiDraw.ellipsize(font, seg.text(), end - x, true);
			GuiDraw.small(graphics, font, text, x, y, seg.color());
			x += GuiDraw.smallWidth(font, text);
		}
		return x;
	}

	private static List<Row> rows(MiningTracker.Snapshot snap) {
		StrayConfig config = StrayConfig.get();
		List<Row> out = new ArrayList<>();

		if (!hidden(ABILITY)) {
			ability(out, snap);
		}

		List<MiningTracker.Commission> commissions = snap.commissions();
		int first = out.size();
		if (commissions.isEmpty() && !hidden(COMMISSIONS) && !hidden(NO_COMMISSIONS)) {
			out.add(Row.of(seg("No commissions", Theme.MUTED), List.of()));
		}
		for (MiningTracker.Commission commission : commissions) {
			if (hidden(COMMISSIONS) || commission.done() && hidden(FINISHED)) {
				continue;
			}
			out.add(Row.of(seg(commission.name(), commission.done() ? Theme.ACCENT : Theme.TEXT), seg(MiningTracker.shown(commission), progressColor(commission))));
		}
		divide(out, first);

		if (config.commissionRates) {
			CommissionRates.View rates = CommissionRates.view();
			List<Seg> left = List.of(
				new Seg(CommissionRates.rate(rates.perHour(rates.commissions())), Theme.ACCENT),
				new Seg(" comm  ", Theme.MUTED),
				new Seg(CommissionRates.rate(rates.perHour(rates.xp())), Theme.ACCENT),
				new Seg(" XP", Theme.MUTED));
			out.add(Row.of(left, seg(rates.paused() ? "Paused" : CommissionRates.time(rates.playMs()), Theme.MUTED)));
		}

		int below = out.size();
		if (config.miningForges) {
			long now = System.currentTimeMillis();
			StringBuilder empty = new StringBuilder();
			for (MiningInfo.Forge forge : MiningInfo.forges()) {
				if (forge.locked()) {
					continue;
				}
				if (forge.empty()) {
					empty.append(empty.isEmpty() ? "" : ", ").append(forge.slot());
					continue;
				}
				boolean ready = forge.ready() || forge.readyAt() <= now;
				int color = ready ? config.mineColorReady : config.mineColorWorking;
				String left = ready ? "Ready" : forge.exact() ? MiningInfo.time(forge.readyAt() - now) : "~" + forge.tab();
				out.add(Row.of(seg(forge.slot() + " " + forge.item(), color), seg(left, color)));
			}
			if (!empty.isEmpty() && !hidden(EMPTY_FORGES)) {
				out.add(Row.of(seg("Empty forge " + empty, config.mineColorEmpty), List.of()));
			}
		}

		if ((config.miningStarCult || config.miningSkyMall) && (!SkyblockLocation.inCrystalHollows() || HudLayout.editorOpen())) {
			List<Seg> left = new ArrayList<>();
			List<Seg> right = new ArrayList<>();
			if (config.miningStarCult) {
				long cult = MiningInfo.starCult();
				left.add(new Seg("Cult ", Theme.MUTED));
				left.add(cult < 0 ? new Seg("Now", config.mineColorReady) : new Seg(MiningInfo.time(cult), config.mineColorWorking));
			}
			if (config.miningSkyMall) {
				right.add(new Seg("Mall ", Theme.MUTED));
				right.add(new Seg(MiningInfo.time(MiningInfo.skyMallEndsIn()), Theme.TEXT));
			}
			out.add(Row.of(left, right));
			String buff = config.miningSkyMall && !hidden(SKY_MALL_BUFF) ? MiningInfo.skyMall() : "";
			if (!buff.isEmpty()) {
				out.add(Row.of(seg(buff, Theme.ACCENT), List.of()));
			}
		}
		divide(out, below);
		if (out.isEmpty() && HudLayout.editorOpen()) {
			ability(out, snap); // something to grab while everything is hidden
		}
		return out;
	}

	private static void ability(List<Row> out, MiningTracker.Snapshot snap) {
		boolean castable = snap.abilityReady();
		out.add(new Row(seg(snap.ability(), Theme.TEXT), seg(snap.abilityLabel(), castable ? Theme.ACCENT : Theme.MUTED),
			castable ? 1f : snap.abilityProgress(), castable ? Theme.ACCENT : Theme.ACCENT_DIM, false));
	}

	/** A line above this row, if there is one and it isn't the top one. */
	private static void divide(List<Row> rows, int at) {
		if (at > 0 && at < rows.size()) {
			rows.set(at, rows.get(at).divided());
		}
	}

	private static float heightOf(List<Row> rows) {
		if (rows.isEmpty()) {
			return 0;
		}
		float h = PAD * 2 + rows.size() * LINE - 1;
		for (Row row : rows) {
			if (row.divider()) {
				h += GAP;
			}
		}
		return h;
	}

	private static int progressColor(MiningTracker.Commission commission) {
		if (commission.done() || commission.fraction() >= 0.999f) {
			return Theme.ACCENT;
		}
		float t = Math.max(0f, Math.min(1f, commission.fraction()));
		return 0xFF000000 | (t < 0.5f
			? Theme.mix(PROGRESS_LOW, PROGRESS_MID, t / 0.5f)
			: Theme.mix(PROGRESS_MID, Theme.ACCENT & 0xFFFFFF, (t - 0.5f) / 0.5f));
	}
}
