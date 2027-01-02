package dev.stray.client.mining;

import dev.stray.client.config.StrayConfig;
import dev.stray.client.location.SkyblockLocation;
import dev.stray.client.util.Chat;
import dev.stray.client.util.Text;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.TextColor;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Mineshaft party: you enter a Glacite Mineshaft, the party is asked for the lead ("!pt") and who
 * is ready, and once everyone online has said "r" in party chat they are warped in with /p warp.
 * Who is in the party comes from one /p list, whose answer is kept out of chat. It is asked for
 * at the portal already, so the party hears from you as soon as you are inside.
 */
public final class MineshaftParty {
	private static final String TRANSFER = "!pt";
	private static final String ASK = "In Mineshaft, type \"r\" if ready.";

	private static final String NAME = "(?:\\[[^\\]]+\\] )?(\\w{1,16})";
	private static final Pattern SAID = Pattern.compile("^Party > " + NAME + "(?: \\S{1,12})?: (.+)$");
	private static final Pattern LIST_HEAD = Pattern.compile("^Party Members \\(\\d+\\)$");
	private static final Pattern LIST_ROW = Pattern.compile("^Party (Leader|Moderators|Members): .*$");
	private static final Pattern LIST_ENTRY = Pattern.compile(NAME + " ●");
	private static final Pattern LINE = Pattern.compile("^-{10,}$");
	private static final Pattern NO_PARTY = Pattern.compile("^You are not (?:currently )?in a party\\.$");
	private static final Pattern ENDED = Pattern.compile("^(?:You left the party\\.|You have been kicked from the party by .+|The party was disbanded .+|.+ has disbanded the party!)$");
	private static final Pattern JOINED = Pattern.compile("^(?:Party Finder > )?" + NAME + " joined the (?:party\\.|(?:dungeon )?group! .+)$");
	private static final Pattern BACK = Pattern.compile("^(?:The party leader )?" + NAME + " has rejoined\\.$");
	private static final Pattern GONE = Pattern.compile("^(?:The party leader, )?" + NAME
		+ " (?:has left the party\\.|has been removed from the party\\.|was removed from your party because they disconnected\\.|has disconnected, .+)$");
	private static final Pattern KICKED = Pattern.compile("^Kicked " + NAME + " because they were offline\\.$");
	private static final Pattern LEADER = Pattern.compile("^(?:The party was transferred to " + NAME + " (?:by|because) .+|.+ has promoted " + NAME + " to Party Leader)$");
	private static final Pattern SUMMONED = Pattern.compile("^Party Leader, " + NAME + ", summoned you to their server\\.$");

	/** Only you get this line, when you take a portal and before you are moved. */
	private static final Pattern PORTAL = Pattern.compile("(?m)^\\s*" + NAME + " entered Glacite Mineshafts!\\s*$");

	/** In the world this long before anything is sent. */
	private static final int SETTLE_TICKS = 5;
	/** Between two commands. */
	private static final int GAP_TICKS = 8;
	/** No answer (lost while changing servers) after this long inside: send it once more. */
	private static final int RETRY_TICKS = 40;
	/** From the portal to the mineshaft at most, the queue can take a few tries. */
	private static final long PORTAL_MS = 20_000L;
	private static final long LIST_MS = 5_000L;
	/** Entering this soon after a party warp means someone else found the mineshaft. */
	private static final long SUMMONED_MS = 30_000L;

	private enum State { IDLE, LISTING, WAITING }

	private static State state = State.IDLE;
	private static ClientLevel level;
	private static int ticks;
	private static boolean handled;
	private static long summonedAt;
	private static long listedAt;
	private static long portalAt;
	/** In the mineshaft; before that only the party list is asked for. */
	private static boolean inside;
	private static boolean listSent;
	private static boolean listRetried;
	/** Ticks since the question went out, -1 while it hasn't or once it showed up in chat. */
	private static int unheard = -1;
	private static boolean askRetried;
	private static boolean listOpen;

	private static final ArrayDeque<String> QUEUE = new ArrayDeque<>();
	private static int gap;

	/** Names in any case: who hasn't said it yet, who has, and who leads. */
	private static final TreeSet<String> MISSING = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
	private static final TreeSet<String> READY = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
	private static String leader = "";
	/** Your name as the party sees it (another one while nicked). */
	private static String me = "";
	private static boolean toldLeader;

	private MineshaftParty() {
	}

	public static void tick(Minecraft client) {
		if (client.level != level) {
			level = client.level;
			ticks = 0;
			if (level != null) {
				// Through the portal: settled there already, also when nobody is left to ask.
				handled = System.currentTimeMillis() - portalAt < PORTAL_MS;
				portalAt = 0L;
				if (handled && state != State.IDLE) {
					inside = true;
					listedAt = System.currentTimeMillis();
				} else {
					stop();
				}
			}
		}
		if (client.player == null || level == null) {
			return;
		}
		ticks++;
		if (!StrayConfig.get().mineshaftParty) {
			// Turned on while already inside: that is not entering one.
			handled |= SkyblockLocation.inMineshaft();
			stop();
			return;
		}
		if (!handled && ticks >= SETTLE_TICKS && SkyblockLocation.inMineshaft()) {
			// The portal line was missed.
			handled = true;
			if (System.currentTimeMillis() - summonedAt > SUMMONED_MS) {
				begin(client.getUser().getName());
				inside = true;
			}
		}
		if (state != State.IDLE && !inside && System.currentTimeMillis() - portalAt > PORTAL_MS) {
			stop();
		}
		if (state == State.LISTING) {
			if (!listSent) {
				listSent = true;
				listedAt = System.currentTimeMillis();
				client.player.connection.sendCommand("p list");
			} else if (inside && !listRetried && !listOpen && ticks >= RETRY_TICKS) {
				listRetried = true;
				client.player.connection.sendCommand("p list");
			} else if (inside && System.currentTimeMillis() - listedAt > LIST_MS) {
				stop();
				say("No party list from Hypixel, so nobody was asked.");
			}
		}
		if (gap > 0) {
			gap--;
			return;
		}
		if (state != State.WAITING || !inside || ticks < SETTLE_TICKS) {
			return;
		}
		if (unheard >= 0 && ++unheard > RETRY_TICKS + GAP_TICKS) {
			unheard = -1;
			if (!askRetried) {
				askRetried = true;
				QUEUE.add("pc " + ASK);
			}
		}
		if (!QUEUE.isEmpty()) {
			String command = QUEUE.poll();
			client.player.connection.sendCommand(command);
			if (command.endsWith(ASK)) {
				unheard = 0;
			}
			gap = GAP_TICKS;
			return;
		}
		if (!MISSING.isEmpty() || READY.isEmpty()) {
			return;
		}
		if (leader.equalsIgnoreCase(me)) {
			client.player.connection.sendCommand("p warp");
			stop();
		} else if (!toldLeader) {
			toldLeader = true;
			say("Everyone is ready. The warp goes out once you are the party leader.");
		}
	}

	/** Chat as it came; true for a line of the party list asked for here, to keep it out of chat. */
	public static boolean onChat(Component message) {
		if (!StrayConfig.get().mineshaftParty) {
			return false;
		}
		String line = Text.strip(message.getString()).trim();
		if (SUMMONED.matcher(line).matches()) {
			summonedAt = System.currentTimeMillis();
			return false;
		}
		Matcher m = PORTAL.matcher(line);
		if (m.find()) {
			begin(m.group(1));
			portalAt = System.currentTimeMillis();
			return false;
		}
		if (state == State.IDLE) {
			return false;
		}
		m = SAID.matcher(line);
		if (m.matches()) {
			String text = m.group(2).trim();
			if (text.equals(ASK)) {
				// Your own line names you, also while nicked.
				me = m.group(1);
				unheard = -1;
				gone(me);
			} else if (text.equalsIgnoreCase("r") && !m.group(1).equalsIgnoreCase(me)) {
				// Also before you asked: they saw the portal and are quicker.
				MISSING.remove(m.group(1));
				READY.add(m.group(1));
			}
			return false;
		}
		if (state == State.LISTING) {
			return onList(message, line);
		}
		if (ENDED.matcher(line).matches() || NO_PARTY.matcher(line).matches()) {
			stop();
		} else if ((m = LEADER.matcher(line)).matches()) {
			leader = m.group(1) != null ? m.group(1) : m.group(2);
			int left = line.indexOf(" because ");
			if (left >= 0 && line.endsWith(" left")) {
				gone(line.substring(left + 9, line.length() - 5).replaceFirst("^\\[[^\\]]+\\] ", ""));
			}
		} else if ((m = JOINED.matcher(line)).matches() || (m = BACK.matcher(line)).matches()) {
			if (!m.group(1).equalsIgnoreCase(me) && !READY.contains(m.group(1))) {
				MISSING.add(m.group(1));
			}
		} else if ((m = GONE.matcher(line)).matches() || (m = KICKED.matcher(line)).matches()) {
			gone(m.group(1));
		}
		return false;
	}

	private static void gone(String name) {
		MISSING.remove(name);
		READY.remove(name);
	}

	private static boolean onList(Component message, String line) {
		if (LINE.matcher(line).matches()) {
			if (listOpen) {
				listed();
			}
			listOpen = !listOpen;
			return true;
		}
		if (!listOpen) {
			return false;
		}
		if (NO_PARTY.matcher(line).matches()) {
			MISSING.clear();
			READY.clear();
			return true;
		}
		Matcher row = LIST_ROW.matcher(line);
		if (row.matches()) {
			List<Boolean> online = online(message);
			Matcher entry = LIST_ENTRY.matcher(line.substring(line.indexOf(": ") + 2));
			for (int i = 0; entry.find(); i++) {
				if (row.group(1).equals("Leader")) {
					leader = entry.group(1);
				}
				if (!entry.group(1).equalsIgnoreCase(me) && !READY.contains(entry.group(1)) && (i >= online.size() || online.get(i))) {
					MISSING.add(entry.group(1));
				}
			}
			return true;
		}
		return line.isEmpty() || LIST_HEAD.matcher(line).matches();
	}

	/** The list is complete: ask the party, unless nobody else is there. */
	private static void listed() {
		if (MISSING.isEmpty() && READY.isEmpty()) {
			stop();
			return;
		}
		state = State.WAITING;
		QUEUE.add("pc " + ASK);
		if (!leader.equalsIgnoreCase(me)) {
			QUEUE.add("pc " + TRANSFER);
		}
	}

	/** For every "●" of a list row: green is online, red is not. */
	private static List<Boolean> online(Component message) {
		List<Boolean> out = new ArrayList<>();
		message.visit((style, text) -> {
			TextColor color = style.getColor();
			boolean red = color != null && (color.getValue() == 0xFF5555 || color.getValue() == 0xAA0000);
			for (int i = 0; i < text.length(); i++) {
				char c = text.charAt(i);
				if (c == '§' && i + 1 < text.length()) {
					char code = text.charAt(++i);
					if ("0123456789abcdefr".indexOf(code) >= 0) {
						red = code == 'c' || code == '4';
					}
				} else if (c == '●') {
					out.add(!red);
				}
			}
			return Optional.empty();
		}, net.minecraft.network.chat.Style.EMPTY);
		return out;
	}

	private static void begin(String name) {
		stop();
		me = name;
		state = State.LISTING;
	}

	private static void stop() {
		state = State.IDLE;
		inside = false;
		listOpen = false;
		listSent = false;
		listRetried = false;
		unheard = -1;
		askRetried = false;
		gap = 0;
		QUEUE.clear();
		MISSING.clear();
		READY.clear();
		leader = "";
		toldLeader = false;
	}

	private static void say(String text) {
		Chat.tell(Chat.line("Mineshaft party", text));
	}
}
