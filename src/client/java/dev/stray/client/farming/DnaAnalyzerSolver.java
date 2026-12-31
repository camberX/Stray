package dev.stray.client.farming;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * SkyHanni DnaAnalyzerSolver board search: permute each mutable column, connect
 * adjacent columns, and emit the column-internal swaps for a cheapest path.
 */
public final class DnaAnalyzerSolver {
	public static final int ROWS = 4;
	public static final int COLUMNS = 9;
	public static final int UNREACHABLE = 1_000;

	private static final List<int[]> ROW_PERMUTATIONS = rowPermutations();

	private DnaAnalyzerSolver() {
	}

	public enum Color {
		RED,
		YELLOW,
		BLUE,
		GREEN
	}

	public record Cell(int column, int row) {
		public int slot() {
			return column + (row + 1) * 9;
		}
	}

	public record Swap(Cell a, Cell b) {
	}

	public record Solution(int swapsNeeded, List<Swap> swaps) {
		public static Solution none() {
			return new Solution(UNREACHABLE, List.of());
		}

		public boolean reachable() {
			return swapsNeeded < UNREACHABLE;
		}
	}

	public static Solution solve(Color[][] columns, boolean allowEnds) {
		int firstMutable = allowEnds ? 0 : 1;
		int mutableCount = allowEnds ? COLUMNS : COLUMNS - 2;
		int permCount = ROW_PERMUTATIONS.size();

		int[][] dp = new int[mutableCount][permCount];
		int[][] parent = new int[mutableCount][permCount];
		Color[][][] perms = new Color[mutableCount][permCount][];
		@SuppressWarnings("unchecked")
		List<int[]>[][] swapMap = new List[mutableCount][permCount];

		for (int i = 0; i < mutableCount; i++) {
			Arrays.fill(dp[i], UNREACHABLE);
			Color[] column = columns[firstMutable + i];
			for (int p = 0; p < permCount; p++) {
				perms[i][p] = permute(column, ROW_PERMUTATIONS.get(p));
				swapMap[i][p] = minimumColumnSwaps(column, perms[i][p]);
			}
		}

		for (int p = 0; p < permCount; p++) {
			if (allowEnds || canColumnsConnect(columns[0], perms[0][p])) {
				dp[0][p] = swapMap[0][p].size();
			}
		}

		for (int i = 1; i < mutableCount; i++) {
			for (int p = 0; p < permCount; p++) {
				for (int q = 0; q < permCount; q++) {
					int newCost = dp[i - 1][q] + swapMap[i][p].size();
					if (dp[i - 1][q] != UNREACHABLE && newCost < dp[i][p]
						&& canColumnsConnect(perms[i - 1][q], perms[i][p])) {
						dp[i][p] = newCost;
						parent[i][p] = q;
					}
				}
			}
		}

		int best = UNREACHABLE;
		int last = -1;
		for (int p = 0; p < permCount; p++) {
			if (dp[mutableCount - 1][p] < best
				&& (allowEnds || canColumnsConnect(perms[mutableCount - 1][p], columns[COLUMNS - 1]))) {
				best = dp[mutableCount - 1][p];
				last = p;
			}
		}
		if (last == -1) {
			return Solution.none();
		}

		List<Swap> result = new ArrayList<>();
		for (int i = mutableCount - 1; i >= 0; i--) {
			int column = firstMutable + i;
			for (int[] pair : swapMap[i][last]) {
				result.add(new Swap(new Cell(column, pair[0]), new Cell(column, pair[1])));
			}
			last = parent[i][last];
		}
		return new Solution(best, List.copyOf(result));
	}

	private static Color[] permute(Color[] column, int[] perm) {
		Color[] out = new Color[ROWS];
		for (int r = 0; r < ROWS; r++) {
			out[r] = column[perm[r]];
		}
		return out;
	}

	private static boolean canColumnsConnect(Color[] a, Color[] b) {
		for (int r = 0; r < ROWS; r++) {
			Color v = a[r];
			if (b[r] != v && (r == 0 || b[r - 1] != v) && (r == ROWS - 1 || b[r + 1] != v)) {
				return false;
			}
		}
		return true;
	}

	private static List<int[]> minimumColumnSwaps(Color[] from, Color[] to) {
		int[] pos = new int[ROWS];
		for (int i = 0; i < ROWS; i++) {
			pos[Arrays.asList(from).indexOf(to[i])] = i;
		}
		boolean[] visited = new boolean[ROWS];
		List<int[]> swaps = new ArrayList<>();
		for (int i = 0; i < ROWS; i++) {
			for (int cur = i; !visited[cur]; cur = pos[cur]) {
				visited[cur] = true;
				if (cur != i) {
					swaps.add(new int[]{i, cur});
				}
			}
		}
		return swaps;
	}

	private static List<int[]> rowPermutations() {
		List<int[]> perms = new ArrayList<>();
		generate(perms, new int[]{0, 1, 2, 3}, 0);
		return perms;
	}

	private static void generate(List<int[]> perms, int[] values, int start) {
		if (start == ROWS) {
			perms.add(values.clone());
			return;
		}
		for (int i = start; i < ROWS; i++) {
			swap(values, start, i);
			generate(perms, values, start + 1);
			swap(values, start, i);
		}
	}

	private static void swap(int[] values, int a, int b) {
		int tmp = values[a];
		values[a] = values[b];
		values[b] = tmp;
	}
}
