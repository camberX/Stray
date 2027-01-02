package dev.stray.client.value;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.zip.GZIPInputStream;

/**
 * What items like this one sold for in the past week, from Coflnet's list of ended auctions. Every
 * sale is split into the same parts as the item (base, each enchant, stars, gems, skin...). Sales
 * with the same parts give their median. Without one, the closest sales are used, each corrected by
 * the price of the parts that differ, averaged with the sum of the item's own parts: on real sales
 * that came closer than either of the two alone.
 *
 * <p>Knows nothing about Minecraft, so it can be tested on its own. Only item ids are sent.
 */
final class PastSales {
	private static final String URL = "https://sky.coflnet.com/api/auctions/tag/%s/sold?page=0&pageSize=1000";
	private static final long FRESH_MS = 30 * 60_000L;
	private static final long RETRY_MS = 60_000L;
	private static final long SPACING_MS = 1_000L;
	private static final int TAGS_MAX = 40;

	/** Parts worth less than this share of the item don't make it a different one. */
	private static final double SAME = 0.02;
	/** Sales further away than this share of the item's value say nothing about it. */
	private static final double SIMILAR = 0.15;
	private static final String ENCHANT = "Enchant: ";
	private static final int SAME_MAX = 15;
	private static final int SIMILAR_MAX = 7;

	private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8)).build();
	private static final Map<String, Sales> CACHE = new ConcurrentHashMap<>();
	private static volatile boolean inFlight;
	private static volatile long nextAt;

	/** An item as its priced parts. {@code kind} and {@code unpriced} have to be equal for two items to be comparable. */
	record Item(String kind, Map<String, Double> parts, Set<String> unpriced, Map<String, Integer> enchants, double total, double bid) {
	}

	/** {@code price} is for one item; {@code end} is when it sold, in epoch milliseconds (0 if unknown). */
	record Sale(Item item, double price, String name, long end, boolean bin, int count) {
	}

	/** The sales of one item id, newest first, and the prices their parts were worked out with. */
	record Sales(List<Sale> list, ItemValue.Data prices, boolean failed, long at) {
	}

	/** For items whose sales aren't looked up. */
	static final Sales NONE = new Sales(List.of(), null, true, 0L);

	/** {@code exact}: the sales had the same parts; otherwise they were similar and corrected. */
	record Estimate(double value, int sales, boolean exact) {
	}

	private PastSales() {
	}

	// ------------------------------------------------------------------ loading

	/** The id Coflnet files the item under, or null for kinds with too many variants to compare. */
	static String tag(JsonObject extra) {
		String id = text(extra, "id");
		if (extra.has("petInfo")) {
			try {
				String type = text(JsonParser.parseString(text(extra, "petInfo")).getAsJsonObject(), "type");
				return type.matches("\\w+") ? "PET_" + type : null;
			} catch (RuntimeException broken) {
				return null;
			}
		}
		if ("RUNE".equals(id)) {
			JsonElement runes = extra.get("runes");
			return runes != null && runes.isJsonObject() && runes.getAsJsonObject().size() == 1
				? "RUNE_" + runes.getAsJsonObject().keySet().iterator().next() : null;
		}
		return switch (id) {
			case "", "ENCHANTED_BOOK", "POTION", "UNIQUE_RUNE", "ATTRIBUTE_SHARD", "PET" -> null;
			default -> id.matches("\\w+") ? id : null;
		};
	}

	/** The past week's sales, or null while they load. Old ones are kept until the new ones are there. */
	static Sales get(String tag, ItemValue.Data prices) {
		Sales sales = CACHE.get(tag);
		long now = System.currentTimeMillis();
		if (sales == null || now - sales.at > (sales.failed ? RETRY_MS : FRESH_MS)) {
			load(tag, prices, sales, now);
		}
		return sales;
	}

	private static synchronized void load(String tag, ItemValue.Data prices, Sales old, long now) {
		if (inFlight || now < nextAt) {
			return;
		}
		inFlight = true;
		HttpRequest request = HttpRequest.newBuilder(URI.create(String.format(URL, tag)))
			.timeout(Duration.ofSeconds(15))
			.header("User-Agent", "Stray")
			.header("Accept-Encoding", "gzip")
			.GET()
			.build();
		HTTP.sendAsync(request, HttpResponse.BodyHandlers.ofInputStream()).whenCompleteAsync((response, error) -> {
			long done = System.currentTimeMillis();
			List<Sale> list = null;
			long wait = SPACING_MS;
			if (error == null) {
				try (InputStream body = response.body()) {
					if (response.statusCode() == 200) {
						list = read(body, "gzip".equals(response.headers().firstValue("Content-Encoding").orElse("")), prices);
					} else if (response.statusCode() == 429) {
						wait = RETRY_MS;
					}
				} catch (IOException | RuntimeException broken) {
					list = null;
				}
			}
			if (CACHE.size() >= TAGS_MAX && !CACHE.containsKey(tag)) {
				CACHE.entrySet().stream().min(Comparator.comparingLong(entry -> entry.getValue().at)).ifPresent(entry -> CACHE.remove(entry.getKey()));
			}
			if (list != null) {
				CACHE.put(tag, new Sales(list, prices, false, done));
			} else {
				CACHE.put(tag, new Sales(old == null ? List.of() : old.list, old == null ? prices : old.prices, true, done));
			}
			nextAt = done + wait;
			inFlight = false;
		});
	}

	private static List<Sale> read(InputStream body, boolean gzip, ItemValue.Data prices) throws IOException {
		try (Reader reader = new InputStreamReader(gzip ? new GZIPInputStream(body) : body, StandardCharsets.UTF_8)) {
			return read(JsonParser.parseReader(reader).getAsJsonArray(), prices);
		}
	}

	static List<Sale> read(JsonArray auctions, ItemValue.Data prices) {
		List<Sale> out = new ArrayList<>(auctions.size());
		for (JsonElement element : auctions) {
			try {
				JsonObject auction = element.getAsJsonObject();
				int count = Math.max(1, auction.get("count").getAsInt());
				double price = auction.get("highestBidAmount").getAsDouble() / count;
				Item item = price > 0 ? item(extra(auction, prices), prices) : null;
				if (item != null) {
					out.add(new Sale(item, price, text(auction, "itemName"), time(text(auction, "end")), "true".equals(text(auction, "bin")), count));
				}
			} catch (RuntimeException broken) {
				// One odd auction doesn't spoil the rest.
			}
		}
		return List.copyOf(out);
	}

	/** Coflnet's times are UTC without saying so. */
	private static long time(String value) {
		try {
			return LocalDateTime.parse(value.replaceAll("Z$", "")).toInstant(ZoneOffset.UTC).toEpochMilli();
		} catch (DateTimeParseException none) {
			return 0L;
		}
	}

	/** Coflnet's flattened item data, put back the way the game stores it. */
	private static JsonObject extra(JsonObject auction, ItemValue.Data prices) {
		String tag = text(auction, "tag");
		JsonObject flat = auction.has("flattenedNbt") && auction.get("flattenedNbt").isJsonObject() ? auction.getAsJsonObject("flattenedNbt") : new JsonObject();
		JsonObject extra = new JsonObject();
		if (tag.startsWith("PET_") && flat.has("type") && flat.has("exp")) {
			extra.addProperty("id", "PET");
			extra.addProperty("petInfo", flat.toString());
			return extra;
		}
		extra.addProperty("id", tag.startsWith("RUNE_") ? "RUNE" : tag);
		JsonObject gems = new JsonObject();
		JsonObject runes = new JsonObject();
		for (String key : flat.keySet()) {
			String value = text(flat, key);
			int dot = key.indexOf('.');
			if (key.startsWith("RUNE_")) {
				runes.addProperty(key.substring(5), value);
			} else if (dot > 0) {
				if (key.endsWith(".part")) {
					JsonObject part = new JsonObject();
					part.addProperty("part", value);
					extra.add(key.substring(0, dot), part);
				}
			} else if (key.matches("[A-Z]+_\\d+(_gem)?")) {
				gems.addProperty(key, value);
			} else if (key.equals("unlocked_slots")) {
				gems.add(key, list(value));
			} else if (key.equals("ability_scroll") || key.equals("boosters")) {
				extra.add(key, list(value));
			} else {
				extra.addProperty(key.equals("hpc") ? "hot_potato_count" : key, value);
			}
		}
		if (!gems.isEmpty()) {
			extra.add("gems", gems);
		}
		if (!runes.isEmpty()) {
			extra.add("runes", runes);
		}
		if (auction.has("enchantments") && auction.get("enchantments").isJsonArray()) {
			JsonObject enchants = new JsonObject();
			for (JsonElement element : auction.getAsJsonArray("enchantments")) {
				enchants.add(text(element.getAsJsonObject(), "type"), element.getAsJsonObject().get("level"));
			}
			extra.add("enchantments", enchants);
		}
		// The reforge is only in the name.
		String reforge = ItemValue.reforgeIn(text(auction, "itemName"), text(prices.items().getOrDefault(tag, new JsonObject()), "name"));
		if (!reforge.isEmpty()) {
			extra.addProperty("modifier", reforge);
		}
		return extra;
	}

	private static JsonArray list(String value) {
		JsonArray out = new JsonArray();
		for (String part : value.split("[ ,]+")) {
			if (!part.isEmpty()) {
				out.add(part);
			}
		}
		return out;
	}

	// ------------------------------------------------------------------ comparing

	/** The item split into priced parts, or null if it can't be. */
	static Item item(JsonObject extra, ItemValue.Data prices) {
		ItemValue.Result result = ItemValue.detailed(prices, extra);
		if (result == null) {
			return null;
		}
		Map<String, Double> parts = new HashMap<>();
		Set<String> unpriced = new HashSet<>();
		for (ItemValue.Part part : result.parts()) {
			String name = part.name();
			// The level and the skin are in the price already.
			if (name.startsWith("Base item") || name.matches("Lvl \\d+ pet.*")) {
				name = "base";
			}
			if (part.known()) {
				parts.merge(name, part.price(), Double::sum);
			} else {
				unpriced.add(name);
			}
		}
		Map<String, Integer> enchants = new HashMap<>();
		if (extra.has("enchantments") && extra.get("enchantments").isJsonObject()) {
			for (Map.Entry<String, JsonElement> enchant : extra.getAsJsonObject("enchantments").entrySet()) {
				enchants.put(ENCHANT + enchant.getKey().toUpperCase(Locale.ROOT), (int) number(enchant.getValue().getAsString()));
			}
		}
		return new Item(kind(extra), parts, unpriced, enchants, result.total(), number(text(extra, "winning_bid")));
	}

	/** What makes two items of one id different things, whatever their upgrades. */
	private static String kind(JsonObject extra) {
		StringBuilder kind = new StringBuilder();
		if (extra.has("petInfo")) {
			return kind.append(text(JsonParser.parseString(text(extra, "petInfo")).getAsJsonObject(), "tier")).toString();
		}
		for (String key : new String[]{"party_hat_color", "party_hat_emoji", "new_years_cake", "is_shiny", "skin", "dye_item"}) {
			kind.append(text(extra, key).toUpperCase(Locale.ROOT)).append('|');
		}
		if ("RUNE".equals(text(extra, "id"))) {
			kind.append(extra.get("runes").getAsJsonObject().entrySet().iterator().next().getValue().getAsString());
		}
		kind.append(extra.has("edition")).append('|');
		// A colour without a dye is an old, rarer version of the armor.
		return kind.append(extra.has("dye_item") ? "" : text(extra, "color")).toString();
	}

	/** How far apart the two are (share of the item's value) and the sale's price corrected for it; null if not comparable. */
	static double[] compare(Item item, Sale sale) {
		Item other = sale.item;
		if (!other.kind.equals(item.kind) || !other.unpriced.equals(item.unpriced)
			|| Math.abs(other.bid - item.bid) > 0.15 * Math.max(other.bid, item.bid)) {
			return null;
		}
		double gap = 0;
		double change = 0;
		for (Map.Entry<String, Double> part : item.parts.entrySet()) {
			double more = part.getValue() - other.parts.getOrDefault(part.getKey(), 0.0);
			gap += Math.abs(more);
			change += more;
		}
		for (Map.Entry<String, Double> part : other.parts.entrySet()) {
			if (!item.parts.containsKey(part.getKey())) {
				gap += Math.abs(part.getValue());
				change -= part.getValue();
			}
		}
		return new double[]{gap / Math.max(item.total, 1), sale.price + change};
	}

	/** What the sold one had that the item doesn't ("+") and the other way round ("-"), dearest first. */
	static List<String> differences(Item item, Item sold) {
		Map<String, Double> out = new HashMap<>();
		Set<String> names = new HashSet<>(item.parts.keySet());
		names.addAll(sold.parts.keySet());
		names.addAll(item.unpriced);
		names.addAll(sold.unpriced);
		names.remove("base");
		for (String name : names) {
			double yours = item.parts.getOrDefault(name, 0.0);
			double theirs = sold.parts.getOrDefault(name, 0.0);
			if (name.startsWith(ENCHANT)) {
				int have = item.enchants.getOrDefault(name, 0);
				int had = sold.enchants.getOrDefault(name, 0);
				if (had != have) {
					int shown = had > 0 ? had : have;
					out.put((had > have ? "+" : "-") + enchantName(name) + " " + shown + (had > 0 && have > 0 ? " (yours " + have + ")" : ""), Math.abs(theirs - yours));
				}
				continue;
			}
			boolean have = item.parts.containsKey(name) || item.unpriced.contains(name);
			boolean had = sold.parts.containsKey(name) || sold.unpriced.contains(name);
			if (have != had) {
				out.put((had ? "+" : "-") + name, Math.abs(theirs - yours));
			}
		}
		return out.entrySet().stream().sorted(Map.Entry.<String, Double>comparingByValue().reversed().thenComparing(Map.Entry.comparingByKey())).map(Map.Entry::getKey).toList();
	}

	/** "Enchant: ULTIMATE_SOUL_EATER" as "Soul Eater"; Ultimate Wise and Ultimate Jerry keep theirs, as in the game. */
	private static String enchantName(String part) {
		String id = part.substring(ENCHANT.length());
		if (id.startsWith("ULTIMATE_") && !id.equals("ULTIMATE_WISE") && !id.equals("ULTIMATE_JERRY")) {
			id = id.substring(9);
		}
		StringBuilder out = new StringBuilder();
		for (String word : id.toLowerCase(Locale.ROOT).split("_")) {
			if (!word.isEmpty()) {
				out.append(out.isEmpty() ? "" : " ").append(Character.toUpperCase(word.charAt(0))).append(word.substring(1));
			}
		}
		return out.toString();
	}

	/** Close enough to the item to say what it sells for. */
	static boolean like(Item item, Sale sale) {
		double[] match = compare(item, sale);
		return match != null && match[0] <= SIMILAR && match[1] > 0;
	}

	/** What the item would sell for going by these sales, or null when none of them is close enough. */
	static Estimate estimate(Item item, List<Sale> sales) {
		record Near(double gap, double price) {
		}
		List<Near> near = new ArrayList<>();
		for (Sale sale : sales) {
			double[] match = compare(item, sale);
			if (match != null && match[0] <= SIMILAR && match[1] > 0) {
				near.add(new Near(match[0], match[1]));
			}
		}
		if (near.isEmpty()) {
			return null;
		}
		double[] same = near.stream().filter(one -> one.gap <= SAME).limit(SAME_MAX).mapToDouble(Near::price).toArray();
		if (same.length > 0) {
			return new Estimate(median(same), same.length, true);
		}
		double[] similar = near.stream().sorted(Comparator.comparingDouble(Near::gap)).limit(SIMILAR_MAX).mapToDouble(Near::price).toArray();
		double value = median(similar);
		return new Estimate(item.unpriced.isEmpty() ? (value + item.total) / 2 : value, similar.length, false);
	}

	static double median(double[] values) {
		Arrays.sort(values);
		int half = values.length / 2;
		return values.length % 2 == 1 ? values[half] : (values[half - 1] + values[half]) / 2;
	}

	private static double number(String value) {
		try {
			return value.isEmpty() ? 0 : Double.parseDouble(value);
		} catch (NumberFormatException none) {
			return 0;
		}
	}

	private static String text(JsonObject object, String key) {
		JsonElement value = object.get(key);
		return value != null && value.isJsonPrimitive() ? value.getAsString() : "";
	}
}
