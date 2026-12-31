package dev.stray.client.ui;

import com.mojang.blaze3d.platform.cursor.CursorTypes;
import dev.stray.client.config.StrayConfig;
import dev.stray.client.input.MouseButtons;
import dev.stray.client.render.GuiDraw;
import dev.stray.client.render.HudGlow;
import dev.stray.client.render.HudLayout;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

import java.util.ArrayList;
import java.util.List;

public class HudEditorScreen extends Screen {
	private static final float BAR_W = 268;
	private static final float INSPECT_W = 248;
	private static final float INSPECT_H = 38;
	private static final float DOCK_H = 12;
	private static final float SLIDER_W = 110;

	private HudLayout.Id selected;
	private HudLayout.Id dragging;
	private boolean scaling;
	private float grabX;
	private float grabY;
	private HudLayout.Snap snap;
	private float inspectX;
	private float inspectY;
	private float sliderX;

	public HudEditorScreen() {
		super(Component.literal("HUD Editor"));
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
	}

	/** Only the elements that are turned on (and the one being dragged). */
	private List<HudLayout.Box> shown(int guiW, int guiH) {
		List<HudLayout.Box> out = new ArrayList<>();
		for (HudLayout.Box box : HudLayout.boxes(font, guiW, guiH)) {
			if (HudLayout.enabled(box.id()) || box.id() == dragging) {
				out.add(box);
			}
		}
		return out;
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
		int guiW = graphics.guiWidth();
		int guiH = graphics.guiHeight();
		List<HudLayout.Box> boxes = shown(guiW, guiH);

		GuiDraw.fill(graphics, 0, 0, guiW, guiH, 0x22000000);
		if (dragging == null && !scaling) {
			// Stays put while something is being moved, so the bar does not jump under the cursor.
			barY = freeBarY(boxes, guiW, guiH);
		}
		drawBar(graphics, mouseX, mouseY, guiW);

		if (snap != null) {
			if (snap.vLine() != null) {
				GuiDraw.fill(graphics, snap.vLine(), 0, 1, guiH, Theme.withAlpha(Theme.ACCENT, 160));
			}
			if (snap.hLine() != null) {
				GuiDraw.fill(graphics, 0, snap.hLine(), guiW, 1, Theme.withAlpha(Theme.ACCENT, 160));
			}
		}

		boolean hovered = false;
		for (HudLayout.Box box : boxes) {
			boolean on = selected == box.id() || dragging == box.id() || box.contains(mouseX, mouseY);
			if (on && dragging == null && !scaling) {
				hovered = true;
			}
			if (!HudLayout.enabled(box.id())) {
				GuiDraw.roundedFine(graphics, box.x(), box.y(), box.w(), box.h(), SignatureLook.CONTROL_R, 0x80000000 | (SignatureLook.BG & 0xFFFFFF));
				GuiDraw.small(graphics, font, box.id().label, box.x() + 6, box.y() + 4, Theme.MUTED);
			}
			int outline = dragging == box.id() || selected == box.id()
				? Theme.ACCENT
				: on ? Theme.withAlpha(Theme.ACCENT, 200) : Theme.withAlpha(Theme.TEXT, 50);
			GuiDraw.border(graphics, box.x() - 1, box.y() - 1, box.w() + 2, box.h() + 2, outline, selected == box.id() ? 1.5f : 1f);
			if (on) {
				String tag = box.id().label
					+ "  "
					+ Math.round(HudLayout.scale(box.id()) * 100)
					+ "%"
					+ (HudLayout.enabled(box.id()) ? "" : "  off");
				float tagW = GuiDraw.smallWidth(font, tag) + 10;
				float tagX = box.x();
				float tagY = box.y() - 14;
				if (tagY < 22) {
					tagY = box.bottom() + 3;
				}
				GuiDraw.roundedFine(graphics, tagX, tagY, tagW, 12, SignatureLook.CONTROL_R, SignatureLook.RAISED);
				GuiDraw.hairline(graphics, tagX, tagY, tagW, 12, SignatureLook.CONTROL_R, SignatureLook.LINE);
				GuiDraw.small(graphics, font, tag, tagX + 5, tagY + 1, Theme.TEXT);
			}
		}

		// Out of the way while an element is held: it covers the hotbar and what is around it.
		if (selected != null && dragging == null) {
			drawInspector(graphics, guiW, guiH);
		}

		if (hovered || dragging != null) {
			graphics.requestCursor(CursorTypes.RESIZE_ALL);
		}
	}

	private void drawBar(GuiGraphicsExtractor graphics, int mouseX, int mouseY, int guiW) {
		float h = 20;
		float x = (guiW - BAR_W) * 0.5f;
		float y = barY;
		SignatureLook.window(graphics, x, y, BAR_W, h, 1f);
		GuiDraw.small(graphics, font, "HUD editor", x + 8, y + 5, SignatureLook.TEXT);
		boolean free = minecraft.hasShiftDown();
		GuiDraw.small(graphics, font, free ? "Free move" : "Snap · scroll to scale", x + 78, y + 5, Theme.MUTED);

		float dw = 40;
		float dx = x + BAR_W - dw - 6;
		boolean hover = GuiDraw.hovered(mouseX, mouseY, dx, y + 3, dw, 14);
		GuiDraw.roundedFine(graphics, dx, y + 3, dw, 14, SignatureLook.CONTROL_R, hover ? SignatureLook.PICKED : SignatureLook.RAISED);
		GuiDraw.hairline(graphics, dx, y + 3, dw, 14, SignatureLook.CONTROL_R, SignatureLook.accent());
		Component done = MenuFont.shadow("Done");
		GuiDraw.text(graphics, font, done, dx + (dw - font.width(done)) * 0.5f, Math.round(GuiDraw.middle(y + 3, 14)), SignatureLook.TEXT, false);
	}

	private void drawInspector(GuiGraphicsExtractor graphics, int guiW, int guiH) {
		inspectX = (guiW - INSPECT_W) * 0.5f;
		inspectY = guiH - INSPECT_H - 8;
		SignatureLook.window(graphics, inspectX, inspectY, INSPECT_W, INSPECT_H, 1f);
		GuiDraw.small(graphics, font, selected.label, inspectX + 8, inspectY + 6, SignatureLook.TEXT);
		GuiDraw.small(graphics, font, "Scale", inspectX + 64, inspectY + 6, Theme.MUTED);

		sliderX = inspectX + 92;
		float scale = HudLayout.scale(selected);
		float t = (scale - HudLayout.SCALE_MIN) / (HudLayout.SCALE_MAX - HudLayout.SCALE_MIN);
		SignatureLook.slider(graphics, sliderX, inspectY + 9 + 1.5f, SLIDER_W, t);

		String pct = Math.round(scale * 100) + "%";
		GuiDraw.small(graphics, font, pct, inspectX + INSPECT_W - GuiDraw.smallWidth(font, pct) - 8, inspectY + 6, Theme.TEXT);

		// Background: draws the element's panel, or just its contents. Glow: the HUD glow behind it.
		bgY = inspectY + 21;
		GuiDraw.small(graphics, font, "Background", inspectX + 8, bgY + 2, Theme.MUTED);
		float sw = 18;
		float sh = 10;
		float half = INSPECT_W * 0.5f;
		SignatureLook.toggle(graphics, inspectX + half - 12 - sw, bgY + 1, sw, sh, SignatureLook.spring("hud-editor-bg", HudLayout.background(selected)));
		GuiDraw.small(graphics, font, "Glow", inspectX + half + 12, bgY + 2, Theme.MUTED);
		SignatureLook.toggle(graphics, inspectX + INSPECT_W - 8 - sw, bgY + 1, sw, sh, SignatureLook.spring("hud-editor-glow", HudGlow.on(selected)));
	}

	private float bgY;

	private boolean onBackground(double mouseX, double mouseY) {
		return selected != null && GuiDraw.hovered(mouseX, mouseY, inspectX, bgY - 2, INSPECT_W * 0.5f, DOCK_H + 4);
	}

	private boolean onGlow(double mouseX, double mouseY) {
		return selected != null && GuiDraw.hovered(mouseX, mouseY, inspectX + INSPECT_W * 0.5f, bgY - 2, INSPECT_W * 0.5f, DOCK_H + 4);
	}

	private boolean onDone(double mouseX, double mouseY, int guiW) {
		float x = (guiW - BAR_W) * 0.5f;
		float dx = x + BAR_W - 40 - 6;
		return GuiDraw.hovered(mouseX, mouseY, dx, barY + 3, 40, 14);
	}

	/** Where the editor bar sits: the top centre, unless a HUD element is there. */
	private float barY = 6;

	private float freeBarY(List<HudLayout.Box> boxes, int guiW, int guiH) {
		float x = (guiW - BAR_W) * 0.5f;
		float[] spots = {6, 40, guiH * 0.5f - 60, guiH * 0.25f, guiH - 80};
		for (float y : spots) {
			boolean clear = true;
			for (HudLayout.Box box : boxes) {
				if (box.x() < x + BAR_W + 4 && box.x() + box.w() > x - 4 && box.y() < y + 24 && box.y() + box.h() > y - 4) {
					clear = false;
					break;
				}
			}
			if (clear) {
				return y;
			}
		}
		return 6;
	}

	private boolean onInspector(double mouseX, double mouseY) {
		return selected != null && GuiDraw.hovered(mouseX, mouseY, inspectX, inspectY, INSPECT_W, INSPECT_H);
	}

	private boolean onSlider(double mouseX, double mouseY) {
		return selected != null && GuiDraw.hovered(mouseX, mouseY, sliderX - 4, inspectY, SLIDER_W + 8, 20);
	}

	private void applySlider(double mouseX) {
		float t = Mth.clamp((float) ((mouseX - sliderX) / SLIDER_W), 0f, 1f);
		HudLayout.setScale(selected, HudLayout.SCALE_MIN + t * (HudLayout.SCALE_MAX - HudLayout.SCALE_MIN));
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubled) {
		if (!MouseButtons.left(event)) {
			return super.mouseClicked(event, doubled);
		}
		int guiW = minecraft.getWindow().getGuiScaledWidth();
		int guiH = minecraft.getWindow().getGuiScaledHeight();
		if (onDone(event.x(), event.y(), guiW)) {
			done();
			return true;
		}
		if (onBackground(event.x(), event.y())) {
			HudLayout.setBackground(selected, !HudLayout.background(selected));
			StrayConfig.get().save();
			return true;
		}
		if (onGlow(event.x(), event.y())) {
			HudGlow.set(selected, !HudGlow.on(selected));
			StrayConfig.get().save();
			return true;
		}
		if (onSlider(event.x(), event.y())) {
			scaling = true;
			applySlider(event.x());
			return true;
		}
		if (onInspector(event.x(), event.y())) {
			return true;
		}
		HudLayout.Box hit = pick(shown(guiW, guiH), event.x(), event.y());
		if (hit != null) {
			selected = hit.id();
			dragging = hit.id();
			grabX = (float) (event.x() - hit.x());
			grabY = (float) (event.y() - hit.y());
			snap = null;
			return true;
		}
		selected = null;
		return super.mouseClicked(event, doubled);
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
		if (!MouseButtons.left(event)) {
			return super.mouseDragged(event, dx, dy);
		}
		if (scaling && selected != null) {
			applySlider(event.x());
			return true;
		}
		if (dragging == null) {
			return super.mouseDragged(event, dx, dy);
		}
		int guiW = minecraft.getWindow().getGuiScaledWidth();
		int guiH = minecraft.getWindow().getGuiScaledHeight();
		List<HudLayout.Box> boxes = shown(guiW, guiH);
		HudLayout.Box current = HudLayout.box(dragging, font, guiW, guiH);
		float nx = (float) (event.x() - grabX);
		float ny = (float) (event.y() - grabY);
		snap = HudLayout.snap(nx, ny, current.w(), current.h(), dragging, boxes, guiW, guiH, minecraft.hasShiftDown());
		HudLayout.set(dragging, snap.x(), snap.y());
		return true;
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent event) {
		if (dragging != null || scaling) {
			dragging = null;
			scaling = false;
			snap = null;
			StrayConfig.get().save();
			return true;
		}
		return super.mouseReleased(event);
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
		int guiW = minecraft.getWindow().getGuiScaledWidth();
		int guiH = minecraft.getWindow().getGuiScaledHeight();
		if (selected == null) {
			HudLayout.Box hit = pick(shown(guiW, guiH), mouseX, mouseY);
			selected = hit == null ? null : hit.id();
		}
		if (selected == null || scrollY == 0) {
			return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
		}
		HudLayout.setScale(selected, HudLayout.scale(selected) + (float) scrollY * 0.08f);
		StrayConfig.get().save();
		return true;
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (event.isEscape()) {
			done();
			return true;
		}
		return super.keyPressed(event);
	}

	private void done() {
		StrayConfig.get().save();
		minecraft.gui.setScreen(new StrayScreen());
	}

	private static HudLayout.Box pick(List<HudLayout.Box> boxes, double mx, double my) {
		HudLayout.Box best = null;
		float bestArea = Float.MAX_VALUE;
		for (HudLayout.Box box : boxes) {
			float area = box.w() * box.h();
			if (box.contains(mx, my) && area <= bestArea) {
				bestArea = area;
				best = box;
			}
		}
		return best;
	}
}
