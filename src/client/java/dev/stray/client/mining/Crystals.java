package dev.stray.client.mining;

import dev.stray.client.location.SkyblockLocation;
import dev.stray.client.util.TabList;
import dev.stray.client.util.Text;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.PlayerInfo;

import java.util.Arrays;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Your five Crystal Hollows crystals: not found, found or placed in the Crystal Nucleus. Read
 * from the tab list's Crystals widget ("Jade: ✔ Found"), and updated straight away from chat
 * ("✦ CRYSTAL FOUND (1/5)" then the crystal's name; "You placed the Sapphire Crystal!").
 */
public final class Crystals {
	public enum State { MISSING, FOUND, PLACED }

	public static final String[] NAMES = {"Jade", "Amber", "Amethyst", "Sapphire", "Topaz"};
	private static final String NAME = "(Jade|Amber|Amethyst|Sapphire|Topaz)";
	private static final Pattern TAB_LINE = Pattern.compile("^" + NAME + ":\\s*(.*)$");
	private static final Pattern FOUND_CHAT = Pattern.compile("^✦ CRYSTAL FOUND \\(\\d/5\\)$");
	private static final Pattern NAME_LINE = Pattern.compile("^" + NAME + " Crystal$");
	private static final Pattern PLACED_CHAT = Pattern.compile("^✦ You placed the " + NAME + " Crystal!$");

	private static final Pattern RECLAIM_CHAT = Pattern.compile("^✦ You reclaimed the " + NAME + " Crystal!$");
	private static final Pattern NOT_PLACED_CHAT = Pattern.compile("^.*: You haven't placed the " + NAME + " Crystal yet!$");
	private static final Pattern ALREADY_PLACED_CHAT = Pattern.compile("^.*: You have already placed the " + NAME + " Crystal!$");

	private static final State[] STATES = {State.MISSING, State.MISSING, State.MISSING, State.MISSING, State.MISSING};
	private static boolean known;
	/** Ticks left in which a crystal name line belongs to "CRYSTAL FOUND". */
	private static int foundWindow;

	private Crystals() {
	}

	public static State state(int index) {
		return STATES[index];
	}

	/** Whether anything has been read yet (from the tab list or chat). */
	public static boolean known() {
		return known;
	}

	public static void tick(Minecraft client) {
		if (foundWindow > 0) {
			foundWindow--;
		}
		if (client.player == null || client.player.tickCount % 20 != 0
			|| !SkyblockLocation.inCrystalHollows()) {
			return;
		}
		for (PlayerInfo info : client.player.connection.getListedOnlinePlayers()) {
			String line = Text.strip(TabList.displayName(info).getString()).trim();
			Matcher m = TAB_LINE.matcher(line);
			if (m.matches()) {
				String status = m.group(2).toLowerCase(Locale.ROOT);
				// "✔ Placed", "✖ Not Placed" (found, not placed yet), "✔ Found", "✖ Not Found".
				set(m.group(1), status.contains("not placed") ? State.FOUND
					: status.contains("placed") ? State.PLACED
					: status.contains("found") && !status.contains("not") ? State.FOUND : State.MISSING);
			}
		}
	}

	public static void onChat(String text) {
		if (FOUND_CHAT.matcher(text).matches()) {
			foundWindow = 5;
			return;
		}
		if (foundWindow > 0 && read(NAME_LINE, text, State.FOUND)) {
			foundWindow = 0;
			return;
		}
		if (!read(PLACED_CHAT, text, State.PLACED) && !read(ALREADY_PLACED_CHAT, text, State.PLACED)
			&& !read(RECLAIM_CHAT, text, State.FOUND)) {
			read(NOT_PLACED_CHAT, text, State.FOUND);
		}
	}

	/** Sets the crystal the line names when it matches. */
	private static boolean read(Pattern pattern, String text, State state) {
		Matcher m = pattern.matcher(text);
		if (!m.matches()) {
			return false;
		}
		set(m.group(1), state);
		return true;
	}

	private static void set(String name, State state) {
		STATES[Arrays.asList(NAMES).indexOf(name)] = state;
		known = true;
	}
}
