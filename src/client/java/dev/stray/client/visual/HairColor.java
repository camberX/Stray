package dev.stray.client.visual;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/** The color on top of a skin's head: hair for most skins, the hat for the others. */
final class HairColor {
	private static final int FALLBACK = 0x4A3626;
	/** By texture, not by name: a new Stray skin keeps the name of the old one. */
	private static final Map<AbstractTexture, Integer> FOUND = new WeakHashMap<>();

	private HairColor() {
	}

	/** Render thread only. */
	static int of(Identifier skin) {
		AbstractTexture texture = Minecraft.getInstance().getTextureManager().getTexture(skin);
		Integer known = FOUND.get(texture);
		if (known != null) {
			return known;
		}
		int color = FALLBACK;
		try {
			if (texture instanceof DynamicTexture dynamic) {
				if (dynamic.getPixels() == null) {
					return FALLBACK;
				}
				color = read(dynamic.getPixels());
			} else {
				var resource = Minecraft.getInstance().getResourceManager().getResource(skin);
				if (resource.isEmpty()) {
					// Still downloading.
					return FALLBACK;
				}
				try (InputStream in = resource.get().open(); NativeImage image = NativeImage.read(in)) {
					color = read(image);
				}
			}
		} catch (Exception e) {
			dev.stray.Stray.LOGGER.debug("Hair color of {}", skin, e);
		}
		FOUND.put(texture, color);
		return color;
	}

	private static int read(NativeImage skin) {
		int unit = Math.max(1, skin.getWidth() / 64);
		List<int[]> pixels = new ArrayList<>();
		// Top of the head, then the two highest rows around it; the hat layer covers the skin below.
		for (int y = 0; y < 8; y++) {
			for (int x = 8; x < 16; x++) {
				sample(skin, x * unit, y * unit, unit, pixels);
			}
		}
		for (int y = 8; y < 10; y++) {
			for (int x = 0; x < 32; x++) {
				sample(skin, x * unit, y * unit, unit, pixels);
			}
		}
		if (pixels.isEmpty()) {
			return FALLBACK;
		}
		// Average of the half that is closest to the average, so a bow or an ear doesn't tint it.
		int[] mean = mean(pixels);
		pixels.sort(Comparator.comparingInt(p -> Math.abs(p[0] - mean[0]) + Math.abs(p[1] - mean[1]) + Math.abs(p[2] - mean[2])));
		int[] hair = mean(pixels.subList(0, (pixels.size() + 1) / 2));
		return hair[0] << 16 | hair[1] << 8 | hair[2];
	}

	private static void sample(NativeImage skin, int x, int y, int unit, List<int[]> out) {
		int hat = skin.getPixel(x + 32 * unit, y);
		int color = hat >>> 24 > 127 ? hat : skin.getPixel(x, y);
		if (color >>> 24 > 127) {
			out.add(new int[] {color >> 16 & 0xFF, color >> 8 & 0xFF, color & 0xFF});
		}
	}

	private static int[] mean(List<int[]> pixels) {
		int[] sum = new int[3];
		for (int[] p : pixels) {
			for (int c = 0; c < 3; c++) {
				sum[c] += p[c];
			}
		}
		for (int c = 0; c < 3; c++) {
			sum[c] /= pixels.size();
		}
		return sum;
	}
}
