package dev.stray.client.render;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.commands.CommandEncoder;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import com.mojang.renderpearl.api.pipeline.IndexType;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import dev.stray.Stray;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.OptionalDouble;

/**
 * Drifting haze in a vein of blocks and one clean line around it. The veins are drawn into a layer
 * of their own first; the line then follows that layer's edge, so no edge inside a vein or at its
 * back shows.
 */
final class VeinHaze {
	private static final float NEAR = 0.05f;
	/** Pulled this much towards the camera, so the faces don't flicker against the blocks they lie on. */
	private static final float SHRINK = 1f - 1f / 512f;
	/** The haze repeats after this many blocks; world positions stay small enough to be exact. */
	private static final int REPEAT = 1024;

	private record Vein(EspGpu.Uploaded mesh, int argb, boolean through) {
	}

	private static final List<Vein> VEINS = new ArrayList<>();
	private static final Matrix4f PROJECTION = new Matrix4f();
	private static final RenderPipeline[] FILL = new RenderPipeline[2];
	private static RenderPipeline outline;
	private static TextureTarget layer;
	private static Vec3 eye = Vec3.ZERO;
	private static boolean failed;

	private VeinHaze() {
	}

	static boolean ready() {
		return !failed && EspGpu.ready();
	}

	/** A new frame: forgets the last one's veins. */
	static void begin(LevelRenderContext context) {
		VEINS.clear();
		eye = context.levelState().cameraRenderState.pos;
		PROJECTION.set(context.levelState().cameraRenderState.projectionMatrix);
	}

	/** Asks for a mesh this frame, over the ones before it. {@code argb}'s opacity is how thick the haze is. */
	static void add(EspGpu.Uploaded mesh, int argb, boolean through) {
		if (mesh.data().quads() > 0 && !PovCapture.capturing()) {
			VEINS.add(new Vein(mesh, argb, through));
		}
	}

	/** After the world is drawn, with no render pass open and the depth buffer still whole. */
	static void draw() {
		if (VEINS.isEmpty()) {
			return;
		}
		RenderTarget main = Minecraft.getInstance().gameRenderer.mainRenderTarget();
		try {
			if (main != null && main.getColorTextureView() != null && main.getDepthTextureView() != null) {
				draw(main);
			}
		} catch (RuntimeException e) {
			failed = true;
			Stray.LOGGER.warn("Vein haze: drawing failed, using plain outlines instead", e);
		} finally {
			VEINS.clear();
		}
	}

	private static void draw(RenderTarget main) {
		Matrix4f view = RenderSystem.getModelViewMatrixCopy();
		Matrix4f screen = new Matrix4f(PROJECTION).mul(view);
		Matrix4f nearer = new Matrix4f().scaling(SHRINK).mul(view);
		Matrix4f extra = new Matrix4f().m00(HazeNoise.time());
		int[] area = {main.width, main.height, 0, 0};
		List<Vein> visible = new ArrayList<>(VEINS.size());
		List<GpuBufferSlice> uniforms = new ArrayList<>(VEINS.size());
		int quads = 0;
		for (Vein vein : VEINS) {
			EspGpu.Data data = vein.mesh.data();
			if (!spread(area, data.bounds(), screen, main.width, main.height)) {
				continue;
			}
			visible.add(vein);
			quads = Math.max(quads, data.quads());
			Vector3f offset = new Vector3f((float) (data.x() - eye.x), (float) (data.y() - eye.y), (float) (data.z() - eye.z));
			Vector3f world = new Vector3f(wrap(data.x()), wrap(data.y()), wrap(data.z()));
			uniforms.add(RenderSystem.getDynamicUniforms().writeTransform(new Matrix4f(nearer).translate(offset), EspGpu.color(vein.argb), world, extra));
		}
		if (visible.isEmpty()) {
			return;
		}
		if (outline == null) {
			prepare();
		}
		if (layer == null || layer.width != main.width || layer.height != main.height) {
			RenderCompat.destroy(layer);
			layer = RenderCompat.colorDepthTarget("stray veins", main.width, main.height);
		}
		GpuTextureView noise = HazeNoise.texture();
		// Made before the passes open: nothing can be uploaded inside one.
		GpuBuffer indices = EspGpu.quads(quads);
		CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
		encoder.clearColorAndDepthTextures(layer.getColorTexture(), RenderCompat.CLEAR_TRANSPARENT, layer.getDepthTexture(), 0.0);
		fill(encoder, visible, uniforms, indices, noise, main.getDepthTextureView(), false);
		// Through walls the world doesn't count, but the nearest face of the veins still does.
		fill(encoder, visible, uniforms, indices, noise, layer.getDepthTextureView(), true);
		try (RenderPass pass = encoder.createRenderPass(() -> "Stray vein outline", main.getColorTextureView(), Optional.empty())) {
			RenderCompat.setPipeline(pass, outline);
			bind(pass, "InSampler", layer.getColorTextureView(), FilterMode.NEAREST, false);
			pass.enableScissor(area[0], area[1], area[2] - area[0], area[3] - area[1]);
			pass.draw(3, 1, 0, 0);
			pass.disableScissor();
		}
	}

	private static void fill(CommandEncoder encoder, List<Vein> veins, List<GpuBufferSlice> uniforms, GpuBuffer indices, GpuTextureView noise, GpuTextureView depth, boolean through) {
		if (veins.stream().noneMatch(vein -> vein.through == through)) {
			return;
		}
		try (RenderPass pass = encoder.createRenderPass(() -> "Stray veins", layer.getColorTextureView(), Optional.empty(), depth, OptionalDouble.empty())) {
			RenderSystem.bindDefaultUniforms(pass);
			RenderCompat.setPipeline(pass, FILL[through ? 1 : 0]);
			bind(pass, "NoiseSampler", noise, FilterMode.LINEAR, true);
			pass.setIndexBuffer(indices, IndexType.INT);
			for (int i = 0; i < veins.size(); i++) {
				Vein vein = veins.get(i);
				if (vein.through == through) {
					pass.setUniform("DynamicTransforms", uniforms.get(i));
					pass.setVertexBuffer(0, vein.mesh.fill().slice());
					pass.drawIndexed(vein.mesh.data().quads() * 6, 1, 0, 0, 0);
				}
			}
		}
	}

	private static float wrap(double at) {
		return Math.floorMod((long) at, REPEAT);
	}

	private static void bind(RenderPass pass, String name, GpuTextureView view, FilterMode filter, boolean repeat) {
		var samplers = RenderSystem.getSamplerCache();
		var sampler = repeat ? samplers.getRepeat(filter) : samplers.getClampToEdge(filter);
		//? if >=26.3 {
		pass.setUniform(name, view, sampler);
		//?} else {
		/*pass.bindTexture(name, view, sampler);*///?}
	}

	/** Grows {@code area} (left, bottom, right, top in pixels) by where the box is on screen; false when it is out of view. */
	private static boolean spread(int[] area, AABB box, Matrix4f screen, int width, int height) {
		float left = 1f;
		float bottom = 1f;
		float right = -1f;
		float top = -1f;
		int behind = 0;
		for (int i = 0; i < 8; i++) {
			Vector4f at = screen.transform(new Vector4f((float) (((i & 1) == 0 ? box.minX : box.maxX) - eye.x),
				(float) (((i & 2) == 0 ? box.minY : box.maxY) - eye.y), (float) (((i & 4) == 0 ? box.minZ : box.maxZ) - eye.z), 1f));
			if (at.w < NEAR) {
				behind++;
				continue;
			}
			left = Math.min(left, at.x / at.w);
			bottom = Math.min(bottom, at.y / at.w);
			right = Math.max(right, at.x / at.w);
			top = Math.max(top, at.y / at.w);
		}
		if (behind == 8) {
			return false;
		}
		if (behind > 0) {
			// Reaches past the camera: it can be anywhere on screen.
			left = bottom = -1f;
			right = top = 1f;
		} else if (left >= 1f || bottom >= 1f || right <= -1f || top <= -1f) {
			return false;
		}
		int slack = 4 + height / 100; // the line, and view bobbing
		area[0] = Math.max(0, Math.min(area[0], (int) ((left * 0.5f + 0.5f) * width) - slack));
		area[1] = Math.max(0, Math.min(area[1], (int) ((bottom * 0.5f + 0.5f) * height) - slack));
		area[2] = Math.min(width, Math.max(area[2], (int) ((right * 0.5f + 0.5f) * width) + slack));
		area[3] = Math.min(height, Math.max(area[3], (int) ((top * 0.5f + 0.5f) * height) + slack));
		return true;
	}

	private static void prepare() {
		for (int through = 0; through < 2; through++) {
			FILL[through] = RenderPipeline.builder()
				.withLocation(Stray.id("pipeline/vein_haze" + (through == 1 ? "_through" : "")))
				.withVertexShader(Stray.id("core/vein_haze"))
				.withFragmentShader(Stray.id("core/vein_haze"))
				.withBindGroupLayout(BindGroupLayouts.PROJECTION)
				.withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS)
				.withBindGroupLayout(RenderCompat.sampler("NoiseSampler"))
				.withVertexBinding(0, DefaultVertexFormat.POSITION_COLOR)
				.withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
				.withDepthStencilState(new DepthStencilState(DepthStencilState.DEFAULT.depthTest(), through == 1))
				.withColorTargetState(RenderCompat.opaqueTarget())
				.withCull(true)
				.build();
		}
		outline = RenderCompat.screenQuad(Stray.id("pipeline/vein_outline"), Stray.id("post/vein_outline"))
			.withBindGroupLayout(BindGroupLayouts.IN_SAMPLER)
			.withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
			.build();
	}
}
