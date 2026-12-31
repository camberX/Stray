package dev.stray.client.farming;

import dev.stray.client.config.StrayConfig;
import dev.stray.client.debug.StrayDebug;
import dev.stray.client.ui.LoadoutSwap;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

import java.util.Locale;
import java.util.concurrent.ThreadLocalRandom;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Pest-farming loadout cycle. Swap B equips when the cooldown reaches the
 * configured seconds left. Without TriSwap, Swap A equips when pests spawn.
 * With TriSwap, Swap C equips 1–2 seconds after the spawn, and Swap A comes
 * back once every pest is dead.
 *
 * <p>Swap B equips when the pest cooldown timer reaches the time typed under
 * Auto loadout, such as {@code 2:48}. Once pests are up, Swap B is skipped.
 *
 * <p>A spawn is the garden chat line ({@code GROSS! A Pest has appeared},
 * {@code YUCK! 4 Pests have spawned}), the scoreboard {@code The Garden} /
 * {@code Plot -} row with {@code xN}, or the pests tab line {@code Plots:}.
 * A pest armor stand within range counts too, with Pest ESP off.
 */
public final class PestLoadoutSwap {
	private enum Phase {
		FARM,
		WAIT_SPAWN,
		DELAY,
		WAIT_CLEAR
	}

	private static final Pattern OFFLINE = Pattern.compile(
		"(?i)^\\w+!\\s+while you were offline,\\s*(?:[\\uE018\\uE07F]\\s*)?pests?\\s+spawned\\b"
	);
	private static final Pattern KILL = Pattern.compile("(?i)^you received\\b.+\\bfor killing an?\\b");
	private static final long CHAT_GRACE_MS = 2_000L;

	private static Phase phase = Phase.FARM;
	private static boolean hold;
	private static long waitSince;
	private static long delayUntil;
	/** Pests still alive. Chat sets this before the scoreboard catches up. */
	private static int wave;
	private static long chatAt;
	private static int board = -1;
	private static boolean near;
	private static boolean up;
	/** Widget cooldown end copied while it is counting. Kept after the widget goes Ready. */
	private static long latchedEndMs;
	private static int latchedLead = -1;
	private static boolean swapWaitTold;
	private static boolean skippedB;
	/** Swap A already equipped for this wave. Stops another click while the pests are still up. */
	private static boolean spawnedA;

	private PestLoadoutSwap() {
	}

	public static void reset() {
		backToFarm();
		hold = false;
		waitSince = 0L;
		delayUntil = 0L;
		wave = 0;
		chatAt = 0L;
		board = -1;
		near = false;
		up = false;
		spawnedA = false;
		LoadoutSwap.cancelQueue();
	}

	public static void onMessage(Component message, boolean overlay) {
		if (overlay || message == null || !StrayConfig.get().pestLoadoutSwap) {
			return;
		}
		String plain = PestCooldown.plain(message);
		Matcher spawn = PestCooldown.SPAWN_CHAT.matcher(plain);
		if (spawn.find()) {
			noteChat(Math.max(1, PestCooldown.digits(spawn.group(1), 1)));
		} else if (OFFLINE.matcher(plain).find()) {
			noteChat(Math.max(wave, 1));
		} else if (wave > 0 && KILL.matcher(plain).find()) {
			wave--;
		}
	}

	public static void tick(Minecraft client) {
		StrayConfig config = StrayConfig.get();
		if (!config.pestCooldownHudEnabled || !config.pestLoadoutSwap || client.player == null) {
			if (phase != Phase.FARM || hold || wave > 0) {
				reset();
			}
			return;
		}
		long now = System.currentTimeMillis();
		sense(client);
		int lead = config.spawnSwapSeconds();
		remember(now, lead, config.loadoutSwapSlotB);
		switch (phase) {
			case FARM -> {
				if (pestsPresent()) {
					if (!config.loadoutSwapTri && spawnedA) {
						return;
					}
					if (!skippedB && StrayDebug.enabled("pest")) {
						StrayDebug.tell("Pests spawned, skipping slot " + StrayConfig.clampLoadoutSwapSlot(config.loadoutSwapSlotB));
					}
					skippedB = true;
					hold = false;
					armSpawn(config, now);
					return;
				}
				skippedB = false;
				spawnedA = false;
				long leftMs = latchedEndMs - now;
				if (latchedEndMs <= 0L || hold && leftMs <= lead * 1000L) {
					return;
				}
				hold = false;
				if (leftMs <= 0L || leftMs > lead * 1000L) {
					swapWaitTold = false;
				} else if (equip(config.loadoutSwapSlotB, StrayConfig.formatPestClock(lead) + " left")) {
					phase = Phase.WAIT_SPAWN;
					waitSince = now;
				}
			}
			case WAIT_SPAWN -> {
				if (pestsPresent()) {
					armSpawn(config, now);
				} else if (now - waitSince > (lead + 20L) * 1000L && equip(config.loadoutSwapSlotA, "no pests")) {
					backToFarm();
				}
			}
			case DELAY, WAIT_CLEAR -> {
				boolean clear = pestsClear();
				if (clear || !config.loadoutSwapTri) {
					if (equip(config.loadoutSwapSlotA, clear ? "pests dead" : "pests spawned")) {
						backToFarm();
						spawnedA |= !config.loadoutSwapTri;
					}
				} else if (phase == Phase.DELAY && now >= delayUntil && equip(config.loadoutSwapSlotC, "pests spawned")) {
					phase = Phase.WAIT_CLEAR;
				}
			}
		}
	}

	/** TriSwap waits, then equips C. Without TriSwap, Swap A equips on the spawn. */
	private static void armSpawn(StrayConfig config, long now) {
		if (config.loadoutSwapTri) {
			delayUntil = now + 1000L + ThreadLocalRandom.current().nextInt(1001);
			phase = Phase.DELAY;
		} else if (equip(config.loadoutSwapSlotA, "pests spawned")) {
			backToFarm();
			spawnedA = true;
		}
	}

	/** Copy the cooldown end while it is counting, and keep it after the widget goes Ready. */
	private static void remember(long now, int lead, int slotB) {
		long end = PestCooldown.endsAt();
		if (end <= 0L) {
			return;
		}
		if (end <= now) {
			if (!hold && latchedEndMs > now) {
				latchedEndMs = end;
				latchedLead = lead;
			}
			return;
		}
		if (hold && end - now <= lead * 1000L) {
			return;
		}
		boolean moved = latchedEndMs <= 0L || end > latchedEndMs + 15_000L || end + 1_000L < latchedEndMs;
		if (!moved && lead == latchedLead) {
			return;
		}
		if (moved) {
			latchedEndMs = end;
		}
		latchedLead = lead;
		if (StrayDebug.enabled("pest")) {
			long due = latchedEndMs - lead * 1000L;
			StrayDebug.tell("Pest swap B " + (due <= now ? "now" : "in " + (due - now + 999L) / 1000L + "s")
				+ " (slot " + StrayConfig.clampLoadoutSwapSlot(slotB) + ", at " + StrayConfig.formatPestClock(lead) + ")");
		}
	}

	private static void backToFarm() {
		hold = true;
		latchedEndMs = 0L;
		latchedLead = -1;
		swapWaitTold = false;
		skippedB = false;
		phase = Phase.FARM;
	}

	/** Queue a loadout and, with debug pest on, say so before the click. */
	private static boolean equip(int configured, String why) {
		int slot = StrayConfig.clampLoadoutSwapSlot(configured);
		boolean queued = LoadoutSwap.queue(slot - 1);
		if (StrayDebug.enabled("pest") && (queued || !swapWaitTold)) {
			swapWaitTold = true;
			StrayDebug.tell((queued ? "Swapping to slot " + slot : "Swap to slot " + slot + " waiting") + " (" + why + ")");
		}
		if (queued) {
			swapWaitTold = false;
		}
		return queued;
	}

	private static void noteChat(int count) {
		wave = Math.max(wave, count);
		chatAt = System.currentTimeMillis();
	}

	private static void sense(Minecraft client) {
		board = PestScoreboard.count(client);
		near = PestEsp.nearby(client);
		int alive = PestCooldown.alive();
		boolean plots = PestCooldown.infested();
		long now = System.currentTimeMillis();
		if (board > 0) {
			wave = board;
		} else if (alive > 0) {
			wave = Math.max(wave, alive);
		} else if (plots || near) {
			wave = Math.max(wave, 1);
		} else if (board == 0 && (chatAt == 0L || now - chatAt > CHAT_GRACE_MS)) {
			wave = 0;
		}
		boolean present = pestsPresent();
		if (StrayDebug.enabled("pest") && present != up) {
			StrayDebug.tell(present ? "Pest spawn (" + via(alive, plots) + ")" : "Pests dead");
		}
		up = present;
	}

	private static String via(int alive, boolean plots) {
		long now = System.currentTimeMillis();
		if (chatAt > 0L && now - chatAt < 3_000L && board <= 0) {
			return "chat " + wave;
		}
		if (board > 0) {
			return "scoreboard " + board;
		}
		if (alive > 0) {
			return "tab alive " + alive;
		}
		if (plots) {
			return "tab plots";
		}
		if (near) {
			return "nearby";
		}
		return "chat " + wave;
	}

	private static boolean pestsPresent() {
		return wave > 0 || board > 0 || PestCooldown.alive() > 0 || PestCooldown.infested() || near;
	}

	private static boolean pestsClear() {
		return !pestsPresent()
			&& (chatAt == 0L || System.currentTimeMillis() - chatAt > CHAT_GRACE_MS)
			&& (board == 0 || PestCooldown.alive() == 0);
	}

	/** Next pest loadout swap while {@code /stray debug pest} is on. */
	public record DebugHud(String title, String timer, boolean soon) {
	}

	public static DebugHud debugHud() {
		if (!StrayDebug.enabled("pest")) {
			return null;
		}
		StrayConfig config = StrayConfig.get();
		if (!config.pestLoadoutSwap) {
			return new DebugHud("Swap", "off", false);
		}
		long now = System.currentTimeMillis();
		long leadMs = config.spawnSwapSeconds() * 1000L;
		boolean tri = config.loadoutSwapTri;
		return switch (phase) {
			case FARM -> {
				boolean present = pestsPresent();
				if (present && (tri || !spawnedA)) {
					yield tri ? hud("C", config.loadoutSwapSlotC, "soon", true) : hud("A", config.loadoutSwapSlotA, "now", true);
				}
				if (present || hold) {
					yield hud("B", config.loadoutSwapSlotB, "hold", false);
				}
				long left = latchedEndMs - leadMs - now;
				yield latchedEndMs <= 0L ? hud("B", config.loadoutSwapSlotB, "—", false) : hud("B", config.loadoutSwapSlotB, clock(left), left <= 2_000L);
			}
			case WAIT_SPAWN -> {
				long left = waitSince + leadMs + 20_000L - now;
				if (left <= 5_000L) {
					yield hud("A", config.loadoutSwapSlotA, clock(left), left <= 2_000L);
				}
				yield tri ? hud("C", config.loadoutSwapSlotC, "spawn", false) : hud("A", config.loadoutSwapSlotA, "spawn", false);
			}
			case DELAY, WAIT_CLEAR -> {
				if (pestsClear()) {
					yield hud("A", config.loadoutSwapSlotA, "now", true);
				}
				long left = delayUntil - now;
				yield phase == Phase.DELAY
					? hud("C", config.loadoutSwapSlotC, clock(left), left <= 2_000L)
					: hud("A", config.loadoutSwapSlotA, wave > 0 ? "x" + wave : "up", false);
			}
		};
	}

	private static DebugHud hud(String swap, int configured, String timer, boolean soon) {
		return new DebugHud("Swap " + swap + " " + StrayConfig.clampLoadoutSwapSlot(configured), timer, soon);
	}

	/** At least a minute is {@code m:ss}. Ten seconds and up is whole seconds. Under that, one decimal. */
	private static String clock(long leftMs) {
		if (leftMs <= 0L) {
			return "now";
		}
		if (leftMs < 10_000L) {
			return String.format(Locale.ROOT, "%.1fs", leftMs / 1000.0);
		}
		long sec = (leftMs + 999L) / 1000L;
		if (sec < 60L) {
			return sec + "s";
		}
		long minutes = sec / 60L;
		long seconds = sec % 60L;
		return minutes + ":" + (seconds < 10L ? "0" : "") + seconds;
	}
}
