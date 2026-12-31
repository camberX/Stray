package dev.stray.client.dungeon;

import java.util.ArrayList;
import java.util.List;

/** Quickest warps from where you stand to a route, without skipping anything on it. Works on a copy of the room, so it can run off the game thread. */
final class Shortcut {
	static final byte AIR = 0, FULL = 1, OTHER = 2, HARD = 3; // HARD: a Dungeonbreaker cannot mine it
	private static final double[] EYES = {1.27, 1.54}; // sneaking, as the client and as the server see it
	private static final double RANGE = 55, NEAR = 2.5, WARP = 0.6, TURN = 0.0015; // seconds; turning per degree
	private static final int JOINS = 6;

	/** Extra landings to use before route point number join; none when join is already in view. */
	record Way(List<int[]> landings, int join) {}

	private final int x0, z0, sx, sz, h;
	private final byte[] cells;
	private long until;

	Shortcut(int x0, int z0, int sx, int sz, int h, byte[] cells) {
		this.x0 = x0;
		this.z0 = z0;
		this.sx = sx;
		this.sz = sz;
		this.h = h;
		this.cells = cells;
	}

	static int index(int x, int y, int z, int sz, int h) {
		return (x * sz + z) * h + y;
	}

	private byte at(int x, int y, int z) {
		x -= x0;
		z -= z0;
		return x < 0 || z < 0 || x >= sx || z >= sz || y < 0 || y >= h ? HARD : cells[index(x, y, z, sz, h)];
	}

	/**
	 * From these feet to points[0..last], where points[last] is the first one that must not be skipped.
	 * keepOff: {x, y, z, distance} spots no extra landing may be close to. Null when nothing is found.
	 */
	Way find(double fx, double fy, double fz, List<int[]> points, int last, List<double[]> keepOff, long budgetMs) {
		until = System.nanoTime() + budgetMs * 1_000_000;
		double[] from = {fx, fy, fz};
		int first = Math.max(0, last - JOINS + 1);
		double best = Double.MAX_VALUE;
		Way way = null;
		for (int j = first; j <= last; j++) {
			if (!sees(from, points.get(j), 3)) continue;
			double cost = WARP * (1 + last - j);
			if (cost < best) {
				best = cost;
				way = new Way(List.of(), j);
			}
		}
		if (best <= WARP) return way;

		List<int[]> spots = spots(points, keepOff), near = new ArrayList<>();
		for (int[] a : spots) if (sees(from, a, 5)) near.add(a);
		// every landing that sees the route, with the best place to join
		List<int[]> joins = new ArrayList<>();
		List<Integer> joinAt = new ArrayList<>();
		for (int[] a : spots) {
			for (int j = last; j >= first; j--) {
				if (!sees(feet(a), points.get(j), 4)) continue;
				joins.add(a);
				joinAt.add(j);
				break;
			}
		}
		java.util.Set<int[]> reachable = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
		reachable.addAll(near);
		for (int i = 0; i < joins.size(); i++) {
			int[] a = joins.get(i);
			if (!reachable.contains(a)) continue;
			int j = joinAt.get(i);
			double cost = WARP * (2 + last - j) + TURN * turn(from, a, points.get(j));
			if (cost < best) {
				best = cost;
				way = new Way(List.of(a), j);
			}
		}
		for (int i = 0; i < joins.size() && best > WARP * 3; i++) {
			int[] b = joins.get(i);
			int j = joinAt.get(i);
			double least = WARP * (3 + last - j);
			if (least >= best) continue;
			if (System.nanoTime() > until) return way;
			for (int[] a : near) {
				if (a == b) continue;
				double cost = least + TURN * (turn(from, a, b) + turn(feet(a), b, points.get(j)));
				if (cost >= best || !sees(feet(a), b, 5)) continue;
				best = cost;
				way = new Way(List.of(a, b), j);
			}
		}
		return way != null ? way : three(from, points, near, spots, joins, joinAt, last);
	}

	/** Only when two extra landings are not enough: the first way found, not the best one. */
	private Way three(double[] from, List<int[]> points, List<int[]> near, List<int[]> spots, List<int[]> joins, List<Integer> joinAt, int last) {
		List<int[]> middle = new ArrayList<>(), via = new ArrayList<>();
		for (int[] m : spots) {
			if (System.nanoTime() > until) break;
			for (int[] a : near) {
				if (a == m || !sees(feet(a), m, 5)) continue;
				middle.add(m);
				via.add(a);
				break;
			}
		}
		for (int j = last; j >= 0; j--) {
			for (int i = 0; i < joins.size(); i++) {
				if (joinAt.get(i) != j) continue;
				int[] b = joins.get(i);
				for (int k = 0; k < middle.size(); k++) {
					if (System.nanoTime() > until) return null;
					int[] m = middle.get(k);
					if (m != b && via.get(k) != b && sees(feet(m), b, 5)) return new Way(List.of(via.get(k), m, b), j);
				}
			}
		}
		return null;
	}

	/**
	 * Landings from these feet to target, as many as it takes, target included. Searched from the target back. May need a few
	 * steps on foot or a hole mined before the first is in view, so ways without either win. Null when there is none, or time
	 * runs out first.
	 */
	Exit out(double fx, double fy, double fz, int[] target, long budgetMs) {
		until = System.nanoTime() + budgetMs * 1_000_000;
		List<double[]> starts = new ArrayList<>();
		List<Integer> steps = new ArrayList<>();
		walk(fx, fy, fz, starts, steps);
		List<int[]> left = new ArrayList<>();
		for (int[] a : spots(List.of(target), List.of())) left.add(a);
		List<Hop> layer = List.of(new Hop(target, null, 1));
		Hop best = null;
		List<int[]> mine = List.of();
		double least = Double.MAX_VALUE;
		for (int warps = 1; !layer.isEmpty() && warps <= HOPS && WARP * warps < least; warps++) {
			for (int s = 0; s < starts.size(); s++) {
				double cost = WARP * warps + STEP * steps.get(s);
				if (cost >= least) break; // starts come nearest first
				for (Hop hop : layer) {
					if (!sees(starts.get(s), hop.at, 4)) continue;
					least = cost;
					best = hop;
					mine = List.of();
					break;
				}
			}
			for (Hop hop : layer) {
				if (WARP * warps + SWAP + BLOCK >= least) break;
				List<int[]> hole = hole(starts.get(0), hop.at);
				if (hole == null) continue;
				double cost = WARP * warps + SWAP + BLOCK * hole.size();
				if (cost >= least) continue;
				least = cost;
				best = hop;
				mine = hole;
			}
			List<Hop> next = new ArrayList<>();
			List<int[]> rest = new ArrayList<>();
			int skip = Math.max(1, layer.size() / WIDE);
			for (int[] a : left) {
				if (System.nanoTime() > until) return best == null ? null : new Exit(best.path(), mine);
				Hop to = null;
				for (int i = next.size() % skip; i < layer.size() && to == null; i += skip) if (sees(feet(a), layer.get(i).at, 4)) to = layer.get(i);
				if (to == null) rest.add(a);
				else next.add(new Hop(a, to, warps + 1));
			}
			layer = next;
			left = rest;
		}
		return best == null ? null : new Exit(best.path(), mine);
	}

	private static final int HOPS = 9, WIDE = 120, WALK = 14;
	private static final double STEP = 0.18, SWAP = 0.5, BLOCK = 0.15, REACH = 4.3;

	/** The landings, and what to mine from where you stand to see the first one. */
	record Exit(List<int[]> landings, List<int[]> mine) {}

	/** Up to four blocks in reach that hide b from these feet and nothing else does, or null. */
	private List<int[]> hole(double[] feet, int[] b) {
		double dx = b[0] + 0.5 - feet[0], dy = b[1] + 0.5 - feet[1] - 1.5, dz = b[2] + 0.5 - feet[2], far = dx * dx + dy * dy + dz * dz;
		if (far > RANGE * RANGE || far < 36) return null;
		for (int axis = 0; axis < 3; axis++) {
			for (int side = 0; side < 2; side++) {
				List<int[]> hole = new ArrayList<>();
				boolean good = true;
				for (int i = 0; i < 2 && good; i++) {
					double[] eye = {feet[0], feet[1] + EYES[i], feet[2]}, to = {b[0] + 0.5, b[1] + 0.5, b[2] + 0.5};
					if ((eye[axis] - b[axis] - side) * (side == 1 ? 1 : -1) <= 0.05) good = false;
					to[axis] = b[axis] + side + (side == 1 ? -0.002 : 0.002);
					good = good && dig(feet, eye, to, b, hole);
				}
				if (!good || hole.isEmpty()) continue;
				for (int[] c : hole) cells[index(c[0] - x0, c[1], c[2] - z0, sz, h)] |= 4;
				open = true;
				good = face(feet, b, axis, side, 4);
				open = false;
				for (int[] c : hole) cells[index(c[0] - x0, c[1], c[2] - z0, sz, h)] &= 3;
				if (good) return hole;
			}
		}
		return null;
	}

	private boolean open; // cells marked 4 count as mined

	private boolean dig(double[] feet, double[] eye, double[] to, int[] b, List<int[]> hole) {
		double dx = to[0] - eye[0], dy = to[1] - eye[1], dz = to[2] - eye[2], far = Math.sqrt(dx * dx + dy * dy + dz * dz);
		int[] last = {Integer.MIN_VALUE, 0, 0};
		for (double t = 0; t < REACH; t += 0.02) {
			int x = (int) Math.floor(eye[0] + dx * t / far), y = (int) Math.floor(eye[1] + dy * t / far), z = (int) Math.floor(eye[2] + dz * t / far);
			if (x == last[0] && y == last[1] && z == last[2]) continue;
			last = new int[] {x, y, z};
			byte c = at(x, y, z);
			if (c == AIR) continue;
			double u = x + 0.5 - eye[0], v = y + 0.5 - eye[1], w = z + 0.5 - eye[2];
			if (c == HARD || u * u + v * v + w * w > REACH * REACH) return false;
			if (x == (int) Math.floor(feet[0]) && z == (int) Math.floor(feet[2]) && y < feet[1]) return false;
			int[] mined = last;
			if (hole.stream().noneMatch(m -> java.util.Arrays.equals(m, mined))) hole.add(last);
			if (hole.size() > 4) return false;
		}
		return true;
	}

	private record Hop(int[] at, Hop then, int warps) {
		List<int[]> path() {
			List<int[]> all = new ArrayList<>();
			for (Hop h = this; h != null; h = h.then) all.add(h.at);
			return all;
		}
	}

	/** Where a short walk can take these feet, nearest first. */
	private void walk(double fx, double fy, double fz, List<double[]> starts, List<Integer> steps) {
		starts.add(new double[] {fx, fy, fz});
		steps.add(0);
		java.util.ArrayDeque<int[]> queue = new java.util.ArrayDeque<>();
		java.util.Set<Integer> seen = new java.util.HashSet<>();
		int[] first = {(int) Math.floor(fx), (int) Math.floor(fy + 0.1), (int) Math.floor(fz), 0};
		queue.add(first);
		seen.add(index(first[0] - x0, first[1], first[2] - z0, sz, h));
		while (!queue.isEmpty()) {
			int[] c = queue.poll();
			if (c[3] > 0) {
				starts.add(new double[] {c[0] + 0.5, c[1], c[2] + 0.5});
				steps.add(c[3]);
			}
			if (c[3] == WALK) continue;
			for (int way = 0; way < 4; way++) {
				int x = c[0] + (way == 0 ? 1 : way == 1 ? -1 : 0), z = c[2] + (way == 2 ? 1 : way == 3 ? -1 : 0);
				for (int y = c[1] + 1; y >= c[1] - 3; y--) {
					if (at(x, y - 1, z) == AIR) continue;
					boolean open = at(x, y, z) == AIR && at(x, y + 1, z) == AIR && (y <= c[1] || at(c[0], c[1] + 2, c[2]) == AIR);
					for (int k = y + 2; k <= c[1] + 1; k++) open &= at(x, k, z) == AIR;
					if (open && seen.add(index(x - x0, y, z - z0, sz, h))) queue.add(new int[] {x, y, z, c[3] + 1});
					if (at(x, y, z) == AIR || y <= c[1]) break;
				}
			}
		}
	}

	private List<int[]> spots(List<int[]> points, List<double[]> keepOff) {
		List<int[]> all = new ArrayList<>();
		for (int x = 0; x < sx; x++) {
			for (int z = 0; z < sz; z++) {
				int column = index(x, 0, z, sz, h);
				for (int y = 1; y < h - 3; y++) {
					if (cells[column + y] != FULL || cells[column + y + 1] != AIR || cells[column + y + 2] != AIR) continue;
					int[] a = {x + x0, y, z + z0};
					if (clear(a, points, keepOff)) all.add(a);
				}
			}
		}
		return all;
	}

	/** Not on or beside a route point (it would count as landing there), nor where a secret would hold the route. */
	private static boolean clear(int[] a, List<int[]> points, List<double[]> keepOff) {
		for (int[] p : points) if (Math.abs(p[0] - a[0]) < 2 && Math.abs(p[2] - a[2]) < 2 && Math.abs(p[1] - a[1]) < 4) return false;
		for (double[] s : keepOff) {
			double x = a[0] - s[0], y = a[1] + 2.1 - s[1], z = a[2] - s[2];
			if (x * x + y * y + z * z < s[3] * s[3]) return false;
		}
		return true;
	}

	private static double[] feet(int[] a) {
		return new double[] {a[0] + 0.5, a[1] + 1, a[2] + 0.5};
	}

	private static double turn(double[] from, int[] a, int[] b) {
		double[] f = feet(a);
		double x = a[0] + 0.5 - from[0], y = a[1] - 1 - from[1], z = a[2] + 0.5 - from[2], u = b[0] + 0.5 - f[0], v = b[1] - 1 - f[1], w = b[2] + 0.5 - f[2];
		double c = (x * u + y * v + z * w) / Math.sqrt((x * x + y * y + z * z) * (u * u + v * v + w * w) + 1e-9);
		return Math.toDegrees(Math.acos(Math.clamp(c, -1.0, 1.0)));
	}

	/** One face of b shows its middle and enough of its corners, from both eye heights. */
	boolean sees(double[] feet, int[] b, int enough) {
		double dx = b[0] + 0.5 - feet[0], dy = b[1] + 0.5 - feet[1] - 1.5, dz = b[2] + 0.5 - feet[2], far = dx * dx + dy * dy + dz * dz;
		if (far > RANGE * RANGE || far < NEAR * NEAR) return false;
		for (int axis = 0; axis < 3; axis++) {
			for (int side = 0; side < 2; side++) {
				if (face(feet, b, axis, side, enough)) return true;
			}
		}
		return false;
	}

	private boolean face(double[] feet, int[] b, int axis, int side, int enough) {
		int u = (axis + 1) % 3, v = (axis + 2) % 3;
		double plane = b[axis] + side;
		double[] eye = feet.clone(), to = new double[3];
		for (double height : EYES) {
			eye[1] = feet[1] + height;
			if ((eye[axis] - plane) * (side == 1 ? 1 : -1) <= 0.05) return false;
			to[axis] = plane + (side == 1 ? -0.002 : 0.002);
			to[u] = b[u] + 0.5;
			to[v] = b[v] + 0.5;
			if (!ray(eye, to, b)) return false;
		}
		for (double height : EYES) {
			eye[1] = feet[1] + height;
			int seen = 1;
			for (int corner = 0; corner < 4; corner++) {
				to[u] = b[u] + ((corner & 1) == 0 ? 0.2 : 0.8);
				to[v] = b[v] + ((corner & 2) == 0 ? 0.2 : 0.8);
				if (ray(eye, to, b)) seen++;
			}
			if (seen < enough) return false;
		}
		return true;
	}

	private boolean ray(double[] from, double[] to, int[] target) {
		int[] c = new int[3], step = new int[3];
		double[] next = new double[3], each = new double[3];
		for (int i = 0; i < 3; i++) {
			double d = to[i] - from[i];
			c[i] = (int) Math.floor(from[i]);
			step[i] = d > 0 ? 1 : -1;
			each[i] = Math.abs(d) < 1e-12 ? 1e18 : Math.abs(1 / d);
			next[i] = Math.abs(d) < 1e-12 ? 1e18 : (d > 0 ? c[i] + 1 - from[i] : from[i] - c[i]) * each[i];
		}
		for (int k = 0; k < 250; k++) {
			if (c[0] == target[0] && c[1] == target[1] && c[2] == target[2]) return true;
			byte cell = at(c[0], c[1], c[2]);
			if (cell != AIR && !(open && cell > HARD)) return false;
			int i = next[0] < next[1] ? next[0] < next[2] ? 0 : 2 : next[1] < next[2] ? 1 : 2;
			if (next[i] > 1.0001) return false;
			c[i] += step[i];
			next[i] += each[i];
		}
		return false;
	}
}
