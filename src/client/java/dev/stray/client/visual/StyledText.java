package dev.stray.client.visual;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.FormattedCharSink;

import java.util.Arrays;

/** Characters with their styles: filled like a sink, then drawn as a sequence. */
final class StyledText implements FormattedCharSequence, FormattedCharSink {
	int[] cps;
	Style[] styles;
	int len;

	StyledText(int capacity) {
		cps = new int[capacity];
		styles = new Style[capacity];
	}

	void add(int cp, Style style) {
		if (len == cps.length) {
			cps = Arrays.copyOf(cps, len * 2);
			styles = Arrays.copyOf(styles, len * 2);
		}
		cps[len] = cp;
		styles[len] = style;
		len++;
	}

	void add(String text, Style style) {
		int cp;
		for (int i = 0; i < text.length(); i += Character.charCount(cp)) {
			cp = text.codePointAt(i);
			add(cp, style);
		}
	}

	/** Adds other text; what its styles leave open comes from {@code base}. */
	void add(StyledText other, Style base) {
		for (int i = 0; i < other.len; i++) {
			add(other.cps[i], other.styles[i].applyTo(base));
		}
	}

	@Override
	public boolean accept(int index, Style style, int cp) {
		add(cp, style);
		return true;
	}

	@Override
	public boolean accept(FormattedCharSink sink) {
		for (int i = 0; i < len; i++) {
			if (!sink.accept(i, styles[i], cps[i])) {
				return false;
			}
		}
		return true;
	}

	/** The same as a component, one part per run of equal styles. */
	Component component() {
		MutableComponent root = Component.empty();
		StringBuilder run = new StringBuilder();
		for (int i = 0; i < len; i++) {
			run.appendCodePoint(cps[i]);
			if (i + 1 == len || !styles[i + 1].equals(styles[i])) {
				root.append(Component.literal(run.toString()).setStyle(styles[i]));
				run.setLength(0);
			}
		}
		return root;
	}
}
