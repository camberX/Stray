package dev.stray.client.visual;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.stray.Stray;
import dev.stray.client.config.IslandSaves;
import net.minecraft.util.Util;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Players stray.gay had nothing for (no cape, tag, wings, chest, skin or shared items), kept on
 * disk for a day so they aren't looked up again every session. A live change notice or Refresh
 * looks them up anyway.
 */
final class CapeMisses {
	private static final long KEEP_MS = 24L * 60L * 60L * 1000L;
	private static final int MAX = 20_000;
	private static final Path FILE = IslandSaves.DIR.resolve("cape-misses.json");
	private static final Map<UUID, Long> MISSES = new ConcurrentHashMap<>();
	private static volatile boolean loaded;
	private static volatile boolean dirty;
	private static long lastSave;

	private CapeMisses() {
	}

	static boolean recent(UUID uuid) {
		load();
		Long at = MISSES.get(uuid);
		return at != null && System.currentTimeMillis() - at < KEEP_MS;
	}

	static void mark(UUID uuid) {
		load();
		if (MISSES.size() < MAX) {
			MISSES.put(uuid, System.currentTimeMillis());
			dirty = true;
		}
	}

	static void clear(UUID uuid) {
		load();
		if (MISSES.remove(uuid) != null) {
			dirty = true;
		}
	}

	private static synchronized void load() {
		if (loaded) {
			return;
		}
		loaded = true;
		try {
			if (!Files.exists(FILE)) {
				return;
			}
			JsonObject json = JsonParser.parseString(Files.readString(FILE, StandardCharsets.UTF_8)).getAsJsonObject();
			long now = System.currentTimeMillis();
			for (Map.Entry<String, JsonElement> entry : json.entrySet()) {
				try {
					long at = entry.getValue().getAsLong();
					if (now - at < KEEP_MS) {
						MISSES.put(UUID.fromString(entry.getKey()), at);
					}
				} catch (RuntimeException ignored) {
				}
			}
		} catch (Exception exception) {
			Stray.LOGGER.debug("Cape misses not loaded", exception);
		}
	}

	/** At most once a minute, off the main thread. */
	static void saveIfDirty() {
		long now = System.currentTimeMillis();
		if (!dirty || now - lastSave < 60_000L) {
			return;
		}
		lastSave = now;
		dirty = false;
		JsonObject json = new JsonObject();
		for (Map.Entry<UUID, Long> entry : MISSES.entrySet()) {
			if (now - entry.getValue() < KEEP_MS) {
				json.addProperty(entry.getKey().toString(), entry.getValue());
			} else {
				MISSES.remove(entry.getKey());
			}
		}
		String text = json.toString();
		Util.nonCriticalIoPool().execute(() -> {
			try {
				Files.createDirectories(FILE.getParent());
				Files.writeString(FILE, text, StandardCharsets.UTF_8);
			} catch (Exception exception) {
				Stray.LOGGER.debug("Cape misses not saved", exception);
			}
		});
	}
}
