package dev.stray.client.mining;

import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumSet;
import java.util.IntSummaryStatistics;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Finds the fossil buried in the Fossil Excavator's 9x6 board. It keeps every placement
 * (fossil, turned, mirrored, moved) that still fits what has been dug, and digs the tile
 * most of them share. The idea is SkyHanni's fossil solver; a board is a 54-bit mask here.
 */
public final class FossilSolver {
	public static final int WIDTH = 9;
	public static final int HEIGHT = 6;
	public static final int TILES = WIDTH * HEIGHT;

	/**
	 * First digs while nothing is hit yet, found by search: with these 401 of the 404 possible
	 * boards are done within 18 digs, 4 more than when always taking the likeliest tile.
	 */
	private static final int[] OPENING = {22, 21, 32, 24, 28, 41, 29, 25};

	/** Shapes as they lie unturned, one string per row. */
	public enum Fossil {
		TUSK("Tusk", true, true, "..#..", ".#.#.", "#...#", "#..#.", "#...."),
		WEBBED("Webbed", false, true, "..###..", ".#.#.#.", "#..#..#", "...#..."),
		CLUB("Club", false, true, "...####.", "..#....#", "##....#.", "##......"),
		SPINE("Spine", true, false, "..##..", ".####.", "######"),
		CLAW("Claw", true, true, "....#.", "..####", ".#.##.", "#.#.#.", ".#.#.."),
		FOOTPRINT("Footprint", true, false, "...##", ".##..", "#####", ".##..", "...##"),
		HELIX("Helix", true, true, "####", "#..#", "##.#", "...#", "####"),
		UGLY("Ugly", true, false, ".####.", "######", ".####.", "..##..");

		public final String label;
		public final int size;
		private final Set<Long> placements = new LinkedHashSet<>();

		/** {@code quarterTurns}: also found on its side. {@code mirrored}: also found mirrored. */
		Fossil(String label, boolean quarterTurns, boolean mirrored, String... rows) {
			this.label = label;
			List<int[]> tiles = new ArrayList<>();
			for (int y = 0; y < rows.length; y++) {
				for (int x = 0; x < rows[y].length(); x++) {
					if (rows[y].charAt(x) == '#') {
						tiles.add(new int[] {x, y});
					}
				}
			}
			this.size = tiles.size();
			for (int turn = 0; turn < 4; turn++) {
				if (quarterTurns || turn % 2 == 0) {
					place(tiles);
					if (mirrored) {
						place(tiles.stream().map(tile -> new int[] {-tile[0], tile[1]}).toList());
					}
				}
				tiles = tiles.stream().map(tile -> new int[] {-tile[1], tile[0]}).toList();
			}
		}

		/** Every spot on the board this way round fits. */
		private void place(List<int[]> tiles) {
			IntSummaryStatistics xs = tiles.stream().mapToInt(tile -> tile[0]).summaryStatistics();
			IntSummaryStatistics ys = tiles.stream().mapToInt(tile -> tile[1]).summaryStatistics();
			for (int left = 0; left + xs.getMax() - xs.getMin() < WIDTH; left++) {
				for (int top = 0; top + ys.getMax() - ys.getMin() < HEIGHT; top++) {
					long mask = 0;
					for (int[] tile : tiles) {
						mask |= 1L << ((tile[1] - ys.getMin() + top) * WIDTH + tile[0] - xs.getMin() + left);
					}
					placements.add(mask);
				}
			}
		}
	}

	/** {@code slot} is the tile to dig, -1 when the fossil is out or nothing fits ({@code left} 0). */
	public record Move(int slot, double chance, int left) {
	}

	private FossilSolver() {
	}

	/** Fossils whose progress shows as {@code percent} with {@code found} tiles dug out. */
	public static Set<Fossil> byProgress(int found, double percent) {
		Set<Fossil> out = EnumSet.noneOf(Fossil.class);
		for (Fossil fossil : Fossil.values()) {
			if (Math.abs(found * 100.0 / fossil.size - percent) < 0.11) {
				out.add(fossil);
			}
		}
		return out;
	}

	/** {@code found} and {@code empty} are masks of dug tiles with and without fossil. */
	public static Move next(long found, long empty, Collection<Fossil> fossils) {
		int[] covers = new int[TILES];
		int left = 0;
		for (Fossil fossil : fossils) {
			for (long mask : fossil.placements) {
				if ((mask & empty) != 0 || (mask & found) != found) {
					continue;
				}
				left++;
				for (long rest = mask & ~found; rest != 0; rest &= rest - 1) {
					covers[Long.numberOfTrailingZeros(rest)]++;
				}
			}
		}
		int best = found == 0 && fossils.size() == Fossil.values().length ? opening(empty) : -1;
		if (best >= 0 && covers[best] > 0) {
			return new Move(best, (double) covers[best] / left, left);
		}
		best = -1;
		for (int slot = 0; slot < TILES; slot++) {
			if (covers[slot] > 0 && (best < 0 || covers[slot] > covers[best])) {
				best = slot;
			}
		}
		return new Move(best, best < 0 ? 0 : (double) covers[best] / left, left);
	}

	/** The next opening dig, -1 when it is used up or other tiles were dug. */
	private static int opening(long empty) {
		long dug = 0;
		for (int slot : OPENING) {
			if (dug == empty) {
				return slot;
			}
			dug |= 1L << slot;
		}
		return -1;
	}
}
