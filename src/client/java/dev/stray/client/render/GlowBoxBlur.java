package dev.stray.client.render;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.commands.CommandEncoder;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuSampler;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import dev.stray.Stray;
import net.minecraft.client.renderer.BindGroupLayouts;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * The blurred copies of the world for {@link GlowBox}: one gaussian pass each way, on a copy half
 * or a quarter the size once the blur is wide enough to hide that, and only where boxes are.
 */
final class GlowBoxBlur {
	/** From these widths (in pixels) on, a copy half or a quarter the size looks the same. */
	private static final float HALF = 2f;
	private static final float QUARTER = 6f;
	/** How far the blur reaches, in widths; the shader stops there too. */
	private static final float REACH = 2.5f;
	/** The slot of {@link GlowBoxModels}; the boxes use the ones after it. */
	static final int MODELS = 0;

	/** The targets of one strength: the result, the one between the passes, and the half-size step. */
	private static final class Targets {
		private int scale;
		private int width;
		private int height;
		private TextureTarget result;
		private TextureTarget swap;
		private TextureTarget half;

		void fit(int scale, int width, int height) {
			if (result != null && this.scale == scale && this.width == width && this.height == height) {
				return;
			}
			RenderCompat.destroy(result, swap, half);
			this.scale = scale;
			this.width = width;
			this.height = height;
			result = RenderCompat.colorTarget("stray box blur", up(width, scale), up(height, scale));
			swap = RenderCompat.colorTarget("stray box blur swap", up(width, scale), up(height, scale));
			half = scale == 4 ? RenderCompat.colorTarget("stray box blur half", up(width, 2), up(height, 2)) : null;
		}
	}

	private static final List<Targets> SLOTS = new ArrayList<>();
	private static RenderPipeline pipeline;

	private GlowBoxBlur() {
	}

	/**
	 * Blurs what is drawn so far.
	 *
	 * @param slot  each strength needed in one frame has its own, from 0
	 * @param rects the parts of the screen that are needed: left, bottom, right, top in pixels
	 * @param width of the blur (standard deviation) in pixels; 0 is a plain copy
	 */
	static GpuTextureView blur(RenderTarget main, int slot, List<int[]> rects, float width) {
		int scale = width >= QUARTER ? 4 : width >= HALF ? 2 : 1;
		while (SLOTS.size() <= slot) {
			SLOTS.add(new Targets());
		}
		Targets to = SLOTS.get(slot);
		to.fit(scale, main.width, main.height);
		if (pipeline == null) {
			pipeline = RenderCompat.screenQuad(Stray.id("pipeline/box_blur"), Stray.id("post/box_blur"))
				.withBindGroupLayout(BindGroupLayouts.IN_SAMPLER)
				.withBindGroupLayout(RenderCompat.uniform("BlurConfig"))
				.withColorTargetState(RenderCompat.opaqueTarget())
				.build();
		}
		// Every pass only needs the last one as far out as the blur reaches.
		int reach = (int) Math.ceil(width * REACH) + 2 * scale;
		List<int[]> areas = merge(rects, reach);
		GpuBuffer[] copy = RenderCompat.blurConfigs(0f);
		GpuBuffer[] config = RenderCompat.blurConfigs(width / scale);
		CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
		GpuTextureView from = main.getColorTextureView();
		if (scale == 4) {
			pass(encoder, from, to.half, copy[0], areas, 2);
			from = to.half.getColorTextureView();
		}
		if (scale > 1 || width <= 0f) {
			pass(encoder, from, to.result, copy[0], areas, scale);
			from = to.result.getColorTextureView();
		}
		if (width > 0f) {
			pass(encoder, from, to.swap, config[0], areas, scale);
			pass(encoder, to.swap.getColorTextureView(), to.result, config[1], areas, scale);
		}
		return to.result.getColorTextureView();
	}

	private static void pass(CommandEncoder encoder, GpuTextureView from, TextureTarget to, GpuBuffer config, List<int[]> areas, int scale) {
		GpuSampler linear = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR);
		try (RenderPass pass = encoder.createRenderPass(() -> "stray box blur", to.getColorTextureView(), Optional.empty())) {
			RenderCompat.setPipeline(pass, pipeline);
			pass.setUniform("BlurConfig", config);
			RenderCompat.bind(pass, "InSampler", from, linear);
			for (int[] area : areas) {
				int left = Math.max(0, area[0]) / scale;
				int bottom = Math.max(0, area[1]) / scale;
				int right = Math.min(to.width, up(area[2], scale));
				int top = Math.min(to.height, up(area[3], scale));
				if (right > left && top > bottom) {
					pass.enableScissor(left, bottom, right - left, top - bottom);
					pass.draw(3, 1, 0, 0);
				}
			}
			pass.disableScissor();
		}
	}

	private static int up(int size, int scale) {
		return (size + scale - 1) / scale;
	}

	/** The areas grown by {@code pad}, overlapping ones joined so nothing is blurred twice. */
	private static List<int[]> merge(List<int[]> rects, int pad) {
		List<int[]> out = new ArrayList<>(rects.size());
		for (int[] r : rects) {
			int[] next = {r[0] - pad, r[1] - pad, r[2] + pad, r[3] + pad};
			for (int i = 0; i < out.size(); i++) {
				int[] o = out.get(i);
				if (next[0] < o[2] && o[0] < next[2] && next[1] < o[3] && o[1] < next[3]) {
					next = new int[] {Math.min(next[0], o[0]), Math.min(next[1], o[1]), Math.max(next[2], o[2]), Math.max(next[3], o[3])};
					out.remove(i);
					// Bigger now, so it can reach ones it missed before.
					i = -1;
				}
			}
			out.add(next);
		}
		return out;
	}
}
