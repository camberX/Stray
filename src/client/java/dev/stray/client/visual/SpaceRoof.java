package dev.stray.client.visual;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuSampler;
import dev.stray.Stray;
import dev.stray.client.config.IslandSaves;
import dev.stray.client.config.StrayConfig;
import dev.stray.client.editor.GhostBlocks;
import dev.stray.client.dungeon.DevMode;
import dev.stray.client.location.SkyblockLocation;
import dev.stray.client.mixin.RenderPipelinesInvoker;
import dev.stray.client.mixin.RenderTypeAccessor;
import dev.stray.client.movement.Freecam;
import dev.stray.client.render.StrayShaders;
import dev.stray.client.util.Chat;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientChunkEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.BarrierBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.IronBarsBlock;
import net.minecraft.world.level.block.LightBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.StructureVoidBlock;
import net.minecraft.world.level.block.TransparentBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.apache.commons.lang3.ArrayUtils;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.function.BiConsumer;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

/**
 * Space Roof: dungeon rooms get a night sky under their ceiling (a shader that looks things up
 * by view direction, so it seems endlessly far away), running down the walls and pillars a
 * few blocks and dissolving there in clouds, so the bricks come back below.
 *
 * <p>The sky is a flat layer at a chosen height over the room's whole floor plan (blocks stick
 * through it), placed by hand per room with the sky painter
 * ({@code /stray debug dev roof edit}). Boss rooms and the Dungeon Hub always sit at the same
 * place, so everything is saved in world coordinates, by the room part's name.
 *
 * <p>Purely visual: depth tested like vanilla, so anything in front of it stays in front.
 */
public final class SpaceRoof {
	private static final Identifier SHADER = Stray.id("core/space_roof");
	private static final Path FILE = IslandSaves.DIR.resolve("space-roofs.json");
	/** Rooms nearer than this (blocks, horizontally from the camera) are drawn. */
	private static final double RANGE = 96.0;
	/** Just off the faces it covers, so it never z-fights with them. */
	private static final float INSET = 0.004f;
	/** Quads grow this much past their edges, so neighbours overlap instead of leaving hairlines. */
	private static final float GROW = 0.006f;
	/** Floats per quad: four vertices of x, y, z and how far inside. */
	private static final int QUAD = 16;
	/** Floats per block-effect quad: four vertices of x, y, z, depth under the sky, and the fade plus the sideways amount. */
	private static final int GLOW_QUAD = 20;
	/** Blocks under the sky (past the fade) that the block effects reach. */
	private static final int GLOW_DEPTH = 8;
	/** The block effects sit closer to the blocks than the sky, so the sky covers them where it's solid. */
	private static final float GLOW_INSET = 0.002f;

	/** A sky layer: its height (the plane's y) and its x, z cells. */
	record Sheet(int y, Set<Long> cells) {
	}

	/** Layers per room name. */
	private static final Map<String, List<Sheet>> SAVED = new LinkedHashMap<>();
	/** Carved-out boxes per room name, {x0, y0, z0, x1, y1, z1} (inclusive): no sky inside them. */
	private static final Map<String, List<int[]>> CARVES = new LinkedHashMap<>();
	private static boolean loaded;
	/** Bumped on every change, so baked rooms rebuild. */
	private static int version;

	/** The kinds of geometry: the sky on the blocks, the flat layer itself, the block effects, the floor effects. */
	private static final int SKY = 0;
	private static final int SHEET = 1;
	private static final int GLOW = 2;
	private static final int FLOOR = 3;
	/** The block and floor effects under the sky. */
	private static final int[] DRAW_ORDER = {FLOOR, GLOW, SKY, SHEET};

	private static int floatsPerQuad(int kind) {
		return kind <= SHEET ? QUAD : GLOW_QUAD;
	}

	/** A piece of a room's sky (about one chunk), skipped when it's out of view. */
	record Tile(float[] quads, int count, AABB box) {
	}

	/** The saves and settings a sky was built with. */
	private record Look(int version, float fade, int glowFlags, int floorFlags, int lift) {
	}

	/** A room's sky: its tiles by kind, and which world columns have a layer at which heights (for stardust). */
	private record Baked(String name, Look look, Tile[][] tiles, Map<Long, int[]> plan,
		double minX, double minZ, double maxX, double maxZ, int chunksLoaded, int[] tops, int lowY, int highY, long[] hashes) {
		static Baked nothing(String name, Look look) {
			return new Baked(name, look, new Tile[4][0], Map.of(), 0, 0, 0, 0, -1, new int[0], 0, -1, new long[4]);
		}

		boolean empty() {
			return tiles[SKY].length == 0 && tiles[SHEET].length == 0;
		}

		/** Whether a column is over it, or at most {@code margin} blocks beside it. */
		boolean covers(double x, double z, double margin) {
			return !empty() && x >= minX - margin && x <= maxX + margin && z >= minZ - margin && z <= maxZ + margin;
		}
	}

	/** The rooms shown now, by name, and their baked sky. */
	private static final Set<String> SEEN = new HashSet<>();
	private static final Map<String, Baked> BAKED = new HashMap<>();
	private static ClientLevel lastLevel;

	private SpaceRoof() {
	}

	public static void init() {
		LevelRenderEvents.COLLECT_SUBMITS.register(context -> benchFrame());
		// A chunk (re)loaded inside a part: built again shortly, like a block change.
		ClientChunkEvents.CHUNK_LOAD.register((level, chunk) -> {
			int x0 = chunk.getPos().getMinBlockX();
			int z0 = chunk.getPos().getMinBlockZ();
			Runnable mark = () -> {
				for (int dx = 0; dx < 16; dx += 15) {
					for (int dz = 0; dz < 16; dz += 15) {
						onColumnChanged(x0 + dx, z0 + dz);
					}
				}
			};
			// The parts are only touched on the main thread.
			Minecraft client = Minecraft.getInstance();
			if (client.isSameThread()) {
				mark.run();
			} else {
				client.execute(mark);
			}
		});
		streamLive(SpaceDust::any, SpaceDust::renderType, SpaceDust::emit);
		streamLive(SpaceDebris::any, SpaceDebris::renderType, SpaceDebris::emit);
		LevelRenderEvents.COLLECT_SUBMITS.register(context -> {
			if (!active() || context.poseStack() == null || !StrayShaders.ready()) {
				return;
			}
			Vec3 camera = context.levelState().cameraRenderState.pos;
			StrayConfig config = StrayConfig.get();
			syncMeshes(config);
			// Only the parts around the sky right above you: the phases stacked above and below
			// (behind floors and ceilings) cost frame time for nothing.
			int above = skyAbove((int) Math.floor(camera.x), camera.y, (int) Math.floor(camera.z));
			if (above != Integer.MIN_VALUE) {
				lastSky = above;
			}
			if (SpaceRoofGpu.broken()) {
				stream(context, camera, config);
				return;
			}
			// Drawn from the GPU (uploaded once), all in one batch in this order: the block and floor
			// effects under the sky, then the sky, then the specks over it. One placeholder goes
			// through the queue; each extra batch would cost its own setup every frame.
			List<SpaceRoofGpu.Layer> layers = new ArrayList<>();
			for (int kind : DRAW_ORDER) {
				List<SpaceRoofGpu.Mesh> meshes = new ArrayList<>();
				for (RoomMeshes room : MESHES.values()) {
					if (room.meshes[kind] != null && !hidden(HIDDEN_BIT[kind]) && room.baked.covers(camera.x, camera.z, RANGE) && nearSky(room.baked)) {
						meshes.add(room.meshes[kind]);
					}
				}
				if (!meshes.isEmpty()) {
					layers.add(new SpaceRoofGpu.Layer(renderType(kind, config), meshes));
				}
			}
			List<SpaceRoofGpu.Live> lives = new ArrayList<>();
			if (!hidden(8)) {
				if (SpaceDebris.any()) {
					lives.add(new SpaceRoofGpu.Live(SpaceDebris.renderType(), sink -> SpaceDebris.emit(sink, camera)));
				}
				if (SpaceDust.any()) {
					lives.add(new SpaceRoofGpu.Live(SpaceDust.renderType(), sink -> SpaceDust.emit(sink, camera)));
				}
			}
			if (layers.isEmpty() && lives.isEmpty()) {
				return;
			}
			// The placeholder goes through Minecraft's solid pass (a carrier that doesn't blend): the
			// see-through pass takes another path with Improved Transparency on, where nothing of
			// Space roof would draw. Its own layers still draw with their own blending, in order.
			RenderType carrier = carrierType();
			context.submitNodeCollector().submitCustomGeometry(context.poseStack(), carrier,
				(pose, consumer) -> SpaceRoofGpu.queueAll(carrier, layers, lives, camera, consumer));
		});
	}

	/** Stardust and debris when the GPU draw doesn't work: each kind goes through Minecraft's queue on its own. */
	private static void streamLive(BooleanSupplier any, Supplier<RenderType> type, BiConsumer<SpaceRoofGpu.Sink, Vec3> writer) {
		LevelRenderEvents.COLLECT_SUBMITS.register(context -> {
			if (!SpaceRoofGpu.broken() || !any.getAsBoolean() || context.poseStack() == null || !StrayShaders.ready() || !active() || hidden(8)) {
				return;
			}
			Vec3 eye = context.levelState().cameraRenderState.pos;
			context.submitNodeCollector().order(2).submitCustomGeometry(context.poseStack(), type.get(),
				(pose, consumer) -> writer.accept((x, y, z, u, v, argb) -> consumer.addVertex(pose, x, y, z).setUv(u, v).setColor(argb), eye));
		});
	}

	/**
	 * The fallback when the GPU draws never happen (another mod changing how batches are drawn):
	 * every visible tile sent each frame, as before. Same look, more CPU.
	 */
	private static void stream(LevelRenderContext context, Vec3 camera, StrayConfig config) {
		Frustum frustum = context.levelState().cameraRenderState.cullFrustum;
		float cx = (float) camera.x;
		float cy = (float) camera.y;
		float cz = (float) camera.z;
		int glowBits = glowFlags(config);
		for (int kind : DRAW_ORDER) {
			int argb = argb(kind, config, glowBits);
			List<Tile> near = new ArrayList<>();
			for (Baked baked : BAKED.values()) {
				if (baked.covers(camera.x, camera.z, RANGE)) {
					visible(baked.tiles[kind], camera, frustum, near);
				}
			}
			if (argb >>> 24 != 0 && !near.isEmpty()) {
				float fixedV = fixedV(kind, config);
				context.submitNodeCollector().order(kind <= SHEET ? 1 : 0).submitCustomGeometry(context.poseStack(), renderType(kind, config),
					(pose, consumer) -> streamTiles(consumer, pose, near, floatsPerQuad(kind), cx, cy, cz, fixedV, argb));
			}
		}
	}

	/** Every vertex's colour; its alpha tells the effects' shaders what's on (0: nothing to draw). */
	private static int argb(int kind, StrayConfig config, int glowBits) {
		int alpha = kind == GLOW ? glowBits : kind == FLOOR ? floorShaderBits(config) : 0xFF;
		return alpha << 24 | config.spaceRoofRgb & 0xFFFFFF;
	}

	/** The sky's opacity goes to its shader as the second UV value; the effects have their own there. */
	private static float fixedV(int kind, StrayConfig config) {
		return kind <= SHEET ? StrayConfig.clamp(config.spaceRoofOpacity, 0f, 1f) : 0f;
	}

	private static void streamTiles(VertexConsumer consumer, PoseStack.Pose pose, List<Tile> tiles, int floatsPerQuad, float cx, float cy, float cz, float fixedV, int argb) {
		int perVertex = floatsPerQuad / 4;
		for (Tile tile : tiles) {
			float[] q = tile.quads;
			int floats = tile.count * floatsPerQuad;
			for (int o = 0; o < floats; o += perVertex) {
				consumer.addVertex(pose, q[o] - cx, q[o + 1] - cy, q[o + 2] - cz).setUv(q[o + 3], perVertex >= 5 ? q[o + 4] : fixedV).setColor(argb);
			}
		}
	}

	// ------------------------------------------------------------------ benchmark

	/**
	 * Parts left out (for the benchmark): 1 sky, 2 block effects, 4 floor effects, 8 stardust,
	 * debris and ripples; 16, 32, 64 just the nebula light, glowing seams or space cracks.
	 */
	private static int hidden;
	/** Which part each kind of geometry is. */
	private static final int[] HIDDEN_BIT = {1, 1, 2, 4};

	static boolean hidden(int part) {
		return (hidden & part) != 0;
	}

	private static final String[] BENCH_NAMES = {"everything on", "no sky", "no block effects", "no floor effects", "no stardust and debris",
		"no nebula light", "no glowing seams", "no space cracks", "everything off"};
	private static final int[] BENCH_MASKS = {0, 1, 2, 4, 8, 16, 32, 64, 15};
	/** Each round measures every setup for a short while, in turn, so slow drift (clocks, heat) hits all of them alike. */
	private static final int BENCH_ROUNDS = 8;
	private static final int BENCH_WARM = 20;
	private static final int BENCH_FRAMES = 150;
	private static int benchStep = -1;
	private static int benchFrame;
	private static long benchLast;
	private static final long[][] BENCH_TIMES = new long[BENCH_MASKS.length][BENCH_ROUNDS * BENCH_FRAMES];

	/** {@code /stray debug dev roof bench}: frame times with each part left out in turn. */
	public static String bench() {
		if (benchStep >= 0) {
			return "already measuring.";
		}
		benchStep = 0;
		benchFrame = 0;
		benchLast = 0L;
		hidden = BENCH_MASKS[0];
		return "measuring, keep still and don't touch anything for a few seconds (stand where the sky is in view, FPS limit off).";
	}

	/** Every frame: times the frame; moves to the next setup when enough frames are in. */
	private static void benchFrame() {
		if (benchStep < 0) {
			return;
		}
		long now = System.nanoTime();
		int setup = benchStep % BENCH_MASKS.length;
		int round = benchStep / BENCH_MASKS.length;
		if (benchLast != 0L && benchFrame >= BENCH_WARM) {
			BENCH_TIMES[setup][round * BENCH_FRAMES + benchFrame - BENCH_WARM] = now - benchLast;
		}
		benchLast = now;
		if (++benchFrame < BENCH_WARM + BENCH_FRAMES) {
			return;
		}
		benchStep++;
		benchFrame = 0;
		benchLast = 0L;
		if (benchStep < BENCH_ROUNDS * BENCH_MASKS.length) {
			hidden = BENCH_MASKS[benchStep % BENCH_MASKS.length];
			return;
		}
		benchStep = -1;
		hidden = 0;
		double[] result = new double[BENCH_MASKS.length];
		for (int i = 0; i < result.length; i++) {
			long[] sorted = BENCH_TIMES[i].clone();
			Arrays.sort(sorted);
			result[i] = sorted[sorted.length / 2] / 1000.0;
		}
		double on = result[0];
		double off = result[result.length - 1];
		StringBuilder out = new StringBuilder("costs (median frame): total §f")
			.append(String.format(Locale.ROOT, "%.0f µs", on - off))
			.append(String.format(Locale.ROOT, " §7(%.0f FPS with it, %.0f without)", 1e6 / on, 1e6 / off));
		int glowOn = glowFlags(StrayConfig.get());
		for (int i = 1; i < BENCH_MASKS.length - 1; i++) {
			int mask = BENCH_MASKS[i];
			// The single block effects only when they're on.
			if (mask >= 16 && (glowOn & mask >> 4) == 0) {
				continue;
			}
			out.append("§7, ").append(mask >= 16 ? "of which " : "").append(BENCH_NAMES[i].substring(3)).append(" §f")
				.append(String.format(Locale.ROOT, "%.0f µs", on - result[i]));
		}
		Minecraft client = Minecraft.getInstance();
		if (client.player != null) {
			client.player.sendSystemMessage(Chat.line("Space roof", out.toString()));
		}
	}

	/** The sky layer last seen right above the camera (MIN_VALUE: none yet, then every part is drawn). */
	private static int lastSky = Integer.MIN_VALUE;
	/** Which layers count as the sky you're under: this far below and above the one right above you. */
	private static final int NEAR_BELOW = 15;
	private static final int NEAR_ABOVE = 30;

	private static boolean nearSky(Baked baked) {
		if (lastSky == Integer.MIN_VALUE) {
			return true;
		}
		for (int top : baked.tops) {
			if (top >= lastSky - NEAR_BELOW && top <= lastSky + NEAR_ABOVE) {
				return true;
			}
		}
		return false;
	}

	/** A room's uploaded meshes by kind, for one bake and one look (colour, opacity, effects). */
	private static final class RoomMeshes {
		Baked baked;
		final SpaceRoofGpu.Mesh[] meshes = new SpaceRoofGpu.Mesh[4];
		final long[] styles = {Long.MIN_VALUE, Long.MIN_VALUE, Long.MIN_VALUE, Long.MIN_VALUE};

		void close() {
			for (int kind = 0; kind < 4; kind++) {
				close(kind);
			}
		}

		void close(int kind) {
			if (meshes[kind] != null) {
				meshes[kind].close();
				meshes[kind] = null;
			}
		}
	}

	private static final Map<String, RoomMeshes> MESHES = new HashMap<>();

	private static void forgetRooms() {
		SEEN.clear();
		BAKED.clear();
		lastSky = Integer.MIN_VALUE;
		CHANGED.clear();
		BUILT_AT.clear();
		FIRST_BUILT.clear();
		for (RoomMeshes room : MESHES.values()) {
			room.close();
		}
		MESHES.clear();
	}

	/** Uploads what's new or changed, frees what's gone (render thread). */
	private static void syncMeshes(StrayConfig config) {
		MESHES.entrySet().removeIf(entry -> {
			RoomMeshes room = entry.getValue();
			Baked now = BAKED.get(entry.getKey());
			if (now == room.baked) {
				return false;
			}
			if (now == null) {
				room.close();
				return true;
			}
			// Rebuilt: only what came out different is uploaded again (most rebuilds after a
			// block change come out the same, or change just the floor).
			for (int kind = 0; kind < 4; kind++) {
				if (room.baked.hashes[kind] != now.hashes[kind]) {
					room.styles[kind] = Long.MIN_VALUE;
				}
			}
			room.baked = now;
			return false;
		});
		// The benchmark can leave single block effects out (bits 16, 32, 64 of hidden).
		int glowBits = glowFlags(config) & ~(hidden >> 4 & 7);
		for (Baked baked : BAKED.values()) {
			RoomMeshes room = MESHES.computeIfAbsent(baked.name, name -> new RoomMeshes());
			room.baked = baked;
			for (int kind = 0; kind < 4; kind++) {
				int argb = argb(kind, config, glowBits);
				float fixedV = fixedV(kind, config);
				long style = (long) argb << 32 | Float.floatToIntBits(fixedV) & 0xFFFFFFFFL;
				if (room.styles[kind] != style) {
					room.close(kind);
					room.meshes[kind] = argb >>> 24 == 0 ? null : upload(baked.name + KIND_NAMES[kind], baked.tiles[kind], floatsPerQuad(kind), fixedV, argb);
					room.styles[kind] = style;
				}
			}
		}
	}

	private static final String[] KIND_NAMES = {" sky", " sheet", " glow", " floor"};

	private static SpaceRoofGpu.Mesh upload(String name, Tile[] tiles, int floatsPerQuad, float fixedV, int argb) {
		try {
			return SpaceRoofGpu.upload(name, tiles, floatsPerQuad, fixedV, argb);
		} catch (RuntimeException e) {
			Stray.LOGGER.warn("Space roof: upload failed", e);
			return null;
		}
	}

	/** The tiles in range and in view. */
	private static void visible(Tile[] tiles, Vec3 camera, Frustum frustum, List<Tile> out) {
		for (Tile tile : tiles) {
			AABB box = tile.box;
			if (camera.x >= box.minX - RANGE && camera.x <= box.maxX + RANGE && camera.z >= box.minZ - RANGE && camera.z <= box.maxZ + RANGE
				&& (frustum == null || frustum.isVisible(box))) {
				out.add(tile);
			}
		}
	}

	/** Which block effects are on, as bits for the shader: 1 nebula light, 2 glowing seams, 4 space cracks. */
	private static int glowFlags(StrayConfig config) {
		return (config.spaceRoofLight ? 1 : 0) | (config.spaceRoofSeams ? 2 : 0) | (config.spaceRoofCracks ? 4 : 0);
	}

	/** For the shader: bit 0 the starlit floor, bits 1 to 7 its strength in 32nds (Reflection strength slider). */
	private static int floorShaderBits(StrayConfig config) {
		int on = floorFlags(config);
		if (on == 0) {
			return 0;
		}
		int level = Math.clamp(Math.round(StrayConfig.clamp(config.spaceRoofReflectStrength, 0.25f, 3f) * 32f), 1, 127);
		return on | level << 1;
	}

	/** Which floor effects are on, as bits for the shader: 1 starlit floor (the haze is fog, see CustomFog). */
	private static int floorFlags(StrayConfig config) {
		return config.spaceRoofReflect ? 1 : 0;
	}

	/** Client tick: notes the room you're in, bakes one room at a time, forgets on world change. */
	private static int ticks;

	/** Parts with blocks changed since they were built, and the tick of the last change. */
	private static final Map<String, Integer> CHANGED = new HashMap<>();
	/** Ticks after the last change before a changed part is built again (a gate opening sends many). */
	private static final int CHANGE_SETTLE = 20;
	/** At most one rebuild per part this often (ticks), for blocks that keep changing. */
	private static final int REBUILD_GAP = 60;
	/** When each part was last built (tick). */
	private static final Map<String, Integer> BUILT_AT = new HashMap<>();
	/**
	 * Rebuilds after a part's first build in a world (ticks): its chunks may still have been
	 * arriving, so it's built again a few times until they surely have, whatever events came.
	 */
	private static final int[] SETTLE_REBUILDS = {40, 100, 200, 400};
	/** Per part: the tick of its first build in this world, and how many of SETTLE_REBUILDS are done. */
	private static final Map<String, int[]> FIRST_BUILT = new HashMap<>();

	/** A chunk (re)loaded: any height there can have changed. */
	private static void onColumnChanged(int x, int z) {
		markChanged(x, z, Integer.MIN_VALUE, Integer.MAX_VALUE);
	}

	/**
	 * A block changed (server update): the parts it lies in (with a margin for walls and the gap
	 * filling) are built again shortly, so their sky follows gates opening, blocks placed or
	 * removed, instead of keeping faces where blocks used to be.
	 */
	public static void onBlockChanged(BlockPos pos) {
		if (!BAKED.isEmpty() && pos != null) {
			// Its height too: F7's phases are stacked over each other, and a change in one phase
			// shouldn't rebuild the others.
			markChanged(pos.getX(), pos.getZ(), pos.getY(), pos.getY());
		}
	}

	private static void markChanged(int x, int z, int fromY, int toY) {
		for (Baked baked : BAKED.values()) {
			if (baked.covers(x, z, REGROW + 8) && toY >= baked.lowY && fromY <= baked.highY) {
				CHANGED.put(baked.name, ticks);
			}
		}
	}

	/** The world editor changed how a section looks: the parts it lies in are built again soon after the last edit. */
	public static void onEdited(int sx, int sy, int sz) {
		int margin = REGROW + 8;
		for (Baked baked : BAKED.values()) {
			if (!baked.empty() && (sx << 4) + 15 >= baked.minX - margin && sx << 4 <= baked.maxX + margin
				&& (sz << 4) + 15 >= baked.minZ - margin && sz << 4 <= baked.maxZ + margin
				&& (sy << 4) + 15 >= baked.lowY && sy << 4 <= baked.highY) {
				CHANGED.put(baked.name, ticks - CHANGE_SETTLE / 2);
				// The wait between rebuilds is for blocks the server keeps changing, not for edits.
				BUILT_AT.remove(baked.name);
			}
		}
	}

	/** Loaded chunks over a place's area, with a margin for its walls and the gap filling. */
	private static int chunksLoaded(ClientLevel level, double minX, double minZ, double maxX, double maxZ) {
		int margin = REGROW + 8;
		int x0 = ((int) Math.floor(minX) - margin) >> 4;
		int z0 = ((int) Math.floor(minZ) - margin) >> 4;
		int x1 = ((int) Math.floor(maxX) + margin) >> 4;
		int z1 = ((int) Math.floor(maxZ) + margin) >> 4;
		int loaded = 0;
		for (int cx = x0; cx <= x1; cx++) {
			for (int cz = z0; cz <= z1; cz++) {
				if (level.hasChunk(cx, cz)) {
					loaded++;
				}
			}
		}
		return loaded;
	}

	public static void tick(Minecraft client) {
		ticks++;
		if (client.level != lastLevel) {
			lastLevel = client.level;
			forgetRooms();
			SpaceDust.clear();
			SpaceDebris.clear();
		}
		if (!active() || client.level == null) {
			SpaceDust.clear();
			SpaceDebris.clear();
			return;
		}
		load();
		SpaceDust.tick(client);
		SpaceDebris.tick(client);
		// Boss rooms only (F7: every phase and P3 section at once; each is its own area).
		List<String> bosses = bossRooms();
		if (bosses.isEmpty()) {
			forgetRooms();
		} else {
			SEEN.addAll(bosses);
			SEEN.retainAll(bosses);
			BAKED.keySet().retainAll(SEEN);
		}
		// Baking runs off the main thread, one room at a time; the old sky stays up meanwhile.
		if (baking != null) {
			if (!baking.isDone()) {
				return;
			}
			try {
				Baked done = baking.get();
				if (bakingLevel == client.level && SEEN.contains(done.name)) {
					BAKED.put(done.name, done);
				}
			} catch (Exception e) {
				// Reading the world from another thread failed (another mod may not allow it): log it
				// once and bake on the main thread from now on.
				if (!mainThreadBake) {
					Stray.LOGGER.warn("Space roof: background bake failed, baking on the main thread from now on", e);
				}
				mainThreadBake = true;
				bakeError = String.valueOf(e.getCause() != null ? e.getCause() : e);
			}
			baking = null;
		}
		float fade = Math.max(0f, StrayConfig.get().spaceRoofFade);
		int glow = glowFlags(StrayConfig.get());
		int floor = floorFlags(StrayConfig.get());
		for (String seen : SEEN) {
			Baked old = BAKED.get(seen);
			int lift = lift(seen);
			// Built before all its chunks had loaded (just after joining or switching worlds): built
			// again once more of them are in, so its edges aren't left as if they were air.
			boolean moreChunks = old != null && old.chunksLoaded >= 0 && ticks % 20 == 0
				&& chunksLoaded(client.level, old.minX, old.minZ, old.maxX, old.maxZ) > old.chunksLoaded;
			Integer changedAt = CHANGED.get(seen);
			Integer builtAt = BUILT_AT.get(seen);
			boolean blocksChanged = changedAt != null && ticks - changedAt >= CHANGE_SETTLE
				&& (builtAt == null || ticks - builtAt >= REBUILD_GAP);
			int[] first = FIRST_BUILT.get(seen);
			boolean settle = first != null && first[1] < SETTLE_REBUILDS.length && ticks - first[0] >= SETTLE_REBUILDS[first[1]];
			Look was = old == null ? null : old.look;
			if (was != null && was.version == version && was.fade == fade && was.glowFlags == glow && was.floorFlags == floor && was.lift == lift && !moreChunks
				&& !blocksChanged && !settle) {
				continue;
			}
			// Everything it reads from the saves is copied here, on the main thread.
			// Changes from here on count for the next build.
			CHANGED.remove(seen);
			BUILT_AT.put(seen, ticks);
			if (first == null) {
				FIRST_BUILT.put(seen, new int[] {ticks, 0});
			} else if (settle) {
				first[1]++;
			}
			List<Sheet> sheets = List.copyOf(SAVED.getOrDefault(seen, List.of()));
			List<int[]> carved = carves(seen);
			ClientLevel level = client.level;
			GhostBlocks.View edits = GhostBlocks.view();
			Look look = new Look(version, fade, glow, floor, lift);
			if (mainThreadBake) {
				try {
					BAKED.put(seen, bake(level, edits, seen, sheets, carved, look));
				} catch (RuntimeException e) {
					bakeError = String.valueOf(e);
					Stray.LOGGER.warn("Space roof: bake failed", e);
					BAKED.put(seen, Baked.nothing(seen, look));
				}
				return;
			}
			bakingLevel = level;
			baking = BAKER.submit(() -> bake(level, edits, seen, sheets, carved, look));
			return;
		}
	}

	private static final ExecutorService BAKER = Executors.newSingleThreadExecutor(r -> {
		Thread thread = new Thread(r, "Stray space roof");
		thread.setDaemon(true);
		thread.setPriority(Thread.MIN_PRIORITY);
		return thread;
	});
	private static Future<Baked> baking;
	/**
	 * Set when a background build failed once (then builds run on the main thread). A build in
	 * the background can read a chunk that's still being loaded; every chunk load rebuilds the
	 * parts it's in shortly after (CHANGED), which redoes such a build once the chunk is complete.
	 */
	private static boolean mainThreadBake;
	private static String bakeError;
	private static ClientLevel bakingLevel;

	/** The looks of the sky (Style dropdown); index = StrayConfig.spaceRoofStyle. */
	public static final String[] STYLES = {"Space", "Aurora", "Under the sea", "Storm", "Northern lights"};
	static final int STYLE_SPACE = 0;
	static final int STYLE_AURORA = 1;
	static final int STYLE_NORTHERN = 4;

	static int style() {
		return Math.floorMod(StrayConfig.get().spaceRoofStyle, STYLES.length);
	}

	/** The roof pieces with a height slider: name and label. */
	public static final String[][] PIECES = {
		{"@boss:f1", "F1 boss"}, {"@boss:f2", "F2 boss"}, {"@boss:f3", "F3 boss"}, {"@boss:f4", "F4 boss"},
		{"@boss:f5", "F5 boss"}, {"@boss:f6", "F6 boss"},
		{"@boss:f7:p1", "P1"}, {"@boss:f7:p2", "P2"}, {"@boss:f7:p3s1", "P3 section 1"}, {"@boss:f7:p3s2", "P3 section 2"},
		{"@boss:f7:p3s3", "P3 section 3"}, {"@boss:f7:p3s4", "P3 section 4"}, {"@boss:f7:p3core", "P3 core"},
		{"@boss:f7:p3", "P3 rest"}, {"@boss:f7:p4", "P4"}, {"@boss:f7:p5", "P5"}, {"@hub:dungeon", "Dungeon Hub"}
	};

	/** A piece's height slider (blocks, -6 to +6). */
	static int lift(String name) {
		Integer lift = StrayConfig.get().spaceRoofHeights.get(name);
		return lift == null ? 0 : Math.clamp(lift, -6, 6);
	}

	static boolean active() {
		return StrayConfig.get().spaceRoof && (SkyblockLocation.inDungeon || inHub() || DevMode.on() || SkyEditor.active() || debugBoss > 0);
	}

	static void turnOn() {
		StrayConfig config = StrayConfig.get();
		if (!config.spaceRoof) {
			config.spaceRoof = true;
			config.save();
		}
	}

	// ------------------------------------------------------------------ dungeon hub

	/** {@code /stray debug dev roof hub}: act as if you're in the Dungeon Hub. */
	private static boolean debugHub;

	/** The Dungeon Hub (or the debug override): one place, its layers kept in world coordinates like the boss's. */
	static boolean inHub() {
		return debugHub || SkyblockLocation.inDungeonHub();
	}

	private static final String HUB = "@hub:dungeon";

	/** The Dungeon Hub override is on. */
	public static boolean hubForced() {
		return debugHub;
	}

	/** The boss floor the override acts as, 0 when it is off. */
	public static int bossForced() {
		return debugBoss;
	}

	public static boolean regrowOn() {
		return regrowOn;
	}

	/** {@code /stray debug dev roof hub}. */
	public static String debugHub() {
		debugHub = !debugHub;
		if (debugHub) {
			turnOn();
			return "acting as if you're in the Dungeon Hub (layers saved as @hub:dungeon, in world coordinates). Run it again to stop.";
		}
		return "Dungeon Hub override off.";
	}

	// ------------------------------------------------------------------ boss rooms

	/** {@code /stray debug dev roof boss <floor>}: act as if you're in that floor's boss room (0: off). */
	private static int debugBoss;

	/** The boss floor you're on (debug override first, else a real boss fight), 0 outside one. */
	static int bossFloor() {
		return debugBoss > 0 ? debugBoss : SkyblockLocation.inDungeon && SkyblockLocation.inBoss ? SkyblockLocation.dungeonFloor : 0;
	}

	/**
	 * F7's parts, each tuned on its own: the phases by height (like quoi: P1 over 210, P2 over
	 * 155, P3 over 100, P4 over 45, P5 below) and P3's four sections and the Core area by place
	 * (F7Phase's boxes). P3 outside those is "p3".
	 */
	static final String[] F7_PARTS = {"p1", "p2", "p3s1", "p3s2", "p3s3", "p3s4", "p3core", "p3", "p4", "p5"};

	/** A part of P3: its blocks from x0, z0 to x1, z1 (block middles). */
	private record P3Area(String part, int x0, int x1, int z0, int z1) {
	}

	private static final P3Area[] P3_AREAS = {
		new P3Area("p3s1", 89, 113, 30, 122), new P3Area("p3s2", 19, 111, 121, 145), new P3Area("p3s3", -6, 19, 51, 143),
		new P3Area("p3s4", -2, 90, 27, 51), new P3Area("p3core", 41, 68, 59, 117)
	};

	public static String f7Part(int bx, int by, int bz) {
		if (by > 155) {
			return by > 210 ? "p1" : "p2";
		}
		if (by <= 100) {
			return by <= 45 ? "p5" : "p4";
		}
		double x = bx + 0.5;
		double z = bz + 0.5;
		for (P3Area area : P3_AREAS) {
			if (x >= area.x0 && x <= area.x1 && z >= area.z0 && z <= area.z1) {
				return area.part;
			}
		}
		return "p3";
	}

	private static String bossPart(int floor, String part) {
		return "@boss:f" + floor + (part == null ? "" : ":" + part);
	}

	/**
	 * The boss room part holding world block (x, y, z): on F7 its phase or P3 section
	 * ({@code @boss:f7:p3s2}), on other floors the whole room ({@code @boss:f<floor>}). Boss rooms
	 * always sit at the same place, so their layers are kept in world coordinates. Null outside one.
	 */
	static String bossRoom(int x, int y, int z) {
		int floor = bossFloor();
		if (floor <= 0) {
			return inHub() ? HUB : null;
		}
		return bossPart(floor, floor == 7 ? f7Part(x, y, z) : null);
	}

	/** Every part of the boss room you're in (all drawn; each is its own area), or none. */
	static List<String> bossRooms() {
		int floor = bossFloor();
		List<String> out = new ArrayList<>();
		if (floor == 7) {
			for (String part : F7_PARTS) {
				out.add(bossPart(7, part));
			}
		} else if (floor > 0) {
			out.add(bossPart(floor, null));
		} else if (inHub()) {
			out.add(HUB);
		}
		return out;
	}

	/** The F7 part a boss room stands for, or null. */
	private static String partOf(String room) {
		return room.startsWith("@boss:f7:") ? room.substring("@boss:f7:".length()) : null;
	}

	/** {@code /stray debug dev roof boss <floor>}. */
	public static String debugBoss(int floor) {
		debugBoss = Math.clamp(floor, 0, 7);
		if (debugBoss > 0) {
			turnOn();
			return "acting as if you're in the F" + debugBoss + " / M" + debugBoss + " boss room (layers saved as @boss:f" + debugBoss
				+ (debugBoss == 7 ? ":<phase or section>" : "") + ", in world coordinates). /stray debug dev roof boss 0 to stop.";
		}
		return "boss room override off.";
	}

	// ------------------------------------------------------------------ sky painter API

	/** The boss room part where you (or freecam) are, or null. */
	static String roomAt(Minecraft client) {
		if (client.player == null) {
			return null;
		}
		BlockPos at = Freecam.active()
			? BlockPos.containing(Freecam.position(1.0f)) : client.player.blockPosition();
		return bossRoom(at.getX(), at.getY(), at.getZ());
	}

	/** Boss room fill limits: blocks from where you aim, and cells. */
	private static final int BOSS_RANGE = 100;
	private static final int BOSS_MAX = 40_000;

	/**
	 * The cells a layer at height {@code y} gets when aimed at (x, z): spreading through the air
	 * under that height until it meets full blocks; on F7 inside the aimed phase or section.
	 */
	static Set<Long> fill(ClientLevel level, String room, int startX, int startZ, int y) {
		String part = partOf(room);
		Set<Long> cells = new LinkedHashSet<>();
		BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
		if (wall(level, at, startX, y, startZ, part)) {
			return cells;
		}
		boolean atCeiling = !level.getBlockState(at.set(startX, y, startZ)).isAir();
		cells.add(key(startX, startZ));
		expand(level, cells, new LinkedHashSet<>(cells), startX - BOSS_RANGE, startZ - BOSS_RANGE, startX + BOSS_RANGE, startZ + BOSS_RANGE, y, part, atCeiling, false);
		return cells;
	}

	/**
	 * Grows {@code cells} within the given bounds, column by column, as far as the air under height
	 * {@code y} goes; {@code added} collects the new ones. {@code atCeiling}: only under a block or
	 * barrier right at that height, so the layer doesn't spread through open air or under a ceiling
	 * at another height, where its sky would cover that ceiling's own layer. {@code loadedOnly}: not
	 * into chunks that aren't loaded yet (they'd read as air).
	 */
	private static void expand(ClientLevel level, Set<Long> cells, Set<Long> added, int minX, int minZ, int maxX, int maxZ,
		int y, String part, boolean atCeiling, boolean loadedOnly) {
		BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
		ArrayDeque<Long> queue = new ArrayDeque<>(cells);
		int[][] steps = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
		while (!queue.isEmpty() && cells.size() < BOSS_MAX) {
			long cell = queue.poll();
			for (int[] step : steps) {
				int x = x(cell) + step[0];
				int z = z(cell) + step[1];
				long k = key(x, z);
				if (x < minX || x > maxX || z < minZ || z > maxZ || cells.contains(k)
					|| loadedOnly && !level.hasChunk(x >> 4, z >> 4) || part != null && !part.equals(f7Part(x, y - 1, z))
					|| atCeiling && level.getBlockState(at.set(x, y, z)).isAir() || wall(level, at, x, y, z, part)) {
					continue;
				}
				cells.add(k);
				added.add(k);
				queue.add(k);
			}
		}
		// One more block all round what was added, so thin pillars where the spread stopped are closed
		// over instead of leaving holes their tops show through.
		for (long cell : added) {
			for (int dx = -1; dx <= 1; dx++) {
				for (int dz = -1; dz <= 1; dz++) {
					cells.add(key(x(cell) + dx, z(cell) + dz));
				}
			}
		}
	}

	/** {@code /stray debug dev roof regrow}: the layer growing on or off, to compare. */
	private static volatile boolean regrowOn = false;

	public static String toggleRegrow() {
		regrowOn = !regrowOn;
		version++;
		return regrowOn ? "layer growing on (rebuilding)." : "layer growing off: layers exactly as placed (rebuilding).";
	}

	/** How far past a saved layer's edges {@link #regrow} may reach. */
	private static final int REGROW = 24;

	/**
	 * A boss layer as the fill would place it now: from its saved cells, out through every
	 * column the current rule lets through (barriers, thick bridges, ledges) that has a ceiling
	 * (a block or barrier) right at the layer's height, within the same part
	 * and at most {@code REGROW} blocks past the saved layer's edges (so it can't leak out of an
	 * opening into the void round the boss). Layers placed under older rules get their gaps
	 * filled without placing them again; the saved cells stay as they are.
	 */
	private static Set<Long> regrow(ClientLevel level, Set<Long> saved, int y, String part) {
		if (saved.isEmpty()) {
			return saved;
		}
		int minX = Integer.MAX_VALUE;
		int minZ = Integer.MAX_VALUE;
		int maxX = Integer.MIN_VALUE;
		int maxZ = Integer.MIN_VALUE;
		for (long cell : saved) {
			minX = Math.min(minX, x(cell));
			minZ = Math.min(minZ, z(cell));
			maxX = Math.max(maxX, x(cell));
			maxZ = Math.max(maxZ, z(cell));
		}
		Set<Long> cells = new LinkedHashSet<>(saved);
		expand(level, cells, new LinkedHashSet<>(), minX - REGROW, minZ - REGROW, maxX + REGROW, maxZ + REGROW, y, part, true, true);
		return cells;
	}

	private static <T> List<T> listOf(Map<String, List<T>> map, String name) {
		return map.computeIfAbsent(name, k -> new ArrayList<>());
	}

	/** Adds a layer to the room; returns it, for undo. */
	static Sheet add(String room, int y, Set<Long> cells) {
		load();
		Sheet sheet = new Sheet(y, cells);
		listOf(SAVED, room).add(sheet);
		SEEN.add(room);
		changed();
		return sheet;
	}

	/** Puts back layers taken away (undo). */
	static void restore(String room, List<Sheet> sheets) {
		load();
		listOf(SAVED, room).addAll(sheets);
		changed();
	}

	/** Takes a layer away (undo of an add). */
	static void remove(String room, Sheet sheet) {
		load();
		List<Sheet> sheets = SAVED.get(room);
		// An emptied part stays (empty) in the local file, so the shipped layers don't come back in its place.
		if (sheets != null) {
			sheets.remove(sheet);
		}
		changed();
	}

	/** A saved layer and the place (part) it belongs to. */
	record Owned(String room, Sheet sheet) {
	}

	/**
	 * The layer over world column (x, z) nearest height {@code y}, in any place being shown (so
	 * a layer of the neighbouring part can be removed too, not just the part aimed into).
	 */
	static Owned layerAt(int x, int z, int y) {
		load();
		Owned best = null;
		int bestGap = Integer.MAX_VALUE;
		long k = key(x, z);
		for (String room : SEEN) {
			int lift = lift(room);
			for (Sheet sheet : SAVED.getOrDefault(room, List.of())) {
				int gap = Math.abs(sheet.y + lift - y);
				if (gap < bestGap && sheet.cells.contains(k)) {
					bestGap = gap;
					best = new Owned(room, sheet);
				}
			}
		}
		return best;
	}

	// ------------------------------------------------------------------ carving

	/** The room's carved boxes, {x0, y0, z0, x1, y1, z1} inclusive. */
	static List<int[]> carves(String room) {
		load();
		return List.copyOf(CARVES.getOrDefault(room, List.of()));
	}

	/** The box between two blocks, {x0, y0, z0, x1, y1, z1}. */
	static int[] box(BlockPos a, BlockPos b) {
		return new int[] {Math.min(a.getX(), b.getX()), Math.min(a.getY(), b.getY()), Math.min(a.getZ(), b.getZ()),
			Math.max(a.getX(), b.getX()), Math.max(a.getY(), b.getY()), Math.max(a.getZ(), b.getZ())};
	}

	private static boolean carved(List<int[]> boxes, int x, int y, int z) {
		for (int[] b : boxes) {
			if (x >= b[0] && x <= b[3] && y >= b[1] && y <= b[4] && z >= b[2] && z <= b[5]) {
				return true;
			}
		}
		return false;
	}

	/** Carves out the box between two blocks; returns it, for undo. */
	static int[] addCarve(String room, BlockPos a, BlockPos b) {
		load();
		int[] box = box(a, b);
		listOf(CARVES, room).add(box);
		SEEN.add(room);
		changed();
		return box;
	}

	/** Takes a carved box away (or undoes one). */
	static void removeCarve(String room, int[] local) {
		load();
		List<int[]> list = CARVES.get(room);
		if (list != null && list.remove(local) && list.isEmpty()) {
			CARVES.remove(room);
		}
		changed();
	}

	/** Puts a removed carved box back (undo). */
	static void restoreCarve(String room, int[] local) {
		load();
		listOf(CARVES, room).add(local);
		changed();
	}

	/** The room's carved box holding a block, the smallest one, or null. */
	static int[] carveAt(String room, BlockPos pos) {
		load();
		int[] best = null;
		long bestSize = Long.MAX_VALUE;
		for (int[] w : CARVES.getOrDefault(room, List.of())) {
			if (carved(List.of(w), pos.getX(), pos.getY(), pos.getZ())) {
				long size = (long) (w[3] - w[0] + 1) * (w[4] - w[1] + 1) * (w[5] - w[2] + 1);
				if (size < bestSize) {
					bestSize = size;
					best = w;
				}
			}
		}
		return best;
	}

	static long key(int x, int z) {
		return ((long) x << 32) | (z & 0xFFFFFFFFL);
	}

	static int x(long key) {
		return (int) (key >> 32);
	}

	static int z(long key) {
		return (int) key;
	}

	/** {@code /stray debug dev roof clear}: the boss part you're in (or freecam is in) loses all its sky. */
	public static String clear(Minecraft client) {
		String room = roomAt(client);
		if (room == null) {
			return "not in the boss room or Dungeon Hub (/stray debug dev roof boss 7 or hub to act as if).";
		}
		load();
		// Kept as an empty part, so the shipped layers don't come back in its place.
		List<Sheet> removed = SAVED.put(room, new ArrayList<>());
		CARVES.remove(room);
		changed();
		return "cleared " + room + " (" + (removed == null ? 0 : removed.size()) + " layers).";
	}

	/** {@code /stray debug dev roof}: the room detection and what's saved for it. */
	public static String describe(Minecraft client) {
		if (client.player == null) {
			return "not in a world";
		}
		load();
		String room = roomAt(client);
		String where = "in dungeon " + SkyblockLocation.inDungeon + ", boss " + SkyblockLocation.inBoss + (debugBoss > 0 ? " (override F" + debugBoss + ")" : "")
			+ ", dev mode " + DevMode.on() + ", Space roof " + (StrayConfig.get().spaceRoof ? "on" : "off");
		if (room == null) {
			return "not in the boss room or Dungeon Hub (" + where + "). Space roof only shows there; /stray debug dev roof boss 7 or hub acts as if.";
		}
		int quads = 0;
		for (Baked baked : BAKED.values()) {
			for (int kind = SKY; kind <= SHEET; kind++) {
				for (Tile tile : baked.tiles[kind]) {
					quads += tile.count;
				}
			}
		}
		return room + ": " + SAVED.getOrDefault(room, List.of()).size() + " sky layers, " + CARVES.getOrDefault(room, List.of()).size() + " carved boxes ("
			+ where + "). Built: " + BAKED.size() + " parts, " + quads + " sky quads" + (mainThreadBake ? " (main thread)" : "")
			+ (bakeError != null ? ", last bake error: " + bakeError : "") + ". Drawing: " + SpaceRoofGpu.status() + ". File: config/stray/space-roofs.json";
	}

	static void changed() {
		version++;
		save();
	}

	// ------------------------------------------------------------------ baking and drawing

	/**
	 * The room's layers in the world: a fully opaque quad per cell, and on every block in the
	 * {@code fade} blocks under a layer (walls, pillars, hanging pieces, stairs), sky on each
	 * visible face (never the top), following the block's real shape. How much sky goes by
	 * height alone: all of it at the layer, none {@code fade} blocks lower, so neighbouring
	 * blocks always join up. Blocks just outside a layer (walls around a boss room) get it on
	 * the faces turned to the layer.
	 */
	private static Baked bake(ClientLevel level, GhostBlocks.View edits, String room, List<Sheet> sheets, List<int[]> carved, Look look) {
		if (sheets.isEmpty()) {
			return Baked.nothing(room, look);
		}
		float fade = look.fade;
		int glowFlags = look.glowFlags;
		TreeSet<Integer> tops = new TreeSet<>();
		Map<Long, List<float[]>> tiles = new HashMap<>();
		// The flat layers themselves (drawn with their own no-discard shader).
		Map<Long, List<float[]>> sheetTiles = new HashMap<>();
		Map<Long, int[]> allPlan = new HashMap<>();
		Map<FaceKey, List<double[]>> faces = new HashMap<>();
		// The block effects (light, seams, cracks): every visible face down to GLOW_DEPTH past the fade.
		Map<Long, List<float[]>> glowTiles = new HashMap<>();
		Map<FaceKey, List<double[]>> glowFaces = new HashMap<>();
		// The floor effects: the floor under the layer.
		Map<Long, List<float[]>> floorTiles = new HashMap<>();
		double minX = Double.MAX_VALUE;
		double minZ = Double.MAX_VALUE;
		double maxX = -Double.MAX_VALUE;
		double maxZ = -Double.MAX_VALUE;
		BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
		BlockPos.MutableBlockPos near = new BlockPos.MutableBlockPos();
		int depth = (int) Math.ceil(fade);
		// Only as deep as the effects that are on reach: light the fade plus 8, seams the fade plus
		// 5, cracks the fade plus 3.
		int glowDepth = Math.max((glowFlags & 1) != 0 ? depth + GLOW_DEPTH : 0, Math.max((glowFlags & 2) != 0 ? depth + 5 : 0, (glowFlags & 4) != 0 ? depth + 3 : 0));
		int lowest = Math.max(depth, glowDepth);
		// How many blocks past a layer's edge the sky still reaches, thinning out sideways.
		int reach = Math.clamp(depth, 2, 5);
		Map<Integer, Map<Long, Integer>> rings = new HashMap<>();
		for (Sheet sheet : sheets) {
			// Moved by its height slider (whole blocks), shape unchanged.
			int top = sheet.y + look.lift;
			tops.add(top);
			float y = top - INSET;
			Set<Long> cells = regrowOn ? regrow(level, sheet.cells, top, partOf(room)) : sheet.cells;
			if (edits != null) {
				cells = new LinkedHashSet<>(cells);
				openedByEdits(level, edits, cells, top, partOf(room));
			}
			Set<Long> plan = new HashSet<>();
			for (long k : cells) {
				if (carved(carved, x(k), top, z(k)) || carved(carved, x(k), top - 1, z(k))) {
					continue;
				}
				plan.add(k);
				allPlan.merge(k, new int[] {top}, ArrayUtils::addAll);
			}
			// The layer itself, as few big rectangles as it takes (cells merged, split per chunk).
			for (int[] r : rects(plan)) {
				float x0 = r[0] - GROW;
				float z0 = r[1] - GROW;
				float x1 = r[2] + 1 + GROW;
				float z1 = r[3] + 1 + GROW;
				addTile(sheetTiles, new float[] {x0, y, z0, 1f, x1, y, z0, 1f, x1, y, z1, 1f, x0, y, z1, 1f});
				minX = Math.min(minX, r[0]);
				minZ = Math.min(minZ, r[1]);
				maxX = Math.max(maxX, r[2] + 1);
				maxZ = Math.max(maxZ, r[3] + 1);
			}
			if (look.floorFlags != 0) {
				bakeFloor(level, edits, plan, top, carved, floorTiles);
			}
			if (lowest <= 0) {
				continue;
			}
			// The layer's columns (0) and the rings around it (1..reach), by distance from it.
			Map<Long, Integer> ring = rings.computeIfAbsent(top, t -> new HashMap<>());
			ArrayDeque<Long> queue = new ArrayDeque<>();
			for (long cell : plan) {
				ring.put(cell, 0);
				queue.add(cell);
			}
			while (!queue.isEmpty()) {
				long cell = queue.poll();
				int d = ring.get(cell);
				if (d >= reach) {
					continue;
				}
				for (int dx = -1; dx <= 1; dx++) {
					for (int dz = -1; dz <= 1; dz++) {
						long n = key(x(cell) + dx, z(cell) + dz);
						Integer old = ring.get(n);
						if (old == null || old > d + 1) {
							ring.put(n, d + 1);
							queue.add(n);
						}
					}
				}
			}
			for (Map.Entry<Long, Integer> entry : ring.entrySet()) {
				long column = entry.getKey();
				int dist = entry.getValue();
				int cx = x(column);
				int cz = z(column);
				boolean inside = dist == 0;
				for (int k = 1; k <= lowest; k++) {
					int yy = top - k;
					BlockState state = look(level, edits, at.set(cx, yy, cz));
					if (empty(state) || carved(carved, cx, yy, cz)) {
						continue;
					}
					List<AABB> boxes = shapeOf(level, state, at);
					boolean glowHere = k <= glowDepth;
					for (int f = 0; f < FACES.length; f++) {
						boolean sky = k <= depth && f < 5;
						if (!sky && !glowHere) {
							continue;
						}
						int[] face = FACES[f];
						// Outside the layer: undersides (and tops), and sides turned towards it (a wall's room side).
						if (!inside && f > 0 && f < 5) {
							Integer toward = ring.get(key(cx + face[0], cz + face[2]));
							if (toward == null || toward >= dist) {
								continue;
							}
						}
						boolean open = open(level, edits, near.set(cx + face[0], yy + face[1], cz + face[2]), SIDES[f].getOpposite());
						for (AABB box : boxes) {
							// A face on the block's own edge shows only if the neighbour there is open;
							// one inside the block's space (a stair's step) always can.
							boolean onEdge = face[0] > 0 ? box.maxX >= 1 : face[0] < 0 ? box.minX <= 0
								: face[2] > 0 ? box.maxZ >= 1 : face[2] < 0 ? box.minZ <= 0 : face[1] > 0 ? box.maxY >= 1 : box.minY <= 0;
							if (onEdge && !open) {
								continue;
							}
							long group = inside ? Long.MIN_VALUE : column;
							if (sky) {
								addFace(faces, f, cx, yy, cz, box, top, group, INSET);
							}
							if (glowHere) {
								addFace(glowFaces, f, cx, yy, cz, box, top, group, GLOW_INSET);
							}
						}
					}
				}
			}
		}
		// Faces in one plane at the same heights, side by side (a wall's blocks), become one strip.
		merge(faces, false, (key, a0, a1) -> addTile(tiles, faceQuad(key, a0, a1, fade, rings.get(key.top), reach)));
		int fadeBlocks = Math.round(fade);
		merge(glowFaces, false, (key, a0, a1) -> addTile(glowTiles, glowQuad(key, a0, a1, fadeBlocks, rings.get(key.top), reach)));
		Tile[][] packed = {pack(tiles, QUAD), pack(sheetTiles, QUAD), pack(glowTiles, GLOW_QUAD), pack(floorTiles, GLOW_QUAD)};
		// The sky and the flat layer are uploaded together.
		long sky = hash(packed[SKY]) * 31 + hash(packed[SHEET]);
		return new Baked(room, look, packed, allPlan, minX, minZ, maxX, maxZ,
			minX > maxX ? -1 : chunksLoaded(level, minX, minZ, maxX, maxZ), tops.stream().mapToInt(Integer::intValue).toArray(),
			lowY(packed, tops.first()), tops.last() + 3, new long[] {sky, sky, hash(packed[GLOW]), hash(packed[FLOOR])});
	}

	/** Whether the neighbour leaves some of the face towards it showing (walls, fences and stairs from the side leave most of it). */
	private static boolean open(ClientLevel level, GhostBlocks.View edits, BlockPos neighbour, Direction side) {
		BlockState state = look(level, edits, neighbour);
		return empty(state) || !state.isFaceSturdy(level, neighbour, side);
	}

	/**
	 * The lowest block a build reads: under the geometry (the floor scan goes 4 blocks into the
	 * ground) and under each layer (the wall rule looks WALL_DEPTH blocks down).
	 */
	private static int lowY(Tile[][] kinds, int lowestTop) {
		double low = lowestTop - WALL_DEPTH - 2;
		for (Tile[] tiles : kinds) {
			for (Tile tile : tiles) {
				low = Math.min(low, tile.box.minY - 6);
			}
		}
		return (int) Math.floor(low);
	}

	/** A tile set's geometry, to tell a rebuild that came out the same (nothing to upload). */
	private static long hash(Tile[] tiles) {
		long h = tiles.length;
		for (Tile tile : tiles) {
			h = h * 1_000_003L + tile.count;
			for (float f : tile.quads) {
				h = h * 31 + Float.floatToIntBits(f);
			}
		}
		return h;
	}

	private interface Strip {
		void add(FaceKey key, double a0, double a1);
	}

	/**
	 * Joins the faces of each plane into as few rectangles as it can: first side by side
	 * (along a), then the strips with the same span stacked (along b). Exact: everything a quad
	 * carries changes in a straight line along both, except the sideways fade on undersides
	 * outside the layer, which isn't stacked.
	 */
	private static void merge(Map<FaceKey, List<double[]>> faces, boolean alwaysStack, Strip strip) {
		Map<FaceKey, List<double[]>> planes = new HashMap<>();
		for (Map.Entry<FaceKey, List<double[]>> entry : faces.entrySet()) {
			FaceKey key = entry.getKey();
			List<double[]> rows = planes.computeIfAbsent(key.across(0, 0), k -> new ArrayList<>());
			List<double[]> spans = entry.getValue();
			spans.sort((a, b) -> Double.compare(a[0], b[0]));
			double[] run = null;
			for (double[] span : spans) {
				if (run != null && span[0] <= run[1] + 1e-6) {
					run[1] = Math.max(run[1], span[1]);
				} else {
					run = new double[] {span[0], span[1], key.b0, key.b1};
					rows.add(run);
				}
			}
		}
		for (Map.Entry<FaceKey, List<double[]>> entry : planes.entrySet()) {
			FaceKey p = entry.getKey();
			List<double[]> rows = entry.getValue();
			boolean stack = alwaysStack || p.column == Long.MIN_VALUE || p.face >= 1 && p.face <= 4;
			if (stack) {
				rows.sort((a, b) -> a[0] != b[0] ? Double.compare(a[0], b[0]) : a[1] != b[1] ? Double.compare(a[1], b[1]) : Double.compare(a[2], b[2]));
			}
			double[] cur = rows.get(0);
			for (int i = 1; i < rows.size(); i++) {
				double[] r = rows.get(i);
				if (stack && Math.abs(r[0] - cur[0]) < 1e-6 && Math.abs(r[1] - cur[1]) < 1e-6 && r[2] <= cur[3] + 1e-6) {
					cur[3] = Math.max(cur[3], r[3]);
					continue;
				}
				strip.add(p.across(cur[2], cur[3]), cur[0], cur[1]);
				cur = r;
			}
			strip.add(p.across(cur[2], cur[3]), cur[0], cur[1]);
		}
	}

	/** Tiles packed into arrays with their bounds; {@code quad} floats per quad, x, y, z first in each vertex. */
	private static Tile[] pack(Map<Long, List<float[]>> tiles, int quadFloats) {
		int stride = quadFloats / 4;
		List<Tile> out = new ArrayList<>();
		for (List<float[]> quads : tiles.values()) {
			float[] packed = new float[quads.size() * quadFloats];
			double bx0 = Double.MAX_VALUE;
			double by0 = Double.MAX_VALUE;
			double bz0 = Double.MAX_VALUE;
			double bx1 = -Double.MAX_VALUE;
			double by1 = -Double.MAX_VALUE;
			double bz1 = -Double.MAX_VALUE;
			for (int i = 0; i < quads.size(); i++) {
				float[] q = quads.get(i);
				System.arraycopy(q, 0, packed, i * quadFloats, quadFloats);
				for (int o = 0; o < quadFloats; o += stride) {
					bx0 = Math.min(bx0, q[o]);
					by0 = Math.min(by0, q[o + 1]);
					bz0 = Math.min(bz0, q[o + 2]);
					bx1 = Math.max(bx1, q[o]);
					by1 = Math.max(by1, q[o + 1]);
					bz1 = Math.max(bz1, q[o + 2]);
				}
			}
			out.add(new Tile(packed, quads.size(), new AABB(bx0, by0 - 0.01, bz0, bx1, by1 + 0.01, bz1)));
		}
		return out.toArray(new Tile[0]);
	}

	/** Blocks scanned down from a layer for the floor. */
	private static final int FLOOR_SCAN = 80;
	/** Top faces up to this high over the floor count as floor (slabs, stairs, carpets). */
	private static final double FLOOR_TOPS = 0.6;

	/**
	 * The room under a layer, for the starlit floor: from the top down, under the ceiling's
	 * blocks and the air below them, the top of every solid block with open space above it (the
	 * floor, but also a beam or platform between the roof and the floor, with the floor under it
	 * found too), down to solid ground 4 thick. Follows the blocks' real shapes; each corner
	 * carries its height over the floor (v).
	 */
	private static void bakeFloor(ClientLevel level, GhostBlocks.View edits, Set<Long> plan, int top, List<int[]> carved, Map<Long, List<float[]>> tiles) {
		BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
		BlockPos.MutableBlockPos near = new BlockPos.MutableBlockPos();
		Map<FaceKey, List<double[]>> faces = new HashMap<>();
		for (long cell : plan) {
			int cx = x(cell);
			int cz = z(cell);
			boolean air = false;
			int run = 0;
			for (int yy = top - 1; yy >= top - FLOOR_SCAN && run < 4; yy--) {
				BlockState state = look(level, edits, at.set(cx, yy, cz));
				VoxelShape shape = state.getCollisionShape(level, at);
				boolean solid = !shape.isEmpty() && !empty(state);
				if (!air) {
					air = !solid;
					continue;
				}
				// Tops that reflect nothing (carpet, wool, dirt) would only cost pixels for nothing.
				if (solid && run == 0 && !carved(carved, cx, yy, cz) && reflectivity(state) != 0) {
					double surface = yy + shape.max(Direction.Axis.Y);
					boolean open = open(level, edits, near.set(cx, yy + 1, cz), Direction.DOWN);
					for (AABB box : state.getShape(level, at).toAabbs()) {
						if ((box.maxY < 1 || open) && yy + box.maxY - surface <= FLOOR_TOPS) {
							// Tops keep their block's reflectivity (and only merge with the same).
							addFace(faces, 5, cx, yy, cz, box, (int) Math.round(surface * 1000.0), reflectivity(state), GLOW_INSET);
						}
					}
				}
				run = solid ? run + 1 : 0;
			}
		}
		// Floor faces: the column field is a reflectivity, never a place, so they always stack.
		merge(faces, true, (key, a0, a1) -> {
			float[] quad = quad(corners(key, a0, a1), GLOW_QUAD);
			for (int o = 0; o < GLOW_QUAD; o += 5) {
				// 1 plus how reflective the block is (0..1).
				quad[o + 3] = 1f + key.column / 100f * 0.998f;
				quad[o + 4] = (float) (key.plane - key.top / 1000.0);
			}
			addTile(tiles, quad);
		});
	}

	private static final Map<Block, Integer> REFLECT = new HashMap<>();
	private static final Set<String> METAL_BLOCKS = Set.of("iron_block", "gold_block", "diamond_block", "emerald_block", "netherite_block", "lapis_block");

	/**
	 * How much a block's top reflects the sky, in percent, by what it's made of: polished and
	 * smooth stone, quartz, obsidian, ice, glazed and metal blocks a lot; bricks, tiles, raw stone
	 * and concrete some; cobble, mossy, cracked, wood and terracotta a little; cloth, earth,
	 * plants and snow not at all.
	 */
	private static int reflectivity(BlockState state) {
		return REFLECT.computeIfAbsent(state.getBlock(), block -> {
			String n = BuiltInRegistries.BLOCK.getKey(block).getPath();
			return has(n, "carpet", "wool", "concrete_powder", "dirt", "grass", "mycelium", "podzol", "farmland", "mud", "soul_s", "sand", "gravel",
				"leaves", "hay", "snow", "sponge", "slime", "honey", "coral", "clay", "moss_block", "moss_carpet", "_bed", "banner", "vine", "web")
				&& !has(n, "sandstone") ? 0
				: has(n, "mossy", "cracked", "cobble", "bedrock", "netherrack", "tuff", "rooted") ? 15
				: has(n, "polished", "smooth", "quartz", "glazed", "obsidian", "ice", "prismarine", "purpur", "amethyst", "calcite", "copper")
				|| METAL_BLOCKS.contains(n) ? 85
				: has(n, "concrete") ? 45
				: has(n, "brick", "tile", "stone", "deepslate", "blackstone", "basalt", "andesite", "diorite", "granite", "chiseled", "end_stone") ? 38
				: has(n, "plank", "log", "wood", "stem", "hyphae", "bamboo") ? 20
				: has(n, "terracotta") ? 18
				: 25;
		});
	}

	private static boolean has(String name, String... parts) {
		for (String part : parts) {
			if (name.contains(part)) {
				return true;
			}
		}
		return false;
	}

	/** Chunk-sized tiles, by where a quad starts. */
	private static void addTile(Map<Long, List<float[]>> tiles, float[] quad) {
		long k = key(Math.floorDiv((int) Math.floor(quad[0]), 16), Math.floorDiv((int) Math.floor(quad[2]), 16));
		tiles.computeIfAbsent(k, t -> new ArrayList<>()).add(quad);
	}

	/**
	 * The plan as rectangles {x0, z0, x1, z1} (inclusive): runs along x, stacked along z while
	 * they line up, never across a chunk border (so tiles stay small).
	 */
	private static List<int[]> rects(Set<Long> plan) {
		TreeMap<Integer, TreeSet<Integer>> rows = new TreeMap<>();
		for (long cell : plan) {
			rows.computeIfAbsent(z(cell), z -> new TreeSet<>()).add(x(cell));
		}
		List<int[]> out = new ArrayList<>();
		Map<Long, int[]> open = new HashMap<>();
		for (Map.Entry<Integer, TreeSet<Integer>> row : rows.entrySet()) {
			int z = row.getKey();
			List<int[]> runs = new ArrayList<>();
			int[] last = null;
			for (int x : row.getValue()) {
				if (last != null && x == last[1] + 1 && Math.floorDiv(x, 16) == Math.floorDiv(last[0], 16)) {
					last[1] = x;
				} else {
					last = new int[] {x, x};
					runs.add(last);
				}
			}
			Map<Long, int[]> next = new HashMap<>();
			for (int[] run : runs) {
				long k = key(run[0], run[1]);
				int[] rect = open.remove(k);
				if (rect != null && rect[3] == z - 1 && Math.floorDiv(rect[1], 16) == Math.floorDiv(z, 16)) {
					rect[3] = z;
					next.put(k, rect);
				} else {
					if (rect != null) {
						out.add(rect);
					}
					next.put(k, new int[] {run[0], z, run[1], z});
				}
			}
			out.addAll(open.values());
			open = next;
		}
		out.addAll(open.values());
		return out;
	}

	/**
	 * A face's plane: which way it faces, where the plane is, its extent across (b: height for
	 * the sides, z for the underside), the chunk it's in along its length, and the layer above.
	 * Faces with the same key side by side are merged along their length (a).
	 */
	private record FaceKey(int face, double plane, double b0, double b1, int chunk, int top, long column) {
		FaceKey across(double from, double to) {
			return new FaceKey(face, plane, from, to, chunk, top, column);
		}
	}

	/** How close a point is to the layer sideways: 1 on it and at its edge, fading to 0 past {@code reach} columns. */
	private static double near(Map<Long, Integer> ring, int reach, double px, double pz) {
		double x = px - 0.5;
		double z = pz - 0.5;
		// Bilinear over column centres.
		int x0 = (int) Math.floor(x);
		int z0 = (int) Math.floor(z);
		double fx = x - x0;
		double fz = z - z0;
		double h = column(ring, x0, z0, reach) * (1 - fx) * (1 - fz) + column(ring, x0 + 1, z0, reach) * fx * (1 - fz)
			+ column(ring, x0, z0 + 1, reach) * (1 - fx) * fz + column(ring, x0 + 1, z0 + 1, reach) * fx * fz;
		// Plan columns count fully up to their own edges.
		h = Math.max(h, edgeOfPlan(ring, px, pz) ? 1.0 : 0.0);
		return h * h * (3 - 2 * h);
	}

	private static double column(Map<Long, Integer> ring, int x, int z, int reach) {
		Integer d = ring.get(key(x, z));
		return d == null ? 0.0 : 1.0 - d / (reach + 1.0);
	}

	/** A point on the border of (or in) a plan column. */
	private static boolean edgeOfPlan(Map<Long, Integer> ring, double x, double z) {
		int bx = (int) Math.floor(x);
		int bz = (int) Math.floor(z);
		for (int dx = -1; dx <= 0; dx++) {
			for (int dz = -1; dz <= 0; dz++) {
				int cx = bx + dx;
				int cz = bz + dz;
				if (x >= cx - 0.02 && x <= cx + 1.02 && z >= cz - 0.02 && z <= cz + 1.02) {
					Integer d = ring.get(key(cx, cz));
					if (d != null && d == 0) {
						return true;
					}
				}
			}
		}
		return false;
	}

	private static void addFace(Map<FaceKey, List<double[]>> faces, int f, int x, int y, int z, AABB box, int top, long column, float inset) {
		boolean flat = f == 0 || f == 5;
		boolean alongZ = f == 1 || f == 2;
		double plane = switch (f) {
			case 0 -> y + box.minY - inset;
			case 1 -> x + box.maxX + inset;
			case 2 -> x + box.minX - inset;
			case 3 -> z + box.maxZ + inset;
			case 4 -> z + box.minZ - inset;
			default -> y + box.maxY + inset;
		};
		double a0 = alongZ ? z + box.minZ : x + box.minX;
		double a1 = alongZ ? z + box.maxZ : x + box.maxX;
		double b0 = flat ? z + box.minZ : y + box.minY;
		double b1 = flat ? z + box.maxZ : y + box.maxY;
		int along = alongZ ? z : x;
		faces.computeIfAbsent(new FaceKey(f, plane, b0, b1, Math.floorDiv(along, 16), top, column), k -> new ArrayList<>()).add(new double[] {a0, a1});
	}

	/** Down and the four sides (never up: inside the ceiling). */
	private static final int[][] FACES = {{0, -1, 0}, {1, 0, 0}, {-1, 0, 0}, {0, 0, 1}, {0, 0, -1}, {0, 1, 0}};
	private static final Direction[] SIDES = {Direction.DOWN, Direction.EAST, Direction.WEST, Direction.SOUTH, Direction.NORTH, Direction.UP};

	/**
	 * A merged face strip; each corner gets the sky amount for its height, thinned out past the
	 * layer's edge (so there's no hard line anywhere).
	 */
	private static float[] faceQuad(FaceKey key, double a0, double a1, float fade, Map<Long, Integer> ring, int reach) {
		double[][] corners = corners(key, a0, a1);
		float[] quad = quad(corners, QUAD);
		for (int i = 0; i < 4; i++) {
			int o = i * 4;
			quad[o + 3] = (float) Math.clamp(1.0 - (key.top - corners[i][1]) / fade, 0.0, 1.0) * (float) near(ring, reach, quad[o], quad[o + 2]);
		}
		return quad;
	}

	/**
	 * A block-effect strip: per corner its depth under the layer, and the fade (whole blocks)
	 * plus how close it is to the layer sideways (the fraction, under 1).
	 */
	private static float[] glowQuad(FaceKey key, double a0, double a1, int fade, Map<Long, Integer> ring, int reach) {
		double[][] corners = corners(key, a0, a1);
		float[] quad = quad(corners, GLOW_QUAD);
		for (int i = 0; i < 4; i++) {
			quad[i * 5 + 3] = (float) (key.top - corners[i][1]);
			quad[i * 5 + 4] = fade + (float) Math.min(near(ring, reach, corners[i][0], corners[i][2]), 0.999);
		}
		return quad;
	}

	/** The corners' x, y, z at the start of each vertex, the rest still to fill in. */
	private static float[] quad(double[][] corners, int floats) {
		float[] quad = new float[floats];
		for (int i = 0; i < 4; i++) {
			for (int axis = 0; axis < 3; axis++) {
				quad[i * floats / 4 + axis] = (float) corners[i][axis];
			}
		}
		return quad;
	}

	/** A strip's corners, grown a little. */
	private static double[][] corners(FaceKey key, double from, double to) {
		double plane = key.plane;
		double a0 = from - GROW;
		double a1 = to + GROW;
		double b0 = key.b0 - GROW;
		double b1 = key.b1 + GROW;
		if (key.face == 0 || key.face == 5) {
			return new double[][] {{a0, plane, b0}, {a1, plane, b0}, {a1, plane, b1}, {a0, plane, b1}};
		}
		if (key.face <= 2) {
			return new double[][] {{plane, b1, a0}, {plane, b1, a1}, {plane, b0, a1}, {plane, b0, a0}};
		}
		return new double[][] {{a0, b1, plane}, {a1, b1, plane}, {a1, b0, plane}, {a0, b0, plane}};
	}

	/** The point is inside a boss part that has sky (its floor plan's bounds, under its layers). */
	static boolean underSky(Vec3 at) {
		if (!active()) {
			return false;
		}
		for (Baked baked : BAKED.values()) {
			if (baked.covers(at.x, at.z, 0)
				&& skyAbove((int) Math.floor(at.x), at.y, (int) Math.floor(at.z)) != Integer.MIN_VALUE) {
				return true;
			}
		}
		return false;
	}

	/** The lowest layer at or above height {@code y} over world column (x, z), or {@code Integer.MIN_VALUE}. */
	static int skyAbove(int x, double y, int z) {
		long k = key(x, z);
		int best = Integer.MIN_VALUE;
		for (Baked baked : BAKED.values()) {
			int[] ys = baked.plan.get(k);
			if (ys == null) {
				continue;
			}
			for (int top : ys) {
				if (top >= y && (best == Integer.MIN_VALUE || top < best)) {
					best = top;
				}
			}
		}
		return best;
	}

	/**
	 * A block's boxes as drawn for the effects: its outline shape (stairs, slabs, walls), but
	 * nothing for blocks you walk through (torches, flowers, signs, vines, rails), which would
	 * otherwise get a box drawn round them.
	 */
	private static List<AABB> shapeOf(ClientLevel level, BlockState state, BlockPos pos) {
		return state.getCollisionShape(level, pos).isEmpty() ? List.of() : state.getShape(level, pos).toAabbs();
	}

	/**
	 * Nothing to put sky on: air, invisible blocks, and see-through glass (blocks, panes, bars),
	 * which stays visible as glass instead of turning into a sky-coloured box.
	 */
	private static boolean empty(BlockState state) {
		// Invisible blocks (barriers, light blocks, structure voids; also block entities drawn
		// their own way, like skulls and chests) count as air: no sky drawn on them, and they
		// don't hide the faces of the blocks next to them.
		return state.isAir() || state.getRenderShape() == RenderShape.INVISIBLE
			|| state.getBlock() instanceof TransparentBlock
			|| state.getBlock() instanceof IronBarsBlock;
	}

	/** Invisible blocks (barriers, light blocks, structure voids): Space Roof acts as if they weren't there. */
	static boolean invisible(BlockState state) {
		Block block = state.getBlock();
		return block instanceof BarrierBlock || block instanceof LightBlock || block instanceof StructureVoidBlock;
	}

	/** Blocks under a layer that must all be solid for a column to count as wall. */
	private static final int WALL_DEPTH = 16;

	/**
	 * A column the boss fill stops at: solid all the way down for {@code WALL_DEPTH} blocks under
	 * the layer. A column solid only near the ceiling, with open space lower down (stairs, a ledge
	 * or a thick bridge running along the roof), is still part of the room and gets the sky. On F7
	 * the check ends at the bottom of the part, so open space in the phase below doesn't count.
	 */
	private static boolean wall(ClientLevel level, BlockPos.MutableBlockPos at, int x, int y, int z, String part) {
		return wall(level, null, at, x, y, z, part);
	}

	private static boolean wall(ClientLevel level, GhostBlocks.View edits, BlockPos.MutableBlockPos at, int x, int y, int z, String part) {
		for (int k = 1; k <= WALL_DEPTH; k++) {
			if (part != null && !part.equals(f7Part(x, y - k, z))) {
				return true;
			}
			if (!stops(level, edits, at.set(x, y - k, z))) {
				return false;
			}
		}
		return true;
	}

	/** The block as it is drawn: with the world editor's changes, when there are any. */
	private static BlockState look(ClientLevel level, GhostBlocks.View edits, BlockPos pos) {
		return edits == null ? level.getBlockState(pos) : edits.at(pos);
	}

	/**
	 * Layers stop at walls and thick pillars. Where the world editor took one away, the layer next to
	 * it closes over the gap: only columns that are solid in the real world and open as drawn are
	 * added, so it can't spread anywhere else.
	 */
	private static void openedByEdits(ClientLevel level, GhostBlocks.View edits, Set<Long> cells, int y, String part) {
		ArrayDeque<Long> queue = new ArrayDeque<>(cells);
		BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
		int[][] steps = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
		while (!queue.isEmpty() && cells.size() < BOSS_MAX) {
			long cell = queue.poll();
			for (int[] step : steps) {
				int x = x(cell) + step[0];
				int z = z(cell) + step[1];
				long k = key(x, z);
				if (cells.contains(k) || part != null && !part.equals(f7Part(x, y - 1, z))
					|| !wall(level, at, x, y, z, part) || wall(level, edits, at, x, y, z, part)) {
					continue;
				}
				cells.add(k);
				queue.add(k);
			}
		}
	}

	/** A full block the boss fill stops at (not an invisible one like a barrier). */
	private static boolean stops(ClientLevel level, GhostBlocks.View edits, BlockPos.MutableBlockPos at) {
		BlockState state = look(level, edits, at);
		return !empty(state) && state.isCollisionShapeFullBlock(level, at);
	}

	// ------------------------------------------------------------------ storage

	/**
	 * {"Room name": [{"y": 92, "cells": [[x, z], ...]}, {"carve": [x0, y0, z0, x1, y1, z1]}, ...]},
	 * in world coordinates.
	 */
	private static void load() {
		if (loaded) {
			return;
		}
		loaded = true;
		JsonObject rooms = IslandSaves.readIslands(FILE);
		for (String key : rooms.keySet()) {
			JsonElement element = rooms.get(key);
			if (!element.isJsonArray()) {
				continue;
			}
			List<Sheet> sheets = new ArrayList<>();
			List<int[]> carves = new ArrayList<>();
			readPart(element.getAsJsonArray(), sheets, carves);
			// Even an empty part: it was cleared on purpose and replaces the shipped one.
			SAVED.put(key, sheets);
			if (!carves.isEmpty()) {
				CARVES.put(key, carves);
			}
		}
		splitOldF7();
		loadBundled();
		version++;
	}

	/** One room's list of layers (their cells one by one, or as rectangles) and carved boxes. */
	private static void readPart(JsonArray entries, List<Sheet> sheets, List<int[]> carves) {
		for (JsonElement entry : entries) {
			// Older files held painted blocks ([x, y, z]); those are skipped.
			if (!(entry instanceof JsonObject object)) {
				continue;
			}
			if (object.has("carve")) {
				int[] c = ints(object.getAsJsonArray("carve"));
				if (c.length == 6) {
					carves.add(box(new BlockPos(c[0], c[1], c[2]), new BlockPos(c[3], c[4], c[5])));
				}
				continue;
			}
			Set<Long> cells = new LinkedHashSet<>();
			if (object.has("cells")) {
				for (JsonElement cell : object.getAsJsonArray("cells")) {
					if (cell instanceof JsonArray xz && xz.size() == 2) {
						cells.add(key(xz.get(0).getAsInt(), xz.get(1).getAsInt()));
					}
				}
			} else if (object.has("rects")) {
				for (JsonElement rect : object.getAsJsonArray("rects")) {
					int[] r = ints(rect.getAsJsonArray());
					for (int x = r[0]; x <= r[2]; x++) {
						for (int z = r[1]; z <= r[3]; z++) {
							cells.add(key(x, z));
						}
					}
				}
			}
			if (object.has("y") && !cells.isEmpty()) {
				sheets.add(new Sheet(object.get("y").getAsInt(), cells));
			}
		}
	}

	private static int[] ints(JsonArray json) {
		int[] out = new int[json.size()];
		for (int i = 0; i < out.length; i++) {
			out[i] = json.get(i).getAsInt();
		}
		return out;
	}

	private static JsonArray array(int... values) {
		JsonArray array = new JsonArray();
		for (int value : values) {
			array.add(value);
		}
		return array;
	}

	/**
	 * Layers placed before F7 was split into phases and sections ({@code @boss:f7}) go to the
	 * part each of their cells is in; old carved boxes go to every part (they only act where they are).
	 */
	private static void splitOldF7() {
		List<Sheet> old = SAVED.remove("@boss:f7");
		List<int[]> oldCarves = CARVES.remove("@boss:f7");
		if (old == null && oldCarves == null) {
			return;
		}
		if (old != null) {
			for (Sheet sheet : old) {
				Map<String, Set<Long>> byPart = new LinkedHashMap<>();
				for (long cell : sheet.cells) {
					byPart.computeIfAbsent(f7Part(x(cell), sheet.y - 1, z(cell)), part -> new LinkedHashSet<>()).add(cell);
				}
				byPart.forEach((part, cells) -> listOf(SAVED, "@boss:f7:" + part).add(new Sheet(sheet.y, cells)));
			}
		}
		if (oldCarves != null) {
			for (String part : F7_PARTS) {
				for (int[] box : oldCarves) {
					listOf(CARVES, "@boss:f7:" + part).add(box.clone());
				}
			}
		}
		save();
	}

	/**
	 * The layers that ship with Stray (every boss room, F7 per phase and P3 section, and the Dungeon Hub), stored as
	 * rectangles: {"@boss:f7:p1": [{"y": 246, "rects": [[x0, z0, x1, z1], ...]}, ...]}. A part in
	 * the local file (from the sky painter) replaces the shipped one, so they can still be edited.
	 */
	private static void loadBundled() {
		try (InputStream in = SpaceRoof.class.getResourceAsStream("/assets/stray/space_roof/layers.json")) {
			if (in == null) {
				return;
			}
			JsonObject rooms = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
			for (String name : rooms.keySet()) {
				if (SAVED.containsKey(name) || CARVES.containsKey(name)) {
					continue;
				}
				List<Sheet> sheets = new ArrayList<>();
				List<int[]> carves = new ArrayList<>();
				readPart(rooms.getAsJsonArray(name), sheets, carves);
				if (!sheets.isEmpty()) {
					SAVED.put(name, sheets);
				}
				if (!carves.isEmpty()) {
					CARVES.put(name, carves);
				}
			}
		} catch (Exception e) {
			Stray.LOGGER.warn("Space roof: the shipped layers couldn't be read", e);
		}
	}

	private static void save() {
		JsonObject rooms = new JsonObject();
		Set<String> names = new LinkedHashSet<>(SAVED.keySet());
		names.addAll(CARVES.keySet());
		for (String name : names) {
			JsonArray list = new JsonArray();
			for (Sheet sheet : SAVED.getOrDefault(name, List.of())) {
				JsonObject object = new JsonObject();
				object.addProperty("y", sheet.y);
				JsonArray cells = new JsonArray();
				for (long cell : sheet.cells) {
					cells.add(array(x(cell), z(cell)));
				}
				object.add("cells", cells);
				list.add(object);
			}
			for (int[] b : CARVES.getOrDefault(name, List.of())) {
				JsonObject object = new JsonObject();
				object.add("carve", array(b));
				list.add(object);
			}
			rooms.add(name, list);
		}
		IslandSaves.writeIslands(FILE, rooms);
	}

	// ------------------------------------------------------------------ pipeline

	/** Sky render types by variant: bit 1 shooting stars, 2 cached nebula, 4 the flat layer (no discard). */
	private static final Map<Integer, RenderType> SKY_TYPES = new HashMap<>();
	private static final String[] STYLE_DEFINES = {null, "STYLE_AURORA", "STYLE_SEA", "STYLE_STORM", "STYLE_NORTHERN"};
	private static final Supplier<GpuSampler> REPEAT = () -> RenderSystem.getSamplerCache().getRepeat(FilterMode.LINEAR);

	private static RenderType renderType(int kind, StrayConfig config) {
		return kind == FLOOR ? floorType() : kind == GLOW ? glowType() : skyType(config.spaceRoofShootingStars, kind == SHEET);
	}

	/**
	 * What every Space roof pipeline (and the kill burst's) starts from: quads placed by the sky's vertex shader, depth
	 * tested like vanilla (26.x uses reversed depth: nearer is greater), so blocks and things in
	 * front hide them.
	 */
	public static RenderPipeline.Builder pipeline(String name, String fragmentShader, boolean writeDepth) {
		return RenderPipeline.builder()
			.withLocation(Stray.id("pipeline/" + name))
			.withVertexShader(SHADER)
			.withFragmentShader(Stray.id("core/" + fragmentShader))
			.withBindGroupLayout(BindGroupLayouts.GLOBALS)
			.withBindGroupLayout(BindGroupLayouts.PROJECTION)
			.withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS)
			.withVertexBinding(0, DefaultVertexFormat.POSITION_TEX_COLOR)
			.withPrimitiveTopology(PrimitiveTopology.QUADS)
			.withDepthStencilState(new DepthStencilState(DepthStencilState.DEFAULT.depthTest(), writeDepth))
			.withCull(false);
	}

	/** {@code cached}: the pattern texture to read instead of working it out per pixel, or null. */
	private static RenderType create(String name, RenderPipeline.Builder builder, Identifier cached, Supplier<GpuSampler> sampler, boolean noise) {
		if (noise) {
			builder.withShaderDefine("NOISE_TEX");
		}
		if (cached != null && noise) {
			builder.withBindGroupLayout(BindGroupLayouts.SAMPLER0_SAMPLER1);
		} else if (cached != null) {
			builder.withBindGroupLayout(BindGroupLayouts.SAMPLER0);
		} else if (noise) {
			builder.withBindGroupLayout(BindGroupLayouts.SAMPLER1);
		}
		RenderSetup.RenderSetupBuilder setup = RenderSetup.builder(RenderPipelinesInvoker.stray$register(builder.build()));
		if (cached != null) {
			setup.withTexture("Sampler0", cached, sampler);
		}
		if (noise) {
			setup.withTexture("Sampler1", NoiseCache.TEXTURE, REPEAT);
		}
		RenderType made = RenderTypeAccessor.stray$create("stray_" + name, setup.createRenderSetup());
		SpaceRoofGpu.own(made);
		return made;
	}

	static RenderType create(String name, RenderPipeline.Builder builder) {
		return create(name, builder, null, null, false);
	}

	/**
	 * The sky's render type. The flat layer gets its own shader without discard: a shader that can
	 * discard keeps the GPU from skipping pixels hidden behind blocks early, so every hidden sky
	 * pixel would run the whole sky first.
	 */
	private static synchronized RenderType skyType(boolean shooting, boolean sheet) {
		int style = style();
		// The cached nebula is the Space style's; shooting stars cross Space, Aurora and Northern lights.
		boolean cached = style == STYLE_SPACE && NebulaCache.ready();
		boolean stars = shooting && (style == STYLE_SPACE || style == STYLE_AURORA || style == STYLE_NORTHERN);
		int bits = (stars ? 1 : 0) | (cached ? 2 : 0) | (sheet ? 4 : 0) | style << 3;
		return SKY_TYPES.computeIfAbsent(bits, k -> {
			String name = "space_roof" + (style == STYLE_SPACE ? "" : "_" + STYLE_DEFINES[style].toLowerCase(Locale.ROOT))
				+ (cached ? "_cached" : "") + (stars ? "_shooting" : "") + (sheet ? "_sheet" : "");
			boolean noise = NoiseCache.ready();
			// The flat layer is written to the depth like a real surface, so glass and other translucent
			// blocks behind it (drawn later) are hidden too. The fade on the blocks isn't: it lies on solid
			// faces with nothing see-through behind, and without depth writes the GPU can skip its hidden
			// pixels early even though it can discard.
			RenderPipeline.Builder builder = pipeline(name + (noise ? "_noise" : ""), "space_roof", sheet)
				.withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
				// The flat layer only from below (its front faces down into the room): from above, e.g. in
				// freecam over the roof, it isn't drawn and the real roof shows.
				.withCull(sheet);
			if (stars) {
				builder.withShaderDefine("SHOOTING_STARS");
			}
			if (cached) {
				builder.withShaderDefine("CACHED_NEBULA");
			}
			if (sheet) {
				builder.withShaderDefine("SKY_SHEET");
			}
			if (style != STYLE_SPACE) {
				builder.withShaderDefine(STYLE_DEFINES[style]);
			}
			return create(name, builder, cached ? NebulaCache.TEXTURE : null, () -> RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR), noise);
		});
	}

	/** Over the room's blocks: light added and shade, cracks and reflection painted (premultiplied). */
	private static RenderPipeline.Builder effectPipeline(String name, String fragmentShader) {
		return pipeline(name, fragmentShader, false)
			// Faded into the fog (Space Roof haze) like the blocks under them.
			.withBindGroupLayout(BindGroupLayouts.FOG)
			.withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT_PREMULTIPLIED_ALPHA));
	}

	private static RenderType floorType;
	private static RenderType carrierType;
	private static RenderType glowType;
	private static RenderType glowTextured;

	/** The floor effects. */
	private static synchronized RenderType floorType() {
		if (floorType == null) {
			boolean noise = NoiseCache.ready();
			floorType = create("space_floor", effectPipeline(noise ? "space_floor_noise" : "space_floor", "space_floor"), null, null, noise);
		}
		return floorType;
	}

	/** The non-blending placeholder type Space roof's one batch is queued with (never drawn itself). */
	private static synchronized RenderType carrierType() {
		if (carrierType == null) {
			carrierType = create("space_roof_carrier", pipeline("space_roof_carrier", "space_dust", false));
		}
		return carrierType;
	}

	/**
	 * The block effects, under the sky. Once the crack pattern texture is ready (CrackCache), the
	 * variant that reads it instead of working it out per pixel.
	 */
	private static synchronized RenderType glowType() {
		if (CrackCache.ready()) {
			if (glowTextured == null) {
				RenderPipeline.Builder builder = effectPipeline("space_glow_cracks", "space_glow").withShaderDefine("CRACK_TEX");
				glowTextured = create("space_glow_cracks", builder, CrackCache.TEXTURE, REPEAT, NoiseCache.ready());
			}
			return glowTextured;
		}
		if (glowType == null) {
			glowType = create("space_glow", effectPipeline("space_glow", "space_glow"), null, null, NoiseCache.ready());
		}
		return glowType;
	}
}
