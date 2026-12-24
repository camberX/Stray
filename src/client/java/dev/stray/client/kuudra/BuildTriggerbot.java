package dev.stray.client.kuudra;

import dev.stray.client.combat.OdinClicks;
import dev.stray.client.config.StrayConfig;
import dev.stray.client.util.Text;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.decoration.ArmorStand;

import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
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
		if (!config.kuudraBuildTriggerbot || player == null || client.level == null) {
			return;
		}
		if (client.gui.screen() != null || player.isSpectator() || !player.isShiftKeyDown()) {
			return;
		}
		if (Kuudra.phase != Kuudra.Phase.BUILD || !Kuudra.inKuudra() || !nearUnfinishedPile(client, player)) {
			return;
		}
		long now = System.currentTimeMillis();
		if (now < nextClickMs) {
			return;
		}
		long delay = Math.max(50, config.kuudraBuildDelay);
		long spread = Math.max(2, delay / 4);
		nextClickMs = now + delay + ThreadLocalRandom.current().nextLong(-spread / 2, spread + 1);
		OdinClicks.leftClick();
	}

	private static boolean nearUnfinishedPile(Minecraft client, LocalPlayer player) {
		List<ArmorStand> stands = client.level.getEntitiesOfClass(ArmorStand.class, player.getBoundingBox().inflate(RANGE, 4.0, RANGE),
			stand -> stand.hasCustomName() && stand.getCustomName() != null);
		for (ArmorStand stand : stands) {
			Matcher matcher = PROGRESS.matcher(Text.strip(stand.getCustomName().getString()));
			if (matcher.find() && Integer.parseInt(matcher.group(1)) < 100) {
				return true;
			}
		}
		return false;
	}
}
