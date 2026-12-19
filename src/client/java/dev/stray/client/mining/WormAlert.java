package dev.stray.client.mining;

import dev.stray.client.config.StrayConfig;
import dev.stray.client.hud.StrayTitle;
import dev.stray.client.location.SkyblockLocation;
import dev.stray.client.slayer.SlayerAlerts;
import net.minecraft.client.Minecraft;
import net.minecraft.sounds.SoundEvents;

/**
 * Scatha farming: a title and sound when the worm spawn cooldown from {@link ScathaTimer} runs out,
 * so you can get the next worm.
 */
public final class WormAlert {
	private static boolean wasActive;

	private WormAlert() {
	}

	/** Kept for the chat hook; the timer itself is {@link ScathaTimer}. */
	public static void onChat(String plain) {
	}

	public static void tick(Minecraft client) {
		boolean active = ScathaTimer.active();
		if (wasActive && !active && client.player != null && StrayConfig.get().wormAlert && SkyblockLocation.inCrystalHollows()) {
			StrayTitle.show("&6&lWorm ready!", "&7You can spawn the next worm", 2000);
			SlayerAlerts.sound(SoundEvents.NOTE_BLOCK_PLING.value(), 2.0f, 1.0f);
		}
		wasActive = active;
	}
}
