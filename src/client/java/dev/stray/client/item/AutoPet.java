package dev.stray.client.item;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import dev.stray.Stray;
import dev.stray.client.combat.OdinClicks;
import dev.stray.client.config.StrayConfig;
import dev.stray.client.dungeon.autoleap.AutoRag;
import dev.stray.client.location.SkyblockLocation;
import dev.stray.client.ui.AutoPetScreen;
import dev.stray.client.util.Chat;
import dev.stray.client.util.Json;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Supplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Auto pet: a chat message you pick (the trigger) swaps to the pet you chose for it, through
 * /pets with the same menu job as Auto Rag. The pets to choose from are read whenever you have
 * your pets menu open, one page at a time.
 *
 * <p>Triggers and pets are kept in {@code config/stray/autopet.json}. Not in Stray Legit.
 */
public final class AutoPet {
	private static final Gson GSON = new GsonBuilder().disableHtmlEscaping().create();
	/** "Pets", "(1/3) Pets", "Pets (1/3)": your own pets menu, not someone else's or a search. */
	private static final Pattern TITLE = Pattern.compile("(?:\\((\\d+)/(\\d+)\\) )?Pets(?: \\((\\d+)/(\\d+)\\))?");
	private static final Pattern LEVEL = Pattern.compile("\\[Lvl \\d+] ");

	public static final class Pet {
		/** "[Lvl 100] Golden Dragon". */
		public String name = "";
		public String tier = "";
		public int page = 1;
		public int slot;
		/** The head to draw, without the rest of the item's data. */
		public JsonElement icon;
	}

	public static final class Setup {
		public List<ChatTrigger> triggers = new ArrayList<>();
		public Map<String, Pet> pets = new LinkedHashMap<>();
		/** How many pages the pets menu has. */
		public int pages = 1;
	}

	private static Setup setup;
	private static final Map<String, ItemStack> ICONS = new HashMap<>();

	private static String pending;
	private static long pendingAt;
	private static ClientLevel lastLevel;

	private static final MenuWatch MENU = new MenuWatch("Auto Pet: the pets", () -> new AutoPetScreen(null));

	private AutoPet() {
	}

	// ---------------------------------------------------------------- setup

	public static Setup setup() {
		if (setup == null) {
			load();
		}
		return setup;
	}

	private static void load() {
		setup = new Setup();
		Setup read = ChatTrigger.read("pet", ChatTrigger.file("pet"), GSON, Setup.class);
		if (read == null) {
			return;
		}
		setup.triggers = ChatTrigger.valid(read.triggers);
		if (read.pets != null) {
			read.pets.forEach((key, pet) -> {
				if (key != null && pet != null && pet.name != null) {
					setup.pets.put(key, pet);
				}
			});
		}
		setup.pages = Math.max(1, read.pages);
	}

	public static void save() {
		ChatTrigger.save("pet", GSON, setup);
	}

	/** The pets menu pages read so far. */
	public static int pagesSeen() {
		TreeSet<Integer> seen = new TreeSet<>();
		for (Pet pet : setup().pets.values()) {
			seen.add(pet.page);
		}
		return Math.min(seen.size(), setup().pages);
	}

	/** The pet's name without its level, for chat. */
	public static String label(String key) {
		Pet pet = setup().pets.get(key);
		return pet == null ? "that pet" : LEVEL.matcher(pet.name).replaceFirst("");
	}

	public static int color(Pet pet) {
		return switch (pet.tier == null ? "" : pet.tier) {
			case "UNCOMMON" -> 0xFF55FF55;
			case "RARE" -> 0xFF5555FF;
			case "EPIC" -> 0xFFAA00AA;
			case "LEGENDARY" -> 0xFFFFAA00;
			case "MYTHIC" -> 0xFFFF55FF;
			default -> 0xFFFFFFFF;
		};
	}

	/** The item to draw for a saved pet; empty when it isn't known (any more). */
	public static ItemStack icon(String key) {
		Pet pet = setup().pets.get(key);
		return icon(ICONS, key, pet == null ? null : pet.icon);
	}

	/** The icon under {@code key}, decoded from the setup file the first time. */
	static <K> ItemStack icon(Map<K, ItemStack> icons, K key, JsonElement saved) {
		ItemStack icon = icons.get(key);
		if (icon == null) {
			if (saved == null || Minecraft.getInstance().level == null) {
				return ItemStack.EMPTY;
			}
			icon = decode(saved);
			icons.put(key, icon);
		}
		return icon;
	}

	// ---------------------------------------------------------------- reading the menu

	/** How a pet is recognised: its UUID, else its type and rarity. Empty when it's not a pet. */
	public static String keyOf(ItemStack stack) {
		JsonObject info = petInfo(stack);
		if (info == null) {
			return "";
		}
		for (String field : new String[] {"uuid", "uniqueId"}) {
			String id = Json.string(info, field);
			if (!id.isBlank()) {
				return id;
			}
		}
		String uuid = ItemIds.uuidOf(stack);
		return uuid != null ? uuid : Json.string(info, "type") + ":" + Json.string(info, "tier");
	}

	private static JsonObject petInfo(ItemStack stack) {
		if (stack == null || stack.isEmpty()) {
			return null;
		}
		String text = OdinClicks.customData(stack).getStringOr("petInfo", "");
		if (text.isBlank()) {
			return null;
		}
		try {
			return JsonParser.parseString(text).getAsJsonObject();
		} catch (RuntimeException ignored) {
			return null;
		}
	}

	private static String name(ItemStack stack) {
		boolean prior = ItemAppearance.suppress();
		try {
			return OdinClicks.noControlCodes(stack.getHoverName().getString()).trim();
		} finally {
			ItemAppearance.resume(prior);
		}
	}

	/** From the setup screen's button: opens the pets menu and comes back when you close it. */
	public static void openPetsMenu() {
		MENU.open("pets", () -> { });
	}

	/** Follows a menu that is read while it's open, and goes back to the setup screen that opened it. */
	static final class MenuWatch {
		/** The page must look the same this many ticks before it's read (it can fill in late). */
		private static final int SETTLED = 3;
		/** After the menu closes, wait this long for the next page before going back. */
		private static final int RETURN_TICKS = 10;

		private final String menuName;
		private final Supplier<Screen> setupScreen;
		private int lastPrint;
		private int settled;
		private int readPrint;
		/** Opened from the setup screen: go back to it once the menu closes. */
		boolean returning;
		private boolean sawMenu;
		private int closedTicks;

		/** {@code menuName}: for the message when it doesn't open, "Auto Pet: the pets". */
		MenuWatch(String menuName, Supplier<Screen> setupScreen) {
			this.menuName = menuName;
			this.setupScreen = setupScreen;
		}

		void open(String command, Runnable beforeCommand) {
			Minecraft client = Minecraft.getInstance();
			if (client.player == null) {
				return;
			}
			client.gui.setScreen(null);
			returning = true;
			sawMenu = false;
			closedTicks = 0;
			beforeCommand.run();
			client.player.connection.sendCommand(command);
		}

		/** Each tick the menu is open: true when its page has filled in and wasn't read yet. */
		boolean settled(AbstractContainerMenu menu) {
			sawMenu = true;
			closedTicks = 0;
			int print = print(menu);
			settled = print == lastPrint ? settled + 1 : 0;
			lastPrint = print;
			if (settled < SETTLED || print == readPrint) {
				return false;
			}
			readPrint = print;
			return true;
		}

		/** Each tick the menu isn't open. */
		void closed(Minecraft client) {
			settled = 0;
			readPrint = 0;
			if (!returning) {
				return;
			}
			if (client.gui.screen() != null) {
				// Something else was opened instead.
				returning = false;
				return;
			}
			// Not opened yet: the server can take a while. Closed: maybe the next page is coming.
			if (++closedTicks >= (sawMenu ? RETURN_TICKS : 100)) {
				returning = false;
				if (sawMenu) {
					client.gui.setScreen(setupScreen.get());
				} else {
					message("§c" + menuName + " menu didn't open.");
				}
			}
		}
	}

	/** END_CLIENT_TICK: reads the pets menu while it's open. Only looks, never clicks. */
	public static void tick(Minecraft client) {
		LocalPlayer player = client.player;
		if (player == null) {
			MENU.returning = false;
			return;
		}
		Matcher title = client.gui.screen() == null || player.containerMenu == player.inventoryMenu || !SkyblockLocation.inSkyblock ? null
			: TITLE.matcher(OdinClicks.noControlCodes(client.gui.screen().getTitle().getString()).trim());
		if (title == null || !title.matches()) {
			MENU.closed(client);
		} else if (MENU.settled(player.containerMenu)) {
			read(player.containerMenu, number(title, 1, 3), number(title, 2, 4));
		}
	}

	private static int number(Matcher title, int group, int other) {
		return Math.max(1, AutoLoadout.number(title.group(group) != null ? title.group(group) : title.group(other)));
	}

	private static int print(AbstractContainerMenu menu) {
		int hash = 1;
		for (int i = 0; i < menu.slots.size() - 36; i++) {
			ItemStack stack = menu.slots.get(i).getItem();
			hash = hash * 31 + (stack.isEmpty() ? 0 : ItemStack.hashItemAndComponents(stack));
		}
		return hash;
	}

	private static void read(AbstractContainerMenu menu, int page, int pages) {
		Map<String, Pet> found = new LinkedHashMap<>();
		for (int i = 0; i < menu.slots.size() - 36; i++) {
			ItemStack stack = menu.slots.get(i).getItem();
			JsonObject info = petInfo(stack);
			String name = info == null ? "" : name(stack);
			if (info == null || !LEVEL.matcher(name).find()) {
				continue;
			}
			Pet pet = new Pet();
			pet.name = name;
			pet.tier = Json.string(info, "tier");
			pet.page = page;
			pet.slot = i;
			ItemStack icon = iconOf(stack);
			pet.icon = encode(icon);
			String key = keyOf(stack);
			found.put(key, pet);
			ICONS.put(key, icon);
		}
		if (found.isEmpty()) {
			return;
		}
		Setup setup = setup();
		boolean first = setup.pets.values().stream().noneMatch(pet -> pet.page == page);
		// Gone from this page: sold, or moved to a page you haven't looked at yet. A pet a
		// trigger uses stays either way.
		setup.pets.entrySet().removeIf(entry -> !found.containsKey(entry.getKey())
			&& (entry.getValue().page == page || entry.getValue().page > pages) && !used(entry.getKey()));
		setup.pets.putAll(found);
		setup.pages = pages;
		List<Map.Entry<String, Pet>> order = new ArrayList<>(setup.pets.entrySet());
		order.sort(Comparator.<Map.Entry<String, Pet>>comparingInt(entry -> entry.getValue().page).thenComparingInt(entry -> entry.getValue().slot));
		setup.pets.clear();
		order.forEach(entry -> setup.pets.put(entry.getKey(), entry.getValue()));
		save();
		if (first && (MENU.returning || StrayConfig.get().autoPet)) {
			message("Auto Pet: saved " + found.size() + (found.size() == 1 ? " pet" : " pets")
				+ (pages > 1 ? " from page " + page + " of " + pages + (pagesSeen() < pages ? ". Open the other pages to save those too." : ".") : "."));
		}
	}

	private static boolean used(String key) {
		return setup().triggers.stream().anyMatch(trigger -> key.equals(trigger.pick));
	}

	/** An icon as saved in the setup file; needs a world. */
	static JsonElement encode(ItemStack icon) {
		return ItemStack.CODEC.encodeStart(Minecraft.getInstance().level.registryAccess().createSerializationContext(JsonOps.INSTANCE), icon).result().orElse(null);
	}

	static ItemStack decode(JsonElement icon) {
		try {
			return ItemStack.CODEC.parse(Minecraft.getInstance().level.registryAccess().createSerializationContext(JsonOps.INSTANCE), icon).result().orElse(ItemStack.EMPTY);
		} catch (RuntimeException exception) {
			Stray.LOGGER.warn("Could not read a saved icon", exception);
			return ItemStack.EMPTY;
		}
	}

	/** The item to draw, without the rest of its data. */
	static ItemStack iconOf(ItemStack stack) {
		ItemStack icon = new ItemStack(stack.getItem());
		copy(stack, icon, DataComponents.PROFILE);
		copy(stack, icon, DataComponents.ITEM_MODEL);
		copy(stack, icon, DataComponents.CUSTOM_MODEL_DATA);
		copy(stack, icon, DataComponents.DYED_COLOR);
		return icon;
	}

	private static <T> void copy(ItemStack from, ItemStack to, DataComponentType<T> type) {
		T value = from.get(type);
		if (value != null) {
			to.set(type, value);
		}
	}

	// ---------------------------------------------------------------- swapping

	/** A chat line, colours removed. */
	public static void onChat(String plain) {
		if (!StrayConfig.get().autoPet || !SkyblockLocation.inSkyblock) {
			return;
		}
		String key = ChatTrigger.match(setup().triggers, plain);
		if (key != null) {
			swapTo(key);
		}
	}

	/** Swaps to this pet after the set delay; a newer swap replaces one that hasn't started. */
	public static void swapTo(String key) {
		pending = key;
		pendingAt = System.currentTimeMillis() + delay();
	}

	/** Tick start: hands a due swap to the menu job. */
	public static void step(Minecraft client) {
		if (client.level != lastLevel) {
			lastLevel = client.level;
			pending = null;
		}
		if (pending == null || client.player == null || System.currentTimeMillis() < pendingAt || AutoHotbar.midSwap() || AutoLoadout.waiting()) {
			return;
		}
		String key = pending;
		pending = null;
		AutoRag.queuePet(key);
	}

	public static long delay() {
		return delay(StrayConfig.get().autoPetDelay, StrayConfig.get().autoPetJitter);
	}

	/** The base delay plus a random part. */
	static long delay(int base, int jitter) {
		double random = Math.min(1.0, Math.abs(ThreadLocalRandom.current().nextGaussian()) / 2.0);
		return Math.max(0, base) + Math.round(random * Math.max(0, jitter));
	}

	private static void message(String text) {
		LocalPlayer player = Minecraft.getInstance().player;
		if (player != null) {
			player.sendSystemMessage(Chat.line(text));
		}
	}
}
