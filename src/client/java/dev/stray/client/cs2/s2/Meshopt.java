package dev.stray.client.cs2.s2;

import java.util.Arrays;

/** meshoptimizer vertex and index buffer decoders, ported from ValveResourceFormat (MIT). */
public final class Meshopt {
	private Meshopt() {
	}

	private static final int VERTEX_BLOCK_SIZE_BYTES = 8192;
	private static final int VERTEX_BLOCK_MAX = 256;
	private static final int GROUP = 16;
	private static final int[] BITS_V0 = {0, 2, 4, 8};
	private static final int[] BITS_V1 = {0, 1, 2, 4, 8};

	private static final class In {
		final byte[] d;
		int p;

		In(byte[] d, int p) {
			this.d = d;
			this.p = p;
		}
	}

	private static void group(In in, byte[] buf, int bo, int bits) {
		byte[] d = in.d;
		int p = in.p;
		switch (bits) {
			case 0 -> Arrays.fill(buf, bo, bo + GROUP, (byte) 0);
			case 1 -> {
				int var = p + 2;
				for (int i = 0; i < GROUP; i++) {
					boolean stored = (d[p + i / 8] >> (i & 7) & 1) == 1;
					buf[bo + i] = stored ? d[var++] : 0;
				}
				in.p = var;
			}
			case 2, 4 -> {
				int per = 8 / bits;
				int headerBytes = GROUP / per;
				int var = p + headerBytes;
				int max = (1 << bits) - 1;
				int k = 0;
				for (int h = 0; h < headerBytes; h++) {
					int b = d[p + h] & 0xFF;
					for (int i = 0; i < per; i++) {
						int enc = (b >> (8 - bits)) & max;
						b = (b << bits) & 0xFF;
						buf[bo + k++] = enc == max ? d[var++] : (byte) enc;
					}
				}
				in.p = var;
			}
			case 8 -> {
				System.arraycopy(d, p, buf, bo, GROUP);
				in.p = p + GROUP;
			}
			default -> throw new IllegalStateException("bits " + bits);
		}
	}

	private static void bytes(In in, byte[] buf, int len, int[] bits, int bitsOff) {
		int header = in.p;
		in.p += ((len / GROUP) + 3) / 4;
		for (int i = 0; i < len / GROUP; i++) {
			int k = ((in.d[header + i / 4] & 0xFF) >> ((i % 4) * 2)) & 3;
			group(in, buf, i * GROUP, bits[bitsOff + k]);
		}
	}

	/** Undoes the delta coding of the four bytes at {@code k} of each vertex, as values of {@code size} bytes. */
	private static void deltas(int size, byte[] buf, byte[] out, int k, int count, int vsize, byte[] last, int rot) {
		for (int s = 0; s < 4; s += size) {
			int p = 0;
			for (int j = 0; j < size; j++) {
				p |= (last[k + s + j] & 0xFF) << (8 * j);
			}
			for (int i = 0; i < count; i++) {
				int v = 0;
				for (int j = 0; j < size; j++) {
					v |= (buf[i + count * (s + j)] & 0xFF) << (8 * j);
				}
				p = size == 4 ? Integer.rotateLeft(v, rot) ^ p : (zig(v) + p) & (size == 1 ? 0xFF : 0xFFFF);
				for (int j = 0; j < size; j++) {
					out[k + s + i * vsize + j] = (byte) (p >>> (j * 8));
				}
			}
		}
	}

	public static byte[] decodeVertices(int count, int vsize, byte[] src) {
		if ((src[0] & 0xF0) != 0xA0) {
			throw new IllegalStateException("bad meshopt vertex header");
		}
		int version = src[0] & 0x0F;
		In in = new In(src, 1);
		int controlSize = version == 0 ? 0 : vsize / 4;
		int tailSize = vsize + controlSize;
		int tailPad = Math.max(tailSize, version == 0 ? 32 : 24);
		byte[] result = new byte[count * vsize];
		byte[] last = new byte[vsize];
		System.arraycopy(src, src.length - tailSize, last, 0, vsize);
		int channelsOff = src.length - controlSize;
		int blockSize = Math.min((VERTEX_BLOCK_SIZE_BYTES / vsize) & ~(GROUP - 1), VERTEX_BLOCK_MAX);
		byte[] buffer = new byte[VERTEX_BLOCK_MAX * 4];
		byte[] transposed = new byte[VERTEX_BLOCK_SIZE_BYTES];
		int vo = 0;
		while (vo < count) {
			int n = Math.min(blockSize, count - vo);
			int aligned = (n + GROUP - 1) & ~(GROUP - 1);
			int control = in.p;
			in.p += controlSize;
			for (int k = 0; k < vsize; k += 4) {
				int ctrlByte = version == 0 ? 0 : src[control + k / 4] & 0xFF;
				for (int j = 0; j < 4; j++) {
					int ctrl = (ctrlByte >> (j * 2)) & 3;
					if (ctrl == 3) {
						System.arraycopy(src, in.p, buffer, j * n, n);
						in.p += n;
					} else if (ctrl == 2) {
						Arrays.fill(buffer, j * n, j * n + n, (byte) 0);
					} else {
						// decode into a padded scratch so group writes past n don't clobber the next lane
						byte[] scratch = new byte[aligned];
						bytes(in, scratch, aligned, version == 0 ? BITS_V0 : BITS_V1, ctrl);
						System.arraycopy(scratch, 0, buffer, j * n, n);
					}
				}
				int channel = version == 0 ? 0 : src[channelsOff + k / 4] & 0xFF;
				if ((channel & 3) == 3) {
					throw new IllegalStateException("channel");
				}
				deltas(1 << (channel & 3), buffer, transposed, k, n, vsize, last, (32 - (channel >> 4)) & 31);
			}
			System.arraycopy(transposed, 0, result, vo * vsize, n * vsize);
			System.arraycopy(transposed, vsize * (n - 1), last, 0, vsize);
			vo += n;
		}
		if (src.length - in.p != tailPad) {
			throw new IllegalStateException("meshopt tail size " + (src.length - in.p) + " != " + tailPad);
		}
		return result;
	}

	/** Triangle indices, coded against the edges and vertices used last. */
	private static final class Indices {
		final byte[] src;
		int pos;
		final int[] out;
		int count;
		final int[] edgeA = new int[16];
		final int[] edgeB = new int[16];
		int edges;
		final int[] recent = new int[16];
		int vertices;
		/** The next vertex not used yet. */
		int next;
		/** The vertex read last as a difference. */
		int last;

		Indices(byte[] src, int pos, int[] out) {
			this.src = src;
			this.pos = pos;
			this.out = out;
		}

		void triangle(int a, int b, int c) {
			out[count++] = a;
			out[count++] = b;
			out[count++] = c;
		}

		void edge(int a, int b) {
			edgeA[edges & 15] = a;
			edgeB[edges & 15] = b;
			edges++;
		}

		void used(int vertex) {
			recent[vertices++ & 15] = vertex;
		}

		int recent(int back) {
			return recent[(vertices - back) & 15];
		}

		int difference() {
			last += zig(vbyte());
			return last;
		}

		private int vbyte() {
			int result = 0;
			for (int shift = 0; shift < 35; shift += 7) {
				int g = src[pos++] & 0xFF;
				result |= (g & 127) << shift;
				if (g < 128) {
					break;
				}
			}
			return result;
		}
	}

	public static int[] decodeIndices(int count, byte[] src) {
		if ((src[0] & 0xF0) != 0xE0) {
			throw new IllegalStateException("bad meshopt index header");
		}
		int fecmax = (src[0] & 0x0F) >= 1 ? 13 : 15;
		int dataStart = 1 + count / 3;
		int safeEnd = src.length - 16;
		Indices in = new Indices(src, dataStart, new int[count]);
		for (int t = 1; t < dataStart; t++) {
			int codetri = src[t] & 0xFF;
			if (codetri < 0xF0) {
				// an edge used before and one more vertex
				int edge = (in.edges - 1 - (codetri >> 4)) & 15;
				int a = in.edgeA[edge];
				int b = in.edgeB[edge];
				int fec = codetri & 15;
				int c;
				if (fec == 0) {
					c = in.next++;
				} else if (fec < fecmax) {
					c = in.recent(1 + fec);
				} else if (fec != 15) {
					c = in.last += fec * 2 - 27;
				} else {
					c = in.difference();
				}
				if (fec == 0 || fec >= fecmax) {
					in.used(c);
				}
				in.edge(c, b);
				in.edge(a, c);
				in.triangle(a, b, c);
				continue;
			}
			// three vertices; only the codes stored in line (0xFE, 0xFF) can have differences
			boolean inline = codetri >= 0xFE;
			int codeaux = src[inline ? in.pos++ : safeEnd + (codetri & 15)] & 0xFF;
			int feb = codeaux >> 4;
			int fec = codeaux & 15;
			boolean newB = feb == 0 || inline && feb == 15;
			boolean newC = fec == 0 || inline && fec == 15;
			if (inline && codeaux == 0) {
				in.next = 0;
			}
			int a = codetri == 0xFF ? in.difference() : in.next++;
			int b = feb == 0 ? in.next++ : newB ? in.difference() : in.recent(feb);
			int c = fec == 0 ? in.next++ : newC ? in.difference() : in.recent(fec);
			in.triangle(a, b, c);
			in.used(a);
			if (newB) {
				in.used(b);
			}
			if (newC) {
				in.used(c);
			}
			in.edge(b, a);
			in.edge(c, b);
			in.edge(a, c);
		}
		if (in.pos != safeEnd) {
			throw new IllegalStateException("meshopt index data malformed");
		}
		return in.out;
	}

	private static int zig(int v) {
		return (v >>> 1) ^ -(v & 1);
	}
}
