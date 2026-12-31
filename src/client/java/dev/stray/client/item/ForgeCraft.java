package dev.stray.client.item;

import dev.stray.client.config.StrayConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Forge planner: the forge items you want ({@code /forgecraft add <item> [count]}) broken down,
 * like Raw mats, into what goes into the forge. Forge recipes are followed all the way down
 * (Divan's Drill to Mithril Plates to Refined Mithril ...), anything else is a material you
 * collect. What you already own is counted first, intermediates included, so a Refined Mithril
 * you have saves its 160 Enchanted Mithril. Each forge step lists its forge time (verplent's
 * Mining Planner forge time table).
 */
public final class ForgeCraft {
	private static final String COINS = "SKYBLOCK_COIN";

	/** Base forge time per item in seconds, before Quick Forge (verplent's Mining Planner). */
	private static final Map<String, Long> FORGE_SECONDS = new HashMap<>();

	static {
		forge(86400L, "MITHRIL_DRILL_ENGINE", "MITHRIL_FUEL_TANK", "DIVAN_HELMET", "DIVAN_CHESTPLATE", "DIVAN_LEGGINGS",
			"DIVAN_BOOTS", "AMBER_NECKLACE", "SAPPHIRE_CLOAK", "JADE_BELT", "AMETHYST_GAUNTLET", "DWARVEN_METAL");
		forge(30L, "TITANIUM_DRILL_ENGINE", "RUBY_POLISHED_DRILL_ENGINE", "SAPPHIRE_POLISHED_DRILL_ENGINE",
			"AMBER_POLISHED_DRILL_ENGINE", "TITANIUM_FUEL_TANK", "GEMSTONE_FUEL_TANK", "PERFECTLY_CUT_FUEL_TANK",
			"BEJEWELED_HANDLE", "MITHRIL_DRILL_2", "GEMSTONE_DRILL_2", "GEMSTONE_DRILL_3", "GEMSTONE_DRILL_4",
			"TITANIUM_DRILL_2", "TITANIUM_DRILL_3", "TITANIUM_DRILL_4", "DIVAN_DRILL", "REINFORCED_CHISEL", "GLACITE_CHISEL",
			"PERFECT_CHISEL");
		forge(64800L, "GOBLIN_OMELETTE", "GOBLIN_OMELETTE_BLUE_CHEESE", "GOBLIN_OMELETTE_PESTO", "GOBLIN_OMELETTE_SPICY",
			"GOBLIN_OMELETTE_SUNNY_SIDE", "STARFALL_SEASONING", "MITHRIL_PLATE");
		forge(48600L, "TUNGSTEN_KEYCHAIN");
		forge(108000L, "DRILL_ENGINE");
		forge(36000L, "FUEL_TANK");
		forge(21600L, "GOLDEN_PLATE", "REFINED_MITHRIL");
		forge(14400L, "GEMSTONE_MIXTURE", "GLACITE_AMALGAMATION", "MITHRIL_DRILL_1", "GEMSTONE_DRILL_1", "TITANIUM_DRILL_1",
			"DWARVEN_HANDWARMERS", "GEMSTONE_CHAMBER");
		forge(10800L, "TUNGSTEN_PLATE", "UMBER_PLATE");
		forge(1800L, "PERFECT_PLATE");
		forge(28800L, "REFINED_DIAMOND", "POWER_RELIC");
		forge(43200L, "REFINED_TITANIUM", "POLISHED_TOPAZ_ROD");
		forge(3600L, "REFINED_TUNGSTEN", "REFINED_UMBER", "MITHRIL_NECKLACE", "MITHRIL_CLOAK", "MITHRIL_BELT",
			"MITHRIL_GAUNTLET");
		forge(16200L, "TITANIUM_NECKLACE", "TITANIUM_CLOAK", "TITANIUM_BELT", "TITANIUM_GAUNTLET");
		forge(50400L, "TITANIUM_TALISMAN");
		forge(72000L, "TITANIUM_RING", "PERFECT_AMBER_GEM", "PERFECT_OPAL_GEM", "PERFECT_RUBY_GEM", "PERFECT_SAPPHIRE_GEM");
		forge(129600L, "TITANIUM_ARTIFACT", "DIVAN_POWDER_COATING");
		forge(259200L, "TITANIUM_RELIC");
		forge(604800L, "DIVAN_PENDANT");
	}

	private static void forge(long seconds, String... ids) {
		for (String id : ids) {
			FORGE_SECONDS.put(id, seconds);
		}
	}

	public record Material(String id, String name, ItemStack icon, long have, long need) {
		public boolean done() {
			return have >= need;
		}

		public float progress() {
			return need <= 0L ? 1f : Math.min(1f, have / (float) need);
		}
	}

	public record Step(String id, String name, ItemStack icon, long crafts, long seconds) {
	}

	public record Goal(String id, String name, ItemStack icon, long count) {
	}

	public record Snapshot(List<Goal> goals, List<Material> materials, List<Step> steps, long coins, long complete) {
		public boolean present() {
			return !goals.isEmpty();
		}
	}

	private static int snapTick = Integer.MIN_VALUE;
	private static Snapshot snapCache = new Snapshot(List.of(), List.of(), List.of(), 0L, 0L);

	private ForgeCraft() {
	}

	// ------------------------------------------------------------------ the list

	private static Map<String, Long> goals() {
		StrayConfig config = StrayConfig.get();
		if (config.forgeCraftGoals == null) {
			config.forgeCraftGoals = new LinkedHashMap<>();
		}
		return config.forgeCraftGoals;
	}

	/** Adds count of an item (a name or an id). Returns what to say. */
	public static String add(String query, long count) {
		String id = resolve(query);
		if (id == null) {
			return "Unknown item: " + query + ".";
		}
		if (!SkyblockRecipes.has(id)) {
			return nameOf(id) + " has no recipe Stray knows.";
		}
		goals().merge(id, Math.max(1L, count), Long::sum);
		changed();
		return "Added " + nameOf(id) + (count > 1 ? " ×" + count : "") + forgeNote(id) + ".";
	}

	public static String remove(String query) {
		String id = resolve(query);
		if (id == null || goals().remove(id) == null) {
			return "That isn't on the forge list.";
		}
		changed();
		return "Removed " + nameOf(id) + ".";
	}

	public static String clear() {
		int n = goals().size();
		goals().clear();
		changed();
		return n == 0 ? "The forge list is already empty." : "Cleared " + n + (n == 1 ? " item." : " items.");
	}

	public static String list() {
		if (goals().isEmpty()) {
			return "The forge list is empty. Add with /forgecraft add <item> [count].";
		}
		StringBuilder out = new StringBuilder("Forge list:");
		for (Map.Entry<String, Long> goal : goals().entrySet()) {
			out.append("\n §f").append(nameOf(goal.getKey())).append(goal.getValue() > 1 ? " §7×" + goal.getValue() : "");
		}
		return out.toString();
	}

	/** Forge items for the command's suggestions. */
	public static List<String> forgeNames() {
		List<String> out = new ArrayList<>();
		for (String id : FORGE_SECONDS.keySet()) {
			out.add(nameOf(id));
		}
		out.sort(String.CASE_INSENSITIVE_ORDER);
		return out;
	}

	public static List<String> listedNames() {
		List<String> out = new ArrayList<>();
		for (String id : goals().keySet()) {
			out.add(nameOf(id));
		}
		return out;
	}

	private static String forgeNote(String id) {
		Long seconds = FORGE_SECONDS.get(id);
		return seconds == null ? "" : " (forge time " + duration(seconds) + ")";
	}

	private static String resolve(String query) {
		if (query == null || query.isBlank()) {
			return null;
		}
		String trimmed = query.trim();
		String byName = SkyblockItems.idFromName(trimmed);
		if (byName != null && !byName.isBlank()) {
			return byName;
		}
		String id = SkyblockRecipes.normalize(trimmed.replace(' ', '_'));
		if (SkyblockItems.has(id) || SkyblockRecipes.has(id)) {
			return id;
		}
		SkyblockItems.Entry match = SkyblockItems.match(trimmed);
		return match == null ? null : match.id();
	}

	private static void changed() {
		snapTick = Integer.MIN_VALUE;
		StrayConfig.get().save();
	}

	// ------------------------------------------------------------------ the breakdown

	/** Settings changed: work it out again on the next frame. */
	public static void refresh() {
		snapTick = Integer.MIN_VALUE;
	}

	public static Snapshot snapshot() {
		Minecraft client = Minecraft.getInstance();
		int tick = client.player == null ? -1 : client.player.tickCount;
		if (tick != snapTick) {
			snapTick = tick;
			snapCache = compute(client.player);
		}
		return snapCache;
	}

	private static Snapshot compute(Player player) {
		Map<String, Long> pool = new HashMap<>(player == null ? Map.of() : ItemStorage.counts(player));
		Map<String, Long> need = new LinkedHashMap<>();
		Map<String, Long> steps = new LinkedHashMap<>();
		List<Goal> goals = new ArrayList<>();
		for (Map.Entry<String, Long> goal : goals().entrySet()) {
			goals.add(new Goal(goal.getKey(), nameOf(goal.getKey()), iconOf(goal.getKey()), goal.getValue()));
			expand(goal.getKey(), goal.getValue(), true, pool, need, steps, 0);
		}
		long coins = need.getOrDefault(COINS, 0L);
		need.remove(COINS);
		List<Material> materials = new ArrayList<>();
		long complete = 0L;
		for (Map.Entry<String, Long> entry : need.entrySet()) {
			// What's left of it after the intermediates took their share is what counts here.
			long have = Math.min(entry.getValue(), pool.getOrDefault(entry.getKey(), 0L));
			Material material = new Material(entry.getKey(), nameOf(entry.getKey()), iconOf(entry.getKey()), have, entry.getValue());
			materials.add(material);
			if (material.done()) {
				complete++;
			}
		}
		materials.sort(Comparator.comparing(Material::done).thenComparing(Material::name, String.CASE_INSENSITIVE_ORDER));
		List<Step> forge = new ArrayList<>();
		for (Map.Entry<String, Long> entry : steps.entrySet()) {
			forge.add(new Step(entry.getKey(), nameOf(entry.getKey()), iconOf(entry.getKey()), entry.getValue(),
				FORGE_SECONDS.getOrDefault(entry.getKey(), 0L)));
		}
		return new Snapshot(List.copyOf(goals), List.copyOf(materials), List.copyOf(forge), coins, complete);
	}

	/**
	 * qty of id: owned ones count first (not for the goal itself), forge recipes are followed
	 * down, anything else is a material. The goal's own recipe is followed even when it's crafted.
	 */
	private static void expand(String id, long qty, boolean goal, Map<String, Long> pool, Map<String, Long> need, Map<String, Long> steps, int depth) {
		if (qty <= 0L) {
			return;
		}
		SkyblockRecipes.Recipe recipe = depth > 12 ? null : SkyblockRecipes.get(id);
		if (recipe == null || !goal && (StrayConfig.get().forgeCraftDirect || !"forge".equals(recipe.type()))) {
			need.merge(id, qty, Long::sum);
			return;
		}
		if (!goal) {
			long owned = pool.getOrDefault(id, 0L);
			long use = Math.min(owned, qty);
			if (use > 0L) {
				pool.put(id, owned - use);
				qty -= use;
			}
			if (qty <= 0L) {
				return;
			}
		}
		long crafts = Math.ceilDiv(qty, recipe.output());
		if ("forge".equals(recipe.type())) {
			steps.merge(id, crafts, Long::sum);
		}
		for (Map.Entry<String, Long> ingredient : recipe.ingredients().entrySet()) {
			expand(ingredient.getKey(), ingredient.getValue() * crafts, false, pool, need, steps, depth + 1);
		}
	}

	// ------------------------------------------------------------------ helpers

	static String nameOf(String id) {
		return COINS.equals(id) ? "Coins" : RawmatsTracker.nameOf(id);
	}

	static ItemStack iconOf(String id) {
		ItemStack stack = ItemIds.resolve("sb:" + id).stack();
		return stack.isEmpty() ? ItemIds.resolve("minecraft:" + id.toLowerCase(Locale.ROOT)).stack() : stack;
	}

	/** 1d 6h, 18h, 30m, 30s. */
	public static String duration(long seconds) {
		if (seconds <= 0L) {
			return "";
		}
		long d = seconds / 86400L;
		long h = seconds % 86400L / 3600L;
		long m = seconds % 3600L / 60L;
		long s = seconds % 60L;
		StringBuilder out = new StringBuilder();
		if (d > 0) {
			out.append(d).append("d ");
		}
		if (h > 0) {
			out.append(h).append("h ");
		}
		if (m > 0 && d == 0) {
			out.append(m).append("m ");
		}
		if (s > 0 && d == 0 && h == 0) {
			out.append(s).append("s ");
		}
		return out.toString().trim();
	}
}
