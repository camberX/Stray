package dev.stray.client.render;

import dev.stray.client.util.Text;

import java.util.List;
import java.util.regex.Pattern;

/** Which lines of Hypixel's sidebar the scoreboard box leaves out. */
public final class ScoreboardHide {
	/** What can be hidden, in the bit order of {@code scoreboardHide}. */
	public static final String[] LABELS = {
		"Title", "Website link", "Empty lines", "Date and lobby", "SkyBlock date", "SkyBlock time", "Location", "Profile type",
		"Purse", "Bits", "Objective", "Slayer quest", "Dungeon time", "Dungeon cleared", "Dungeon keys", "Dungeon team"
	};
	private static final int TITLE = 1;
	private static final int EMPTY = 1 << 2;
	private static final int OBJECTIVE = 1 << 10;
	private static final int SLAYER = 1 << 11;

	/** One line each, in the order of the labels. Null: not a line of its own, or more than one line. */
	private static final Pattern[] LINES = {
		null,
		Pattern.compile("^(?:\\w+\\.)?hypixel\\.net$"),
		null,
		Pattern.compile("^\\d{2}/\\d{2}/\\d{2}\\b.*$"),
		Pattern.compile("^(?:Early |Late )?(?:Spring|Summer|Autumn|Winter) \\d{1,2}(?:st|nd|rd|th)$"),
		Pattern.compile("^\\d{1,2}:\\d{2}(?:am|pm)\\b.*$"),
		Pattern.compile("^[⏣ф]\\s*\\S.*$"),
		Pattern.compile("^\\S\\s*(?:Ironman|Stranded|Bingo)$"),
		Pattern.compile("^(?:Purse|Piggy): .*$"),
		Pattern.compile("^Bits: .*$"),
		null,
		null,
		Pattern.compile("^Time Elapsed: .*$"),
		Pattern.compile("^Cleared: .*$"),
		Pattern.compile("^Keys: ?.*$"),
		Pattern.compile("^\\[[MBAHT]] \\S+ .+$")
	};

	private ScoreboardHide() {
	}

	static boolean title(int hide) {
		return (hide & TITLE) != 0;
	}

	/** True for every line to leave out. Gaps left behind by hidden lines close up. */
	public static boolean[] hidden(List<String> lines, int hide) {
		boolean[] out = new boolean[lines.size()];
		if ((hide & ~TITLE) == 0) {
			return out;
		}
		// The objective and the slayer quest go on until the next empty line.
		boolean section = false;
		boolean gap = true;
		int lastGap = -1;
		for (int i = 0; i < out.length; i++) {
			String line = plain(lines.get(i));
			if (line.isEmpty()) {
				section = false;
				out[i] = gap || (hide & EMPTY) != 0;
				if (!out[i]) {
					lastGap = i;
				}
				gap = true;
				continue;
			}
			if (line.startsWith("Objective")) {
				section = (hide & OBJECTIVE) != 0;
			} else if (line.equals("Slayer Quest")) {
				section = (hide & SLAYER) != 0;
			}
			// The link closes the sidebar, with or without an empty line above it.
			boolean link = LINES[1].matcher(line).matches();
			out[i] = section && !link || single(line, hide);
			if (!out[i]) {
				gap = false;
			}
		}
		if (gap && lastGap >= 0) {
			out[lastGap] = true;
		}
		return out;
	}

	private static boolean single(String line, int hide) {
		for (int i = 0; i < LINES.length; i++) {
			if ((hide & 1 << i) != 0 && LINES[i] != null && LINES[i].matcher(line).matches()) {
				return true;
			}
		}
		return false;
	}

	/** Without colour codes and the emoji Hypixel puts in its lines to keep them apart. */
	private static String plain(String line) {
		String text = Text.strip(line);
		StringBuilder out = new StringBuilder(text.length());
		for (int i = 0; i < text.length(); i++) {
			char c = text.charAt(i);
			if (!Character.isSurrogate(c) && c != '\u26BD' && c != '\uFE0F' && c != '\u200B') {
				out.append(c == '\u00A0' ? ' ' : c);
			}
		}
		return out.toString().trim();
	}
}
