package dev.stray.client.item;

import com.google.gson.annotations.SerializedName;

import java.util.ArrayList;
import java.util.List;

/** A chat message that swaps to something: a trigger of {@link AutoPet} or {@link AutoLoadout}. */
public final class ChatTrigger {
	/** The same trigger can't run again within this time. */
	private static final long REPEAT_MS = 2000L;

	public String name = "";
	/** The whole chat line, without colours. */
	public String message = "";
	/** What it swaps to: a pet's key or a loadout's number; empty when none is picked. */
	@SerializedName(value = "pick", alternate = "pet")
	public String pick = "";
	public boolean enabled = true;
	private transient long firedAt;

	/** What this chat line swaps to, or null. The first trigger that's on wins. */
	static String match(List<ChatTrigger> triggers, String plain) {
		String line = plain == null ? "" : plain.strip();
		if (line.isEmpty()) {
			return null;
		}
		for (ChatTrigger trigger : triggers) {
			if (trigger.enabled && !trigger.pick.isEmpty() && line.equals(trigger.message)) {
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
