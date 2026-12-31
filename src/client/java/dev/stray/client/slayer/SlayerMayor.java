package dev.stray.client.slayer;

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
import java.util.concurrent.CompletableFuture;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The slayer XP bonus of the current mayor or minister, from Hypixel's public election data. Goes
 * by the perks that are really active: Aatrox can be elected without the slayer XP one.
 */
public final class SlayerMayor {
	/** The mayor's name ("" until loaded), the XP multiplier, who gives it ("" without a bonus), and how many times the usual auction tax is due. */
	public record Info(String mayor, double multiplier, String from, double taxes) {
	}

	private static final String URL = "https://api.hypixel.net/v2/resources/skyblock/election";
	private static final long REFRESH_MS = 15 * 60_000L;
	private static final long RETRY_MS = 60_000L;
	private static final double DEFAULT_BONUS = 25d;
	private static final Pattern PERCENT = Pattern.compile("([\\d.]+)%");
	private static final Info UNKNOWN = new Info("", 1d, "", 1d);

	private static volatile Info info = UNKNOWN;
	private static volatile long nextLoad;
	private static volatile boolean loading;

	private SlayerMayor() {
	}

	/** The current bonus; refreshes in the background when old. */
	public static Info get() {
		if (!loading && System.currentTimeMillis() >= nextLoad) {
			loading = true;
			CompletableFuture.runAsync(SlayerMayor::load);
		}
		return info;
	}

	private static volatile boolean paulScore;

	/** Paul's EZPZ: 10 more dungeon score. */
	public static boolean paulScore() {
		get();
		return paulScore;
	}

	private static volatile boolean paulBlessings;

	/** Paul's Benediction: dungeon blessings are 25% stronger. */
	public static boolean paulBlessings() {
		get();
		return paulBlessings;
	}

	/** A new mayor took office: ask again shortly, the election data can lag behind the chat line. */
	public static void onElected() {
		nextLoad = Math.min(nextLoad, System.currentTimeMillis() + RETRY_MS);
	}

	private static void load() {
		long next = RETRY_MS;
		try (HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8)).build()) {
			HttpRequest request = HttpRequest.newBuilder(URI.create(URL)).timeout(Duration.ofSeconds(12)).GET().build();
			HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
			if (response.statusCode() == 200) {
				info = parse(JsonParser.parseString(response.body()).getAsJsonObject());
				next = REFRESH_MS;
			}
		} catch (Exception e) {
			Stray.LOGGER.warn("Mayor data could not be loaded", e);
		} finally {
			nextLoad = System.currentTimeMillis() + next;
			loading = false;
		}
	}

	static Info parse(JsonObject root) {
		JsonObject mayor = Json.object(root, "mayor");
		if (mayor == null) {
			return UNKNOWN;
		}
		String name = name(mayor);
		paulScore = Json.array(mayor, "perks") != null && Json.array(mayor, "perks").toString().contains("EZPZ")
			|| mayor.has("minister") && mayor.get("minister").toString().contains("EZPZ");
		JsonArray perks = Json.array(mayor, "perks");
		paulBlessings = perks != null && perks.toString().contains("Benediction")
			|| mayor.has("minister") && mayor.get("minister").toString().contains("Benediction");
		double taxes = perks != null && perks.toString().toUpperCase(java.util.Locale.ROOT).contains("QUAD TAXES") ? 4d : 1d;
		if (perks != null) {
			for (JsonElement perk : perks) {
				double bonus = perk.isJsonObject() ? bonus(perk.getAsJsonObject()) : 0d;
				if (bonus > 0d) {
					return new Info(name, 1d + bonus / 100d, name, taxes);
				}
			}
		}
		JsonObject minister = Json.object(mayor, "minister");
		double bonus = bonus(Json.object(minister, "perk"));
		return bonus > 0d ? new Info(name, 1d + bonus / 100d, name(minister), taxes) : new Info(name, 1d, "", taxes);
	}

	private static String name(JsonObject person) {
		return person != null && person.has("name") ? person.get("name").getAsString() : "";
	}

	/** The slayer XP bonus of a perk in percent, 0 for any other perk. */
	private static double bonus(JsonObject perk) {
		if (perk == null || !perk.has("name")) {
			return 0d;
		}
		String text = perk.has("description") ? perk.get("description").getAsString().replaceAll("§.", "") : "";
		if (!perk.get("name").getAsString().contains("Slayer XP") && !text.contains("Slayer XP")) {
			return 0d;
		}
		Matcher m = PERCENT.matcher(text);
		return m.find() ? Double.parseDouble(m.group(1)) : DEFAULT_BONUS;
	}
}
