package dev.stray.client.mining;

import dev.stray.client.config.StrayConfig;
import dev.stray.client.hud.StrayTitle;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;

import java.util.regex.Pattern;

/**
 * Worms announce themselves in chat, then spawn 30 seconds of server ticks later.
 */
public final class ScathaTimer {
	public static final int SECONDS = 30;
	private static final int TICKS = SECONDS * 20;
	private static final Pattern APPROACH = Pattern.compile("(?i)you hear the sound of something approaching");
	private static long endTick = Long.MIN_VALUE;

	private ScathaTimer() {
	}

	public static void onMessage(Component message, boolean overlay) {
		if (overlay || message == null) {
			return;
		}
		Minecraft client = Minecraft.getInstance();
		if (client.level != null && APPROACH.matcher(ChatFormatting.stripFormatting(message.getString())).find()) {
			endTick = client.level.getGameTime() + TICKS;
		}
	}

	public static void reset() {
		endTick = Long.MIN_VALUE;
		wasActive = false;
	}

	private static boolean wasActive;

	/** Ready alert: a title and sound when the cooldown runs out and the next worm can spawn. */
	public static void tick(Minecraft client) {
		boolean active = active();
		StrayConfig config = StrayConfig.get();
		if (wasActive && !active && client.player != null && config.scathaOn() && config.scathaAlert) {
			StrayTitle.show("&6&lWorm ready!", "&7You can spawn the next worm", 2000);
			client.getSoundManager().play(SimpleSoundInstance.forUI(
				SoundEvents.NOTE_BLOCK_PLING.value(), 2.0f, 1.0f));
		}
		wasActive = active;
	}

	public static boolean active() {
		return ticksLeft() > 0;
	}

	private static int ticksLeft() {
		Minecraft client = Minecraft.getInstance();
		return endTick == Long.MIN_VALUE || client.level == null
			? 0
			: Math.clamp(endTick - client.level.getGameTime(), 0, Integer.MAX_VALUE);
	}

	public static int secondsLeft() {
		return (ticksLeft() + 19) / 20;
	}

	public static String label() {
		int seconds = active() ? secondsLeft() : SECONDS;
		return "Scatha  " + seconds + "s";
	}
}
