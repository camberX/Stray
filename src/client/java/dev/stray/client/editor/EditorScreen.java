package dev.stray.client.editor;

import com.mojang.blaze3d.Blaze3D;
import com.mojang.blaze3d.platform.InputConstants;
import dev.stray.client.config.StrayConfig;
import dev.stray.client.input.MouseButtons;
import dev.stray.client.movement.Freecam;
import dev.stray.client.render.GuiDraw;
import dev.stray.client.render.HudChrome;
import dev.stray.client.render.TextMetrics;
import dev.stray.client.ui.MenuFont;
import dev.stray.client.ui.PanelLook;
import dev.stray.client.ui.ShadowLook;
import dev.stray.client.ui.SignatureLook;
import dev.stray.client.ui.TextKeys;
import dev.stray.client.util.FilePicker;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.joml.Vector3fc;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * The world editor's workspace, laid out like Blender: a header with the main actions, a tool
 * shelf on the left, a properties panel on the right (N toggles it), a block browser along the
 * bottom with the palette, and a status bar. The middle is the viewport: the world itself,
 * where the cursor aims the active tool. The same layout is drawn (without input) while you
 * hold right mouse to look around, so the panels don't blink away.
 */
public class EditorScreen extends Screen {
	private static final int TEXT = SignatureLook.TEXT;
	private static final int RED = 0xFFE5484D;
	/** Space around the screen edge and between windows. */
	private static final float OUT = 6;
	private static final float GAP = 5;

	/** The accent line and the bar under it. */
	private static final float ACCENT_H = 2;
	private static final float TOP_H = ACCENT_H + 22;
	private static final float STATUS_H = 16;
	private static final float SHELF_W = 30;
	private static final float PANEL_W = 148;
	private static final float BROWSER_H = 98;
	/** The block browser on short screens (big GUI scales), so the viewport keeps its room. */
	private static final float BROWSER_SHORT = 78;
	private static final float BUTTON = 16;
	private static final float CELL = 18;
	private static final float PAD = 8;
	private static final float RULE_ROW = 20;
	private static final String SEARCH_KEY = "editor-search";
	private static final String[] CATEGORIES = {"All", "Building", "Nature", "Color", "Light", "Recent"};
	/** The panel's sections, for {@link #collapsed}. */
	private static final int S_TOOL = 0, S_SELECTION = 1, S_CONFIGS = 2, S_RULES = 3, S_PLACE = 4;

	private static EditorScreen instance;
	private static List<BlockState> allBlocks;
	private static final List<BlockState> RECENT = new ArrayList<>();

	private final List<Hit> hits = new ArrayList<>();
	private String search = "";
	private boolean searchFocused;
	private int category;
	private List<BlockState> shown = new ArrayList<>();
	private String shownFor;
	private float scroll;
	private float rulesScroll;
	private boolean panelOpen = true;
	private boolean confirmClear;
	private final boolean[] collapsed = new boolean[5];
	/** Set by the header's Configs button: the panel scrolls there and its title lights up. */
	private boolean findConfigs;
	private long configsLitAt;
	private List<Path> sharedFiles = List.of();
	private long sharedAt;
	// Last layout, for input.
	private Rect viewport = Rect.NONE;
	private Rect grid = Rect.NONE;
	private Rect rules = Rect.NONE;
	private Rect panel = Rect.NONE;
	/** Clicks and hovers only count inside this while a scrolled part is drawn. */
	private Rect window;
	private float panelScroll;
	private float panelContent;

	private EditorScreen() {
		super(Component.literal("World editor"));
	}

	public static EditorScreen get() {
		if (instance == null) {
			instance = new EditorScreen();
		}
		return instance;
	}

	/** The workspace is open and nothing is being typed: WASD flies the camera. */
	public static boolean flyable(Screen screen) {
		return screen instanceof EditorScreen editor && !editor.searchFocused;
	}

	public static boolean ctrlDown() {
		return InputConstants.isKeyDown(InputConstants.KEY_LCONTROL) || InputConstants.isKeyDown(InputConstants.KEY_RCONTROL);
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
	}

	@Override
	public void onClose() {
		// Esc leaves the editor (and freecam) altogether.
		TextKeys.clear();
		searchFocused = false;
		WorldEditor.disable();
		if (minecraft.gui.screen() == this) {
			minecraft.gui.setScreen(null);
		}
	}

	@Override
	public void removed() {
		WorldEditor.overViewport(false);
		WorldEditor.viewportPause();
	}

	/** Draws the workspace without taking input (while looking around or with chat open). */
	public void drawStatic(GuiGraphicsExtractor graphics) {
		width = graphics.guiWidth();
		height = graphics.guiHeight();
		draw(graphics, -1000, -1000);
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
		draw(graphics, mouseX, mouseY);
		WorldEditor.overViewport(viewport.contains(mouseX, mouseY));
	}

	// ------------------------------------------------------------------ text and controls

	/** This frame's drawing state, so the parts below need no long argument lists. */
	private GuiGraphicsExtractor g;
	private int mx;
	private int my;

	/** Grey text a step lighter the more see-through the windows are, so it reads over bright ground. */
	private static int ink(int color, int lighter) {
		return PanelLook.lerp(color, lighter, SignatureLook.glass());
	}

	private static int dim() {
		return ink(SignatureLook.MUTED, SignatureLook.SOFT);
	}

	private static int faint() {
		return ink(SignatureLook.FAINT, SignatureLook.MUTED);
	}

	/**
	 * One line with its capitals centred in a row {@code h} high, in the font picked in the Look
	 * settings. Lands on whole screen pixels, not whole GUI units, so it isn't up to half a unit off.
	 */
	static void line(GuiGraphicsExtractor graphics, Font font, Component value, float x, float y, float h, int color) {
		if (value.getString().isEmpty() || (color >>> 24) < 8) {
			return;
		}
		Component capital = Component.literal("H").withStyle(value.getStyle());
		float[] at = GuiDraw.snap(graphics, x, TextMetrics.centered(font, capital, y, h), 1, 1);
		graphics.pose().pushMatrix();
		graphics.pose().translate(at[0], at[1]);
		GuiDraw.text(graphics, font, value, 0, 0, color, false);
		graphics.pose().popMatrix();
	}

	private void txt(String value, float x, float y, float h, int color) {
		line(g, font, MenuFont.shadow(value), x, y, h, color);
	}

	private void small(String value, float x, float y, float h, int color) {
		line(g, font, MenuFont.shadowSmall(value), x, y, h, color);
	}

	private float tw(String value) {
		return GuiDraw.width(font, MenuFont.shadow(value));
	}

	private float sw(String value) {
		return GuiDraw.width(font, MenuFont.shadowSmall(value));
	}

	private String clip(String value, float max, boolean small) {
		if ((small ? sw(value) : tw(value)) <= max) {
			return value;
		}
		int end = value.length();
		while (end > 1 && (small ? sw(value.substring(0, end) + "...") : tw(value.substring(0, end) + "...")) > max) {
			end--;
		}
		return value.substring(0, end).stripTrailing() + "...";
	}

	private boolean hot(float x, float y, float w, float h) {
		return GuiDraw.hovered(mx, my, x, y, w, h) && (window == null || window.contains(mx, my));
	}

	/** A click area, cut to the scrolled part it is in. */
	private void addHit(float x, float y, float w, float h, Runnable click) {
		Rect area = new Rect(x, y, w, h);
		if (window != null) {
			area = area.cut(window);
			if (area.w <= 0 || area.h <= 0) {
				return;
			}
		}
		hits.add(new Hit(area, click));
	}

	/** A window in the menus' look: shadow, glass, hairline. */
	private void frame(float x, float y, float w, float h) {
		float r = Math.min(SignatureLook.WINDOW_R, h * 0.5f);
		ShadowLook.shadow(g, x, y, w, h, r, 12, 0x70);
		SignatureLook.glassBackdrop(g, x, y, w, h, r, 1f);
		GuiDraw.roundedFine(g, x, y, w, h, r, SignatureLook.glassFill(SignatureLook.BG));
		GuiDraw.hairline(g, x, y, w, h, r, SignatureLook.LINE);
	}

	/** A button. Anything after two spaces in the label is its key, in grey. */
	private void button(float x, float y, float w, float h, String label, int color, boolean primary, Runnable click) {
		boolean hover = click != null && hot(x, y, w, h);
		SignatureLook.control(g, x, y, w, h, hover, primary);
		int split = label.indexOf("  ");
		String key = split < 0 ? "" : label.substring(split + 2);
		float keyW = key.isEmpty() ? 0 : sw(key) + 5;
		String text = clip(split < 0 ? label : label.substring(0, split), w - 6 - keyW, false);
		float tx = x + (w - tw(text) - keyW) / 2f;
		txt(text, tx, y, h, click == null ? faint() : color);
		if (!key.isEmpty()) {
			small(key, tx + tw(text) + 5, y, h, faint());
		}
		if (click != null) {
			addHit(x, y, w, h, click);
		}
	}

	/** A plain button of the panel; returns where the next row starts. */
	private float button(float x, float y, float w, String label, Runnable click) {
		button(x, y, w, BUTTON, label, TEXT, false, click);
		return y + BUTTON + 3;
	}

	/** Two of them side by side. */
	private float buttons(float x, float y, float w, String left, Runnable onLeft, String right, Runnable onRight) {
		float half = (w - 3) / 2f;
		button(x, y, half, left, onLeft);
		return button(x + half + 3, y, half, right, onRight);
	}

	/** An arrow: 0 right, 1 down, 2 left. */
	private void chevron(float cx, float cy, int way, int color) {
		float s = 2.2f;
		if (way == 1) {
			GuiDraw.stroke(g, cx - s, cy - s / 2, cx, cy + s / 2, 1f, color);
			GuiDraw.stroke(g, cx, cy + s / 2, cx + s, cy - s / 2, 1f, color);
			return;
		}
		float d = way == 0 ? s / 2 : -s / 2;
		GuiDraw.stroke(g, cx - d, cy - s, cx + d, cy, 1f, color);
		GuiDraw.stroke(g, cx + d, cy, cx - d, cy + s, 1f, color);
	}

	/** A value with an arrow on each side. */
	private void stepper(float x, float y, float w, float h, String value, Runnable down, Runnable up) {
		SignatureLook.control(g, x, y, w, h, false, false);
		for (int side = 0; side < 2; side++) {
			float bx = side == 0 ? x : x + w - h;
			boolean hover = hot(bx, y, h, h);
			if (hover) {
				GuiDraw.roundedFine(g, bx + 1, y + 1, h - 2, h - 2, SignatureLook.CONTROL_R, SignatureLook.LINE_HOT);
			}
			chevron(bx + h / 2f, y + h / 2f, side == 0 ? 2 : 0, hover ? TEXT : dim());
			addHit(bx, y, h, h, side == 0 ? down : up);
		}
		txt(value, x + (w - tw(value)) / 2f, y, h, TEXT);
	}

	/** A floating label over the world. */
	private void chip(String text, float x, float y) {
		float w = sw(text) + 12;
		frame(x, y, w, 14);
		small(text, x + 6, y, 14, TEXT);
	}

	private void tooltip(String text, float x, float y) {
		float w = sw(text) + 12;
		float tx = Math.min(x, width - w - 4);
		ShadowLook.shadow(g, tx, y, w, 15, SignatureLook.CONTROL_R, 8, 0x80);
		GuiDraw.roundedFine(g, tx, y, w, 15, SignatureLook.CONTROL_R, SignatureLook.BG);
		GuiDraw.hairline(g, tx, y, w, 15, SignatureLook.CONTROL_R, SignatureLook.accent());
		small(text, tx + 6, y, 15, TEXT);
	}

	// ------------------------------------------------------------------ layout

	private void draw(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
		g = graphics;
		mx = mouseX;
		my = mouseY;
		hits.clear();
		SignatureLook.sync();
		// The editor lies over the world like the HUD, so it takes the HUD's font; Stray's own is
		// drawn at the exact pixel size, as in the menus.
		boolean measured = HudChrome.measure(true);
		float units = GuiDraw.exactUnits;
		GuiDraw.exactUnits = 1f;
		try {
			drawAll();
		} finally {
			GuiDraw.exactUnits = units;
			HudChrome.measure(measured);
			window = null;
		}
	}

	private void drawAll() {
		float headW = width - OUT * 2;
		float browserH = height < 330 ? BROWSER_SHORT : BROWSER_H;
		float statusY = height - OUT - STATUS_H;
		float browserY = statusY - GAP - browserH;
		float bodyTop = OUT + TOP_H + GAP;
		float bodyH = browserY - GAP - bodyTop;
		float viewX = OUT + SHELF_W + GAP;
		float viewW = (panelOpen ? width - OUT - PANEL_W - GAP : width - OUT) - viewX;
		viewport = new Rect(viewX, bodyTop, viewW, bodyH);

		// The viewport is a window too: just its border, with the world inside.
		int edge = SignatureLook.accent() & 0xFFFFFF | (viewport.contains(mx, my) || WorldEditor.looking() ? 0xFF000000 : 0x50000000);
		GuiDraw.hairline(g, viewX, bodyTop, viewW, bodyH, SignatureLook.WINDOW_R, edge);
		drawViewportOverlay(viewX, bodyTop, viewW, bodyH);

		SignatureLook.window(g, OUT, OUT, headW, TOP_H, 1f);
		drawHeader(OUT, OUT + ACCENT_H, headW, TOP_H - ACCENT_H);
		if (panelOpen) {
			float px = width - OUT - PANEL_W;
			frame(px, bodyTop, PANEL_W, bodyH);
			drawPanel(px, bodyTop + 1, PANEL_W, bodyH - 2);
		}
		frame(OUT, statusY, headW, STATUS_H);
		drawStatus(OUT + PAD, statusY, headW - PAD * 2);
		frame(OUT, browserY, headW, browserH);
		drawBrowser(OUT, browserY, headW, browserH);
		frame(OUT, bodyTop, SHELF_W, bodyH);
		drawShelf(OUT, bodyTop, SHELF_W, bodyH);
	}

	// ------------------------------------------------------------------ header

	private void drawHeader(float left, float y, float w, float h) {
		float x = left + PAD;
		Component brand = MenuFont.shadowTitle("stray");
		line(g, font, brand, x, y, h, TEXT);
		x += GuiDraw.width(font, brand);
		line(g, font, MenuFont.shadowTitle("."), x, y, h, SignatureLook.accent());
		x += GuiDraw.width(font, MenuFont.shadowTitle(".")) + 7;
		if (w > 640) {
			txt("/", x, y, h, faint());
			x += tw("/") + 5;
			txt("World editor", x, y, h, TEXT);
			x += tw("World editor") + 10;
		}
		float by = y + (h - BUTTON) / 2f;
		x = headButton(x, by, "Undo", false, WorldEditor.canUndo() ? WorldEditor::undo : null);
		x = headButton(x, by, "Redo", false, WorldEditor.canRedo() ? WorldEditor::redo : null);
		x = headButton(x, by, StrayConfig.get().editorShowEdits ? "Hide edits" : "Show edits", false,
			() -> GhostBlocks.setShown(!StrayConfig.get().editorShowEdits));
		x = headButton(x, by, "Configs", true, this::showConfigs);

		float rx = left + w - 4;
		float ew = tw("Exit") + 14;
		rx -= ew;
		button(rx, by, ew, BUTTON, "Exit", RED, false, WorldEditor::disable);
		String speed = String.format(Locale.ROOT, "Fly %.2f", Freecam.speed());
		float speedW = tw("Fly 0.00") + BUTTON * 2 + 10;
		if (rx - 4 - speedW > x + 4) {
			rx -= speedW + 4;
			stepper(rx, by, speedW, BUTTON, speed, () -> scaleSpeed(0.8), () -> scaleSpeed(1.25));
		}

		String area = EditArea.label(GhostBlocks.areaKey());
		float aw = tw(area);
		float ax = Math.max(x + 8, left + (w - aw) / 2f);
		if (ax + aw + 8 <= rx) {
			txt(area, ax, y, h, GhostBlocks.ready() ? dim() : faint());
		}
	}

	private float headButton(float x, float y, String label, boolean primary, Runnable click) {
		float w = tw(label) + 14;
		button(x, y, w, BUTTON, label, TEXT, primary, click);
		return x + w + 4;
	}

	private static void scaleSpeed(double factor) {
		Freecam.scaleSpeed(factor);
		StrayConfig.get().save();
	}

	private void showConfigs() {
		panelOpen = true;
		collapsed[S_CONFIGS] = false;
		findConfigs = true;
		configsLitAt = System.currentTimeMillis();
	}

	// ------------------------------------------------------------------ tool shelf

	private void drawShelf(float x, float y, float w, float h) {
		int count = WorldEditor.Tool.values().length;
		// Fits the window: smaller buttons when the screen is short.
		float size = Math.round(Mth.clamp((h - 8 - 5) / count - 3, 12, w - 8));
		float bx = x + (w - size) / 2f;
		float by = y + 4;
		String tip = null;
		float tipY = 0;
		for (WorldEditor.Tool tool : WorldEditor.Tool.values()) {
			boolean on = WorldEditor.tool() == tool;
			boolean hover = hot(bx, by, size, size);
			SignatureLook.control(g, bx, by, size, size, hover, on);
			icon(tool, bx + size / 2f, by + size / 2f, on ? SignatureLook.accent() : hover ? TEXT : SignatureLook.SOFT, on || hover ? SignatureLook.PICKED : SignatureLook.RAISED);
			addHit(bx, by, size, size, () -> WorldEditor.setTool(tool));
			if (hover) {
				tip = tool.label + "  " + tool.keyLabel;
				tipY = by + (size - 15) / 2f;
			}
			by += size + 3;
			if (tool == WorldEditor.Tool.WAND) {
				GuiDraw.fillSmooth(g, bx, by + 1, size, GuiDraw.pixel(), SignatureLook.LINE_HOT);
				by += 5;
			}
		}
		if (tip != null) {
			tooltip(tip, x + w + 4, tipY);
		}
	}

	/** Small drawn icons, 12 units across and centred on (cx, cy). */
	private void icon(WorldEditor.Tool tool, float cx, float cy, int ink, int back) {
		switch (tool) {
			case BUILD -> {
				GuiDraw.border(g, cx - 6, cy - 2, 8, 8, ink, 1f);
				GuiDraw.fillSmooth(g, cx + 3, cy - 6, 1, 5, ink);
				GuiDraw.fillSmooth(g, cx + 1, cy - 4, 5, 1, ink);
			}
			case SELECT -> {
				for (int sx = -1; sx <= 1; sx += 2) {
					for (int sy = -1; sy <= 1; sy += 2) {
						GuiDraw.fillSmooth(g, sx < 0 ? cx - 6 : cx + 2, sy < 0 ? cy - 6 : cy + 5, 4, 1, ink);
						GuiDraw.fillSmooth(g, sx < 0 ? cx - 6 : cx + 5, sy < 0 ? cy - 6 : cy + 2, 1, 4, ink);
					}
				}
			}
			case PAINT -> {
				GuiDraw.circle(g, cx, cy, 5.5f, ink);
				GuiDraw.circle(g, cx, cy, 4.3f, back);
				GuiDraw.circle(g, cx, cy, 1.5f, ink);
			}
			case SWAP -> {
				GuiDraw.border(g, cx - 6, cy - 6, 8, 8, ink, 1f);
				GuiDraw.fillSmooth(g, cx - 2, cy - 2, 8, 8, ink);
			}
			case WAND -> {
				GuiDraw.stroke(g, cx - 5, cy + 5.5f, cx + 1.5f, cy - 1, 1.6f, ink);
				GuiDraw.fillSmooth(g, cx + 2, cy - 6, 1, 5, ink);
				GuiDraw.fillSmooth(g, cx, cy - 4, 5, 1, ink);
				GuiDraw.fillSmooth(g, cx + 4, cy, 1, 1, ink);
				GuiDraw.fillSmooth(g, cx - 3, cy - 5, 1, 1, ink);
			}
			case REPLACE -> {
				GuiDraw.fillSmooth(g, cx - 6, cy - 5, 5, 5, ink);
				GuiDraw.border(g, cx + 1, cy, 5, 5, ink, 1f);
				GuiDraw.stroke(g, cx - 3.5f, cy + 2, cx - 3.5f, cy + 4.5f, 1f, ink);
				GuiDraw.stroke(g, cx - 3.5f, cy + 4.5f, cx - 1, cy + 4.5f, 1f, ink);
				GuiDraw.stroke(g, cx + 1, cy - 4.5f, cx + 3.5f, cy - 4.5f, 1f, ink);
				GuiDraw.stroke(g, cx + 3.5f, cy - 4.5f, cx + 3.5f, cy - 2, 1f, ink);
			}
		}
	}

	// ------------------------------------------------------------------ viewport overlay

	private void drawViewportOverlay(float x, float y, float w, float h) {
		String state = WorldEditor.tool().label;
		if (!StrayConfig.get().editorShowEdits) {
			state += " · edits hidden";
		} else if (!GhostBlocks.ready()) {
			state += " · finding out where you are";
		}
		chip(state, x + 6, y + 6);
		var hover = WorldEditor.hover();
		if (hover != null && !WorldEditor.looking()) {
			var pos = hover.getBlockPos();
			chip(WorldEditor.name(GhostBlocks.shown(pos)) + "  " + pos.getX() + " " + pos.getY() + " " + pos.getZ(), x + 6, y + h - 20);
		}
		String message = WorldEditor.status();
		if (!message.isEmpty()) {
			String fit = clip(message, w - 24, true);
			chip(fit, x + (w - sw(fit) - 12) / 2f, y + h - 38);
		}
		drawAxes(x + w - 24, y + 24, 12);
	}

	/** The navigation gizmo in the corner: world axes as seen from the camera. */
	private void drawAxes(float cx, float cy, float r) {
		Camera camera = Minecraft.getInstance().gameRenderer.mainCamera();
		Vector3fc left = camera.leftVector();
		Vector3fc up = camera.upVector();
		Vector3fc forward = camera.forwardVector();
		GuiDraw.circle(g, cx, cy, r + 6, 0x60000000 | SignatureLook.BG & 0xFFFFFF);
		float[][] axes = {{1, 0, 0}, {0, 1, 0}, {0, 0, 1}, {-1, 0, 0}, {0, -1, 0}, {0, 0, -1}};
		int[] colors = {0xFFE5484D, 0xFF8BC34A, 0xFF4A90E2};
		String[] names = {"X", "Y", "Z"};
		Integer[] order = {0, 1, 2, 3, 4, 5};
		// Far ends first so the near ones draw on top.
		Arrays.sort(order, (a, b) -> Float.compare(dot(axes[b], forward), dot(axes[a], forward)));
		for (int i : order) {
			float[] axis = axes[i];
			float sx = cx - dot(axis, left) * r;
			float sy = cy - dot(axis, up) * r;
			int color = colors[i % 3];
			if (i < 3) {
				GuiDraw.stroke(g, cx, cy, sx, sy, 1.5f, color);
				GuiDraw.circle(g, sx, sy, 4.5f, color);
				small(names[i], sx - sw(names[i]) / 2f, sy - 5, 10, 0xFF0E0E0E);
			} else {
				GuiDraw.circle(g, sx, sy, 3f, (color & 0xFFFFFF) | 0x70000000);
			}
		}
	}

	private static float dot(float[] axis, Vector3fc v) {
		return axis[0] * v.x() + axis[1] * v.y() + axis[2] * v.z();
	}

	// ------------------------------------------------------------------ properties panel

	private void drawPanel(float x, float y, float w, float h) {
		boolean clipped = GuiDraw.scissor(g, x, y, w, h);
		window = panel = new Rect(x, y, w, h);
		panelScroll = Mth.clamp(panelScroll, 0, Math.max(0, panelContent - h));
		rules = Rect.NONE;
		float cy = y - panelScroll;
		WorldEditor.Tool tool = WorldEditor.tool();
		cy = section(S_TOOL, tool.label, "", x, cy, w, this::toolOptions);
		if (tool == WorldEditor.Tool.SELECT || tool == WorldEditor.Tool.WAND || WorldEditor.hasSelection()) {
			cy = section(S_SELECTION, "Selection", WorldEditor.hasSelection() ? WorldEditor.selectionText() : "none", x, cy, w, this::selectionOptions);
		}
		float configsAt = cy + panelScroll - y;
		cy = section(S_CONFIGS, "Configs", "", x, cy, w, this::configs);
		cy = section(S_RULES, "Replace rules", String.valueOf(GhostBlocks.rules().size()), x, cy, w, this::rules);
		cy = section(S_PLACE, "This place", GhostBlocks.placedCount() + " blocks", x, cy, w, this::place);
		panelContent = cy + panelScroll - y;
		if (findConfigs) {
			findConfigs = false;
			panelScroll = configsAt;
		}
		if (panelContent > h) {
			float barH = Math.max(12, h * h / panelContent);
			float barY = y + 2 + (h - 4 - barH) * (panelScroll / Math.max(1, panelContent - h));
			GuiDraw.roundedFine(g, x + w - 4, barY, 2, barH, 1, SignatureLook.LINE_HOT);
		}
		window = null;
		if (clipped) {
			GuiDraw.disableScissor(g);
		}
	}

	private float place(float x, float y, float w) {
		boolean shown = StrayConfig.get().editorShowEdits;
		txt("Show edits", x, y, BUTTON, TEXT);
		SignatureLook.toggle(g, x + w - 22, y + (BUTTON - 11) / 2f, 22, 11, SignatureLook.spring("editor:shown", shown));
		addHit(x, y, w, BUTTON, () -> GhostBlocks.setShown(!shown));
		y += BUTTON + 3;
		button(x, y, w, BUTTON, confirmClear ? "Click again to clear" : "Clear all edits here", RED, false, () -> {
			if (confirmClear) {
				GhostBlocks.clearArea();
				WorldEditor.forgetHistory();
				WorldEditor.say("Cleared every edit here");
			}
			confirmClear = !confirmClear;
		});
		return y + BUTTON;
	}

	/** CB block configs and Stray builds: bring one in, share yours, the ones in the folder. */
	private float configs(float x, float y, float w) {
		button(x, y, w, BUTTON, "Import config file", TEXT, true, () ->
			FilePicker.open("Import a cb config or Stray build", "Config", "json",
				path -> {
					if (path != null) {
						WorldEditor.importBuild(() -> GhostBlocks.readBuild(path), path.getFileName().toString());
					}
				},
				WorldEditor::say)
		);
		y += BUTTON + 3;
		y = buttons(x, y, w, "Paste code", () -> {
			String clip = minecraft.keyboardHandler.getClipboard();
			WorldEditor.importBuild(() -> GhostBlocks.readBuild(clip), "clipboard");
		}, "Open folder", () -> {
			try {
				Files.createDirectories(GhostBlocks.sharedDir());
			} catch (IOException ignored) {
			}
			//? if >=26.3 {
			Blaze3D.openPath(GhostBlocks.sharedDir());
			//?} else {
			/*net.minecraft.util.Util.getPlatform().openPath(GhostBlocks.sharedDir());*///?}
		});
		y = button(x, y, w, "Export and copy code", WorldEditor::exportBuild) + 2;
		if (System.currentTimeMillis() - sharedAt > 2000) {
			sharedAt = System.currentTimeMillis();
			sharedFiles = GhostBlocks.sharedFiles();
		}
		if (sharedFiles.isEmpty()) {
			return wrapText("Takes cb configs (.json) and Stray builds. Files you put in the folder show up here.", x, y, w, dim());
		}
		for (int i = 0; i < Math.min(6, sharedFiles.size()); i++) {
			Path file = sharedFiles.get(i);
			String name = file.getFileName().toString().replaceFirst("\\.json$", "");
			boolean hover = hot(x, y, w, 14);
			if (hover) {
				GuiDraw.roundedFine(g, x - 3, y, w + 6, 14, SignatureLook.CONTROL_R, SignatureLook.PICKED);
			}
			small(clip(name, w - sw("Add") - 8, true), x, y, 14, hover ? TEXT : dim());
			small("Add", x + w - sw("Add"), y, 14, hover ? SignatureLook.accent() : faint());
			addHit(x - 3, y, w + 6, 14, () -> WorldEditor.importBuild(() -> GhostBlocks.readBuild(file), name));
			y += 14;
		}
		return y;
	}

	private interface Content {
		/** Draws from {@code y} down and returns where it ends. */
		float draw(float x, float y, float w);
	}

	/** A part of the panel: its title row folds it, with a short value on the right. */
	private float section(int index, String title, String value, float x, float y, float w, Content content) {
		float h = 20;
		boolean hover = hot(x, y, w, h);
		if (index != S_TOOL) {
			GuiDraw.fillSmooth(g, x, y, w, GuiDraw.pixel(), SignatureLook.LINE);
		}
		boolean lit = index == S_CONFIGS && System.currentTimeMillis() - configsLitAt < 1500;
		chevron(x + PAD + 2, y + h / 2f, collapsed[index] ? 0 : 1, hover ? TEXT : dim());
		txt(title, x + PAD + 9, y, h, lit ? SignatureLook.accent() : TEXT);
		small(value, x + w - PAD - sw(value), y, h, dim());
		addHit(x, y, w, h, () -> collapsed[index] = !collapsed[index]);
		return collapsed[index] ? y + h : content.draw(x + PAD, y + h, w - PAD * 2) + (index == S_TOOL ? 6 : 8);
	}

	private float toolOptions(float x, float y, float w) {
		WorldEditor.Tool tool = WorldEditor.tool();
		if (tool == WorldEditor.Tool.PAINT) {
			txt("Brush", x, y, BUTTON, TEXT);
			stepper(x + w - 74, y, 74, BUTTON, String.valueOf(WorldEditor.brushSize() * 2 + 1), () -> WorldEditor.brush(-1), () -> WorldEditor.brush(1));
			y += BUTTON + 3;
		}
		for (int i = 0; i < tool.keys.length; i += 2) {
			y = keyLine(tool.keys[i], tool.keys[i + 1], x, y, w);
		}
		return tool.help == null ? y : wrapText(tool.help, x, y + 2, w, dim());
	}

	private float selectionOptions(float x, float y, float w) {
		y = buttons(x, y, w,
			"Fill  F", () -> WorldEditor.fillSelection(WorldEditor.palette()),
			"Replace  R", WorldEditor::replaceInSelection);
		return buttons(x, y, w,
			"Delete  X", () -> WorldEditor.fillSelection(Blocks.AIR.defaultBlockState()),
			"Restore", () -> WorldEditor.fillSelection(null)) - 3;
	}

	private float rules(float x, float y, float w) {
		List<GhostBlocks.Rule> rules = GhostBlocks.rules();
		if (rules.isEmpty()) {
			return wrapText("None yet. The Replace all tool makes them.", x, y, w, dim());
		}
		float h = Math.min(rules.size(), 5) * RULE_ROW + 4;
		SignatureLook.control(g, x, y, w, h, false, false);
		this.rules = new Rect(x, y, w, h);
		rulesScroll = Mth.clamp(rulesScroll, 0, Math.max(0, rules.size() * RULE_ROW + 4 - h));
		Rect outer = window;
		window = new Rect(x, y + 1, w, h - 2).cut(outer);
		boolean clipped = GuiDraw.scissor(g, x, y + 1, w, h - 2);
		for (int i = 0; i < rules.size(); i++) {
			GhostBlocks.Rule rule = rules.get(i);
			float ry = Math.round(y + 2 + i * RULE_ROW - rulesScroll);
			if (ry + RULE_ROW < y || ry > y + h) {
				continue;
			}
			boolean hover = hot(x, ry, w, RULE_ROW);
			if (hover) {
				GuiDraw.roundedFine(g, x + 2, ry, w - 4, RULE_ROW, SignatureLook.CONTROL_R, SignatureLook.PICKED);
			}
			g.item(EditorHud.icon(rule.from.defaultBlockState()), (int) x + 4, (int) ry + 2);
			chevron(x + 25, ry + RULE_ROW / 2f, 0, dim());
			g.item(EditorHud.icon(rule.to), (int) x + 30, (int) ry + 2);
			small(clip(EditorHud.label(rule.to), w - 50 - RULE_ROW, true), x + 50, ry, RULE_ROW, hover ? TEXT : dim());
			float bx = x + w - RULE_ROW + 2;
			int color = hot(bx, ry, RULE_ROW - 2, RULE_ROW) ? RED : dim();
			float cx = bx + RULE_ROW / 2f - 2;
			float cy = ry + RULE_ROW / 2f;
			GuiDraw.stroke(g, cx - 2.2f, cy - 2.2f, cx + 2.2f, cy + 2.2f, 1f, color);
			GuiDraw.stroke(g, cx - 2.2f, cy + 2.2f, cx + 2.2f, cy - 2.2f, 1f, color);
			addHit(bx, ry, RULE_ROW - 2, RULE_ROW, () -> WorldEditor.removeRule(rule.from));
		}
		window = outer;
		if (clipped) {
			GuiDraw.disableScissor(g);
		}
		return y + h;
	}

	private float keyLine(String what, String keys, float x, float y, float w) {
		small(what, x, y, 12, dim());
		float kw = sw(keys) + 8;
		SignatureLook.control(g, x + w - kw, y, kw, 12, false, false);
		small(keys, x + w - kw + 4, y, 12, TEXT);
		return y + 14;
	}

	private float wrapText(String text, float x, float y, float w, int color) {
		String row = "";
		for (String word : text.split(" ")) {
			String next = row.isEmpty() ? word : row + " " + word;
			if (!row.isEmpty() && sw(next) > w) {
				small(row, x, y, 10, color);
				y += 10;
				row = word;
			} else {
				row = next;
			}
		}
		small(row, x, y, 10, color);
		return y + 10;
	}

	// ------------------------------------------------------------------ block browser

	private void drawBrowser(float x, float y, float w, float h) {
		float headH = 26;
		float px = x + PAD;
		txt("Palette", px, y, headH, dim());
		px = Math.round(px + tw("Palette") + 7);
		float sy = y + (headH - CELL) / 2f;
		String tip = null;
		float tipX = 0;
		for (int i = 0; i < WorldEditor.SLOTS; i++) {
			float sx = px + i * (CELL + 2);
			boolean hover = hot(sx, sy, CELL, CELL);
			SignatureLook.control(g, sx, sy, CELL, CELL, hover, i == WorldEditor.slot());
			g.item(EditorHud.icon(WorldEditor.paletteAt(i)), (int) sx + 1, (int) sy + 1);
			int index = i;
			addHit(sx, sy, CELL, CELL, () -> WorldEditor.setSlot(index));
			if (hover) {
				tip = (i + 1) + "  " + EditorHud.label(WorldEditor.paletteAt(i));
				tipX = sx;
			}
		}
		float paletteEnd = px + WorldEditor.SLOTS * (CELL + 2) + 6;
		float searchW = Math.min(150, x + w - PAD - paletteEnd);
		float searchX = x + w - searchW - PAD;
		if (searchX - paletteEnd > 30) {
			txt(clip(EditorHud.label(WorldEditor.palette()), searchX - paletteEnd - 8, false), paletteEnd, y, headH, TEXT);
		}
		drawSearch(searchX, y + (headH - BUTTON) / 2f, searchW, BUTTON);
		GuiDraw.fillSmooth(g, x, y + headH, w, GuiDraw.pixel(), SignatureLook.LINE);

		float catW = 62;
		float bodyY = y + headH + 1;
		float bodyH = h - headH - 2;
		float catRow = (bodyH - 6) / CATEGORIES.length;
		float cy = bodyY + 3;
		for (int i = 0; i < CATEGORIES.length; i++) {
			boolean on = i == category;
			boolean hover = hot(x + 4, cy, catW - 8, catRow);
			if (on || hover) {
				GuiDraw.roundedFine(g, x + 4, cy, catW - 8, catRow, Math.min(SignatureLook.CONTROL_R, catRow / 2f), SignatureLook.PICKED);
			}
			small(CATEGORIES[i], x + PAD, cy, catRow, on ? SignatureLook.accent() : hover ? TEXT : dim());
			int index = i;
			addHit(x + 4, cy, catW - 8, catRow, () -> {
				category = index;
				scroll = 0;
			});
			cy += catRow;
		}
		GuiDraw.fillSmooth(g, x + catW, bodyY, GuiDraw.pixel(), bodyH, SignatureLook.LINE);
		drawGrid(x + catW + 4, bodyY, w - catW - 8, bodyH);
		if (tip != null) {
			tooltip(tip, tipX, y - 12);
		}
	}

	private void drawSearch(float x, float y, float w, float h) {
		SignatureLook.field(g, x, y, w, h, hot(x, y, w, h), searchFocused);
		if (searchFocused) {
			TextKeys.mark(g, SEARCH_KEY, x, y, w, h);
		}
		float cy = y + h / 2f;
		GuiDraw.circle(g, x + 8.5f, cy - 0.5f, 3f, dim());
		GuiDraw.circle(g, x + 8.5f, cy - 0.5f, 2f, SignatureLook.RAISED);
		GuiDraw.stroke(g, x + 10.5f, cy + 1.5f, x + 12.5f, cy + 3.5f, 1f, dim());
		boolean empty = search.isEmpty() && !searchFocused;
		boolean caret = searchFocused && !TextKeys.isSelected(SEARCH_KEY) && (System.currentTimeMillis() / 530) % 2 == 0;
		txt(clip(empty ? "Search blocks" : caret ? TextKeys.withCaret(searchField, search) : search, w - 22, false), x + 17, y, h, empty ? faint() : TEXT);
		if (empty && tw("Search blocks") + sw("Ctrl F") + 32 < w) {
			small("Ctrl F", x + w - 6 - sw("Ctrl F"), y, h, faint());
		}
		addHit(x, y, w, h, () -> searchFocused = true);
	}

	private void drawGrid(float x, float y, float w, float h) {
		grid = new Rect(x, y, w, h);
		List<BlockState> blocks = filtered();
		int cols = Math.max(1, (int) ((w - 2) / (CELL + 1)));
		int rows = (blocks.size() + cols - 1) / cols;
		scroll = Mth.clamp(scroll, 0, Math.max(0, rows * (CELL + 1) + 5 - h));
		if (blocks.isEmpty()) {
			String none = clip(category == 5 && search.isBlank() ? "Blocks you choose show up here" : "Nothing matches \"" + search + "\"", w - 8, false);
			txt(none, x + (w - tw(none)) / 2f, y, h, dim());
			return;
		}
		boolean clipped = GuiDraw.scissor(g, x, y, w, h);
		window = grid;
		int first = (int) (scroll / (CELL + 1));
		int last = Math.min(rows - 1, (int) ((scroll + h) / (CELL + 1)) + 1);
		Block current = WorldEditor.palette().getBlock();
		BlockState hovered = null;
		float hoverX = 0;
		float hoverY = 0;
		for (int index = first * cols; index < Math.min(blocks.size(), (last + 1) * cols); index++) {
			BlockState state = blocks.get(index);
			float bx = x + 1 + index % cols * (CELL + 1);
			float by = Math.round(y + 3 + index / cols * (CELL + 1) - scroll);
			boolean hover = hot(bx, by, CELL, CELL);
			boolean on = state.getBlock() == current;
			if (on || hover) {
				SignatureLook.control(g, bx, by, CELL, CELL, hover, on);
			}
			if (hover) {
				hovered = state;
				hoverX = bx;
				hoverY = by;
			}
			g.item(EditorHud.icon(state), (int) bx + 1, (int) by + 1);
			addHit(bx, by, CELL, CELL, () -> choose(state));
		}
		window = null;
		if (clipped) {
			GuiDraw.disableScissor(g);
		}
		if (hovered != null) {
			tooltip(EditorHud.label(hovered), hoverX, hoverY - 17);
		}
	}

	private void choose(BlockState state) {
		WorldEditor.setPalette(WorldEditor.slot(), state);
		RECENT.remove(state);
		RECENT.addFirst(state);
		if (RECENT.size() > 40) {
			RECENT.removeLast();
		}
		if (category == 5) {
			shownFor = null;
		}
	}

	private List<BlockState> filtered() {
		String query = search.toLowerCase(Locale.ROOT).trim();
		String key = query + "\u0000" + category + "\u0000" + (category == 5 ? RECENT.hashCode() : 0);
		if (key.equals(shownFor)) {
			return shown;
		}
		shownFor = key;
		shown = new ArrayList<>();
		for (BlockState state : category == 5 ? RECENT : blocks()) {
			String id = WorldEditor.id(state.getBlock());
			boolean matches = id.replace('_', ' ').contains(query) || id.contains(query)
				|| WorldEditor.name(state).toLowerCase(Locale.ROOT).contains(query);
			if (matches && (category == 0 || category == 5 || category(id) == category)) {
				shown.add(state);
			}
		}
		return shown;
	}

	private static List<BlockState> blocks() {
		if (allBlocks == null) {
			allBlocks = new ArrayList<>(List.of(
				Blocks.AIR.defaultBlockState(), Blocks.WATER.defaultBlockState(), Blocks.LAVA.defaultBlockState()));
			for (Block block : BuiltInRegistries.BLOCK) {
				if (block.asItem() != Items.AIR) {
					allBlocks.add(block.defaultBlockState());
				}
			}
		}
		return allBlocks;
	}

	private static final String[] NATURE = {"log", "leaves", "dirt", "grass", "sand", "gravel", "_ore", "flower", "mushroom", "coral", "ice",
		"snow", "moss", "clay", "netherrack", "end_stone", "sapling", "vine", "tulip", "fern", "bush", "root", "mud", "podzol", "mycelium",
		"basalt", "stem", "wart", "kelp", "lily", "cactus", "bamboo", "dripstone", "amethyst", "calcite", "tuff", "deepslate", "obsidian",
		"bedrock", "water", "lava", "pumpkin", "melon", "hay", "allium", "orchid", "daisy", "poppy", "dandelion", "rose", "lilac", "peony"};
	private static final String[] COLOR = {"wool", "concrete", "terracotta", "stained", "carpet", "_bed", "banner", "shulker", "candle"};
	private static final String[] LIGHT = {"lantern", "glowstone", "torch", "lamp", "froglight", "shroomlight", "campfire", "beacon", "end_rod",
		"sea_pickle", "glow_lichen", "light"};

	/** Made of a natural material, but a building block all the same. */
	private static final String[] WORKED = {"brick", "polished", "stairs", "slab", "wall", "planks", "tiles"};

	private static int category(String id) {
		if (has(id, LIGHT)) {
			return 4;
		}
		if (has(id, COLOR)) {
			return 3;
		}
		return has(id, NATURE) && !has(id, WORKED) ? 2 : 1;
	}

	private static boolean has(String id, String[] parts) {
		for (String part : parts) {
			if (id.contains(part)) {
				return true;
			}
		}
		return false;
	}

	// ------------------------------------------------------------------ status bar

	private void drawStatus(float x, float y, float w) {
		String hint = WorldEditor.looking()
			? "Looking around · WASD fly · Space/Shift up/down · let go of RMB to return"
			: WorldEditor.tool().hint;
		String right = "N panel · Esc exits";
		small(clip(hint, w - sw(right) - 16, true), x, y, STATUS_H, dim());
		small(right, x + w - sw(right), y, STATUS_H, dim());
	}

	// ------------------------------------------------------------------ input

	private final TextKeys.Field searchField = new TextKeys.Field(SEARCH_KEY, () -> search, value -> {
		search = value;
		scroll = 0;
	}, 40);

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubled) {
		double mx = event.x();
		double my = event.y();
		if (viewport.contains(mx, my)) {
			searchFocused = false;
			confirmClear = false;
			int which = MouseButtons.left(event) ? 0 : MouseButtons.right(event) ? 1 : MouseButtons.middle(event) ? 2 : -1;
			if (which >= 0) {
				WorldEditor.overViewport(true);
				WorldEditor.viewportPress(which, event.hasControlDownWithQuirk(), event.hasShiftDown());
			}
			return true;
		}
		if (!MouseButtons.left(event)) {
			return true;
		}
		boolean wasConfirm = confirmClear;
		boolean wasSearch = searchFocused;
		searchFocused = false;
		for (int i = hits.size() - 1; i >= 0; i--) {
			Hit hit = hits.get(i);
			if (hit.area.contains(mx, my)) {
				hit.click.run();
				confirmClear &= !wasConfirm;
				if (!searchFocused && wasSearch) {
					TextKeys.clear();
				}
				return true;
			}
		}
		confirmClear = false;
		return true;
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent event) {
		if (MouseButtons.left(event)) {
			WorldEditor.viewportRelease();
		}
		return true;
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
		if (scrollY == 0) {
			return true;
		}
		if (grid.contains(mouseX, mouseY)) {
			scroll -= (float) scrollY * (CELL + 1) * 2;
			return true;
		}
		if (rules.contains(mouseX, mouseY) && GhostBlocks.rules().size() * RULE_ROW + 4 > rules.h) {
			rulesScroll -= (float) scrollY * RULE_ROW;
			return true;
		}
		if (panelOpen && panel.contains(mouseX, mouseY)) {
			panelScroll -= (float) scrollY * 16;
			return true;
		}
		if (viewport.contains(mouseX, mouseY)) {
			WorldEditor.viewportScroll(scrollY, ctrlDown());
			return true;
		}
		WorldEditor.setSlot(WorldEditor.slot() + (scrollY > 0 ? -1 : 1));
		return true;
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (searchFocused) {
			if (event.isEscape() || event.key() == InputConstants.KEY_RETURN || event.key() == InputConstants.KEY_NUMPADENTER) {
				searchFocused = false;
				TextKeys.clear();
				return true;
			}
			TextKeys.key(event, searchField);
			return true;
		}
		if (event.isEscape()) {
			onClose();
			return true;
		}
		if (event.key() == InputConstants.KEY_N && !event.hasControlDownWithQuirk()) {
			panelOpen = !panelOpen;
			return true;
		}
		if (event.hasControlDownWithQuirk() && event.key() == InputConstants.KEY_F) {
			searchFocused = true;
			return true;
		}
		WorldEditor.key(event.key(), event.hasControlDownWithQuirk(), event.hasShiftDown(), event.hasAltDown());
		// Movement keys and the rest need nothing here: Freecam reads them directly.
		return true;
	}

	@Override
	public boolean charTyped(CharacterEvent event) {
		String typed = event.codepointAsString();
		if (searchFocused && event.isAllowedChatCharacter() && !typed.isEmpty() && typed.charAt(0) >= 32) {
			TextKeys.type(typed, searchField);
		}
		return true;
	}

	private record Rect(float x, float y, float w, float h) {
		static final Rect NONE = new Rect(0, 0, 0, 0);

		boolean contains(double mx, double my) {
			return GuiDraw.hovered(mx, my, x, y, w, h);
		}

		/** The part of it inside {@code other}; empty (no size) when there is none. */
		Rect cut(Rect other) {
			float left = Math.max(x, other.x);
			float top = Math.max(y, other.y);
			return new Rect(left, top, Math.min(x + w, other.x + other.w) - left, Math.max(0, Math.min(y + h, other.y + other.h) - top));
		}
	}

	private record Hit(Rect area, Runnable click) {
	}
}
