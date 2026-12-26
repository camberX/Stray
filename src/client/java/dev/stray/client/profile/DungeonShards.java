package dev.stray.client.profile;

import java.util.List;

/**
 * Which attribute shards matter in dungeons, and how much for each class: 5 matters most, 0 not at
 * all. The priorities are from kix0n's dungeon attribute shard spreadsheet (version of October 10, 2026).
 */
public final class DungeonShards {
	/** The classes, in the order of {@link Entry#priority}. */
	public static final List<String> CLASSES = List.of("Archer", "Mage", "Berserk", "Healer", "Tank");

	/** One shard: its Bazaar id, what it does at level 10 and its priority per class. */
	public record Entry(String bazaarId, String effect, List<Integer> priority) {
	}

	public static final List<Entry> ENTRIES = List.of(
		entry("SHARD_GROVE", "+20 health", 0, 1, 0, 0, 1),
		entry("SHARD_MIST", "+10 Intelligence", 0, 1, 0, 0, 0),
		entry("SHARD_FLASH", "+10 Strength", 1, 1, 1, 0, 0),
		entry("SHARD_CHILL", "+30% Damage to Skeletal mobs", 5, 5, 5, 4, 4),
		entry("SHARD_TANK_ZOMBIE", "+40 Defense against Undead mobs", 1, 3, 0, 0, 1),
		entry("SHARD_ZEALOT", "+40 Defense against Ender mobs", 0, 0, 0, 0, 0),
		entry("SHARD_GOLDEN_GHOUL", "+10 coins per kill", 1, 1, 1, 1, 1),
		entry("SHARD_BRAMBLE", "+20 Health", 0, 1, 0, 0, 1),
		entry("SHARD_TIDE", "+10 Intelligence", 0, 1, 0, 0, 0),
		entry("SHARD_QUAKE", "+10 Strength", 1, 1, 1, 0, 0),
		entry("SHARD_CUBOA", "'Box' Attributes are +20% stronger", 4, 4, 4, 3, 3),
		entry("SHARD_RAIN_SLIME", "+5 mana every time you hit a mob", 1, 1, 1, 1, 1),
		entry("SHARD_OBSIDIAN_DEFENDER", "+10 Speed", 5, 5, 5, 4, 4),
		entry("SHARD_ZOMBIE_SOLDIER", "+30% Damage to Undead Mobs", 5, 5, 5, 5, 5),
		entry("SHARD_SYCOPHANT", "Heals 1% of max health per kill", 2, 4, 2, 2, 2),
		entry("SHARD_SOUL_OF_THE_ALPHA", "+1% damage per Grandma Wolf combo (max 50)", 4, 4, 3, 3, 3),
		entry("SHARD_BRUISER", "+30% Damage to Ender mobs", 5, 5, 5, 0, 0),
		entry("SHARD_SPRAWL", "+30% Damage to Animal mobs", 4, 5, 4, 3, 3),
		entry("SHARD_SYLVAN", "+20 Health", 0, 1, 0, 0, 1),
		entry("SHARD_CASCADE", "+10 Intelligence", 0, 1, 0, 0, 0),
		entry("SHARD_BOLT", "+10 Strength", 1, 1, 1, 0, 0),
		entry("SHARD_HIDEONGEON", "+10 Quality of boss rewards in The Catacombs", 4, 4, 4, 4, 4),
		entry("SHARD_WETWING", "+30% Damage to Humanoid mobs", 5, 4, 3, 3, 3),
		entry("SHARD_REVENANT", "+10% Undead Essence", 1, 1, 1, 1, 1),
		entry("SHARD_SKELETOR", "+25% Ranged weapons damage", 5, 0, 5, 4, 4),
		entry("SHARD_HIDEONRING", "+10 accessory bag slots", 1, 1, 1, 1, 1),
		entry("SHARD_WITHER_SPECTER", "Decrease mana cost by 10% when not hit for 5 sec", 0, 1, 0, 0, 0),
		entry("SHARD_WITHER", "+10% Wither Essence", 1, 1, 1, 1, 1),
		entry("SHARD_KADA_KNIGHT", "+25% damage and defense below 20% health", 2, 4, 1, 1, 4),
		entry("SHARD_TERRA", "+20 Health", 0, 1, 0, 0, 1),
		entry("SHARD_CRYO", "+10 Intelligence", 0, 1, 0, 0, 0),
		entry("SHARD_AERO", "+10 Strength", 1, 1, 1, 0, 0),
		entry("SHARD_ALLIGATOR", "'Resistance' Attributes are +20% stronger", 0, 2, 0, 0, 1),
		entry("SHARD_PRINCE", "Killing a Prince adds 1 Score", 5, 5, 5, 5, 5),
		entry("SHARD_KOMODO_DRAGON", "'Essence' Attributes are +20% stronger", 1, 1, 1, 1, 1),
		entry("SHARD_MIMIC", "Dungeon Blessings are +10% stronger on you", 5, 5, 5, 4, 4),
		entry("SHARD_SHELLWISE", "No knockback", 5, 5, 5, 5, 0),
		entry("SHARD_BARBARIAN_DUKE_X", "+25% Melee Damage", 0, 0, 0, 0, 0),
		entry("SHARD_CAIMAN", "'Ruler' Attributes are +20% stronger", 5, 5, 5, 4, 4),
		entry("SHARD_XYZ", "+10% Mana Regeneration", 1, 2, 1, 1, 1),
		entry("SHARD_TENEBRIS", "+20 Health", 0, 0, 0, 0, 1),
		entry("SHARD_BLIZZARD", "+10 Intelligence", 0, 1, 0, 0, 0),
		entry("SHARD_TEMPEST", "+10 Strength", 1, 1, 1, 0, 0),
		entry("SHARD_TIAMAT", "'Echo' Attributes are +50% stronger", 5, 5, 5, 4, 4),
		entry("SHARD_ENDSTONE_PROTECTOR", "+2% Defense", 1, 5, 1, 1, 2),
		entry("SHARD_SPIKE", "When hit, your next hit deals +20% Damage", 1, 1, 1, 1, 1),
		entry("SHARD_KRAKEN", "+10 Vitality", 1, 3, 1, 1, 4),
		entry("SHARD_TAURUS", "+1% Intelligence", 0, 5, 0, 0, 0),
		entry("SHARD_DAEMON", "Your RNG Meter fills +10% faster", 3, 3, 3, 3, 3),
		entry("SHARD_SHINYFISH", "+12.5 Health Regen", 0, 3, 0, 0, 2),
		entry("SHARD_HIDEONBOX", "+10 Tuning Points", 4, 2, 4, 0, 0),
		entry("SHARD_BURNINGSOUL", "+10 Bonus Attack Speed", 5, 0, 5, 0, 0),
		entry("SHARD_POWER_DRAGON", "+30% Damage against bosses and mini-bosses", 5, 5, 3, 4, 4),
		entry("SHARD_JORMUNG", "+1% Strength", 4, 4, 4, 2, 2),
		entry("SHARD_ETHERDRAKE", "+1% Crit Damage", 4, 4, 4, 2, 2),
		entry("SHARD_MOLTHORN", "'Unlimited' Attributes are +50% stronger", 3, 4, 3, 1, 1),
		entry("SHARD_STARBORN", "'Elemental' Attributes are +20% stronger", 1, 2, 1, 0, 1),
		entry("SHARD_THORN", "+15% Damage when at full health", 5, 5, 5, 3, 3),
		entry("SHARD_SCARF", "+20% Dungeon Class Experience", 5, 5, 5, 5, 5),
		entry("SHARD_APEX_DRAGON", "+10 Combat Wisdom", 1, 1, 1, 1, 1),
		entry("SHARD_STRONGARM", "+40 Defense against Frozen mobs", 1, 1, 1, 1, 1),
		entry("SHARD_HAGGARD", "+40 Defense against Skeletal mobs", 1, 1, 1, 1, 1),
		entry("SHARD_BRINELING", "+40 Defense against Arcane mobs", 2, 3, 1, 1, 3),
		entry("SHARD_BLUE_JAY", "+40 Defense against Airborne mobs", 0, 1, 0, 0, 1),
		entry("SHARD_POLARIS", "+30% Damage against Frozen mobs", 2, 3, 2, 1, 1),
		entry("SHARD_BLUEBIRD", "+30% Damage against Airborne mobs", 5, 5, 5, 1, 1),
		entry("SHARD_DUPLICO", "+30% Damage against Arcane mobs", 5, 5, 5, 3, 3),
		entry("SHARD_DRIFTLING", "+30% Damage against Subterranean mobs", 1, 2, 2, 2, 2),
		entry("SHARD_THUNDER", "Thunder, Storm and Hurricane bottles fill +10% faster", 1, 1, 1, 1, 1),
		entry("SHARD_MURKBAT", "Killing a Bat adds 1 score", 5, 5, 5, 5, 5),
		entry("SHARD_BONZO", "+10% Catacombs XP", 5, 5, 5, 5, 5),
		entry("SHARD_FOLF", "+50 Speed cap while in dungeons", 5, 5, 5, 5, 5)
	);

	private DungeonShards() {
	}

	private static Entry entry(String bazaarId, String effect, int archer, int mage, int berserk, int healer, int tank) {
		return new Entry(bazaarId, effect, List.of(archer, mage, berserk, healer, tank));
	}
}
