package dev.stray.client.media;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.stray.client.util.Json;
import dev.stray.client.util.Text;
import net.minecraft.util.Util;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

/**
 * Fills missing artist/cover from iTunes, then Deezer, then MusicBrainz.
 * One in-flight search per track; quota errors are retried later instead of
 * being cached as a miss.
 */
final class TrackLookup {
	private static final String BROWSER_UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.6778.86 Safari/537.36";
	private static final String APP_UA = "Stray/1.2 (https://github.com/camberX/Eisenmann)";
	private static final String YTM_SONGS = "EgWKAQIIAWoKEAkQBRAKEAMQBA==";
	private static final long RETRY_MS = 45_000L;
	private static final HttpClient HTTP = HttpClient.newBuilder()
		.followRedirects(HttpClient.Redirect.NORMAL)
		.connectTimeout(Duration.ofSeconds(6))
		.build();
	private static final ConcurrentHashMap<String, Hit> CACHE = new ConcurrentHashMap<>();
	private static final ConcurrentHashMap<String, Long> RETRY_AFTER = new ConcurrentHashMap<>();
	private static final ConcurrentHashMap<String, Boolean> PENDING = new ConcurrentHashMap<>();

	private TrackLookup() {
	}

	static NowPlaying enrich(NowPlaying track) {
		if (!track.present() || NowPlaying.companionSource(track.source()) || track.youtubeMusic()) {
			return track;
		}
		boolean needArtist = NowPlaying.placeholder(track.artist())
			|| NowPlaying.sameName(track.artist(), track.album());
		if (!needArtist && track.hasCover() && track.durationMs() > 0L) {
			return track;
		}
		ensure(track.title(), track.artist(), track.album());
		Hit hit = peek(track.title(), track.album());
		return hit.usable() ? track.withCatalog(hit) : track;
	}

	/** What has been found for a track so far. */
	static Hit peek(String title, String album) {
		return CACHE.getOrDefault(key(title, album), Hit.NONE);
	}

	/** Starts looking a track up unless that is done, running or was refused a moment ago. */
	static void ensure(String title, String artist, String album) {
		String key = key(title, album);
		if (CACHE.containsKey(key)) {
			return;
		}
		Long wait = RETRY_AFTER.get(key);
		if (wait != null && System.currentTimeMillis() < wait) {
			return;
		}
		if (PENDING.putIfAbsent(key, Boolean.TRUE) != null) {
			return;
		}
		Util.nonCriticalIoPool().execute(() -> {
			try {
				Hit hit = search(title, artist, album);
				if (hit.retry()) {
					RETRY_AFTER.put(key, System.currentTimeMillis() + RETRY_MS);
					return;
				}
				CACHE.putIfAbsent(key, hit);
				RETRY_AFTER.remove(key);
			} finally {
				PENDING.remove(key);
			}
		});
	}

	private static Hit search(String title, String artist, String album) {
		String rawPerson = safe(artist);
		String person = NowPlaying.placeholder(rawPerson) || NowPlaying.sameName(rawPerson, album) ? "" : rawPerson;
		List<Supplier<Hit>> sources = List.of(
			() -> youtubeMusic(title, person, album),
			() -> itunes(title, person),
			() -> deezer(title, person),
			() -> musicbrainz(title, person)
		);
		Hit fallback = Hit.NONE;
		for (Supplier<Hit> source : sources) {
			try {
				Hit hit = source.get();
				if (hit.usable()) {
					return hit;
				}
				if (hit.retry()) {
					fallback = Hit.RETRY;
				}
			} catch (LimitedException limited) {
				fallback = Hit.RETRY;
			} catch (Exception ignored) {
			}
		}
		return fallback;
	}

	private static Hit youtubeMusic(String title, String artist, String album) {
		String query = (safe(title) + " " + safe(album) + " " + safe(artist)).trim();
		if (query.length() < 2) {
			return Hit.NONE;
		}
		JsonObject client = new JsonObject();
		client.addProperty("clientName", "WEB_REMIX");
		client.addProperty("clientVersion", "1.20241209.01.00");
		client.addProperty("hl", "en");
		JsonObject context = new JsonObject();
		context.add("client", client);
		JsonObject payload = new JsonObject();
		payload.add("context", context);
		payload.addProperty("query", query);
		payload.addProperty("params", YTM_SONGS);
		List<JsonObject> items = new ArrayList<>();
		collectRenderers(send(request("https://music.youtube.com/youtubei/v1/search?prettyPrint=false", 10, BROWSER_UA)
			.header("Content-Type", "application/json")
			.header("Origin", "https://music.youtube.com")
			.header("Referer", "https://music.youtube.com/")
			.POST(HttpRequest.BodyPublishers.ofString(payload.toString()))), items);
		Hit best = Hit.NONE;
		for (JsonObject item : items) {
			String rowTitle = flexText(item, 0);
			String meta = flexText(item, 1);
			String rowArtist = "";
			String rowAlbum = "";
			long rowDuration = 0L;
			for (String part : meta.split("\\s+[•·|]\\s+")) {
				String piece = part.trim();
				if (piece.isEmpty() || piece.toLowerCase(Locale.ROOT).contains("play")) {
					continue;
				}
				long clock = parseClockMs(piece);
				if (clock > 0L) {
					rowDuration = clock;
					continue;
				}
				if (rowArtist.isEmpty()) {
					rowArtist = piece;
				} else if (rowAlbum.isEmpty()) {
					rowAlbum = piece;
				}
			}
			if (rowTitle.isBlank() || NowPlaying.placeholder(rowArtist)) {
				continue;
			}
			String videoId = findVideoId(item);
			int score = matchScore(rowTitle, rowArtist, title, artist);
			if (NowPlaying.titlesClose(rowAlbum, album)) {
				score += 4;
			}
			if (score > best.score && !videoId.isEmpty()) {
				best = new Hit(rowTitle, rowArtist, rowAlbum, "https://i.ytimg.com/vi/" + videoId + "/hqdefault.jpg", score, rowDuration);
			}
		}
		return best;
	}

	private static void collectRenderers(JsonElement el, List<JsonObject> out) {
		if (el.isJsonObject()) {
			JsonObject object = el.getAsJsonObject();
			JsonObject item = Json.object(object, "musicResponsiveListItemRenderer");
			if (item != null) {
				out.add(item);
			}
			for (var entry : object.entrySet()) {
				collectRenderers(entry.getValue(), out);
			}
		} else if (el.isJsonArray()) {
			for (JsonElement child : el.getAsJsonArray()) {
				collectRenderers(child, out);
			}
		}
	}

	private static String flexText(JsonObject item, int index) {
		JsonArray cols = Json.array(item, "flexColumns");
		if (cols == null || index >= cols.size() || !cols.get(index).isJsonObject()) {
			return "";
		}
		JsonObject col = cols.get(index).getAsJsonObject();
		if (col.has("musicResponsiveListItemFlexColumnRenderer")) {
			col = col.getAsJsonObject("musicResponsiveListItemFlexColumnRenderer");
		}
		JsonObject text = Json.object(col, "text");
		JsonArray runs = Json.array(text == null ? col : text, "runs");
		StringBuilder out = new StringBuilder();
		for (JsonObject run : objects(runs)) {
			out.append(Json.string(run, "text"));
		}
		return out.toString().trim();
	}

	private static String findVideoId(JsonElement el) {
		if (el.isJsonObject()) {
			JsonObject object = el.getAsJsonObject();
			String id = Json.string(object, "videoId").trim();
			if (id.matches("[A-Za-z0-9_-]{11}")) {
				return id;
			}
			for (var entry : object.entrySet()) {
				String found = findVideoId(entry.getValue());
				if (!found.isEmpty()) {
					return found;
				}
			}
		} else if (el.isJsonArray()) {
			for (JsonElement child : el.getAsJsonArray()) {
				String found = findVideoId(child);
				if (!found.isEmpty()) {
					return found;
				}
			}
		}
		return "";
	}

	private static Hit deezer(String title, String artist) {
		String query = query(title, artist);
		if (query.length() < 3) {
			return Hit.NONE;
		}
		JsonObject root = get("https://api.deezer.com/search?limit=8&q=" + encode(query));
		JsonObject error = Json.object(root, "error");
		if (error != null) {
			double code = Json.num(error, "code");
			return code == 4 || code == 700 ? Hit.RETRY : Hit.NONE;
		}
		Hit best = Hit.NONE;
		for (JsonObject row : objects(Json.array(root, "data"))) {
			JsonObject album = Json.object(row, "album");
			best = better(best, title, artist,
				text(row, "title", "title_short"),
				text(Json.object(row, "artist"), "name"),
				text(album, "title"),
				text(album, "cover_medium", "cover_big", "cover"),
				CompanionNowPlaying.secondsToMs(Json.num(row, "duration"))
			);
		}
		return best;
	}

	private static Hit itunes(String title, String artist) {
		String query = query(title, artist);
		if (query.length() < 3) {
			return Hit.NONE;
		}
		JsonObject root = get("https://itunes.apple.com/search?entity=song&media=music&limit=8&term=" + encode(query));
		Hit best = Hit.NONE;
		for (JsonObject row : objects(Json.array(root, "results"))) {
			best = better(best, title, artist,
				text(row, "trackName", "collectionName"),
				text(row, "artistName"),
				text(row, "collectionName"),
				text(row, "artworkUrl100", "artworkUrl60").replace("100x100bb", "300x300bb").replace("60x60bb", "300x300bb"),
				millis(row, "trackTimeMillis")
			);
		}
		return best;
	}

	private static Hit musicbrainz(String title, String artist) {
		String track = safe(title);
		if (track.length() < 2) {
			return Hit.NONE;
		}
		String q = "recording:\"" + track + "\"";
		String person = safe(artist);
		if (!person.isBlank()) {
			q += " AND artist:\"" + person + "\"";
		}
		JsonObject root = get("https://musicbrainz.org/ws/2/recording/?limit=5&fmt=json&query=" + encode(q));
		Hit best = Hit.NONE;
		for (JsonObject row : objects(Json.array(root, "recordings"))) {
			String cover = releaseCover(row);
			if (!cover.isBlank()) {
				best = better(best, title, artist, text(row, "title"), creditName(row), "", cover, millis(row, "length"));
			}
		}
		return best;
	}

	private static String query(String title, String artist) {
		return (safe(title) + " " + safe(artist)).trim();
	}

	/** The better match for the wanted title and artist: the best one so far or a new row. */
	private static Hit better(Hit best, String title, String artist, String rowTitle, String rowArtist, String rowAlbum, String cover, long durationMs) {
		int score = matchScore(rowTitle, rowArtist, title, artist);
		return score > best.score ? new Hit(rowTitle, rowArtist, rowAlbum, cover, score, durationMs) : best;
	}

	/** The objects in a list, none when it is null. */
	private static List<JsonObject> objects(JsonArray array) {
		List<JsonObject> out = new ArrayList<>();
		for (JsonElement el : array == null ? new JsonArray() : array) {
			if (el.isJsonObject()) {
				out.add(el.getAsJsonObject());
			}
		}
		return out;
	}

	private static int matchScore(String rowTitle, String rowArtist, String title, String artist) {
		String rt = norm(rowTitle);
		String ra = norm(rowArtist);
		String t = norm(title);
		String a = norm(artist);
		if (rt.isEmpty()) {
			return 0;
		}
		int score = 0;
		if (overlap(rt, t)) {
			score += 4;
		}
		if (overlap(ra, a)) {
			score += 4;
		}
		if (overlap(ra, t)) {
			score += 3;
		}
		if (overlap(rt, a)) {
			score += 3;
		}
		if (a.isEmpty() && (overlap(rt, t) || !t.isEmpty() && ra.contains(t))) {
			score += 2;
		}
		return score;
	}

	/** Whether the wanted text is in the found one or the other way round. */
	private static boolean overlap(String found, String wanted) {
		return !wanted.isEmpty() && (found.contains(wanted) || wanted.contains(found));
	}

	private static String key(String title, String album) {
		return norm(title) + "|" + norm(album);
	}

	private static String creditName(JsonObject recording) {
		for (JsonObject credit : objects(Json.array(recording, "artist-credit"))) {
			String name = Text.firstNonBlank(text(credit, "name"), text(Json.object(credit, "artist"), "name"));
			if (!name.isBlank()) {
				return name;
			}
		}
		return "";
	}

	private static String releaseCover(JsonObject recording) {
		for (JsonObject release : objects(Json.array(recording, "releases"))) {
			String id = text(release, "id");
			if (!id.isBlank()) {
				return "https://coverartarchive.org/release/" + id + "/front-250";
			}
		}
		return "";
	}

	/** The first of these keys that holds some text, trimmed; "" when none does. */
	static String text(JsonObject json, String... keys) {
		for (String key : keys) {
			String value = Json.string(json, key).trim();
			if (!value.isBlank()) {
				return value;
			}
		}
		return "";
	}

	private static JsonObject get(String url) {
		return send(request(url, 8, url.contains("musicbrainz.org") ? APP_UA : BROWSER_UA).GET());
	}

	private static HttpRequest.Builder request(String url, int seconds, String userAgent) {
		return HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(seconds)).header("User-Agent", userAgent);
	}

	private static JsonObject send(HttpRequest.Builder request) {
		HttpResponse<String> response;
		try {
			response = HTTP.send(request.build(), HttpResponse.BodyHandlers.ofString());
		} catch (Exception exception) {
			throw new LimitedException();
		}
		int code = response.statusCode();
		if (code == 429 || code == 503) {
			throw new LimitedException();
		}
		if (code < 200 || code >= 300) {
			throw new IllegalStateException("HTTP " + code);
		}
		return JsonParser.parseString(response.body()).getAsJsonObject();
	}

	private static String encode(String value) {
		return URLEncoder.encode(value, StandardCharsets.UTF_8);
	}

	private static String norm(String value) {
		return safe(value).toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", " ").trim();
	}

	private static String safe(String value) {
		return NowPlaying.nullToEmpty(value).trim();
	}

	private static long parseClockMs(String value) {
		if (!value.matches("\\d+:\\d{2}(:\\d{2})?")) {
			return 0L;
		}
		long seconds = 0L;
		try {
			for (String part : value.split(":")) {
				seconds = seconds * 60L + Long.parseLong(part);
			}
		} catch (NumberFormatException ignored) {
			return 0L;
		}
		return seconds * 1000L;
	}

	private static long millis(JsonObject json, String key) {
		return Math.max(0L, (long) Json.num(json, key));
	}

	record Hit(String title, String artist, String album, String cover, int score, long durationMs) {
		private static final Hit NONE = new Hit("", "", "", "", 0, 0L);
		private static final Hit RETRY = new Hit("", "", "", "", -1, 0L);

		boolean usable() {
			return score >= 3 && !NowPlaying.placeholder(artist);
		}

		boolean retry() {
			return score < 0;
		}
	}

	private static final class LimitedException extends RuntimeException {
	}
}
