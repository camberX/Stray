/*
 * Based on NoammAddons Loader by Noamm9 (BSD-3-Clause, see LICENSE-NoammAddons-Loader).
 */
package dev.stray.loader;

import net.fabricmc.loader.impl.lib.gson.JsonReader;

import java.io.IOException;
import java.io.StringReader;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/** One Stray jar from a GitHub release: the release tag, the file and its SHA-256. */
record Release(String tag, String name, String url, String digest) {
	/**
	 * The newest published release (not a draft or pre-release) with a jar for this Minecraft
	 * version and edition, from GitHub's release list (newest first). Null if there is none.
	 */
	@SuppressWarnings("unchecked")
	static Release newest(String json, String minecraft, boolean legit) throws IOException {
		var file = pattern(minecraft, legit, false);
		var releases = (List<Object>) read(new JsonReader(new StringReader(json)));
		if (releases == null) {
			return null;
		}
		for (Object entry : releases) {
			var release = (Map<String, Object>) entry;
			if (Boolean.TRUE.equals(release.get("draft")) || Boolean.TRUE.equals(release.get("prerelease"))) {
				continue;
			}
			var found = jar(release, file);
			if (found != null) {
				return found;
			}
		}
		return null;
	}

	/**
	 * The dev build's jar for this Minecraft version and edition from the "dev" pre-release (one
	 * release object, which CI refills on every push to multiversion). Null if it has none.
	 */
	@SuppressWarnings("unchecked")
	static Release dev(String json, String minecraft, boolean legit) throws IOException {
		var release = (Map<String, Object>) read(new JsonReader(new StringReader(json)));
		return release == null ? null : jar(release, pattern(minecraft, legit, true));
	}

	/** stray-mc26.3-1.6.15.jar, stray-legit-mc..., stray-dev-mc..., stray-legit-dev-mc... */
	private static Pattern pattern(String minecraft, boolean legit, boolean dev) {
		String prefix = "stray" + (legit ? "-legit" : "") + (dev ? "-dev" : "") + "-mc";
		return Pattern.compile("^" + prefix + Pattern.quote(minecraft) + "-[0-9][0-9A-Za-z.+-]*\\.jar$");
	}

	@SuppressWarnings("unchecked")
	private static Release jar(Map<String, Object> release, Pattern file) {
		var assets = (List<Object>) release.getOrDefault("assets", List.of());
		for (Object item : assets) {
			var asset = (Map<String, Object>) item;
			var name = (String) asset.get("name");
			var digest = (String) asset.get("digest");
			var url = (String) asset.get("browser_download_url");
			if (name == null || url == null || digest == null || !file.matcher(name).matches()) {
				continue;
			}
			return new Release((String) release.get("tag_name"), name, url, digest);
		}
		return null;
	}

	static Object read(JsonReader reader) throws IOException {
		return switch (reader.peek()) {
			case BEGIN_OBJECT -> {
				Map<String, Object> map = new LinkedHashMap<>();
				reader.beginObject();
				while (reader.hasNext()) {
					map.put(reader.nextName(), read(reader));
				}
				reader.endObject();
				yield map;
			}
			case BEGIN_ARRAY -> {
				List<Object> list = new ArrayList<>();
				reader.beginArray();
				while (reader.hasNext()) {
					list.add(read(reader));
				}
				reader.endArray();
				yield list;
			}
			case BOOLEAN -> reader.nextBoolean();
			case NULL -> {
				reader.nextNull();
				yield null;
			}
			default -> reader.nextString();
		};
	}

	/** The SHA-256 as hex, without GitHub's "sha256:" prefix. */
	String sha256() {
		return digest.replaceFirst("^sha256:", "");
	}
}
