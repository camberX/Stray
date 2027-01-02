package dev.stray.client.cs2.pack;

import dev.stray.client.cs2.s2.Vtex;
import dev.stray.client.cs2.skin.Assets;
import dev.stray.client.cs2.skin.Tex;

import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.zip.DataFormatException;
import java.util.zip.Inflater;

/**
 * Stray's own CS2 data pack: the files the knives need, taken once from a CS2 install so the
 * mod works without one. Text/model files are stored as-is; textures are stored decoded
 * (RGBA8 or RGBA half floats) at the size the knives use. Every entry is deflated.
 */
public final class Cs2Pack {
	public static final String MAGIC = "SCS2PAK1";
	public static final int RAW = 0;
	public static final int RGBA8 = 1;
	/** One mip of a CS2 texture in its own (block-compressed) format: w/h in the entry, format in the first byte. */
	public static final int VTEX = 3;

	record Entry(String path, int type, int w, int h, long offset, int compressed, int raw) {
	}

	private final RandomAccessFile file;
	private final Map<String, Entry> entries = new HashMap<>();
	private final List<String> paths = new ArrayList<>();
	private final Map<String, Tex> textures = new ConcurrentHashMap<>();

	public Cs2Pack(Path path) throws IOException {
		file = new RandomAccessFile(path.toFile(), "r");
		byte[] magic = new byte[8];
		file.readFully(magic);
		if (!MAGIC.equals(new String(magic, StandardCharsets.US_ASCII))) {
			throw new IOException("not a Stray CS2 pack");
		}
		int count = Integer.reverseBytes(file.readInt());
		int indexSize = Integer.reverseBytes(file.readInt());
		byte[] index = new byte[indexSize];
		file.readFully(index);
		ByteBuffer b = ByteBuffer.wrap(index).order(ByteOrder.LITTLE_ENDIAN);
		for (int i = 0; i < count; i++) {
			byte[] name = new byte[b.getShort() & 0xFFFF];
			b.get(name);
			String p = new String(name, StandardCharsets.UTF_8);
			Entry e = new Entry(p, b.get(), b.getShort() & 0xFFFF, b.getShort() & 0xFFFF, b.getLong(), b.getInt(), b.getInt());
			entries.put(p.toLowerCase(Locale.ROOT), e);
			paths.add(p);
		}
	}

	public Collection<String> paths() {
		return paths;
	}

	private Entry find(String path) {
		return entries.get(path.toLowerCase(Locale.ROOT).replace('\\', '/'));
	}

	private synchronized byte[] bytes(Entry e) throws IOException {
		byte[] packed = new byte[e.compressed()];
		file.seek(e.offset());
		file.readFully(packed);
		Inflater inflater = new Inflater();
		try {
			inflater.setInput(packed);
			byte[] out = new byte[e.raw()];
			int n = 0;
			while (n < out.length && !inflater.finished()) {
				int got = inflater.inflate(out, n, out.length - n);
				if (got == 0 && (inflater.needsInput() || inflater.needsDictionary())) {
					// Truncated or damaged entry: fail instead of looping forever.
					throw new IOException("cs2.pack entry is damaged");
				}
				n += got;
			}
			return out;
		} catch (DataFormatException ex) {
			throw new IOException(ex);
		} finally {
			inflater.end();
		}
	}

	/** Assets backed by this pack. */
	public Assets assets() {
		return new Assets() {
			@Override
			protected byte[] readRaw(String path) throws IOException {
				Entry e = find(path);
				return e == null || e.type() != RAW ? null : bytes(e);
			}

			@Override
			public boolean exists(String path) {
				return find(compiled(path)) != null;
			}

			@Override
			public Tex texture(String path, int maxSize) {
				Entry e = path == null || path.isEmpty() ? null : find(compiled(path));
				if (e == null || e.type() == RAW) {
					return null;
				}
				return textures.computeIfAbsent(e.path() + ":" + maxSize, key -> {
					try {
						Tex t = decode(e.type(), bytes(e), e.w(), e.h());
						while (t.w > maxSize && t.w > 1 && t.h > 1) {
							t = half(t);
						}
						return t;
					} catch (IOException ex) {
						return null;
					}
				});
			}
		};
	}

	static Tex decode(int type, byte[] raw, int w, int h) {
		int format = type == VTEX ? raw[0] & 0xFF : type == RGBA8 ? Vtex.RGBA8888 : Vtex.RGBA16161616F;
		byte[] body = type == VTEX ? Arrays.copyOfRange(raw, 1, raw.length) : raw;
		return new Tex(w, h, Vtex.decodeFloat(format, body, w, h));
	}

	static Tex half(Tex t) {
		int w = Math.max(1, t.w / 2);
		int h = Math.max(1, t.h / 2);
		float[] px = new float[w * h * 4];
		for (int y = 0; y < h; y++) {
			int y0 = Math.min(t.h - 1, y * 2);
			int y1 = Math.min(t.h - 1, y0 + 1);
			for (int x = 0; x < w; x++) {
				int x0 = Math.min(t.w - 1, x * 2);
				int x1 = Math.min(t.w - 1, x0 + 1);
				for (int k = 0; k < 4; k++) {
					px[(y * w + x) * 4 + k] = (t.px[(y0 * t.w + x0) * 4 + k] + t.px[(y0 * t.w + x1) * 4 + k]
						+ t.px[(y1 * t.w + x0) * 4 + k] + t.px[(y1 * t.w + x1) * 4 + k]) * 0.25f;
				}
			}
		}
		return new Tex(w, h, px);
	}
}
