package dev.stray.client.chess;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.stray.Stray;
import dev.stray.client.casino.CasinoApi;
import dev.stray.client.config.StrayConfig;
import dev.stray.client.util.Chat;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.WebSocket;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;

/**
 * The connection to the chess server, open while the chess screen is, while you wait for an
 * opponent and while a game runs. The server decides everything; this sends what you want to do
 * and keeps what it says. All fields are only touched on the client thread.
 */
public final class ChessNet implements WebSocket.Listener {
	private static final String HOST = "stray.gay/api/chess";
	private static final long PING_MS = 25_000;
	private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8)).build();

	public record Rating(int rating, int best, int wins, int draws, int losses) {
		public int games() {
			return wins + draws + losses;
		}
	}

	/** Somebody waiting for a game. {@code to} is set when it is a challenge to one player. */
	public record Seek(UUID uuid, String name, String time, long stake, int rating, UUID to, String toName) {
	}

	public record Past(ChessGame game, int change, long at) {
	}

	public record Player(UUID uuid, String name) {
	}

	public record Rank(UUID uuid, String name, int rating, int games) {
	}

	public static UUID uuid;
	public static Rating bullet;
	public static Rating blitz;
	public static Rating rapid;
	public static long wonChips;
	/** Your chips, or -1 while unknown. */
	public static long chips = -1;
	public static int playing;
	public static List<Seek> seeks = List.of();
	public static List<Past> history;
	public static List<Player> players;
	public static List<Rank> top;
	public static String topKind = "blitz";
	/** The game on the server you are in, or the last one that ended. */
	public static ChessGame game;
	/** Why there is no connection, or null. */
	public static String problem;
	private static String notice;

	private static WebSocket socket;
	private static boolean connecting;
	private static boolean wanted;
	private static long retryAt;
	private static long retryWait = 1_000;
	private static long pingAt;
	private static long heardAt;
	private static CompletableFuture<?> sending = CompletableFuture.completedFuture(null);

	private final StringBuilder parts = new StringBuilder();

	private ChessNet() {
	}

	public static boolean connected() {
		return socket != null && uuid != null;
	}

	/** The chess screen is open. */
	public static void open() {
		wanted = true;
		retryAt = 0;
	}

	public static void close() {
		wanted = false;
	}

	public static boolean live() {
		return game != null && game.over == null;
	}

	/** Your own open challenge, or null. */
	public static Seek mySeek() {
		for (Seek seek : seeks) {
			if (seek.uuid.equals(uuid)) {
				return seek;
			}
		}
		return null;
	}

	/** A message for the player from the server, once. */
	public static String takeNotice() {
		String text = notice;
		notice = null;
		return text;
	}

	public static void tick(Minecraft client) {
		boolean needed = wanted || live() || socket != null && mySeek() != null;
		long now = System.currentTimeMillis();
		if (!needed) {
			if (socket != null) {
				drop();
			}
			return;
		}
		if (socket == null) {
			if (!connecting && now >= retryAt) {
				connect();
			}
			return;
		}
		if (now - heardAt > PING_MS * 2 + 10_000) {
			drop();
			return;
		}
		if (now - pingAt > PING_MS) {
			pingAt = now;
			raw("ping");
		}
	}

	private static void drop() {
		WebSocket old = socket;
		socket = null;
		seeks = List.of();
		if (old != null) {
			old.sendClose(WebSocket.NORMAL_CLOSURE, "bye").exceptionally(e -> null);
		}
	}

	private static void connect() {
		connecting = true;
		Minecraft client = Minecraft.getInstance();
		CompletableFuture.supplyAsync(CasinoApi::authToken).thenCompose(token -> {
			if (token == null) {
				throw new IllegalStateException("login");
			}
			return HTTP.newWebSocketBuilder()
				.connectTimeout(Duration.ofSeconds(10))
				.header("User-Agent", "Stray")
				.header("Authorization", "Bearer " + token)
				.buildAsync(URI.create("wss://" + HOST + "/ws"), new ChessNet());
		}).whenComplete((ws, error) -> client.execute(() -> {
			connecting = false;
			if (error != null) {
				failed(error);
				return;
			}
			socket = ws;
			problem = null;
			retryWait = 1_000;
			pingAt = heardAt = System.currentTimeMillis();
			sending = CompletableFuture.completedFuture(null);
		}));
	}

	private static void failed(Throwable error) {
		Throwable cause = error;
		while (cause.getCause() != null && !(cause instanceof java.net.http.WebSocketHandshakeException)) {
			cause = cause.getCause();
		}
		if (cause instanceof java.net.http.WebSocketHandshakeException handshake) {
			int status = handshake.getResponse().statusCode();
			if (status == 401) {
				CasinoApi.dropToken();
			}
			problem = status == 404 ? "Chess isn't on the server yet." : "Can't reach the chess server.";
		} else {
			problem = "login".equals(cause.getMessage()) ? "Couldn't log in to stray.gay." : "Can't reach the chess server.";
		}
		Stray.LOGGER.debug("Chess connection failed", error);
		retryAt = System.currentTimeMillis() + retryWait;
		retryWait = Math.min(20_000, retryWait * 2);
	}

	private static void raw(String text) {
		WebSocket ws = socket;
		if (ws != null) {
			// Java's WebSocket wants one message finished before the next starts.
			sending = sending.handle((done, error) -> null).thenCompose(x -> ws.sendText(text, true)).exceptionally(e -> null);
		}
	}

	private static JsonObject message(String type) {
		JsonObject json = new JsonObject();
		json.addProperty("type", type);
		return json;
	}

	/** Looks for a game, or challenges {@code to}. */
	public static void seek(String time, long stake, Player to) {
		JsonObject json = message("seek");
		json.addProperty("tc", time);
		json.addProperty("stake", stake);
		if (to != null) {
			json.addProperty("to", to.uuid.toString());
			json.addProperty("toName", to.name);
		}
		raw(json.toString());
	}

	public static void unseek() {
		raw(message("unseek").toString());
	}

	public static void accept(Seek seek) {
		JsonObject json = message("accept");
		json.addProperty("uuid", seek.uuid.toString());
		json.addProperty("tc", seek.time);
		json.addProperty("stake", seek.stake);
		raw(json.toString());
	}

	public static void decline(Seek seek) {
		JsonObject json = message("decline");
		json.addProperty("uuid", seek.uuid.toString());
		raw(json.toString());
	}

	/** "resign", "draw", "nodraw" or "rematch" in the current game. */
	public static void act(String type) {
		if (game != null) {
			JsonObject json = message(type);
			json.addProperty("id", game.id);
			raw(json.toString());
		}
	}

	public static void move(int move) {
		JsonObject json = message("move");
		json.addProperty("id", game.id);
		json.addProperty("move", Position.text(move));
		json.addProperty("ply", game.plies());
		raw(json.toString());
		// Shown at once; the server's answer replaces it.
		game.play(Position.text(move));
		game.moved();
	}

	public static void chat(String text) {
		JsonObject json = message("chat");
		json.addProperty("id", game.id);
		json.addProperty("text", text);
		raw(json.toString());
	}

	public static void loadHistory() {
		raw(message("history").toString());
	}

	public static void loadTop(String kind) {
		topKind = kind;
		JsonObject json = message("top");
		json.addProperty("kind", kind);
		raw(json.toString());
	}

	public static void loadPlayers() {
		CompletableFuture.supplyAsync(() -> {
			try {
				String token = CasinoApi.authToken();
				HttpRequest request = HttpRequest.newBuilder(URI.create("https://" + HOST + "/players"))
					.timeout(Duration.ofSeconds(8))
					.header("User-Agent", "Stray")
					.header("Authorization", "Bearer " + token)
					.build();
				HttpResponse<String> response = HTTP.send(request, HttpResponse.BodyHandlers.ofString());
				if (token == null || response.statusCode() != 200) {
					return null;
				}
				List<Player> out = new ArrayList<>();
				for (JsonElement element : JsonParser.parseString(response.body()).getAsJsonObject().getAsJsonArray("players")) {
					JsonObject json = element.getAsJsonObject();
					out.add(new Player(UUID.fromString(json.get("uuid").getAsString()), json.get("name").getAsString()));
				}
				return out;
			} catch (Exception e) {
				Stray.LOGGER.debug("Chess players failed", e);
				return null;
			}
		}).thenAccept(list -> Minecraft.getInstance().execute(() -> {
			if (list != null) {
				players = list;
			}
		}));
	}

	@Override
	public CompletionStage<?> onText(WebSocket ws, CharSequence data, boolean last) {
		parts.append(data);
		if (last) {
			String text = parts.toString();
			parts.setLength(0);
			Minecraft.getInstance().execute(() -> {
				if (ws == socket || socket == null) {
					heardAt = System.currentTimeMillis();
					handle(text);
				}
			});
		}
		ws.request(1);
		return null;
	}

	@Override
	public CompletionStage<?> onClose(WebSocket ws, int status, String reason) {
		Minecraft.getInstance().execute(() -> {
			if (ws != socket) {
				return;
			}
			socket = null;
			seeks = List.of();
			// Opened somewhere else: leave it to that one instead of taking turns.
			retryAt = System.currentTimeMillis() + (status == 4001 ? 60_000 : 500);
			problem = status == 4001 ? "Chess is open in another game window." : null;
		});
		return null;
	}

	@Override
	public void onError(WebSocket ws, Throwable error) {
		onClose(ws, 1006, "");
	}

	/** Package-private so tests can feed it. */
	static void handle(String text) {
		if (text.equals("pong")) {
			return;
		}
		try {
			JsonObject json = JsonParser.parseString(text).getAsJsonObject();
			switch (json.get("type").getAsString()) {
				case "me" -> {
					uuid = UUID.fromString(json.get("uuid").getAsString());
					chips = json.get("chips").getAsLong();
					ratings(json.getAsJsonObject("ratings"));
					if (game != null && !game.id.equals(json.get("game").getAsString())) {
						// It ended while you were away, too long ago for the server to still have it.
						game = null;
					}
				}
				case "chips" -> {
					chips = json.get("chips").getAsLong();
					if (json.has("ratings")) {
						ratings(json.getAsJsonObject("ratings"));
						history = null;
					}
				}
				case "lobby" -> {
					playing = json.get("playing").getAsInt();
					List<Seek> out = new ArrayList<>();
					for (JsonElement element : json.getAsJsonArray("seeks")) {
						JsonObject seek = element.getAsJsonObject();
						String to = seek.get("to").getAsString();
						out.add(new Seek(UUID.fromString(seek.get("uuid").getAsString()), seek.get("name").getAsString(), seek.get("tc").getAsString(), seek.get("stake").getAsLong(), seek.get("rating").getAsInt(), to.isEmpty() ? null : UUID.fromString(to), seek.get("toName").getAsString()));
					}
					seeks = out;
				}
				case "game" -> onGame(ChessGame.read(json.getAsJsonObject("game"), uuid, System.currentTimeMillis() - json.get("now").getAsLong()));
				case "history" -> {
					List<Past> out = new ArrayList<>();
					for (JsonElement element : json.getAsJsonArray("games")) {
						out.add(past(element.getAsJsonObject()));
					}
					history = out;
				}
				case "top" -> {
					List<Rank> out = new ArrayList<>();
					JsonArray list = json.getAsJsonArray("players");
					for (JsonElement element : list) {
						JsonObject rank = element.getAsJsonObject();
						out.add(new Rank(UUID.fromString(rank.get("uuid").getAsString()), rank.get("name").getAsString(), rank.get("rating").getAsInt(), rank.get("games").getAsInt()));
					}
					if (topKind.equals(json.get("kind").getAsString())) {
						top = out;
					}
				}
				case "error" -> notice = json.get("message").getAsString();
				default -> {
				}
			}
		} catch (RuntimeException e) {
			Stray.LOGGER.warn("Chess message not understood", e);
		}
	}

	private static void ratings(JsonObject json) {
		bullet = rating(json.getAsJsonObject("bullet"));
		blitz = rating(json.getAsJsonObject("blitz"));
		rapid = rating(json.getAsJsonObject("rapid"));
		wonChips = json.get("chips").getAsLong();
	}

	private static Rating rating(JsonObject json) {
		return new Rating(json.get("rating").getAsInt(), json.get("best").getAsInt(), json.get("w").getAsInt(), json.get("d").getAsInt(), json.get("l").getAsInt());
	}

	public static Rating rating(String kind) {
		return kind.equals("bullet") ? bullet : kind.equals("rapid") ? rapid : blitz;
	}

	private static Past past(JsonObject json) {
		ChessGame old = new ChessGame();
		Minecraft client = Minecraft.getInstance();
		old.id = json.get("id").getAsString();
		old.mine = json.get("side").getAsString().equals("w");
		ChessGame.Seat me = new ChessGame.Seat(uuid, client.getUser().getName(), json.get("rating").getAsInt(), null);
		ChessGame.Seat foe = new ChessGame.Seat(UUID.fromString(json.get("foeUuid").getAsString()), json.get("foe").getAsString(), json.get("foeRating").getAsInt(), null);
		old.white = old.mine ? me : foe;
		old.black = old.mine ? foe : me;
		old.time = json.get("tc").getAsString();
		old.stake = json.get("stake").getAsLong();
		int change = json.get("change").getAsInt();
		old.over = new ChessGame.Over(json.get("result").getAsString(), json.get("reason").getAsString(), old.mine ? change : 0, old.mine ? 0 : change);
		String moves = json.get("moves").getAsString();
		if (!moves.isEmpty()) {
			for (String move : moves.split(" ")) {
				old.play(move);
			}
		}
		return new Past(old, change, json.get("at").getAsLong());
	}

	private static void onGame(ChessGame next) {
		ChessGame before = game;
		game = next;
		Minecraft client = Minecraft.getInstance();
		if (client.gui == null || client.gui.screen() instanceof ChessScreen) {
			return;
		}
		// Not looking at the board: say what happened in chat.
		boolean fresh = before == null || !before.id.equals(next.id);
		if (fresh && next.over == null) {
			say("Your game against §f" + next.seat(!next.mine).name() + "§7 started.");
		} else if (!fresh && next.over == null && next.myTurn() && next.plies() > before.plies()) {
			say("§f" + next.seat(!next.mine).name() + "§7 played §f" + next.sans.get(next.plies() - 1) + "§7. Your move.");
		} else if (!fresh && next.over != null && before.over == null) {
			String result = next.over.result();
			say(result.equals("d") || result.equals("x") ? "Your game ended without a winner." : result.equals(next.mine ? "w" : "b") ? "You won your game." : "You lost your game.");
		}
	}

	/** Somebody challenged you, told through the live connection every Stray user has. */
	public static void onChallenge(JsonObject json) {
		if (!StrayConfig.get().chessInvites || Minecraft.getInstance().gui.screen() instanceof ChessScreen) {
			return;
		}
		String name = json.get("name").getAsString();
		String time = json.get("tc").getAsString();
		long stake = json.get("stake").getAsLong();
		if (name.matches("[A-Za-z0-9_]{1,16}") && time.matches("[0-9]{1,2}\\+[0-9]{1,2}")) {
			say("§f" + name + "§7 challenges you to §f" + time + "§7" + (stake > 0 ? " for §6" + String.format(java.util.Locale.ROOT, "%,d", stake) + " chips" : "") + "§7.");
		}
	}

	private static void say(String text) {
		if (Minecraft.getInstance().player == null) {
			return;
		}
		Chat.tell(Chat.line("Chess", text).append(Component.literal(" §e[Open]").withStyle(style -> style.withClickEvent(new ClickEvent.RunCommand("/stray chess")))));
		ChessSounds.notice();
	}
}
