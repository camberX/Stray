package dev.stray.client.render;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import net.minecraft.client.renderer.texture.DynamicTexture;

import java.util.Random;

/** What every molten haze moves by: a noise picture and the time. */
final class HazeNoise {
	private static final int NOISE = 256;
	/** The haze starts over after an hour, so its time stays exact as a float. */
	private static final long LOOP_MS = 3_600_000L;
	private static DynamicTexture noise;

	private HazeNoise() {
	}

	/** Seconds the haze has been moving. */
	static float time() {
		return (System.nanoTime() / 1_000_000L % LOOP_MS) / 1000f;
	}

	/**
	 * Random values for the haze. Green is red moved by (37, 239), blue and alpha the same again:
	 * one lookup then reads two neighbouring layers, which makes a flat picture work as 3D noise.
	 */
	static GpuTextureView texture() {
		if (noise == null) {
			byte[] red = new byte[NOISE * NOISE];
			byte[] blue = new byte[NOISE * NOISE];
			Random random = new Random(7L);
			random.nextBytes(red);
			random.nextBytes(blue);
			NativeImage image = new NativeImage(NOISE, NOISE, false);
			for (int y = 0; y < NOISE; y++) {
				for (int x = 0; x < NOISE; x++) {
					int at = y * NOISE + x;
					int next = (y + 239) % NOISE * NOISE + (x + 37) % NOISE;
					image.setPixel(x, y, (blue[next] & 255) << 24 | (red[at] & 255) << 16 | (red[next] & 255) << 8 | blue[at] & 255);
				}
			}
			noise = new DynamicTexture(() -> "stray box haze", image);
		}
		return noise.getTextureView();
	}
}
