package dev.stray.client.profile;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.stray.Stray;
import dev.stray.client.util.Json;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Attribute shards for the profile viewer's Shards tab: every attribute, how many of its shards the
 * player has consumed (and has unused in their hunting box), how many level 10 takes, and what the
 * rest costs on the Bazaar right now. The shard list and the shards per level are the NEU repo's
 * {@code constants/attribute_shards.json}; prices are Hypixel's Bazaar, with the instant-buy cost
 * walking the sell offers so a thin market shows its real price.
 */
public final class AttributeShards {
	private static final String[] TABLE_URLS = {
		"https://cdn.jsdelivr.net/gh/NotEnoughUpdates/NotEnoughUpdates-REPO@master/constants/attribute_shards.json",
		"https://raw.githubusercontent.com/NotEnoughUpdates/NotEnoughUpdates-REPO/master/constants/attribute_shards.json"
	};
	private static final String BAZAAR = "https://api.hypixel.net/v2/skyblock/bazaar";
	private static final long REFRESH_MS = 10 * 60_000L;
	private static final long RETRY_MS = 60_000L;
	private static final HttpClient HTTP = HttpClient.newBuilder()
		.followRedirects(HttpClient.Redirect.NORMAL)
		.connectTimeout(Duration.ofSeconds(8))
		.build();

	/** One attribute: its shard's Bazaar id and name, the attribute, rarity and shards for level 10. */
	public record Shard(String bazaarId, String name, String attribute, String rarity, int need, String key) {
	}

	/** One attribute for one player: shards consumed and unused, still needed, and what those cost. */
	public record Row(Shard shard, int used, int owned, int left, double instant, double order) {
		public boolean maxed() {
			return left <= 0;
		}

		public boolean priced() {
			return !Double.isNaN(instant);
		}
	}

	private record Book(double[] prices, int[] amounts, double topOrder) {
	}

	private record Owned(Map<String, Integer> used, Map<String, Integer> box) {
	}

	private static volatile List<Shard> table = List.of();
	private static volatile Map<String, Book> books = Map.of();
	private static volatile boolean loading;
	private static volatile long nextLoad;
	private static final Map<String, Owned> PROFILES = new ConcurrentHashMap<>();

	private AttributeShards() {
	}

	/** Reads the profile's consumed attributes and hunting box (with the rest of the profile). */
	public static void parse(String profileId, JsonObject member) {
		if (profileId == null || profileId.isBlank() || member == null) {
			return;
		}
		Map<String, Integer> used = new HashMap<>();
		JsonObject attributes = Json.object(member, "attributes");
		JsonObject stacks = attributes == null ? null : Json.object(attributes, "stacks");
		if (stacks != null) {
			for (Map.Entry<String, JsonElement> entry : stacks.entrySet()) {
				if (entry.getValue().isJsonPrimitive()) {
					used.put(entry.getKey().toLowerCase(Locale.ROOT), entry.getValue().getAsInt());
				}
			}
		}
		Map<String, Integer> box = new HashMap<>();
		JsonObject shards = Json.object(member, "shards");
		JsonArray owned = shards == null ? null : Json.array(shards, "owned");
		if (owned != null) {
			for (JsonElement element : owned) {
				if (!element.isJsonObject()) {
					continue;
				}
				JsonObject shard = element.getAsJsonObject();
				String type = Json.string(shard, "type");
				if (!type.isBlank()) {
					box.merge("SHARD_" + type.toUpperCase(Locale.ROOT), (int) Json.num(shard, "amount_owned"), Integer::sum);
				}
			}
		}
		PROFILES.put(profileId, new Owned(used, box));
	}

	/** True once the profile was read and had attribute data. */
	public static boolean has(String profileId) {
		Owned owned = PROFILES.get(profileId);
		return owned != null && (!owned.used.isEmpty() || !owned.box.isEmpty());
	}

	/** How many of a shard the player has consumed; 0 while the shard list loads. */
	public static int used(String profileId, String bazaarId) {
		Owned owned = PROFILES.get(profileId);
		if (owned == null) {
			return 0;
		}
		for (Shard shard : shards()) {
			if (shard.bazaarId.equals(bazaarId)) {
				return owned.used.getOrDefault(shard.key, 0);
			}
		}
		return 0;
	}

	/** Starts loading the shard list and prices (the profile viewer calls it when it opens). */
	public static void prefetch() {
		ensureLoaded();
	}

	/** Every attribute shard; empty until the list has loaded. */
	public static List<Shard> shards() {
		ensureLoaded();
		return table;
	}

	private record Cached(String profileId, Owned owned, List<Shard> table, Map<String, Book> books, List<Row> rows) {
	}

	private static volatile Cached cached;

	/**
	 * The profile's attributes, cheapest to finish first (maxed last), or null while the lists load.
	 * The same list comes back until the profile or the prices change, so callers can keep work on it.
	 */
	public static List<Row> rows(String profileId) {
		ensureLoaded();
		List<Shard> shards = table;
		Map<String, Book> prices = books;
		if (shards.isEmpty() || prices.isEmpty()) {
			return null;
		}
		Owned owned = PROFILES.getOrDefault(profileId, new Owned(Map.of(), Map.of()));
		Cached last = cached;
		if (last != null && last.profileId.equals(profileId) && last.owned == owned && last.table == shards && last.books == prices) {
			return last.rows;
		}
		List<Row> rows = new ArrayList<>(shards.size());
		for (Shard shard : shards) {
			int used = owned.used.getOrDefault(shard.key, 0);
			int box = owned.box.getOrDefault(shard.bazaarId, 0);
			int left = Math.max(0, shard.need - used - box);
			Book book = prices.get(shard.bazaarId);
			double instant = book == null ? Double.NaN : instantCost(book, left);
			double order = book == null || book.topOrder <= 0 ? Double.NaN : book.topOrder * left;
			rows.add(new Row(shard, used, box, left, instant, order));
		}
		rows.sort(Comparator.comparing(Row::maxed)
			.thenComparing(row -> !row.priced())
			.thenComparingDouble(row -> row.priced() ? row.instant : 0));
		List<Row> result = List.copyOf(rows);
		cached = new Cached(profileId, owned, shards, prices, result);
		return result;
	}

	/** Buys {@code amount} from the cheapest sell offers up; NaN when there aren't enough listed. */
	private static double instantCost(Book book, int amount) {
		double total = 0;
		int left = amount;
		for (int i = 0; i < book.prices.length && left > 0; i++) {
			int take = Math.min(left, book.amounts[i]);
			total += take * book.prices[i];
			left -= take;
		}
		return left > 0 ? Double.NaN : total;
	}

	// ------------------------------------------------------------------ loading

	private static void ensureLoaded() {
		if (!loading && System.currentTimeMillis() >= nextLoad) {
			loading = true;
			CompletableFuture.runAsync(AttributeShards::load);
		}
	}

	private static void load() {
		boolean complete = false;
		try {
			// The Bazaar and the shard list at the same time; the list only once.
			CompletableFuture<JsonObject> bazaarCall = CompletableFuture.supplyAsync(() -> fetch(BAZAAR));
			if (table.isEmpty()) {
				for (String url : TABLE_URLS) {
					JsonObject root = fetch(url);
					List<Shard> parsedTable = root == null ? List.of() : readTable(root);
					if (!parsedTable.isEmpty()) {
						table = parsedTable;
						break;
					}
				}
			}
			JsonObject bazaar = bazaarCall.join();
			Map<String, Book> parsed = bazaar == null ? Map.of() : readBazaar(bazaar);
			if (!parsed.isEmpty()) {
				books = parsed;
			}
			complete = !table.isEmpty() && !parsed.isEmpty();
		} catch (RuntimeException e) {
			Stray.LOGGER.warn("Profile viewer: could not load attribute shards", e);
		} finally {
			nextLoad = System.currentTimeMillis() + (complete ? REFRESH_MS : RETRY_MS);
			loading = false;
		}
	}

	private static List<Shard> readTable(JsonObject root) {
		JsonObject levelling = Json.object(root, "attribute_levelling");
		JsonArray attributes = Json.array(root, "attributes");
		if (levelling == null || attributes == null) {
			return List.of();
		}
		Map<String, Integer> need = new HashMap<>();
		for (Map.Entry<String, JsonElement> entry : levelling.entrySet()) {
			int total = 0;
			if (entry.getValue().isJsonArray()) {
				for (JsonElement step : entry.getValue().getAsJsonArray()) {
					total += step.getAsInt();
				}
			}
			need.put(entry.getKey().toUpperCase(Locale.ROOT), total);
		}
		java.util.Set<String> skip = new java.util.HashSet<>();
		JsonArray unconsumable = Json.array(root, "unconsumable_attributes");
		if (unconsumable != null) {
			for (JsonElement element : unconsumable) {
				skip.add(element.getAsString());
			}
		}
		List<Shard> out = new ArrayList<>();
		for (JsonElement element : attributes) {
			if (!element.isJsonObject()) {
				continue;
			}
			JsonObject a = element.getAsJsonObject();
			String id = Json.string(a, "bazaarName");
			String rarity = Json.string(a, "rarity").toUpperCase(Locale.ROOT);
			String internal = Json.string(a, "internalName");
			if (id.isBlank() || skip.contains(id) || !need.containsKey(rarity) || internal.isBlank()) {
				continue;
			}
			String key = internal.replace("ATTRIBUTE_SHARD_", "");
			int semi = key.indexOf(';');
			if (semi >= 0) {
				key = key.substring(0, semi);
			}
			out.add(new Shard(id, Json.string(a, "displayName"), Json.string(a, "abilityName"), rarity, need.get(rarity), key.toLowerCase(Locale.ROOT)));
		}
		return List.copyOf(out);
	}

	private static Map<String, Book> readBazaar(JsonObject root) {
		JsonObject products = Json.object(root, "products");
		if (products == null) {
			return Map.of();
		}
		Map<String, Book> out = new HashMap<>();
		for (Map.Entry<String, JsonElement> entry : products.entrySet()) {
			if (!entry.getKey().startsWith("SHARD_") || !entry.getValue().isJsonObject()) {
				continue;
			}
			JsonObject product = entry.getValue().getAsJsonObject();
			// buy_summary: the sell offers an instant buy takes, cheapest first.
			JsonArray offers = Json.array(product, "buy_summary");
			int n = offers == null ? 0 : offers.size();
			double[] prices = new double[n];
			int[] amounts = new int[n];
			for (int i = 0; i < n; i++) {
				JsonObject offer = offers.get(i).getAsJsonObject();
				prices[i] = Json.num(offer, "pricePerUnit");
				amounts[i] = (int) Json.num(offer, "amount");
			}
			JsonObject quick = Json.object(product, "quick_status");
			double topOrder = quick == null ? 0 : Json.num(quick, "sellPrice");
			out.put(entry.getKey(), new Book(prices, amounts, topOrder));
		}
		return Map.copyOf(out);
	}

	private static JsonObject fetch(String url) {
		try {
			HttpRequest request = HttpRequest.newBuilder(URI.create(url))
				.timeout(Duration.ofSeconds(20))
				.header("User-Agent", "Stray")
				.GET()
				.build();
			HttpResponse<String> response = HTTP.send(request, HttpResponse.BodyHandlers.ofString());
			if (response.statusCode() != 200) {
				return null;
			}
			JsonElement root = JsonParser.parseString(response.body());
			return root.isJsonObject() ? root.getAsJsonObject() : null;
		} catch (Exception e) {
			if (e instanceof InterruptedException) {
				Thread.currentThread().interrupt();
			}
			return null;
		}
	}
}
