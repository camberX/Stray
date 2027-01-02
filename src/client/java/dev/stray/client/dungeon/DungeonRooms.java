package dev.stray.client.dungeon;

import dev.stray.client.dungeon.map.Scanner;
import dev.stray.client.dungeon.map.RoomData;
import dev.stray.client.dungeon.map.Rooms;
import dev.stray.client.dungeon.map.RoomShape;
import dev.stray.client.dungeon.map.RoomType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.IntSummaryStatistics;
import java.util.List;

/**
 * Which dungeon room you stand in and which way it is turned, read from the blocks around you
 * the way NoammAddons does it (ScanUtils / UniqueRoom.findRotation): the room is named by
 * hashing the block column at the middle of its 32x32 cell, and its turn is the corner of the
 * roof that has the blue terracotta. Works anywhere rooms sit on the dungeon grid, so also on
 * servers that paste single rooms, not only in a real run.
 */
public final class DungeonRooms {
	private static final int HALF = Scanner.HALF_ROOM_SIZE;
	private static final int SIZE = Scanner.ROOM_SIZE;
	private static final Block BLUE = Blocks.DYED_TERRACOTTA.pick(DyeColor.BLUE);

	private static Room current;
	private static int cellX = Integer.MIN_VALUE;
	private static int cellZ = Integer.MIN_VALUE;
	private static long nextLook;

	private DungeonRooms() {
	}

	/**
	 * A room: its name, the corner its points are measured from and its turn (0, 90, 180 or
	 * 270), or no turn yet when the roof corner wasn't found (chunks still loading).
	 */
	public record Room(String name, BlockPos corner, int rotation, boolean rotated) {
		/** A world block to the room's own coordinates. */
		public BlockPos toRoom(BlockPos world) {
			return rotate(world.offset(-corner.getX(), 0, -corner.getZ()), rotation);
		}

		/** A point in the room's coordinates to the world. */
		public BlockPos toWorld(BlockPos local) {
			if (!rotated) {
				return null;
			}
			return rotate(local, 360 - rotation).offset(corner.getX(), 0, corner.getZ());
		}
	}

	public static Room current() {
		return current;
	}

	public static void reset() {
		current = null;
		cellX = Integer.MIN_VALUE;
		cellZ = Integer.MIN_VALUE;
	}

	/** Once a tick: looks again when you change cell, and every second while the turn is unknown. */
	public static void update(Minecraft client) {
		ClientLevel level = client.level;
		if (level == null || client.player == null) {
			reset();
			return;
		}
		int cx = cell(client.player.getX());
		int cz = cell(client.player.getZ());
		long now = System.currentTimeMillis();
		if (cx == cellX && cz == cellZ && (current != null && current.rotated() || now < nextLook)) {
			return;
		}
		cellX = cx;
		cellZ = cz;
		nextLook = now + 100L;
		current = find(level, cx, cz);
	}

	/** The cell a world x or z is in (the grid starts at the same x and z). */
	private static int cell(double world) {
		return (int) Math.rint((world - Scanner.START_X) / SIZE);
	}

	/** The world x or z of a cell's middle. */
	private static int center(int cell) {
		return Scanner.START_X + cell * SIZE;
	}

	/** The room at a spot, with its turn if that can be told; null when it isn't known. */
	public static Room at(ClientLevel level, double x, double z) {
		return find(level, cell(x), cell(z));
	}

	/** The floor of the room at a spot as boxes {minX, minZ, maxX, maxZ}: its cells and the gaps between them. Empty when unknown. */
	public static List<int[]> footprint(ClientLevel level, double x, double z) {
		RoomData data = dataAt(level, cell(x), cell(z));
		List<int[]> boxes = new ArrayList<>();
		if (data == null) {
			return boxes;
		}
		List<int[]> cells = cellsOf(level, cell(x), cell(z), data);
		for (int[] c : cells) {
			int mx = center(c[0]);
			int mz = center(c[1]);
			boolean right = has(cells, c[0] + 1, c[1]);
			boolean below = has(cells, c[0], c[1] + 1);
			boxes.add(new int[] {mx - HALF, mz - HALF, mx + HALF, mz + HALF});
			if (right) {
				boxes.add(new int[] {mx + HALF + 1, mz - HALF, mx + HALF + 1, mz + HALF});
			}
			if (below) {
				boxes.add(new int[] {mx - HALF, mz + HALF + 1, mx + HALF, mz + HALF + 1});
			}
			if (right && below && has(cells, c[0] + 1, c[1] + 1)) {
				boxes.add(new int[] {mx + HALF + 1, mz + HALF + 1, mx + HALF + 1, mz + HALF + 1});
			}
		}
		return boxes;
	}

	private static RoomData dataAt(ClientLevel level, int cx, int cz) {
		int x = center(cx);
		int z = center(cz);
		return Scanner.loaded(level, x >> 4, z >> 4) ? Rooms.byCore(Scanner.core(level, x, z)) : null;
	}

	private static boolean has(List<int[]> cells, int cx, int cz) {
		for (int[] c : cells) {
			if (c[0] == cx && c[1] == cz) {
				return true;
			}
		}
		return false;
	}

	/** The room's cells: this one and every touching cell with the same room in it. */
	private static List<int[]> cellsOf(ClientLevel level, int cx, int cz, RoomData data) {
		List<int[]> cells = new ArrayList<>();
		ArrayDeque<int[]> queue = new ArrayDeque<>();
		queue.add(new int[] {cx, cz});
		while (!queue.isEmpty() && cells.size() < 4) {
			int[] cell = queue.poll();
			if (has(cells, cell[0], cell[1])) {
				continue;
			}
			if (cell[0] != cx || cell[1] != cz) {
				RoomData there = dataAt(level, cell[0], cell[1]);
				if (there == null || !there.name().equals(data.name())) {
					continue;
				}
			}
			cells.add(cell);
			queue.add(new int[] {cell[0] + 1, cell[1]});
			queue.add(new int[] {cell[0] - 1, cell[1]});
			queue.add(new int[] {cell[0], cell[1] + 1});
			queue.add(new int[] {cell[0], cell[1] - 1});
		}
		return cells;
	}

	private static Room find(ClientLevel level, int cx, int cz) {
		RoomData data = dataAt(level, cx, cz);
		if (data == null) {
			return null;
		}
		List<int[]> cells = cellsOf(level, cx, cz, data);
		IntSummaryStatistics xs = cells.stream().mapToInt(cell -> center(cell[0])).summaryStatistics();
		IntSummaryStatistics zs = cells.stream().mapToInt(cell -> center(cell[1])).summaryStatistics();
		int minX = xs.getMin() - HALF;
		int minZ = zs.getMin() - HALF;
		if (data.type() == RoomType.FAIRY) {
			return new Room(data.name(), new BlockPos(minX, 0, minZ), 0, true);
		}
		Room unturned = new Room(data.name(), BlockPos.ZERO, 0, false);
		int roof = Scanner.highestY(level, center(cx), center(cz));
		// With fewer cells than it should have, not all of the room is loaded yet.
		if (cells.size() < data.shape().tileCount || roof <= 0) {
			return unturned;
		}
		if (data.shape() != RoomShape.SL) {
			Room turned = turned(level, unturned, roof, false, minX, minZ, xs.getMax() + HALF, zs.getMax() + HALF);
			return turned == null ? unturned : turned;
		}
		for (int[] cell : cells) {
			int x = center(cell[0]);
			int z = center(cell[1]);
			Room turned = turned(level, unturned, roof, true, x - HALF, z - HALF, x + HALF, z + HALF);
			if (turned != null) {
				return turned;
			}
		}
		return unturned;
	}

	/**
	 * The room turned by the first of a box's four roof corners that is blue terracotta, null when
	 * none is. With {@code needAll} a corner that isn't loaded yet leaves the room unturned.
	 */
	private static Room turned(ClientLevel level, Room unturned, int roof, boolean needAll, int minX, int minZ, int maxX, int maxZ) {
		int[] xs = {minX, maxX, maxX, minX};
		int[] zs = {minZ, minZ, maxZ, maxZ};
		for (int i = 0; i < 4; i++) {
			if (!Scanner.loaded(level, xs[i] >> 4, zs[i] >> 4)) {
				if (needAll) {
					return unturned;
				}
			} else if (level.getBlockState(new BlockPos(xs[i], roof, zs[i])).getBlock() == BLUE) {
				return new Room(unturned.name(), new BlockPos(xs[i], 0, zs[i]), i * 90, true);
			}
		}
		return null;
	}

	/** Turns a position about the origin, like NoammAddons' BlockPos.rotate. */
	static BlockPos rotate(BlockPos pos, int degrees) {
		return switch (((degrees % 360) + 360) % 360) {
			case 90 -> new BlockPos(pos.getZ(), pos.getY(), -pos.getX());
			case 180 -> new BlockPos(-pos.getX(), pos.getY(), -pos.getZ());
			case 270 -> new BlockPos(-pos.getZ(), pos.getY(), pos.getX());
			default -> pos;
		};
	}
}
