package dev.stray.client.ui;

import dev.stray.client.dungeon.DungeonParty.DungeonClass;
import dev.stray.client.item.ChatPresets;
import dev.stray.client.item.ChatTrigger;
import dev.stray.client.render.GuiDraw;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;

import java.util.Collection;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;

/**
 * What the chat trigger screens (Auto hotbar, Auto pet, Auto loadout) share: triggers (a name and
 * the exact chat message) with their fields on the left, what the selected one does on the right,
 * and the list of boss lines that fills the fields in.
 */
abstract class TriggerScreen<T> extends SubScreen {
	private static final int MAX_NAME = 32;
	private static final int MAX_MESSAGE = 256;
	protected static final int COLS = 9;
	protected static final float CELL = 20f;
	protected static final float CELL_GAP = 2f;
	/** The right side: a row of slots. */
	private static final float GRID_W = CELL * COLS + CELL_GAP * (COLS - 1);
	private static final float COLUMN_GAP = 18f;
	/** Side by side when the screen is wide enough. */
	private static final float WIDE = 500f;

	private static final List<DungeonClass> CLASSES = List.of(DungeonClass.ARCHER, DungeonClass.BERSERK, DungeonClass.HEALER, DungeonClass.MAGE, DungeonClass.TANK);
	/** Height of {@link #classRow}. */
	private static final float CLASS_ROW = 13f + CHIP;

	/** The floor last looked at, for the next time. */
	private static String floor = ChatPresets.FIRST;

	protected final Input name;
	protected final Input message;
	/** The classes picked for the trigger being edited; none for any class. */
	protected final Set<DungeonClass> classes = EnumSet.noneOf(DungeonClass.class);
	/** The boss lines are open, in place of the triggers. */
	private boolean presets;
	/** The trigger the fields and the right side edit; null for a new one. */
	protected T selected;
	/** Space kept free between the two sides for a scrollbar. */
	private final float scrollRoom;

	TriggerScreen(String title, String key, String exampleName, float scrollRoom, Screen parent) {
		super(title, parent, 500);
		this.scrollRoom = scrollRoom;
		name = input(key + "-0", MAX_NAME, exampleName);
		message = input(key + "-1", MAX_MESSAGE, "[BOSS] Maxor: WELL! WELL! WELL! LOOK WHO'S HERE!");
	}

	/** True when a trigger other than the one being edited must keep this name for itself. */
	protected boolean nameTaken(String name) {
		return false;
	}

	/** The classes were changed: keeps them on the trigger being edited, if there is one. */
	protected abstract void classesChanged();

	private void setClasses(Collection<DungeonClass> next) {
		classes.clear();
		if (next != null) {
			classes.addAll(next);
		}
	}

	/** The classes to run on, any number of them. Returns the next y. */
	private float classRow(float x, float y, float w) {
		y = section(classes.isEmpty() ? "Runs on any class" : "Only runs on " + ChatTrigger.classLabel(classes), x, y);
		return chips(CLASSES, clazz -> clazz.label, classes::contains, x, y, w, clazz -> {
			if (!classes.remove(clazz)) {
				classes.add(clazz);
			}
			classesChanged();
		});
	}

	/** One row of chips, their width shared out so it ends with the list. Returns the next y. */
	private <C> float chips(List<C> all, Function<C, String> label, Predicate<C> picked, float x, float y, float w, Consumer<C> click) {
		float spare = w - CHIP_GAP * (all.size() - 1);
		for (C chip : all) {
			spare -= textWidth(label.apply(chip));
		}
		float pad = Math.max(4f, spare / all.size());
		float cx = x;
		for (C chip : all) {
			float cw = textWidth(label.apply(chip)) + pad;
			boolean on = picked.test(chip);
			boolean hot = hovered(cx, y, cw, CHIP);
			card(cx, y, cw, CHIP, hot, on);
			text(label.apply(chip), cx + pad * 0.5f, y, CHIP, on || hot ? TEXT : MUTED);
			hit(cx, y, cw, CHIP, () -> click.accept(chip));
			cx += cw + CHIP_GAP;
		}
		return y + CHIP;
	}

	/** A trigger's second line in the list: its classes, then its message. */
	protected static String details(Collection<DungeonClass> only, String message) {
		String label = ChatTrigger.classLabel(only);
		return label.isEmpty() ? message : label + " · " + message;
	}

	protected abstract List<T> triggers();

	protected abstract boolean enabled(T trigger);

	protected abstract void toggle(T trigger);

	protected abstract void remove(T trigger);

	/** Draws a trigger's two lines up to {@code right}. */
	protected abstract void drawTrigger(T trigger, int nameColor, float x, float y, float right);

	/** Puts what the fields say into the selected trigger or a new one and returns it; null when it can't be. */
	protected abstract T store(String name, String message);

	/** Selects a trigger; calls {@link #edit}. */
	protected abstract void select(T trigger);

	/** The right side, at most {@code rows} rows of slots; returns the next y. */
	protected abstract float picker(float x, float y, float w, int rows);

	@Override
	protected float body(float x, float y, float w) {
		if (w >= WIDE - PAD * 2) {
			float leftW = w - GRID_W - COLUMN_GAP - scrollRoom;
			float left = left(x, y, leftW);
			GuiDraw.fill(graphics, x + leftW + COLUMN_GAP * 0.5f, y, GuiDraw.pixel(), Math.max(left, y + 160f) - y, SignatureLook.LINE);
			return Math.max(left, picker(x + leftW + COLUMN_GAP, y, GRID_W, 7));
		}
		float top = left(x, y, w);
		return picker(x + (w - GRID_W) * 0.5f, divider(x, top + 2f, w), GRID_W, 3);
	}

	private float left(float x, float y, float w) {
		if (presets) {
			return presets(x, y, w);
		}
		List<T> rows = triggers();
		y = section("Triggers", x, y);
		y = list("triggers", rows.size(), 26f, 5, TWO_FIELDS + CLASS_ROW + GAP, x, y, w, "No triggers yet: add one below", (i, rx, ry, rw, rh, hot) -> {
			T trigger = rows.get(i);
			boolean on = enabled(trigger);
			card(rx, ry, rw, rh, hot, trigger.equals(selected));
			float right = rowDelete(rx + rw - 4f, ry, rh, () -> delete(trigger)) - 6f;
			right = rowToggle(right, ry, rh, on, () -> {
				toggle(trigger);
				save();
			}) - 8f;
			drawTrigger(trigger, on ? TEXT : MUTED, rx, ry, right);
			hit(rx, ry, right - rx, rh, () -> select(trigger));
		});
		y += 4f + GAP;
		float labelW = labelColumn("Name", "Message");
		y = field(name, "Name", labelW, x, y, w) + GAP;
		y = field(message, "Message", labelW, x, y, w) + GAP + 2f;
		y = classRow(x, y, w) + 12f;
		return buttons(x, y, w, List.of(secondary("New", this::newTrigger), secondary("Presets", this::openPresets)),
			secondary("Done", this::onClose), primary(selected == null ? "Add" : "Save", this::submit));
	}

	protected void edit(T trigger, String triggerName, String triggerMessage, Collection<DungeonClass> triggerClasses) {
		selected = trigger;
		name.set(triggerName);
		message.set(triggerMessage);
		message.focus();
		setClasses(triggerClasses);
	}

	protected void newTrigger() {
		selected = null;
		name.set("");
		message.set("");
		name.focus();
		setClasses(null);
	}

	@Override
	protected void submit() {
		String newName = name.get().trim();
		String newMessage = message.get().trim();
		if (newName.isEmpty() || newMessage.isEmpty()) {
			return;
		}
		T trigger = store(newName, newMessage);
		if (trigger != null) {
			save();
			select(trigger);
		}
	}

	private void delete(T trigger) {
		remove(trigger);
		save();
		if (trigger.equals(selected)) {
			newTrigger();
		}
	}

	private void openPresets() {
		presets = true;
		reveal("presets", 0);
	}

	/** The boss lines, one floor at a time; a click fills in the message. Returns the next y. */
	private float presets(float x, float y, float w) {
		y = section("Boss lines", x, y);
		y = chips(ChatPresets.GROUPS, ChatPresets.Group::name, group -> group.name().equals(floor), x, y, w, group -> {
			floor = group.name();
			reveal("presets", 0);
		}) + 8f;
		List<ChatPresets.Preset> rows = rows();
		String current = message.get().trim();
		y = list("presets", rows.size(), 26f, x, y, w, listHeight(y, 10f + BUTTON, 26f, 5, 2), "", (i, rx, ry, rw, rh, hot) -> {
			ChatPresets.Preset preset = rows.get(i);
			card(rx, ry, rw, rh, hot, preset.message().equals(current));
			float room = rw - 16f;
			rowTitle(preset.name(), room, rx + 8f, ry, TEXT);
			smallFit(preset.message(), room - 6f, rx + 8f, ry + 11f, ink(FAINT));
			hit(rx, ry, rw, rh, () -> use(preset));
		});
		return buttons(x, y + 10f, w, List.of(secondary("Back", () -> presets = false)));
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
		// The fields are out of sight: keys must not change them.
		boolean used = presets;
		if (event.isEscape()) {
			presets = false;
		}
		return used;
	}

	@Override
	protected boolean typedFirst(Input input, String typed) {
		return presets;
	}
}
