package dev.stray.client.slayer;

import dev.stray.client.config.SlayerSettings;
import dev.stray.client.config.StrayConfig;
import dev.stray.client.profile.ProfileViewer;
import net.minecraft.client.Minecraft;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Slayer level progress: the XP comes from the profile once per session and from the chat line
 * after each boss from then on. Works out how many bosses of the quest's tier the next level
 * takes, with the mayor's XP bonus or, once a boss was claimed, the XP it really gave (so events
 * and Jerry's rotating perks count too).
 */
public final class SlayerLevel {
	/**
	 * {@code xp} is -1 while unknown. {@code bosses} is -1 without a known tier, {@code etaMs} -1
	 * until two bosses were claimed in a row. {@code from} names who gives the bonus.
	 */
	public record Snapshot(SlayerType type, int tier, int level, int maxLevel, long xp, long start, long goal,
		double perBoss, long bosses, double multiplier, String from, long etaMs, boolean loading) {
		public boolean known() {
			return xp >= 0;
		}

		public boolean maxed() {
			return known() && level >= maxLevel;
		}

		public long left() {
			return Math.max(0, goal - xp);
		}

		public float fraction() {
			return maxed() ? 1f : !known() || goal <= start ? 0f : Math.clamp((float) (xp - start) / (goal - start), 0f, 1f);
		}
	}

	private static final Pattern PROFILE = Pattern.compile("^\\s*Profile ID: ([0-9a-fA-F-]{32,36})");
	private static final Pattern NEXT = Pattern.compile("^\\s*(\\w+) Slayer LVL (\\d) - Next LVL in ([\\d,]+) XP!");
	private static final Pattern MAXED = Pattern.compile("^\\s*(\\w+) Slayer LVL (\\d) - LVL MAXED OUT!");
	private static final Pattern LEVEL_UP = Pattern.compile("^\\s*LVL UP! ➜ (\\w+) Slayer LVL (\\d)!");
	private static final Pattern ELECTED = Pattern.compile("^\\s*\\w+ is elected Mayor for the year");

	private static final int[] BOSS_XP = {5, 25, 100, 500, 1500};
	private static final int[] VAMPIRE_XP = {10, 25, 60, 120, 150};
	private static final long RETRY_MS = 2 * 60_000L;
	/** The quest is gone for a moment between bosses; the HUD stays up that long. */
	private static final long LINGER_MS = 30_000L;
	/** How long the XP a boss really gave is trusted over the mayor data. */
	private static final long MEASURED_MS = 30 * 60_000L;
	private static final long PACE_GAP_MS = 10 * 60_000L;
	private static final int PACE_BOSSES = 8;

	private static String profile = "";
	/** Per profile: when to ask for its XP again; Long.MAX_VALUE once loaded. */
	private static final Map<String, Long> NEXT_FETCH = new HashMap<>();
	private static boolean fetching;

	private static SlayerType lastType;
	private static int lastTier;
	private static long lastQuestMs;

	// The last boss: what it gave (for the popup) and the multiplier that means.
	private static SlayerType chatType;
	private static String chatKey = "";
	private static double measured;
	private static long measuredAt;
	private static double measuredMayor;
	private static SlayerType gainType;
	private static long gain;
	private static long gainAt;
	private static boolean levelUp;
	private static final ArrayDeque<Long> CLAIMS = new ArrayDeque<>();

	private SlayerLevel() {
	}

	private static SlayerSettings settings() {
		return StrayConfig.get().slayer;
	}

	// ---------------------------------------------------------------- stored XP

	/** Which profile of which account the XP belongs to. */
	private static String key() {
		UUID uuid = Minecraft.getInstance().getUser().getProfileId();
		return Integer.toHexString((uuid + profile).hashCode());
	}

	private static long stored(SlayerType type) {
		return settings().levelXp.getOrDefault(key() + "/" + type.dataKey, -1L);
	}

	private static void store(SlayerType type, long xp) {
		Long old = settings().levelXp.put(key() + "/" + type.dataKey, xp);
		if (old == null || old != xp) {
			StrayConfig.get().save();
		}
	}

	private static SlayerType byMob(String mob) {
		return switch (mob.toLowerCase(Locale.ROOT)) {
			case "zombie" -> SlayerType.REVENANT;
			case "spider" -> SlayerType.TARANTULA;
			case "wolf" -> SlayerType.SVEN;
			case "enderman" -> SlayerType.VOID;
			case "blaze" -> SlayerType.INFERNO;
			case "vampire" -> SlayerType.VAMPIRE;
			default -> null;
		};
	}

	private static String mob(SlayerType type) {
		return switch (type) {
			case REVENANT -> "Zombie";
			case TARANTULA -> "Spider";
			case SVEN -> "Wolf";
			case VOID -> "Enderman";
			case INFERNO -> "Blaze";
			case VAMPIRE -> "Vampire";
		};
	}

	static int baseXp(SlayerType type, int tier) {
		return tier < 1 || tier > 5 ? 0 : (type == SlayerType.VAMPIRE ? VAMPIRE_XP : BOSS_XP)[tier - 1];
	}

	// ---------------------------------------------------------------- chat

	/** Called for every chat line, also before SkyBlock was detected (the profile line comes first). */
	public static void onChat(String text) {
		Matcher id = PROFILE.matcher(text);
		if (id.find()) {
			profile = id.group(1).replace("-", "").toLowerCase(Locale.ROOT);
			return;
		}
		if (ELECTED.matcher(text).find()) {
			SlayerMayor.onElected();
			return;
		}
		Matcher next = NEXT.matcher(text);
		if (next.find()) {
			SlayerType type = byMob(next.group(1));
			int level = Integer.parseInt(next.group(2));
			int[] table = type == null ? null : ProfileViewer.slayerTable(mob(type));
			if (table != null && level < table.length) {
				onBoss(type, table[level] - Long.parseLong(next.group(3).replace(",", "")), false);
			}
			return;
		}
		Matcher up = LEVEL_UP.matcher(text);
		if (up.find()) {
			SlayerType type = byMob(up.group(1));
			int level = Integer.parseInt(up.group(2));
			int[] table = type == null ? null : ProfileViewer.slayerTable(mob(type));
			if (table != null && level >= 1 && level <= table.length) {
				// This line has no number: count the boss, the next one gives the exact XP.
				long old = stored(type);
				long guess = old < 0 ? 0 : old + Math.round(baseXp(type, tierOf(type)) * multiplier());
				long cap = level < table.length ? table[level] - 1L : Long.MAX_VALUE;
				onBoss(type, Math.clamp(guess, table[level - 1], cap), true);
				chatType = null;
			}
			return;
		}
		Matcher max = MAXED.matcher(text);
		if (max.find()) {
			SlayerType type = byMob(max.group(1));
			int[] table = type == null ? null : ProfileViewer.slayerTable(mob(type));
			if (table != null) {
				store(type, Math.max(stored(type), table[table.length - 1]));
			}
		}
	}

	private static int tierOf(SlayerType type) {
		return SlayerApi.type() == type && SlayerApi.tier() > 0 ? SlayerApi.tier() : lastType == type ? lastTier : 0;
	}

	private static void onBoss(SlayerType type, long xp, boolean leveled) {
		long now = System.currentTimeMillis();
		long old = stored(type);
		String key = key();
		int base = baseXp(type, tierOf(type));
		long diff = xp - old;
		// Only from one chat line to the next: the profile's number can be bosses behind.
		if (!leveled && chatType == type && chatKey.equals(key) && base > 0) {
			double ratio = (double) diff / base;
			if (ratio >= 0.99 && ratio <= 1.75) {
				measured = ratio;
				measuredAt = now;
				measuredMayor = SlayerMayor.get().multiplier();
			}
		}
		gain = old >= 0 && base > 0 && diff > 0 && diff <= base * 2L ? diff : 0;
		gainAt = now;
		gainType = type;
		levelUp = leveled;
		if (chatType != null && chatType != type || !CLAIMS.isEmpty() && now - CLAIMS.peekLast() > PACE_GAP_MS) {
			CLAIMS.clear();
		}
		CLAIMS.addLast(now);
		while (CLAIMS.size() > PACE_BOSSES) {
			CLAIMS.removeFirst();
		}
		chatType = type;
		chatKey = key;
		store(type, xp);
	}

	// ---------------------------------------------------------------- tick

	public static void tick(Minecraft client) {
		if (SlayerApi.type() != null) {
			if (lastType != SlayerApi.type() || lastTier != SlayerApi.tier()) {
				// Another boss or tier has its own pace.
				CLAIMS.clear();
			}
			lastType = SlayerApi.type();
			lastTier = SlayerApi.tier();
			lastQuestMs = System.currentTimeMillis();
		}
		if (!settings().level || !visible() || fetching) {
			return;
		}
		String key = key();
		if (System.currentTimeMillis() < NEXT_FETCH.getOrDefault(key, 0L)) {
			return;
		}
		fetching = true;
		UUID uuid = client.getUser().getProfileId();
		String profileId = profile;
		CompletableFuture.supplyAsync(() -> ProfileViewer.slayerXp(uuid, profileId)).handle((xp, error) -> xp).thenAccept(xp -> client.execute(() -> {
			fetching = false;
			NEXT_FETCH.put(key, xp == null ? System.currentTimeMillis() + RETRY_MS : Long.MAX_VALUE);
			if (xp == null || !key.equals(key())) {
				return;
			}
			for (SlayerType type : SlayerType.values()) {
				// XP only goes up, so the higher number is the newer one.
				store(type, Math.max(stored(type), xp.getOrDefault(mob(type), 0L)));
			}
		}));
	}

	// ---------------------------------------------------------------- display

	/** A quest is active, or was a moment ago. */
	public static boolean visible() {
		return lastType != null && System.currentTimeMillis() - lastQuestMs < LINGER_MS;
	}

	private static boolean measuredNow() {
		return measured > 0d && System.currentTimeMillis() - measuredAt < MEASURED_MS
			&& measuredMayor == SlayerMayor.get().multiplier();
	}

	private static double multiplier() {
		return measuredNow() ? measured : SlayerMayor.get().multiplier();
	}

	private static long eta(long bosses) {
		if (CLAIMS.size() < 2 || bosses <= 0) {
			return -1;
		}
		return (CLAIMS.peekLast() - CLAIMS.peekFirst()) / (CLAIMS.size() - 1) * bosses;
	}

	public static Snapshot snapshot() {
		SlayerType type = lastType;
		if (type == null) {
			return null;
		}
		SlayerMayor.Info mayor = SlayerMayor.get();
		double multiplier = multiplier();
		String from = multiplier <= 1.001 ? "" : !mayor.from().isEmpty() ? mayor.from() : mayor.mayor().equals("Jerry") ? "Jerry" : "Event";
		return snapshot(type, lastTier, stored(type), multiplier, from, fetching);
	}

	/** The snapshot for an amount of XP (also the HUD editor's sample). */
	public static Snapshot snapshot(SlayerType type, int tier, long xp, double multiplier, String from, boolean loading) {
		int[] table = ProfileViewer.slayerTable(mob(type));
		int level = 0;
		while (level < table.length && xp >= table[level]) {
			level++;
		}
		long start = level == 0 ? 0 : table[level - 1];
		long goal = level < table.length ? table[level] : start;
		double perBoss = baseXp(type, tier) * multiplier;
		long bosses = xp < 0 || perBoss <= 0 || level >= table.length ? -1 : (long) Math.ceil((goal - xp) / perBoss - 1e-6);
		return new Snapshot(type, tier, level, table.length, xp, start, goal, perBoss, bosses, multiplier, from, eta(bosses), loading);
	}

	/** XP of the last claimed boss, 0 when unknown or from another slayer than the shown one. */
	public static long gain() {
		return gainType == lastType ? gain : 0;
	}

	public static long sinceGainMs() {
		return System.currentTimeMillis() - gainAt;
	}

	public static boolean leveledUp() {
		return levelUp && gainType == lastType;
	}
}
