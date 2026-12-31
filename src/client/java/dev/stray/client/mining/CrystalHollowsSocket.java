package dev.stray.client.mining;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.stray.Stray;
import dev.stray.client.util.Json;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.WebSocket;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.CompletableFuture;

/**
 * Receive-only Crystal Hollows room on ws.hysky.de. Subscribe / unsubscribe only;
 * never publishes our own finds.
 */
final class CrystalHollowsSocket implements WebSocket.Listener {
	private static final String WS_URL = "wss://ws.hysky.de";
	private static final HttpClient HTTP = HttpClient.newBuilder()
		.connectTimeout(Duration.ofSeconds(10))
		.followRedirects(HttpClient.Redirect.NORMAL)
		.build();

	private static volatile WebSocket socket;
	private static volatile String subscribedServer = "";
	private static final List<CharSequence> PARTS = new ArrayList<>();

	private CrystalHollowsSocket() {
	}

	static void tick(String serverId) {
		HyskyAuth.refreshIfNeeded();
		if (!HyskyAuth.ready()) {
			return;
		}
		if (!open()) {
			connect();
			return;
		}
		if (!serverId.equals(subscribedServer)) {
			if (!subscribedServer.isEmpty()) {
				send(envelope("unsubscribe", subscribedServer));
			}
			send(subscribe(serverId));
			subscribedServer = serverId;
		}
	}

	static void disconnect() {
		if (open() && !subscribedServer.isEmpty()) {
			send(envelope("unsubscribe", subscribedServer));
		}
		subscribedServer = "";
		WebSocket current = socket;
		socket = null;
		if (current != null) {
			try {
				current.sendClose(WebSocket.NORMAL_CLOSURE, "leave");
			} catch (Exception ignored) {
			}
		}
	}

	private static boolean open() {
		WebSocket current = socket;
		return current != null && !current.isInputClosed() && !current.isOutputClosed();
	}

	private static void connect() {
		if (socket != null) {
			return;
		}
		try {
			HTTP.newWebSocketBuilder()
				.header("Authorization", "Bearer " + HyskyAuth.token())
				.header("User-Agent", HyskyAuth.userAgent())
				.buildAsync(URI.create(WS_URL), new CrystalHollowsSocket())
				.thenAccept(ws -> socket = ws)
				.exceptionally(error -> {
					Stray.LOGGER.warn("Crystal Hollows websocket failed", error);
					return null;
				});
		} catch (Exception e) {
			Stray.LOGGER.warn("Crystal Hollows websocket failed", e);
		}
	}

	private static JsonObject subscribe(String serverId) {
		JsonObject message = new JsonObject();
		message.addProperty("timestamp", System.currentTimeMillis() / 1000L + 26L * 20L * 60L);
		JsonObject payload = envelope("subscribe", serverId);
		payload.add("message", message);
		return payload;
	}

	private static JsonObject envelope(String type, String serverId) {
		JsonObject payload = new JsonObject();
		payload.addProperty("type", type);
		payload.addProperty("service", "CRYSTAL_WAYPOINTS");
		payload.addProperty("serverId", serverId);
		return payload;
	}

	private static void send(JsonObject payload) {
		WebSocket current = socket;
		if (current != null) {
			current.sendText(payload.toString(), true);
		}
	}

	@Override
	public CompletionStage<?> onText(WebSocket webSocket, CharSequence data, boolean last) {
		synchronized (PARTS) {
			PARTS.add(data);
			webSocket.request(1);
			if (!last) {
				return new CompletableFuture<>();
			}
			String raw = String.join("", PARTS);
			PARTS.clear();
			handle(raw);
		}
		return WebSocket.Listener.super.onText(webSocket, data, last);
	}

	@Override
	public CompletionStage<?> onClose(WebSocket webSocket, int statusCode, String reason) {
		socket = null;
		subscribedServer = "";
		return WebSocket.Listener.super.onClose(webSocket, statusCode, reason);
	}

	@Override
	public void onError(WebSocket webSocket, Throwable error) {
		Stray.LOGGER.warn("Crystal Hollows websocket error", error);
		socket = null;
	}

	private static void handle(String raw) {
		try {
			JsonObject json = JsonParser.parseString(raw).getAsJsonObject();
			String type = Json.string(json, "type");
			JsonElement message = json.get("message");
			if (message == null || !"CRYSTAL_WAYPOINTS".equals(Json.string(json, "service"))) {
				return;
			}
			List<Incoming> batch = new ArrayList<>();
			if ("initialMessage".equals(type) && message.isJsonArray()) {
				for (JsonElement element : message.getAsJsonArray()) {
					parse(element.getAsJsonObject(), batch);
				}
			} else if ("response".equals(type) && message.isJsonObject()) {
				parse(message.getAsJsonObject(), batch);
			}
			if (!batch.isEmpty()) {
				Minecraft.getInstance().execute(() -> CrystalHollows.acceptSocket(batch));
			}
		} catch (Exception e) {
			Stray.LOGGER.debug("Crystal Hollows websocket parse failed", e);
		}
	}

	private static void parse(JsonObject object, List<Incoming> out) {
		String key = object.has("name") && object.get("name").isJsonPrimitive() ? "name" : "location";
		CrystalStructure structure = CrystalStructure.fromWire(Json.string(object, key));
		BlockPos pos = structure == null ? null : coordinates(object);
		if (pos != null) {
			out.add(new Incoming(structure, pos));
		}
	}

	private static BlockPos coordinates(JsonObject object) {
		JsonElement at = object.get("coordinates");
		BlockPos pos = null;
		if (at instanceof JsonArray array && array.size() >= 3) {
			pos = new BlockPos(array.get(0).getAsInt(), array.get(1).getAsInt(), array.get(2).getAsInt());
		} else if (at instanceof JsonObject inner) {
			pos = coordinatesFromObject(inner);
		}
		return pos != null ? pos : coordinatesFromObject(object);
	}

	private static BlockPos coordinatesFromObject(JsonObject object) {
		Integer x = coord(object, "x", "X");
		Integer y = coord(object, "y", "Y");
		Integer z = coord(object, "z", "Z");
		return x == null || y == null || z == null ? null : new BlockPos(x, y, z);
	}

	private static Integer coord(JsonObject object, String... keys) {
		for (String key : keys) {
			if (object.has(key) && object.get(key).isJsonPrimitive()) {
				try {
					return object.get(key).getAsInt();
				} catch (Exception ignored) {
				}
			}
		}
		return null;
	}

	record Incoming(CrystalStructure structure, BlockPos pos) {
	}
}
