package dev.stray.client.render;


public final class HotbarHudRenderer {
	private static final int SLOT = 18;
	private static final int GAP = 2;
	private static final int PAD = 4;
	private static final int COLS = 9;
	public static final float HEIGHT = PAD * 2 + SLOT;
	public static final float WIDTH = PAD * 2 + COLS * SLOT + (COLS - 1) * GAP;

	private HotbarHudRenderer() {
	}

	public static float drawWidth() {
		return WIDTH;
	}

}
