package dev.stray.client.dungeon.map;

import dev.stray.client.config.StrayConfig;
import dev.stray.client.location.SkyblockLocation;
import dev.stray.client.slayer.SlayerApi;
import dev.stray.client.slayer.SlayerMayor;
import dev.stray.client.util.Text;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.monster.zombie.Zombie;

import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The run's score and what it is made of, for the info under the dungeon map. NoammAddons'
 * ScoreTracker (ported with noamm's permission): read from the tab list, the sidebar and chat.
 */
public final class DungeonScore {
	/** What "secrets left for 300" takes as done already: bits of {@code dungeonMapAssume}. */
	public static final String[] ASSUME = {"Full clear", "Crypts", "Mimic", "Prince", "Bats"};
	private static final Pattern FOUND = Pattern.compile("^ ?Secrets Found: (\\d+)$");
	private static final Pattern FOUND_PART = Pattern.compile("^ ?Secrets Found: ([\\d.]+)%$");
	private static final Pattern CRYPTS = Pattern.compile("^ ?Crypts: (\\d+)");
	private static final Pattern ROOMS = Pattern.compile("^ ?Completed Rooms: (\\d+)");
	private static final Pattern PUZZLE_COUNT = Pattern.compile("^Puzzles: \\((\\d)\\)");
	private static final Pattern PUZZLE = Pattern.compile("^ ?(.+): \\[([✦✔✖])");
	private static final Pattern CLEARED = Pattern.compile("Cleared: (\\d+)% \\(\\d+\\)");
	private static final Pattern ELAPSED = Pattern.compile("Time Elapsed:\\s*(?:(\\d+)h\\s*)?(?:(\\d+)m\\s*)?(?:(\\d+)s)?");
	private static final Pattern PARTY = Pattern.compile("^party > (?:\\[[^]]+] )?(\\w+): (.+)$");
	private static final Pattern MIMIC_CHARM = Pattern.compile("charm you charmed a mimic and captured (?:\\d+ shards from it|its shard)\\.");
	private static final List<String> MIMIC = List.of("mimic dead", "mimic killed", "$skytils-dungeon-score-mimic$", "child destroyed!",
		"mimic obliterated!", "mimic exorcised!", "mimic destroyed!", "mimic annhilated!", "breefing killed", "breefing dead");
	private static final List<String> PRINCE = List.of("prince dead", "$skytils-dungeon-score-prince$", "prince killed", "prince slain");
	private static final List<String> BAT = List.of("bat dead", "$skytils-dungeon-score-bat$", "bat killed", "bat slain");
	private static final int MAX_BATS = 1;
	/** Share of the secrets a full 40 points needs: entrance, F1 to F7. Master mode needs all. */
	private static final double[] NEEDED = {0.3, 0.3, 0.4, 0.5, 0.6, 0.7, 0.85, 1.0};
	private static final int[] TIME = {600, 600, 600, 600, 720, 600, 720, 840};
	private static final int[] MASTER_TIME = {480, 480, 480, 480, 480, 480, 600, 840};

	private static int ticks;
	private static boolean watcherDone;
	private static boolean bloodDone;
	private static boolean blazeDone;
	private static double secretPart;
	private static int cleared;
	private static int completedRooms;
	private static int seconds;
	private static int puzzles;
	private static int puzzlesDone;
	private static int puzzlesFailed;
	private static int secretsScore;
	private static int clearScore;
	private static int fullClearScore;

	public static boolean mimic;
	public static boolean prince;
	public static int bats;
	public static int deaths;
	public static int found;
	public static int crypts;
	public static int score;

	private DungeonScore() {
	}

	/** What the info shows, as one value so the HUD editor can show a sample. */
	public record Info(int found, int left, int total, int crypts, int bats, int score, int deaths, boolean mimic, boolean prince) {
		static final Info SAMPLE = new Info(31, 12, 58, 4, 1, 283, 1, true, false);
	}

	public static Info info() {
		return new Info(found, secretsLeft(), DungeonMap.cheater() ? Scanner.secretCount : totalSecrets(), crypts, bats, score, deaths, mimic, prince);
	}

	public static boolean started() {
		return seconds > 0;
	}

	static void reset() {
		watcherDone = bloodDone = blazeDone = mimic = prince = false;
		secretPart = 0;
		cleared = completedRooms = seconds = puzzles = puzzlesDone = puzzlesFailed = 0;
		secretsScore = clearScore = fullClearScore = 0;
		bats = deaths = found = crypts = score = 0;
	}

	static void tick(Minecraft client) {
		if (ticks++ % 5 != 0 || client.getConnection() == null) {
			return;
		}
		int done = 0;
		int failed = 0;
		for (PlayerInfo info : client.getConnection().getListedOnlinePlayers()) {
			Component name = info.getTabListDisplayName();
			if (name == null) {
				continue;
			}
			String line = Text.strip(name.getString());
			// Most lines are players; only "name: value" ones matter here.
			if (line.indexOf(": ") < 0) {
				continue;
			}
			found = number(FOUND, line, found);
			crypts = number(CRYPTS, line, crypts);
			completedRooms = number(ROOMS, line, completedRooms);
			puzzles = number(PUZZLE_COUNT, line.trim(), puzzles);
			Matcher part = FOUND_PART.matcher(line);
			if (part.find()) {
				secretPart = Double.parseDouble(part.group(1));
			}
			Matcher puzzle = PUZZLE.matcher(line);
			if (puzzle.find()) {
				if (puzzle.group(2).equals("✔") || blazeDone && puzzle.group(1).equals("Higher Or Lower")) {
					done++;
				} else if (puzzle.group(2).equals("✖")) {
					failed++;
				}
			}
		}
		puzzlesDone = done;
		puzzlesFailed = failed;
		for (String line : SlayerApi.sidebar(client)) {
			Matcher clear = CLEARED.matcher(line);
			if (clear.find()) {
				int now = Integer.parseInt(clear.group(1));
				if (now != cleared && watcherDone) {
					bloodDone = true;
				}
				cleared = now;
			}
			Matcher time = ELAPSED.matcher(line);
			if (time.find()) {
				seconds = part(time, 1) * 3600 + part(time, 2) * 60 + part(time, 3);
			}
		}
		if (started()) {
			calculate();
		}
	}

	private static int number(Pattern pattern, String line, int old) {
		Matcher m = pattern.matcher(line);
		return m.find() ? Integer.parseInt(m.group(1)) : old;
	}

	private static int part(Matcher m, int group) {
		return m.group(group) == null ? 0 : Integer.parseInt(m.group(group));
	}

	/** How many secrets the dungeon has, worked out from the found ones and their share. */
	private static int totalSecrets() {
		return secretPart <= 0 ? 0 : (int) Math.round(found / (secretPart / 100.0));
	}

	private static double needed() {
		return SkyblockLocation.dungeonMaster ? 1.0 : NEEDED[floor()];
	}

	private static int floor() {
		return Math.max(0, Math.min(7, SkyblockLocation.dungeonFloor));
	}

	private static void calculate() {
		int bonus = Math.min(5, crypts) + (mimic && floor() > 5 ? 2 : 0) + (prince ? 1 : 0) + bats + (SlayerMayor.paulScore() ? 10 : 0);
		int limit = (SkyblockLocation.dungeonMaster ? MASTER_TIME : TIME)[floor()];
		int speed = seconds <= limit ? 100 : Math.max(0, (int) (100 - slow((seconds - limit) * 100f / limit)));
		int rooms = completedRooms + (bloodDone ? 0 : 1) + (SkyblockLocation.inBoss ? 0 : 1);
		double total = cleared <= 0 ? 0 : Math.floor(completedRooms / (cleared / 100.0) + 0.4);
		double part = total <= 0 ? 0 : Math.min(1, rooms / total);
		int deathLoss = Math.max(0, deaths * 2 - 1);
		int open = Math.max(0, Math.max(puzzles, puzzlesDone + puzzlesFailed) - puzzlesDone);
		secretsScore = (int) Math.floor(Math.max(0, Math.min(40, secretPart / needed() / 100.0 * 40.0)));
		clearScore = (int) (part * 60) + clampSkill(20 + (int) (part * 80) - open * 10 - deathLoss);
		fullClearScore = 60 + clampSkill(100 - puzzlesFailed * 10 - deathLoss);
		score = secretsScore + clearScore + bonus + speed;
	}

	private static int clampSkill(int value) {
		return Math.max(20, Math.min(100, value));
	}

	/** Points lost for being {@code over} percent past the time limit. */
	private static float slow(float over) {
		float[][] steps = {{20f, 2f}, {20f, 3.5f}, {10f, 4f}, {10f, 5f}, {Float.MAX_VALUE, 6f}};
		float lost = 0f;
		for (float[] step : steps) {
			if (over <= 0f) {
				break;
			}
			lost += Math.min(over, step[0]) / step[1];
			over -= step[0];
		}
		return lost;
	}

	/** Secrets still to find for 300 score, with the chosen parts of the score taken as done. */
	private static int secretsLeft() {
		if (score >= 300) {
			return 0;
		}
		int assume = StrayConfig.get().dungeonMapAssume;
		int other = score - secretsScore;
		other += (assume & 1) != 0 ? fullClearScore - clearScore : 0;
		other += (assume & 2) != 0 ? 5 - Math.min(5, crypts) : 0;
		other += (assume & 4) != 0 && !mimic && floor() > 5 ? 2 : 0;
		other += (assume & 8) != 0 && !prince ? 1 : 0;
		other += (assume & 16) != 0 ? Math.max(0, MAX_BATS - bats) : 0;
		int total = totalSecrets();
		if (other + 40 < 300) {
			return total;
		}
		int full = (int) Math.ceil(total * needed());
		return Math.max(0, (int) Math.ceil(Math.min(40, 300 - other) / 40.0 * full) - found);
	}

	public static void onChat(String plain) {
		if (!SkyblockLocation.inDungeon) {
			return;
		}
		if (plain.startsWith(" ☠ ") && !plain.contains("reconnected")) {
			deaths++;
			return;
		}
		if (plain.equals("[BOSS] The Watcher: You have proven yourself. You may pass.")) {
			watcherDone = true;
			return;
		}
		String text = plain.toLowerCase(java.util.Locale.ROOT);
		if (text.contains("blaze done")) {
			blazeDone = true;
		}
		Matcher party = PARTY.matcher(text);
		String said = party.matches() ? party.group(2) : "";
		if (text.equals("a prince falls. +1 bonus score") || says(said, PRINCE)) {
			prince = true;
		}
		if (floor() > 5 && !SkyblockLocation.inBoss && (MIMIC_CHARM.matcher(text).matches() || says(said, MIMIC))) {
			mimic = true;
		}
		if (text.equals("a bat has been slain. +1 bonus score") || says(said, BAT)) {
			bats = MAX_BATS;
		}
	}

	private static boolean says(String said, List<String> any) {
		return !said.isEmpty() && any.stream().anyMatch(said::contains);
	}

	/** The mimic is the only baby zombie that dies in a floor 6 or 7 clear. */
	public static void onDeath(Entity entity) {
		if (SkyblockLocation.inDungeon && !SkyblockLocation.inBoss && floor() > 5 && entity instanceof Zombie zombie && zombie.isBaby()) {
			mimic = true;
		}
	}
}
