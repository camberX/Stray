package dev.stray.client.render;

import dev.stray.client.config.StrayConfig;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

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

	public static boolean spectator() {
		LocalPlayer player = Minecraft.getInstance().player;
		return player != null && player.isSpectator();
	}

	public static boolean hasExperience() {
		Minecraft client = Minecraft.getInstance();
		return client.gameMode != null && client.gameMode.hasExperience() && !spectator();
	}

	public static boolean customScoreboard() {
		return custom(StrayConfig.get().hudScoreboard);
	}

	public static LivingEntity mount() {
		LocalPlayer player = Minecraft.getInstance().player;
		if (player == null) {
			return null;
		}
		Entity vehicle = player.getVehicle();
		while (vehicle != null) {
			if (vehicle instanceof LivingEntity living && living.showVehicleHealth() && living.getMaxHealth() > 1f) {
				return living;
			}
			vehicle = vehicle.getVehicle();
		}
		return null;
	}

	private static boolean custom(boolean enabled) {
		return enabled && !hidden();
	}

}
