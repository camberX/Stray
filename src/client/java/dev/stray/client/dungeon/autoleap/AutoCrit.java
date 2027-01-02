package dev.stray.client.dungeon.autoleap;

import dev.stray.client.config.StrayConfig;
import dev.stray.client.dungeon.DevMode;
import dev.stray.client.dungeon.autoleap.F7Phase.Phase;
import dev.stray.client.item.ItemIds;
import dev.stray.client.location.SkyblockLocation;
import dev.stray.client.mixin.MultiPlayerGameModeInvoker;
import dev.stray.client.net.SlotGuard;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.player.Player;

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
		boolean nowDrawing = drawsBow(player);
		// Drawn last tick, not now, still holding it: the use key was let go last tick (the shot).
		if (armorNext) {
			armor(client);
		} else if (drawing && !nowDrawing && DEATH_BOW.equals(ItemIds.skyblockId(player.getMainHandItem()))) {
			// The blade now, the armor command at the next tick start.
			startSwap(client, player);
			armorNext = true;
		}
		drawing = nowDrawing;
		if (swapIn == 0) {
			swapBlade(client, player);
		}
	}

	private static boolean drawsBow(Player player) {
		return player.isUsingItem() && DEATH_BOW.equals(ItemIds.skyblockId(player.getUseItem()));
	}

	/** releaseUsingItem HEAD: still drawing here. */
	public static void beforeRelease(Player player) {
		releasing = StrayConfig.get().autoCrit && StrayConfig.get().autoCritNoDelay && player == Minecraft.getInstance().player
			&& drawsBow(player) && active();
	}

	/**
	 * releaseUsingItem RETURN (no-delay mode): the release just went out. The blade slot goes
	 * out right behind it, then the armor command, all before anything else this tick.
	 */
	public static void afterRelease(MultiPlayerGameMode gameMode) {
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
		startSwap(client, player);
		((MultiPlayerGameModeInvoker) gameMode).stray$ensureHasSentCarriedItem();
		armor(client);
	}

	private static boolean active() {
		return DevMode.on() || StrayConfig.get().autoCritAnywhere || F7Phase.inF7Boss() && SkyblockLocation.dungeonMaster && F7Phase.inPhase(Phase.P2);
	}

	private static void startSwap(Minecraft client, LocalPlayer player) {
		swapIn = 0;
		waited = 0;
		swapBlade(client, player);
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
		int slot = LeapRunner.hotbarSlot(player, stack -> {
			String id = ItemIds.skyblockId(stack);
			return id != null && WITHER_BLADES.contains(id);
		});
		if (slot < 0) {
			LeapRunner.tell("§cAuto Crit: no wither blade in your hotbar.");
		}
		if (slot < 0 || player.getInventory().getSelectedSlot() == slot) {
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
		LeapRunner.select(player, slot);
		swapIn = -1;
	}

	private static void reset() {
		drawing = false;
		swapIn = -1;
		waited = 0;
		armorNext = false;
		releasing = false;
	}
}
