package dev.stray.client.mining;

import dev.stray.client.config.StrayConfig;
import dev.stray.client.location.SkyblockLocation;
import dev.stray.client.slayer.SlayerAlerts;
import dev.stray.client.util.Text;
import net.minecraft.client.Minecraft;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.ArmorStand;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/**
 * Scatha farming: worms (and Scathas) can only spawn again 30 seconds after the last one. Starts
 * the timer when one spawns ("You hear the sound of something approaching..." or its name tag
 * showing up nearby) and shows a title with a sound once you can get the next one.
 */
public final class WormAlert {
	/** Seconds after a spawn before the next worm can spawn. */
	private static final long COOLDOWN_MS = 30_000L;
	private static long spawnedAt;
	private static boolean pending;
	private static final Set<UUID> seen = new HashSet<>();

	private WormAlert() {
	}

	private static boolean on() {
		return StrayConfig.get().wormAlert && SkyblockLocation.inCrystalHollows();
	}

	public static void onChat(String plain) {
		if (plain != null && on() && plain.startsWith("You hear the sound of something approaching")) {
			spawned();
		}
	}

	private static void spawned() {
		long now = System.currentTimeMillis();
		if (pending && now - spawnedAt < COOLDOWN_MS - 5_000L) {
			return; // same spawn seen twice (chat and name tag)
		}
		spawnedAt = now;
		pending = true;
	}

	public static void tick(Minecraft client) {
		if (client.player == null || client.level == null || !on()) {
			pending = false;
			seen.clear();
			return;
		}
		if (client.player.tickCount % 5 == 0) {
			// Fallback for a missed chat line: a new worm / Scatha name tag close by.
			for (Entity entity : client.level.entitiesForRendering()) {
				if (!(entity instanceof ArmorStand) || !entity.hasCustomName() || entity.distanceToSqr(client.player) > 30 * 30) {
					continue;
				}
				String name = Text.strip(entity.getCustomName().getString());
				if (name.startsWith("[Lv") && (name.contains("Worm") || name.contains("Scatha")) && seen.add(entity.getUUID())) {
					if (seen.size() > 1 || client.player.tickCount > 100) {
						spawned();
					}
				}
			}
			if (seen.size() > 200) {
				seen.clear();
			}
		}
		if (pending && System.currentTimeMillis() - spawnedAt >= COOLDOWN_MS) {
			pending = false;
			SlayerAlerts.title("Worm ready!", 0xFFAA00, 40);
			SlayerAlerts.sound(SoundEvents.NOTE_BLOCK_PLING.value(), 2.0f, 1.0f);
		}
	}
}
