package dev.stray.client.search;

import java.util.function.ToIntFunction;

/** The text a search sends, and how it goes onto Hypixel's sign. */
public final class SearchText {
	private static final String STAR = "✪";
	private static final char FIRST_MASTER = '➊';

	/** The two lines you type on. {@code cut} when the text was too long for them. */
	public record Lines(String first, String second, boolean cut) {
		public String joined() {
			return second.isEmpty() ? first : first + " " + second;
		}
	}

	private SearchText() {
	}

	/** {@code stars} 0-10 (over 5 is master stars); {@code level} 0 for any. */
	public static String compose(String name, int stars, int level) {
		String text = level > 0 ? "[Lvl " + level + "] " + name : name;
		if (stars > 0) {
			text += " " + STAR.repeat(Math.min(5, stars));
			if (stars > 5) {
				text += (char) (FIRST_MASTER + Math.min(stars, 10) - 6);
			}
		}
		return text;
	}

	public static String star(int number) {
		return number <= 5 ? STAR : String.valueOf((char) (FIRST_MASTER + number - 6));
	}

	/**
	 * Splits the text at a space so both lines are as wide as the game lets you type. Too long:
	 * with stars the front is cut (they are at the end and still have to match), else the end.
	 */
	public static Lines lines(String text, boolean stars, ToIntFunction<String> width, int max) {
		text = text.trim();
		// Hypixel's sign takes a text that starts with "null" for an empty one.
		if (text.toLowerCase(java.util.Locale.ROOT).startsWith("null")) {
			text = "\"" + text + "\"";
		}
		String left = text;
		while (!left.isEmpty()) {
			Lines lines = split(left, width, max, !left.equals(text));
			if (lines != null) {
				return lines;
			}
			left = stars ? left.substring(left.offsetByCodePoints(0, 1)).stripLeading()
				: left.substring(0, left.offsetByCodePoints(left.length(), -1)).stripTrailing();
		}
		return new Lines("", "", false);
	}

	private static Lines split(String text, ToIntFunction<String> width, int max, boolean cut) {
		if (width.applyAsInt(text) <= max) {
			return new Lines(text, "", cut);
		}
		for (int at = text.lastIndexOf(' '); at > 0; at = text.lastIndexOf(' ', at - 1)) {
			String first = text.substring(0, at);
			if (width.applyAsInt(first) <= max) {
				String second = text.substring(at + 1);
				return width.applyAsInt(second) <= max ? new Lines(first, second, cut) : null;
			}
		}
		return null;
	}
}
