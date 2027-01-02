package dev.stray.client.render;

import dev.stray.client.config.StrayConfig;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

public final class VanillaHud {
	private VanillaHud() {
	}

	public static void init() {
		StrayHud.init();
	}

	static void extract(GuiGraphicsExtractor graphics, DeltaTracker delta) {
		if (customScoreboard()) {
			ScoreboardHudRenderer.extract(graphics, delta);
		}
	}

	public static boolean hidden() {
		Minecraft client = Minecraft.getInstance();
		if (client.player == null || client.gui.hud.isHidden()) {
			return true;
		}
		// Containers no longer hide the HUD (vanilla keeps its own HUD under them too).
		return dev.stray.client.EditionGate.loadoutsScreen(client.gui.screen()) && !HudLayout.editorOpen();
	}

	public static boolean customScoreboard() {
		return custom(StrayConfig.get().hudScoreboard);
	}

	private static boolean custom(boolean enabled) {
		return enabled && !hidden();
	}

}
