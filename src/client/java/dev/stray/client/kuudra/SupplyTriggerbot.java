package dev.stray.client.kuudra;

import dev.stray.client.combat.OdinClicks;
import dev.stray.client.config.StrayConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.monster.Giant;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

import java.util.concurrent.ThreadLocalRandom;

/**
 * Kuudra supplies: when your fishing rod's hook is inside a crate's pull circle, it reels
 * in, then throws the rod out again. Crates and the pull circle follow IQ (Apache-2.0):
 * a crate is held by a giant below y 67, 3.7 blocks from it at the giant's yaw + 130,
 * at y 75; the circle has radius 5 around (crate + 0.5, crate + 1.5).
 */
public final class SupplyTriggerbot {
	private static final double CRATE_OFFSET = 3.7;
	private static final double ANGLE_OFFSET = 130.0;
	private static final double CRATE_Y = 75.0;
	private static final double PULL_RADIUS = 5.0;

	/** Reeled in, waiting to throw again; 0 when not. */
	private static long recastAtMs;
	private static long nextReelMs;

	private SupplyTriggerbot() {
	}

	public static void beforeKeybinds(Minecraft client) {
		StrayConfig config = StrayConfig.get();
		LocalPlayer player = client.player;
		if (!config.kuudraSupplyTriggerbot || player == null || client.level == null) {
			recastAtMs = 0;
			return;
		}
		if (client.gui.screen() != null || player.isSpectator()
			|| Kuudra.phase != Kuudra.Phase.SUPPLIES || !Kuudra.inKuudra() || !holdingRod(player)) {
			recastAtMs = 0;
			return;
		}
		long now = System.currentTimeMillis();
		FishingHook hook = player.fishing;
		if (recastAtMs != 0) {
			if (now >= recastAtMs) {
				recastAtMs = 0;
				if (hook == null) {
					OdinClicks.rightClick();
				}
			}
			return;
		}
		if (hook == null || now < nextReelMs || !inPullCircle(client, hook.position())) {
			return;
		}
		OdinClicks.rightClick();
		long delay = Math.max(50, config.kuudraSupplyRecastDelay);
		recastAtMs = now + delay + ThreadLocalRandom.current().nextLong(0, Math.max(2, delay / 4));
		nextReelMs = recastAtMs + 150;
	}

	private static boolean holdingRod(LocalPlayer player) {
		ItemStack held = player.getMainHandItem();
		return held.is(Items.FISHING_ROD);
	}

	private static boolean inPullCircle(Minecraft client, Vec3 hook) {
		for (Giant giant : client.level.getEntitiesOfClass(Giant.class, client.player.getBoundingBox().inflate(64.0), SupplyTriggerbot::carriesCrate)) {
			double angle = Math.toRadians(giant.getYRot() + ANGLE_OFFSET);
			double crateX = giant.getX() + CRATE_OFFSET * Math.cos(angle);
			double crateZ = giant.getZ() + CRATE_OFFSET * Math.sin(angle);
			double dx = hook.x - (crateX + 0.5);
			double dz = hook.z - (crateZ + 1.5);
			if (dx * dx + dz * dz > PULL_RADIUS * PULL_RADIUS) {
				continue;
			}
			// IQ's vertical window: up to 2 above the circle, down to 4 below the crate's bottom.
			if (hook.y <= CRATE_Y + 2.0 && hook.y >= CRATE_Y - 1.0 - 4.0) {
				return true;
			}
		}
		return false;
	}

	private static boolean carriesCrate(Giant giant) {
		if (giant.getY() >= 67.0) {
			return false;
		}
		ItemStack held = giant.getMainHandItem();
		return held.is(Items.PLAYER_HEAD) || held.is(Items.SKELETON_SKULL) || held.is(Items.WITHER_SKELETON_SKULL)
			|| held.is(Items.ZOMBIE_HEAD) || held.is(Items.CREEPER_HEAD) || held.is(Items.PIGLIN_HEAD) || held.is(Items.DRAGON_HEAD);
	}
}
