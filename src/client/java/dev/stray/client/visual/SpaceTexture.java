package dev.stray.client.visual;

import com.mojang.blaze3d.platform.NativeImage;
import dev.stray.Stray;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;

import java.util.function.Supplier;

/**
 * A square picture for Space Roof's shaders that is worked out once on a background thread and
 * then put on the GPU; the shaders do without it until then.
 */
final class SpaceTexture {
	private final Identifier id;
	private final String name;
	private final int size;
	private final Supplier<int[]> maker;
	/** For the log: what is built, the texture, and what happens without it. */
	private final String subject;
	private final String texture;
	private final String instead;
	private volatile int[] pixels;
	private boolean started;
	private boolean uploaded;

	SpaceTexture(Identifier id, String name, int size, Supplier<int[]> maker, String subject, String texture, String instead) {
		this.id = id;
		this.name = name;
		this.size = size;
		this.maker = maker;
		this.subject = subject;
		this.texture = texture;
		this.instead = instead;
	}

	/** True once the texture is on the GPU; starts building it on first call. */
	boolean ready() {
		if (uploaded) {
			return true;
		}
		if (!started) {
			started = true;
			Thread thread = new Thread(this::build, "Stray space " + name);
			thread.setDaemon(true);
			thread.setPriority(Thread.MIN_PRIORITY);
			thread.start();
		}
		int[] done = pixels;
		if (done == null) {
			return false;
		}
		try {
			upload(id, name, size, done);
			uploaded = true;
		} catch (RuntimeException e) {
			Stray.LOGGER.warn("Space roof: {} texture failed, {}", texture, instead, e);
		}
		pixels = null;
		return uploaded;
	}

	private void build() {
		try {
			pixels = maker.get();
		} catch (RuntimeException e) {
			Stray.LOGGER.warn("Space roof: building the {} failed, {}", subject, instead, e);
		}
	}

	static void upload(Identifier id, String name, int size, int[] pixels) {
		NativeImage image = new NativeImage(size, size, false);
		for (int y = 0; y < size; y++) {
			for (int x = 0; x < size; x++) {
				image.setPixel(x, y, pixels[y * size + x]);
			}
		}
		DynamicTexture texture = new DynamicTexture(() -> "stray-space-" + name, image);
		Minecraft.getInstance().getTextureManager().register(id, texture);
		texture.upload();
	}

	/** 0 to 1 as a colour channel. */
	static int channel(float value) {
		return Math.round(Math.clamp(value, 0f, 1f) * 255f);
	}
}
