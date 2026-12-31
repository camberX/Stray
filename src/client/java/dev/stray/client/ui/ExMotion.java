package dev.stray.client.ui;

import dev.stray.client.config.StrayConfig;

/** The "Reduce motion" setting. */
public final class ExMotion {
	private ExMotion() {
	}

	public static boolean reduced() {
		return StrayConfig.get().exReduceMotion;
	}
}
