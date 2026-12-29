package dev.stray.client.admin;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.stray.Stray;
import dev.stray.client.casino.CasinoApi;
import dev.stray.client.visual.DevTag;
import net.minecraft.client.Minecraft;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

/**
 * stray.gay's desk from inside the game. The server only lets the owner's Minecraft account in
 * (proven with the chat key Mojang issued for it) and only with the desk's password typed in, and
 * answers with a session. That is kept in memory, never on disk, so every start of the game asks
 * for the password again.
 */
public final class OwnerApi {
	private static final String BASE = "https://stray.gay";
	private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8)).build();
	private static final ExecutorService POOL = Executors.newSingleThreadExecutor(r -> {
		Thread t = new Thread(r, "stray-desk");
		t.setDaemon(true);
		return t;
	});
	private static volatile String token;
	private static volatile long expires;

	private OwnerApi() {
	}

	/** An answer: the JSON body, or what went wrong. */
	public record Result(JsonObject body, String error) {
		public boolean ok() {
			return error == null;
		}
	}

	public static boolean unlocked() {
		return token != null && System.currentTimeMillis() < expires;
	}

	/** Ends the session: another account, or the server no longer takes it. */
	public static void lock() {
		token = null;
	}

	/** Logs in with the desk's password; {@code done} runs on the game thread. */
	public static void unlock(String password, Consumer<Result> done) {
		POOL.execute(() -> finish(done, unlockNow(password)));
	}

	private static Result unlockNow(String password) {
		Result asked = send("POST", "/api/owner/challenge", new JsonObject(), null);
		if (!asked.ok()) {
			return asked;
		}
		String challenge = asked.body.has("challenge") ? asked.body.get("challenge").getAsString() : "";
		JsonObject body = challenge.isEmpty() ? null : CasinoApi.keyProof("stray-owner", challenge);
		if (body == null) {
			return new Result(null, "Mojang gave no key for this account. Try again in a moment.");
		}
		body.addProperty("name", Minecraft.getInstance().getUser().getName());
		body.addProperty("challenge", challenge);
		body.addProperty("password", password);
		Result result = send("POST", "/api/owner/login", body, null);
		if (result.ok() && !DevTag.mine()) {
			// Switched accounts while it was logging in.
			return new Result(null, "The account changed. Try again.");
		}
		if (result.ok()) {
			expires = result.body.get("expires").getAsLong();
			token = result.body.get("token").getAsString();
		}
		return result;
	}

	/** One desk call; {@code done} runs on the game thread. */
	public static void call(String method, String path, JsonObject body, Consumer<Result> done) {
		call(method, path, body, null, done);
	}

	/** {@code player}: the player a cape call is about, sent as a header like the desk does. */
	public static void call(String method, String path, JsonObject body, String player, Consumer<Result> done) {
		POOL.execute(() -> {
			Result result = unlocked() ? send(method, path, body, player) : new Result(null, "Locked. Enter the password again.");
			finish(done, result);
		});
	}

	private static void finish(Consumer<Result> done, Result result) {
		Minecraft.getInstance().execute(() -> done.accept(result));
	}

	private static Result send(String method, String path, JsonObject body, String player) {
		try {
			HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create(BASE + path))
				.timeout(Duration.ofSeconds(20))
				.header("User-Agent", "Stray")
				.header("Content-Type", "application/json");
			String session = token;
			if (session != null) {
				builder.header("Authorization", "Bearer " + session);
			}
			if (player != null) {
				builder.header("x-uuid", player);
			}
			HttpRequest.BodyPublisher sent = "GET".equals(method) ? HttpRequest.BodyPublishers.noBody()
				: HttpRequest.BodyPublishers.ofString(body == null ? "{}" : body.toString());
			HttpResponse<String> response = HTTP.send(builder.method(method, sent).build(), HttpResponse.BodyHandlers.ofString());
			int code = response.statusCode();
			JsonObject json = parse(response.body());
			if (code == 200 && json != null) {
				return new Result(json, null);
			}
			String error = json != null && json.has("error") ? json.get("error").getAsString() : "";
			if (code == 401 || code == 403 && "Not authorized".equals(error)) {
				lock();
				return new Result(null, "Locked. Enter the password again.");
			}
			if (code == 404 && error.isEmpty() || code == 405) {
				return new Result(null, "stray.gay doesn't have this yet (" + code + ").");
			}
			return new Result(null, error.isEmpty() ? "stray.gay answered " + code + "." : error);
		} catch (Exception exception) {
			// Only the kind of error: never what was sent.
			Stray.LOGGER.warn("Desk call {} failed: {}", path, exception.getClass().getSimpleName());
			return new Result(null, "Can't reach stray.gay.");
		}
	}

	private static JsonObject parse(String raw) {
		try {
			return JsonParser.parseString(raw).getAsJsonObject();
		} catch (RuntimeException exception) {
			return null;
		}
	}
}
