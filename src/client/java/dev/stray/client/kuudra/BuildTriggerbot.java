package dev.stray.client.kuudra;

import dev.stray.client.combat.OdinClicks;
import dev.stray.client.dungeon.AlignTriggerbot;
import dev.stray.client.config.StrayConfig;
import dev.stray.client.util.Text;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.decoration.ArmorStand;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Kuudra build: while you sneak next to a ballista pile that isn't finished, it left
 * clicks for you (Hypixel's "SNEAK + PUNCH"). Piles are the "PROGRESS: n%" name tags.
 */
public final class BuildTriggerbot {
	private static final Pattern PROGRESS = Pattern.compile("PROGRESS:\\s*(\\d+)%");
	/** How close (blocks) a pile's name tag must be. */
	private static final double RANGE = 5.0;

	private static long nextClickMs;

	private BuildTriggerbot() {
	}

	public static void beforeKeybinds(Minecraft client) {
		StrayConfig config = StrayConfig.get();
		LocalPlayer player = client.player;
		long now = System.currentTimeMillis();
		if (!config.kuudraBuildTriggerbot || player == null || client.level == null
			|| client.gui.screen() != null || player.isSpectator() || !player.isShiftKeyDown()
			|| Kuudra.phase != Kuudra.Phase.BUILD || now < nextClickMs || !Kuudra.inKuudra()
			|| client.level.getEntitiesOfClass(ArmorStand.class, player.getBoundingBox().inflate(RANGE, 4.0, RANGE), BuildTriggerbot::unfinishedPile).isEmpty()) {
			return;
		}
		nextClickMs = now + AlignTriggerbot.vary(Math.max(50, config.kuudraBuildDelay));
		OdinClicks.leftClick();
	}

	private static boolean unfinishedPile(ArmorStand stand) {
		if (!stand.hasCustomName()) {
			return false;
		}
		Matcher matcher = PROGRESS.matcher(Text.strip(stand.getCustomName().getString()));
		return matcher.find() && Integer.parseInt(matcher.group(1)) < 100;
	}
}
