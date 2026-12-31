package dev.stray.client.mining;

import dev.stray.client.config.StrayConfig;
import dev.stray.client.item.ItemIds;
import dev.stray.client.net.SlotGuard;
import dev.stray.client.util.Text;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Mining commissions: in the Commissions menu, finished commissions are highlighted and every
 * commission's progress is copied to the mining HUD. Auto claim (full edition) clicks the
 * finished ones, 2 to 3 ticks apart; with the Royal Pigeon it also opens the menu itself when a
 * commission completes (swap to the pigeon, use it, claim, close, swap back, each step 2 to 3
 * ticks after the last).
 */
public final class Commissions {
	private static final Pattern PERCENT = Pattern.compile("(\\d+(?:\\.\\d+)?)%");
	private static final Pattern COMPLETE_CHAT = Pattern.compile("^(.+?) Commission Complete!.*$");

	private enum Step { IDLE, SWAP, USE, WAIT_MENU, CLAIM, CLOSE, SWAP_BACK }

	private static Step step = Step.IDLE;
	private static int wait;
	private static int waitedForMenu;
	private static int previousSlot = -1;
	/** This run opened the menu itself (with the pigeon): close it when done. */
	private static boolean ownMenu;
	/** A claim run was asked for (commission completed) and is waiting for a free moment. */
	private static boolean pending;
	private static int lastMenuSync = -1;

	private Commissions() {
	}

	private static boolean on() {
		return StrayConfig.get().commissions;
	}

	private static boolean autoClaim() {
		return !dev.stray.Edition.LEGIT && on() && StrayConfig.get().commissionsAutoClaim;
	}

	private static boolean isMenu(AbstractContainerScreen<?> screen) {
		return Text.strip(screen.getTitle().getString()).trim().equals("Commissions");
	}

	/** The open Commissions menu, null when something else or nothing is open. */
	static AbstractContainerScreen<?> openMenu(Minecraft client) {
		return client.gui.screen() instanceof AbstractContainerScreen<?> screen && isMenu(screen) ? screen : null;
	}

	static List<String> lore(ItemStack stack) {
		List<String> out = new ArrayList<>();
		for (Component line : stack.getOrDefault(DataComponents.LORE, ItemLore.EMPTY).lines()) {
			out.add(Text.strip(line.getString()).trim());
		}
		return out;
	}

	static boolean completed(ItemStack stack) {
		for (String line : lore(stack)) {
			if (line.contains("COMPLETED")) {
				return true;
			}
		}
		return false;
	}

	/** Container slots (not your inventory) holding a finished commission. */
	private static List<Integer> completedSlots(AbstractContainerMenu menu) {
		List<Integer> out = new ArrayList<>();
		int size = menu.slots.size() - 36;
		for (int i = 0; i < size; i++) {
			if (completed(menu.slots.get(i).getItem())) {
				out.add(i);
			}
		}
		return out;
	}

	// ------------------------------------------------------------------ highlight

	public static void drawSlot(AbstractContainerScreen<?> screen, GuiGraphicsExtractor graphics, Slot slot) {
		if (on() && StrayConfig.get().commissionsHighlight
			&& slot.container != Minecraft.getInstance().player.getInventory()
			&& isMenu(screen) && completed(slot.getItem())) {
			graphics.fill(slot.x, slot.y, slot.x + 16, slot.y + 16, 0x7000E040);
		}
	}

	// ------------------------------------------------------------------ the HUD from the menu

	/** Each commission in the menu: its name (the first lore line the tab list also names, else the first line) and progress. */
	private static void syncHud(AbstractContainerMenu menu) {
		List<MiningTracker.Commission> read = new ArrayList<>();
		int size = menu.slots.size() - 36;
		for (int i = 0; i < size; i++) {
			ItemStack stack = menu.slots.get(i).getItem();
			List<String> lines = lore(stack);
			boolean done = completed(stack);
			Float percent = null;
			for (String line : lines) {
				Matcher m = PERCENT.matcher(line);
				if (m.find()) {
					percent = Float.parseFloat(m.group(1));
					break;
				}
			}
			if (done || percent != null) {
				float fraction = done ? 1f : Math.max(0f, Math.min(1f, percent / 100f));
				read.add(new MiningTracker.Commission(name(lines), done ? "Done" : Math.round(percent) + "%", fraction, done));
			}
		}
		if (!read.isEmpty()) {
			MiningTracker.fromMenu(read);
		}
	}

	private static String name(List<String> lines) {
		for (String line : lines) {
			for (MiningTracker.Commission commission : MiningTracker.snapshot().commissions()) {
				if (line.equalsIgnoreCase(commission.name())) {
					return commission.name();
				}
			}
		}
		return Text.firstNonBlank(lines.toArray(String[]::new));
	}

	// ------------------------------------------------------------------ claiming

	/** "<NAME> Commission Complete!": with the pigeon, open the menu and claim. */
	public static void onChat(String plain) {
		if (!COMPLETE_CHAT.matcher(plain).matches()) {
			return;
		}
		if (MiningTracker.inMiningIsland()) {
			CommissionRates.onCompleted();
		}
		if (autoClaim() && StrayConfig.get().commissionsPigeon) {
			pending = true;
		}
	}

	private static int pause() {
		return 2 + ThreadLocalRandom.current().nextInt(2);
	}

	/** The step after a run: back to the slot you held before, if it was another one. */
	private static Step back() {
		return previousSlot >= 0 ? Step.SWAP_BACK : Step.IDLE;
	}

	private static int pigeonSlot(LocalPlayer player) {
		for (int i = 0; i < 9; i++) {
			if ("ROYAL_PIGEON".equals(ItemIds.skyblockId(player.getInventory().getItem(i)))) {
				return i;
			}
		}
		return -1;
	}

	public static void tick(Minecraft client) {
		LocalPlayer player = client.player;
		if (player == null || client.gameMode == null || !on()) {
			step = Step.IDLE;
			return;
		}
		AbstractContainerScreen<?> screen = openMenu(client);
		if (screen != null && StrayConfig.get().commissionsHud && player.tickCount != lastMenuSync && player.tickCount % 5 == 0) {
			lastMenuSync = player.tickCount;
			syncHud(screen.getMenu());
		}
		if (!autoClaim()) {
			step = Step.IDLE;
			return;
		}
		if (wait > 0) {
			wait--;
			return;
		}
		switch (step) {
			case IDLE -> {
				if (screen != null && !completedSlots(screen.getMenu()).isEmpty()) {
					// You opened the menu: claim what's done.
					ownMenu = false;
					previousSlot = -1;
					step = Step.CLAIM;
					wait = pause();
				} else if (pending && client.gui.screen() == null && MiningTracker.inMiningIsland()) {
					pending = false;
					int slot = pigeonSlot(player);
					if (slot < 0) {
						return;
					}
					int selected = player.getInventory().getSelectedSlot();
					previousSlot = slot == selected ? -1 : selected;
					ownMenu = true;
					step = slot == selected ? Step.USE : Step.SWAP;
				}
			}
			case SWAP -> {
				int slot = pigeonSlot(player);
				if (slot < 0) {
					step = Step.IDLE;
					return;
				}
				if (!SlotGuard.canSwap()) {
					return;
				}
				player.getInventory().setSelectedSlot(slot);
				SlotGuard.markSwapped();
				step = Step.USE;
				wait = pause();
			}
			case USE -> {
				if (client.gui.screen() != null || !"ROYAL_PIGEON".equals(ItemIds.skyblockId(player.getMainHandItem()))) {
					step = back();
					return;
				}
				client.gameMode.useItem(player, InteractionHand.MAIN_HAND);
				step = Step.WAIT_MENU;
				waitedForMenu = 0;
			}
			case WAIT_MENU -> {
				if (screen != null) {
					step = Step.CLAIM;
					wait = pause();
				} else if (++waitedForMenu > 60) {
					step = back();
				}
			}
			case CLAIM -> {
				if (screen == null) {
					step = back();
					return;
				}
				List<Integer> done = completedSlots(screen.getMenu());
				if (done.isEmpty()) {
					step = ownMenu && StrayConfig.get().commissionsClose ? Step.CLOSE : back();
					wait = pause();
					return;
				}
				AbstractContainerMenu menu = screen.getMenu();
				client.gameMode.handleContainerInput(menu.containerId, done.get(0), 0, ContainerInput.PICKUP, player);
				// The slot changes once the server answers; wait before looking again.
				wait = pause() + 2;
			}
			case CLOSE -> {
				if (screen != null) {
					player.closeContainer();
				}
				step = back();
				wait = pause();
			}
			case SWAP_BACK -> {
				if (client.gui.screen() != null || !SlotGuard.canSwap()) {
					return;
				}
				player.getInventory().setSelectedSlot(previousSlot);
				SlotGuard.markSwapped();
				previousSlot = -1;
				step = Step.IDLE;
			}
		}
	}
}
