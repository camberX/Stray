package dev.stray.client.render;

import it.unimi.dsi.fastutil.longs.Long2ByteOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Which parts of the blocks near you a click can reach, past the blocks and mobs in front of them.
 *
 * Everything in the way is made of boxes, and what a box hides of a flat face is a convex shape, so
 * it is cut out of the face exactly. {@link #scan} reads the world on the render thread,
 * {@link #find} does the work on any thread. What is open is cut again where your reach ends: a
 * sphere around your eye, so a circle on every flat face.
 */
final class EspParts {
	static final byte OPEN = 1;
	static final byte COVERED = 2;
	static final byte PARTLY = 3;
	/** Fully open and in reach. */
	static final byte REACHED = 4;
	/** Blocks up to this far from your eye are cut up. */
	static final double RADIUS = 8.0;

	private static final double EPSILON = 1.0e-4;
	/** Pieces smaller than this (in blocks²) are dropped. */
	private static final double MIN_AREA = 1.0e-5;
	/** A block counts as fully open or covered when less than this share of it is not. */
	private static final double IGNORED_SHARE = 0.02;

	/** Corners of the edge of your reach on a face. */
	private static final int CIRCLE_POINTS = 64;

	private static final double[][] NO_BOXES = new double[0][];
	private static final Map<VoxelShape, double[][]> BOXES = new IdentityHashMap<>();
	private static final int MAX_BOXES = 1024;

	/** The boxes ({min x, y, z, max x, y, z} inside the block) of a cube of blocks around your eye. */
	record Scan(int x, int y, int z, int size, double[][][] boxes) {
		double[][] at(int bx, int by, int bz) {
			int dx = bx - x;
			int dy = by - y;
			int dz = bz - z;
			if (dx < 0 || dy < 0 || dz < 0 || dx >= size || dy >= size || dz >= size) {
				return NO_BOXES;
			}
			double[][] found = boxes[(dx * size + dy) * size + dz];
			return found == null ? NO_BOXES : found;
		}
	}

	/** What each near block is, and the pieces of the partly covered ones (open ones in and out of reach). */
	record Result(Long2ByteOpenHashMap states, ShapeMesher.Mesh reached, ShapeMesher.Mesh open, ShapeMesher.Mesh covered) {
	}

	static final Result NONE = new Result(new Long2ByteOpenHashMap(), ShapeMesher.EMPTY, ShapeMesher.EMPTY, ShapeMesher.EMPTY);

	private EspParts() {
	}

	// ------------------------------------------------------------------ reading the world

	/** The last scan, kept: a block is read once, and again only when it changes. Render thread only. */
	private static Scan kept;
	private static ClientLevel keptLevel;
	/** Changed blocks, and chunk columns that loaded, since then. */
	private static final LongOpenHashSet CHANGED = new LongOpenHashSet();
	private static final LongOpenHashSet LOADED = new LongOpenHashSet();

	/** Render thread only. */
	static void onBlockChanged(BlockPos pos) {
		Scan scan = kept;
		if (scan != null && pos.getX() >= scan.x && pos.getY() >= scan.y && pos.getZ() >= scan.z
			&& pos.getX() < scan.x + scan.size && pos.getY() < scan.y + scan.size && pos.getZ() < scan.z + scan.size) {
			CHANGED.add(pos.asLong());
		}
	}

	/** Render thread only. */
	static void onChunkLoaded(int chunkX, int chunkZ) {
		if (kept != null) {
			LOADED.add(chunk(chunkX, chunkZ));
		}
	}

	private static long chunk(int x, int z) {
		return (long) x << 32 | z & 0xFFFFFFFFL;
	}

	/** The blocks around the eye; the same object as long as nothing in it changed. Render thread only. */
	static Scan scan(ClientLevel level, Vec3 eye) {
		int reach = (int) Math.ceil(RADIUS) + 1;
		int size = reach * 2 + 1;
		int x0 = (int) Math.floor(eye.x) - reach;
		int y0 = (int) Math.floor(eye.y) - reach;
		int z0 = (int) Math.floor(eye.z) - reach;
		Scan old = keptLevel == level ? kept : null;
		if (old != null && old.x == x0 && old.y == y0 && old.z == z0 && CHANGED.isEmpty() && LOADED.isEmpty()) {
			return old;
		}
		// Always a new array: another thread may still be reading the old one.
		double[][][] boxes = new double[size * size * size][][];
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		int i = 0;
		for (int x = x0; x < x0 + size; x++) {
			for (int y = y0; y < y0 + size; y++) {
				for (int z = z0; z < z0 + size; z++, i++) {
					if (old != null && x >= old.x && y >= old.y && z >= old.z && x < old.x + size && y < old.y + size && z < old.z + size
						&& (CHANGED.isEmpty() || !CHANGED.contains(BlockPos.asLong(x, y, z)))
						&& (LOADED.isEmpty() || !LOADED.contains(chunk(x >> 4, z >> 4)))) {
						boxes[i] = old.boxes[((x - old.x) * size + y - old.y) * size + z - old.z];
						continue;
					}
					BlockState state = level.getBlockState(pos.set(x, y, z));
					// Grass, vines and the like hide nothing: you see the gemstone past them.
					if (!state.isAir() && !state.getCollisionShape(level, pos).isEmpty()) {
						boxes[i] = boxes(state.getShape(level, pos));
					}
				}
			}
		}
		CHANGED.clear();
		LOADED.clear();
		keptLevel = level;
		kept = new Scan(x0, y0, z0, size, boxes);
		return kept;
	}

	/** Lets go of the world. */
	static void forgetScan() {
		kept = null;
		keptLevel = null;
		CHANGED.clear();
		LOADED.clear();
	}

	private static double[][] boxes(VoxelShape shape) {
		if (shape.isEmpty()) {
			return null;
		}
		double[][] known = BOXES.get(shape);
		if (known == null) {
			known = shape.toAabbs().stream().map(b -> new double[] {b.minX, b.minY, b.minZ, b.maxX, b.maxY, b.maxZ}).toArray(double[][]::new);
			if (BOXES.size() >= MAX_BOXES) {
				BOXES.clear();
			}
			BOXES.put(shape, known);
		}
		return known;
	}

	/** Boxes of the mobs and players that take your clicks (dying ones do too); render thread only. */
	static List<AABB> mobs(ClientLevel level, Player player, Vec3 eye) {
		List<AABB> out = new ArrayList<>();
		// Armor stands are pets, name tags and other decoration here.
		for (LivingEntity mob : level.getEntitiesOfClass(LivingEntity.class, new AABB(eye, eye).inflate(RADIUS),
			e -> e != player && e.isPickable() && !(e instanceof ArmorStand))) {
			AABB box = mob.getBoundingBox().inflate(mob.getPickRadius());
			if (!box.contains(eye)) {
				out.add(box);
			}
		}
		return out;
	}

	// ------------------------------------------------------------------ cutting

	private record Point(double u, double v) {
	}

	/** A piece's flat surface: its axis, which way it faces, and where it is. */
	private record Plane(int axis, int sign, long at) {
	}

	/**
	 * Cuts up the blocks near the eye. Blocks of {@code vein} never cover each other (gemstone is
	 * glass: you see through it) unless {@code solid} (titanium; only blocks that touch count as one
	 * body then), but where they touch there is no surface at all. Without {@code walls} nothing
	 * covers anything (the walls do that on screen) and only your reach cuts. {@code seen} says
	 * whether a block behind others of its vein is in the open; safe to call from any thread.
	 */
	static Result find(Vec3 eye, List<BlockPos> blocks, LongOpenHashSet vein, Scan scan, List<AABB> mobs, double reach, boolean solid, boolean walls,
		java.util.function.Predicate<BlockPos> seen) {
		Cutter cutter = new Cutter(new double[] {eye.x, eye.y, eye.z}, vein, scan, reach, solid, walls, seen);
		for (AABB mob : mobs) {
			cutter.mobs.add(new double[] {mob.minX, mob.minY, mob.minZ, mob.maxX, mob.maxY, mob.maxZ});
		}
		Long2ByteOpenHashMap states = new Long2ByteOpenHashMap();
		for (BlockPos pos : blocks) {
			double distance = pos.distToCenterSqr(eye);
			if (distance <= RADIUS * RADIUS) {
				byte state = cutter.cut(pos);
				if (state != 0) {
					states.put(pos.asLong(), state);
				}
			} else if (distance <= (RADIUS + 1) * (RADIUS + 1)) {
				cutter.addWhole(cutter.faces(pos));
			}
		}
		// Lines two of them share go to the first.
		Set<ShapeMesher.Line> drawn = new HashSet<>();
		ShapeMesher.Mesh reached = mesh(cutter.reached, cutter.whole, drawn);
		ShapeMesher.Mesh open = mesh(cutter.open, cutter.whole, drawn);
		return new Result(states, reached, open, mesh(cutter.covered, cutter.whole, drawn));
	}

	/** One flat side of a block (without what touches it): {@code distance} from the eye, below 0 if it faces away. */
	private record Side(Plane plane, double at, double distance, double[] box, List<List<Point>> surface) {
	}

	private static final class Cutter {
		final double[] eye;
		final LongOpenHashSet vein;
		final Scan scan;
		final double reach;
		final boolean solid;
		final boolean walls;
		final java.util.function.Predicate<BlockPos> seen;
		final List<double[]> mobs = new ArrayList<>();
		final Map<Plane, List<List<Point>>> reached = new HashMap<>();
		final Map<Plane, List<List<Point>>> open = new HashMap<>();
		final Map<Plane, List<List<Point>>> covered = new HashMap<>();
		/** Sides of blocks that are not cut: no line where a piece goes on into them. */
		final Map<Plane, List<List<Point>>> whole = new HashMap<>();

		Cutter(double[] eye, LongOpenHashSet vein, Scan scan, double reach, boolean solid, boolean walls, java.util.function.Predicate<BlockPos> seen) {
			this.eye = eye;
			this.vein = vein;
			this.scan = scan;
			this.reach = reach;
			this.solid = solid;
			this.walls = walls;
			this.seen = seen;
		}

		List<Side> faces(BlockPos pos) {
			double[][] own = scan.at(pos.getX(), pos.getY(), pos.getZ());
			List<Side> sides = new ArrayList<>();
			for (double[] local : own) {
				double[] box = moved(local, pos.getX(), pos.getY(), pos.getZ());
				for (int axis = 0; axis < 3; axis++) {
					for (int sign = -1; sign <= 1; sign += 2) {
						double plane = sign > 0 ? box[axis + 3] : box[axis];
						int u = (axis + 1) % 3;
						int v = (axis + 2) % 3;
						List<Point> square = List.of(new Point(box[u], box[v]), new Point(box[u + 3], box[v]),
							new Point(box[u + 3], box[v + 3]), new Point(box[u], box[v + 3]));
						List<List<Point>> surface = surface(square, box, local, own, pos, vein, scan, axis, sign, plane);
						if (!surface.isEmpty()) {
							sides.add(new Side(new Plane(axis, sign, Math.round(plane * 4096.0)), plane, sign * (eye[axis] - plane), box, surface));
						}
					}
				}
			}
			return sides;
		}

		void addWhole(List<Side> sides) {
			for (Side side : sides) {
				add(whole, side.plane, side.surface);
			}
		}

		byte cut(BlockPos pos) {
			List<Side> sides = faces(pos);
			List<List<List<Point>>> openParts = new ArrayList<>();
			List<List<List<Point>>> coveredParts = new ArrayList<>();
			double openArea = 0;
			double coveredArea = 0;
			for (Side side : sides) {
				List<List<Point>> parts = List.of();
				List<List<Point>> rest = List.of();
				if (side.distance > EPSILON) {
					parts = side.surface;
					if (walls) {
						int axis = side.plane.axis;
						int sign = side.plane.sign;
						for (double[] mob : mobs) {
							parts = subtract(parts, shadow(mob, eye, axis, sign, side.at, side.distance, side.box));
						}
						parts = cutBlocks(parts, eye, pos, vein, solid, scan, axis, sign, side.at, side.distance, side.box);
						rest = side.surface;
						for (List<Point> part : parts) {
							rest = subtract(rest, part);
						}
					}
				}
				openArea += area(parts);
				coveredArea += area(rest);
				openParts.add(parts);
				coveredParts.add(rest);
			}
			double total = openArea + coveredArea;
			// Only its far sides are left: you see those through the rest of the vein, if it is glass.
			boolean behind = total < MIN_AREA;
			if (behind && (solid || !seen.test(pos))) {
				addWhole(sides);
				return 0;
			}
			if (!behind && openArea < total * IGNORED_SHARE) {
				addWhole(sides);
				return COVERED;
			}
			boolean covers = !behind && coveredArea >= total * IGNORED_SHARE;
			// In the open the sides facing away are drawn too (you see them through the block).
			double in = 0;
			double out = 0;
			List<List<List<Point>>> near = new ArrayList<>();
			List<List<List<Point>>> far = new ArrayList<>();
			for (int i = 0; i < sides.size(); i++) {
				List<List<List<Point>>> split = byReach(covers ? openParts.get(i) : sides.get(i).surface, sides.get(i));
				near.add(split.get(0));
				far.add(split.get(1));
				in += area(split.get(0));
				out += area(split.get(1));
			}
			if (in + out < MIN_AREA) {
				return 0;
			}
			if (!covers && (in < MIN_AREA || out < MIN_AREA)) {
				addWhole(sides);
				return in < MIN_AREA ? OPEN : REACHED;
			}
			for (int i = 0; i < sides.size(); i++) {
				Plane plane = sides.get(i).plane;
				add(reached, plane, near.get(i));
				add(open, plane, far.get(i));
				if (covers) {
					add(covered, plane, coveredParts.get(i));
				}
			}
			return PARTLY;
		}

		/** The pieces of a side in reach, and those out of it. */
		private List<List<List<Point>>> byReach(List<List<Point>> parts, Side side) {
			double left = reach * reach - side.distance * side.distance;
			if (parts.isEmpty() || left <= 0) {
				return List.of(List.of(), parts);
			}
			double u = eye[(side.plane.axis + 1) % 3];
			double v = eye[(side.plane.axis + 2) % 3];
			List<List<Point>> in = new ArrayList<>();
			List<List<Point>> out = new ArrayList<>();
			List<Point> circle = null;
			for (List<Point> part : parts) {
				boolean inside = true;
				for (Point p : part) {
					inside &= (p.u - u) * (p.u - u) + (p.v - v) * (p.v - v) <= left;
				}
				if (inside) {
					in.add(part);
					continue;
				}
				if (distanceSqr(part, u, v) >= left) {
					out.add(part);
					continue;
				}
				if (circle == null) {
					circle = circle(u, v, Math.sqrt(left));
				}
				List<Point> piece = part;
				for (int i = 0; i < circle.size() && piece != null; i++) {
					piece = half(piece, circle.get(i), circle.get((i + 1) % circle.size()));
				}
				if (piece != null) {
					in.add(piece);
				}
				out.addAll(subtract(List.of(part), circle));
			}
			return List.of(in, out);
		}
	}

	private static List<Point> circle(double u, double v, double radius) {
		List<Point> out = new ArrayList<>(CIRCLE_POINTS);
		for (int i = 0; i < CIRCLE_POINTS; i++) {
			double angle = 2 * Math.PI * i / CIRCLE_POINTS;
			out.add(new Point(u + radius * Math.cos(angle), v + radius * Math.sin(angle)));
		}
		return out;
	}

	private static void add(Map<Plane, List<List<Point>>> to, Plane plane, List<List<Point>> parts) {
		if (!parts.isEmpty()) {
			to.computeIfAbsent(plane, k -> new ArrayList<>()).addAll(parts);
		}
	}

	/** The face without what touches it of the block's own other boxes and of the vein's next block. */
	private static List<List<Point>> surface(List<Point> square, double[] box, double[] local, double[][] own, BlockPos pos,
		LongOpenHashSet vein, Scan scan, int axis, int sign, double plane) {
		List<List<Point>> parts = List.of(square);
		for (double[] other : own) {
			if (other != local) {
				parts = touching(parts, moved(other, pos.getX(), pos.getY(), pos.getZ()), axis, sign, plane);
			}
		}
		int nx = pos.getX() + (axis == 0 ? sign : 0);
		int ny = pos.getY() + (axis == 1 ? sign : 0);
		int nz = pos.getZ() + (axis == 2 ? sign : 0);
		if (vein.contains(BlockPos.asLong(nx, ny, nz))) {
			for (double[] other : scan.at(nx, ny, nz)) {
				parts = touching(parts, moved(other, nx, ny, nz), axis, sign, plane);
			}
		}
		return parts;
	}

	private static List<List<Point>> touching(List<List<Point>> parts, double[] box, int axis, int sign, double plane) {
		double near = sign > 0 ? box[axis] : box[axis + 3];
		double far = sign > 0 ? box[axis + 3] : box[axis];
		if (sign * (near - plane) > EPSILON || sign * (far - plane) <= EPSILON) {
			return parts;
		}
		int u = (axis + 1) % 3;
		int v = (axis + 2) % 3;
		return subtract(parts, List.of(new Point(box[u], box[v]), new Point(box[u + 3], box[v]),
			new Point(box[u + 3], box[v + 3]), new Point(box[u], box[v + 3])));
	}

	/** Cuts away what the blocks between the eye and the face hide, nearest to the face first. */
	private static List<List<Point>> cutBlocks(List<List<Point>> parts, double[] eye, BlockPos pos, LongOpenHashSet vein, boolean solid, Scan scan,
		int axis, int sign, double plane, double distance, double[] box) {
		int[] at = {pos.getX(), pos.getY(), pos.getZ()};
		int[] eyeAt = {(int) Math.floor(eye[0]), (int) Math.floor(eye[1]), (int) Math.floor(eye[2])};
		int u = (axis + 1) % 3;
		int v = (axis + 2) % 3;
		int stepU = eyeAt[u] >= at[u] ? 1 : -1;
		int stepV = eyeAt[v] >= at[v] ? 1 : -1;
		int[] cell = new int[3];
		for (int w = at[axis]; sign * (eyeAt[axis] - w) >= 0; w += sign) {
			for (int cu = at[u]; stepU * (eyeAt[u] - cu) >= 0; cu += stepU) {
				for (int cv = at[v]; stepV * (eyeAt[v] - cv) >= 0; cv += stepV) {
					cell[axis] = w;
					cell[u] = cu;
					cell[v] = cv;
					double[][] boxes = scan.at(cell[0], cell[1], cell[2]);
					if (boxes.length == 0 || vein.contains(BlockPos.asLong(cell[0], cell[1], cell[2])) && (!solid || touches(pos, cell[0], cell[1], cell[2])) || w == at[axis] && cu == at[u] && cv == at[v]) {
						continue;
					}
					for (double[] local : boxes) {
						double[] other = moved(local, cell[0], cell[1], cell[2]);
						if (eye[0] >= other[0] && eye[0] <= other[3] && eye[1] >= other[1] && eye[1] <= other[4] && eye[2] >= other[2] && eye[2] <= other[5]) {
							continue; // your head is in it: it would hide everything
						}
						parts = subtract(parts, shadow(other, eye, axis, sign, plane, distance, box));
						if (parts.isEmpty()) {
							return parts;
						}
					}
				}
			}
		}
		return parts;
	}

	/** Whether a block is next to this one, corners included. */
	static boolean touches(BlockPos pos, int x, int y, int z) {
		return Math.abs(pos.getX() - x) <= 1 && Math.abs(pos.getY() - y) <= 1 && Math.abs(pos.getZ() - z) <= 1;
	}

	private static double[] moved(double[] box, int x, int y, int z) {
		return new double[] {box[0] + x, box[1] + y, box[2] + z, box[3] + x, box[4] + y, box[5] + z};
	}

	/** What a box hides of the face's plane as seen from the eye, or null if nothing near the face. */
	private static List<Point> shadow(double[] other, double[] eye, int axis, int sign, double plane, double distance, double[] face) {
		double a = sign * (other[axis] - plane);
		double b = sign * (other[axis + 3] - plane);
		double low = Math.max(Math.min(a, b), 0);
		double high = Math.min(Math.max(a, b), distance - EPSILON);
		if (high - low <= EPSILON) {
			return null;
		}
		int u = (axis + 1) % 3;
		int v = (axis + 2) % 3;
		// Every line from the eye to the face stays between the two.
		if (other[u + 3] <= Math.min(eye[u], face[u]) || other[u] >= Math.max(eye[u], face[u + 3])
			|| other[v + 3] <= Math.min(eye[v], face[v]) || other[v] >= Math.max(eye[v], face[v + 3])) {
			return null;
		}
		List<Point> corners = new ArrayList<>(8);
		for (double height : new double[] {low, high}) {
			double scale = distance / (distance - height);
			double u0 = eye[u] + (other[u] - eye[u]) * scale;
			double u1 = eye[u] + (other[u + 3] - eye[u]) * scale;
			double v0 = eye[v] + (other[v] - eye[v]) * scale;
			double v1 = eye[v] + (other[v + 3] - eye[v]) * scale;
			corners.add(new Point(u0, v0));
			corners.add(new Point(u0, v1));
			corners.add(new Point(u1, v0));
			corners.add(new Point(u1, v1));
		}
		return hull(corners);
	}

	// ------------------------------------------------------------------ convex shapes, counterclockwise

	private static double cross(Point a, Point b, Point p) {
		return (b.u - a.u) * (p.v - a.v) - (b.v - a.v) * (p.u - a.u);
	}

	private static List<Point> hull(List<Point> points) {
		points.sort((a, b) -> a.u != b.u ? Double.compare(a.u, b.u) : Double.compare(a.v, b.v));
		Point[] out = new Point[points.size() * 2];
		int n = 0;
		for (int pass = 0, floor = 0; pass < 2; pass++, floor = n) {
			for (int i = 0; i < points.size(); i++) {
				Point p = points.get(pass == 0 ? i : points.size() - 1 - i);
				while (n >= floor + 2 && cross(out[n - 2], out[n - 1], p) <= 0) {
					n--;
				}
				out[n++] = p;
			}
			n--; // the other pass starts with it
		}
		return List.of(java.util.Arrays.copyOf(out, n));
	}

	private static List<List<Point>> subtract(List<List<Point>> parts, List<Point> hole) {
		if (hole == null || hole.size() < 3 || parts.isEmpty()) {
			return parts;
		}
		List<List<Point>> out = new ArrayList<>(parts.size());
		for (List<Point> part : parts) {
			List<List<Point>> pieces = new ArrayList<>(4);
			List<Point> inside = part;
			for (int i = 0; i < hole.size() && inside != null; i++) {
				Point a = hole.get(i);
				Point b = hole.get((i + 1) % hole.size());
				List<Point> outside = half(inside, b, a);
				if (outside != null) {
					pieces.add(outside);
				}
				inside = half(inside, a, b);
			}
			if (inside == null) {
				out.add(part); // the hole misses it: keep it whole
			} else {
				out.addAll(pieces);
			}
		}
		return out;
	}

	/** The part left of the line from a to b, or null if (nearly) nothing is. */
	private static List<Point> half(List<Point> part, Point a, Point b) {
		List<Point> out = new ArrayList<>(part.size() + 1);
		double tolerance = 1.0e-9 * Math.max(1.0, Math.abs(b.u - a.u) + Math.abs(b.v - a.v));
		for (int i = 0; i < part.size(); i++) {
			Point p = part.get(i);
			Point q = part.get((i + 1) % part.size());
			double sp = cross(a, b, p);
			double sq = cross(a, b, q);
			if (sp >= -tolerance) {
				out.add(p);
			}
			if (sp > tolerance && sq < -tolerance || sp < -tolerance && sq > tolerance) {
				double t = sp / (sp - sq);
				out.add(new Point(p.u + (q.u - p.u) * t, p.v + (q.v - p.v) * t));
			}
		}
		return out.size() < 3 || size(out) < MIN_AREA ? null : out;
	}

	/** From a point in the same plane to the nearest point of the piece; 0 inside it. */
	private static double distanceSqr(List<Point> part, double u, double v) {
		Point p = new Point(u, v);
		boolean inside = true;
		double best = Double.MAX_VALUE;
		for (int i = 0; i < part.size(); i++) {
			Point a = part.get(i);
			Point b = part.get((i + 1) % part.size());
			inside &= cross(a, b, p) >= 0;
			double du = b.u - a.u;
			double dv = b.v - a.v;
			double length = du * du + dv * dv;
			double t = length == 0 ? 0 : Math.clamp(((u - a.u) * du + (v - a.v) * dv) / length, 0.0, 1.0);
			double eu = a.u + du * t - u;
			double ev = a.v + dv * t - v;
			best = Math.min(best, eu * eu + ev * ev);
		}
		return inside ? 0 : best;
	}

	private static double size(List<Point> part) {
		double sum = 0;
		Point a = part.get(0);
		for (int i = 1; i + 1 < part.size(); i++) {
			sum += cross(a, part.get(i), part.get(i + 1));
		}
		return sum / 2;
	}

	private static double area(List<List<Point>> parts) {
		double sum = 0;
		for (List<Point> part : parts) {
			sum += size(part);
		}
		return sum;
	}

	// ------------------------------------------------------------------ mesh

	private static ShapeMesher.Mesh mesh(Map<Plane, List<List<Point>>> planes, Map<Plane, List<List<Point>>> whole, Set<ShapeMesher.Line> drawn) {
		List<ShapeMesher.Face> faces = new ArrayList<>();
		List<ShapeMesher.Line> lines = new ArrayList<>();
		planes.forEach((plane, parts) -> {
			List<List<Point>> around = new ArrayList<>(parts);
			around.addAll(whole.getOrDefault(plane, List.of()));
			double[][] bounds = new double[around.size()][];
			for (int i = 0; i < bounds.length; i++) {
				bounds[i] = bounds(around.get(i));
			}
			int at = 0;
			for (List<Point> part : parts) {
				int n = part.size();
				// Only pieces that touch this one can go on behind its sides.
				double[] mine = bounds[at++];
				List<List<Point>> next = new ArrayList<>();
				for (int i = 0; i < bounds.length; i++) {
					double[] other = bounds[i];
					if (other[0] <= mine[2] + EPSILON && other[2] >= mine[0] - EPSILON && other[1] <= mine[3] + EPSILON && other[3] >= mine[1] - EPSILON) {
						next.add(around.get(i));
					}
				}
				for (int i = 1; i < n - 1; i += 2) {
					Vec3 first = world(plane, part.get(0));
					Vec3 second = world(plane, part.get(i));
					Vec3 third = world(plane, part.get(i + 1));
					Vec3 fourth = world(plane, part.get(Math.min(i + 2, n - 1)));
					// The pieces turn the same way on every side; the faces have to be wound outwards.
					faces.add(plane.sign > 0 ? new ShapeMesher.Face(first, second, third, fourth) : new ShapeMesher.Face(first, fourth, third, second));
				}
				for (int i = 0; i < n; i++) {
					border(plane, part, part.get(i), part.get((i + 1) % n), next, lines, drawn);
				}
			}
		});
		return faces.isEmpty() ? ShapeMesher.EMPTY : new ShapeMesher.Mesh(List.copyOf(faces), List.copyOf(lines), false);
	}

	private static double[] bounds(List<Point> part) {
		double[] out = {Double.MAX_VALUE, Double.MAX_VALUE, -Double.MAX_VALUE, -Double.MAX_VALUE};
		for (Point p : part) {
			out[0] = Math.min(out[0], p.u);
			out[1] = Math.min(out[1], p.v);
			out[2] = Math.max(out[2], p.u);
			out[3] = Math.max(out[3], p.v);
		}
		return out;
	}

	/** Adds a side of a piece, without the stretches where another piece goes on behind it. */
	private static void border(Plane plane, List<Point> part, Point a, Point b, List<List<Point>> parts,
		List<ShapeMesher.Line> lines, Set<ShapeMesher.Line> drawn) {
		double du = b.u - a.u;
		double dv = b.v - a.v;
		double length = Math.sqrt(du * du + dv * dv);
		if (length < 1.0e-3) {
			return;
		}
		du /= length;
		dv /= length;
		List<double[]> hidden = new ArrayList<>();
		for (List<Point> other : parts) {
			if (other == part) {
				continue;
			}
			for (int i = 0; i < other.size(); i++) {
				Point p = other.get(i);
				Point q = other.get((i + 1) % other.size());
				if (Math.abs((p.u - a.u) * dv - (p.v - a.v) * du) > 1.0e-4 || Math.abs((q.u - a.u) * dv - (q.v - a.v) * du) > 1.0e-4) {
					continue;
				}
				double end = (p.u - a.u) * du + (p.v - a.v) * dv;
				double start = (q.u - a.u) * du + (q.v - a.v) * dv;
				if (start < end) { // runs the other way: it lies on the other side
					hidden.add(new double[] {start, end});
				}
			}
		}
		hidden.sort((x, y) -> Double.compare(x[0], y[0]));
		double at = 0;
		for (double[] gap : hidden) {
			line(plane, a, du, dv, at, Math.min(gap[0], length), lines, drawn);
			at = Math.max(at, gap[1]);
		}
		line(plane, a, du, dv, at, length, lines, drawn);
	}

	private static void line(Plane plane, Point a, double du, double dv, double from, double to, List<ShapeMesher.Line> lines, Set<ShapeMesher.Line> drawn) {
		if (to - from < 1.0e-3) {
			return;
		}
		Vec3 p = world(plane, new Point(a.u + du * from, a.v + dv * from));
		Vec3 q = world(plane, new Point(a.u + du * to, a.v + dv * to));
		boolean swap = p.x != q.x ? p.x > q.x : p.y != q.y ? p.y > q.y : p.z > q.z;
		ShapeMesher.Line line = swap ? new ShapeMesher.Line(q, p) : new ShapeMesher.Line(p, q);
		if (drawn.add(line)) {
			lines.add(line);
		}
	}

	/** Rounded a little, so the same corner reached from two faces is the same point. */
	private static Vec3 world(Plane plane, Point p) {
		double w = plane.at / 4096.0;
		double u = Math.round(p.u * 4096.0) / 4096.0;
		double v = Math.round(p.v * 4096.0) / 4096.0;
		return switch (plane.axis) {
			case 0 -> new Vec3(w, u, v);
			case 1 -> new Vec3(v, w, u);
			default -> new Vec3(u, v, w);
		};
	}
}
