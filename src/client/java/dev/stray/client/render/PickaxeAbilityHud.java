package dev.stray.client.render;

import dev.stray.client.config.StrayConfig;
import dev.stray.client.mining.MiningTracker;
import dev.stray.client.ui.Theme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * Pickaxe ability timer: the ability's name, how long it still runs after you cast it, then its
 * cooldown until it is ready again, with a bar. Shown on mining islands (or while it is cooling down).
 */
public final class PickaxeAbilityHud {
	private static final float WIDTH = 120;
	private static final float PAD = 4;

	private PickaxeAbilityHud() {
	}

	public static float width() {
		return WIDTH;
	}

	public static float height() {
		return PAD * 2 + 9.5f + 5;
	}

	public static void extract(GuiGraphicsExtractor graphics) {
		Minecraft client = Minecraft.getInstance();
		StrayConfig config = StrayConfig.get();
		boolean editor = HudLayout.editorOpen();
		if (client.player == null || client.gui.hud.isHidden() || !config.pickaxeAbilityOn()) {
			return;
		}
		MiningTracker.Snapshot snap = MiningTracker.snapshot();
		MiningTracker.Active active = MiningTracker.active();
		if (!editor && !MiningTracker.inMiningIsland() && snap.abilityReady() && active == null) {
			return;
		}
		Font font = client.font;
		HudLayout.apply(graphics, font, HudLayout.Id.PICKAXE_ABILITY, () -> {
			HudChrome.panel(graphics, 0, 0, WIDTH, height(), 4, Theme.WINDOW, Theme.LINE);
			String name;
			String label;
			int color;
			float bar;
			int barColor;
			if (active != null) {
				name = active.name();
				label = active.left() >= 0 ? "Active " + seconds(active.left()) : "Active " + Math.round(active.since()) + "s";
				color = config.mineColorWorking;
				bar = active.left() >= 0 && active.length() > 0 ? active.left() / active.length() : 1f;
				barColor = config.mineColorWorking;
			} else {
				name = snap.ability();
				label = snap.abilityReady() ? "Ready" : snap.abilityLabel();
				color = snap.abilityReady() ? config.mineColorReady : Theme.MUTED;
				bar = snap.abilityReady() ? 1f : snap.abilityProgress();
				barColor = snap.abilityReady() ? config.mineColorReady : Theme.ACCENT_DIM;
			}
			GuiDraw.small(graphics, font, name, PAD, PAD, Theme.TEXT);
			GuiDraw.small(graphics, font, label, WIDTH - PAD - GuiDraw.smallWidth(font, label), PAD, color);
			float barY = PAD + 10.5f;
			float barW = WIDTH - PAD * 2;
			GuiDraw.fillSmooth(graphics, PAD, barY, barW, 2.5f, Theme.TRACK);
			GuiDraw.fillSmooth(graphics, PAD, barY, barW * Math.max(0f, Math.min(1f, bar)), 2.5f, barColor);
		});
	}

	private static String seconds(float value) {
		return (int) Math.ceil(value) + "s";
	}
}
