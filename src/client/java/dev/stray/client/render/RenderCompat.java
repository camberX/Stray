package dev.stray.client.render;

import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.buffers.Std140SizeCalculator;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.BindGroupLayout;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.pipeline.UniformType;
import com.mojang.renderpearl.api.textures.GpuSampler;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import dev.stray.Stray;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.gizmos.GizmoProperties;
import net.minecraft.resources.Identifier;
import org.joml.Vector4f;
import org.joml.Vector4fc;
import org.lwjgl.system.MemoryStack;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

/**
 * Shared pieces of the 26.3 renderpearl pipeline API.
 */
public final class RenderCompat {
	public static final Vector4fc CLEAR_TRANSPARENT = new Vector4f(0f, 0f, 0f, 0f);

	private static final Map<Float, GpuBuffer[]> BLUR_CONFIGS = new HashMap<>();

	private RenderCompat() {
	}

	public static void setPipeline(RenderPass pass, RenderPipeline pipeline) {
		//? if >=26.3 {
		pass.setPipeline(RenderSystem.getCompiledPipeline(pipeline));
		//?} else {
		/*pass.setPipeline(pipeline);*///?}
	}

	public static TextureTarget colorTarget(String name, int width, int height) {
		//? if >=26.3 {
		return new TextureTarget(name, width, height, GpuFormat.RGBA8_UNORM, null);
		//?} else {
		/*return new TextureTarget(name, width, height, false, GpuFormat.RGBA8_UNORM);*///?}
	}

	public static TextureTarget colorDepthTarget(String name, int width, int height) {
		//? if >=26.3 {
		return new TextureTarget(name, width, height, GpuFormat.RGBA8_UNORM, GpuFormat.D32_FLOAT);
		//?} else {
		/*return new TextureTarget(name, width, height, true, GpuFormat.RGBA8_UNORM);*///?}
	}

	/** A colour at an opacity of 0 to 1. */
	static int argb(int rgb, float opacity) {
		return (Math.round(opacity * 255f) << 24) | (rgb & 0xFFFFFF);
	}

	static void top(GizmoProperties gizmo, boolean onTop) {
		if (onTop) {
			gizmo.setAlwaysOnTop();
		}
	}

	/** Frees the buffers of targets that are replaced; the missing ones are null. */
	static void destroy(TextureTarget... targets) {
		for (TextureTarget old : targets) {
			if (old != null) {
				old.destroyBuffers();
			}
		}
	}

	public static ColorTargetState opaqueTarget() {
		return new ColorTargetState(Optional.empty(), GpuFormat.RGBA8_UNORM, ColorTargetState.WRITE_ALL);
	}

	public static BindGroupLayout sampler(String name) {
		//? if >=26.3 {
		return BindGroupLayout.builder().withUniform(name, UniformType.COMBINED_IMAGE_SAMPLER).build();
		//?} else {
		/*return BindGroupLayout.builder().withSampler(name).build();*///?}
	}

	public static BindGroupLayout uniform(String name) {
		return BindGroupLayout.builder().withUniform(name, UniformType.UNIFORM_BUFFER).build();
	}

	public static void bind(RenderPass pass, String name, GpuTextureView view, GpuSampler sampler) {
		//? if >=26.3 {
		pass.setUniform(name, view, sampler);
		//?} else {
		/*pass.bindTexture(name, view, sampler);*///?}
	}

	/** Sideways and upwards settings of a blur shader for a radius, uploaded once and kept. */
	static GpuBuffer[] blurConfigs(float radius) {
		return BLUR_CONFIGS.computeIfAbsent(radius, r -> new GpuBuffer[] {blurConfig(1f, 0f, r), blurConfig(0f, 1f, r)});
	}

	private static GpuBuffer blurConfig(float x, float y, float radius) {
		int size = new Std140SizeCalculator().putVec2().putFloat().get();
		GpuBuffer made = RenderSystem.getDevice().createBuffer(() -> "stray blur config", GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_COPY_DST, size);
		try (MemoryStack stack = MemoryStack.stackPush()) {
			RenderSystem.getDevice().createCommandEncoder().writeToBuffer(made.slice(), Std140Builder.onStack(stack, size).putVec2(x, y).putFloat(radius).get());
		}
		return made;
	}

	public static RenderPipeline.Builder guiBlit(Identifier location, Identifier shader, BlendFunction blend) {
		return RenderPipeline.builder()
			.withLocation(location)
			.withVertexShader(shader)
			.withFragmentShader(shader)
			.withBindGroupLayout(BindGroupLayouts.PROJECTION)
			.withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS)
			.withBindGroupLayout(BindGroupLayouts.SAMPLER0)
			.withVertexBinding(0, DefaultVertexFormat.POSITION_TEX_COLOR)
			.withPrimitiveTopology(PrimitiveTopology.QUADS)
			.withColorTargetState(new ColorTargetState(blend));
	}

	/** A translucent GUI quad through the shader pair {@code core/<name>}. */
	public static RenderPipeline guiShader(String name) {
		return guiBlit(Stray.id("pipeline/" + name), Stray.id("core/" + name), BlendFunction.TRANSLUCENT).build();
	}

	/** Plain coloured triangles in the world, or lines as triangles that the shader makes as wide as they should be. */
	static RenderPipeline.Builder worldColor(String location, boolean lines) {
		RenderPipeline.Builder builder = RenderPipeline.builder()
			.withLocation(Stray.id(location))
			.withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
			.withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT));
		if (lines) {
			return builder.withVertexShader(Stray.id("core/esp_line"))
				.withFragmentShader("core/rendertype_lines")
				.withBindGroupLayout(BindGroupLayouts.GLOBALS)
				.withBindGroupLayout(BindGroupLayouts.PROJECTION)
				.withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS)
				.withBindGroupLayout(BindGroupLayouts.FOG)
				.withVertexBinding(0, DefaultVertexFormat.POSITION_COLOR_NORMAL_LINE_WIDTH);
		}
		return builder.withVertexShader("core/position_color")
			.withFragmentShader("core/position_color")
			.withBindGroupLayout(BindGroupLayouts.PROJECTION)
			.withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS)
			.withVertexBinding(0, DefaultVertexFormat.POSITION_COLOR);
	}

	public static RenderPipeline.Builder screenQuad(Identifier location, Identifier fragment) {
		return RenderPipeline.builder()
			.withLocation(location)
			.withVertexShader(Identifier.withDefaultNamespace("core/screenquad"))
			.withFragmentShader(fragment)
			.withPrimitiveTopology(PrimitiveTopology.TRIANGLES);
	}
}
