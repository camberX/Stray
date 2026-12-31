package dev.stray.client.render;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import net.minecraft.client.renderer.BindGroupLayouts;
import dev.stray.Stray;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.renderer.state.gui.GuiElementRenderState;
import org.joml.Matrix3x2f;

/**
 * Rounded rectangles drawn as one quad with the shape computed per pixel (gui_round_rect),
 * so the fill can be a real gradient: each corner of the quad has its own color and the GPU
 * blends between them, with smooth anti-aliased rounded edges at any size and GUI scale.
 *
 * <p>The quad's UV carries the shape: (x, y) in half-height units times V, where V is
 * 1 + radius/(h/2) for fills and 3 + that for 1px outlines. The shader reads the corner
 * extents back from the interpolated UV, so no uniforms are needed.
 */
public final class RoundRect {
	private static RenderPipeline pipeline;

	private RoundRect() {
	}

	/** Top-to-bottom gradient. */
	public static void vertical(GuiGraphicsExtractor g, float x, float y, float w, float h, float radius, int top, int bottom) {
		draw(g, x, y, w, h, radius, top, top, bottom, bottom, false);
	}

	/** Left-to-right gradient. */
	public static void horizontal(GuiGraphicsExtractor g, float x, float y, float w, float h, float radius, int left, int right) {
		draw(g, x, y, w, h, radius, left, right, right, left, false);
	}

	/** Diagonal gradient from the top-left corner to the bottom-right one. */
	public static void diagonal(GuiGraphicsExtractor g, float x, float y, float w, float h, float radius, int from, int to) {
		int mid = mix(from, to, 0.5f);
		draw(g, x, y, w, h, radius, from, mid, to, mid, false);
	}

	public static void fill(GuiGraphicsExtractor g, float x, float y, float w, float h, float radius, int color) {
		draw(g, x, y, w, h, radius, color, color, color, color, false);
	}

	/** A 1 screen-pixel outline, top color to bottom color. */
	public static void outline(GuiGraphicsExtractor g, float x, float y, float w, float h, float radius, int top, int bottom) {
		draw(g, x, y, w, h, radius, top, top, bottom, bottom, true);
	}

	/**
	 * Corner colors clockwise from the top-left. Falls back to a plain rounded fill when
	 * the shape can't go through the custom state.
	 */
	public static void draw(GuiGraphicsExtractor g, float x, float y, float w, float h, float radius, int tl, int tr, int br, int bl, boolean ring) {
		if (w <= 0f || h <= 0f || ((tl | tr | br | bl) >>> 24) == 0) {
			return;
		}
		float half = h * 0.5f;
		float rr = Math.max(0f, Math.min(radius, Math.min(w, h) * 0.5f)) / half;
		float v = (ring ? 3f : 1f) + Math.min(1f, rr);
		float u = (w / h) * v;
		Matrix3x2f pose = new Matrix3x2f(g.pose());
		ScreenRectangle scissor = g.scissorStack.peek();
		ScreenRectangle bounds = new ScreenRectangle((int) Math.floor(x), (int) Math.floor(y), (int) Math.ceil(w + 1), (int) Math.ceil(h + 1)).transformMaxBounds(pose);
		if (scissor != null) {
			bounds = scissor.intersection(bounds);
			if (bounds == null) {
				return;
			}
		}
		if (!StrayShaders.ready()) {
			// Resources still loading: a plain rectangle, no custom shader.
			GuiDraw.fill(g, x, y, w, h, tl);
			return;
		}
		ensurePipeline();
		g.guiRenderState.addGuiElement(new State(pipeline, pose, x, y, x + w, y + h, u, v, tl, tr, br, bl, scissor, bounds));
	}

	/**
	 * A texture tinted by a gradient: the GUI's textured pipeline multiplies the texture by the
	 * vertex colors, so a white logo takes on whatever two-tone gradient the corners get.
	 */
	public static void texture(GuiGraphicsExtractor g, net.minecraft.resources.Identifier id, float x, float y, float w, float h, int tl, int tr, int br, int bl) {
		net.minecraft.client.renderer.texture.AbstractTexture tex = net.minecraft.client.Minecraft.getInstance().getTextureManager().getTexture(id);
		com.mojang.renderpearl.api.textures.GpuTextureView view = tex == null ? null : tex.getTextureView();
		if (view == null || w <= 0f || h <= 0f) {
			return;
		}
		Matrix3x2f pose = new Matrix3x2f(g.pose());
		ScreenRectangle scissor = g.scissorStack.peek();
		ScreenRectangle bounds = new ScreenRectangle((int) Math.floor(x), (int) Math.floor(y), (int) Math.ceil(w + 1), (int) Math.ceil(h + 1)).transformMaxBounds(pose);
		if (scissor != null) {
			bounds = scissor.intersection(bounds);
			if (bounds == null) {
				return;
			}
		}
		com.mojang.renderpearl.api.textures.GpuSampler sampler = com.mojang.blaze3d.systems.RenderSystem.getSamplerCache()
			.getClampToEdge(com.mojang.renderpearl.api.textures.FilterMode.LINEAR);
		g.guiRenderState.addGuiElement(new Textured(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED, TextureSetup.singleTexture(view, sampler), pose, x, y, x + w, y + h, tl, tr, br, bl, scissor, bounds));
	}

	private record Textured(
		RenderPipeline pipeline,
		TextureSetup textureSetup,
		Matrix3x2f pose,
		float x0,
		float y0,
		float x1,
		float y1,
		int tl,
		int tr,
		int br,
		int bl,
		ScreenRectangle scissorArea,
		ScreenRectangle bounds
	) implements GuiElementRenderState {
		@Override
		public void buildVertices(VertexConsumer out) {
			out.addVertexWith2DPose(pose, x0, y0).setUv(0f, 0f).setColor(tl);
			out.addVertexWith2DPose(pose, x0, y1).setUv(0f, 1f).setColor(bl);
			out.addVertexWith2DPose(pose, x1, y1).setUv(1f, 1f).setColor(br);
			out.addVertexWith2DPose(pose, x1, y0).setUv(1f, 0f).setColor(tr);
		}
	}

	/** One fill for each of {@code count} boxes ({x, y, w, h} each), as a single GUI element. False if the shader isn't there yet. */
	static boolean fills(GuiGraphicsExtractor g, float[] boxes, int count, float radius, int color) {
		if (!StrayShaders.ready()) {
			return false;
		}
		Matrix3x2f pose = new Matrix3x2f(g.pose());
		ScreenRectangle scissor = g.scissorStack.peek();
		ScreenRectangle bounds = GuiDraw.boxBounds(boxes, count, pose, scissor);
		if (bounds != null) {
			ensurePipeline();
			g.guiRenderState.addGuiElement(new Fills(pipeline, pose, boxes, count, radius, color, scissor, bounds));
		}
		return true;
	}

	private record Fills(
		RenderPipeline pipeline,
		Matrix3x2f pose,
		float[] boxes,
		int count,
		float radius,
		int color,
		ScreenRectangle scissorArea,
		ScreenRectangle bounds
	) implements GuiElementRenderState {
		@Override
		public void buildVertices(VertexConsumer out) {
			for (int i = 0; i < count * 4; i += 4) {
				float x0 = boxes[i], y0 = boxes[i + 1], w = boxes[i + 2], h = boxes[i + 3];
				if (w <= 0f || h <= 0f) {
					continue;
				}
				float v = 1f + Math.min(1f, Math.min(radius, Math.min(w, h) * 0.5f) / (h * 0.5f));
				float u = (w / h) * v;
				out.addVertexWith2DPose(pose, x0, y0).setUv(-u, -v).setColor(color);
				out.addVertexWith2DPose(pose, x0, y0 + h).setUv(-u, v).setColor(color);
				out.addVertexWith2DPose(pose, x0 + w, y0 + h).setUv(u, v).setColor(color);
				out.addVertexWith2DPose(pose, x0 + w, y0).setUv(u, -v).setColor(color);
			}
		}

		@Override
		public TextureSetup textureSetup() {
			return TextureSetup.noTexture();
		}
	}

	private record State(
		RenderPipeline pipeline,
		Matrix3x2f pose,
		float x0,
		float y0,
		float x1,
		float y1,
		float u,
		float v,
		int tl,
		int tr,
		int br,
		int bl,
		ScreenRectangle scissorArea,
		ScreenRectangle bounds
	) implements GuiElementRenderState {
		@Override
		public void buildVertices(VertexConsumer out) {
			out.addVertexWith2DPose(pose, x0, y0).setUv(-u, -v).setColor(tl);
			out.addVertexWith2DPose(pose, x0, y1).setUv(-u, v).setColor(bl);
			out.addVertexWith2DPose(pose, x1, y1).setUv(u, v).setColor(br);
			out.addVertexWith2DPose(pose, x1, y0).setUv(u, -v).setColor(tr);
		}

		@Override
		public TextureSetup textureSetup() {
			return TextureSetup.noTexture();
		}
	}

	/**
	 * Equal squares with a 1 screen-pixel outline, all as one GUI element: every element costs an
	 * overlap search against the ones already in its layer, too slow for hundreds of item slots.
	 * They must not overlap. {@code at}: x and y of each.
	 */
	public static void cards(GuiGraphicsExtractor g, int[] at, float size, float radius, int fill, int line) {
		if (at.length < 2) {
			return;
		}
		boolean ready = StrayShaders.ready();
		float[] boxes = new float[at.length * 2];
		float minX = Float.MAX_VALUE;
		float minY = Float.MAX_VALUE;
		float maxX = -Float.MAX_VALUE;
		float maxY = -Float.MAX_VALUE;
		for (int i = 0; i < at.length; i += 2) {
			float[] s = GuiDraw.snap(g, at[i], at[i + 1], size, size);
			if (!ready) {
				// Resources still loading: plain squares, no custom shader.
				GuiDraw.fill(g, s[0], s[1], s[2], s[3], fill);
				continue;
			}
			System.arraycopy(s, 0, boxes, i * 2, 4);
			minX = Math.min(minX, s[0]);
			minY = Math.min(minY, s[1]);
			maxX = Math.max(maxX, s[0] + s[2]);
			maxY = Math.max(maxY, s[1] + s[3]);
		}
		if (!ready) {
			return;
		}
		Matrix3x2f pose = new Matrix3x2f(g.pose());
		ScreenRectangle scissor = g.scissorStack.peek();
		int left = (int) Math.floor(minX);
		int top = (int) Math.floor(minY);
		ScreenRectangle bounds = new ScreenRectangle(left, top, (int) Math.ceil(maxX) - left, (int) Math.ceil(maxY) - top).transformMaxBounds(pose);
		if (scissor != null) {
			bounds = scissor.intersection(bounds);
			if (bounds == null) {
				return;
			}
		}
		ensurePipeline();
		g.guiRenderState.addGuiElement(new Cards(pipeline, pose, boxes, radius, fill, line, scissor, bounds));
	}

	/** boxes: x, y, width, height of each. */
	private record Cards(
		RenderPipeline pipeline,
		Matrix3x2f pose,
		float[] boxes,
		float radius,
		int fill,
		int line,
		ScreenRectangle scissorArea,
		ScreenRectangle bounds
	) implements GuiElementRenderState {
		@Override
		public void buildVertices(VertexConsumer out) {
			for (int i = 0; i < boxes.length; i += 4) {
				if (boxes[i + 2] > 0f && boxes[i + 3] > 0f) {
					quad(out, i, 1f, fill);
					quad(out, i, 3f, line);
				}
			}
		}

		private void quad(VertexConsumer out, int i, float kind, int color) {
			float x0 = boxes[i];
			float y0 = boxes[i + 1];
			float w = boxes[i + 2];
			float h = boxes[i + 3];
			float v = kind + Math.min(1f, Math.min(radius, Math.min(w, h) * 0.5f) / (h * 0.5f));
			float u = w / h * v;
			out.addVertexWith2DPose(pose, x0, y0).setUv(-u, -v).setColor(color);
			out.addVertexWith2DPose(pose, x0, y0 + h).setUv(-u, v).setColor(color);
			out.addVertexWith2DPose(pose, x0 + w, y0 + h).setUv(u, v).setColor(color);
			out.addVertexWith2DPose(pose, x0 + w, y0).setUv(u, -v).setColor(color);
		}

		@Override
		public TextureSetup textureSetup() {
			return TextureSetup.noTexture();
		}
	}

	/**
	 * Whether the pipeline compiles now. During a resource reload the new files can be
	 * visible before the shader cache has them; a failed compile is not cached, so this
	 * can be asked again later.
	 */
	static boolean compiles() {
		//? if >=26.3 {
		try {
			ensurePipeline();
			return com.mojang.blaze3d.systems.RenderSystem.getCompiledPipelineNullable(pipeline) != null;
		} catch (RuntimeException e) {
			return false;
		}
		//?} else {
		/*return true;*///?}
	}

	private static synchronized void ensurePipeline() {
		if (pipeline != null) {
			return;
		}
		pipeline = RenderPipeline.builder()
			.withLocation(Stray.id("pipeline/gui_round_rect"))
			.withVertexShader(Stray.id("core/gui_round_rect"))
			.withFragmentShader(Stray.id("core/gui_round_rect"))
			.withBindGroupLayout(BindGroupLayouts.PROJECTION)
			.withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS)
			.withVertexBinding(0, DefaultVertexFormat.POSITION_TEX_COLOR)
			.withPrimitiveTopology(PrimitiveTopology.QUADS)
			.withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
			.build();
	}

	public static int mix(int a, int b, float t) {
		t = Math.max(0f, Math.min(1f, t));
		int aa = (a >>> 24) & 0xFF;
		int ar = (a >> 16) & 0xFF;
		int ag = (a >> 8) & 0xFF;
		int ab = a & 0xFF;
		int ba = (b >>> 24) & 0xFF;
		int br = (b >> 16) & 0xFF;
		int bg = (b >> 8) & 0xFF;
		int bb = b & 0xFF;
		return (Math.round(aa + (ba - aa) * t) << 24) | (Math.round(ar + (br - ar) * t) << 16) | (Math.round(ag + (bg - ag) * t) << 8) | Math.round(ab + (bb - ab) * t);
	}
}
