package dev.stray.client.visual.motionblur;

import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.blaze3d.framegraph.FramePass;
import com.mojang.blaze3d.pipeline.MainTarget;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.resource.GraphicsResourceAllocator;
import com.mojang.blaze3d.resource.ResourceHandle;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import dev.stray.Stray;
import dev.stray.client.mixin.PostPassAccessor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.PostChain;
import net.minecraft.client.renderer.PostPass;
import net.minecraft.resources.Identifier;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;

public final class FrameBlendingManager {
	private static final int FRAME_BLEND_UBO_SIZE = 64;
	private static final int ACCUM_UBO_SIZE = 16;
	private static final int MAX_HISTORY = 24;
	private static final int FRAME_BLEND_SAMPLE_LIMIT = 12;
	private static final int UBO_RING_SIZE = 3;
	private static final Identifier FRAME_BLENDING_ID = Stray.id("frame_blending");
	static final Identifier ACCUMULATION_MAX_ID = Stray.id("accumulation_max");
	static final Identifier ACCUMULATION_MIX_ID = Stray.id("accumulation_mix");

	private static final ManagedUniformBuffer COMBINE_UBO = new ManagedUniformBuffer("FrameBlendParamsUniforms", FRAME_BLEND_UBO_SIZE, UBO_RING_SIZE);
	private static final RenderTarget[] HISTORY = new RenderTarget[MAX_HISTORY];
	private static final MutableTextureInput[] HISTORY_INPUTS = IntStream.range(0, FRAME_BLEND_SAMPLE_LIMIT)
		.mapToObj(i -> new MutableTextureInput("Sample" + i)).toArray(MutableTextureInput[]::new);
	private static final double[] HISTORY_TIMES = new double[MAX_HISTORY];
	private static final int[] WEIGHTED_INDICES = new int[MAX_HISTORY];
	private static final float[] WEIGHTED_WEIGHTS = new float[MAX_HISTORY];
	private static final int[] COMPACT_INDICES = new int[MAX_HISTORY];
	private static final float[] COMPACT_WEIGHTS = new float[MAX_HISTORY];
	private static int historyWriteIndex;
	private static int historyFilled;
	private static float smoothedFps;
	private static final ManagedUniformBuffer ACCUM_UBO = new ManagedUniformBuffer("AccumulationUniforms", ACCUM_UBO_SIZE, 1);
	private static RenderTarget accumRead;
	private static RenderTarget accumWrite;
	private static final MutableTextureInput MAIN_INPUT = new MutableTextureInput("Main");
	private static final MutableTextureInput PREV_INPUT = new MutableTextureInput("Prev");
	private static boolean accumHasPrevious;
	private static int targetW;
	private static int targetH;

	private FrameBlendingManager() {
	}

	public static void applyFrameBlending(GraphicsResourceAllocator allocator, float fps, int refreshRate, float strength) {
		Minecraft client = Minecraft.getInstance();
		RenderTarget main = client.gameRenderer.mainRenderTarget();
		updateSmoothedFps(fps);
		if (refreshRate <= 0 || strength <= 0.0f) {
			historyWriteIndex = 0;
			historyFilled = 0;
			return;
		}
		ensureTargets(main.width, main.height);
		double now = System.nanoTime() * 1.0E-9;
		pushHistory(main, now);
		int sampleCount = buildWeightedSampleList(now, refreshRate, smoothedFps, strength);
		if (sampleCount <= 1) {
			return;
		}
		PostChain combine = MotionBlurShaders.loadProcessor(client, FRAME_BLENDING_ID);
		PostPass pass = MotionBlurShaders.firstPass(combine);
		GpuBuffer ubo = COMBINE_UBO.put(combine, pass);
		if (ubo == null) {
			return;
		}
		try {
			writeBlendParams(ubo, inverseTotalWeight(sampleCount), sampleCount);
			for (int i = 0; i < FRAME_BLEND_SAMPLE_LIMIT; i++) {
				HISTORY_INPUTS[i].inject(pass, HISTORY[WEIGHTED_INDICES[Math.min(i, sampleCount - 1)]]);
			}
			combine.process(main, allocator);
		} catch (RuntimeException e) {
			if (!COMBINE_UBO.resetIfClosed(e)) {
				throw e;
			}
		}
	}

	public static void invalidate() {
		releaseTargets();
		COMBINE_UBO.reset();
		ACCUM_UBO.reset();
		smoothedFps = 0;
	}

	private static void releaseTargets() {
		for (int i = 0; i < HISTORY.length; i++) {
			destroy(HISTORY[i]);
			HISTORY[i] = null;
			HISTORY_TIMES[i] = 0.0;
		}
		destroy(accumRead);
		destroy(accumWrite);
		accumRead = null;
		accumWrite = null;
		targetW = 0;
		targetH = 0;
		historyWriteIndex = 0;
		historyFilled = 0;
		accumHasPrevious = false;
	}

	private static void destroy(RenderTarget target) {
		if (target != null) {
			target.destroyBuffers();
		}
	}

	public static float getHybridVelocityStrength(float fps, int refreshRate, float strength) {
		float base = Math.max(0.0f, strength);
		if (base == 0.0f || fps <= 0.0f || refreshRate <= 0) {
			return base;
		}
		float reference = Math.min(fps, (float) refreshRate);
		float frameSpan = base * (fps / reference);
		float filler = Math.min(1.0f, frameSpan);
		float blendFps = smoothed(fps);
		float blendRef = Math.min(blendFps, (float) refreshRate);
		float blendSpan = base * (blendFps / blendRef);
		int sampleCount = Math.min((int) Math.ceil(blendSpan - 0.000001f), Math.min(MAX_HISTORY, historyFilled + 1));
		if (sampleCount > FRAME_BLEND_SAMPLE_LIMIT) {
			int maxGap = 1;
			int previous = 0;
			for (int out = 1; out < FRAME_BLEND_SAMPLE_LIMIT; out++) {
				int source = Math.round((float) out * (sampleCount - 1) / (FRAME_BLEND_SAMPLE_LIMIT - 1));
				maxGap = Math.max(maxGap, source - previous);
				previous = source;
			}
			filler = Math.max(filler, maxGap);
		}
		return filler;
	}

	private static void updateSmoothedFps(float fps) {
		if (fps > 0.0f) {
			smoothedFps = smoothed(fps);
		}
	}

	private static float smoothed(float fps) {
		return smoothedFps <= 0.0f ? fps : smoothedFps * 0.85f + fps * 0.15f;
	}

	private static void pushHistory(RenderTarget src, double timestamp) {
		copyTexture(src, HISTORY[historyWriteIndex]);
		HISTORY_TIMES[historyWriteIndex] = timestamp;
		historyWriteIndex = (historyWriteIndex + 1) % MAX_HISTORY;
		historyFilled = Math.min(historyFilled + 1, MAX_HISTORY);
	}

	private static int buildWeightedSampleList(double exposureEnd, int refreshRate, float fps, float strength) {
		double reference = fps > 0.0f ? Math.min(fps, (double) refreshRate) : refreshRate;
		double duration = Math.max(0.0, strength) / reference;
		double start = exposureEnd - duration;
		double frameTime = fps > 0.0f ? 1.0 / fps : 1.0 / refreshRate;
		int count = 0;
		int first = Math.floorMod(historyWriteIndex - historyFilled, MAX_HISTORY);
		for (int i = 0; i < historyFilled; i++) {
			int idx = (first + i) % MAX_HISTORY;
			double frameEnd = HISTORY_TIMES[idx];
			if (frameEnd <= 0.0) {
				continue;
			}
			double frameStart = i > 0 ? HISTORY_TIMES[(first + i - 1) % MAX_HISTORY] : frameEnd - frameTime;
			if (frameStart >= frameEnd) {
				frameStart = frameEnd - frameTime;
			}
			double overlap = Math.min(frameEnd, exposureEnd) - Math.max(frameStart, start);
			if (overlap > 0.0000001) {
				WEIGHTED_INDICES[count] = idx;
				WEIGHTED_WEIGHTS[count] = (float) overlap;
				count++;
			}
		}
		return count > FRAME_BLEND_SAMPLE_LIMIT ? compact(count) : count;
	}

	private static int compact(int sampleCount) {
		Arrays.fill(COMPACT_WEIGHTS, 0.0f);
		for (int out = 0; out < FRAME_BLEND_SAMPLE_LIMIT; out++) {
			int source = Math.round((float) out * (sampleCount - 1) / (FRAME_BLEND_SAMPLE_LIMIT - 1));
			COMPACT_INDICES[out] = WEIGHTED_INDICES[source];
		}
		for (int source = 0; source < sampleCount; source++) {
			int out = Math.round((float) source * (FRAME_BLEND_SAMPLE_LIMIT - 1) / (sampleCount - 1));
			COMPACT_WEIGHTS[out] += WEIGHTED_WEIGHTS[source];
		}
		System.arraycopy(COMPACT_INDICES, 0, WEIGHTED_INDICES, 0, FRAME_BLEND_SAMPLE_LIMIT);
		System.arraycopy(COMPACT_WEIGHTS, 0, WEIGHTED_WEIGHTS, 0, FRAME_BLEND_SAMPLE_LIMIT);
		return FRAME_BLEND_SAMPLE_LIMIT;
	}

	private static float inverseTotalWeight(int sampleCount) {
		float total = 0.0f;
		for (int i = 0; i < sampleCount; i++) {
			total += WEIGHTED_WEIGHTS[i];
		}
		return total > 0.0f ? 1.0f / total : 1.0f;
	}

	public static void applyAccumulation(GraphicsResourceAllocator allocator, float strength, Identifier id) {
		Minecraft client = Minecraft.getInstance();
		RenderTarget main = client.gameRenderer.mainRenderTarget();
		ensureTargets(main.width, main.height);
		if (!accumHasPrevious) {
			copyTexture(main, accumRead);
			accumHasPrevious = true;
			return;
		}
		PostChain chain = MotionBlurShaders.loadProcessor(client, id);
		PostPass pass = MotionBlurShaders.firstPass(chain);
		GpuBuffer ubo = ACCUM_UBO.put(chain, pass);
		if (ubo == null) {
			return;
		}
		try {
			writeFloat(ubo, (float) (1.0 - Math.pow(0.5, strength / 3.0)));
			MAIN_INPUT.inject(pass, main);
			PREV_INPUT.inject(pass, accumRead);
			chain.process(accumWrite, allocator);
			copyTexture(accumWrite, main);
			RenderTarget swap = accumRead;
			accumRead = accumWrite;
			accumWrite = swap;
		} catch (RuntimeException e) {
			if (!ACCUM_UBO.resetIfClosed(e)) {
				throw e;
			}
		}
	}

	private static void ensureTargets(int w, int h) {
		if (targetW == w && targetH == h && HISTORY[0] != null && accumRead != null && accumWrite != null) {
			return;
		}
		releaseTargets();
		for (int i = 0; i < HISTORY.length; i++) {
			HISTORY[i] = new MainTarget(w, h);
		}
		accumRead = new MainTarget(w, h);
		accumWrite = new MainTarget(w, h);
		targetW = w;
		targetH = h;
	}

	private static void copyTexture(RenderTarget src, RenderTarget dst) {
		if (src.getColorTexture() == null || dst.getColorTexture() == null) {
			return;
		}
		RenderSystem.getDevice().createCommandEncoder().copyTextureToTexture(
			src.getColorTexture(), dst.getColorTexture(), 0, 0, 0, 0, 0, dst.width, dst.height
		);
	}

	private static void writeFloat(GpuBuffer ubo, float value) {
		ACCUM_UBO.write(ubo, builder -> {
			builder.putFloat(value);
			builder.putInt(0);
			builder.putInt(0);
			builder.putInt(0);
		});
	}

	private static void writeBlendParams(GpuBuffer ubo, float invTotalWeight, int sampleCount) {
		COMBINE_UBO.write(ubo, builder -> {
			builder.putFloat(invTotalWeight);
			builder.putInt(sampleCount);
			for (int i = 0; i < FRAME_BLEND_SAMPLE_LIMIT; i++) {
				builder.putFloat(i < sampleCount ? WEIGHTED_WEIGHTS[i] : 0.0f);
			}
			builder.putFloat(0.0f);
			builder.putFloat(0.0f);
		});
	}

	private static final class MutableTextureInput implements PostPass.Input {
		private final String samplerName;
		private RenderTarget target;

		MutableTextureInput(String samplerName) {
			this.samplerName = samplerName;
		}

		/** Takes the place of the pass's own input of this name, reading {@code target}. */
		void inject(PostPass pass, RenderTarget target) {
			this.target = target;
			List<PostPass.Input> inputs = ((PostPassAccessor) pass).getInputs();
			for (int i = 0; i < inputs.size(); i++) {
				if (samplerName.equals(inputs.get(i).samplerName())) {
					inputs.set(i, this);
					return;
				}
			}
		}

		@Override
		public void addToPass(FramePass pass, Map<Identifier, ResourceHandle<RenderTarget>> targets) {
		}

		@Override
		public GpuTextureView texture(Map<Identifier, ResourceHandle<RenderTarget>> targets) {
			return target.getColorTextureView();
		}

		@Override
		public String samplerName() {
			return samplerName;
		}

		@Override
		public boolean bilinear() {
			return false;
		}
	}
}
