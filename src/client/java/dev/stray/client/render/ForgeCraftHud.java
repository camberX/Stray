package dev.stray.client.render;

import dev.stray.client.config.StrayConfig;
import dev.stray.client.item.ForgeCraft;
import dev.stray.client.ui.Theme;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.item.ItemStack;

import java.util.List;

/**
 * The Forge planner panel, laid out like Raw mats: what you're making, every material with what
 * you have of it (bar), then the forge steps with how many and each one's forge time.
 */
public final class ForgeCraftHud {
	public static final float WIDTH = 236;
	private static final float PAD = 7;
	private static final float HEAD = 28;
	private static final float ROW = 18;
	private static final float STEP_ROW = 14;
	private static final float SUB = 13;
	private static final float ICON = 16;
	private static final int MAX_MATERIALS = 12;
	private static final int MAX_STEPS = 8;

	private ForgeCraftHud() {
	}

	public static float drawWidth() {
		return WIDTH;
	}

	public static float drawHeight() {
		ForgeCraft.Snapshot snap = ForgeCraft.snapshot();
		if (!snap.present() && !HudLayout.editorOpen()) {
			return 0;
		}
		return heightOf(snap);
	}

	static void extract(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker) {
		Minecraft client = Minecraft.getInstance();
		if (client.gui.hud.isHidden() || !StrayConfig.get().forgeCraftHud) {
			return;
		}
		ForgeCraft.Snapshot snap = ForgeCraft.snapshot();
		if (!snap.present() && !HudLayout.editorOpen()) {
			return;
		}
		HudLayout.Box box = HudLayout.box(HudLayout.Id.FORGE_CRAFT, client.font, graphics.guiWidth(), graphics.guiHeight());
		HudChrome.element(HudLayout.Id.FORGE_CRAFT);
		draw(graphics, client, box.x(), box.y(), HudLayout.scale(HudLayout.Id.FORGE_CRAFT), snap);
	}

	private static void draw(GuiGraphicsExtractor graphics, Minecraft client, float x, float y, float scale, ForgeCraft.Snapshot snap) {
		Font font = client.font;
		float h = heightOf(snap);
		graphics.pose().pushMatrix();
		graphics.pose().translate(x, y);
		if (scale != 1.0f) {
			graphics.pose().scale(scale, scale);
		}
		HudChrome.panel(graphics, 0, 0, WIDTH, h, 6, Theme.WINDOW, Theme.LINE);
		GuiDraw.small(graphics, font, "FORGE", PAD + 4, PAD + 1, Theme.ACCENT);
		if (!snap.present()) {
			GuiDraw.menu(graphics, font, "Nothing to forge", PAD + 4, PAD + 12, Theme.TEXT);
			GuiDraw.small(graphics, font, "/forgecraft add <item> [count]", PAD + 4, PAD + 24, Theme.MUTED);
			graphics.pose().popMatrix();
			return;
		}
		String tally = snap.complete() + "/" + snap.materials().size();
		GuiDraw.small(graphics, font, tally, WIDTH - PAD - GuiDraw.smallWidth(font, tally), PAD + 1, Theme.MUTED);
		ForgeCraft.Goal first = snap.goals().get(0);
		String title = first.name() + (first.count() > 1 ? " ×" + first.count() : "")
			+ (snap.goals().size() > 1 ? "  +" + (snap.goals().size() - 1) + " more" : "");
		GuiDraw.menu(graphics, font, GuiDraw.ellipsize(font, title, WIDTH - PAD * 2 - 8, false), PAD + 4, PAD + 12, Theme.TEXT);

		LocalPlayer player = client.player;
		float rowY = HEAD;
		List<ForgeCraft.Material> materials = snap.materials();
		int shown = Math.min(MAX_MATERIALS, materials.size());
		for (int i = 0; i < shown; i++) {
			material(graphics, font, player, materials.get(i), PAD, rowY, i);
			rowY += ROW;
		}
		if (materials.size() > MAX_MATERIALS) {
			GuiDraw.small(graphics, font, "+" + (materials.size() - MAX_MATERIALS) + " more", PAD + 4, rowY + 1, Theme.MUTED);
			rowY += 12;
		}
		if (snap.coins() > 0L) {
			String coins = RawmatsHudRenderer.format(snap.coins());
			GuiDraw.small(graphics, font, "Coins", PAD + ICON + 4, rowY + 1, Theme.TEXT);
			GuiDraw.small(graphics, font, coins, WIDTH - PAD - GuiDraw.smallWidth(font, coins), rowY + 1, 0xFFFFAA00);
			rowY += 12;
		}
		if (!snap.steps().isEmpty()) {
			rowY += 3;
			GuiDraw.small(graphics, font, "FORGE STEPS", PAD + 4, rowY, Theme.ACCENT);
			rowY += SUB;
			int steps = Math.min(MAX_STEPS, snap.steps().size());
			for (int i = 0; i < steps; i++) {
				step(graphics, font, player, snap.steps().get(i), PAD, rowY, 100 + i);
				rowY += STEP_ROW;
			}
			if (snap.steps().size() > MAX_STEPS) {
				GuiDraw.small(graphics, font, "+" + (snap.steps().size() - MAX_STEPS) + " more", PAD + 4, rowY + 1, Theme.MUTED);
			}
		}
		graphics.pose().popMatrix();
	}

	private static void material(GuiGraphicsExtractor graphics, Font font, LocalPlayer player, ForgeCraft.Material line, float x, float y, int seed) {
		HudChrome.rounded(graphics, x, y + 1, ICON, ICON, 3, Theme.HUD_TRACK);
		icon(graphics, player, line.icon(), x, y + 1, seed);
		float textX = x + ICON + 4;
		String amount = RawmatsHudRenderer.format(line.have()) + "/" + RawmatsHudRenderer.format(line.need());
		float amountW = GuiDraw.smallWidth(font, amount);
		String name = GuiDraw.ellipsize(font, line.name(), WIDTH - textX - amountW - PAD - 8, true);
		GuiDraw.small(graphics, font, name, textX, y + 1, line.done() ? Theme.ACCENT : Theme.TEXT);
		GuiDraw.small(graphics, font, amount, WIDTH - PAD - amountW, y + 1, line.done() ? Theme.ACCENT : Theme.MUTED);
		float barW = WIDTH - textX - PAD;
		HudChrome.rounded(graphics, textX, y + 12, barW, 2.5f, 1.2f, Theme.HUD_TRACK);
		float filled = Math.max(line.have() > 0L ? 2f : 0f, barW * line.progress());
		HudChrome.rounded(graphics, textX, y + 12, filled, 2.5f, 1.2f, line.done() ? Theme.ACCENT : Theme.ACCENT_DIM);
	}

	private static void step(GuiGraphicsExtractor graphics, Font font, LocalPlayer player, ForgeCraft.Step step, float x, float y, int seed) {
		graphics.pose().pushMatrix();
		graphics.pose().translate(x, y);
		graphics.pose().scale(0.75f, 0.75f);
		icon(graphics, player, step.icon(), 0, 0, seed);
		graphics.pose().popMatrix();
		float textX = x + 16;
		String time = step.seconds() > 0L ? ForgeCraft.duration(step.seconds()) + " each" : "";
		float timeW = GuiDraw.smallWidth(font, time);
		String name = GuiDraw.ellipsize(font, step.name() + " ×" + step.crafts(), WIDTH - textX - timeW - PAD - 8, true);
		GuiDraw.small(graphics, font, name, textX, y + 1, Theme.TEXT);
		if (!time.isEmpty()) {
			GuiDraw.small(graphics, font, time, WIDTH - PAD - timeW, y + 1, 0xFFE9C081);
		}
	}

	private static void icon(GuiGraphicsExtractor graphics, LocalPlayer player, ItemStack stack, float x, float y, int seed) {
		if (stack != null && !stack.isEmpty() && player != null) {
			graphics.item(player, stack, Math.round(x), Math.round(y), 300 + seed);
		}
	}

	private static float heightOf(ForgeCraft.Snapshot snap) {
		if (!snap.present()) {
			return 44;
		}
		float h = HEAD + Math.min(MAX_MATERIALS, snap.materials().size()) * ROW;
		if (snap.materials().size() > MAX_MATERIALS) {
			h += 12;
		}
		if (snap.coins() > 0L) {
			h += 12;
		}
		if (!snap.steps().isEmpty()) {
			h += 3 + SUB + Math.min(MAX_STEPS, snap.steps().size()) * STEP_ROW;
			if (snap.steps().size() > MAX_STEPS) {
				h += 12;
			}
		}
		return h + PAD;
	}
}
