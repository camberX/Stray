package dev.stray.client.mining;

import dev.stray.client.util.TabList;
import dev.stray.client.util.Text;
import dev.stray.client.config.StrayConfig;
import dev.stray.client.net.ServerTicks;
import dev.stray.client.item.ItemText;
import dev.stray.client.location.SkyblockLocation;
import dev.stray.client.ui.StrayScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.scores.PlayerTeam;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class MiningTracker {
	private static final Pattern INLINE = Pattern.compile(
		"^(.+?)(?:\\s*[:\\-–]\\s*|\\s+)(\\d+(?:\\.\\d+)?\\s*%|\\d+\\s*/\\s*\\d+|done|complete|✔)$",
		Pattern.CASE_INSENSITIVE
	);
	private static final Pattern PERCENT = Pattern.compile("^(\\d+(?:\\.\\d+)?)\\s*%$");
	private static final Pattern RATIO = Pattern.compile("^(\\d+)\\s*/\\s*(\\d+)$");
	private static final Pattern WIDGET = Pattern.compile(
		"^(players?\\b|info|area\\b|server\\b|gems\\b|profile\\b|sb level|bank\\b|skills\\b|stats\\b|event\\b|pet\\b|powders?\\b|crystals?\\b|pickaxe ability|unclaimed|forges?\\b|timers\\b|party\\b|slayer\\b|active effects|bestiary|essence|collection|fire sales|election|north stars|guests\\b|coop\\b|island\\b|minions?\\b|account info|dungeon stats|player stats|puzzles\\b|opened rooms).*",
		Pattern.CASE_INSENSITIVE
	);
	private static final Comparator<PlayerInfo> TAB_ORDER = Comparator
		.comparingInt((PlayerInfo info) -> -info.getTabListOrder())
		.thenComparingInt(info -> info.getGameMode() == GameType.SPECTATOR ? 1 : 0)
		.thenComparing(info -> {
			PlayerTeam team = info.getTeam();
			return team == null ? "" : team.getName();
		})
		.thenComparing(info -> info.getProfile().name(), String.CASE_INSENSITIVE_ORDER);
	private static final long ALERT_MS = 3500L;
	/**
	 * Cooldown starts on cast and is shared by every pickaxe ability.
	 * Mining Speed Boost, Maniac Miner, Gemstone Infusion, and Sheer Force
	 * are 120s at every level. Pickobulus is 60/50/40s and Tunnel Vision is
	 * 120/110/110s by ability level. A fuel tank (2/4/6/10%), the Pickaxe
	 * Cooldown attribute (1% per level, up to 10%), Sky Mall (−20%), and the
	 * mineshaft roll (−25%) shorten it. Entering a Glacite Mineshaft clears
	 * it. The tab widget and the held tool's Cooldown line already include
	 * those, so they replace this base.
	 */
	private static final int BASE_SECONDS = 120;
	private static final int PICKOBULUS_SECONDS = 60;
	private static final Pattern CLOCK = Pattern.compile(
		"(?i)(?:(\\d{1,2})\\s*m(?:in(?:ute)?s?)?(?:\\s*(\\d{1,2})\\s*s(?:ec(?:ond)?s?)?)?|(\\d{1,3})\\s*s(?:ec(?:ond)?s?)?|(\\d{1,2}):(\\d{2}))"
	);
	/** How long an ability runs, in its tooltip: "Increases ... by 40% for 30s." */
	private static final Pattern RUNS_FOR = Pattern.compile("(?i)\\bfor (\\d{1,3})\\s*s(?:ec(?:ond)?s?)?\\b");
	private static final Pattern ABILITY_HEADER = Pattern.compile("(?i)^pickaxe ability:?$");

	private static final Object LOCK = new Object();
	private static List<Commission> commissions = List.of();
	/** Each commission's progress as the tab list last showed it. */
	private static final java.util.Map<String, String> lastTab = new java.util.HashMap<>();
	/**
	 * Progress Stray worked out before the tab list caught up (a titanium ore broken, the
	 * "Commission Complete!" line). Dropped as soon as the tab list shows something new.
	 */
	private static final java.util.Map<String, Commission> ahead = new java.util.HashMap<>();
	private static final Pattern COMPLETE = Pattern.compile("^(.+?) Commission Complete!.*$");
	private static String ability = "Pickaxe";
	private static boolean abilityReady = true;
	private static long cooldownUntil;
	private static long cooldownTotal = BASE_SECONDS * 1000L;
	private static long cooldownStarted;
	/** The ability running right now (cast, not expired yet), or "" when none. */
	private static String activeName = "";
	/** The server tick it was cast on. */
	private static long activeStarted;
	/** Its length from the pickaxe's tooltip, in ticks; 0 when that wasn't found. */
	private static int activeLength;
	private static final long MAX_ACTIVE_TICKS = 90 * 20L;
	private static String trackedArea = "";
	private static boolean sawArea;
	private static String alertName = "";
	private static long alertUntil;
	/** The READY title, to take down when the ability is used. */
	private static Object readyTitle;
	private static long castAt;
	/** "is now available" can come this long after the next cast. */
	private static final long LATE_READY_MS = 5000L;
	private static int parseTick = Integer.MIN_VALUE;
	private static int snapTick = Integer.MIN_VALUE;
	private static Snapshot snapCache;

	private MiningTracker() {
	}

	public static void tick(Minecraft client) {
		if (client.player == null || client.level == null) {
			synchronized (LOCK) {
				commissions = List.of();
			}
			parseTick = Integer.MIN_VALUE;
			snapTick = Integer.MIN_VALUE;
			snapCache = null;
			return;
		}
		if (!needed(client)) {
			return;
		}
		int t = client.player.tickCount;
		boolean hot;
		synchronized (LOCK) {
			hot = !commissions.isEmpty() || !abilityReady;
		}
		hot = hot || inMiningIsland();
		int interval = hot ? 10 : 20;
		if (parseTick != Integer.MIN_VALUE && t - parseTick < interval && t >= parseTick) {
			return;
		}
		parseTick = t;
		List<Commission> parsed = readCommissions(client);
		syncAbility(client);
		synchronized (LOCK) {
			commissions = merge(parsed);
			if (!abilityReady && System.currentTimeMillis() >= cooldownUntil) {
				abilityReady = true;
			}
		}
		snapTick = Integer.MIN_VALUE;
	}

	public static void onChat(Component message) {
		String text = plain(message);
		if (text.isEmpty()) {
			return;
		}
		Matcher complete = COMPLETE.matcher(text);
		if (complete.matches()) {
			markComplete(complete.group(1).trim());
			return;
		}
		String key = text.toLowerCase(Locale.ROOT);
		if (key.contains("has expired")) {
			String expired = abilityIn(text);
			synchronized (LOCK) {
				// Only its own line: "Your Kill Combo has expired!" and potions say the same.
				if (expired != null && expired.equals(activeName)) {
					// Learn how long this ability lasts, for the countdown next time.
					long ticks = ServerTicks.seen() - activeStarted;
					if (ticks >= 40L && ticks <= MAX_ACTIVE_TICKS) {
						StrayConfig.get().pickaxeAbilityTicks.put(activeName, (int) ticks);
						dev.stray.client.config.UnloadState.markDirty();
					}
					activeName = "";
				}
			}
			return;
		}
		int mentioned = key.contains("cooldown") ? clockSeconds(text) : -1;
		if (mentioned >= 0) {
			String named = abilityIn(text);
			applyRemaining(named == null ? ability : named, mentioned);
			return;
		}
		String name = abilityIn(text);
		if (name == null) {
			return;
		}
		if (key.contains("is now available")) {
			if (justCast()) {
				return; // about the last cooldown, not the one that just started
			}
			markReady(name, true);
			return;
		}
		if (key.contains("you used") && key.contains("pickaxe ability")) {
			startCooldown(name);
			hideReady();
			if (name.equals("Pickobulus")) {
				return; // goes off at once: only a cooldown, nothing to count down
			}
			int length = tooltipSeconds(name) * 20;
			synchronized (LOCK) {
				activeName = name;
				activeLength = length;
				activeStarted = ServerTicks.seen();
			}
		}
	}

	public static void reset() {
		synchronized (LOCK) {
			commissions = List.of();
			lastTab.clear();
			ahead.clear();
			alertName = "";
			alertUntil = 0L;
			activeName = "";
		}
		parseTick = Integer.MIN_VALUE;
		snapTick = Integer.MIN_VALUE;
		snapCache = null;
		trackedArea = "";
		sawArea = false;
	}

	public static Snapshot snapshot() {
		Minecraft client = Minecraft.getInstance();
		int tick = client.player == null ? -1 : client.player.tickCount;
		if (snapCache != null && tick == snapTick) {
			return snapCache;
		}
		Snapshot snap;
		synchronized (LOCK) {
			long now = System.currentTimeMillis();
			boolean ready = abilityReady || now >= cooldownUntil;
			float remain = 0f;
			float progress = 1f;
			String label = "Ready";
			if (!ready) {
				remain = Math.max(0f, (cooldownUntil - now) / 1000f);
				progress = cooldownTotal <= 0L ? 0f : 1f - Math.min(1f, (cooldownUntil - now) / (float) cooldownTotal);
				label = formatTime(remain);
			}
			boolean alert = StrayConfig.get().miningHudOn() && StrayConfig.get().miningAbilityAlert && now < alertUntil && !alertName.isEmpty();
			float alertT = alert ? Math.min(1f, (alertUntil - now) / (float) ALERT_MS) : 0f;
			boolean mining = inMiningIsland() || !commissions.isEmpty() || !ready || alert;
			snap = new Snapshot(
				mining,
				SkyblockLocation.area,
				List.copyOf(commissions),
				ability,
				label,
				ready,
				progress,
				alert ? alertName : "",
				alertT
			);
		}
		snapTick = tick;
		snapCache = snap;
		return snap;
	}

	/** The ability running right now, counted in server ticks so it slows down with lag; null when none runs. */
	public static Active active() {
		synchronized (LOCK) {
			if (activeName.isEmpty()) {
				return null;
			}
			long since = ServerTicks.seen() - activeStarted;
			int length = activeLength > 0 ? activeLength : activeTicks(activeName);
			// Not dropped when the learned length is over: the "expired" line still has to correct it.
			if (since > MAX_ACTIVE_TICKS) {
				activeName = ""; // missed the "expired" line
				return null;
			}
			return new Active(activeName, length <= 0 ? -1 : (int) Math.max(0L, length - since));
		}
	}

	/** Without a tooltip: how long this ability runs, as learned from its last use; 0 while that is not known yet. */
	private static int activeTicks(String name) {
		StrayConfig config = StrayConfig.get();
		Integer ticks = config.pickaxeAbilityTicks.get(name);
		Integer seconds = config.pickaxeAbilityDurations.get(name);
		int known = seconds == null ? 0 : seconds * 20;
		// Under half the known length was learned from another "expired" line (Kill Combo): not used.
		return ticks != null && ticks >= known / 2 ? ticks : known;
	}

	/** {@code ticksLeft} is -1 while the ability's length is not known yet. */
	public record Active(String name, int ticksLeft) {
	}

	public static boolean inMiningIsland() {
		String area = SkyblockLocation.area.toLowerCase(Locale.ROOT);
		if (area.isEmpty()) {
			return false;
		}
		return area.contains("dwarven")
			|| area.contains("crystal hollow")
			|| area.contains("glacite")
			|| area.contains("mines of divan")
			|| area.contains("magma field")
			|| area.contains("precursor")
			|| area.contains("goblin holdout")
			|| area.contains("mithril deposit")
			|| area.contains("khazad")
			|| area.contains("the forge")
			|| area.contains("forge")
			|| area.contains("base camp")
			|| area.contains("mineshaft")
			|| area.contains("quarry")
			|| area.contains("rampart")
			|| area.contains("upper mines")
			|| area.contains("royal mines")
			|| area.contains("cliffside veins")
			|| area.contains("lava springs")
			|| area.contains("divan")
			|| area.contains("deep cavern");
	}

	private static void syncAbility(Minecraft client) {
		watchArea();
		AbilityLine live = readAbility(client);
		if (live == null) {
			return;
		}
		long now = System.currentTimeMillis();
		if (live.ready) {
			boolean freshCast;
			synchronized (LOCK) {
				// the tab widget can still say "Available" for a moment after a cast
				freshCast = cooldownStarted > 0L && now - cooldownStarted < 2000L;
			}
			if (!freshCast) {
				markReady(live.name == null ? ability : live.name, true);
			}
			return;
		}
		if (live.seconds >= 0) {
			// the tab list's countdown is the source of truth
			applyRemaining(live.name == null ? ability : live.name, live.seconds);
		} else if (live.name != null) {
			synchronized (LOCK) {
				ability = live.name;
			}
		}
	}

	private static void watchArea() {
		String area = SkyblockLocation.area == null ? "" : SkyblockLocation.area;
		if (area.isEmpty()) {
			return;
		}
		boolean shaft = area.toLowerCase(Locale.ROOT).contains("mineshaft");
		boolean wasShaft = trackedArea.toLowerCase(Locale.ROOT).contains("mineshaft");
		if (sawArea && shaft && !wasShaft) {
			boolean cooling;
			synchronized (LOCK) {
				cooling = !abilityReady && System.currentTimeMillis() < cooldownUntil;
			}
			markReady(ability, cooling);
		}
		trackedArea = area;
		sawArea = true;
	}

	private static AbilityLine readAbility(Minecraft client) {
		if (client.player == null || client.player.connection == null) {
			return null;
		}
		List<PlayerInfo> infos = new ArrayList<>(client.player.connection.getListedOnlinePlayers());
		infos.sort(TAB_ORDER);
		List<String> lines = new ArrayList<>(infos.size());
		for (PlayerInfo info : infos) {
			lines.add(cleanName(plain(TabList.displayName(info))));
		}
		return abilityLine(lines);
	}

	/**
	 * The widget is its header and one line ({@code Mining Speed Boost: 59s}). Only
	 * that line counts: a time in whatever widget comes next is not the cooldown.
	 */
	private static AbilityLine abilityLine(List<String> lines) {
		boolean section = false;
		for (String line : lines) {
			if (line.isEmpty()) {
				continue;
			}
			if (!section) {
				section = ABILITY_HEADER.matcher(line).matches();
				continue;
			}
			if (isNewWidget(line)) {
				break;
			}
			String key = line.toLowerCase(Locale.ROOT);
			int seconds = clockSeconds(line);
			boolean ready = seconds < 0 && !key.contains("not ready")
				&& (key.contains("available") || key.endsWith("ready") || key.endsWith("ready!"));
			return new AbilityLine(abilityIn(line), seconds, ready);
		}
		return section ? new AbilityLine(null, -1, false) : null;
	}

	private static void startCooldown(String name) {
		int seconds = loreSeconds();
		if (seconds <= 0) {
			seconds = baseSeconds(name);
		}
		long now = System.currentTimeMillis();
		synchronized (LOCK) {
			ability = name;
			abilityReady = false;
			cooldownStarted = now;
			cooldownTotal = seconds * 1000L;
			cooldownUntil = now + cooldownTotal;
		}
		snapTick = Integer.MIN_VALUE;
	}

	private static void applyRemaining(String name, int seconds) {
		if (seconds <= 0) {
			markReady(name, true);
			return;
		}
		long now = System.currentTimeMillis();
		synchronized (LOCK) {
			if (name != null && !name.isBlank() && !"Pickaxe".equals(name)) {
				ability = name;
			}
			long end = now + seconds * 1000L;
			// tab shows whole seconds: only correct when we're more than a second off
			boolean replace = abilityReady || cooldownUntil <= now || Math.abs(end - cooldownUntil) > 1000L;
			abilityReady = false;
			if (!replace) {
				return;
			}
			cooldownUntil = end;
			if (cooldownStarted > 0L && end > cooldownStarted) {
				cooldownTotal = end - cooldownStarted;
			} else {
				cooldownTotal = Math.max(seconds, baseSeconds(ability)) * 1000L;
			}
		}
		snapTick = Integer.MIN_VALUE;
	}

	private static void hideReady() {
		synchronized (LOCK) {
			castAt = System.currentTimeMillis();
			alertName = "";
			alertUntil = 0L;
			dev.stray.client.hud.StrayTitle.clear(readyTitle);
			readyTitle = null;
		}
	}

	private static boolean justCast() {
		synchronized (LOCK) {
			return System.currentTimeMillis() - castAt < LATE_READY_MS;
		}
	}

	private static boolean running() {
		Active active = active();
		return active != null && active.ticksLeft() != 0;
	}

	private static void markReady(String name, boolean alert) {
		boolean wasReady;
		synchronized (LOCK) {
			wasReady = abilityReady && cooldownUntil <= System.currentTimeMillis();
			if (name != null && !name.isBlank() && !"Pickaxe".equals(name)) {
				ability = name;
			}
			abilityReady = true;
			cooldownUntil = 0L;
			cooldownStarted = 0L;
			if (alert && !wasReady && StrayConfig.get().miningAbilityAlert && !justCast() && !running()) {
				alertName = ability;
				alertUntil = System.currentTimeMillis() + ALERT_MS;
				dev.stray.client.hud.StrayTitle.show("§b§lREADY", "§f" + ability, (int) ALERT_MS);
				readyTitle = dev.stray.client.hud.StrayTitle.current();
			}
		}
		snapTick = Integer.MIN_VALUE;
	}

	private static String abilityIn(String text) {
		String key = text.toLowerCase(Locale.ROOT);
		if (key.contains("pickobulus") || key.contains("pickobolus")) {
			return "Pickobulus";
		}
		if (key.contains("mining speed boost")) {
			return "Mining Speed Boost";
		}
		if (key.contains("maniac miner")) {
			return "Maniac Miner";
		}
		if (key.contains("gemstone infusion")) {
			return "Gemstone Infusion";
		}
		if (key.contains("sheer force")) {
			return "Sheer Force";
		}
		if (key.contains("tunnel vision")) {
			return "Tunnel Vision";
		}
		if (key.contains("anomalous desire")) {
			return "Anomalous Desire";
		}
		return null;
	}

	private static int baseSeconds(String name) {
		String key = name == null ? "" : name.toLowerCase(Locale.ROOT);
		if (key.contains("pickobulus") || key.contains("pickobolus")) {
			return PICKOBULUS_SECONDS;
		}
		return BASE_SECONDS;
	}

	private static int loreSeconds() {
		Minecraft client = Minecraft.getInstance();
		if (client.player == null) {
			return 0;
		}
		ItemStack held = client.player.getMainHandItem();
		if (held == null || held.isEmpty()) {
			return 0;
		}
		ItemText text = ItemText.capture(held);
		if (text.lore() == null) {
			return 0;
		}
		int found = 0;
		boolean ability = false;
		for (Component line : text.lore().lines()) {
			String plain = plain(line);
			if (abilityIn(plain) != null || plain.toLowerCase(Locale.ROOT).contains("pickaxe ability")) {
				ability = true;
			}
			if (!plain.toLowerCase(Locale.ROOT).contains("cooldown")) {
				continue;
			}
			int seconds = clockSeconds(plain);
			if (seconds >= 10 && seconds <= 180 && (ability || found == 0)) {
				found = seconds;
				if (ability) {
					return seconds;
				}
			}
		}
		return found;
	}

	/** How long this ability runs, from the tooltip of the held pickaxe or another one in the hotbar; 0 if none says. */
	private static int tooltipSeconds(String name) {
		Minecraft client = Minecraft.getInstance();
		if (client.player == null) {
			return 0;
		}
		int seconds = tooltipSeconds(client.player.getMainHandItem(), name);
		for (int slot = 0; slot < 9 && seconds == 0; slot++) {
			seconds = tooltipSeconds(client.player.getInventory().getItem(slot), name);
		}
		return seconds;
	}

	private static int tooltipSeconds(ItemStack stack, String name) {
		if (stack == null || stack.isEmpty()) {
			return 0;
		}
		ItemText text = ItemText.capture(stack);
		if (text.lore() == null) {
			return 0;
		}
		List<String> lines = new ArrayList<>();
		for (Component line : text.lore().lines()) {
			lines.add(plain(line));
		}
		return runsFor(lines, name);
	}

	/** Reads from the "Ability: name" line to its cooldown; joined, as the sentence wraps anywhere. */
	private static int runsFor(List<String> lines, String name) {
		StringBuilder about = null;
		for (String line : lines) {
			String key = line.trim().toLowerCase(Locale.ROOT);
			if (about == null) {
				if (key.contains("ability:") && name.equals(abilityIn(line))) {
					about = new StringBuilder();
				}
				continue;
			}
			if (key.isEmpty() || key.startsWith("cooldown")) {
				break;
			}
			about.append(line.trim()).append(' ');
		}
		int seconds = 0;
		if (about != null) {
			Matcher matcher = RUNS_FOR.matcher(about);
			while (matcher.find()) {
				seconds = Integer.parseInt(matcher.group(1));
			}
		}
		return seconds * 20L <= MAX_ACTIVE_TICKS ? seconds : 0;
	}

	private static int clockSeconds(String text) {
		if (text == null || text.isEmpty()) {
			return -1;
		}
		Matcher matcher = CLOCK.matcher(text);
		if (!matcher.find()) {
			return -1;
		}
		if (matcher.group(1) != null) {
			int minutes = Integer.parseInt(matcher.group(1));
			int seconds = matcher.group(2) == null ? 0 : Integer.parseInt(matcher.group(2));
			int total = minutes * 60 + seconds;
			return total <= 180 ? total : -1;
		}
		if (matcher.group(3) != null) {
			int seconds = Integer.parseInt(matcher.group(3));
			return seconds <= 180 ? seconds : -1;
		}
		int minutes = Integer.parseInt(matcher.group(4));
		int seconds = Integer.parseInt(matcher.group(5));
		if (seconds >= 60) {
			return -1;
		}
		int total = minutes * 60 + seconds;
		return total <= 180 ? total : -1;
	}

	private record AbilityLine(String name, int seconds, boolean ready) {
	}

	public static List<Commission> commissions() {
		synchronized (LOCK) {
			return commissions;
		}
	}

	public static boolean hasTitaniumCommission() {
		return titaniumFilter().active();
	}

	public static MiningAreas.TitaniumFilter titaniumFilter() {
		List<Commission> copy;
		synchronized (LOCK) {
			copy = commissions;
		}
		return MiningAreas.filter(copy);
	}

	private static boolean needed(Minecraft client) {
		StrayConfig config = StrayConfig.get();
		if (config.miningHudOn() || config.pickaxeAbilityOn() || config.titaniumEsp || config.gemstoneEsp) {
			return true;
		}
		return client.gui.screen() instanceof StrayScreen;
	}

	private static List<Commission> readCommissions(Minecraft client) {
		if (client.player == null) {
			return List.of();
		}
		ClientPacketListener connection = client.player.connection;
		if (connection == null) {
			return List.of();
		}
		List<PlayerInfo> infos = new ArrayList<>(connection.getListedOnlinePlayers());
		infos.sort(TAB_ORDER);
		List<Commission> out = new ArrayList<>(4);
		boolean section = false;
		String pending = null;
		int limit = Math.min(80, infos.size());
		for (int i = 0; i < limit; i++) {
			String line = cleanName(plain(TabList.displayName(infos.get(i))));
			if (line.isEmpty()) {
				continue;
			}
			if (isCommissionsHeader(line)) {
				section = true;
				pending = null;
				continue;
			}
			if (!section) {
				continue;
			}
			if (isNewWidget(line)) {
				break;
			}
			Progress only = progressOnly(line);
			if (only != null && pending != null) {
				out.add(new Commission(pending, only.label, only.fraction, only.done));
				pending = null;
				continue;
			}
			Commission inline = inline(line);
			if (inline != null) {
				out.add(inline);
				pending = null;
				continue;
			}
			pending = line;
		}
		return List.copyOf(out);
	}

	private static boolean isCommissionsHeader(String line) {
		String key = line.toLowerCase(Locale.ROOT);
		return key.equals("commissions") || key.equals("commission");
	}

	private static boolean isNewWidget(String line) {
		return WIDGET.matcher(line).matches();
	}

	private static Commission inline(String line) {
		Matcher matcher = INLINE.matcher(line);
		if (!matcher.matches()) {
			return null;
		}
		Progress progress = progressOnly(matcher.group(2).trim());
		if (progress == null) {
			return null;
		}
		String name = cleanName(matcher.group(1));
		if (name.isEmpty()) {
			return null;
		}
		return new Commission(name, progress.label, progress.fraction, progress.done);
	}

	private static Progress progressOnly(String line) {
		String text = line.trim();
		if (text.equalsIgnoreCase("done") || text.equalsIgnoreCase("complete") || text.equals("✔")) {
			return new Progress("Done", 1f, true);
		}
		Matcher percent = PERCENT.matcher(text);
		if (percent.matches()) {
			float value = Float.parseFloat(percent.group(1));
			float fraction = Math.max(0f, Math.min(1f, value / 100f));
			return new Progress(Math.round(value) + "%", fraction, fraction >= 0.999f);
		}
		Matcher ratio = RATIO.matcher(text);
		if (ratio.matches()) {
			int have = Integer.parseInt(ratio.group(1));
			int need = Math.max(1, Integer.parseInt(ratio.group(2)));
			float fraction = Math.max(0f, Math.min(1f, have / (float) need));
			return new Progress(have + "/" + need, fraction, have >= need);
		}
		return null;
	}

	private static String cleanName(String value) {
		if (value == null) {
			return "";
		}
		String text = Text.strip(value.replace('\u00A0', ' ')).trim();
		text = text.replaceAll("^[\\s•·▪▸►\\-–—★☆✔✅⏣]+", "");
		text = text.replaceAll("[:\\-–—]+$", "");
		return Text.collapse(text).trim();
	}

	private static String plain(Component component) {
		return component == null ? "" : Text.strip(component.getString()).replace('\u00A0', ' ').trim();
	}

	private static String formatTime(float seconds) {
		int total = Math.max(0, Math.round(seconds));
		int min = total / 60;
		int sec = total % 60;
		if (min > 0) {
			return min + ":" + String.format(Locale.ROOT, "%02d", sec);
		}
		return sec + "s";
	}

	public record Commission(String name, String progress, float fraction, boolean done) {
	}

	// ------------------------------------------------------------------ live progress

	/**
	 * The tab list's commissions with Stray's own progress on top, where the tab list hasn't
	 * changed since. Any change on the tab list wins.
	 */
	private static List<Commission> merge(List<Commission> parsed) {
		java.util.Set<String> names = new java.util.HashSet<>();
		List<Commission> out = new ArrayList<>(parsed.size());
		for (Commission tab : parsed) {
			names.add(tab.name());
			String before = lastTab.put(tab.name(), tab.progress());
			if (before != null && !before.equals(tab.progress())) {
				ahead.remove(tab.name());
			}
			out.add(ahead.getOrDefault(tab.name(), tab));
		}
		lastTab.keySet().retainAll(names);
		ahead.keySet().retainAll(names);
		return List.copyOf(out);
	}

	/** How many a commission asks for, or 0 when Stray doesn't know (shown as the tab shows it). */
	public static int needed(String name) {
		String key = name.toLowerCase(Locale.ROOT);
		if (key.equals("titanium miner")) {
			return 15;
		}
		if (key.endsWith(" titanium")) {
			return 10;
		}
		if (key.equals("mithril miner")) {
			return 350;
		}
		if (key.endsWith(" mithril")) {
			return 250;
		}
		if (key.equals("goblin slayer")) {
			return 100;
		}
		if (key.equals("ice walker slayer") || key.equals("glacite walker slayer")) {
			return 50;
		}
		return 0;
	}

	/** The progress to draw: "6/15" with numbers on (when the amount is known), else the tab's. */
	public static String shown(Commission commission) {
		int need = needed(commission.name());
		if (!StrayConfig.get().miningHudNumbers || need <= 0) {
			return commission.progress();
		}
		int have = commission.done() ? need : Math.min(need, Math.round(commission.fraction() * need));
		return have + "/" + need;
	}

	/** The titanium ore you were mining broke: one more for the titanium commissions it counts for. */
	public static void onTitaniumBroken(net.minecraft.core.BlockPos pos) {
		synchronized (LOCK) {
			List<Commission> out = new ArrayList<>(commissions.size());
			boolean changed = false;
			for (Commission commission : commissions) {
				int need = needed(commission.name());
				String key = commission.name().toLowerCase(Locale.ROOT);
				boolean counts = need > 0 && !commission.done() && key.contains("titanium")
					&& (key.equals("titanium miner") || MiningAreas.filter(List.of(commission)).allows(pos));
				if (!counts) {
					out.add(commission);
					continue;
				}
				int have = Math.min(need, Math.round(commission.fraction() * need) + 1);
				float fraction = have / (float) need;
				boolean done = have >= need;
				String label = done ? "Done" : commission.progress().contains("/") ? have + "/" + need : Math.round(fraction * 100f) + "%";
				Commission next = new Commission(commission.name(), label, fraction, done);
				ahead.put(commission.name(), next);
				out.add(next);
				changed = true;
			}
			if (changed) {
				commissions = List.copyOf(out);
				snapTick = Integer.MIN_VALUE;
			}
		}
	}

	/**
	 * Progress read from the Commissions menu: replaces what's shown for those commissions until
	 * the tab list next changes (the tab list stays the source the rest of the time).
	 */
	public static void fromMenu(List<Commission> read) {
		synchronized (LOCK) {
			List<Commission> out = new ArrayList<>(commissions.size());
			boolean changed = false;
			for (Commission commission : commissions) {
				Commission match = null;
				for (Commission r : read) {
					if (r.name().equalsIgnoreCase(commission.name())) {
						match = r;
					}
				}
				if (match != null && (match.done() != commission.done() || Math.abs(match.fraction() - commission.fraction()) > 0.001f)) {
					Commission next = new Commission(commission.name(), commission.progress().contains("/") && !match.done()
						? Math.round(match.fraction() * needed(commission.name())) + "/" + needed(commission.name()) : match.progress(), match.fraction(), match.done());
					ahead.put(commission.name(), next);
					out.add(next);
					changed = true;
				} else {
					out.add(commission);
				}
			}
			if (commissions.isEmpty()) {
				out.addAll(read);
				changed = !read.isEmpty();
			}
			if (changed) {
				commissions = List.copyOf(out);
				snapTick = Integer.MIN_VALUE;
			}
		}
	}

	/** "TITANIUM MINER Commission Complete!": that one is done, before the tab list says so. */
	private static void markComplete(String name) {
		synchronized (LOCK) {
			List<Commission> out = new ArrayList<>(commissions.size());
			boolean changed = false;
			for (Commission commission : commissions) {
				if (commission.name().equalsIgnoreCase(name) && !commission.done()) {
					Commission next = new Commission(commission.name(), "Done", 1f, true);
					ahead.put(commission.name(), next);
					out.add(next);
					changed = true;
				} else {
					out.add(commission);
				}
			}
			if (changed) {
				commissions = List.copyOf(out);
				snapTick = Integer.MIN_VALUE;
			}
		}
	}

	public record Snapshot(
		boolean present,
		String area,
		List<Commission> commissions,
		String ability,
		String abilityLabel,
		boolean abilityReady,
		float abilityProgress,
		String alertName,
		float alertT
	) {
	}

	private record Progress(String label, float fraction, boolean done) {
	}
}
