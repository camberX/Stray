package dev.stray.client.cs2.s2;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.IntSupplier;

/**
 * Binary KV3 reader (versions 1 to 5), ported from ValveResourceFormat (MIT).
 * Objects become LinkedHashMap, arrays List or primitive arrays, blobs byte[].
 */
public final class Kv3 {
	private Kv3() {
	}

	public static boolean isKv3(int magic) {
		return magic == 0x03564B56 || (magic & 0xFFFFFF00) == 0x4B563300;
	}

	/** The 1, 2, 4 and 8 byte values of one section, each in its own run. */
	private static final class Lane {
		ByteBuffer b1;
		ByteBuffer b2;
		ByteBuffer b4;
		ByteBuffer b8;
		/** Offset right after the last run. */
		int end;

		Lane(byte[] buf, int start, int count1, int count2, int count4, int count8) {
			end = start;
			b1 = run(buf, count1, 1);
			b2 = run(buf, count2, 2);
			b4 = run(buf, count4, 4);
			b8 = run(buf, count8, 8);
		}

		private ByteBuffer run(byte[] buf, int count, int size) {
			if (count <= 0) {
				return null;
			}
			int o = align(end, size);
			end = o + count * size;
			return le(buf, o, count * size);
		}
	}

	private static final class Ctx {
		int version;
		ByteBuffer types;
		ByteBuffer objectLengths;
		byte[][] blobs = new byte[0][];
		int nextBlob;
		String[] strings;
		Lane buffer;
		Lane aux;
	}

	private static ByteBuffer le(byte[] a, int off, int len) {
		return ByteBuffer.wrap(a, off, len).slice().order(ByteOrder.LITTLE_ENDIAN);
	}

	private static int align(int v, int a) {
		return (v + a - 1) & -a;
	}

	/** Reads a KV3 document starting at data[offset], with blockSize bytes available. */
	public static Object read(byte[] data, int offset, int blockSize) {
		ByteBuffer r = le(data, offset, blockSize);
		int magic = r.getInt();
		if (magic == 0x03564B56) {
			throw new IllegalStateException("legacy VKV3 not supported");
		}
		int version = magic & 0xFF;
		if ((magic & 0xFFFFFF00) != 0x4B563300 || version < 1 || version > 5) {
			throw new IllegalStateException("bad kv3 magic " + Integer.toHexString(magic));
		}
		Ctx c = new Ctx();
		c.version = version;
		r.position(r.position() + 16); // format guid
		int compression = r.getInt();
		if (version > 1) {
			r.getInt(); // dictionary id, frame size
		}
		int cb1 = r.getInt();
		int cb4 = r.getInt();
		int cb8 = r.getInt();
		int countTypes = 0, uncompTotal, compTotal, countBlocks = 0, blobBytes = 0;
		if (version == 1) {
			uncompTotal = r.getInt();
			compTotal = blockSize - r.position();
		} else {
			countTypes = r.getInt();
			r.getInt(); // objects, arrays
			uncompTotal = r.getInt();
			compTotal = r.getInt();
			countBlocks = r.getInt();
			blobBytes = r.getInt();
		}
		int cb2 = 0;
		if (version >= 4) {
			cb2 = r.getInt();
			r.getInt(); // size of the block sizes
		}
		int u1 = uncompTotal, c1 = compTotal, u2 = 0, c2 = 0, cb1b = 0, cb2b = 0, cb4b = 0, cb8b = 0, objs2 = 0;
		if (version >= 5) {
			u1 = r.getInt();
			c1 = r.getInt();
			u2 = r.getInt();
			c2 = r.getInt();
			cb1b = r.getInt();
			cb2b = r.getInt();
			cb4b = r.getInt();
			cb8b = r.getInt();
			r.getInt();
			objs2 = r.getInt();
			r.getInt();
			r.getInt();
		}
		byte[] buf1 = new byte[version < 5 && compression == 2 ? u1 + blobBytes : u1];
		int pos = decompress(compression, data, offset + r.position(), c1, buf1, version >= 5);
		Lane lane1 = new Lane(buf1, 0, cb1, cb2, cb4, cb8);
		c.strings = new String[lane1.b4.getInt()];
		c.aux = lane1;
		ByteBuffer strings = lane1.b1;
		int o = align(lane1.end, 8);
		if (version < 5) {
			strings = le(buf1, o, u1 - o);
		}
		for (int i = 0; i < c.strings.length; i++) {
			c.strings[i] = cstr(strings);
		}
		ByteBuffer blobSizes = null;
		if (version < 5) {
			c.buffer = lane1;
			int typesStart = o + strings.position();
			int typesLength = version == 1 ? uncompTotal - typesStart - 4 : countTypes - strings.position();
			c.types = le(buf1, typesStart, typesLength);
			o = typesStart + typesLength;
			if (countBlocks > 0) {
				blobSizes = le(buf1, o, u1 - o);
			}
		} else {
			byte[] buf2 = new byte[u2];
			pos = decompress(compression, data, pos, c2, buf2, true);
			c.objectLengths = le(buf2, 0, objs2 * 4);
			c.buffer = new Lane(buf2, objs2 * 4, cb1b, cb2b, cb4b, cb8b);
			o = c.buffer.end;
			c.types = le(buf2, o, countTypes);
			o += countTypes;
			if (countBlocks > 0) {
				blobSizes = le(buf2, o, u2 - o);
			}
		}
		if (countBlocks > 0) {
			c.blobs = new byte[countBlocks][];
			for (int i = 0; i < countBlocks; i++) {
				c.blobs[i] = new byte[blobSizes.getInt()];
			}
			blobSizes.getInt(); // trailer
			// The blobs, one after another in some buffer.
			byte[] all;
			int p = 0;
			if (compression == 0) {
				all = data;
				p = pos;
			} else if (compression == 1) {
				// Frames are chained: decode every blob into one contiguous window.
				all = new byte[blobBytes];
				int dp = 0;
				for (byte[] blob : c.blobs) {
					int target = dp + blob.length;
					while (dp < target) {
						int len = blobSizes.getShort() & 0xFFFF;
						dp = Lz4.decode(data, pos, len, all, dp, all.length);
						pos += len;
					}
				}
			} else if (version >= 5) {
				all = Zstd.decompress(data, pos, compTotal - c1 - c2, blobBytes);
			} else {
				all = buf1;
				p = u1;
			}
			for (byte[] blob : c.blobs) {
				System.arraycopy(all, p, blob, 0, blob.length);
				p += blob.length;
			}
		}
		return value(c);
	}

	/** Decompresses one section into {@code out}, filling it; returns the new read position. */
	private static int decompress(int method, byte[] data, int pos, int compSize, byte[] out, boolean v5) {
		if (method == 0) {
			int n = v5 ? out.length : Math.min(out.length, compSize);
			System.arraycopy(data, pos, out, 0, n);
			return pos + n;
		}
		if (method == 1) {
			if (Lz4.decode(data, pos, compSize, out, 0, out.length) != out.length) {
				throw new IllegalStateException("kv3 lz4 size");
			}
		} else {
			System.arraycopy(Zstd.decompress(data, pos, compSize, out.length), 0, out, 0, out.length);
		}
		return pos + compSize;
	}

	/** Reads a zero-terminated string and the zero after it. */
	static String cstr(ByteBuffer b) {
		int start = b.position();
		while (b.get() != 0) {
			// find the end
		}
		return new String(b.array(), b.arrayOffset() + start, b.position() - start - 1, StandardCharsets.UTF_8);
	}

	private static int readType(Ctx c) {
		int t = c.types.get() & 0xFF;
		if ((t & 0x80) != 0) {
			c.types.get();
		}
		if (c.version < 3) {
			return t & 0x7F;
		}
		if ((t & 0x40) != 0) {
			c.types.get();
		}
		return t & 0x3F;
	}

	private static String str(Ctx c, int id) {
		return id >= 0 && id < c.strings.length ? c.strings[id] : "";
	}

	/** An array whose values are stored without a type each, as a primitive array; null for other types. */
	private static Object packed(int type, Lane lane, int n) {
		return switch (type) {
			case 2 -> {
				boolean[] v = new boolean[n];
				for (int i = 0; i < n; i++) {
					v[i] = lane.b1.get() != 0;
				}
				yield v;
			}
			case 22 -> ints(n, () -> lane.b1.get());
			case 23 -> ints(n, () -> lane.b1.get() & 0xFF);
			case 20 -> ints(n, () -> lane.b2.getShort());
			case 21 -> ints(n, () -> lane.b2.getShort() & 0xFFFF);
			case 11, 12 -> ints(n, () -> lane.b4.getInt());
			case 19 -> {
				float[] v = new float[n];
				for (int i = 0; i < n; i++) {
					v[i] = lane.b4.getFloat();
				}
				yield v;
			}
			case 3, 4 -> {
				long[] v = new long[n];
				Arrays.setAll(v, i -> lane.b8.getLong());
				yield v;
			}
			case 5 -> {
				double[] v = new double[n];
				Arrays.setAll(v, i -> lane.b8.getDouble());
				yield v;
			}
			default -> null;
		};
	}

	private static int[] ints(int n, IntSupplier next) {
		int[] v = new int[n];
		Arrays.setAll(v, i -> next.getAsInt());
		return v;
	}

	/** The next value, with its own type. */
	private static Object value(Ctx c) {
		return value(c, readType(c), c.buffer);
	}

	private static Object value(Ctx c, int type, Lane lane) {
		Lane buf = c.buffer;
		switch (type) {
			case 1:
				return null;
			case 13:
				return Boolean.TRUE;
			case 14:
				return Boolean.FALSE;
			case 15, 26:
				return 0L;
			case 16, 27:
				return 1L;
			case 17:
				return 0.0;
			case 18:
				return 1.0;
			case 2:
				return lane.b1.get() != 0;
			case 22:
				return (long) lane.b1.get();
			case 23:
				return (long) (lane.b1.get() & 0xFF);
			case 20:
				return (long) lane.b2.getShort();
			case 21:
				return (long) (lane.b2.getShort() & 0xFFFF);
			case 11:
				return (long) lane.b4.getInt();
			case 12:
				return lane.b4.getInt() & 0xFFFFFFFFL;
			case 19:
				return (double) lane.b4.getFloat();
			case 3, 4:
				return lane.b8.getLong();
			case 5:
				return lane.b8.getDouble();
			case 6:
				return str(c, buf.b4.getInt());
			case 7: {
				if (c.version >= 2) {
					return c.blobs[c.nextBlob++];
				}
				byte[] out = new byte[Math.max(0, buf.b4.getInt())];
				buf.b1.get(out);
				return out;
			}
			case 8: {
				int n = buf.b4.getInt();
				List<Object> list = new ArrayList<>(n);
				for (int i = 0; i < n; i++) {
					list.add(value(c));
				}
				return list;
			}
			case 10, 24, 25: {
				int n = type == 10 ? buf.b4.getInt() : buf.b1.get() & 0xFF;
				int t = readType(c);
				Lane el = type == 25 ? c.aux : buf;
				Object p = packed(t, el, n);
				if (p != null) {
					return p;
				}
				List<Object> list = new ArrayList<>(n);
				for (int i = 0; i < n; i++) {
					list.add(value(c, t, el));
				}
				return list;
			}
			case 9: {
				int n = c.version >= 5 ? c.objectLengths.getInt() : buf.b4.getInt();
				Map<String, Object> map = new LinkedHashMap<>(Math.max(4, n * 2));
				for (int i = 0; i < n; i++) {
					map.put(str(c, buf.b4.getInt()), value(c));
				}
				return map;
			}
			default:
				throw new IllegalStateException("kv3 type " + type);
		}
	}

	// ---- reading what came out

	/** The objects in a list field; empty when the field is missing. */
	@SuppressWarnings("unchecked")
	public static List<Map<String, Object>> maps(Map<String, Object> object, String key) {
		Object list = object.get(key);
		return list == null ? List.of() : (List<Map<String, Object>>) list;
	}

	/** A number array in any of the forms it can come in, null for anything else. */
	public static float[] floats(Object o) {
		if (o instanceof float[] f) {
			return f;
		}
		float[] out = null;
		if (o instanceof double[] d) {
			out = new float[d.length];
			for (int i = 0; i < d.length; i++) {
				out[i] = (float) d[i];
			}
		} else if (o instanceof List<?> l) {
			out = new float[l.size()];
			for (int i = 0; i < out.length; i++) {
				out[i] = ((Number) l.get(i)).floatValue();
			}
		}
		return out;
	}

	/** A whole number array in any of the forms it can come in, null for anything else. */
	public static int[] ints(Object o) {
		if (o instanceof long[] a) {
			return Arrays.stream(a).mapToInt(v -> (int) v).toArray();
		}
		if (o instanceof List<?> l) {
			return l.stream().mapToInt(v -> ((Number) v).intValue()).toArray();
		}
		return o instanceof int[] a ? a : null;
	}
}
