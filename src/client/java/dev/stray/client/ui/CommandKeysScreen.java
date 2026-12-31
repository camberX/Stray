package dev.stray.client.ui;

import com.mojang.blaze3d.platform.InputConstants;
import dev.stray.client.combat.OdinClicks;
import dev.stray.client.config.StrayConfig;
import dev.stray.client.input.CommandKeys;
import dev.stray.client.input.MouseButtons;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;

import java.util.List;

/**
 * Command keys: a list of key → command binds. Click the key box and press a key (or mouse
 * button) to set it, type the command, then Add. Clicking a row loads it for editing.
 */
public class CommandKeysScreen extends SubScreen {
	private final Input command = input("command-key-command", CommandKeys.MAX_COMMAND, "warp garden");
	private String key = "";
	/** Waiting for the next key or mouse button to become the bind. */
	private boolean listening;
	/** The key that set a bind also arrives as a typed character right after; drop that one. */
	private boolean swallowChar;
	private String error = "";

	public CommandKeysScreen(Screen parent) {
		super("Command keys", parent, 320);
		CommandKeys.normalize(StrayConfig.get());
	}

	@Override
	protected void save() {
		StrayConfig.get().save();
		CommandKeys.syncEdge();
	}

	@Override
	protected float body(float x, float y, float w) {
		List<StrayConfig.CommandKey> rows = StrayConfig.get().commandKeys;
		y = section("Binds", x, y);
		y = list("keys", rows.size(), 22f, 6, TWO_FIELDS, x, y, w, "No command keys yet: set one below", (i, rx, ry, rw, rh, hot) -> {
			StrayConfig.CommandKey row = rows.get(i);
			card(rx, ry, rw, rh, hot, i == editing);
			float right = rowDelete(rx + rw - 4f, ry, rh, () -> {
				CommandKeys.remove(i);
				rowRemoved(i);
			}) - 6f;
			float tagW = tag(OdinClicks.keyLabel(OdinClicks.parseKey(row.key)), rx + 8f, ry, rh, TEXT);
			float tx = rx + 8f + Math.max(tagW, 34f) + 8f;
			text(fit("/" + row.command, right - tx), tx, ry, rh, MUTED);
			hit(rx, ry, right - rx, rh, () -> {
				editing = i;
				key = row.key;
				command.set(row.command);
				command.focus();
				listening = false;
				error = "";
			});
		});
		y += 4f + GAP;

		float labelW = labelColumn("Key", "Run /");
		String shown = !key.isEmpty() ? OdinClicks.keyLabel(OdinClicks.parseKey(key)) : "Click to set";
		if (listening) {
			shown = (System.currentTimeMillis() / 400L) % 2L == 0L ? "Press a key..." : "Press a key";
		}
		y = valueBox("Key", labelW, shown, listening || !key.isEmpty() ? TEXT : FAINT, listening, x, y, w, () -> {
			listening = true;
			error = "";
		}) + GAP;
		y = field(command, "Run /", labelW, x, y, w) + 4f;
		y = hint(error, x, y + 2f, w, true) + 8f;
		return editorButtons(x, y, w);
	}

	@Override
	protected void submit() {
		if (key.isEmpty()) {
			error = "Set a key first.";
			return;
		}
		if (CommandKeys.normalizeCommand(command.get()).isEmpty()) {
			error = "Type the command to run.";
			return;
		}
		if (editing < 0 && StrayConfig.get().commandKeys.size() >= CommandKeys.MAX) {
			error = "That's the maximum of " + CommandKeys.MAX + ".";
			return;
		}
		if (CommandKeys.upsert(key, command.get(), editing)) {
			clearFields();
		}
	}

	@Override
	protected void clearFields() {
		key = "";
		command.set("");
		editing = -1;
		listening = false;
		error = "";
		command.focus();
	}

	private void setKey(InputConstants.Key bound) {
		key = OdinClicks.keyName(bound);
		listening = false;
		error = "";
		command.focus();
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubled) {
		if (listening && !MouseButtons.left(event)) {
			setKey(InputConstants.Type.MOUSE.getOrCreate(event.button()));
			return true;
		}
		boolean used = super.mouseClicked(event, doubled);
		if (!used && listening && MouseButtons.left(event)) {
			// A left click elsewhere would bind the left mouse button: a trap. Cancel instead.
			listening = false;
		}
		return used;
	}

	@Override
	protected boolean keyFirst(KeyEvent event) {
		if (listening) {
			int k = event.key();
			if (event.isEscape() || k == InputConstants.KEY_BACKSPACE) {
				key = "";
				listening = false;
				return true;
			}
			setKey(InputConstants.Type.KEYBOARD.getOrCreate(k));
			swallowChar = true;
			return true;
		}
		swallowChar = false;
		return false;
	}

	@Override
	protected boolean typedFirst(Input input, String typed) {
		if (swallowChar) {
			swallowChar = false;
			return true;
		}
		if (listening) {
			return true;
		}
		error = "";
		return false;
	}
}
