package dev.stray.client.location;

import dev.stray.client.config.StrayConfig;
import dev.stray.client.util.Chat;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Locale;
import java.util.Map;

/**
 * Recent lobby: joining a Hypixel server you were already on in the last few minutes puts
 * "Recent Server: mini251D" and "Last Joined: 39.46s ago!" in your chat, so lobby hopping doesn't
 * land you back somewhere you've just been.
 */
public final class RecentLobby {
	/** Server id (lower case) to when you last joined it. */
	private static final Map<String, Long> JOINED = new HashMap<>();
	/** The server you're on now; kept through a blank tab list so a flicker isn't a new join. */
	private static String current = "";

	private RecentLobby() {
	}

	/** Call after SkyblockLocation.tick. */
	public static void tick(Minecraft client) {
		if (!SkyblockLocation.onHypixel) {
			// Off Hypixel or disconnected: the next server you land on is a new join.
			current = "";
			return;
		}
		String server = SkyblockLocation.server;
		if (server.isEmpty() || server.equalsIgnoreCase(current)) {
			return;
		}
		current = server;
		String key = server.toLowerCase(Locale.ROOT);
		long now = System.currentTimeMillis();
		StrayConfig config = StrayConfig.get();
		long window = Math.max(1, config.recentLobbyMinutes) * 60_000L;
		for (Iterator<Long> it = JOINED.values().iterator(); it.hasNext(); ) {
			if (now - it.next() > window) {
				it.remove();
			}
		}
		Long last = JOINED.put(key, now);
		if (last != null && config.recentLobby) {
			Chat.tell(Component.literal("§cRecent Server: §f" + server + "\n§cLast Joined: §f" + ago(now - last) + " ago!"));
		}
	}

	/** {@code 39.46s} under a minute, {@code 4m 12s} after. */
	static String ago(long ms) {
		if (ms < 60_000L) {
			return String.format(Locale.ROOT, "%.2fs", ms / 1000.0);
		}
		long seconds = ms / 1000L;
		return (seconds / 60L) + "m " + (seconds % 60L) + "s";
	}
}
