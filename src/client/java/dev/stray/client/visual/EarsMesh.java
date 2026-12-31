package dev.stray.client.visual;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * The shape of one cat ear, built from cubes a third of a skin pixel wide: a rounded fur shell that
 * is open at the front, a colored inside set back from the rim, and fluff growing out of its bottom.
 * Units are skin pixels, y points down (as in the player model) and the ear stands on y = 0.
 */
final class EarsMesh {
	static final int FUR = 0;
	static final int INNER = 1;
	static final int FLUFF = 2;
	private static final float CUBE = 1f / 3f;
	/** Layers of cubes from the front to the back of an ear; fluff can stick out one further. */
	private static final int DEPTH = 6;
	/** How high the tufts of fluff reach, repeated across the ear. */
	private static final int[] TUFTS = {0, 1, 3, 2, 1, 3, 5, 3, 1, 2, 3, 1, 0};

	/** One face: four corners (x, y, z each), its normal, what it is made of and how light it is. */
	record Face(float[] at, float nx, float ny, float nz, int kind, float shade) {
	}

	private static final Face[][][] CACHE = new Face[ShopEars.Style.values().length][2][];

	private EarsMesh() {
	}

	/** The ear on the player's left (side 1) or right (side -1), which is its mirror image. */
	static Face[] of(ShopEars.Style style, int side) {
		Face[][] pair = CACHE[style.ordinal()];
		if (pair[0] == null) {
			List<Face> faces = build(style);
			pair[1] = faces.stream().map(EarsMesh::mirrored).toArray(Face[]::new);
			pair[0] = faces.toArray(Face[]::new);
		}
		return pair[side > 0 ? 0 : 1];
	}

	private static List<Face> build(ShopEars.Style style) {
		List<Face> out = new ArrayList<>();
		switch (style) {
			case CAT -> cubes(out, shell(outline(12, 11), 1f, false), 0f, 0f, 0f, 0f);
			case FLUFFY -> cubes(out, shell(outline(13, 13), 1.35f, true), 0f, 0f, 0f, 0f);
			case FLOPPY -> {
				// One ear cut in two: the upper part folds down over the lower one.
				boolean[][] ear = outline(12, 13);
				int fold = 7;
				boolean[][] low = Arrays.copyOfRange(ear, fold, ear.length);
				boolean[][] tip = Arrays.copyOfRange(ear, 0, fold);
				cubes(out, shell(low, 0.8f, false), 0f, 0f, 0f, 0f);
				cubes(out, flap(tip), 0f, -low.length * CUBE + 0.25f, -0.95f, 146f);
			}
		}
		return out;
	}

	/** Which cubes the ear covers seen from the front, top row first: round tip, full cheeks, leaning a bit outward (right). */
	private static boolean[][] outline(int w, int h) {
		boolean[][] rows = new boolean[h][w];
		for (int y = 0; y < h; y++) {
			double up = (h - y - 0.5) / h;
			double half = w / 2.0 * Math.pow(1 - Math.pow(up, 1.7), 0.8);
			double middle = w / 2.0 + up * w * 0.09;
			for (int x = 0; x < w; x++) {
				rows[y][x] = Math.abs(x + 0.5 - middle) <= half;
			}
		}
		return rows;
	}

	/** kind + 1 per cube, 0 where there is none: [layer from the front][row from the top][column]. */
	private static int[][][] shell(boolean[][] rows, float fluff, boolean spill) {
		int h = rows.length;
		int w = rows[0].length;
		int[][][] cubes = new int[DEPTH + 1][h][w];
		for (int y = 0; y < h; y++) {
			for (int x = 0; x < w; x++) {
				if (!rows[y][x]) {
					continue;
				}
				int edge = edge(rows, x, y);
				boolean inside = edge >= 2;
				int tuft = Math.round(TUFTS[x % TUFTS.length] * fluff);
				int up = h - 1 - y;
				int filling = up < tuft ? FLUFF + 1 : 0;
				// Layer 0 only holds fluff in front of the ear.
				cubes[0][y][x] = spill && edge >= 1 && up < tuft - 2 ? FLUFF + 1 : 0;
				cubes[1][y][x] = inside ? filling : edge == 0 && up > 0 ? 0 : FUR + 1;
				cubes[2][y][x] = inside ? filling : FUR + 1;
				cubes[3][y][x] = (inside ? INNER : FUR) + 1;
				cubes[4][y][x] = FUR + 1;
				// The back gets smaller layer by layer, which rounds it off.
				cubes[5][y][x] = edge >= 1 ? FUR + 1 : 0;
				cubes[6][y][x] = edge >= 3 ? FUR + 1 : 0;
			}
		}
		return cubes;
	}

	/** The folded tip, listed from the fold (bottom, so upside down once folded) to the point. */
	private static int[][][] flap(boolean[][] rows) {
		int h = rows.length;
		int w = rows[0].length;
		int[][][] cubes = new int[3][h][w];
		for (int y = 0; y < h; y++) {
			for (int x = 0; x < w; x++) {
				if (rows[y][x]) {
					cubes[0][y][x] = FUR + 1;
					cubes[1][y][x] = FUR + 1;
					cubes[2][y][x] = edge(rows, x, y) >= 1 ? FUR + 1 : 0;
				}
			}
		}
		return cubes;
	}

	/** How many cubes lie between this one and the ear's outline (its bottom doesn't count), up to 3. */
	private static int edge(boolean[][] rows, int x, int y) {
		for (int n = 1; n <= 3; n++) {
			if (!solid(rows, x - n, y) || !solid(rows, x + n, y) || !solid(rows, x, y - n) || !solid(rows, x - n + 1, y - 1) || !solid(rows, x + n - 1, y - 1)) {
				return n - 1;
			}
		}
		return 3;
	}

	private static boolean solid(boolean[][] rows, int x, int y) {
		return y >= 0 && y < rows.length && x >= 0 && x < rows[y].length && rows[y][x];
	}


	/** Adds the outer faces of the cubes, moved to (x, y, z) and leaning {@code fold} degrees forward around their bottom. */
	private static void cubes(List<Face> out, int[][][] cubes, float x, float y, float z, float fold) {
		int d = cubes.length;
		int h = cubes[0].length;
		int w = cubes[0][0].length;
		float cos = (float) Math.cos(Math.toRadians(fold));
		float sin = (float) Math.sin(Math.toRadians(fold));
		int[][] sides = {{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}};
		for (int k = 0; k < d; k++) {
			for (int j = 0; j < h; j++) {
				for (int i = 0; i < w; i++) {
					int kind = cubes[k][j][i] - 1;
					if (kind < 0) {
						continue;
					}
					float shade = shade(kind, i, j, k, w, h);
					for (int[] n : sides) {
						int a = i + n[0];
						int b = j + n[1];
						int c = k + n[2];
						if (a >= 0 && a < w && b >= 0 && b < h && c >= 0 && c < d && cubes[c][b][a] != 0) {
							continue;
						}
						float[] at = face((i - w / 2f) * CUBE, (j - h) * CUBE, (k - d / 2f) * CUBE, n);
						for (int v = 0; v < 12; v += 3) {
							float py = at[v + 1];
							float pz = at[v + 2];
							at[v] += x;
							at[v + 1] = py * cos - pz * sin + y;
							at[v + 2] = py * sin + pz * cos + z;
						}
						// Light it mostly like one round shape instead of many small steps.
						float lx = n[0] * 0.35f + ((i + 0.5f) / w * 2f - 1f);
						float ly = n[1] * 0.35f - (1f - (j + 0.5f) / h) * 0.6f;
						float lz = n[2] * 0.35f + ((k + 0.5f) / d * 2f - 1f) * 1.2f;
						float length = (float) Math.sqrt(lx * lx + ly * ly + lz * lz);
						lx /= length;
						ly /= length;
						lz /= length;
						out.add(new Face(at, lx, ly * cos - lz * sin, ly * sin + lz * cos, kind, shade));
					}
				}
			}
		}
	}

	/** Slightly uneven like a skin's hair, a touch darker at the tip; the inside gets deeper towards the middle. */
	private static float shade(int kind, int i, int j, int k, int w, int h) {
		int hash = (i * 73 + j * 151 + k * 283) * 0x9E3779B9;
		float grain = ((hash >>> 24) / 255f - 0.5f) * (kind == FUR ? 0.06f : 0.03f);
		float up = 1f - (j + 0.5f) / h;
		return switch (kind) {
			case INNER -> 0.9f + 0.1f * Math.abs((i + 0.5f) / w * 2f - 1f) + 0.06f * up + grain;
			case FLUFF -> 0.96f + 0.04f * up + grain;
			default -> 1f - 0.12f * up * up + grain;
		};
	}

	/** Corners of one side of the cube at (x, y, z), counterclockwise seen from outside like the game's own cubes. */
	private static float[] face(float x, float y, float z, int[] n) {
		float[] at = new float[12];
		// Two directions along the face whose cross product is the normal.
		int axis = n[0] != 0 ? 0 : n[1] != 0 ? 1 : 2;
		boolean positive = n[axis] > 0;
		int u = (axis + (positive ? 1 : 2)) % 3;
		int v = (axis + (positive ? 2 : 1)) % 3;
		float[] base = {x, y, z};
		if (positive) {
			base[axis] += CUBE;
		}
		for (int c = 0; c < 4; c++) {
			System.arraycopy(base, 0, at, c * 3, 3);
			if (c == 1 || c == 2) {
				at[c * 3 + u] += CUBE;
			}
			if (c >= 2) {
				at[c * 3 + v] += CUBE;
			}
		}
		return at;
	}

	private static Face mirrored(Face face) {
		float[] at = new float[12];
		for (int c = 0; c < 4; c++) {
			int from = (3 - c) * 3;
			at[c * 3] = -face.at[from];
			at[c * 3 + 1] = face.at[from + 1];
			at[c * 3 + 2] = face.at[from + 2];
		}
		return new Face(at, -face.nx, face.ny, face.nz, face.kind, face.shade);
	}
}
