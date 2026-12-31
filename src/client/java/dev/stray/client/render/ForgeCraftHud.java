package dev.stray.client.render;

import dev.stray.client.config.StrayConfig;
import dev.stray.client.item.ForgeCraft;
import dev.stray.client.ui.Theme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.LocalPlayer;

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

	public static float drawHeight() {
		ForgeCraft.Snapshot snap = ForgeCraft.snapshot();
		return snap.present() || HudLayout.editorOpen() ? heightOf(snap) : 0;
	}

	static void extract(GuiGraphicsExtractor graphics) {
		Minecraft client = Minecraft.getInstance();
		if (client.gui.hud.isHidden() || !StrayConfig.get().forgeOn()) {
			return;
		}
		ForgeCraft.Snapshot snap = ForgeCraft.snapshot();
		if (!snap.present() && !HudLayout.editorOpen()) {
			return;
		}
		Font font = client.font;
		HudLayout.begin(graphics, font, HudLayout.Id.FORGE_CRAFT);
		HudChrome.panel(graphics, 0, 0, WIDTH, heightOf(snap));
		GuiDraw.small(graphics, font, "FORGE", PAD + 4, PAD + 1, Theme.ACCENT);
		if (snap.present()) {
			drawPlan(graphics, font, client.player, snap);
		} else {
			GuiDraw.menu(graphics, font, "Nothing to forge", PAD + 4, PAD + 12, Theme.TEXT);
			GuiDraw.small(graphics, font, "/forgecraft add <item> [count]", PAD + 4, PAD + 24, Theme.MUTED);
		}
		HudLayout.end(graphics);
	}

	private static void drawPlan(GuiGraphicsExtractor graphics, Font font, LocalPlayer player, ForgeCraft.Snapshot snap) {
		List<ForgeCraft.Material> materials = snap.materials();
		HudChrome.right(graphics, font, snap.complete() + "/" + materials.size(), WIDTH - PAD, PAD + 1, Theme.MUTED);
		ForgeCraft.Goal first = snap.goals().get(0);
		String title = first.name() + (first.count() > 1 ? " ×" + first.count() : "")
			+ (snap.goals().size() > 1 ? "  +" + (snap.goals().size() - 1) + " more" : "");
		GuiDraw.menu(graphics, font, GuiDraw.ellipsize(font, title, WIDTH - PAD * 2 - 8, false), PAD + 4, PAD + 12, Theme.TEXT);

		float rowY = HEAD;
		for (int i = 0; i < Math.min(MAX_MATERIALS, materials.size()); i++) {
			ForgeCraft.Material line = materials.get(i);
			String amount = RawmatsHudRenderer.format(line.have()) + "/" + RawmatsHudRenderer.format(line.need());
			RawmatsHudRenderer.row(graphics, font, player, line.icon(), 300 + i, line.name(), null, amount, rowY, line.have(), line.progress(), line.done());
			rowY += ROW;
		}
		if (materials.size() > MAX_MATERIALS) {
			more(graphics, font, materials.size() - MAX_MATERIALS, rowY);
			rowY += 12;
		}
		if (snap.coins() > 0L) {
			GuiDraw.small(graphics, font, "Coins", PAD + ICON + 4, rowY + 1, Theme.TEXT);
			HudChrome.right(graphics, font, RawmatsHudRenderer.format(snap.coins()), WIDTH - PAD, rowY + 1, 0xFFFFAA00);
			rowY += 12;
		}
		List<ForgeCraft.Step> steps = snap.steps();
		if (steps.isEmpty()) {
			return;
		}
		rowY += 3;
		GuiDraw.small(graphics, font, "FORGE STEPS", PAD + 4, rowY, Theme.ACCENT);
		rowY += SUB;
		for (int i = 0; i < Math.min(MAX_STEPS, steps.size()); i++) {
			step(graphics, font, player, steps.get(i), rowY, 400 + i);
			rowY += STEP_ROW;
		}
		if (steps.size() > MAX_STEPS) {
			more(graphics, font, steps.size() - MAX_STEPS, rowY);
		}
	}

	/** The line for what didn't fit. */
	static void more(GuiGraphicsExtractor graphics, Font font, int count, float y) {
		GuiDraw.small(graphics, font, "+" + count + " more", PAD + 4, y + 1, Theme.MUTED);
	}

	private static void step(GuiGraphicsExtractor graphics, Font font, LocalPlayer player, ForgeCraft.Step step, float y, int seed) {
		if (player != null && step.icon() != null && !step.icon().isEmpty()) {
			HudChrome.item(graphics, player, step.icon(), PAD, y, 0.75f, seed);
		}
		float textX = PAD + 16;
		String time = step.seconds() > 0L ? ForgeCraft.duration(step.seconds()) + " each" : "";
		float timeW = GuiDraw.smallWidth(font, time);
		String name = GuiDraw.ellipsize(font, step.name() + " ×" + step.crafts(), WIDTH - textX - timeW - PAD - 8, true);
		GuiDraw.small(graphics, font, name, textX, y + 1, Theme.TEXT);
		if (!time.isEmpty()) {
			GuiDraw.small(graphics, font, time, WIDTH - PAD - timeW, y + 1, 0xFFE9C081);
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
