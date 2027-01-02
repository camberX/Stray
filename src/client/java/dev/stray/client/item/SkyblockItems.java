package dev.stray.client.item;

import dev.stray.client.util.Text;
import dev.stray.Stray;
import net.minecraft.resources.Identifier;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.stream.Stream;
import java.util.zip.GZIPInputStream;

public final class SkyblockItems {
	public record Entry(
		String id,
		Identifier item,
		String name,
		String rarity,
		Identifier model,
		String skinHash,
		int dyeRgb
	) {
	}

	private static final Map<String, Entry> BY_ID = new HashMap<>();
	private static final Map<String, String> BY_NAME = new HashMap<>();
	private static final Set<String> DISPLAY_NAMES = new HashSet<>();
	private static boolean loaded;

	private SkyblockItems() {
	}

	public static void load() {
		if (loaded) {
			return;
		}
		loaded = true;
		try {
			readCatalog("skyblock_items", line -> {
				Entry entry = parse(line);
				if (entry != null) {
					BY_ID.put(entry.id, entry);
					indexName(entry);
				}
			});
			Stray.LOGGER.info("Loaded {} Skyblock item ids", BY_ID.size());
		} catch (Exception exception) {
			Stray.LOGGER.warn("Could not read Skyblock item catalog", exception);
		}
	}

	/** Hands over every line of a table that comes with the mod. */
	static void readCatalog(String name, Consumer<String> line) throws IOException {
		try (InputStream raw = SkyblockItems.class.getResourceAsStream("/assets/stray/" + name + ".tsv.gz");
				BufferedReader reader = new BufferedReader(new InputStreamReader(new GZIPInputStream(raw), StandardCharsets.UTF_8))) {
			reader.lines().forEach(line);
		}
	}

	public static Entry get(String id) {
		load();
		return id == null ? null : BY_ID.get(id.trim().toUpperCase(Locale.ROOT));
	}

	public static boolean has(String id) {
		return get(id) != null;
	}

	public static String idFromName(String raw) {
		load();
		if (raw == null) {
			return null;
		}
		String name = Text.strip(raw).trim();
		String byName = BY_NAME.get(name.toLowerCase(Locale.ROOT));
		if (byName != null) {
			return byName;
		}
		String id = SkyblockRecipes.normalize(name);
		if (BY_ID.containsKey(id)) {
			return id;
		}
		String gem = id.endsWith("_GEMSTONE") ? id.substring(0, id.length() - "STONE".length()) : "";
		return BY_ID.containsKey(gem) ? gem : null;
	}

	public static Entry match(String query) {
		load();
		if (query == null || query.isBlank()) {
			return null;
		}
		String raw = query.trim();
		Entry byId = get(raw.replace(' ', '_'));
		if (byId != null) {
			return byId;
		}
		String needle = raw.toLowerCase(Locale.ROOT);
		Entry exact = null;
		int exacts = 0;
		for (Entry entry : BY_ID.values()) {
			if (entry.name.toLowerCase(Locale.ROOT).equals(needle)) {
				exact = entry;
				exacts++;
			}
		}
		return exacts == 1 ? exact : null;
	}

	public static List<String> suggest(String prefix, int limit) {
		load();
		if (prefix == null || prefix.isBlank()) {
			return List.of();
		}
		String idNeedle = prefix.trim().toUpperCase(Locale.ROOT).replace(' ', '_');
		String nameNeedle = prefix.trim().toLowerCase(Locale.ROOT);
		List<String> idPrefix = new ArrayList<>();
		List<String> namePrefix = new ArrayList<>();
		List<String> idContains = new ArrayList<>();
		List<String> nameContains = new ArrayList<>();
		for (Entry entry : BY_ID.values()) {
			String id = entry.id;
			String name = entry.name.toLowerCase(Locale.ROOT);
			if (id.startsWith(idNeedle)) {
				idPrefix.add(id);
			} else if (name.startsWith(nameNeedle)) {
				namePrefix.add(id);
			} else if (id.contains(idNeedle)) {
				idContains.add(id);
			} else if (name.contains(nameNeedle)) {
				nameContains.add(id);
			}
		}
		return Stream.of(idPrefix, namePrefix, idContains, nameContains).flatMap(ids -> ids.stream().sorted()).limit(limit).toList();
	}

	/**
	 * Sack lines and visitor offers use the display name. Spelling an id with
	 * spaces ("enchanted melon" from ENCHANTED_MELON) must not replace the item
	 * that is actually called that (Enchanted Melon is the block).
	 */
	private static void indexName(Entry entry) {
		String id = entry.id;
		String key = entry.name.trim().toLowerCase(Locale.ROOT);
		if (DISPLAY_NAMES.add(key) || SkyblockRecipes.normalize(entry.name).equals(id)
			|| BY_NAME.get(key).startsWith("BUILDER_") && !id.startsWith("BUILDER_")) {
			BY_NAME.put(key, id);
		}
		BY_NAME.putIfAbsent(id.replace('_', ' ').trim().toLowerCase(Locale.ROOT), id);
	}

	private static Entry parse(String line) {
		String[] parts = line.split("\t", -1);
		if (parts.length < 2 || parts[0].isBlank() || parts[1].isBlank()) {
			return null;
		}
		String id = parts[0].trim().toUpperCase(Locale.ROOT);
		Identifier item = identifier(parts[1]);
		if (item == null) {
			item = Identifier.withDefaultNamespace("paper");
		}
		String name = parts.length > 2 && !parts[2].isBlank() ? parts[2] : id;
		String rarity = parts.length > 3 ? parts[3] : "";
		Identifier model = parts.length > 4 ? identifier(parts[4]) : null;
		String skin = parts.length > 5 ? parts[5].trim() : "";
		int dye = -1;
		if (parts.length > 6 && parts[6].length() == 6) {
			try {
				dye = Integer.parseInt(parts[6], 16);
			} catch (NumberFormatException ignored) {
			}
		}
		return new Entry(id, item, name, rarity, model, skin, dye);
	}

	private static Identifier identifier(String raw) {
		if (raw.isBlank()) {
			return null;
		}
		String value = raw.trim();
		if (!value.contains(":")) {
			value = "minecraft:" + value;
		}
		return Identifier.tryParse(value.toLowerCase(Locale.ROOT));
	}
}
