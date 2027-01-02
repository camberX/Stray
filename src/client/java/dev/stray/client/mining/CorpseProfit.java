package dev.stray.client.mining;

// What a looted Glacite Mineshaft corpse looks like in chat, and that the Resourceful perk can save
// the key, is from SkyHanni (https://github.com/SkyHanniStudios/SkyHanni), LGPL-2.1.

import dev.stray.client.config.StrayConfig;
import dev.stray.client.config.UnloadState;
import dev.stray.client.item.SkyblockItems;
import dev.stray.client.location.SkyblockLocation;
import dev.stray.client.render.SlayerHudRenderer;
import dev.stray.client.util.Chat;
import dev.stray.client.util.Text;
import dev.stray.client.value.ItemPrices;
import dev.stray.client.value.ItemValue;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Corpse profit: what each looted corpse was worth after its key, as a chat line with the loot in
 * its hover, and a running total for the HUD. Only reads chat and public prices.
 */
public final class CorpseProfit {
	public static final String[] PRICES = {"Sell offer", "Instant sell"};

	private static final Pattern TITLE = Pattern.compile("^\\s*(LAPIS|TUNGSTEN|UMBER|VANGUARD) CORPSE LOOT!\\s*$");
	private static final Pattern END = Pattern.compile("^\\s*▬{20,}\\s*$");
	private static final Pattern ITEM = Pattern.compile("^ {4}\\s*(.+?)(?: x([\\d,]+))?\\s*$");
	private static final Pattern BOOK = Pattern.compile("^Enchanted Book \\((.+) ([IVX]+)\\)$");
	/** A gemstone's symbol in front of its name. */
	private static final Pattern SYMBOL = Pattern.compile("^[^\\p{L}\\p{N}]+");
	/** Not worth coins, so no price is missing. */
	private static final Pattern POWDER = Pattern.compile("Powder\\b");
	private static final String KEY_SAVED = "LUCKY! Your Resourceful perk saved your key from being consumed!";
	private static final List<String> ROMAN = List.of("I", "II", "III", "IV", "V", "VI", "VII", "VIII", "IX", "X");
	/** The line waits for the rest of the chat, and for prices when they are still loading. */
	private static final long SETTLE_MS = 300L;
	private static final long PRICES_MS = 20_000L;
	private static final long OPEN_MS = 2_000L;

	/** Looted so far, per corpse type. Kept as amounts, so the total always uses today's prices. */
	public static final class Totals {
		public long corpses;
		public long keysSaved;
		public Map<String, Long> items = new HashMap<>();
	}

	public record Row(String name, long amount, double value) {
	}

	/** {@code ready} is false while the prices load. */
	public record View(long corpses, List<Row> rows, double loot, long keys, double keyCost, boolean ready) {
		public double profit() {
			return loot - keyCost;
		}
	}

	private record Drop(Component line, String id, long amount) {
	}

	private record Looted(CorpseEsp.Type type, List<Drop> drops, long at) {
	}

	private static final Map<String, Totals> SESSION = new HashMap<>();
	private static final ArrayDeque<Looted> WAITING = new ArrayDeque<>();
	private static List<Drop> open;
	private static CorpseEsp.Type openType;
	private static long openedAt;
	private static boolean keySaved;
	private static View view;
	private static long viewAt;

	private CorpseProfit() {
	}

	public static boolean hudOn() {
		return StrayConfig.get().corpseProfit && StrayConfig.get().corpseProfitHud;
	}

	/** Every chat line as it came: the indent tells loot from the rest. */
	public static void onChat(Component message) {
		if (!StrayConfig.get().corpseProfit || !SkyblockLocation.inMineshaft()) {
			return;
		}
		String plain = Text.strip(message.getString());
		if (plain.trim().equals(KEY_SAVED)) {
			keySaved = true;
			return;
		}
		Matcher title = TITLE.matcher(plain);
		if (title.matches()) {
			openType = CorpseEsp.Type.ofName(title.group(1));
			open = new ArrayList<>();
			openedAt = System.currentTimeMillis();
			return;
		}
		if (open == null) {
			return;
		}
		if (System.currentTimeMillis() - openedAt > OPEN_MS) {
			open = null;
			return;
		}
		if (END.matcher(plain).matches()) {
			WAITING.add(new Looted(openType, open, System.currentTimeMillis()));
			open = null;
			return;
		}
		Matcher item = ITEM.matcher(plain);
		if (item.matches()) {
			long amount = item.group(2) == null ? 1 : Long.parseLong(item.group(2).replace(",", ""));
			open.add(new Drop(CompactChestChat.trimmed(message), idOf(item.group(1)), amount));
		}
	}

	public static void tick(Minecraft client) {
		if (client.player == null || !StrayConfig.get().corpseProfit) {
			return;
		}
		if (client.player.tickCount % 20 == 0 && SkyblockLocation.inMineshaft()) {
			ItemPrices.get();
		}
		Looted next = WAITING.peek();
		if (next == null) {
			return;
		}
		long waited = System.currentTimeMillis() - next.at;
		if (waited < SETTLE_MS || ItemPrices.get() == null && waited < PRICES_MS) {
			return;
		}
		WAITING.poll();
		finish(next, keySaved);
		keySaved = false;
	}

	public static void onWorldChange() {
		open = null;
		if (WAITING.isEmpty()) {
			keySaved = false;
		}
	}

	private static void finish(Looted looted, boolean saved) {
		StrayConfig config = StrayConfig.get();
		count(SESSION, looted, saved);
		count(config.corpseProfitData, looted, saved);
		view = null;
		UnloadState.markDirty();
		if (config.corpseProfitChat) {
			Chat.tell(line(looted, saved));
		}
	}

	private static void count(Map<String, Totals> into, Looted looted, boolean saved) {
		Totals totals = into.computeIfAbsent(looted.type.name(), k -> new Totals());
		totals.corpses++;
		if (saved) {
			totals.keysSaved++;
		}
		for (Drop drop : looted.drops) {
			if (drop.id != null) {
				totals.items.merge(drop.id, drop.amount, Long::sum);
			}
		}
	}

	private static Component line(Looted looted, boolean saved) {
		MutableComponent name = Component.literal(looted.type.label + " Corpse").withColor(looted.type.rgb);
		ItemValue.Data data = ItemPrices.get();
		if (data == null) {
			return Chat.prefix().append(name).append(Component.literal("§7: no prices right now"));
		}
		double profit = 0;
		List<Map.Entry<Component, Double>> lines = new ArrayList<>();
		for (Drop drop : looted.drops) {
			double value = worth(data, drop.id) * drop.amount;
			profit += value;
			lines.add(Map.entry(drop.line, value));
		}
		lines.sort(Map.Entry.<Component, Double>comparingByValue().reversed());
		MutableComponent hover = Component.empty().append(name.copy());
		for (Map.Entry<Component, Double> entry : lines) {
			hover.append(Component.literal("\n")).append(entry.getKey())
				.append(Component.literal(entry.getValue() > 0 ? " §8- §6" + coins(entry.getValue()) : POWDER.matcher(entry.getKey().getString()).find() ? "" : " §8- no price"));
		}
		String key = looted.type.key;
		if (key != null) {
			double cost = saved ? 0 : cost(data, key);
			profit -= cost;
			hover.append(Component.literal("\n§7" + name(key) + " §8- " + (saved ? "§asaved by Resourceful" : cost > 0 ? "§c-" + coins(cost) : "no price")));
		}
		hover.append(Component.literal("\n\n§7Loot priced as " + PRICES[priceMode()].toLowerCase(Locale.ROOT)));
		MutableComponent out = Chat.prefix().append(name)
			.append(Component.literal("§7: " + (profit < 0 ? "§c" : "§a+") + coins(profit)));
		return out.withStyle(style -> style.withHoverEvent(new HoverEvent.ShowText(hover)));
	}

	/** The running total of this session or of all time, for the HUD; worked out again once a second. */
	public static View view() {
		long now = System.currentTimeMillis();
		if (view == null || now - viewAt > 1000L) {
			viewAt = now;
			view = sum(StrayConfig.get().corpseProfitSession ? SESSION : StrayConfig.get().corpseProfitData);
		}
		return view;
	}

	private static View sum(Map<String, Totals> all) {
		ItemValue.Data data = ItemPrices.get();
		Map<String, Long> items = new HashMap<>();
		long corpses = 0;
		long keys = 0;
		double keyCost = 0;
		for (Map.Entry<String, Totals> entry : all.entrySet()) {
			CorpseEsp.Type type = CorpseEsp.Type.ofName(entry.getKey());
			Totals totals = entry.getValue();
			if (type == null || totals == null) {
				continue;
			}
			corpses += totals.corpses;
			if (type.key != null) {
				long used = Math.max(0, totals.corpses - totals.keysSaved);
				keys += used;
				keyCost += data == null ? 0 : used * cost(data, type.key);
			}
			totals.items.forEach((id, amount) -> items.merge(id, amount, Long::sum));
		}
		List<Row> rows = new ArrayList<>();
		double loot = 0;
		for (Map.Entry<String, Long> entry : items.entrySet()) {
			double value = data == null ? 0 : worth(data, entry.getKey()) * entry.getValue();
			loot += value;
			rows.add(new Row(name(entry.getKey()), entry.getValue(), value));
		}
		rows.sort(Comparator.comparingDouble(Row::value).reversed());
		return new View(corpses, rows, loot, keys, keyCost, data != null);
	}

	/** Made-up numbers for the HUD editor. */
	public static View sample() {
		return new View(7, List.of(new Row("Umber Plate", 2, 28_700_000), new Row("Refined Tungsten", 3, 7_900_000),
			new Row("Blue Goblin Egg", 2, 3_600_000), new Row("Glacite Jewel", 11, 990_000), new Row("Suspicious Scrap", 5, 686_000)),
			41_876_000, 4, 12_300_000, true);
	}

	public static void reset(boolean all) {
		SESSION.clear();
		if (all) {
			StrayConfig.get().corpseProfitData.clear();
			UnloadState.markDirty();
		}
		view = null;
	}

	/** Shows a changed price setting right away. */
	public static void refresh() {
		view = null;
	}

	private static int priceMode() {
		return StrayConfig.get().corpseProfitPrice == 1 ? 1 : 0;
	}

	/** What one sells for. A sell offer far above what buyers pay is an empty market and isn't believed. */
	private static double worth(ItemValue.Data data, String id) {
		if (id == null) {
			return 0;
		}
		ItemPrices.Quote quote = ItemPrices.bazaar().get(id);
		if (quote == null) {
			return data.price(id);
		}
		return priceMode() == 1 || quote.buy() > quote.sell() * 3 && quote.sell() > 0 ? quote.sell() : quote.buy();
	}

	/** What a key costs to buy right now. */
	private static double cost(ItemValue.Data data, String id) {
		ItemPrices.Quote quote = ItemPrices.bazaar().get(id);
		return quote != null && quote.buy() > 0 ? quote.buy() : data.price(id);
	}

	/** The item id of a loot line's name, or null for powder and anything unknown. */
	static String idOf(String raw) {
		String name = SYMBOL.matcher(raw).replaceFirst("").trim();
		if (name.endsWith(" Powder")) {
			return null;
		}
		Matcher book = BOOK.matcher(name);
		if (book.matches()) {
			int level = ROMAN.indexOf(book.group(2)) + 1;
			return "ENCHANTMENT_" + book.group(1).toUpperCase(Locale.ROOT).replace("'", "").replace(' ', '_').replace('-', '_') + "_" + level;
		}
		String id = SkyblockItems.idFromName(name);
		if (id == null && name.endsWith(" Dye")) {
			return "DYE_" + name.substring(0, name.length() - 4).toUpperCase(Locale.ROOT).replace(' ', '_');
		}
		return id;
	}

	private static String name(String id) {
		if (id.startsWith("ENCHANTMENT_")) {
			int split = id.lastIndexOf('_');
			int level = Integer.parseInt(id.substring(split + 1));
			return words(id.substring("ENCHANTMENT_".length(), split)) + (level >= 1 && level <= ROMAN.size() ? ROMAN.get(level - 1) : String.valueOf(level));
		}
		if (id.startsWith("DYE_")) {
			return words(id.substring("DYE_".length())) + "Dye";
		}
		SkyblockItems.Entry entry = SkyblockItems.get(id);
		return entry == null || entry.name() == null ? id : SYMBOL.matcher(Text.strip(entry.name())).replaceFirst("");
	}

	/** "ICE_COLD" as "Ice Cold ". */
	private static String words(String id) {
		StringBuilder out = new StringBuilder();
		for (String word : id.split("_")) {
			out.append(word.charAt(0)).append(word.substring(1).toLowerCase(Locale.ROOT)).append(' ');
		}
		return out.toString();
	}

	public static String coins(double value) {
		return SlayerHudRenderer.shortNumber(value);
	}
}
