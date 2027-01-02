package dev.stray.client.ui;


/**
 * The Panels look: pure neutral greys with no tint (like Minecraft's own dark screens), small
 * corners, a one-pixel edge, white for what is on and the theme accent for marks and counts.
 */
public final class PanelLook {
	public static final int EDGE = 0xFF2E2E2E;
	public static final int WHITE = 0xFFFFFFFF;
	public static final float RADIUS = 6f;

	private PanelLook() {
	}

	/** Two ARGB colours mixed, alpha included. */
	public static int lerp(int a, int b, float t) {
		t = Math.max(0f, Math.min(1f, t));
		int out = 0;
		for (int shift = 0; shift <= 24; shift += 8) {
			int x = (a >>> shift) & 0xFF;
			int y = (b >>> shift) & 0xFF;
			out |= Math.round(x + (y - x) * t) << shift;
		}
		return out;
	}

}
