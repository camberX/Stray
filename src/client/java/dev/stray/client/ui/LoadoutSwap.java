package dev.stray.client.ui;

import com.mojang.blaze3d.platform.InputConstants;
import dev.stray.client.StrayClient;
import dev.stray.client.combat.OdinClicks;
import dev.stray.client.config.StrayConfig;
import dev.stray.client.dungeon.autoleap.AutoRag;
import dev.stray.client.farming.FarmKeys;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import dev.stray.client.input.MouseButtons;

import java.util.List;
import java.util.stream.IntStream;
import java.util.stream.Stream;

/**
 * Toggles between two loadout slots, or three when TriSwap is on, without showing the loadouts menu.
 * With farm keys on, breaking and movement are released for the click and
 * pressed again on the next tick, from {@code handleKeybinds} before movement
 * so the click is not sent after the position packet.
 */
public final class LoadoutSwap {
	private static final int WAIT_TICKS = 40;
	private static boolean wasHeld;
	private static boolean releaseAttack;
	private static KeyMapping[] released = {};
	private static Phase phase = Phase.IDLE;
	private static int waited;
	private static int queued = -1;

	private enum Phase {
		IDLE,
		HELD,
		RELEASED,
		RESTORE
	}

	private LoadoutSwap() {
	}

	public static void syncEdge() {
		wasHeld = held();
	}

	public static void cancelQueue() {
		if (phase == Phase.IDLE) {
			queued = -1;
		}
	}

	/** Equip one configured loadout. The click starts on the next keybind pass. */
	public static boolean queue(int index) {
		if (index < 0 || index >= StrayConfig.LOADOUTS_PER_PAGE || phase != Phase.IDLE || queued >= 0) {
			return false;
		}
		queued = index;
		return true;
	}

	/**
	 * Runs at the start of the client tick, including while a screen is open.
	 * {@code handleKeybinds} does not run then, so the click has to happen here,
	 * still before this tick's movement packet.
	 */
	public static void onStart(Minecraft client) {
		if (phase != Phase.HELD) {
			return;
		}
		suppress(client);
		if (LoadoutsScreen.clickSilentNow(client)) {
			phase = Phase.RELEASED;
			return;
		}
		if (++waited > WAIT_TICKS) {
			LoadoutsScreen.cancelSilent();
			phase = Phase.RELEASED;
		}
	}

	/**
	 * Runs at the start of {@code handleKeybinds}, before this tick's attack
	 * and movement packets. Skipped while a screen is open.
	 */
	public static void preKeybinds(Minecraft client) {
		switch (phase) {
			case RESTORE -> {
				restore(client);
				phase = Phase.IDLE;
			}
			case RELEASED -> {
				suppress(client);
				phase = Phase.RESTORE;
			}
			case HELD -> suppress(client);
			case IDLE -> startPressedOrQueued(client);
		}
	}

	private static void startPressedOrQueued(Minecraft client) {
		boolean down = held();
		boolean press = down && !wasHeld;
		wasHeld = down;
		if (client.gui.screen() != null || client.player == null) {
			return;
		}
		if (queued >= 0) {
			if (!AutoRag.menuJob()) {
				int index = queued;
				queued = -1;
				start(client, index);
			}
			return;
		}
		int next = press && StrayConfig.get().loadoutsEnabled ? nextSlot() : -1;
		if (next >= 0) {
			start(client, next);
		}
	}

	/** Keeps the released keys up after farm keys relatch attack. */
	public static void afterFarmKeys(Minecraft client) {
		if (phase == Phase.HELD || phase == Phase.RELEASED) {
			suppress(client);
		}
	}

	/** A hidden loadout swap is running. */
	public static boolean busy() {
		return phase != Phase.IDLE;
	}

	private static void start(Minecraft client, int index) {
		LoadoutsScreen.armHidden(index);
		boolean farming = FarmKeys.enabled();
		releaseAttack = farming && (FarmKeys.breaking() || client.options.keyAttack.isDown());
		released = farming ? heldMoveKeys(client.options) : new KeyMapping[0];
		LoadoutsCommands.openHidden();
		suppress(client);
		waited = 0;
		phase = Phase.HELD;
	}

	private static int nextSlot() {
		StrayConfig config = StrayConfig.get();
		if (!OdinClicks.bound(OdinClicks.parseKey(config.loadoutSwapKey))) {
			return -1;
		}
		List<Integer> cycle = cycle(config);
		int current = LoadoutsScreen.selectedIndex();
		int next;
		if (!config.loadoutSwapTri) {
			int first = cycle.getFirst();
			int second = cycle.getLast();
			if (current == first) {
				next = second;
			} else if (current == second) {
				next = first;
			} else {
				next = config.loadoutSwapNextIsB ? second : first;
			}
			config.loadoutSwapNextIsB = next == first && first != second;
		} else {
			int pos = cycle.indexOf(current);
			int nextPos = pos >= 0 ? (pos + 1) % cycle.size() : Math.floorMod(config.loadoutSwapCursor, cycle.size());
			next = cycle.get(nextPos);
			config.loadoutSwapCursor = (nextPos + 1) % cycle.size();
		}
		config.save();
		return next;
	}

	/** Loadout indexes, in press order, with duplicates dropped. */
	private static List<Integer> cycle(StrayConfig config) {
		int[] slots = {config.loadoutSwapSlotA, config.loadoutSwapSlotB, config.loadoutSwapSlotC};
		return IntStream.of(slots).limit(config.loadoutSwapTri ? 3 : 2)
			.map(slot -> StrayConfig.clampLoadoutSwapSlot(slot) - 1).distinct().boxed().toList();
	}

	private static boolean held() {
		return StrayClient.menuKeyHeld(StrayConfig.get().loadoutSwapKey);
	}

	private static KeyMapping[] heldMoveKeys(Options options) {
		return Stream.of(options.keyUp, options.keyDown, options.keyLeft, options.keyRight, options.keyJump, options.keySprint, options.keyShift)
			.filter(KeyMapping::isDown).toArray(KeyMapping[]::new);
	}

	private static void suppress(Minecraft client) {
		if (releaseAttack) {
			client.options.keyAttack.setDown(false);
		}
		for (KeyMapping key : released) {
			key.setDown(false);
		}
	}

	private static void restore(Minecraft client) {
		if (releaseAttack && (FarmKeys.breaking() || physical(client.options.keyAttack))) {
			client.options.keyAttack.setDown(true);
		}
		for (KeyMapping key : released) {
			if (physical(key)) {
				key.setDown(true);
			}
		}
		released = new KeyMapping[0];
		releaseAttack = false;
	}

	private static boolean physical(KeyMapping mapping) {
		InputConstants.Key key = InputConstants.getKey(mapping.saveString());
		if (key.equals(InputConstants.UNKNOWN)) {
			return false;
		}
		return switch (key.getType()) {
			case KEYBOARD -> InputConstants.isKeyDown(key.getValue());
			case MOUSE -> MouseButtons.down(key.getValue());
			default -> false;
		};
	}
}
