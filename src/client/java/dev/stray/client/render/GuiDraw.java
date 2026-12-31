package dev.stray.client.render;

import dev.stray.Stray;
import dev.stray.client.config.StrayConfig;
import dev.stray.client.ui.MenuFont;
import dev.stray.client.ui.StrayScreen;
import dev.stray.client.ui.Theme;
import dev.stray.client.visual.WorldTint;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;

import java.util.Locale;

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
			graphics.pose().pushMatrix();
			graphics.pose().translate(x, y);
			graphics.pose().scale(w, h);
			graphics.fill(0, 0, 1, 1, fade(color));
			graphics.pose().popMatrix();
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
		if (client == null) {
			return false;
		}
		Screen screen = client.gui.screen();
		if (screen == null) {
			return false;
		}
		if (dev.stray.client.EditionGate.loadoutsScreen(screen)) {
			return true;
		}
		if (screen.isInGameUi() || screen instanceof StrayScreen || screen instanceof ChatScreen || screen instanceof AbstractContainerScreen) {
			return false;
		}
		return true;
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
		int light = 0xFFC8C8C8;
		int dark = 0xFF8E8E8E;
		for (int i = 0; i < cols; i++) {
			float px = x + i * cw;
			int check = (i & 1) == 0 ? light : dark;
			fill(graphics, px, y, cw + 0.35f, h, check);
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

	public static void circle(GuiGraphicsExtractor graphics, float cx, float cy, float radius, int color) {
		if (radius <= 0 || (color >>> 24) < 2) {
			return;
		}
		if (sdfCorner(graphics, cx - radius, cy - radius, radius, 0, color, false)) {
			sdfCorner(graphics, cx, cy - radius, radius, 1, color, false);
			sdfCorner(graphics, cx, cy, radius, 2, color, false);
			sdfCorner(graphics, cx - radius, cy, radius, 3, color, false);
			return;
		}
		if (radius <= 1.05f) {
			fill(graphics, cx - radius, cy - radius, radius * 2f, radius * 2f, color);
			return;
		}
		float d = radius * 2f;
		graphics.pose().pushMatrix();
		graphics.pose().translate(cx - radius, cy - radius);
		graphics.pose().scale(d, d);
		graphics.blit(RenderPipelines.GUI_TEXTURED, CIRCLE, 0, 0, 0f, 0f, 1, 1, CIRCLE_TEX, CIRCLE_TEX, CIRCLE_TEX, CIRCLE_TEX, fade(color));
		graphics.pose().popMatrix();
	}

	/**
	 * An anti-aliased round-capped polyline as one GUI element: a ribbon with mitred joins through
	 * the stroke texture. Drawing it as a {@link #stroke} per segment put a stroke and two dots per
	 * segment into the GUI, each overlapping the last, so a wave cost over a thousand elements.
	 * {@code xy} holds {@code n} points (x, y, x, y, ...).
	 */
	public static void polyline(GuiGraphicsExtractor graphics, float[] xy, int n, float width, int color) {
		polyline(graphics, xy, n, width, color, true);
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
			if (i > 0) {
				float dx = xy[i * 2] - xy[i * 2 - 2], dy = xy[i * 2 + 1] - xy[i * 2 - 1];
				float l = (float) Math.hypot(dx, dy);
				if (l > 1.0E-5f) {
					ax += -dy / l;
					ay += dx / l;
				}
			}
			if (i < n - 1) {
				float dx = xy[i * 2 + 2] - xy[i * 2], dy = xy[i * 2 + 3] - xy[i * 2 + 1];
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
		net.minecraft.client.renderer.texture.AbstractTexture tex = Minecraft.getInstance().getTextureManager().getTexture(STROKE);
		com.mojang.renderpearl.api.textures.GpuTextureView view = tex == null ? null : tex.getTextureView();
		if (view != null) {
			org.joml.Matrix3x2f pose = new org.joml.Matrix3x2f(graphics.pose());
			net.minecraft.client.gui.navigation.ScreenRectangle scissor = graphics.scissorStack.peek();
			net.minecraft.client.gui.navigation.ScreenRectangle bounds = new net.minecraft.client.gui.navigation.ScreenRectangle(
				(int) Math.floor(minX), (int) Math.floor(minY), (int) Math.ceil(maxX - Math.floor(minX)) + 1, (int) Math.ceil(maxY - Math.floor(minY)) + 1).transformMaxBounds(pose);
			if (scissor != null) {
				bounds = scissor.intersection(bounds);
			}
			if (bounds != null) {
				graphics.guiRenderState.addGuiElement(new Ribbon(RenderPipelines.GUI_TEXTURED,
					net.minecraft.client.gui.render.TextureSetup.singleTexture(view, tex.getSampler()), pose, xy.clone(), nx, ny, n, fade(color), scissor, bounds));
			}
		}
		if (caps) {
			dot(graphics, xy[0], xy[1], half, color);
			dot(graphics, xy[n * 2 - 2], xy[n * 2 - 1], half, color);
		}
	}

	private record Ribbon(
		com.mojang.renderpearl.api.pipeline.RenderPipeline pipeline,
		net.minecraft.client.gui.render.TextureSetup textureSetup,
		org.joml.Matrix3x2f pose,
		float[] xy,
		float[] nx,
		float[] ny,
		int n,
		int color,
		net.minecraft.client.gui.navigation.ScreenRectangle scissorArea,
		net.minecraft.client.gui.navigation.ScreenRectangle bounds
	) implements net.minecraft.client.renderer.state.gui.GuiElementRenderState {
		@Override
		public void buildVertices(com.mojang.blaze3d.vertex.VertexConsumer out) {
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
		graphics.pose().translate(0f, -half);
		graphics.pose().scale(len, width);
		graphics.blit(
			RenderPipelines.GUI_TEXTURED,
			STROKE,
			0,
			0,
			0f,
			0f,
			1,
			1,
			STROKE_TEX_W,
			STROKE_TEX_H,
			STROKE_TEX_W,
			STROKE_TEX_H,
			fade(color)
		);
		graphics.pose().popMatrix();
		dot(graphics, x0, y0, half, color);
		dot(graphics, x1, y1, half, color);
	}

	private static void dot(GuiGraphicsExtractor graphics, float cx, float cy, float radius, int color) {
		if (radius <= 0f || (color >>> 24) < 2) {
			return;
		}
		// Four shader corners make a smooth circle at any size.
		if (sdfCorner(graphics, cx - radius, cy - radius, radius, 0, color, false)) {
			sdfCorner(graphics, cx, cy - radius, radius, 1, color, false);
			sdfCorner(graphics, cx, cy, radius, 2, color, false);
			sdfCorner(graphics, cx - radius, cy, radius, 3, color, false);
			return;
		}
		float d = radius * 2f;
		graphics.pose().pushMatrix();
		graphics.pose().translate(cx - radius, cy - radius);
		graphics.pose().scale(d, d);
		graphics.blit(RenderPipelines.GUI_TEXTURED, CIRCLE, 0, 0, 0f, 0f, 1, 1, CIRCLE_TEX, CIRCLE_TEX, CIRCLE_TEX, CIRCLE_TEX, fade(color));
		graphics.pose().popMatrix();
	}

	private static void corner(GuiGraphicsExtractor graphics, float x, float y, float radius, float u, float v, int color) {
		if (radius <= 0) {
			return;
		}
		graphics.pose().pushMatrix();
		graphics.pose().translate(x, y);
		graphics.pose().scale(radius, radius);
		graphics.blit(RenderPipelines.GUI_TEXTURED, CIRCLE, 0, 0, u, v, 1, 1, CIRCLE_HALF, CIRCLE_HALF, CIRCLE_TEX, CIRCLE_TEX, fade(color));
		graphics.pose().popMatrix();
	}

	private static void hole(GuiGraphicsExtractor graphics, float x, float y, float radius, float u, float v, int color) {
		if (radius <= 0 || (color >>> 24) < 2) {
			return;
		}
		graphics.pose().pushMatrix();
		graphics.pose().translate(x, y);
		graphics.pose().scale(radius, radius);
		graphics.blit(RenderPipelines.GUI_TEXTURED, CIRCLE_HOLE, 0, 0, u, v, 1, 1, CIRCLE_HALF, CIRCLE_HALF, CIRCLE_TEX, CIRCLE_TEX, fade(color));
		graphics.pose().popMatrix();
	}

	private static com.mojang.renderpearl.api.pipeline.RenderPipeline circleBlitPipeline;

	/**
	 * Blits a texture region masked to a circle in the shader, so nothing has to
	 * be painted over the corners afterwards.
	 */
	public static boolean circleBlit(
		GuiGraphicsExtractor graphics,
		Identifier id,
		float x,
		float y,
		float size,
		float u,
		float v,
		int regionW,
		int regionH,
		int texW,
		int texH
	) {
		if (!StrayShaders.ready()) {
			return false;
		}
		if (size <= 0f || id == null || !(graphics instanceof dev.stray.client.mixin.GuiGraphicsExtractorInvoker invoker)) {
			return false;
		}
		Minecraft client = Minecraft.getInstance();
		net.minecraft.client.renderer.texture.AbstractTexture texture = client.getTextureManager().getTexture(id);
		com.mojang.renderpearl.api.textures.GpuTextureView view = texture == null ? null : texture.getTextureView();
		if (view == null) {
			return false;
		}
		ensureCircleBlitPipeline();
		float u0 = u / texW;
		float u1 = (u + regionW) / texW;
		float v0 = v / texH;
		float v1 = (v + regionH) / texH;
		int r = Math.round(Mth.clamp(u0, 0f, 1f) * 255f);
		int g = Math.round(Mth.clamp(v0, 0f, 1f) * 255f);
		int b = Math.max(1, Math.round(Mth.clamp(u1 - u0, 0f, 1f) * 255f));
		int a = Math.max(1, Math.round(Mth.clamp(v1 - v0, 0f, 1f) * 255f));
		int packed = (a << 24) | (r << 16) | (g << 8) | b;
		com.mojang.renderpearl.api.textures.GpuSampler sampler = com.mojang.blaze3d.systems.RenderSystem.getSamplerCache()
			.getClampToEdge(com.mojang.renderpearl.api.textures.FilterMode.NEAREST);
		graphics.pose().pushMatrix();
		graphics.pose().translate(x, y);
		graphics.pose().scale(size, size);
		invoker.stray$innerBlit(circleBlitPipeline, view, sampler, 0, 0, 1, 1, u0, u1, v0, v1, packed);
		graphics.pose().popMatrix();
		return true;
	}

	private static synchronized void ensureCircleBlitPipeline() {
		if (circleBlitPipeline != null) {
			return;
		}
		Identifier shader = Stray.id("core/gui_circle_blit");
		circleBlitPipeline = RenderCompat.guiBlit(
			Stray.id("pipeline/gui_circle_blit"),
			shader,
			com.mojang.renderpearl.api.pipeline.BlendFunction.TRANSLUCENT
		).build();
	}

	public static void circleClip(GuiGraphicsExtractor graphics, float x, float y, float size, int cover) {
		float r = size * 0.5f;
		hole(graphics, x, y, r, 0f, 0f, cover);
		hole(graphics, x + r, y, r, CIRCLE_HALF, 0f, cover);
		hole(graphics, x, y + r, r, 0f, CIRCLE_HALF, cover);
		hole(graphics, x + r, y + r, r, CIRCLE_HALF, CIRCLE_HALF, cover);
	}

	/**
	 * Several textured quads of one texture as a single GUI element, in {@code pose}'s space:
	 * (x0, y0, x1, y1, u0, v0, u1, v1) per quad, UVs 0..1. The game checks every new GUI element
	 * for overlap against the ones already placed, so many small blits (glyphs, shadow pieces)
	 * cost far more than one element carrying them all. Same pipeline and sampler as a blit.
	 */
	public static void quads(GuiGraphicsExtractor graphics, Identifier id, org.joml.Matrix3x2f pose, float[] quads, int count, int color) {
		if (count <= 0 || id == null || (color >>> 24) == 0) {
			return;
		}
		net.minecraft.client.renderer.texture.AbstractTexture tex = Minecraft.getInstance().getTextureManager().getTexture(id);
		com.mojang.renderpearl.api.textures.GpuTextureView view = tex == null ? null : tex.getTextureView();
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
		net.minecraft.client.gui.navigation.ScreenRectangle scissor = graphics.scissorStack.peek();
		net.minecraft.client.gui.navigation.ScreenRectangle bounds = new net.minecraft.client.gui.navigation.ScreenRectangle(
			(int) Math.floor(minX), (int) Math.floor(minY), (int) Math.ceil(maxX - Math.floor(minX)) + 1, (int) Math.ceil(maxY - Math.floor(minY)) + 1).transformMaxBounds(pose);
		if (scissor != null) {
			bounds = scissor.intersection(bounds);
			if (bounds == null) {
				return;
			}
		}
		graphics.guiRenderState.addGuiElement(new Quads(RenderPipelines.GUI_TEXTURED,
			net.minecraft.client.gui.render.TextureSetup.singleTexture(view, tex.getSampler()), pose, quads, count, fade(color), scissor, bounds));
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
		org.joml.Matrix3x2f pose = new org.joml.Matrix3x2f(graphics.pose());
		net.minecraft.client.gui.navigation.ScreenRectangle scissor = graphics.scissorStack.peek();
		net.minecraft.client.gui.navigation.ScreenRectangle bounds =
			new net.minecraft.client.gui.navigation.ScreenRectangle(minX, minY, maxX - minX, maxY - minY).transformMaxBounds(pose);
		if (scissor != null) {
			bounds = scissor.intersection(bounds);
			if (bounds == null) {
				return;
			}
		}
		graphics.guiRenderState.addGuiElement(new Rects(RenderPipelines.GUI, net.minecraft.client.gui.render.TextureSetup.noTexture(), pose, rects, count, scissor, bounds));
	}

	private record Rects(
		com.mojang.renderpearl.api.pipeline.RenderPipeline pipeline,
		net.minecraft.client.gui.render.TextureSetup textureSetup,
		org.joml.Matrix3x2f pose,
		int[] rects,
		int count,
		net.minecraft.client.gui.navigation.ScreenRectangle scissorArea,
		net.minecraft.client.gui.navigation.ScreenRectangle bounds
	) implements net.minecraft.client.renderer.state.gui.GuiElementRenderState {
		@Override
		public void buildVertices(com.mojang.blaze3d.vertex.VertexConsumer out) {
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
		com.mojang.renderpearl.api.pipeline.RenderPipeline pipeline,
		net.minecraft.client.gui.render.TextureSetup textureSetup,
		org.joml.Matrix3x2f pose,
		float[] quads,
		int count,
		int color,
		net.minecraft.client.gui.navigation.ScreenRectangle scissorArea,
		net.minecraft.client.gui.navigation.ScreenRectangle bounds
	) implements net.minecraft.client.renderer.state.gui.GuiElementRenderState {
		@Override
		public void buildVertices(com.mojang.blaze3d.vertex.VertexConsumer out) {
			for (int i = 0; i < count * 8; i += 8) {
				float x0 = quads[i], y0 = quads[i + 1], x1 = quads[i + 2], y1 = quads[i + 3];
				float u0 = quads[i + 4], v0 = quads[i + 5], u1 = quads[i + 6], v1 = quads[i + 7];
				out.addVertexWith2DPose(pose, x0, y0).setUv(u0, v0).setColor(color);
				out.addVertexWith2DPose(pose, x0, y1).setUv(u0, v1).setColor(color);
				out.addVertexWith2DPose(pose, x1, y1).setUv(u1, v1).setColor(color);
				out.addVertexWith2DPose(pose, x1, y0).setUv(u1, v0).setColor(color);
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
		com.mojang.renderpearl.api.pipeline.RenderPipeline pipeline,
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
		paintRoundedEars(graphics, x, y, w, h, radius, earColor);
	}

	private static void paintRoundedEars(
		GuiGraphicsExtractor graphics,
		float x,
		float y,
		float w,
		float h,
		float radius,
		int color
	) {
		float r = Math.min(radius, Math.min(w, h) / 2f);
		if (r < 0.75f) {
			return;
		}
		hole(graphics, x, y, r, 0f, 0f, color);
		hole(graphics, x + w - r, y, r, CIRCLE_HALF, 0f, color);
		hole(graphics, x, y + h - r, r, 0f, CIRCLE_HALF, color);
		hole(graphics, x + w - r, y + h - r, r, CIRCLE_HALF, CIRCLE_HALF, color);
	}

	public static void rounded(GuiGraphicsExtractor graphics, float x, float y, float w, float h, float radius, int color) {
		roundedSides(graphics, x, y, w, h, radius, radius, color);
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
		RoundRect.fill(graphics, x, y, w, h, r, menuFade(color));
	}

	/**
	 * The Panels menu fades everything through alphaScale, shapes included; the other looks fade
	 * their rounded shapes in the colour they pass, so theirs are left as they are.
	 */
	private static int menuFade(int color) {
		return color;
	}

	private static final Identifier WHITE = Stray.id("textures/gui/white.png");
	private static com.mojang.renderpearl.api.pipeline.RenderPipeline sdfPipeline;
	/** Added to u for 1px rings (outlines) in gui_sdf_corner. */
	private static final float RING_U = 4f;

	/**
	 * One rounded corner computed per pixel in a shader (gui_sdf_corner), so it
	 * stays smooth at any radius and GUI scale. corner: 0 top-left, 1 top-right,
	 * 2 bottom-right, 3 bottom-left. ring draws a 1 screen-pixel outline instead.
	 */
	private static boolean sdfCorner(GuiGraphicsExtractor graphics, float x, float y, float radius, int corner, int color, boolean ring) {
		return sdfCorner(graphics, x, y, radius, corner, color, ring ? 1 : 0);
	}

	/**
	 * A circle's outline {@code pixels} screen pixels wide (1 to 8), drawn inward from
	 * {@code radius}, smooth at any size. Falls back to a plain outline without shaders.
	 */
	public static void ring(GuiGraphicsExtractor graphics, float cx, float cy, float radius, int pixels, int color) {
		if (radius <= 0f || (color >>> 24) == 0) {
			return;
		}
		int band = Mth.clamp(pixels, 1, 8);
		if (sdfCorner(graphics, cx - radius, cy - radius, radius, 0, color, band)) {
			sdfCorner(graphics, cx, cy - radius, radius, 1, color, band);
			sdfCorner(graphics, cx, cy, radius, 2, color, band);
			sdfCorner(graphics, cx - radius, cy, radius, 3, color, band);
			return;
		}
		roundedOutline(graphics, cx - radius, cy - radius, radius * 2f, radius * 2f, radius, color, band * pixel() / poseScale(graphics));
	}

	/** band: 0 filled, n a ring n screen pixels wide. */
	private static boolean sdfCorner(GuiGraphicsExtractor graphics, float x, float y, float radius, int corner, int color, int band) {
		boolean ring = band > 0;
		if (!StrayShaders.ready()) {
			return false;
		}
		if (!(graphics instanceof dev.stray.client.mixin.GuiGraphicsExtractorInvoker invoker)) {
			return false;
		}
		Minecraft client = Minecraft.getInstance();
		net.minecraft.client.renderer.texture.AbstractTexture texture = client.getTextureManager().getTexture(WHITE);
		com.mojang.renderpearl.api.textures.GpuTextureView view = texture == null ? null : texture.getTextureView();
		if (view == null) {
			return false;
		}
		ensureSdfPipeline();
		float s = ring ? -1f : 1f;
		float u0;
		float u1;
		float v0;
		float v1;
		switch (corner) {
			case 0 -> { u0 = s; u1 = 0f; v0 = s; v1 = 0f; }
			case 1 -> { u0 = 0f; u1 = s; v0 = s; v1 = 0f; }
			case 2 -> { u0 = 0f; u1 = s; v0 = 0f; v1 = s; }
			default -> { u0 = s; u1 = 0f; v0 = 0f; v1 = s; }
		}
		if (ring) {
			// Rings are flagged by u >= 3 (see gui_sdf_corner.fsh), not by the sign of the
			// coordinates, which is ambiguous where they reach 0.
			u0 += RING_U * band;
			u1 += RING_U * band;
		}
		com.mojang.renderpearl.api.textures.GpuSampler sampler = com.mojang.blaze3d.systems.RenderSystem.getSamplerCache()
			.getClampToEdge(com.mojang.renderpearl.api.textures.FilterMode.NEAREST);
		graphics.pose().pushMatrix();
		graphics.pose().translate(x, y);
		graphics.pose().scale(radius, radius);
		invoker.stray$innerBlit(sdfPipeline, view, sampler, 0, 0, 1, 1, u0, u1, v0, v1, color);
		graphics.pose().popMatrix();
		return true;
	}

	private static com.mojang.renderpearl.api.pipeline.RenderPipeline coverPipeline;

	/**
	 * Album art: supersampled and masked to a rounded square in the shader, so
	 * a 256px cover shrunk into a HUD stays smooth. Returns false if unavailable.
	 */
	public static boolean coverBlit(GuiGraphicsExtractor graphics, Identifier id, float x, float y, float size, float radius) {
		if (!StrayShaders.ready()) {
			return false;
		}
		if (size <= 0f || id == null || !(graphics instanceof dev.stray.client.mixin.GuiGraphicsExtractorInvoker invoker)) {
			return false;
		}
		Minecraft client = Minecraft.getInstance();
		net.minecraft.client.renderer.texture.AbstractTexture texture = client.getTextureManager().getTexture(id);
		com.mojang.renderpearl.api.textures.GpuTextureView view = texture == null ? null : texture.getTextureView();
		if (view == null) {
			return false;
		}
		ensureCoverPipeline();
		int r = Math.round(Mth.clamp(radius / size, 0f, 0.5f) * 255f);
		int color = 0xFF000000 | (r << 16);
		com.mojang.renderpearl.api.textures.GpuSampler sampler = com.mojang.blaze3d.systems.RenderSystem.getSamplerCache()
			.getClampToEdge(com.mojang.renderpearl.api.textures.FilterMode.LINEAR);
		graphics.pose().pushMatrix();
		graphics.pose().translate(x, y);
		graphics.pose().scale(size, size);
		invoker.stray$innerBlit(coverPipeline, view, sampler, 0, 0, 1, 1, 0f, 1f, 0f, 1f, color);
		graphics.pose().popMatrix();
		return true;
	}

	private static synchronized void ensureCoverPipeline() {
		if (coverPipeline != null) {
			return;
		}
		Identifier shader = Stray.id("core/gui_cover_blit");
		coverPipeline = RenderCompat.guiBlit(Stray.id("pipeline/gui_cover_blit"), shader, com.mojang.renderpearl.api.pipeline.BlendFunction.TRANSLUCENT).build();
	}

	private static synchronized void ensureSdfPipeline() {
		if (sdfPipeline != null) {
			return;
		}
		Identifier shader = Stray.id("core/gui_sdf_corner");
		sdfPipeline = RenderCompat.guiBlit(Stray.id("pipeline/gui_sdf_corner"), shader, com.mojang.renderpearl.api.pipeline.BlendFunction.TRANSLUCENT).build();
	}

	/** One screen pixel, in GUI units. */
	public static float pixel() {
		Minecraft client = Minecraft.getInstance();
		double scale = client == null || client.getWindow() == null ? 2.0 : client.getWindow().getGuiScale();
		return (float) (1.0 / Math.max(1.0, scale));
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
			fillSmooth(graphics, x, y, w, px, color);
			fillSmooth(graphics, x, y + h - px, w, px, color);
			fillSmooth(graphics, x, y + px, px, h - 2f * px, color);
			fillSmooth(graphics, x + w - px, y + px, px, h - 2f * px, color);
			return;
		}
		color = menuFade(color);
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
	static boolean hairlines(GuiGraphicsExtractor graphics, float[] boxes, int count, float r, int color) {
		if (!StrayShaders.ready()) {
			return false;
		}
		net.minecraft.client.renderer.texture.AbstractTexture texture = Minecraft.getInstance().getTextureManager().getTexture(WHITE);
		com.mojang.renderpearl.api.textures.GpuTextureView view = texture == null ? null : texture.getTextureView();
		if (view == null) {
			return false;
		}
		org.joml.Matrix3x2f pose = new org.joml.Matrix3x2f(graphics.pose());
		net.minecraft.client.gui.navigation.ScreenRectangle scissor = graphics.scissorStack.peek();
		net.minecraft.client.gui.navigation.ScreenRectangle bounds = boxBounds(boxes, count, pose, scissor);
		if (bounds == null) {
			return true;
		}
		ensureSdfPipeline();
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
		com.mojang.renderpearl.api.textures.GpuSampler sampler = com.mojang.blaze3d.systems.RenderSystem.getSamplerCache()
			.getClampToEdge(com.mojang.renderpearl.api.textures.FilterMode.NEAREST);
		graphics.guiRenderState.addGuiElement(new Hairlines(sdfPipeline,
			net.minecraft.client.gui.render.TextureSetup.singleTexture(view, sampler), pose, quads, n, color, scissor, bounds));
		return true;
	}

	private static int quad(float[] out, int n, float x0, float y0, float x1, float y1, float u0, float u1, float v0, float v1) {
		out[n] = x0;
		out[n + 1] = y0;
		out[n + 2] = x1;
		out[n + 3] = y1;
		out[n + 4] = u0 + RING_U;
		out[n + 5] = u1 + RING_U;
		out[n + 6] = v0;
		out[n + 7] = v1;
		return n + 8;
	}

	/** The area {@code count} boxes cover on screen, or null if the scissor hides them all. */
	static net.minecraft.client.gui.navigation.ScreenRectangle boxBounds(float[] boxes, int count, org.joml.Matrix3x2f pose,
		net.minecraft.client.gui.navigation.ScreenRectangle scissor) {
		float minX = Float.MAX_VALUE, minY = Float.MAX_VALUE, maxX = -Float.MAX_VALUE, maxY = -Float.MAX_VALUE;
		for (int i = 0; i < count * 4; i += 4) {
			minX = Math.min(minX, boxes[i]);
			minY = Math.min(minY, boxes[i + 1]);
			maxX = Math.max(maxX, boxes[i] + boxes[i + 2]);
			maxY = Math.max(maxY, boxes[i + 1] + boxes[i + 3]);
		}
		int left = (int) Math.floor(minX);
		int top = (int) Math.floor(minY);
		net.minecraft.client.gui.navigation.ScreenRectangle bounds = new net.minecraft.client.gui.navigation.ScreenRectangle(left, top,
			(int) Math.ceil(maxX) - left, (int) Math.ceil(maxY) - top).transformMaxBounds(pose);
		return scissor == null ? bounds : scissor.intersection(bounds);
	}

	private record Hairlines(
		com.mojang.renderpearl.api.pipeline.RenderPipeline pipeline,
		net.minecraft.client.gui.render.TextureSetup textureSetup,
		org.joml.Matrix3x2f pose,
		float[] quads,
		int length,
		int color,
		net.minecraft.client.gui.navigation.ScreenRectangle scissorArea,
		net.minecraft.client.gui.navigation.ScreenRectangle bounds
	) implements net.minecraft.client.renderer.state.gui.GuiElementRenderState {
		@Override
		public void buildVertices(com.mojang.blaze3d.vertex.VertexConsumer out) {
			for (int i = 0; i < length; i += 8) {
				float x0 = quads[i], y0 = quads[i + 1], x1 = quads[i + 2], y1 = quads[i + 3];
				float u0 = quads[i + 4], u1 = quads[i + 5], v0 = quads[i + 6], v1 = quads[i + 7];
				out.addVertexWith2DPose(pose, x0, y0).setUv(u0, v0).setColor(color);
				out.addVertexWith2DPose(pose, x0, y1).setUv(u0, v1).setColor(color);
				out.addVertexWith2DPose(pose, x1, y1).setUv(u1, v1).setColor(color);
				out.addVertexWith2DPose(pose, x1, y0).setUv(u1, v0).setColor(color);
			}
		}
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

	public static void roundedSides(
		GuiGraphicsExtractor graphics,
		float x,
		float y,
		float w,
		float h,
		float leftRadius,
		float rightRadius,
		int color
	) {
		if (w <= 0 || h <= 0 || (color >>> 24) == 0) {
			return;
		}
		float max = Math.min(w, h) / 2f;
		float l = Math.min(Math.max(0f, leftRadius), max);
		float r = Math.min(Math.max(0f, rightRadius), max);
		if (l < 0.75f && r < 0.75f) {
			fillSmooth(graphics, x, y, w, h, color);
			return;
		}
		fillSmooth(graphics, x + l, y, w - l - r, h, color);
		fillSmooth(graphics, x, y + l, l, h - 2f * l, color);
		fillSmooth(graphics, x + w - r, y + r, r, h - 2f * r, color);
		if (l >= 0.75f) {
			corner(graphics, x, y, l, 0f, 0f, color);
			corner(graphics, x, y + h - l, l, 0f, CIRCLE_HALF, color);
		} else if (l > 0f) {
			fillSmooth(graphics, x, y, l, l, color);
			fillSmooth(graphics, x, y + h - l, l, l, color);
		}
		if (r >= 0.75f) {
			corner(graphics, x + w - r, y, r, CIRCLE_HALF, 0f, color);
			corner(graphics, x + w - r, y + h - r, r, CIRCLE_HALF, CIRCLE_HALF, color);
		} else if (r > 0f) {
			fillSmooth(graphics, x + w - r, y, r, r, color);
			fillSmooth(graphics, x + w - r, y + h - r, r, r, color);
		}
	}

	public static void roundLeft(GuiGraphicsExtractor graphics, float x, float y, float w, float h, float radius, int color) {
		float r = Math.min(radius, Math.min(w, h) / 2f);
		fillSmooth(graphics, x + r, y, w - r, h, color);
		fillSmooth(graphics, x, y + r, r, h - 2f * r, color);
		corner(graphics, x, y, r, 0f, 0f, color);
		corner(graphics, x, y + h - r, r, 0f, CIRCLE_HALF, color);
	}

	public static void panel(GuiGraphicsExtractor graphics, float x, float y, float w, float h, float radius, int fill, int outline) {
		panel(graphics, x, y, w, h, radius, fill, outline, 0);
	}

	public static void panel(GuiGraphicsExtractor graphics, float x, float y, float w, float h, float radius, int fill, int outline, int accent) {
		panel(graphics, x, y, w, h, radius, fill, outline, accent, false);
	}

	public static void panel(
		GuiGraphicsExtractor graphics,
		float x,
		float y,
		float w,
		float h,
		float radius,
		int fill,
		int outline,
		int accent,
		boolean accentRight
	) {
		if (StrayConfig.get().guiDesignControl()) {
			GuiDraw.roundedFine(graphics, x, y, w, h, radius, fill);
			return;
		}
		rounded(graphics, x, y, w, h, radius, outline);
		rounded(graphics, x + 1, y + 1, w - 2, h - 2, Math.max(0.5f, radius - 1f), fill);
		if ((accent & 0xFF000000) != 0) {
			if (accentRight) {
				accentRight(graphics, x, y, w, h, radius, 3f, accent);
			} else {
				accentLeft(graphics, x, y, h, radius, 3f, accent);
			}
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
		ringOutline(graphics, x, y, w, h, radius, high, low);
	}

	private static int mixArgb(int from, int to, float t) {
		t = Math.max(0f, Math.min(1f, t));
		int a = Math.round(((from >>> 24) & 0xFF) + ((((to >>> 24) & 0xFF) - ((from >>> 24) & 0xFF)) * t));
		int r = Math.round(((from >> 16) & 0xFF) + ((((to >> 16) & 0xFF) - ((from >> 16) & 0xFF)) * t));
		int g = Math.round(((from >> 8) & 0xFF) + ((((to >> 8) & 0xFF) - ((from >> 8) & 0xFF)) * t));
		int b = Math.round((from & 0xFF) + (((to & 0xFF) - (from & 0xFF)) * t));
		return (a << 24) | (r << 16) | (g << 8) | b;
	}

	/**
	 * One texture for sides and corners so the rim keeps the same thickness and
	 * the same outer edge. Hard-filled sides against a filtered ring were what
	 * made every join step and every corner look thinner or thicker than the bar.
	 */
	private static void ringOutline(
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
		int left = mixArgb(high, low, 0.28f);
		int right = mixArgb(high, low, 0.62f);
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
		float seam = 0.5f / (float) Math.max(1.0, Minecraft.getInstance().getWindow().getGuiScale());
		float spanX = Math.max(0f, w - 2f * r - 2f * seam);
		float spanY = Math.max(0f, h - 2f * r - 2f * seam);
		float pole = RING_HALF - RING_POLE * 0.5f;
		ringPiece(graphics, x + r + seam, y, spanX, band, pole, 0f, RING_POLE, RING_BAND, high);
		ringPiece(graphics, x + r + seam, y + h - band, spanX, band, pole, RING_TEX - RING_BAND, RING_POLE, RING_BAND, low);
		ringPiece(graphics, x, y + r + seam, band, spanY, 0f, pole, RING_BAND, RING_POLE, left);
		ringPiece(graphics, x + w - band, y + r + seam, band, spanY, RING_TEX - RING_BAND, pole, RING_BAND, RING_POLE, right);
		ringPiece(graphics, x, y, r, r, 0f, 0f, RING_HALF, RING_HALF, high);
		ringPiece(graphics, x + w - r, y, r, r, RING_HALF, 0f, RING_HALF, RING_HALF, mixArgb(high, low, 0.45f));
		ringPiece(graphics, x + w - r, y + h - r, r, r, RING_HALF, RING_HALF, RING_HALF, RING_HALF, low);
		ringPiece(graphics, x, y + h - r, r, r, 0f, RING_HALF, RING_HALF, RING_HALF, mixArgb(high, low, 0.55f));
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
		if (w <= 0 || h <= 0 || (color >>> 24) < 2) {
			return;
		}
		graphics.pose().pushMatrix();
		graphics.pose().translate(x, y);
		graphics.pose().scale(w, h);
		graphics.blit(
			RenderPipelines.GUI_TEXTURED,
			CIRCLE_RING,
			0,
			0,
			u,
			v,
			1,
			1,
			regionW,
			regionH,
			RING_TEX,
			RING_TEX,
			fade(color)
		);
		graphics.pose().popMatrix();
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
		ringOutline(graphics, x, y, w, h, r, color, color);
	}

	/**
	 * Vertical left rail of the panel's full height. The outer edge follows the
	 * rounded silhouette; nothing is drawn along the top or bottom edges.
	 */
	public static void accentLeft(
		GuiGraphicsExtractor graphics,
		float x,
		float y,
		float h,
		float radius,
		float thickness,
		int accent
	) {
		float t = Math.max(1.5f, thickness);
		float r = Math.min(radius, h * 0.5f);
		if (r < 0.75f) {
			fill(graphics, x, y, t, h, accent);
			return;
		}
		// Keep the strip narrower than the radius so the rail never runs onto the top/bottom.
		float strip = Math.min(t, Math.max(1f, r - 0.35f));
		float mid = h - 2f * r;
		if (mid > 0.5f) {
			fill(graphics, x, y + r, strip, mid, accent);
		}
		cornerBand(graphics, x, y, r, strip, 0f, 0f, accent);
		cornerBand(graphics, x, y + h - r, r, strip, 0f, CIRCLE_HALF, accent);
	}

	/**
	 * Vertical right rail of the panel's full height. Mirrors {@link #accentLeft} so a HUD
	 * pane on the right edge can keep its rail against the screen.
	 */
	public static void accentRight(
		GuiGraphicsExtractor graphics,
		float x,
		float y,
		float w,
		float h,
		float radius,
		float thickness,
		int accent
	) {
		float t = Math.max(1.5f, thickness);
		float r = Math.min(radius, h * 0.5f);
		if (r < 0.75f) {
			fill(graphics, x + w - t, y, t, h, accent);
			return;
		}
		float strip = Math.min(t, Math.max(1f, r - 0.35f));
		float mid = h - 2f * r;
		if (mid > 0.5f) {
			fill(graphics, x + w - strip, y + r, strip, mid, accent);
		}
		int regionU = Math.max(1, Math.round((strip / r) * CIRCLE_HALF));
		float u = CIRCLE_TEX - regionU;
		cornerBand(graphics, x + w - strip, y, r, strip, u, 0f, accent);
		cornerBand(graphics, x + w - strip, y + h - r, r, strip, u, CIRCLE_HALF, accent);
	}

	/** Left {@code thickness} pixels of a quarter-circle so the rail follows the arc without wrapping. */
	private static void cornerBand(
		GuiGraphicsExtractor graphics,
		float x,
		float y,
		float radius,
		float thickness,
		float u,
		float v,
		int color
	) {
		if (radius <= 0 || thickness <= 0) {
			return;
		}
		graphics.pose().pushMatrix();
		graphics.pose().translate(x, y);
		graphics.pose().scale(thickness, radius);
		int regionU = Math.max(1, Math.round((thickness / radius) * CIRCLE_HALF));
		graphics.blit(
			RenderPipelines.GUI_TEXTURED,
			CIRCLE,
			0,
			0,
			u,
			v,
			1,
			1,
			regionU,
			CIRCLE_HALF,
			CIRCLE_TEX,
			CIRCLE_TEX,
			fade(color)
		);
		graphics.pose().popMatrix();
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
				dev.stray.client.ui.UidText.drawMid(graphics, family, value.getString(), x, y + TextMetrics.capMiddle(font, value.getStyle()), color, exactScale(graphics));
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
			Minecraft client = Minecraft.getInstance();
			double gui = client.getWindow() == null ? 2.0 : client.getWindow().getGuiScale();
			float px = (float) (1.0 / (gui * poseScale(graphics)));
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
	public static java.util.function.BiConsumer<String, Float> recorder;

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

	public static void brandSmall(GuiGraphicsExtractor graphics, Font font, String value, float x, float y, int color) {
		menu(graphics, font, value, x, y, color);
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
		net.minecraft.network.chat.FontDescription inter = MenuFont.bodyLook().getFont();
		net.minecraft.network.chat.MutableComponent out = Component.empty();
		value.visit((style, part) -> {
			// Runs of symbols only (♲ ❤ ⏣ ...) were put in the game's font on purpose: the theme
			// fonts don't have them, and through their fallback they'd come out the wrong size.
			boolean symbols = net.minecraft.network.chat.FontDescription.DEFAULT.equals(style.getFont()) && symbolsOnly(part);
			out.append(Component.literal(part).withStyle(symbols ? style : style.withFont(inter)));
			return java.util.Optional.empty();
		}, net.minecraft.network.chat.Style.EMPTY);
		return MenuFont.realBold(out);
	}

	public static void icon(GuiGraphicsExtractor graphics, Font font, String glyph, float x, float y, int color) {
		icon(graphics, font, glyph, x, y, 1.0f, color);
	}

	public static void icon(GuiGraphicsExtractor graphics, Font font, String glyph, float x, float y, float scale, int color) {
		text(graphics, font, MenuFont.icon(glyph), x, y + 0.5f * scale, scale, color, false);
	}

	public static float middle(float y, float height) {
		if (dev.stray.client.ui.SignatureMenu.drawing()) {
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
				Minecraft client = Minecraft.getInstance();
				double gui = client.getWindow() == null ? 2.0 : client.getWindow().getGuiScale();
				float units = dev.stray.client.ui.SignatureMenu.drawing() ? dev.stray.client.ui.SignatureMenu.scale() : exactUnits;
				return dev.stray.client.ui.UidText.width(family, value.getString(), gui * units);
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
		return dev.stray.client.ui.SignatureMenu.drawing() || exactUnits > 0f;
	}

	/** Screen pixels per pose unit right now: what exact-size text is rasterized for. */
	private static double exactScale(GuiGraphicsExtractor graphics) {
		Minecraft client = Minecraft.getInstance();
		double gui = client.getWindow() == null ? 2.0 : client.getWindow().getGuiScale();
		return gui * poseScale(graphics);
	}

	public static int menuWidth(Font font, String value) {
		if (exactText()) {
			return (int) Math.ceil(width(font, MenuFont.shadow(value)));
		}
		return font.width(MenuFont.shadow(value));
	}

	public static int smallWidth(Font font, String value) {
		if (exactText()) {
			return (int) Math.ceil(width(font, MenuFont.shadowSmall(value)));
		}
		return font.width(MenuFont.shadowSmall(value));
	}

	public static int titleWidth(Font font, String value) {
		if (exactText()) {
			return (int) Math.ceil(width(font, MenuFont.shadowTitle(value)));
		}
		return font.width(MenuFont.shadowTitle(value));
	}

	public static int brandWidth(Font font, String value) {
		return titleWidth(font, value);
	}

	public static String ellipsize(Font font, String value, float max, boolean small) {
		if (value == null || value.isEmpty()) {
			return "";
		}
		return ellipsizeUncached(font, value, max, small);
	}

	private static String ellipsizeUncached(Font font, String value, float max, boolean small) {
		int full = small ? smallWidth(font, value) : menuWidth(font, value);
		if (full <= max) {
			return value;
		}
		int lo = 1;
		int hi = value.length();
		String best = "..";
		while (lo <= hi) {
			int mid = (lo + hi) >>> 1;
			String shown = value.substring(0, mid) + "..";
			int width = small ? smallWidth(font, shown) : menuWidth(font, shown);
			if (width <= max) {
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

	public static String compass(float deltaYaw) {
		float wrapped = wrapDegrees(deltaYaw);
		float abs = Math.abs(wrapped);
		if (abs < 18) {
			return "ahead";
		}
		if (abs > 162) {
			return "behind";
		}
		return wrapped < 0 ? "left" : "right";
	}

	public static String meters(double distance) {
		if (distance < 10) {
			return String.format(Locale.ROOT, "%.1fm", distance);
		}
		return String.format(Locale.ROOT, "%.0fm", distance);
	}

	public static float wrapDegrees(float value) {
		float wrapped = value % 360.0f;
		if (wrapped >= 180.0f) {
			wrapped -= 360.0f;
		}
		if (wrapped < -180.0f) {
			wrapped += 360.0f;
		}
		return wrapped;
	}

	public static void knob(GuiGraphicsExtractor graphics, float cx, float cy, float radius, int color) {
		circle(graphics, cx, cy, radius, color);
	}

	public static void pill(GuiGraphicsExtractor graphics, float x, float y, float w, float h, int color) {
		rounded(graphics, x, y, w, h, h / 2f, color);
	}

	public static void hline(GuiGraphicsExtractor graphics, float x, float y, float w, int color) {
		fill(graphics, x, y, w, 1, color);
	}
}
