package dev.stray.client.media;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import dev.stray.client.config.StrayConfig;
import dev.stray.client.util.Json;
import dev.stray.client.util.Text;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import static dev.stray.client.media.TrackLookup.text;

final class CompanionNowPlaying {
	private static final HttpClient CLIENT = HttpClient.newBuilder()
		.version(HttpClient.Version.HTTP_1_1)
		.connectTimeout(Duration.ofMillis(800))
		.build();
	private static final String AUTH_ID = "stray";
	private static final long AUTH_COOLDOWN_MS = 45_000L;
	private static final String[] TITLE = {"title", "song", "name", "videoTitle"};
	private static final String[] ARTIST = {"artist", "artists", "artistsName", "artistName", "author"};
	private static final String[] STATUS = {"status", "playbackStatus", "playerState"};
	private static final String[] COVER = {"imageSrc", "thumbnailUrl", "thumbnail", "cover", "albumArt", "image", "albumCover", "coverUrl", "artworkUrl"};

	/** The endpoint that answered last, null while none is known. */
	private String live;
	private long quietUntil;
	private int misses;
	private volatile boolean awaitingAuth;
	private volatile boolean reachable;
	private volatile long lastAuthAskMs;
	private volatile boolean authInFlight;

	boolean reachable() {
		return reachable || awaitingAuth || live != null;
	}

	String statusHint() {
		if (awaitingAuth) {
			return "Allow Stray in YouTube Music";
		}
		return reachable ? "YOUTUBE MUSIC" : "YouTube Music API not connected";
	}

	NowPlaying snapshot() {
		long now = System.currentTimeMillis();
		if (live != null) {
			NowPlaying track = fetch(live);
			if (track != null) {
				return track;
			}
			live = null;
		}
		if (now < quietUntil) {
			return NowPlaying.none();
		}
		for (String endpoint : endpoints()) {
			NowPlaying track = fetch(endpoint);
			if (track != null) {
				misses = 0;
				live = endpoint;
				return track;
			}
		}
		// Nothing is listening: back off from 1.5 s up to 15 s instead of probing
		// every port a few times a second for as long as the game runs.
		misses = Math.min(misses + 1, 10);
		quietUntil = now + Math.min(15_000L, 1500L * misses);
		reachable = false;
		return NowPlaying.none();
	}

	boolean control(String action) {
		String endpoint = live;
		if (endpoint == null) {
			return false;
		}
		try {
			if (kindOf(endpoint).equals("ytmd")) {
				String command = switch (action) {
					case "next" -> "track-next";
					case "prev" -> "track-previous";
					default -> "track-playPause";
				};
				return post(URI.create(endpoint), "{\"command\":\"" + command + "\"}");
			}
			URI target = URI.create(endpoint).resolve(switch (action) {
				case "next" -> "/api/v1/next";
				case "prev" -> "/api/v1/previous";
				default -> "/api/v1/toggle-play";
			});
			return succeeds(request(target, 800L).GET()) || post(target, "{}");
		} catch (Exception exception) {
			return false;
		}
	}

	/** What the app at an endpoint plays (none when it plays nothing), or null when there is no app. */
	private NowPlaying fetch(String endpoint) {
		boolean ytm = ytmSong(endpoint);
		try {
			HttpRequest.Builder request = request(URI.create(endpoint), ytm ? 8_000L : 600L).header("Accept", "application/json").GET();
			HttpResponse<String> response = CLIENT.send(request.build(), HttpResponse.BodyHandlers.ofString());
			int code = response.statusCode();
			reachable = true;
			if (ytm && (code == 400 || code == 401 || code == 403)) {
				awaitingAuth = true;
				if (!token().isEmpty()) {
					saveToken("");
				}
				askAuth(originOf(endpoint));
				return NowPlaying.none();
			}
			if (code < 200 || code >= 300) {
				return null;
			}
			awaitingAuth = false;
			return code == 204 ? NowPlaying.none() : parse(response.body(), endpoint);
		} catch (Exception exception) {
			return null;
		}
	}

	/** The access token from the settings, "" when there is none. */
	private static String token() {
		String token = StrayConfig.get().musicApiToken;
		return token == null || token.isBlank() ? "" : token.trim();
	}

	private static void saveToken(String token) {
		StrayConfig config = StrayConfig.get();
		config.musicApiToken = token;
		config.save();
	}

	private static HttpRequest.Builder request(URI uri, long timeoutMs) {
		HttpRequest.Builder builder = HttpRequest.newBuilder(uri)
			.version(HttpClient.Version.HTTP_1_1)
			.timeout(Duration.ofMillis(timeoutMs));
		String token = token();
		return token.isEmpty() ? builder : builder.header("Authorization", "Bearer " + token);
	}

	private void askAuth(String origin) {
		if (authInFlight) {
			return;
		}
		long now = System.currentTimeMillis();
		if (now - lastAuthAskMs < AUTH_COOLDOWN_MS && token().isEmpty()) {
			return;
		}
		lastAuthAskMs = now;
		authInFlight = true;
		Thread thread = new Thread(() -> {
			try {
				HttpRequest request = HttpRequest.newBuilder(URI.create(origin + "/auth/" + AUTH_ID))
					.version(HttpClient.Version.HTTP_1_1)
					.timeout(Duration.ofSeconds(90))
					.POST(HttpRequest.BodyPublishers.noBody())
					.build();
				HttpResponse<String> response = CLIENT.send(request, HttpResponse.BodyHandlers.ofString());
				if (response.statusCode() < 200 || response.statusCode() >= 300) {
					return;
				}
				String token = text(JsonParser.parseString(response.body()).getAsJsonObject(), "accessToken", "token", "access_token");
				if (!token.isBlank()) {
					saveToken(token);
				}
			} catch (Exception ignored) {
			} finally {
				authInFlight = false;
			}
		}, "stray-ytm-auth");
		thread.setDaemon(true);
		thread.start();
	}

	private static List<String> endpoints() {
		LinkedHashSet<String> out = new LinkedHashSet<>();
		int custom = StrayConfig.get().musicApiPort;
		if (custom > 0 && custom <= 65535) {
			addYtm(out, custom);
		}
		addYtm(out, 26538);
		addYtm(out, 26558);
		addYtm(out, 26559);
		out.add("http://localhost:9863/query");
		out.add("http://localhost:10767/api/v1/playback/now-playing");
		out.add("http://localhost:31333/api/v1/song");
		out.add("http://localhost:1870/api/v1/song");
		return List.copyOf(out);
	}

	private static void addYtm(Set<String> out, int port) {
		// "localhost" resolves to the IPv4 loopback first in Java; [::1] covers apps that only listen on IPv6.
		for (String host : new String[]{"localhost", "[::1]"}) {
			out.add("http://" + host + ":" + port + "/api/v1/song");
			out.add("http://" + host + ":" + port + "/api/v1/song-info");
		}
	}

	private static boolean ytmSong(String endpoint) {
		return endpoint.contains("/api/v1/song") && !endpoint.contains(":10767");
	}

	private static String originOf(String endpoint) {
		URI uri = URI.create(endpoint);
		String host = uri.getHost();
		return uri.getScheme() + "://" + (host.contains(":") ? "[" + host + "]" : host) + ":" + uri.getPort();
	}

	private static NowPlaying parse(String body, String endpoint) {
		if (body == null || !body.trim().startsWith("{")) {
			return NowPlaying.none();
		}
		try {
			JsonObject root = unwrapSong(JsonParser.parseString(body).getAsJsonObject());
			if (ytmSong(endpoint)) {
				return parseYtmSong(root, endpoint);
			}
			JsonObject player = object(root, "player");
			JsonObject track = object(root, "track");
			JsonObject info = object(root, "info");
			JsonObject video = object(root, "video");
			if (!bool(player, "hasSong", true)) {
				return NowPlaying.none();
			}
			String title = Text.firstNonBlank(join(track, TITLE), join(root, TITLE), join(info, "name", "title"), join(video, "title", "name"));
			if (title.isBlank()) {
				return NowPlaying.none();
			}
			String artist = Text.firstNonBlank(
				join(track, ARTIST),
				join(root, ARTIST),
				join(info, "artistName", "artist", "artists"),
				join(video, "artist", "artists", "author")
			);
			String kind = kindOf(endpoint);
			String videoId = Text.firstNonBlank(
				join(root, "videoId"),
				join(track, "videoId"),
				join(video, "id", "videoId"),
				videoIdFromUrl(join(root, "url", "videoUrl", "link"))
			);
			return NowPlaying.sampled(
				title,
				artist,
				Text.firstNonBlank(join(track, "album"), join(root, "album"), join(info, "albumName", "album"), join(video, "album")),
				kind.equals("ytmd") ? "YouTube Music Desktop" : "YouTube Music",
				kind,
				cover(track, root, info, video, videoId),
				!paused(player, root),
				positionMs(player, root),
				durationMs(player, track, root)
			);
		} catch (Exception exception) {
			return NowPlaying.none();
		}
	}

	private static JsonObject unwrapSong(JsonObject root) {
		if (text(root, "title").isBlank()) {
			for (String key : new String[]{"song", "data", "info", "track", "payload"}) {
				JsonObject nested = object(root, key);
				if (!text(nested, "title").isBlank()) {
					return nested;
				}
			}
		}
		return root;
	}

	private static NowPlaying parseYtmSong(JsonObject root, String endpoint) {
		String title = text(root, "title", "alternativeTitle");
		if (title.isBlank()) {
			return NowPlaying.none();
		}
		JsonObject none = new JsonObject();
		String art = Text.firstNonBlank(
			CoverArt.preferJpeg(Text.firstNonBlank(text(root, "imageSrc"), join(root, "thumbnailUrl", "thumbnail", "cover", "albumArt", "artworkUrl"))),
			artworkUrl(root),
			thumbnailUrl(root),
			ytimg(Text.firstNonBlank(text(root, "videoId"), videoIdFromUrl(text(root, "url"))))
		);
		return NowPlaying.sampled(
			title,
			Text.firstNonBlank(text(root, "artist"), join(root, "artists", "author")),
			text(root, "album"),
			"YouTube Music",
			kindOf(endpoint),
			art,
			!bool(root, "isPaused", false),
			positionMs(none, root),
			durationMs(none, none, root)
		);
	}

	private static String kindOf(String endpoint) {
		if (endpoint.contains(":9863")) {
			return "ytmd";
		}
		return endpoint.contains(":10767") ? "cider" : "ytm";
	}

	private static boolean succeeds(HttpRequest.Builder request) {
		try {
			int code = CLIENT.send(request.build(), HttpResponse.BodyHandlers.ofString()).statusCode();
			return code >= 200 && code < 300;
		} catch (Exception exception) {
			return false;
		}
	}

	private static boolean post(URI uri, String json) {
		return succeeds(request(uri, 800L).header("Content-Type", "application/json").POST(HttpRequest.BodyPublishers.ofString(json)));
	}

	/** The object under a key, empty when there is none. */
	private static JsonObject object(JsonObject root, String key) {
		JsonObject object = Json.object(root, key);
		return object == null ? new JsonObject() : object;
	}

	private static long positionMs(JsonObject player, JsonObject root) {
		Double ms = firstNumber(
			player,
			"seekbarCurrentPositionMilliSeconds",
			"elapsedMilliSeconds",
			"positionMs",
			"currentTimeMs",
			"progressMs",
			"playbackPositionMs"
		);
		if (ms == null) {
			ms = firstNumber(root, "elapsedMilliSeconds", "positionMs", "currentTimeMs", "progressMs", "playbackPositionMs");
		}
		if (ms != null) {
			return Math.round(Math.max(0d, ms));
		}
		Double seconds = firstNumber(
			player,
			"seekbarCurrentPosition",
			"elapsedSeconds",
			"currentTime",
			"position",
			"progress",
			"playbackTime",
			"currentPlaybackTime"
		);
		if (seconds == null) {
			seconds = firstNumber(
				root,
				"elapsedSeconds",
				"position",
				"currentTime",
				"seekbarCurrentPosition",
				"currentPlaybackTime",
				"progress",
				"playbackTime"
			);
		}
		return seconds == null ? -1L : secondsToMs(seconds);
	}

	private static boolean paused(JsonObject player, JsonObject root) {
		for (String key : new String[]{"playing", "isPlaying"}) {
			for (JsonObject json : new JsonObject[]{root, player}) {
				if (json.has(key) && !json.get(key).isJsonNull()) {
					return !bool(json, key, true);
				}
			}
		}
		if (bool(player, "isPaused", false)
			|| bool(root, "isPaused", false)
			|| bool(player, "paused", false)
			|| bool(root, "paused", false)) {
			return true;
		}
		String status = Text.firstNonBlank(join(player, STATUS), join(root, STATUS)).toLowerCase();
		return status.contains("pause") || status.contains("stop");
	}

	private static long durationMs(JsonObject player, JsonObject track, JsonObject root) {
		long[] found = {
			Math.round(number(player, "songDurationMilliSeconds", "durationMs", "durationInMillis")),
			Math.round(number(track, "durationMs", "durationInMillis", "lengthMs")),
			Math.round(number(root, "durationMs", "durationInMillis")),
			secondsToMs(number(player, "songDuration", "duration", "durationSeconds")),
			secondsToMs(number(track, "duration", "durationSeconds", "length")),
			secondsToMs(number(root, "duration", "durationSeconds", "songDuration"))
		};
		for (long ms : found) {
			if (ms > 0L) {
				return ms;
			}
		}
		return 0L;
	}

	/** The first key that holds a number, null when none does. */
	private static Double firstNumber(JsonObject json, String... keys) {
		for (String key : keys) {
			if (json.has(key) && json.get(key).isJsonPrimitive()) {
				try {
					return json.get(key).getAsDouble();
				} catch (Exception ignored) {
				}
			}
		}
		return null;
	}

	private static double number(JsonObject json, String... keys) {
		Double value = firstNumber(json, keys);
		return value == null ? 0d : value;
	}

	/** Seconds as milliseconds; a value too large for a track's seconds is taken as milliseconds already. */
	static long secondsToMs(double value) {
		if (value <= 0d) {
			return 0L;
		}
		return Math.round(value >= 10_000d ? value : value * 1000.0);
	}

	/** Like {@link TrackLookup#text}, also taking a list of names or an object with a name. */
	private static String join(JsonObject json, String... keys) {
		for (String key : keys) {
			String value = switch (json.get(key)) {
				case JsonArray array -> namesFrom(array);
				case JsonObject object -> text(object, "name", "text", "title");
				case null, default -> text(json, key);
			};
			if (!value.isBlank()) {
				return value;
			}
		}
		return "";
	}

	private static String namesFrom(JsonArray array) {
		List<String> names = new ArrayList<>();
		for (JsonElement el : array) {
			String name = "";
			if (el.isJsonPrimitive()) {
				name = el.getAsString();
			} else if (el.isJsonObject()) {
				name = text(el.getAsJsonObject(), "name", "text", "title");
			}
			if (!name.isBlank()) {
				names.add(name.trim());
			}
		}
		return String.join(", ", names);
	}

	private static boolean bool(JsonObject json, String key, boolean fallback) {
		if (!(json.get(key) instanceof JsonPrimitive primitive)) {
			return fallback;
		}
		if (primitive.isNumber()) {
			return primitive.getAsDouble() != 0d;
		}
		return switch (primitive.getAsString().trim().toLowerCase()) {
			case "true", "playing", "1", "yes" -> true;
			case "false", "paused", "stopped", "0", "no" -> false;
			default -> fallback;
		};
	}

	private static String cover(JsonObject track, JsonObject root, JsonObject info, JsonObject video, String videoId) {
		return CoverArt.preferJpeg(Text.firstNonBlank(
			join(track, COVER),
			join(root, COVER),
			join(info, "artworkUrl", "cover", "imageSrc", "thumbnailUrl"),
			join(video, "imageSrc", "thumbnailUrl", "cover"),
			artworkUrl(track),
			artworkUrl(root),
			artworkUrl(info),
			thumbnailUrl(track),
			thumbnailUrl(root),
			thumbnailUrl(video),
			ytimg(videoId)
		));
	}

	private static String thumbnailUrl(JsonObject json) {
		JsonArray thumbnails = Json.array(json, "thumbnails");
		String best = "";
		int bestArea = -1;
		for (JsonElement el : thumbnails == null ? new JsonArray() : thumbnails) {
			if (el.isJsonPrimitive()) {
				String url = el.getAsString().trim();
				if (url.startsWith("http") || url.startsWith("data:")) {
					return url;
				}
			} else if (el.isJsonObject()) {
				JsonObject obj = el.getAsJsonObject();
				String url = text(obj, "url", "src", "uri");
				int area = (int) (number(obj, "width") * number(obj, "height"));
				if (!url.isBlank() && area >= bestArea) {
					bestArea = area;
					best = url;
				}
			}
		}
		return best;
	}

	private static String ytimg(String videoId) {
		return videoId.matches("[A-Za-z0-9_-]{11}") ? "https://i.ytimg.com/vi/" + videoId + "/hqdefault.jpg" : "";
	}

	private static String videoIdFromUrl(String url) {
		int v = url.indexOf("v=");
		if (v >= 0 && v + 2 < url.length()) {
			return url.substring(v + 2).split("[&#]", 2)[0].trim();
		}
		int last = url.lastIndexOf('/');
		return last >= 0 ? url.substring(last + 1).split("\\?", 2)[0].trim() : "";
	}

	private static String artworkUrl(JsonObject json) {
		JsonObject artwork = Json.object(json, "artwork");
		return artwork == null ? text(json, "artwork") : text(artwork, "url", "src", "uri");
	}
}
