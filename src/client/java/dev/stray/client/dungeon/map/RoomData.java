package dev.stray.client.dungeon.map;

import net.minecraft.core.BlockPos;

import java.util.List;
import java.util.Map;

/** One room of the list. {@code secretCoords}: secret spots by kind, in the room's own coordinates. */
public record RoomData(String name, RoomType type, RoomShape shape, List<Integer> cores, int secrets, int crypts, int trappedChests,
	Map<String, List<BlockPos>> secretCoords) {
	public static RoomData unknown(RoomType type) {
		return new RoomData("Unknown", type, RoomShape.UNKNOWN, List.of(), 0, 0, 0, Map.of());
	}

	public boolean isUnknown() {
		return "Unknown".equals(name) && shape == RoomShape.UNKNOWN;
	}
}
