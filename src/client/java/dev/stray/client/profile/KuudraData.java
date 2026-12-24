package dev.stray.client.profile;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.stray.client.util.Json;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Kuudra and Crimson Isle data for the profile viewer's Kuudra tab, read from the profile's
 * {@code nether_island_player_data}: clears and best wave per tier, faction reputation, Dojo
 * scores and times, the last minibosses killed and the Matriarch's pearls.
 */
public final class KuudraData {
	/** Kuudra tiers: the API's key and the name shown. */
	public static final String[][] TIERS = {
		{"none", "Basic"}, {"hot", "Hot"}, {"burning", "Burning"}, {"fiery", "Fiery"}, {"infernal", "Infernal"}
	};
	/** Dojo tests: the API's key and the name shown. */
	public static final String[][] DOJO = {
		{"mob_kb", "Force"}, {"wall_jump", "Stamina"}, {"archer", "Mastery"}, {"sword_swap", "Discipline"},
		{"snake", "Swiftness"}, {"lock_head", "Control"}, {"fireball", "Tenacity"}
	};

	public record Info(
		int[] clears,
		int[] bestWave,
		String faction,
		double mages,
		double barbarians,
		int[] dojoPoints,
		int[] dojoTimeMs,
		List<String> minibosses,
		int pearls,
		boolean any
	) {
		public int totalClears() {
			int total = 0;
			for (int clear : clears) {
				total += clear;
			}
			return total;
		}

		public int dojoTotal() {
			int total = 0;
			for (int points : dojoPoints) {
				total += points;
			}
			return total;
		}
	}

	private static final Map<String, Info> PROFILES = new ConcurrentHashMap<>();

	private KuudraData() {
	}

	public static void parse(String profileId, JsonObject member) {
		if (profileId == null || profileId.isBlank() || member == null) {
			return;
		}
		JsonObject nether = Json.object(member, "nether_island_player_data");
		if (nether == null) {
			PROFILES.put(profileId, empty());
			return;
		}
		int[] clears = new int[TIERS.length];
		int[] waves = new int[TIERS.length];
		JsonObject kuudra = Json.object(nether, "kuudra_completed_tiers");
		if (kuudra != null) {
			for (int i = 0; i < TIERS.length; i++) {
				clears[i] = (int) Json.num(kuudra, TIERS[i][0]);
				waves[i] = (int) Json.num(kuudra, "highest_wave_" + TIERS[i][0]);
			}
		}
		int[] points = new int[DOJO.length];
		int[] times = new int[DOJO.length];
		JsonObject dojo = Json.object(nether, "dojo");
		if (dojo != null) {
			for (int i = 0; i < DOJO.length; i++) {
				points[i] = (int) Json.num(dojo, "dojo_points_" + DOJO[i][0]);
				times[i] = (int) Json.num(dojo, "dojo_time_" + DOJO[i][0]);
			}
		}
		List<String> bosses = new ArrayList<>();
		JsonArray killed = Json.array(nether, "last_minibosses_killed");
		if (killed != null) {
			for (JsonElement element : killed) {
				if (element.isJsonPrimitive()) {
					bosses.add(pretty(element.getAsString()));
				}
			}
		}
		JsonObject matriarch = Json.object(nether, "matriarch");
		int pearls = matriarch == null ? 0 : (int) Json.num(matriarch, "pearls_collected");
		String faction = pretty(Json.string(nether, "selected_faction"));
		double mages = Json.num(nether, "mages_reputation");
		double barbarians = Json.num(nether, "barbarians_reputation");
		PROFILES.put(profileId, new Info(clears, waves, faction, mages, barbarians, points, times, List.copyOf(bosses), pearls, true));
	}

	public static Info info(String profileId) {
		Info info = profileId == null ? null : PROFILES.get(profileId);
		return info == null ? empty() : info;
	}

	private static Info empty() {
		return new Info(new int[TIERS.length], new int[TIERS.length], "", 0, 0, new int[DOJO.length], new int[DOJO.length], List.of(), 0, false);
	}

	/** {@code BARBARIAN_DUKE_X} to {@code Barbarian Duke X}. */
	private static String pretty(String id) {
		if (id == null || id.isBlank()) {
			return "";
		}
		StringBuilder out = new StringBuilder();
		for (String part : id.toLowerCase(Locale.ROOT).split("_")) {
			if (part.isEmpty()) {
				continue;
			}
			if (out.length() > 0) {
				out.append(' ');
			}
			out.append(part.length() == 1 ? part.toUpperCase(Locale.ROOT) : Character.toUpperCase(part.charAt(0)) + part.substring(1));
		}
		return out.toString();
	}
}
