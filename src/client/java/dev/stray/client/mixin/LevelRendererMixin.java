package dev.stray.client.mixin;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.mojang.blaze3d.framegraph.FrameGraphBuilder;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.blaze3d.resource.GraphicsResourceAllocator;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.stray.Edition;
import dev.stray.client.config.StrayConfig;
import dev.stray.client.render.GlowBox;
import dev.stray.client.render.GlowBoxModels;
import dev.stray.client.render.MobGlowRenderer;
import dev.stray.client.render.PovCapture;
import dev.stray.client.visual.motionblur.MotionBlurShaders;
import net.minecraft.client.CameraType;
//? if <26.3 {
/*import net.minecraft.client.DeltaTracker;*///?}
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.PostChain;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Vector4f;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LevelRenderer.class)
public class LevelRendererMixin {
	@Unique
	private final Matrix4f stray$prevModelView = new Matrix4f();
	@Unique
	private final Matrix4f stray$prevProjection = new Matrix4f();
	@Unique
	private final Matrix4f stray$scratchModelView = new Matrix4f();
	@Unique
	private final Matrix4f stray$scratchProjection = new Matrix4f();
	@Unique
	private double stray$prevCamX;
	@Unique
	private double stray$prevCamY;
	@Unique
	private double stray$prevCamZ;
	@Unique
	private boolean stray$previousFrameReady;

	/** Skips the glow's passes over the whole screen while only the haze uses the outlines. */
	@WrapWithCondition(
		method = "render",
		at = @At(value = "INVOKE", ordinal = 0, target = "Lnet/minecraft/client/renderer/PostChain;addToFrame(Lcom/mojang/blaze3d/framegraph/FrameGraphBuilder;IILnet/minecraft/client/renderer/PostChain$TargetBundle;)V")
	)
	private boolean stray$glowPasses(
		PostChain chain,
		FrameGraphBuilder builder,
		int width,
		int height,
		PostChain.TargetBundle targets
	) {
		return MobGlowRenderer.needsGlowPass();
	}

	//? if >=26.3 {
	/**
	 * Boxes with a blur inside: the world is drawn, no pass is open and the depth buffer is
	 * still whole (what is always on top clears it next). On 26.2 END_MAIN is that moment.
	 */
	@Inject(method = "executeOutline", at = @At("HEAD"))
	private void stray$glowBoxes(CallbackInfo ci) {
		if (!Edition.LEGIT) {
			GlowBox.draw();
		}
		dev.stray.client.render.MiningWorldRenderer.drawHaze();
	}

	@Shadow
	@Final
	private RenderTarget entityOutlineTarget;

	/** The haze in mobs: right after their silhouettes are drawn, before those become the glow. */
	@Inject(method = "executeOutline", at = @At("RETURN"))
	private void stray$glowModels(CallbackInfo ci) {
		if (!Edition.LEGIT) {
			GlowBoxModels.draw(entityOutlineTarget);
		}
	}
	//?}

	@Inject(method = "render", at = @At("HEAD"))
	private void stray$motionBlurHead(
		GraphicsResourceAllocator resourceAllocator,
		//? if <26.3 {
		/*DeltaTracker deltaTracker,*///?}
		boolean renderOutline,
		CameraRenderState cameraState,
		//? if <26.3 {
		/*Matrix4fc viewMatrix,*///?}
		GpuBufferSlice terrainFog,
		Vector4f fogColor,
		boolean shouldRenderSky,
		//? if >=26.3 {
		boolean consistentDepthRequired,
		//?}
		CallbackInfo ci
	) {
		if (PovCapture.capturing() || cameraState.viewRotationMatrix == null) {
			return;
		}
		double cx = cameraState.pos.x();
		double cy = cameraState.pos.y();
		double cz = cameraState.pos.z();
		if (!MotionBlurShaders.active()) {
			MotionBlurShaders.clearFrameAllocator();
			MotionBlurShaders.releaseIfInactive();
		} else {
			MotionBlurShaders.captureAllocator(resourceAllocator);
			MotionBlurShaders.beginFrame();
			if (StrayConfig.get().motionBlurUsesVelocity()) {
				stray$scratchModelView.set(cameraState.viewRotationMatrix);
				stray$scratchProjection.set(cameraState.projectionMatrix);
				// The first frame counts as standing still.
				boolean moved = stray$previousFrameReady;
				MotionBlurShaders.setFrameMotionBlur(
					stray$scratchModelView,
					moved ? stray$prevModelView : stray$scratchModelView,
					stray$scratchProjection,
					moved ? stray$prevProjection : stray$scratchProjection,
					moved ? (float) (cx - stray$prevCamX) : 0.0f,
					moved ? (float) (cy - stray$prevCamY) : 0.0f,
					moved ? (float) (cz - stray$prevCamZ) : 0.0f
				);
			}
		}
		stray$rememberFrame(cameraState.viewRotationMatrix, cameraState.projectionMatrix, cx, cy, cz);
	}

	@Unique
	private void stray$rememberFrame(Matrix4fc modelView, Matrix4fc projection, double cx, double cy, double cz) {
		stray$prevModelView.set(modelView);
		stray$prevProjection.set(projection);
		stray$prevCamX = cx;
		stray$prevCamY = cy;
		stray$prevCamZ = cz;
		stray$previousFrameReady = true;
	}

	@Inject(method = "submitEntities", at = @At("HEAD"))
	private void stray$motionBlurBeforeEntities(PoseStack poseStack, LevelRenderState levelRenderState, SubmitNodeCollector output, CallbackInfo ci) {
		if (PovCapture.capturing() || !MotionBlurShaders.active() || !StrayConfig.get().motionBlurUsesVelocity()) {
			return;
		}
		if (stray$thirdPersonOrPassenger()) {
			MotionBlurShaders.applyF5EntityRideBlur();
		} else {
			MotionBlurShaders.applyPreEntityBlur();
		}
	}

	@Inject(method = "render", at = @At("TAIL"))
	private void stray$motionBlurTail(
		GraphicsResourceAllocator resourceAllocator,
		//? if <26.3 {
		/*DeltaTracker deltaTracker,*///?}
		boolean renderOutline,
		CameraRenderState cameraState,
		//? if <26.3 {
		/*Matrix4fc viewMatrix,*///?}
		GpuBufferSlice terrainFog,
		Vector4f fogColor,
		boolean shouldRenderSky,
		//? if >=26.3 {
		boolean consistentDepthRequired,
		//?}
		CallbackInfo ci
	) {
		StrayConfig.MotionBlurAlgorithm algorithm = StrayConfig.get().motionBlurAlgorithm();
		if (!PovCapture.capturing() && !stray$thirdPersonOrPassenger()
			&& (algorithm == StrayConfig.MotionBlurAlgorithm.HYBRID_BLENDING || algorithm == StrayConfig.MotionBlurAlgorithm.VELOCITY_BASED)) {
			MotionBlurShaders.applyPostRenderVelocityOnly();
		}
	}

	@Unique
	private boolean stray$thirdPersonOrPassenger() {
		Minecraft client = Minecraft.getInstance();
		return client.options.getCameraType() != CameraType.FIRST_PERSON || client.player != null && client.player.isPassenger();
	}
}
