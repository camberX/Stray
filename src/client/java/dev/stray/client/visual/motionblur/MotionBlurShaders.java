package dev.stray.client.visual.motionblur;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.blaze3d.resource.GraphicsResourceAllocator;
import dev.stray.Stray;
import dev.stray.client.config.StrayConfig;
import dev.stray.client.mixin.PostChainAccessor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelTargetBundle;
import net.minecraft.client.renderer.PostChain;
import net.minecraft.client.renderer.PostPass;
import net.minecraft.resources.Identifier;
import org.joml.Matrix4f;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

public final class MotionBlurShaders {
	private static final FrameTimer FRAME_TIMER = new FrameTimer();
	private static final Matrix4f MV_INVERSE = new Matrix4f();
	private static final Matrix4f PROJ_INVERSE = new Matrix4f();
	private static final Matrix4f PREV_MODEL_VIEW = new Matrix4f();
	private static final Matrix4f PREV_PROJECTION = new Matrix4f();
	private static float dx;
	private static float dy;
	private static float dz;
	private static final int UBO_SIZE = 304;
	private static final ManagedUniformBuffer PRE_UBO = new ManagedUniformBuffer("PreEntityBlurUniforms", UBO_SIZE, 1);
	private static final ManagedUniformBuffer F5_UBO = new ManagedUniformBuffer("PreEntityBlurUniforms", UBO_SIZE, 1);
	private static final ManagedUniformBuffer POST_UBO = new ManagedUniformBuffer("PostRenderBlurUniforms", UBO_SIZE, 1);

	private static GraphicsResourceAllocator frameAllocator;
	private static boolean deferredTemporalApplied;
	private static boolean cameraStill;
	private static final Identifier PRE_ID = Stray.id("velocity_pre");
	private static final Identifier F5_ID = Stray.id("velocity_f5");
	private static final Identifier POST_ID = Stray.id("velocity_post");
	private static final Set<String> LOAD_ERRORS = new HashSet<>();

	private record Blur(float strength, int samples) {
	}

	private MotionBlurShaders() {
	}

	public static boolean active() {
		StrayConfig config = StrayConfig.get();
		return config.motionBlurEnabled && config.motionBlurStrength != 0f;
	}

	public static void captureAllocator(GraphicsResourceAllocator allocator) {
		frameAllocator = allocator;
	}

	public static void clearFrameAllocator() {
		frameAllocator = null;
	}

	/** Whether the blur's frame targets may be allocated (it ran since the last release). */
	private static boolean holdingTargets;

	/**
	 * A frame with motion blur off: frees its history and accumulation targets once (up to 26
	 * full-screen targets), instead of keeping them until disconnect. Render thread.
	 */
	public static void releaseIfInactive() {
		if (holdingTargets) {
			holdingTargets = false;
			invalidate();
		}
	}

	public static void beginFrame() {
		holdingTargets = true;
		FRAME_TIMER.beginFrame();
		deferredTemporalApplied = false;
	}

	public static void invalidate() {
		PRE_UBO.reset();
		F5_UBO.reset();
		POST_UBO.reset();
		FrameBlendingManager.invalidate();
	}

	public static void setFrameMotionBlur(
		Matrix4f modelView, Matrix4f prevModelView, Matrix4f projection, Matrix4f prevProjection,
		float dx, float dy, float dz
	) {
		modelView.invert(MV_INVERSE);
		projection.invert(PROJ_INVERSE);
		PREV_MODEL_VIEW.set(prevModelView);
		PREV_PROJECTION.set(prevProjection);
		MotionBlurShaders.dx = dx;
		MotionBlurShaders.dy = dy;
		MotionBlurShaders.dz = dz;
		cameraStill = Math.abs(dx) < 1.0E-5f
			&& Math.abs(dy) < 1.0E-5f
			&& Math.abs(dz) < 1.0E-5f
			&& modelView.equals(prevModelView, 1.0E-6f)
			&& projection.equals(prevProjection, 1.0E-6f);
	}

	public static void applyPreEntityBlur() {
		applyBlur(PRE_ID, PRE_UBO);
	}

	public static void applyF5EntityRideBlur() {
		applyBlur(F5_ID, F5_UBO);
	}

	public static void applyPostRenderVelocityOnly() {
		applyBlur(POST_ID, POST_UBO);
	}

	public static void applyDeferredTemporalBlur() {
		if (deferredTemporalApplied || frameAllocator == null || !active()) {
			return;
		}
		StrayConfig config = StrayConfig.get();
		switch (config.motionBlurAlgorithm()) {
			case FRAME_BLENDING, HYBRID_BLENDING -> FrameBlendingManager.applyFrameBlending(
				frameAllocator, FRAME_TIMER.getFps(), FRAME_TIMER.getRefreshRate(), config.motionBlurStrength);
			case ACCUMULATION_MAX -> FrameBlendingManager.applyAccumulation(
				frameAllocator, config.motionBlurStrength * 7.0f, FrameBlendingManager.ACCUMULATION_MAX_ID);
			case ACCUMULATION_MIX -> FrameBlendingManager.applyAccumulation(
				frameAllocator, config.motionBlurStrength * 5.0f, FrameBlendingManager.ACCUMULATION_MIX_ID);
			default -> {
				return;
			}
		}
		deferredTemporalApplied = true;
	}

	private static void applyBlur(Identifier id, ManagedUniformBuffer uniforms) {
		StrayConfig config = StrayConfig.get();
		// Velocity blur reprojects against last frame's camera. A still camera
		// gives zero-length samples, so the fullscreen pass would only copy pixels.
		if (!active() || frameAllocator == null || !config.motionBlurUsesVelocity() || cameraStill) {
			return;
		}
		Minecraft client = Minecraft.getInstance();
		Blur blur = velocityBlur(config);
		RenderTarget main = client.gameRenderer.mainRenderTarget();
		PostChain chain = loadProcessor(client, id);
		GpuBuffer ubo = uniforms.put(chain, firstPass(chain));
		if (ubo == null) {
			return;
		}
		try {
			uniforms.write(ubo, builder -> {
				builder.putMat4f(MV_INVERSE);
				builder.putMat4f(PROJ_INVERSE);
				builder.putMat4f(PREV_MODEL_VIEW);
				builder.putMat4f(PREV_PROJECTION);
				builder.putVec3(dx, dy, dz);
				builder.putVec2(main.width, main.height);
				builder.putFloat(blur.strength);
				builder.putInt(blur.samples);
				builder.putInt(config.motionBlurAlgorithm().ordinal());
				builder.putInt(1);
			});
			chain.process(main, frameAllocator);
		} catch (RuntimeException e) {
			if (!uniforms.resetIfClosed(e)) {
				Stray.LOGGER.warn("Motion blur skipped a frame", e);
			}
		}
	}

	private static Blur velocityBlur(StrayConfig config) {
		float fps = FRAME_TIMER.getFps();
		int refresh = FRAME_TIMER.getRefreshRate();
		if (config.motionBlurAlgorithm() == StrayConfig.MotionBlurAlgorithm.HYBRID_BLENDING) {
			float filler = FrameBlendingManager.getHybridVelocityStrength(fps, refresh, config.motionBlurStrength);
			return new Blur(filler, Math.max(100, Math.round(100.0f * filler)));
		}
		boolean scaled = refresh > 0 && config.motionBlurRefreshScale && config.motionBlurAllowsRefreshScale();
		float fpsOverRefresh = scaled ? Math.max(1.0f, fps / refresh) : 1.0f;
		return new Blur(config.motionBlurStrength * fpsOverRefresh, (int) (100 * fpsOverRefresh));
	}

	/** The chain's first pass, null when it didn't load or has none. */
	static PostPass firstPass(PostChain chain) {
		List<PostPass> passes = chain == null ? List.of() : ((PostChainAccessor) chain).getPasses();
		return passes.isEmpty() ? null : passes.getFirst();
	}

	static PostChain loadProcessor(Minecraft client, Identifier id) {
		String shaderName = id.getPath();
		try {
			PostChain chain = client.getShaderManager().getPostChain(id, LevelTargetBundle.MAIN_TARGETS);
			if (chain != null) {
				LOAD_ERRORS.remove(shaderName);
			}
			return chain;
		} catch (Exception e) {
			if (LOAD_ERRORS.add(shaderName)) {
				Stray.LOGGER.warn("Failed to load motion blur shader {}", shaderName, e);
			}
			return null;
		}
	}
}
