package dev.stray.client.ui;

import com.mojang.blaze3d.platform.InputConstants;
import dev.stray.client.config.StrayConfig;
import dev.stray.client.config.UnloadState;
import dev.stray.client.render.GuiDraw;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

/**
 * The classic panel menu: one draggable panel per category with its features listed by name.
 * Left click switches a feature, right click opens its settings in a window over the panels.
 */
final class ClassicMenu {
	private static final int BG = 0xFF1E1E1E;
	private static final int HOVER = 0xFF2A2A2A;
	private static final int TEXT = 0xFFEBEBEB;
	private static final int WINDOW = 0xFF191919;
	private static final int ACCENT = 0xFF3A8EF0;
	private static final int GOLD = 0xFFFFAA00;

	private static final float PANEL_W = 120f;
	private static final float PANEL_GAP = 10f;
	private static final float HEAD = 20f;
	private static final float ITEM = 20f;
	private static final float RADIUS = 5f;
	private static final float BAR_W = 2f;
	private static final float BAR_M = 2f;
	private static final float POP_W = 330f;
	private static final float POP_H = 350f;
	private static final float POP_HEAD = 30f;

	private static final int[] SEQUENCE = {
		InputConstants.KEY_UP, InputConstants.KEY_DOWN, InputConstants.KEY_LEFT, InputConstants.KEY_RIGHT, -1, -2
	};
	private static int progress;

	/** Panel state for this session: where each sits, whether it's open, how far it's scrolled. */
	private static final class Panel {
		final String category;
		float x;
		float y;
		float h;
		boolean open = true;
		float scroll;
		float view;

		Panel(String category) {
			this.category = category;
		}
	}

	private static final Map<String, Panel> panels = new LinkedHashMap<>();
	private static final List<Panel> order = new ArrayList<>();
	private static final Map<String, Float> drawnHeight = new HashMap<>();
	private static float laidOutFor = -1f;
	private static Panel dragged;
	private static float dragX;
	private static float dragY;
	private static ClickGui.Mod popup;
	private static float popScroll;
	private static float popView;
	private static final float[] popBox = new float[4];
	private static float sw;
	private static float sh;

	private ClassicMenu() {
	}

	static boolean active() {
		StrayConfig config = StrayConfig.get();
		return config != null && config.classicMenu;
	}

	private static void set(boolean on) {
		StrayConfig.get().classicMenu = on;
		UnloadState.markDirty();
		popup = null;
		dragged = null;
	}

	/** Menu units per GUI unit: the panels are laid out as on GUI scale 2, whatever the real scale. */
	static float unit() {
		Minecraft client = Minecraft.getInstance();
		double gui = client == null || client.getWindow() == null ? 2.0 : client.getWindow().getGuiScale();
		return (float) (2.0 / Math.max(1.0, gui));
	}

	// ------------------------------------------------------------------ keys

	/** Feeds every key pressed in the menu; the full sequence switches this menu on. */
	static void key(int key) {
		if (active()) {
			progress = 0;
			return;
		}
		if (matches(SEQUENCE[progress], key)) {
			progress++;
			if (progress == SEQUENCE.length) {
				progress = 0;
				set(true);
			}
			return;
		}
		progress = matches(SEQUENCE[0], key) ? 1 : 0;
	}

	private static boolean matches(int want, int key) {
		if (want == -1) {
			return key == InputConstants.KEY_RETURN || key == InputConstants.KEY_NUMPADENTER;
		}
		if (want == -2) {
			return key == InputConstants.KEY_LCONTROL || key == InputConstants.KEY_RCONTROL;
		}
		return key == want;
	}

	/** Escape closes the settings window before the menu. */
	static boolean escape() {
		if (popup != null) {
			popup = null;
			return true;
		}
		return false;
	}

	// ------------------------------------------------------------------ drawing

	static void draw(StrayScreen screen, GuiGraphicsExtractor graphics, Font font, int mouseX, int mouseY) {
		float unit = unit();
		sw = screen.width / unit;
		sh = screen.height / unit;
		int mx = Math.round(mouseX / unit);
		int my = Math.round(mouseY / unit);
		ClickGui.pointer(mx, my);
		graphics.pose().pushMatrix();
		graphics.pose().scale(unit, unit);
		try {
			GuiDraw.fill(graphics, 0, 0, sw, sh, 0x66000000);
			Map<String, List<ClickGui.Mod>> byCategory = byCategory();
			layout(byCategory, font);
			for (Panel panel : order) {
				List<ClickGui.Mod> mods = byCategory.get(panel.category);
				if (mods != null && !mods.isEmpty()) {
					panel(screen, graphics, font, mx, my, panel, mods);
				}
			}
			searchBar(screen, graphics, font);
			brand(graphics, font);
			normalButton(screen, graphics, font, mx, my);
			if (popup != null) {
				popup(screen, graphics, font, mx, my);
			}
			screen.clickPicker(graphics, font);
		} finally {
			graphics.pose().popMatrix();
		}
	}

	private static Map<String, List<ClickGui.Mod>> byCategory() {
		String query = ClickGui.filterText().trim().toLowerCase(Locale.ROOT);
		Map<String, List<ClickGui.Mod>> out = new LinkedHashMap<>();
		for (String category : ClickGui.ORDER) {
			out.put(category, new ArrayList<>());
		}
		for (ClickGui.Mod mod : ClickGui.modules()) {
			List<ClickGui.Mod> list = out.get(mod.column());
			if (list == null) {
				continue;
			}
			if (!query.isEmpty() && !ClickGui.display(mod.name()).toLowerCase(Locale.ROOT).contains(query)) {
				continue;
			}
			list.add(mod);
		}
		return out;
	}

	/** Places the panels side by side the first time, each next one under the shortest column. */
	private static void layout(Map<String, List<ClickGui.Mod>> byCategory, Font font) {
		float maxH = sh * 0.8f;
		for (Map.Entry<String, List<ClickGui.Mod>> entry : byCategory.entrySet()) {
			Panel panel = panels.computeIfAbsent(entry.getKey(), Panel::new);
			if (!order.contains(panel)) {
				order.add(panel);
			}
			int count = entry.getValue().size();
			panel.h = Math.min(maxH, HEAD + (panel.open ? count * ITEM : 0f));
		}
		if (laidOutFor == sw) {
			return;
		}
		laidOutFor = sw;
		int columns = Math.max(1, (int) ((sw - PANEL_GAP) / (PANEL_W + PANEL_GAP)));
		float[] bottoms = new float[columns];
		java.util.Arrays.fill(bottoms, 20f);
		for (String category : ClickGui.ORDER) {
			Panel panel = panels.get(category);
			List<ClickGui.Mod> mods = byCategory.get(category);
			if (panel == null || mods == null || mods.isEmpty()) {
				continue;
			}
			int best = 0;
			for (int c = 1; c < columns; c++) {
				if (bottoms[c] < bottoms[best] - 0.5f) {
					best = c;
				}
			}
			panel.x = PANEL_GAP + best * (PANEL_W + PANEL_GAP);
			panel.y = bottoms[best];
			bottoms[best] += panel.h + PANEL_GAP;
		}
	}

	private static boolean hot(double mx, double my, float x, float y, float w, float h) {
		return mx >= x && my >= y && mx < x + w && my < y + h;
	}

	private static boolean scrollable(Panel panel, int count) {
		return panel.open && count * ITEM > panel.h - HEAD;
	}

	private static float maxScroll(Panel panel, int count) {
		return panel.open ? Math.max(0f, count * ITEM - (panel.h - HEAD)) : 0f;
	}

	private static void panel(StrayScreen screen, GuiGraphicsExtractor graphics, Font font, int mx, int my, Panel panel, List<ClickGui.Mod> mods) {
		float x = panel.x;
		float y = panel.y;
		float h = panel.h;
		GuiDraw.roundedFine(graphics, x, y, PANEL_W, h, RADIUS, BG);
		centered(graphics, font, bold(panel.category), x + PANEL_W / 2f, y + HEAD / 2f, TEXT);
		if (popup == null) {
			// The header: drag to move, right click to fold (handled in rightClick).
			screen.clickHit(x, y, PANEL_W, HEAD, () -> {
				dragged = panel;
				dragX = (float) ClickGui.pointerX() - panel.x;
				dragY = (float) ClickGui.pointerY() - panel.y;
				order.remove(panel);
				order.add(panel);
			});
		}
		if (!panel.open) {
			return;
		}
		panel.scroll = Mth.clamp(panel.scroll, 0f, maxScroll(panel, mods.size()));
		panel.view += (panel.scroll - panel.view) * 0.35f;
		if (Math.abs(panel.scroll - panel.view) < 0.1f) {
			panel.view = panel.scroll;
		}
		boolean bar = scrollable(panel, mods.size());
		float itemW = bar ? PANEL_W - BAR_W - BAR_M * 2f : PANEL_W;
		float top = y + HEAD;
		float bottom = y + h;
		boolean clip = GuiDraw.scissor(graphics, x, top, PANEL_W, h - HEAD);
		try {
			float iy = top - panel.view;
			for (int i = 0; i < mods.size(); i++) {
				ClickGui.Mod mod = mods.get(i);
				boolean last = i == mods.size() - 1;
				if (iy + ITEM > top && iy < bottom) {
					if (popup == null && hot(mx, my, x, Math.max(iy, top), itemW, Math.min(iy + ITEM, bottom) - Math.max(iy, top))) {
						if (last) {
							GuiDraw.fill(graphics, x, iy, itemW, ITEM - 10f, HOVER);
							GuiDraw.roundedFine(graphics, x, iy, itemW, ITEM, RADIUS, HOVER);
						} else {
							GuiDraw.fill(graphics, x, iy, itemW, ITEM, HOVER);
						}
					}
					boolean on = !mod.hold() && mod.on().getAsBoolean();
					String name = ClickGui.display(mod.name());
					Component label = on ? bold(name) : plain(name);
					centered(graphics, font, label, x + PANEL_W / 2f, iy + ITEM / 2f, on ? ACCENT : TEXT);
					if (popup == null) {
						float hy = Math.max(iy, top);
						float hh = Math.min(iy + ITEM, bottom) - hy;
						if (hh > 0f) {
							screen.clickHit(x, hy, itemW, hh, () -> {
								if (mod.hold()) {
									open(mod);
								} else {
									ClickGui.toggle(mod);
								}
							});
						}
					}
				}
				iy += ITEM;
			}
		} finally {
			if (clip) {
				GuiDraw.disableScissor(graphics);
			}
		}
		if (bar) {
			float trackY = top + BAR_M;
			float trackH = h - HEAD - BAR_M * 2f;
			float content = mods.size() * ITEM;
			float handle = Mth.clamp((h - HEAD) / content * trackH, 20f, trackH);
			float max = maxScroll(panel, mods.size());
			float ratio = max > 0f ? panel.view / max : 0f;
			GuiDraw.roundedFine(graphics, x + PANEL_W - BAR_W - BAR_M, trackY + ratio * (trackH - handle), BAR_W, handle, BAR_W / 2f, ACCENT);
		}
	}

	private static void searchBar(StrayScreen screen, GuiGraphicsExtractor graphics, Font font) {
		float w = 120f;
		float h = 30f;
		float x = sw / 2f - w / 2f;
		float y = sh * 0.9f - h / 2f;
		boolean focused = ClickGui.searchFocused();
		GuiDraw.roundedFine(graphics, x - 1f, y - 1f, w + 2f, h + 2f, RADIUS, focused ? ACCENT : 0xFF3C3C3C);
		GuiDraw.roundedFine(graphics, x, y, w, h, RADIUS, WINDOW);
		String key = ClickGui.SEARCH_FIELD.key();
		TextKeys.mark(graphics, key, x, y, w, h);
		String value = ClickGui.filterText();
		boolean empty = value.isEmpty() && !focused;
		String shown = empty ? "Search" : TextKeys.shown(key, value, focused);
		Component text = MenuFont.shadow(GuiDraw.ellipsize(font, shown, w - 12f, false));
		GuiDraw.text(graphics, font, text, x + 6f, Math.round(y + h / 2f - font.lineHeight / 2f + 1f), empty ? 0xFF8C8C8C : TEXT, false);
		ClickGui.searchBox(x, y, w, h);
		if (popup == null) {
			screen.clickHit(x, y, w, h, ClickGui::focusSearch);
		}
	}

	private static void brand(GuiGraphicsExtractor graphics, Font font) {
		Component name = bold("Stray");
		Component version = bold("v" + dev.stray.client.util.Utils.modVersion());
		float total = font.width(name) + 4f + font.width(version);
		float x = sw - total - 2f;
		float y = sh - font.lineHeight - 1f;
		GuiDraw.text(graphics, font, name, x, y, TEXT, true);
		GuiDraw.text(graphics, font, version, x + font.width(name) + 4f, y, GOLD, true);
	}

	private static void normalButton(StrayScreen screen, GuiGraphicsExtractor graphics, Font font, int mx, int my) {
		Component label = plain("Normal GUI");
		float w = font.width(label) + 16f;
		float h = ITEM;
		float x = 6f;
		float y = sh - h - 6f;
		boolean over = popup == null && hot(mx, my, x, y, w, h);
		GuiDraw.roundedFine(graphics, x, y, w, h, RADIUS, over ? HOVER : BG);
		centered(graphics, font, label, x + w / 2f, y + h / 2f, over ? ACCENT : TEXT);
		if (popup == null) {
			screen.clickHit(x, y, w, h, () -> set(false));
		}
	}

	// ------------------------------------------------------------------ settings window

	private static void open(ClickGui.Mod mod) {
		popup = mod;
		popScroll = 0f;
		popView = 0f;
		ClickGui.blurSearch();
	}

	private static void popup(StrayScreen screen, GuiGraphicsExtractor graphics, Font font, int mx, int my) {
		ClickGui.Mod mod = popup;
		float x = Math.round((sw - POP_W) / 2f);
		float y = Math.round((sh - POP_H) / 2f);
		// A click anywhere outside the window closes it; inside, nothing under it reacts.
		screen.clickHit(-10000f, -10000f, 30000f, 30000f, () -> popup = null);
		screen.clickHit(x, y, POP_W, POP_H, () -> {
		});
		GuiDraw.roundedFine(graphics, x, y, POP_W, POP_H, RADIUS, WINDOW);
		GuiDraw.roundedFine(graphics, x, y, POP_W, POP_HEAD, RADIUS, ACCENT);
		GuiDraw.fill(graphics, x, y + 10f, POP_W, POP_HEAD - 10f, ACCENT);
		centered(graphics, font, bold(ClickGui.display(mod.name())), x + POP_W / 2f, y + POP_HEAD / 2f, TEXT);
		float descY = y + 35f;
		float sy = wrap(graphics, font, ClickGui.description(mod), x + 5f, descY, POP_W - 10f);
		sy = Math.max(sy, descY) + 5f;
		float viewH = y + POP_H - 5f - sy;
		popBox[0] = x;
		popBox[1] = sy;
		popBox[2] = POP_W;
		popBox[3] = viewH;
		if (!ClickGui.moduleHasSettings(mod)) {
			GuiDraw.text(graphics, font, plain("No settings for this feature"), x + 5f, sy + 4f, 0xFF8C8C8C, false);
			return;
		}
		float content = Math.max(ClickGui.moduleSettingsHeight(screen, mod), drawnHeight.getOrDefault(mod.name(), 0f));
		popScroll = Mth.clamp(popScroll, 0f, Math.max(0f, content - viewH));
		popView += (popScroll - popView) * 0.35f;
		if (Math.abs(popScroll - popView) < 0.1f) {
			popView = popScroll;
		}
		boolean clip = GuiDraw.scissor(graphics, x + 5f, sy, POP_W - 10f, viewH);
		int mark = screen.clickHitMark();
		try {
			float top = sy - popView;
			ClickGui.drawModuleSettings(screen, graphics, font, mx, my, mod, x + 5f, top, POP_W - 10f - (content > viewH ? 6f : 0f));
			drawnHeight.put(mod.name(), screen.clickHitsBottom(mark, top) - top);
		} finally {
			screen.clickClipHits(mark, x + 5f, sy, POP_W - 10f, viewH);
			if (clip) {
				GuiDraw.disableScissor(graphics);
			}
		}
		if (content > viewH) {
			float trackH = viewH - 4f;
			float handle = Mth.clamp(viewH / content * trackH, 20f, trackH);
			float ratio = popView / Math.max(1f, content - viewH);
			GuiDraw.roundedFine(graphics, x + POP_W - 6f, sy + 2f + ratio * (trackH - handle), BAR_W, handle, BAR_W / 2f, ACCENT);
		}
	}

	/** Word-wrapped text; returns the y under it. */
	private static float wrap(GuiGraphicsExtractor graphics, Font font, String text, float x, float y, float w) {
		if (text == null || text.isBlank()) {
			return y;
		}
		StringBuilder line = new StringBuilder();
		float lineH = font.lineHeight + 1f;
		for (String word : text.split(" ")) {
			String next = line.isEmpty() ? word : line + " " + word;
			if (!line.isEmpty() && font.width(plain(next)) > w) {
				GuiDraw.text(graphics, font, plain(line.toString()), x, y, TEXT, true);
				y += lineH;
				line.setLength(0);
				line.append(word);
			} else {
				line.setLength(0);
				line.append(next);
			}
		}
		if (!line.isEmpty()) {
			GuiDraw.text(graphics, font, plain(line.toString()), x, y, TEXT, true);
			y += lineH;
		}
		return y;
	}

	// ------------------------------------------------------------------ input

	static void rightClick(double x, double y) {
		if (popup != null) {
			return;
		}
		for (int i = order.size() - 1; i >= 0; i--) {
			Panel panel = order.get(i);
			if (panel.h <= 0f || !hot(x, y, panel.x, panel.y, PANEL_W, panel.h)) {
				continue;
			}
			if (hot(x, y, panel.x, panel.y, PANEL_W, HEAD)) {
				panel.open = !panel.open;
				panel.scroll = 0f;
				panel.view = 0f;
				return;
			}
			if (!panel.open) {
				return;
			}
			List<ClickGui.Mod> mods = byCategory().get(panel.category);
			if (mods == null) {
				return;
			}
			int index = (int) Math.floor((y - panel.y - HEAD + panel.view) / ITEM);
			if (index >= 0 && index < mods.size()) {
				open(mods.get(index));
			}
			return;
		}
	}

	static boolean scroll(double x, double y, double wheel) {
		if (popup != null) {
			if (hot(x, y, popBox[0], popBox[1], popBox[2], popBox[3])) {
				popScroll -= (float) wheel * 20f;
			}
			return true;
		}
		Map<String, List<ClickGui.Mod>> byCategory = null;
		for (int i = order.size() - 1; i >= 0; i--) {
			Panel panel = order.get(i);
			if (!panel.open || !hot(x, y, panel.x, panel.y, PANEL_W, panel.h)) {
				continue;
			}
			if (byCategory == null) {
				byCategory = byCategory();
			}
			List<ClickGui.Mod> mods = byCategory.get(panel.category);
			if (mods == null || mods.isEmpty()) {
				continue;
			}
			panel.scroll = Mth.clamp(panel.scroll - (float) wheel * 20f, 0f, maxScroll(panel, mods.size()));
			return true;
		}
		return false;
	}

	static boolean drag(double x, double y) {
		if (dragged == null) {
			return false;
		}
		dragged.x = (float) x - dragX;
		dragged.y = (float) y - dragY;
		return true;
	}

	static void release() {
		dragged = null;
	}

	// ------------------------------------------------------------------ text

	private static Component plain(String text) {
		return MenuFont.shadow(text);
	}

	private static Component bold(String text) {
		return MenuFont.shadow(text).copy().withStyle(s -> s.withBold(true));
	}

	private static void centered(GuiGraphicsExtractor graphics, Font font, Component text, float cx, float cy, int color) {
		float w = font.width(text);
		GuiDraw.text(graphics, font, text, Math.round(cx - w / 2f), Math.round(cy - font.lineHeight / 2f + 1f), color, false);
	}
}
