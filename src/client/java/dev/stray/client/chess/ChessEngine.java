package dev.stray.client.chess;

import java.util.Arrays;

/**
 * A small chess engine: plays the bots and reviews finished games. It runs on your own computer,
 * on a background thread, and never looks at a running game against another player.
 */
public final class ChessEngine {
	public static final int MATE = 30_000;
	/** Scores past this are a forced mate. */
	public static final int MATE_NEAR = 29_000;
	private static final int INFINITE = 32_000;
	private static final int MAX_DEPTH = 40;
	private static final int TABLE = 1 << 18;

	static final int[] VALUE = {0, 100, 320, 330, 500, 900, 0};
	static final int[] VALUE_END = {0, 120, 300, 320, 520, 930, 0};
	static final int[] PHASE = {0, 0, 1, 1, 2, 4, 0};
	private static final int[] PASSED = {0, 8, 14, 26, 46, 78, 120, 0};

	/** Where each piece likes to stand, seen from white with a8 first. */
	static final int[][] MIDDLE = {
		new int[64],
		{
			0, 0, 0, 0, 0, 0, 0, 0,
			50, 50, 50, 50, 50, 50, 50, 50,
			10, 10, 20, 30, 30, 20, 10, 10,
			5, 5, 10, 25, 25, 10, 5, 5,
			0, 0, 0, 22, 22, 0, 0, 0,
			5, -5, -10, 0, 0, -10, -5, 5,
			5, 10, 10, -22, -22, 10, 10, 5,
			0, 0, 0, 0, 0, 0, 0, 0
		},
		{
			-50, -40, -30, -30, -30, -30, -40, -50,
			-40, -20, 0, 0, 0, 0, -20, -40,
			-30, 0, 10, 15, 15, 10, 0, -30,
			-30, 5, 15, 20, 20, 15, 5, -30,
			-30, 0, 15, 20, 20, 15, 0, -30,
			-30, 5, 10, 15, 15, 10, 5, -30,
			-40, -20, 0, 5, 5, 0, -20, -40,
			-50, -40, -30, -30, -30, -30, -40, -50
		},
		{
			-20, -10, -10, -10, -10, -10, -10, -20,
			-10, 0, 0, 0, 0, 0, 0, -10,
			-10, 0, 5, 10, 10, 5, 0, -10,
			-10, 5, 5, 10, 10, 5, 5, -10,
			-10, 0, 10, 10, 10, 10, 0, -10,
			-10, 10, 10, 10, 10, 10, 10, -10,
			-10, 8, 0, 0, 0, 0, 8, -10,
			-20, -10, -10, -10, -10, -10, -10, -20
		},
		{
			0, 0, 0, 0, 0, 0, 0, 0,
			5, 10, 10, 10, 10, 10, 10, 5,
			-5, 0, 0, 0, 0, 0, 0, -5,
			-5, 0, 0, 0, 0, 0, 0, -5,
			-5, 0, 0, 0, 0, 0, 0, -5,
			-5, 0, 0, 0, 0, 0, 0, -5,
			-5, 0, 0, 0, 0, 0, 0, -5,
			0, 0, 0, 6, 6, 3, 0, 0
		},
		{
			-20, -10, -10, -5, -5, -10, -10, -20,
			-10, 0, 0, 0, 0, 0, 0, -10,
			-10, 0, 5, 5, 5, 5, 0, -10,
			-5, 0, 5, 5, 5, 5, 0, -5,
			0, 0, 5, 5, 5, 5, 0, -5,
			-10, 5, 5, 5, 5, 5, 0, -10,
			-10, 0, 5, 0, 0, 0, 0, -10,
			-20, -10, -10, -5, -5, -10, -10, -20
		},
		{
			-30, -40, -40, -50, -50, -40, -40, -30,
			-30, -40, -40, -50, -50, -40, -40, -30,
			-30, -40, -40, -50, -50, -40, -40, -30,
			-30, -40, -40, -50, -50, -40, -40, -30,
			-20, -30, -30, -40, -40, -30, -30, -20,
			-10, -20, -20, -20, -20, -20, -20, -10,
			15, 15, -5, -10, -10, -5, 15, 15,
			15, 30, 15, -5, 0, 5, 30, 18
		}
	};
	static final int[][] END = {
		MIDDLE[0],
		{
			0, 0, 0, 0, 0, 0, 0, 0,
			60, 60, 60, 60, 60, 60, 60, 60,
			35, 35, 35, 35, 35, 35, 35, 35,
			18, 18, 18, 18, 18, 18, 18, 18,
			8, 8, 8, 8, 8, 8, 8, 8,
			2, 2, 2, 2, 2, 2, 2, 2,
			0, 0, 0, 0, 0, 0, 0, 0,
			0, 0, 0, 0, 0, 0, 0, 0
		},
		MIDDLE[2], MIDDLE[3], MIDDLE[4], MIDDLE[5],
		{
			-50, -40, -30, -20, -20, -30, -40, -50,
			-30, -20, -10, 0, 0, -10, -20, -30,
			-30, -10, 20, 30, 30, 20, -10, -30,
			-30, -10, 30, 40, 40, 30, -10, -30,
			-30, -10, 30, 40, 40, 30, -10, -30,
			-30, -10, 20, 30, 30, 20, -10, -30,
			-30, -30, 0, 0, 0, 0, -30, -30,
			-50, -30, -30, -30, -30, -30, -30, -50
		}
	};

	/** What a search found. The score is for the side to move, in hundredths of a pawn. */
	public record Found(int move, int score, int depth) {
	}

	private final long[] keys = new long[TABLE];
	/** move (17 bits) | depth (6) | bound (2) | score + 32768 (16). */
	private final long[] entries = new long[TABLE];
	private final int[][] killers = new int[128][2];
	private final int[][] history = new int[13][128];
	private final int[][] lists = new int[128][256];
	private final int[][] ranks = new int[128][256];
	private volatile boolean cancelled;
	private boolean stopped;
	private long deadline;
	private long nodes;
	private int rootMove;
	private int rootSkip;

	/** Ends a running search soon; it returns what it has. The engine is done for after this. */
	public void cancel() {
		cancelled = true;
	}

	public boolean cancelled() {
		return cancelled;
	}

	public long nodes() {
		return nodes;
	}

	public Found search(Position position, int maxDepth, long millis) {
		return search(position, maxDepth, millis, 0);
	}

	/** The best move within a depth and a time, leaving {@code skip} out (to find the second best). */
	public Found search(Position original, int maxDepth, long millis, int skip) {
		Position p = original.copy();
		for (int[] pair : killers) {
			pair[0] = 0;
			pair[1] = 0;
		}
		for (int[] row : history) {
			Arrays.fill(row, 0);
		}
		rootSkip = skip;
		nodes = 0;
		stopped = false;
		deadline = System.nanoTime() + millis * 1_000_000L;
		long soft = System.nanoTime() + millis * 550_000L;
		Found best = new Found(0, 0, 0);
		int score = 0;
		for (int depth = 1; depth <= Math.min(maxDepth, MAX_DEPTH); depth++) {
			rootMove = 0;
			int window = depth < 4 ? INFINITE : 40;
			int low = Math.max(-INFINITE, score - window);
			int high = Math.min(INFINITE, score + window);
			int value = negamax(p, depth, low, high, 0, true);
			if (!stopped && (value <= low || value >= high)) {
				rootMove = 0;
				value = negamax(p, depth, -INFINITE, INFINITE, 0, true);
			}
			if (stopped) {
				break;
			}
			score = value;
			if (rootMove == 0) {
				break;
			}
			best = new Found(rootMove, score, depth);
			if (Math.abs(score) > MATE_NEAR && MATE - Math.abs(score) <= depth || System.nanoTime() > soft) {
				break;
			}
		}
		return best;
	}

	/** The score of every legal move at a fixed depth, for the bots that don't always play the best one. */
	public int[] scores(Position original, int[] moves, int depth) {
		Position p = original.copy();
		int[] out = new int[moves.length];
		rootSkip = 0;
		stopped = false;
		deadline = System.nanoTime() + 4_000_000_000L;
		for (int i = 0; i < moves.length; i++) {
			p.make(moves[i]);
			out[i] = p.repeated() > 1 || p.dead() ? 0 : -negamax(p, depth - 1, -INFINITE, INFINITE, 1, true);
			p.undo(moves[i]);
		}
		return out;
	}

	private boolean out() {
		if ((++nodes & 1023) == 0 && (cancelled || System.nanoTime() > deadline)) {
			stopped = true;
		}
		return stopped;
	}

	private int negamax(Position p, int depth, int alpha, int beta, int ply, boolean nullAllowed) {
		if (out()) {
			return 0;
		}
		if (ply > 0) {
			if (p.quiet >= 100 || p.repeated() > 1 || p.dead()) {
				return 0;
			}
			alpha = Math.max(alpha, -MATE + ply);
			beta = Math.min(beta, MATE - ply - 1);
			if (alpha >= beta) {
				return alpha;
			}
		}
		boolean check = p.inCheck();
		if (check) {
			depth++;
		}
		if (depth <= 0) {
			return quiesce(p, alpha, beta, ply);
		}
		if (ply >= 100) {
			return evaluate(p);
		}
		int slot = (int) (p.hash & TABLE - 1);
		int hashMove = 0;
		boolean skipping = ply == 0 && rootSkip != 0;
		if (keys[slot] == p.hash && !skipping) {
			long entry = entries[slot];
			hashMove = (int) (entry & 0x1FFFF);
			int bound = (int) (entry >> 23 & 3);
			int value = fromTable((int) (entry >> 25 & 0xFFFF) - 32768, ply);
			if (ply > 0 && (entry >> 17 & 63) >= depth && (bound == 0 || bound == 1 && value >= beta || bound == 2 && value <= alpha)) {
				return value;
			}
		}
		if (nullAllowed && !check && depth >= 3 && ply > 0 && p.phase > 3 && Math.abs(beta) < MATE_NEAR && evaluate(p) >= beta) {
			p.makeNull();
			int value = -negamax(p, depth - 3 - depth / 5, -beta, -beta + 1, ply + 1, false);
			p.undoNull();
			if (stopped) {
				return 0;
			}
			if (value >= beta) {
				return beta;
			}
		}
		int[] moves = lists[ply];
		int[] rank = ranks[ply];
		int n = p.generate(moves, false);
		for (int i = 0; i < n; i++) {
			rank[i] = rank(p, moves[i], hashMove, ply);
		}
		int best = -INFINITE;
		int bestMove = 0;
		int start = alpha;
		int played = 0;
		for (int i = 0; i < n; i++) {
			int move = pick(moves, rank, n, i);
			if (skipping && move == rootSkip) {
				continue;
			}
			boolean quiet = p.board[Position.to(move)] == 0 && move >> 14 == 0;
			p.make(move);
			if (p.illegal()) {
				p.undo(move);
				continue;
			}
			played++;
			int value;
			if (played == 1) {
				value = -negamax(p, depth - 1, -beta, -alpha, ply + 1, true);
			} else {
				int less = quiet && depth >= 3 && played > 4 && !check ? (played > 14 ? 2 : 1) : 0;
				value = -negamax(p, depth - 1 - less, -alpha - 1, -alpha, ply + 1, true);
				if (value > alpha && less > 0) {
					value = -negamax(p, depth - 1, -alpha - 1, -alpha, ply + 1, true);
				}
				if (value > alpha && value < beta) {
					value = -negamax(p, depth - 1, -beta, -alpha, ply + 1, true);
				}
			}
			p.undo(move);
			if (stopped) {
				return 0;
			}
			if (value > best) {
				best = value;
				bestMove = move;
				if (ply == 0) {
					rootMove = move;
				}
			}
			if (value > alpha) {
				alpha = value;
			}
			if (alpha >= beta) {
				if (quiet) {
					if (killers[ply][0] != move) {
						killers[ply][1] = killers[ply][0];
						killers[ply][0] = move;
					}
					history[p.board[Position.from(move)] + 6][Position.to(move)] += depth * depth;
				}
				break;
			}
		}
		if (played == 0) {
			return check ? -MATE + ply : 0;
		}
		if (!skipping) {
			int bound = best >= beta ? 1 : best <= start ? 2 : 0;
			keys[slot] = p.hash;
			entries[slot] = bestMove | (long) Math.min(depth, 63) << 17 | (long) bound << 23 | (long) (toTable(best, ply) + 32768) << 25;
		}
		return best;
	}

	/** Mates are stored as seen from the position, not from the root. */
	private static int toTable(int score, int ply) {
		return score > MATE_NEAR ? score + ply : score < -MATE_NEAR ? score - ply : score;
	}

	private static int fromTable(int score, int ply) {
		return score > MATE_NEAR ? score - ply : score < -MATE_NEAR ? score + ply : score;
	}

	/** Plays captures out, so the evaluation never stops in the middle of a trade. */
	private int quiesce(Position p, int alpha, int beta, int ply) {
		if (out()) {
			return 0;
		}
		int stand = evaluate(p);
		if (stand >= beta || ply >= 120) {
			return stand;
		}
		alpha = Math.max(alpha, stand);
		int[] moves = lists[ply];
		int[] rank = ranks[ply];
		int n = p.generate(moves, true);
		for (int i = 0; i < n; i++) {
			rank[i] = rank(p, moves[i], 0, ply);
		}
		int best = stand;
		for (int i = 0; i < n; i++) {
			int move = pick(moves, rank, n, i);
			int gain = VALUE[Math.abs(p.board[Position.to(move)])] + (move >> 14 != 0 ? 800 : 0);
			if (stand + gain + 200 < alpha) {
				continue;
			}
			p.make(move);
			if (p.illegal()) {
				p.undo(move);
				continue;
			}
			int value = -quiesce(p, -beta, -alpha, ply + 1);
			p.undo(move);
			if (stopped) {
				return 0;
			}
			if (value > best) {
				best = value;
			}
			if (value >= beta) {
				return value;
			}
			alpha = Math.max(alpha, value);
		}
		return best;
	}

	private int rank(Position p, int move, int hashMove, int ply) {
		if (move == hashMove) {
			return 1 << 30;
		}
		int victim = Math.abs(p.board[Position.to(move)]);
		int piece = p.board[Position.from(move)];
		if (victim != 0) {
			return (1 << 28) + victim * 16 - Math.abs(piece);
		}
		if (move >> 14 != 0) {
			return (1 << 27) + (move >> 14);
		}
		if (move == killers[ply][0]) {
			return 1 << 26;
		}
		if (move == killers[ply][1]) {
			return (1 << 26) - 1;
		}
		return Math.min(history[piece + 6][Position.to(move)], 1 << 25);
	}

	private static int pick(int[] moves, int[] rank, int n, int at) {
		int best = at;
		for (int i = at + 1; i < n; i++) {
			if (rank[i] > rank[best]) {
				best = i;
			}
		}
		int move = moves[best];
		moves[best] = moves[at];
		moves[at] = move;
		int r = rank[best];
		rank[best] = rank[at];
		rank[at] = r;
		return move;
	}

	private final int[] pawns = new int[20];

	/** Material, squares and pawn structure, for the side to move. */
	int evaluate(Position p) {
		int middle = p.middle;
		int end = p.end;
		// Per file (1 to 8): white pawns, their most advanced and rearmost rank as bits, the same for black.
		Arrays.fill(pawns, 0);
		int bishops = 0;
		int blackBishops = 0;
		for (int at = 0; at < 120; at++) {
			if ((at & 0x88) != 0) {
				at += 7;
				continue;
			}
			int piece = p.board[at];
			if (piece == Position.PAWN) {
				pawns[(at & 7) + 1] |= 1 << (at >> 4);
			} else if (piece == -Position.PAWN) {
				pawns[(at & 7) + 11] |= 1 << (at >> 4);
			} else if (piece == Position.BISHOP) {
				bishops++;
			} else if (piece == -Position.BISHOP) {
				blackBishops++;
			}
		}
		if (bishops > 1) {
			middle += 28;
			end += 42;
		}
		if (blackBishops > 1) {
			middle -= 28;
			end -= 42;
		}
		for (int file = 1; file <= 8; file++) {
			int white = pawns[file];
			int black = pawns[file + 10];
			if (white != 0) {
				if ((white & white - 1) != 0) {
					middle -= 10;
					end -= 20;
				}
				if ((pawns[file - 1] | pawns[file + 1]) == 0) {
					middle -= 12;
					end -= 12;
				}
				int top = 31 - Integer.numberOfLeadingZeros(white);
				if ((pawns[file + 9] | black | pawns[file + 11]) >> top + 1 == 0) {
					middle += PASSED[top] / 2;
					end += PASSED[top];
				}
			}
			if (black != 0) {
				if ((black & black - 1) != 0) {
					middle += 10;
					end += 20;
				}
				if ((pawns[file + 9] | pawns[file + 11]) == 0) {
					middle += 12;
					end += 12;
				}
				int top = Integer.numberOfTrailingZeros(black);
				if (((pawns[file - 1] | white | pawns[file + 1]) & (1 << top) - 1) == 0) {
					middle -= PASSED[7 - top] / 2;
					end -= PASSED[7 - top];
				}
			}
		}
		for (int color = 1; color >= -1; color -= 2) {
			// A king behind its own pawns is safer while the big pieces are on.
			int king = p.king(color);
			int file = (king & 7) + 1;
			int base = color > 0 ? 0 : 10;
			for (int f = Math.max(1, file - 1); f <= Math.min(8, file + 1); f++) {
				if (pawns[base + f] == 0) {
					middle -= color * 18;
				}
			}
		}
		int phase = Math.min(24, p.phase);
		int score = (middle * phase + end * (24 - phase)) / 24;
		if (phase < 8 && Math.abs(end) > 300) {
			// Winning with few pieces left: drive the other king to the edge and walk up to it.
			int color = end > 0 ? 1 : -1;
			int lost = p.king(-color);
			int won = p.king(color);
			int edge = Math.abs(2 * (lost & 7) - 7) + Math.abs(2 * (lost >> 4) - 7);
			int apart = Math.abs((lost & 7) - (won & 7)) + Math.abs((lost >> 4) - (won >> 4));
			score += color * (edge * 5 + (14 - apart) * 4);
		}
		return p.side * score + 8;
	}
}
