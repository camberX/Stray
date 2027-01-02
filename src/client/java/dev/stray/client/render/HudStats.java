package dev.stray.client.render;

import dev.stray.client.config.StrayConfig;
import dev.stray.client.net.ConnectionPing;
import dev.stray.client.visual.NickHider;
import net.minecraft.client.Minecraft;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;

public final class HudStats {
	private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm");

	private HudStats() {
	}

	public static int fps() {
		return Minecraft.getInstance().getFps();
	}

	public static String pingLabel() {
		Minecraft client = Minecraft.getInstance();
		if (client.isLocalServer()) {
			return "singleplayer";
		}
		int ping = client.player == null ? -1 : ConnectionPing.get();
		return ping < 0 ? "…" : ping + " ms";
	}

	private static long timeSecond = Long.MIN_VALUE;
	private static String timeText = "";

	/** Formatted at most once a second; the HUD asks every frame. */
	public static String time() {
		long second = System.currentTimeMillis() / 1000L;
		if (second != timeSecond) {
			timeText = LocalTime.now().format(TIME);
			timeSecond = second;
		}
		return timeText;
	}

	public static String playerName() {
		if (StrayConfig.get().nickEnabled) {
			String nick = NickHider.plainNick();
			return nick.isBlank() ? "" : nick;
		}
		String name = Minecraft.getInstance().getGameProfile().name();
		return name == null || name.isBlank() ? "Player" : name;
	}
}
