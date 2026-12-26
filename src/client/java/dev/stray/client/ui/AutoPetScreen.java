package dev.stray.client.ui;

import dev.stray.client.item.AutoPet;
import dev.stray.client.item.ChatTrigger;
import dev.stray.client.render.GuiDraw;
import dev.stray.client.util.TextFit;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Auto pet setup: chat messages, and the pet each one swaps to. */
public class AutoPetScreen extends ChatTriggerScreen {
	private String hoveredPet = "";

	public AutoPetScreen(Screen parent) {
		super("Auto pet", "auto-pet", parent);
	}

	@Override
	protected void save() {
		AutoPet.save();
	}

	@Override
	protected List<ChatTrigger> triggers() {
		return AutoPet.setup().triggers;
	}

	@Override
	protected ItemStack icon(String pick) {
		return AutoPet.icon(pick);
	}

	@Override
	protected String nothingPicked() {
		return "No pet picked";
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
		List<Map.Entry<String, AutoPet.Pet>> all = new ArrayList<>(setup.pets.entrySet());
		float step = CELL + CELL_GAP;
		int lines = (all.size() + COLS - 1) / COLS;
		float after = 8f + 12f + 12f + 4f + BUTTON;
		int fits = Math.max(2, (int) ((room(y, after) + CELL_GAP) / step));
		float h = Math.min(lines, Math.min(rows, fits)) * step - CELL_GAP;
		float top = y;
		scrollArea("pets", x, y, lines * step - CELL_GAP > h ? w + 6f : w, h + 1f, (ax, ay, aw) -> {
			for (int i = 0; i < all.size(); i++) {
				String key = all.get(i).getKey();
				float cx = ax + (i % COLS) * step;
				float cy = ay + (i / COLS) * step;
				if (cy + CELL < top || cy > top + h) {
					continue;
				}
				slot(AutoPet.icon(key), cx, cy, CELL, key.equals(pick), null, () -> pick(key));
				if (mouseY >= top && mouseY < top + h && hovered(cx, cy, CELL, CELL)) {
					hoveredPet = key;
				}
			}
			return ay + lines * step - CELL_GAP;
		});
		y += h + 8f;
		AutoPet.Pet shown = setup.pets.get(hoveredPet.isEmpty() ? pick : hoveredPet);
		if (shown == null) {
			hint("Click the pet to swap to.", x, y, w, false);
		} else {
			GuiDraw.small(graphics, font, TextFit.small(font, shown.name, (int) w), x, y, AutoPet.color(shown));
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
