package dev.stray.client.casino;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.blaze3d.platform.InputConstants;
import dev.stray.Stray;
import dev.stray.client.input.MouseButtons;
import dev.stray.client.item.SafeStacks;
import dev.stray.client.render.GuiDraw;
import dev.stray.client.render.RoundRect;
import dev.stray.client.ui.MenuFont;
import dev.stray.client.ui.MenuScale;
import dev.stray.client.ui.ScaledScreen;
import dev.stray.client.ui.SignatureLook;
import dev.stray.client.ui.TextKeys;
import dev.stray.client.util.Chat;
import dev.stray.client.util.Json;
import dev.stray.client.util.MathText;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Supplier;

import static dev.stray.client.render.RoundRect.mix;
import static dev.stray.client.ui.Anim.fade;
import static dev.stray.client.ui.SignatureLook.BG;
import static dev.stray.client.ui.SignatureLook.FAINT;
import static dev.stray.client.ui.SignatureLook.LINE;
import static dev.stray.client.ui.SignatureLook.LINE_HOT;
import static dev.stray.client.ui.SignatureLook.MUTED;
import static dev.stray.client.ui.SignatureLook.PICKED;
import static dev.stray.client.ui.SignatureLook.RAISED;
import static dev.stray.client.ui.SignatureLook.TEXT;
import static dev.stray.client.ui.Theme.withAlpha;

/**
 * /st casino: slots, blackjack and roulette for play chips. Every result comes from the
 * server; this screen sends the bet or move and animates the answer.
 */
public final class CasinoScreen extends Screen implements ScaledScreen {
	// ---- palette: the main menu's colours (SignatureLook) and its accent. The surfaces are opaque dark
	// greys: the casino lays its own alpha over them, so a see-through tint (the click GUI's white-at-10%
	// cards) would turn into solid white here.
	private int primary;
	private static final int GOLD = 0xFFF5C451;
	private static final int RED = 0xFFF0565B;
	private static final int GREEN = 0xFF46DC95;
	private static final int CARD_RED = 0xFFD62F3A;
	private static final int FELT_TOP = 0xFF17694A;
	private static final int FELT_BOTTOM = 0xFF0A3524;
	/** Control corners: the main menu's. */
	private static final float CR = SignatureLook.CONTROL_R;

	private static final int W = 460;
	private static final int H = 326;
	/** Content area inside the window. */
	private static final int CW = W - 28;
	private static final int CH = H - 46 - 36;
	private static final int TABLE_H = 190;

	private enum T { SMALL, BODY, TITLE }
	private static final String[] TABS = {"Slots", "Blackjack", "Roulette", "Send", "Chess"};

	// ---- slots
	private static final String SLOT_STRIP = "CLGBCRLGCBLSGCRLBGCDLRCGBLCSGRLB";
	private static final Map<Character, Supplier<ItemStack>> SLOT_ITEMS = Map.of(
		'C', SafeStacks.lazy(() -> Items.SWEET_BERRIES),
		'L', SafeStacks.lazy(() -> Items.GLOW_BERRIES),
		'G', SafeStacks.lazy(() -> Items.CHORUS_FRUIT),
		'B', SafeStacks.lazy(() -> Items.BELL),
		'R', SafeStacks.lazy(() -> Items.GOLD_INGOT),
		'D', SafeStacks.lazy(() -> Items.DIAMOND)
	);

	private static final String[][] PAYTABLE = {
		{"DDD", "500x"}, {"SSS", "150x"}, {"RRR", "50x"}, {"BBB", "25x"}, {"GGG", "15x"},
		{"LLL", "10x"}, {"CCC", "8x"}, {"any 3 of 7 / BAR / gem", "10x"}, {"CC_", "4x"}, {"any 3 fruits", "1x"}
	};

	// ---- roulette (European wheel order)
	private static final int[] WHEEL = {0, 32, 15, 19, 4, 21, 2, 25, 17, 34, 6, 27, 13, 36, 11, 30, 8, 23, 10, 5, 24, 16, 33, 1, 20, 14, 31, 9, 22, 18, 29, 7, 28, 12, 35, 3, 26};
	private static final int[] RED_NUMBERS = {1, 3, 5, 7, 9, 12, 14, 16, 18, 19, 21, 23, 25, 27, 30, 32, 34, 36};
	private static final long[] CHIPS = {1, 10, 100, 1_000, 10_000, 100_000};
	private static final int[] CHIP_COLORS = {0xFFE8E8E8, 0xFF3B82F6, 0xFF111827, 0xFF9333EA, 0xFFEAB308, 0xFFE11D48};

	private int left;
	private float ui = 1f;
	private float balancePillW;
	/** Seconds since the last frame, and the mouse, for the frame being drawn. */
	private float dt;
	private int mouseX;
	private int mouseY;
	/** Screen pixels per casino unit, for snapping text to whole pixels. */
	private float pixel = 2f;
	private int top;
	private int tab;
	private float tabT;
	private long lastNanos = System.nanoTime();
	private float time;

	// account
	/** No balance yet (not logged in). Balances can be negative: players may bet into debt. */
	private static final long UNKNOWN = Long.MIN_VALUE;
	private long balance = UNKNOWN;
	/** The lowest balance the server lets bets take you to (sent by /me). */
	private long minBalance = -5000;
	private double shownBalance;
	private long pendingBalance = UNKNOWN;
	private float pendingBalanceAt;
	private String status = "Connecting...";
	private boolean statusBad;
	private float statusAt;
	private boolean busy;
	private String name = "";
	private final List<String> inbox = new ArrayList<>();
	private final List<String[]> top10 = new ArrayList<>();

	// text fields: 0 slots bet, 1 blackjack bet, 2 send name, 3 send amount
	private final String[] fields = {"10", "10", "", ""};
	private int focus = -1;
	private final List<Hit> hits = new ArrayList<>();

	// slots state
	private final double[] reel = {0, 11, 23};
	private final double[] reelFrom = new double[3];
	private final double[] reelTarget = new double[3];
	private final float[] reelStopAt = new float[3];
	private boolean spinning;
	private boolean slotsResult;
	private float slotsSpinStart;
	private long slotWin;
	private int slotMultiplier;
	private float slotWinAt = -10f;
	private final List<float[]> coins = new ArrayList<>();

	// blackjack state
	private JsonObject bj;
	private final List<DCard> cards = new ArrayList<>();

	// roulette state
	private int chip = 1;
	private final LinkedHashMap<String, Long> bets = new LinkedHashMap<>();
	private LinkedHashMap<String, Long> lastBets = new LinkedHashMap<>();
	private float wheelAngle;
	private float ballAngle;
	private float ballRadius = 1f;
	private boolean rolling;
	private float rollStart;
	private int rouletteNumber = -1;
	private float rouletteDoneAt = -10f;
	private long rouletteWin;
	private final List<String> rouletteHistory = new ArrayList<>();

	public CasinoScreen() {
		super(Component.literal("Stray Casino"));
	}

	@Override
	protected void init() {
		// Shrink the whole casino on small windows / big GUI scales so it always fits.
		ui = Math.min(1f, Math.min((height - 12f) / H, (width - 12f) / W));
		left = Math.round((width / ui - W) / 2f);
		top = Math.round((height / ui - H) / 2f);
		if (balance == UNKNOWN && !busy) {
			busy = true;
			CasinoApi.login().thenAccept(r -> Minecraft.getInstance().execute(() -> {
				busy = false;
				if (!r.ok()) {
					setStatus(r.error(), true);
					return;
				}
				name = Json.string(r.body(), "name");
				applyAccount(r.body(), true);
				long daily = r.body().has("daily") ? r.body().get("daily").getAsLong() : 0;
				if (daily > 0) {
					// count up from before the reward, so the pill rolls it in
					shownBalance = balance - daily;
					burstCoins(left + W - 60, top + HEAD_Y + HEAD_H / 2f, 24);
					setStatus("Daily reward: +" + fmt(daily) + " chips. Come back tomorrow for more.", false);
				} else {
					setStatus("Welcome back, " + name + ". Next daily reward " + untilNextDaily(r.body()) + ".", false);
				}
			}));
		}
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	// ================================================================== frame

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
		long now = System.nanoTime();
		dt = Math.min(0.1f, (now - lastNanos) / 1_000_000_000f);
		lastNanos = now;
		time += dt;
		hits.clear();
		tabT += (tab - tabT) * Math.min(1f, dt * 14f);
		if (pendingBalance != UNKNOWN && time >= pendingBalanceAt) {
			balance = pendingBalance;
			pendingBalance = UNKNOWN;
		}
		if (balance != UNKNOWN) {
			shownBalance += (balance - shownBalance) * Math.min(1f, dt * 6f);
			if (Math.abs(balance - shownBalance) < 0.5) {
				shownBalance = balance;
			}
		}
		super.extractRenderState(g, mouseX, mouseY, delta);
		g.pose().pushMatrix();
		g.pose().scale(ui, ui);
		this.mouseX = Math.round(mouseX / ui);
		this.mouseY = Math.round(mouseY / ui);

		primary = SignatureLook.accent();
		pixel = (float) Minecraft.getInstance().getWindow().getGuiScale() * MenuScale.wholeUnit() * ui;

		// window: the main menu's solid window with the accent along the top edge.
		SignatureLook.window(g, left, top, W, H, 1f);
		drawHeader(g);

		int x = cx0();
		int y = cy0();
		switch (tab) {
			case 0 -> drawSlots(g, x, y);
			case 1 -> drawBlackjack(g, x, y);
			case 2 -> drawRoulette(g, x, y);
			default -> drawSend(g, x, y);
		}
		drawToast(g);
		updateCoins(g);
		g.pose().popMatrix();
	}

	/** A raised box with a hairline, the main menu's control. */
	private void box(GuiGraphicsExtractor g, float x, float y, float w, float h, int fill, int edge) {
		float[] b = GuiDraw.snap(g, x, y, w, h);
		GuiDraw.roundedFine(g, b[0], b[1], b[2], b[3], CR, fill);
		GuiDraw.hairline(g, b[0], b[1], b[2], b[3], CR, edge);
	}

	private static final Identifier LOGO = Stray.id("textures/gui/catbet.png");
	private static final float LOGO_ASPECT = 266f / 64f;
	private static final String[] TAB_ICONS = {"", "", "", "", ""};
	/** Chess has its own screen; its tab only opens it. */
	private static final int CHESS = 4;
	private static final float HEAD_Y = 10;
	private static final float HEAD_H = 26;

	/** The bar: title group, workspace-style tabs, balance; the same pill groups as the click GUI's bar. */
	private void drawHeader(GuiGraphicsExtractor g) {
		float y = top + HEAD_Y;
		float h = HEAD_H;
		// title group
		float gx = left + 10;
		// catbet logo (a white texture), tinted with the Stray accent: a lighter shade of it on
		// the left into the accent itself, the same hue throughout
		float logoH = 13;
		float logoW = logoH * LOGO_ASPECT;
		float titleW = logoW + 22;
		card(g, gx, y, titleW, h);
		int light = mix(primary, 0xFFFFFFFF, 0.22f);
		RoundRect.texture(g, LOGO, snap(gx + 11), snap(y + (h - logoH) / 2f), logoW, logoH, light, primary, primary, light);

		// balance (laid out first: the tabs take the room between it and the title)
		// The pill is sized for the balance the count is heading to, and eases to that width
		// once, instead of resizing with every number the count passes through.
		String value = balance == UNKNOWN ? "..." : fmt(Math.round(shownBalance));
		String target = balance == UNKNOWN ? "..." : fmt(balance);
		float targetW = 10 + 12 + 5 + tw(target, T.TITLE) + 4 + tw("chips", T.SMALL) + 11;
		balancePillW = balancePillW <= 0 ? targetW : balancePillW + (targetW - balancePillW) * Math.min(1f, dt * 10f);
		if (Math.abs(targetW - balancePillW) < 0.05f) {
			balancePillW = targetW;
		}
		float bw = balancePillW;
		float bx = left + W - 10 - bw;
		card(g, bx, y, bw, h);
		RoundRect.fill(g, bx + 10, y + h / 2f - 6, 12, 12, 6, primary);
		RoundRect.fill(g, bx + 13, y + h / 2f - 3, 6, 6, 3, withAlpha(SignatureLook.onAccent(), 0xB0));
		// right-aligned against "chips", so the number grows leftwards inside the pill
		float chipsX = bx + bw - 11 - tw("chips", T.SMALL);
		label(g, value, chipsX - 4 - tw(value, T.TITLE), y, h, balance != UNKNOWN && shownBalance < 0 ? RED : TEXT, T.TITLE);
		label(g, "chips", chipsX, y, h, MUTED, T.SMALL);

		// tabs, like the bar's workspaces
		float tx0 = gx + titleW + 8;
		float tabW = Math.min(76, (bx - 8 - tx0 - 6) / TABS.length);
		float groupW = tabW * TABS.length + 6;
		float tx = Math.max(tx0, Math.min(left + (W - groupW) / 2f, bx - 8 - groupW));
		card(g, tx, y, groupW, h);
		box(g, tx + 3 + tabT * tabW, y + 3, tabW, h - 6, PICKED, primary);
		for (int i = 0; i < TABS.length; i++) {
			float ix = tx + 3 + i * tabW;
			boolean hot = hovered(ix, y, tabW, h);
			float on = Math.max(0f, 1f - Math.abs(tabT - i));
			if (hot && on < 0.5f) {
				RoundRect.fill(g, ix, y + 3, tabW, h - 6, CR, PICKED);
			}
			int c = mix(hot ? TEXT : MUTED, TEXT, on);
			float cw = 9 + 4 + tw(TABS[i], T.BODY);
			float cx = ix + (tabW - cw) / 2f;
			if (i == CHESS) {
				RoundRect.texture(g, dev.stray.Stray.id("textures/gui/chess/wn.png"), cx - 1, y + h / 2f - 6, 12, 12, c, c, c, c);
			} else {
				icon(g, TAB_ICONS[i], cx, y, h, c);
			}
			label(g, TABS[i], cx + 13, y, h, c, T.BODY);
			final int idx = i;
			hit(ix, y, tabW, h, () -> {
				if (idx == CHESS) {
					minecraft.gui.setScreen(new dev.stray.client.chess.ChessScreen());
					return;
				}
				tab = idx;
				focus = -1;
				if (idx == 3) {
					refreshTop();
				}
			});
		}
	}

	/** A content card or bar group: raised, with a hairline. */
	private void card(GuiGraphicsExtractor g, float x, float y, float w, float h) {
		box(g, x, y, w, h, RAISED, LINE);
	}

	private void drawToast(GuiGraphicsExtractor g) {
		if (status.isEmpty()) {
			return;
		}
		float age = time - statusAt;
		float a = age < 0.2f ? age / 0.2f : age > 5f ? 1f - (age - 5f) / 0.6f : 1f;
		if (a <= 0.01f) {
			return;
		}
		float h = 22;
		float w = Math.min(W - 40, tw(status, T.BODY) + 34);
		float x = left + (W - w) / 2f;
		float y = top + H - 30 + (1f - Math.min(1f, age / 0.2f)) * 6f;
		int accent = statusBad ? RED : GREEN;
		RoundRect.fill(g, x, y + 2, w, h, CR, fade(0x70000000, a));
		RoundRect.fill(g, x, y, w, h, CR, fade(RAISED, a));
		RoundRect.outline(g, x, y, w, h, CR, fade(accent, a), fade(accent, a));
		RoundRect.fill(g, x + 9, y + h / 2f - 3.5f, 7, 7, 3.5f, fade(accent, a));
		label(g, fitText(status, w - 34, T.BODY), x + 22, y, h, fade(TEXT, a), T.BODY);
	}

	// ================================================================== slots

	private void drawSlots(GuiGraphicsExtractor g, int x0, int y) {
		int mw = 244;
		// machine card
		card(g, x0, y, mw, CH);
		int cell = 44;
		int reelW = 62;
		int gap = 7;
		int framesW = reelW * 3 + gap * 2;
		int rx0 = x0 + (mw - framesW) / 2;
		int ry = y + 16;
		// accent frame around the reels
		RoundRect.fill(g, rx0 - 7, ry - 7, framesW + 14, cell * 3 + 14, 11, primary);
		RoundRect.fill(g, rx0 - 5, ry - 5, framesW + 10, cell * 3 + 10, 9, 0xFF0D0E12);
		advanceReels();
		for (int i = 0; i < 3; i++) {
			int rx = rx0 + i * (reelW + gap);
			RoundRect.fill(g, rx, ry, reelW, cell * 3, 5, 0xFFD5CEC2);
			GuiDraw.scissor(g, rx, ry, reelW, cell * 3);
			GuiDraw.fillGradient(g, rx, ry, reelW, cell * 1.5f, 0xFFD5CEC2, 0xFFFFFFFF);
			GuiDraw.fillGradient(g, rx, ry + cell * 1.5f, reelW, cell * 1.5f, 0xFFFFFFFF, 0xFFD5CEC2);
			double p = reel[i];
			int base = (int) Math.floor(p);
			for (int j = base - 2; j <= base + 3; j++) {
				float sy = ry + cell + (j - (float) p) * cell;
				char sym = SLOT_STRIP.charAt(Math.floorMod(j, SLOT_STRIP.length()));
				drawSymbol(g, sym, rx + reelW / 2f, sy + cell / 2f);
			}
			GuiDraw.fillGradient(g, rx, ry, reelW, 18, 0xB0000000, 0x00000000);
			GuiDraw.fillGradient(g, rx, ry + cell * 3 - 18, reelW, 18, 0x00000000, 0xB0000000);
			GuiDraw.disableScissor(g);
		}
		boolean winning = !spinning && slotWin > 0 && time - slotWinAt < 5f;
		float pulse = winning ? 0.5f + 0.5f * (float) Math.sin(time * 10f) : 0f;
		int lineC = winning ? mix(primary, 0xFFFFFFFF, pulse) : withAlpha(primary, 0xB0);
		float lineY = ry + cell * 1.5f;
		RoundRect.horizontal(g, rx0 - 3, lineY - 1, framesW + 6, 2, 1, withAlpha(lineC, 0x40), lineC);
		drawChevron(g, rx0 - 9, lineY, lineC, true);
		drawChevron(g, rx0 + framesW + 9, lineY, lineC, false);

		// result
		float mid = x0 + mw / 2f;
		float resY = ry + cell * 3 + 12;
		float resH = y + CH - resY - 10;
		if (winning) {
			float t = Math.min(1f, (time - slotWinAt) / 0.35f);
			float s = 1.5f * (1f + 0.35f * (1f - easeOutBack(t)));
			String txt = slotMultiplier >= 50 ? "BIG WIN" : "WIN";
			float tx = tw(txt, T.TITLE) * s;
			text(g, txt, mid - tx / 2f, resY + 4 - CAP_MID[2] * (s - 1f), fade(primary, t), T.TITLE, s);
			centered(g, "+" + fmt(slotWin) + " chips  ·  " + slotMultiplier + "x", mid, resY + 22, 14, fade(GREEN, t), T.BODY);
		} else if (!spinning && slotsResult) {
			centered(g, "No win this time", mid, resY, resH, MUTED, T.BODY);
		} else if (!spinning) {
			centered(g, "Set your bet and spin", mid, resY, resH / 2f + 4, MUTED, T.BODY);
			centered(g, "Space also spins", mid, resY + resH / 2f, resH / 2f - 4, FAINT, T.SMALL);
		}

		// controls
		int px = x0 + mw + 10;
		int pw = CW - mw - 10;
		card(g, px, y, pw, CH);
		px += 12;
		pw -= 24;
		caption(g, "Bet", px, y + 8);
		betField(g, 0, px, y + 22, pw);
		boolean canSpin = !spinning && !busy && spendable() > 0;
		button(g, px, y + 80, pw, 30, spinning ? "Spinning..." : "Spin", canSpin, true, spinning ? null : "Space", this::spin);
		section(g, "Paytable", px, y + 122, pw);
		float py = y + 142;
		float rowH = 9.4f;
		for (int i = 0; i < PAYTABLE.length; i++) {
			String[] row = PAYTABLE[i];
			if ((i & 1) == 0) {
				RoundRect.fill(g, px - 4, py, pw + 8, rowH, 3, withAlpha(TEXT, 0x07));
			}
			if (row[0].length() == 3) {
				float ix = px + 5;
				for (int k = 0; k < 3; k++) {
					char c = row[0].charAt(k);
					if (c != '_') {
						drawSymbolSmall(g, c, ix, py + rowH / 2f);
					} else {
						label(g, "any", ix - 5, py, rowH, FAINT, T.SMALL);
					}
					ix += 13;
				}
			} else {
				label(g, row[0], px, py, rowH, TEXT, T.SMALL);
			}
			label(g, row[1], px + pw - tw(row[1], T.BODY), py, rowH, primary, T.BODY);
			py += rowH;
		}
	}

	private void drawSymbol(GuiGraphicsExtractor g, char sym, float cx, float cy) {
		if (sym == 'S') {
			float s = 2.8f;
			glyph(g, "7", cx - font.width("7") * s / 2f + 1, cy - 4.2f * s, 0xFFD3122A, s);
			return;
		}
		slotItem(g, sym, cx - 15, cy - 15, 1.875f);
		if (sym == 'R') {
			centered(g, "BAR", cx, cy + 8, 9, 0xFF3A2A05, T.SMALL);
		}
	}

	private void drawSymbolSmall(GuiGraphicsExtractor g, char sym, float cx, float cy) {
		if (sym == 'S') {
			glyph(g, "7", cx - 2.5f, cy - 4.5f, 0xFFE11D2A, 1f);
			return;
		}
		slotItem(g, sym, cx - 5, cy - 5, 0.625f);
	}

	private void slotItem(GuiGraphicsExtractor g, char sym, float x, float y, float scale) {
		g.pose().pushMatrix();
		g.pose().translate(x, y);
		g.pose().scale(scale, scale);
		g.item(SLOT_ITEMS.get(sym).get(), 0, 0);
		g.pose().popMatrix();
	}

	/** The bet typed into a field, or 0 after telling the player why it can't be placed. */
	private long bet(int field) {
		long bet = parse(fields[field]);
		if (bet >= 1 && bet <= spendable()) {
			return bet;
		}
		setStatus(bet < 1 ? "Enter a bet." : debtMessage(), true);
		return 0;
	}

	/** Shows why a bet or move failed; a stake whose answer never came is given back. */
	private void failed(CasinoApi.Result r, long stake) {
		applyAccount(r.body(), false);
		if (r.body() == null) {
			balance += stake;
		}
		setStatus(r.error(), true);
	}

	private void spin() {
		long bet = bet(0);
		if (bet == 0) {
			return;
		}
		spinning = true;
		slotsResult = false;
		slotWin = 0;
		busy = true;
		slotsSpinStart = time;
		Arrays.fill(reelStopAt, Float.MAX_VALUE);
		balance -= bet;
		JsonObject body = new JsonObject();
		body.addProperty("bet", bet);
		call("/slots", body, r -> {
			busy = false;
			if (!r.ok()) {
				spinning = false;
				failed(r, bet);
				return;
			}
			JsonObject d = r.body();
			JsonArray stops = d.getAsJsonArray("stops");
			float start = Math.max(time, slotsSpinStart + 0.6f);
			for (int i = 0; i < 3; i++) {
				reelStop[i] = stops.get(i).getAsInt();
				reelDecel[i] = false;
				reelStopAt[i] = start + 0.9f + i * 0.45f;
			}
			slotWin = d.get("win").getAsLong();
			slotMultiplier = d.get("multiplier").getAsInt();
			pendingBalance = d.get("balance").getAsLong();
			pendingBalanceAt = reelStopAt[2];
		});
	}

	private static final double REEL_SPEED = 20.0;
	private final int[] reelStop = new int[3];
	private final boolean[] reelDecel = new boolean[3];

	private void advanceReels() {
		if (!spinning) {
			return;
		}
		boolean allDone = true;
		for (int i = 0; i < 3; i++) {
			float decelStart = reelStopAt[i] - 0.9f;
			if (time < decelStart) {
				reel[i] -= dt * REEL_SPEED;
				allDone = false;
				continue;
			}
			if (!reelDecel[i]) {
				// Land on the server's stop a few symbols further down, so slowing down
				// starts at the spinning speed (the ease starts at 4.2x its average speed).
				reelDecel[i] = true;
				reelFrom[i] = reel[i];
				double target = Math.floor(reel[i]) - 4;
				target -= Math.floorMod((int) target - reelStop[i], SLOT_STRIP.length());
				reelTarget[i] = target;
			}
			float t = Math.min(1f, (time - decelStart) / 0.9f);
			// ease out with a small bounce at the end
			double k = easeOutBack(t);
			reel[i] = reelFrom[i] + (reelTarget[i] - reelFrom[i]) * k;
			if (t < 1f) {
				allDone = false;
			} else {
				reel[i] = Math.floorMod((int) Math.round(reelTarget[i]), SLOT_STRIP.length());
			}
		}
		if (allDone) {
			spinning = false;
			slotsResult = true;
			if (slotWin > 0) {
				slotWinAt = time;
				burstCoins(cx0() + 120, cy0() + 80, slotMultiplier >= 50 ? 60 : slotMultiplier >= 10 ? 30 : 12);
				setStatus("You won " + fmt(slotWin) + " chips.", false);
			}
		}
	}

	// ================================================================== blackjack

	private static final class DCard {
		String code;
		boolean faceUp;
		float x;
		float y;
		float tx;
		float ty;
		float appearAt;
		float flipAt;
		boolean placed;
		int owner;
		int index;

		/** A new card, leaving the shoe at a time and turned over on the way. */
		DCard(float x, float y, float at) {
			this.x = x;
			this.y = y;
			appearAt = at;
			flipAt = at + 0.15f;
		}
	}

	// Table layout (offsets from the table's top): dealer label, dealer cards, the message
	// band in the middle, player cards, then each hand's label under its own cards.
	private static final int CARD_W = 30;
	private static final int CARD_H = 42;
	private static final int DEALER_LABEL_Y = 10;
	private static final int DEALER_CARDS_Y = 32;
	private static final int MESSAGE_Y = 84;
	private static final int PLAYER_CARDS_Y = 118;
	private static final int PLAYER_LABEL_Y = 166;

	private void drawBlackjack(GuiGraphicsExtractor g, int tx, int y) {
		int tw = CW;
		int th = TABLE_H;
		// felt with a soft light in the middle, an accent rim
		RoundRect.vertical(g, tx, y, tw, th, 12, FELT_TOP, FELT_BOTTOM);
		RoundRect.outline(g, tx, y, tw, th, 12, withAlpha(primary, 0xC0), withAlpha(primary, 0x50));
		// shoe
		RoundRect.vertical(g, tx + tw - 50, y + 10, 40, 30, 6, 0xFF2B2E36, 0xFF15171C);
		drawCardBack(g, tx + tw - 44, y + 6, 0.62f);

		for (DCard c : cards) {
			if (time < c.appearAt) {
				continue;
			}
			c.placed = true;
			c.x += (c.tx - c.x) * Math.min(1f, dt * 12f);
			c.y += (c.ty - c.y) * Math.min(1f, dt * 12f);
			float flip = c.faceUp ? Math.min(1f, Math.max(0f, (time - c.flipAt + 0.15f) / 0.3f)) : 0f;
			drawCard(g, c.x, c.y, Math.abs(1f - 2f * flip), flip >= 0.5f ? c.code : null);
		}
		float last = lastCardTime();
		String phase = Json.string(bj, "phase");
		boolean done = phase.equals("done");
		boolean settled = done && time >= last + 0.2f;
		float center = tx + tw / 2f;

		// dealer label: centred over the dealer's cards
		String dealerTotal = bj != null && (!done || time >= last) ? String.valueOf(bj.get("dealerTotal").getAsInt()) : "";
		handLabel(g, center, y + DEALER_LABEL_Y, "Dealer", dealerTotal, false);

		if (bj != null) {
			JsonArray hands = bj.getAsJsonArray("hands");
			int n = hands.size();
			int active = bj.get("active").getAsInt();
			for (int i = 0; i < n; i++) {
				JsonObject hnd = hands.get(i).getAsJsonObject();
				float hcx = handCenter(i, n);
				int count = hnd.getAsJsonArray("cards").size();
				float handW = CARD_W + (count - 1) * fanStep(n);
				boolean playing = phase.equals("player") && i == active;
				if (playing && n > 1) {
					float boxW = Math.max(handW, 70) + 12;
					float pulse = 0.55f + 0.45f * (float) Math.sin(time * 6f);
					RoundRect.outline(g, hcx - boxW / 2f, y + PLAYER_CARDS_Y - 6, boxW, PLAYER_LABEL_Y - PLAYER_CARDS_Y + 24, 9, fade(primary, pulse), fade(primary, pulse * 0.5f));
				}
				int total = hnd.get("total").getAsInt();
				String totalTxt = (hnd.get("soft").getAsBoolean() && total < 21 ? "Soft " : "") + total;
				String who = n == 1 ? "You" : n == 2 ? "Hand " + (i + 1) : "";
				String side;
				int sideFrom = primary;
				int sideTo = primary;
				int sideInk = SignatureLook.onAccent();
				if (settled && !hnd.get("result").isJsonNull()) {
					String res = Json.string(hnd, "result");
					int col = switch (res) {
						case "win", "blackjack" -> GREEN;
						case "push" -> MUTED;
						default -> RED;
					};
					side = switch (res) {
						case "blackjack" -> "Blackjack +" + fmt(hnd.get("payout").getAsLong() - hnd.get("bet").getAsLong());
						case "win" -> "Win +" + fmt(hnd.get("bet").getAsLong());
						case "push" -> "Push";
						case "bust" -> "Bust";
						default -> "Lose";
					};
					float pop = Math.min(1f, (time - last - 0.2f) / 0.3f);
					sideFrom = fade(withAlpha(col, 0xF0), pop);
					sideTo = fade(withAlpha(mix(col, 0xFF000000, 0.25f), 0xF0), pop);
					sideInk = fade(0xFF0B0D10, pop);
				} else {
					side = shortAmount(hnd.get("bet").getAsLong()) + (hnd.get("doubled").getAsBoolean() ? " x2" : "");
				}
				// one row under the hand: [You 15] [bet or result], centred on the cards
				float w1 = handLabelWidth(who, totalTxt);
				float w2 = tw(side, T.BODY) + 16;
				float rowX = hcx - (w1 + 4 + w2) / 2f;
				handLabel(g, rowX + w1 / 2f, y + PLAYER_LABEL_Y, who, totalTxt, playing);
				float badgeX = rowX + w1 + 4;
				RoundRect.horizontal(g, badgeX, y + PLAYER_LABEL_Y + 1, w2, 16, CR, sideFrom, sideTo);
				centered(g, side, badgeX + w2 / 2f, y + PLAYER_LABEL_Y + 1, 16, sideInk, T.BODY);
			}
		}

		// message band between dealer and player
		float band = y + MESSAGE_Y;
		if (settled) {
			centered(g, Json.string(bj, "message"), center, band, 16, TEXT, T.TITLE);
			long insPay = bj.has("insurancePayout") ? bj.get("insurancePayout").getAsLong() : 0;
			if (insPay > 0) {
				centered(g, "Insurance pays " + fmt(insPay), center, band + 16, 12, GREEN, T.BODY);
			}
		} else {
			centered(g, "BLACKJACK PAYS 3 TO 2", center, band, 14, 0xB0FFFFFF, T.BODY);
			centered(g, "Dealer stands on all 17s  ·  Insurance pays 2 to 1", center, band + 14, 12, 0x80FFFFFF, T.SMALL);
		}

		// controls under the table
		if (time < last + 0.1f) {
			return;
		}
		float cy = y + th + 10;
		float ch = Math.min(32, CH - th - 10);
		if (bj == null || done) {
			float fw = 120;
			field(g, 1, tx, cy + (ch - 24) / 2f, fw, "Bet");
			float qx = tx + fw + 6;
			float qw = 36;
			for (int i = 0; i < QUICK.length; i++) {
				quickButton(g, 1, i, qx + i * (qw + 4), cy + (ch - 24) / 2f, qw, 24);
			}
			float dx = qx + QUICK.length * (qw + 4) + 6;
			button(g, dx, cy, tx + tw - dx, ch, "Deal", !busy && spendable() > 0, true, "Space", this::deal);
		} else if (phase.equals("insurance")) {
			label(g, "Dealer shows an Ace. Insure for " + fmt(insuranceCost()) + "?", tx, cy, ch, TEXT, T.BODY);
			float bw = 112;
			button(g, tx + tw - bw * 2 - 8, cy, bw, ch, "No thanks", !busy, false, "N", () -> act("noinsurance"));
			button(g, tx + tw - bw, cy, bw, ch, "Insure", !busy, true, "Y", () -> act("insurance"));
		} else {
			float bw = (tw - 3 * 8) / 4f;
			button(g, tx, cy, bw, ch, "Hit", !busy, true, "H", () -> act("hit"));
			button(g, tx + (bw + 8), cy, bw, ch, "Stand", !busy, false, "S", () -> act("stand"));
			button(g, tx + 2 * (bw + 8), cy, bw, ch, "Double", !busy && can("Double"), false, "D", () -> act("double"));
			button(g, tx + 3 * (bw + 8), cy, bw, ch, "Split", !busy && can("Split"), false, "P", () -> act("split"));
		}
	}

	/** Whether the server allows a move ("Double" or "Split") on the hand being played. */
	private boolean can(String move) {
		return bj.get("can" + move).getAsBoolean();
	}

	/** "Dealer 17" / "You Soft 15": a dark pill, name muted, total bold; centred on cx. */
	private void handLabel(GuiGraphicsExtractor g, float cx, float y, String who, String total, boolean active) {
		float h = 18;
		float w = handLabelWidth(who, total);
		float x = cx - w / 2f;
		RoundRect.fill(g, x, y, w, h, CR, withAlpha(BG, 0xE0));
		int edge = active ? primary : LINE;
		RoundRect.outline(g, x, y, w, h, CR, edge, edge);
		float ix = x + 9;
		if (!who.isEmpty()) {
			label(g, who, ix, y, h, 0xC0FFFFFF, T.BODY);
			ix += tw(who, T.BODY) + (total.isEmpty() ? 0 : 5);
		}
		if (!total.isEmpty()) {
			label(g, total, ix, y, h, 0xFFFFFFFF, T.TITLE);
		}
	}

	private float handLabelWidth(String who, String total) {
		float w = 18;
		if (!who.isEmpty()) {
			w += tw(who, T.BODY);
		}
		if (!total.isEmpty()) {
			w += tw(total, T.TITLE) + (who.isEmpty() ? 0 : 5);
		}
		return w;
	}

	private long insuranceCost() {
		return bj.getAsJsonArray("hands").get(0).getAsJsonObject().get("bet").getAsLong() / 2;
	}

	private float lastCardTime() {
		float last = 0;
		for (DCard c : cards) {
			float flip = c.flipAt == Float.MAX_VALUE ? c.appearAt : c.flipAt;
			last = Math.max(last, Math.max(c.appearAt, flip) + 0.35f);
		}
		return last;
	}

	/** Horizontal centre of player hand i of n. */
	private float handCenter(int i, int n) {
		float spacing = n <= 2 ? 150 : CW / (float) n;
		return cx0() + CW / 2f + (i - (n - 1) / 2f) * spacing;
	}

	private static float fanStep(int hands) {
		return hands > 2 ? 11 : 17;
	}

	/** Left edge of card i in a fan of count cards centred on cx. */
	private static float fanX(float cx, int i, int count, float step) {
		return cx - (CARD_W + (count - 1) * step) / 2f + i * step;
	}

	private void deal() {
		long bet = bet(1);
		if (bet == 0) {
			return;
		}
		JsonObject body = new JsonObject();
		body.addProperty("action", "start");
		body.addProperty("bet", bet);
		cards.clear();
		bj = null;
		balance -= bet;
		sendBlackjack(body, true);
	}

	private void act(String action) {
		JsonObject body = new JsonObject();
		body.addProperty("action", action);
		sendBlackjack(body, false);
	}

	private void sendBlackjack(JsonObject body, boolean fresh) {
		busy = true;
		call("/blackjack", body, r -> {
			busy = false;
			JsonObject table = Json.object(r.body(), "blackjack");
			if (table != null) {
				showBlackjack(table, fresh);
			}
			if (!r.ok()) {
				failed(r, fresh ? parse(fields[1]) : 0);
				return;
			}
			long bal = r.body().get("balance").getAsLong();
			JsonObject view = r.body().getAsJsonObject("blackjack");
			if (view != null && "done".equals(Json.string(view, "phase"))) {
				pendingBalance = bal;
				pendingBalanceAt = lastCardTime() + 0.2f;
			} else {
				balance = bal;
			}
		});
	}

	/** Lays the server's cards out on the table, animating only the new ones. */
	private void showBlackjack(JsonObject view, boolean fresh) {
		bj = view;
		int tx = cx0();
		int y = cy0();
		List<DCard> unused = new ArrayList<>(cards);
		List<DCard> next = new ArrayList<>();
		float stagger = Math.max(time, lastCardTime() - 0.35f);
		float shoeX = tx + CW - 44;
		float shoeY = y + 6;
		// dealer
		JsonArray dealer = view.getAsJsonArray("dealer");
		for (int i = 0; i < dealer.size(); i++) {
			JsonElement e = dealer.get(i);
			String code = e.isJsonNull() ? "?" : e.getAsString();
			DCard c = take(unused, null, i);
			if (c == null) {
				c = new DCard(shoeX, shoeY, stagger);
				stagger += 0.28f;
			}
			c.tx = fanX(tx + CW / 2f, i, dealer.size(), 18);
			c.ty = y + DEALER_CARDS_Y;
			boolean wasUp = c.faceUp;
			c.code = code;
			c.faceUp = !"?".equals(code);
			if (c.faceUp && !wasUp && c.placed) {
				c.flipAt = stagger;
				stagger += 0.35f;
			}
			c.owner = -1;
			c.index = i;
			next.add(c);
		}
		// player hands
		JsonArray hands = view.getAsJsonArray("hands");
		for (int hIdx = 0; hIdx < hands.size(); hIdx++) {
			JsonArray hc = hands.get(hIdx).getAsJsonObject().getAsJsonArray("cards");
			for (int i = 0; i < hc.size(); i++) {
				String code = hc.get(i).getAsString();
				DCard c = take(unused, code, -1);
				if (c == null) {
					c = new DCard(shoeX, shoeY, stagger);
					stagger += 0.28f;
				}
				c.code = code;
				c.faceUp = true;
				c.tx = fanX(handCenter(hIdx, hands.size()), i, hc.size(), fanStep(hands.size()));
				c.ty = y + PLAYER_CARDS_Y;
				c.owner = hIdx;
				c.index = i;
				next.add(c);
			}
		}
		// deal order for a fresh round: player, dealer, player, dealer
		if (fresh && next.size() == 4) {
			DCard d1 = next.get(0);
			DCard d2 = next.get(1);
			DCard p1 = next.get(2);
			DCard p2 = next.get(3);
			float t = time;
			for (DCard c : new DCard[] {p1, d1, p2, d2}) {
				c.appearAt = t;
				c.flipAt = c == d2 && !d2.faceUp ? Float.MAX_VALUE : t + 0.15f;
				t += 0.3f;
			}
			if (d2.faceUp) {
				// revealed at once (dealer blackjack or the round is over)
				d2.flipAt = t + 0.2f;
			}
		}
		cards.clear();
		cards.addAll(next);
	}

	/** Takes a card already on the table out of the pool: a player's by code, or (without one) the dealer's by index. */
	private static DCard take(List<DCard> pool, String code, int index) {
		for (DCard c : pool) {
			if (code == null ? c.owner == -1 && c.index == index : c.owner >= 0 && code.equals(c.code)) {
				pool.remove(c);
				return c;
			}
		}
		return null;
	}

	private void drawCard(GuiGraphicsExtractor g, float x, float y, float scaleX, String code) {
		float w = CARD_W;
		float h = CARD_H;
		g.pose().pushMatrix();
		g.pose().translate(x + w / 2f, y);
		g.pose().scale(Math.max(0.02f, scaleX), 1f);
		g.pose().translate(-w / 2f, 0);
		RoundRect.fill(g, 0.5f, 1.5f, w, h, 3.5f, 0x60000000);
		if (code == null) {
			drawCardBackLocal(g, w, h);
		} else {
			RoundRect.vertical(g, 0, 0, w, h, 3.5f, 0xFFFFFFFF, 0xFFEDEAE3);
			RoundRect.outline(g, 0, 0, w, h, 3.5f, 0x30000000, 0x50000000);
			String rank = code.substring(0, code.length() - 1);
			char suit = code.charAt(code.length() - 1);
			String suitGlyph = switch (suit) {
				case 'H' -> "\u2665";
				case 'D' -> "\u2666";
				case 'C' -> "\u2663";
				default -> "\u2660";
			};
			int col = suit == 'H' || suit == 'D' ? CARD_RED : 0xFF16181D;
			float rw = tw(rank, T.TITLE);
			// rank and small suit stacked in the top-left corner, big suit in the middle
			text(g, rank, 3.5f, 2.5f, col, T.TITLE);
			glyph(g, suitGlyph, 3.5f + (rw - font.width(suitGlyph) * 0.75f) / 2f, 12.5f, col, 0.75f);
			float big = 1.6f;
			glyph(g, suitGlyph, w / 2f - font.width(suitGlyph) * big / 2f + 0.5f, h / 2f - 3.5f * big + 3f, col, big);
		}
		g.pose().popMatrix();
	}

	private void drawCardBack(GuiGraphicsExtractor g, float x, float y, float s) {
		g.pose().pushMatrix();
		g.pose().translate(x, y);
		g.pose().scale(s, s);
		drawCardBackLocal(g, CARD_W, CARD_H);
		g.pose().popMatrix();
	}

	/** Card backs in the accent gradient, so the deck matches the menu. */
	private void drawCardBackLocal(GuiGraphicsExtractor g, float w, float h) {
		RoundRect.fill(g, 0, 0, w, h, 3.5f, 0xFFF7F6F2);
		RoundRect.diagonal(g, 2, 2, w - 4, h - 4, 2.5f, primary, mix(primary, 0xFF000000, 0.35f));
		for (int i = 0; i < 6; i++) {
			RoundRect.fill(g, 4, 6 + i * 5.5f, w - 8, 1, 0.5f, 0x26FFFFFF);
		}
		RoundRect.outline(g, 4, 4, w - 8, h - 8, 2, 0x90FFFFFF, 0x40FFFFFF);
	}

	// ================================================================== roulette

	private void drawRoulette(GuiGraphicsExtractor g, int x0, int y) {
		int ww = 154;
		card(g, x0, y, ww, CH);
		float cx = x0 + ww / 2f;
		float cy = y + 82;
		advanceWheel();
		drawWheel(g, cx, cy, 64);
		boolean showResult = showResult();
		if (showResult) {
			int col = rouletteNumber == 0 ? 0xFF16A34A : isRed(rouletteNumber) ? 0xFFC81E28 : 0xFF16181D;
			float pop = Math.min(1f, (time - rouletteDoneAt) / 0.3f);
			float rad = 16 * easeOutBack(pop);
			GuiDraw.circle(g, cx, cy, rad + 1.5f, 0xFFFFFFFF);
			GuiDraw.circle(g, cx, cy, rad, col);
			centered(g, String.valueOf(rouletteNumber), cx, cy - 8, 16, 0xFFFFFFFF, T.TITLE);
		}
		// result line + history under the wheel
		float resY = y + 160;
		if (showResult) {
			String res = rouletteWin > 0 ? "Won " + fmt(rouletteWin) : "No win";
			centered(g, res, cx, resY, 18, rouletteWin > 0 ? GREEN : MUTED, T.TITLE);
		} else if (rolling) {
			centered(g, "No more bets", cx, resY, 18, MUTED, T.BODY);
		} else {
			centered(g, "Place your chips", cx, resY, 18, FAINT, T.BODY);
		}
		section(g, "Last numbers", x0 + 10, y + 186, ww - 20);
		float hx = x0 + 10;
		float hy = y + 208;
		for (int i = 0; i < rouletteHistory.size(); i++) {
			String s = rouletteHistory.get(i);
			int n = Integer.parseInt(s);
			int col = n == 0 ? 0xFF16A34A : isRed(n) ? 0xFFC81E28 : 0xFF2A2F38;
			float pw = 14.5f;
			if (hx + pw > x0 + ww - 10) {
				break;
			}
			RoundRect.vertical(g, hx, hy, pw, 16, 5, mix(col, 0xFFFFFFFF, 0.12f), col);
			if (i == 0) {
				RoundRect.outline(g, hx, hy, pw, 16, 5, 0xC0FFFFFF, 0x60FFFFFF);
			}
			centered(g, s, hx + pw / 2f, hy, 16, 0xFFFFFFFF, T.SMALL);
			hx += pw + 1.5f;
		}

		// board
		int bxCard = x0 + ww + 10;
		int bwCard = CW - ww - 10;
		card(g, bxCard, y, bwCard, CH);
		float cw = 18;
		float ch = 22;
		float boardW = cw * 13 + 24;
		float bx = bxCard + (bwCard - boardW) / 2f;
		float by = y + 10;
		boolean locked = rolling || busy;
		boardCell(g, bx, by, cw, ch * 3, "0", pocketColor(0), "straight:0", locked);
		for (int c = 0; c < 12; c++) {
			for (int row = 0; row < 3; row++) {
				int num = c * 3 + (3 - row);
				boardCell(g, bx + cw + c * cw, by + row * ch, cw, ch, String.valueOf(num), pocketColor(num), "straight:" + num, locked);
			}
		}
		for (int row = 0; row < 3; row++) {
			boardCell(g, bx + cw * 13, by + row * ch, 24, ch, "2:1", 0xFF14532D, "column:" + (3 - row), locked);
		}
		for (int d = 0; d < 3; d++) {
			boardCell(g, bx + cw + d * cw * 4, by + ch * 3, cw * 4, ch, (d == 0 ? "1st" : d == 1 ? "2nd" : "3rd") + " 12", 0xFF14532D, "dozen:" + (d + 1), locked);
		}
		String[][] outs = {{"1-18", "low"}, {"Even", "even"}, {"Red", "red"}, {"Black", "black"}, {"Odd", "odd"}, {"19-36", "high"}};
		for (int o = 0; o < 6; o++) {
			int col = o == 2 ? 0xFFB91C1C : o == 3 ? 0xFF16181D : 0xFF14532D;
			boardCell(g, bx + cw + o * cw * 2, by + ch * 4, cw * 2, ch, outs[o][0], col, outs[o][1] + ":0", locked);
		}
		RoundRect.outline(g, bx, by, boardW, ch * 5, 3, 0x50FFFFFF, 0x30FFFFFF);
		// chips
		float ry = by + ch * 5 + 12;
		label(g, "Chip", bx, ry, 22, MUTED, T.SMALL);
		for (int i = 0; i < CHIPS.length; i++) {
			float x = bx + 30 + i * 30;
			boolean sel = i == chip;
			float ccy = ry + 11 + (sel ? -2 : 0);
			if (sel) {
				RoundRect.fill(g, x + 10 - 13.5f, ccy - 13.5f, 27, 27, 13.5f, primary);
			}
			drawChip(g, x + 10, ccy, 11, i, CHIPS[i], 12);
			final int idx = i;
			hit(x - 2, ry - 4, 24, 30, () -> chip = idx);
		}
		long total = sum(bets);
		float ty = ry + 30;
		label(g, "Total bet", bx, ty, 16, MUTED, T.BODY);
		label(g, fmt(total), bx + tw("Total bet", T.BODY) + 6, ty, 16, total > 0 ? primary : FAINT, T.TITLE);
		float ay = ty + 22;
		float ax = chipButton(g, bx, ay, "Clear", !locked && !bets.isEmpty(), bets::clear);
		ax = chipButton(g, ax, ay, "Rebet", !locked && !lastBets.isEmpty(), () -> {
			bets.clear();
			bets.putAll(lastBets);
		});
		ax = chipButton(g, ax, ay, "2x", !locked && !bets.isEmpty(), () -> bets.replaceAll((k, v) -> v * 2));
		button(g, ax, ay - 3, bx + boardW - ax, 30, rolling ? "Rolling..." : "Spin", !locked && !bets.isEmpty(), true, rolling ? null : "Space", this::spinRoulette);
		label(g, "Left click adds a chip, right click removes one. 1-6 picks a chip.", bx, ay + 30, 12, FAINT, T.SMALL);
	}

	/** The last roll's result is still on show. */
	private boolean showResult() {
		return !rolling && rouletteNumber >= 0 && time - rouletteDoneAt < 8f;
	}

	private void boardCell(GuiGraphicsExtractor g, float x, float y, float w, float h, String lbl, int color, String key, boolean locked) {
		boolean hot = !locked && hovered(x, y, w, h);
		int fill = hot ? mix(color, 0xFFFFFFFF, 0.2f) : color;
		if (showResult() && wins(key, rouletteNumber)) {
			fill = mix(color, primary, 0.45f + 0.25f * (float) Math.sin(time * 8f));
		}
		GuiDraw.fillGradient(g, x, y, w, h, mix(fill, 0xFFFFFFFF, 0.08f), mix(fill, 0xFF000000, 0.12f));
		GuiDraw.border(g, x, y, w, h, 0x40FFFFFF, 0.5f);
		Long amount = bets.get(key);
		if (amount != null && amount > 0) {
			int ci = 0;
			for (int i = 0; i < CHIPS.length; i++) {
				if (amount >= CHIPS[i]) {
					ci = i;
				}
			}
			drawChip(g, x + w / 2f, y + h / 2f, 7.5f, ci, amount, 10);
		} else {
			centered(g, lbl, x + w / 2f, y, h, 0xFFFFFFFF, lbl.length() > 2 ? T.SMALL : T.BODY);
		}
		hits.add(new Hit(x, y, w, h, () -> {
			if (!locked) {
				bets.merge(key, CHIPS[chip], Long::sum);
			}
		}, () -> {
			if (!locked) {
				bets.computeIfPresent(key, (k, v) -> v > CHIPS[chip] ? v - CHIPS[chip] : null);
			}
		}));
	}

	private static boolean wins(String key, int n) {
		String[] p = key.split(":");
		int v = Integer.parseInt(p[1]);
		if (p[0].equals("straight")) {
			return v == n;
		}
		return n != 0 && switch (p[0]) {
			case "red" -> isRed(n);
			case "black" -> !isRed(n);
			case "odd" -> n % 2 == 1;
			case "even" -> n % 2 == 0;
			case "low" -> n <= 18;
			case "high" -> n >= 19;
			case "dozen" -> (n - 1) / 12 + 1 == v;
			case "column" -> (n - 1) % 3 + 1 == v;
			default -> false;
		};
	}

	private void spinRoulette() {
		JsonArray arr = new JsonArray();
		for (Map.Entry<String, Long> e : bets.entrySet()) {
			String[] p = e.getKey().split(":");
			JsonObject b = new JsonObject();
			b.addProperty("type", p[0]);
			b.addProperty("value", Integer.parseInt(p[1]));
			b.addProperty("amount", e.getValue());
			arr.add(b);
		}
		long staked = sum(bets);
		if (staked > spendable()) {
			setStatus(debtMessage(), true);
			return;
		}
		JsonObject body = new JsonObject();
		body.add("bets", arr);
		busy = true;
		rolling = true;
		rouletteNumber = -1;
		rouletteWin = 0;
		planned = false;
		if (ballRadius < 0.9f) {
			// first spin: the ball starts on the rim
			ballRadius = BALL_RIM;
		}
		launchFrom = ballRadius;
		launchAt = time;
		lastBets = new LinkedHashMap<>(bets);
		balance -= staked;
		call("/roulette", body, r -> {
			busy = false;
			if (!r.ok()) {
				rolling = false;
				failed(r, staked);
				return;
			}
			pendingNumber = r.body().get("number").getAsInt();
			planRoll();
			pendingBalance = r.body().get("balance").getAsLong();
			pendingBalanceAt = rollStart + ROLL_TIME;
			rouletteWinPending = r.body().get("win").getAsLong();
		});
	}

	private int pendingNumber = -1;
	private long rouletteWinPending;

	// Roulette motion. Everything is driven by velocities that change continuously: the wheel
	// spins up, the ball is launched against it, and once the server's number is known the
	// ball's path is a cubic that starts at its current angle and speed and ends in the
	// winning pocket moving exactly with the wheel, so it never jumps or snaps.
	private static final float WHEEL_IDLE = 0.25f;
	private static final float WHEEL_SPIN = 2.6f;
	private static final float BALL_SPIN = -8.5f;
	/** From the result arriving to the wheel back at idle speed; the ball lands at LAND_TIME. */
	private static final float ROLL_TIME = 5.2f;
	private static final float LAND_TIME = 4.1f;
	private static final float BALL_RIM = 1.04f;
	private static final float BALL_POCKET = 0.74f;
	private static final float TAU = (float) (Math.PI * 2);
	private float wheelVel = WHEEL_IDLE;
	private float ballVel;
	private boolean planned;
	private float planW0;
	private float planWv0;
	private float planB0;
	private float planBv0;
	private float planB1;
	private float launchFrom = BALL_RIM;
	private float launchAt;

	private void planRoll() {
		rollStart = time;
		planned = true;
		planW0 = wheelAngle;
		planWv0 = wheelVel;
		planB0 = ballAngle;
		planBv0 = ballVel;
		// land after roughly the distance the average speed covers, on the right pocket
		float guess = planB0 + (planBv0 + wheelVelAt(LAND_TIME)) * 0.5f * LAND_TIME;
		float target = wheelAt(LAND_TIME) + pocketAngle(pendingNumber);
		// rounded towards more travel, so the ball never has to run backwards to make it
		planB1 = target + (float) Math.floor((guess - target) / TAU) * TAU;
	}

	private float wheelAt(float s) {
		float d = Math.min(s, ROLL_TIME);
		float a = (WHEEL_IDLE - planWv0) / ROLL_TIME;
		float angle = planW0 + planWv0 * d + 0.5f * a * d * d;
		return angle + Math.max(0f, s - ROLL_TIME) * WHEEL_IDLE;
	}

	private float wheelVelAt(float s) {
		return s >= ROLL_TIME ? WHEEL_IDLE : planWv0 + (WHEEL_IDLE - planWv0) * s / ROLL_TIME;
	}

	private void advanceWheel() {
		if (!rolling) {
			wheelVel += (WHEEL_IDLE - wheelVel) * Math.min(1f, dt * 3f);
			wheelAngle += dt * wheelVel;
			if (rouletteNumber >= 0) {
				ballAngle = wheelAngle + pocketAngle(rouletteNumber);
				ballVel = wheelVel;
			}
			return;
		}
		if (!planned) {
			// waiting for the server: the wheel spins up, the ball is thrown the other way and
			// climbs back up to the rim
			wheelVel += (WHEEL_SPIN - wheelVel) * Math.min(1f, dt * 2.5f);
			ballVel += (BALL_SPIN - ballVel) * Math.min(1f, dt * 4f);
			wheelAngle += dt * wheelVel;
			ballAngle += dt * ballVel;
			float up = smooth(Math.min(1f, (time - launchAt) / 0.5f));
			ballRadius = launchFrom + (BALL_RIM - launchFrom) * up;
			return;
		}
		float s = time - rollStart;
		wheelAngle = wheelAt(s);
		wheelVel = wheelVelAt(s);
		if (s < LAND_TIME) {
			float u = s / LAND_TIME;
			float u2 = u * u;
			float u3 = u2 * u;
			float m0 = planBv0 * LAND_TIME;
			float m1 = wheelVelAt(LAND_TIME) * LAND_TIME;
			ballAngle = (2 * u3 - 3 * u2 + 1) * planB0 + (u3 - 2 * u2 + u) * m0 + (-2 * u3 + 3 * u2) * planB1 + (u3 - u2) * m1;
			ballVel = ((6 * u2 - 6 * u) * planB0 + (3 * u2 - 4 * u + 1) * m0 + (-6 * u2 + 6 * u) * planB1 + (3 * u2 - 2 * u) * m1) / LAND_TIME;
			// off the rim from 55% on, easing into the pocket ring, with small bounces that die out
			float drop = Math.max(0f, (u - 0.55f) / 0.45f);
			float fall = smooth(Math.min(1f, drop * 1.35f));
			float bounce = drop > 0f ? 0.045f * (float) Math.sin(drop * Math.PI * 5f) * (1f - drop) * (1f - drop) : 0f;
			ballRadius = BALL_RIM + (BALL_POCKET - BALL_RIM) * fall + Math.abs(bounce);
		} else {
			// in the pocket: it turns with the wheel
			ballAngle = planB1 + (wheelAngle - wheelAt(LAND_TIME));
			ballVel = wheelVel;
			ballRadius = BALL_POCKET;
		}
		if (s >= ROLL_TIME) {
			rolling = false;
			planned = false;
			wheelAngle = floorModF(wheelAngle, TAU);
			rouletteNumber = pendingNumber;
			rouletteDoneAt = time;
			rouletteWin = rouletteWinPending;
			rouletteHistory.add(0, String.valueOf(rouletteNumber));
			while (rouletteHistory.size() > 9) {
				rouletteHistory.removeLast();
			}
			if (rouletteWin > 0) {
				burstCoins(cx0() + 77, cy0() + 82, rouletteWin >= 10L * Math.max(1, sum(lastBets)) ? 50 : 18);
			}
			String color = rouletteNumber == 0 ? "green" : isRed(rouletteNumber) ? "red" : "black";
			setStatus(rouletteNumber + " " + color + (rouletteWin > 0 ? ". You won " + fmt(rouletteWin) + "." : ". No win."), false);
			bets.clear();
		}
	}

	private static float smooth(float t) {
		return t * t * (3f - 2f * t);
	}

	private static float pocketAngle(int number) {
		for (int i = 0; i < WHEEL.length; i++) {
			if (WHEEL[i] == number) {
				return (float) (i * Math.PI * 2 / WHEEL.length);
			}
		}
		return 0f;
	}

	private void drawWheel(GuiGraphicsExtractor g, float cx, float cy, float r) {
		// rim
		GuiDraw.circle(g, cx, cy, r + 6, 0xFF4A2C14);
		GuiDraw.circle(g, cx, cy, r + 3, 0xFF7A4A22);
		float seg = (float) (Math.PI * 2 / WHEEL.length);
		float inner = r * 0.55f;
		int bands = 6;
		for (int i = 0; i < WHEEL.length; i++) {
			int col = pocketColor(WHEEL[i]);
			float a = wheelAngle + i * seg - (float) Math.PI / 2f;
			for (int b = 0; b < bands; b++) {
				float r0 = inner + (r - inner) * b / bands;
				float r1 = inner + (r - inner) * (b + 1) / bands;
				float width = r1 * seg * 1.08f;
				GuiDraw.stroke(g, cx + (float) Math.cos(a) * r0, cy + (float) Math.sin(a) * r0, cx + (float) Math.cos(a) * r1, cy + (float) Math.sin(a) * r1, width, col);
			}
		}
		// pocket dividers and numbers
		for (int i = 0; i < WHEEL.length; i++) {
			float a = wheelAngle + (i + 0.5f) * seg - (float) Math.PI / 2f;
			GuiDraw.stroke(g, cx + (float) Math.cos(a) * inner, cy + (float) Math.sin(a) * inner, cx + (float) Math.cos(a) * r, cy + (float) Math.sin(a) * r, 0.6f, 0x90D4AF37);
			float na = wheelAngle + i * seg - (float) Math.PI / 2f;
			String s = String.valueOf(WHEEL[i]);
			g.pose().pushMatrix();
			g.pose().translate(cx + (float) Math.cos(na) * (r - 7), cy + (float) Math.sin(na) * (r - 7));
			g.pose().rotate(na + (float) Math.PI / 2f);
			text(g, s, -tw(s, T.SMALL) / 2f, -4f, 0xFFFFFFFF, T.SMALL);
			g.pose().popMatrix();
		}
		// cone
		GuiDraw.circle(g, cx, cy, inner, 0xFF5A3418);
		GuiDraw.circle(g, cx, cy, inner * 0.72f, 0xFF7A4A22);
		for (int k = 0; k < 4; k++) {
			float a = wheelAngle + k * (float) Math.PI / 2f;
			GuiDraw.stroke(g, cx, cy, cx + (float) Math.cos(a) * inner * 0.7f, cy + (float) Math.sin(a) * inner * 0.7f, 2.4f, 0xFFD4AF37);
		}
		GuiDraw.circle(g, cx, cy, 4, 0xFFD4AF37);
		// ball
		if (rolling || rouletteNumber >= 0) {
			float ba = ballAngle - (float) Math.PI / 2f;
			float rad = r * ballRadius;
			GuiDraw.circle(g, cx + (float) Math.cos(ba) * rad, cy + (float) Math.sin(ba) * rad, 3.2f, 0xFFFFFFFF);
			GuiDraw.circle(g, cx + (float) Math.cos(ba) * rad - 0.8f, cy + (float) Math.sin(ba) * rad - 0.8f, 1.2f, 0xFFFFFFFF);
		}
	}

	// ================================================================== send

	private void drawSend(GuiGraphicsExtractor g, int x0, int y) {
		int cw = (CW - 10) / 2;
		card(g, x0, y, cw, CH);
		float x = x0 + 14;
		float w = cw - 28;
		label(g, "Send chips", x, y + 10, 16, TEXT, T.TITLE);
		caption(g, "Player", x, y + 32);
		field(g, 2, x, y + 45, w, "Minecraft name");
		caption(g, "Amount", x, y + 76);
		field(g, 3, x, y + 89, w, "0");
		button(g, x, y + 122, w, 28, "Send", canSend(), true, null, this::sendChips);
		caption(g, fitText("Arrives right away. New players start with 1,000.", w, T.SMALL), x, y + 154);
		section(g, "Inbox", x, y + 172, w);
		if (inbox.isEmpty()) {
			label(g, "Nothing yet", x, y + 192, 12, FAINT, T.BODY);
		}
		for (int i = 0; i < Math.min(4, inbox.size()); i++) {
			label(g, fitText(inbox.get(i), w, T.BODY), x, y + 192 + i * 12, 12, TEXT, T.BODY);
		}

		int lx = x0 + cw + 10;
		card(g, lx, y, cw, CH);
		label(g, "Leaderboard", lx + 14, y + 10, 16, TEXT, T.TITLE);
		float rw = tw("Refresh", T.BODY) + 20;
		chipButton(g, lx + cw - 12 - rw, y + 6, "Refresh", !busy, this::refreshTop);
		float rowH = 19;
		for (int i = 0; i < top10.size(); i++) {
			String[] row = top10.get(i);
			float ry = y + 36 + i * (rowH + 1);
			boolean me = row[0].equalsIgnoreCase(name);
			if (me) {
				RoundRect.horizontal(g, lx + 8, ry, cw - 16, rowH, rowH / 2f, withAlpha(primary, 0x40), withAlpha(primary, 0x14));
			} else if ((i & 1) == 0) {
				RoundRect.fill(g, lx + 8, ry, cw - 16, rowH, rowH / 2f, withAlpha(TEXT, 0x06));
			}
			int medal = i == 0 ? GOLD : i == 1 ? 0xFFC9D1DB : i == 2 ? 0xFFD08A4A : 0;
			float mcx = lx + 20;
			if (medal != 0) {
				RoundRect.vertical(g, mcx - 7, ry + rowH / 2f - 7, 14, 14, 7, mix(medal, 0xFFFFFFFF, 0.25f), mix(medal, 0xFF000000, 0.15f));
			}
			centered(g, String.valueOf(i + 1), mcx, ry, rowH, medal != 0 ? 0xFF15110A : MUTED, T.SMALL);
			label(g, fitText(row[0], cw - 100, T.BODY), lx + 34, ry, rowH, me ? primary : TEXT, T.BODY);
			label(g, row[1], lx + cw - 16 - tw(row[1], T.BODY), ry, rowH, me ? primary : MUTED, T.BODY);
		}
		if (top10.isEmpty()) {
			label(g, "Loading...", lx + 14, y + 36, 16, FAINT, T.BODY);
		}
	}

	private boolean canSend() {
		return !busy && !fields[2].isBlank() && parse(fields[3]) > 0;
	}

	private void sendChips() {
		long amount = parse(fields[3]);
		JsonObject body = new JsonObject();
		body.addProperty("to", fields[2].trim());
		body.addProperty("amount", amount);
		busy = true;
		call("/send", body, r -> {
			busy = false;
			if (!r.ok()) {
				failed(r, 0);
				return;
			}
			applyAccount(r.body(), false);
			setStatus("Sent " + fmt(amount) + " chips to " + Json.string(r.body(), "to") + ".", false);
			fields[3] = "";
			refreshTop();
		});
	}

	private void refreshTop() {
		call("/top", new JsonObject(), r -> {
			if (!r.ok()) {
				return;
			}
			top10.clear();
			for (JsonElement e : r.body().getAsJsonArray("top")) {
				JsonObject o = e.getAsJsonObject();
				top10.add(new String[] {Json.string(o, "name"), fmt(o.get("balance").getAsLong())});
			}
			applyAccount(r.body(), false);
		});
	}

	// ================================================================== shared widgets

	/** Small muted text over a field or list. */
	private void caption(GuiGraphicsExtractor g, String s, float x, float y) {
		label(g, s, x, y, 12, MUTED, T.SMALL);
	}

	/** A dividing line with the caption of what follows under it. */
	private void section(GuiGraphicsExtractor g, String s, float x, float y, float w) {
		RoundRect.fill(g, x, y, w, 1, 0.5f, withAlpha(TEXT, 0x16));
		caption(g, s, x, y + 6);
	}

	private static final String[] QUICK = {"1/2", "2x", "+100", "Max"};

	/** Bet field with the quick buttons in a row under it. */
	private void betField(GuiGraphicsExtractor g, int idx, float x, float y, float w) {
		field(g, idx, x, y, w, "Bet");
		float bw = (w - 3 * 5) / 4f;
		for (int i = 0; i < QUICK.length; i++) {
			quickButton(g, idx, i, x + i * (bw + 5), y + 30, bw, 20);
		}
	}

	private void quickButton(GuiGraphicsExtractor g, int idx, int k, float x, float y, float w, float h) {
		boolean hot = hovered(x, y, w, h);
		box(g, x, y, w, h, hot ? PICKED : RAISED, hot ? LINE_HOT : LINE);
		centered(g, QUICK[k], x + w / 2f, y, h, hot ? TEXT : MUTED, T.BODY);
		hit(x, y, w, h, () -> {
			long v = parse(fields[idx]);
			long max = Math.max(1, spendable());
			v = switch (k) {
				case 0 -> Math.max(1, v / 2);
				case 1 -> Math.min(max, Math.max(1, v * 2));
				case 2 -> Math.min(max, v + 100);
				default -> max;
			};
			fields[idx] = String.valueOf(v);
		});
	}

	private void field(GuiGraphicsExtractor g, int idx, float x, float y, float w, String placeholder) {
		float h = 24;
		boolean focused = focus == idx;
		boolean hot = hovered(x, y, w, h);
		SignatureLook.field(g, x, y, w, h, hot, focused);
		String value = fields[idx];
		boolean empty = value.isEmpty();
		String shown = empty ? placeholder : (idx == 2 ? value : sum(value) ? value + " = " + grouped(value) : grouped(value));
		label(g, shown, x + 10, y, h, empty ? FAINT : TEXT, T.BODY);
		if (focused && (int) (time * 2) % 2 == 0) {
			float cxp = x + 10 + (empty ? 0 : tw(idx != 2 && sum(value) ? value : shown, T.BODY)) + 1;
			RoundRect.fill(g, cxp, y + 6, 1, 12, 0.5f, primary);
		}
		hit(x, y, w, h, () -> focus = idx);
	}

	/**
	 * Material button: primary is the accent gradient with on-primary text, secondary a tonal
	 * surface. A key hint sits in its own small chip after the label.
	 */
	private void button(GuiGraphicsExtractor g, float x, float y, float w, float h, String lbl, boolean on, boolean primaryStyle, String hint, Runnable action) {
		boolean hot = on && hovered(x, y, w, h);
		int tc = on ? TEXT : FAINT;
		box(g, x, y, w, h, !on ? BG : hot ? PICKED : RAISED, on && primaryStyle ? primary : hot ? LINE_HOT : LINE);
		T fontSize = h >= 28 ? T.TITLE : T.BODY;
		float labelW = tw(lbl, fontSize);
		if (hint != null && on) {
			float hh = 13;
			float hw = Math.max(hh, tw(hint, T.SMALL) + 8);
			float total = labelW + 6 + hw;
			float sx = x + (w - total) / 2f;
			label(g, lbl, sx, y, h, tc, fontSize);
			float hx = sx + labelW + 6;
			float hy = y + (h - hh) / 2f;
			RoundRect.fill(g, hx, hy, hw, hh, 2, PICKED);
			centered(g, hint, hx + hw / 2f, hy, hh, MUTED, T.SMALL);
		} else {
			centered(g, lbl, x + w / 2f, y, h, tc, fontSize);
		}
		if (on) {
			hit(x, y, w, h, action);
		}
	}

	/** A small tonal pill button sized to its label. Returns the x after it (with a gap). */
	private float chipButton(GuiGraphicsExtractor g, float x, float y, String lbl, boolean on, Runnable action) {
		float w = tw(lbl, T.BODY) + 20;
		button(g, x, y, w, 24, lbl, on, false, null, action);
		return x + w + 6;
	}

	/** A chip of the kind {@code index} with an amount on it, written in a line {@code textH} high. */
	private void drawChip(GuiGraphicsExtractor g, float cx, float cy, float r, int index, long amount, float textH) {
		int color = CHIP_COLORS[index];
		GuiDraw.circle(g, cx, cy + 1, r, 0x70000000);
		GuiDraw.circle(g, cx, cy, r, color);
		GuiDraw.circle(g, cx, cy, r * 0.72f, mix(color, 0xFFFFFFFF, 0.25f));
		GuiDraw.circle(g, cx, cy, r * 0.58f, color);
		for (int k = 0; k < 4; k++) {
			float a = k * (float) Math.PI / 2f + 0.4f;
			GuiDraw.circle(g, cx + (float) Math.cos(a) * r * 0.86f, cy + (float) Math.sin(a) * r * 0.86f, r * 0.13f, 0xE0FFFFFF);
		}
		centered(g, shortAmount(amount), cx, cy - textH / 2f, textH, index == 0 || index == 4 ? 0xFF111111 : 0xFFFFFFFF, T.SMALL);
	}

	private void drawChevron(GuiGraphicsExtractor g, float x, float y, int color, boolean right) {
		for (int i = 0; i < 4; i++) {
			float off = right ? i : -i;
			GuiDraw.fill(g, x + off - (right ? 0 : 1), y - 4 + i, 1, 8 - i * 2, color);
		}
	}

	// ---- coins burst
	private void burstCoins(float x, float y, int count) {
		for (int i = 0; i < count; i++) {
			double a = Math.random() * Math.PI * 2;
			double s = 40 + Math.random() * 120;
			coins.add(new float[] {x, y, (float) (Math.cos(a) * s), (float) (Math.sin(a) * s - 90), 1.6f + (float) Math.random() * 0.8f, (float) Math.random() * 6f});
		}
	}

	private void updateCoins(GuiGraphicsExtractor g) {
		for (int i = coins.size() - 1; i >= 0; i--) {
			float[] c = coins.get(i);
			c[0] += c[2] * dt;
			c[1] += c[3] * dt;
			c[3] += 260 * dt;
			c[4] -= dt;
			c[5] += dt * 10f;
			if (c[4] <= 0) {
				coins.remove(i);
				continue;
			}
			float a = Math.min(1f, c[4]);
			float wobble = Math.max(0.3f, Math.abs((float) Math.cos(c[5])));
			GuiDraw.circle(g, c[0], c[1], 3.2f * wobble, fade(GOLD, a));
			GuiDraw.circle(g, c[0], c[1], 2f * wobble, fade(0xFFFFE9A8, a));
		}
	}

	// ================================================================== input

	private record Hit(float x, float y, float w, float h, Runnable left, Runnable right) {
	}

	private void hit(float x, float y, float w, float h, Runnable action) {
		hits.add(new Hit(x, y, w, h, action, null));
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubled) {
		double mx = event.x() / ui;
		double my = event.y() / ui;
		focus = -1;
		for (int i = hits.size() - 1; i >= 0; i--) {
			Hit h = hits.get(i);
			if (mx >= h.x && mx < h.x + h.w && my >= h.y && my < h.y + h.h) {
				Runnable r = MouseButtons.right(event) ? h.right : h.left;
				if (r != null) {
					r.run();
					return true;
				}
			}
		}
		return super.mouseClicked(event, doubled);
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		int key = event.key();
		if (focus >= 0) {
			// Casino fields type at the end (amounts show grouped): no caret to move.
			if (key == InputConstants.KEY_LEFT || key == InputConstants.KEY_RIGHT || key == InputConstants.KEY_HOME || key == InputConstants.KEY_END) {
				return true;
			}
			if (TextKeys.key(event, field(focus))) {
				return true;
			}
			if (key == InputConstants.KEY_RETURN || key == InputConstants.KEY_NUMPADENTER) {
				int f = focus;
				focus = -1;
				if (f == 0 && !spinning && !busy) {
					spin();
				} else if (f == 1 && !busy) {
					deal();
				} else if (f >= 2 && canSend()) {
					sendChips();
				}
				return true;
			}
			if (key == InputConstants.KEY_ESCAPE) {
				focus = -1;
				return true;
			}
		} else if (shortcut(key)) {
			return true;
		}
		return super.keyPressed(event);
	}

	/** Keyboard play: Space spins or deals, H/S/D/P in blackjack, Y/N for insurance, 1-6 picks a chip. */
	private boolean shortcut(int key) {
		if (busy) {
			return false;
		}
		String phase = Json.string(bj, "phase");
		boolean animating = time < lastCardTime() + 0.1f;
		if (key == InputConstants.KEY_SPACE) {
			if (tab == 0 && !spinning && spendable() > 0) {
				spin();
				return true;
			}
			if (tab == 1 && !animating && (bj == null || phase.equals("done")) && spendable() > 0) {
				deal();
				return true;
			}
			if (tab == 2 && !rolling && !bets.isEmpty()) {
				spinRoulette();
				return true;
			}
			return false;
		}
		if (tab == 1 && !animating) {
			if (phase.equals("player")) {
				switch (key) {
					case InputConstants.KEY_H -> act("hit");
					case InputConstants.KEY_S -> act("stand");
					case InputConstants.KEY_D -> {
						if (can("Double")) {
							act("double");
						}
					}
					case InputConstants.KEY_P -> {
						if (can("Split")) {
							act("split");
						}
					}
					default -> {
						return false;
					}
				}
				return true;
			}
			if (phase.equals("insurance") && (key == InputConstants.KEY_Y || key == InputConstants.KEY_N)) {
				act(key == InputConstants.KEY_Y ? "insurance" : "noinsurance");
				return true;
			}
		}
		if (tab == 2 && !rolling && key >= InputConstants.KEY_1 && key <= InputConstants.KEY_6) {
			chip = key - InputConstants.KEY_1;
			return true;
		}
		return false;
	}

	@Override
	public boolean charTyped(CharacterEvent event) {
		if (focus < 0) {
			return super.charTyped(event);
		}
		if (TextKeys.takeSelection(field(focus).key())) {
			fields[focus] = "";
		}
		String s = event.codepointAsString();
		String v = fields[focus];
		if (focus == 2) {
			if (s.matches("[A-Za-z0-9_]") && v.length() < 16) {
				fields[focus] = v + s;
			}
		} else if (s.matches("[0-9]") && v.length() < (sum(v) ? 24 : 12)) {
			fields[focus] = (v.equals("0") ? "" : v) + s;
		} else if (s.equalsIgnoreCase("k") && !v.isEmpty() && Character.isDigit(v.charAt(v.length() - 1)) && v.length() < (sum(v) ? 21 : 9)) {
			fields[focus] = v + "000";
		} else if (s.matches("[-+*/().xX]") && v.length() < 24) {
			fields[focus] = (v.equals("0") ? "" : v) + s;
		}
		return true;
	}

	/** Field {@code index} for the shared text keys: names take [A-Za-z0-9_], amounts take digits. */
	private TextKeys.Field field(int index) {
		boolean name = index == 2;
		return new TextKeys.Field(
			"casino-" + index,
			() -> fields[index],
			v -> fields[index] = v,
			name ? 16 : 12,
			raw -> TextKeys.singleLine(raw).replaceAll(name ? "[^A-Za-z0-9_]" : "[^0-9]", "")
		);
	}

	// ================================================================== account

	/** Asks the server, then hands the answer to the screen on the render thread. */
	private static void call(String path, JsonObject body, Consumer<CasinoApi.Result> then) {
		CasinoApi.call(path, body).thenAccept(r -> Minecraft.getInstance().execute(() -> then.accept(r)));
	}

	private void applyAccount(JsonObject body, boolean first) {
		if (body == null) {
			return;
		}
		if (body.has("minBalance") && body.get("minBalance").isJsonPrimitive()) {
			minBalance = body.get("minBalance").getAsLong();
		}
		if (body.has("balance") && body.get("balance").isJsonPrimitive()) {
			balance = body.get("balance").getAsLong();
			pendingBalance = UNKNOWN;
			if (first) {
				shownBalance = balance;
			}
		}
		JsonArray news = Json.array(body, "inbox");
		if (news != null) {
			for (JsonElement e : news) {
				String t = Json.string(e.getAsJsonObject(), "text");
				inbox.add(0, t);
				Minecraft client = Minecraft.getInstance();
				if (client.player != null) {
					client.player.sendSystemMessage(Chat.line("Casino", "§e" + t));
				}
			}
		}
		JsonObject open = Json.object(body, "blackjack");
		if (open != null && bj == null) {
			// a hand left open last time
			showBlackjack(open, false);
		}
	}

	private void setStatus(String text, boolean bad) {
		status = text == null ? "" : text;
		statusBad = bad;
		statusAt = time;
	}

	// ================================================================== helpers

	private int cx0() {
		return left + 14;
	}

	private int cy0() {
		return top + 46;
	}

	private static Component comp(String s, T t) {
		return switch (t) {
			case SMALL -> MenuFont.shadowSmall(s);
			case BODY -> MenuFont.shadow(s);
			case TITLE -> MenuFont.shadowTitle(s);
		};
	}

	/**
	 * How far below the draw position the middle of a capital letter sits, per font: the
	 * baseline (7 + the font's shift) minus half the cap height (Google Sans Flex caps are
	 * 0.716 em). Centring on this instead of the vanilla 9px line box keeps every size
	 * optically centred in its pill.
	 */
	private static final float[] CAP_MID = {7.25f - 0.358f * 5.5f, 6.75f - 0.358f * 6.5f, 6.0f - 0.358f * 8.0f};

	/** Text in the Hyprland click GUI's fonts (small, body, title), drawn at their native size. */
	private void text(GuiGraphicsExtractor g, String s, float x, float y, int color, T t) {
		text(g, s, x, y, color, t, 1f);
	}

	private void text(GuiGraphicsExtractor g, String s, float x, float y, int color, T t, float scale) {
		if (((color >>> 24) & 0xFF) < 6) {
			return;
		}
		// Snap to whole screen pixels (not whole GUI units), so half-unit centring isn't lost.
		g.pose().pushMatrix();
		g.pose().translate(snap(x), snap(y));
		GuiDraw.text(g, font, comp(s, t), 0, 0, scale, color, false);
		g.pose().popMatrix();
	}

	private float snap(float v) {
		return Math.round(v * pixel) / pixel;
	}

	private float tw(String s, T t) {
		return font.width(comp(s, t));
	}

	/** Left-aligned, optically centred on the box's middle. */
	private void label(GuiGraphicsExtractor g, String s, float x, float boxY, float boxH, int color, T t) {
		text(g, s, x, boxY + boxH / 2f - CAP_MID[t.ordinal()], color, t);
	}

	/** Centred in a box. */
	private void centered(GuiGraphicsExtractor g, String s, float cx, float boxY, float boxH, int color, T t) {
		label(g, s, cx - tw(s, t) / 2f, boxY, boxH, color, t);
	}

	/** A Material icon (the click GUI's icon font), centred on the box's middle. */
	private void icon(GuiGraphicsExtractor g, String code, float x, float boxY, float boxH, int color) {
		g.pose().pushMatrix();
		g.pose().translate(snap(x), snap(boxY + (boxH - 9f) / 2f));
		GuiDraw.text(g, font, Component.literal(code).withStyle(MenuFont.ICON), 0, 0, color, false);
		g.pose().popMatrix();
	}

	private String fitText(String s, float max, T t) {
		if (tw(s, t) <= max) {
			return s;
		}
		String out = s;
		while (out.length() > 1 && tw(out + "...", t) > max) {
			out = out.substring(0, out.length() - 1);
		}
		return out + "...";
	}

	/** Minecraft's font, for card suits and the slot 7 (the menu font has no such glyphs). */
	private void glyph(GuiGraphicsExtractor g, String s, float x, float y, int color, float scale) {
		GuiDraw.text(g, font, s, x, y, scale, color, false);
	}

	private boolean hovered(float x, float y, float w, float h) {
		return mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + h;
	}

	private static boolean isRed(int n) {
		for (int r : RED_NUMBERS) {
			if (r == n) {
				return true;
			}
		}
		return false;
	}

	/** A number's colour on the wheel and the board. */
	private static int pocketColor(int n) {
		return n == 0 ? 0xFF15803D : isRed(n) ? 0xFFB91C1C : 0xFF16181D;
	}

	/** Whether an amount is typed as a sum, like 5*64. */
	private static boolean sum(String s) {
		return !s.isBlank() && !s.trim().chars().allMatch(Character::isDigit);
	}

	private static long parse(String s) {
		try {
			return s == null || s.isBlank() ? 0 : sum(s) ? Math.max(0, MathText.whole(s, false, 0)) : Long.parseLong(s.trim());
		} catch (NumberFormatException e) {
			return 0;
		}
	}

	private static long sum(Map<String, Long> m) {
		long t = 0;
		for (long v : m.values()) {
			t += v;
		}
		return t;
	}

	/** Chips that can still be bet: the balance down to {@link #minBalance}. */
	private long spendable() {
		return balance == UNKNOWN ? 0 : balance - minBalance;
	}

	private String debtMessage() {
		return balance <= minBalance
			? "You're at the " + fmt(minBalance) + " chip limit."
			: "That bet goes below " + fmt(minBalance) + " chips.";
	}

	private static String fmt(long v) {
		return String.format(Locale.US, "%,d", v);
	}

	private static String grouped(String digits) {
		return fmt(parse(digits));
	}

	private static String shortAmount(long v) {
		if (v >= 1_000_000) {
			return (v % 1_000_000 == 0 ? String.valueOf(v / 1_000_000) : String.format(Locale.US, "%.1f", v / 1e6)) + "M";
		}
		if (v >= 1_000) {
			return (v % 1_000 == 0 ? String.valueOf(v / 1_000) : String.format(Locale.US, "%.1f", v / 1e3)) + "K";
		}
		return String.valueOf(v);
	}

	private static String untilNextDaily(JsonObject body) {
		if (!body.has("nextDaily")) {
			return "tomorrow";
		}
		long ms = body.get("nextDaily").getAsLong() - System.currentTimeMillis();
		if (ms <= 0) {
			return "now";
		}
		long h = ms / 3_600_000L;
		long m = (ms / 60_000L) % 60;
		return "in " + (h > 0 ? h + "h " : "") + m + "m";
	}

	private static float easeOutBack(float t) {
		float c1 = 1.20158f;
		float c3 = c1 + 1f;
		return 1f + c3 * (float) Math.pow(t - 1f, 3) + c1 * (float) Math.pow(t - 1f, 2);
	}

	private static float floorModF(float a, float m) {
		float r = a % m;
		return r < 0 ? r + m : r;
	}
}
