package dev.stray.client.dungeon;

import dev.stray.Stray;
import dev.stray.client.util.Chat;
import dev.stray.client.util.Json;
import dev.stray.client.util.Text;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import dev.stray.client.config.StrayConfig;
import dev.stray.client.profile.ProfileViewer;
import dev.stray.client.visual.NickHider;
import dev.stray.client.visual.OtherNames;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.util.Util;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Stats of someone who joins from the dungeon party finder: a banner in chat
 * ({@link PartyStatsChat}) and a card on screen ({@link PartyStatsCard}), with the stats and pets
 * picked in {@code ui/PartyStatsScreen}. {@code /stray pf <name>} shows them without a join.
 */
public final class PartyFinderStats {
	private static final Pattern JOIN = Pattern.compile(
		"^Party Finder > (\\w{1,16}) joined the dungeon group! \\((\\w+) Level (\\d+)\\)$"
	);
	/** Dungeon pets party finder cards care about. Unique type and rarity, same set Noamm prints. */
	public static final List<String> DUNGEON_PETS = List.of(
		"GOLDEN_DRAGON",
		"ENDER_DRAGON",
		"SKELETON",
		"WITHER_SKELETON",
		"BABY_YETI",
		"TIGER",
		"LION",
		"SPIRIT",
		"JELLYFISH",
		"BLUE_WHALE",
		"SHEEP",
		"GRIFFIN",
		"BLACK_CAT",
		"BLAZE",
		"PHOENIX",
		"MONKEY",
		"TURTLE",
		"BAL",
		"MEGALODON",
		"GUARDIAN"
	);
	private static final Set<String> DUNGEON_PET_SET = Set.copyOf(DUNGEON_PETS);
	private static final long[] CATA_XP = {
		0L, 50L, 125L, 235L, 395L, 625L, 955L, 1425L, 2095L, 3045L,
		4385L, 6275L, 8940L, 12700L, 17960L, 25340L, 35640L, 50040L, 70040L, 97640L,
		135640L, 188140L, 259640L, 356640L, 488640L, 668640L, 911640L, 1239640L, 1684640L, 2284640L,
		3084640L, 4149640L, 5559640L, 7459640L, 9959640L, 13259640L, 17559640L, 23159640L, 30359640L, 39559640L,
		51559640L, 66559640L, 85559640L, 109559640L, 139559640L, 177559640L, 225559640L, 285559640L, 360559640L, 453559640L,
		569809640L
	};
	private static final long CATA_OVERFLOW = 200_000_000L;
	/** Cumulative shards syphoned to reach each attribute level. Index is the level. */
	private static final int[] RARE_SYPHON = {0, 1, 3, 6, 9, 13, 17, 22, 28, 36, 48};
	private static final int[] EPIC_SYPHON = {0, 1, 2, 4, 6, 9, 12, 16, 20, 25, 32};
	/** Shard attributes: what the shard is called, its attribute id and the shards each level takes. */
	private record ShardKind(String name, int color, String attribute, int[] levels) {
	}

	private static final List<ShardKind> SHARDS = List.of(new ShardKind("Mimic", 0xFF5555, "faker", EPIC_SYPHON),
		new ShardKind("Prince", 0xFFFF55, "reborn", EPIC_SYPHON), new ShardKind("Murkbat", 0x55FF55, "rekindle", RARE_SYPHON),
		new ShardKind("Folf", 0x55FFFF, "catacombs_cap", RARE_SYPHON));

	/** What can be shown; turned off ones are in {@code partyStatsHidden}. */
	public enum Stat {
		CATA("Catacombs"), AVERAGE("Class average"), MP("Magical Power"), SECRETS("Secrets"), BLOOD("Blood mobs"), FLOORS("Best floors"),
		PETS("Pets"), SHARDS("Shards"), ARMOR("Armor"), POWER("Power stone"), ARROW("Arrow");

		public final String label;

		Stat(String label) {
			this.label = label;
		}

		public boolean on() {
			List<String> hidden = StrayConfig.get().partyStatsHidden;
			return hidden == null || !hidden.contains(name());
		}
	}

	public static final String[] MODES = {"On screen", "Chat", "Both"};

	/** One pet: its rarity (empty when they don't have it), whether it is out. */
	public record Pet(String type, String tier, boolean active) {
	}

	public record Shard(String name, int color, int level) {
	}

	public record Floor(String name, int completions, int sPlus) {
	}

	/** Armor of one set: "Necron's", how many pieces, and the pieces themselves (helmet first). */
	public record ArmorSet(String name, int stars, List<ProfileViewer.SlotItem> pieces) {
	}

	/**
	 * Everything about one player. {@code joined}: from the party finder, not looked up.
	 * {@code apiOff}: they hide their inventory, so there is no armor to show. Magical
	 * Power is -1, blood mobs null and pets or shards null when their API doesn't show them.
	 */
	public record Data(String name, UUID uuid, boolean joined, String role, int cata, double average, int mp, int secrets,
		int runs, Integer blood, List<Floor> normal, List<Floor> master, List<Pet> pets, List<Shard> shards, List<ArmorSet> armor, boolean apiOff,
		String power, String arrow) {
		/** The name as Stray shows it: hidden names stay hidden. */
		public String shownName() {
			return OtherNames.rewrite(NickHider.rewrite(name));
		}
	}

	private static final Style TEXT = Style.EMPTY.withColor(0xF4F7FB);
	private static final Style DIM = Style.EMPTY.withColor(0x8B93A7);
	private static final Set<String> PENDING = ConcurrentHashMap.newKeySet();

	private PartyFinderStats() {
	}

	public static LiteralArgumentBuilder<FabricClientCommandSource> command() {
		return ClientCommands.literal("pf")
			.executes(context -> {
				show(selfName(), null, true);
				return 1;
			})
			.then(ClientCommands.argument("username", StringArgumentType.word())
				.executes(context -> {
					show(StringArgumentType.getString(context, "username"), null, true);
					return 1;
				}));
	}

	public static void onChat(Component message) {
		if (message == null || !StrayConfig.get().partyFinderStats) {
			return;
		}
		Matcher match = JOIN.matcher(plain(message.getString()));
		if (!match.find()) {
			return;
		}
		String name = match.group(1);
		if (isSelf(name)) {
			return;
		}
		show(name, match.group(2) + " " + match.group(3), false);
	}

	public static void show(String raw, String role, boolean announce) {
		String name = raw == null ? "" : raw.trim();
		if (name.isBlank()) {
			name = selfName();
		}
		if (name.isBlank()) {
			say(line("Need a username."));
			return;
		}
		String key = name.toLowerCase(Locale.ROOT);
		if (!PENDING.add(key)) {
			return;
		}
		if (announce) {
			say(line("Looking up ").append(Component.literal(name).setStyle(TEXT)).append(Component.literal("…").setStyle(DIM)));
		}
		String lookup = name;
		Util.nonCriticalIoPool().execute(() -> {
			try {
				ProfileViewer.RawMember member = ProfileViewer.rawMember(lookup);
				if (member == null || member.member() == null) {
					say(line("No Skyblock profile for ").append(Component.literal(lookup).setStyle(TEXT)).append(Component.literal(".").setStyle(DIM)));
					return;
				}
				Data data = read(member.name().isBlank() ? lookup : member.name(), member.uuid(), role, member.member());
				Minecraft.getInstance().execute(() -> present(data));
			} catch (RuntimeException e) {
				Stray.LOGGER.warn("Party stats failed", e);
				say(line("Couldn't read the stats of ").append(Component.literal(lookup).setStyle(TEXT)).append(Component.literal(".").setStyle(DIM)));
			} finally {
				PENDING.remove(key);
			}
		});
	}

	/** Shows it where the settings say; a lookup by command always shows somewhere. */
	public static void present(Data data) {
		int mode = StrayConfig.get().partyStatsMode;
		if (mode != 1) {
			PartyStatsCard.show(data);
		}
		if (mode != 0) {
			PartyStatsChat.lines(data).forEach(Chat::tell);
		}
	}

	private static Data read(String name, UUID uuid, String role, JsonObject member) {
		JsonObject dungeons = Json.object(member, "dungeons");
		JsonObject types = Json.object(dungeons, "dungeon_types");
		JsonObject catacombs = Json.object(types, "catacombs");
		int secrets = (int) Json.num(dungeons, "secrets");
		if (secrets == 0) {
			secrets = (int) Json.num(Json.object(Json.object(member, "player_stats"), "dungeons"), "secrets_found");
		}
		List<Floor> normal = floors(catacombs, false);
		List<Floor> master = floors(Json.object(types, "master_catacombs"), true);
		int mp = magicalPower(member);
		List<ProfileViewer.SlotItem> armor = new ArrayList<>(ProfileViewer.storedItems(member, "inv_armor", "armor"));
		// Magical Power can still show with the inventory hidden, so armor needs its own check.
		JsonObject inventory = Json.object(member, "inventory");
		boolean apiOff = armor.isEmpty() && (inventory == null || !inventory.has("inv_armor"));
		String shown = role != null && !role.isBlank() ? role : pretty(Json.string(dungeons, "selected_dungeon_class"));
		java.util.Collections.reverse(armor);
		return new Data(name, uuid, role != null, shown, level(Json.num(catacombs, "experience")),
			classAverage(Json.object(dungeons, "player_classes")), apiOff && mp <= 0 ? -1 : mp, secrets, completions(normal) + completions(master), bloodMobs(member),
			normal, master, pets(member), shards(member), armorSets(armor), apiOff, power(member), arrow(member));
	}

	private static List<Shard> shards(JsonObject member) {
		if (Json.object(Json.object(member, "attributes"), "stacks") == null) {
			return null;
		}
		return SHARDS.stream().map(kind -> new Shard(kind.name(), kind.color(), shardLevel(member, kind.attribute(), kind.levels()))).toList();
	}

	/** Their dungeon pets, each type and rarity once, best rarity first; null when the API shows no pets. */
	private static List<Pet> pets(JsonObject member) {
		JsonArray pets = array(Json.object(member, "pets_data"), "pets");
		if (pets == null) {
			pets = array(member, "pets");
		}
		if (pets == null) {
			return null;
		}
		Map<String, Map<String, Boolean>> found = new LinkedHashMap<>();
		for (JsonElement element : pets) {
			if (element == null || !element.isJsonObject()) {
				continue;
			}
			JsonObject pet = element.getAsJsonObject();
			String type = Json.string(pet, "type").toUpperCase(Locale.ROOT);
			if (DUNGEON_PET_SET.contains(type)) {
				found.computeIfAbsent(type, ignored -> new LinkedHashMap<>())
					.merge(Json.string(pet, "tier").toUpperCase(Locale.ROOT), bool(pet, "active"), (left, right) -> left || right);
			}
		}
		List<Pet> out = new ArrayList<>();
		for (String type : DUNGEON_PETS) {
			found.getOrDefault(type, Map.of()).entrySet().stream()
				.sorted((left, right) -> Integer.compare(tierRank(right.getKey()), tierRank(left.getKey())))
				.forEach(tier -> out.add(new Pet(type, tier.getKey(), tier.getValue())));
		}
		return out;
	}

	/** The pets to show: the important ones first (missing ones with an empty rarity), then the others if wanted. */
	public static List<Pet> shownPets(Data data) {
		StrayConfig config = StrayConfig.get();
		List<String> important = config.partyStatsPets == null ? List.of() : config.partyStatsPets;
		List<Pet> out = new ArrayList<>();
		for (String type : DUNGEON_PETS) {
			if (important.contains(type)) {
				List<Pet> owned = data.pets().stream().filter(pet -> pet.type().equals(type)).toList();
				out.addAll(owned.isEmpty() ? List.of(new Pet(type, "", false)) : owned);
			}
		}
		if (config.partyStatsOtherPets) {
			data.pets().stream().filter(pet -> !important.contains(pet.type())).forEach(out::add);
		}
		return out;
	}

	private static final Pattern ARMOR_SLOT = Pattern.compile("_(HELMET|HOOD|CHESTPLATE|TUNIC|LEGGINGS|TROUSERS|BOOTS|SLIPPERS|OXFORDS|GALOSHES|HAT|JACKET)$");

	/** The armor grouped by set, so a full set is one name instead of four. */
	private static List<ArmorSet> armorSets(List<ProfileViewer.SlotItem> armor) {
		Map<String, List<ProfileViewer.SlotItem>> sets = new LinkedHashMap<>();
		for (ProfileViewer.SlotItem piece : armor) {
			if (piece != null && !piece.empty()) {
				String id = piece.id() == null ? "" : piece.id().toUpperCase(Locale.ROOT);
				sets.computeIfAbsent(setName(ARMOR_SLOT.matcher(id).replaceFirst("")), key -> new ArrayList<>()).add(piece);
			}
		}
		List<ArmorSet> out = new ArrayList<>();
		sets.forEach((name, pieces) -> out.add(new ArmorSet(name, pieces.stream().mapToInt(PartyFinderStats::stars).min().orElse(0), List.copyOf(pieces))));
		return out;
	}

	private static String setName(String set) {
		return switch (set) {
			case "POWER_WITHER" -> "Necron's";
			case "WISE_WITHER" -> "Storm's";
			case "SPEED_WITHER" -> "Maxor's";
			case "TANK_WITHER" -> "Goldor's";
			default -> pretty(set);
		};
	}

	/** Stars on an item, master stars (the digit behind five stars) included. */
	private static int stars(ProfileViewer.SlotItem piece) {
		String name = piece.name() == null ? "" : piece.name();
		int stars = (int) name.chars().filter(c -> c == '✪').count();
		for (int i = 0; i < name.length(); i++) {
			char c = name.charAt(i);
			if (c >= '➊' && c <= '➎') {
				stars = 5 + c - '➊' + 1;
			}
		}
		return stars;
	}

	private static final Pattern RARITY = Pattern.compile("\\b(SPECIAL|DIVINE|MYTHIC|LEGENDARY|EPIC|RARE|UNCOMMON|COMMON)\\b");

	/**
	 * An item's rarity colour, from the rarity line at the end of its lore. Not from its name: a
	 * dyed item's name starts with a flower in the colour of the dye.
	 */
	static int rarity(ProfileViewer.SlotItem piece) {
		List<String> lore = piece.lore() == null ? List.of() : piece.lore();
		for (int i = lore.size() - 1; i >= 0; i--) {
			Matcher match = RARITY.matcher(plain(lore.get(i)));
			if (match.find()) {
				return switch (match.group(1)) {
					case "SPECIAL" -> PartyStatsChat.RED;
					case "DIVINE" -> 0x55FFFF;
					default -> petRgb(match.group(1));
				};
			}
		}
		return PartyStatsChat.WHITE;
	}

	/** A pet's rarity as text colour, the dark ones lifted so they read on a dark panel. */
	static int petRgb(String tier) {
		return switch (tier) {
			case "" -> PartyStatsChat.RED;
			case "MYTHIC" -> 0xFF7BEA;
			case "LEGENDARY" -> PartyStatsChat.GOLD;
			case "EPIC" -> PartyStatsChat.PURPLE;
			case "RARE" -> 0x6F8CFF;
			case "UNCOMMON" -> PartyStatsChat.GREEN;
			default -> PartyStatsChat.WHITE;
		};
	}

	/** The highest floor they finished, or null. */
	public static Floor best(List<Floor> floors) {
		Floor best = null;
		for (Floor floor : floors) {
			if (floor.completions > 0) {
				best = floor;
			}
		}
		return best;
	}

	/** Made-up stats for the HUD editor and the settings' preview. */
	public static Data sample() {
		List<Floor> normal = new ArrayList<>();
		List<Floor> master = new ArrayList<>();
		for (int i = 1; i <= 7; i++) {
			normal.add(new Floor("F" + i, 40 + i * 8, 90_000 + i * 29_000));
			master.add(new Floor("M" + i, 30 + i * 54, 100_000 + i * 30_000));
		}
		List<ProfileViewer.SlotItem> armor = new ArrayList<>();
		for (String piece : List.of("Helmet", "Chestplate", "Leggings", "Boots")) {
			armor.add(new ProfileViewer.SlotItem(armor.size(), "POWER_WITHER_" + piece.toUpperCase(Locale.ROOT), "§dAncient Necron's " + piece + " §6✪✪✪✪✪", 1,
				List.of("§d§lMYTHIC DUNGEON " + piece.toUpperCase(Locale.ROOT)), ""));
		}
		return new Data("Sunny_Fox", new UUID(0L, 0L), false, "Archer 47", 51, 46.8, 1742, 48_214, 4229, 31_020, normal, master,
			List.of(new Pet("GOLDEN_DRAGON", "LEGENDARY", true), new Pet("ENDER_DRAGON", "LEGENDARY", false), new Pet("JELLYFISH", "LEGENDARY", false), new Pet("TIGER", "EPIC", false)),
			List.of(new Shard("Mimic", 0xFF5555, 10), new Shard("Prince", 0xFFFF55, 10), new Shard("Murkbat", 0x55FF55, 7), new Shard("Folf", 0x55FFFF, 0)), armorSets(armor), false, "Bloody", "Toxic Arrow Poison");
	}

	private static MutableComponent line(String text) {
		return Chat.tag("Party stats").append(Component.literal(text).setStyle(DIM));
	}

	/**
	 * {@code attributes.stacks} stores how many shards were syphoned, not the level.
	 * Murkbat is Rekindle (rare), Prince is Reborn (epic), Mimic is Faker
	 * (epic) and Folf is Catacombs Cap (rare).
	 */
	/** The level (0 to 10) of one of the shard attributes in {@code SHARDS}. */
	public static int attribute(JsonObject member, String attribute) {
		return SHARDS.stream().filter(kind -> kind.attribute().equals(attribute)).mapToInt(kind -> shardLevel(member, attribute, kind.levels())).findFirst().orElse(0);
	}

	private static int shardLevel(JsonObject member, String attribute, int[] cumulative) {
		JsonObject stacks = Json.object(Json.object(member, "attributes"), "stacks");
		if (stacks == null || !stacks.has(attribute)) {
			return 0;
		}
		int syphoned = (int) Json.num(stacks, attribute);
		int level = 0;
		for (int i = 1; i < cumulative.length; i++) {
			if (syphoned >= cumulative[i]) {
				level = i;
			}
		}
		return level;
	}

	private static String norm(String value) {
		return value == null ? "" : value.toLowerCase(Locale.ROOT).replace('-', '_').replace(' ', '_');
	}

	private static int magicalPower(JsonObject member) {
		JsonObject bag = Json.object(member, "accessory_bag_storage");
		int power = (int) Json.num(bag, "highest_magical_power");
		if (power == 0) {
			power = (int) Json.num(member, "magical_power");
		}
		if (power == 0) {
			power = (int) Json.num(bag, "magical_power");
		}
		return power;
	}

	private static String power(JsonObject member) {
		String selected = Json.string(Json.object(member, "accessory_bag_storage"), "selected_power");
		if (selected.isBlank()) {
			selected = Json.string(member, "selected_power");
		}
		return selected.isBlank() ? "" : pretty(selected);
	}

	private static String arrow(JsonObject member) {
		String favorite = Json.string(Json.object(member, "item_data"), "favorite_arrow");
		if (favorite.isBlank()) {
			favorite = Json.string(member, "favorite_arrow");
		}
		List<ProfileViewer.SlotItem> quiver = ProfileViewer.storedItems(member, "quiver", "inv_quiver", "quiver_contents");
		if (!favorite.isBlank()) {
			String named = namedArrow(quiver, favorite);
			return named.isBlank() ? pretty(favorite) : named;
		}
		String bestId = "";
		String bestName = "";
		int bestCount = 0;
		Map<String, Integer> counts = new LinkedHashMap<>();
		Map<String, String> names = new LinkedHashMap<>();
		for (ProfileViewer.SlotItem item : quiver) {
			if (item == null || item.empty() || item.id() == null || item.id().isBlank()) {
				continue;
			}
			counts.merge(item.id(), Math.max(1, item.count()), Integer::sum);
			String name = plain(item.name());
			if (!name.isBlank()) {
				names.putIfAbsent(item.id(), name);
			}
		}
		for (Map.Entry<String, Integer> entry : counts.entrySet()) {
			if (entry.getValue() > bestCount) {
				bestCount = entry.getValue();
				bestId = entry.getKey();
				bestName = names.getOrDefault(bestId, "");
			}
		}
		if (!bestName.isBlank()) {
			return bestName;
		}
		return pretty(bestId);
	}

	private static String namedArrow(List<ProfileViewer.SlotItem> quiver, String favorite) {
		String want = favorite.toUpperCase(Locale.ROOT);
		String named = "";
		for (ProfileViewer.SlotItem item : quiver) {
			if (item == null || item.empty()) {
				continue;
			}
			String id = item.id() == null ? "" : item.id().toUpperCase(Locale.ROOT);
			String value = item.valueId() == null ? "" : item.valueId().toUpperCase(Locale.ROOT);
			if (!id.equals(want) && !value.equals(want) && !id.endsWith(":" + want)) {
				continue;
			}
			String name = plain(item.name());
			if (!name.isBlank()) {
				return name;
			}
			if (named.isBlank()) {
				named = pretty(item.id());
			}
		}
		return named;
	}

	private static Integer bloodMobs(JsonObject member) {
		JsonObject stats = Json.object(member, "player_stats");
		if (stats != null && stats.has("blood_mobs_killed")) {
			return (int) Json.num(stats, "blood_mobs_killed");
		}
		JsonObject dungeons = Json.object(member, "dungeons");
		if (dungeons != null && dungeons.has("blood_mobs_killed")) {
			return (int) Json.num(dungeons, "blood_mobs_killed");
		}
		JsonObject kills = Json.object(stats, "kills");
		if (kills == null) {
			return null;
		}
		int total = 0;
		boolean found = false;
		for (String key : kills.keySet()) {
			String norm = norm(key);
			if (norm.contains("lost_adventurer") || norm.contains("frozen_adventurer") || norm.contains("angry_archaeologist")) {
				total += (int) Json.num(kills, key);
				found = true;
			}
		}
		return found ? total : null;
	}

	private static double classAverage(JsonObject classes) {
		String[] keys = {"healer", "mage", "berserk", "archer", "tank"};
		double sum = 0d;
		for (String key : keys) {
			sum += level(Json.num(Json.object(classes, key), "experience"));
		}
		return sum / keys.length;
	}

	private static int level(double xp) {
		int level = 0;
		for (int i = 1; i < CATA_XP.length; i++) {
			if (xp >= CATA_XP[i]) {
				level = i;
			} else {
				break;
			}
		}
		if (level >= CATA_XP.length - 1) {
			level += (int) Math.floor(Math.max(0d, xp - CATA_XP[CATA_XP.length - 1]) / CATA_OVERFLOW);
		}
		return level;
	}

	private static List<Floor> floors(JsonObject type, boolean master) {
		List<Floor> out = new ArrayList<>();
		JsonObject completions = Json.object(type, "tier_completions");
		JsonObject best = Json.object(type, "fastest_time_s_plus");
		int start = master ? 1 : 0;
		for (int i = start; i <= 7; i++) {
			String name = master ? "M" + i : (i == 0 ? "Ent" : "F" + i);
			out.add(new Floor(name, keyed(completions, i), keyed(best, i)));
		}
		return out;
	}

	private static int completions(List<Floor> floors) {
		int total = 0;
		for (Floor floor : floors) {
			total += floor.completions;
		}
		return total;
	}

	private static int keyed(JsonObject object, int key) {
		if (object == null) {
			return 0;
		}
		String raw = Integer.toString(key);
		if (object.has(raw)) {
			return (int) Json.num(object, raw);
		}
		return (int) Json.num(object, raw + ".0");
	}

	static String clock(int millis) {
		if (millis <= 0) {
			return "no S+";
		}
		int total = millis / 1000;
		int minutes = total / 60;
		int seconds = total % 60;
		return minutes + ":" + (seconds < 10 ? "0" : "") + seconds;
	}

	public static String shortPet(String type) {
		String upper = type.toUpperCase(Locale.ROOT);
		if ("GOLDEN_DRAGON".equals(upper)) {
			return "Gdrag";
		}
		if ("ENDER_DRAGON".equals(upper)) {
			return "Edrag";
		}
		return pretty(type);
	}

	private static int tierRank(String tier) {
		return switch (tier == null ? "" : tier) {
			case "MYTHIC" -> 5;
			case "LEGENDARY" -> 4;
			case "EPIC" -> 3;
			case "RARE" -> 2;
			case "UNCOMMON" -> 1;
			default -> 0;
		};
	}

	static String pretty(String raw) {
		if (raw == null || raw.isBlank()) {
			return "";
		}
		String[] parts = raw.toLowerCase(Locale.ROOT).split("_");
		StringBuilder out = new StringBuilder();
		for (String part : parts) {
			if (part.isBlank()) {
				continue;
			}
			if (!out.isEmpty()) {
				out.append(' ');
			}
			out.append(Character.toUpperCase(part.charAt(0)));
			if (part.length() > 1) {
				out.append(part.substring(1));
			}
		}
		return out.toString();
	}

	static MutableComponent legacy(String raw, HoverEvent hover) {
		MutableComponent out = Component.empty();
		if (raw == null || raw.isEmpty()) {
			return out;
		}
		Style style = hover == null ? TEXT : TEXT.withHoverEvent(hover);
		StringBuilder buffer = new StringBuilder();
		for (int i = 0; i < raw.length(); i++) {
			char current = raw.charAt(i);
			if (current == '§' && i + 1 < raw.length()) {
				ChatFormatting formatting = ChatFormatting.getByCode(Character.toLowerCase(raw.charAt(i + 1)));
				if (formatting != null) {
					flush(out, buffer, style);
					style = formatting == ChatFormatting.RESET ? TEXT : style.applyFormat(formatting);
					if (hover != null) {
						style = style.withHoverEvent(hover);
					}
					i++;
					continue;
				}
			}
			buffer.append(current);
		}
		flush(out, buffer, style);
		return out;
	}

	private static void flush(MutableComponent out, StringBuilder buffer, Style style) {
		if (buffer.isEmpty()) {
			return;
		}
		out.append(Component.literal(buffer.toString()).setStyle(style));
		buffer.setLength(0);
	}

	private static void say(Component line) {
		Minecraft.getInstance().execute(() -> Chat.tell(line));
	}

	private static boolean isSelf(String name) {
		String self = selfName();
		return !self.isBlank() && self.equalsIgnoreCase(name);
	}

	private static String selfName() {
		Minecraft client = Minecraft.getInstance();
		if (client == null) {
			return "";
		}
		if (client.player != null && client.player.getGameProfile() != null) {
			return client.player.getGameProfile().name();
		}
		return client.getUser() == null ? "" : client.getUser().getName();
	}

	private static String plain(String text) {
		return text == null ? "" : Text.strip(text).trim();
	}

	private static JsonArray array(JsonObject parent, String key) {
		if (parent == null || key == null || !parent.has(key) || !parent.get(key).isJsonArray()) {
			return null;
		}
		return parent.getAsJsonArray(key);
	}

	private static boolean bool(JsonObject object, String key) {
		if (object == null || key == null || !object.has(key) || !object.get(key).isJsonPrimitive()) {
			return false;
		}
		JsonElement value = object.get(key);
		return value.getAsJsonPrimitive().isBoolean() && value.getAsBoolean();
	}
}
