package dev.stray.client.slayer;

import dev.stray.client.farming.PestCooldown;
import dev.stray.client.util.TabList;
import dev.stray.client.util.Text;
import dev.stray.client.config.StrayConfig;
import dev.stray.client.location.SkyblockLocation;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.Scoreboard;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * What the player is doing with slayer: the quest from the scoreboard (type, tier, progress,
 * state), whether they are in that slayer's area, and their own boss (found by its
 * "Spawned by" tag) with its name tags, health and fight time. Feeds every slayer feature.
 */
public final class SlayerApi {
	public enum State {
		NONE, GRINDING, BOSS_FIGHT, SLAIN, FAILED, COCOONED
	}

	private static final Pattern QUEST_START = Pattern.compile("^\\s*SLAYER QUEST STARTED!");
	private static final Pattern QUEST_COMPLETE = Pattern.compile("^\\s*SLAYER QUEST COMPLETE!");
	private static final Pattern QUEST_FAILED = Pattern.compile("^\\s*SLAYER QUEST FAILED!");
	private static final Pattern COCOONED = Pattern.compile("^\\s+YOU COCOONED YOUR SLAYER BOSS");
	private static final Pattern BANK_AUTO = Pattern.compile("Took (?<coins>[\\d.,]+[kKmM]?) coins from your bank for auto-slayer");
	private static final Pattern PURSE = Pattern.compile("^(?:Purse|Piggy): ([\\d,]+(?:\\.\\d+)?)");
	/** "12.5M/20M❤" in a name tag, the maximum being optional. */
	static final Pattern HEALTH = Pattern.compile("([\\d.,]+[kKmMbB]?)(?:/([\\d.,]+[kKmMbB]?))?\\s*❤");
	private static final Pattern ROMAN = Pattern.compile("\\b(I|II|III|IV|V)$");

	// quest
	private static String category = "";
	private static SlayerType type;
	private static int tier;
	private static String progress = "";
	private static State state = State.NONE;
	private static long questStartMs;
	private static long cocoonMs;
	private static SlayerType areaType;
	private static int tickCount;

	// purse
	private static long purse = -1;

	// own boss
	private static LivingEntity boss;
	private static final List<String> BOSS_TAGS = new ArrayList<>();
	/** When this boss fight started; kept while the boss swaps entities (Inferno demons, Tarantula phases). */
	private static long fightStartMs;
	private static long bossHealth = -1;
	private static long bossMaxHealth = -1;

	private SlayerApi() {
	}

	// ---------------------------------------------------------------- getters

	public static SlayerType type() {
		return type;
	}

	public static int tier() {
		return tier;
	}

	/** "Voidgloom Seraph IV", or "" without a quest. */
	public static String category() {
		return category;
	}

	/** The quest category without its tier ("Voidgloom Seraph"). */
	public static String slayerName() {
		int space = category.lastIndexOf(' ');
		return space < 0 ? category : category.substring(0, space);
	}

	public static String progress() {
		return progress;
	}

	public static State state() {
		return state;
	}

	public static boolean hasQuest() {
		return type != null;
	}

	public static boolean inBossFight() {
		return state == State.BOSS_FIGHT;
	}

	public static SlayerType areaType() {
		return areaType;
	}

	/** In the area of any slayer (quest or not). */
	public static boolean inAnyArea() {
		return areaType != null;
	}

	/**
	 * In the active slayer's area, or somewhere the area is not known (the scoreboard location
	 * names do not cover every spot a boss can be fought).
	 */
	public static boolean plausibleArea() {
		return type != null && (areaType == null || areaType == type);
	}

	/** In the area of the slayer whose quest is active. */
	public static boolean inCorrectArea() {
		return areaType != null && areaType == type;
	}

	public static long questStartMs() {
		return questStartMs;
	}

	public static LivingEntity boss() {
		return boss != null && boss.isAlive() && !boss.isRemoved() ? boss : null;
	}

	/** The boss whose "Spawned by" tag names you; null when there is none or it is only a guess. */
	public static LivingEntity ownBoss() {
		LivingEntity current = boss();
		return current != null && current.getId() == taggedBoss ? current : null;
	}

	/** Every name tag above the own boss this tick (colour codes removed). */
	public static List<String> bossTags() {
		return BOSS_TAGS;
	}

	public static long bossHealth() {
		return bossHealth;
	}

	public static long bossMaxHealth() {
		return bossMaxHealth;
	}

	public static long bossAliveMs() {
		return fightStartMs == 0 ? 0 : System.currentTimeMillis() - fightStartMs;
	}

	public static long fightStartMs() {
		return fightStartMs;
	}

	public static String playerName() {
		Minecraft client = Minecraft.getInstance();
		return client.player == null ? "" : client.player.getGameProfile().name();
	}

	// ---------------------------------------------------------------- tick

	public static void tick(Minecraft client) {
		if (client.player == null || client.level == null || !SkyblockLocation.inSkyblock) {
			if (type != null || state != State.NONE) {
				reset();
			}
			SlayerWolf.reset();
			return;
		}
		tickCount++;
		areaType = SlayerType.forArea(SkyblockLocation.area, SkyblockLocation.poi);
		SlayerTags.tick(client);
		SlayerWolf.tick(client, playerName());
		if (tickCount % 4 == 0) {
			readSidebar(client);
		}
		trackBoss(client);
		if (state == State.COCOONED && System.currentTimeMillis() - cocoonMs > 6000) {
			// Cocoons burst after 5 s; fall back to the scoreboard afterwards.
			setState(detect(progress));
		}
	}

	private static void reset() {
		category = "";
		type = null;
		tier = 0;
		progress = "";
		state = State.NONE;
		boss = null;
		BOSS_TAGS.clear();
		purse = -1;
	}

	private static void readSidebar(Minecraft client) {
		List<String> lines = sidebar(client);
		int at = -1;
		boolean afterQuestHeader = false;
		for (int i = 0; i < lines.size(); i++) {
			String line = lines.get(i);
			if (line.equals("Slayer Quest")) {
				afterQuestHeader = true;
				continue;
			}
			Matcher purseMatch = PURSE.matcher(line);
			if (purseMatch.find()) {
				onPurse(parseLong(purseMatch.group(1)));
			}
			if (at < 0 && afterQuestHeader && SlayerType.byName(line) != null) {
				at = i;
			}
		}
		if (at < 0) {
			// The quest header can be missing on some scoreboard layouts; any quest line works.
			at = questLine(lines);
		}
		if (at < 0) {
			// Not on the scoreboard (hidden by the scoreboard settings): read the tab list's "Slayer:" widget.
			List<String> tab = tabSlayer(client);
			at = questLine(tab);
			if (at >= 0) {
				lines = tab;
			}
		}
		lastLines = lines;
		String newCategory = at < 0 ? "" : lines.get(at);
		String newProgress = at < 0 || at + 1 >= lines.size() ? "" : lines.get(at + 1);
		if (!newCategory.equals(category)) {
			category = newCategory;
			type = SlayerType.byName(newCategory);
			Matcher roman = ROMAN.matcher(newCategory);
			tier = roman.find() ? SlayerData.ROMAN.indexOf(roman.group(1)) + 1 : 0;
			SlayerProfit.onCategoryChange();
		}
		if (!newProgress.equals(progress)) {
			progress = newProgress;
			SlayerAlerts.onProgress(newProgress);
			SlayerKills.onProgress(newProgress);
		}
		State next = detect(newProgress);
		if (state == State.COCOONED && System.currentTimeMillis() - cocoonMs <= 6000 && (next == State.NONE || next == State.SLAIN)) {
			next = State.COCOONED;
		}
		setState(next);
	}

	/** The first line that names a slayer and its tier, -1 when there is none. */
	private static int questLine(List<String> lines) {
		for (int i = 0; i < lines.size(); i++) {
			if (SlayerType.byName(lines.get(i)) != null && ROMAN.matcher(lines.get(i)).find()) {
				return i;
			}
		}
		return -1;
	}

	private static List<String> lastLines = List.of();
	private static String bossReason = "none";
	/** Entity id of the last boss found by its own "Spawned by" tag. */
	private static int taggedBoss = -1;

	/** The tab list lines under the "Slayer:" header (empty when the widget is off). */
	private static List<String> tabSlayer(Minecraft client) {
		List<String> out = new ArrayList<>();
		boolean in = false;
		for (String line : PestCooldown.tabLines(client)) {
			String t = line.replaceAll("[\\p{Cf}\\p{Co}]", "").trim();
			if (t.startsWith("Slayer:")) {
				in = true;
				String rest = t.substring(7).trim();
				if (!rest.isEmpty()) {
					out.add(rest);
				}
				continue;
			}
			if (in) {
				if (t.isEmpty() || t.endsWith(":") && !t.contains("/")) {
					break;
				}
				out.add(t);
			}
		}
		return out;
	}

	/** State dump for /stray slayer. */
	public static List<String> debug(Minecraft client) {
		List<String> out = new ArrayList<>();
		out.add("skyblock=" + SkyblockLocation.inSkyblock + " area='" + SkyblockLocation.area + "' poi='" + SkyblockLocation.poi + "'");
		out.add("quest='" + category + "' type=" + type + " tier=" + tier + " state=" + state);
		out.add("progress='" + progress + "' areaType=" + areaType + " correctArea=" + inCorrectArea());
		LivingEntity b = boss();
		out.add("boss=" + (b == null ? "none" : b.getType().toShortString() + " hp=" + bossHealth + "/" + bossMaxHealth + " tags=" + BOSS_TAGS));
		out.add("lines=" + lastLines);
		out.add("boss found by: " + bossReason + ", me='" + playerName() + "'");
		for (SlayerTags.Tag t : SlayerTags.all()) {
			if (t.has("Spawned by")) {
				out.add("  spawned-by tag " + describe(t));
			}
		}
		out.add(SlayerWorld.debug());
		out.addAll(SlayerProfit.debug());
		List<SlayerTags.Tag> tags = new ArrayList<>(SlayerTags.all());
		out.add("name tags=" + tags.size() + " matched to a mob=" + tags.stream().filter(t -> t.owner() != null).count());
		if (client.player != null) {
			tags.sort(Comparator.comparingDouble(t -> t.entity().distanceToSqr(client.player)));
			for (SlayerTags.Tag t : tags.subList(0, Math.min(6, tags.size()))) {
				out.add("  " + t.entity().getType().toShortString() + " " + describe(t));
			}
			out.add("tab slayer=" + tabSlayer(client));
		}
		return out;
	}

	private static String describe(SlayerTags.Tag tag) {
		return tag.lines() + " -> " + (tag.owner() == null ? "no mob" : tag.owner().getType().toShortString());
	}

	private static State detect(String line) {
		if (line.contains("Combat") || line.contains("Kills")) {
			return State.GRINDING;
		}
		if (line.startsWith("Slay the boss")) {
			return State.BOSS_FIGHT;
		}
		if (line.startsWith("Boss slain")) {
			return State.SLAIN;
		}
		return type == null ? State.NONE : State.GRINDING;
	}

	private static void setState(State next) {
		if (next == state) {
			return;
		}
		State old = state;
		state = next;
		if (next == State.BOSS_FIGHT && fightStartMs == 0) {
			startFight();
		}
		if ((old == State.BOSS_FIGHT || old == State.COCOONED) && next == State.GRINDING) {
			SlayerAlerts.onState(State.SLAIN);
		}
		if (old == State.GRINDING && next == State.SLAIN) {
			SlayerAlerts.onState(State.BOSS_FIGHT);
		}
		SlayerAlerts.onState(next);
		if (next == State.SLAIN) {
			SlayerBosses.onSlain();
		}
		if (next != State.BOSS_FIGHT && next != State.COCOONED) {
			fightStartMs = 0;
		}
	}

	private static void startFight() {
		fightStartMs = System.currentTimeMillis();
		bossMaxHealth = -1;
		SlayerBosses.onFightStart();
	}

	// ---------------------------------------------------------------- purse

	private static void onPurse(long value) {
		if (purse >= 0 && value != purse) {
			SlayerProfit.onPurseChange(value - purse, System.currentTimeMillis() - questStartMs < 4000);
		}
		purse = value;
	}

	// ---------------------------------------------------------------- chat

	/** Called for every chat line (not the action bar); returns false to hide it. */
	public static boolean onChat(Component message) {
		if (message == null) {
			return true;
		}
		String text = Text.strip(message.getString());
		SlayerLevel.onChat(text);
		if (!SkyblockLocation.inSkyblock) {
			return true;
		}
		if (QUEST_START.matcher(text).find()) {
			questStartMs = System.currentTimeMillis();
			SlayerProfit.onQuestStart();
		} else if (QUEST_COMPLETE.matcher(text).find()) {
			SlayerProfit.onQuestComplete();
			SlayerAlerts.onQuestComplete();
		} else if (QUEST_FAILED.matcher(text).find()) {
			state = State.FAILED;
			SlayerAlerts.onState(State.FAILED);
		} else if (COCOONED.matcher(text).find()) {
			state = State.COCOONED;
			cocoonMs = System.currentTimeMillis();
			SlayerAlerts.onState(State.COCOONED);
		}
		Matcher bank = BANK_AUTO.matcher(text);
		if (bank.find()) {
			SlayerProfit.addSpawnCost(parseShort(bank.group("coins")));
		}
		boolean show = SlayerRng.onChat(text);
		SlayerKills.onChat(text);
		return SlayerBosses.onChat(text) && show;
	}

	// ---------------------------------------------------------------- own boss

	private static void trackBoss(Minecraft client) {
		BOSS_TAGS.clear();
		// A Packmaster Soul leaves its tags over the wolf it is in, so it is tracked on its own.
		LivingEntity found = SlayerWolf.boss();
		if (found != null) {
			bossReason = "Packmaster Soul";
		} else {
			found = spawnedByMe(client);
		}
		if (found == null && type != null && (state == State.BOSS_FIGHT || state == State.COCOONED)) {
			// No "Spawned by" tag in sight: take the closest "[SLAYER BOSS]" of the quest's boss.
			double best = 30 * 30;
			for (SlayerTags.Tag tag : SlayerTags.all()) {
				LivingEntity mob = tag.owner();
				if (mob == null || !named(tag)) {
					continue;
				}
				List<String> lines = SlayerTags.of(mob);
				double d = mob.distanceToSqr(client.player);
				if (d < best && (SlayerTags.has(lines, "SLAYER BOSS") || SlayerTags.has(lines, category))) {
					best = d;
					found = mob;
					bossReason = "closest [SLAYER BOSS]";
				}
			}
		}
		if (found == null) {
			LivingEntity old = boss();
			if (old != null && old.distanceTo(client.player) < 48 && !SlayerTags.of(old).isEmpty()) {
				found = old;
			}
		}
		if (found == null) {
			bossReason = "none (state " + state + ")";
			if (boss != null) {
				boss = null;
				bossHealth = -1;
			}
			return;
		}
		if (boss != found) {
			boss = found;
			if (fightStartMs == 0) {
				startFight();
			}
			SlayerBosses.onBossSpawn();
		}
		// Every tag of the boss (name + health, phase, hits, shield, timer...), plus loose tags right
		// above it that were not matched to any mob.
		BOSS_TAGS.addAll(SlayerTags.of(found));
		if (found == SlayerWolf.boss()) {
			BOSS_TAGS.addAll(SlayerWolf.nameLines());
		}
		SlayerTags.addLoose(found, BOSS_TAGS);
		for (String line : BOSS_TAGS) {
			if (!line.contains("❤") || type != null && SlayerType.byName(line) == null) {
				continue;
			}
			Matcher m = HEALTH.matcher(line);
			if (m.find()) {
				bossHealth = parseShort(m.group(1));
				bossMaxHealth = Math.max(bossMaxHealth, m.group(2) != null ? parseShort(m.group(2)) : bossHealth);
				break;
			}
		}
	}

	/** The own boss: the mob whose tags say "Spawned by: <me>". */
	private static LivingEntity spawnedByMe(Minecraft client) {
		String me = playerName();
		for (SlayerTags.Tag tag : SlayerTags.all()) {
			if (SlayerWolf.minion(tag.owner())) {
				continue;
			}
			for (String line : tag.lines()) {
				if (me.equalsIgnoreCase(SlayerTags.spawnedBy(line))) {
					LivingEntity found = tag.owner() != null ? tag.owner() : bossNear(client, tag.entity());
					bossReason = found == null ? "spawned-by tag without a mob" : "spawned-by tag";
					taggedBoss = found == null ? -1 : found.getId();
					if (found != null) {
						return found;
					}
					break;
				}
			}
		}
		return null;
	}

	/** Whether a tag has a name of the quest's boss on it. */
	private static boolean named(SlayerTags.Tag tag) {
		for (String line : tag.lines()) {
			if (type.named(line)) {
				return true;
			}
		}
		return false;
	}

	/** A boss next to a "Spawned by" tag that was not matched to a mob. */
	private static LivingEntity bossNear(Minecraft client, Entity tag) {
		LivingEntity best = null;
		double bestDist = Double.MAX_VALUE;
		AABB box = tag.getBoundingBox().inflate(1.5, 4.0, 1.5);
		for (Entity entity : client.level.getEntities(tag, box, e -> e instanceof LivingEntity && !SlayerTags.isTag(e) && e != client.player)) {
			if (type != null && !type.matches(entity)) {
				continue;
			}
			double d = entity.distanceToSqr(tag.getX(), tag.getY(), tag.getZ());
			if (d < bestDist) {
				bestDist = d;
				best = (LivingEntity) entity;
			}
		}
		return best;
	}

	// ---------------------------------------------------------------- helpers

	/** "1,234", "45.5M", "1.9k" -> number. */
	public static long parseShort(String raw) {
		if (raw == null || raw.isEmpty()) {
			return 0L;
		}
		String s = raw.trim().replace(",", "").toLowerCase(Locale.ROOT);
		double mult = switch (s.charAt(s.length() - 1)) {
			case 'k' -> 1e3;
			case 'm' -> 1e6;
			case 'b' -> 1e9;
			default -> 1;
		};
		if (mult != 1) {
			s = s.substring(0, s.length() - 1);
		}
		try {
			return Math.round(Double.parseDouble(s) * mult);
		} catch (NumberFormatException e) {
			return 0L;
		}
	}

	private static long parseLong(String raw) {
		try {
			return (long) Double.parseDouble(raw.replace(",", ""));
		} catch (NumberFormatException e) {
			return -1L;
		}
	}

	/** Sidebar lines, top to bottom, without colour codes. */
	public static List<String> sidebar(Minecraft client) {
		if (client.level == null || client.player == null) {
			return List.of();
		}
		Scoreboard scoreboard = client.level.getScoreboard();
		Objective objective = TabList.sidebarObjective(scoreboard, client.player.getScoreboardName());
		if (objective == null) {
			return List.of();
		}
		List<String> lines = new ArrayList<>();
		for (Component line : TabList.sidebarLines(scoreboard, objective)) {
			String text = SlayerTags.clean(line.getString());
			if (!text.isEmpty()) {
				lines.add(text);
			}
		}
		return lines;
	}

	/** True when the slayer features may run (on SkyBlock, module settings decide the rest). */
	public static boolean active() {
		return SkyblockLocation.inSkyblock && StrayConfig.get() != null;
	}
}
