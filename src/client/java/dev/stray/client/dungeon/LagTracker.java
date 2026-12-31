package dev.stray.client.dungeon;

import dev.stray.client.config.StrayConfig;
import net.minecraft.client.Minecraft;

import java.util.Locale;

/**
 * Server lag tracker. Server ticks come from {@link dev.stray.client.net.ServerTicks} (one per
 * ping packet, timed when the packet arrived). When no tick came for at least the chosen time,
 * the gap is told in party chat with the chosen message ({time} is the seconds). In a dungeon
 * run it also counts the time lost to lag (the run's real time minus 50 ms per server tick)
 * and tells it in party chat when the run ends.
 *
 * <p>Only party chat, only a normal chat command, at most one lag message every few seconds.
 */
public final class LagTracker {
	private static final long TICK_NANOS = 50_000_000L;
	/** Least time between two lag messages, so a laggy run doesn't flood party chat. */
	private static final long COOLDOWN_NANOS = 5_000_000_000L;
	public static final int MIN_MS = 250;
	public static final int MAX_MS = 5000;

	/** When the last server tick arrived (nanoTime), 0 after a world change. */
	private static long lastTick;
	private static long lastMessage;
	private static boolean inRun;
	private static long runStart;
	private static long runTicks;
	private static int runSpikes;

	private LagTracker() {
	}

	/** A server tick that arrived at {@code at} (nanoTime). On the render thread. */
	public static void serverTick(long at) {
		long gap = lastTick == 0L ? 0L : at - lastTick;
		lastTick = at;
		if (inRun) {
			runTicks++;
		}
		StrayConfig config = StrayConfig.get();
		if (config == null || !config.lagTracker || gap <= 0L || gap < clampMs(config.lagThresholdMs) * 1_000_000L) {
			return;
		}
		if (inRun) {
			runSpikes++;
		}
		if (config.lagDungeonsOnly && !inRun || at - lastMessage < COOLDOWN_NANOS && lastMessage != 0L) {
			return;
		}
		String template = config.lagMessage == null || config.lagMessage.isBlank() ? "Server lagged for {time}s" : config.lagMessage;
		if (send(template.replace("{time}", seconds(gap)))) {
			lastMessage = at;
		}
	}

	/** Chat lines, on the render thread: a dungeon run starts on Mort's line and ends on "Defeated". */
	public static void onChat(String message) {
		if (message == null) {
			return;
		}
		String msg = message.trim();
		if (msg.equals(RunSplits.MORT)) {
			inRun = true;
			runStart = System.nanoTime();
			runTicks = 0L;
			runSpikes = 0;
			return;
		}
		if (inRun && RunSplits.RUN_END.matcher(msg).matches()) {
			inRun = false;
			StrayConfig config = StrayConfig.get();
			if (config == null || !config.lagTracker || !config.lagRunSummary) {
				return;
			}
			long lost = Math.max(0L, (System.nanoTime() - runStart) - runTicks * TICK_NANOS);
			String spikes = runSpikes == 1 ? "1 lag spike" : runSpikes + " lag spikes";
			send("Stray > " + seconds(lost) + "s lost to server lag this run (" + spikes + ")");
		}
	}

	/** A new world: the gap across it is loading, not lag, and a run there is over. */
	public static void resetWorld() {
		lastTick = 0L;
		inRun = false;
	}

	public static int clampMs(int ms) {
		return Math.clamp(ms, MIN_MS, MAX_MS);
	}

	private static String seconds(long nanos) {
		return String.format(Locale.ROOT, "%.1f", nanos / 1.0e9);
	}

	/** Sends {@code /pc message}; in a dungeon only with teammates there to read it. */
	private static boolean send(String message) {
		Minecraft client = Minecraft.getInstance();
		if (client.player == null || message.isBlank() || inRun && DungeonParty.others().isEmpty()) {
			return false;
		}
		client.player.connection.sendCommand("pc " + message.substring(0, Math.min(message.length(), 240)));
		return true;
	}
}
