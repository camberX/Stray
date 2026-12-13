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
	private static final Map<String, Long> FORGE_SECONDS = Map.ofEntries(
		java.util.Map.entry("MITHRIL_DRILL_ENGINE", 86400L),
		java.util.Map.entry("MITHRIL_FUEL_TANK", 86400L),
		java.util.Map.entry("DIVAN_HELMET", 86400L),
		java.util.Map.entry("DIVAN_CHESTPLATE", 86400L),
		java.util.Map.entry("DIVAN_LEGGINGS", 86400L),
		java.util.Map.entry("DIVAN_BOOTS", 86400L),
		java.util.Map.entry("AMBER_NECKLACE", 86400L),
		java.util.Map.entry("SAPPHIRE_CLOAK", 86400L),
		java.util.Map.entry("JADE_BELT", 86400L),
		java.util.Map.entry("AMETHYST_GAUNTLET", 86400L),
		java.util.Map.entry("DWARVEN_METAL", 86400L),
		java.util.Map.entry("TITANIUM_DRILL_ENGINE", 30L),
		java.util.Map.entry("RUBY_POLISHED_DRILL_ENGINE", 30L),
		java.util.Map.entry("SAPPHIRE_POLISHED_DRILL_ENGINE", 30L),
		java.util.Map.entry("AMBER_POLISHED_DRILL_ENGINE", 30L),
		java.util.Map.entry("TITANIUM_FUEL_TANK", 30L),
		java.util.Map.entry("GEMSTONE_FUEL_TANK", 30L),
		java.util.Map.entry("PERFECTLY_CUT_FUEL_TANK", 30L),
		java.util.Map.entry("BEJEWELED_HANDLE", 30L),
		java.util.Map.entry("MITHRIL_DRILL_2", 30L),
		java.util.Map.entry("GEMSTONE_DRILL_2", 30L),
		java.util.Map.entry("GEMSTONE_DRILL_3", 30L),
		java.util.Map.entry("GEMSTONE_DRILL_4", 30L),
		java.util.Map.entry("TITANIUM_DRILL_2", 30L),
		java.util.Map.entry("TITANIUM_DRILL_3", 30L),
		java.util.Map.entry("TITANIUM_DRILL_4", 30L),
		java.util.Map.entry("DIVAN_DRILL", 30L),
		java.util.Map.entry("REINFORCED_CHISEL", 30L),
		java.util.Map.entry("GLACITE_CHISEL", 30L),
		java.util.Map.entry("PERFECT_CHISEL", 30L),
		java.util.Map.entry("GOBLIN_OMELETTE", 64800L),
		java.util.Map.entry("GOBLIN_OMELETTE_BLUE_CHEESE", 64800L),
		java.util.Map.entry("GOBLIN_OMELETTE_PESTO", 64800L),
		java.util.Map.entry("GOBLIN_OMELETTE_SPICY", 64800L),
		java.util.Map.entry("GOBLIN_OMELETTE_SUNNY_SIDE", 64800L),
		java.util.Map.entry("STARFALL_SEASONING", 64800L),
		java.util.Map.entry("MITHRIL_PLATE", 64800L),
		java.util.Map.entry("TUNGSTEN_KEYCHAIN", 48600L),
		java.util.Map.entry("DRILL_ENGINE", 108000L),
		java.util.Map.entry("FUEL_TANK", 36000L),
		java.util.Map.entry("GOLDEN_PLATE", 21600L),
		java.util.Map.entry("REFINED_MITHRIL", 21600L),
		java.util.Map.entry("GEMSTONE_MIXTURE", 14400L),
		java.util.Map.entry("GLACITE_AMALGAMATION", 14400L),
		java.util.Map.entry("MITHRIL_DRILL_1", 14400L),
		java.util.Map.entry("GEMSTONE_DRILL_1", 14400L),
		java.util.Map.entry("TITANIUM_DRILL_1", 14400L),
		java.util.Map.entry("DWARVEN_HANDWARMERS", 14400L),
		java.util.Map.entry("GEMSTONE_CHAMBER", 14400L),
		java.util.Map.entry("TUNGSTEN_PLATE", 10800L),
		java.util.Map.entry("UMBER_PLATE", 10800L),
		java.util.Map.entry("PERFECT_PLATE", 1800L),
		java.util.Map.entry("REFINED_DIAMOND", 28800L),
		java.util.Map.entry("POWER_RELIC", 28800L),
		java.util.Map.entry("REFINED_TITANIUM", 43200L),
		java.util.Map.entry("POLISHED_TOPAZ_ROD", 43200L),
		java.util.Map.entry("REFINED_TUNGSTEN", 3600L),
		java.util.Map.entry("REFINED_UMBER", 3600L),
		java.util.Map.entry("MITHRIL_NECKLACE", 3600L),
		java.util.Map.entry("MITHRIL_CLOAK", 3600L),
		java.util.Map.entry("MITHRIL_BELT", 3600L),
		java.util.Map.entry("MITHRIL_GAUNTLET", 3600L),
		java.util.Map.entry("TITANIUM_NECKLACE", 16200L),
		java.util.Map.entry("TITANIUM_CLOAK", 16200L),
		java.util.Map.entry("TITANIUM_BELT", 16200L),
		java.util.Map.entry("TITANIUM_GAUNTLET", 16200L),
		java.util.Map.entry("TITANIUM_TALISMAN", 50400L),
		java.util.Map.entry("TITANIUM_RING", 72000L),
		java.util.Map.entry("PERFECT_AMBER_GEM", 72000L),
		java.util.Map.entry("PERFECT_OPAL_GEM", 72000L),
		java.util.Map.entry("PERFECT_RUBY_GEM", 72000L),
		java.util.Map.entry("PERFECT_SAPPHIRE_GEM", 72000L),
		java.util.Map.entry("TITANIUM_ARTIFACT", 129600L),
		java.util.Map.entry("DIVAN_POWDER_COATING", 129600L),
		java.util.Map.entry("TITANIUM_RELIC", 259200L),
		java.util.Map.entry("DIVAN_PENDANT", 604800L)
	);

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
		SkyblockRecipes.load();
		if (SkyblockRecipes.get(id) == null) {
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
		SkyblockRecipes.load();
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
		SkyblockItems.load();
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
		if (tick == snapTick) {
			return snapCache;
		}
		snapTick = tick;
		snapCache = compute(client.player);
		return snapCache;
	}

	private static Snapshot compute(Player player) {
		SkyblockRecipes.load();
		Map<String, Long> pool = player == null ? new HashMap<>() : new HashMap<>(ItemStorage.counts(player));
		Map<String, Long> need = new LinkedHashMap<>();
		Map<String, Long> steps = new LinkedHashMap<>();
		List<Goal> goals = new ArrayList<>();
		for (Map.Entry<String, Long> goal : goals().entrySet()) {
			goals.add(new Goal(goal.getKey(), nameOf(goal.getKey()), iconOf(goal.getKey()), goal.getValue()));
			expand(goal.getKey(), goal.getValue(), true, pool, need, steps, 0);
		}
		long coins = need.getOrDefault(COINS, 0L);
		need.remove(COINS);
		Map<String, Long> owned = player == null ? Map.of() : ItemStorage.counts(player);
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
		boolean deeper = !dev.stray.client.config.StrayConfig.get().forgeCraftDirect;
		boolean follow = recipe != null && !recipe.ingredients().isEmpty() && (goal || deeper && "forge".equals(recipe.type()));
		if (!follow) {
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
		long crafts = (qty + Math.max(1L, recipe.output()) - 1) / Math.max(1L, recipe.output());
		if ("forge".equals(recipe.type())) {
			steps.merge(id, crafts, Long::sum);
		}
		for (Map.Entry<String, Long> ingredient : recipe.ingredients().entrySet()) {
			expand(ingredient.getKey(), ingredient.getValue() * crafts, false, pool, need, steps, depth + 1);
		}
	}

	// ------------------------------------------------------------------ helpers

	static String nameOf(String id) {
		if (COINS.equals(id)) {
			return "Coins";
		}
		return RawmatsTracker.nameOf(id);
	}

	private static ItemStack iconOf(String id) {
		ItemIds.Preview preview = ItemIds.resolve("sb:" + id);
		if (preview.stack() != null && !preview.stack().isEmpty()) {
			return preview.stack();
		}
		return ItemIds.resolve("minecraft:" + id.toLowerCase(Locale.ROOT)).stack();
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
