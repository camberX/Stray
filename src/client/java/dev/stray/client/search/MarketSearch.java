package dev.stray.client.search;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import dev.stray.client.config.StrayConfig;
import dev.stray.client.location.SkyblockLocation;
import dev.stray.client.mixin.SignEditScreenAccessor;
import dev.stray.client.ui.MarketSearchScreen;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.AbstractSignEditScreen;

import java.util.List;

/** Opens the search window: in place of Hypixel's search sign, or with {@code /stray ah} and {@code /stray bz}. */
public final class MarketSearch {
	public static final int RECENT = 5;

	private static String command;

	private MarketSearch() {
	}

	/** The search window when {@code screen} is the sign of an auction house or bazaar search, else {@code screen}. */
	public static Screen wrap(Screen screen) {
		StrayConfig config = StrayConfig.get();
		if (config == null || !config.marketSearch || !SkyblockLocation.inSkyblock) {
			return screen;
		}
		if (screen instanceof AbstractContainerScreen<?>) {
			Boolean bazaar = market(screen);
			if (bazaar != null) {
				// Loads the prices while you are still looking at the menu.
				MarketIndex.all(bazaar);
			}
			return screen;
		}
		if (!(screen instanceof AbstractSignEditScreen sign)) {
			return screen;
		}
		Boolean bazaar = market(Minecraft.getInstance().gui.screen());
		if (bazaar == null || !searchSign(((SignEditScreenAccessor) sign).stray$messages())) {
			return screen;
		}
		return new MarketSearchScreen(bazaar, sign);
	}

	/** True for the bazaar, false for the auction house, null for anything else. */
	private static Boolean market(Screen screen) {
		if (!(screen instanceof AbstractContainerScreen<?>)) {
			return null;
		}
		String title = screen.getTitle().getString();
		return title.contains("Bazaar") ? Boolean.TRUE : title.contains("Auction") ? Boolean.FALSE : null;
	}

	private static boolean searchSign(String[] lines) {
		return lines.length > 3 && lines[3].trim().equalsIgnoreCase("Enter query");
	}

	/** Runs Hypixel's own search command on the next tick. */
	public static void command(boolean bazaar, String text) {
		command = (bazaar ? "bz " : "ahs ") + text;
	}

	public static void tick(Minecraft client) {
		if (command == null) {
			return;
		}
		if (client.player != null) {
			client.player.connection.sendCommand(command);
		}
		command = null;
	}

	public static List<String> recent(boolean bazaar) {
		StrayConfig config = StrayConfig.get();
		return bazaar ? config.marketRecentBazaar : config.marketRecentAuction;
	}

	public static void remember(boolean bazaar, String name) {
		List<String> recent = recent(bazaar);
		recent.removeIf(name::equalsIgnoreCase);
		recent.addFirst(name);
		while (recent.size() > RECENT) {
			recent.removeLast();
		}
		StrayConfig.get().save();
	}

	public static LiteralArgumentBuilder<FabricClientCommandSource> command(String name, boolean bazaar) {
		return ClientCommands.literal(name).executes(context -> {
			Minecraft client = Minecraft.getInstance();
			client.execute(() -> client.gui.setScreen(new MarketSearchScreen(bazaar, null)));
			return Command.SINGLE_SUCCESS;
		});
	}
}
