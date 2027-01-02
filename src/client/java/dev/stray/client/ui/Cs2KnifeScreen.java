package dev.stray.client.ui;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.NativeImage;
import dev.stray.Stray;
import dev.stray.client.combat.OdinClicks;
import dev.stray.client.config.StrayConfig;
import dev.stray.client.cs2.Cs2Knives;
import dev.stray.client.cs2.Cs2Library;
import dev.stray.client.cs2.GripDefaults;
import dev.stray.client.cs2.render.SoftwareRender;
import dev.stray.client.cs2.s2.S2Model;
import dev.stray.client.cs2.skin.Composer;
import dev.stray.client.cs2.skin.KnifeMaterial;
import dev.stray.client.cs2.skin.PaintKit;
import dev.stray.client.cs2.skin.Tex;
import dev.stray.client.input.MouseButtons;
import dev.stray.client.render.GuiDraw;
import dev.stray.client.util.MathText;
import dev.stray.client.util.Utils;
import dev.stray.client.visual.WorldTint;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Picks the CS2 knife and finish. Three columns: knives (with search), finishes or grip
 * sliders (tabs), and a live preview with seed, float and options. Selections, tabs, switches
 * and the preview ease into place; finish tiles fade in when the knife changes.
 */
public final class Cs2KnifeScreen extends Screen implements ScaledScreen {
	private static final int MAX_W = 548;
	private static final int MAX_H = 332;
	private static final int PAD = 12;
	private static final int LIST_W = 126;
	private static final int SIDE_W = 196;
	private static final int GAP = 10;
	private static final int ROW_H = 16;
	private static final int TILE_W = 76;
	private static final int TILE_H = 70;
	private static final int TILE_GAP = 6;
	private static final int PREVIEW_H = 128;
	private static final int HEADER_H = 40;
	private static final String[] TABS = {"Finishes", "Grip", "View", "Blade"};
	private static final String[] STYLES = {"smoke", "stars", "portal", "galaxy"};
	private static final String[] STYLE_LABELS = {"Smoke", "Stars", "Portal", "Galaxy"};
	private static final int[] SWATCHES = {0xB46CFF, 0x4FD6EA, 0xFF4F8B, 0xFF9F1C, 0xFFD23F, 0x3DDC84, 0x4F7CFF, 0xF2F4F7};
	private static final int SWATCH = 16;
	private static final String[] APPLY = {"swords", "held", "empty"};
	private static final String[] APPLY_LABELS = {"Swords", "Any item", "Empty hand"};
	private static final String[] GRIP_NAMES = {"Edge / spine", "Sideways", "Along handle", "Pitch", "Yaw", "Roll", "Size"};
	private static final float[][] GRIP_RANGES = {{-6f, 6f}, {-6f, 6f}, {-6f, 6f}, {-180f, 180f}, {-180f, 180f}, {-180f, 180f}, {0.4f, 2.0f}};
	private static final Identifier[] PREVIEW = {Stray.id("cs2/preview_a"), Stray.id("cs2/preview_b")};

	private static final ExecutorService WORKER = Executors.newFixedThreadPool(2, r -> {
		Thread t = new Thread(r, "Stray CS2 preview");
		t.setDaemon(true);
		t.setPriority(Thread.MIN_PRIORITY);
		return t;
	});

	private final Screen parent;
	private int W;
	private int H;
	private int left;
	private int top;
	private int bodyY;
	/** Under the search field: the knife list and the middle column's panels. */
	private int panelTop;
	private int gridTop;
	private int listH;
	private int gridH;
	private int listX;
	private int midX;
	private int midW;
	private int sideX;
	private int seedY;
	private int floatY;
	private int applyY;
	private int switchY;
	private int columns;
	private int tileW;
	/** The Blade tab from top to bottom: styles, swatches, hue bar, colour square, sliders. */
	private int bladeStyleY;
	private int swatchY;
	private float swatchStep;
	private int hueY;
	private int squareY;
	private int bladeSliderY;
	private EditBox knifeSearch;
	private EditBox finishSearch;
	private EditBox seedBox;
	private int tab;

	// scrolling (target + eased)
	private float knifeScroll;
	private float knifeScrollT;
	private float finishScroll;
	private float finishScrollT;

	// animation state
	private long opened;
	private long lastFrame;
	private float dt;
	private float selY = -1f;
	private float tabT;
	private float applyT = -1f;
	private float bladeT;
	private float styleT = -1f;
	private float animT;
	private float perSwordT;
	private long tilesShown;
	private final Map<String, Float> hover = new HashMap<>();

	// dragging
	/** 0 to 6 grip sliders, 10 float, 20 to 23 blade hue, strength, detail and colour square, 30 to 32 view offset. */
	private int dragging = -1;
	private boolean bindListen;

	// previews
	private final Map<String, Identifier> tiles = new ConcurrentHashMap<>();
	private final Map<String, NativeImage> tileImages = new ConcurrentHashMap<>();
	private final Set<String> tileRequested = ConcurrentHashMap.newKeySet();
	private String previewKey;
	private volatile int[] previewPixels;
	private volatile String previewReadyKey;
	private int previewSlot = -1;
	private boolean previewHasOld;
	private long previewSwap;
	private long previewDue;

	public Cs2KnifeScreen(Screen parent) {
		super(Component.literal("CS2 knife"));
		this.parent = parent;
	}

	// ---------------------------------------------------------------- setup

	@Override
	protected void init() {
		layout();
		if (opened == 0) {
			opened = System.currentTimeMillis();
			tilesShown = opened;
		}
		StrayConfig c = StrayConfig.get();
		String knifeQuery = knifeSearch == null ? "" : knifeSearch.getValue();
		String finishQuery = finishSearch == null ? "" : finishSearch.getValue();
		knifeSearch = box(listX + 18, bodyY + 5, LIST_W - 22, "Search knives", knifeQuery);
		knifeSearch.setResponder(v -> knifeScroll = 0f);
		finishSearch = box(midX + 18, panelTop + 5, midW - 22, "Search finishes", finishQuery);
		finishSearch.setResponder(v -> {
			finishScroll = 0f;
			tilesShown = System.currentTimeMillis();
		});
		finishSearch.visible = tab == 0;
		seedBox = box(sideX + 34, seedY + 5, 50, "0-1000", String.valueOf(c.cs2Seed));
		seedBox.setResponder(v -> {
			try {
				c.cs2Seed = v.isEmpty() ? 0 : (int) Math.max(0, Math.min(1000, MathText.whole(v, false, c.cs2Seed)));
			} catch (NumberFormatException ignored) {
			}
			schedulePreview();
		});
		schedulePreview();
	}

	private EditBox box(int x, int y, int w, String hint, String value) {
		EditBox box = new EditBox(font, x, y, w, 10, Component.literal(hint));
		box.setBordered(false);
		box.setMaxLength(64);
		box.setHint(Component.literal(hint).withColor(Theme.MUTED));
		box.setTextColor(Theme.TEXT);
		box.setValue(value);
		addRenderableWidget(box);
		return box;
	}

	// ---------------------------------------------------------------- style

	private static final float CR = SignatureLook.CONTROL_R;

	/** A box in the main menu's look: fill and a hairline. */
	private static void box(GuiGraphicsExtractor g, float x, float y, float w, float h, int fill, int edge, float alpha) {
		float[] b = GuiDraw.snap(g, x, y, w, h);
		GuiDraw.roundedFine(g, b[0], b[1], b[2], b[3], CR, Anim.fade(fill, alpha));
		GuiDraw.hairline(g, b[0], b[1], b[2], b[3], CR, Anim.fade(edge, alpha));
	}

	private void text(GuiGraphicsExtractor g, String s, float x, float y, int color) {
		GuiDraw.menu(g, font, s, x, y, color);
	}

	private void small(GuiGraphicsExtractor g, String s, float x, float y, int color) {
		GuiDraw.small(g, font, s, x, y, color);
	}

	/** Text top that centers a line in a box (all menu fonts are tuned to a 9px line box). */
	private static float mid(float boxY, float boxH) {
		return Math.round(GuiDraw.middle(boxY, boxH));
	}

	private int textW(String s) {
		return GuiDraw.menuWidth(font, s);
	}

	private int smallW(String s) {
		return GuiDraw.smallWidth(font, s);
	}

	private String fit(String s, float max, boolean small) {
		if ((small ? smallW(s) : textW(s)) <= max) {
			return s;
		}
		String out = s;
		while (out.length() > 1 && (small ? smallW(out + "…") : textW(out + "…")) > max) {
			out = out.substring(0, out.length() - 1);
		}
		return out + "…";
	}

	// ---------------------------------------------------------------- layout

	/** Where the columns, their parts and the finish tiles go, for this window size. */
	private void layout() {
		W = Math.min(MAX_W, width - 16);
		H = Math.min(MAX_H, height - 16);
		left = (width - W) / 2;
		top = (height - H) / 2;
		bodyY = top + HEADER_H;
		panelTop = bodyY + 24;
		gridTop = bodyY + 48;
		listH = top + H - PAD - panelTop;
		gridH = top + H - PAD - gridTop;
		listX = left + PAD;
		midX = listX + LIST_W + GAP;
		sideX = left + W - PAD - SIDE_W;
		midW = sideX - GAP - midX;
		seedY = bodyY + PREVIEW_H + 34;
		floatY = seedY + 24;
		applyY = floatY + 30;
		switchY = applyY + 26;
		columns = Math.max(1, (midW + TILE_GAP) / (TILE_W + TILE_GAP));
		tileW = (midW - (columns - 1) * TILE_GAP) / columns;
		bladeStyleY = panelTop + 50;
		swatchY = bladeStyleY + 42;
		swatchStep = SWATCH + (midW - SWATCHES.length * SWATCH) / (float) (SWATCHES.length - 1);
		hueY = swatchY + SWATCH + 8;
		squareY = hueY + 14;
		bladeSliderY = squareY + SV_H + 8;
	}

	// ---------------------------------------------------------------- data

	private static String query(EditBox search) {
		return search == null ? "" : search.getValue().trim().toLowerCase(Locale.ROOT);
	}

	private List<Cs2Library.Knife> knives(Cs2Library lib) {
		String q = query(knifeSearch);
		List<Cs2Library.Knife> out = new ArrayList<>();
		for (Cs2Library.Knife k : lib.knives().values()) {
			if (q.isEmpty() || k.name().toLowerCase(Locale.ROOT).contains(q)) {
				out.add(k);
			}
		}
		return out;
	}

	/** Finishes for the selected knife, "Vanilla" first. */
	private List<Cs2Library.Finish> finishes(Cs2Library lib) {
		Cs2Library.Knife k = lib.knives().get(StrayConfig.get().cs2Knife);
		List<Cs2Library.Finish> out = new ArrayList<>();
		if (k == null) {
			return out;
		}
		String q = query(finishSearch);
		if (q.isEmpty() || "vanilla".contains(q)) {
			out.add(new Cs2Library.Finish("", "Vanilla"));
		}
		for (Cs2Library.Finish f : k.finishes()) {
			if (!f.kit().isEmpty() && (q.isEmpty() || f.name().toLowerCase(Locale.ROOT).contains(q))) {
				out.add(f);
			}
		}
		return out;
	}

	private String finishName(Cs2Library lib) {
		StrayConfig c = StrayConfig.get();
		Cs2Library.Knife k = lib.knives().get(c.cs2Knife);
		if (k != null) {
			for (Cs2Library.Finish f : k.finishes()) {
				if (f.kit().equals(c.cs2Finish)) {
					return f.name();
				}
			}
		}
		return "Vanilla";
	}

	private static int indexOf(String[] values, String v) {
		for (int i = 0; i < values.length; i++) {
			if (values[i].equals(v)) {
				return i;
			}
		}
		return 0;
	}

	private float[] grip() {
		float[] g = StrayConfig.get().cs2Grip.get(StrayConfig.get().cs2Knife + "#hand");
		return g == null || g.length < 7 ? GripDefaults.hand(StrayConfig.get().cs2Knife) : g.clone();
	}

	// ---------------------------------------------------------------- animation helpers

	private float ease(float current, float target, float speed) {
		if (Math.abs(target - current) < 0.002f) {
			return target;
		}
		return current + (target - current) * (1f - (float) Math.exp(-speed * dt));
	}

	private float hoverAmount(String key, boolean on) {
		float v = ease(hover.getOrDefault(key, 0f), on ? 1f : 0f, 18f);
		hover.put(key, v);
		return v;
	}

	private static float smooth(float t) {
		t = Math.max(0f, Math.min(1f, t));
		return t * t * (3f - 2f * t);
	}

	// ---------------------------------------------------------------- rendering

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
		Theme.refresh();
		long now = System.currentTimeMillis();
		dt = lastFrame == 0 ? 0f : Math.min(0.1f, (now - lastFrame) / 1000f);
		lastFrame = now;

		float open = Utils.easeOutCubic((now - opened) / 220f);
		g.pose().pushMatrix();
		float cx = left + W / 2f;
		float cy = top + H / 2f;
		float s = 0.96f + 0.04f * open;
		g.pose().translate(cx, cy + (1f - open) * 8f);
		g.pose().scale(s, s);
		g.pose().translate(-cx, -cy);

		SignatureLook.window(g, left, top, W, H, 1f);
		knifeScrollT = ease(knifeScrollT, knifeScroll, 16f);
		finishScrollT = ease(finishScrollT, finishScroll, 16f);
		tabT = ease(tabT, tab, 14f);

		Cs2Library lib = Cs2Knives.library();
		drawHeader(g, lib, mouseX, mouseY);
		if (lib == null) {
			drawLoading(g, now);
		} else {
			drawKnives(g, lib, mouseX, mouseY);
			drawMiddle(g, lib, mouseX, mouseY, now);
			drawSide(g, lib, mouseX, mouseY, now);
		}
		drawSearchBack(g, listX, bodyY, LIST_W, knifeSearch.isFocused());
		if (tab == 0 && Math.abs(tabT) < 0.05f) {
			drawSearchBack(g, midX, panelTop, midW, finishSearch.isFocused());
		}
		box(g, sideX + 30, seedY, 58, 18, seedBox.isFocused() ? Theme.CARD_HOVER : Theme.CARD, seedBox.isFocused() ? Theme.ACCENT : Theme.LINE, 1f);
		super.extractRenderState(g, mouseX, mouseY, delta);
		g.pose().popMatrix();
	}

	private void drawSearchBack(GuiGraphicsExtractor g, int x, int y, int w, boolean focused) {
		box(g, x, y, w, 18, focused ? Theme.CARD_HOVER : Theme.CARD, focused ? Theme.ACCENT : Theme.LINE, 1f);
		// magnifier
		GuiDraw.roundedOutline(g, x + 6, y + 5, 6, 6, 3, Theme.MUTED, 1f);
		GuiDraw.stroke(g, x + 11, y + 10, x + 13.5f, y + 12.5f, 1.2f, Theme.MUTED);
	}

	private void drawHeader(GuiGraphicsExtractor g, Cs2Library lib, int mouseX, int mouseY) {
		int x = left + PAD;
		GuiDraw.title(g, font, "CS2 Knife", x, top + 10, Theme.TEXT);
		StrayConfig c = StrayConfig.get();
		String sub = "";
		if (lib != null) {
			Cs2Library.Knife k = lib.knives().get(c.cs2Knife);
			sub = k == null ? "" : k.name() + "  ·  " + finishName(lib);
			if (c.cs2PerSword) {
				String sword = Cs2Knives.activeSwordName();
				sub = (sword == null ? "Editing the default skin" : "Editing " + sword) + "  ·  " + sub;
			}
		}
		// inspect key chip: click, then press a key (or mouse button) to rebind
		String key = bindListen ? "Press a key…" : keyName(c.cs2InspectKey);
		int kw = Math.max(26, textW(key) + 16);
		int kx = left + W - PAD - 18 - 8 - kw;
		boolean khot = GuiDraw.hovered(mouseX, mouseY, kx, top + 11, kw, 18);
		float kh = hoverAmount("bind", khot || bindListen);
		box(g, kx, top + 11, kw, 18, Anim.mix(Theme.CARD, Theme.CARD_HOVER, kh), bindListen ? Theme.ACCENT : Theme.LINE, 1f);
		text(g, key, kx + kw / 2f - textW(key) / 2f, mid(top + 11, 18), bindListen ? Theme.ACCENT : Anim.mix(Theme.MUTED, Theme.TEXT, kh));
		String label = "Inspect";
		int lx = kx - 6 - textW(label);
		text(g, label, lx, mid(top + 11, 18), Theme.MUTED);

		String status = Cs2Knives.status();
		int right = lx - 10;
		if (!status.isEmpty()) {
			int sw = textW(status) + 16;
			int sx = right - sw;
			GuiDraw.rounded(g, sx, top + 11, sw, 18, CR, Theme.withAlpha(Theme.ACCENT, 40));
			text(g, status, sx + 8, mid(top + 11, 18), Theme.ACCENT);
			right = sx - 10;
		}
		small(g, fit(sub, right - x, true), x, top + 25, Theme.MUTED);
		// close button
		int bx = left + W - PAD - 18;
		int by = top + 11;
		float h = hoverAmount("close", GuiDraw.hovered(mouseX, mouseY, bx, by, 18, 18));
		GuiDraw.rounded(g, bx, by, 18, 18, CR, Anim.mix(Theme.CARD, Theme.withAlpha(0xFFE5484D, 220), h));
		int col = Anim.mix(Theme.MUTED, 0xFFFFFFFF, h);
		GuiDraw.stroke(g, bx + 6, by + 6, bx + 12, by + 12, 1.4f, col);
		GuiDraw.stroke(g, bx + 12, by + 6, bx + 6, by + 12, 1.4f, col);
		GuiDraw.fill(g, left + PAD, top + HEADER_H - 5, W - PAD * 2, 1, Theme.withAlpha(Theme.LINE, 160));
	}

	private void drawLoading(GuiGraphicsExtractor g, long now) {
		float cx = left + W / 2f;
		float cy = top + H / 2f;
		for (int i = 0; i < 3; i++) {
			float phase = (float) Math.sin(now / 180.0 - i * 0.7);
			float r = 3f + 1.2f * Math.max(0f, phase);
			GuiDraw.circle(g, cx - 12 + i * 12, cy, r, Theme.withAlpha(Theme.ACCENT, 120 + (int) (100 * Math.max(0f, phase))));
		}
		String msg = Cs2Knives.status().isEmpty() ? "Loading knives…" : Cs2Knives.status();
		small(g, msg, cx - smallW(msg) / 2f, cy + 14, Theme.MUTED);
	}

	private void drawKnives(GuiGraphicsExtractor g, Cs2Library lib, int mouseX, int mouseY) {
		List<Cs2Library.Knife> list = knives(lib);
		String selected = StrayConfig.get().cs2Knife;
		int selIndex = -1;
		for (int i = 0; i < list.size(); i++) {
			if (list.get(i).id().equals(selected)) {
				selIndex = i;
			}
		}
		GuiDraw.scissor(g, listX, panelTop, LIST_W, listH);
		if (selIndex >= 0) {
			float target = selIndex * ROW_H;
			selY = selY < 0 ? target : ease(selY, target, 20f);
			float ry = panelTop + selY - knifeScrollT;
			GuiDraw.rounded(g, listX, ry, LIST_W, ROW_H - 2, CR, Theme.CARD_HOVER);
			GuiDraw.rounded(g, listX, ry + 3, 3, ROW_H - 8, 1.5f, Theme.ACCENT);
		}
		for (int i = 0; i < list.size(); i++) {
			Cs2Library.Knife k = list.get(i);
			float ry = panelTop + i * ROW_H - knifeScrollT;
			if (ry + ROW_H < panelTop || ry > panelTop + listH) {
				continue;
			}
			boolean on = i == selIndex;
			boolean hot = mouseY >= panelTop && mouseY < panelTop + listH && GuiDraw.hovered(mouseX, mouseY, listX, ry, LIST_W, ROW_H - 2);
			float hv = hoverAmount("k:" + k.id(), hot && !on);
			if (hv > 0.01f) {
				GuiDraw.rounded(g, listX, ry, LIST_W, ROW_H - 2, CR, Anim.fade(Theme.CARD_HOVER, hv));
			}
			float nudge = on ? 2f : hv * 2f;
			text(g, fit(k.name(), LIST_W - 14, false), listX + 8 + nudge, mid(ry, ROW_H - 2), on ? Theme.TEXT : Anim.mix(Theme.MUTED, Theme.TEXT, hv));
		}
		GuiDraw.disableScissor(g);
		if (list.isEmpty()) {
			small(g, "No knife matches", listX + 8, panelTop + 4, Theme.MUTED);
		}
		scrollbar(g, listX + LIST_W + 3, panelTop, listH, list.size() * ROW_H, knifeScrollT);
	}

	private void scrollbar(GuiGraphicsExtractor g, float x, float y, float h, float content, float scroll) {
		if (content <= h) {
			return;
		}
		float bar = Math.max(16f, h * h / content);
		float by = y + (h - bar) * (scroll / (content - h));
		GuiDraw.rounded(g, x, by, 2, bar, 1, Theme.withAlpha(Theme.MUTED, 90));
	}

	private void drawMiddle(GuiGraphicsExtractor g, Cs2Library lib, int mouseX, int mouseY, long now) {
		// tabs: a pill slides under the active one; panels slide and fade between them
		float tw = midW;
		float seg = tw / TABS.length;
		box(g, midX, bodyY, tw, 18, Theme.CARD, Theme.LINE, 1f);
		box(g, midX + 2 + tabT * seg, bodyY + 2, seg - 4, 14, Theme.CARD_HOVER, Theme.ACCENT, 1f);
		for (int i = 0; i < TABS.length; i++) {
			float on = Math.max(0f, 1f - Math.abs(tabT - i));
			float hv = hoverAmount("tab" + i, GuiDraw.hovered(mouseX, mouseY, midX + seg * i, bodyY, seg, 18));
			int col = Anim.mix(Anim.mix(Theme.MUTED, Theme.TEXT, hv), Theme.TEXT, on);
			text(g, TABS[i], midX + seg * i + seg / 2f - textW(TABS[i]) / 2f, mid(bodyY, 18), col);
		}
		for (int i = 0; i < TABS.length; i++) {
			float d = i - tabT;
			float a = smooth(1f - Math.abs(d));
			if (a <= 0.001f) {
				continue;
			}
			g.pose().pushMatrix();
			g.pose().translate(d * 24f, 0f);
			switch (i) {
				case 0 -> drawFinishes(g, lib, mouseX, mouseY, now, a);
				case 1 -> drawGrip(g, mouseX, mouseY, a);
				case 2 -> drawView(g, mouseX, mouseY, a);
				default -> drawBlade(g, mouseX, mouseY, a);
			}
			g.pose().popMatrix();
		}
	}

	private static final String[] VIEW_NAMES = {"Left / right", "Up / down", "Distance"};

	private float[] viewOffset() {
		float[] o = StrayConfig.get().cs2ViewOffset;
		if (o == null || o.length < 3) {
			o = new float[3];
			StrayConfig.get().cs2ViewOffset = o;
		}
		return o;
	}

	private void drawView(GuiGraphicsExtractor g, int mouseX, int mouseY, float alpha) {
		small(g, "Moves your arm and knife together in first person.", midX, panelTop + 2, Anim.fade(Theme.MUTED, alpha));
		float[] o = viewOffset();
		for (int i = 0; i < 3; i++) {
			float sy = panelTop + 18 + i * 26;
			sliderRow(g, VIEW_NAMES[i], String.format(Locale.ROOT, "%+.2f", o[i]), midX, sy, midW, (o[i] + 0.6f) / 1.2f, 30 + i, mouseX, mouseY, alpha);
		}
		button(g, "viewreset", "Reset", midX, panelTop + 18 + 3 * 26 + 2, 70, mouseX, mouseY, alpha);
	}

	private void drawBlade(GuiGraphicsExtractor g, int mouseX, int mouseY, float alpha) {
		StrayConfig c = StrayConfig.get();
		boolean live = alpha > 0.5f;
		// enable
		bladeT = ease(bladeT, c.cs2BladeShader ? 1f : 0f, 16f);
		text(g, "Blade shader", midX, mid(panelTop + 2, 13), Anim.fade(Theme.TEXT, alpha));
		drawSwitch(g, midX + midW - 26, panelTop + 2, bladeT, alpha);
		small(g, "Its own look, separate from the held item shader.", midX, panelTop + 20, Anim.fade(Theme.MUTED, alpha));

		// style
		text(g, "Style", midX, mid(bladeStyleY - 12, 9), Anim.fade(Theme.MUTED, alpha));
		int st = indexOf(STYLES, StrayConfig.normalizeHeldItemShaderStyle(c.cs2BladeShaderStyle));
		styleT = styleT < 0 ? st : ease(styleT, st, 16f);
		segments(g, STYLE_LABELS, styleT, midX, bladeStyleY, midW, alpha);

		// color: swatches + hue bar
		int cy = swatchY - 14;
		text(g, "Color", midX, mid(cy, 9), Anim.fade(Theme.MUTED, alpha));
		int rgb = c.cs2BladeShaderRgb & 0xFFFFFF;
		syncBladeHue(rgb);
		GuiDraw.rounded(g, midX + midW - 26, cy - 1, 26, 11, 5.5f, Anim.fade(0xFF000000 | rgb, alpha));
		String hex = String.format(Locale.ROOT, "#%06X", rgb);
		small(g, hex, midX + midW - 32 - smallW(hex), mid(cy, 9), Anim.fade(Theme.MUTED, alpha));
		for (int i = 0; i < SWATCHES.length; i++) {
			float sx = midX + i * swatchStep;
			float grow = hoverAmount("sw" + i, live && GuiDraw.hovered(mouseX, mouseY, sx, swatchY, SWATCH, SWATCH)) * 1.5f;
			GuiDraw.rounded(g, sx - grow, swatchY - grow, SWATCH + grow * 2, SWATCH + grow * 2, 8 + grow, Anim.fade(0xFF000000 | SWATCHES[i], alpha));
			if (SWATCHES[i] == rgb) {
				GuiDraw.roundedOutline(g, sx - 2.5f, swatchY - 2.5f, SWATCH + 5, SWATCH + 5, 10, Anim.fade(Theme.TEXT, alpha), 1.2f);
			}
		}
		GuiDraw.scissor(g, midX, hueY, midW, 8);
		GuiDraw.hueBar(g, midX, hueY, midW, 8);
		GuiDraw.disableScissor(g);
		float hx = midX + midW * (bladeHue / 360f);
		GuiDraw.circle(g, hx, hueY + 4, 5.5f, Anim.fade(0xFFFFFFFF, alpha));
		GuiDraw.circle(g, hx, hueY + 4, 4f, Anim.fade(0xFF000000 | WorldTint.hsvToRgb(bladeHue, 1f, 1f), alpha));

		// saturation / brightness square for the chosen hue
		float[] hsv = WorldTint.rgbToHsv(rgb);
		GuiDraw.scissor(g, midX, squareY, midW, SV_H);
		GuiDraw.hsvSquare(g, midX, squareY, midW, SV_H, bladeHue);
		GuiDraw.disableScissor(g);
		float px = midX + midW * hsv[1];
		float py = squareY + SV_H * (1f - hsv[2]);
		GuiDraw.circle(g, px, py, 4.5f, Anim.fade(0xFFFFFFFF, alpha));
		GuiDraw.circle(g, px, py, 3f, Anim.fade(0xFF000000 | rgb, alpha));

		// strength / detail
		sliderRow(g, "Strength", String.format(Locale.ROOT, "%.0f%%", c.cs2BladeShaderFill * 100f), midX, bladeSliderY, midW, (c.cs2BladeShaderFill - 0.08f) / (0.85f - 0.08f), 21, mouseX, mouseY, alpha);
		sliderRow(g, "Detail", String.format(Locale.ROOT, "%.2f", c.cs2BladeShaderSmoke), midX, bladeSliderY + 28, midW, (c.cs2BladeShaderSmoke - 0.10f) / (1.50f - 0.10f), 22, mouseX, mouseY, alpha);
	}

	/** Labels side by side, the marker at {@code pos} (it glides from one to the next). */
	private void segments(GuiGraphicsExtractor g, String[] labels, float pos, int x, int y, int w, float alpha) {
		float seg = w / (float) labels.length;
		box(g, x, y, w, 18, Theme.CARD, Theme.LINE, alpha);
		box(g, x + 2 + pos * seg, y + 2, seg - 4, 14, Theme.CARD_HOVER, Theme.ACCENT, alpha);
		for (int i = 0; i < labels.length; i++) {
			float on = Math.max(0f, 1f - Math.abs(pos - i));
			text(g, labels[i], x + seg * i + seg / 2f - textW(labels[i]) / 2f, mid(y, 18), Anim.fade(Anim.mix(Theme.MUTED, Theme.TEXT, on), alpha));
		}
	}

	private void sliderRow(GuiGraphicsExtractor g, String label, String value, float x, float y, float w, float k, int id, int mouseX, int mouseY, float alpha) {
		boolean hot = alpha > 0.5f && GuiDraw.hovered(mouseX, mouseY, x, y, w, 22);
		float hv = hoverAmount("sl" + id, hot || dragging == id);
		text(g, label, x, mid(y, 10), Anim.fade(Theme.TEXT, alpha));
		small(g, value, x + w - smallW(value), mid(y, 10), Anim.fade(Anim.mix(Theme.MUTED, Theme.ACCENT, hv), alpha));
		slider(g, x, y + 13, w, k, hv, alpha);
	}

	private void drawSwitch(GuiGraphicsExtractor g, float sx, float y, float k, float alpha) {
		float toggleAlpha = GuiDraw.alphaScale;
		GuiDraw.alphaScale = toggleAlpha * alpha;
		SignatureLook.toggle(g, sx, y, 26, 13, k);
		GuiDraw.alphaScale = toggleAlpha;
	}

	private static final int SV_H = 40;
	/** The picker's hue in degrees; kept apart so greys and black keep their hue while editing. */
	private float bladeHue = 270f;
	private int bladeHueFor = -1;

	private void syncBladeHue(int rgb) {
		if (rgb != bladeHueFor) {
			float[] hsv = WorldTint.rgbToHsv(rgb);
			if (hsv[1] > 0.01f && hsv[2] > 0.01f) {
				bladeHue = hsv[0];
			}
			bladeHueFor = rgb;
		}
	}

	private void drawFinishes(GuiGraphicsExtractor g, Cs2Library lib, int mouseX, int mouseY, long now, float alpha) {
		String knife = StrayConfig.get().cs2Knife;
		String chosen = StrayConfig.get().cs2Finish;
		List<Cs2Library.Finish> list = finishes(lib);
		GuiDraw.scissor(g, midX - 2, gridTop, midW + 4, gridH);
		for (int i = 0; i < list.size(); i++) {
			Cs2Library.Finish f = list.get(i);
			int col = i % columns;
			int row = i / columns;
			float appear = Utils.easeOutCubic((now - tilesShown - Math.min(i, 24) * 18L) / 260f);
			float px = midX + col * (tileW + TILE_GAP);
			float py = gridTop + row * (TILE_H + TILE_GAP) - finishScrollT + (1f - appear) * 10f;
			if (py + TILE_H < gridTop || py > gridTop + gridH) {
				continue;
			}
			float a = alpha * appear;
			boolean on = f.kit().equals(chosen);
			boolean hot = alpha > 0.5f && mouseY >= gridTop && mouseY < gridTop + gridH && GuiDraw.hovered(mouseX, mouseY, px, py, tileW, TILE_H);
			float hv = hoverAmount("f:" + f.kit(), hot);
			float lift = hv * 2f;
			int base = Anim.mix(Theme.CARD, Theme.CARD_HOVER, hv);
			GuiDraw.rounded(g, px, py - lift, tileW, TILE_H, CR, Anim.fade(base, a));
			if (on) {
				GuiDraw.hairline(g, px, py - lift, tileW, TILE_H, CR, Anim.fade(Theme.ACCENT, a));
			}
			Identifier tile = f.kit().isEmpty() ? null : tile(lib, knife, f.kit());
			int imgH = TILE_H - 20;
			if (tile != null) {
				int tint = Anim.fade(0xFFFFFFFF, a);
				g.blit(RenderPipelines.GUI_TEXTURED, tile, Math.round(px + 3), Math.round(py - lift + 3), 0f, 0f, tileW - 6, imgH, tileW - 6, imgH, tint);
			} else if (f.kit().isEmpty()) {
				float mx0 = px + tileW / 2f;
				float my0 = py - lift + 3 + imgH / 2f;
				GuiDraw.stroke(g, mx0 - 14, my0 + 8, mx0 + 14, my0 - 8, 3f, Anim.fade(Theme.withAlpha(Theme.MUTED, 140), a));
				GuiDraw.stroke(g, mx0 - 14, my0 + 8, mx0 - 20, my0 + 12, 4f, Anim.fade(Theme.withAlpha(Theme.MUTED, 200), a));
			}
			small(g, fit(f.name(), tileW - 8, true), px + 5, mid(py - lift + TILE_H - 17, 14), Anim.fade(on ? Theme.TEXT : Anim.mix(Theme.MUTED, Theme.TEXT, hv), a));
		}
		GuiDraw.disableScissor(g);
		if (list.isEmpty()) {
			small(g, "No finish matches", midX + 4, gridTop + 4, Anim.fade(Theme.MUTED, alpha));
		}
		int rows = (list.size() + columns - 1) / columns;
		scrollbar(g, midX + midW + 3, gridTop, gridH, rows * (TILE_H + TILE_GAP), finishScrollT);
	}

	private void drawGrip(GuiGraphicsExtractor g, int mouseX, int mouseY, float alpha) {
		small(g, "Moves the knife in your hand. Changes show live in first person.", midX, panelTop + 2, Anim.fade(Theme.MUTED, alpha));
		float[] grip = grip();
		for (int i = 0; i < 7; i++) {
			float sy = panelTop + 18 + i * 26;
			float lo = GRIP_RANGES[i][0];
			float hi = GRIP_RANGES[i][1];
			float v = grip[i];
			String value = hi > 10f ? String.format(Locale.ROOT, "%.0f°", v)
				: i == 6 ? String.format(Locale.ROOT, "%.2fx", v)
				: String.format(Locale.ROOT, "%+.2f", v);
			sliderRow(g, GRIP_NAMES[i], value, midX, sy, midW, (v - lo) / (hi - lo), i, mouseX, mouseY, alpha);
		}
		button(g, "reset", "Reset to default", midX, panelTop + 18 + 7 * 26 + 2, 110, mouseX, mouseY, alpha);
	}

	private void slider(GuiGraphicsExtractor g, float x, float y, float w, float k, float hv, float alpha) {
		k = Math.max(0f, Math.min(1f, k));
		GuiDraw.rounded(g, x, y + 1, w, 4, 2, Anim.fade(Theme.TRACK, alpha));
		GuiDraw.rounded(g, x, y + 1, Math.max(4f, w * k), 4, 2, Anim.fade(Theme.ACCENT, alpha));
		float r = 4f + hv * 1.2f;
		GuiDraw.circle(g, x + w * k, y + 3, r + 1.5f, Anim.fade(Theme.withAlpha(Theme.ACCENT, 60), alpha * hv));
		GuiDraw.circle(g, x + w * k, y + 3, r, Anim.fade(Theme.ACCENT, alpha));
	}

	private void button(GuiGraphicsExtractor g, String key, String label, float x, float y, float w, int mouseX, int mouseY, float alpha) {
		float hv = hoverAmount("b:" + key, GuiDraw.hovered(mouseX, mouseY, x, y, w, 18));
		box(g, x, y, w, 18, Anim.mix(Theme.CARD, Theme.CARD_HOVER, hv), Anim.mix(Theme.LINE, SignatureLook.LINE_HOT, hv), alpha);
		text(g, label, x + w / 2f - textW(label) / 2f, mid(y, 18), Anim.fade(Anim.mix(Theme.MUTED, Theme.TEXT, hv), alpha));
	}

	private void drawSide(GuiGraphicsExtractor g, Cs2Library lib, int mouseX, int mouseY, long now) {
		StrayConfig c = StrayConfig.get();
		// preview card with a soft spotlight and a crossfade between renders
		box(g, sideX, bodyY, SIDE_W, PREVIEW_H, Theme.CARD, Theme.LINE, 1f);
		GuiDraw.fillGradient(g, sideX + 1, bodyY + 1, SIDE_W - 2, PREVIEW_H / 2f, Theme.withAlpha(Theme.ACCENT, 22), 0x00000000);
		drawPreview(g, sideX, bodyY, now);
		Cs2Library.Knife k = lib.knives().get(c.cs2Knife);
		text(g, fit(k == null ? "" : k.name(), SIDE_W, false), sideX, bodyY + PREVIEW_H + 7, Theme.TEXT);
		small(g, fit(finishName(lib), SIDE_W, true), sideX, bodyY + PREVIEW_H + 19, Theme.ACCENT);

		// seed
		small(g, "Seed", sideX, mid(seedY, 18), Theme.MUTED);
		float dh = hoverAmount("dice", GuiDraw.hovered(mouseX, mouseY, sideX + 92, seedY, 18, 18));
		GuiDraw.rounded(g, sideX + 92, seedY, 18, 18, CR, Anim.mix(Theme.CARD, Theme.CARD_HOVER, dh));
		drawDice(g, sideX + 92, seedY, Anim.mix(Theme.MUTED, Theme.TEXT, dh));
		String tier = WEAR_NAMES[wearTier(c.cs2Wear)];
		int tierColor = WEAR_COLORS[wearTier(c.cs2Wear)];
		int tierW = textW(tier) + 14;
		GuiDraw.rounded(g, sideX + SIDE_W - tierW, seedY, tierW, 18, CR, Theme.withAlpha(tierColor, 52));
		text(g, tier, sideX + SIDE_W - tierW + 7, mid(seedY, 18), tierColor);

		// float slider
		small(g, "Float", sideX, mid(floatY, 9), Theme.MUTED);
		String fv = String.format(Locale.ROOT, "%.4f", c.cs2Wear);
		small(g, fv, sideX + SIDE_W - smallW(fv), mid(floatY, 9), Theme.TEXT);
		boolean fhot = GuiDraw.hovered(mouseX, mouseY, sideX, floatY + 8, SIDE_W, 14);
		float fh = hoverAmount("float", fhot || dragging == 10);
		// wear tier bands under the track
		for (int i = 0; i < 5; i++) {
			float bx = sideX + SIDE_W * WEAR_CUTS[i];
			float bw = SIDE_W * (WEAR_CUTS[i + 1] - WEAR_CUTS[i]);
			GuiDraw.fill(g, bx + (i == 0 ? 0 : 1), floatY + 20, bw - 1, 2, Theme.withAlpha(WEAR_COLORS[i], 120));
		}
		slider(g, sideX, floatY + 12, SIDE_W, c.cs2Wear, fh, 1f);

		// apply to (segmented)
		int sel = indexOf(APPLY, c.cs2ApplyTo);
		applyT = applyT < 0 ? sel : ease(applyT, sel, 16f);
		segments(g, APPLY_LABELS, applyT, sideX, applyY, SIDE_W, 1f);

		// switches
		animT = ease(animT, c.cs2Animations ? 1f : 0f, 16f);
		switchRow(g, "CS2 animations", sideX, switchY, animT, mouseX, mouseY);
		perSwordT = ease(perSwordT, c.cs2PerSword ? 1f : 0f, 16f);
		switchRow(g, "Skin per sword", sideX, switchY + 18, perSwordT, mouseX, mouseY);
	}

	private void switchRow(GuiGraphicsExtractor g, String label, int x, int y, float k, int mouseX, int mouseY) {
		boolean hot = GuiDraw.hovered(mouseX, mouseY, x, y, SIDE_W, 16);
		text(g, label, x, mid(y + 2, 13), Anim.mix(Theme.MUTED, Theme.TEXT, Math.max(k, hoverAmount("s:" + label, hot))));
		SignatureLook.toggle(g, x + SIDE_W - 26, y + 2, 26, 13, k);
	}

	private void drawDice(GuiGraphicsExtractor g, float x, float y, int color) {
		GuiDraw.roundedOutline(g, x + 4, y + 4, 10, 10, 2.5f, color, 1.2f);
		GuiDraw.circle(g, x + 6.8f, y + 6.8f, 1f, color);
		GuiDraw.circle(g, x + 9f, y + 9f, 1f, color);
		GuiDraw.circle(g, x + 11.2f, y + 11.2f, 1f, color);
	}

	/** Where each wear tier starts, and the end of the last one. */
	private static final float[] WEAR_CUTS = {0f, 0.07f, 0.15f, 0.38f, 0.45f, 1f};
	private static final String[] WEAR_NAMES = {"Factory New", "Minimal Wear", "Field-Tested", "Well-Worn", "Battle-Scarred"};
	private static final int[] WEAR_COLORS = {0xFF4CC38A, 0xFF8BC34A, 0xFFE2B33C, 0xFFE8873A, 0xFFE5484D};

	private static int wearTier(float w) {
		int tier = 0;
		while (tier < 4 && !(w < WEAR_CUTS[tier + 1])) {
			tier++;
		}
		return tier;
	}

	private void drawPreview(GuiGraphicsExtractor g, int x, int y, long now) {
		if (previewDue != 0 && now >= previewDue) {
			previewDue = 0;
			startPreview();
		}
		int pw = SIDE_W;
		int ph = PREVIEW_H;
		int[] pixels = previewPixels;
		if (pixels != null) {
			previewPixels = null;
			int slot = previewSlot < 0 ? 0 : 1 - previewSlot;
			NativeImage img = new NativeImage(pw * 2, ph * 2, false);
			for (int py = 0; py < ph * 2; py++) {
				for (int px = 0; px < pw * 2; px++) {
					img.setPixel(px, py, pixels[py * pw * 2 + px]);
				}
			}
			Minecraft.getInstance().getTextureManager().register(PREVIEW[slot], new DynamicTexture(() -> "stray-cs2-preview", img));
			previewHasOld = previewSlot >= 0;
			previewSlot = slot;
			previewSwap = now;
		}
		if (previewSlot >= 0) {
			float t = Utils.easeOutCubic((now - previewSwap) / 260f);
			if (previewHasOld && t < 1f) {
				g.blit(RenderPipelines.GUI_TEXTURED, PREVIEW[1 - previewSlot], x, y, 0f, 0f, pw, ph, pw, ph, Anim.fade(0xFFFFFFFF, 1f - t));
			}
			float s = 0.97f + 0.03f * t;
			g.pose().pushMatrix();
			g.pose().translate(x + pw / 2f, y + ph / 2f);
			g.pose().scale(s, s);
			g.pose().translate(-(x + pw / 2f), -(y + ph / 2f));
			g.blit(RenderPipelines.GUI_TEXTURED, PREVIEW[previewSlot], x, y, 0f, 0f, pw, ph, pw, ph, Anim.fade(0xFFFFFFFF, t));
			g.pose().popMatrix();
		}
		if (!Objects.equals(previewReadyKey, Cs2Knives.key())) {
			// spinner while rendering
			float a = (now % 900) / 900f * (float) (Math.PI * 2);
			for (int i = 0; i < 8; i++) {
				double ang = a + i * Math.PI / 4;
				int alpha = 40 + i * 25;
				GuiDraw.circle(g, x + pw - 14 + (float) Math.cos(ang) * 5f, y + 14 + (float) Math.sin(ang) * 5f, 1.3f, Theme.withAlpha(Theme.ACCENT, Math.min(255, alpha)));
			}
		}
	}

	private static String keyName(String key) {
		return OdinClicks.keyLabel(OdinClicks.parseKey(key));
	}

	// ------------------------------------------------------------- previews

	private Identifier tile(Cs2Library lib, String knife, String kit) {
		String key = knife + "|" + kit;
		Identifier id = tiles.get(key);
		if (id != null) {
			return id;
		}
		NativeImage img = tileImages.remove(key);
		if (img != null) {
			Identifier tid = Stray.id("cs2/tile/" + Integer.toHexString(key.hashCode()));
			Minecraft.getInstance().getTextureManager().register(tid, new DynamicTexture(() -> "stray-cs2-tile", img));
			tiles.put(key, tid);
			return tid;
		}
		if (tileRequested.add(key)) {
			CompletableFuture.runAsync(() -> {
				Tex t = lib.preview(knife, kit);
				if (t == null) {
					return;
				}
				NativeImage out = new NativeImage(t.w, t.h, false);
				for (int y = 0; y < t.h; y++) {
					for (int x = 0; x < t.w; x++) {
						int i = (y * t.w + x) * 4;
						int a = clamp(t.px[i + 3]);
						out.setPixel(x, y, (a << 24) | (clamp(t.px[i]) << 16) | (clamp(t.px[i + 1]) << 8) | clamp(t.px[i + 2]));
					}
				}
				tileImages.put(key, out);
			}, WORKER);
		}
		return null;
	}

	private static int clamp(float v) {
		return Math.max(0, Math.min(255, Math.round(v * 255f)));
	}

	private void schedulePreview() {
		previewDue = System.currentTimeMillis() + 200;
	}

	private void startPreview() {
		Cs2Library lib = Cs2Knives.library();
		if (lib == null) {
			schedulePreview();
			return;
		}
		StrayConfig c = StrayConfig.get();
		String key = Cs2Knives.key();
		if (key.equals(previewKey)) {
			return;
		}
		previewKey = key;
		String knifeId = c.cs2Knife;
		String finish = c.cs2Finish;
		int seed = c.cs2Seed;
		float wear = c.cs2Wear;
		CompletableFuture.runAsync(() -> {
			try {
				Cs2Library.Knife info = lib.knives().get(knifeId);
				if (info == null) {
					return;
				}
				S2Model model = new S2Model(lib.assets().resource(info.model()));
				KnifeMaterial material = new KnifeMaterial(lib.assets(), model.parts.get(0).material);
				PaintKit kit = finish.isEmpty() ? null : lib.kit(finish);
				Composer.Result skin = Composer.compose(lib.assets(), material, kit, seed, wear, 512);
				int[] px = SoftwareRender.render(model, skin, SIDE_W * 2, PREVIEW_H * 2, 180f);
				if (key.equals(previewKey)) {
					previewPixels = px;
					previewReadyKey = key;
				}
			} catch (RuntimeException e) {
				Stray.LOGGER.warn("CS2 knives: preview failed", e);
			}
		}, WORKER);
	}

	// ----------------------------------------------------------------- input

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubled) {
		if (bindListen) {
			StrayConfig.get().cs2InspectKey = OdinClicks.keyName(InputConstants.Type.MOUSE.getOrCreate(event.button()));
			bindListen = false;
			return true;
		}
		if (super.mouseClicked(event, doubled)) {
			return true;
		}
		if (!MouseButtons.left(event)) {
			return false;
		}
		double mx = event.x();
		double my = event.y();
		if (inspectChip(mx, my)) {
			bindListen = true;
			setFocused(null);
			return true;
		}
		if (GuiDraw.hovered(mx, my, left + W - PAD - 18, top + 11, 18, 18)) {
			onClose();
			return true;
		}
		Cs2Library lib = Cs2Knives.library();
		if (lib == null) {
			return false;
		}
		StrayConfig c = StrayConfig.get();
		// knife list
		if (GuiDraw.hovered(mx, my, listX, panelTop, LIST_W, listH)) {
			int row = (int) ((my - panelTop + knifeScrollT) / ROW_H);
			List<Cs2Library.Knife> list = knives(lib);
			if (row >= 0 && row < list.size()) {
				Cs2Library.Knife k = list.get(row);
				if (!k.id().equals(c.cs2Knife)) {
					c.cs2Knife = k.id();
					if (k.finishes().stream().noneMatch(f -> f.kit().equals(c.cs2Finish))) {
						c.cs2Finish = "";
					}
					finishScroll = 0f;
					finishScrollT = 0f;
					tilesShown = System.currentTimeMillis();
					schedulePreview();
				}
				return true;
			}
		}
		// tabs
		if (GuiDraw.hovered(mx, my, midX, bodyY, midW, 18)) {
			int t = Math.max(0, Math.min(TABS.length - 1, (int) ((mx - midX) / (midW / (float) TABS.length))));
			if (t != tab) {
				tab = t;
				finishSearch.visible = tab == 0;
				finishSearch.setFocused(false);
				if (tab == 0) {
					tilesShown = System.currentTimeMillis();
				}
			}
			return true;
		}
		if (tab == 0 && GuiDraw.hovered(mx, my, midX, gridTop, midW, gridH)) {
			int col = (int) ((mx - midX) / (tileW + TILE_GAP));
			int row = (int) ((my - gridTop + finishScrollT) / (TILE_H + TILE_GAP));
			int i = row * columns + col;
			List<Cs2Library.Finish> list = finishes(lib);
			if (col < columns && i >= 0 && i < list.size()) {
				c.cs2Finish = list.get(i).kit();
				schedulePreview();
				return true;
			}
		}
		if (tab == 2) {
			if (sliderClick(mx, my, 3, 30)) {
				return true;
			}
			if (GuiDraw.hovered(mx, my, midX, panelTop + 18 + 3 * 26 + 2, 70, 18)) {
				c.cs2ViewOffset = new float[3];
				return true;
			}
		}
		if (tab == 3 && bladeClick(mx, my)) {
			return true;
		}
		if (tab == 1) {
			if (sliderClick(mx, my, 7, 0)) {
				return true;
			}
			if (GuiDraw.hovered(mx, my, midX, panelTop + 18 + 7 * 26 + 2, 110, 18)) {
				c.cs2Grip.remove(c.cs2Knife + "#hand");
				return true;
			}
		}
		// dice
		if (GuiDraw.hovered(mx, my, sideX + 92, seedY, 18, 18)) {
			seedBox.setValue(String.valueOf((int) (Math.random() * 1001)));
			return true;
		}
		// float
		if (GuiDraw.hovered(mx, my, sideX - 4, floatY + 6, SIDE_W + 8, 18)) {
			return startDrag(10, mx, my);
		}
		// apply to
		if (GuiDraw.hovered(mx, my, sideX, applyY, SIDE_W, 18)) {
			int i = Math.max(0, Math.min(2, (int) ((mx - sideX) / (SIDE_W / 3f))));
			c.cs2ApplyTo = APPLY[i];
			return true;
		}
		if (GuiDraw.hovered(mx, my, sideX, switchY, SIDE_W, 16)) {
			c.cs2Animations = !c.cs2Animations;
			return true;
		}
		if (GuiDraw.hovered(mx, my, sideX, switchY + 18, SIDE_W, 16)) {
			c.cs2PerSword = !c.cs2PerSword;
			return true;
		}
		return false;
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
		return dragging >= 0 ? startDrag(dragging, event.x(), event.y()) : super.mouseDragged(event, dx, dy);
	}

	/** The sliders of the Grip and View tabs, {@code firstId} and up from top to bottom. */
	private boolean sliderClick(double mx, double my, int count, int firstId) {
		for (int i = 0; i < count; i++) {
			float sy = panelTop + 18 + i * 26;
			if (GuiDraw.hovered(mx, my, midX - 4, sy + 8, midW + 8, 14)) {
				return startDrag(firstId + i, mx, my);
			}
		}
		return false;
	}

	/** Picks a slider up and puts it where the mouse is. */
	private boolean startDrag(int id, double mx, double my) {
		dragging = id;
		if (id < 7) {
			dragGrip(mx);
		} else if (id == 10) {
			dragFloat(mx);
		} else if (id < 30) {
			dragBlade(mx, my);
		} else {
			dragView(mx);
		}
		return true;
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent event) {
		dragging = -1;
		return super.mouseReleased(event);
	}

	private boolean bladeClick(double mx, double my) {
		StrayConfig c = StrayConfig.get();
		if (GuiDraw.hovered(mx, my, midX, panelTop, midW, 16)) {
			c.cs2BladeShader = !c.cs2BladeShader;
			return true;
		}
		if (GuiDraw.hovered(mx, my, midX, bladeStyleY, midW, 18)) {
			int i = Math.max(0, Math.min(3, (int) ((mx - midX) / (midW / 4f))));
			c.cs2BladeShaderStyle = STYLES[i];
			return true;
		}
		for (int i = 0; i < SWATCHES.length; i++) {
			float sx = midX + i * swatchStep;
			if (GuiDraw.hovered(mx, my, sx - 2, swatchY - 2, SWATCH + 4, SWATCH + 4)) {
				c.cs2BladeShaderRgb = SWATCHES[i];
				bladeHueFor = -1;
				return true;
			}
		}
		if (GuiDraw.hovered(mx, my, midX - 4, hueY - 3, midW + 8, 14)) {
			return startDrag(20, mx, my);
		}
		if (GuiDraw.hovered(mx, my, midX - 2, squareY - 2, midW + 4, SV_H + 4)) {
			return startDrag(23, mx, my);
		}
		if (GuiDraw.hovered(mx, my, midX - 4, bladeSliderY + 8, midW + 8, 14)) {
			return startDrag(21, mx, my);
		}
		if (GuiDraw.hovered(mx, my, midX - 4, bladeSliderY + 36, midW + 8, 14)) {
			return startDrag(22, mx, my);
		}
		return false;
	}

	/** How far across the middle column, 0 to 1. */
	private float across(double mx) {
		return (float) Math.max(0, Math.min(1, (mx - midX) / midW));
	}

	private void dragView(double mx) {
		float k = across(mx);
		viewOffset()[dragging - 30] = Math.round((-0.6f + k * 1.2f) * 100f) / 100f;
	}

	private void dragBlade(double mx, double my) {
		StrayConfig c = StrayConfig.get();
		float k = across(mx);
		switch (dragging) {
			case 20 -> {
				// Hue keeps the saturation and brightness picked in the square.
				float[] hsv = WorldTint.rgbToHsv(c.cs2BladeShaderRgb & 0xFFFFFF);
				bladeHue = Math.min(359.9f, k * 360f);
				c.cs2BladeShaderRgb = WorldTint.hsvToRgb(bladeHue, hsv[1], hsv[2]) & 0xFFFFFF;
				bladeHueFor = c.cs2BladeShaderRgb;
			}
			case 23 -> {
				float v = 1f - (float) Math.max(0, Math.min(1, (my - squareY) / SV_H));
				c.cs2BladeShaderRgb = WorldTint.hsvToRgb(bladeHue, k, v) & 0xFFFFFF;
				bladeHueFor = c.cs2BladeShaderRgb;
			}
			case 21 -> c.cs2BladeShaderFill = Math.round((0.08f + k * (0.85f - 0.08f)) * 100f) / 100f;
			case 22 -> c.cs2BladeShaderSmoke = Math.round((0.10f + k * (1.50f - 0.10f)) * 100f) / 100f;
		}
	}

	private void dragFloat(double mx) {
		float k = (float) ((mx - sideX) / SIDE_W);
		StrayConfig.get().cs2Wear = Math.max(0f, Math.min(1f, Math.round(k * 10000f) / 10000f));
		schedulePreview();
	}

	private void dragGrip(double mx) {
		int i = dragging;
		float k = across(mx);
		float lo = GRIP_RANGES[i][0];
		float hi = GRIP_RANGES[i][1];
		float v = lo + k * (hi - lo);
		v = hi > 10f ? Math.round(v) : Math.round(v * 100f) / 100f;
		float[] grip = grip();
		grip[i] = v;
		StrayConfig.get().cs2Grip.put(StrayConfig.get().cs2Knife + "#hand", grip);
	}

	@Override
	public boolean mouseScrolled(double mx, double my, double sx, double sy) {
		Cs2Library lib = Cs2Knives.library();
		if (lib == null) {
			return false;
		}
		if (mx < midX) {
			float max = Math.max(0, knives(lib).size() * ROW_H - listH);
			knifeScroll = Math.max(0, Math.min(max, knifeScroll - (float) sy * ROW_H * 2));
			return true;
		}
		if (mx < sideX && tab == 0) {
			int rows = (finishes(lib).size() + columns - 1) / columns;
			float max = Math.max(0, rows * (TILE_H + TILE_GAP) - gridH);
			finishScroll = Math.max(0, Math.min(max, finishScroll - (float) sy * (TILE_H + TILE_GAP) / 2f));
			return true;
		}
		if (mx >= sideX && GuiDraw.hovered(mx, my, sideX, floatY + 6, SIDE_W, 18)) {
			StrayConfig c = StrayConfig.get();
			c.cs2Wear = Math.max(0f, Math.min(1f, c.cs2Wear + (float) sy * 0.01f));
			schedulePreview();
			return true;
		}
		return false;
	}

	private boolean inspectChip(double mx, double my) {
		String key = keyName(StrayConfig.get().cs2InspectKey);
		int kw = Math.max(26, textW(key) + 16);
		int kx = left + W - PAD - 18 - 8 - kw;
		return GuiDraw.hovered(mx, my, kx, top + 11, kw, 18);
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (bindListen) {
			int k = event.key();
			if (k != InputConstants.KEY_ESCAPE) {
				StrayConfig.get().cs2InspectKey = OdinClicks.keyName(InputConstants.Type.KEYBOARD.getOrCreate(k));
			}
			bindListen = false;
			return true;
		}
		return super.keyPressed(event);
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	@Override
	public void onClose() {
		StrayConfig.get().save();
		var textures = Minecraft.getInstance().getTextureManager();
		for (Identifier id : tiles.values()) {
			textures.release(id);
		}
		tiles.clear();
		for (NativeImage img : tileImages.values()) {
			img.close();
		}
		tileImages.clear();
		for (Identifier id : PREVIEW) {
			textures.release(id);
		}
		minecraft.gui.setScreen(parent);
	}
}
