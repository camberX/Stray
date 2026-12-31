package dev.stray.client.collection;

import dev.stray.Stray;
import dev.stray.client.config.StrayConfig;
import dev.stray.client.farming.PestCooldown;
import dev.stray.client.item.ItemStorage;
import dev.stray.client.item.SkyblockItems;
import dev.stray.client.location.SkyblockLocation;
import dev.stray.client.profile.ProfileViewer;
import dev.stray.client.util.Chat;
import dev.stray.client.util.Text;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * One collection, followed live. The profile gives the starting amount, then what lands in the
 * inventory and the sacks is added. The Collections menu, the tab list's Collection widget and
 * level-up messages have real totals and correct it whenever they are seen.
 */
public final class CollectionTracker {
	private static final long REFRESH_MS = 5 * 60_000L;
	private static final long RETRY_MS = 60_000L;
	private static final long IDLE_MS = 90_000L;
	private static final long MIN_RATE_MS = 30_000L;
	/** After joining a server the inventory fills up: none of that was gathered. */
	private static final long JOIN_MS = 3_000L;
	/** Items bought or moved in a menu can arrive shortly after it closes. */
	private static final long MENU_MS = 600L;
	/** Inventory gains wait this long, so a "Moved ... from your Sacks" message can take them back. */
	private static final long SETTLE_MS = 500L;
	private static final long MOVED_MS = 2_500L;
	private static final long INSERTED_MS = 60_000L;
	private static final long TAB_MS = 10_000L;
	private static final long SAVE_MS = 60_000L;

	private static final Pattern PROFILE = Pattern.compile("^\\s*Profile ID: ([0-9a-fA-F-]{32,36})");
	private static final Pattern LEVEL_UP = Pattern.compile("^COLLECTION LEVEL UP (.+?) (?:[IVXL]+➜)?([IVXL]+)$");
	private static final Pattern FROM_SACKS = Pattern.compile("^Moved ([\\d,]+) (.+) from your Sacks to your inventory");
	private static final Pattern SACK_WINDOW = Pattern.compile("Last ([\\d,]+)s");
	private static final Pattern TIER = Pattern.compile("\\s+[IVXL]+$");
	private static final Pattern TOTAL = Pattern.compile("^Total Collected: ([\\d,]+)$", Pattern.CASE_INSENSITIVE);
	private static final Pattern PROGRESS = Pattern.compile("(?:^|\\s)([\\d,]+)/[\\d,.]+[kKmMbB]?$");
	private static final Pattern TAB_ROW = Pattern.compile("^(.+?)(?: [IVXL]+)?: ([\\d,]+)(?![\\d.,kKmMbB%])");
	private static final Pattern MINION = Pattern.compile("Minion [IVX]+$");

	/** {@code total} is -1 while unknown, {@code goal} 0 without one, {@code perHour} NaN until it can be told. */
	public record View(String name, long total, long goal, double perHour, boolean paused, boolean loading) {
		public boolean known() {
			return total >= 0;
		}

		public boolean reached() {
			return goal > 0 && total >= goal;
		}

		public long left() {
			return Math.max(0L, goal - total);
		}

		/** Millis to the goal at this rate, or -1. */
		public long etaMs() {
			return !known() || goal <= 0 || reached() || Double.isNaN(perHour) || perHour <= 0d ? -1L : (long) (left() / perHour * 3_600_000d);
		}
	}

	private record Gain(long at, long amount) {
	}

	private static Collections.Entry entry;
	private static Map<String, Long> worth = Map.of();
	/** Amounts seen this session, so switching between collections doesn't fall back to an older profile. */
	private static final Map<String, Long> TOTALS = new HashMap<>();

	private static Map<String, Long> held;
	private static Object level;
	private static long quietUntil;
	private static final ArrayDeque<Gain> SETTLING = new ArrayDeque<>();
	private static long moved;
	private static long movedAt;
	/** Put into the sacks from the inventory: the sack message lists it, but it was counted before. */
	private static long inserted;
	private static long insertedAt;
	private static long exactAt;
	private static long tabAt;
	private static boolean tabLogged;
	private static boolean sackSeen;
	private static Screen readScreen;

	private static String profile = "";
	private static boolean fetching;
	private static long nextFetch;
	private static int generation;
	private static long nextSave;

	private static long gained;
	private static long banked;
	private static long runStart;
	private static long lastGain;
	private static boolean running;

	private CollectionTracker() {
	}

	// ------------------------------------------------------------------ the command

	static void track(Collections.Entry chosen, long goal) {
		StrayConfig config = StrayConfig.get();
		config.collectionTracked = chosen.id();
		config.collectionGoal = goal;
		config.collectionHud = true;
		config.save();
		if (entry != chosen) {
			select(chosen);
		}
	}

	static void stop() {
		StrayConfig config = StrayConfig.get();
		config.collectionTracked = "";
		config.collectionGoal = 0L;
		config.save();
		select(null);
	}

	/** False until a sack message came in: with those turned off, sack pickups can't be seen live. */
	static boolean sackMessagesSeen() {
		return sackSeen;
	}

	private static void select(Collections.Entry chosen) {
		remember();
		entry = chosen;
		worth = chosen == null ? Map.of() : Collections.worth(chosen);
		held = null;
		SETTLING.clear();
		moved = 0L;
		inserted = 0L;
		tabAt = 0L;
		exactAt = 0L;
		readScreen = null;
		gained = 0L;
		banked = 0L;
		running = false;
		fetching = false;
		nextFetch = 0L;
		generation++;
	}

	private static boolean on() {
		StrayConfig config = StrayConfig.get();
		if (!config.collectionHud || config.collectionTracked.isEmpty()) {
			return false;
		}
		if (entry == null || !entry.id().equals(config.collectionTracked)) {
			Collections.Entry saved = Collections.byId(config.collectionTracked);
			if (saved == null) {
				return false;
			}
			select(saved);
		}
		return true;
	}

	// ------------------------------------------------------------------ totals

	private static long total() {
		return entry == null ? -1L : TOTALS.getOrDefault(entry.id(), -1L);
	}

	/** Keeps the amount for the next start of the game. */
	private static void remember() {
		long total = total();
		if (total >= 0 && !profile.isEmpty()) {
			StrayConfig config = StrayConfig.get();
			Long before = config.collectionTotals.put(profile + ":" + entry.id(), total);
			if (before == null || before != total) {
				config.save();
			}
		}
	}

	private static void recall() {
		if (entry != null && total() < 0 && !profile.isEmpty()) {
			Long saved = StrayConfig.get().collectionTotals.get(profile + ":" + entry.id());
			if (saved != null) {
				TOTALS.put(entry.id(), saved);
			}
		}
	}

	private static void set(long total) {
		long before = total();
		TOTALS.put(entry.id(), total);
		long goal = StrayConfig.get().collectionGoal;
		if (goal > 0 && before >= 0 && before < goal && total >= goal) {
			Chat.tell(Chat.line("Collection", "§f" + entry.name() + " §7reached your goal of §f" + String.format(Locale.ROOT, "%,d", goal)));
		}
	}

	/** The real total, from the game itself. */
	private static void exact(long total) {
		SETTLING.clear();
		exactAt = System.currentTimeMillis();
		nextSave = Math.min(nextSave, exactAt + 1000L);
		if (total != total()) {
			set(total);
		}
	}

	private static void rate(long amount, long now) {
		if (running) {
			gained += amount;
		} else {
			// How long this first gain took isn't known, so counting starts after it.
			running = true;
			runStart = now;
		}
		lastGain = now;
	}

	private static void add(long amount, long now) {
		if (amount <= 0 || now - tabAt < TAB_MS) {
			return; // the tab list has the real total
		}
		rate(amount, now);
		if (total() >= 0) {
			set(total() + amount);
		}
	}

	/**
	 * What a change in items means for the collection: compacting swaps items for a bigger form of
	 * themselves, so what it used up is taken off what it made.
	 */
	private static long gain(Map<String, Long> changes) {
		long plain = 0L;
		long compacted = 0L;
		long used = 0L;
		for (Map.Entry<String, Long> change : changes.entrySet()) {
			long each = worth.getOrDefault(change.getKey(), 0L);
			long amount = change.getValue() * each;
			if (amount < 0) {
				used -= amount;
			} else if (each > 1) {
				compacted += amount;
			} else {
				plain += amount;
			}
		}
		return plain + Math.max(0L, compacted - used);
	}

	// ------------------------------------------------------------------ every tick

	public static void tick(Minecraft client) {
		if (client.player == null || !SkyblockLocation.inSkyblock || !on()) {
			held = null;
			return;
		}
		long now = System.currentTimeMillis();
		if (running && now - lastGain > IDLE_MS) {
			banked += lastGain - runStart;
			running = false;
		}
		recall();
		if (now >= nextSave) {
			nextSave = now + SAVE_MS;
			remember();
		}
		readInventory(client, now);
		while (!SETTLING.isEmpty() && now - SETTLING.peek().at() >= SETTLE_MS) {
			long amount = SETTLING.poll().amount();
			long back = now - movedAt < MOVED_MS ? Math.min(moved, amount) : 0L;
			moved -= back;
			add(amount - back, now);
		}
		if (client.player.tickCount % 5 == 0) {
			readMenu(client.gui.screen());
		}
		if (client.player.tickCount % 20 == 0) {
			readTab(PestCooldown.tabLines(client), now);
		}
		if (!fetching && now >= nextFetch) {
			fetch(client);
		}
	}

	private static void readInventory(Minecraft client, long now) {
		if (client.level != level) {
			nextSave = 0L;
			level = client.level;
			held = null;
			SETTLING.clear();
			quietUntil = now + JOIN_MS;
		}
		if (client.player.tickCount % 2 != 0) {
			return;
		}
		Screen screen = client.gui.screen();
		String title = screen instanceof AbstractContainerScreen<?> ? plain(screen.getTitle().getString()) : "";
		// In your own inventory items only move around, and out of a minion they count.
		boolean menu = screen instanceof AbstractContainerScreen<?> && !(screen instanceof InventoryScreen) && !MINION.matcher(title).find();
		Map<String, Long> before = held;
		held = count(client.player);
		if (before == null) {
			return;
		}
		Map<String, Long> changes = new HashMap<>(held);
		before.forEach((id, amount) -> changes.merge(id, -amount, Long::sum));
		if (menu) {
			quietUntil = Math.max(quietUntil, now + MENU_MS);
			if (title.contains("Sack")) {
				long into = 0L;
				for (Map.Entry<String, Long> change : changes.entrySet()) {
					into -= change.getValue() * worth.getOrDefault(change.getKey(), 0L);
				}
				if (into > 0) {
					inserted = (now - insertedAt < INSERTED_MS ? inserted : 0L) + into;
					insertedAt = now;
				}
			}
			return;
		}
		long gain = now < quietUntil ? 0L : gain(changes);
		if (gain > 0) {
			SETTLING.add(new Gain(now, gain));
		}
	}

	/** Items of this collection in the inventory, on the cursor and in the crafting grid. */
	private static Map<String, Long> count(LocalPlayer player) {
		Map<String, Long> out = new HashMap<>();
		Inventory inventory = player.getInventory();
		for (int i = 0; i < inventory.getContainerSize(); i++) {
			count(inventory.getItem(i), out);
		}
		count(player.containerMenu.getCarried(), out);
		for (int i = 1; i <= 4; i++) {
			count(player.inventoryMenu.getSlot(i).getItem(), out);
		}
		return out;
	}

	private static void count(ItemStack stack, Map<String, Long> out) {
		if (stack.isEmpty()) {
			return;
		}
		String id = Collections.key(ItemStorage.idOf(stack));
		if (worth.containsKey(id)) {
			out.merge(id, (long) stack.getCount(), Long::sum);
		}
	}

	// ------------------------------------------------------------------ chat

	public static void onChat(String text) {
		Matcher id = PROFILE.matcher(text);
		if (id.find()) {
			String now = id.group(1).replace("-", "").toLowerCase(Locale.ROOT);
			if (!profile.isEmpty() && !profile.equals(now)) {
				select(entry);
				TOTALS.clear();
			}
			profile = now;
			return;
		}
		if (entry == null || !on()) {
			return;
		}
		long now = System.currentTimeMillis();
		Matcher up = LEVEL_UP.matcher(text);
		if (up.find()) {
			int tier = roman(up.group(2));
			if (up.group(1).equalsIgnoreCase(entry.name()) && tier >= 1 && tier <= entry.tiers().length && total() >= 0) {
				// Reaching a tier means at least its amount.
				set(Math.max(total(), entry.tiers()[tier - 1]));
			}
			return;
		}
		Matcher from = FROM_SACKS.matcher(text);
		if (from.find()) {
			moved = (now - movedAt < MOVED_MS ? moved : 0L) + Text.count(from.group(1)) * worthOf(from.group(2));
			movedAt = now;
		} else if (text.contains("from your stash") || text.contains("from your material stash")) {
			SETTLING.clear();
			quietUntil = Math.max(quietUntil, now + MOVED_MS);
		}
	}

	private static long worthOf(String name) {
		String clean = name.trim();
		if (entry.name().equalsIgnoreCase(clean)) {
			return 1L;
		}
		String id = SkyblockItems.idFromName(clean);
		return id == null ? 0L : worth.getOrDefault(Collections.key(id), 0L);
	}

	/** A sack message: item names with how much of each came in or went out since the message before. */
	public static void onSacks(Map<String, Long> rows, String text) {
		sackSeen = true;
		if (entry == null || !on()) {
			return;
		}
		Map<String, Long> changes = new HashMap<>();
		for (Map.Entry<String, Long> row : rows.entrySet()) {
			String name = row.getKey();
			int start = 0;
			while (start < name.length() && !Character.isLetterOrDigit(name.charAt(start))) {
				start++; // gemstones start with their stat symbol
			}
			name = name.substring(start);
			String id = entry.name().equalsIgnoreCase(name) ? entry.id() : Collections.key(SkyblockItems.idFromName(name));
			if (worth.containsKey(id)) {
				changes.merge(id, row.getValue(), Long::sum);
			}
		}
		long now = System.currentTimeMillis();
		long gain = gain(changes);
		if (gain > 0 && now - insertedAt < INSERTED_MS) {
			long back = Math.min(inserted, gain);
			inserted -= back;
			gain -= back;
		}
		Matcher window = SACK_WINDOW.matcher(text);
		long covers = window.find() ? Text.count(window.group(1)) * 1000L : 0L;
		if (covers > 0 && now - covers < exactAt) {
			// Part of this was in the total the game showed meanwhile.
			gain = Math.round(gain * (double) (now - exactAt) / covers);
		}
		add(gain, now);
	}

	// ------------------------------------------------------------------ real totals

	private static void readMenu(Screen screen) {
		if (!(screen instanceof AbstractContainerScreen<?> container)) {
			readScreen = null;
			return;
		}
		if (screen == readScreen) {
			return;
		}
		String title = plain(screen.getTitle().getString());
		if (!title.endsWith("Collection") && !title.endsWith("Collections")) {
			return;
		}
		for (Slot slot : container.getMenu().slots) {
			ItemStack stack = slot.getItem();
			ItemLore lore = stack.get(DataComponents.LORE);
			if (slot.container instanceof Inventory || lore == null) {
				continue;
			}
			String name = TIER.matcher(plain(stack.getHoverName().getString())).replaceFirst("");
			if (!name.equalsIgnoreCase(entry.name()) && !name.equalsIgnoreCase(entry.name() + " Collection")) {
				continue;
			}
			long total = menuTotal(lore.lines());
			if (total >= 0) {
				readScreen = screen;
				exact(total);
				return;
			}
		}
	}

	/** "Total Collected: 1,917,287", or the "43,649/50k" under the progress bar. */
	private static long menuTotal(List<Component> lore) {
		long progress = -1L;
		for (Component line : lore) {
			String text = plain(line.getString());
			Matcher total = TOTAL.matcher(text);
			if (total.find()) {
				return Text.count(total.group(1));
			}
			Matcher bar = PROGRESS.matcher(text);
			if (progress < 0 && bar.find()) {
				progress = Text.count(bar.group(1));
			}
		}
		return progress;
	}

	/** The tab list's Collection widget, for those who have it on. Only full numbers are used. */
	private static void readTab(List<String> lines, long now) {
		int start = lines.indexOf("Collection:");
		if (start < 0) {
			return;
		}
		for (int i = start + 1; i < lines.size(); i++) {
			Matcher row = TAB_ROW.matcher(lines.get(i));
			if (!row.find()) {
				if (!tabLogged && i == start + 1) {
					tabLogged = true;
					Stray.LOGGER.info("Collection widget not understood: {}", lines.get(i));
				}
				return;
			}
			if (!row.group(1).equalsIgnoreCase(entry.name())) {
				continue;
			}
			long total = Text.count(row.group(2));
			long before = total();
			if (before >= 0 && total > before && now - tabAt < TAB_MS) {
				rate(total - before, now);
			}
			tabAt = now;
			exact(total);
			return;
		}
	}

	private static void fetch(Minecraft client) {
		fetching = true;
		int started = generation;
		String id = entry.id();
		UUID uuid = client.getUser().getProfileId();
		String profileId = profile;
		CompletableFuture.supplyAsync(() -> ProfileViewer.collections(uuid, profileId), net.minecraft.util.Util.nonCriticalIoPool())
			.handle((result, error) -> result).thenAccept(result -> client.execute(() -> {
				if (started != generation) {
					return;
				}
				fetching = false;
				nextFetch = System.currentTimeMillis() + (result == null ? RETRY_MS : REFRESH_MS);
				if (result != null) {
					// The profile is always a bit behind, so it can only be news when it is higher.
					long loaded = result.getOrDefault(id, 0L);
					if (loaded > total()) {
						set(loaded);
					}
				}
			}));
	}

	// ------------------------------------------------------------------ the HUD

	public static boolean active() {
		return SkyblockLocation.inSkyblock && on();
	}

	public static View view() {
		long now = System.currentTimeMillis();
		long active = banked + (running ? now - runStart : 0L);
		double perHour = active < MIN_RATE_MS || gained <= 0 ? Double.NaN : gained * 3_600_000d / active;
		return new View(entry.name(), total(), StrayConfig.get().collectionGoal, perHour, !running, fetching && nextFetch == 0L);
	}

	public static View sample() {
		return new View("Wheat", 734_512L, 1_000_000L, 184_000d, false, false);
	}

	private static int roman(String text) {
		int out = 0;
		int last = 0;
		for (int i = text.length() - 1; i >= 0; i--) {
			int value = switch (text.charAt(i)) {
				case 'I' -> 1;
				case 'V' -> 5;
				case 'X' -> 10;
				default -> 50;
			};
			out += value < last ? -value : value;
			last = Math.max(last, value);
		}
		return out;
	}

	private static String plain(String text) {
		return Text.collapse(Text.strip(text)).trim();
	}
}
