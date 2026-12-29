package dev.stray.client.render;

import dev.stray.client.config.SlayerSettings;
import dev.stray.client.config.StrayConfig;
import dev.stray.client.slayer.SlayerAlerts;
import dev.stray.client.slayer.SlayerApi;
import dev.stray.client.slayer.SlayerBosses;
import dev.stray.client.slayer.SlayerKills;
import dev.stray.client.slayer.SlayerLevel;
import dev.stray.client.slayer.SlayerProfit;
import dev.stray.client.slayer.SlayerRng;
import dev.stray.client.slayer.SlayerWolf;
import dev.stray.client.slayer.SlayerType;
import dev.stray.client.ui.Theme;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The slayer HUD elements (quest + boss, profit tracker, RNG meter, remaining kills, dagger
 * helper, fire pillar) drawn in Stray's panel style; each one is placed, scaled and docked
 * through the HUD editor like the other elements. Also draws the slayer alert banner.
 */
public final class SlayerHudRenderer {
	private static final float WIDTH = 150f;
	private static final float PAD = 5f;
	private static final float LINE = 10f;
	private static final float BAR = 5f;
	private static final int RED = 0xFFFF5A4A;
	private static final int GREEN = 0xFF55D17A;
	private static final int GOLD = 0xFFFFB84A;

	/** One text row: left text, optional right text, colours; or a progress bar when bar >= 0. */
	private record Row(String left, String right, int leftColor, int rightColor, float bar, int barColor) {
		static Row text(String left, String right, int leftColor, int rightColor) {
			return new Row(left, right, leftColor, rightColor, -1f, 0);
		}

		static Row bar(float t, int color) {
			return new Row("", "", 0, 0, Mth.clamp(t, 0f, 1f), color);
		}

		float height() {
			return bar >= 0 ? BAR + 3f : LINE;
		}
	}

	private SlayerHudRenderer() {
	}

	private static SlayerSettings settings() {
		return StrayConfig.get().slayer;
	}

	private static boolean editor() {
		return HudLayout.editorOpen();
	}

	// ---------------------------------------------------------------- visibility

	public static boolean configured(HudLayout.Id id) {
		SlayerSettings s = settings();
		return switch (id) {
			case SLAYER -> s.hud;
			case SLAYER_PROFIT -> s.profit;
			case SLAYER_RNG -> s.rng;
			case SLAYER_KILLS -> s.kills;
			case SLAYER_LEVEL -> s.level;
			case SLAYER_DAGGER -> s.inferno && s.daggers;
			case SLAYER_PILLAR -> s.inferno && s.pillar;
			case SLAYER_FRENZY -> s.wolf && s.frenzyDisplay;
			default -> false;
		};
	}

	private static boolean live(HudLayout.Id id) {
		SlayerSettings s = settings();
		if (!SlayerApi.active()) {
			return false;
		}
		return switch (id) {
			case SLAYER -> SlayerApi.hasQuest() && (!s.hudAreaOnly || SlayerApi.inAnyArea());
			case SLAYER_PROFIT -> SlayerApi.hasQuest() && SlayerApi.plausibleArea();
			case SLAYER_RNG -> SlayerApi.hasQuest();
			case SLAYER_KILLS -> SlayerApi.hasQuest() && !SlayerKills.snapshot().lines().isEmpty();
			case SLAYER_DAGGER -> SlayerBosses.daggerLines() != null;
			case SLAYER_PILLAR -> SlayerBosses.pillar() != null;
			case SLAYER_FRENZY -> SlayerWolf.frenzy() >= 0;
			case SLAYER_LEVEL -> SlayerLevel.visible() && (!s.levelAreaOnly || SlayerApi.inAnyArea());
			default -> false;
		};
	}

	// ---------------------------------------------------------------- sizes

	public static float width(HudLayout.Id id, Font font) {
		if (font == null) {
			font = Minecraft.getInstance().font;
		}
		return switch (id) {
			case SLAYER_DAGGER -> {
				String[] lines = daggerOrSample();
				yield PAD * 2f + 2f + Math.max(GuiDraw.smallWidth(font, lines[0]), GuiDraw.smallWidth(font, lines[1]));
			}
			case SLAYER_PILLAR -> PAD * 2f + 2f + GuiDraw.smallWidth(font, pillarText());
			case SLAYER_FRENZY -> PAD * 2f + 2f + GuiDraw.smallWidth(font, frenzyText());
			case SLAYER_PROFIT -> 170f;
			default -> WIDTH;
		};
	}

	public static float height(HudLayout.Id id) {
		return switch (id) {
			case SLAYER_DAGGER -> PAD * 2f + LINE * 2f;
			case SLAYER_PILLAR, SLAYER_FRENZY -> PAD * 2f + LINE;
			case SLAYER_LEVEL -> PAD * 2f + RING + (levelFooter(levelOrSample()) ? LINE + 4f : 0f);
			default -> heightOf(rows(id));
		};
	}

	private static float heightOf(List<Row> rows) {
		float h = PAD * 2f;
		for (Row row : rows) {
			h += row.height();
		}
		return h;
	}

	// ---------------------------------------------------------------- draw

	static void extract(GuiGraphicsExtractor graphics, DeltaTracker delta) {
		Minecraft client = Minecraft.getInstance();
		if (client.player == null || client.gui.hud.isHidden()) {
			return;
		}
		boolean editing = editor();
		if (client.gui.screen() != null && !editing) {
			return;
		}
		Font font = client.font;
		for (HudLayout.Id id : new HudLayout.Id[] {HudLayout.Id.SLAYER, HudLayout.Id.SLAYER_PROFIT, HudLayout.Id.SLAYER_RNG,
			HudLayout.Id.SLAYER_KILLS, HudLayout.Id.SLAYER_DAGGER, HudLayout.Id.SLAYER_PILLAR, HudLayout.Id.SLAYER_FRENZY,
			HudLayout.Id.SLAYER_LEVEL}) {
			if (!configured(id) || !(editing || live(id))) {
				continue;
			}
			HudLayout.apply(graphics, font, id, () -> draw(graphics, font, id));
			HudChrome.element(null);
		}
	}

	private static void draw(GuiGraphicsExtractor graphics, Font font, HudLayout.Id id) {
		float w = width(id, font);
		float h = height(id);
		HudChrome.panel(graphics, 0, 0, w, h, 5, Theme.HUD_WINDOW, Theme.HUD_LINE);
		if (id == HudLayout.Id.SLAYER_DAGGER) {
			String[] lines = daggerOrSample();
			GuiDraw.small(graphics, font, lines[0], PAD + 1, PAD, Theme.TEXT);
			GuiDraw.small(graphics, font, lines[1], PAD + 1, PAD + LINE, Theme.MUTED);
			return;
		}
		if (id == HudLayout.Id.SLAYER_PILLAR) {
			GuiDraw.small(graphics, font, pillarText(), PAD + 1, PAD, GOLD);
			return;
		}
		if (id == HudLayout.Id.SLAYER_FRENZY) {
			GuiDraw.small(graphics, font, frenzyText(), PAD + 1, PAD, RED);
			return;
		}
		if (id == HudLayout.Id.SLAYER_LEVEL) {
			drawLevel(graphics, font, w);
			return;
		}
		float y = PAD;
		for (Row row : rows(id)) {
			if (row.bar >= 0) {
				float bw = w - PAD * 2f;
				HudChrome.rounded(graphics, PAD, y + 1, bw, BAR, 2, 0x40FFFFFF);
				if (row.bar > 0.01f) {
					HudChrome.rounded(graphics, PAD, y + 1, Math.max(3f, bw * row.bar), BAR, 2, row.barColor);
				}
			} else {
				float rightW = row.right.isEmpty() ? 0 : GuiDraw.smallWidth(font, row.right);
				String left = GuiDraw.ellipsize(font, row.left, w - PAD * 2f - rightW - (rightW > 0 ? 6 : 0), true);
				GuiDraw.small(graphics, font, left, PAD + 1, y, row.leftColor);
				if (rightW > 0) {
					GuiDraw.small(graphics, font, row.right, w - PAD - rightW, y, row.rightColor);
				}
			}
			y += row.height();
		}
	}

	private static List<Row> rows(HudLayout.Id id) {
		boolean sample = editor() && !live(id);
		return switch (id) {
			case SLAYER -> sample ? sampleSlayer() : slayerRows();
			case SLAYER_PROFIT -> sample ? sampleProfit() : profitRows();
			case SLAYER_RNG -> sample ? sampleRng() : rngRows();
			case SLAYER_KILLS -> sample ? sampleKills() : killRows();
			default -> List.of();
		};
	}

	// ---------------------------------------------------------------- slayer quest + boss

	private static List<Row> slayerRows() {
		SlayerSettings s = settings();
		List<Row> rows = new ArrayList<>();
		SlayerType type = SlayerApi.type();
		String category = SlayerApi.category();
		rows.add(Row.text("SLAYER", category.isEmpty() ? "" : shortName(category), Theme.ACCENT, Theme.TEXT));
		SlayerApi.State state = SlayerApi.state();
		if (s.hudProgress) {
			String progress = SlayerApi.progress();
			switch (state) {
				case BOSS_FIGHT -> rows.add(Row.text("Slay the boss!", "", RED, 0));
				case SLAIN -> rows.add(Row.text("Boss slain!", "", GREEN, 0));
				case COCOONED -> rows.add(Row.text("Boss cocooned", "", GOLD, 0));
				case FAILED -> rows.add(Row.text("Quest failed", "", RED, 0));
				default -> {
					float[] frac = fraction(progress);
					String right = frac == null ? "" : String.format(Locale.ROOT, "%.0f%%", frac[0] * 100f);
					rows.add(Row.text(progress.isEmpty() ? "Grinding" : progress, right, Theme.TEXT, Theme.MUTED));
					if (frac != null) {
						rows.add(Row.bar(frac[0], Theme.ACCENT));
					}
				}
			}
		}
		if (s.hudBoss && SlayerApi.boss() != null) {
			long health = SlayerApi.bossHealth();
			long max = SlayerApi.bossMaxHealth();
			String hp = health < 0 ? "?" : shortNumber(health) + " ❤";
			String timer = s.hudTimer ? clock(SlayerApi.bossAliveMs()) : "";
			rows.add(Row.text(type == null ? "Boss" : type.displayName, timer, Theme.TEXT, Theme.MUTED));
			if (max > 0 && health >= 0) {
				float t = (float) health / max;
				rows.add(Row.text(hp, String.format(Locale.ROOT, "%.0f%%", t * 100f), healthColor(t), Theme.MUTED));
				rows.add(Row.bar(t, healthColor(t)));
			}
			if (s.hudPhase) {
				for (SlayerBosses.Phase phase : SlayerBosses.phases()) {
					if (!phase.text().isEmpty()) {
						rows.add(Row.text(phase.text(), "", 0xFF000000 | phase.rgb(), 0));
					}
				}
			}
		}
		return rows;
	}

	private static List<Row> sampleSlayer() {
		List<Row> rows = new ArrayList<>();
		rows.add(Row.text("SLAYER", "Voidgloom IV", Theme.ACCENT, Theme.TEXT));
		rows.add(Row.text("Combat XP 1,640/2,400", "68%", Theme.TEXT, Theme.MUTED));
		rows.add(Row.bar(0.68f, Theme.ACCENT));
		rows.add(Row.text("Voidgloom Seraph", "0:42", Theme.TEXT, Theme.MUTED));
		rows.add(Row.text("31.2M ❤", "62%", healthColor(0.62f), Theme.MUTED));
		rows.add(Row.bar(0.62f, healthColor(0.62f)));
		rows.add(Row.text("Phase 2/6", "", 0xFFFFFF55, 0));
		rows.add(Row.text("43 hits", "", 0xFFFFAA00, 0));
		return rows;
	}

	// ---------------------------------------------------------------- profit

	private static List<Row> profitRows() {
		return profit(SlayerProfit.snapshot());
	}

	private static List<Row> profit(SlayerProfit.Snapshot snap) {
		SlayerSettings s = settings();
		List<Row> rows = new ArrayList<>();
		rows.add(Row.text(shortName(snap.title()), snap.session() ? "Session" : "Total", Theme.ACCENT, Theme.MUTED));
		int limit = Math.max(1, s.profitRows);
		int shown = 0;
		for (SlayerProfit.Row row : snap.rows()) {
			if (shown++ >= limit) {
				break;
			}
			rows.add(Row.text(compact(row.amount()) + "x " + row.name(), coins(row.value()), Theme.TEXT, GOLD));
		}
		if (snap.rows().size() > limit) {
			rows.add(Row.text("+" + (snap.rows().size() - limit) + " more", "", Theme.MUTED, 0));
		}
		if (snap.mobCoins() > 0) {
			rows.add(Row.text("Mob kill coins", coins(snap.mobCoins()), Theme.MUTED, GOLD));
		}
		if (snap.spawnCost() > 0) {
			rows.add(Row.text("Slayer spawn costs", "-" + coins(snap.spawnCost()), Theme.MUTED, RED));
		}
		rows.add(Row.text("Bosses killed", compact(snap.bosses()), Theme.MUTED, Theme.TEXT));
		if (snap.bosses() > 0) {
			rows.add(Row.text("Per boss", coins(snap.perBoss()), Theme.MUTED, signColor(snap.perBoss())));
		}
		if (snap.perHour() != 0) {
			rows.add(Row.text("Per hour", coins(snap.perHour()), Theme.MUTED, signColor(snap.perHour())));
		}
		rows.add(Row.text("Total profit", coins(snap.profit()), Theme.TEXT, signColor(snap.profit())));
		return rows;
	}

	private static List<Row> sampleProfit() {
		List<SlayerProfit.Row> items = List.of(
			new SlayerProfit.Row("SUMMONING_EYE", "Summoning Eye", 2, 2, 1_860_000),
			new SlayerProfit.Row("NULL_ATOM", "Null Atom", 84, 31, 210_000),
			new SlayerProfit.Row("TWILIGHT_ARROW_POISON", "Twilight Arrow Poison", 640, 22, 96_000));
		return profit(new SlayerProfit.Snapshot("Voidgloom Seraph IV", items, 48_200, 400_000, 8, 1_200_000, 2_166_000,
			1_814_200, false));
	}

	// ---------------------------------------------------------------- RNG meter

	private static List<Row> rngRows() {
		return rng(SlayerRng.snapshot());
	}

	private static List<Row> rng(SlayerRng.Snapshot snap) {
		List<Row> rows = new ArrayList<>();
		rows.add(Row.text("RNG METER", shortName(snap.slayer()), Theme.ACCENT, Theme.MUTED));
		if (snap.message() != null) {
			rows.add(Row.text(snap.message(), "", snap.message().contains("dropped") ? GREEN : GOLD, 0));
			if (!snap.item().isEmpty()) {
				rows.add(Row.text(snap.item(), "", Theme.TEXT, 0));
			}
			return rows;
		}
		float t = snap.fraction();
		rows.add(Row.text(snap.item(), String.format(Locale.ROOT, "%.2f%%", t * 100f), 0xFFFF55FF, Theme.TEXT));
		rows.add(Row.bar(t, 0xFFFF55FF));
		String needed = snap.needed() > 0 ? compact(snap.meter()) + "/" + compact(snap.needed()) : compact(snap.meter()) + " XP";
		long left = snap.bossesLeft();
		rows.add(Row.text(needed, left > 0 ? "~" + left + (left == 1 ? " boss" : " bosses") : "", Theme.MUTED, Theme.TEXT));
		return rows;
	}

	private static List<Row> sampleRng() {
		return rng(new SlayerRng.Snapshot("Voidgloom Seraph", "Judgement Core", 412_300, 1_400_000, 3_750, null));
	}

	// ---------------------------------------------------------------- kills

	private static List<Row> killRows() {
		SlayerSettings s = settings();
		SlayerKills.Snapshot snap = SlayerKills.snapshot();
		List<Row> rows = new ArrayList<>();
		rows.add(Row.text("REMAINING KILLS", compact((long) snap.missing()) + " XP", Theme.ACCENT, Theme.MUTED));
		for (SlayerKills.Line line : snap.lines()) {
			StringBuilder name = new StringBuilder();
			if (s.killsLevel && line.mob().level() > 0) {
				name.append("[Lv").append(line.mob().level()).append("] ");
			}
			name.append(line.mob().name());
			if (s.killsHealth && line.mob().maxHealth() > 0) {
				name.append(' ').append(shortNumber(line.mob().maxHealth())).append('❤');
			}
			if (s.killsXp) {
				name.append(String.format(Locale.ROOT, " %.1f XP", line.xp()));
			}
			String kills = line.overkill() && s.killsOverkill ? line.kills() + " (overkill)" : String.valueOf(line.kills());
			rows.add(Row.text(name.toString(), kills, Theme.TEXT, line.overkill() ? GOLD : Theme.ACCENT));
		}
		if (!snap.wisdomKnown()) {
			rows.add(Row.text("Combat wisdom unknown: enable it in /tab", "", Theme.MUTED, 0));
		}
		return rows;
	}

	private static List<Row> sampleKills() {
		List<Row> rows = new ArrayList<>();
		rows.add(Row.text("REMAINING KILLS", "760 XP", Theme.ACCENT, Theme.MUTED));
		rows.add(Row.text("[Lv100] Enderman 9k❤", "38", Theme.TEXT, Theme.ACCENT));
		rows.add(Row.text("[Lv130] Zealot 13k❤", "27", Theme.TEXT, Theme.ACCENT));
		rows.add(Row.text("[Lv100] Voidling Devotee", "2", Theme.TEXT, Theme.ACCENT));
		return rows;
	}

	// ---------------------------------------------------------------- level progress

	private static final float RING = 34f;
	private static final int RING_POINTS = 64;
	private static final long GAIN_MS = 4000L;
	private static float shownFraction = -1f;
	private static SlayerType shownType;
	private static int shownLevel;
	private static long shownAt;

	private static SlayerLevel.Snapshot levelOrSample() {
		SlayerLevel.Snapshot snap = live(HudLayout.Id.SLAYER_LEVEL) ? SlayerLevel.snapshot() : null;
		return snap != null ? snap : SlayerLevel.snapshot(SlayerType.VOID, 4, 63_500, 1.25, "Aatrox", false);
	}

	/** The line under the ring: mayor bonus on the left, time left on the right. */
	private static boolean levelFooter(SlayerLevel.Snapshot snap) {
		SlayerSettings s = settings();
		return snap.known() && !snap.maxed() && (s.levelMayor || s.levelTime && snap.etaMs() > 0);
	}

	private static int levelColor(SlayerType type) {
		return switch (type) {
			case REVENANT -> 0xFF5FD67A;
			case TARANTULA -> 0xFFE0564F;
			case SVEN -> 0xFF7CCBF5;
			case VOID -> 0xFFC07BFF;
			case INFERNO -> 0xFFFF9A3D;
			case VAMPIRE -> 0xFFFF4D7A;
		};
	}

	/** The ring's fill, easing to its new value (and starting over on a new level or slayer). */
	private static float easedFraction(SlayerLevel.Snapshot snap) {
		long now = System.currentTimeMillis();
		float target = snap.fraction();
		if (shownFraction < 0f || shownType != snap.type() || shownLevel != snap.level()) {
			shownFraction = shownType == snap.type() && shownLevel < snap.level() ? 0f : target;
		} else {
			float dt = Math.min(100, now - shownAt) / 1000f;
			shownFraction += (target - shownFraction) * (1f - (float) Math.exp(-dt * 6f));
		}
		shownType = snap.type();
		shownLevel = snap.level();
		shownAt = now;
		return shownFraction;
	}

	private static void arc(GuiGraphicsExtractor graphics, float cx, float cy, float radius, float to, float width, int color) {
		int n = Math.max(2, (int) Math.ceil(RING_POINTS * to) + 1);
		float[] xy = new float[n * 2];
		for (int i = 0; i < n; i++) {
			double a = Math.PI * 2 * to * i / (n - 1) - Math.PI / 2;
			xy[i * 2] = cx + radius * (float) Math.cos(a);
			xy[i * 2 + 1] = cy + radius * (float) Math.sin(a);
		}
		GuiDraw.polyline(graphics, xy, n, width, color, color >>> 24 == 0xFF);
	}

	private static void drawLevel(GuiGraphicsExtractor graphics, Font font, float w) {
		SlayerSettings s = settings();
		SlayerLevel.Snapshot snap = levelOrSample();
		boolean sample = !live(HudLayout.Id.SLAYER_LEVEL);
		int color = snap.maxed() ? GOLD : levelColor(snap.type());
		boolean popup = !sample && s.levelGain && SlayerLevel.gain() > 0 && SlayerLevel.sinceGainMs() < GAIN_MS;
		boolean up = !sample && SlayerLevel.leveledUp() && SlayerLevel.sinceGainMs() < GAIN_MS;

		// The ring, with the level in it.
		float r = RING * 0.5f - 3f;
		float cx = PAD + RING * 0.5f;
		float cy = PAD + RING * 0.5f;
		float t = easedFraction(snap);
		arc(graphics, cx, cy, r, 1f, 3.5f, 0x26FFFFFF);
		if (t > 0.002f) {
			float pulse = popup || up ? 0.5f + 0.5f * (float) Math.sin(SlayerLevel.sinceGainMs() / 130d) : 0f;
			arc(graphics, cx, cy, r, t, 6.5f, Theme.withAlpha(color, Math.round(0x30 + 0x40 * pulse)));
			arc(graphics, cx, cy, r, t, 3.5f, color);
		}
		String level = snap.known() ? String.valueOf(snap.level()) : "?";
		GuiDraw.title(graphics, font, level, cx - GuiDraw.titleWidth(font, level) * 0.5f, cy - 4.5f, Theme.TEXT);

		// Slayer and tier, bosses left, XP left.
		float x = PAD + RING + 6f;
		float right = w - PAD;
		String tier = snap.tier() > 0 ? "T" + snap.tier() : "";
		GuiDraw.small(graphics, font, shortName(snap.type().displayName), x, PAD + 1f, color);
		rightText(graphics, font, up ? "LEVEL UP!" : popup ? "+" + compact(SlayerLevel.gain()) + " XP" : tier, right, PAD + 1f,
			up ? GOLD : popup ? GREEN : Theme.MUTED);
		float y2 = PAD + 12f;
		float y3 = PAD + 24f;
		if (!snap.known()) {
			GuiDraw.small(graphics, font, snap.loading() ? "Loading your level..." : "Level unknown", x, y2, Theme.TEXT);
			GuiDraw.small(graphics, font, "Claim a boss to update", x, y3, Theme.MUTED);
			return;
		}
		if (snap.maxed()) {
			GuiDraw.menu(graphics, font, "Max level", x, y2, Theme.TEXT);
			GuiDraw.small(graphics, font, compact(snap.xp()) + " XP", x, y3, Theme.MUTED);
			return;
		}
		String to = "to LVL " + (snap.level() + 1);
		if (snap.bosses() > 0) {
			String bosses = compact(snap.bosses()) + (snap.bosses() == 1 ? " boss" : " bosses");
			GuiDraw.menu(graphics, font, bosses, x, y2, Theme.TEXT);
			GuiDraw.small(graphics, font, to, x + GuiDraw.menuWidth(font, bosses) + 4f, y2 - 1f, Theme.MUTED);
		} else {
			GuiDraw.menu(graphics, font, to, x, y2, Theme.TEXT);
		}
		GuiDraw.small(graphics, font, compact(snap.left()) + " XP left", x, y3, Theme.MUTED);
		rightText(graphics, font, String.format(Locale.ROOT, "%.1f%%", Math.min(99.9f, snap.fraction() * 100f)), right, y3, color);

		if (!levelFooter(snap)) {
			return;
		}
		float fy = PAD + RING + 4f;
		GuiDraw.fill(graphics, PAD, fy - 1f, w - PAD * 2f, 0.5f, 0x26FFFFFF);
		if (s.levelMayor) {
			boolean bonus = !snap.from().isEmpty();
			GuiDraw.small(graphics, font, bonus ? String.format(Locale.ROOT, "%s +%.0f%% XP", snap.from(), (snap.multiplier() - 1d) * 100d)
				: "No mayor XP bonus", PAD + 1f, fy + 2f, bonus ? GOLD : Theme.MUTED);
		}
		long eta = sample ? 5_400_000L : snap.etaMs();
		if (s.levelTime && eta > 0) {
			rightText(graphics, font, "~" + span(eta), right, fy + 2f, Theme.TEXT);
		}
	}

	private static void rightText(GuiGraphicsExtractor graphics, Font font, String value, float right, float y, int color) {
		GuiDraw.small(graphics, font, value, right - GuiDraw.smallWidth(font, value), y, color);
	}

	private static String span(long ms) {
		long minutes = Math.max(1, Math.round(ms / 60_000d));
		return minutes < 60 ? minutes + "m" : minutes < 60 * 24 ? minutes / 60 + "h " + minutes % 60 + "m"
			: minutes / (60 * 24) + "d " + minutes / 60 % 24 + "h";
	}

	// ---------------------------------------------------------------- dagger + pillar

	private static String[] daggerOrSample() {
		String[] lines = SlayerBosses.daggerLines();
		return lines != null ? lines : new String[] {"§a[§bCRYSTAL§a]  §8Ashen", "§fSpirit  §eAuric"};
	}

	private static String pillarText() {
		String left = SlayerBosses.pillar();
		return "Fire pillar: " + (left == null ? "4.5" : left) + "s";
	}

	private static String frenzyText() {
		int stacks = SlayerWolf.frenzy();
		return "Bloodfrenzy: " + (stacks < 0 ? 3 : stacks);
	}

	// ---------------------------------------------------------------- alert banner

	// ---------------------------------------------------------------- formatting

	private static final java.util.regex.Pattern FRACTION = java.util.regex.Pattern.compile("\\(?([\\d,.]+[kKmM]?)/([\\d,.]+[kKmM]?)\\)?");

	private static float[] fraction(String progress) {
		java.util.regex.Matcher m = FRACTION.matcher(progress == null ? "" : progress);
		if (!m.find()) {
			return null;
		}
		long have = SlayerApi.parseShort(m.group(1));
		long need = SlayerApi.parseShort(m.group(2));
		return need <= 0 ? null : new float[] {Mth.clamp((float) have / need, 0f, 1f)};
	}

	private static String shortName(String category) {
		return category.replace(" Seraph", "").replace(" Demonlord", "").replace(" Broodfather", "").replace(" Horror", "")
			.replace(" Packmaster", "").replace("Riftstalker ", "");
	}

	private static int healthColor(float t) {
		if (t > 0.66f) {
			return GREEN;
		}
		if (t > 0.33f) {
			return 0xFFFFD84A;
		}
		return RED;
	}

	private static int signColor(double v) {
		return v >= 0 ? GOLD : RED;
	}

	private static String clock(long ms) {
		long s = Math.max(0, ms / 1000);
		return String.format(Locale.ROOT, "%d:%02d", s / 60, s % 60);
	}

	static String shortNumber(double v) {
		double a = Math.abs(v);
		if (a >= 1e9) {
			return trim(v / 1e9) + "B";
		}
		if (a >= 1e6) {
			return trim(v / 1e6) + "M";
		}
		if (a >= 1e3) {
			return trim(v / 1e3) + "k";
		}
		return String.format(Locale.ROOT, "%.0f", v);
	}

	private static String trim(double v) {
		String s = String.format(Locale.ROOT, "%.1f", v);
		return s.endsWith(".0") ? s.substring(0, s.length() - 2) : s;
	}

	private static String coins(double v) {
		return shortNumber(v);
	}

	private static String compact(long v) {
		return String.format(Locale.ROOT, "%,d", v);
	}
}
