package dev.stray.client.farming;

import dev.stray.client.StrayClient;
import dev.stray.client.config.StrayConfig;
import dev.stray.client.farming.GardenPlotsWidget.PestSpot;
import dev.stray.client.util.Chat;
import net.minecraft.client.Minecraft;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Keybind: {@code /plottp} to a plot the pests tab widget lists.
 * Another press while more than one plot is infested goes to the next one.
 */
public final class PestPlotTp {
	private static boolean wasHeld;
	private static int lastPlot = -1;

	private PestPlotTp() {
	}

	public static void syncEdge() {
		wasHeld = held();
	}

	public static void reset() {
		lastPlot = -1;
		wasHeld = held();
	}

	public static void poll(Minecraft client, boolean ignore) {
		boolean down = held();
		if (!ignore && down && !wasHeld && client.gui.screen() == null) {
			go(client);
		}
		wasHeld = down;
	}

	private static boolean held() {
		return StrayClient.menuKeyHeld(StrayConfig.get().pestPlotKey);
	}

	private static void go(Minecraft client) {
		if (client.player == null || !PestCooldown.wherePestsLive()) {
			return;
		}
		List<PestSpot> spots = new ArrayList<>(GardenPlotsWidget.pestSpots(client));
		spots.sort(Comparator.comparingInt((PestSpot spot) -> -spot.count()).thenComparingInt(PestSpot::number));
		if (spots.isEmpty()) {
			client.player.sendSystemMessage(Chat.line("§cNo pest plots"));
			return;
		}
		int index = 0;
		for (int i = 0; i < spots.size(); i++) {
			if (spots.get(i).number() == lastPlot) {
				index = (i + 1) % spots.size();
				break;
			}
		}
		PestSpot pick = spots.get(index);
		lastPlot = pick.number();
		GardenPlots.Plot plot = GardenPlots.PLOTS[pick.slot()];
		String name = plot == null ? "" : plot.name().trim();
		client.player.connection.sendCommand("plottp " + (name.isEmpty() ? pick.number() : name));
	}
}
