package dev.stray.client.ui;

import dev.stray.client.config.ConfigStore;
import dev.stray.client.config.StrayConfig;
import dev.stray.client.render.GuiDraw;
import dev.stray.client.render.TextMetrics;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.util.Mth;
import org.joml.Matrix3x2f;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;
import java.util.stream.Stream;

/**
 * The click GUI in the Stray look: one window with an accent line and a breadcrumb (where you
 * are) and the search on top, the categories as icons down the left (Pinned first), the
 * category's features as cards in the middle and the picked feature's settings on the right,
 * with a status line along the bottom.
 *
 * <p>Motion: the window rises and fades in when it opens and sinks away when it closes, the
 * category marker glides to the one you pick, rows come in one after another, hover fades in
 * and out, switches move on a spring, and the settings side slides in when you pick a feature.
 * Reduce motion (Look) turns all of it off.
 */
public final class SignatureMenu {
	// Everything sits on a 4-unit grid: 12 padding, 20 rows, 4 / 8 / 12 gaps.
	private static final float W_MAX = 580f;
	private static final float H_MAX = 360f;
	private static final float MARGIN = 16f;
	private static final float TOP_H = 18f;
	/** The search in the top bar. */
	private static final float TOP_FIELD_H = 14f;
	private static final float CHIN_H = 14f;
	private static final float ACCENT_H = 2f;
	private static final float RAIL_W = 22f;
	/** Room between the divider and the first category. */
	private static final float RAIL_TOP = 4f;
	private static float RAIL_ROW = 24f;
	private static final float LIST_W = 180f;
	private static float CARD_H = 24f;
	private static float CARD_GAP = 4f;
	private static final float SEARCH_W = 176f;
	private static final float HEAD_H = 22f;
	private static final float ROW = 20f;
	private static final float FIELD_H = 16f;
	private static final float PAD = 12f;
	private static final float GAP = 8f;
	/** Where text starts in the middle column: a card's inset plus its own inset, so headers line up with card labels. */
	private static final float EDGE = GAP * 2f;
	/** List switches: the same size as the ones in the settings. */
	private static final float SWITCH_W = 18f;
	private static final float SWITCH_H = 10f;
	private static final float OPEN_S = 0.32f;
	private static final float CLOSE_S = 0.14f;
	private static final float ROW_S = 0.2f;
	private static final float ROW_STAGGER = 0.018f;
	private static final float PICK_S = 0.18f;

	private static boolean drawing;
	private static float unit = 1f;
	private static String category = ClickGui.ORDER[0];
	private static String selected;
	private static float listScroll;
	private static float setScroll;
	/** The scroll offsets as drawn: they glide to listScroll / setScroll every frame. */
	private static float listView;
	private static float setView;
	private static final float[] listBox = new float[4];
	private static final float[] setBox = new float[4];
	private static final List<RowHit> rowHits = new ArrayList<>();

	private static Object fadeScreen;
	private static long openedAt;
	private static long closingAt;
	private static long lastFrame;
	private static long categoryAt;
	private static long pickedAt;
	private static float fade = 1f;
	private static float dt;
	/** The category marker, from the top of the rail's rows (so it stays put while the window moves). */
	private static float railY = Float.NaN;
	/** Where the window was dragged to, from the middle of the screen, in menu units. */
	private static float offX;
	private static float offY;
	private static final int MOVE_NONE = 0;
	private static final int MOVE_WINDOW = 1;
	private static final int MOVE_PANEL = 2;
	private static final int MOVE_FLOAT = 3;
	/** What the mouse is moving: nothing, the window, a list panel or the settings window. */
	private static int moveKind;
	private static String movingPanel;
	/** Set while the list layout's settings window draws: the feature's settings without its header. */
	private static boolean floating;
	private static float grabX;
	private static float grabY;
	/** The top bar as last drawn (menu units): pressing it starts a drag. */
	private static final float[] bar = new float[4];
	private static final Map<String, Float> hovers = new HashMap<>();
	/** How tall each feature's settings really drew last time (open dropdowns included). */
	private static final Map<String, Float> drawnHeight = new HashMap<>();

	private SignatureMenu() {
	}

	public static boolean active() {
		return true;
	}

	/** True while this menu draws, so shared setting widgets switch to the Stray look. */
	public static boolean drawing() {
		return drawing;
	}

	/** Menu units per GUI unit this frame (text is rasterized for it). */
	public static float scale() {
		return unit;
	}

	/** Menu units per GUI unit: the menu scale setting, smaller when the window wouldn't fit. */
	static float unit() {
		Minecraft client = Minecraft.getInstance();
		float w = client == null || client.getWindow() == null ? 960f : client.getWindow().getGuiScaledWidth();
		float h = client == null || client.getWindow() == null ? 540f : client.getWindow().getGuiScaledHeight();
		float wanted = MenuScale.unit();
		return listLayout() ? wanted : Math.min(wanted, Math.min(w / (W_MAX + MARGIN * 2f), h / (H_MAX + MARGIN * 2f)));
	}

	/** Done closing: StrayScreen may finish. */
	static boolean faded(Object screen) {
		return screen != fadeScreen || fade <= 0.001f;
	}

	// ------------------------------------------------------------------ drawing

	static void draw(StrayScreen screen, GuiGraphicsExtractor graphics, Font font, int mouseX, int mouseY) {
		unit = unit();
		SignatureLook.sync();
		// Density: the feature cards and category rows, Compact, Normal or Roomy.
		int density = SignatureLook.density();
		CARD_H = 20f + 4f * density;
		CARD_GAP = 3f + density;
		RAIL_ROW = 20f + 4f * density;
		float sw = screen.width / unit;
		float sh = screen.height / unit;
		int mx = Math.round(mouseX / unit);
		int my = Math.round(mouseY / unit);
		ClickGui.pointer(mx, my);
		long now = System.nanoTime();
		if (screen != fadeScreen || now - lastFrame > 250_000_000L) {
			fadeScreen = screen;
			openedAt = now;
			closingAt = 0L;
			lastFrame = now;
			categoryAt = now;
			pickedAt = now;
			railY = Float.NaN;
			hovers.clear();
		}
		dt = Math.min(0.05f, (now - lastFrame) / 1.0e9f);
		lastFrame = now;
		if (!screen.clickClosing()) {
			closingAt = 0L;
		} else if (closingAt == 0L) {
			closingAt = now;
		}
		boolean still = still();
		float in = still ? 1f : SignatureLook.ease(seconds(openedAt) / OPEN_S);
		float out = closingAt == 0L ? 0f : still ? 1f : Mth.clamp(seconds(closingAt) / CLOSE_S, 0f, 1f);
		fade = closingAt != 0L && out >= 1f ? 0f : Math.min(in, 1f - out * out);

		drawing = true;
		rowHits.clear();
		graphics.pose().pushMatrix();
		graphics.pose().scale(unit, unit);
		try {
			GuiDraw.alphaScale = fade;
			dim(graphics, sw, sh);
			if (listLayout()) {
				drawList(screen, graphics, font, mx, my, sw, sh, (1f - in) * 10f + out * 6f);
				GuiDraw.alphaScale = fade;
				screen.clickPicker(graphics, font);
				return;
			}
			float w = Math.min(W_MAX, sw - MARGIN * 2f);
			float h = Math.min(H_MAX, sh - MARGIN * 2f);
			// Dragged windows stay whole on screen, also after the window or menu scale changes.
			offX = Mth.clamp(offX, -(sw - w) / 2f, (sw - w) / 2f);
			offY = Mth.clamp(offY, -(sh - h) / 2f, (sh - h) / 2f);
			float x = Math.round((sw - w) / 2f + offX);
			float restY = Math.round((sh - h) / 2f + offY);
			set(bar, x, restY, w, ACCENT_H + TOP_H);
			// Rises 10 into place on open, sinks 6 on close.
			float y = restY + (1f - in) * 10f + out * 6f;
			float cx = x + w / 2f;
			float cy = y + h / 2f;
			float s = 0.975f + 0.025f * in;
			graphics.pose().pushMatrix();
			graphics.pose().translate(cx, cy);
			graphics.pose().scale(s, s);
			graphics.pose().translate(-cx, -cy);
			try {
				shell(graphics, x, y, w, h, SignatureLook.WINDOW_R, 18, 0x90);
				GuiDraw.hairline(graphics, x, y, w, h, SignatureLook.WINDOW_R, SignatureLook.LINE);
				accentLine(graphics, x, y, w, TOP_H);
				topBar(screen, graphics, font, mx, my, x, y + ACCENT_H, w);
				float by = y + ACCENT_H + TOP_H;
				float bh = h - ACCENT_H - TOP_H - CHIN_H;
				List<MenuItems.Item> items = MenuItems.items(screen, category);
				keepSelection(items);
				list(screen, graphics, font, mx, my, items, x + RAIL_W, by, LIST_W, bh);
				settings(screen, graphics, font, mx, my, x + RAIL_W + LIST_W, by, w - RAIL_W - LIST_W, bh);
				chin(graphics, x, y + h - CHIN_H, w);
				GuiDraw.hairline(graphics, x, y, w, h, SignatureLook.WINDOW_R, SignatureLook.LINE);
				// Last, so its name tag lies over the list.
				rail(screen, graphics, font, mx, my, x, by, bh);
				GuiDraw.alphaScale = fade;
				screen.clickPicker(graphics, font);
			} finally {
				graphics.pose().popMatrix();
			}
		} finally {
			GuiDraw.alphaScale = 1f;
			graphics.pose().popMatrix();
			drawing = false;
		}
	}

	/** A window's shadow, the frosted world behind it (Glass) and its fill. */
	private static void shell(GuiGraphicsExtractor graphics, float x, float y, float w, float h, float r, int extent, int strength) {
		ShadowLook.shadow(graphics, x, y, w, h, r, extent, strength);
		SignatureLook.glassBackdrop(graphics, x, y, w, h, r, fade);
		GuiDraw.roundedFine(graphics, x, y, w, h, r, SignatureLook.glassFill(SignatureLook.BG));
	}

	/** True when the pose neither turns nor flips: its edges can be put on whole GUI units. */
	private static boolean axisAligned(Matrix3x2f pose) {
		return Math.abs(pose.m01()) < 0.0001f && Math.abs(pose.m10()) < 0.0001f && pose.m11() > 0f && pose.m00() > 0f;
	}

	/**
	 * The accent along the top edge and the raised fill of a {@code band} high bar under it,
	 * following the window's rounded corners; the submenus use it too. Drawn as shapes, not cut
	 * out with a scissor: the scissor snaps to whole GUI units, which made the line anything from
	 * gone to several pixels thick depending on the window size.
	 */
	static void accentLine(GuiGraphicsExtractor graphics, float x, float y, float w, float band) {
		float r = SignatureLook.WINDOW_R;
		// Where the accent ends and the band starts, on a whole GUI unit and at least one unit
		// below the top: a scissor can only cut on whole GUI units, so a split between two of
		// them came out thinner, thicker or gone depending on where the window or panel sat.
		var pose = graphics.pose();
		float sy = pose.m11();
		float ty = pose.m21();
		float split = y + ACCENT_H;
		boolean axisAligned = axisAligned(pose);
		if (axisAligned) {
			float top = ty + y * sy;
			float line = Math.max(Math.round(ty + split * sy), Math.round(top) + 1);
			split = (line - ty) / sy;
		}
		float bottom = y + ACCENT_H + band;
		if (SignatureLook.glass() > 0f && axisAligned) {
			// See-through: the shapes can't hide each other any more, so each one is clipped to
			// its own band (accent on top, then the band) instead of stacking.
			guiScissor(graphics, x, y, x + w, split);
			GuiDraw.roundedFine(graphics, x, y, w, r * 2f, r, SignatureLook.accent());
			GuiDraw.disableScissor(graphics);
			guiScissor(graphics, x, split, x + w, bottom);
			GuiDraw.roundedFine(graphics, x, y, w, ACCENT_H + band + r, r, SignatureLook.glassFill(SignatureLook.RAISED));
			GuiDraw.disableScissor(graphics);
			return;
		}
		GuiDraw.roundedFine(graphics, x, y, w, r * 2f, r, SignatureLook.accent());
		GuiDraw.roundedFine(graphics, x, split, w, r * 2f, r, SignatureLook.glassFill(SignatureLook.RAISED));
		// The rest of the band is square; like the rounded shapes it doesn't fade on its own.
		float base = GuiDraw.alphaScale;
		GuiDraw.alphaScale = 1f;
		GuiDraw.fillSmooth(graphics, x, split + r, w, bottom - split - r, SignatureLook.RAISED);
		GuiDraw.alphaScale = base;
	}

	/**
	 * A scissor over menu-unit edges, worked out in GUI units: edges on a whole GUI unit stay
	 * exactly there, the others round outwards. {@link GuiDraw#scissor} rounds in menu units,
	 * which lands between GUI units whenever the menu is scaled.
	 */
	private static void guiScissor(GuiGraphicsExtractor graphics, float x0, float y0, float x1, float y1) {
		var pose = graphics.pose();
		float sx = pose.m00();
		float sy = pose.m11();
		float tx = pose.m20();
		float ty = pose.m21();
		int gx0 = (int) Math.floor(tx + x0 * sx + 0.001f);
		int gy0 = (int) Math.floor(ty + y0 * sy + 0.001f);
		int gx1 = (int) Math.ceil(tx + x1 * sx - 0.001f);
		int gy1 = (int) Math.ceil(ty + y1 * sy - 0.001f);
		pose.pushMatrix();
		pose.identity();
		graphics.enableScissor(gx0, gy0, Math.max(gx0 + 1, gx1), Math.max(gy0 + 1, gy1));
		pose.popMatrix();
	}

	/** The wordmark and where you are (category, feature) on the left, the search on the right. */
	private static void topBar(StrayScreen screen, GuiGraphicsExtractor graphics, Font font, int mx, int my, float x, float y, float w) {
		float ty = titleY(font, y, TOP_H);
		GuiDraw.title(graphics, font, "stray", x + PAD, ty, SignatureLook.TEXT);
		float bx = x + PAD + GuiDraw.titleWidth(font, "stray");
		GuiDraw.title(graphics, font, ".", bx, ty, SignatureLook.accent());
		bx += GuiDraw.titleWidth(font, ".") + GAP;

		float fw = SEARCH_W;
		float fx = x + w - PAD - fw;
		float fy = y + (TOP_H - TOP_FIELD_H) / 2f;

		// Breadcrumb: the category, then the picked feature; the last part is the brightest.
		List<String> crumbs = new ArrayList<>();
		crumbs.add(searching() ? "Search" : MenuItems.label(category));
		ClickGui.Mod mod = find(selected);
		if (configs() && selectedConfig != null) {
			crumbs.add(selectedConfig);
		} else if (mod != null) {
			crumbs.add(ClickGui.display(mod.name()));
		}
		float room = fx - GAP - bx;
		float textY = menuY(font, y, TOP_H);
		for (int i = 0; i < crumbs.size() && room > 0f; i++) {
			GuiDraw.menu(graphics, font, "/", bx, textY, SignatureLook.FAINT);
			float sep = GuiDraw.menuWidth(font, "/") + GAP / 2f;
			bx += sep;
			room -= sep;
			String crumb = GuiDraw.ellipsize(font, crumbs.get(i), room, false);
			boolean last = i == crumbs.size() - 1;
			GuiDraw.menu(graphics, font, crumb, bx, textY, last ? SignatureLook.TEXT : SignatureLook.MUTED);
			float cw = GuiDraw.menuWidth(font, crumb) + GAP / 2f;
			bx += cw;
			room -= cw;
		}

		boolean focused = ClickGui.searchFocused();
		float tx = searchField(screen, graphics, font, mx, my, fx, fy, fw, TOP_FIELD_H);
		float fieldTextY = menuY(font, fy, TOP_FIELD_H);
		String query = ClickGui.filterText();
		if (query.isEmpty() && !focused) {
			String keys = "Ctrl F";
			float kh = TOP_FIELD_H - 4f;
			float kw = GuiDraw.smallWidth(font, keys) + 8f;
			float kx = fx + fw - kw - 2f;
			float ky = fy + 2f;
			GuiDraw.menu(graphics, font, GuiDraw.ellipsize(font, "Search features", kx - 4f - tx, false), tx, fieldTextY, SignatureLook.FAINT);
			GuiDraw.roundedFine(graphics, kx, ky, kw, kh, 2f, SignatureLook.PICKED);
			GuiDraw.small(graphics, font, keys, kx + 4f, smallY(font, ky, kh), SignatureLook.MUTED);
		} else {
			String shown = GuiDraw.ellipsize(font, query, fx + fw - 8f - tx, false);
			GuiDraw.menu(graphics, font, shown, tx, fieldTextY, SignatureLook.TEXT);
			if (focused && (System.currentTimeMillis() / 500L) % 2L == 0L && !TextKeys.isSelected(ClickGui.SEARCH_FIELD.key())) {
				// At the caret (arrow keys move it); at the end when the text is cut short.
				int at = TextKeys.caret(ClickGui.SEARCH_FIELD.key(), query);
				String before = shown.equals(query) ? query.substring(0, at) : shown;
				GuiDraw.fillSmooth(graphics, tx + GuiDraw.menuWidth(font, before) + 1f, fy + 3f, 1f, TOP_FIELD_H - 6f, SignatureLook.accent());
			}
		}
		rule(graphics, x, y + TOP_H - line(), w);
	}

	/** The search field's box and icon; returns where its text starts. */
	private static float searchField(StrayScreen screen, GuiGraphicsExtractor graphics, Font font, int mx, int my, float x, float y, float w, float h) {
		boolean focused = ClickGui.searchFocused();
		SignatureLook.field(graphics, x, y, w, h, hot(mx, my, x, y, w, h), focused);
		GuiDraw.icon(graphics, font, MenuFont.SEARCH, x + GAP, iconY(font, MenuFont.SEARCH, y, h), focused ? SignatureLook.SOFT : SignatureLook.FAINT);
		ClickGui.searchBox(x, y, w, h);
		screen.clickHit(x, y, w, h, ClickGui::focusSearch);
		return x + GAP + GuiDraw.iconWidth(font, MenuFont.SEARCH) + 4f;
	}

	/** Category icons (Material Symbols in Stray's icon font). */
	private static String icon(String id) {
		return switch (id) {
			case MenuItems.PINNED -> "\uE838";
			case "Dungeons" -> "\uEAB1";
			case "Slayer" -> "\uF889";
			case "Combat" -> "\uE9E0";
			case "Mining" -> "\uEAD5";
			case "Farming" -> "\uEA79";
			case "Foraging" -> "\uEA99";
			case "World" -> "\uE80B";
			case "ESP" -> "\uE8F4";
			case "Mobs" -> "\uE91D";
			case "HUD" -> "\uE871";
			case "Chat" -> "\uE0B7";
			case "Menus" -> "\uE1A1";
			case "Player" -> "\uE7FD";
			case "Keys" -> "\uE312";
			case MenuItems.CONFIGS -> "\uE2C7";
			case "Client" -> "\uE8B8";
			default -> "\uE5C3";
		};
	}

	/** Pinned, a divider, then every category. */
	private static final List<String> RAIL_IDS = Stream.concat(Stream.of(MenuItems.PINNED), Arrays.stream(ClickGui.ORDER)).toList();

	/**
	 * The categories as icons, the accent marker gliding to the picked one. Hovering one shows
	 * its name in a tag beside the rail.
	 */
	private static void rail(StrayScreen screen, GuiGraphicsExtractor graphics, Font font, int mx, int my, float x, float y, float h) {
		// Pinned sits in the header band, its divider on the header's line; the categories follow,
		// rows of the density's height (less when the window is short).
		float below = y + HEAD_H + RAIL_TOP;
		float rowH = Math.min(RAIL_ROW, (float) Math.floor((y + h - GAP - below) / Math.max(1, RAIL_IDS.size() - 1)));
		boolean searching = searching();
		int picked = RAIL_IDS.indexOf(category);
		float targetY = rowMid(y, picked, rowH) - y;
		railY = Float.isNaN(railY) || still() ? targetY : SignatureLook.exp(railY, targetY, 20f, dt);
		float markMid = y + railY;
		float size = Math.min(RAIL_W - 6f, Math.min(rowH, HEAD_H) - 4f);
		float markX = x + (RAIL_W - size) / 2f;
		if (picked >= 0 && !searching) {
			GuiDraw.roundedFine(graphics, markX, markMid - size / 2f, size, size, SignatureLook.CONTROL_R, SignatureLook.PICKED);
			GuiDraw.roundedFine(graphics, x + 1f, markMid - size / 2f + 2f, 1.5f, size - 4f, 0.75f, SignatureLook.accent());
		}
		rule(graphics, x, y + HEAD_H - line(), RAIL_W - line());
		String tag = null;
		float tagMid = 0f;
		for (int i = 0; i < RAIL_IDS.size(); i++) {
			String id = RAIL_IDS.get(i);
			float band = i == 0 ? HEAD_H : rowH;
			float ry = rowMid(y, i, rowH) - band / 2f;
			boolean on = i == picked && !searching;
			boolean rowHot = hot(mx, my, x, ry, RAIL_W, band);
			float hover = hover("rail:" + id, rowHot);
			int ink = on ? SignatureLook.accent() : Anim.mix(SignatureLook.FAINT, SignatureLook.TEXT, hover);
			String glyph = icon(id);
			float gw = GuiDraw.iconWidth(font, glyph);
			GuiDraw.icon(graphics, font, glyph, x + (RAIL_W - gw) / 2f, iconY(font, glyph, ry, band), ink);
			screen.clickHit(x, ry, RAIL_W, band, () -> pickCategory(id));
			if (rowHot) {
				tag = MenuItems.label(id);
				tagMid = ry + band / 2f;
			}
		}
		GuiDraw.fillSmooth(graphics, x + RAIL_W - line(), y, line(), h, SignatureLook.LINE);
		if (tag != null) {
			float tx = x + RAIL_W + 4f;
			float ty = tagMid - FIELD_H / 2f;
			SignatureLook.control(graphics, tx, ty, GuiDraw.menuWidth(font, tag) + PAD, FIELD_H, false, false);
			GuiDraw.menu(graphics, font, tag, tx + PAD / 2f, menuY(font, ty, FIELD_H), SignatureLook.TEXT);
		}
	}

	/** The middle of a rail row: Pinned in the header band, the rest below the divider. */
	private static float rowMid(float y, int i, float rowH) {
		return i <= 0 ? y + HEAD_H / 2f : y + HEAD_H + RAIL_TOP + (i - 1) * rowH + rowH / 2f;
	}

	/** The category's features: a big title and the rows. */
	private static void list(StrayScreen screen, GuiGraphicsExtractor graphics, Font font, int mx, int my, List<MenuItems.Item> items, float x, float y, float w, float h) {
		float base = GuiDraw.alphaScale;
		float since = seconds(categoryAt);
		float headT = still() ? 1f : SignatureLook.ease(since / ROW_S);
		GuiDraw.alphaScale = base * headT;
		String title = searching() ? "Results" : MenuItems.label(category);
		float countRoom = 0f;
		if (configs() && !ConfigStore.list().isEmpty()) {
			String count = ConfigStore.list().size() + " saved";
			countRoom = GuiDraw.smallWidth(font, count) + GAP;
			GuiDraw.small(graphics, font, count, x + w - EDGE - GuiDraw.smallWidth(font, count), smallY(font, y, HEAD_H), SignatureLook.FAINT);
		}
		String shownTitle = GuiDraw.ellipsize(font, title, w - EDGE * 2f - countRoom, false);
		GuiDraw.title(graphics, font, shownTitle, x + EDGE - (1f - headT) * 6f, titleY(font, y, HEAD_H), SignatureLook.TEXT);
		GuiDraw.alphaScale = base;

		float top = y + HEAD_H;
		float bottom = y + h;
		if ("Mobs".equals(category) && !searching()) {
			float fx = x + GAP;
			float fw = w - GAP * 2f;
			float fy = top + GAP;
			textField(graphics, font, mx, my, fx, fy, fw, ClickGui.mobSearchFocused(), ClickGui.MOB_SEARCH_FIELD, ClickGui.mobQuery(), "Find mobs");
			ClickGui.mobSearchBox(fx, fy, fw, FIELD_H);
			screen.clickHit(fx, fy, fw, FIELD_H, ClickGui::focusMobSearch);
			top = fy + FIELD_H + GAP;
		} else {
			ClickGui.mobSearchBox(0, 0, 0, 0);
		}
		if (configs()) {
			top = configField(screen, graphics, font, mx, my, x, top, w);
			bottom = configFooter(screen, graphics, font, mx, my, x, bottom, w);
		} else {
			ClickGui.configBox(0, 0, 0, 0);
		}
		float viewH = bottom - top;
		set(listBox, x, top, w, viewH);
		float stride = CARD_H + CARD_GAP;
		// The same 8 above the first card and below the last.
		float content = items.isEmpty() ? 0f : items.size() * stride - CARD_GAP + GAP * 2f;
		listScroll = Mth.clamp(listScroll, 0f, Math.max(0f, content - viewH));
		listView = glide(listView, listScroll);
		rule(graphics, x, top - line(), w - line());
		boolean clip = GuiDraw.scissor(graphics, x, top, w, viewH);
		int mark = screen.clickHitMark();
		float cardX = x + GAP;
		float cardW = w - GAP * 2f - (content > viewH ? 4f : 0f);
		for (int i = 0; i < items.size(); i++) {
			MenuItems.Item item = items.get(i);
			float ry = top + GAP + i * stride - listView;
			if (ry + CARD_H < top || ry > top + viewH) {
				continue;
			}
			// Rows come in one after another when the category changes.
			float rowT = still() ? 1f : SignatureLook.ease((since - i * ROW_STAGGER) / ROW_S);
			if (rowT <= 0.001f) {
				continue;
			}
			GuiDraw.alphaScale = base * rowT;
			float shift = (1f - rowT) * 8f;
			boolean chosen = item.mod() != null && item.mod().name().equals(selected)
				|| selectedConfig != null && item.key().equals(MenuItems.CONFIG_PREFIX + selectedConfig);
			boolean rowHot = hot(mx, my, cardX, ry, cardW, CARD_H) && hot(mx, my, x, top, w, viewH);
			float hover = hover("row:" + item.key(), rowHot);
			float cx = cardX + shift;
			float r = SignatureLook.CONTROL_R;
			float[] box = GuiDraw.snap(graphics, cx, ry, cardW, CARD_H);
			GuiDraw.roundedFine(graphics, box[0], box[1], box[2], box[3], r, chosen ? SignatureLook.PICKED : Anim.mix(SignatureLook.RAISED, SignatureLook.PICKED, hover));
			GuiDraw.hairline(graphics, box[0], box[1], box[2], box[3], r, chosen ? SignatureLook.accent() : Anim.mix(SignatureLook.LINE, SignatureLook.LINE_HOT, hover));
			float inner = 8f;
			float right = cx + cardW - inner;
			if (item.on() != null) {
				float tx = right - SWITCH_W;
				SignatureLook.toggle(graphics, tx, ry + (CARD_H - SWITCH_H) / 2f, SWITCH_W, SWITCH_H, SignatureLook.spring("row:" + item.key(), item.on()));
				right = tx - GAP;
			} else if (item.chip() != null && !item.chip().isEmpty()) {
				String chip = item.chip();
				float cw = GuiDraw.smallWidth(font, chip);
				GuiDraw.small(graphics, font, chip, right - cw, smallY(font, ry, CARD_H), SignatureLook.MUTED);
				right -= cw + GAP;
			}
			// The pin star: shown on hover, and always (in the accent) once pinned.
			String pinName = item.key().startsWith("mod:") ? item.key().substring(4) : null;
			boolean pinned = MenuItems.pinned(pinName);
			float starW = 0f;
			if (pinName != null && (pinned || hover > 0.01f)) {
				String star = icon(MenuItems.PINNED);
				starW = GuiDraw.iconWidth(font, star);
				float sx = right - starW;
				boolean starHot = hot(mx, my, sx - 2f, ry, starW + 4f, CARD_H);
				int starInk = pinned ? SignatureLook.accent() : Anim.fade(starHot ? SignatureLook.TEXT : SignatureLook.FAINT, hover);
				GuiDraw.icon(graphics, font, star, sx, iconY(font, star, ry, CARD_H), starInk);
				right = sx - 4f;
			}
			float lx = cx + inner;
			if ("loaded".equals(item.chip()) && item.key().startsWith(MenuItems.CONFIG_PREFIX)) {
				float dot = 4f;
				GuiDraw.roundedFine(graphics, lx, ry + (CARD_H - dot) / 2f, dot, dot, dot / 2f, SignatureLook.accent());
				lx += dot + GAP / 2f;
			}
			String label = GuiDraw.ellipsize(font, item.label(), right - lx, false);
			GuiDraw.menu(graphics, font, label, lx, menuY(font, ry, CARD_H), chosen || item.on() == Boolean.TRUE ? SignatureLook.TEXT : SignatureLook.SOFT);
			rowHits.add(new RowHit(item, cardX, ry, cardW, CARD_H));
			screen.clickHit(cardX, ry, cardW, CARD_H, () -> clickRow(item, SignatureMenu::select));
			if (item.on() != null && item.left() != null) {
				screen.clickHit(cardX + cardW - inner - SWITCH_W - 4f, ry, inner + SWITCH_W + 4f, CARD_H, item.left());
			}
			if (starW > 0f) {
				float sx = right + 4f;
				screen.clickHit(sx - 2f, ry, starW + 4f, CARD_H, () -> MenuItems.togglePin(pinName));
			}
		}
		GuiDraw.alphaScale = base;
		screen.clickClipHits(mark, x, top, w, viewH);
		unclip(graphics, clip);
		if (items.isEmpty()) {
			String empty = searching() ? "Nothing matches" : MenuItems.PINNED.equals(category) ? "Hover a feature, click its star"
				: configs() ? "Name your setup above and save it" : "Nothing here";
			GuiDraw.menu(graphics, font, GuiDraw.ellipsize(font, empty, w - EDGE * 2f, false), x + EDGE, menuY(font, top + GAP, CARD_H), SignatureLook.FAINT);
		}
		scrollbar(graphics, x + w - 4f, top, viewH, content, listView);
		GuiDraw.fillSmooth(graphics, x + w - line(), y, line(), h, SignatureLook.LINE);
	}

	/** The picked feature: where it lives, its name and switch, what it does, its settings. */
	private static void settings(StrayScreen screen, GuiGraphicsExtractor graphics, Font font, int mx, int my, float x, float y, float w, float h) {
		set(setBox, x, y, w, h);
		if (configs()) {
			configSettings(screen, graphics, font, mx, my, x, y, w, h);
			return;
		}
		ClickGui.Mod mod = find(selected);
		if (mod == null) {
			String hint = searching() ? "Pick a result to see its settings" : "Pick a feature to see its settings";
			centered(graphics, font, hint, x, y, w, h, SignatureLook.FAINT);
			return;
		}
		float base = GuiDraw.alphaScale;
		float pickT = still() ? 1f : SignatureLook.ease(seconds(pickedAt) / PICK_S);
		GuiDraw.alphaScale = base * pickT;
		float ix = x + PAD + (1f - pickT) * 6f;
		float iw = w - PAD * 2f;
		float sy = y;
		if (!floating) {
			// One header row, the list header's height: the name, and the pin star on the right.
			float starW = GuiDraw.iconWidth(font, icon(MenuItems.PINNED));
			float starX = x + w - PAD - starW;
			star(graphics, font, mx, my, mod.name(), starX, starW, y, HEAD_H, y, HEAD_H);
			screen.clickHit(starX - 3f, y, starW + 6f, HEAD_H, () -> MenuItems.togglePin(mod.name()));
			String name = GuiDraw.ellipsize(font, ClickGui.display(mod.name()), iw - starW - GAP, false);
			GuiDraw.title(graphics, font, name, ix, titleY(font, y, HEAD_H), SignatureLook.TEXT);
			sy = y + HEAD_H;
			rule(graphics, x, sy - line(), w);
		}
		sy = wrap(graphics, font, ClickGui.description(mod), ix, sy + GAP, iw, 3);
		if (sy > (floating ? y : y + HEAD_H) + GAP) {
			sy += GAP;
		}
		float viewH = y + h - GAP - sy;
		if (!ClickGui.moduleHasSettings(mod)) {
			GuiDraw.menu(graphics, font, "No settings for this feature", ix, menuY(font, sy, ROW), SignatureLook.FAINT);
			GuiDraw.alphaScale = base;
			return;
		}
		// The estimate leaves out open dropdowns: what was really drawn last frame counts too.
		float content = Math.max(ClickGui.moduleSettingsHeight(screen, mod), drawnHeight.getOrDefault(mod.name(), 0f));
		setScroll = Mth.clamp(setScroll, 0f, Math.max(0f, content - viewH));
		setView = glide(setView, setScroll);
		setBox[1] = sy;
		setBox[3] = viewH;
		boolean clip = GuiDraw.scissor(graphics, x + 1f, sy, w - 2f, viewH);
		int mark = screen.clickHitMark();
		try {
			float top = sy - setView;
			ClickGui.drawModuleSettings(screen, graphics, font, mx, my, mod, ix, top, iw - (content > viewH ? GAP : 0f));
			drawnHeight.put(mod.name(), screen.clickHitsBottom(mark, top) - top);
		} finally {
			screen.clickClipHits(mark, x + 1f, sy, w - 2f, viewH);
			unclip(graphics, clip);
			GuiDraw.alphaScale = base;
		}
		scrollbar(graphics, x + w - 4f, sy, viewH, content, setView);
	}

	/** The raised strip that closes a window at the bottom, its outer corners rounded like the window's. */
	private static void chin(GuiGraphicsExtractor graphics, float x, float y, float w) {
		float r = SignatureLook.WINDOW_R;
		boolean clip = GuiDraw.scissor(graphics, x, y, w, CHIN_H);
		GuiDraw.roundedFine(graphics, x, y - r, w, CHIN_H + r, r, SignatureLook.glassFill(SignatureLook.RAISED));
		unclip(graphics, clip);
		rule(graphics, x, y, w);
	}

	// ------------------------------------------------------------------ configs

	private static String selectedConfig;
	private static String deleteArmed;
	private static long deleteArmedAt;
	private static final DateTimeFormatter CLOCK = DateTimeFormatter.ofPattern("HH:mm");

	private static boolean configs() {
		return MenuItems.CONFIGS.equals(category) && !searching();
	}

	/** Picks a saved config (its actions show on the right). Null does nothing. */
	static void selectConfig(String name) {
		if (name == null || name.equals(selectedConfig)) {
			return;
		}
		selectedConfig = name;
		deleteArmed = null;
		setScroll = 0f;
		setView = 0f;
		pickedAt = System.nanoTime();
	}

	/** The name field and its Save (or Rename) button above the list; returns where the list starts. */
	private static float configField(StrayScreen screen, GuiGraphicsExtractor graphics, Font font, int mx, int my, float x, float top, float w) {
		float fy = top + GAP;
		boolean renaming = ClickGui.configRenaming() != null;
		String action = renaming ? "Rename" : "Save";
		float bw = GuiDraw.menuWidth(font, action) + GAP * 2f;
		float bx = x + w - GAP - bw;
		float fx = x + GAP;
		float fw = bx - GAP / 2f - fx;
		textField(graphics, font, mx, my, fx, fy, fw, ClickGui.configFocused(), ClickGui.CONFIG_FIELD, ClickGui.configName(), renaming ? "New name" : "New config name");
		screen.clickHit(fx, fy, fw, FIELD_H, ClickGui::focusConfig);
		button(screen, graphics, font, mx, my, bx, fy, bw, FIELD_H, action, true, () -> selectConfig(ClickGui.commitConfig()));
		ClickGui.configBox(fx, fy, bx + bw - fx, FIELD_H);
		return fy + FIELD_H + GAP;
	}

	/** Import and Folder along the bottom of the list; returns where the list ends. */
	private static float configFooter(StrayScreen screen, GuiGraphicsExtractor graphics, Font font, int mx, int my, float x, float bottom, float w) {
		float barH = GAP + FIELD_H + GAP;
		float by = bottom - barH;
		rule(graphics, x, by, w - line());
		float bw = (w - GAP * 2f - GAP / 2f) / 2f;
		button(screen, graphics, font, mx, my, x + GAP, by + GAP, bw, FIELD_H, "Import", false, () -> {
			String error = ConfigStore.importClipboard();
			report(error, "Imported from the clipboard");
			if (error == null && !ConfigStore.list().isEmpty()) {
				selectConfig(ConfigStore.list().get(0).name());
			}
		});
		button(screen, graphics, font, mx, my, x + GAP + bw + GAP / 2f, by + GAP, bw, FIELD_H, "Folder", false, ConfigStore::openFolder);
		return by;
	}

	/** A small button: raised, its label centred; {@code main} gives it the accent edge. */
	private static void button(StrayScreen screen, GuiGraphicsExtractor graphics, Font font, int mx, int my, float x, float y, float w, float h, String label, boolean main, Runnable click) {
		boolean over = hot(mx, my, x, y, w, h);
		SignatureLook.control(graphics, x, y, w, h, over, main);
		centered(graphics, font, label, x, y, w, h, SignatureLook.TEXT);
		screen.clickHit(x, y, w, h, click);
	}

	/** A {@link #button} as wide as its label needs; returns where the next one goes. */
	private static float configButton(StrayScreen screen, GuiGraphicsExtractor graphics, Font font, int mx, int my, float x, float y, String label, boolean main, Runnable click) {
		float w = GuiDraw.menuWidth(font, label) + GAP * 2f;
		button(screen, graphics, font, mx, my, x, y, w, FIELD_H, label, main, click);
		return x + (w + GAP / 2f);
	}

	private static void report(String error, String done) {
		ClickGui.note(error == null ? done : error, error != null);
	}

	/** The picked config: when it was saved, Load / Save over / Copy, what loading changes, and managing it. */
	private static void configSettings(StrayScreen screen, GuiGraphicsExtractor graphics, Font font, int mx, int my, float x, float y, float w, float h) {
		ConfigStore.Entry entry = ConfigStore.find(selectedConfig);
		if (entry == null) {
			centered(graphics, font, "Save your current setup to start", x, y, w, h, SignatureLook.FAINT);
			return;
		}
		float base = GuiDraw.alphaScale;
		float pickT = still() ? 1f : SignatureLook.ease(seconds(pickedAt) / PICK_S);
		GuiDraw.alphaScale = base * pickT;
		float ix = x + PAD + (1f - pickT) * 6f;
		float iw = w - PAD * 2f;
		String name = entry.name();
		GuiDraw.title(graphics, font, GuiDraw.ellipsize(font, name, iw, false), ix, titleY(font, y, HEAD_H), SignatureLook.TEXT);
		float sy = y + HEAD_H;
		rule(graphics, x, sy - line(), w);
		float viewH = y + h - GAP - sy;
		setBox[1] = sy;
		setBox[3] = viewH;
		float content = drawnHeight.getOrDefault(MenuItems.CONFIG_PREFIX, viewH);
		setScroll = Mth.clamp(setScroll, 0f, Math.max(0f, content - viewH));
		setView = glide(setView, setScroll);
		boolean clip = GuiDraw.scissor(graphics, x + 1f, sy, w - 2f, viewH);
		int mark = screen.clickHitMark();
		float top = sy - setView;
		try {
			float cy = top + GAP;
			String when = entry.saved() <= 0L ? "" : "Saved " + MenuItems.day(entry.saved()) + " at "
				+ CLOCK.format(Instant.ofEpochMilli(entry.saved()).atZone(ZoneId.systemDefault())) + ". ";
			String about = when + entry.featuresOn() + (entry.featuresOn() == 1 ? " feature on" : " features on")
				+ (entry.accent() != 0 ? ", accent #" + String.format(Locale.ROOT, "%06X", entry.accent() & 0xFFFFFF) + "." : ".");
			cy = wrap(graphics, font, about, ix, cy, iw, 3) + GAP;

			float bx = configButton(screen, graphics, font, mx, my, ix, cy, "Load", true, () -> report(ConfigStore.load(name), "Loaded " + name));
			bx = configButton(screen, graphics, font, mx, my, bx, cy, "Save over", false, () -> report(ConfigStore.save(name), "Saved your current setup over " + name));
			configButton(screen, graphics, font, mx, my, bx, cy, "Copy", false, () -> {
				String text = ConfigStore.export(name);
				if (text != null) {
					Minecraft.getInstance().keyboardHandler.setClipboard(text);
				}
				ClickGui.note(text == null ? "Couldn't read " + name : "Copied, paste it to share", text == null);
			});
			cy += FIELD_H;
			String note = ClickGui.configNote();
			if (!note.isEmpty()) {
				cy += GAP / 2f;
				GuiDraw.small(graphics, font, GuiDraw.ellipsize(font, note, iw, false), ix, smallY(font, cy, FIELD_H), ClickGui.configNoteBad() ? 0xFFE5484D : SignatureLook.MUTED);
				cy += FIELD_H;
			}
			cy += GAP;

			StrayConfig config = StrayConfig.get();
			cy = section(graphics, font, ix, cy, "When loading");
			cy = screen.clickToggle(graphics, font, ix, cy, iw, "Features and colours", true, () -> ClickGui.note("Features and colours always load", false));
			cy = screen.clickToggle(graphics, font, ix, cy, iw, "HUD positions", config.configLoadHud, () -> {
				StrayConfig.get().configLoadHud = !StrayConfig.get().configLoadHud;
				StrayConfig.get().save();
			});
			cy = screen.clickToggle(graphics, font, ix, cy, iw, "Key binds", config.configLoadBinds, () -> {
				StrayConfig.get().configLoadBinds = !StrayConfig.get().configLoadBinds;
				StrayConfig.get().save();
			});
			cy = screen.clickToggle(graphics, font, ix, cy, iw, "Pinned features", config.configLoadPins, () -> {
				StrayConfig.get().configLoadPins = !StrayConfig.get().configLoadPins;
				StrayConfig.get().save();
			});
			cy += GAP;
			cy = section(graphics, font, ix, cy, "Manage");
			cy = screen.clickAction(graphics, font, ix, cy, iw, "Rename", () -> ClickGui.startRename(name));
			cy = screen.clickAction(graphics, font, ix, cy, iw, "Duplicate", () -> {
				String copy = ConfigStore.duplicate(name);
				ClickGui.note(copy == null ? "Couldn't copy " + name : "Made " + copy, copy == null);
				selectConfig(copy);
			});
			screen.clickAction(graphics, font, ix, cy, iw, deleteArmed(name) ? "Click again to delete" : "Delete", () -> {
				if (deleteArmed(name)) {
					boolean gone = ConfigStore.delete(name);
					ClickGui.note(gone ? "Deleted " + name : "Couldn't delete " + name, !gone);
					deleteArmed = null;
					selectedConfig = null;
				} else {
					deleteArmed = name;
					deleteArmedAt = System.currentTimeMillis();
				}
			});
			drawnHeight.put(MenuItems.CONFIG_PREFIX, screen.clickHitsBottom(mark, top) - top + GAP);
		} finally {
			screen.clickClipHits(mark, x + 1f, sy, w - 2f, viewH);
			unclip(graphics, clip);
			GuiDraw.alphaScale = base;
		}
		scrollbar(graphics, x + w - 4f, sy, viewH, content, setView);
	}

	/** Delete was clicked once, just now. */
	private static boolean deleteArmed(String name) {
		return name.equals(deleteArmed) && System.currentTimeMillis() - deleteArmedAt < 3000L;
	}

	/** A small faint heading over a group of settings; returns the y under it. */
	private static float section(GuiGraphicsExtractor graphics, Font font, float x, float y, String label) {
		GuiDraw.small(graphics, font, label, x, smallY(font, y, FIELD_H), SignatureLook.FAINT);
		return y + FIELD_H;
	}

	// ------------------------------------------------------------------ text placement

	/** The y for body text centred in a box. */
	private static float menuY(Font font, float y, float h) {
		return TextMetrics.centered(font, MenuFont.shadow("H"), y, h);
	}

	private static float smallY(Font font, float y, float h) {
		return TextMetrics.centered(font, MenuFont.shadowSmall("H"), y, h);
	}

	private static float titleY(Font font, float y, float h) {
		return TextMetrics.centered(font, MenuFont.shadowTitle("H"), y, h);
	}

	/** Icons are drawn half a unit lower by {@link GuiDraw#icon}; this undoes that. */
	private static float iconY(Font font, String glyph, float y, float h) {
		return TextMetrics.centered(font, MenuFont.icon(glyph), y, h) - 0.5f;
	}

	// ------------------------------------------------------------------ pieces

	/** A text field: its hint while empty and unfocused, a blinking caret while focused. */
	private static void textField(GuiGraphicsExtractor graphics, Font font, int mx, int my, float x, float y, float w, boolean focused, TextKeys.Field field, String text, String hint) {
		SignatureLook.field(graphics, x, y, w, FIELD_H, hot(mx, my, x, y, w, FIELD_H), focused);
		boolean empty = text.isEmpty() && !focused;
		String shown = empty ? hint : focused && (System.currentTimeMillis() / 500L) % 2L == 0L ? TextKeys.withCaret(field, text) : text;
		GuiDraw.menu(graphics, font, GuiDraw.ellipsize(font, shown, w - GAP * 2f, false), x + GAP, menuY(font, y, FIELD_H), empty ? SignatureLook.FAINT : SignatureLook.TEXT);
	}

	/** Body text in the middle of a box. */
	private static void centered(GuiGraphicsExtractor graphics, Font font, String text, float x, float y, float w, float h, int color) {
		GuiDraw.menu(graphics, font, text, x + (w - GuiDraw.menuWidth(font, text)) / 2f, menuY(font, y, h), color);
	}

	/** The pin star of a feature, in the accent once pinned; {@code hotY} and {@code hotH} are its bar. */
	private static void star(GuiGraphicsExtractor graphics, Font font, int mx, int my, String mod, float x, float w, float y, float h, float hotY, float hotH) {
		String star = icon(MenuItems.PINNED);
		boolean starHot = hot(mx, my, x - 3f, hotY, w + 6f, hotH);
		GuiDraw.icon(graphics, font, star, x, iconY(font, star, y, h), MenuItems.pinned(mod) ? SignatureLook.accent() : starHot ? SignatureLook.TEXT : SignatureLook.FAINT);
	}

	/** A hairline across. */
	private static void rule(GuiGraphicsExtractor graphics, float x, float y, float w) {
		GuiDraw.fillSmooth(graphics, x, y, w, line(), SignatureLook.LINE);
	}

	private static void unclip(GuiGraphicsExtractor graphics, boolean clip) {
		if (clip) {
			GuiDraw.disableScissor(graphics);
		}
	}

	private static void set(float[] box, float x, float y, float w, float h) {
		box[0] = x;
		box[1] = y;
		box[2] = w;
		box[3] = h;
	}

	/** Wraps text into at most {@code lines} lines; returns the y under it. */
	private static float wrap(GuiGraphicsExtractor graphics, Font font, String text, float x, float y, float w, int lines) {
		if (text == null || text.isBlank()) {
			return y;
		}
		List<String> out = new ArrayList<>();
		String line = "";
		for (String word : text.split(" ")) {
			String next = line.isEmpty() ? word : line + " " + word;
			if (!line.isEmpty() && GuiDraw.menuWidth(font, next) > w) {
				out.add(line);
				next = word;
			}
			line = next;
		}
		if (!line.isEmpty()) {
			out.add(line);
		}
		for (int i = 0; i < out.size() && i < lines; i++) {
			String shown = i == lines - 1 && out.size() > lines ? GuiDraw.ellipsize(font, out.get(i) + " ...", w, false) : out.get(i);
			GuiDraw.menu(graphics, font, shown, x, menuY(font, y, 12f), SignatureLook.MUTED);
			y += 12f;
		}
		return y;
	}

	private static void scrollbar(GuiGraphicsExtractor graphics, float x, float y, float h, float content, float scroll) {
		if (content <= h + 0.5f) {
			return;
		}
		float thumb = Math.max(16f, h * h / content);
		float ty = y + (h - thumb) * (scroll / (content - h));
		GuiDraw.roundedFine(graphics, x, ty, 2f, thumb, 1f, SignatureLook.LINE_HOT);
	}

	/** One screen pixel in menu units: the hairlines. */
	private static float line() {
		return GuiDraw.pixel() / unit;
	}

	/** A hover that fades in and out instead of switching. */
	private static float hover(String key, boolean on) {
		float now = hovers.getOrDefault(key, 0f);
		float next = still() ? (on ? 1f : 0f) : SignatureLook.exp(now, on ? 1f : 0f, 16f, dt);
		if (next <= 0.001f) {
			hovers.remove(key);
		} else {
			hovers.put(key, next);
		}
		return next;
	}

	/** A scroll offset easing to its target, the same at any frame rate. */
	private static float glide(float view, float target) {
		if (still() || Math.abs(target - view) < 0.05f) {
			return target;
		}
		return view + (target - view) * (1f - (float) Math.exp(-18f * dt));
	}

	/** Reduce motion (Look): everything jumps straight to where it ends. */
	private static boolean still() {
		return ExMotion.reduced();
	}

	/** From {@code since} to this frame. */
	private static float seconds(long since) {
		return (lastFrame - since) / 1.0e9f;
	}

	private static boolean hot(double mx, double my, float[] box) {
		return hot(mx, my, box[0], box[1], box[2], box[3]);
	}

	private static boolean hot(double mx, double my, float x, float y, float w, float h) {
		return mx >= x && mx < x + w && my >= y && my < y + h;
	}

	// ------------------------------------------------------------------ state

	private static boolean searching() {
		return !ClickGui.filterText().isBlank();
	}

	private static void pickCategory(String id) {
		if (searching()) {
			ClickGui.clearSearch();
		}
		if (id.equals(category)) {
			return;
		}
		if ("Mobs".equals(category)) {
			ClickGui.blurMobSearch();
		}
		if (configs()) {
			ClickGui.blurConfig();
		}
		category = id;
		listScroll = 0f;
		listView = 0f;
		categoryAt = System.nanoTime();
	}

	/**
	 * Left click a row: a feature switches on or off (one you hold, or with no switch, opens its
	 * settings instead); loose items (key binds, actions, mobs) do their thing. Right click
	 * opens a feature's settings.
	 */
	private static void clickRow(MenuItems.Item item, Consumer<String> open) {
		ClickGui.Mod mod = item.mod();
		if (item.left() != null && (mod == null || item.on() != null && !mod.hold())) {
			item.left().run();
		} else if (mod != null) {
			open.accept(mod.name());
		}
	}

	private static void select(String name) {
		if (name == null || name.equals(selected)) {
			return;
		}
		selected = name;
		setScroll = 0f;
		setView = 0f;
		pickedAt = System.nanoTime();
	}

	private static void keepSelection(List<MenuItems.Item> items) {
		if (configs() && ConfigStore.find(selectedConfig) == null) {
			List<ConfigStore.Entry> saved = ConfigStore.list();
			selectedConfig = null;
			if (!saved.isEmpty()) {
				selectConfig(saved.get(0).name());
			}
		}
		String first = null;
		for (MenuItems.Item item : items) {
			if (item.mod() != null && item.mod().name().equals(selected)) {
				return;
			}
			if (item.mod() != null && first == null) {
				first = item.mod().name();
			}
		}
		if (first == null) {
			selected = null;
		} else {
			select(first);
		}
	}

	private static ClickGui.Mod find(String name) {
		for (ClickGui.Mod mod : ClickGui.modules()) {
			if (mod.name().equals(name)) {
				return mod;
			}
		}
		return null;
	}

	/** A press nothing else took (menu units): on the top bar it starts moving the window. */
	static boolean press(double x, double y) {
		float mx = (float) x;
		float my = (float) y;
		if (listLayout() || closingAt != 0L || !hot(mx, my, bar)) {
			return false;
		}
		moveKind = MOVE_WINDOW;
		grabX = mx - offX;
		grabY = my - offY;
		return true;
	}

	/** The mouse moved with the button down (menu units): moves what a press picked up. */
	static boolean drag(double x, double y) {
		float mx = (float) x;
		float my = (float) y;
		switch (moveKind) {
			case MOVE_WINDOW -> {
				offX = mx - grabX;
				offY = my - grabY;
			}
			case MOVE_PANEL -> {
				int[] at = panelState(movingPanel);
				at[0] = Math.round(mx - grabX);
				at[1] = Math.round(my - grabY);
			}
			case MOVE_FLOAT -> {
				winX = Math.round(mx - grabX);
				winY = Math.round(my - grabY);
			}
			default -> {
				return false;
			}
		}
		return true;
	}

	static void release() {
		moveKind = MOVE_NONE;
		movingPanel = null;
	}

	/** Double click on the top bar: back to the middle. */
	static void center() {
		offX = 0f;
		offY = 0f;
	}

	static boolean scroll(double x, double y, double wheel) {
		if (wheel == 0) {
			return false;
		}
		float step = (float) wheel * ROW * 2f;
		if (listLayout()) {
			if (floatOpen && hot(x, y, winBox)) {
				if (hot(x, y, setBox)) {
					setScroll = Math.max(0f, setScroll - step);
				}
				return true;
			}
			String id = panelAt(x, y);
			if (id != null) {
				panelScroll.put(id, Math.max(0f, panelScroll.getOrDefault(id, 0f) - step));
			}
			return id != null;
		}
		if (hot(x, y, listBox)) {
			listScroll = Math.max(0f, listScroll - step);
			return true;
		}
		if (hot(x, y, setBox)) {
			setScroll = Math.max(0f, setScroll - step);
			return true;
		}
		return false;
	}

	/** Right click on a row opens its settings on the right. */
	static void rightClick(double x, double y) {
		if (listLayout()) {
			listRightClick(x, y);
			return;
		}
		for (RowHit hit : rowHits) {
			if (hit.item.mod() != null && hot(x, y, hit.x, hit.y, hit.w, hit.h)) {
				select(hit.item.mod().name());
				return;
			}
		}
	}

	// ------------------------------------------------------------------ list layout

	// NoammAddons' click GUI (CategoryPanel) in the Stray look: a panel per category, left click
	// switches a feature, right click opens its settings in a window that floats over the panels,
	// right click on a header folds the panel, headers drag. Search at the bottom.
	private static final float PANEL_W = 118f;
	/** A panel's header under its accent line: with the line, as tall as a feature row (Density). */
	private static float PANEL_HEAD = 16f;
	private static final float PANEL_MAX = 300f;
	private static final float PANEL_GAP = 8f;
	private static final float WIN_W = 280f;
	private static final float WIN_H = 300f;
	private static final float BAR_H = 20f;
	private static final float SEARCH_BAR_W = 200f;
	private static final float SEARCH_BAR_H = 18f;
	/** Panels bottom to top: the last one is drawn over the others. */
	private static final List<String> panelOrder = new ArrayList<>();
	private static final Map<String, Float> panelScroll = new HashMap<>();
	/** Per panel as last drawn: x, y, w, h. */
	private static final Map<String, float[]> panelBox = new HashMap<>();
	private static boolean floatOpen;
	private static float winX = Float.NaN;
	private static float winY;
	private static final float[] winBox = new float[4];

	/** This frame's dim is already down, under the HUD. */
	private static boolean dimmed;
	/**
	 * Gnetum draws the HUD only every few frames and shows a saved picture of it in between. A dim
	 * in that picture comes on top of the menu's own, so the world would flicker darker.
	 */
	private static boolean hudCached = net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("gnetum");

	/** The world darkened behind the menu, unless {@link #dimUnderHud} already did it this frame. */
	private static void dim(GuiGraphicsExtractor graphics, float w, float h) {
		if (!dimmed) {
			GuiDraw.fill(graphics, 0, 0, w, h, listLayout() ? 0x60000000 : 0x8C000000);
		}
		dimmed = false;
	}

	/**
	 * With Glass on, the dim goes under Stray's HUD instead of over it: over it, the HUD's glass
	 * came out much darker than the menu's right next to it.
	 */
	public static void dimUnderHud(GuiGraphicsExtractor graphics) {
		dimmed = false;
		if (hudCached || SignatureLook.glass() <= 0f || !(Minecraft.getInstance().gui.screen() instanceof StrayScreen screen)) {
			return;
		}
		float was = GuiDraw.alphaScale;
		GuiDraw.alphaScale = screen == fadeScreen ? fade : 0f;
		dim(graphics, graphics.guiWidth(), graphics.guiHeight());
		GuiDraw.alphaScale = was;
		dimmed = true;
	}

	/** Look → Layout: 0 is the window, 1 the list of panels. */
	static boolean listLayout() {
		return StrayConfig.get().strayLayout == 1;
	}

	/** Pinned (when anything is), then every category but Configs (that one needs the window). */
	private static List<String> listIds(StrayScreen screen) {
		List<String> ids = new ArrayList<>();
		if (!MenuItems.items(screen, MenuItems.PINNED, "").isEmpty()) {
			ids.add(MenuItems.PINNED);
		}
		for (String id : ClickGui.ORDER) {
			if (!MenuItems.CONFIGS.equals(id)) {
				ids.add(id);
			}
		}
		return ids;
	}

	/** A panel's saved place: x, y and 1 when folded; made (x unset) when new. */
	private static int[] panelState(String id) {
		StrayConfig config = StrayConfig.get();
		if (config.strayListPanels == null) {
			config.strayListPanels = new HashMap<>();
		}
		return config.strayListPanels.computeIfAbsent(id, k -> new int[] {Integer.MIN_VALUE, 0, 0});
	}

	private static void drawList(StrayScreen screen, GuiGraphicsExtractor graphics, Font font, int mx, int my, float sw, float sh, float rise) {
		if (configs()) {
			// Configs needs the window layout; the panels leave it out.
			category = ClickGui.ORDER[0];
		}
		float rowH = 16f + 2f * SignatureLook.density();
		PANEL_HEAD = rowH - ACCENT_H;
		String query = ClickGui.filterText().trim().toLowerCase(Locale.ROOT);
		List<String> ids = listIds(screen);
		panelOrder.retainAll(ids);
		for (String id : ids) {
			if (!panelOrder.contains(id)) {
				panelOrder.add(id);
			}
		}
		Map<String, List<MenuItems.Item>> rows = new HashMap<>();
		for (String id : ids) {
			List<MenuItems.Item> items = new ArrayList<>();
			for (MenuItems.Item item : MenuItems.items(screen, id, "")) {
				if (query.isEmpty() || item.label().toLowerCase(Locale.ROOT).contains(query)) {
					items.add(item);
				}
			}
			rows.put(id, items);
		}
		placeNewPanels(ids, rows, rowH, sw);

		// The panel under the mouse, from last frame's boxes: only it (and only off the settings
		// window) shows hover.
		boolean overWin = floatOpen && hot(mx, my, winBox);
		String under = overWin ? null : panelAt(mx, my);
		panelBox.clear();
		for (String id : panelOrder) {
			List<MenuItems.Item> items = rows.get(id);
			if (!query.isEmpty() && items.isEmpty()) {
				continue;
			}
			int[] at = panelState(id);
			at[0] = Math.round(Mth.clamp(at[0], 0f, Math.max(0f, sw - PANEL_W)));
			at[1] = Math.round(Mth.clamp(at[1], 0f, Math.max(0f, sh - PANEL_HEAD - ACCENT_H)));
			boolean folded = at[2] == 1 && query.isEmpty();
			panel(screen, graphics, font, mx, my, id, items, at[0], at[1] + rise, rowH, id.equals(under), folded);
		}
		searchBar(screen, graphics, font, mx, my, sw, sh, rise);
		if (floatOpen) {
			floatWindow(screen, graphics, font, mx, my, sw, sh, rise);
		} else {
			winBox[2] = 0f;
			setBox[2] = 0f;
		}
	}

	/** New panels go into columns from the left, each under the last one in its column. */
	private static void placeNewPanels(List<String> ids, Map<String, List<MenuItems.Item>> rows, float rowH, float sw) {
		int cols = Math.max(1, (int) ((sw - PANEL_GAP) / (PANEL_W + PANEL_GAP)));
		float[] colY = new float[cols];
		Arrays.fill(colY, PANEL_GAP * 2f);
		for (int i = 0; i < ids.size(); i++) {
			int[] at = panelState(ids.get(i));
			float h = PANEL_HEAD + ACCENT_H + (at[2] == 1 ? 0f : Math.min(PANEL_MAX, rows.get(ids.get(i)).size() * rowH));
			int col = i % cols;
			if (at[0] == Integer.MIN_VALUE) {
				at[0] = Math.round(PANEL_GAP + col * (PANEL_W + PANEL_GAP));
				at[1] = Math.round(colY[col]);
			}
			colY[col] += h + PANEL_GAP;
		}
	}

	/** The topmost panel at this point (last frame's boxes), or null. */
	private static String panelAt(double x, double y) {
		for (int i = panelOrder.size() - 1; i >= 0; i--) {
			float[] box = panelBox.get(panelOrder.get(i));
			if (box != null && hot(x, y, box)) {
				return panelOrder.get(i);
			}
		}
		return null;
	}

	private static void panel(StrayScreen screen, GuiGraphicsExtractor graphics, Font font, int mx, int my, String id, List<MenuItems.Item> items,
		float x, float y, float rowH, boolean under, boolean folded) {
		var pose = graphics.pose();
		if (axisAligned(pose)) {
			x = (Math.round(pose.m20() + x * pose.m00()) - pose.m20()) / pose.m00();
			y = (Math.round(pose.m21() + y * pose.m11()) - pose.m21()) / pose.m11();
		}
		float head = ACCENT_H + PANEL_HEAD;
		float content = items.size() * rowH;
		float bodyH = folded ? 0f : Math.min(PANEL_MAX, content);
		float h = head + bodyH;
		float r = Math.min(SignatureLook.WINDOW_R, h / 2f);
		shell(graphics, x, y, PANEL_W, h, r, 12, 0x70);
		accentLine(graphics, x, y, PANEL_W, PANEL_HEAD);
		String title = GuiDraw.ellipsize(font, MenuItems.label(id), PANEL_W - PAD, false);
		centered(graphics, font, title, x, y + ACCENT_H, PANEL_W, PANEL_HEAD, SignatureLook.TEXT);
		// Left on the header picks the panel up (and brings it to the front).
		screen.clickHit(x, y, PANEL_W, head, () -> {
			moveKind = MOVE_PANEL;
			movingPanel = id;
			int[] at = panelState(id);
			grabX = (float) ClickGui.pointerX() - at[0];
			grabY = (float) ClickGui.pointerY() - at[1];
			panelOrder.remove(id);
			panelOrder.add(id);
		});
		if (bodyH > 0f) {
			float top = y + head;
			rule(graphics, x, top - line(), PANEL_W);
			float scroll = Mth.clamp(panelScroll.getOrDefault(id, 0f), 0f, Math.max(0f, content - bodyH));
			panelScroll.put(id, scroll);
			boolean clip = GuiDraw.scissor(graphics, x, top, PANEL_W, bodyH);
			int mark = screen.clickHitMark();
			for (int i = 0; i < items.size(); i++) {
				MenuItems.Item item = items.get(i);
				float ry = top + i * rowH - scroll;
				if (ry + rowH < top || ry > top + bodyH) {
					continue;
				}
				boolean on = item.on() == Boolean.TRUE;
				boolean rowHot = under && hot(mx, my, x, ry, PANEL_W, rowH) && hot(mx, my, x, top, PANEL_W, bodyH);
				float hover = hover("lrow:" + id + "/" + item.key(), rowHot);
				if (on) {
					GuiDraw.fillSmooth(graphics, x, ry, PANEL_W, rowH, (0x30 << 24) | (SignatureLook.accent() & 0xFFFFFF));
				}
				if (hover > 0.01f) {
					GuiDraw.fillSmooth(graphics, x, ry, PANEL_W, rowH, Math.round(0x10 * hover) << 24 | 0xFFFFFF);
				}
				String label = GuiDraw.ellipsize(font, item.label(), PANEL_W - PAD, false);
				int ink = on ? SignatureLook.TEXT : Anim.mix(SignatureLook.SOFT, SignatureLook.TEXT, hover);
				centered(graphics, font, label, x, ry, PANEL_W, rowH, ink);
				rowHits.add(new RowHit(item, x, ry, PANEL_W, rowH));
				screen.clickHit(x, ry, PANEL_W, rowH, () -> clickRow(item, SignatureMenu::openFloat));
			}
			screen.clickClipHits(mark, x, top, PANEL_W, bodyH);
			unclip(graphics, clip);
			scrollbar(graphics, x + PANEL_W - 4f, top, bodyH, content, scroll);
		}
		GuiDraw.hairline(graphics, x, y, PANEL_W, h, r, SignatureLook.LINE);
		panelBox.put(id, new float[] {x, y, PANEL_W, h});
	}

	/** Right click: on a header folds or unfolds that panel, on a feature opens its settings. */
	private static void listRightClick(double x, double y) {
		if (floatOpen && hot(x, y, winBox)) {
			return;
		}
		String id = panelAt(x, y);
		if (id == null) {
			return;
		}
		float[] box = panelBox.get(id);
		if (y < box[1] + ACCENT_H + PANEL_HEAD) {
			int[] at = panelState(id);
			at[2] = at[2] == 1 ? 0 : 1;
			return;
		}
		for (int i = rowHits.size() - 1; i >= 0; i--) {
			RowHit hit = rowHits.get(i);
			if (hit.item.mod() != null && hot(x, y, hit.x, hit.y, hit.w, hit.h) && hit.x == box[0]) {
				openFloat(hit.item.mod().name());
				return;
			}
		}
	}

	private static void openFloat(String name) {
		selected = null;
		select(name);
		floatOpen = true;
	}

	/** The search field in the middle at the bottom, Look on its left, the HUD editor on its right. */
	private static void searchBar(StrayScreen screen, GuiGraphicsExtractor graphics, Font font, int mx, int my, float sw, float sh, float rise) {
		float fw = Math.min(SEARCH_BAR_W, sw - (SEARCH_BAR_H + GAP) * 2f - GAP * 2f);
		float fh = SEARCH_BAR_H;
		float fx = Math.round((sw - fw) / 2f);
		float fy = Math.round(sh - fh - PANEL_GAP * 2f + rise);
		boolean focused = ClickGui.searchFocused();
		float tx = searchField(screen, graphics, font, mx, my, fx, fy, fw, fh);
		String query = ClickGui.filterText();
		if (query.isEmpty() && !focused) {
			GuiDraw.menu(graphics, font, GuiDraw.ellipsize(font, "Search features", fx + fw - GAP - tx, false), tx, menuY(font, fy, fh), SignatureLook.FAINT);
		} else {
			String shown = GuiDraw.ellipsize(font, query, fx + fw - 8f - tx, false);
			GuiDraw.menu(graphics, font, shown, tx, menuY(font, fy, fh), SignatureLook.TEXT);
			if (focused && (System.currentTimeMillis() / 500L) % 2L == 0L) {
				GuiDraw.fillSmooth(graphics, tx + GuiDraw.menuWidth(font, shown) + 1f, fy + 4f, 1f, fh - 8f, SignatureLook.accent());
			}
		}
		squareButton(screen, graphics, font, mx, my, fx - GAP - fh, fy, fh, icon("Client"), () -> openFloat(ClickGui.HUD_LOOK));
		squareButton(screen, graphics, font, mx, my, fx + fw + GAP, fy, fh, icon("HUD"),
			() -> Minecraft.getInstance().gui.setScreen(new HudEditorScreen()));
	}

	private static void squareButton(StrayScreen screen, GuiGraphicsExtractor graphics, Font font, int mx, int my, float x, float y, float size, String glyph, Runnable click) {
		boolean over = hot(mx, my, x, y, size, size);
		SignatureLook.control(graphics, x, y, size, size, over, false);
		float gw = GuiDraw.iconWidth(font, glyph);
		GuiDraw.icon(graphics, font, glyph, x + (size - gw) / 2f, iconY(font, glyph, y, size), over ? SignatureLook.TEXT : SignatureLook.FAINT);
		screen.clickHit(x, y, size, size, click);
	}

	/** The picked feature's settings in a window over the panels: name, pin and close on top, a hint below. */
	private static void floatWindow(StrayScreen screen, GuiGraphicsExtractor graphics, Font font, int mx, int my, float sw, float sh, float rise) {
		ClickGui.Mod mod = find(selected);
		if (mod == null) {
			floatOpen = false;
			return;
		}
		float w = Math.min(WIN_W, sw - PANEL_GAP * 2f);
		float h = Math.min(WIN_H, sh - PANEL_GAP * 2f);
		if (Float.isNaN(winX)) {
			winX = Math.round((sw - w) / 2f);
			winY = Math.round((sh - h) / 2f);
		}
		winX = Math.round(Mth.clamp(winX, 0f, Math.max(0f, sw - w)));
		winY = Math.round(Mth.clamp(winY, 0f, Math.max(0f, sh - h)));
		float x = winX;
		float y = winY + rise;
		float r = SignatureLook.WINDOW_R;
		// Takes the clicks over whatever lies under it; its own areas come after and win.
		screen.clickHit(x, y, w, h, () -> { });
		shell(graphics, x, y, w, h, r, 18, 0x90);
		accentLine(graphics, x, y, w, BAR_H);
		float by = y + ACCENT_H;
		// Close on the far right, the pin star before it, the name on the left.
		float closeX = x + w - BAR_H;
		boolean closeHot = hot(mx, my, closeX, y, BAR_H, ACCENT_H + BAR_H);
		centered(graphics, font, "x", closeX, by, BAR_H, BAR_H, closeHot ? SignatureLook.TEXT : SignatureLook.FAINT);
		float starW = GuiDraw.iconWidth(font, icon(MenuItems.PINNED));
		float starX = closeX - starW - 2f;
		star(graphics, font, mx, my, mod.name(), starX, starW, by, BAR_H, y, ACCENT_H + BAR_H);
		String name = GuiDraw.ellipsize(font, ClickGui.display(mod.name()), starX - GAP - (x + PAD), false);
		GuiDraw.title(graphics, font, name, x + PAD, titleY(font, by, BAR_H), SignatureLook.TEXT);
		rule(graphics, x, by + BAR_H - line(), w);
		screen.clickHit(x, y, starX - 3f - x, ACCENT_H + BAR_H, () -> {
			moveKind = MOVE_FLOAT;
			grabX = (float) ClickGui.pointerX() - winX;
			grabY = (float) ClickGui.pointerY() - winY;
		});
		screen.clickHit(starX - 3f, y, starW + 6f, ACCENT_H + BAR_H, () -> MenuItems.togglePin(mod.name()));
		screen.clickHit(closeX, y, BAR_H, ACCENT_H + BAR_H, () -> floatOpen = false);

		float sy = by + BAR_H;
		floating = true;
		try {
			settings(screen, graphics, font, mx, my, x, sy, w, h - ACCENT_H - BAR_H - CHIN_H);
		} finally {
			floating = false;
		}
		chin(graphics, x, y + h - CHIN_H, w);
		GuiDraw.hairline(graphics, x, y, w, h, r, SignatureLook.LINE);
		set(winBox, x, y, w, h);
	}

	private record RowHit(MenuItems.Item item, float x, float y, float w, float h) {
	}
}
