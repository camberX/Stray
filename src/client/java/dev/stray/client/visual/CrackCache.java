package dev.stray.client.visual;

import dev.stray.Stray;
import net.minecraft.resources.Identifier;

import java.util.Random;

/**
 * Space cracks' pattern, worked out once instead of a 27-cell search every pixel every frame:
 * a tiling texture of the distance to the nearest crack line (the border between random cells,
 * second-nearest minus nearest point), read by each face's own coordinates. 18 cells across,
 * which at the shader's scale is about 16 blocks before it repeats. Stored as a distance so it
 * stays sharp when filtered. Built on a background thread; the shader works it out live until then.
 */
final class CrackCache {
	static final Identifier TEXTURE = Stray.id("space_cracks");
	/** Cells across the texture (it tiles), and the edge value stored (0..MAX_EDGE). */
	private static final int CELLS = 18;
	private static final float MAX_EDGE = 0.5f;
	private static final int SIZE = 1024;

	private static final SpaceTexture CACHE = new SpaceTexture(TEXTURE, "cracks", SIZE, CrackCache::build, "crack pattern", "crack", "cracks stay live");

	private CrackCache() {
	}

	/** True once the texture is on the GPU; starts building it on first call. */
	static boolean ready() {
		return CACHE.ready();
	}

	private static int[] build() {
		// One random point per cell, wrapping round so the texture tiles.
		float[] px = new float[CELLS * CELLS];
		float[] py = new float[CELLS * CELLS];
		Random random = new Random(0x5EED_C2AC4L);
		for (int i = 0; i < CELLS * CELLS; i++) {
			px[i] = random.nextFloat();
			py[i] = random.nextFloat();
		}
		int[] out = new int[SIZE * SIZE];
		for (int y = 0; y < SIZE; y++) {
			float fy = (y + 0.5f) / SIZE * CELLS;
			int cy = (int) Math.floor(fy);
			for (int x = 0; x < SIZE; x++) {
				float fx = (x + 0.5f) / SIZE * CELLS;
				int cx = (int) Math.floor(fx);
				float d1 = 64f;
				float d2 = 64f;
				for (int oy = -1; oy <= 1; oy++) {
					for (int ox = -1; ox <= 1; ox++) {
						int cell = Math.floorMod(cy + oy, CELLS) * CELLS + Math.floorMod(cx + ox, CELLS);
						float ax = cx + ox + px[cell] - fx;
						float ay = cy + oy + py[cell] - fy;
						float d = ax * ax + ay * ay;
						if (d < d1) {
							d2 = d1;
							d1 = d;
						} else if (d < d2) {
							d2 = d;
						}
					}
				}
				float edge = (float) (Math.sqrt(d2) - Math.sqrt(d1));
				int v = SpaceTexture.channel(edge / MAX_EDGE);
				out[y * SIZE + x] = 0xFF000000 | v << 16 | v << 8 | v;
			}
		}
		return out;
	}
}
