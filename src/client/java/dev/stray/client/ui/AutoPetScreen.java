package dev.stray.client.ui;

import dev.stray.client.item.AutoPet;
import dev.stray.client.item.ChatTrigger;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

/** Auto pet setup: chat messages, and the pet each one swaps to. */
public class AutoPetScreen extends ChatTriggerScreen {
	private String hoveredPet = "";

	public AutoPetScreen(Screen parent) {
		super("pet", parent);
	}

	@Override
	protected void save() {
		AutoPet.save();
	}

	@Override
	protected List<ChatTrigger> setup() {
		return AutoPet.setup().triggers;
	}

	@Override
	protected ItemStack icon(String pick) {
		return AutoPet.icon(pick);
	}

	@Override
	protected float picker(float x, float y, float w, int rows) {
		hoveredPet = "";
		AutoPet.Setup setup = AutoPet.setup();
		y = section(selected == null ? "Pet for the new trigger" : "Pet · " + selected.name, x, y);
		if (setup.pets.isEmpty()) {
			y = hint("Open your pets menu once so your pets show here.", x, y + 2f, w, false);
			y = hint("With more than one page, open each page.", x, y, w, false) + 4f;
			button("Open pets menu", x, y, w, Style.PRIMARY, AutoPet::openPetsMenu);
			return y + BUTTON;
		}
		List<String> keys = new ArrayList<>(setup.pets.keySet());
		y = grid("pets", keys.size(), COLS, CELL, CELL, rows, x, y, w, (i, cx, cy, hot) -> {
			String key = keys.get(i);
			slot(AutoPet.icon(key), cx, cy, CELL, key.equals(pick), null, () -> pick(key));
			if (hot) {
				hoveredPet = key;
			}
		});
		AutoPet.Pet shown = setup.pets.get(hoveredPet.isEmpty() ? pick : hoveredPet);
		if (shown == null) {
			hint("Click the pet to swap to.", x, y, w, false);
		} else {
			smallFit(shown.name, w, x, y, AutoPet.color(shown));
		}
		y += 12f;
		int seen = AutoPet.pagesSeen();
		if (seen < setup.pages) {
			y = hint(seen + " of " + setup.pages + " pages saved: open the others too.", x, y, w, false);
		}
		y += 4f;
		button("Open pets menu", x, y, w, Style.SECONDARY, AutoPet::openPetsMenu);
		return y + BUTTON;
	}
}
