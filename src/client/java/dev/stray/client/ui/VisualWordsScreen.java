package dev.stray.client.ui;

import dev.stray.client.config.StrayConfig;
import dev.stray.client.render.GuiDraw;
import dev.stray.client.visual.NickHider;
import dev.stray.client.visual.VisualWords;
import net.minecraft.client.gui.screens.Screen;

import java.util.List;

/** Edit the visual words. Esc returns to the parent menu. */
public class VisualWordsScreen extends SubScreen {
	private final Input from = input("visual-word-0", VisualWords.MAX_TEXT, "Necron");
	private final Input to = input("visual-word-1", VisualWords.MAX_TEXT, "&6&lBig Guy");
	/** The row being edited, or -1 for a new word. */
	private int editing = -1;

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
		y = toggleRow("Replace words", config.visualWordsEnabled, x, y, w, v -> {
			config.visualWordsEnabled = v;
			config.save();
		});
		y = toggleRow("Match case", config.visualWordsMatchCase, x, y, w, v -> {
			config.visualWordsMatchCase = v;
			config.save();
		});
		y = toggleRow("Whole words only", config.visualWordsWhole, x, y, w, v -> {
			config.visualWordsWhole = v;
			config.save();
		});
		y = divider(x, y, w);

		List<StrayConfig.VisualWord> rows = config.visualWords;
		if (editing >= rows.size()) {
			editing = -1;
		}
		y = section("Words", x, y);
		float after = 4f + GAP + FIELD * 2 + GAP + 2f + 12f + 6f + BUTTON;
		y = list("visual-words", rows.size(), 22f, x, y, w, listHeight(y, after, 22f, Math.min(rows.size(), 6), 2), "No words yet: add one below", (i, rx, ry, rw, rh, hot) -> {
			StrayConfig.VisualWord row = rows.get(i);
			card(rx, ry, rw, rh, hot, i == editing);
			float right = rowDelete(rx + rw - 4f, ry, rh, () -> remove(i)) - 6f;
			float col = Math.min(rw * 0.42f, textWidth(row.from) + 14f);
			text(fit(row.from, col - 8f), rx + 8f, ry, rh, MUTED);
			float tx = rx + 8f + col;
			if (row.to.isBlank()) {
				text("(hidden)", tx, ry, rh, FAINT);
			} else {
				// The text as it will look; cut to plain text when it is too long for the row.
				var look = styled(NickHider.parseLegacy(row.to));
				if (font.width(look) <= right - tx) {
					GuiDraw.text(graphics, font, look, tx, Math.round(GuiDraw.middle(ry, rh)), TEXT, false);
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
		return buttons(x, y, w,
			new Object[][] {{editing >= 0 ? "New" : "Clear", Style.SECONDARY, (Runnable) this::clearFields}},
			new Object[][] {{"Done", Style.SECONDARY, (Runnable) this::onClose}, {editing >= 0 ? "Save" : "Add", Style.PRIMARY, (Runnable) this::submit}});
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

	private void remove(int index) {
		VisualWords.remove(StrayConfig.get(), index);
		if (editing == index) {
			clearFields();
		} else if (editing > index) {
			editing--;
		}
	}

	private void clearFields() {
		editing = -1;
		from.set("");
		to.set("");
		from.focus();
	}
}
