package dev.stray.client.visual;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.serialization.JsonOps;
import dev.stray.Stray;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * NoammAddons' player cosmetics (used with noamm's permission): custom name, size, halo, dragon
 * wings and badges, from the same public list NoammAddons reads. Only the profile viewer shows
 * them, and the list is only fetched once a profile is looked at.
 */
public final class NoammCosmetics {
	private static final Logger LOGGER = LoggerFactory.getLogger("Stray-NoammCosmetics");
	private static final String PEOPLE = "https://api.noamm.org/cosmeticPeople.json";
	private static final String BADGES = "https://api.noamm.org/badges.json";
	private static final long FRESH_MS = 10 * 60_000L;
	private static final long RETRY_MS = 60_000L;
	private static final float MAX_SIZE = 3f;
	private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8)).build();

	/** One player's cosmetics; {@code name}, {@code size}, {@code halo} and {@code wings} are null when they have none. */
	public record Look(Component name, float[] size, Integer halo, Float wings, List<Identifier> badges) {
	}

	private static volatile Map<UUID, Look> people = Map.of();
	private static volatile long nextFetch;
	private static volatile boolean loading;
	private static boolean keyLooked;
	private static Object profileKey;

	private NoammCosmetics() {
	}

	/** That player's cosmetics, or null for none (or not loaded yet). */
	public static Look get(UUID uuid) {
		if (uuid == null) {
			return null;
		}
		if (!loading && System.currentTimeMillis() >= nextFetch) {
			loading = true;
			Util.nonCriticalIoPool().execute(NoammCosmetics::load);
		}
		return people.get(uuid);
	}

	private static void load() {
		boolean ok = false;
		try {
			Map<String, Identifier> badges = Map.of();
			try {
				badges = badges(json(BADGES));
			} catch (Exception e) {
				LOGGER.warn("Badges unavailable: {}", e.toString());
			}
			Map<UUID, Look> out = new HashMap<>();
			for (Map.Entry<String, JsonElement> entry : json(PEOPLE).entrySet()) {
				try {
					out.put(UUID.fromString(entry.getKey()), look(entry.getValue().getAsJsonObject(), badges));
				} catch (RuntimeException ignored) {
					// One broken entry must not lose the others.
				}
			}
			people = Map.copyOf(out);
			ok = true;
		} catch (Exception e) {
			LOGGER.warn("Cosmetics unavailable: {}", e.toString());
		} finally {
			nextFetch = System.currentTimeMillis() + (ok ? FRESH_MS : RETRY_MS);
			loading = false;
		}
	}

	private static JsonObject json(String url) throws Exception {
		HttpRequest request = HttpRequest.newBuilder(URI.create(url))
			.timeout(Duration.ofSeconds(15))
			.header("User-Agent", "Stray")
			.GET()
			.build();
		HttpResponse<String> response = HTTP.send(request, HttpResponse.BodyHandlers.ofString());
		if (response.statusCode() != 200) {
			throw new IllegalStateException("HTTP " + response.statusCode());
		}
		return JsonParser.parseString(response.body()).getAsJsonObject();
	}

	private static Look look(JsonObject json, Map<String, Identifier> badges) {
		Component name = null;
		if (has(json, "name") && !json.get("name").getAsString().isBlank()) {
			name = ComponentSerialization.CODEC
				.parse(JsonOps.INSTANCE, JsonParser.parseString(json.get("name").getAsString()))
				.result()
				.orElse(null);
		}
		float x = size(json, "sizeX");
		float y = size(json, "sizeY");
		float z = size(json, "sizeZ");
		List<Identifier> worn = new ArrayList<>();
		if (has(json, "badges")) {
			for (JsonElement id : json.getAsJsonArray("badges")) {
				Identifier texture = badges.get(id.getAsString());
				if (texture != null) {
					worn.add(texture);
				}
			}
		}
		return new Look(
			name,
			x == 1f && y == 1f && z == 1f ? null : new float[] {x, y, z},
			has(json, "halo") ? json.get("halo").getAsInt() : null,
			has(json, "dragonWings") ? Math.max(0f, Math.min(MAX_SIZE, json.get("dragonWings").getAsFloat())) : null,
			List.copyOf(worn)
		);
	}

	private static boolean has(JsonObject json, String key) {
		return json.has(key) && !json.get(key).isJsonNull();
	}

	private static float size(JsonObject json, String key) {
		float v = has(json, key) ? json.get(key).getAsFloat() : 1f;
		return Float.isFinite(v) && v != 0f ? Math.max(-MAX_SIZE, Math.min(MAX_SIZE, v)) : 1f;
	}

	private static Map<String, Identifier> badges(JsonObject json) {
		Map<String, Identifier> out = new HashMap<>();
		for (Map.Entry<String, JsonElement> entry : json.entrySet()) {
			try {
				byte[] png = Base64.getDecoder().decode(entry.getValue().getAsJsonObject().get("image").getAsString());
				NativeImage image = NativeImage.read(png);
				Identifier id = Stray.id("noamm_badge/" + entry.getKey().toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_]", "_"));
				Minecraft.getInstance().execute(() ->
					Minecraft.getInstance().getTextureManager().register(id, new DynamicTexture(() -> "stray-noamm-badge", image)));
				out.put(entry.getKey(), id);
			} catch (Exception ignored) {
				// A badge that can't be read is left out.
			}
		}
		return out;
	}

	/**
	 * With NoammAddons installed, a model made from your own player also carries your own
	 * NoammAddons cosmetics. Takes them off, so somebody else's preview doesn't wear them.
	 */
	@SuppressWarnings({"unchecked", "rawtypes"})
	public static void detach(AvatarRenderState state) {
		if (!keyLooked) {
			keyLooked = true;
			if (FabricLoader.getInstance().isModLoaded("noammaddons")) {
				try {
					Class<?> type = Class.forName("com.github.noamm9.features.impl.dev.Cosmetics");
					profileKey = type.getMethod("getGAME_PROFILE_KEY").invoke(type.getField("INSTANCE").get(null));
				} catch (ReflectiveOperationException | LinkageError e) {
					LOGGER.warn("NoammAddons changed, its cosmetics can't be taken off previews: {}", e.toString());
				}
			}
		}
		if (profileKey instanceof net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey key) {
			((net.fabricmc.fabric.api.client.rendering.v1.FabricRenderState) state).setData(key, null);
		}
	}
}
