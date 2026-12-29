package dev.stray.client.menu;

import dev.stray.client.config.StrayConfig;
import dev.stray.client.input.MouseButtons;
import dev.stray.client.location.SkyblockLocation;
import dev.stray.client.menu.AccessoryData.Accessory;
import dev.stray.client.mixin.AbstractContainerScreenAccessor;
import dev.stray.client.render.GuiDraw;
import dev.stray.client.ui.ContainerChrome;
import dev.stray.client.ui.Theme;
import dev.stray.client.value.ItemPrices;
import dev.stray.client.value.ItemValue;
import dev.stray.client.value.LowestBins;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemLore;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Talisman guide: beside the accessory bag, the accessories that are missing, the upgrades and the
 * recombobulators left, with their lowest BIN, cheapest magical power first. It learns what you own
 * from the bag's own pages as you flip through them, so it needs no API. It only sends something
 * when you click a row: the auction house search for it.
 */
public final class TalismanGuide {
	private static final Pattern TITLE = Pattern.compile("(?:\\((\\d+)/(\\d+)\\) )?Accessory Bag(?: \\((\\d+)/(\\d+)\\))?");
	private static final Pattern PROFILE = Pattern.compile("^\\s*Profile ID: ([0-9a-fA-F-]{32,36})");
	private static final String[] TABS = {"All", "Missing", "Upgrades", "Recomb"};
	private static final int[] TIER_COLORS = {0xFFFFFFFF, 0xFF55FF55, 0xFF5C7CFF, 0xFFC04DFF, 0xFFFFAA00, 0xFFFF55FF, 0xFFFF5555, 0xFFFF5555};
	private static final int WIDTH = 210;
	private static final int MIN_WIDTH = 110;
	private static final int PAD = 6;
	private static final int ROW = 11;
	private static final int HEAD = 43;
	private static final int FOOT = 16;
	private static final int BAR = 2;
	private static final int TIP_WIDTH = 190;
	private static final long CHECK_MS = 200;

	private enum Kind {
		MISSING,
		UPGRADE,
		RECOMB
	}

	/** An accessory seen in the bag, with its rarity as it is now. */
	record Owned(String id, int tier, boolean recombed) {
	}

	/** Something to buy. {@code price} is 0 when it has none; {@code recent}: no BIN up now, so an older price. */
	private record Row(Kind kind, Accessory item, String from, double price, boolean recent, boolean withRecomb, int gain, List<Accessory> family) {
		private double perPower() {
			return price > 0 ? price / gain : Double.MAX_VALUE;
		}
	}

	private record Price(double coins, boolean recent) {
	}

	private static final Map<Integer, List<Owned>> pages = new TreeMap<>();
	private static List<Owned> carried = List.of();
	private static int pageCount;
	private static String owner = "";
	private static String profile = "";
	private static boolean changed;
	private static AbstractContainerScreen<?> shown;
	private static long nextCheck;
	private static AccessoryData.Families usedFamilies;
	private static ItemValue.Data usedPrices;
	private static boolean usedMax;
	private static Map<String, Double> usedBins;
	private static List<Row> rows = List.of();
	private static List<Row> visible = List.of();
	private static int tab;
	private static float scroll;
	private static float scrollTarget;
	private static boolean pressed;
	private static int x, y, w, h, listY, listH;
	private static final float[] tabX = new float[TABS.length + 1];

	private TalismanGuide() {
	}

	private static Matcher title(AbstractContainerScreen<?> screen) {
		return TITLE.matcher(plain(screen.getTitle().getString()));
	}

	private static boolean applies(AbstractContainerScreen<?> screen) {
		return StrayConfig.get().talismanGuide && SkyblockLocation.inSkyblock && screen instanceof ContainerScreen && title(screen).matches();
	}

	private static String plain(String text) {
		return text.replaceAll("\u00A7.", "").trim();
	}

	/** Hypixel says the profile's id on every join: another profile has another bag. */
	public static void onChat(String plain) {
		Matcher m = PROFILE.matcher(plain);
		if (m.find() && !m.group(1).equals(profile)) {
			if (!profile.isEmpty()) {
				forget();
			}
			profile = m.group(1);
		}
	}

	private static void forget() {
		pages.clear();
		carried = List.of();
		pageCount = 0;
		changed = true;
	}

	// ------------------------------------------------------------------ reading the bag

	private static void update(AbstractContainerScreen<?> screen) {
		if (screen != shown) {
			shown = screen;
			nextCheck = 0;
		}
		long now = System.currentTimeMillis();
		if (now < nextCheck) {
			return;
		}
		nextCheck = now + CHECK_MS;
		String account = String.valueOf(Minecraft.getInstance().getUser().getProfileId());
		if (!account.equals(owner)) {
			owner = account;
			forget();
		}
		read(screen);
		ItemValue.Data prices = ItemPrices.get();
		Map<String, Double> bins = LowestBins.get();
		AccessoryData.Families families = prices == null ? null : AccessoryData.get(prices.items());
		if (families == null || (bins == null && !LowestBins.failed())) {
			return;
		}
		boolean max = StrayConfig.get().talismanGuideMaxTiers;
		if (changed || max != usedMax || families != usedFamilies || prices != usedPrices || bins != usedBins) {
			changed = false;
			usedMax = max;
			usedFamilies = families;
			usedPrices = prices;
			usedBins = bins;
			List<Owned> owned = new ArrayList<>(carried);
			pages.values().forEach(owned::addAll);
			rows = plan(families, owned, prices, bins == null ? Map.of() : bins, max);
			filter();
		}
	}

	private static void read(AbstractContainerScreen<?> screen) {
		Matcher m = title(screen);
		if (!m.matches()) {
			return;
		}
		String at = m.group(1) != null ? m.group(1) : m.group(3);
		String of = m.group(2) != null ? m.group(2) : m.group(4);
		int page = at == null ? 1 : Integer.parseInt(at);
		int count = of == null ? 1 : Integer.parseInt(of);
		List<Slot> slots = screen.getMenu().slots;
		int bagSlots = 0;
		for (Slot slot : slots) {
			bagSlots += slot.container instanceof Inventory ? 0 : 1;
		}
		boolean loaded = false;
		List<Owned> bag = new ArrayList<>();
		List<Owned> inventory = new ArrayList<>();
		for (Slot slot : slots) {
			ItemStack stack = slot.getItem();
			if (stack.isEmpty()) {
				continue;
			}
			boolean own = slot.container instanceof Inventory;
			// The bottom row holds the menu's buttons: until they are there, the page is still loading.
			loaded |= !own && slot.getContainerSlot() >= bagSlots - 9;
			Owned item = owned(stack);
			if (item != null) {
				(own ? inventory : bag).add(item);
			}
		}
		if (!loaded) {
			return;
		}
		if (count != pageCount) {
			pageCount = count;
			pages.keySet().removeIf(seen -> seen > count);
			changed = true;
		}
		if (!bag.equals(pages.put(page, bag)) || !inventory.equals(carried)) {
			carried = inventory;
			changed = true;
		}
	}

	/** The accessory in this stack, or null for anything else. */
	private static Owned owned(ItemStack stack) {
		CustomData data = stack.get(DataComponents.CUSTOM_DATA);
		ItemLore lore = stack.get(DataComponents.LORE);
		if (data == null || data.isEmpty() || lore == null) {
			return null;
		}
		CompoundTag extra = data.copyTag();
		String id = extra.getString("id").orElse("");
		if (id.isEmpty()) {
			return null;
		}
		List<Component> lines = lore.lines();
		for (int i = lines.size() - 1; i >= 0; i--) {
			String line = plain(lines.get(i).getString());
			if (line.contains("ACCESSORY") || line.contains("HATCESSORY")) {
				return new Owned(id, tier(line), extra.getInt("rarity_upgrades").orElse(0) > 0);
			}
		}
		return null;
	}

	static int tier(String line) {
		// Longest names first: "UNCOMMON" contains "COMMON", "VERY SPECIAL" contains "SPECIAL".
		for (int i : new int[]{7, 6, 5, 4, 3, 1, 2, 0}) {
			if (line.contains(AccessoryData.TIERS.get(i).replace('_', ' '))) {
				return i;
			}
		}
		return 0;
	}

	private static boolean complete() {
		return pageCount > 0 && pages.size() >= pageCount;
	}

	// ------------------------------------------------------------------ what to get

	private static Price price(Accessory item, ItemValue.Data prices, Map<String, Double> bins) {
		if (!item.sold()) {
			return new Price(0, false);
		}
		Double bin = bins.get(item.id());
		return bin != null ? new Price(bin, false) : new Price(prices.price(item.id()), true);
	}

	private static List<Row> plan(AccessoryData.Families families, List<Owned> owned, ItemValue.Data prices, Map<String, Double> bins, boolean maxOnly) {
		double recomb = prices.price("RECOMBOBULATOR_3000");
		Map<Integer, Owned> best = new HashMap<>();
		Set<String> have = new HashSet<>();
		for (Owned item : owned) {
			Integer family = families.byId().get(item.id);
			have.add(item.id);
			if (family != null) {
				best.merge(family, item, (a, b) -> AccessoryData.power(b.id, b.tier) > AccessoryData.power(a.id, a.tier) ? b : a);
			}
		}
		List<Row> out = new ArrayList<>();
		for (int i = 0; i < families.all().size(); i++) {
			List<Accessory> family = families.all().get(i);
			Owned mine = best.get(i);
			int power = mine == null ? 0 : AccessoryData.power(mine.id, mine.tier);
			Accessory held = null;
			Accessory top = family.getLast();
			Row pick = null;
			for (Accessory item : family) {
				if (mine != null && item.id().equals(mine.id)) {
					held = item;
				}
				if (have.contains(item.id()) || (maxOnly && item != top)) {
					continue;
				}
				Price price = price(item, prices, bins);
				double cost = price.coins;
				int gain = AccessoryData.power(item.id(), item.tier()) - power;
				// A recombobulated accessory is only beaten by its upgrade once that is recombobulated too.
				boolean again = gain <= 0 && mine != null && mine.recombed && item.recombs();
				if (again) {
					gain = AccessoryData.power(item.id(), AccessoryData.recombed(item.tier())) - power;
					cost = cost > 0 && recomb > 0 ? cost + recomb : 0;
				}
				if (gain <= 0) {
					continue;
				}
				Row row = new Row(mine == null ? Kind.MISSING : Kind.UPGRADE, item, null, cost, price.recent, again, gain, family);
				// Without prices the first step of the line is the one to go for.
				if (pick == null || row.perPower() < pick.perPower()) {
					pick = row;
				}
			}
			if (pick != null) {
				out.add(mine == null ? pick : new Row(pick.kind, pick.item, held == null ? null : held.name(), pick.price, pick.recent,
					pick.withRecomb, pick.gain, family));
			}
			if (held != null && !mine.recombed && held.recombs() && (!maxOnly || held == top)) {
				int gain = AccessoryData.power(held.id(), AccessoryData.recombed(mine.tier)) - power;
				if (gain > 0) {
					out.add(new Row(Kind.RECOMB, held, null, recomb, false, false, gain, List.of()));
				}
			}
		}
		out.sort(Comparator.comparingDouble(Row::perPower).thenComparing((Row row) -> -row.gain).thenComparing(row -> row.item.name()));
		return out;
	}

	private static void filter() {
		visible = tab == 0 ? rows : rows.stream().filter(row -> row.kind.ordinal() == tab - 1).toList();
	}

	// ------------------------------------------------------------------ drawing

	/** Draws the panel; called while the screen draws, after its slots. */
	public static void extract(AbstractContainerScreen<?> screen, GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
		w = 0;
		if (!applies(screen)) {
			return;
		}
		update(screen);
		AbstractContainerScreenAccessor box = (AbstractContainerScreenAccessor) screen;
		int left = box.stray$leftPos() + box.stray$imageWidth() + ContainerChrome.margin(screen) + 4;
		int room = screen.width - left - 4;
		if (room < MIN_WIDTH) {
			return; // no space beside the bag at this GUI scale
		}
		Theme.refresh();
		Font font = Minecraft.getInstance().font;
		x = left;
		y = box.stray$topPos();
		w = Math.min(WIDTH, room);
		int inner = w - PAD * 2;
		String note = note();
		if (note != null) {
			listH = 0;
			h = 31;
			GuiDraw.panel(graphics, x, y, w, h, 5, Theme.HUD_WINDOW, Theme.HUD_LINE, Theme.ACCENT);
			GuiDraw.small(graphics, font, "Talisman guide", x + PAD, y + 5, Theme.ACCENT);
			GuiDraw.small(graphics, font, ContainerValue.fit(font, note, inner), x + PAD, y + 18, Theme.MUTED);
			return;
		}

		int content = Math.max(1, visible.size()) * ROW;
		int maxH = Math.min(Math.max(box.stray$imageHeight(), 160), screen.height - y - 4);
		listY = y + HEAD;
		listH = Math.max(ROW, Math.min(content, maxH - HEAD - FOOT));
		h = HEAD + listH + FOOT;
		float max = Math.max(0, content - listH);
		scrollTarget = Math.max(0, Math.min(max, scrollTarget));
		scroll += (scrollTarget - scroll) * 0.35f;
		if (Math.abs(scrollTarget - scroll) < 0.5f) {
			scroll = scrollTarget;
		}

		GuiDraw.panel(graphics, x, y, w, h, 5, Theme.HUD_WINDOW, Theme.HUD_LINE, Theme.ACCENT);
		GuiDraw.small(graphics, font, "Talisman guide", x + PAD, y + 5, Theme.ACCENT);
		String power = "+" + visible.stream().mapToInt(Row::gain).sum() + " MP";
		GuiDraw.small(graphics, font, power, x + PAD + inner - GuiDraw.smallWidth(font, power), y + 5, Theme.MUTED);
		tabs(graphics, font, mouseX, mouseY);
		boolean only = StrayConfig.get().talismanGuideMaxTiers;
		boolean overToggle = mouseX >= x && mouseX < x + w && mouseY >= y + 30 && mouseY < y + 42;
		GuiDraw.panel(graphics, x + PAD, y + 33, 7, 7, 2, only ? Theme.ACCENT : Theme.HUD_TRACK, only || overToggle ? Theme.ACCENT : Theme.HUD_LINE);
		GuiDraw.small(graphics, font, "Max tiers only", x + PAD + 11, y + 32, only || overToggle ? Theme.TEXT : Theme.MUTED);

		int listW = inner - (max > 0 ? BAR + 3 : 0);
		Row hovered = null;
		if (visible.isEmpty()) {
			GuiDraw.small(graphics, font, ContainerValue.fit(font, "Nothing left here", inner), x + PAD, listY + 2, Theme.MUTED);
		} else if (GuiDraw.scissor(graphics, x, listY, w, listH)) {
			boolean inList = mouseX >= x && mouseX < x + w && mouseY >= listY && mouseY < listY + listH;
			for (int i = 0; i < visible.size(); i++) {
				float rowY = listY + i * ROW - scroll;
				if (rowY + ROW <= listY || rowY >= listY + listH) {
					continue;
				}
				Row row = visible.get(i);
				if (inList && mouseY >= rowY && mouseY < rowY + ROW) {
					hovered = row;
					GuiDraw.fill(graphics, x + PAD - 3, rowY, listW + 6, ROW, Theme.HUD_CARD_HOVER);
				}
				String price = cost(row);
				float priceX = x + PAD + listW - GuiDraw.smallWidth(font, price);
				String gain = "+" + row.gain;
				float gainX = x + PAD + listW - 38 - GuiDraw.smallWidth(font, gain);
				String name = row.kind == Kind.RECOMB && tab == 0 ? "Recomb " + row.item.name() : row.item.name();
				GuiDraw.small(graphics, font, ContainerValue.fit(font, name, (int) (gainX - x - PAD - 4)), x + PAD, rowY + 2, TIER_COLORS[row.item.tier()]);
				GuiDraw.small(graphics, font, gain, gainX, rowY + 2, Theme.ACCENT);
				GuiDraw.small(graphics, font, price, priceX, rowY + 2, row.price > 0 && !row.recent ? Theme.TEXT : Theme.MUTED);
			}
			GuiDraw.disableScissor(graphics);
		}
		if (max > 0) {
			int barX = x + w - PAD - BAR + 2;
			float knob = Math.max(10, listH * listH / (float) content);
			GuiDraw.fill(graphics, barX, listY, BAR, listH, Theme.HUD_TRACK);
			GuiDraw.fill(graphics, barX, listY + (listH - knob) * (scroll / max), BAR, knob, Theme.ACCENT);
		}
		int footY = listY + listH;
		GuiDraw.fill(graphics, x + PAD, footY + 2, inner, 0.5f, Theme.HUD_LINE);
		String all = ContainerValue.coins(visible.stream().mapToDouble(Row::price).sum());
		GuiDraw.small(graphics, font, visible.size() + " left", x + PAD, footY + 6, Theme.MUTED);
		GuiDraw.small(graphics, font, all, x + PAD + inner - GuiDraw.smallWidth(font, all), footY + 6, Theme.ACCENT);
		if (hovered != null) {
			tooltip(graphics, font, screen, hovered, mouseX, mouseY);
		}
	}

	/** What stands in place of the list while it can't be complete. */
	private static String note() {
		if (!complete()) {
			return pageCount == 0 ? "Reading your bag" : "Flip through your bag: " + pages.size() + " of " + pageCount + " pages";
		}
		return usedFamilies == null ? "Loading prices" : null;
	}

	private static void tabs(GuiGraphicsExtractor graphics, Font font, int mouseX, int mouseY) {
		float at = x + PAD;
		for (int i = 0; i < TABS.length; i++) {
			int width = GuiDraw.smallWidth(font, TABS[i]);
			tabX[i] = at;
			boolean over = mouseX >= at - 2 && mouseX < at + width + 2 && mouseY >= y + 15 && mouseY < y + 28;
			GuiDraw.small(graphics, font, TABS[i], at, y + 18, i == tab ? Theme.ACCENT : over ? Theme.TEXT : Theme.MUTED);
			if (i == tab) {
				GuiDraw.fill(graphics, at, y + 27, width, 1, Theme.ACCENT);
			}
			at += width + 7;
		}
		tabX[TABS.length] = at;
	}

	private static String cost(Row row) {
		return row.price > 0 ? (row.recent ? "~" : "") + ContainerValue.coins(row.price) : row.item.sold() ? "no BIN" : "not sold";
	}

	private static void tooltip(GuiGraphicsExtractor graphics, Font font, AbstractContainerScreen<?> screen, Row row, int mouseX, int mouseY) {
		List<String[]> lines = new ArrayList<>();
		if (row.kind == Kind.RECOMB) {
			lines.add(new String[]{"Recombobulator 3000", cost(row)});
		} else {
			if (row.from != null) {
				lines.add(new String[]{"You have", row.from});
			}
			lines.add(new String[]{row.withRecomb ? "Lowest BIN + recomb" : row.recent && row.price > 0 ? "No BIN now, last price" : "Lowest BIN", cost(row)});
		}
		lines.add(new String[]{"Magical power", "+" + row.gain});
		if (row.price > 0) {
			lines.add(new String[]{"Coins per power", ContainerValue.coins(row.price / row.gain)});
		}
		List<String> steps = new ArrayList<>();
		if (row.family.size() > 1 && row.family.size() < 11) {
			for (Accessory item : row.family) {
				Price price = price(item, usedPrices, usedBins == null ? Map.of() : usedBins);
				lines.add(new String[]{item.name(), price.coins > 0 ? (price.recent ? "~" : "") + ContainerValue.coins(price.coins) : item.sold() ? "no BIN" : "not sold",
					String.valueOf(item.tier())});
			}
		}
		if (row.kind != Kind.RECOMB) {
			steps.addAll(wrap(font, row.item.source(), TIP_WIDTH - PAD * 2));
		}
		if (searchable(row)) {
			steps.add("Click to search the auction house");
		}
		int boxH = 17 + lines.size() * 10 + (steps.isEmpty() ? 0 : 3 + steps.size() * 10) + 3;
		int boxX = Math.max(2, Math.min(mouseX + 10, screen.width - TIP_WIDTH - 2));
		int boxY = Math.max(2, Math.min(mouseY + 8, screen.height - boxH - 2));
		int inner = TIP_WIDTH - PAD * 2;
		GuiDraw.panel(graphics, boxX, boxY, TIP_WIDTH, boxH, 5, Theme.withAlpha(Theme.HUD_WINDOW, 0xF8), Theme.HUD_LINE, Theme.ACCENT);
		GuiDraw.small(graphics, font, ContainerValue.fit(font, row.item.name(), inner), boxX + PAD, boxY + 5, TIER_COLORS[row.item.tier()]);
		float lineY = boxY + 17;
		for (String[] line : lines) {
			String value = ContainerValue.fit(font, line[1], inner * 2 / 3);
			int valueW = GuiDraw.smallWidth(font, value);
			int color = line.length > 2 ? TIER_COLORS[Integer.parseInt(line[2])] : Theme.MUTED;
			GuiDraw.small(graphics, font, ContainerValue.fit(font, line[0], inner - valueW - 4), boxX + PAD, lineY, color);
			GuiDraw.small(graphics, font, value, boxX + PAD + inner - valueW, lineY, Theme.TEXT);
			lineY += 10;
		}
		lineY += 3;
		for (String line : steps) {
			GuiDraw.small(graphics, font, line, boxX + PAD, lineY, Theme.MUTED);
			lineY += 10;
		}
	}

	private static List<String> wrap(Font font, String text, int width) {
		List<String> out = new ArrayList<>();
		String line = "";
		for (String word : text.split(" ")) {
			String longer = line.isEmpty() ? word : line + " " + word;
			if (!line.isEmpty() && GuiDraw.smallWidth(font, longer) > width) {
				out.add(line);
				line = word;
			} else {
				line = longer;
			}
		}
		if (!line.isEmpty()) {
			out.add(line);
		}
		return out;
	}

	// ------------------------------------------------------------------ mouse

	private static boolean over(AbstractContainerScreen<?> screen, double mouseX, double mouseY) {
		return w > 0 && screen == shown && applies(screen) && mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + h;
	}

	private static boolean searchable(Row row) {
		return row.kind != Kind.RECOMB && row.item.sold();
	}

	public static boolean mouseScrolled(AbstractContainerScreen<?> screen, double mouseX, double mouseY, double amount) {
		if (!over(screen, mouseX, mouseY)) {
			return false;
		}
		scrollTarget -= (float) amount * ROW * 2;
		return true;
	}

	public static boolean mouseClicked(AbstractContainerScreen<?> screen, MouseButtonEvent event) {
		// The panel lies outside the bag: a click that isn't taken here would throw the held item.
		pressed = over(screen, event.x(), event.y());
		if (!pressed || listH == 0 || !MouseButtons.left(event)) {
			return pressed;
		}
		if (event.y() >= y + 15 && event.y() < y + 28) {
			for (int i = 0; i < TABS.length; i++) {
				if (event.x() >= tabX[i] - 2 && event.x() < tabX[i + 1] - 4) {
					tab = i;
					scroll = scrollTarget = 0;
					filter();
				}
			}
			return true;
		}
		if (event.y() >= y + 30 && event.y() < y + 42) {
			StrayConfig config = StrayConfig.get();
			config.talismanGuideMaxTiers = !config.talismanGuideMaxTiers;
			config.save();
			scroll = scrollTarget = 0;
			nextCheck = 0;
			return true;
		}
		int index = (int) Math.floor((event.y() - listY + scroll) / ROW);
		Minecraft client = Minecraft.getInstance();
		if (event.y() >= listY && event.y() < listY + listH && index >= 0 && index < visible.size() && client.player != null
			&& screen.getMenu().getCarried().isEmpty() && searchable(visible.get(index))) {
			String name = visible.get(index).item.name();
			client.player.closeContainer();
			client.player.connection.sendCommand("ahs " + name);
			pressed = false;
		}
		return true;
	}

	/** The release of a press on the panel; any other release is the menu's own. */
	public static boolean mouseReleased() {
		boolean ours = pressed;
		pressed = false;
		return ours;
	}
}
