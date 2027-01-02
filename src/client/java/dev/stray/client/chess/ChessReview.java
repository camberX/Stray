package dev.stray.client.chess;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Goes over a finished game on background threads: how good every position was, the best move in
 * it, and what kind of move was played. Results appear as they are worked out.
 */
public final class ChessReview {
	/** Best to worst; book moves are not counted. */
	public enum Kind {
		BRILLIANT("Brilliant", " is brilliant", "!!", 0xFF26C2A3),
		GREAT("Great", " is a great move", "!", 0xFF5B8BB0),
		BEST("Best", " is best", "\uE838", 0xFF81B64C),
		GOOD("Good", " is good", "\uE5CA", 0xFF95AF8A),
		INACCURACY("Inaccuracy", " is an inaccuracy", "?!", 0xFFF7C045),
		MISTAKE("Mistake", " is a mistake", "?", 0xFFFFA459),
		BLUNDER("Blunder", " is a blunder", "??", 0xFFFA412D),
		BOOK("Book", " is a book move", "\uE865", 0xFFB59A80);

		public final String label;
		/** Said after the move. */
		public final String says;
		/** On the badge: text, or an icon for best, good and book moves. */
		public final String mark;
		public final int color;

		Kind(String label, String says, String mark, int color) {
			this.label = label;
			this.says = says;
			this.mark = mark;
			this.color = color;
		}
	}

	private static final int MILLIS = 110;
	private static final int SECOND_MILLIS = 45;

	public final int plies;
	/** Per position (one more than there are moves), from white's side; valid up to {@link #ready}. */
	private final int[] score;
	private final int[] best;
	private final int[] second;
	private final boolean[] done;
	private final boolean[] book;
	private final Position[] positions;
	private final int[] moves;
	private final AtomicInteger next = new AtomicInteger();
	private final AtomicInteger finished = new AtomicInteger();
	private volatile boolean cancelled;
	private Kind[] kinds;

	public ChessReview(List<String> game) {
		plies = game.size();
		score = new int[plies + 1];
		best = new int[plies + 1];
		second = new int[plies + 1];
		done = new boolean[plies + 1];
		book = new boolean[plies + 1];
		positions = new Position[plies + 1];
		moves = new int[plies];
		Position p = new Position();
		boolean known = true;
		for (int i = 0; i <= plies; i++) {
			positions[i] = p.copy();
			known &= Openings.known(p);
			book[i] = known;
			if (i < plies) {
				moves[i] = Position.parseMove(game.get(i));
				p.make(moves[i]);
			}
		}
	}

	public void start() {
		int threads = Math.max(1, Math.min(4, Runtime.getRuntime().availableProcessors() / 2 - 1));
		for (int i = 0; i < threads; i++) {
			Thread thread = new Thread(this::work, "stray-chess-review-" + i);
			thread.setDaemon(true);
			thread.setPriority(Thread.MIN_PRIORITY);
			thread.start();
		}
	}

	public void cancel() {
		cancelled = true;
	}

	private void work() {
		ChessEngine engine = new ChessEngine();
		for (int i; !cancelled && (i = next.getAndIncrement()) <= plies; ) {
			look(engine, i);
		}
	}

	void look(ChessEngine engine, int i) {
		Position p = positions[i];
		int color = p.whiteToMove() ? 1 : -1;
		int value;
		int other = -ChessEngine.MATE;
		int[] legal = p.legal();
		if (legal.length == 0) {
			value = p.inCheck() ? -ChessEngine.MATE : 0;
		} else if (p.dead() || p.repeated() >= 3) {
			value = 0;
		} else {
			ChessEngine.Found found = engine.search(p, 30, MILLIS);
			value = found.score();
			best[i] = found.move();
			if (legal.length > 1 && i < plies && moves[i] == found.move()) {
				other = engine.search(p, Math.max(3, found.depth() - 1), SECOND_MILLIS, found.move()).score();
			}
		}
		synchronized (this) {
			score[i] = value * color;
			second[i] = other;
			done[i] = true;
			kinds = null;
		}
		finished.incrementAndGet();
	}

	public float progress() {
		return finished.get() / (float) (plies + 1);
	}

	public boolean complete() {
		return finished.get() > plies;
	}

	/** Whether a position has been worked out. */
	public synchronized boolean ready(int ply) {
		return done[ply];
	}

	/** Hundredths of a pawn, from white's side. */
	public synchronized int score(int ply) {
		return score[ply];
	}

	/** The best move in the position before {@code ply} moves were played, or 0. */
	public int best(int ply) {
		return ready(ply) ? best[ply] : 0;
	}

	/** Chance to win in percent for a score, going by how games between people turn out. */
	public static double chance(int score) {
		return 50 + 50 * (2 / (1 + Math.exp(-0.00368208 * Math.max(-1500, Math.min(1500, score)))) - 1);
	}

	/** What kind of move the one at {@code index} was, or null while that is not known. */
	public synchronized Kind kind(int index) {
		if (index < 0 || index >= plies || !done[index] || !done[index + 1]) {
			return null;
		}
		if (kinds == null) {
			kinds = new Kind[plies];
		}
		if (kinds[index] == null) {
			kinds[index] = judge(index);
		}
		return kinds[index];
	}

	private Kind judge(int i) {
		if (book[i + 1]) {
			return Kind.BOOK;
		}
		int color = positions[i].whiteToMove() ? 1 : -1;
		double before = chance(score[i] * color);
		double after = chance(score[i + 1] * color);
		double lost = Math.max(0, before - after);
		boolean top = moves[i] == best[i];
		if (positions[i + 1].legal().length == 0) {
			return lost < 1 ? Kind.BEST : Kind.BLUNDER;
		}
		if ((top || lost < 2) && after > 50 && before < 98 && offers(i)) {
			return Kind.BRILLIANT;
		}
		if (top) {
			boolean only = second[i] > -ChessEngine.MATE && before - chance(second[i]) > 12;
			// Taking back is not a great find.
			boolean retakes = i > 0 && Position.to(moves[i]) == Position.to(moves[i - 1]);
			return only && !retakes ? Kind.GREAT : Kind.BEST;
		}
		return lost < 1 ? Kind.BEST : lost < 6 ? Kind.GOOD : lost < 12 ? Kind.INACCURACY : lost < 22 ? Kind.MISTAKE : Kind.BLUNDER;
	}

	/** Whether the move gives up at least a knight or bishop's worth: the piece can be won for less. */
	private boolean offers(int i) {
		Position before = positions[i];
		int move = moves[i];
		int piece = Math.abs(before.piece(Position.from(move)));
		if (piece == Position.PAWN || piece == Position.KING) {
			return false;
		}
		int gained = ChessEngine.VALUE[Math.abs(before.piece(Position.to(move)))];
		Position after = positions[i + 1].copy();
		int worst = 0;
		for (int reply : after.legal()) {
			if (Position.to(reply) == Position.to(move)) {
				after.make(reply);
				int back = trade(after, Position.to(move));
				after.undo(reply);
				worst = Math.max(worst, ChessEngine.VALUE[piece] - back);
			}
		}
		return worst - gained >= 200;
	}

	/** What the side to move wins by capturing on a square, with the cheapest piece first. */
	private static int trade(Position p, int square) {
		int cheapest = 0;
		int value = Integer.MAX_VALUE;
		for (int move : p.legal()) {
			int piece = Math.abs(p.piece(Position.from(move)));
			int v = piece == Position.KING ? 5000 : ChessEngine.VALUE[piece];
			if (Position.to(move) == square && v < value) {
				value = v;
				cheapest = move;
			}
		}
		if (cheapest == 0) {
			return 0;
		}
		int won = ChessEngine.VALUE[Math.abs(p.piece(square))];
		p.make(cheapest);
		won -= trade(p, square);
		p.undo(cheapest);
		return Math.max(0, won);
	}

	/** How close a side played to the best moves, 0 to 100, or -1 while nothing is known. */
	public double accuracy(boolean white) {
		double sum = 0;
		int n = 0;
		for (int i = white ? 0 : 1; i < plies; i += 2) {
			if (kind(i) != null) {
				int color = white ? 1 : -1;
				double lost = Math.max(0, chance(score(i) * color) - chance(score(i + 1) * color));
				sum += Math.max(0, Math.min(100, 103.1668 * Math.exp(-0.04354 * lost) - 3.1669));
				n++;
			}
		}
		return n == 0 ? -1 : sum / n;
	}

	public int count(boolean white, Kind kind) {
		int n = 0;
		for (int i = white ? 0 : 1; i < plies; i += 2) {
			if (kind(i) == kind) {
				n++;
			}
		}
		return n;
	}
}
