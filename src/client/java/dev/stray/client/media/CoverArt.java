package dev.stray.client.media;

import com.mojang.blaze3d.platform.NativeImage;
import dev.stray.Stray;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;

import javax.imageio.ImageIO;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Base64;

/**
 * Loads the current track's album art onto a dynamic GUI texture.
 * Uses a provided URL/path when the player exposes one, otherwise looks the
 * cover up from iTunes / Deezer / MusicBrainz using the title and artist.
 */
public final class CoverArt {
	private static final Identifier TEXTURE_ID = Stray.id("music_cover");
	private static final int MAX_BYTES = 2 * 1024 * 1024;
	private static final int MAX_EDGE = 256;
	private static final HttpClient HTTP = HttpClient.newBuilder()
		.followRedirects(HttpClient.Redirect.NORMAL)
		.connectTimeout(Duration.ofSeconds(6))
		.build();

	private static volatile String boundKey = "";
	private static volatile String lastCover = "";
	private static volatile String lastTitle = "";
	private static volatile String lastArtist = "";
	private static volatile String lastAlbum = "";
	private static volatile boolean ready;
	private static volatile boolean loading;
	private static volatile int texSize;
	private static volatile long lastTryNs;
	private static int generation;

	private CoverArt() {
	}

	public static void bind(NowPlaying track) {
		if (track == null || !track.present()) {
			if (!boundKey.isEmpty()) {
				remember("", "", "", "");
				loading = false;
				rebind("");
			}
			return;
		}
		String cover = track.hasCover() ? track.cover() : "";
		String title = track.title();
		String artist = NowPlaying.nullToEmpty(track.artist());
		String album = NowPlaying.nullToEmpty(track.album());
		long now = System.nanoTime();
		boolean settled = ready || loading || now - lastTryNs < 800_000_000L;
		if (settled && cover == lastCover && title == lastTitle && artist == lastArtist && album == lastAlbum) {
			return;
		}
		String key = bindKey(cover, title, artist, album);
		remember(cover, title, artist, album);
		if (!key.equals(boundKey)) {
			rebind(key);
		} else if (settled) {
			return;
		}
		lastTryNs = now;
		if (cover.startsWith("data:") && !cover.startsWith("data:image")) {
			loading = false;
			return;
		}
		loading = true;
		int gen = generation;
		Util.nonCriticalIoPool().execute(() -> {
			try {
				load(gen, cover, title, artist, album);
			} finally {
				if (gen == generation) {
					loading = false;
				}
			}
		});
	}

	private static void remember(String cover, String title, String artist, String album) {
		lastCover = cover;
		lastTitle = title;
		lastArtist = artist;
		lastAlbum = album;
	}

	/** Drops the picture on show; anything still loading for it is ignored. */
	private static void rebind(String key) {
		boundKey = key;
		ready = false;
		texSize = 0;
		generation++;
	}

	public static boolean ready() {
		return ready && texSize > 0;
	}

	public static Identifier id() {
		return TEXTURE_ID;
	}

	public static int size() {
		return texSize;
	}

	private static void load(int gen, String spec, String title, String artist, String album) {
		try {
			boolean catalog = !web(spec) && !spec.startsWith("data:") && !NowPlaying.placeholder(artist);
			if (catalog) {
				TrackLookup.ensure(title, artist, album);
			}
			byte[] bytes = readSpec(spec);
			if (!looksLikeImage(bytes) && catalog) {
				TrackLookup.Hit hit = TrackLookup.peek(title, album);
				if (hit.usable()) {
					bytes = readSpec(hit.cover());
				}
			}
			if (!looksLikeImage(bytes)) {
				return;
			}
			NativeImage image;
			try {
				image = decode(bytes);
			} catch (Exception exception) {
				Stray.LOGGER.debug("Cover art decode failed", exception);
				return;
			}
			NativeImage square = square(image);
			image.close();
			Minecraft.getInstance().execute(() -> {
				if (gen != generation) {
					square.close();
					return;
				}
				try {
					DynamicTexture texture = new DynamicTexture(() -> "stray-cover", square);
					Minecraft.getInstance().getTextureManager().register(TEXTURE_ID, texture);
					texSize = square.getWidth();
					ready = true;
				} catch (Exception exception) {
					square.close();
					ready = false;
					texSize = 0;
					Stray.LOGGER.debug("Cover art register failed", exception);
				}
			});
		} catch (Exception exception) {
			Stray.LOGGER.debug("Cover art load failed", exception);
		}
	}

	private static NativeImage decode(byte[] bytes) throws Exception {
		try {
			return NativeImage.read(bytes);
		} catch (Exception ignored) {
		}
		BufferedImage buf = ImageIO.read(new ByteArrayInputStream(bytes));
		if (buf == null) {
			throw new IllegalStateException("unreadable image");
		}
		BufferedImage argb = new BufferedImage(buf.getWidth(), buf.getHeight(), BufferedImage.TYPE_INT_ARGB);
		Graphics2D graphics = argb.createGraphics();
		graphics.drawImage(buf, 0, 0, null);
		graphics.dispose();
		ByteArrayOutputStream png = new ByteArrayOutputStream();
		if (!ImageIO.write(argb, "png", png)) {
			throw new IllegalStateException("png encode failed");
		}
		return NativeImage.read(png.toByteArray());
	}

	private static NativeImage square(NativeImage src) {
		NativeImage trimmed = trimBars(src);
		try {
			return fitSquare(trimmed);
		} finally {
			if (trimmed != src) {
				trimmed.close();
			}
		}
	}

	/**
	 * Drops uniform letterbox / pillarbox (YouTube thumbs, padded SMTC art)
	 * so the square crop is the artwork instead of black and gray bars.
	 */
	private static NativeImage trimBars(NativeImage src) {
		int width = src.getWidth();
		int height = src.getHeight();
		if (width < 16 || height < 16) {
			return src;
		}
		int x0 = 0;
		int y0 = 0;
		int x1 = width;
		int y1 = height;
		int maxX = Math.max(4, width * 2 / 5);
		int maxY = Math.max(4, height * 2 / 5);
		for (int pass = 0; pass < 3; pass++) {
			int before = x0 + y0 + (width - x1) + (height - y1);
			while (y0 < y1 - 12 && y0 < maxY && lineIsBar(src, true, y0, x0, x1)) {
				y0++;
			}
			while (y1 > y0 + 12 && (height - y1) < maxY && lineIsBar(src, true, y1 - 1, x0, x1)) {
				y1--;
			}
			while (x0 < x1 - 12 && x0 < maxX && lineIsBar(src, false, x0, y0, y1)) {
				x0++;
			}
			while (x1 > x0 + 12 && (width - x1) < maxX && lineIsBar(src, false, x1 - 1, y0, y1)) {
				x1--;
			}
			if (x0 + y0 + (width - x1) + (height - y1) == before) {
				break;
			}
		}
		if (x0 <= 1 && y0 <= 1 && x1 >= width - 1 && y1 >= height - 1) {
			return src;
		}
		int nw = x1 - x0;
		int nh = y1 - y0;
		NativeImage out = new NativeImage(nw, nh, false);
		src.resizeSubRectTo(x0, y0, nw, nh, out);
		return out;
	}

	/** Whether a row (or column) is one plain colour, between two columns (or rows) at least 12 apart. */
	private static boolean lineIsBar(NativeImage image, boolean horizontal, int index, int from, int to) {
		int step = Math.max(1, (to - from) / 48);
		int min = 255;
		int max = 0;
		int n = 0;
		long sum = 0L;
		for (int i = from; i < to; i += step) {
			int pixel = horizontal ? image.getPixel(i, index) : image.getPixel(index, i);
			int y = (((pixel >>> 16) & 255) + ((pixel >>> 8) & 255) + (pixel & 255)) / 3;
			min = Math.min(min, y);
			max = Math.max(max, y);
			sum += y;
			n++;
		}
		int range = max - min;
		return range <= 14 && (sum / n <= 32 || range <= 8);
	}

	private static NativeImage fitSquare(NativeImage src) {
		int width = src.getWidth();
		int height = src.getHeight();
		int side = Math.min(width, height);
		int sx = (width - side) / 2;
		int sy = (height - side) / 2;
		int dest = Math.min(MAX_EDGE, side);
		NativeImage out = new NativeImage(dest, dest, false);
		if (sx == 0 && sy == 0 && side == dest) {
			out.copyFrom(src);
		} else {
			src.resizeSubRectTo(sx, sy, side, side, out);
		}
		return out;
	}

	private static byte[] readSpec(String spec) {
		try {
			return spec.isBlank() ? new byte[0] : fetch(spec);
		} catch (Exception exception) {
			return new byte[0];
		}
	}

	private static boolean looksLikeImage(byte[] bytes) {
		// JPEG, PNG, GIF, BMP, RIFF (WebP)
		return bytes.length >= 24 && switch ((bytes[0] & 0xFF) << 8 | bytes[1] & 0xFF) {
			case 0xFFD8, 0x8950, 0x4749, 0x424D, 0x5249 -> true;
			default -> false;
		};
	}

	private static byte[] fetch(String spec) throws Exception {
		String value = expand(spec.trim());
		if (value.startsWith("//")) {
			value = "https:" + value;
		}
		if (value.startsWith("data:image")) {
			return decodeDataUrl(value);
		}
		if (web(value)) {
			return getBytes(value);
		}
		Path path = path(value);
		if (!Files.isRegularFile(path) || Files.size(path) > MAX_BYTES) {
			throw new IllegalStateException("Missing cover file");
		}
		return Files.readAllBytes(path);
	}

	private static boolean web(String spec) {
		return spec.startsWith("http://") || spec.startsWith("https://");
	}

	private static Path path(String spec) {
		return spec.regionMatches(true, 0, "file:", 0, 5) ? Path.of(URI.create(spec)) : Path.of(spec);
	}

	private static byte[] getBytes(String url) throws Exception {
		HttpResponse<InputStream> response = HTTP.send(imageRequest(url), HttpResponse.BodyHandlers.ofInputStream());
		if (response.statusCode() < 200 || response.statusCode() >= 300) {
			throw new IllegalStateException("HTTP " + response.statusCode());
		}
		byte[] body;
		try (InputStream in = response.body()) {
			body = in.readAllBytes();
		}
		if (body.length > MAX_BYTES) {
			throw new IllegalStateException("Cover too large");
		}
		return body;
	}

	private static HttpRequest imageRequest(String url) {
		HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create(url))
			.timeout(Duration.ofSeconds(8))
			.header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.6778.86 Safari/537.36")
			.header("Accept", "image/jpeg,image/png,image/webp,image/*,*/*")
			.GET();
		if (url.contains("googleusercontent") || url.contains("ytimg") || url.contains("ggpht")) {
			builder.header("Referer", "https://music.youtube.com/");
		}
		return builder.build();
	}

	private static byte[] decodeDataUrl(String value) {
		int comma = value.indexOf(',');
		if (comma < 0 || comma + 1 >= value.length()) {
			throw new IllegalArgumentException("Bad data URL");
		}
		byte[] bytes = Base64.getDecoder().decode(value.substring(comma + 1).replace("\n", "").replace("\r", ""));
		if (bytes.length > MAX_BYTES) {
			throw new IllegalArgumentException("Cover too large");
		}
		return bytes;
	}

	private static String expand(String url) {
		return preferJpeg(url.replace("{w}", "300").replace("{h}", "300").replace("{c}", "ffffff"));
	}

	/** Google's image servers send WebP unless the address asks for a JPEG. */
	static String preferJpeg(String url) {
		String value = url.trim();
		if (value.contains("googleusercontent") || value.contains("ggpht")) {
			value = value.replace("-rw", "-rj").replace(".webp", ".jpg").replaceAll("=w\\d+-h\\d+", "=w300-h300");
		}
		return value;
	}

	/** When a cover file was last changed, 0 for anything but a file. */
	private static long stamp(String spec) {
		if (spec.isBlank() || web(spec) || spec.startsWith("//") || spec.startsWith("data:")) {
			return 0L;
		}
		try {
			Path path = path(spec.trim());
			if (Files.isRegularFile(path)) {
				return Files.getLastModifiedTime(path).toMillis();
			}
		} catch (Exception ignored) {
		}
		return 0L;
	}

	private static String bindKey(String cover, String title, String artist, String album) {
		String coverId = cover.startsWith("data:") || cover.length() > 96 ? cover.length() + ":" + cover.hashCode() : cover;
		return coverId + "|" + title + "|" + artist + "|" + album + "|" + stamp(cover);
	}
}
