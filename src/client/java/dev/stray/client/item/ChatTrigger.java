package dev.stray.client.item;

import com.google.gson.annotations.SerializedName;

import java.util.ArrayList;
import java.util.List;

/** A chat message that swaps to something: a trigger of {@link AutoPet} or {@link AutoLoadout}. */
public final class ChatTrigger {
	/** The same trigger can't run again within this time. */
	private static final long REPEAT_MS = 2000L;

	/** Between the lines of a message that stands for any one of several. */
	public static final String OR = " | ";

	public String name = "";
	/** The whole chat line, without colours; several with {@link #OR} between them. */
	public String message = "";
	/** What it swaps to: a pet's key or a loadout's number; empty when none is picked. */
	@SerializedName(value = "pick", alternate = "pet")
	public String pick = "";
	public boolean enabled = true;
	private transient long firedAt;

	/** True when {@code line} is this message, or one of its lines. */
	static boolean matches(String message, String line) {
		if (line.equals(message)) {
			return true;
		}
		int from = 0;
		for (int at = message.indexOf(OR); at >= 0; at = message.indexOf(OR, from)) {
			if (line.equals(message.substring(from, at))) {
				return true;
			}
			from = at + OR.length();
		}
		return from > 0 && line.equals(message.substring(from));
	}

	/** What this chat line swaps to, or null. The first trigger that's on wins. */
	static String match(List<ChatTrigger> triggers, String plain) {
		String line = plain == null ? "" : plain.strip();
		if (line.isEmpty()) {
			return null;
		}
		for (ChatTrigger trigger : triggers) {
			if (trigger.enabled && !trigger.pick.isEmpty() && matches(trigger.message, line)) {
				long now = System.currentTimeMillis();
				if (now - trigger.firedAt < REPEAT_MS) {
					return null;
				}
				trigger.firedAt = now;
				return trigger.pick;
			}
		}
		return null;
	}

	/** The usable triggers of a file just read. */
	static List<ChatTrigger> valid(List<ChatTrigger> read) {
		List<ChatTrigger> out = new ArrayList<>();
		if (read != null) {
			for (ChatTrigger trigger : read) {
				if (trigger != null && trigger.name != null && trigger.message != null) {
					trigger.pick = trigger.pick == null ? "" : trigger.pick;
					out.add(trigger);
				}
			}
		}
		return out;
	}
}
