package dev.stray.client.ui;

import dev.stray.client.config.StrayConfig;
import dev.stray.client.dungeon.PositionAlerts;
import dev.stray.client.dungeon.PositionPlacer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;

import java.util.List;

/** Every position, which floor to preview, and the ways to add one. */
public class PositionsScreen extends SubScreen {
	private String problem = "";

	public PositionsScreen(Screen parent) {
		super("Positions", parent, 430);
	}

	/** One position's settings; closing it goes back to the list. */
	public static Screen edit(PositionAlerts.Area area) {
		return new PositionEditScreen(area, new PositionsScreen(null));
	}

	@Override
	protected void save() {
		StrayConfig.get().save();
	}

	@Override
	protected float body(float x, float y, float w) {
		StrayConfig config = StrayConfig.get();
		y = toggleRow("Positions on", config.positionAlerts, x, y, w, v -> config.positionAlerts = v) + 4f;

		y = section("Act as if in the boss room of", x, y);
		float cx = x;
		int forced = PositionAlerts.forced();
		for (int i = 7; i >= 1; i--) {
			int floor = i;
			cx += chip("F" + floor, cx, y, forced == floor, () -> PositionAlerts.force(forced == floor ? 0 : floor)) + 4f;
		}
		chip("Off", cx, y, forced == 0, () -> PositionAlerts.force(0));
		y += 18f + 5f;
		String state = PositionAlerts.inRun() ? "You're in a run, so the real floor counts."
			: forced > 0 ? "Shows the F" + forced + " / M" + forced + " positions here. Walk into one to test it, nothing is sent to the party."
			: "Pick a floor to see, place and test its positions in a copy of the boss room.";
		y = hint(state, x, y, w, false) + 4f;

		// While a floor is picked, its positions only.
		int floor = PositionAlerts.floor();
		List<PositionAlerts.Area> areas = config.positionAreas.stream().filter(a -> floor == 0 || a.on(floor)).toList();
		y = section(floor == 0 ? "All positions" : "Positions on F" + floor + " / M" + floor, x, y);
		float after = GAP + BUTTON + 14f;
		y = list("positions", areas.size(), 24f, x, y, w, listHeight(y, after, 24f, Math.min(areas.size(), 9), 3), "None yet: place one below", (i, rx, ry, rw, rh, hot) -> {
			PositionAlerts.Area area = areas.get(i);
			card(rx, ry, rw, rh, hot, false);
			float right = rowDelete(rx + rw - 4f, ry, rh, () -> {
				config.positionAreas.remove(area);
				config.save();
			}) - 8f;
			String does = area.alert && !area.message.isBlank() ? "Alert + message" : area.alert ? "Alert" : area.message.isBlank() ? "Nothing set" : "Message";
			text(does, right - textWidth(does), ry, rh, MUTED);
			String where = PositionAlerts.where(area);
			float whereX = rx + rw * 0.46f;
			text(where, whereX, ry, rh, MUTED);
			text(fit(area.label(), whereX - rx - 16f), rx + 8f, ry, rh, TEXT);
			hit(rx, ry, right - rx, rh, () -> minecraft.gui.setScreen(new PositionEditScreen(area, this)));
		});
		y += GAP;
		y = buttons(x, y, w,
			new Object[][] {{"Place in world", Style.PRIMARY, (Runnable) () -> place(null)}, {"Add where I stand", Style.SECONDARY, (Runnable) this::addHere}},
			new Object[][] {{"Done", Style.SECONDARY, (Runnable) this::onClose}});
		return hint(problem, x, y + 5f, w, true);
	}

	private void place(PositionAlerts.Area area) {
		String error = PositionPlacer.start(area);
		if (error != null) {
			problem = error;
			Minecraft.getInstance().gui.setScreen(this);
		}
	}

	private void addHere() {
		PositionAlerts.Area area = PositionAlerts.around(2);
		if (area == null) {
			problem = "Join a world first.";
			return;
		}
		StrayConfig.get().positionAreas.add(area);
		minecraft.gui.setScreen(new PositionEditScreen(area, this));
	}
}
