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
			float opacity = StrayConfig.clamp(commission ? config.titaniumEspOpacity : config.gemstoneEspOpacity, 0.05f, 0.9f);
			int style = commission ? config.titaniumEspStyle : config.gemstoneEspStyle;
			String key = "gem:" + gem.name();
			if (commission) {
				drawBlocks(key, blocks, gem.rgb, opacity, through, style);
				continue;
			}
			int visibleRgb = config.gemstoneEspGemColors ? gem.rgb : config.gemstoneEspVisibleColor & 0xFFFFFF;
			if (!through) {
				drawBlocks(key, blocks, visibleRgb, opacity, false, style);
				continue;
			}
			// Behind walls in its own colour first, then the blocks you can see over it (also on
			// top, so the hidden colour never tints them).
			Split split = split(key, blocks);
			if (!split.hidden().isEmpty()) {
				drawBlocks(key + ":hidden", split.hidden(), config.gemstoneEspHiddenColor & 0xFFFFFF, opacity, true, style);
			} else {
				MESHES.remove(key + ":hidden");
			}
			if (!split.visible().isEmpty()) {
				drawBlocks(key + ":visible", split.visible(), visibleRgb, opacity, true, style);
			} else {
				MESHES.remove(key + ":visible");
			}
		}
	}

	/** Blocks you can see from where you are, and the rest. */
	private record Split(List<BlockPos> visible, List<BlockPos> hidden, long madeNs, List<BlockPos> from) {
	}

	private static final java.util.Map<String, Split> SPLITS = new java.util.HashMap<>();
	/** Line-of-sight is checked again this often (and whenever the blocks change). */
	private static final long SPLIT_REFRESH_NS = 150_000_000L;

	private static Split split(String key, List<BlockPos> blocks) {
		long now = System.nanoTime();
		Split cached = SPLITS.get(key);
		if (cached != null && cached.from() == blocks && now - cached.madeNs() < SPLIT_REFRESH_NS) {
			return cached;
		}
		Minecraft client = Minecraft.getInstance();
		java.util.Set<BlockPos> set = new java.util.HashSet<>(blocks);
		net.minecraft.world.phys.Vec3 eye = client.player.getEyePosition();
		List<BlockPos> visible = new java.util.ArrayList<>();
		List<BlockPos> hidden = new java.util.ArrayList<>();
		for (BlockPos pos : blocks) {
			(seen(client, eye, pos, set) ? visible : hidden).add(pos);
		}
		Split made = new Split(visible, hidden, now, blocks);
		SPLITS.put(key, made);
		return made;
	}

	/**
	 * A clear line from your eye to the block's centre, or one that first meets another block of
	 * the same vein (gemstone is glass: you see through it to this one).
	 */
	private static boolean seen(Minecraft client, net.minecraft.world.phys.Vec3 eye, BlockPos pos, java.util.Set<BlockPos> vein) {
		net.minecraft.world.phys.Vec3 center = net.minecraft.world.phys.Vec3.atCenterOf(pos);
		net.minecraft.world.phys.BlockHitResult hit = client.level.clip(new net.minecraft.world.level.ClipContext(eye, center,
			net.minecraft.world.level.ClipContext.Block.VISUAL, net.minecraft.world.level.ClipContext.Fluid.NONE, client.player));
		if (hit.getType() == net.minecraft.world.phys.HitResult.Type.MISS) {
			return true;
		}
		BlockPos at = hit.getBlockPos();
		return at.equals(pos) || vein.contains(at);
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
