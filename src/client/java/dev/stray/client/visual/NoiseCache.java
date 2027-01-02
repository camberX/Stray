package dev.stray.client.visual;

import dev.stray.Stray;
import net.minecraft.resources.Identifier;

import java.util.Random;

/**
 * Space roof's noise as a small tiling texture, so the shaders read 3D value noise with one
 * filtered lookup instead of hashing 8 corners per pixel. Red holds a random value per texel;
 * green the same values moved by (37, 17), the next layer up in the shader's noise
 * ({@code valueNoise}: layer z sits at xy + (37, 17) * z). 256 by 256, made once on first use.
 */
final class NoiseCache {
	static final Identifier TEXTURE = Stray.id("space_noise");
	private static final int SIZE = 256;
	private static boolean made;
	private static boolean ok;

	private NoiseCache() {
	}

	/** Makes the texture the first time (render thread); true once it's there. */
	static boolean ready() {
		if (made) {
			return ok;
		}
		made = true;
		try {
			int[] r = new int[SIZE * SIZE];
			Random random = new Random(0x5EED_0153L);
			for (int i = 0; i < r.length; i++) {
				r[i] = random.nextInt(256);
			}
			int[] pixels = new int[SIZE * SIZE];
			for (int y = 0; y < SIZE; y++) {
				for (int x = 0; x < SIZE; x++) {
					int g = r[((y + 17) & (SIZE - 1)) * SIZE + ((x + 37) & (SIZE - 1))];
					pixels[y * SIZE + x] = 0xFF000000 | r[y * SIZE + x] << 16 | g << 8;
				}
			}
			SpaceTexture.upload(TEXTURE, "noise", SIZE, pixels);
			ok = true;
		} catch (RuntimeException e) {
			Stray.LOGGER.warn("Space roof: noise texture failed", e);
		}
		return ok;
	}
}
