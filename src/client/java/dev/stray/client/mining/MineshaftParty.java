package dev.stray.client.mining;

import dev.stray.client.config.StrayConfig;
import dev.stray.client.item.ItemStorage;
import dev.stray.client.location.SkyblockLocation;
import dev.stray.client.util.Chat;
import dev.stray.client.util.Text;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Mineshaft party: you enter a Glacite Mineshaft, the party is asked for the lead ("!pt") and who
 * is ready, and once everyone online has said "r" in party chat they are warped in with /p warp.
 * Who is in the party comes from one /p list, whose answer is kept out of chat. It is asked for
 * at the portal already, so the party hears from you as soon as you are inside.
 * "p" in party chat, anywhere: your own makes you leave the party, and when somebody else's made
 * them leave, the leader invites them back.
 * When somebody else asks, auto ready answers "r" for you: always, or with enough corpse keys.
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

	private static final Pattern LED_BY = Pattern.compile("^(?:You have joined " + NAME + "'s? party!|The party leader,? " + NAME + " has .+|Party Leader: " + NAME + " ●.*)$");
	private static final Pattern INVITED = Pattern.compile("^" + NAME + " invited .+ to the party! They have \\d+ seconds to accept\\.$");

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

	/** Leaving this soon after saying "p" belongs to it. */
	private static final long LEAVE_MS = 30_000L;
	/** An invite is good for a minute; the warp waits that long for somebody to come back. */
	private static final long REJOIN_MS = 60_000L;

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

	/** Who said "p" and hasn't left yet, and who left after it and is expected back; with the time. */
	private static final TreeMap<String, Long> LEAVING = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
	private static final TreeMap<String, Long> REJOINING = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
	private static final TreeSet<String> INVITE = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
	/** A /p list only to learn who leads. */
	private static boolean lookup;
	private static long lookupAt;
	/** Somebody asked who is ready and you haven't answered: until then, 0 when there is nothing to answer. */
	private static long answerUntil;
	private static long answeredAt;
	private static boolean toldKeys;
	private static final long ANSWER_MS = 120_000L;
	/** The question can come twice, one answer is enough. */
	private static final long ANSWERED_MS = 10_000L;
	private static final ArrayDeque<String> OUTBOX = new ArrayDeque<>();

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
			LEAVING.clear();
			INVITE.clear();
			OUTBOX.clear();
			lookup = false;
			answerUntil = 0L;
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
		invite();
		answer(client);
		if (!OUTBOX.isEmpty()) {
			client.player.connection.sendCommand(OUTBOX.poll());
			gap = GAP_TICKS;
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
		if (!MISSING.isEmpty() || READY.isEmpty() || awaitingRejoin()) {
			return;
		}
		if (isMe(leader)) {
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
		Matcher summoned = SUMMONED.matcher(line);
		if (summoned.matches()) {
			summonedAt = System.currentTimeMillis();
			leader = summoned.group(1);
			answerUntil = 0L;
			return false;
		}
		Matcher m = PORTAL.matcher(line);
		if (m.find()) {
			begin(m.group(1));
			portalAt = System.currentTimeMillis();
			return false;
		}
		m = SAID.matcher(line);
		if (m.matches()) {
			said(m.group(1), m.group(2).trim());
			return false;
		}
		if ((state == State.LISTING || lookup) && onList(message, line)) {
			return true;
		}
		if (ENDED.matcher(line).matches() || NO_PARTY.matcher(line).matches()) {
			LEAVING.values().removeIf(at -> System.currentTimeMillis() - at > LEAVE_MS);
			if (line.startsWith("The party was disbanded") && isMe(leader) && !(LEAVING.isEmpty() && REJOINING.isEmpty())) {
				// The last one left with "p": the invite makes a new party, still yours.
				new ArrayList<>(LEAVING.keySet()).forEach(MineshaftParty::left);
				return false;
			}
			stop();
			leader = "";
			answerUntil = 0L;
		} else if ((m = LEADER.matcher(line)).matches()) {
			leader = m.group(1) != null ? m.group(1) : m.group(2);
			int left = line.indexOf(" because ");
			if (left >= 0 && line.endsWith(" left")) {
				left(line.substring(left + 9, line.length() - 5).replaceFirst("^\\[[^\\]]+\\] ", ""));
			}
		} else if ((m = JOINED.matcher(line)).matches() || (m = BACK.matcher(line)).matches()) {
			REJOINING.remove(m.group(1));
			if (state != State.IDLE && !isMe(m.group(1)) && !READY.contains(m.group(1))) {
				MISSING.add(m.group(1));
			}
		} else if ((m = GONE.matcher(line)).matches() || (m = KICKED.matcher(line)).matches()) {
			left(m.group(1));
		} else if (leader.isEmpty() && (m = INVITED.matcher(line)).matches()) {
			leader = m.group(1);
		}
		if ((m = LED_BY.matcher(line)).matches()) {
			leader = m.group(1) != null ? m.group(1) : m.group(2) != null ? m.group(2) : m.group(3);
		}
		return false;
	}

	private static void said(String name, String text) {
		if (isMe(name) && (text.equalsIgnoreCase("r") || text.equalsIgnoreCase("p"))) {
			answeredAt = System.currentTimeMillis();
			answerUntil = 0L;
		} else if (text.equals(ASK) && !isMe(name) && StrayConfig.get().mineshaftReady > 0
			&& System.currentTimeMillis() - answeredAt > ANSWERED_MS) {
			answerUntil = System.currentTimeMillis() + ANSWER_MS;
			toldKeys = false;
			gap = Math.max(gap, GAP_TICKS);
		}
		if (text.equalsIgnoreCase("p")) {
			if (!isMe(name)) {
				LEAVING.put(name, System.currentTimeMillis());
				if (leader.isEmpty() && state != State.LISTING && !lookup) {
					lookup = true;
					lookupAt = System.currentTimeMillis();
					listOpen = false;
					OUTBOX.add("p list");
				}
			} else if (isMe(leader)) {
				say("You are the party leader, nobody could invite you back. Staying.");
			} else {
				OUTBOX.add("p leave");
			}
		} else if (state == State.IDLE) {
			return;
		} else if (text.equals(ASK)) {
			// Your own line names you, also while nicked.
			me = name;
			unheard = -1;
			gone(me);
		} else if (text.equalsIgnoreCase("r") && !isMe(name)) {
			// Also before you asked: they saw the portal and are quicker.
			MISSING.remove(name);
			READY.add(name);
		}
	}

	private static boolean isMe(String name) {
		return !name.isEmpty() && (name.equalsIgnoreCase(me) || name.equalsIgnoreCase(Minecraft.getInstance().getUser().getName()));
	}

	/** Somebody is out of the party; after a "p" they are to come back, and an "r" of theirs stays. */
	private static void left(String name) {
		Long said = LEAVING.remove(name);
		if (said == null || System.currentTimeMillis() - said > LEAVE_MS) {
			gone(name);
			return;
		}
		MISSING.remove(name);
		REJOINING.put(name, System.currentTimeMillis());
		INVITE.add(name);
	}

	/** Invites whoever left with "p", if the party is yours. */
	private static void invite() {
		if (lookup && System.currentTimeMillis() - lookupAt > LIST_MS) {
			lookup = false;
		}
		if (INVITE.isEmpty() || lookup) {
			return;
		}
		if (isMe(leader)) {
			INVITE.forEach(name -> OUTBOX.add("p invite " + name));
		}
		INVITE.clear();
	}

	/** Auto ready; with keys missing it waits for them, you may be buying some. */
	private static void answer(Minecraft client) {
		if (answerUntil == 0L) {
			return;
		}
		StrayConfig config = StrayConfig.get();
		if (config.mineshaftReady <= 0 || System.currentTimeMillis() > answerUntil) {
			answerUntil = 0L;
			return;
		}
		String missing = config.mineshaftReady == 1 ? missingKeys(client, config) : "";
		if (missing.isEmpty()) {
			answerUntil = 0L;
			answeredAt = System.currentTimeMillis();
			OUTBOX.add("pc r");
		} else if (!toldKeys) {
			toldKeys = true;
			say("Not ready yet: " + missing + ".");
		}
	}

	/** Like "1/2 Umber Keys", empty with enough of each. Inventory and sacks count. */
	private static String missingKeys(Minecraft client, StrayConfig config) {
		Map<String, Long> have = ItemStorage.usable(client.player);
		List<String> out = new ArrayList<>();
		missing(out, have, CorpseEsp.Type.TUNGSTEN, "Tungsten", config.mineshaftKeysTungsten);
		missing(out, have, CorpseEsp.Type.UMBER, "Umber", config.mineshaftKeysUmber);
		missing(out, have, CorpseEsp.Type.VANGUARD, "Skeleton", config.mineshaftKeysSkeleton);
		return String.join(", ", out);
	}

	private static void missing(List<String> out, Map<String, Long> have, CorpseEsp.Type type, String name, int need) {
		long count = have.getOrDefault(type.key, 0L);
		if (count < need) {
			out.add(count + "/" + need + " " + name + (need == 1 ? " Key" : " Keys"));
		}
	}

	private static boolean awaitingRejoin() {
		REJOINING.entrySet().removeIf(entry -> {
			boolean over = System.currentTimeMillis() - entry.getValue() > REJOIN_MS;
			if (over) {
				READY.remove(entry.getKey());
			}
			return over;
		});
		return !REJOINING.isEmpty();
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
				if (!lookup && !isMe(entry.group(1)) && !READY.contains(entry.group(1)) && (i >= online.size() || online.get(i))) {
					MISSING.add(entry.group(1));
				}
			}
			return true;
		}
		return line.isEmpty() || LIST_HEAD.matcher(line).matches();
	}

	/** The list is complete: ask the party, unless nobody else is there. */
	private static void listed() {
		if (lookup) {
			lookup = false;
			return;
		}
		if (MISSING.isEmpty() && READY.isEmpty()) {
			stop();
			return;
		}
		state = State.WAITING;
		QUEUE.add("pc " + ASK);
		if (!isMe(leader)) {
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
		}, Style.EMPTY);
		return out;
	}

	private static void begin(String name) {
		stop();
		lookup = false;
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
		REJOINING.clear();
		toldLeader = false;
	}

	private static void say(String text) {
		Chat.tell(Chat.line("Mineshaft party", text));
	}
}
