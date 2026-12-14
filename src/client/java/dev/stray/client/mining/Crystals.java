package dev.stray.client.mining;

import dev.stray.client.util.TabList;
import dev.stray.client.util.Text;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.PlayerInfo;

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
	public static final String[] COLORS = {"§a", "§6", "§5", "§b", "§e"};
	private static final Pattern TAB_LINE = Pattern.compile("^(Jade|Amber|Amethyst|Sapphire|Topaz):\\s*(.*)$");
	private static final Pattern FOUND_CHAT = Pattern.compile("^✦ CRYSTAL FOUND \\(\\d/5\\)$");
	private static final Pattern NAME_LINE = Pattern.compile("^(Jade|Amber|Amethyst|Sapphire|Topaz) Crystal$");
	private static final Pattern PLACED_CHAT = Pattern.compile("^✦ You placed the (Jade|Amber|Amethyst|Sapphire|Topaz) Crystal!$");

	private static final Pattern RECLAIM_CHAT = Pattern.compile("^✦ You reclaimed the (Jade|Amber|Amethyst|Sapphire|Topaz) Crystal!$");
	private static final Pattern NOT_PLACED_CHAT = Pattern.compile("^.*: You haven't placed the (Jade|Amber|Amethyst|Sapphire|Topaz) Crystal yet!$");
	private static final Pattern ALREADY_PLACED_CHAT = Pattern.compile("^.*: You have already placed the (Jade|Amber|Amethyst|Sapphire|Topaz) Crystal!$");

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

	public static int have() {
		int n = 0;
		for (State state : STATES) {
			n += state == State.MISSING ? 0 : 1;
		}
		return n;
	}

	public static void tick(Minecraft client) {
		if (foundWindow > 0) {
			foundWindow--;
		}
		if (client.player == null || client.player.tickCount % 20 != 0 || !dev.stray.client.location.SkyblockLocation.inCrystalHollows()) {
			return;
		}
		for (PlayerInfo info : client.player.connection.getListedOnlinePlayers()) {
			String line = Text.strip(TabList.displayName(info).getString()).trim();
			Matcher m = TAB_LINE.matcher(line);
			if (!m.matches()) {
				continue;
			}
			String status = m.group(2).toLowerCase(Locale.ROOT);
			// "✔ Placed", "✖ Not Placed" (found, not placed yet), "✔ Found", "✖ Not Found".
			State state = status.contains("not placed") ? State.FOUND
				: status.contains("placed") ? State.PLACED
				: status.contains("found") && !status.contains("not") ? State.FOUND : State.MISSING;
			set(m.group(1), state);
		}
	}

	public static void onChat(String plain) {
		if (plain == null) {
			return;
		}
		String text = plain.trim();
		if (FOUND_CHAT.matcher(text).matches()) {
			foundWindow = 5;
			return;
		}
		Matcher name = NAME_LINE.matcher(text);
		if (foundWindow > 0 && name.matches()) {
			set(name.group(1), State.FOUND);
			foundWindow = 0;
			return;
		}
		Matcher placed = PLACED_CHAT.matcher(text);
		if (placed.matches()) {
			set(placed.group(1), State.PLACED);
			return;
		}
		Matcher already = ALREADY_PLACED_CHAT.matcher(text);
		if (already.matches()) {
			set(already.group(1), State.PLACED);
			return;
		}
		for (Pattern back : new Pattern[]{RECLAIM_CHAT, NOT_PLACED_CHAT}) {
			Matcher m = back.matcher(text);
			if (m.matches()) {
				set(m.group(1), State.FOUND);
				return;
			}
		}
	}

	private static void set(String name, State state) {
		for (int i = 0; i < NAMES.length; i++) {
			if (NAMES[i].equalsIgnoreCase(name)) {
				STATES[i] = state;
				known = true;
			}
		}
	}
}
