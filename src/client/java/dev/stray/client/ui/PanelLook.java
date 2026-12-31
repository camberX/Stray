package dev.stray.client.ui;

import dev.stray.client.config.StrayConfig;

/**
 * The Panels look: pure neutral greys with no tint (like Minecraft's own dark screens), small
 * corners, a one-pixel edge, white for what is on and the theme accent for marks and counts.
 */
public final class PanelLook {
	private PanelLook() {
	}

	/** Two ARGB colours mixed, alpha included. */
	public static int lerp(int a, int b, float t) {
		t = StrayConfig.clamp(t, 0f, 1f);
		int out = 0;
		for (int shift = 0; shift <= 24; shift += 8) {
			int x = (a >>> shift) & 0xFF;
			int y = (b >>> shift) & 0xFF;
			out |= Math.round(x + (y - x) * t) << shift;
		}
		return out;
	}
}
