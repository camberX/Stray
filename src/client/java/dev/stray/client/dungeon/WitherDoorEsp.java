package dev.stray.client.dungeon;

import dev.stray.client.config.StrayConfig;
import dev.stray.client.dungeon.map.DoorTile;
import dev.stray.client.dungeon.map.DoorType;
import dev.stray.client.dungeon.map.DungeonTree;
import dev.stray.client.dungeon.map.RoomState;
import dev.stray.client.dungeon.map.Scanner;
import dev.stray.client.location.SkyblockLocation;
import dev.stray.client.render.GlowBox;
import net.minecraft.world.phys.AABB;

import java.util.List;
import java.util.regex.Pattern;

/**
 * Boxes on the closed wither and blood doors, in one colour until your team has the key and in
 * another once it does. Which doors to show and the key lines follow NoammAddons' Door ESP
 * (used with noamm's permission). Visual only.
 */
public final class WitherDoorEsp {
	private static final Pattern OPENED = Pattern.compile("^(?:\\[.+?] )?\\w+ opened a WITHER door!$");
	private static final String KEY = "RIGHT CLICK on ";
	private static int witherKeys;
	private static int bloodKeys;

	private WitherDoorEsp() {
	}

	public static void init() {
		GlowBox.register(WitherDoorEsp::boxes);
	}

	public static void reset() {
		witherKeys = 0;
		bloodKeys = 0;
	}

	public static void onChat(String plain) {
		if (!SkyblockLocation.inDungeon) {
			return;
		}
		if (OPENED.matcher(plain).matches()) {
			witherKeys = Math.max(0, witherKeys - 1);
		} else if (plain.equals("The BLOOD DOOR has been opened!")) {
			bloodKeys = 0;
		} else if (plain.startsWith(KEY) && plain.contains("This key can only be used to open")) {
			if (plain.contains("WITHER door")) {
				witherKeys++;
			} else if (plain.contains("BLOOD DOOR")) {
				bloodKeys++;
			}
		}
	}

	private static void boxes(List<GlowBox.Box> out) {
		StrayConfig config = StrayConfig.get();
		if (!config.doorEsp || !SkyblockLocation.inDungeon || SkyblockLocation.inBoss) {
			return;
		}
		for (DoorTile door : List.copyOf(Scanner.DOOR_TILES)) {
			boolean blood = door.type == DoorType.BLOOD;
			if (door.opened || !(door.type == DoorType.WITHER || blood && config.doorEspBlood)) {
				continue;
			}
			// Only doors your map already shows, unless all of them are asked for.
			if (!config.doorEspAll && door.state() == RoomState.UNDISCOVERED && !DungeonTree.isFairy(door)) {
				continue;
			}
			out.add(box(door.x, door.z, blood ? bloodKeys > 0 : witherKeys > 0));
		}
	}

	/** The box of a door at {@code x, z}, the middle of its doorway. */
	public static GlowBox.Box box(int x, int z, boolean key) {
		StrayConfig config = StrayConfig.get();
		int outline = key ? config.doorEspKeyColor : config.doorEspColor;
		int tint = key ? config.doorEspKeyBlurColor : config.doorEspBlurColor;
		return new GlowBox.Box(new AABB(x - 1, 69, z - 1, x + 2, 73, z + 2), outline, tint,
			GlowBox.strength(tint, config.doorEspTint), config.doorEspBlur, config.doorEspHaze, config.doorEspWidth, config.doorEspThroughWalls);
	}
}
