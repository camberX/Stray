package dev.stray.client.ui;

import com.mojang.blaze3d.platform.InputConstants;
import dev.stray.client.mixin.SignEditScreenAccessor;
import dev.stray.client.render.GuiDraw;
import dev.stray.client.search.MarketIndex;
import dev.stray.client.search.MarketSearch;
import dev.stray.client.search.SearchText;
import dev.stray.client.value.LowestBins;
import net.minecraft.client.gui.screens.inventory.AbstractSignEditScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Search for the auction house and the bazaar: suggestions with prices while you type, stars and
 * max level pets. Opened from Hypixel's menu it stands in for their sign: the sign screen is kept,
 * gets the text as if typed on it, and closes itself the way it always does.
 */
public final class MarketSearchScreen extends SubScreen {
	private static final float ROW_H = 22f;
	private static final float ROW_GAP = 2f;
	private static final int STAR_GOLD = 0xFFFFAA00;
	private static final int STAR_RED = 0xFFFF5555;

	/** Hypixel's sign, when this was opened from their search button. */
	private final AbstractSignEditScreen sign;
	private final Input query = input("market", 60, "Search an item");
	private final boolean bazaar;
	/** The row Enter searches, moved with the arrow keys; -1 searches for exactly what was typed. */
	private int picked;
	/** Used on whatever is searched next, as far as the item takes them. */
	private int stars;
	private boolean maxLevel;
	private SearchText.Lines typed;
	private boolean signDone;

	private List<MarketIndex.Entry> shown = List.of();
	private Object shownFrom;
	private String shownFor;

	/** A recent search that is not an item: just its text. */
	private List<String> recentText = List.of();

	public MarketSearchScreen(boolean bazaar, AbstractSignEditScreen sign) {
		super(bazaar ? "Bazaar search" : "Auction house search", null, 340f);
		this.bazaar = bazaar;
		this.sign = sign;
	}

	// ------------------------------------------------------------------ the sign

	@Override
	public void tick() {
		super.tick();
		if (sign != null && !signDone) {
			// Closes the screen when the sign is gone, as it does in vanilla.
			sign.tick();
		}
	}

	@Override
	public void removed() {
		super.removed();
		if (sign == null || signDone) {
			return;
		}
		signDone = true;
		if (typed != null) {
			String[] lines = ((SignEditScreenAccessor) sign).stray$messages();
			lines[0] = typed.first();
			lines[1] = typed.second();
		}
		sign.removed();
	}

	private SearchText.Lines lines(String text) {
		int max = ((SignEditScreenAccessor) sign).stray$sign().getMaxTextLineWidth();
		return SearchText.lines(text, starsFor(entry()) > 0, minecraft.font::width, max);
	}

	// ------------------------------------------------------------------ search

	private MarketIndex.Entry entry() {
		return picked >= 0 && picked < shown.size() ? shown.get(picked) : null;
	}

	/** Master stars only where the item takes them. */
	private int starsFor(MarketIndex.Entry entry) {
		return entry == null || bazaar ? 0 : Math.min(stars, entry.masterStars ? 10 : entry.stars);
	}

	/** What clicking or entering this row searches for; -1 for the typed text. */
	private String text(int row) {
		if (row >= 0 && row < shown.size()) {
			MarketIndex.Entry entry = shown.get(row);
			return SearchText.compose(entry.search, starsFor(entry), maxLevel ? entry.maxLevel : 0);
		}
		return row >= 0 && row < recentText.size() ? recentText.get(row) : query.get().trim();
	}

	@Override
	protected void submit() {
		refresh();
		String text = text(picked);
		if (text.isBlank()) {
			return;
		}
		MarketIndex.Entry entry = entry();
		MarketSearch.remember(bazaar, entry == null ? text : entry.name);
		if (sign != null) {
			typed = lines(text);
		} else {
			MarketSearch.command(bazaar, text);
		}
		onClose();
	}

	private void search(int row) {
		picked = row;
		submit();
	}

	@Override
	protected void changed(Input input) {
		picked = 0;
	}

	@Override
	protected boolean keyFirst(KeyEvent event) {
		if (event.key() == InputConstants.KEY_DOWN) {
			picked = Math.min(picked + 1, rows() - 1);
			return true;
		}
		if (event.key() == InputConstants.KEY_UP) {
			picked = Math.max(picked - 1, query.get().isBlank() ? 0 : -1);
			return true;
		}
		return false;
	}

	private int rows() {
		return shown.isEmpty() ? recentText.size() : shown.size();
	}

	private void refresh() {
		List<MarketIndex.Entry> all = MarketIndex.all(bazaar);
		String text = query.get().trim();
		if (all == shownFrom && text.equals(shownFor)) {
			return;
		}
		shownFrom = all;
		shownFor = text;
		recentText = List.of();
		if (!text.isEmpty()) {
			shown = MarketIndex.find(all, text, MarketSearch.RECENT);
		} else {
			List<String> recent = MarketSearch.recent(bazaar);
			List<MarketIndex.Entry> known = new ArrayList<>();
			for (String name : recent) {
				MarketIndex.Entry entry = MarketIndex.byName(all, name);
				if (entry != null) {
					known.add(entry);
				}
			}
			// While the prices load, or for free text only, the names alone are still useful.
			if (known.isEmpty()) {
				recentText = List.copyOf(recent);
			}
			shown = known;
		}
		picked = Math.min(picked, Math.max(0, rows() - 1));
	}

	// ------------------------------------------------------------------ drawing

	@Override
	protected float body(float x, float y, float w) {
		refresh();
		y = field(query, "", 0f, x, y, w) + 7f;
		section(caption(), x, y);
		y += 13f;
		for (int i = 0; i < rows(); i++) {
			row(i, x, y + i * (ROW_H + ROW_GAP), w);
		}
		y += MarketSearch.RECENT * (ROW_H + ROW_GAP) - ROW_GAP;
		y = divider(x, y, w);
		if (bazaar) {
			text("Prices are buy / sell", x, y, 18f, MUTED);
		} else {
			filters(x, y, w);
		}
		y += 18f + 8f;

		String typedText = query.get().trim();
		float bw = buttonWidth("Search typed text");
		String text = text(picked);
		if (!text.isBlank()) {
			SearchText.Lines lines = sign != null ? lines(text) : null;
			String note = lines != null && lines.cut() ? " (shortened)" : "";
			text(fit("Enter: " + (lines == null ? text : lines.joined()) + note, w - bw - 10f), x, y, BUTTON, MUTED);
		}
		button("Search typed text", x + w - bw, y, Style.PRIMARY, typedText.isEmpty() ? null : () -> search(-1));
		return y + BUTTON;
	}

	private String caption() {
		if (MarketIndex.all(bazaar).isEmpty()) {
			return !bazaar && LowestBins.failed() ? "No prices right now, searches for what you typed" : "Loading items";
		}
		if (query.get().isBlank()) {
			return rows() == 0 ? "Type to search" : "Recent searches";
		}
		return shown.isEmpty() ? "No suggestion, searches for what you typed" : !bazaar && stars > 0 ? "Suggestions, prices for any stars" : "Suggestions";
	}

	private void row(int i, float x, float y, float w) {
		boolean on = i == picked;
		boolean hot = hovered(x, y, w, ROW_H);
		if (on || hot) {
			card(x, y, w, ROW_H, hot, on);
		}
		boolean known = i < shown.size();
		MarketIndex.Entry entry = known ? shown.get(i) : null;
		ItemStack icon = known ? entry.icon() : new ItemStack(Items.PAPER);
		graphics.item(icon, Math.round(x + 5f), Math.round(y + (ROW_H - 16f) * 0.5f));
		String price = known ? price(entry) : "";
		float pw = textWidth(price);
		text(price, x + w - 8f - pw, y, ROW_H, TEXT);
		String name = known ? entry.name : recentText.get(i);
		if (known && maxLevel && entry.maxLevel > 0) {
			name = "[Lvl " + entry.maxLevel + "] " + name;
		}
		int starred = known ? starsFor(entry) : 0;
		float room = w - 27f - 16f - pw - (starred > 0 ? starsWidth(starred) + 5f : 0f);
		name = fit(name, room);
		text(name, x + 27f, y, ROW_H, known ? color(entry.tier) : TEXT);
		if (starred > 0) {
			stars(starred, x + 27f + textWidth(name) + 5f, y + (ROW_H - 8f) * 0.5f);
		}
		hit(x, y, w, ROW_H, () -> search(i));
	}

	private String price(MarketIndex.Entry entry) {
		if (bazaar) {
			return coins(entry.price) + " / " + coins(entry.sell);
		}
		return coins(maxLevel && entry.maxLevel > 0 ? entry.maxPrice : entry.price);
	}

	private float starsWidth(int count) {
		return font.width(SearchText.star(1)) * Math.min(5, count) + (count > 5 ? font.width(SearchText.star(count)) : 0);
	}

	/** The stars as the item's name has them: five gold ones, then the master star's number. */
	private void stars(int count, float x, float y) {
		String gold = SearchText.star(1).repeat(Math.min(5, count));
		GuiDraw.text(graphics, font, Component.literal(gold), x, y, STAR_GOLD, false);
		if (count > 5) {
			GuiDraw.text(graphics, font, Component.literal(SearchText.star(count)), x + font.width(gold), y, STAR_RED, false);
		}
	}

	private void filters(float x, float y, float w) {
		text("Stars", x, y, 18f, MUTED);
		float at = x + textWidth("Stars") + 8f;
		for (int k = 1; k <= 10; k++) {
			star(k, stars, at, y);
			at += 18f;
		}
		chip("Max level pets", x + w - chipWidth("Max level pets"), y, maxLevel, () -> maxLevel = !maxLevel);
	}

	private void star(int k, int now, float x, float y) {
		float size = 16f;
		boolean on = k <= now;
		SignatureLook.control(graphics, x, y + 1f, size, size, hovered(x, y + 1f, size, size), false);
		String glyph = SearchText.star(k);
		int color = !on ? FAINT : k <= 5 ? STAR_GOLD : STAR_RED;
		GuiDraw.text(graphics, font, Component.literal(glyph), x + (size - font.width(glyph) + 1f) * 0.5f, y + 5f, color, false);
		hit(x, y + 1f, size, size, () -> stars = now == k ? 0 : k);
	}

	private static int color(String tier) {
		return switch (tier) {
			case "UNCOMMON" -> 0xFF55FF55;
			case "RARE" -> 0xFF8494FF;
			case "EPIC" -> 0xFFC678FF;
			case "LEGENDARY" -> 0xFFFFAA00;
			case "MYTHIC" -> 0xFFFF55FF;
			case "DIVINE" -> 0xFF55FFFF;
			case "SPECIAL", "VERY_SPECIAL", "ULTIMATE" -> 0xFFFF5555;
			default -> TEXT;
		};
	}

	static String coins(double value) {
		if (!(value > 0)) {
			return "no price";
		}
		if (value >= 999_950_000) {
			return String.format(Locale.ROOT, "%.2fb", value / 1e9);
		}
		if (value >= 999_950) {
			return String.format(Locale.ROOT, "%.1fm", value / 1e6);
		}
		if (value >= 10_000) {
			return String.format(Locale.ROOT, "%.1fk", value / 1e3);
		}
		String text = String.format(Locale.ROOT, "%,.1f", value);
		return text.endsWith(".0") ? text.substring(0, text.length() - 2) : text;
	}
}
