package dev.stray.client.menu;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.stray.Stray;
import dev.stray.client.config.StrayConfig;
import dev.stray.client.dungeon.DungeonParty;
import dev.stray.client.dungeon.PartyFinderStats;
import dev.stray.client.farming.PestCooldown;
import dev.stray.client.hud.PlayerStats;
import dev.stray.client.location.SkyblockLocation;
import dev.stray.client.profile.ProfileViewer;
import dev.stray.client.slayer.SlayerMayor;
import dev.stray.client.util.Json;
import dev.stray.client.util.Text;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.util.Util;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemLore;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * How fast you will be in the Catacombs. What gives you speed now comes from Hypixel's own stats menus; what each
 * dungeon item gains comes from its tooltip, where Hypixel prints the boosted value in dark gray. Only reads: it
 * never clicks or sends anything.
 */
public final class DungeonStats {
	public static final String[] FLOORS = {"F1 and F2", "F3 to F7", "M1 and M2", "M3 to M7"};

	private static final Pattern ITEM_LINE = Pattern.compile("^Speed: \\+?(-?[\\d,.]+)");
	/** A line of a power or of your tuning. */
	private static final Pattern POWER_LINE = Pattern.compile("^\\+?(-?[\\d,.]+)[^\\p{L}\\d]*Speed$");
	private static final Pattern FLAT = Pattern.compile("^Flat: \\D*([\\d,.]+)");
	private static final Pattern CAP = Pattern.compile("^Stat Cap: \\D*([\\d,.]+)");
	private static final Pattern VALUE = Pattern.compile("^Value: \\D*([\\d,.]+)");
	/** The speed potions, by effect or as a whole. */
	private static final Pattern POTION = Pattern.compile("Potion|Effect|^\\W*(?:Speed|Agility|Adrenaline|Rabbit|Spirit) [IVX]+$");
	private static final Pattern ACCESSORY_POWER = Pattern.compile("You have: ([\\d,]+) (?:Accessory|Magical) Power");
	private static final Pattern BAG = Pattern.compile("(?:\\((\\d+)/(\\d+)\\) )?Accessory Bag(?: \\((\\d+)/(\\d+)\\))?");
	private static final Pattern GROUP = Pattern.compile("[(\\[]([+-][\\d,.]+)%?[)\\]]");
	private static final Pattern WISDOM = Pattern.compile("Blessing of Wisdom ([IVXLC]+)");
	private static final Pattern GOD_POTION = Pattern.compile("(?i)god potion (?:is )?active");
	private static final Pattern BLACK_CAT = Pattern.compile("\\[Lvl (\\d+)] Black Cat");
	private static final Pattern PET = Pattern.compile("^(?:You summoned your |You (despawned) your |Autopet equipped your )(?:\\[Lvl \\d+] )?(?:\\[[^]]*] )?([A-Za-z' -]+)");
	private static final Pattern PET_SOURCE = Pattern.compile("([A-Za-z][A-Za-z' -]*?)\\W* Pet \\(Pet Stats\\)$");
	private static final Pattern DRANK = Pattern.compile("consumed a Dungeon ([IVX]+) Potion");
	private static final String MORT = "[NPC] Mort: Here, I found this map when I first entered the dungeon.";
	/** Speed, Agility, Adrenaline, Rabbit and Spirit. */
	private static final double GOD_POTION_SPEED = 228;
	/** Dungeon Potion I to VII. */
	private static final double[] DUNGEON_POTION_SPEED = {5, 10, 10, 10, 10, 15, 15};
	/** What an Aspect of the End or Void gives for a few seconds. */
	private static final double TELEPORT_SPEED = 50;
	private static final int[] EQUIPMENT_SLOTS = {10, 19, 28, 37};

	/** An item's speed outside, what it gives more in a dungeon, and what its master stars add on top in Master Mode. */
	private record Gain(double normal, double boost, double master) {
		private static final Gain NONE = new Gain(0, 0, 0);

		private Gain plus(Gain other) {
			return new Gain(normal + other.normal, boost + other.boost, master + other.master);
		}
	}

	/** Everything the numbers are made of. {@code now} has the potions in it; {@code berserk}: that class's bonus. */
	public record Inputs(double now, double potions, double gear, double master, double cap, int berserk, boolean masterMode, boolean highFloor,
						 double forbidden, double faker, boolean paul, int wisdom) {
		private Inputs plus(double speed) {
			return new Inputs(now, potions, gear + speed, master, cap, berserk, masterMode, highFloor, forbidden, faker, paul, wisdom);
		}
	}

	public record Result(double start, double blessed) {
	}

	/** From your profile. */
	private record Profile(boolean berserk, int forbidden, int faker, int folf, boolean jellyfish) {
	}

	private static final Map<Integer, Integer> BAG_POWER = new HashMap<>();
	private static final Map<String, Double> POWER_SPEED = new HashMap<>();
	private static double menuPotions = Double.NaN;
	private static boolean menuPotionsGod;
	private static double menuCap = Double.NaN;
	/** The total on Hypixel's speed page; NaN when something changed since. */
	private static double rawSpeed = Double.NaN;
	/** Speed from everything but potions, armor and the held item, which can change without a look at the list. */
	private static double fixedSpeed = Double.NaN;
	/** The same for every pet whose list you opened, so swapping back and forth doesn't lose it. */
	private static final Map<String, Double> PET_SPEED = new HashMap<>();
	private static String pet;
	private static String menuGear = "";
	private static Gain equipment;
	private static double tuning = Double.NaN;
	private static String selectedPower = "";
	private static double powerSpeed;
	private static int accessoryPower;
	private static int bagPages;
	private static Profile profile;
	private static boolean asked;
	private static boolean asking;
	private static String footer = "";
	private static AbstractContainerScreen<?> shown;
	private static long nextRead;

	private static Inputs last;
	private static String lastGear = "";
	private static double lastHeld;
	private static long runStart;
	private static boolean checked;
	private static int foundWisdom;

	private DungeonStats() {
	}

	public static boolean thaumaturgy(AbstractContainerScreen<?> screen) {
		String title = plain(screen.getTitle().getString());
		return title.equals("Accessory Bag Thaumaturgy") || title.equals("Stats Tuning");
	}

	private static String plain(String text) {
		return Text.strip(text).trim();
	}

	private static double number(String text) {
		try {
			return Double.parseDouble(text.replace(",", "").replace("+", ""));
		} catch (NumberFormatException e) {
			return 0;
		}
	}

	// ------------------------------------------------------------------ the maths

	/** Over 100, only two thirds of your speed count in the Catacombs. Hypixel shows 0.67x, but a real run came out at 0.6667. */
	static double slowed(double speed) {
		return speed > 100 ? 100 + (speed - 100) * 0.6667 : speed;
	}

	static double powerScale(double power) {
		return Math.pow(Math.log(0.0019 * power + 1), 1.2);
	}

	public static Result compute(Inputs in) {
		double start = in.now - in.potions + in.gear + (in.masterMode ? in.master : 0) + in.berserk;
		double effect = (1 + in.forbidden / 100) * (1 + in.faker / 100) * (in.paul ? 1.25 : 1) * (in.highFloor ? 1.2 : 1);
		return new Result(Math.min(in.cap, slowed(start)), Math.min(in.cap, slowed(start + 4 * in.wisdom * effect)));
	}

	// ------------------------------------------------------------------ items

	/** A lore line's text with the colour of every character. */
	private record Line(String text, int[] colors) {
	}

	private static Line line(Component component) {
		StringBuilder text = new StringBuilder();
		List<Integer> colors = new java.util.ArrayList<>();
		component.visit((style, part) -> {
			int color = style.getColor() == null ? -1 : style.getColor().getValue();
			for (int i = 0; i < part.length(); i++) {
				if (part.charAt(i) == '\u00A7' && i + 1 < part.length()) {
					net.minecraft.ChatFormatting code = net.minecraft.ChatFormatting.getByCode(part.charAt(++i));
					var named = code == null ? null : net.minecraft.network.chat.TextColor.fromLegacyFormat(code);
					color = named != null ? named.getValue() : code == net.minecraft.ChatFormatting.RESET ? -1 : color;
				} else {
					text.append(part.charAt(i));
					colors.add(color);
				}
			}
			return Optional.empty();
		}, Style.EMPTY);
		return new Line(text.toString(), colors.stream().mapToInt(Integer::intValue).toArray());
	}

	private static Gain gain(ItemStack stack) {
		ItemLore lore = stack.get(DataComponents.LORE);
		if (stack.isEmpty() || lore == null) {
			return Gain.NONE;
		}
		int stars = stars(stack);
		for (Component component : lore.lines()) {
			Line line = line(component);
			Matcher m = ITEM_LINE.matcher(line.text);
			if (!m.find()) {
				continue;
			}
			double normal = number(m.group(1));
			double extras = 0;
			double boosted = Double.NaN;
			Matcher group = GROUP.matcher(line.text);
			while (group.find()) {
				if (line.colors[group.start(1)] == 0x555555) {
					boosted = number(group.group(1));
				} else {
					extras += number(group.group(1));
				}
			}
			if (Double.isNaN(boosted)) {
				return new Gain(normal, 0, 0);
			}
			// Outside, the five stars add 10% to the item's own stats, not to reforges, books and gems.
			double master = stars > 5 ? ((normal - extras) / 1.1 + extras) * 0.05 * Math.min(5, stars - 5) : 0;
			return new Gain(normal, boosted - normal, master);
		}
		return Gain.NONE;
	}

	private static CompoundTag data(ItemStack stack) {
		CustomData data = stack.get(DataComponents.CUSTOM_DATA);
		return data == null ? new CompoundTag() : data.copyTag();
	}

	private static int stars(ItemStack stack) {
		CompoundTag tag = data(stack);
		return Math.max(tag.getInt("upgrade_level").orElse(0), tag.getInt("dungeon_item_level").orElse(0));
	}

	private static final EquipmentSlot[] WORN = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET, EquipmentSlot.MAINHAND};

	/** Which armor and, with {@code held}, held item the numbers were read with. */
	private static String gear(boolean held) {
		LocalPlayer player = Minecraft.getInstance().player;
		StringBuilder out = new StringBuilder();
		for (EquipmentSlot slot : WORN) {
			if (!held && slot == EquipmentSlot.MAINHAND) {
				continue;
			}
			CompoundTag tag = player == null ? new CompoundTag() : data(player.getItemBySlot(slot));
			out.append(tag.getString("uuid").orElse(tag.getString("id").orElse(""))).append('|');
		}
		return out.toString();
	}

	// ------------------------------------------------------------------ reading the menus

	/** Called while any container is drawn: Hypixel's stats menus and the accessory bag tell what the client can't see. */
	public static void read(AbstractContainerScreen<?> screen) {
		if (!StrayConfig.get().dungeonStats || !SkyblockLocation.inSkyblock || SkyblockLocation.inDungeon) {
			return;
		}
		long now = System.currentTimeMillis();
		if (screen == shown && now < nextRead) {
			return;
		}
		shown = screen;
		nextRead = now + 200;
		String title = plain(screen.getTitle().getString());
		Matcher bag = BAG.matcher(title);
		if (bag.matches()) {
			readBag(screen, bag);
		} else if (title.equals("Accessory Bag Thaumaturgy")) {
			readPowers(screen);
		} else if (title.equals("Stats Tuning")) {
			for (Slot slot : screen.getMenu().slots) {
				readTuning(slot);
			}
		} else if (title.startsWith("Speed") && title.contains("Flat Bonuses")) {
			readSpeedSources(screen);
		} else if (title.contains("Stats") || title.contains("Speed")) {
			readStats(screen, title.contains("Equipment"));
		}
	}

	/** Other armor or another held item: the total on the speed page doesn't fit any more. */
	private static void checkGear() {
		String gear = gear(true);
		if (!gear.equals(menuGear)) {
			rawSpeed = Double.NaN;
			menuGear = gear;
		}
	}

	private static void readStats(AbstractContainerScreen<?> screen, boolean hasEquipment) {
		checkGear();
		boolean loaded = false;
		Gain worn = Gain.NONE;
		double flat = Double.NaN;
		for (Slot slot : screen.getMenu().slots) {
			ItemStack stack = slot.getItem();
			ItemLore lore = stack.get(DataComponents.LORE);
			if (slot.container instanceof Inventory || stack.isEmpty() || lore == null) {
				continue;
			}
			String name = plain(stack.getHoverName().getString());
			if (name.equals("Combat Stats") || name.equals("Misc Stats")) {
				loaded = true;
			} else if (name.contains("Speed") && !name.contains("Attack")) {
				double cap = Double.NaN;
				for (Component line : lore.lines()) {
					String text = plain(line.getString());
					Matcher m = FLAT.matcher(text);
					if (m.find()) {
						flat = number(m.group(1));
					}
					m = CAP.matcher(text);
					if (m.find()) {
						cap = number(m.group(1));
					}
				}
				if (!Double.isNaN(flat) && !Double.isNaN(cap)) {
					rawSpeed = flat;
					menuCap = cap;
				}
			}
			if (hasEquipment) {
				for (int at : EQUIPMENT_SLOTS) {
					if (slot.getContainerSlot() == at) {
						worn = worn.plus(gain(stack));
					}
				}
			}
		}
		if (loaded && hasEquipment) {
			equipment = worn;
		}
	}

	/** Hypixel's list of everything that gives you speed: how much of it is potions, which don't work in dungeons. */
	private static void readSpeedSources(AbstractContainerScreen<?> screen) {
		double[] sums = new double[3];
		Map<String, Double> sources = speedSources(screen, sums);
		if (sources.isEmpty()) {
			return; // still loading
		}
		// The entries can add up to a bit more than the total on the speed page before it, and the total is what counts.
		double total = sources.values().stream().mapToDouble(Double::doubleValue).sum();
		double excess = Double.isNaN(rawSpeed) ? 0 : total - rawSpeed;
		if (excess < -1 || excess > 15) {
			if (sums[2] > 0 && excess - sums[2] > -1 && excess - sums[2] < 15) {
				excess -= sums[2]; // teleported after the speed page
			} else if (excess + TELEPORT_SPEED > -1 && excess + TELEPORT_SPEED < 15) {
				excess += TELEPORT_SPEED; // that speed ran out since the speed page
			} else {
				return; // only part of it is there yet
			}
		}
		menuPotions = sums[0];
		fixedSpeed = total - excess - sums[0] - sums[1] - sums[2];
		menuPotionsGod = godPotion();
		tuning = sources.entrySet().stream().filter(entry -> entry.getKey().contains("(Tuning Points)")).mapToDouble(Map.Entry::getValue).sum();
		for (String name : sources.keySet()) {
			Matcher m = PET_SOURCE.matcher(name);
			pet = m.find() ? m.group(1).trim() : pet;
		}
		if (pet != null) {
			PET_SPEED.put(pet, fixedSpeed);
		}
	}

	/** Every source with its speed; adds up potions, what you wear or hold, and short boosts from item abilities in {@code sums}. */
	private static Map<String, Double> speedSources(AbstractContainerScreen<?> screen, double[] sums) {
		Map<String, Double> sources = new java.util.LinkedHashMap<>();
		for (Slot slot : screen.getMenu().slots) {
			ItemStack stack = slot.getItem();
			ItemLore lore = stack.get(DataComponents.LORE);
			if (slot.container instanceof Inventory || stack.isEmpty() || lore == null) {
				continue;
			}
			String name = plain(stack.getHoverName().getString());
			String category = lore.lines().isEmpty() ? "" : plain(lore.lines().getFirst().getString());
			for (Component line : lore.lines()) {
				Matcher m = VALUE.matcher(plain(line.getString()));
				if (m.find()) {
					double value = number(m.group(1));
					sources.merge(name + " (" + category + ")", value, Double::sum);
					if (POTION.matcher(name).find() || POTION.matcher(category).find()) {
						sums[0] += value;
					} else if (category.equals("Armor") || category.equals("Held Item")) {
						sums[1] += value;
					} else if (category.startsWith("Item Ability")) {
						sums[2] += value;
					}
					break;
				}
			}
		}
		return sources;
	}

	private static void readBag(AbstractContainerScreen<?> screen, Matcher title) {
		String at = title.group(1) != null ? title.group(1) : title.group(3);
		String of = title.group(2) != null ? title.group(2) : title.group(4);
		int page = at == null ? 1 : Integer.parseInt(at);
		int pages = of == null ? 1 : Integer.parseInt(of);
		int power = 0;
		int size = 0;
		for (Slot slot : screen.getMenu().slots) {
			size += slot.container instanceof Inventory ? 0 : 1;
		}
		boolean loaded = false;
		for (Slot slot : screen.getMenu().slots) {
			ItemStack stack = slot.getItem();
			ItemLore lore = stack.get(DataComponents.LORE);
			if (slot.container instanceof Inventory || stack.isEmpty()) {
				continue;
			}
			loaded |= slot.getContainerSlot() >= size - 9;
			if (lore == null) {
				continue;
			}
			for (Component component : lore.lines()) {
				String text = plain(component.getString());
				if (text.contains("DUNGEON ACCESSORY") || text.contains("DUNGEON HATCESSORY")) {
					power += AccessoryData.power(data(stack).getString("id").orElse(""), TalismanGuide.tier(text));
				}
			}
		}
		if (!loaded) {
			return;
		}
		if (pages != bagPages) {
			bagPages = pages;
			BAG_POWER.clear();
		}
		BAG_POWER.put(page, power);
	}

	/** The item that lists all your tuning, in the tuning menu and the one before it. Tuning you change moves the numbers along. */
	private static boolean readTuning(Slot slot) {
		ItemLore lore = slot.getItem().get(DataComponents.LORE);
		if (slot.container instanceof Inventory || lore == null || !plain(slot.getItem().getHoverName().getString()).equals("Stats Tuning")) {
			return false;
		}
		double speed = 0;
		boolean yours = false;
		for (Component component : lore.lines()) {
			String text = plain(component.getString());
			yours |= text.equals("Your tuning:");
			Matcher m = POWER_LINE.matcher(text);
			if (yours && m.matches()) {
				speed = number(m.group(1));
			}
		}
		shift(Double.isNaN(tuning) ? 0 : speed - tuning);
		tuning = speed;
		return true;
	}

	private static void shift(double more) {
		rawSpeed += more;
		fixedSpeed += more;
		PET_SPEED.replaceAll((name, speed) -> speed + more);
	}

	private static void readPowers(AbstractContainerScreen<?> screen) {
		for (Slot slot : screen.getMenu().slots) {
			ItemStack stack = slot.getItem();
			ItemLore lore = stack.get(DataComponents.LORE);
			if (slot.container instanceof Inventory || stack.isEmpty() || lore == null || readTuning(slot)) {
				continue;
			}
			double scaled = 0;
			double all = 0;
			boolean unique = false;
			boolean selected = false;
			for (Component component : lore.lines()) {
				String text = plain(component.getString());
				unique |= text.startsWith("Unique Power Bonus");
				selected |= text.equals("Power is selected!");
				Matcher m = POWER_LINE.matcher(text);
				if (m.matches()) {
					all += number(m.group(1));
					scaled += unique ? 0 : number(m.group(1));
				}
				m = ACCESSORY_POWER.matcher(text);
				if (m.find()) {
					accessoryPower = (int) number(m.group(1));
				}
			}
			String name = plain(stack.getHoverName().getString());
			POWER_SPEED.put(name, all);
			if (selected) {
				Double before = POWER_SPEED.get(selectedPower);
				if (!name.equals(selectedPower) && before != null) {
					shift(all - before); // the numbers were read with the old power
				}
				selectedPower = name;
				powerSpeed = scaled;
			}
		}
	}

	// ------------------------------------------------------------------ putting it together

	private static void askProfile() {
		if (asked || asking) {
			return;
		}
		asked = asking = true;
		String name = Minecraft.getInstance().getUser().getName();
		Util.nonCriticalIoPool().execute(() -> {
			try {
				ProfileViewer.RawMember raw = ProfileViewer.rawMember(name);
				JsonObject member = raw == null ? null : raw.member();
				if (member != null) {
					JsonObject dungeons = Json.object(member, "dungeons");
					Profile read = new Profile("berserk".equalsIgnoreCase(Json.string(dungeons, "selected_dungeon_class")), (int) deep(member, "forbidden_blessing"),
						PartyFinderStats.attribute(member, "faker"), PartyFinderStats.attribute(member, "catacombs_cap"), jellyfish(member));
					Minecraft.getInstance().execute(() -> profile = read);
				}
			} catch (RuntimeException e) {
				Stray.LOGGER.warn("Dungeon speed: no profile", e);
			} finally {
				asking = false;
			}
		});
	}

	private static boolean jellyfish(JsonObject member) {
		JsonObject data = Json.object(member, "pets_data");
		if (data == null || !data.has("pets") || !data.get("pets").isJsonArray()) {
			return false;
		}
		for (JsonElement pet : data.getAsJsonArray("pets")) {
			if (pet.isJsonObject() && "JELLYFISH".equals(Json.string(pet.getAsJsonObject(), "type"))) {
				return true;
			}
		}
		return false;
	}

	/** A Jellyfish makes Dungeon Potions 50% stronger; without having seen you drink one, owning it counts. */
	private static boolean jellyfish() {
		Boolean seen = StrayConfig.get().dungeonStatsJellyfish;
		return seen != null ? seen : profile != null && profile.jellyfish;
	}

	private static int potionLevel() {
		return Math.max(1, Math.min(7, StrayConfig.get().dungeonStatsPotionLevel));
	}

	private static double potionSpeed() {
		return DUNGEON_POTION_SPEED[potionLevel() - 1] * (jellyfish() ? 1.5 : 1);
	}

	public static String potionName() {
		String[] levels = {"I", "II", "III", "IV", "V", "VI", "VII"};
		return "Dungeon " + levels[potionLevel() - 1] + " Potion" + (jellyfish() ? " and Jellyfish" : "");
	}

	private static double speed(ItemStack stack) {
		Gain gain = gain(stack);
		return gain.normal + gain.boost;
	}

	public record Held(String name, double speed) {
	}

	/** Your speed at the start with the fastest item of your hotbar in hand; null when that is the held one. */
	public static Held fastestHeld(Inputs in) {
		LocalPlayer player = Minecraft.getInstance().player;
		if (player == null) {
			return null;
		}
		double held = speed(player.getMainHandItem());
		ItemStack best = null;
		double most = held;
		for (int i = 0; i < 9; i++) {
			ItemStack stack = player.getInventory().getItem(i);
			if (!stack.isEmpty() && speed(stack) > most) {
				most = speed(stack);
				best = stack;
			}
		}
		return best == null ? null : new Held(plain(best.getHoverName().getString()), compute(in.plus(most - held)).start);
	}

	/** The number under this key anywhere in the profile, 0 without one. */
	private static double deep(JsonObject object, String key) {
		if (object.has(key) && object.get(key).isJsonPrimitive()) {
			return Json.num(object, key);
		}
		for (Map.Entry<String, JsonElement> entry : object.entrySet()) {
			double value = entry.getValue().isJsonObject() ? deep(entry.getValue().getAsJsonObject(), key) : 0;
			if (value != 0) {
				return value;
			}
		}
		return 0;
	}

	/** The tab list says when one is active; the Catacombs pause it. */
	private static boolean godPotion() {
		if (GOD_POTION.matcher(footer).find()) {
			return true;
		}
		Minecraft client = Minecraft.getInstance();
		return client.player != null && PestCooldown.tabLines(client).stream().anyMatch(line -> GOD_POTION.matcher(line).find());
	}

	/** Berserk is the only class with speed: 30, or 60 for the only one. As in your last run, else from your profile. */
	private static int berserk() {
		int seen = StrayConfig.get().dungeonStatsBerserk;
		return seen >= 0 ? seen : profile != null && profile.berserk ? 60 : 0;
	}

	/** Your speed and gear as they are now; keeps them for the check in the next run. */
	public static Inputs inputs() {
		askProfile();
		StrayConfig config = StrayConfig.get();
		LocalPlayer player = Minecraft.getInstance().player;
		checkGear();
		double cap = 400;
		if (!Double.isNaN(menuCap)) {
			cap = menuCap;
		} else if (player != null) {
			for (String text : PestCooldown.tabLines(Minecraft.getInstance())) {
				Matcher m = BLACK_CAT.matcher(text);
				cap = m.find() ? 400 + number(m.group(1)) : cap;
			}
		}
		cap += profile == null ? 0 : 5 * profile.folf;

		boolean god = godPotion();
		double potions = !Double.isNaN(menuPotions) && menuPotionsGod == god ? menuPotions : god ? GOD_POTION_SPEED : 0;
		Gain worn = Gain.NONE;
		if (player != null) {
			for (EquipmentSlot slot : WORN) {
				worn = worn.plus(gain(player.getItemBySlot(slot)));
			}
		}
		double now = !Double.isNaN(fixedSpeed) ? fixedSpeed + potions + worn.normal : Double.isNaN(rawSpeed) ? PlayerStats.speed() : rawSpeed;
		if (equipment != null) {
			worn = worn.plus(equipment);
		}
		double gear = worn.boost + potionSpeed();
		// Dungeon accessories count double for your power's stats.
		int extra = BAG_POWER.values().stream().mapToInt(Integer::intValue).sum();
		if (accessoryPower > 0 && extra > 0) {
			gear += powerSpeed * (powerScale(accessoryPower + extra) / powerScale(accessoryPower) - 1);
		}
		int floor = Math.floorMod(config.dungeonStatsFloor, FLOORS.length);
		Inputs out = new Inputs(now, potions, gear, worn.master, cap, berserk(), floor >= 2, floor % 2 == 1,
			profile == null ? 0 : profile.forbidden, profile == null ? 0 : profile.faker, SlayerMayor.paulBlessings(), config.dungeonStatsWisdom);
		if (!SkyblockLocation.inDungeon) {
			last = out;
			lastGear = gear(false);
			lastHeld = player == null ? 0 : speed(player.getMainHandItem());
		}
		return out;
	}

	/** Your speed is at its cap, so how much is really there isn't known. */
	public static boolean speedHidden(Inputs in) {
		return Double.isNaN(rawSpeed) && Double.isNaN(fixedSpeed) && in.now >= 400;
	}

	/** What is still missing for exact numbers, most important first. */
	public static List<String> missing() {
		List<String> out = new java.util.ArrayList<>();
		if (Double.isNaN(fixedSpeed)) {
			out.add("Open /stats, Misc Stats, Speed, Flat Bonuses");
		}
		if (equipment == null) {
			out.add("Open /stats once to add your equipment");
		}
		if (powerSpeed > 0 && (bagPages == 0 || BAG_POWER.size() < bagPages)) {
			out.add("Flip through your accessory bag: " + BAG_POWER.size() + " of " + (bagPages == 0 ? "?" : bagPages));
		}
		if (profile == null) {
			out.add(asking ? "Loading your profile" : "Your profile didn't load");
		}
		return out;
	}

	// ------------------------------------------------------------------ checking it in a real run

	public static void onTabFooter(Component text) {
		footer = text == null ? "" : Text.strip(text.getString());
		if (!SkyblockLocation.inDungeon) {
			return;
		}
		Matcher m = WISDOM.matcher(footer);
		if (m.find()) {
			foundWisdom = Math.max(foundWisdom, roman(m.group(1)));
		}
	}

	static int roman(String text) {
		int total = 0;
		int before = 0;
		for (int i = text.length() - 1; i >= 0; i--) {
			int value = switch (text.charAt(i)) {
				case 'I' -> 1;
				case 'V' -> 5;
				case 'X' -> 10;
				case 'L' -> 50;
				default -> 100;
			};
			total += value < before ? -value : value;
			before = Math.max(before, value);
		}
		return total;
	}

	public static void onChat(String plain) {
		Matcher m = PET.matcher(plain);
		if (m.find()) {
			pet = m.group(1) != null ? "" : m.group(2).trim();
			fixedSpeed = PET_SPEED.getOrDefault(pet, Double.NaN); // another pet, other stats
			rawSpeed = Double.NaN;
		}
		m = DRANK.matcher(plain);
		if (m.find() && plain.startsWith("Your InfiniPot")) {
			StrayConfig config = StrayConfig.get();
			config.dungeonStatsPotionLevel = Math.max(1, Math.min(7, roman(m.group(1))));
			if (pet != null) {
				config.dungeonStatsJellyfish = pet.equals("Jellyfish");
			}
			config.save();
		}
		if (StrayConfig.get().dungeonStats && plain.equals(MORT)) {
			runStart = System.currentTimeMillis();
			checked = false;
		}
	}

	/** At the start of a run, compares your real speed with the calculated one; keeps the run's Wisdom and your class. */
	public static void tick(Minecraft client) {
		StrayConfig config = StrayConfig.get();
		if (!config.dungeonStats || client.player == null) {
			return;
		}
		if (!SkyblockLocation.inDungeon) {
			if (foundWisdom > 0) {
				config.dungeonStatsLastWisdom = foundWisdom;
				foundWisdom = 0;
				config.save();
			}
			runStart = 0;
			return;
		}
		long since = System.currentTimeMillis() - runStart;
		if (runStart == 0 || checked || since < 2_000 || since > 60_000 || client.player.tickCount % 10 != 0) {
			return;
		}
		DungeonParty.Member self = DungeonParty.self();
		if (self == null || self.clazz == DungeonParty.DungeonClass.EMPTY) {
			return;
		}
		boolean only = DungeonParty.others().stream().noneMatch(member -> member.clazz == self.clazz);
		int berserk = !self.clazz.label.equals("Berserk") ? 0 : only ? 60 : 30;
		if (config.dungeonStatsBerserk != berserk) {
			config.dungeonStatsBerserk = berserk;
			config.save();
		}
		if (last == null || speedHidden(last) || foundWisdom > 0 || !gear(false).equals(lastGear)) {
			return;
		}
		checked = true;
		Inputs in = new Inputs(last.now, last.potions, last.gear + speed(client.player.getMainHandItem()) - lastHeld, last.master, last.cap, berserk,
			SkyblockLocation.dungeonMaster, SkyblockLocation.dungeonFloor >= 3, last.forbidden, last.faker, last.paul, 0);
		int real = PlayerStats.speed();
		int calculated = (int) Math.round(compute(in).start);
		// Your dungeon potion may not be in yet.
		int sober = (int) Math.round(compute(in.plus(-potionSpeed())).start);
		calculated = Math.abs(real - sober) <= 1 ? sober : calculated;
		config.dungeonStatsCheck = new int[]{real, calculated};
		config.save();
		Stray.LOGGER.info("Dungeon speed: {} in the run, {} calculated, cap {}", real, calculated, in.cap);
	}
}
