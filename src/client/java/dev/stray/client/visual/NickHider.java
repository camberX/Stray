package dev.stray.client.visual;

import dev.stray.client.config.StrayConfig;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.contents.PlainTextContents;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.util.FormattedCharSequence;

import java.util.Optional;

public final class NickHider {
	/** How deep this thread is inside a rewrite (a plain counter, so reading it allocates nothing). */
	private static final class Depth {
		int value;
	}

	private static final ThreadLocal<Depth> DEPTH = ThreadLocal.withInitial(Depth::new);

	/** Neither name feature is on: every text hook can hand its text straight back. */
	private static boolean idle() {
		StrayConfig config = StrayConfig.get();
		return !config.nickEnabled && !config.hideOtherNames;
	}
	private static String cachedRaw = "";
	private static Component cachedFormatted = Component.empty();
	private static String cachedPlain = "";

	private NickHider() {
	}

	public static boolean active() {
		return DEPTH.get().value == 0 && StrayConfig.get().nickEnabled && !realName().isEmpty();
	}

	public static void resume() {
		Depth depth = DEPTH.get();
		depth.value = Math.max(0, depth.value - 1);
	}

	public static String realName() {
		Minecraft client = Minecraft.getInstance();
		String name = (client.player != null ? client.player.getGameProfile() : client.getGameProfile()).name();
		return name == null ? "" : name;
	}

	public static String plainNick() {
		refreshCache();
		return cachedPlain.isEmpty() ? realName() : cachedPlain;
	}

	public static Component formattedNick() {
		refreshCache();
		return cachedFormatted;
	}

	private static String rewriteSelf(String text) {
		if (!active() || text == null || text.isEmpty()) {
			return text;
		}
		String name = realName();
		return indexOfName(text, name, 0) < 0 ? text : replaceName(text, name, plainNick());
	}

	private static Component rewriteSelf(Component component) {
		if (!active() || component == null) {
			return component;
		}
		String name = realName();
		if (indexOfName(component.getString(), name, 0) < 0) {
			return component;
		}
		DEPTH.get().value++;
		try {
			if (NickSteal.active()) {
				// Rank and level tags live in sibling components before the
				// name, so swap them in flat legacy text. Hover and click
				// events on that line are dropped; only lines with a tag in
				// front of our name take this path.
				String tagged = NickSteal.rewriteTags(NickSteal.toLegacy(component), name);
				if (tagged != null) {
					return parseLegacy(replaceName(tagged, name, plainNick()));
				}
			}
			return rewriteTree(component, name);
		} finally {
			resume();
		}
	}

	/** Your own name (nick hider), then everyone else's (Hide other names). */
	public static String rewrite(String text) {
		if (idle()) {
			return text;
		}
		String out = rewriteSelf(text);
		return DEPTH.get().value > 0 ? out : OtherNames.rewrite(out);
	}

	/**
	 * Only your own name: for chat as it comes in, which Stray's trackers (party finder stats,
	 * dungeon party, leap menu) still read with everyone else's real names. Other names are
	 * swapped later, when the line is drawn.
	 */
	public static Component rewriteOwnName(Component component) {
		return rewriteSelf(component);
	}

	public static Component rewrite(Component component) {
		if (idle()) {
			return component;
		}
		Component out = rewriteSelf(component);
		return DEPTH.get().value > 0 ? out : OtherNames.rewrite(out);
	}

	/** Names, then your visual words: every line of text the game draws comes through here. */
	public static FormattedCharSequence rewrite(FormattedCharSequence sequence) {
		if (idle()) {
			return VisualWords.rewrite(sequence);
		}
		FormattedCharSequence out = rewriteSelf(sequence);
		return VisualWords.rewrite(DEPTH.get().value > 0 ? out : OtherNames.rewrite(out));
	}

	/** Reused per thread: the characters and styles of the sequence being checked. */
	private static final ThreadLocal<StyledText> BUF = ThreadLocal.withInitial(() -> new StyledText(128));
	private static String nickRunsFor = null;
	/** The nick with only the styles it sets itself. */
	private static StyledText nickRuns;

	/**
	 * The last stop before text is drawn: titles, the scoreboard and anything else that reaches
	 * the screen as a char sequence. Works on the whole line, so a name split across several
	 * components (Hypixel's scoreboard team prefix and suffix) is still found.
	 */
	private static FormattedCharSequence rewriteSelf(FormattedCharSequence sequence) {
		if (sequence == null || !active()) {
			return sequence;
		}
		String name = realName();
		StyledText in = BUF.get();
		in.len = 0;
		sequence.accept(in);
		int at = find(in, name, 0);
		if (at < 0) {
			return sequence;
		}
		refreshNickRuns();
		StyledText out = new StyledText(in.len + 16);
		int i = 0;
		while (i < in.len) {
			if (i == at) {
				out.add(nickRuns, in.styles[i]);
				i += name.length();
				at = find(in, name, i);
			} else {
				out.add(in.cps[i], in.styles[i]);
				i++;
			}
		}
		return out;
	}

	/** Start of the next whole-word match of {@code name} in the buffer from {@code from}, or -1. */
	private static int find(StyledText buf, String name, int from) {
		int n = name.length();
		for (int start = from; start + n <= buf.len; start++) {
			int k = 0;
			while (k < n && buf.cps[start + k] == name.charAt(k)) {
				k++;
			}
			if (k == n && (start == 0 || !nameChar(buf.cps[start - 1])) && (start + n == buf.len || !nameChar(buf.cps[start + n]))) {
				return start;
			}
		}
		return -1;
	}

	/** Letters, digits and underscores: what a name (or a whole word) is made of. */
	static boolean nameChar(int cp) {
		return Character.isLetterOrDigit(cp) || cp == '_';
	}

	/** The nick as characters with their own styles (only what the nick sets itself). */
	private static synchronized void refreshNickRuns() {
		Component nick = formattedNick();
		String key = cachedRaw;
		if (key.equals(nickRunsFor)) {
			return;
		}
		StyledText runs = new StyledText(128);
		nick.visit((style, text) -> {
			runs.add(text, style);
			return Optional.empty();
		}, Style.EMPTY);
		if (runs.len == 0) {
			runs.add(realName(), Style.EMPTY);
		}
		nickRuns = runs;
		nickRunsFor = key;
	}

	/** The colour of a {@code #RRGGBB} at {@code at}, or -1 when there is none. */
	private static int hexAt(String raw, int at) {
		if (at + 7 > raw.length() || raw.charAt(at) != '#') {
			return -1;
		}
		int rgb = 0;
		for (int i = at + 1; i < at + 7; i++) {
			int digit = Character.digit(raw.charAt(i), 16);
			if (digit < 0) {
				return -1;
			}
			rgb = rgb << 4 | digit;
		}
		return rgb;
	}

	/** Text with {@code &} or {@code §} codes: Minecraft's own, and any colour as {@code &#RRGGBB}. */
	public static Component parseLegacy(String raw) {
		if (raw == null || raw.isEmpty()) {
			return Component.empty();
		}
		MutableComponent root = Component.empty();
		Style style = Style.EMPTY;
		StringBuilder buffer = new StringBuilder();
		for (int i = 0; i < raw.length(); i++) {
			char current = raw.charAt(i);
			if ((current == '&' || current == '§') && i + 1 < raw.length()) {
				char code = Character.toLowerCase(raw.charAt(i + 1));
				ChatFormatting formatting = ChatFormatting.getByCode(code);
				if (formatting != null) {
					flush(root, buffer, style);
					style = formatting == ChatFormatting.RESET ? Style.EMPTY : style.applyFormat(formatting);
					i++;
					continue;
				}
				int hex = hexAt(raw, i + 1);
				if (hex >= 0) {
					flush(root, buffer, style);
					style = style.withColor(hex);
					i += 7;
					continue;
				}
				if (raw.charAt(i + 1) == current) {
					buffer.append(current);
					i++;
					continue;
				}
			}
			buffer.append(current);
		}
		flush(root, buffer, style);
		return root;
	}

	private static void refreshCache() {
		String raw = NickSteal.active() ? NickSteal.name() : StrayConfig.get().nick;
		if (raw == null) {
			raw = "";
		}
		if (raw.equals(cachedRaw)) {
			return;
		}
		cachedRaw = raw;
		cachedFormatted = parseLegacy(raw);
		cachedPlain = ChatFormatting.stripFormatting(cachedFormatted.getString());
	}

	private static Component rewriteTree(Component component, String name) {
		MutableComponent out;
		var contents = component.getContents();
		if (contents instanceof PlainTextContents plain) {
			out = Component.empty().setStyle(component.getStyle());
			appendReplaced(out, plain.text(), component.getStyle(), name);
		} else if (contents instanceof TranslatableContents trans) {
			Object[] args = trans.getArgs();
			Object[] next = new Object[args.length];
			for (int i = 0; i < args.length; i++) {
				next[i] = switch (args[i]) {
					case Component nested -> rewriteTree(nested, name);
					case String text -> replaceName(text, name, plainNick());
					case null, default -> args[i];
				};
			}
			out = Component.translatableWithFallback(trans.getKey(), trans.getFallback(), next).setStyle(component.getStyle());
		} else {
			out = component.plainCopy().setStyle(component.getStyle());
		}
		for (Component sibling : component.getSiblings()) {
			out.append(rewriteTree(sibling, name));
		}
		return out;
	}

	private static void appendReplaced(MutableComponent out, String text, Style style, String name) {
		int cursor = 0;
		int at;
		while ((at = indexOfName(text, name, cursor)) >= 0) {
			if (at > cursor) {
				out.append(Component.literal(text.substring(cursor, at)).setStyle(style));
			}
			out.append(formattedNick().copy());
			cursor = at + name.length();
		}
		if (cursor < text.length()) {
			out.append(Component.literal(text.substring(cursor)).setStyle(style));
		}
	}

	private static String replaceName(String text, String name, String nick) {
		StringBuilder out = new StringBuilder(text.length());
		int cursor = 0;
		int at;
		while ((at = indexOfName(text, name, cursor)) >= 0) {
			out.append(text, cursor, at).append(nick);
			cursor = at + name.length();
		}
		return out.append(text, cursor, text.length()).toString();
	}

	private static int indexOfName(String text, String name, int from) {
		int at = text.indexOf(name, from);
		while (at >= 0) {
			int end = at + name.length();
			if ((at == 0 || !nameChar(text.charAt(at - 1))) && (end == text.length() || !nameChar(text.charAt(end)))) {
				return at;
			}
			at = text.indexOf(name, end);
		}
		return -1;
	}

	private static void flush(MutableComponent root, StringBuilder buffer, Style style) {
		if (!buffer.isEmpty()) {
			root.append(Component.literal(buffer.toString()).setStyle(style));
			buffer.setLength(0);
		}
	}
}
