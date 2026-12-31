package dev.stray.client.mining.fx;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Stream;
import javax.imageio.ImageIO;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.world.phys.Vec3;

/**
 * Ported from Kamie's GlassAddons (MIT, see assets/stray/mining_fx/LICENSE-GlassAddons.txt).
 *
 * Your own coin / gem pictures: folders in config/stray/mining-fx/texturepacks with coin.png, gem.png, gem_ruby.png, ...
 * Each picture is shrunk to a small pixel-art sprite (Detail setting, 8-32 pixels) and drawn as a flat sprite that
 * faces you and flips around like a spinning coin.
 */
public final class CustomTextures {
	private CustomTextures() {}

	public static final Path DIR = FabricLoader.getInstance().getConfigDir().resolve("stray").resolve("mining-fx").resolve("texturepacks");
	public static final String[] EXTENSIONS = {"png", "jpg", "jpeg", "gif", "bmp"};

	/** Every picture name a pack can use, with what it's for. */
	public static final String[][] NAMES = buildNames();

	private static String[][] buildNames() {
		List<String[]> n = new ArrayList<>();
		n.add(new String[] {"coin", "the coins"});
		n.add(new String[] {"gem", "every gem (tinted in the gemstone's color: draw it white / gray)"});
		for (String t : GemModels.GEM_TYPES) {
			String lower = t.toLowerCase(Locale.ROOT);
			n.add(new String[] {"gem_" + lower, t + " gems (used as they are, not tinted)"});
		}
		return n.toArray(String[][]::new);
	}

	public record Pack(String name, Map<String, Path> files, List<String> unknown) {}

	/** A picture as rows of same-colored pixel runs: {x0, x1 (exclusive), y, argb} each. */
	public static final class Sprite {
		final int w, h;
		final int[] runs;
		/** Same runs with the coin hue applied (cached for one hue). */
		private int[] shifted;
		private int shiftedHue = -1;

		Sprite(int w, int h, int[] runs) {
			this.w = w;
			this.h = h;
			this.runs = runs;
		}

		public int quads() {
			return runs.length / 4;
		}

		int[] hued(int hue) {
			if (hue % 360 == 0) return runs;
			if (shiftedHue != hue) {
				int[] r = runs.clone();
				for (int i = 3; i < r.length; i += 4) {
					r[i] = (r[i] & 0xFF000000) | GemModels.hueShift(r[i] & 0xFFFFFF, hue);
				}
				shifted = r;
				shiftedHue = hue;
			}
			return shifted;
		}
	}

	private static volatile List<Pack> packs = List.of();
	private static final Map<String, Sprite> CACHE = new HashMap<>();
	private static final Map<Path, String> ERRORS = new HashMap<>();

	// ---------------------------------------------------------------- packs

	public static void reload() {
		try {
			Files.createDirectories(DIR);
			Path readme = DIR.resolve("README.txt");
			if (!Files.exists(readme)) Files.writeString(readme, readme());
		} catch (IOException e) {
			dev.stray.Stray.LOGGER.warn("Could not create {}", DIR, e);
		}
		List<Pack> found = new ArrayList<>();
		try (Stream<Path> dirs = Files.list(DIR)) {
			for (Path d : dirs.filter(Files::isDirectory).sorted(Comparator.comparing(p -> p.getFileName().toString().toLowerCase(Locale.ROOT))).toList()) {
				Pack p = scan(d);
				if (!p.files().isEmpty() || !p.unknown().isEmpty()) found.add(p);
			}
		} catch (IOException e) {
			dev.stray.Stray.LOGGER.warn("Could not read {}", DIR, e);
		}
		packs = List.copyOf(found);
		CACHE.clear();
		ERRORS.clear();
	}

	private static Pack scan(Path dir) throws IOException {
		Map<String, Path> files = new LinkedHashMap<>();
		List<String> unknown = new ArrayList<>();
		try (Stream<Path> list = Files.list(dir)) {
			for (Path f : list.filter(Files::isRegularFile).sorted().toList()) {
				String file = f.getFileName().toString();
				int dot = file.lastIndexOf('.');
				if (dot <= 0) continue;
				String base = file.substring(0, dot).toLowerCase(Locale.ROOT).trim();
				String ext = file.substring(dot + 1).toLowerCase(Locale.ROOT);
				boolean known = false;
				if (List.of(EXTENSIONS).contains(ext)) {
					for (String[] n : NAMES) {
						if (n[0].equals(base)) {
							files.putIfAbsent(base, f);
							known = true;
						}
					}
				}
				if (!known && !file.equalsIgnoreCase("readme.txt")) unknown.add(file);
			}
		}
		return new Pack(dir.getFileName().toString(), files, unknown);
	}

	public static List<Pack> packs() {
		return packs;
	}

	public static Pack find(String name) {
		if (name == null || name.isEmpty()) return null;
		for (Pack p : packs) if (p.name().equals(name)) return p;
		return null;
	}

	public static String[] names() {
		return packs.stream().map(Pack::name).toArray(String[]::new);
	}

	public static String error(Path file) {
		return ERRORS.get(file);
	}

	// ---------------------------------------------------------------- sprites

	/** The selected pack's coin, or null to draw the normal coins. */
	public static Sprite coin() {
		return sprite("coin");
	}

	/** Gem sprite for a gemstone type: [0] = sprite, tinted = whether to tint it in the gem color. */
	public static Sprite gem(String type) {
		Sprite s = type == null ? null : sprite("gem_" + type.toLowerCase(Locale.ROOT));
		return s != null ? s : sprite("gem");
	}

	public static boolean gemTinted(String type) {
		return type == null || sprite("gem_" + type.toLowerCase(Locale.ROOT)) == null;
	}

	private static Sprite sprite(String name) {
		Pack p = find(FxConfig.get().texturePack);
		if (p == null) return null;
		Path f = p.files().get(name);
		if (f == null || ERRORS.containsKey(f)) return null;
		int detail = FxConfig.get().textureDetail;
		String key = f + "|" + detail;
		Sprite s = CACHE.get(key);
		if (s == null) {
			try {
				s = load(f, detail);
				CACHE.put(key, s);
			} catch (Exception e) {
				ERRORS.put(f, e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage());
				dev.stray.Stray.LOGGER.warn("Mining effects: could not read picture {}: {}", f, e.toString());
				return null;
			}
		}
		return s;
	}

	/** For tests and the menu: loads a picture now. */
	public static Sprite load(Path f, int detail) throws IOException {
		if (Files.size(f) > 32L * 1024 * 1024) throw new IOException("file is too big (over 32 MB)");
		BufferedImage img = ImageIO.read(f.toFile());
		if (img == null) throw new IOException("not a picture this game can read");
		return fromImage(img, detail);
	}

	static Sprite fromImage(BufferedImage img, int detail) {
		int sw = img.getWidth(), sh = img.getHeight();
		// Crop away empty (transparent) borders so the picture fills the sprite.
		int minX = sw, minY = sh, maxX = -1, maxY = -1;
		for (int y = 0; y < sh; y++) {
			for (int x = 0; x < sw; x++) {
				if ((img.getRGB(x, y) >>> 24) >= 24) {
					minX = Math.min(minX, x);
					maxX = Math.max(maxX, x);
					minY = Math.min(minY, y);
					maxY = Math.max(maxY, y);
				}
			}
		}
		if (maxX < 0) return new Sprite(1, 1, new int[0]);
		int cw = maxX - minX + 1, ch = maxY - minY + 1;
		double k = Math.min(1.0, detail / (double) Math.max(cw, ch));
		int w = Math.max(1, (int) Math.round(cw * k)), h = Math.max(1, (int) Math.round(ch * k));
		int[] px = new int[w * h];
		for (int ty = 0; ty < h; ty++) {
			for (int tx = 0; tx < w; tx++) {
				// Average the source pixels under this one (alpha-weighted).
				int x0 = minX + tx * cw / w, x1 = Math.max(x0 + 1, minX + (tx + 1) * cw / w);
				int y0 = minY + ty * ch / h, y1 = Math.max(y0 + 1, minY + (ty + 1) * ch / h);
				long a = 0, r = 0, g = 0, b = 0, n = 0;
				for (int y = y0; y < y1; y++) {
					for (int x = x0; x < x1; x++) {
						int c = img.getRGB(x, y);
						int al = c >>> 24;
						a += al;
						r += (long) ((c >> 16) & 0xFF) * al;
						g += (long) ((c >> 8) & 0xFF) * al;
						b += (long) (c & 0xFF) * al;
						n++;
					}
				}
				int alpha = (int) (a / n);
				if (alpha < 40 || a == 0) continue;
				alpha = alpha >= 200 ? 255 : alpha;
				// Round colors a little so neighboring pixels merge into fewer quads.
				int rr = (int) (r / a) & 0xF8, gg = (int) (g / a) & 0xF8, bb = (int) (b / a) & 0xF8;
				px[ty * w + tx] = (alpha << 24) | (rr << 16) | (gg << 8) | bb;
			}
		}
		List<Integer> runs = new ArrayList<>();
		for (int y = 0; y < h; y++) {
			int x = 0;
			while (x < w) {
				int c = px[y * w + x];
				int e = x + 1;
				while (e < w && px[y * w + e] == c) e++;
				if (c != 0) {
					runs.add(x);
					runs.add(e);
					runs.add(y);
					runs.add(c);
				}
				x = e;
			}
		}
		return new Sprite(w, h, runs.stream().mapToInt(Integer::intValue).toArray());
	}

	/**
	 * Draws a sprite standing upright at p, facing the camera, flipping around its vertical axis as spin turns
	 * (like a spinning coin).
	 *
	 * @param height world height of the sprite
	 * @param hue hue shift in degrees (coins), 0 = as drawn
	 * @param tint multiply colors by this (gems; 0xFFFFFF = as drawn)
	 * @param alpha 0..255
	 */
	public static void draw(Sprite s, Vec3 p, double height, double spin, Vec3 cam, int hue, int tint, int alpha) {
		if (s.runs.length == 0 || alpha <= 4 || height <= 0) return;
		double tx = cam.x - p.x, tz = cam.z - p.z;
		double len = Math.sqrt(tx * tx + tz * tz);
		if (len < 1e-4) return;
		Vec3 right = new Vec3(tz / len, 0, -tx / len);
		double flip = Math.cos(spin);
		boolean mirror = flip < 0;
		double fx = Math.max(0.08, Math.abs(flip));
		double shade = 0.7 + 0.3 * fx; // a bit darker when seen edge-on
		double px = height / s.h;
		int[] runs = s.hued(hue);
		for (int i = 0; i < runs.length; i += 4) {
			int a = mirror ? s.w - runs[i + 1] : runs[i], b = mirror ? s.w - runs[i] : runs[i + 1];
			double u0 = (a - s.w / 2.0) * px * fx, u1 = (b - s.w / 2.0) * px * fx;
			double v0 = (s.h / 2.0 - runs[i + 2]) * px, v1 = v0 - px;
			int c = runs[i + 3];
			int rgb = c & 0xFFFFFF;
			if (tint != 0xFFFFFF) rgb = multiply(rgb, tint);
			rgb = GemModels.scale(rgb, shade);
			int al = (int) ((c >>> 24) * alpha / 255.0);
			if (al <= 4) continue;
			Vec3 tl = p.add(right.scale(u0)).add(0, v0, 0), tr = p.add(right.scale(u1)).add(0, v0, 0);
			Vec3 br = p.add(right.scale(u1)).add(0, v1, 0), bl = p.add(right.scale(u0)).add(0, v1, 0);
			Gizmos.rect(tl, tr, br, bl, GizmoStyle.fill((al << 24) | rgb));
		}
	}

	private static int multiply(int a, int b) {
		int r = ((a >> 16) & 0xFF) * ((b >> 16) & 0xFF) / 255;
		int g = ((a >> 8) & 0xFF) * ((b >> 8) & 0xFF) / 255;
		int bl = (a & 0xFF) * (b & 0xFF) / 255;
		return (r << 16) | (g << 8) | bl;
	}

	public static String readme() {
		StringBuilder sb = new StringBuilder();
		sb.append("Stray mining effects - custom coin / gem pictures\n");
		sb.append("=========================================\n\n");
		sb.append("Make a folder in here (its name is the pack's name), put pictures in it, then pick the pack in\n");
		sb.append("the Stray menu (Mining, Pristine procs). Press \"Reload packs\" after adding or changing files.\n\n");
		sb.append("Supported: .png (best, keeps transparency), .jpg, .gif, .bmp.\n");
		sb.append("Pictures are shrunk to small pixel art (Detail setting, 8-32 pixels), so simple, bold pictures\n");
		sb.append("with a transparent background look best. Empty borders are cut off automatically.\n\n");
		sb.append("File names:\n");
		for (String[] n : NAMES) sb.append(String.format(Locale.ROOT, "  %-16s %s%n", n[0], n[1]));
		sb.append("\nAnything missing keeps the normal 3D coin / gem.\n\n");
		sb.append("Example:\n  texturepacks/\n    Emerald Coins/\n      coin.png\n      gem.png\n      gem_ruby.png\n");
		return sb.toString();
	}
}
