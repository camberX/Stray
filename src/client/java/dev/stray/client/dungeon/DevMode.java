package dev.stray.client.dungeon;

import dev.stray.client.location.SkyblockLocation;

/**
 * /stray debug dev: lets the F7 extras run outside a real Hypixel dungeon, so they can
 * be tried in singleplayer or on a private server. With it on, the custom terminal GUI
 * takes any window with a terminal's title and the F7 titles react anywhere.
 */
public final class DevMode {
	private static boolean on;

	private DevMode() {
	}

	public static boolean on() {
		return on;
	}

	/** In the boss room of a floor; with dev mode on anywhere counts. */
	public static boolean inBoss(int floor) {
		return on || SkyblockLocation.inDungeon && SkyblockLocation.inBoss && SkyblockLocation.dungeonFloor == floor;
	}

	public static void set(boolean value) {
		on = value;
	}
}
