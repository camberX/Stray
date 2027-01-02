package dev.stray.client.profile;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import dev.stray.Stray;
import dev.stray.client.item.SkyblockItems;
import dev.stray.client.item.SkyblockLore;
import dev.stray.client.item.SkyblockPetLore;
import dev.stray.client.util.Json;
import dev.stray.client.util.Text;
import dev.stray.client.util.Utils;
import dev.stray.client.value.ItemValue;
import dev.stray.client.visual.NickSteal;
import net.minecraft.client.Minecraft;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.Tag;
import net.minecraft.nbt.TagParser;
import net.minecraft.util.Util;

import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.GZIPInputStream;

import static dev.stray.client.util.Json.array;
import static dev.stray.client.util.Json.bool;
import static dev.stray.client.util.Json.num;
import static dev.stray.client.util.Json.object;
import static dev.stray.client.util.Json.string;

/**
 * Loads Hypixel Skyblock profiles for {@code /pv}. First paint uses the same
 * cached Hypixel proxy as skyblock-pv ({@code skyblock-pv.thatgravyboat.tech}),
 * which already includes inventory NBT. Soopy and the odtheking dump are
 * fallbacks only.
 */
public final class ProfileViewer {
	private static final String MOJANG = "https://api.mojang.com/users/profiles/minecraft/";
	private static final String ASHCON = "https://api.ashcon.app/mojang/v2/user/";
	private static final String PLAYERDB = "https://playerdb.co/api/player/minecraft/";
	private static final String SOOPY_SKYBLOCK = "https://soopy.dev/api/v2/player_skyblock/";
	private static final String SOOPY_PLAYER = "https://soopy.dev/api/v2/player/";
	private static final String HYPIXEL_DUMP = "https://hypixel.odtheking.com/get/";
	private static final String SESSION = "https://sessionserver.mojang.com/session/minecraft/profile/";
	private static final String SKYHELPER_NETWORTH = "https://nw.dreamys.studio/v1/profile";
	private static final String[] PRICE_URLS = {
		"https://sky.coflnet.com/api/prices/neu",
		"https://lb.tricked.pro/lowestbins",
		"https://moulberry.codes/lowestbin.json",
		"https://sky.coflnet.com/api/auctions/lowestbins"
	};
	private static final Object PRICE_LOCK = new Object();
	private static final long CACHE_TTL_MS = 10 * 60 * 1000L;
	private static final ConcurrentHashMap<String, LookupCache> LOOKUPS = new ConcurrentHashMap<>();
	private static final ConcurrentHashMap<String, Resolved> NAMES = new ConcurrentHashMap<>();

	private static final long[] SKILL_XP = {
		0L, 50L, 175L, 375L, 675L, 1175L, 1925L, 2925L, 4425L, 6425L,
		9925L, 14925L, 22425L, 32425L, 47425L, 67425L, 97425L, 147425L, 222425L, 322425L,
		522425L, 822425L, 1222425L, 1722425L, 2322425L, 3022425L, 3822425L, 4722425L, 5722425L, 6822425L,
		8022425L, 9322425L, 10722425L, 12222425L, 13822425L, 15522425L, 17322425L, 19222425L, 21222425L, 23322425L,
		25522425L, 27822425L, 30222425L, 32722425L, 35322425L, 38072425L, 40972425L, 44072425L, 47472425L, 51172425L,
		55172425L, 59472425L, 64072425L, 68972425L, 74172425L, 79672425L, 85472425L, 91572425L, 97972425L, 104672425L,
		111672425L
	};
	private static final long[] RUNE_XP = {
		0L, 50L, 150L, 275L, 435L, 635L, 885L, 1200L, 1600L, 2100L,
		2725L, 3510L, 4510L, 5760L, 7360L, 9360L, 11825L, 14950L, 18950L, 23950L,
		30150L, 37950L, 47750L, 59950L, 75250L, 94300L
	};
	private static final long[] SOCIAL_XP = {
		0L, 50L, 150L, 300L, 550L, 1050L, 1800L, 2800L, 4050L, 5550L,
		7550L, 10050L, 13050L, 16800L, 21300L, 27300L, 35300L, 45300L, 57800L, 72800L,
		92800L, 117800L, 147800L, 182800L, 222800L, 272800L
	};
	private static final long[] CATA_XP = {
		0L, 50L, 125L, 235L, 395L, 625L, 955L, 1425L, 2095L, 3045L,
		4385L, 6275L, 8940L, 12700L, 17960L, 25340L, 35640L, 50040L, 70040L, 97640L,
		135640L, 188140L, 259640L, 356640L, 488640L, 668640L, 911640L, 1239640L, 1684640L, 2284640L,
		3084640L, 4149640L, 5559640L, 7459640L, 9959640L, 13259640L, 17559640L, 23159640L, 30359640L, 39559640L,
		51559640L, 66559640L, 85559640L, 109559640L, 139559640L, 177559640L, 225559640L, 285559640L, 360559640L, 453559640L,
		569809640L
	};
	private static final long CATA_OVERFLOW = 200_000_000L;

	/** Total XP a Catacombs or class level takes; past 50 every level is the same size. */
	public static double dungeonXp(int level) {
		int last = CATA_XP.length - 1;
		return level <= last ? CATA_XP[Math.max(0, level)] : CATA_XP[last] + (double) (level - last) * CATA_OVERFLOW;
	}
	private static final long[] HOTM_XP = {
		0L, 0L, 3000L, 12000L, 37000L, 97000L, 197000L, 347000L, 557000L, 847000L, 1247000L
	};
	private static final Map<String, Integer> HOTM_TIER = hotmTiers();
	private static final Map<String, String> PERK_ALIASES = perkAliases();
	private static final String[] LEVEL_COLORS = {"§7", "§f", "§e", "§a", "§2", "§b", "§3", "§9", "§d", "§5", "§6", "§c", "§4"};
	/** The skills of the skill average. */
	private static final List<String> CORE_SKILLS = List.of("Farming", "Mining", "Combat", "Foraging", "Fishing", "Enchanting", "Alchemy", "Taming", "Carpentry");
	private static final Set<String> SKILLS_TO_60 = Set.of("Farming", "Mining", "Combat", "Enchanting");
	private static final int[] SLAYER_ZOMBIE = {5, 15, 200, 1000, 5000, 20000, 100000, 400000, 1000000};
	private static final int[] SLAYER_SPIDER = {5, 25, 200, 1000, 5000, 20000, 100000, 400000, 1000000};
	private static final int[] SLAYER_WOLF = {10, 30, 250, 1500, 5000, 20000, 100000, 400000, 1000000};
	private static final int[] SLAYER_VAMP = {20, 75, 240, 840, 2400};
	/** Cumulative harvests to reach each Garden crop milestone, from the wiki. */
	private static final long[] CROP_WHEAT = milestones(
		30, 50, 80, 200, 350, 700, 1500, 2500, 3500, 5000,
		6500, 8000, 10000, 20000, 35000, 50000, 75000, 100000, 175000, 250000,
		325000, 400000, 500000, 650000, 800000
	);
	private static final long[] CROP_CARROT = milestones(
		100, 150, 250, 500, 1000, 2000, 4500, 9000, 12000, 15000,
		20000, 25000, 35000, 70000, 120000, 180000, 250000, 350000, 600000, 850000,
		1100000, 1400000, 1800000, 2200000, 2600000
	);
	private static final long[] CROP_MELON = milestones(
		150, 250, 400, 1000, 1800, 3500, 7500, 12500, 17500, 25000,
		32500, 40000, 50000, 100000, 175000, 250000, 375000, 500000, 875000, 1200000,
		1600000, 2000000, 2500000, 3200000, 4000000
	);
	private static final long[] CROP_CANE = milestones(
		60, 100, 160, 400, 700, 1400, 3000, 5000, 7000, 10000,
		13000, 16000, 20000, 40000, 70000, 100000, 150000, 200000, 350000, 500000,
		650000, 800000, 1000000, 1300000, 1600000
	);
	private static final long[] CROP_WART = milestones(
		90, 150, 250, 500, 1000, 2000, 4000, 7500, 10000, 15000,
		20000, 25000, 30000, 50000, 100000, 150000, 200000, 300000, 500000, 750000,
		1000000, 1300000, 1600000, 2000000, 2400000
	);
	/** The kinds of collections, in the order they are shown. */
	public static final List<String> COLLECTION_TYPES = List.of("FARMING", "MINING", "COMBAT", "FORAGING", "FISHING", "RIFT", "OTHER");
	private static final String[] COLLECTION_META = {
		"FARMING|INK_SACK:3|100000",
		"FARMING|MOONFLOWER|1000000",
		"FARMING|CARROT_ITEM|100000",
		"FARMING|DOUBLE_PLANT|1000000",
		"FARMING|WILD_ROSE|1000000",
		"FARMING|CACTUS|50000",
		"FARMING|RAW_CHICKEN|100000",
		"FARMING|SUGAR_CANE|50000",
		"FARMING|PUMPKIN|250000",
		"FARMING|WHEAT|100000",
		"FARMING|SEEDS|25000",
		"FARMING|MUSHROOM_COLLECTION|50000",
		"FARMING|RABBIT|50000",
		"FARMING|NETHER_STALK|250000",
		"FARMING|MUTTON|100000",
		"FARMING|MELON|250000",
		"FARMING|POTATO_ITEM|100000",
		"FARMING|LEATHER|100000",
		"FARMING|PORK|50000",
		"FARMING|FEATHER|50000",
		"MINING|INK_SACK:4|250000",
		"MINING|REDSTONE|250000",
		"MINING|UMBER|500000",
		"MINING|COAL|50000",
		"MINING|COPPER_INGOT|50000",
		"MINING|MYCEL|100000",
		"MINING|ENDER_STONE|50000",
		"MINING|QUARTZ|50000",
		"MINING|SAND|50000",
		"MINING|IRON_INGOT|50000",
		"MINING|GEMSTONE_COLLECTION|2000000",
		"MINING|TUNGSTEN|500000",
		"MINING|OBSIDIAN|100000",
		"MINING|DIAMOND|50000",
		"MINING|COBBLESTONE|50000",
		"MINING|GLOWSTONE_DUST|25000",
		"MINING|GOLD_INGOT|50000",
		"MINING|GRAVEL|50000",
		"MINING|HARD_STONE|1000000",
		"MINING|MITHRIL_ORE|1000000",
		"MINING|EMERALD|50000",
		"MINING|SAND:1|100000",
		"MINING|ICE|500000",
		"MINING|GLACITE|500000",
		"MINING|SULPHUR_ORE|100000",
		"MINING|NETHERRACK|5000",
		"COMBAT|ENDER_PEARL|50000",
		"COMBAT|CHILI_PEPPER|10000",
		"COMBAT|SLIME_BALL|50000",
		"COMBAT|MAGMA_CREAM|50000",
		"COMBAT|GHAST_TEAR|25000",
		"COMBAT|SULPHUR|50000",
		"COMBAT|ROTTEN_FLESH|100000",
		"COMBAT|SPIDER_EYE|50000",
		"COMBAT|BONE|150000",
		"COMBAT|BLAZE_ROD|50000",
		"COMBAT|STRING|50000",
		"FORAGING|SEA_LUMIES|10000",
		"FORAGING|LOG_2|25000",
		"FORAGING|RUBY_VEILSHROOM|25000",
		"FORAGING|LOG:1|25000",
		"FORAGING|VINESAP|1000",
		"FORAGING|LOG:3|25000",
		"FORAGING|LOG:2|25000",
		"FORAGING|LUSHLILAC|500",
		"FORAGING|MANGROVE_LOG|150000",
		"FORAGING|HELIX_LOG|250000",
		"FORAGING|LOG|25000",
		"FORAGING|HONEYCOMB|50000",
		"FORAGING|FIG_LOG|150000",
		"FORAGING|TENDER_WOOD|1000",
		"FORAGING|LOG_2:1|25000",
		"FISHING|WATER_LILY|25000",
		"FISHING|PRISMARINE_SHARD|800",
		"FISHING|INK_SACK|4000",
		"FISHING|RAW_FISH|10000",
		"FISHING|RAW_FISH:3|9000",
		"FISHING|LOTUS|250000",
		"FISHING|RAW_FISH:2|4000",
		"FISHING|RAW_FISH:1|10000",
		"FISHING|MAGMA_FISH|500000",
		"FISHING|PRISMARINE_CRYSTALS|800",
		"FISHING|CLAY_BALL|25000",
		"FISHING|SPONGE|10000",
		"RIFT|WILTED_BERBERIS|400",
		"RIFT|METAL_HEART|100",
		"RIFT|CADUCOUS_STEM|500",
		"RIFT|AGARICUS_CAP|200",
		"RIFT|HEMOVIBE|100000",
		"RIFT|HALF_EATEN_CARROT|3500",
		"RIFT|TIMITE|750"
	};
	private static final Map<String, CollectionDef> COLLECTION_DEFS = collectionDefs();

	public enum Status {
		IDLE, LOADING, READY, ERROR
	}

	private enum Overflow {
		NONE, SKILL, DUNGEON
	}

	public record Skill(String name, int level, int cap, double xp, float progress) {
	}

	public record Slayer(String name, int level, double xp) {
	}

	public record Dungeon(
		int cata,
		float progress,
		int secrets,
		List<Skill> classes,
		String selectedClass,
		int runs,
		List<Floor> normal,
		List<Floor> master,
		double xp,
		Map<String, Integer> classPerks
	) {
		public static Dungeon empty() {
			return new Dungeon(0, 0f, 0, List.of(), "", 0, List.of(), List.of(), 0d, Map.of());
		}
	}

	public record Floor(String name, int completions, int bestS, int bestSPlus) {
	}

	public record Perk(String id, int level) {
	}

	/** One saved Heart of the Mountain tree with the name its owner gave it. */
	public record Tree(String name, List<Perk> perks) {
	}

	/** {@code perks} are those of the tree in use, which is {@code trees.get(tree)} when there are any. */
	public record Mining(int hotm, long mithril, long gemstone, long glacite, List<Perk> perks, List<Tree> trees, int tree) {
		public static Mining empty() {
			return new Mining(0, 0L, 0L, 0L, List.of(), List.of(), 0);
		}

		/** The same profile with another of its trees. */
		public Mining with(int index) {
			return index < 0 || index >= trees.size() ? this : new Mining(hotm, mithril, gemstone, glacite, trees.get(index).perks(), trees, index);
		}

		public int perk(String id) {
			for (Perk perk : perks) {
				if (samePerk(perk.id(), id)) {
					return perk.level();
				}
			}
			return 0;
		}
	}

	public record Crop(long amount, int level) {
	}

	public record Pet(String name, String type, String tier, int level, boolean active, String held, int candy, String skin, String uid) {
	}

	/**
	 * How an item really looks: its colour (null for none), base64 head texture, the applied
	 * dye's and skin's SkyBlock ids, and the leather piece it is drawn as (0 to 3 from the head
	 * down, -1 for anything else).
	 */
	public record Look(Integer rgb, String texture, String dye, String skin, int leather) {
		public static final Look PLAIN = new Look(null, "", "", "", -1);
	}

	public record SlotItem(int slot, String id, String name, int count, List<String> lore, String valueId, Look look) {
		public SlotItem(int slot, String id, String name, int count, List<String> lore, String valueId) {
			this(slot, id, name, count, lore, valueId, Look.PLAIN);
		}

		/** The same item in another slot. */
		public SlotItem at(int slot) {
			return new SlotItem(slot, id, name, count, lore, valueId, look);
		}

		public static SlotItem empty(int slot) {
			return new SlotItem(slot, "", "", 0, List.of(), "");
		}

		public boolean empty() {
			return id.isBlank() && name.isBlank();
		}

		public String priceId() {
			return valueId.isBlank() ? id : valueId;
		}
	}

	public record Bag(String name, int columns, List<SlotItem> slots) {
		public int size() {
			return slots.size();
		}

		public int rows() {
			return Math.max(1, Math.ceilDiv(size(), columns));
		}

		public SlotItem at(int index) {
			return index < 0 || index >= slots.size() ? SlotItem.empty(index) : slots.get(index);
		}

		public static Bag empty(String name, int columns, int size) {
			List<SlotItem> slots = new ArrayList<>();
			for (int i = 0; i < size; i++) {
				slots.add(SlotItem.empty(i));
			}
			return new Bag(name, columns, List.copyOf(slots));
		}

		public boolean vacant() {
			for (SlotItem item : slots) {
				if (!item.empty()) {
					return false;
				}
			}
			return true;
		}
	}

	public record Collection(String id, String name, String type, long amount, boolean maxed) {
	}

	/**
	 * A saved loadout: the numbers of its armor and equipment sets (from 1, -1 for none), its
	 * pet's {@link Pet#uid}, power stone, tuning slot and Heart of the Mountain and Forest trees.
	 */
	public record Loadout(int id, String name, int armor, int equipment, String pet, String power, int tuning, int mountain, int forest) {
		boolean vacant() {
			return armor <= 0 && equipment <= 0 && pet.isBlank() && power.isBlank();
		}
	}

	/** Gear and storage beyond the inventory: equipment, wardrobe and the other bags. */
	public record Extras(
		Bag equipment,
		Bag wardrobe,
		int wardrobeSlot,
		Bag equipmentWardrobe,
		Bag accessories,
		Bag vault,
		Bag quiver,
		Bag potions,
		Bag fishing,
		List<Bag> other,
		int equipmentSlot,
		int magicalPower,
		String selectedPower,
		List<Loadout> loadouts
	) {
		public static Extras empty() {
			return new Extras(
				Bag.empty("Equipment", 1, 4),
				Bag.empty("Wardrobe", 9, 36),
				-1,
				Bag.empty("Equipment Wardrobe", 9, 36),
				Bag.empty("Accessories", 9, 45),
				Bag.empty("Vault", 9, 36),
				Bag.empty("Quiver", 9, 36),
				Bag.empty("Potions", 9, 36),
				Bag.empty("Fishing", 9, 36),
				List.of(),
				-1,
				0,
				"",
				List.of()
			);
		}

		/** True when nothing beyond an empty layout was found. */
		public boolean vacant() {
			return equipment.vacant() && wardrobe.vacant() && equipmentWardrobe.vacant() && accessories.vacant()
				&& vault.vacant() && quiver.vacant() && potions.vacant() && fishing.vacant() && other.isEmpty();
		}
	}

	public record Profile(
		String id,
		String cuteName,
		String gameMode,
		boolean selected,
		double purse,
		double bank,
		double itemWorth,
		double networth,
		int skyblockLevel,
		float skyblockProgress,
		float skillAverage,
		int fairySouls,
		long firstJoin,
		boolean cookie,
		long kills,
		long deaths,
		List<Skill> skills,
		List<Slayer> slayers,
		Dungeon dungeons,
		Mining mining,
		Map<String, Crop> crops,
		List<Pet> pets,
		Bag inventory,
		Bag armor,
		List<Bag> ender,
		List<Bag> backpacks,
		List<Collection> collections,
		Extras extras
	) {
		public static Profile empty() {
			return new Profile(
				"",
				"",
				"normal",
				false,
				0,
				0,
				0,
				0,
				0,
				0f,
				0f,
				0,
				0L,
				false,
				0L,
				0L,
				List.of(),
				List.of(),
				Dungeon.empty(),
				Mining.empty(),
				Map.of(),
				List.of(),
				Bag.empty("Inventory", 9, 36),
				Bag.empty("Armor", 1, 4),
				List.of(),
				List.of(),
				List.of(),
				Extras.empty()
			);
		}

		private boolean hasBags() {
			return !inventory.vacant() || !ender.isEmpty() || !backpacks.isEmpty();
		}

		private Profile withNetworth(double itemWorth, double networth) {
			return with(itemWorth, networth, inventory, armor, ender, backpacks, extras);
		}

		private Profile with(double itemWorth, double networth, Bag inventory, Bag armor, List<Bag> ender, List<Bag> backpacks, Extras extras) {
			return new Profile(
				id,
				cuteName,
				gameMode,
				selected,
				purse,
				bank,
				itemWorth,
				networth,
				skyblockLevel,
				skyblockProgress,
				skillAverage,
				fairySouls,
				firstJoin,
				cookie,
				kills,
				deaths,
				skills,
				slayers,
				dungeons,
				mining,
				crops,
				pets,
				inventory,
				armor,
				ender,
				backpacks,
				collections,
				extras
			);
		}
	}

	public record Snapshot(
		String name,
		UUID uuid,
		List<Profile> profiles,
		int selected,
		String taggedName,
		String skinValue,
		String skinSignature
	) {
		public static Snapshot empty() {
			return new Snapshot("", null, List.of(), 0, "", "", "");
		}

		public Profile current() {
			if (profiles.isEmpty()) {
				return Profile.empty();
			}
			return profiles.get(Math.clamp(selected, 0, profiles.size() - 1));
		}

		/** The same player with these profiles (at least one), the one at {@code index} selected. */
		private Snapshot with(List<Profile> profiles, int index) {
			return new Snapshot(name, uuid, profiles, Math.clamp(index, 0, profiles.size() - 1), taggedName, skinValue, skinSignature);
		}

		private Snapshot withProfiles(List<Profile> next) {
			return with(List.copyOf(next), indexOf(next, current().id(), selected));
		}

		private Snapshot withTagged(String tagged) {
			return new Snapshot(name, uuid, profiles, selected, tagged, skinValue, skinSignature);
		}

		private Snapshot withSkin(String skinValue, String skinSignature) {
			return new Snapshot(name, uuid, profiles, selected, taggedName, skinValue, skinSignature);
		}
	}

	/** Where the profile with this id is, {@code fallback} when there is none. */
	private static int indexOf(List<Profile> profiles, String id, int fallback) {
		for (int i = 0; i < profiles.size() && !id.isBlank(); i++) {
			if (id.equalsIgnoreCase(profiles.get(i).id())) {
				return i;
			}
		}
		return fallback;
	}

	private static final AtomicInteger GEN = new AtomicInteger();
	private static volatile Status status = Status.IDLE;
	private static volatile String error = "";
	private static volatile String query = "";
	private static volatile Snapshot snapshot = Snapshot.empty();
	private static volatile boolean itemsLoading;

	private ProfileViewer() {
	}

	public static Status status() {
		return status;
	}

	public static String error() {
		return error;
	}

	public static String query() {
		return query;
	}

	public static Snapshot snapshot() {
		return snapshot;
	}

	public static boolean itemsLoading() {
		return itemsLoading;
	}

	public static void select(int index) {
		Snapshot current = snapshot;
		if (!current.profiles.isEmpty()) {
			snapshot = current.with(current.profiles, index);
		}
	}

	/** Total XP needed for each level of a slayer ("Zombie"), or null for an unknown name. */
	public static int[] slayerTable(String name) {
		return switch (name) {
			case "Zombie" -> SLAYER_ZOMBIE;
			case "Spider" -> SLAYER_SPIDER;
			case "Wolf", "Enderman", "Blaze" -> SLAYER_WOLF;
			case "Vampire" -> SLAYER_VAMP;
			default -> null;
		};
	}

	/**
	 * Slayer XP by name of one profile (the selected one without an id), or null when it could not
	 * be loaded. Blocks: call it off the game thread.
	 */
	public static Map<String, Long> slayerXp(UUID uuid, String profileId) {
		JsonObject member = member(SkyblockPvApi.profiles(Minecraft.getInstance(), uuid), profileId, compact(uuid));
		if (member == null) {
			return null;
		}
		Map<String, Long> out = new HashMap<>();
		for (Slayer slayer : parseSlayers(member, null)) {
			out.put(slayer.name(), (long) slayer.xp());
		}
		return out;
	}

	/**
	 * Powder by kind ("Mithril") of one profile (the selected one without an id), or null when it
	 * could not be loaded: all that was ever earned, then what each saved Heart of the Mountain tree
	 * has spent. Blocks: call it off the game thread.
	 */
	public static Map<String, long[]> earnedPowder(UUID uuid, String profileId) {
		String compact = compact(uuid);
		JsonObject core = powderCore(SkyblockPvApi.profiles(Minecraft.getInstance(), uuid), profileId, compact);
		if (core == null) {
			core = powderCore(getJson(HYPIXEL_DUMP + compact), profileId, compact);
		}
		if (core == null) {
			return null;
		}
		Map<String, long[]> out = new HashMap<>();
		for (String kind : new String[] {"Mithril", "Gemstone", "Glacite"}) {
			String key = kind.toLowerCase(Locale.ROOT);
			String spent = "powder_spent_" + key;
			out.put(kind, new long[] {(long) num(core, "powder_" + key), (long) num(core, spent), (long) num(core, spent + "_2")});
		}
		return out;
	}

	private static JsonObject powderCore(JsonObject root, String profileId, String compact) {
		JsonObject core = miningCore(member(root, profileId, compact));
		return core != null && core.has("powder_mithril") ? core : null;
	}

	/**
	 * Every collection of one profile (the selected one without an id), all co-op members added up,
	 * with ids like "LOG-1". Null when it could not be loaded or the player's API hides it.
	 * Blocks: call it off the game thread.
	 */
	public static Map<String, Long> collections(UUID uuid, String profileId) {
		String compact = compact(uuid);
		Map<String, Long> out = collections(SkyblockPvApi.profiles(Minecraft.getInstance(), uuid), profileId, compact);
		return out != null ? out : collections(getJson(HYPIXEL_DUMP + compact), profileId, compact);
	}

	private static Map<String, Long> collections(JsonObject root, String profileId, String compact) {
		if (!isHypixelProfiles(root)) {
			return null;
		}
		for (JsonObject profile : objects(array(root, "profiles"))) {
			if (!(profileId.isBlank() ? bool(profile, "selected") : compact(profileId).equals(compact(string(profile, "profile_id"))))) {
				continue;
			}
			JsonObject own = memberIn(profile, compact);
			if (own == null || collectionsOf(own) == null) {
				return null;
			}
			Map<String, Long> out = new HashMap<>();
			JsonObject members = object(profile, "members");
			for (String member : members.keySet()) {
				JsonObject amounts = collectionsOf(object(members, member));
				if (amounts != null) {
					for (String id : amounts.keySet()) {
						out.merge(id.toUpperCase(Locale.ROOT).replace(':', '-'), collectionAmount(amounts, id), Long::sum);
					}
				}
			}
			return out;
		}
		return null;
	}

	private static JsonObject collectionsOf(JsonObject member) {
		return firstOf(object(member, "collection"), object(object(member, "player_data"), "collection"));
	}

	/** The player's data in one profile, or in the selected one without an id. */
	private static JsonObject member(JsonObject root, String profileId, String compact) {
		return profileId.isBlank() ? memberFrom(root, compact) : dumpMember(root, profileId, compact);
	}

	public record RawMember(String name, UUID uuid, JsonObject member) {
	}

	/** Selected Skyblock member JSON, without opening the profile viewer. */
	public static RawMember rawMember(String name) {
		try {
			Minecraft client = Minecraft.getInstance();
			Resolved identity = resolveIdentity(name == null ? "" : name.trim(), client);
			if (identity == null) {
				return null;
			}
			String compact = compact(identity.uuid());
			JsonObject member = memberFrom(SkyblockPvApi.profiles(client, identity.uuid()), compact);
			if (member == null) {
				member = memberFrom(getJson(HYPIXEL_DUMP + compact), compact);
			}
			if (member == null) {
				member = memberFrom(soopyAsProfiles(getJson(SOOPY_SKYBLOCK + compact)), compact);
			}
			return member == null ? null : new RawMember(identity.name(), identity.uuid(), member);
		} catch (Exception exception) {
			Stray.LOGGER.warn("Party stats lookup failed", exception);
			return null;
		}
	}

	public static List<SlotItem> storedItems(JsonObject member, String... keys) {
		JsonObject inventory = object(member, "inventory");
		for (String key : keys) {
			List<SlotItem> items = new ArrayList<>(parseBag(key, bagOf(inventory, member, key), 9, 0).slots());
			items.removeIf(SlotItem::empty);
			if (!items.isEmpty()) {
				return List.copyOf(items);
			}
		}
		return List.of();
	}

	/** The objects in an array, none when there is no array. */
	private static List<JsonObject> objects(JsonArray array) {
		List<JsonObject> out = new ArrayList<>();
		if (array != null) {
			for (JsonElement element : array) {
				if (element instanceof JsonObject object) {
					out.add(object);
				}
			}
		}
		return out;
	}

	/** The first value that isn't null, null when all are. */
	@SafeVarargs
	private static <T> T firstOf(T... values) {
		for (T value : values) {
			if (value != null) {
				return value;
			}
		}
		return null;
	}

	/** The first number that isn't 0, 0 when all are. */
	private static double firstNonZero(double... values) {
		for (double value : values) {
			if (value != 0d) {
				return value;
			}
		}
		return 0d;
	}

	/** The first number above 0, the last one when there is none. */
	private static double firstPositive(double... values) {
		for (double value : values) {
			if (!(value <= 0d)) {
				return value;
			}
		}
		return values[values.length - 1];
	}

	private static JsonObject memberFrom(JsonObject root, String compact) {
		JsonObject chosen = null;
		for (JsonObject profile : objects(array(root, "profiles"))) {
			boolean selected = bool(profile, "selected");
			if (chosen == null || selected) {
				chosen = profile;
			}
			if (selected) {
				break;
			}
		}
		return memberIn(chosen, compact);
	}

	public static void openSelf() {
		load(localName(Minecraft.getInstance()));
	}

	public static void load(String raw) {
		String name = raw == null ? "" : raw.trim();
		Minecraft client = Minecraft.getInstance();
		if (name.isBlank()) {
			openSelf();
			return;
		}
		query = name;
		status = Status.LOADING;
		error = "";
		GardenFishing.clear();
		itemsLoading = true;
		int gen = GEN.incrementAndGet();
		Util.nonCriticalIoPool().execute(() -> fetch(name, client, gen));
	}

	private static void fetch(String name, Minecraft client, int gen) {
		try {
			long started = System.currentTimeMillis();
			Resolved identity = resolveIdentity(name, client);
			if (stale(gen)) {
				return;
			}
			if (identity == null) {
				fail(gen, "unknown player");
				return;
			}
			String compact = compact(identity.uuid());
			LookupCache cached = cacheOf(compact);
			if (paintHypixel(gen, identity, compact, cached.dump, cached.soopyPlayer)) {
				logOpened(identity, "cache", started);
				itemsLoading = false;
				loadSkinAndRank(gen, identity, compact);
				return;
			}
			if (paint(gen, identity, cached.soopy, cached.soopyPlayer)) {
				logOpened(identity, "Soopy cache", started);
				loadBagsAfterPaint(gen, identity, compact, null);
				return;
			}

			JsonObject pv = SkyblockPvApi.profiles(client, identity.uuid());
			if (stale(gen)) {
				return;
			}
			if (paintHypixel(gen, identity, compact, pv, null)) {
				remember(compact, null, null, pv);
				logOpened(identity, "skyblock-pv API", started);
				SkyblockPetLore.request();
				loadSkinAndRank(gen, identity, compact);
				if (snapshot.profiles().stream().anyMatch(Profile::hasBags)) {
					itemsLoading = false;
				} else {
					loadBagsAfterPaint(gen, identity, compact, null);
				}
				return;
			}

			CompletableFuture<JsonObject> soopy = getJsonAsync(SOOPY_SKYBLOCK + compact);
			CompletableFuture<JsonObject> soopyPlayer = getJsonAsync(SOOPY_PLAYER + compact);
			JsonObject soopyJson = soopy.join();
			if (stale(gen)) {
				return;
			}
			JsonObject playerJson = soopyPlayer.getNow(null);
			if (paint(gen, identity, soopyJson, playerJson)) {
				remember(compact, soopyJson, playerJson, null);
				logOpened(identity, "Soopy", started);
				SkyblockPetLore.request();
				loadBagsAfterPaint(gen, identity, compact, soopyPlayer);
				return;
			}
			SkyblockPetLore.request();
			if (paint(gen, identity, cached.soopy, cached.soopyPlayer)) {
				logOpened(identity, "stale Soopy cache", started);
				loadBagsAfterPaint(gen, identity, compact, soopyPlayer);
				return;
			}
			Util.nonCriticalIoPool().execute(() -> applySkin(gen, identity));
			fillInventories(gen, identity, compact, soopyPlayer);
		} catch (Exception exception) {
			if (!stale(gen)) {
				fail(gen, exception.getMessage());
				Stray.LOGGER.warn("Profile viewer lookup failed", exception);
			}
		}
	}

	private static void logOpened(Resolved identity, String source, long started) {
		Stray.LOGGER.info("Profile viewer opened {} from {} in {}ms", identity.name(), source, System.currentTimeMillis() - started);
	}

	private static void loadBagsAfterPaint(int gen, Resolved identity, String compact, CompletableFuture<JsonObject> soopyPlayer) {
		Util.nonCriticalIoPool().execute(() -> applySkin(gen, identity));
		Util.nonCriticalIoPool().execute(() -> fillInventories(gen, identity, compact, soopyPlayer));
	}

	private static void loadSkinAndRank(int gen, Resolved identity, String compact) {
		Util.nonCriticalIoPool().execute(() -> applySkin(gen, identity));
		Util.nonCriticalIoPool().execute(() -> applyRank(gen, identity, compact));
	}

	/**
	 * The skyblock-pv response has no rank, so the coloured [RANK] name comes from Soopy's
	 * player endpoint afterwards (or from the tab list when they share the lobby).
	 */
	private static void applyRank(int gen, Resolved identity, String compact) {
		JsonObject player = getJson(SOOPY_PLAYER + compact);
		if (stale(gen)) {
			return;
		}
		Snapshot current = snapshot;
		if (!identity.uuid().equals(current.uuid())) {
			return;
		}
		String tagged = taggedName(identity.name(), player, current.current());
		if (!hasRank(tagged)) {
			String tab = tabName(identity.uuid());
			if (!tab.isBlank()) {
				tagged = withLevel(current.current(), tab);
			}
		}
		if (hasRank(tagged)) {
			snapshot = current.withTagged(tagged);
		}
	}

	private static boolean hasRank(String tagged) {
		return tagged.replaceFirst("^§8\\[§.\\d+§8\\]\\s*", "").indexOf('§') >= 0;
	}

	private static String tabName(UUID uuid) {
		Minecraft client = Minecraft.getInstance();
		if (client.getConnection() == null) {
			return "";
		}
		var info = client.getConnection().getPlayerInfo(uuid);
		if (info == null || info.getTabListDisplayName() == null) {
			return "";
		}
		String legacy = NickSteal.toLegacy(info.getTabListDisplayName());
		Matcher m = Pattern.compile("((?:§.)*\\[[A-Z+§0-9a-f]+\\](?:§.)*\\s*)?((?:§.)*" + Pattern.quote(info.getProfile().name()) + ")").matcher(legacy);
		return m.find() ? (m.group(1) == null ? "" : m.group(1)) + m.group(2) : "";
	}

	private static boolean paintHypixel(int gen, Resolved identity, String compact, JsonObject root, JsonObject soopyPlayer) {
		List<Profile> profiles = parseProfiles(root, identity.uuid(), null);
		if (profiles.isEmpty()) {
			return false;
		}
		ready(gen, identity, profiles, soopyPlayer);
		applyDump(gen, compact, root);
		return true;
	}

	private static boolean paint(int gen, Resolved identity, JsonObject soopy, JsonObject soopyPlayer) {
		List<Profile> profiles = parseProfiles(soopyAsProfiles(soopy), identity.uuid(), soopy);
		if (profiles.isEmpty()) {
			return false;
		}
		ready(gen, identity, profiles, soopyPlayer);
		return true;
	}

	private static JsonObject soopyAsProfiles(JsonObject soopy) {
		JsonObject data = object(soopy, "data");
		JsonObject map = object(data, "profiles");
		if (map == null || map.size() == 0) {
			return null;
		}
		String current = compact(string(object(data, "stats"), "currentProfileId"));
		JsonArray list = new JsonArray();
		for (String key : map.keySet()) {
			JsonObject src = object(map, key);
			if (src == null) {
				continue;
			}
			JsonObject profile = new JsonObject();
			profile.addProperty("profile_id", key);
			profile.addProperty("cute_name", string(src, "cute_name"));
			profile.addProperty("selected", compact(key).equals(current) || bool(src, "selected"));
			profile.addProperty("game_mode", Text.firstNonBlank(string(src, "game_mode"), string(src, "gameMode")));
			JsonObject banking = new JsonObject();
			banking.addProperty("balance", firstNonZero(num(object(src, "stats"), "bank_balance"), num(src, "bank_balance")));
			profile.add("banking", banking);
			JsonObject members = object(src, "members");
			if (members != null) {
				profile.add("members", members);
			}
			list.add(profile);
		}
		if (list.isEmpty()) {
			return null;
		}
		JsonObject root = new JsonObject();
		root.addProperty("success", true);
		root.add("profiles", list);
		return root;
	}

	private static CompletableFuture<JsonObject> profileDump(String compact) {
		return getJsonAsync(HYPIXEL_DUMP + compact, Duration.ofSeconds(20)).thenApply(root -> isHypixelProfiles(root) ? root : null);
	}

	private static boolean isHypixelProfiles(JsonObject root) {
		return array(root, "profiles") != null;
	}

	private static void fillInventories(int gen, Resolved identity, String compact, CompletableFuture<JsonObject> soopyPlayer) {
		try {
			JsonObject root = profileDump(compact).join();
			remember(compact, null, soopyPlayer == null ? null : soopyPlayer.getNow(null), root);
			if (stale(gen)) {
				return;
			}
			if (root == null) {
				failLoading(gen, "profile lookup failed");
				return;
			}
			Snapshot current = snapshot;
			if (status == Status.LOADING || current.profiles().isEmpty() || !identity.uuid().equals(current.uuid())) {
				List<Profile> profiles = parseProfiles(root, identity.uuid(), null);
				if (profiles.isEmpty()) {
					failLoading(gen, "no Skyblock profile");
					return;
				}
				ready(gen, identity, profiles, soopyPlayer == null ? null : soopyPlayer.getNow(null));
			}
			applyDump(gen, compact, root);
		} catch (Exception exception) {
			if (!stale(gen)) {
				Stray.LOGGER.warn("Profile viewer inventory lookup failed", exception);
				failLoading(gen, exception.getMessage());
			}
		} finally {
			if (!stale(gen)) {
				itemsLoading = false;
			}
		}
	}

	/** Shows the error unless a profile is already on screen. */
	private static void failLoading(int gen, String message) {
		if (status == Status.LOADING) {
			fail(gen, message);
		}
	}

	private static void applyDump(int gen, String compact, JsonObject root) {
		Snapshot current = snapshot;
		if (stale(gen) || current.profiles().isEmpty()) {
			return;
		}
		boolean hadBags = false;
		List<Profile> next = new ArrayList<>();
		for (Profile profile : current.profiles()) {
			Profile filled = applyStorage(profile, dumpMember(root, profile.id(), compact));
			hadBags |= filled.hasBags();
			next.add(filled);
		}
		if (stale(gen)) {
			return;
		}
		snapshot = current.withProfiles(next);
		if (!hadBags) {
			Stray.LOGGER.info("Profile viewer inventory dump had no bags for {}", compact);
		}
		Util.nonCriticalIoPool().execute(() -> applySkyhelper(gen, compact, root));
	}

	private static LookupCache cacheOf(String compact) {
		LookupCache cached = LOOKUPS.getOrDefault(compact, LookupCache.NONE);
		return System.currentTimeMillis() - cached.at > CACHE_TTL_MS ? LookupCache.NONE : cached;
	}

	private static void remember(String compact, JsonObject soopy, JsonObject soopyPlayer, JsonObject dump) {
		LookupCache prev = LOOKUPS.getOrDefault(compact, LookupCache.NONE);
		LOOKUPS.put(compact, new LookupCache(
			firstOf(soopy, prev.soopy),
			firstOf(soopyPlayer, prev.soopyPlayer),
			firstOf(dump, prev.dump),
			System.currentTimeMillis()
		));
	}

	private record LookupCache(JsonObject soopy, JsonObject soopyPlayer, JsonObject dump, long at) {
		static final LookupCache NONE = new LookupCache(null, null, null, 0L);
	}

	private static JsonObject dumpMember(JsonObject root, String profileId, String compact) {
		for (JsonObject profile : dumpProfiles(root, profileId)) {
			JsonObject member = memberIn(profile, compact);
			if (member != null) {
				return member;
			}
		}
		return null;
	}

	/** The profiles with this id, all of them without an id. */
	private static List<JsonObject> dumpProfiles(JsonObject root, String profileId) {
		String want = compact(profileId);
		List<JsonObject> profiles = objects(array(root, "profiles"));
		profiles.removeIf(profile -> !want.isBlank() && !want.equals(compact(string(profile, "profile_id"))));
		return profiles;
	}

	private static Profile applyStorage(Profile profile, JsonObject member) {
		if (member == null) {
			return profile;
		}
		JsonObject inventory = object(member, "inventory");
		Bag inv = parseBag("Inventory", first(inventory, member, "inv_contents"), 9, 36);
		Bag armor = parseBag("Armor", first(inventory, member, "inv_armor"), 1, 4);
		List<Bag> ender = parseEnder(inventory, member);
		List<Bag> backpacks = parseBackpacks(inventory, member);
		Extras extras = parseExtras(inventory, member);
		if (inv.vacant() && armor.vacant() && ender.isEmpty() && backpacks.isEmpty() && extras.vacant()) {
			return profile;
		}
		return profile.with(profile.itemWorth(), profile.networth(), inv, armor, ender, backpacks, extras.vacant() ? profile.extras() : extras);
	}

	private static void ready(int gen, Resolved resolved, List<Profile> profiles, JsonObject soopyPlayer) {
		if (stale(gen)) {
			return;
		}
		int selected = selectedIndex(profiles);
		Snapshot current = snapshot;
		if (resolved.uuid().equals(current.uuid())) {
			selected = indexOf(profiles, current.current().id(), selected);
		}
		snapshot = new Snapshot(
			resolved.name(),
			resolved.uuid(),
			List.copyOf(profiles),
			selected,
			taggedName(resolved.name(), soopyPlayer, profiles.get(selected)),
			resolved.skinValue(),
			resolved.skinSignature()
		);
		error = "";
		status = Status.READY;
		query = resolved.name();
	}

	private static int selectedIndex(List<Profile> profiles) {
		for (int i = 0; i < profiles.size(); i++) {
			if (profiles.get(i).selected()) {
				return i;
			}
		}
		return 0;
	}

	private static Resolved resolveIdentity(String name, Minecraft client) {
		UUID local = uuidOf(client);
		String localName = localName(client);
		if (local != null && (name.isBlank() || name.equalsIgnoreCase(localName))) {
			return new Resolved(localName.isBlank() ? name : localName, local, "", "");
		}
		String key = name.toLowerCase(Locale.ROOT);
		Resolved cached = NAMES.get(key);
		if (cached != null) {
			return cached;
		}
		CompletableFuture<JsonObject> playerdb = getJsonAsync(PLAYERDB + encode(name));
		CompletableFuture<JsonObject> mojang = getJsonAsync(MOJANG + encode(name));
		CompletableFuture<JsonObject> ashcon = getJsonAsync(ASHCON + encode(name));
		Resolved resolved = null;
		boolean done = false;
		while (resolved == null && !done) {
			CompletableFuture.anyOf(playerdb, mojang, ashcon).join();
			done = playerdb.isDone() && mojang.isDone() && ashcon.isDone();
			resolved = firstOf(fromPlayerDb(playerdb.getNow(null), name), fromMojang(mojang.getNow(null), name), fromAshcon(ashcon.getNow(null), name));
		}
		if (resolved != null) {
			NAMES.put(key, resolved);
			NAMES.put(resolved.name().toLowerCase(Locale.ROOT), resolved);
		}
		return resolved;
	}

	private static Resolved fromPlayerDb(JsonObject root, String name) {
		JsonObject player = object(object(root, "data"), "player");
		String[] textures = texturesOf(array(player, "properties"));
		return resolved(firstOf(uuidOf(string(player, "raw_id")), uuidOf(string(player, "id"))), string(player, "username"), name, textures[0], textures[1]);
	}

	private static Resolved fromMojang(JsonObject mojang, String name) {
		return resolved(uuidOf(string(mojang, "id")), string(mojang, "name"), name, "", "");
	}

	private static Resolved fromAshcon(JsonObject ashcon, String name) {
		JsonObject raw = object(object(ashcon, "textures"), "raw");
		return resolved(uuidOf(string(ashcon, "uuid")), string(ashcon, "username"), name, string(raw, "value"), string(raw, "signature"));
	}

	private static Resolved resolved(UUID uuid, String found, String typed, String skinValue, String skinSignature) {
		return uuid == null ? null : new Resolved(found.isBlank() ? typed : found, uuid, skinValue, skinSignature);
	}

	private static Resolved withSkin(Resolved resolved) {
		if (!resolved.skinValue().isBlank()) {
			return resolved;
		}
		CompletableFuture<JsonObject> ashconFuture = getJsonAsync(ASHCON + encode(resolved.name()));
		CompletableFuture<JsonObject> sessionFuture = getJsonAsync(SESSION + compact(resolved.uuid()) + "?unsigned=false");
		JsonObject textures = object(object(ashconFuture.join(), "textures"), "raw");
		JsonArray session = array(sessionFuture.join(), "properties");
		String value = string(textures, "value");
		String[] skin = value.isBlank() ? texturesOf(session) : new String[] {value, string(textures, "signature")};
		return new Resolved(resolved.name(), resolved.uuid(), skin[0], skin[1]);
	}

	private static String[] texturesOf(JsonArray properties) {
		for (JsonObject property : objects(properties)) {
			if ("textures".equalsIgnoreCase(string(property, "name"))) {
				return new String[] {string(property, "value"), string(property, "signature")};
			}
		}
		return new String[] {"", ""};
	}

	private static void applySkin(int gen, Resolved identity) {
		Resolved skinned = withSkin(identity);
		if (skinned.skinValue().isBlank()) {
			return;
		}
		NAMES.put(skinned.name().toLowerCase(Locale.ROOT), skinned);
		if (stale(gen)) {
			return;
		}
		Snapshot current = snapshot;
		if (skinned.uuid().equals(current.uuid()) && !skinned.skinValue().equals(current.skinValue())) {
			snapshot = current.withSkin(skinned.skinValue(), skinned.skinSignature());
		}
	}

	private static JsonObject getJson(String url) {
		return getJsonAsync(url).join();
	}

	private static CompletableFuture<JsonObject> getJsonAsync(String url) {
		return getJsonAsync(url, Duration.ofSeconds(8));
	}

	private static CompletableFuture<JsonObject> getJsonAsync(String url, Duration timeout) {
		try {
			HttpRequest request = HttpRequest.newBuilder(URI.create(url))
				.timeout(timeout)
				.header("User-Agent", "Stray/" + Stray.MOD_ID)
				.build();
			return SkyblockPvApi.HTTP.sendAsync(request, HttpResponse.BodyHandlers.ofString())
				.thenApply(response -> response.statusCode() / 100 == 2 && JsonParser.parseString(response.body()) instanceof JsonObject root ? root : null)
				.exceptionally(ignored -> null);
		} catch (Exception ignored) {
			return CompletableFuture.completedFuture(null);
		}
	}

	private static List<Profile> parseProfiles(JsonObject root, UUID uuid, JsonObject soopy) {
		List<Profile> out = new ArrayList<>();
		String compact = compact(uuid);
		for (JsonObject profile : objects(array(root, "profiles"))) {
			JsonObject member = memberIn(profile, compact);
			if (member != null) {
				out.add(parseMember(profile, member, compact, soopy));
			}
		}
		return out;
	}

	private static Profile parseMember(JsonObject profile, JsonObject member, String compact, JsonObject soopy) {
		String id = string(profile, "profile_id");
		JsonObject soopyMember = soopyMember(soopy, id, string(profile, "cute_name"), compact);
		JsonObject soopySkills = object(object(soopyMember, "skills"), "levels");
		JsonObject experience = object(object(member, "player_data"), "experience");
		List<Skill> skills = new ArrayList<>();
		float average = 0f;
		for (String name : CORE_SKILLS) {
			Skill skill = skill(name, SKILLS_TO_60.contains(name) ? 60 : 50, SKILL_XP, Overflow.SKILL, experience, member, soopySkills);
			skills.add(skill);
			average += Math.min(skill.level(), skill.cap());
		}
		average /= CORE_SKILLS.size();
		skills.add(skill("Runecrafting", 25, RUNE_XP, Overflow.NONE, experience, member, soopySkills));
		skills.add(skill("Social", 25, SOCIAL_XP, Overflow.NONE, experience, member, soopySkills));

		JsonObject currencies = object(member, "currencies");
		JsonObject profileMember = object(member, "profile");
		double purse = firstNonZero(num(currencies, "coin_purse"), num(member, "coin_purse"));
		double bank = num(object(profile, "banking"), "balance")
			+ firstNonZero(num(profileMember, "bank_account"), num(currencies, "personal_bank"));

		double sbXp = num(object(member, "leveling"), "experience");
		int sbLevel = (int) Math.floor(sbXp / 100d);
		float sbProgress = (float) ((sbXp % 100d) / 100d);

		int souls = (int) firstNonZero((int) num(object(member, "fairy_soul"), "total_collected"), num(member, "fairy_souls_collected"));
		long firstJoin = (long) firstNonZero((long) num(profileMember, "first_join"), (long) num(member, "first_join"), num(profile, "created_at"));
		long expiry = (long) firstNonZero((long) num(profileMember, "cookie_buff_expiry"), num(currencies, "cookie_buff_expiry"));
		if (expiry > 0L && expiry < 10_000_000_000L) {
			expiry *= 1000L;
		}
		boolean cookie = bool(currencies, "cookie_buff_active") || bool(profileMember, "cookie_buff_active")
			|| expiry > System.currentTimeMillis();
		JsonObject stats = firstOf(object(member, "player_stats"), object(member, "stats"));
		long kills = statCount(stats, "kills");
		long deaths = statCount(stats, "deaths");

		Dungeon dungeons = parseDungeons(member, soopyMember);
		List<Slayer> slayers = parseSlayers(member, soopyMember);
		Mining mining = parseMining(member, soopyMember);
		Map<String, Crop> crops = parseCrops(member);
		if (!id.isBlank()) {
			GardenFishing.parse(id, member);
			AttributeShards.parse(id, member);
			KuudraData.parse(id, member);
		}
		List<Pet> pets = parsePets(member);
		JsonObject inventory = object(member, "inventory");
		Bag inv = parseBag("Inventory", first(inventory, member, "inv_contents"), 9, 36);
		Bag armor = parseBag("Armor", first(inventory, member, "inv_armor"), 1, 4);
		Extras extras = parseExtras(inventory, member);
		List<Bag> ender = parseEnder(inventory, member);
		List<Bag> backpacks = parseBackpacks(inventory, member);
		List<Collection> collections = parseCollections(member);

		String cute = string(profile, "cute_name");
		double soopyLevel = num(soopyMember, "sbLvl");
		if (sbLevel <= 0 && soopyLevel > 0d) {
			sbLevel = (int) Math.floor(soopyLevel);
			sbProgress = (float) (soopyLevel - sbLevel);
		}
		List<Bag> bags = new ArrayList<>(List.of(inv, armor, extras.equipment(), extras.wardrobe(), extras.accessories(), extras.vault(),
			extras.quiver(), extras.potions(), extras.fishing(), extras.equipmentWardrobe()));
		bags.addAll(extras.other());
		bags.addAll(ender);
		bags.addAll(backpacks);
		double items = 0d;
		for (Bag bag : bags) {
			items += bagWorth(bag);
		}
		items += sackWorth(member, inventory);
		items += essenceWorth(currencies);
		for (Pet pet : pets) {
			items += priceOf(pet.type() + ";" + Utils.petTierIndex(pet.tier()));
		}
		double net = purse + bank + items;
		double helper = skyhelperNetworth(soopyMember);
		if (helper > 0d) {
			double helperNet = helper + (skyhelperHasCoins(soopyMember) ? 0d : purse + bank);
			if (helperNet > net) {
				items = Math.max(0d, helperNet - purse - bank);
				net = helperNet;
			}
		}
		return new Profile(
			id,
			cute.isBlank() ? id : cute,
			Text.firstNonBlank(string(profile, "game_mode"), "normal"),
			bool(profile, "selected"),
			purse,
			bank,
			items,
			net,
			sbLevel,
			sbProgress,
			average,
			souls,
			firstJoin,
			cookie,
			kills,
			deaths,
			List.copyOf(skills),
			List.copyOf(slayers),
			dungeons,
			mining,
			crops,
			List.copyOf(pets),
			inv,
			armor,
			List.copyOf(ender),
			List.copyOf(backpacks),
			List.copyOf(collections),
			extras
		);
	}

	private static final Set<String> KNOWN_BAGS = Set.of(
		"inv_contents", "inv_armor", "equipment_contents", "wardrobe_contents", "talisman_bag", "accessory_bag",
		"personal_vault_contents", "personal_vault", "quiver", "potion_bag", "fishing_bag", "ender_chest_contents",
		"enderchest_contents", "ender_chest", "enderchest", "backpack_contents", "backpacks", "backpack_icons",
		"bag_contents", "sacks_counts", "wardrobe_equipped_slot", "equipment_wardrobe_contents", "equipment_wardrobe",
		"sacks_bag", "candy_inventory_contents", "carnival_mask_inventory_contents"
	);

	private static Extras parseExtras(JsonObject inventory, JsonObject member) {
		Bag equipment = parseBag("Equipment", first(inventory, member, "equipment_contents"), 1, 4);
		Bag wardrobe = parseBag("Wardrobe", first(inventory, member, "wardrobe_contents"), 9, 36);
		int wardrobeSlot = first(inventory, member, "wardrobe_equipped_slot") instanceof JsonPrimitive equipped ? intOf(equipped) : -1;
		Bag equipmentWardrobe = firstBag("Equipment Wardrobe", 36,
			first(inventory, member, "equipment_wardrobe_contents"), first(inventory, member, "equipment_wardrobe"));
		Bag accessories = firstBag("Accessories", 45, bagOf(inventory, member, "talisman_bag"), bagOf(inventory, member, "accessory_bag"),
			first(inventory, member, "talisman_bag"), first(inventory, member, "accessory_bag"));
		Bag vault = firstBag("Vault", 36, first(inventory, member, "personal_vault_contents"), first(inventory, member, "personal_vault"));
		Bag quiver = parseBag("Quiver", bagOf(inventory, member, "quiver"), 9, 36);
		Bag potions = parseBag("Potions", bagOf(inventory, member, "potion_bag"), 9, 36);
		Bag fishing = parseBag("Fishing", bagOf(inventory, member, "fishing_bag"), 9, 36);
		List<Bag> other = new ArrayList<>();
		otherBags(inventory, other);
		otherBags(object(inventory, "bag_contents"), other);
		// Hypixel moved the wardrobe into member.loadout: armor and equipment sets keyed by id,
		// each piece its own NBT blob, with the worn set in equipped_set.
		JsonObject loadout = object(member, "loadout");
		JsonObject armorSets = object(loadout, "armor");
		if (armorSets != null) {
			Bag sets = setBag("Wardrobe", armorSets, "HELMET", "CHESTPLATE", "LEGGINGS", "BOOTS");
			if (!sets.vacant()) {
				wardrobe = sets;
			}
			int on = intOf(armorSets.get("equipped_set"));
			if (on > 0) {
				wardrobeSlot = on;
			}
		}
		int equipmentSlot = -1;
		JsonObject equipSets = object(loadout, "equipment");
		if (equipSets != null) {
			Bag sets = setBag("Equipment Wardrobe", equipSets, "EQUIPMENT_SLOT_1", "EQUIPMENT_SLOT_2", "EQUIPMENT_SLOT_3", "EQUIPMENT_SLOT_4");
			if (!sets.vacant()) {
				equipmentWardrobe = sets;
			}
			equipmentSlot = intOf(equipSets.get("equipped_set"));
		}
		JsonObject storage = object(member, "accessory_bag_storage");
		int magicalPower = storage == null ? 0 : intOf(storage.get("highest_magical_power"));
		if (magicalPower <= 0) {
			magicalPower = estimateMagicalPower(accessories);
		}
		return new Extras(equipment, wardrobe, wardrobeSlot, equipmentWardrobe, accessories, vault, quiver, potions, fishing,
			List.copyOf(other), equipmentSlot, magicalPower, string(storage, "selected_power"), parseLoadouts(object(loadout, "loadouts")));
	}

	private static List<Loadout> parseLoadouts(JsonObject saved) {
		List<Loadout> out = new ArrayList<>();
		for (String key : saved == null ? Set.<String>of() : saved.keySet()) {
			if (!(saved.get(key) instanceof JsonObject one)) {
				continue;
			}
			Loadout loadout = new Loadout(intOf(one.get("id")), string(one, "name"), intOf(one.get("armor_set_id")), intOf(one.get("equipment_set_id")),
				string(one, "pet"), string(one, "power_stone"), intOf(one.get("tuning_points_slot")),
				intOf(one.get("mining_core_selected_slot")), intOf(one.get("foraging_core_selected_slot")));
			if (!loadout.vacant()) {
				out.add(loadout);
			}
		}
		out.sort(Comparator.comparingInt(Loadout::id));
		return List.copyOf(out);
	}

	/** The first of these bags with something in it, else the last one. */
	private static Bag firstBag(String name, int size, JsonElement... elements) {
		Bag bag = null;
		for (JsonElement element : elements) {
			bag = parseBag(name, element, 9, size);
			if (!bag.vacant()) {
				break;
			}
		}
		return bag;
	}

	/** The whole number, -1 when missing or not one. */
	private static int intOf(JsonElement value) {
		try {
			return value == null ? -1 : value.getAsInt();
		} catch (RuntimeException e) {
			return -1;
		}
	}

	/**
	 * Lays numbered sets out like the in-game wardrobe: 9 sets per page, one column
	 * per set, one row per piece ({@code page * 36 + row * 9 + column}).
	 */
	private static Bag setBag(String name, JsonObject sets, String... pieces) {
		int max = 0;
		Map<Integer, JsonObject> byId = new HashMap<>();
		for (String key : sets.keySet()) {
			JsonObject set = object(sets, key);
			if (set == null) {
				continue;
			}
			int id = intOf(set.get("id"));
			if (id <= 0) {
				try {
					id = Integer.parseInt(key.replaceAll("\\D", ""));
				} catch (NumberFormatException e) {
					continue;
				}
			}
			if (id > 0) {
				byId.put(id, set);
				max = Math.max(max, id);
			}
		}
		int pages = Math.max(1, (max + 8) / 9);
		List<SlotItem> slots = new ArrayList<>(Bag.empty(name, 9, pages * 36).slots());
		for (Map.Entry<Integer, JsonObject> entry : byId.entrySet()) {
			int s = entry.getKey() - 1;
			int page = s / 9;
			int col = s % 9;
			for (int row = 0; row < pieces.length; row++) {
				for (SlotItem item : parseBag(name, entry.getValue().get(pieces[row]), 1, 1).slots()) {
					if (!item.empty()) {
						int index = page * 36 + row * 9 + col;
						slots.set(index, item.at(index));
						break;
					}
				}
			}
		}
		return new Bag(name, 9, List.copyOf(slots));
	}

	/** Fallback when the API has no stored total: unique accessories by rarity, Hegemony counted twice. */
	private static int estimateMagicalPower(Bag accessories) {
		Map<String, Integer> best = new HashMap<>();
		for (SlotItem item : accessories.slots()) {
			int mp = rarityPower(item.lore());
			String id = item.id().toUpperCase(Locale.ROOT);
			best.merge(id.replaceAll("_(RING|ARTIFACT|RELIC|TALISMAN)$", ""), id.contains("HEGEMONY") ? mp * 2 : mp, Math::max);
		}
		return best.values().stream().mapToInt(Integer::intValue).sum();
	}

	/** What the lore's last line can say, longer names before the ones they contain, and the magical power of each. */
	private static final String[] RARITIES = {"VERY SPECIAL", "SPECIAL", "MYTHIC", "LEGENDARY", "EPIC", "UNCOMMON", "RARE", "COMMON"};
	private static final int[] RARITY_POWER = {5, 3, 22, 16, 12, 5, 8, 3};

	private static int rarityPower(List<String> lore) {
		for (String text : lore.reversed()) {
			String line = Text.strip(text).toUpperCase(Locale.ROOT);
			if (line.isBlank()) {
				continue;
			}
			for (int i = 0; i < RARITIES.length; i++) {
				if (line.contains(RARITIES[i])) {
					return RARITY_POWER[i];
				}
			}
			return 0;
		}
		return 0;
	}

	/** Any other item bag Hypixel adds to the inventory object, shown under its own name. */
	private static void otherBags(JsonObject container, List<Bag> out) {
		if (container == null) {
			return;
		}
		for (String key : container.keySet()) {
			String k = key.toLowerCase(Locale.ROOT);
			if (KNOWN_BAGS.contains(k) || k.endsWith("_data") && KNOWN_BAGS.contains(k.substring(0, k.length() - 5))) {
				continue;
			}
			JsonObject element = object(container, key);
			if (element == null || !element.has("data")) {
				continue;
			}
			try {
				String name = ItemValue.title(key.replaceAll("(?i)_(contents|data|bag)$", "").replaceAll("\\s", "_"));
				Bag bag = parseBag(name.isEmpty() ? key : name, element, 9, 9);
				if (!bag.vacant()) {
					out.add(bag);
				}
			} catch (RuntimeException ignored) {
			}
		}
	}

	private static Dungeon parseDungeons(JsonObject member, JsonObject soopy) {
		JsonObject dungeons = object(member, "dungeons");
		JsonObject types = object(dungeons, "dungeon_types");
		JsonObject cata = object(types, "catacombs");
		JsonObject master = object(types, "master_catacombs");
		JsonObject soopyDungeons = object(soopy, "dungeons");
		double xp = firstPositive(num(cata, "experience"), num(soopyDungeons, "catacombs_xp"));
		Skill level = dungeonFrom("Catacombs", xp, soopyDungeons);
		JsonObject stats = object(member, "player_stats");
		int secrets = (int) firstNonZero((int) num(dungeons, "secrets"), (int) num(object(stats, "dungeons"), "secrets_found"), num(stats, "secrets_found"));
		JsonObject classes = object(dungeons, "player_classes");
		List<Skill> out = new ArrayList<>();
		for (String name : new String[] {"Healer", "Mage", "Berserk", "Archer", "Tank"}) {
			out.add(dungeonFrom(name, num(object(classes, name.toLowerCase(Locale.ROOT)), "experience"), null));
		}
		String selected = pretty(string(dungeons, "selected_dungeon_class"));
		List<Floor> normal = parseFloors(cata, false);
		List<Floor> masterFloors = parseFloors(master, true);
		int runs = sumFloors(normal) + sumFloors(masterFloors);
		if (runs == 0) {
			runs = sumKeyed(object(cata, "times_played")) + sumKeyed(object(master, "times_played"));
		}
		JsonObject perks = object(object(member, "player_data"), "perks");
		Map<String, Integer> classPerks = Map.of(
			"Healer", (int) num(perks, "heart_of_gold"),
			"Mage", (int) num(perks, "cold_efficiency"),
			"Berserk", (int) num(perks, "unbridled_rage"),
			"Archer", (int) num(perks, "toxophilite"),
			"Tank", (int) num(perks, "diamond_in_the_rough"));
		return new Dungeon(level.level(), level.progress(), secrets, List.copyOf(out), selected, runs, List.copyOf(normal), List.copyOf(masterFloors), xp, classPerks);
	}

	private static List<Floor> parseFloors(JsonObject type, boolean master) {
		List<Floor> out = new ArrayList<>();
		JsonObject completions = firstOf(object(type, "tier_completions"), object(type, "milestone_completions"));
		JsonObject bestS = object(type, "fastest_time_s");
		JsonObject bestSPlus = object(type, "fastest_time_s_plus");
		for (int i = master ? 1 : 0; i <= 7; i++) {
			String name = i == 0 ? "E" : (master ? "M" : "F") + i;
			out.add(new Floor(name, keyedInt(completions, i), keyedInt(bestS, i), keyedInt(bestSPlus, i)));
		}
		return out;
	}

	private static int sumFloors(List<Floor> floors) {
		return floors.stream().mapToInt(Floor::completions).sum();
	}

	private static int sumKeyed(JsonObject object) {
		return object == null ? 0 : object.keySet().stream().mapToInt(key -> (int) num(object, key)).sum();
	}

	private static int keyedInt(JsonObject object, int key) {
		return (int) num(object, object != null && object.has(String.valueOf(key)) ? String.valueOf(key) : key + ".0");
	}

	private static List<Slayer> parseSlayers(JsonObject member, JsonObject soopy) {
		JsonObject slayer = object(member, "slayer");
		JsonObject bosses = firstOf(object(slayer, "slayer_bosses"), object(member, "slayer_bosses"), slayer);
		JsonObject soopySlayer = object(soopy, "slayer");
		List<Slayer> out = new ArrayList<>();
		for (String name : new String[] {"Zombie", "Spider", "Wolf", "Enderman", "Blaze", "Vampire"}) {
			String key = name.toLowerCase(Locale.ROOT);
			out.add(slayer(name, object(bosses, key), object(soopySlayer, key)));
		}
		return out;
	}

	private static Mining parseMining(JsonObject member, JsonObject extra) {
		JsonObject tree = firstSkillTree(member, extra);
		JsonObject core = firstOf(bestCore(miningCore(member), miningCore(extra)), object(extra, "mining_core"));
		JsonObject nodes = miningNodes(tree);
		if (!hasPerkLevels(nodes)) {
			nodes = nodesOf(core);
		}
		double xp = miningXp(tree, core, extra);
		List<Perk> perks = parsePerks(nodes);
		if (core == null && perks.isEmpty() && xp <= 0d) {
			return Mining.empty();
		}
		int fromXp = xp > 0d ? skillFrom("HOTM", xp, HOTM_XP, 10).level() : 0;
		int listed = (int) num(object(extra, "hotm_level"), "level");
		int hotm = fromXp > 0 ? fromXp : Math.max(listed, Math.max(hotmFromPerks(perks), inferHotm(core)));
		if (hotm == 0 && (bool(core, "received_free_tier") || !perks.isEmpty())) {
			hotm = 1;
		}
		List<Tree> trees = new ArrayList<>();
		int inUse = 0;
		JsonObject saved = object(tree, "nodes");
		for (int slot = 1; saved != null && slot <= 9; slot++) {
			String key = slot == 1 ? "mining" : "mining_" + slot;
			JsonObject map = object(saved, key);
			if (!hasPerkLevels(map)) {
				continue;
			}
			if (map == nodes) {
				inUse = trees.size();
			}
			String name = string(object(tree, key), "custom_name");
			trees.add(new Tree(name.isBlank() ? "Tree " + slot : name, parsePerks(map)));
		}
		return new Mining(hotm, powder(core, "mithril"), powder(core, "gemstone"), powder(core, "glacite"), perks, List.copyOf(trees), inUse);
	}

	private static JsonObject firstSkillTree(JsonObject member, JsonObject extra) {
		JsonObject tree = skillTree(member);
		return hasPerkLevels(miningNodes(tree)) || num(object(tree, "experience"), "mining") > 0d ? tree : skillTree(extra);
	}

	private static JsonObject skillTree(JsonObject member) {
		return firstOf(object(member, "skill_tree"), object(object(member, "player_data"), "skill_tree"));
	}

	private static JsonObject miningNodes(JsonObject tree) {
		JsonObject nodes = object(tree, "nodes");
		if (nodes == null) {
			return null;
		}
		int slot = (int) num(object(tree, "selected_skill_tree_slot"), "mining");
		String key = slot <= 1 ? "mining" : "mining_" + slot;
		JsonObject selected = object(nodes, key);
		if (hasPerkLevels(selected)) {
			return selected;
		}
		JsonObject best = object(nodes, "mining");
		long bestCount = perkCount(best);
		for (String name : nodes.keySet()) {
			JsonObject map = object(nodes, name);
			long count = perkCount(map);
			if (name.startsWith("mining") && count > bestCount) {
				best = map;
				bestCount = count;
			}
		}
		return best;
	}

	private static double miningXp(JsonObject tree, JsonObject core, JsonObject extra) {
		double xp = num(object(tree, "experience"), "mining");
		return xp > 0d ? xp : firstNonZero(num(core, "experience"), num(core, "hotm_experience"), num(object(core, "hotm"), "experience"),
			num(object(extra, "hotm_level"), "totalExp"));
	}

	private static boolean hasPerkLevels(JsonObject nodes) {
		return perkCount(nodes) > 0;
	}

	private static long perkCount(JsonObject nodes) {
		return nodes == null ? 0 : nodes.keySet().stream().filter(key -> !key.startsWith("toggle") && nodeLevel(nodes, key) > 0).count();
	}

	private static JsonObject nodesOf(JsonObject core) {
		return firstOf(object(core, "nodes"), object(core, "perks"), object(object(core, "hotm"), "nodes"));
	}

	private static JsonObject bestCore(JsonObject primary, JsonObject extra) {
		if (!validMining(primary)) {
			return validMining(extra) ? extra : primary;
		}
		if (!validMining(extra)) {
			return primary;
		}
		return coreScore(extra) > coreScore(primary) ? extra : primary;
	}

	private static long coreScore(JsonObject core) {
		return powder(core, "mithril") + powder(core, "gemstone") + powder(core, "glacite") + (nodesOf(core) != null ? 1_000_000_000L : 0L);
	}

	private static int inferHotm(JsonObject core) {
		long mithril = powder(core, "mithril");
		long glacite = powder(core, "glacite");
		long mithrilSpent = (long) num(core, "powder_spent_mithril");
		long glaciteSpent = (long) num(core, "powder_spent_glacite");
		if (glaciteSpent >= 50_000L || glacite >= 1_000_000L) {
			return 10;
		}
		if (glacite > 0L || glaciteSpent > 0L) {
			return 7;
		}
		if (mithrilSpent >= 50_000L) {
			return 5;
		}
		if (mithrilSpent >= 3_000L || mithril >= 12_000L) {
			return 3;
		}
		return bool(core, "received_free_tier") || mithril > 0L || mithrilSpent > 0L ? 1 : 0;
	}

	private static JsonObject miningCore(JsonObject member) {
		JsonObject data = object(member, "player_data");
		for (String key : new String[] {"mining_core", "hotm"}) {
			for (JsonObject parent : new JsonObject[] {member, data}) {
				if (validMining(object(parent, key))) {
					return object(parent, key);
				}
			}
		}
		return findMining(member, 0);
	}

	private static boolean validMining(JsonObject object) {
		return object != null && (object.has("experience") || object.has("nodes") || object.has("perks")
			|| object.has("powder_mithril") || object.has("powder") || object.has("hotm_experience"));
	}

	private static JsonObject findMining(JsonObject object, int depth) {
		if (object == null || depth > 2) {
			return null;
		}
		for (String key : object.keySet()) {
			JsonObject child = object(object, key);
			if (validMining(child) && ("mining_core".equals(key) || "hotm".equals(key) || child.has("nodes") || child.has("powder_mithril"))) {
				return child;
			}
		}
		for (String key : object.keySet()) {
			JsonObject found = findMining(object(object, key), depth + 1);
			if (found != null) {
				return found;
			}
		}
		return null;
	}

	private static long powder(JsonObject core, String kind) {
		// All powder ever earned: what the tree has spent is part of it, not on top.
		JsonObject nested = object(object(core, "powder"), kind);
		return (long) firstPositive((long) num(core, "powder_" + kind), (long) num(core, "powder_" + kind + "_total"),
			(long) (num(nested, "available") + num(nested, "spent")), num(nested, "total"));
	}

	private static int hotmFromPerks(List<Perk> perks) {
		return perks.stream().mapToInt(perk -> HOTM_TIER.getOrDefault(perk.id(), 0)).max().orElse(0);
	}

	private static List<Perk> parsePerks(JsonObject nodes) {
		List<Perk> out = new ArrayList<>();
		if (nodes == null) {
			return out;
		}
		for (String key : nodes.keySet()) {
			int level = nodeLevel(nodes, key);
			if (level > 0 && !key.startsWith("toggle") && !key.endsWith("_toggle")) {
				out.add(new Perk(normPerk(key), level));
			}
		}
		return List.copyOf(out);
	}

	private static int nodeLevel(JsonObject nodes, String key) {
		return nodes.get(key) instanceof JsonPrimitive value && value.isBoolean() ? (value.getAsBoolean() ? 1 : 0) : (int) num(nodes, key);
	}

	/** Harvests by crop, under the names of {@link GardenFishing#CROPS}. */
	private static Map<String, Crop> parseCrops(JsonObject member) {
		JsonObject garden = firstOf(object(member, "garden_player_data"), object(member, "garden"));
		JsonObject resources = firstOf(object(garden, "crops"), object(garden, "resources_collected"));
		return Map.of(
			"Wheat", crop(CROP_WHEAT, resources, "wheat", "WHEAT"),
			"Carrot", crop(CROP_CARROT, resources, "carrot", "CARROT_ITEM", "CARROT"),
			"Potato", crop(CROP_CARROT, resources, "potato", "POTATO_ITEM", "POTATO"),
			"Pumpkin", crop(CROP_WHEAT, resources, "pumpkin", "PUMPKIN"),
			"Melon", crop(CROP_MELON, resources, "melon", "MELON", "MELON_SLICE"),
			"Mushroom", crop(CROP_WHEAT, resources, "mushroom", "MUSHROOM_COLLECTION", "MUSHROOM"),
			"Cocoa Beans", crop(CROP_WART, resources, "cocoaBeans", "cocoa_beans", "INK_SACK:3", "COCOA"),
			"Cactus", crop(CROP_CANE, resources, "cactus", "CACTUS"),
			"Sugar Cane", crop(CROP_CANE, resources, "sugarCane", "sugar_cane", "SUGAR_CANE"),
			"Nether Wart", crop(CROP_WART, resources, "netherWart", "nether_wart", "NETHER_STALK", "NETHER_WART")
		);
	}

	private static Crop crop(long[] table, JsonObject resources, String... keys) {
		long amount = 0L;
		for (String key : keys) {
			double found = firstNonZero(num(resources, key), num(resources, key.toUpperCase(Locale.ROOT)), num(resources, key.toLowerCase(Locale.ROOT)));
			if (found > 0d) {
				amount = (long) found;
				break;
			}
		}
		return new Crop(amount, skillFrom("Crop", amount, table, table.length - 1).level());
	}

	/** Running totals of a crop's 46 milestones; the last of these steps goes on to the end. */
	private static long[] milestones(long... steps) {
		long[] all = Arrays.copyOf(steps, 46);
		Arrays.fill(all, steps.length, all.length, steps[steps.length - 1]);
		return Utils.cumulative(all);
	}

	private static List<Pet> parsePets(JsonObject member) {
		List<Pet> out = new ArrayList<>();
		for (JsonObject pet : objects(firstOf(array(object(member, "pets_data"), "pets"), array(member, "pets")))) {
			String type = string(pet, "type");
			if (type.isBlank()) {
				continue;
			}
			String tier = string(pet, "tier");
			int level = SkyblockPetLore.level(type, tier, num(pet, "exp"));
			out.add(new Pet(pretty(type), type, pretty(tier), level, bool(pet, "active"), string(pet, "heldItem"),
				(int) num(pet, "candyUsed"), string(pet, "skin"), string(pet, "uniqueId")));
			SkyblockLore.request(type.toUpperCase(Locale.ROOT).replace(' ', '_') + ";" + Utils.petTierIndex(tier));
		}
		out.sort(Comparator.comparing((Pet pet) -> !pet.active()).thenComparing(Pet::name));
		return out;
	}

	private static List<Collection> parseCollections(JsonObject member) {
		List<Collection> out = new ArrayList<>();
		JsonObject collection = firstOf(object(member, "collection"), object(member, "collections"),
			object(object(member, "player_data"), "collection"));
		if (collection == null) {
			return out;
		}
		for (String id : collection.keySet()) {
			long amount = collectionAmount(collection, id);
			if (amount <= 0L || id.isBlank() || "unlocked_coll_tiers".equalsIgnoreCase(id)) {
				continue;
			}
			CollectionDef def = collectionDef(id);
			out.add(new Collection(id, itemName(id), def.type(), amount, def.max() > 0L && amount >= def.max()));
		}
		out.sort(Comparator
			.comparingInt((Collection row) -> COLLECTION_TYPES.indexOf(row.type()))
			.thenComparing(Comparator.comparingLong(Collection::amount).reversed()));
		return out;
	}

	private static CollectionDef collectionDef(String id) {
		String key = id.trim().toUpperCase(Locale.ROOT).replace('-', ':');
		return COLLECTION_DEFS.getOrDefault(switch (key) {
			case "MUSHROOM", "RED_MUSHROOM", "BROWN_MUSHROOM" -> "MUSHROOM_COLLECTION";
			case "GEMSTONE", "GEMSTONES" -> "GEMSTONE_COLLECTION";
			case "MITHRIL" -> "MITHRIL_ORE";
			case "NETHER_WART", "NETHERWART" -> "NETHER_STALK";
			case "COCOA", "COCOA_BEANS" -> "INK_SACK:3";
			case "LAPIS", "LAPIS_LAZULI" -> "INK_SACK:4";
			case "GUNPOWDER" -> "SULPHUR";
			default -> key;
		}, CollectionDef.NONE);
	}

	private static Map<String, CollectionDef> collectionDefs() {
		Map<String, CollectionDef> out = new HashMap<>();
		for (String line : COLLECTION_META) {
			String[] bits = line.split("\\|", 3);
			out.put(bits[1], new CollectionDef(bits[0], Long.parseLong(bits[2])));
		}
		return out;
	}

	private record CollectionDef(String type, long max) {
		static final CollectionDef NONE = new CollectionDef("OTHER", 0L);
	}

	private static long collectionAmount(JsonObject collection, String id) {
		JsonObject object = object(collection, id);
		return Math.max(0L, (long) (object == null ? num(collection, id)
			: firstPositive(num(object, "amount"), num(object, "collected"), num(object, "collection"), num(object, "total"))));
	}

	private static JsonElement bagOf(JsonObject inventory, JsonObject member, String name) {
		JsonObject bags = firstOf(object(inventory, "bag_contents"), object(member, "bag_contents"));
		return bags != null && bags.has(name) ? bags.get(name) : first(inventory, member, name);
	}

	private static JsonElement first(JsonObject primary, JsonObject fallback, String key) {
		for (String name : new String[] {key, key + "_data"}) {
			for (JsonObject parent : new JsonObject[] {primary, fallback}) {
				if (parent != null && parent.has(name)) {
					return parent.get(name);
				}
			}
		}
		return null;
	}

	private static List<Bag> parseEnder(JsonObject inventory, JsonObject member) {
		Bag all = parseBag("Ender Chest", firstOf(first(inventory, member, "ender_chest_contents"), first(inventory, member, "enderchest_contents"),
			named(inventory, member, "ender_chest", "enderchest")), 9, 45);
		return all.vacant() ? List.of() : paginate(all, 45, "Ender");
	}

	private static List<Bag> parseBackpacks(JsonObject inventory, JsonObject member) {
		List<Bag> out = new ArrayList<>();
		JsonObject bags = firstOf(object(inventory, "backpack_contents"), object(member, "backpack_contents"),
			object(inventory, "backpacks"), object(member, "backpacks"));
		if (bags != null) {
			List<String> keys = new ArrayList<>(bags.keySet());
			keys.sort(Comparator.comparingInt(ProfileViewer::indexKey));
			for (String key : keys) {
				if (!key.toLowerCase(Locale.ROOT).contains("icon")) {
					addBackpack(out, bags.get(key));
				}
			}
		}
		if (out.isEmpty()) {
			for (JsonObject parent : new JsonObject[] {inventory, member}) {
				if (parent == null) {
					continue;
				}
				for (String key : parent.keySet()) {
					String lower = key.toLowerCase(Locale.ROOT);
					if (lower.contains("backpack") && lower.contains("content") && !lower.contains("icon")) {
						addBackpack(out, parent.get(key));
					}
				}
			}
		}
		return out;
	}

	private static void addBackpack(List<Bag> out, JsonElement element) {
		Bag bag = parseBag("Backpack " + (out.size() + 1), element, 9, 45);
		if (!bag.vacant()) {
			out.add(bag);
		}
	}

	private static JsonElement named(JsonObject primary, JsonObject fallback, String... needles) {
		for (JsonObject parent : new JsonObject[] {primary, fallback}) {
			if (parent == null) {
				continue;
			}
			for (String key : parent.keySet()) {
				String lower = key.toLowerCase(Locale.ROOT);
				for (String needle : needles) {
					if (lower.contains(needle) && !lower.contains("icon")) {
						return parent.get(key);
					}
				}
			}
		}
		return null;
	}

	private static int indexKey(String key) {
		String digits = key.replaceAll("[^0-9]", "");
		try {
			return digits.isEmpty() ? 999 : Integer.parseInt(digits);
		} catch (NumberFormatException ignored) {
			return Integer.MAX_VALUE;
		}
	}

	private static List<Bag> paginate(Bag bag, int pageSize, String label) {
		int size = bag.size();
		if (size <= pageSize) {
			return List.of(new Bag(label, bag.columns(), bag.slots()));
		}
		List<Bag> pages = new ArrayList<>();
		for (int p = 0; p * pageSize < size; p++) {
			List<SlotItem> slice = new ArrayList<>();
			for (int i = 0; i < pageSize; i++) {
				slice.add(bag.at(p * pageSize + i).at(i));
			}
			pages.add(new Bag(label + " " + (p + 1), bag.columns(), List.copyOf(slice)));
		}
		return pages;
	}

	private static Bag parseBag(String name, JsonElement element, int columns, int fallbackSize) {
		if (element == null || element.isJsonNull()) {
			return Bag.empty(name, columns, fallbackSize);
		}
		CompoundTag tag = readNbt(Json.data(element));
		if (tag == null && element instanceof JsonObject object) {
			tag = readNbt(Json.data(object.get("data")));
		}
		return new Bag(name, columns, padSlots(parseSlotList(tag), fallbackSize, columns));
	}

	private static List<SlotItem> parseSlotList(CompoundTag root) {
		List<SlotItem> out = new ArrayList<>();
		if (root == null) {
			return out;
		}
		Tag items = firstOf(root.get("i"), root.get("Items"), root.get("items"));
		if (items == null && looksLikeItem(root)) {
			SlotItem item = slotItem(root, 0);
			if (!item.empty()) {
				out.add(item);
			}
			return out;
		}
		if (!(items instanceof ListTag list)) {
			for (String key : root.keySet()) {
				if ("i".equals(key) || "Items".equals(key) || "items".equals(key) || "inventory".equals(key)) {
					return parseSlotList(root.get(key) instanceof CompoundTag child ? child : root);
				}
			}
			return out;
		}
		for (int i = 0; i < list.size() && i < 512; i++) {
			if (list.get(i) instanceof CompoundTag compound) {
				SlotItem item = slotItem(compound, i);
				if (!item.empty()) {
					out.add(item);
				}
			}
		}
		return out;
	}

	private static SlotItem slotItem(CompoundTag compound, int index) {
		if (isAir(compound)) {
			return SlotItem.empty(index);
		}
		int slot = index;
		if (compound.contains("Slot")) {
			slot = (int) compound.getDoubleOr("Slot", 0d);
		} else if (compound.contains("slot")) {
			slot = (int) compound.getDoubleOr("slot", 0d);
		}
		CompoundTag extra = extraAttributes(compound);
		String id = extra.getStringOr("id", "");
		if (id.isBlank()) {
			id = compound.getStringOr("id", "");
		}
		String name = display(compound).getStringOr("Name", "");
		name = unwrapText(name.isBlank() ? components(compound).getStringOr("minecraft:custom_name", "") : name);
		if (name.isBlank()) {
			name = itemLabel(compound);
		}
		if (id.isBlank() && name.isBlank()) {
			return SlotItem.empty(slot);
		}
		int count = (int) compound.getDoubleOr("Count", 0d);
		if (count <= 1) {
			count = Math.max(1, (int) compound.getDoubleOr("count", 0d));
		}
		return new SlotItem(slot, id, name, count, itemLore(compound), valueId(id, extra), look(compound));
	}

	private static Look look(CompoundTag item) {
		CompoundTag tag = item.getCompoundOrEmpty("tag");
		CompoundTag components = item.getCompoundOrEmpty("components");
		CompoundTag extra = extraAttributes(item);
		Integer rgb = null;
		CompoundTag display = tag.getCompoundOrEmpty("display");
		if (display.contains("color")) {
			rgb = display.getIntOr("color", 0) & 0xFFFFFF;
		} else if (components.contains("minecraft:dyed_color")) {
			CompoundTag dyed = components.getCompoundOrEmpty("minecraft:dyed_color");
			rgb = (dyed.isEmpty() ? components.getIntOr("minecraft:dyed_color", 0) : dyed.getIntOr("rgb", 0)) & 0xFFFFFF;
		}
		String texture = "";
		ListTag textures = tag.getCompoundOrEmpty("SkullOwner").getCompoundOrEmpty("Properties").getListOrEmpty("textures");
		if (!textures.isEmpty()) {
			texture = textures.getCompoundOrEmpty(0).getStringOr("Value", "");
		} else {
			ListTag properties = components.getCompoundOrEmpty("minecraft:profile").getListOrEmpty("properties");
			for (int i = 0; i < properties.size() && texture.isEmpty(); i++) {
				CompoundTag property = properties.getCompoundOrEmpty(i);
				if ("textures".equals(property.getStringOr("name", ""))) {
					texture = property.getStringOr("value", "");
				}
			}
		}
		// Old item ids are numbers: 298 to 301 are the leather armor pieces.
		int number = item.getIntOr("id", 0);
		int leather = number >= 298 && number <= 301 ? number - 298 : switch (item.getStringOr("id", "")) {
			case "minecraft:leather_helmet" -> 0;
			case "minecraft:leather_chestplate" -> 1;
			case "minecraft:leather_leggings" -> 2;
			case "minecraft:leather_boots" -> 3;
			default -> -1;
		};
		return new Look(rgb, texture, extra.getStringOr("dye_item", ""), extra.getStringOr("skin", ""), leather);
	}

	private static boolean isAir(CompoundTag tag) {
		String id = tag.getStringOr("id", "");
		return id.equalsIgnoreCase("minecraft:air") || id.equalsIgnoreCase("air");
	}

	private static CompoundTag extraAttributes(CompoundTag tag) {
		CompoundTag inner = tag.getCompoundOrEmpty("tag");
		return firstFilled(inner.getCompoundOrEmpty("ExtraAttributes"), tag.getCompoundOrEmpty("ExtraAttributes"),
			tag.getCompoundOrEmpty("components").getCompoundOrEmpty("minecraft:custom_data"),
			inner.getCompoundOrEmpty("components").getCompoundOrEmpty("minecraft:custom_data"));
	}

	private static CompoundTag display(CompoundTag tag) {
		return firstFilled(tag.getCompoundOrEmpty("tag").getCompoundOrEmpty("display"), tag.getCompoundOrEmpty("display"));
	}

	private static CompoundTag components(CompoundTag tag) {
		return firstFilled(tag.getCompoundOrEmpty("components"), tag.getCompoundOrEmpty("tag").getCompoundOrEmpty("components"));
	}

	/** The first tag with something in it, else the last one. */
	private static CompoundTag firstFilled(CompoundTag... tags) {
		for (CompoundTag tag : tags) {
			if (!tag.isEmpty()) {
				return tag;
			}
		}
		return tags[tags.length - 1];
	}

	private static List<String> itemLore(CompoundTag tag) {
		List<String> out = new ArrayList<>();
		addLore(out, display(tag).get("Lore"));
		if (out.isEmpty()) {
			addLore(out, components(tag).get("minecraft:lore"));
		}
		return List.copyOf(out);
	}

	private static void addLore(List<String> out, Tag lore) {
		if (!(lore instanceof ListTag list)) {
			return;
		}
		for (int i = 0; i < list.size() && out.size() < 64; i++) {
			out.add(unwrapText(list.get(i).asString().orElse("")));
		}
	}

	private static String unwrapText(String raw) {
		String text = raw.trim();
		if (text.startsWith("{") && text.contains("\"text\"")) {
			try {
				return unwrapJson(JsonParser.parseString(text));
			} catch (Exception ignored) {
			}
		}
		if (text.startsWith("\"") && text.endsWith("\"") && text.length() >= 2) {
			text = text.substring(1, text.length() - 1);
		}
		return text.replace("\\u00a7", "§").replace("\\u00A7", "§");
	}

	private static String unwrapJson(JsonElement element) {
		if (element.isJsonPrimitive()) {
			return element.getAsString();
		}
		StringBuilder out = new StringBuilder();
		if (element instanceof JsonArray array) {
			for (JsonElement child : array) {
				out.append(unwrapJson(child));
			}
		} else if (element instanceof JsonObject object) {
			out.append(string(object, "text"));
			if (object.get("extra") instanceof JsonArray extra) {
				out.append(unwrapJson(extra));
			}
		}
		return out.toString();
	}

	private static String valueId(String id, CompoundTag extra) {
		String raw = id.trim();
		if ("ENCHANTED_BOOK".equalsIgnoreCase(raw) || "minecraft:enchanted_book".equalsIgnoreCase(raw)) {
			CompoundTag enchants = extra.getCompoundOrEmpty("enchantments");
			String best = "";
			int bestLevel = -1;
			for (String key : enchants.keySet()) {
				int level = (int) enchants.getDoubleOr(key, 0d);
				if (level >= bestLevel && !key.isBlank()) {
					bestLevel = level;
					best = "ENCHANTMENT_" + key.toUpperCase(Locale.ROOT) + ";" + level;
				}
			}
			if (!best.isEmpty()) {
				return best;
			}
		}
		String petInfo = extra.getStringOr("petInfo", "");
		if (!petInfo.isBlank()) {
			try {
				JsonObject pet = JsonParser.parseString(petInfo).getAsJsonObject();
				String type = string(pet, "type");
				if (!type.isBlank()) {
					return type.toUpperCase(Locale.ROOT) + ";" + Utils.petTierIndex(string(pet, "tier"));
				}
			} catch (Exception ignored) {
			}
		}
		return raw;
	}

	/** One item per slot, as many as the items need but at least {@code fallback} and only full rows. */
	private static List<SlotItem> padSlots(List<SlotItem> raw, int fallback, int columns) {
		int used = fallback;
		for (SlotItem item : raw) {
			used = Math.max(used, item.slot() + 1);
		}
		SlotItem[] slots = new SlotItem[Math.min(512, Math.ceilDiv(used, columns) * columns)];
		for (int i = 0; i < slots.length; i++) {
			slots[i] = SlotItem.empty(i);
		}
		for (SlotItem item : raw) {
			if (item.slot() >= 0 && item.slot() < slots.length) {
				slots[item.slot()] = item;
			}
		}
		return List.of(slots);
	}

	private static boolean looksLikeItem(CompoundTag tag) {
		return tag.contains("id")
			|| tag.contains("Count")
			|| tag.contains("count")
			|| tag.contains("tag")
			|| tag.contains("components");
	}

	private static String itemLabel(CompoundTag tag) {
		String id = firstFilled(tag.getCompoundOrEmpty("tag").getCompoundOrEmpty("ExtraAttributes"), tag.getCompoundOrEmpty("ExtraAttributes"),
			tag.getCompoundOrEmpty("components").getCompoundOrEmpty("minecraft:custom_data")).getStringOr("id", "");
		return id.isBlank() ? pretty(tag.getStringOr("id", "")) : itemName(id);
	}

	private static String itemName(String id) {
		SkyblockItems.Entry entry = SkyblockItems.get(id);
		return entry != null && entry.name() != null && !entry.name().isBlank() ? entry.name() : pretty(id);
	}

	private static Skill skill(String name, int cap, long[] table, Overflow overflow, JsonObject experience, JsonObject member, JsonObject soopySkills) {
		String key = name.toLowerCase(Locale.ROOT);
		JsonObject soopy = object(soopySkills, key);
		double soopyXp = num(soopy, "xp");
		double xp = firstNonZero(num(experience, "SKILL_" + key.toUpperCase(Locale.ROOT)),
			num(member, "experience_skill_" + ("social".equals(key) ? "social2" : key)), soopyXp);
		Skill computed = skillFrom(name, xp, table, cap, overflow);
		JsonObject over60 = object(soopy, "over60");
		int soopyLevel = (int) firstPositive((int) num(over60, "level"), num(soopy, "level"));
		if (soopyLevel <= computed.level()) {
			return computed;
		}
		float progress = (float) firstPositive((float) num(over60, "progress"), num(soopy, "progress"));
		return new Skill(name, soopyLevel, cap, xp > 0d ? xp : soopyXp, Math.clamp(progress, 0f, 1f));
	}

	private static Skill dungeonFrom(String name, double xp, JsonObject soopyDungeons) {
		Skill computed = skillFrom(name, xp, CATA_XP, 50, Overflow.DUNGEON);
		double listed = num(soopyDungeons, "catacombs_level");
		int soopyLevel = (int) Math.floor(listed);
		return soopyLevel > computed.level() ? new Skill(name, soopyLevel, 50, xp, (float) Math.clamp(listed - soopyLevel, 0d, 1d)) : computed;
	}

	private static Skill skillFrom(String name, double xp, long[] table, int cap) {
		return skillFrom(name, xp, table, cap, Overflow.NONE);
	}

	private static Skill skillFrom(String name, double xp, long[] table, int cap, Overflow overflow) {
		int highest = table.length - 1;
		int level = 0;
		while (level < highest && xp >= table[level + 1]) {
			level++;
		}
		float progress = 1f;
		if (level < highest) {
			double from = table[level];
			double to = table[level + 1];
			progress = to <= from ? 1f : (float) Math.clamp((xp - from) / (to - from), 0d, 1d);
		} else if (overflow == Overflow.DUNGEON) {
			double extra = Math.max(0d, xp - table[highest]);
			int more = (int) Math.floor(extra / CATA_OVERFLOW);
			level += more;
			progress = (float) ((extra - more * (double) CATA_OVERFLOW) / CATA_OVERFLOW);
		} else if (overflow == Overflow.SKILL) {
			double extra = Math.max(0d, xp - table[highest]);
			double step = table[highest] - table[highest - 1];
			int safety = 0;
			while (extra >= step && safety++ < 400) {
				extra -= step;
				level++;
				step += 300_000d;
			}
			progress = (float) Math.clamp(extra / step, 0d, 1d);
		}
		if (overflow == Overflow.NONE) {
			level = Math.min(level, cap);
		}
		return new Skill(name, level, cap, xp, progress);
	}

	private static Slayer slayer(String name, JsonObject boss, JsonObject soopy) {
		double xp = firstPositive(num(boss, "xp"), num(soopy, "xp"));
		int level = Math.max(slayerLevel(xp, slayerTable(name)), claimedSlayer(boss));
		return new Slayer(name, Math.max(level, (int) Math.max(num(soopy, "level"), num(soopy, "claimed_level"))), xp);
	}

	private static int slayerLevel(double xp, int[] table) {
		int level = 0;
		while (level < table.length && xp >= table[level]) {
			level++;
		}
		return level;
	}

	private static int claimedSlayer(JsonObject boss) {
		int best = (int) num(boss, "claimed_level");
		JsonObject claimed = object(boss, "claimed_levels");
		if (claimed == null) {
			return best;
		}
		for (String key : claimed.keySet()) {
			if (claimed.get(key) instanceof JsonPrimitive value
				&& (value.isNumber() ? value.getAsDouble() > 0d : "true".equalsIgnoreCase(value.getAsString()))) {
				try {
					best = Math.max(best, Integer.parseInt(key.replaceAll("\\D+", "")));
				} catch (NumberFormatException ignored) {
				}
			}
		}
		return best;
	}

	private static JsonObject memberIn(JsonObject profile, String compact) {
		JsonObject members = object(profile, "members");
		if (members == null) {
			return null;
		}
		JsonObject direct = object(members, compact);
		if (direct != null) {
			return direct;
		}
		for (Map.Entry<String, JsonElement> entry : members.entrySet()) {
			if (compact(entry.getKey()).equals(compact) && entry.getValue() instanceof JsonObject member) {
				return member;
			}
		}
		return null;
	}

	private static CompoundTag readNbt(String data) {
		if (data.isBlank()) {
			return null;
		}
		String trimmed = data.trim();
		if (trimmed.startsWith("{") && trimmed.endsWith("}")) {
			try {
				return TagParser.parseCompoundFully(trimmed);
			} catch (Exception ignored) {
			}
		}
		byte[] raw = decodeBase64(trimmed);
		if (raw == null || raw.length == 0) {
			return null;
		}
		try (ByteArrayInputStream in = new ByteArrayInputStream(raw)) {
			return NbtIo.readCompressed(in, NbtAccounter.unlimitedHeap());
		} catch (Exception ignored) {
			try (GZIPInputStream gzip = new GZIPInputStream(new ByteArrayInputStream(raw));
				 DataInputStream input = new DataInputStream(gzip)) {
				return NbtIo.read(input, NbtAccounter.unlimitedHeap());
			} catch (Exception ignoredGzip) {
				try (DataInputStream input = new DataInputStream(new ByteArrayInputStream(raw))) {
					return NbtIo.read(input, NbtAccounter.unlimitedHeap());
				} catch (Exception ignoredRaw) {
					return null;
				}
			}
		}
	}

	private static byte[] decodeBase64(String data) {
		String cleaned = data.replaceAll("\\s+", "");
		try {
			return Base64.getDecoder().decode(cleaned);
		} catch (IllegalArgumentException ignored) {
			try {
				return Base64.getUrlDecoder().decode(cleaned);
			} catch (IllegalArgumentException ignoredUrl) {
				return null;
			}
		}
	}

	private static volatile Map<String, Double> PRICES = Map.of();
	private static volatile long pricesAt;

	private static void ensurePrices() {
		if (!PRICES.isEmpty() && System.currentTimeMillis() - pricesAt < 30 * 60 * 1000L) {
			return;
		}
		synchronized (PRICE_LOCK) {
			if (!PRICES.isEmpty() && System.currentTimeMillis() - pricesAt < 30 * 60 * 1000L) {
				return;
			}
			Map<String, Double> next = new ConcurrentHashMap<>(PRICES);
			List<CompletableFuture<Void>> jobs = new ArrayList<>();
			jobs.add(getJsonAsync("https://api.hypixel.net/v2/skyblock/bazaar").thenAccept(root -> {
				JsonObject products = object(root, "products");
				if (products == null) {
					return;
				}
				for (String id : products.keySet()) {
					JsonObject quick = object(object(products, id), "quick_status");
					double sell = num(quick, "sellPrice");
					double buy = num(quick, "buyPrice");
					double value = buy > 0 ? buy : sell;
					if (value > 0d) {
						next.put(id.toUpperCase(Locale.ROOT), value);
					}
				}
			}));
			for (String url : PRICE_URLS) {
				jobs.add(mergePrices(next, url));
			}
			CompletableFuture.allOf(jobs.toArray(CompletableFuture[]::new)).join();
			if (!next.isEmpty()) {
				PRICES = Map.copyOf(next);
				pricesAt = System.currentTimeMillis();
			} else {
				Stray.LOGGER.warn("Profile viewer price lookup returned no items");
			}
		}
	}

	private static CompletableFuture<Void> mergePrices(Map<String, Double> next, String url) {
		return getJsonAsync(url).thenAccept(bins -> {
			if (bins == null) {
				Stray.LOGGER.warn("Price source {} returned no data", url);
				return;
			}
			for (String id : bins.keySet()) {
				double value = num(bins, id);
				if (value > 0d) {
					next.merge(id.toUpperCase(Locale.ROOT), value, Math::max);
				}
			}
		});
	}

	private static double bagWorth(Bag bag) {
		double total = 0d;
		for (SlotItem item : bag.slots()) {
			total += priceOf(item.priceId()) * Math.max(1, item.count());
		}
		return total;
	}

	private static double sackWorth(JsonObject member, JsonObject inventory) {
		JsonObject sacks = firstOf(object(member, "sacks_counts"), object(inventory, "sacks_counts"), object(object(member, "sacks"), "counts"));
		if (sacks == null) {
			return 0d;
		}
		double total = 0d;
		for (String id : sacks.keySet()) {
			total += priceOf(id) * Math.max(0d, num(sacks, id));
		}
		return total;
	}

	private static double essenceWorth(JsonObject currencies) {
		JsonObject essence = object(currencies, "essence");
		if (essence == null) {
			return 0d;
		}
		double total = 0d;
		for (String key : essence.keySet()) {
			JsonObject entry = object(essence, key);
			double amount = entry != null ? num(entry, "current") : num(essence, key);
			if (amount > 0d) {
				String id = key.toUpperCase(Locale.ROOT);
				total += priceOf(id.startsWith("ESSENCE") ? id : "ESSENCE_" + id) * amount;
			}
		}
		return total;
	}

	private static volatile boolean priceLoading;

	/**
	 * Item value for trackers (bazaar buy price, else lowest BIN). Starts a background refresh
	 * when the cache is empty or old and returns 0 until it lands.
	 */
	public static double price(String id) {
		if ((PRICES.isEmpty() || System.currentTimeMillis() - pricesAt > 30 * 60 * 1000L) && !priceLoading) {
			priceLoading = true;
			CompletableFuture.runAsync(() -> {
				try {
					ensurePrices();
				} finally {
					priceLoading = false;
				}
			});
		}
		return priceOf(id);
	}

	private static double priceOf(String id) {
		if (id == null || id.isBlank() || PRICES.isEmpty()) {
			return 0d;
		}
		String key = id.trim().toUpperCase(Locale.ROOT);
		if (key.startsWith("MINECRAFT:")) {
			key = key.substring(10);
		}
		if (key.startsWith("SB:")) {
			key = key.substring(3);
		}
		Double value = lookupPrice(key);
		if (value == null && key.startsWith("STARRED_")) {
			value = lookupPrice(key.substring(8));
		}
		if (value == null && key.indexOf('+') > 0) {
			value = lookupPrice(key.substring(0, key.indexOf('+')));
		}
		if (value == null && key.indexOf('-') > 0) {
			value = lookupPrice(key.substring(0, key.indexOf('-')));
		}
		return value == null ? 0d : value;
	}

	private static Double lookupPrice(String key) {
		if (key.isBlank()) {
			return null;
		}
		Double value = PRICES.get(key);
		if (value == null && key.contains(":")) {
			value = PRICES.get(key.replace(':', ';'));
		}
		if (value == null) {
			value = PRICES.get(key.startsWith("PET_") ? key.substring(4) : "PET_" + key);
		}
		return value;
	}

	private static double skyhelperNetworth(JsonObject member, double bank) {
		if (member == null) {
			return 0d;
		}
		try {
			JsonObject options = new JsonObject();
			options.addProperty("onlyNetworth", true);
			JsonObject body = new JsonObject();
			body.add("profile", member);
			body.addProperty("bankBalance", bank);
			body.add("options", options);
			HttpRequest request = HttpRequest.newBuilder(URI.create(SKYHELPER_NETWORTH))
				.timeout(Duration.ofSeconds(20))
				.header("User-Agent", "Stray/" + Stray.MOD_ID)
				.header("Content-Type", "application/json")
				.POST(HttpRequest.BodyPublishers.ofString(body.toString()))
				.build();
			HttpResponse<String> response = SkyblockPvApi.HTTP.send(request, HttpResponse.BodyHandlers.ofString());
			if (response.statusCode() / 100 != 2) {
				Stray.LOGGER.warn("SkyHelper networth returned HTTP {}", response.statusCode());
				return 0d;
			}
			JsonObject root = JsonParser.parseString(response.body()).getAsJsonObject();
			return firstPositive(num(object(root, "networth"), "networth"), num(root, "networth"));
		} catch (Exception exception) {
			Stray.LOGGER.warn("SkyHelper networth lookup failed", exception);
			return 0d;
		}
	}

	private static void applySkyhelper(int gen, String compact, JsonObject root) {
		Snapshot current = snapshot;
		if (stale(gen) || current.profiles().isEmpty()) {
			return;
		}
		Profile selected = current.current();
		List<JsonObject> found = dumpProfiles(root, selected.id());
		JsonObject profile = found.isEmpty() ? null : found.getFirst();
		double bank = firstPositive(num(object(profile, "banking"), "balance"), selected.bank());
		double net = skyhelperNetworth(memberIn(profile, compact), bank);
		if (net <= 0d || stale(gen)) {
			return;
		}
		current = snapshot;
		List<Profile> next = new ArrayList<>(current.profiles());
		next.replaceAll(row -> selected.id().equalsIgnoreCase(row.id()) ? row.withNetworth(Math.max(0d, net - row.purse() - row.bank()), net) : row);
		snapshot = current.withProfiles(next);
	}

	private static String normPerk(String id) {
		return id.trim().toLowerCase(Locale.ROOT).replace('-', '_').replace(' ', '_');
	}

	private static boolean samePerk(String have, String want) {
		String left = normPerk(have);
		String right = normPerk(want);
		if (left.isEmpty() || right.isEmpty()) {
			return false;
		}
		return left.equals(right) || perkAlias(left).equals(right) || perkAlias(right).equals(left);
	}

	private static String perkAlias(String id) {
		String key = normPerk(id);
		return PERK_ALIASES.getOrDefault(key, key);
	}

	private static Map<String, String> perkAliases() {
		Map<String, String> out = new HashMap<>();
		for (String[] pair : new String[][] {
			{"speedy_mineman", "mining_speed_2"}, {"fortunate_mineman", "mining_fortune_2"}, {"gifts_from_above", "gifts_from_the_departed"},
			{"pickobulus", "pickaxe_toss"}, {"sky_mall", "daily_effect"}, {"luck_of_the_cave", "random_event"},
			{"seasoned_mineman", "mining_experience"}, {"gem_lover", "fortunate"}, {"special_0", "core_of_the_mountain"},
			{"quick_forge", "forge_time"}, {"warm_heart", "warm_hearted"}, {"dead_mans_chest", "hungry_for_more"}
		}) {
			out.put(pair[0], pair[1]);
			out.put(pair[1], pair[0]);
		}
		return Map.copyOf(out);
	}

	private static Map<String, Integer> hotmTiers() {
		// The perks of tier 1 to 10.
		String[][] tiers = {
			{"mining_speed"},
			{"mining_speed_boost", "precision_mining", "mining_fortune", "titanium_insanium", "pickaxe_toss", "pickobulus"},
			{"random_event", "luck_of_the_cave", "efficient_miner", "forge_time", "quick_forge"},
			{"daily_effect", "sky_mall", "old_school", "professional", "mole", "fortunate", "gem_lover", "mining_experience", "seasoned_mineman",
				"front_loaded"},
			{"daily_grind", "special_0", "core_of_the_mountain", "daily_powder"},
			{"anomalous_desire", "blockhead", "subterranean_fisher", "keep_it_cool", "lonesome_miner", "great_explorer", "maniac_miner"},
			{"mining_speed_2", "speedy_mineman", "powder_buff", "mining_fortune_2", "fortunate_mineman"},
			{"miners_blessing", "no_stone_unturned", "strong_arm", "steady_hand", "warm_hearted", "warm_heart", "surveyor", "mineshaft_mayhem"},
			{"metal_head", "rags_to_riches", "eager_adventurer"},
			{"gemstone_infusion", "crystalline", "gifts_from_the_departed", "gifts_from_above", "mining_master", "hungry_for_more",
				"dead_mans_chest", "vanguard_seeker", "sheer_force"}
		};
		Map<String, Integer> out = new HashMap<>();
		for (int i = 0; i < tiers.length; i++) {
			for (String perk : tiers[i]) {
				out.put(perk, i + 1);
			}
		}
		return Map.copyOf(out);
	}

	private static long statCount(JsonObject stats, String key) {
		JsonObject object = object(stats, key);
		if (object == null) {
			return (long) num(stats, key);
		}
		double total = num(object, "total");
		if (total > 0d) {
			return (long) total;
		}
		double sum = 0d;
		for (String name : object.keySet()) {
			sum += num(object, name);
		}
		return (long) sum;
	}

	private static String pretty(String raw) {
		String cleaned = raw.replace("minecraft:", "").replace('_', ' ').trim();
		StringBuilder out = new StringBuilder(cleaned.length());
		boolean cap = true;
		for (int i = 0; i < cleaned.length(); i++) {
			char ch = cleaned.charAt(i);
			out.append(cap ? Character.toUpperCase(ch) : Character.toLowerCase(ch));
			cap = ch == ' ';
		}
		return out.toString();
	}

	private static String encode(String value) {
		return URLEncoder.encode(value, StandardCharsets.UTF_8);
	}

	private static String compact(UUID uuid) {
		return compact(uuid.toString());
	}

	private static String compact(String value) {
		return value.replace("-", "").toLowerCase(Locale.ROOT);
	}

	private static UUID uuidOf(String raw) {
		String compact = compact(raw);
		if (compact.length() != 32) {
			return null;
		}
		try {
			return UUID.fromString(SkyblockPvApi.dashed(compact));
		} catch (IllegalArgumentException ignored) {
			return null;
		}
	}

	private static UUID uuidOf(Minecraft client) {
		return client.player != null ? client.player.getUUID() : client.getUser().getProfileId();
	}

	private static String localName(Minecraft client) {
		return client.player != null ? client.player.getGameProfile().name() : client.getUser().getName();
	}

	private static boolean stale(int gen) {
		return gen != GEN.get();
	}

	private static void fail(int gen, String message) {
		if (stale(gen)) {
			return;
		}
		error = message == null || message.isBlank() ? "lookup failed" : message;
		status = Status.ERROR;
		itemsLoading = false;
	}

	private static JsonObject soopyMember(JsonObject soopy, String profileId, String cute, String compact) {
		JsonObject profiles = object(object(soopy, "data"), "profiles");
		if (profiles == null) {
			return null;
		}
		JsonObject match = object(profiles, compact(profileId));
		if (match == null && !cute.isBlank()) {
			for (String key : profiles.keySet()) {
				JsonObject profile = object(profiles, key);
				if (cute.equalsIgnoreCase(string(profile, "cute_name"))) {
					match = profile;
					break;
				}
			}
		}
		if (match == null) {
			match = object(profiles, string(object(object(soopy, "data"), "stats"), "currentProfileId"));
		}
		return object(object(match, "members"), compact);
	}

	private static double skyhelperNetworth(JsonObject member) {
		JsonObject nw = firstOf(object(member, "skyhelperNetworth"), object(member, "networth"));
		return firstPositive(num(nw, "total"), num(nw, "networth"));
	}

	private static boolean skyhelperHasCoins(JsonObject member) {
		JsonObject cats = object(object(member, "skyhelperNetworth"), "categories");
		return num(object(cats, "coins"), "total") > 0d;
	}

	private static String taggedName(String name, JsonObject soopyPlayer, Profile profile) {
		String raw = name.isBlank() ? "?" : name;
		JsonObject stats = object(object(soopyPlayer, "data"), "stats");
		return withLevel(profile, Text.firstNonBlank(string(stats, "nameWithPrefix"), string(stats, "prefixCalculated") + raw));
	}

	/** The name with the profile's SkyBlock level in front, if it has one. */
	private static String withLevel(Profile profile, String name) {
		int level = profile.skyblockLevel();
		return level <= 0 ? name : "§8[" + levelColor(level) + level + "§8] " + name;
	}

	/** The colour of a SkyBlock level: another one every 40 levels up to 480. */
	public static String levelColor(int level) {
		return LEVEL_COLORS[Math.clamp(level / 40, 0, LEVEL_COLORS.length - 1)];
	}

	private record Resolved(String name, UUID uuid, String skinValue, String skinSignature) {
	}
}
