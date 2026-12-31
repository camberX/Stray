package dev.stray.client.chess;

import java.util.random.RandomGenerator;

/** The computer opponents, easiest first. */
public enum Bot {
	CHICKEN("Chicken", "Beginner", "Pecks at random pieces", 1, 260, 0.30f, 0),
	ZOMBIE("Zombie", "Easy", "Sees one move ahead, mostly", 2, 130, 0.10f, 0),
	SKELETON("Skeleton", "Medium", "Punishes hanging pieces", 3, 60, 0.02f, 0),
	ENDERMAN("Enderman", "Hard", "Plans a few moves deep", 4, 20, 0f, 0),
	WITHER("Wither", "Expert", "Rarely gives anything away", 0, 0, 0f, 250),
	DRAGON("Ender Dragon", "Master", "Takes its time and shows no mercy", 0, 0, 0f, 1500);

	public final String label;
	public final String tier;
	public final String about;
	private final int depth;
	/** Hundredths of a pawn it misjudges a move by. */
	private final int noise;
	private final float slip;
	/** Thinking time of the ones that always play their best. */
	private final int millis;

	Bot(String label, String tier, String about, int depth, int noise, float slip, int millis) {
		this.label = label;
		this.tier = tier;
		this.about = about;
		this.depth = depth;
		this.noise = noise;
		this.slip = slip;
		this.millis = millis;
	}

	/** The move it plays. Blocks while it thinks. */
	int choose(Position p, ChessEngine engine, RandomGenerator random) {
		int[] moves = p.legal();
		if (moves.length == 0) {
			return 0;
		}
		if (this.ordinal() >= SKELETON.ordinal()) {
			int book = Openings.reply(p, random);
			if (book != 0) {
				return book;
			}
		}
		if (millis > 0) {
			int move = engine.search(p, 30, millis).move();
			return move != 0 ? move : moves[0];
		}
		if (random.nextFloat() < slip) {
			return moves[random.nextInt(moves.length)];
		}
		int[] scores = engine.scores(p, moves, depth);
		int best = 0;
		double top = Double.NEGATIVE_INFINITY;
		for (int i = 0; i < moves.length; i++) {
			double score = scores[i] + random.nextGaussian() * noise;
			if (score > top) {
				top = score;
				best = i;
			}
		}
		return moves[best];
	}
}
