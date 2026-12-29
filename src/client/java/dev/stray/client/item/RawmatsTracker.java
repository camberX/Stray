package dev.stray.client.item;

import dev.stray.client.util.Text;
import dev.stray.client.config.StrayConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class RawmatsTracker {
	private static final String[] CRIMSON = {"HOT_", "BURNING_", "FIERY_", "INFERNAL_"};
	private static final Pattern CRAFT = Pattern.compile("(?i)^you (?:super)?crafted\\s+(.+?)(?:\\s+x([\\d,]+))?!?$");

	public record Line(String id, String name, ItemStack icon, long have, long need, String note) {
		public boolean done() {
			return have >= need && need > 0L;
		}

		public boolean hasNote() {
			return note != null && !note.isBlank();
		}

		public long remaining() {
			return Math.max(0L, need - have);
		}

		public float progress() {
			if (need <= 0L) {
				return 0f;
			}
			return Math.min(1f, have / (float) need);
		}
	}

	public record Snapshot(
		String id,
		String name,
		ItemStack icon,
		List<Line> lines,
		long complete,
		long total,
		long crafts,
		long made,
		boolean recipe,
		boolean sawEnder,
		boolean sawBackpack,
		boolean sawSacks
	) {
		public static Snapshot none() {
			return new Snapshot("", "", ItemStack.EMPTY, List.of(), 0L, 0L, 1L, 0L, false, false, false, false);
		}

		public boolean present() {
			return id != null && !id.isBlank();
		}

		public boolean finished() {
			return present() && made >= crafts;
		}

		public float progress() {
			if (lines.isEmpty()) {
				return 0f;
			}
			double sum = 0d;
			for (Line line : lines) {
				sum += line.progress();
			}
			return (float) (sum / lines.size());
		}
	}

	private RawmatsTracker() {
	}

	public static void init() {
		SkyblockRecipes.load();
	}

	public static void tick(Minecraft client) {
		// Also without a goal: the counts of a session are only read once, so nothing may be missed.
		ItemStorage.tick(client);
		if (!tracking()) {
			return;
		}
		SkyblockProfileApi.tick(client);
	}

	public static boolean tracking() {
		String id = StrayConfig.get().rawmatsItemId;
		return id != null && !id.isBlank();
	}

	public static void clear() {
		StrayConfig config = StrayConfig.get();
		config.rawmatsMade = 0L;
		config.rawmatsItemId = "";
		config.rawmatsCount = 1L;
		config.save();
	}

	/**
	 * {@code You Supercrafted Enchanted Sugar Cane x397!}, without the count when
	 * it is one. Only the tracked item is progress: the materials it used are
	 * gone and fewer are left to make. Every supercraft also takes its
	 * materials off the sacks right away, before the sack message does.
	 */
	public static void onChat(Component message) {
		if (!tracking() || message == null) {
			return;
		}
		String text = Text.strip(message.getString()).trim();
		Matcher matcher = CRAFT.matcher(text);
		if (!matcher.find()) {
			return;
		}
		StrayConfig config = StrayConfig.get();
		String tracked = SkyblockRecipes.normalize(config.rawmatsItemId);
		String id = SackLive.idOf(matcher.group(1).trim());
		long count = matcher.group(2) == null ? 1L : Text.count(matcher.group(2));
		if (id != null && text.regionMatches(true, 0, "You Supercrafted", 0, 16)) {
			ItemStorage.addSupercraft(id, count);
			snapTick = Integer.MIN_VALUE;
		}
		if (id == null || count <= 0L || !SkyblockRecipes.has(tracked) || !SkyblockRecipes.normalize(id).equals(tracked)) {
			return;
		}
		config.rawmatsMade = Math.min(StrayConfig.clampRawmatsCount(config.rawmatsCount), config.rawmatsMade + count);
		config.save();
		snapTick = Integer.MIN_VALUE;
	}

	public static String set(String query) {
		return set(query, 1L);
	}

	public static String set(String query, long count) {
		String id = SkyblockRecipes.normalize(query);
		if (id.isBlank()) {
			return "";
		}
		StrayConfig config = StrayConfig.get();
		config.rawmatsMade = 0L;
		config.rawmatsItemId = id;
		config.rawmatsCount = StrayConfig.clampRawmatsCount(count);
		config.rawmatsHudEnabled = true;
		config.save();
		snapTick = Integer.MIN_VALUE;
		SkyblockProfileApi.load();
		return id;
	}

	private static int snapTick = Integer.MIN_VALUE;
	private static boolean snapEnchanted;
	private static long snapCount = 1L;
	private static String snapId = "";
	private static Snapshot snapCache = Snapshot.none();

	public static Snapshot snapshot() {
		String id = SkyblockRecipes.normalize(StrayConfig.get().rawmatsItemId);
		if (id.isBlank()) {
			snapTick = Integer.MIN_VALUE;
			snapCache = Snapshot.none();
			return snapCache;
		}
		Minecraft client = Minecraft.getInstance();
		int tick = client.player == null ? -1 : client.player.tickCount;
		boolean enchanted = StrayConfig.get().rawmatsEnchanted;
		long count = StrayConfig.clampRawmatsCount(StrayConfig.get().rawmatsCount);
		if (tick == snapTick && enchanted == snapEnchanted && count == snapCount && id.equals(snapId)) {
			return snapCache;
		}
		snapTick = tick;
		snapEnchanted = enchanted;
		snapCount = count;
		snapId = id;
		snapCache = compute(id, count);
		return snapCache;
	}

	private static Snapshot compute(String id, long count) {
		SkyblockRecipes.load();
		SkyblockRecipes.Expand expand = StrayConfig.get().rawmatsEnchanted
			? SkyblockRecipes.Expand.ENCHANTED
			: SkyblockRecipes.Expand.RAW;
		Minecraft client = Minecraft.getInstance();
		Player player = client.player;
		Map<String, Long> owned = player == null ? Map.of() : ItemStorage.counts(player);
		String goal = upgradeGoal(id, count, owned);
		Map<String, LinkedHashSet<String>> converted = new LinkedHashMap<>();
		Map<String, Long> need = new LinkedHashMap<>();
		boolean recipe = SkyblockRecipes.has(goal);
		long made = recipe && goal.equals(id) ? Math.min(count, StrayConfig.get().rawmatsMade) : 0L;
		if (recipe && StrayConfig.get().rawmatsCountOwned) {
			// Not added together: one you just made is usually also one you have.
			made = Math.max(made, Math.min(count, ownedCount(owned, goal)));
		}
		long left = count - made;
		Map<String, Long> have = tally(goal, left, owned, expand, need, converted);
		if (need.isEmpty() && left > 0L) {
			need.put(goal, left);
		}
		Map<String, List<String>> used = recipeMaterials(goal, left, owned, need, expand);
		List<Line> lines = new ArrayList<>();
		for (Map.Entry<String, Long> entry : need.entrySet()) {
			String leaf = entry.getKey();
			lines.add(new Line(
				leaf,
				nameOf(leaf),
				iconOf(leaf),
				have.getOrDefault(leaf, 0L),
				entry.getValue(),
				noteOf(leaf, used.get(leaf), converted.get(leaf))
			));
		}
		lines.sort(Comparator
			.comparing((Line line) -> line.done())
			.thenComparing(line -> line.have() <= 0L ? 0 : 1)
			.thenComparing(Line::name, String.CASE_INSENSITIVE_ORDER));
		long complete = 0L;
		for (Line line : lines) {
			if (line.done()) {
				complete++;
			}
		}
		return new Snapshot(
			goal,
			nameOf(goal),
			iconOf(goal),
			List.copyOf(lines),
			complete,
			lines.size(),
			count,
			made,
			recipe,
			ItemStorage.sawEnder(),
			ItemStorage.sawBackpack(),
			ItemStorage.sawSacks()
		);
	}

	/**
	 * A 355 you already own is the ingredient for a 455, not a pile of plates
	 * to gather again. If that drill is only used by one recipe, follow it.
	 * An item without a recipe is tracked for itself and stays the goal.
	 */
	private static String upgradeGoal(String id, long count, Map<String, Long> owned) {
		if (!SkyblockRecipes.has(id) || StrayConfig.get().rawmatsCountOwned && id.endsWith("_GEM")) {
			return id; // enough gems of a tier are a finished goal, not a start on the next tier
		}
		String current = id;
		LinkedHashSet<String> seen = new LinkedHashSet<>();
		for (int step = 0; step < 8; step++) {
			if (!seen.add(current) || ownedCount(owned, current) < count) {
				break;
			}
			List<String> next = SkyblockRecipes.usedIn(current);
			if (next.size() != 1) {
				break;
			}
			String upgrade = next.get(0);
			if (upgrade == null || upgrade.isBlank() || upgrade.equals(current)) {
				break;
			}
			current = upgrade;
		}
		return current;
	}

	private static long ownedCount(Map<String, Long> owned, String id) {
		long total = 0L;
		for (Map.Entry<String, Long> entry : owned.entrySet()) {
			if (entry.getKey() == null || entry.getValue() == null || entry.getValue() <= 0L) {
				continue;
			}
			if (countsAs(SkyblockRecipes.normalize(entry.getKey())).contains(id)) {
				total += entry.getValue();
			}
		}
		return total;
	}

	/**
	 * SkyOcean's craft helper spends owned items on the recipe node itself.
	 * A golden plate in the bag covers every material in that plate, including
	 * plates made from more than one ingredient. Compacts that are not on this
	 * tree still count when they break down into one listed material. So do owned
	 * steps of one material: a fine gemstone shows as the rough ones in it.
	 */
	private static Map<String, Long> tally(
		String target,
		long count,
		Map<String, Long> owned,
		SkyblockRecipes.Expand expand,
		Map<String, Long> need,
		Map<String, LinkedHashSet<String>> converted
	) {
		Map<String, Long> pool = new HashMap<>();
		for (Map.Entry<String, Long> entry : owned.entrySet()) {
			if (entry.getKey() == null || entry.getValue() == null || entry.getValue() <= 0L) {
				continue;
			}
			pool.merge(SkyblockRecipes.normalize(entry.getKey()), entry.getValue(), Long::sum);
		}
		Map<String, Long> have = new HashMap<>();
		Map<String, Long> spent = new LinkedHashMap<>();
		SkyblockRecipes.collect(target, count, expand, (id, quantity) -> {
			long taken = RawmatsTracker.take(pool, id, quantity);
			if (taken > 0L) {
				spent.merge(id, taken, Long::sum);
			}
			return taken;
		}, need, have);
		creditSteps(spent, need, have, expand, converted);
		creditLeftovers(target, need, pool, have, expand, converted);
		return have;
	}

	/** Owned steps left the need smaller. Show them as progress on their one material instead. */
	private static void creditSteps(
		Map<String, Long> spent,
		Map<String, Long> need,
		Map<String, Long> have,
		SkyblockRecipes.Expand expand,
		Map<String, LinkedHashSet<String>> converted
	) {
		Set<String> materials = Set.copyOf(need.keySet());
		for (Map.Entry<String, Long> entry : spent.entrySet()) {
			String id = entry.getKey();
			if (materials.contains(id) || !SkyblockRecipes.has(id)) {
				continue;
			}
			Map<String, Long> leaves = SkyblockRecipes.expand(id, entry.getValue(), expand);
			if (leaves.size() != 1) {
				continue;
			}
			Map.Entry<String, Long> leaf = leaves.entrySet().iterator().next();
			need.merge(leaf.getKey(), leaf.getValue(), Long::sum);
			have.merge(leaf.getKey(), leaf.getValue(), Long::sum);
			markConverted(converted, leaf.getKey(), id);
		}
	}

	/** Spend {@code id} first, then starred and higher crimson tiers that count as it. */
	private static long take(Map<String, Long> pool, String id, long quantity) {
		if (quantity <= 0L || pool.isEmpty() || id == null || id.isBlank()) {
			return 0L;
		}
		long got = spend(pool, id, quantity);
		if (got >= quantity) {
			return got;
		}
		List<String> keys = new ArrayList<>(pool.keySet());
		for (String owned : keys) {
			if (got >= quantity) {
				break;
			}
			if (owned.equals(id) || !countsAs(owned).contains(id)) {
				continue;
			}
			got += spend(pool, owned, quantity - got);
		}
		return got;
	}

	private static long spend(Map<String, Long> pool, String id, long quantity) {
		long have = pool.getOrDefault(id, 0L);
		if (have <= 0L || quantity <= 0L) {
			return 0L;
		}
		long use = Math.min(have, quantity);
		long left = have - use;
		if (left <= 0L) {
			pool.remove(id);
		} else {
			pool.put(id, left);
		}
		return use;
	}

	/**
	 * Stacks the tree did not visit. A single compact still covers its leaf
	 * (enchanted iron toward iron). Raw cobble still crafts up into an
	 * enchanted leaf. The target itself is not a material, unless it has no
	 * recipe: then it is the only line, and owned copies fill it.
	 */
	private static void creditLeftovers(
		String target,
		Map<String, Long> need,
		Map<String, Long> pool,
		Map<String, Long> have,
		SkyblockRecipes.Expand expand,
		Map<String, LinkedHashSet<String>> converted
	) {
		boolean crafted = SkyblockRecipes.has(target);
		Map<String, Long> leftover = new HashMap<>();
		List<Map.Entry<String, Long>> entries = new ArrayList<>(pool.entrySet());
		for (Map.Entry<String, Long> entry : entries) {
			String id = entry.getKey();
			long count = entry.getValue();
			if (count <= 0L || crafted && sameItem(id, target)) {
				continue;
			}
			boolean direct = false;
			for (String match : countsAs(id)) {
				if (need.containsKey(match)) {
					have.merge(match, count, Long::sum);
					direct = true;
					break;
				}
			}
			if (direct) {
				continue;
			}
			Map<String, Long> leaves = SkyblockRecipes.has(id)
				? SkyblockRecipes.expand(id, count, expand)
				: Map.of(id, count);
			if (leaves.size() != 1) {
				continue;
			}
			Map.Entry<String, Long> leaf = leaves.entrySet().iterator().next();
			if (need.containsKey(leaf.getKey())) {
				have.merge(leaf.getKey(), leaf.getValue(), Long::sum);
				markConverted(converted, leaf.getKey(), id);
			} else if (expand == SkyblockRecipes.Expand.ENCHANTED && ingredientOfNeed(leaf.getKey(), need)) {
				leftover.merge(leaf.getKey(), leaf.getValue(), Long::sum);
			}
		}
		if (expand == SkyblockRecipes.Expand.ENCHANTED) {
			craftUp(need, leftover, have, converted);
		}
	}

	/**
	 * Direct ingredients that still have to be crafted. A 355 you already own
	 * is not listed, even when its materials overlap the plates for the 455.
	 */
	private static Map<String, List<String>> recipeMaterials(
		String target,
		long count,
		Map<String, Long> owned,
		Map<String, Long> need,
		SkyblockRecipes.Expand expand
	) {
		SkyblockRecipes.Recipe recipe = SkyblockRecipes.get(target);
		if (recipe == null || recipe.ingredients().isEmpty()) {
			return Map.of();
		}
		long output = Math.max(1L, recipe.output());
		long crafts = count <= 0L ? 0L : (count + output - 1L) / output;
		Map<String, LinkedHashSet<String>> used = new LinkedHashMap<>();
		for (Map.Entry<String, Long> ingredient : recipe.ingredients().entrySet()) {
			String id = ingredient.getKey();
			if (need.containsKey(id)) {
				continue;
			}
			long required = ingredient.getValue() * Math.max(1L, crafts);
			if (ownedCount(owned, id) >= required) {
				continue;
			}
			Map<String, Long> leaves = SkyblockRecipes.expand(id, 1L, expand);
			for (String leaf : leaves.keySet()) {
				if (need.containsKey(leaf) && !leaf.equals(id)) {
					used.computeIfAbsent(leaf, key -> new LinkedHashSet<>()).add(id);
				}
			}
		}
		if (used.isEmpty()) {
			return Map.of();
		}
		Map<String, List<String>> out = new LinkedHashMap<>();
		for (Map.Entry<String, LinkedHashSet<String>> entry : used.entrySet()) {
			out.put(entry.getKey(), List.copyOf(entry.getValue()));
		}
		return out;
	}

	private static String noteOf(String leaf, List<String> used, Set<String> converted) {
		List<String> recipe = distinctOthers(leaf, used);
		if (!recipe.isEmpty()) {
			return "Used in " + joinNames(recipe);
		}
		List<String> from = distinctOthers(leaf, converted);
		if (!from.isEmpty()) {
			return "from " + joinNames(from);
		}
		return "";
	}

	private static List<String> distinctOthers(String leaf, Iterable<String> ids) {
		if (ids == null) {
			return List.of();
		}
		List<String> out = new ArrayList<>();
		for (String id : ids) {
			if (id == null || id.isBlank() || sameItem(id, leaf) || out.contains(id)) {
				continue;
			}
			out.add(id);
		}
		return out;
	}

	private static String joinNames(List<String> ids) {
		int shown = Math.min(ids.size(), 2);
		StringBuilder out = new StringBuilder();
		for (int i = 0; i < shown; i++) {
			if (i > 0) {
				out.append(", ");
			}
			out.append(nameOf(ids.get(i)));
		}
		if (ids.size() > shown) {
			out.append(" +").append(ids.size() - shown);
		}
		return out.toString();
	}

	private static void markConverted(Map<String, LinkedHashSet<String>> converted, String leaf, String source) {
		if (converted == null || source == null || sameItem(source, leaf)) {
			return;
		}
		converted.computeIfAbsent(leaf, key -> new LinkedHashSet<>()).add(source);
	}

	/** True when {@code id} is a raw ingredient of a needed compact, e.g. cobble → enchanted cobble. */
	private static boolean ingredientOfNeed(String id, Map<String, Long> need) {
		for (String leaf : need.keySet()) {
			SkyblockRecipes.Recipe recipe = SkyblockRecipes.get(leaf);
			if (recipe == null) {
				continue;
			}
			if (recipe.ingredients().size() == 1 && recipe.ingredients().containsKey(id)) {
				return true;
			}
		}
		return false;
	}

	private static void craftUp(
		Map<String, Long> need,
		Map<String, Long> leftover,
		Map<String, Long> have,
		Map<String, LinkedHashSet<String>> converted
	) {
		for (String leaf : need.keySet()) {
			SkyblockRecipes.Recipe recipe = SkyblockRecipes.get(leaf);
			if (recipe == null || recipe.ingredients().isEmpty()) {
				continue;
			}
			long crafts = Long.MAX_VALUE;
			for (Map.Entry<String, Long> ingredient : recipe.ingredients().entrySet()) {
				if (need.containsKey(ingredient.getKey())) {
					crafts = 0L;
					break;
				}
				long avail = leftover.getOrDefault(ingredient.getKey(), 0L);
				crafts = Math.min(crafts, avail / ingredient.getValue());
			}
			if (crafts <= 0L || crafts == Long.MAX_VALUE) {
				continue;
			}
			have.merge(leaf, crafts * recipe.output(), Long::sum);
			for (Map.Entry<String, Long> ingredient : recipe.ingredients().entrySet()) {
				leftover.merge(ingredient.getKey(), -crafts * ingredient.getValue(), Long::sum);
				markConverted(converted, leaf, ingredient.getKey());
			}
		}
	}

	private static boolean sameItem(String left, String right) {
		if (left.equals(right)) {
			return true;
		}
		return stripStar(left).equals(stripStar(right));
	}

	private static List<String> countsAs(String id) {
		List<String> out = new ArrayList<>();
		out.add(id);
		String star = stripStar(id);
		if (!star.equals(id)) {
			out.add(star);
		}
		for (int i = 0; i < CRIMSON.length; i++) {
			if (!id.startsWith(CRIMSON[i])) {
				continue;
			}
			String rest = id.substring(CRIMSON[i].length());
			for (int j = 0; j < i; j++) {
				out.add(CRIMSON[j] + rest);
			}
			out.add(rest);
			break;
		}
		return out;
	}

	private static String stripStar(String id) {
		return id.startsWith("STARRED_") ? id.substring(8) : id;
	}

	static String nameOf(String id) {
		SkyblockItems.Entry entry = SkyblockItems.get(id);
		if (entry != null && entry.name() != null && !entry.name().isBlank()) {
			return entry.name();
		}
		String pretty = id.replace('_', ' ').toLowerCase(Locale.ROOT);
		if (pretty.isEmpty()) {
			return id;
		}
		StringBuilder out = new StringBuilder(pretty.length());
		boolean cap = true;
		for (int i = 0; i < pretty.length(); i++) {
			char c = pretty.charAt(i);
			if (cap && c >= 'a' && c <= 'z') {
				out.append((char) (c - 32));
				cap = false;
			} else {
				out.append(c);
				cap = c == ' ';
			}
		}
		return out.toString();
	}

	private static ItemStack iconOf(String id) {
		ItemIds.Preview preview = ItemIds.resolve("sb:" + id);
		if (preview.stack() != null && !preview.stack().isEmpty()) {
			return preview.stack();
		}
		return ItemIds.resolve("minecraft:" + id.toLowerCase(Locale.ROOT)).stack();
	}
}
