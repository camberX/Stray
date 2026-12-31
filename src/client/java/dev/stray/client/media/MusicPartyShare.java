package dev.stray.client.media;

import dev.stray.client.config.StrayConfig;
import dev.stray.client.location.SkyblockLocation;
import net.minecraft.client.Minecraft;
import net.minecraft.util.StringUtil;

/** Music's "Share in party chat": a new song goes to the party as "Now playing: title by artist". */
public final class MusicPartyShare {
	/** A song has to stay on this long first, so skipping through a playlist sends nothing. */
	private static final long SETTLE_MS = 3_000L;
	private static final long GAP_MS = 10_000L;
	private static final int MAX = 200;

	private static String shared = "";
	private static String candidate = "";
	private static long candidateAt;
	private static long sentAt = -GAP_MS;
	/** Hypixel said there is no party: nothing is sent until there is one again. */
	private static boolean alone;

	private MusicPartyShare() {
	}

	public static void tick(Minecraft client) {
		StrayConfig config = StrayConfig.get();
		if (config == null || !config.musicHudEnabled || !config.musicPartyShare) {
			candidate = "";
			return;
		}
		boolean canSend = client.player != null && client.gui.screen() == null && SkyblockLocation.onHypixel;
		String message = next(MediaSession.current(), System.nanoTime() / 1_000_000L, canSend);
		if (message != null) {
			client.player.connection.sendCommand("pc " + message);
		}
	}

	/** Chat lines, on the client thread: whether there is a party to send to. */
	public static void onChat(String line) {
		if (line.startsWith("You are not") && line.contains("in a party")) {
			alone = true;
		} else if (line.startsWith("Party > ") || line.startsWith("Party Finder > ") || line.startsWith("You have joined ")
			|| line.endsWith(" joined the party.")) {
			alone = false;
		}
	}

	/** The message to send now, or null. */
	static String next(NowPlaying track, long now, boolean canSend) {
		if (!track.present() || !track.playing()) {
			candidate = "";
			return null;
		}
		String title = track.title();
		if (NowPlaying.titlesClose(shared, title)) {
			candidate = "";
			return null;
		}
		if (!NowPlaying.titlesClose(candidate, title)) {
			candidate = title;
			candidateAt = now;
		}
		if (!canSend || now - candidateAt < SETTLE_MS || now - sentAt < GAP_MS) {
			return null;
		}
		shared = title;
		candidate = "";
		if (alone) {
			return null;
		}
		sentAt = now;
		return message(track);
	}

	/** Characters the server would kick for (section signs, control characters) are left out. */
	static String message(NowPlaying track) {
		String artist = track.artistLine();
		String text = "Now playing: " + track.title() + (artist.isBlank() ? "" : " by " + artist);
		text = StringUtil.filterText(text).replaceAll("\\s+", " ").trim();
		if (text.length() <= MAX) {
			return text;
		}
		int end = Character.isHighSurrogate(text.charAt(MAX - 1)) ? MAX - 1 : MAX;
		return text.substring(0, end).trim();
	}
}
