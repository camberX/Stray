package dev.stray.client.ui;

import dev.stray.client.item.ChatTrigger;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

/** Setup for swaps on a chat message (Auto pet, Auto loadout): what the trigger swaps to is on the right. */
abstract class ChatTriggerScreen extends TriggerScreen<ChatTrigger> {
	/** What's picked for the trigger being edited. */
	protected String pick = "";

	/** Shown on a trigger with nothing picked yet. */
	private final String nothingPicked;

	ChatTriggerScreen(String kind, Screen parent) {
		super("Auto " + kind, "auto-" + kind, "Maxor start", 6f, parent);
		nothingPicked = "No " + kind + " picked";
		if (!setup().isEmpty()) {
			select(setup().getFirst());
		}
	}

	/** The saved triggers. */
	protected abstract List<ChatTrigger> setup();

	protected abstract ItemStack icon(String pick);

	@Override
	protected List<ChatTrigger> triggers() {
		return new ArrayList<>(setup());
	}

	@Override
	protected boolean enabled(ChatTrigger trigger) {
		return trigger.enabled;
	}

	@Override
	protected void toggle(ChatTrigger trigger) {
		trigger.enabled = !trigger.enabled;
	}

	@Override
	protected void remove(ChatTrigger trigger) {
		setup().remove(trigger);
	}

	@Override
	protected void drawTrigger(ChatTrigger trigger, int nameColor, float x, float y, float right) {
		ItemStack icon = icon(trigger.pick);
		if (!icon.isEmpty()) {
			graphics.item(icon, Math.round(x + 6f), Math.round(y + 5f));
		}
		float tx = x + 28f;
		boolean none = trigger.pick.isEmpty();
		rowTitle(trigger.name, right - tx, tx, y, nameColor);
		smallFit(none ? nothingPicked : details(trigger.classes, trigger.message), right - tx, tx, y + 11f, none ? DANGER : FAINT);
	}

	/** Draws one cell of {@link #grid}. */
	@FunctionalInterface
	protected interface CellDrawer {
		void draw(int index, float x, float y, boolean hot);
	}

	/** A scrolling grid at most {@code rows} high, with room for what goes under it; returns the next y. */
	protected float grid(String id, int count, int perRow, float cellW, float cellH, int rows, float x, float y, float w, CellDrawer cell) {
		float step = cellH + CELL_GAP;
		int lines = (count + perRow - 1) / perRow;
		int fits = Math.max(2, (int) ((room(y, 8f + 12f + 12f + 4f + BUTTON) + CELL_GAP) / step));
		float h = Math.min(lines, Math.min(rows, fits)) * step - CELL_GAP;
		scrollArea(id, x, y, lines * step - CELL_GAP > h ? w + 6f : w, h, (ax, ay, aw) -> {
			for (int i = 0; i < count; i++) {
				float cx = ax + (i % perRow) * (cellW + CELL_GAP);
				float cy = ay + (i / perRow) * step;
				if (cy + cellH >= y && cy <= y + h) {
					cell.draw(i, cx, cy, mouseY >= y && mouseY < y + h && hovered(cx, cy, cellW, cellH));
				}
			}
			return ay + lines * step - CELL_GAP;
		});
		return y + h + 8f;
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

	@Override
	protected void select(ChatTrigger trigger) {
		edit(trigger, trigger.name, trigger.message, trigger.classes);
		pick = trigger.pick;
	}

	@Override
	protected void newTrigger() {
		super.newTrigger();
		pick = "";
	}

	@Override
	protected ChatTrigger store(String name, String message) {
		ChatTrigger trigger = selected;
		if (trigger == null) {
			trigger = new ChatTrigger();
			setup().add(trigger);
		}
		trigger.name = name;
		trigger.message = message;
		trigger.pick = pick;
		trigger.classes = new ArrayList<>(classes);
		return trigger;
	}
}
