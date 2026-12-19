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
	private static final float PAD = 4;
	private static final float LINE = 9.5f;
	private static final float GAP = 3;
	private static final float SCATHA_LINE = 10;
	private static final float BAR = 2f;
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
		List<Row> rows = rows(snap);
		float h = heightOf(rows);
		graphics.pose().pushMatrix();
		graphics.pose().translate(x, y);
		if (scale != 1.0f) {
			graphics.pose().scale(scale, scale);
		}
		HudChrome.panel(graphics, 0, 0, WIDTH, h, 4, Theme.WINDOW, Theme.LINE);
		float rowY = PAD;
		for (Row row : rows) {
			if (row.divider()) {
				HudChrome.rounded(graphics, PAD, rowY + 0.5f, WIDTH - PAD * 2, 0.6f, 0.3f, Theme.LINE);
				rowY += GAP;
			}
			float rightW = width(font, row.right());
			float leftX = PAD;
			float rightX = WIDTH - PAD - rightW;
			float maxLeft = rightX - leftX - (rightW > 0 ? 4 : 0);
			float leftEnd = segments(graphics, font, row.left(), leftX, rowY, maxLeft);
			segments(graphics, font, row.right(), rightX, rowY, rightW);
			if (row.fraction() >= 0f) {
				float bx = leftEnd + 4;
				float bw = rightX - 4 - bx;
				if (bw > 10) {
					float by = rowY + 3.2f;
					HudChrome.rounded(graphics, bx, by, bw, BAR, 1.1f, Theme.HUD_TRACK);
					float fill = bw * Math.max(0f, Math.min(1f, row.fraction()));
					if (fill > 0.4f) {
						HudChrome.rounded(graphics, bx, by, Math.max(2f, fill), BAR, 1.1f, row.barColor());
					}
				}
			}
			rowY += LINE;
		}
		graphics.pose().popMatrix();
	}

	// ------------------------------------------------------------------ compact rows

	private record Seg(String text, int color, net.minecraft.world.item.ItemStack icon) {
		Seg(String text, int color) {
			this(text, color, null);
		}
	}

	/** Size of an item icon drawn in a row, and the gap after it. */
	private static final float ICON = 8f;
	private static final float ICON_GAP = 1.5f;

	/** One line: coloured text on the left and right, an optional bar filling the gap between them. */
	private record Row(List<Seg> left, List<Seg> right, float fraction, int barColor, boolean divider) {
		static Row of(List<Seg> left, List<Seg> right) {
			return new Row(left, right, -1f, 0, false);
		}

		Row bar(float value, int color) {
			return new Row(left, right, value, color, divider);
		}

		Row first() {
			return new Row(left, right, fraction, barColor, true);
		}
	}

	private static List<Seg> seg(String text, int color) {
		return List.of(new Seg(text, color));
	}

	private static float width(Font font, List<Seg> segs) {
		float w = 0;
		for (Seg seg : segs) {
			w += seg.icon() != null ? ICON + ICON_GAP : GuiDraw.smallWidth(font, seg.text());
		}
		return w;
	}

	private static float segments(GuiGraphicsExtractor graphics, Font font, List<Seg> segs, float x, float y, float max) {
		float end = x + max;
		for (Seg seg : segs) {
			if (x >= end) {
				break;
			}
			if (seg.icon() != null) {
				net.minecraft.client.player.LocalPlayer player = Minecraft.getInstance().player;
				if (player != null && end - x >= ICON) {
					graphics.pose().pushMatrix();
					graphics.pose().translate(x, y - 1f);
					graphics.pose().scale(ICON / 16f, ICON / 16f);
					graphics.item(player, seg.icon(), 0, 0, 57 + seg.color());
					graphics.pose().popMatrix();
				}
				x += ICON + ICON_GAP;
				continue;
			}
			String text = GuiDraw.smallWidth(font, seg.text()) > end - x ? clip(font, seg.text(), end - x) : seg.text();
			GuiDraw.small(graphics, font, text, x, y, seg.color());
			x += GuiDraw.smallWidth(font, text);
		}
		return x;
	}

	private static String compact(long value) {
		if (value >= 1_000_000) {
			return String.format(java.util.Locale.ROOT, "%.2fm", value / 1_000_000.0);
		}
		if (value >= 10_000) {
			return String.format(java.util.Locale.ROOT, "%.1fk", value / 1_000.0);
		}
		return String.format(java.util.Locale.ROOT, "%,d", value);
	}

	private static final int[] POWDER_COLORS = {0xFF55FF55, 0xFFFF55FF, 0xFF55FFFF};
	private static final String[] POWDERS = {"Mithril", "Gemstone", "Glacite"};
	/** Each powder's dye: lime for Mithril, pink for Gemstone, light blue for Glacite. */
	private static final net.minecraft.world.item.DyeColor[] POWDER_DYES = {
		net.minecraft.world.item.DyeColor.LIME, net.minecraft.world.item.DyeColor.PINK, net.minecraft.world.item.DyeColor.LIGHT_BLUE};
	/** Made on first draw: item stacks can't be built while the mod starts (components aren't bound yet). */
	private static net.minecraft.world.item.ItemStack[] powderIcons;

	private static net.minecraft.world.item.ItemStack powderIcon(int i) {
		if (powderIcons == null) {
			net.minecraft.world.item.ItemStack[] icons = new net.minecraft.world.item.ItemStack[POWDER_DYES.length];
			for (int d = 0; d < icons.length; d++) {
				icons[d] = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.DYE.pick(POWDER_DYES[d]));
			}
			powderIcons = icons;
		}
		return powderIcons[i];
	}

	private static List<Row> rows(MiningTracker.Snapshot snap) {
		StrayConfig config = StrayConfig.get();
		boolean editor = HudLayout.editorOpen();
		boolean hollows = dev.stray.client.location.SkyblockLocation.inCrystalHollows();
		boolean dwarven = !hollows || editor;
		List<Row> out = new java.util.ArrayList<>();

		int readyColor = snap.abilityReady() ? Theme.ACCENT : Theme.MUTED;
		out.add(Row.of(seg(snap.ability(), Theme.TEXT), seg(snap.abilityLabel(), readyColor))
			.bar(snap.abilityReady() ? 1f : snap.abilityProgress(), snap.abilityReady() ? Theme.ACCENT : Theme.ACCENT_DIM));

		List<MiningTracker.Commission> commissions = snap.commissions();
		boolean firstComm = true;
		if (commissions.isEmpty()) {
			out.add(Row.of(seg("No commissions", Theme.MUTED), List.of()).first());
		}
		for (MiningTracker.Commission commission : commissions) {
			int color = progressColor(commission);
			Row row = Row.of(seg(commission.name(), commission.done() ? Theme.ACCENT : Theme.TEXT), seg(MiningTracker.shown(commission), color));
			out.add(firstComm ? row.first() : row);
			firstComm = false;
		}

		if (ratesShown()) {
			dev.stray.client.mining.CommissionRates.View rates = dev.stray.client.mining.CommissionRates.view();
			List<Seg> left = List.of(
				new Seg(dev.stray.client.mining.CommissionRates.rate(rates.perHour(rates.commissions())), Theme.ACCENT),
				new Seg(" comm  ", Theme.MUTED),
				new Seg(dev.stray.client.mining.CommissionRates.rate(rates.perHour(rates.xp())), Theme.ACCENT),
				new Seg(" XP", Theme.MUTED));
			String play = rates.paused() ? "Paused" : dev.stray.client.mining.CommissionRates.time(rates.playMs());
			out.add(Row.of(left, seg(play, Theme.MUTED)));
		}

		boolean divider = true;
		if (config.miningPowders && dwarven) {
			java.util.Map<String, Long> powders = dev.stray.client.mining.MiningInfo.powders();
			List<Seg> segs = new java.util.ArrayList<>();
			for (int i = 0; i < POWDERS.length; i++) {
				Long amount = powders.get(POWDERS[i]);
				if (amount == null) {
					continue;
				}
				if (!segs.isEmpty()) {
					segs.add(new Seg("  ", Theme.MUTED));
				}
				segs.add(new Seg("", POWDER_COLORS[i], powderIcon(i)));
				segs.add(new Seg(compact(amount), POWDER_COLORS[i]));
			}
			if (!segs.isEmpty()) {
				out.add(Row.of(segs, List.of()).first());
				divider = false;
			}
		}

		if (config.miningForges) {
			long now = System.currentTimeMillis();
			StringBuilder empty = new StringBuilder();
			boolean first = true;
			for (dev.stray.client.mining.MiningInfo.Forge forge : dev.stray.client.mining.MiningInfo.forges()) {
				if (forge.locked()) {
					continue;
				}
				if (forge.empty()) {
					empty.append(empty.isEmpty() ? "" : ", ").append(forge.slot());
					continue;
				}
				boolean ready = forge.ready() || forge.readyAt() <= now;
				int color = ready ? config.mineColorReady : config.mineColorWorking;
				Row row = Row.of(seg(forge.slot() + " " + forge.item(), color),
					seg(ready ? "Ready" : dev.stray.client.mining.MiningInfo.time(forge.readyAt() - now), color));
				out.add(divider && first ? row.first() : row);
				first = false;
			}
			if (!empty.isEmpty()) {
				Row row = Row.of(seg("Empty forge " + empty, config.mineColorEmpty), List.of());
				out.add(divider && first ? row.first() : row);
				first = false;
			}
			if (!first) {
				divider = false;
			}
		}

		if ((config.miningStarCult || config.miningSkyMall) && dwarven) {
			List<Seg> left = new java.util.ArrayList<>();
			List<Seg> right = new java.util.ArrayList<>();
			if (config.miningStarCult) {
				long cult = dev.stray.client.mining.MiningInfo.starCult();
				left.add(new Seg("Cult ", Theme.MUTED));
				left.add(cult < 0 ? new Seg("Now", config.mineColorReady) : new Seg(dev.stray.client.mining.MiningInfo.time(cult), config.mineColorWorking));
			}
			if (config.miningSkyMall) {
				right.add(new Seg("Mall ", Theme.MUTED));
				right.add(new Seg(dev.stray.client.mining.MiningInfo.time(dev.stray.client.mining.MiningInfo.skyMallEndsIn()), Theme.TEXT));
			}
			Row row = Row.of(left, right);
			out.add(divider ? row.first() : row);
			divider = false;
			String buff = config.miningSkyMall ? dev.stray.client.mining.MiningInfo.skyMall() : "";
			if (!buff.isEmpty()) {
				out.add(Row.of(seg(buff, Theme.ACCENT), List.of()));
			}
		}

		return out;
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
		return heightOf(rows(snap));
	}

	private static float heightOf(List<Row> rows) {
		float h = PAD * 2 + rows.size() * LINE - 1;
		for (Row row : rows) {
			if (row.divider()) {
				h += GAP;
			}
		}
		return h;
	}

	private static boolean ratesShown() {
		return dev.stray.client.config.StrayConfig.get().commissionRates;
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
