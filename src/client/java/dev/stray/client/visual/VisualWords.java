package dev.stray.client.visual;

import dev.stray.client.config.StrayConfig;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.StringDecomposer;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * "Visual words": your own text in place of other text, wherever the game draws it. It works on
 * whole lines as they are drawn, so words split over several colours are found, and what is
 * stored (chat, item names, the scoreboard) stays as the server sent it for Stray's trackers.
 */
public final class VisualWords {
	public static final int MAX = 200;
	public static final int MAX_TEXT = 128;
	/**
	 * On the style of every character put in. A wrapped or measured line can pass through here
	 * twice, and marked characters are left alone, so "Coal" to "Charcoal" is only done once.
	 */
	private static final String MARK = "stray:visual_word";

	private record Word(int[] from, StyledText to) {
	}

	/** The words ready to match, and the settings they were made from. */
	private record Compiled(List<StrayConfig.VisualWord> source, int revision, boolean matchCase, boolean wholeWords, Word[] words) {
	}

	private static final ThreadLocal<StyledText> BUF = ThreadLocal.withInitial(() -> new StyledText(128));
	private static volatile Compiled compiled;
	private static volatile int revision;
	private static int paused;

	private VisualWords() {
	}

	/** Text drawn until {@link #resume} stays as it is: Stray's menus and text you are typing. */
	public static void pause() {
		paused++;
	}

	public static void resume() {
		paused = Math.max(0, paused - 1);
	}

	// ------------------------------------------------------------------ the word list

	/** Adds a word, or changes the one at {@code index}. False when there is nothing to replace. */
	public static boolean put(StrayConfig config, int index, String from, String to) {
		String needle = plain(from);
		if (needle.isBlank()) {
			return false;
		}
		int at = index;
		for (int i = 0; i < config.visualWords.size() && at < 0; i++) {
			if (config.visualWords.get(i).from.equals(needle)) {
				at = i;
			}
		}
		if (at < 0 && config.visualWords.size() >= MAX) {
			return false;
		}
		StrayConfig.VisualWord row = at >= 0 && at < config.visualWords.size() ? config.visualWords.get(at) : new StrayConfig.VisualWord();
		row.from = needle;
		row.to = to == null ? "" : to;
		if (!config.visualWords.contains(row)) {
			config.visualWords.add(row);
		}
		revision++;
		config.save();
		return true;
	}

	public static void remove(StrayConfig config, int index) {
		if (index >= 0 && index < config.visualWords.size()) {
			config.visualWords.remove(index);
			revision++;
			config.save();
		}
	}

	/** Drops broken rows from a config file. */
	public static void normalize(StrayConfig config) {
		List<StrayConfig.VisualWord> rows = new ArrayList<>();
		if (config.visualWords != null) {
			for (StrayConfig.VisualWord row : config.visualWords) {
				if (row == null || row.from == null || plain(row.from).isBlank() || rows.size() >= MAX) {
					continue;
				}
				row.from = plain(row.from);
				row.to = row.to == null ? "" : row.to;
				rows.add(row);
			}
		}
		config.visualWords = rows;
	}

	/** The text to look for has no colours: those are ignored when matching. */
	private static String plain(String text) {
		return text == null ? "" : text.replaceAll("§.", "");
	}

	private static Word[] words() {
		if (paused > 0) {
			return null;
		}
		StrayConfig config = StrayConfig.get();
		if (!config.visualWordsEnabled || config.visualWords == null || config.visualWords.isEmpty()) {
			return null;
		}
		Compiled now = compiled;
		if (now == null || now.source != config.visualWords || now.revision != revision
			|| now.matchCase != config.visualWordsMatchCase || now.wholeWords != config.visualWordsWhole) {
			now = compile(config);
			compiled = now;
		}
		return now.words;
	}

	private static Compiled compile(StrayConfig config) {
		int made = revision;
		boolean matchCase = config.visualWordsMatchCase;
		List<Word> words = new ArrayList<>();
		for (StrayConfig.VisualWord row : config.visualWords) {
			int[] from = row.from.codePoints().map(cp -> matchCase ? cp : fold(cp)).toArray();
			if (from.length == 0) {
				continue;
			}
			StyledText to = new StyledText(128);
			NickHider.parseLegacy(row.to).visit((style, text) -> {
				to.add(text, style.withInsertion(MARK));
				return Optional.empty();
			}, Style.EMPTY);
			words.add(new Word(from, to));
		}
		// The longest text first: "Enchanted Coal" wins over "Coal".
		words.sort((a, b) -> b.from.length - a.from.length);
		return new Compiled(config.visualWords, made, matchCase, config.visualWordsWhole, words.toArray(Word[]::new));
	}

	private static int fold(int cp) {
		return Character.toLowerCase(Character.toUpperCase(cp));
	}

	// ------------------------------------------------------------------ replacing

	/** The line with your words in it, or the same object when there is nothing to replace. */
	public static FormattedCharSequence rewrite(FormattedCharSequence line) {
		Word[] words = line == null ? null : words();
		if (words == null) {
			return line;
		}
		StyledText in = fresh();
		line.accept(in);
		StyledText out = replace(in, words);
		return out == null ? line : out;
	}

	/** {@code text} with your words in it, or null when there is nothing to replace. */
	public static FormattedCharSequence find(String text) {
		Word[] words = text == null || text.isEmpty() ? null : words();
		if (words == null) {
			return null;
		}
		StyledText in = fresh();
		StringDecomposer.iterateFormatted(text, Style.EMPTY, in);
		return replace(in, words);
	}

	/** Text about to be measured or wrapped, so lines are as long as what will be drawn. */
	public static FormattedText rewrite(FormattedText text) {
		Word[] words = text == null ? null : words();
		if (words == null) {
			return text;
		}
		StyledText in = fresh();
		StringDecomposer.iterateFormatted(text, Style.EMPTY, in);
		StyledText out = replace(in, words);
		return out == null ? text : out.component();
	}

	private static StyledText fresh() {
		StyledText buf = BUF.get();
		buf.len = 0;
		return buf;
	}

	/** Null when none of the words is in there. */
	private static StyledText replace(StyledText in, Word[] words) {
		StrayConfig config = StrayConfig.get();
		boolean matchCase = config.visualWordsMatchCase;
		boolean whole = config.visualWordsWhole;
		StyledText out = null;
		int i = 0;
		while (i < in.len) {
			Word hit = null;
			int first = matchCase ? in.cps[i] : fold(in.cps[i]);
			for (Word word : words) {
				if (word.from[0] == first && matches(in, i, word.from, matchCase, whole)) {
					hit = word;
					break;
				}
			}
			if (hit == null) {
				if (out != null) {
					out.add(in.cps[i], in.styles[i]);
				}
				i++;
				continue;
			}
			if (out == null) {
				out = new StyledText(128);
				for (int k = 0; k < i; k++) {
					out.add(in.cps[k], in.styles[k]);
				}
			}
			// Colours you didn't set, and hover and click, come from the replaced text.
			out.add(hit.to, in.styles[i]);
			i += hit.from.length;
		}
		return out;
	}

	private static boolean matches(StyledText in, int at, int[] from, boolean matchCase, boolean whole) {
		int end = at + from.length;
		if (end > in.len) {
			return false;
		}
		for (int k = 0; k < from.length; k++) {
			int cp = in.cps[at + k];
			if ((matchCase ? cp : fold(cp)) != from[k] || MARK.equals(in.styles[at + k].getInsertion())) {
				return false;
			}
		}
		return !whole
			|| (at == 0 || !NickHider.nameChar(in.cps[at - 1]) || !NickHider.nameChar(from[0]))
			&& (end == in.len || !NickHider.nameChar(in.cps[end]) || !NickHider.nameChar(from[from.length - 1]));
	}
}
