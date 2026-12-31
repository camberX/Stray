package dev.stray.client.dungeon;

import dev.stray.client.dungeon.map.Scanner;
import java.util.*;
import java.util.regex.Pattern;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** The blocks of one room, copied a slice a tick so a search can run beside the game. */
final class RoomCopy {
	static final int HEIGHT = 160;
	private static final int CELLS_A_TICK = 200_000;
	private static final Pattern HARD = Pattern.compile("bedrock|chest|skull|_head|lever|button|barrier|water|lava|command|portal|iron_bars|spawner|end_|obsidian|dispenser|dropper|piston|hopper|tripwire|pressure_plate|observer|redstone_(wire|torch|wall_torch|lamp)|repeater|comparator|tnt|note_block|_sign");
	private static final Map<BlockState, Byte> KINDS = new IdentityHashMap<>();

	private int x0, z0, sx, sz, filled;
	private byte[] cells;
	private List<int[]> rects;

	/** True once all of it is there. Call every tick with the player inside the room. */
	boolean fill(ClientLevel level, Vec3 at) {
		if (cells == null) {
			rects = DungeonRooms.footprint(level, at.x, at.z);
			if (rects.isEmpty()) return false;
			int x1 = Integer.MIN_VALUE, z1 = Integer.MIN_VALUE;
			x0 = z0 = Integer.MAX_VALUE;
			for (int[] r : rects) {
				for (int x = r[0] >> 4; x <= r[2] >> 4; x++) for (int z = r[1] >> 4; z <= r[3] >> 4; z++) if (!Scanner.loaded(level, x, z)) return false;
				x0 = Math.min(x0, r[0]);
				z0 = Math.min(z0, r[1]);
				x1 = Math.max(x1, r[2]);
				z1 = Math.max(z1, r[3]);
			}
			sx = x1 - x0 + 1;
			sz = z1 - z0 + 1;
			cells = new byte[sx * sz * HEIGHT];
			Arrays.fill(cells, Shortcut.HARD);
		}
		for (int done = 0; done < CELLS_A_TICK && filled < sx * sz; filled++) {
			int x = filled / sz + x0, z = filled % sz + z0;
			boolean inside = false;
			for (int[] r : rects) if (x >= r[0] && x <= r[2] && z >= r[1] && z <= r[3]) inside = true;
			if (!inside) continue;
			for (int y = 0; y < HEIGHT; y++) {
				BlockPos p = new BlockPos(x, y, z);
				BlockState s = level.getBlockState(p);
				Byte kind = KINDS.get(s);
				if (kind == null) KINDS.put(s, kind = s.isAir() ? Shortcut.AIR : HARD.matcher(name(s)).find() ? Shortcut.HARD : s.isCollisionShapeFullBlock(level, p) ? Shortcut.FULL : Shortcut.OTHER);
				cells[filled * HEIGHT + y] = kind;
			}
			done += HEIGHT;
		}
		return filled == sx * sz;
	}

	/** Without the properties: "waterlogged" is not water. */
	private static String name(BlockState s) {
		String all = s.toString();
		int end = all.indexOf('}');
		return end < 0 ? all : all.substring(0, end);
	}

	byte at(int x, int y, int z) {
		x -= x0;
		z -= z0;
		return x < 0 || z < 0 || x >= sx || z >= sz || y < 0 || y >= HEIGHT ? Shortcut.HARD : cells[Shortcut.index(x, y, z, sz, HEIGHT)];
	}

	boolean inside(Vec3 at) {
		return at((int) Math.floor(at.x), (int) Math.floor(at.y + 0.1), (int) Math.floor(at.z)) == Shortcut.AIR;
	}

	Shortcut map() {
		return new Shortcut(x0, z0, sx, sz, HEIGHT, cells);
	}
}
