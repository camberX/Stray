package dev.stray.client.chess;

import net.minecraft.client.Minecraft;

import java.util.Random;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** A game against the computer. It stays on this machine: no clock, no rating, no chips. */
public final class BotGame {
	private static final ExecutorService THINKER = Executors.newSingleThreadExecutor(task -> {
		Thread thread = new Thread(task, "stray-chess-bot");
		thread.setDaemon(true);
		thread.setPriority(Thread.MIN_PRIORITY);
		return thread;
	});
	private static final long HINT_MILLIS = 600;

	public final ChessGame game = new ChessGame();
	public final Bot bot;
	/** Shows the best move for you all the time. */
	public boolean hints;
	private final Random random = new Random();
	private ChessEngine thinking;
	private ChessEngine hinting;
	private int hint;
	private int hintPly = -1;

	public BotGame(Bot bot, boolean white) {
		this.bot = bot;
		Minecraft client = Minecraft.getInstance();
		ChessGame.Seat me = new ChessGame.Seat(client.getUser().getProfileId(), client.getUser().getName(), 0, null);
		ChessGame.Seat foe = new ChessGame.Seat(new UUID(0, bot.ordinal()), bot.label, 0, bot);
		game.white = white ? me : foe;
		game.black = white ? foe : me;
		game.mine = white;
		next();
	}

	/** Plays your move. */
	public void play(int move) {
		if (game.myTurn()) {
			game.play(Position.text(move));
			next();
		}
	}

	private void next() {
		Position p = game.last();
		if (p.legal().length == 0) {
			end(p.inCheck() ? p.whiteToMove() ? "b" : "w" : "d", p.inCheck() ? "checkmate" : "stalemate");
		} else if (p.dead()) {
			end("d", "material");
		} else if (p.repeated() >= 3) {
			end("d", "repetition");
		} else if (p.quiet >= 100) {
			end("d", "fifty");
		} else if (!game.myTurn()) {
			think(p.copy());
		}
	}

	private void think(Position p) {
		ChessEngine engine = new ChessEngine();
		thinking = engine;
		int ply = game.plies();
		THINKER.execute(() -> {
			long start = System.currentTimeMillis();
			int move = bot.choose(p, engine, random);
			// An instant answer feels like playing a wall.
			long wait = 350 + random.nextInt(500) - (System.currentTimeMillis() - start);
			if (wait > 0 && !engine.cancelled()) {
				try {
					Thread.sleep(wait);
				} catch (InterruptedException e) {
					return;
				}
			}
			Minecraft.getInstance().execute(() -> {
				if (thinking == engine && !engine.cancelled() && game.over == null && game.plies() == ply) {
					thinking = null;
					game.play(Position.text(move));
					next();
				}
			});
		});
	}

	/** The best move for you in this position once it is found, or 0. */
	public int hint() {
		int ply = game.plies();
		if (!game.myTurn()) {
			return 0;
		}
		if (hintPly != ply) {
			stopHint();
			hintPly = ply;
			hint = 0;
			ChessEngine engine = new ChessEngine();
			hinting = engine;
			Position p = game.last().copy();
			THINKER.execute(() -> {
				int move = engine.search(p, 30, HINT_MILLIS).move();
				Minecraft.getInstance().execute(() -> {
					if (hinting == engine && hintPly == ply) {
						hint = move;
					}
				});
			});
		}
		return hint;
	}

	private void stopHint() {
		if (hinting != null) {
			hinting.cancel();
			hinting = null;
		}
		hintPly = -1;
	}

	/** Back to before your last move. */
	public void takeBack() {
		if (!canTakeBack()) {
			return;
		}
		stop();
		do {
			game.takeBack();
		} while (game.last().whiteToMove() != game.mine);
	}

	public boolean canTakeBack() {
		return game.over == null && game.plies() > (game.mine ? 0 : 1);
	}

	public void resign() {
		if (game.over == null) {
			end(game.mine ? "b" : "w", "resign");
		}
	}

	private void end(String result, String reason) {
		game.over = new ChessGame.Over(result, reason, 0, 0);
		stop();
	}

	public void stop() {
		if (thinking != null) {
			thinking.cancel();
			thinking = null;
		}
		stopHint();
	}
}
