package dev.stray.client.dungeon.map;

import dev.stray.client.location.SkyblockLocation;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.status.ChunkStatus;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Reads the dungeon layout from the loaded world: each room's "core" (a hash of the
 * block column in its middle) names it, doorways come from roof heights. Ported from
 * NoammAddons' DungeonScanner/ScanUtils with noamm's permission. Only reads blocks.
 */
public final class Scanner {
	public static final int START_X = -185;
	public static final int START_Z = -185;
	public static final int ROOM_SIZE = 32;
	public static final int HALF_ROOM_SIZE = 15;

	public static final Tile[] GRID = new Tile[121];
	public static final List<DoorTile> DOOR_TILES = new ArrayList<>();
	public static final Map<String, UniqueRoom> UNIQUE_ROOMS = new LinkedHashMap<>();
	public static int witherDoors;
	public static int cryptCount;
	public static int secretCount;
	public static boolean hasScanned;
	private static long lastScan;

	private static final Set<String> IGNORED = Set.of(
		"minecraft:chest", "minecraft:trapped_chest",
		"minecraft:piston_head", "minecraft:moving_piston",
		"minecraft:water", "minecraft:lava",
		"minecraft:fire", "minecraft:soul_fire"
	);
	private static final Map<Block, Integer> TOKENS = new IdentityHashMap<>();

	static {
		Arrays.fill(GRID, UnknownTile.EMPTY);
	}

	private Scanner() {
	}

	public static void reset() {
		Arrays.fill(GRID, UnknownTile.EMPTY);
		DOOR_TILES.clear();
		UNIQUE_ROOMS.clear();
		hasScanned = false;
		witherDoors = 0;
		cryptCount = 0;
		secretCount = 0;
		lastScan = 0L;
		DungeonTree.clearCache();
	}

	public static void tick(Minecraft client) {
		if (SkyblockLocation.inBoss || client.level == null) {
			return;
		}
		if (System.currentTimeMillis() - lastScan >= 250L) {
			scan(client.level);
		}
	}

	private static void scan(ClientLevel level) {
		boolean allLoaded = true;
		if (!hasScanned) {
			for (int x = 0; x <= 10; x++) {
				for (int z = 0; z <= 10; z++) {
					int wx = worldX(x);
					int wz = worldZ(z);
					if (!loaded(level, wx >> 4, wz >> 4)) {
						allLoaded = false;
						continue;
					}
					Tile there = GRID[x + z * 11];
					if (!(there instanceof UnknownTile) && !(there instanceof RoomTile r && r.data.isUnknown())) {
						continue;
					}
					int roof = highestY(level, wx, wz);
					Tile tile = roof <= 0 ? null : scanTile(level, wx, wz, z, x, roof);
					if (tile != null) {
						setTile(z * 11 + x, tile);
					}
				}
			}
		}
		lastScan = System.currentTimeMillis();
		hasScanned = allLoaded;
	}

	/** The world x of a grid column's middle. */
	static int worldX(int column) {
		return START_X + column * (ROOM_SIZE >> 1);
	}

	/** The world z of a grid row's middle. */
	static int worldZ(int row) {
		return START_Z + row * (ROOM_SIZE >> 1);
	}

	public static void setTile(int index, Tile tile) {
		if (GRID[index] instanceof DoorTile old) {
			DOOR_TILES.remove(old);
		}
		GRID[index] = tile;
		if (tile instanceof DoorTile door) {
			DOOR_TILES.add(door);
		}
		DungeonTree.clearCache();
	}

	private static Tile scanTile(ClientLevel level, int x, int z, int row, int column, int roof) {
		boolean rowEven = (row & 1) == 0;
		boolean columnEven = (column & 1) == 0;
		if (rowEven && columnEven) {
			RoomData data = Rooms.byCore(core(level, x, z));
			if (data == null) {
				return null;
			}
			RoomTile tile = new RoomTile(x, z, data);
			tile.addToUnique(row, column);
			if (data.type() == RoomType.FAIRY) {
				witherDoors++;
				for (DoorTile door : DOOR_TILES) {
					if (door.type == DoorType.WITHER && contains(door.roomTileIndices, row * 11 + column)) {
						witherDoors--;
					}
				}
			}
			return tile;
		}
		// The middle of a 2x2 can't be a door.
		boolean middle = !rowEven && !columnEven;
		if (!middle && (roof == 73 || roof == 74 || roof == 81 || roof == 82)) {
			DoorType type = DoorType.fromBlock(level.getBlockState(new BlockPos(x, 69, z)).getBlock());
			DoorTile door = new DoorTile(x, z, type);
			if (type == DoorType.WITHER && door.roomTiles().stream().noneMatch(room -> room.data.type() == RoomType.FAIRY)) {
				witherDoors++;
			}
			return door;
		}
		Tile before = GRID[row * 11 + column - (rowEven ? 0 : 11) - (columnEven ? 0 : 1)];
		if (!(before instanceof RoomTile room)) {
			return null;
		}
		if (!middle && room.data.type() == RoomType.ENTRANCE) {
			return new DoorTile(x, z, DoorType.ENTRANCE);
		}
		RoomTile tile = new RoomTile(x, z, room.data);
		tile.isSeparator = true;
		tile.addToUnique(row, column);
		return tile;
	}

	private static boolean contains(int[] array, int value) {
		for (int v : array) {
			if (v == value) {
				return true;
			}
		}
		return false;
	}

	/**
	 * Whether the client really has that chunk. (ClientLevel.hasChunk is always true, which made
	 * the scan finish before far rooms had loaded and never look again.)
	 */
	public static boolean loaded(ClientLevel level, int chunkX, int chunkZ) {
		return level.getChunkSource().getChunk(chunkX, chunkZ, ChunkStatus.FULL, false) != null;
	}

	/** NoammAddons' room core: a hash of the block names from y 140 down to 12. */
	public static int core(ClientLevel level, int x, int z) {
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos(x, 0, z);
		int hash = 1;
		for (int y = 140; y >= 12; y--) {
			Block block = level.getBlockState(pos.setY(y)).getBlock();
			hash = hash * 31 + TOKENS.computeIfAbsent(block, Scanner::token);
		}
		return hash;
	}

	private static int token(Block block) {
		String name = BuiltInRegistries.BLOCK.getKey(block).toString();
		return (IGNORED.contains(name) || name.endsWith("_planks") ? "minecraft:air" : name).hashCode();
	}

	public static int highestY(ClientLevel level, int x, int z) {
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos(x, 0, z);
		for (int y = 256; y >= 0; y--) {
			BlockState state = level.getBlockState(pos.setY(y));
			if (!state.isAir() && state.getBlock() != Blocks.GOLD_BLOCK) {
				return y;
			}
		}
		return 0;
	}

	/** [gridX, gridZ] of the room cell a world position is in. */
	public static int[] roomGrid(double x, double z) {
		int gx = (int) Math.round((x - START_X) / ROOM_SIZE) * 2;
		int gz = (int) Math.round((z - START_Z) / ROOM_SIZE) * 2;
		return new int[]{Math.clamp(gx, 0, 10), Math.clamp(gz, 0, 10)};
	}

	public static UniqueRoom roomAt(double x, double z) {
		int[] g = roomGrid(x, z);
		return GRID[g[1] * 11 + g[0]] instanceof RoomTile tile ? tile.uniqueRoom : null;
	}
}
