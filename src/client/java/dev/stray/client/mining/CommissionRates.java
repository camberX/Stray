package dev.stray.client.mining;

import dev.stray.client.config.StrayConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Commissions and HOTM XP per hour for the mining HUD, laid out like SBO's tracker (count, rate,
 * playtime that pauses when you stop). A commission counts when its "Commission Complete!" line
 * comes; its HOTM XP counts when it's claimed in the Commissions menu (by you, auto claim or the
 * pigeon), read from the reward in the commission's lore. Playtime only runs while commissions
 * move: after 3 minutes without progress it pauses and those 3 minutes are taken off, as SBO does.
 */
public final class CommissionRates {
	private static final long IDLE_MS = 180_000L;
	private static final Pattern XP = Pattern.compile("(?i)\\+?\\s*([\\d,]+)\\s+(?:HOTM|Heart of the Mountain)\\s+(?:Experience|XP|Exp)");

	private static long count;
	private static long xp;
	private static long playMs;
	private static boolean running;
	private static long lastTickAt;
	private static long lastActivity;
	private static String lastProgress = "";
	/** Completed commissions in the open menu: slot → their HOTM XP reward. */
	private static final Map<Integer, Long> ready = new HashMap<>();
	private static AbstractContainerMenu readyMenu;

	private CommissionRates() {
	}

	public record View(long commissions, long xp, long playMs, boolean paused) {
		public double perHour(long value) {
			return playMs < 60_000L ? Double.NaN : value * 3_600_000.0 / playMs;
		}
	}

	public static View view() {
		return new View(count, xp, playMs, !running);
	}

	public static boolean any() {
		return count > 0 || xp > 0 || running;
	}

	public static void reset() {
		count = 0;
		xp = 0;
		playMs = 0;
		running = false;
		ready.clear();
	}

	private static void active() {
		lastActivity = System.currentTimeMillis();
		if (!running) {
			running = true;
			lastTickAt = lastActivity;
		}
	}

	/** "<NAME> Commission Complete!" */
	public static void onCompleted() {
		count++;
		active();
	}

	public static void tick(Minecraft client) {
		long now = System.currentTimeMillis();
		if (running) {
			playMs += now - lastTickAt;
			lastTickAt = now;
			if (now - lastActivity > IDLE_MS) {
				playMs = Math.max(0L, playMs - IDLE_MS);
				running = false;
			}
		}
		if (client.player == null || !StrayConfig.get().commissionRates) {
			return;
		}
		// Progress moving on the HUD (tab list or titanium) is activity.
		if (client.player.tickCount % 10 == 0 && MiningTracker.inMiningIsland()) {
			StringBuilder key = new StringBuilder();
			for (MiningTracker.Commission commission : MiningTracker.snapshot().commissions()) {
				key.append(commission.name()).append('=').append(commission.progress()).append(';');
			}
			String progress = key.toString();
			if (!progress.equals(lastProgress)) {
				if (!lastProgress.isEmpty() && !progress.isEmpty()) {
					active();
				}
				lastProgress = progress;
			}
		}
		// Claims: a completed commission in the menu that isn't completed any more.
		AbstractContainerScreen<?> screen = client.gui.screen() instanceof AbstractContainerScreen<?> s && Commissions.isMenu(s) ? s : null;
		if (screen == null) {
			ready.clear();
			readyMenu = null;
			return;
		}
		AbstractContainerMenu menu = screen.getMenu();
		if (menu != readyMenu) {
			ready.clear();
			readyMenu = menu;
		}
		int size = menu.slots.size() - 36;
		for (Map.Entry<Integer, Long> entry : Map.copyOf(ready).entrySet()) {
			int slot = entry.getKey();
			if (slot < size && !Commissions.completed(menu.slots.get(slot).getItem())) {
				xp += entry.getValue();
				ready.remove(slot);
				active();
			}
		}
		for (int i = 0; i < size; i++) {
			ItemStack stack = menu.slots.get(i).getItem();
			if (Commissions.completed(stack) && !ready.containsKey(i)) {
				ready.put(i, rewardXp(Commissions.lore(stack)));
			}
		}
	}

	private static long rewardXp(List<String> lore) {
		for (String line : lore) {
			Matcher m = XP.matcher(line);
			if (m.find()) {
				try {
					return Long.parseLong(m.group(1).replace(",", ""));
				} catch (NumberFormatException ignored) {
					return 0L;
				}
			}
		}
		return 0L;
	}

	// ------------------------------------------------------------------ formatting

	public static String number(long value) {
		return String.format(Locale.ROOT, "%,d", value);
	}

	public static String rate(double perHour) {
		if (Double.isNaN(perHour)) {
			return "-/h";
		}
		if (perHour >= 1_000_000) {
			return String.format(Locale.ROOT, "%.2fm/h", perHour / 1_000_000);
		}
		if (perHour >= 10_000) {
			return String.format(Locale.ROOT, "%.1fk/h", perHour / 1_000);
		}
		return String.format(Locale.ROOT, "%,.0f/h", perHour);
	}

	public static String time(long ms) {
		long s = ms / 1000;
		long h = s / 3600;
		long m = s / 60 % 60;
		return h > 0 ? h + "h " + m + "m" : m + "m " + s % 60 + "s";
	}
}
