package dev.stray.client.value;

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
import java.util.Map;
import java.util.concurrent.CompletableFuture;

/** The cheapest BIN per item id on the auction house right now. Loaded in the background, only while something asks for it. */
public final class LowestBins {
	private static final String URL = "https://lb.tricked.pro/lowestbins";
	private static final long REFRESH_MS = 5 * 60_000L;
	private static final long RETRY_MS = 60_000L;

	private static volatile Map<String, Double> prices;
	private static volatile boolean failed;
	private static volatile boolean loading;
	private static volatile long nextLoad;

	private LowestBins() {
	}

	/** Prices by item id, or null until they have loaded. */
	public static Map<String, Double> get() {
		if (!loading && System.currentTimeMillis() >= nextLoad) {
			loading = true;
			CompletableFuture.runAsync(LowestBins::load);
		}
		return prices;
	}

	/** True when the last try gave nothing. */
	public static boolean failed() {
		return failed;
	}

	private static void load() {
		long next = RETRY_MS;
		boolean ok = false;
		try (HttpClient http = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NORMAL).connectTimeout(Duration.ofSeconds(8)).build()) {
			HttpRequest request = HttpRequest.newBuilder(URI.create(URL)).timeout(Duration.ofSeconds(20)).header("User-Agent", "Stray").GET().build();
			HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
			if (response.statusCode() == 200) {
				JsonObject root = JsonParser.parseString(response.body()).getAsJsonObject();
				Map<String, Double> read = new HashMap<>(root.size() * 2);
				for (Map.Entry<String, JsonElement> entry : root.entrySet()) {
					if (entry.getValue().isJsonPrimitive() && entry.getValue().getAsJsonPrimitive().isNumber() && entry.getValue().getAsDouble() > 0) {
						read.put(entry.getKey(), entry.getValue().getAsDouble());
					}
				}
				if (!read.isEmpty()) {
					prices = Map.copyOf(read);
					next = REFRESH_MS;
					ok = true;
				}
			}
		} catch (Exception e) {
			Stray.LOGGER.warn("Lowest BINs could not be loaded", e);
		} finally {
			failed = !ok;
			nextLoad = System.currentTimeMillis() + next;
			loading = false;
		}
	}
}
