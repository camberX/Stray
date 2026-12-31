package dev.stray.client.render;

import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.buffers.Std140SizeCalculator;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
//? if >=26.3 {
import com.mojang.renderpearl.api.pipeline.ShaderType;
//?}
import com.mojang.blaze3d.systems.RenderSystem;
import dev.stray.Stray;
import dev.stray.client.config.StrayConfig;
import net.minecraft.client.renderer.PostPass;
import net.minecraft.client.renderer.UniformValue;
import net.minecraft.resources.Identifier;
import org.joml.Vector2f;
import org.lwjgl.system.MemoryStack;

import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/**
 * Rewrites the glow-blur UBO each frame so the Radius slider reaches the
 * post shader. Vanilla bakes JSON uniforms once when the pass is built.
 */
public final class GlowBlurRadius {
	public static final float MIN = 2f;
	public static final float MAX = 32f;
	public static final float DEFAULT = 12f;
	private static final Identifier SHADER = Stray.id("post/glow_blur");
	private static final IdentityHashMap<PostPass, Vector2f> DIRECTIONS = new IdentityHashMap<>();

	private GlowBlurRadius() {
	}

	public static float current() {
		StrayConfig config = StrayConfig.get();
		float radius = MIN;
		boolean any = false;
		if (config.playerVisuals.glowEnabled) {
			radius = Math.max(radius, StrayConfig.clamp(config.playerVisuals.glowRadius, MIN, MAX));
			any = true;
		}
		if (config.mobVisuals.glowEnabled) {
			radius = Math.max(radius, StrayConfig.clamp(config.mobVisuals.glowRadius, MIN, MAX));
			any = true;
		}
		if (config.starVisuals.glowEnabled) {
			radius = Math.max(radius, StrayConfig.clamp(config.starVisuals.glowRadius, MIN, MAX));
			any = true;
		}
		if (config.witherVisuals.glowEnabled) {
			radius = Math.max(radius, StrayConfig.clamp(config.witherVisuals.glowRadius, MIN, MAX));
			any = true;
		}
		return any ? radius : StrayConfig.clamp(config.mobVisuals.glowRadius, MIN, MAX);
	}

	public static boolean isGlowBlur(RenderPipeline pipeline) {
		//? if >=26.3 {
		return pipeline != null && SHADER.equals(pipeline.getShaders().get(ShaderType.FRAGMENT));
		//?} else {
		/*return pipeline != null && SHADER.equals(pipeline.getFragmentShader());*///?}
	}

	public static void register(PostPass pass, RenderPipeline pipeline, Map<String, List<UniformValue>> uniforms) {
		if (!isGlowBlur(pipeline) || uniforms == null) {
			return;
		}
		Vector2f dir = new Vector2f(1f, 0f);
		List<UniformValue> values = uniforms.get("BlurConfig");
		if (values != null) {
			for (UniformValue value : values) {
				if (value instanceof UniformValue.Vec2Uniform vec) {
					dir.set(vec.value());
				}
			}
		}
		DIRECTIONS.put(pass, dir);
	}

	public static void unregister(PostPass pass) {
		DIRECTIONS.remove(pass);
	}

	public static void apply(PostPass pass, Map<String, GpuBuffer> customUniforms) {
		Vector2f dir = DIRECTIONS.get(pass);
		if (dir == null || customUniforms == null) {
			return;
		}
		GpuBuffer buffer = customUniforms.get("BlurConfig");
		if (buffer == null || buffer.isClosed()) {
			return;
		}
		float radius = current();
		if (BlockOutlineGlow.cheapBlur()) {
			radius = Math.min(radius, 5f);
		}
		int size = new Std140SizeCalculator().putVec2().putFloat().get();
		if (buffer.size() < size) {
			return;
		}
		try (MemoryStack stack = MemoryStack.stackPush()) {
			RenderSystem.getDevice().createCommandEncoder().writeToBuffer(
				buffer.slice(),
				Std140Builder.onStack(stack, size)
					.putVec2(dir.x, dir.y)
					.putFloat(radius)
					.get()
			);
		}
	}
}
