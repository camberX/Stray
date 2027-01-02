package dev.stray.client.item;

import dev.stray.client.visual.NickHider;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;

import java.util.ArrayList;
import java.util.List;

public final class ItemText {
	private final Component name;
	private final Component itemName;
	private final ItemLore lore;

	private ItemText(Component name, Component itemName, ItemLore lore) {
		this.name = name;
		this.itemName = itemName;
		this.lore = lore == null ? ItemLore.EMPTY : lore;
	}

	public static ItemText empty() {
		return new ItemText(null, null, ItemLore.EMPTY);
	}

	public static ItemText capture(ItemStack stack) {
		if (stack == null || stack.isEmpty()) {
			return empty();
		}
		boolean prior = ItemAppearance.suppress();
		try {
			Component name = stack.get(DataComponents.CUSTOM_NAME);
			if (name == null) {
				name = stack.getHoverName();
			}
			Component itemName = stack.get(DataComponents.ITEM_NAME);
			ItemLore lore = stack.get(DataComponents.LORE);
			return new ItemText(name, itemName, lore);
		} finally {
			ItemAppearance.resume(prior);
		}
	}

	public static ItemText fromLegacy(String nameRaw, List<String> loreLines) {
		Component name = nameRaw == null || nameRaw.isBlank() ? null : styled(nameRaw, true);
		List<Component> lines = new ArrayList<>();
		if (loreLines != null) {
			int max = Math.min(loreLines.size(), ItemLore.MAX_LINES);
			for (int i = 0; i < max; i++) {
				String line = loreLines.get(i);
				lines.add(line == null || line.isEmpty() ? Component.empty() : styled(line, false));
			}
		}
		ItemLore lore = lines.isEmpty() ? ItemLore.EMPTY : hypixelLore(lines);
		if (name == null && lore.lines().isEmpty()) {
			return empty();
		}
		return new ItemText(name, null, lore);
	}

	public static Component styled(String raw, boolean itemName) {
		if (raw == null || raw.isEmpty()) {
			return Component.empty();
		}
		return untilt(NickHider.parseLegacy(raw.replace('§', '&')));
	}

	/** Vanilla ItemLore italicizes tooltip lines. Hypixel lore is upright. */
	private static ItemLore hypixelLore(List<Component> lines) {
		List<Component> upright = new ArrayList<>(lines.size());
		for (Component line : lines) {
			upright.add(untilt(line));
		}
		List<Component> frozen = List.copyOf(upright);
		return new ItemLore(frozen, frozen);
	}

	private static Component untilt(Component component) {
		if (component == null) {
			return Component.empty();
		}
		MutableComponent out = component.plainCopy().setStyle(component.getStyle().withItalic(false));
		for (Component sibling : component.getSiblings()) {
			out.append(untilt(sibling));
		}
		return out;
	}

	public boolean present() {
		return name != null || itemName != null || (lore != null && !lore.lines().isEmpty());
	}

	public ItemLore lore() {
		return lore;
	}

	public void apply(ItemStack stack) {
		if (stack == null || stack.isEmpty()) {
			return;
		}
		if (name != null) {
			stack.set(DataComponents.CUSTOM_NAME, name);
		} else {
			stack.remove(DataComponents.CUSTOM_NAME);
		}
		if (itemName != null) {
			stack.set(DataComponents.ITEM_NAME, itemName);
		}
		stack.set(DataComponents.LORE, lore == null || lore.lines().isEmpty() ? ItemLore.EMPTY : untiltLore(lore));
	}

	private static ItemLore untiltLore(ItemLore lore) {
		if (lore == null || lore.lines().isEmpty()) {
			return lore == null ? ItemLore.EMPTY : lore;
		}
		return hypixelLore(lore.lines());
	}

}
