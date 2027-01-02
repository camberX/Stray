package dev.stray.client.ui;

import dev.stray.client.config.StrayConfig;
import dev.stray.client.visual.NickHider;
import dev.stray.client.visual.VisualWords;
import net.minecraft.client.gui.screens.Screen;

import java.util.List;

/** Edit the visual words. Esc returns to the parent menu. */
public class VisualWordsScreen extends SubScreen {
	private final Input from = input("visual-word-0", VisualWords.MAX_TEXT, "Necron");
	private final Input to = input("visual-word-1", VisualWords.MAX_TEXT, "&6&lBig Guy");

	public VisualWordsScreen(Screen parent) {
		super("Visual words", parent, 340);
		from.clean = TextKeys::singleLine;
		to.clean = TextKeys::singleLine;
	}

	@Override
	protected void save() {
		StrayConfig.get().save();
	}

	@Override
	protected float body(float x, float y, float w) {
		StrayConfig config = StrayConfig.get();
		y = savedToggle("Replace words", config.visualWordsEnabled, x, y, w, v -> config.visualWordsEnabled = v);
		y = savedToggle("Match case", config.visualWordsMatchCase, x, y, w, v -> config.visualWordsMatchCase = v);
		y = savedToggle("Whole words only", config.visualWordsWhole, x, y, w, v -> config.visualWordsWhole = v);
		y = divider(x, y, w);

		List<StrayConfig.VisualWord> rows = config.visualWords;
		if (editing >= rows.size()) {
			editing = -1;
		}
		y = section("Words", x, y);
		float after = 4f + GAP + FIELD * 2 + GAP + 2f + 12f + 6f + BUTTON;
		y = list("visual-words", rows.size(), 22f, 6, after, x, y, w, "No words yet: add one below", (i, rx, ry, rw, rh, hot) -> {
			StrayConfig.VisualWord row = rows.get(i);
			card(rx, ry, rw, rh, hot, i == editing);
			float right = rowDelete(rx + rw - 4f, ry, rh, () -> {
				VisualWords.remove(config, i);
				rowRemoved(i);
			}) - 6f;
			float col = Math.min(rw * 0.42f, textWidth(row.from) + 14f);
			text(fit(row.from, col - 8f), rx + 8f, ry, rh, MUTED);
			float tx = rx + 8f + col;
			if (row.to.isBlank()) {
				text("(hidden)", tx, ry, rh, FAINT);
			} else {
				// The text as it will look; cut to plain text when it is too long for the row.
				var look = styled(NickHider.parseLegacy(row.to));
				if (font.width(look) <= right - tx) {
					styledText(look, tx, ry, rh);
				} else {
					text(fit(look.getString(), right - tx), tx, ry, rh, TEXT);
				}
			}
			hit(rx, ry, right - rx, rh, () -> {
				editing = i;
				from.set(row.from);
				to.set(row.to);
				to.focus();
			});
		});
		y += 4f + GAP;

		float labelW = labelColumn("Text", "Show as");
		y = field(from, "Text", labelW, x, y, w) + GAP;
		y = field(to, "Show as", labelW, x, y, w);
		y = hint("Colors: &6, &l, ... Leave Show as empty to hide the text", x + labelW, y + 2f, w - labelW, false);
		y += 6f;
		return editorButtons(x, y, w);
	}

	@Override
	protected void submit() {
		// Enter after the first field goes on to the second; an empty second one is on purpose.
		if (from.focused() && to.get().isEmpty() && !from.get().isBlank()) {
			to.focus();
			return;
		}
		if (VisualWords.put(StrayConfig.get(), editing, from.get(), to.get())) {
			clearFields();
		}
	}

	@Override
	protected void clearFields() {
		editing = -1;
		from.set("");
		to.set("");
		from.focus();
	}
}
