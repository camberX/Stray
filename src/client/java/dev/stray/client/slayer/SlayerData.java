package dev.stray.client.slayer;

import dev.stray.client.util.Text;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.stray.Stray;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.function.Function;

/**
 * Static slayer data: mobs and XP per area, mini-bosses, wisdom items, spawn costs (from the
 * SkyHanni-REPO, MIT, bundled), the items each boss drops, and the RNG meter scores (from the
 * NEU repo, downloaded once and cached).
 */
public final class SlayerData {
	public record Mob(String name, int level, long maxHealth, double xp) {
	}

	private static boolean loaded;
	/** By slayer (the {@link SlayerType}'s name), then by area or tier. */
	private static final Map<String, Map<String, List<Mob>>> NORMAL = new HashMap<>();
	private static final Map<String, Map<String, List<Mob>>> MINI = new HashMap<>();
	private static final Map<String, Map<String, Integer>> WEAPONS = new HashMap<>();
	private static final Map<String, Map<String, Long>> SPAWN_COSTS = new HashMap<>();
	private static final Map<String, List<String>> DROPS = new HashMap<>();
	private static final List<Double> CHAMPION = new ArrayList<>();
	private static double habanero = 2.5;
	private static double arbitrary = 1.0;

	/** RNG meter: slayer name -> item id -> score needed. */
	private static volatile Map<String, Map<String, Long>> rngScores = Map.of();
	private static boolean rngRequested;

	/** Tiers and levels as Hypixel writes them, from 1. */
	static final List<String> ROMAN = List.of("I", "II", "III", "IV", "V", "VI", "VII");

	private SlayerData() {
	}

	public static synchronized void load() {
		if (loaded) {
			return;
		}
		loaded = true;
		try {
			JsonObject slayer = read("/assets/stray/slayer/Slayer.json");
			NORMAL.putAll(map(slayer.get("normal_mobs"), areas -> map(areas, mobs -> list(mobs, SlayerData::mob))));
			MINI.putAll(map(slayer.get("mini_bosses"), tiers -> map(tiers, mobs -> list(mobs, SlayerData::mob))));
			WEAPONS.putAll(map(slayer.get("weapons"), items -> upper(map(items, JsonElement::getAsInt))));
			SPAWN_COSTS.putAll(map(slayer.get("spawn_costs"), tiers -> map(tiers, JsonElement::getAsLong)));
			CHAMPION.addAll(list(slayer.get("champion"), JsonElement::getAsDouble));
			habanero = slayer.get("habanero_wisdom_per_level").getAsDouble();
			arbitrary = slayer.get("arbitrary_multiplier").getAsDouble();
			JsonObject items = read("/assets/stray/slayer/SlayerProfitTrackerItems.json");
			DROPS.putAll(map(items.get("slayers"), ids -> list(ids, id -> id.getAsString().toUpperCase(Locale.ROOT))));
		} catch (Exception e) {
			Stray.LOGGER.warn("Slayer data could not be read", e);
		}
	}

	private static JsonObject read(String path) throws IOException {
		try (InputStream in = SlayerData.class.getResourceAsStream(path)) {
			return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
		}
	}

	private static Mob mob(JsonElement element) {
		JsonObject m = element.getAsJsonObject();
		return new Mob(Text.strip(m.get("name").getAsString()), m.get("level").getAsInt(), m.get("max_health").getAsLong(), m.get("xp").getAsDouble());
	}

	private static <V> Map<String, V> map(JsonElement object, Function<JsonElement, V> value) {
		Map<String, V> out = new HashMap<>();
		for (Map.Entry<String, JsonElement> e : object.getAsJsonObject().entrySet()) {
			out.put(e.getKey(), value.apply(e.getValue()));
		}
		return out;
	}

	private static <V> List<V> list(JsonElement array, Function<JsonElement, V> value) {
		List<V> out = new ArrayList<>();
		for (JsonElement e : array.getAsJsonArray()) {
			out.add(value.apply(e));
		}
		return out;
	}

	/** The same map with item ids in upper case. */
	private static <V> Map<String, V> upper(Map<String, V> byId) {
		Map<String, V> out = new HashMap<>();
		byId.forEach((id, value) -> out.put(id.toUpperCase(Locale.ROOT), value));
		return out;
	}

	public static List<Mob> normalMobs(SlayerType type, String area) {
		load();
		Map<String, List<Mob>> byArea = NORMAL.getOrDefault(type.name(), Collections.emptyMap());
		return byArea.getOrDefault(area, byArea.getOrDefault("no_area", List.of()));
	}

	public static List<Mob> miniBosses(SlayerType type, int tier) {
		load();
		return MINI.getOrDefault(type.name(), Collections.emptyMap()).getOrDefault(String.valueOf(tier), List.of());
	}

	public static int weaponWisdom(SlayerType type, String itemId) {
		load();
		return WEAPONS.getOrDefault(type.name(), Collections.emptyMap()).getOrDefault(itemId, -1);
	}

	public static long spawnCost(SlayerType type, int tier) {
		load();
		return SPAWN_COSTS.getOrDefault(type.name(), Collections.emptyMap()).getOrDefault(String.valueOf(tier), 0L);
	}

	/** Whether an item counts as a drop of this boss for the profit tracker. */
	public static boolean isDrop(SlayerType type, String id) {
		load();
		List<String> drops = DROPS.get(type.displayName);
		if (drops == null && type == SlayerType.VAMPIRE) {
			drops = DROPS.get("Riftstalker Bloodfiend");
		}
		return drops != null && drops.contains(id.toUpperCase(Locale.ROOT));
	}

	public static double champion(int level) {
		load();
		return level <= 0 || level > CHAMPION.size() ? 0d : CHAMPION.get(level - 1);
	}

	public static double habaneroPerLevel() {
		load();
		return habanero;
	}

	public static double arbitraryMultiplier() {
		load();
		return arbitrary;
	}

	// ---------------------------------------------------------------- RNG meter scores (NEU repo)

	private static final String RNG_URL = "https://raw.githubusercontent.com/NotEnoughUpdates/NotEnoughUpdates-REPO/master/constants/rngscore.json";

	/** Score needed for an RNG meter item, or -1 when unknown (yet). */
	public static long rngScore(String slayerName, String itemId) {
		requestRng();
		return rngScores.getOrDefault(slayerName, Map.of()).getOrDefault(itemId.toUpperCase(Locale.ROOT), -1L);
	}

	private static synchronized void requestRng() {
		if (rngRequested) {
			return;
		}
		rngRequested = true;
		Path cache = FabricLoader.getInstance().getConfigDir().resolve("stray/rngscore.json");
		CompletableFuture.runAsync(() -> {
			String body = null;
			try {
				HttpClient http = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NORMAL).connectTimeout(Duration.ofSeconds(10)).build();
				HttpResponse<String> res = http.send(HttpRequest.newBuilder(URI.create(RNG_URL)).timeout(Duration.ofSeconds(20)).build(), HttpResponse.BodyHandlers.ofString());
				if (res.statusCode() == 200) {
					body = res.body();
					Files.createDirectories(cache.getParent());
					Files.writeString(cache, body);
				}
			} catch (Exception e) {
				Stray.LOGGER.warn("Slayer: RNG meter scores could not be downloaded", e);
			}
			try {
				if (body == null && Files.isRegularFile(cache)) {
					body = Files.readString(cache);
				}
				if (body != null) {
					JsonElement slayer = JsonParser.parseString(body).getAsJsonObject().get("slayer");
					rngScores = slayer == null ? Map.of() : map(slayer, items -> upper(map(items, JsonElement::getAsLong)));
				}
			} catch (Exception e) {
				Stray.LOGGER.warn("Slayer: RNG meter scores could not be read", e);
			}
		});
	}
}
