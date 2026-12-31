package dev.stray.client.profile;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.stray.Stray;
import dev.stray.client.util.Utils;
import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.User;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.UUID;

/**
 * Same backend as <a href="https://github.com/meowdding/skyblock-pv">skyblock-pv</a>:
 * a Minecraft-session-auth proxy in front of Hypixel {@code /skyblock/profiles}.
 * One cached response has stats and bag NBT, so {@code /pv} does not wait on
 * Soopy or the odtheking dump.
 */
final class SkyblockPvApi {
	private static final String BASE = "https://skyblock-pv.thatgravyboat.tech";
	private static final String JOIN = "https://sessionserver.mojang.com/session/minecraft/join";
	static final HttpClient HTTP = HttpClient.newBuilder()
		.followRedirects(HttpClient.Redirect.NORMAL)
		.connectTimeout(Duration.ofSeconds(8))
		.build();
	private static final Object LOCK = new Object();
	private static volatile String key;
	private static volatile boolean failed;

	private SkyblockPvApi() {
	}

	static JsonObject profiles(Minecraft client, UUID uuid) {
		if (uuid == null || !ensureAuth(client)) {
			return null;
		}
		JsonObject json = get("/profiles/" + uuid, "profile", false);
		return json == null && key != null ? get("/profiles/" + uuid, "profile", true) : json;
	}

	/** The profile's garden (visitors, crop upgrades, composter, plots), as SkyBlockPv loads it. */
	static JsonObject garden(Minecraft client, String profileId) {
		if (!ensureAuth(client)) {
			return null;
		}
		String id = profileId.replace("-", "");
		return get("/garden/" + (id.length() == 32 ? dashed(id) : id), "garden", false);
	}

	/** The 32 digits of a UUID with the dashes put in. */
	static String dashed(String id) {
		return id.substring(0, 8) + "-" + id.substring(8, 12) + "-" + id.substring(12, 16) + "-" + id.substring(16, 20) + "-" + id.substring(20);
	}

	private static boolean ready() {
		return key != null && !failed;
	}

	private static boolean ensureAuth(Minecraft client) {
		if (ready()) {
			return true;
		}
		synchronized (LOCK) {
			if (!ready()) {
				failed = !authenticate(client);
			}
			return !failed;
		}
	}

	private static boolean authenticate(Minecraft client) {
		User user = client.getUser();
		if (user == null || user.getAccessToken() == null || user.getAccessToken().isBlank()) {
			return false;
		}
		String server = UUID.randomUUID().toString();
		if (!joinServer(user, server)) {
			Stray.LOGGER.warn("Profile viewer Mojang join for PV API failed");
			return false;
		}
		key = requestKey(user, server);
		return key != null;
	}

	/** A new session key, or null when the API gives none. */
	private static String requestKey(User user, String server) {
		try {
			HttpResponse<String> response = send(request(BASE + "/authenticate", 8)
				.header("x-minecraft-username", user.getName())
				.header("x-minecraft-server", server));
			if (response.statusCode() / 100 != 2) {
				Stray.LOGGER.warn("Profile viewer PV API auth returned HTTP {}", response.statusCode());
				return null;
			}
			String body = response.body().trim();
			if (body.isBlank() || body.startsWith("{") || body.startsWith("<")) {
				Stray.LOGGER.warn("Profile viewer PV API auth returned an empty key");
				return null;
			}
			return body;
		} catch (Exception exception) {
			Stray.LOGGER.warn("Profile viewer PV API auth failed", exception);
			return null;
		}
	}

	private static HttpRequest.Builder request(String url, int timeoutSeconds) {
		return HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(timeoutSeconds)).header("User-Agent", userAgent());
	}

	private static HttpResponse<String> send(HttpRequest.Builder request) throws IOException, InterruptedException {
		return HTTP.send(request.build(), HttpResponse.BodyHandlers.ofString());
	}

	private static boolean joinServer(User user, String server) {
		try {
			JsonObject body = new JsonObject();
			body.addProperty("accessToken", user.getAccessToken());
			body.addProperty("selectedProfile", user.getProfileId().toString());
			body.addProperty("serverId", server);
			int status = send(request(JOIN, 8)
				.header("Content-Type", "application/json")
				.POST(HttpRequest.BodyPublishers.ofString(body.toString()))).statusCode();
			return status == 204 || status == 200;
		} catch (Exception exception) {
			return false;
		}
	}

	private static JsonObject get(String path, String intent, boolean reauth) {
		String token = key;
		if (token == null) {
			return null;
		}
		try {
			HttpResponse<String> response = send(request(BASE + path, 12).header("Authorization", token).header("X-Intent", intent));
			if (response.statusCode() == 401) {
				key = null;
				if (reauth) {
					return null;
				}
				failed = false;
				return ensureAuth(Minecraft.getInstance()) ? get(path, intent, true) : null;
			}
			if (response.statusCode() / 100 != 2) {
				Stray.LOGGER.warn("Profile viewer PV API {} returned HTTP {}", path, response.statusCode());
				return null;
			}
			return JsonParser.parseString(response.body()).getAsJsonObject();
		} catch (Exception exception) {
			Stray.LOGGER.warn("Profile viewer PV API {} failed", path, exception);
			return null;
		}
	}

	private static String userAgent() {
		return "SkyBlockPV/" + Utils.modVersion() + "/" + SharedConstants.getCurrentVersion().name();
	}
}
