package dev.stray.client.profile;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.stray.client.util.Json;
import dev.stray.client.value.ItemValue;

import java.util.ArrayList;
import java.util.List;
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
			return sum(clears);
		}

		public int dojoTotal() {
			return sum(dojoPoints);
		}

		private static int sum(int[] values) {
			int total = 0;
			for (int value : values) {
				total += value;
			}
			return total;
		}
	}

	private static final Info EMPTY = new Info(new int[TIERS.length], new int[TIERS.length], "", 0, 0, new int[DOJO.length], new int[DOJO.length], List.of(), 0, false);
	private static final Map<String, Info> PROFILES = new ConcurrentHashMap<>();

	private KuudraData() {
	}

	public static void parse(String profileId, JsonObject member) {
		JsonObject nether = Json.object(member, "nether_island_player_data");
		int[] clears = new int[TIERS.length];
		int[] waves = new int[TIERS.length];
		JsonObject kuudra = Json.object(nether, "kuudra_completed_tiers");
		for (int i = 0; i < TIERS.length; i++) {
			clears[i] = (int) Json.num(kuudra, TIERS[i][0]);
			waves[i] = (int) Json.num(kuudra, "highest_wave_" + TIERS[i][0]);
		}
		int[] points = new int[DOJO.length];
		int[] times = new int[DOJO.length];
		JsonObject dojo = Json.object(nether, "dojo");
		for (int i = 0; i < DOJO.length; i++) {
			points[i] = (int) Json.num(dojo, "dojo_points_" + DOJO[i][0]);
			times[i] = (int) Json.num(dojo, "dojo_time_" + DOJO[i][0]);
		}
		List<String> bosses = new ArrayList<>();
		JsonArray killed = Json.array(nether, "last_minibosses_killed");
		if (killed != null) {
			for (JsonElement element : killed) {
				if (element.isJsonPrimitive()) {
					bosses.add(ItemValue.title(element.getAsString()));
				}
			}
		}
		int pearls = (int) Json.num(Json.object(nether, "matriarch"), "pearls_collected");
		String faction = ItemValue.title(Json.string(nether, "selected_faction"));
		double mages = Json.num(nether, "mages_reputation");
		double barbarians = Json.num(nether, "barbarians_reputation");
		PROFILES.put(profileId, new Info(clears, waves, faction, mages, barbarians, points, times, List.copyOf(bosses), pearls, nether != null));
	}

	public static Info info(String profileId) {
		return PROFILES.getOrDefault(profileId, EMPTY);
	}
}
