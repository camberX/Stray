package dev.stray.client.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.stray.Stray;
import dev.stray.client.ui.Theme;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;

/**
 * Saved configs: snapshots of every Stray setting under {@code config/stray/configs/<name>.json}.
 * Loading one swaps the whole config at once. Personal things (logins, file paths on this PC,
 * your nick, what this install has already seen) are never written to a config and never taken
 * from one, so a config can be shared safely. HUD positions, key binds and pinned features are
 * taken only when their "When loading" switch is on.
 */
public final class ConfigStore {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static final Path DIR = FabricLoader.getInstance().getConfigDir().resolve("stray").resolve("configs");
	private static final int FORMAT = 1;
	public static final int MAX_NAME = 32;

	/** Never saved in a config, never loaded from one. */
	private static final Set<String> PERSONAL = Set.of(
		"musicApiToken", "spotifyRefreshToken", "spotifyAccessToken",
		"skinPath", "capePath", "capeUrl", "cs2Path",
		"nick", "nickStealTarget",
		"themeChosen", "changelogSeen", "menuScaleV2", "controlPaletteV2", "featureTogglesOffV1",
		"loadedConfig", "configLoadHud", "configLoadBinds", "configLoadPins"
	);

	/** One saved config, as the list shows it. */
	public record Entry(String name, long saved, int featuresOn, int accent) {
	}

	private static List<Entry> cache;

	private ConfigStore() {
	}

	public static Path dir() {
		return DIR;
	}

	/** Saved configs, newest first. Read from disk once, then after every change. */
	public static List<Entry> list() {
		List<Entry> current = cache;
		if (current != null) {
			return current;
		}
		List<Entry> out = new ArrayList<>();
		if (Files.isDirectory(DIR)) {
			try (Stream<Path> files = Files.list(DIR)) {
				files.filter(file -> file.getFileName().toString().endsWith(".json")).forEach(file -> {
					JsonObject wrap = read(file);
					if (wrap == null) {
						return;
					}
					String name = file.getFileName().toString();
					name = name.substring(0, name.length() - 5);
					out.add(new Entry(name, number(wrap, "saved"), (int) number(wrap, "featuresOn"), (int) number(wrap, "accent")));
				});
			} catch (IOException exception) {
				Stray.LOGGER.warn("Could not list Stray configs", exception);
			}
		}
		out.sort(Comparator.comparingLong(Entry::saved).reversed().thenComparing(Entry::name));
		cache = List.copyOf(out);
		return cache;
	}

	public static Entry find(String name) {
		for (Entry entry : list()) {
			if (entry.name().equals(name)) {
				return entry;
			}
		}
		return null;
	}

	/** A name a file can have: letters, digits, spaces, - and _; trimmed and at most 32 long. */
	public static String clean(String name) {
		if (name == null) {
			return "";
		}
		StringBuilder out = new StringBuilder();
		for (char c : name.trim().toCharArray()) {
			if (Character.isLetterOrDigit(c) || c == ' ' || c == '-' || c == '_') {
				out.append(c);
			}
		}
		String cleaned = out.toString().trim().replaceAll(" {2,}", " ");
		return cleaned.length() > MAX_NAME ? cleaned.substring(0, MAX_NAME).trim() : cleaned;
	}

	/** Saves the current settings under this name (replacing one with the same name). */
	public static String save(String rawName) {
		String name = clean(rawName);
		if (name.isEmpty()) {
			return "Give the config a name";
		}
		StrayConfig config = StrayConfig.get();
		JsonObject settings = config.toJson();
		for (String key : PERSONAL) {
			settings.remove(key);
		}
		JsonObject wrap = new JsonObject();
		wrap.addProperty("strayConfig", FORMAT);
		wrap.addProperty("saved", System.currentTimeMillis());
		wrap.addProperty("featuresOn", featuresOn());
		wrap.addProperty("accent", config.signatureAccent & 0xFFFFFF);
		wrap.add("settings", settings);
		try {
			Files.createDirectories(DIR);
			dev.stray.client.util.SafeFiles.write(file(name), GSON.toJson(wrap));
		} catch (IOException exception) {
			Stray.LOGGER.warn("Could not save Stray config " + name, exception);
			return "Couldn't save " + name;
		}
		config.loadedConfig = name;
		config.save();
		cache = null;
		return null;
	}

	/** Loads a saved config over the current settings. Returns an error, or null when it worked. */
	public static String load(String name) {
		JsonObject wrap = read(file(name));
		if (wrap == null) {
			return "Couldn't read " + name;
		}
		String error = apply(settingsOf(wrap));
		if (error == null) {
			StrayConfig.get().loadedConfig = name;
			StrayConfig.get().saveNow();
		}
		return error;
	}

	/** The saved config as text, for sharing. */
	public static String export(String name) {
		JsonObject wrap = read(file(name));
		return wrap == null ? null : new Gson().toJson(wrap);
	}

	/** Saves a config from the clipboard (one Copy made, or a whole stray.json). */
	public static String importClipboard() {
		Minecraft client = Minecraft.getInstance();
		String text = client.keyboardHandler.getClipboard();
		JsonObject wrap;
		try {
			JsonElement parsed = JsonParser.parseString(text == null ? "" : text.trim());
			wrap = parsed.isJsonObject() ? parsed.getAsJsonObject() : null;
		} catch (RuntimeException exception) {
			wrap = null;
		}
		JsonObject settings = wrap == null ? null : settingsOf(wrap);
		if (settings == null || StrayConfig.decode(settings.deepCopy(), new boolean[1]) == null) {
			return "The clipboard has no Stray config";
		}
		for (String key : PERSONAL) {
			settings.remove(key);
		}
		String name = freeName("imported");
		JsonObject out = new JsonObject();
		out.addProperty("strayConfig", FORMAT);
		out.addProperty("saved", System.currentTimeMillis());
		out.addProperty("featuresOn", (int) number(wrap, "featuresOn"));
		out.addProperty("accent", (int) number(wrap, "accent"));
		out.add("settings", settings);
		try {
			Files.createDirectories(DIR);
			dev.stray.client.util.SafeFiles.write(file(name), GSON.toJson(out));
		} catch (IOException exception) {
			return "Couldn't save the imported config";
		}
		cache = null;
		return null;
	}

	public static String rename(String from, String rawTo) {
		String to = clean(rawTo);
		if (to.isEmpty()) {
			return "Give the config a name";
		}
		if (to.equals(from)) {
			return null;
		}
		if (Files.exists(file(to)) && !to.equalsIgnoreCase(from)) {
			return "There's already a config called " + to;
		}
		try {
			Files.move(file(from), file(to), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
		} catch (IOException exception) {
			return "Couldn't rename " + from;
		}
		StrayConfig config = StrayConfig.get();
		if (from.equals(config.loadedConfig)) {
			config.loadedConfig = to;
			config.save();
		}
		cache = null;
		return null;
	}

	/** Copies a config to "name 2" (or the next free number); returns the new name. */
	public static String duplicate(String name) {
		String copy = freeName(name);
		try {
			Files.copy(file(name), file(copy));
		} catch (IOException exception) {
			return null;
		}
		cache = null;
		return copy;
	}

	/** Deletes a saved config (it goes to the trash bin where the system has one). */
	public static boolean delete(String name) {
		Path file = file(name);
		boolean gone;
		try {
			gone = java.awt.Desktop.isDesktopSupported()
				&& java.awt.Desktop.getDesktop().isSupported(java.awt.Desktop.Action.MOVE_TO_TRASH)
				&& java.awt.Desktop.getDesktop().moveToTrash(file.toFile());
		} catch (RuntimeException exception) {
			gone = false;
		}
		try {
			if (!gone) {
				Files.deleteIfExists(file);
			}
		} catch (IOException exception) {
			return false;
		}
		StrayConfig config = StrayConfig.get();
		if (name.equals(config.loadedConfig)) {
			config.loadedConfig = "";
			config.save();
		}
		cache = null;
		return true;
	}

	public static void openFolder() {
		try {
			Files.createDirectories(DIR);
		} catch (IOException ignored) {
		}
		//? if >=26.3 {
		com.mojang.blaze3d.Blaze3D.openPath(DIR);
		//?} else {
		/*net.minecraft.util.Util.getPlatform().openPath(DIR);*///?}
	}

	/** Features switched on right now (what the menu's status line counts). */
	public static int featuresOn() {
		return dev.stray.client.ui.ClickGui.featuresOn();
	}

	// ------------------------------------------------------------------ internals

	private static String apply(JsonObject incoming) {
		StrayConfig current = StrayConfig.get();
		JsonObject now = current.toJson();
		JsonObject merged = incoming.deepCopy();
		for (String key : now.keySet()) {
			if (PERSONAL.contains(key)
				|| (!current.configLoadHud && hudLayout(key))
				|| (!current.configLoadBinds && keyBind(key))
				|| (!current.configLoadPins && "pinnedFeatures".equals(key))) {
				merged.add(key, now.get(key).deepCopy());
			}
		}
		StrayConfig next = StrayConfig.decode(merged, new boolean[1]);
		if (next == null) {
			return "That config is broken";
		}
		StrayConfig.replace(next);
		Theme.refresh();
		dev.stray.client.ui.CommandShortcuts.sync();
		UnloadState.markDirty();
		return null;
	}

	/** Where HUD pieces and menus sit and how big they are. */
	static boolean hudLayout(String key) {
		return key.startsWith("slot") && key.length() > 4 && Character.isUpperCase(key.charAt(4))
			|| key.startsWith("hud") && (key.endsWith("X") || key.endsWith("Y") || key.endsWith("Scale"))
			|| key.equals("inventoryHudScale") || key.equals("gardenPlotsX") || key.equals("gardenPlotsY")
			|| key.equals("hyprFloatX") || key.equals("hyprFloatY") || key.equals("menuX") || key.equals("menuY");
	}

	static boolean keyBind(String key) {
		return key.endsWith("Key") || key.endsWith("Keys") || key.equals("leapKeybinds");
	}

	private static JsonObject settingsOf(JsonObject wrap) {
		if (wrap.has("settings") && wrap.get("settings").isJsonObject()) {
			return wrap.getAsJsonObject("settings").deepCopy();
		}
		// A plain stray.json pasted in works too.
		return wrap.has("strayConfig") ? null : wrap.deepCopy();
	}

	private static String freeName(String base) {
		String root = clean(base).replaceAll(" \\d+$", "");
		if (root.isEmpty()) {
			root = "config";
		}
		if (!Files.exists(file(root))) {
			return root;
		}
		for (int i = 2; ; i++) {
			String next = clean(root + " " + i);
			if (!Files.exists(file(next))) {
				return next;
			}
		}
	}

	private static Path file(String name) {
		return DIR.resolve(clean(name) + ".json");
	}

	private static JsonObject read(Path file) {
		if (!Files.isRegularFile(file)) {
			return null;
		}
		try {
			JsonElement parsed = JsonParser.parseString(Files.readString(file));
			return parsed.isJsonObject() ? parsed.getAsJsonObject() : null;
		} catch (IOException | RuntimeException exception) {
			Stray.LOGGER.warn("Could not read Stray config " + file.getFileName(), exception);
			return null;
		}
	}

	private static long number(JsonObject json, String key) {
		try {
			return json.has(key) ? json.get(key).getAsLong() : 0L;
		} catch (RuntimeException exception) {
			return 0L;
		}
	}
}
