package dev.stray.client.visual;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.platform.NativeImage;
import dev.stray.Stray;
import dev.stray.client.item.custom.SharedCustomize;
import dev.stray.client.net.StrayLive;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.core.ClientAsset;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;
import net.minecraft.world.entity.player.PlayerSkin;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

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
	private static int publishGen;

	private ShopCape() {
	}

	public static void onJoin() {
		pendingJoin = true;
	}

	public static void tick() {
		flush();
		CapeMisses.saveIfDirty();
		Minecraft client = Minecraft.getInstance();
		if (pendingJoin && client.player != null && client.level != null) {
			pendingJoin = false;
			SLOTS.values().forEach(slot -> slot.fetched = false);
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

	public static String tag(UUID uuid) {
		if (uuid == null) {
			return "";
		}
		Slot slot = SLOTS.get(uuid);
		if (slot == null) {
			ensure(uuid, false);
		}
		return slot == null ? "" : slot.tag;
	}

	public static boolean hasTag(UUID uuid) {
		return !tag(uuid).isBlank();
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
		if (ownCustom(uuid)) {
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
		return slot != null && slot.asset != null || ownCustom(uuid);
	}

	/** Whether this is you, wearing a cape that isn't on stray.gay (yet). */
	private static boolean ownCustom(UUID uuid) {
		Minecraft client = Minecraft.getInstance();
		return client.player != null && uuid.equals(client.player.getUUID()) && CustomCape.ready() && allowed();
	}

	public static void publish(byte[] png) {
		UUID uuid = selfUuid();
		if (uuid == null || png == null || png.length < 24) {
			return;
		}
		int gen = ++publishGen;
		publishStatus = "Publishing cape…";
		Util.nonCriticalIoPool().execute(() -> {
			try {
				HttpRequest request = capeRequest(uuid)
					.PUT(HttpRequest.BodyPublishers.ofInputStream(() -> new ByteArrayInputStream(png)))
					.build();
				HttpResponse<String> response = HTTP.send(request, HttpResponse.BodyHandlers.ofString());
				published(gen, () -> {
					if (response.statusCode() < 200 || response.statusCode() >= 300) {
						publishStatus = publishError(response.body(), response.statusCode());
						return;
					}
					publishStatus = "Cape is live for everyone.";
					ensure(uuid, true);
				});
			} catch (Exception exception) {
				published(gen, () -> publishStatus = "Publish failed");
			}
		});
	}

	private static HttpRequest.Builder capeRequest(UUID uuid) {
		return Images.request(SHOP_URL + "/api/cape", 12).header("X-UUID", uuid.toString());
	}

	/** Runs on the game thread, unless another publish or removal was started since. */
	private static void published(int gen, Runnable then) {
		Minecraft.getInstance().execute(() -> {
			if (gen == publishGen) {
				then.run();
			}
		});
	}

	public static void unpublish() {
		UUID uuid = selfUuid();
		if (uuid == null) {
			return;
		}
		int gen = ++publishGen;
		publishStatus = "Removing shop cape…";
		Util.nonCriticalIoPool().execute(() -> {
			try {
				HTTP.send(capeRequest(uuid).DELETE().build(), HttpResponse.BodyHandlers.discarding());
				published(gen, () -> {
					Slot old = SLOTS.remove(uuid);
					if (old != null) {
						old.stop();
					}
					Minecraft.getInstance().getTextureManager().release(textureId(uuid));
					publishStatus = "Shop cape removed.";
				});
			} catch (Exception exception) {
				published(gen, () -> publishStatus = "Could not remove shop cape");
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
		if (uuid == null) {
			return;
		}
		Slot slot = SLOTS.computeIfAbsent(uuid, id -> new Slot());
		synchronized (slot) {
			if (slot.busy() || !force && slot.fetched) {
				return;
			}
			boolean self = uuid.equals(selfUuid());
			Boolean strayUser = StrayLive.isOnline(uuid);
			if (!self && (Boolean.FALSE.equals(strayUser) || strayUser == null && !ignoreMisses && CapeMisses.recent(uuid))) {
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
		if (uuid == null) {
			return;
		}
		Slot slot = SLOTS.computeIfAbsent(uuid, id -> new Slot());
		synchronized (slot) {
			if (slot.busy() || slot.kind == Kind.READY) {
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
			if (Boolean.TRUE.equals(StrayLive.isOnline(player.getUUID()))) {
				Slot slot = SLOTS.get(player.getUUID());
				if (slot == null || slot.kind == Kind.MISS) {
					ensure(player.getUUID(), true, true);
				}
			}
		}
	}

	// ------------------------------------------------------------------ batched lookups

	private static final ConcurrentLinkedQueue<UUID> QUEUE = new ConcurrentLinkedQueue<>();
	private static final int BATCH = 100;
	/** False when stray.gay turned out to have no batch endpoint (older server): one request per player. */
	private static volatile boolean batchWorks = true;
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
				if (batchWorks && batch(ids)) {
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
			JsonObject body = new JsonObject();
			JsonArray array = new JsonArray();
			for (UUID id : ids) {
				array.add(id.toString());
			}
			body.add("uuids", array);
			HttpRequest request = Images.request(SHOP_URL + "/api/capes", 10)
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
			JsonObject players = JsonParser.parseString(response.body()).getAsJsonObject().getAsJsonObject("players");
			for (UUID id : ids) {
				Slot slot = SLOTS.get(id);
				if (slot == null) {
					continue;
				}
				JsonElement entry = players == null ? null : players.get(id.toString());
				if (entry == null && players != null) {
					entry = players.get(id.toString().replace("-", ""));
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
			HttpRequest meta = Images.request(SHOP_URL + "/api/cape/" + uuid, 8).build();
			HttpResponse<String> status = HTTP.send(meta, HttpResponse.BodyHandlers.ofString());
			if (status.statusCode() != 200) {
				failKeep(slot);
			} else {
				apply(uuid, slot, status.body());
			}
		} catch (Exception exception) {
			failKeep(slot);
		}
	}

	/** One player's answer: tag, wings, chest, skin, shared items and the cape PNG when it changed. */
	private static void apply(UUID uuid, Slot slot, String json) {
		try {
			boolean has = jsonTrue(json, "has");
			String hash = jsonField(json, "hash");
			String tag = jsonField(json, "tag");
			String wings = jsonField(json, "wings");
			String ears = jsonField(json, "ears");
			String skin = jsonField(json, "skin");
			String customize = jsonField(json, "customize");
			slot.tag = tag;
			ShopWings.set(uuid, wings, jsonField(json, "wingsRgb"));
			ShopEars.set(uuid, ears, jsonField(json, "earsFur"), jsonField(json, "earsInner"));
			ShopChest.set(uuid, jsonTrue(json, "chest"), jsonNumber(json, "chestSize", 1f), jsonNumber(json, "chestY", 0f));
			ShopSkin.set(uuid, skin, json.contains("\"skinSlim\":true"));
			if (uuid.equals(selfUuid())) {
				boolean listed = jsonTrue(json, "allowed");
				Minecraft.getInstance().execute(() -> allowed = listed);
			} else {
				SharedCustomize.set(uuid, customize);
			}
			if (uuid.equals(DevTag.OWNER)) {
				JsonElement title = JsonParser.parseString(json).getAsJsonObject().get("devTag");
				Minecraft.getInstance().execute(() -> DevTag.set(title != null && title.isJsonObject() ? title.getAsJsonObject() : null));
			}
			boolean empty = !has && !json.contains("\"devTag\"") && tag.isBlank() && wings.isBlank() && ears.isBlank() && !json.contains("\"chest\":true")
				&& skin.isBlank() && customize.isBlank();
			if (empty) {
				CapeMisses.mark(uuid);
			} else {
				CapeMisses.clear(uuid);
			}
			if (!has) {
				slot.asset = null;
				slot.stop();
				slot.hash = "";
				done(slot, Kind.MISS);
				return;
			}
			if (!hash.isBlank() && hash.equals(slot.hash) && slot.asset != null) {
				done(slot, Kind.READY);
				return;
			}
			HttpRequest png = Images.request(SHOP_URL + "/capes/" + uuid + ".png", 10).build();
			HttpResponse<InputStream> response = HTTP.send(png, HttpResponse.BodyHandlers.ofInputStream());
			byte[] body;
			try (InputStream in = response.body()) {
				body = in == null ? new byte[0] : in.readAllBytes();
			}
			if (response.statusCode() != 200 || body.length < 24 || body.length > MAX_BYTES || !Images.isPng(body)) {
				failKeep(slot);
				return;
			}
			register(uuid, slot, body, hash);
		} catch (Exception exception) {
			failKeep(slot);
		}
	}

	private static void register(UUID uuid, Slot slot, byte[] bytes, String hash) {
		NativeImage atlas;
		try {
			atlas = CapeAtlas.toAtlas(NativeImage.read(bytes));
		} catch (Exception exception) {
			failKeep(slot);
			return;
		}
		GifDecoder.GifImage gif = CapeGif.animation(bytes);
		Minecraft.getInstance().execute(() -> {
			try {
				DynamicTexture texture = new DynamicTexture(() -> "stray-shop-cape-" + uuid, atlas);
				slot.stop();
				slot.asset = Images.register(textureId(uuid), texture);
				slot.animation = CapeAnimation.of(gif, texture);
				slot.hash = hash;
				done(slot, Kind.READY);
			} catch (Exception exception) {
				atlas.close();
				failKeep(slot);
			}
		});
	}

	private static void failKeep(Slot slot) {
		done(slot, slot.asset != null ? Kind.READY : Kind.MISS);
	}

	private static void done(Slot slot, Kind kind) {
		synchronized (slot) {
			slot.kind = kind;
			slot.fetched = true;
		}
	}

	/** Your own UUID, null when the game has no profile. */
	static UUID selfUuid() {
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

	private static boolean jsonTrue(String body, String field) {
		return body.contains("\"" + field + "\":true") || body.contains("\"" + field + "\": true");
	}

	/** A number field from the flat status JSON. */
	private static float jsonNumber(String body, String field, float fallback) {
		Matcher m = Pattern.compile("\"" + field + "\"\\s*:\\s*(-?[0-9.]+)").matcher(body);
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
		return Images.playerTexture("shop_cape", uuid);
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

		boolean busy() {
			return kind == Kind.LOADING || kind == Kind.QUEUED;
		}
	}
}
