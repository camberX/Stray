package dev.stray.client.ui;

import dev.stray.client.item.ChatPresets;
import dev.stray.client.render.GuiDraw;
import dev.stray.client.util.TextFit;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;

import java.util.List;

/**
 * What the chat trigger screens (Auto hotbar, Auto pet, Auto loadout) share: the name and message
 * fields, and the list of boss lines that fills them in.
 */
abstract class TriggerScreen extends SubScreen {
	private static final int MAX_NAME = 32;
	private static final int MAX_MESSAGE = 256;
	private static final float CHIP = 18f;
	private static final float CHIP_GAP = 3f;

	/** The floor last looked at, for the next time. */
	private static String floor = ChatPresets.FIRST;

	protected final Input name;
	protected final Input message;
	/** The boss lines are open, in place of the triggers. */
	private boolean presets;

	TriggerScreen(String title, String key, String exampleName, Screen parent) {
		super(title, parent, 500);
		name = input(key + "-0", MAX_NAME, exampleName);
		message = input(key + "-1", MAX_MESSAGE, "[BOSS] Maxor: WELL! WELL! WELL! LOOK WHO'S HERE!");
	}

	/** True when a trigger other than the one being edited must keep this name for itself. */
	protected boolean nameTaken(String name) {
		return false;
	}

	protected boolean presetsOpen() {
		return presets;
	}

	protected void openPresets() {
		presets = true;
		reveal("presets", 0);
	}

	/** The boss lines, one floor at a time; a click fills in the message. Returns the next y. */
	protected float presets(float x, float y, float w) {
		y = section("Boss lines", x, y);
		// One row of floors, their width shared out so it ends with the list.
		float spare = w - CHIP_GAP * (ChatPresets.GROUPS.size() - 1);
		for (ChatPresets.Group group : ChatPresets.GROUPS) {
			spare -= textWidth(group.name());
		}
		float pad = Math.max(4f, spare / ChatPresets.GROUPS.size());
		float cx = x;
		for (ChatPresets.Group group : ChatPresets.GROUPS) {
			float tw = textWidth(group.name());
			float cw = tw + pad;
			boolean on = group.name().equals(floor);
			boolean hot = hovered(cx, y, cw, CHIP);
			card(cx, y, cw, CHIP, hot, on);
			text(group.name(), cx + pad * 0.5f, y, CHIP, on || hot ? TEXT : MUTED);
			hit(cx, y, cw, CHIP, () -> {
				floor = group.name();
				reveal("presets", 0);
			});
			cx += cw + CHIP_GAP;
		}
		y += CHIP + 8f;
		List<ChatPresets.Preset> rows = rows();
		String current = message.get().trim();
		y = list("presets", rows.size(), 26f, x, y, w, listHeight(y, 10f + BUTTON, 26f, 5, 2), "", (i, rx, ry, rw, rh, hot) -> {
			ChatPresets.Preset preset = rows.get(i);
			card(rx, ry, rw, rh, hot, preset.message().equals(current));
			float room = rw - 16f;
			GuiDraw.text(graphics, font, MenuFont.shadow(fit(preset.name(), room)), rx + 8f, ry + 5f, TEXT, false);
			GuiDraw.small(graphics, font, TextFit.small(font, preset.message(), (int) room - 6), rx + 8f, ry + 11f, ink(FAINT));
			hit(rx, ry, rw, rh, () -> use(preset));
		});
		return buttons(x, y + 10f, w, new Object[][] {{"Back", Style.SECONDARY, (Runnable) () -> presets = false}}, new Object[0][]);
	}

	private static List<ChatPresets.Preset> rows() {
		for (ChatPresets.Group group : ChatPresets.GROUPS) {
			if (group.name().equals(floor)) {
				return group.presets();
			}
		}
		return List.of();
	}

	/** Fills in the line, and a name unless you wrote your own. Nothing is saved yet. */
	private void use(ChatPresets.Preset preset) {
		String now = name.get().trim();
		if (now.isEmpty() || ChatPresets.isPresetName(now)) {
			String next = preset.name();
			for (int i = 2; nameTaken(next); i++) {
				next = preset.name() + " " + i;
			}
			name.set(next);
		}
		message.set(preset.message());
		message.focus();
		presets = false;
	}

	@Override
	protected boolean keyFirst(KeyEvent event) {
		if (!presets) {
			return false;
		}
		if (event.isEscape()) {
			presets = false;
		}
		// The fields are out of sight: keys must not change them.
		return true;
	}

	@Override
	protected boolean typedFirst(Input input, String typed) {
		return presets;
	}
}
