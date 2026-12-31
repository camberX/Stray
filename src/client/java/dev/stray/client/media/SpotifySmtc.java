package dev.stray.client.media;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.stray.Stray;
import dev.stray.client.util.Json;
import dev.stray.client.util.Text;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.ToIntFunction;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Windows SMTC Spotify reader (see {@link WindowsMediaSession}), same clock model as ForageKit.
 */
public final class SpotifySmtc {
	private static final SpotifySmtc INSTANCE = new SpotifySmtc();
	private static final ExecutorService WORKER = Executors.newSingleThreadExecutor(runnable -> {
		Thread thread = new Thread(runnable, "stray-spotify");
		thread.setDaemon(true);
		return thread;
	});
	private static final ExecutorService COVER = Executors.newSingleThreadExecutor(runnable -> {
		Thread thread = new Thread(runnable, "stray-spotify-art");
		thread.setDaemon(true);
		return thread;
	});
	private static final Pattern FEATURED = Pattern.compile(
		"(?i)(?:\\(|\\[|-\\s*)(?:feat\\.?|ft\\.?|featuring|with)\\s+([^\\)\\]]+)"
	);
	private static final Pattern FEATURED_TAIL = Pattern.compile("(?i)\\b(?:feat\\.?|ft\\.?|featuring)\\s+(.+)$");
	private static final Pattern CREDIT_SPLIT = Pattern.compile("\\s*(?:,|;|&|/|\\+|\\band\\b|\\bx\\b)\\s*", Pattern.CASE_INSENSITIVE);
	private static final HttpClient HTTP = HttpClient.newBuilder()
		.connectTimeout(Duration.ofSeconds(5))
		.followRedirects(HttpClient.Redirect.NORMAL)
		.build();
	private static final String HTTP_UA = "Stray (+https://stray.gay)";

	private final AtomicReference<Track> track = new AtomicReference<>(Track.NONE);
	/** True while the reader loop should keep going. */
	private volatile boolean reading;
	/** Bumped on every start and stop; a reader only runs (and reports) while its number is current. */
	private volatile int generation;
	private volatile boolean started;
	private volatile boolean available = true;
	private long nextStartAt;
	private volatile String lastTrackKey = "";
	private Track cachedTrack;
	private NowPlaying cachedPlaying;
	private long lastSmtcPos = -1L;
	private String lastArtQuery = "";
	private long lastArtAttempt;

	public record Track(
		boolean active,
		boolean playing,
		String title,
		String artist,
		String album,
		long positionMs,
		long durationMs,
		long sampledAt,
		String coverUrl
	) {
		public static final Track NONE = new Track(false, false, "", "", "", 0, 0, 0, "");

		public long displayPositionMs() {
			if (!this.playing || this.durationMs <= 0) {
				return this.positionMs;
			}
			long elapsed = System.currentTimeMillis() - this.sampledAt;
			return Math.min(this.durationMs, this.positionMs + Math.max(0, elapsed));
		}

		public String timeLabel() {
			return NowPlaying.clock(this.displayPositionMs()) + " / " + NowPlaying.clock(this.durationMs);
		}

		public float progress() {
			return this.durationMs <= 0 ? 0f : Math.max(0f, Math.min(1f, this.displayPositionMs() / (float) this.durationMs));
		}
	}

	private SpotifySmtc() {
	}

	public static void tick(boolean enabled) {
		INSTANCE.tickEnabled(enabled);
	}

	public static NowPlaying current() {
		return INSTANCE.asNowPlaying();
	}

	public static Track live() {
		return INSTANCE.track.get();
	}

	private void tickEnabled(boolean enabled) {
		if (!enabled) {
			this.started = false;
			this.reading = false;
			this.generation++;
			this.clearTrack();
			return;
		}
		if (!this.available || this.started || System.currentTimeMillis() < this.nextStartAt) {
			return;
		}
		this.started = true;
		WORKER.execute(this::startProcess);
	}

	private NowPlaying asNowPlaying() {
		Track value = this.track.get();
		if (value == this.cachedTrack && this.cachedPlaying != null) {
			return this.cachedPlaying;
		}
		this.cachedTrack = value;
		if (!value.active()) {
			this.cachedPlaying = NowPlaying.none();
			return this.cachedPlaying;
		}
		this.cachedPlaying = new NowPlaying(
			value.title().isBlank() ? "Unknown track" : value.title(),
			value.artist(),
			value.album(),
			"Spotify",
			"spotify",
			value.coverUrl(),
			value.playing(),
			value.positionMs(),
			value.durationMs(),
			value.sampledAt(),
			value.positionMs()
		);
		return this.cachedPlaying;
	}

	private void startProcess() {
		if (!MediaKeys.windows()) {
			this.track.set(Track.NONE);
			this.available = false;
			this.started = false;
			return;
		}
		// A start queued behind an older reader that was turned off and on again: the HUD
		// may be off by now, so only run if this start is still the latest wish.
		if (!this.started) {
			return;
		}
		int mine = ++this.generation;
		this.reading = true;
		try {
			// Reads the Windows media session in this thread (JNA, no helper process).
			WindowsMediaSession.run(sample -> {
				if (mine != this.generation) {
					return;
				}
				if (sample == null) {
					this.clearTrack();
				} else {
					this.apply(sample);
				}
			}, () -> this.reading && mine == this.generation);
		} catch (Throwable exception) {
			Stray.LOGGER.debug("Spotify media session reader stopped", exception);
			if (mine == this.generation) {
				this.track.set(Track.NONE);
				this.nextStartAt = System.currentTimeMillis() + 2500L;
			}
		} finally {
			if (mine == this.generation) {
				this.started = false;
			}
		}
	}

	private void clearTrack() {
		this.track.set(Track.NONE);
		this.lastTrackKey = "";
		this.cachedTrack = null;
		this.cachedPlaying = null;
		this.lastSmtcPos = -1L;
		this.lastArtQuery = "";
	}

	private void apply(WindowsMediaSession.Sample sample) {
		String title = sample.title();
		String smtcArtist = sample.artist();
		String album = sample.album();
		long incomingPos = sample.positionMs();
		boolean playing = sample.playing();
		String trackKey = title + "|" + smtcArtist + "|" + album;
		Track previous = this.track.get();
		long now = System.currentTimeMillis();
		boolean sameTrack = previous.active() && trackKey.equals(this.lastTrackKey);
		String cover = sameTrack ? previous.coverUrl() : "";
		String artist = mergeCredits(smtcArtist, sample.albumArtist(), title);
		if (sameTrack && richerCredits(previous.artist(), artist)) {
			artist = previous.artist();
		}
		artist = String.join(", ", creditNames(artist));

		long position = incomingPos;
		long sampledAt = now;
		boolean seeked = this.lastSmtcPos >= 0L && Math.abs(incomingPos - this.lastSmtcPos) >= 2000L;
		if (sameTrack && playing && previous.playing() && !seeked) {
			position = previous.positionMs();
			sampledAt = previous.sampledAt();
		}
		long duration = sameTrack && sample.durationMs() <= 0L ? previous.durationMs() : sample.durationMs();

		String query = (smtcArtist + " " + title).trim().toLowerCase(Locale.ROOT);
		boolean due = !query.isEmpty() && (!query.equals(this.lastArtQuery) || (cover.isBlank() && now - this.lastArtAttempt > 15_000L));
		if (due) {
			this.lastArtQuery = query;
			this.lastArtAttempt = now;
			String lookupArtist = primaryArtist(smtcArtist.isBlank() ? artist : smtcArtist);
			COVER.execute(() -> this.fetchMetadata(query, title, lookupArtist, album));
		}

		this.lastSmtcPos = incomingPos;
		this.track.set(new Track(true, playing, title, artist, album, position, duration, sampledAt, cover));
		this.lastTrackKey = trackKey;
	}

	private void fetchMetadata(String queryKey, String title, String artist, String album) {
		if (title.isBlank()) {
			return;
		}
		String cover = "";
		String credits = artist;
		try {
			JsonObject itunes = json("https://itunes.apple.com/search?media=music&entity=song&limit=25&term=" + encode((artist + " " + title).trim()));
			JsonObject song = best(Json.array(itunes, "results"), row ->
				matchScore(Json.string(row, "trackName"), Json.string(row, "artistName"), Json.string(row, "collectionName"), title, artist, album));
			if (song != null) {
				if (song.has("artistName")) {
					credits = appendCredits(mergeCredits(credits, "", title), Json.string(song, "artistName"));
				}
				cover = downloadCover(Json.string(song, "artworkUrl100").replace("100x100bb", "600x600bb"));
			}
		} catch (Exception ignored) {
		}
		if (cover.isBlank()) {
			try {
				cover = deezerCover(title, artist, album);
			} catch (Exception ignored) {
			}
		}
		if (!looksCollaborative(credits)) {
			try {
				credits = appendCredits(credits, deezerCredits(title, artist));
			} catch (Exception ignored) {
			}
		}
		this.patchMetadata(queryKey, credits, cover);
	}

	private String downloadCover(String imageUrl) throws Exception {
		if (imageUrl.isBlank()) {
			return "";
		}
		Path file = Files.createTempFile("stray-cover-", ".jpg");
		file.toFile().deleteOnExit();
		HttpResponse<Path> response = HTTP.send(request(imageUrl, 8), HttpResponse.BodyHandlers.ofFile(file));
		if (response.statusCode() < 200 || response.statusCode() >= 300 || Files.size(file) < 64L) {
			Files.deleteIfExists(file);
			return "";
		}
		// One cover on disk at a time: drop the previous track's file instead of piling them up until exit.
		Path previous = this.lastCover;
		this.lastCover = file;
		if (previous != null) {
			try {
				Files.deleteIfExists(previous);
			} catch (Exception ignored) {
			}
		}
		return file.toAbsolutePath().toString();
	}

	private volatile Path lastCover;

	/** Deezer's rows for a search, null when there are none. */
	private static JsonArray searchDeezer(int limit, String query) throws Exception {
		JsonArray rows = Json.array(json("https://api.deezer.com/search?limit=" + limit + "&q=" + encode(query)), "data");
		return rows == null || rows.isEmpty() ? null : rows;
	}

	private String deezerCover(String title, String artist, String album) throws Exception {
		JsonArray rows = searchDeezer(15, "track:\"" + title + "\" artist:\"" + artist + "\"");
		if (rows == null) {
			rows = searchDeezer(15, title + " " + artist);
		}
		JsonObject found = best(rows, row -> matchScore(
			Text.firstNonBlank(Json.string(row, "title_short"), Json.string(row, "title")),
			Json.string(Json.object(row, "artist"), "name"),
			Json.string(Json.object(row, "album"), "title"),
			title, artist, album
		));
		JsonObject cover = Json.object(found, "album");
		return downloadCover(Text.firstNonBlank(Json.string(cover, "cover_big"), Json.string(cover, "cover_medium"), Json.string(cover, "cover")));
	}

	private void patchMetadata(String queryKey, String credits, String cover) {
		Track current = this.track.get();
		if (!current.active() || !queryKey.equals(this.lastArtQuery)) {
			return;
		}
		String artist = String.join(", ", creditNames(richerCredits(credits, current.artist()) ? credits : current.artist()));
		String art = !cover.isBlank() ? cover : current.coverUrl();
		if (artist.equals(current.artist()) && art.equals(current.coverUrl())) {
			return;
		}
		this.track.set(new Track(
			current.active(),
			current.playing(),
			current.title(),
			artist,
			current.album(),
			current.positionMs(),
			current.durationMs(),
			current.sampledAt(),
			art
		));
	}

	/** The first row with the highest score, null when none reaches 100 (or there are no rows). */
	private static JsonObject best(JsonArray rows, ToIntFunction<JsonObject> scorer) {
		JsonObject best = null;
		int bestScore = 99;
		for (JsonElement element : rows == null ? new JsonArray() : rows) {
			JsonObject row = element.getAsJsonObject();
			int score = scorer.applyAsInt(row);
			if (score > bestScore) {
				bestScore = score;
				best = row;
			}
		}
		return best;
	}

	private static int matchScore(String gotTitle, String gotArtist, String gotAlbum, String wantTitle, String wantArtist, String wantAlbum) {
		String title = coreTitle(gotTitle);
		String needTitle = coreTitle(wantTitle);
		if (title.isEmpty() || needTitle.isEmpty()) {
			return 0;
		}
		int score;
		if (title.equals(needTitle)) {
			score = 100;
		} else if (title.startsWith(needTitle) || needTitle.startsWith(title)) {
			score = 70;
		} else if (title.contains(needTitle) || needTitle.contains(title)) {
			score = 40;
		} else {
			return 0;
		}
		String artist = normalize(gotArtist);
		String needArtist = normalize(primaryArtist(wantArtist));
		if (!needArtist.isEmpty() && !artist.isEmpty()) {
			if (artist.contains(needArtist) || needArtist.contains(artist.split(" ")[0])) {
				score += 50;
			} else if (artistTokensOverlap(artist, needArtist)) {
				score += 25;
			} else {
				score -= 40;
			}
		}
		String album = coreTitle(gotAlbum);
		String needAlbum = coreTitle(wantAlbum);
		if (!needAlbum.isEmpty() && !album.isEmpty() && (album.contains(needAlbum) || needAlbum.contains(album))) {
			score += 40;
		}
		return score;
	}

	private static boolean artistTokensOverlap(String left, String right) {
		for (String token : left.split(" ")) {
			if (token.length() > 2 && right.contains(token)) {
				return true;
			}
		}
		return false;
	}

	private static String primaryArtist(String artist) {
		List<String> names = creditNames(artist);
		return names.isEmpty() ? artist.trim() : names.get(0);
	}

	private static String coreTitle(String value) {
		return normalize(value
			.replaceAll("(?i)\\s*[\\(\\[][^\\)\\]]*(?:feat\\.?|ft\\.?|featuring|with|from|official|audio|video|lyric|remaster|radio edit|slowed)[^\\)\\]]*[\\)\\]]", "")
			.replaceAll("(?i)\\s+-\\s+(?:feat\\.?|ft\\.?|remastered|radio edit|slowed).*$", "")
			.trim());
	}

	private static String deezerCredits(String title, String artist) throws Exception {
		JsonArray rows = searchDeezer(5, title + " " + artist);
		if (rows == null) {
			return "";
		}
		String wantTitle = normalize(title);
		JsonObject found = rows.get(0).getAsJsonObject();
		for (JsonElement element : rows) {
			JsonObject row = element.getAsJsonObject();
			if (normalize(Json.string(row, "title")).equals(wantTitle) || normalize(Json.string(row, "title_short")).equals(wantTitle)) {
				found = row;
				break;
			}
		}
		JsonObject track = json("https://api.deezer.com/track/" + found.get("id").getAsLong());
		JsonArray contributors = Json.array(track, "contributors");
		if (contributors != null) {
			List<String> names = new ArrayList<>();
			for (JsonElement element : contributors) {
				String name = Json.string(element.getAsJsonObject(), "name");
				if (!name.isBlank() && names.stream().noneMatch(name::equalsIgnoreCase)) {
					names.add(name);
				}
			}
			if (!names.isEmpty()) {
				return String.join(", ", names);
			}
		}
		return Json.string(Json.object(track, "artist"), "name");
	}

	private static String encode(String value) {
		return URLEncoder.encode(value, StandardCharsets.UTF_8);
	}

	private static HttpRequest request(String url, int seconds) {
		return HttpRequest.newBuilder(URI.create(url))
			.timeout(Duration.ofSeconds(seconds))
			.header("User-Agent", HTTP_UA)
			.GET()
			.build();
	}

	private static JsonObject json(String url) throws Exception {
		HttpResponse<String> response = HTTP.send(request(url, 6), HttpResponse.BodyHandlers.ofString());
		if (response.statusCode() < 200 || response.statusCode() >= 300) {
			return null;
		}
		return JsonParser.parseString(response.body()).getAsJsonObject();
	}

	private static String mergeCredits(String artist, String albumArtist, String title) {
		return appendCredits(appendCredits(artist, albumArtist), featuredCredits(title));
	}

	private static String featuredCredits(String title) {
		Matcher featured = FEATURED.matcher(title);
		Matcher tail = FEATURED_TAIL.matcher(title);
		String raw = featured.find() ? featured.group(1) : tail.find() ? tail.group(1) : "";
		raw = raw.replaceAll("(?i)\\s*[\\)\\]]\\s*$", "").trim();
		if (isSingleArtistWithThe(raw)) {
			return raw;
		}
		return String.join(", ", addCredits(new ArrayList<>(), CREDIT_SPLIT.split(raw)));
	}

	private static String appendCredits(String base, String extra) {
		List<String> names = creditNames(base);
		boolean several = !isSingleArtistWithThe(extra) && looksCollaborative(extra);
		return String.join(", ", addCredits(names, several ? CREDIT_SPLIT.split(extra) : new String[]{extra}));
	}

	private static List<String> creditNames(String list) {
		return addCredits(new ArrayList<>(), list.split(","));
	}

	/** Adds the names that are really artists and not in the list yet. */
	private static List<String> addCredits(List<String> names, String[] more) {
		for (String part : more) {
			String name = part.trim();
			if (!name.isBlank() && !name.equalsIgnoreCase("the") && !name.equalsIgnoreCase("various artists") && !name.equalsIgnoreCase("va")
				&& names.stream().noneMatch(name::equalsIgnoreCase)) {
				names.add(name);
			}
		}
		return names;
	}

	private static boolean isSingleArtistWithThe(String extra) {
		if (extra.contains("&")) {
			return false;
		}
		int comma = extra.indexOf(',');
		if (comma < 0 || comma != extra.lastIndexOf(',')) {
			return false;
		}
		String left = extra.substring(0, comma).trim();
		String right = extra.substring(comma + 1).trim();
		return !left.isEmpty() && !left.contains(" ") && right.matches("(?i)the\\s+\\S.*");
	}

	private static boolean richerCredits(String candidate, String current) {
		return !candidate.isBlank() && (current.isBlank() || creditNames(candidate).size() > creditNames(current).size());
	}

	private static boolean looksCollaborative(String artist) {
		String lower = artist.toLowerCase(Locale.ROOT);
		return lower.contains(",") || lower.contains("&") || lower.contains(" and ") || lower.contains(" x ");
	}

	private static String normalize(String value) {
		return Text.collapse(value.toLowerCase(Locale.ROOT)
			.replace("\u2019", "")
			.replace("\u2018", "")
			.replace("\u02BC", "")
			.replace("'", "")
			.replace("`", "")
			.replaceAll("[^a-z0-9]+", " "))
			.trim();
	}
}
