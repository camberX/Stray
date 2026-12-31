package dev.stray.client.item;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.stray.Stray;
import dev.stray.client.util.Json;
import net.minecraft.util.Util;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Hypixel Skyblock item name and lore from the NotEnoughUpdates item repo.
 * Type an item name in {@code /vm edit}; Stray fills the tooltip from here
 * when you have not held a live copy of that item.
 */
public final class SkyblockLore {
	/** Where a file of the item repo is, by its path without the ending. */
	public static final String[] URLS = {
		"https://cdn.jsdelivr.net/gh/NotEnoughUpdates/NotEnoughUpdates-REPO@master/%s.json",
		"https://raw.githubusercontent.com/NotEnoughUpdates/NotEnoughUpdates-REPO/master/%s.json"
	};
	private static final HttpClient HTTP = HttpClient.newBuilder()
		.followRedirects(HttpClient.Redirect.NORMAL)
		.connectTimeout(Duration.ofSeconds(8))
		.build();
	private static final Map<String, Snapshot> READY = new ConcurrentHashMap<>();
	private static final Set<String> PENDING = ConcurrentHashMap.newKeySet();
	private static final Pattern SKIN = Pattern.compile("textures\\.minecraft\\.net/texture/([a-fA-F0-9]{32,64})");
	private static final Pattern SKULL_VALUE = Pattern.compile("Value:\"([A-Za-z0-9+/=]+)\"");

	public record Snapshot(String name, List<String> lore, String skinHash) {
		boolean present() {
			return !name.isBlank() || !lore.isEmpty() || !skinHash.isBlank();
		}
	}

	private SkyblockLore() {
	}

	public static ItemText get(String id) {
		Snapshot snapshot = snapshot(id);
		return snapshot == null ? null : ItemText.fromLegacy(snapshot.name, snapshot.lore);
	}

	public static Snapshot snapshot(String id) {
		return id == null || id.isBlank() ? null : READY.get(norm(id));
	}

	public static String skin(String id) {
		Snapshot snapshot = snapshot(id);
		return snapshot == null ? "" : snapshot.skinHash;
	}

	public static void request(String id) {
		if (id == null || id.isBlank()) {
			return;
		}
		String key = norm(id);
		if (!READY.containsKey(key) && PENDING.add(key)) {
			Util.nonCriticalIoPool().execute(() -> fetch(key));
		}
	}

	private static void fetch(String id) {
		Snapshot found = new Snapshot("", List.of(), "");
		try {
			String path = "items/" + URLEncoder.encode(id, StandardCharsets.UTF_8).replace("+", "%20");
			for (String url : URLS) {
				JsonObject root = download(url.formatted(path));
				Snapshot snapshot = root == null ? found : read(root);
				if (snapshot.present()) {
					found = snapshot;
					break;
				}
			}
		} catch (Exception exception) {
			Stray.LOGGER.warn("Skyblock lore lookup failed for {}", id, exception);
		}
		READY.put(id, found);
		PENDING.remove(id);
	}

	/** The JSON object at an address, null when the server has none. */
	static JsonObject download(String url) throws Exception {
		HttpRequest request = HttpRequest.newBuilder(URI.create(url))
			.timeout(Duration.ofSeconds(12))
			.header("User-Agent", "Stray/" + Stray.MOD_ID)
			.GET()
			.build();
		HttpResponse<String> response = HTTP.send(request, HttpResponse.BodyHandlers.ofString());
		if (response.statusCode() < 200 || response.statusCode() >= 300) {
			return null;
		}
		return JsonParser.parseString(response.body()).getAsJsonObject();
	}

	private static Snapshot read(JsonObject root) {
		String name = Json.string(root, "displayname");
		if (name.isBlank()) {
			name = Json.string(root, "internalname");
		}
		List<String> lines = new ArrayList<>();
		JsonArray lore = root.getAsJsonArray("lore");
		if (lore != null) {
			for (JsonElement element : lore) {
				lines.add(element.isJsonPrimitive() ? element.getAsString() : "");
			}
		}
		return new Snapshot(name, lines, skinHash(root));
	}

	private static String skinHash(JsonObject root) {
		String nbt = Json.string(root, "nbttag");
		Matcher value = SKULL_VALUE.matcher(nbt);
		if (!SKIN.matcher(nbt).find() && value.find()) {
			try {
				nbt = new String(Base64.getDecoder().decode(value.group(1)), StandardCharsets.UTF_8);
			} catch (IllegalArgumentException ignored) {
			}
		}
		Matcher skin = SKIN.matcher(nbt);
		return skin.find() ? skin.group(1).toLowerCase(Locale.ROOT) : "";
	}

	private static String norm(String id) {
		String raw = id.trim();
		if (raw.toLowerCase(Locale.ROOT).startsWith("sb:")) {
			raw = raw.substring(3);
		}
		return raw.trim().toUpperCase(Locale.ROOT).replace(' ', '_');
	}
}
