package dev.stray.client.item;

import dev.stray.client.util.Text;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.nbt.TagParser;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemLore;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Live inventory plus Ender Chest / backpack / sack counts from the Skyblock profile API.
 * <p>
 * API storage is a snapshot. Pulling a stack into your inventory would count it
 * twice if we added live inventory on top of that snapshot. While a bag or
 * Ender Chest is open, slot deltas update an adjustment so moved items stay
 * counted once. Armor is part of {@link Inventory#getContainerSize()} and is
 * not counted a second time.
 */
public final class ItemStorage {
	private static final String[] CONTENT_KEYS = {
		"backpack_contents",
		"greater_backpack_contents",
		"jumbo_backpack_contents",
		"container",
		"ender_chest_contents",
		"personal_compact_0",
		"personal_compact_1",
		"personal_compact_2",
		"personal_deletor_0",
		"personal_deletor_1"
	};

	private static final Pattern STORED = Pattern.compile("(?i)stored:\\s*([\\d,.]+\\s*[kmb]?)");
	private static final Pattern GEMSTONES = Pattern.compile("([A-Za-z]+) Gemstones$");
	private static final Pattern GEM_TIER = Pattern.compile("(?i)^\\s*(rough|flawed|fine|flawless|perfect):\\s*([\\d,.]+\\s*[kmb]?)");
	private static final Map<String, Map<String, Long>> PAGES = new HashMap<>();
	/** Counting the slots of an open sack, where an empty one is a count too. */
	private static boolean readingSack;
	private static volatile Map<String, Long> apiEnder = Map.of();
	private static volatile Map<String, Long> apiBackpack = Map.of();
	private static volatile Map<String, Long> apiSacks = Map.of();
	private static volatile boolean apiEnderReady;
	private static volatile boolean apiBackpackReady;
	private static volatile boolean apiSacksReady;
	private static volatile boolean sacksLive;
	private static final Map<String, Long> enderAdjust = new HashMap<>();
	private static final Map<String, Long> backpackAdjust = new HashMap<>();
	/** A sack message covers up to 30 seconds, so by then it has reported the craft. */
	private static final long PENDING_MS = 40_000L;
	/** Supercrafts the sack messages have not reported yet. Game thread only. */
	private static final List<Pending> PENDING = new ArrayList<>();
	/** Every item the sacks were seen to hold: crafting one of these puts it in a sack. */
	private static final Set<String> SACK_IDS = ConcurrentHashMap.newKeySet();

	private record Pending(long at, Map<String, Long> used, String made, long count) {
	}

	private static String openKind;
	private static String openTitle = "";
	private static Map<String, Long> openCounts = Map.of();

	private ItemStorage() {
	}

	public static void tick(Minecraft client) {
		if (client.player == null || !(client.gui.screen() instanceof AbstractContainerScreen<?> container)) {
			resetOpen();
			return;
		}
		String title = plain(container.getTitle());
		String kind = kind(title);
		if (kind == null) {
			resetOpen();
			return;
		}
		AbstractContainerMenu menu = container.getMenu();
		Map<String, Long> counts = new HashMap<>();
		readingSack = kind.equals("sack");
		boolean prior = ItemAppearance.suppress();
		try {
			int end = Math.max(0, menu.slots.size() - 36);
			for (int i = 0; i < end; i++) {
				addStack(menu.slots.get(i).getItem(), counts, true);
			}
		} finally {
			ItemAppearance.resume(prior);
		}
		if ((kind.equals("ender") || kind.equals("backpack")) && kind.equals(openKind) && title.equals(openTitle)) {
			nudge(kind.equals("ender") ? enderAdjust : backpackAdjust, openCounts, counts);
		}
		String page = kind + ":" + title.toLowerCase(Locale.ROOT);
		if (!counts.isEmpty() || !PAGES.containsKey(page)) {
			PAGES.put(page, Map.copyOf(counts));
			if (readingSack && !counts.isEmpty()) {
				commitSackSeen(counts);
			}
		}
		readingSack = false;
		openKind = kind;
		openTitle = title;
		openCounts = counts;
		countTick = Integer.MIN_VALUE;
	}

	public static void applyApi(Map<String, Long> ender, Map<String, Long> backpacks, Map<String, Long> sacks) {
		if (ender != null) {
			apiEnder = Map.copyOf(ender);
			apiEnderReady = true;
			enderAdjust.clear();
		}
		if (backpacks != null) {
			apiBackpack = Map.copyOf(backpacks);
			apiBackpackReady = true;
			backpackAdjust.clear();
		}
		if (sacks != null) {
			apiSacks = Map.copyOf(sacks);
			SACK_IDS.addAll(apiSacks.keySet());
			apiSacksReady = true;
		}
		countTick = Integer.MIN_VALUE;
	}

	/** Everything known is another profile's. */
	static void forget() {
		apiEnder = Map.of();
		apiBackpack = Map.of();
		apiSacks = Map.of();
		apiEnderReady = false;
		apiBackpackReady = false;
		apiSacksReady = false;
		sacksLive = false;
		enderAdjust.clear();
		backpackAdjust.clear();
		PAGES.clear();
		PENDING.clear();
		SACK_IDS.clear();
		resetOpen();
		countTick = Integer.MIN_VALUE;
	}

	public static boolean sackScreenOpen() {
		return "sack".equals(openKind);
	}

	private static void commitSackSeen(Map<String, Long> seen) {
		Map<String, Long> next = new HashMap<>(apiSacks);
		next.putAll(seen);
		apiSacks = Map.copyOf(next);
		SACK_IDS.addAll(seen.keySet());
		PENDING.clear();
		sacksLive = true;
		countTick = Integer.MIN_VALUE;
	}

	/**
	 * A supercraft uses up sack items at once, but the sack message saying so comes up to 30 seconds
	 * later. Until then the craft is taken off here.
	 */
	public static void addSupercraft(String id, long count) {
		String made = SkyblockRecipes.normalize(id);
		SkyblockRecipes.Recipe recipe = SkyblockRecipes.get(made);
		if (recipe == null || count <= 0L) {
			return;
		}
		long crafts = Math.ceilDiv(count, recipe.output());
		Map<String, Long> used = new HashMap<>();
		recipe.ingredients().forEach((item, amount) -> used.merge(SkyblockRecipes.normalize(item), amount * crafts, Long::sum));
		PENDING.add(new Pending(System.currentTimeMillis(), used, made, count));
		countTick = Integer.MIN_VALUE;
	}

	/** A sack message came in: it has the real numbers for the crafts before it. */
	public static void settleSupercrafts(Set<String> removed) {
		long now = System.currentTimeMillis();
		// One made just before the message may be too late for it, unless its materials are listed.
		PENDING.removeIf(craft -> now - craft.at() > 1000L || !Collections.disjoint(craft.used().keySet(), removed));
		countTick = Integer.MIN_VALUE;
	}

	private static Map<String, Long> sacksAfterCrafts() {
		long now = System.currentTimeMillis();
		PENDING.removeIf(craft -> now - craft.at() > PENDING_MS);
		if (PENDING.isEmpty()) {
			return apiSacks;
		}
		Map<String, Long> out = new HashMap<>(apiSacks);
		for (Pending craft : PENDING) {
			craft.used().forEach((id, amount) -> out.computeIfPresent(id, (key, have) -> have > amount ? have - amount : null));
			// Anything else lands in the inventory, which is counted already.
			if (SACK_IDS.contains(craft.made())) {
				out.merge(craft.made(), craft.count(), Long::sum);
			}
		}
		return out;
	}

	public static void applySackDelta(String id, long delta) {
		String key = SkyblockRecipes.normalize(id);
		if (key.isBlank() || delta == 0L) {
			return;
		}
		SACK_IDS.add(key);
		Map<String, Long> next = new HashMap<>(apiSacks);
		long count = next.getOrDefault(key, 0L) + delta;
		if (count > 0L) {
			next.put(key, count);
		} else {
			next.remove(key);
		}
		apiSacks = Map.copyOf(next);
		sacksLive = true;
		countTick = Integer.MIN_VALUE;
	}

	public static boolean hasApiStorage() {
		return apiEnderReady || apiBackpackReady || apiSacksReady;
	}

	public static boolean sawEnder() {
		return apiEnderReady || hasPage("ender");
	}

	public static boolean sawBackpack() {
		return apiBackpackReady || hasPage("backpack");
	}

	public static boolean sawSacks() {
		return apiSacksReady || sacksLive || hasPage("sack");
	}

	private static int countTick = Integer.MIN_VALUE;
	private static int countPlayer;
	private static Map<String, Long> countCache = Map.of();

	public static Map<String, Long> counts(Player player) {
		if (player == null) {
			return Map.of();
		}
		int tick = player.tickCount;
		int id = System.identityHashCode(player);
		if (tick == countTick && id == countPlayer) {
			return countCache;
		}
		Map<String, Long> out = new HashMap<>();
		Inventory inventory = player.getInventory();
		int size = inventory.getContainerSize();
		for (int i = 0; i < size; i++) {
			addStack(inventory.getItem(i), out, false);
		}
		if (Minecraft.getInstance().gui.screen() instanceof AbstractContainerScreen<?> container) {
			addStack(container.getMenu().getCarried(), out, false);
		}
		addStored(out, "ender", apiEnderReady ? apiEnder : null, enderAdjust);
		addStored(out, "backpack", apiBackpackReady ? apiBackpack : null, backpackAdjust);
		addSacks(out);
		if (!apiEnderReady && !apiBackpackReady) {
			addPages(out, "storage");
		}
		countTick = tick;
		countPlayer = id;
		countCache = out;
		return out;
	}

	private static final String[] DRILL_PARTS = {"drill_part_engine", "drill_part_fuel_tank", "drill_part_upgrade_module"};
	private static int drillTick = Integer.MIN_VALUE;
	private static int drillPlayer;
	private static Map<String, Long> drillCache = Map.of();

	/** The parts built into the drills in the inventory's 36 slots. */
	public static Map<String, Long> inDrills(Player player) {
		int id = System.identityHashCode(player);
		if (player.tickCount == drillTick && id == drillPlayer) {
			return drillCache;
		}
		Map<String, Long> out = new HashMap<>();
		for (ItemStack stack : player.getInventory().getNonEquipmentItems()) {
			if (stack.isEmpty()) {
				continue;
			}
			CompoundTag extra = extra(stack);
			for (String part : DRILL_PARTS) {
				String item = extra.getStringOr(part, "");
				if (!item.isBlank()) {
					out.merge(SkyblockRecipes.normalize(item), 1L, Long::sum);
				}
			}
		}
		drillTick = player.tickCount;
		drillPlayer = id;
		drillCache = out;
		return out;
	}

	private static int usableTick = Integer.MIN_VALUE;
	private static int usablePlayer;
	private static Map<String, Long> usableCache = Map.of();

	/** What menus like the forge can take: the inventory's 36 slots and the sacks, no storage. */
	public static Map<String, Long> usable(Player player) {
		int id = System.identityHashCode(player);
		if (player.tickCount == usableTick && id == usablePlayer) {
			return usableCache;
		}
		Map<String, Long> out = new HashMap<>();
		addSacks(out);
		for (ItemStack stack : player.getInventory().getNonEquipmentItems()) {
			String item = idOf(stack);
			if (item != null) {
				out.merge(item, (long) stack.getCount(), Long::sum);
			}
		}
		usableTick = player.tickCount;
		usablePlayer = id;
		usableCache = out;
		return out;
	}

	public static void addCounts(Tag tag, Map<String, Long> out, boolean nestStorage) {
		addTag(tag, out, 0, nestStorage);
	}

	private static void resetOpen() {
		openKind = null;
		openTitle = "";
		openCounts = Map.of();
	}

	/** Positive delta = items left the container (usually into inventory). */
	private static void nudge(Map<String, Long> adjust, Map<String, Long> previous, Map<String, Long> current) {
		Set<String> ids = new HashSet<>(previous.keySet());
		ids.addAll(current.keySet());
		for (String id : ids) {
			long delta = previous.getOrDefault(id, 0L) - current.getOrDefault(id, 0L);
			if (delta != 0L) {
				adjust.merge(id, delta, Long::sum);
			}
		}
	}

	private static void addSacks(Map<String, Long> out) {
		addStored(out, "sack", apiSacksReady || sacksLive ? sacksAfterCrafts() : null, Map.of());
	}

	/** What a storage holds: {@code snapshot} less what was taken out since, or the pages seen when there is none. */
	private static void addStored(Map<String, Long> out, String kind, Map<String, Long> snapshot, Map<String, Long> adjust) {
		if (snapshot == null) {
			addPages(out, kind);
			return;
		}
		Set<String> ids = new HashSet<>(snapshot.keySet());
		ids.addAll(adjust.keySet());
		for (String id : ids) {
			long n = snapshot.getOrDefault(id, 0L) - adjust.getOrDefault(id, 0L);
			if (n > 0L) {
				out.merge(id, n, Long::sum);
			}
		}
	}

	private static void addPages(Map<String, Long> out, String kind) {
		String prefix = kind + ":";
		for (Map.Entry<String, Map<String, Long>> page : PAGES.entrySet()) {
			if (page.getKey().startsWith(prefix)) {
				for (Map.Entry<String, Long> entry : page.getValue().entrySet()) {
					out.merge(entry.getKey(), entry.getValue(), Long::sum);
				}
			}
		}
	}

	private static boolean hasPage(String kind) {
		String prefix = kind + ":";
		for (String key : PAGES.keySet()) {
			if (key.startsWith(prefix)) {
				return true;
			}
		}
		return false;
	}

	private static void addStack(ItemStack stack, Map<String, Long> out, boolean nestStorage) {
		if (stack.isEmpty() || readingSack && addGemstones(stack, out)) {
			return;
		}
		String id = idOf(stack);
		Long stored = storedAmount(stack);
		long amount = stored != null ? stored : stack.getCount();
		if (amount > 0L) {
			out.merge(id, amount, Long::sum);
		} else if (readingSack) {
			// An empty sack slot is a count too: it replaces an older one.
			out.putIfAbsent(id, 0L);
		}
		ItemIds.remember(stack);
		addNested(extra(stack), out, 1, nestStorage);
	}

	/**
	 * The Gemstones Sack has one icon per gemstone, with a line for each tier: {@code Fine: 36 (230,400)}.
	 * Its {@code Stored} line is all of them in rough ones, so it is not a count of any single item.
	 */
	private static boolean addGemstones(ItemStack stack, Map<String, Long> out) {
		Matcher gem = GEMSTONES.matcher(plain(stack.getHoverName()));
		if (!gem.find()) {
			return false;
		}
		String suffix = "_" + gem.group(1).toUpperCase(Locale.ROOT) + "_GEM";
		Map<String, Long> tiers = new HashMap<>();
		boolean empty = false;
		for (Component text : stack.getOrDefault(DataComponents.LORE, ItemLore.EMPTY).lines()) {
			String line = ChatFormatting.stripFormatting(text.getString());
			Matcher tier = GEM_TIER.matcher(line);
			if (tier.find()) {
				tiers.put(tier.group(1).toUpperCase(Locale.ROOT) + suffix, parseStored(tier.group(2)));
			}
			Matcher stored = STORED.matcher(line);
			empty |= stored.find() && parseStored(stored.group(1)) == 0L;
		}
		if (!tiers.isEmpty() || empty) {
			for (String tier : new String[]{"ROUGH", "FLAWED", "FINE"}) {
				tiers.putIfAbsent(tier + suffix, 0L);
			}
		}
		tiers.forEach((id, amount) -> out.merge(id, amount, Long::sum));
		return true;
	}

	private static void addNested(CompoundTag extra, Map<String, Long> out, int depth, boolean nestStorage) {
		if (extra.isEmpty() || depth > 6) {
			return;
		}
		for (String key : CONTENT_KEYS) {
			if (nestStorage || !storageKey(key)) {
				addTag(extra.get(key), out, depth, nestStorage);
			}
		}
		for (String key : extra.keySet()) {
			String lower = key.toLowerCase(Locale.ROOT);
			if ((nestStorage || !storageKey(key))
				&& (lower.contains("content") || lower.contains("container") || lower.contains("inventory") || lower.equals("items"))) {
				addTag(extra.get(key), out, depth, nestStorage);
			}
		}
	}

	private static void addTag(Tag tag, Map<String, Long> out, int depth, boolean nestStorage) {
		if (tag == null || depth > 8) {
			return;
		}
		if (tag instanceof CompoundTag compound) {
			if (looksLikeItem(compound)) {
				String id = itemId(compound);
				long count = itemCount(compound);
				if (id != null && count > 0L) {
					out.merge(id, count, Long::sum);
				}
				addNested(compound.getCompoundOrEmpty("tag").getCompoundOrEmpty("ExtraAttributes"), out, depth + 1, nestStorage);
				addNested(compound.getCompoundOrEmpty("ExtraAttributes"), out, depth + 1, nestStorage);
				addNested(customData(compound), out, depth + 1, nestStorage);
				return;
			}
			for (String key : compound.keySet()) {
				if (nestStorage || !storageKey(key)) {
					addTag(compound.get(key), out, depth + 1, nestStorage);
				}
			}
		} else if (tag instanceof ListTag list) {
			for (Tag child : list) {
				addTag(child, out, depth + 1, nestStorage);
			}
		}
	}

	private static boolean storageKey(String key) {
		String lower = key.toLowerCase(Locale.ROOT);
		return lower.contains("backpack") || lower.contains("ender_chest") || lower.contains("enderchest");
	}

	private static boolean looksLikeItem(CompoundTag tag) {
		return tag.contains("Count") || tag.contains("count") || tag.contains("components") || tag.contains("tag")
			|| !tag.getCompoundOrEmpty("ExtraAttributes").isEmpty();
	}

	private static String itemId(CompoundTag tag) {
		CompoundTag extra = tag.getCompoundOrEmpty("tag").getCompoundOrEmpty("ExtraAttributes");
		String id = readId(extra.isEmpty() ? tag.getCompoundOrEmpty("ExtraAttributes") : extra);
		if (id == null) {
			id = readId(customData(tag));
		}
		return id != null ? id : readId(tag);
	}

	private static String readId(CompoundTag tag) {
		String id = tag.getStringOr("id", "");
		return id.isBlank() || id.contains(":") ? null : SkyblockRecipes.normalize(id);
	}

	private static CompoundTag customData(CompoundTag tag) {
		CompoundTag fromItem = tag.getCompoundOrEmpty("components");
		CompoundTag fromTag = tag.getCompoundOrEmpty("tag").getCompoundOrEmpty("components");
		CompoundTag components = fromItem.isEmpty() ? fromTag : fromItem;
		CompoundTag direct = components.getCompoundOrEmpty("minecraft:custom_data");
		if (!direct.isEmpty()) {
			return direct;
		}
		for (String key : components.keySet()) {
			String lower = key.toLowerCase(Locale.ROOT);
			if (!lower.contains("custom_data") && !lower.equals("customdata")) {
				continue;
			}
			CompoundTag nested = components.getCompoundOrEmpty(key);
			if (!nested.isEmpty()) {
				return nested;
			}
			String snbt = components.getStringOr(key, "");
			if (snbt.startsWith("{")) {
				try {
					return TagParser.parseCompoundFully(snbt);
				} catch (Exception ignored) {
				}
			}
		}
		return new CompoundTag();
	}

	private static long itemCount(CompoundTag tag) {
		String key = tag.contains("Count") ? "Count" : "count";
		return tag.contains(key) ? Math.max(0, (int) Math.round(tag.getDoubleOr(key, 0))) : 1L;
	}

	private static Long storedAmount(ItemStack stack) {
		for (Component line : stack.getOrDefault(DataComponents.LORE, ItemLore.EMPTY).lines()) {
			Matcher matcher = STORED.matcher(ChatFormatting.stripFormatting(line.getString()));
			if (matcher.find()) {
				return parseStored(matcher.group(1));
			}
		}
		return null;
	}

	private static long parseStored(String raw) {
		String value = raw.replace(",", "").replace(" ", "").toLowerCase(Locale.ROOT);
		double scale = value.endsWith("k") ? 1_000d : value.endsWith("m") ? 1_000_000d : value.endsWith("b") ? 1_000_000_000d : 1d;
		if (scale != 1d) {
			value = value.substring(0, value.length() - 1);
		}
		try {
			return Math.max(0L, Math.round(Double.parseDouble(value) * scale));
		} catch (NumberFormatException ignored) {
			return 0L;
		}
	}

	public static String idOf(ItemStack stack) {
		if (stack == null || stack.isEmpty()) {
			return null;
		}
		String skyblock = ItemIds.skyblockId(stack);
		return skyblock != null ? SkyblockRecipes.normalize(skyblock)
			: BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath().toUpperCase(Locale.ROOT);
	}

	private static CompoundTag extra(ItemStack stack) {
		CustomData data = stack.get(DataComponents.CUSTOM_DATA);
		if (data == null || data.isEmpty()) {
			return new CompoundTag();
		}
		CompoundTag tag = data.copyTag();
		CompoundTag extra = tag.getCompoundOrEmpty("ExtraAttributes");
		if (!extra.isEmpty()) {
			return extra;
		}
		CompoundTag bukkit = tag.getCompoundOrEmpty("PublicBukkitValues");
		return bukkit.isEmpty() ? tag : bukkit;
	}

	private static String kind(String title) {
		String lower = title.toLowerCase(Locale.ROOT);
		return lower.contains("ender chest") || lower.contains("enderchest") ? "ender"
			: lower.contains("backpack") ? "backpack"
			: lower.contains("sack of sacks") || lower.equals("sacks") ? null
			: lower.contains("sack") ? "sack"
			: lower.equals("storage") || lower.startsWith("storage ") ? "storage"
			: null;
	}

	private static String plain(Component component) {
		return Text.collapse(Text.strip(ChatFormatting.stripFormatting(component.getString())).replace('\u00A0', ' ')).trim();
	}
}
