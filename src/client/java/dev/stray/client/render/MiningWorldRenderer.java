package dev.stray.client.render;

import dev.stray.Stray;
import dev.stray.client.config.StrayConfig;
import dev.stray.client.mining.GemstoneTracker;
import dev.stray.client.mining.TitaniumTracker;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.objects.Object2BooleanOpenHashMap;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientChunkEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gizmos.Gizmo;
import net.minecraft.gizmos.GizmoPrimitives;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.util.ARGB;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

public final class MiningWorldRenderer {
	public static final int STYLE_FILL = 1;
	public static final int STYLE_OUTLINE = 2;
	public static final int STYLE_HAZE = 3;
	private static final String[] STYLE_LABELS = {"Fill + outline", "Fill", "Outline", "Haze"};
	/**
	 * A mesh with non-cube blocks (panes) follows its neighbours: it is rebuilt when a block next
	 * to a gemstone changed ({@link GemstoneTracker#revision()}), at most this often.
	 */
	private static final long PARTIAL_REFRESH_NS = 500_000_000L;

	private static final ShapeMesher.Input NO_INPUT = new ShapeMesher.Input(new long[0], new long[0][]);
	private static final String TITANIUM = "titanium";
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
		/** Everything the lists are part of, and its shapes. */
		List<BlockPos> vein = List.of();
		ShapeMesher.Input input = NO_INPUT;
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
		SIGHT.remove(key);
		release(MESHES.remove(key));
	}

	private static void release(Meshes state) {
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

	public static void init() {
		LevelRenderEvents.BEFORE_GIZMOS.register(context -> {
			VeinHaze.begin(context);
			emit();
		});
		//? if <26.3 {
		/*LevelRenderEvents.END_MAIN.register(context -> drawHaze());*///?}
		ClientChunkEvents.CHUNK_LOAD.register((level, chunk) ->
			EspParts.onChunkLoaded(chunk.getPos().x(), chunk.getPos().z()));
		LevelRenderEvents.END_MAIN.register(context -> EspGpu.draw(context.levelState().cameraRenderState.pos));
	}

	/** The veins with haze; the depth buffer still has to be whole. */
	public static void drawHaze() {
		VeinHaze.draw();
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
			String key = "gem:" + gem.name();
			if (blocks.isEmpty()) {
				forget(key);
			} else if (GemstoneTracker.fromCommission(gem)) {
				drawGems(key, blocks, ARGB.opaque(gem.rgb), StrayConfig.clamp(config.titaniumEspOpacity, 0.05f, 0.9f), config.titaniumEspThroughWalls, config.titaniumEspStyle);
			} else {
				drawGems(key, blocks, ARGB.opaque(gem.rgb), StrayConfig.clamp(config.gemstoneEspOpacity, 0.05f, 0.9f), config.gemstoneEspThroughWalls, config.gemstoneEspStyle);
			}
		}
	}

	/** Gemstones have one colour everywhere, so nothing has to be sorted by sight or reach. */
	private static void drawGems(String key, List<BlockPos> blocks, int color, float opacity, boolean through, int style) {
		draw(meshes(key, blocks, List.of(blocks)), 0, color, opacity, through, style);
	}

	private static void drawBlocks(String key, List<BlockPos> blocks, int reachColor, int visibleColor, int hiddenColor, float opacity, boolean through, int style) {
		// Behind walls in its own colour first, then what you can see over it (also on top, so
		// the hidden colour never tints it). Near blocks are cut where something covers them and
		// where your reach ends.
		Split split = split(key, blocks, key.equals(TITANIUM), through);
		// All in one go, so a block never drops out of one before it is in the other.
		// Near and far blocks apart: near ones change all the time, and far ones are a lot.
		Meshes meshes = meshes(key, blocks, List.of(split.hidden(), split.visible(), split.near(), split.reached()), split.covered(), split.open(), split.openReached());
		int[] colors = {hiddenColor, visibleColor, visibleColor, reachColor, hiddenColor, visibleColor, reachColor};
		for (int part : DRAW_ORDER) {
			draw(meshes, part, colors[part], opacity, through, style);
		}
	}

	private static final int[] DRAW_ORDER = {0, 4, 1, 2, 5, 3, 6};

	/** Blocks you can see and reach, the others near you that you can see, those further away, the rest, and the same three of the pieces of partly covered near blocks. */
	private record Split(List<BlockPos> reached, List<BlockPos> near, List<BlockPos> visible, List<BlockPos> hidden,
		ShapeMesher.Mesh openReached, ShapeMesher.Mesh open, ShapeMesher.Mesh covered) {
	}

	/**
	 * Line of sight for one block list, worked out a few hundred rays per frame instead of all at
	 * once: the last answer stays on screen while the next pass runs. A pass only starts again
	 * while the blocks change or your eye moves.
	 */
	private static final class SightState {
		/** Whether walls count: without "through walls" they hide things by themselves. */
		final boolean walls;
		/** Whether you can't see through the blocks (titanium). */
		final boolean solid;
		List<BlockPos> blocks = List.of();
		LongOpenHashSet set = new LongOpenHashSet();
		/** Answers of the pass that is running, and of the last finished one (kept for new blocks). */
		final Object2BooleanOpenHashMap<BlockPos> running = new Object2BooleanOpenHashMap<>();
		Object2BooleanOpenHashMap<BlockPos> done = new Object2BooleanOpenHashMap<>();
		int next;
		boolean passing;
		long passStartNs = Long.MIN_VALUE / 2;
		Vec3 passEye = Vec3.ZERO;
		Split split = new Split(List.of(), List.of(), List.of(), List.of(), ShapeMesher.EMPTY, ShapeMesher.EMPTY, ShapeMesher.EMPTY);
		/** The near blocks cut up, and the next cut being worked out. */
		EspParts.Result parts = EspParts.NONE;
		CompletableFuture<EspParts.Result> cutting;
		EspParts.Scan cutScan;
		long cutCheckNs = Long.MIN_VALUE / 2;
		Vec3 cutEye = Vec3.ZERO;
		List<AABB> cutMobs = List.of();
		List<BlockPos> cutBlocks = List.of();
		double reach;
		/** The line of sight answers the cut used. */
		Object cutDone;

		SightState(boolean walls, boolean solid) {
			this.walls = walls;
			this.solid = solid;
		}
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

	private static void cutNear(Minecraft client, SightState state, Vec3 eye, long now, boolean solid) {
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
				Stray.LOGGER.warn("Could not cut up the gemstones near you", e);
			}
			state.cutting = null;
		}
		if (now - state.cutCheckNs < CUT_INTERVAL_NS) {
			return;
		}
		state.cutCheckNs = now;
		List<AABB> mobs = state.walls ? EspParts.mobs(client.level, client.player, eye) : List.of();
		EspParts.Scan world = EspParts.scan(client.level, eye);
		double reach = client.player.blockInteractionRange();
		if (world == state.cutScan && state.done == state.cutDone && reach == state.reach && state.cutBlocks == state.blocks && eye.distanceToSqr(state.cutEye) < 1.0e-6 && mobs.equals(state.cutMobs)) {
			return;
		}
		state.cutScan = world;
		state.reach = reach;
		state.cutDone = state.done;
		var done = state.done; // never written to once it is there
		state.cutEye = eye;
		state.cutMobs = mobs;
		List<BlockPos> blocks = state.blocks;
		state.cutBlocks = blocks;
		LongOpenHashSet vein = state.set;
		state.cutting = CompletableFuture.supplyAsync(() -> EspParts.find(eye, blocks, vein, world, mobs, reach, solid, state.walls,
			pos -> !state.walls || done.getOrDefault(pos, false)), MESHER);
	}

	private static final Map<String, SightState> SIGHT = new HashMap<>();
	/** Rays cast per frame for each list. */
	private static final int RAYS_PER_FRAME = 200;
	/** A new pass starts at most this often. */
	private static final long PASS_INTERVAL_NS = 100_000_000L;

	private static Split split(String key, List<BlockPos> blocks, boolean solid, boolean walls) {
		Minecraft client = Minecraft.getInstance();
		Vec3 eye = client.player.getEyePosition(client.getDeltaTracker().getGameTimeDeltaPartialTick(true));
		SightState state = SIGHT.get(key);
		if (state == null || state.walls != walls) {
			state = new SightState(walls, solid);
			SIGHT.put(key, state);
		}
		if (state.blocks != blocks) {
			state.blocks = blocks;
			// A new set each time: the mesher thread may still be reading the old one.
			state.set = new LongOpenHashSet(blocks.size());
			for (BlockPos pos : blocks) {
				state.set.add(pos.asLong());
			}
			state.passing = false;
			state.next = 0;
			// Until the pass reaches them, blocks keep their last answer (new ones count as hidden).
			publish(state);
		}
		long now = System.nanoTime();
		cutNear(client, state, eye, now, solid);
		if (walls && !state.passing && (state.next == 0 || eye.distanceToSqr(state.passEye) > 0.04)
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
				state.running.put(pos, seen(client, eye, pos, state.set, solid));
			}
			state.next = end;
			if (end >= blocks.size()) {
				state.passing = false;
				state.done = new Object2BooleanOpenHashMap<>(state.running);
				publish(state);
			}
		}
		return state.split;
	}

	/** Makes the visible/hidden lists from the last answers; keeps the old lists if nothing moved between them. */
	private static void publish(SightState state) {
		List<BlockPos> reached = new ArrayList<>();
		List<BlockPos> open = new ArrayList<>();
		List<BlockPos> visible = new ArrayList<>();
		List<BlockPos> hidden = new ArrayList<>();
		Vec3 eye = Minecraft.getInstance().player.getEyePosition();
		for (BlockPos pos : state.blocks) {
			if (state.solid && state.walls && inner(state.set, pos, eye)) {
				continue;
			}
			byte near = state.parts.states().get(pos.asLong());
			if (near == EspParts.REACHED) {
				reached.add(pos);
			} else if (near == EspParts.OPEN) {
				open.add(pos);
			} else if (near != EspParts.PARTLY) {
				(near == 0 && (!state.walls || state.done.getOrDefault(pos, false)) ? visible : hidden).add(pos);
			}
		}
		Split old = state.split;
		state.split = new Split(keep(old.reached(), reached), keep(old.near(), open), keep(old.visible(), visible), keep(old.hidden(), hidden),
			keep(old.openReached(), state.parts.reached()), keep(old.open(), state.parts.open()), keep(old.covered(), state.parts.covered()));
	}

	private static List<BlockPos> keep(List<BlockPos> old, List<BlockPos> made) {
		return made.equals(old) ? old : List.copyOf(made);
	}

	private static ShapeMesher.Mesh keep(ShapeMesher.Mesh old, ShapeMesher.Mesh made) {
		return made.equals(old) ? old : made;
	}

	/** Whether every side towards your eye touches the vein: of a solid block there is nothing to see then. */
	private static boolean inner(LongOpenHashSet vein, BlockPos pos, Vec3 eye) {
		for (Direction.Axis axis : Direction.Axis.values()) {
			double at = eye.get(axis) - pos.get(axis);
			if (at <= 1 && at >= 0) {
				continue; // level with it: neither side faces you
			}
			if (!vein.contains(pos.relative(axis, at > 1 ? 1 : -1).asLong())) {
				return false;
			}
		}
		return true;
	}

	/**
	 * A clear line from your eye to the block's centre, or one that first meets another block of
	 * the same vein (gemstone is glass: you see through it to this one; titanium is solid, so there
	 * it has to touch this one).
	 */
	private static boolean seen(Minecraft client, Vec3 eye, BlockPos pos, LongOpenHashSet vein, boolean solid) {
		Vec3 center = Vec3.atCenterOf(pos);
		BlockHitResult hit = clip(client, eye, center);
		if (hit.isInside()) {
			// Your head is in a block: look on from where the line leaves it.
			Vec3 way = center.subtract(eye);
			BlockPos in = hit.getBlockPos();
			double out = 1.0;
			for (Direction.Axis axis : Direction.Axis.values()) {
				double step = way.get(axis);
				if (Math.abs(step) > 1.0e-6) {
					out = Math.min(out, (in.get(axis) + (step > 0 ? 1 : 0) - eye.get(axis)) / step);
				}
			}
			hit = clip(client, eye.add(way.scale(Math.min(1.0, out + 1.0e-3))), center);
		}
		if (hit.getType() == HitResult.Type.MISS) {
			return true;
		}
		BlockPos at = hit.getBlockPos();
		return at.equals(pos) || vein.contains(at.asLong()) && (!solid || EspParts.touches(pos, at.getX(), at.getY(), at.getZ()));
	}

	private static BlockHitResult clip(Minecraft client, Vec3 from, Vec3 to) {
		return client.level.clip(new ClipContext(from, to, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, client.player));
	}

	private static void drawTitanium(StrayConfig config) {
		List<BlockPos> blocks = TitaniumTracker.active() ? TitaniumTracker.get().snapshot() : List.of();
		if (blocks.isEmpty()) {
			forget(TITANIUM);
			return;
		}
		drawBlocks(TITANIUM, blocks, config.commissionEspReachColor, ARGB.opaque(config.titaniumEspRgb), config.commissionEspHiddenColor,
			StrayConfig.clamp(config.titaniumEspOpacity, 0.08f, 0.85f), config.titaniumEspThroughWalls, config.titaniumEspStyle);
	}

	private static EspGpu.Uploaded uploaded(Meshes meshes, int index) {
		if (meshes.uploaded[index] == null) {
			meshes.uploaded[index] = new EspGpu.Uploaded(meshes.data[index]);
		}
		return meshes.uploaded[index];
	}

	/** The colour's own alpha counts on top of the opacity; at 0 nothing is drawn. */
	private static void draw(Meshes meshes, int index, int color, float opacity, boolean through, int style) {
		ShapeMesher.Mesh mesh = meshes.meshes[index];
		if (mesh.faces().isEmpty()) {
			return;
		}
		float own = ARGB.alphaFloat(color);
		int mode = Math.floorMod(style, STYLE_LABELS.length);
		int body = RenderCompat.argb(color, opacity * own);
		if (mode == STYLE_HAZE && VeinHaze.ready()) {
			if (ARGB.alpha(body) != 0) {
				VeinHaze.add(uploaded(meshes, index), body, through);
			}
			return;
		}
		int fill = mode == STYLE_OUTLINE ? 0 : body;
		// Outline only: the lines carry the whole look, so draw them solid.
		float alpha = mode == STYLE_OUTLINE ? 1f : Math.min(1f, opacity + 0.45f);
		int line = mode == STYLE_FILL ? 0 : RenderCompat.argb(color, alpha * own);
		if (ARGB.alpha(fill) == 0 && ARGB.alpha(line) == 0) {
			return;
		}
		if (through && EspGpu.ready()) {
			EspGpu.add(uploaded(meshes, index), fill, line);
			return;
		}
		RenderCompat.top(Gizmos.addGizmo(new MeshGizmo(mesh, fill, line)), through);
	}

	/**
	 * Gizmos are immediate-mode and must be re-emitted every frame, but a mesh only depends on
	 * its blocks (and, for panes, their neighbours), so it is kept until those change. The new one
	 * is built on another thread; until it is ready the old one stays. {@code made} are finished
	 * meshes that go after the blocks' own and are swapped in together with them.
	 */
	private static Meshes meshes(String key, List<BlockPos> vein, List<List<BlockPos>> blocks, ShapeMesher.Mesh... made) {
		Meshes state = MESHES.get(key);
		if (state == null || state.meshes.length != blocks.size() + made.length) {
			release(state);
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
				Stray.LOGGER.warn("Could not build the {} outline", key, e);
			}
			state.building = null;
		}
		long now = System.nanoTime();
		int revision = GemstoneTracker.get().revision();
		boolean changed = !vein.equals(state.vein);
		if (!changed && state.revision != revision && now - state.builtNs >= PARTIAL_REFRESH_NS) {
			for (ShapeMesher.Mesh mesh : state.meshes) {
				changed |= mesh.hasPartial();
			}
		}
		if (changed) {
			state.vein = vein;
			// Shapes only change when a block does.
			ShapeMesher.Input known = state.revision == revision ? state.input : NO_INPUT;
			state.input = ShapeMesher.capture(Minecraft.getInstance().level, vein, known);
			state.revision = revision;
		}
		boolean[] rebuild = new boolean[blocks.size()];
		boolean any = false;
		for (int i = 0; i < rebuild.length; i++) {
			rebuild[i] = changed || i >= state.blocks.size() || !blocks.get(i).equals(state.blocks.get(i));
			any |= rebuild[i];
		}
		for (int i = 0; i < made.length; i++) {
			any |= made[i] != state.meshes[blocks.size() + i];
		}
		state.blocks = blocks;
		if (any) {
			state.builtNs = now;
			ShapeMesher.Input input = state.input;
			ShapeMesher.Mesh[] meshes = state.meshes.clone();
			EspGpu.Data[] data = state.data.clone();
			// Each list on its own thread; together they are handed over once all are done.
			List<CompletableFuture<Void>> parts = new ArrayList<>();
			for (int i = 0; i < meshes.length; i++) {
				int at = i;
				List<BlockPos> list = i < rebuild.length && rebuild[i] ? blocks.get(i) : null;
				ShapeMesher.Mesh done = i < rebuild.length ? null : made[i - rebuild.length];
				if (list != null || done != null && done != meshes[i]) {
					parts.add(CompletableFuture.runAsync(() -> {
						meshes[at] = list != null ? ShapeMesher.build(input, list) : done;
						data[at] = EspGpu.pack(meshes[at]);
					}, MESHER));
				}
			}
			state.building = CompletableFuture.allOf(parts.toArray(CompletableFuture[]::new)).thenApply(all -> new Built(meshes, data));
		}
		return state;
	}
}
