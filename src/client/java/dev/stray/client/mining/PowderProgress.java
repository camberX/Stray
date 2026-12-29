package dev.stray.client.mining;

import dev.stray.client.config.StrayConfig;
import dev.stray.client.location.SkyblockLocation;
import dev.stray.client.profile.ProfileViewer;
import dev.stray.client.util.Text;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Powder per hour and how much is left until powder stops giving SkyBlock XP. The tab list only has
 * the unspent powder, so what was spent on the Heart of the Mountain comes from the profile once per
 * session and is followed from there: spending or resetting the tree moves powder between the two
 * and never counts as a gain or a loss.
 */
public final class PowderProgress {
	private static final long SOFT_CAP = 600_000L;
	/** Without a gain for this long the timer pauses, and the wait is not counted. */
	private static final long IDLE_MS = 90_000L;
	private static final long MIN_RATE_MS = 30_000L;
	/** A longer break between two readings (another island) can't be put into a rate. */
	private static final long GAP_MS = 15_000L;
	private static final long RETRY_MS = 2 * 60_000L;
	private static final long HOTM_MS = 10_000L;
	/** Right after the tree was open, a rise this big is a refund and not mined. */
	private static final long REFUND = 50_000L;
	/** How fast the choice of the shown powder forgets older gains. */
	private static final double FOCUS_MS = 60_000d;
	private static final String HOTM = "Heart of the Mountain";
	private static final Pattern PROFILE = Pattern.compile("^\\s*Profile ID: ([0-9a-fA-F-]{32,36})");

	/** The amounts that give SkyBlock XP: one per {@code per} powder up to 600k, then less and less until the cap. */
	public enum Kind {
		MITHRIL("Mithril", 0xFF55FF55, 12_500_000L, 2_400d, 3.75d),
		GEMSTONE("Gemstone", 0xFFFF55FF, 20_000_000L, 2_500d, 4.25d),
		GLACITE("Glacite", 0xFF55FFFF, 20_000_000L, 2_500d, 4.25d);

		public final String label;
		public final int color;
		public final long cap;
		private final double per;
		private final double curve;

		Kind(String label, int color, long cap, double per, double curve) {
			this.label = label;
			this.color = color;
			this.cap = cap;
			this.per = per;
			this.curve = curve;
		}

		public int skyblockXp(long total) {
			long powder = Math.clamp(total, 0L, cap);
			if (powder <= SOFT_CAP) {
				return (int) (powder / per);
			}
			double over = 1_758_267d / cap * (powder - SOFT_CAP);
			return (int) (SOFT_CAP / per + curve * (Math.sqrt(1d + 8d * Math.sqrt(over + 9d)) - 3d));
		}
	}

	/** {@code total} is -1 while the spent powder is unknown, {@code perHour} NaN until it can be told. */
	public record View(Kind kind, long total, double perHour, boolean paused, boolean loading) {
		public boolean known() {
			return total >= 0;
		}

		public boolean maxed() {
			return total >= kind.cap;
		}

		public long left() {
			return Math.max(0L, kind.cap - total);
		}

		/** Millis to the cap at this rate, or -1. */
		public long etaMs() {
			return !known() || maxed() || Double.isNaN(perHour) || perHour <= 0d ? -1L : (long) (left() / perHour * 3_600_000d);
		}
	}

	private static final class Track {
		long unspent = -1;
		long readAt;
		/** A lower amount has to be read twice: the tab list can be half loaded after a lobby swap. */
		long lower = -1;
		long spentSince;
		long gained;
		long banked;
		long runStart;
		long lastGain;
		boolean running;
		double focus;

		void gain(long amount, long now) {
			if (running) {
				gained += amount;
			} else {
				// How long this first gain took isn't known, so counting starts after it.
				running = true;
				runStart = now;
			}
			lastGain = now;
		}

		void idle(long now) {
			if (running && now - lastGain > IDLE_MS) {
				banked += lastGain - runStart;
				running = false;
			}
		}

		double perHour(long now) {
			long active = banked + (running ? now - runStart : 0L);
			return active < MIN_RATE_MS || gained <= 0 ? Double.NaN : gained * 3_600_000d / active;
		}
	}

	private static final Track[] TRACKS = {new Track(), new Track(), new Track()};
	private static Kind shown;
	private static long focusAt;
	private static long hotmAt;
	private static boolean hotmShown;
	private static String profile = "";
	/** Per kind what the profile says: earned in total, then spent in each saved tree. Null until loaded. */
	private static Map<String, long[]> loaded;
	/** Spent powder per kind in the tree in use, or null. */
	private static Map<String, Long> spent;
	private static boolean fetching;
	private static long nextFetch;
	private static int generation;

	private PowderProgress() {
	}

	public static void onChat(String text) {
		Matcher id = PROFILE.matcher(text);
		if (!id.find()) {
			return;
		}
		String now = id.group(1).replace("-", "").toLowerCase(Locale.ROOT);
		if (!profile.isEmpty() && !profile.equals(now)) {
			for (int i = 0; i < TRACKS.length; i++) {
				TRACKS[i] = new Track();
			}
			shown = null;
			loaded = null;
			spent = null;
			fetching = false;
			nextFetch = 0L;
			generation++;
		}
		profile = now;
	}

	/** Starts the per hour count over. */
	public static void resetRates() {
		for (Track track : TRACKS) {
			track.gained = 0L;
			track.banked = 0L;
			track.running = false;
		}
	}

	public static void tick(Minecraft client) {
		if (!StrayConfig.get().powderHudOn()) {
			return;
		}
		long now = System.currentTimeMillis();
		if (hotmOpen(client)) {
			hotmAt = now;
		}
		for (Track track : TRACKS) {
			track.idle(now);
		}
		if (loaded != null || fetching || now < nextFetch || !MiningTracker.inMiningIsland()) {
			return;
		}
		fetching = true;
		for (Track track : TRACKS) {
			track.spentSince = 0L;
		}
		int started = generation;
		UUID uuid = client.getUser().getProfileId();
		String profileId = profile;
		CompletableFuture.supplyAsync(() -> ProfileViewer.earnedPowder(uuid, profileId)).handle((result, error) -> result).thenAccept(result -> client.execute(() -> {
			if (started != generation) {
				return;
			}
			fetching = false;
			loaded = result;
			nextFetch = System.currentTimeMillis() + RETRY_MS;
		}));
	}

	private static boolean hotmOpen(Minecraft client) {
		return client.gui.screen() instanceof AbstractContainerScreen<?> screen && Text.strip(screen.getTitle().getString()).trim().equals(HOTM);
	}

	/** The unspent powder in the tab list, once a second. */
	static void onTab(Map<String, Long> amounts) {
		long now = System.currentTimeMillis();
		hotmShown = hotmOpen(Minecraft.getInstance());
		Map<Kind, Long> gains = new HashMap<>();
		for (Kind kind : Kind.values()) {
			Long amount = amounts.get(kind.label);
			if (amount == null) {
				continue;
			}
			long gain = read(kind, TRACKS[kind.ordinal()], amount, now);
			if (gain > 0) {
				gains.put(kind, gain);
			}
		}
		if (!gains.isEmpty()) {
			focus(gains, now);
		}
		if (loaded != null && spent == null) {
			spent = treeInUse();
		}
	}

	/**
	 * The profile can be older than a switch between the saved trees, so the one in use is the one
	 * whose unspent powder matches the tab list best. Nothing spent is a choice too, for a tab list that shows all of it.
	 */
	private static Map<String, Long> treeInUse() {
		Map<String, Long> best = null;
		long closest = Long.MAX_VALUE;
		for (int tree : new int[] {1, 2, 0}) {
			Map<String, Long> candidate = new HashMap<>();
			long off = 0L;
			for (Kind kind : Kind.values()) {
				long[] powder = loaded.get(kind.label);
				long inTree = tree == 0 ? 0L : powder[tree];
				Track track = TRACKS[kind.ordinal()];
				if (track.unspent >= 0) {
					off += Math.abs(powder[0] - inTree - track.unspent - track.spentSince);
				}
				candidate.put(kind.label, inTree);
			}
			if (off < closest) {
				closest = off;
				best = candidate;
			}
		}
		return best;
	}

	private static long read(Kind kind, Track track, long amount, long now) {
		long before = track.unspent;
		boolean gap = now - track.readAt > GAP_MS;
		boolean treeOpened = hotmAt >= track.readAt - HOTM_MS;
		if (before >= 0 && amount < before && track.lower != amount) {
			track.lower = amount;
			return 0L;
		}
		track.lower = -1;
		track.unspent = amount;
		track.readAt = now;
		if (before < 0 || amount == before) {
			return 0L;
		}
		long change = amount - before;
		if (change < 0) {
			track.spentSince -= change;
			return 0L;
		}
		if (treeOpened && (hotmShown || change >= REFUND)) {
			// The tree was reset or another one picked: spent powder came back.
			track.spentSince -= change;
			return 0L;
		}
		if (gap) {
			return 0L;
		}
		track.gain(change, now);
		return change;
	}

	/** Shows the powder most was gained of lately, a maxed one only when nothing else comes in. */
	private static void focus(Map<Kind, Long> gains, long now) {
		Kind best = null;
		double most = 0d;
		double fade = Math.exp(-Math.min(now - focusAt, 600_000L) / FOCUS_MS);
		focusAt = now;
		for (Kind kind : Kind.values()) {
			Track track = TRACKS[kind.ordinal()];
			track.focus = track.focus * fade + gains.getOrDefault(kind, 0L);
			double score = track.focus * (total(kind) >= kind.cap ? 0.001d : 1d);
			if (score > most) {
				most = score;
				best = kind;
			}
		}
		if (best != null) {
			shown = best;
		}
	}

	private static long spentNow(Kind kind) {
		Long known = spent == null ? null : spent.get(kind.label);
		return known == null ? -1L : Math.max(0L, known + TRACKS[kind.ordinal()].spentSince);
	}

	private static long total(Kind kind) {
		long unspent = TRACKS[kind.ordinal()].unspent;
		long inTree = spentNow(kind);
		return unspent < 0 || inTree < 0 ? -1L : unspent + inTree;
	}

	/** The powder being mined; before the first gain, the one this island is mined for. */
	public static View view() {
		Kind kind = shown != null ? shown : SkyblockLocation.inCrystalHollows() ? Kind.GEMSTONE
			: inGlacite() ? Kind.GLACITE : Kind.MITHRIL;
		Track track = TRACKS[kind.ordinal()];
		return new View(kind, total(kind), track.perHour(System.currentTimeMillis()), !track.running, fetching);
	}

	private static boolean inGlacite() {
		String where = (SkyblockLocation.area + " " + SkyblockLocation.poi).toLowerCase(Locale.ROOT);
		return where.contains("glacite") || where.contains("mineshaft") || where.contains("base camp");
	}

	public static View sample() {
		return new View(Kind.GEMSTONE, 8_420_000L, 1_240_000d, false, false);
	}
}
