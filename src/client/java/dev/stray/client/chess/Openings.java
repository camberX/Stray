package dev.stray.client.chess;

import dev.stray.Stray;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.random.RandomGenerator;

/** Opening names, by position so other move orders count too. The better bots play from them. */
final class Openings {
	private static final Map<Long, String> NAMES = new HashMap<>();
	private static final Map<Long, List<Integer>> REPLIES = new HashMap<>();

	static {
		try (InputStream in = Openings.class.getResourceAsStream("/assets/stray/chess/openings.txt");
			 BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
			for (String line; (line = reader.readLine()) != null; ) {
				int bar = line.indexOf('|');
				if (bar > 0) {
					add(line.substring(0, bar), line.substring(bar + 1).split(" "));
				}
			}
		} catch (Exception e) {
			Stray.LOGGER.warn("Chess openings could not be read", e);
		}
	}

	private Openings() {
	}

	private static void add(String name, String[] line) {
		Position p = new Position();
		for (String san : line) {
			int found = 0;
			for (int move : p.legal()) {
				if (p.san(move).equals(san)) {
					found = move;
				}
			}
			if (found == 0) {
				Stray.LOGGER.warn("Chess opening {} has a bad move: {}", name, san);
				return;
			}
			List<Integer> replies = REPLIES.computeIfAbsent(p.hash, k -> new ArrayList<>());
			if (!replies.contains(found)) {
				replies.add(found);
			}
			p.make(found);
		}
		NAMES.put(p.hash, name);
	}

	static int count() {
		return NAMES.size();
	}

	/** The name of this exact position, or null. */
	static String name(Position p) {
		return NAMES.get(p.hash);
	}

	/** Whether a known opening goes through this position. */
	static boolean known(Position p) {
		return NAMES.containsKey(p.hash) || REPLIES.containsKey(p.hash);
	}

	/** A sound move from the book, or 0. The first moves stick to the common ones. */
	static int reply(Position p, RandomGenerator random) {
		List<Integer> replies = REPLIES.get(p.hash);
		if (replies == null) {
			return 0;
		}
		int common = p.ply == 0 ? 4 : replies.size();
		return replies.get(random.nextInt(Math.min(common, replies.size())));
	}
}
