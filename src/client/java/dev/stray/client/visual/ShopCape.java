package dev.stray.client.visual;

import com.mojang.blaze3d.platform.NativeImage;
import dev.stray.Stray;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.core.ClientAsset;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;
import net.minecraft.world.entity.player.PlayerSkin;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.HashSet;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Shared cape shop. Everyone with Stray fetches {@code /capes/{uuid}.png}
 * and head tags from the same request. Both load once per player, then again
 * when you join a server or a singleplayer world.
 */
public final class ShopCape {
	private static final String SHOP_URL = "https://stray.gay";
	private static final int MAX_BYTES = 2 * 1024 * 1024;
	private static final HttpClient HTTP = HttpClient.newBuilder()
		.followRedirects(HttpClient.Redirect.NORMAL)
		.connectTimeout(Duration.ofSeconds(8))
		.build();
	private static final Map<UUID, Slot> SLOTS = new ConcurrentHashMap<>();
	private static volatile String publishStatus = "";
	private static volatile Boolean allowed;
	private static volatile boolean pendingJoin;
	private static volatile boolean refreshing;
	private static volatile long lastRefreshAt;
	private static int publishGen;
	private static final long REFRESH_MS = 5L * 60L * 1000L;

	private ShopCape() {
	}

	public static void onJoin() {
		pendingJoin = true;
	}

	public static void refreshAll() {
		if (shopUrl().isEmpty()) {
			publishStatus = "No cape server";
			return;
		}
		if (refreshing) {
			publishStatus = "Already refreshing…";
			return;
		}
		String wait = refreshWait();
		if (!wait.isEmpty()) {
			publishStatus = "Wait " + wait + " before refreshing again.";
			return;
		}
		Set<UUID> ids = new HashSet<>(SLOTS.keySet());
		UUID self = selfUuid();
		if (self != null) {
			ids.add(self);
		}
		Minecraft client = Minecraft.getInstance();
		if (client.level != null) {
			for (AbstractClientPlayer player : client.level.players()) {
				ids.add(player.getUUID());
			}
		}
		if (ids.isEmpty()) {
			publishStatus = "Join a world to refresh nearby players.";
			return;
		}
		refreshing = true;
		lastRefreshAt = System.currentTimeMillis();
		publishStatus = "Refreshing capes and tags…";
		for (Slot slot : SLOTS.values()) {
			slot.fetched = false;
		}
		for (UUID id : ids) {
			ensure(id, true, true);
		}
	}

	public static String refreshLabel() {
		if (refreshing) {
			return "Refreshing...";
		}
		String wait = refreshWait();
		if (!wait.isEmpty()) {
			return "Refresh in " + wait;
		}
		return "Refresh capes";
	}

	public static boolean refreshReady() {
		return !refreshing && refreshWait().isEmpty();
	}

	private static String refreshWait() {
		if (lastRefreshAt <= 0) {
			return "";
		}
		long left = lastRefreshAt + REFRESH_MS - System.currentTimeMillis();
		if (left <= 0) {
			return "";
		}
		long sec = Math.max(1L, (left + 999L) / 1000L);
		if (sec >= 60L) {
			return ((sec + 59L) / 60L) + "m";
		}
		return sec + "s";
	}

	public static void tick() {
		if (shopUrl().isEmpty()) {
			return;
		}
		flush();
		CapeMisses.saveIfDirty();
		Minecraft client = Minecraft.getInstance();
		if (pendingJoin && client.player != null && client.level != null) {
			pendingJoin = false;
			for (Slot slot : SLOTS.values()) {
				slot.fetched = false;
			}
			for (AbstractClientPlayer player : client.level.players()) {
				ensure(player.getUUID(), true);
			}
		}
		UUID self = selfUuid();
		if (self != null) {
			ensure(self, false);
		}
	}

	public static String publishStatus() {
		return publishStatus;
	}

	public static boolean allowed() {
		return Boolean.TRUE.equals(allowed);
	}

	public static String lockLabel() {
		if (shopUrl().isEmpty()) {
			return "No cape server";
		}
		if (allowed == null) {
			return "Checking cape list…";
		}
		return "uuid not whitelisted";
	}

	public static String tag(UUID uuid) {
		if (uuid == null) {
			return "";
		}
		Slot slot = SLOTS.get(uuid);
		if (slot == null) {
			ensure(uuid, false);
			return "";
		}
		return slot.tag == null ? "" : slot.tag;
	}

	public static boolean hasTag(UUID uuid) {
		return !tag(uuid).isBlank();
	}

	private static void setAllowed(boolean listed) {
		allowed = listed;
	}

	public static PlayerSkin patch(UUID uuid, PlayerSkin skin) {
		if (skin == null || uuid == null) {
			return skin;
		}
		Slot slot = SLOTS.get(uuid);
		if (slot != null && slot.asset != null) {
			// getSkin() is asked for every render; reuse the patched skin until the
			// source skin or cape asset changes.
			if (slot.patched == null || slot.patchedFrom != skin || slot.patchedAsset != slot.asset) {
				slot.patched = new PlayerSkin(skin.body(), slot.asset, skin.elytra(), skin.model(), skin.secure());
				slot.patchedFrom = skin;
				slot.patchedAsset = slot.asset;
			}
			return slot.patched;
		}
		Minecraft client = Minecraft.getInstance();
		if (client.player != null && uuid.equals(client.player.getUUID()) && CustomCape.ready() && allowed()) {
			return CustomCape.patch(skin);
		}
		ensure(uuid, false);
		return skin;
	}

	/** This player is being drawn: moves their cape on when it's an animated one. */
	public static void seen(UUID uuid) {
		Minecraft client = Minecraft.getInstance();
		boolean self = client.player != null && uuid.equals(client.player.getUUID());
		if (self && client.gui.screen() == null && client.options.getCameraType().isFirstPerson()) {
			// 26.3 prepares your own model in first person too, but nobody sees the cape.
			return;
		}
		Slot slot = SLOTS.get(uuid);
		if (slot == null || slot.asset == null) {
			if (self) {
				CustomCape.seen();
			}
			return;
		}
		CapeAnimation animation = slot.animation;
		if (animation != null) {
			animation.seen();
		}
	}

	public static boolean showing(UUID uuid) {
		if (uuid == null) {
			return false;
		}
		Slot slot = SLOTS.get(uuid);
		if (slot != null && slot.asset != null) {
			return true;
		}
		Minecraft client = Minecraft.getInstance();
		return client.player != null && uuid.equals(client.player.getUUID()) && CustomCape.ready() && allowed();
	}

	public static void publish(byte[] png) {
		UUID uuid = selfUuid();
		String base = shopUrl();
		if (uuid == null || base.isEmpty() || png == null || png.length < 24) {
			return;
		}
		int gen = ++publishGen;
		publishStatus = "Publishing cape…";
		Util.nonCriticalIoPool().execute(() -> {
			try {
				HttpRequest request = HttpRequest.newBuilder(URI.create(base + "/api/cape"))
					.timeout(Duration.ofSeconds(12))
					.header("User-Agent", "Stray")
					.header("X-UUID", uuid.toString())
					.PUT(HttpRequest.BodyPublishers.ofInputStream(() -> new ByteArrayInputStream(png)))
					.build();
				HttpResponse<String> response = HTTP.send(request, HttpResponse.BodyHandlers.ofString());
				Minecraft.getInstance().execute(() -> {
					if (gen != publishGen) {
						return;
					}
					if (response.statusCode() < 200 || response.statusCode() >= 300) {
						publishStatus = publishError(response.body(), response.statusCode());
						return;
					}
					publishStatus = "Cape is live for everyone.";
					ensure(uuid, true);
				});
			} catch (Exception exception) {
				Minecraft.getInstance().execute(() -> {
					if (gen == publishGen) {
						publishStatus = "Publish failed";
					}
				});
			}
		});
	}

	public static void unpublish() {
		UUID uuid = selfUuid();
		String base = shopUrl();
		if (uuid == null || base.isEmpty()) {
			return;
		}
		int gen = ++publishGen;
		publishStatus = "Removing shop cape…";
		Util.nonCriticalIoPool().execute(() -> {
			try {
				HttpRequest request = HttpRequest.newBuilder(URI.create(base + "/api/cape"))
					.timeout(Duration.ofSeconds(12))
					.header("User-Agent", "Stray")
					.header("X-UUID", uuid.toString())
					.DELETE()
					.build();
				HTTP.send(request, HttpResponse.BodyHandlers.discarding());
				Minecraft.getInstance().execute(() -> {
					if (gen != publishGen) {
						return;
					}
					Slot old = SLOTS.remove(uuid);
					if (old != null) {
						old.stop();
					}
					Minecraft.getInstance().getTextureManager().release(textureId(uuid));
					publishStatus = "Shop cape removed.";
				});
			} catch (Exception exception) {
				Minecraft.getInstance().execute(() -> {
					if (gen == publishGen) {
						publishStatus = "Could not remove shop cape";
					}
				});
			}
		});
	}

	private static void ensure(UUID uuid, boolean force) {
		ensure(uuid, force, false);
	}

	/**
	 * Looks a player up unless there's no need: when stray.gay has sent who's online, only
	 * Stray users are looked up; otherwise a player who had nothing is not asked again for a
	 * day (unless {@code ignoreMisses}, for Refresh and live change notices). Lookups go out
	 * together in one batch request every few ticks.
	 */
	private static void ensure(UUID uuid, boolean force, boolean ignoreMisses) {
		if (uuid == null || shopUrl().isEmpty()) {
			return;
		}
		Slot slot = SLOTS.computeIfAbsent(uuid, id -> new Slot());
		synchronized (slot) {
			if (slot.kind == Kind.LOADING || slot.kind == Kind.QUEUED) {
				return;
			}
			if (!force && slot.fetched) {
				return;
			}
			boolean self = uuid.equals(selfUuid());
			Boolean strayUser = dev.stray.client.net.StrayLive.isOnline(uuid);
			boolean skip = !self && (Boolean.FALSE.equals(strayUser) || strayUser == null && !ignoreMisses && CapeMisses.recent(uuid));
			if (skip) {
				slot.fetched = true;
				if (slot.kind != Kind.READY) {
					slot.kind = Kind.MISS;
				}
				return;
			}
			slot.kind = Kind.QUEUED;
		}
		QUEUE.add(uuid);
	}

	/** Looks up somebody who isn't around you (the profile viewer), also when they are offline. */
	public static void lookUp(UUID uuid) {
		if (uuid == null || shopUrl().isEmpty()) {
			return;
		}
		Slot slot = SLOTS.computeIfAbsent(uuid, id -> new Slot());
		synchronized (slot) {
			if (slot.kind == Kind.LOADING || slot.kind == Kind.QUEUED || slot.kind == Kind.READY) {
				return;
			}
			slot.kind = Kind.QUEUED;
		}
		QUEUE.add(uuid);
	}

	/** stray.gay sent who's online: the players around you that are Stray users get looked up. */
	public static void onOnlineList() {
		Minecraft client = Minecraft.getInstance();
		if (client.level == null) {
			return;
		}
		for (AbstractClientPlayer player : client.level.players()) {
			if (Boolean.TRUE.equals(dev.stray.client.net.StrayLive.isOnline(player.getUUID()))) {
				Slot slot = SLOTS.get(player.getUUID());
				if (slot == null || slot.kind == Kind.MISS) {
					ensure(player.getUUID(), true, true);
				}
			}
		}
	}

	// ------------------------------------------------------------------ batched lookups

	private static final java.util.concurrent.ConcurrentLinkedQueue<UUID> QUEUE = new java.util.concurrent.ConcurrentLinkedQueue<>();
	private static final int BATCH = 100;
	/** Null until tried; false when stray.gay has no batch endpoint (older server): one request per player. */
	private static volatile Boolean batchWorks;
	private static volatile boolean flushing;
	private static long lastFlush;

	private static void flush() {
		long now = System.currentTimeMillis();
		if (QUEUE.isEmpty() || flushing || now - lastFlush < 250L) {
			return;
		}
		lastFlush = now;
		List<UUID> ids = new ArrayList<>();
		UUID next;
		while (ids.size() < BATCH && (next = QUEUE.poll()) != null) {
			if (!ids.contains(next)) {
				ids.add(next);
			}
		}
		for (UUID id : ids) {
			Slot slot = SLOTS.get(id);
			if (slot != null) {
				synchronized (slot) {
					slot.kind = Kind.LOADING;
				}
			}
		}
		flushing = true;
		Util.nonCriticalIoPool().execute(() -> {
			try {
				if (!Boolean.FALSE.equals(batchWorks) && batch(ids)) {
					return;
				}
				for (UUID id : ids) {
					Slot slot = SLOTS.get(id);
					if (slot != null) {
						download(id, slot);
					}
				}
			} finally {
				flushing = false;
			}
		});
	}

	/** POST /api/capes {"uuids":[...]} → {"players":{"<uuid>":{...}}}; players left out have nothing. */
	private static boolean batch(List<UUID> ids) {
		try {
			com.google.gson.JsonObject body = new com.google.gson.JsonObject();
			com.google.gson.JsonArray array = new com.google.gson.JsonArray();
			for (UUID id : ids) {
				array.add(id.toString());
			}
			body.add("uuids", array);
			HttpRequest request = HttpRequest.newBuilder(URI.create(shopUrl() + "/api/capes"))
				.timeout(Duration.ofSeconds(10))
				.header("User-Agent", "Stray")
				.header("Content-Type", "application/json")
				.POST(HttpRequest.BodyPublishers.ofString(body.toString()))
				.build();
			HttpResponse<String> response = HTTP.send(request, HttpResponse.BodyHandlers.ofString());
			int code = response.statusCode();
			if (code == 404 || code == 405 || code == 501) {
				batchWorks = false;
				return false;
			}
			if (code != 200) {
				for (UUID id : ids) {
					Slot slot = SLOTS.get(id);
					if (slot != null) {
						failKeep(slot);
					}
				}
				return true;
			}
			com.google.gson.JsonObject players = com.google.gson.JsonParser.parseString(response.body()).getAsJsonObject().getAsJsonObject("players");
			batchWorks = true;
			for (UUID id : ids) {
				Slot slot = SLOTS.get(id);
				if (slot == null) {
					continue;
				}
				com.google.gson.JsonElement entry = players == null ? null : players.get(id.toString());
				if (entry == null) {
					entry = players == null ? null : players.get(id.toString().replace("-", ""));
				}
				String answer = entry != null && entry.isJsonObject() ? entry.toString() : "{\"has\":false}";
				Util.nonCriticalIoPool().execute(() -> apply(id, slot, answer));
			}
			return true;
		} catch (Exception exception) {
			return false;
		}
	}

	private static void download(UUID uuid, Slot slot) {
		try {
			String base = shopUrl();
			if (base.isEmpty()) {
				failKeep(slot);
				return;
			}
			HttpRequest meta = HttpRequest.newBuilder(URI.create(base + "/api/cape/" + uuid))
				.timeout(Duration.ofSeconds(8))
				.header("User-Agent", "Stray")
				.GET()
				.build();
			HttpResponse<String> status = HTTP.send(meta, HttpResponse.BodyHandlers.ofString());
			if (status.statusCode() != 200) {
				failKeep(slot);
				return;
			}
			apply(uuid, slot, status.body());
		} catch (Exception exception) {
			failKeep(slot);
		}
	}

	/** One player's answer: tag, wings, chest, skin, shared items and the cape PNG when it changed. */
	private static void apply(UUID uuid, Slot slot, String json) {
		try {
			String base = shopUrl();
			boolean has = json.contains("\"has\":true") || json.contains("\"has\": true");
			String hash = jsonField(json, "hash");
			String tag = jsonField(json, "tag");
			boolean listed = json.contains("\"allowed\":true") || json.contains("\"allowed\": true");
			slot.tag = tag;
			ShopWings.set(uuid, jsonField(json, "wings"), jsonField(json, "wingsRgb"));
			ShopEars.set(uuid, jsonField(json, "ears"), jsonField(json, "earsFur"), jsonField(json, "earsInner"));
			ShopChest.set(
				uuid,
				json.contains("\"chest\":true") || json.contains("\"chest\": true"),
				jsonNumber(json, "chestSize", 1f),
				jsonNumber(json, "chestY", 0f)
			);
			ShopSkin.set(uuid, jsonField(json, "skin"), json.contains("\"skinSlim\":true"));
			if (!uuid.equals(selfUuid())) {
				dev.stray.client.item.custom.SharedCustomize.set(uuid, jsonField(json, "customize"));
			}
			if (uuid.equals(selfUuid())) {
				boolean listedCopy = listed;
				Minecraft.getInstance().execute(() -> setAllowed(listedCopy));
			}
			if (uuid.equals(DevTag.OWNER)) {
				com.google.gson.JsonElement title = com.google.gson.JsonParser.parseString(json).getAsJsonObject().get("devTag");
				Minecraft.getInstance().execute(() -> DevTag.set(title != null && title.isJsonObject() ? title.getAsJsonObject() : null));
			}
			boolean empty = !has && !json.contains("\"devTag\"") && tag.isBlank() && jsonField(json, "wings").isBlank() && jsonField(json, "ears").isBlank() && !json.contains("\"chest\":true")
				&& jsonField(json, "skin").isBlank() && jsonField(json, "customize").isBlank();
			if (empty) {
				CapeMisses.mark(uuid);
			} else {
				CapeMisses.clear(uuid);
			}
			if (!has) {
				missCape(slot);
				return;
			}
			if (!hash.isBlank() && hash.equals(slot.hash) && slot.asset != null) {
				done(slot, Kind.READY);
				return;
			}
			HttpRequest png = HttpRequest.newBuilder(URI.create(base + "/capes/" + uuid + ".png"))
				.timeout(Duration.ofSeconds(10))
				.header("User-Agent", "Stray")
				.GET()
				.build();
			HttpResponse<InputStream> response = HTTP.send(png, HttpResponse.BodyHandlers.ofInputStream());
			byte[] body;
			try (InputStream in = response.body()) {
				body = in == null ? new byte[0] : in.readAllBytes();
			}
			if (response.statusCode() != 200 || !isPng(body)) {
				failKeep(slot);
				return;
			}
			register(uuid, slot, body, hash);
		} catch (Exception exception) {
			failKeep(slot);
		}
	}

	private static void register(UUID uuid, Slot slot, byte[] bytes, String hash) {
		NativeImage image;
		try {
			image = NativeImage.read(bytes);
		} catch (Exception exception) {
			failKeep(slot);
			return;
		}
		NativeImage atlas;
		try {
			atlas = CapeAtlas.toAtlas(image);
		} catch (Exception exception) {
			failKeep(slot);
			return;
		}
		GifDecoder.GifImage gif = CapeGif.animation(bytes);
		Minecraft.getInstance().execute(() -> {
			try {
				// One id per player: registering again frees the previous cape's texture.
				Identifier id = textureId(uuid);
				DynamicTexture texture = new DynamicTexture(() -> "stray-shop-cape-" + uuid, atlas);
				slot.stop();
				Minecraft.getInstance().getTextureManager().register(id, texture);
				slot.animation = CapeAnimation.of(gif, texture);
				slot.asset = new ClientAsset.ResourceTexture(id, id);
				slot.hash = hash == null ? "" : hash;
				done(slot, Kind.READY);
			} catch (Exception exception) {
				atlas.close();
				failKeep(slot);
			}
		});
	}

	private static void missCape(Slot slot) {
		slot.asset = null;
		slot.stop();
		slot.hash = "";
		done(slot, Kind.MISS);
	}

	private static void failKeep(Slot slot) {
		done(slot, slot.asset != null ? Kind.READY : Kind.MISS);
	}

	private static void done(Slot slot, Kind kind) {
		synchronized (slot) {
			slot.kind = kind;
			slot.fetched = true;
		}
		finishRefreshIfIdle();
	}

	private static void finishRefreshIfIdle() {
		if (!refreshing) {
			return;
		}
		for (Slot slot : SLOTS.values()) {
			if (slot.kind == Kind.LOADING || slot.kind == Kind.QUEUED) {
				return;
			}
		}
		refreshing = false;
		if (publishStatus.startsWith("Refreshing")) {
			publishStatus = "Capes and tags updated.";
		}
	}

	private static boolean isPng(byte[] bytes) {
		return bytes != null && bytes.length >= 24 && bytes.length <= MAX_BYTES
			&& (bytes[0] & 0xFF) == 0x89 && bytes[1] == 0x50 && bytes[2] == 0x4E && bytes[3] == 0x47;
	}

	private static String shopUrl() {
		return SHOP_URL;
	}

	private static UUID selfUuid() {
		Minecraft client = Minecraft.getInstance();
		if (client.player != null) {
			return client.player.getUUID();
		}
		try {
			return client.getGameProfile().id();
		} catch (Exception ignored) {
			return null;
		}
	}

	private static String jsonField(String body, String field) {
		if (body == null) {
			return "";
		}
		String needle = "\"" + field + "\"";
		int at = body.indexOf(needle);
		if (at < 0) {
			return "";
		}
		int colon = body.indexOf(':', at + needle.length());
		int start = body.indexOf('"', colon + 1);
		if (colon < 0 || start < 0) {
			return "";
		}
		int end = body.indexOf('"', start + 1);
		return end < 0 ? "" : body.substring(start + 1, end);
	}

	/** A number field from the flat status JSON. */
	private static float jsonNumber(String body, String field, float fallback) {
		if (body == null) {
			return fallback;
		}
		java.util.regex.Matcher m = java.util.regex.Pattern.compile("\"" + field + "\"\\s*:\\s*(-?[0-9.]+)").matcher(body);
		if (!m.find()) {
			return fallback;
		}
		try {
			return Float.parseFloat(m.group(1));
		} catch (NumberFormatException e) {
			return fallback;
		}
	}

	/** Re-reads one player's cosmetics now (the live socket says they changed). */
	public static void reload(UUID uuid) {
		if (uuid == null) {
			return;
		}
		Minecraft client = Minecraft.getInstance();
		boolean near = client.level != null && client.level.getPlayerByUUID(uuid) != null;
		if (near || SLOTS.containsKey(uuid)) {
			ensure(uuid, true, true);
		}
	}

	private static String publishError(String body, int status) {
		String message = jsonField(body, "error");
		return message.isBlank() ? "Publish HTTP " + status : message;
	}

	private enum Kind {
		QUEUED, LOADING, READY, MISS
	}

	private static Identifier textureId(UUID uuid) {
		return Stray.id("shop_cape/" + uuid.toString().replace("-", ""));
	}

	private static final class Slot {
		Kind kind = Kind.MISS;
		ClientAsset.Texture asset;
		String hash = "";
		String tag = "";
		boolean fetched;
		PlayerSkin patched;
		PlayerSkin patchedFrom;
		ClientAsset.Texture patchedAsset;
		/** Plays the cape when it's an animated one. */
		volatile CapeAnimation animation;

		void stop() {
			CapeAnimation playing = animation;
			animation = null;
			if (playing != null) {
				playing.close();
			}
		}
	}
}
