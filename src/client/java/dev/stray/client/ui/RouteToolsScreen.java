package dev.stray.client.ui;

import com.mojang.blaze3d.platform.InputConstants;
import dev.stray.client.combat.OdinClicks;
import dev.stray.client.dungeon.RouteTools;
import dev.stray.client.input.MouseButtons;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;

/** Etherwarp aim > Route tools. */
public class RouteToolsScreen extends SubScreen {
	private static final float ROW_H = 22f;
	private static final String[] STYLES = {"Outline + fill", "Outline", "Glow + fill", "Glow"};
	private final List<RouteTools.Row> rooms = RouteTools.rooms();
	private final String summary;
	private int listening = -1;

	public RouteToolsScreen(Screen parent) {
		super("Route tools", parent, 400f);
		int done = 0, todo = 0, empty = 0, scanned = 0;
		for (RouteTools.Row r : rooms) {
			if (r.scanned()) scanned++;
			if (r.secrets() == 0) continue;
			if (!r.todo()) done++;
			else if (r.points() == 0) empty++;
			else todo++;
		}
		summary = "Rooms with secrets: " + done + " done, " + todo + " partly, " + empty + " with no route, " + scanned + " scanned";
	}

	/** The end of the Etherwarp aim settings: how breaks look, then the way in here. */
	static float link(float y, EtherwarpAimScreen from, float x, float w) {
		y = from.divider(x, y + 8f, w);
		y = from.section("Break markers", x, y);
		y = from.toggleRow("Show breaks", RouteTools.showBreaks(), x, y, w, RouteTools::setShowBreaks);
		if (RouteTools.showBreaks()) {
			from.text("Style", x, y + 2f, 18f, MUTED);
			float left = x + 56f, at = left, row = y + 2f;
			for (int i = 0; i < STYLES.length; i++) {
				int style = i;
				if (at + from.chipWidth(STYLES[i]) > x + w) {
					at = left;
					row += 21f;
				}
				at += from.chip(STYLES[i], at, row, RouteTools.breakStyle() == i, () -> RouteTools.setBreakStyle(style)) + 4f;
			}
			y = from.colorPicker("breaks", "Breaks", RouteTools.breakRgb(), RouteTools.breakAlpha(), x, row + 26f, w, RouteTools::setBreakRgb, RouteTools::setBreakAlpha);
		}
		from.button("Route tools and room checklist", x, y + 8f, w, Style.SECONDARY, () -> Minecraft.getInstance().gui.setScreen(new RouteToolsScreen(from)));
		return y + 34f;
	}

	@Override
	protected float body(float x, float y, float w) {
		y = section("While running", x, y);
		y = toggleRow("Hide warps until the room is cleared", RouteTools.waitClear(), x, y, w, RouteTools::setWaitClear);
		y = toggleRow("Pause at secrets", RouteTools.pause(), x, y, w, RouteTools::setPause);
		y = toggleRow("Smart start", RouteTools.smart(), x, y, w, RouteTools::setSmart);
		y = toggleRow("Warp to the way out after the last secret", RouteTools.wayOut(), x, y, w, RouteTools::setWayOut);
		y = toggleRow("Pick the best next room", RouteTools.planner(), x, y, w, RouteTools::setPlanner);
		y = toggleRow("Show the next room's first warp early", RouteTools.preAim(), x, y, w, RouteTools::setPreAim);
		y = toggleRow("Swap to Dungeonbreaker at breaks", RouteTools.swapTool(), x, y, w, RouteTools::setSwapTool);
		y = toggleRow("Don't break the next warp block", RouteTools.keepNext(), x, y, w, RouteTools::setKeepNext);
		y = toggleRow("Split times", RouteTools.splits(), x, y, w, RouteTools::setSplits);
		y = section("Keys", x, y + 6f);
		float labels = labelColumn(RouteTools.LABELS), half = (w - 8f) / 2f;
		for (int i = 0; i < RouteTools.LABELS.length; i++) {
			int key = i;
			boolean on = listening == i;
			float left = i % 2 == 0 ? x : x + half + 8f;
			valueBox(RouteTools.LABELS[i], labels, on ? "Press a key" : RouteTools.keyLabel(i), TEXT, on, left, y, half, () -> listening = key);
			if (i % 2 == 1 || i == RouteTools.LABELS.length - 1) y += 27f;
		}
		y = section(summary, x, y + 4f);
		y = list("rooms", rooms.size(), ROW_H, x, y, w, listHeight(y, 40f, ROW_H, Math.min(rooms.size(), 8), 3), "No room list yet", this::row);
		return buttons(x, y + 10f, w, new Object[0][], new Object[][] {{"Done", Style.PRIMARY, (Runnable) this::onClose}});
	}

	private void row(int i, float x, float y, float w, float h, boolean hovered) {
		RouteTools.Row r = rooms.get(i);
		card(x, y, w, h, hovered, false);
		String state = r.points() == 0 ? r.secrets() == 0 ? "no secrets" : "no route, " + r.secrets() + " secrets" : r.covered() + "/" + r.secrets() + " secrets, " + r.points() + " points";
		if (!r.scanned()) state += ", not scanned";
		float right = textWidth(state);
		text(fit(r.room(), w - right - 28f), x + 8f, y, h, TEXT);
		text(state, x + w - right - 8f, y, h, !r.todo() ? MUTED : r.points() == 0 ? DANGER : TEXT);
	}

	@Override
	protected boolean keyFirst(KeyEvent e) {
		if (listening < 0) return false;
		boolean clear = e.isEscape() || e.key() == 42; // backspace
		RouteTools.setKey(listening, clear ? "" : OdinClicks.keyName(InputConstants.Type.KEYBOARD.getOrCreate(e.key())));
		listening = -1;
		return true;
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent e, boolean twice) {
		if (listening >= 0 && !MouseButtons.left(e)) {
			RouteTools.setKey(listening, OdinClicks.keyName(InputConstants.Type.MOUSE.getOrCreate(e.button())));
			listening = -1;
			return true;
		}
		listening = -1;
		return super.mouseClicked(e, twice);
	}
}
