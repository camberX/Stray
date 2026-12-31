package dev.stray.client.ui;

import dev.stray.client.chat.ChatFilter;
import dev.stray.client.config.StrayConfig;
import net.minecraft.client.gui.screens.Screen;

import java.util.ArrayList;
import java.util.List;

/** Edit the chat filter's regexes. Esc returns to the parent menu. */
public class ChatFilterScreen extends SubScreen {
	private static final int MAX = 200;
	private final Input regex = input("chat-filter-0", MAX, "\\[Auction\\] .*");
	private final Input test = input("chat-filter-1", 256, "A chat line to try");

	public ChatFilterScreen(Screen parent) {
		super("Chat filter", parent, 340);
		regex.clean = TextKeys::singleLine;
		test.clean = TextKeys::singleLine;
		StrayConfig config = StrayConfig.get();
		if (config.chatFilters == null) {
			config.chatFilters = new ArrayList<>();
		}
	}

	@Override
	protected void save() {
		StrayConfig.get().save();
	}

	@Override
	protected float body(float x, float y, float w) {
		StrayConfig config = StrayConfig.get();
		y = savedToggle("Filter chat", config.chatFilterEnabled, x, y, w, v -> config.chatFilterEnabled = v);
		y = savedToggle("Ignore color codes", config.chatFilterIgnoreColors, x, y, w, v -> config.chatFilterIgnoreColors = v);
		y = divider(x, y, w);

		List<String> rows = config.chatFilters;
		y = section("Filters", x, y);
		float after = 4f + GAP + FIELD + 12f + GAP + FIELD + 12f + 6f + BUTTON;
		int hitIndex = test.get().isEmpty() ? -1 : ChatFilter.match(test.get());
		y = list("chat-filters", rows.size(), 22f, 6, after, x, y, w, "No filters yet: add one below", (i, rx, ry, rw, rh, hot) -> {
			String row = rows.get(i);
			card(rx, ry, rw, rh, hot, i == editing);
			float right = rowDelete(rx + rw - 4f, ry, rh, () -> remove(i)) - 6f;
			boolean bad = ChatFilter.error(row) != null;
			if (bad) {
				right = tagLeft("Invalid", right, ry, rh, DANGER);
			} else if (i == hitIndex) {
				right = tagLeft("Match", right, ry, rh, SignatureLook.accent());
			}
			text(fit(row.isEmpty() ? "(empty)" : row, right - rx - 8f), rx + 8f, ry, rh, bad ? DANGER : TEXT);
			hit(rx, ry, right - rx, rh, () -> {
				editing = i;
				regex.set(row);
				regex.focus();
			});
		});
		y += 4f + GAP;

		float labelW = labelColumn("Regex", "Test");
		y = field(regex, "Regex", labelW, x, y, w);
		String error = regex.get().isEmpty() ? null : ChatFilter.error(regex.get());
		y = hint(error != null ? "Invalid regex: " + error : "Must match the whole message", x + labelW, y + 2f, w - labelW, error != null);
		y += GAP;
		y = field(test, "Test", labelW, x, y, w);
		String result = test.get().isEmpty() ? "Type a chat line to see if it would be hidden"
			: !config.chatFilterEnabled ? "Filter is off"
			: hitIndex >= 0 ? "Hidden by filter " + (hitIndex + 1) : "Not hidden";
		y = hint(result, x + labelW, y + 2f, w - labelW, false);
		y += 6f;
		return buttons(x, y, w, List.of(secondary("Clear", this::clearFields)),
			secondary("Done", this::onClose), primary(editing >= 0 ? "Save" : "Add", this::submit));
	}

	@Override
	protected void submit() {
		String value = regex.get();
		if (value.isEmpty() || ChatFilter.error(value) != null) {
			return;
		}
		StrayConfig config = StrayConfig.get();
		if (editing >= 0 && editing < config.chatFilters.size()) {
			config.chatFilters.set(editing, value);
		} else if (!config.chatFilters.contains(value)) {
			config.chatFilters.add(value);
		}
		config.save();
		clearFields();
	}

	/** A tag that ends at {@code right}; returns the x left of it. */
	private float tagLeft(String label, float right, float y, float h, int color) {
		float x = right - tagWidth(label);
		tag(label, x, y, h, color);
		return x - 6f;
	}

	private void remove(int index) {
		StrayConfig config = StrayConfig.get();
		if (index < config.chatFilters.size()) {
			config.chatFilters.remove(index);
			config.save();
		}
		rowRemoved(index);
	}

	@Override
	protected void clearFields() {
		editing = -1;
		regex.set("");
		regex.focus();
	}
}
