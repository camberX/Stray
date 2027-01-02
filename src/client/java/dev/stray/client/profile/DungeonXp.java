package dev.stray.client.profile;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * How much Catacombs and class XP a dungeon run gives, and how many runs a level takes. The formula
 * and its numbers were measured by players (hypixel.net threads 5825678 and 6018498): the floor's
 * base XP, times the completion bonus (Catacombs only), times one plus the sum of the bonuses.
 */
public final class DungeonXp {
	/** One floor: base XP at 300 score, and the completions after which its bonus stops growing. */
	public record Floor(String name, double base, int cap) {
	}

	public static final List<Floor> NORMAL = List.of(
		new Floor("F1", 110, 75), new Floor("F2", 220, 75), new Floor("F3", 560, 75), new Floor("F4", 1_420, 75),
		new Floor("F5", 2_400, 75), new Floor("F6", 4_880, 50), new Floor("F7", 28_000, 25));
	public static final List<Floor> MASTER = List.of(
		new Floor("M1", 15_000, 25), new Floor("M2", 20_000, 25), new Floor("M3", 35_000, 25), new Floor("M4", 55_000, 25),
		new Floor("M5", 70_000, 25), new Floor("M6", 100_000, 25), new Floor("M7", 300_000, 25));

	/** Shards an epic attribute has taken in by each level. */
	private static final int[] EPIC_SHARDS = {1, 2, 4, 6, 9, 12, 16, 20, 25, 32};
	/** Catacombs XP per Hecatomb level on an S+ run; class XP gets twice as much. */
	private static final double[] HECATOMB = {0, 0.0056, 0.0072, 0.0088, 0.0104, 0.012, 0.0136, 0.0152, 0.0168, 0.0184, 0.02};
	private static final Pattern HECATOMB_LORE = Pattern.compile("Hecatomb (X|IX|IV|V?I{0,3})(?![IVX])");
	private static final List<String> ROMAN = List.of("", "I", "II", "III", "IV", "V", "VI", "VII", "VIII", "IX", "X");

	/** A player's XP bonuses, read from their profile. */
	public record Bonus(boolean ring, int scarf, int hecatomb, int explorer, int graduate) {
		public double cata() {
			return (ring ? 0.10 : 0) + HECATOMB[hecatomb] + explorer * 0.01;
		}

		public double classes(int perk) {
			return scarf * 0.02 + HECATOMB[hecatomb] * 2 + graduate * 0.02 + perk * 0.02;
		}

		/** What was found, one per line with what it gives. */
		public List<String> lines(String className, int perk) {
			List<String> out = new ArrayList<>();
			if (ring) {
				out.add("Catacombs Expert Ring: +10% Catacombs");
			}
			if (explorer > 0) {
				out.add("Catacombs Explorer " + explorer + ": +" + explorer + "% Catacombs");
			}
			if (hecatomb > 0) {
				out.add(String.format(Locale.ROOT, "Hecatomb %d: +%.1f%% Catacombs, +%.1f%% class", hecatomb, HECATOMB[hecatomb] * 100, HECATOMB[hecatomb] * 200));
			}
			if (scarf > 0) {
				out.add("Scarf accessory: +" + scarf * 2 + "% class");
			}
			if (graduate > 0) {
				out.add("Catacombs Graduate " + graduate + ": +" + graduate * 2 + "% class");
			}
			if (perk > 0) {
				out.add("Essence shop perk " + perk + ": +" + perk * 2 + "% " + className);
			}
			return out;
		}
	}

	private DungeonXp() {
	}

	public static Bonus bonus(ProfileViewer.Profile profile) {
		boolean ring = false;
		int scarf = 0;
		for (ProfileViewer.SlotItem item : profile.extras().accessories().slots()) {
			String id = item == null || item.id() == null ? "" : item.id();
			switch (id) {
				case "CATACOMBS_EXPERT_RING" -> ring = true;
				case "SCARF_STUDIES" -> scarf = Math.max(scarf, 1);
				case "SCARF_THESIS" -> scarf = Math.max(scarf, 2);
				case "SCARF_GRIMOIRE" -> scarf = 3;
				default -> { }
			}
		}
		int hecatomb = Math.max(hecatomb(profile.armor()), hecatomb(profile.extras().wardrobe()));
		return new Bonus(ring, scarf, hecatomb, attribute(profile.id(), "SHARD_BONZO"), attribute(profile.id(), "SHARD_SCARF"));
	}

	private static int attribute(String profileId, String shard) {
		int used = AttributeShards.used(profileId, shard);
		int level = 0;
		while (level < EPIC_SHARDS.length && used >= EPIC_SHARDS[level]) {
			level++;
		}
		return level;
	}

	private static int hecatomb(ProfileViewer.Bag bag) {
		int best = 0;
		for (ProfileViewer.SlotItem item : bag.slots()) {
			if (item == null || item.lore() == null) {
				continue;
			}
			for (String line : item.lore()) {
				if (!line.contains("Hecatomb")) {
					continue;
				}
				Matcher matcher = HECATOMB_LORE.matcher(line.replaceAll("§.", ""));
				if (matcher.find()) {
					best = Math.max(best, ROMAN.indexOf(matcher.group(1)));
				}
			}
		}
		return best;
	}

	/** Catacombs XP of one S+ run at 300 score; {@code event} 0.3 is a 30% boost. */
	public static double cata(Floor floor, int completions, Bonus bonus, double event) {
		return floor.base * (1 + Math.min(floor.cap, Math.max(0, completions)) / 50.0) * (1 + bonus.cata()) * (1 + event);
	}

	/** Class XP of one S+ run for the class you play. An event adds to the other class bonuses. */
	public static double classes(Floor floor, Bonus bonus, int perk, double event) {
		return floor.base * (1 + bonus.classes(perk) + event);
	}

	/** Runs for {@code xp} more Catacombs XP; the completion bonus grows along the way. */
	public static long cataRuns(Floor floor, int completions, Bonus bonus, double event, double xp) {
		long runs = 0;
		int done = Math.max(0, completions);
		while (xp > 0 && done < floor.cap) {
			xp -= cata(floor, done++, bonus, event);
			runs++;
		}
		return xp <= 0 ? runs : runs + (long) Math.ceil(xp / cata(floor, done, bonus, event));
	}

	public static long classRuns(Floor floor, Bonus bonus, int perk, double event, double xp) {
		return xp <= 0 ? 0 : (long) Math.ceil(xp / classes(floor, bonus, perk, event));
	}
}
