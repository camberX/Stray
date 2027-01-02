package dev.stray.client.item;

import dev.stray.Stray;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

public final class SkyblockRecipes {
	public record Recipe(String id, long output, Map<String, Long> ingredients, String type) {
	}

	public enum Expand {
		RAW,
		ENCHANTED
	}

	private static final Map<String, Recipe> BY_ID = new HashMap<>();
	private static final Map<String, List<String>> USED_IN = new HashMap<>();
	private static boolean loaded;

	/**
	 * Owned stacks the walk may spend. {@link #take} removes up to {@code quantity}
	 * of {@code id} and returns how many it actually took. Called for every recipe
	 * node, so an owned intermediate covers its ingredients instead of only leaves.
	 */
	public interface Stock {
		long take(String id, long quantity);
	}

	private SkyblockRecipes() {
	}

	public static void load() {
		if (loaded) {
			return;
		}
		loaded = true;
		try {
			SkyblockItems.readCatalog("skyblock_recipes", line -> {
				Recipe recipe = parse(line);
				if (recipe != null) {
					BY_ID.put(recipe.id, recipe);
				}
			});
			for (Recipe recipe : BY_ID.values()) {
				for (String ingredient : recipe.ingredients.keySet()) {
					USED_IN.computeIfAbsent(ingredient, key -> new ArrayList<>()).add(recipe.id);
				}
			}
			Stray.LOGGER.info("Loaded {} Skyblock recipes", BY_ID.size());
		} catch (Exception exception) {
			Stray.LOGGER.warn("Could not read Skyblock recipes", exception);
		}
	}

	/** Recipes that consume {@code id} directly. A drill's next tier is the only hit. */
	public static List<String> usedIn(String id) {
		load();
		return USED_IN.getOrDefault(normalize(id), List.of());
	}

	public static Recipe get(String id) {
		load();
		return BY_ID.get(normalize(id));
	}

	public static boolean has(String id) {
		return get(id) != null;
	}

	public static Map<String, Long> expand(String id, long quantity, Expand expand) {
		Map<String, Long> out = new LinkedHashMap<>();
		collect(id, quantity, expand, null, out, null);
		return out;
	}

	/**
	 * One walk for the whole craft. Extra outputs (a recipe that makes 4 sticks
	 * when the next row only needed 3) fill a later use of that same item.
	 * Caching one craft and multiplying it over-counts those leftovers.
	 * {@code stock} spends owned items at the node they match; {@code have}
	 * receives that amount plus the share already covered by an owned parent.
	 */
	public static void collect(
		String id,
		long quantity,
		Expand expand,
		Stock stock,
		Map<String, Long> need,
		Map<String, Long> have
	) {
		load();
		walk(normalize(id), quantity, need, have, new HashSet<>(), expand, new HashMap<>(), stock);
	}

	/**
	 * First enchanted compact form: Enchanted Iron, not Enchanted Iron Block
	 * and not the collection item (Iron Ingot).
	 */
	private static boolean enchantedCompact(String id) {
		return id.startsWith("ENCHANTED_") && !id.endsWith("_BLOCK") && id.length() > "ENCHANTED_".length();
	}

	private static void walk(
		String id,
		long quantity,
		Map<String, Long> need,
		Map<String, Long> have,
		Set<String> stack,
		Expand mode,
		Map<String, Long> remainder,
		Stock stock
	) {
		long carried = Math.min(remainder.getOrDefault(id, 0L), quantity);
		if (carried > 0L) {
			remainder.merge(id, -carried, Long::sum);
			quantity -= carried;
		}
		if (quantity <= 0L) {
			return;
		}
		boolean root = stack.isEmpty();
		boolean leaf = stack.contains(id) || stack.size() > 32 || !root && mode == Expand.ENCHANTED && enchantedCompact(id);
		Recipe recipe = leaf ? null : BY_ID.get(id);
		long taken = root || stock == null ? 0L : stock.take(id, quantity);
		if (recipe == null) {
			need.merge(id, quantity, Long::sum);
			if (have != null && taken > 0L) {
				have.merge(id, taken, Long::sum);
			}
			return;
		}
		// A drill you already own is the ingredient. Don't list the materials
		// that went into it. Only the copies still missing get expanded.
		long still = quantity - taken;
		if (still <= 0L) {
			return;
		}
		long crafts = Math.ceilDiv(still, recipe.output);
		long produced = safeMul(crafts, recipe.output);
		if (produced > still) {
			remainder.merge(id, produced - still, Long::sum);
		}
		stack.add(id);
		for (Map.Entry<String, Long> ingredient : recipe.ingredients.entrySet()) {
			walk(
				ingredient.getKey(),
				safeMul(ingredient.getValue(), crafts),
				need,
				have,
				stack,
				mode,
				remainder,
				stock
			);
		}
		stack.remove(id);
	}

	/** The product of two positive numbers, at most {@link Long#MAX_VALUE}. */
	private static long safeMul(long left, long right) {
		return left > Long.MAX_VALUE / right ? Long.MAX_VALUE : left * right;
	}

	public static String normalize(String raw) {
		if (raw == null) {
			return "";
		}
		String id = raw.trim();
		int colon = id.indexOf(':');
		if (colon >= 0) {
			String prefix = id.substring(0, colon).toLowerCase(Locale.ROOT);
			if (prefix.equals("sb") || prefix.equals("skyblock") || prefix.equals("minecraft")) {
				id = id.substring(colon + 1);
			}
		}
		return id.trim().toUpperCase(Locale.ROOT).replace(' ', '_');
	}

	private static Recipe parse(String line) {
		String[] parts = line.split("\t", -1);
		if (parts.length < 3 || parts[0].isBlank() || parts[2].isBlank()) {
			return null;
		}
		String id = normalize(parts[0]);
		long output = 1L;
		try {
			output = Math.max(1L, Long.parseLong(parts[1].trim()));
		} catch (NumberFormatException ignored) {
		}
		Map<String, Long> ingredients = new LinkedHashMap<>();
		for (String piece : parts[2].split(",")) {
			int at = piece.lastIndexOf(':');
			String name = normalize(at < 0 ? piece : piece.substring(0, at));
			long count = 1L;
			if (at >= 0) {
				try {
					count = Long.parseLong(piece.substring(at + 1).trim());
				} catch (NumberFormatException ignored) {
				}
			}
			if (!name.isBlank() && count > 0L) {
				ingredients.merge(name, count, Long::sum);
			}
		}
		if (ingredients.isEmpty()) {
			return null;
		}
		String type = parts.length > 3 ? parts[3].trim() : "crafting";
		return new Recipe(id, output, Map.copyOf(ingredients), type);
	}
}
