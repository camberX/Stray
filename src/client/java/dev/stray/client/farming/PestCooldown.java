package dev.stray.client.farming;

import dev.stray.client.util.Text;
import dev.stray.client.config.StrayConfig;
import dev.stray.client.debug.StrayDebug;
import dev.stray.client.hud.StrayTitle;
import dev.stray.client.location.SkyblockLocation;
import dev.stray.client.util.Chat;
import dev.stray.client.util.TabList;
import dev.stray.client.visual.NickSteal;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.level.GameType;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Garden pest spawn cooldown from the pests tab widget.
 * The widget time is stored as an end timestamp. It is replaced when the
 * widget is more than a few seconds later, or when a shorter time shows up,
 * which is what happens in a pest spawn reduction set. A minutes-only value
 * is treated as having just rolled over. The swap title still fires once the
 * cooldown has been running for 204 seconds.
 *
 * <p>Loadout Swap B uses a 5:00 cooldown. A downward jump on the widget, such
 * as {@code 4m 45s -> 1m 57s}, is the reduction. Swap B is that many seconds
 * off 5:00, then the configured seconds before the result hits 0.
 *
 * <p>Once the widget says Ready, a timer counts up only while a farming tool
 * is held. The pest spawn chat message freezes it. That chat time is what gets
 * reported, with the average since Minecraft opened.
 */
public final class PestCooldown {
	public static final int BASE_SECONDS = 506;
	public static final int REDUCED_SECONDS = 209;
	public static final int SWAP_LEAD_SECONDS = 5;
	public static final int SWAP_SECONDS = REDUCED_SECONDS - SWAP_LEAD_SECONDS;
	private static final long HOLD_MS = 2_000L;
	private static final Pattern PESTS_HEADER = Pattern.compile("(?i)^(?:.*\\s)?pests?:?$");
	private static final Pattern COOLDOWN = Pattern.compile(
		"(?i)^cooldown:\\s*(?:(ready)|(max\\s+pests)|(\\d+)\\s*m(?:\\s*(\\d+)\\s*s)?|(\\d+)\\s*s)\\s*$"
	);
	private static final Comparator<PlayerInfo> TAB_ORDER = Comparator
		.comparingInt((PlayerInfo info) -> -info.getTabListOrder())
		.thenComparingInt(info -> info.getGameMode() == GameType.SPECTATOR ? 1 : 0)
		.thenComparing(info -> info.getTeam() == null ? "" : info.getTeam().getName())
		.thenComparing(info -> info.getProfile().name(), String.CASE_INSENSITIVE_ORDER);

	private static Snap snap = Snap.missing();
	private static long seenAt;
	private static int previousSeconds = -1;
	private static Kind previousKind = Kind.MISSING;
	private static boolean cycle;
	private static long anchorMs;
	private static int elapsedAtAnchor;
	private static long cooldownEndMs;
	private static boolean titled;
	private static int parseTick = Integer.MIN_VALUE;
	private static int alive = -1;
	private static boolean infested;
	private static boolean previousShowsSeconds;
	private static final Pattern ALIVE = Pattern.compile("(?i)alive:\\s*(\\d+)");
	/** Infested-plot line on the pests widget. Present only while pests are up. */
	private static final Pattern PLOTS = Pattern.compile("(?i)^plots:\\s*\\d");
	/** {@code GROSS! A Pest has appeared} and {@code YUCK! 4 Pests have spawned}. */
	static final Pattern SPAWN_CHAT = Pattern.compile(
		"(?i)^\\w+!\\s+(?:a\\s+)?(?:[\\uE018\\uE07F]\\s*)?(?:(\\d+)\\s+)?(?:[\\uE018\\uE07F]\\s*)?pests?\\s+(?:has appeared|have spawned|has spawned)\\b"
	);
	/** Counting up from Ready until the spawn chat. */
	private static boolean countingUp;
	/** Spawn chat arrived. The displayed time stays on that chat timestamp. */
	private static boolean frozen;
	private static long readyAtMs;
	/** Time the tool was held during this Ready window. */
	private static long farmedMs;
	/** When the current farming slice started, or {@code 0} while the tool is away. */
	private static long farmSliceAt;
	private static long chatSpawnAt;
	/** Spawn delays since Minecraft opened. Not cleared on world change. */
	private static long spawnDelayTotalMs;
	private static int spawnDelaySamples;

	private PestCooldown() {
	}

	public enum Kind {
		MISSING,
		COUNTING,
		READY,
		MAX
	}

	public record Snap(boolean present, Kind kind, int seconds, String label) {
		public static Snap missing() {
			return new Snap(false, Kind.MISSING, -1, "No widget");
		}

		public static Snap sample() {
			return new Snap(true, Kind.COUNTING, REDUCED_SECONDS, format(REDUCED_SECONDS));
		}
	}

	public static void tick(Minecraft client) {
		StrayConfig config = StrayConfig.get();
		if (client.player == null || client.level == null || !wherePestsLive()) {
			if (snap.present() || cycle || countingUp || frozen) {
				reset();
			}
			if (!dev.stray.Edition.LEGIT) { PestLoadoutSwap.tick(client); }
			return;
		}
		long now = System.currentTimeMillis();
		if (countingUp && chatSinceReady(now)) {
			commitChat(client, chatSpawnAt);
		} else if (countingUp) {
			accrue(client, now);
		}
		int tick = client.player.tickCount;
		if (parseTick == Integer.MIN_VALUE || tick < parseTick || tick - parseTick >= 5) {
			parseTick = tick;
			List<String> lines = tabLines(client);
			alive = findAlive(lines);
			infested = lines.stream().anyMatch(line -> PLOTS.matcher(line).find());
			Snap read = read(lines);
			if (read.present()) {
				boolean spawned = alive > 0 || infested || PestScoreboard.count(client) > 0 || PestEsp.nearby(client);
				track(read, now, client, spawned);
				seenAt = now;
			} else if (!countingUp && !frozen && (seenAt == 0L || now - seenAt > HOLD_MS)) {
				snap = Snap.missing();
				endCycle(Kind.MISSING);
				alive = -1;
				infested = false;
			}
		}
		if ((countingUp || frozen) && !cycle) {
			paintWait(now);
		}
		if (config.pestCooldownHudEnabled && cycle) {
			refresh(client, config, now);
		}
		if (!dev.stray.Edition.LEGIT) { PestLoadoutSwap.tick(client); }
	}

	/** Garden pest spawn chat. Offline spawns are not a timed ready window. */
	public static void onMessage(Component message, boolean overlay) {
		if (overlay || message == null || !SPAWN_CHAT.matcher(plain(message)).find()) {
			return;
		}
		chatSpawnAt = System.currentTimeMillis();
		if (countingUp && chatSinceReady(chatSpawnAt)) {
			commitChat(Minecraft.getInstance(), chatSpawnAt);
		}
	}

	/** A chat message without formatting codes, on one line. */
	static String plain(Component message) {
		return ChatFormatting.stripFormatting(message.getString()).replace('\n', ' ').trim();
	}

	/** The number, {@code fallback} when it is missing or too long. */
	static int digits(String raw, int fallback) {
		try {
			return Integer.parseInt(raw);
		} catch (NumberFormatException ignored) {
			return fallback;
		}
	}

	/** Ready window is on screen, counting or held after a spawn. */
	public static boolean spawnWaitActive() {
		return countingUp || frozen;
	}

	/** Still climbing. The tool has to be in hand, and the spawn chat stops it. */
	public static boolean spawnWaitCounting() {
		return countingUp && farmSliceAt > 0L;
	}

	public static int alive() {
		return alive;
	}

	/** True when the pests widget lists infested plot numbers. */
	public static boolean infested() {
		return infested;
	}

	/** Absolute cooldown end, or {@code 0} when the widget is not counting. */
	public static long endsAt() {
		return cycle ? cooldownEndMs : 0L;
	}

	public static Snap snap() {
		return snap;
	}

	public static void reset() {
		snap = Snap.missing();
		seenAt = 0L;
		endCycle(Kind.MISSING);
		parseTick = Integer.MIN_VALUE;
		alive = -1;
		infested = false;
		clearWait();
		if (!dev.stray.Edition.LEGIT) { PestLoadoutSwap.reset(); }
	}

	private static void clearWait() {
		countingUp = false;
		frozen = false;
		readyAtMs = 0L;
		farmedMs = 0L;
		farmSliceAt = 0L;
		chatSpawnAt = 0L;
	}

	private static void endCycle(Kind kind) {
		cycle = false;
		anchorMs = 0L;
		elapsedAtAnchor = 0;
		cooldownEndMs = 0L;
		titled = false;
		previousKind = kind;
		previousSeconds = -1;
		previousShowsSeconds = false;
	}

	private static void track(Snap read, long now, Minecraft client, boolean spawned) {
		if (read.kind() == Kind.READY) {
			noteReady(now, client, spawned);
			return;
		}
		if (read.kind() == Kind.MAX) {
			clearWait();
			endCycle(Kind.MAX);
			snap = read;
			return;
		}
		int seconds = read.seconds();
		if (readyAtMs > 0L) {
			clearWait();
		}
		boolean secondsShown = read.label().endsWith("s");
		int diff = seconds - previousSeconds;
		if (StrayDebug.enabled("pest")
			&& previousKind == Kind.COUNTING
			&& previousSeconds >= 0
			&& Math.abs(diff) > 10) {
			String sign = diff > 0 ? "+" : "";
			StrayDebug.tell(
				"Pest cooldown " + format(previousSeconds) + " -> " + format(seconds) + " (" + sign + diff + "s)"
			);
		}
		boolean drop = previousKind == Kind.COUNTING
			&& previousShowsSeconds
			&& secondsShown
			&& diff < -30;
		boolean restarted = cycle && previousSeconds >= 0 && diff > 15
			|| previousKind == Kind.READY || previousKind == Kind.MAX;
		if (!cycle || restarted) {
			cycle = true;
			anchorMs = now;
			elapsedAtAnchor = restarted ? 0 : Math.max(0, BASE_SECONDS - seconds);
			titled = elapsedAtAnchor >= SWAP_SECONDS;
		}
		if (drop && StrayDebug.enabled("pest")) {
			int at = StrayConfig.get().spawnSwapSeconds();
			StrayDebug.tell("Pest reduction " + -diff + "s off 5:00, swap at " + StrayConfig.formatPestClock(at));
		}
		long tabEnd = now + seconds * 1000L;
		if (takeTabEnd(tabEnd, secondsShown)) {
			cooldownEndMs = secondsShown ? tabEnd : tabEnd + 60_000L;
		}
		previousKind = Kind.COUNTING;
		previousSeconds = seconds;
		previousShowsSeconds = secondsShown;
	}

	/**
	 * Widget updates lag by a few seconds and never sit much higher than the
	 * real cooldown. A shorter reading is real: either the minute rolled, or
	 * a reduction set cut the timer.
	 */
	private static boolean takeTabEnd(long tabEnd, boolean secondsShown) {
		return cooldownEndMs <= 0L
			|| tabEnd > cooldownEndMs + 6_000L
			|| tabEnd + (secondsShown ? 1_000L : 60_000L) < cooldownEndMs;
	}

	/** First Ready sample arms the timer. It climbs only while a farming tool is held. */
	private static void noteReady(long now, Minecraft client, boolean spawned) {
		if (readyAtMs == 0L && !spawned) {
			countingUp = true;
			readyAtMs = now;
			accrue(client, now);
		}
		endCycle(Kind.READY);
		paintWait(now);
	}

	/** Add the time the farming tool has been held since the last slice. */
	private static void accrue(Minecraft client, long now) {
		if (farmSliceAt > 0L) {
			farmedMs += Math.max(0L, now - farmSliceAt);
		}
		farmSliceAt = FarmingHud.holdingTool(client.player) ? now : 0L;
	}

	/** The spawn chat is the end of the timer. The tab widget does not move it. */
	private static void commitChat(Minecraft client, long at) {
		if (FarmingHud.holdingTool(client.player) && farmSliceAt > 0L) {
			farmedMs += Math.max(0L, at - farmSliceAt);
		}
		farmSliceAt = 0L;
		countingUp = false;
		frozen = true;
		if (farmedMs <= 0L || client.player == null) {
			return;
		}
		spawnDelayTotalMs += farmedMs;
		spawnDelaySamples++;
		long average = spawnDelayTotalMs / spawnDelaySamples;
		client.player.sendSystemMessage(
			Chat.line("Pests took §f" + formatDelay(farmedMs) + "§7 to spawn (avg " + formatDelay(average) + ")")
		);
	}

	private static boolean chatSinceReady(long now) {
		return readyAtMs > 0L
			&& chatSpawnAt >= readyAtMs - 1_000L
			&& now - chatSpawnAt < 30_000L;
	}

	private static void paintWait(long now) {
		long elapsed = farmedMs + (farmSliceAt > 0L ? Math.max(0L, now - farmSliceAt) : 0L);
		snap = new Snap(true, Kind.READY, (int) (elapsed / 1000L), formatDelay(elapsed));
	}

	private static String formatDelay(long ms) {
		double seconds = ms / 1000.0;
		if (seconds >= 60.0) {
			int minutes = (int) (seconds / 60.0);
			return String.format(Locale.ROOT, "%dm %.1fs", minutes, seconds - minutes * 60.0);
		}
		return String.format(Locale.ROOT, "%.1fs", seconds);
	}

	private static void refresh(Minecraft client, StrayConfig config, long now) {
		int elapsed = elapsedAtAnchor + (int) Math.max(0L, (now - anchorMs) / 1000L);
		if (!titled && elapsed >= SWAP_SECONDS && config.pestCooldownTitle) {
			titled = true;
			title(client, config);
		}
		if (cooldownEndMs <= 0L) {
			return;
		}
		long leftMs = cooldownEndMs - now;
		if (leftMs <= 0L) {
			snap = Snap.missing();
			return;
		}
		int left = (int) ((leftMs + 999L) / 1000L);
		snap = new Snap(true, Kind.COUNTING, left, format(left));
	}

	private static String format(int seconds) {
		if (seconds >= 60) {
			return (seconds / 60) + "m " + (seconds % 60) + "s";
		}
		return seconds + "s";
	}

	private static void title(Minecraft client, StrayConfig config) {
		StrayTitle.show(
			Component.literal(Text.firstNonBlank(config.pestCooldownAlert, "Swap armor")).withColor(0xFF5A4A),
			Component.literal(Text.firstNonBlank(config.pestCooldownAlertSub, "5s left")),
			70 * 50
		);
		client.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_PLING.value(), 0.7f, 0.9f));
	}

	private static Snap read(List<String> lines) {
		Snap anywhere = null;
		boolean inPests = false;
		for (String line : lines) {
			if (pestsHeader(line)) {
				inPests = true;
				continue;
			}
			if (inPests && otherHeader(line)) {
				inPests = false;
				continue;
			}
			Snap parsed = parse(line);
			if (inPests && parsed != null) {
				return parsed;
			}
			if (anywhere == null) {
				anywhere = parsed;
			}
		}
		return anywhere != null ? anywhere : Snap.missing();
	}

	private static Snap parse(String line) {
		Matcher matcher = COOLDOWN.matcher(line);
		if (!matcher.matches()) {
			return null;
		}
		if (matcher.group(1) != null) {
			return new Snap(true, Kind.READY, 0, "Ready");
		}
		if (matcher.group(2) != null) {
			return new Snap(true, Kind.MAX, -1, "Max pests");
		}
		if (matcher.group(5) != null) {
			int seconds = Integer.parseInt(matcher.group(5));
			return new Snap(true, Kind.COUNTING, seconds, seconds + "s");
		}
		int minutes = Integer.parseInt(matcher.group(3));
		if (matcher.group(4) == null) {
			return new Snap(true, Kind.COUNTING, minutes * 60, minutes + "m");
		}
		int seconds = Integer.parseInt(matcher.group(4));
		return new Snap(true, Kind.COUNTING, minutes * 60 + seconds, minutes + "m " + seconds + "s");
	}

	private static int findAlive(List<String> lines) {
		for (String line : lines) {
			Matcher matcher = ALIVE.matcher(line);
			if (matcher.find()) {
				return digits(matcher.group(1), -1);
			}
		}
		return -1;
	}

	private static boolean pestsHeader(String line) {
		return line.length() <= 24
			&& !line.toLowerCase(Locale.ROOT).contains("cooldown")
			&& PESTS_HEADER.matcher(line).matches();
	}

	private static boolean otherHeader(String line) {
		String key = line.toLowerCase(Locale.ROOT);
		return key.endsWith(":")
			&& !key.startsWith("alive")
			&& !key.startsWith("cooldown")
			&& !key.startsWith("infested")
			&& !key.startsWith("bonus")
			&& !key.startsWith("plots");
	}

	public static List<String> tabLines(Minecraft client) {
		List<String> lines = new ArrayList<>();
		for (PlayerInfo info : tabEntries(client)) {
			String line = clean(NickSteal.toLegacy(TabList.displayName(info)));
			if (!line.isEmpty()) {
				lines.add(line);
			}
		}
		return lines;
	}

	/** The tab list's entries in the order vanilla shows them. */
	public static List<PlayerInfo> tabEntries(Minecraft client) {
		List<PlayerInfo> infos = new ArrayList<>(client.player.connection.getListedOnlinePlayers());
		infos.sort(TAB_ORDER);
		return infos;
	}

	static String clean(String text) {
		return Text.collapse(Text.strip(text).replace('\u00A0', ' ')).trim();
	}

	static boolean wherePestsLive() {
		return SkyblockLocation.inGarden()
			|| SkyblockLocation.inSkyblock && (greenhouse(SkyblockLocation.area) || greenhouse(SkyblockLocation.poi));
	}

	private static boolean greenhouse(String place) {
		return place != null && place.toLowerCase(Locale.ROOT).contains("greenhouse");
	}
}
