package dev.stray.client.mining;

import dev.stray.client.config.StrayConfig;
import dev.stray.client.item.ItemIds;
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
 * ticks after the last). Auto pathfinder: in the Glacite Tunnels, once the pigeon run has claimed,
 * it right-clicks the Gemstone commission to pathfind to it before closing the menu.
 */
public final class Commissions {
	private static final Pattern PERCENT = Pattern.compile("(\\d+(?:\\.\\d+)?)%");
	private static final Pattern COMPLETE_CHAT = Pattern.compile("^(.+?) Commission Complete!.*$");

	private enum Step { IDLE, SWAP, USE, WAIT_MENU, CLAIM, PATHFIND, CLOSE, SWAP_BACK }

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

	public static boolean isMenu(AbstractContainerScreen<?> screen) {
		return screen != null && Text.strip(screen.getTitle().getString()).trim().equals("Commissions");
	}

	static List<String> lore(ItemStack stack) {
		List<String> out = new ArrayList<>();
		ItemLore lore = stack.get(DataComponents.LORE);
		if (lore != null) {
			for (Component line : lore.lines()) {
				out.add(Text.strip(line.getString()).trim());
			}
		}
		return out;
	}

	static boolean completed(ItemStack stack) {
		if (stack.isEmpty()) {
			return false;
		}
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
		StrayConfig config = StrayConfig.get();
		if (!on() || !config.commissionsHighlight || slot.container == Minecraft.getInstance().player.getInventory() || !isMenu(screen)) {
			return;
		}
		if (completed(slot.getItem())) {
			graphics.fill(slot.x, slot.y, slot.x + 16, slot.y + 16, 0x7000E040);
		}
	}

	// ------------------------------------------------------------------ the HUD from the menu

	/** Each commission in the menu: its name (the first lore line the tab list also names, else the first line) and progress. */
	private static void syncHud(AbstractContainerMenu menu) {
		List<MiningTracker.Commission> known = MiningTracker.snapshot().commissions();
		List<MiningTracker.Commission> read = new ArrayList<>();
		int size = menu.slots.size() - 36;
		for (int i = 0; i < size; i++) {
			ItemStack stack = menu.slots.get(i).getItem();
			if (stack.isEmpty()) {
				continue;
			}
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
			if (!done && percent == null) {
				continue;
			}
			String name = null;
			for (String line : lines) {
				for (MiningTracker.Commission commission : known) {
					if (line.equalsIgnoreCase(commission.name())) {
						name = commission.name();
					}
				}
				if (name != null) {
					break;
				}
			}
			if (name == null) {
				for (String line : lines) {
					if (!line.isBlank()) {
						name = line;
						break;
					}
				}
			}
			if (name == null) {
				continue;
			}
			float fraction = done ? 1f : Math.max(0f, Math.min(1f, percent / 100f));
			read.add(new MiningTracker.Commission(name, done ? "Done" : Math.round(percent) + "%", fraction, done));
		}
		if (!read.isEmpty()) {
			MiningTracker.fromMenu(read);
		}
	}

	// ------------------------------------------------------------------ claiming

	/** "<NAME> Commission Complete!": with the pigeon, open the menu and claim. */
	public static void onChat(String plain) {
		if (plain != null && COMPLETE_CHAT.matcher(plain).matches() && MiningTracker.inMiningIsland()) {
			CommissionRates.onCompleted();
		}
		if (autoClaim() && StrayConfig.get().commissionsPigeon && plain != null && COMPLETE_CHAT.matcher(plain).matches()) {
			pending = true;
		}
	}

	private static int pause() {
		return 2 + ThreadLocalRandom.current().nextInt(2);
	}

	private static int pigeonSlot(LocalPlayer player) {
		for (int i = 0; i < 9; i++) {
			if ("ROYAL_PIGEON".equals(ItemIds.skyblockId(player.getInventory().getItem(i)))) {
				return i;
			}
		}
		return -1;
	}

	private static boolean inGlaciteTunnels() {
		String area = dev.stray.client.location.SkyblockLocation.area.toLowerCase(java.util.Locale.ROOT);
		return area.contains("glacite") && !area.contains("mineshaft");
	}

	/** Container slot of the unfinished Gemstone commission (Gemstone Miner / Gemstone Collector), or -1. */
	private static int gemstoneSlot(AbstractContainerMenu menu) {
		int size = menu.slots.size() - 36;
		for (int i = 0; i < size; i++) {
			ItemStack stack = menu.slots.get(i).getItem();
			if (stack.isEmpty() || completed(stack)) {
				continue;
			}
			for (String line : lore(stack)) {
				String lower = line.toLowerCase(java.util.Locale.ROOT);
				if (lower.contains("gemstone") && (lower.contains("miner") || lower.contains("collector"))) {
					return i;
				}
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
		AbstractContainerScreen<?> screen = client.gui.screen() instanceof AbstractContainerScreen<?> s && isMenu(s) ? s : null;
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
				if (!dev.stray.client.net.SlotGuard.canSwap()) {
					return;
				}
				player.getInventory().setSelectedSlot(slot);
				dev.stray.client.net.SlotGuard.markSwapped();
				step = Step.USE;
				wait = pause();
			}
			case USE -> {
				if (client.gui.screen() != null || !"ROYAL_PIGEON".equals(ItemIds.skyblockId(player.getMainHandItem()))) {
					step = previousSlot >= 0 ? Step.SWAP_BACK : Step.IDLE;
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
					step = previousSlot >= 0 ? Step.SWAP_BACK : Step.IDLE;
				}
			}
			case CLAIM -> {
				if (screen == null) {
					step = previousSlot >= 0 ? Step.SWAP_BACK : Step.IDLE;
					return;
				}
				List<Integer> done = completedSlots(screen.getMenu());
				if (done.isEmpty()) {
					if (ownMenu && StrayConfig.get().commissionsPathfinder && inGlaciteTunnels()) {
						step = Step.PATHFIND;
						wait = pause();
						return;
					}
					step = ownMenu && StrayConfig.get().commissionsClose ? Step.CLOSE : previousSlot >= 0 ? Step.SWAP_BACK : Step.IDLE;
					wait = pause();
					return;
				}
				AbstractContainerMenu menu = screen.getMenu();
				client.gameMode.handleContainerInput(menu.containerId, done.get(0), 0, ContainerInput.PICKUP, player);
				// The slot changes once the server answers; wait before looking again.
				wait = pause() + 2;
			}
			case PATHFIND -> {
				if (screen != null) {
					int slot = gemstoneSlot(screen.getMenu());
					if (slot >= 0) {
						// Right-click: Hypixel pathfinds to the commission.
						client.gameMode.handleContainerInput(screen.getMenu().containerId, slot, 1, ContainerInput.PICKUP, player);
					}
				}
				step = StrayConfig.get().commissionsClose ? Step.CLOSE : previousSlot >= 0 ? Step.SWAP_BACK : Step.IDLE;
				wait = pause() + 2;
			}
			case CLOSE -> {
				if (screen != null) {
					player.closeContainer();
				}
				step = previousSlot >= 0 ? Step.SWAP_BACK : Step.IDLE;
				wait = pause();
			}
			case SWAP_BACK -> {
				if (client.gui.screen() != null) {
					return;
				}
				if (!dev.stray.client.net.SlotGuard.canSwap()) {
					return;
				}
				if (previousSlot >= 0 && previousSlot < 9) {
					player.getInventory().setSelectedSlot(previousSlot);
					dev.stray.client.net.SlotGuard.markSwapped();
				}
				previousSlot = -1;
				step = Step.IDLE;
			}
		}
	}
}
