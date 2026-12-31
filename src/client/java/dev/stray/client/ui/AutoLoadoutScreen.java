package dev.stray.client.ui;

import dev.stray.client.item.AutoLoadout;
import dev.stray.client.item.ChatTrigger;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.world.item.ItemStack;

import java.util.List;

/** Auto loadout setup: chat messages, and the loadout each one swaps to. */
public class AutoLoadoutScreen extends ChatTriggerScreen {
	/** Three rows of four per page, bigger than an item slot so the number fits next to the icon. */
	private static final int PER_ROW = 4;
	private static final float BOX_H = 24f;

	private int hovered;

	public AutoLoadoutScreen(Screen parent) {
		super("loadout", parent);
	}

	@Override
	protected void save() {
		AutoLoadout.save();
	}

	@Override
	protected List<ChatTrigger> setup() {
		return AutoLoadout.setup().triggers;
	}

	@Override
	protected ItemStack icon(String pick) {
		return AutoLoadout.icon(AutoLoadout.number(pick));
	}

	@Override
	protected float picker(float x, float y, float w, int rows) {
		AutoLoadout.Setup setup = AutoLoadout.setup();
		y = section(selected == null ? "Loadout for the new trigger" : "Loadout · " + selected.name, x, y);
		float boxW = (w - CELL_GAP * (PER_ROW - 1)) / PER_ROW;
		hovered = 0;
		y = grid("loadouts", setup.pages * AutoLoadout.PER_PAGE, PER_ROW, boxW, BOX_H, Math.min(rows, 6), x, y, w, (i, cx, cy, hot) -> {
			int number = i + 1;
			String value = Integer.toString(number);
			boolean picked = value.equals(pick);
			card(cx, cy, boxW, BOX_H, hot, picked);
			ItemStack icon = AutoLoadout.icon(number);
			float tx = cx + (boxW - textWidth(value)) * 0.5f;
			if (!icon.isEmpty()) {
				graphics.item(icon, Math.round(cx + 5f), Math.round(cy + (BOX_H - 16f) * 0.5f));
				tx = cx + boxW - 7f - textWidth(value);
			}
			text(value, tx, cy, BOX_H, picked || hot ? TEXT : MUTED);
			hit(cx, cy, boxW, BOX_H, () -> pick(value));
			if (hot) {
				hovered = number;
			}
		});
		int shown = hovered > 0 ? hovered : AutoLoadout.number(pick);
		if (shown > 0) {
			smallFit(AutoLoadout.label(shown), w, x, y, TEXT);
		} else {
			hint("Click the loadout to swap to.", x, y, w, false);
		}
		y += 12f;
		if (setup.loadouts.isEmpty()) {
			y = hint("Open the loadouts menu once to see their icons.", x, y, w, false);
		}
		y += 4f;
		button("Open loadouts menu", x, y, w, setup.loadouts.isEmpty() ? Style.PRIMARY : Style.SECONDARY, AutoLoadout::openLoadoutsMenu);
		return y + BUTTON;
	}
}
