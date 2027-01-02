package dev.stray.client.render;

import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.buffers.Std140SizeCalculator;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.renderpearl.api.commands.CommandEncoder;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuSampler;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import dev.stray.Stray;
import dev.stray.client.render.RenderCompat;
import dev.stray.client.config.StrayConfig;
import dev.stray.client.mixin.GuiGraphicsExtractorInvoker;
import dev.stray.client.ui.ContainerChrome;
import dev.stray.client.ui.StrayScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;
import org.joml.Vector2f;
import org.lwjgl.system.MemoryStack;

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
	private static final Identifier BLUR_SHADER = Stray.id("post/frost_blur");
	private static final Identifier ROUNDED_BLIT_SHADER = Stray.id("core/gui_rounded_blit");
	private static final int ROUNDS = 3;
	private static final float REGION_PAD_GUI = 3f;
	/** The lens reads about 21px outside the pane, plus the blur kernel. */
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
	private static boolean haveFrost;
	private static float lastFrost = -1f;
	private static final java.util.Map<Float, GpuBuffer[]> CONFIGS = new java.util.HashMap<>();
	private static RenderPipeline blurPipeline;
	private static RenderPipeline roundedBlitPipeline;

	/**
	 * GUI-space rectangles of every glass blit recorded since the last capture.
	 * GUI extraction runs before {@code GameRenderer.render}, so at capture time
	 * these are exactly the panes about to be drawn this frame.
	 */
	private static final List<float[]> BLITS = new ArrayList<>();
	private static boolean blitOverflow;

	private GuiFrostBlur() {
	}

	public static void captureAfterWorld() {
		if (!StrayShaders.ready()) {
			return;
		}
		Minecraft client = Minecraft.getInstance();
		List<Region> regions = takeRegions(client, BLITS, blitOverflow, REGION_PAD_GUI);
		blitOverflow = false;
		if (TitleScene.draw()) {
			if (regions == null || !regions.isEmpty()) {
				blurScene(StrayConfig.get().controlFrost, regions);
			} else {
				haveFrost = false;
				lastFrost = -1f;
			}
			return;
		}
		if (client == null) {
			haveFrost = false;
			lastFrost = -1f;
			return;
		}
		boolean menu = client.gui.screen() instanceof StrayScreen || ContainerChrome.applies(client.gui.screen());
		boolean hud = client.level != null && (client.options == null || !client.gui.hud.isHidden());
		if (!menu && !hud) {
			haveFrost = false;
			lastFrost = -1f;
			return;
		}
		boolean frostWanted = regions == null || !regions.isEmpty();
		if (!frostWanted) {
			haveFrost = false;
			lastFrost = -1f;
		}
		if (frostWanted) {
			capture(StrayConfig.get().controlFrost, regions);
		}
	}

	private static void capture(float frost01, List<Region> regions) {
		if (Minecraft.getInstance().level == null) {
			haveFrost = false;
			lastFrost = -1f;
			return;
		}
		blurScene(frost01, regions);
	}

	/** Blurs what the game's picture holds right now: the world, or the main menu's background. */
	private static void blurScene(float frost01, List<Region> regions) {
		Minecraft client = Minecraft.getInstance();
		if (frost01 < 0.01f) {
			haveFrost = false;
			lastFrost = -1f;
			return;
		}
		RenderTarget main = client.gameRenderer.mainRenderTarget();
		if (main == null || main.getColorTextureView() == null || main.width <= 0 || main.height <= 0) {
			haveFrost = false;
			return;
		}
		ensure(main.width, main.height);
		if (frost == null || swap == null || frost.getColorTextureView() == null || swap.getColorTextureView() == null) {
			haveFrost = false;
			return;
		}
		// A paused world is static, so a full-screen frost can be reused; scissored
		// frost cannot, because the panes may have moved since it was made.
		if (regions == null && haveFrost && Math.abs(lastFrost - frost01) < 0.002f && client.isPaused()) {
			return;
		}
		try {
			float radius = 2.5f + StrayConfig.clamp(frost01, 0f, 1f) * 29.5f;
			ensureBlurPipeline();
			blur(main.getColorTextureView(), frost, swap, regions, main.width, main.height, radius, FROST_DOWNSCALE);
			haveFrost = true;
			lastFrost = frost01;
		} catch (RuntimeException ignored) {
			haveFrost = false;
		}
	}

	/**
	 * The Stray look's Glass: the same frosted world behind a see-through window, on its own
	 * slider instead of Shadow's blur toggle.
	 */
	public static void blitGlass(GuiGraphicsExtractor graphics, float x, float y, float w, float h, float radius, float alpha) {
		blitFrost(graphics, x, y, w, h, radius, alpha);
	}

	/** Whether there is a blurred world to draw: without one, glass has nothing to show behind it. */
	public static boolean ready() {
		return haveFrost;
	}

	private static void blitFrost(GuiGraphicsExtractor graphics, float x, float y, float w, float h, float radius, float alpha) {
		if (!StrayShaders.ready()) {
			return;
		}
		if (alpha <= 0.004f) {
			return;
		}
		noteBlit(graphics, x, y, w, h);
		if (!haveFrost || frost == null || w <= 0f || h <= 0f) {
			return;
		}
		GpuTextureView view = frost.getColorTextureView();
		if (view == null) {
			return;
		}
		GpuSampler sampler = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR);
		float r = Math.min(radius, Math.min(w, h) / 2f);
		if (r < 0.75f || !(graphics instanceof GuiGraphicsExtractorInvoker invoker)) {
			blitRegion(graphics, view, sampler, x, y, w, h);
			return;
		}
		ensureRoundedBlitPipeline();
		int ru = Math.max(1, Math.min(255, Math.round(r / w * 255f)));
		int rv = Math.max(1, Math.min(255, Math.round(r / h * 255f)));
		int alphaByte = Math.max(0, Math.min(255, Math.round(alpha * 255f)));
		int color = (alphaByte << 24) | (ru << 16) | (rv << 8) | 0xFF;
		graphics.pose().pushMatrix();
		graphics.pose().translate(x, y);
		graphics.pose().scale(w, h);
		invoker.stray$innerBlit(roundedBlitPipeline, view, sampler, 0, 0, 1, 1, 0f, 1f, 0f, 1f, color);
		graphics.pose().popMatrix();
	}

	/**
	 * @param regions framebuffer rectangles that will be sampled, or {@code null}
	 *                to blur the whole screen
	 */
	/**
	 * @param scale how much smaller {@code dest} and {@code swapTarget} are than the
	 *     source; regions and radius are given in full-resolution pixels
	 */
	private static void blur(
		GpuTextureView source,
		TextureTarget dest,
		TextureTarget swapTarget,
		List<Region> regions,
		int width,
		int height,
		float radius,
		int scale
	) {
		CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
		GpuSampler linear = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR);
		List<Region> scissors = null;
		if (regions != null) {
			// Each H or V pass only trusts the previous pass one kernel reach into its
			// own scissor, so padding by the whole chain's reach keeps the glass exact.
			int pad = Math.round(radius) * ROUNDS + 2 * scale;
			scissors = new ArrayList<>(regions.size());
			for (Region region : regions) {
				Region padded = region.padded(pad, width, height).scaledDown(scale);
				if (padded.w > 0 && padded.h > 0) {
					scissors.add(padded);
				}
			}
			scissors = merge(scissors);
			if (scissors.isEmpty()) {
				return;
			}
		}
		GpuTextureView in = source;
		if (scale > 1) {
			// Radius 0 is a single linear tap: a 2x2 average into the half-size target.
			pass(encoder, source, dest.getColorTextureView(), configs(0f)[0], linear, scissors);
			in = dest.getColorTextureView();
		}
		GpuBuffer[] config = configs(Math.round(radius / scale));
		for (int round = 0; round < ROUNDS; round++) {
			pass(encoder, in, swapTarget.getColorTextureView(), config[0], linear, scissors);
			pass(encoder, swapTarget.getColorTextureView(), dest.getColorTextureView(), config[1], linear, scissors);
			in = dest.getColorTextureView();
		}
	}

	private static void pass(
		CommandEncoder encoder,
		GpuTextureView in,
		GpuTextureView out,
		GpuBuffer config,
		GpuSampler sampler,
		List<Region> scissors
	) {
		try (RenderPass pass = encoder.createRenderPass(() -> "stray control frost", out, Optional.empty())) {
			//? if >=26.3 {
			pass.setPipeline(RenderSystem.getCompiledPipeline(blurPipeline));
			//?} else {
			/*pass.setPipeline(blurPipeline);*///?}
			pass.setUniform("BlurConfig", config);
			//? if >=26.3 {
			pass.setUniform("InSampler", in, sampler);
			//?} else {
			/*pass.bindTexture("InSampler", in, sampler);*///?}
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

	/** Horizontal and vertical blur settings for a radius, uploaded once and kept. */
	private static GpuBuffer[] configs(float radius) {
		GpuBuffer[] cached = CONFIGS.get(radius);
		if (cached != null && !cached[0].isClosed() && !cached[1].isClosed()) {
			return cached;
		}
		int size = new Std140SizeCalculator().putVec2().putFloat().get();
		int usage = GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_COPY_DST;
		GpuBuffer h = RenderSystem.getDevice().createBuffer(() -> "stray frost blur h", usage, size);
		GpuBuffer v = RenderSystem.getDevice().createBuffer(() -> "stray frost blur v", usage, size);
		CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
		try (MemoryStack stack = MemoryStack.stackPush()) {
			encoder.writeToBuffer(h.slice(), Std140Builder.onStack(stack, size).putVec2(1f, 0f).putFloat(radius).get());
		}
		try (MemoryStack stack = MemoryStack.stackPush()) {
			encoder.writeToBuffer(v.slice(), Std140Builder.onStack(stack, size).putVec2(0f, 1f).putFloat(radius).get());
		}
		GpuBuffer[] made = {h, v};
		CONFIGS.put(radius, made);
		return made;
	}

	/**
	 * Convert the glass rectangles recorded since the last capture into
	 * framebuffer scissors (GL convention) and reset the list for the next frame.
	 * Returns {@code null} when the whole screen must be blurred.
	 */
	private static List<Region> takeRegions(Minecraft client, List<float[]> rects, boolean overflow, float padGui) {
		if (client == null || overflow) {
			rects.clear();
			return null;
		}
		RenderTarget main = client.gameRenderer.mainRenderTarget();
		if (main == null) {
			rects.clear();
			return null;
		}
		double scale = client.getWindow().getGuiScale();
		int fbH = main.height;
		List<Region> out = new ArrayList<>(rects.size());
		for (float[] rect : rects) {
			int left = (int) Math.floor((rect[0] - padGui) * scale);
			int top = (int) Math.floor((rect[1] - padGui) * scale);
			int right = (int) Math.ceil((rect[2] + padGui) * scale);
			int bottom = (int) Math.ceil((rect[3] + padGui) * scale);
			out.add(new Region(left, fbH - bottom, right - left, bottom - top));
		}
		rects.clear();
		return out;
	}

	private static void noteBlit(GuiGraphicsExtractor graphics, float x, float y, float w, float h) {
		note(BLITS, graphics, x, y, w, h);
	}

	private static void note(List<float[]> rects, GuiGraphicsExtractor graphics, float x, float y, float w, float h) {
		if (blitOverflow) {
			return;
		}
		if (rects.size() >= MAX_REGIONS) {
			blitOverflow = true;
			rects.clear();
			return;
		}
		graphics.pose().transformPosition(x, y, UV_A);
		graphics.pose().transformPosition(x + w, y + h, UV_B);
		rects.add(new float[]{
			Math.min(UV_A.x, UV_B.x),
			Math.min(UV_A.y, UV_B.y),
			Math.max(UV_A.x, UV_B.x),
			Math.max(UV_A.y, UV_B.y)
		});
	}

	private static void blitRegion(
		GuiGraphicsExtractor graphics,
		GpuTextureView view,
		GpuSampler sampler,
		float x,
		float y,
		float w,
		float h
	) {
		if (w <= 0f || h <= 0f) {
			return;
		}
		graphics.pose().transformPosition(x, y, UV_A);
		graphics.pose().transformPosition(x + w, y + h, UV_B);
		Minecraft client = Minecraft.getInstance();
		float gw = Math.max(1, client.getWindow().getGuiScaledWidth());
		float gh = Math.max(1, client.getWindow().getGuiScaledHeight());
		float u0 = UV_A.x / gw;
		float u1 = UV_B.x / gw;
		float v0 = 1f - UV_A.y / gh;
		float v1 = 1f - UV_B.y / gh;
		graphics.pose().pushMatrix();
		graphics.pose().translate(x, y);
		graphics.pose().scale(w, h);
		graphics.blit(view, sampler, 0, 0, 1, 1, u0, u1, v0, v1);
		graphics.pose().popMatrix();
	}

	private static synchronized void ensureRoundedBlitPipeline() {
		if (roundedBlitPipeline != null) {
			return;
		}
		roundedBlitPipeline = RenderCompat.guiBlit(
			Stray.id("pipeline/gui_rounded_blit"),
			ROUNDED_BLIT_SHADER,
			BlendFunction.TRANSLUCENT
		).build();
	}

	private static synchronized void ensureBlurPipeline() {
		if (blurPipeline != null) {
			return;
		}
		blurPipeline = RenderCompat.screenQuad(Stray.id("pipeline/frost_blur"), BLUR_SHADER)
			.withBindGroupLayout(net.minecraft.client.renderer.BindGroupLayouts.IN_SAMPLER)
			.withBindGroupLayout(RenderCompat.uniform("BlurConfig"))
			.withColorTargetState(RenderCompat.opaqueTarget())
			.build();
	}

	private static void ensure(int width, int height) {
		int smallW = (width + FROST_DOWNSCALE - 1) / FROST_DOWNSCALE;
		int smallH = (height + FROST_DOWNSCALE - 1) / FROST_DOWNSCALE;
		if (frost != null && frost.width == smallW && frost.height == smallH) {
			return;
		}
		if (frost != null) {
			frost.destroyBuffers();
			frost = null;
		}
		if (swap != null) {
			swap.destroyBuffers();
			swap = null;
		}
		haveFrost = false;
		frost = RenderCompat.colorTarget("stray control frost", smallW, smallH);
		swap = RenderCompat.colorTarget("stray control frost swap", smallW, smallH);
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
