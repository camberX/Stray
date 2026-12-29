package dev.stray.client.render;

import dev.stray.client.config.StrayConfig;
import dev.stray.client.location.SkyblockLocation;
import dev.stray.client.mixin.BossHealthOverlayAccessor;
import dev.stray.client.ui.MenuFont;
import dev.stray.client.ui.Theme;
import dev.stray.client.util.Text;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The scoreboard as one slim bar at the top of the screen: the place, then an icon and a value for
 * each thing Hypixel's SkyBlock sidebar shows, except SkyBlock's date and time. Lines it doesn't
 * know keep their own text in a smaller row. Outside SkyBlock the box is drawn instead.
 */
public final class ScoreboardStrip {
	public static final String[] STYLES = {"Box", "Top strip"};
	public static final String[] TEAM = {"Tags", "Tags and health", "Off"};

	private static final float PAD = 8f;
	private static final float ROW = 15f;
	private static final float SMALL_ROW = 10f;
	private static final float SMALL = 0.85f;
	private static final float GAP = 10f;
	private static final float TAG = 10f;
	private static final float TOP = 4f;

	private static final String COIN = "\uF041";
	private static final String CLOCK = "\uE8B5";
	private static final String KEY = "\uE73C";
	private static final String MAP = "\uE9B0";
	private static final String STAR = "\uE838";

	private static final int GREEN = 0xFF55DD77;
	private static final int YELLOW = 0xFFF5C542;
	private static final int RED = 0xFFE5484D;
	private static final int GOLD = 0xFFFFAA00;
	private static final int AQUA = 0xFF55FFFF;

	private static final Pattern PLACE = Pattern.compile("^[⏣ф]\\s*(.+)$");
	private static final Pattern LOBBY = Pattern.compile("^\\d{2}/\\d{2}/\\d{2}(?:\\s+(\\S+).*)?$");
	private static final Pattern SEASON = Pattern.compile("^(?:Early |Late )?(?:Spring|Summer|Autumn|Winter) \\d{1,2}(?:st|nd|rd|th)$");
	private static final Pattern TIME = Pattern.compile("^(\\d{1,2}:\\d{2}(?:am|pm))\\b.*$");
	private static final Pattern PURSE = Pattern.compile("^(?:Purse|Piggy): ([\\d,.]+).*$");
	private static final Pattern BITS = Pattern.compile("^Bits: ([\\d,.]+).*$");
	private static final Pattern CLEARED = Pattern.compile("^Cleared: (\\d{1,3})%(?: \\((\\d+)\\))?.*$");
	private static final Pattern ELAPSED = Pattern.compile("^Time Elapsed: (.+)$");
	private static final Pattern KEYS = Pattern.compile("^Keys: ?(.*)$");
	private static final Pattern MATE = Pattern.compile("^\\[([MBAHT])] (\\S+) (.+)$");
	private static final Pattern BOSS = Pattern.compile("^(?:Revenant Horror|Atoned Horror|Tarantula Broodfather|Conjoined Brood|Sven Packmaster|Voidgloom Seraph|Inferno Demonlord|Riftstalker Bloodfiend) [IVX]+$");
	private static final Pattern QUEST = Pattern.compile("^\\(?([\\d,.]+[kKmM]?)/([\\d,.]+[kKmM]?)\\)? (Combat XP|Kills)$");
	private static final Pattern LABELLED = Pattern.compile("^([^:]{2,18}): (\\S.{0,17})$");
	private static final Pattern TASK = Pattern.compile("^.{1,16} (?:activated|completed) a (?:terminal|lever|device)! \\((\\d)/(\\d)\\)$");

	/** Vanilla's sixteen colours, by the hex digit after a section sign. */
	private static final int[] CODES = {
		0x000000, 0x0000AA, 0x00AA00, 0x00AAAA, 0xAA0000, 0xAA00AA, 0xFFAA00, 0xAAAAAA,
		0x555555, 0x5555FF, 0x55FF55, 0x55FFFF, 0xFF5555, 0xFF55FF, 0xFFFF55, 0xFFFFFF
	};

	private static int layoutTick = Integer.MIN_VALUE;
	private static float layoutRoom;
	private static Layout cached;
	private static float shownY = Float.NaN;
	private static float shownPart;
	private static long lastFrame;

	private ScoreboardStrip() {
	}

	/** The strip is picked and there is a SkyBlock sidebar for it (or the HUD editor wants to show it). */
	public static boolean applies() {
		return StrayConfig.get().scoreboardStyle == 1 && (SkyblockLocation.inSkyblock || HudLayout.editorOpen());
	}

	// ------------------------------------------------------------------ F7 boss, from chat

	/** Things to do in each section of phase 3, until the first progress message says so itself. */
	private static final int[] SECTION_TASKS = {0, 7, 8, 7, 7};
	private static int phase;
	private static int section;
	private static int done;
	private static int total;
	private static boolean gate;

	public static void onChat(String plain) {
		if (plain == null || !SkyblockLocation.inDungeon) {
			return;
		}
		switch (plain) {
			case "[BOSS] Maxor: WELL! WELL! WELL! LOOK WHO'S HERE!" -> phase(1);
			case "[BOSS] Storm: Pathetic Maxor, just like expected." -> phase(2);
			case "[BOSS] Goldor: Who dares trespass into my domain?" -> {
				phase(3);
				section(1);
			}
			case "The Core entrance is opening!" -> section = 0;
			case "[BOSS] Necron: Finally, I heard so much about you. The Eye likes you very much.",
				"[BOSS] Necron: You went further than any human before, congratulations." -> phase(4);
			case "The gate has been destroyed!" -> {
				gate = true;
				advance();
			}
			default -> {
				if (plain.startsWith("[BOSS] Wither King:")) {
					phase(5);
					return;
				}
				Matcher task = TASK.matcher(plain);
				if (phase == 3 && section > 0 && task.matches()) {
					done = Integer.parseInt(task.group(1));
					total = Integer.parseInt(task.group(2));
					advance();
				}
			}
		}
	}

	private static void phase(int next) {
		phase = next;
		section = 0;
	}

	private static void section(int next) {
		section = next;
		done = 0;
		total = SECTION_TASKS[next];
		gate = false;
	}

	private static void advance() {
		if (phase == 3 && section >= 1 && section <= 3 && gate && done >= total) {
			section(section + 1);
		}
	}

	// ------------------------------------------------------------------ reading the sidebar

	/** A sidebar line as plain characters, each with its colour (section-sign codes included). */
	private record Ink(String text, int[] rgb) {
		static Ink of(Component line) {
			StringBuilder out = new StringBuilder();
			List<Integer> colors = new ArrayList<>();
			line.visit((style, part) -> {
				int base = style.getColor() == null ? 0xFFFFFF : style.getColor().getValue();
				int now = base;
				for (int i = 0; i < part.length(); i++) {
					char c = part.charAt(i);
					if (c == '\u00A7' && i + 1 < part.length()) {
						char code = Character.toLowerCase(part.charAt(++i));
						int digit = Character.digit(code, 16);
						if (digit >= 0) {
							now = CODES[digit];
						} else if (code == 'r') {
							now = base;
						}
						continue;
					}
					// Hypixel pads its lines with emoji that are only there to keep them apart.
					if (Character.isSurrogate(c) || c == '\u26BD' || c == '\uFE0F' || c == '\u200B') {
						continue;
					}
					out.append(c);
					colors.add(now);
				}
				return Optional.empty();
			}, Style.EMPTY);
			int from = 0;
			int to = out.length();
			while (from < to && Character.isWhitespace(out.charAt(from))) {
				from++;
			}
			while (to > from && Character.isWhitespace(out.charAt(to - 1))) {
				to--;
			}
			int[] rgb = new int[to - from];
			for (int i = from; i < to; i++) {
				rgb[i - from] = colors.get(i);
			}
			return new Ink(out.substring(from, to), rgb);
		}

		/** The text from {@code from} on, in its own colours. */
		Component styled(int from) {
			MutableComponent out = Component.empty();
			int start = from;
			for (int i = from + 1; i <= text.length(); i++) {
				if (i == text.length() || rgb[i] != rgb[start]) {
					out.append(Component.literal(text.substring(start, i)).withStyle(Style.EMPTY.withColor(rgb[start])));
					start = i;
				}
			}
			return MenuFont.applyBody(out);
		}
	}

	@FunctionalInterface
	private interface Painter {
		void paint(GuiGraphicsExtractor graphics, Font font, float x, float y);
	}

	/** One thing in the bar: how wide it is, where it sorts, and how it draws itself. */
	private record Cell(int order, float w, Painter painter) {
	}

	private record Row(List<Cell> cells, float w, float h, float gap) {
	}

	private record Layout(List<Row> rows, float w, float h, float part) {
	}

	/** Numbers are measured as zeros, so a running clock doesn't make the bar shake. */
	private static float steady(Font font, Component value) {
		String text = value.getString();
		String zero = Text.zeroDigits(text);
		float now = GuiDraw.hudWidth(font, value);
		return text.equals(zero) ? now : Math.max(now, GuiDraw.hudWidth(font, MenuFont.applyBody(Component.literal(zero))));
	}

	private static Cell cell(Font font, int order, String glyph, int glyphColor, Component value, int color) {
		float icon = glyph == null ? 0f : GuiDraw.iconWidth(font, glyph) + 3f;
		return new Cell(order, icon + steady(font, value), (graphics, f, x, y) -> {
			if (glyph != null) {
				GuiDraw.icon(graphics, f, glyph, x, y + 1f, glyphColor);
			}
			GuiDraw.hud(graphics, f, value, x + icon, y, color);
		});
	}

	private static Cell cell(Font font, int order, String glyph, int glyphColor, String value) {
		return cell(font, order, glyph, glyphColor, plain(value), Theme.TEXT);
	}

	private static Component plain(String value) {
		return MenuFont.applyBody(Component.literal(value));
	}

	private static Cell labelled(Font font, int order, String label, Component value, int color) {
		Component name = plain(label);
		float left = GuiDraw.hudWidth(font, name) + 4f;
		return new Cell(order, left + steady(font, value), (graphics, f, x, y) -> {
			GuiDraw.hud(graphics, f, name, x, y, Theme.MUTED);
			GuiDraw.hud(graphics, f, value, x + left, y, color);
		});
	}

	private static Cell small(Font font, Component value) {
		return new Cell(0, GuiDraw.hudWidth(font, value) * SMALL, (graphics, f, x, y) -> {
			graphics.pose().pushMatrix();
			graphics.pose().translate(x, y);
			graphics.pose().scale(SMALL, SMALL);
			GuiDraw.hud(graphics, f, value, 0, 0, Theme.MUTED);
			graphics.pose().popMatrix();
		});
	}

	private record Mate(String letter, String health, int color) {
		static Mate of(Matcher line, Ink ink) {
			String health = line.group(3);
			int at = -1;
			for (int i = 0; i < health.length() && at < 0; i++) {
				if (Character.isDigit(health.charAt(i))) {
					at = i;
				}
			}
			if (at < 0) {
				return new Mate(line.group(1), health, RED);
			}
			// Hypixel colours the number itself: green while healthy, yellow or red when low.
			int rgb = ink.rgb()[line.start(3) + at];
			boolean healthy = rgb == CODES[10] || rgb == CODES[2];
			return new Mate(line.group(1), health.replace("❤", "").trim(), healthy ? GREEN : YELLOW);
		}
	}

	private static void tag(GuiGraphicsExtractor graphics, Font font, Mate mate, float x, float y) {
		GuiDraw.roundedFine(graphics, x, y, TAG, TAG, 2.5f, mate.color());
		Component letter = plain(mate.letter());
		GuiDraw.hud(graphics, font, letter, x + (TAG - GuiDraw.hudWidth(font, letter)) / 2f, y, 0xFF101010);
	}

	private static float number(String text) {
		String t = text.replace(",", "").toLowerCase(java.util.Locale.ROOT);
		float by = 1f;
		if (t.endsWith("k") || t.endsWith("m")) {
			by = t.endsWith("k") ? 1_000f : 1_000_000f;
			t = t.substring(0, t.length() - 1);
		}
		try {
			return Float.parseFloat(t) * by;
		} catch (NumberFormatException e) {
			return 0f;
		}
	}

	/** "99,194,867" as "99.19M". Rounds down, so it never shows more than there is. */
	static String compact(String amount) {
		long value;
		try {
			value = (long) Double.parseDouble(amount.replace(",", ""));
		} catch (NumberFormatException e) {
			return amount;
		}
		if (value >= 1_000_000_000L) {
			return decimals(value / 10_000_000L, 2) + "B";
		}
		if (value >= 1_000_000L) {
			return decimals(value / 10_000L, 2) + "M";
		}
		if (value >= 1_000L) {
			return decimals(value / 100L, 1) + "k";
		}
		return String.valueOf(value);
	}

	/** {@code scaled} with its last {@code places} digits after the point, without trailing zeros. */
	private static String decimals(long scaled, int places) {
		return java.math.BigDecimal.valueOf(scaled, places).stripTrailingZeros().toPlainString();
	}

	private static Layout read(Font font, List<Component> lines, float room) {
		StrayConfig config = StrayConfig.get();
		boolean dungeon = SkyblockLocation.inDungeon;
		List<Cell> cells = new ArrayList<>();
		List<Cell> extra = new ArrayList<>();
		List<Mate> team = new ArrayList<>();
		float part = -1f;
		String header = null;
		for (Component line : lines) {
			Ink ink = Ink.of(line);
			String text = ink.text();
			if (text.isEmpty() || text.endsWith("hypixel.net")) {
				continue;
			}
			Matcher m;
			if ((m = PLACE.matcher(text)).matches()) {
				String place = m.group(1).replaceFirst("^The Catacombs", "Catacombs").replaceFirst(" \\(([^)]+)\\)$", " $1");
				cells.add(cell(font, 0, null, 0, plain(place), Theme.ACCENT));
				dungeon |= place.startsWith("Catacombs ");
			} else if ((m = LOBBY.matcher(text)).matches()) {
				if (m.group(1) != null) {
					cells.add(cell(font, 90, null, 0, plain(m.group(1)), Theme.MUTED));
				}
			} else if (SEASON.matcher(text).matches() || TIME.matcher(text).matches()) {
				// SkyBlock's date and clock are left out.
				header = null;
				continue;
			} else if ((m = PURSE.matcher(text)).matches()) {
				cells.add(cell(font, 30, COIN, GOLD, compact(m.group(1))));
			} else if ((m = BITS.matcher(text)).matches()) {
				cells.add(cell(font, 31, MenuFont.DIAMOND, AQUA, compact(m.group(1))));
			} else if ((m = CLEARED.matcher(text)).matches()) {
				cells.add(cell(font, 20, MAP, Theme.MUTED, m.group(1) + "%"));
				if (m.group(2) != null) {
					cells.add(cell(font, 21, STAR, GOLD, m.group(2)));
				}
				part = Integer.parseInt(m.group(1)) / 100f;
			} else if ((m = ELAPSED.matcher(text)).matches()) {
				cells.add(cell(font, 22, CLOCK, Theme.MUTED, m.group(1)));
			} else if ((m = KEYS.matcher(text)).matches()) {
				if (!m.group(1).isEmpty()) {
					cells.add(cell(font, 23, KEY, Theme.MUTED, ink.styled(m.start(1)), 0xFFFFFFFF));
				}
			} else if ((m = MATE.matcher(text)).matches()) {
				if (config.scoreboardStripTeam != 2) {
					team.add(Mate.of(m, ink));
				}
			} else if (text.equals("Slayer Quest") || text.equals("Objective")) {
				header = text;
				continue;
			} else if (BOSS.matcher(text).matches()) {
				cells.add(cell(font, 10, MenuFont.SWORD, RED, text));
			} else if ((m = QUEST.matcher(text)).matches()) {
				cells.add(labelled(font, 11, m.group(3), plain(m.group(1) + "/" + m.group(2)), Theme.TEXT));
				float goal = number(m.group(2));
				part = goal <= 0f ? -1f : number(m.group(1)) / goal;
			} else if (text.equals("Slay the boss!") || text.equals("Boss slain!")) {
				cells.add(cell(font, 11, null, 0, plain(text), text.startsWith("Boss") ? GREEN : YELLOW));
				part = 1f;
			} else if ("Objective".equals(header)) {
				extra.add(small(font, ink.styled(0)));
			} else if ((m = LABELLED.matcher(text)).matches()) {
				cells.add(labelled(font, 40, m.group(1), ink.styled(m.start(2)), 0xFFFFFFFF));
			} else {
				extra.add(small(font, ink.styled(0)));
			}
			header = null;
		}
		if (dungeon) {
			// The lobby id doesn't matter in a run, and the bar needs the space.
			cells.removeIf(cell -> cell.order() == 90);
			if (SkyblockLocation.inBoss && SkyblockLocation.dungeonFloor == 7 && phase > 0) {
				cells.add(labelled(font, 12, "Phase", plain(String.valueOf(phase)), Theme.TEXT));
				if (phase == 3 && section > 0) {
					cells.add(labelled(font, 13, "Section", plain(section + "/4"), Theme.TEXT));
					cells.add(labelled(font, 14, "Terminals", plain(done + "/" + total), Theme.TEXT));
					part = total <= 0 ? 0f : done / (float) total;
				}
			}
		} else {
			phase(0);
		}
		cells.sort(Comparator.comparingInt(Cell::order));

		List<Row> rows = new ArrayList<>();
		List<Cell> mates = new ArrayList<>();
		if (!team.isEmpty() && config.scoreboardStripTeam == 0) {
			float w = team.size() * (TAG + 2f) - 2f;
			cells.add(new Cell(80, w, (graphics, f, x, y) -> {
				for (Mate mate : team) {
					tag(graphics, f, mate, x, y);
					x += TAG + 2f;
				}
			}));
		} else {
			for (Mate mate : team) {
				Component health = plain(mate.health());
				mates.add(new Cell(0, TAG + 3f + steady(font, health), (graphics, f, x, y) -> {
					tag(graphics, f, mate, x, y);
					GuiDraw.hud(graphics, f, health, x + TAG + 3f, y, mate.color());
				}));
			}
		}
		wrap(rows, cells, room, ROW, GAP);
		wrap(rows, mates, room, ROW, GAP);
		wrap(rows, extra, room, SMALL_ROW, GAP);
		float w = 0f;
		float h = 0f;
		for (Row row : rows) {
			w = Math.max(w, row.w());
			h += row.h();
		}
		if (!extra.isEmpty()) {
			h += 3f;
		}
		return new Layout(rows, w + PAD * 2f, h, config.scoreboardStripProgress ? Math.min(1f, part) : -1f);
	}

	/** Fills rows left to right and starts a new one when the next cell would run past {@code room}. */
	private static void wrap(List<Row> rows, List<Cell> cells, float room, float h, float gap) {
		List<Cell> row = new ArrayList<>();
		float w = 0f;
		for (Cell cell : cells) {
			if (!row.isEmpty() && w + gap + cell.w() > room) {
				rows.add(new Row(row, w, h, gap));
				row = new ArrayList<>();
				w = 0f;
			}
			w += (row.isEmpty() ? 0f : gap) + cell.w();
			row.add(cell);
		}
		if (!row.isEmpty()) {
			rows.add(new Row(row, w, h, gap));
		}
	}

	/** What the HUD editor shows when there is no SkyBlock sidebar to read. */
	private static List<Component> sample() {
		return List.of(
			Component.literal("§7⏣ §cThe Catacombs §7(F7)"),
			Component.literal("Keys: §8■ §c✗ §4■ §a1x"),
			Component.literal("Time Elapsed: §a05m 32s"),
			Component.literal("Cleared: §682% §8(271)"),
			Component.literal("§e[M] §bPlayer §a35,000§c❤"),
			Component.literal("§e[B] §bPlayer §a28,500§c❤"),
			Component.literal("§e[A] §bPlayer §e9,200§c❤"),
			Component.literal("§e[T] §bPlayer §cDEAD")
		);
	}

	private static Layout layout(Font font) {
		Minecraft client = Minecraft.getInstance();
		int tick = client.player == null ? -1 : client.player.tickCount;
		float room = Math.max(80f, (client.getWindow().getGuiScaledWidth() - 8f) / HudLayout.scale(HudLayout.Id.SCOREBOARD_STRIP) - PAD * 2f);
		if (cached != null && tick == layoutTick && tick >= 0 && room == layoutRoom) {
			return cached;
		}
		layoutTick = tick;
		layoutRoom = room;
		List<Component> lines = SkyblockLocation.inSkyblock ? ScoreboardHudRenderer.rawLines() : List.of();
		cached = read(font, lines.isEmpty() && HudLayout.editorOpen() ? sample() : lines, room);
		return cached;
	}

	// ------------------------------------------------------------------ drawing

	public static float width(Font font) {
		return layout(font).w();
	}

	public static float height(Font font) {
		return Math.max(ROW, layout(font).h());
	}

	/** Under the boss bars while any show, else at the top of the screen. */
	public static float defaultY(int guiH) {
		Minecraft client = Minecraft.getInstance();
		StrayConfig config = StrayConfig.get();
		if (client.gui == null || client.level == null || config.hideBossBar && !(SkyblockLocation.inDungeon && SkyblockLocation.inBoss)) {
			return TOP;
		}
		int bars = ((BossHealthOverlayAccessor) client.gui.hud.getBossOverlay()).stray$events().size();
		if (bars == 0) {
			return TOP;
		}
		// Bars start 12 down, 19 apart, and stop a third of the way down the screen (vanilla and themed alike).
		int fit = Math.max(1, (int) Math.ceil((guiH / 3 - 12) / 19f));
		return 12f + 19f * (Math.min(bars, fit) - 1) + 6f + TOP;
	}

	public static void extract(GuiGraphicsExtractor graphics, Font font) {
		Layout layout = layout(font);
		if (layout.rows().isEmpty()) {
			return;
		}
		boolean placed = HudLayout.moved(HudLayout.Id.SCOREBOARD_STRIP);
		Minecraft client = Minecraft.getInstance();
		if (!placed && client.gui.screen() == null && client.options.keyPlayerList.isDown()) {
			// The tab list opens in the same spot.
			return;
		}
		long now = System.nanoTime();
		float step = Math.min(1f, (now - lastFrame) / 1_000_000_000f * 10f);
		boolean fresh = now - lastFrame > 500_000_000L;
		lastFrame = now;
		float target = HudLayout.box(HudLayout.Id.SCOREBOARD_STRIP, font, graphics.guiWidth(), graphics.guiHeight()).y();
		shownY = placed || fresh || Float.isNaN(shownY) || HudLayout.editorOpen() || Math.abs(target - shownY) < 0.1f
			? target : shownY + (target - shownY) * step;
		float part = Math.max(0f, layout.part());
		shownPart = fresh || Math.abs(part - shownPart) < 0.002f ? part : shownPart + (part - shownPart) * step;
		graphics.pose().pushMatrix();
		graphics.pose().translate(0f, shownY - target);
		HudLayout.apply(graphics, font, HudLayout.Id.SCOREBOARD_STRIP, () -> draw(graphics, font, layout));
		graphics.pose().popMatrix();
	}

	private static void draw(GuiGraphicsExtractor graphics, Font font, Layout layout) {
		HudChrome.panel(graphics, 0, 0, layout.w(), layout.h(), 5, Theme.HUD_WINDOW, Theme.HUD_LINE);
		if (layout.part() >= 0f && shownPart > 0.001f) {
			// The panel's own shape cut down to its bottom edge, so the line follows the corners.
			if (GuiDraw.scissor(graphics, 0, layout.h() - 2f, layout.w() * shownPart, 2f)) {
				float r = Math.min(dev.stray.client.ui.SignatureLook.WINDOW_R, layout.h() / 2f);
				GuiDraw.roundedFine(graphics, 0, 0, layout.w(), layout.h(), r, Theme.ACCENT);
				GuiDraw.disableScissor(graphics);
			}
		}
		float y = 0f;
		for (Row row : layout.rows()) {
			float x = (layout.w() - row.w()) / 2f;
			for (Cell cell : row.cells()) {
				cell.painter().paint(graphics, font, x, y + (row.h() - 10f) / 2f);
				x += cell.w() + row.gap();
			}
			y += row.h();
		}
	}
}
