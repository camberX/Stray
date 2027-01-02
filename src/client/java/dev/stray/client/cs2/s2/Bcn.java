package dev.stray.client.cs2.s2;

import java.util.Arrays;

/** CPU block-compression decoders (BC1, BC3, BC4, BC5, BC7) into RGBA8 (r,g,b,a byte order). */
public final class Bcn {
	private Bcn() {
	}

	public interface BlockDecoder {
		/** Decodes one 4x4 block at src[off] into 16 RGBA pixels (out, 64 bytes). */
		void decode(byte[] src, int off, byte[] out);
	}

	public static byte[] decode(byte[] src, int w, int h, int blockBytes, BlockDecoder dec) {
		byte[] rgba = new byte[w * h * 4];
		byte[] block = new byte[64];
		int bw = (w + 3) / 4;
		int bh = (h + 3) / 4;
		for (int by = 0; by < bh; by++) {
			for (int bx = 0; bx < bw; bx++) {
				dec.decode(src, (by * bw + bx) * blockBytes, block);
				int x = bx * 4;
				for (int py = 0; py < Math.min(4, h - by * 4); py++) {
					System.arraycopy(block, py * 16, rgba, ((by * 4 + py) * w + x) * 4, Math.min(4, w - x) * 4);
				}
			}
		}
		return rgba;
	}

	private static int u16(byte[] b, int o) {
		return (b[o] & 0xFF) | ((b[o + 1] & 0xFF) << 8);
	}

	/** A 565 color as 8-bit r, g, b and an opaque alpha. */
	private static int[] rgb(int c) {
		return new int[]{((c >> 11) & 31) * 255 / 31, ((c >> 5) & 63) * 255 / 63, (c & 31) * 255 / 31, 255};
	}

	/** BC1 color part; writes rgb and alpha (alpha=0 for punch-through when allowed). */
	private static void color(byte[] s, int o, byte[] out, boolean bc1) {
		int c0 = u16(s, o);
		int c1 = u16(s, o + 2);
		int[][] c = {rgb(c0), rgb(c1), rgb(0), rgb(0)};
		for (int k = 0; k < 3; k++) {
			if (c0 > c1 || !bc1) {
				c[2][k] = (2 * c[0][k] + c[1][k]) / 3;
				c[3][k] = (c[0][k] + 2 * c[1][k]) / 3;
			} else {
				c[2][k] = (c[0][k] + c[1][k]) / 2;
				c[3][3] = 0;
			}
		}
		int bits = u16(s, o + 4) | (u16(s, o + 6) << 16);
		for (int i = 0; i < 64; i++) {
			out[i] = (byte) c[(bits >>> (i / 4 * 2)) & 3][i & 3];
		}
	}

	/** BC4 single channel into out[i*4+channel]. */
	private static void single(byte[] s, int o, byte[] out, int channel) {
		int a0 = s[o] & 0xFF;
		int a1 = s[o + 1] & 0xFF;
		int[] v = new int[8];
		v[0] = a0;
		v[1] = a1;
		if (a0 > a1) {
			for (int i = 1; i < 7; i++) {
				v[i + 1] = ((7 - i) * a0 + i * a1) / 7;
			}
		} else {
			for (int i = 1; i < 5; i++) {
				v[i + 1] = ((5 - i) * a0 + i * a1) / 5;
			}
			v[6] = 0;
			v[7] = 255;
		}
		long bits = 0;
		for (int i = 0; i < 6; i++) {
			bits |= (long) (s[o + 2 + i] & 0xFF) << (8 * i);
		}
		for (int i = 0; i < 16; i++) {
			out[i * 4 + channel] = (byte) v[(int) ((bits >>> (3 * i)) & 7)];
		}
	}

	public static final BlockDecoder BC1 = (s, o, out) -> color(s, o, out, true);

	public static final BlockDecoder BC3 = (s, o, out) -> {
		color(s, o + 8, out, false);
		single(s, o, out, 3);
	};

	public static final BlockDecoder BC4 = (s, o, out) -> {
		single(s, o, out, 0);
		single(s, o, out, 1);
		single(s, o, out, 2);
		opaque(out);
	};

	public static final BlockDecoder BC5 = (s, o, out) -> {
		single(s, o, out, 0);
		single(s, o + 8, out, 1);
		for (int i = 0; i < 16; i++) {
			out[i * 4 + 2] = 0;
		}
		opaque(out);
	};

	private static void opaque(byte[] out) {
		for (int i = 3; i < 64; i += 4) {
			out[i] = (byte) 255;
		}
	}

	// ---- BC7

	private static final int[][] W = {null, null, {0, 21, 43, 64}, {0, 9, 18, 27, 37, 46, 55, 64},
		{0, 4, 9, 13, 17, 21, 26, 30, 34, 38, 43, 47, 51, 55, 60, 64}};

	private static final int[] P2 = {0xCCCC, 0x8888, 0xEEEE, 0xECC8, 0xC880, 0xFEEC, 0xFEC8, 0xEC80, 0xC800, 0xFFEC, 0xFE80, 0xE800, 0xFFE8, 0xFF00, 0xFFF0, 0xF000, 0xF710, 0x008E, 0x7100, 0x08CE, 0x008C, 0x7310, 0x3100, 0x8CCE, 0x088C, 0x3110, 0x6666, 0x366C, 0x17E8, 0x0FF0, 0x718E, 0x399C, 0xAAAA, 0xF0F0, 0x5A5A, 0x33CC, 0x3C3C, 0x55AA, 0x9696, 0xA55A, 0x73CE, 0x13C8, 0x324C, 0x3BDC, 0x6996, 0xC33C, 0x9966, 0x0660, 0x0272, 0x04E4, 0x4E40, 0x2720, 0xC936, 0x936C, 0x39C6, 0x639C, 0x9336, 0x9CC6, 0x817E, 0xE718, 0xCCF0, 0x0FCC, 0x7744, 0xEE22};

	private static final String P3S = "0011001102212222000100112211222100002001221122110222002200110111000000001122112200110011002200220022002211111111001100112211221100000000111122220000111111112222000011112222222200120012001200120112011201120112012201220122012200110112112212220011200122002220000100110112112201110011200122000000112211221122002200220022111101110111022202220001000122212221000000110122012200001100221022100122012200110000001200121122222201101221122101100000011012211221002211021102002201100110200222220011012201220011000020002211222100000002112212220222002200120011001100120022022201200120012001200000111122220000012012012012012001202012120101200011220011220011001111222200001101010101222222220000000021212121002211220022112200220011002200110220122102201221010122222222010100002121212121210101010101012222022201110222011100021112000211120000211221122112022201110111022200021112111200020110011001102222000000002112211201100110222222220022001100110022002211221122002200000000000021120002000100020001022212220222122201012222222222220111201122012220";

	private static final int[] A2 = {15, 15, 15, 15, 15, 15, 15, 15, 15, 15, 15, 15, 15, 15, 15, 15, 15, 2, 8, 2, 2, 8, 8, 15, 2, 8, 2, 2, 8, 8, 2, 2, 15, 15, 6, 8, 2, 8, 15, 15, 2, 8, 2, 2, 2, 15, 15, 6, 6, 2, 6, 8, 15, 15, 2, 2, 15, 15, 15, 15, 15, 2, 2, 15};
	private static final int[] A3A = {3, 3, 15, 15, 8, 3, 15, 15, 8, 8, 6, 6, 6, 5, 3, 3, 3, 3, 8, 15, 3, 3, 6, 10, 5, 8, 8, 6, 8, 5, 15, 15, 8, 15, 3, 5, 6, 10, 8, 15, 15, 3, 15, 5, 15, 15, 15, 15, 3, 15, 5, 5, 5, 8, 5, 10, 5, 10, 8, 13, 15, 12, 3, 3};
	private static final int[] A3B = {15, 8, 8, 3, 15, 15, 3, 8, 15, 15, 15, 15, 15, 15, 15, 8, 15, 8, 15, 3, 15, 8, 15, 8, 3, 15, 6, 10, 15, 15, 10, 8, 15, 3, 15, 10, 10, 8, 9, 10, 6, 15, 8, 15, 3, 6, 6, 8, 15, 3, 15, 15, 15, 15, 15, 15, 15, 15, 15, 15, 3, 15, 15, 8};

	private static final class Bits {
		final byte[] s;
		final int o;
		int p;

		Bits(byte[] s, int o) {
			this.s = s;
			this.o = o;
		}

		int get(int n) {
			int v = 0;
			for (int i = 0; i < n; i++) {
				int bit = p + i;
				v |= ((s[o + (bit >> 3)] >> (bit & 7)) & 1) << i;
			}
			p += n;
			return v;
		}
	}

	private static int subset(int ns, int part, int i) {
		return switch (ns) {
			case 1 -> 0;
			case 2 -> (P2[part] >> i) & 1;
			default -> P3S.charAt(part * 16 + i) - '0';
		};
	}

	private static boolean anchor(int ns, int part, int s, int i) {
		return i == 0
			|| ns == 2 && s == 1 && i == A2[part]
			|| ns == 3 && (s == 1 && i == A3A[part] || s == 2 && i == A3B[part]);
	}

	private static int interp(int a, int b, int w) {
		return (a * (64 - w) + b * w + 32) >> 6;
	}

	// Per mode: subsets, partition bits, colour and alpha bits, index bits and the second index's bits.
	private static final int[] NS = {3, 2, 3, 2, 1, 1, 1, 2};
	private static final int[] PB = {4, 6, 6, 6, 0, 0, 0, 6};
	private static final int[] CB = {4, 6, 5, 7, 5, 7, 7, 5};
	private static final int[] AB = {0, 0, 0, 0, 6, 8, 7, 5};
	private static final int[] IB = {3, 3, 2, 2, 2, 2, 4, 2};
	private static final int[] IB2 = {0, 0, 0, 0, 3, 2, 0, 0};
	/** How many endpoints share one extra low bit (0: there is none). */
	private static final int[] SHARED_BIT = {1, 2, 0, 1, 0, 0, 1, 1};

	public static final BlockDecoder BC7 = (s, o, out) -> {
		int mode = Integer.numberOfTrailingZeros(s[o] & 0xFF);
		if (mode >= 8) {
			Arrays.fill(out, (byte) 0);
			return;
		}
		Bits b = new Bits(s, o);
		b.get(mode + 1);
		int ns = NS[mode];
		int part = b.get(PB[mode]);
		int rot = mode == 4 || mode == 5 ? b.get(2) : 0;
		int isel = mode == 4 ? b.get(1) : 0;
		int ne = ns * 2;
		int[] bits = {CB[mode], CB[mode], CB[mode], AB[mode]};
		int[][] ep = new int[ne][4];
		for (int c = 0; c < 4; c++) {
			for (int e = 0; e < ne; e++) {
				ep[e][c] = b.get(bits[c]);
			}
		}
		int shared = SHARED_BIT[mode];
		int pbit = 0;
		for (int e = 0; e < ne; e++) {
			if (shared > 0 && e % shared == 0) {
				pbit = b.get(1);
			}
			for (int c = 0; c < 4; c++) {
				if (bits[c] == 0) {
					ep[e][c] = 255;
					continue;
				}
				int n = bits[c];
				int v = ep[e][c];
				if (shared > 0) {
					n++;
					v = (v << 1) | pbit;
				}
				ep[e][c] = (v << (8 - n)) | (v >> (2 * n - 8));
			}
		}
		int ib = IB[mode];
		int ib2 = IB2[mode];
		int[] idx = new int[16];
		int[] idx2 = new int[16];
		for (int i = 0; i < 16; i++) {
			idx[i] = b.get(anchor(ns, part, subset(ns, part, i), i) ? ib - 1 : ib);
		}
		if (ib2 > 0) {
			for (int i = 0; i < 16; i++) {
				idx2[i] = b.get(i == 0 ? ib2 - 1 : ib2);
			}
		}
		for (int i = 0; i < 16; i++) {
			int sub = subset(ns, part, i);
			int first = W[ib][idx[i]];
			int second = ib2 == 0 ? first : W[ib2][idx2[i]];
			for (int c = 0; c < 4; c++) {
				int w = (c == 3) == (isel == 0) ? second : first;
				// The rotation swaps alpha with one of the colours.
				int to = rot == 0 ? c : c == 3 ? rot - 1 : c == rot - 1 ? 3 : c;
				out[i * 4 + to] = (byte) interp(ep[sub * 2][c], ep[sub * 2 + 1][c], w);
			}
		}
	};
}
