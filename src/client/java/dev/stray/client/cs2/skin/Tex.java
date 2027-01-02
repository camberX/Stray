package dev.stray.client.cs2.skin;

/** Float RGBA image with bilinear sampling (wrapping or clamped). */
public final class Tex {
	public final int w;
	public final int h;
	public final float[] px;

	public Tex(int w, int h, float[] px) {
		this.w = w;
		this.h = h;
		this.px = px;
	}

	public void sample(float u, float v, boolean wrap, float[] out) {
		float x = u * w - 0.5f;
		float y = v * h - 0.5f;
		int x0 = (int) Math.floor(x);
		int y0 = (int) Math.floor(y);
		float fx = x - x0;
		float fy = y - y0;
		int left = inside(x0, w, wrap);
		int right = inside(x0 + 1, w, wrap);
		int upper = inside(y0, h, wrap) * w;
		int lower = inside(y0 + 1, h, wrap) * w;
		int a = (upper + left) * 4;
		int b = (upper + right) * 4;
		int c = (lower + left) * 4;
		int d = (lower + right) * 4;
		for (int k = 0; k < 4; k++) {
			float top = px[a + k] + (px[b + k] - px[a + k]) * fx;
			float bot = px[c + k] + (px[d + k] - px[c + k]) * fx;
			out[k] = top + (bot - top) * fy;
		}
	}

	private static int inside(int i, int size, boolean wrap) {
		return wrap ? Math.floorMod(i, size) : Math.max(0, Math.min(size - 1, i));
	}
}
