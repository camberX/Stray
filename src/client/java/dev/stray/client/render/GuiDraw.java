package dev.stray.client.render;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import dev.stray.Stray;
import dev.stray.client.EditionGate;
import dev.stray.client.mixin.GuiGraphicsExtractorInvoker;
import dev.stray.client.ui.MenuFont;
import dev.stray.client.ui.SignatureMenu;
import dev.stray.client.ui.StrayScreen;
import dev.stray.client.ui.Theme;
import dev.stray.client.ui.UidText;
import dev.stray.client.visual.WorldTint;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.state.gui.GuiElementRenderState;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import org.joml.Matrix3x2f;

import java.util.Locale;
import java.util.Optional;
import java.util.function.BiConsumer;

public final class GuiDraw {
	private static final Identifier CIRCLE = Stray.id("textures/gui/circle.png");
	private static final Identifier CIRCLE_HOLE = Stray.id("textures/gui/circle_hole.png");
	private static final Identifier CIRCLE_RING = Stray.id("textures/gui/circle_ring.png");
	private static final Identifier STROKE = Stray.id("textures/gui/stroke.png");
	private static final int CIRCLE_TEX = 64;
	private static final int CIRCLE_HALF = 32;
	private static final int RING_TEX = 256;
	private static final int RING_HALF = 128;
	/** Texels from the outer edge that cover the ring stroke and its AA. */
	private static final int RING_BAND = 12;
	private static final int RING_POLE = 4;
	private static final int STROKE_TEX_W = 64;
	private static final int STROKE_TEX_H = 16;
	private static final int PICKER_STRIPS = 24;

	private GuiDraw() {
	}

	public static boolean scissor(GuiGraphicsExtractor graphics, float x, float y, float w, float h) {
		int x0 = Math.round(x);
		int y0 = Math.round(y);
		int x1 = Math.round(x + w);
		int y1 = Math.round(y + h);
		if (x1 <= x0 || y1 <= y0) {
			return false;
		}
		graphics.enableScissor(x0, y0, x1, y1);
		return true;
	}

	public static void disableScissor(GuiGraphicsExtractor graphics) {
		graphics.disableScissor();
	}

	public static void fill(GuiGraphicsExtractor graphics, float x, float y, float w, float h, int color) {
		if (w <= 0 || h <= 0 || (color >>> 24) == 0) {
			return;
		}
		if (menuSmooth()) {
			fillSmooth(graphics, x, y, w, h, color);
			return;
		}
		// Integer quads stay in one GUI batch. Pose scale on every rect is what
		// made a full HUD set hitch; menus still use the smooth path above.
		int x0 = (int) Math.floor(x);
		int y0 = (int) Math.floor(y);
		int x1 = Math.max(x0 + 1, (int) Math.ceil(x + w));
		int y1 = Math.max(y0 + 1, (int) Math.ceil(y + h));
		graphics.fill(x0, y0, x1, y1, fade(color));
	}

	/**
	 * Subpixel rects for world overlays (2D boxes, health bars). Integer
	 * {@link #fill} snaps to the GUI grid and looks stair-stepped on those.
	 */
	public static void fillSmooth(GuiGraphicsExtractor graphics, float x, float y, float w, float h, int color) {
		if (w <= 0 || h <= 0 || (color >>> 24) == 0) {
			return;
		}
		graphics.pose().pushMatrix();
		graphics.pose().translate(x, y);
		graphics.pose().scale(w, h);
		graphics.fill(0, 0, 1, 1, fade(color));
		graphics.pose().popMatrix();
	}

	private static boolean menuSmooth() {
		Minecraft client = Minecraft.getInstance();
		Screen screen = client == null ? null : client.gui.screen();
		return screen != null && (EditionGate.loadoutsScreen(screen)
			|| !(screen.isInGameUi() || screen instanceof StrayScreen || screen instanceof ChatScreen || screen instanceof AbstractContainerScreen));
	}

	/** 18px item well: 1px outline, flat fill. Rounded panels are too expensive per slot. */
	public static void well(GuiGraphicsExtractor graphics, float x, float y, float size, int fill, int outline) {
		if (size <= 2f) {
			return;
		}
		fill(graphics, x, y, size, size, outline);
		fill(graphics, x + 1f, y + 1f, size - 2f, size - 2f, fill);
	}

	public static void fillGradient(GuiGraphicsExtractor graphics, float x, float y, float w, float h, int top, int bottom) {
		if (w <= 0 || h <= 0) {
			return;
		}
		graphics.pose().pushMatrix();
		graphics.pose().translate(x, y);
		graphics.pose().scale(w, h);
		graphics.fillGradient(0, 0, 1, 1, fade(top), fade(bottom));
		graphics.pose().popMatrix();
	}

	/** HSV square as a handful of columns instead of one blit per pixel. */
	public static void hsvSquare(GuiGraphicsExtractor graphics, float x, float y, float w, float h, float hue) {
		int cols = Math.max(1, Math.min(PICKER_STRIPS, Math.round(w)));
		float cw = w / cols;
		for (int i = 0; i < cols; i++) {
			float sat = cols == 1 ? 1f : i / (float) (cols - 1);
			int top = 0xFF000000 | WorldTint.hsvToRgb(hue, sat, 1f);
			int bot = 0xFF000000 | WorldTint.hsvToRgb(hue, sat, 0f);
			fillGradient(graphics, x + i * cw, y, cw + 0.35f, h, top, bot);
		}
	}

	/** Alpha strip: checker + color, 24 columns instead of one blit per pixel. */
	public static void alphaBar(GuiGraphicsExtractor graphics, float x, float y, float w, float h, int rgb) {
		int cols = Math.max(1, Math.min(PICKER_STRIPS, Math.round(w)));
		float cw = w / cols;
		for (int i = 0; i < cols; i++) {
			float px = x + i * cw;
			fill(graphics, px, y, cw + 0.35f, h, (i & 1) == 0 ? 0xFFC8C8C8 : 0xFF8E8E8E);
			float a = cols == 1 ? 1f : i / (float) (cols - 1);
			fill(graphics, px, y, cw + 0.35f, h, Theme.withAlpha(rgb, Math.round(a * 255f)));
		}
	}

	public static void hueBar(GuiGraphicsExtractor graphics, float x, float y, float w, float h) {
		int cols = Math.max(1, Math.min(PICKER_STRIPS, Math.round(w)));
		float cw = w / cols;
		for (int i = 0; i < cols; i++) {
			float hue = cols == 1 ? 0f : (i / (float) (cols - 1)) * 360f;
			fill(graphics, x + i * cw, y, cw + 0.35f, h, 0xFF000000 | WorldTint.hsvToRgb(hue, 1f, 1f));
		}
	}

	public static void border(GuiGraphicsExtractor graphics, float x, float y, float w, float h, int color, float thickness) {
		fill(graphics, x, y, w, thickness, color);
		fill(graphics, x, y + h - thickness, w, thickness, color);
		fill(graphics, x, y + thickness, thickness, h - thickness * 2, color);
		fill(graphics, x + w - thickness, y + thickness, thickness, h - thickness * 2, color);
	}

	/** {@link #border} with subpixel edges. */
	static void borderSmooth(GuiGraphicsExtractor graphics, float x, float y, float w, float h, int color, float thickness) {
		fillSmooth(graphics, x, y, w, thickness, color);
		fillSmooth(graphics, x, y + h - thickness, w, thickness, color);
		fillSmooth(graphics, x, y + thickness, thickness, h - thickness * 2f, color);
		fillSmooth(graphics, x + w - thickness, y + thickness, thickness, h - thickness * 2f, color);
	}

	public static void circle(GuiGraphicsExtractor graphics, float cx, float cy, float radius, int color) {
		if (radius <= 0 || (color >>> 24) < 2 || sdfCircle(graphics, cx, cy, radius, color, 0)) {
			return;
		}
		if (radius <= 1.05f) {
			fill(graphics, cx - radius, cy - radius, radius * 2f, radius * 2f, color);
			return;
		}
		disc(graphics, cx, cy, radius, color);
	}

	/** Without {@code caps} the ends are cut flat, so a see-through line has no darker dots on them. */
	public static void polyline(GuiGraphicsExtractor graphics, float[] xy, int n, float width, int color, boolean caps) {
		if (n < 2 || width <= 0f || (color >>> 24) < 2) {
			return;
		}
		float half = width * 0.5f;
		// Unit normals per point: the average of the neighbouring segments' normals, lengthened
		// so the ribbon keeps its width through the bend (a miter, capped for sharp turns).
		float[] nx = new float[n];
		float[] ny = new float[n];
		for (int i = 0; i < n; i++) {
			float ax = 0f, ay = 0f;
			for (int s = Math.max(0, i - 1); s <= Math.min(i, n - 2); s++) {
				float dx = xy[s * 2 + 2] - xy[s * 2], dy = xy[s * 2 + 3] - xy[s * 2 + 1];
				float l = (float) Math.hypot(dx, dy);
				if (l > 1.0E-5f) {
					ax += -dy / l;
					ay += dx / l;
				}
			}
			float l = (float) Math.hypot(ax, ay);
			if (l < 1.0E-5f) {
				ax = 0f;
				ay = 1f;
				l = 1f;
			}
			ax /= l;
			ay /= l;
			// Miter length: 1 / cos(half the turn), from the segment normal against the averaged one.
			float m = 1f;
			if (i > 0) {
				float dx = xy[i * 2] - xy[i * 2 - 2], dy = xy[i * 2 + 1] - xy[i * 2 - 1];
				float sl = (float) Math.hypot(dx, dy);
				if (sl > 1.0E-5f) {
					float cos = (-dy / sl) * ax + (dx / sl) * ay;
					m = 1f / Math.max(0.5f, cos);
				}
			}
			nx[i] = ax * half * m;
			ny[i] = ay * half * m;
		}
		float minX = Float.MAX_VALUE, minY = Float.MAX_VALUE, maxX = -Float.MAX_VALUE, maxY = -Float.MAX_VALUE;
		for (int i = 0; i < n; i++) {
			minX = Math.min(minX, xy[i * 2] - Math.abs(nx[i]));
			maxX = Math.max(maxX, xy[i * 2] + Math.abs(nx[i]));
			minY = Math.min(minY, xy[i * 2 + 1] - Math.abs(ny[i]));
			maxY = Math.max(maxY, xy[i * 2 + 1] + Math.abs(ny[i]));
		}
		AbstractTexture tex = Minecraft.getInstance().getTextureManager().getTexture(STROKE);
		GpuTextureView view = view(tex);
		if (view != null) {
			Matrix3x2f pose = new Matrix3x2f(graphics.pose());
			ScreenRectangle scissor = graphics.scissorStack.peek();
			ScreenRectangle bounds = bounds(minX, minY, maxX, maxY, pose, scissor);
			if (bounds != null) {
				graphics.guiRenderState.addGuiElement(new Ribbon(RenderPipelines.GUI_TEXTURED,
					TextureSetup.singleTexture(view, tex.getSampler()), pose, xy.clone(), nx, ny, n, fade(color), scissor, bounds));
			}
		}
		if (caps) {
			dot(graphics, xy[0], xy[1], half, color);
			dot(graphics, xy[n * 2 - 2], xy[n * 2 - 1], half, color);
		}
	}

	private static GpuTextureView view(AbstractTexture texture) {
		return texture == null ? null : texture.getTextureView();
	}

	/** The rectangle in screen space, cut to {@code scissor}; null when nothing of it is left. */
	static ScreenRectangle bounds(int x, int y, int w, int h, Matrix3x2f pose, ScreenRectangle scissor) {
		ScreenRectangle bounds = new ScreenRectangle(x, y, w, h).transformMaxBounds(pose);
		return scissor == null ? bounds : scissor.intersection(bounds);
	}

	private static ScreenRectangle bounds(float minX, float minY, float maxX, float maxY, Matrix3x2f pose, ScreenRectangle scissor) {
		return bounds((int) Math.floor(minX), (int) Math.floor(minY), (int) Math.ceil(maxX - Math.floor(minX)) + 1,
			(int) Math.ceil(maxY - Math.floor(minY)) + 1, pose, scissor);
	}

	private record Ribbon(
		RenderPipeline pipeline,
		TextureSetup textureSetup,
		Matrix3x2f pose,
		float[] xy,
		float[] nx,
		float[] ny,
		int n,
		int color,
		ScreenRectangle scissorArea,
		ScreenRectangle bounds
	) implements GuiElementRenderState {
		@Override
		public void buildVertices(VertexConsumer out) {
			// Each quad as a blit lays one out: v = 0 on the side the normal points away from.
			for (int i = 0; i < n - 1; i++) {
				float ax = xy[i * 2], ay = xy[i * 2 + 1], bx = xy[i * 2 + 2], by = xy[i * 2 + 3];
				out.addVertexWith2DPose(pose, ax - nx[i], ay - ny[i]).setUv(0f, 0f).setColor(color);
				out.addVertexWith2DPose(pose, ax + nx[i], ay + ny[i]).setUv(0f, 1f).setColor(color);
				out.addVertexWith2DPose(pose, bx + nx[i + 1], by + ny[i + 1]).setUv(1f, 1f).setColor(color);
				out.addVertexWith2DPose(pose, bx - nx[i + 1], by - ny[i + 1]).setUv(1f, 0f).setColor(color);
			}
		}
	}

	/** Anti-aliased round-cap stroke, like a NanoVG line. */
	public static void stroke(GuiGraphicsExtractor graphics, float x0, float y0, float x1, float y1, float width, int color) {
		if (width <= 0f || (color >>> 24) < 2) {
			return;
		}
		float dx = x1 - x0;
		float dy = y1 - y0;
		float len = (float) Math.hypot(dx, dy);
		float half = width * 0.5f;
		if (len < 1.0E-4f) {
			dot(graphics, x0, y0, half, color);
			return;
		}
		graphics.pose().pushMatrix();
		graphics.pose().translate(x0, y0);
		graphics.pose().rotate((float) Math.atan2(dy, dx));
		blit(graphics, STROKE, 0f, -half, len, width, 0f, 0f, STROKE_TEX_W, STROKE_TEX_H, STROKE_TEX_W, STROKE_TEX_H, color);
		graphics.pose().popMatrix();
		dot(graphics, x0, y0, half, color);
		dot(graphics, x1, y1, half, color);
	}

	private static void dot(GuiGraphicsExtractor graphics, float cx, float cy, float radius, int color) {
		if (radius > 0f && (color >>> 24) >= 2 && !sdfCircle(graphics, cx, cy, radius, color, 0)) {
			disc(graphics, cx, cy, radius, color);
		}
	}

	private static void disc(GuiGraphicsExtractor graphics, float cx, float cy, float radius, int color) {
		blit(graphics, CIRCLE, cx - radius, cy - radius, radius * 2f, radius * 2f, 0f, 0f, CIRCLE_TEX, CIRCLE_TEX, CIRCLE_TEX, CIRCLE_TEX, color);
	}

	/** A quarter of the circle texture; u and v pick which one. */
	private static void corner(GuiGraphicsExtractor graphics, float x, float y, float radius, float u, float v, int color) {
		blit(graphics, CIRCLE, x, y, radius, radius, u, v, CIRCLE_HALF, CIRCLE_HALF, CIRCLE_TEX, CIRCLE_TEX, color);
	}

	private static void hole(GuiGraphicsExtractor graphics, float x, float y, float radius, float u, float v, int color) {
		if ((color >>> 24) >= 2) {
			blit(graphics, CIRCLE_HOLE, x, y, radius, radius, u, v, CIRCLE_HALF, CIRCLE_HALF, CIRCLE_TEX, CIRCLE_TEX, color);
		}
	}

	/** Made on first use, once Stray's shaders are there. */
	private static final class Pipelines {
		static final RenderPipeline CIRCLE_BLIT = RenderCompat.guiShader("gui_circle_blit");
		static final RenderPipeline SDF_CORNER = RenderCompat.guiShader("gui_sdf_corner");
		static final RenderPipeline COVER = RenderCompat.guiShader("gui_cover_blit");
	}

	/** One quad through one of Stray's own shaders; false when it can't be drawn. */
	static boolean shaderBlit(GuiGraphicsExtractor graphics, RenderPipeline pipeline, GpuTextureView view, FilterMode filter,
		float x, float y, float w, float h, float u0, float u1, float v0, float v1, int color) {
		if (view == null || !(graphics instanceof GuiGraphicsExtractorInvoker invoker)) {
			return false;
		}
		graphics.pose().pushMatrix();
		graphics.pose().translate(x, y);
		graphics.pose().scale(w, h);
		invoker.stray$innerBlit(pipeline, view, RenderSystem.getSamplerCache().getClampToEdge(filter), 0, 0, 1, 1, u0, u1, v0, v1, color);
		graphics.pose().popMatrix();
		return true;
	}

	private static GpuTextureView view(Identifier id) {
		return view(Minecraft.getInstance().getTextureManager().getTexture(id));
	}

	/** The four corner ears: left and right column, top and bottom row. */
	private static void holes(GuiGraphicsExtractor graphics, float left, float top, float right, float bottom, float r, int color) {
		hole(graphics, left, top, r, 0f, 0f, color);
		hole(graphics, right, top, r, CIRCLE_HALF, 0f, color);
		hole(graphics, left, bottom, r, 0f, CIRCLE_HALF, color);
		hole(graphics, right, bottom, r, CIRCLE_HALF, CIRCLE_HALF, color);
	}

	/**
	 * Several textured quads of one texture as a single GUI element, in {@code pose}'s space:
	 * (x0, y0, x1, y1, u0, v0, u1, v1) per quad, UVs 0..1. The game checks every new GUI element
	 * for overlap against the ones already placed, so many small blits (glyphs, shadow pieces)
	 * cost far more than one element carrying them all. Same pipeline and sampler as a blit.
	 */
	public static void quads(GuiGraphicsExtractor graphics, Identifier id, Matrix3x2f pose, float[] quads, int count, int color) {
		if (count <= 0 || id == null || (color >>> 24) == 0) {
			return;
		}
		AbstractTexture tex = Minecraft.getInstance().getTextureManager().getTexture(id);
		GpuTextureView view = view(tex);
		if (view == null) {
			return;
		}
		float minX = Float.MAX_VALUE, minY = Float.MAX_VALUE, maxX = -Float.MAX_VALUE, maxY = -Float.MAX_VALUE;
		for (int i = 0; i < count * 8; i += 8) {
			minX = Math.min(minX, quads[i]);
			minY = Math.min(minY, quads[i + 1]);
			maxX = Math.max(maxX, quads[i + 2]);
			maxY = Math.max(maxY, quads[i + 3]);
		}
		ScreenRectangle scissor = graphics.scissorStack.peek();
		ScreenRectangle bounds = bounds(minX, minY, maxX, maxY, pose, scissor);
		if (bounds != null) {
			graphics.guiRenderState.addGuiElement(new Quads(RenderPipelines.GUI_TEXTURED,
				TextureSetup.singleTexture(view, tex.getSampler()), pose, quads, count, fade(color), scissor, bounds));
		}
	}

	/**
	 * Many plain rectangles as a single GUI element, for the same reason as {@link #quads}:
	 * (x0, y0, x1, y1, colour at the top, colour at the bottom) per rectangle.
	 */
	public static void rects(GuiGraphicsExtractor graphics, int[] rects, int count) {
		if (count <= 0) {
			return;
		}
		int minX = Integer.MAX_VALUE, minY = Integer.MAX_VALUE, maxX = Integer.MIN_VALUE, maxY = Integer.MIN_VALUE;
		for (int i = 0; i < count * 6; i += 6) {
			minX = Math.min(minX, rects[i]);
			minY = Math.min(minY, rects[i + 1]);
			maxX = Math.max(maxX, rects[i + 2]);
			maxY = Math.max(maxY, rects[i + 3]);
		}
		Matrix3x2f pose = new Matrix3x2f(graphics.pose());
		ScreenRectangle scissor = graphics.scissorStack.peek();
		ScreenRectangle bounds = bounds(minX, minY, maxX - minX, maxY - minY, pose, scissor);
		if (bounds != null) {
			graphics.guiRenderState.addGuiElement(new Rects(RenderPipelines.GUI, TextureSetup.noTexture(), pose, rects, count, scissor, bounds));
		}
	}

	private record Rects(
		RenderPipeline pipeline,
		TextureSetup textureSetup,
		Matrix3x2f pose,
		int[] rects,
		int count,
		ScreenRectangle scissorArea,
		ScreenRectangle bounds
	) implements GuiElementRenderState {
		@Override
		public void buildVertices(VertexConsumer out) {
			for (int i = 0; i < count * 6; i += 6) {
				int x0 = rects[i], y0 = rects[i + 1], x1 = rects[i + 2], y1 = rects[i + 3];
				out.addVertexWith2DPose(pose, x0, y0).setColor(rects[i + 4]);
				out.addVertexWith2DPose(pose, x0, y1).setColor(rects[i + 5]);
				out.addVertexWith2DPose(pose, x1, y1).setColor(rects[i + 5]);
				out.addVertexWith2DPose(pose, x1, y0).setColor(rects[i + 4]);
			}
		}
	}

	private record Quads(
		RenderPipeline pipeline,
		TextureSetup textureSetup,
		Matrix3x2f pose,
		float[] quads,
		int count,
		int color,
		ScreenRectangle scissorArea,
		ScreenRectangle bounds
	) implements GuiElementRenderState {
		@Override
		public void buildVertices(VertexConsumer out) {
			for (int i = 0; i < count * 8; i += 8) {
				RoundRect.quad(out, pose, quads[i], quads[i + 1], quads[i + 2], quads[i + 3],
					quads[i + 4], quads[i + 5], quads[i + 6], quads[i + 7], color, color, color, color);
			}
		}
	}

	public static void blit(GuiGraphicsExtractor graphics, Identifier id, float x, float y, float w, float h, float u, float v, int regionW, int regionH, int texW, int texH) {
		blit(graphics, id, x, y, w, h, u, v, regionW, regionH, texW, texH, 0xFFFFFFFF);
	}

	public static void blit(
		GuiGraphicsExtractor graphics,
		Identifier id,
		float x,
		float y,
		float w,
		float h,
		float u,
		float v,
		int regionW,
		int regionH,
		int texW,
		int texH,
		int color
	) {
		blit(graphics, RenderPipelines.GUI_TEXTURED, id, x, y, w, h, u, v, regionW, regionH, texW, texH, color);
	}

	public static void blit(
		GuiGraphicsExtractor graphics,
		RenderPipeline pipeline,
		Identifier id,
		float x,
		float y,
		float w,
		float h,
		float u,
		float v,
		int regionW,
		int regionH,
		int texW,
		int texH,
		int color
	) {
		if (w <= 0 || h <= 0 || id == null || pipeline == null || (color >>> 24) == 0) {
			return;
		}
		graphics.pose().pushMatrix();
		graphics.pose().translate(x, y);
		graphics.pose().scale(w, h);
		graphics.blit(pipeline, id, 0, 0, u, v, 1, 1, regionW, regionH, texW, texH, fade(color));
		graphics.pose().popMatrix();
	}

	/**
	 * Blits a square texture then paints the four corner ears so the photo
	 * follows the same rounded silhouette as {@link #rounded}.
	 */
	public static void roundedBlit(
		GuiGraphicsExtractor graphics,
		Identifier id,
		float x,
		float y,
		float w,
		float h,
		float radius,
		int texSize,
		int earColor
	) {
		blit(graphics, id, x, y, w, h, 0f, 0f, texSize, texSize, texSize, texSize);
		float r = Math.min(radius, Math.min(w, h) / 2f);
		if (r >= 0.75f) {
			holes(graphics, x, y, x + w - r, y + h - r, r, earColor);
		}
	}

	/**
	 * An eighth of a 64 px skin from ({@code u}, 8) as a circle; the shader is told its place in the
	 * texture through the colour. False when the shader can't be used.
	 */
	private static boolean circleBlit(GuiGraphicsExtractor graphics, Identifier id, float x, float y, float size, float u) {
		if (!StrayShaders.ready() || size <= 0f) {
			return false;
		}
		float span = 8f / 64f;
		int eighth = Math.round(span * 255f);
		return shaderBlit(graphics, Pipelines.CIRCLE_BLIT, view(id), FilterMode.NEAREST, x, y, size, size, u / 64f, u / 64f + span, span, span + span,
			eighth << 24 | Math.round(u / 64f * 255f) << 16 | eighth << 8 | eighth);
	}

	/** A player's face with its hat layer, cut to a circle; {@code cover} hides the corners without shaders. */
	public static void face(GuiGraphicsExtractor graphics, Identifier skin, float x, float y, float size, int cover) {
		if (circleBlit(graphics, skin, x, y, size, 8f)) {
			circleBlit(graphics, skin, x, y, size, 40f);
			return;
		}
		blit(graphics, skin, x, y, size, size, 8f, 8f, 8, 8, 64, 64);
		blit(graphics, skin, x, y, size, size, 40f, 8f, 8, 8, 64, 64);
		float r = size * 0.5f;
		holes(graphics, x, y, x + r, y + r, r, cover);
	}

	public static void rounded(GuiGraphicsExtractor graphics, float x, float y, float w, float h, float radius, int color) {
		float r = Math.min(Math.max(0f, radius), Math.min(w, h) / 2f);
		if (r < 0.75f) {
			fillSmooth(graphics, x, y, w, h, color);
			return;
		}
		fillSmooth(graphics, x + r, y, w - r - r, h, color);
		fillSmooth(graphics, x, y + r, r, h - 2f * r, color);
		fillSmooth(graphics, x + w - r, y + r, r, h - 2f * r, color);
		corner(graphics, x, y, r, 0f, 0f, color);
		corner(graphics, x, y + h - r, r, 0f, CIRCLE_HALF, color);
		corner(graphics, x + w - r, y, r, CIRCLE_HALF, 0f, color);
		corner(graphics, x + w - r, y + h - r, r, CIRCLE_HALF, CIRCLE_HALF, color);
	}

	/** Control chrome: 256px AA corners so large menu radii stay smooth. */
	public static void roundedFine(GuiGraphicsExtractor graphics, float x, float y, float w, float h, float radius, int color) {
		if (w <= 0 || h <= 0 || (color >>> 24) == 0) {
			return;
		}
		float r = Math.min(Math.max(0f, radius), Math.min(w, h) / 2f);
		if (r < 0.75f) {
			fillSmooth(graphics, x, y, w, h, color);
			return;
		}
		// One GUI element with the shape computed per pixel. Three strips plus four corner
		// quads made seven, and every GUI element costs an overlap search against the
		// ones already in its layer; the HUD redraws these every frame.
		RoundRect.fill(graphics, x, y, w, h, r, color);
	}

	private static final Identifier WHITE = Stray.id("textures/gui/white.png");
	/** Added to u for 1px rings (outlines) in gui_sdf_corner. */
	private static final float RING_U = 4f;

	/**
	 * A circle's outline {@code pixels} screen pixels wide (1 to 8), drawn inward from
	 * {@code radius}, smooth at any size. Falls back to a plain outline without shaders.
	 */
	public static void ring(GuiGraphicsExtractor graphics, float cx, float cy, float radius, int pixels, int color) {
		if (radius <= 0f || (color >>> 24) == 0) {
			return;
		}
		int band = Mth.clamp(pixels, 1, 8);
		if (!sdfCircle(graphics, cx, cy, radius, color, band)) {
			roundedOutline(graphics, cx - radius, cy - radius, radius * 2f, radius * 2f, radius, color, band * pixel() / poseScale(graphics));
		}
	}

	/** Four shader corners make a smooth circle at any size. False when the shader can't be used. */
	private static boolean sdfCircle(GuiGraphicsExtractor graphics, float cx, float cy, float radius, int color, int band) {
		return sdfCorners(graphics, cx - radius, cy - radius, cx, cy, radius, color, band);
	}

	/** The four corners: left and right column, top and bottom row. */
	private static boolean sdfCorners(GuiGraphicsExtractor graphics, float left, float top, float right, float bottom, float radius, int color, int band) {
		return sdfCorner(graphics, left, top, radius, 0, color, band)
			&& sdfCorner(graphics, right, top, radius, 1, color, band)
			&& sdfCorner(graphics, right, bottom, radius, 2, color, band)
			&& sdfCorner(graphics, left, bottom, radius, 3, color, band);
	}

	/**
	 * One rounded corner computed per pixel in a shader (gui_sdf_corner), so it
	 * stays smooth at any radius and GUI scale. corner: 0 top-left, 1 top-right,
	 * 2 bottom-right, 3 bottom-left. band: 0 filled, n a ring n screen pixels wide.
	 */
	private static boolean sdfCorner(GuiGraphicsExtractor graphics, float x, float y, float radius, int corner, int color, int band) {
		if (!StrayShaders.ready()) {
			return false;
		}
		float s = band > 0 ? -1f : 1f;
		boolean left = corner == 0 || corner == 3;
		boolean top = corner < 2;
		// Rings are flagged by u >= 3 (see gui_sdf_corner.fsh), not by the sign of the
		// coordinates, which is ambiguous where they reach 0.
		float ring = RING_U * band;
		return shaderBlit(graphics, Pipelines.SDF_CORNER, view(WHITE), FilterMode.NEAREST, x, y, radius, radius,
			(left ? s : 0f) + ring, (left ? 0f : s) + ring, top ? s : 0f, top ? 0f : s, color);
	}

	/**
	 * Album art: supersampled and masked to a rounded square in the shader, so
	 * a 256px cover shrunk into a HUD stays smooth. Returns false if unavailable.
	 */
	public static boolean coverBlit(GuiGraphicsExtractor graphics, Identifier id, float x, float y, float size, float radius) {
		if (!StrayShaders.ready() || size <= 0f || id == null) {
			return false;
		}
		int r = Math.round(Mth.clamp(radius / size, 0f, 0.5f) * 255f);
		return shaderBlit(graphics, Pipelines.COVER, view(id), FilterMode.LINEAR, x, y, size, size, 0f, 1f, 0f, 1f, 0xFF000000 | (r << 16));
	}

	/** One screen pixel, in GUI units. */
	public static float pixel() {
		return (float) (1.0 / Math.max(1.0, guiScale()));
	}

	/** Screen pixels per GUI unit. */
	private static double guiScale() {
		Minecraft client = Minecraft.getInstance();
		return client == null || client.getWindow() == null ? 2.0 : client.getWindow().getGuiScale();
	}

	/**
	 * {x, y, w, h} moved onto whole screen pixels through the current pose, so a 1 pixel edge
	 * doesn't land between two pixels and smear over both (looks thicker on some sides at
	 * in-between menu sizes).
	 */
	public static float[] snap(GuiGraphicsExtractor graphics, float x, float y, float w, float h) {
		var pose = graphics.pose();
		float sx = pose.m00();
		float sy = pose.m11();
		if (Math.abs(pose.m01()) > 0.0001f || Math.abs(pose.m10()) > 0.0001f || sx <= 0f || sy <= 0f) {
			return new float[] {x, y, w, h};
		}
		float gs = 1f / pixel();
		float tx = pose.m20();
		float ty = pose.m21();
		float x0 = (Math.round((tx + x * sx) * gs) / gs - tx) / sx;
		float y0 = (Math.round((ty + y * sy) * gs) / gs - ty) / sy;
		float x1 = (Math.round((tx + (x + w) * sx) * gs) / gs - tx) / sx;
		float y1 = (Math.round((ty + (y + h) * sy) * gs) / gs - ty) / sy;
		return new float[] {x0, y0, Math.max(0f, x1 - x0), Math.max(0f, y1 - y0)};
	}

	/**
	 * A 1 screen-pixel rounded outline (a Hyprland border), with shader-drawn
	 * corners so it stays even and smooth instead of stepping.
	 */
	public static void hairline(GuiGraphicsExtractor graphics, float x, float y, float w, float h, float radius, int color) {
		if (w <= 0 || h <= 0 || (color >>> 24) == 0) {
			return;
		}
		float[] snapped = snap(graphics, x, y, w, h);
		x = snapped[0];
		y = snapped[1];
		w = snapped[2];
		h = snapped[3];
		if (w <= 0 || h <= 0) {
			return;
		}
		float px = pixel() / poseScale(graphics);
		float r = Math.min(Math.max(0f, radius), Math.min(w, h) / 2f);
		if (r < 0.75f) {
			borderSmooth(graphics, x, y, w, h, color, px);
			return;
		}
		if (!hairlines(graphics, new float[] {x, y, w, h}, 1, r, color)) {
			roundedOutline(graphics, x, y, w, h, radius, color, 1f);
		}
	}

	/** Four corners and four sides. */
	private static final int HAIRLINE_QUADS = 8;

	/**
	 * Hairlines around {@code count} boxes ({x, y, w, h} each, already {@link #snap}ped) as one GUI
	 * element: each element costs an overlap search against the ones before it, and a chest has up
	 * to 90 slots. False if the shader isn't there yet.
	 */
	private static boolean hairlines(GuiGraphicsExtractor graphics, float[] boxes, int count, float r, int color) {
		GpuTextureView view = StrayShaders.ready() ? view(WHITE) : null;
		if (view == null) {
			return false;
		}
		Matrix3x2f pose = new Matrix3x2f(graphics.pose());
		ScreenRectangle scissor = graphics.scissorStack.peek();
		ScreenRectangle bounds = boxBounds(boxes, count, pose, scissor);
		if (bounds == null) {
			return true;
		}
		float[] quads = new float[count * HAIRLINE_QUADS * 8];
		int n = 0;
		for (int i = 0; i < count * 4; i += 4) {
			float x0 = boxes[i];
			float y0 = boxes[i + 1];
			float x1 = x0 + boxes[i + 2];
			float y1 = y0 + boxes[i + 3];
			// Rings are flagged by u >= 3 (see gui_sdf_corner.fsh); the coordinates are -1 on the line.
			n = quad(quads, n, x0, y0, x0 + r, y0 + r, -1f, 0f, -1f, 0f);
			n = quad(quads, n, x1 - r, y0, x1, y0 + r, 0f, -1f, -1f, 0f);
			n = quad(quads, n, x1 - r, y1 - r, x1, y1, 0f, -1f, 0f, -1f);
			n = quad(quads, n, x0, y1 - r, x0 + r, y1, -1f, 0f, 0f, -1f);
			// Straight sides through the same shader: a radius-thick strip whose
			// outer edge is the 1px line, so no side can round away to nothing.
			if (x1 - x0 > 2f * r) {
				n = quad(quads, n, x0 + r, y0, x1 - r, y0 + r, 0f, 0f, -1f, 0f);
				n = quad(quads, n, x0 + r, y1 - r, x1 - r, y1, 0f, 0f, 0f, -1f);
			}
			if (y1 - y0 > 2f * r) {
				n = quad(quads, n, x1 - r, y0 + r, x1, y1 - r, 0f, -1f, 0f, 0f);
				n = quad(quads, n, x0, y0 + r, x0 + r, y1 - r, -1f, 0f, 0f, 0f);
			}
		}
		graphics.guiRenderState.addGuiElement(new Quads(Pipelines.SDF_CORNER,
			TextureSetup.singleTexture(view, RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST)), pose, quads, n / 8, color, scissor, bounds));
		return true;
	}

	private static int quad(float[] out, int n, float x0, float y0, float x1, float y1, float u0, float u1, float v0, float v1) {
		out[n] = x0;
		out[n + 1] = y0;
		out[n + 2] = x1;
		out[n + 3] = y1;
		out[n + 4] = u0 + RING_U;
		out[n + 5] = v0;
		out[n + 6] = u1 + RING_U;
		out[n + 7] = v1;
		return n + 8;
	}

	/** The area {@code count} boxes cover on screen, or null if the scissor hides them all. */
	static ScreenRectangle boxBounds(float[] boxes, int count, Matrix3x2f pose, ScreenRectangle scissor) {
		float minX = Float.MAX_VALUE, minY = Float.MAX_VALUE, maxX = -Float.MAX_VALUE, maxY = -Float.MAX_VALUE;
		for (int i = 0; i < count * 4; i += 4) {
			minX = Math.min(minX, boxes[i]);
			minY = Math.min(minY, boxes[i + 1]);
			maxX = Math.max(maxX, boxes[i] + boxes[i + 2]);
			maxY = Math.max(maxY, boxes[i + 1] + boxes[i + 3]);
		}
		int left = (int) Math.floor(minX);
		int top = (int) Math.floor(minY);
		return bounds(left, top, (int) Math.ceil(maxX) - left, (int) Math.ceil(maxY) - top, pose, scissor);
	}

	/** Many equal cards (chest slots) as two GUI elements: every fill, then every hairline. Boxes are {x, y, w, h} each. */
	public static void cards(GuiGraphicsExtractor graphics, float[] boxes, int count, float radius, int fill, int line) {
		if (count <= 0) {
			return;
		}
		float r = radius;
		for (int i = 0; i < count * 4; i += 4) {
			float[] s = snap(graphics, boxes[i], boxes[i + 1], boxes[i + 2], boxes[i + 3]);
			System.arraycopy(s, 0, boxes, i, 4);
			r = Math.min(r, Math.min(s[2], s[3]) / 2f);
		}
		if (r >= 0.75f && RoundRect.fills(graphics, boxes, count, r, fill) && hairlines(graphics, boxes, count, r, line)) {
			return;
		}
		for (int i = 0; i < count * 4; i += 4) {
			roundedFine(graphics, boxes[i], boxes[i + 1], boxes[i + 2], boxes[i + 3], radius, fill);
			hairline(graphics, boxes[i], boxes[i + 1], boxes[i + 2], boxes[i + 3], radius, line);
		}
	}

	/**
	 * Settings / subsetting popover: pane fill first, then a hairline stroke.
	 * Fill-first matters because the pane color is translucent — drawing the
	 * accent as a full underlay would tint the whole sheet.
	 */
	public static void sheet(GuiGraphicsExtractor graphics, float x, float y, float w, float h, float radius, int fill, int outline) {
		rounded(graphics, x, y, w, h, radius, fill);
		roundedOutline(graphics, x, y, w, h, radius, outline, 0.5f);
	}

	/**
	 * One texture for sides and corners so the rim keeps the same thickness and
	 * the same outer edge. Hard-filled sides against a filtered ring were what
	 * made every join step and every corner look thinner or thicker than the bar.
	 */
	public static void gradientRim(
		GuiGraphicsExtractor graphics,
		float x,
		float y,
		float w,
		float h,
		float radius,
		int high,
		int low
	) {
		if (w <= 0 || h <= 0 || ((high | low) & 0xFF000000) == 0) {
			return;
		}
		float r = Math.min(Math.max(0f, radius), Math.min(w, h) / 2f);
		int left = RoundRect.mix(high, low, 0.28f);
		int right = RoundRect.mix(high, low, 0.62f);
		float band = r < 0.75f ? Math.max(0.9f, Math.min(w, h) * 0.5f) : r * (float) RING_BAND / (float) RING_HALF;
		if (r < 0.75f) {
			fillSmooth(graphics, x, y, w, band, high);
			fillSmooth(graphics, x, y + h - band, w, band, low);
			fillSmooth(graphics, x, y, band, h, left);
			fillSmooth(graphics, x + w - band, y, band, h, right);
			return;
		}
		// Keep sides and corners from sharing coverage. Overlap was a 1px src-over
		// hit at each tangent, which showed up as a brighter dot. A half-framebuffer
		// pixel gap stays off the ring enough to avoid that without opening a nick.
		float seam = 0.5f / (float) Math.max(1.0, guiScale());
		float spanX = Math.max(0f, w - 2f * r - 2f * seam);
		float spanY = Math.max(0f, h - 2f * r - 2f * seam);
		float pole = RING_HALF - RING_POLE * 0.5f;
		ringPiece(graphics, x + r + seam, y, spanX, band, pole, 0f, RING_POLE, RING_BAND, high);
		ringPiece(graphics, x + r + seam, y + h - band, spanX, band, pole, RING_TEX - RING_BAND, RING_POLE, RING_BAND, low);
		ringPiece(graphics, x, y + r + seam, band, spanY, 0f, pole, RING_BAND, RING_POLE, left);
		ringPiece(graphics, x + w - band, y + r + seam, band, spanY, RING_TEX - RING_BAND, pole, RING_BAND, RING_POLE, right);
		ringPiece(graphics, x, y, r, r, 0f, 0f, RING_HALF, RING_HALF, high);
		ringPiece(graphics, x + w - r, y, r, r, RING_HALF, 0f, RING_HALF, RING_HALF, RoundRect.mix(high, low, 0.45f));
		ringPiece(graphics, x + w - r, y + h - r, r, r, RING_HALF, RING_HALF, RING_HALF, RING_HALF, low);
		ringPiece(graphics, x, y + h - r, r, r, 0f, RING_HALF, RING_HALF, RING_HALF, RoundRect.mix(high, low, 0.55f));
	}

	private static void ringPiece(
		GuiGraphicsExtractor graphics,
		float x,
		float y,
		float w,
		float h,
		float u,
		float v,
		int regionW,
		int regionH,
		int color
	) {
		if ((color >>> 24) >= 2) {
			blit(graphics, CIRCLE_RING, x, y, w, h, u, v, regionW, regionH, RING_TEX, RING_TEX, color);
		}
	}

	public static void roundedOutline(GuiGraphicsExtractor graphics, float x, float y, float w, float h, float radius, int color, float thickness) {
		if ((color & 0xFF000000) == 0 || w <= 0 || h <= 0) {
			return;
		}
		float r = Math.min(radius, Math.min(w, h) / 2f);
		if (r < 0.75f) {
			border(graphics, x, y, w, h, color, Math.max(0.5f, thickness));
			return;
		}
		gradientRim(graphics, x, y, w, h, r, color, color);
	}

	/**
	 * Fades every colour drawn while a menu animates in, out or between pages (uid? sets it
	 * around its drawing); 1 the rest of the time.
	 */
	public static float alphaScale = 1f;

	public static int fade(int color) {
		if (alphaScale >= 0.999f) {
			return color;
		}
		int a = Math.round((color >>> 24) * Math.max(0f, alphaScale));
		return (a << 24) | (color & 0xFFFFFF);
	}

	public static void text(GuiGraphicsExtractor graphics, Font font, String value, float x, float y, int color, boolean shadow) {
		graphics.text(font, value, Math.round(x), Math.round(y), fade(color), shadow);
	}

	public static void text(GuiGraphicsExtractor graphics, Font font, String value, float x, float y, float scale, int color, boolean shadow) {
		graphics.pose().pushMatrix();
		graphics.pose().translate(x, y);
		if (scale != 1.0f) {
			graphics.pose().scale(scale, scale);
		}
		graphics.text(font, value, 0, 0, fade(color), shadow);
		graphics.pose().popMatrix();
	}

	public static void text(GuiGraphicsExtractor graphics, Font font, Component value, float x, float y, int color, boolean shadow) {
		if (exactText() && !shadow && (color >>> 24) >= 4) {
			int family = MenuFont.panelFamily(value);
			if (family > 0) {
				// Stray: FreeType at the exact pixel size, every glyph 1:1 on screen pixels at any
				// menu scale (a shrunk baked glyph smears at 90 %).
				UidText.drawMid(graphics, family, value.getString(), x, y + TextMetrics.capMiddle(font, value.getStyle()), color, exactScale(graphics));
				return;
			}
		}
		component(graphics, font, MenuFont.crisp(value, poseScale(graphics)), Math.round(x), Math.round(y), color, shadow);
	}

	/**
	 * Vanilla's shadow sits a whole GUI pixel down and right, which is two to four screen pixels
	 * and reads as a smeared double next to thin Google Sans Flex. Stray's own fonts get a soft one-pixel
	 * shadow instead; anything else keeps the vanilla one.
	 */
	private static void component(GuiGraphicsExtractor graphics, Font font, Component value, int x, int y, int color, boolean shadow) {
		if (shadow && MenuFont.ttfPlain(value)) {
			float px = (float) (1.0 / exactScale(graphics));
			int alpha = Math.round(((color >>> 24) & 0xFF) * 0.6f);
			graphics.pose().pushMatrix();
			graphics.pose().translate(px, px);
			graphics.text(font, value, x, y, fade(alpha << 24), false);
			graphics.pose().popMatrix();
			shadow = false;
		}
		graphics.text(font, value, x, y, fade(color), shadow);
	}

	/** How much the current pose scales things, so text and hairlines can match real pixels. */
	public static float poseScale(GuiGraphicsExtractor graphics) {
		var pose = graphics.pose();
		float s = (float) Math.sqrt(pose.m00() * pose.m00() + pose.m01() * pose.m01());
		return s > 0.0001f ? s : 1f;
	}

	public static void text(GuiGraphicsExtractor graphics, Font font, Component value, float x, float y, float scale, int color, boolean shadow) {
		if (Math.abs(scale - 1.0f) < 0.001f) {
			text(graphics, font, value, x, y, color, shadow);
			return;
		}
		graphics.pose().pushMatrix();
		graphics.pose().translate(x, y);
		graphics.pose().scale(scale, scale);
		component(graphics, font, MenuFont.crisp(value, poseScale(graphics)), 0, 0, color, shadow);
		graphics.pose().popMatrix();
	}

	// Stray draws all its own text in one font: Google Sans Flex (MenuFont.shadow*), body, small and title.

	/** While set, {@link #menu} hands its text and x here instead of drawing (the menu's settings search). */
	public static BiConsumer<String, Float> recorder;

	public static void menu(GuiGraphicsExtractor graphics, Font font, String value, float x, float y, int color) {
		if (recorder != null) {
			recorder.accept(value, x);
			return;
		}
		// Inside the Expressive menu any shared row text is Roboto Flex at its size, never the
		// game-unit font (which would come out tiny at the menu's pixel scale).
		if ((color >>> 24) >= 8) {
			text(graphics, font, MenuFont.shadow(value), x, y, 1f, color, false);
		}
	}

	public static void small(GuiGraphicsExtractor graphics, Font font, String value, float x, float y, int color) {
		if ((color >>> 24) >= 8) {
			text(graphics, font, MenuFont.shadowSmall(value), x, y, 1f, color, false);
		}
	}

	public static void title(GuiGraphicsExtractor graphics, Font font, String value, float x, float y, int color) {
		if ((color >>> 24) >= 8) {
			text(graphics, font, MenuFont.shadowTitle(value), x, y, 1f, color, false);
		}
	}

	public static void brand(GuiGraphicsExtractor graphics, Font font, String value, float x, float y, int color) {
		title(graphics, font, value, x, y, color);
	}

	public static void hud(GuiGraphicsExtractor graphics, Font font, Component value, float x, float y, int color) {
		text(graphics, font, inter(value), x, y, 1f, color, false);
	}

	private static boolean symbolsOnly(String part) {
		boolean any = false;
		for (int i = 0; i < part.length(); ) {
			int cp = part.codePointAt(i);
			i += Character.charCount(cp);
			if (cp == ' ') {
				continue;
			}
			if (cp <= 0x7F || cp == 0xA7) {
				return false;
			}
			any = true;
		}
		return any;
	}

	/** HUD text in Google Sans Flex, on every part: scoreboard lines carry their own font on each part. */
	private static Component inter(Component value) {
		FontDescription inter = MenuFont.bodyLook().getFont();
		MutableComponent out = Component.empty();
		value.visit((style, part) -> {
			// Runs of symbols only (♲ ❤ ⏣ ...) were put in the game's font on purpose: the theme
			// fonts don't have them, and through their fallback they'd come out the wrong size.
			boolean symbols = FontDescription.DEFAULT.equals(style.getFont()) && symbolsOnly(part);
			out.append(Component.literal(part).withStyle(symbols ? style : style.withFont(inter)));
			return Optional.empty();
		}, Style.EMPTY);
		return MenuFont.realBold(out);
	}

	public static void icon(GuiGraphicsExtractor graphics, Font font, String glyph, float x, float y, int color) {
		icon(graphics, font, glyph, x, y, 1.0f, color);
	}

	public static void icon(GuiGraphicsExtractor graphics, Font font, String glyph, float x, float y, float scale, int color) {
		text(graphics, font, MenuFont.icon(glyph), x, y + 0.5f * scale, scale, color, false);
	}

	public static float middle(float y, float height) {
		if (SignatureMenu.drawing()) {
			// The Stray menu centres its font's real capitals, not a 9-tall vanilla line.
			return TextMetrics.centered(Minecraft.getInstance().font, MenuFont.shadow("H"), y, height);
		}
		return y + (height - 9.0f) * 0.5f;
	}

	public static int iconWidth(Font font, String glyph) {
		return font.width(MenuFont.icon(glyph));
	}

	public static float iconWidth(Font font, String glyph, float scale) {
		return iconWidth(font, glyph) * scale;
	}

	/** Text width in the current units: the Stray menu's FreeType text while it draws, else the font's. */
	public static float width(Font font, Component value) {
		if (exactText()) {
			int family = MenuFont.panelFamily(value);
			if (family > 0) {
				float units = SignatureMenu.drawing() ? SignatureMenu.scale() : exactUnits;
				return UidText.width(family, value.getString(), guiScale() * units);
			}
		}
		return font.width(value);
	}

	/**
	 * While above 0, another screen (the profile viewer) draws its text the Stray menu's way: with
	 * FreeType at the exact pixel size. The value is its view scale, menu units per GUI unit.
	 */
	public static float exactUnits;

	/** The Stray menu (or a screen that set {@link #exactUnits}) draws its text with FreeType at the exact pixel size. */
	private static boolean exactText() {
		return SignatureMenu.drawing() || exactUnits > 0f;
	}

	/** Screen pixels per pose unit right now: what exact-size text is rasterized for. */
	private static double exactScale(GuiGraphicsExtractor graphics) {
		return guiScale() * poseScale(graphics);
	}

	public static int menuWidth(Font font, String value) {
		return (int) Math.ceil(width(font, MenuFont.shadow(value)));
	}

	public static int smallWidth(Font font, String value) {
		return (int) Math.ceil(width(font, MenuFont.shadowSmall(value)));
	}

	public static int titleWidth(Font font, String value) {
		return (int) Math.ceil(width(font, MenuFont.shadowTitle(value)));
	}

	public static int brandWidth(Font font, String value) {
		return titleWidth(font, value);
	}

	public static String ellipsize(Font font, String value, float max, boolean small) {
		if (value == null || value.isEmpty()) {
			return "";
		}
		if ((small ? smallWidth(font, value) : menuWidth(font, value)) <= max) {
			return value;
		}
		int lo = 1;
		int hi = value.length();
		String best = "..";
		while (lo <= hi) {
			int mid = (lo + hi) >>> 1;
			String shown = value.substring(0, mid) + "..";
			if ((small ? smallWidth(font, shown) : menuWidth(font, shown)) <= max) {
				best = shown;
				lo = mid + 1;
			} else {
				hi = mid - 1;
			}
		}
		return best;
	}

	/** Width of {@link #hud} text: measured in the same font it draws in. */
	public static int hudWidth(Font font, Component value) {
		return font.width(inter(value));
	}

	public static boolean hovered(double mouseX, double mouseY, float x, float y, float w, float h) {
		return mouseX >= x && mouseX <= x + w && mouseY >= y && mouseY <= y + h;
	}

	public static String meters(double distance) {
		return String.format(Locale.ROOT, distance < 10 ? "%.1fm" : "%.0fm", distance);
	}

	public static void pill(GuiGraphicsExtractor graphics, float x, float y, float w, float h, int color) {
		rounded(graphics, x, y, w, h, h / 2f, color);
	}

	public static void hline(GuiGraphicsExtractor graphics, float x, float y, float w, int color) {
		fill(graphics, x, y, w, 1, color);
	}
}
