package dev.stray.client.ui;

import dev.stray.client.item.ChatTrigger;
import dev.stray.client.render.GuiDraw;
import dev.stray.client.util.TextFit;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

/**
 * Setup for swaps on a chat message (Auto pet, Auto loadout), laid out like Auto hotbar's:
 * triggers (a name and the exact chat message) on the left and what the selected one swaps to
 * on the right.
 */
abstract class ChatTriggerScreen extends TriggerScreen {
	protected static final int COLS = 9;
	protected static final float CELL = 20f;
	protected static final float CELL_GAP = 2f;
	/** Side by side when the screen is wide enough. */
	private static final float WIDE = 500f;

	/** The trigger being edited; null for a new one. */
	protected ChatTrigger selected;
	/** What's picked for the trigger being edited. */
	protected String pick = "";

	ChatTriggerScreen(String title, String key, Screen parent) {
		super(title, key, "Maxor start", parent);
		if (!triggers().isEmpty()) {
			select(triggers().getFirst());
		}
	}

	protected abstract List<ChatTrigger> triggers();

	protected abstract ItemStack icon(String pick);

	/** Shown on a trigger with nothing picked yet. */
	protected abstract String nothingPicked();

	/** The right side, at most {@code rows} rows of slots; returns the next y. */
	protected abstract float picker(float x, float y, float w, int rows);

	@Override
	protected float body(float x, float y, float w) {
		float gridW = CELL * COLS + CELL_GAP * (COLS - 1);
		if (w >= WIDE - PAD * 2) {
			float gap = 18f;
			float leftW = w - gridW - gap - 6f;
			float left = left(x, y, leftW);
			GuiDraw.fill(graphics, x + leftW + gap * 0.5f, y, GuiDraw.pixel(), Math.max(left, y + 160f) - y, SignatureLook.LINE);
			return Math.max(left, picker(x + leftW + gap, y, gridW, 7));
		}
		float top = left(x, y, w);
		return picker(x + (w - gridW) * 0.5f, divider(x, top + 2f, w), gridW, 3);
	}

	private float left(float x, float y, float w) {
		if (presetsOpen()) {
			return presets(x, y, w);
		}
		List<ChatTrigger> rows = new ArrayList<>(triggers());
		y = section("Triggers", x, y);
		float after = 4f + GAP + FIELD * 2 + GAP + 4f + 14f + 6f + CLASS_ROW + GAP + BUTTON;
		y = list("triggers", rows.size(), 26f, x, y, w, listHeight(y, after, 26f, Math.min(rows.size(), 5), 2), "No triggers yet: add one below", (i, rx, ry, rw, rh, hot) -> {
			ChatTrigger trigger = rows.get(i);
			card(rx, ry, rw, rh, hot, trigger == selected);
			float right = rowDelete(rx + rw - 4f, ry, rh, () -> delete(trigger)) - 6f;
			right = rowToggle(right, ry, rh, trigger.enabled, () -> {
				trigger.enabled = !trigger.enabled;
				save();
			}) - 8f;
			ItemStack icon = icon(trigger.pick);
			if (!icon.isEmpty()) {
				graphics.item(icon, Math.round(rx + 6f), Math.round(ry + 5f));
			}
			float tx = rx + 28f;
			boolean none = trigger.pick.isEmpty();
			GuiDraw.text(graphics, font, MenuFont.shadow(fit(trigger.name, right - tx)), tx, ry + 5f, trigger.enabled ? TEXT : MUTED, false);
			GuiDraw.small(graphics, font, TextFit.small(font, none ? nothingPicked() : details(trigger.classes, trigger.message), (int) (right - tx)), tx, ry + 11f, none ? DANGER : FAINT);
			hit(rx, ry, right - rx, rh, () -> select(trigger));
		});
		y += 4f + GAP;
		float labelW = labelColumn("Name", "Message");
		y = field(name, "Name", labelW, x, y, w) + GAP;
		y = field(message, "Message", labelW, x, y, w) + GAP + 2f;
		y = classRow(x, y, w) + 12f;
		return buttons(x, y, w,
			new Object[][] {{"New", Style.SECONDARY, (Runnable) this::newTrigger}, {"Presets", Style.SECONDARY, (Runnable) this::openPresets}},
			new Object[][] {{"Done", Style.SECONDARY, (Runnable) this::onClose}, {selected == null ? "Add" : "Save", Style.PRIMARY, (Runnable) this::submit}});
	}

	protected void pick(String value) {
		pick = value;
		if (selected != null) {
			selected.pick = value;
			save();
		}
	}

	@Override
	protected void classesChanged() {
		if (selected != null) {
			selected.classes = new ArrayList<>(classes);
			save();
		}
	}

	private void select(ChatTrigger trigger) {
		selected = trigger;
		name.set(trigger.name);
		message.set(trigger.message);
		message.focus();
		pick = trigger.pick;
		setClasses(trigger.classes);
	}

	private void newTrigger() {
		selected = null;
		name.set("");
		message.set("");
		name.focus();
		pick = "";
		setClasses(null);
	}

	@Override
	protected void submit() {
		String newName = name.get().trim();
		String newMessage = message.get().trim();
		if (newName.isEmpty() || newMessage.isEmpty()) {
			return;
		}
		ChatTrigger trigger = selected;
		if (trigger == null) {
			trigger = new ChatTrigger();
			triggers().add(trigger);
		}
		trigger.name = newName;
		trigger.message = newMessage;
		trigger.pick = pick;
		trigger.classes = new ArrayList<>(classes);
		save();
		select(trigger);
	}

	private void delete(ChatTrigger trigger) {
		triggers().remove(trigger);
		save();
		if (trigger == selected) {
			newTrigger();
		}
	}
}
