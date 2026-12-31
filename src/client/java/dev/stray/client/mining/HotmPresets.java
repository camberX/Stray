package dev.stray.client.mining;

import dev.stray.client.config.StrayConfig;
import dev.stray.client.mixin.AbstractContainerScreenAccessor;
import dev.stray.client.render.GuiDraw;
import dev.stray.client.ui.TextKeys;
import dev.stray.client.ui.Theme;
import dev.stray.client.util.Text;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * HOTM helper (look only, it never clicks): save your Heart of the Mountain tree as named presets,
 * pick one, and every perk that differs from it is marked in the menu with what to do (unlock,
 * the level to upgrade to, enable or disable), with the full to-do list in the panel beside it.
 * A preset is read while you scroll through the tree yourself.
 */
public final class HotmPresets {
	private static final String TITLE = "Heart of the Mountain";
	private static final Pattern LEVEL = Pattern.compile("^Level (\\d+)");
	private static final Pattern LOCKED = Pattern.compile("^(Requires .*|Click to unlock!|.*Mountain!)$");
	private static final int PANEL_W = 170;
	private static final int ROW = 14;
	/** To-do lines shown in the panel before "+N more". */
	private static final int TODO_ROWS = 14;
	private static final int UNLOCK = 0xFFFF9F2E;
	private static final int UPGRADE = 0xFFFFD84A;
	private static final int TOGGLE = 0xFF4AB8FF;
	private static final int OVER = 0xFFE04AFF;
	private static final int DONE = 0xFF4ADE80;

	/** Every perk seen this session on any page: name -> "level:enabled" (level -1 = locked). */
	private static final Map<String, String> SEEN = new LinkedHashMap<>();
	/** Recording a preset: the name and the perks seen so far, or null. */
	private static String recording;
	private static final Map<String, String> RECORDED = new LinkedHashMap<>();

	private static boolean naming;
	private static String draft = "";
	private static final TextKeys.Field NAME_FIELD = new TextKeys.Field("hotm-preset", () -> draft, value -> draft = value, 24);

	private HotmPresets() {
	}

	/** One perk as the menu shows it. */
	record Perk(String name, Slot slot, boolean unlocked, int level, Boolean enabled, boolean upgradable,
				int toggleButton, boolean ability, boolean canUnlock) {
		String saved() {
			return (unlocked ? level : -1) + ":" + (enabled == null ? "?" : enabled ? "1" : "0");
		}
	}

	public static boolean handles(AbstractContainerScreen<?> screen) {
		return StrayConfig.get().hotmHelper && screen != null
			&& Text.strip(screen.getTitle().getString()).trim().equals(TITLE);
	}

	// ------------------------------------------------------------------ reading

	private static List<Perk> perks(AbstractContainerMenu menu) {
		List<Perk> out = new ArrayList<>();
		int end = Math.max(0, menu.slots.size() - 36);
		for (int i = 0; i < end; i++) {
			Perk perk = perk(menu.slots.get(i));
			if (perk != null) {
				out.add(perk);
			}
		}
		return out;
	}

	private static Perk perk(Slot slot) {
		ItemStack stack = slot.getItem();
		if (stack.isEmpty()) {
			return null;
		}
		String name = Text.strip(stack.getHoverName().getString()).trim();
		if (name.isEmpty() || name.contains("Heart of the Mountain") || name.startsWith("Tier ")
			|| name.startsWith("Scroll ") || name.equals("Go Back") || name.equals("Close")) {
			return null;
		}
		ItemLore lore = stack.get(DataComponents.LORE);
		if (lore == null || lore.lines().isEmpty()) {
			return null;
		}
		List<String> lines = new ArrayList<>();
		for (Component line : lore.lines()) {
			lines.add(Text.strip(line.getString()).trim());
		}
		int level = -1;
		for (String line : lines) {
			Matcher matcher = LEVEL.matcher(line);
			if (matcher.find()) {
				level = Integer.parseInt(matcher.group(1));
				break;
			}
		}
		String last = lines.get(lines.size() - 1);
		boolean locked = LOCKED.matcher(last).matches();
		Boolean enabled = null;
		int toggle = 1;
		boolean ability = false;
		boolean cost = false;
		for (String line : lines) {
			String key = line.toUpperCase(java.util.Locale.ROOT);
			if (key.equals("ENABLED") || key.equals("SELECTED")) {
				enabled = true;
				ability |= key.equals("SELECTED");
			} else if (key.equals("DISABLED")) {
				enabled = false;
			} else if (key.equals("CLICK TO SELECT!")) {
				enabled = false;
				ability = true;
				toggle = 0;
			}
			if (key.contains("TO ENABLE") || key.contains("TO DISABLE")) {
				toggle = key.startsWith("RIGHT") ? 1 : 0;
			}
			if (key.equals("COST")) {
				cost = true;
			}
		}
		if (level < 0 && !locked && enabled == null) {
			return null; // not a perk
		}
		if (locked) {
			// Only "Click to unlock!" can be unlocked now; "Requires <perk>" needs that perk first.
			return new Perk(name, slot, false, 0, null, false, toggle, ability, last.equals("Click to unlock!"));
		}
		return new Perk(name, slot, true, Math.max(level, 0), enabled, cost, toggle, ability, false);
	}

	/** What a perk needs to match the preset, or null when it already does. */
	private record Todo(String name, String text, int color) {
	}

	private static Todo todo(String name, String have, String want) {
		if (want == null) {
			return null;
		}
		int wantLevel = level(want);
		Boolean wantOn = enabled(want);
		if (have == null) {
			return new Todo(name, name + ": not seen yet (scroll to it)", Theme.MUTED);
		}
		int haveLevel = level(have);
		Boolean haveOn = enabled(have);
		if (wantLevel >= 0 && haveLevel < 0) {
			return new Todo(name, "Unlock " + name + (wantLevel > 1 ? " \u2192 " + wantLevel : ""), UNLOCK);
		}
		if (wantLevel > haveLevel) {
			return new Todo(name, name + " " + haveLevel + " \u2192 " + wantLevel, UPGRADE);
		}
		if (wantLevel < haveLevel) {
			return new Todo(name, name + " is " + haveLevel + ", preset has " + (wantLevel < 0 ? "locked" : String.valueOf(wantLevel)), OVER);
		}
		if (wantOn != null && haveOn != null && !wantOn.equals(haveOn)) {
			return new Todo(name, (wantOn ? "Enable " : "Disable ") + name, TOGGLE);
		}
		return null;
	}

	private static int level(String saved) {
		try {
			return Integer.parseInt(saved.substring(0, saved.indexOf(':')));
		} catch (RuntimeException e) {
			return -1;
		}
	}

	private static Boolean enabled(String saved) {
		String flag = saved.substring(saved.indexOf(':') + 1);
		return flag.equals("1") ? Boolean.TRUE : flag.equals("0") ? Boolean.FALSE : null;
	}

	private static Map<String, String> active() {
		String name = StrayConfig.get().hotmHelperPreset;
		return name == null ? null : StrayConfig.get().hotmPresets.get(name);
	}

	// ------------------------------------------------------------------ panel

	/** No space left of the menu: the panel sits on the right. */
	static boolean onRight(AbstractContainerScreen<?> screen) {
		return ((AbstractContainerScreenAccessor) screen).stray$leftPos() - PANEL_W - 6 < 4;
	}

	private static int[] panel(AbstractContainerScreen<?> screen) {
		AbstractContainerScreenAccessor access = (AbstractContainerScreenAccessor) screen;
		int left = access.stray$leftPos();
		int x = left - PANEL_W - 6;
		if (x < 4) {
			x = left + access.stray$imageWidth() + 6;
		}
		StrayConfig config = StrayConfig.get();
		x += config.hotmPanelDx;
		int y = access.stray$topPos() + config.hotmPanelDy;
		// keep it on screen
		x = Math.max(0, Math.min(x, screen.width - PANEL_W));
		y = Math.max(0, Math.min(y, screen.height - 20));
		return new int[] {x, y};
	}

	/** Dragging the panel by its title bar: mouse offset into the panel, or null. */
	private static double[] grab;
	private static int[] panelAt;

	public static boolean mouseDragged(AbstractContainerScreen<?> screen, MouseButtonEvent event) {
		if (grab == null || !handles(screen)) {
			return false;
		}
		StrayConfig config = StrayConfig.get();
		int[] now = panel(screen);
		config.hotmPanelDx += (int) Math.round(event.x() - grab[0]) - now[0];
		config.hotmPanelDy += (int) Math.round(event.y() - grab[1]) - now[1];
		return true;
	}

	public static boolean mouseReleased(AbstractContainerScreen<?> screen) {
		if (grab == null) {
			return false;
		}
		grab = null;
		StrayConfig.get().save();
		return true;
	}

	/** {@code right} runs on right-click (null: same as left). */
	private record Button(float x, float y, float w, float h, Runnable action, Runnable right) {
		boolean over(double mx, double my) {
			return mx >= x && mx < x + w && my >= y && my < y + h;
		}
	}

	private static final List<Button> BUTTONS = new ArrayList<>();

	public static void extract(AbstractContainerScreen<?> screen, GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
		BUTTONS.clear();
		panelAt = null;
		if (!handles(screen)) {
			if (naming) {
				endNaming(false);
			}
			return;
		}
		// Read the page on screen: the to-do list and any recording use it.
		for (Perk perk : perks(screen.getMenu())) {
			SEEN.put(perk.name(), perk.saved());
			if (recording != null) {
				RECORDED.put(perk.name(), perk.saved());
			}
		}
		Font font = Minecraft.getInstance().font;
		Map<String, String> preset = recording == null ? active() : null;
		if (preset != null && !HotmPlan.handles(screen)) { // the optimizer's numbers go on the same perks
			markSlots(screen, graphics, font, preset);
		}
		int[] at = panel(screen);
		panelAt = at;
		float x = at[0];
		float y = at[1];
		float rw = PANEL_W - 12;
		Map<String, Map<String, String>> presets = StrayConfig.get().hotmPresets;
		List<Todo> todos = new ArrayList<>();
		if (preset != null) {
			for (Map.Entry<String, String> want : preset.entrySet()) {
				Todo todo = todo(want.getKey(), SEEN.get(want.getKey()), want.getValue());
				if (todo != null) {
					todos.add(todo);
				}
			}
		}
		int lines;
		if (recording != null) {
			lines = 3;
		} else {
			lines = 1 + presets.size() + (presets.isEmpty() ? 0 : 1);
		}
		int todoLines = preset == null ? 0 : 1 + Math.min(todos.size(), TODO_ROWS) + (todos.size() > TODO_ROWS ? 1 : 0);
		float h = 18 + lines * (ROW + 2) + todoLines * 10 + 6;
		GuiDraw.panel(graphics, x, y, PANEL_W, h, 5, Theme.HUD_WINDOW, Theme.HUD_LINE, Theme.ACCENT);
		GuiDraw.small(graphics, font, "HOTM helper", x + 6, y + 5, Theme.ACCENT);
		boolean overTitle = mouseX >= x && mouseX < x + PANEL_W && mouseY >= y && mouseY < y + 15;
		GuiDraw.small(graphics, font, "\u2725", x + PANEL_W - 12, y + 5, grab != null || overTitle ? Theme.ACCENT : Theme.MUTED);
		float ry = y + 17;
		if (recording != null) {
			GuiDraw.small(graphics, font, fit(font, "Recording \"" + recording + "\"", (int) rw), x + 6, ry + 1, Theme.TEXT);
			ry += ROW + 2;
			GuiDraw.small(graphics, font, fit(font, RECORDED.size() + " perks seen \u00b7 scroll the whole tree", (int) rw), x + 6, ry + 1, Theme.MUTED);
			ry += ROW + 2;
			float half = (rw - 4) / 2f;
			button(graphics, font, x + 6, ry, half, "Done", mouseX, mouseY, () -> finishRecording(true));
			button(graphics, font, x + 6 + half + 4, ry, half, "Cancel", mouseX, mouseY, () -> finishRecording(false));
			return;
		}
		if (!presets.isEmpty()) {
			GuiDraw.small(graphics, font, "Click: show \u00b7 Right-click: re-record", x + 6, ry, Theme.MUTED);
			ry += 11;
		}
		String selected = StrayConfig.get().hotmHelperPreset;
		for (String name : new ArrayList<>(presets.keySet())) {
			boolean on = name.equals(selected);
			button(graphics, font, x + 6, ry, rw - ROW - 2, (on ? "\u25B6 " : "") + name, mouseX, mouseY, () -> select(on ? null : name), () -> startRecording(name));
			button(graphics, font, x + 6 + rw - ROW, ry, ROW, "\u2715", mouseX, mouseY, () -> {
				StrayConfig config = StrayConfig.get();
				config.hotmPresets.remove(name);
				if (name.equals(config.hotmHelperPreset)) {
					config.hotmHelperPreset = null;
				}
				config.save();
			});
			ry += ROW + 2;
		}
		if (naming) {
			GuiDraw.panel(graphics, x + 6, ry, rw, ROW, 3, Theme.HUD_CARD, Theme.ACCENT);
			TextKeys.mark(graphics, NAME_FIELD.key(), x + 8, ry + 1, rw - 4, ROW - 2);
			String shown = TextKeys.shown(NAME_FIELD.key(), draft, true);
			if (draft.isEmpty()) {
				GuiDraw.small(graphics, font, "Name, then Enter", x + 9, ry + 3, Theme.MUTED);
			}
			GuiDraw.small(graphics, font, fit(font, shown, (int) rw - 6), x + 9, ry + 3, Theme.TEXT);
		} else {
			button(graphics, font, x + 6, ry, rw, "+ Record a preset", mouseX, mouseY, HotmPresets::startNaming);
		}
		ry += ROW + 4;
		if (preset != null) {
			GuiDraw.small(graphics, font, todos.isEmpty() ? "Matches the preset" : todos.size() + " to do", x + 6, ry, todos.isEmpty() ? DONE : Theme.ACCENT);
			ry += 10;
			for (int i = 0; i < Math.min(todos.size(), TODO_ROWS); i++) {
				Todo todo = todos.get(i);
				GuiDraw.small(graphics, font, fit(font, todo.text(), (int) rw), x + 6, ry, todo.color());
				ry += 10;
			}
			if (todos.size() > TODO_ROWS) {
				GuiDraw.small(graphics, font, "+" + (todos.size() - TODO_ROWS) + " more", x + 6, ry, Theme.MUTED);
			}
		}
	}

	/** Outlines each perk on this page that differs from the preset, with what it needs in its corner. */
	private static void markSlots(AbstractContainerScreen<?> screen, GuiGraphicsExtractor graphics, Font font, Map<String, String> preset) {
		AbstractContainerScreenAccessor access = (AbstractContainerScreenAccessor) screen;
		int left = access.stray$leftPos();
		int top = access.stray$topPos();
		for (Perk perk : perks(screen.getMenu())) {
			String want = preset.get(perk.name());
			Todo todo = todo(perk.name(), perk.saved(), want);
			if (todo == null) {
				continue;
			}
			float sx = left + perk.slot().x;
			float sy = top + perk.slot().y;
			int color = todo.color();
			GuiDraw.fill(graphics, sx, sy, 16, 16, (color & 0x00FFFFFF) | 0x40000000);
			GuiDraw.fill(graphics, sx - 1, sy - 1, 18, 1, color);
			GuiDraw.fill(graphics, sx - 1, sy + 16, 18, 1, color);
			GuiDraw.fill(graphics, sx - 1, sy, 1, 16, color);
			GuiDraw.fill(graphics, sx + 16, sy, 1, 16, color);
			int wantLevel = level(want);
			String mark = color == UNLOCK ? "U" : color == UPGRADE ? String.valueOf(wantLevel)
				: color == TOGGLE ? (Boolean.TRUE.equals(enabled(want)) ? "On" : "Off") : "!";
			float mw = GuiDraw.smallWidth(font, mark);
			GuiDraw.fill(graphics, sx + 16 - mw - 2, sy - 1, mw + 3, 9, 0xD0000000);
			GuiDraw.small(graphics, font, mark, sx + 16 - mw, sy, color);
		}
	}

	private static void select(String name) {
		StrayConfig config = StrayConfig.get();
		config.hotmHelperPreset = name;
		config.save();
	}

	private static void startRecording(String name) {
		recording = name;
		RECORDED.clear();
	}

	private static void finishRecording(boolean save) {
		if (recording != null && save && !RECORDED.isEmpty()) {
			StrayConfig config = StrayConfig.get();
			config.hotmPresets.put(recording, new LinkedHashMap<>(RECORDED));
			config.hotmHelperPreset = recording;
			config.save();
		}
		recording = null;
		RECORDED.clear();
	}

	private static void button(GuiGraphicsExtractor graphics, Font font, float x, float y, float w, String label, int mouseX, int mouseY, Runnable action) {
		button(graphics, font, x, y, w, label, mouseX, mouseY, action, null);
	}

	private static void button(GuiGraphicsExtractor graphics, Font font, float x, float y, float w, String label, int mouseX, int mouseY, Runnable action, Runnable right) {
		Button button = new Button(x, y, w, ROW, action, right);
		BUTTONS.add(button);
		boolean over = button.over(mouseX, mouseY);
		GuiDraw.panel(graphics, x, y, w, ROW, 3, over ? Theme.HUD_CARD_HOVER : Theme.HUD_CARD, over ? Theme.ACCENT : Theme.HUD_LINE);
		String shown = fit(font, label, (int) w - 6);
		GuiDraw.small(graphics, font, shown, x + (w - GuiDraw.smallWidth(font, shown)) / 2f, y + 3, Theme.TEXT);
	}

	private static String fit(Font font, String text, int width) {
		if (GuiDraw.smallWidth(font, text) <= width) {
			return text;
		}
		String cut = text;
		while (!cut.isEmpty() && GuiDraw.smallWidth(font, cut + "...") > width) {
			cut = cut.substring(0, cut.length() - 1);
		}
		return cut + "...";
	}

	public static boolean mouseClicked(AbstractContainerScreen<?> screen, MouseButtonEvent event) {
		if (!handles(screen)) {
			return false;
		}
		if (panelAt != null && event.x() >= panelAt[0] && event.x() < panelAt[0] + PANEL_W
			&& event.y() >= panelAt[1] && event.y() < panelAt[1] + 15) {
			if (naming) {
				endNaming(true);
			}
			grab = new double[] {event.x() - panelAt[0], event.y() - panelAt[1]};
			return true;
		}
		for (Button button : List.copyOf(BUTTONS)) {
			if (button.over(event.x(), event.y())) {
				if (naming) {
					endNaming(false);
				}
				(button.right != null && dev.stray.client.input.MouseButtons.right(event) ? button.right : button.action).run();
				return true;
			}
		}
		if (naming) {
			endNaming(true);
		}
		return false;
	}

	private static void startNaming() {
		naming = true;
		draft = "";
		TextKeys.clear();
		//? if >=26.3 {
		Minecraft.getInstance().textInputManager().startTextInput(NAME_FIELD);
		//?}
	}

	private static void endNaming(boolean save) {
		if (!naming) {
			return;
		}
		naming = false;
		String name = draft.strip();
		draft = "";
		TextKeys.clear();
		//? if >=26.3 {
		Minecraft.getInstance().textInputManager().stopTextInput(NAME_FIELD);
		//?}
		if (save && !name.isEmpty()) {
			startRecording(name);
		}
	}

	public static boolean keyPressed(AbstractContainerScreen<?> screen, KeyEvent event) {
		if (!naming || !handles(screen)) {
			return false;
		}
		if (event.isEscape()) {
			endNaming(false);
		} else if (event.isConfirmation()) {
			endNaming(true);
		} else {
			TextKeys.key(event, NAME_FIELD);
		}
		return true;
	}

	public static boolean charTyped(String typed) {
		if (!naming) {
			return false;
		}
		TextKeys.type(typed, NAME_FIELD);
		return true;
	}
}
