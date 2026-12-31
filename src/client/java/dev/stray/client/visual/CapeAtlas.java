package dev.stray.client.visual;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.util.Mth;

/**
 * Minecraft's cape model is a 10×16×1 box authored for a 64×32 atlas
 * ({@code LayerDefinition} 64×64 with V texture scale 0.5).
 * Uploading a raw photo (for example 352×272) makes the model sample a thin
 * crop of the top-left, which looks like stretched bands.
 *
 * Vanilla / OptiFine templates (64×32 and integer 2:1 scales) are kept as-is.
 * Any other PNG is fitted into the front and back 10×16 slots.
 */
final class CapeAtlas {
	static final int LAYOUT_W = 64;
	static final int LAYOUT_H = 32;
	static final int FACE_U = 12;
	static final int FACE_V = 1;
	static final int FACE_W = 10;
	static final int FACE_H = 16;
	/** 64x: a 640x1024 face (4096x2048 atlas). */
	static final int MAX_SCALE = 64;

	private CapeAtlas() {
	}

	static boolean isVanillaLayout(int width, int height) {
		return width >= LAYOUT_W && height >= LAYOUT_H
			&& width % LAYOUT_W == 0 && height % LAYOUT_H == 0
			&& width / LAYOUT_W == height / LAYOUT_H;
	}

	/**
	 * Takes ownership of {@code src}. Returns a texture the cape model can sample.
	 */
	static NativeImage toAtlas(NativeImage src) {
		if (isVanillaLayout(src.getWidth(), src.getHeight())) {
			return src;
		}
		try {
			return bake(src, null, MAX_SCALE);
		} finally {
			src.close();
		}
	}

	/** The scale the source's detail asks for (the cropped part when cropped), at most {@code maxScale}. */
	static int wantedScale(NativeImage src, CapeCrop crop, int maxScale) {
		int w = Math.round(src.getWidth() * (crop == null ? 1f : crop.w));
		int h = Math.round(src.getHeight() * (crop == null ? 1f : crop.h));
		// Round up so the face never has fewer pixels than the picture it shows.
		int needed = Math.max((w + FACE_W - 1) / FACE_W, (h + FACE_H - 1) / FACE_H);
		return Math.min(maxScale, Math.max(4, needed));
	}

	/** Keeps {@code src} open and never goes above {@code maxScale}, so the caller can bake again smaller. */
	static NativeImage bake(NativeImage src, CapeCrop crop, int maxScale) {
		int scale = wantedScale(src, crop, maxScale);
		NativeImage atlas = new NativeImage(LAYOUT_W * scale, LAYOUT_H * scale, false);
		try {
			atlas.fillRect(0, 0, atlas.getWidth(), atlas.getHeight(), 0xFF000000);
			int fw = FACE_W * scale;
			int fh = FACE_H * scale;
			if (crop != null) {
				paintFaceCrop(src, atlas, scale, fw, fh, crop);
			} else {
				paintFace(src, atlas, scale, fw, fh, averageBorder(src));
			}
			atlas.copyRect(scale, scale, (FACE_U - 1) * scale, 0, fw, fh, false, false);
			paintEdges(atlas, scale);
			return atlas;
		} catch (RuntimeException | Error exception) {
			atlas.close();
			throw exception;
		}
	}

	private static void paintFace(NativeImage src, NativeImage atlas, int at, int dw, int dh, int pad) {
		int sw = src.getWidth();
		int sh = src.getHeight();
		float fit = Math.min(dw / (float) sw, dh / (float) sh);
		float rw = sw * fit;
		float rh = sh * fit;
		float ox = at + (dw - rw) * 0.5f;
		float oy = at + (dh - rh) * 0.5f;
		boolean bilinear = fit < 1.0f;
		for (int y = 0; y < dh; y++) {
			for (int x = 0; x < dw; x++) {
				float px = at + x + 0.5f;
				float py = at + y + 0.5f;
				if (px < ox || py < oy || px >= ox + rw || py >= oy + rh) {
					atlas.setPixel(at + x, at + y, pad);
					continue;
				}
				float sx = (px - ox) / fit - 0.5f;
				float sy = (py - oy) / fit - 0.5f;
				atlas.setPixel(at + x, at + y, sample(src, sx, sy, bilinear));
			}
		}
	}

	private static void paintFaceCrop(NativeImage src, NativeImage atlas, int at, int dw, int dh, CapeCrop crop) {
		float x0 = crop.x * src.getWidth();
		float y0 = crop.y * src.getHeight();
		float cw = crop.w * src.getWidth();
		float ch = crop.h * src.getHeight();
		boolean bilinear = cw > dw || ch > dh;
		for (int y = 0; y < dh; y++) {
			for (int x = 0; x < dw; x++) {
				float sx = x0 + (x + 0.5f) / dw * cw - 0.5f;
				float sy = y0 + (y + 0.5f) / dh * ch - 0.5f;
				atlas.setPixel(at + x, at + y, sample(src, sx, sy, bilinear));
			}
		}
	}

	static void paintEdges(NativeImage atlas, int scale) {
		int fw = FACE_W * scale;
		int fh = FACE_H * scale;
		for (int y = 0; y < fh; y++) {
			int left = atlas.getPixel(scale, scale + y);
			int right = atlas.getPixel(scale + fw - 1, scale + y);
			for (int x = 0; x < scale; x++) {
				atlas.setPixel(x, scale + y, left);
				atlas.setPixel(11 * scale + x, scale + y, right);
			}
		}
		for (int x = 0; x < fw; x++) {
			int top = atlas.getPixel(scale + x, scale);
			int bottom = atlas.getPixel(scale + x, scale + fh - 1);
			for (int y = 0; y < scale; y++) {
				atlas.setPixel(scale + x, y, top);
				atlas.setPixel(11 * scale + x, y, bottom);
			}
		}
	}

	private static int averageBorder(NativeImage src) {
		int w = src.getWidth();
		int h = src.getHeight();
		long[] sum = new long[3];
		for (int x = 0; x < w; x++) {
			add(sum, src.getPixel(x, 0));
			add(sum, src.getPixel(x, h - 1));
		}
		for (int y = 1; y < h - 1; y++) {
			add(sum, src.getPixel(0, y));
			add(sum, src.getPixel(w - 1, y));
		}
		int n = 2 * (w + Math.max(0, h - 2));
		return 0xFF000000 | ((int) (sum[0] / n) << 16) | ((int) (sum[1] / n) << 8) | (int) (sum[2] / n);
	}

	private static void add(long[] sum, int color) {
		sum[0] += (color >>> 16) & 255;
		sum[1] += (color >>> 8) & 255;
		sum[2] += color & 255;
	}

	private static int sample(NativeImage src, float x, float y, boolean bilinear) {
		int maxX = src.getWidth() - 1;
		int maxY = src.getHeight() - 1;
		if (!bilinear) {
			return src.getPixel(Mth.clamp((int) Math.floor(x + 0.5f), 0, maxX), Mth.clamp((int) Math.floor(y + 0.5f), 0, maxY)) | 0xFF000000;
		}
		int x0 = Mth.clamp((int) Math.floor(x), 0, maxX);
		int y0 = Mth.clamp((int) Math.floor(y), 0, maxY);
		int x1 = Math.min(x0 + 1, maxX);
		int y1 = Math.min(y0 + 1, maxY);
		float tx = x - (float) Math.floor(x);
		float ty = y - (float) Math.floor(y);
		int c00 = src.getPixel(x0, y0);
		int c10 = src.getPixel(x1, y0);
		int c01 = src.getPixel(x0, y1);
		int c11 = src.getPixel(x1, y1);
		return mix(mix(c00, c10, tx), mix(c01, c11, tx), ty);
	}

	private static int mix(int a, int b, float t) {
		t = t < 0f ? 0f : Math.min(1f, t);
		return 0xFF000000 | mixChannel(a, b, t, 16) | mixChannel(a, b, t, 8) | mixChannel(a, b, t, 0);
	}

	private static int mixChannel(int a, int b, float t, int shift) {
		int from = (a >>> shift) & 255;
		int to = (b >>> shift) & 255;
		return Math.round(from + (to - from) * t) << shift;
	}
}
