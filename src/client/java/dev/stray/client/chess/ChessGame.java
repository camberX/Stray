package dev.stray.client.chess;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** One game as the screen shows it: against another player, against a bot, or an old one. */
public final class ChessGame {
	/** Somebody at the board. {@code bot} is null for people. */
	public record Seat(UUID uuid, String name, int rating, Bot bot) {
	}

	public record Line(boolean white, String text) {
	}

	/** How it ended: result "w", "b", "d" or "x" (never started). */
	public record Over(String result, String reason, int whiteChange, int blackChange) {
	}

	public String id = "";
	public Seat white;
	public Seat black;
	/** "5+0", or empty for an untimed game. */
	public String time = "";
	public long stake;
	/** Whether you have the white pieces. */
	public boolean mine = true;
	public Over over;
	/** Who offered a draw / asked for a rematch: "w", "b" or empty. */
	public String draw = "";
	public String again = "";
	public boolean foeGone;
	public List<Line> chat = new ArrayList<>();

	final List<String> moves = new ArrayList<>();
	final List<String> sans = new ArrayList<>();
	/** The position after every move, the start first. */
	final List<Position> positions = new ArrayList<>();
	private final List<String> names = new ArrayList<>();
	private long whiteClock;
	private long blackClock;
	/** When the clocks were as above, in this computer's time. */
	private long clockAt;

	public ChessGame() {
		positions.add(new Position());
		names.add("");
	}

	/** Reads a game from the server; {@code skew} is this computer's clock minus the server's. */
	static ChessGame read(JsonObject json, UUID me, long skew) {
		ChessGame game = new ChessGame();
		game.id = json.get("id").getAsString();
		game.time = json.get("tc").getAsString();
		game.stake = json.get("stake").getAsLong();
		game.white = seat(json.getAsJsonObject("w"));
		game.black = seat(json.getAsJsonObject("b"));
		game.mine = game.white.uuid.equals(me);
		game.draw = json.get("draw").getAsString();
		game.again = json.get("again").getAsString();
		game.foeGone = json.getAsJsonObject("gone").get(game.foeSide()).getAsLong() > 0;
		JsonObject clock = json.getAsJsonObject("clock");
		game.whiteClock = clock.get("w").getAsLong();
		game.blackClock = clock.get("b").getAsLong();
		game.clockAt = json.get("at").getAsLong() + skew;
		for (JsonElement line : json.getAsJsonArray("chat")) {
			JsonObject object = line.getAsJsonObject();
			game.chat.add(new Line("w".equals(object.get("side").getAsString()), object.get("text").getAsString()));
		}
		if (json.get("over").isJsonObject()) {
			JsonObject over = json.getAsJsonObject("over");
			game.over = new Over(over.get("result").getAsString(), over.get("reason").getAsString(), over.get("w").getAsInt(), over.get("b").getAsInt());
		}
		for (JsonElement move : json.getAsJsonArray("moves")) {
			game.play(move.getAsString());
		}
		return game;
	}

	private static Seat seat(JsonObject json) {
		return new Seat(UUID.fromString(json.get("uuid").getAsString()), json.get("name").getAsString(), json.get("rating").getAsInt(), null);
	}

	void play(String text) {
		Position next = last().copy();
		int move = Position.parseMove(text);
		sans.add(next.san(move));
		next.make(move);
		moves.add(text);
		positions.add(next);
		String name = Openings.name(next);
		names.add(name == null ? names.getLast() : name);
	}

	/** Takes the last move back (bot games only). */
	void takeBack() {
		moves.removeLast();
		sans.removeLast();
		positions.removeLast();
		names.removeLast();
	}

	public int plies() {
		return moves.size();
	}

	Position last() {
		return positions.getLast();
	}

	/** Your colour the way results and offers name it: "w" or "b". */
	String side() {
		return mine ? "w" : "b";
	}

	String foeSide() {
		return mine ? "b" : "w";
	}

	/** Whether the finished game went to you. */
	boolean won() {
		return over.result.equals(side());
	}

	/** The opening played up to a point, or empty. */
	public String opening(int ply) {
		return names.get(ply);
	}

	public Seat seat(boolean white) {
		return white ? this.white : black;
	}

	public boolean timed() {
		return !time.isEmpty();
	}

	/** You just moved: your clock stops until the server says exactly how much it took. */
	void moved() {
		long now = System.currentTimeMillis();
		if (plies() > 2) {
			if (mine) {
				whiteClock -= now - clockAt;
			} else {
				blackClock -= now - clockAt;
			}
		}
		clockAt = now;
	}

	public boolean myTurn() {
		return over == null && last().whiteToMove() == mine;
	}

	/** Time left in milliseconds. A clock only runs once both sides have moved. */
	public long clock(boolean white) {
		long left = white ? whiteClock : blackClock;
		if (over == null && plies() >= 2 && last().whiteToMove() == white) {
			left -= System.currentTimeMillis() - clockAt;
		}
		return Math.max(0, left);
	}

	/** What is left of the 30 seconds for a first move, or -1. */
	public long firstMove() {
		return over != null || !timed() || plies() >= 2 ? -1 : Math.max(0, 30_000 - (System.currentTimeMillis() - clockAt));
	}

	public String reason() {
		if (over == null) {
			return "";
		}
		return switch (over.reason) {
			case "checkmate" -> "by checkmate";
			case "resign" -> "by resignation";
			case "time" -> "on time";
			case "abandoned" -> over.result.equals("d") ? "both players left" : "opponent left the game";
			case "stalemate" -> "by stalemate";
			case "material" -> "not enough pieces to mate";
			case "repetition" -> "same position three times";
			case "fifty" -> "50 moves without progress";
			case "agreement" -> "by agreement";
			case "timeout" -> "out of time, but no way to mate";
			default -> "nobody made the first move";
		};
	}

	/** "bullet", "blitz" or "rapid". */
	public static String kind(String time) {
		int minutes = Integer.parseInt(time.substring(0, time.indexOf('+')));
		return minutes < 3 ? "bullet" : minutes < 10 ? "blitz" : "rapid";
	}
}
