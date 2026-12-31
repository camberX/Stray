package dev.stray.client.item;

import com.google.gson.Gson;
import com.google.gson.annotations.SerializedName;
import dev.stray.Stray;
import dev.stray.client.dungeon.DungeonParty;
import dev.stray.client.dungeon.DungeonParty.DungeonClass;
import dev.stray.client.util.SafeFiles;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;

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
	/** Runs only while you play one of these; empty for any class, and outside dungeons too. */
	public List<DungeonClass> classes = new ArrayList<>();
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

	/** True when a trigger for these classes may run now. */
	public static boolean classFits(Collection<DungeonClass> classes) {
		if (classes == null || classes.isEmpty()) {
			return true;
		}
		DungeonParty.Member self = DungeonParty.self();
		return self != null && classes.contains(self.clazz);
	}

	/** "Archer, Mage"; empty for any class. */
	public static String classLabel(Collection<DungeonClass> classes) {
		return classes == null ? "" : classes.stream().sorted().map(clazz -> clazz.label).collect(Collectors.joining(", "));
	}

	/** The classes of a file just read, without names it doesn't know. */
	static List<DungeonClass> validClasses(Collection<DungeonClass> read) {
		return read == null ? new ArrayList<>()
			: read.stream().filter(Objects::nonNull).distinct().collect(Collectors.toCollection(ArrayList::new));
	}

	/** What this chat line swaps to, or null. The first trigger that's on and for your class wins. */
	static String match(List<ChatTrigger> triggers, String plain) {
		String line = plain == null ? "" : plain.strip();
		if (line.isEmpty()) {
			return null;
		}
		for (ChatTrigger trigger : triggers) {
			if (trigger.enabled && !trigger.pick.isEmpty() && matches(trigger.message, line) && classFits(trigger.classes)) {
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
					trigger.classes = validClasses(trigger.classes);
					out.add(trigger);
				}
			}
		}
		return out;
	}

	/** The file of the auto {@code what} setup: {@code config/stray/auto<what>.json}. */
	static Path file(String what) {
		return FabricLoader.getInstance().getConfigDir().resolve("stray").resolve("auto" + what + ".json");
	}

	/** The setup saved in a file; null when there is none or it can't be read. */
	static <T> T read(String what, Path path, Gson gson, Class<T> type) {
		if (!Files.isRegularFile(path)) {
			return null;
		}
		try {
			return gson.fromJson(Files.readString(path), type);
		} catch (Exception exception) {
			Stray.LOGGER.warn("Could not read the auto {} setup", what, exception);
			return null;
		}
	}

	/** Saves a setup; nothing happens when it was never loaded. */
	static void save(String what, Gson gson, Object setup) {
		if (setup == null) {
			return;
		}
		try {
			SafeFiles.write(file(what), gson.toJson(setup));
		} catch (IOException exception) {
			Stray.LOGGER.warn("Could not save the auto {} setup", what, exception);
		}
	}
}
