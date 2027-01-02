package dev.stray.client.ui;

import dev.stray.client.config.StrayConfig;
import dev.stray.client.dungeon.PositionAlerts;
import dev.stray.client.dungeon.PositionPlacer;
import net.minecraft.client.gui.screens.Screen;

/** One position: its name, what happens there, its floor and its corners. */
public class PositionEditScreen extends SubScreen {
	private final PositionAlerts.Area area;
	private final Input name = input("position-name", 40, "Early enter 2");
	private final Input message = input("position-message", 200, "nothing is sent");
	private final Input from = input("position-from", 40, "x y z");
	private final Input to = input("position-to", 40, "x y z");
	private String problem = "";

	public PositionEditScreen(PositionAlerts.Area area, Screen parent) {
		super("Position", parent, 380);
		this.area = area;
		name.set(area.name);
		message.set(area.message);
		from.set(area.from);
		to.set(area.to);
	}

	@Override
	protected void save() {
		apply();
		StrayConfig.get().save();
	}

	private void apply() {
		area.name = name.get().trim();
		area.message = message.get().trim();
		area.from = from.get().trim();
		area.to = to.get().trim();
	}

	@Override
	protected void submit() {
		onClose();
	}

	@Override
	protected float body(float x, float y, float w) {
		apply();
		y = field(name, "Name", labelColumn("Name"), x, y, w) + GAP + 2f;

		y = toggleRow("Alert when a teammate gets there", area.alert, x, y, w, v -> area.alert = v) + 4f;
		y = section("Party message when you get there", x, y);
		y = field(message, "", 0f, x, y, w) + GAP + 2f;

		y = section("Floor", x, y);
		float cx = x + chip("Any", x, y, area.floor == 0, () -> area.floor = 0) + 4f;
		for (int i = 1; i <= 7; i++) {
			int floor = i;
			cx += chip("F" + i, cx, y, area.floor == floor, () -> area.floor = floor) + 4f;
		}
		y += 18f + GAP + 2f;

		y = section("Corners", x, y);
		float half = (w - GAP) * 0.5f;
		float labels = labelColumn("From");
		field(from, "From", labels, x, y, half);
		y = field(to, "To", labels, x + half + GAP, y, half) + 5f;
		String error = PositionAlerts.valid(area) ? problem : "Both corners need three numbers, or click Place again.";
		y = hint(error.isEmpty() ? "Blocks, both corners included." : error, x, y, w, !error.isEmpty()) + 4f;
		return buttons(x, y, w,
			new Object[][] {
				{"Place again", Style.SECONDARY, (Runnable) this::placeAgain},
				{"Test", Style.SECONDARY, (Runnable) () -> PositionAlerts.test(area)},
				{"Delete", Style.DANGER, (Runnable) this::delete}},
			new Object[][] {{"Done", Style.PRIMARY, (Runnable) this::onClose}});
	}

	private void placeAgain() {
		save();
		String error = PositionPlacer.start(area);
		if (error != null) {
			problem = error;
			minecraft.gui.setScreen(this);
		}
	}

	private void delete() {
		onClose();
		StrayConfig.get().positionAreas.remove(area);
		StrayConfig.get().save();
	}
}
