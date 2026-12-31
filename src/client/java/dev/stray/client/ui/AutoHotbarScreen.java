package dev.stray.client.ui;

import dev.stray.client.input.MouseButtons;
import dev.stray.client.item.AutoHotbar;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

/**
 * Auto hotbar setup, after NoammAddons' AutoHotbarScreen: triggers (a name and the exact chat
 * message) and, for the selected trigger, which item goes to which hotbar slot.
 */
public class AutoHotbarScreen extends TriggerScreen<String> {
	private ItemStack picked = ItemStack.EMPTY;
	private ItemStack hovered = ItemStack.EMPTY;

	public AutoHotbarScreen(Screen parent) {
		super("Auto hotbar", "auto-hotbar", "Mask swap", 0f, parent);
		List<String> names = triggers();
		if (!names.isEmpty()) {
			select(names.getFirst());
		}
	}

	/** Triggers are stored by name. */
	@Override
	protected boolean nameTaken(String name) {
		return !name.equals(selected) && AutoHotbar.setup().triggers.containsKey(name);
	}

	@Override
	protected void save() {
		AutoHotbar.save();
	}

	@Override
	protected float body(float x, float y, float w) {
		hovered = ItemStack.EMPTY;
		float bottom = super.body(x, y, w);
		if (!picked.isEmpty()) {
			graphics.item(picked, mouseX - 8, mouseY - 8);
		}
		return bottom;
	}

	@Override
	protected List<String> triggers() {
		return new ArrayList<>(AutoHotbar.setup().triggers.keySet());
	}

	@Override
	protected boolean enabled(String key) {
		return !AutoHotbar.setup().disabled.contains(key);
	}

	@Override
	protected void toggle(String key) {
		AutoHotbar.Setup setup = AutoHotbar.setup();
		if (!setup.disabled.remove(key)) {
			setup.disabled.add(key);
		}
	}

	@Override
	protected void drawTrigger(String key, int nameColor, float x, float y, float right) {
		// Name over the message, the pair centred in the row (capitals measured on the fonts).
		rowTitle(key, right - x - 8f, x + 8f, y, nameColor);
		AutoHotbar.Setup setup = AutoHotbar.setup();
		smallFit(details(setup.classes.get(key), setup.triggers.get(key)), right - x - 14f, x + 8f, y + 11f, ink(FAINT));
	}

	@Override
	protected float picker(float x, float y, float w, int rows) {
		AutoHotbar.Setup setup = AutoHotbar.setup();
		y = section(selected == null ? "Items" : "Items · " + selected, x, y);
		if (selected == null) {
			return hint(setup.triggers.isEmpty() ? "Add a trigger to start." : "Pick a trigger to map its items.", x, y + 2f, w, false);
		}
		if (minecraft.player == null) {
			return y;
		}
		Inventory inventory = minecraft.player.getInventory();
		List<AutoHotbar.Rule> rules = setup.rules.getOrDefault(selected, List.of());
		float step = CELL + CELL_GAP;
		// Main inventory (slots 9-35).
		for (int i = 0; i < 27; i++) {
			float cx = x + (i % 9) * step;
			float cy = y + (i / 9) * step;
			ItemStack stack = inventory.getItem(i + 9);
			AutoHotbar.Rule rule = ruleFor(rules, stack);
			cell(stack, cx, cy, rule == null ? null : Integer.toString(rule.hotbarSlot + 1), stack.isEmpty() ? null : () -> picked = stack.copy());
		}
		// The hotbar, a little apart.
		float hy = y + 3 * step + 6f;
		for (int i = 0; i < 9; i++) {
			int slot = i;
			boolean target = false;
			for (AutoHotbar.Rule rule : rules) {
				target |= rule.hotbarSlot == i;
			}
			cell(inventory.getItem(i), x + i * step, hy, target ? Integer.toString(i + 1) : null, () -> mapTo(slot));
		}
		ItemStack named = picked.isEmpty() ? hovered : picked;
		return hint(named.isEmpty() ? "" : named.getHoverName().getString(), x, hy + CELL + 8f, w, false);
	}

	private void cell(ItemStack stack, float x, float y, String mark, Runnable click) {
		slot(stack, x, y, CELL, mark != null, mark, click);
		if (!stack.isEmpty() && hovered(x, y, CELL, CELL)) {
			hovered = stack;
		}
	}

	private static AutoHotbar.Rule ruleFor(List<AutoHotbar.Rule> rules, ItemStack stack) {
		if (stack.isEmpty()) {
			return null;
		}
		String id = AutoHotbar.idOf(stack);
		for (AutoHotbar.Rule rule : rules) {
			if (rule.id.equals(id)) {
				return rule;
			}
		}
		return null;
	}

	private void mapTo(int slot) {
		if (selected == null) {
			return;
		}
		List<AutoHotbar.Rule> rules = AutoHotbar.setup().rules.computeIfAbsent(selected, key -> new ArrayList<>());
		if (picked.isEmpty()) {
			rules.removeIf(rule -> rule.hotbarSlot == slot);
		} else {
			String id = AutoHotbar.idOf(picked);
			rules.removeIf(rule -> rule.hotbarSlot == slot || rule.id.equals(id));
			rules.add(new AutoHotbar.Rule(id, slot));
			picked = ItemStack.EMPTY;
		}
		AutoHotbar.save();
	}

	// ---------------------------------------------------------------- triggers

	@Override
	protected void classesChanged() {
		if (selected != null) {
			putClasses(selected);
			AutoHotbar.save();
		}
	}

	private void putClasses(String key) {
		if (classes.isEmpty()) {
			AutoHotbar.setup().classes.remove(key);
		} else {
			AutoHotbar.setup().classes.put(key, new ArrayList<>(classes));
		}
	}

	@Override
	protected void select(String key) {
		AutoHotbar.Setup setup = AutoHotbar.setup();
		edit(key, key, setup.triggers.getOrDefault(key, ""), setup.classes.get(key));
		picked = ItemStack.EMPTY;
	}

	@Override
	protected void newTrigger() {
		super.newTrigger();
		picked = ItemStack.EMPTY;
	}

	@Override
	protected String store(String name, String message) {
		AutoHotbar.Setup setup = AutoHotbar.setup();
		if (selected != null && !selected.equals(name)) {
			if (setup.triggers.containsKey(name)) {
				return null;
			}
			List<AutoHotbar.Rule> rules = setup.rules.remove(selected);
			if (rules != null) {
				setup.rules.put(name, rules);
			}
			if (setup.disabled.remove(selected)) {
				setup.disabled.add(name);
			}
			setup.triggers.remove(selected);
			setup.classes.remove(selected);
		}
		setup.triggers.put(name, message);
		putClasses(name);
		return name;
	}

	@Override
	protected void remove(String key) {
		AutoHotbar.Setup setup = AutoHotbar.setup();
		setup.triggers.remove(key);
		setup.rules.remove(key);
		setup.disabled.remove(key);
		setup.classes.remove(key);
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubled) {
		boolean used = super.mouseClicked(event, doubled);
		if (!used || !MouseButtons.left(event)) {
			picked = ItemStack.EMPTY;
		}
		return used;
	}
}
