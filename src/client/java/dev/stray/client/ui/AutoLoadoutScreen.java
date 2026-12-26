package dev.stray.client.ui;

import dev.stray.client.item.AutoLoadout;
import dev.stray.client.item.ChatTrigger;
import dev.stray.client.render.GuiDraw;
import dev.stray.client.util.TextFit;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.world.item.ItemStack;

import java.util.List;

/** Auto loadout setup: chat messages, and the loadout each one swaps to. */
public class AutoLoadoutScreen extends ChatTriggerScreen {
	/** Three rows of four per page, bigger than an item slot so the number fits next to the icon. */
	private static final int PER_ROW = 4;
	private static final float BOX_H = 24f;

	public AutoLoadoutScreen(Screen parent) {
		super("Auto loadout", "auto-loadout", parent);
	}

	@Override
	protected void save() {
		AutoLoadout.save();
	}

	@Override
	protected List<ChatTrigger> triggers() {
		return AutoLoadout.setup().triggers;
	}

	@Override
	protected ItemStack icon(String pick) {
		return AutoLoadout.icon(AutoLoadout.number(pick));
	}

	@Override
	protected String nothingPicked() {
		return "No loadout picked";
	}

	@Override
	protected float picker(float x, float y, float w, int rows) {
		AutoLoadout.Setup setup = AutoLoadout.setup();
		y = section(selected == null ? "Loadout for the new trigger" : "Loadout · " + selected.name, x, y);
		int count = setup.pages * AutoLoadout.PER_PAGE;
		int lines = count / PER_ROW;
		float step = BOX_H + CELL_GAP;
		float after = 8f + 12f + 12f + 4f + BUTTON;
		int fits = Math.max(2, (int) ((room(y, after) + CELL_GAP) / step));
		float h = Math.min(lines, Math.min(Math.min(rows, 6), fits)) * step - CELL_GAP;
		float top = y;
		float boxW = (w - CELL_GAP * (PER_ROW - 1)) / PER_ROW;
		int[] hot = {0};
		scrollArea("loadouts", x, y, lines * step - CELL_GAP > h ? w + 6f : w, h + 1f, (ax, ay, aw) -> {
			for (int i = 0; i < count; i++) {
				int number = i + 1;
				float cx = ax + (i % PER_ROW) * (boxW + CELL_GAP);
				float cy = ay + (i / PER_ROW) * step;
				if (cy + BOX_H < top || cy > top + h) {
					continue;
				}
				String value = Integer.toString(number);
				boolean over = mouseY >= top && mouseY < top + h && hovered(cx, cy, boxW, BOX_H);
				boolean picked = value.equals(pick);
				card(cx, cy, boxW, BOX_H, over, picked);
				ItemStack icon = AutoLoadout.icon(number);
				if (icon.isEmpty()) {
					text(value, cx + (boxW - textWidth(value)) * 0.5f, cy, BOX_H, picked || over ? TEXT : MUTED);
				} else {
					graphics.item(icon, Math.round(cx + 5f), Math.round(cy + (BOX_H - 16f) * 0.5f));
					text(value, cx + boxW - 7f - textWidth(value), cy, BOX_H, picked || over ? TEXT : MUTED);
				}
				hit(cx, cy, boxW, BOX_H, () -> pick(value));
				if (over) {
					hot[0] = number;
				}
			}
			return ay + lines * step - CELL_GAP;
		});
		y += h + 8f;
		int shown = hot[0] > 0 ? hot[0] : AutoLoadout.number(pick);
		if (shown > 0) {
			GuiDraw.small(graphics, font, TextFit.small(font, AutoLoadout.label(shown), (int) w), x, y, TEXT);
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
