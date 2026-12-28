package dev.stray.client.render;

import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.RectGizmo;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;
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
		BlockState state = level.getBlockState(pos);
		VoxelShape shape = state.getShape(level, pos);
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
		if (count == 0) {
			return null;
		}
		return count == 4096 ? FULL : bits;
	}

	private static int clamp16(double v) {
		return Math.max(0, Math.min(16, (int) Math.round(v * 16.0)));
	}

	// ------------------------------------------------------------------ occupancy

	private boolean partialAt(long key) {
		long[] s = shapes.get(key);
		return s != null && s != FULL;
	}

	/** Whether the 1/16 voxel at fine coordinates is inside a shape. */
	private boolean occ(int x, int y, int z) {
		long key = BlockPos.asLong(x >> 4, y >> 4, z >> 4);
		long[] s;
		if (key == cacheKey) {
			s = cacheShape;
		} else {
			s = shapes.get(key);
			cacheKey = key;
			cacheShape = s;
		}
		if (s == null) {
			return false;
		}
		if (s == FULL) {
			return true;
		}
		int i = (x & 15) | ((y & 15) << 4) | ((z & 15) << 8);
		return (s[i >> 6] >>> (i & 63) & 1L) != 0;
	}

	private static boolean bit(long[] s, int x, int y, int z) {
		if (s == FULL) {
			return true;
		}
		int i = x | (y << 4) | (z << 8);
		return (s[i >> 6] >>> (i & 63) & 1L) != 0;
	}

	// ------------------------------------------------------------------ whole blocks

	private void coarse() {
		LongSet all = shapes.keySet();
		for (Direction dir : DIRS) {
			coarseFaces(all, dir);
		}
		List<LongOpenHashSet> edgeKeys = List.of(new LongOpenHashSet(), new LongOpenHashSet(), new LongOpenHashSet());
		for (long packed : full) {
			if (!own.contains(packed)) {
				continue;
			}
			int x = BlockPos.getX(packed);
			int y = BlockPos.getY(packed);
			int z = BlockPos.getZ(packed);
			for (int axis = 0; axis < 3; axis++) {
				for (int a = 0; a < 2; a++) {
					for (int b = 0; b < 2; b++) {
						int ex = x;
						int ey = y;
						int ez = z;
						switch (axis) {
							case 0 -> { ey += a; ez += b; }
							case 1 -> { ex += a; ez += b; }
							default -> { ex += a; ey += b; }
						}
						if (edgeKeys.get(axis).add(BlockPos.asLong(ex, ey, ez))) {
							coarseEdge(axis, ex, ey, ez);
						}
					}
				}
			}
		}
	}

	/** One whole-block edge: decided per block, unless a non-cube touches it (then per 1/16). */
	private void coarseEdge(int axis, int x, int y, int z) {
		long[] around = switch (axis) {
			case 0 -> new long[] {BlockPos.asLong(x, y - 1, z - 1), BlockPos.asLong(x, y, z - 1), BlockPos.asLong(x, y - 1, z), BlockPos.asLong(x, y, z)};
			case 1 -> new long[] {BlockPos.asLong(x - 1, y, z - 1), BlockPos.asLong(x, y, z - 1), BlockPos.asLong(x - 1, y, z), BlockPos.asLong(x, y, z)};
			default -> new long[] {BlockPos.asLong(x - 1, y - 1, z), BlockPos.asLong(x, y - 1, z), BlockPos.asLong(x - 1, y, z), BlockPos.asLong(x, y, z)};
		};
		boolean partial = false;
		for (long key : around) {
			if (partialAt(key)) {
				partial = true;
				break;
			}
		}
		int fx = x << 4;
		int fy = y << 4;
		int fz = z << 4;
		if (partial) {
			for (int t = 0; t < 16; t++) {
				switch (axis) {
					case 0 -> fineEdge(0, fx + t, fy, fz);
					case 1 -> fineEdge(1, fx, fy + t, fz);
					default -> fineEdge(2, fx, fy, fz + t);
				}
			}
			return;
		}
		boolean a = full.contains(around[0]);
		boolean b = full.contains(around[1]);
		boolean c = full.contains(around[2]);
		boolean d = full.contains(around[3]);
		if (silhouette(a, b, c, d)) {
			switch (axis) {
				case 0 -> addSegment(0, fy, fz, fx, fx + 16);
				case 1 -> addSegment(1, fx, fz, fy, fy + 16);
				default -> addSegment(2, fx, fy, fz, fz + 16);
			}
		}
	}

	private static boolean silhouette(boolean a, boolean b, boolean c, boolean d) {
		int n = (a ? 1 : 0) + (b ? 1 : 0) + (c ? 1 : 0) + (d ? 1 : 0);
		if (n == 1 || n == 3) {
			return true;
		}
		return n == 2 && a == d && b == c && a != b;
	}

	/** Faces of full blocks open to nothing, greedy-merged; faces next to a non-cube go per 1/16. */
	private void coarseFaces(LongSet all, Direction dir) {
		int dx = dir.getStepX();
		int dy = dir.getStepY();
		int dz = dir.getStepZ();
		LongOpenHashSet open = new LongOpenHashSet();
		for (long packed : full) {
			long next = BlockPos.asLong(BlockPos.getX(packed) + dx, BlockPos.getY(packed) + dy, BlockPos.getZ(packed) + dz);
			if (own.contains(packed) && !all.contains(next)) {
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
			// (u, v) are the two axes across the face.
			int axis = dir.getAxis().ordinal();
			int u = axis == 0 ? y : x;
			int v = axis == 2 ? y : z;
			int u0 = u;
			int u1 = u;
			while (open.contains(at(axis, x, y, z, u0 - 1, v))) {
				u0--;
			}
			while (open.contains(at(axis, x, y, z, u1 + 1, v))) {
				u1++;
			}
			int v0 = v;
			int v1 = v;
			while (row(open, axis, x, y, z, u0, u1, v0 - 1)) {
				v0--;
			}
			while (row(open, axis, x, y, z, u0, u1, v1 + 1)) {
				v1++;
			}
			for (int vv = v0; vv <= v1; vv++) {
				for (int uu = u0; uu <= u1; uu++) {
					open.remove(at(axis, x, y, z, uu, vv));
				}
			}
			int w = axis == 0 ? x : axis == 1 ? y : z;
			faces.add(box(axis, w, w + 1, u0, u1 + 1, v0, v1 + 1, 1.0, dir));
		}
	}

	private static long at(int axis, int x, int y, int z, int u, int v) {
		return switch (axis) {
			case 0 -> BlockPos.asLong(x, u, v);
			case 1 -> BlockPos.asLong(u, y, v);
			default -> BlockPos.asLong(u, v, z);
		};
	}

	private static boolean row(LongOpenHashSet set, int axis, int x, int y, int z, int u0, int u1, int v) {
		for (int u = u0; u <= u1; u++) {
			if (!set.contains(at(axis, x, y, z, u, v))) {
				return false;
			}
		}
		return true;
	}

	/** A face box: w along the face's axis, u and v across it, all scaled by {@code unit}. */
	private static Face box(int axis, int w0, int w1, int u0, int u1, int v0, int v1, double unit, Direction dir) {
		return switch (axis) {
			case 0 -> face(new Vec3(w0 * unit, u0 * unit, v0 * unit), new Vec3(w1 * unit, u1 * unit, v1 * unit), dir);
			case 1 -> face(new Vec3(u0 * unit, w0 * unit, v0 * unit), new Vec3(u1 * unit, w1 * unit, v1 * unit), dir);
			default -> face(new Vec3(u0 * unit, v0 * unit, w0 * unit), new Vec3(u1 * unit, v1 * unit, w1 * unit), dir);
		};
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
					long next = BlockPos.asLong(BlockPos.getX(packed) + dir.getStepX(), BlockPos.getY(packed) + dir.getStepY(), BlockPos.getZ(packed) + dir.getStepZ());
					long[] other = shapes.get(next);
					if (other == null || other == FULL) {
						continue;
					}
					fullSideCells(dir, bx, by, bz, other);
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
		int across = positive ? 0 : 15;
		for (int a = 0; a < 16; a++) {
			for (int b = 0; b < 16; b++) {
				int ox;
				int oy;
				int oz;
				int lx;
				int ly;
				int lz;
				switch (axis) {
					case 0 -> { ox = across; oy = a; oz = b; lx = inside; ly = a; lz = b; }
					case 1 -> { ox = a; oy = across; oz = b; lx = a; ly = inside; lz = b; }
					default -> { ox = a; oy = b; oz = across; lx = a; ly = b; lz = inside; }
				}
				if (!bit(other, ox, oy, oz)) {
					addCell(dir, bx + lx, by + ly, bz + lz);
				}
			}
		}
	}

	private void addCell(Direction dir, int x, int y, int z) {
		int axis = dir.getAxis().ordinal();
		int w = axis == 0 ? x : axis == 1 ? y : z;
		int u = axis == 0 ? y : x;
		int v = axis == 2 ? y : z;
		long plane = ((long) dir.ordinal() << 32) | (w & 0xFFFFFFFFL);
		fineCells.computeIfAbsent(plane, k -> new LongOpenHashSet()).add(((long) u << 32) | (v & 0xFFFFFFFFL));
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
			int u = (int) (cell >> 32);
			int v = (int) cell;
			int u0 = u;
			int u1 = u;
			while (cells.contains(cellKey(u0 - 1, v))) {
				u0--;
			}
			while (cells.contains(cellKey(u1 + 1, v))) {
				u1++;
			}
			int v0 = v;
			int v1 = v;
			while (cellRow(cells, u0, u1, v0 - 1)) {
				v0--;
			}
			while (cellRow(cells, u0, u1, v1 + 1)) {
				v1++;
			}
			for (int vv = v0; vv <= v1; vv++) {
				for (int uu = u0; uu <= u1; uu++) {
					cells.remove(cellKey(uu, vv));
				}
			}
			faces.add(box(axis, w, w + 1, u0, u1 + 1, v0, v1 + 1, 1.0 / 16.0, dir));
			// The surface's edges lie on the rectangles' borders: test those.
			for (int uu = u0; uu <= u1; uu++) {
				fineEdge(uAxis(axis), point(axis, surface, uu, v0));
				fineEdge(uAxis(axis), point(axis, surface, uu, v1 + 1));
			}
			for (int vv = v0; vv <= v1; vv++) {
				fineEdge(vAxis(axis), point(axis, surface, u0, vv));
				fineEdge(vAxis(axis), point(axis, surface, u1 + 1, vv));
			}
		}
	}

	private static long cellKey(int u, int v) {
		return ((long) u << 32) | (v & 0xFFFFFFFFL);
	}

	private static boolean cellRow(LongOpenHashSet cells, int u0, int u1, int v) {
		for (int u = u0; u <= u1; u++) {
			if (!cells.contains(cellKey(u, v))) {
				return false;
			}
		}
		return true;
	}

	private static int uAxis(int axis) {
		return axis == 0 ? 1 : 0;
	}

	private static int vAxis(int axis) {
		return axis == 2 ? 1 : 2;
	}

	private static int[] point(int axis, int w, int u, int v) {
		return switch (axis) {
			case 0 -> new int[] {w, u, v};
			case 1 -> new int[] {u, w, v};
			default -> new int[] {u, v, w};
		};
	}

	private void fineEdge(int axis, int[] p) {
		fineEdge(axis, p[0], p[1], p[2]);
	}

	/** A 1/16-long edge starting at (x, y, z) along {@code axis}: kept when the surface turns there. */
	private void fineEdge(int axis, int x, int y, int z) {
		boolean a;
		boolean b;
		boolean c;
		boolean d;
		switch (axis) {
			case 0 -> { a = occ(x, y - 1, z - 1); b = occ(x, y, z - 1); c = occ(x, y - 1, z); d = occ(x, y, z); }
			case 1 -> { a = occ(x - 1, y, z - 1); b = occ(x, y, z - 1); c = occ(x - 1, y, z); d = occ(x, y, z); }
			default -> { a = occ(x - 1, y - 1, z); b = occ(x, y - 1, z); c = occ(x - 1, y, z); d = occ(x, y, z); }
		}
		if (!silhouette(a, b, c, d)) {
			return;
		}
		switch (axis) {
			case 0 -> addSegment(0, y, z, x, x + 1);
			case 1 -> addSegment(1, x, z, y, y + 1);
			default -> addSegment(2, x, y, z, z + 1);
		}
	}

	/** A line piece along {@code axis}, at the two other coordinates (a, b), from start to end, in 1/16. */
	private void addSegment(int axis, int a, int b, int start, int end) {
		segments.get(axis).computeIfAbsent(cellKey(a, b), k -> new LongArrayList()).add(cellKey(start, end));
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
					double from = start * unit;
					double to = end * unit;
					out.add(switch (axis) {
						case 0 -> new Line(new Vec3(from, a, b), new Vec3(to, a, b));
						case 1 -> new Line(new Vec3(a, from, b), new Vec3(a, to, b));
						default -> new Line(new Vec3(a, b, from), new Vec3(a, b, to));
					});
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
