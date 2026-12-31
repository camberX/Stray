package dev.stray.client.value;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.stray.Stray;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

/**
 * Prices for {@link ItemValue}: SkyHelper's public list (lowest BINs with skins, pets by level,
 * parts, dyes, runes...), with Hypixel's live bazaar on top, and Hypixel's item list for stars and
 * gem slots. Loaded in the background, only while something asks for it.
 */
public final class ItemPrices {
	private static final String PRICES = "https://raw.githubusercontent.com/SkyHelperBot/Prices/main/pricesV2.json";
	private static final String BAZAAR = "https://api.hypixel.net/v2/skyblock/bazaar";
	private static final String ITEMS = "https://api.hypixel.net/v2/resources/skyblock/items";
	private static final long REFRESH_MS = 10 * 60_000L;
	private static final long RETRY_MS = 60_000L;
	/** The parts of an item's entry that are read; the rest is dropped to save memory. */
	private static final String[] ITEM_KEYS = {"name", "category", "upgrade_costs", "gemstone_slots", "prestige",
		"tier", "soulbound", "can_recombobulate", "obtainment", "origin", "rift_transferrable"}; // these are for the talisman guide
	private static final HttpClient HTTP = HttpClient.newBuilder()
		.followRedirects(HttpClient.Redirect.NORMAL)
		.connectTimeout(Duration.ofSeconds(8))
		.build();

	/** What one costs to buy right now, and what one gives when sold right now. */
	public record Quote(double buy, double sell) {
	}

	private static volatile Map<String, Quote> bazaar = Map.of();
	private static volatile ItemValue.Data data;
	private static volatile Map<String, JsonObject> items = Map.of();
	private static volatile boolean loading;
	private static volatile long nextLoad;

	private ItemPrices() {
	}

	/** The current prices, or null until they have loaded. Refreshes in the background when old. */
	public static ItemValue.Data get() {
		if (!loading && System.currentTimeMillis() >= nextLoad) {
			loading = true;
			CompletableFuture.runAsync(ItemPrices::load);
		}
		return data;
	}

	/** The bazaar by product id, as Hypixel gives it; empty until {@link #get} has loaded it. */
	public static Map<String, Quote> bazaar() {
		return bazaar;
	}

	private static void load() {
		boolean complete = false;
		try {
			CompletableFuture<JsonObject> list = fetch(PRICES);
			CompletableFuture<JsonObject> bazaarList = fetch(BAZAAR);
			CompletableFuture<JsonObject> itemList = items.isEmpty() ? fetch(ITEMS) : CompletableFuture.completedFuture(null);
			JsonObject prices = list.join();
			readItems(itemList.join());
			JsonObject live = bazaarList.join();
			if (prices != null) {
				Map<String, Double> next = new HashMap<>();
				for (Map.Entry<String, JsonElement> entry : prices.entrySet()) {
					double price = number(entry.getValue());
					if (price > 0) {
						next.put(entry.getKey().toUpperCase(Locale.ROOT), price);
					}
				}
				addBazaar(next, live);
				data = new ItemValue.Data(Map.copyOf(next), items);
				complete = !items.isEmpty() && live != null;
			}
		} catch (RuntimeException e) {
			Stray.LOGGER.warn("Container value: could not load prices", e);
		} finally {
			nextLoad = System.currentTimeMillis() + (complete ? REFRESH_MS : RETRY_MS);
			loading = false;
		}
	}

	private static void readItems(JsonObject root) {
		if (root == null || !root.has("items") || !root.get("items").isJsonArray()) {
			return;
		}
		JsonArray array = root.getAsJsonArray("items");
		Map<String, JsonObject> next = new HashMap<>(array.size() * 2);
		for (JsonElement element : array) {
			JsonObject item = element.getAsJsonObject();
			if (!item.has("id")) {
				continue;
			}
			JsonObject kept = new JsonObject();
			for (String key : ITEM_KEYS) {
				if (item.has(key)) {
					kept.add(key, item.get(key));
				}
			}
			next.put(item.get("id").getAsString(), kept);
		}
		items = Map.copyOf(next);
	}

	/** Live buy prices; one far above the sell price is an empty or manipulated market and is skipped. */
	private static void addBazaar(Map<String, Double> prices, JsonObject root) {
		if (root == null || !root.has("products") || !root.get("products").isJsonObject()) {
			return;
		}
		JsonObject products = root.getAsJsonObject("products");
		Map<String, Quote> quotes = new HashMap<>(products.size() * 2);
		for (String id : products.keySet()) {
			JsonElement status = products.getAsJsonObject(id).get("quick_status");
			if (status == null || !status.isJsonObject()) {
				continue;
			}
			double buy = number(status.getAsJsonObject().get("buyPrice"));
			double sell = number(status.getAsJsonObject().get("sellPrice"));
			String key = id.toUpperCase(Locale.ROOT);
			if (buy > 0 || sell > 0) {
				quotes.put(key, new Quote(buy, sell));
			}
			if (buy > 0 && (buy <= sell * 3 || !prices.containsKey(key))) {
				prices.put(key, buy);
			}
		}
		bazaar = Map.copyOf(quotes);
	}

	private static double number(JsonElement value) {
		return value != null && value.isJsonPrimitive() && value.getAsJsonPrimitive().isNumber() ? value.getAsDouble() : 0;
	}

	private static CompletableFuture<JsonObject> fetch(String url) {
		HttpRequest request = HttpRequest.newBuilder(URI.create(url))
			.timeout(Duration.ofSeconds(30))
			.header("User-Agent", "Stray/" + Stray.MOD_ID)
			.GET()
			.build();
		return HTTP.sendAsync(request, HttpResponse.BodyHandlers.ofString()).handle((response, error) -> {
			if (error != null || response.statusCode() != 200) {
				Stray.LOGGER.warn("Container value: no answer from {}", url);
				return null;
			}
			JsonElement body = JsonParser.parseString(response.body());
			return body.isJsonObject() ? body.getAsJsonObject() : null;
		});
	}
}
