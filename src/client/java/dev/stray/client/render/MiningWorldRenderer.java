package dev.stray.client.render;

import dev.stray.client.config.StrayConfig;
import dev.stray.client.mining.GemstoneTracker;
import dev.stray.client.mining.TitaniumTracker;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gizmos.GizmoProperties;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public final class MiningWorldRenderer {
	private MiningWorldRenderer() {
	}

	public static void init() {
		LevelRenderEvents.BEFORE_GIZMOS.register(context -> emit());
	}

	private static void emit() {
		Minecraft client = Minecraft.getInstance();
		if (client.player == null) {
			return;
		}
		drawTitanium(StrayConfig.get());
		drawGemstones(StrayConfig.get());
	}

	private static void drawGemstones(StrayConfig config) {
		GemstoneTracker tracker = GemstoneTracker.get();
		for (GemstoneTracker.Gem gem : GemstoneTracker.Gem.values()) {
			List<BlockPos> blocks = tracker.snapshot(gem);
			if (blocks.isEmpty()) {
				continue;
			}
			boolean commission = GemstoneTracker.fromCommission(gem);
			boolean through = commission ? config.titaniumEspThroughWalls : config.gemstoneEspThroughWalls;
			float opacity = commission ? config.titaniumEspOpacity : config.gemstoneEspOpacity;
			drawBlocks("gem:" + gem.name(), blocks, gem.rgb, StrayConfig.clamp(opacity, 0.05f, 0.9f), through);
		}
	}

	private static void drawTitanium(StrayConfig config) {
		if (!TitaniumTracker.active()) {
			return;
		}
		List<BlockPos> blocks = TitaniumTracker.get().snapshot();
		if (blocks.isEmpty()) {
			return;
		}
		boolean through = config.titaniumEspThroughWalls;
		int rgb = config.titaniumEspRgb & 0xFFFFFF;
		float opacity = StrayConfig.clamp(config.titaniumEspOpacity, 0.08f, 0.85f);
		drawBlocks("titanium", blocks, rgb, opacity, through);
	}

	private static void drawBlocks(String key, List<BlockPos> blocks, int rgb, float opacity, boolean through) {
		int fill = (Math.round(opacity * 255f) << 24) | rgb;
		int line = (Math.round(Math.min(1f, opacity + 0.45f) * 255f) << 24) | rgb;
		Mesh mesh = mesh(key, blocks);
		GizmoStyle fillStyle = GizmoStyle.fill(fill);
		for (Face face : mesh.faces) {
			GizmoProperties properties = Gizmos.rect(face.from, face.to, face.dir, fillStyle);
			if (through) {
				properties.setAlwaysOnTop();
			}
		}
		for (Edge edge : mesh.edges) {
			GizmoProperties properties = Gizmos.line(edge.from(), edge.to(), line, 2.2f);
			if (through) {
				properties.setAlwaysOnTop();
			}
		}
	}

	/**
	 * Gizmos are immediate-mode and must be re-emitted every frame, but the greedy
	 * mesh only depends on the block set, which changes at most once per tick.
	 */
	private static Mesh mesh(String key, List<BlockPos> blocks) {
		Object[] cached = MESHES.get(key);
		if (cached != null && (blocks == cached[0] || blocks.equals(cached[0]))) {
			return (Mesh) cached[1];
		}
		Set<Long> occupied = new HashSet<>(blocks.size() * 2);
		for (BlockPos pos : blocks) {
			occupied.add(pos.asLong());
		}
		List<Face> faces = new ArrayList<>();
		for (Direction dir : Direction.values()) {
			meshFaces(occupied, dir, faces);
		}
		Set<Edge> candidates = new HashSet<>();
		for (long packed : occupied) {
			int x = BlockPos.getX(packed);
			int y = BlockPos.getY(packed);
			int z = BlockPos.getZ(packed);
			collectEdges(candidates, x, y, z);
		}
		List<Edge> edges = new ArrayList<>();
		for (Edge edge : candidates) {
			if (outline(occupied, edge)) {
				edges.add(edge);
			}
		}
		Mesh made = new Mesh(List.copyOf(faces), List.copyOf(edges));
		MESHES.put(key, new Object[] {blocks, made});
		return made;
	}

	private static final java.util.Map<String, Object[]> MESHES = new java.util.HashMap<>();

	/**
	 * Greedy-mesh exposed faces so neighboring polished diorite fills as one
	 * volume. Shared faces are skipped.
	 */
	private static void meshFaces(Set<Long> occupied, Direction dir, List<Face> out) {
		int dx = dir.getStepX();
		int dy = dir.getStepY();
		int dz = dir.getStepZ();
		Set<Long> faces = new HashSet<>();
		for (long packed : occupied) {
			int x = BlockPos.getX(packed);
			int y = BlockPos.getY(packed);
			int z = BlockPos.getZ(packed);
			if (!occupied.contains(BlockPos.asLong(x + dx, y + dy, z + dz))) {
				faces.add(packed);
			}
		}
		while (!faces.isEmpty()) {
			long packed = faces.iterator().next();
			int x = BlockPos.getX(packed);
			int y = BlockPos.getY(packed);
			int z = BlockPos.getZ(packed);
			switch (dir.getAxis()) {
				case X -> emitXFace(faces, x, y, z, dir, out);
				case Y -> emitYFace(faces, x, y, z, dir, out);
				case Z -> emitZFace(faces, x, y, z, dir, out);
			}
		}
	}

	private static void emitXFace(Set<Long> faces, int x, int y, int z, Direction dir, List<Face> out) {
		int y0 = y;
		int y1 = y;
		while (faces.contains(BlockPos.asLong(x, y0 - 1, z))) {
			y0--;
		}
		while (faces.contains(BlockPos.asLong(x, y1 + 1, z))) {
			y1++;
		}
		int z0 = z;
		int z1 = z;
		while (filledYZ(faces, x, y0, y1, z0 - 1)) {
			z0--;
		}
		while (filledYZ(faces, x, y0, y1, z1 + 1)) {
			z1++;
		}
		for (int by = y0; by <= y1; by++) {
			for (int bz = z0; bz <= z1; bz++) {
				faces.remove(BlockPos.asLong(x, by, bz));
			}
		}
		emit(x, y0, z0, x + 1, y1 + 1, z1 + 1, dir, out);
	}

	private static void emitYFace(Set<Long> faces, int x, int y, int z, Direction dir, List<Face> out) {
		int x0 = x;
		int x1 = x;
		while (faces.contains(BlockPos.asLong(x0 - 1, y, z))) {
			x0--;
		}
		while (faces.contains(BlockPos.asLong(x1 + 1, y, z))) {
			x1++;
		}
		int z0 = z;
		int z1 = z;
		while (filledXZ(faces, x0, x1, y, z0 - 1)) {
			z0--;
		}
		while (filledXZ(faces, x0, x1, y, z1 + 1)) {
			z1++;
		}
		for (int bx = x0; bx <= x1; bx++) {
			for (int bz = z0; bz <= z1; bz++) {
				faces.remove(BlockPos.asLong(bx, y, bz));
			}
		}
		emit(x0, y, z0, x1 + 1, y + 1, z1 + 1, dir, out);
	}

	private static void emitZFace(Set<Long> faces, int x, int y, int z, Direction dir, List<Face> out) {
		int x0 = x;
		int x1 = x;
		while (faces.contains(BlockPos.asLong(x0 - 1, y, z))) {
			x0--;
		}
		while (faces.contains(BlockPos.asLong(x1 + 1, y, z))) {
			x1++;
		}
		int y0 = y;
		int y1 = y;
		while (filledXY(faces, x0, x1, y0 - 1, z)) {
			y0--;
		}
		while (filledXY(faces, x0, x1, y1 + 1, z)) {
			y1++;
		}
		for (int bx = x0; bx <= x1; bx++) {
			for (int by = y0; by <= y1; by++) {
				faces.remove(BlockPos.asLong(bx, by, z));
			}
		}
		emit(x0, y0, z, x1 + 1, y1 + 1, z + 1, dir, out);
	}

	private static boolean filledYZ(Set<Long> faces, int x, int y0, int y1, int z) {
		for (int y = y0; y <= y1; y++) {
			if (!faces.contains(BlockPos.asLong(x, y, z))) {
				return false;
			}
		}
		return true;
	}

	private static boolean filledXZ(Set<Long> faces, int x0, int x1, int y, int z) {
		for (int x = x0; x <= x1; x++) {
			if (!faces.contains(BlockPos.asLong(x, y, z))) {
				return false;
			}
		}
		return true;
	}

	private static boolean filledXY(Set<Long> faces, int x0, int x1, int y, int z) {
		for (int x = x0; x <= x1; x++) {
			if (!faces.contains(BlockPos.asLong(x, y, z))) {
				return false;
			}
		}
		return true;
	}

	private static void emit(int x0, int y0, int z0, int x1, int y1, int z1, Direction dir, List<Face> out) {
		out.add(new Face(new Vec3(x0, y0, z0), new Vec3(x1, y1, z1), dir));
	}

	private record Face(Vec3 from, Vec3 to, Direction dir) {
	}

	private record Mesh(List<Face> faces, List<Edge> edges) {
	}

	private static void collectEdges(Set<Edge> edges, int x, int y, int z) {
		edges.add(new Edge(x, y, z, Direction.Axis.X));
		edges.add(new Edge(x, y + 1, z, Direction.Axis.X));
		edges.add(new Edge(x, y, z + 1, Direction.Axis.X));
		edges.add(new Edge(x, y + 1, z + 1, Direction.Axis.X));
		edges.add(new Edge(x, y, z, Direction.Axis.Y));
		edges.add(new Edge(x + 1, y, z, Direction.Axis.Y));
		edges.add(new Edge(x, y, z + 1, Direction.Axis.Y));
		edges.add(new Edge(x + 1, y, z + 1, Direction.Axis.Y));
		edges.add(new Edge(x, y, z, Direction.Axis.Z));
		edges.add(new Edge(x + 1, y, z, Direction.Axis.Z));
		edges.add(new Edge(x, y + 1, z, Direction.Axis.Z));
		edges.add(new Edge(x + 1, y + 1, z, Direction.Axis.Z));
	}

	/**
	 * Keep edges on the outer silhouette. Skip edges that sit in the middle of
	 * a flat 2-block face so adjacent ores look like one box.
	 */
	private static boolean outline(Set<Long> occupied, Edge edge) {
		boolean a;
		boolean b;
		boolean c;
		boolean d;
		switch (edge.axis) {
			case X -> {
				a = occupied.contains(BlockPos.asLong(edge.x, edge.y - 1, edge.z - 1));
				b = occupied.contains(BlockPos.asLong(edge.x, edge.y, edge.z - 1));
				c = occupied.contains(BlockPos.asLong(edge.x, edge.y - 1, edge.z));
				d = occupied.contains(BlockPos.asLong(edge.x, edge.y, edge.z));
			}
			case Y -> {
				a = occupied.contains(BlockPos.asLong(edge.x - 1, edge.y, edge.z - 1));
				b = occupied.contains(BlockPos.asLong(edge.x, edge.y, edge.z - 1));
				c = occupied.contains(BlockPos.asLong(edge.x - 1, edge.y, edge.z));
				d = occupied.contains(BlockPos.asLong(edge.x, edge.y, edge.z));
			}
			case Z -> {
				a = occupied.contains(BlockPos.asLong(edge.x - 1, edge.y - 1, edge.z));
				b = occupied.contains(BlockPos.asLong(edge.x, edge.y - 1, edge.z));
				c = occupied.contains(BlockPos.asLong(edge.x - 1, edge.y, edge.z));
				d = occupied.contains(BlockPos.asLong(edge.x, edge.y, edge.z));
			}
			default -> {
				return false;
			}
		}
		int n = (a ? 1 : 0) + (b ? 1 : 0) + (c ? 1 : 0) + (d ? 1 : 0);
		if (n == 1 || n == 3) {
			return true;
		}
		return n == 2 && a == d && b == c && a != b;
	}

	private record Edge(int x, int y, int z, Direction.Axis axis) {
		Vec3 from() {
			return new Vec3(x, y, z);
		}

		Vec3 to() {
			return switch (axis) {
				case X -> new Vec3(x + 1, y, z);
				case Y -> new Vec3(x, y + 1, z);
				case Z -> new Vec3(x, y, z + 1);
			};
		}
	}
}
