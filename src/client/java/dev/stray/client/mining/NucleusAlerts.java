package dev.stray.client.mining;

import dev.stray.client.config.StrayConfig;
import dev.stray.client.hud.StrayTitle;
import dev.stray.client.item.ItemIds;
import dev.stray.client.location.SkyblockLocation;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Title + sound when an Automaton part or a Divan scavenged tool lands in
 * your inventory, and a louder one when you hold the full set. Works off
 * inventory counts so it fires for chests, drops, and trades alike.
 */
public final class NucleusAlerts {
	private static final Map<String, String> PARTS = new LinkedHashMap<>();
	private static final Map<String, String> TOOLS = new LinkedHashMap<>();

	static {
		PARTS.put("CONTROL_SWITCH", "Control Switch");
		PARTS.put("ELECTRON_TRANSMITTER", "Electron Transmitter");
		PARTS.put("FTX_3070", "FTX 3070");
		PARTS.put("ROBOTRON_REFLECTOR", "Robotron Reflector");
		PARTS.put("SUPERLITE_MOTOR", "Superlite Motor");
		PARTS.put("SYNTHETIC_HEART", "Synthetic Heart");
		TOOLS.put("DWARVEN_LAPIS_SWORD", "Lapis Sword");
		TOOLS.put("DWARVEN_DIAMOND_AXE", "Diamond Axe");
		TOOLS.put("DWARVEN_EMERALD_HAMMER", "Emerald Hammer");
		TOOLS.put("DWARVEN_GOLD_HAMMER", "Gold Hammer");
	}

	private static Map<String, Integer> lastCounts = Map.of();
	private static boolean primed;
	private static boolean allPartsShown;
	private static boolean allToolsShown;
	private static int settle;

	private NucleusAlerts() {
	}

	public static void tick(Minecraft client) {
		StrayConfig config = StrayConfig.get();
		if (!config.nucleusAlertParts && !config.nucleusAlertTools
			|| client.player == null || client.level == null || !SkyblockLocation.inSkyblock) {
			primed = false;
			return;
		}
		if (client.player.tickCount % 4 != 0) {
			return;
		}
		Map<String, Integer> counts = count(client.player);
		if (!primed) {
			// First pass after joining: remember what we have, do not alert.
			primed = true;
			settle = 10;
			allPartsShown = complete(counts, PARTS);
			allToolsShown = complete(counts, TOOLS);
		} else if (settle > 0) {
			settle--;
		} else {
			if (config.nucleusAlertParts) {
				allPartsShown = check(client, counts, PARTS, allPartsShown, 0x55FFFF,
					"ROBOT PART", "ALL ROBOT PARTS", "Professor Robot is waiting");
			}
			if (config.nucleusAlertTools) {
				allToolsShown = check(client, counts, TOOLS, allToolsShown, 0x55FF55,
					"SCAVENGED", "ALL TOOLS", "Take them to the Keepers");
			}
		}
		lastCounts = counts;
	}

	public static void reset() {
		primed = false;
		lastCounts = Map.of();
		allPartsShown = false;
		allToolsShown = false;
	}

	/** Alerts for each item gained and for a set just completed. Returns whether the set is complete. */
	private static boolean check(Minecraft client, Map<String, Integer> counts, Map<String, String> set, boolean wasComplete,
			int color, String heading, String allHeading, String allText) {
		for (Map.Entry<String, String> entry : set.entrySet()) {
			if (counts.getOrDefault(entry.getKey(), 0) > lastCounts.getOrDefault(entry.getKey(), 0)) {
				title(heading, entry.getValue().toUpperCase(Locale.ROOT), color);
				client.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_PLING.value(), 1.4f, 1.0f));
			}
		}
		boolean all = complete(counts, set);
		if (all && !wasComplete) {
			title(allHeading, allText, color);
			client.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.PLAYER_LEVELUP, 1.0f, 1.0f));
		}
		return all;
	}

	private static boolean complete(Map<String, Integer> counts, Map<String, String> set) {
		// Counts are never 0
		return counts.keySet().containsAll(set.keySet());
	}

	/** Whether all of Divan's scavenged tools are in the inventory. */
	static boolean hasAllTools(LocalPlayer player) {
		return complete(count(player), TOOLS);
	}

	private static Map<String, Integer> count(LocalPlayer player) {
		Map<String, Integer> out = new HashMap<>();
		Inventory inventory = player.getInventory();
		int size = inventory.getContainerSize();
		for (int i = 0; i < size; i++) {
			ItemStack stack = inventory.getItem(i);
			String id = ItemIds.skyblockId(stack);
			if (PARTS.containsKey(id) || TOOLS.containsKey(id)) {
				out.merge(id, stack.getCount(), Integer::sum);
			}
		}
		return out;
	}

	private static void title(String main, String sub, int color) {
		StrayTitle.show(Component.literal(main).withColor(color), Component.literal(sub), 60 * 50);
	}
}
