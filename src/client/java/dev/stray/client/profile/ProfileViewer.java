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
import dev.stray.client.util.Utils;
import net.minecraft.client.Minecraft;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.Tag;
import net.minecraft.nbt.TagParser;
import net.minecraft.util.Util;
import net.minecraft.world.entity.player.Player;

import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.zip.GZIPInputStream;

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
	private static final HttpClient HTTP = HttpClient.newBuilder()
		.followRedirects(HttpClient.Redirect.NORMAL)
		.connectTimeout(Duration.ofSeconds(8))
		.build();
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
	private static final int[] SLAYER_ZOMBIE = {5, 15, 200, 1000, 5000, 20000, 100000, 400000, 1000000};
	private static final int[] SLAYER_SPIDER = {5, 25, 200, 1000, 5000, 20000, 100000, 400000, 1000000};
	private static final int[] SLAYER_WOLF = {10, 30, 250, 1500, 5000, 20000, 100000, 400000, 1000000};
	private static final int[] SLAYER_ENDER = {10, 30, 250, 1500, 5000, 20000, 100000, 400000, 1000000};
	private static final int[] SLAYER_BLAZE = {10, 30, 250, 1500, 5000, 20000, 100000, 400000, 1000000};
	private static final int[] SLAYER_VAMP = {20, 75, 240, 840, 2400};
	private static final long[] GARDEN_XP = Utils.cumulative(
		70, 70, 140, 240, 600, 1500, 2000, 2500, 3000, 10000, 10000, 10000, 10000, 10000
	);
	/** Cumulative harvests to reach each Garden crop milestone. Wiki tables, 46 tiers. */
	private static final long[] CROP_WHEAT = Utils.cumulative(
		30, 50, 80, 200, 350, 700, 1500, 2500, 3500, 5000,
		6500, 8000, 10000, 20000, 35000, 50000, 75000, 100000, 175000, 250000,
		325000, 400000, 500000, 650000, 800000, 800000, 800000, 800000, 800000, 800000,
		800000, 800000, 800000, 800000, 800000, 800000, 800000, 800000, 800000, 800000,
		800000, 800000, 800000, 800000, 800000, 800000
	);
	private static final long[] CROP_CARROT = Utils.cumulative(
		100, 150, 250, 500, 1000, 2000, 4500, 9000, 12000, 15000,
		20000, 25000, 35000, 70000, 120000, 180000, 250000, 350000, 600000, 850000,
		1100000, 1400000, 1800000, 2200000, 2600000, 2600000, 2600000, 2600000, 2600000, 2600000,
		2600000, 2600000, 2600000, 2600000, 2600000, 2600000, 2600000, 2600000, 2600000, 2600000,
		2600000, 2600000, 2600000, 2600000, 2600000, 2600000
	);
	private static final long[] CROP_MELON = Utils.cumulative(
		150, 250, 400, 1000, 1800, 3500, 7500, 12500, 17500, 25000,
		32500, 40000, 50000, 100000, 175000, 250000, 375000, 500000, 875000, 1200000,
		1600000, 2000000, 2500000, 3200000, 4000000, 4000000, 4000000, 4000000, 4000000, 4000000,
		4000000, 4000000, 4000000, 4000000, 4000000, 4000000, 4000000, 4000000, 4000000, 4000000,
		4000000, 4000000, 4000000, 4000000, 4000000, 4000000
	);
	private static final long[] CROP_CANE = Utils.cumulative(
		60, 100, 160, 400, 700, 1400, 3000, 5000, 7000, 10000,
		13000, 16000, 20000, 40000, 70000, 100000, 150000, 200000, 350000, 500000,
		650000, 800000, 1000000, 1300000, 1600000, 1600000, 1600000, 1600000, 1600000, 1600000,
		1600000, 1600000, 1600000, 1600000, 1600000, 1600000, 1600000, 1600000, 1600000, 1600000,
		1600000, 1600000, 1600000, 1600000, 1600000, 1600000
	);
	private static final long[] CROP_WART = Utils.cumulative(
		90, 150, 250, 500, 1000, 2000, 4000, 7500, 10000, 15000,
		20000, 25000, 30000, 50000, 100000, 150000, 200000, 300000, 500000, 750000,
		1000000, 1300000, 1600000, 2000000, 2400000, 2400000, 2400000, 2400000, 2400000, 2400000,
		2400000, 2400000, 2400000, 2400000, 2400000, 2400000, 2400000, 2400000, 2400000, 2400000,
		2400000, 2400000, 2400000, 2400000, 2400000, 2400000
	);
	private static final String[] COLLECTION_TYPES = {
		"FARMING", "MINING", "COMBAT", "FORAGING", "FISHING", "RIFT", "OTHER"
	};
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

	public record Perk(String id, String name, int level) {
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

		public int perk(String... ids) {
			if (perks == null || ids == null) {
				return 0;
			}
			for (Perk perk : perks) {
				String have = normPerk(perk.id());
				for (String id : ids) {
					if (samePerk(have, id)) {
						return perk.level();
					}
				}
			}
			return 0;
		}
	}

	public record Crop(String name, long amount, int level, int cap, float progress) {
	}

	public record Farming(int visitors, int garden, List<Crop> crops) {
		public static Farming empty() {
			return new Farming(0, 0, List.of());
		}
	}

	public record Pet(String name, String type, String tier, int level, boolean active, String held, int candy, String skin, String uid) {
		public Pet(String name, String type, String tier, int level, boolean active) {
			this(name, type, tier, level, active, "", 0, "", "");
		}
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

		public SlotItem(int slot, String id, String name, int count) {
			this(slot, id, name, count, List.of(), id == null ? "" : id);
		}

		public static SlotItem empty(int slot) {
			return new SlotItem(slot, "", "", 0, List.of(), "");
		}

		public boolean empty() {
			return (id == null || id.isBlank()) && (name == null || name.isBlank());
		}

		public String priceId() {
			return valueId == null || valueId.isBlank() ? (id == null ? "" : id) : valueId;
		}
	}

	public record Bag(String name, int columns, List<SlotItem> slots) {
		public int size() {
			return slots == null ? 0 : slots.size();
		}

		public int rows() {
			int cols = Math.max(1, columns);
			return Math.max(1, (int) Math.ceil(size() / (double) cols));
		}

		public SlotItem at(int index) {
			if (slots == null || index < 0 || index >= slots.size()) {
				return SlotItem.empty(index);
			}
			SlotItem item = slots.get(index);
			return item == null ? SlotItem.empty(index) : item;
		}

		public static Bag empty(String name, int columns, int size) {
			List<SlotItem> slots = new ArrayList<>();
			for (int i = 0; i < Math.max(0, size); i++) {
				slots.add(SlotItem.empty(i));
			}
			return new Bag(name, columns, List.copyOf(slots));
		}

		public boolean vacant() {
			if (slots == null) {
				return true;
			}
			for (SlotItem item : slots) {
				if (item != null && !item.empty()) {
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
			if (!equipment.vacant() || !wardrobe.vacant() || !equipmentWardrobe.vacant() || !accessories.vacant()
				|| !vault.vacant() || !quiver.vacant() || !potions.vacant() || !fishing.vacant()) {
				return false;
			}
			return other == null || other.isEmpty();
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
		int secrets,
		long firstJoin,
		boolean cookie,
		long kills,
		long deaths,
		List<Skill> skills,
		List<Slayer> slayers,
		Dungeon dungeons,
		Mining mining,
		Farming farming,
		List<Pet> pets,
		Bag inventory,
		Bag armor,
		List<Bag> ender,
		List<Bag> backpacks,
		List<Collection> collections,
		Extras extras
	) {
		public static Profile empty(String cuteName) {
			return new Profile(
				"",
				cuteName,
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
				0,
				0L,
				false,
				0L,
				0L,
				List.of(),
				List.of(),
				Dungeon.empty(),
				Mining.empty(),
				Farming.empty(),
				List.of(),
				Bag.empty("Inventory", 9, 36),
				Bag.empty("Armor", 1, 4),
				List.of(),
				List.of(),
				List.of(),
				Extras.empty()
			);
		}

		private Profile withNetworth(double itemWorth, double networth) {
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
				secrets,
				firstJoin,
				cookie,
				kills,
				deaths,
				skills,
				slayers,
				dungeons,
				mining,
				farming,
				pets,
				inventory,
				armor,
				ender,
				backpacks,
				collections,
				extras
			);
		}

		private Profile withStorage(Bag inventory, Bag armor, List<Bag> ender, List<Bag> backpacks, Extras extras) {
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
				secrets,
				firstJoin,
				cookie,
				kills,
				deaths,
				skills,
				slayers,
				dungeons,
				mining,
				farming,
				pets,
				inventory == null ? this.inventory : inventory,
				armor == null ? this.armor : armor,
				ender == null ? this.ender : ender,
				backpacks == null ? this.backpacks : backpacks,
				collections,
				extras == null || extras.vacant() ? this.extras : extras
			);
		}
	}

	public record Snapshot(
		String name,
		UUID uuid,
		List<Profile> profiles,
		int selected,
		String error,
		String taggedName,
		String skinValue,
		String skinSignature
	) {
		public static Snapshot empty() {
			return new Snapshot("", null, List.of(), 0, "", "", "", "");
		}

		public Profile current() {
			if (profiles.isEmpty()) {
				return Profile.empty("");
			}
			int index = Math.max(0, Math.min(selected, profiles.size() - 1));
			return profiles.get(index);
		}

		public Snapshot withSelected(int index) {
			if (profiles.isEmpty()) {
				return this;
			}
			return new Snapshot(
				name,
				uuid,
				profiles,
				Math.max(0, Math.min(index, profiles.size() - 1)),
				error,
				taggedName,
				skinValue,
				skinSignature
			);
		}

		private Snapshot withProfiles(List<Profile> next) {
			if (next == null || next.isEmpty()) {
				return this;
			}
			String keep = current() == null ? "" : current().id();
			int index = selected;
			if (keep != null && !keep.isBlank()) {
				for (int i = 0; i < next.size(); i++) {
					if (keep.equalsIgnoreCase(next.get(i).id())) {
						index = i;
						break;
					}
				}
			}
			return new Snapshot(
				name,
				uuid,
				List.copyOf(next),
				Math.max(0, Math.min(index, next.size() - 1)),
				error,
				taggedName,
				skinValue,
				skinSignature
			);
		}

		private Snapshot withTagged(String tagged) {
			return new Snapshot(name, uuid, profiles, selected, error, tagged == null ? "" : tagged, skinValue, skinSignature);
		}

		private Snapshot withSkin(String skinValue, String skinSignature) {
			return new Snapshot(
				name,
				uuid,
				profiles,
				selected,
				error,
				taggedName,
				skinValue == null ? "" : skinValue,
				skinSignature == null ? "" : skinSignature
			);
		}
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
		return error == null ? "" : error;
	}

	public static String query() {
		return query == null ? "" : query;
	}

	public static Snapshot snapshot() {
		return snapshot == null ? Snapshot.empty() : snapshot;
	}

	public static boolean itemsLoading() {
		return itemsLoading;
	}

	public static void select(int index) {
		Snapshot current = snapshot;
		if (current == null || current.profiles.isEmpty()) {
			return;
		}
		snapshot = current.withSelected(index);
	}

	/** Total XP needed for each level of a slayer ("Zombie"), or null for an unknown name. */
	public static int[] slayerTable(String name) {
		return switch (name) {
			case "Zombie" -> SLAYER_ZOMBIE;
			case "Spider" -> SLAYER_SPIDER;
			case "Wolf" -> SLAYER_WOLF;
			case "Enderman" -> SLAYER_ENDER;
			case "Blaze" -> SLAYER_BLAZE;
			case "Vampire" -> SLAYER_VAMP;
			default -> null;
		};
	}

	/**
	 * Slayer XP by name of one profile (the selected one without an id), or null when it could not
	 * be loaded. Blocks: call it off the game thread.
	 */
	public static Map<String, Long> slayerXp(UUID uuid, String profileId) {
		JsonObject root = SkyblockPvApi.profiles(Minecraft.getInstance(), uuid);
		String compact = compact(uuid);
		JsonObject member = profileId.isBlank() ? memberFrom(root, compact) : dumpMember(root, profileId, compact);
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
		JsonObject member = profileId.isBlank() ? memberFrom(root, compact) : dumpMember(root, profileId, compact);
		JsonObject core = member == null ? null : miningCore(member);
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
		for (JsonElement element : root.getAsJsonArray("profiles")) {
			JsonObject profile = element != null && element.isJsonObject() ? element.getAsJsonObject() : null;
			if (profile == null || !(profileId.isBlank() ? Json.bool(profile, "selected") : compact(profileId).equals(compact(string(profile, "profile_id"))))) {
				continue;
			}
			JsonObject own = memberIn(profile, compact);
			if (own == null || collectionsOf(own) == null) {
				return null;
			}
			Map<String, Long> out = new HashMap<>();
			for (Map.Entry<String, JsonElement> member : Json.object(profile, "members").entrySet()) {
				JsonObject amounts = member.getValue().isJsonObject() ? collectionsOf(member.getValue().getAsJsonObject()) : null;
				if (amounts != null) {
					for (Map.Entry<String, JsonElement> amount : amounts.entrySet()) {
						out.merge(amount.getKey().toUpperCase(Locale.ROOT).replace(':', '-'), collectionAmount(amount.getValue()), Long::sum);
					}
				}
			}
			return out;
		}
		return null;
	}

	private static JsonObject collectionsOf(JsonObject member) {
		JsonObject collection = Json.object(member, "collection");
		return collection != null ? collection : Json.object(Json.object(member, "player_data"), "collection");
	}

	public record RawMember(String name, UUID uuid, JsonObject member) {
	}

	/** Selected Skyblock member JSON, without opening the profile viewer. */
	public static RawMember rawMember(String name) {
		try {
			Minecraft client = Minecraft.getInstance();
			Resolved identity = resolveIdentity(name == null ? "" : name.trim(), client);
			if (identity == null || identity.uuid() == null) {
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
		if (member == null || keys == null) {
			return List.of();
		}
		JsonObject inventory = Json.object(member, "inventory");
		for (String key : keys) {
			List<SlotItem> items = new ArrayList<>();
			for (SlotItem item : parseBag(key, bagOf(inventory, member, key), 9, 0).slots()) {
				if (item != null && !item.empty()) {
					items.add(item);
				}
			}
			if (!items.isEmpty()) {
				return List.copyOf(items);
			}
		}
		return List.of();
	}

	private static JsonObject memberFrom(JsonObject root, String compact) {
		if (!isHypixelProfiles(root)) {
			return null;
		}
		JsonObject chosen = null;
		for (JsonElement element : root.getAsJsonArray("profiles")) {
			if (element == null || !element.isJsonObject()) {
				continue;
			}
			JsonObject profile = element.getAsJsonObject();
			if (chosen == null) {
				chosen = profile;
			}
			if (Json.bool(profile, "selected")) {
				chosen = profile;
				break;
			}
		}
		return chosen == null ? null : memberIn(chosen, compact);
	}

	public static void openSelf() {
		Minecraft client = Minecraft.getInstance();
		String name = "";
		if (client.player != null) {
			name = client.player.getGameProfile().name();
		} else if (client.getUser() != null) {
			name = client.getUser().getName();
		}
		load(name);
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
			if (paintHypixel(gen, identity, compact, cached == null ? null : cached.dump, cached == null ? null : cached.soopyPlayer)) {
				Stray.LOGGER.info("Profile viewer opened {} from cache in {}ms", identity.name(), System.currentTimeMillis() - started);
				itemsLoading = false;
				loadSkinAndNetworth(gen, identity, compact, cached.dump);
				return;
			}
			if (paint(gen, identity, compact, cached == null ? null : cached.soopy, cached == null ? null : cached.soopyPlayer, Map.of())) {
				Stray.LOGGER.info("Profile viewer opened {} from Soopy cache in {}ms", identity.name(), System.currentTimeMillis() - started);
				loadBagsAfterPaint(gen, identity, compact, null);
				return;
			}

			JsonObject pv = SkyblockPvApi.profiles(client, identity.uuid());
			if (stale(gen)) {
				return;
			}
			if (paintHypixel(gen, identity, compact, pv, null)) {
				remember(compact, null, null, pv);
				Stray.LOGGER.info("Profile viewer opened {} from skyblock-pv API in {}ms", identity.name(), System.currentTimeMillis() - started);
				SkyblockPetLore.request();
				loadSkinAndNetworth(gen, identity, compact, pv);
				if (!hasBags(snapshot())) {
					loadBagsAfterPaint(gen, identity, compact, null);
				} else {
					itemsLoading = false;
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
			if (paint(gen, identity, compact, soopyJson, playerJson, Map.of())) {
				remember(compact, soopyJson, playerJson, null);
				Stray.LOGGER.info("Profile viewer opened {} from Soopy in {}ms", identity.name(), System.currentTimeMillis() - started);
				SkyblockPetLore.request();
				loadBagsAfterPaint(gen, identity, compact, soopyPlayer);
				return;
			}
			SkyblockPetLore.request();
			if (cached != null && paint(gen, identity, compact, cached.soopy, cached.soopyPlayer, Map.of())) {
				Stray.LOGGER.info("Profile viewer opened {} from stale Soopy cache in {}ms", identity.name(), System.currentTimeMillis() - started);
				loadBagsAfterPaint(gen, identity, compact, soopyPlayer);
				return;
			}
			Util.nonCriticalIoPool().execute(() -> applySkin(gen, identity));
			fillInventories(gen, identity, compact, profileDump(compact), soopyPlayer);
		} catch (Exception exception) {
			if (!stale(gen)) {
				fail(gen, exception.getMessage() == null ? "lookup failed" : exception.getMessage());
				Stray.LOGGER.warn("Profile viewer lookup failed", exception);
			}
		}
	}

	private static void loadBagsAfterPaint(int gen, Resolved identity, String compact, CompletableFuture<JsonObject> soopyPlayer) {
		Util.nonCriticalIoPool().execute(() -> applySkin(gen, identity));
		Util.nonCriticalIoPool().execute(() -> fillInventories(gen, identity, compact, profileDump(compact), soopyPlayer));
	}

	private static void loadSkinAndNetworth(int gen, Resolved identity, String compact, JsonObject dump) {
		Util.nonCriticalIoPool().execute(() -> applySkin(gen, identity));
		Util.nonCriticalIoPool().execute(() -> applyRank(gen, identity, compact));
	}

	/**
	 * The skyblock-pv response has no rank, so the coloured [RANK] name comes from Soopy's
	 * player endpoint afterwards (or from the tab list when they share the lobby).
	 */
	private static void applyRank(int gen, Resolved identity, String compact) {
		JsonObject player = null;
		try {
			player = getJsonAsync(SOOPY_PLAYER + compact).join();
		} catch (RuntimeException ignored) {
			player = null;
		}
		if (stale(gen)) {
			return;
		}
		Snapshot current = snapshot;
		if (current == null || current.uuid() == null || !current.uuid().equals(identity.uuid())) {
			return;
		}
		String tagged = taggedName(identity.name(), player, current.current());
		if (!hasRank(tagged)) {
			String tab = tabName(identity.uuid());
			if (!tab.isBlank()) {
				int level = current.current() == null ? 0 : current.current().skyblockLevel();
				tagged = level <= 0 ? tab : "§8[" + levelColor(level) + level + "§8] " + tab;
			}
		}
		if (hasRank(tagged)) {
			snapshot = current.withTagged(tagged);
		}
	}

	private static boolean hasRank(String tagged) {
		if (tagged == null) {
			return false;
		}
		String body = tagged.replaceFirst("^§8\\[§.\\d+§8\\]\\s*", "");
		return body.indexOf('§') >= 0;
	}

	private static String tabName(UUID uuid) {
		Minecraft client = Minecraft.getInstance();
		if (client.getConnection() == null || uuid == null) {
			return "";
		}
		var info = client.getConnection().getPlayerInfo(uuid);
		if (info == null || info.getTabListDisplayName() == null) {
			return "";
		}
		String legacy = dev.stray.client.visual.NickSteal.toLegacy(info.getTabListDisplayName());
		java.util.regex.Matcher m = java.util.regex.Pattern.compile("((?:§.)*\\[[A-Z+§0-9a-f]+\\](?:§.)*\\s*)?((?:§.)*" + java.util.regex.Pattern.quote(info.getProfile().name()) + ")").matcher(legacy);
		return m.find() ? (m.group(1) == null ? "" : m.group(1)) + m.group(2) : "";
	}

	private static boolean paintHypixel(int gen, Resolved identity, String compact, JsonObject root, JsonObject soopyPlayer) {
		if (!isHypixelProfiles(root)) {
			return false;
		}
		List<Profile> profiles = parseProfiles(root, identity.uuid(), null, Map.of());
		if (profiles.isEmpty()) {
			return false;
		}
		ready(gen, identity, profiles, soopyPlayer);
		applyDump(gen, compact, root);
		return true;
	}

	private static boolean hasBags(Snapshot current) {
		if (current == null || current.profiles().isEmpty()) {
			return false;
		}
		for (Profile profile : current.profiles()) {
			if (profile != null && (!profile.inventory().vacant() || !profile.ender().isEmpty() || !profile.backpacks().isEmpty())) {
				return true;
			}
		}
		return false;
	}

	private static boolean paint(
		int gen,
		Resolved identity,
		String compact,
		JsonObject soopy,
		JsonObject soopyPlayer,
		Map<String, JsonObject> gardens
	) {
		JsonObject root = soopyAsProfiles(soopy);
		if (root == null) {
			return false;
		}
		List<Profile> profiles = parseProfiles(root, identity.uuid(), soopy, gardens);
		if (profiles.isEmpty()) {
			return false;
		}
		ready(gen, identity, profiles, soopyPlayer);
		return true;
	}

	private static JsonObject soopyAsProfiles(JsonObject soopy) {
		JsonObject data = Json.object(soopy, "data");
		JsonObject map = Json.object(data, "profiles");
		if (map == null || map.size() == 0) {
			return null;
		}
		String current = compact(string(Json.object(data, "stats"), "currentProfileId"));
		JsonArray list = new JsonArray();
		for (String key : map.keySet()) {
			JsonObject src = Json.object(map, key);
			if (src == null) {
				continue;
			}
			JsonObject profile = new JsonObject();
			profile.addProperty("profile_id", key);
			profile.addProperty("cute_name", string(src, "cute_name"));
			profile.addProperty("selected", compact(key).equals(current) || Json.bool(src, "selected"));
			String mode = string(src, "game_mode");
			if (mode.isBlank()) {
				mode = string(src, "gameMode");
			}
			profile.addProperty("game_mode", mode);
			JsonObject banking = new JsonObject();
			double bank = num(Json.object(src, "stats"), "bank_balance");
			if (bank == 0d) {
				bank = num(src, "bank_balance");
			}
			banking.addProperty("balance", bank);
			profile.add("banking", banking);
			JsonObject members = Json.object(src, "members");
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
		try {
			HttpRequest request = HttpRequest.newBuilder(URI.create(HYPIXEL_DUMP + compact))
				.timeout(Duration.ofSeconds(20))
				.header("User-Agent", "Stray/" + Stray.MOD_ID)
				.GET()
				.build();
			return HTTP.sendAsync(request, HttpResponse.BodyHandlers.ofString())
				.thenApply(response -> {
					if (response.statusCode() < 200 || response.statusCode() >= 300) {
						return null;
					}
					JsonElement element = JsonParser.parseString(response.body());
					JsonObject root = element != null && element.isJsonObject() ? element.getAsJsonObject() : null;
					return isHypixelProfiles(root) ? root : null;
				})
				.exceptionally(ignored -> null);
		} catch (Exception ignored) {
			return CompletableFuture.completedFuture(null);
		}
	}

	private static boolean isHypixelProfiles(JsonObject root) {
		return root != null && root.has("profiles") && root.get("profiles").isJsonArray();
	}

	private static void fillInventories(
		int gen,
		Resolved identity,
		String compact,
		CompletableFuture<JsonObject> dump,
		CompletableFuture<JsonObject> soopyPlayer
	) {
		try {
			JsonObject root = dump == null ? null : dump.join();
			remember(compact, null, soopyPlayer == null ? null : soopyPlayer.getNow(null), root);
			if (stale(gen)) {
				return;
			}
			if (!isHypixelProfiles(root)) {
				if (status == Status.LOADING) {
					fail(gen, "profile lookup failed");
				}
				return;
			}
			Snapshot current = snapshot;
			if (status == Status.LOADING || current == null || current.profiles().isEmpty()
				|| identity.uuid() != null && !identity.uuid().equals(current.uuid())) {
				List<Profile> profiles = parseProfiles(root, identity.uuid(), null, Map.of());
				if (profiles.isEmpty()) {
					if (status == Status.LOADING) {
						fail(gen, "no Skyblock profile");
					}
					return;
				}
				ready(gen, identity, profiles, soopyPlayer == null ? null : soopyPlayer.getNow(null));
				current = snapshot;
			}
			if (current == null || current.profiles().isEmpty()) {
				return;
			}
			applyDump(gen, compact, root);
		} catch (Exception exception) {
			if (!stale(gen)) {
				Stray.LOGGER.warn("Profile viewer inventory lookup failed", exception);
				if (status == Status.LOADING) {
					fail(gen, exception.getMessage() == null ? "lookup failed" : exception.getMessage());
				}
			}
		} finally {
			if (!stale(gen)) {
				itemsLoading = false;
			}
		}
	}

	private static void applyDump(int gen, String compact, JsonObject root) {
		Snapshot current = snapshot;
		if (stale(gen) || current == null || current.profiles().isEmpty() || !isHypixelProfiles(root)) {
			return;
		}
		boolean hadBags = false;
		List<Profile> next = new ArrayList<>();
		for (Profile profile : current.profiles()) {
			JsonObject member = dumpMember(root, profile.id(), compact);
			Profile filled = applyStorage(profile, member);
			hadBags |= !filled.inventory().vacant() || !filled.ender().isEmpty() || !filled.backpacks().isEmpty();
			next.add(filled);
		}
		if (stale(gen) || next.isEmpty()) {
			return;
		}
		snapshot = current.withProfiles(next);
		if (!hadBags) {
			Stray.LOGGER.info("Profile viewer inventory dump had no bags for {}", compact);
		}
		Util.nonCriticalIoPool().execute(() -> applySkyhelper(gen, compact, root));
	}

	private static LookupCache cacheOf(String compact) {
		if (compact == null || compact.isBlank()) {
			return null;
		}
		LookupCache cached = LOOKUPS.get(compact);
		if (cached == null || System.currentTimeMillis() - cached.at > CACHE_TTL_MS) {
			return null;
		}
		return cached;
	}

	private static void remember(String compact, JsonObject soopy, JsonObject soopyPlayer, JsonObject dump) {
		if (compact == null || compact.isBlank()) {
			return;
		}
		LookupCache prev = LOOKUPS.get(compact);
		LOOKUPS.put(compact, new LookupCache(
			soopy != null ? soopy : prev == null ? null : prev.soopy,
			soopyPlayer != null ? soopyPlayer : prev == null ? null : prev.soopyPlayer,
			dump != null ? dump : prev == null ? null : prev.dump,
			System.currentTimeMillis()
		));
	}

	private record LookupCache(JsonObject soopy, JsonObject soopyPlayer, JsonObject dump, long at) {
	}

	private static JsonObject dumpMember(JsonObject root, String profileId, String compact) {
		if (!isHypixelProfiles(root)) {
			return null;
		}
		String want = compact(profileId);
		for (JsonElement element : root.getAsJsonArray("profiles")) {
			if (element == null || !element.isJsonObject()) {
				continue;
			}
			JsonObject profile = element.getAsJsonObject();
			if (!want.isBlank() && !want.equals(compact(string(profile, "profile_id")))) {
				continue;
			}
			JsonObject member = memberIn(profile, compact);
			if (member != null) {
				return member;
			}
		}
		return null;
	}

	private static Profile applyStorage(Profile profile, JsonObject member) {
		if (profile == null || member == null) {
			return profile;
		}
		JsonObject inventory = Json.object(member, "inventory");
		Bag inv = parseBag("Inventory", first(inventory, member, "inv_contents"), 9, 36);
		Bag armor = parseBag("Armor", first(inventory, member, "inv_armor"), 1, 4);
		List<Bag> ender = parseEnder(inventory, member);
		List<Bag> backpacks = parseBackpacks(inventory, member);
		Extras extras = parseExtras(inventory, member);
		if (inv.vacant() && armor.vacant() && ender.isEmpty() && backpacks.isEmpty() && extras.vacant()) {
			return profile;
		}
		return profile.withStorage(inv, armor, ender, backpacks, extras);
	}

	private static void ready(int gen, Resolved resolved, List<Profile> profiles, JsonObject soopyPlayer) {
		if (stale(gen) || resolved == null || profiles == null || profiles.isEmpty()) {
			return;
		}
		int selected = selectedIndex(profiles);
		Snapshot current = snapshot;
		if (current != null && resolved.uuid() != null && resolved.uuid().equals(current.uuid()) && current.current() != null) {
			String keep = current.current().id();
			if (keep != null && !keep.isBlank()) {
				for (int i = 0; i < profiles.size(); i++) {
					if (keep.equalsIgnoreCase(profiles.get(i).id())) {
						selected = i;
						break;
					}
				}
			}
		}
		snapshot = new Snapshot(
			resolved.name(),
			resolved.uuid(),
			List.copyOf(profiles),
			selected,
			"",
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
		while (resolved == null && (!playerdb.isDone() || !mojang.isDone() || !ashcon.isDone())) {
			try {
				CompletableFuture.anyOf(playerdb, mojang, ashcon).join();
			} catch (Exception ignored) {
			}
			resolved = fromPlayerDb(playerdb.getNow(null), name);
			if (resolved == null) {
				resolved = fromMojang(mojang.getNow(null), name);
			}
			if (resolved == null) {
				resolved = fromAshcon(ashcon.getNow(null), name);
			}
		}
		if (resolved == null) {
			resolved = fromPlayerDb(playerdb.getNow(null), name);
			if (resolved == null) {
				resolved = fromMojang(mojang.getNow(null), name);
			}
			if (resolved == null) {
				resolved = fromAshcon(ashcon.getNow(null), name);
			}
		}
		if (resolved != null) {
			NAMES.put(key, resolved);
			NAMES.put(resolved.name().toLowerCase(Locale.ROOT), resolved);
		}
		return resolved;
	}

	private static Resolved fromPlayerDb(JsonObject root, String name) {
		JsonObject player = Json.object(Json.object(root, "data"), "player");
		if (player == null) {
			return null;
		}
		UUID uuid = uuidOf(string(player, "raw_id"));
		if (uuid == null) {
			uuid = uuidOf(string(player, "id"));
		}
		if (uuid == null) {
			return null;
		}
		String named = string(player, "username");
		String[] textures = texturesOf(Json.array(player, "properties"));
		return new Resolved(named.isBlank() ? name : named, uuid, textures[0], textures[1]);
	}

	private static Resolved fromMojang(JsonObject mojang, String name) {
		if (mojang == null) {
			return null;
		}
		UUID uuid = uuidOf(string(mojang, "id"));
		if (uuid == null) {
			return null;
		}
		String named = string(mojang, "name");
		return new Resolved(named.isBlank() ? name : named, uuid, "", "");
	}

	private static Resolved fromAshcon(JsonObject ashcon, String name) {
		if (ashcon == null) {
			return null;
		}
		UUID uuid = uuidOf(string(ashcon, "uuid"));
		if (uuid == null) {
			return null;
		}
		String named = string(ashcon, "username");
		JsonObject raw = Json.object(Json.object(ashcon, "textures"), "raw");
		return new Resolved(named.isBlank() ? name : named, uuid, string(raw, "value"), string(raw, "signature"));
	}

	private static Resolved withSkin(Resolved resolved) {
		return withSkin(resolved, null);
	}

	private static Resolved withSkin(Resolved resolved, JsonObject ashcon) {
		if (resolved == null) {
			return null;
		}
		if (resolved.skinValue() != null && !resolved.skinValue().isBlank()) {
			return resolved;
		}
		CompletableFuture<JsonObject> ashconFuture = ashcon != null
			? CompletableFuture.completedFuture(ashcon)
			: getJsonAsync(ASHCON + encode(resolved.name()));
		CompletableFuture<JsonObject> sessionFuture = getJsonAsync(SESSION + compact(resolved.uuid()) + "?unsigned=false");
		try {
			CompletableFuture.allOf(ashconFuture, sessionFuture).join();
		} catch (Exception ignored) {
		}
		JsonObject textures = Json.object(Json.object(ashconFuture.getNow(null), "textures"), "raw");
		String value = string(textures, "value");
		String signature = string(textures, "signature");
		if (value.isBlank()) {
			String[] session = texturesOf(Json.array(sessionFuture.getNow(null), "properties"));
			value = session[0];
			signature = session[1];
		}
		return new Resolved(resolved.name(), resolved.uuid(), value, signature);
	}

	private static String[] texturesOf(JsonArray properties) {
		if (properties != null) {
			for (JsonElement element : properties) {
				if (element == null || !element.isJsonObject()) {
					continue;
				}
				JsonObject property = element.getAsJsonObject();
				if ("textures".equalsIgnoreCase(string(property, "name"))) {
					return new String[]{string(property, "value"), string(property, "signature")};
				}
			}
		}
		return new String[]{"", ""};
	}

	private static void applySkin(int gen, Resolved identity) {
		Resolved skinned = withSkin(identity);
		if (skinned == null || skinned.skinValue() == null || skinned.skinValue().isBlank()) {
			return;
		}
		NAMES.put(skinned.name().toLowerCase(Locale.ROOT), skinned);
		if (stale(gen)) {
			return;
		}
		Snapshot current = snapshot;
		if (current == null || current.uuid() == null || !current.uuid().equals(skinned.uuid())) {
			return;
		}
		if (skinned.skinValue().equals(current.skinValue())) {
			return;
		}
		snapshot = current.withSkin(skinned.skinValue(), skinned.skinSignature());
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
				.GET()
				.build();
			return HTTP.sendAsync(request, HttpResponse.BodyHandlers.ofString())
				.thenApply(response -> {
					if (response.statusCode() < 200 || response.statusCode() >= 300) {
						return null;
					}
					JsonElement element = JsonParser.parseString(response.body());
					return element != null && element.isJsonObject() ? element.getAsJsonObject() : null;
				})
				.exceptionally(ignored -> null);
		} catch (Exception ignored) {
			return CompletableFuture.completedFuture(null);
		}
	}

	private static List<Profile> parseProfiles(
		JsonObject root,
		UUID uuid,
		JsonObject soopy,
		Map<String, JsonObject> gardens
	) {
		List<Profile> out = new ArrayList<>();
		if (root == null || !root.has("profiles") || !root.get("profiles").isJsonArray()) {
			return out;
		}
		String compact = compact(uuid);
		Map<String, JsonObject> gardenMap = gardens == null ? Map.of() : gardens;
		for (JsonElement element : root.getAsJsonArray("profiles")) {
			if (element == null || !element.isJsonObject()) {
				continue;
			}
			JsonObject object = element.getAsJsonObject();
			JsonObject member = memberIn(object, compact);
			if (member == null) {
				continue;
			}
			out.add(parseMember(object, member, compact, soopy, gardenMap.get(compact(string(object, "profile_id")))));
		}
		return out;
	}

	private static Profile parseMember(
		JsonObject profile,
		JsonObject member,
		String compact,
		JsonObject soopy,
		JsonObject garden
	) {
		JsonObject soopyMember = soopyMember(soopy, string(profile, "profile_id"), string(profile, "cute_name"), compact);
		JsonObject soopySkills = Json.object(Json.object(soopyMember, "skills"), "levels");
		JsonObject playerData = Json.object(member, "player_data");
		JsonObject experience = Json.object(playerData, "experience");
		List<Skill> skills = new ArrayList<>();
		skills.add(skill("Farming", skillXp(experience, member, soopySkills, "farming", "SKILL_FARMING", "experience_skill_farming"), 60, soopySkills));
		skills.add(skill("Mining", skillXp(experience, member, soopySkills, "mining", "SKILL_MINING", "experience_skill_mining"), 60, soopySkills));
		skills.add(skill("Combat", skillXp(experience, member, soopySkills, "combat", "SKILL_COMBAT", "experience_skill_combat"), 60, soopySkills));
		skills.add(skill("Foraging", skillXp(experience, member, soopySkills, "foraging", "SKILL_FORAGING", "experience_skill_foraging"), 50, soopySkills));
		skills.add(skill("Fishing", skillXp(experience, member, soopySkills, "fishing", "SKILL_FISHING", "experience_skill_fishing"), 50, soopySkills));
		skills.add(skill("Enchanting", skillXp(experience, member, soopySkills, "enchanting", "SKILL_ENCHANTING", "experience_skill_enchanting"), 60, soopySkills));
		skills.add(skill("Alchemy", skillXp(experience, member, soopySkills, "alchemy", "SKILL_ALCHEMY", "experience_skill_alchemy"), 50, soopySkills));
		skills.add(skill("Taming", skillXp(experience, member, soopySkills, "taming", "SKILL_TAMING", "experience_skill_taming"), 50, soopySkills));
		skills.add(skill("Carpentry", skillXp(experience, member, soopySkills, "carpentry", "SKILL_CARPENTRY", "experience_skill_carpentry"), 50, soopySkills));
		skills.add(skill("Runecrafting", skillXp(experience, member, soopySkills, "runecrafting", "SKILL_RUNECRAFTING", "experience_skill_runecrafting"), 25, RUNE_XP, false, soopySkills));
		skills.add(skill("Social", skillXp(experience, member, soopySkills, "social", "SKILL_SOCIAL", "experience_skill_social2"), 25, SOCIAL_XP, false, soopySkills));
		float average = 0f;
		int counted = 0;
		for (Skill skill : skills) {
			if (skill.cap() >= 50 && !"Runecrafting".equals(skill.name()) && !"Social".equals(skill.name())) {
				average += Math.min(skill.level(), skill.cap());
				counted++;
			}
		}
		if (counted > 0) {
			average /= counted;
		}

		JsonObject currencies = Json.object(member, "currencies");
		double purse = num(currencies, "coin_purse");
		if (purse == 0d) {
			purse = num(member, "coin_purse");
		}
		double bank = num(Json.object(profile, "banking"), "balance");
		double personal = num(Json.object(member, "profile"), "bank_account");
		if (personal == 0d) {
			personal = num(currencies, "personal_bank");
		}
		bank += personal;

		JsonObject leveling = Json.object(member, "leveling");
		double sbXp = num(leveling, "experience");
		int sbLevel = (int) Math.floor(sbXp / 100d);
		float sbProgress = (float) ((sbXp % 100d) / 100d);

		int souls = (int) num(Json.object(member, "fairy_soul"), "total_collected");
		if (souls == 0) {
			souls = (int) num(member, "fairy_souls_collected");
		}

		JsonObject profileMember = Json.object(member, "profile");
		long firstJoin = (long) num(profileMember, "first_join");
		if (firstJoin == 0L) {
			firstJoin = (long) num(member, "first_join");
		}
		if (firstJoin == 0L) {
			firstJoin = (long) num(profile, "created_at");
		}
		boolean cookie = Json.bool(currencies, "cookie_buff_active") || Json.bool(profileMember, "cookie_buff_active");
		if (!cookie) {
			long expiry = (long) num(profileMember, "cookie_buff_expiry");
			if (expiry == 0L) {
				expiry = (long) num(currencies, "cookie_buff_expiry");
			}
			if (expiry > 0L && expiry < 10_000_000_000L) {
				expiry *= 1000L;
			}
			cookie = expiry > System.currentTimeMillis();
		}
		JsonObject stats = Json.object(member, "player_stats");
		if (stats == null) {
			stats = Json.object(member, "stats");
		}
		long kills = statCount(stats, "kills");
		long deaths = statCount(stats, "deaths");

		Dungeon dungeons = parseDungeons(member, soopyMember);
		List<Slayer> slayers = parseSlayers(member, soopyMember);
		Mining mining = parseMining(member, soopyMember);
		Farming farming = parseFarming(member, garden);
		GardenFishing.parse(string(profile, "profile_id"), member);
		AttributeShards.parse(string(profile, "profile_id"), member);
		KuudraData.parse(string(profile, "profile_id"), member);
		List<Pet> pets = parsePets(member);
		JsonObject inventory = Json.object(member, "inventory");
		Bag inv = parseBag("Inventory", first(inventory, member, "inv_contents"), 9, 36);
		Bag armor = parseBag("Armor", first(inventory, member, "inv_armor"), 1, 4);
		Extras extras = parseExtras(inventory, member);
		Bag equipment = extras.equipment();
		Bag wardrobe = extras.wardrobe();
		Bag accessories = extras.accessories();
		Bag vault = extras.vault();
		Bag quiver = extras.quiver();
		Bag potions = extras.potions();
		Bag fishing = extras.fishing();
		List<Bag> ender = parseEnder(inventory, member);
		List<Bag> backpacks = parseBackpacks(inventory, member);
		List<Collection> collections = parseCollections(member);

		String cute = string(profile, "cute_name");
		if (cute.isBlank()) {
			cute = string(profile, "profile_id");
		}
		String mode = string(profile, "game_mode");
		if (mode.isBlank()) {
			mode = "normal";
		}
		if (sbLevel <= 0 && soopyMember != null) {
			double soopyLevel = num(soopyMember, "sbLvl");
			if (soopyLevel > 0d) {
				sbLevel = (int) Math.floor(soopyLevel);
				sbProgress = (float) (soopyLevel - sbLevel);
			}
		}
		double items = bagWorth(inv) + bagWorth(armor) + bagWorth(equipment) + bagWorth(wardrobe)
			+ bagWorth(accessories) + bagWorth(vault) + bagWorth(quiver) + bagWorth(potions) + bagWorth(fishing)
			+ bagWorth(extras.equipmentWardrobe());
		for (Bag bag : extras.other()) {
			items += bagWorth(bag);
		}
		for (Bag bag : ender) {
			items += bagWorth(bag);
		}
		for (Bag bag : backpacks) {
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
			string(profile, "profile_id"),
			cute,
			mode,
			Json.bool(profile, "selected"),
			purse,
			bank,
			items,
			net,
			sbLevel,
			sbProgress,
			average,
			souls,
			dungeons.secrets(),
			firstJoin,
			cookie,
			kills,
			deaths,
			List.copyOf(skills),
			List.copyOf(slayers),
			dungeons,
			mining,
			farming,
			List.copyOf(pets),
			inv,
			armor,
			List.copyOf(ender),
			List.copyOf(backpacks),
			List.copyOf(collections),
			extras
		);
	}

	private static final java.util.Set<String> KNOWN_BAGS = java.util.Set.of(
		"inv_contents", "inv_armor", "equipment_contents", "wardrobe_contents", "talisman_bag", "accessory_bag",
		"personal_vault_contents", "personal_vault", "quiver", "potion_bag", "fishing_bag", "ender_chest_contents",
		"enderchest_contents", "ender_chest", "enderchest", "backpack_contents", "backpacks", "backpack_icons",
		"bag_contents", "sacks_counts", "wardrobe_equipped_slot", "equipment_wardrobe_contents", "equipment_wardrobe",
		"sacks_bag", "candy_inventory_contents", "carnival_mask_inventory_contents"
	);

	private static Extras parseExtras(JsonObject inventory, JsonObject member) {
		Bag equipment = parseBag("Equipment", first(inventory, member, "equipment_contents"), 1, 4);
		Bag wardrobe = parseBag("Wardrobe", first(inventory, member, "wardrobe_contents"), 9, 36);
		int wardrobeSlot = -1;
		JsonElement equipped = first(inventory, member, "wardrobe_equipped_slot");
		if (equipped != null && equipped.isJsonPrimitive()) {
			try {
				wardrobeSlot = equipped.getAsInt();
			} catch (RuntimeException ignored) {
				wardrobeSlot = -1;
			}
		}
		Bag equipmentWardrobe = parseBag("Equipment Wardrobe", first(inventory, member, "equipment_wardrobe_contents"), 9, 36);
		if (equipmentWardrobe.vacant()) {
			equipmentWardrobe = parseBag("Equipment Wardrobe", first(inventory, member, "equipment_wardrobe"), 9, 36);
		}
		Bag accessories = parseBag("Accessories", bagOf(inventory, member, "talisman_bag"), 9, 45);
		if (accessories.vacant()) {
			accessories = parseBag("Accessories", bagOf(inventory, member, "accessory_bag"), 9, 45);
		}
		if (accessories.vacant()) {
			accessories = parseBag("Accessories", first(inventory, member, "talisman_bag"), 9, 45);
		}
		if (accessories.vacant()) {
			accessories = parseBag("Accessories", first(inventory, member, "accessory_bag"), 9, 45);
		}
		Bag vault = parseBag("Vault", first(inventory, member, "personal_vault_contents"), 9, 36);
		if (vault.vacant()) {
			vault = parseBag("Vault", first(inventory, member, "personal_vault"), 9, 36);
		}
		Bag quiver = parseBag("Quiver", bagOf(inventory, member, "quiver"), 9, 36);
		Bag potions = parseBag("Potions", bagOf(inventory, member, "potion_bag"), 9, 36);
		Bag fishing = parseBag("Fishing", bagOf(inventory, member, "fishing_bag"), 9, 36);
		List<Bag> other = new ArrayList<>();
		otherBags(inventory, other);
		otherBags(Json.object(inventory, "bag_contents"), other);
		// Hypixel moved the wardrobe into member.loadout: armor and equipment sets keyed by id,
		// each piece its own NBT blob, with the worn set in equipped_set.
		JsonObject loadout = Json.object(member, "loadout");
		int equipmentSlot = -1;
		if (loadout != null) {
			JsonObject armorSets = Json.object(loadout, "armor");
			if (armorSets != null) {
				Bag sets = setBag("Wardrobe", armorSets, new String[] {"HELMET", "CHESTPLATE", "LEGGINGS", "BOOTS"});
				if (!sets.vacant()) {
					wardrobe = sets;
				}
				int on = intOf(armorSets, "equipped_set");
				if (on > 0) {
					wardrobeSlot = on;
				}
			}
			JsonObject equipSets = Json.object(loadout, "equipment");
			if (equipSets != null) {
				Bag sets = setBag("Equipment Wardrobe", equipSets, new String[] {"EQUIPMENT_SLOT_1", "EQUIPMENT_SLOT_2", "EQUIPMENT_SLOT_3", "EQUIPMENT_SLOT_4"});
				if (!sets.vacant()) {
					equipmentWardrobe = sets;
				}
				equipmentSlot = intOf(equipSets, "equipped_set");
			}
		}
		JsonObject storage = Json.object(member, "accessory_bag_storage");
		int magicalPower = storage == null ? 0 : intOf(storage, "highest_magical_power");
		String power = storage == null ? "" : string(storage, "selected_power");
		if (magicalPower <= 0) {
			magicalPower = estimateMagicalPower(accessories);
		}
		return new Extras(equipment, wardrobe, wardrobeSlot, equipmentWardrobe, accessories, vault, quiver, potions, fishing,
			List.copyOf(other), equipmentSlot, magicalPower, power == null ? "" : power, parseLoadouts(Json.object(loadout, "loadouts")));
	}

	private static List<Loadout> parseLoadouts(JsonObject saved) {
		List<Loadout> out = new ArrayList<>();
		if (saved == null) {
			return out;
		}
		for (String key : saved.keySet()) {
			JsonObject one = Json.object(saved, key);
			if (one == null) {
				continue;
			}
			Loadout loadout = new Loadout(intOf(one, "id"), string(one, "name"), intOf(one, "armor_set_id"), intOf(one, "equipment_set_id"),
				string(one, "pet"), string(one, "power_stone"), intOf(one, "tuning_points_slot"),
				intOf(one, "mining_core_selected_slot"), intOf(one, "foraging_core_selected_slot"));
			if (!loadout.vacant()) {
				out.add(loadout);
			}
		}
		out.sort(Comparator.comparingInt(Loadout::id));
		return List.copyOf(out);
	}

	private static int intOf(JsonObject object, String key) {
		if (object == null || !object.has(key)) {
			return -1;
		}
		try {
			return object.get(key).getAsInt();
		} catch (RuntimeException e) {
			return -1;
		}
	}

	/**
	 * Lays numbered sets out like the in-game wardrobe: 9 sets per page, one column
	 * per set, one row per piece ({@code page * 36 + row * 9 + column}).
	 */
	private static Bag setBag(String name, JsonObject sets, String[] pieces) {
		int max = 0;
		Map<Integer, JsonObject> byId = new HashMap<>();
		for (String key : sets.keySet()) {
			JsonElement element = sets.get(key);
			if (element == null || !element.isJsonObject()) {
				continue;
			}
			JsonObject set = element.getAsJsonObject();
			int id = intOf(set, "id");
			if (id <= 0) {
				try {
					id = Integer.parseInt(key.replaceAll("\\D", ""));
				} catch (NumberFormatException e) {
					continue;
				}
			}
			if (id <= 0) {
				continue;
			}
			byId.put(id, set);
			max = Math.max(max, id);
		}
		int pages = Math.max(1, (max + 8) / 9);
		List<SlotItem> slots = new ArrayList<>();
		for (int i = 0; i < pages * 36; i++) {
			slots.add(SlotItem.empty(i));
		}
		for (Map.Entry<Integer, JsonObject> entry : byId.entrySet()) {
			int s = entry.getKey() - 1;
			int page = s / 9;
			int col = s % 9;
			for (int row = 0; row < pieces.length; row++) {
				JsonElement piece = entry.getValue().get(pieces[row]);
				if (piece == null || piece.isJsonNull()) {
					continue;
				}
				Bag one = parseBag(name, piece, 1, 1);
				for (SlotItem item : one.slots()) {
					if (item != null && !item.empty()) {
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
		if (accessories == null || accessories.vacant()) {
			return 0;
		}
		Map<String, Integer> best = new HashMap<>();
		for (SlotItem item : accessories.slots()) {
			if (item == null || item.empty()) {
				continue;
			}
			int mp = rarityPower(item.lore());
			if (mp <= 0) {
				continue;
			}
			String id = item.id() == null ? item.name() : item.id();
			if (id != null && id.toUpperCase(Locale.ROOT).contains("HEGEMONY")) {
				mp *= 2;
			}
			String family = id == null ? "" : id.toUpperCase(Locale.ROOT).replaceAll("_(RING|ARTIFACT|RELIC|TALISMAN)$", "");
			best.merge(family, mp, Math::max);
		}
		int total = 0;
		for (int v : best.values()) {
			total += v;
		}
		return total;
	}

	private static int rarityPower(List<String> lore) {
		if (lore == null || lore.isEmpty()) {
			return 0;
		}
		for (int i = lore.size() - 1; i >= 0; i--) {
			String line = lore.get(i) == null ? "" : lore.get(i).replaceAll("\u00a7.", "").toUpperCase(Locale.ROOT);
			if (line.isBlank()) {
				continue;
			}
			if (line.contains("VERY SPECIAL")) {
				return 5;
			}
			if (line.contains("SPECIAL")) {
				return 3;
			}
			if (line.contains("MYTHIC")) {
				return 22;
			}
			if (line.contains("LEGENDARY")) {
				return 16;
			}
			if (line.contains("EPIC")) {
				return 12;
			}
			if (line.contains("UNCOMMON")) {
				return 5;
			}
			if (line.contains("RARE")) {
				return 8;
			}
			if (line.contains("COMMON")) {
				return 3;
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
			JsonElement element = container.get(key);
			if (element == null || !element.isJsonObject() || !element.getAsJsonObject().has("data")) {
				continue;
			}
			Bag bag;
			try {
				bag = parseBag(prettyBagName(key), element, 9, 9);
			} catch (RuntimeException e) {
				continue;
			}
			if (!bag.vacant()) {
				out.add(bag);
			}
		}
	}

	private static String prettyBagName(String key) {
		String k = key.replaceAll("(?i)_(contents|data|bag)$", "").replace('_', ' ').trim();
		StringBuilder b = new StringBuilder();
		for (String part : k.split("\\s+")) {
			if (part.isEmpty()) {
				continue;
			}
			if (b.length() > 0) {
				b.append(' ');
			}
			b.append(Character.toUpperCase(part.charAt(0))).append(part.substring(1).toLowerCase(Locale.ROOT));
		}
		return b.length() == 0 ? key : b.toString();
	}

	private static Dungeon parseDungeons(JsonObject member, JsonObject soopy) {
		JsonObject dungeons = Json.object(member, "dungeons");
		JsonObject types = Json.object(dungeons, "dungeon_types");
		JsonObject cata = Json.object(types, "catacombs");
		JsonObject master = Json.object(types, "master_catacombs");
		JsonObject soopyDungeons = Json.object(soopy, "dungeons");
		double xp = num(cata, "experience");
		if (xp <= 0d) {
			xp = num(soopyDungeons, "catacombs_xp");
		}
		Skill level = dungeonFrom("Catacombs", xp, soopyDungeons);
		int secrets = (int) num(dungeons, "secrets");
		if (secrets == 0) {
			secrets = (int) num(Json.object(Json.object(member, "player_stats"), "dungeons"), "secrets_found");
		}
		if (secrets == 0) {
			secrets = (int) num(Json.object(member, "player_stats"), "secrets_found");
		}
		JsonObject classes = Json.object(dungeons, "player_classes");
		List<Skill> out = new ArrayList<>();
		out.add(classSkill(classes, "healer", "Healer"));
		out.add(classSkill(classes, "mage", "Mage"));
		out.add(classSkill(classes, "berserk", "Berserk"));
		out.add(classSkill(classes, "archer", "Archer"));
		out.add(classSkill(classes, "tank", "Tank"));
		String selected = pretty(string(dungeons, "selected_dungeon_class"));
		List<Floor> normal = parseFloors(cata, false);
		List<Floor> masterFloors = parseFloors(master, true);
		int runs = sumFloors(normal) + sumFloors(masterFloors);
		if (runs == 0) {
			runs = sumKeyed(Json.object(cata, "times_played")) + sumKeyed(Json.object(master, "times_played"));
		}
		JsonObject perks = Json.object(Json.object(member, "player_data"), "perks");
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
		JsonObject completions = Json.object(type, "tier_completions");
		if (completions == null) {
			completions = Json.object(type, "milestone_completions");
		}
		JsonObject bestS = Json.object(type, "fastest_time_s");
		JsonObject bestSPlus = Json.object(type, "fastest_time_s_plus");
		int start = master ? 1 : 0;
		for (int i = start; i <= 7; i++) {
			String name = master ? "M" + i : (i == 0 ? "E" : "F" + i);
			out.add(new Floor(name, keyedInt(completions, i), keyedInt(bestS, i), keyedInt(bestSPlus, i)));
		}
		return out;
	}

	private static int sumFloors(List<Floor> floors) {
		int total = 0;
		for (Floor floor : floors) {
			total += floor.completions();
		}
		return total;
	}

	private static int sumKeyed(JsonObject object) {
		if (object == null) {
			return 0;
		}
		int total = 0;
		for (String key : object.keySet()) {
			total += (int) num(object, key);
		}
		return total;
	}

	private static int keyedInt(JsonObject object, int key) {
		if (object == null) {
			return 0;
		}
		String raw = String.valueOf(key);
		if (object.has(raw)) {
			return (int) num(object, raw);
		}
		return (int) num(object, raw + ".0");
	}

	private static Skill classSkill(JsonObject classes, String key, String name) {
		return dungeonFrom(name, num(Json.object(classes, key), "experience"), null);
	}

	private static List<Slayer> parseSlayers(JsonObject member, JsonObject soopy) {
		JsonObject slayer = Json.object(member, "slayer");
		JsonObject bosses = Json.object(slayer, "slayer_bosses");
		if (bosses == null) {
			bosses = Json.object(member, "slayer_bosses");
		}
		if (bosses == null) {
			bosses = slayer;
		}
		JsonObject soopySlayer = Json.object(soopy, "slayer");
		List<Slayer> out = new ArrayList<>();
		out.add(slayer("Zombie", bosses, soopySlayer, "zombie", SLAYER_ZOMBIE));
		out.add(slayer("Spider", bosses, soopySlayer, "spider", SLAYER_SPIDER));
		out.add(slayer("Wolf", bosses, soopySlayer, "wolf", SLAYER_WOLF));
		out.add(slayer("Enderman", bosses, soopySlayer, "enderman", SLAYER_ENDER));
		out.add(slayer("Blaze", bosses, soopySlayer, "blaze", SLAYER_BLAZE));
		out.add(slayer("Vampire", bosses, soopySlayer, "vampire", SLAYER_VAMP));
		return out;
	}

	private static Mining parseMining(JsonObject member, JsonObject extra) {
		JsonObject tree = firstSkillTree(member, extra);
		JsonObject core = bestCore(miningCore(member), extra == null ? null : miningCore(extra));
		if (core == null && extra != null) {
			core = Json.object(extra, "mining_core");
		}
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
		int listed = (int) num(Json.object(extra, "hotm_level"), "level");
		int hotm = fromXp > 0 ? fromXp : Math.max(listed, Math.max(hotmFromPerks(perks), inferHotm(core)));
		if (hotm == 0 && (Json.bool(core, "received_free_tier") || !perks.isEmpty())) {
			hotm = 1;
		}
		List<Tree> trees = new ArrayList<>();
		int inUse = 0;
		JsonObject saved = Json.object(tree, "nodes");
		for (int slot = 1; saved != null && slot <= 9; slot++) {
			String key = slot == 1 ? "mining" : "mining_" + slot;
			JsonObject map = Json.object(saved, key);
			if (!hasPerkLevels(map)) {
				continue;
			}
			if (map == nodes) {
				inUse = trees.size();
			}
			String name = string(Json.object(tree, key), "custom_name");
			trees.add(new Tree(name.isBlank() ? "Tree " + slot : name, parsePerks(map)));
		}
		return new Mining(hotm, powder(core, "mithril"), powder(core, "gemstone"), powder(core, "glacite"), perks, List.copyOf(trees), inUse);
	}

	private static JsonObject firstSkillTree(JsonObject member, JsonObject extra) {
		JsonObject tree = skillTree(member);
		return hasPerkLevels(miningNodes(tree)) || num(Json.object(tree, "experience"), "mining") > 0d ? tree : skillTree(extra);
	}

	private static JsonObject skillTree(JsonObject member) {
		JsonObject tree = Json.object(member, "skill_tree");
		if (tree == null) {
			tree = Json.object(Json.object(member, "player_data"), "skill_tree");
		}
		return tree;
	}

	private static JsonObject miningNodes(JsonObject tree) {
		JsonObject nodes = Json.object(tree, "nodes");
		if (nodes == null) {
			return null;
		}
		int slot = (int) num(Json.object(tree, "selected_skill_tree_slot"), "mining");
		String key = slot <= 1 ? "mining" : "mining_" + slot;
		JsonObject selected = Json.object(nodes, key);
		if (hasPerkLevels(selected)) {
			return selected;
		}
		JsonObject best = Json.object(nodes, "mining");
		int bestCount = perkCount(best);
		for (String name : nodes.keySet()) {
			if (name == null || !name.startsWith("mining")) {
				continue;
			}
			JsonObject map = Json.object(nodes, name);
			int count = perkCount(map);
			if (count > bestCount) {
				best = map;
				bestCount = count;
			}
		}
		return best;
	}

	private static double miningXp(JsonObject tree, JsonObject core, JsonObject extra) {
		double xp = num(Json.object(tree, "experience"), "mining");
		if (xp > 0d) {
			return xp;
		}
		xp = num(core, "experience");
		if (xp == 0d) {
			xp = num(core, "hotm_experience");
		}
		if (xp == 0d) {
			xp = num(Json.object(core, "hotm"), "experience");
		}
		if (xp == 0d) {
			xp = num(Json.object(extra, "hotm_level"), "totalExp");
		}
		return xp;
	}

	private static boolean hasPerkLevels(JsonObject nodes) {
		return perkCount(nodes) > 0;
	}

	private static int perkCount(JsonObject nodes) {
		if (nodes == null) {
			return 0;
		}
		int count = 0;
		for (String key : nodes.keySet()) {
			if (key != null && !key.startsWith("toggle") && nodeLevel(nodes, key) > 0) {
				count++;
			}
		}
		return count;
	}

	private static JsonObject nodesOf(JsonObject core) {
		JsonObject nodes = Json.object(core, "nodes");
		if (nodes == null) {
			nodes = Json.object(core, "perks");
		}
		if (nodes == null) {
			nodes = Json.object(Json.object(core, "hotm"), "nodes");
		}
		return nodes;
	}

	private static JsonObject bestCore(JsonObject primary, JsonObject extra) {
		if (!validMining(primary)) {
			return validMining(extra) ? extra : primary;
		}
		if (!validMining(extra)) {
			return primary;
		}
		long primaryScore = powderScore(primary) + (nodesOf(primary) != null ? 1_000_000_000L : 0L);
		long extraScore = powderScore(extra) + (nodesOf(extra) != null ? 1_000_000_000L : 0L);
		return extraScore > primaryScore ? extra : primary;
	}

	private static long powderScore(JsonObject core) {
		return powder(core, "mithril") + powder(core, "gemstone") + powder(core, "glacite");
	}

	private static int inferHotm(JsonObject core) {
		if (core == null) {
			return 0;
		}
		long mithril = powder(core, "mithril");
		long gemstone = powder(core, "gemstone");
		long glacite = powder(core, "glacite");
		long mithrilSpent = (long) num(core, "powder_spent_mithril");
		long gemSpent = (long) num(core, "powder_spent_gemstone");
		long glaciteSpent = (long) num(core, "powder_spent_glacite");
		int hotm = 0;
		if (Json.bool(core, "received_free_tier") || mithril > 0L || mithrilSpent > 0L) {
			hotm = 1;
		}
		if (mithrilSpent >= 3_000L || mithril >= 12_000L) {
			hotm = Math.max(hotm, 3);
		}
		if (mithrilSpent >= 50_000L) {
			hotm = Math.max(hotm, 5);
		}
		if (glacite > 0L || glaciteSpent > 0L) {
			hotm = Math.max(hotm, 7);
		}
		if (glaciteSpent >= 50_000L || glacite >= 1_000_000L) {
			hotm = Math.max(hotm, 10);
		}
		return hotm;
	}

	private static JsonObject miningCore(JsonObject member) {
		JsonObject core = Json.object(member, "mining_core");
		if (validMining(core)) {
			return core;
		}
		core = Json.object(Json.object(member, "player_data"), "mining_core");
		if (validMining(core)) {
			return core;
		}
		core = Json.object(member, "hotm");
		if (validMining(core)) {
			return core;
		}
		core = Json.object(Json.object(member, "player_data"), "hotm");
		if (validMining(core)) {
			return core;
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
			JsonObject child = Json.object(object, key);
			if (validMining(child) && ("mining_core".equals(key) || "hotm".equals(key) || child.has("nodes") || child.has("powder_mithril"))) {
				return child;
			}
		}
		for (String key : object.keySet()) {
			JsonObject found = findMining(Json.object(object, key), depth + 1);
			if (found != null) {
				return found;
			}
		}
		return null;
	}

	private static long powder(JsonObject core, String kind) {
		// All powder ever earned: what the tree has spent is part of it, not on top.
		long earned = (long) num(core, "powder_" + kind);
		if (earned > 0L) {
			return earned;
		}
		long total = (long) num(core, "powder_" + kind + "_total");
		if (total > 0L) {
			return total;
		}
		JsonObject nested = Json.object(Json.object(core, "powder"), kind);
		total = (long) (num(nested, "available") + num(nested, "spent"));
		if (total > 0L) {
			return total;
		}
		return (long) num(nested, "total");
	}

	private static int hotmFromPerks(List<Perk> perks) {
		int best = 0;
		if (perks == null) {
			return 0;
		}
		for (Perk perk : perks) {
			if (perk == null || perk.level() <= 0) {
				continue;
			}
			Integer tier = HOTM_TIER.get(normPerk(perk.id()));
			if (tier != null) {
				best = Math.max(best, tier);
			}
		}
		return best;
	}

	private static List<Perk> parsePerks(JsonObject nodes) {
		List<Perk> out = new ArrayList<>();
		if (nodes == null) {
			return out;
		}
		for (String key : nodes.keySet()) {
			if (key == null || key.startsWith("toggle") || key.endsWith("_toggle")) {
				continue;
			}
			int level = nodeLevel(nodes, key);
			if (level <= 0) {
				continue;
			}
			out.add(new Perk(normPerk(key), pretty(key), level));
		}
		return List.copyOf(out);
	}

	private static int nodeLevel(JsonObject nodes, String key) {
		if (nodes == null || key == null || !nodes.has(key)) {
			return 0;
		}
		JsonElement value = nodes.get(key);
		if (value == null || value.isJsonNull()) {
			return 0;
		}
		if (value.isJsonPrimitive() && value.getAsJsonPrimitive().isBoolean()) {
			return value.getAsBoolean() ? 1 : 0;
		}
		return (int) num(nodes, key);
	}

	private static Farming parseFarming(JsonObject member, JsonObject gardenApi) {
		JsonObject nested = Json.object(member, "garden_player_data");
		if (nested == null) {
			nested = Json.object(member, "garden");
		}
		JsonObject garden = gardenApi != null ? gardenApi : nested;
		int visitors = (int) num(garden, "uniqueVisitors");
		if (visitors == 0) {
			visitors = (int) num(Json.object(garden, "commission_data"), "unique_npcs_served");
		}
		if (visitors == 0) {
			visitors = (int) num(Json.object(nested, "commission_data"), "unique_npcs_served");
		}
		if (visitors == 0) {
			visitors = (int) num(garden, "unique_visitors");
		}
		int level = (int) num(garden, "gardenLevel");
		if (level <= 0) {
			double gardenXp = num(garden, "experience");
			if (gardenXp == 0d) {
				gardenXp = num(garden, "garden_experience");
			}
			if (gardenXp == 0d) {
				gardenXp = num(nested, "garden_experience");
			}
			level = skillFrom("Garden", gardenXp, GARDEN_XP, 15).level();
		}
		JsonObject resources = Json.object(garden, "crops");
		if (resources == null) {
			resources = Json.object(garden, "resources_collected");
		}
		if (resources == null) {
			resources = Json.object(nested, "resources_collected");
		}
		List<Crop> crops = new ArrayList<>();
		crops.add(crop("Wheat", CROP_WHEAT, cropAmount(resources, "wheat", "WHEAT")));
		crops.add(crop("Carrot", CROP_CARROT, cropAmount(resources, "carrot", "CARROT_ITEM", "CARROT")));
		crops.add(crop("Potato", CROP_CARROT, cropAmount(resources, "potato", "POTATO_ITEM", "POTATO")));
		crops.add(crop("Pumpkin", CROP_WHEAT, cropAmount(resources, "pumpkin", "PUMPKIN")));
		crops.add(crop("Melon", CROP_MELON, cropAmount(resources, "melon", "MELON", "MELON_SLICE")));
		crops.add(crop("Mushroom", CROP_WHEAT, cropAmount(resources, "mushroom", "MUSHROOM_COLLECTION", "MUSHROOM")));
		crops.add(crop("Cocoa", CROP_WART, cropAmount(resources, "cocoaBeans", "cocoa_beans", "INK_SACK:3", "COCOA")));
		crops.add(crop("Cactus", CROP_CANE, cropAmount(resources, "cactus", "CACTUS")));
		crops.add(crop("Cane", CROP_CANE, cropAmount(resources, "sugarCane", "sugar_cane", "SUGAR_CANE")));
		crops.add(crop("Wart", CROP_WART, cropAmount(resources, "netherWart", "nether_wart", "NETHER_STALK", "NETHER_WART")));
		return new Farming(visitors, level, List.copyOf(crops));
	}

	private static long cropAmount(JsonObject resources, String... keys) {
		if (resources == null) {
			return 0L;
		}
		for (String key : keys) {
			if (key == null || key.isBlank()) {
				continue;
			}
			double amount = num(resources, key);
			if (amount == 0d) {
				amount = num(resources, key.toUpperCase(Locale.ROOT));
			}
			if (amount == 0d) {
				amount = num(resources, key.toLowerCase(Locale.ROOT));
			}
			if (amount > 0d) {
				return (long) amount;
			}
		}
		return 0L;
	}

	private static Crop crop(String name, long[] table, long amount) {
		int cap = table.length - 1;
		int level = 0;
		for (int i = 1; i < table.length; i++) {
			if (amount >= table[i]) {
				level = i;
			} else {
				break;
			}
		}
		float progress = 1f;
		if (level < cap) {
			double from = table[level];
			double to = table[level + 1];
			progress = to <= from ? 1f : (float) Math.max(0d, Math.min(1d, (amount - from) / (to - from)));
		}
		return new Crop(name, amount, level, cap, progress);
	}

	private static List<Pet> parsePets(JsonObject member) {
		List<Pet> out = new ArrayList<>();
		JsonArray pets = Json.array(Json.object(member, "pets_data"), "pets");
		if (pets == null) {
			pets = Json.array(member, "pets");
		}
		if (pets == null) {
			return out;
		}
		for (JsonElement element : pets) {
			if (element == null || !element.isJsonObject()) {
				continue;
			}
			JsonObject pet = element.getAsJsonObject();
			String type = string(pet, "type");
			if (type.isBlank()) {
				continue;
			}
			String tier = pretty(string(pet, "tier"));
			int level = SkyblockPetLore.level(type, string(pet, "tier"), num(pet, "exp"));
			String held = string(pet, "heldItem");
			int candy = (int) num(pet, "candyUsed");
			out.add(new Pet(pretty(type), type, tier, level, Json.bool(pet, "active"), held, candy, string(pet, "skin"), string(pet, "uniqueId")));
			int rarity = switch (string(pet, "tier").toUpperCase(Locale.ROOT)) {
				case "UNCOMMON" -> 1;
				case "RARE" -> 2;
				case "EPIC" -> 3;
				case "LEGENDARY" -> 4;
				case "MYTHIC" -> 5;
				default -> 0;
			};
			SkyblockLore.request(type.toUpperCase(Locale.ROOT).replace(' ', '_') + ";" + rarity);
		}
		out.sort(Comparator.comparing((Pet pet) -> !pet.active()).thenComparing(Pet::name));
		return out;
	}

	private static List<Collection> parseCollections(JsonObject member) {
		List<Collection> out = new ArrayList<>();
		JsonObject collection = Json.object(member, "collection");
		if (collection == null) {
			collection = Json.object(member, "collections");
		}
		if (collection == null) {
			collection = Json.object(Json.object(member, "player_data"), "collection");
		}
		if (collection == null) {
			return out;
		}
		for (Map.Entry<String, JsonElement> entry : collection.entrySet()) {
			String id = entry.getKey();
			if (id == null || id.isBlank() || "unlocked_coll_tiers".equalsIgnoreCase(id)) {
				continue;
			}
			long amount = collectionAmount(entry.getValue());
			if (amount <= 0L) {
				continue;
			}
			CollectionDef def = collectionDef(id);
			out.add(new Collection(id, itemName(id), def.type(), amount, def.max() > 0L && amount >= def.max()));
		}
		out.sort(Comparator
			.comparingInt((Collection row) -> collectionTypeOrder(row.type()))
			.thenComparing(Comparator.comparingLong(Collection::amount).reversed()));
		return out;
	}

	private static CollectionDef collectionDef(String id) {
		if (id == null || id.isBlank()) {
			return CollectionDef.NONE;
		}
		String key = id.trim().toUpperCase(Locale.ROOT);
		CollectionDef def = COLLECTION_DEFS.get(key);
		if (def != null) {
			return def;
		}
		def = COLLECTION_DEFS.get(key.replace('-', ':'));
		if (def != null) {
			return def;
		}
		return switch (key) {
			case "MUSHROOM", "RED_MUSHROOM", "BROWN_MUSHROOM" -> COLLECTION_DEFS.getOrDefault("MUSHROOM_COLLECTION", CollectionDef.NONE);
			case "GEMSTONE", "GEMSTONES" -> COLLECTION_DEFS.getOrDefault("GEMSTONE_COLLECTION", CollectionDef.NONE);
			case "MITHRIL" -> COLLECTION_DEFS.getOrDefault("MITHRIL_ORE", CollectionDef.NONE);
			case "NETHER_WART", "NETHERWART" -> COLLECTION_DEFS.getOrDefault("NETHER_STALK", CollectionDef.NONE);
			case "COCOA", "COCOA_BEANS" -> COLLECTION_DEFS.getOrDefault("INK_SACK:3", CollectionDef.NONE);
			case "LAPIS", "LAPIS_LAZULI" -> COLLECTION_DEFS.getOrDefault("INK_SACK:4", CollectionDef.NONE);
			case "GUNPOWDER" -> COLLECTION_DEFS.getOrDefault("SULPHUR", CollectionDef.NONE);
			default -> CollectionDef.NONE;
		};
	}

	private static int collectionTypeOrder(String type) {
		if (type == null) {
			return COLLECTION_TYPES.length;
		}
		for (int i = 0; i < COLLECTION_TYPES.length; i++) {
			if (COLLECTION_TYPES[i].equals(type)) {
				return i;
			}
		}
		return COLLECTION_TYPES.length;
	}

	private static Map<String, CollectionDef> collectionDefs() {
		Map<String, CollectionDef> out = new HashMap<>();
		for (String line : COLLECTION_META) {
			String[] bits = line.split("\\|", 3);
			if (bits.length < 3) {
				continue;
			}
			long max = 0L;
			try {
				max = Long.parseLong(bits[2]);
			} catch (NumberFormatException ignored) {
			}
			out.put(bits[1], new CollectionDef(bits[0], max));
		}
		return out;
	}

	private record CollectionDef(String type, long max) {
		static final CollectionDef NONE = new CollectionDef("OTHER", 0L);
	}

	private static long collectionAmount(JsonElement value) {
		if (value == null || value.isJsonNull()) {
			return 0L;
		}
		if (value.isJsonPrimitive()) {
			return Math.max(0L, (long) num(value.getAsJsonPrimitive()));
		}
		if (!value.isJsonObject()) {
			return 0L;
		}
		JsonObject object = value.getAsJsonObject();
		double amount = num(object, "amount");
		if (amount <= 0d) {
			amount = num(object, "collected");
		}
		if (amount <= 0d) {
			amount = num(object, "collection");
		}
		if (amount <= 0d) {
			amount = num(object, "total");
		}
		return Math.max(0L, (long) amount);
	}

	private static JsonElement bagOf(JsonObject inventory, JsonObject member, String name) {
		JsonObject bags = Json.object(inventory, "bag_contents");
		if (bags == null) {
			bags = Json.object(member, "bag_contents");
		}
		if (bags != null && bags.has(name)) {
			return bags.get(name);
		}
		return first(inventory, member, name);
	}

	private static JsonElement first(JsonObject primary, JsonObject fallback, String key) {
		if (primary != null && primary.has(key)) {
			return primary.get(key);
		}
		if (fallback != null && fallback.has(key)) {
			return fallback.get(key);
		}
		if (primary != null && primary.has(key + "_data")) {
			return primary.get(key + "_data");
		}
		if (fallback != null && fallback.has(key + "_data")) {
			return fallback.get(key + "_data");
		}
		return null;
	}

	private static List<Bag> parseEnder(JsonObject inventory, JsonObject member) {
		JsonElement element = first(inventory, member, "ender_chest_contents");
		if (element == null) {
			element = first(inventory, member, "enderchest_contents");
		}
		if (element == null) {
			element = named(inventory, member, "ender_chest", "enderchest");
		}
		Bag all = parseBag("Ender Chest", element, 9, 45);
		if (all.vacant()) {
			return List.of();
		}
		return paginate(all, 45, "Ender");
	}

	private static List<Bag> parseBackpacks(JsonObject inventory, JsonObject member) {
		List<Bag> out = new ArrayList<>();
		JsonObject bags = Json.object(inventory, "backpack_contents");
		if (bags == null) {
			bags = Json.object(member, "backpack_contents");
		}
		if (bags == null) {
			bags = Json.object(inventory, "backpacks");
		}
		if (bags == null) {
			bags = Json.object(member, "backpacks");
		}
		if (bags != null) {
			List<String> keys = new ArrayList<>(bags.keySet());
			keys.sort((a, b) -> Integer.compare(indexKey(a), indexKey(b)));
			int n = 1;
			for (String key : keys) {
				if (key != null && key.toLowerCase(Locale.ROOT).contains("icon")) {
					continue;
				}
				Bag bag = parseBag("Backpack " + n, bags.get(key), 9, 45);
				if (!bag.vacant()) {
					out.add(bag);
					n++;
				}
			}
		}
		if (out.isEmpty()) {
			for (JsonObject parent : new JsonObject[]{inventory, member}) {
				if (parent == null) {
					continue;
				}
				for (String key : parent.keySet()) {
					if (!backpackKey(key)) {
						continue;
					}
					Bag bag = parseBag("Backpack " + (out.size() + 1), parent.get(key), 9, 45);
					if (!bag.vacant()) {
						out.add(bag);
					}
				}
			}
		}
		return out;
	}

	private static JsonElement named(JsonObject primary, JsonObject fallback, String... needles) {
		for (JsonObject parent : new JsonObject[]{primary, fallback}) {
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

	private static boolean backpackKey(String key) {
		if (key == null) {
			return false;
		}
		String lower = key.toLowerCase(Locale.ROOT);
		if (lower.contains("icon")) {
			return false;
		}
		return lower.contains("backpack_contents")
			|| lower.contains("backpack_content")
			|| (lower.contains("backpack") && lower.contains("content"));
	}

	private static int indexKey(String key) {
		if (key == null) {
			return Integer.MAX_VALUE;
		}
		try {
			return Integer.parseInt(key.replaceAll("[^0-9]", "").isBlank() ? "999" : key.replaceAll("[^0-9]", ""));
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
		int pagesN = (int) Math.ceil(size / (double) pageSize);
		for (int p = 0; p < pagesN; p++) {
			List<SlotItem> slice = new ArrayList<>();
			for (int i = 0; i < pageSize; i++) {
				SlotItem item = bag.at(p * pageSize + i);
				slice.add(item.at(i));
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
		if (tag == null && element.isJsonObject()) {
			tag = readNbt(Json.data(element.getAsJsonObject().get("data")));
		}
		List<SlotItem> raw = parseSlotList(tag);
		int size = paddedSize(raw, fallbackSize, columns);
		return new Bag(name, columns, padSlots(raw, size));
	}

	private static List<SlotItem> parseSlotList(CompoundTag root) {
		List<SlotItem> out = new ArrayList<>();
		if (root == null) {
			return out;
		}
		Tag items = root.get("i");
		if (items == null) {
			items = root.get("Items");
		}
		if (items == null) {
			items = root.get("items");
		}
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
			Tag child = list.get(i);
			if (!(child instanceof CompoundTag compound) || compound.isEmpty()) {
				continue;
			}
			SlotItem item = slotItem(compound, i);
			if (!item.empty()) {
				out.add(item);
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
			slot = (int) num(compound, "Slot");
		} else if (compound.contains("slot")) {
			slot = (int) num(compound, "slot");
		}
		String id = itemId(compound);
		List<String> lore = itemLore(compound);
		String name = itemDisplayName(compound);
		if (name.isBlank()) {
			name = itemLabel(compound);
		}
		if ((id == null || id.isBlank()) && (name == null || name.isBlank())) {
			return SlotItem.empty(slot);
		}
		int count = Math.max(1, (int) num(compound, "Count"));
		if (count == 1) {
			count = Math.max(1, (int) num(compound, "count"));
		}
		String valueId = valueId(id == null ? "" : id, extraAttributes(compound));
		return new SlotItem(slot, id == null ? "" : id, name, count, lore, valueId, look(compound));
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
		CompoundTag extra = tag.getCompoundOrEmpty("tag").getCompoundOrEmpty("ExtraAttributes");
		if (extra.isEmpty()) {
			extra = tag.getCompoundOrEmpty("ExtraAttributes");
		}
		if (extra.isEmpty()) {
			extra = tag.getCompoundOrEmpty("components").getCompoundOrEmpty("minecraft:custom_data");
		}
		if (extra.isEmpty()) {
			extra = tag.getCompoundOrEmpty("tag").getCompoundOrEmpty("components").getCompoundOrEmpty("minecraft:custom_data");
		}
		return extra;
	}

	private static String itemId(CompoundTag tag) {
		CompoundTag extra = extraAttributes(tag);
		String id = extra.getStringOr("id", "");
		if (!id.isBlank()) {
			return id;
		}
		return tag.getStringOr("id", "");
	}

	private static String itemDisplayName(CompoundTag tag) {
		CompoundTag display = tag.getCompoundOrEmpty("tag").getCompoundOrEmpty("display");
		if (display.isEmpty()) {
			display = tag.getCompoundOrEmpty("display");
		}
		String name = display.getStringOr("Name", "");
		if (name.isBlank()) {
			CompoundTag components = tag.getCompoundOrEmpty("components");
			if (components.isEmpty()) {
				components = tag.getCompoundOrEmpty("tag").getCompoundOrEmpty("components");
			}
			name = components.getStringOr("minecraft:custom_name", "");
		}
		return unwrapText(name);
	}

	private static List<String> itemLore(CompoundTag tag) {
		List<String> out = new ArrayList<>();
		CompoundTag display = tag.getCompoundOrEmpty("tag").getCompoundOrEmpty("display");
		if (display.isEmpty()) {
			display = tag.getCompoundOrEmpty("display");
		}
		addLore(out, display.get("Lore"));
		if (out.isEmpty()) {
			CompoundTag components = tag.getCompoundOrEmpty("components");
			if (components.isEmpty()) {
				components = tag.getCompoundOrEmpty("tag").getCompoundOrEmpty("components");
			}
			addLore(out, components.get("minecraft:lore"));
		}
		return List.copyOf(out);
	}

	private static void addLore(List<String> out, Tag lore) {
		if (!(lore instanceof ListTag list)) {
			return;
		}
		for (int i = 0; i < list.size() && out.size() < 64; i++) {
			Tag line = list.get(i);
			if (line == null) {
				out.add("");
				continue;
			}
			out.add(unwrapText(line.asString().orElse("")));
		}
	}

	private static String unwrapText(String raw) {
		if (raw == null || raw.isBlank()) {
			return "";
		}
		String text = raw.trim();
		if (text.startsWith("{") && text.contains("\"text\"")) {
			try {
				JsonElement element = JsonParser.parseString(text);
				return unwrapJson(element);
			} catch (Exception ignored) {
			}
		}
		if (text.startsWith("\"") && text.endsWith("\"") && text.length() >= 2) {
			text = text.substring(1, text.length() - 1);
		}
		return text.replace("\\u00a7", "§").replace("\\u00A7", "§");
	}

	private static String unwrapJson(JsonElement element) {
		if (element == null || element.isJsonNull()) {
			return "";
		}
		if (element.isJsonPrimitive()) {
			return element.getAsString();
		}
		if (element.isJsonArray()) {
			StringBuilder out = new StringBuilder();
			for (JsonElement child : element.getAsJsonArray()) {
				out.append(unwrapJson(child));
			}
			return out.toString();
		}
		if (!element.isJsonObject()) {
			return "";
		}
		JsonObject object = element.getAsJsonObject();
		StringBuilder out = new StringBuilder();
		if (object.has("text")) {
			out.append(string(object, "text"));
		}
		if (object.has("extra") && object.get("extra").isJsonArray()) {
			for (JsonElement child : object.getAsJsonArray("extra")) {
				out.append(unwrapJson(child));
			}
		}
		return out.toString();
	}

	private static String valueId(String id, CompoundTag extra) {
		String raw = id == null ? "" : id.trim();
		if (extra != null && !extra.isEmpty()) {
			if ("ENCHANTED_BOOK".equalsIgnoreCase(raw) || "minecraft:enchanted_book".equalsIgnoreCase(raw)) {
				CompoundTag enchants = extra.getCompoundOrEmpty("enchantments");
				String best = "";
				int bestLevel = -1;
				for (String key : enchants.keySet()) {
					int level = (int) num(enchants, key);
					if (level >= bestLevel && key != null && !key.isBlank()) {
						bestLevel = level;
						best = "ENCHANTMENT_" + key.toUpperCase(Locale.ROOT) + ";" + level;
					}
				}
				if (!best.isBlank()) {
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
		}
		return raw;
	}

	private static int paddedSize(List<SlotItem> raw, int fallback, int columns) {
		int max = -1;
		for (SlotItem item : raw) {
			if (item != null && item.slot() > max) {
				max = item.slot();
			}
		}
		int size = max >= 0 ? max + 1 : 0;
		if (size < fallback) {
			size = fallback;
		}
		int cols = Math.max(1, columns);
		if (size % cols != 0) {
			size += cols - (size % cols);
		}
		return Math.min(512, size);
	}

	private static List<SlotItem> padSlots(List<SlotItem> raw, int size) {
		SlotItem[] slots = new SlotItem[size];
		for (int i = 0; i < size; i++) {
			slots[i] = SlotItem.empty(i);
		}
		for (SlotItem item : raw) {
			if (item == null || item.slot() < 0 || item.slot() >= size) {
				continue;
			}
			slots[item.slot()] = item;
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
		CompoundTag extra = tag.getCompoundOrEmpty("tag").getCompoundOrEmpty("ExtraAttributes");
		if (extra.isEmpty()) {
			extra = tag.getCompoundOrEmpty("ExtraAttributes");
		}
		if (extra.isEmpty()) {
			CompoundTag components = tag.getCompoundOrEmpty("components");
			extra = components.getCompoundOrEmpty("minecraft:custom_data");
		}
		String id = extra.getStringOr("id", "");
		if (!id.isBlank()) {
			return itemName(id);
		}
		String vanilla = tag.getStringOr("id", "");
		return vanilla.isBlank() ? "" : pretty(vanilla.replace("minecraft:", ""));
	}

	private static String itemName(String id) {
		SkyblockItems.Entry entry = SkyblockItems.get(id);
		if (entry != null && entry.name() != null && !entry.name().isBlank()) {
			return entry.name();
		}
		return pretty(id);
	}

	private static Skill skill(String name, double xp, int cap, JsonObject soopySkills) {
		return skill(name, xp, cap, SKILL_XP, true, soopySkills);
	}

	private static Skill skill(String name, double xp, int cap, long[] table, boolean overflow, JsonObject soopySkills) {
		Skill computed = skillFrom(name, xp, table, cap, overflow ? Overflow.SKILL : Overflow.NONE);
		JsonObject soopy = Json.object(soopySkills, name.toLowerCase(Locale.ROOT));
		int soopyLevel = (int) num(Json.object(soopy, "over60"), "level");
		if (soopyLevel <= 0) {
			soopyLevel = (int) num(soopy, "level");
		}
		if (soopyLevel > computed.level()) {
			double soopyXp = num(soopy, "xp");
			float progress = (float) num(Json.object(soopy, "over60"), "progress");
			if (progress <= 0f) {
				progress = (float) num(soopy, "progress");
			}
			return new Skill(name, soopyLevel, cap, xp > 0d ? xp : soopyXp, Math.max(0f, Math.min(1f, progress)));
		}
		return computed;
	}

	private static Skill dungeonFrom(String name, double xp, JsonObject soopyDungeons) {
		Skill computed = skillFrom(name, xp, CATA_XP, 50, Overflow.DUNGEON);
		if ("Catacombs".equals(name)) {
			double listed = num(soopyDungeons, "catacombs_level");
			int soopyLevel = (int) Math.floor(listed);
			if (soopyLevel > computed.level()) {
				return new Skill(name, soopyLevel, 50, xp, (float) Math.max(0d, Math.min(1d, listed - soopyLevel)));
			}
		}
		return computed;
	}

	private static Skill skillFrom(String name, double xp, long[] table, int cap) {
		return skillFrom(name, xp, table, cap, Overflow.NONE);
	}

	private static Skill skillFrom(String name, double xp, long[] table, int cap, Overflow overflow) {
		int highest = table == null ? 0 : table.length - 1;
		int level = 0;
		for (int i = 1; i <= highest; i++) {
			if (xp >= table[i]) {
				level = i;
			} else {
				break;
			}
		}
		float progress = 1f;
		if (level < highest) {
			double from = table[level];
			double to = table[level + 1];
			progress = to <= from ? 1f : (float) Math.max(0d, Math.min(1d, (xp - from) / (to - from)));
		} else if (overflow == Overflow.DUNGEON) {
			double extra = Math.max(0d, xp - table[highest]);
			int more = (int) Math.floor(extra / CATA_OVERFLOW);
			level += more;
			progress = (float) ((extra - more * (double) CATA_OVERFLOW) / CATA_OVERFLOW);
		} else if (overflow == Overflow.SKILL && highest >= 2) {
			double extra = Math.max(0d, xp - table[highest]);
			double step = table[highest] - table[highest - 1];
			int safety = 0;
			while (extra >= step && safety++ < 400) {
				extra -= step;
				level++;
				step += 300_000d;
			}
			progress = step <= 0d ? 1f : (float) Math.max(0d, Math.min(1d, extra / step));
		}
		if (overflow == Overflow.NONE) {
			level = Math.min(level, cap);
		}
		return new Skill(name, level, cap, xp, progress);
	}

	private static Slayer slayer(String name, JsonObject bosses, JsonObject soopySlayer, String key, int[] table) {
		JsonObject boss = Json.object(bosses, key);
		double xp = num(boss, "xp");
		if (xp <= 0d) {
			xp = num(Json.object(soopySlayer, key), "xp");
		}
		int level = slayerLevel(xp, table);
		level = Math.max(level, claimedSlayer(boss));
		JsonObject extra = Json.object(soopySlayer, key);
		level = Math.max(level, (int) num(extra, "level"));
		level = Math.max(level, (int) num(extra, "claimed_level"));
		return new Slayer(name, level, xp);
	}

	private static int slayerLevel(double xp, int[] table) {
		int level = 0;
		if (table == null) {
			return 0;
		}
		for (int i = 0; i < table.length; i++) {
			if (xp >= table[i]) {
				level = i + 1;
			} else {
				break;
			}
		}
		return level;
	}

	private static int claimedSlayer(JsonObject boss) {
		int best = (int) num(boss, "claimed_level");
		JsonObject claimed = Json.object(boss, "claimed_levels");
		if (claimed == null) {
			return best;
		}
		for (String key : claimed.keySet()) {
			if (key == null || !claimedOn(claimed, key)) {
				continue;
			}
			String digits = key.replaceAll("\\D+", "");
			if (!digits.isEmpty()) {
				try {
					best = Math.max(best, Integer.parseInt(digits));
				} catch (NumberFormatException ignored) {
				}
			}
		}
		return best;
	}

	private static boolean claimedOn(JsonObject claimed, String key) {
		if (claimed == null || key == null || !claimed.has(key)) {
			return false;
		}
		JsonElement value = claimed.get(key);
		if (value == null || !value.isJsonPrimitive()) {
			return false;
		}
		JsonPrimitive primitive = value.getAsJsonPrimitive();
		if (primitive.isBoolean()) {
			return primitive.getAsBoolean();
		}
		if (primitive.isNumber()) {
			return primitive.getAsDouble() > 0d;
		}
		return "true".equalsIgnoreCase(primitive.getAsString());
	}

	private static double skillXp(JsonObject experience, JsonObject member, JsonObject soopySkills, String soopyKey, String modern, String legacy) {
		double xp = num(experience, modern);
		if (xp == 0d) {
			xp = num(member, legacy);
		}
		if (xp == 0d) {
			xp = num(Json.object(soopySkills, soopyKey), "xp");
		}
		return xp;
	}

	private static JsonObject memberIn(JsonObject profile, String compact) {
		JsonObject members = Json.object(profile, "members");
		if (members == null) {
			return null;
		}
		JsonObject direct = Json.object(members, compact);
		if (direct != null) {
			return direct;
		}
		for (Map.Entry<String, JsonElement> entry : members.entrySet()) {
			if (compact(entry.getKey()).equals(compact) && entry.getValue() != null && entry.getValue().isJsonObject()) {
				return entry.getValue().getAsJsonObject();
			}
		}
		return null;
	}

	private static CompoundTag readNbt(String data) {
		if (data == null || data.isBlank()) {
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

	private static String string(JsonObject object, String key) {
		if (object == null || key == null || !object.has(key)) {
			return "";
		}
		JsonElement value = object.get(key);
		if (value == null || !value.isJsonPrimitive()) {
			return "";
		}
		return value.getAsString();
	}

	private static double num(JsonObject object, String key) {
		if (object == null || key == null || !object.has(key)) {
			return 0d;
		}
		JsonElement value = object.get(key);
		if (value == null || !value.isJsonPrimitive()) {
			return 0d;
		}
		JsonPrimitive primitive = value.getAsJsonPrimitive();
		return num(primitive);
	}

	private static double num(JsonPrimitive primitive) {
		if (primitive == null) {
			return 0d;
		}
		if (primitive.isNumber()) {
			return primitive.getAsDouble();
		}
		if (primitive.isString()) {
			try {
				return Double.parseDouble(primitive.getAsString());
			} catch (NumberFormatException ignored) {
				return 0d;
			}
		}
		return 0d;
	}

	private static double num(CompoundTag tag, String key) {
		if (tag == null || key == null || !tag.contains(key)) {
			return 0d;
		}
		try {
			return tag.getDoubleOr(key, tag.getIntOr(key, 0));
		} catch (Exception ignored) {
			return 0d;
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
				JsonObject products = Json.object(root, "products");
				if (products == null) {
					return;
				}
				for (String id : products.keySet()) {
					JsonObject quick = Json.object(Json.object(products, id), "quick_status");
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
				if (value <= 0d) {
					continue;
				}
				String key = id.toUpperCase(Locale.ROOT);
				next.merge(key, value, Math::max);
			}
		});
	}

	private static double bagWorth(Bag bag) {
		if (bag == null || bag.slots() == null) {
			return 0d;
		}
		double total = 0d;
		for (SlotItem item : bag.slots()) {
			if (item == null || item.empty()) {
				continue;
			}
			total += priceOf(item.priceId()) * Math.max(1, item.count());
		}
		return total;
	}

	private static double sackWorth(JsonObject member, JsonObject inventory) {
		JsonObject sacks = Json.object(member, "sacks_counts");
		if (sacks == null) {
			sacks = Json.object(inventory, "sacks_counts");
		}
		if (sacks == null) {
			sacks = Json.object(Json.object(member, "sacks"), "counts");
		}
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
		JsonObject essence = Json.object(currencies, "essence");
		if (essence == null) {
			return 0d;
		}
		double total = 0d;
		for (String key : essence.keySet()) {
			JsonObject entry = Json.object(essence, key);
			double amount = entry != null ? num(entry, "current") : num(essence, key);
			if (amount <= 0d) {
				continue;
			}
			String id = key.toUpperCase(Locale.ROOT);
			if (!id.startsWith("ESSENCE")) {
				id = "ESSENCE_" + id;
			}
			total += priceOf(id) * amount;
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
		if (value != null) {
			return value;
		}
		if (key.startsWith("STARRED_")) {
			value = lookupPrice(key.substring(8));
			if (value != null) {
				return value;
			}
		}
		int plus = key.indexOf('+');
		if (plus > 0) {
			value = lookupPrice(key.substring(0, plus));
			if (value != null) {
				return value;
			}
		}
		int dash = key.indexOf('-');
		if (dash > 0) {
			value = lookupPrice(key.substring(0, dash));
			if (value != null) {
				return value;
			}
		}
		return 0d;
	}

	private static Double lookupPrice(String key) {
		if (key == null || key.isBlank()) {
			return null;
		}
		Double value = PRICES.get(key);
		if (value != null) {
			return value;
		}
		if (key.contains(":")) {
			value = PRICES.get(key.replace(':', ';'));
			if (value != null) {
				return value;
			}
		}
		if (key.startsWith("PET_")) {
			return PRICES.get(key.substring(4));
		}
		return PRICES.get("PET_" + key);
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
			HttpResponse<String> response = HTTP.send(request, HttpResponse.BodyHandlers.ofString());
			if (response.statusCode() < 200 || response.statusCode() >= 300) {
				Stray.LOGGER.warn("SkyHelper networth returned HTTP {}", response.statusCode());
				return 0d;
			}
			JsonObject root = JsonParser.parseString(response.body()).getAsJsonObject();
			JsonObject nw = Json.object(root, "networth");
			double total = num(nw, "networth");
			if (total <= 0d) {
				total = num(root, "networth");
			}
			return total;
		} catch (Exception exception) {
			Stray.LOGGER.warn("SkyHelper networth lookup failed", exception);
			return 0d;
		}
	}

	private static void applySkyhelper(int gen, String compact, JsonObject root) {
		if (stale(gen) || !isHypixelProfiles(root)) {
			return;
		}
		Snapshot current = snapshot;
		if (current == null || current.profiles().isEmpty() || compact == null) {
			return;
		}
		Profile selected = current.current();
		if (selected == null) {
			return;
		}
		JsonObject profile = dumpProfile(root, selected.id());
		JsonObject member = memberIn(profile, compact);
		double bank = num(Json.object(profile, "banking"), "balance");
		if (bank <= 0d) {
			bank = selected.bank();
		}
		double net = skyhelperNetworth(member, bank);
		if (net <= 0d || stale(gen)) {
			return;
		}
		current = snapshot;
		if (current == null || current.profiles().isEmpty()) {
			return;
		}
		List<Profile> next = new ArrayList<>();
		for (Profile profileRow : current.profiles()) {
			if (profileRow != null && selected.id().equalsIgnoreCase(profileRow.id())) {
				double items = Math.max(0d, net - profileRow.purse() - profileRow.bank());
				next.add(profileRow.withNetworth(items, net));
			} else {
				next.add(profileRow);
			}
		}
		if (!next.isEmpty()) {
			snapshot = current.withProfiles(next);
		}
	}

	private static JsonObject dumpProfile(JsonObject root, String profileId) {
		if (!isHypixelProfiles(root)) {
			return null;
		}
		String want = compact(profileId);
		for (JsonElement element : root.getAsJsonArray("profiles")) {
			if (element == null || !element.isJsonObject()) {
				continue;
			}
			JsonObject profile = element.getAsJsonObject();
			if (want.isBlank() || want.equals(compact(string(profile, "profile_id")))) {
				return profile;
			}
		}
		return null;
	}

	private static String normPerk(String id) {
		return id == null ? "" : id.trim().toLowerCase(Locale.ROOT).replace('-', '_').replace(' ', '_');
	}

	private static boolean samePerk(String have, String want) {
		String left = normPerk(have);
		String right = normPerk(want);
		if (left.isEmpty() || right.isEmpty()) {
			return false;
		}
		return left.equals(right) || perkAlias(left).equals(right) || perkAlias(right).equals(left);
	}

	public static String perkAlias(String id) {
		return switch (normPerk(id)) {
			case "speedy_mineman" -> "mining_speed_2";
			case "mining_speed_2" -> "speedy_mineman";
			case "fortunate_mineman" -> "mining_fortune_2";
			case "mining_fortune_2" -> "fortunate_mineman";
			case "gifts_from_above" -> "gifts_from_the_departed";
			case "gifts_from_the_departed" -> "gifts_from_above";
			case "pickobulus" -> "pickaxe_toss";
			case "pickaxe_toss" -> "pickobulus";
			case "sky_mall" -> "daily_effect";
			case "daily_effect" -> "sky_mall";
			case "luck_of_the_cave" -> "random_event";
			case "random_event" -> "luck_of_the_cave";
			case "seasoned_mineman" -> "mining_experience";
			case "mining_experience" -> "seasoned_mineman";
			case "gem_lover" -> "fortunate";
			case "fortunate" -> "gem_lover";
			case "special_0" -> "core_of_the_mountain";
			case "core_of_the_mountain" -> "special_0";
			case "quick_forge" -> "forge_time";
			case "forge_time" -> "quick_forge";
			case "warm_heart" -> "warm_hearted";
			case "warm_hearted" -> "warm_heart";
			case "dead_mans_chest" -> "hungry_for_more";
			case "hungry_for_more" -> "dead_mans_chest";
			default -> normPerk(id);
		};
	}

	private static Map<String, Integer> hotmTiers() {
		Map<String, Integer> out = new HashMap<>();
		out.put("mining_speed", 1);
		out.put("mining_speed_boost", 2);
		out.put("precision_mining", 2);
		out.put("mining_fortune", 2);
		out.put("titanium_insanium", 2);
		out.put("pickaxe_toss", 2);
		out.put("pickobulus", 2);
		out.put("random_event", 3);
		out.put("luck_of_the_cave", 3);
		out.put("efficient_miner", 3);
		out.put("forge_time", 3);
		out.put("quick_forge", 3);
		out.put("daily_effect", 4);
		out.put("sky_mall", 4);
		out.put("old_school", 4);
		out.put("professional", 4);
		out.put("mole", 4);
		out.put("fortunate", 4);
		out.put("gem_lover", 4);
		out.put("mining_experience", 4);
		out.put("seasoned_mineman", 4);
		out.put("front_loaded", 4);
		out.put("daily_grind", 5);
		out.put("special_0", 5);
		out.put("core_of_the_mountain", 5);
		out.put("daily_powder", 5);
		out.put("anomalous_desire", 6);
		out.put("blockhead", 6);
		out.put("subterranean_fisher", 6);
		out.put("keep_it_cool", 6);
		out.put("lonesome_miner", 6);
		out.put("great_explorer", 6);
		out.put("maniac_miner", 6);
		out.put("mining_speed_2", 7);
		out.put("speedy_mineman", 7);
		out.put("powder_buff", 7);
		out.put("mining_fortune_2", 7);
		out.put("fortunate_mineman", 7);
		out.put("miners_blessing", 8);
		out.put("no_stone_unturned", 8);
		out.put("strong_arm", 8);
		out.put("steady_hand", 8);
		out.put("warm_hearted", 8);
		out.put("warm_heart", 8);
		out.put("surveyor", 8);
		out.put("mineshaft_mayhem", 8);
		out.put("metal_head", 9);
		out.put("rags_to_riches", 9);
		out.put("eager_adventurer", 9);
		out.put("gemstone_infusion", 10);
		out.put("crystalline", 10);
		out.put("gifts_from_the_departed", 10);
		out.put("gifts_from_above", 10);
		out.put("mining_master", 10);
		out.put("hungry_for_more", 10);
		out.put("dead_mans_chest", 10);
		out.put("vanguard_seeker", 10);
		out.put("sheer_force", 10);
		return Map.copyOf(out);
	}

	private static long statCount(JsonObject stats, String key) {
		if (stats == null || key == null || !stats.has(key)) {
			return 0L;
		}
		JsonElement value = stats.get(key);
		if (value == null || value.isJsonNull()) {
			return 0L;
		}
		if (value.isJsonPrimitive()) {
			return (long) num(stats, key);
		}
		if (!value.isJsonObject()) {
			return 0L;
		}
		JsonObject object = value.getAsJsonObject();
		double total = num(object, "total");
		if (total > 0d) {
			return (long) total;
		}
		double sum = 0d;
		for (String name : object.keySet()) {
			JsonElement child = object.get(name);
			if (child != null && child.isJsonPrimitive()) {
				sum += num(object, name);
			}
		}
		return (long) sum;
	}

	private static String pretty(String raw) {
		if (raw == null || raw.isBlank()) {
			return "";
		}
		String cleaned = raw.replace("minecraft:", "").replace('_', ' ').trim();
		StringBuilder out = new StringBuilder(cleaned.length());
		boolean cap = true;
		for (int i = 0; i < cleaned.length(); i++) {
			char ch = cleaned.charAt(i);
			if (ch == ' ') {
				out.append(ch);
				cap = true;
				continue;
			}
			out.append(cap ? Character.toUpperCase(ch) : Character.toLowerCase(ch));
			cap = false;
		}
		return out.toString();
	}

	private static String encode(String value) {
		return URLEncoder.encode(value, StandardCharsets.UTF_8);
	}

	private static String compact(UUID uuid) {
		return uuid == null ? "" : uuid.toString().replace("-", "").toLowerCase(Locale.ROOT);
	}

	private static String compact(String value) {
		return value == null ? "" : value.replace("-", "").toLowerCase(Locale.ROOT);
	}

	private static UUID uuidOf(String raw) {
		String compact = compact(raw);
		if (compact.length() != 32) {
			return null;
		}
		try {
			return UUID.fromString(
				compact.substring(0, 8) + "-"
					+ compact.substring(8, 12) + "-"
					+ compact.substring(12, 16) + "-"
					+ compact.substring(16, 20) + "-"
					+ compact.substring(20)
			);
		} catch (IllegalArgumentException ignored) {
			return null;
		}
	}

	private static UUID uuidOf(Minecraft client) {
		if (client == null) {
			return null;
		}
		Player player = client.player;
		if (player != null) {
			return player.getUUID();
		}
		if (client.getUser() != null) {
			return client.getUser().getProfileId();
		}
		return null;
	}

	private static String localName(Minecraft client) {
		if (client == null) {
			return "";
		}
		if (client.player != null) {
			return client.player.getGameProfile().name();
		}
		if (client.getUser() != null) {
			return client.getUser().getName();
		}
		return "";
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
		JsonObject profiles = Json.object(Json.object(soopy, "data"), "profiles");
		if (profiles == null) {
			return null;
		}
		JsonObject match = Json.object(profiles, compact(profileId));
		if (match == null && cute != null && !cute.isBlank()) {
			for (String key : profiles.keySet()) {
				JsonObject profile = Json.object(profiles, key);
				if (cute.equalsIgnoreCase(string(profile, "cute_name"))) {
					match = profile;
					break;
				}
			}
		}
		if (match == null) {
			JsonObject stats = Json.object(Json.object(soopy, "data"), "stats");
			match = Json.object(profiles, string(stats, "currentProfileId"));
		}
		return Json.object(Json.object(match, "members"), compact);
	}

	private static double skyhelperNetworth(JsonObject member) {
		JsonObject nw = Json.object(member, "skyhelperNetworth");
		if (nw == null) {
			nw = Json.object(member, "networth");
		}
		double total = num(nw, "total");
		if (total <= 0d) {
			total = num(nw, "networth");
		}
		return total;
	}

	private static boolean skyhelperHasCoins(JsonObject member) {
		JsonObject cats = Json.object(Json.object(member, "skyhelperNetworth"), "categories");
		return num(Json.object(cats, "coins"), "total") > 0d;
	}

	private static String taggedName(String name, JsonObject soopyPlayer, Profile profile) {
		String raw = name == null || name.isBlank() ? "?" : name;
		JsonObject stats = Json.object(Json.object(soopyPlayer, "data"), "stats");
		String prefix = string(stats, "nameWithPrefix");
		if (prefix.isBlank()) {
			prefix = string(stats, "prefixCalculated") + raw;
		}
		if (prefix.isBlank()) {
			prefix = raw;
		}
		int level = profile == null ? 0 : profile.skyblockLevel();
		if (level <= 0) {
			return prefix;
		}
		return "§8[" + levelColor(level) + level + "§8] " + prefix;
	}

	public static String levelColor(int level) {
		if (level >= 480) {
			return "§4";
		}
		if (level >= 440) {
			return "§c";
		}
		if (level >= 400) {
			return "§6";
		}
		if (level >= 360) {
			return "§5";
		}
		if (level >= 320) {
			return "§d";
		}
		if (level >= 280) {
			return "§9";
		}
		if (level >= 240) {
			return "§3";
		}
		if (level >= 200) {
			return "§b";
		}
		if (level >= 160) {
			return "§2";
		}
		if (level >= 120) {
			return "§a";
		}
		if (level >= 80) {
			return "§e";
		}
		if (level >= 40) {
			return "§f";
		}
		return "§7";
	}

	private record Resolved(String name, UUID uuid, String skinValue, String skinSignature) {
	}
}
