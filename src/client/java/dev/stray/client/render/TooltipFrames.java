package dev.stray.client.render;

/**
 * The item tooltip styles: pixel art frames in one colour (the item's rarity or the theme), drawn
 * from plain rectangles. Knows nothing of the game, only of a {@link Canvas}.
 */
public final class TooltipFrames {
	/** Style numbers as stored in the config. */
	public static final int VANILLA = 0;
	/** A style of its own for each rarity. */
	public static final int BY_RARITY = 1;
	public static final int SIMPLE = 2;
	public static final int REGAL = 3;
	public static final int ARCANE = 4;
	public static final int FROST = 5;
	public static final int INFERNAL = 6;
	public static final int VERDANT = 7;
	public static final int CELESTIAL = 8;
	public static final int CIRCUIT = 9;
	public static final int BLOSSOM = 10;
	/** Stray's own look; drawn by {@link TooltipStyle}, since it needs the game's blur. */
	public static final int STRAY = 11;
	public static final String[] LABELS = {"Vanilla", "By rarity", "Simple", "Regal", "Arcane", "Frost", "Infernal", "Verdant", "Celestial", "Circuit", "Blossom", "Stray"};

	/** How far the frame's outer line is from the text. */
	static final int PAD = 5;

	public interface Canvas {
		void fill(int x0, int y0, int x1, int y1, int argb);

		void gradient(int x0, int y0, int x1, int y1, int top, int bottom);
	}

	private final Canvas canvas;
	/** The outer line of the frame. */
	private final int x;
	private final int y;
	private final int w;
	private final int h;
	/** Seconds; stands still without animations. */
	private final double time;
	private final int light;
	private final int base;
	private final int dark;
	private final int deep;
	private final int shine;

	private TooltipFrames(Canvas canvas, int x, int y, int w, int h, int rgb, double time) {
		this.canvas = canvas;
		this.x = x - PAD;
		this.y = y - PAD;
		this.w = w + PAD * 2;
		this.h = h + PAD * 2;
		this.time = time;
		base = 0xFF000000 | rgb;
		light = mix(base, 0xFFFFFFFF, 0.45);
		shine = mix(base, 0xFFFFFFFF, 0.85);
		dark = mix(base, 0xFF000000, 0.45);
		deep = mix(base, 0xFF000000, 0.8);
	}

	/**
	 * Draws the background and frame around a tooltip's text.
	 *
	 * @param separator where to draw the line under the name (from the top of the text), or 0
	 */
	public static void draw(Canvas canvas, int style, int x, int y, int w, int h, int rgb, double time, int separator) {
		TooltipFrames f = new TooltipFrames(canvas, x, y, w, h, rgb, time);
		switch (style) {
			case REGAL -> f.regal();
			case ARCANE -> f.arcane();
			case FROST -> f.frost();
			case INFERNAL -> f.infernal();
			case VERDANT -> f.verdant();
			case CELESTIAL -> f.celestial();
			case CIRCUIT -> f.circuit();
			case BLOSSOM -> f.blossom();
			default -> f.simple();
		}
		if (separator > 0) {
			f.separator(y + separator);
		}
	}

	// ------------------------------------------------------------------ styles

	private void simple() {
		box(tint(0xF00C0C10, 0.06), tint(0xF0070709, 0.03));
		line(1, base, dark);
	}

	private static final String[] REGAL_CORNER = {
		"..kkkk........",
		".kllllkk......",
		"klckkcclkkkkk.",
		"klkwlkkcclllck",
		"klkllkdkkccckk",
		"kclkkdkkkkkk..",
		".kckdkclk.....",
		".klckkldk.....",
		"..klkkkk......",
		"..klck........",
		"..klck........",
		"..kcck........",
		"...kk.........",
	};
	private static final String[] REGAL_CREST = {
		"........k........",
		".......klk.......",
		"..kk..klwlk..kk..",
		".kllkklwlclkkllk.",
		"klcccklllcdkcccdk",
		".kkcddklcdkddckk.",
		"...kkk.kdk.kkk...",
		"........k........",
	};
	private static final String[] REGAL_FOOT = {
		"..kk..k..kk..",
		".kllkklkkllk.",
		"klccdlwldccdk",
		".kkddkckddkk.",
		"...kk.k.kk...",
	};

	/** Gold work: a double line, scrolled corners, a cut gem on top and light running around. */
	private void regal() {
		box(tint(0xF00E0B08, 0.10), tint(0xF0060505, 0.04));
		line(1, light, dark);
		line(3, alpha(dark, 0.55), alpha(deep, 0.75));
		sweep(1, 0.16, 18, shine);
		sweep(1, 0.16, 18, shine, 0.5);
		corners(REGAL_CORNER, 3, 3);
		if (w > 70) {
			art(REGAL_CREST, x + w / 2 - 8, y - 5, false, false);
			art(REGAL_FOOT, x + w / 2 - 6, y + h - 3, false, false);
			glint(x + w / 2, y - 3, 3.1);
		}
	}

	private static final String[] ARCANE_CORNER = {
		"....k....",
		"...klk...",
		"..klclk..",
		".klcwclk.",
		"klcwwwcdk",
		".kccwcdk.",
		"..kccdk..",
		"...kdk...",
		"....k....",
	};
	private static final String[][] RUNES = {
		{"l.l", "ll.", "l..", "ll.", "l.l"},
		{".l.", "l.l", ".l.", ".l.", "lll"},
		{"lll", "..l", ".l.", "l..", "lll"},
		{"l..", "l.l", "lll", "..l", "..l"},
		{".l.", "lll", "l.l", "l.l", ".l."},
		{"ll.", "l.l", "ll.", "l..", "l.."},
		{"l.l", ".l.", "lll", ".l.", "l.l"},
	};

	/** Runes that light up one after the other between crystals, and motes drifting up. */
	private void arcane() {
		box(tint(0xF00A0614, 0.14), tint(0xF0050309, 0.05));
		line(1, base, dark);
		int runes = Math.max(0, Math.min(9, (w - 40) / 12));
		int from = x + w / 2 - (runes * 12 - 9) / 2;
		if (runes > 0) {
			// The line opens up for them.
			canvas.fill(from - 5, y - 2, from + runes * 12 - 4, y + 4, 0xF0050309);
			canvas.fill(from - 6, y - 1, from - 5, y + 3, light);
			canvas.fill(from + runes * 12 - 4, y - 1, from + runes * 12 - 3, y + 3, light);
		}
		for (int i = 0; i < runes; i++) {
			double glow = Math.pow(0.5 + 0.5 * Math.cos(time * 1.7 - i * 0.7), 3);
			art(RUNES[(i * 5 + w) % RUNES.length], from + i * 12, y - 1, mix(dark, shine, 0.15 + 0.85 * glow));
		}
		corners(ARCANE_CORNER, 3, 3);
		for (int i = 0; i < 10; i++) {
			double life = frac(time * 0.13 + noise(i * 7 + 1));
			boolean left = i % 2 == 0;
			double sway = Math.sin(time * 1.3 + i * 2.1) * 2;
			int px = (int) Math.round((left ? x - 3 : x + w + 2) + sway);
			int py = (int) Math.round(y + h - life * (h + 6));
			dot(px, py, light, Math.sin(life * Math.PI) * 0.9);
		}
	}

	private static final String[] FROST_CORNER = {
		"k....kk......",
		"lk..klk..kk..",
		"klkklwk.klk..",
		".klclwkklck..",
		"..kclwlclkkk.",
		"...kclwccllck",
		".kkkllcwcckk.",
		"kllwwccck....",
		".kkkclck.....",
		"..klcck......",
		"..klkk.......",
		"...k.........",
	};

	/** Ice: crystals on the upper corners, icicles below, now and then a glint. */
	private void frost() {
		box(tint(0xF0081018, 0.16), tint(0xF0060A10, 0.07));
		line(1, shine, base);
		line(2, alpha(light, 0.25), alpha(base, 0.1));
		// Snow lying on the upper edge.
		for (int i = 10; i < w - 10; ) {
			int run = 2 + (int) (noise(i * 3 + 5) * 7);
			int end = Math.min(w - 10, i + run);
			if (noise(i + 91) > 0.35) {
				canvas.fill(x + i, y - 1, x + end, y, shine);
				if (run > 5) {
					canvas.fill(x + i + 1, y - 2, x + end - 2, y - 1, 0xFFFFFFFF);
				}
			}
			i = end + 1;
		}
		for (int i = 3; i < w - 4; i += 4) {
			double n = noise(i * 13 + 7);
			int length = n < 0.25 ? 0 : (int) (1 + n * n * 9);
			if (length > 0) {
				canvas.gradient(x + i, y + h, x + i + 1, y + h + length, light, base);
				canvas.gradient(x + i + 1, y + h, x + i + 2, y + h + Math.max(1, length * 2 / 3), base, dark);
				if (length > 5) {
					canvas.gradient(x + i - 1, y + h, x + i, y + h + length / 3, base, dark);
					// A drop that lets go.
					double fall = frac(time * 0.35 + n * 5);
					if (fall < 0.35) {
						dot(x + i, y + h + length + (int) (fall * fall * 60), light, 1 - fall * 2.8);
					}
				}
			}
		}
		art(FROST_CORNER, x - 4, y - 5, false, false);
		art(FROST_CORNER, x + w + 4 - 13, y - 5, true, false);
		for (int i = 0; i < 4; i++) {
			int side = (int) (noise(i + 40) * (w - 20));
			glint(x + 10 + side, i % 2 == 0 ? y + 1 : y + h - 2, 2.5 + i * 0.9);
		}
	}

	private static final String[] INFERNAL_CORNER = {
		"k...........",
		"lk..........",
		"klk.........",
		"klck........",
		".klckk......",
		".kdlcckkkkk.",
		"..kdcccllcck",
		"...kddccddk.",
		"....kkddkk..",
		"....kdk.....",
		"....kck.....",
		".....k......",
	};

	/** Fire along the top, horned corners, embers rising at the sides, a glowing lower edge. */
	private void infernal() {
		int hot = mix(light, 0xFFFFF0A0, 0.6);
		box(tint(0xF0120604, 0.08), tint(0xF0160603, 0.24));
		for (int i = 6; i < w - 7; i += 2) {
			double n = 0.5 * Math.sin(i * 0.33 + time * 5.1) + 0.3 * Math.sin(i * 0.71 - time * 7.3) + 0.4 * Math.sin(i * 0.13 + time * 2.2);
			int height = (int) Math.round(3 + n * 3.2 + noise(i * 5) * 2);
			if (height <= 0) {
				continue;
			}
			canvas.gradient(x + i, y - height, x + i + 2, y + 1, alpha(dark, 0.55), base);
			if (height > 2) {
				canvas.gradient(x + i, y - height / 2, x + i + 2, y + 1, base, hot);
			}
		}
		line(0, base, deep);
		line(1, hot, dark);
		double breath = 0.35 + 0.2 * Math.sin(time * 2.1);
		canvas.gradient(x + 2, y + h - 12, x + w - 2, y + h - 2, alpha(base, 0), alpha(base, breath));
		corners(INFERNAL_CORNER, 5, 6);
		for (int i = 0; i < 14; i++) {
			double life = frac(time * (0.25 + noise(i) * 0.2) + noise(i * 3 + 2));
			double px = i % 2 == 0 ? x - 2 - noise(i * 9) * 4 : x + w + 1 + noise(i * 9) * 4;
			px += Math.sin(time * 3 + i) * 1.5;
			dot((int) Math.round(px), (int) (y + h - life * (h + 8)), mix(hot, dark, life), 1 - life);
		}
	}

	private static final String[] LEAF = {
		".kk..",
		"klck.",
		"klcck",
		".kcdk",
		"..kk.",
	};
	private static final String[] VERDANT_CORNER = {
		"...kk........",
		"..klck..kkk..",
		"..klcckkllck.",
		"...kcdklccdk.",
		".kkkkdkcddkkk",
		"kllckkwkkkllk",
		"klccdkkkcclck",
		".kcddkkcdkkk.",
		"..kkkklck....",
		"....kclck....",
		"....kcdk.....",
		".....kk......",
	};

	/** A vine winding around the frame, leaves that sway a little, fireflies. */
	private void verdant() {
		box(tint(0xF0080D06, 0.10), tint(0xF0050804, 0.05));
		line(1, dark, deep);
		vine(true, y + 1);
		vine(true, y + h - 2);
		vine(false, x + 1);
		vine(false, x + w - 2);
		for (int i = 24, n = 0; i < w - 26; i += 19, n++) {
			int sway = (int) Math.round(Math.sin(time * 1.4 + n * 1.9) * 0.6);
			art(LEAF, x + i + sway, y - 4, n % 2 == 0, false);
			art(LEAF, x + w - i - 5 - sway, y + h - 1, n % 2 == 1, true);
		}
		for (int i = 22, n = 0; i < h - 24; i += 21, n++) {
			art(LEAF, x - 4, y + i, true, n % 2 == 0);
			art(LEAF, x + w - 1, y + i + 6, false, n % 2 == 1);
		}
		corners(VERDANT_CORNER, 4, 4);
		int fly = mix(light, 0xFFFFFF9A, 0.6);
		for (int i = 0; i < 6; i++) {
			double a = time * 0.4 + i * 1.7;
			int px = (int) (x + w / 2.0 + Math.sin(a * 0.9 + i) * (w / 2.0 + 5));
			int py = (int) (i % 2 == 0 ? y - 5 + Math.sin(a * 2.3) * 3 : y + h + 5 + Math.cos(a * 1.9) * 3);
			dot(px, py, fly, 0.35 + 0.65 * Math.max(0, Math.sin(time * 2 + i * 2.4)));
		}
	}

	private void vine(boolean across, int at) {
		int length = across ? w : h;
		int runStart = 6;
		int offset = wave(runStart);
		for (int i = 7; i <= length - 6; i++) {
			int next = i == length - 6 ? Integer.MIN_VALUE : wave(i);
			if (next == offset) {
				continue;
			}
			int o = at + offset;
			if (across) {
				canvas.fill(x + runStart, o + 1, x + i, o + 2, dark);
				canvas.fill(x + runStart, o, x + i, o + 1, offset < 0 ? light : base);
			} else {
				canvas.fill(o + 1, y + runStart, o + 2, y + i, dark);
				canvas.fill(o, y + runStart, o + 1, y + i, offset < 0 ? light : base);
			}
			runStart = i;
			offset = next;
		}
	}

	private static int wave(int i) {
		return (int) Math.round(Math.sin(i * 0.42) * 1.3);
	}

	private static final String[] MOON = {
		"...kkkkk...",
		"..klllckk..",
		".kwllk.....",
		"klwlk......",
		"klwlk....k.",
		"kclllk..klk",
		".kcllkkklk.",
		"..kcclllk..",
		"...kkkkk...",
	};

	/** The night sky: faint stars behind the text, a moon, star points in the corners and a comet. */
	private void celestial() {
		box(mix(0xF0050716, alpha(base, 0.94), 0.05), mix(0xF0120A26, alpha(base, 0.94), 0.12));
		int stars = Math.min(60, w * h / 260);
		for (int i = 0; i < stars; i++) {
			int px = x + 3 + (int) (noise(i * 11 + 3) * (w - 6));
			int py = y + 3 + (int) (noise(i * 17 + 5) * (h - 6));
			dot(px, py, i % 5 == 0 ? light : 0xFFFFFFFF, 0.08 + 0.26 * Math.pow(0.5 + 0.5 * Math.sin(time * 1.2 + i * 2.7), 4));
		}
		line(1, light, dark);
		sweep(1, 0.11, 34, 0xFFFFFFFF);
		star(x + 1, y + 1, 5, 0);
		star(x + w - 2, y + 1, 4, 1.4);
		star(x + 1, y + h - 2, 4, 2.6);
		star(x + w - 2, y + h - 2, 5, 3.9);
		if (w > 60) {
			art(MOON, x + w / 2 - 5, y - 6, false, false);
			star(x + w / 2 - 14, y - 2, 2, 0.7);
			star(x + w / 2 + 15, y - 3, 2, 2.1);
		}
	}

	private void star(int cx, int cy, int size, double phase) {
		double glow = 0.6 + 0.4 * Math.sin(time * 1.8 + phase);
		int arm = (int) Math.round(size * (0.7 + 0.3 * glow));
		int faint = alpha(light, 0.75 * glow);
		canvas.fill(cx - arm, cy, cx + arm + 1, cy + 1, faint);
		canvas.fill(cx, cy - arm, cx + 1, cy + arm + 1, faint);
		int core = Math.max(1, arm / 3);
		canvas.fill(cx - core, cy, cx + core + 1, cy + 1, 0xFFFFFFFF);
		canvas.fill(cx, cy - core, cx + 1, cy + core + 1, 0xFFFFFFFF);
		if (size > 3) {
			canvas.fill(cx - 1, cy - 1, cx + 2, cy + 2, shine);
			canvas.fill(cx, cy, cx + 1, cy + 1, 0xFFFFFFFF);
		}
	}

	private static final String[] CIRCUIT_CORNER = {
		"...kkkkkkkkk",
		"..kllllllllk",
		".klkkkkkkkkk",
		"klkccccccck.",
		"klkckkkkkk..",
		"klkck.......",
		"klkck.......",
		"klkck.......",
		"klkck.......",
		"klkck.......",
		"klkkk.......",
		"kkk.........",
	};

	/** Conductor paths with cut corners, solder points, and signals running through them. */
	private void circuit() {
		box(tint(0xF0060C0C, 0.10), tint(0xF0040708, 0.05));
		for (int i = 0; i < Math.min(40, h / 9); i++) {
			// Traces on the board, barely there.
			int ty = y + 6 + i * 9;
			if (ty > y + h - 6) {
				break;
			}
			int tx = x + 4 + (int) (noise(i * 3 + 9) * w * 0.4);
			int end = Math.min(x + w - 6, tx + 20 + (int) (noise(i * 7 + 1) * w * 0.6));
			canvas.fill(tx, ty, end, ty + 1, alpha(base, 0.07));
			canvas.fill(end, ty - 1, end + 2, ty + 2, alpha(base, 0.12));
		}
		line(1, base, base);
		for (int i = 0; i < 6; i++) {
			sweep(1, 0.09 * (i % 2 == 0 ? 1 : -1), 7, i % 2 == 0 ? shine : light, i / 6.0);
		}
		for (int i = 20, n = 0; i < w - 22; i += 17, n++) {
			pin(x + i, n % 2 == 0 ? y : y + h - 1, n % 2 == 0 ? -1 : 1, true, n);
		}
		for (int i = 20, n = 0; i < h - 20; i += 17, n++) {
			pin(n % 2 == 0 ? x : x + w - 1, y + i, n % 2 == 0 ? -1 : 1, false, n + 3);
		}
		corners(CIRCUIT_CORNER, 1, 1);
	}

	private void pin(int px, int py, int out, boolean across, int n) {
		int length = 2 + (int) (noise(n * 5 + 2) * 3);
		int color = Math.sin(time * 3 + n * 1.3) > 0.6 ? shine : dark;
		int from = Math.min(out, out * length);
		int to = Math.max(out, out * length) + 1;
		int tip = out * (length + 1);
		if (across) {
			canvas.fill(px, py + from, px + 1, py + to, base);
			canvas.fill(px - 1, py + Math.min(tip, tip + out), px + 2, py + Math.max(tip, tip + out) + 1, color);
		} else {
			canvas.fill(px + from, py, px + to, py + 1, base);
			canvas.fill(px + Math.min(tip, tip + out), py - 1, px + Math.max(tip, tip + out) + 1, py + 2, color);
		}
	}

	private static final String[] FLOWER = {
		"..kkk..",
		".klllk.",
		"klckclk",
		"klkwklk",
		"kcckcck",
		".kclck.",
		"..kkk..",
	};
	private static final String[] BUD = {
		".kk.",
		"klck",
		"kcdk",
		".kk.",
	};

	/** Branches with blossoms on two corners, and petals coming down. */
	private void blossom() {
		int bark = mix(0xFF5A3A2C, base, 0.15);
		int barkLight = mix(0xFF8C6248, base, 0.15);
		box(tint(0xF0120A0E, 0.12), tint(0xF00A0608, 0.05));
		line(1, base, dark);
		branch(1, bark, barkLight);
		branch(-1, bark, barkLight);
		for (int i = 0; i < 12; i++) {
			double life = frac(time * (0.10 + noise(i) * 0.06) + noise(i * 5 + 3));
			double lane = noise(i * 13 + 8);
			// Beside the text, not across it.
			double px = i % 2 == 0 ? x - 6 + lane * 6 : x + w - 1 + lane * 6;
			px += Math.sin(time * 1.6 + i * 1.9) * 2.5;
			int py = (int) (y - 4 + life * (h + 12));
			int color = i % 3 == 0 ? shine : light;
			double a = Math.sin(life * Math.PI);
			dot((int) px, py, color, a);
			if (Math.sin(time * 2.4 + i) > 0) {
				dot((int) px + 1, py, base, a);
			} else {
				dot((int) px, py + 1, base, a);
			}
		}
	}

	/** From the upper left corner (dir 1) or the lower right one (-1): along both edges. */
	private void branch(int dir, int bark, int barkLight) {
		int cx = dir > 0 ? x : x + w - 1;
		int cy = dir > 0 ? y : y + h - 1;
		int across = Math.min(58, w / 2 - 4);
		int down = Math.min(34, h / 2 - 4);
		for (int i = -4; i < across; i += 3) {
			int o = (int) Math.round(Math.sin(i * 0.19) * 1.6) - 1;
			rect(cx + dir * i, cy + dir * o, dir * 3, dir * 2, bark);
			rect(cx + dir * i, cy + dir * o, dir * 3, dir, barkLight);
		}
		for (int i = -2; i < down; i += 3) {
			int o = (int) Math.round(Math.sin(i * 0.23 + 1) * 1.4) - 1;
			rect(cx + dir * o, cy + dir * i, dir * 2, dir * 3, bark);
			rect(cx + dir * o, cy + dir * i, dir, dir * 3, barkLight);
		}
		int[][] flowers = {{1, 1}, {17, -3}, {36, 1}, {-1, 18}};
		for (int[] f : flowers) {
			if (f[0] < across - 3 && f[1] < down - 3) {
				art(FLOWER, cx + dir * f[0] - 3, cy + dir * f[1] - 3, dir < 0, dir < 0);
			}
		}
		int[][] buds = {{9, -4}, {27, 3}, {47, -2}, {-4, 10}, {1, 28}, {55, 2}};
		for (int[] b : buds) {
			if (b[0] < across && b[1] < down) {
				art(BUD, cx + dir * b[0] - 2, cy + dir * b[1] - 2, dir < 0, dir < 0);
			}
		}
	}

	// ------------------------------------------------------------------ parts

	/** Black line and background. */
	private void box(int top, int bottom) {
		canvas.fill(x + 1, y - 1, x + w - 1, y, 0xB0000000);
		canvas.fill(x + 1, y + h, x + w - 1, y + h + 1, 0xB0000000);
		canvas.fill(x - 1, y + 1, x, y + h - 1, 0xB0000000);
		canvas.fill(x + w, y + 1, x + w + 1, y + h - 1, 0xB0000000);
		canvas.gradient(x, y, x + w, y + h, top, bottom);
	}

	/** A one pixel line around, {@code in} pixels inside the frame. */
	private void line(int in, int top, int bottom) {
		int x1 = x + w - in;
		int y1 = y + h - in;
		canvas.fill(x + in, y + in, x1, y + in + 1, top);
		canvas.fill(x + in, y1 - 1, x1, y1, bottom);
		canvas.gradient(x + in, y + in + 1, x + in + 1, y1 - 1, top, bottom);
		canvas.gradient(x1 - 1, y + in + 1, x1, y1 - 1, top, bottom);
	}

	private void sweep(int in, double speed, int length, int color) {
		sweep(in, speed, length, color, 0);
	}

	/** Light with a tail running along {@link #line}; {@code speed} in laps per second. */
	private void sweep(int in, double speed, int length, int color, double start) {
		int across = w - 1 - in * 2;
		int down = h - 1 - in * 2;
		int lap = (across + down) * 2;
		double head = frac(time * speed + start) * lap;
		for (int i = 0; i < length; i++) {
			int at = Math.floorMod((int) head - (speed < 0 ? -i : i), lap);
			int px;
			int py;
			if (at < across) {
				px = at;
				py = 0;
			} else if (at < across + down) {
				px = across;
				py = at - across;
			} else if (at < across * 2 + down) {
				px = across * 2 + down - at;
				py = down;
			} else {
				px = 0;
				py = lap - at;
			}
			dot(x + in + px, y + in + py, color, 1.0 - (double) i / length);
		}
	}

	/** Under the item's name: fades out to both sides, with a point in the middle. */
	private void separator(int at) {
		int from = x + 6;
		int to = x + w - 6;
		int steps = 8;
		for (int i = 0; i < steps * 2; i++) {
			int a = from + (to - from) * i / (steps * 2);
			int b = from + (to - from) * (i + 1) / (steps * 2);
			double middle = 1 - Math.abs(i + 0.5 - steps) / steps;
			canvas.fill(a, at, b, at + 1, alpha(base, 0.1 + 0.75 * middle));
		}
		int middle = x + w / 2;
		canvas.fill(middle - 1, at, middle + 2, at + 1, light);
		canvas.fill(middle, at - 1, middle + 1, at + 2, light);
	}

	/** A small cross that lights up once every {@code every} seconds. */
	private void glint(int cx, int cy, double every) {
		double t = frac(time / every + noise(cx * 3 + cy)) * every;
		if (t > 0.7) {
			return;
		}
		double a = Math.sin(t / 0.7 * Math.PI);
		dot(cx, cy, 0xFFFFFFFF, a);
		int faint = alpha(0xFFFFFFFF, a * 0.6);
		canvas.fill(cx - 2, cy, cx, cy + 1, faint);
		canvas.fill(cx + 1, cy, cx + 3, cy + 1, faint);
		canvas.fill(cx, cy - 2, cx + 1, cy, faint);
		canvas.fill(cx, cy + 1, cx + 1, cy + 3, faint);
	}

	private void dot(int px, int py, int color, double alpha) {
		if (alpha > 0.02) {
			canvas.fill(px, py, px + 1, py + 1, alpha(color, Math.min(1, alpha)));
		}
	}

	/** A rectangle that may go left or up from its corner pixel. */
	private void rect(int px, int py, int dx, int dy, int color) {
		canvas.fill(dx > 0 ? px : px + dx + 1, dy > 0 ? py : py + dy + 1, dx > 0 ? px + dx : px + 1, dy > 0 ? py + dy : py + 1, color);
	}

	/** The same art on all four corners, mirrored; its pixel (inX, inY) sits on the frame's corner. */
	private void corners(String[] art, int inX, int inY) {
		int aw = art[0].length();
		int ah = art.length;
		for (int i = 0; i < 4; i++) {
			boolean right = (i & 1) != 0;
			boolean low = (i & 2) != 0;
			art(art, right ? x + w + inX - aw : x - inX, low ? y + h + inY - ah : y - inY, right, low);
		}
	}

	private void art(String[] art, int px, int py, boolean flipX, boolean flipY) {
		art(art, px, py, flipX, flipY, 0);
	}

	private void art(String[] art, int px, int py, int color) {
		art(art, px, py, false, false, color);
	}

	private void art(String[] art, int px, int py, boolean flipX, boolean flipY, int only) {
		for (int row = 0; row < art.length; row++) {
			String line = art[flipY ? art.length - 1 - row : row];
			int n = line.length();
			for (int i = 0; i < n; ) {
				char c = line.charAt(flipX ? n - 1 - i : i);
				int end = i + 1;
				while (end < n && line.charAt(flipX ? n - 1 - end : end) == c) {
					end++;
				}
				if (c != '.') {
					canvas.fill(px + i, py + row, px + end, py + row + 1, only != 0 ? only : switch (c) {
						case 'k' -> mix(deep, 0xFF000000, 0.5);
						case 'd' -> dark;
						case 'c' -> base;
						case 'l' -> light;
						default -> shine;
					});
				}
				i = end;
			}
		}
	}

	// ------------------------------------------------------------------ numbers

	private int tint(int argb, double share) {
		return argb & 0xFF000000 | mix(argb, base, share) & 0xFFFFFF;
	}

	private static double frac(double v) {
		return v - Math.floor(v);
	}

	/** Always the same number from 0 to 1 for the same input. */
	private static double noise(int n) {
		int v = n * 374761393 + 668265263;
		v = (v ^ v >>> 13) * 1274126177;
		return ((v ^ v >>> 16) & 0xFFFF) / 65536.0;
	}

	private static int alpha(int argb, double alpha) {
		return (int) Math.round((argb >>> 24) * Math.clamp(alpha, 0.0, 1.0)) << 24 | argb & 0xFFFFFF;
	}

	private static int mix(int a, int b, double t) {
		int out = 0;
		for (int shift = 0; shift < 32; shift += 8) {
			int ca = a >>> shift & 255;
			int cb = b >>> shift & 255;
			out |= (int) Math.round(ca + (cb - ca) * t) << shift;
		}
		return out;
	}
}
