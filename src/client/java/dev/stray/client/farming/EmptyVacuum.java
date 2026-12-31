package dev.stray.client.farming;

import com.mojang.blaze3d.platform.InputConstants;
import dev.stray.client.StrayClient;
import dev.stray.client.config.StrayConfig;
import dev.stray.client.mixin.AbstractContainerScreenInvoker;
import net.minecraft.ChatFormatting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ServerboundChatCommandPacket;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.stream.Stream;

/**
 * Keybind: {@code /call Philip} while a farming tool is held, then one click on
 * the hopper minecart named Empty Vacuum Bag once the Pesthunter chest is open.
 * With farm keys on, breaking and movement stay held until that chest opens.
 * They are released for the click and pressed again on the next tick, from
 * {@code handleKeybinds} before movement, same as loadout swap.
 */
public final class EmptyVacuum {
	private static final int WAIT_TICKS = 200;
	private static final String COMMAND = "call Philip";
	private static final String MENU = "Pesthunter";
	private static final String BAG = "Empty Vacuum Bag";
	private static int waiting;
	private static int menuTicks;
	private static boolean wasHeld;
	private static boolean releaseAttack;
	private static KeyMapping[] released = {};
	private static Phase phase = Phase.IDLE;

	private enum Phase {
		IDLE,
		HELD,
		RELEASED,
		RESTORE
	}

	private EmptyVacuum() {
	}

	public static void syncEdge() {
		wasHeld = held();
	}

	public static void reset() {
		waiting = 0;
		menuTicks = 0;
		if (phase != Phase.IDLE) {
			restore(Minecraft.getInstance());
		}
		phase = Phase.IDLE;
		wasHeld = held();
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
			case IDLE -> poll(client, false);
		}
	}

	/** Keeps the released keys up after farm keys relatch attack. */
	public static void afterFarmKeys(Minecraft client) {
		if (phase == Phase.HELD || phase == Phase.RELEASED) {
			suppress(client);
		}
	}

	public static void poll(Minecraft client, boolean ignore) {
		boolean down = held();
		if (phase == Phase.IDLE && !ignore && down && !wasHeld && client.gui.screen() == null) {
			begin(client);
		}
		wasHeld = down;
	}

	/** Runs at tick start, before movement, so the menu click is not post. */
	public static void onStart(Minecraft client) {
		if (phase == Phase.HELD) {
			suppress(client);
		}
		if (waiting <= 0) {
			return;
		}
		waiting--;
		AbstractContainerScreen<?> screen = pesthunterScreen(client);
		boolean done = client.player == null || client.level == null;
		if (!done && screen == null) {
			menuTicks = 0;
		} else if (!done) {
			if (menuTicks == 0) {
				armPause(client.options);
			}
			if (menuTicks < StrayConfig.clamp(StrayConfig.get().emptyVacuumDelay, 1, 10)) {
				menuTicks++;
			} else {
				done = clickBag(screen);
			}
		}
		if (done || waiting <= 0) {
			waiting = 0;
			menuTicks = 0;
			if (phase == Phase.HELD) {
				phase = Phase.RELEASED;
			}
		}
	}

	private static void begin(Minecraft client) {
		if (!FarmingHud.holdingTool(client.player)) {
			return;
		}
		try {
			client.player.connection.send(new ServerboundChatCommandPacket(COMMAND));
		} catch (RuntimeException ignored) {
			try {
				client.player.connection.sendCommand(COMMAND);
			} catch (RuntimeException ignoredToo) {
			}
		}
		waiting = WAIT_TICKS;
		menuTicks = 0;
	}

	/** First tick the Pesthunter chest is open. Keys stay down until then. */
	private static void armPause(Options options) {
		if (phase != Phase.IDLE || !FarmKeys.enabled()) {
			return;
		}
		releaseAttack = FarmKeys.breaking() || options.keyAttack.isDown();
		released = Stream.of(
			options.keyUp,
			options.keyDown,
			options.keyLeft,
			options.keyRight,
			options.keyJump,
			options.keySprint,
			options.keyShift
		).filter(KeyMapping::isDown).toArray(KeyMapping[]::new);
		if (releaseAttack || released.length > 0) {
			suppress(Minecraft.getInstance());
			phase = Phase.HELD;
		}
	}

	private static boolean held() {
		return StrayClient.menuKeyHeld(StrayConfig.get().emptyVacuumKey);
	}

	private static AbstractContainerScreen<?> pesthunterScreen(Minecraft client) {
		return client.gui.screen() instanceof AbstractContainerScreen<?> screen
			&& screen.getMenu() instanceof ChestMenu
			&& MENU.equalsIgnoreCase(plain(screen.getTitle())) ? screen : null;
	}

	private static boolean clickBag(AbstractContainerScreen<?> screen) {
		ChestMenu chest = (ChestMenu) screen.getMenu();
		int size = Math.min(chest.getContainer().getContainerSize(), chest.slots.size());
		for (int i = 0; i < size; i++) {
			Slot slot = chest.getSlot(i);
			ItemStack stack = slot.getItem();
			if (stack.is(Items.HOPPER_MINECART) && BAG.equalsIgnoreCase(plain(stack.getHoverName()))) {
				((AbstractContainerScreenInvoker) screen).stray$slotClicked(slot, slot.index, 0, ContainerInput.PICKUP);
				return true;
			}
		}
		return false;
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
		return FarmKeys.physicalDown(InputConstants.getKey(mapping.saveString()));
	}

	private static String plain(Component text) {
		return ChatFormatting.stripFormatting(text.getString()).trim();
	}
}
