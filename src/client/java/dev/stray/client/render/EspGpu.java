package dev.stray.client.render;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.IndexType;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.vertex.VertexFormat;
import dev.stray.Stray;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.lwjgl.system.MemoryUtil;

/**
 * Draws outlines (see {@link ShapeMesher}) through walls from the graphics card's own memory: a
 * mesh is uploaded once, when it changes, and each frame only its colour and where the camera is
 * are sent. As gizmos the game works every line out again on the CPU every frame.
 *
 * <p>Only for drawing over everything: when this runs ({@code END_MAIN}) the game may already have
 * cleared the depth buffer, so outlines that walls should hide can't be drawn here.
 */
final class EspGpu {
	private static final float LINE_WIDTH = 2.2f;
	private static final int[] QUAD = {0, 1, 2, 2, 3, 0};
	/** A line's four corners are both sides of its start, then both sides of its end. */
	private static final int[] LINE = {0, 1, 2, 3, 2, 1};

	/** A mesh as vertex bytes, relative to a block near it; can be made on any thread. */
	record Data(double x, double y, double z, byte[] fill, byte[] lines, int quads, int lineCount, AABB bounds) {
	}

	private record Draw(Uploaded mesh, int fill, int line) {
	}

	/** A mesh on the graphics card. */
	static final class Uploaded {
		private final Data data;
		private final GpuBuffer fill;
		private final GpuBuffer lines;

		private Uploaded(Data data) {
			this.data = data;
			this.fill = buffer("Stray ESP fill", GpuBuffer.USAGE_VERTEX, data.fill());
			this.lines = buffer("Stray ESP lines", GpuBuffer.USAGE_VERTEX, data.lines());
		}

		Data data() {
			return data;
		}

		GpuBuffer fill() {
			return fill;
		}

		void close() {
			if (fill != null) {
				fill.close();
			}
			if (lines != null) {
				lines.close();
			}
		}
	}

	private static final List<Draw> DRAWS = new ArrayList<>();
	private static RenderPipeline fillPipeline;
	private static RenderPipeline linePipeline;
	private static GpuBuffer quadIndices;
	private static GpuBuffer lineIndices;
	private static int quadCapacity;
	private static int lineCapacity;
	private static boolean failed;

	private EspGpu() {
	}

	/** Whether outlines can be drawn this way now; if not, they go through gizmos. */
	static boolean ready() {
		return !failed && StrayShaders.ready();
	}

	static Data pack(ShapeMesher.Mesh mesh) {
		if (mesh.faces().isEmpty()) {
			return new Data(0, 0, 0, new byte[0], new byte[0], 0, 0, new AABB(0, 0, 0, 0, 0, 0));
		}
		Vec3 first = mesh.faces().get(0).a();
		double ox = Math.floor(first.x);
		double oy = Math.floor(first.y);
		double oz = Math.floor(first.z);

		VertexFormat format = DefaultVertexFormat.POSITION_COLOR;
		int stride = format.getVertexSize();
		int position = format.getElement("Position").offset();
		int color = format.getElement("Color").offset();
		ByteBuffer fill = ByteBuffer.allocate(mesh.faces().size() * 4 * stride).order(ByteOrder.nativeOrder());
		int at = 0;
		double[] low = {first.x, first.y, first.z};
		double[] high = low.clone();
		for (ShapeMesher.Face face : mesh.faces()) {
			for (int i = 0; i < 4; i++) {
				Vec3 p = i == 0 ? face.a() : i == 1 ? face.b() : i == 2 ? face.c() : face.d();
				putPosition(fill, at + position, p, ox, oy, oz);
				low[0] = Math.min(low[0], p.x);
				low[1] = Math.min(low[1], p.y);
				low[2] = Math.min(low[2], p.z);
				high[0] = Math.max(high[0], p.x);
				high[1] = Math.max(high[1], p.y);
				high[2] = Math.max(high[2], p.z);
				fill.putInt(at + color, -1);
				at += stride;
			}
		}

		format = DefaultVertexFormat.POSITION_COLOR_NORMAL_LINE_WIDTH;
		stride = format.getVertexSize();
		position = format.getElement("Position").offset();
		color = format.getElement("Color").offset();
		int normal = format.getElement("Normal").offset();
		int width = format.getElement(DefaultVertexFormat.LINE_WIDTH_SEMANTIC_NAME).offset();
		ByteBuffer lines = ByteBuffer.allocate(mesh.lines().size() * 4 * stride).order(ByteOrder.nativeOrder());
		at = 0;
		for (ShapeMesher.Line line : mesh.lines()) {
			Vec3 along = line.to().subtract(line.from()).normalize();
			for (int i = 0; i < 4; i++) {
				putPosition(lines, at + position, i < 2 ? line.from() : line.to(), ox, oy, oz);
				lines.putInt(at + color, -1);
				lines.put(at + normal, (byte) Math.round(along.x * 127));
				lines.put(at + normal + 1, (byte) Math.round(along.y * 127));
				lines.put(at + normal + 2, (byte) Math.round(along.z * 127));
				lines.putFloat(at + width, LINE_WIDTH);
				at += stride;
			}
		}
		return new Data(ox, oy, oz, fill.array(), lines.array(), mesh.faces().size(), mesh.lines().size(), new AABB(low[0], low[1], low[2], high[0], high[1], high[2]));
	}

	private static void putPosition(ByteBuffer out, int at, Vec3 p, double ox, double oy, double oz) {
		out.putFloat(at, (float) (p.x - ox));
		out.putFloat(at + 4, (float) (p.y - oy));
		out.putFloat(at + 8, (float) (p.z - oz));
	}

	static Uploaded upload(Data data) {
		return new Uploaded(data);
	}

	/** Forgets what was asked for last frame. */
	static void begin() {
		DRAWS.clear();
	}

	/** Asks for a mesh this frame; {@code fill} and {@code line} are ARGB, 0 to leave that part out. */
	static void add(Uploaded mesh, int fill, int line) {
		DRAWS.add(new Draw(mesh, fill, line));
	}

	/** Draws everything asked for this frame, in order. */
	static void draw(Vec3 camera) {
		if (DRAWS.isEmpty()) {
			return;
		}
		try {
			int quads = 0;
			int lines = 0;
			for (Draw draw : DRAWS) {
				quads = Math.max(quads, draw.mesh.data.quads());
				lines = Math.max(lines, draw.mesh.data.lineCount());
			}
			prepare(quads, lines);
			// Uniforms are written before the pass opens: nothing can be copied inside one.
			Matrix4f view = RenderSystem.getModelViewMatrixCopy();
			List<GpuBufferSlice[]> uniforms = new ArrayList<>(DRAWS.size());
			for (Draw draw : DRAWS) {
				Data data = draw.mesh.data;
				Vector3f offset = new Vector3f((float) (data.x() - camera.x), (float) (data.y() - camera.y), (float) (data.z() - camera.z));
				uniforms.add(new GpuBufferSlice[] {
					draw.fill == 0 ? null : RenderSystem.getDynamicUniforms().writeTransform(new Matrix4f(view).translate(offset), color(draw.fill), new Vector3f(), new Matrix4f()),
					draw.line == 0 ? null : RenderSystem.getDynamicUniforms().writeTransform(view, color(draw.line), offset, new Matrix4f())
				});
			}
			try (RenderPass pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(
				() -> "Stray ESP outlines",
				Minecraft.getInstance().gameRenderer.mainRenderTarget().getColorTextureView(),
				Optional.empty()
			)) {
				RenderSystem.bindDefaultUniforms(pass);
				for (int i = 0; i < DRAWS.size(); i++) {
					Uploaded mesh = DRAWS.get(i).mesh;
					draw(pass, fillPipeline, uniforms.get(i)[0], mesh.fill, quadIndices, mesh.data.quads());
					draw(pass, linePipeline, uniforms.get(i)[1], mesh.lines, lineIndices, mesh.data.lineCount());
				}
			}
		} catch (RuntimeException e) {
			failed = true;
			Stray.LOGGER.warn("ESP outlines: drawing from graphics memory failed, using gizmos instead", e);
		} finally {
			DRAWS.clear();
		}
	}

	private static void draw(RenderPass pass, RenderPipeline pipeline, GpuBufferSlice uniforms, GpuBuffer vertices, GpuBuffer indices, int count) {
		if (uniforms == null || vertices == null || count == 0) {
			return;
		}
		RenderCompat.setPipeline(pass, pipeline);
		pass.setUniform("DynamicTransforms", uniforms);
		pass.setVertexBuffer(0, vertices.slice());
		pass.setIndexBuffer(indices, IndexType.INT);
		pass.drawIndexed(count * 6, 1, 0, 0, 0);
	}

	static Vector4f color(int argb) {
		return new Vector4f((argb >> 16 & 255) / 255f, (argb >> 8 & 255) / 255f, (argb & 255) / 255f, (argb >>> 24) / 255f);
	}

	/** The index buffer for quads, big enough after {@link #prepare}. */
	static GpuBuffer quads() {
		return quadIndices;
	}

	static void prepare(int quads, int lines) {
		if (fillPipeline == null) {
			fillPipeline = RenderPipeline.builder()
				.withLocation(Stray.id("pipeline/esp_fill"))
				.withVertexShader("core/position_color")
				.withFragmentShader("core/position_color")
				.withBindGroupLayout(BindGroupLayouts.PROJECTION)
				.withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS)
				.withVertexBinding(0, DefaultVertexFormat.POSITION_COLOR)
				.withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
				.withCull(false)
				.withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
				.build();
			linePipeline = RenderPipeline.builder()
				.withLocation(Stray.id("pipeline/esp_line"))
				.withVertexShader(Stray.id("core/esp_line"))
				.withFragmentShader("core/rendertype_lines")
				.withBindGroupLayout(BindGroupLayouts.GLOBALS)
				.withBindGroupLayout(BindGroupLayouts.PROJECTION)
				.withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS)
				.withBindGroupLayout(BindGroupLayouts.FOG)
				.withVertexBinding(0, DefaultVertexFormat.POSITION_COLOR_NORMAL_LINE_WIDTH)
				.withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
				.withCull(false)
				.withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
				.build();
		}
		if (quads > quadCapacity) {
			GpuBuffer old = quadIndices;
			quadCapacity = Math.max(1024, Integer.highestOneBit(quads) * 2);
			quadIndices = indices(QUAD, quadCapacity);
			if (old != null) {
				old.close();
			}
		}
		if (lines > lineCapacity) {
			GpuBuffer old = lineIndices;
			lineCapacity = Math.max(1024, Integer.highestOneBit(lines) * 2);
			lineIndices = indices(LINE, lineCapacity);
			if (old != null) {
				old.close();
			}
		}
	}

	private static GpuBuffer indices(int[] pattern, int count) {
		ByteBuffer out = ByteBuffer.allocate(count * 6 * 4).order(ByteOrder.nativeOrder());
		for (int i = 0; i < count; i++) {
			for (int corner : pattern) {
				out.putInt(i * 4 + corner);
			}
		}
		return buffer("Stray ESP indices", GpuBuffer.USAGE_INDEX, out.array());
	}

	private static GpuBuffer buffer(String name, int usage, byte[] bytes) {
		if (bytes.length == 0) {
			return null;
		}
		ByteBuffer data = MemoryUtil.memAlloc(bytes.length);
		try {
			data.put(bytes).flip();
			return RenderSystem.getDevice().createBuffer(() -> name, usage, data);
		} finally {
			MemoryUtil.memFree(data);
		}
	}
}
