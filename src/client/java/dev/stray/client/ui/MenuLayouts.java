package dev.stray.client.ui;

import dev.stray.client.config.StrayConfig;
import dev.stray.client.render.GuiDraw;
import dev.stray.client.render.GuiFrostBlur;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.AbstractSelectionList;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.MultiLineTextWidget;
import net.minecraft.client.gui.components.OptionsList;
import net.minecraft.client.gui.components.SpriteIconButton;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.components.TabButton;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.layouts.LayoutElement;
import net.minecraft.client.gui.screens.CreditsAndAttributionScreen;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.achievement.StatsScreen;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.client.gui.screens.options.controls.KeyBindsList;
import net.minecraft.client.gui.screens.packs.PackSelectionScreen;
import net.minecraft.client.gui.screens.packs.TransferableSelectionList;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * Minecraft's own menus (Options and its pages, the pause menu, worlds, servers, packs) laid out
 * like the picked main menu: one window, big text on the left, or glass cards.
 *
 * <p>The screens keep their own widgets and everything they do; only where the widgets are and how
 * they're drawn changes. Screens it doesn't know keep their places and get the style's look.
 */
public final class MenuLayouts {
	private enum Role {
		/** A line of an action list: text in Molten, a button in Window, a pill in Cards. */
		ACTION,
		/** An entry of a menu made of buttons: a card in Cards. */
		ENTRY,
		/** An option in an options list: its name on the left, its value on the right. */
		OPTION
	}

	private static final int WINDOW = 0;
	private static final int SOFT = 0xB8FFFFFF;
	/** Rows narrower than this don't fit two options beside each other. */
	private static final int ROW_MIN = 300;
	private static final Set<String> LEAVES = Set.of("gui.done", "gui.back", "gui.cancel", "menu.returnToMenu", "menu.disconnect");

	private static Screen screen;
	private static boolean inRow;
	private static boolean drawing;
	private static boolean heading;
	private static int style;
	private static boolean arranged;
	private static boolean dialog;
	private static String title = "";
	private static float titleX;
	private static float titleY;
	private static float titleScale;
	private static String note = "";
	private static float noteX;
	private static float noteY;
	private static boolean centred;
	private static float[] window;
	private static int rowWidth;

	private static final Map<AbstractWidget, Role> ROLES = new WeakHashMap<>();
	/** How wide the game made a widget, before it was moved. */
	private static final Map<AbstractWidget, Integer> MADE = new WeakHashMap<>();

	private MenuLayouts() {
	}

	/** Follows Stray's main menu: with that one off, the menus stay as they were. */
	public static boolean active() {
		StrayConfig config = StrayConfig.get();
		return config != null && config.strayMainMenu && config.strayButtons && MenuChrome.enabled();
	}

	/** The current screen has its widgets placed by a style, not by the game. */
	public static boolean arranged() {
		return arranged && active() && Minecraft.getInstance().gui.screen() == screen;
	}

	/** The current screen is one of these menus, so the HUD would only show between its buttons. */
	public static boolean hidesHud() {
		return LoadingLook.applies(Minecraft.getInstance().gui.screen())
			|| active() && Minecraft.getInstance().gui.screen() == screen && (arranged || dialog || screen instanceof StatsScreen || screen instanceof CreateWorldScreen);
	}

	/** Molten's text stands on the left, so its backgrounds are darker there. */
	public static boolean leftShade() {
		return active() && style() == StrayTitleScreen.MOLTEN && (arranged() || LoadingLook.is(Minecraft.getInstance().gui.screen()));
	}

	private static int style() {
		return Mth.clamp(StrayConfig.get().mainMenuLayout, 0, 2);
	}

	// ------------------------------------------------------------------ placing

	/** Puts the screen's widgets where the style wants them. Every frame, since the game moves them back on its own. */
	public static void arrange(Screen now) {
		arranged = false;
		dialog = false;
		inRow = false;
		window = null;
		title = "";
		note = "";
		noteY = 0;
		rowWidth = 0;
		if (now != Minecraft.getInstance().gui.screen() || !active()) {
			return;
		}
		screen = now;
		style = style();
		if (!now.getClass().getName().startsWith("net.minecraft.")) {
			return;
		}
		if (LoadingLook.is(now)) {
			loading(now);
			return;
		}
		List<AbstractWidget> texts = new ArrayList<>();
		List<AbstractWidget> fields = new ArrayList<>();
		List<AbstractWidget> buttons = new ArrayList<>();
		List<AbstractWidget> icons = new ArrayList<>();
		List<AbstractSelectionList<?>> lists = new ArrayList<>();
		boolean other = false;
		for (GuiEventListener child : now.children()) {
			if (child instanceof AbstractSelectionList<?> list) {
				lists.add(list);
			} else if (child instanceof StringWidget text) {
				texts.add(text);
			} else if (child instanceof EditBox field) {
				fields.add(field);
			} else if (child instanceof AbstractWidget widget && (child instanceof AbstractButton || child instanceof AbstractSliderButton)) {
				if (!widget.visible) {
					continue;
				}
				MADE.putIfAbsent(widget, widget.getWidth());
				(MADE.get(widget) <= 24 || widget instanceof SpriteIconButton ? icons : buttons).add(widget);
			} else {
				other = true;
			}
		}
		boolean hub = now instanceof PauseScreen || now instanceof OptionsScreen || now instanceof CreditsAndAttributionScreen;
		boolean list = !lists.isEmpty() && lists.size() == (now instanceof PackSelectionScreen ? 2 : 1) && fields.size() <= 1;
		if (other || buttons.isEmpty() || !(hub && lists.isEmpty() || list)) {
			dialog = lists.isEmpty() && !buttons.isEmpty() && now.children().stream().allMatch(child ->
				child instanceof StringWidget || child instanceof MultiLineTextWidget || child instanceof EditBox || child instanceof AbstractButton);
			return;
		}
		title = now.getTitle().getString().toLowerCase(Locale.ROOT);
		for (AbstractWidget text : texts) {
			if (!text.getMessage().getString().equalsIgnoreCase(title)) {
				note = text.getMessage().getString();
			}
			text.visible = false;
		}
		arranged = true;
		if (hub) {
			hub(buttons, icons);
		} else {
			list(lists, fields.isEmpty() ? null : fields.get(0), buttons, icons);
		}
	}

	/** A loading screen's text is drawn by LoadingLook; a button it has goes under that. */
	private static void loading(Screen now) {
		for (GuiEventListener child : now.children()) {
			if (child instanceof AbstractButton button) {
				float s = LoadingLook.scale(now);
				float w = 120;
				float x = style == StrayTitleScreen.MOLTEN ? 58 * s : (now.width - w) * 0.5f;
				place(button, Role.ACTION, x, LoadingLook.buttonY(now, style), w, 20);
			} else if (child instanceof AbstractWidget text) {
				text.visible = false;
			}
		}
	}

	private static float fit(float w, float h) {
		return Math.min(1f, Math.min(screen.width / w, screen.height / h));
	}

	/** Whether it ends the menu, like Done, Back and Cancel: those stand apart from what's in it. */
	private static boolean leaves(AbstractWidget widget) {
		return LEAVES.contains(key(widget.getMessage()));
	}

	private static void place(AbstractWidget widget, Role role, float x, float y, float w, float h) {
		ROLES.put(widget, role);
		field(widget, x, y, w, h);
	}

	private static float titleWidth(float scale) {
		return width(title + ".", scale, true);
	}

	private static void hub(List<AbstractWidget> buttons, List<AbstractWidget> icons) {
		int n = buttons.size();
		int width = screen.width;
		int height = screen.height;
		if (style == StrayTitleScreen.MOLTEN) {
			float s = fit(640f, 400f);
			float x = 58 * s;
			float head = 62 * s;
			float foot = icons.isEmpty() ? 0 : 30;
			float step = Math.min(24 * s, (height - 44 * s - head - foot) / (n + 0.6f));
			float y = Math.max(20 * s, (height - head - foot - step * (n + 0.6f)) * 0.46f);
			title(x - 2, y, Math.min(3.9f * s, 3.9f * s * (width - x * 2) / Math.max(1f, titleWidth(3.9f * s))), false);
			y += head;
			row(icons, x, column(buttons, x, y, 200 * Math.max(0.8f, s), step) + 10);
			return;
		}
		if (style == StrayTitleScreen.CARDS) {
			float s = fit(640f, 400f);
			List<AbstractWidget> cards = new ArrayList<>(buttons);
			AbstractWidget end = null;
			if (leaves(cards.get(n - 1)) && key(cards.get(n - 1).getMessage()).startsWith("gui.")) {
				end = cards.remove(n - 1);
			}
			int count = cards.size();
			int columns = count <= 3 ? count : count <= 6 ? 3 : 4;
			int rows = (count + columns - 1) / columns;
			float gap = 10 * s;
			float head = 52 * s;
			float foot = (end == null ? 0 : 20 + 16 * s) + (icons.isEmpty() ? 0 : 20 + 12 * s);
			float cardW = 134 * s;
			float cardH = Math.min((rows > 2 ? 84 : 104) * s, (height - 30 * s - head - foot) / rows - gap);
			float y = Math.max(12 * s, (height - head - foot - rows * (cardH + gap)) * 0.44f);
			title(0, y, 2.6f * s, true);
			y += head;
			for (int i = 0; i < count; i++) {
				int inRow = Math.min(columns, count - i / columns * columns);
				float left = (width - inRow * cardW - (inRow - 1) * gap) * 0.5f;
				place(cards.get(i), Role.ENTRY, left + (i % columns) * (cardW + gap), y + (i / columns) * (cardH + gap), cardW, cardH);
			}
			y += rows * (cardH + gap) + 6 * s;
			if (!icons.isEmpty()) {
				row(icons, (width - iconsWidth(icons)) * 0.5f, y);
				y += 20 + 12 * s;
			}
			if (end != null) {
				place(end, Role.ACTION, width * 0.5f - 60, y, 120, 20);
			}
			return;
		}
		// Window: the main menu's column, two wide, with the full-width rows the game has.
		float gap = 3;
		float colW = Math.min(148, (width - 60) * 0.5f);
		float full = colW * 2 + gap;
		float rowH = Math.min(18, (height - 60f) / (n * 0.5f + 3) - gap);
		float y = 0;
		int column = 0;
		List<float[]> at = new ArrayList<>();
		for (int i = 0; i < n; i++) {
			boolean wide = MADE.get(buttons.get(i)) >= 200 || column == 0 && (i + 1 == n || MADE.get(buttons.get(i + 1)) >= 200);
			if (wide && column == 1) {
				y += rowH + gap;
				column = 0;
			}
			if (wide && i > 0 && i + 1 == n) {
				y += 4;
			}
			at.add(new float[]{column * (colW + gap), y, wide ? full : colW});
			if (wide || column == 1) {
				y += rowH + gap;
				column = 0;
			} else {
				column = 1;
			}
		}
		if (column == 1) {
			y += rowH + gap;
		}
		float pad = 8;
		float head = 20;
		float foot = icons.isEmpty() ? 0 : 24;
		float winH = pad * 2 + head + y - gap + foot;
		float left = (width - full) * 0.5f;
		float top = Math.max(8, (height - winH) * 0.42f);
		window = new float[]{left - pad, top, full + pad * 2, winH};
		title(left + 2, top + pad + 1, 1f, false);
		for (int i = 0; i < n; i++) {
			float[] p = at.get(i);
			place(buttons.get(i), Role.ENTRY, left + p[0], top + pad + head + p[1], p[2], rowH);
		}
		row(icons, left + (full - iconsWidth(icons)) * 0.5f, top + pad + head + y + 1);
	}

	/** Molten's actions below each other, the way out a little apart; returns where they end. */
	private static float column(List<AbstractWidget> buttons, float x, float y, float w, float step) {
		for (AbstractWidget button : buttons) {
			if (leaves(button)) {
				y += step * 0.6f;
			}
			place(button, Role.ACTION, x, y, w, step);
			y += step;
		}
		return y;
	}

	private static float iconsWidth(List<AbstractWidget> icons) {
		return icons.size() * 24f - 4f;
	}

	private static void row(List<AbstractWidget> icons, float x, float y) {
		for (AbstractWidget icon : icons) {
			icon.setPosition(Math.round(x), Math.round(y));
			icon.setAlpha(style == StrayTitleScreen.MOLTEN ? MoltenMenu.in(screen, y) : 1f);
			x += 24;
		}
	}

	private static void list(List<AbstractSelectionList<?>> lists, AbstractWidget search, List<AbstractWidget> buttons, List<AbstractWidget> icons) {
		int width = screen.width;
		int height = screen.height;
		boolean two = lists.size() == 2;
		if (style == StrayTitleScreen.MOLTEN) {
			float s = fit(640f, 400f);
			float x = 58 * s;
			float side = Mth.clamp(width * 0.24f, 110f, 210f);
			float left = x + side + 28 * s;
			float room = width - left - 36 * s;
			if (room >= (two ? 410 : ROW_MIN + 14)) {
				float top = 44 * s;
				float scale = 2.9f * s;
				title(x - 2, top, Math.max(1.3f, Math.min(scale, scale * side / Math.max(1f, titleWidth(scale)))), false);
				float y = top + 44 * s;
				if (!note.isEmpty()) {
					noteX = x;
					noteY = height - 26;
				}
				if (search != null) {
					field(search, x, y, side, 18);
					y += 34 * s;
				}
				float step = Math.min(22 * s, (height - y - 40 * s) / (buttons.size() + 0.6f));
				row(icons, x, column(buttons, x, y, side, step) + 8);
				lists(lists, left, 40 * s, Math.min(room, two ? 460 : 474), height - 40 * s - 34 * s);
				return;
			}
			// Too narrow for a column beside the list: the title above it, the actions below.
			title(16, 10, 2f, false);
			if (search != null) {
				field(search, width - 16 - 130, 12, 130, 16);
			}
			float bottom = actions(buttons, 16, height - 8, width - 32, 0f);
			lists(lists, 16, 36, width - 32, bottom - 6 - 36);
			return;
		}
		if (style == StrayTitleScreen.CARDS) {
			float s = fit(560f, 320f);
			title(0, 14 * s, 2.3f * s, true);
			float y = 14 * s + 32 * s;
			if (search != null) {
				field(search, width * 0.5f - 100, y, 200, 18);
				y += 24;
			}
			if (!note.isEmpty() && !two) {
				noteX = -1;
				noteY = height - 12;
			}
			float bottom = actions(buttons, 16, height - (note.isEmpty() || two ? 10 : 20) * Math.max(0.8f, s), width - 32, 0.5f);
			float w = Math.min(width - 32, two ? 460 : 474);
			lists(lists, (width - w) * 0.5f, y, w, bottom - 8 - y);
			return;
		}
		// Window: everything inside one, the search box in its title row.
		float w = Math.min(width - 24, two ? 440 : 430);
		float h = Math.min(height - 20, 380);
		if (lists.get(0) instanceof OptionsList options) {
			// A page with few options gets a small window.
			float rows = 0;
			for (Object row : options.children()) {
				rows += ((LayoutElement) row).getHeight();
			}
			h = Math.min(h, Math.max(120, rows + 46 + (buttons.size() + 3) / 4 * 21));
		}
		float left = (width - w) * 0.5f;
		float top = (height - h) * 0.5f;
		window = new float[]{left, top, w, h};
		title(left + 10, top + 9, 1f, false);
		if (search != null) {
			float field = Math.min(150, w - 30 - titleWidth(1f));
			field(search, left + w - 8 - field, top + 6, field, 16);
		}
		float bottom = grid(buttons, left + 8, top + h - 8, w - 16);
		if (!note.isEmpty() && !two) {
			noteX = left + 10;
			noteY = bottom - 14;
			bottom -= 16;
		}
		lists(lists, left + 4, top + 27, w - 8, bottom - 4 - top - 27);
	}

	private static void field(AbstractWidget field, float x, float y, float w, float h) {
		field.setSize(Math.round(w), Math.round(h));
		field.setPosition(Math.round(x), Math.round(y));
	}

	/** Buttons side by side, as wide as their text, in as many rows as it takes; returns where they start. */
	private static float actions(List<AbstractWidget> buttons, float x, float bottom, float w, float align) {
		List<List<AbstractWidget>> rows = new ArrayList<>();
		List<AbstractWidget> row = new ArrayList<>();
		float used = 0;
		for (AbstractWidget button : buttons) {
			float bw = pill(button);
			if (!row.isEmpty() && used + bw > w) {
				rows.add(row);
				row = new ArrayList<>();
				used = 0;
			}
			row.add(button);
			used += bw + 6;
		}
		rows.add(row);
		float y = bottom - rows.size() * 24 + 4;
		float top = y;
		for (List<AbstractWidget> line : rows) {
			float total = -6;
			for (AbstractWidget button : line) {
				total += pill(button) + 6;
			}
			float at = x + (w - total) * align;
			for (AbstractWidget button : line) {
				place(button, Role.ACTION, at, y, pill(button), 20);
				at += pill(button) + 6;
			}
			y += 24;
		}
		return top;
	}

	private static float pill(AbstractWidget button) {
		return Math.max(54, Math.round(width(plain(button.getMessage()), 1f, false)) + 24);
	}

	/** Buttons in equal columns, four at most; returns where they start. */
	private static float grid(List<AbstractWidget> buttons, float x, float bottom, float w) {
		int n = buttons.size();
		int rows = (n + 3) / 4;
		float gap = 3;
		float top = bottom - rows * (18 + gap) + gap;
		int i = 0;
		for (int r = 0; r < rows; r++) {
			int inRow = (n - i + rows - r - 1) / (rows - r);
			float bw = (w - gap * (inRow - 1)) / inRow;
			for (int c = 0; c < inRow; c++, i++) {
				place(buttons.get(i), Role.ACTION, x + c * (bw + gap), top + r * (18 + gap), bw, 18);
			}
		}
		return top;
	}

	private static void lists(List<AbstractSelectionList<?>> lists, float x, float y, float w, float h) {
		int n = lists.size();
		float gap = 12;
		int each = Math.round((w - gap * (n - 1)) / n);
		rowWidth = each - 14;
		for (int i = 0; i < n; i++) {
			AbstractSelectionList<?> list = lists.get(i);
			int left = Math.round(x + i * (each + gap));
			int top = Math.round(y);
			int tall = Math.max(40, Math.round(h));
			// Only when it isn't there yet: placing a list also scrolls it to what's selected.
			if (list.getX() != left || list.getY() != top || list.getWidth() != each || list.getHeight() != tall) {
				list.updateSizeAndPosition(each, tall, left, top);
			}
		}
	}

	private static void title(float x, float y, float scale, boolean middle) {
		titleX = x;
		titleY = y;
		titleScale = scale;
		centred = middle;
	}

	/** How wide this list's rows are in the style's layout, or the game's own width. */
	public static int rowWidth(AbstractSelectionList<?> list, int made) {
		return rowWidth > 0 && arranged() && screen.children().contains(list) ? rowWidth : made;
	}

	/** Puts an option into its row: the game places it around the middle of the screen. {@code x} is where it wanted to. */
	public static void option(AbstractWidget widget, int x, int y, int rowX, int rowW) {
		boolean wide = MADE.computeIfAbsent(widget, AbstractWidget::getWidth) > 200;
		int half = (rowW - 6) / 2;
		boolean second = x > screen.width / 2 - 100;
		ROLES.put(widget, Role.OPTION);
		widget.setWidth(wide ? rowW : half);
		widget.setPosition(rowX + (second ? rowW - half : 0), y);
	}

	// ------------------------------------------------------------------ drawing

	/** What's behind the widgets: the window, the title, a panel behind small dialogs. */
	public static void frame(GuiGraphicsExtractor graphics, Screen now, int mouseX, int mouseY) {
		if (now != screen || !active()) {
			return;
		}
		if (style == StrayTitleScreen.MOLTEN) {
			MoltenMenu.frame(now, mouseX, mouseY);
		}
		if (LoadingLook.is(now)) {
			LoadingLook.draw(graphics, now, style);
			return;
		}
		if (dialog) {
			dialog(graphics, now);
			return;
		}
		if (!arranged) {
			return;
		}
		Theme.refresh();
		if (window != null) {
			SignatureLook.window(graphics, window[0], window[1], window[2], window[3], 1f);
		}
		float x = centred ? (now.width - titleWidth(titleScale)) * 0.5f : titleX;
		if (style == StrayTitleScreen.MOLTEN && latin(title)) {
			GuiDraw.exactUnits = 1f;
			try {
				MoltenMenu.wordmark(graphics, Minecraft.getInstance().font, title, x, titleY, titleScale);
			} finally {
				GuiDraw.exactUnits = 0f;
			}
		} else {
			label(graphics, title, x, titleY, titleScale, SignatureLook.TEXT, true);
			label(graphics, ".", x + width(title, titleScale, true), titleY, titleScale, SignatureLook.accent(), true);
		}
		if (!note.isEmpty() && noteY > 0 && !(now instanceof PackSelectionScreen)) {
			float w = width(note, 1f, false);
			label(graphics, note, noteX < 0 ? (now.width - w) * 0.5f : noteX, noteY, 1f, SignatureLook.MUTED, false);
		}
	}

	private static void dialog(GuiGraphicsExtractor graphics, Screen now) {
		if (style == StrayTitleScreen.MOLTEN) {
			return;
		}
		int x0 = Integer.MAX_VALUE;
		int y0 = Integer.MAX_VALUE;
		int x1 = 0;
		int y1 = 0;
		for (GuiEventListener child : now.children()) {
			if (child instanceof AbstractWidget widget && widget.visible) {
				x0 = Math.min(x0, widget.getX());
				y0 = Math.min(y0, widget.getY());
				x1 = Math.max(x1, widget.getRight());
				y1 = Math.max(y1, widget.getBottom());
			}
		}
		int pad = 14;
		// Text the screen draws itself (a field's label, the title) is above its widgets.
		int above = now.children().stream().anyMatch(child -> child instanceof EditBox) ? Math.max(0, y0 - 14) : pad;
		x0 -= pad;
		y0 -= above;
		if (style == WINDOW) {
			SignatureLook.window(graphics, x0, y0, x1 + pad - x0, y1 + pad - y0, 1f);
		} else {
			ShadowLook.shadow(graphics, x0, y0, x1 + pad - x0, y1 + pad - y0, SignatureLook.WINDOW_R, 12, 0x60);
			glass(graphics, x0, y0, x1 + pad - x0, y1 + pad - y0, SignatureLook.WINDOW_R, 0f, 1f);
		}
	}

	/** A glass card; {@code on} (0 to 1) lights it up, {@code appear} (0 to 1) fades it in. */
	static void glass(GuiGraphicsExtractor graphics, float x, float y, float w, float h, float r, float on, float appear) {
		boolean see = SignatureLook.glass() > 0f && GuiFrostBlur.ready();
		SignatureLook.glassBackdrop(graphics, x, y, w, h, r, appear);
		// See-through as far as the Glass slider says, like every other window.
		int fill = see ? SignatureLook.glassFill(PanelLook.lerp(SignatureLook.BG, SignatureLook.PICKED, on)) : PanelLook.lerp(SignatureLook.BG, SignatureLook.RAISED, on);
		GuiDraw.roundedFine(graphics, x, y, w, h, r, Anim.fade(fill, appear));
		GuiDraw.hairline(graphics, x, y, w, h, r, Anim.fade(PanelLook.lerp(0x26FFFFFF, SignatureLook.accent(), on), appear));
	}

	/** 0 to 1 as the mouse (or the keyboard) comes to a widget. */
	private static float lit(AbstractWidget widget) {
		boolean on = widget.active && (widget.isHovered() || widget.isFocused() && Minecraft.getInstance().getLastInputType().isKeyboard());
		return SignatureLook.spring("menu-" + System.identityHashCode(widget), on);
	}

	/** Draws a button or slider with its text. False when only its box is done and the game adds the rest. */
	public static void widget(GuiGraphicsExtractor graphics, AbstractWidget widget, double slider) {
		Theme.refresh();
		float spring = lit(widget);
		float on = Mth.clamp(spring, 0f, 1f);
		float x = widget.getX();
		float y = widget.getY();
		float w = widget.getWidth();
		float h = widget.getHeight();
		float before = GuiDraw.alphaScale;
		// Molten's menus come in from the left, one line after the other. The game draws the pictures of icon buttons itself.
		float in = style == StrayTitleScreen.MOLTEN && arranged() && !iconOnly(widget) ? MoltenMenu.in(screen, y) : 1f;
		GuiDraw.alphaScale = before * widget.getAlpha() * in;
		graphics.pose().pushMatrix();
		graphics.pose().translate((in - 1f) * 18f, 0f);
		try {
			Role role = arranged() || widget.getWidth() > 0 ? ROLES.get(widget) : null;
			if (iconOnly(widget)) {
				box(graphics, x, y, w, h, on);
			} else if (role == Role.OPTION || role == null && value(widget.getMessage()) != null) {
				option(graphics, widget, x, y, w, h, on, slider);
			} else if (role == Role.ENTRY && style == StrayTitleScreen.CARDS) {
				card(graphics, widget, x, y - spring * 3, w, h, on, slider);
			} else if (role != null && style == StrayTitleScreen.MOLTEN) {
				text(graphics, widget, x, y, w, h, spring, slider);
			} else if (slider >= 0) {
				option(graphics, widget, x, y, w, h, on, slider);
			} else {
				box(graphics, x, y, w, h, on);
				String text = cut(plain(widget.getMessage()), w - 8);
				label(graphics, text, x + (w - width(text, 1f, false)) * 0.5f, GuiDraw.middle(y, h), 1f, ink(widget, on), false);
			}
		} finally {
			graphics.pose().popMatrix();
			GuiDraw.alphaScale = before;
		}
	}

	/** A button that's only a picture; the game draws that itself. */
	public static boolean iconOnly(AbstractWidget widget) {
		return widget instanceof SpriteIconButton || MADE.getOrDefault(widget, widget.getWidth()) <= 24 && widget.getWidth() <= 24;
	}

	private static int ink(AbstractWidget widget, float on) {
		return widget.active ? Anim.fade(SignatureLook.TEXT, 0.86f + 0.14f * on) : off();
	}

	/** Text of something that can't be used right now. */
	private static int off() {
		return style == WINDOW ? SignatureLook.FAINT : 0x59FFFFFF;
	}

	/** The style's button: an underline in Molten, frosted in Cards, the menu's control in Window. */
	private static void box(GuiGraphicsExtractor graphics, float x, float y, float w, float h, float on) {
		if (style == StrayTitleScreen.CARDS) {
			glass(graphics, x, y, w, h, Math.min(SignatureLook.CONTROL_R + 2, h * 0.5f), on, 1f);
		} else if (style == StrayTitleScreen.MOLTEN) {
			GuiDraw.roundedFine(graphics, x, y, w, h, 3, PanelLook.lerp(0x30000000, 0x28FFFFFF, on));
			underline(graphics, x, y, w, h, on);
		} else {
			float r = Math.min(SignatureLook.CONTROL_R, h * 0.5f);
			GuiDraw.roundedFine(graphics, x, y, w, h, r, PanelLook.lerp(SignatureLook.RAISED, SignatureLook.PICKED, on));
			GuiDraw.hairline(graphics, x, y, w, h, r, PanelLook.lerp(SignatureLook.LINE, SignatureLook.LINE_HOT, on));
		}
	}

	private static void underline(GuiGraphicsExtractor graphics, float x, float y, float w, float h, float on) {
		GuiDraw.fillSmooth(graphics, x, y + h - 1, w, GuiDraw.pixel(), GuiDraw.fade(0x2EFFFFFF));
		if (on > 0.02f) {
			GuiDraw.fillSmooth(graphics, x, y + h - 1, w * on, GuiDraw.pixel() * 2, GuiDraw.fade(SignatureLook.accent()));
		}
	}

	/** Molten's lines: only text, with the accent bar coming in beside it. */
	private static void text(GuiGraphicsExtractor graphics, AbstractWidget widget, float x, float y, float w, float h, float spring, double slider) {
		float on = Mth.clamp(spring, 0f, 1f);
		float scale = Mth.clamp(h / 24f * 1.65f, 1f, 1.65f);
		float cy = GuiDraw.middle(y, h) - (scale - 1f) * 4.5f;
		String name = name(widget.getMessage());
		String value = value(widget.getMessage());
		float at = x + spring * 8;
		scale = Math.max(0.8f, Math.min(scale, scale * (w - 8) / Math.max(1f, width(name, scale, false))));
		boolean latin = latin(name);
		if (latin) {
			GuiDraw.exactUnits = 1f;
			try {
				MoltenMenu.line(graphics, Minecraft.getInstance().font, name, x, cy, y + h * 0.5f, scale, spring, 8, GuiDraw.alphaScale, widget.active, off());
			} finally {
				GuiDraw.exactUnits = 0f;
			}
		} else {
			if (on > 0.02f) {
				float bar = 8.5f * scale * on;
				GuiDraw.roundedFine(graphics, x, y + (h - bar) * 0.5f, 2, bar, 1, GuiDraw.fade(SignatureLook.accent()));
			}
			label(graphics, name, at, cy, scale, widget.active ? Anim.fade(SignatureLook.TEXT, 0.68f + 0.32f * on) : off(), false);
		}
		if (value != null) {
			label(graphics, value, at + width(name, scale, false) + 8 - (latin ? (1f - GuiDraw.alphaScale) * 26f : 0f), cy, scale, SignatureLook.accent(), false);
		}
		if (slider >= 0) {
			float line = y + h - 2;
			GuiDraw.fillSmooth(graphics, x, line, w * 0.7f, GuiDraw.pixel(), GuiDraw.fade(0x40FFFFFF));
			GuiDraw.fillSmooth(graphics, x, line - GuiDraw.pixel() * 0.5f, w * 0.7f * (float) slider, GuiDraw.pixel() * 2, GuiDraw.fade(SignatureLook.accent()));
		}
	}

	private static void card(GuiGraphicsExtractor graphics, AbstractWidget widget, float x, float y, float w, float h, float on, double slider) {
		ShadowLook.shadow(graphics, x, y, w, h, SignatureLook.WINDOW_R, 12, 0x60);
		glass(graphics, x, y, w, h, SignatureLook.WINDOW_R, on, 1f);
		Font font = Minecraft.getInstance().font;
		String glyph = icon(key(widget.getMessage()), slider >= 0);
		String value = value(widget.getMessage());
		String name = name(widget.getMessage()) + (value == null ? "" : "  " + value);
		float size = Mth.clamp(h / 84f, 0.6f, 1.15f);
		float icon = 2.3f * size;
		float text = Math.max(0.75f, Math.min(1.1f * Math.max(0.85f, size), (w - 10) / Math.max(1f, width(name, 1f, false))));
		float stack = 9 * icon + 7 * size + 9 * text;
		float top = y + (h - stack) * 0.5f;
		GuiDraw.exactUnits = 1f;
		try {
			GuiDraw.icon(graphics, font, glyph, x + (w - GuiDraw.iconWidth(font, glyph, icon)) * 0.5f, top, icon,
				widget.active ? PanelLook.lerp(0xD8FFFFFF, SignatureLook.accent(), on) : off());
		} finally {
			GuiDraw.exactUnits = 0f;
		}
		label(graphics, name, x + (w - width(name, text, false)) * 0.5f, top + 9 * icon + 7 * size, text, ink(widget, on), false);
		if (slider >= 0) {
			SignatureLook.slider(graphics, x + 10, y + h - 8, w - 20, (float) slider);
		}
	}

	/** Name on the left, value on the right; a switch for on and off, a track for sliders. */
	private static void option(GuiGraphicsExtractor graphics, AbstractWidget widget, float x, float y, float w, float h, float on, double slider) {
		boolean molten = style == StrayTitleScreen.MOLTEN;
		if (molten) {
			if (on > 0.02f) {
				GuiDraw.roundedFine(graphics, x, y, w, h, 3, GuiDraw.fade(Anim.fade(0x22FFFFFF, on)));
			}
			if (slider < 0) {
				underline(graphics, x, y, w, h, on);
			}
		} else {
			box(graphics, x, y, w, h, on);
		}
		float pad = molten ? 4 : 8;
		float middle = GuiDraw.middle(y, slider >= 0 ? h - 3 : h);
		float right = x + w - pad;
		String name = name(widget.getMessage());
		String value = value(widget.getMessage());
		if (value == null) {
			if (slider < 0) {
				label(graphics, "\u203A", right - width("\u203A", 1f, false), middle, 1f, PanelLook.lerp(SignatureLook.MUTED, SignatureLook.accent(), on), false);
				right -= 10;
			}
		} else if (slider < 0 && (value.equals(CommonComponents.OPTION_ON.getString()) || value.equals(CommonComponents.OPTION_OFF.getString()))) {
			boolean set = value.equals(CommonComponents.OPTION_ON.getString());
			float pos = SignatureLook.spring("menu-on-" + System.identityHashCode(widget), set);
			float before = GuiDraw.alphaScale;
			GuiDraw.alphaScale = before * (widget.active ? 1f : 0.4f);
			if (before > 0.4f) {
				// A switch doesn't fade; it waits until the line has mostly come in.
				SignatureLook.toggle(graphics, right - 20, y + (h - 11) * 0.5f, 20, 11, pos);
			}
			GuiDraw.alphaScale = before;
			right -= 26;
		} else {
			value = cut(value, w * 0.5f);
			float vw = width(value, 1f, false);
			label(graphics, value, right - vw, middle, 1f, widget.active ? PanelLook.lerp(SOFT, SignatureLook.accent(), slider >= 0 ? 1f : on) : off(), false);
			right -= vw + 6;
		}
		label(graphics, cut(name, right - x - pad), x + pad, middle, 1f, ink(widget, on), false);
		if (slider >= 0) {
			float cy = y + h - (molten ? 1.5f : 4f);
			float px = GuiDraw.pixel();
			float track = w - pad * 2;
			GuiDraw.fillSmooth(graphics, x + pad, cy, track, px * 2, GuiDraw.fade(0x33FFFFFF));
			GuiDraw.fillSmooth(graphics, x + pad, cy, track * (float) slider, px * 2, GuiDraw.fade(SignatureLook.accent()));
			GuiDraw.roundedFine(graphics, x + pad + (track - 3) * (float) slider, cy + px - 2.5f, 3, 5, 1, GuiDraw.fade(SignatureLook.TEXT));
		}
	}

	/** Behind a row of a list that can be picked from: worlds, servers, languages, packs. */
	public static void row(GuiGraphicsExtractor graphics, AbstractSelectionList<?> list, Object entry, int x, int y, int w, int h, boolean selected, boolean hovered) {
		if (list instanceof OptionsList || entry.getClass().getSimpleName().contains("Header")) {
			return;
		}
		if (style == StrayTitleScreen.CARDS) {
			glass(graphics, x - 2, y + 0.5f, w + 4, h - 2, h > 24 ? 5 : 3, selected ? 1f : hovered ? 0.35f : 0f, 1f);
			return;
		}
		if (selected || hovered) {
			GuiDraw.roundedFine(graphics, x - 2, y, w + 4, h - 1, 3, style == StrayTitleScreen.MOLTEN ? selected ? 0x30FFFFFF : 0x18FFFFFF
				: selected ? SignatureLook.PICKED : SignatureLook.RAISED);
		}
		if (selected) {
			GuiDraw.roundedFine(graphics, x - 2, y + 3, 2, h - 7, 1, SignatureLook.accent());
		} else if (style == StrayTitleScreen.MOLTEN && !hovered) {
			GuiDraw.fillSmooth(graphics, x, y + h - 1, w, GuiDraw.pixel(), 0x1CFFFFFF);
		}
	}

	/** While a list draws a row, the game's font in it becomes Stray's. */
	public static void rowText(AbstractSelectionList<?> list, boolean on) {
		inRow = on && active();
		heading = list instanceof OptionsList || list instanceof KeyBindsList || list instanceof TransferableSelectionList;
	}

	public static boolean inRow() {
		return inRow;
	}

	/** Text of a list row in Stray's font; letters it doesn't have and text with a font of its own stay. */
	public static FormattedCharSequence rowFont(FormattedCharSequence text) {
		if (!inRow && !inDialog()) {
			return text;
		}
		// A line with other letters stays whole: two fonts in one word don't fit together.
		if (!text.accept((index, look, letter) -> letter <= 0x24F || letter >= 0x2010 && letter <= 0x203A)) {
			return text;
		}
		FontDescription font = MenuFont.bodyLook().getFont();
		boolean plain = inRow && heading;
		return sink -> text.accept((index, look, letter) -> {
			Style next = plain ? look.withUnderlined(false) : look;
			if (FontDescription.DEFAULT.equals(look.getFont())) {
				// Its bold is only the same letters drawn twice, which smears.
				next = next.withFont(font).withBold(false);
			}
			return sink.accept(index, next, letter);
		});
	}

	/** What a small dialog writes itself (its title, a field's name), in Stray's font. */
	public static Component dialogFont(Component text) {
		return inDialog() && latin(text.getString()) && MenuFont.isVanilla(text) ? text.copy().withStyle(look -> look.withFont(MenuFont.bodyLook().getFont())) : text;
	}

	private static boolean inDialog() {
		return drawing && dialog;
	}

	/** The screen's own drawing starts and ends here. */
	public static void drawing(boolean on) {
		drawing = on && active();
	}

	/** A tab above a screen: its text, with the accent under the picked one. */
	public static void tab(GuiGraphicsExtractor graphics, TabButton tab) {
		Theme.refresh();
		float on = Mth.clamp(lit(tab), 0f, 1f);
		boolean picked = tab.isSelected();
		float x = tab.getX();
		float y = tab.getY();
		float w = tab.getWidth();
		float h = tab.getHeight();
		if (style != StrayTitleScreen.MOLTEN) {
			box(graphics, x + 1, y + 2, w - 2, h - 4, picked ? 1f : on);
		}
		String text = cut(plain(tab.getMessage()), w - 8);
		label(graphics, text, x + (w - width(text, 1f, false)) * 0.5f, GuiDraw.middle(y, h), 1f, picked ? SignatureLook.TEXT : Anim.fade(SignatureLook.TEXT, 0.6f + 0.4f * on), false);
		if (picked) {
			GuiDraw.roundedFine(graphics, x + w * 0.5f - 12, y + h - 4, 24, 1.5f, 0.75f, SignatureLook.accent());
		}
	}

	/** A text field's box. */
	public static void field(GuiGraphicsExtractor graphics, AbstractWidget widget) {
		Theme.refresh();
		float x = widget.getX();
		float y = widget.getY();
		float w = widget.getWidth();
		float h = widget.getHeight();
		float on = SignatureLook.spring("menu-" + System.identityHashCode(widget), widget.isFocused());
		if (style == WINDOW) {
			SignatureLook.field(graphics, x, y, w, h, widget.isHovered(), widget.isFocused());
		} else {
			box(graphics, x, y, w, h, Mth.clamp(on, 0f, 1f));
		}
	}

	// ------------------------------------------------------------------ text

	/** Google Sans Flex has Latin letters; everything else goes through the game's fonts. */
	private static boolean latin(String text) {
		for (int i = 0; i < text.length(); i++) {
			char c = text.charAt(i);
			if (c > 0x24F && (c < 0x2010 || c > 0x203A)) {
				return false;
			}
		}
		return true;
	}

	public static void label(GuiGraphicsExtractor graphics, String text, float x, float y, float scale, int color, boolean big) {
		Font font = Minecraft.getInstance().font;
		GuiDraw.exactUnits = latin(text) ? 1f : 0f;
		scaled(graphics, font, text, x, y, scale, GuiDraw.fade(color), big);
		GuiDraw.exactUnits = 0f;
	}

	/** Title or menu text at a size. */
	static void scaled(GuiGraphicsExtractor graphics, Font font, String text, float x, float y, float scale, int color, boolean big) {
		graphics.pose().pushMatrix();
		graphics.pose().translate(x, y);
		graphics.pose().scale(scale, scale);
		if (big) {
			GuiDraw.title(graphics, font, text, 0, 0, color);
		} else {
			GuiDraw.menu(graphics, font, text, 0, 0, color);
		}
		graphics.pose().popMatrix();
	}

	public static float width(String text, float scale, boolean big) {
		Font font = Minecraft.getInstance().font;
		// Measured at the size it's drawn at: letters land on whole pixels there.
		GuiDraw.exactUnits = latin(text) ? scale : 0f;
		float w = GuiDraw.width(font, big ? MenuFont.shadowTitle(text) : MenuFont.shadow(text)) * scale;
		GuiDraw.exactUnits = 0f;
		return w;
	}

	static String cut(String text, float max) {
		if (width(text, 1f, false) <= max) {
			return text;
		}
		int end = text.length();
		while (end > 1 && width(text.substring(0, end).trim() + "\u2026", 1f, false) > max) {
			end--;
		}
		return text.substring(0, end).trim() + "\u2026";
	}

	/** A button's text without the dots that say it opens something. */
	private static String plain(Component message) {
		String text = message.getString();
		return text.endsWith("...") ? text.substring(0, text.length() - 3) : text.endsWith("\u2026") ? text.substring(0, text.length() - 1) : text;
	}

	private static int split(Component message) {
		if (!key(message).startsWith("options.")) {
			return -1;
		}
		String text = message.getString();
		int cut = text.indexOf(": ");
		return cut > 0 ? cut : text.indexOf('\uFF1A');
	}

	private static String name(Component message) {
		int cut = split(message);
		return cut > 0 ? message.getString().substring(0, cut) : plain(message);
	}

	/** What an option is set to, or null for a button that isn't one. */
	private static String value(Component message) {
		int cut = split(message);
		return cut > 0 ? message.getString().substring(cut + 1).trim() : null;
	}

	private static String key(Component message) {
		return message.getContents() instanceof TranslatableContents text ? text.getKey() : "";
	}

	private static String icon(String key, boolean slider) {
		return switch (key) {
			case "menu.returnToGame" -> "\uE037";
			case "gui.advancements" -> "\uEA23";
			case "gui.stats" -> "\uE26B";
			case "menu.options" -> "\uE8B8";
			case "options.worldOptions.button", "menu.multiplayerOptions.button", "menu.shareToLan" -> "\uE80B";
			case "menu.returnToMenu", "menu.disconnect" -> "\uE879";
			case "menu.server_links" -> "\uE157";
			case "options.online" -> "\uE7EF";
			case "options.skinCustomisation" -> "\uE7FD";
			case "options.sounds" -> "\uE050";
			case "options.video" -> "\uE30C";
			case "options.controls" -> "\uE312";
			case "options.language" -> "\uE894";
			case "options.chat" -> "\uE0B7";
			case "options.resourcepack" -> "\uE53B";
			case "options.accessibility" -> "\uE84E";
			case "options.telemetry" -> "\uE6E1";
			case "options.credits_and_attribution", "credits_and_attribution.button.credits" -> "\uE88E";
			case "credits_and_attribution.button.attribution" -> "\uE90D";
			case "credits_and_attribution.button.licenses" -> "\uE873";
			default -> slider ? "\uE429" : "\uE5CC";
		};
	}
}
