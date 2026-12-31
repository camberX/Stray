package dev.stray.client.render;

import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.RectGizmo;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Turns a set of blocks into one merged surface built from each block's real shape (a glass
 * pane is a thin pane, not a cube): fill faces with no inside faces between touching blocks, and
 * outline lines only where the surface turns, so touching blocks read as one body.
 *
 * Full cubes are meshed per block; anything else, and full cubes next to it, at 1/16 block.
 * That detail is slow for many panes (tens of milliseconds), so it is split in two: {@link #capture}
 * reads the world on the render thread, {@link #build(Input)} does the work on any thread.
 */
final class ShapeMesher {
	private static final long[] FULL = new long[0];
	private static final Direction[] DIRS = Direction.values();

	/** A face's corners, in the order the game draws them. */
	record Face(Vec3 a, Vec3 b, Vec3 c, Vec3 d) {
	}

	record Line(Vec3 from, Vec3 to) {
	}

	record Mesh(List<Face> faces, List<Line> lines, boolean hasPartial) {
	}

	static final Mesh EMPTY = new Mesh(List.of(), List.of(), false);

	/** What the blocks looked like: their packed positions and shapes. */
	record Input(long[] positions, long[][] shapes) {
	}

	private static final GizmoStyle ANY_FILL = GizmoStyle.fill(-1);
	/** Render thread only: the bits of each shape seen so far (the game shares shape objects between blocks). */
	private static final Map<VoxelShape, long[]> RASTERIZED = new IdentityHashMap<>();
	private static final int MAX_RASTERIZED = 1024;

	/** Block key → FULL, or a 16×16×16 bit set of the shape. */
	private final Long2ObjectOpenHashMap<long[]> shapes = new Long2ObjectOpenHashMap<>();
	private final LongOpenHashSet full = new LongOpenHashSet();
	/** The blocks to draw; the others are only there to know where the surface ends. */
	private final LongOpenHashSet own = new LongOpenHashSet();
	private final List<Face> faces = new ArrayList<>();
	/** Per axis: the line's two other coordinates → its pieces, each packed as start and end. */
	private final List<Long2ObjectOpenHashMap<LongArrayList>> segments = List.of(new Long2ObjectOpenHashMap<>(), new Long2ObjectOpenHashMap<>(), new Long2ObjectOpenHashMap<>());
	private final Long2ObjectOpenHashMap<LongOpenHashSet> fineCells = new Long2ObjectOpenHashMap<>();
	private long cacheKey = Long.MIN_VALUE;
	private long[] cacheShape;

	private ShapeMesher() {
	}

	/** Reads the blocks' shapes from the world, except those already in {@code known}; render thread only. */
	static Input capture(BlockGetter level, List<BlockPos> blocks, Input known) {
		Long2ObjectOpenHashMap<long[]> old = new Long2ObjectOpenHashMap<>(known.positions().length);
		for (int i = 0; i < known.positions().length; i++) {
			if (known.shapes()[i] != null) {
				old.put(known.positions()[i], known.shapes()[i]);
			}
		}
		long[] positions = new long[blocks.size()];
		long[][] shapes = new long[positions.length][];
		for (int i = 0; i < positions.length; i++) {
			BlockPos pos = blocks.get(i);
			positions[i] = pos.asLong();
			long[] shape = old.get(positions[i]);
			shapes[i] = shape != null ? shape : level == null ? FULL : rasterize(level, pos);
		}
		return new Input(positions, shapes);
	}

	/**
	 * Builds the surface of {@code blocks} as part of everything in {@code input}: where they touch
	 * the rest there is neither a face nor a line. Touches nothing but its input, so any thread can run it.
	 */
	static Mesh build(Input input, List<BlockPos> blocks) {
		ShapeMesher m = new ShapeMesher();
		for (BlockPos pos : blocks) {
			m.own.add(pos.asLong());
		}
		if (m.own.isEmpty()) {
			return EMPTY;
		}
		boolean partial = false;
		for (int i = 0; i < input.positions().length; i++) {
			long[] shape = input.shapes()[i];
			if (shape == null) {
				continue;
			}
			long key = input.positions()[i];
			m.shapes.put(key, shape);
			if (shape == FULL) {
				m.full.add(key);
			} else {
				partial = true;
			}
		}
		m.coarse();
		if (partial) {
			m.fine();
		}
		return new Mesh(List.copyOf(m.faces), m.lines(), partial);
	}

	private static long[] rasterize(BlockGetter level, BlockPos pos) {
		VoxelShape shape = level.getBlockState(pos).getShape(level, pos);
		if (shape.isEmpty()) {
			return null;
		}
		long[] known = RASTERIZED.get(shape);
		if (known == null) {
			known = rasterize(shape);
			if (known != null) {
				if (RASTERIZED.size() >= MAX_RASTERIZED) {
					RASTERIZED.clear();
				}
				RASTERIZED.put(shape, known);
			}
		}
		return known;
	}

	private static long[] rasterize(VoxelShape shape) {
		long[] bits = new long[64];
		int count = 0;
		for (AABB box : shape.toAabbs()) {
			int x0 = clamp16(box.minX);
			int x1 = clamp16(box.maxX);
			int y0 = clamp16(box.minY);
			int y1 = clamp16(box.maxY);
			int z0 = clamp16(box.minZ);
			int z1 = clamp16(box.maxZ);
			for (int z = z0; z < z1; z++) {
				for (int y = y0; y < y1; y++) {
					for (int x = x0; x < x1; x++) {
						int i = x | (y << 4) | (z << 8);
						long bit = 1L << (i & 63);
						if ((bits[i >> 6] & bit) == 0) {
							bits[i >> 6] |= bit;
							count++;
						}
					}
				}
			}
		}
		return count == 0 ? null : count == 4096 ? FULL : bits;
	}

	private static int clamp16(double v) {
		return Math.clamp((int) Math.round(v * 16.0), 0, 16);
	}

	// ------------------------------------------------------------------ occupancy

	private boolean partialAt(long key) {
		long[] s = shapes.get(key);
		return s != null && s != FULL;
	}

	/** Whether the 1/16 voxel at fine coordinates is inside a shape. */
	private boolean occ(int x, int y, int z) {
		long key = BlockPos.asLong(x >> 4, y >> 4, z >> 4);
		if (key != cacheKey) {
			cacheShape = shapes.get(key);
			cacheKey = key;
		}
		return cacheShape != null && bit(cacheShape, x & 15, y & 15, z & 15);
	}

	private static boolean bit(long[] s, int x, int y, int z) {
		if (s == FULL) {
			return true;
		}
		int i = x | (y << 4) | (z << 8);
		return (s[i >> 6] >>> (i & 63) & 1L) != 0;
	}

	// ------------------------------------------------------------------ a place by its axes: w along the axis, u and v across it

	private static int x(int axis, int w, int u, int v) {
		return axis == 0 ? w : u;
	}

	private static int y(int axis, int w, int u, int v) {
		return axis == 0 ? u : axis == 1 ? w : v;
	}

	private static int z(int axis, int w, int u, int v) {
		return axis == 2 ? w : v;
	}

	private static long block(int axis, int w, int u, int v) {
		return BlockPos.asLong(x(axis, w, u, v), y(axis, w, u, v), z(axis, w, u, v));
	}

	private static Vec3 vec(int axis, double w, double u, double v) {
		return switch (axis) {
			case 0 -> new Vec3(w, u, v);
			case 1 -> new Vec3(u, w, v);
			default -> new Vec3(u, v, w);
		};
	}

	private static int along(int axis, int x, int y, int z) {
		return axis == 0 ? x : axis == 1 ? y : z;
	}

	private static int across(int axis, int x, int y) {
		return axis == 0 ? y : x;
	}

	private static int up(int axis, int y, int z) {
		return axis == 2 ? y : z;
	}

	// ------------------------------------------------------------------ whole blocks

	private void coarse() {
		for (Direction dir : DIRS) {
			coarseFaces(dir);
		}
		List<LongOpenHashSet> edgeKeys = List.of(new LongOpenHashSet(), new LongOpenHashSet(), new LongOpenHashSet());
		for (long packed : full) {
			if (!own.contains(packed)) {
				continue;
			}
			for (int axis = 0; axis < 3; axis++) {
				int w = along(axis, BlockPos.getX(packed), BlockPos.getY(packed), BlockPos.getZ(packed));
				int u = across(axis, BlockPos.getX(packed), BlockPos.getY(packed));
				int v = up(axis, BlockPos.getY(packed), BlockPos.getZ(packed));
				for (int a = 0; a < 2; a++) {
					for (int b = 0; b < 2; b++) {
						if (edgeKeys.get(axis).add(block(axis, w, u + a, v + b))) {
							coarseEdge(axis, w, u + a, v + b);
						}
					}
				}
			}
		}
	}

	/** One whole-block edge: decided per block, unless a non-cube touches it (then per 1/16). */
	private void coarseEdge(int axis, int w, int u, int v) {
		long a = block(axis, w, u - 1, v - 1);
		long b = block(axis, w, u, v - 1);
		long c = block(axis, w, u - 1, v);
		long d = block(axis, w, u, v);
		if (partialAt(a) || partialAt(b) || partialAt(c) || partialAt(d)) {
			for (int t = 0; t < 16; t++) {
				fineEdge(axis, (w << 4) + t, u << 4, v << 4);
			}
		} else if (silhouette(full.contains(a), full.contains(b), full.contains(c), full.contains(d))) {
			addSegment(axis, u << 4, v << 4, w << 4, (w << 4) + 16);
		}
	}

	private static boolean silhouette(boolean a, boolean b, boolean c, boolean d) {
		int n = (a ? 1 : 0) + (b ? 1 : 0) + (c ? 1 : 0) + (d ? 1 : 0);
		return n == 1 || n == 3 || n == 2 && a == d;
	}

	/** Faces of full blocks open to nothing, greedy-merged; faces next to a non-cube go per 1/16. */
	private void coarseFaces(Direction dir) {
		LongOpenHashSet open = new LongOpenHashSet();
		for (long packed : full) {
			if (own.contains(packed) && !shapes.containsKey(BlockPos.offset(packed, dir))) {
				open.add(packed);
			}
		}
		for (long packed : open.toLongArray()) {
			if (!open.contains(packed)) {
				continue; // already part of an earlier face
			}
			int x = BlockPos.getX(packed);
			int y = BlockPos.getY(packed);
			int z = BlockPos.getZ(packed);
			int axis = dir.getAxis().ordinal();
			int w = along(axis, x, y, z);
			int[] r = take(open, (u, v) -> block(axis, w, u, v), across(axis, x, y), up(axis, y, z));
			faces.add(box(axis, w, r, 1.0, dir));
		}
	}

	/** How a set names the cell at (u, v) of one plane. */
	private interface Cells {
		long key(int u, int v);
	}

	/** Grows a cell to a rectangle of cells still in the set, first along u, and takes them out: {u0, u1, v0, v1}, all included. */
	private static int[] take(LongOpenHashSet set, Cells cells, int u, int v) {
		int u0 = u;
		int u1 = u;
		while (set.contains(cells.key(u0 - 1, v))) {
			u0--;
		}
		while (set.contains(cells.key(u1 + 1, v))) {
			u1++;
		}
		int v0 = v;
		int v1 = v;
		while (row(set, cells, u0, u1, v0 - 1)) {
			v0--;
		}
		while (row(set, cells, u0, u1, v1 + 1)) {
			v1++;
		}
		for (int vv = v0; vv <= v1; vv++) {
			for (int uu = u0; uu <= u1; uu++) {
				set.remove(cells.key(uu, vv));
			}
		}
		return new int[] {u0, u1, v0, v1};
	}

	private static boolean row(LongOpenHashSet set, Cells cells, int u0, int u1, int v) {
		for (int u = u0; u <= u1; u++) {
			if (!set.contains(cells.key(u, v))) {
				return false;
			}
		}
		return true;
	}

	/** The side of a box one cell thick at {@code w}, over the cells {@code r} of {@link #take}, all scaled by {@code unit}. */
	private static Face box(int axis, int w, int[] r, double unit, Direction dir) {
		return face(vec(axis, w * unit, r[0] * unit, r[2] * unit), vec(axis, (w + 1) * unit, (r[1] + 1) * unit, (r[3] + 1) * unit), dir);
	}

	private static Face face(Vec3 from, Vec3 to, Direction dir) {
		RectGizmo rect = RectGizmo.fromCuboidFace(from, to, dir, ANY_FILL);
		return new Face(rect.a(), rect.b(), rect.c(), rect.d());
	}

	// ------------------------------------------------------------------ 1/16 detail

	private void fine() {
		for (Long2ObjectMap.Entry<long[]> entry : shapes.long2ObjectEntrySet()) {
			long[] s = entry.getValue();
			long packed = entry.getLongKey();
			if (!own.contains(packed)) {
				continue;
			}
			int bx = BlockPos.getX(packed) << 4;
			int by = BlockPos.getY(packed) << 4;
			int bz = BlockPos.getZ(packed) << 4;
			if (s == FULL) {
				// Only the sides facing a non-cube need detail.
				for (Direction dir : DIRS) {
					long[] other = shapes.get(BlockPos.offset(packed, dir));
					if (other != null && other != FULL) {
						fullSideCells(dir, bx, by, bz, other);
					}
				}
				continue;
			}
			for (int i = 0; i < 4096; i++) {
				if ((s[i >> 6] >>> (i & 63) & 1L) == 0) {
					continue;
				}
				int lx = i & 15;
				int ly = (i >> 4) & 15;
				int lz = i >> 8;
				for (Direction dir : DIRS) {
					int nx = lx + dir.getStepX();
					int ny = ly + dir.getStepY();
					int nz = lz + dir.getStepZ();
					boolean filled = nx >= 0 && nx < 16 && ny >= 0 && ny < 16 && nz >= 0 && nz < 16
						? bit(s, nx, ny, nz)
						: occ(bx + nx, by + ny, bz + nz);
					if (!filled) {
						addCell(dir, bx + lx, by + ly, bz + lz);
					}
				}
			}
		}
		for (Long2ObjectMap.Entry<LongOpenHashSet> plane : fineCells.long2ObjectEntrySet()) {
			mergePlane(plane.getLongKey(), plane.getValue());
		}
	}

	/** The 16×16 cells of a full block's side that face open parts of a neighbouring non-cube. */
	private void fullSideCells(Direction dir, int bx, int by, int bz, long[] other) {
		int axis = dir.getAxis().ordinal();
		boolean positive = dir.getAxisDirection() == Direction.AxisDirection.POSITIVE;
		int inside = positive ? 15 : 0;
		int outside = positive ? 0 : 15;
		for (int u = 0; u < 16; u++) {
			for (int v = 0; v < 16; v++) {
				if (!bit(other, x(axis, outside, u, v), y(axis, outside, u, v), z(axis, outside, u, v))) {
					addCell(dir, bx + x(axis, inside, u, v), by + y(axis, inside, u, v), bz + z(axis, inside, u, v));
				}
			}
		}
	}

	private void addCell(Direction dir, int x, int y, int z) {
		int axis = dir.getAxis().ordinal();
		fineCells.computeIfAbsent(pack(dir.ordinal(), along(axis, x, y, z)), k -> new LongOpenHashSet()).add(pack(across(axis, x, y), up(axis, y, z)));
	}

	private void mergePlane(long plane, LongOpenHashSet cells) {
		Direction dir = DIRS[(int) (plane >>> 32)];
		int w = (int) plane;
		int axis = dir.getAxis().ordinal();
		boolean positive = dir.getAxisDirection() == Direction.AxisDirection.POSITIVE;
		int surface = positive ? w + 1 : w;
		for (long cell : cells.toLongArray()) {
			if (!cells.contains(cell)) {
				continue; // already part of an earlier face
			}
			int[] r = take(cells, ShapeMesher::pack, (int) (cell >> 32), (int) cell);
			faces.add(box(axis, w, r, 1.0 / 16.0, dir));
			// The surface's edges lie on the rectangles' borders: test those.
			for (int u = r[0]; u <= r[1]; u++) {
				surfaceEdge(axis, axis == 0 ? 1 : 0, surface, u, r[2]);
				surfaceEdge(axis, axis == 0 ? 1 : 0, surface, u, r[3] + 1);
			}
			for (int v = r[2]; v <= r[3]; v++) {
				surfaceEdge(axis, axis == 2 ? 1 : 2, surface, r[0], v);
				surfaceEdge(axis, axis == 2 ? 1 : 2, surface, r[1] + 1, v);
			}
		}
	}

	private static long pack(int high, int low) {
		return ((long) high << 32) | (low & 0xFFFFFFFFL);
	}

	/** Tests the edge along {@code edge} that starts at (w, u, v) of {@code axis}. */
	private void surfaceEdge(int axis, int edge, int w, int u, int v) {
		int x = x(axis, w, u, v);
		int y = y(axis, w, u, v);
		int z = z(axis, w, u, v);
		fineEdge(edge, along(edge, x, y, z), across(edge, x, y), up(edge, y, z));
	}

	private boolean occ(int axis, int w, int u, int v) {
		return occ(x(axis, w, u, v), y(axis, w, u, v), z(axis, w, u, v));
	}

	/** A 1/16-long edge starting at (w, u, v) along {@code axis}: kept when the surface turns there. */
	private void fineEdge(int axis, int w, int u, int v) {
		if (silhouette(occ(axis, w, u - 1, v - 1), occ(axis, w, u, v - 1), occ(axis, w, u - 1, v), occ(axis, w, u, v))) {
			addSegment(axis, u, v, w, w + 1);
		}
	}

	/** A line piece along {@code axis}, at the two other coordinates (a, b), from start to end, in 1/16. */
	private void addSegment(int axis, int a, int b, int start, int end) {
		segments.get(axis).computeIfAbsent(pack(a, b), k -> new LongArrayList()).add(pack(start, end));
	}

	/** Joins touching pieces on the same line into one line each. */
	private List<Line> lines() {
		List<Line> out = new ArrayList<>();
		double unit = 1.0 / 16.0;
		for (int axis = 0; axis < 3; axis++) {
			for (Long2ObjectMap.Entry<LongArrayList> entry : segments.get(axis).long2ObjectEntrySet()) {
				double a = (int) (entry.getLongKey() >> 32) * unit;
				double b = (int) entry.getLongKey() * unit;
				LongArrayList parts = entry.getValue();
				parts.sort(null);
				int start = (int) (parts.getLong(0) >> 32);
				int end = (int) parts.getLong(0);
				for (int i = 1; i <= parts.size(); i++) {
					if (i < parts.size() && (int) (parts.getLong(i) >> 32) <= end) {
						end = Math.max(end, (int) parts.getLong(i));
						continue;
					}
					out.add(new Line(vec(axis, start * unit, a, b), vec(axis, end * unit, a, b)));
					if (i < parts.size()) {
						start = (int) (parts.getLong(i) >> 32);
						end = (int) parts.getLong(i);
					}
				}
			}
		}
		return List.copyOf(out);
	}
}
