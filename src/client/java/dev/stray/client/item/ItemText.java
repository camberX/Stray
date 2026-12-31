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
		Component name = nameRaw == null || nameRaw.isBlank() ? null : styled(nameRaw);
		List<Component> lines = new ArrayList<>();
		if (loreLines != null) {
			int max = Math.min(loreLines.size(), ItemLore.MAX_LINES);
			for (int i = 0; i < max; i++) {
				String line = loreLines.get(i);
				lines.add(line == null || line.isEmpty() ? Component.empty() : styled(line));
			}
		}
		return new ItemText(name, null, hypixelLore(lines));
	}

	private static Component styled(String raw) {
		return untilt(NickHider.parseLegacy(raw.replace('§', '&')));
	}

	/** Vanilla ItemLore italicizes tooltip lines. Hypixel lore is upright. */
	private static ItemLore hypixelLore(List<Component> lines) {
		if (lines.isEmpty()) {
			return ItemLore.EMPTY;
		}
		List<Component> upright = lines.stream().map(ItemText::untilt).toList();
		return new ItemLore(upright, upright);
	}

	private static Component untilt(Component component) {
		MutableComponent out = component.plainCopy().setStyle(component.getStyle().withItalic(false));
		for (Component sibling : component.getSiblings()) {
			out.append(untilt(sibling));
		}
		return out;
	}

	public boolean present() {
		return name != null || itemName != null || !lore.lines().isEmpty();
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
		stack.set(DataComponents.LORE, hypixelLore(lore.lines()));
	}
}
