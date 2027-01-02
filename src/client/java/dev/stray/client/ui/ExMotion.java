package dev.stray.client.ui;

import dev.stray.client.config.StrayConfig;


/**
 * Material 3 Expressive motion: springs advanced by real time (not per frame, so they look
 * the same at 60 and 1000 FPS), the motion scheme's spring tokens, and the pointer's press
 * for ripples and pressed shapes. Display only: it reads the local mouse button, nothing else.
 */
public final class ExMotion {
	private static final class State {
	}

	private ExMotion() {
	}

	public static boolean reduced() {
		StrayConfig config = StrayConfig.get();
		return config == null || config.exReduceMotion;
	}

}
