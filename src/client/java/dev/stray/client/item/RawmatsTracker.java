package dev.stray.client.item;

import dev.stray.client.util.Text;
import dev.stray.client.config.StrayConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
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
			return need <= 0L ? 0f : Math.min(1f, have / (float) need);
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
		if (tracking()) {
			SkyblockProfileApi.tick(client);
		}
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

	/** Tracks an item, by its normalized id. */
	static void set(String id, long count) {
		StrayConfig config = StrayConfig.get();
		config.rawmatsMade = 0L;
		config.rawmatsItemId = id;
		config.rawmatsCount = StrayConfig.clampRawmatsCount(count);
		config.rawmatsHudEnabled = true;
		config.save();
		snapTick = Integer.MIN_VALUE;
		SkyblockProfileApi.load();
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
		SkyblockRecipes.Expand expand = StrayConfig.get().rawmatsEnchanted
			? SkyblockRecipes.Expand.ENCHANTED
			: SkyblockRecipes.Expand.RAW;
		Map<String, Long> owned = ItemStorage.counts(Minecraft.getInstance().player);
		String goal = upgradeGoal(id, count, owned);
		Map<String, Set<String>> converted = new LinkedHashMap<>();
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
		Map<String, Set<String>> used = recipeMaterials(goal, left, owned, need, expand);
		List<Line> lines = new ArrayList<>();
		for (Map.Entry<String, Long> entry : need.entrySet()) {
			String leaf = entry.getKey();
			lines.add(new Line(
				leaf,
				nameOf(leaf),
				ForgeCraft.iconOf(leaf),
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
			ForgeCraft.iconOf(goal),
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
		Set<String> seen = new HashSet<>();
		for (int step = 0; step < 8; step++) {
			List<String> next = SkyblockRecipes.usedIn(current);
			if (!seen.add(current) || next.size() != 1 || ownedCount(owned, current) < count) {
				break;
			}
			current = next.getFirst();
		}
		return current;
	}

	private static long ownedCount(Map<String, Long> owned, String id) {
		long total = 0L;
		for (Map.Entry<String, Long> entry : owned.entrySet()) {
			if (entry.getValue() > 0L && countsAs(SkyblockRecipes.normalize(entry.getKey())).contains(id)) {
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
		Map<String, Set<String>> converted
	) {
		Map<String, Long> pool = new HashMap<>();
		for (Map.Entry<String, Long> entry : owned.entrySet()) {
			if (entry.getValue() > 0L) {
				pool.merge(SkyblockRecipes.normalize(entry.getKey()), entry.getValue(), Long::sum);
			}
		}
		Map<String, Long> have = new HashMap<>();
		Map<String, Long> spent = new LinkedHashMap<>();
		SkyblockRecipes.collect(target, count, expand, (id, quantity) -> {
			long taken = take(pool, id, quantity);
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
		Map<String, Set<String>> converted
	) {
		Set<String> materials = Set.copyOf(need.keySet());
		for (Map.Entry<String, Long> entry : spent.entrySet()) {
			String id = entry.getKey();
			if (materials.contains(id) || !SkyblockRecipes.has(id)) {
				continue;
			}
			Map<String, Long> leaves = SkyblockRecipes.expand(id, entry.getValue(), expand);
			if (leaves.size() == 1) {
				Map.Entry<String, Long> leaf = leaves.entrySet().iterator().next();
				need.merge(leaf.getKey(), leaf.getValue(), Long::sum);
				have.merge(leaf.getKey(), leaf.getValue(), Long::sum);
				markConverted(converted, leaf.getKey(), id);
			}
		}
	}

	/** Spend {@code id} first, then starred and higher crimson tiers that count as it. */
	private static long take(Map<String, Long> pool, String id, long quantity) {
		long got = spend(pool, id, quantity);
		if (got >= quantity) {
			return got;
		}
		for (String owned : new ArrayList<>(pool.keySet())) {
			if (got < quantity && countsAs(owned).contains(id)) {
				got += spend(pool, owned, quantity - got);
			}
		}
		return got;
	}

	private static long spend(Map<String, Long> pool, String id, long quantity) {
		long have = pool.getOrDefault(id, 0L);
		if (have <= quantity) {
			pool.remove(id);
			return have;
		}
		pool.put(id, have - quantity);
		return quantity;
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
		Map<String, Set<String>> converted
	) {
		boolean crafted = SkyblockRecipes.has(target);
		Map<String, Long> leftover = new HashMap<>();
		owned:
		for (Map.Entry<String, Long> entry : pool.entrySet()) {
			String id = entry.getKey();
			long count = entry.getValue();
			if (crafted && sameItem(id, target)) {
				continue;
			}
			for (String match : countsAs(id)) {
				if (need.containsKey(match)) {
					have.merge(match, count, Long::sum);
					continue owned;
				}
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
	private static Map<String, Set<String>> recipeMaterials(
		String target,
		long count,
		Map<String, Long> owned,
		Map<String, Long> need,
		SkyblockRecipes.Expand expand
	) {
		SkyblockRecipes.Recipe recipe = SkyblockRecipes.get(target);
		if (recipe == null) {
			return Map.of();
		}
		long crafts = Math.max(1L, Math.ceilDiv(count, recipe.output()));
		Map<String, Set<String>> used = new HashMap<>();
		for (Map.Entry<String, Long> ingredient : recipe.ingredients().entrySet()) {
			String id = ingredient.getKey();
			if (need.containsKey(id) || ownedCount(owned, id) >= ingredient.getValue() * crafts) {
				continue;
			}
			for (String leaf : SkyblockRecipes.expand(id, 1L, expand).keySet()) {
				if (need.containsKey(leaf)) {
					used.computeIfAbsent(leaf, key -> new LinkedHashSet<>()).add(id);
				}
			}
		}
		return used;
	}

	private static String noteOf(String leaf, Set<String> used, Set<String> converted) {
		List<String> recipe = distinctOthers(leaf, used);
		if (!recipe.isEmpty()) {
			return "Used in " + joinNames(recipe);
		}
		List<String> from = distinctOthers(leaf, converted);
		return from.isEmpty() ? "" : "from " + joinNames(from);
	}

	private static List<String> distinctOthers(String leaf, Set<String> ids) {
		List<String> out = new ArrayList<>();
		if (ids != null) {
			for (String id : ids) {
				if (!sameItem(id, leaf)) {
					out.add(id);
				}
			}
		}
		return out;
	}

	private static String joinNames(List<String> ids) {
		String first = nameOf(ids.getFirst());
		return ids.size() == 1 ? first : first + ", " + nameOf(ids.get(1)) + (ids.size() > 2 ? " +" + (ids.size() - 2) : "");
	}

	private static void markConverted(Map<String, Set<String>> converted, String leaf, String source) {
		if (!sameItem(source, leaf)) {
			converted.computeIfAbsent(leaf, key -> new LinkedHashSet<>()).add(source);
		}
	}

	/** True when {@code id} is a raw ingredient of a needed compact, e.g. cobble → enchanted cobble. */
	private static boolean ingredientOfNeed(String id, Map<String, Long> need) {
		for (String leaf : need.keySet()) {
			SkyblockRecipes.Recipe recipe = SkyblockRecipes.get(leaf);
			if (recipe != null && recipe.ingredients().size() == 1 && recipe.ingredients().containsKey(id)) {
				return true;
			}
		}
		return false;
	}

	private static void craftUp(
		Map<String, Long> need,
		Map<String, Long> leftover,
		Map<String, Long> have,
		Map<String, Set<String>> converted
	) {
		for (String leaf : need.keySet()) {
			SkyblockRecipes.Recipe recipe = SkyblockRecipes.get(leaf);
			if (recipe == null) {
				continue;
			}
			long crafts = Long.MAX_VALUE;
			for (Map.Entry<String, Long> ingredient : recipe.ingredients().entrySet()) {
				long avail = need.containsKey(ingredient.getKey()) ? 0L : leftover.getOrDefault(ingredient.getKey(), 0L);
				crafts = Math.min(crafts, avail / ingredient.getValue());
			}
			if (crafts <= 0L) {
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
			if (id.startsWith(CRIMSON[i])) {
				String rest = id.substring(CRIMSON[i].length());
				for (int j = 0; j < i; j++) {
					out.add(CRIMSON[j] + rest);
				}
				out.add(rest);
				break;
			}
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
		StringBuilder out = new StringBuilder(pretty.length());
		boolean cap = true;
		for (int i = 0; i < pretty.length(); i++) {
			char c = pretty.charAt(i);
			out.append(cap && c >= 'a' && c <= 'z' ? (char) (c - 32) : c);
			cap = c == ' ';
		}
		return out.toString();
	}
}
