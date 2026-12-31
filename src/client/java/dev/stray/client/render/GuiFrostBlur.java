package dev.stray.client.render;

import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.renderpearl.api.commands.CommandEncoder;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import com.mojang.blaze3d.platform.Window;
import dev.stray.Stray;
import dev.stray.client.render.RenderCompat;
import dev.stray.client.config.StrayConfig;
import dev.stray.client.ui.ContainerChrome;
import dev.stray.client.ui.StrayScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.BindGroupLayouts;
import org.joml.Vector2f;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Blur a copy of the world after it is drawn and blit that copy as opaque RGB
 * inside Control panes and HUD glass.
 * <p>
 * The blur is vanilla's menu box blur (three horizontal + vertical rounds at the
 * same radius), run through our own pipeline so {@code minecraft:main} never has
 * to be copied, blurred in place, and restored. When only the HUD is showing,
 * the passes are scissored to the union of the HUD boxes (padded by the full
 * kernel reach), which keeps the result pixel-identical under the glass while
 * skipping the rest of the screen.
 */
public final class GuiFrostBlur {
	private static final int ROUNDS = 3;
	private static final float REGION_PAD_GUI = 3f;
	private static final int MAX_REGIONS = 256;
	/**
	 * The frost is blurred at half resolution: a 2x2 average first, then the same
	 * rounds at half the radius. Under a blur this wide the result looks the same and
	 * costs about an eighth. gui_rounded_blit.fsh scales its lookup by this factor.
	 */
	private static final int FROST_DOWNSCALE = 2;
	private static final Vector2f UV_A = new Vector2f();
	private static final Vector2f UV_B = new Vector2f();

	private static TextureTarget frost;
	private static TextureTarget swap;
	/** The size of the picture the targets were made for. */
	private static int madeW;
	private static int madeH;
	private static boolean haveFrost;
	/** The strength the frost was made with. */
	private static float lastFrost;

	/**
	 * GUI-space rectangles of every glass blit recorded since the last capture.
	 * GUI extraction runs before {@code GameRenderer.render}, so at capture time
	 * these are exactly the panes about to be drawn this frame.
	 */
	private static final Panes BLITS = new Panes();

	/** Made on first use, once Stray's shaders are there. */
	private static final class Pipelines {
		static final RenderPipeline ROUNDED = RenderCompat.guiShader("gui_rounded_blit");
		static final RenderPipeline BLUR = RenderCompat.screenQuad(Stray.id("pipeline/frost_blur"), Stray.id("post/frost_blur"))
			.withBindGroupLayout(BindGroupLayouts.IN_SAMPLER)
			.withBindGroupLayout(RenderCompat.uniform("BlurConfig"))
			.withColorTargetState(RenderCompat.opaqueTarget())
			.build();
	}

	private GuiFrostBlur() {
	}

	public static void captureAfterWorld() {
		if (!StrayShaders.ready()) {
			return;
		}
		Minecraft client = Minecraft.getInstance();
		List<Region> regions = BLITS.take(client, REGION_PAD_GUI);
		if (TitleScene.draw()) {
			capture(true, regions);
			return;
		}
		boolean shown = client.gui.screen() instanceof StrayScreen || ContainerChrome.applies(client.gui.screen())
			|| client.level != null && (client.options == null || !client.gui.hud.isHidden());
		if (!shown) {
			haveFrost = false;
			return;
		}
		capture(false, regions);
	}

	/** The world as drawn so far; null when there is none. */
	private static RenderTarget world() {
		return Minecraft.getInstance().level == null ? null : picture();
	}

	/** What the game's picture holds right now, with the blur targets sized for it; null when there is none. */
	private static RenderTarget picture() {
		RenderTarget main = Minecraft.getInstance().gameRenderer.mainRenderTarget();
		if (main == null || main.getColorTextureView() == null || main.width <= 0 || main.height <= 0) {
			return null;
		}
		ensure(main.width, main.height);
		return main;
	}

	/** Blurs the world, or the main menu's background. */
	private static void capture(boolean menu, List<Region> regions) {
		float frost01 = StrayConfig.get().controlFrost;
		RenderTarget main = regions != null && regions.isEmpty() || frost01 < 0.01f ? null : menu ? picture() : world();
		// A paused world is static, so a full-screen frost can be reused; scissored
		// frost cannot, because the panes may have moved since it was made.
		if (main != null && regions == null && haveFrost && Math.abs(lastFrost - frost01) < 0.002f && Minecraft.getInstance().isPaused()) {
			return;
		}
		haveFrost = main != null && blur(main, frost, swap, regions, 2.5f + StrayConfig.clamp(frost01, 0f, 1f) * 29.5f, FROST_DOWNSCALE);
		lastFrost = frost01;
	}

	/**
	 * The Stray look's Glass: the same frosted world behind a see-through window, on its own
	 * slider instead of Shadow's blur toggle.
	 */
	public static void blitGlass(GuiGraphicsExtractor graphics, float x, float y, float w, float h, float radius, float alpha) {
		if (!StrayShaders.ready() || alpha <= 0.004f) {
			return;
		}
		BLITS.note(graphics, x, y, w, h);
		if (!haveFrost || w <= 0f || h <= 0f) {
			return;
		}
		GpuTextureView view = frost.getColorTextureView();
		float r = Math.min(radius, Math.min(w, h) / 2f);
		int ru = Math.clamp(Math.round(r / w * 255f), 1, 255);
		int rv = Math.clamp(Math.round(r / h * 255f), 1, 255);
		// The pane's radius travels in the red and green of its colour.
		int color = Math.clamp(Math.round(alpha * 255f), 0, 255) << 24 | ru << 16 | rv << 8 | 0xFF;
		if (r < 0.75f || !GuiDraw.shaderBlit(graphics, Pipelines.ROUNDED, view, FilterMode.LINEAR, x, y, w, h, 0f, 1f, 0f, 1f, color)) {
			blitRegion(graphics, view, x, y, w, h);
		}
	}

	/** Whether there is a blurred world to draw: without one, glass has nothing to show behind it. */
	public static boolean ready() {
		return haveFrost;
	}

	/** The rectangle's corners on the GUI in {@link #UV_A} and {@link #UV_B}. */
	private static void toGui(GuiGraphicsExtractor graphics, float x0, float y0, float x1, float y1) {
		graphics.pose().transformPosition(x0, y0, UV_A);
		graphics.pose().transformPosition(x1, y1, UV_B);
	}

	/**
	 * Blurs what {@code main} shows into {@code dest}; false when that failed.
	 *
	 * @param regions framebuffer rectangles that will be sampled, or {@code null}
	 *                to blur the whole screen
	 * @param scale how much smaller {@code dest} and {@code swapTarget} are than the
	 *     source; regions and radius are given in full-resolution pixels
	 */
	private static boolean blur(
		RenderTarget main,
		TextureTarget dest,
		TextureTarget swapTarget,
		List<Region> regions,
		float radius,
		int scale
	) {
		try {
			blurInto(main, dest.getColorTextureView(), swapTarget.getColorTextureView(), regions, radius, scale);
			return true;
		} catch (RuntimeException ignored) {
			return false;
		}
	}

	private static void blurInto(RenderTarget main, GpuTextureView dest, GpuTextureView between, List<Region> regions, float radius, int scale) {
		CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
		List<Region> scissors = null;
		if (regions != null) {
			// Each H or V pass only trusts the previous pass one kernel reach into its
			// own scissor, so padding by the whole chain's reach keeps the glass exact.
			int pad = Math.round(radius) * ROUNDS + 2 * scale;
			scissors = new ArrayList<>(regions.size());
			for (Region region : regions) {
				Region padded = region.padded(pad, main.width, main.height).scaledDown(scale);
				if (padded.w > 0 && padded.h > 0) {
					scissors.add(padded);
				}
			}
			scissors = merge(scissors);
			if (scissors.isEmpty()) {
				return;
			}
		}
		GpuTextureView in = main.getColorTextureView();
		if (scale > 1) {
			// Radius 0 is a single linear tap: a 2x2 average into the half-size target.
			pass(encoder, in, dest, RenderCompat.blurConfigs(0f)[0], scissors);
			in = dest;
		}
		GpuBuffer[] config = RenderCompat.blurConfigs(Math.round(radius / scale));
		for (int round = 0; round < ROUNDS; round++) {
			pass(encoder, in, between, config[0], scissors);
			pass(encoder, between, dest, config[1], scissors);
			in = dest;
		}
	}

	private static void pass(
		CommandEncoder encoder,
		GpuTextureView in,
		GpuTextureView out,
		GpuBuffer config,
		List<Region> scissors
	) {
		try (RenderPass pass = encoder.createRenderPass(() -> "stray control frost", out, Optional.empty())) {
			RenderCompat.setPipeline(pass, Pipelines.BLUR);
			pass.setUniform("BlurConfig", config);
			RenderCompat.bind(pass, "InSampler", in, RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR));
			if (scissors == null) {
				pass.draw(3, 1, 0, 0);
				return;
			}
			for (Region scissor : scissors) {
				pass.enableScissor(scissor.x, scissor.y, scissor.w, scissor.h);
				pass.draw(3, 1, 0, 0);
			}
			pass.disableScissor();
		}
	}

	/** Collapse overlapping scissors so shared pixels are not blurred twice. */
	private static List<Region> merge(List<Region> regions) {
		List<Region> out = new ArrayList<>(regions);
		boolean changed = true;
		while (changed) {
			changed = false;
			outer:
			for (int i = 0; i < out.size(); i++) {
				for (int j = i + 1; j < out.size(); j++) {
					Region a = out.get(i);
					Region b = out.get(j);
					if (a.intersects(b)) {
						out.set(i, a.union(b));
						out.remove(j);
						changed = true;
						break outer;
					}
				}
			}
		}
		return out;
	}

	/** The panes of one kind drawn since the last capture. */
	private static final class Panes {
		private final List<float[]> rects = new ArrayList<>();
		private boolean overflow;

		/**
		 * Convert the glass rectangles recorded since the last capture into
		 * framebuffer scissors (GL convention) and reset the list for the next frame.
		 * Returns {@code null} when the whole screen must be blurred.
		 */
		List<Region> take(Minecraft client, float padGui) {
			RenderTarget main = client.gameRenderer.mainRenderTarget();
			List<Region> out = null;
			if (!overflow && main != null) {
				double scale = client.getWindow().getGuiScale();
				out = new ArrayList<>(rects.size());
				for (float[] rect : rects) {
					int left = (int) Math.floor((rect[0] - padGui) * scale);
					int top = (int) Math.floor((rect[1] - padGui) * scale);
					int right = (int) Math.ceil((rect[2] + padGui) * scale);
					int bottom = (int) Math.ceil((rect[3] + padGui) * scale);
					out.add(new Region(left, main.height - bottom, right - left, bottom - top));
				}
			}
			overflow = false;
			rects.clear();
			return out;
		}

		void note(GuiGraphicsExtractor graphics, float x, float y, float w, float h) {
			if (overflow) {
				return;
			}
			if (rects.size() >= MAX_REGIONS) {
				overflow = true;
				rects.clear();
				return;
			}
			toGui(graphics, x, y, x + w, y + h);
			rects.add(new float[]{
				Math.min(UV_A.x, UV_B.x),
				Math.min(UV_A.y, UV_B.y),
				Math.max(UV_A.x, UV_B.x),
				Math.max(UV_A.y, UV_B.y)
			});
		}
	}

	private static void blitRegion(
		GuiGraphicsExtractor graphics,
		GpuTextureView view,
		float x,
		float y,
		float w,
		float h
	) {
		toGui(graphics, x, y, x + w, y + h);
		Window window = Minecraft.getInstance().getWindow();
		float gw = Math.max(1, window.getGuiScaledWidth());
		float gh = Math.max(1, window.getGuiScaledHeight());
		float u0 = UV_A.x / gw;
		float u1 = UV_B.x / gw;
		float v0 = 1f - UV_A.y / gh;
		float v1 = 1f - UV_B.y / gh;
		graphics.pose().pushMatrix();
		graphics.pose().translate(x, y);
		graphics.pose().scale(w, h);
		graphics.blit(view, RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR), 0, 0, 1, 1, u0, u1, v0, v1);
		graphics.pose().popMatrix();
	}

	private static void ensure(int width, int height) {
		if (swap != null && madeW == width && madeH == height) {
			return;
		}
		RenderCompat.destroy(frost, swap);
		// Made again below; if that fails, the next frame tries once more.
		frost = null;
		swap = null;
		haveFrost = false;
		int smallW = (width + FROST_DOWNSCALE - 1) / FROST_DOWNSCALE;
		int smallH = (height + FROST_DOWNSCALE - 1) / FROST_DOWNSCALE;
		frost = RenderCompat.colorTarget("stray control frost", smallW, smallH);
		swap = RenderCompat.colorTarget("stray control frost swap", smallW, smallH);
		madeW = width;
		madeH = height;
	}

	/** Framebuffer rectangle in GL scissor convention (origin bottom-left). */
	private record Region(int x, int y, int w, int h) {
		/** The same area in a target {@code scale} times smaller, rounded outwards. */
		Region scaledDown(int scale) {
			if (scale <= 1) {
				return this;
			}
			int left = x / scale;
			int bottom = y / scale;
			int right = (x + w + scale - 1) / scale;
			int top = (y + h + scale - 1) / scale;
			return new Region(left, bottom, right - left, top - bottom);
		}

		Region padded(int pad, int width, int height) {
			int left = Math.max(0, x - pad);
			int bottom = Math.max(0, y - pad);
			int right = Math.min(width, x + w + pad);
			int top = Math.min(height, y + h + pad);
			return new Region(left, bottom, Math.max(0, right - left), Math.max(0, top - bottom));
		}

		boolean intersects(Region other) {
			return x < other.x + other.w && other.x < x + w && y < other.y + other.h && other.y < y + h;
		}

		Region union(Region other) {
			int left = Math.min(x, other.x);
			int bottom = Math.min(y, other.y);
			int right = Math.max(x + w, other.x + other.w);
			int top = Math.max(y + h, other.y + other.h);
			return new Region(left, bottom, right - left, top - bottom);
		}
	}
}
