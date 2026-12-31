package dev.stray.client.visual;

import java.awt.image.BufferedImage;
import java.awt.image.IndexColorModel;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;

/** Picks up to 255 colours for one GIF frame (median cut on 5 bits a channel); one more is see-through. */
final class CapePalette {
	/** Index of the see-through colour. */
	static final int CLEAR = 255;
	private static final int CELLS = 1 << 15;

	private CapePalette() {
	}

	/** {@code pixels}: opaque, or 0 for see-through. */
	static BufferedImage index(int[] pixels, int width, int height) {
		int[] count = new int[CELLS];
		long[] red = new long[CELLS];
		long[] green = new long[CELLS];
		long[] blue = new long[CELLS];
		for (int color : pixels) {
			if (color != 0) {
				int cell = cell(color);
				count[cell]++;
				red[cell] += color >> 16 & 255;
				green[cell] += color >> 8 & 255;
				blue[cell] += color & 255;
			}
		}
		int used = 0;
		int[] cells = new int[CELLS];
		for (int cell = 0; cell < CELLS; cell++) {
			if (count[cell] > 0) {
				cells[used++] = cell;
			}
		}

		List<Box> boxes = new ArrayList<>();
		if (used > 0) {
			boxes.add(new Box(cells, 0, used, count));
		}
		while (boxes.size() < CLEAR) {
			Box widest = boxes.stream().filter(box -> box.to - box.from > 1).max(Comparator.comparingLong(box -> box.weight)).orElse(null);
			if (widest == null) {
				break;
			}
			boxes.remove(widest);
			int middle = widest.split(cells, count);
			boxes.add(new Box(cells, widest.from, middle, count));
			boxes.add(new Box(cells, middle, widest.to, count));
		}

		byte[] r = new byte[256];
		byte[] g = new byte[256];
		byte[] b = new byte[256];
		byte[] a = new byte[256];
		Arrays.fill(a, 0, CLEAR, (byte) 255);
		byte[] lookup = new byte[CELLS];
		for (int i = 0; i < boxes.size(); i++) {
			Box box = boxes.get(i);
			long rs = 0;
			long gs = 0;
			long bs = 0;
			long n = 0;
			for (int c = box.from; c < box.to; c++) {
				int cell = cells[c];
				rs += red[cell];
				gs += green[cell];
				bs += blue[cell];
				n += count[cell];
				lookup[cell] = (byte) i;
			}
			r[i] = (byte) (rs / n);
			g[i] = (byte) (gs / n);
			b[i] = (byte) (bs / n);
		}
		byte[] out = new byte[pixels.length];
		for (int i = 0; i < pixels.length; i++) {
			out[i] = pixels[i] == 0 ? (byte) CLEAR : lookup[cell(pixels[i])];
		}
		BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_BYTE_INDEXED, new IndexColorModel(8, 256, r, g, b, a));
		image.getRaster().setDataElements(0, 0, width, height, out);
		return image;
	}

	private static int cell(int color) {
		return (color >> 19 & 31) << 10 | (color >> 11 & 31) << 5 | color >> 3 & 31;
	}

	/** A run of colour cells that ends up as one colour. */
	private static final class Box {
		final int from;
		final int to;
		/** Pixels in it times how far its colours spread: what is worth splitting next. */
		final long weight;
		private final int shift;

		Box(int[] cells, int from, int to, int[] count) {
			this.from = from;
			this.to = to;
			int widest = -1;
			int axis = 0;
			long pixels = 0;
			for (int s = 0; s <= 10; s += 5) {
				int low = 31;
				int high = 0;
				for (int i = from; i < to; i++) {
					int value = cells[i] >> s & 31;
					low = Math.min(low, value);
					high = Math.max(high, value);
				}
				if (high - low > widest) {
					widest = high - low;
					axis = s;
				}
			}
			for (int i = from; i < to; i++) {
				pixels += count[cells[i]];
			}
			shift = axis;
			weight = pixels * widest;
		}

		/** Sorts the cells along the widest channel and returns where half of the pixels are. */
		int split(int[] cells, int[] count) {
			long[] keys = new long[to - from];
			long total = 0;
			for (int i = from; i < to; i++) {
				keys[i - from] = (long) (cells[i] >> shift & 31) << 32 | cells[i];
				total += count[cells[i]];
			}
			Arrays.sort(keys);
			long seen = 0;
			int middle = 0;
			for (int i = 0; i < keys.length; i++) {
				cells[from + i] = (int) keys[i];
				if (seen * 2 < total) {
					middle = i + 1;
				}
				seen += count[cells[from + i]];
			}
			return from + Math.max(1, Math.min(keys.length - 1, middle));
		}
	}
}
