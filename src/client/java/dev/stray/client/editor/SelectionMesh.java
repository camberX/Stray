package dev.stray.client.editor;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * Outline of a set of blocks drawn as one shape: only the outside faces get a fill (merged into
 * big rectangles where they lie flat next to each other) and only real edges get a line, so
 * neighbouring selected blocks join up instead of each getting its own box.
 */
final class SelectionMesh {
	record Quad(Vec3 a, Vec3 b, Vec3 c, Vec3 d) {
	}

	record Line(Vec3 from, Vec3 to) {
	}

	final List<Quad> quads = new ArrayList<>();
	final List<Line> lines = new ArrayList<>();

	static SelectionMesh build(LongOpenHashSet blocks) {
		SelectionMesh mesh = new SelectionMesh();
		// Outside faces, grouped by direction and plane for merging.
		List<Long2ObjectOpenHashMap<LongOpenHashSet>> planes = new ArrayList<>();
		for (int i = 0; i < 6; i++) {
			planes.add(new Long2ObjectOpenHashMap<>());
		}
		// Unit edges (the lower end, per axis), deduplicated.
		LongOpenHashSet[] edges = {new LongOpenHashSet(), new LongOpenHashSet(), new LongOpenHashSet()};
		for (long pos : blocks) {
			int x = BlockPos.getX(pos);
			int y = BlockPos.getY(pos);
			int z = BlockPos.getZ(pos);
			for (Direction d : Direction.values()) {
				if (blocks.contains(BlockPos.offset(pos, d))) {
					continue;
				}
				Direction.Axis axis = d.getAxis();
				int plane = axis.choose(x, y, z) + (d.getAxisDirection() == Direction.AxisDirection.POSITIVE ? 1 : 0);
				long cell = pack(axis == Direction.Axis.X ? z : x, axis == Direction.Axis.Y ? z : y);
				planes.get(d.ordinal()).computeIfAbsent(plane, k -> new LongOpenHashSet()).add(cell);
				for (Direction t : Direction.values()) {
					// The edge disappears where the neighbour's face continues flat.
					long side = BlockPos.offset(pos, t);
					if (t.getAxis() != axis && !(blocks.contains(side) && !blocks.contains(BlockPos.offset(side, d)))) {
						addEdge(edges, x, y, z, d, t);
					}
				}
			}
		}
		for (Direction d : Direction.values()) {
			for (var entry : planes.get(d.ordinal()).long2ObjectEntrySet()) {
				greedy(mesh, d, (int) entry.getLongKey(), entry.getValue());
			}
		}
		mergeEdges(mesh, edges);
		return mesh;
	}

	private static long pack(int u, int v) {
		return ((long) u << 32) | (v & 0xFFFFFFFFL);
	}

	/** Merges a plane's unit faces into as few rectangles as it easily can (and uses {@code cells} up). */
	private static void greedy(SelectionMesh mesh, Direction d, int plane, LongOpenHashSet cells) {
		LongArrayList sorted = new LongArrayList(cells);
		sorted.sort((a, b) -> {
			int byV = Integer.compare((int) a, (int) b);
			return byV != 0 ? byV : Integer.compare((int) (a >> 32), (int) (b >> 32));
		});
		for (int i = 0; i < sorted.size(); i++) {
			long cell = sorted.getLong(i);
			if (!cells.contains(cell)) {
				continue;
			}
			int u0 = (int) (cell >> 32);
			int v0 = (int) cell;
			int u1 = u0;
			while (cells.contains(pack(u1 + 1, v0))) {
				u1++;
			}
			int v1 = v0;
			grow:
			while (true) {
				for (int u = u0; u <= u1; u++) {
					if (!cells.contains(pack(u, v1 + 1))) {
						break grow;
					}
				}
				v1++;
			}
			for (int v = v0; v <= v1; v++) {
				for (int u = u0; u <= u1; u++) {
					cells.remove(pack(u, v));
				}
			}
			mesh.quads.add(quad(d, plane, u0, v0, u1 + 1, v1 + 1));
		}
	}

	private static Quad quad(Direction d, int plane, int u0, int v0, int u1, int v1) {
		// Nudged a hair outward so the fill never fights with the block's own face.
		double p = plane + (d.getAxisDirection() == Direction.AxisDirection.POSITIVE ? 0.004 : -0.004);
		return switch (d.getAxis()) {
			case X -> new Quad(new Vec3(p, v0, u0), new Vec3(p, v0, u1), new Vec3(p, v1, u1), new Vec3(p, v1, u0));
			case Y -> new Quad(new Vec3(u0, p, v0), new Vec3(u1, p, v0), new Vec3(u1, p, v1), new Vec3(u0, p, v1));
			case Z -> new Quad(new Vec3(u0, v0, p), new Vec3(u1, v0, p), new Vec3(u1, v1, p), new Vec3(u0, v1, p));
		};
	}

	/** The unit edge of face {@code d} of block (x,y,z) on side {@code t}. */
	private static void addEdge(LongOpenHashSet[] edges, int x, int y, int z, Direction d, Direction t) {
		// Rounds down: 0 below the middle and along the edge's own axis, 1 above.
		edges[3 - d.getAxis().ordinal() - t.getAxis().ordinal()].add(BlockPos.asLong(
			x + (1 + d.getStepX() + t.getStepX()) / 2,
			y + (1 + d.getStepY() + t.getStepY()) / 2,
			z + (1 + d.getStepZ() + t.getStepZ()) / 2
		));
	}

	/** Joins unit edges that continue in a straight line into one long line. */
	private static void mergeEdges(SelectionMesh mesh, LongOpenHashSet[] edges) {
		for (Direction.Axis axis : Direction.Axis.values()) {
			LongOpenHashSet set = edges[axis.ordinal()];
			Direction forward = Direction.fromAxisAndDirection(axis, Direction.AxisDirection.POSITIVE);
			Direction back = forward.getOpposite();
			LongOpenHashSet done = new LongOpenHashSet();
			for (long start : set) {
				if (done.contains(start)) {
					continue;
				}
				// Walk back to the first segment of this run, then forward to its end.
				long first = start;
				while (set.contains(BlockPos.offset(first, back))) {
					first = BlockPos.offset(first, back);
				}
				long last = first;
				done.add(first);
				while (set.contains(BlockPos.offset(last, forward))) {
					last = BlockPos.offset(last, forward);
					done.add(last);
				}
				long end = BlockPos.offset(last, forward);
				mesh.lines.add(new Line(Vec3.atLowerCornerOf(BlockPos.of(first)), Vec3.atLowerCornerOf(BlockPos.of(end))));
			}
		}
	}
}
