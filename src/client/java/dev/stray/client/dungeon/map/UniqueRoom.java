package dev.stray.client.dungeon.map;

import dev.stray.client.config.StrayConfig;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.IntSummaryStatistics;
import java.util.List;
import java.util.Map;

/** One whole room (all its grid cells). */
public final class UniqueRoom {
	private int topLeftX;
	private int topLeftY;
	private int centerX;
	private int centerY;
	public final List<RoomTile> tiles = new ArrayList<>();
	public RoomTile mainRoom;
	public final RoomData data;
	public final String name;
	public final String[] nameLines;
	public int foundSecrets;
	private boolean boundsDirty = true;
	public float maxWidth;
	public float maxHeight;

	public UniqueRoom(int arrX, int arrY, RoomTile tile) {
		topLeftX = centerX = arrX;
		topLeftY = centerY = arrY;
		tiles.add(tile);
		mainRoom = tile;
		data = tile.data;
		name = data.name();
		nameLines = name.split(" ");
		Scanner.cryptCount += data.crypts();
		Scanner.secretCount += data.secrets();
	}

	/** Space the room's text may use, in map pixels. */
	public void updateBounds(float roomSize, float gapSize) {
		if (!boundsDirty) {
			return;
		}
		boundsDirty = false;
		RoomShape shape = data.shape();
		maxWidth = shape == RoomShape.SL || shape == RoomShape.S2x2 ? roomSize * 2 : roomSize;
		maxHeight = shape == RoomShape.S2x2 ? roomSize * 2 : roomSize;
		if (shape != RoomShape.SL && shape != RoomShape.S1x1 && shape != RoomShape.S2x2) {
			maxWidth = span(tiles.stream().mapToInt(tile -> tile.x).summaryStatistics(), roomSize, gapSize);
			maxHeight = span(tiles.stream().mapToInt(tile -> tile.z).summaryStatistics(), roomSize, gapSize);
		}
	}

	/** The width of the cells between the first and the last position, with the gaps between them. */
	private static float span(IntSummaryStatistics at, float roomSize, float gapSize) {
		int gaps = (at.getMax() - at.getMin()) / Scanner.ROOM_SIZE;
		return (gaps + 1) * roomSize + gaps * gapSize;
	}

	public void addTile(int x, int y, RoomTile tile) {
		boundsDirty = true;
		tiles.removeIf(t -> t.x == tile.x && t.z == tile.z);
		tiles.add(tile);
		if (x < topLeftX || (x == topLeftX && y < topLeftY)) {
			topLeftX = x;
			topLeftY = y;
			mainRoom = tile;
		}
		if (tiles.size() == 1) {
			centerX = x;
			centerY = y;
			return;
		}
		// [row, column] of the real (non-separator) cells
		Map<Integer, Integer> columns = new HashMap<>();
		Map<Integer, Integer> rows = new HashMap<>();
		for (RoomTile t : tiles) {
			if (!t.isSeparator) {
				columns.merge(t.column(), 1, Integer::sum);
				rows.merge(t.row(), 1, Integer::sum);
			}
		}
		if (columns.isEmpty()) {
			return;
		}
		List<Map.Entry<Integer, Integer>> xRooms = sorted(columns);
		List<Map.Entry<Integer, Integer>> zRooms = sorted(rows);
		if (oneMost(zRooms)) {
			centerX = average(xRooms);
			centerY = zRooms.get(0).getKey();
		} else if (oneMost(xRooms)) {
			centerX = xRooms.get(0).getKey();
			centerY = average(zRooms);
		} else {
			centerX = average(xRooms.subList(0, 2));
			centerY = average(zRooms.subList(0, 2));
		}
	}

	/** Whether one row or column has more cells than every other. */
	private static boolean oneMost(List<Map.Entry<Integer, Integer>> rooms) {
		return rooms.size() == 1 || !rooms.get(0).getValue().equals(rooms.get(1).getValue());
	}

	private static int average(List<Map.Entry<Integer, Integer>> rooms) {
		return rooms.stream().mapToInt(Map.Entry::getKey).sum() / rooms.size();
	}

	private static List<Map.Entry<Integer, Integer>> sorted(Map<Integer, Integer> counts) {
		List<Map.Entry<Integer, Integer>> list = new ArrayList<>(counts.entrySet());
		list.sort((a, b) -> Integer.compare(b.getValue(), a.getValue()));
		return list;
	}

	/** [column, row] where the checkmark or text goes. */
	public int[] checkmarkPosition() {
		return StrayConfig.get().dungeonMapCenterText ? new int[]{centerX, centerY} : new int[]{topLeftX, topLeftY};
	}
}
