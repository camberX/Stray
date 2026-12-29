package dev.stray.client.ui;

import dev.stray.client.debug.DebugTools;
import dev.stray.client.debug.StrayDebug;
import dev.stray.client.render.GuiDraw;
import net.minecraft.client.gui.screens.Screen;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** {@code /stray debug}: every debug tool ({@link DebugTools}) with what it does, Dev mode on top. */
public final class DebugScreen extends SubScreen {
	private static final float AREA_H = 250f;
	private static final float LINE = 10f;
	private static final float CHIP = 18f;
	private static final float FIELD_W = 130f;
	private static final long CONFIRM_MS = 3_000L;
	private static String tab = DebugTools.LOGS;

	private final Input search = input("debug-search", 40, "Search");
	private final Map<String, Input> fields = new HashMap<>();
	private final Map<String, String> picked = new HashMap<>();
	private String status = "";
	private DebugTools.Act confirming;
	private long confirmAt;

	public DebugScreen(Screen parent) {
		super("Debug", parent, 500);
		search.clean = TextKeys::singleLine;
		for (DebugTools.Tool tool : DebugTools.all()) {
			if (tool.field != null) {
				Input field = input("debug-" + tool.id, 256, tool.field);
				field.clean = TextKeys::singleLine;
				fields.put(tool.id, field);
			}
		}
	}

	// ------------------------------------------------------------------ drawing

	@Override
	protected float body(float x, float y, float w) {
		y = row(DebugTools.DEV, x, y, w) + 1f;
		y = divider(x, y - 4f, w);

		String query = search.get().trim().toLowerCase(Locale.ROOT);
		float cx = x;
		for (String name : DebugTools.TABS) {
			if (DebugTools.all().stream().noneMatch(tool -> tool.tab.equals(name))) {
				continue;
			}
			cx += chip(name, cx, y + 2f, query.isEmpty() && name.equals(tab), () -> {
				tab = name;
				search.set("");
				search.focus();
			}) + 3f;
		}
		field(search, null, 0f, cx + GAP, y, x + w - cx - GAP);
		y += FIELD + GAP;

		List<DebugTools.Tool> shown = new ArrayList<>();
		for (DebugTools.Tool tool : DebugTools.all()) {
			if (query.isEmpty() ? tool.tab.equals(tab) : (tool.name + " " + tool.about).toLowerCase(Locale.ROOT).contains(query)) {
				shown.add(tool);
			}
		}
		float h = Math.max(80f, Math.min(AREA_H, room(y, BUTTON + GAP + 14f)));
		scrollArea("debug-" + (query.isEmpty() ? tab : "search"), x, y, w, h, (ax, ay, aw) -> {
			if (shown.isEmpty()) {
				text("Nothing found", ax, ay, ROW, MUTED);
				return ay + ROW;
			}
			for (int i = 0; i < shown.size(); i++) {
				if (i > 0) {
					GuiDraw.fillSmooth(graphics, ax, ay, aw, GuiDraw.pixel(), SignatureLook.LINE);
				}
				ay = row(shown.get(i), ax, ay, aw);
			}
			return ay;
		});
		y += h + 4f;
		y = hint(status.isEmpty() ? " " : status, x, y, w, false) + 2f;

		List<String> active = DebugTools.active();
		String off = "Turn everything off";
		float bw = buttonWidth(off);
		text(fit(active.isEmpty() ? "Nothing is on" : "On until you restart: " + String.join(", ", active), w - bw - GAP), x, y, BUTTON, active.isEmpty() ? MUTED : TEXT);
		button(off, x + w - bw, y, Style.SECONDARY, active.isEmpty() ? null : () -> {
			DebugTools.allOff();
			status = "Everything is off.";
		});
		return y + BUTTON;
	}

	/** Name and description left, the controls right (or below, when there are too many). */
	private float row(DebugTools.Tool tool, float x, float y, float w) {
		float right = x + w;
		boolean toggles = tool.on != null;
		float switchW = toggles ? 24f + GAP * 2f : 0f;
		float controls = controlsWidth(tool);
		boolean below = tool.options != null || controls > w * 0.4f;
		float textW = w - switchW - (below || controls == 0f ? 0f : controls + GAP * 2f);

		float top = y + 5f;
		text(tool.name, x, top, 12f, TEXT);
		if (tool.server) {
			tag("acts on the server", x + textWidth(tool.name) + 8f, top, 12f, DANGER);
		}
		float ly = top + 14f;
		for (String line : wrap(tool.about, textW)) {
			GuiDraw.small(graphics, font, line, x, ly, ink(MUTED));
			ly += LINE;
		}
		float bottom = ly + 5f;
		if (toggles) {
			boolean on = tool.active();
			float ty = y + (bottom - y - 12f) * 0.5f;
			toggle(right - 24f, ty, 24f, 12f, on);
			hit(right - 28f, ty - 4f, 32f, 20f, () -> say(tool.set.apply(!on)));
		}
		if (below) {
			bottom = controls(tool, x, ly + 3f, w - switchW) + 6f;
		} else if (controls > 0f) {
			controls(tool, right - switchW - controls, y + (bottom - y - CHIP) * 0.5f, controls + 1f);
		}
		return bottom;
	}

	private float controlsWidth(DebugTools.Tool tool) {
		float w = tool.field == null ? 0f : FIELD_W + 3f;
		for (DebugTools.Act act : tool.acts) {
			w += chipWidth(act.label()) + 3f;
		}
		return Math.max(0f, w - 3f);
	}

	/** The options, the field and the buttons, on as many lines as they need; returns the bottom. */
	private float controls(DebugTools.Tool tool, float x, float y, float w) {
		float cx = x;
		if (tool.options != null) {
			String chosen = picked.computeIfAbsent(tool.id, id -> tool.options.getFirst());
			for (String option : tool.options) {
				float cw = chipWidth(option);
				if (cx > x && cx + cw > x + w) {
					cx = x;
					y += CHIP + 3f;
				}
				chip(option, cx, y, option.equals(chosen), () -> picked.put(tool.id, option));
				cx += cw + 3f;
			}
			cx = x;
			y += CHIP + GAP;
		}
		Input field = fields.get(tool.id);
		if (field != null) {
			field(field, null, 0f, cx, y - 2f, FIELD_W);
			cx += FIELD_W + 3f;
		}
		for (DebugTools.Act act : tool.acts) {
			boolean sure = confirming == act && System.currentTimeMillis() - confirmAt < CONFIRM_MS;
			String label = sure ? "Sure?" : act.label();
			float cw = Math.max(chipWidth(label), chipWidth(act.label()));
			if (cx > x && cx + cw > x + w) {
				cx = x;
				y += CHIP + 3f;
			}
			chip(label, cx, y, sure || act.picked() != null && act.picked().getAsBoolean(), () -> run(tool, act, sure));
			cx += cw + 3f;
		}
		return y + CHIP;
	}

	private List<String> wrap(String value, float w) {
		List<String> lines = new ArrayList<>();
		String line = "";
		for (String word : value.split(" ")) {
			String next = line.isEmpty() ? word : line + " " + word;
			if (!line.isEmpty() && GuiDraw.smallWidth(font, next) > w) {
				lines.add(line);
				line = word;
			} else {
				line = next;
			}
		}
		lines.add(line);
		return lines;
	}

	// ------------------------------------------------------------------ actions

	/** Enter in a tool's field presses its first button. */
	@Override
	protected void submit() {
		for (DebugTools.Tool tool : DebugTools.all()) {
			Input field = fields.get(tool.id);
			if (field != null && field.focused()) {
				run(tool, tool.acts.getFirst(), false);
				return;
			}
		}
	}

	private void run(DebugTools.Tool tool, DebugTools.Act act, boolean sure) {
		if (act.confirm() && !sure) {
			confirming = act;
			confirmAt = System.currentTimeMillis();
			return;
		}
		confirming = null;
		Input field = fields.get(tool.id);
		String value = field != null ? field.get().trim() : tool.options != null ? picked.getOrDefault(tool.id, "") : "";
		if (act.closes() && (field == null || !value.isEmpty())) {
			onClose();
		}
		say(act.run().apply(value));
	}

	/** In the menu's status line, and in chat so it is still there after closing. */
	private void say(String message) {
		if (message == null || message.isBlank()) {
			return;
		}
		status = message.replaceAll("§.", "");
		StrayDebug.tell(message);
	}
}
