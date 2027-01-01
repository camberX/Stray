package dev.stray.client.item;

import dev.stray.client.util.Text;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemLore;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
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
	private static final Map<String, Map<String, Long>> NAME_PAGES = new HashMap<>();
	private static final Map<String, Long> OPENED_SACKS = new HashMap<>();
	private static final Map<String, Long> OPENED_SACK_NAMES = new HashMap<>();
	private static Map<String, Long> captureNames;
	private static volatile Map<String, Long> apiEnder = Map.of();
	private static volatile Map<String, Long> apiBackpack = Map.of();
	private static volatile Map<String, Long> apiSacks = Map.of();
	private static volatile boolean apiEnderReady;
	private static volatile boolean apiBackpackReady;
	private static volatile boolean apiSacksReady;
	private static volatile boolean sacksLive;
	private static final Map<String, Long> enderAdjust = new HashMap<>();
	private static final Map<String, Long> backpackAdjust = new HashMap<>();
	private static final Map<String, Long> sackAdjust = new HashMap<>();
	/** A sack message covers up to 30 seconds, so by then it has reported the craft. */
	private static final long PENDING_MS = 40_000L;
	/** Supercrafts the sack messages have not reported yet. Game thread only. */
	private static final List<Pending> PENDING = new ArrayList<>();
	/** Every item the sacks were seen to hold: crafting one of these puts it in a sack. */
	private static final Set<String> SACK_IDS = java.util.concurrent.ConcurrentHashMap.newKeySet();

	private record Pending(long at, Map<String, Long> used, String made, long count) {
	}

	private static String openKind;
	private static String openTitle = "";
	private static Map<String, Long> openCounts = Map.of();

	private ItemStorage() {
	}

	public static void tick(Minecraft client) {
		if (client == null || client.player == null) {
			resetOpen();
			return;
		}
		Screen screen = client.gui.screen();
		if (!(screen instanceof AbstractContainerScreen<?> container)) {
			resetOpen();
			return;
		}
		String title = plainTitle(screen.getTitle());
		String kind = kind(title);
		if (kind == null) {
			resetOpen();
			return;
		}
		AbstractContainerMenu menu = container.getMenu();
		if (menu == null) {
			resetOpen();
			return;
		}
		Map<String, Long> counts = new HashMap<>();
		captureNames = "sack".equals(kind) ? new HashMap<>() : null;
		boolean prior = ItemAppearance.suppress();
		try {
			int end = Math.max(0, menu.slots.size() - 36);
			for (int i = 0; i < end; i++) {
				addSlot(menu.slots.get(i), counts, 0, true);
			}
		} finally {
			ItemAppearance.resume(prior);
		}
		if (tracksMoves(kind) && kind.equals(openKind) && title.equals(openTitle)) {
			nudge(adjust(kind), openCounts, counts);
		}
		String page = kind + ":" + title.toLowerCase(Locale.ROOT);
		if ("sack".equals(kind)) {
			storeSackPage(page, counts, captureNames);
		} else if (!counts.isEmpty() || !PAGES.containsKey(page)) {
			PAGES.put(page, Map.copyOf(counts));
		}
		captureNames = null;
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
			sackAdjust.clear();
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
		sackAdjust.clear();
		PAGES.clear();
		NAME_PAGES.clear();
		OPENED_SACKS.clear();
		OPENED_SACK_NAMES.clear();
		PENDING.clear();
		SACK_IDS.clear();
		resetOpen();
		countTick = Integer.MIN_VALUE;
	}

	public static boolean sackScreenOpen() {
		return "sack".equals(openKind);
	}

	private static void commitSackSeen(Map<String, Long> seen) {
		if (seen == null || seen.isEmpty()) {
			return;
		}
		Map<String, Long> next = new HashMap<>(apiSacks);
		next.putAll(seen);
		apiSacks = Map.copyOf(next);
		SACK_IDS.addAll(seen.keySet());
		PENDING.clear();
		sacksLive = true;
		for (String id : seen.keySet()) {
			sackAdjust.remove(id);
		}
		countTick = Integer.MIN_VALUE;
	}

	private static void storeSackPage(String page, Map<String, Long> counts, Map<String, Long> names) {
		Map<String, Long> prior = PAGES.get(page);
		if (counts.isEmpty() && prior != null && !prior.isEmpty()) {
			return;
		}
		PAGES.put(page, Map.copyOf(counts));
		if (names != null) {
			Map<String, Long> priorNames = NAME_PAGES.get(page);
			if (!(names.isEmpty() && priorNames != null && !priorNames.isEmpty())) {
				NAME_PAGES.put(page, Map.copyOf(names));
			}
		}
		commitSackSeen(counts);
		rebuildOpenedSacks();
	}

	private static void rebuildOpenedSacks() {
		OPENED_SACKS.clear();
		OPENED_SACK_NAMES.clear();
		for (Map.Entry<String, Map<String, Long>> page : PAGES.entrySet()) {
			if (page.getKey().startsWith("sack:")) {
				merge(OPENED_SACKS, page.getValue());
			}
		}
		for (Map.Entry<String, Map<String, Long>> page : NAME_PAGES.entrySet()) {
			merge(OPENED_SACK_NAMES, page.getValue());
		}
	}

	public static long sackCount(String id) {
		String key = SkyblockRecipes.normalize(id);
		if (key.isBlank()) {
			return 0L;
		}
		return Math.max(0L, apiSacks.getOrDefault(key, 0L) - sackAdjust.getOrDefault(key, 0L));
	}

	/**
	 * Sack amounts from GUIs the player has opened, plus live sack chat after
	 * that. Does not fetch the profile API.
	 */
	public static long openedSackCount(String id) {
		String key = SkyblockRecipes.normalize(id);
		if (key.isBlank()) {
			return 0L;
		}
		long n = OPENED_SACKS.getOrDefault(key, 0L);
		if (sacksLive) {
			n = Math.max(n, sackCount(key));
		}
		return Math.max(0L, n);
	}

	public static long openedSackNamed(String name) {
		String folded = foldName(name);
		if (folded.isEmpty()) {
			return 0L;
		}
		long n = OPENED_SACK_NAMES.getOrDefault(folded, 0L);
		String id = SkyblockItems.idFromName(name);
		if (id != null && !id.isBlank()) {
			n = Math.max(n, openedSackCount(id));
		}
		return Math.max(0L, n);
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
		long output = Math.max(1L, recipe.output());
		long crafts = (count + output - 1L) / output;
		Map<String, Long> used = new HashMap<>();
		recipe.ingredients().forEach((item, amount) -> used.merge(SkyblockRecipes.normalize(item), amount * crafts, Long::sum));
		PENDING.add(new Pending(System.currentTimeMillis(), used, made, count));
		countTick = Integer.MIN_VALUE;
	}

	/** A sack message came in: it has the real numbers for the crafts before it. */
	public static void settleSupercrafts(Set<String> removed) {
		long now = System.currentTimeMillis();
		// One made just before the message may be too late for it, unless its materials are listed.
		PENDING.removeIf(craft -> now - craft.at() > 1000L || !java.util.Collections.disjoint(craft.used().keySet(), removed));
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
		if (id == null || id.isBlank() || delta == 0L) {
			return;
		}
		String key = SkyblockRecipes.normalize(id);
		if (key.isBlank()) {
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
		long opened = OPENED_SACKS.getOrDefault(key, 0L) + delta;
		if (opened > 0L) {
			OPENED_SACKS.put(key, opened);
		} else {
			OPENED_SACKS.remove(key);
		}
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
		if (tick == countTick && id == countPlayer && countCache != null) {
			return countCache;
		}
		Map<String, Long> out = new HashMap<>();
		Inventory inventory = player.getInventory();
		int size = inventory.getContainerSize();
		for (int i = 0; i < size; i++) {
			addStack(inventory.getItem(i), out, 0, false);
		}
		Minecraft client = Minecraft.getInstance();
		if (client.gui.screen() instanceof AbstractContainerScreen<?> container) {
			AbstractContainerMenu menu = container.getMenu();
			if (menu != null) {
				addStack(menu.getCarried(), out, 0, false);
			}
		}
		if (apiEnderReady) {
			mergeAdjusted(out, apiEnder, enderAdjust);
		} else {
			addPages(out, "ender");
		}
		if (apiBackpackReady) {
			mergeAdjusted(out, apiBackpack, backpackAdjust);
		} else {
			addPages(out, "backpack");
		}
		if (apiSacksReady || sacksLive) {
			mergeAdjusted(out, sacksAfterCrafts(), sackAdjust);
		} else {
			addPages(out, "sack");
		}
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
		if (apiSacksReady || sacksLive) {
			mergeAdjusted(out, sacksAfterCrafts(), sackAdjust);
		} else {
			addPages(out, "sack");
		}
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

	private static boolean tracksMoves(String kind) {
		return "ender".equals(kind) || "backpack".equals(kind);
	}

	private static Map<String, Long> adjust(String kind) {
		return switch (kind) {
			case "ender" -> enderAdjust;
			case "sack" -> sackAdjust;
			default -> backpackAdjust;
		};
	}

	/** Positive delta = items left the container (usually into inventory). */
	private static void nudge(Map<String, Long> adjust, Map<String, Long> previous, Map<String, Long> current) {
		Set<String> ids = new HashSet<>();
		ids.addAll(previous.keySet());
		ids.addAll(current.keySet());
		for (String id : ids) {
			long delta = previous.getOrDefault(id, 0L) - current.getOrDefault(id, 0L);
			if (delta != 0L) {
				adjust.merge(id, delta, Long::sum);
			}
		}
	}

	private static void mergeAdjusted(Map<String, Long> out, Map<String, Long> snapshot, Map<String, Long> adjust) {
		Set<String> ids = new HashSet<>();
		ids.addAll(snapshot.keySet());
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
			if (!page.getKey().startsWith(prefix)) {
				continue;
			}
			merge(out, page.getValue());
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

	private static void merge(Map<String, Long> out, Map<String, Long> extra) {
		if (extra == null || extra.isEmpty()) {
			return;
		}
		for (Map.Entry<String, Long> entry : extra.entrySet()) {
			out.merge(entry.getKey(), entry.getValue(), Long::sum);
		}
	}

	private static void addSlot(Slot slot, Map<String, Long> out, int depth, boolean nestStorage) {
		if (slot == null) {
			return;
		}
		addStack(slot.getItem(), out, depth, nestStorage);
	}

	private static void addStack(ItemStack stack, Map<String, Long> out, int depth, boolean nestStorage) {
		if (stack == null || stack.isEmpty() || depth > 4) {
			return;
		}
		if (captureNames != null && addGemstones(plainTitle(stack.getHoverName()), loreText(stack), out)) {
			return;
		}
		String id = idOf(stack);
		Long stored = storedAmount(stack);
		long amount = stored != null ? stored : (long) Math.max(1, stack.getCount());
		if (stored != null && stored <= 0L) {
			amount = 0L;
		}
		if (id != null && amount > 0L) {
			out.merge(id, amount, Long::sum);
			ItemIds.remember(stack);
		} else if (id != null) {
			if (captureNames != null) {
				// An empty sack slot is a count too: it replaces an older one.
				out.putIfAbsent(id, 0L);
			}
			ItemIds.remember(stack);
		}
		if (captureNames != null && amount > 0L) {
			String name = foldName(stack.getHoverName().getString());
			if (!name.isEmpty()) {
				captureNames.merge(name, amount, Long::sum);
			}
		}
		addNested(extra(stack), out, depth + 1, nestStorage);
	}

	/**
	 * The Gemstones Sack has one icon per gemstone, with a line for each tier: {@code Fine: 36 (230,400)}.
	 * Its {@code Stored} line is all of them in rough ones, so it is not a count of any single item.
	 */
	private static boolean addGemstones(String name, List<String> lore, Map<String, Long> out) {
		Matcher gem = GEMSTONES.matcher(name.trim());
		if (!gem.find()) {
			return false;
		}
		String suffix = "_" + gem.group(1).toUpperCase(Locale.ROOT) + "_GEM";
		Map<String, Long> tiers = new HashMap<>();
		boolean empty = false;
		for (String line : lore) {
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

	private static List<String> loreText(ItemStack stack) {
		ItemLore lore = stack.get(DataComponents.LORE);
		List<String> out = new ArrayList<>();
		if (lore != null) {
			for (Component line : lore.lines()) {
				String text = ChatFormatting.stripFormatting(line.getString());
				if (text != null) {
					out.add(text);
				}
			}
		}
		return out;
	}

	private static void addNested(CompoundTag extra, Map<String, Long> out, int depth, boolean nestStorage) {
		if (extra == null || extra.isEmpty() || depth > 6) {
			return;
		}
		for (String key : CONTENT_KEYS) {
			if (!nestStorage && storageKey(key)) {
				continue;
			}
			addTag(extra.get(key), out, depth, nestStorage);
		}
		for (String key : extra.keySet()) {
			if (!nestStorage && storageKey(key)) {
				continue;
			}
			String lower = key.toLowerCase(Locale.ROOT);
			if (lower.contains("content") || lower.contains("container") || lower.contains("inventory") || lower.equals("items")) {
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
				if (!nestStorage && storageKey(key)) {
					continue;
				}
				addTag(compound.get(key), out, depth + 1, nestStorage);
			}
			return;
		}
		if (tag instanceof ListTag list) {
			for (Tag child : list) {
				addTag(child, out, depth + 1, nestStorage);
			}
		}
	}

	private static boolean storageKey(String key) {
		if (key == null) {
			return false;
		}
		String lower = key.toLowerCase(Locale.ROOT);
		return lower.contains("backpack") || lower.contains("ender_chest") || lower.contains("enderchest");
	}

	private static boolean looksLikeItem(CompoundTag tag) {
		if (tag.contains("Count") || tag.contains("count")) {
			return true;
		}
		if (tag.contains("components") || tag.contains("tag")) {
			return true;
		}
		return !tag.getCompoundOrEmpty("tag").getCompoundOrEmpty("ExtraAttributes").isEmpty()
			|| !tag.getCompoundOrEmpty("ExtraAttributes").isEmpty();
	}

	private static String itemId(CompoundTag tag) {
		String id = ItemIdsRead.id(extraAttributes(tag));
		if (id != null) {
			return id;
		}
		id = ItemIdsRead.id(customData(tag));
		if (id != null) {
			return id;
		}
		id = ItemIdsRead.id(tag);
		if (id != null && !id.contains(":")) {
			return id;
		}
		return null;
	}

	private static CompoundTag extraAttributes(CompoundTag tag) {
		CompoundTag extra = tag.getCompoundOrEmpty("tag").getCompoundOrEmpty("ExtraAttributes");
		if (!extra.isEmpty()) {
			return extra;
		}
		return tag.getCompoundOrEmpty("ExtraAttributes");
	}

	private static CompoundTag customData(CompoundTag tag) {
		CompoundTag fromItem = tag.getCompoundOrEmpty("components");
		CompoundTag fromTag = tag.getCompoundOrEmpty("tag").getCompoundOrEmpty("components");
		CompoundTag components = fromItem.isEmpty() ? fromTag : fromItem;
		if (components.isEmpty()) {
			return new CompoundTag();
		}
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
			if (!snbt.isBlank() && snbt.startsWith("{")) {
				try {
					return net.minecraft.nbt.TagParser.parseCompoundFully(snbt);
				} catch (Exception ignored) {
				}
			}
		}
		return new CompoundTag();
	}

	private static long itemCount(CompoundTag tag) {
		if (tag.contains("Count")) {
			return Math.max(0, intOr(tag, "Count", 0));
		}
		if (tag.contains("count")) {
			return Math.max(0, intOr(tag, "count", 0));
		}
		return 1L;
	}

	private static int intOr(CompoundTag tag, String key, int fallback) {
		try {
			return (int) Math.round(tag.getDoubleOr(key, fallback));
		} catch (Exception exception) {
			return fallback;
		}
	}

	private static Long storedAmount(ItemStack stack) {
		ItemLore lore = stack.get(DataComponents.LORE);
		if (lore == null) {
			return null;
		}
		for (Component line : lore.lines()) {
			String text = ChatFormatting.stripFormatting(line.getString());
			if (text == null) {
				continue;
			}
			Matcher matcher = STORED.matcher(text);
			if (matcher.find()) {
				return parseStored(matcher.group(1));
			}
		}
		return null;
	}

	private static long parseStored(String raw) {
		if (raw == null) {
			return 0L;
		}
		String value = raw.replace(",", "").replace(" ", "").toLowerCase(Locale.ROOT);
		double scale = 1d;
		if (value.endsWith("k")) {
			scale = 1_000d;
			value = value.substring(0, value.length() - 1);
		} else if (value.endsWith("m")) {
			scale = 1_000_000d;
			value = value.substring(0, value.length() - 1);
		} else if (value.endsWith("b")) {
			scale = 1_000_000_000d;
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
		if (skyblock != null) {
			return SkyblockRecipes.normalize(skyblock);
		}
		Identifier key = BuiltInRegistries.ITEM.getKey(stack.getItem());
		if (key == null || "air".equals(key.getPath())) {
			return null;
		}
		return key.getPath().toUpperCase(Locale.ROOT);
	}

	private static CompoundTag extra(ItemStack stack) {
		if (stack == null || stack.isEmpty()) {
			return new CompoundTag();
		}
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
		if (!bukkit.isEmpty()) {
			return bukkit;
		}
		return tag;
	}

	private static String kind(String title) {
		String lower = title == null ? "" : title.toLowerCase(Locale.ROOT);
		if (lower.contains("ender chest") || lower.contains("enderchest")) {
			return "ender";
		}
		if (lower.contains("backpack")) {
			return "backpack";
		}
		if (lower.contains("sack of sacks") || lower.equals("sacks")) {
			return null;
		}
		if (lower.contains("sack")) {
			return "sack";
		}
		if (lower.equals("storage") || lower.startsWith("storage ")) {
			return "storage";
		}
		return null;
	}

	private static String plainTitle(Component title) {
		if (title == null) {
			return "";
		}
		String text = ChatFormatting.stripFormatting(title.getString());
		if (text == null) {
			text = title.getString();
		}
		return Text.collapse(Text.strip(text).replace('\u00A0', ' ')).trim();
	}

	private static String foldName(String value) {
		if (value == null) {
			return "";
		}
		String text = ChatFormatting.stripFormatting(value);
		if (text == null) {
			text = value;
		}
		return Text.collapse(Text.strip(text).replace('\u00A0', ' ')).trim().toLowerCase(Locale.ROOT);
	}

	private static final class ItemIdsRead {
		private static String id(CompoundTag tag) {
			if (tag == null || tag.isEmpty()) {
				return null;
			}
			String id = tag.getStringOr("id", "");
			if (!id.isBlank() && !id.contains(":")) {
				return SkyblockRecipes.normalize(id);
			}
			Tag value = tag.get("id");
			if (value != null) {
				String text = value.asString().orElse("").trim();
				if (!text.isEmpty() && !text.contains(":")) {
					return SkyblockRecipes.normalize(text);
				}
			}
			return null;
		}
	}
}
