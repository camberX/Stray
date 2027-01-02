package dev.stray.client.combat;

import com.mojang.blaze3d.platform.InputConstants;
import dev.stray.client.config.StrayConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.phys.BlockHitResult;

/**
 * OdinClient AutoClicker.kt, translated without changing CPS, jitter, or
 * terminator / whitelist / dungeon-breaker behavior.
 */
public final class AutoClicker {
	private static double nlc;
	private static double nrc;

	private AutoClicker() {
	}

	public static void reset() {
		nlc = 0;
		nrc = 0;
	}

	/** True while the block-breaking hold below is keeping attack pressed. */
	private static boolean holding;

	public static void tick(Minecraft client) {
		boolean wasHolding = holding;
		holding = false;
		tickClicks(client);
		if (wasHolding && !holding) {
			// The hold pressed attack itself, so the real button's release may already have
			// gone by; give attack back the physical button's state.
			OdinClicks.releaseAttack();
		}
	}

	private static void tickClicks(Minecraft client) {
		StrayConfig config = StrayConfig.get();
		LocalPlayer player = client.player;
		if (!config.autoClickerEnabled || client.gui.screen() != null || player == null || player.isUsingItem()
			|| client.gameMode != null && client.gameMode.isDestroying()) {
			return;
		}
		long now = System.currentTimeMillis();

		String item = OdinClicks.itemId(player.getMainHandItem());
		if (config.autoClickerTerminatorOnly) {
			if ("TERMINATOR".equals(item) && client.options.keyUse.isDown() && now >= nrc) {
				nrc = next(now, config.autoClickerCps);
				OdinClicks.leftClick();
			}
			return;
		}
		if (config.autoClickerBlockBreaker && "DUNGEONBREAKER".equals(item)) {
			return;
		}

		String held = OdinClicks.held();
		boolean a = !config.autoClickerWhiteListOnly || config.autoClickerLeftWhitelist.contains(held);
		boolean b = !config.autoClickerWhiteListOnly || config.autoClickerRightWhitelist.contains(held);
		boolean lc = a && config.autoClickerEnableLeftClick && OdinClicks.isPressed(leftKey());
		boolean rc = b && config.autoClickerEnableRightClick && OdinClicks.isPressed(rightKey());

		if (lc && config.autoClickerAllowBreaking && client.hitResult instanceof BlockHitResult hit
			&& !client.level.getBlockState(hit.getBlockPos()).isAir()) {
			OdinClicks.holdAttack();
			holding = true;
			return;
		}

		if (lc && now >= nlc) {
			nlc = next(now, config.autoClickerLeftCps);
			OdinClicks.leftClick();
		}

		if (rc && now >= nrc) {
			nrc = next(now, config.autoClickerRightCps);
			OdinClicks.rightClick();
		}
	}

	/** When the click after one at {@code now} is due. */
	private static double next(long now, float cps) {
		return now + ((1000 / cps) + ((Math.random() - .5) * 60.0));
	}

	/** True while the autoclicker is on and its left click key is held (in game, not in a menu). */
	public static boolean leftHeld() {
		StrayConfig config = StrayConfig.get();
		Minecraft client = Minecraft.getInstance();
		return config.autoClickerEnabled && config.autoClickerEnableLeftClick && !config.autoClickerTerminatorOnly && client.gui.screen() == null
			&& client.player != null && OdinClicks.isPressed(leftKey());
	}

	public static InputConstants.Key leftKey() {
		return OdinClicks.parseKey(StrayConfig.get().autoClickerLeftKey);
	}

	public static InputConstants.Key rightKey() {
		return OdinClicks.parseKey(StrayConfig.get().autoClickerRightKey);
	}
}
