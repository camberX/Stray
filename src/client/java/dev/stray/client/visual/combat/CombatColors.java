package dev.stray.client.visual.combat;

import dev.stray.client.ui.SignatureLook;

/** The colour a combat visual uses: the accent, or the one picked for it. */
public final class CombatColors {
	private CombatColors() {
	}

	public static int rgb(boolean accent, int picked) {
		return (accent || picked == 0 ? SignatureLook.accent() : picked) & 0xFFFFFF;
	}

	static int argb(int rgb, float alpha) {
		return Math.round(Math.clamp(alpha, 0f, 1f) * 255f) << 24 | rgb;
	}
}
