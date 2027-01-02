package dev.stray.client.account;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.stray.client.util.Json;
import dev.stray.client.util.Text;
import net.minecraft.client.Minecraft;

import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Reads Prism / PolyMC / MultiMC {@code accounts.json} (formatVersion 3).
 */
final class PrismAccounts {
	static final String DEFAULT_CLIENT_ID = "c36a9fb6-4f2a-41ff-90bd-ae7cc92031eb";

	private PrismAccounts() {
	}

	static Path file(Minecraft client) {
		List<Path> dirs = new ArrayList<>();
		Path dir = client.gameDirectory.toPath().toAbsolutePath().normalize();
		for (int i = 0; i < 8 && dir != null; i++) {
			dirs.add(dir);
			dir = dir.getParent();
		}
		List<Path> roots = new ArrayList<>();
		String home = System.getProperty("user.home");
		if (home != null) {
			roots.add(Path.of(home, ".local", "share"));
			roots.add(Path.of(home, "Library", "Application Support"));
			roots.add(Path.of(home));
		}
		for (String variable : List.of("XDG_DATA_HOME", "APPDATA", "LOCALAPPDATA")) {
			String root = System.getenv(variable);
			if (root != null && !root.isBlank()) {
				roots.add(Path.of(root));
			}
		}
		for (String launcher : List.of("PrismLauncher", "prismlauncher", "PolyMC", "polymc", "MultiMC", "multimc")) {
			for (Path root : roots) {
				dirs.add(root.resolve(launcher));
			}
		}
		for (Path path : dirs) {
			Path file = path.resolve("accounts.json").toAbsolutePath().normalize();
			if (Files.isRegularFile(file)) {
				return file;
			}
		}
		return null;
	}

	static List<Candidate> load(Path file) throws Exception {
		try (Reader reader = Files.newBufferedReader(file)) {
			JsonArray list = JsonParser.parseReader(reader).getAsJsonObject().getAsJsonArray("accounts");
			List<Candidate> found = new ArrayList<>();
			if (list == null) {
				return found;
			}
			for (JsonElement element : list) {
				Candidate candidate = element.isJsonObject() ? parse(element.getAsJsonObject()) : null;
				if (candidate != null) {
					found.add(candidate);
				}
			}
			return found;
		}
	}

	private static Candidate parse(JsonObject json) {
		String type = text(json, "type");
		if (type != null && !"MSA".equalsIgnoreCase(type)) {
			return null;
		}
		JsonObject profile = Json.object(json, "profile");
		String name = profile == null ? "" : text(profile, "name");
		UUID uuid = profile == null ? null : uuid(text(profile, "id"));
		JsonObject msa = Json.object(json, "msa");
		JsonObject extra = Json.object(msa, "extra");
		String refresh = Text.firstNonBlank(text(msa, "refresh_token"), text(extra, "refresh_token"), text(extra, "refreshToken"));
		String msaAccess = token(msa, "token");
		long msaExp = millis(msa, "exp");
		String access = token(Json.object(json, "ygg"), "token");
		if ("0".equals(access) || "offline".equalsIgnoreCase(access)) {
			access = "";
		}
		if (refresh.isBlank() && access.isBlank()) {
			return null;
		}
		if (uuid == null) {
			uuid = UUID.nameUUIDFromBytes(("prism:" + name + ":" + refresh + access).getBytes());
		}
		if (name == null || name.isBlank()) {
			name = "Microsoft";
		}
		String clientId = Text.firstNonBlank(text(json, "msa-client-id"), text(extra, "client_id"));
		return new Candidate(name, uuid, refresh, access, msaAccess, msaExp, clientId, json.has("active") && json.get("active").getAsBoolean());
	}

	private static String token(JsonObject object, String key) {
		String value = text(object, key);
		return value == null ? "" : value;
	}

	private static String text(JsonObject object, String key) {
		if (object == null || !object.has(key) || object.get(key).isJsonNull()) {
			return null;
		}
		try {
			return object.get(key).getAsString();
		} catch (Exception ignored) {
			return null;
		}
	}

	private static UUID uuid(String raw) {
		if (raw == null || raw.isBlank()) {
			return null;
		}
		String value = raw.trim();
		if (value.length() == 32) {
			value = value.replaceFirst("(.{8})(.{4})(.{4})(.{4})", "$1-$2-$3-$4-");
		}
		try {
			return UUID.fromString(value);
		} catch (Exception ignored) {
			return null;
		}
	}

	private static long millis(JsonObject object, String key) {
		if (object == null || !object.has(key) || object.get(key).isJsonNull()) {
			return 0L;
		}
		try {
			long value = object.get(key).getAsLong();
			return value < 10_000_000_000L ? value * 1000L : value;
		} catch (Exception ignored) {
			return 0L;
		}
	}

	record Candidate(
		String name,
		UUID uuid,
		String refreshToken,
		String accessToken,
		String msaAccess,
		long msaExpireMs,
		String clientId,
		boolean active
	) {
	}
}
