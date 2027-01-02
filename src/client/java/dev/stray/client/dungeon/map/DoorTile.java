package dev.stray.client.dungeon.map;

import dev.stray.client.config.StrayConfig;

import java.util.ArrayList;
import java.util.List;

public final class DoorTile extends Tile {
	public DoorType type;
	public boolean opened;
	private final Tile[] grid;
	/** Grid indices of the two cells this door joins. */
	public final int[] roomTileIndices;

	public DoorTile(int x, int z, DoorType type) {
		this(x, z, type, Scanner.GRID);
	}

	public DoorTile(int x, int z, DoorType type, Tile[] grid) {
		super(x, z);
		this.type = type;
		this.grid = grid;
		boolean alongRow = (row() & 1) == 0;
		int at = alongRow ? column() : row();
		int step = alongRow ? 1 : 11;
		int index = row() * 11 + column();
		roomTileIndices = at <= 0 ? new int[]{index + step} : at >= 10 ? new int[]{index - step} : new int[]{index - step, index + step};
	}

	public List<RoomTile> roomTiles() {
		List<RoomTile> out = new ArrayList<>(2);
		for (int index : roomTileIndices) {
			if (grid[index] instanceof RoomTile room) {
				out.add(room);
			}
		}
		return out;
	}

	@Override
	public int color() {
		StrayConfig c = StrayConfig.get();
		if (state == RoomState.UNOPENED) {
			return c.dungeonMapColorUnopenedDoor;
		}
		if (type == DoorType.BLOOD) {
			return c.dungeonMapColorBloodDoor;
		}
		if (type == DoorType.ENTRANCE) {
			return c.dungeonMapColorEntranceDoor;
		}
		if (type == DoorType.WITHER || DungeonTree.isFairy(this)) {
			return opened && state != RoomState.UNDISCOVERED ? c.dungeonMapColorOpenWitherDoor : c.dungeonMapColorWitherDoor;
		}
		List<RoomTile> colored = roomTiles();
		colored.removeIf(room -> room.data.type() == RoomType.NORMAL);
		if (colored.size() == 2) {
			colored.removeIf(room -> room.data.type() == RoomType.FAIRY);
		}
		return colored.isEmpty() ? c.dungeonMapColorRoomDoor : colored.get(0).color();
	}
}
