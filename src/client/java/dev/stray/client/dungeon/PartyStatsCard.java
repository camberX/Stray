package dev.stray.client.dungeon;

import dev.stray.client.config.StrayConfig;
import dev.stray.client.dungeon.PartyFinderStats.ArmorSet;
import dev.stray.client.dungeon.PartyFinderStats.Data;
import dev.stray.client.dungeon.PartyFinderStats.Floor;
import dev.stray.client.dungeon.PartyFinderStats.Pet;
import dev.stray.client.dungeon.PartyFinderStats.Shard;
import dev.stray.client.dungeon.PartyFinderStats.Stat;
import dev.stray.client.render.GuiDraw;
import dev.stray.client.render.HudChrome;
import dev.stray.client.render.HudLayout;
import dev.stray.client.ui.Theme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Party stats as a card on the HUD: slides in when someone joins, stays a few seconds and fades.
 * When several join at once they take turns, each a little shorter.
 */
public final class PartyStatsCard {
	public static final float WIDTH = 196f;
	private static final float PAD = 7f;
	private static final float LINE = 10f;
	private static final float HEAD = 22f;
	private static final float CELL_H = 21f;
	private static final int COLUMNS = 4;
	private static final float LABEL_W = 32f;
	private static final long IN_MS = 260L;
	private static final long OUT_MS = 320L;
	/** How long a card stays when others are waiting. */
	private static final long BUSY_MS = 4_000L;

	private record Run(String text, int color) {
	}

	/** One stat of the grid: the number and what it is. */
	private record Cell(String value, String label, int color) {
	}

	/** A label with text behind it, already broken into lines. */
	private record Row(String label, List<List<Run>> lines) {
	}

	private static final List<Data> QUEUE = new ArrayList<>();
	/** When the front card was first drawn, 0 before that: a card waits while the HUD is hidden. */
	private static long shownAt;

	private PartyStatsCard() {
	}

	static void show(Data data) {
		QUEUE.removeIf(waiting -> waiting.name().equalsIgnoreCase(data.name()) && waiting != QUEUE.getFirst());
		QUEUE.add(data);
	}

	public static float height(Font font) {
		return height(font == null ? Minecraft.getInstance().font : font, current());
	}

	private static Data current() {
		return QUEUE.isEmpty() ? PartyFinderStats.sample() : QUEUE.getFirst();
	}

	public static void extract(GuiGraphicsExtractor graphics) {
		Minecraft client = Minecraft.getInstance();
		boolean editing = HudLayout.editorOpen();
		if (client.player == null || client.gui.hud.isHidden()) {
			return;
		}
		if (editing) {
			if (HudLayout.enabled(HudLayout.Id.PARTY_STATS)) {
				HudLayout.apply(graphics, client.font, HudLayout.Id.PARTY_STATS, () -> draw(graphics, client.font, current()));
				HudChrome.element(null);
			}
			return;
		}
		if (QUEUE.isEmpty()) {
			return;
		}
		long now = System.currentTimeMillis();
		if (shownAt == 0L) {
			shownAt = now;
		}
		long age = now - shownAt;
		long stay = QUEUE.size() > 1 ? Math.min(BUSY_MS, StrayConfig.get().partyStatsSeconds * 1000L) : StrayConfig.get().partyStatsSeconds * 1000L;
		if (age > stay + OUT_MS) {
			QUEUE.removeFirst();
			shownAt = 0L;
			return;
		}
		float in = Math.min(1f, age / (float) IN_MS);
		in = 1f - (1f - in) * (1f - in) * (1f - in);
		float out = age > stay ? 1f - (age - stay) / (float) OUT_MS : 1f;
		float alpha = Math.max(0f, Math.min(in, out));
		if (alpha <= 0.01f) {
			return;
		}
		float slide = (1f - in) * -14f;
		Data data = QUEUE.getFirst();
		float before = GuiDraw.alphaScale;
		GuiDraw.alphaScale = before * alpha;
		try {
			HudLayout.apply(graphics, client.font, HudLayout.Id.PARTY_STATS, () -> {
				graphics.pose().translate(slide, 0f);
				draw(graphics, client.font, data);
			});
		} finally {
			GuiDraw.alphaScale = before;
			HudChrome.element(null);
		}
	}

	// ------------------------------------------------------------------ drawing

	private static float height(Font font, Data data) {
		float h = PAD * 2f + HEAD;
		int cells = cells(data).size();
		if (cells > 0) {
			h += 6f + (cells + COLUMNS - 1) / COLUMNS * CELL_H;
		}
		List<Row> rows = rows(font, data);
		if (!rows.isEmpty()) {
			h += 4f;
			for (Row row : rows) {
				h += row.lines().size() * LINE + 1f;
			}
		}
		return h;
	}

	private static void draw(GuiGraphicsExtractor graphics, Font font, Data data) {
		int[] fade = PartyStatsChat.fade();
		float h = height(font, data);
		HudChrome.panel(graphics, 0, 0, WIDTH, h, 5, Theme.HUD_WINDOW, Theme.HUD_LINE);

		graphics.pose().pushMatrix();
		graphics.pose().translate(PAD, PAD);
		graphics.pose().scale(HEAD / 8f, HEAD / 8f);
		GuiDraw.text(graphics, font, PartyStatsChat.head(data), 0f, 0f, 0xFFFFFFFF, false);
		graphics.pose().popMatrix();

		float x = PAD + HEAD + 6f;
		float right = WIDTH - PAD;
		if (Stat.CATA.on()) {
			String cata = String.valueOf(data.cata());
			float cw = Math.max(GuiDraw.titleWidth(font, cata), GuiDraw.smallWidth(font, "Cata"));
			GuiDraw.title(graphics, font, cata, right - GuiDraw.titleWidth(font, cata), PAD + 1f, Theme.TEXT);
			GuiDraw.small(graphics, font, "Cata", right - GuiDraw.smallWidth(font, "Cata"), PAD + 13f, label());
			right -= cw + 6f;
		}
		GuiDraw.menu(graphics, font, GuiDraw.ellipsize(font, data.shownName(), right - x, false), x, PAD + 2f, Theme.TEXT);
		GuiDraw.small(graphics, font, data.role(), x, PAD + 13f, 0xFF000000 | fade[0]);
		if (data.joined()) {
			GuiDraw.small(graphics, font, "joined", x + GuiDraw.smallWidth(font, data.role() + " "), PAD + 13f, label());
		}

		float y = PAD + HEAD + 4f;
		List<Cell> cells = cells(data);
		if (!cells.isEmpty()) {
			fadeLine(graphics, PAD, y, WIDTH - PAD * 2f, fade);
			y += 2f;
			float cw = (WIDTH - PAD * 2f) / COLUMNS;
			for (int i = 0; i < cells.size(); i++) {
				Cell cell = cells.get(i);
				float cx = PAD + i % COLUMNS * cw;
				float cy = y + i / COLUMNS * CELL_H;
				GuiDraw.menu(graphics, font, GuiDraw.ellipsize(font, cell.value(), cw - 3f, false), cx, cy + 2f, cell.color());
				GuiDraw.small(graphics, font, cell.label(), cx, cy + 11f, label());
			}
			y += (cells.size() + COLUMNS - 1) / COLUMNS * CELL_H;
		}
		List<Row> rows = rows(font, data);
		if (rows.isEmpty()) {
			return;
		}
		y += 1f;
		GuiDraw.fill(graphics, PAD, y, WIDTH - PAD * 2f, 0.5f, 0x26FFFFFF);
		y += 3f;
		for (Row row : rows) {
			GuiDraw.small(graphics, font, row.label(), PAD, y, label());
			for (List<Run> line : row.lines()) {
				float rx = PAD + LABEL_W;
				for (Run run : line) {
					GuiDraw.small(graphics, font, run.text(), rx, y, run.color());
					rx += GuiDraw.smallWidth(font, run.text());
				}
				y += LINE;
			}
			y += 1f;
		}
	}

	/** A thin line in the accent colour, fading out to the right. */
	private static void fadeLine(GuiGraphicsExtractor graphics, float x, float y, float w, int[] fade) {
		int parts = 24;
		for (int i = 0; i < parts; i++) {
			float t = i / (float) (parts - 1);
			GuiDraw.fill(graphics, x + w * i / parts, y, w / parts, 1f, Theme.withAlpha(Theme.mix(fade[0], fade[1], t), Math.round(0xE0 * (1f - t * 0.9f))));
		}
	}

	// ------------------------------------------------------------------ content

	private static List<Cell> cells(Data data) {
		List<Cell> cells = new ArrayList<>();
		if (Stat.AVERAGE.on()) {
			cells.add(new Cell(String.format(Locale.ROOT, "%.1f", data.average()), "Class avg", Theme.TEXT));
		}
		if (Stat.MP.on()) {
			cells.add(new Cell(data.mp() < 0 ? "API off" : PartyStatsChat.comma(data.mp()), "MP", opaque(data.mp() < 0 ? PartyStatsChat.RED : PartyStatsChat.PURPLE)));
		}
		if (Stat.SECRETS.on()) {
			cells.add(new Cell(PartyStatsChat.compact(data.secrets()), "Secrets", opaque(PartyStatsChat.GREEN)));
			cells.add(new Cell(data.runs() <= 0 ? "0" : String.format(Locale.ROOT, "%.1f", data.secrets() / (double) data.runs()), "Per run", opaque(PartyStatsChat.GREEN)));
		}
		if (Stat.BLOOD.on()) {
			cells.add(new Cell(data.blood() == null ? "?" : PartyStatsChat.compact(data.blood()), "Blood mobs", opaque(PartyStatsChat.RED)));
		}
		return cells;
	}

	private static List<Row> rows(Font font, Data data) {
		List<Row> rows = new ArrayList<>();
		if (Stat.FLOORS.on()) {
			List<List<Run>> runs = new ArrayList<>();
			floor(runs, PartyFinderStats.best(data.master()), PartyStatsChat.RED);
			floor(runs, PartyFinderStats.best(data.normal()), PartyStatsChat.GREEN);
			add(rows, font, "Best", runs, "No runs");
		}
		if (Stat.PETS.on()) {
			List<List<Run>> runs = new ArrayList<>();
			if (data.pets() != null) {
				for (Pet pet : PartyFinderStats.shownPets(data)) {
					runs.add(List.of(new Run(PartyFinderStats.shortPet(pet.type()), opaque(PartyFinderStats.petRgb(pet.tier()))),
						new Run(pet.tier().isEmpty() ? " missing" : "", opaque(PartyStatsChat.RED))));
				}
			}
			add(rows, font, "Pets", runs, data.pets() == null ? "Hidden" : "None");
		}
		if (Stat.SHARDS.on()) {
			List<List<Run>> runs = new ArrayList<>();
			if (data.shards() != null) {
				for (Shard shard : data.shards()) {
					runs.add(List.of(new Run(shard.name() + " ", opaque(PartyStatsChat.shardColor(shard))), new Run(String.valueOf(shard.level()), shard.level() > 0 ? Theme.TEXT : label())));
				}
			}
			add(rows, font, "Shards", runs, "Hidden");
		}
		if (Stat.ARMOR.on()) {
			List<List<Run>> runs = new ArrayList<>();
			for (ArmorSet set : data.armor()) {
				runs.add(List.of(new Run(set.name(), opaque(PartyFinderStats.rarity(set.pieces().getFirst()))),
					new Run(set.pieces().size() > 1 ? " " + set.pieces().size() + "/4" : "", label()),
					new Run(set.stars() > 0 ? " " + set.stars() + " stars" : "", opaque(PartyStatsChat.GOLD))));
			}
			add(rows, font, "Armor", runs, data.apiOff() ? "API off" : "None");
		}
		if (Stat.POWER.on()) {
			add(rows, font, "Power", data.power().isBlank() ? List.of() : List.of(List.of(new Run(data.power(), Theme.TEXT))), "None");
		}
		if (Stat.ARROW.on()) {
			add(rows, font, "Arrow", data.arrow().isBlank() ? List.of() : List.of(List.of(new Run(data.arrow(), Theme.TEXT))), "Unknown");
		}
		return rows;
	}

	private static void floor(List<List<Run>> runs, Floor best, int color) {
		if (best != null) {
			runs.add(List.of(new Run(best.name() + " ", opaque(color)), new Run(PartyFinderStats.clock(best.sPlus()), Theme.TEXT),
				new Run(" x" + PartyStatsChat.comma(best.completions()), label())));
		}
	}

	/** Puts the pieces behind the label, as many on a line as fit; {@code none} when there are no pieces. */
	private static void add(List<Row> rows, Font font, String label, List<List<Run>> pieces, String none) {
		List<List<Run>> lines = new ArrayList<>();
		List<Run> line = new ArrayList<>();
		float room = WIDTH - PAD * 2f - LABEL_W;
		float used = 0f;
		for (List<Run> piece : pieces.isEmpty() ? List.of(List.of(new Run(none, label()))) : pieces) {
			float w = 0f;
			for (Run run : piece) {
				w += GuiDraw.smallWidth(font, run.text());
			}
			float gap = GuiDraw.smallWidth(font, "   ");
			if (!line.isEmpty() && used + gap + w > room) {
				lines.add(line);
				line = new ArrayList<>();
				used = 0f;
			}
			if (!line.isEmpty()) {
				line.add(new Run("   ", label()));
				used += gap;
			}
			line.addAll(piece);
			used += w;
		}
		lines.add(line);
		rows.add(new Row(label, lines));
	}

	/** Labels: a step up from the theme's grey, which is hard to read on glass. */
	private static int label() {
		return 0xFF000000 | Theme.mix(Theme.MUTED, Theme.TEXT, 0.4f);
	}

	private static int opaque(int rgb) {
		return 0xFF000000 | rgb;
	}
}
