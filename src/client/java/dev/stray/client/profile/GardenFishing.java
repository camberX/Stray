package dev.stray.client.profile;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.stray.Stray;
import dev.stray.client.util.Json;
import net.minecraft.client.Minecraft;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Garden, Jacob's contest and trophy / lotus fishing data for the profile viewer's Garden and
 * Fishing tabs. Portions of this code are from the SkyBlockPv mod (meowdding/skyblock-pv, MIT
 * with attribution; licence in {@code licenses/skyblockpv/}): which fields
 * are read and what is shown follow its FarmingScreen and FishingScreen.
 *
 * <p>Profile data is parsed with the profile ({@link #parse}); the garden itself (visitors, crop
 * upgrades, composter, plots) is fetched from the same backend once its tab is opened.
 */
public final class GardenFishing {
	/** Cumulative garden XP per level (levels 1 to 15). */
	public static final long[] GARDEN_XP = cumulative(70, 70, 140, 240, 600, 1500, 2000, 2500, 3000, 10000, 10000, 10000, 10000, 10000);

	/** Trophy fish, in SkyBlockPv's order: API id, name, legacy colour, where it's caught. */
	public static final String[][] TROPHY_FISH = {
		{"SULPHUR_SKITTER", "Sulphur Skitter", "§f", "Caught near Sulphur blocks."},
		{"OBFUSCATED_FISH_1", "Obfuscated 1", "§f", "Caught with Corrupted Bait."},
		{"STEAMING_HOT_FLOUNDER", "Steaming-Hot Flounder", "§f", "Found in Volcano Geysers."},
		{"GUSHER", "Gusher", "§f", "Caught after a volcano eruption."},
		{"BLOBFISH", "Blobfish", "§f", "Caught everywhere."},
		{"OBFUSCATED_FISH_2", "Obfuscated 2", "§a", "Caught with Obfuscated 1 Bait."},
		{"SLUGFISH", "Slugfish", "§a", "Bobber must be active for 20 seconds."},
		{"FLYFISH", "Flyfish", "§a", "Caught from 8 blocks above, in the Blazing Volcano."},
		{"OBFUSCATED_FISH_3", "Obfuscated 3", "§9", "Caught with Obfuscated 2 Bait."},
		{"LAVA_HORSE", "Lavahorse", "§9", "Caught everywhere."},
		{"MANA_RAY", "Mana Ray", "§9", "Lured by having at least 1,200 mana."},
		{"VOLCANIC_STONEFISH", "Volcanic Stonefish", "§9", "Found in the Blazing Volcano."},
		{"VANILLE", "Vanille", "§9", "Only with a Starter Lava Rod with no enchantments."},
		{"SKELETON_FISH", "Skeleton Fish", "§5", "Found in the Burning Desert."},
		{"MOLDFIN", "Moldfin", "§5", "Found in the Mystic Marsh."},
		{"SOUL_FISH", "Soul Fish", "§5", "Found in the Stronghold."},
		{"KARATE_FISH", "Karate Fish", "§5", "Found in the Dojo."},
		{"GOLDEN_FISH", "Golden Fish", "§6", "Found swimming around in the lava."},
	};

	/** Trophy frogs (lotus fishing on Galatea): API id, name, colour, where it's caught. */
	public static final String[][] TROPHY_FROGS = {
		{"COMMON_FROG", "Common Frog", "§f", "Caught everywhere."},
		{"LEAP_FROG", "Leap Frog", "§a", "Caught while midair."},
		{"WETLANDS_FROG", "Wetlands Frog", "§a", "Caught during rain."},
		{"REALITY_HOPPER", "Reality Hopper", "§a", "Caught in Wormholes on the Lotus Atoll."},
		{"EXPLODING_FROG", "Exploding Frog", "§a", "Combine Lily Pads until they explode."},
		{"BLESSED_FROG", "Blessed Frog", "§9", "Caught with an active Frogcoin blessing."},
		{"SEA_FROG", "Sea Frog", "§9", "Caught while underwater."},
		{"BULLFROG", "Bullfrog", "§9", "Caught while wearing a Red Sweater."},
		{"TREE_FROG", "Tree Frog", "§5", "Caught while standing on leaves."},
		{"CAVE_FROG", "Cave Frog", "§5", "Found in the Lotus Eater's Cave."},
		{"HIGHLANDS_FROG", "Highlands Frog", "§5", "Found in the Lotus Highlands."},
		{"PUDDLE_JUMPER", "Puddle Jumper", "§6", "Caught when flying around the Lotus Atoll."},
	};

	public static final String[] TIERS = {"BRONZE", "SILVER", "GOLD", "DIAMOND"};
	public static final String[] TIER_COLORS = {"§8", "§7", "§6", "§b"};
	public static final String[] TROPHY_RANKS = {"None", "§8Bronze Hunter", "§7Silver Hunter", "§6Gold Hunter", "§bDiamond Hunter"};
	/** Dolphin pet brackets by sea creatures killed. */
	public static final int[] DOLPHIN_KILLS = {250, 1000, 2500, 5000, 10000};
	public static final String[] DOLPHIN_NAMES = {"§fCommon", "§aUncommon", "§9Rare", "§5Epic", "§6Legendary"};

	/** Jacob's contest crops: API id, name, Minecraft item for the icon. */
	public static final String[][] CROPS = {
		{"WHEAT", "Wheat", "wheat"},
		{"CARROT_ITEM", "Carrot", "carrot"},
		{"POTATO_ITEM", "Potato", "potato"},
		{"PUMPKIN", "Pumpkin", "carved_pumpkin"},
		{"MELON", "Melon", "melon_slice"},
		{"MUSHROOM_COLLECTION", "Mushroom", "red_mushroom"},
		{"INK_SACK:3", "Cocoa Beans", "cocoa_beans"},
		{"CACTUS", "Cactus", "cactus"},
		{"SUGAR_CANE", "Sugar Cane", "sugar_cane"},
		{"NETHER_STALK", "Nether Wart", "nether_wart"},
		{"DOUBLE_PLANT", "Sunflower", "sunflower"},
		{"MOONFLOWER", "Moonflower", "blue_orchid"},
		{"WILD_ROSE", "Wild Rose", "rose_bush"},
	};

	public static final String[] CHIPS = {"cropshot", "evergreen", "hypercharge", "mechamind", "overdrive", "quickdraw", "rarefinder", "sowledge",
		"synthesis", "vermin_vaporizer"};
	public static final String[] COMPOSTER = {"speed", "multi_drop", "fuel_cap", "organic_matter_cap", "cost_reduction"};

	public record Fishing(
		String lastCatch,
		int trophyRank,
		Map<String, Integer> perks,
		int seaCreatures,
		int sharks,
		int total,
		int normal,
		int treasure,
		int trophyTotal,
		Map<String, Integer> trophy,
		int frogTotal,
		Set<String> frogTasks
	) {
		public int caught(String fish, int tier) {
			return trophy.getOrDefault(fish.toLowerCase(Locale.ROOT) + (tier < 0 ? "" : "_" + TIERS[tier].toLowerCase(Locale.ROOT)), 0);
		}

		public boolean frog(String frog, int tier) {
			return frogTasks.contains("TROPHY_" + frog + "_" + TIERS[tier]);
		}
	}

	public record CropContests(int count, int bestPosition, int personalBest, Set<String> brackets, Map<String, Integer> medals) {
	}

	public record Jacob(int bronze, int silver, int gold, int contests, int levelCap, int doubleDrops, boolean personalBests,
		Map<String, CropContests> crops) {
	}

	public record Info(Fishing fishing, Jacob jacob, int copper, int larva, Map<String, Integer> chips) {
	}

	public record Garden(
		boolean ok,
		long xp,
		int uniqueServed,
		int visits,
		int accepted,
		Map<String, Integer> cropUpgrades,
		Map<String, Integer> composter,
		int plots,
		List<String> queue
	) {
		static final Garden FAILED = new Garden(false, 0, 0, 0, 0, Map.of(), Map.of(), 0, List.of());
	}

	private static final Map<String, Info> INFO = new ConcurrentHashMap<>();
	private static final Map<String, Garden> GARDENS = new ConcurrentHashMap<>();
	private static final Set<String> LOADING = ConcurrentHashMap.newKeySet();

	private GardenFishing() {
	}

	public static Info info(String profileId) {
		return profileId == null ? null : INFO.get(profileId);
	}

	/** The garden of this profile, or null while it loads (the first call starts loading it). */
	public static Garden garden(String profileId) {
		if (profileId == null || profileId.isBlank()) {
			return Garden.FAILED;
		}
		Garden garden = GARDENS.get(profileId);
		if (garden != null) {
			return garden;
		}
		if (LOADING.add(profileId)) {
			CompletableFuture.runAsync(() -> {
				try {
					JsonObject json = SkyblockPvApi.garden(Minecraft.getInstance(), profileId);
					GARDENS.put(profileId, json == null ? Garden.FAILED : parseGarden(Json.object(json, "garden")));
				} catch (Exception exception) {
					Stray.LOGGER.warn("Profile viewer garden lookup failed", exception);
					GARDENS.put(profileId, Garden.FAILED);
				} finally {
					LOADING.remove(profileId);
				}
			});
		}
		return null;
	}

	/** Reload gardens next time (a fresh profile lookup). */
	public static void clear() {
		GARDENS.clear();
	}

	// ------------------------------------------------------------------ parsing

	static void parse(String profileId, JsonObject member) {
		if (profileId == null || profileId.isBlank() || member == null) {
			return;
		}
		JsonObject playerData = Json.object(member, "player_data");
		JsonObject stats = Json.object(member, "player_stats");
		JsonObject leveling = Json.object(member, "leveling");
		JsonObject garden = Json.object(member, "garden_player_data");
		Map<String, Integer> chips = new LinkedHashMap<>();
		JsonObject chipJson = Json.object(playerData, "garden_chips");
		for (String chip : CHIPS) {
			chips.put(chip, (int) Json.num(chipJson, chip));
		}
		INFO.put(profileId, new Info(parseFishing(member, playerData, stats, leveling), parseJacob(Json.object(member, "jacobs_contest")),
			(int) Json.num(garden, "copper"), (int) Json.num(garden, "larva_consumed"), chips));
	}

	private static Fishing parseFishing(JsonObject member, JsonObject playerData, JsonObject stats, JsonObject leveling) {
		JsonObject trophy = Json.object(member, "trophy_fish");
		Map<String, Integer> caught = new LinkedHashMap<>();
		int rank = 0;
		String last = "";
		int total = 0;
		if (trophy != null) {
			for (Map.Entry<String, JsonElement> entry : trophy.entrySet()) {
				if (entry.getValue().isJsonPrimitive() && entry.getValue().getAsJsonPrimitive().isNumber()) {
					caught.put(entry.getKey(), entry.getValue().getAsInt());
				}
			}
			last = Json.string(trophy, "last_caught");
			total = (int) Json.num(trophy, "total_caught");
			JsonArray rewards = Json.array(trophy, "rewards");
			if (rewards != null) {
				for (JsonElement reward : rewards) {
					int value = reward.isJsonPrimitive() ? reward.getAsInt() : 0;
					if (value >= 1 && value <= 4) {
						rank = Math.max(rank, value);
					}
				}
			}
		}
		Map<String, Integer> perks = new LinkedHashMap<>();
		JsonObject perkJson = Json.object(playerData, "perks");
		for (String perk : new String[] {"drake_piper", "midas_lure", "radiant_fisher"}) {
			perks.put(perk, (int) Json.num(perkJson, perk));
		}
		JsonObject fished = Json.object(stats, "items_fished");
		int seaCreatures = (int) Json.num(Json.object(Json.object(stats, "pets"), "milestone"), "sea_creatures_killed");
		Set<String> tasks = new HashSet<>();
		JsonArray completed = Json.array(leveling, "completed_tasks");
		if (completed != null) {
			for (JsonElement task : completed) {
				if (task.isJsonPrimitive() && task.getAsString().startsWith("TROPHY_")) {
					tasks.add(task.getAsString());
				}
			}
		}
		return new Fishing(last, rank, perks, seaCreatures, (int) Json.num(leveling, "fishing_festival_sharks_killed"),
			(int) Json.num(fished, "total"), (int) Json.num(fished, "normal"),
			(int) (Json.num(fished, "treasure") + Json.num(fished, "large_treasure")), total, caught,
			(int) Json.num(fished, "trophy_frog"), tasks);
	}

	private static Jacob parseJacob(JsonObject jacob) {
		JsonObject medals = Json.object(jacob, "medals_inv");
		JsonObject perks = Json.object(jacob, "perks");
		Map<String, CropContests> crops = new LinkedHashMap<>();
		Map<String, int[]> counts = new LinkedHashMap<>();
		Map<String, Map<String, Integer>> claimed = new LinkedHashMap<>();
		int contests = 0;
		JsonObject all = Json.object(jacob, "contests");
		if (all != null) {
			for (Map.Entry<String, JsonElement> entry : all.entrySet()) {
				String key = entry.getKey();
				int at = key.indexOf(':', key.indexOf(':') + 1);
				String crop = at < 0 ? key : key.substring(at + 1);
				contests++;
				int[] c = counts.computeIfAbsent(crop, k -> new int[] {0, Integer.MAX_VALUE});
				c[0]++;
				if (entry.getValue().isJsonObject()) {
					JsonObject contest = entry.getValue().getAsJsonObject();
					if (contest.has("claimed_position")) {
						c[1] = Math.min(c[1], (int) Json.num(contest, "claimed_position") + 1);
					}
					String medal = Json.string(contest, "claimed_medal");
					if (!medal.isBlank()) {
						claimed.computeIfAbsent(crop, k -> new LinkedHashMap<>()).merge(medal.toLowerCase(Locale.ROOT), 1, Integer::sum);
					}
				}
			}
		}
		Map<String, Set<String>> brackets = new LinkedHashMap<>();
		JsonObject unique = Json.object(jacob, "unique_brackets");
		if (unique != null) {
			for (Map.Entry<String, JsonElement> entry : unique.entrySet()) {
				if (entry.getValue().isJsonArray()) {
					for (JsonElement crop : entry.getValue().getAsJsonArray()) {
						brackets.computeIfAbsent(crop.getAsString(), k -> new HashSet<>()).add(entry.getKey().toLowerCase(Locale.ROOT));
					}
				}
			}
		}
		JsonObject bests = Json.object(jacob, "personal_bests");
		for (String[] crop : CROPS) {
			int[] c = counts.getOrDefault(crop[0], new int[] {0, Integer.MAX_VALUE});
			crops.put(crop[0], new CropContests(c[0], c[1] == Integer.MAX_VALUE ? -1 : c[1], (int) Json.num(bests, crop[0]),
				brackets.getOrDefault(crop[0], Set.of()), claimed.getOrDefault(crop[0], Map.of())));
		}
		return new Jacob((int) Json.num(medals, "bronze"), (int) Json.num(medals, "silver"), (int) Json.num(medals, "gold"), contests,
			(int) Json.num(perks, "farming_level_cap"), (int) Json.num(perks, "double_drops"), Json.bool(perks, "personal_bests"), crops);
	}

	private static Garden parseGarden(JsonObject garden) {
		if (garden == null) {
			return Garden.FAILED;
		}
		JsonObject commissions = Json.object(garden, "commission_data");
		int visits = sum(Json.object(commissions, "visits"));
		int accepted = sum(Json.object(commissions, "completed"));
		Map<String, Integer> upgrades = new LinkedHashMap<>();
		JsonObject cropUpgrades = Json.object(garden, "crop_upgrade_levels");
		for (String[] crop : CROPS) {
			upgrades.put(crop[0], (int) Json.num(cropUpgrades, crop[0]));
		}
		Map<String, Integer> composter = new LinkedHashMap<>();
		JsonObject composterUpgrades = Json.object(Json.object(garden, "composter_data"), "upgrades");
		for (String upgrade : COMPOSTER) {
			composter.put(upgrade, (int) Json.num(composterUpgrades, upgrade));
		}
		JsonArray plots = Json.array(garden, "unlocked_plots_ids");
		List<String> queue = new ArrayList<>();
		JsonObject active = Json.object(garden, "active_commissions");
		if (active != null) {
			queue.addAll(active.keySet());
		}
		return new Garden(true, (long) Json.num(garden, "garden_experience"), (int) Json.num(commissions, "unique_npcs_served"), visits, accepted,
			upgrades, composter, plots == null ? 0 : plots.size(), List.copyOf(queue));
	}

	private static int sum(JsonObject counts) {
		int total = 0;
		if (counts != null) {
			for (Map.Entry<String, JsonElement> entry : counts.entrySet()) {
				if (entry.getValue().isJsonPrimitive()) {
					total += entry.getValue().getAsInt();
				}
			}
		}
		return total;
	}

	public static int gardenLevel(long xp) {
		int level = 1;
		for (int i = 0; i < GARDEN_XP.length; i++) {
			if (xp >= GARDEN_XP[i]) {
				level = i + 2;
			}
		}
		return Math.min(level, GARDEN_XP.length + 1);
	}

	/** "INK_SACK:3" to "Cocoa Beans", unknown ids prettified. */
	public static String pretty(String id) {
		String text = id.toLowerCase(Locale.ROOT).replace('_', ' ');
		StringBuilder out = new StringBuilder();
		for (String word : text.split(" ")) {
			if (!word.isEmpty()) {
				out.append(out.isEmpty() ? "" : " ").append(Character.toUpperCase(word.charAt(0))).append(word.substring(1));
			}
		}
		return out.toString();
	}

	private static long[] cumulative(long... steps) {
		long[] out = new long[steps.length];
		long total = 0;
		for (int i = 0; i < steps.length; i++) {
			total += steps[i];
			out[i] = total;
		}
		return out;
	}
}
