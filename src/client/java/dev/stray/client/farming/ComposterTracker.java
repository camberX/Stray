package dev.stray.client.farming;

import dev.stray.client.util.TabList;
import dev.stray.client.util.Text;
import dev.stray.client.config.StrayConfig;
import dev.stray.client.item.ItemAppearance;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemLore;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Reads Hypixel's Garden composter widget and applies SkyHanni's composter formulas. */
public final class ComposterTracker {
	private static final Pattern VALUE = Pattern.compile(
		"^(Organic Matter|Fuel|Stored Compost):\\s*([\\d,.]+(?:\\.[\\d]+)?[kmb]?)(?:\\s*[/\\u2044\\u2215]\\s*([\\d,.]+(?:\\.[\\d]+)?[kmb]?))?$",
		Pattern.CASE_INSENSITIVE
	);
	private static final Pattern TIME = Pattern.compile("^Time Left:\\s*(.+)$", Pattern.CASE_INSENSITIVE);
	/** Matches `67,464/100k` and Hypixel's `37,547.5§6/§e130k` lore. */
	private static final Pattern RATIO = Pattern.compile(
		"([\\d,.]+(?:\\.[\\d]+)?[kmb]?)\\s*(?:§[0-9a-fk-or])*\\s*[/\\u2044\\u2215]\\s*(?:§[0-9a-fk-or])*\\s*([\\d,.]+(?:\\.[\\d]+)?[kmb]?)",
		Pattern.CASE_INSENSITIVE
	);
	private static final Pattern PROFILE = Pattern.compile("^Profile:\\s*(.+)$", Pattern.CASE_INSENSITIVE);
	private static final Pattern UPGRADE = Pattern.compile(
		"^(Composter Speed|Multi Drop|Fuel Cap|Organic Matter Cap|Cost Reduction)(?:\\s+([IVXLCDM]+|\\d+))?$",
		Pattern.CASE_INSENSITIVE
	);
	private static final Pattern DURATION = Pattern.compile(
		"(?:(\\d+)d\\s*)?(?:(\\d+)h\\s*)?(?:(\\d+)m\\s*)?(?:(\\d+)s)?",
		Pattern.CASE_INSENSITIVE
	);
	private static final long ORGANIC_BASE = 40_000L;
	private static final long ORGANIC_PER_LEVEL = 20_000L;
	private static final long FUEL_BASE = 100_000L;
	private static final long FUEL_PER_LEVEL = 30_000L;
	private static final int ORGANIC_SLOT = 2;
	private static final int FUEL_SLOT = 7;
	private static long liveOrganicMax = -1;
	private static long liveFuelMax = -1;

	private static Snapshot snapshot = Snapshot.empty();
	private static int parseTick = Integer.MIN_VALUE;
	private static int missingTicks;

	private ComposterTracker() {
	}

	public static void tick(Minecraft client) {
		if (client.player == null || client.level == null) {
			reset();
			return;
		}
		int tick = client.player.tickCount;
		if (parseTick != Integer.MIN_VALUE && tick >= parseTick && tick - parseTick < 5) {
			return;
		}
		parseTick = tick;
		liveOrganicMax = -1;
		liveFuelMax = -1;
		Parsed parsed = readWidget(client);
		try {
			readCapacities(client);
		} catch (RuntimeException ignored) {
		}
		try {
			readUpgrades(client, parsed == null ? "" : parsed.profile);
		} catch (RuntimeException ignored) {
		}
		if (parsed != null) {
			persistCaps(parsed.maxOrganic, parsed.maxFuel, false);
		}
		shrinkInflatedCaps();
		if (parsed == null) {
			if (++missingTicks >= 8) {
				snapshot = Snapshot.empty();
			}
			return;
		}
		missingTicks = 0;
		snapshot = calculate(parsed, StrayConfig.get());
	}

	public static Snapshot snapshot() {
		return snapshot;
	}

	public static void reset() {
		snapshot = Snapshot.empty();
		parseTick = Integer.MIN_VALUE;
		missingTicks = 0;
		liveOrganicMax = -1;
		liveFuelMax = -1;
	}

	private static Parsed readWidget(Minecraft client) {
		List<String> lines = PestCooldown.tabEntries(client).stream()
			.map(info -> clean(TabList.displayName(info)))
			.toList();
		String profile = "";
		for (String line : lines) {
			Matcher matcher = PROFILE.matcher(line);
			if (matcher.matches()) {
				profile = matcher.group(1).trim();
				break;
			}
		}
		for (int i = 0; i < lines.size(); i++) {
			if (!lines.get(i).equalsIgnoreCase("Composter:")) {
				continue;
			}
			long organic = 0;
			long fuel = 0;
			long stored = 0;
			long maxOrganic = -1;
			long maxFuel = -1;
			String time = "";
			boolean started = false;
			for (int j = i + 1; j < Math.min(lines.size(), i + 8); j++) {
				String line = lines.get(j);
				if (line.isEmpty() && started) {
					break;
				}
				Matcher value = VALUE.matcher(line);
				Matcher timeLine = TIME.matcher(line);
				if (value.matches()) {
					started = true;
					long amount = parseAmount(value.group(2));
					long cap = value.group(3) == null ? -1 : parseAmount(value.group(3));
					switch (value.group(1).toLowerCase(Locale.ROOT)) {
						case "organic matter" -> {
							organic = amount;
							maxOrganic = cap;
						}
						case "fuel" -> {
							fuel = amount;
							maxFuel = cap;
						}
						default -> stored = amount;
					}
				} else if (timeLine.matches()) {
					started = true;
					time = timeLine.group(1).trim();
				}
			}
			if (started) {
				return new Parsed(organic, fuel, stored, time, profile, maxOrganic, maxFuel);
			}
		}
		return null;
	}

	private static Snapshot calculate(Parsed parsed, StrayConfig config) {
		boolean active = !parsed.time.equalsIgnoreCase("INACTIVE");
		int nextSeconds = active ? parseDuration(parsed.time) : -1;
		boolean running = nextSeconds >= 0;
		boolean matchingProfile = parsed.profile.isBlank()
			|| config.composterProfile.isBlank()
			|| parsed.profile.equalsIgnoreCase(config.composterProfile);
		boolean upgradesKnown = config.composterUpgradesKnown && matchingProfile;
		long formulaOrganic = upgradesKnown ? capacity(config.composterOrganicMatterCap, ORGANIC_BASE, ORGANIC_PER_LEVEL) : -1;
		long formulaFuel = upgradesKnown ? capacity(config.composterFuelCap, FUEL_BASE, FUEL_PER_LEVEL) : -1;
		long maxOrganic = firstCap(liveOrganicMax, config.composterMaxOrganic, formulaOrganic, parsed.maxOrganic);
		long maxFuel = firstCap(liveFuelMax, config.composterMaxFuel, formulaFuel, parsed.maxFuel);
		double speedFactor = 1d + config.composterSpeed * 0.2d;
		double secondsPer = 600d / speedFactor;
		double costFactor = 1d - config.composterCostReduction / 100d;
		double organicPer = 4_000d * costFactor;
		double fuelPer = 2_000d * costFactor;
		double multi = 1d + config.composterMultiDrop * 0.03d;
		double fraction = running ? Math.max(0d, Math.min(1d, nextSeconds / secondsPer)) : 0d;
		long extra = running
			? Math.min(
				cyclesAfterNext(parsed.organic, fraction, organicPer),
				cyclesAfterNext(parsed.fuel, fraction, fuelPer)
			)
			: Math.max(0L, (long) Math.floor(Math.min(parsed.organic / organicPer, parsed.fuel / fuelPer)));
		long predicted = Math.max(0L, Math.round((extra + (running ? 1 : 0)) * multi));
		double perHour = 3_600d / secondsPer * multi;
		String empty = running
			? formatDuration(Math.max(0L, Math.round(nextSeconds + extra * secondsPer)))
			: active ? "?" : "Inactive";
		return new Snapshot(
			true,
			active,
			parsed.time.isEmpty() ? "?" : parsed.time,
			parsed.organic,
			maxOrganic,
			parsed.fuel,
			maxFuel,
			parsed.stored,
			predicted,
			empty,
			perHour,
			upgradesKnown
		);
	}

	private static long cyclesAfterNext(long amount, double fraction, double required) {
		double remaining = amount - fraction * required;
		return Math.max(0L, (long) Math.floor(remaining / required));
	}

	private static void readCapacities(Minecraft client) {
		if (!(client.gui.screen() instanceof AbstractContainerScreen<?> screen)) {
			return;
		}
		String title = clean(screen.getTitle()).toLowerCase(Locale.ROOT);
		boolean titled = title.contains("composter") && !title.contains("upgrade");
		long organicMax = -1;
		long fuelMax = -1;
		boolean sawOrganic = false;
		boolean sawFuel = false;
		List<Slot> slots = screen.getMenu().slots;
		int upper = Math.max(0, slots.size() - 36);
		for (int i = 0; i < upper; i++) {
			Slot slot = slots.get(i);
			if (slot.container == client.player.getInventory()) {
				continue;
			}
			ItemStack stack = slot.getItem();
			if (stack.isEmpty()) {
				continue;
			}
			boolean prior = ItemAppearance.suppress();
			try {
				String name = itemName(stack).toLowerCase(Locale.ROOT);
				boolean organicPane = i == ORGANIC_SLOT || name.contains("organic");
				boolean fuelPane = !organicPane && (i == FUEL_SLOT || name.contains("fuel"));
				sawOrganic |= organicPane;
				sawFuel |= fuelPane;
				if (!organicPane && !fuelPane) {
					continue;
				}
				long total = firstRatioMax(itemBlob(stack), organicPane ? ORGANIC_BASE : FUEL_BASE);
				if (total > 0 && organicPane) {
					organicMax = total;
				} else if (total > 0) {
					fuelMax = total;
				}
			} catch (RuntimeException ignored) {
			} finally {
				ItemAppearance.resume(prior);
			}
		}
		if (!titled && !(sawOrganic && sawFuel)) {
			return;
		}
		liveOrganicMax = organicMax;
		liveFuelMax = fuelMax;
		persistCaps(organicMax, fuelMax, true);
	}

	private static void persistCaps(long organicMax, long fuelMax, boolean authoritative) {
		StrayConfig config = StrayConfig.get();
		boolean known = config.composterUpgradesKnown;
		boolean organic = acceptCap(organicMax, config.composterMaxOrganic, authoritative);
		boolean fuel = acceptCap(fuelMax, config.composterMaxFuel, authoritative);
		if (organic) {
			config.composterMaxOrganic = organicMax;
			int implied = capLevel(organicMax, ORGANIC_BASE, ORGANIC_PER_LEVEL);
			config.composterOrganicMatterCap = known ? Math.max(implied, config.composterOrganicMatterCap) : implied;
		}
		if (fuel) {
			config.composterMaxFuel = fuelMax;
			int implied = capLevel(fuelMax, FUEL_BASE, FUEL_PER_LEVEL);
			config.composterFuelCap = known ? Math.max(implied, config.composterFuelCap) : implied;
		}
		if (organic || fuel) {
			config.save();
		}
	}

	private static boolean acceptCap(long incoming, long stored, boolean authoritative) {
		return incoming > 0 && (stored <= 0 || (authoritative ? incoming != stored : incoming > stored));
	}

	private static void shrinkInflatedCaps() {
		StrayConfig config = StrayConfig.get();
		long max = config.composterMaxOrganic;
		if (!legacyOrganic(max)) {
			return;
		}
		int level = config.composterUpgradesKnown
			? config.composterOrganicMatterCap
			: capLevel(max, ORGANIC_BASE, 30_000L);
		long organic = capacity(level, ORGANIC_BASE, ORGANIC_PER_LEVEL);
		if (organic != max) {
			config.composterMaxOrganic = organic;
			config.save();
		}
	}

	/** Old HUD used 30k/level. 220k is also a valid 20k/level cap, so leave those alone. */
	private static boolean legacyOrganic(long max) {
		long extra = max - ORGANIC_BASE;
		return extra > 0 && extra % 30_000L == 0 && extra % ORGANIC_PER_LEVEL != 0;
	}

	private static long firstRatioMax(String blob, long minCap) {
		String normalized = Text.strip(blob).replaceAll("[\\p{Cf}]", "").replace('\u00A0', ' ');
		return Math.max(bestRatio(blob, minCap), bestRatio(normalized, minCap));
	}

	private static long bestRatio(String text, long minCap) {
		long best = 0L;
		Matcher ratio = RATIO.matcher(text);
		while (ratio.find()) {
			long total = parseAmount(ratio.group(2));
			if (total >= minCap && total > best) {
				best = total;
			}
		}
		return best;
	}

	private static int capLevel(long max, long base, long perLevel) {
		return StrayConfig.clamp((int) Math.round((max - base) / (double) perLevel), 0, 25);
	}

	private static long capacity(int level, long base, long perLevel) {
		return base + Math.max(0, level) * perLevel;
	}

	private static long firstCap(long... values) {
		for (long value : values) {
			if (value > 0) {
				return value;
			}
		}
		return -1;
	}

	private static String itemName(ItemStack stack) {
		return Text.firstNonBlank(clean(stack.get(DataComponents.CUSTOM_NAME)), clean(stack.getHoverName()));
	}

	private static String itemBlob(ItemStack stack) {
		StringBuilder out = new StringBuilder();
		Text.appendLine(out, stack.get(DataComponents.CUSTOM_NAME));
		Text.appendLine(out, stack.get(DataComponents.ITEM_NAME));
		Text.appendLine(out, stack.getHoverName());
		stack.getOrDefault(DataComponents.LORE, ItemLore.EMPTY).lines().forEach(line -> Text.appendLine(out, line));
		CustomData data = stack.get(DataComponents.CUSTOM_DATA);
		if (data != null && !data.isEmpty()) {
			out.append('\n').append(data.copyTag());
		}
		return out.toString();
	}

	private static void readUpgrades(Minecraft client, String profile) {
		if (!(client.gui.screen() instanceof AbstractContainerScreen<?> screen)
			|| !"Composter Upgrades".equalsIgnoreCase(clean(screen.getTitle()))) {
			return;
		}
		Map<String, Integer> levels = new HashMap<>();
		List<Slot> slots = screen.getMenu().slots;
		int upper = Math.max(0, slots.size() - 36);
		for (int i = 0; i < upper; i++) {
			String name = clean(slots.get(i).getItem().getHoverName());
			Matcher matcher = UPGRADE.matcher(name);
			if (matcher.matches()) {
				levels.put(matcher.group(1).toLowerCase(Locale.ROOT), parseLevel(matcher.group(2)));
			}
		}
		if (levels.size() < 5) {
			return;
		}
		int speed = levels.get("composter speed");
		int multi = levels.get("multi drop");
		int fuelCap = levels.get("fuel cap");
		int organicCap = levels.get("organic matter cap");
		int cost = levels.get("cost reduction");
		StrayConfig config = StrayConfig.get();
		boolean changed = !config.composterUpgradesKnown
			|| (!profile.isBlank() && !profile.equalsIgnoreCase(config.composterProfile))
			|| config.composterSpeed != speed
			|| config.composterMultiDrop != multi
			|| config.composterFuelCap != fuelCap
			|| config.composterOrganicMatterCap != organicCap
			|| config.composterCostReduction != cost;
		if (!changed) {
			return;
		}
		config.composterUpgradesKnown = true;
		if (!profile.isBlank()) {
			config.composterProfile = profile;
		}
		config.composterSpeed = speed;
		config.composterMultiDrop = multi;
		config.composterFuelCap = fuelCap;
		config.composterOrganicMatterCap = organicCap;
		config.composterCostReduction = cost;
		config.composterMaxOrganic = capacity(organicCap, ORGANIC_BASE, ORGANIC_PER_LEVEL);
		config.composterMaxFuel = capacity(fuelCap, FUEL_BASE, FUEL_PER_LEVEL);
		config.save();
	}

	private static int parseDuration(String value) {
		Matcher matcher = DURATION.matcher(value.trim());
		if (!matcher.matches() || matcher.group(0).isEmpty()) {
			return -1;
		}
		return number(matcher.group(1)) * 86_400
			+ number(matcher.group(2)) * 3_600
			+ number(matcher.group(3)) * 60
			+ number(matcher.group(4));
	}

	/** The number of an optional regex group, 0 when it did not match. */
	static int number(String value) {
		return value == null ? 0 : Integer.parseInt(value);
	}

	private static int parseLevel(String value) {
		if (value == null) {
			return 0;
		}
		try {
			return Integer.parseInt(value);
		} catch (NumberFormatException ignored) {
			return roman(value.toUpperCase(Locale.ROOT));
		}
	}

	private static int roman(String value) {
		int total = 0;
		int previous = 0;
		for (int i = value.length() - 1; i >= 0; i--) {
			int current = switch (value.charAt(i)) {
				case 'I' -> 1;
				case 'V' -> 5;
				case 'X' -> 10;
				case 'L' -> 50;
				case 'C' -> 100;
				case 'D' -> 500;
				case 'M' -> 1_000;
				default -> 0;
			};
			total += current < previous ? -current : current;
			previous = Math.max(previous, current);
		}
		return total;
	}

	private static long parseAmount(String value) {
		return Math.max(0L, Math.round(amount(value)));
	}

	/** An amount like {@code 1,234.5} or {@code 1.2k}, NaN when it is not a number. */
	static double amount(String value) {
		String text = value.toLowerCase(Locale.ROOT).replace(",", "").trim();
		double multiplier = text.endsWith("k") ? 1_000d : text.endsWith("m") ? 1_000_000d : text.endsWith("b") ? 1_000_000_000d : 1d;
		if (multiplier > 1d) {
			text = text.substring(0, text.length() - 1);
		}
		try {
			return Double.parseDouble(text) * multiplier;
		} catch (NumberFormatException ignored) {
			return Double.NaN;
		}
	}

	private static String formatDuration(long totalSeconds) {
		long days = totalSeconds / 86_400;
		long hours = totalSeconds % 86_400 / 3_600;
		long minutes = totalSeconds % 3_600 / 60;
		long seconds = totalSeconds % 60;
		if (days > 0) {
			return days + "d " + hours + "h";
		}
		if (hours > 0) {
			return hours + "h " + minutes + "m";
		}
		return minutes + "m " + seconds + "s";
	}

	private static String clean(Component component) {
		return component == null ? "" : PestCooldown.clean(component.getString());
	}

	public record Snapshot(
		boolean present,
		boolean active,
		String nextCompost,
		long organicMatter,
		long maxOrganicMatter,
		long fuel,
		long maxFuel,
		long storedCompost,
		long predictedCompost,
		String emptyIn,
		double compostPerHour,
		boolean upgradesKnown
	) {
		private static Snapshot empty() {
			return new Snapshot(false, false, "?", 0, -1, 0, -1, 0, -1, "?", 0d, false);
		}
	}

	private record Parsed(
		long organic,
		long fuel,
		long stored,
		String time,
		String profile,
		long maxOrganic,
		long maxFuel
	) {
	}
}
