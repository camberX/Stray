package dev.stray.client.ui;

import dev.stray.client.config.StrayConfig;

public final class Anim {
	private Anim() {
	}

	public static float exp(float current, float target, float speed, float dt) {
		if (!StrayConfig.get().uiAnimations || Math.abs(target - current) < 0.003f) {
			return target;
		}
		return current + (target - current) * (1f - (float) Math.exp(-speed * dt));
	}

	public static int mix(int from, int to, float t) {
		t = StrayConfig.clamp(t, 0f, 1f);
		int out = 0;
		for (int shift = 0; shift <= 24; shift += 8) {
			out |= Math.round(((from >>> shift) & 0xFF) * (1f - t) + ((to >>> shift) & 0xFF) * t) << shift;
		}
		return out;
	}

	public static int fade(int color, float t) {
		return Theme.withAlpha(color, StrayConfig.clamp(Math.round((color >>> 24) * t), 0, 255));
	}
}
