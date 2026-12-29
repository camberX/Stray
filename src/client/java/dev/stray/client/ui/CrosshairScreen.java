package dev.stray.client.ui;

import com.mojang.blaze3d.platform.InputConstants;
import dev.stray.client.config.StrayConfig;
import dev.stray.client.input.MouseButtons;
import dev.stray.client.render.GuiDraw;
import dev.stray.client.visual.Crosshair;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.function.DoubleConsumer;

/**
 * Draw your own crosshair: a pixel canvas with a brush, eraser, fill and mirroring, next to a
 * preview at its real size and the sliders for how it shows in game.
 */
public final class CrosshairScreen extends SubScreen {
	private enum Tool {
		DRAW("Draw"), ERASE("Erase"), FILL("Fill"), PICK("Pick colour");

		final String label;

		Tool(String label) {
			this.label = label;
		}
	}

	private static final String[] MIRROR = {"Off", "Left/right", "Up/down", "Both"};
	private static final float PREVIEW_H = 54f;
	private static final int MAX_UNDO = 50;

	/** Kept while the game runs, so reopening the editor goes on with the same brush. */
	private static int brush = 0xFFFFFFFF;
	private static int mirror = 3;

	private final StrayConfig config = StrayConfig.get();
	private final Deque<Crosshair.Design> undo = new ArrayDeque<>();
	private final Deque<Crosshair.Design> redo = new ArrayDeque<>();
	private Crosshair.Design design = Crosshair.design().copy();
	private Tool tool = Tool.DRAW;
	private String status = "";
	private boolean failed;

	/** The canvas as last drawn. */
	private float canvasX;
	private float canvasY;
	private float cell = 1f;
	/** A stroke in progress, whether it erases, and the pixel it was on last. */
	private boolean painting;
	private boolean erasing;
	private int lastX;
	private int lastY;

	// Kept, not made anew every frame: dragging goes on with the same setter.
	private final DoubleConsumer scale = t -> config.crosshairScale = 1 + (int) Math.round(t * (Crosshair.MAX_SCALE - 1));
	private final DoubleConsumer opacity = t -> config.crosshairOpacity = Math.round(5f + (float) t * 95f) / 100f;
	private final DoubleConsumer outline = t -> config.crosshairOutline = (int) Math.round(t * Crosshair.MAX_OUTLINE);
	private final DoubleConsumer canvas = t -> resize(Crosshair.MIN_SIZE + 2 * (int) Math.round(t * (Crosshair.MAX_SIZE - Crosshair.MIN_SIZE) / 2.0));

	public CrosshairScreen(Screen parent) {
		super("Custom crosshair", parent, 500);
	}

	@Override
	protected void save() {
		config.save();
	}

	// ------------------------------------------------------------------ drawing

	@Override
	protected float body(float x, float y, float w) {
		y = presets(x, y, w) + GAP;
		float after = GAP + BUTTON + 6f + 12f;
		float side = Math.max(80f, Math.min(w * 0.46f, room(y, after)));
		canvas(x, y, side);
		float rx = x + side + 12f;
		float rw = w - side - 12f;
		preview(rx, y, rw);
		scrollArea("crosshair", rx, y + PREVIEW_H + GAP, rw, side - PREVIEW_H - GAP, this::settings);
		y += side + GAP;
		y = buttons(x, y, w, new Object[][] {
			{"Undo", Style.SECONDARY, undo.isEmpty() ? null : (Runnable) () -> step(undo, redo)},
			{"Redo", Style.SECONDARY, redo.isEmpty() ? null : (Runnable) () -> step(redo, undo)},
			{"Clear", Style.DANGER, (Runnable) () -> replace(Crosshair.blank(design.size()))}
		}, new Object[][] {
			{"Copy code", Style.SECONDARY, (Runnable) this::copyCode},
			{"Paste code", Style.SECONDARY, (Runnable) this::pasteCode}
		});
		String line = !status.isEmpty() ? status : config.crosshairEnabled
			? "Left click draws, right click erases." : "Left click draws, right click erases. The crosshair is off for now.";
		return hint(line, x, y + 6f, w, failed);
	}

	private float presets(float x, float y, float w) {
		float cx = x;
		for (int i = 0; i < Crosshair.PRESETS.length; i++) {
			int preset = i;
			float cw = chipWidth(Crosshair.PRESETS[i]);
			if (cx > x && cx + cw > x + w) {
				cx = x;
				y += 21f;
			}
			chip(Crosshair.PRESETS[i], cx, y, false, () -> replace(Crosshair.preset(preset, brush)));
			cx += cw + 3f;
		}
		return y + 18f;
	}

	private void canvas(float x, float y, float side) {
		int size = design.size();
		// Whole screen pixels per cell, so the grid is even.
		float pixel = GuiDraw.pixel() / Math.max(0.01f, graphics.pose().m00());
		cell = Math.max(1f, (float) Math.floor(side / size / pixel)) * pixel;
		float used = cell * size;
		canvasX = x + (side - used) * 0.5f;
		canvasY = y + (side - used) * 0.5f;
		float[] at = GuiDraw.snap(graphics, canvasX, canvasY, used, used);
		canvasX = at[0];
		canvasY = at[1];

		GuiDraw.fill(graphics, canvasX, canvasY, used, used, 0xFF1C1F24);
		int middle = size / 2;
		// The middle row and column stand out: that is where you aim.
		GuiDraw.fill(graphics, canvasX, canvasY + middle * cell, used, cell, 0xFF272C33);
		GuiDraw.fill(graphics, canvasX + middle * cell, canvasY, cell, used, 0xFF272C33);
		for (int py = 0; py < size; py++) {
			for (int px = 0; px < size; px++) {
				int argb = design.get(px, py);
				if (argb != 0) {
					GuiDraw.fill(graphics, canvasX + px * cell, canvasY + py * cell, cell, cell, argb);
				}
			}
		}
		for (int i = 1; i < size; i++) {
			GuiDraw.fill(graphics, canvasX + i * cell, canvasY, pixel, used, 0x24FFFFFF);
			GuiDraw.fill(graphics, canvasX, canvasY + i * cell, used, pixel, 0x24FFFFFF);
		}
		GuiDraw.hairline(graphics, canvasX - pixel, canvasY - pixel, used + pixel * 2f, used + pixel * 2f, 0f, SignatureLook.LINE_HOT);

		int hx = cellAt(mouseX, canvasX);
		int hy = cellAt(mouseY, canvasY);
		if (inside(hx, hy)) {
			boolean mirrored = tool == Tool.DRAW || tool == Tool.ERASE;
			for (int[] spot : mirrored ? spots(hx, hy) : new int[][] {{hx, hy}}) {
				GuiDraw.hairline(graphics, canvasX + spot[0] * cell, canvasY + spot[1] * cell, cell, cell, 0f, SignatureLook.accent());
			}
		}
	}

	/** At its real size over dark, bright and busy ground, as it will look in game. */
	private void preview(float x, float y, float w) {
		int[] ground = {0xFF14171F, 0xFF7FA8E8, 0xFF5B7F3C};
		float third = w / ground.length;
		for (int i = 0; i < ground.length; i++) {
			GuiDraw.fill(graphics, x + third * i, y, third, PREVIEW_H, ground[i]);
		}
		if (GuiDraw.scissor(graphics, x, y, w, PREVIEW_H)) {
			var pose = graphics.pose();
			float screen = 1f / GuiDraw.pixel();
			for (int i = 0; i < ground.length; i++) {
				float px = pose.m20() + (x + third * (i + 0.5f)) * pose.m00();
				float py = pose.m21() + (y + PREVIEW_H * 0.5f) * pose.m11();
				Crosshair.draw(graphics, Math.round(px * screen), Math.round(py * screen), config.crosshairMob && i == 2);
			}
			GuiDraw.disableScissor(graphics);
		}
		GuiDraw.hairline(graphics, x, y, w, PREVIEW_H, 0f, SignatureLook.LINE);
	}

	private float settings(float x, float y, float w) {
		y = toggleRow("Use this crosshair", config.crosshairEnabled, x + 4f, y, w - 8f, on -> config.crosshairEnabled = on);
		y = section("Tool", x, y + 4f);
		float cx = x;
		for (Tool one : Tool.values()) {
			float cw = chipWidth(one.label);
			if (cx > x && cx + cw > x + w) {
				cx = x;
				y += 21f;
			}
			chip(one.label, cx, y, tool == one, () -> tool = one);
			cx += cw + 3f;
		}
		y += 18f + 3f;
		y = colorPicker("brush", "Brush", brush & 0xFFFFFF, brush >>> 24, x, y, w,
			rgb -> brush = brush & 0xFF000000 | rgb & 0xFFFFFF, alpha -> brush = Math.max(1, alpha) << 24 | brush & 0xFFFFFF);
		y = section("Mirror", x, y + 4f);
		cx = x;
		for (int i = 0; i < MIRROR.length; i++) {
			int pick = i;
			float cw = chipWidth(MIRROR[i]);
			if (cx > x && cx + cw > x + w) {
				cx = x;
				y += 21f;
			}
			chip(MIRROR[i], cx, y, mirror == i, () -> mirror = pick);
			cx += cw + 3f;
		}
		y += 18f + GAP;
		y = section("Look", x, y);
		y = slider("Size", config.crosshairScale + "x", (config.crosshairScale - 1) / (float) (Crosshair.MAX_SCALE - 1), x, y, w, scale);
		y = slider("Opacity", Math.round(config.crosshairOpacity * 100f) + "%", (config.crosshairOpacity - 0.05f) / 0.95f, x, y, w, opacity);
		y = slider("Canvas", design.size() + " px", (design.size() - Crosshair.MIN_SIZE) / (float) (Crosshair.MAX_SIZE - Crosshair.MIN_SIZE), x, y, w, canvas);
		if (!config.crosshairInvert) {
			y = slider("Outline", config.crosshairOutline == 0 ? "Off" : config.crosshairOutline + " px",
				config.crosshairOutline / (float) Crosshair.MAX_OUTLINE, x, y, w, outline);
			if (config.crosshairOutline > 0) {
				y = colorPicker("outline", "Outline colour", config.crosshairOutlineColor & 0xFFFFFF, config.crosshairOutlineColor >>> 24, x, y, w,
					rgb -> config.crosshairOutlineColor = config.crosshairOutlineColor & 0xFF000000 | rgb & 0xFFFFFF,
					alpha -> config.crosshairOutlineColor = alpha << 24 | config.crosshairOutlineColor & 0xFFFFFF);
			}
		}
		y = toggleRow("Invert what's behind it", config.crosshairInvert, x + 4f, y, w - 8f, on -> config.crosshairInvert = on);
		y = toggleRow("Other colour on mobs", config.crosshairMob, x + 4f, y, w - 8f, on -> config.crosshairMob = on);
		if (config.crosshairMob) {
			y = colorPicker("mob", "Colour on mobs", config.crosshairMobColor, 255, x, y, w, rgb -> config.crosshairMobColor = rgb & 0xFFFFFF, null);
		}
		return y + 2f;
	}

	// ------------------------------------------------------------------ painting

	private int cellAt(double mouse, float start) {
		return (int) Math.floor((mouse - start) / cell);
	}

	private boolean inside(int x, int y) {
		return x >= 0 && y >= 0 && x < design.size() && y < design.size();
	}

	/** The pixel and its mirror images. */
	private static int[][] spots(int x, int y, int size, int mirror) {
		int mx = size - 1 - x;
		int my = size - 1 - y;
		return switch (mirror) {
			case 1 -> new int[][] {{x, y}, {mx, y}};
			case 2 -> new int[][] {{x, y}, {x, my}};
			case 3 -> new int[][] {{x, y}, {mx, y}, {x, my}, {mx, my}};
			default -> new int[][] {{x, y}};
		};
	}

	private int[][] spots(int x, int y) {
		return spots(x, y, design.size(), mirror);
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubled) {
		boolean left = MouseButtons.left(event);
		int x = cellAt(event.x(), canvasX);
		int y = cellAt(event.y(), canvasY);
		if (!inside(x, y) || !left && !MouseButtons.right(event)) {
			return super.mouseClicked(event, doubled);
		}
		status = "";
		if (left && tool == Tool.PICK) {
			if (design.get(x, y) != 0) {
				brush = design.get(x, y);
				tool = Tool.DRAW;
			}
			return true;
		}
		remember();
		if (left && tool == Tool.FILL) {
			fill(x, y);
			Crosshair.set(design);
			return true;
		}
		painting = true;
		erasing = !left || tool == Tool.ERASE;
		lastX = x;
		lastY = y;
		paint(x, y);
		Crosshair.set(design);
		return true;
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
		if (!painting) {
			return super.mouseDragged(event, dx, dy);
		}
		int x = cellAt(event.x(), canvasX);
		int y = cellAt(event.y(), canvasY);
		// A fast move skips pixels: draw the line between them.
		int steps = Math.max(Math.abs(x - lastX), Math.abs(y - lastY));
		for (int i = 1; i <= steps; i++) {
			paint(lastX + Math.round((x - lastX) * i / (float) steps), lastY + Math.round((y - lastY) * i / (float) steps));
		}
		lastX = x;
		lastY = y;
		if (steps > 0) {
			Crosshair.set(design);
		}
		return true;
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent event) {
		painting = false;
		return super.mouseReleased(event);
	}

	private void paint(int x, int y) {
		if (!inside(x, y)) {
			return;
		}
		for (int[] spot : spots(x, y)) {
			design.set(spot[0], spot[1], erasing ? 0 : brush);
		}
	}

	/** Paints the connected area of one colour. */
	private void fill(int startX, int startY) {
		int from = design.get(startX, startY);
		if (from == brush) {
			return;
		}
		Deque<int[]> open = new ArrayDeque<>();
		open.add(new int[] {startX, startY});
		while (!open.isEmpty()) {
			int[] at = open.poll();
			if (!inside(at[0], at[1]) || design.get(at[0], at[1]) != from) {
				continue;
			}
			design.set(at[0], at[1], brush);
			open.add(new int[] {at[0] + 1, at[1]});
			open.add(new int[] {at[0] - 1, at[1]});
			open.add(new int[] {at[0], at[1] + 1});
			open.add(new int[] {at[0], at[1] - 1});
		}
	}

	// ------------------------------------------------------------------ history and codes

	/** Keeps the drawing as it is now for Undo. */
	private void remember() {
		if (undo.isEmpty() || !undo.peek().same(design)) {
			undo.push(design.copy());
			if (undo.size() > MAX_UNDO) {
				undo.removeLast();
			}
		}
		redo.clear();
	}

	private void replace(Crosshair.Design next) {
		remember();
		status = "";
		design = next;
		Crosshair.set(design);
	}

	private void step(Deque<Crosshair.Design> from, Deque<Crosshair.Design> to) {
		if (from.isEmpty() || painting) {
			return;
		}
		to.push(design.copy());
		design = from.pop();
		status = "";
		Crosshair.set(design);
	}

	/** The size the canvas had before dragging its slider, so shrinking and growing back loses nothing. */
	private Crosshair.Design beforeResize;

	private void resize(int size) {
		if (size == design.size()) {
			return;
		}
		if (beforeResize == null || !beforeResize.resized(design.size()).same(design)) {
			beforeResize = design.copy();
			remember();
		}
		design = beforeResize.resized(size);
		Crosshair.set(design);
	}

	private void copyCode() {
		minecraft.keyboardHandler.setClipboard(design.code());
		failed = false;
		status = "Copied. Anyone with Stray can paste it here.";
	}

	private void pasteCode() {
		Crosshair.Design pasted = Crosshair.parse(minecraft.keyboardHandler.getClipboard());
		if (pasted == null) {
			failed = true;
			status = "There is no crosshair code in your clipboard.";
			return;
		}
		replace(pasted);
		failed = false;
		status = "Pasted.";
	}

	@Override
	protected boolean keyFirst(KeyEvent event) {
		if (!event.hasControlDownWithQuirk()) {
			return false;
		}
		switch (event.key()) {
			case InputConstants.KEY_Z -> {
				if (event.hasShiftDown()) {
					step(redo, undo);
				} else {
					step(undo, redo);
				}
			}
			case InputConstants.KEY_Y -> step(redo, undo);
			case InputConstants.KEY_C -> copyCode();
			case InputConstants.KEY_V -> pasteCode();
			default -> {
				return false;
			}
		}
		return true;
	}
}
