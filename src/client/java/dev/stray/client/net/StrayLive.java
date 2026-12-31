package dev.stray.client.net;

import dev.stray.client.util.Json;
import dev.stray.client.util.Text;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.stray.Stray;
import dev.stray.client.config.StrayConfig;
import dev.stray.client.util.Chat;
import dev.stray.client.util.Utils;
import dev.stray.client.visual.ShopCape;
import net.minecraft.ChatFormatting;
import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.WebSocket;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Global IRC and lobby pings on the existing stray.gay websocket.
 */
public final class StrayLive implements WebSocket.Listener {
	private static final URI SOCKET = URI.create("wss://stray.gay/ws");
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
	private static volatile Set<UUID> online;

	private StrayLive() {
	}

	public static void tick(Minecraft client) {
		if (client.player == null) {
			return;
		}
		if (!open()) {
			connect(client);
		} else if (!greeted) {
			if (helloAt == 0L) {
				// It opened while no world was loaded.
				hello(client);
			} else if (System.currentTimeMillis() - helloAt > HELLO_MS) {
				disconnect();
			}
		}
	}

	public static synchronized void disconnect() {
		generation++;
		connecting = false;
		WebSocket current = socket;
		reset();
		if (current != null) {
			try {
				current.sendClose(WebSocket.NORMAL_CLOSURE, "leave");
			} catch (Exception ignored) {
			}
		}
	}

	private static void reset() {
		socket = null;
		greeted = false;
		online = null;
		helloAt = 0L;
		lastUsers = -1;
		shownUsers = Integer.MIN_VALUE;
	}

	public static boolean connected() {
		return open() && greeted;
	}

	public static void sendIrc(String text) {
		String clean = Text.strip(text.replace('\n', ' ').replace('\r', ' ')).trim();
		if (clean.length() > 180) {
			clean = clean.substring(0, 180);
		}
		String problem = clean.isEmpty() ? "Type a message."
			: !StrayConfig.get().strayIrcEnabled ? "Turn on Global IRC in Menus."
			: !connected() ? "IRC is not connected yet."
			: null;
		if (problem != null) {
			tell(problem, ChatFormatting.GRAY);
			return;
		}
		JsonObject payload = payload("irc");
		payload.addProperty("text", clean);
		send(payload);
	}

	public static void requestUsers() {
		if (!connected()) {
			tell("IRC is not connected yet.", ChatFormatting.GRAY);
			return;
		}
		shownUsers = Integer.MIN_VALUE;
		send(payload("users"));
		if (lastUsers >= 0) {
			showUsers(lastUsers);
		}
	}

	private static boolean open() {
		WebSocket current = socket;
		return current != null && !current.isInputClosed() && !current.isOutputClosed();
	}

	/** Always: besides IRC and pings, the socket brings live cosmetic changes (capes, skins...). */
	private static synchronized void connect(Minecraft client) {
		long now = System.currentTimeMillis();
		if (connecting || open() || now < nextConnectAt) {
			return;
		}
		connecting = true;
		nextConnectAt = now + backoff;
		int mine = ++generation;
		try {
			HTTP.newWebSocketBuilder()
				.header("User-Agent", "Stray/" + Utils.modVersion() + " (" + SharedConstants.getCurrentVersion().name() + ")")
				.buildAsync(SOCKET, new StrayLive())
				.whenComplete((ws, error) -> connected(client, mine, ws, error));
		} catch (Exception e) {
			connectFailed(e);
		}
	}

	private static void connectFailed(Throwable error) {
		connecting = false;
		socket = null;
		backoff = Math.min(BACKOFF_MAX, backoff * 2L);
		Stray.LOGGER.debug("Stray live websocket failed", error);
	}

	private static synchronized void connected(Minecraft client, int mine, WebSocket ws, Throwable error) {
		if (mine != generation) {
			// Left the world meanwhile: nothing would ever close this one.
			if (ws != null) {
				ws.abort();
			}
		} else if (error != null) {
			connectFailed(error);
		} else {
			connecting = false;
			socket = ws;
			backoff = BACKOFF_START;
			hello(client);
		}
	}

	/** The connection is gone. A late goodbye from an older one must not touch the current one. */
	private static synchronized void lost(WebSocket gone) {
		if (gone == socket) {
			reset();
		}
	}

	private static void hello(Minecraft client) {
		if (client.player == null) {
			return;
		}
		JsonObject payload = payload("hello");
		payload.addProperty("name", client.player.getGameProfile().name());
		payload.addProperty("uuid", client.player.getUUID().toString());
		payload.addProperty("version", Utils.modVersion());
		helloAt = System.currentTimeMillis();
		send(payload);
	}

	private static JsonObject payload(String type) {
		JsonObject payload = new JsonObject();
		payload.addProperty("type", type);
		return payload;
	}

	private static void send(JsonObject payload) {
		WebSocket current = socket;
		if (current == null) {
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
			Minecraft client = Minecraft.getInstance();
			switch (Json.string(json, "type")) {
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
							UUID changed = UUID.fromString(json.get("uuid").getAsString());
							client.execute(() -> ShopCape.reload(changed));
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
		greeted = Json.bool(json, "ok");
		if (greeted && Json.array(json, "online") != null) {
			Set<UUID> set = ConcurrentHashMap.newKeySet();
			set.addAll(uuids(json, "online"));
			online = set;
			ShopCape.onOnlineList();
		}
		int n = users(json);
		if (n >= 0) {
			lastUsers = n;
		}
	}

	private static void onOnline(JsonObject json) {
		Set<UUID> set = online;
		if (set == null) {
			return;
		}
		uuids(json, "remove").forEach(set::remove);
		for (UUID id : uuids(json, "add")) {
			if (set.add(id)) {
				ShopCape.reload(id);
			}
		}
	}

	private static List<UUID> uuids(JsonObject json, String key) {
		List<UUID> out = new ArrayList<>();
		JsonArray array = Json.array(json, key);
		if (array != null) {
			for (JsonElement element : array) {
				UUID id = uuidOf(element);
				if (id != null) {
					out.add(id);
				}
			}
		}
		return out;
	}

	private static UUID uuidOf(JsonElement element) {
		try {
			if (!element.isJsonPrimitive()) {
				return null;
			}
			String raw = element.getAsString().trim();
			if (raw.length() == 32) {
				raw = raw.replaceFirst("(\\w{8})(\\w{4})(\\w{4})(\\w{4})(\\w{12})", "$1-$2-$3-$4-$5");
			}
			return UUID.fromString(raw);
		} catch (IllegalArgumentException exception) {
			return null;
		}
	}

	/** True/false once stray.gay has said who's online; null when it hasn't (look everyone up). */
	public static Boolean isOnline(UUID uuid) {
		Set<UUID> set = online;
		if (set == null || !greeted || !open()) {
			return null;
		}
		return set.contains(uuid);
	}

	private static void onHistory(JsonObject json) {
		JsonArray array = Json.array(json, "messages");
		if (!StrayConfig.get().strayIrcEnabled || array == null) {
			return;
		}
		for (JsonElement element : array) {
			if (element.isJsonObject()) {
				onIrc(element.getAsJsonObject());
			}
		}
	}

	private static void onIrc(JsonObject json) {
		String name = text(json, "name");
		String body = text(json, "text");
		if (StrayConfig.get().strayIrcEnabled && !name.isEmpty() && !body.isEmpty()) {
			show(Component.literal(name).setStyle(NAME), Component.literal(": ").setStyle(TEXT), Component.literal(body).setStyle(TEXT));
		}
	}

	/** Adds "[IRC] " and {@code parts} to the chat. */
	private static void show(Component... parts) {
		if (Minecraft.getInstance().player == null) {
			return;
		}
		MutableComponent line = Component.empty();
		for (String part : List.of("[", "IRC", "] ")) {
			line.append(Component.literal(part).setStyle(BRACKET));
		}
		for (Component part : parts) {
			line.append(part);
		}
		Chat.tell(line);
	}

	private static void onUsers(JsonObject json) {
		int n = users(json);
		if (n >= 0) {
			lastUsers = n;
			showUsers(n);
		}
	}

	private static void showUsers(int n) {
		if (n != shownUsers) {
			shownUsers = n;
			show(Component.literal(n == 1 ? "1 user online" : n + " users online").setStyle(TEXT));
		}
	}

	/** The number of users in a message, -1 when it has none. */
	private static int users(JsonObject json) {
		JsonElement users = json.get("users");
		try {
			return users != null && users.isJsonPrimitive() ? users.getAsInt() : -1;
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
		return Json.string(json, key).trim();
	}

	private static void tell(String text, ChatFormatting color) {
		Minecraft client = Minecraft.getInstance();
		if (client.player != null) {
			client.player.sendSystemMessage(Chat.line(Component.literal(text).withStyle(color)));
		}
	}
}
