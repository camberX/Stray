package dev.stray.client.menu;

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
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.CompletableFuture;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Every accessory and which ones upgrade into each other. The items come from Hypixel's public item
 * list, the upgrade lines and the unobtainable ones from the NotEnoughUpdates repo. No API key and
 * no profile involved.
 */
final class AccessoryData {
	/** Magical power by rarity: common, uncommon, rare, epic, legendary, mythic, special, very special. */
	private static final int[] POWER = {3, 5, 8, 12, 16, 22, 3, 5};
	static final List<String> TIERS = List.of("COMMON", "UNCOMMON", "RARE", "EPIC", "LEGENDARY", "MYTHIC", "SPECIAL", "VERY_SPECIAL");
	private static final String[] URLS = {
		"https://cdn.jsdelivr.net/gh/NotEnoughUpdates/NotEnoughUpdates-REPO@master/constants/misc.json",
		"https://raw.githubusercontent.com/NotEnoughUpdates/NotEnoughUpdates-REPO/master/constants/misc.json"
	};
	private static final long RETRY_MS = 60_000L;
	private static final Pattern LINE_NAME = Pattern.compile("_(TALISMAN|RING|ARTIFACT|RELIC|HEIRLOOM)$");
	private static final Pattern MARK = Pattern.compile("%%\\w+%%");
	private static final Pattern REF = Pattern.compile("\\{([^:}]+)(?::([^|}]*))?(?:\\|([^}]*))?}");

	/** One accessory. {@code tier} is an index into {@link #TIERS}. */
	record Accessory(String id, String name, int tier, boolean sold, boolean recombs, String source) {
	}

	/** Accessories that replace each other (only the best one gives magical power), weakest first. */
	record Families(List<List<Accessory>> all, Map<String, Integer> byId) {
	}

	private static volatile JsonObject misc;
	private static volatile boolean loading;
	private static volatile long nextLoad;
	private static Map<String, JsonObject> builtFrom;
	private static JsonObject builtMisc;
	private static Families families;

	private AccessoryData() {
	}

	static int power(String id, int tier) {
		if (id.equals("RIFT_PRISM")) {
			return 11;
		}
		return POWER[tier] * (id.equals("HEGEMONY_ARTIFACT") ? 2 : 1);
	}

	/** The rarity a recombobulator makes of this one. */
	static int recombed(int tier) {
		return tier < 5 || tier == 6 ? tier + 1 : tier;
	}

	/** The families, or null while something is still loading. */
	static Families get(Map<String, JsonObject> items) {
		JsonObject lines = misc;
		if (lines == null) {
			if (!loading && System.currentTimeMillis() >= nextLoad) {
				loading = true;
				CompletableFuture.runAsync(AccessoryData::load);
			}
			return null;
		}
		if (items.isEmpty()) {
			return null;
		}
		if (families == null || builtFrom != items || builtMisc != lines) {
			families = build(items, lines);
			builtFrom = items;
			builtMisc = lines;
		}
		return families;
	}

	private static void load() {
		try (HttpClient http = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NORMAL).connectTimeout(Duration.ofSeconds(8)).build()) {
			for (String url : URLS) {
				try {
					HttpRequest request = HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(15)).header("User-Agent", "Stray").GET().build();
					HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
					if (response.statusCode() == 200) {
						JsonObject root = JsonParser.parseString(response.body()).getAsJsonObject();
						if (Json.object(root, "talisman_upgrades") != null) {
							misc = root;
							return;
						}
					}
				} catch (Exception e) {
					Stray.LOGGER.warn("Talisman guide: no upgrade list from {}", url, e);
				}
			}
		} finally {
			nextLoad = System.currentTimeMillis() + RETRY_MS;
			loading = false;
		}
	}

	static Families build(Map<String, JsonObject> items, JsonObject misc) {
		JsonObject upgrades = Json.object(misc, "talisman_upgrades");
		Set<String> ignored = new java.util.HashSet<>();
		JsonArray skip = Json.array(misc, "ignored_talisman");
		if (skip != null) {
			skip.forEach(id -> ignored.add(id.getAsString()));
		}
		Map<String, Accessory> all = new TreeMap<>();
		for (Map.Entry<String, JsonObject> entry : items.entrySet()) {
			String id = entry.getKey();
			JsonObject item = entry.getValue();
			// Hypixel lists the big personal compactors without a category.
			if (ignored.contains(id) || !("ACCESSORY".equals(text(item, "category")) || id.startsWith("PERSONAL_COMPACTOR_"))) {
				continue;
			}
			// From the Rift and stuck there: it can never be in the normal bag.
			if ("RIFT".equals(text(item, "origin")) && !(item.has("rift_transferrable") && item.get("rift_transferrable").getAsBoolean())) {
				continue;
			}
			int tier = Math.max(0, TIERS.indexOf(text(item, "tier")));
			boolean recombs = !item.has("can_recombobulate") || item.get("can_recombobulate").getAsBoolean();
			all.put(id, new Accessory(id, text(item, "name").replaceAll("\u00A7.", ""), tier, !item.has("soulbound"), recombs, source(text(item, "obtainment"), items)));
		}

		Map<String, String> parent = new HashMap<>();
		for (Map.Entry<String, JsonElement> entry : upgrades.entrySet()) {
			for (JsonElement better : entry.getValue().getAsJsonArray()) {
				join(parent, entry.getKey(), better.getAsString());
			}
		}
		// Newer lines the list doesn't have yet go by their names: X Talisman, X Ring, X Artifact...
		Map<String, String> byName = new HashMap<>();
		for (String id : all.keySet()) {
			Matcher m = LINE_NAME.matcher(id);
			if (m.find()) {
				String first = byName.putIfAbsent(id.substring(0, m.start()), id);
				if (first != null) {
					join(parent, first, id);
				}
			}
		}
		Map<String, List<Accessory>> grouped = new TreeMap<>();
		for (Accessory accessory : all.values()) {
			grouped.computeIfAbsent(root(parent, accessory.id), key -> new ArrayList<>()).add(accessory);
		}
		List<List<Accessory>> out = new ArrayList<>();
		Map<String, Integer> index = new HashMap<>();
		for (List<Accessory> family : grouped.values()) {
			family.sort(Comparator.comparingInt((Accessory a) -> power(a.id, a.tier))
				.thenComparing(a -> upgrades.has(a.id) ? -upgrades.getAsJsonArray(a.id).size() : 0));
			for (Accessory accessory : family) {
				index.put(accessory.id, out.size());
			}
			out.add(List.copyOf(family));
		}
		return new Families(List.copyOf(out), Map.copyOf(index));
	}

	private static String root(Map<String, String> parent, String id) {
		String at = id;
		while (parent.containsKey(at)) {
			at = parent.get(at);
		}
		return at;
	}

	private static void join(Map<String, String> parent, String a, String b) {
		String first = root(parent, a);
		String second = root(parent, b);
		if (!first.equals(second)) {
			parent.put(second, first);
		}
	}

	/** Hypixel's "how to get it" text without its markup: {@code %%red%%}, {@code {item:SHARK_FIN|s}}. */
	static String source(String raw, Map<String, JsonObject> items) {
		if (raw.contains("{recipe_unlock:")) {
			return "Crafted, once its recipe is unlocked."; // the reference only names the recipe itself
		}
		return REF.matcher(MARK.matcher(raw).replaceAll("")).replaceAll(m -> {
			String key = m.group(2) == null ? "" : m.group(2);
			JsonObject item = items.get(key);
			String name = item != null ? text(item, "name").replaceAll("\u00A7.", "") : key.isEmpty() ? "???" : key.contains(" ") ? key : title(key);
			String after = m.group(3) == null ? "" : m.group(3);
			return Matcher.quoteReplacement(name + after);
		}).trim();
	}

	private static String title(String key) {
		StringBuilder out = new StringBuilder();
		for (String word : key.toLowerCase(Locale.ROOT).split("_")) {
			if (!word.isEmpty()) {
				out.append(out.isEmpty() ? "" : " ").append(Character.toUpperCase(word.charAt(0))).append(word.substring(1));
			}
		}
		return out.toString();
	}

	private static String text(JsonObject item, String key) {
		JsonElement value = item.get(key);
		return value != null && value.isJsonPrimitive() ? value.getAsString() : "";
	}
}
