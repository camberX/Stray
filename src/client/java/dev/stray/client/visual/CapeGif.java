package dev.stray.client.visual;

import com.mojang.blaze3d.platform.NativeImage;

import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageTypeSpecifier;
import javax.imageio.ImageWriter;
import javax.imageio.metadata.IIOMetadata;
import javax.imageio.metadata.IIOMetadataNode;
import javax.imageio.stream.ImageOutputStream;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.zip.CRC32;

/**
 * Animated capes. A cape is shared as a PNG, so the animation travels inside it: a small GIF in a
 * private PNG chunk. The PNG's own picture is the first frame, which is all that the website and
 * Stray versions without animated capes see.
 */
final class CapeGif {
	/** Lower case first letter: readers that don't know the chunk skip it. */
	private static final byte[] CHUNK = "stGf".getBytes(StandardCharsets.US_ASCII);
	/** 16x: a 160x256 face (1024x512 atlas). */
	static final int MAX_SCALE = 16;
	private static final int MIN_SCALE = 6;
	private static final int MAX_FRAMES = 240;
	/** Hundredths of a second. Frames shorter than this are merged into the one before. */
	private static final int MIN_DELAY = 3;
	/** The most a picked GIF may measure. */
	private static final int SOURCE_PIXELS = 4096 * 2160;
	/** The most a shared animation may measure: a full 1024x512 atlas. */
	private static final int SHARED_PIXELS = CapeAtlas.LAYOUT_W * MAX_SCALE * CapeAtlas.LAYOUT_H * MAX_SCALE;

	private CapeGif() {
	}

	static boolean isGif(byte[] bytes) {
		return bytes != null && bytes.length > 13 && bytes[0] == 'G' && bytes[1] == 'I' && bytes[2] == 'F' && bytes[3] == '8';
	}

	/** Opens a GIF somebody picked. */
	static GifDecoder.GifImage open(byte[] gif) throws IOException {
		GifDecoder.GifImage image = GifDecoder.read(gif, SOURCE_PIXELS);
		if (image.getFrameCount() < 1) {
			throw new IOException("GIF without frames");
		}
		return image;
	}

	/** How long a frame stays, in hundredths of a second. Like browsers, 0 and 1 mean 10. */
	static int delay(GifDecoder.GifImage image, int frame) {
		int delay = image.getDelay(frame);
		return delay < 2 ? 10 : delay;
	}

	static BufferedImage firstFrame(GifDecoder.GifImage image) {
		int width = image.getWidth();
		int height = image.getHeight();
		BufferedImage picture = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
		picture.setRGB(0, 0, width, height, image.getFrame(0), 0, width);
		return picture;
	}

	/** What a baked cape needs: the still PNG with the animation in it, and that first frame's atlas. */
	record Baked(NativeImage atlas, byte[] png) {
	}

	interface PngEncoder {
		byte[] encode(NativeImage image) throws IOException;
	}

	/**
	 * Cuts the picked part out of every frame and packs it so the PNG stays under {@code maxBytes}:
	 * first smaller, then with fewer frames. {@code crop} null keeps a ready-made cape texture whole.
	 */
	static Baked bake(byte[] gif, CapeCrop crop, int maxBytes, PngEncoder encoder) throws IOException {
		GifDecoder.GifImage source = open(gif);
		int sw = source.getWidth();
		int sh = source.getHeight();
		boolean whole = crop == null;
		CapeCrop cut = whole ? new CapeCrop(0f, 0f, 1f, 1f) : crop;
		float x = cut.x * sw;
		float y = cut.y * sh;
		float w = cut.w * sw;
		float h = cut.h * sh;
		int unitW = whole ? CapeAtlas.LAYOUT_W : CapeAtlas.FACE_W;
		int unitH = whole ? CapeAtlas.LAYOUT_H : CapeAtlas.FACE_H;
		int wanted = (int) Math.ceil(Math.max(w / unitW, h / unitH));
		int scale = Math.clamp(wanted, whole ? 1 : MIN_SCALE, MAX_SCALE);

		List<int[]> frames = new ArrayList<>();
		List<Integer> delays = new ArrayList<>();
		int step = (source.getFrameCount() + MAX_FRAMES - 1) / MAX_FRAMES;
		int shown = 0;
		for (int i = 0; i < source.getFrameCount(); i++) {
			boolean first = frames.isEmpty();
			if (first || i % step == 0 && shown >= MIN_DELAY) {
				frames.add(resample(source.getFrame(i), sw, sh, x, y, w, h, unitW * scale, unitH * scale));
				delays.add(0);
				shown = 0;
			}
			int delay = delay(source, i);
			shown += delay;
			delays.set(delays.size() - 1, Math.min(0xFFFF, delays.getLast() + delay));
		}

		while (true) {
			int width = unitW * scale;
			int height = unitH * scale;
			NativeImage atlas = new NativeImage(CapeAtlas.LAYOUT_W * scale, CapeAtlas.LAYOUT_H * scale, false);
			try {
				atlas.fillRect(0, 0, atlas.getWidth(), atlas.getHeight(), 0xFF000000);
				paint(frames.getFirst(), width, height, atlas, scale);
				byte[] png = encoder.encode(atlas);
				if (frames.size() > 1) {
					png = withAnimation(png, write(frames, delays, width, height));
				}
				if (png.length <= maxBytes) {
					return new Baked(atlas, png);
				}
				if (scale > MIN_SCALE) {
					double over = Math.sqrt(maxBytes / (double) png.length);
					int smaller = Math.clamp((int) (scale * over), MIN_SCALE, scale - 1);
					for (int i = 0; i < frames.size(); i++) {
						frames.set(i, resample(frames.get(i), width, height, 0, 0, width, height, unitW * smaller, unitH * smaller));
					}
					scale = smaller;
				} else if (frames.size() > 2) {
					halve(frames, delays);
				} else {
					throw new IOException("GIF doesn't fit");
				}
			} catch (IOException | RuntimeException | Error exception) {
				atlas.close();
				throw exception;
			}
			atlas.close();
		}
	}

	/** Drops every second frame; the one before stays up for its time. */
	private static void halve(List<int[]> frames, List<Integer> delays) {
		for (int i = 1; i < frames.size(); i++) {
			frames.remove(i);
			delays.set(i - 1, Math.min(0xFFFF, delays.get(i - 1) + delays.remove(i)));
		}
	}

	// ------------------------------------------------------------------ pixels

	/** The size an animation needs its atlas to be a multiple of, or 0 when it isn't a cape. */
	static int scaleOf(int width, int height) {
		int unitW = CapeAtlas.isVanillaLayout(width, height) ? CapeAtlas.LAYOUT_W : CapeAtlas.FACE_W;
		int unitH = unitW == CapeAtlas.LAYOUT_W ? CapeAtlas.LAYOUT_H : CapeAtlas.FACE_H;
		int scale = width / unitW;
		return scale >= 1 && scale <= MAX_SCALE && width == unitW * scale && height == unitH * scale ? scale : 0;
	}

	/** The part of the atlas a frame changes: all of a ready-made texture, else both faces and their edges. */
	static int[] area(int width, int height, int scale) {
		return CapeAtlas.isVanillaLayout(width, height)
			? new int[] {width, height}
			: new int[] {(CapeAtlas.FACE_U + CapeAtlas.FACE_W) * scale, (CapeAtlas.FACE_V + CapeAtlas.FACE_H) * scale};
	}

	/** Draws a frame into an atlas (or just its {@link #area}). */
	static void paint(int[] frame, int width, int height, NativeImage atlas, int scale) {
		boolean whole = CapeAtlas.isVanillaLayout(width, height);
		int at = whole ? 0 : scale;
		for (int y = 0; y < height; y++) {
			for (int x = 0; x < width; x++) {
				atlas.setPixel(at + x, at + y, frame[y * width + x] | 0xFF000000);
			}
		}
		if (!whole) {
			atlas.copyRect(scale, scale, (CapeAtlas.FACE_U - 1) * scale, 0, width, height, false, false);
			CapeAtlas.paintEdges(atlas, scale);
		}
	}

	/** Cuts a part out and scales it: averaged when it gets smaller, sharp when it gets bigger. See-through turns black. */
	private static int[] resample(int[] src, int sw, int sh, float x, float y, float w, float h, int dw, int dh) {
		int[] out = new int[dw * dh];
		for (int dy = 0; dy < dh; dy++) {
			int y0 = Math.clamp((int) (y + dy * h / dh), 0, sh - 1);
			int y1 = Math.max(y0 + 1, Math.clamp((int) (y + (dy + 1) * h / dh), 0, sh));
			for (int dx = 0; dx < dw; dx++) {
				int x0 = Math.clamp((int) (x + dx * w / dw), 0, sw - 1);
				int x1 = Math.max(x0 + 1, Math.clamp((int) (x + (dx + 1) * w / dw), 0, sw));
				int r = 0;
				int g = 0;
				int b = 0;
				for (int sy = y0; sy < y1; sy++) {
					for (int sx = x0; sx < x1; sx++) {
						int color = src[sy * sw + sx];
						if (color >>> 24 != 0) {
							r += color >> 16 & 255;
							g += color >> 8 & 255;
							b += color & 255;
						}
					}
				}
				int n = (y1 - y0) * (x1 - x0);
				out[dy * dw + dx] = 0xFF000000 | r / n << 16 | g / n << 8 | b / n;
			}
		}
		return out;
	}

	// ------------------------------------------------------------------ writing

	private static byte[] write(List<int[]> frames, List<Integer> delays, int width, int height) throws IOException {
		ImageWriter writer = ImageIO.getImageWritersByFormatName("gif").next();
		ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		try (ImageOutputStream out = ImageIO.createImageOutputStream(bytes)) {
			writer.setOutput(out);
			writer.prepareWriteSequence(null);
			// What is on screen so far: pixels that (nearly) stay the same are left see-through.
			int[] canvas = null;
			for (int i = 0; i < frames.size(); i++) {
				int[] pixels = frames.get(i).clone();
				if (canvas == null) {
					canvas = pixels.clone();
				} else {
					for (int p = 0; p < pixels.length; p++) {
						if (close(pixels[p], canvas[p])) {
							pixels[p] = 0;
						} else {
							canvas[p] = pixels[p];
						}
					}
				}
				BufferedImage image = CapePalette.index(pixels, width, height);
				IIOMetadata metadata = writer.getDefaultImageMetadata(new ImageTypeSpecifier(image), null);
				String format = metadata.getNativeMetadataFormatName();
				IIOMetadataNode root = (IIOMetadataNode) metadata.getAsTree(format);
				IIOMetadataNode control = (IIOMetadataNode) root.getElementsByTagName("GraphicControlExtension").item(0);
				control.setAttribute("disposalMethod", "doNotDispose");
				control.setAttribute("userInputFlag", "FALSE");
				control.setAttribute("transparentColorFlag", "TRUE");
				control.setAttribute("transparentColorIndex", String.valueOf(CapePalette.CLEAR));
				control.setAttribute("delayTime", String.valueOf(delays.get(i)));
				metadata.setFromTree(format, root);
				writer.writeToSequence(new IIOImage(image, null, metadata), null);
			}
			writer.endWriteSequence();
		} finally {
			writer.dispose();
		}
		return bytes.toByteArray();
	}

	private static boolean close(int a, int b) {
		return Math.abs((a >> 16 & 255) - (b >> 16 & 255)) <= 3
			&& Math.abs((a >> 8 & 255) - (b >> 8 & 255)) <= 3
			&& Math.abs((a & 255) - (b & 255)) <= 3;
	}

	// ------------------------------------------------------------------ the PNG chunk

	/** Puts the GIF in front of the PNG's last chunk. */
	private static byte[] withAnimation(byte[] png, byte[] gif) {
		int end = png.length - 12;
		CRC32 crc = new CRC32();
		crc.update(CHUNK);
		crc.update(gif);
		return ByteBuffer.allocate(png.length + gif.length + 12)
			.put(png, 0, end)
			.putInt(gif.length).put(CHUNK).put(gif).putInt((int) crc.getValue())
			.put(png, end, 12)
			.array();
	}

	/** The animation inside a cape PNG, or null for a still one or one that's broken. */
	static GifDecoder.GifImage animation(byte[] png) {
		byte[] gif = chunk(png);
		if (gif == null) {
			return null;
		}
		try {
			GifDecoder.GifImage image = GifDecoder.read(gif, SHARED_PIXELS);
			boolean good = image.getFrameCount() > 1 && image.getFrameCount() <= MAX_FRAMES && scaleOf(image.getWidth(), image.getHeight()) > 0;
			return good ? image : null;
		} catch (IOException | RuntimeException exception) {
			return null;
		}
	}

	private static byte[] chunk(byte[] png) {
		int at = 8;
		while (at + 12 <= png.length) {
			int length = ByteBuffer.wrap(png, at, 4).getInt();
			if (length < 0 || length > png.length - at - 12) {
				return null;
			}
			if (Arrays.equals(png, at + 4, at + 8, CHUNK, 0, 4)) {
				return Arrays.copyOfRange(png, at + 8, at + 8 + length);
			}
			at += length + 12;
		}
		return null;
	}
}
