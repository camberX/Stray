package dev.stray.client.net;

import dev.stray.client.util.Text;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.stray.Stray;
import dev.stray.client.config.StrayConfig;
import dev.stray.client.location.SkyblockLocation;
import dev.stray.client.util.Chat;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.ChatFormatting;
import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.WebSocket;
import java.nio.ByteBuffer;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletionStage;
import java.util.regex.Pattern;

/**
 * Global IRC and lobby pings on the existing stray.gay websocket.
 */
public final class StrayLive implements WebSocket.Listener {
	private static final String PATH = "/ws";
	private static final HttpClient HTTP = HttpClient.newBuilder()
		.connectTimeout(Duration.ofSeconds(10))
		.followRedirects(HttpClient.Redirect.NORMAL)
		.build();
	private static final long HELLO_MS = 8_000L;
	private static final long BACKOFF_START = 3_000L;
	private static final long BACKOFF_MAX = 30_000L;
	private static final Style BRACKET = Style.EMPTY.withColor(ChatFormatting.YELLOW);
	private static final Style NAME = Style.EMPTY.withColor(ChatFormatting.AQUA);
	private static final Style TEXT = Style.EMPTY.withColor(ChatFormatting.WHITE);
	private static final Pattern LIVE_ROOM = Pattern.compile("^[A-Za-z0-9_\\-]{1,64}$");

	private static volatile WebSocket socket;
	private static volatile boolean connecting;
	private static volatile long nextConnectAt;
	private static volatile long backoff = BACKOFF_START;
	private static volatile boolean greeted;
	private static volatile long helloAt;
	private static volatile int lastUsers = -1;
	private static volatile int shownUsers = Integer.MIN_VALUE;
	/** Goes up with every connect and disconnect: a connection from an earlier one is no longer wanted. */
	private static int generation;
	private final List<CharSequence> parts = new ArrayList<>();

	/**
	 * Stray users online right now, when stray.gay sends them ("online" in hello, then
	 * {"type":"online","add":[...],"remove":[...]}). Cape lookups are only made for these.
	 * Null while the server hasn't sent a list (older server, or not connected).
	 */
	private static volatile java.util.Set<java.util.UUID> online;

	private StrayLive() {
	}

	public static void init() {
	}

	public static void tick(Minecraft client) {
		if (!wanted()) {
			disconnect();
			return;
		}
		if (client == null || client.player == null) {
			return;
		}
		if (!open()) {
			connect();
			return;
		}
		if (!greeted) {
			if (helloAt == 0L) {
				// It opened while no world was loaded.
				hello(client);
			} else if (System.currentTimeMillis() - helloAt > HELLO_MS) {
				disconnect();
			}
			return;
		}
	}

	public static synchronized void disconnect() {
		generation++;
		greeted = false;
		online = null;
		helloAt = 0L;
		lastUsers = -1;
		shownUsers = Integer.MIN_VALUE;
		connecting = false;
		WebSocket current = socket;
		socket = null;
		if (current != null) {
			try {
				current.sendClose(WebSocket.NORMAL_CLOSURE, "leave");
			} catch (Exception ignored) {
			}
		}
	}

	public static boolean connected() {
		return open() && greeted;
	}

	public static boolean sendIrc(String text) {
		String clean = sanitizeIrc(text);
		if (clean.isEmpty()) {
			tell("Type a message.", ChatFormatting.GRAY);
			return false;
		}
		if (!StrayConfig.get().strayIrcEnabled) {
			tell("Turn on Global IRC in Menus.", ChatFormatting.GRAY);
			return false;
		}
		if (!connected()) {
			tell("IRC is not connected yet.", ChatFormatting.GRAY);
			return false;
		}
		JsonObject payload = new JsonObject();
		payload.addProperty("type", "irc");
		payload.addProperty("text", clean);
		send(payload);
		return true;
	}

	public static boolean requestUsers() {
		if (!connected()) {
			tell("IRC is not connected yet.", ChatFormatting.GRAY);
			return false;
		}
		shownUsers = Integer.MIN_VALUE;
		JsonObject payload = new JsonObject();
		payload.addProperty("type", "users");
		send(payload);
		if (lastUsers >= 0) {
			showUsers(lastUsers);
		}
		return true;
	}

	/** Hypixel lobby id, else the server address, else the singleplayer world. */
	public static String roomId() {
		return roomId(Minecraft.getInstance());
	}

	static String roomId(Minecraft client) {
		String hypixel = SkyblockLocation.server == null ? "" : SkyblockLocation.server.trim();
		if (LIVE_ROOM.matcher(hypixel).matches()) {
			return hypixel;
		}
		if (client == null) {
			return "world";
		}
		if (client.isLocalServer()) {
			return slug("sp-" + localWorldName(client));
		}
		ServerData data = client.getCurrentServer();
		if (data != null) {
			String ip = data.ip == null ? "" : data.ip.trim();
			if (!ip.isEmpty()) {
				return slug("mp-" + ip);
			}
			String name = data.name == null ? "" : data.name.trim();
			if (!name.isEmpty()) {
				return slug("mp-" + name);
			}
		}
		return "world";
	}

	private static String localWorldName(Minecraft client) {
		IntegratedServer server = client.getSingleplayerServer();
		if (server != null) {
			String name = server.getWorldData().getLevelName();
			if (name != null && !name.isBlank()) {
				return name.trim();
			}
		}
		return "singleplayer";
	}

	static String slug(String raw) {
		if (raw == null || raw.isBlank()) {
			return "world";
		}
		StringBuilder out = new StringBuilder(raw.length());
		boolean dash = false;
		for (int i = 0; i < raw.length(); i++) {
			char c = raw.charAt(i);
			if (c >= 'A' && c <= 'Z') {
				c += 32;
			}
			if (c >= 'a' && c <= 'z' || c >= '0' && c <= '9' || c == '_' || c == '-') {
				out.append(c);
				dash = false;
			} else if (!dash && !out.isEmpty()) {
				out.append('-');
				dash = true;
			}
		}
		while (!out.isEmpty() && out.charAt(out.length() - 1) == '-') {
			out.setLength(out.length() - 1);
		}
		String slug = out.isEmpty() ? "world" : out.toString();
		if (LIVE_ROOM.matcher(slug).matches()) {
			return slug;
		}
		if (slug.length() > 64) {
			String hash = Integer.toHexString(raw.hashCode());
			int keep = Math.max(8, 64 - 1 - hash.length());
			slug = slug.substring(0, keep) + "-" + hash;
		}
		return LIVE_ROOM.matcher(slug).matches() ? slug : "world";
	}

	/** Always: besides IRC and pings, the socket brings live cosmetic changes (capes, skins...). */
	private static boolean wanted() {
		return true;
	}

	private static boolean open() {
		WebSocket current = socket;
		return current != null && !current.isInputClosed() && !current.isOutputClosed();
	}

	private static synchronized void connect() {
		if (connecting || open()) {
			return;
		}
		long now = System.currentTimeMillis();
		if (now < nextConnectAt) {
			return;
		}
		Minecraft client = Minecraft.getInstance();
		if (client.player == null) {
			return;
		}
		connecting = true;
		nextConnectAt = now + backoff;
		int mine = ++generation;
		try {
			HTTP.newWebSocketBuilder()
				.header("User-Agent", userAgent())
				.buildAsync(URI.create(wsUrl()), new StrayLive())
				.whenComplete((ws, error) -> connected(client, mine, ws, error));
		} catch (Exception e) {
			connecting = false;
			socket = null;
			backoff = Math.min(BACKOFF_MAX, backoff * 2L);
			Stray.LOGGER.debug("Stray live websocket failed", e);
		}
	}

	private static synchronized void connected(Minecraft client, int mine, WebSocket ws, Throwable error) {
		if (mine != generation) {
			// Left the world meanwhile: nothing would ever close this one.
			if (ws != null) {
				ws.abort();
			}
			return;
		}
		connecting = false;
		if (error != null) {
			socket = null;
			backoff = Math.min(BACKOFF_MAX, backoff * 2L);
			Stray.LOGGER.debug("Stray live websocket failed", error);
			return;
		}
		socket = ws;
		backoff = BACKOFF_START;
		hello(client);
	}

	/** The connection is gone. A late goodbye from an older one must not touch the current one. */
	private static synchronized void lost(WebSocket gone) {
		if (gone != socket) {
			return;
		}
		socket = null;
		greeted = false;
		online = null;
		helloAt = 0L;
		lastUsers = -1;
		shownUsers = Integer.MIN_VALUE;
	}

	private static void hello(Minecraft client) {
		if (client.player == null) {
			return;
		}
		String name = client.player.getGameProfile().name();
		UUID uuid = client.player.getUUID();
		JsonObject payload = new JsonObject();
		payload.addProperty("type", "hello");
		payload.addProperty("name", name == null ? "" : name);
		payload.addProperty("uuid", uuid == null ? "" : uuid.toString());
		payload.addProperty("version", modVersion());
		helloAt = System.currentTimeMillis();
		send(payload);
	}


	private static void send(JsonObject payload) {
		WebSocket current = socket;
		if (current == null || payload == null) {
			return;
		}
		try {
			current.sendText(payload.toString(), true);
		} catch (Exception ignored) {
		}
	}

	@Override
	public CompletionStage<?> onText(WebSocket webSocket, CharSequence data, boolean last) {
		parts.add(data.toString());
		if (last) {
			String raw = String.join("", parts);
			parts.clear();
			if (webSocket == socket) {
				handle(raw);
			}
		}
		webSocket.request(1);
		return null;
	}

	@Override
	public CompletionStage<?> onPing(WebSocket webSocket, ByteBuffer message) {
		return WebSocket.Listener.super.onPing(webSocket, message);
	}

	@Override
	public CompletionStage<?> onClose(WebSocket webSocket, int statusCode, String reason) {
		lost(webSocket);
		return WebSocket.Listener.super.onClose(webSocket, statusCode, reason);
	}

	@Override
	public void onError(WebSocket webSocket, Throwable error) {
		Stray.LOGGER.debug("Stray live websocket error", error);
		lost(webSocket);
	}

	private static void handle(String raw) {
		try {
			JsonObject json = JsonParser.parseString(raw).getAsJsonObject();
			if (!json.has("type") || !json.get("type").isJsonPrimitive()) {
				return;
			}
			String type = json.get("type").getAsString();
			Minecraft client = Minecraft.getInstance();
			switch (type) {
				case "hello" -> client.execute(() -> onHello(json));
				case "irc" -> client.execute(() -> onIrc(json));
				case "users" -> client.execute(() -> onUsers(json));
				case "online" -> client.execute(() -> onOnline(json));
				case "history" -> client.execute(() -> onHistory(json));
				case "error" -> client.execute(() -> onErrorMessage(json));
				case "chess" -> client.execute(() -> dev.stray.client.chess.ChessNet.onChallenge(json));
				case "cosmetic" -> {
					// Someone changed their cape / wings / ears / chest / skin: re-read just them.
					if (json.has("uuid")) {
						try {
							java.util.UUID changed = java.util.UUID.fromString(json.get("uuid").getAsString());
							client.execute(() -> dev.stray.client.visual.ShopCape.reload(changed));
						} catch (IllegalArgumentException ignored) {
						}
					}
				}
				default -> {
				}
			}
		} catch (Exception e) {
			Stray.LOGGER.debug("Stray live parse failed", e);
		}
	}

	private static void onHello(JsonObject json) {
		greeted = json.has("ok") && json.get("ok").getAsBoolean();
		if (greeted && json.has("online") && json.get("online").isJsonArray()) {
			java.util.Set<java.util.UUID> set = java.util.concurrent.ConcurrentHashMap.newKeySet();
			for (JsonElement element : json.get("online").getAsJsonArray()) {
				java.util.UUID id = uuidOf(element);
				if (id != null) {
					set.add(id);
				}
			}
			online = set;
			dev.stray.client.visual.ShopCape.onOnlineList();
		}
		int n = jsonNumber(json, "users");
		if (n >= 0) {
			lastUsers = n;
		}
	}

	private static void onOnline(JsonObject json) {
		java.util.Set<java.util.UUID> set = online;
		if (set == null) {
			return;
		}
		if (json.has("remove") && json.get("remove").isJsonArray()) {
			for (JsonElement element : json.get("remove").getAsJsonArray()) {
				java.util.UUID id = uuidOf(element);
				if (id != null) {
					set.remove(id);
				}
			}
		}
		if (json.has("add") && json.get("add").isJsonArray()) {
			for (JsonElement element : json.get("add").getAsJsonArray()) {
				java.util.UUID id = uuidOf(element);
				if (id != null && set.add(id)) {
					dev.stray.client.visual.ShopCape.reload(id);
				}
			}
		}
	}

	private static java.util.UUID uuidOf(JsonElement element) {
		try {
			if (element == null || !element.isJsonPrimitive()) {
				return null;
			}
			String raw = element.getAsString().trim();
			if (raw.length() == 32) {
				raw = raw.replaceFirst("(\\w{8})(\\w{4})(\\w{4})(\\w{4})(\\w{12})", "$1-$2-$3-$4-$5");
			}
			return java.util.UUID.fromString(raw);
		} catch (IllegalArgumentException exception) {
			return null;
		}
	}

	/** True/false once stray.gay has said who's online; null when it hasn't (look everyone up). */
	public static Boolean isOnline(java.util.UUID uuid) {
		java.util.Set<java.util.UUID> set = online;
		if (set == null || !greeted || !open()) {
			return null;
		}
		return set.contains(uuid);
	}

	private static void onHistory(JsonObject json) {
		if (!StrayConfig.get().strayIrcEnabled || !json.has("messages") || !json.get("messages").isJsonArray()) {
			return;
		}
		JsonArray array = json.get("messages").getAsJsonArray();
		for (JsonElement element : array) {
			if (element.isJsonObject()) {
				onIrc(element.getAsJsonObject());
			}
		}
	}

	private static void onIrc(JsonObject json) {
		if (!StrayConfig.get().strayIrcEnabled) {
			return;
		}
		String name = text(json, "name");
		String body = text(json, "text");
		if (name.isEmpty() || body.isEmpty()) {
			return;
		}
		Minecraft client = Minecraft.getInstance();
		if (client.player == null || client.gui == null) {
			return;
		}
		MutableComponent line = Component.empty();
		line.append(Component.literal("[").setStyle(BRACKET));
		line.append(Component.literal("IRC").setStyle(BRACKET));
		line.append(Component.literal("] ").setStyle(BRACKET));
		line.append(Component.literal(name).setStyle(NAME));
		line.append(Component.literal(": ").setStyle(TEXT));
		line.append(Component.literal(body).setStyle(TEXT));
		client.gui.hud.getChat().addClientSystemMessage(line);
	}

	private static void onUsers(JsonObject json) {
		int n = jsonNumber(json, "users");
		if (n >= 0) {
			lastUsers = n;
			showUsers(n);
		}
	}

	private static void showUsers(int n) {
		if (n == shownUsers) {
			return;
		}
		shownUsers = n;
		Minecraft client = Minecraft.getInstance();
		if (client.player == null || client.gui == null) {
			return;
		}
		MutableComponent line = Component.empty();
		line.append(Component.literal("[").setStyle(BRACKET));
		line.append(Component.literal("IRC").setStyle(BRACKET));
		line.append(Component.literal("] ").setStyle(BRACKET));
		line.append(Component.literal(n == 1 ? "1 user online" : n + " users online").setStyle(TEXT));
		client.gui.hud.getChat().addClientSystemMessage(line);
	}

	private static int jsonNumber(JsonObject json, String key) {
		if (!json.has(key) || !json.get(key).isJsonPrimitive()) {
			return -1;
		}
		try {
			return json.get(key).getAsInt();
		} catch (RuntimeException ignored) {
			return -1;
		}
	}

	private static void onErrorMessage(JsonObject json) {
		String message = text(json, "message");
		if (!message.isEmpty()) {
			tell(message, ChatFormatting.RED);
		}
	}

	private static String text(JsonObject json, String key) {
		if (!json.has(key) || !json.get(key).isJsonPrimitive()) {
			return "";
		}
		String value = json.get(key).getAsString();
		return value == null ? "" : value.trim();
	}

	static String sanitizeIrc(String text) {
		if (text == null) {
			return "";
		}
		String clean = Text.strip(text.replace('\n', ' ').replace('\r', ' ')).trim();
		if (clean.length() > 180) {
			clean = clean.substring(0, 180);
		}
		return clean;
	}

	private static String wsUrl() {
		String base = "https://stray.gay";
		if (base.startsWith("https://")) {
			return "wss://" + base.substring("https://".length()) + PATH;
		}
		if (base.startsWith("http://")) {
			return "ws://" + base.substring("http://".length()) + PATH;
		}
		return "wss://stray.gay" + PATH;
	}

	private static String userAgent() {
		return "Stray/" + modVersion() + " (" + SharedConstants.getCurrentVersion().name() + ")";
	}

	private static String modVersion() {
		return FabricLoader.getInstance()
			.getModContainer("stray")
			.map(container -> container.getMetadata().getVersion().getFriendlyString())
			.orElse("dev");
	}

	static void tell(String text, ChatFormatting color) {
		Minecraft client = Minecraft.getInstance();
		if (client.player == null) {
			return;
		}
		client.player.sendSystemMessage(
			Chat.line(Component.literal(text).withStyle(color))
		);
	}
}
