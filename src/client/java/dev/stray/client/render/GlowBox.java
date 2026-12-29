package dev.stray.client.render;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.CompareOp;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuSampler;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import com.mojang.renderpearl.api.vertex.VertexFormat;
import dev.stray.Stray;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.gizmos.GizmoProperties;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.lwjgl.system.MemoryUtil;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.Set;
import java.util.function.Consumer;

/**
 * Boxes in the world with the world blurred inside them, like looking through frosted glass, and
 * a crisp outline. A colour can glow in from the edges as well.
 */
public final class GlowBox {
	/** Steps of the glow's fade on each face; enough that the eased curve shows no bands. */
	private static final int RINGS = 8;
	/** What is left of the glow in the middle of a face. */
	private static final float MIDDLE = 0.10f;
	/** Just outside the blocks, so the faces don't flicker against them. */
	private static final double OUTSET = 0.004;
	/** Closer than this the camera counts as inside: the whole screen would be blurred. */
	private static final double INSIDE = 0.15;
	/** Nearer to the camera than this nothing is drawn. */
	private static final float NEAR = 0.05f;
	/** Blur width at full strength on a 1080 pixel high screen. */
	private static final float RADIUS = 28f;
	/** Which boxes there are is asked this often; between that only the camera moves. */
	private static final long ASK_NS = 50_000_000L;
	/** Replaced buffers are kept this many frames, until the graphics card is surely done with them. */
	private static final int KEEP_FRAMES = 8;
	/** The haze starts over after an hour, so its time stays exact as a float. */
	private static final long HAZE_LOOP_MS = 3_600_000L;
	/** A line's six corners: both sides of its start (0, 1) and of its end (2, 3). */
	private static final int[] LINE = {0, 1, 2, 3, 2, 1};
	static final int[] QUAD = {0, 1, 2, 2, 3, 0};

	/**
	 * ARGB colours. {@code tint} colours the blur by its opacity; {@code blur} and the molten
	 * {@code haze} moving in it are 0 to 1; an outline {@code width} of 0 draws none.
	 */
	public record Box(AABB box, int outline, int tint, int glow, float blur, float haze, float width, boolean through) {
	}

	private enum Part {
		/** The blurred world with its tint and haze. */
		FROST,
		/** Only a tint: nothing of the world has to be copied for it. */
		TINT,
		GLOW,
		LINES
	}

	private static final List<Consumer<List<Box>>> SOURCES = new ArrayList<>();
	private static final RenderPipeline[][] PIPELINES = new RenderPipeline[Part.values().length][2];
	private static final List<Consumer<List<Box>>> MOVING = new ArrayList<>();
	/** The buffers of the current batches, and replaced ones waiting to be closed. */
	private static final List<GpuBuffer> LIVE = new ArrayList<>();
	private static final ArrayDeque<Replaced> REPLACED = new ArrayDeque<>();
	private static long frame;
	private static boolean hooked;
	/** What the still sources answered last. */
	private static final List<Box> STILL = new ArrayList<>();
	private static List<Box> boxes = List.of();
	private static List<Batch> batches = List.of();
	private static long askedAt;
	private static boolean wanted;
	static Vec3 eye = Vec3.ZERO;
	/** The vertices are relative to this, so they stay as they are while you move. */
	private static Vec3 anchor = Vec3.ZERO;
	static final Matrix4f PROJECTION = new Matrix4f();
	private static boolean failed;

	private record Replaced(GpuBuffer buffer, long frame) {
	}

	private GlowBox() {
	}

	/** Asked a few times a second for the boxes to draw. */
	public static void register(Consumer<List<Box>> source) {
		hook();
		SOURCES.add(source);
	}

	/** Asked every frame: for boxes around things that move. */
	public static void registerMoving(Consumer<List<Box>> source) {
		hook();
		MOVING.add(source);
	}

	private static void hook() {
		if (!hooked) {
			hooked = true;
			LevelRenderEvents.BEFORE_GIZMOS.register(context -> {
				wanted = false;
				if (PovCapture.capturing()) {
					return;
				}
				eye = context.levelState().cameraRenderState.pos;
				PROJECTION.set(context.levelState().cameraRenderState.projectionMatrix);
				long now = System.nanoTime();
				if (now - askedAt >= ASK_NS) {
					askedAt = now;
					STILL.clear();
					for (Consumer<List<Box>> each : SOURCES) {
						each.accept(STILL);
					}
				}
				ask();
				if (boxes.isEmpty()) {
					return;
				}
				if (failed) {
					gizmos();
					return;
				}
				wanted = true;
			});
			//? if <26.3 {
			/*LevelRenderEvents.END_MAIN.register(context -> {
				draw();
				GlowBoxModels.draw(Minecraft.getInstance().levelRenderer.entityOutlineTarget());
			});*///?}
		}
	}

	private static void ask() {
		List<Box> now = new ArrayList<>(STILL);
		for (Consumer<List<Box>> each : MOVING) {
			each.accept(now);
		}
		// Nearest last: the blur covers what is behind it.
		if (now.size() > 1) {
			now.sort(Comparator.comparingDouble((Box box) -> box.box.getCenter().distanceToSqr(eye)).reversed());
		}
		// Standing in a box would blur the whole screen, so that one keeps only its outline.
		for (int i = 0; i < now.size(); i++) {
			Box box = now.get(i);
			if (box.box.inflate(INSIDE).contains(eye)) {
				now.set(i, new Box(box.box, box.outline, 0, box.glow, 0f, 0f, box.width, box.through));
			}
		}
		if (!now.equals(boxes)) {
			boxes = now;
			batches = null;
		}
	}

	/** Plain outlines, if drawing the boxes ever fails on this graphics card. */
	private static void gizmos() {
		for (Box box : boxes) {
			if (box.width > 0f) {
				GizmoProperties line = Gizmos.cuboid(box.box.inflate(OUTSET), GizmoStyle.stroke(box.outline, box.width));
				if (box.through) {
					line.setAlwaysOnTop();
				}
			}
		}
	}

	/** After the world is drawn, with no render pass open. */
	public static void draw() {
		if (!wanted || PovCapture.capturing() || !StrayShaders.ready()) {
			return;
		}
		wanted = false;
		RenderTarget main = Minecraft.getInstance().gameRenderer.mainRenderTarget();
		if (main == null || main.getColorTextureView() == null || main.getDepthTextureView() == null) {
			return;
		}
		try {
			draw(main);
		} catch (RuntimeException e) {
			failed = true;
			Stray.LOGGER.warn("Blurred boxes: drawing failed, showing plain outlines instead", e);
		}
	}

	private static void draw(RenderTarget main) {
		frame++;
		while (!REPLACED.isEmpty() && frame - REPLACED.peek().frame > KEEP_FRAMES) {
			REPLACED.poll().buffer.close();
		}
		Matrix4f view = RenderSystem.getModelViewMatrixCopy();
		Matrix4f screen = new Matrix4f(PROJECTION).mul(view);
		boolean visible = false;
		// Boxes blurred equally strong share one blurred copy of the world.
		Map<Float, List<int[]>> strengths = new LinkedHashMap<>();
		for (Box box : boxes) {
			int[] rect = onScreen(box.box, box.haze, screen, main.width, main.height);
			if (rect != null) {
				visible = true;
				if (frosted(box)) {
					strengths.computeIfAbsent(box.blur, k -> new ArrayList<>()).add(rect);
				}
			}
		}
		if (!visible) {
			return;
		}
		if (batches == null) {
			batches = build();
		}
		Map<Float, GpuTextureView> frost = new HashMap<>();
		strengths.forEach((blur, rects) -> frost.put(blur, GlowBoxBlur.blur(main, GlowBoxBlur.MODELS + 1 + frost.size(), rects, width(blur, main.height))));

		Vector3f offset = anchor.subtract(eye).toVector3f();
		Matrix4f moved = new Matrix4f(view).translate(offset);
		Vector4f white = new Vector4f(1f, 1f, 1f, 1f);
		GpuBufferSlice faces = RenderSystem.getDynamicUniforms().writeTransform(moved, white, new Vector3f(), new Matrix4f());
		GpuBufferSlice lines = RenderSystem.getDynamicUniforms().writeTransform(view, white, offset, new Matrix4f());
		// The blur's shader reads its place in the world, the time and the screen's size from these.
		GpuBufferSlice frosted = frost.isEmpty() ? null : RenderSystem.getDynamicUniforms().writeTransform(moved,
			new Vector4f(time(), main.width, main.height, 0f), anchor.toVector3f(), new Matrix4f());
		GpuTextureView noise = frost.isEmpty() ? null : GlowBoxBlur.noise();
		GpuSampler linear = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR);
		try (RenderPass pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(() -> "Stray boxes",
			main.getColorTextureView(), Optional.empty(), main.getDepthTextureView(), OptionalDouble.empty())) {
			RenderSystem.bindDefaultUniforms(pass);
			for (Batch batch : batches) {
				if (batch.part == Part.FROST && !frost.containsKey(batch.blur)) {
					continue;
				}
				RenderCompat.setPipeline(pass, pipeline(batch.part, batch.through));
				pass.setUniform("DynamicTransforms", batch.part == Part.FROST ? frosted : batch.part == Part.LINES ? lines : faces);
				if (batch.part == Part.FROST) {
					GlowBoxBlur.bind(pass, "Sampler0", frost.get(batch.blur), linear);
					GlowBoxBlur.bind(pass, "NoiseSampler", noise, RenderSystem.getSamplerCache().getRepeat(FilterMode.LINEAR));
				}
				pass.setVertexBuffer(0, batch.buffer.slice());
				pass.draw(batch.count, 1, 0, 0);
			}
		}
	}

	/** Blur width in pixels: grows slowly at first, so the low settings are barely there. */
	static float width(float blur, int height) {
		return (float) Math.pow(blur, 1.5) * RADIUS * height / 1080f;
	}

	/** Seconds the haze has been moving. */
	static float time() {
		return (System.nanoTime() / 1_000_000L % HAZE_LOOP_MS) / 1000f;
	}

	/** Whether the world shows blurred or bent in the box. */
	private static boolean frosted(Box box) {
		return box.blur > 0f || box.haze > 0f;
	}

	/** Where a box is on screen: left, bottom, right, top in pixels; null when it is out of view. */
	static int[] onScreen(AABB box, float haze, Matrix4f screen, int width, int height) {
		Vector4f[] corners = new Vector4f[8];
		float[][] at = corners(box, eye);
		for (int i = 0; i < 8; i++) {
			corners[i] = screen.transform(new Vector4f(at[i][0], at[i][1], at[i][2], 1f));
		}
		float[] area = {Float.MAX_VALUE, Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE};
		for (int from = 0; from < 8; from++) {
			spread(area, corners[from]);
			for (int axis = 0; axis < 3; axis++) {
				int to = from | 1 << axis;
				Vector4f a = corners[from];
				Vector4f b = corners[to];
				// An edge that goes behind you counts up to just in front of the camera.
				if (a.w < NEAR != b.w < NEAR) {
					spread(area, new Vector4f(a).lerp(b, (NEAR - a.w) / (b.w - a.w) + 1.0e-4f * Math.signum(b.w - a.w)));
				}
			}
		}
		if (area[0] >= 1f || area[1] >= 1f || area[2] <= -1f || area[3] <= -1f) {
			return null;
		}
		// Room for view bobbing and for how far the haze bends the picture.
		float slack = height * (0.02f + 0.04f * haze);
		return new int[] {
			(int) Math.max(0f, (Math.max(-1f, area[0]) * 0.5f + 0.5f) * width - slack),
			(int) Math.max(0f, (Math.max(-1f, area[1]) * 0.5f + 0.5f) * height - slack),
			(int) Math.min(width, (Math.min(1f, area[2]) * 0.5f + 0.5f) * width + slack),
			(int) Math.min(height, (Math.min(1f, area[3]) * 0.5f + 0.5f) * height + slack)
		};
	}

	private static void spread(float[] area, Vector4f clip) {
		if (clip.w < NEAR * 0.5f) {
			return;
		}
		float x = clip.x / clip.w;
		float y = clip.y / clip.w;
		area[0] = Math.min(area[0], x);
		area[1] = Math.min(area[1], y);
		area[2] = Math.max(area[2], x);
		area[3] = Math.max(area[3], y);
	}

	// ---------------------------------------------------------------- vertices

	private record Batch(Part part, boolean through, Float blur, GpuBuffer buffer, int count) {
	}

	/** Uploads the boxes; only needed when they change. */
	private static List<Batch> build() {
		for (GpuBuffer old : LIVE) {
			REPLACED.add(new Replaced(old, frame));
		}
		LIVE.clear();
		AABB first = boxes.get(0).box;
		anchor = new Vec3(Math.floor(first.minX), Math.floor(first.minY), Math.floor(first.minZ));
		Set<Float> strengths = new LinkedHashSet<>();
		for (Box box : boxes) {
			if (frosted(box)) {
				strengths.add(box.blur);
			}
		}
		List<Batch> out = new ArrayList<>();
		for (Part part : Part.values()) {
			for (int through = 0; through < 2; through++) {
				if (part == Part.FROST) {
					for (Float blur : strengths) {
						add(out, part, through == 1, blur);
					}
				} else {
					add(out, part, through == 1, null);
				}
			}
		}
		return out;
	}

	private static VertexFormat format(Part part) {
		return switch (part) {
			case FROST -> DefaultVertexFormat.POSITION_TEX_COLOR;
			case TINT, GLOW -> DefaultVertexFormat.POSITION_COLOR;
			case LINES -> DefaultVertexFormat.POSITION_COLOR_NORMAL_LINE_WIDTH;
		};
	}

	private static void add(List<Batch> batches, Part part, boolean through, Float blur) {
		Vertices out = new Vertices(format(part));
		for (Box box : boxes) {
			if (box.through != through) {
				continue;
			}
			switch (part) {
				case FROST -> {
					if (frosted(box) && blur == box.blur) {
						out.haze = box.haze;
						faces(out, box.box, box.tint, false);
					}
				}
				case TINT -> {
					if (!frosted(box) && box.tint >>> 24 != 0) {
						faces(out, box.box, box.tint, false);
					}
				}
				case GLOW -> {
					if (box.glow >>> 24 != 0) {
						faces(out, box.box, box.glow, true);
					}
				}
				case LINES -> {
					if (box.width > 0f && box.outline >>> 24 != 0) {
						lines(out, box);
					}
				}
			}
		}
		if (out.count > 0) {
			batches.add(new Batch(part, through, blur, upload(out), out.count));
		}
	}

	private static GpuBuffer upload(Vertices vertices) {
		int size = vertices.count * vertices.stride;
		ByteBuffer data = MemoryUtil.memAlloc(size);
		try {
			data.put(vertices.bytes.array(), 0, size).flip();
			GpuBuffer made = RenderSystem.getDevice().createBuffer(() -> "Stray boxes", GpuBuffer.USAGE_VERTEX, data);
			LIVE.add(made);
			return made;
		} finally {
			MemoryUtil.memFree(data);
		}
	}

	private static final class Vertices {
		private final int stride;
		private final int position;
		private final int color;
		private final int normal;
		private final int width;
		private final int uv;
		private float haze;
		private ByteBuffer bytes;
		private int count;

		Vertices(VertexFormat format) {
			boolean line = format == DefaultVertexFormat.POSITION_COLOR_NORMAL_LINE_WIDTH;
			stride = format.getVertexSize();
			position = format.getElement("Position").offset();
			color = format.getElement("Color").offset();
			normal = line ? format.getElement("Normal").offset() : -1;
			width = line ? format.getElement(DefaultVertexFormat.LINE_WIDTH_SEMANTIC_NAME).offset() : -1;
			uv = format == DefaultVertexFormat.POSITION_TEX_COLOR ? format.getElement("UV0").offset() : -1;
			bytes = ByteBuffer.allocate(stride * 256).order(ByteOrder.nativeOrder());
		}

		/** Adds a vertex and returns where its bytes start. */
		int add(float x, float y, float z, int argb) {
			int at = count++ * stride;
			if (at + stride > bytes.capacity()) {
				bytes = ByteBuffer.wrap(Arrays.copyOf(bytes.array(), bytes.capacity() * 2)).order(ByteOrder.nativeOrder());
			}
			bytes.putFloat(at + position, x);
			bytes.putFloat(at + position + 4, y);
			bytes.putFloat(at + position + 8, z);
			bytes.put(at + color, (byte) (argb >> 16));
			bytes.put(at + color + 1, (byte) (argb >> 8));
			bytes.put(at + color + 2, (byte) argb);
			bytes.put(at + color + 3, (byte) (argb >>> 24));
			if (uv >= 0) {
				bytes.putFloat(at + uv, haze);
				bytes.putFloat(at + uv + 4, 0f);
			}
			return at;
		}
	}

	private static void lines(Vertices out, Box b) {
		float[][] c = corners(b.box, anchor);
		for (int from = 0; from < 8; from++) {
			for (int axis = 0; axis < 3; axis++) {
				int to = from | 1 << axis;
				if (to == from) {
					continue;
				}
				for (int corner : LINE) {
					float[] p = c[corner < 2 ? from : to];
					int at = out.add(p[0], p[1], p[2], b.outline);
					for (int i = 0; i < 3; i++) {
						out.bytes.put(at + out.normal + i, (byte) (i == axis ? 127 : 0));
					}
					out.bytes.putFloat(at + out.width, b.width);
				}
			}
		}
	}

	/** The corners relative to {@code from}; bits 0, 1 and 2 of the index are the x, y and z side. */
	private static float[][] corners(AABB box, Vec3 from) {
		AABB b = box.inflate(OUTSET);
		float[][] out = new float[8][];
		for (int i = 0; i < 8; i++) {
			out[i] = new float[] {
				(float) (((i & 1) == 0 ? b.minX : b.maxX) - from.x),
				(float) (((i & 2) == 0 ? b.minY : b.maxY) - from.y),
				(float) (((i & 4) == 0 ? b.minZ : b.maxZ) - from.z)
			};
		}
		return out;
	}

	private static void faces(Vertices out, AABB box, int argb, boolean fade) {
		float[][] c = corners(box, anchor);
		for (int axis = 0; axis < 3; axis++) {
			int u = 1 << (axis + 1) % 3;
			int v = 1 << (axis + 2) % 3;
			for (int side = 0; side < 2; side++) {
				int o = side << axis;
				if (fade) {
					glow(out, c[o], c[o | u], c[o | v], argb);
				} else {
					// Wound to face outwards: the far sides are left out, so nothing shows twice.
					quad(out, side == 1 ? new float[][] {c[o], c[o | u], c[o | u | v], c[o | v]}
						: new float[][] {c[o], c[o | v], c[o | u | v], c[o | u]}, argb, argb);
				}
			}
		}
	}

	/** A face from its corner {@code o} to {@code u} and {@code v}: rings from the edges to the middle. */
	private static void glow(Vertices out, float[] o, float[] u, float[] v, int argb) {
		float uLen = length(o, u);
		float vLen = length(o, v);
		float reach = Math.min(uLen, vLen) * 0.5f;
		for (int i = 0; i < RINGS; i++) {
			float t0 = i / (float) RINGS;
			float t1 = (i + 1) / (float) RINGS;
			float[][] outer = ring(o, u, v, t0 * reach / uLen, t0 * reach / vLen);
			float[][] inner = ring(o, u, v, t1 * reach / uLen, t1 * reach / vLen);
			for (int side = 0; side < 4; side++) {
				int next = side + 1 & 3;
				quad(out, new float[][] {outer[side], outer[next], inner[next], inner[side]}, shade(argb, t0), shade(argb, t1));
			}
		}
		float a = reach / uLen;
		float b = reach / vLen;
		quad(out, ring(o, u, v, a, b), shade(argb, 1f), shade(argb, 1f));
	}

	private static float[][] ring(float[] o, float[] u, float[] v, float a, float b) {
		return new float[][] {on(o, u, v, a, b), on(o, u, v, 1f - a, b), on(o, u, v, 1f - a, 1f - b), on(o, u, v, a, 1f - b)};
	}

	private static float[] on(float[] o, float[] u, float[] v, float a, float b) {
		float[] out = new float[3];
		for (int i = 0; i < 3; i++) {
			out[i] = o[i] + (u[i] - o[i]) * a + (v[i] - o[i]) * b;
		}
		return out;
	}

	private static float length(float[] a, float[] b) {
		return (float) Math.sqrt((a[0] - b[0]) * (a[0] - b[0]) + (a[1] - b[1]) * (a[1] - b[1]) + (a[2] - b[2]) * (a[2] - b[2]));
	}

	/** Corners 0 and 1 in the first colour, 2 and 3 in the second. */
	private static void quad(Vertices out, float[][] p, int first, int second) {
		for (int i : QUAD) {
			out.add(p[i][0], p[i][1], p[i][2], i < 2 ? first : second);
		}
	}

	private static int shade(int argb, float t) {
		float left = (1f - t) * (1f - t);
		return Math.round((argb >>> 24) * (MIDDLE + (1f - MIDDLE) * left)) << 24 | argb & 0xFFFFFF;
	}

	// ---------------------------------------------------------------- pipelines

	private static RenderPipeline pipeline(Part part, boolean through) {
		RenderPipeline known = PIPELINES[part.ordinal()][through ? 1 : 0];
		if (known != null) {
			return known;
		}
		RenderPipeline.Builder builder = RenderPipeline.builder()
			.withLocation(Stray.id("pipeline/box_" + part.name().toLowerCase(java.util.Locale.ROOT) + (through ? "_through" : "")))
			.withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
			.withDepthStencilState(new DepthStencilState(through ? CompareOp.ALWAYS_PASS : DepthStencilState.DEFAULT.depthTest(), false))
			.withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
			.withCull(part == Part.FROST || part == Part.TINT);
		if (part == Part.LINES) {
			builder.withVertexShader(Stray.id("core/esp_line"))
				.withFragmentShader("core/rendertype_lines")
				.withBindGroupLayout(BindGroupLayouts.GLOBALS)
				.withBindGroupLayout(BindGroupLayouts.PROJECTION)
				.withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS)
				.withBindGroupLayout(BindGroupLayouts.FOG)
				.withVertexBinding(0, DefaultVertexFormat.POSITION_COLOR_NORMAL_LINE_WIDTH);
		} else {
			builder.withBindGroupLayout(BindGroupLayouts.PROJECTION)
				.withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS)
				.withVertexBinding(0, format(part));
			if (part == Part.FROST) {
				builder.withVertexShader(Stray.id("core/world_frost"))
					.withFragmentShader(Stray.id("core/world_frost"))
					.withBindGroupLayout(BindGroupLayouts.SAMPLER0)
					.withBindGroupLayout(RenderCompat.sampler("NoiseSampler"));
			} else {
				builder.withVertexShader("core/position_color").withFragmentShader("core/position_color");
			}
		}
		return PIPELINES[part.ordinal()][through ? 1 : 0] = builder.build();
	}

	/** A colour at an opacity of {@code strength} (0 to 1). */
	public static int strength(int argb, float strength) {
		return Math.round(255 * strength) << 24 | argb & 0xFFFFFF;
	}
}
