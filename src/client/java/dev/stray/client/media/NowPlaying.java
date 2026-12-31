package dev.stray.client.media;

import dev.stray.client.util.Text;
import net.minecraft.util.Mth;

import java.util.Locale;
import java.util.Set;

public record NowPlaying(
	String title,
	String artist,
	String album,
	String app,
	String source,
	String cover,
	boolean playing,
	long positionMs,
	long durationMs,
	long sampledAtNanos,
	long sourcePositionMs
) {
	private static final NowPlaying NONE = new NowPlaying("", "", "", "", "", "", false, 0L, 0L, 0L, -1L);

	public static NowPlaying none() {
		return NONE;
	}

	public boolean present() {
		return title != null && !title.isBlank();
	}

	public boolean hasCover() {
		return cover != null && !cover.isBlank();
	}

	public NowPlaying cleaned() {
		String cleanedAlbum = placeholder(album) ? "" : nullToEmpty(album);
		Split split = Split.of(title, SEPARATORS);
		String cleanedTitle = split.title;
		String cleanedArtist;
		if (!companionSource(source) || placeholder(title)) {
			cleanedArtist = preferArtist(cleanedAlbum, artist, split.artist);
		} else if (placeholder(artist)) {
			cleanedArtist = split.artist;
		} else {
			cleanedTitle = title.trim();
			cleanedArtist = artist.trim();
		}
		return new NowPlaying(
			cleanedTitle,
			cleanedArtist,
			cleanedAlbum,
			nullToEmpty(app),
			nullToEmpty(source),
			nullToEmpty(cover),
			playing,
			positionMs,
			durationMs,
			sampledAtNanos,
			sourcePositionMs
		);
	}

	/** Fills what is missing from an online lookup. */
	NowPlaying withCatalog(TrackLookup.Hit hit) {
		NowPlaying base = cleaned();
		boolean missingArtist = placeholder(base.artist) || sameName(base.artist, base.album);
		return new NowPlaying(
			base.title,
			missingArtist ? preferArtist("", hit.artist(), base.artist) : base.artist,
			Text.firstNonBlank(base.album, hit.album()),
			base.app,
			base.source,
			Text.firstNonBlank(base.cover, hit.cover()),
			base.playing,
			base.positionMs,
			base.durationMs > 0L ? base.durationMs : Math.max(0L, hit.durationMs()),
			base.sampledAtNanos,
			base.sourcePositionMs
		);
	}

	private static final String[] SEPARATORS = {" • ", " · ", " – ", " — ", " | ", " by "};
	private static final Set<String> COMPANIONS = Set.of("ytm", "ytmd", "cider", "companion", "playerctl");
	/** Names of players that show up where a title or artist should be. */
	private static final Set<String> PLACEHOLDERS = Set.of(
		"youtube music", "youtubemusic", "youtube",
		"spotify", "spotify premium", "spotify free",
		"chrome", "microsoft edge", "edge", "brave",
		"media", "unknown", "various artists"
	);
	private static final String[] YOUTUBE_MUSIC = {"cider", "youtubemusic", "youtube music", "youtube.music", "ytm", "electron"};
	private static final String[] BROWSERS = {"chrome", "edge", "brave", "firefox", "opera", "vivaldi", "youtube", "ytm", "cider", "electron"};
	private static final long SEEK_MS = 800L;
	/** As a sample time: when the track is built. */
	private static final long NOW = 0L;

	static boolean companionSource(String source) {
		return source != null && COMPANIONS.contains(source.toLowerCase(Locale.ROOT));
	}

	/**
	 * True only when the player itself moved the clock: a real timestamp that
	 * jumped away from interpolation, including scrubbing backward. A stuck 0
	 * from YouTube Music SMTC is not a seek.
	 */
	private static boolean isRealSeek(long source, long previousSource, long expected, String kind, String previousKind) {
		if (source < 0L || Math.abs(source - expected) <= SEEK_MS || source == 0L && previousSource <= 0L) {
			return false;
		}
		if (source == 0L && previousSource > SEEK_MS) {
			return !companionSource(previousKind) || companionSource(kind);
		}
		return Math.abs(source - previousSource) > SEEK_MS;
	}

	public NowPlaying carryTime(NowPlaying previous) {
		if (companionSource(source) && (previous == null || !companionSource(previous.source))) {
			long start = sourcePositionMs >= 0L ? sourcePositionMs : Math.max(0L, positionMs);
			return withTimeline(start, durationMs, NOW, sourcePositionMs);
		}
		if (sourcePositionMs < 0L && !companionSource(source)) {
			return withTimeline(0L, 0L, NOW, -1L);
		}
		if (previous == null || !previous.present() || !titlesClose(title, previous.title)) {
			long start = sourcePositionMs > 0L ? sourcePositionMs : Math.max(0L, positionMs);
			return withTimeline(start, durationMs, NOW, sourcePositionMs);
		}
		long dur = durationMs > 0L ? durationMs : previous.durationMs;
		long expected = previous.displayPositionMs();
		long source = sourcePositionMs;
		if (isRealSeek(source, previous.sourcePositionMs, expected, this.source, previous.source)) {
			return withTimeline(source, dur, NOW, source);
		}
		if (playing && previous.playing && previous.sampledAtNanos > 0L) {
			return withTimeline(previous.positionMs, dur, previous.sampledAtNanos, source);
		}
		return withTimeline(expected, dur, NOW, source);
	}

	private NowPlaying withTimeline(long positionMs, long durationMs, long sampledAtNanos, long sourcePositionMs) {
		return new NowPlaying(
			title,
			artist,
			album,
			app,
			source,
			cover,
			playing,
			Math.max(0L, positionMs),
			Math.max(0L, durationMs),
			sampledAtNanos > 0L ? sampledAtNanos : System.nanoTime(),
			sourcePositionMs
		);
	}

	static NowPlaying sampled(
		String title,
		String artist,
		String album,
		String app,
		String source,
		String cover,
		boolean playing,
		long positionMs,
		long durationMs
	) {
		return new NowPlaying(
			title,
			artist,
			album,
			app,
			source,
			cover,
			playing,
			Math.max(0L, positionMs),
			Math.max(0L, durationMs),
			System.nanoTime(),
			positionMs
		);
	}

	public String artistLine() {
		return placeholder(artist) ? "" : artist.trim();
	}

	public String sourceLabel() {
		String raw = (nullToEmpty(app) + " " + nullToEmpty(source)).toLowerCase(Locale.ROOT);
		if (raw.contains("spotify")) {
			return "SPOTIFY";
		}
		if ("browser".equals(source) || containsAny(raw, YOUTUBE_MUSIC)) {
			return "YOUTUBE MUSIC";
		}
		if (raw.contains("youtube")) {
			return "YOUTUBE";
		}
		if (source != null && !source.isBlank() && !"windows".equals(source)) {
			return source.toUpperCase(Locale.ROOT);
		}
		return "MEDIA";
	}

	private static boolean containsAny(String text, String[] parts) {
		for (String part : parts) {
			if (text.contains(part)) {
				return true;
			}
		}
		return false;
	}

	public boolean youtubeMusic() {
		return "YOUTUBE MUSIC".equals(sourceLabel()) || containsAny(nullToEmpty(app).toLowerCase(Locale.ROOT), BROWSERS);
	}

	public long displayPositionMs() {
		if (!present()) {
			return 0L;
		}
		if ("spotify".equals(source)) {
			if (!playing || durationMs <= 0L) {
				return Math.max(0L, positionMs);
			}
			long elapsed = System.currentTimeMillis() - sampledAtNanos;
			return Math.min(durationMs, Math.max(0L, positionMs) + Math.max(0L, elapsed));
		}
		long extra = 0L;
		if (playing && sampledAtNanos > 0L) {
			extra = Math.max(0L, (System.nanoTime() - sampledAtNanos) / 1_000_000L);
		}
		long pos = Math.max(0L, positionMs) + extra;
		return durationMs > 0L ? Math.min(pos, durationMs) : pos;
	}

	public String clockLine() {
		return clock(displayPositionMs()) + "/" + (durationMs > 0L ? clock(durationMs) : "--:--");
	}

	public float progress() {
		if (durationMs <= 0L) {
			return playing && !"spotify".equals(source) ? 0.08f : 0f;
		}
		return Mth.clamp(displayPositionMs() / (float) durationMs, 0f, 1f);
	}

	public static String clock(long millis) {
		long total = Math.max(0L, millis) / 1000L;
		long s = total % 60L;
		return total / 60L + ":" + (s < 10 ? "0" : "") + s;
	}

	static boolean sameName(String left, String right) {
		String a = normalizeTitle(left);
		String b = normalizeTitle(right);
		return !a.isEmpty() && a.equals(b);
	}

	static boolean titlesClose(String left, String right) {
		String a = normalizeTitle(left);
		String b = normalizeTitle(right);
		if (a.isEmpty() || b.isEmpty()) {
			// Titles without a single Latin letter or digit.
			return left != null && right != null && !left.isBlank() && left.trim().equalsIgnoreCase(right.trim());
		}
		return a.contains(b) || b.contains(a);
	}

	static boolean placeholder(String value) {
		return value == null || value.isBlank() || PLACEHOLDERS.contains(value.trim().toLowerCase(Locale.ROOT));
	}

	/** The first real name that isn't just the album's. */
	private static String preferArtist(String album, String... people) {
		for (String value : people) {
			if (!placeholder(value) && !sameName(value, album)) {
				return value.trim();
			}
		}
		return "";
	}

	static String nullToEmpty(String value) {
		return value == null ? "" : value;
	}

	private static String normalizeTitle(String value) {
		if (value == null) {
			return "";
		}
		return value.toLowerCase(Locale.ROOT)
			.replaceAll("\\s+[\\-|]\\s+youtube music.*$", "")
			.replaceAll("\\s+[\\-|]\\s+spotify.*$", "")
			.replace(" • ", " ")
			.replaceAll("[^a-z0-9]+", " ")
			.trim();
	}

	/** "Title • Artist" taken apart; no artist when none of the separators is in it. */
	record Split(String title, String artist) {
		static Split of(String raw, String[] separators) {
			String title = nullToEmpty(raw).trim();
			for (String separator : separators) {
				int at = title.indexOf(separator);
				if (at > 0 && at + separator.length() < title.length()) {
					String left = title.substring(0, at).trim();
					String right = title.substring(at + separator.length()).trim();
					if (!placeholder(right) && !left.isBlank()) {
						return new Split(left, right);
					}
				}
			}
			return new Split(title, "");
		}
	}
}
