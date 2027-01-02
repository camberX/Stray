package dev.stray.client.dungeon;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** The order to finish the rooms on the map in: the one that has the most secrets in hand at any moment, whenever the run ends. */
final class NextRoom {
	static final double HOP = 2.5; // seconds from one door to the next
	private static final int MOST = 10; // rooms looked at together, the nearest ones

	/** What is left to find in a room and about how long that takes. No secrets: only passed through. */
	record Stop(int secrets, double seconds) {}

	private NextRoom() {}

	/** links: room -> rooms a door leads to. Empty when nothing is left within reach. */
	static List<String> order(String here, Map<String, Set<String>> links, Map<String, Stop> stops) {
		Map<String, String> back = walk(here, links);
		List<String> to = new ArrayList<>();
		for (String r : back.keySet()) if (!r.equals(here) && stops.containsKey(r) && stops.get(r).secrets > 0 && to.size() < MOST) to.add(r);
		int n = to.size();
		if (n == 0) return List.of();
		double[][] cost = new double[n + 1][n]; // the last row starts from here
		int[][] through = new int[n + 1][n]; // rooms on the way that would be finished first
		for (int i = 0; i <= n; i++) {
			Map<String, String> b = i == n ? back : walk(to.get(i), links);
			for (int j = 0; j < n; j++) {
				if (i == j) continue;
				List<String> way = path(b, to.get(j));
				cost[i][j] = HOP * (way.size() - 1) + stops.get(to.get(j)).seconds;
				for (String r : way.subList(1, way.size() - 1)) if (to.contains(r)) through[i][j] |= 1 << to.indexOf(r);
			}
		}
		double[][] best = new double[1 << n][n];
		int[][] from = new int[1 << n][n];
		for (double[] row : best) Arrays.fill(row, Double.MAX_VALUE);
		for (int set = 0; set < 1 << n; set++) {
			int left = 0;
			for (int j = 0; j < n; j++) if ((set >> j & 1) == 0) left += stops.get(to.get(j)).secrets;
			for (int i = set == 0 ? n : 0; i < (set == 0 ? n + 1 : n); i++) {
				double so = set == 0 ? 0 : best[set][i];
				if (so == Double.MAX_VALUE) continue;
				for (int j = 0; j < n; j++) {
					if ((set >> j & 1) == 1 || (through[i][j] & ~set) != 0) continue;
					double cost2 = so + cost[i][j] * left; // every secret not in hand yet waits this long
					if (cost2 >= best[set | 1 << j][j]) continue;
					best[set | 1 << j][j] = cost2;
					from[set | 1 << j][j] = i;
				}
			}
		}
		int set = (1 << n) - 1, last = 0;
		for (int j = 1; j < n; j++) if (best[set][j] < best[set][last]) last = j;
		List<String> order = new ArrayList<>();
		while (set != 0) {
			order.add(to.get(last));
			int before = from[set][last];
			set &= ~(1 << last);
			last = before;
		}
		Collections.reverse(order);
		return order;
	}

	/** The first room to step into on the way there. */
	static String first(String here, String there, Map<String, Set<String>> links) {
		return path(walk(here, links), there).get(1);
	}

	/** Every room in reach, nearest first, with the one before it. */
	private static Map<String, String> walk(String here, Map<String, Set<String>> links) {
		Map<String, String> back = new LinkedHashMap<>();
		Deque<String> next = new ArrayDeque<>(List.of(here));
		back.put(here, null);
		while (!next.isEmpty()) {
			String r = next.poll();
			for (String to : links.getOrDefault(r, Set.of())) {
				if (back.containsKey(to)) continue;
				back.put(to, r);
				next.add(to);
			}
		}
		return back;
	}

	private static List<String> path(Map<String, String> back, String to) {
		List<String> way = new ArrayList<>();
		for (String r = to; r != null; r = back.get(r)) way.add(r);
		Collections.reverse(way);
		return way;
	}
}
