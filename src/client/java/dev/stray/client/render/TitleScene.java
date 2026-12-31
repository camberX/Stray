package dev.stray.client.render;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import dev.stray.Stray;
import dev.stray.client.ui.ExMotion;
import dev.stray.client.ui.SignatureLook;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.CubeMap;
import net.minecraft.resources.Identifier;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

import java.util.Optional;

/**
 * The main menu backgrounds that are drawn into the game's picture before the GUI, not as part
 * of it: that way the menu's glass has something behind it to blur.
 */
public final class TitleScene {
	public enum Scene {
		MOLTEN, PANORAMA
	}

	/** Vanilla's panorama: looking down a little, turning 2 degrees a second at full speed. */
	private static final float PITCH = 10f;
	private static final float TURN = 2f;

	private static Scene wanted;
	private static float shade;
	private static boolean failed;
	private static RenderPipeline molten;
	private static CubeMap panorama;

	private TitleScene() {
	}

	/**
	 * Asks for a scene behind this frame's GUI. {@code left} is how much darker the haze gets on
	 * the left, 0 to 1. False when it can't be drawn and the caller has to draw something itself.
	 */
	static boolean show(Scene scene, float left) {
		if (failed || !StrayShaders.ready()) {
			return false;
		}
		wanted = scene;
		shade = left;
		return true;
	}

	/** Draws the scene asked for this frame, if any. Runs right before the GUI. */
	static boolean draw() {
		Scene scene = wanted;
		wanted = null;
		RenderTarget main = Minecraft.getInstance().gameRenderer.mainRenderTarget();
		if (scene == null || main == null || main.getColorTextureView() == null) {
			return false;
		}
		try {
			if (scene == Scene.PANORAMA) {
				panorama();
			} else {
				molten(main);
			}
			return true;
		} catch (RuntimeException e) {
			failed = true;
			Stray.LOGGER.warn("Main menu background: drawing failed, using the plain one instead", e);
			return false;
		}
	}

	private static void panorama() {
		if (panorama == null) {
			panorama = new CubeMap(Identifier.withDefaultNamespace("textures/gui/title/background/panorama"));
		}
		float speed = Minecraft.getInstance().options.panoramaSpeed().get().floatValue();
		panorama.render(PITCH, ExMotion.reduced() ? 0f : HazeNoise.time() * TURN * speed % 360f);
	}

	private static void molten(RenderTarget main) {
		if (molten == null) {
			molten = RenderCompat.screenQuad(Stray.id("pipeline/title_molten"), Stray.id("post/title_molten"))
				.withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS)
				.withBindGroupLayout(RenderCompat.sampler("NoiseSampler"))
				.withColorTargetState(RenderCompat.opaqueTarget())
				.build();
		}
		int accent = SignatureLook.accent();
		float[] haze = dev.stray.client.ui.MoltenMenu.haze();
		Vector4f color = new Vector4f((accent >> 16 & 0xFF) / 255f, (accent >> 8 & 0xFF) / 255f, (accent & 0xFF) / 255f, 1f);
		Matrix4f extra = new Matrix4f().m00(ExMotion.reduced() ? 0f : HazeNoise.time()).m01(main.width).m02(main.height).m03(shade)
			.m10(haze[0]).m11(haze[1]).m12(haze[2]).m13(haze[3]);
		GpuBufferSlice uniforms = RenderSystem.getDynamicUniforms().writeTransform(new Matrix4f(), color, new Vector3f(), extra);
		GpuTextureView noise = HazeNoise.texture();
		var sampler = RenderSystem.getSamplerCache().getRepeat(FilterMode.LINEAR);
		try (RenderPass pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(() -> "Stray main menu", main.getColorTextureView(), Optional.empty())) {
			RenderCompat.setPipeline(pass, molten);
			pass.setUniform("DynamicTransforms", uniforms);
			//? if >=26.3 {
			pass.setUniform("NoiseSampler", noise, sampler);
			//?} else {
			/*pass.bindTexture("NoiseSampler", noise, sampler);*///?}
			pass.draw(3, 1, 0, 0);
		}
	}
}
