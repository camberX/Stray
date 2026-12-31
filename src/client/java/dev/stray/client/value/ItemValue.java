package dev.stray.client.value;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * What a SkyBlock item is worth with everything on it: base item, enchants, stars, gems, drill and
 * rod parts, skins, dyes, runes, and for pets their exact XP, held item and skin. Works on the
 * item's data as JSON and knows nothing about Minecraft, so it can be tested on its own.
 *
 * <p>The rules are ported from SkyHelper-Networth (https://github.com/Altpapier/SkyHelper-Networth,
 * MIT License, Copyright (c) 2022 Altpapier).
 */
public final class ItemValue {
	/** An upgrade counts for what it adds to the selling price. */
	public static final int RESALE = 0;
	/** An upgrade counts for what it costs to buy. */
	public static final int FULL_COST = 1;

	/** One line of the breakdown. {@code known} is false when there is no price for it. */
	public record Part(String name, double price, boolean known) {
	}

	/** {@code total} is for the whole stack; {@code name} replaces the item's own name if not null. */
	public record Result(double total, List<Part> parts, String name, boolean missingParts) {
	}

	/** Prices by id (upper case), and Hypixel's item list by id. */
	public record Data(Map<String, Double> prices, Map<String, JsonObject> items) {
		public double price(String id) {
			Double value = id == null ? null : prices.get(id.toUpperCase(Locale.ROOT));
			return value == null ? 0.0 : value;
		}
	}

	private static final Map<String, Double> WORTH = Map.ofEntries(
		Map.entry("enrichment", 0.5), Map.entry("farmingForDummies", 0.5), Map.entry("overclocker", 0.9), Map.entry("powerScroll", 0.5),
		Map.entry("woodSingularity", 0.5), Map.entry("artOfWar", 0.6), Map.entry("fumingPotatoBook", 0.6), Map.entry("gemstoneSlots", 0.6),
		Map.entry("runes", 0.6), Map.entry("transmission", 0.7), Map.entry("sackInASack", 0.7), Map.entry("essence", 0.75), Map.entry("silex", 0.75),
		Map.entry("artOfPeace", 0.8), Map.entry("powderCoating", 0.8), Map.entry("enchantUpgrades", 0.8), Map.entry("jalapeno", 0.8),
		Map.entry("manaDisintegrator", 0.8), Map.entry("recombobulator", 0.8), Map.entry("thunder", 0.8), Map.entry("enchantments", 0.85),
		Map.entry("booster", 0.8), Map.entry("dye", 0.9), Map.entry("gemstoneChambers", 0.9), Map.entry("skin", 0.8)
	);
	private static final Map<String, Double> ENCHANT_WORTH = Map.of(
		"COUNTER_STRIKE", 0.2, "BIG_BRAIN", 0.35, "ULTIMATE_INFERNO", 0.35, "OVERLOAD", 0.35, "ULTIMATE_SOUL_EATER", 0.35, "ULTIMATE_FATAL_TEMPO", 0.65
	);
	/** Enchants the item already comes with. */
	private static final Map<String, Set<String>> BUILT_IN_ENCHANTS = Map.of(
		"BONE_BOOMERANG", Set.of("OVERLOAD", "POWER", "ULTIMATE_SOUL_EATER"),
		"DEATH_BOW", Set.of("OVERLOAD", "POWER", "ULTIMATE_SOUL_EATER"),
		"GARDENING_AXE", Set.of("REPLENISH"), "GARDENING_HOE", Set.of("REPLENISH"),
		"ADVANCED_GARDENING_AXE", Set.of("REPLENISH"), "ADVANCED_GARDENING_HOE", Set.of("REPLENISH")
	);
	/** Enchants that level up with use: only the first level is bought. */
	private static final Set<String> STACKING = Set.of("EXPERTISE", "COMPACT", "ABSORB", "CULTIVATING", "CHAMPION", "HECATOMB", "TOXOPHILITE");
	private static final Set<String> NO_SILEX = Set.of("PROMISING_SPADE", "PROMISING_AXE");
	/** enchant, upgrade item, the level it gives. */
	private static final String[][] ENCHANT_UPGRADES = {
		{"SCAVENGER", "GOLDEN_BOUNTY", "6"}, {"PESTERMINATOR", "PESTHUNTING_GUIDE", "6"}, {"LUCK_OF_THE_SEA", "GOLD_BOTTLE_CAP", "7"},
		{"PISCARY", "TROUBLED_BUBBLE", "7"}, {"FRAIL", "SEVERED_PINCER", "7"}, {"SPIKED_HOOK", "OCTOPUS_TENDRIL", "7"},
		{"CHARM", "CHAIN_END_TIMES", "6"}, {"SMITE", "SEVERED_HAND", "7"}, {"ENDER_SLAYER", "ENDSTONE_IDOL", "7"},
		{"BANE_OF_ARTHROPODS", "ENSNARED_SNAIL", "7"}, {"VENOMOUS", "FATEFUL_STINGER", "7"}, {"THORNS", "PRICKLY_CREEPER", "4"},
		{"SCUBA", "VIBRANT_CORAL", "6"}, {"FOREST_PLEDGE", "WATER_HYACINTH", "6"}, {"KARMA", "FORESTS_FAVOR", "6"},
		{"STEALTH", "DISTANT_ECHO", "6"}, {"BUTCHER", "NATURE_SPIRIT", "7"}, {"CRITICAL", "POINTY_EYE", "7"}
	};
	private static final Set<String> TURBO = Set.of("TURBO_WHEAT", "TURBO_CARROT", "TURBO_POTATO", "TURBO_PUMPKIN", "TURBO_MELON", "TURBO_MUSHROOMS",
		"TURBO_COCOA", "TURBO_CACTI", "TURBO_CANE", "TURBO_WARTS", "TURBO_SUNFLOWER", "TURBO_MOONFLOWER", "TURBO_ROSE");
	private static final String[] MASTER_STARS = {"FIRST_MASTER_STAR", "SECOND_MASTER_STAR", "THIRD_MASTER_STAR", "FOURTH_MASTER_STAR", "FIFTH_MASTER_STAR"};
	private static final Set<String> RECOMB_CATEGORIES = Set.of("ACCESSORY", "NECKLACE", "GLOVES", "BRACELET", "BELT", "CLOAK", "VACUUM");
	private static final Set<String> RECOMB_IDS = Set.of("DIVAN_HELMET", "DIVAN_CHESTPLATE", "DIVAN_LEGGINGS", "DIVAN_BOOTS", "FERMENTO_HELMET",
		"FERMENTO_CHESTPLATE", "FERMENTO_LEGGINGS", "FERMENTO_BOOTS", "SHADOW_ASSASSIN_CLOAK", "STARRED_SHADOW_ASSASSIN_CLOAK");
	/** Gem slots that take several kinds of gem: the kind is stored beside them. */
	private static final Set<String> MIXED_SLOTS = Set.of("COMBAT", "OFFENSIVE", "DEFENSIVE", "MINING", "UNIVERSAL", "CHISEL");
	private static final List<String> KUUDRA_TIERS = List.of("", "HOT_", "BURNING_", "FIERY_", "INFERNAL_");
	private static final Set<String> COLOURED_HATS = Set.of("PARTY_HAT_CRAB", "PARTY_HAT_CRAB_ANIMATED", "BALLOON_HAT_2024", "BALLOON_HAT_2025");
	private static final Set<String> COSMETIC_IDS = Set.of("ANCIENT_ELEVATOR", "BEDROCK", "CREATIVE_MIND", "DCTR_SPACE_HELM", "DEAD_BUSH_OF_LOVE",
		"DUECES_BUILDER_CLAY", "GAME_BREAKER", "POTATO_BASKET");
	/** Plain counters: item data key, item id, worth, name. */
	private static final String[][] COUNTERS = {
		{"sack_pss", "POCKET_SACK_IN_A_SACK", "sackInASack"}, {"wood_singularity_count", "WOOD_SINGULARITY", "woodSingularity"},
		{"jalapeno_count", "JALAPENO_BOOK", "jalapeno"}, {"tuned_transmission", "TRANSMISSION_TUNER", "transmission"},
		{"mana_disintegrator_count", "MANA_DISINTEGRATOR", "manaDisintegrator"}, {"art_of_war_count", "THE_ART_OF_WAR", "artOfWar"},
		{"artOfPeaceApplied", "THE_ART_OF_PEACE", "artOfPeace"}, {"farming_for_dummies_count", "FARMING_FOR_DUMMIES", "farmingForDummies"},
		{"polarvoid", "POLARVOID_BOOK", ""}, {"levelable_overclocks", "OVERCLOCKER_3000", "overclocker"}
	};
	private static final String[] DRILL_PARTS = {"drill_part_engine", "drill_part_fuel_tank", "drill_part_upgrade_module"};
	private static final String[] ROD_PARTS = {"line", "hook", "sinker"};
	private static final Map<String, String> REFORGES = pairs(
		"stiff", "HARDENED_WOOD", "trashy", "OVERFLOWING_TRASH_CAN", "salty", "SALT_CUBE", "aote_stone", "AOTE_STONE",
		"blazing", "BLAZEN_SPHERE", "waxed", "BLAZE_WAX", "rooted", "BURROWING_SPORES", "calcified", "CALCIFIED_HEART",
		"candied", "CANDY_CORN", "perfect", "DIAMOND_ATOM", "fleet", "DIAMONITE", "fabled", "DRAGON_CLAW",
		"spiked", "DRAGON_SCALE", "royal", "DWARVEN_TREASURE", "warped", "ENDSTONE_GEODE", "coldfusion", "ENTROPY_SUPPRESSOR",
		"blooming", "FLOWERING_BOUQUET", "fanged", "FULL_JAW_FANGING_KIT", "jaded", "JADERALD", "jerry_stone", "JERRY_STONE",
		"magnetic", "LAPIS_CRYSTAL", "earthy", "LARGE_WALNUT", "groovy", "MANGROVE_GEM", "fortified", "METEOR_SHARD",
		"gilded", "MIDAS_JEWEL", "cubic", "MOLTEN_CUBE", "moonglade", "MOONGLADE_JEWEL", "lunar", "MOONSTONE",
		"necrotic", "NECROMANCER_BROOCH", "fruitful", "ONYX", "precise", "OPTICAL_LENS", "mossy", "OVERGROWN_GRASS",
		"pitchin", "PITCHIN_KOI", "undead", "PREMIUM_FLESH", "blood_soaked", "PRESUMED_GALLON_OF_RED_PAINT", "mithraic", "PURE_MITHRIL",
		"reinforced", "RARE_DIAMOND", "ridiculous", "RED_NOSE", "loving", "RED_SCARF", "auspicious", "ROCK_GEMSTONE",
		"treacherous", "RUSTY_ANCHOR", "headstrong", "SALMON_OPAL", "strengthened", "SEARING_STONE", "glistening", "SHINY_PRISM",
		"bustling", "SKYMART_BROCHURE", "spiritual", "SPIRIT_DECOY", "squeaky", "SQUEAKY_TOY", "sunny", "SUNSTONE",
		"suspicious", "SUSPICIOUS_VIAL", "snowy", "TERRY_SNOWGLOBE", "dimensional", "TITANIUM_TESSERACT", "ambered", "AMBER_MATERIAL",
		"beady", "BEADY_EYES", "blessed", "BLESSED_FRUIT", "bulky", "BULKY_STONE", "buzzing", "CLIPPED_WINGS",
		"erudite", "DAEDALUS_NOTES", "submerged", "DEEP_SEA_ORB", "renowned", "DRAGON_HORN", "festive", "FROZEN_BAUBLE",
		"giant", "GIANT_TOOTH", "lustrous", "GLEAMING_CRYSTAL", "bountiful", "GOLDEN_BALL", "chomp", "KUUDRA_MANDIBLE",
		"lucky", "LUCKY_DICE", "mantid", "MANTID_CLAW", "stellar", "PETRIFIED_STARFALL", "scraped", "POCKET_ICEBERG",
		"ancient", "PRECURSOR_GEAR", "refined", "REFINED_AMBER", "empowered", "SADAN_BROOCH", "withered", "WITHER_BLOOD",
		"glacial", "FRIGID_HUSK", "heated", "HOT_STUFF", "blood_shot", "SHRIVELED_CORNEA", "overpriced", "OVERPRICED_DRINK",
		"deep_fried", "HASHBROWN", "geometric", "GEOMETRIC_ODDITY", "thorny", "BLOOMING_THORNS", "sticky", "EXTREMELY_MILD_ADHESIVE",
		"majestic", "MORNING_DEW", "marshy", "MARSHROOM", "oxidizing", "OXIDIZING_SUBSTANCE", "lively", "LIVING_ALLOY",
		"slimy", "SLIMERALD", "polished", "CROSSGUARD_POLISH", "dirty", "DIRT_BOTTLE", "moil", "MOIL_LOG",
		"toil", "TOIL_LOG", "greater_spook", "BOO_STONE", "knowledgeable", "WATERMENS_ENCYCLOPEDIA", "tangled", "GORDIAN_KNOT",
		"slippery", "BLADE_OIL"
	);

	private static final List<String> TIERS = List.of("COMMON", "UNCOMMON", "RARE", "EPIC", "LEGENDARY", "MYTHIC", "DIVINE", "SPECIAL", "VERY_SPECIAL", "ULTIMATE");
	private static final Map<String, Integer> PET_OFFSET = Map.of("COMMON", 0, "UNCOMMON", 6, "RARE", 11, "EPIC", 16);
	private static final Set<String> PETS_TO_200 = Set.of("GOLDEN_DRAGON", "JADE_DRAGON", "ROSE_DRAGON");
	private static final Set<String> CANDY_PROOF = Set.of("ENDER_DRAGON", "GOLDEN_DRAGON", "SCATHA", "JADE_DRAGON", "ROSE_DRAGON");
	/** XP from each pet level to the next; every level after these takes {@link #PET_LEVEL_LAST}. */
	private static final int[] PET_LEVELS = {
		100, 110, 120, 130, 145, 160, 175, 190, 210, 230, 250, 275, 300, 330, 360, 400,
		440, 490, 540, 600, 660, 730, 800, 880, 960, 1050, 1150, 1260, 1380, 1510, 1650, 1800,
		1960, 2130, 2310, 2500, 2700, 2920, 3160, 3420, 3700, 4000, 4350, 4750, 5200, 5700, 6300, 7000,
		7800, 8700, 9700, 10800, 12000, 13300, 14700, 16200, 17800, 19500, 21300, 23200, 25200, 27400, 29800, 32400,
		35200, 38200, 41400, 44800, 48400, 52200, 56200, 60400, 64800, 69400, 74200, 79200, 84700, 90700, 97200, 104200,
		111700, 119700, 128200, 137200, 146700, 156700, 167700, 179700, 192700, 206700, 221700, 237700, 254700, 272700, 291700, 311700,
		333700, 357700, 383700, 411700, 441700, 476700, 516700, 561700, 611700, 666700, 726700, 791700, 861700, 936700, 1016700, 1101700,
		1191700, 1286700, 1386700, 1496700, 1616700, 1746700
	};
	private static final int PET_LEVEL_LAST = 1886700;
	private static final int PET_LEVEL_COUNT = 219;

	private final Data data;
	private final int mode;
	private final boolean cosmetics;
	private final List<Part> parts = new ArrayList<>();
	private double total;
	private boolean missing;
	/** Every enchant as a part of its own instead of one sum. */
	private boolean separateEnchants;

	private ItemValue(Data data, int mode, boolean cosmetics) {
		this.data = data;
		this.mode = mode;
		this.cosmetics = cosmetics;
	}

	/**
	 * @param extra    the item's SkyBlock data
	 * @param name     its plain name
	 * @param lastLore the last line of its lore (rarity and kind)
	 * @param cosmetics count skins, dyes, runes and cosmetic items
	 * @return null if the item isn't a SkyBlock item, or is a cosmetic and those are left out
	 */
	public static Result of(Data data, JsonObject extra, String name, String lastLore, int count, int mode, boolean cosmetics) {
		return of(new ItemValue(data, mode, cosmetics), extra, name, lastLore, count);
	}

	/** One item's resale value with every enchant listed, for comparing two items part by part. */
	static Result detailed(Data data, JsonObject extra) {
		ItemValue value = new ItemValue(data, RESALE, true);
		value.separateEnchants = true;
		return of(value, extra, "", "", 1);
	}

	private static Result of(ItemValue value, JsonObject extra, String name, String lastLore, int count) {
		String id = string(extra, "id");
		if (id.isEmpty()) {
			return null;
		}
		String petInfo = string(extra, "petInfo");
		if (!petInfo.isEmpty()) {
			try {
				value.pet(JsonParser.parseString(petInfo).getAsJsonObject());
				return value.result(null);
			} catch (RuntimeException broken) {
				return null;
			}
		}
		if (!value.cosmetics && cosmetic(value.data, extra, id, name, lastLore)) {
			return null;
		}
		return value.result(value.item(extra, id, lastLore, Math.max(1, count)));
	}

	private Result result(String name) {
		return new Result(total, List.copyOf(parts), name, missing);
	}

	// ------------------------------------------------------------------ items

	private String item(JsonObject extra, String id, String lastLore, int count) {
		JsonObject info = data.items().getOrDefault(id, new JsonObject());
		JsonObject enchants = object(extra, "enchantments");
		if ("ENCHANTED_BOOK".equals(id) && !enchants.isEmpty()) {
			return book(enchants, count);
		}
		String skin = cosmetics ? string(extra, "skin").toUpperCase(Locale.ROOT) : "";
		boolean skinCounted = false;
		String priceId = priceId(extra, id);
		double base = data.price(priceId);
		if (!skin.isEmpty() && mode == RESALE) {
			// Sold with its skin on: that price already has the skin in it (even when it adds nothing).
			double skinned = data.price(id + "_SKINNED_" + skin);
			if (skinned > 0) {
				base = Math.max(base, skinned);
				skinCounted = true;
			}
		}
		double bid = number(extra, "winning_bid") + number(extra, "additional_coins");
		String midas = switch (id) {
			case "MIDAS_SWORD" -> bid >= 50e6 ? "MIDAS_SWORD_50M" : "";
			case "STARRED_MIDAS_SWORD" -> bid >= 250e6 ? "STARRED_MIDAS_SWORD_250M" : "";
			case "MIDAS_STAFF" -> bid >= 100e6 ? "MIDAS_STAFF_100M" : "";
			case "STARRED_MIDAS_STAFF" -> bid >= 500e6 ? "STARRED_MIDAS_STAFF_500M" : "";
			default -> "";
		};
		if (data.price(midas) > 0) {
			base = data.price(midas);
		}
		if (number(extra, "collected_coins") > 0 && data.price("CROWN_OF_AVARICE_1B") > 0) {
			double empty = data.price("CROWN_OF_AVARICE");
			base = empty + (data.price("CROWN_OF_AVARICE_1B") - empty) * Math.min(number(extra, "collected_coins"), 1e9) / 1e9;
		}
		if ("PICKONIMBUS".equals(id) && extra.has("pickonimbus_durability")) {
			base *= Math.min(1.0, number(extra, "pickonimbus_durability") / 2000.0);
		}
		if (base > 0) {
			add(skinCounted ? "Base item with skin" : count > 1 ? "Base item x" + count : "Base item", base * count);
		} else if (!prestige(id)) {
			unknown("Base item");
		}

		// Cosmetics
		if (cosmetics) {
			if (!skin.isEmpty() && !skinCounted && !id.contains(skin)) {
				addItem(skin, 1, "skin", "Skin: ");
			}
			String dye = string(extra, "dye_item");
			if (!dye.isEmpty()) {
				addItem(dye, 1, "dye", "");
			}
			JsonObject runes = object(extra, "runes");
			if (!runes.isEmpty() && !id.startsWith("RUNE") && !id.equals("UNIQUE_RUNE")) {
				String type = runes.keySet().iterator().next();
				String rune = "RUNE_" + type + "_" + (int) number(runes, type);
				if (data.price(rune) > 0) {
					add("Rune: " + title(type) + " " + (int) number(runes, type), data.price(rune) * worth("runes"));
				}
			}
		}

		enchants(id, enchants);
		int books = (int) number(extra, "hot_potato_count");
		if (books > 0) {
			addItem("HOT_POTATO_BOOK", Math.min(books, 10), "", "");
			if (books > 10) {
				addItem("FUMING_POTATO_BOOK", books - 10, "fumingPotatoBook", "");
			}
		}
		for (String[] counter : COUNTERS) {
			int amount = (int) number(extra, counter[0]);
			if (amount > 0) {
				addItem(counter[1], amount, counter[2], "");
			}
		}
		if (number(extra, "divan_powder_coating") > 0) {
			addItem("DIVAN_POWDER_COATING", 1, "powderCoating", "");
		}
		if ("PULSE_RING".equals(id) && number(extra, "thunder_charge") >= 50_000) {
			addItem("THUNDER_IN_A_BOTTLE", (int) (Math.min(number(extra, "thunder_charge"), 5_000_000) / 50_000), "thunder", "");
		}
		if (!string(extra, "talisman_enrichment").isEmpty() && data.price("ACCESSORY_ENRICHMENT") > 0) {
			add("Enrichment: " + title(string(extra, "talisman_enrichment")), data.price("ACCESSORY_ENRICHMENT") * worth("enrichment"));
		}
		if (number(extra, "rarity_upgrades") > 0 && !extra.has("item_tier")
			&& (!enchants.isEmpty() || RECOMB_CATEGORIES.contains(string(info, "category")) || RECOMB_IDS.contains(id)
			|| lastLore.contains("ACCESSORY") || lastLore.contains("HATCESSORY"))) {
			double price = data.price("RECOMBOBULATOR_3000") * worth("recombobulator");
			add("Recombobulator 3000", "BONE_BOOMERANG".equals(id) && mode == RESALE ? price * 0.5 : price);
		}
		gems(extra, id, info);
		String scroll = string(extra, "power_ability_scroll");
		if (!scroll.isEmpty()) {
			addItem(scroll, 1, "powerScroll", "");
		}
		if (!"ACCESSORY".equals(string(info, "category"))) {
			String stone = REFORGES.get(string(extra, "modifier"));
			if (stone != null) {
				addItem(stone, 1, "", "Reforge: ");
			}
		}
		stars(extra, info);
		for (JsonElement ability : array(extra, "ability_scroll")) {
			addItem(ability.getAsString(), 1, "", "");
		}
		for (String part : DRILL_PARTS) {
			String fitted = string(extra, part);
			if (!fitted.isEmpty()) {
				addItem(fitted, 1, "", "");
			}
		}
		for (String part : ROD_PARTS) {
			String fitted = string(object(extra, part), "part");
			if (!fitted.isEmpty()) {
				addItem(fitted, 1, "", "");
			}
		}
		if (number(extra, "ethermerge") > 0) {
			addItem("ETHERWARP_CONDUIT", 1, "", "");
		}
		double cakes = 0;
		for (JsonElement year : array(extra, "new_year_cake_bag_years")) {
			cakes += data.price("NEW_YEAR_CAKE_" + (int) year.getAsDouble());
		}
		if (cakes > 0) {
			add("New Year Cakes", cakes);
		}
		boosters(extra);
		return null;
	}

	/** An enchanted book is worth its enchants; one with a single enchant sells at the full price. */
	private String book(JsonObject enchants, int count) {
		boolean single = enchants.size() == 1;
		String name = null;
		for (String key : enchants.keySet()) {
			int level = (int) number(enchants, key);
			double price = data.price("ENCHANTMENT_" + key + "_" + level);
			String shown = title(key) + " " + level;
			if (single) {
				name = shown + " book";
			}
			if (price > 0) {
				add(shown + (count > 1 ? " x" + count : ""), price * (single ? 1.0 : worth("enchantments")) * count);
			} else {
				unknown(shown);
			}
		}
		return name;
	}

	/** Which price an item goes by, for the ones whose id alone doesn't say. */
	private String priceId(JsonObject extra, String id) {
		String emoji = string(extra, "party_hat_emoji");
		if ("PARTY_HAT_SLOTH".equals(id) && data.price(id + "_" + emoji) > 0) {
			return id + "_" + emoji;
		}
		if ("RUNE".equals(id) || "UNIQUE_RUNE".equals(id)) {
			JsonObject runes = object(extra, "runes");
			for (String type : runes.keySet()) {
				return "RUNE_" + type + "_" + (int) number(runes, type);
			}
		}
		if ("ATTRIBUTE_SHARD".equals(id)) {
			JsonObject attributes = object(extra, "attributes");
			for (String type : attributes.keySet()) {
				return "ATTRIBUTE_SHARD_" + type;
			}
		}
		if ("NEW_YEAR_CAKE".equals(id)) {
			return "NEW_YEAR_CAKE_" + (int) number(extra, "new_years_cake");
		}
		if (COLOURED_HATS.contains(id) && !string(extra, "party_hat_color").isEmpty()) {
			return id + "_" + string(extra, "party_hat_color");
		}
		if ("DCTR_SPACE_HELM".equals(id)) {
			return extra.has("edition") ? id + "_EDITIONED" : extra.has("raffle_year") ? id + "_RAFFLE" : id;
		}
		if ("CREATIVE_MIND".equals(id) && !extra.has("edition")) {
			return "CREATIVE_MIND_UNEDITIONED";
		}
		if ("ANCIENT_ELEVATOR".equals(id) && extra.has("edition")) {
			return "ANCIENT_ELEVATOR_EDITIONED";
		}
		if (number(extra, "is_shiny") > 0 && data.price(id + "_SHINY") > 0) {
			return id + "_SHINY";
		}
		if (id.startsWith("STARRED_") && data.price(id) <= 0) {
			return id.substring(8);
		}
		return id;
	}

	private void enchants(String id, JsonObject enchants) {
		double sum = 0;
		Set<String> turboDone = new HashSet<>();
		for (String key : enchants.keySet()) {
			String name = key.toUpperCase(Locale.ROOT);
			int level = (int) number(enchants, key);
			if (BUILT_IN_ENCHANTS.getOrDefault(id, Set.of()).contains(name) || ("SCAVENGER".equals(name) && level == 5)) {
				continue;
			}
			if (STACKING.contains(name)) {
				level = 1;
			}
			if ("EFFICIENCY".equals(name) && level >= 6 && !NO_SILEX.contains(id)) {
				int silex = level - ("STONK_PICKAXE".equals(id) ? 6 : 5);
				if (silex > 0) {
					addItem("SIL_EX", silex, "silex", "");
				}
			}
			for (String[] upgrade : ENCHANT_UPGRADES) {
				if (upgrade[0].equals(name) && level >= Integer.parseInt(upgrade[2])) {
					addItem(upgrade[1], 1, "enchantUpgrades", "");
				}
			}
			if (TURBO.contains(name)) {
				if (level >= 6 && turboDone.add("TURBO_GOURD")) {
					addItem("TURBO_GOURD", 1, "enchantUpgrades", "");
				}
				if (level >= 7 && turboDone.add("ENCHANTED_TURBO_GOURD")) {
					addItem("ENCHANTED_TURBO_GOURD", 1, "enchantUpgrades", "");
				}
			}
			double worth = mode == FULL_COST ? 1.0 : ENCHANT_WORTH.getOrDefault(name, worth("enchantments"));
			double price = data.price("ENCHANTMENT_" + name + "_" + level) * worth;
			if (separateEnchants && price > 0) {
				add("Enchant: " + name, price);
			} else {
				sum += price;
			}
		}
		if (sum > 0) {
			add("Enchantments", sum);
		}
	}

	/** The reforge stone's reforge at the start of an item's name ("Ancient Necron's Chestplate"), or "". */
	static String reforgeIn(String itemName, String baseName) {
		String[] words = itemName.replaceAll("\u00A7.", "").replaceAll("^[^A-Za-z]+", "").toLowerCase(Locale.ROOT).split("[ -]+");
		String base = baseName.replaceAll("\u00A7.", "").toLowerCase(Locale.ROOT);
		String two = words.length > 1 ? words[0] + "_" + words[1] : "";
		String found = REFORGES.containsKey(two) ? two : REFORGES.containsKey(words[0]) ? words[0] : "";
		return found.isEmpty() || base.startsWith(words[0]) ? "" : found;
	}

	private static int starLevel(JsonObject extra) {
		return (int) Math.max(number(extra, "dungeon_item_level"), number(extra, "upgrade_level"));
	}

	private void stars(JsonObject extra, JsonObject info) {
		JsonArray costs = array(info, "upgrade_costs");
		int level = starLevel(extra);
		if (costs.isEmpty() || level <= 0) {
			return;
		}
		if (level > 5 && costs.size() <= 5) {
			double master = 0;
			int used = Math.min(level - 5, 5);
			for (int i = 0; i < used; i++) {
				master += data.price(MASTER_STARS[i]);
			}
			add("Master stars x" + used, master);
		}
		double sum = 0;
		int stars = Math.min(level, costs.size());
		for (int i = 0; i < stars; i++) {
			sum += costs(costs.get(i));
		}
		if (sum > 0) {
			add("Stars x" + stars, sum);
		}
	}

	/** The price of one upgrade step: a cost, or a list of them. */
	private double costs(JsonElement step) {
		if (step.isJsonArray()) {
			double sum = 0;
			for (JsonElement cost : step.getAsJsonArray()) {
				sum += costs(cost);
			}
			return sum;
		}
		if (!step.isJsonObject()) {
			return 0;
		}
		JsonObject cost = step.getAsJsonObject();
		String essence = string(cost, "essence_type");
		double amount = number(cost, "amount");
		return essence.isEmpty() ? data.price(string(cost, "item_id")) * amount : data.price("ESSENCE_" + essence) * amount * worth("essence");
	}

	/** Kuudra armor without a price of its own: the lower tier plus everything put into it. */
	private boolean prestige(String id) {
		int tier = -1;
		for (int i = KUUDRA_TIERS.size() - 1; i > 0; i--) {
			if (id.startsWith(KUUDRA_TIERS.get(i))) {
				tier = i;
				break;
			}
		}
		if (tier < 0) {
			return false;
		}
		String armor = id.substring(KUUDRA_TIERS.get(tier).length());
		if (!armor.matches("(CRIMSON|TERROR|FERVOR|HOLLOW|AURORA)_(HELMET|CHESTPLATE|LEGGINGS|BOOTS)")) {
			return false;
		}
		for (int i = tier - 1; i >= 0; i--) {
			String lower = KUUDRA_TIERS.get(i) + armor;
			JsonObject info = data.items().getOrDefault(lower, new JsonObject());
			double sum = costs(array(info, "upgrade_costs")) + costs(array(object(info, "prestige"), "costs"));
			if (sum > 0) {
				add("Upgrading " + title(lower), sum);
			}
			if (data.price(lower) > 0) {
				add(title(lower), data.price(lower));
				return true;
			}
		}
		return false;
	}

	private void gems(JsonObject extra, String id, JsonObject info) {
		JsonObject gems = object(extra, "gems").deepCopy();
		JsonArray slots = array(info, "gemstone_slots");
		if (gems.isEmpty()) {
			return;
		}
		if (slots.isEmpty()) {
			// Not in the item list (yet): the gems themselves are still readable.
			for (String key : List.copyOf(gems.keySet())) {
				int cut = key.lastIndexOf('_');
				if (cut > 0 && key.substring(cut + 1).matches("\\d+")) {
					gem(gems, key, key.substring(0, cut));
				}
			}
			return;
		}
		boolean listed = gems.has("unlocked_slots");
		List<String> open = new ArrayList<>();
		for (JsonElement slot : array(gems, "unlocked_slots")) {
			open.add(slot.getAsString());
		}
		boolean divan = id.matches("DIVAN_(HELMET|CHESTPLATE|LEGGINGS|BOOTS|PENDANT)");
		boolean kuudra = id.matches("((HOT|FIERY|BURNING|INFERNAL)_)?(AURORA|CRIMSON|TERROR|HOLLOW|FERVOR)_(HELMET|CHESTPLATE|LEGGINGS|BOOTS)");
		double unlocks = 0;
		for (JsonElement element : slots) {
			JsonObject slot = element.getAsJsonObject();
			String type = string(slot, "slot_type");
			JsonArray costs = array(slot, "costs");
			boolean unlocked = false;
			for (int i = 0; i < open.size() && !costs.isEmpty(); i++) {
				if (open.get(i).startsWith(type)) {
					open.remove(i);
					unlocked = true;
					break;
				}
			}
			for (String key : List.copyOf(gems.keySet())) {
				if (key.startsWith(type) && !key.endsWith("_gem")) {
					gem(gems, key, type);
					gems.remove(key);
					unlocked |= !listed;
					break;
				}
			}
			// Opening a slot only raises the selling price of Divan and Kuudra armor.
			if (unlocked && (divan || kuudra || mode == FULL_COST)) {
				double worth = worth(divan ? "gemstoneChambers" : "gemstoneSlots");
				for (JsonElement cost : costs) {
					JsonObject price = cost.getAsJsonObject();
					unlocks += worth * ("COINS".equals(string(price, "type")) ? number(price, "coins")
						: data.price(string(price, "item_id")) * number(price, "amount"));
				}
			}
		}
		if (unlocks > 0) {
			add("Gemstone slots", unlocks);
		}
	}

	private void gem(JsonObject gems, String key, String slot) {
		JsonElement fitted = gems.get(key);
		String quality = fitted.isJsonObject() ? string(fitted.getAsJsonObject(), "quality") : fitted.isJsonPrimitive() ? fitted.getAsString() : "";
		String kind = MIXED_SLOTS.contains(slot) ? string(gems, key + "_gem") : slot;
		if (!quality.isEmpty() && !kind.isEmpty()) {
			addItem(quality + "_" + kind + "_GEM", 1, "", "");
		}
	}

	private void boosters(JsonObject extra) {
		JsonObject tiers = object(extra, "booster_tiers");
		if (!tiers.isEmpty()) {
			for (String booster : tiers.keySet()) {
				String id = booster.toUpperCase(Locale.ROOT) + "_BOOSTER";
				double sum = data.price(id) > 0 ? data.price(id) : data.price(id + "_COMMON");
				int tier = Math.min((int) number(tiers, booster), TIERS.size());
				for (int i = 1; i < tier; i++) {
					sum += data.price(id + "_" + TIERS.get(i));
				}
				if (sum > 0) {
					add(title(id), sum * worth("booster"));
				}
			}
			return;
		}
		for (JsonElement booster : array(extra, "boosters")) {
			addItem(booster.getAsString() + "_BOOSTER", 1, "booster", "");
		}
	}

	private static boolean cosmetic(Data data, JsonObject extra, String id, String name, String lastLore) {
		String text = (id + name).toUpperCase(Locale.ROOT);
		String category = string(data.items().getOrDefault(id, new JsonObject()), "category");
		return text.contains("DYE") || text.contains("SKIN") || category.equals("COSMETIC") || category.equals("MEMENTO") || lastLore.contains("COSMETIC")
			|| COSMETIC_IDS.contains(id) || id.equals("RUNE") || id.equals("UNIQUE_RUNE");
	}

	// ------------------------------------------------------------------ pets

	private void pet(JsonObject pet) {
		String type = string(pet, "type");
		String tier = string(pet, "tier");
		String skin = cosmetics ? string(pet, "skin").toUpperCase(Locale.ROOT) : "";
		String held = string(pet, "heldItem");
		double xp = number(pet, "exp");
		int max = PETS_TO_200.contains(type) ? 200 : 100;

		// A Tier Boost levels like the next tier up.
		String levelTier = tier;
		int index = TIERS.indexOf(tier);
		if ("PET_ITEM_TIER_BOOST".equals(held) && !"PHOENIX".equals(type) && index >= 0 && index + 1 < TIERS.size()) {
			levelTier = TIERS.get(index + 1);
		}
		int offset = "BINGO".equals(type) ? 0 : PET_OFFSET.getOrDefault(levelTier, 20);
		double toMax = 0;
		double to100 = 0;
		int level = 1;
		for (int i = 0; i < max - 1 && offset + i < PET_LEVEL_COUNT; i++) {
			int step = offset + i < PET_LEVELS.length ? PET_LEVELS[offset + i] : PET_LEVEL_LAST;
			toMax += step;
			if (i < 99) {
				to100 += step;
			}
			if (toMax <= xp) {
				level++;
			}
		}
		level = Math.min(level, max);

		String id = tier + "_" + type;
		double base = petPrice(id, "", level, xp, to100);
		boolean skinCounted = false;
		if (!skin.isEmpty() && mode == RESALE) {
			// Sold with its skin on: that price already has the skin in it (even when it adds nothing).
			String skinned = "_SKINNED_" + skin;
			base = petPrice(id, skinned, level, xp, to100);
			skinCounted = data.price("LVL_1_" + id + skinned) > 0 || data.price("LVL_100_" + id + skinned) > 0 || data.price("LVL_200_" + id + skinned) > 0;
		}
		String name = "Lvl " + level + (skinCounted ? " pet with skin" : " pet");
		if (base > 0) {
			add(name, base);
		} else {
			unknown(name);
		}
		if (!skin.isEmpty() && !skinCounted) {
			double price = data.price("PET_SKIN_" + skin);
			if (price > 0) {
				add("Skin: " + title(skin), price * worth("skin"));
			} else {
				unknown("Skin: " + title(skin));
			}
		}
		if (!held.isEmpty()) {
			addItem(held, 1, "", "");
		}
		JsonObject mods = object(pet, "extra");
		if ("PRECURSOR_DRONE".equals(type)) {
			for (String mod : mods.keySet()) {
				if (mod.endsWith("_mod") && truthy(mods.get(mod))) {
					addItem(mod.substring(0, mod.length() - 4), 1, "", "");
				}
			}
		}
		double candy = number(pet, "candyUsed");
		if (candy > 0 && !CANDY_PROOF.contains(type) && xp - candy * 1_000_000 < toMax && base > 0) {
			// Candied pets sell for less, unless enough XP was earned on top.
			add("Pet candy x" + (int) candy, -Math.min(base * 0.35, level == 100 ? 5_000_000 : 2_500_000));
		}
	}

	/** Prices exist for level 1, 100 and 200; in between it goes by XP (by level after 100). */
	private double petPrice(String id, String skin, int level, double xp, double to100) {
		double lvl1 = Math.max(data.price("LVL_1_" + id + skin), data.price("LVL_1_" + id));
		double lvl100 = Math.max(data.price("LVL_100_" + id + skin), data.price("LVL_100_" + id));
		double lvl200 = Math.max(data.price("LVL_200_" + id + skin), data.price("LVL_200_" + id));
		if (level < 100) {
			return lvl100 <= 0 ? lvl1 : lvl1 + (lvl100 - lvl1) * Math.min(1.0, xp / to100);
		}
		if (level == 100 || lvl200 <= 0) {
			return lvl100;
		}
		return level >= 200 ? lvl200 : lvl100 + (lvl200 - lvl100) * (level - 100) / 100.0;
	}

	// ------------------------------------------------------------------ helpers

	private double worth(String key) {
		return mode == FULL_COST || key.isEmpty() ? 1.0 : WORTH.get(key);
	}

	private void addItem(String id, int amount, String worth, String prefix) {
		String name = prefix + name(id) + (amount > 1 ? " x" + amount : "");
		double price = data.price(id);
		if (price > 0) {
			add(name, price * amount * worth(worth));
		} else {
			unknown(name);
		}
	}

	private void add(String name, double price) {
		total += price;
		parts.add(new Part(name, price, true));
	}

	private void unknown(String name) {
		missing = true;
		parts.add(new Part(name, 0, false));
	}

	/** The item's real name where Hypixel lists it, else one made from the id. */
	private String name(String id) {
		String real = string(data.items().getOrDefault(id.toUpperCase(Locale.ROOT), new JsonObject()), "name")
			.replaceAll("\u00A7.", "").replaceAll("%%[^%]+%%", "").trim();
		return real.isEmpty() ? title(id) : real;
	}

	static String title(String id) {
		StringBuilder out = new StringBuilder();
		for (String word : id.toLowerCase(Locale.ROOT).split("_")) {
			if (!word.isEmpty()) {
				out.append(out.isEmpty() ? "" : " ").append(Character.toUpperCase(word.charAt(0))).append(word.substring(1));
			}
		}
		return out.toString();
	}

	private static Map<String, String> pairs(String... values) {
		Map<String, String> map = new HashMap<>();
		for (int i = 0; i < values.length; i += 2) {
			map.put(values[i], values[i + 1]);
		}
		return Map.copyOf(map);
	}

	private static boolean truthy(JsonElement value) {
		return value != null && value.isJsonPrimitive() && !value.getAsString().isEmpty() && !value.getAsString().equals("0") && !value.getAsString().equals("false");
	}

	private static String string(JsonObject object, String key) {
		JsonElement value = object.get(key);
		return value != null && value.isJsonPrimitive() ? value.getAsString() : "";
	}

	private static JsonObject object(JsonObject object, String key) {
		JsonElement value = object.get(key);
		return value != null && value.isJsonObject() ? value.getAsJsonObject() : new JsonObject();
	}

	private static JsonArray array(JsonObject object, String key) {
		JsonElement value = object.get(key);
		return value != null && value.isJsonArray() ? value.getAsJsonArray() : new JsonArray();
	}

	/** A number, or the digits in a text like "5s"; true counts as 1. */
	private static double number(JsonObject object, String key) {
		JsonElement value = object.get(key);
		if (value == null || !value.isJsonPrimitive()) {
			return 0;
		}
		if (value.getAsJsonPrimitive().isBoolean()) {
			return value.getAsBoolean() ? 1 : 0;
		}
		if (value.getAsJsonPrimitive().isNumber()) {
			return value.getAsDouble();
		}
		try {
			return Double.parseDouble(value.getAsString().replaceAll("[^0-9.]", ""));
		} catch (NumberFormatException none) {
			return 0;
		}
	}
}
