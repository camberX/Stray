package dev.stray.client.chess;

import com.mojang.blaze3d.platform.InputConstants;
import dev.stray.Stray;
import dev.stray.client.config.StrayConfig;
import dev.stray.client.input.MouseButtons;
import dev.stray.client.render.GuiDraw;
import dev.stray.client.render.RoundRect;
import dev.stray.client.ui.ControlChrome;
import dev.stray.client.ui.MenuFont;
import dev.stray.client.ui.PanelLook;
import dev.stray.client.ui.ScaledScreen;
import dev.stray.client.ui.SignatureLook;
import dev.stray.client.ui.TextKeys;
import dev.stray.client.ui.Theme;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ResolvableProfile;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/** Chess against other Stray users and bots: the lobby, the board, and going over old games. */
public final class ChessScreen extends Screen implements ScaledScreen {
	private static final int W = 588;
	private static final int H = 372;
	/** About as tall as the casino; smaller when the window has no room. */
	private static final float MAX_SCALE = 0.9f;
	/** A square of the board. */
	private static final int C = 35;
	private static final int GOLD = 0xFFF5C451;
	private static final int GREEN = 0xFF46DC95;
	private static final int RED = 0xFFF0565B;
	private static final int SOFT = 0xFFC4C8CF;
	private static final int ARROW = 0xD0F0A030;
	private static final int HINT = 0xD046DC95;
	private static final long SLIDE_MS = 130;
	private static final String[][] TIMES = {
		{"Bullet", "\uE3E7", "1+0", "1+1", "2+1"},
		{"Blitz", "\uE425", "3+0", "3+2", "5+0"},
		{"Rapid", "\uE8B5", "10+0", "15+10", "30+0"}
	};
	private static final int[] TIME_COLORS = {GOLD, 0xFFF08C3A, GREEN};
	private static final String[] TABS = {"Play", "Players", "Games", "Stats"};
	private static final int SETTINGS = 4;
	private static final int[][] BOARDS = {{0xFFDCE1E9, 0xFF596475}, {0xFFEBECD0, 0xFF739552}, {0xFFF0D9B5, 0xFFB58863}, {0xFFDADADA, 0xFF7C7C7C}};
	private static final String[] BOARD_NAMES = {"Accent", "Green", "Wood", "Grey"};
	private static final Item[] BOT_ITEMS = {Items.EGG, Items.ZOMBIE_HEAD, Items.SKELETON_SKULL, Items.ENDER_PEARL, Items.NETHER_STAR, Items.DRAGON_BREATH};

	// What you picked stays when the screen closes.
	private static int tab;
	private static int mode;
	private static String time = "5+0";
	private static String stakeText = "500";
	private static int bot = 1;
	private static int side = 1;
	private static boolean hints;
	private static BotGame botGame;
	/** The finished server game you closed. */
	private static String dismissed = "";

	private record Hit(float x, float y, float w, float h, Runnable run) {
	}

	private record Arrow(int from, int to) {
	}

	private final List<Hit> hits = new ArrayList<>();
	private GuiGraphicsExtractor g;
	private float left;
	private float top;
	private float scale = 1f;
	private float mx;
	private float my;
	private int accent;
	private int light;
	private int dark;

	private ChessGame shown;
	/** The position looked at, or -1 for the newest. */
	private int view = -1;
	private boolean flipped;
	private int seenPlies;
	private boolean seenOver;
	private boolean resultClosed;
	private int slideMove;
	private boolean slideBack;
	private long slideAt;
	private int drawnPly = -1;

	private float boardX;
	private float boardY;
	private int selected = -1;
	private boolean dragging;
	private boolean wasSelected;
	private int targetsPly = -1;
	private int targetsFrom = -1;
	private int[] targets = {};
	private int premove;
	private int promoting;
	private final List<Arrow> arrows = new ArrayList<>();
	private int arrowFrom = -1;
	private long resignAt;
	private boolean lowWarned;

	private ChessReview review;
	private ChessGame reviewed;
	private long playAt;

	private int scroll;
	private int listMax;
	private TextKeys.Field focus;
	private String chatText = "";
	private String notice;
	private long noticeAt;

	private final TextKeys.Field stakeField = new TextKeys.Field("chess-stake", () -> stakeText, v -> stakeText = v, 10, v -> v.toLowerCase(Locale.ROOT).replace("k", "000").replaceAll("[^0-9]", ""));
	private final TextKeys.Field chatField = new TextKeys.Field("chess-chat", () -> chatText, v -> chatText = v, 100);

	public ChessScreen() {
		super(Component.literal("Chess"));
	}

	@Override
	protected void init() {
		ChessNet.open();
		if (tab == 1) {
			ChessNet.loadPlayers();
		}
	}

	@Override
	public void removed() {
		ChessNet.close();
		stopReview();
		if (botGame != null) {
			// The bot goes on thinking about its move; nothing else runs with the screen closed.
			premove = 0;
		}
		TextKeys.clear();
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
		GuiDraw.fill(graphics, 0, 0, width, height, 0x60000000);
	}

	// ------------------------------------------------------------------ drawing helpers

	private void text(String value, float x, float y, float size, int color, boolean title) {
		g.pose().pushMatrix();
		g.pose().translate(x, y);
		g.pose().scale(size, size);
		if (title) {
			GuiDraw.title(g, font, value, 0, 0, color);
		} else {
			GuiDraw.menu(g, font, value, 0, 0, color);
		}
		g.pose().popMatrix();
	}

	private float textWidth(String value, float size, boolean title) {
		return GuiDraw.width(font, title ? MenuFont.shadowTitle(value) : MenuFont.shadow(value)) * size;
	}

	private void small(String value, float x, float y, int color) {
		GuiDraw.small(g, font, value, x, y - 1.6f, color);
	}

	private float smallWidth(String value) {
		return GuiDraw.smallWidth(font, value);
	}

	private void middle(String value, float cx, float y, float size, int color, boolean title) {
		text(value, cx - textWidth(value, size, title) / 2, y, size, color, title);
	}

	private void smallMiddle(String value, float cx, float y, int color) {
		small(value, cx - smallWidth(value) / 2, y, color);
	}

	private void smallRight(String value, float right, float y, int color) {
		small(value, right - smallWidth(value), y, color);
	}

	private void icon(String glyph, float cx, float y, float size, int color) {
		GuiDraw.icon(g, font, glyph, cx - GuiDraw.iconWidth(font, glyph, size) / 2, y, size, color);
	}

	private boolean over(float x, float y, float w, float h) {
		return mx >= x && mx < x + w && my >= y && my < y + h;
	}

	/** Clickable; the last one drawn wins. */
	private void hit(float x, float y, float w, float h, Runnable run) {
		hits.add(new Hit(x, y, w, h, run));
	}

	private void box(float x, float y, float w, float h, boolean on, Runnable run) {
		SignatureLook.control(g, x, y, w, h, run != null && over(x, y, w, h), on);
		if (run != null) {
			hit(x, y, w, h, run);
		}
	}

	/** A window frame, drawn outside this screen's scale: 26.3 cuts its thin accent line off inside it. */
	private void window(float x, float y, float w, float h) {
		g.pose().pushMatrix();
		g.pose().scale(1 / scale, 1 / scale);
		SignatureLook.window(g, Math.round(x * scale), Math.round(y * scale), Math.round(w * scale), Math.round(h * scale), 1);
		g.pose().popMatrix();
	}

	private void sheet(float x, float y, float w, float h) {
		GuiDraw.roundedFine(g, x, y, w, h, 6, SignatureLook.RAISED);
		GuiDraw.hairline(g, x, y, w, h, 6, SignatureLook.LINE);
	}

	private void button(String label, String glyph, float x, float y, float w, float h, boolean on, Runnable run) {
		box(x, y, w, h, false, on ? run : null);
		int color = on ? over(x, y, w, h) ? SignatureLook.TEXT : SOFT : SignatureLook.FAINT;
		float total = textWidth(label, 1, false) + (glyph == null ? 0 : 14);
		float at = x + (w - total) / 2;
		if (glyph != null) {
			icon(glyph, at + 5, y + h / 2 - 5, 1.05f, color);
			at += 14;
		}
		text(label, at, y + h / 2 - 4, 1, color, false);
	}

	private void primary(String label, float x, float y, float w, float h, Runnable run) {
		boolean hot = over(x, y, w, h);
		GuiDraw.roundedFine(g, x, y, w, h, 6, hot ? PanelLook.lerp(accent, 0xFFFFFFFF, 0.14f) : accent);
		middle(label, x + w / 2, y + h / 2 - 4.5f, h > 24 ? 1.15f : 1.05f, SignatureLook.onAccent(), true);
		hit(x, y, w, h, run);
	}

	private static String grouped(long value) {
		return String.format(Locale.ROOT, "%,d", value);
	}

	private String fit(String value, float max) {
		if (textWidth(value, 1, false) <= max) {
			return value;
		}
		String cut = value;
		while (!cut.isEmpty() && textWidth(cut + "...", 1, false) > max) {
			cut = cut.substring(0, cut.length() - 1);
		}
		return cut + "...";
	}

	private void face(UUID uuid, float x, float y, float size) {
		ControlChrome.face(g, x, y, size, uuid == null ? DefaultPlayerSkin.get(new UUID(0, 0)) : minecraft.playerSkinRenderCache().getOrDefault(ResolvableProfile.createUnresolved(uuid)).playerSkin());
	}

	private void item(int index, float x, float y, float size) {
		g.pose().pushMatrix();
		g.pose().translate(x, y);
		g.pose().scale(size / 16f, size / 16f);
		g.item(new ItemStack(BOT_ITEMS[index]), 0, 0);
		g.pose().popMatrix();
	}

	private void piece(int piece, float x, float y, float size, int tint) {
		String name = (piece > 0 ? "w" : "b") + " pnbrqk".charAt(Math.abs(piece));
		RoundRect.texture(g, Stray.id("textures/gui/chess/" + name + ".png"), x, y, size, size, tint, tint, tint, tint);
	}

	private void chip(float x, float y, float size) {
		RoundRect.fill(g, x, y, size, size, size / 2, accent);
		float hole = size * 0.4f;
		RoundRect.fill(g, x + (size - hole) / 2, y + (size - hole) / 2, hole, hole, hole / 2, SignatureLook.onAccent());
	}

	// ------------------------------------------------------------------ frame

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
		Theme.refresh();
		g = graphics;
		StrayConfig config = StrayConfig.get();
		accent = SignatureLook.accent();
		int[] colors = BOARDS[Math.max(0, Math.min(BOARDS.length - 1, config.chessBoard))];
		light = config.chessBoard == 0 ? PanelLook.lerp(colors[0], accent, 0.10f) : colors[0];
		dark = config.chessBoard == 0 ? PanelLook.lerp(colors[1], accent, 0.22f) : colors[1];
		scale = Math.min(MAX_SCALE, Math.min((width - 20f) / W, (height - 20f) / H));
		left = Math.round((width / scale - W) / 2);
		top = Math.round((height / scale - H) / 2);
		// Finer than whole GUI pixels, so a dragged piece follows the mouse smoothly.
		mx = (float) (minecraft.mouseHandler.xpos() / minecraft.getWindow().getScreenWidth() * width / scale);
		my = (float) (minecraft.mouseHandler.ypos() / minecraft.getWindow().getScreenHeight() * height / scale);
		hits.clear();
		String said = ChessNet.takeNotice();
		if (said != null) {
			say(said);
		}
		update();
		g.pose().pushMatrix();
		g.pose().scale(scale, scale);
		float exact = GuiDraw.exactUnits;
		GuiDraw.exactUnits = scale;
		try {
			window(left, top, W, H);
			if (review != null) {
				reviewView();
			} else if (shown != null) {
				gameView();
			} else {
				lobby();
			}
			drawNotice();
		} finally {
			GuiDraw.exactUnits = exact;
			g.pose().popMatrix();
		}
	}

	private void say(String text) {
		notice = text;
		noticeAt = System.currentTimeMillis();
	}

	private void drawNotice() {
		if (notice == null || System.currentTimeMillis() - noticeAt > 3500) {
			notice = null;
			return;
		}
		float w = textWidth(notice, 1, false) + 24;
		float x = left + (W - w) / 2;
		float y = top + H - 30;
		window(x, y, w, 20);
		text(notice, x + 12, y + 6.5f, 1, SignatureLook.TEXT, false);
	}

	/** Picks the game to show and reacts to moves made since the last frame. */
	private void update() {
		ChessGame online = ChessNet.game;
		ChessGame now;
		if (online != null && (online.over == null || !online.id.equals(dismissed) && !"x".equals(online.over.result()))) {
			now = online;
		} else {
			now = botGame == null ? null : botGame.game;
		}
		if (online != null && online.over != null && "x".equals(online.over.result()) && !online.id.equals(dismissed)) {
			dismissed = online.id;
			say(online.stake > 0 ? "Nobody moved, so the game is off. Stakes are back." : "Nobody moved, so the game is off.");
		}
		if (review != null) {
			if (now != null && now == online && now.over == null) {
				// Your opponent wanted a rematch while you were reading.
				stopReview();
			} else {
				return;
			}
		}
		boolean same = now != null && shown != null && (now == shown || !now.id.isEmpty() && now.id.equals(shown.id));
		shown = now;
		if (now == null) {
			return;
		}
		if (!same) {
			view = -1;
			flipped = false;
			seenPlies = now.plies();
			seenOver = now.over != null;
			resultClosed = false;
			drawnPly = -1;
			premove = 0;
			lowWarned = false;
			clearBoard();
			if (now.over == null && now.plies() == 0) {
				ChessSounds.start();
			}
		}
		if (now.plies() != seenPlies) {
			if (now.plies() > seenPlies) {
				ChessSounds.move(now.sans.get(now.plies() - 1));
				view = -1;
			}
			seenPlies = now.plies();
			arrows.clear();
			targetsPly = -1;
			promoting = 0;
			if (selected >= 0 && now.last().piece(selected) * (now.mine ? 1 : -1) <= 0) {
				selected = -1;
				dragging = false;
			}
		}
		if (now.over != null && !seenOver) {
			seenOver = true;
			premove = 0;
			clearBoard();
			ChessSounds.end(now.over.result().equals(now.mine ? "w" : "b"));
		}
		if (premove != 0 && now.myTurn()) {
			int wanted = premove;
			premove = 0;
			for (int move : now.last().legal()) {
				if (Position.from(move) == Position.from(wanted) && Position.to(move) == Position.to(wanted) && (Position.promotion(move) == 0 || Position.promotion(move) == Position.QUEEN)) {
					play(move, true);
					break;
				}
			}
		}
		if (now.timed() && now.over == null && now.plies() >= 2 && !lowWarned && now.clock(now.mine) < 10_000) {
			lowWarned = true;
			ChessSounds.low();
		}
	}

	private void clearBoard() {
		selected = -1;
		dragging = false;
		promoting = 0;
		arrows.clear();
		arrowFrom = -1;
		targetsPly = -1;
		resignAt = 0;
	}

	private void header(String subtitle) {
		text("chess", left + 14, top + 11, 1.25f, SignatureLook.TEXT, true);
		float dot = left + 14 + textWidth("chess", 1.25f, true);
		text(".", dot, top + 11, 1.25f, accent, true);
		small(subtitle, dot + 14, top + 13, SignatureLook.MUTED);
		float right = left + W - 12;
		if (ChessNet.chips >= 0) {
			String value = grouped(ChessNet.chips);
			float w = textWidth(value, 1, true) + smallWidth("chips") + 36;
			right -= w;
			SignatureLook.control(g, right, top + 7, w, 18, false, false);
			chip(right + 7, top + 11, 10);
			text(value, right + 22, top + 12, 1, ChessNet.chips < 0 ? RED : SignatureLook.TEXT, true);
			small("chips", right + 26 + textWidth(value, 1, true), top + 13.4f, SignatureLook.MUTED);
			right -= 5;
		}
		if (shown == null && review == null) {
			right -= 18;
			box(right, top + 7, 18, 18, tab == SETTINGS, () -> {
				tab = tab == SETTINGS ? 0 : SETTINGS;
				scroll = 0;
			});
			icon("\uE8B8", right + 9, top + 11.5f, 1, SOFT);
			float w = smallWidth("Casino") + 16;
			right -= w + 5;
			box(right, top + 7, w, 18, false, () -> minecraft.gui.setScreen(new dev.stray.client.casino.CasinoScreen()));
			small("Casino", right + 8, top + 13.4f, SOFT);
		}
	}

	// ------------------------------------------------------------------ board

	/** The square under a point as 0x88, or -1. */
	private int squareAt(float x, float y) {
		int file = (int) Math.floor((x - boardX) / C);
		int row = (int) Math.floor((y - boardY) / C);
		if (file < 0 || file > 7 || row < 0 || row > 7) {
			return -1;
		}
		return bottomWhite() ? (7 - row) * 16 + file : row * 16 + 7 - file;
	}

	private boolean bottomWhite() {
		ChessGame game = review != null ? reviewed : shown;
		return game == null || game.mine != flipped;
	}

	private float squareX(int square) {
		int file = square & 7;
		return boardX + (bottomWhite() ? file : 7 - file) * C;
	}

	private float squareY(int square) {
		int rank = square >> 4;
		return boardY + (bottomWhite() ? 7 - rank : rank) * C;
	}

	private int currentPly(ChessGame game) {
		return view < 0 ? game.plies() : Math.min(view, game.plies());
	}

	private void board(ChessGame game, float x, float y) {
		boardX = x;
		boardY = y;
		int ply = game == null ? 0 : currentPly(game);
		Position p = game == null ? new Position() : game.positions.get(ply);
		int last = ply > 0 ? Position.parseMove(game.moves.get(ply - 1)) : 0;
		boolean newest = game != null && ply == game.plies();
		int[] marks = game != null && newest && selected >= 0 ? targets(game) : new int[0];
		int checked = p.inCheck() ? p.king(p.whiteToMove() ? 1 : -1) : -1;

		if (game != null && drawnPly >= 0 && Math.abs(ply - drawnPly) == 1) {
			slideBack = ply < drawnPly;
			slideMove = Position.parseMove(game.moves.get(Math.min(ply, drawnPly)));
			slideAt = System.currentTimeMillis();
		} else if (ply != drawnPly) {
			slideMove = 0;
		}
		drawnPly = ply;
		float slide = slideMove == 0 ? 1 : Math.min(1, (System.currentTimeMillis() - slideAt) / (float) SLIDE_MS);
		if (slide >= 1) {
			slideMove = 0;
		}

		for (int row = 0; row < 8; row++) {
			for (int column = 0; column < 8; column++) {
				int square = bottomWhite() ? (7 - row) * 16 + column : row * 16 + 7 - column;
				boolean isLight = (row + column) % 2 == 0;
				int color = isLight ? light : dark;
				if (last != 0 && (square == Position.from(last) || square == Position.to(last))) {
					color = PanelLook.lerp(color, accent, isLight ? 0.48f : 0.58f);
				}
				if (newest && square == selected) {
					color = PanelLook.lerp(color, accent, 0.7f);
				}
				if (newest && premove != 0 && (square == Position.from(premove) || square == Position.to(premove))) {
					color = PanelLook.lerp(color, RED, 0.6f);
				}
				if (square == checked) {
					color = PanelLook.lerp(color, 0xFFE8323A, 0.75f);
				}
				for (Arrow arrow : arrows) {
					if (arrow.from == square && arrow.to == square) {
						color = PanelLook.lerp(color, 0xFFEB6150, 0.75f);
					}
				}
				float sx = x + column * C;
				float sy = y + row * C;
				GuiDraw.fill(g, sx, sy, C, C, color);
				int ink = isLight ? dark : light;
				if (column == 0) {
					small(String.valueOf((square >> 4) + 1), sx + 2, sy + 3.5f, ink);
				}
				if (row == 7) {
					small(String.valueOf((char) ('a' + (square & 7))), sx + C - 6.5f, sy + C - 7.4f, ink);
				}
			}
		}
		int hidden = slideMove == 0 ? -1 : slideBack ? Position.from(slideMove) : Position.to(slideMove);
		for (int square = 0; square < 120; square++) {
			if ((square & 0x88) != 0) {
				continue;
			}
			int piece = p.piece(square);
			if (piece == 0 || square == hidden || promoting != 0 && newest && square == Position.from(promoting)) {
				continue;
			}
			boolean lifted = dragging && newest && square == selected;
			piece(piece, squareX(square) + 0.5f, squareY(square) + 0.5f, C - 1, lifted ? 0x50FFFFFF : -1);
		}
		if (newest && StrayConfig.get().chessDots) {
			for (int to : marks) {
				float cx = squareX(to);
				float cy = squareY(to);
				if (p.piece(to) != 0) {
					RoundRect.outline(g, cx + 1.5f, cy + 1.5f, C - 3, C - 3, (C - 3) / 2f, 0x60000000, 0x60000000);
					RoundRect.outline(g, cx + 2.3f, cy + 2.3f, C - 4.6f, C - 4.6f, (C - 4.6f) / 2f, 0x60000000, 0x60000000);
				} else {
					RoundRect.fill(g, cx + C / 2f - 5, cy + C / 2f - 5, 10, 10, 5, 0x48000000);
				}
			}
		}
		if (slideMove != 0) {
			int from = slideBack ? Position.to(slideMove) : Position.from(slideMove);
			int to = slideBack ? Position.from(slideMove) : Position.to(slideMove);
			float t = 1 - (1 - slide) * (1 - slide);
			piece(p.piece(to), Mth.lerp(t, squareX(from), squareX(to)) + 0.5f, Mth.lerp(t, squareY(from), squareY(to)) + 0.5f, C - 1, -1);
		}
		for (Arrow arrow : arrows) {
			if (arrow.from != arrow.to) {
				arrow(arrow.from, arrow.to, ARROW);
			}
		}
		if (arrowFrom >= 0) {
			int to = squareAt(mx, my);
			if (to >= 0 && to != arrowFrom) {
				arrow(arrowFrom, to, ARROW);
			}
		}
	}

	private void arrow(int from, int to, int color) {
		float ax = squareX(from) + C / 2f;
		float ay = squareY(from) + C / 2f;
		float bx = squareX(to) + C / 2f;
		float by = squareY(to) + C / 2f;
		float length = (float) Math.hypot(bx - ax, by - ay);
		g.pose().pushMatrix();
		g.pose().translate(ax, ay);
		g.pose().rotate((float) Math.atan2(by - ay, bx - ax));
		RoundRect.fill(g, 12, -3.2f, length - 26, 6.4f, 0, color);
		for (int i = 0; i < 42; i++) {
			float half = 9f * (1 - i / 42f);
			RoundRect.fill(g, length - 14 + i / 3f, -half, 1 / 3f, half * 2, 0, color);
		}
		g.pose().popMatrix();
	}

	/** The piece in your hand and the promotion choice, on top of everything on the board. */
	private void boardTop(ChessGame game) {
		if (dragging && selected >= 0) {
			float size = C * 1.12f;
			piece(game.last().piece(selected), mx - size / 2, my - size / 2, size, -1);
		}
		if (promoting != 0) {
			GuiDraw.fill(g, boardX, boardY, 8 * C, 8 * C, 0x60000000);
			hit(boardX, boardY, 8 * C, 8 * C, () -> promoting = 0);
			float x = squareX(Position.to(promoting));
			boolean fromTop = squareY(Position.to(promoting)) < boardY + 4 * C;
			int[] kinds = {Position.QUEEN, Position.KNIGHT, Position.ROOK, Position.BISHOP};
			for (int i = 0; i < 4; i++) {
				int kind = kinds[i];
				float y = fromTop ? boardY + i * C : boardY + (7 - i) * C;
				GuiDraw.fill(g, x, y, C, C, over(x, y, C, C) ? PanelLook.lerp(0xFFF1F3F6, accent, 0.4f) : 0xFFF1F3F6);
				piece(game.mine ? kind : -kind, x + 0.5f, y + 0.5f, C - 1, -1);
				hit(x, y, C, C, () -> {
					int move = Position.move(Position.from(promoting), Position.to(promoting), kind);
					promoting = 0;
					play(move, false);
				});
			}
		}
	}

	/** Where the selected piece can go: legal moves on your turn, any it might have as a premove. */
	private int[] targets(ChessGame game) {
		if (targetsPly == game.plies() && targetsFrom == selected) {
			return targets;
		}
		targetsPly = game.plies();
		targetsFrom = selected;
		List<Integer> out = new ArrayList<>();
		if (game.myTurn()) {
			for (int move : game.last().legal()) {
				if (Position.from(move) == selected && !out.contains(Position.to(move))) {
					out.add(Position.to(move));
				}
			}
		} else if (canPremove(game)) {
			// What stands in the way may be gone by then, so the piece moves as if it were alone.
			// If the premove isn't legal when it's your turn, it's simply dropped.
			int color = game.mine ? 1 : -1;
			Position p = game.last().copy();
			p.makeNull();
			for (int at = 0; at < 120; at++) {
				if (at != selected) {
					p.board[at] = 0;
				}
			}
			int[] moves = new int[256];
			int n = p.generate(moves, false);
			for (int i = 0; i < n; i++) {
				if (!out.contains(Position.to(moves[i]))) {
					out.add(Position.to(moves[i]));
				}
			}
			if (Math.abs(p.piece(selected)) == Position.PAWN) {
				for (int d = -1; d <= 1; d += 2) {
					int to = selected + 16 * color + d;
					if ((to & 0x88) == 0 && !out.contains(to)) {
						out.add(to);
					}
				}
			}
		}
		targets = out.stream().mapToInt(Integer::intValue).toArray();
		return targets;
	}

	private boolean canPremove(ChessGame game) {
		return game.over == null && !game.myTurn() && StrayConfig.get().chessPremoves;
	}

	private boolean mine(ChessGame game, int square) {
		return square >= 0 && game.last().piece(square) * (game.mine ? 1 : -1) > 0;
	}

	/** The king put on its own rook castles, like on the big chess sites: that is the king's move two squares over. */
	private int castling(ChessGame game, int to) {
		Position p = game.last();
		int color = game.mine ? 1 : -1;
		int file = to & 7;
		if (p.piece(selected) != Position.KING * color || p.piece(to) != Position.ROOK * color || (selected & 7) != 4 || to >> 4 != selected >> 4 || file != 0 && file != 7) {
			return to;
		}
		int king = selected + (file == 7 ? 2 : -2);
		for (int target : targets(game)) {
			if (target == king) {
				return king;
			}
		}
		return to;
	}

	/** Moves the selected piece to a square if it can go there. */
	private boolean go(ChessGame game, int to, boolean dropped) {
		to = castling(game, to);
		boolean allowed = false;
		for (int target : targets(game)) {
			allowed |= target == to;
		}
		if (!allowed) {
			return false;
		}
		int from = selected;
		selected = -1;
		if (!game.myTurn()) {
			premove = Position.move(from, to, 0);
			return true;
		}
		boolean promotes = Math.abs(game.last().piece(from)) == Position.PAWN && (to >> 4) % 7 == 0;
		if (promotes && !StrayConfig.get().chessAutoQueen) {
			promoting = Position.move(from, to, 0);
			return true;
		}
		play(Position.move(from, to, promotes ? Position.QUEEN : 0), dropped);
		return true;
	}

	/** @param instant without the slide, for a piece you dropped on its square yourself */
	private void play(int move, boolean instant) {
		if (shown == null || !shown.myTurn()) {
			return;
		}
		if (botGame != null && shown == botGame.game) {
			botGame.play(move);
		} else if (ChessNet.connected()) {
			ChessNet.move(move);
		} else {
			say("Not connected. Trying again...");
			return;
		}
		if (instant) {
			drawnPly = -1;
		}
	}

	// ------------------------------------------------------------------ players beside the board

	/** What {@code white} has taken, cheapest first, and by how much it is ahead. */
	private float taken(Position p, boolean white, float x, float y) {
		int[] start = {0, 8, 2, 2, 2, 1, 0};
		int[] worth = {0, 1, 3, 3, 5, 9, 0};
		int[] whites = new int[7];
		int[] blacks = new int[7];
		for (int square = 0; square < 120; square++) {
			if ((square & 0x88) == 0 && p.piece(square) != 0) {
				(p.piece(square) > 0 ? whites : blacks)[Math.abs(p.piece(square))]++;
			}
		}
		int ahead = 0;
		boolean any = false;
		for (int kind = 1; kind < 6; kind++) {
			ahead += (whites[kind] - blacks[kind]) * worth[kind] * (white ? 1 : -1);
			int gone = Math.max(0, start[kind] - (white ? blacks : whites)[kind]);
			if (gone > 0 && any) {
				x += 3.5f;
			}
			for (int i = 0; i < gone; i++) {
				// The dark ones would vanish on the window, so both sides show a light shape.
				piece(kind, x, y, 10, white ? 0xFF7E858F : -1);
				x += 4.5f;
				any = true;
			}
		}
		if (ahead > 0) {
			small("+" + ahead, x + (any ? 8 : 0), y + 2, SignatureLook.MUTED);
		}
		return x;
	}

	private void player(ChessGame game, boolean white, float x, float y) {
		ChessGame.Seat seat = game.seat(white);
		Position p = game.positions.get(currentPly(game));
		if (seat.bot() != null) {
			item(seat.bot().ordinal(), x, y + 2, 18);
		} else {
			face(seat.uuid(), x, y + 2, 18);
		}
		text(seat.name(), x + 24, y + 2, 1, SignatureLook.TEXT, true);
		float after = x + 24 + textWidth(seat.name(), 1, true) + 5;
		String detail = seat.bot() != null ? seat.bot().tier : seat.rating() > 0 ? String.valueOf(seat.rating()) : "";
		small(detail, after, y + 3.4f, SignatureLook.MUTED);
		after += smallWidth(detail) + 4;
		if (game.over != null && game.timed()) {
			int change = white ? game.over.whiteChange() : game.over.blackChange();
			if (change != 0) {
				small((change > 0 ? "+" : "") + change, after, y + 3.4f, change > 0 ? GREEN : RED);
			}
		} else if (game.foeGone && white != game.mine) {
			small("disconnected", after, y + 3.4f, RED);
		}
		taken(p, white, x + 23, y + 11);
		if (!game.timed()) {
			return;
		}
		boolean turn = game.over == null && game.last().whiteToMove() == white;
		long left = game.clock(white);
		String clock = clock(left);
		float w = 58;
		float cx = x + 8 * C - w;
		boolean low = left < 10_000;
		GuiDraw.roundedFine(g, cx, y + 1, w, 20, 5, turn ? low ? 0xFFD62F3A : 0xFFF1F3F6 : SignatureLook.RAISED);
		if (!turn) {
			GuiDraw.hairline(g, cx, y + 1, w, 20, 5, SignatureLook.LINE);
		}
		text(clock, cx + w - 7 - textWidth(clock, 1.3f, true), y + 5.5f, 1.3f, turn ? low ? -1 : 0xFF14161A : low ? RED : SignatureLook.MUTED, true);
		long first = turn ? game.firstMove() : -1;
		if (first >= 0) {
			String wait = "first move: " + (first + 999) / 1000 + "s";
			smallRight(wait, cx - 7, y + 9, first < 10_000 ? RED : SignatureLook.MUTED);
		}
	}

	private static String clock(long ms) {
		if (ms < 10_000) {
			return String.format(Locale.ROOT, "0:%04.1f", Math.floor(ms / 100.0) / 10);
		}
		long seconds = (ms + 999) / 1000;
		return seconds / 60 + ":" + String.format(Locale.ROOT, "%02d", seconds % 60);
	}

	// ------------------------------------------------------------------ lobby

	private void lobby() {
		header("Play other Stray users and bots");
		float x = left + 14;
		float y = top + 58;
		board(null, x, y);
		boolean vsBot = tab == 0 && mode == 2;
		if (vsBot) {
			item(bot, x, top + 35, 18);
			text(Bot.values()[bot].label, x + 24, top + 35, 1, SignatureLook.TEXT, true);
			small(Bot.values()[bot].tier, x + 24, top + 48, SignatureLook.MUTED);
		} else {
			face(null, x, top + 35, 18);
			text("Opponent", x + 24, top + 40, 1, SignatureLook.MUTED, true);
		}
		face(minecraft.getUser().getProfileId(), x, y + 8 * C + 4, 18);
		text(minecraft.getUser().getName(), x + 24, y + 8 * C + 9, 1, SignatureLook.TEXT, true);
		ChessNet.Rating mine = ChessNet.rating(ChessGame.kind(time));
		if (mine != null && !vsBot) {
			small(String.valueOf(mine.rating()), x + 29 + textWidth(minecraft.getUser().getName(), 1, true), y + 8 * C + 10.2f, SignatureLook.MUTED);
		}
		x += 8 * C + 16;
		float w = left + W - 12 - x;
		y = top + 34;
		sheet(x, y, w, 20);
		float each = w / TABS.length;
		for (int i = 0; i < TABS.length; i++) {
			int index = i;
			if (i == tab) {
				SignatureLook.control(g, x + i * each + 2, y + 2, each - 4, 16, false, true);
			}
			middle(TABS[i], x + each * (i + 0.5f), y + 6, 1, i == tab || over(x + i * each, y, each, 20) ? SignatureLook.TEXT : SignatureLook.MUTED, false);
			hit(x + i * each, y, each, 20, () -> openTab(index));
		}
		y += 28;
		float bottom = top + H - 12;
		listMax = 0;
		switch (tab) {
			case 1 -> players(x, y, w, bottom);
			case 2 -> games(x, y, w, bottom);
			case 3 -> stats(x, y, w, bottom);
			case SETTINGS -> settings(x, y, w);
			default -> playTab(x, y, w, bottom);
		}
		scroll = Math.max(0, Math.min(scroll, listMax));
	}

	private void openTab(int index) {
		tab = index;
		scroll = 0;
		if (index == 1) {
			ChessNet.loadPlayers();
		} else if (index == 2) {
			ChessNet.loadHistory();
		} else if (index == 3) {
			ChessNet.loadTop(ChessNet.topKind);
		}
	}

	private long stake() {
		if (mode != 1) {
			return 0;
		}
		try {
			return Long.parseLong(stakeText);
		} catch (NumberFormatException e) {
			return 0;
		}
	}

	private String terms(String time, long stake) {
		return time + (stake > 0 ? " for " + grouped(stake) + " chips" : " for fun");
	}

	private void playTab(float x, float y, float w, float bottom) {
		String[][] modes = {{"For fun", "Rated, no chips"}, {"For chips", "Winner takes all"}, {"Bots", "Six levels"}};
		float each = (w - 10) / 3;
		for (int i = 0; i < 3; i++) {
			int index = i;
			float bx = x + i * (each + 5);
			box(bx, y, each, 30, mode == i, () -> {
				mode = index;
				scroll = 0;
				focus = null;
			});
			middle(modes[i][0], bx + each / 2, y + 6.5f, 1, SignatureLook.TEXT, false);
			smallMiddle(modes[i][1], bx + each / 2, y + 19, SignatureLook.MUTED);
		}
		y += 37;
		if (mode == 2) {
			bots(x, y, w);
			return;
		}
		for (int row = 0; row < TIMES.length; row++) {
			icon(TIMES[row][1], x + 5, y, 1, TIME_COLORS[row]);
			text(TIMES[row][0], x + 14, y + 1, 1, SignatureLook.TEXT, false);
			ChessNet.Rating rating = ChessNet.rating(TIMES[row][0].toLowerCase(Locale.ROOT));
			if (rating != null) {
				smallRight(String.valueOf(rating.rating()), x + w, y + 2.5f, SignatureLook.MUTED);
			}
			y += 12;
			float cell = (w - 8) / 3;
			for (int i = 0; i < 3; i++) {
				String option = TIMES[row][i + 2];
				float bx = x + i * (cell + 4);
				box(bx, y, cell, 20, option.equals(time), () -> time = option);
				middle(option, bx + cell / 2, y + 6, 1.1f, option.equals(time) ? SignatureLook.TEXT : SOFT, option.equals(time));
			}
			y += 26;
		}
		y += 1;
		if (mode == 1) {
			SignatureLook.field(g, x, y, 84, 20, over(x, y, 84, 20), focus == stakeField);
			TextKeys.mark(g, "chess-stake", x, y, 84, 20);
			String shownStake = focus == stakeField ? TextKeys.shown("chess-stake", stakeText, blink()) : stakeText.isEmpty() ? "0" : grouped(stake());
			text(shownStake, x + 9, y + 6, 1, stake() > Math.max(0, ChessNet.chips) ? RED : SignatureLook.TEXT, true);
			if (stakeText.length() < 7) {
				smallRight("stake", x + 78, y + 7.5f, SignatureLook.FAINT);
			}
			hit(x, y, 84, 20, () -> focus = stakeField);
			String[] labels = {"100", "1k", "10k", "Max"};
			long[] amounts = {100, 1000, 10_000, Math.max(0, ChessNet.chips)};
			float cell = (w - 84 - 16) / 4;
			for (int i = 0; i < 4; i++) {
				long amount = amounts[i];
				float bx = x + 88 + i * (cell + 4);
				box(bx, y, cell, 20, false, () -> {
					stakeText = String.valueOf(amount);
					focus = null;
				});
				middle(labels[i], bx + cell / 2, y + 6, 1, SOFT, false);
			}
			y += 26;
		}
		ChessNet.Seek mine = ChessNet.mySeek();
		if (!ChessNet.connected()) {
			sheet(x, y, w, 26);
			middle(ChessNet.problem != null ? ChessNet.problem : "Connecting...", x + w / 2, y + 9, 1, SignatureLook.MUTED, false);
		} else if (mine != null) {
			box(x, y, w, 26, true, ChessNet::unseek);
			String waiting = (mine.to() != null ? "Waiting for " + mine.toName() : "Looking for an opponent") + ".".repeat((int) (System.currentTimeMillis() / 400 % 4));
			text(waiting, x + 10, y + 9, 1, SignatureLook.TEXT, false);
			String cancel = mine.time() + "   Cancel";
			text(cancel, x + w - 10 - textWidth(cancel, 1, false), y + 9, 1, SignatureLook.MUTED, false);
		} else {
			primary("Play " + terms(time, stake()), x, y, w, 26, () -> seek(null));
		}
		y += 34;
		List<ChessNet.Seek> open = new ArrayList<>();
		for (ChessNet.Seek seek : ChessNet.seeks) {
			if (!seek.uuid().equals(ChessNet.uuid)) {
				open.add(seek.to() != null ? 0 : open.size(), seek);
			}
		}
		text("Open challenges", x, y, 1, SignatureLook.TEXT, false);
		if (ChessNet.connected()) {
			String playing = ChessNet.playing == 1 ? "1 game running" : ChessNet.playing + " games running";
			smallRight(playing, x + w, y + 1.5f, SignatureLook.MUTED);
		}
		y += 12;
		int fits = (int) ((bottom - y + 3) / 24);
		listMax = Math.max(0, open.size() - fits);
		if (open.isEmpty()) {
			small("Nobody is waiting. Press Play and others see yours here.", x, y + 5, SignatureLook.MUTED);
		}
		for (int i = scroll; i < Math.min(open.size(), scroll + fits); i++) {
			ChessNet.Seek seek = open.get(i);
			SignatureLook.control(g, x, y, w, 21, false, seek.to() != null);
			face(seek.uuid(), x + 4, y + 3.5f, 14);
			String name = fit(seek.name(), 74);
			text(name, x + 23, y + 6.5f, 1, SignatureLook.TEXT, false);
			small(String.valueOf(seek.rating()), x + 27 + textWidth(name, 1, false), y + 8, SignatureLook.MUTED);
			small(seek.time(), x + w - 128, y + 8, SOFT);
			small(seek.stake() > 0 ? grouped(seek.stake()) + " chips" : "For fun", x + w - 104, y + 8, seek.stake() > 0 ? GOLD : SignatureLook.MUTED);
			float right = x + w - 3;
			if (seek.to() != null) {
				box(right - 15, y + 3, 15, 15, false, () -> ChessNet.decline(seek));
				icon("\uE5CD", right - 7.5f, y + 6, 0.9f, SOFT);
				right -= 18;
			}
			button("Accept", null, right - 40, y + 3, 40, 15, true, () -> ChessNet.accept(seek));
			y += 24;
		}
	}

	private void seek(ChessNet.Player to) {
		long stake = stake();
		if (mode == 1 && stake < 1) {
			say("Enter a stake first.");
		} else if (stake > ChessNet.chips) {
			say("You don't have that many chips.");
		} else {
			if (botGame != null) {
				botGame.stop();
				botGame = null;
			}
			ChessNet.seek(time, stake, to);
		}
	}

	private void bots(float x, float y, float w) {
		Bot[] all = Bot.values();
		for (int i = 0; i < all.length; i++) {
			int index = i;
			box(x, y, w, 25, bot == i, () -> bot = index);
			item(i, x + 6, y + 4.5f, 16);
			text(all[i].label, x + 29, y + 4.5f, 1, SignatureLook.TEXT, false);
			small(all[i].about, x + 29, y + 16, SignatureLook.MUTED);
			smallRight(all[i].tier, x + w - 42, y + 10, SOFT);
			for (int k = 0; k < all.length; k++) {
				RoundRect.fill(g, x + w - 36 + k * 5, y + 10.5f, 3.5f, 3.5f, 1.75f, k <= i ? PanelLook.lerp(GREEN, RED, i / 5f) : 0x30FFFFFF);
			}
			y += 28;
		}
		y += 2;
		String[] sides = {"White", "Random", "Black"};
		float each = (w - 10) / 3;
		for (int i = 0; i < 3; i++) {
			int index = i;
			float bx = x + i * (each + 5);
			box(bx, y, each, 20, side == i, () -> side = index);
			middle(sides[i], bx + each / 2, y + 6, 1, side == i ? SignatureLook.TEXT : SOFT, false);
		}
		y += 25;
		toggle("Show the best move", x, y, w, hints, () -> hints = !hints);
		y += 21;
		primary("Play " + all[bot].label, x, y, w, 26, this::startBot);
	}

	private void startBot() {
		ChessNet.unseek();
		boolean white = side == 0 || side == 1 && Math.random() < 0.5;
		if (botGame != null) {
			botGame.stop();
		}
		botGame = new BotGame(Bot.values()[bot], white);
		botGame.hints = hints;
	}

	private void toggle(String label, float x, float y, float w, boolean on, Runnable run) {
		text(label, x + 2, y + 4, 1, over(x, y, w, 16) ? SignatureLook.TEXT : SOFT, false);
		SignatureLook.toggle(g, x + w - 24, y + 2, 24, 12, SignatureLook.spring("chess-" + label, on));
		hit(x, y, w, 16, run);
	}

	private void players(float x, float y, float w, float bottom) {
		small("Challenges go out as " + terms(time, stake()) + ". Change it under Play.", x, y + 1, SignatureLook.MUTED);
		y += 13;
		List<ChessNet.Player> all = ChessNet.players;
		if (all == null || all.isEmpty()) {
			small(all != null ? "No other Stray users are online right now." : ChessNet.problem != null ? ChessNet.problem : "Loading...", x, y + 5, SignatureLook.MUTED);
			return;
		}
		int fits = (int) ((bottom - y + 3) / 25);
		listMax = Math.max(0, all.size() - fits);
		ChessNet.Seek mine = ChessNet.mySeek();
		for (int i = scroll; i < Math.min(all.size(), scroll + fits); i++) {
			ChessNet.Player player = all.get(i);
			SignatureLook.control(g, x, y, w, 22, false, false);
			face(player.uuid(), x + 4, y + 4, 14);
			text(player.name(), x + 23, y + 7, 1, SignatureLook.TEXT, false);
			boolean asked = mine != null && player.uuid().equals(mine.to());
			button(asked ? "Cancel" : "Challenge", null, x + w - 61, y + 3, 58, 16, ChessNet.connected(), asked ? ChessNet::unseek : () -> seek(player));
			y += 25;
		}
	}

	private void games(float x, float y, float w, float bottom) {
		List<ChessNet.Past> all = ChessNet.history;
		if (all == null || all.isEmpty()) {
			small(all != null ? "No games yet. Your last 20 show up here." : ChessNet.problem != null ? ChessNet.problem : "Loading...", x, y + 5, SignatureLook.MUTED);
			return;
		}
		small("Click a game to go over it.", x, y + 1, SignatureLook.MUTED);
		y += 13;
		int fits = (int) ((bottom - y + 3) / 29);
		listMax = Math.max(0, all.size() - fits);
		for (int i = scroll; i < Math.min(all.size(), scroll + fits); i++) {
			ChessNet.Past past = all.get(i);
			ChessGame game = past.game();
			box(x, y, w, 26, false, game.plies() > 0 ? () -> startReview(game) : null);
			String result = game.over.result();
			boolean won = result.equals(game.mine ? "w" : "b");
			int color = result.equals("d") ? SignatureLook.MUTED : won ? GREEN : RED;
			GuiDraw.roundedFine(g, x + 5, y + 6, 14, 14, 3, color);
			middle(result.equals("d") ? "=" : won ? "W" : "L", x + 12, y + 9, 1, 0xFF14161A, true);
			ChessGame.Seat foe = game.seat(!game.mine);
			text(foe.name(), x + 25, y + 4.5f, 1, SignatureLook.TEXT, false);
			small(String.valueOf(foe.rating()), x + 29 + textWidth(foe.name(), 1, false), y + 6, SignatureLook.MUTED);
			String opening = game.opening(game.plies());
			small(game.time + "  " + (opening.isEmpty() ? game.reason() : opening), x + 25, y + 16.5f, SignatureLook.MUTED);
			String change = (past.change() > 0 ? "+" : "") + past.change();
			smallRight(change, x + w - 7, y + 6, past.change() > 0 ? GREEN : past.change() < 0 ? RED : SignatureLook.MUTED);
			String chips = game.stake > 0 && !result.equals("d") ? (won ? "+" : "-") + grouped(game.stake) + " chips" : ago(past.at());
			smallRight(chips, x + w - 7, y + 16.5f, game.stake > 0 && !result.equals("d") ? GOLD : SignatureLook.FAINT);
			y += 29;
		}
	}

	private static String ago(long at) {
		long minutes = Math.max(0, (System.currentTimeMillis() - at) / 60_000);
		return minutes < 1 ? "just now" : minutes < 60 ? minutes + "m ago" : minutes < 1440 ? minutes / 60 + "h ago" : minutes / 1440 + "d ago";
	}

	private void stats(float x, float y, float w, float bottom) {
		if (ChessNet.blitz == null) {
			small(ChessNet.problem != null ? ChessNet.problem : "Loading...", x, y + 5, SignatureLook.MUTED);
			return;
		}
		float each = (w - 10) / 3;
		for (int i = 0; i < 3; i++) {
			String kind = TIMES[i][0].toLowerCase(Locale.ROOT);
			ChessNet.Rating rating = ChessNet.rating(kind);
			float bx = x + i * (each + 5);
			float cx = bx + each / 2;
			box(bx, y, each, 66, kind.equals(ChessNet.topKind), () -> ChessNet.loadTop(kind));
			float label = textWidth(TIMES[i][0], 1, false) + 13;
			icon(TIMES[i][1], cx - label / 2 + 5, y + 6, 1, TIME_COLORS[i]);
			text(TIMES[i][0], cx - label / 2 + 13, y + 7, 1, SOFT, false);
			middle(String.valueOf(rating.rating()), cx, y + 21, 1.6f, SignatureLook.TEXT, true);
			smallMiddle("best " + rating.best(), cx, y + 41, SignatureLook.MUTED);
			smallMiddle(rating.wins() + "W  " + rating.draws() + "D  " + rating.losses() + "L", cx, y + 53, SOFT);
		}
		y += 73;
		sheet(x, y, w, 20);
		chip(x + 7, y + 5, 10);
		text("Chips from chess", x + 22, y + 6, 1, SOFT, false);
		String won = (ChessNet.wonChips > 0 ? "+" : "") + grouped(ChessNet.wonChips);
		text(won, x + w - 8 - textWidth(won, 1, true), y + 6, 1, ChessNet.wonChips < 0 ? RED : GOLD, true);
		y += 29;
		text("Best " + ChessNet.topKind + " players", x, y, 1, SignatureLook.TEXT, false);
		y += 13;
		List<ChessNet.Rank> top = ChessNet.top;
		if (top == null || top.isEmpty()) {
			small(top == null ? "Loading..." : "Nobody has played yet.", x, y + 5, SignatureLook.MUTED);
			return;
		}
		for (int i = 0; i < Math.min(top.size(), (int) ((bottom - y) / 17)); i++) {
			ChessNet.Rank rank = top.get(i);
			boolean me = rank.uuid().equals(ChessNet.uuid);
			if (i % 2 == 0) {
				GuiDraw.roundedFine(g, x, y, w, 17, 3, 0x0AFFFFFF);
			}
			smallRight(String.valueOf(i + 1), x + 13, y + 6, i == 0 ? GOLD : SignatureLook.FAINT);
			face(rank.uuid(), x + 18, y + 2.5f, 12);
			text(rank.name(), x + 35, y + 4.5f, 1, me ? accent : SignatureLook.TEXT, false);
			smallRight(rank.games() + (rank.games() == 1 ? " game" : " games"), x + w - 38, y + 6, SignatureLook.FAINT);
			String rating = String.valueOf(rank.rating());
			text(rating, x + w - 6 - textWidth(rating, 1, true), y + 4.5f, 1, SignatureLook.TEXT, true);
			y += 17;
		}
	}

	private void settings(float x, float y, float w) {
		StrayConfig config = StrayConfig.get();
		text("Board", x, y + 1, 1, SignatureLook.TEXT, false);
		y += 13;
		float each = (w - 15) / 4;
		for (int i = 0; i < 4; i++) {
			int index = i;
			float bx = x + i * (each + 5);
			box(bx, y, each, 46, config.chessBoard == i, () -> change(() -> config.chessBoard = index));
			int a = i == 0 ? PanelLook.lerp(BOARDS[0][0], accent, 0.10f) : BOARDS[i][0];
			int b = i == 0 ? PanelLook.lerp(BOARDS[0][1], accent, 0.22f) : BOARDS[i][1];
			float cx = bx + each / 2 - 13;
			GuiDraw.fill(g, cx, y + 5, 13, 13, a);
			GuiDraw.fill(g, cx + 13, y + 5, 13, 13, b);
			GuiDraw.fill(g, cx, y + 18, 13, 13, b);
			GuiDraw.fill(g, cx + 13, y + 18, 13, 13, a);
			smallMiddle(BOARD_NAMES[i], bx + each / 2, y + 36, config.chessBoard == i ? SignatureLook.TEXT : SOFT);
		}
		y += 56;
		toggle("Show where a piece can go", x, y, w, config.chessDots, () -> change(() -> config.chessDots = !config.chessDots));
		toggle("Premoves", x, y + 20, w, config.chessPremoves, () -> change(() -> config.chessPremoves = !config.chessPremoves));
		toggle("Always promote to a queen", x, y + 40, w, config.chessAutoQueen, () -> change(() -> config.chessAutoQueen = !config.chessAutoQueen));
		toggle("Sounds", x, y + 60, w, config.chessSounds, () -> change(() -> config.chessSounds = !config.chessSounds));
		toggle("Chat with opponents", x, y + 80, w, config.chessChat, () -> change(() -> config.chessChat = !config.chessChat));
		toggle("Tell me about challenges", x, y + 100, w, config.chessInvites, () -> change(() -> config.chessInvites = !config.chessInvites));
	}

	private static void change(Runnable edit) {
		edit.run();
		StrayConfig.get().save();
	}

	private static boolean blink() {
		return System.currentTimeMillis() / 500 % 2 == 0;
	}

	// ------------------------------------------------------------------ a game

	private void gameView() {
		ChessGame game = shown;
		boolean local = botGame != null && game == botGame.game;
		if (local) {
			header("Against " + botGame.bot.label + ", " + botGame.bot.tier.toLowerCase(Locale.ROOT));
		} else {
			header(game.time + " " + ChessGame.kind(game.time) + ", rated" + (game.stake > 0 ? ", " + grouped(game.stake) + " chips each" : ""));
		}
		float x = left + 14;
		float y = top + 58;
		boolean bottom = bottomWhite();
		player(game, !bottom, x, top + 33);
		board(game, x, y);
		if (local && botGame.hints && view < 0) {
			int hint = botGame.hint();
			if (hint != 0) {
				arrow(Position.from(hint), Position.to(hint), HINT);
			}
		}
		player(game, bottom, x, y + 8 * C + 2);
		boardTop(game);

		x += 8 * C + 16;
		float w = left + W - 12 - x;
		y = top + 34;
		float h = 178;
		sheet(x, y, w, h);
		icon("\uE865", x + 13, y + 6, 1, SignatureLook.MUTED);
		String opening = game.opening(currentPly(game));
		text(fit(opening.isEmpty() ? "Starting position" : opening, w - 32), x + 24, y + 7, 1, SignatureLook.TEXT, false);
		GuiDraw.fill(g, x, y + 21, w, 0.7f, SignatureLook.LINE);
		moves(game, x, y + 27, w, 9);
		navigation(game, x + 5, y + h - 22, w - 10, false);
		y += h + 7;

		float third = (w - 10) / 3;
		if (game.over != null) {
			button(rematchLabel(game), null, x, y, third, 22, !game.again.equals(game.mine ? "w" : "b"), () -> rematch(game));
			button("Review", null, x + third + 5, y, third, 22, game.plies() > 1, () -> startReview(game));
			button("New game", null, x + 2 * (third + 5), y, third, 22, true, () -> dismiss(game));
		} else if (local) {
			button("Undo", "\uE166", x, y, third, 22, botGame.canTakeBack(), () -> {
				botGame.takeBack();
				drawnPly = -1;
				clearBoard();
				premove = 0;
			});
			resign(x + third + 5, y, third);
			button("Flip", "\uE8D5", x + 2 * (third + 5), y, third, 22, true, () -> flipped = !flipped);
		} else if (game.draw.equals(game.mine ? "b" : "w")) {
			text("Draw offered", x + 2, y + 7, 1, SignatureLook.TEXT, false);
			button("Accept", null, x + third + 5, y, third, 22, true, () -> ChessNet.act("draw"));
			button("Decline", null, x + 2 * (third + 5), y, third, 22, true, () -> ChessNet.act("nodraw"));
		} else {
			boolean offered = !game.draw.isEmpty();
			button(offered ? "Offered" : "Draw", "\uE22E", x, y, third, 22, !offered && game.plies() >= 2, () -> ChessNet.act("draw"));
			resign(x + third + 5, y, third);
			button("Flip", "\uE8D5", x + 2 * (third + 5), y, third, 22, true, () -> flipped = !flipped);
		}
		y += 29;
		float rest = top + H - 12 - y;
		if (local) {
			sheet(x, y, w, rest);
			item(botGame.bot.ordinal(), x + 9, y + 9, 24);
			text(botGame.bot.label, x + 41, y + 11, 1.1f, SignatureLook.TEXT, true);
			small(botGame.bot.about, x + 41, y + 25, SignatureLook.MUTED);
			toggle("Show the best move", x + 8, y + 43, w - 16, botGame.hints, () -> botGame.hints = hints = !botGame.hints);
			small("Games against bots don't change your rating or chips.", x + 10, y + rest - 13, SignatureLook.FAINT);
		} else {
			chat(game, x, y, w, rest);
		}
		if (game.over != null && !resultClosed) {
			result(game, local);
		}
	}

	private void resign(float x, float y, float w) {
		boolean sure = System.currentTimeMillis() - resignAt < 3000;
		button(sure ? "Sure?" : "Resign", sure ? null : "\uE153", x, y, w, 22, true, () -> {
			if (!sure) {
				resignAt = System.currentTimeMillis();
			} else if (botGame != null && shown == botGame.game) {
				botGame.resign();
			} else {
				ChessNet.act("resign");
			}
		});
	}

	private void rematch(ChessGame game) {
		if (botGame != null && game == botGame.game) {
			boolean white = !game.mine;
			boolean show = botGame.hints;
			botGame = new BotGame(botGame.bot, white);
			botGame.hints = show;
		} else {
			ChessNet.act("rematch");
		}
	}

	private String rematchLabel(ChessGame game) {
		return game.again.isEmpty() ? "Rematch" : game.again.equals(game.mine ? "w" : "b") ? "Asked..." : "Accept rematch";
	}

	private void dismiss(ChessGame game) {
		if (botGame != null && game == botGame.game) {
			botGame.stop();
			botGame = null;
		} else {
			dismissed = game.id;
		}
	}

	private void moves(ChessGame game, float x, float y, float w, int rows) {
		int current = currentPly(game) - 1;
		int total = (game.plies() + 1) / 2;
		int first = Math.max(0, Math.min(total - rows, Math.max(0, current / 2 - rows + 2)));
		if (view < 0) {
			first = Math.max(0, total - rows);
		}
		for (int row = first; row < Math.min(total, first + rows); row++) {
			float ry = y + (row - first) * 14;
			if (row % 2 == 1) {
				GuiDraw.fill(g, x, ry - 2, w, 14, 0x0AFFFFFF);
			}
			small(row + 1 + ".", x + 8, ry + 2.5f, SignatureLook.FAINT);
			for (int half = 0; half < 2; half++) {
				int index = row * 2 + half;
				if (index >= game.plies()) {
					continue;
				}
				String san = game.sans.get(index);
				float at = x + 34 + half * 84;
				ChessReview.Kind kind = review == null ? null : review.kind(index);
				float dot = review == null ? 0 : 9;
				float width = textWidth(san, 1, false) + 10 + dot;
				if (index == current) {
					GuiDraw.roundedFine(g, at - 5, ry - 1, width, 12, 3, 0x30FFFFFF);
				} else if (over(at - 5, ry - 1, width, 12)) {
					GuiDraw.roundedFine(g, at - 5, ry - 1, width, 12, 3, 0x18FFFFFF);
				}
				if (review != null) {
					RoundRect.fill(g, at - 1, ry + 2, 6, 6, 3, kind == null ? 0x30FFFFFF : kind.color);
				}
				text(san, at + dot, ry + 1, 1, index == current ? SignatureLook.TEXT : SOFT, false);
				hit(at - 5, ry - 1, width, 12, () -> look(game, index + 1));
			}
		}
	}

	private void look(ChessGame game, int ply) {
		int to = Math.max(0, Math.min(game.plies(), ply));
		int from = currentPly(game);
		view = to == game.plies() ? -1 : to;
		if (to == from + 1) {
			ChessSounds.move(game.sans.get(to - 1));
		}
		selected = -1;
		dragging = false;
		arrows.clear();
	}

	private void navigation(ChessGame game, float x, float y, float w, boolean autoplay) {
		int ply = currentPly(game);
		String[] glyphs = autoplay ? new String[]{"\uE5DC", "\uE5CB", playAt > 0 ? "\uE034" : "\uE037", "\uE5CC", "\uE5DD"} : new String[]{"\uE5DC", "\uE5CB", "\uE5CC", "\uE5DD"};
		int[] steps = autoplay ? new int[]{0, ply - 1, -1, ply + 1, game.plies()} : new int[]{0, ply - 1, ply + 1, game.plies()};
		float each = (w - 5 * (glyphs.length - 1)) / glyphs.length;
		for (int i = 0; i < glyphs.length; i++) {
			int to = steps[i];
			float bx = x + i * (each + 5);
			boolean play = autoplay && i == 2;
			box(bx, y, each, 17, false, () -> {
				if (play) {
					playAt = playAt > 0 ? 0 : System.currentTimeMillis();
				} else {
					playAt = 0;
					look(game, to);
				}
			});
			icon(glyphs[i], bx + each / 2, y + 3.5f, 1, SOFT);
		}
	}

	private void chat(ChessGame game, float x, float y, float w, float h) {
		sheet(x, y, w, h);
		if (!StrayConfig.get().chessChat) {
			smallMiddle("Chat is off.", x + w / 2, y + h / 2 - 2, SignatureLook.FAINT);
			return;
		}
		List<String[]> lines = new ArrayList<>();
		for (ChessGame.Line line : game.chat) {
			String name = game.seat(line.white()).name();
			float room = w - 16;
			StringBuilder part = new StringBuilder();
			String who = name;
			for (String word : line.text().split(" ")) {
				float used = who == null ? 0 : textWidth(who, 1, false) + 5;
				if (!part.isEmpty() && used + textWidth(part + " " + word, 1, false) > room) {
					lines.add(new String[]{who, part.toString()});
					who = null;
					part.setLength(0);
				}
				part.append(part.isEmpty() ? "" : " ").append(word);
			}
			lines.add(new String[]{who, part.toString()});
		}
		int fits = (int) ((h - 30) / 12);
		boolean clip = GuiDraw.scissor(g, x + 4, y + 2, w - 8, h - 24);
		float ly = y + 8;
		for (int i = Math.max(0, lines.size() - fits); i < lines.size(); i++) {
			String who = lines.get(i)[0];
			float at = x + 8;
			if (who != null) {
				text(who, at, ly, 1, who.equals(game.seat(game.mine).name()) ? accent : SOFT, false);
				at += textWidth(who, 1, false) + 5;
			}
			text(lines.get(i)[1], at, ly, 1, SignatureLook.MUTED, false);
			ly += 12;
		}
		if (clip) {
			GuiDraw.disableScissor(g);
		}
		float fy = y + h - 21;
		boolean focused = focus == chatField;
		GuiDraw.roundedFine(g, x + 5, fy, w - 10, 16, 4, 0xFF0C0D10);
		GuiDraw.hairline(g, x + 5, fy, w - 10, 16, 4, focused ? accent : SignatureLook.LINE);
		TextKeys.mark(g, "chess-chat", x + 5, fy, w - 10, 16);
		if (chatText.isEmpty() && !focused) {
			small("Say something...", x + 11, fy + 6, SignatureLook.FAINT);
		} else {
			clip = GuiDraw.scissor(g, x + 9, fy, w - 18, 16);
			String line = TextKeys.shown("chess-chat", chatText, focused && blink());
			text(line, x + 11 - Math.max(0, textWidth(chatText, 1, false) - (w - 26)), fy + 4.5f, 1, SignatureLook.TEXT, false);
			if (clip) {
				GuiDraw.disableScissor(g);
			}
		}
		hit(x + 5, fy, w - 10, 16, () -> focus = chatField);
	}

	private void result(ChessGame game, boolean local) {
		String outcome = game.over.result();
		boolean draw = outcome.equals("d");
		boolean won = outcome.equals(game.mine ? "w" : "b");
		boolean stakes = game.stake > 0;
		float w = 196;
		float h = local ? 128 : 172;
		float x = boardX + (8 * C - w) / 2;
		float y = boardY + (8 * C - h) / 2;
		GuiDraw.fill(g, boardX, boardY, 8 * C, 8 * C, 0x70000000);
		hit(boardX, boardY, 8 * C, 8 * C, () -> resultClosed = true);
		window(x, y, w, h);
		hit(x, y, w, h, () -> {
		});
		icon(draw ? "\uE90B" : won ? "\uEA23" : "\uE153", x + w / 2, y + 13, 2.4f, draw ? SignatureLook.MUTED : won ? GOLD : RED);
		middle(draw ? "Draw" : won ? "You won!" : "You lost", x + w / 2, y + 42, 1.7f, SignatureLook.TEXT, true);
		String reason = game.reason();
		if (game.over.reason().equals("abandoned") && !won && !draw) {
			reason = "you left the game";
		}
		smallMiddle(reason, x + w / 2, y + 62, SignatureLook.MUTED);
		icon("\uE5CD", x + w - 11, y + 7, 1, over(x + w - 18, y + 3, 15, 15) ? SignatureLook.TEXT : SignatureLook.MUTED);
		hit(x + w - 18, y + 3, 15, 15, () -> resultClosed = true);
		float half = (w - 25) / 2;
		float by = y + 74;
		if (!local) {
			int change = game.mine ? game.over.whiteChange() : game.over.blackChange();
			SignatureLook.control(g, x + 10, by, half, 36, false, false);
			SignatureLook.control(g, x + 15 + half, by, half, 36, false, false);
			String kind = ChessGame.kind(game.time);
			smallMiddle(Character.toUpperCase(kind.charAt(0)) + kind.substring(1) + " rating", x + 10 + half / 2, by + 8, SignatureLook.MUTED);
			String rating = String.valueOf(game.seat(game.mine).rating() + change);
			String delta = (change > 0 ? "+" : "") + change;
			float total = textWidth(rating, 1.2f, true) + 4 + smallWidth(delta);
			text(rating, x + 10 + (half - total) / 2, by + 19, 1.2f, SignatureLook.TEXT, true);
			small(delta, x + 14 + (half - total) / 2 + textWidth(rating, 1.2f, true), by + 21, change > 0 ? GREEN : change < 0 ? RED : SignatureLook.MUTED);
			smallMiddle("Chips", x + 15 + half * 1.5f, by + 8, SignatureLook.MUTED);
			String chips = !stakes || draw ? "0" : (won ? "+" : "-") + grouped(game.stake);
			middle(chips, x + 15 + half * 1.5f, by + 19, 1.2f, !stakes || draw ? SignatureLook.MUTED : won ? GOLD : RED, true);
			by += 43;
		}
		if (game.plies() > 1) {
			primary("Game review", x + 10, by, w - 20, 21, () -> startReview(game));
		}
		by += 26;
		button(rematchLabel(game), null, x + 10, by, half, 20, !game.again.equals(game.mine ? "w" : "b"), () -> rematch(game));
		button("New game", null, x + 15 + half, by, half, 20, true, () -> dismiss(game));
	}

	// ------------------------------------------------------------------ review

	private void startReview(ChessGame game) {
		if (ChessNet.live()) {
			return;
		}
		stopReview();
		reviewed = game;
		review = new ChessReview(game.moves);
		review.start();
		flipped = false;
		view = 0;
		drawnPly = -1;
		playAt = 0;
		clearBoard();
	}

	private void stopReview() {
		if (review != null) {
			review.cancel();
			review = null;
			reviewed = null;
			view = -1;
			drawnPly = -1;
			flipped = false;
			clearBoard();
		}
	}

	private static String score(int score) {
		if (Math.abs(score) >= ChessEngine.MATE) {
			return "#";
		}
		if (Math.abs(score) > ChessEngine.MATE_NEAR) {
			return "M" + (ChessEngine.MATE - Math.abs(score) + 1) / 2;
		}
		return String.format(Locale.ROOT, "%.1f", Math.abs(score) / 100f);
	}

	private void reviewView() {
		ChessGame game = reviewed;
		if (playAt > 0 && System.currentTimeMillis() - playAt > 1000) {
			playAt = view < 0 ? 0 : System.currentTimeMillis();
			look(game, currentPly(game) + 1);
		}
		header(review.complete() ? "Game review" : "Going over the game... " + Math.round(review.progress() * 100) + "%");
		int ply = currentPly(game);
		float bx = left + 28;
		float by = top + 58;
		boolean bottom = bottomWhite();

		// The bar: how the position is, white's share at white's side of the board.
		float share = review.ready(ply) ? (float) ChessReview.chance(review.score(ply)) / 100f : 0.5f;
		if (review.ready(ply) && Math.abs(review.score(ply)) > ChessEngine.MATE_NEAR) {
			share = review.score(ply) > 0 ? 1 : 0;
		}
		float white = SignatureLook.exp(barShare, share, 10, 1 / 60f);
		barShare = white;
		float height = 8 * C;
		GuiDraw.roundedFine(g, left + 12, by, 11, height, 3, 0xFF26282C);
		if (white > 0.01f) {
			GuiDraw.roundedFine(g, left + 12, bottom ? by + height * (1 - white) : by, 11, height * white, 3, 0xFFF1F3F6);
		}
		if (review.ready(ply)) {
			boolean ahead = review.score(ply) >= 0;
			smallMiddle(score(review.score(ply)), left + 17.5f, ahead == bottom ? by + height - 8 : by + 5, ahead ? 0xFF26282C : 0xFFF1F3F6);
		}

		player(game, !bottom, bx, top + 33);
		board(game, bx, by);
		ChessReview.Kind kind = review.kind(ply - 1);
		int best = ply > 0 ? review.best(ply - 1) : 0;
		int played = ply > 0 ? Position.parseMove(game.moves.get(ply - 1)) : 0;
		boolean better = best != 0 && best != played && kind != null && kind.ordinal() >= ChessReview.Kind.GOOD.ordinal() && kind != ChessReview.Kind.BOOK;
		if (better) {
			arrow(Position.from(best), Position.to(best), HINT);
		}
		if (kind != null && slideMove == 0) {
			badge(kind, Math.min(squareX(Position.to(played)) + C - 7, bx + height - 13), Math.max(squareY(Position.to(played)) - 5, by - 3), 14);
		}
		player(game, bottom, bx, by + height + 2);

		float x = bx + height + 16;
		float w = left + W - 12 - x;
		float y = top + 34;
		float half = (w - 6) / 2;
		for (int i = 0; i < 2; i++) {
			boolean isWhite = i == 0;
			float cx = x + i * (half + 6);
			GuiDraw.roundedFine(g, cx, y, half, 34, 6, isWhite ? 0xFFF1F3F6 : 0xFF26282C);
			GuiDraw.hairline(g, cx, y, half, 34, 6, 0x30FFFFFF);
			double accuracy = review.accuracy(isWhite);
			middle(accuracy < 0 ? "..." : String.format(Locale.ROOT, "%.1f", accuracy), cx + half / 2, y + 6, 1.5f, isWhite ? 0xFF14161A : 0xFFF1F3F6, true);
			smallMiddle(game.seat(isWhite).name() + " accuracy", cx + half / 2, y + 24.5f, isWhite ? 0xFF5A6068 : 0xFF9AA0A8);
		}
		y += 40;
		graph(game, x, y, w, 38, ply);
		y += 44;
		for (ChessReview.Kind row : ChessReview.Kind.values()) {
			if (row == ChessReview.Kind.BOOK) {
				continue;
			}
			text(row.label, x + 2, y + 2, 1, SOFT, false);
			middle(String.valueOf(review.count(true, row)), x + w * 0.5f, y + 2, 1, row.color, true);
			badge(row, x + w * 0.7f - 5.5f, y + 0.5f, 11);
			middle(String.valueOf(review.count(false, row)), x + w * 0.9f, y + 2, 1, row.color, true);
			y += 13;
		}
		y += 4;
		int tint = kind == null ? 0xFF808080 : kind.color;
		GuiDraw.roundedFine(g, x, y, w, 32, 6, tint & 0xFFFFFF | 0x26000000);
		GuiDraw.hairline(g, x, y, w, 32, 6, tint & 0xFFFFFF | 0x80000000);
		if (ply == 0) {
			text("Starting position", x + 10, y + 6.5f, 1, SignatureLook.TEXT, true);
			small("Use the arrow keys to step through the game.", x + 10, y + 21, SOFT);
		} else {
			if (kind != null) {
				badge(kind, x + 8, y + 9, 14);
			}
			text(game.sans.get(ply - 1) + (kind == null ? "" : says(kind)), x + 28, y + 6.5f, 1, SignatureLook.TEXT, true);
			String detail = kind == null ? "Thinking..." : better ? game.positions.get(ply - 1).copy().san(best) + " was best." : kind == ChessReview.Kind.BOOK ? game.opening(ply) : kind == ChessReview.Kind.BRILLIANT ? "Gives up a piece, and it works." : kind == ChessReview.Kind.GREAT ? "The only good move here." : "Nothing better here.";
			small(detail, x + 28, y + 21, SOFT);
		}
		y += 38;
		float h = top + H - 12 - y - 22;
		sheet(x, y, w, h);
		moves(game, x, y + 5, w, (int) ((h - 4) / 14));
		y += h + 5;
		float back = 46;
		navigation(game, x, y, w - 2 * (back + 5), true);
		button("Flip", null, x + w - 2 * back - 5, y, back, 17, true, () -> flipped = !flipped);
		button("Back", null, x + w - back, y, back, 17, true, this::stopReview);
	}

	private float barShare = 0.5f;

	private static String says(ChessReview.Kind kind) {
		return switch (kind) {
			case BRILLIANT -> " is brilliant";
			case GREAT -> " is a great move";
			case BEST -> " is best";
			case GOOD -> " is good";
			case INACCURACY -> " is an inaccuracy";
			case MISTAKE -> " is a mistake";
			case BLUNDER -> " is a blunder";
			case BOOK -> " is a book move";
		};
	}

	private void badge(ChessReview.Kind kind, float x, float y, float size) {
		RoundRect.fill(g, x, y, size, size, size / 2, kind.color);
		float cx = x + size / 2;
		switch (kind) {
			case BEST -> icon("\uE838", cx, y + size / 2 - 4.2f, 0.75f, -1);
			case GOOD -> icon("\uE5CA", cx, y + size / 2 - 4.2f, 0.75f, -1);
			case BOOK -> icon("\uE865", cx, y + size / 2 - 4.2f, 0.75f, -1);
			default -> smallMiddle(kind.mark, cx, y + size / 2 - 2.6f, -1);
		}
	}

	private void graph(ChessGame game, float x, float y, float w, float h, int ply) {
		GuiDraw.roundedFine(g, x, y, w, h, 4, 0xFF26282C);
		int plies = Math.max(1, game.plies());
		int columns = (int) (w * 2);
		for (int i = 0; i < columns; i++) {
			float at = i / (float) (columns - 1) * plies;
			int a = Math.min((int) at, game.plies());
			int b = Math.min(a + 1, game.plies());
			if (!review.ready(a) || !review.ready(b)) {
				continue;
			}
			float share = (float) Mth.lerp(at - a, ChessReview.chance(review.score(a)), ChessReview.chance(review.score(b))) / 100f;
			GuiDraw.fillSmooth(g, x + i / 2f, y + h * (1 - share), 0.5f, h * share, 0xFFE4E7EB);
		}
		GuiDraw.fill(g, x, y + h / 2, w, 0.5f, 0x60808080);
		float px = x + (w - 1) * ply / plies;
		ChessReview.Kind kind = review.kind(ply - 1);
		int color = kind == null ? accent : kind.color;
		GuiDraw.fill(g, px, y, 1, h, color);
		if (review.ready(ply)) {
			RoundRect.fill(g, px - 2.5f, y + h * (1 - (float) ChessReview.chance(review.score(ply)) / 100f) - 3, 6, 6, 3, color);
		}
		hit(x, y, w, h, () -> {
			playAt = 0;
			look(game, Math.round((mx - x) / w * plies));
		});
	}

	// ------------------------------------------------------------------ input

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubled) {
		float x = (float) event.x() / scale;
		float y = (float) event.y() / scale;
		mx = x;
		my = y;
		boolean isLeft = MouseButtons.left(event);
		focus = null;
		if (isLeft) {
			for (int i = hits.size() - 1; i >= 0; i--) {
				Hit hit = hits.get(i);
				if (x >= hit.x && x < hit.x + hit.w && y >= hit.y && y < hit.y + hit.h) {
					hit.run.run();
					return true;
				}
			}
		}
		int square = shown == null && review == null ? -1 : squareAt(x, y);
		if (square < 0) {
			return super.mouseClicked(event, doubled);
		}
		if (MouseButtons.right(event)) {
			if (dragging || selected >= 0 || premove != 0) {
				selected = -1;
				dragging = false;
				premove = 0;
			} else {
				arrowFrom = square;
			}
			return true;
		}
		if (!isLeft) {
			return true;
		}
		arrows.clear();
		premove = 0;
		if (review != null || shown.over != null) {
			return true;
		}
		if (view >= 0) {
			// Looking at an old position: a click goes back to the game, and picks up the piece you clicked.
			view = -1;
		}
		if (selected >= 0 && selected != square && go(shown, square, false)) {
			return true;
		}
		wasSelected = selected == square;
		if (mine(shown, square) && (shown.myTurn() || canPremove(shown))) {
			selected = square;
			dragging = true;
		} else {
			selected = -1;
		}
		return true;
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent event) {
		int square = squareAt((float) event.x() / scale, (float) event.y() / scale);
		if (arrowFrom >= 0 && MouseButtons.right(event)) {
			if (square >= 0) {
				Arrow arrow = new Arrow(arrowFrom, square);
				if (!arrows.remove(arrow)) {
					arrows.add(arrow);
				}
			}
			arrowFrom = -1;
			return true;
		}
		if (dragging && MouseButtons.left(event)) {
			dragging = false;
			if (square == selected) {
				if (wasSelected) {
					selected = -1;
				}
			} else if (shown != null && square >= 0) {
				go(shown, square, true);
			}
			return true;
		}
		return super.mouseReleased(event);
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double dx, double dy) {
		ChessGame game = review != null ? reviewed : shown;
		if (game != null) {
			if (dy != 0 && !dragging) {
				playAt = 0;
				look(game, currentPly(game) + (dy < 0 ? 1 : -1));
			}
			return true;
		}
		scroll = Math.max(0, Math.min(listMax, scroll - (int) Math.signum(dy)));
		return true;
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		int key = event.key();
		if (focus != null) {
			if (key == InputConstants.KEY_RETURN || key == InputConstants.KEY_NUMPADENTER) {
				if (focus == chatField && !chatText.isBlank()) {
					ChessNet.chat(chatText.trim());
					chatText = "";
				} else {
					focus = null;
				}
				return true;
			}
			if (key == InputConstants.KEY_ESCAPE) {
				focus = null;
				return true;
			}
			TextKeys.key(event, focus);
			return true;
		}
		if (key == InputConstants.KEY_ESCAPE) {
			if (promoting != 0) {
				promoting = 0;
				return true;
			}
			if (review != null) {
				stopReview();
				return true;
			}
		}
		ChessGame game = review != null ? reviewed : shown;
		if (game != null) {
			int ply = currentPly(game);
			int to = key == InputConstants.KEY_LEFT ? ply - 1 : key == InputConstants.KEY_RIGHT ? ply + 1 : key == InputConstants.KEY_UP || key == InputConstants.KEY_HOME ? 0 : key == InputConstants.KEY_DOWN || key == InputConstants.KEY_END ? game.plies() : -2;
			if (to != -2) {
				playAt = 0;
				look(game, to);
				return true;
			}
			if (key == InputConstants.KEY_F) {
				flipped = !flipped;
				return true;
			}
		}
		return super.keyPressed(event);
	}

	@Override
	public boolean charTyped(CharacterEvent event) {
		if (focus == null) {
			return super.charTyped(event);
		}
		return TextKeys.type(event.codepointAsString(), focus);
	}
}
