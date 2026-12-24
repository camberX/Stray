package dev.stray.client.kuudra;

import dev.stray.client.config.StrayConfig;
import dev.stray.client.location.SkyblockLocation;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;

import java.util.Locale;

/**
 * Kuudra run phase, read from Elle's lines in chat (the same lines IQ uses), and the
 * auto /gfs once the ballista is built.
 */
public final class Kuudra {
	public enum Phase { NONE, SUPPLIES, BUILD, EATEN, STUN, DPS, BOSS }

	private static final String ELLE = "[NPC] Elle: ";
	private static final String SUPPLIES = ELLE + "Okay adventurers, I will go and fish up Kuudra!";
	private static final String BUILD = ELLE + "OMG! Great work collecting my supplies!";
	private static final String BUILT = ELLE + "Phew! The Ballista is finally ready!";

	public static Phase phase = Phase.NONE;
	private static ClientLevel runLevel;

	private Kuudra() {
	}

	/** In a Kuudra instance (tab area or scoreboard "Kuudra's Hollow"). */
	public static boolean inKuudra() {
		if (!SkyblockLocation.inSkyblock) {
			return false;
		}
		String area = SkyblockLocation.area == null ? "" : SkyblockLocation.area.toLowerCase(Locale.ROOT);
		String poi = SkyblockLocation.poi == null ? "" : SkyblockLocation.poi.toLowerCase(Locale.ROOT);
		return area.contains("kuudra") || poi.contains("kuudra's hollow");
	}

	/** A new world is a new run. */
	public static void tick(Minecraft client) {
		if (client.level != runLevel) {
			runLevel = client.level;
			phase = Phase.NONE;
		}
	}

	/** {@code plain} is the chat line with formatting stripped. */
	public static void onChat(String plain) {
		if (plain.startsWith(SUPPLIES)) {
			phase = Phase.SUPPLIES;
		} else if (plain.startsWith(BUILD)) {
			phase = Phase.BUILD;
		} else if (plain.startsWith(BUILT)) {
			phase = Phase.EATEN;
			gfs();
		} else if (plain.contains("has been eaten by Kuudra!") && !plain.contains(":")) {
			phase = Phase.STUN;
		} else if (plain.contains("destroyed one of Kuudra's pods!") && !plain.contains(": ")) {
			phase = Phase.DPS;
		}
	}

	private static void gfs() {
		StrayConfig config = StrayConfig.get();
		Minecraft client = Minecraft.getInstance();
		if (!config.kuudraGfs || client.player == null || !inKuudra()) {
			return;
		}
		String command = config.kuudraGfsCommand == null ? "" : config.kuudraGfsCommand.trim();
		if (command.startsWith("/")) {
			command = command.substring(1);
		}
		if (!command.isEmpty()) {
			client.player.connection.sendCommand(command);
		}
	}
}
