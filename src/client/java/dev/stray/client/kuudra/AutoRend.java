package dev.stray.client.kuudra;

import dev.stray.client.combat.OdinClicks;
import dev.stray.client.config.StrayConfig;
import dev.stray.client.dungeon.autoleap.AutoRag;
import dev.stray.client.item.ItemIds;
import dev.stray.client.mixin.MultiPlayerGameModeInvoker;
import dev.stray.client.net.ServerTicks;
import dev.stray.client.net.SlotGuard;
import dev.stray.client.util.Chat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * Auto rend (full edition), Kuudra only: you throw the Bonemerang, it does the rest. Right click
 * with the sword, the damage loadout, then the Rend bow and a left click in the same tick, timed
 * to the bone's hit on its way back. Waits are in server ticks, so they stretch with lag.
 */
public final class AutoRend {
	public static final String[] SWORDS = {"Off", "Katana", "Slot 1", "Slot 2", "Slot 3", "Slot 4", "Slot 5", "Slot 6", "Slot 7", "Slot 8", "Slot 9"};
	public static final int MIN_TICKS = 15;
	public static final int MAX_TICKS = 30;
	private static final String BONEMERANG = "BONE_BOOMERANG";
	private static final int SWORD_TICKS = 2;
	/** This long after the planned tick the back hit is over: don't rend any more. */
	private static final int LATE_TICKS = 10;

	private enum Step { IDLE, SWORD, LOADOUT, REND }

	private static Step step = Step.IDLE;
	private static long thrownAt;
	/** The slot that should be selected; another one means you took over. */
	private static int expected;
	private static ClientLevel level;

	private AutoRend() {
	}

	/** startUseItem HEAD: the throw itself is always yours. */
	public static void onUse(Minecraft client) {
		LocalPlayer player = client.player;
		if (!StrayConfig.get().kuudraAutoRend || step != Step.IDLE || player == null || player.isSpectator() || !Kuudra.inKuudra()) {
			return;
		}
		ItemStack held = player.getMainHandItem();
		// A thrown Bonemerang keeps its id but is no bone until it is back.
		if (!held.is(Items.BONE) || !BONEMERANG.equals(ItemIds.skyblockId(held))) {
			return;
		}
		thrownAt = ServerTicks.seen();
		expected = player.getInventory().getSelectedSlot();
		level = client.level;
		step = Step.SWORD;
	}

	/** handleKeybinds HEAD, so clicks made here are handled in this same tick. */
	public static void beforeKeybinds(Minecraft client) {
		if (step == Step.IDLE) {
			return;
		}
		StrayConfig config = StrayConfig.get();
		LocalPlayer player = client.player;
		if (!config.kuudraAutoRend || player == null || client.level != level || player.isSpectator() || !Kuudra.inKuudra()
			|| player.getInventory().getSelectedSlot() != expected) {
			step = Step.IDLE;
			return;
		}
		long passed = ServerTicks.seen() - thrownAt;
		int rendAt = Math.clamp(config.kuudraAutoRendTicks, MIN_TICKS, MAX_TICKS);
		if (passed > rendAt + LATE_TICKS) {
			step = Step.IDLE;
			message(player, "§cAuto rend: too late, the loadout menu took too long.");
			return;
		}
		if (client.gui.screen() != null) {
			return;
		}
		switch (step) {
			case SWORD -> {
				if (passed < SWORD_TICKS) {
					return;
				}
				int slot = swordSlot(player, config.kuudraAutoRendSword);
				if (slot >= 0) {
					if (!select(client, player, slot)) {
						return;
					}
					OdinClicks.rightClick();
				}
				step = Step.LOADOUT;
			}
			case LOADOUT -> {
				if (config.kuudraAutoRendLoadout > 0) {
					AutoRag.queueLoadout("Auto rend", config.kuudraAutoRendLoadout);
				}
				step = Step.REND;
			}
			case REND -> {
				if (passed < rendAt || AutoRag.menuJob()) {
					return;
				}
				int slot = rendSlot(player);
				if (slot < 0) {
					step = Step.IDLE;
					message(player, "§cAuto rend: no bow with Rend in your hotbar.");
					return;
				}
				if (!select(client, player, slot)) {
					return;
				}
				OdinClicks.leftClick();
				step = Step.IDLE;
			}
			default -> {
			}
		}
	}

	/** Selects the slot and tells the server now: a swing in the air doesn't send it by itself. */
	private static boolean select(Minecraft client, LocalPlayer player, int slot) {
		if (player.getInventory().getSelectedSlot() != slot) {
			if (!SlotGuard.canSwap()) {
				return false;
			}
			player.getInventory().setSelectedSlot(slot);
			SlotGuard.markSwapped();
			((MultiPlayerGameModeInvoker) client.gameMode).stray$ensureHasSentCarriedItem();
		}
		expected = slot;
		return true;
	}

	private static int swordSlot(LocalPlayer player, int choice) {
		if (choice >= 2) {
			return Math.min(choice - 2, 8);
		}
		for (int i = 0; choice == 1 && i < 9; i++) {
			String id = ItemIds.skyblockId(player.getInventory().getItem(i));
			if (id != null && id.endsWith("_KATANA")) {
				return i;
			}
		}
		return -1;
	}

	private static int rendSlot(LocalPlayer player) {
		for (int i = 0; i < 9; i++) {
			ItemStack stack = player.getInventory().getItem(i);
			if (stack.is(Items.BOW) && OdinClicks.customData(stack).getCompoundOrEmpty("enchantments").contains("ultimate_rend")) {
				return i;
			}
		}
		return -1;
	}

	private static void message(LocalPlayer player, String text) {
		player.sendSystemMessage(Chat.line(text));
	}
}
