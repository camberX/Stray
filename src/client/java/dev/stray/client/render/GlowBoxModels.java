package dev.stray.client.render;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuSampler;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import dev.stray.Stray;
import dev.stray.client.config.EntityVisuals;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.lwjgl.system.MemoryUtil;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * The blur and molten haze of {@link GlowBox} inside a mob's model instead of a box. A box around
 * the mob is drawn, but only where the entity outline buffer holds its silhouette (see
 * {@link MobGlowRenderer#hazed}), with a line around that silhouette.
 */
public final class GlowBoxModels {
	/** Arms, weapons and swings reach out of the hitbox; the box only has to be big enough. */
	private static final double REACH = 1.0;
	/** Swirls per block: a mob is small, so finer ones than in the boxes. */
	private static final float DETAIL = 1.8f;

	/** {@code line} is the colour the silhouette has in the outline buffer, with the line's opacity. */
	private record Model(AABB box, int id, EntityVisuals visuals, int line) {
	}

	private static final List<Model> MODELS = new ArrayList<>();
	private static RenderPipeline pipeline;
	private static GpuBuffer cube;
	private static boolean failed;

	private GlowBoxModels() {
	}

	/** Asks for the haze in a mob that is drawn this frame. */
	public static void add(Entity entity, float partialTick, int outline) {
		EntityVisuals visuals = failed || PovCapture.capturing() ? null : MobGlowRenderer.outlineVisuals(entity);
		if (visuals != null) {
			AABB box = entity.getBoundingBox().move(entity.getPosition(partialTick).subtract(entity.position()));
			MODELS.add(new Model(box.inflate(REACH), entity.getId(), visuals, visuals.hazeOutline & 0xFF000000 | outline & 0xFFFFFF));
		}
	}

	/** Once the silhouettes are in {@code mask}, with no render pass open. */
	public static void draw(RenderTarget mask) {
		if (MODELS.isEmpty() || PovCapture.capturing()) {
			return;
		}
		RenderTarget main = Minecraft.getInstance().gameRenderer.mainRenderTarget();
		try {
			if (mask != null && mask.getColorTextureView() != null && main.getColorTextureView() != null && StrayShaders.ready()) {
				draw(main, mask);
			}
		} catch (RuntimeException e) {
			failed = true;
			Stray.LOGGER.warn("Mob haze: drawing failed, turned off until the next start", e);
		} finally {
			MODELS.clear();
		}
	}

	private static void draw(RenderTarget main, RenderTarget mask) {
		Matrix4f view = RenderSystem.getModelViewMatrixCopy();
		Matrix4f screen = new Matrix4f(GlowBox.PROJECTION).mul(view);
		List<int[]> rects = new ArrayList<>();
		List<Model> visible = new ArrayList<>();
		// They share one blurred picture, so the strongest blur counts.
		float blur = 0f;
		for (Model model : MODELS) {
			int[] rect = GlowBox.onScreen(model.box, model.visuals.hazeAmount, screen, main.width, main.height);
			if (rect != null) {
				rects.add(rect);
				visible.add(model);
				blur = Math.max(blur, model.visuals.hazeBlur);
			}
		}
		if (visible.isEmpty()) {
			return;
		}
		GpuTextureView blurred = GlowBoxBlur.blur(main, GlowBoxBlur.MODELS, rects, GlowBox.width(blur, main.height));
		GpuTextureView noise = HazeNoise.texture();
		List<GpuBufferSlice> uniforms = new ArrayList<>(visible.size());
		for (Model model : visible) {
			AABB box = model.box;
			int tint = model.visuals.hazeColor;
			int line = model.line;
			float width = Math.clamp(model.visuals.hazeWidth * main.height / 1080f, 1f, 16f);
			Vector4f state = new Vector4f(HazeNoise.time(), main.width, main.height, model.visuals.hazeAmount);
			Vector3f from = box.getMinPosition().subtract(GlowBox.eye).toVector3f();
			Vector3f size = new Vector3f((float) box.getXsize(), (float) box.getYsize(), (float) box.getZsize());
			// What the haze needs per mob rides in the texture matrix, which nothing else uses here.
			Matrix4f extra = new Matrix4f(
				size.x * DETAIL, size.y * DETAIL, size.z * DETAIL, 0f,
				(tint >> 16 & 255) / 255f, (tint >> 8 & 255) / 255f, (tint & 255) / 255f, (tint >>> 24) / 255f,
				(line >> 16 & 255) / 255f, (line >> 8 & 255) / 255f, (line & 255) / 255f, (line >>> 24) / 255f,
				width, 0f, 0f, 1f);
			// Each mob has its own swirls, and they move along with it.
			float seed = Math.floorMod(model.id, 199) * 1.37f;
			uniforms.add(RenderSystem.getDynamicUniforms().writeTransform(new Matrix4f(view).translate(from).scale(size), state, new Vector3f(seed, 0f, seed), extra));
		}
		if (pipeline == null) {
			prepare();
		}
		GpuSampler linear = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR);
		try (RenderPass pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(() -> "Stray mob haze", main.getColorTextureView(), Optional.empty())) {
			RenderSystem.bindDefaultUniforms(pass);
			RenderCompat.setPipeline(pass, pipeline);
			RenderCompat.bind(pass, "Sampler0", blurred, linear);
			RenderCompat.bind(pass, "NoiseSampler", noise, RenderSystem.getSamplerCache().getRepeat(FilterMode.LINEAR));
			RenderCompat.bind(pass, "MaskSampler", mask.getColorTextureView(), RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST));
			pass.setVertexBuffer(0, cube.slice());
			for (GpuBufferSlice uniform : uniforms) {
				pass.setUniform("DynamicTransforms", uniform);
				pass.draw(36, 1, 0, 0);
			}
		}
	}

	private static void prepare() {
		int stride = DefaultVertexFormat.POSITION.getVertexSize();
		ByteBuffer data = MemoryUtil.memCalloc(36 * stride).order(ByteOrder.nativeOrder());
		try {
			int at = 0;
			for (int axis = 0; axis < 3; axis++) {
				int u = 1 << (axis + 1) % 3;
				int v = 1 << (axis + 2) % 3;
				for (int side = 0; side < 2; side++) {
					int o = side << axis;
					// Wound to face inwards: the far sides are drawn, so it also works from inside the box.
					int[] face = side == 1 ? new int[] {o, o | v, o | u | v, o | u} : new int[] {o, o | u, o | u | v, o | v};
					for (int corner : GlowBox.QUAD) {
						for (int i = 0; i < 3; i++) {
							data.putFloat(at + 4 * i, face[corner] >> i & 1);
						}
						at += stride;
					}
				}
			}
			cube = RenderSystem.getDevice().createBuffer(() -> "Stray mob haze", GpuBuffer.USAGE_VERTEX, data);
		} finally {
			MemoryUtil.memFree(data);
		}
		pipeline = RenderPipeline.builder()
			.withLocation(Stray.id("pipeline/mob_haze"))
			.withVertexShader(Stray.id("core/world_frost"))
			.withFragmentShader(Stray.id("core/world_frost"))
			.withShaderDefine("MODEL")
			.withBindGroupLayout(BindGroupLayouts.PROJECTION)
			.withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS)
			.withBindGroupLayout(BindGroupLayouts.SAMPLER0)
			.withBindGroupLayout(RenderCompat.sampler("NoiseSampler"))
			.withBindGroupLayout(RenderCompat.sampler("MaskSampler"))
			.withVertexBinding(0, DefaultVertexFormat.POSITION)
			.withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
			.withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
			.withCull(true)
			.build();
	}
}
