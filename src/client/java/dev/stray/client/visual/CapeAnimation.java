package dev.stray.client.visual;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import dev.stray.Stray;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.util.Util;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Plays an animated cape. It only moves while somebody looks at it: every time the cape is drawn,
 * {@link #seen()} asks for the next frame, which is decoded off the render thread and then copied
 * over the part of the texture that changes. One frame is in memory at a time.
 */
final class CapeAnimation {
	private final GifDecoder.GifImage gif;
	private final DynamicTexture texture;
	private final int scale;
	private final AtomicBoolean busy = new AtomicBoolean();
	private volatile boolean closed;
	private int frame;
	/** When the frame that's showing has had its time ({@link System#nanoTime}). */
	private long due;

	private CapeAnimation(GifDecoder.GifImage gif, DynamicTexture texture, int scale) {
		this.gif = gif;
		this.texture = texture;
		this.scale = scale;
		this.due = System.nanoTime() + time(0);
	}

	/** Null when {@code gif} is null or doesn't belong on a texture of this size. */
	static CapeAnimation of(GifDecoder.GifImage gif, DynamicTexture texture) {
		if (gif == null) {
			return null;
		}
		NativeImage atlas = texture.getPixels();
		int scale = CapeGif.scaleOf(gif.getWidth(), gif.getHeight());
		boolean fits = atlas != null && scale > 0 && atlas.getWidth() == CapeAtlas.LAYOUT_W * scale && atlas.getHeight() == CapeAtlas.LAYOUT_H * scale;
		return fits ? new CapeAnimation(gif, texture, scale) : null;
	}

	private long time(int index) {
		return CapeGif.delay(gif, index) * 10_000_000L;
	}

	/** The cape is being drawn. */
	void seen() {
		if (closed || !busy.compareAndSet(false, true)) {
			return;
		}
		long wait = Math.max(0L, due - System.nanoTime());
		CompletableFuture.delayedExecutor(wait, TimeUnit.NANOSECONDS, Util.nonCriticalIoPool()).execute(this::next);
	}

	private void next() {
		if (closed) {
			return;
		}
		int next = (frame + 1) % gif.getFrameCount();
		int width = gif.getWidth();
		int height = gif.getHeight();
		int[] area = CapeGif.area(width, height, scale);
		NativeImage image = new NativeImage(area[0], area[1], true);
		try {
			CapeGif.paint(gif.getFrame(next), width, height, image, scale);
		} catch (RuntimeException exception) {
			// A damaged frame: the cape stays on the one before.
			Stray.LOGGER.debug("Animated cape stopped at frame {}", next, exception);
			closed = true;
			image.close();
			return;
		}
		// Between frames, never while something is being drawn.
		Minecraft.getInstance().execute(() -> {
			try (image) {
				if (!closed) {
					RenderSystem.getDevice().createCommandEncoder().writeToTexture(texture.getTexture(), image, 0, 0, 0, 0);
				}
			}
			frame = next;
			long now = System.nanoTime();
			due = Math.max(due + time(next), now);
			busy.set(false);
		});
	}

	/** The texture is about to go away. */
	void close() {
		closed = true;
	}
}
