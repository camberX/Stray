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
 * The classic window menu: a bar on top with the name, a search box and the open feature's name,
 * then three columns: categories, the category's features with a switch each, and the settings
 * of the feature picked.
 */
final class ClassicMenu {
	private static final int TOP = 0xFF1A1A1A;
	private static final int BODY = 0xFF0D0D0D;
	private static final int CATS = 0xFF1A1A1A;
	private static final int FEATS = 0xFF141414;
	private static final int SETS = 0xFF171717;
	private static final int SEP = 0xFF2D2D2D;
	private static final int ROW = 0xFF1E1E1E;
	private static final int HOVER = 0xFF2A2A2A;
	private static final int TRACK = 0xFF171717;
	private static final int TEXT = 0xFFEBEBEB;
	private static final int GOLD = 0xFFFFAA00;
	private static final int ACCENT = 0xFF3A8EF0;

	private static final float W = 576f;
	private static final float H = 324f;
	private static final float BAR = H / 12f;
	private static final float GAP = 1f;
	private static final float PAD = 6f;
	private static final float CAT_W = (W - GAP * 2f) * 0.20f;
	private static final float FEAT_W = (W - GAP * 2f) * 0.40f;
	private static final float SET_W = W - GAP * 2f - CAT_W - FEAT_W;
	private static final float FEAT_X = CAT_W + GAP;
	private static final float SET_X = FEAT_X + FEAT_W + GAP;
	private static final float ROW_H = 20f;
	private static final float SPACE = 10f;
	private static final float SW_W = 25.8f;
	private static final float SW_H = 12f;
	private static final float SW_PAD = 10f;
	private static final float SEARCH_W = 200f;
	private static final float SEARCH_H = 20f;
	private static final float SMOOTH = 3f;

	private static final int[] SEQUENCE = {
		InputConstants.KEY_UP, InputConstants.KEY_DOWN, InputConstants.KEY_LEFT, InputConstants.KEY_RIGHT, -1, -2
	};
	private static int progress;

	private static String category;
	private static String opened;
	private static float catScroll;
	private static float catView;
	private static float featScroll;
	private static float featView;
	private static float setScroll;
	private static float setView;
	private static final Map<String, Float> drawnHeight = new HashMap<>();
	private static final Map<String, Float> anim = new HashMap<>();
	private static float gx;
	private static float gy;

	private ClassicMenu() {
	}

	static boolean active() {
		StrayConfig config = StrayConfig.get();
		return config != null && config.classicMenu;
	}

	private static void set(boolean on) {
		StrayConfig.get().classicMenu = on;
		UnloadState.markDirty();
	}

	/** Menu units per GUI unit: laid out as on GUI scale 2, whatever the real scale, shrunk to fit. */
	static float unit() {
		Minecraft client = Minecraft.getInstance();
		double gui = client == null || client.getWindow() == null ? 2.0 : client.getWindow().getGuiScale();
		float u = (float) (2.0 / Math.max(1.0, gui));
		if (client != null && client.getWindow() != null) {
			float sw = client.getWindow().getGuiScaledWidth();
			float sh = client.getWindow().getGuiScaledHeight();
			u = Math.min(u, Math.min(sw / (W + 20f), sh / (H + BAR + 20f)));
		}
		return u;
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

	static boolean escape() {
		return false;
	}

	// ------------------------------------------------------------------ data

	private static Map<String, List<ClickGui.Mod>> byCategory() {
		Map<String, List<ClickGui.Mod>> out = new LinkedHashMap<>();
		for (String c : ClickGui.ORDER) {
			out.put(c, new ArrayList<>());
		}
		for (ClickGui.Mod mod : ClickGui.modules()) {
			List<ClickGui.Mod> list = out.get(mod.column());
			if (list != null) {
				list.add(mod);
			}
		}
		out.values().removeIf(List::isEmpty);
		return out;
	}

	private static List<ClickGui.Mod> shown(Map<String, List<ClickGui.Mod>> byCategory) {
		String query = ClickGui.filterText().trim().toLowerCase(Locale.ROOT);
		if (query.isEmpty()) {
			List<ClickGui.Mod> list = byCategory.get(category);
			return list == null ? List.of() : list;
		}
		List<ClickGui.Mod> out = new ArrayList<>();
		for (List<ClickGui.Mod> list : byCategory.values()) {
			for (ClickGui.Mod mod : list) {
				if (ClickGui.display(mod.name()).toLowerCase(Locale.ROOT).contains(query)) {
					out.add(mod);
				}
			}
		}
		return out;
	}

	private static ClickGui.Mod find(String name) {
		if (name == null) {
			return null;
		}
		for (ClickGui.Mod mod : ClickGui.modules()) {
			if (mod.name().equals(name)) {
				return mod;
			}
		}
		return null;
	}

	// ------------------------------------------------------------------ drawing

	static void draw(StrayScreen screen, GuiGraphicsExtractor graphics, Font font, int mouseX, int mouseY) {
		float unit = unit();
		float sw = screen.width / unit;
		float sh = screen.height / unit;
		int mx = Math.round(mouseX / unit);
		int my = Math.round(mouseY / unit);
		ClickGui.pointer(mx, my);
		gx = Math.round((sw - W) / 2f);
		gy = Math.round((sh - H + BAR) / 2f);
		Map<String, List<ClickGui.Mod>> byCategory = byCategory();
		if (category == null || !byCategory.containsKey(category)) {
			category = byCategory.isEmpty() ? null : byCategory.keySet().iterator().next();
		}
		graphics.pose().pushMatrix();
		graphics.pose().scale(unit, unit);
		try {
			GuiDraw.fill(graphics, 0, 0, sw, sh, 0x66000000);
			GuiDraw.fill(graphics, gx, gy - BAR, W, BAR, TOP);
			GuiDraw.fill(graphics, gx, gy, W, H, BODY);
			GuiDraw.fill(graphics, gx, gy, CAT_W, H, CATS);
			GuiDraw.fill(graphics, gx + FEAT_X, gy, FEAT_W, H, FEATS);
			GuiDraw.fill(graphics, gx + SET_X, gy, SET_W, H, SETS);
			GuiDraw.fillSmooth(graphics, gx + FEAT_X - GAP, gy, GAP, H, SEP);
			GuiDraw.fillSmooth(graphics, gx + SET_X - GAP, gy, GAP, H, SEP);
			topBar(screen, graphics, font, mx, my);
			categories(screen, graphics, font, mx, my, byCategory);
			features(screen, graphics, font, mx, my, shown(byCategory));
			settings(screen, graphics, font, mx, my);
			screen.clickPicker(graphics, font);
		} finally {
			graphics.pose().popMatrix();
		}
	}

	private static void topBar(StrayScreen screen, GuiGraphicsExtractor graphics, Font font, int mx, int my) {
		Component name = bold("Stray");
		Component version = bold("v" + dev.stray.client.util.Utils.modVersion());
		float ty = gy - BAR + Math.round(BAR / 2f - font.lineHeight / 2f + 1f);
		float bx = gx + 0.3f * BAR;
		GuiDraw.text(graphics, font, name, bx, ty, TEXT, true);
		GuiDraw.text(graphics, font, version, bx + font.width(name) + 4f, ty, GOLD, true);
		// The search box, over the features column.
		float x = gx + FEAT_X + PAD * 2f + 2f;
		float y = gy - (BAR + SEARCH_H) / 2f;
		boolean focused = ClickGui.searchFocused();
		boolean over = hot(mx, my, x, y, SEARCH_W, SEARCH_H);
		int border = focused ? ACCENT : over ? 0xFF3C3C3C : 0xFF1E1E1E;
		GuiDraw.roundedFine(graphics, x - 1.2f, y - 1.2f, SEARCH_W + 2.4f, SEARCH_H + 2.4f, 4f, border);
		GuiDraw.roundedFine(graphics, x, y, SEARCH_W, SEARCH_H, 4f, 0xFF141414);
		String key = ClickGui.SEARCH_FIELD.key();
		TextKeys.mark(graphics, key, x, y, SEARCH_W, SEARCH_H);
		String value = ClickGui.filterText();
		String text = value.isEmpty() && !focused ? "Search..." : TextKeys.shown(key, value, focused);
		GuiDraw.text(graphics, font, plain(GuiDraw.ellipsize(font, text, SEARCH_W - 24f, false)), x + 12f, Math.round(y + SEARCH_H / 2f - font.lineHeight / 2f + 1f), TEXT, true);
		ClickGui.searchBox(x, y, SEARCH_W, SEARCH_H);
		screen.clickHit(x, y, SEARCH_W, SEARCH_H, ClickGui::focusSearch);
		// The open feature's name, over the settings column.
		ClickGui.Mod mod = find(opened);
		if (mod != null) {
			centered(graphics, font, plain(ClickGui.display(mod.name())), gx + SET_X + SET_W / 2f, gy - BAR / 2f, TEXT);
		}
	}

	private static void categories(StrayScreen screen, GuiGraphicsExtractor graphics, Font font, int mx, int my, Map<String, List<ClickGui.Mod>> byCategory) {
		float buttonsH = (ROW_H + PAD) * 2f;
		float viewTop = gy;
		float viewH = H - buttonsH - PAD;
		float content = 10f + byCategory.size() * (ROW_H + SPACE);
		catScroll = Mth.clamp(catScroll, 0f, Math.max(0f, content - viewH));
		catView = glide(catView, catScroll);
		boolean clip = GuiDraw.scissor(graphics, gx, viewTop, CAT_W, viewH);
		int mark = screen.clickHitMark();
		try {
			float y = viewTop + 10f - catView;
			for (String c : byCategory.keySet()) {
				boolean over = hot(mx, my, gx, y, CAT_W, ROW_H) && my < viewTop + viewH;
				int color = c.equals(category) && ClickGui.filterText().isBlank() ? ACCENT : over ? HOVER : ROW;
				GuiDraw.roundedFine(graphics, gx + 10f, y, CAT_W - 20f, ROW_H, SMOOTH, color);
				centered(graphics, font, plain(c), gx + CAT_W / 2f, y + ROW_H / 2f, TEXT);
				String pick = c;
				screen.clickHit(gx + 10f, y, CAT_W - 20f, ROW_H, () -> {
					category = pick;
					featScroll = 0f;
					ClickGui.clearSearch();
				});
				y += ROW_H + SPACE;
			}
		} finally {
			screen.clickClipHits(mark, gx, viewTop, CAT_W, viewH);
			if (clip) {
				GuiDraw.disableScissor(graphics);
			}
		}
		float by = gy + H - ROW_H - PAD;
		button(screen, graphics, font, mx, my, gx + PAD, by - ROW_H - PAD, CAT_W - PAD * 2f, "Normal GUI", () -> set(false));
		button(screen, graphics, font, mx, my, gx + PAD, by, CAT_W - PAD * 2f, "Edit HUD", () -> {
			Minecraft client = Minecraft.getInstance();
			if (client != null) {
				client.gui.setScreen(new HudEditorScreen());
			}
		});
	}

	private static void button(StrayScreen screen, GuiGraphicsExtractor graphics, Font font, int mx, int my, float x, float y, float w, String label, Runnable click) {
		float t = fade("btn:" + label, hot(mx, my, x, y, w, ROW_H));
		GuiDraw.roundedFine(graphics, x - 1.2f, y - 1.2f, w + 2.4f, ROW_H + 2.4f, 4f, PanelLook.lerp(ROW, ACCENT, t));
		GuiDraw.roundedFine(graphics, x, y, w, ROW_H, 4f, PanelLook.lerp(0xFF232323, HOVER, t));
		centered(graphics, font, plain(label), x + w / 2f, y + ROW_H / 2f, 0xFFFFFFFF);
		screen.clickHit(x, y, w, ROW_H, click);
	}

	private static void features(StrayScreen screen, GuiGraphicsExtractor graphics, Font font, int mx, int my, List<ClickGui.Mod> mods) {
		float x = gx + FEAT_X + PAD * 2f;
		float w = FEAT_W - PAD * 4f;
		float viewTop = gy + 10f;
		float viewH = H - 10f;
		float content = mods.size() * (ROW_H + SPACE);
		featScroll = Mth.clamp(featScroll, 0f, Math.max(0f, content - viewH));
		featView = glide(featView, featScroll);
		if (mods.isEmpty()) {
			centered(graphics, font, plain("No matches"), x + w / 2f, viewTop + 10f, 0xFF777777);
			return;
		}
		boolean clip = GuiDraw.scissor(graphics, x, viewTop, w, viewH);
		int mark = screen.clickHitMark();
		try {
			float y = viewTop - featView;
			float rx = x + 2f;
			float rw = w - 4f;
			for (ClickGui.Mod mod : mods) {
				if (y + ROW_H > viewTop && y < viewTop + viewH) {
					row(screen, graphics, font, mx, my, mod, rx, y, rw, viewTop, viewH);
				}
				y += ROW_H + SPACE;
			}
		} finally {
			screen.clickClipHits(mark, x, viewTop, w, viewH);
			if (clip) {
				GuiDraw.disableScissor(graphics);
			}
		}
	}

	private static void row(StrayScreen screen, GuiGraphicsExtractor graphics, Font font, int mx, int my, ClickGui.Mod mod, float x, float y, float w, float viewTop, float viewH) {
		boolean over = hot(mx, my, x, y, w, ROW_H) && my >= viewTop && my < viewTop + viewH;
		float t = fade("row:" + mod.name(), over);
		GuiDraw.roundedFine(graphics, x, y, w, ROW_H, SMOOTH, PanelLook.lerp(ROW, HOVER, t));
		GuiDraw.text(graphics, font, plain(GuiDraw.ellipsize(font, ClickGui.display(mod.name()), w - SW_W - SW_PAD * 3f - 12f, false)), x + 6f, Math.round(y + ROW_H / 2f - font.lineHeight / 2f + 1f), TEXT, true);
		String name = mod.name();
		// The row itself opens the settings; the switch, drawn on top, turns the feature on or off.
		screen.clickHit(x, y, w, ROW_H, () -> open(name));
		float trackX = x + w - SW_PAD - SW_W;
		float trackY = y + (ROW_H - SW_H) / 2f;
		if (!mod.hold()) {
			boolean on = mod.on().getAsBoolean();
			float p = fade("sw:" + name, on);
			GuiDraw.roundedFine(graphics, trackX, trackY, SW_W, SW_H, SMOOTH, PanelLook.lerp(TRACK, ACCENT, p));
			float r = SW_H / 2f - 1.5f;
			float travel = SW_W - r * 2f - r * 0.5f;
			float kx = trackX + r * 0.25f + travel * p;
			GuiDraw.roundedFine(graphics, kx, trackY + SW_H / 2f - r, r * 2f, r * 2f, SMOOTH - 0.5f, 0xFFFFFFFF);
			screen.clickHit(trackX, trackY, SW_W, SW_H, () -> ClickGui.toggle(mod));
		}
		if (ClickGui.moduleHasSettings(mod)) {
			float cx = trackX - SW_PAD;
			float cy = y + ROW_H / 2f;
			for (int i = -1; i <= 1; i++) {
				GuiDraw.roundedFine(graphics, cx - 1.5f, cy + i * 5f - 1.5f, 3f, 3f, 1.5f, 0xFFFFFFFF);
			}
		}
	}

	private static void settings(StrayScreen screen, GuiGraphicsExtractor graphics, Font font, int mx, int my) {
		ClickGui.Mod mod = find(opened);
		if (mod == null) {
			return;
		}
		float x = gx + SET_X + PAD * 2f;
		float w = SET_W - PAD * 4f;
		float viewTop = gy;
		float viewH = H;
		boolean clip = GuiDraw.scissor(graphics, x, viewTop, w, viewH);
		int mark = screen.clickHitMark();
		try {
			float y = viewTop + 15f - setView - 8.5f;
			y = wrap(graphics, font, ClickGui.description(mod), x, y, w) + 8.5f;
			float top = y;
			if (!ClickGui.moduleHasSettings(mod)) {
				GuiDraw.text(graphics, font, plain("No settings for this feature"), x, y, 0xFF8C8C8C, true);
			} else {
				ClickGui.drawModuleSettings(screen, graphics, font, mx, my, mod, x, y, w);
				drawnHeight.put(mod.name(), screen.clickHitsBottom(mark, top) - top + (top - (viewTop - setView)));
			}
		} finally {
			screen.clickClipHits(mark, x, viewTop, w, viewH);
			if (clip) {
				GuiDraw.disableScissor(graphics);
			}
		}
		float content = Math.max(drawnHeight.getOrDefault(mod.name(), 0f), ClickGui.moduleHasSettings(mod) ? ClickGui.moduleSettingsHeight(screen, mod) : 0f) + 20f;
		setScroll = Mth.clamp(setScroll, 0f, Math.max(0f, content - viewH));
		setView = glide(setView, setScroll);
	}

	private static void open(String name) {
		if (!name.equals(opened)) {
			opened = name;
			setScroll = 0f;
			setView = 0f;
		}
	}

	// ------------------------------------------------------------------ input

	static void rightClick(double x, double y) {
	}

	static boolean scroll(double x, double y, double wheel) {
		if (y < gy || y > gy + H) {
			return false;
		}
		float d = (float) -wheel * 24f;
		if (x >= gx && x < gx + CAT_W) {
			catScroll += d;
		} else if (x >= gx + FEAT_X && x < gx + FEAT_X + FEAT_W) {
			featScroll += d;
		} else if (x >= gx + SET_X && x < gx + W) {
			setScroll += d;
		} else {
			return false;
		}
		return true;
	}

	static boolean drag(double x, double y) {
		return false;
	}

	static void release() {
	}

	// ------------------------------------------------------------------ helpers

	private static boolean hot(double mx, double my, float x, float y, float w, float h) {
		return mx >= x && my >= y && mx < x + w && my < y + h;
	}

	private static float glide(float view, float target) {
		float next = view + (target - view) * 0.35f;
		return Math.abs(target - next) < 0.1f ? target : next;
	}

	/** A 0..1 value easing towards on/off, for hovers and switches. */
	private static float fade(String key, boolean on) {
		float v = anim.getOrDefault(key, on ? 1f : 0f);
		v += ((on ? 1f : 0f) - v) * 0.2f;
		if (Math.abs(v - (on ? 1f : 0f)) < 0.01f) {
			v = on ? 1f : 0f;
		}
		anim.put(key, v);
		return v;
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

	private static Component plain(String text) {
		return MenuFont.shadow(text);
	}

	private static Component bold(String text) {
		return MenuFont.shadow(text).copy().withStyle(s -> s.withBold(true));
	}

	private static void centered(GuiGraphicsExtractor graphics, Font font, Component text, float cx, float cy, int color) {
		float w = font.width(text);
		GuiDraw.text(graphics, font, text, Math.round(cx - w / 2f), Math.round(cy - font.lineHeight / 2f + 1f), color, true);
	}
}
