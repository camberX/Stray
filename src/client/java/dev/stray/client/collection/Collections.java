package dev.stray.client.collection;

import dev.stray.Stray;
import dev.stray.client.item.SkyblockRecipes;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/** The SkyBlock collections: names, tiers and which items count towards each. */
public final class Collections {
	/** {@code tiers}: the amount each tier needs, tier I first. */
	public record Entry(String id, String name, long[] tiers) {
	}

	/** How many of one item go into the next compacted form. Other single item recipes make gear. */
	private static final Set<Long> COMPACT = Set.of(9L, 20L, 40L, 80L, 160L, 576L);
	private static final Pattern GEAR = Pattern.compile(
		"TALISMAN|_RING|ARTIFACT|HELMET|CHESTPLATE|LEGGINGS|BOOTS|BACKPACK|SIL_EX|_OIL|GOLEM_ARMOR"
	);
	private static final String[] GEMS = {
		"RUBY", "AMBER", "SAPPHIRE", "JADE", "AMETHYST", "TOPAZ", "JASPER", "OPAL", "AQUAMARINE", "CITRINE", "ONYX", "PERIDOT"
	};

	private static List<Entry> all;

	private Collections() {
	}

	public static List<Entry> all() {
		if (all != null) {
			return all;
		}
		List<Entry> out = new ArrayList<>();
		try (InputStream raw = Collections.class.getResourceAsStream("/assets/stray/collections.tsv")) {
			if (raw != null) {
				BufferedReader reader = new BufferedReader(new InputStreamReader(raw, StandardCharsets.UTF_8));
				String line;
				while ((line = reader.readLine()) != null) {
					String[] parts = line.split("\t");
					if (parts.length < 3) {
						continue;
					}
					String[] amounts = parts[2].split(",");
					long[] tiers = new long[amounts.length];
					for (int i = 0; i < tiers.length; i++) {
						tiers[i] = Long.parseLong(amounts[i]);
					}
					out.add(new Entry(key(parts[0]), parts[1], tiers));
				}
			}
		} catch (Exception exception) {
			Stray.LOGGER.warn("Could not read the collections", exception);
		}
		all = List.copyOf(out);
		return all;
	}

	/** Item ids are written "LOG:1" or "LOG-1" depending on where they come from. */
	public static String key(String id) {
		return id == null ? "" : id.trim().toUpperCase(Locale.ROOT).replace(':', '-');
	}

	public static Entry byId(String id) {
		String key = key(id);
		for (Entry entry : all()) {
			if (entry.id.equals(key)) {
				return entry;
			}
		}
		return null;
	}

	/** Collections meant by what was typed: the exact one alone, else those starting with it, else those containing it. */
	public static List<Entry> find(String typed) {
		String want = typed.trim().toLowerCase(Locale.ROOT).replace('_', ' ');
		if (want.isEmpty()) {
			return List.of();
		}
		List<Entry> starts = new ArrayList<>();
		List<Entry> contains = new ArrayList<>();
		for (Entry entry : all()) {
			String name = entry.name.toLowerCase(Locale.ROOT);
			if (name.equals(want)) {
				return List.of(entry);
			}
			if (name.startsWith(want)) {
				starts.add(entry);
			} else if (name.contains(want)) {
				contains.add(entry);
			}
		}
		return starts.isEmpty() ? contains : starts;
	}

	/** Item ids that belong to a collection, each with how much of it one is worth (Enchanted Coal: 160). */
	static Map<String, Long> worth(Entry entry) {
		Map<String, Long> out = new HashMap<>();
		if (entry.id.equals("MUSHROOM_COLLECTION")) {
			out.put("RED_MUSHROOM", 1L);
			out.put("BROWN_MUSHROOM", 1L);
		} else if (entry.id.equals("GEMSTONE_COLLECTION")) {
			for (String gem : GEMS) {
				out.put("ROUGH_" + gem + "_GEM", 1L);
			}
		} else {
			out.put(entry.id, 1L);
		}
		ArrayDeque<String> open = new ArrayDeque<>(out.keySet());
		while (!open.isEmpty()) {
			String from = open.poll();
			for (String made : SkyblockRecipes.usedIn(from)) {
				SkyblockRecipes.Recipe recipe = SkyblockRecipes.get(made);
				if (recipe == null || recipe.ingredients().size() != 1 || out.containsKey(key(made)) || GEAR.matcher(made).find()) {
					continue;
				}
				long amount = recipe.ingredients().values().iterator().next();
				long each = amount / recipe.output();
				boolean gem = from.endsWith("_GEM");
				if (amount % recipe.output() != 0 || !(COMPACT.contains(each) || gem)) {
					continue;
				}
				out.put(key(made), out.get(from) * each);
				open.add(key(made));
			}
		}
		return out;
	}
}
