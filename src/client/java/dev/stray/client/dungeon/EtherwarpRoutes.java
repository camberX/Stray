package dev.stray.client.dungeon;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.stray.Stray;
import dev.stray.client.casino.CasinoApi;
import net.minecraft.client.Minecraft;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * Shared etherwarp routes on stray.gay: the list, one route's rooms, sharing yours and taking
 * yours down. Everything runs off the render thread; answers come back on it.
 */
public final class EtherwarpRoutes {
	private static final String BASE = "https://stray.gay";
	private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8)).build();
	private static final ExecutorService POOL = Executors.newSingleThreadExecutor(r -> {
		Thread thread = new Thread(r, "stray-routes");
		thread.setDaemon(true);
		return thread;
	});
	/** Rooms of routes already fetched, by id. */
	private static final Map<String, Detail> DETAILS = new ConcurrentHashMap<>();

	private EtherwarpRoutes() {
	}

	public record Summary(String id, String name, String description, String author, String uuid, int rooms, int points, long at) {
		public boolean mine() {
			Minecraft client = Minecraft.getInstance();
			return client.player != null && client.player.getUUID().toString().equalsIgnoreCase(uuid);
		}
	}

	/** A route's rooms: name to points (room coordinates). */
	public record Detail(String id, JsonObject rooms) {
		public List<String> roomNames() {
			List<String> names = new ArrayList<>(rooms.keySet());
			names.sort(String.CASE_INSENSITIVE_ORDER);
			return names;
		}
	}

	/** The answer to a request: what came back, or an error to show. */
	public record Result<T>(T value, String error) {
	}

	public static Detail cached(String id) {
		return DETAILS.get(id);
	}

	public static void list(Consumer<Result<List<Summary>>> done) {
		request("GET", "/api/routes", null, "Couldn't load routes.", new Result<>(null, "Couldn't read the route list."), done, body -> {
			List<Summary> routes = new ArrayList<>();
			for (JsonElement element : JsonParser.parseString(body).getAsJsonObject().getAsJsonArray("routes")) {
				JsonObject o = element.getAsJsonObject();
				routes.add(new Summary(text(o, "id"), text(o, "name"), text(o, "description"), text(o, "author"), text(o, "uuid"),
					number(o, "rooms"), number(o, "points"), o.has("at") ? o.get("at").getAsLong() : 0L));
			}
			return routes;
		});
	}

	public static void detail(String id, Consumer<Result<Detail>> done) {
		Detail known = DETAILS.get(id);
		if (known != null) {
			done.accept(new Result<>(known, null));
			return;
		}
		request("GET", "/api/routes/" + id, null, "Couldn't load that route.", new Result<>(null, "Couldn't read that route."), done, body -> {
			JsonObject data = JsonParser.parseString(body).getAsJsonObject().getAsJsonObject("data");
			Detail detail = new Detail(id, data == null ? new JsonObject() : data);
			DETAILS.put(id, detail);
			return detail;
		});
	}

	/** Shares your points under {@code name}; the same name again replaces your old one. */
	public static void upload(String name, JsonObject rooms, Consumer<Result<String>> done) {
		JsonObject body = new JsonObject();
		body.addProperty("name", name);
		body.add("rooms", rooms);
		byte[] bytes = body.toString().getBytes(StandardCharsets.UTF_8);
		request("POST", "/api/routes", bytes, "Couldn't share it.", new Result<>("", null), done,
			answer -> JsonParser.parseString(answer).getAsJsonObject().get("id").getAsString());
	}

	public static void delete(String id, Consumer<Result<Boolean>> done) {
		request("DELETE", "/api/routes/" + id, null, "Couldn't delete it.", null, done, answer -> {
			DETAILS.remove(id);
			return true;
		});
	}

	/** Sends a request and answers with what {@code read} makes of the body, or with {@code unreadable} when it can't. */
	private static <T> void request(String method, String path, byte[] body, String failed, Result<T> unreadable, Consumer<Result<T>> done, Function<String, T> read) {
		POOL.execute(() -> {
			HttpResponse<String> response = send(method, path, body, !method.equals("GET"));
			Result<T> result;
			if (response == null || response.statusCode() != 200) {
				result = new Result<>(null, error(response, failed));
			} else {
				try {
					result = new Result<>(read.apply(response.body()), null);
				} catch (Exception e) {
					result = unreadable;
				}
			}
			Result<T> answer = result;
			Minecraft.getInstance().execute(() -> done.accept(answer));
		});
	}

	private static String error(HttpResponse<String> response, String fallback) {
		if (response == null) {
			return CasinoApi.authToken() == null ? "Couldn't log in to stray.gay." : fallback;
		}
		try {
			JsonObject body = JsonParser.parseString(response.body()).getAsJsonObject();
			if (body.has("retryIn")) {
				return "Too fast: try again in " + body.get("retryIn").getAsInt() + "s.";
			}
			if (body.has("error")) {
				return body.get("error").getAsString();
			}
		} catch (Exception ignored) {
		}
		return fallback;
	}

	private static HttpResponse<String> send(String method, String path, byte[] body, boolean auth) {
		for (int attempt = 0; attempt < 2; attempt++) {
			String token = auth ? CasinoApi.authToken() : null;
			if (auth && token == null) {
				return null;
			}
			try {
				HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create(BASE + path))
					.timeout(Duration.ofSeconds(15))
					.header("User-Agent", "Stray")
					.method(method, body == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofByteArray(body));
				if (token != null) {
					builder.header("Authorization", "Bearer " + token);
				}
				if (body != null) {
					builder.header("Content-Type", "application/json");
				}
				HttpResponse<String> response = HTTP.send(builder.build(), HttpResponse.BodyHandlers.ofString());
				if (auth && response.statusCode() == 401) {
					CasinoApi.dropToken();
					continue;
				}
				return response;
			} catch (Exception e) {
				Stray.LOGGER.debug("Routes {} {} failed", method, path, e);
				return null;
			}
		}
		return null;
	}

	private static String text(JsonObject o, String key) {
		return o.has(key) && !o.get(key).isJsonNull() ? o.get(key).getAsString() : "";
	}

	private static int number(JsonObject o, String key) {
		return o.has(key) && !o.get(key).isJsonNull() ? o.get(key).getAsInt() : 0;
	}
}
