package dev.stray.client.ui;

import dev.stray.client.dungeon.DungeonParty.DungeonClass;
import dev.stray.client.item.ChatPresets;
import dev.stray.client.item.ChatTrigger;
import dev.stray.client.render.GuiDraw;
import dev.stray.client.util.TextFit;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;

import java.util.Collection;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/**
 * What the chat trigger screens (Auto hotbar, Auto pet, Auto loadout) share: the name and message
 * fields, and the list of boss lines that fills them in.
 */
abstract class TriggerScreen extends SubScreen {
	private static final int MAX_NAME = 32;
	private static final int MAX_MESSAGE = 256;
	private static final float CHIP = 18f;
	private static final float CHIP_GAP = 3f;

	private static final DungeonClass[] CLASSES = {DungeonClass.ARCHER, DungeonClass.BERSERK, DungeonClass.HEALER, DungeonClass.MAGE, DungeonClass.TANK};
	/** Height of {@link #classRow}. */
	protected static final float CLASS_ROW = 13f + CHIP;

	/** The floor last looked at, for the next time. */
	private static String floor = ChatPresets.FIRST;

	protected final Input name;
	protected final Input message;
	/** The classes picked for the trigger being edited; none for any class. */
	protected final Set<DungeonClass> classes = EnumSet.noneOf(DungeonClass.class);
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

	/** The classes were changed: keeps them on the trigger being edited, if there is one. */
	protected abstract void classesChanged();

	protected void setClasses(Collection<DungeonClass> next) {
		classes.clear();
		if (next != null) {
			classes.addAll(next);
		}
	}

	/** The classes to run on, any number of them. Returns the next y. */
	protected float classRow(float x, float y, float w) {
		y = section(classes.isEmpty() ? "Runs on any class" : "Only runs on " + ChatTrigger.classLabel(classes), x, y);
		float spare = w - CHIP_GAP * (CLASSES.length - 1);
		for (DungeonClass clazz : CLASSES) {
			spare -= textWidth(clazz.label);
		}
		float pad = Math.max(4f, spare / CLASSES.length);
		float cx = x;
		for (DungeonClass clazz : CLASSES) {
			float cw = textWidth(clazz.label) + pad;
			boolean on = classes.contains(clazz);
			boolean hot = hovered(cx, y, cw, CHIP);
			card(cx, y, cw, CHIP, hot, on);
			text(clazz.label, cx + pad * 0.5f, y, CHIP, on || hot ? TEXT : MUTED);
			hit(cx, y, cw, CHIP, () -> {
				if (!classes.remove(clazz)) {
					classes.add(clazz);
				}
				classesChanged();
			});
			cx += cw + CHIP_GAP;
		}
		return y + CHIP;
	}

	/** A trigger's second line in the list: its classes, then its message. */
	protected static String details(Collection<DungeonClass> only, String message) {
		String label = ChatTrigger.classLabel(only);
		return label.isEmpty() ? message : label + " · " + message;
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
