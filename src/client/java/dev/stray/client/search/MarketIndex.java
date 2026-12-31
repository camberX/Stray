package dev.stray.client.search;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.stray.client.item.ItemIds;
import dev.stray.client.item.SkyblockItems;
import dev.stray.client.profile.AttributeShards;
import dev.stray.client.ui.ProfileViewerScreen;
import dev.stray.client.util.Text;
import dev.stray.client.value.ItemPrices;
import dev.stray.client.value.ItemValue;
import dev.stray.client.value.LowestBins;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** What the auction house and the bazaar sell right now, by name, for the search window's suggestions. */
public final class MarketIndex {
	private static final String[] TIERS = {"COMMON", "UNCOMMON", "RARE", "EPIC", "LEGENDARY", "MYTHIC", "DIVINE"};
	private static final String[] ROMAN = {"", "I", "II", "III", "IV", "V", "VI", "VII", "VIII", "IX", "X"};
	/** Enchantments whose name in game is not their id. */
	private static final Map<String, String> ENCHANTS = Map.ofEntries(
		Map.entry("LOOTING_NEW", "Looting"), Map.entry("HARDENED_MANA", "Hardened Vitality"),
		Map.entry("FEROCIOUS_MANA", "Vivacious Vitality"), Map.entry("STRONG_MANA", "Strong Vitality"),
		Map.entry("MANA_VAMPIRE", "Vampiric Vitality"), Map.entry("DRAGON_HUNTER", "Gravity"),
		Map.entry("MAGMARIZER", "Pyroclasm"), Map.entry("ULTIMATE_REITERATE", "Duplex"),
		Map.entry("ULTIMATE_BOBBIN_TIME", "Bobbin' Time"), Map.entry("ARCANE", "Woodsplitter"),
		Map.entry("TURBO_COCO", "Turbo-Cocoa"), Map.entry("TURBO_CACTUS", "Turbo-Cacti"),
		Map.entry("AIMING", "Dragon Tracer"), Map.entry("PRISTINE", "Prismatic"), Map.entry("SYPHON", "Drain"),
		Map.entry("ULTIMATE_WISE", "Ultimate Wise"), Map.entry("ULTIMATE_JERRY", "Ultimate Jerry"));
	private static final Map<String, String> PETS = Map.of("TYRANNOSAURUS", "T-Rex");
	/** Runes whose id is not their name; they are left out. */
	private static final Set<String> ODD_RUNES = Set.of("AXE_FADING_BLUE", "AXE_FADING_GREEN", "AXE_FADING_WHITE",
		"BLOOD_2", "DRAGON", "MAGIC", "MEOW_MUSIC", "ZOMBIE_SLAYER");

	/**
	 * One suggestion. {@code price} is the lowest BIN or the bazaar's buy price, 0 when unknown.
	 * {@code stars} is how many normal stars it takes (0 for none); {@code maxLevel} is 0 unless it is a pet.
	 */
	public static final class Entry {
		public final String id;
		public final String name;
		/** What goes into the search; the name, unless Hypixel wants it shorter. */
		public final String search;
		public final String tier;
		public final double price;
		public final double sell;
		public final int stars;
		public final boolean masterStars;
		public final int maxLevel;
		public final double maxPrice;
		private final String match;
		private final int order;
		private ItemStack icon;

		private Entry(String id, String name, String search, String tier, double price, double sell, int stars, boolean masterStars,
				int maxLevel, double maxPrice, String match, int order) {
			this.id = id;
			// The ™ only has to be in the search itself.
			this.name = name.replace("™", "");
			this.search = search;
			this.tier = tier == null ? "" : tier.toUpperCase(Locale.ROOT);
			this.price = price;
			this.sell = sell;
			this.stars = stars;
			this.masterStars = masterStars;
			this.maxLevel = maxLevel;
			this.maxPrice = maxPrice;
			this.match = match.replace("™", "").toLowerCase(Locale.ROOT);
			this.order = order;
		}

		public ItemStack icon() {
			if (icon == null) {
				icon = makeIcon(this);
			}
			return icon;
		}
	}

	private static List<Entry> auction = List.of();
	private static List<Entry> bazaar = List.of();
	private static Object auctionBins;
	private static Object auctionItems;
	private static Object bazaarQuotes;
	private static Object bazaarItems;
	private static Object bazaarShards;

	private MarketIndex() {
	}

	/** Everything for one of the two; empty while the prices load. Asking starts loading them. */
	public static List<Entry> all(boolean forBazaar) {
		ItemValue.Data data = ItemPrices.get();
		Map<String, JsonObject> items = data == null ? Map.of() : data.items();
		if (forBazaar) {
			Map<String, ItemPrices.Quote> quotes = ItemPrices.bazaar();
			List<AttributeShards.Shard> shards = AttributeShards.shards();
			if (quotes != bazaarQuotes || items != bazaarItems || shards != bazaarShards) {
				bazaarQuotes = quotes;
				bazaarItems = items;
				bazaarShards = shards;
				bazaar = buildBazaar(quotes, items, shards);
			}
			return bazaar;
		}
		Map<String, Double> bins = LowestBins.get();
		if (bins != null && (bins != auctionBins || items != auctionItems)) {
			auctionBins = bins;
			auctionItems = items;
			auction = buildAuction(bins, items);
		}
		return auction;
	}

	/** The best {@code limit} matches: every typed word is somewhere in the name. */
	public static List<Entry> find(List<Entry> all, String typed, int limit) {
		String query = typed.trim().toLowerCase(Locale.ROOT);
		if (query.isEmpty()) {
			return List.of();
		}
		String[] words = query.split("\\s+");
		List<Entry> found = new ArrayList<>();
		for (Entry entry : all) {
			boolean fits = true;
			for (String word : words) {
				if (!entry.match.contains(word)) {
					fits = false;
					break;
				}
			}
			if (fits) {
				found.add(entry);
			}
		}
		found.sort(Comparator.comparingInt((Entry entry) -> rank(entry, query))
			.thenComparingInt(entry -> entry.order)
			.thenComparing(entry -> entry.name));
		return found.size() > limit ? List.copyOf(found.subList(0, limit)) : found;
	}

	private static int rank(Entry entry, String query) {
		String name = entry.name.toLowerCase(Locale.ROOT);
		if (name.equals(query)) {
			return 0;
		}
		return name.startsWith(query) ? 1 : name.contains(" " + query) ? 2 : 3;
	}

	/** The entry with exactly this name, or null. */
	public static Entry byName(List<Entry> all, String name) {
		for (Entry entry : all) {
			if (entry.name.equalsIgnoreCase(name)) {
				return entry;
			}
		}
		return null;
	}

	// ------------------------------------------------------------------ auction house

	private static List<Entry> buildAuction(Map<String, Double> bins, Map<String, JsonObject> items) {
		Map<String, Entry> byName = new HashMap<>();
		Map<String, Map<String, Double>> pets = new HashMap<>();
		for (Map.Entry<String, Double> bin : bins.entrySet()) {
			String id = bin.getKey();
			double price = bin.getValue();
			if (id.startsWith("PET-")) {
				int dash = id.indexOf('-', 4);
				if (dash > 0) {
					pets.computeIfAbsent(id.substring(4, dash), k -> new HashMap<>()).put(id.substring(dash + 1), price);
				}
				continue;
			}
			if (id.startsWith("RUNE-")) {
				String rune = id.substring(5).replaceFirst("-\\d+$", "");
				if (!ODD_RUNES.contains(rune)) {
					put(byName, plain(id, title(rune) + " Rune", "", price, 0, false));
				}
				continue;
			}
			if (id.indexOf('-') >= 0) {
				continue;
			}
			String name = name(id, items);
			if (name == null && id.startsWith("DYE_")) {
				name = title(id.substring(4)) + " Dye";
			}
			if (name == null) {
				continue;
			}
			int stars = 0;
			boolean master = false;
			JsonObject item = items.get(id);
			JsonElement costs = item == null ? null : item.get("upgrade_costs");
			if (costs != null && costs.isJsonArray()) {
				String essence = essence(costs);
				if (essence != null) {
					stars = Math.min(5, costs.getAsJsonArray().size());
					// Kuudra gear has its own upgrades and never shows a master star.
					master = stars == 5 && !essence.equals("CRIMSON");
				}
			}
			put(byName, plain(id, name, tier(id, items), price, stars, master));
		}
		for (Map.Entry<String, Map<String, Double>> pet : pets.entrySet()) {
			Entry entry = pet(pet.getKey(), pet.getValue());
			if (entry != null) {
				put(byName, entry);
			}
		}
		return List.copyOf(byName.values());
	}

	private static Entry plain(String id, String name, String tier, double price, int stars, boolean master) {
		return new Entry(id, name, name, tier, price, 0, stars, master, 0, 0, name, name.length());
	}

	/** A pet at its highest rarity: any level, and level 100 (200 for the dragons that go that far). */
	private static Entry pet(String type, Map<String, Double> prices) {
		int top = -1;
		int max = 100;
		for (String key : prices.keySet()) {
			String[] parts = key.split("-");
			for (int i = 0; i < TIERS.length; i++) {
				if (TIERS[i].equals(parts[0])) {
					top = Math.max(top, i);
				}
			}
			if (parts.length > 1 && parts[1].equals("200")) {
				max = 200;
			}
		}
		if (top < 0) {
			return null;
		}
		String tier = TIERS[top];
		double maxPrice = prices.getOrDefault(tier + "-" + max, 0d);
		double price = prices.getOrDefault(tier, maxPrice);
		String name = PETS.getOrDefault(type, title(type));
		return new Entry("PET-" + type, name, name, tier, price, 0, 0, false, max, maxPrice, name + " pet", name.length());
	}

	/** Some items have several ids under one name; the cheapest stays, and stars from any of them. */
	private static void put(Map<String, Entry> byName, Entry entry) {
		byName.merge(entry.name.toLowerCase(Locale.ROOT), entry, (a, b) -> {
			if (a.maxLevel != b.maxLevel) {
				return a.maxLevel > 0 ? a : b;
			}
			Entry cheap = a.price <= b.price ? a : b;
			Entry other = cheap == a ? b : a;
			return cheap.stars >= other.stars ? cheap : plain(cheap.id, cheap.name, cheap.tier, cheap.price, other.stars, other.masterStars);
		});
	}

	private static String essence(JsonElement costs) {
		for (JsonElement step : costs.getAsJsonArray()) {
			if (!step.isJsonArray()) {
				continue;
			}
			for (JsonElement cost : step.getAsJsonArray()) {
				if (cost.isJsonObject() && cost.getAsJsonObject().has("essence_type")) {
					return cost.getAsJsonObject().get("essence_type").getAsString();
				}
			}
		}
		return null;
	}

	// ------------------------------------------------------------------ bazaar

	private static List<Entry> buildBazaar(Map<String, ItemPrices.Quote> quotes, Map<String, JsonObject> items, List<AttributeShards.Shard> shards) {
		Map<String, AttributeShards.Shard> shardById = new HashMap<>();
		for (AttributeShards.Shard shard : shards) {
			shardById.put(shard.bazaarId(), shard);
		}
		List<Entry> all = new ArrayList<>(quotes.size());
		for (Map.Entry<String, ItemPrices.Quote> quote : quotes.entrySet()) {
			String id = quote.getKey();
			double buy = quote.getValue().buy();
			double sell = quote.getValue().sell();
			String name;
			String search = null;
			String tier = "";
			String extra = "";
			int order = -1;
			int last = id.lastIndexOf('_');
			if (id.startsWith("ENCHANTMENT_") && last > 12) {
				String key = id.substring(12, last);
				int level;
				try {
					level = Integer.parseInt(id.substring(last + 1));
				} catch (NumberFormatException e) {
					continue;
				}
				String base = ENCHANTS.get(key);
				if (base == null) {
					base = title(key.startsWith("ULTIMATE_") ? key.substring(9) : key);
				}
				name = base + " " + (level > 0 && level < ROMAN.length ? ROMAN[level] : String.valueOf(level));
				tier = key.startsWith("ULTIMATE_") ? "MYTHIC" : "RARE";
				extra = " " + level;
				// Highest level first within one enchantment.
				order = base.length() * 20 + 19 - Math.min(19, level);
			} else if (id.startsWith("SHARD_")) {
				AttributeShards.Shard shard = shardById.get(id);
				search = shard == null ? title(id.substring(6)) : shard.name();
				name = search + " Shard";
				tier = shard == null ? "" : shard.rarity();
			} else if (id.startsWith("ESSENCE_")) {
				name = title(id.substring(8)) + " Essence";
			} else {
				String itemId = id.replace(':', '-');
				name = name(id, items);
				if (name == null) {
					name = name(itemId, items);
				}
				if (name == null) {
					continue;
				}
				tier = tier(id, items);
			}
			all.add(new Entry(id, name, search == null ? name : search, tier, buy, sell, 0, false, 0, 0, name + extra,
				order < 0 ? name.length() * 20 : order));
		}
		return List.copyOf(all);
	}

	// ------------------------------------------------------------------ names and icons

	private static String name(String id, Map<String, JsonObject> items) {
		SkyblockItems.Entry known = SkyblockItems.get(id);
		String name = known == null ? null : known.name();
		if (name == null || name.isBlank()) {
			JsonObject item = items.get(id);
			name = item != null && item.has("name") ? item.get("name").getAsString() : null;
		}
		if (name == null) {
			return null;
		}
		name = Text.strip(name).trim();
		if (id.startsWith("PET_SKIN_")) {
			// The item list has these as "OnyxBlack Cat".
			name = name.replaceAll("(?<=[a-z])(?=[A-Z])", " ") + (name.endsWith("Skin") ? "" : " Skin");
		}
		return name.isEmpty() || name.contains("%%") ? null : name;
	}

	private static String tier(String id, Map<String, JsonObject> items) {
		SkyblockItems.Entry known = SkyblockItems.get(id);
		if (known != null && known.rarity() != null && !known.rarity().isBlank()) {
			return known.rarity();
		}
		JsonObject item = items.get(id);
		return item != null && item.has("tier") ? item.get("tier").getAsString() : "";
	}

	/** "BLACK_CAT" to "Black Cat"; "of" and "the" stay small inside a name. */
	private static String title(String id) {
		StringBuilder out = new StringBuilder(id.length());
		for (String word : id.toLowerCase(Locale.ROOT).split("_")) {
			if (word.isEmpty()) {
				continue;
			}
			if (!out.isEmpty()) {
				out.append(' ');
				if (word.equals("of") || word.equals("the")) {
					out.append(word);
					continue;
				}
			}
			out.append(Character.toUpperCase(word.charAt(0))).append(word.substring(1));
		}
		return out.toString();
	}

	private static ItemStack makeIcon(Entry entry) {
		String id = entry.id;
		if (id.startsWith("PET-")) {
			String hash = ProfileViewerScreen.petHead(id.substring(4));
			return hash == null ? new ItemStack(Items.BONE) : ItemIds.skull(id, hash);
		}
		if (id.startsWith("ENCHANTMENT_")) {
			return new ItemStack(Items.ENCHANTED_BOOK);
		}
		SkyblockItems.Entry known = SkyblockItems.get(id);
		if (known != null) {
			ItemStack stack = ItemIds.catalogStack(known);
			if (!stack.isEmpty()) {
				return stack;
			}
		}
		if (id.startsWith("SHARD_")) {
			return new ItemStack(Items.PRISMARINE_SHARD);
		}
		return new ItemStack(id.startsWith("ESSENCE_") ? Items.NETHER_STAR : id.startsWith("RUNE-") ? Items.MAGMA_CREAM : Items.PAPER);
	}
}
