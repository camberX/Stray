package dev.stray.client.dungeon.autoleap;

import dev.stray.client.config.StrayConfig;
import dev.stray.client.dungeon.DevMode;
import dev.stray.client.item.ItemIds;
import dev.stray.client.location.SkyblockLocation;
import dev.stray.client.net.SlotGuard;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;

import java.util.Set;

/**
 * Auto Crit (full edition), M7 P2 only: when you let go of a drawn Death Bow,
 * swaps to a wither blade in your hotbar, then one tick later equips your Monster Hunter wardrobe set (or loadout).
 */
public final class AutoCrit {
	private static final String DEATH_BOW = "DEATH_BOW";
	private static final Set<String> WITHER_BLADES = Set.of("HYPERION", "ASTRAEA", "SCYLLA", "VALKYRIE", "NECRON_BLADE");
	/** Give up on the blade swap if a menu or another swap blocks it this long. */
	private static final int SWAP_CAP = 40;

	/** The Death Bow was being drawn at the last tick start. */
	private static boolean drawing;
	/** 0 = blade swap pending (retried while blocked), -1 = none. */
	private static int swapIn = -1;
	private static int waited;
	/** The blade went on last tick: the armor command goes out this tick. */
	private static boolean armorNext;
	/** No-delay mode: a drawn Death Bow is being let go right now. */
	private static boolean releasing;
	private static ClientLevel lastLevel;

	private AutoCrit() {
	}

	/** handleKeybinds HEAD (tick start, before vanilla reads the hotbar keys and use key). */
	public static void beforeKeybinds(Minecraft client) {
		LocalPlayer player = client.player;
		if (client.level != lastLevel) {
			lastLevel = client.level;
			reset();
		}
		if (player == null || !StrayConfig.get().autoCrit || !active()) {
			reset();
			return;
		}
		boolean nowDrawing = player.isUsingItem() && DEATH_BOW.equals(ItemIds.skyblockId(player.getUseItem()));
		// Drawn last tick, not now, still holding it: the use key was let go last tick (the shot).
		if (armorNext) {
			armor(client);
		} else if (drawing && !nowDrawing && DEATH_BOW.equals(ItemIds.skyblockId(player.getMainHandItem()))) {
			released(client, player);
		}
		drawing = nowDrawing;
		if (swapIn == 0) {
			swapBlade(client, player);
		}
	}

	/** releaseUsingItem HEAD: still drawing here. */
	public static void beforeRelease(net.minecraft.world.entity.player.Player player) {
		releasing = StrayConfig.get().autoCrit && StrayConfig.get().autoCritNoDelay && player == Minecraft.getInstance().player
			&& player.isUsingItem() && DEATH_BOW.equals(ItemIds.skyblockId(player.getUseItem())) && active();
	}

	/**
	 * releaseUsingItem RETURN (no-delay mode): the release just went out. The blade slot goes
	 * out right behind it, then the armor command, all before anything else this tick.
	 */
	public static void afterRelease(net.minecraft.client.multiplayer.MultiPlayerGameMode gameMode) {
		if (!releasing) {
			return;
		}
		releasing = false;
		Minecraft client = Minecraft.getInstance();
		LocalPlayer player = client.player;
		if (player == null) {
			return;
		}
		// Seen here: the tick-start check must not fire again for this shot.
		drawing = false;
		swapIn = 0;
		waited = 0;
		swapBlade(client, player);
		((dev.stray.client.mixin.MultiPlayerGameModeInvoker) gameMode).stray$ensureHasSentCarriedItem();
		armor(client);
	}

	private static boolean active() {
		return DevMode.on() || StrayConfig.get().autoCritAnywhere || F7Phase.inF7Boss() && SkyblockLocation.dungeonMaster && F7Phase.inPhase(F7Phase.Phase.P2);
	}

	private static void released(Minecraft client, LocalPlayer player) {
		// The blade now, the armor command at the next tick start.
		swapIn = 0;
		waited = 0;
		swapBlade(client, player);
		armorNext = true;
	}

	/** One tick after the blade: queue the armor job and send its command right away. */
	private static void armor(Minecraft client) {
		armorNext = false;
		StrayConfig config = StrayConfig.get();
		if (config.autoCritMode == 1) {
			if (config.autoCritLoadout > 0) {
				AutoRag.queueLoadout("Auto Crit", config.autoCritLoadout);
			}
		} else if (config.autoCritWardrobe > 0) {
			AutoRag.queueWardrobe("Auto Crit", config.autoCritWardrobe);
		}
		AutoRag.screenStep(client);
	}

	private static void swapBlade(Minecraft client, LocalPlayer player) {
		int slot = bladeSlot(player);
		if (slot < 0) {
			message("§cAuto Crit: no wither blade in your hotbar.");
			swapIn = -1;
			return;
		}
		if (player.getInventory().getSelectedSlot() == slot) {
			swapIn = -1;
			return;
		}
		// A menu is open, or another feature is mid swap: wait (a little).
		if (client.gui.screen() != null || LeapRunner.busy() || !SlotGuard.canSwap()) {
			if (++waited > SWAP_CAP) {
				swapIn = -1;
			}
			return;
		}
		player.getInventory().setSelectedSlot(slot);
		SlotGuard.markSwapped();
		swapIn = -1;
	}

	private static int bladeSlot(LocalPlayer player) {
		for (int i = 0; i < 9; i++) {
			String id = ItemIds.skyblockId(player.getInventory().getItem(i));
			if (id != null && WITHER_BLADES.contains(id)) {
				return i;
			}
		}
		return -1;
	}

	private static void reset() {
		drawing = false;
		swapIn = -1;
		waited = 0;
		armorNext = false;
		releasing = false;
	}

	private static void message(String text) {
		LocalPlayer player = Minecraft.getInstance().player;
		if (player != null) {
			player.sendSystemMessage(Component.literal("§bStray §7» " + text));
		}
	}
}
