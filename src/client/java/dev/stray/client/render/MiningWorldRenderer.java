package dev.stray.client.render;

import dev.stray.client.config.StrayConfig;
import dev.stray.client.mining.GemstoneTracker;
import dev.stray.client.mining.TitaniumTracker;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.gizmos.Gizmo;
import net.minecraft.gizmos.GizmoPrimitives;
import net.minecraft.gizmos.GizmoProperties;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.util.ARGB;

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

	private static final Map<String, Meshes> MESHES = new HashMap<>();
	/** Cuts up near blocks and builds the meshes, so a big vein never holds up a frame. */
	private static final ExecutorService MESHER = Executors.newFixedThreadPool(Math.clamp(Runtime.getRuntime().availableProcessors() / 4, 1, 3), task -> {
		Thread thread = new Thread(task, "Stray ESP mesher");
		thread.setDaemon(true);
		thread.setPriority(Thread.MIN_PRIORITY);
		return thread;
	});

	/** The meshes of one or more block lists that are swapped in together, and the build running for them. */
	private static final class Meshes {
		List<List<BlockPos>> blocks = List.of();
		ShapeMesher.Mesh[] meshes;
		long builtNs;
		int revision;
		CompletableFuture<Built> building;
		/** The same meshes on the graphics card, uploaded when first drawn from there. */
		EspGpu.Data[] data;
		EspGpu.Uploaded[] uploaded;

		Meshes(int count) {
			meshes = new ShapeMesher.Mesh[count];
			Arrays.fill(meshes, ShapeMesher.EMPTY);
			data = new EspGpu.Data[count];
			uploaded = new EspGpu.Uploaded[count];
		}

		void take(Built built) {
			for (int i = 0; i < meshes.length; i++) {
				if (built.data[i] != data[i]) {
					release(i);
				}
			}
			meshes = built.meshes;
			data = built.data;
		}

		void release(int i) {
			if (uploaded[i] != null) {
				uploaded[i].close();
				uploaded[i] = null;
			}
		}
	}

	private record Built(ShapeMesher.Mesh[] meshes, EspGpu.Data[] data) {
	}

	/** Drops a mesh that is not shown any more, on the graphics card too. */
	private static void forget(String key) {
		Meshes state = MESHES.remove(key);
		if (state != null) {
			for (int i = 0; i < state.uploaded.length; i++) {
				state.release(i);
			}
		}
	}

	/** A whole mesh as one gizmo: thousands of separate ones cost more to make than to draw. */
	private record MeshGizmo(ShapeMesher.Mesh mesh, int fill, int line) implements Gizmo {
		@Override
		public void emit(GizmoPrimitives primitives, float alpha) {
			if (fill != 0) {
				int color = ARGB.multiplyAlpha(fill, alpha);
				for (ShapeMesher.Face face : mesh.faces()) {
					primitives.addQuad(face.a(), face.b(), face.c(), face.d(), color);
				}
			}
			if (line != 0) {
				int color = ARGB.multiplyAlpha(line, alpha);
				for (ShapeMesher.Line edge : mesh.lines()) {
					primitives.addLine(edge.from(), edge.to(), color, 2.2f);
				}
			}
		}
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
		net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientChunkEvents.CHUNK_LOAD.register((level, chunk) ->
			EspParts.onChunkLoaded(chunk.getPos().x(), chunk.getPos().z()));
		LevelRenderEvents.END_MAIN.register(context -> EspGpu.draw(context.levelState().cameraRenderState.pos));
	}

	private static void emit() {
		EspGpu.begin();
		Minecraft client = Minecraft.getInstance();
		if (client.player == null || client.level == null) {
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
				forget("gem:" + gem.name());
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
			// Behind walls in its own colour first, then what you can see over it (also on top, so
			// the hidden colour never tints it). Near blocks are cut where something covers them.
			Split split = split(key, blocks);
			// Both in one go, so a block never drops out of one before it is in the other.
			Meshes meshes = meshes(key, List.of(split.hidden(), split.visible()), split.covered(), split.open());
			draw(meshes, 0, config.gemstoneEspHiddenColor & 0xFFFFFF, opacity, true, style);
			draw(meshes, 2, config.gemstoneEspHiddenColor & 0xFFFFFF, opacity, true, style);
			draw(meshes, 1, visibleRgb, opacity, true, style);
			draw(meshes, 3, visibleRgb, opacity, true, style);
		}
	}

	/** Blocks you can see from where you are, the rest, and the pieces of near blocks that are partly covered. */
	private record Split(List<BlockPos> visible, List<BlockPos> hidden, ShapeMesher.Mesh open, ShapeMesher.Mesh covered) {
	}

	/**
	 * Line of sight for one block list, worked out a few hundred rays per frame instead of all at
	 * once: the last answer stays on screen while the next pass runs. A pass only starts again
	 * while the blocks change or your eye moves.
	 */
	private static final class SightState {
		List<BlockPos> blocks = List.of();
		it.unimi.dsi.fastutil.longs.LongOpenHashSet set = new it.unimi.dsi.fastutil.longs.LongOpenHashSet();
		/** Answers of the pass that is running, and of the last finished one (kept for new blocks). */
		final it.unimi.dsi.fastutil.objects.Object2BooleanOpenHashMap<BlockPos> running = new it.unimi.dsi.fastutil.objects.Object2BooleanOpenHashMap<>();
		it.unimi.dsi.fastutil.objects.Object2BooleanOpenHashMap<BlockPos> done = new it.unimi.dsi.fastutil.objects.Object2BooleanOpenHashMap<>();
		int next;
		boolean passing;
		long passStartNs = Long.MIN_VALUE / 2;
		net.minecraft.world.phys.Vec3 passEye = net.minecraft.world.phys.Vec3.ZERO;
		Split split = new Split(List.of(), List.of(), ShapeMesher.EMPTY, ShapeMesher.EMPTY);
		/** The near blocks cut up, and the next cut being worked out. */
		EspParts.Result parts = EspParts.NONE;
		CompletableFuture<EspParts.Result> cutting;
		EspParts.Scan cutScan;
		long cutCheckNs = Long.MIN_VALUE / 2;
		net.minecraft.world.phys.Vec3 cutEye = net.minecraft.world.phys.Vec3.ZERO;
		List<net.minecraft.world.phys.AABB> cutMobs = List.of();
		List<BlockPos> cutBlocks = List.of();
	}

	/**
	 * Near blocks are cut up again at most this often, and only when your eye, a mob in front, a
	 * gemstone or a block around you changed.
	 */
	private static final long CUT_INTERVAL_NS = 16_000_000L;

	/** World or lobby changed. */
	public static void onWorldChange() {
		EspParts.forgetScan();
	}

	/** A block changed in the world; render thread. */
	public static void onBlockChanged(BlockPos pos) {
		EspParts.onBlockChanged(pos);
	}

	private static void cutNear(Minecraft client, SightState state, net.minecraft.world.phys.Vec3 eye, long now) {
		if (state.cutting != null) {
			if (!state.cutting.isDone()) {
				return;
			}
			try {
				EspParts.Result made = state.cutting.join();
				if (!made.equals(state.parts)) {
					state.parts = made;
					publish(state);
				}
			} catch (RuntimeException e) {
				dev.stray.Stray.LOGGER.warn("Could not cut up the gemstones near you", e);
			}
			state.cutting = null;
		}
		if (now - state.cutCheckNs < CUT_INTERVAL_NS) {
			return;
		}
		state.cutCheckNs = now;
		List<net.minecraft.world.phys.AABB> mobs = EspParts.mobs(client.level, client.player, eye);
		EspParts.Scan world = EspParts.scan(client.level, eye);
		if (world == state.cutScan && state.cutBlocks == state.blocks && eye.distanceToSqr(state.cutEye) < 1.0e-6 && mobs.equals(state.cutMobs)) {
			return;
		}
		state.cutScan = world;
		state.cutEye = eye;
		state.cutMobs = mobs;
		state.cutBlocks = state.blocks;
		List<BlockPos> blocks = state.blocks;
		it.unimi.dsi.fastutil.longs.LongOpenHashSet vein = state.set;
		state.cutting = CompletableFuture.supplyAsync(() -> EspParts.find(eye, blocks, vein, world, mobs), MESHER);
	}

	private static final java.util.Map<String, SightState> SIGHT = new java.util.HashMap<>();
	/** Rays cast per frame for each list. */
	private static final int RAYS_PER_FRAME = 200;
	/** A new pass starts at most this often. */
	private static final long PASS_INTERVAL_NS = 100_000_000L;

	private static Split split(String key, List<BlockPos> blocks) {
		Minecraft client = Minecraft.getInstance();
		net.minecraft.world.phys.Vec3 eye = client.player.getEyePosition(client.getDeltaTracker().getGameTimeDeltaPartialTick(true));
		SightState state = SIGHT.computeIfAbsent(key, k -> new SightState());
		if (state.blocks != blocks) {
			state.blocks = blocks;
			// A new set each time: the mesher thread may still be reading the old one.
			state.set = new it.unimi.dsi.fastutil.longs.LongOpenHashSet(blocks.size());
			for (BlockPos pos : blocks) {
				state.set.add(pos.asLong());
			}
			state.passing = false;
			state.next = 0;
			// Until the pass reaches them, blocks keep their last answer (new ones count as hidden).
			publish(state);
		}
		long now = System.nanoTime();
		cutNear(client, state, eye, now);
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
			byte near = state.parts.states().get(pos.asLong());
			if (near != EspParts.PARTLY) {
				(near == EspParts.OPEN || near == 0 && state.done.getOrDefault(pos, false) ? visible : hidden).add(pos);
			}
		}
		Split old = state.split;
		state.split = new Split(visible.equals(old.visible()) ? old.visible() : List.copyOf(visible),
			hidden.equals(old.hidden()) ? old.hidden() : List.copyOf(hidden),
			state.parts.open().equals(old.open()) ? old.open() : state.parts.open(),
			state.parts.covered().equals(old.covered()) ? old.covered() : state.parts.covered());
	}

	/**
	 * A clear line from your eye to the block's centre, or one that first meets another block of
	 * the same vein (gemstone is glass: you see through it to this one).
	 */
	private static boolean seen(Minecraft client, net.minecraft.world.phys.Vec3 eye, BlockPos pos, it.unimi.dsi.fastutil.longs.LongOpenHashSet vein) {
		net.minecraft.world.phys.Vec3 center = net.minecraft.world.phys.Vec3.atCenterOf(pos);
		net.minecraft.world.phys.BlockHitResult hit = client.level.clip(new net.minecraft.world.level.ClipContext(eye, center,
			net.minecraft.world.level.ClipContext.Block.VISUAL, net.minecraft.world.level.ClipContext.Fluid.NONE, client.player));
		if (hit.isInside()) {
			// Your head is in a block: look on from where the line leaves it.
			net.minecraft.world.phys.Vec3 way = center.subtract(eye);
			BlockPos in = hit.getBlockPos();
			double out = 1.0;
			for (net.minecraft.core.Direction.Axis axis : net.minecraft.core.Direction.Axis.values()) {
				double step = way.get(axis);
				if (Math.abs(step) > 1.0e-6) {
					out = Math.min(out, (in.get(axis) + (step > 0 ? 1 : 0) - eye.get(axis)) / step);
				}
			}
			hit = client.level.clip(new net.minecraft.world.level.ClipContext(eye.add(way.scale(Math.min(1.0, out + 1.0e-3))), center,
				net.minecraft.world.level.ClipContext.Block.VISUAL, net.minecraft.world.level.ClipContext.Fluid.NONE, client.player));
		}
		if (hit.getType() == net.minecraft.world.phys.HitResult.Type.MISS) {
			return true;
		}
		BlockPos at = hit.getBlockPos();
		return at.equals(pos) || vein.contains(at.asLong());
	}

	private static void drawTitanium(StrayConfig config) {
		if (!TitaniumTracker.active()) {
			forget("titanium");
			return;
		}
		List<BlockPos> blocks = TitaniumTracker.get().snapshot();
		if (blocks.isEmpty()) {
			forget("titanium");
			return;
		}
		boolean through = config.titaniumEspThroughWalls;
		int rgb = config.titaniumEspRgb & 0xFFFFFF;
		float opacity = StrayConfig.clamp(config.titaniumEspOpacity, 0.08f, 0.85f);
		drawBlocks("titanium", blocks, rgb, opacity, through, config.titaniumEspStyle);
	}

	private static void drawBlocks(String key, List<BlockPos> blocks, int rgb, float opacity, boolean through, int style) {
		draw(meshes(key, List.of(blocks)), 0, rgb, opacity, through, style);
	}

	private static void draw(Meshes meshes, int index, int rgb, float opacity, boolean through, int style) {
		ShapeMesher.Mesh mesh = meshes.meshes[index];
		if (mesh.faces().isEmpty()) {
			return;
		}
		int mode = Math.floorMod(style, STYLE_LABELS.length);
		int fill = mode == STYLE_OUTLINE ? 0 : (Math.round(opacity * 255f) << 24) | rgb;
		// Outline only: the lines carry the whole look, so draw them solid.
		float alpha = mode == STYLE_OUTLINE ? 1f : Math.min(1f, opacity + 0.45f);
		int line = mode == STYLE_FILL ? 0 : (Math.round(alpha * 255f) << 24) | rgb;
		if (through && EspGpu.ready()) {
			if (meshes.uploaded[index] == null) {
				meshes.uploaded[index] = EspGpu.upload(meshes.data[index]);
			}
			EspGpu.add(meshes.uploaded[index], fill, line);
			return;
		}
		GizmoProperties properties = Gizmos.addGizmo(new MeshGizmo(mesh, fill, line));
		if (through) {
			properties.setAlwaysOnTop();
		}
	}

	/**
	 * Gizmos are immediate-mode and must be re-emitted every frame, but a mesh only depends on
	 * its blocks (and, for panes, their neighbours), so it is kept until those change. The new one
	 * is built on another thread; until it is ready the old one stays. {@code made} are finished
	 * meshes that go after the blocks' own and are swapped in together with them.
	 */
	private static Meshes meshes(String key, List<List<BlockPos>> blocks, ShapeMesher.Mesh... made) {
		Meshes state = MESHES.get(key);
		if (state == null || state.meshes.length != blocks.size() + made.length) {
			forget(key);
			state = new Meshes(blocks.size() + made.length);
			MESHES.put(key, state);
		}
		if (state.building != null) {
			if (!state.building.isDone()) {
				return state;
			}
			try {
				state.take(state.building.join());
			} catch (RuntimeException e) {
				dev.stray.Stray.LOGGER.warn("Could not build the {} outline", key, e);
			}
			state.building = null;
		}
		long now = System.nanoTime();
		int revision = GemstoneTracker.get().revision();
		boolean refresh = state.revision != revision && now - state.builtNs >= PARTIAL_REFRESH_NS;
		ShapeMesher.Input[] inputs = new ShapeMesher.Input[blocks.size()];
		boolean any = false;
		for (int i = 0; i < inputs.length; i++) {
			boolean same = i < state.blocks.size() && blocks.get(i).equals(state.blocks.get(i));
			if (!same || refresh && state.meshes[i].hasPartial()) {
				inputs[i] = ShapeMesher.capture(Minecraft.getInstance().level, blocks.get(i));
				any = true;
			}
		}
		for (int i = 0; i < made.length; i++) {
			any |= made[i] != state.meshes[blocks.size() + i];
		}
		state.blocks = blocks;
		if (any) {
			state.builtNs = now;
			state.revision = revision;
			ShapeMesher.Mesh[] oldMeshes = state.meshes;
			EspGpu.Data[] oldData = state.data;
			ShapeMesher.Mesh[] meshes = oldMeshes.clone();
			EspGpu.Data[] data = oldData.clone();
			// Each list on its own thread; together they are handed over once all are done.
			List<CompletableFuture<Void>> parts = new java.util.ArrayList<>();
			for (int i = 0; i < meshes.length; i++) {
				int at = i;
				ShapeMesher.Input input = i < inputs.length ? inputs[i] : null;
				ShapeMesher.Mesh done = i < inputs.length ? null : made[i - inputs.length];
				if (input != null || done != null && done != meshes[i]) {
					parts.add(CompletableFuture.runAsync(() -> {
						meshes[at] = input != null ? ShapeMesher.build(input) : done;
						data[at] = EspGpu.pack(meshes[at]);
					}, MESHER));
				}
			}
			state.building = CompletableFuture.allOf(parts.toArray(CompletableFuture[]::new)).thenApply(all -> new Built(meshes, data));
		}
		return state;
	}
}
