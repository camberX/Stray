package dev.stray.client.chess;

import java.util.Random;

/**
 * A chess position that can play and take back moves. Squares are 0x88 (rank * 16 + file, a1 = 0);
 * pieces are 1 pawn, 2 knight, 3 bishop, 4 rook, 5 queen, 6 king, negative for black. A move is
 * from | to << 7 | promotion << 14. Keeps the hash and the piece-square score up to date for
 * {@link ChessEngine}.
 */
public final class Position {
	public static final int PAWN = 1, KNIGHT = 2, BISHOP = 3, ROOK = 4, QUEEN = 5, KING = 6;
	private static final int[] KNIGHT_STEPS = {33, 31, 18, 14, -33, -31, -18, -14};
	private static final int[] ROOK_STEPS = {16, -16, 1, -1};
	private static final int[] BISHOP_STEPS = {17, 15, -17, -15};
	private static final int[] ALL_STEPS = {16, -16, 1, -1, 17, 15, -17, -15};
	private static final int MAX_PLY = 2048;
	/** Castling rights that survive a move from or to a square. */
	private static final int[] KEEP = new int[128];
	private static final long[][] PIECE_KEYS = new long[13][128];
	private static final long[] CASTLE_KEYS = new long[16];
	private static final long[] FILE_KEYS = new long[8];
	private static final long SIDE_KEY;

	static {
		Random random = new Random(20261231L);
		for (long[] keys : PIECE_KEYS) {
			for (int i = 0; i < 128; i++) {
				keys[i] = random.nextLong();
			}
		}
		for (int i = 0; i < 16; i++) {
			CASTLE_KEYS[i] = random.nextLong();
		}
		for (int i = 0; i < 8; i++) {
			FILE_KEYS[i] = random.nextLong();
		}
		SIDE_KEY = random.nextLong();
		java.util.Arrays.fill(KEEP, 15);
		KEEP[0x04] = 12;
		KEEP[0x74] = 3;
		KEEP[0x07] = 14;
		KEEP[0x00] = 13;
		KEEP[0x77] = 11;
		KEEP[0x70] = 7;
	}

	final byte[] board = new byte[128];
	/** 1 when white is to move, -1 for black. */
	int side = 1;
	/** 1 white short, 2 white long, 4 black short, 8 black long. */
	int castle = 15;
	int passant = -1;
	/** Halfmoves since the last capture or pawn move. */
	int quiet;
	int whiteKing;
	int blackKing;
	long hash;
	/** Material and squares, from white's side, for the middlegame and the endgame. */
	int middle;
	int end;
	/** Pieces left: 24 at the start, 0 with only kings and pawns. */
	int phase;
	int ply;

	private final int[] taken = new int[MAX_PLY];
	private final int[] oldCastle = new int[MAX_PLY];
	private final int[] oldPassant = new int[MAX_PLY];
	private final int[] oldQuiet = new int[MAX_PLY];
	final long[] hashes = new long[MAX_PLY];

	public Position() {
		this("rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1");
	}

	public Position(String fen) {
		String[] parts = fen.trim().split("\\s+");
		int rank = 7;
		int file = 0;
		for (char c : parts[0].toCharArray()) {
			if (c == '/') {
				rank--;
				file = 0;
			} else if (Character.isDigit(c)) {
				file += c - '0';
			} else {
				int kind = "pnbrqk".indexOf(Character.toLowerCase(c)) + 1;
				put(rank * 16 + file++, Character.isUpperCase(c) ? kind : -kind);
			}
		}
		side = parts.length > 1 && parts[1].equals("b") ? -1 : 1;
		String rights = parts.length > 2 ? parts[2] : "-";
		castle = (rights.indexOf('K') >= 0 ? 1 : 0) | (rights.indexOf('Q') >= 0 ? 2 : 0) | (rights.indexOf('k') >= 0 ? 4 : 0) | (rights.indexOf('q') >= 0 ? 8 : 0);
		passant = parts.length > 3 && parts[3].length() == 2 ? square(parts[3], 0) : -1;
		quiet = parts.length > 4 ? Integer.parseInt(parts[4]) : 0;
		hash ^= CASTLE_KEYS[castle] ^ (side < 0 ? SIDE_KEY : 0) ^ (passant >= 0 ? FILE_KEYS[passant & 7] : 0);
	}

	/** The position after the given moves ("e2e4 e7e5") from the start. */
	public static Position after(Iterable<String> moves) {
		Position p = new Position();
		for (String text : moves) {
			p.make(p.parse(text));
		}
		return p;
	}

	public Position copy() {
		Position p = new Position("8/8/8/8/8/8/8/8 w - -");
		System.arraycopy(board, 0, p.board, 0, 128);
		p.side = side;
		p.castle = castle;
		p.passant = passant;
		p.quiet = quiet;
		p.whiteKing = whiteKing;
		p.blackKing = blackKing;
		p.hash = hash;
		p.middle = middle;
		p.end = end;
		p.phase = phase;
		p.ply = ply;
		System.arraycopy(hashes, 0, p.hashes, 0, ply);
		return p;
	}

	private void put(int at, int piece) {
		board[at] = (byte) piece;
		score(at, piece, 1);
		if (piece == KING) {
			whiteKing = at;
		} else if (piece == -KING) {
			blackKing = at;
		}
	}

	private void score(int at, int piece, int sign) {
		hash ^= PIECE_KEYS[piece + 6][at];
		int kind = Math.abs(piece);
		int s = piece > 0 ? sign : -sign;
		int spot = piece > 0 ? (7 - (at >> 4)) * 8 + (at & 7) : (at >> 4) * 8 + (at & 7);
		middle += s * (ChessEngine.VALUE[kind] + ChessEngine.MIDDLE[kind][spot]);
		end += s * (ChessEngine.VALUE_END[kind] + ChessEngine.END[kind][spot]);
		phase += sign * ChessEngine.PHASE[kind];
	}

	private void remove(int at) {
		score(at, board[at], -1);
		board[at] = 0;
	}

	public static int from(int move) {
		return move & 127;
	}

	public static int to(int move) {
		return move >> 7 & 127;
	}

	public static int promotion(int move) {
		return move >> 14;
	}

	static int move(int from, int to, int promotion) {
		return from | to << 7 | promotion << 14;
	}

	public int piece(int square) {
		return board[square];
	}

	public boolean whiteToMove() {
		return side > 0;
	}

	public int king(int color) {
		return color > 0 ? whiteKing : blackKing;
	}

	public void make(int move) {
		int from = move & 127;
		int to = move >> 7 & 127;
		int promotion = move >> 14;
		int piece = board[from];
		int kind = Math.abs(piece);
		int victim = to;
		if (kind == PAWN && to == passant && board[to] == 0) {
			victim = to - 16 * side;
		}
		taken[ply] = board[victim];
		oldCastle[ply] = castle;
		oldPassant[ply] = passant;
		oldQuiet[ply] = quiet;
		hashes[ply++] = hash;
		if (board[victim] != 0) {
			remove(victim);
			quiet = 0;
		} else {
			quiet = kind == PAWN ? 0 : quiet + 1;
		}
		remove(from);
		put(to, promotion != 0 ? promotion * side : piece);
		if (kind == KING && Math.abs(to - from) == 2) {
			int rook = to > from ? to + 1 : to - 2;
			remove(rook);
			put(to > from ? to - 1 : to + 1, ROOK * side);
		}
		hash ^= CASTLE_KEYS[castle];
		castle &= KEEP[from] & KEEP[to];
		hash ^= CASTLE_KEYS[castle];
		if (passant >= 0) {
			hash ^= FILE_KEYS[passant & 7];
		}
		passant = -1;
		if (kind == PAWN && Math.abs(to - from) == 32 && (pawnAt(to + 1, -side) || pawnAt(to - 1, -side))) {
			// Only where it can matter, so repeated positions hash the same.
			passant = (from + to) / 2;
			hash ^= FILE_KEYS[passant & 7];
		}
		side = -side;
		hash ^= SIDE_KEY;
	}

	private boolean pawnAt(int square, int color) {
		return (square & 0x88) == 0 && board[square] == color;
	}

	public void undo(int move) {
		int from = move & 127;
		int to = move >> 7 & 127;
		side = -side;
		ply--;
		int piece = move >> 14 != 0 ? side : board[to];
		remove(to);
		put(from, piece);
		int kind = Math.abs(piece);
		if (kind == KING && Math.abs(to - from) == 2) {
			remove(to > from ? to - 1 : to + 1);
			put(to > from ? to + 1 : to - 2, ROOK * side);
		}
		passant = oldPassant[ply];
		if (taken[ply] != 0) {
			put(kind == PAWN && to == passant ? to - 16 * side : to, taken[ply]);
		}
		castle = oldCastle[ply];
		quiet = oldQuiet[ply];
		hash = hashes[ply];
	}

	/** Passes the turn, for the engine's null moves. */
	void makeNull() {
		oldPassant[ply] = passant;
		oldQuiet[ply] = quiet;
		hashes[ply++] = hash;
		if (passant >= 0) {
			hash ^= FILE_KEYS[passant & 7];
		}
		passant = -1;
		quiet = 0;
		side = -side;
		hash ^= SIDE_KEY;
	}

	void undoNull() {
		ply--;
		side = -side;
		passant = oldPassant[ply];
		quiet = oldQuiet[ply];
		hash = hashes[ply];
	}

	public boolean attacked(int square, int by) {
		if (pawnAt(square - 16 * by - 1, by) || pawnAt(square - 16 * by + 1, by)) {
			return true;
		}
		for (int step : KNIGHT_STEPS) {
			int at = square + step;
			if ((at & 0x88) == 0 && board[at] == KNIGHT * by) {
				return true;
			}
		}
		for (int i = 0; i < 8; i++) {
			int step = ALL_STEPS[i];
			int at = square + step;
			if ((at & 0x88) == 0 && board[at] == KING * by) {
				return true;
			}
			while ((at & 0x88) == 0) {
				int piece = board[at];
				if (piece != 0) {
					if (piece == QUEEN * by || piece == (i < 4 ? ROOK : BISHOP) * by) {
						return true;
					}
					break;
				}
				at += step;
			}
		}
		return false;
	}

	public boolean inCheck() {
		return attacked(king(side), -side);
	}

	/** Whether the side that just moved left its king in check. */
	boolean illegal() {
		return attacked(king(-side), side);
	}

	/** Moves that may still leave the king in check. Returns how many were written to {@code out}. */
	int generate(int[] out, boolean captures) {
		int n = 0;
		for (int from = 0; from < 120; from++) {
			if ((from & 0x88) != 0 || board[from] * side <= 0) {
				continue;
			}
			int kind = Math.abs(board[from]);
			if (kind == PAWN) {
				int one = from + 16 * side;
				for (int d = -1; d <= 1; d += 2) {
					int to = one + d;
					if ((to & 0x88) == 0 && (board[to] * side < 0 || to == passant)) {
						n = pawn(out, n, from, to);
					}
				}
				if (board[one] == 0) {
					boolean last = (one >> 4) % 7 == 0;
					if (!captures || last) {
						n = pawn(out, n, from, one);
					}
					if (!captures && from >> 4 == (side > 0 ? 1 : 6) && board[one + 16 * side] == 0) {
						out[n++] = move(from, one + 16 * side, 0);
					}
				}
				continue;
			}
			int[] steps = kind == KNIGHT ? KNIGHT_STEPS : kind == BISHOP ? BISHOP_STEPS : kind == ROOK ? ROOK_STEPS : ALL_STEPS;
			boolean slides = kind != KNIGHT && kind != KING;
			for (int step : steps) {
				for (int to = from + step; (to & 0x88) == 0; to += step) {
					int target = board[to];
					if (target * side > 0) {
						break;
					}
					if (target != 0 || !captures) {
						out[n++] = move(from, to, 0);
					}
					if (target != 0 || !slides) {
						break;
					}
				}
			}
			if (kind == KING && !captures) {
				int rights = side > 0 ? castle & 3 : castle >> 2;
				if ((rights & 1) != 0 && board[from + 1] == 0 && board[from + 2] == 0 && !attacked(from, -side) && !attacked(from + 1, -side)) {
					out[n++] = move(from, from + 2, 0);
				}
				if ((rights & 2) != 0 && board[from - 1] == 0 && board[from - 2] == 0 && board[from - 3] == 0 && !attacked(from, -side) && !attacked(from - 1, -side)) {
					out[n++] = move(from, from - 2, 0);
				}
			}
		}
		return n;
	}

	private static int pawn(int[] out, int n, int from, int to) {
		if ((to >> 4) % 7 != 0) {
			out[n++] = move(from, to, 0);
			return n;
		}
		for (int promotion = QUEEN; promotion >= KNIGHT; promotion--) {
			out[n++] = move(from, to, promotion);
		}
		return n;
	}

	public int[] legal() {
		int[] all = new int[256];
		int n = generate(all, false);
		int kept = 0;
		for (int i = 0; i < n; i++) {
			make(all[i]);
			if (!illegal()) {
				all[kept++] = all[i];
			}
			undo(all[i]);
		}
		return java.util.Arrays.copyOf(all, kept);
	}

	/** How often this position has been on the board, this time included. */
	public int repeated() {
		int times = 1;
		for (int i = ply - 2; i >= 0 && i >= ply - quiet; i -= 2) {
			if (hashes[i] == hash) {
				times++;
			}
		}
		return times;
	}

	/** Not enough pieces left for either side to ever mate. */
	public boolean dead() {
		int knights = 0;
		int light = 0;
		int dark = 0;
		for (int at = 0; at < 120; at++) {
			if ((at & 0x88) != 0) {
				continue;
			}
			switch (Math.abs(board[at])) {
				case PAWN, ROOK, QUEEN -> {
					return false;
				}
				case KNIGHT -> knights++;
				case BISHOP -> {
					if (((at >> 4) + at & 1) == 0) {
						dark++;
					} else {
						light++;
					}
				}
				default -> {
				}
			}
		}
		return knights > 0 ? knights == 1 && light + dark == 0 : light == 0 || dark == 0;
	}

	public static int square(String text, int at) {
		return (text.charAt(at + 1) - '1') * 16 + text.charAt(at) - 'a';
	}

	public static String name(int square) {
		return "" + (char) ('a' + (square & 7)) + (char) ('1' + (square >> 4));
	}

	/** "e2e4" or "e7e8q". */
	public static String text(int move) {
		int promotion = promotion(move);
		return name(from(move)) + name(to(move)) + (promotion == 0 ? "" : String.valueOf(" pnbrqk".charAt(promotion)));
	}

	public static int parseMove(String text) {
		return move(square(text, 0), square(text, 2), text.length() > 4 ? "pnbrqk".indexOf(text.charAt(4)) + 1 : 0);
	}

	public int parse(String text) {
		return parseMove(text);
	}

	/** A legal move as it is written down: "Nbd7", "exd5", "O-O", "e8=Q#". */
	public String san(int move) {
		int from = from(move);
		int to = to(move);
		int kind = Math.abs(board[from]);
		StringBuilder out = new StringBuilder();
		if (kind == KING && Math.abs(to - from) == 2) {
			out.append(to > from ? "O-O" : "O-O-O");
		} else {
			boolean takes = board[to] != 0 || kind == PAWN && (from & 7) != (to & 7);
			if (kind == PAWN) {
				if (takes) {
					out.append((char) ('a' + (from & 7)));
				}
			} else {
				out.append(" PNBRQK".charAt(kind));
				boolean twin = false;
				boolean sameFile = false;
				boolean sameRank = false;
				for (int other : legal()) {
					int at = from(other);
					if (at != from && to(other) == to && board[at] == board[from]) {
						twin = true;
						sameFile |= (at & 7) == (from & 7);
						sameRank |= at >> 4 == from >> 4;
					}
				}
				if (twin && (!sameFile || sameRank)) {
					out.append((char) ('a' + (from & 7)));
				}
				if (twin && sameFile) {
					out.append((char) ('1' + (from >> 4)));
				}
			}
			if (takes) {
				out.append('x');
			}
			out.append(name(to));
			if (promotion(move) != 0) {
				out.append('=').append(" PNBRQK".charAt(promotion(move)));
			}
		}
		make(move);
		if (inCheck()) {
			out.append(legal().length == 0 ? '#' : '+');
		}
		undo(move);
		return out.toString();
	}
}
