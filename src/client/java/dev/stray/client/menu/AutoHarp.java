package dev.stray.client.menu;

import dev.stray.client.config.StrayConfig;
import dev.stray.client.location.SkyblockLocation;
import dev.stray.client.net.ConnectionPing;
import dev.stray.client.util.Text;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.util.Util;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * Auto Harp, ported from HateFrance's AutoHarp (jcnlk/HateFrance, CC0): plays the song on
 * Melody's Harp or a Personal Harp. The notes (wool) fall down five rows; the quartz row is where
 * they're hit. It learns the song's tempo from how the rows move, works out when each note
 * reaches the bottom, and clicks it early by your ping (median of recent samples) so it lands on
 * time, with a timing offset to nudge it. The keys are clicked with a middle click, like the
 * original. Full edition only.
 */
public final class AutoHarp {
	private static final int HIT_ROW = 4;
	private static final int KEY_COUNT = 7;
	private static final int CHEST_COLUMNS = 9;
	private static final int FIRST_KEY_SLOT = HIT_ROW * CHEST_COLUMNS + 1;
	private static final long NO_DEADLINE = Long.MAX_VALUE;
	private static final long FRAME_BATCH_MS = 8L;
	private static final long FRAME_SETTLE_MS = 125L;
	private static final long MAX_PING_MS = 2000L;
	private static final int SAMPLE_COUNT = 5;
	private static final long MIN_STEP_MS = 35L;
	private static final long MAX_STEP_MS = 800L;
	private static final long PHASE_CORRECTION_MS = 25L;
	private static final long CLICK_MARGIN_MS = 35L;

	private static final RollingMedian PINGS = new RollingMedian(SAMPLE_COUNT);
	private static Song song;

	private static final class Song {
		final ChestMenu menu;
		final Timing timing = new Timing();
		long receivedAt;
		long sampleAt = NO_DEADLINE;

		Song(ChestMenu menu) {
			this.menu = menu;
		}
	}

	private AutoHarp() {
	}

	private static boolean on() {
		return !dev.stray.Edition.LEGIT && StrayConfig.get().autoHarp;
	}

	// ------------------------------------------------------------------ events

	/** The menu's items changed (after vanilla applied them). */
	public static void observe(int containerId) {
		ChestMenu menu = harpMenu();
		if (menu == null || menu.containerId != containerId) {
			return;
		}
		if (song == null || song.menu != menu) {
			song = new Song(menu);
		}
		long now = Util.getMillis();
		if (song.sampleAt == NO_DEADLINE) {
			song.receivedAt = now;
		}
		song.sampleAt = Math.min(song.sampleAt, now + FRAME_BATCH_MS);
		step();
	}

	/** A ping sample came in. */
	public static void onPong() {
		int ping = ConnectionPing.get();
		if (on() && ping >= 1 && ping <= MAX_PING_MS) {
			PINGS.add(ping);
		}
	}

	/** Every frame while a menu is open: read the board when it's due and click notes on time. */
	public static void frame() {
		if (song != null) {
			step();
		}
	}

	public static void reset() {
		PINGS.clear();
		song = null;
	}

	// ------------------------------------------------------------------ playing

	private static void step() {
		Song current = song;
		if (current == null) {
			return;
		}
		if (harpMenu() != current.menu) {
			song = null;
			return;
		}
		long now = Util.getMillis();
		if (now >= current.sampleAt) {
			long deadline = current.receivedAt + FRAME_SETTLE_MS;
			boolean accepted = current.timing.update(readBoard(current.menu), current.receivedAt, now >= deadline);
			current.sampleAt = accepted ? NO_DEADLINE : deadline;
		}
		clickDueNotes(current);
	}

	private static void clickDueNotes(Song current) {
		Long median = PINGS.median(true);
		long ping;
		if (median != null) {
			ping = median;
		} else {
			int sample = ConnectionPing.get();
			ping = sample >= 1 && sample <= MAX_PING_MS ? sample : 0L;
		}
		long offset = StrayConfig.get().autoHarpOffset;
		Minecraft client = Minecraft.getInstance();
		while (true) {
			long now = Util.getMillis();
			Timing.Click click = current.timing.nextClick(now, ping, offset);
			if (click == null || click.atMs > now) {
				return;
			}
			current.timing.markSent(click);
			for (int key = 0; key < KEY_COUNT; key++) {
				if ((click.keys & (1 << key)) != 0 && client.gameMode != null && client.player != null) {
					client.gameMode.handleContainerInput(current.menu.containerId, FIRST_KEY_SLOT + key, 2, ContainerInput.CLONE, client.player);
				}
			}
		}
	}

	/** One bitmask per row: which of the seven keys has a note (wool), the hit row's quartz. */
	private static int[] readBoard(ChestMenu menu) {
		int[] rows = new int[HIT_ROW + 1];
		for (int row = 0; row <= HIT_ROW; row++) {
			int keys = 0;
			for (int key = 0; key < KEY_COUNT; key++) {
				ItemStack item = menu.slots.get(row * CHEST_COLUMNS + key + 1).getItem();
				boolean note = row == HIT_ROW ? item.is(Items.QUARTZ_BLOCK)
					: BuiltInRegistries.ITEM.getKey(item.getItem()).getPath().endsWith("_wool");
				if (note) {
					keys |= 1 << key;
				}
			}
			rows[row] = keys;
		}
		return rows;
	}

	/** The open "Harp - <song>" menu (6 rows), or null. */
	private static ChestMenu harpMenu() {
		Minecraft client = Minecraft.getInstance();
		if (!on() || !SkyblockLocation.inSkyblock || client.gameMode == null || client.player == null) {
			return null;
		}
		if (!(client.gui.screen() instanceof ContainerScreen screen) || screen.getMenu() != client.player.containerMenu) {
			return null;
		}
		ChestMenu menu = screen.getMenu();
		return menu.getRowCount() == 6 && Text.strip(screen.getTitle().getString()).startsWith("Harp - ") ? menu : null;
	}

	// ------------------------------------------------------------------ tempo and timing

	private static final class Timing {
		record Click(int row, int keys, long atMs) {
		}

		private int[] board = new int[HIT_ROW + 1];
		private final int[] played = new int[HIT_ROW + 1];
		private final RollingMedian intervals = new RollingMedian(SAMPLE_COUNT);
		private long lastUpdate;
		private long frameAt;
		private long stepMs;
		private boolean resynced;

		/** A new board: how many rows it moved (1, or the rows the tempo says), or a resync. False: wait. */
		boolean update(int[] next, long atMs, boolean allowResync) {
			if (Arrays.equals(board, next)) {
				return true;
			}
			long elapsed = atMs - lastUpdate;
			long estimatedRows = stepMs == 0L ? 1L : (elapsed + stepMs / 2) / stepMs;
			int rows;
			if (matchesShift(next, 1)) {
				rows = 1;
			} else if (estimatedRows >= 2 && estimatedRows <= HIT_ROW && matchesShift(next, (int) estimatedRows)) {
				rows = (int) estimatedRows;
			} else if (allowResync) {
				rows = 0;
			} else {
				return false;
			}
			resynced = rows == 0;
			if (resynced) {
				Arrays.fill(played, 0);
				played[HIT_ROW] = board[HIT_ROW];
				frameAt = atMs;
			} else {
				advanceClock(atMs, elapsed / rows, rows);
				System.arraycopy(played, 0, played, rows, played.length - rows);
				Arrays.fill(played, 0, rows, 0);
			}
			board = next;
			lastUpdate = atMs;
			return true;
		}

		private boolean matchesShift(int[] next, int rows) {
			for (int i = rows; i <= HIT_ROW; i++) {
				if (next[i] != board[i - rows]) {
					return false;
				}
			}
			return true;
		}

		private void advanceClock(long atMs, long interval, int rows) {
			boolean hadNotes = false;
			for (int i = 0; i < HIT_ROW; i++) {
				hadNotes |= board[i] != 0;
			}
			boolean hadTempo = hadNotes && stepMs > 0;
			if (hadNotes && interval >= MIN_STEP_MS && interval <= MAX_STEP_MS) {
				intervals.add(interval);
				Long median = intervals.median(false);
				if (median != null) {
					stepMs = median;
				}
			}
			long expected = frameAt + stepMs * rows;
			frameAt = hadTempo ? Math.max(expected - PHASE_CORRECTION_MS, Math.min(expected + PHASE_CORRECTION_MS, atMs)) : atMs;
		}

		/** The next notes to click and when, or null when none are due in the current window. */
		Click nextClick(long now, long ping, long offset) {
			long start = frameAt - ping + offset;
			long margin = ping > 0 ? Math.min(stepMs / 2, CLICK_MARGIN_MS + ping / 2) : Math.min(stepMs / 3, CLICK_MARGIN_MS);
			for (int row = HIT_ROW; row >= 0; row--) {
				int keys = board[row] & ~played[row];
				if (keys == 0) {
					continue;
				}
				if (stepMs == 0L || (resynced && row == HIT_ROW)) {
					return row == HIT_ROW ? new Click(row, keys, now) : null;
				}
				long windowStart = start + (HIT_ROW - row) * stepMs;
				if (now < windowStart + stepMs) {
					return new Click(row, keys, windowStart + margin);
				}
			}
			return null;
		}

		void markSent(Click click) {
			played[click.row] |= click.keys;
		}
	}

	private static final class RollingMedian {
		private final int capacity;
		private final ArrayDeque<Long> samples = new ArrayDeque<>();

		RollingMedian(int capacity) {
			this.capacity = capacity;
		}

		void add(long value) {
			if (samples.size() == capacity) {
				samples.removeFirst();
			}
			samples.addLast(value);
		}

		Long median(boolean preferLower) {
			if (samples.isEmpty()) {
				return null;
			}
			List<Long> sorted = new ArrayList<>(samples);
			Collections.sort(sorted);
			int index = preferLower ? (sorted.size() - 1) / 2 : sorted.size() / 2;
			return sorted.get(index);
		}

		void clear() {
			samples.clear();
		}
	}
}
