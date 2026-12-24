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
	/**
	 * A mesh with non-cube blocks (panes) follows its neighbours: it is rebuilt when a block next
	 * to a gemstone changed ({@link GemstoneTracker#revision()}), at most this often.
	 */
	private static final long PARTIAL_REFRESH_NS = 500_000_000L;

	private static final Map<String, Cached> MESHES = new HashMap<>();

	private record Cached(List<BlockPos> blocks, ShapeMesher.Mesh mesh, long builtNs, int revision) {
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
				SIGHT.remove("gem:" + gem.name());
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
	private record Split(List<BlockPos> visible, List<BlockPos> hidden) {
	}

	/**
	 * Line of sight for one block list, worked out a few hundred rays per frame instead of all at
	 * once: the last answer stays on screen while the next pass runs. A pass only starts again
	 * while the blocks change or your eye moves.
	 */
	private static final class SightState {
		List<BlockPos> blocks = List.of();
		java.util.Set<BlockPos> set = java.util.Set.of();
		/** Answers of the pass that is running, and of the last finished one (kept for new blocks). */
		final it.unimi.dsi.fastutil.objects.Object2BooleanOpenHashMap<BlockPos> running = new it.unimi.dsi.fastutil.objects.Object2BooleanOpenHashMap<>();
		it.unimi.dsi.fastutil.objects.Object2BooleanOpenHashMap<BlockPos> done = new it.unimi.dsi.fastutil.objects.Object2BooleanOpenHashMap<>();
		int next;
		boolean passing;
		long passStartNs = Long.MIN_VALUE / 2;
		net.minecraft.world.phys.Vec3 passEye = net.minecraft.world.phys.Vec3.ZERO;
		Split split = new Split(List.of(), List.of());
	}

	private static final java.util.Map<String, SightState> SIGHT = new java.util.HashMap<>();
	/** Rays cast per frame for each list. */
	private static final int RAYS_PER_FRAME = 200;
	/** A new pass starts at most this often. */
	private static final long PASS_INTERVAL_NS = 250_000_000L;

	private static Split split(String key, List<BlockPos> blocks) {
		Minecraft client = Minecraft.getInstance();
		net.minecraft.world.phys.Vec3 eye = client.player.getEyePosition();
		SightState state = SIGHT.computeIfAbsent(key, k -> new SightState());
		if (state.blocks != blocks) {
			state.blocks = blocks;
			state.set = new java.util.HashSet<>(blocks);
			state.passing = false;
			state.next = 0;
			// Until the pass reaches them, blocks keep their last answer (new ones count as hidden).
			publish(state);
		}
		long now = System.nanoTime();
		if (!state.passing && (state.next == 0 || eye.distanceToSqr(state.passEye) > 0.04)
			&& now - state.passStartNs >= PASS_INTERVAL_NS) {
			state.passing = true;
			state.passStartNs = now;
			state.next = 0;
			state.passEye = eye;
			state.running.clear();
		}
		if (state.passing) {
			int end = Math.min(blocks.size(), state.next + RAYS_PER_FRAME);
			for (int i = state.next; i < end; i++) {
				BlockPos pos = blocks.get(i);
				state.running.put(pos, seen(client, eye, pos, state.set));
			}
			state.next = end;
			if (end >= blocks.size()) {
				state.passing = false;
				var swap = state.done;
				state.done = new it.unimi.dsi.fastutil.objects.Object2BooleanOpenHashMap<>(state.running);
				swap.clear();
				publish(state);
			}
		}
		return state.split;
	}

	/** Makes the visible/hidden lists from the last answers; keeps the old lists if nothing moved between them. */
	private static void publish(SightState state) {
		List<BlockPos> visible = new java.util.ArrayList<>();
		List<BlockPos> hidden = new java.util.ArrayList<>();
		for (BlockPos pos : state.blocks) {
			(state.done.getOrDefault(pos, false) ? visible : hidden).add(pos);
		}
		Split old = state.split;
		state.split = new Split(visible.equals(old.visible()) ? old.visible() : List.copyOf(visible),
			hidden.equals(old.hidden()) ? old.hidden() : List.copyOf(hidden));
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
		int revision = GemstoneTracker.get().revision();
		Cached cached = MESHES.get(key);
		if (cached != null) {
			boolean same = blocks == cached.blocks();
			if (!same && blocks.equals(cached.blocks())) {
				// Same blocks in a new list: keep the mesh, remember this list so the next frame is a quick check.
				cached = new Cached(blocks, cached.mesh(), cached.builtNs(), cached.revision());
				MESHES.put(key, cached);
				same = true;
			}
			boolean stale = cached.mesh().hasPartial() && cached.revision() != revision && now - cached.builtNs() >= PARTIAL_REFRESH_NS;
			if (same && !stale) {
				return cached.mesh();
			}
		}
		Minecraft client = Minecraft.getInstance();
		ShapeMesher.Mesh made = ShapeMesher.build(client.level, blocks);
		MESHES.put(key, new Cached(blocks, made, now, revision));
		return made;
	}
}
