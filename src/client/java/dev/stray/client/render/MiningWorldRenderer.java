package dev.stray.client.render;

import dev.stray.client.config.StrayConfig;
import dev.stray.client.mining.GemstoneTracker;
import dev.stray.client.mining.TitaniumTracker;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.gizmos.GizmoProperties;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;

public final class MiningWorldRenderer {
	/** ESP styles, as stored in the config. */
	public static final int STYLE_BOTH = 0;
	public static final int STYLE_FILL = 1;
	public static final int STYLE_OUTLINE = 2;
	private static final String[] STYLE_LABELS = {"Fill + outline", "Fill", "Outline"};
	/** A mesh with non-cube blocks is rebuilt this often anyway, since a pane's shape follows its neighbours. */
	private static final long PARTIAL_REFRESH_NS = 2_000_000_000L;

	private static final Map<String, Cached> MESHES = new HashMap<>();

	private record Cached(List<BlockPos> blocks, ShapeMesher.Mesh mesh, long builtNs) {
	}

	private MiningWorldRenderer() {
	}

	public static String styleLabel(int style) {
		return STYLE_LABELS[Math.floorMod(style, STYLE_LABELS.length)];
	}

	public static int nextStyle(int style) {
		return Math.floorMod(style + 1, STYLE_LABELS.length);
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
				MESHES.remove("gem:" + gem.name());
				continue;
			}
			boolean commission = GemstoneTracker.fromCommission(gem);
			boolean through = commission ? config.titaniumEspThroughWalls : config.gemstoneEspThroughWalls;
			float opacity = commission ? config.titaniumEspOpacity : config.gemstoneEspOpacity;
			int style = commission ? config.titaniumEspStyle : config.gemstoneEspStyle;
			drawBlocks("gem:" + gem.name(), blocks, gem.rgb, StrayConfig.clamp(opacity, 0.05f, 0.9f), through, style);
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
		drawBlocks("titanium", blocks, rgb, opacity, through, config.titaniumEspStyle);
	}

	private static void drawBlocks(String key, List<BlockPos> blocks, int rgb, float opacity, boolean through, int style) {
		ShapeMesher.Mesh mesh = mesh(key, blocks);
		int mode = Math.floorMod(style, STYLE_LABELS.length);
		if (mode != STYLE_OUTLINE) {
			GizmoStyle fillStyle = GizmoStyle.fill((Math.round(opacity * 255f) << 24) | rgb);
			for (ShapeMesher.Face face : mesh.faces()) {
				GizmoProperties properties = Gizmos.rect(face.from(), face.to(), face.dir(), fillStyle);
				if (through) {
					properties.setAlwaysOnTop();
				}
			}
		}
		if (mode != STYLE_FILL) {
			// Outline only: the lines carry the whole look, so draw them solid.
			float alpha = mode == STYLE_OUTLINE ? 1f : Math.min(1f, opacity + 0.45f);
			int line = (Math.round(alpha * 255f) << 24) | rgb;
			for (ShapeMesher.Line edge : mesh.lines()) {
				GizmoProperties properties = Gizmos.line(edge.from(), edge.to(), line, 2.2f);
				if (through) {
					properties.setAlwaysOnTop();
				}
			}
		}
	}

	/**
	 * Gizmos are immediate-mode and must be re-emitted every frame, but the mesh only depends on
	 * the block set (and, for panes, their neighbours), so it is kept until that changes.
	 */
	private static ShapeMesher.Mesh mesh(String key, List<BlockPos> blocks) {
		long now = System.nanoTime();
		Cached cached = MESHES.get(key);
		if (cached != null && (blocks == cached.blocks() || blocks.equals(cached.blocks()))
			&& (!cached.mesh().hasPartial() || now - cached.builtNs() < PARTIAL_REFRESH_NS)) {
			return cached.mesh();
		}
		Minecraft client = Minecraft.getInstance();
		ShapeMesher.Mesh made = ShapeMesher.build(client.level, blocks);
		MESHES.put(key, new Cached(blocks, made, now));
		return made;
	}
}
