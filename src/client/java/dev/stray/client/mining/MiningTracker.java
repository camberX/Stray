package dev.stray.client.mining;

import dev.stray.client.util.TabList;
import dev.stray.client.util.Text;
import dev.stray.client.config.StrayConfig;
import dev.stray.client.farming.PestCooldown;
import dev.stray.client.hud.StrayTitle;
import dev.stray.client.net.ServerTicks;
import dev.stray.client.item.ItemText;
import dev.stray.client.location.SkyblockLocation;
import dev.stray.client.ui.StrayScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.UnaryOperator;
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
	/** The pickaxe abilities as Hypixel names them. */
	private static final String[] ABILITIES = {
		"Pickobulus", "Mining Speed Boost", "Maniac Miner", "Gemstone Infusion", "Sheer Force", "Tunnel Vision", "Anomalous Desire"
	};
	/** Parts of the area names on the mining islands. */
	private static final String[] MINING_AREAS = {
		"dwarven", "crystal hollow", "glacite", "divan", "magma field", "precursor", "goblin holdout", "mithril deposit",
		"khazad", "forge", "base camp", "mineshaft", "quarry", "rampart", "upper mines", "royal mines", "cliffside veins",
		"lava springs", "deep cavern"
	};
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
	private static final Map<String, String> lastTab = new HashMap<>();
	/**
	 * Progress Stray worked out before the tab list caught up (a titanium ore broken, the
	 * "Commission Complete!" line). Dropped as soon as the tab list shows something new.
	 */
	private static final Map<String, Commission> ahead = new HashMap<>();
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
		boolean hot = inMiningIsland();
		synchronized (LOCK) {
			hot |= !commissions.isEmpty() || !abilityReady;
		}
		int interval = hot ? 10 : 20;
		if (parseTick != Integer.MIN_VALUE && t - parseTick < interval && t >= parseTick) {
			return;
		}
		parseTick = t;
		List<String> lines = PestCooldown.tabEntries(client).stream()
			.map(info -> cleanName(plain(TabList.displayName(info))))
			.toList();
		List<Commission> parsed = readCommissions(lines.subList(0, Math.min(80, lines.size())));
		syncAbility(lines);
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
		Matcher complete = COMPLETE.matcher(text);
		if (complete.matches()) {
			markComplete(complete.group(1).trim());
			return;
		}
		String key = text.toLowerCase(Locale.ROOT);
		String name = abilityIn(text);
		if (key.contains("has expired")) {
			synchronized (LOCK) {
				// Only its own line: "Your Kill Combo has expired!" and potions say the same.
				if (name != null && name.equals(activeName)) {
					// Learn how long this ability lasts, for the countdown next time.
					long ticks = ServerTicks.seen() - activeStarted;
					if (ticks >= 40L && ticks <= MAX_ACTIVE_TICKS) {
						StrayConfig.get().pickaxeAbilityTicks.put(activeName, (int) ticks);
					}
					activeName = "";
				}
			}
			return;
		}
		int mentioned = key.contains("cooldown") ? clockSeconds(text) : -1;
		if (mentioned >= 0) {
			applyRemaining(name == null ? ability : name, mentioned);
			return;
		}
		if (name == null) {
			return;
		}
		if (key.contains("is now available")) {
			// Just after a cast it is about the last cooldown, not the one that just started.
			if (!justCast()) {
				markReady(name, true);
			}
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
		for (String name : MINING_AREAS) {
			if (area.contains(name)) {
				return true;
			}
		}
		return false;
	}

	private static void syncAbility(List<String> lines) {
		watchArea();
		AbilityLine live = abilityLine(lines);
		if (live == null) {
			return;
		}
		String name = live.name == null ? ability : live.name;
		if (live.ready) {
			synchronized (LOCK) {
				// the tab widget can still say "Available" for a moment after a cast
				if (cooldownStarted > 0L && System.currentTimeMillis() - cooldownStarted < 2000L) {
					return;
				}
			}
			markReady(name, true);
		} else if (live.seconds >= 0) {
			// the tab list's countdown is the source of truth
			applyRemaining(name, live.seconds);
		} else {
			synchronized (LOCK) {
				ability = name;
			}
		}
	}

	private static void watchArea() {
		String area = SkyblockLocation.area;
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
			ability = name;
			long end = now + seconds * 1000L;
			// tab shows whole seconds: only correct when we're more than a second off
			boolean replace = abilityReady || cooldownUntil <= now || Math.abs(end - cooldownUntil) > 1000L;
			abilityReady = false;
			if (!replace) {
				return;
			}
			cooldownUntil = end;
			cooldownTotal = cooldownStarted > 0L && end > cooldownStarted
				? end - cooldownStarted
				: Math.max(seconds, baseSeconds(ability)) * 1000L;
		}
		snapTick = Integer.MIN_VALUE;
	}

	private static void hideReady() {
		synchronized (LOCK) {
			castAt = System.currentTimeMillis();
			alertName = "";
			alertUntil = 0L;
			StrayTitle.clear(readyTitle);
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
			ability = name;
			abilityReady = true;
			cooldownUntil = 0L;
			cooldownStarted = 0L;
			if (alert && !wasReady && StrayConfig.get().miningAbilityAlert && !justCast() && !running()) {
				alertName = ability;
				alertUntil = System.currentTimeMillis() + ALERT_MS;
				StrayTitle.show("§b§lREADY", "§f" + ability, (int) ALERT_MS);
				readyTitle = StrayTitle.current();
			}
		}
		snapTick = Integer.MIN_VALUE;
	}

	private static String abilityIn(String text) {
		String key = text.toLowerCase(Locale.ROOT).replace("pickobolus", "pickobulus");
		for (String name : ABILITIES) {
			if (key.contains(name.toLowerCase(Locale.ROOT))) {
				return name;
			}
		}
		return null;
	}

	private static int baseSeconds(String name) {
		return name.equals("Pickobulus") ? PICKOBULUS_SECONDS : BASE_SECONDS;
	}

	private static int loreSeconds() {
		LocalPlayer player = Minecraft.getInstance().player;
		if (player == null) {
			return 0;
		}
		int found = 0;
		boolean ability = false;
		for (String line : loreLines(player.getMainHandItem())) {
			String key = line.toLowerCase(Locale.ROOT);
			ability |= abilityIn(line) != null || key.contains("pickaxe ability");
			int seconds = key.contains("cooldown") ? clockSeconds(line) : -1;
			if (seconds >= 10 && seconds <= 180) {
				if (ability) {
					return seconds;
				}
				if (found == 0) {
					found = seconds;
				}
			}
		}
		return found;
	}

	private static List<String> loreLines(ItemStack stack) {
		return ItemText.capture(stack).lore().lines().stream().map(MiningTracker::plain).toList();
	}

	/** How long this ability runs, from the tooltip of the held pickaxe or another one in the hotbar; 0 if none says. */
	private static int tooltipSeconds(String name) {
		LocalPlayer player = Minecraft.getInstance().player;
		if (player == null) {
			return 0;
		}
		int seconds = runsFor(loreLines(player.getMainHandItem()), name);
		for (int slot = 0; slot < 9 && seconds == 0; slot++) {
			seconds = runsFor(loreLines(player.getInventory().getItem(slot)), name);
		}
		return seconds;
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
		Matcher matcher = CLOCK.matcher(text);
		if (!matcher.find()) {
			return -1;
		}
		int clock = number(matcher.group(5));
		int total = (number(matcher.group(1)) + number(matcher.group(4))) * 60
			+ number(matcher.group(2)) + number(matcher.group(3)) + clock;
		return clock < 60 && total <= 180 ? total : -1;
	}

	private static int number(String group) {
		return group == null ? 0 : Integer.parseInt(group);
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
		return MiningAreas.filter(commissions());
	}

	private static boolean needed(Minecraft client) {
		StrayConfig config = StrayConfig.get();
		return config.miningHudOn() || config.pickaxeAbilityOn() || config.titaniumEsp || config.gemstoneEsp
			|| client.gui.screen() instanceof StrayScreen;
	}

	private static List<Commission> readCommissions(List<String> lines) {
		List<Commission> out = new ArrayList<>(4);
		boolean section = false;
		String pending = null;
		for (String line : lines) {
			if (line.isEmpty()) {
				continue;
			}
			if (line.equalsIgnoreCase("commissions") || line.equalsIgnoreCase("commission")) {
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
			Commission read = pending == null ? null : commission(pending, line);
			if (read == null) {
				read = inline(line);
			}
			if (read != null) {
				out.add(read);
			}
			pending = read == null ? line : null;
		}
		return List.copyOf(out);
	}

	private static boolean isNewWidget(String line) {
		return WIDGET.matcher(line).matches();
	}

	private static Commission inline(String line) {
		Matcher matcher = INLINE.matcher(line);
		if (!matcher.matches()) {
			return null;
		}
		String name = cleanName(matcher.group(1));
		return name.isEmpty() ? null : commission(name, matcher.group(2));
	}

	/** The commission when the text is nothing but its progress, else null. */
	private static Commission commission(String name, String progress) {
		String text = progress.trim();
		if (text.equalsIgnoreCase("done") || text.equalsIgnoreCase("complete") || text.equals("✔")) {
			return new Commission(name, "Done", 1f, true);
		}
		Matcher percent = PERCENT.matcher(text);
		if (percent.matches()) {
			float value = Float.parseFloat(percent.group(1));
			float fraction = Math.max(0f, Math.min(1f, value / 100f));
			return new Commission(name, Math.round(value) + "%", fraction, fraction >= 0.999f);
		}
		Matcher ratio = RATIO.matcher(text);
		if (ratio.matches()) {
			int have = Integer.parseInt(ratio.group(1));
			int need = Math.max(1, Integer.parseInt(ratio.group(2)));
			float fraction = Math.max(0f, Math.min(1f, have / (float) need));
			return new Commission(name, have + "/" + need, fraction, have >= need);
		}
		return null;
	}

	private static String cleanName(String plain) {
		return Text.collapse(plain.trim()
			.replaceAll("^[\\s•·▪▸►\\-–—★☆✔✅⏣]+", "")
			.replaceAll("[:\\-–—]+$", ""))
			.trim();
	}

	private static String plain(Component component) {
		return Text.strip(component.getString()).replace('\u00A0', ' ').trim();
	}

	private static String formatTime(float seconds) {
		int total = Math.max(0, Math.round(seconds));
		return total < 60 ? total + "s" : String.format(Locale.ROOT, "%d:%02d", total / 60, total % 60);
	}

	public record Commission(String name, String progress, float fraction, boolean done) {
	}

	// ------------------------------------------------------------------ live progress

	/**
	 * The tab list's commissions with Stray's own progress on top, where the tab list hasn't
	 * changed since. Any change on the tab list wins.
	 */
	private static List<Commission> merge(List<Commission> parsed) {
		Set<String> names = new HashSet<>();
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
		return switch (key) {
			case "titanium miner" -> 15;
			case "mithril miner" -> 350;
			case "goblin slayer" -> 100;
			case "ice walker slayer", "glacite walker slayer" -> 50;
			default -> key.endsWith(" titanium") ? 10 : key.endsWith(" mithril") ? 250 : 0;
		};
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
	public static void onTitaniumBroken(BlockPos pos) {
		advance(commission -> {
			int need = needed(commission.name());
			if (need <= 0 || commission.done() || !MiningAreas.filter(List.of(commission)).allows(pos)) {
				return commission;
			}
			int have = Math.min(need, Math.round(commission.fraction() * need) + 1);
			float fraction = have / (float) need;
			boolean done = have >= need;
			String label = done ? "Done" : commission.progress().contains("/") ? have + "/" + need : Math.round(fraction * 100f) + "%";
			return new Commission(commission.name(), label, fraction, done);
		});
	}

	/** Puts Stray's own progress ahead of the tab list's; {@code next} gives back the commission it leaves alone. */
	private static void advance(UnaryOperator<Commission> next) {
		synchronized (LOCK) {
			List<Commission> out = new ArrayList<>(commissions.size());
			for (Commission commission : commissions) {
				Commission moved = next.apply(commission);
				out.add(moved);
				if (moved != commission) {
					ahead.put(commission.name(), moved);
					snapTick = Integer.MIN_VALUE;
				}
			}
			commissions = List.copyOf(out);
		}
	}

	/**
	 * Progress read from the Commissions menu: replaces what's shown for those commissions until
	 * the tab list next changes (the tab list stays the source the rest of the time).
	 */
	public static void fromMenu(List<Commission> read) {
		synchronized (LOCK) {
			if (commissions.isEmpty()) {
				commissions = List.copyOf(read);
				snapTick = Integer.MIN_VALUE;
				return;
			}
			advance(commission -> {
				Commission match = commission;
				for (Commission r : read) {
					if (r.name().equalsIgnoreCase(commission.name())) {
						match = r;
					}
				}
				if (match.done() == commission.done() && Math.abs(match.fraction() - commission.fraction()) <= 0.001f) {
					return commission;
				}
				int need = needed(commission.name());
				String label = commission.progress().contains("/") && !match.done()
					? Math.round(match.fraction() * need) + "/" + need : match.progress();
				return new Commission(commission.name(), label, match.fraction(), match.done());
			});
		}
	}

	/** "TITANIUM MINER Commission Complete!": that one is done, before the tab list says so. */
	private static void markComplete(String name) {
		advance(commission -> commission.name().equalsIgnoreCase(name) && !commission.done()
			? new Commission(commission.name(), "Done", 1f, true)
			: commission);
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
}
