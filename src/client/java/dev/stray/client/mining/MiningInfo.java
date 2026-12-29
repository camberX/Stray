package dev.stray.client.mining;

import dev.stray.client.config.StrayConfig;
import dev.stray.client.farming.PestCooldown;
import net.minecraft.client.Minecraft;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The extra lines of the general Mining HUD, the set NEU's Dwarven and Crystal Hollows overlays
 * show (written for Stray, not copied): powders and forge slots from the tab list, the next Star
 * Cult from the SkyBlock calendar, today's Sky Mall buff from its chat line, and the fuel in a held drill.
 */
public final class MiningInfo {
	private static final Pattern POWDER = Pattern.compile("^(Mithril|Gemstone|Glacite):\\s*([\\d,]+)(?![\\d.,kKmMbB])");
	private static final Pattern FORGE = Pattern.compile("^([1-7])\\)\\s*(.+)$");
	private static final Pattern DURATION = Pattern.compile("(?:(\\d+)d)?\\s*(?:(\\d+)h)?\\s*(?:(\\d+)m)?\\s*(?:(\\d+)s)?");
	private static final Pattern SKY_MALL = Pattern.compile("^New buff:\\s*(.+)$");

	/** SkyBlock calendar: a day is 20 real minutes, a month 31 days (NEU and the wiki use the same numbers). */
	private static final long YEAR_0 = 1560275700000L;
	private static final long DAY_MS = 1_200_000L;
	private static final long MONTH_MS = 31 * DAY_MS;
	private static final long CULT_MS = 300_000L;

	public record Forge(int slot, String item, long readyAt, boolean ready, boolean empty, boolean locked) {
	}

	private static final Map<String, Long> powders = new LinkedHashMap<>();
	private static final List<Forge> forges = new ArrayList<>();
	private static String skyMall = "";
	private static long skyMallDay = -1;

	private static final Pattern FUEL = Pattern.compile("^Fuel:\\s*([\\d,]+)\\s*/\\s*([\\d,.]+)\\s*([kK])?");
	private static long fuel = -1;
	private static long fuelMax = -1;

	private MiningInfo() {
	}

	public static void tick(Minecraft client) {
		if (client.player == null) {
			fuel = -1;
			return;
		}
		if (client.player.tickCount % 5 == 0) {
			if (StrayConfig.get().fuelOn()) {
				readFuel(client.player.getMainHandItem());
			} else {
				fuel = -1;
			}
		}
		if (client.player.tickCount % 20 == 0 && readsTab(StrayConfig.get()) && MiningTracker.inMiningIsland()) {
			readTab(client);
		}
	}

	private static boolean readsTab(StrayConfig config) {
		return config.miningHudOn() || config.powdersOn() || config.powderHudOn();
	}

	/** A drill's lore has "Fuel: 2,980/3,000" (the max is sometimes written as "3k"). */
	private static void readFuel(net.minecraft.world.item.ItemStack stack) {
		fuel = -1;
		if (stack.isEmpty()) {
			return;
		}
		net.minecraft.world.item.component.ItemLore lore = stack.get(net.minecraft.core.component.DataComponents.LORE);
		if (lore == null) {
			return;
		}
		for (net.minecraft.network.chat.Component line : lore.lines()) {
			Matcher m = FUEL.matcher(dev.stray.client.util.Text.strip(line.getString()).trim());
			if (!m.find()) {
				continue;
			}
			try {
				long have = Long.parseLong(m.group(1).replace(",", ""));
				double max = Double.parseDouble(m.group(2).replace(",", ""));
				if (m.group(3) != null) {
					max *= 1000;
				}
				if (max > 0) {
					fuel = have;
					fuelMax = Math.round(max);
				}
			} catch (NumberFormatException ignored) {
			}
			return;
		}
	}

	/** Fuel in the held drill, or -1 when not holding one. */
	public static long fuel() {
		return fuel;
	}

	public static long fuelMax() {
		return fuelMax;
	}

	private static void readTab(Minecraft client) {
		List<String> lines = PestCooldown.tabLines(client);
		Map<String, Long> foundPowders = new LinkedHashMap<>();
		List<Forge> foundForges = new ArrayList<>();
		boolean inForges = false;
		long now = System.currentTimeMillis();
		for (String line : lines) {
			String lower = line.toLowerCase(Locale.ROOT);
			Matcher powder = POWDER.matcher(line);
			if (powder.find()) {
				try {
					foundPowders.put(powder.group(1), Long.parseLong(powder.group(2).replace(",", "")));
				} catch (NumberFormatException ignored) {
				}
			}
			if (lower.startsWith("forges")) {
				inForges = true;
				continue;
			}
			if (!inForges) {
				continue;
			}
			Matcher forge = FORGE.matcher(line);
			if (!forge.matches()) {
				if (!line.isBlank()) {
					inForges = false;
				}
				continue;
			}
			int slot = Integer.parseInt(forge.group(1));
			String rest = forge.group(2).trim();
			String upper = rest.toUpperCase(Locale.ROOT);
			if (upper.contains("LOCKED")) {
				foundForges.add(new Forge(slot, "", 0L, false, false, true));
			} else if (upper.contains("EMPTY")) {
				foundForges.add(new Forge(slot, "", 0L, false, true, false));
			} else {
				int colon = rest.lastIndexOf(':');
				String item = colon > 0 ? rest.substring(0, colon).trim() : rest;
				String time = colon > 0 ? rest.substring(colon + 1).trim() : "";
				boolean ready = time.toLowerCase(Locale.ROOT).contains("ready");
				long left = ready ? 0L : durationMs(time);
				foundForges.add(new Forge(slot, item, readyAt(slot, item, time, now, left), ready || left == 0L && !time.isEmpty(), false, false));
			}
		}
		synchronized (MiningInfo.class) {
			if (!foundPowders.isEmpty()) {
				powders.clear();
				powders.putAll(foundPowders);
				if (StrayConfig.get().powderHudOn()) {
					PowderProgress.onTab(foundPowders);
				}
			}
			if (!foundForges.isEmpty()) {
				forges.clear();
				forges.addAll(foundForges);
			}
		}
	}

	private static long durationMs(String text) {
		Matcher m = DURATION.matcher(text.trim());
		if (!m.find() || m.group().isBlank()) {
			return 0L;
		}
		long s = 0;
		long[] unit = {86400, 3600, 60, 1};
		for (int i = 0; i < 4; i++) {
			if (m.group(i + 1) != null) {
				s += Long.parseLong(m.group(i + 1)) * unit[i];
			}
		}
		return s * 1000L;
	}

	/** "New buff: Gain +15% more Powder while mining." */
	public static void onChat(String plain) {
		if (plain == null) {
			return;
		}
		Matcher m = SKY_MALL.matcher(plain.trim());
		if (m.matches()) {
			skyMall = m.group(1).trim();
			skyMallDay = skyblockDay(System.currentTimeMillis());
		}
	}

	// ------------------------------------------------------------------ reads for the HUD

	public static synchronized Map<String, Long> powders() {
		return Map.copyOf(powders);
	}

	public static synchronized List<Forge> forges() {
		return List.copyOf(forges);
	}

	/** Today's buff and when it ends, or "" when not seen since the SkyBlock day began. */
	public static String skyMall() {
		long now = System.currentTimeMillis();
		if (skyMall.isEmpty() || skyblockDay(now) != skyMallDay) {
			return "";
		}
		return skyMall;
	}

	public static long skyMallEndsIn() {
		long now = System.currentTimeMillis();
		return DAY_MS - Math.floorMod(now - YEAR_0, DAY_MS);
	}

	/** Millis until the next Star Cult; negative while one is on (minus the time it has left). */
	public static long starCult() {
		long now = System.currentTimeMillis();
		long monthStart = YEAR_0 + Math.floorDiv(now - YEAR_0, MONTH_MS) * MONTH_MS;
		for (int day : new int[]{7, 14, 21, 28}) {
			long start = monthStart + (day - 1) * DAY_MS;
			if (now < start) {
				return start - now;
			}
			if (now < start + CULT_MS) {
				return -(start + CULT_MS - now);
			}
		}
		return monthStart + MONTH_MS + 6 * DAY_MS - now;
	}

	private static long skyblockDay(long time) {
		return Math.floorDiv(time - YEAR_0, DAY_MS);
	}

	/**
	 * The tab list only shows coarse times ("2h 3m"), so the real finish time is somewhere in
	 * [left, left + one unit). Keep the finish time we already have while the tab agrees with it,
	 * so the timer counts down in real time, and only move it when the tab rules it out.
	 */
	private static long readyAt(int slot, String item, String time, long now, long left) {
		long previous = 0L;
		synchronized (MiningInfo.class) {
			for (Forge forge : forges) {
				if (forge.slot() == slot && forge.item().equals(item) && !forge.empty() && !forge.locked()) {
					previous = forge.readyAt();
				}
			}
		}
		if (left <= 0L) {
			return now;
		}
		long unit = unitMs(time);
		if (previous <= 0L) {
			return now + left + unit / 2; // middle of what the tab allows
		}
		long remain = previous - now;
		if (remain < left) {
			return now + left; // tab says later than we thought
		}
		if (remain >= left + unit) {
			return now + left + unit - 1000L; // tab says sooner
		}
		return previous;
	}

	/** Smallest unit the tab's time shows (1s, 1m, 1h or 1d). */
	private static long unitMs(String time) {
		String lower = time.toLowerCase(Locale.ROOT);
		if (lower.matches(".*\\d+\\s*s\\b.*")) {
			return 1000L;
		}
		if (lower.matches(".*\\d+\\s*m\\b.*")) {
			return 60_000L;
		}
		if (lower.matches(".*\\d+\\s*h\\b.*")) {
			return 3_600_000L;
		}
		if (lower.matches(".*\\d+\\s*d\\b.*")) {
			return 86_400_000L;
		}
		return 1000L;
	}

	public static String time(long ms) {
		long s = Math.max(0L, ms) / 1000L;
		long d = s / 86400;
		long h = s / 3600 % 24;
		long m = s / 60 % 60;
		if (d > 0) {
			return d + "d " + h + "h";
		}
		if (h > 0) {
			return h + "h " + m + "m";
		}
		return m > 0 ? m + "m " + s % 60 + "s" : s % 60 + "s";
	}
}
