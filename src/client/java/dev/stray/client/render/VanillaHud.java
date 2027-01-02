package dev.stray.client.render;

import dev.stray.client.EditionGate;
import dev.stray.client.config.StrayConfig;
import net.minecraft.client.Minecraft;

public final class VanillaHud {
	private VanillaHud() {
	}

	public static void init() {
		StrayHud.init();
	}

	public static boolean hidden() {
		// Containers no longer hide the HUD (vanilla keeps its own HUD under them too).
		return HudLayout.hudOff() || EditionGate.loadoutsScreen(Minecraft.getInstance().gui.screen()) && !HudLayout.editorOpen();
	}

	public static boolean customScoreboard() {
		return StrayConfig.get().hudScoreboard && !hidden();
	}
}
