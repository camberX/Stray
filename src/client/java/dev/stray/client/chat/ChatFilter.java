package dev.stray.client.chat;

import dev.stray.client.config.StrayConfig;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

/**
 * Chat filter, after Blade Addons (CC0): every game message is checked against your list of
 * regexes, and a message one of them matches in full is never shown. Action-bar text is left alone.
 */
public final class ChatFilter {
	private static List<String> cachedSource = List.of();
	private static List<Pattern> cached = List.of();

	private ChatFilter() {
	}

	/** False when the message should be hidden. */
	public static boolean allowChat(Component message, boolean overlay) {
		StrayConfig config = StrayConfig.get();
		if (overlay || !config.chatFilterEnabled || config.chatFilters == null || config.chatFilters.isEmpty()) {
			return true;
		}
		return match(message.getString()) < 0;
	}

	/** Index of the first filter that matches the whole text, or -1. */
	public static int match(String text) {
		StrayConfig config = StrayConfig.get();
		if (text == null || config.chatFilters == null) {
			return -1;
		}
		if (config.chatFilterIgnoreColors) {
			text = text.replaceAll("§.", "");
		}
		List<Pattern> patterns = patterns(config.chatFilters);
		for (int i = 0; i < patterns.size(); i++) {
			Pattern pattern = patterns.get(i);
			if (pattern != null && pattern.matcher(text).matches()) {
				return i;
			}
		}
		return -1;
	}

	/** Why a filter can't be used, or null when it is a valid regex. */
	public static String error(String regex) {
		if (regex == null || regex.isEmpty()) {
			return "Empty filter";
		}
		try {
			Pattern.compile(regex);
			return null;
		} catch (PatternSyntaxException e) {
			return e.getDescription();
		}
	}

	private static synchronized List<Pattern> patterns(List<String> source) {
		if (!source.equals(cachedSource)) {
			List<Pattern> next = new ArrayList<>(source.size());
			for (String regex : source) {
				Pattern pattern = null;
				if (regex != null && !regex.isEmpty()) {
					try {
						pattern = Pattern.compile(regex);
					} catch (PatternSyntaxException ignored) {
						// Shown as invalid in the editor; skipped here.
					}
				}
				next.add(pattern);
			}
			cachedSource = List.copyOf(source.stream().map(s -> s == null ? "" : s).toList());
			cached = next;
		}
		return cached;
	}
}
