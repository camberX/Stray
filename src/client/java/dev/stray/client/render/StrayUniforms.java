package dev.stray.client.render;

import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.pipeline.BindGroupLayout;
import java.nio.ByteBuffer;
//? if >=26.3 {
import net.minecraft.client.renderer.DynamicGpuDataStorage;
import net.minecraft.client.renderer.DynamicGpuDataStorageMapped;
//?} else {
/*import net.minecraft.client.renderer.DynamicUniformStorage;*///?}

/**
 * Focus, world tint, fog density, the top-down cut and Monochrome share one std140 block.
 * Values go through the same per-frame mapped ring buffer vanilla uses for its
 * dynamic transforms, so writing works mid-pass on both OpenGL and Vulkan.
 */
public final class StrayUniforms {
	private static final String BLOCK = """
		#ifndef STRAY_BLOCK
		#define STRAY_BLOCK
		layout(std140) uniform StrayBlock {
		    vec4 u_StrayCut;
		    vec4 u_WorldTint;
		    vec4 u_StrayMisc;
		    vec4 u_StrayMono;
		    vec4 u_StrayMono2;
		};
		#endif
		""";

	private static final int BLOCK_BYTES = 80;
	private static BindGroupLayout layout;
	//? if >=26.3 {
	private static DynamicGpuDataStorageMapped<Block> storage;
	//?} else {
	/*private static DynamicUniformStorage<Block> storage;*///?}
	private static float tintRed;
	private static float tintGreen;
	private static float tintBlue;
	private static float tintStrength;
	private static float focus;
	private static float fog;
	/** Monochrome: accent rgb and on; splash hue, width, on and contrast. */
	private static Mono mono = new Mono(0f, 0f, 0f, 0f, 0f, 0f, 0f, 1f);

	/** A record, not an array, so equal values dedupe within the frame like the rest. */
	private record Mono(float r, float g, float b, float on, float hue, float width, float splash, float contrast) {
	}

	private StrayUniforms() {
	}

	private record Block(
		float tintRed, float tintGreen, float tintBlue, float tintStrength,
		float focus, float fog, Mono mono
	//? if >=26.3 {
	) implements DynamicGpuDataStorage.DynamicGpuData {
	//?} else {
	/*) implements DynamicUniformStorage.DynamicUniform {*///?}
		@Override
		public void write(ByteBuffer buffer) {
			int base = buffer.position();
			// The top-down cut is off.
			vec4(buffer, base, 0f, 0f, 0f, 0f);
			vec4(buffer, base + 16, tintRed, tintGreen, tintBlue, tintStrength);
			vec4(buffer, base + 32, focus, fog, 0f, 0f);
			vec4(buffer, base + 48, mono.r(), mono.g(), mono.b(), mono.on());
			vec4(buffer, base + 64, mono.hue(), mono.width(), mono.splash(), mono.contrast());
		}

		private static void vec4(ByteBuffer buffer, int at, float x, float y, float z, float w) {
			buffer.putFloat(at, x);
			buffer.putFloat(at + 4, y);
			buffer.putFloat(at + 8, z);
			buffer.putFloat(at + 12, w);
		}
	}

	public static BindGroupLayout layout() {
		BindGroupLayout current = layout;
		if (current == null) {
			current = RenderCompat.uniform("StrayBlock");
			layout = current;
		}
		return current;
	}

	public static String insertBlock(String source) {
		if (source == null || source.contains("STRAY_BLOCK")) {
			return source;
		}
		int version = source.indexOf("#version");
		if (version < 0) {
			return BLOCK + "\n" + source;
		}
		int at = source.indexOf('\n', version);
		if (at < 0) {
			return source + "\n" + BLOCK;
		}
		at++;
		while (source.startsWith("#extension", at)) {
			int next = source.indexOf('\n', at);
			if (next < 0) {
				break;
			}
			at = next + 1;
		}
		return source.substring(0, at) + BLOCK + "\n" + source.substring(at);
	}

	public static void tint(float red, float green, float blue, float strength) {
		tintRed = red;
		tintGreen = green;
		tintBlue = blue;
		tintStrength = strength;
	}

	public static void focus(float enabled) {
		focus = enabled;
	}

	public static void fog(float enabled) {
		fog = enabled;
	}

	public static void monochrome(float r, float g, float b, float on, float hue, float width, float splash, float contrast) {
		mono = new Mono(r, g, b, on, hue, width, splash, contrast);
	}

	/** Writes the current values (deduplicated within the frame) and returns their slice. */
	public static GpuBufferSlice upload() {
		if (storage == null) {
			//? if >=26.3 {
			storage = new DynamicGpuDataStorageMapped<>("Stray block UBO", BLOCK_BYTES, 128, 64);
			//?} else {
			/*storage = new DynamicUniformStorage<>("Stray block UBO", BLOCK_BYTES, 64);*///?}
		}
		//? if >=26.3 {
		return storage.writeData(new Block(tintRed, tintGreen, tintBlue, tintStrength, focus, fog, mono));
		//?} else {
		/*return storage.writeUniform(new Block(tintRed, tintGreen, tintBlue, tintStrength, focus, fog, mono));*///?}
	}

	/** Called once per frame together with vanilla's dynamic uniforms. */
	public static void endFrame() {
		if (storage != null) {
			storage.endFrame();
		}
	}
}
