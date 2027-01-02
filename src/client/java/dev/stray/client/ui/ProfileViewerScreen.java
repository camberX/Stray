package dev.stray.client.ui;

import com.google.common.collect.ImmutableMultimap;
import com.mojang.authlib.GameProfile;
import com.mojang.authlib.properties.Property;
import com.mojang.authlib.properties.PropertyMap;
import com.mojang.blaze3d.platform.InputConstants;
import dev.stray.client.StrayClient;
import dev.stray.client.item.ItemIds;
import dev.stray.client.item.ItemText;
import dev.stray.client.item.SkyblockItems;
import dev.stray.client.item.SkyblockLore;
import dev.stray.client.item.SkyblockPetLore;
import dev.stray.client.profile.DungeonXp;
import dev.stray.client.profile.ProfileViewer;
import dev.stray.client.render.GuiDraw;
import dev.stray.client.render.TextMetrics;
import dev.stray.client.ui.MenuFont;
import dev.stray.client.render.NametagRenderer;
import dev.stray.client.render.PlayerPreview;
import dev.stray.client.util.Utils;
import dev.stray.client.item.custom.CustomItems;
import dev.stray.client.visual.NickHider;
import dev.stray.client.visual.NoammCosmetics;
import dev.stray.client.visual.ShopCape;
import dev.stray.client.visual.ShopSkin;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.component.DyedItemColor;
import net.minecraft.world.item.component.ResolvableProfile;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.PlayerSkin;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Comparator;
import java.util.Locale;
import java.util.Map;

/**
 * Stray Skyblock profile viewer. Tabs and chrome are ours; the numbers come
 * from the public Hypixel profile host.
 */
public class ProfileViewerScreen extends Screen {
	/** The accent, refreshed each frame. */
	private static int ACC = SignatureLook.accent();
	private static final int LINE = SignatureLook.LINE;
	private static final float MENU_W = 760;
	private static final float MENU_H = 430;
	private static final float RAIL = 96;
	private static final float ACCENT = 2f;
	/** The header with the accent line over it. */
	private static final float TOP = ACCENT + 28;
	/** Space around and between the cards. */
	private static final float PAD = 8;
	private static final float GAP = 6;
	private static final int GOLD = 0xFFFFB02E;
	private static final int GREEN = 0xFF3DDC84;
	private static final float SLOT_GAP = 4;
	/** The viewer's size against the menu scale (the click GUI is 1): big enough to read, small enough to fit. */
	private static final float VIEW = 0.9f;
	private static final String GLASS = "#";
	private static final String[][] HOTM_TREE = {
		{null, "gemstone_infusion", "crystalline", "gifts_from_the_departed", "mining_master", "hungry_for_more", "vanguard_seeker", "sheer_force", null},
		{null, null, "metal_head", GLASS, "rags_to_riches", GLASS, "eager_adventurer", null, null},
		{null, "miners_blessing", "no_stone_unturned", "strong_arm", "steady_hand", "warm_hearted", "surveyor", "mineshaft_mayhem", null},
		{null, null, "mining_speed_2", GLASS, "powder_buff", GLASS, "mining_fortune_2", null, null},
		{null, "anomalous_desire", "blockhead", "subterranean_fisher", "keep_it_cool", "lonesome_miner", "great_explorer", "maniac_miner", null},
		{null, null, "daily_grind", GLASS, "special_0", GLASS, "daily_powder", null, null},
		{null, "daily_effect", "old_school", "professional", "mole", "fortunate", "mining_experience", "front_loaded", null},
		{null, null, "random_event", GLASS, "efficient_miner", GLASS, "forge_time", null, null},
		{null, null, "mining_speed_boost", "precision_mining", "mining_fortune", "titanium_insanium", "pickaxe_toss", null, null},
		{null, null, null, null, "mining_speed", null, null, null, null}
	};

	private enum Tab {
		HOME("Home", MenuFont.PERSON),
		GEAR("Gear", MenuFont.HANGER),
		ITEMS("Items", MenuFont.BAG),
		DUNGEONS("Dungeons", MenuFont.SWORD),
		MINING("Mining", MenuFont.DIAMOND),
		COLLECTIONS("Collections", MenuFont.CATEGORY),
		PETS("Pets", MenuFont.CAT),
		GARDEN("Garden", MenuFont.AGRICULTURE),
		FISHING("Fishing", MenuFont.PHISHING),
		KUUDRA("Kuudra", MenuFont.FLASH),
		SHARDS("Shards", MenuFont.CUBE);

		final String label;
		final String icon;

		Tab(String label, String icon) {
			this.label = label;
			this.icon = icon;
		}
	}

	private final List<Hit> hits = new ArrayList<>();
	/** Where the viewer was when it was last open (tab, scroll per tab, items pane and page), so it opens there again. */
	private static Tab savedTab = Tab.HOME;
	private static final java.util.EnumMap<Tab, Float> SAVED_SCROLL = new java.util.EnumMap<>(Tab.class);
	private static String savedPane = "Inventory";
	private static int savedPage;
	private Tab tab = savedTab;
	private String query;
	private boolean queryFocused;
	private float windowX;
	private float windowY;
	private float windowW = MENU_W;
	private float windowH = MENU_H;
	private float viewScale = 1f;
	private float viewCx;
	private float viewCy;
	private float viewLift;
	private boolean placed;
	private long lastNs = System.nanoTime();
	private float dt = 0.016f;
	private float appear;
	private float listScroll;
	private String tooltip = "";
	private ItemStack hoverStack = ItemStack.EMPTY;
	private int itemPage;
	private int selectedPet = -1;
	private float yaw = -22f;
	private boolean rotating;
	private boolean closing;
	private boolean dungeonMaster;
	/** Dungeons tab: the level calculator instead of the floors, its class (null: the selected one) and its inputs. */
	private static boolean dungeonCalc;
	private String calcClass;
	private String calcCata = "";
	private String calcLevel = "";
	private static String calcEvent = "";
	private TextKeys.Field calcFocus;
	private final TextKeys.Field calcCataField = new TextKeys.Field("profile-calc-cata", () -> calcCata, v -> calcCata = v, 3, ProfileViewerScreen::digits);
	private final TextKeys.Field calcLevelField = new TextKeys.Field("profile-calc-class", () -> calcLevel, v -> calcLevel = v, 3, ProfileViewerScreen::digits);
	private final TextKeys.Field calcEventField = new TextKeys.Field("profile-calc-event", () -> calcEvent, v -> calcEvent = v, 3, ProfileViewerScreen::digits);
	private ProfileViewer.Profile bonusOf;
	private long bonusAt;
	private DungeonXp.Bonus bonus;
	private boolean profileList;
	private float listX;
	private float listW;
	/** Mining tab: the picked tree, or -1 for the one in use. */
	private int hotmTree = -1;
	private float tabAnim = 1f;
	private float railY = Float.NaN;
	private int wardrobePage;
	private int equipPage;
	private String paneName = "Inventory";
	/** Shards tab: show maxed attributes too, and the sort (SHARD_SORTS). */
	private static boolean shardShowAll;
	private static int shardSort;
	/** Shards tab: the dungeon priority list instead of every shard, and its class (-1: the profile's selected class). */
	private static boolean shardByClass;
	private static int shardClass = -1;
	private float slot = 28;

	public ProfileViewerScreen(String name) {
		super(Component.literal("Profile"));
		this.query = name == null ? "" : name.trim();
		listScroll = SAVED_SCROLL.getOrDefault(tab, 0f);
		paneName = savedPane;
		itemPage = savedPage;
	}

	public void lookup(String name) {
		query = name == null ? "" : name.trim();
		queryFocused = false;
		listScroll = 0f;
		load();
	}

	public boolean queryFocused() {
		return queryFocused || calcFocus != null;
	}

	@Override
	protected void init() {
		super.init();
		Theme.refresh();
		ACC = SignatureLook.accent();
		dev.stray.client.profile.AttributeShards.prefetch();
		placed = false;
		appear = 0f;
		closing = false;
		tabAnim = 1f;
		railY = Float.NaN;
		if (query.isBlank()) {
			if (ProfileViewer.status() == ProfileViewer.Status.IDLE) {
				load();
			} else {
				query = ProfileViewer.query();
			}
		} else if (ProfileViewer.status() == ProfileViewer.Status.IDLE
			|| !query.equalsIgnoreCase(ProfileViewer.query())) {
			load();
		}
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	@Override
	public boolean isInGameUi() {
		return true;
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
		if (minecraft.level != null) {
			extractBlurredBackground(graphics);
		}
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
		tickAnim();
		hits.clear();
		tooltip = "";
		hoverStack = ItemStack.EMPTY;
		Font font = minecraft.font;
		layout();

		int dim = Anim.fade(0x8C000000, appear);
		GuiDraw.fill(graphics, 0, 0, width, height, dim);

		float ease = Utils.easeOutCubic(appear);
		// A fixed size while it opens (only fade and lift): the text is rasterized for this scale,
		// so a growing window would re-render every glyph at each in-between size.
		float scale = MenuScale.view(windowW, windowH, width, height, VIEW);
		float lift = (1f - ease) * 12f;
		float cx = windowX + windowW * 0.5f;
		float cy = windowY + windowH * 0.5f;
		viewScale = Math.max(0.35f, scale);
		viewCx = cx;
		viewCy = cy;
		viewLift = lift;
		int localMx = Math.round(localX(mouseX));
		int localMy = Math.round(localY(mouseY));

		graphics.pose().pushMatrix();
		graphics.pose().translate(cx, cy + lift);
		graphics.pose().scale(scale, scale);
		graphics.pose().translate(-cx, -cy);
		GuiDraw.exactUnits = viewScale;
		try {

		window(graphics);
		hits.add(new Hit(windowX, windowY, windowW, windowH, () -> { }));

		drawHeader(graphics, font, localMx, localMy);
		drawRail(graphics, font, localMx, localMy);
		float t = Utils.easeOutCubic(tabAnim);
		float slide = (1f - t) * 8f;
		graphics.pose().pushMatrix();
		graphics.pose().translate(0f, slide);
		// Under the open profile list nothing is hovered.
		drawBody(graphics, font, profileList ? -9999 : localMx, Math.round(localMy - slide));
		graphics.pose().popMatrix();
		if (t < 0.999f) {
			// Fades the new tab in by covering it with the window colour.
			GuiDraw.fill(graphics, windowX + RAIL + 1, windowY + TOP + 1, windowW - RAIL - 2, windowH - TOP - 3, StageUi.fade(SignatureLook.BG, (1f - t) * 0.92f));
		}
		if (profileList) {
			drawProfileList(graphics, font, localMx, localMy);
		}
		if (ease < 0.999f) {
			GuiDraw.roundedFine(graphics, windowX, windowY, windowW, windowH, StageUi.R, StageUi.fade(SignatureLook.BG, (1f - ease) * 0.95f));
		}
		} finally {
			GuiDraw.exactUnits = 0f;
		}
		savedTab = tab;
		SAVED_SCROLL.put(tab, listScroll);
		savedPane = paneName;
		savedPage = itemPage;

		graphics.pose().popMatrix();

		if (hoverStack != null && !hoverStack.isEmpty()) {
			graphics.setTooltipForNextFrame(font, hoverStack, mouseX, mouseY);
		} else if (!tooltip.isBlank()) {
			drawTooltip(graphics, font, tooltip.split("\n"), mouseX, mouseY);
		}
	}

	/** A text tooltip in the menu's look and at the viewer's size: the first line is the title. */
	private void drawTooltip(GuiGraphicsExtractor graphics, Font font, String[] lines, int mouseX, int mouseY) {
		int w = 0;
		for (String line : lines) {
			w = Math.max(w, inkWidth(font, line));
		}
		float rowH = 11f;
		float title = lines.length > 1 ? 4f : 0f;
		float h = lines.length * rowH + title - 2f;
		float scale = viewScale;
		float pad = 6f;
		// In screen units: beside the mouse, on the other side of it at the right edge.
		float x = mouseX + 10f;
		if (x + (w + pad) * scale > width - 2f) {
			x = mouseX - 8f - (w + pad) * scale;
		}
		x = Math.max(2f + pad * scale, x);
		float y = Mth.clamp(mouseY - 8f, 2f + pad * scale, Math.max(2f + pad * scale, height - 2f - (h + pad) * scale));
		graphics.nextStratum();
		graphics.pose().pushMatrix();
		graphics.pose().translate(x, y);
		graphics.pose().scale(scale, scale);
		GuiDraw.exactUnits = scale;
		try {
			dev.stray.client.render.TooltipStyle.stray(graphics, 0, 0, w, h, lines.length > 1 ? rowH : 0);
			float ty = 0f;
			for (int i = 0; i < lines.length; i++) {
				ink(graphics, font, lines[i], 0, ty, i == 0 ? StageUi.TEXT : SignatureLook.SOFT);
				ty += rowH + (i == 0 ? title : 0f);
			}
		} finally {
			GuiDraw.exactUnits = 0f;
			graphics.pose().popMatrix();
		}
	}

	private void window(GuiGraphicsExtractor graphics) {
		float r = SignatureLook.WINDOW_R;
		ShadowLook.shadow(graphics, windowX, windowY, windowW, windowH, r, 18, Math.round(0x90 * appear));
		SignatureLook.glassBackdrop(graphics, windowX, windowY, windowW, windowH, r, 1f);
		GuiDraw.roundedFine(graphics, windowX, windowY, windowW, windowH, r, SignatureLook.glassFill(SignatureLook.BG));
		SignatureMenu.accentLine(graphics, windowX, windowY, windowW, TOP - ACCENT);
		GuiDraw.fillSmooth(graphics, windowX, windowY + TOP - GuiDraw.pixel(), windowW, GuiDraw.pixel(), SignatureLook.LINE);
		GuiDraw.fillSmooth(graphics, windowX + RAIL, windowY + TOP, GuiDraw.pixel(), windowH - TOP, SignatureLook.LINE);
		GuiDraw.hairline(graphics, windowX, windowY, windowW, windowH, r, SignatureLook.LINE);
	}

	/** "stray. / Profile / name", the profile dropdown, and on the right the search, reload and close. */
	private void drawHeader(GuiGraphicsExtractor graphics, Font font, int mouseX, int mouseY) {
		ProfileViewer.Snapshot snap = ProfileViewer.snapshot();
		float bar = windowY + ACCENT;
		float barH = TOP - ACCENT;
		float cy = bar + (barH - 18) * 0.5f;
		float textY = GuiDraw.middle(bar, barH);

		float right = windowX + windowW - 8 - 18;
		headerButton(graphics, font, right, cy, mouseX, mouseY, MenuFont.CROSS, "Close", this::onClose);
		float reloadW = inkWidth(font, "Reload") + 12;
		right -= reloadW + 2;
		chip(graphics, font, right, cy, reloadW, mouseX, mouseY, "Reload", this::load);
		float fieldW = Math.min(140f, windowW * 0.24f);
		right -= fieldW + 6;
		boolean over = GuiDraw.hovered(mouseX, mouseY, right, cy, fieldW, 18);
		SignatureLook.field(graphics, right, cy, fieldW, 18, over, queryFocused);
		GuiDraw.icon(graphics, font, MenuFont.SEARCH, right + 6, GuiDraw.middle(cy, 18) - 1, StageUi.MUTED);
		boolean selected = queryFocused && !query.isBlank() && TextKeys.isSelected(queryField.key());
		String shown = query.isBlank() ? "Search player" : queryFocused && !selected && (System.currentTimeMillis() / 500) % 2 == 0 ? TextKeys.withCaret(queryField, query) : query;
		String clipped = clip(font, shown, fieldW - 28);
		float queryY = GuiDraw.middle(cy, 18);
		if (selected) {
			// Ctrl+A: the whole name is selected; the next key replaces or deletes it.
			GuiDraw.rounded(graphics, right + 19, queryY - 2, inkWidth(font, clipped) + 2, 12, 2f, Theme.withAlpha(ACC, 0x80));
		}
		ink(graphics, font, clipped, right + 20, queryY, query.isBlank() ? StageUi.MUTED : StageUi.TEXT);
		hits.add(new Hit(right, cy, fieldW, 18, () -> queryFocused = true));

		float x = windowX + 12;
		float titleY = TextMetrics.centered(font, MenuFont.shadowTitle("H"), bar, barH);
		GuiDraw.title(graphics, font, "stray", x, titleY, SignatureLook.TEXT);
		x += GuiDraw.titleWidth(font, "stray");
		GuiDraw.title(graphics, font, ".", x, titleY, ACC);
		x += GuiDraw.titleWidth(font, ".") + 8;
		for (String part : new String[] {"/", "Profile", "/"}) {
			ink(graphics, font, part, x, textY, StageUi.MUTED);
			x += inkWidth(font, part) + 5;
		}
		String name = clip(font, snap.name().isBlank() ? "SkyBlock" : snap.name(), Math.max(20f, right - x - 90));
		ink(graphics, font, name, x, textY, StageUi.TEXT);
		x += inkWidth(font, name) + 8;

		listX = x;
		listW = 0f;
		if (snap.profiles().isEmpty()) {
			profileList = false;
			return;
		}
		ProfileViewer.Profile profile = snap.current();
		boolean mode = ironman(profile);
		String label = profileName(snap, snap.selected());
		listW = inkWidth(font, label) + 26 + (mode ? 13 : 0);
		if (x + listW > right - 4) {
			listW = 0f;
			return;
		}
		boolean hover = GuiDraw.hovered(mouseX, mouseY, x, cy, listW, 18);
		SignatureLook.control(graphics, x, cy, listW, 18, hover, profileList);
		if (mode) {
			paintItem(graphics, font, new ItemStack(Items.IRON_INGOT), x + 5, cy + 3.5f, 11, false);
		}
		ink(graphics, font, label, x + (mode ? 20 : 7), GuiDraw.middle(cy, 18), StageUi.TEXT);
		GuiDraw.icon(graphics, font, MenuFont.CHEVRON, x + listW - 14, GuiDraw.middle(cy, 18) - 1, StageUi.MUTED);
		hits.add(new Hit(x, cy, listW, 18, () -> profileList = !profileList));
	}

	private static String profileName(ProfileViewer.Snapshot snap, int index) {
		String name = snap.profiles().get(index).cuteName();
		return name.isBlank() ? "#" + (index + 1) : name;
	}

	/** The open profile dropdown, over everything else; a click beside it closes it. */
	private void drawProfileList(GuiGraphicsExtractor graphics, Font font, int mouseX, int mouseY) {
		ProfileViewer.Snapshot snap = ProfileViewer.snapshot();
		int n = snap.profiles().size();
		if (n == 0 || listW <= 0f) {
			profileList = false;
			return;
		}
		graphics.nextStratum();
		hits.add(new Hit(windowX, windowY, windowW, windowH, () -> profileList = false));
		float w = listW;
		for (int i = 0; i < n; i++) {
			w = Math.max(w, inkWidth(font, profileName(snap, i)) + 40);
		}
		float y = windowY + TOP - 2;
		float row = 18;
		ShadowLook.shadow(graphics, listX, y, w, n * row + 6, StageUi.CONTROL_R, 10, 0x80);
		GuiDraw.roundedFine(graphics, listX, y, w, n * row + 6, StageUi.CONTROL_R, SignatureLook.RAISED);
		GuiDraw.hairline(graphics, listX, y, w, n * row + 6, StageUi.CONTROL_R, SignatureLook.LINE_HOT);
		for (int i = 0; i < n; i++) {
			float ry = y + 3 + i * row;
			boolean on = i == snap.selected();
			if (GuiDraw.hovered(mouseX, mouseY, listX, ry, w, row)) {
				GuiDraw.roundedFine(graphics, listX + 3, ry, w - 6, row, StageUi.CONTROL_R, SignatureLook.PICKED);
			}
			if (ironman(snap.profiles().get(i))) {
				paintItem(graphics, font, new ItemStack(Items.IRON_INGOT), listX + 6, ry + 3.5f, 11, false);
			}
			ink(graphics, font, profileName(snap, i), listX + 20, GuiDraw.middle(ry, row), on ? ACC : StageUi.TEXT);
			if (snap.profiles().get(i).selected()) {
				// The one they are playing on.
				StageUi.dot(graphics, listX + w - 9, ry + row * 0.5f);
			}
			int index = i;
			hits.add(new Hit(listX, ry, w, row, () -> {
				profileList = false;
				ProfileViewer.select(index);
				tabAnim = 0f;
				listScroll = 0f;
				itemPage = 0;
				wardrobePage = 0;
				selectedPet = -1;
				hotmTree = -1;
			}));
		}
	}

	private void headerButton(GuiGraphicsExtractor graphics, Font font, float x, float y, int mouseX, int mouseY, String glyph, String tip, Runnable click) {
		boolean hover = GuiDraw.hovered(mouseX, mouseY, x, y, 18, 18);
		if (hover) {
			GuiDraw.roundedFine(graphics, x, y, 18, 18, StageUi.CONTROL_R, SignatureLook.PICKED);
			tooltip = tip;
		}
		GuiDraw.icon(graphics, font, glyph, x + (18 - GuiDraw.iconWidth(font, glyph)) * 0.5f, GuiDraw.middle(y, 18) - 1, hover ? StageUi.TEXT : StageUi.MUTED);
		hits.add(new Hit(x, y, 18, 18, click));
	}

	private void drawRail(GuiGraphicsExtractor graphics, Font font, int mouseX, int mouseY) {
		float x = windowX;
		float y = windowY + TOP + 8;
		float w = RAIL;
		float step = Math.min(27f, (windowH - TOP - 14) / Tab.values().length);
		float rowH = step - 2f;
		float target = y + tab.ordinal() * step;
		if (Float.isNaN(railY)) {
			railY = target;
		}
		railY += (target - railY) * (1f - (float) Math.exp(-18f * dt));
		if (Math.abs(target - railY) < 0.2f) {
			railY = target;
		}
		GuiDraw.fillSmooth(graphics, x + 1, railY, w - 1, rowH, SignatureLook.PICKED);
		GuiDraw.fillSmooth(graphics, x + 1, railY, 2, rowH, ACC);
		for (Tab value : Tab.values()) {
			boolean on = tab == value;
			boolean hover = GuiDraw.hovered(mouseX, mouseY, x, y, w, rowH);
			int color = on ? StageUi.TEXT : hover ? SignatureLook.SOFT : soft();
			GuiDraw.icon(graphics, font, value.icon, x + 12, GuiDraw.middle(y, rowH) - 1, on ? ACC : color);
			ink(graphics, font, value.label, x + 28, GuiDraw.middle(y, rowH), color);
			Tab next = value;
			hits.add(new Hit(x, y, w, rowH, () -> {
				if (tab != next) {
					tabAnim = 0f;
					SAVED_SCROLL.put(tab, listScroll);
					listScroll = SAVED_SCROLL.getOrDefault(next, 0f);
				}
				tab = next;
				queryFocused = false;
			}));
			y += step;
		}
	}

	// ---------------------------------------------------------------- shared pieces

	/** Grey text outside the cards: lighter the more see-through the window is, so it reads over bright ground. */
	private static int soft() {
		return PanelLook.lerp(StageUi.MUTED, SignatureLook.SOFT, SignatureLook.glass());
	}

	/** The width {@link #ink} draws a text at. */
	private static int inkWidth(Font font, String text) {
		if (text.indexOf('§') < 0) {
			return GuiDraw.menuWidth(font, text);
		}
		int width = 0;
		for (String part : text.split("§.")) {
			width += part.isEmpty() ? 0 : GuiDraw.menuWidth(font, part);
		}
		return width;
	}

	/** Menu text whose § colours that are too dark for these cards are drawn lighter. */
	private static void ink(GuiGraphicsExtractor graphics, Font font, String text, float x, float y, int color) {
		if (text.indexOf('§') < 0) {
			GuiDraw.menu(graphics, font, text, x, y, color);
			return;
		}
		int now = color;
		int from = 0;
		for (int i = 0; i <= text.length(); i++) {
			if (i < text.length() && (text.charAt(i) != '§' || i + 1 >= text.length())) {
				continue;
			}
			if (i > from) {
				String part = text.substring(from, i);
				GuiDraw.menu(graphics, font, part, x, y, now);
				x += GuiDraw.menuWidth(font, part);
			}
			if (i < text.length()) {
				now = switch (Character.toLowerCase(text.charAt(i + 1))) {
					case '0', '8' -> 0xFF77746E;
					case '1', '9' -> 0xFF8494FF;
					case '2' -> 0xFF55C46A;
					case '3' -> 0xFF3FC1C9;
					case '4' -> 0xFFE8554F;
					case '5' -> 0xFFC678FF;
					case '6' -> 0xFFFFB02E;
					case '7' -> 0xFFA8A59F;
					case 'a' -> 0xFF62E27C;
					case 'b' -> 0xFF5BE3EE;
					case 'c' -> 0xFFFF6B6B;
					case 'd' -> 0xFFFF7DF0;
					case 'e' -> 0xFFFFE45E;
					case 'f' -> StageUi.TEXT;
					case 'r' -> color;
					default -> now;
				};
				from = i + 2;
				i++;
			}
		}
	}

	private static void panel(GuiGraphicsExtractor graphics, float x, float y, float w, float h) {
		SignatureLook.control(graphics, x, y, w, h, false, false);
	}

	private static void bar(GuiGraphicsExtractor graphics, float x, float y, float w, float part, int color) {
		GuiDraw.roundedFine(graphics, x, y, w, 3, 1.5f, SignatureLook.TRACK);
		if (part > 0.005f) {
			GuiDraw.roundedFine(graphics, x, y, Math.max(3f, w * Math.min(1f, part)), 3, 1.5f, color);
		}
	}

	private void drawBody(GuiGraphicsExtractor graphics, Font font, int mouseX, int mouseY) {
		float x = windowX + RAIL;
		float y = windowY + TOP;
		float w = windowW - RAIL;
		float h = windowH - TOP;
		ProfileViewer.Status status = ProfileViewer.status();
		if (status == ProfileViewer.Status.LOADING) {
			ink(graphics, font, "Loading " + (query.isBlank() ? "profile" : query) + "...", x + 12, y + 14, StageUi.MUTED);
			return;
		}
		if (status == ProfileViewer.Status.ERROR) {
			ink(graphics, font, ProfileViewer.error().isBlank() ? "Could not load profile" : ProfileViewer.error(), x + 12, y + 14, Theme.DANGER);
			ink(graphics, font, "Type a name and press Enter, or click ↻", x + 12, y + 30, StageUi.MUTED);
			return;
		}
		ProfileViewer.Snapshot snap = ProfileViewer.snapshot();
		ProfileViewer.Profile profile = snap.current();
		switch (tab) {
			case HOME -> drawHome(graphics, font, mouseX, mouseY, x, y, w, h, snap, profile);
			case GEAR -> drawGear(graphics, font, mouseX, mouseY, x, y, w, h, snap, profile);
			case ITEMS -> drawItems(graphics, font, mouseX, mouseY, x, y, w, h, profile);
			case DUNGEONS -> drawDungeons(graphics, font, mouseX, mouseY, x, y, w, h, profile);
			case MINING -> drawMining(graphics, font, mouseX, mouseY, x, y, w, h, profile);
			case COLLECTIONS -> drawCollections(graphics, font, mouseX, mouseY, x, y, w, h, profile);
			case PETS -> drawPets(graphics, font, mouseX, mouseY, x, y, w, h, profile);
			case GARDEN -> drawGarden(graphics, font, mouseX, mouseY, x, y, w, h, profile);
			case FISHING -> drawFishing(graphics, font, mouseX, mouseY, x, y, w, h, profile);
			case KUUDRA -> drawKuudra(graphics, font, mouseX, mouseY, x, y, w, h, profile);
			case SHARDS -> drawShards(graphics, font, mouseX, mouseY, x, y, w, h, profile);
		}
	}

	private void drawHome(
		GuiGraphicsExtractor graphics,
		Font font,
		int mouseX,
		int mouseY,
		float x,
		float y,
		float w,
		float h,
		ProfileViewer.Snapshot snap,
		ProfileViewer.Profile profile
	) {
		float left = x + PAD;
		float top = y + PAD;
		float innerW = w - PAD * 2;
		float bottom = y + h - PAD;

		// The numbers people look for first.
		float tileW = (innerW - GAP * 3) / 4f;
		float tileH = 44;
		String sb = skyblockLevel(profile);
		int level = profile.skyblockLevel();
		int percent = Math.round(profile.skyblockProgress() * 100f);
		tile(graphics, font, mouseX, mouseY, left, top, tileW, tileH, "SkyBlock level", ProfileViewer.levelColor(level) + level, "",
			"SkyBlock level " + sb + "  (" + percent + "% to next)");
		bar(graphics, left + 8, top + tileH - 9, tileW - 16, profile.skyblockProgress(), ACC);
		tile(graphics, font, mouseX, mouseY, left + tileW + GAP, top, tileW, tileH, "Networth", "§6" + compact(profile.networth()),
			compact(profile.purse()) + " purse, " + compact(profile.bank()) + " bank",
			"Purse " + prettyCoins(profile.purse())
				+ "\nBank " + prettyCoins(profile.bank())
				+ "\nItems " + prettyCoins(profile.itemWorth())
				+ "\nMarket value of gear, storage, accessories, pets, sacks, and coins.");
		ProfileViewer.Dungeon dungeon = profile.dungeons();
		ProfileViewer.Skill played = null;
		for (ProfileViewer.Skill c : dungeon.classes()) {
			if (c.name().equalsIgnoreCase(dungeon.selectedClass())) {
				played = c;
			}
		}
		tile(graphics, font, mouseX, mouseY, left + (tileW + GAP) * 2, top, tileW, tileH, "Catacombs", String.valueOf(dungeon.cata()),
			played == null ? "No class picked" : played.name() + " " + played.level(), "Catacombs level " + dungeon.cata());
		tile(graphics, font, mouseX, mouseY, left + (tileW + GAP) * 3, top, tileW, tileH, "Skill average", trim(profile.skillAverage()),
			profile.fairySouls() + " fairy souls", "Average of the core skills.");
		top += tileH + GAP;

		// Bottom row.
		float rowH = 34;
		if (bottom - top > 190) {
			float ry = bottom - rowH;
			panel(graphics, left, ry, innerW, rowH);
			float cell = innerW / 4f;
			ProfileViewer.Pet pet = activePet(profile.pets());
			if (pet != null) {
				paintItem(graphics, font, petStack(pet), left + 8, ry + 8, 18, false);
			}
			fact(graphics, font, left + (pet == null ? 8 : 32), ry, "Active pet", pet == null ? "None" : clip(font, pet.name(), cell - 62) + " " + pet.level(), pet == null ? StageUi.MUTED : tierColor(pet.tier()));
			if (pet != null && GuiDraw.hovered(mouseX, mouseY, left, ry, cell, rowH)) {
				hoverStack = petStack(pet);
			}
			fact(graphics, font, left + cell + 8, ry, "Kills / deaths", compact(profile.kills()) + " / " + compact(profile.deaths()), StageUi.TEXT);
			if (GuiDraw.hovered(mouseX, mouseY, left + cell, ry, cell, rowH)) {
				tooltip = prettyNumber(profile.kills()) + " kills / " + prettyNumber(profile.deaths()) + " deaths";
			}
			fact(graphics, font, left + cell * 2 + 8, ry, "First join", profile.firstJoin() > 0L ? date(profile.firstJoin()) : "?", StageUi.TEXT);
			if (profile.firstJoin() > 0L && GuiDraw.hovered(mouseX, mouseY, left + cell * 2, ry, cell, rowH)) {
				tooltip = datetime(profile.firstJoin());
			}
			fact(graphics, font, left + cell * 3 + 8, ry, "Cookie buff", profile.cookie() ? "Active" : "Inactive", profile.cookie() ? GREEN : StageUi.MUTED);
			bottom = ry - GAP;
		}

		// The player, then skills over slayers.
		float midH = bottom - top;
		float modelW = Mth.clamp(innerW * 0.30f, 110f, 200f);
		panel(graphics, left, top, modelW, midH);
		drawPlayer(graphics, font, left, top, modelW, midH, snap, profile);

		float sx = left + modelW + GAP;
		float sw = innerW - modelW - GAP;
		int skillRows = (profile.skills().size() + 2) / 3;
		int slayerRows = (profile.slayers().size() + 2) / 3;
		float head = 24;
		float line = Mth.clamp((midH - GAP - head * 2 - 4) / Math.max(1, skillRows + slayerRows), 16f, 40f);
		float skillsH = head + skillRows * line + 2;
		panel(graphics, sx, top, sw, skillsH);
		sectionTitle(graphics, font, sx + 8, top + 6, sw - 16, new ItemStack(Items.DIAMOND_SWORD), "Skills");
		float colW = (sw - 16 - 28) / 3f;
		for (int i = 0; i < profile.skills().size(); i++) {
			ProfileViewer.Skill skill = profile.skills().get(i);
			boolean max = skill.level() >= skill.cap();
			levelRow(graphics, font, mouseX, mouseY, sx + 8 + (i % 3) * (colW + 14), top + head + (i / 3) * line, colW, line, skillIcon(skill.name()),
				skill.name(), skill.level(), max ? 1f : skill.progress(), max ? GOLD : ACC,
				skill.name() + "  " + skill.level() + " / " + skill.cap() + "\n" + prettyNumber((long) skill.xp()) + " xp"
					+ (max ? "" : "\n" + Math.round(skill.progress() * 100f) + "% to " + (skill.level() + 1)));
		}
		float slayerY = top + skillsH + GAP;
		float slayersH = bottom - slayerY;
		if (slayersH < head + slayerRows * line) {
			return;
		}
		panel(graphics, sx, slayerY, sw, slayersH);
		sectionTitle(graphics, font, sx + 8, slayerY + 6, sw - 16, new ItemStack(Items.ROTTEN_FLESH), "Slayers");
		for (int i = 0; i < profile.slayers().size(); i++) {
			ProfileViewer.Slayer slayer = profile.slayers().get(i);
			int[] table = ProfileViewer.slayerTable(slayer.name());
			boolean max = table == null || slayer.level() >= table.length;
			float part = 1f;
			String next = "\nMaxed";
			if (!max) {
				double from = slayer.level() == 0 ? 0 : table[slayer.level() - 1];
				double goal = table[slayer.level()];
				part = (float) Mth.clamp((slayer.xp() - from) / Math.max(1, goal - from), 0, 1);
				next = "\n" + prettyNumber((long) (goal - slayer.xp())) + " xp to " + (slayer.level() + 1);
			}
			levelRow(graphics, font, mouseX, mouseY, sx + 8 + (i % 3) * (colW + 14), slayerY + head + (i / 3) * line, colW, line, slayerIcon(slayer.name()),
				slayer.name(), slayer.level(), part, max ? GOLD : ACC, slayer.name() + "  " + slayer.level() + "\n" + prettyNumber((long) slayer.xp()) + " xp" + next);
		}
	}

	private static ProfileViewer.Pet activePet(List<ProfileViewer.Pet> pets) {
		for (ProfileViewer.Pet pet : pets) {
			if (pet.active()) {
				return pet;
			}
		}
		return null;
	}

	/** A card with a small label, one big value and a line under it. */
	private void tile(GuiGraphicsExtractor graphics, Font font, int mouseX, int mouseY, float x, float y, float w, float h, String label, String value, String sub, String tip) {
		boolean hover = GuiDraw.hovered(mouseX, mouseY, x, y, w, h);
		SignatureLook.control(graphics, x, y, w, h, hover, false);
		GuiDraw.small(graphics, font, label, x + 8, y + 6, StageUi.MUTED);
		graphics.pose().pushMatrix();
		graphics.pose().translate(x + 8, y + 15);
		graphics.pose().scale(1.5f, 1.5f);
		ink(graphics, font, value, 0, 0, StageUi.TEXT);
		graphics.pose().popMatrix();
		if (!sub.isEmpty()) {
			GuiDraw.small(graphics, font, clipSmall(font, sub, w - 16), x + 8, y + h - 12, StageUi.MUTED);
		}
		if (hover) {
			tooltip = tip;
		}
	}

	private static void fact(GuiGraphicsExtractor graphics, Font font, float x, float y, String label, String value, int color) {
		GuiDraw.small(graphics, font, label, x, y + 7, StageUi.MUTED);
		ink(graphics, font, value, x, y + 18, color);
	}

	/** Icon, name and level over a progress bar. */
	private void levelRow(GuiGraphicsExtractor graphics, Font font, int mouseX, int mouseY, float x, float y, float w, float h, ItemStack icon, String name, int level, float part, int color, String tip) {
		if (GuiDraw.hovered(mouseX, mouseY, x - 4, y, w + 8, h - 2)) {
			GuiDraw.roundedFine(graphics, x - 4, y, w + 8, h - 2, StageUi.CONTROL_R, SignatureLook.PICKED);
			tooltip = tip;
		}
		float cy = y + (h - 2 - 16) * 0.5f;
		paintItem(graphics, font, icon, x, cy, 16, false);
		String value = String.valueOf(level);
		float vw = inkWidth(font, value);
		ink(graphics, font, clip(font, name, w - 24 - vw - 4), x + 21, cy, StageUi.MUTED);
		ink(graphics, font, value, x + w - vw, cy, StageUi.TEXT);
		bar(graphics, x + 21, cy + 12, w - 21, part, color);
	}

	private static String clipSmall(Font font, String text, float max) {
		return GuiDraw.ellipsize(font, text, max, true);
	}

	private void drawPlayer(GuiGraphicsExtractor graphics, Font font, float x, float y, float w, float h, ProfileViewer.Snapshot snap, ProfileViewer.Profile profile) {
		float modelY = y + 20;
		float modelH = h - 32;
		float size = 110f;
		StageUi.floor(graphics, x + w * 0.5f, PlayerPreview.equippedFeet(modelY, w - 4, modelH, size, snap.uuid()), Math.min(64f, w * 0.3f));
		hits.add(new Hit(x, y, w, h, () -> rotating = true));
		PlayerPreview.Drawn drawn = PlayerPreview.drawEquipped(graphics, x + 2, modelY, w - 4, modelH, yaw, 0f,
			new PlayerPreview.View(viewScale, viewCx, viewCy, viewLift), gearOf(profile.armor()), size, skinOf(snap), snap.uuid());
		if (drawn == null) {
			String name = snap.name().isBlank() ? "?" : snap.name();
			GuiDraw.title(graphics, font, name.substring(0, 1).toUpperCase(Locale.ROOT), x + w * 0.5f - 6, y + h * 0.45f, ACC);
		}
		drawNametag(graphics, font, x + w * 0.5f, y + 8, nametag(snap, profile), snap);
	}

	/** The name over the model, with their NoammAddons badges in front of it. */
	private static void drawNametag(GuiGraphicsExtractor graphics, Font font, float x, float y, Component tag, ProfileViewer.Snapshot snap) {
		NoammCosmetics.Look noamm = NoammCosmetics.get(snap.uuid());
		List<net.minecraft.resources.Identifier> badges = noamm == null ? List.of() : noamm.badges();
		float shift = badges.size() * 11 * 0.5f;
		NametagRenderer.drawVanilla(graphics, font, x + shift, y, tag);
		int left = Math.round(x + shift - font.width(MenuFont.vanilla(tag)) * 0.5f) - 1 - badges.size() * 11;
		for (net.minecraft.resources.Identifier badge : badges) {
			graphics.blit(RenderPipelines.GUI_TEXTURED, badge, left, Math.round(y) - 1, 0f, 0f, 10, 10, 1, 1, 1, 1);
			left += 11;
		}
	}

	/** Their skin as others see it: Stray's own skin and cape cosmetics included. */
	private PlayerSkin skinOf(ProfileViewer.Snapshot snap) {
		PlayerSkin skin = accountSkin(snap);
		if (skin == null || minecraft.player != null && minecraft.player.getUUID().equals(snap.uuid())) {
			return skin;
		}
		ShopCape.lookUp(snap.uuid());
		ShopCape.seen(snap.uuid());
		return ShopCape.patch(snap.uuid(), ShopSkin.patch(snap.uuid(), skin));
	}

	private PlayerSkin accountSkin(ProfileViewer.Snapshot snap) {
		if (minecraft == null) {
			return null;
		}
		if (minecraft.player != null && snap.uuid() != null && minecraft.player.getUUID().equals(snap.uuid())) {
			return minecraft.player.getSkin();
		}
		if (snap.uuid() == null) {
			return null;
		}
		String name = snap.name() == null || snap.name().isBlank() ? "Player" : snap.name();
		String value = snap.skinValue();
		if (value != null && !value.isBlank()) {
			String signature = snap.skinSignature();
			Property textures = signature == null || signature.isBlank()
				? new Property("textures", value)
				: new Property("textures", value, signature);
			PropertyMap properties = new PropertyMap(ImmutableMultimap.of("textures", textures));
			return minecraft.getSkinManager()
				.createLookup(new GameProfile(snap.uuid(), name, properties), signature != null && !signature.isBlank())
				.get();
		}
		return minecraft.getSkinManager().createLookup(new GameProfile(snap.uuid(), name), false).get();
	}

	private void drawDungeons(
		GuiGraphicsExtractor graphics,
		Font font,
		int mouseX,
		int mouseY,
		float x,
		float y,
		float w,
		float h,
		ProfileViewer.Profile profile
	) {
		ProfileViewer.Dungeon dungeon = profile.dungeons();
		panel(graphics, x + PAD, y + PAD, (w - PAD * 2) * 0.42f, 44);
		float left = x + PAD;
		float right = x + w - PAD;
		float innerW = right - left;
		float top = y + PAD;

		// Hero: Catacombs level with its progress to the next level.
		float heroW = innerW * 0.42f;
		paintItem(graphics, font, sky("GOLD_BONZO_HEAD"), left + 8, top + 9, 26, false);
		GuiDraw.small(graphics, font, "Catacombs", left + 42, top + 6, StageUi.MUTED);
		boolean cataMax = dungeon.cata() >= 50;
		String level = String.valueOf(dungeon.cata());
		graphics.pose().pushMatrix();
		graphics.pose().translate(left + 42, top + 15);
		graphics.pose().scale(1.5f, 1.5f);
		ink(graphics, font, level, 0, 0, StageUi.TEXT);
		graphics.pose().popMatrix();
		String pct = cataMax ? "Maxed" : Math.round(dungeon.progress() * 100f) + "% to " + (dungeon.cata() + 1);
		GuiDraw.small(graphics, font, pct, left + heroW - 8 - GuiDraw.smallWidth(font, pct), top + 20, StageUi.MUTED);
		bar(graphics, left + 42, top + 34, heroW - 50, cataMax ? 1f : dungeon.progress(), GOLD);

		// Stat tiles to the right of the hero.
		String avg = dungeon.runs() <= 0 ? "—" : trim(dungeon.secrets() / (double) dungeon.runs());
		double classSum = 0;
		for (ProfileViewer.Skill c : dungeon.classes()) {
			classSum += c.level();
		}
		String classAvg = dungeon.classes().isEmpty() ? "—" : trim(classSum / dungeon.classes().size());
		String[][] tiles = {
			{"Secrets", compact(dungeon.secrets()), prettyNumber(dungeon.secrets()) + " secrets found"},
			{"Per run", avg, dungeon.runs() <= 0 ? "No runs yet." : avg + " secrets per completed run"},
			{"Runs", compact(dungeon.runs()), prettyNumber(dungeon.runs()) + " floor completions"},
			{"Class average", classAvg, "Average of the five class levels"}
		};
		float tilesX = left + heroW + GAP;
		float tileW = (right - tilesX - GAP * 3) / 4f;
		for (int i = 0; i < tiles.length; i++) {
			tile(graphics, font, mouseX, mouseY, tilesX + i * (tileW + GAP), top, tileW, 44, tiles[i][0], tiles[i][1], "", tiles[i][2]);
		}

		// Classes: one compact card each, the selected class marked.
		float cy = top + 44 + GAP;
		List<ProfileViewer.Skill> classes = dungeon.classes();
		int n = Math.max(1, classes.size());
		float gap = GAP;
		float cardW = (innerW - gap * (n - 1)) / n;
		for (int i = 0; i < classes.size(); i++) {
			ProfileViewer.Skill c = classes.get(i);
			float cx = left + i * (cardW + gap);
			boolean selected = c.name().equalsIgnoreCase(dungeon.selectedClass());
			boolean hover = GuiDraw.hovered(mouseX, mouseY, cx, cy, cardW, 34);
			SignatureLook.control(graphics, cx, cy, cardW, 34, hover, selected);
			paintItem(graphics, font, classIcon(c.name()), cx + 7, cy + 9, 16, false);
			String lvl = String.valueOf(c.level());
			ink(graphics, font, clip(font, c.name(), cardW - 38 - inkWidth(font, lvl)), cx + 28, cy + 8, selected ? StageUi.TEXT : StageUi.MUTED);
			ink(graphics, font, lvl, cx + cardW - 8 - inkWidth(font, lvl), cy + 8, StageUi.TEXT);
			bar(graphics, cx + 28, cy + 22, cardW - 36, c.level() >= 50 ? 1f : c.progress(), c.level() >= 50 ? GOLD : ACC);
			if (hover) {
				tooltip = c.name() + "  " + c.level() + "\n" + prettyNumber((long) c.xp()) + " xp"
					+ (c.level() >= 50 ? "" : "\n" + Math.round(c.progress() * 100f) + "% to " + (c.level() + 1))
					+ (selected ? "\nSelected class" : "");
			}
		}

		// Floors: one mode at a time, as a table with run bars.
		float fy = cy + 34 + GAP;
		panel(graphics, left, fy, innerW, y + h - PAD - fy);
		fy += 7;
		float chipX = left + 8;
		chipX = paneChip(graphics, font, mouseX, mouseY, chipX, fy, "Catacombs", !dungeonMaster && !dungeonCalc, () -> dungeonPane(false, false));
		chipX = paneChip(graphics, font, mouseX, mouseY, chipX, fy, "Master Mode", dungeonMaster && !dungeonCalc, () -> dungeonPane(true, false));
		paneChip(graphics, font, mouseX, mouseY, chipX, fy, "Calculator", dungeonCalc, () -> dungeonPane(dungeonMaster, true));
		fy += 22;
		if (dungeonCalc) {
			drawCalculator(graphics, font, mouseX, mouseY, left + 8, fy + 2, innerW - 16, y + h - PAD - 5, profile);
			return;
		}
		drawFloors(graphics, font, mouseX, mouseY, left + 8, fy + 2, innerW - 16, y + h - PAD - 5, dungeonMaster ? dungeon.master() : dungeon.normal(), dungeonMaster);
	}

	private void dungeonPane(boolean master, boolean calc) {
		if (dungeonMaster != master || dungeonCalc != calc) {
			tabAnim = 0.35f;
		}
		dungeonMaster = master;
		dungeonCalc = calc;
	}

	/** Runs of each floor until a Catacombs level and a class level, with the player's own bonuses. */
	private void drawCalculator(GuiGraphicsExtractor graphics, Font font, int mouseX, int mouseY, float x, float y, float w, float maxY, ProfileViewer.Profile profile) {
		ProfileViewer.Dungeon dungeon = profile.dungeons();
		long now = System.currentTimeMillis();
		if (bonus == null || bonusOf != profile || now - bonusAt > 2000L) {
			bonus = DungeonXp.bonus(profile);
			bonusOf = profile;
			bonusAt = now;
		}
		String name = calcClass != null ? calcClass : dungeon.selectedClass();
		ProfileViewer.Skill skill = null;
		for (ProfileViewer.Skill c : dungeon.classes()) {
			if (skill == null || c.name().equalsIgnoreCase(name)) {
				skill = c;
			}
		}
		if (skill == null) {
			ink(graphics, font, "No dungeon data on this profile.", x, y + 4, StageUi.MUTED);
			return;
		}
		int perk = dungeon.classPerks().getOrDefault(skill.name(), 0);
		double event = number(calcEvent, 0) / 100.0;
		int cataTarget = number(calcCata, nextGoal(dungeon.cata()));
		int classTarget = number(calcLevel, nextGoal(skill.level()));
		double cataLeft = Math.max(0, ProfileViewer.dungeonXp(cataTarget) - dungeon.xp());
		double classLeft = Math.max(0, ProfileViewer.dungeonXp(classTarget) - skill.xp());

		float half = (w - 12) * 0.5f;
		float right = x + half + 12;
		// Left: the Catacombs goal and the event boost. Right: the class and its goal.
		float labels = Math.max(inkWidth(font, "Catacombs level"), inkWidth(font, "Event XP boost %")) + 8;
		calcField(graphics, font, mouseX, mouseY, x + labels, y, calcCataField, String.valueOf(cataTarget));
		ink(graphics, font, "Catacombs level", x, GuiDraw.middle(y, 16), StageUi.TEXT);
		ink(graphics, font, left(cataLeft), x + labels + 44, GuiDraw.middle(y, 16), StageUi.MUTED);
		float second = y + 20;
		calcField(graphics, font, mouseX, mouseY, x + labels, second, calcEventField, "0");
		ink(graphics, font, "Event XP boost %", x, GuiDraw.middle(second, 16), StageUi.TEXT);
		if (GuiDraw.hovered(mouseX, mouseY, x, second, labels + 38, 16)) {
			tooltip = "Event XP boost\nExtra dungeon XP from an event or mayor, 30 for +30%\nMultiplies Catacombs XP, adds to the other class bonuses";
		}
		float cx = right;
		for (ProfileViewer.Skill c : dungeon.classes()) {
			cx = paneChip(graphics, font, mouseX, mouseY, cx, y, c.name(), c == skill, () -> calcClass = c.name());
		}
		float classLabel = inkWidth(font, "Berserk level") + 8;
		ink(graphics, font, skill.name() + " level", right, GuiDraw.middle(second, 16), StageUi.TEXT);
		calcField(graphics, font, mouseX, mouseY, right + classLabel, second, calcLevelField, String.valueOf(classTarget));
		ink(graphics, font, left(classLeft), right + classLabel + 44, GuiDraw.middle(second, 16), StageUi.MUTED);

		float ty = second + 24;
		float foot = maxY - 11;
		calcTable(graphics, font, mouseX, mouseY, x, ty, half, foot, DungeonXp.NORMAL, dungeon.normal(), skill.name(), perk, event, cataLeft, classLeft);
		calcTable(graphics, font, mouseX, mouseY, right, ty, half, foot, DungeonXp.MASTER, dungeon.master(), skill.name(), perk, event, cataLeft, classLeft);

		String counted = String.format(Locale.ROOT, "S+ runs, playing %s, with your bonuses: +%s%% Catacombs, +%s%% class. Not counted: the extra XP of the first 5 runs a day.",
			skill.name(), trim(bonus.cata() * 100), trim(bonus.classes(perk) * 100));
		GuiDraw.small(graphics, font, clipSmall(font, counted, w), x, foot + 2, StageUi.MUTED);
		if (GuiDraw.hovered(mouseX, mouseY, x, foot, w, 11)) {
			List<String> found = bonus.lines(skill.name(), perk);
			tooltip = "Bonuses found on this profile\n" + (found.isEmpty() ? "None" : String.join("\n", found));
		}
	}

	private void calcTable(GuiGraphicsExtractor graphics, Font font, int mouseX, int mouseY, float x, float y, float w, float maxY, List<DungeonXp.Floor> floors,
			List<ProfileViewer.Floor> done, String className, int perk, double event, double cataLeft, double classLeft) {
		float cataEnd = x + w * 0.64f;
		float classEnd = x + w - 6;
		StageUi.label(graphics, font, "Floor", x + 4, y, StageUi.MUTED);
		StageUi.label(graphics, font, "Catacombs runs", cataEnd - StageUi.labelWidth(font, "Catacombs runs"), y, StageUi.MUTED);
		StageUi.label(graphics, font, className + " runs", classEnd - StageUi.labelWidth(font, className + " runs"), y, StageUi.MUTED);
		y += 11;
		float row = Mth.clamp((maxY - y) / floors.size(), 13f, 22f);
		for (int i = 0; i < floors.size(); i++) {
			DungeonXp.Floor floor = floors.get(i);
			float fy = y + i * row;
			int completions = 0;
			for (ProfileViewer.Floor f : done) {
				if (f.name().equals(floor.name())) {
					completions = f.completions();
				}
			}
			boolean hover = GuiDraw.hovered(mouseX, mouseY, x, fy, w, row - 1);
			if (hover || i % 2 == 0) {
				GuiDraw.roundedFine(graphics, x, fy, w, row - 1, StageUi.CONTROL_R, hover ? StageUi.CHIP_HOVER : 0x07FFFFFF);
			}
			if (hover) {
				tooltip = floor.name() + "  " + prettyNumber(completions) + " runs done"
					+ "\nCatacombs XP per run  " + prettyNumber(Math.round(DungeonXp.cata(floor, completions, bonus, event)))
					+ "\n" + className + " XP per run  " + prettyNumber(Math.round(DungeonXp.classes(floor, bonus, perk, event)))
					+ (completions < floor.cap() ? "\nCatacombs XP grows until " + floor.cap() + " runs" : "");
			}
			float icon = Math.min(16f, row - 3f);
			float mid = GuiDraw.middle(fy, row - 1);
			paintItem(graphics, font, floorIcon(floor.name(), floor.name().startsWith("M")), x + 3, fy + (row - 1 - icon) * 0.5f, icon, false);
			ink(graphics, font, floor.name(), x + 6 + icon, mid, StageUi.TEXT);
			String cata = cataLeft <= 0 ? "done" : prettyNumber(DungeonXp.cataRuns(floor, completions, bonus, event, cataLeft));
			String cls = classLeft <= 0 ? "done" : prettyNumber(DungeonXp.classRuns(floor, bonus, perk, event, classLeft));
			ink(graphics, font, cata, cataEnd - inkWidth(font, cata), mid, cataLeft <= 0 ? StageUi.MUTED : GOLD);
			ink(graphics, font, cls, classEnd - inkWidth(font, cls), mid, classLeft <= 0 ? StageUi.MUTED : StageUi.TEXT);
		}
	}

	private void calcField(GuiGraphicsExtractor graphics, Font font, int mouseX, int mouseY, float x, float y, TextKeys.Field field, String placeholder) {
		boolean focus = calcFocus == field;
		String value = field.get().get();
		SignatureLook.field(graphics, x, y, 38, 16, GuiDraw.hovered(mouseX, mouseY, x, y, 38, 16), focus);
		if (focus) {
			TextKeys.mark(graphics, field.key(), x, y, 38, 16);
		}
		boolean blink = focus && (now500() || value.isEmpty());
		String shown = value.isEmpty() && !focus ? placeholder : blink ? TextKeys.shown(field.key(), value, true) : value;
		ink(graphics, font, shown, x + 7, GuiDraw.middle(y, 16), value.isEmpty() ? StageUi.MUTED : StageUi.TEXT);
		hits.add(new Hit(x, y, 38, 16, () -> {
			calcFocus = field;
			TextKeys.select(field);
		}));
	}

	private static boolean now500() {
		return (System.currentTimeMillis() / 500) % 2 == 0;
	}

	private static String left(double xp) {
		return xp <= 0 ? "reached" : compact(xp) + " XP to go";
	}

	/** What the calculator aims for until you type a level: 50, past that the next one. */
	private static int nextGoal(int level) {
		return level < 50 ? 50 : level + 1;
	}

	private static String digits(String raw) {
		return raw.replaceAll("[^0-9]", "");
	}

	private static int number(String value, int fallback) {
		return value.isEmpty() ? fallback : Integer.parseInt(value);
	}

	private void drawFloors(
		GuiGraphicsExtractor graphics,
		Font font,
		int mouseX,
		int mouseY,
		float x,
		float y,
		float w,
		float maxY,
		List<ProfileViewer.Floor> floors,
		boolean master
	) {
		if (floors.isEmpty()) {
			ink(graphics, font, master ? "No Master Mode runs yet." : "No Catacombs runs yet.", x, y + 4, StageUi.MUTED);
			return;
		}
		float colRuns = x + w * 0.30f;
		float colS = x + w * 0.62f;
		float colSPlus = x + w * 0.82f;
		StageUi.label(graphics, font, "Floor", x + 4, y, StageUi.MUTED);
		StageUi.label(graphics, font, "Runs", colRuns, y, StageUi.MUTED);
		StageUi.label(graphics, font, "Best S", colS, y, StageUi.MUTED);
		StageUi.label(graphics, font, "Best S+", colSPlus, y, StageUi.MUTED);
		y += 11;
		int most = 1;
		for (ProfileViewer.Floor floor : floors) {
			most = Math.max(most, floor.completions());
		}
		float avail = maxY - y;
		float row = Mth.clamp(avail / Math.max(1, floors.size()), 13f, 26f);
		for (int i = 0; i < floors.size(); i++) {
			float fy = y + i * row;
			if (fy + row > maxY + 1) {
				break;
			}
			ProfileViewer.Floor floor = floors.get(i);
			boolean hover = GuiDraw.hovered(mouseX, mouseY, x, fy, w, row - 1);
			if (hover || i % 2 == 0) {
				GuiDraw.roundedFine(graphics, x, fy, w, row - 1, StageUi.CONTROL_R, hover ? StageUi.CHIP_HOVER : 0x07FFFFFF);
			}
			if (hover) {
				tooltip = floor.name() + "  " + prettyNumber(floor.completions()) + " runs"
					+ "\nBest S  " + clock(floor.bestS())
					+ "\nBest S+  " + clock(floor.bestSPlus());
			}
			float icon = Math.min(16f, row - 3f);
			paintItem(graphics, font, floorIcon(floor.name(), master), x + 3, fy + (row - 1 - icon) * 0.5f, icon, false);
			ink(graphics, font, "E".equals(floor.name()) ? "Entrance" : floor.name(), x + 6 + icon, GuiDraw.middle(fy, row - 1), StageUi.TEXT);
			String runs = prettyNumber(floor.completions());
			ink(graphics, font, runs, colRuns, GuiDraw.middle(fy, row - 1), StageUi.TEXT);
			float barX = colRuns + inkWidth(font, runs) + 6;
			float barMax = colS - 10 - barX;
			if (barMax > 8 && floor.completions() > 0) {
				GuiDraw.roundedFine(graphics, barX, fy + row * 0.5f - 1.5f, Math.max(2f, barMax * floor.completions() / (float) most), 2.5f, 1.25f, master ? 0xFFE05A5A : 0xFFE0B04A);
			}
			String s = clock(floor.bestS());
			String sp = clock(floor.bestSPlus());
			ink(graphics, font, s, colS, GuiDraw.middle(fy, row - 1), "—".equals(s) ? StageUi.MUTED : StageUi.MUTED);
			ink(graphics, font, sp, colSPlus, GuiDraw.middle(fy, row - 1), "—".equals(sp) ? StageUi.MUTED : 0xFFE7B0FF);
		}
	}

	// ---------------------------------------------------------------- Garden and Fishing
	// Portions of this code are from the SkyBlockPv mod: the information shown follows its
	// FarmingScreen and FishingScreen (licence in licenses/skyblockpv/).

	private static final float LINE_H = 15f;
	private final java.util.Map<String, ItemStack> iconCache = new java.util.HashMap<>();

	private ItemStack icon(String query, ItemStack fallback) {
		return iconCache.computeIfAbsent(query, q -> {
			ItemStack stack = ItemIds.resolve(q).stack();
			return stack == null || stack.isEmpty() ? fallback : stack;
		});
	}

	/** One "Label: value" line; the tooltip shows on hover. */
	private float statLine(GuiGraphicsExtractor graphics, Font font, int mouseX, int mouseY, float x, float y, float w, String label, String value, String tip) {
		if (GuiDraw.hovered(mouseX, mouseY, x, y, w, LINE_H)) {
			GuiDraw.rounded(graphics, x - 2, y, w + 4, LINE_H, 3, 0x10FFFFFF);
			if (tip != null && !tip.isBlank()) {
				tooltip = tip;
			}
		}
		ink(graphics, font, label, x, y + 3, StageUi.MUTED);
		ink(graphics, font, value, x + w - inkWidth(font, value), y + 3, StageUi.TEXT);
		return y + LINE_H;
	}

	/** Three cards side by side; returns the inner x and width of each. */
	private static float[] columns(GuiGraphicsExtractor graphics, float x, float y, float w, float h, float first, float second) {
		float room = w - PAD * 2 - GAP * 2;
		float[] widths = {room * first, room * second, room * (1f - first - second)};
		float[] out = new float[6];
		float cx = x + PAD;
		for (int i = 0; i < 3; i++) {
			panel(graphics, cx, y + PAD, widths[i], h - PAD * 2);
			out[i * 2] = cx + 8;
			out[i * 2 + 1] = widths[i] - 16;
			cx += widths[i] + GAP;
		}
		return out;
	}

	private static String outOf(int have, int max) {
		return (have >= max ? "§a" : "§c") + have + "§7/" + max;
	}

	private void drawGarden(GuiGraphicsExtractor graphics, Font font, int mouseX, int mouseY, float x, float y, float w, float h, ProfileViewer.Profile profile) {
		dev.stray.client.profile.GardenFishing.Info info = dev.stray.client.profile.GardenFishing.info(profile.id());
		if (info == null) {
			ink(graphics, font, "No garden data for this profile.", x + 12, y + 14, StageUi.MUTED);
			return;
		}
		dev.stray.client.profile.GardenFishing.Garden garden = dev.stray.client.profile.GardenFishing.garden(profile.id());
		dev.stray.client.profile.GardenFishing.Jacob jacob = info.jacob();
		float[] cols = columns(graphics, x, y, w, h, 0.28f, 0.44f);
		float colA = cols[0];
		float wA = cols[1];
		float colB = cols[2];
		float wB = cols[3];
		float colC = cols[4];
		float wC = cols[5];
		y += PAD;
		h -= PAD * 2;

		// Information
		float cy = y + 6;
		sectionTitle(graphics, font, colA, cy, wA, new ItemStack(Items.OAK_SIGN), "Information");
		cy += 20;
		cy = statLine(graphics, font, mouseX, mouseY, colA, cy, wA, "Copper", "§c" + prettyNumber(info.copper()), null);
		if (garden == null) {
			cy = statLine(graphics, font, mouseX, mouseY, colA, cy, wA, "Garden Level", "§7...", "Loading the garden...");
		} else if (garden.ok()) {
			int level = dev.stray.client.profile.GardenFishing.gardenLevel(garden.xp());
			long[] xp = dev.stray.client.profile.GardenFishing.GARDEN_XP;
			String tip;
			if (level > xp.length) {
				tip = "Max level\nTotal xp: " + prettyNumber(garden.xp());
			} else {
				long from = level >= 2 ? xp[level - 2] : 0L;
				long to = xp[level - 1];
				tip = "To level " + (level + 1) + ": " + prettyNumber(garden.xp() - from) + "/" + prettyNumber(to - from)
					+ "\nTo max: " + prettyNumber(garden.xp()) + "/" + prettyNumber(xp[xp.length - 1]);
			}
			cy = statLine(graphics, font, mouseX, mouseY, colA, cy, wA, "Garden Level", "§2" + level, tip);
		} else {
			cy = statLine(graphics, font, mouseX, mouseY, colA, cy, wA, "Garden Level", "§c?", "Couldn't load the garden.");
		}
		cy = statLine(graphics, font, mouseX, mouseY, colA, cy, wA, "Contests", "§e" + prettyNumber(jacob.contests()), "Jacob's contests participated in");
		cy = statLine(graphics, font, mouseX, mouseY, colA, cy, wA, "Medals", "§6" + jacob.gold() + "§8/§7" + jacob.silver() + "§8/§c" + jacob.bronze(),
			"Medal inventory\nGold " + jacob.gold() + "\nSilver " + jacob.silver() + "\nBronze " + jacob.bronze());
		cy = statLine(graphics, font, mouseX, mouseY, colA, cy, wA, "Larva Consumed", "§a" + info.larva(), null);
		cy = statLine(graphics, font, mouseX, mouseY, colA, cy, wA, "Farming Level Cap", outOf(jacob.levelCap(), 10), "Anita's farming level cap upgrade");
		cy = statLine(graphics, font, mouseX, mouseY, colA, cy, wA, "Double Drops", outOf(jacob.doubleDrops(), 15), "Anita's extra crop drops upgrade");
		cy = statLine(graphics, font, mouseX, mouseY, colA, cy, wA, "Personal Bests", jacob.personalBests() ? "§aUnlocked" : "§cLocked", null);

		// Visitors
		cy += 8;
		sectionTitle(graphics, font, colA, cy, wA, new ItemStack(Items.VILLAGER_SPAWN_EGG), "Visitors");
		cy += 20;
		if (garden == null) {
			ink(graphics, font, "Loading...", colA, cy + 2, StageUi.MUTED);
		} else if (garden.ok()) {
			cy = statLine(graphics, font, mouseX, mouseY, colA, cy, wA, "Unique Served", "§a" + garden.uniqueServed(), null);
			cy = statLine(graphics, font, mouseX, mouseY, colA, cy, wA, "Offers Accepted", "§a" + prettyNumber(garden.accepted()) + "§7/§a" + prettyNumber(garden.visits()),
				"Offers accepted: " + prettyNumber(garden.accepted()) + "\nTimes visited: " + prettyNumber(garden.visits()));
			cy = statLine(graphics, font, mouseX, mouseY, colA, cy, wA, "Plots", outOf(garden.plots(), 24), null);
			StringBuilder queue = new StringBuilder("Visitor queue");
			for (String visitor : garden.queue()) {
				queue.append("\n").append(dev.stray.client.profile.GardenFishing.pretty(visitor));
			}
			statLine(graphics, font, mouseX, mouseY, colA, cy, wA, "Queue", "§e" + garden.queue().size(), garden.queue().isEmpty() ? "No visitors waiting" : queue.toString());
		}

		// Crops: milestone, crop upgrade, Jacob's contests
		cy = y + 6;
		sectionTitle(graphics, font, colB, cy, wB, new ItemStack(Items.WHEAT), "Crops");
		cy += 20;
		float c1 = colB + wB * 0.42f;
		float c2 = colB + wB * 0.60f;
		float c3 = colB + wB * 0.77f;
		ink(graphics, font, "Milestone", c1 - inkWidth(font, "Milestone") * 0.5f, cy, StageUi.MUTED);
		ink(graphics, font, "Upgrade", c2 - inkWidth(font, "Upgrade") * 0.5f, cy, StageUi.MUTED);
		ink(graphics, font, "Best", c3 - inkWidth(font, "Best") * 0.5f, cy, StageUi.MUTED);
		ink(graphics, font, "Brackets", colB + wB - inkWidth(font, "Brackets"), cy, StageUi.MUTED);
		cy += 12;
		java.util.Map<String, ProfileViewer.Crop> milestones = new java.util.HashMap<>();
		for (ProfileViewer.Crop crop : profile.farming().crops()) {
			milestones.put(crop.name(), crop);
		}
		String[] medalOrder = {"bronze", "silver", "gold", "platinum", "diamond"};
		String[] medalColors = {"§c", "§7", "§6", "§3", "§b"};
		float rowH = Math.min(24f, (y + h - cy - 4) / dev.stray.client.profile.GardenFishing.CROPS.length);
		for (String[] crop : dev.stray.client.profile.GardenFishing.CROPS) {
			dev.stray.client.profile.GardenFishing.CropContests contests = jacob.crops().get(crop[0]);
			ProfileViewer.Crop milestone = milestones.get(cropMilestoneName(crop[1]));
			boolean hover = GuiDraw.hovered(mouseX, mouseY, colB, cy, wB, rowH);
			if (hover) {
				GuiDraw.rounded(graphics, colB - 2, cy, wB + 4, rowH, 3, 0x10FFFFFF);
			}
			paintItem(graphics, font, icon("minecraft:" + crop[2], new ItemStack(Items.WHEAT)), colB, cy + (rowH - 14) * 0.5f, 14, false);
			float ty = GuiDraw.middle(cy, rowH);
			ink(graphics, font, crop[1], colB + 18, ty, StageUi.TEXT);
			String ms = milestone == null ? "§8-" : String.valueOf(milestone.level());
			ink(graphics, font, ms, c1 - inkWidth(font, ms) * 0.5f, ty, StageUi.TEXT);
			String up = garden == null || !garden.ok() ? "§8-" : outOf(garden.cropUpgrades().getOrDefault(crop[0], 0), 9);
			ink(graphics, font, up, c2 - inkWidth(font, up) * 0.5f, ty, StageUi.TEXT);
			String pb = contests == null || contests.personalBest() <= 0 ? "§8-" : "§e" + compact(contests.personalBest());
			ink(graphics, font, pb, c3 - inkWidth(font, pb) * 0.5f, ty, StageUi.TEXT);
			StringBuilder dots = new StringBuilder();
			for (int i = 0; i < medalOrder.length; i++) {
				boolean got = contests != null && contests.brackets().contains(medalOrder[i]);
				dots.append(medalColors[i]).append(got ? "●" : "◌");
			}
			ink(graphics, font, dots.toString(), colB + wB - inkWidth(font, dots.toString()), ty, StageUi.TEXT);
			if (hover) {
				StringBuilder tip = new StringBuilder(crop[1]);
				if (milestone != null) {
					tip.append("\nMilestone: ").append(milestone.level()).append(" (").append(prettyNumber(milestone.amount())).append(" harvested)");
				}
				if (contests != null) {
					tip.append("\nContests participated: ").append(contests.count());
					if (contests.bestPosition() > 0) {
						tip.append("\nHighest position: #").append(contests.bestPosition());
					}
					tip.append("\nPersonal best: ").append(jacob.personalBests() ? prettyNumber(contests.personalBest()) : "Not unlocked");
					for (String medal : medalOrder) {
						Integer n = contests.medals().get(medal);
						if (n != null) {
							tip.append("\n").append(dev.stray.client.profile.GardenFishing.pretty(medal)).append(" medals: ").append(n);
						}
					}
				}
				tooltip = tip.toString();
			}
			cy += rowH;
		}

		// Chips and composter
		cy = y + 6;
		sectionTitle(graphics, font, colC, cy, wC, new ItemStack(Items.REDSTONE), "Chips");
		cy += 20;
		for (String chip : dev.stray.client.profile.GardenFishing.CHIPS) {
			int level = info.chips().getOrDefault(chip, 0);
			String color = level == 0 ? "§c" : level <= 10 ? "§9" : level <= 15 ? "§5" : "§6";
			cy = statLine(graphics, font, mouseX, mouseY, colC, cy, wC, dev.stray.client.profile.GardenFishing.pretty(chip), color + level, null);
		}
		cy += 8;
		sectionTitle(graphics, font, colC, cy, wC, new ItemStack(Items.COMPOSTER), "Composter");
		cy += 20;
		if (garden == null) {
			ink(graphics, font, "Loading...", colC, cy + 2, StageUi.MUTED);
		} else if (garden.ok()) {
			for (String upgrade : dev.stray.client.profile.GardenFishing.COMPOSTER) {
				cy = statLine(graphics, font, mouseX, mouseY, colC, cy, wC, dev.stray.client.profile.GardenFishing.pretty(upgrade),
					outOf(garden.composter().getOrDefault(upgrade, 0), 25), null);
			}
		}
	}

	/** The garden tab's crop names to the milestone crop names the profile already has. */
	private static String cropMilestoneName(String name) {
		return switch (name) {
			case "Cocoa Beans" -> "Cocoa";
			case "Sugar Cane" -> "Cane";
			case "Nether Wart" -> "Wart";
			default -> name;
		};
	}

	private void drawFishing(GuiGraphicsExtractor graphics, Font font, int mouseX, int mouseY, float x, float y, float w, float h, ProfileViewer.Profile profile) {
		dev.stray.client.profile.GardenFishing.Info info = dev.stray.client.profile.GardenFishing.info(profile.id());
		if (info == null) {
			ink(graphics, font, "No fishing data for this profile.", x + 12, y + 14, StageUi.MUTED);
			return;
		}
		dev.stray.client.profile.GardenFishing.Fishing fishing = info.fishing();
		float[] cols = columns(graphics, x, y, w, h, 0.28f, 0.44f);
		float colA = cols[0];
		float wA = cols[1];
		float colB = cols[2];
		float wB = cols[3];
		float colC = cols[4];
		float wC = cols[5];
		y += PAD;
		h -= PAD * 2;

		// Information
		float cy = y + 6;
		sectionTitle(graphics, font, colA, cy, wA, new ItemStack(Items.OAK_SIGN), "Information");
		cy += 20;
		String last = "§cNever";
		if (fishing.lastCatch() != null && fishing.lastCatch().contains("/")) {
			String[] parts = fishing.lastCatch().split("/");
			last = trophyName(parts[0]) + " " + tierLabel(parts[1]);
		}
		cy = statLine(graphics, font, mouseX, mouseY, colA, cy, wA, "Last Catch", last, null);
		cy = statLine(graphics, font, mouseX, mouseY, colA, cy, wA, "Trophy Rank", fishing.trophyRank() == 0 ? "§cNone"
			: dev.stray.client.profile.GardenFishing.TROPHY_RANKS[fishing.trophyRank()], null);
		for (java.util.Map.Entry<String, Integer> perk : fishing.perks().entrySet()) {
			cy = statLine(graphics, font, mouseX, mouseY, colA, cy, wA, dev.stray.client.profile.GardenFishing.pretty(perk.getKey()),
				(perk.getValue() > 0 ? "§a" : "§c") + perk.getValue(), "Essence shop perk");
		}
		int dolphin = -1;
		for (int i = 0; i < dev.stray.client.profile.GardenFishing.DOLPHIN_KILLS.length; i++) {
			if (fishing.seaCreatures() >= dev.stray.client.profile.GardenFishing.DOLPHIN_KILLS[i]) {
				dolphin = i;
			}
		}
		StringBuilder dolphinTip = new StringBuilder("Sea creatures killed: " + prettyNumber(fishing.seaCreatures()));
		for (int i = 0; i < dev.stray.client.profile.GardenFishing.DOLPHIN_KILLS.length; i++) {
			boolean got = fishing.seaCreatures() >= dev.stray.client.profile.GardenFishing.DOLPHIN_KILLS[i];
			dolphinTip.append("\n").append(got ? dev.stray.client.profile.GardenFishing.DOLPHIN_NAMES[i] : "§8§m"
				+ dev.stray.client.profile.GardenFishing.DOLPHIN_NAMES[i].substring(2)).append(" Dolphin §7(")
				.append(prettyNumber(dev.stray.client.profile.GardenFishing.DOLPHIN_KILLS[i])).append(")");
		}
		cy = statLine(graphics, font, mouseX, mouseY, colA, cy, wA, "Dolphin Pet", dolphin < 0 ? "§cNone"
			: dev.stray.client.profile.GardenFishing.DOLPHIN_NAMES[dolphin], dolphinTip.toString());

		// Stats
		cy += 8;
		sectionTitle(graphics, font, colA, cy, wA, new ItemStack(Items.FISHING_ROD), "Stats");
		cy += 20;
		int sharks = fishing.sharks();
		String sharkColor = sharks >= 5000 ? "§a" : sharks >= 2500 ? "§e" : sharks >= 1 ? "§c" : "§4";
		cy = statLine(graphics, font, mouseX, mouseY, colA, cy, wA, "Festival Sharks", sharkColor + prettyNumber(Math.min(5000, sharks)) + "§7/5,000",
			"+1 SkyBlock XP per 50 sharks killed\nTotal sharks killed: " + prettyNumber(sharks));
		cy = statLine(graphics, font, mouseX, mouseY, colA, cy, wA, "Sea Creatures", prettyNumber(fishing.seaCreatures()), null);
		cy = statLine(graphics, font, mouseX, mouseY, colA, cy, wA, "Total Catches", prettyNumber(fishing.total()), null);
		cy = statLine(graphics, font, mouseX, mouseY, colA, cy, wA, "Normal Catches", prettyNumber(fishing.normal()), null);
		cy = statLine(graphics, font, mouseX, mouseY, colA, cy, wA, "Treasures Found", prettyNumber(fishing.treasure()), null);
		StringBuilder byTier = new StringBuilder();
		for (int t = 0; t < 4; t++) {
			int n = 0;
			for (String[] fish : dev.stray.client.profile.GardenFishing.TROPHY_FISH) {
				n += fishing.caught(fish[0], t);
			}
			byTier.append(t == 0 ? "" : "\n").append("Total ").append(tierLabel(dev.stray.client.profile.GardenFishing.TIERS[t])).append("§r caught: ").append(n);
		}
		cy = statLine(graphics, font, mouseX, mouseY, colA, cy, wA, "Trophy Fish", prettyNumber(fishing.trophyTotal()), byTier.toString());
		int frogTiers = 0;
		for (String[] frog : dev.stray.client.profile.GardenFishing.TROPHY_FROGS) {
			for (int t = 0; t < 4; t++) {
				frogTiers += fishing.frog(frog[0], t) ? 1 : 0;
			}
		}
		statLine(graphics, font, mouseX, mouseY, colA, cy, wA, "Trophy Frogs", prettyNumber(fishing.frogTotal()),
			"Completed trophy frog tiers: " + frogTiers + "/" + dev.stray.client.profile.GardenFishing.TROPHY_FROGS.length * 4);

		// Trophy fish: caught per tier
		cy = y + 6;
		sectionTitle(graphics, font, colB, cy, wB, new ItemStack(Items.TROPICAL_FISH), "Trophy Fish");
		cy += 20;
		float tierW = wB * 0.12f;
		float tiersX = colB + wB - tierW * 4;
		for (int t = 0; t < 4; t++) {
			// Initials, coloured by tier: the full names don't fit over the count columns.
			String head = dev.stray.client.profile.GardenFishing.TIER_COLORS[t] + dev.stray.client.profile.GardenFishing.TIERS[t].charAt(0);
			ink(graphics, font, head, tiersX + tierW * t + (tierW - inkWidth(font, head)) * 0.5f, cy, StageUi.TEXT);
		}
		cy += 12;
		float rowH = Math.min(18f, (y + h - cy - 4) / dev.stray.client.profile.GardenFishing.TROPHY_FISH.length);
		for (String[] fish : dev.stray.client.profile.GardenFishing.TROPHY_FISH) {
			int best = -1;
			for (int t = 0; t < 4; t++) {
				if (fishing.caught(fish[0], t) > 0) {
					best = t;
				}
			}
			boolean hover = GuiDraw.hovered(mouseX, mouseY, colB, cy, wB, rowH);
			if (hover) {
				GuiDraw.rounded(graphics, colB - 2, cy, wB + 4, rowH, 3, 0x10FFFFFF);
				StringBuilder tip = new StringBuilder(fish[2] + fish[1] + "\n§7" + fish[3] + "\n");
				tip.append("\nTotal: ").append(fishing.caught(fish[0], -1));
				for (int t = 3; t >= 0; t--) {
					tip.append("\n").append(tierLabel(dev.stray.client.profile.GardenFishing.TIERS[t])).append("§r: ").append(fishing.caught(fish[0], t));
				}
				tooltip = tip.toString();
			}
			ItemStack stack = best < 0 ? icon("minecraft:gray_dye", new ItemStack(Items.FLINT))
				: icon("sb:" + fish[0] + "_" + dev.stray.client.profile.GardenFishing.TIERS[best], new ItemStack(Items.TROPICAL_FISH));
			paintItem(graphics, font, stack, colB, cy + (rowH - 13) * 0.5f, 13, false);
			float ty = GuiDraw.middle(cy, rowH);
			ink(graphics, font, fish[2] + fish[1], colB + 17, ty, StageUi.TEXT);
			for (int t = 0; t < 4; t++) {
				int n = fishing.caught(fish[0], t);
				String text = n == 0 ? "§8-" : dev.stray.client.profile.GardenFishing.TIER_COLORS[t] + compact(n);
				ink(graphics, font, text, tiersX + tierW * t + (tierW - inkWidth(font, text)) * 0.5f, ty, StageUi.TEXT);
			}
			cy += rowH;
		}

		// Trophy frogs (lotus fishing): tiers completed
		cy = y + 6;
		sectionTitle(graphics, font, colC, cy, wC, new ItemStack(Items.LILY_PAD), "Trophy Frogs");
		cy += 20;
		float frogTierW = Math.min(16f, wC * 0.11f);
		float frogX = colC + wC - frogTierW * 4;
		float frogRow = 14f;
		for (String[] frog : dev.stray.client.profile.GardenFishing.TROPHY_FROGS) {
			boolean hover = GuiDraw.hovered(mouseX, mouseY, colC, cy, wC, frogRow);
			if (hover) {
				GuiDraw.rounded(graphics, colC - 2, cy, wC + 4, frogRow, 3, 0x10FFFFFF);
				StringBuilder tip = new StringBuilder(frog[2] + frog[1] + "\n§7" + frog[3] + "\n");
				for (int t = 3; t >= 0; t--) {
					tip.append("\n").append(tierLabel(dev.stray.client.profile.GardenFishing.TIERS[t])).append("§r: ")
						.append(fishing.frog(frog[0], t) ? "§a✔" : "§c✖");
				}
				tip.append("\n\n§7Catch counts per tier aren't provided by Hypixel.");
				tooltip = tip.toString();
			}
			ink(graphics, font, frog[2] + frog[1], colC, GuiDraw.middle(cy, frogRow), StageUi.TEXT);
			for (int t = 0; t < 4; t++) {
				String mark = fishing.frog(frog[0], t) ? dev.stray.client.profile.GardenFishing.TIER_COLORS[t] + "✔" : "§8·";
				ink(graphics, font, mark, frogX + frogTierW * t + (frogTierW - inkWidth(font, mark)) * 0.5f, GuiDraw.middle(cy, frogRow), StageUi.TEXT);
			}
			cy += frogRow;
		}

		// Gear: trophy hunter armour and rods anywhere on the profile
		cy += 8;
		sectionTitle(graphics, font, colC, cy, wC, new ItemStack(Items.LEATHER_HELMET), "Gear");
		cy += 20;
		List<ProfileViewer.SlotItem> hunter = new ArrayList<>();
		List<ProfileViewer.SlotItem> rods = new ArrayList<>();
		collectFishingGear(profile, hunter, rods);
		float gx = colC;
		for (ProfileViewer.SlotItem item : hunter) {
			gx = gearIcon(graphics, font, mouseX, mouseY, item, gx, cy);
		}
		if (!hunter.isEmpty()) {
			gx += 6;
		}
		for (ProfileViewer.SlotItem item : rods) {
			if (gx + 18 > colC + wC) {
				break;
			}
			gx = gearIcon(graphics, font, mouseX, mouseY, item, gx, cy);
		}
		if (hunter.isEmpty() && rods.isEmpty()) {
			ink(graphics, font, "No fishing gear found", colC, cy + 4, StageUi.MUTED);
		}
	}

	private float gearIcon(GuiGraphicsExtractor graphics, Font font, int mouseX, int mouseY, ProfileViewer.SlotItem item, float x, float y) {
		ItemStack stack = stackOf(item);
		paintItem(graphics, font, stack, x, y, 16, true);
		if (GuiDraw.hovered(mouseX, mouseY, x, y, 16, 16)) {
			hoverStack = stack;
		}
		return x + 18;
	}

	/** The best trophy hunter armour piece per slot and up to six distinct rods, from every bag. */
	private static void collectFishingGear(ProfileViewer.Profile profile, List<ProfileViewer.SlotItem> hunter, List<ProfileViewer.SlotItem> rods) {
		List<ProfileViewer.Bag> bags = new ArrayList<>();
		bags.add(profile.armor());
		bags.add(profile.inventory());
		bags.addAll(profile.ender());
		bags.addAll(profile.backpacks());
		if (profile.extras() != null) {
			bags.add(profile.extras().wardrobe());
			bags.add(profile.extras().fishing());
			bags.add(profile.extras().vault());
		}
		String[] pieces = {"HELMET", "CHESTPLATE", "LEGGINGS", "BOOTS"};
		String[] tiers = {"BRONZE", "SILVER", "GOLD", "DIAMOND"};
		ProfileViewer.SlotItem[] best = new ProfileViewer.SlotItem[4];
		int[] bestTier = {-1, -1, -1, -1};
		java.util.Set<String> seenRods = new java.util.HashSet<>();
		for (ProfileViewer.Bag bag : bags) {
			if (bag == null || bag.slots() == null) {
				continue;
			}
			for (ProfileViewer.SlotItem item : bag.slots()) {
				if (item == null || item.empty() || item.id() == null) {
					continue;
				}
				String id = item.id().toUpperCase(java.util.Locale.ROOT);
				if (id.contains(":")) {
					id = id.substring(id.indexOf(':') + 1);
				}
				for (int t = 0; t < 4; t++) {
					for (int p = 0; p < 4; p++) {
						if (id.equals(tiers[t] + "_HUNTER_" + pieces[p]) && t > bestTier[p]) {
							bestTier[p] = t;
							best[p] = item;
						}
					}
				}
				boolean rod = (id.endsWith("_ROD") && !id.contains("BLAZE")) || id.equals("ROD_OF_THE_SEA") || id.equals("SHREDDER");
				if (rod && rods.size() < 6 && seenRods.add(id)) {
					rods.add(item);
				}
			}
		}
		for (ProfileViewer.SlotItem item : best) {
			if (item != null) {
				hunter.add(item);
			}
		}
	}

	private static String trophyName(String id) {
		for (String[] fish : dev.stray.client.profile.GardenFishing.TROPHY_FISH) {
			if (fish[0].equalsIgnoreCase(id)) {
				return fish[2] + fish[1];
			}
		}
		return dev.stray.client.profile.GardenFishing.pretty(id);
	}

	private static String tierLabel(String tier) {
		String key = tier.toUpperCase(java.util.Locale.ROOT);
		for (int i = 0; i < 4; i++) {
			if (dev.stray.client.profile.GardenFishing.TIERS[i].equals(key)) {
				return dev.stray.client.profile.GardenFishing.TIER_COLORS[i] + dev.stray.client.profile.GardenFishing.pretty(key);
			}
		}
		return dev.stray.client.profile.GardenFishing.pretty(key);
	}

	private void drawMining(
		GuiGraphicsExtractor graphics,
		Font font,
		int mouseX,
		int mouseY,
		float x,
		float y,
		float w,
		float h,
		ProfileViewer.Profile profile
	) {
		ProfileViewer.Mining mining = profile.mining();
		if (hotmTree >= 0) {
			mining = mining.with(hotmTree);
		}
		float left = x + PAD;
		float top = y + PAD;
		float bottom = y + h - PAD;
		float sideW = Mth.clamp((w - PAD * 2) * 0.32f, 120f, 200f);

		// The tree first: the card on the left is about the perk under the mouse.
		float treeX = left + sideW + GAP;
		float treeW = x + w - PAD - treeX;
		panel(graphics, treeX, top, treeW, bottom - top);
		float chipX = treeX + 8;
		if (mining.trees().size() > 1) {
			for (int i = 0; i < mining.trees().size(); i++) {
				int index = i;
				chipX = paneChip(graphics, font, mouseX, mouseY, chipX, top + 7, clip(font, mining.trees().get(i).name(), 90), i == mining.tree(), () -> hotmTree = index);
			}
		} else {
			ink(graphics, font, "Heart of the Mountain", chipX, GuiDraw.middle(top + 7, 16), StageUi.TEXT);
		}
		String tier = "HotM " + mining.hotm();
		ink(graphics, font, tier, treeX + treeW - 8 - inkWidth(font, tier), GuiDraw.middle(top + 7, 16), StageUi.MUTED);
		String shown = drawHotmTree(graphics, font, mouseX, mouseY, treeX + 8, top + 30, treeW - 16, bottom - top - 36, mining);

		dev.stray.client.mining.PowderProgress.Kind[] kinds = dev.stray.client.mining.PowderProgress.Kind.values();
		long[] powder = {mining.mithril(), mining.gemstone(), mining.glacite()};
		float cy = top;
		for (int i = 0; i < kinds.length; i++) {
			dev.stray.client.mining.PowderProgress.Kind kind = kinds[i];
			boolean hover = GuiDraw.hovered(mouseX, mouseY, left, cy, sideW, 46);
			SignatureLook.control(graphics, left, cy, sideW, 46, hover, false);
			String amount = powder[i] >= 1_000_000L ? String.format(Locale.ROOT, "%.2fm", powder[i] / 1_000_000d) : prettyNumber(powder[i]);
			ink(graphics, font, clip(font, kind.label + " powder", sideW - 22 - inkWidth(font, amount)), left + 8, cy + 7, kind.color);
			ink(graphics, font, amount, left + sideW - 8 - inkWidth(font, amount), cy + 7, StageUi.TEXT);
			bar(graphics, left + 8, cy + 21, sideW - 16, powder[i] / (float) kind.cap, kind.color);
			GuiDraw.small(graphics, font, "SkyBlock XP", left + 8, cy + 31, StageUi.MUTED);
			String xp = kind.skyblockXp(powder[i]) + " / " + kind.skyblockXp(kind.cap);
			GuiDraw.small(graphics, font, xp, left + sideW - 8 - GuiDraw.smallWidth(font, xp), cy + 31, StageUi.TEXT);
			if (hover) {
				tooltip = prettyNumber(powder[i]) + " " + kind.label.toLowerCase(Locale.ROOT) + " powder earned, spent included\n"
					+ (powder[i] >= kind.cap ? "Gives no more SkyBlock XP" : prettyNumber(kind.cap - powder[i]) + " more until it stops giving SkyBlock XP");
			}
			cy += 46 + GAP;
		}

		float legendH = 4 * 13 + 12;
		float legendY = bottom - legendH;
		if (legendY - GAP - cy > 60) {
			panel(graphics, left, legendY, sideW, legendH);
			String[] names = {"Maxed", "Can go higher", "Pickaxe ability", "Locked"};
			int[] colors = {PERK_MAXED, PERK_OPEN, PERK_ABILITY, StageUi.MUTED};
			for (int i = 0; i < names.length; i++) {
				float ly = legendY + 7 + i * 13;
				GuiDraw.roundedFine(graphics, left + 8, ly + 1, 7, 7, 1.5f, colors[i]);
				GuiDraw.small(graphics, font, names[i], left + 21, ly + 1, StageUi.TEXT);
			}
		} else {
			legendY = bottom + GAP;
		}
		float perkH = legendY - GAP - cy;
		if (perkH < 40) {
			return;
		}
		panel(graphics, left, cy, sideW, perkH);
		int level = mining.perk(shown, aliasPerk(shown));
		ink(graphics, font, clip(font, perkName(shown), sideW - 16), left + 8, cy + 8, StageUi.TEXT);
		String state = level <= 0 ? "Locked" : pickaxeAbility(shown) ? "Pickaxe ability" : perkMaxed(shown, level) ? "Level " + level + ", maxed" : "Level " + level + " of " + perkMax(shown);
		GuiDraw.small(graphics, font, state, left + 8, cy + 21, perkColor(shown, level));
		float ty = cy + 36;
		for (String row : wrap(font, perkDesc(shown), sideW - 16)) {
			if (ty + 10 > cy + perkH) {
				break;
			}
			GuiDraw.small(graphics, font, row, left + 8, ty, SignatureLook.SOFT);
			ty += 11;
		}
	}

	private static final int PERK_MAXED = 0xFF4DE3E8;
	private static final int PERK_OPEN = 0xFF5FDC8C;
	private static final int PERK_ABILITY = 0xFFFFB14D;

	private static int perkColor(String id, int level) {
		return level <= 0 ? StageUi.MUTED : pickaxeAbility(id) ? PERK_ABILITY : perkMaxed(id, level) ? PERK_MAXED : PERK_OPEN;
	}

	private static List<String> wrap(Font font, String text, float max) {
		List<String> out = new ArrayList<>();
		String line = "";
		for (String word : text.split(" ")) {
			String longer = line.isEmpty() ? word : line + " " + word;
			if (!line.isEmpty() && GuiDraw.smallWidth(font, longer) > max) {
				out.add(line);
				line = word;
			} else {
				line = longer;
			}
		}
		out.add(line);
		return out;
	}

	/** The perk at a place in the tree, or null for a gap. */
	private static String perkAt(int row, int col) {
		String id = row < 0 || row >= HOTM_TREE.length || col < 0 || col >= HOTM_TREE[0].length ? null : HOTM_TREE[row][col];
		return GLASS.equals(id) ? null : id;
	}

	/**
	 * The tree as the game lays it out, each perk with its icon and level, and lines between
	 * neighbours that light up when both are unlocked. Returns the hovered perk, else the peak.
	 */
	private String drawHotmTree(
		GuiGraphicsExtractor graphics,
		Font font,
		int mouseX,
		int mouseY,
		float x,
		float y,
		float w,
		float h,
		ProfileViewer.Mining mining
	) {
		int rows = HOTM_TREE.length;
		int cols = HOTM_TREE[0].length - 2;
		float tierW = 14;
		float stepX = Math.min(66f, (w - tierW) / cols);
		float stepY = Math.min(40f, h / rows);
		float boxW = Math.min(46f, stepX - 8f);
		float boxH = stepY - 9f;
		float ox = x + tierW + (w - tierW - stepX * cols) * 0.5f;
		String shown = "special_0";
		int[][] levels = new int[rows][cols + 2];
		for (int row = 0; row < rows; row++) {
			for (int col = 1; col <= cols; col++) {
				String id = perkAt(row, col);
				levels[row][col] = id == null ? 0 : mining.perk(id, aliasPerk(id));
			}
		}
		// Lit lines over the dark ones, so a dark one never crosses a lit one.
		for (int pass = 0; pass < 2; pass++) {
			for (int row = 0; row < rows; row++) {
				for (int col = 1; col <= cols; col++) {
					if (perkAt(row, col) == null) {
						continue;
					}
					float cx = ox + (col - 0.5f) * stepX;
					float cy = y + (row + 0.5f) * stepY;
					if (perkAt(row, col + 1) != null && col < cols) {
						boolean lit = levels[row][col] > 0 && levels[row][col + 1] > 0;
						if (lit == (pass == 1)) {
							GuiDraw.fillSmooth(graphics, cx + boxW * 0.5f, cy - 0.75f, stepX - boxW, 1.5f, lit ? ACC : SignatureLook.LINE_HOT);
						}
					}
					if (perkAt(row + 1, col) != null) {
						boolean lit = levels[row][col] > 0 && levels[row + 1][col] > 0;
						if (lit == (pass == 1)) {
							GuiDraw.fillSmooth(graphics, cx - 0.75f, cy + boxH * 0.5f, 1.5f, stepY - boxH, lit ? ACC : SignatureLook.LINE_HOT);
						}
					}
				}
			}
		}
		for (int row = 0; row < rows; row++) {
			String tier = String.valueOf(rows - row);
			GuiDraw.small(graphics, font, tier, x, y + (row + 0.5f) * stepY - 4, rows - row <= mining.hotm() ? StageUi.TEXT : StageUi.MUTED);
			for (int col = 1; col <= cols; col++) {
				String id = perkAt(row, col);
				if (id == null) {
					continue;
				}
				int level = levels[row][col];
				float bx = ox + (col - 0.5f) * stepX - boxW * 0.5f;
				float by = y + (row + 0.5f) * stepY - boxH * 0.5f;
				boolean hover = GuiDraw.hovered(mouseX, mouseY, bx, by, boxW, boxH);
				float[] b = GuiDraw.snap(graphics, bx, by, boxW, boxH);
				int edge = level <= 0 ? hover ? StageUi.MUTED : SignatureLook.LINE_HOT : perkColor(id, level);
				GuiDraw.roundedFine(graphics, b[0], b[1], b[2], b[3], StageUi.CONTROL_R, hover ? SignatureLook.LINE_HOT : SignatureLook.PICKED);
				GuiDraw.hairline(graphics, b[0], b[1], b[2], b[3], StageUi.CONTROL_R, edge);
				float icon = Math.min(16f, boxH - 4f);
				boolean number = level > 0 && !pickaxeAbility(id) && boxW >= icon + 20;
				String text = String.valueOf(level);
				float textW = number ? inkWidth(font, text) + 3 : 0;
				float ix = bx + (boxW - icon - textW) * 0.5f;
				paintItem(graphics, font, perkIcon(id, level > 0, level), ix, by + (boxH - icon) * 0.5f, icon, false);
				if (number) {
					ink(graphics, font, text, ix + icon + 3, GuiDraw.middle(by, boxH), StageUi.TEXT);
				}
				if (hover) {
					shown = id;
				}
			}
		}
		return shown;
	}

	private void drawCollections(
		GuiGraphicsExtractor graphics,
		Font font,
		int mouseX,
		int mouseY,
		float x,
		float y,
		float w,
		float h,
		ProfileViewer.Profile profile
	) {
		List<ProfileViewer.Collection> collections = profile.collections();
		if (collections == null || collections.isEmpty()) {
			ink(graphics, font, "No collections on this profile.", x + 12, y + 14, StageUi.MUTED);
			return;
		}
		float pad = 10;
		float left = x + pad;
		float top = y + pad;
		float gridW = w - pad * 2;
		float gridH = h - pad * 2;
		int columns = Math.max(3, (int) (gridW / 92f));
		float gap = 6;
		float cardW = (gridW - (columns - 1) * gap) / columns;
		float cardH = 36;
		float rowH = cardH + gap;
		float headerH = 22;
		Map<String, List<ProfileViewer.Collection>> grouped = new HashMap<>();
		for (ProfileViewer.Collection collection : collections) {
			String type = collection.type() == null || collection.type().isBlank() ? "OTHER" : collection.type();
			grouped.computeIfAbsent(type, ignored -> new ArrayList<>()).add(collection);
		}
		String[] types = {"FARMING", "MINING", "COMBAT", "FORAGING", "FISHING", "RIFT", "OTHER"};
		float totalH = 0f;
		for (String type : types) {
			List<ProfileViewer.Collection> group = grouped.get(type);
			if (group == null || group.isEmpty()) {
				continue;
			}
			totalH += headerH + (float) Math.ceil(group.size() / (double) columns) * rowH;
		}
		listScroll = Mth.clamp(listScroll, 0f, Math.max(0f, totalH - gridH));
		boolean clip = GuiDraw.scissor(graphics, left, top, gridW, gridH);
		float cursor = top - listScroll;
		for (String type : types) {
			List<ProfileViewer.Collection> group = grouped.get(type);
			if (group == null || group.isEmpty()) {
				continue;
			}
			if (cursor + headerH > top && cursor < top + gridH) {
				sectionTitle(graphics, font, left, cursor + 2, gridW, collectionTypeIcon(type), collectionTypeName(type));
			}
			cursor += headerH;
			for (int i = 0; i < group.size(); i++) {
				int col = i % columns;
				if (col == 0 && i > 0) {
					cursor += rowH;
				}
				float cx = left + col * (cardW + gap);
				float cy = cursor;
				if (cy + cardH < top || cy > top + gridH) {
					continue;
				}
				ProfileViewer.Collection collection = group.get(i);
				boolean hover = GuiDraw.hovered(mouseX, mouseY, cx, cy, cardW, cardH)
					&& GuiDraw.hovered(mouseX, mouseY, left, top, gridW, gridH);
				card(graphics, cx, cy, cardW, cardH, 8, hover ? Theme.CARD_HOVER : Theme.CARD, hover ? ACC : LINE);
				ItemStack icon = collectionIcon(collection.id());
				paintItem(graphics, font, icon, cx + 8, cy + 9, 18, false);
				int valueColor = collection.maxed() ? GOLD : StageUi.TEXT;
				ink(graphics, font, clip(font, collection.name(), cardW - 40), cx + 32, cy + 8, StageUi.MUTED);
				ink(graphics, font, compact(collection.amount()), cx + 32, cy + 20, valueColor);
				if (hover) {
					hoverStack = icon;
					tooltip = collection.name()
						+ (collection.maxed() ? "  (maxed)" : "")
						+ "\n" + prettyNumber(collection.amount()) + " collected";
				}
			}
			if (!group.isEmpty()) {
				cursor += rowH;
			}
		}
		if (clip) {
			GuiDraw.disableScissor(graphics);
		}
	}

	private void drawPets(
		GuiGraphicsExtractor graphics,
		Font font,
		int mouseX,
		int mouseY,
		float x,
		float y,
		float w,
		float h,
		ProfileViewer.Profile profile
	) {
		List<ProfileViewer.Pet> pets = profile.pets();
		if (pets.isEmpty()) {
			ink(graphics, font, "No pets on this profile.", x + 12, y + 14, StageUi.MUTED);
			return;
		}
		for (ProfileViewer.Pet pet : pets) {
			SkyblockLore.request(petLoreId(pet));
		}
		ProfileViewer.Pet shown = shownPetResolved(pets);
		float previewW = 200;
		float pad = 10;
		float px = x + pad;
		float py = y + pad;
		float ph = h - pad * 2;
		card(graphics, px, py, previewW, ph, 8, Theme.CARD, LINE);
		if (shown != null) {
			ItemStack icon = petStack(shown);
			paintItem(graphics, font, icon, px + (previewW - 64) * 0.5f, py + 22, 64, false);
			ink(graphics, font, clip(font, shown.name(), previewW - 16), px + 10, py + 98, StageUi.TEXT);
			ink(graphics, font, shown.tier() + "  " + shown.level(), px + 10, py + 114, tierColor(shown.tier()));
			if (shown.active()) {
				ink(graphics, font, "Active", px + 10, py + 130, ACC);
			}
			hoverStack = GuiDraw.hovered(mouseX, mouseY, px, py, previewW, ph) ? icon : hoverStack;
		}

		float gx = px + previewW + 10;
		float gy = py;
		float gw = w - previewW - pad * 3;
		float gh = ph;
		int cols = Math.max(4, (int) (gw / 44f));
		float cell = Math.min(42f, gw / cols);
		int rows = Math.max(1, (int) (gh / cell));
		int first = (int) (listScroll / cell);
		int visible = cols * rows;
		listScroll = Mth.clamp(listScroll, 0f, Math.max(0f, (float) Math.ceil(pets.size() / (double) cols) * cell - gh));
		for (int i = first * cols; i < pets.size() && i < first * cols + visible; i++) {
			int local = i - first * cols;
			int col = local % cols;
			int row = local / cols;
			ProfileViewer.Pet pet = pets.get(i);
			float cx = gx + col * cell;
			float cy = gy + row * cell;
			boolean on = shown == pet;
			boolean hover = GuiDraw.hovered(mouseX, mouseY, cx, cy, cell - 3, cell - 3);
			card(
				graphics,
				cx,
				cy,
				cell - 3,
				cell - 3,
				6,
				on || hover ? Theme.CARD_HOVER : Theme.CARD,
				on ? ACC : LINE
			);
			GuiDraw.roundedFine(graphics, cx + 4, cy + cell - 6, cell - 11, 1.5f, 0.75f, tierColor(pet.tier()));
			paintItem(graphics, font, petStack(pet), cx + 5, cy + 3, cell - 16, false);
			ink(graphics, font, String.valueOf(pet.level()), cx + 5, cy + cell - 17, StageUi.TEXT);
			if (hover) {
				hoverStack = petStack(pet);
			}
			int index = i;
			hits.add(new Hit(cx, cy, cell - 3, cell - 3, () -> selectedPet = index));
		}
	}

	private static final String[] SHARD_SORTS = {"Cheapest", "Buy order", "Rarity", "Name"};
	private static final List<String> RARITY_ORDER = List.of("COMMON", "UNCOMMON", "RARE", "EPIC", "LEGENDARY");

	/** Attribute shards: what's maxed, what's left and what finishing each costs on the Bazaar. Left click runs /bz. */
	private void drawShards(GuiGraphicsExtractor graphics, Font font, int mouseX, int mouseY, float x, float y, float w, float h, ProfileViewer.Profile profile) {
		List<dev.stray.client.profile.AttributeShards.Row> all = dev.stray.client.profile.AttributeShards.rows(profile.id());
		if (all == null) {
			ink(graphics, font, "Loading shard prices...", x + 12, y + 14, StageUi.MUTED);
			return;
		}
		if (!dev.stray.client.profile.AttributeShards.has(profile.id())) {
			ink(graphics, font, "No attribute data on this profile.", x + 12, y + 14, StageUi.MUTED);
			return;
		}
		float viewX = x + 10;
		viewX = toggleChip(graphics, font, viewX, y + 8, mouseX, mouseY, "All shards", !shardByClass, () -> { shardByClass = false; listScroll = 0f; });
		toggleChip(graphics, font, viewX, y + 8, mouseX, mouseY, "Dungeon priority", shardByClass, () -> { shardByClass = true; listScroll = 0f; });
		y += 24;
		h -= 24;
		if (shardByClass) {
			drawClassShards(graphics, font, mouseX, mouseY, x, y, w, h, profile, all);
			return;
		}
		int maxed = 0;
		int started = 0;
		double toFinish = 0;
		for (dev.stray.client.profile.AttributeShards.Row row : all) {
			if (row.maxed()) {
				maxed++;
			} else {
				if (row.used() + row.owned() > 0) {
					started++;
				}
				if (row.priced()) {
					toFinish += row.instant();
				}
			}
		}
		float pad = 10;
		float left = x + pad;
		float top = y + pad;
		float innerW = w - pad * 2;

		// Summary row.
		String[][] stats = {
			{"Maxed", maxed + " / " + all.size()},
			{"Left", String.valueOf(all.size() - maxed)},
			{"Started", String.valueOf(started)},
			{"To finish", compact(toFinish)}
		};
		float statGap = 6;
		float statW = (innerW - statGap * 3) / 4f;
		for (int i = 0; i < stats.length; i++) {
			float sx = left + i * (statW + statGap);
			card(graphics, sx, top, statW, 34, 8, Theme.CARD, LINE);
			GuiDraw.small(graphics, font, stats[i][0], sx + 8, top + 6, StageUi.MUTED);
			ink(graphics, font, stats[i][1], sx + 8, top + 18, i == 0 ? GOLD : StageUi.TEXT);
		}
		top += 42;

		// Missing / All, then the sort.
		float cx = left;
		cx = toggleChip(graphics, font, cx, top, mouseX, mouseY, "Missing", !shardShowAll, () -> { shardShowAll = false; listScroll = 0f; });
		cx = toggleChip(graphics, font, cx, top, mouseX, mouseY, "All", shardShowAll, () -> { shardShowAll = true; listScroll = 0f; });
		cx += 10;
		for (int i = 0; i < SHARD_SORTS.length; i++) {
			int index = i;
			cx = toggleChip(graphics, font, cx, top, mouseX, mouseY, SHARD_SORTS[i], shardSort == i, () -> { shardSort = index; listScroll = 0f; });
		}
		GuiDraw.small(graphics, font, "Left click: /bz", left + innerW - GuiDraw.smallWidth(font, "Left click: /bz"), GuiDraw.middle(top, 18), StageUi.MUTED);
		top += 26;

		List<dev.stray.client.profile.AttributeShards.Row> rows = shardView(all);
		if (rows.isEmpty()) {
			ink(graphics, font, "Every attribute is maxed.", left, top + 4, GOLD);
			return;
		}

		float gridH = y + h - pad - top;
		int columns = Math.max(2, (int) (innerW / 160f));
		float gap = 6;
		float cardW = (innerW - (columns - 1) * gap) / columns;
		float cardH = 52;
		float rowH = cardH + gap;
		// A gap under the last row too, so it doesn't end flush with the window.
		float totalH = (float) Math.ceil(rows.size() / (double) columns) * rowH;
		listScroll = Mth.clamp(listScroll, 0f, Math.max(0f, totalH - gridH));
		boolean clip = GuiDraw.scissor(graphics, left - 2, top, innerW + 4, gridH);
		for (int i = 0; i < rows.size(); i++) {
			float bx = left + (i % columns) * (cardW + gap);
			float by = top + (i / columns) * rowH - listScroll;
			if (by + cardH < top || by > top + gridH) {
				continue;
			}
			dev.stray.client.profile.AttributeShards.Row row = rows.get(i);
			dev.stray.client.profile.AttributeShards.Shard shard = row.shard();
			boolean hover = GuiDraw.hovered(mouseX, mouseY, bx, by, cardW, cardH) && GuiDraw.hovered(mouseX, mouseY, left, top, innerW, gridH);
			card(graphics, bx, by, cardW, cardH, 8, hover ? Theme.CARD_HOVER : Theme.CARD, hover ? ACC : LINE);
			String cost = row.maxed() ? "Maxed" : row.priced() ? compact(row.instant()) : "Not on Bazaar";
			int costW = inkWidth(font, cost);
			ink(graphics, font, clip(font, shard.name(), cardW - costW - 22), bx + 8, by + 7, tierColor(shard.rarity()));
			ink(graphics, font, cost, bx + cardW - 8 - costW, by + 7, row.maxed() ? GOLD : StageUi.TEXT);
			String sub = shard.attribute() + "  " + shard.rarity().charAt(0) + shard.rarity().substring(1).toLowerCase(Locale.ROOT);
			GuiDraw.small(graphics, font, clip(font, sub, cardW - 16), bx + 8, by + 20, StageUi.MUTED);
			int have = Math.min(shard.need(), row.used() + row.owned());
			float barW = cardW - 16;
			GuiDraw.roundedFine(graphics, bx + 8, by + 33, barW, 3, 1.5f, SignatureLook.LINE);
			if (have > 0) {
				GuiDraw.roundedFine(graphics, bx + 8, by + 33, Math.max(3f, barW * have / shard.need()), 3, 1.5f, row.maxed() ? GOLD : ACC);
			}
			GuiDraw.small(graphics, font, have + " / " + shard.need(), bx + 8, by + 39, StageUi.MUTED);
			if (hover) {
				StringBuilder tip = new StringBuilder(shard.name() + "  (" + shard.attribute() + ")");
				tip.append("\nConsumed ").append(row.used()).append(" of ").append(shard.need());
				tip.append("\n").append(row.owned()).append(" unused in the hunting box");
				if (row.maxed()) {
					tip.append("\nMaxed");
				} else {
					tip.append("\n").append(row.left()).append(" to go: ")
						.append(row.priced() ? prettyCoins(row.instant()) + " instant buy" : "not enough on the Bazaar");
					if (!Double.isNaN(row.order())) {
						tip.append("\n").append(prettyCoins(row.order())).append(" by buy order");
					}
					tip.append("\nLeft click: /bz ").append(shard.name());
				}
				tooltip = tip.toString();
			}
			if (!row.maxed()) {
				String name = shard.name();
				hits.add(new Hit(bx, by, cardW, cardH, () -> {
					if (minecraft != null && minecraft.player != null) {
						minecraft.player.connection.sendCommand("bz " + name);
					}
				}));
			}
		}
		if (clip) {
			GuiDraw.disableScissor(graphics);
		}
	}

	/** One line of the dungeon priority list. */
	private record ClassShard(dev.stray.client.profile.AttributeShards.Row row, String effect, int priority) {
	}

	private List<dev.stray.client.profile.AttributeShards.Row> classShardsOf;
	private int classShardsFor = -1;
	private List<ClassShard> classShards = List.of();

	/** The dungeon shards for a class: highest priority first, then missing before maxed, then cheapest. */
	private List<ClassShard> classShards(List<dev.stray.client.profile.AttributeShards.Row> all, int dungeonClass) {
		if (all == classShardsOf && dungeonClass == classShardsFor) {
			return classShards;
		}
		java.util.Map<String, dev.stray.client.profile.AttributeShards.Row> byId = new java.util.HashMap<>();
		for (dev.stray.client.profile.AttributeShards.Row row : all) {
			byId.put(row.shard().bazaarId(), row);
		}
		List<ClassShard> out = new ArrayList<>();
		for (dev.stray.client.profile.DungeonShards.Entry entry : dev.stray.client.profile.DungeonShards.ENTRIES) {
			dev.stray.client.profile.AttributeShards.Row row = byId.get(entry.bazaarId());
			if (row != null) {
				out.add(new ClassShard(row, entry.effect(), entry.priority().get(dungeonClass)));
			}
		}
		out.sort(Comparator.comparingInt((ClassShard s) -> -s.priority())
			.thenComparing(s -> s.row().maxed())
			.thenComparingDouble(s -> s.row().priced() ? s.row().instant() : Double.MAX_VALUE));
		classShardsOf = all;
		classShardsFor = dungeonClass;
		classShards = out;
		return out;
	}

	/** Shards that matter in dungeons for one class, by priority, with a check when maxed. Left click runs /bz. */
	private void drawClassShards(GuiGraphicsExtractor graphics, Font font, int mouseX, int mouseY, float x, float y, float w, float h, ProfileViewer.Profile profile, List<dev.stray.client.profile.AttributeShards.Row> all) {
		List<String> classes = dev.stray.client.profile.DungeonShards.CLASSES;
		int current = shardClass;
		if (current < 0) {
			current = 0;
			for (int i = 0; i < classes.size(); i++) {
				if (classes.get(i).equalsIgnoreCase(profile.dungeons().selectedClass())) {
					current = i;
				}
			}
		}
		float pad = 10;
		float left = x + pad;
		float top = y + pad;
		float innerW = w - pad * 2;
		float cx = left;
		for (int i = 0; i < classes.size(); i++) {
			int index = i;
			cx = toggleChip(graphics, font, cx, top, mouseX, mouseY, classes.get(i), current == i, () -> { shardClass = index; listScroll = 0f; });
		}
		String credit = "Priorities by kix0n";
		int creditW = GuiDraw.smallWidth(font, credit);
		if (left + innerW - creditW > cx + 6) {
			GuiDraw.small(graphics, font, credit, left + innerW - creditW, GuiDraw.middle(top, 18), StageUi.MUTED);
		}
		top += 26;

		List<ClassShard> shards = classShards(all, current);
		float listH = y + h - pad - top;
		int columns = innerW >= 440 ? 2 : 1;
		float gap = 6;
		float cardW = (innerW - (columns - 1) * gap) / columns;
		float cardH = 36;
		float headH = 20;
		float totalH = 0;
		for (int i = 0; i < shards.size(); ) {
			int end = sectionEnd(shards, i);
			totalH += headH + (float) Math.ceil((end - i) / (double) columns) * (cardH + gap) + 4;
			i = end;
		}
		listScroll = Mth.clamp(listScroll, 0f, Math.max(0f, totalH - listH));
		boolean inList = GuiDraw.hovered(mouseX, mouseY, left, top, innerW, listH);
		boolean clip = GuiDraw.scissor(graphics, left - 2, top, innerW + 4, listH);
		float cursor = top - listScroll;
		for (int start = 0; start < shards.size(); ) {
			int end = sectionEnd(shards, start);
			int priority = shards.get(start).priority();
			int done = 0;
			for (int i = start; i < end; i++) {
				if (shards.get(i).row().maxed()) {
					done++;
				}
			}
			String title = priority == 0 ? "Not needed" : "Priority " + priority;
			ink(graphics, font, title, left, cursor + 5, priority == 0 ? StageUi.MUTED : StageUi.TEXT);
			String count = done + " / " + (end - start) + " maxed";
			GuiDraw.small(graphics, font, count, left + innerW - GuiDraw.smallWidth(font, count), cursor + 6, done == end - start ? GOLD : StageUi.MUTED);
			cursor += headH;
			for (int i = start; i < end; i++) {
				float bx = left + ((i - start) % columns) * (cardW + gap);
				float by = cursor + ((i - start) / columns) * (cardH + gap);
				if (by + cardH <= top || by >= top + listH) {
					continue;
				}
				ClassShard entry = shards.get(i);
				dev.stray.client.profile.AttributeShards.Row row = entry.row();
				dev.stray.client.profile.AttributeShards.Shard shard = row.shard();
				boolean hover = inList && GuiDraw.hovered(mouseX, mouseY, bx, by, cardW, cardH);
				card(graphics, bx, by, cardW, cardH, 8, hover ? Theme.CARD_HOVER : Theme.CARD, hover ? ACC : LINE);
				GuiDraw.icon(graphics, font, row.maxed() ? MenuFont.CHECK : MenuFont.CROSS, bx + 7, by + cardH / 2f - 8, 1.7f, row.maxed() ? GREEN : 0xFFFF6B6B);
				float textX = bx + 28;
				int have = Math.min(shard.need(), row.used() + row.owned());
				String cost = row.maxed() ? "Maxed" : row.priced() ? compact(row.instant()) : "Not on Bazaar";
				String progress = have + " / " + shard.need();
				int costW = inkWidth(font, cost);
				int progressW = GuiDraw.smallWidth(font, progress);
				float right = bx + cardW - 8;
				ink(graphics, font, clip(font, shard.name(), right - costW - 8 - textX), textX, by + 7, tierColor(shard.rarity()));
				ink(graphics, font, cost, right - costW, by + 7, row.maxed() ? GOLD : StageUi.TEXT);
				GuiDraw.small(graphics, font, clip(font, entry.effect(), right - progressW - 8 - textX), textX, by + 21, StageUi.MUTED);
				GuiDraw.small(graphics, font, progress, right - progressW, by + 21, StageUi.MUTED);
				if (hover) {
					StringBuilder tip = new StringBuilder(shard.name() + "  (" + shard.attribute() + ")");
					tip.append("\nLevel 10: ").append(entry.effect());
					tip.append("\nConsumed ").append(row.used()).append(" of ").append(shard.need())
						.append(", ").append(row.owned()).append(" unused in the hunting box");
					if (!row.maxed()) {
						tip.append("\n").append(row.left()).append(" to go: ")
							.append(row.priced() ? prettyCoins(row.instant()) + " instant buy" : "not enough on the Bazaar");
						if (!Double.isNaN(row.order())) {
							tip.append("\n").append(prettyCoins(row.order())).append(" by buy order");
						}
					}
					tip.append("\nLeft click: /bz ").append(shard.name());
					tooltip = tip.toString();
				}
				// Only the part inside the list, so a card scrolled under the class chips can't take their clicks.
				float hitTop = Math.max(by, top);
				String name = shard.name();
				hits.add(new Hit(bx, hitTop, cardW, Math.min(by + cardH, top + listH) - hitTop, () -> {
					if (minecraft != null && minecraft.player != null) {
						minecraft.player.connection.sendCommand("bz " + name);
					}
				}));
			}
			cursor += (float) Math.ceil((end - start) / (double) columns) * (cardH + gap) + 4;
			start = end;
		}
		if (clip) {
			GuiDraw.disableScissor(graphics);
		}
	}

	/** The index after the last shard with the same priority as the one at {@code start}. */
	private static int sectionEnd(List<ClassShard> shards, int start) {
		int end = start;
		while (end < shards.size() && shards.get(end).priority() == shards.get(start).priority()) {
			end++;
		}
		return end;
	}

	private List<dev.stray.client.profile.AttributeShards.Row> shardViewOf;
	private List<dev.stray.client.profile.AttributeShards.Row> shardViewRows = List.of();
	private boolean shardViewAll;
	private int shardViewSort = -1;

	/** The shard cards to show, filtered and sorted; worked out again only when the rows, filter or sort change. */
	private List<dev.stray.client.profile.AttributeShards.Row> shardView(List<dev.stray.client.profile.AttributeShards.Row> all) {
		if (all == shardViewOf && shardViewAll == shardShowAll && shardViewSort == shardSort) {
			return shardViewRows;
		}
		List<dev.stray.client.profile.AttributeShards.Row> rows = new ArrayList<>();
		for (dev.stray.client.profile.AttributeShards.Row row : all) {
			if (shardShowAll || !row.maxed()) {
				rows.add(row);
			}
		}
		Comparator<dev.stray.client.profile.AttributeShards.Row> order = switch (shardSort) {
			case 1 -> Comparator.comparingDouble(r -> Double.isNaN(r.order()) ? Double.MAX_VALUE : r.order());
			case 2 -> Comparator.comparingInt((dev.stray.client.profile.AttributeShards.Row r) -> -RARITY_ORDER.indexOf(r.shard().rarity()))
				.thenComparingDouble(r -> r.priced() ? r.instant() : Double.MAX_VALUE);
			case 3 -> Comparator.comparing(r -> r.shard().name().toLowerCase(Locale.ROOT));
			default -> Comparator.comparingDouble(r -> r.priced() ? r.instant() : Double.MAX_VALUE);
		};
		rows.sort(Comparator.comparing(dev.stray.client.profile.AttributeShards.Row::maxed).thenComparing(order));
		shardViewOf = all;
		shardViewAll = shardShowAll;
		shardViewSort = shardSort;
		shardViewRows = rows;
		return rows;
	}

	/** A chip that stays lit while {@code on}; returns the x after it. */
	private float toggleChip(GuiGraphicsExtractor graphics, Font font, float x, float y, int mouseX, int mouseY, String label, boolean on, Runnable click) {
		float w = inkWidth(font, label) + 14;
		boolean hover = GuiDraw.hovered(mouseX, mouseY, x, y, w, 18);
		SignatureLook.control(graphics, x, y, w, 18, hover, on);
		ink(graphics, font, label, x + 7, GuiDraw.middle(y, 18), on ? StageUi.TEXT : hover ? SignatureLook.SOFT : StageUi.MUTED);
		hits.add(new Hit(x, y, w, 18, click));
		return x + w + 4;
	}

	/** Kuudra clears and best wave per tier, faction reputation, Dojo scores, minibosses and the Matriarch. */
	private void drawKuudra(GuiGraphicsExtractor graphics, Font font, int mouseX, int mouseY, float x, float y, float w, float h, ProfileViewer.Profile profile) {
		dev.stray.client.profile.KuudraData.Info info = dev.stray.client.profile.KuudraData.info(profile.id());
		if (!info.any()) {
			ink(graphics, font, "No Crimson Isle data on this profile.", x + 12, y + 14, StageUi.MUTED);
			return;
		}
		float pad = PAD;
		float left = x + pad;
		float top = y + pad;
		float innerW = w - pad * 2;

		sectionTitle(graphics, font, left, top, innerW, new ItemStack(Items.FIRE_CHARGE), "Kuudra");
		String runs = prettyNumber(info.totalClears()) + " runs";
		ink(graphics, font, runs, left + innerW - inkWidth(font, runs), top + 3, StageUi.MUTED);
		top += 20;

		// One card per tier, the highest one with clears marked.
		int highest = -1;
		for (int i = 0; i < info.clears().length; i++) {
			if (info.clears()[i] > 0) {
				highest = i;
			}
		}
		int tiers = dev.stray.client.profile.KuudraData.TIERS.length;
		float gap = 6;
		float tierW = (innerW - gap * (tiers - 1)) / tiers;
		float tierH = 46;
		for (int i = 0; i < tiers; i++) {
			float tx = left + i * (tierW + gap);
			boolean top1 = i == highest;
			card(graphics, tx, top, tierW, tierH, 8, Theme.CARD, top1 ? ACC : LINE);
			GuiDraw.small(graphics, font, dev.stray.client.profile.KuudraData.TIERS[i][1], tx + 8, top + 6, top1 ? 0xFFFF8A6A : StageUi.MUTED);
			ink(graphics, font, prettyNumber(info.clears()[i]), tx + 8, top + 18, top1 ? GOLD : StageUi.TEXT);
			int wave = info.bestWave()[i];
			GuiDraw.small(graphics, font, wave > 0 ? "Best wave " + wave : "No waves", tx + 8, top + 32, StageUi.MUTED);
			if (GuiDraw.hovered(mouseX, mouseY, tx, top, tierW, tierH)) {
				tooltip = dev.stray.client.profile.KuudraData.TIERS[i][1] + " Kuudra\n" + prettyNumber(info.clears()[i]) + " completions"
					+ (wave > 0 ? "\nHighest wave reached: " + wave : "");
			}
		}
		top += tierH + 12;

		float colGap = 10;
		float leftW = (innerW - colGap) * 0.42f;
		float rightW = innerW - colGap - leftW;
		float rx = left + leftW + colGap;
		float colTop = top;

		// Faction.
		sectionTitle(graphics, font, left, top, leftW, new ItemStack(Items.BLAZE_ROD), "Faction");
		top += 20;
		boolean mages = "Mages".equalsIgnoreCase(info.faction());
		boolean barbarians = "Barbarians".equalsIgnoreCase(info.faction());
		float factionH = 46;
		card(graphics, left, top, leftW, factionH, 8, Theme.CARD, LINE);
		double best = Math.max(Math.abs(info.mages()), Math.abs(info.barbarians()));
		top = factionRow(graphics, font, left, top + 6, leftW, "Mages", info.mages(), best, mages, 0xFFB26BFF);
		factionRow(graphics, font, left, top + 2, leftW, "Barbarians", info.barbarians(), best, barbarians, 0xFFFF6B4A);
		top = colTop + 20 + factionH + 12;

		// Minibosses and the Matriarch.
		sectionTitle(graphics, font, left, top, leftW, new ItemStack(Items.MAGMA_CREAM), "Recent minibosses");
		top += 20;
		float bossesH = Math.max(info.minibosses().size() * 13 + 28, y + h - PAD - top);
		panel(graphics, left, top, leftW, bossesH);
		float bossH = Mth.clamp((bossesH - 28) / Math.max(1, info.minibosses().size()), 13f, 22f);
		top += 7;
		if (info.minibosses().isEmpty()) {
			GuiDraw.small(graphics, font, "None killed yet", left + 8, top, StageUi.MUTED);
			top += 14;
		} else {
			for (String boss : info.minibosses()) {
				ink(graphics, font, clip(font, boss, leftW - 16), left + 8, GuiDraw.middle(top, bossH), StageUi.TEXT);
				top += bossH;
			}
		}
		top += 4;
		GuiDraw.small(graphics, font, "Matriarch: " + info.pearls() + (info.pearls() == 1 ? " pearl" : " pearls") + " last time", left + 8, top, StageUi.MUTED);

		// Dojo.
		float dy = colTop;
		sectionTitle(graphics, font, rx, dy, rightW, new ItemStack(Items.IRON_SWORD), "Dojo");
		String total = prettyNumber(info.dojoTotal()) + " points";
		ink(graphics, font, total, rx + rightW - inkWidth(font, total), dy + 3, StageUi.MUTED);
		dy += 20;
		int tests = dev.stray.client.profile.KuudraData.DOJO.length;
		float dojoH = Math.max(tests * 16f + 8, y + h - PAD - dy);
		float lineH = Math.min(26f, (dojoH - 8) / tests);
		card(graphics, rx, dy, rightW, dojoH, 8, Theme.CARD, LINE);
		dy += 4;
		float timeW = 44;
		for (int i = 0; i < tests; i++) {
			int points = info.dojoPoints()[i];
			String name = dev.stray.client.profile.KuudraData.DOJO[i][1];
			String score = prettyNumber(points);
			String time = clock(info.dojoTimeMs()[i]);
			float my = GuiDraw.middle(dy, lineH);
			ink(graphics, font, name, rx + 8, my, points > 0 ? StageUi.TEXT : StageUi.MUTED);
			ink(graphics, font, score, rx + rightW - 8 - timeW - inkWidth(font, score), my, points >= 1000 ? GOLD : StageUi.TEXT);
			ink(graphics, font, time, rx + rightW - 8 - inkWidth(font, time), my, StageUi.MUTED);
			if (GuiDraw.hovered(mouseX, mouseY, rx, dy, rightW, lineH)) {
				tooltip = name + "\nBest score: " + score + (info.dojoTimeMs()[i] > 0 ? "\nTime: " + time : "");
			}
			dy += lineH;
		}
	}

	/** One faction line with its reputation and a bar against the higher of the two; returns the y after it. */
	private float factionRow(GuiGraphicsExtractor graphics, Font font, float x, float y, float w, String name, double rep, double best, boolean selected, int color) {
		String value = String.format(Locale.ROOT, "%,.0f", rep);
		ink(graphics, font, name, x + 8, y, selected ? color : StageUi.MUTED);
		ink(graphics, font, value, x + w - 8 - inkWidth(font, value), y, selected ? StageUi.TEXT : StageUi.MUTED);
		float barW = w - 16;
		GuiDraw.roundedFine(graphics, x + 8, y + 12, barW, 3, 1.5f, SignatureLook.LINE);
		if (rep > 0 && best > 0) {
			GuiDraw.roundedFine(graphics, x + 8, y + 12, Math.max(3f, (float) (barW * Math.min(1.0, rep / best))), 3, 1.5f, selected ? color : StageUi.MUTED);
		}
		return y + 19;
	}

	private void drawGear(
		GuiGraphicsExtractor graphics,
		Font font,
		int mouseX,
		int mouseY,
		float x,
		float y,
		float w,
		float h,
		ProfileViewer.Snapshot snap,
		ProfileViewer.Profile profile
	) {
		ProfileViewer.Extras extras = profile.extras();
		if (profile.armor().vacant() && extras.vacant()) {
			ink(graphics, font, ProfileViewer.itemsLoading() ? "Loading gear..." : "Gear is hidden or empty.", x + 12, y + 14, StageUi.MUTED);
			return;
		}
		float modelW = Mth.clamp((w - PAD * 2) * 0.30f, 110f, 200f);
		float modelX = x + PAD;
		panel(graphics, modelX, y + PAD, modelW, h - PAD * 2);
		float gearX = modelX + modelW + GAP;
		panel(graphics, gearX, y + PAD, x + w - PAD - gearX, h - PAD * 2);
		float rx = gearX + 10;
		float rw = x + w - PAD - 10 - rx;
		int hovered = -1;

		// Right side first so a hovered wardrobe set can be previewed on the model.
		float cy = y + PAD + 9;
		float gap = 4f;
		slot = Mth.clamp(Math.min((rw - 8 * gap) / 9f, (h - 130) / 5f - gap), 16f, 40f);
		float step = slot + gap;
		StageUi.label(graphics, font, "Wearing", rx, cy, StageUi.MUTED);
		float eqX = rx + 4 * step + 14;
		StageUi.label(graphics, font, "Equipment", eqX, cy, StageUi.MUTED);
		cy += 11;
		int[] order = {3, 2, 1, 0};
		for (int i = 0; i < 4; i++) {
			drawSlot(graphics, font, mouseX, mouseY, rx + i * step, cy, profile.armor().at(i < profile.armor().size() ? order[i] : i));
			drawSlot(graphics, font, mouseX, mouseY, eqX + i * step, cy, extras.equipment().at(i));
		}
		cy += slot + 10;

		boolean hasEquipWardrobe = !extras.equipmentWardrobe().vacant();
		boolean showLoadouts = equipPage == -2 && !extras.loadouts().isEmpty();
		boolean showEquip = hasEquipWardrobe && equipPage == -1;
		float tabX = rx;
		tabX = paneChip(graphics, font, mouseX, mouseY, tabX, cy - 2, "Wardrobe", !showEquip && !showLoadouts, () -> equipPage = 0);
		if (hasEquipWardrobe) {
			tabX = paneChip(graphics, font, mouseX, mouseY, tabX, cy - 2, "Equipment Wardrobe", showEquip, () -> equipPage = -1);
		}
		if (!extras.loadouts().isEmpty()) {
			paneChip(graphics, font, mouseX, mouseY, tabX, cy - 2, "Loadouts", showLoadouts, () -> {
				equipPage = -2;
				listScroll = 0f;
			});
		}
		if (showLoadouts) {
			ProfileViewer.Loadout over = drawLoadouts(graphics, font, mouseX, mouseY, rx, cy + 22, rw, y + h - PAD - 8 - (cy + 22), profile);
			drawGearModel(graphics, font, modelX, y, modelW, h, snap, over == null ? gearOf(profile.armor()) : loadoutGear(profile, over), over == null ? "Wearing now" : loadoutName(over));
			return;
		}
		ProfileViewer.Bag bag = showEquip ? extras.equipmentWardrobe() : extras.wardrobe();
		int pages = Math.max(1, (int) Math.ceil(bag.size() / 36.0));
		wardrobePage = Mth.clamp(wardrobePage, 0, pages - 1);
		if (pages > 1) {
			float px = rx + rw;
			for (int i = pages - 1; i >= 0; i--) {
				String label = String.valueOf(i + 1);
				float pw = inkWidth(font, label) + 12;
				px -= pw;
				boolean on = i == wardrobePage;
				boolean over = GuiDraw.hovered(mouseX, mouseY, px, cy - 2, pw, 16);
				if (on || over) {
					GuiDraw.roundedFine(graphics, px, cy - 2, pw, 16, StageUi.CONTROL_R, on ? StageUi.TILE_SEL : StageUi.CHIP);
				}
				ink(graphics, font, label, px + 6, GuiDraw.middle(cy - 2, 16), on ? StageUi.TEXT : StageUi.MUTED);
				int page = i;
				hits.add(new Hit(px, cy - 2, pw, 16, () -> wardrobePage = page));
				px -= 3;
			}
		}
		cy += 30;
		int equippedCol = -1;
		int worn = showEquip ? extras.equipmentSlot() : extras.wardrobeSlot();
		if (worn > 0) {
			int set = worn - 1;
			if (set / 9 == wardrobePage) {
				equippedCol = set % 9;
			}
		}
		for (int col = 0; col < 9; col++) {
			float sx = rx + col * step;
			float colH = 4 * step - gap;
			boolean over = GuiDraw.hovered(mouseX, mouseY, sx - 1, cy - 1, slot + 2, colH + 2);
			if (col == equippedCol) {
				GuiDraw.roundedFine(graphics, sx - 2, cy - 2, slot + 4, colH + 4, StageUi.CONTROL_R, StageUi.TILE_SEL);
				StageUi.dot(graphics, sx + slot * 0.5f, cy + colH + 6);
			} else if (over) {
				GuiDraw.roundedFine(graphics, sx - 2, cy - 2, slot + 4, colH + 4, StageUi.CONTROL_R, 0x0CFFFFFF);
			}
			if (over && !showEquip) {
				hovered = col;
			}
			for (int row = 0; row < 4; row++) {
				int index = wardrobePage * 36 + row * 9 + col;
				ProfileViewer.SlotItem item = bag.at(index);
				if (col == equippedCol && item.empty()) {
					item = showEquip ? extras.equipment().at(row) : profile.armor().at(3 - row);
				}
				drawSlot(graphics, font, mouseX, mouseY, sx, cy + row * step, item);
			}
			ink(graphics, font, String.valueOf(wardrobePage * 9 + col + 1), sx + (slot - inkWidth(font, String.valueOf(wardrobePage * 9 + col + 1))) * 0.5f, cy - 11, col == equippedCol ? StageUi.TEXT : StageUi.MUTED);
		}

		// Model: the hovered wardrobe set, otherwise what they wear now.
		PlayerPreview.Gear gear = gearOf(profile.armor());
		String caption = "Wearing now";
		if (hovered >= 0 && hovered != equippedCol) {
			int base = wardrobePage * 36 + hovered;
			ProfileViewer.Bag w4 = extras.wardrobe();
			gear = new PlayerPreview.Gear(stackOf(w4.at(base)), stackOf(w4.at(base + 9)), stackOf(w4.at(base + 18)), stackOf(w4.at(base + 27)));
			caption = "Wardrobe slot " + (wardrobePage * 9 + hovered + 1);
		}
		drawGearModel(graphics, font, modelX, y, modelW, h, snap, gear, caption);
	}

	/** One saved set of a wardrobe; what's worn of it isn't in the wardrobe, so that comes from {@code worn}. */
	private static ProfileViewer.SlotItem setPiece(ProfileViewer.Bag wardrobe, int set, int row, boolean on, ProfileViewer.SlotItem worn) {
		if (set <= 0) {
			return null;
		}
		ProfileViewer.SlotItem item = wardrobe.at((set - 1) / 9 * 36 + row * 9 + (set - 1) % 9);
		return on && (item == null || item.empty()) ? worn : item;
	}

	private static ProfileViewer.SlotItem loadoutArmor(ProfileViewer.Profile profile, ProfileViewer.Loadout loadout, int row) {
		ProfileViewer.Extras extras = profile.extras();
		return setPiece(extras.wardrobe(), loadout.armor(), row, loadout.armor() == extras.wardrobeSlot(), profile.armor().at(3 - row));
	}

	private static PlayerPreview.Gear loadoutGear(ProfileViewer.Profile profile, ProfileViewer.Loadout loadout) {
		return new PlayerPreview.Gear(stackOf(loadoutArmor(profile, loadout, 0)), stackOf(loadoutArmor(profile, loadout, 1)),
			stackOf(loadoutArmor(profile, loadout, 2)), stackOf(loadoutArmor(profile, loadout, 3)));
	}

	private static String loadoutName(ProfileViewer.Loadout loadout) {
		return loadout.name().isBlank() ? "Loadout " + loadout.id() : loadout.name();
	}

	/** The saved loadouts as cards: armor, equipment and pet, with the power stone and tuning. Returns the hovered one. */
	private ProfileViewer.Loadout drawLoadouts(GuiGraphicsExtractor graphics, Font font, int mouseX, int mouseY, float x, float y, float w, float h, ProfileViewer.Profile profile) {
		List<ProfileViewer.Loadout> loadouts = profile.extras().loadouts();
		ProfileViewer.Extras extras = profile.extras();
		int cols = w >= 380f ? 2 : 1;
		float gap = 6f;
		float cardW = (w - gap * (cols - 1)) / cols;
		float size = Mth.clamp((cardW - 16f - 7 * 2f - 2 * 7f) / 9f, 12f, 24f);
		float cardH = size + 29f;
		float totalH = (loadouts.size() + cols - 1) / cols * (cardH + gap) - gap;
		listScroll = Mth.clamp(listScroll, 0f, Math.max(0f, totalH - h));
		boolean inside = GuiDraw.hovered(mouseX, mouseY, x, y, w, h);
		int mx = inside ? mouseX : -10000;
		ProfileViewer.Loadout hovered = null;
		float kept = slot;
		slot = size;
		boolean clip = GuiDraw.scissor(graphics, x - 3, y, w + 6, h);
		for (int i = 0; i < loadouts.size(); i++) {
			ProfileViewer.Loadout loadout = loadouts.get(i);
			float cx = x + i % cols * (cardW + gap);
			float cy = y + i / cols * (cardH + gap) - listScroll;
			if (cy + cardH < y || cy > y + h) {
				continue;
			}
			boolean over = GuiDraw.hovered(mx, mouseY, cx, cy, cardW, cardH);
			if (over) {
				hovered = loadout;
			}
			card(graphics, cx, cy, cardW, cardH, 6, over ? Theme.CARD_HOVER : Theme.CARD, LINE);
			List<String> facts = new ArrayList<>();
			if (!loadout.power().isBlank()) {
				facts.add(prettyPower(loadout.power()));
			}
			if (loadout.tuning() > 0) {
				facts.add("Tuning " + loadout.tuning());
			}
			if (loadout.mountain() > 0) {
				facts.add("HOTM " + loadout.mountain());
			}
			if (loadout.forest() > 0) {
				facts.add("HOTF " + loadout.forest());
			}
			String name = clip(font, loadoutName(loadout), cardW * 0.5f);
			ink(graphics, font, name, cx + 8, cy + 7, StageUi.TEXT);
			String fact = clip(font, String.join("  ", facts), cardW - 28 - inkWidth(font, name));
			ink(graphics, font, fact, cx + cardW - 8 - inkWidth(font, fact), cy + 7, StageUi.MUTED);
			float sx = cx + 8;
			float sy = cy + 21;
			for (int row = 0; row < 4; row++) {
				drawSlot(graphics, font, mx, mouseY, sx, sy, loadoutArmor(profile, loadout, row));
				sx += size + 2;
			}
			sx += 5;
			for (int row = 0; row < 4; row++) {
				drawSlot(graphics, font, mx, mouseY, sx, sy, setPiece(extras.equipmentWardrobe(), loadout.equipment(), row,
					loadout.equipment() == extras.equipmentSlot(), extras.equipment().at(row)));
				sx += size + 2;
			}
			sx += 5;
			drawSlot(graphics, font, mx, mouseY, sx, sy, null);
			for (ProfileViewer.Pet pet : profile.pets()) {
				if (!loadout.pet().isBlank() && loadout.pet().equals(pet.uid())) {
					ItemStack icon = petStack(pet);
					paintItem(graphics, font, icon, sx + 1.5f, sy + 1.5f, size - 3f, false);
					if (GuiDraw.hovered(mx, mouseY, sx, sy, size, size)) {
						hoverStack = icon;
					}
					break;
				}
			}
		}
		if (clip) {
			GuiDraw.disableScissor(graphics);
		}
		slot = kept;
		return hovered;
	}

	/** The Gear page's model column. */
	private void drawGearModel(GuiGraphicsExtractor graphics, Font font, float modelX, float y, float modelW, float h, ProfileViewer.Snapshot snap, PlayerPreview.Gear gear, String caption) {
		float modelY = y + PAD + 8;
		float modelH = h - PAD * 2 - 34;
		float size = 110f;
		StageUi.floor(graphics, modelX + modelW * 0.5f, PlayerPreview.equippedFeet(modelY, modelW - 4, modelH, size, snap.uuid()), Math.min(64f, modelW * 0.3f));
		hits.add(new Hit(modelX, y + PAD, modelW, h - PAD * 2, () -> rotating = true));
		PlayerPreview.drawEquipped(graphics, modelX + 2, modelY, modelW - 4, modelH, yaw, 0f,
			new PlayerPreview.View(viewScale, viewCx, viewCy, viewLift), gear, size, skinOf(snap), snap.uuid());
		ink(graphics, font, caption, modelX + (modelW - inkWidth(font, caption)) * 0.5f, y + h - PAD - 17, StageUi.MUTED);
	}

	private void drawItems(
		GuiGraphicsExtractor graphics,
		Font font,
		int mouseX,
		int mouseY,
		float x,
		float y,
		float w,
		float h,
		ProfileViewer.Profile profile
	) {
		if (profile.inventory().vacant() && profile.ender().isEmpty() && profile.backpacks().isEmpty() && profile.extras().vacant()) {
			if (ProfileViewer.itemsLoading()) {
				ink(graphics, font, "Loading inventory...", x + 12, y + 14, StageUi.MUTED);
			} else {
				ink(graphics, font, "Inventory is hidden or empty.", x + 12, y + 14, StageUi.MUTED);
			}
			return;
		}
		panel(graphics, x + PAD, y + PAD, w - PAD * 2, h - PAD * 2);
		x += PAD;
		y += PAD + 4;
		w -= PAD * 2;
		h -= PAD * 2 + 4;
		List<Pane> panes = panes(profile);
		Pane pane = panes.get(0);
		for (Pane candidate : panes) {
			if (candidate.name().equals(paneName)) {
				pane = candidate;
			}
		}
		paneName = pane.name();
		float chipY = y + 4;
		float chipX = x + 8;
		for (Pane candidate : panes) {
			String label = candidate.name();
			float cw = inkWidth(font, label) + 14 + 5;
			if (chipX + cw > x + w - 4) {
				chipX = x + 8;
				chipY += 20;
			}
			chipX = paneChip(graphics, font, mouseX, mouseY, chipX, chipY, label, candidate.name().equals(paneName), () -> {
				if (!paneName.equals(candidate.name())) {
					tabAnim = 0.35f;
				}
				paneName = candidate.name();
				itemPage = 0;
				listScroll = 0f;
			});
		}
		float bottom = y + h - 6;
		float rowY = chipY + 22;

		List<ProfileViewer.Bag> pages = pane.pages();
		boolean paged = pages.size() > 1;
		boolean accessories = "Accessories".equals(paneName);
		float rowH = 0f;
		if (paged) {
			float px = x + 8;
			for (int i = 0; i < pages.size(); i++) {
				String label = pages.get(i).name().isBlank() || accessories ? String.valueOf(i + 1) : shortPage(pages.get(i).name(), i);
				float pw = inkWidth(font, label) + 12;
				if (px + pw > x + w - 120 && px > x + 8) {
					px = x + 8;
					rowY += 19;
				}
				boolean on = i == itemPage;
				boolean over = GuiDraw.hovered(mouseX, mouseY, px, rowY, pw, 16);
				if (on || over) {
					GuiDraw.roundedFine(graphics, px, rowY, pw, 16, StageUi.CONTROL_R, on ? StageUi.TILE_SEL : StageUi.CHIP);
				}
				ink(graphics, font, label, px + 6, GuiDraw.middle(rowY, 16), on ? StageUi.TEXT : StageUi.MUTED);
				int page = i;
				hits.add(new Hit(px, rowY, pw, 16, () -> {
					itemPage = page;
					listScroll = 0f;
				}));
				px += pw + 3;
			}
			rowH = 20f;
		}
		if (accessories) {
			ProfileViewer.Extras extras = profile.extras();
			String mp = prettyNumber(Math.max(0, extras.magicalPower()));
			float vx = x + w - 10 - inkWidth(font, mp);
			ink(graphics, font, mp, vx, GuiDraw.middle(rowY, 16), 0xFFE7B0FF);
			StageUi.label(graphics, font, "Magical power", vx - 6 - StageUi.labelWidth(font, "Magical power"), GuiDraw.middle(rowY, 16) + 1, StageUi.MUTED);
			hits.add(new Hit(vx - 90, rowY, x + w - vx + 90, 16, () -> { }));
			if (GuiDraw.hovered(mouseX, mouseY, vx - 90, rowY, x + w - vx + 90, 16)) {
				String power = extras.selectedPower() == null || extras.selectedPower().isBlank() ? "none" : prettyPower(extras.selectedPower());
				tooltip = "Magical power " + mp + "\nSelected power: " + power;
			}
			rowH = 20f;
		}

		ProfileViewer.Bag bag = pages.isEmpty() ? ProfileViewer.Bag.empty("Empty", 9, 0) : pages.get(Math.max(0, Math.min(itemPage, pages.size() - 1)));
		boolean playerInv = "Inventory".equals(paneName);
		boolean armor = playerInv && !profile.armor().vacant();
		int cols = playerInv ? 9 : Math.max(1, bag.columns());
		int rows = playerInv && bag.size() >= 36 ? 4 : Math.max(1, bag.rows());
		float top = rowY + rowH + (rowH > 0 ? 2f : 0f);
		float availW = w - 16;
		float availH = bottom - top;
		float armorGap = armor ? 10f : 0f;
		float hotbarGap = playerInv && bag.size() >= 36 ? 8f : 0f;
		float gap = SLOT_GAP;
		float byWidth = (availW - armorGap - (cols - 1) * gap) / (cols + (armor ? 1 : 0));
		float byHeight = (availH - hotbarGap - (rows - 1) * gap) / rows;
		slot = Mth.clamp(Math.min(byWidth, byHeight), 14f, 40f);

		float step = slot + gap;
		float gridW = (armor ? slot + armorGap : 0f) + cols * slot + (cols - 1) * gap;
		float gridH = rows * slot + (rows - 1) * gap + hotbarGap;
		float gridX = x + (w - gridW) * 0.5f;
		boolean overflow = gridH > availH + 0.5f;
		float scroll = 0f;
		if (overflow) {
			listScroll = Mth.clamp(listScroll, 0f, gridH - availH);
			scroll = listScroll;
		}
		float gridY = overflow ? top - scroll : top + Math.max(0f, (availH - gridH) * 0.35f);
		boolean clip = GuiDraw.scissor(graphics, x, top - 1, w, availH + 2);
		if (playerInv && armor) {
			drawArmor(graphics, font, mouseX, mouseY, gridX, gridY + (gridH - 4 * step + gap) * 0.5f, profile.armor());
			gridX += slot + armorGap;
		}
		if (playerInv && bag.size() >= 36) {
			drawGrid(graphics, font, mouseX, mouseY, gridX, gridY, 9, 3, bag, 9);
			drawGrid(graphics, font, mouseX, mouseY, gridX, gridY + 3 * step + hotbarGap - gap, 9, 1, bag, 0);
		} else if (!bag.vacant() || bag.size() > 0) {
			drawGrid(graphics, font, mouseX, mouseY, gridX, gridY, cols, rows, bag, 0);
		} else {
			ink(graphics, font, "Nothing in this bag.", gridX, gridY + 6, StageUi.MUTED);
		}
		if (clip) {
			GuiDraw.disableScissor(graphics);
		}
		if (overflow && !GuiDraw.hovered(mouseX, mouseY, x, top, w, availH)) {
			hoverStack = ItemStack.EMPTY;
		}
	}

	private static String prettyPower(String id) {
		String[] parts = id.toLowerCase(Locale.ROOT).split("_");
		StringBuilder b = new StringBuilder();
		for (String part : parts) {
			if (part.isEmpty()) {
				continue;
			}
			if (b.length() > 0) {
				b.append(' ');
			}
			b.append(Character.toUpperCase(part.charAt(0))).append(part.substring(1));
		}
		return b.toString();
	}

	private record Pane(String name, List<ProfileViewer.Bag> pages) {
	}

	/** Big bags as pages of {@code size} slots, the way the game pages them. */
	private static List<ProfileViewer.Bag> split(ProfileViewer.Bag bag, int size) {
		if (bag.size() <= size) {
			return List.of(bag);
		}
		List<ProfileViewer.Bag> out = new ArrayList<>();
		for (int start = 0; start < bag.size(); start += size) {
			List<ProfileViewer.SlotItem> part = new ArrayList<>(bag.slots().subList(start, Math.min(bag.size(), start + size)));
			ProfileViewer.Bag page = new ProfileViewer.Bag(bag.name(), bag.columns(), List.copyOf(part));
			if (!page.vacant() || out.isEmpty()) {
				out.add(page);
			}
		}
		return out;
	}

	private static List<Pane> panes(ProfileViewer.Profile profile) {
		List<Pane> out = new ArrayList<>();
		out.add(new Pane("Inventory", List.of(profile.inventory())));
		if (!profile.ender().isEmpty()) {
			out.add(new Pane("Ender Chest", profile.ender()));
		}
		if (!profile.backpacks().isEmpty()) {
			out.add(new Pane("Backpacks", profile.backpacks()));
		}
		ProfileViewer.Extras extras = profile.extras();
		for (ProfileViewer.Bag bag : List.of(extras.accessories(), extras.vault(), extras.quiver(), extras.potions(), extras.fishing())) {
			if (!bag.vacant()) {
				out.add(new Pane(bag.name(), split(bag, 45)));
			}
		}
		for (ProfileViewer.Bag bag : extras.other()) {
			out.add(new Pane(bag.name(), List.of(bag)));
		}
		return out;
	}

	private float paneChip(
		GuiGraphicsExtractor graphics,
		Font font,
		int mouseX,
		int mouseY,
		float x,
		float y,
		String label,
		boolean on,
		Runnable click
	) {
		float w = inkWidth(font, label) + 14;
		boolean over = GuiDraw.hovered(mouseX, mouseY, x, y, w, 16);
		SignatureLook.control(graphics, x, y, w, 16, over, on);
		ink(graphics, font, label, x + 7, GuiDraw.middle(y, 16), on ? StageUi.TEXT : StageUi.MUTED);
		hits.add(new Hit(x, y, w, 16, click));
		return x + w + 5;
	}

	private void drawArmor(
		GuiGraphicsExtractor graphics,
		Font font,
		int mouseX,
		int mouseY,
		float x,
		float y,
		ProfileViewer.Bag armor
	) {
		int[] order = {3, 2, 1, 0};
		for (int i = 0; i < 4; i++) {
			int index = i < armor.size() ? order[i] : i;
			drawSlot(graphics, font, mouseX, mouseY, x, y + i * (slot + SLOT_GAP), armor.at(index));
		}
	}

	private void drawGrid(
		GuiGraphicsExtractor graphics,
		Font font,
		int mouseX,
		int mouseY,
		float x,
		float y,
		int cols,
		int rows,
		ProfileViewer.Bag bag,
		int start
	) {
		for (int row = 0; row < rows; row++) {
			for (int col = 0; col < cols; col++) {
				int index = start + row * cols + col;
				drawSlot(graphics, font, mouseX, mouseY, x + col * (slot + SLOT_GAP), y + row * (slot + SLOT_GAP), bag.at(index));
			}
		}
	}

	private void drawSlot(
		GuiGraphicsExtractor graphics,
		Font font,
		int mouseX,
		int mouseY,
		float x,
		float y,
		ProfileViewer.SlotItem item
	) {
		boolean hover = GuiDraw.hovered(mouseX, mouseY, x, y, slot, slot);
		card(graphics, x, y, slot, slot, 6, hover ? Theme.CARD_HOVER : Theme.CARD, hover ? ACC : LINE);
		if (item == null || item.empty()) {
			return;
		}
		ItemStack stack = stackOf(item);
		if (stack.isEmpty()) {
			return;
		}
		float pad = Math.max(1f, slot * 0.08f);
		paintItem(graphics, font, stack, x + pad, y + pad, slot - pad * 2f, true);
		if (hover) {
			hoverStack = stack;
		}
	}

	private static ItemStack stackOf(ProfileViewer.SlotItem item) {
		if (item == null || item.empty()) {
			return ItemStack.EMPTY;
		}
		String raw = item.id() == null ? "" : item.id().trim();
		ItemIds.Preview preview;
		if (raw.isBlank()) {
			preview = ItemIds.resolve(item.name());
		} else if (raw.contains(":")) {
			preview = ItemIds.resolve(raw);
		} else {
			preview = ItemIds.resolve("sb:" + raw);
		}
		ItemStack stack = preview.stack();
		if (stack == null || stack.isEmpty()) {
			return ItemStack.EMPTY;
		}
		stack = dressed(stack.copy(), item.look());
		stack.setCount(Math.max(1, item.count()));
		List<String> lore = item.lore();
		if (lore != null && !lore.isEmpty()) {
			ItemText.fromLegacy(item.name(), lore).apply(stack);
		} else {
			String loreId = raw.contains(":") ? raw.substring(raw.indexOf(':') + 1) : raw;
			if (!loreId.isBlank()) {
				SkyblockLore.request(loreId);
				ItemText text = SkyblockLore.get(loreId);
				if (text != null && text.present()) {
					text.apply(stack);
				} else if (item.name() != null && !item.name().isBlank()) {
					ItemText.fromLegacy(item.name(), List.of()).apply(stack);
				}
			}
		}
		return stack;
	}

	/** Gives an item the dye and skin that player put on it (moving, for animated ones). */
	private static ItemStack dressed(ItemStack stack, ProfileViewer.Look look) {
		if (look == null || look == ProfileViewer.Look.PLAIN) {
			return stack;
		}
		if (!look.texture().isBlank()) {
			ResolvableProfile skin = CustomItems.animatedSkin(look.skin());
			ItemStack head = stack.is(Items.PLAYER_HEAD) ? stack : new ItemStack(Items.PLAYER_HEAD);
			head.set(DataComponents.PROFILE, skin != null ? skin : CustomItems.headTexture(look.texture()));
			return head;
		}
		if (look.leather() < 0) {
			return stack;
		}
		Item leather = switch (look.leather()) {
			case 0 -> Items.LEATHER_HELMET;
			case 1 -> Items.LEATHER_CHESTPLATE;
			case 2 -> Items.LEATHER_LEGGINGS;
			default -> Items.LEATHER_BOOTS;
		};
		ItemStack piece = stack.is(leather) ? stack : new ItemStack(leather);
		Integer moving = CustomItems.animatedDye(look.dye(), 3 - look.leather());
		Integer rgb = moving != null ? moving : look.rgb();
		if (rgb == null) {
			piece.remove(DataComponents.DYED_COLOR);
		} else {
			piece.set(DataComponents.DYED_COLOR, new DyedItemColor(rgb));
		}
		return piece;
	}

	private PlayerPreview.Gear gearOf(ProfileViewer.Bag armor) {
		if (armor == null || armor.vacant()) {
			return PlayerPreview.Gear.none();
		}
		return new PlayerPreview.Gear(
			stackOf(armor.at(3)),
			stackOf(armor.at(2)),
			stackOf(armor.at(1)),
			stackOf(armor.at(0))
		);
	}

	private void sectionTitle(GuiGraphicsExtractor graphics, Font font, float x, float y, float w, ItemStack icon, String title) {
		paintItem(graphics, font, icon, x, y - 1, 14, false);
		ink(graphics, font, clip(font, title, w - 18), x + 18, y + 2, StageUi.TEXT);
	}

	private void paintItem(GuiGraphicsExtractor graphics, Font font, ItemStack stack, float x, float y, float size, boolean decorations) {
		if (stack == null || stack.isEmpty() || size <= 1f) {
			return;
		}
		float scale = size / 16f;
		LocalPlayer player = minecraft.player;
		graphics.pose().pushMatrix();
		graphics.pose().translate(x, y);
		graphics.pose().scale(scale, scale);
		if (player == null) {
			graphics.item(stack, 0, 0);
		} else {
			graphics.item(player, stack, 0, 0, 1);
		}
		if (decorations) {
			graphics.itemDecorations(font, stack, 0, 0);
		}
		graphics.pose().popMatrix();
	}

	private void chip(GuiGraphicsExtractor graphics, Font font, float x, float y, float w, int mouseX, int mouseY, String label, Runnable click) {
		boolean hover = GuiDraw.hovered(mouseX, mouseY, x, y, w, 18);
		if (hover) {
			GuiDraw.roundedFine(graphics, x, y, w, 18, StageUi.CONTROL_R, StageUi.CHIP_HOVER);
		}
		ink(graphics, font, label, x + (w - inkWidth(font, label)) * 0.5f, GuiDraw.middle(y, 18), hover ? StageUi.TEXT : StageUi.MUTED);
		hits.add(new Hit(x, y, w, 18, click));
	}

	/** Borderless soft card; selected ones get a faint white edge. */
	private static void card(GuiGraphicsExtractor graphics, float x, float y, float w, float h, float r, int fill, int line) {
		int f = fill == Theme.CARD_HOVER ? StageUi.CHIP_HOVER : fill == Theme.PANEL ? SignatureLook.BG : StageUi.CHIP;
		float radius = Math.min(StageUi.CONTROL_R, Math.min(w, h) * 0.5f);
		float[] b = GuiDraw.snap(graphics, x, y, w, h);
		GuiDraw.roundedFine(graphics, b[0], b[1], b[2], b[3], radius, f);
		GuiDraw.hairline(graphics, b[0], b[1], b[2], b[3], radius, line == ACC ? ACC : SignatureLook.LINE);
	}

	private void layout() {
		windowW = Math.min(MENU_W, Math.max(360, (width - 16) / (VIEW * MenuScale.unit())));
		windowH = Math.min(MENU_H, Math.max(220, (height - 16) / (VIEW * MenuScale.unit())));
		if (!placed) {
			windowX = (width - windowW) * 0.5f;
			windowY = (height - windowH) * 0.5f;
			placed = true;
		}
		float view = MenuScale.view(windowW, windowH, width, height, VIEW);
		windowX = MenuScale.keepOnScreen(windowX, windowW, width, view);
		windowY = MenuScale.keepOnScreen(windowY, windowH, height, view);
	}

	private void tickAnim() {
		long now = System.nanoTime();
		dt = Mth.clamp((now - lastNs) / 1_000_000_000f, 0.008f, 0.05f);
		lastNs = now;
		if (closing) {
			appear = Math.max(0f, appear - dt / 0.14f);
			if (appear <= 0f) {
				closing = false;
				super.onClose();
			}
		} else {
			appear = Math.min(1f, appear + dt / 0.22f);
		}
		tabAnim = Math.min(1f, tabAnim + dt / 0.2f);
	}

	@Override
	public void onClose() {
		if (closing) {
			return;
		}
		closing = true;
		queryFocused = false;
	}

	private void load() {
		listScroll = 0f;
		selectedPet = -1;
		hotmTree = -1;
		profileList = false;
		if (query.isBlank()) {
			ProfileViewer.openSelf();
		} else {
			ProfileViewer.load(query);
		}
	}

	private float localX(double mx) {
		return (float) ((mx - viewCx) / viewScale + viewCx);
	}

	private float localY(double my) {
		return (float) ((my - viewCy - viewLift) / viewScale + viewCy);
	}

	private static ItemStack skillIcon(String name) {
		return switch (name == null ? "" : name) {
			case "Farming" -> new ItemStack(Items.WHEAT);
			case "Mining" -> new ItemStack(Items.DIAMOND_PICKAXE);
			case "Combat" -> new ItemStack(Items.DIAMOND_SWORD);
			case "Foraging" -> new ItemStack(Items.JUNGLE_SAPLING);
			case "Fishing" -> new ItemStack(Items.FISHING_ROD);
			case "Enchanting" -> new ItemStack(Items.ENCHANTING_TABLE);
			case "Alchemy" -> new ItemStack(Items.BREWING_STAND);
			case "Taming" -> new ItemStack(Items.BONE);
			case "Carpentry" -> new ItemStack(Items.CRAFTING_TABLE);
			case "Runecrafting" -> new ItemStack(Items.END_CRYSTAL);
			case "Social" -> new ItemStack(Items.CAKE);
			case "Catacombs" -> sky("DUNGEON_STONE");
			case "Healer", "Mage", "Berserk", "Archer", "Tank" -> classIcon(name);
			default -> new ItemStack(Items.PAPER);
		};
	}

	private static ItemStack slayerIcon(String name) {
		return switch (name == null ? "" : name) {
			case "Zombie" -> new ItemStack(Items.ROTTEN_FLESH);
			case "Spider" -> new ItemStack(Items.SPIDER_EYE);
			case "Wolf" -> new ItemStack(Items.BONE);
			case "Enderman" -> new ItemStack(Items.ENDER_PEARL);
			case "Blaze" -> new ItemStack(Items.BLAZE_ROD);
			case "Vampire" -> new ItemStack(Items.REDSTONE);
			default -> new ItemStack(Items.IRON_SWORD);
		};
	}

	private static ItemStack classIcon(String name) {
		return switch (name == null ? "" : name) {
			case "Healer" -> new ItemStack(Items.GOLDEN_APPLE);
			case "Mage" -> new ItemStack(Items.BLAZE_ROD);
			case "Berserk" -> new ItemStack(Items.DIAMOND_AXE);
			case "Archer" -> new ItemStack(Items.BOW);
			case "Tank" -> new ItemStack(Items.DIAMOND_CHESTPLATE);
			default -> new ItemStack(Items.IRON_SWORD);
		};
	}

	private ProfileViewer.Pet shownPetResolved(List<ProfileViewer.Pet> pets) {
		if (pets == null || pets.isEmpty()) {
			return null;
		}
		if (selectedPet >= 0 && selectedPet < pets.size()) {
			return pets.get(selectedPet);
		}
		for (ProfileViewer.Pet pet : pets) {
			if (pet.active()) {
				return pet;
			}
		}
		return pets.get(0);
	}

	private static String aliasPerk(String id) {
		return ProfileViewer.perkAlias(id);
	}

	private static String perkName(String id) {
		return switch (id == null ? "" : id) {
			case "special_0" -> "Peak of the Mountain";
			case "mining_speed_2" -> "Speedy Mineman";
			case "mining_fortune_2" -> "Fortunate Mineman";
			case "pickaxe_toss" -> "Pickobulus";
			case "daily_effect" -> "Sky Mall";
			case "random_event" -> "Luck of the Cave";
			case "mining_experience" -> "Seasoned Mineman";
			case "fortunate" -> "Gem Lover";
			case "forge_time", "quick_forge" -> "Quick Forge";
			case "gifts_from_the_departed" -> "Gifts from the Departed";
			case "hungry_for_more", "dead_mans_chest" -> "Dead Man's Chest";
			case "warm_hearted", "warm_heart" -> "Warm Hearted";
			default -> prettyPerk(id);
		};
	}

	private static String prettyPerk(String id) {
		if (id == null || id.isBlank()) {
			return "";
		}
		String cleaned = id.replace('_', ' ').trim();
		StringBuilder out = new StringBuilder(cleaned.length());
		boolean cap = true;
		for (int i = 0; i < cleaned.length(); i++) {
			char ch = cleaned.charAt(i);
			if (ch == ' ') {
				out.append(ch);
				cap = true;
				continue;
			}
			out.append(cap ? Character.toUpperCase(ch) : Character.toLowerCase(ch));
			cap = false;
		}
		return out.toString();
	}

	private static boolean pickaxeAbility(String id) {
		return switch (id == null ? "" : id) {
			case "mining_speed_boost", "pickaxe_toss", "pickobulus", "maniac_miner", "anomalous_desire",
				"gemstone_infusion", "sheer_force", "vein_seeker" -> true;
			default -> false;
		};
	}

	private static int perkMax(String id) {
		return switch (id == null ? "" : id) {
			case "mole" -> 200;
			case "professional" -> 140;
			case "efficient_miner", "mining_experience", "seasoned_mineman", "gifts_from_the_departed",
				"strong_arm", "steady_hand", "eager_adventurer" -> 100;
			case "random_event", "luck_of_the_cave", "lonesome_miner" -> 45;
			case "subterranean_fisher" -> 40;
			case "old_school", "fortunate", "gem_lover", "forge_time", "quick_forge", "surveyor",
				"metal_head", "blockhead", "great_explorer" -> 20;
			case "special_0", "core_of_the_mountain", "mining_master" -> 10;
			case "mining_speed_boost", "precision_mining", "pickaxe_toss", "pickobulus", "daily_effect",
				"sky_mall", "front_loaded", "daily_grind", "daily_powder", "anomalous_desire",
				"maniac_miner", "gemstone_infusion", "sheer_force", "miners_blessing", "mineshaft_mayhem" -> 1;
			default -> 50;
		};
	}

	private static boolean perkMaxed(String id, int level) {
		return level > 0 && level >= perkMax(id);
	}

	private static ItemStack perkIcon(String id, boolean unlocked, int level) {
		String key = id == null ? "" : id;
		if ("special_0".equals(key) || "core_of_the_mountain".equals(key)) {
			return new ItemStack(unlocked ? Items.REDSTONE_BLOCK : Items.BEDROCK);
		}
		if (pickaxeAbility(key)) {
			return new ItemStack(unlocked ? Items.BLAZE_ROD : Items.COAL_BLOCK);
		}
		if (!unlocked) {
			return new ItemStack(Items.COAL);
		}
		return new ItemStack(perkMaxed(key, level) ? Items.DIAMOND : Items.EMERALD);
	}

	private static String perkDesc(String id) {
		return switch (id == null ? "" : id) {
			case "mining_speed" -> "Grants Mining Speed.";
			case "mining_fortune" -> "Grants Mining Fortune.";
			case "titanium_insanium" -> "Chance for Mithril to drop Titanium.";
			case "mining_speed_boost" -> "Pickaxe Ability: temporary Mining Speed.";
			case "precision_mining" -> "Highlights the block you are looking at.";
			case "pickaxe_toss" -> "Pickaxe Ability: throw your pickaxe.";
			case "random_event" -> "Chance to trigger a special mining event.";
			case "efficient_miner" -> "Grants Mining Spread.";
			case "forge_time" -> "Reduces the time items take to forge.";
			case "daily_effect" -> "Sky Mall perk changes every SkyBlock day.";
			case "old_school" -> "Grants Ore Fortune.";
			case "professional" -> "Grants Mining Speed.";
			case "mole" -> "Grants Mining Spread.";
			case "fortunate" -> "Grants Gemstone Fortune.";
			case "mining_experience" -> "Grants Mining Wisdom.";
			case "front_loaded" -> "First ores mined give more Powder and Fortune.";
			case "daily_grind" -> "Daily commissions grant extra Mithril Powder.";
			case "special_0" -> "Unlocks extra tokens, forge slots, and powder.";
			case "daily_powder" -> "Gives Mithril Powder every SkyBlock day.";
			case "anomalous_desire" -> "Pickaxe Ability: extra Powder and loot.";
			case "blockhead" -> "Grants Block Fortune.";
			case "subterranean_fisher" -> "Grants Fishing Fortune in the Glacite Tunnels.";
			case "keep_it_cool" -> "Grants Heat Resistance.";
			case "lonesome_miner" -> "Grants combat stats while in mining islands.";
			case "great_explorer" -> "More treasure chests in the Crystal Hollows.";
			case "maniac_miner" -> "Pickaxe Ability: extra Mining Speed and Fortune.";
			case "powder_buff" -> "Gain more Powder from ores.";
			case "mining_speed_2" -> "Grants more Mining Speed.";
			case "mining_fortune_2" -> "Grants more Mining Fortune.";
			case "miners_blessing" -> "Grants Magic Find while mining.";
			case "no_stone_unturned" -> "Chance to find treasure in the Glacite Mineshafts.";
			case "strong_arm" -> "Grants Mining Speed on Dwarven Metals.";
			case "steady_hand" -> "Grants Gemstone Spread.";
			case "warm_hearted" -> "Grants Cold Resistance.";
			case "surveyor" -> "Increases Mineshaft chance.";
			case "mineshaft_mayhem" -> "Bonus effect when you enter a Mineshaft.";
			case "metal_head" -> "Grants Dwarven Metal Fortune.";
			case "rags_to_riches" -> "Grants Mining Fortune in Mineshafts.";
			case "eager_adventurer" -> "Grants Mining Speed in Mineshafts.";
			case "gemstone_infusion" -> "Pickaxe Ability: stronger gemstone slots.";
			case "crystalline" -> "More Gemstone Crystal Mineshafts.";
			case "gifts_from_the_departed" -> "Extra loot from Frozen Corpses.";
			case "hungry_for_more", "dead_mans_chest" -> "More treasure from Frozen Corpses and chests.";
			case "mining_master" -> "Grants Pristine.";
			case "vanguard_seeker" -> "More Vanguard Corpse Mineshafts.";
			case "sheer_force" -> "Pickaxe Ability: extra Mining Spread.";
			default -> "";
		};
	}

	private static ItemStack collectionTypeIcon(String type) {
		return switch (type == null ? "" : type) {
			case "FARMING" -> new ItemStack(Items.WHEAT);
			case "MINING" -> new ItemStack(Items.DIAMOND_PICKAXE);
			case "COMBAT" -> new ItemStack(Items.DIAMOND_SWORD);
			case "FORAGING" -> new ItemStack(Items.OAK_SAPLING);
			case "FISHING" -> new ItemStack(Items.FISHING_ROD);
			case "RIFT" -> new ItemStack(Items.ENDER_EYE);
			default -> new ItemStack(Items.CHEST);
		};
	}

	private static String collectionTypeName(String type) {
		return switch (type == null ? "" : type) {
			case "FARMING" -> "Farming";
			case "MINING" -> "Mining";
			case "COMBAT" -> "Combat";
			case "FORAGING" -> "Foraging";
			case "FISHING" -> "Fishing";
			case "RIFT" -> "Rift";
			default -> "Other";
		};
	}

	private static ItemStack collectionIcon(String id) {
		if (id == null || id.isBlank()) {
			return new ItemStack(Items.PAPER);
		}
		String raw = id.trim();
		ItemIds.Preview preview = raw.contains(":") ? ItemIds.resolve(raw) : ItemIds.resolve("sb:" + raw);
		ItemStack stack = preview.stack();
		if (stack != null && !stack.isEmpty()) {
			return stack;
		}
		return new ItemStack(Items.PAPER);
	}

	private static boolean ironman(ProfileViewer.Profile profile) {
		return profile != null && "ironman".equalsIgnoreCase(profile.gameMode());
	}

	private static Component nametag(ProfileViewer.Snapshot snap, ProfileViewer.Profile profile) {
		String legacy = legacyNametag(snap, profile);
		NoammCosmetics.Look noamm = snap == null ? null : NoammCosmetics.get(snap.uuid());
		int at = noamm == null || noamm.name() == null || snap.name() == null || snap.name().isBlank() ? -1 : legacy.lastIndexOf(snap.name());
		if (at < 0) {
			return NickHider.parseLegacy(legacy);
		}
		return Component.empty()
			.append(NickHider.parseLegacy(legacy.substring(0, at)))
			.append(noamm.name())
			.append(NickHider.parseLegacy(legacy.substring(at + snap.name().length())));
	}

	private static String legacyNametag(ProfileViewer.Snapshot snap, ProfileViewer.Profile profile) {
		if (snap != null && snap.taggedName() != null && !snap.taggedName().isBlank()) {
			return snap.taggedName();
		}
		String name = snap != null && snap.name() != null && !snap.name().isBlank() ? snap.name() : "?";
		int level = profile == null ? 0 : profile.skyblockLevel();
		if (level <= 0) {
			return name;
		}
		return "§8[" + dev.stray.client.profile.ProfileViewer.levelColor(level) + level + "§8] §7" + name;
	}

	private static ItemStack sky(String id) {
		ItemStack stack = ItemIds.resolve("sb:" + id).stack();
		if (stack != null && !stack.isEmpty()) {
			return stack;
		}
		return new ItemStack(Items.PAPER);
	}

	private static ItemStack floorIcon(String name, boolean master) {
		String floor = name == null ? "" : name.trim().toUpperCase(Locale.ROOT);
		if (floor.equals("E") || floor.equals("ENTRANCE")) {
			return new ItemStack(Items.OAK_DOOR);
		}
		String boss = switch (floor) {
			case "F1", "M1" -> "BONZO";
			case "F2", "M2" -> "SCARF";
			case "F3", "M3" -> "PROFESSOR";
			case "F4", "M4" -> "THORN";
			case "F5", "M5" -> "LIVID";
			case "F6", "M6" -> "SADAN";
			case "F7", "M7" -> "NECRON";
			default -> "";
		};
		if (boss.isEmpty()) {
			return sky("DUNGEON_STONE");
		}
		return sky((master || floor.startsWith("M") ? "DIAMOND_" : "GOLD_") + boss + "_HEAD");
	}

	private static ItemStack petIcon(ProfileViewer.Pet pet) {
		String type = petType(pet);
		if (pet != null && pet.skin() != null && !pet.skin().isBlank()) {
			String skinId = "PET_SKIN_" + pet.skin().trim().toUpperCase(Locale.ROOT);
			ResolvableProfile moving = CustomItems.animatedSkin(skinId);
			if (moving != null) {
				ItemStack head = new ItemStack(Items.PLAYER_HEAD);
				head.set(DataComponents.PROFILE, moving);
				return head;
			}
			SkyblockItems.Entry skin = SkyblockItems.get(skinId);
			if (skin != null && skin.skinHash() != null && !skin.skinHash().isBlank()) {
				return ItemIds.skull(skinId, skin.skinHash());
			}
		}
		String loreId = petLoreId(pet);
		SkyblockLore.request(loreId);
		if (!loreId.endsWith(";4")) {
			SkyblockLore.request(type + ";4");
		}
		String hash = SkyblockLore.skin(loreId);
		if (hash.isBlank()) {
			hash = SkyblockLore.skin(type + ";4");
		}
		if (hash.isBlank()) {
			SkyblockItems.Entry entry = SkyblockItems.get(loreId);
			if (entry == null) {
				entry = SkyblockItems.get(type);
			}
			if (entry != null && entry.skinHash() != null) {
				hash = entry.skinHash();
			}
		}
		if (hash.isBlank()) {
			hash = PET_HEADS.get(type);
		}
		if (hash != null && hash.length() >= 32) {
			return ItemIds.skull(type, hash);
		}
		return new ItemStack(Items.PAPER);
	}

	private static String petLoreId(ProfileViewer.Pet pet) {
		return petType(pet) + ";" + Utils.petTierIndex(pet == null ? "" : pet.tier());
	}

	private static String petType(ProfileViewer.Pet pet) {
		String type = pet == null || pet.type() == null ? "" : pet.type().trim().toUpperCase(Locale.ROOT).replace(' ', '_');
		if (type.isBlank() && pet != null && pet.name() != null) {
			type = pet.name().trim().toUpperCase(Locale.ROOT).replace(' ', '_');
		}
		return switch (type) {
			case "CAT" -> "OCELOT";
			case "DRAGON" -> "ENDER_DRAGON";
			case "IRON_GOLEM" -> "GOLEM";
			case "YETI" -> "BABY_YETI";
			case "WISP" -> "DROPLET_WISP";
			case "MONTEZUMA" -> "FRACTURED_MONTEZUMA_SOUL";
			case "T_REX", "TREX", "T-REX" -> "TYRANNOSAURUS";
			case "COW", "MOOSHROOM" -> "MOOSHROOM_COW";
			case "DOG" -> "WOLF";
			default -> type;
		};
	}

	private static ItemStack petStack(ProfileViewer.Pet pet) {
		ItemStack stack = petIcon(pet);
		if (stack.isEmpty()) {
			return stack;
		}
		int tier = Utils.petTierIndex(pet.tier());
		String loreId = pet.type() == null ? "" : pet.type().trim().toUpperCase(Locale.ROOT) + ";" + tier;
		SkyblockPetLore.request();
		SkyblockLore.Snapshot snapshot = null;
		if (!loreId.equals(";0") && !loreId.startsWith(";")) {
			SkyblockLore.request(loreId);
			snapshot = SkyblockLore.snapshot(loreId);
		}
		SkyblockPetLore.tooltip(
			pet.type(),
			pet.tier(),
			pet.level(),
			pet.name(),
			pet.held(),
			pet.candy(),
			pet.active(),
			snapshot
		).apply(stack);
		return stack;
	}

	private static final Map<String, String> PET_HEADS = petHeads();

	/** The skin of a pet's head by its type, or null. */
	public static String petHead(String type) {
		return PET_HEADS.get(type);
	}

	private static Map<String, String> petHeads() {
		Map<String, String> heads = new HashMap<>();
		heads.put("ARMADILLO", "c1eb6df4736ae24dd12a3d00f91e6e3aa7ade6bbefb0978afef2f0f92461018f");
		heads.put("BAT", "382fc3f71b41769376a9e92fe3adbaac3772b999b219c9d6b4680ba9983e527");
		heads.put("BLAZE", "b78ef2e4cf2c41a2d14bfde9caff10219f5b1bf5b35a49eb51c6467882cb5f0");
		heads.put("CHICKEN", "7f37d524c3eed171ce149887ea1dee4ed399904727d521865688ece3bac75e");
		heads.put("HORSE", "36fcd3ec3bc84bafb4123ea479471f9d2f42d8fb9c5f11cf5f4e0d93226");
		heads.put("JERRY", "822d8e751c8f2fd4c8942c44bdb2f5ca4d8ae8e575ed3eb34c18a86e93b");
		heads.put("OCELOT", "5657cd5c2989ff97570fec4ddcdc6926a68a3393250c1be1f0b114a1db1");
		heads.put("PIGMAN", "63d9cb6513f2072e5d4e426d70a5557bc398554c880d4e7b7ec8ef4945eb02f2");
		heads.put("RABBIT", "117bffc1972acd7f3b4a8f43b5b6c7534695b8fd62677e0306b2831574b");
		heads.put("SHEEP", "64e22a46047d272e89a1cfa13e9734b7e12827e235c2012c1a95962874da0");
		heads.put("SILVERFISH", "da91dab8391af5fda54acd2c0b18fbd819b865e1a8f1d623813fa761e924540");
		heads.put("WITHER_SKELETON", "f5ec964645a8efac76be2f160d7c9956362f32b6517390c59c3085034f050cff");
		heads.put("SKELETON_HORSE", "47effce35132c86ff72bcae77dfbb1d22587e94df3cbc2570ed17cf8973a");
		heads.put("WOLF", "dc3dd984bb659849bd52994046964c22725f717e986b12d548fd169367d494");
		heads.put("ENDERMAN", "6eab75eaa5c9f2c43a0d23cfdce35f4df632e9815001850377385f7b2f039ce1");
		heads.put("PHOENIX", "23aaf7b1a778949696cb99d4f04ad1aa518ceee256c72e5ed65bfa5c2d88d9e");
		heads.put("MAGMA_CUBE", "38957d5023c937c4c41aa2412d43410bda23cf79a9f6ab36b76fef2d7c429");
		heads.put("FLYING_FISH", "40cd71fbbbbb66c7baf7881f415c64fa84f6504958a57ccdb8589252647ea");
		heads.put("BLUE_WHALE", "dab779bbccc849f88273d844e8ca2f3a67a1699cb216c0a11b44326ce2cc20");
		heads.put("TIGER", "fc42638744922b5fcf62cd9bf27eeab91b2e72d6c70e86cc5aa3883993e9d84");
		heads.put("LION", "38ff473bd52b4db2c06f1ac87fe1367bce7574fac330ffac7956229f82efba1");
		heads.put("PARROT", "5df4b3401a4d06ad66ac8b5c4d189618ae617f9c143071c8ac39a563cf4e4208");
		heads.put("SNOWMAN", "11136616d8c4a87a54ce78a97b551610c2b2c8f6d410bc38b858f974b113b208");
		heads.put("TURTLE", "212b58c841b394863dbcc54de1c2ad2648af8f03e648988c1f9cef0bc20ee23c");
		heads.put("BEE", "7e941987e825a24ea7baafab9819344b6c247c75c54a691987cd296bc163c263");
		heads.put("ENDER_DRAGON", "aec3ff563290b13ff3bcc36898af7eaa988b6cc18dc254147f58374afe9b21b9");
		heads.put("GUARDIAN", "221025434045bda7025b3e514b316a4b770c6faa4ba9adb4be3809526db77f9d");
		heads.put("SQUID", "01433be242366af126da434b8735df1eb5b3cb2cede39145974e9c483607bac");
		heads.put("GIRAFFE", "176b4e390f2ecdb8a78dc611789ca0af1e7e09229319c3a7aa8209b63b9");
		heads.put("ELEPHANT", "7071a76f669db5ed6d32b48bb2dba55d5317d7f45225cb3267ec435cfa514");
		heads.put("MONKEY", "13cf8db84807c471d7c6922302261ac1b5a179f96d1191156ecf3e1b1d3ca");
		heads.put("SPIDER", "cd541541daaff50896cd258bdbdd4cf80c3ba816735726078bfe393927e57f1");
		heads.put("ENDERMITE", "5a1a0831aa03afb4212adcbb24e5dfaa7f476a1173fce259ef75a85855");
		heads.put("GHOUL", "87934565bf522f6f4726cdfe127137be11d37c310db34d8c70253392b5ff5b");
		heads.put("JELLYFISH", "913f086ccb56323f238ba3489ff2a1a34c0fdceeafc483acff0e5488cfd6c2f1");
		heads.put("PIG", "621668ef7cb79dd9c22ce3d1f3f4cb6e2559893b6df4a469514e667c16aa4");
		heads.put("ROCK", "cb2b5d48e57577563aca31735519cb622219bc058b1f34648b67b8e71bc0fa");
		heads.put("SKELETON", "fca445749251bdd898fb83f667844e38a1dff79a1529f79a42447a0599310ea4");
		heads.put("ZOMBIE", "56fc854bb84cf4b7697297973e02b79bc10698460b51a639c60e5e417734e11");
		heads.put("DOLPHIN", "cefe7d803a45aa2af1993df2544a28df849a762663719bfefc58bf389ab7f5");
		heads.put("BABY_YETI", "ab126814fc3fa846dad934c349628a7a1de5b415021a03ef4211d62514d5");
		heads.put("MEGALODON", "a94ae433b301c7fb7c68cba625b0bd36b0b14190f20e34a7c8ee0d9de06d53b9");
		heads.put("GOLEM", "89091d79ea0f59ef7ef94d7bba6e5f17f2f7d4572c44f90f76c4819a714");
		heads.put("HOUND", "b7c8bef6beb77e29af8627ecdc38d86aa2fea7ccd163dc73c00f9f258f9a1457");
		heads.put("TARANTULA", "8300986ed0a04ea79904f6ae53f49ed3a0ff5b1df62bba622ecbd3777f156df8");
		heads.put("BLACK_CAT", "e4b45cbaa19fe3d68c856cd3846c03b5f59de81a480eec921ab4fa3cd81317");
		heads.put("SPIRIT", "8d9ccc670677d0cebaad4058d6aaf9acfab09abea5d86379a059902f2fe22655");
		heads.put("GRIFFIN", "4c27e3cb52a64968e60c861ef1ab84e0a0cb5f07be103ac78da67761731f00c8");
		heads.put("MITHRIL_GOLEM", "c1b2dfe8ed5dffc5b1687bc1c249c39de2d8a6c3d90305c95f6d1a1a330a0b1");
		heads.put("GRANDMA_WOLF", "4e794274c1bb197ad306540286a7aa952974f5661bccf2b725424f6ed79c7884");
		heads.put("RAT", "a8abb471db0ab78703011979dc8b40798a941f3a4dec3ec61cbeec2af8cffe8");
		heads.put("BAL", "c469ba2047122e0a2de3c7437ad3dd5d31f1ac2d27abde9f8841e1d92a8c5b75");
		heads.put("SCATHA", "df03ad96092f3f789902436709cdf69de6b727c121b3c2daef9ffa1ccaed186c");
		heads.put("GOLDEN_DRAGON", "2e9f9b1fc014166cb46a093e5349b2bf6edd201b680d62e48dbf3af9b0459116");
		heads.put("AMMONITE", "a074a7bd976fe6aba1624161793be547d54c835cf422243a851ba09d1e650553");
		heads.put("BINGO", "d4cd9c707c7092d4759fe2b2b6a713215b6e39919ec4e7afb1ae2b6f8576674c");
		heads.put("MOOSHROOM_COW", "2b52841f2fd589e0bc84cbabf9e1c27cb70cac98f8d6b3dd065e55a4dcb70d77");
		heads.put("SNAIL", "50a9933a3b10489d38f6950c4e628bfcf9f7a27f8d84666f04f14d5374252972");
		heads.put("KUUDRA", "1f0239fb498e5907ede12ab32629ee95f0064574a9ffdff9fc3a1c8e2ec17587");
		heads.put("DROPLET_WISP", "b412e70375ec99ee38ae94b30e9b10752d459662b54794dfe66fe6a183c672d3");
		heads.put("FROST_WISP", "1d8ad9936d758c5ea30b0b7cc7c67c2bfcea829ecf2425c0b50fc92a26ae23d0");
		heads.put("GLACIAL_WISP", "3e2018feebe1a99177b3cb196d4e44521268b4b3eb56e6419cb0253cdbf0456c");
		heads.put("SUBZERO_WISP", "7a0eb37e58c942eca4d33ab44e26eb1910c783788510b0a53b6f4d18881e237e");
		heads.put("REINDEER", "a2df65c6fd19a58bee38252192ac7ce2cf1dc8632c3547a9228b6b697240d098");
		heads.put("RIFT_FERRET", "b6b11399448260185da1d17e54c984515faab6d8585f00972451ec2b43d46f94");
		heads.put("FRACTURED_MONTEZUMA_SOUL", "df656c06e8a5cb4692564ee21748bddec9d785d1834284aaa1439601bba47d6b");
		heads.put("EERIE", "c3af70c6ff76ba48f24ee8a2063a5b50bbfabf409f4795248a292f8289f47c98");
		heads.put("SLUG", "7a79d0fd677b54530961117ef84adc206e2cc5045c1344d61d776bf8ac2fe1ba");
		heads.put("OWL", "da3216da54e7368fb40b721239ad95e07ef4f97d93f1c42ff319bab9a53882af");
		heads.put("TYRANNOSAURUS", "93f28ec96df59c67e9d2fc2e7e3d055fa31646e4111add9fe26a692801964126");
		heads.put("SPINOSAURUS", "d3c9d479471a2f13f22548315159591720992e70c920fef83a901b7186720e3c");
		heads.put("GOBLIN", "7309d8dc35a638a04b915a3b15a1452ceeae0d7ea42bcdadb21b03046987515c");
		heads.put("ANKYLOSAURUS", "c1aa836b9096c417903299a6c5ab41738c19648ac439fed4bcbe6c32605338dc");
		heads.put("PENGUIN", "37534e97f36e5a8335928e171ec99608bee7fb16e260afb301025b3b17eeefc4");
		heads.put("MAMMOTH", "6b10715732cd1fd49fa1b6187947c307dd4687105cf033840607f9d6234743ad");
		heads.put("MOLE", "727baaafc09978d4bda73e16afdde85ec13b0f95ad989524c5fcaa717cf06b4a");
		heads.put("GLACITE_GOLEM", "af132a6593876d3c377d503fd66eca3fb938743251f7b16a9870c60b7388c8a3");
		heads.put("COPPER_GOLEM", "3640c1e03b1af816151f27cfd5334414b0cbd2ffead48f3dc03bc177e18948f2");
		heads.put("CROW", "c31e7e1c614639bbc95a0d81ff7e5f7f606d9b33115cf2bf2a40cdcbbb531324");
		heads.put("FROG", "45852a95928897746012988fbd5dbaa1b70b7a5fb65157016f4ff3f245374c08");
		heads.put("HEDGEHOG", "5f5e835c116e8e200e2e06aa593cab8f1a9f8c40e7f005a9c76f12e24f4c6370");
		heads.put("HERMIT_CRAB", "26629dfa3fdfef04054024e0156d5e19da5401b1911f59b4bd3982685fe54c2c");
		heads.put("JADE_DRAGON", "4099589796de185787ab92c3066d0d0af832ffad7153a42bb2e2d23598e7ea60");
		heads.put("MOSQUITO", "52a9fe05bc663efcd12e56a3ccc5ec035bf577b78708548b6f4ffcf1d30eccfe");
		heads.put("ORCHID_MANTIS", "36903a9520564c22bc66b05d2161b23e54ff961284e63e684065ae0781c9cd97");
		heads.put("PRECURSOR_DRONE", "51aae288ab9d5354fda4e395a36421bd261a9b6213dbb786d7ab39465e479ce9");
		heads.put("ROSE_DRAGON", "9b7c3de075a2bb238ef51431206b10d586cb2a5b1cc41fe851cc5f0b02d357c7");
		heads.put("SEAL", "3a7728bbf6f53f6c1e3b121778e2c2175f6c27032dbd9a5fb3a0d8747e104f67");
		heads.put("SLOTH", "5468537e1e99040b760c83e53096c86870cdcd9285d53300761d0e36ff9e192f");
		heads.put("WITCH", "baf818b04d6ae98a69ad8d9463d8d0379921d3eb79222e1c6272f65372d80775");
		return Map.copyOf(heads);
	}

	private static int tierColor(String tier) {
		return switch (tier == null ? "" : tier.toLowerCase(Locale.ROOT)) {
			case "uncommon" -> 0xFF55FF55;
			case "rare" -> 0xFF8494FF;
			case "epic" -> 0xFFC678FF;
			case "legendary" -> GOLD;
			case "mythic" -> 0xFFFF55FF;
			default -> StageUi.TEXT;
		};
	}

	private static String clock(int ms) {
		if (ms <= 0) {
			return "—";
		}
		int total = ms / 1000;
		int minutes = total / 60;
		int seconds = total % 60;
		return minutes + ":" + (seconds < 10 ? "0" + seconds : String.valueOf(seconds));
	}

	private static String skyblockLevel(ProfileViewer.Profile profile) {
		int level = profile.skyblockLevel();
		int progress = Math.max(0, Math.min(99, Math.round(profile.skyblockProgress() * 100f)));
		if (progress <= 0) {
			return String.valueOf(level);
		}
		return level + "." + (progress < 10 ? "0" + progress : String.valueOf(progress));
	}

	private static String date(long raw) {
		long ms = normalizeTime(raw);
		if (ms <= 0L) {
			return "—";
		}
		return new SimpleDateFormat("yyyy.MM.dd").format(new Date(ms));
	}

	private static String datetime(long raw) {
		long ms = normalizeTime(raw);
		if (ms <= 0L) {
			return "";
		}
		return new SimpleDateFormat("yyyy.MM.dd HH:mm").format(new Date(ms));
	}

	private static long normalizeTime(long raw) {
		if (raw <= 0L) {
			return 0L;
		}
		return raw < 10_000_000_000L ? raw * 1000L : raw;
	}

	private static String compact(double value) {
		double n = Math.abs(value);
		String sign = value < 0 ? "-" : "";
		if (n >= 1_000_000_000d) {
			return sign + trim(n / 1_000_000_000d) + "b";
		}
		if (n >= 1_000_000d) {
			return sign + trim(n / 1_000_000d) + "m";
		}
		if (n >= 1_000d) {
			return sign + trim(n / 1_000d) + "k";
		}
		if (n == Math.rint(n)) {
			return sign + String.valueOf((long) n);
		}
		return sign + trim(n);
	}

	private static String prettyCoins(double value) {
		return String.format(Locale.ROOT, "%,.0f coins", value);
	}

	private static String prettyNumber(long value) {
		return String.format(Locale.ROOT, "%,d", value);
	}

	private static String trim(double value) {
		return String.format(Locale.ROOT, value >= 10 ? "%.0f" : "%.1f", value);
	}

	private static String shortPage(String name, int index) {
		if (name == null || name.isBlank()) {
			return String.valueOf(index + 1);
		}
		String digits = name.replaceAll("\\D+", "");
		return digits.isBlank() ? String.valueOf(index + 1) : digits;
	}

	private static String clip(Font font, String text, float max) {
		if (inkWidth(font, text) <= max) {
			return text;
		}
		String trimmed = text;
		while (trimmed.length() > 1 && inkWidth(font, trimmed + "..") > max) {
			trimmed = trimmed.substring(0, trimmed.length() - 1);
		}
		return trimmed + "..";
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubled) {
		double lx = localX(event.x());
		double ly = localY(event.y());
		queryFocused = false;
		calcFocus = null;
		TextKeys.clear();
		for (int i = hits.size() - 1; i >= 0; i--) {
			Hit hit = hits.get(i);
			if (hit.contains(lx, ly)) {
				hit.click.run();
				return true;
			}
		}
		return true;
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
		if (rotating) {
			yaw -= (float) dx / viewScale * 1.4f;
			return true;
		}
		return super.mouseDragged(event, dx, dy);
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent event) {
		rotating = false;
		return super.mouseReleased(event);
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
		if (scrollY != 0) {
			listScroll = Math.max(0f, listScroll - (float) scrollY * 22f);
			return true;
		}
		return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (calcFocus != null) {
			if (TextKeys.key(event, calcFocus)) {
				return true;
			}
			if (event.key() == InputConstants.KEY_TAB) {
				calcFocus = calcFocus == calcCataField ? calcLevelField : calcFocus == calcLevelField ? calcEventField : calcCataField;
				TextKeys.select(calcFocus);
			} else if (event.isEscape() || event.key() == InputConstants.KEY_RETURN || event.key() == InputConstants.KEY_NUMPADENTER) {
				calcFocus = null;
				TextKeys.clear();
			}
			return true;
		}
		if (queryFocused && TextKeys.key(event, queryField)) {
			return true;
		}
		if (queryFocused && (event.key() == InputConstants.KEY_RETURN || event.key() == InputConstants.KEY_NUMPADENTER)) {
			queryFocused = false;
			load();
			return true;
		}
		if (queryFocused) {
			// Typing a name: no key does anything else (E, the profile key and other binds
			// don't close the viewer). Escape leaves the field instead of closing.
			if (event.isEscape()) {
				queryFocused = false;
				TextKeys.clear();
			}
			return true;
		}
		if (event.isEscape() && profileList) {
			profileList = false;
			return true;
		}
		if (event.isEscape() || (minecraft != null && minecraft.options.keyInventory.matches(event)) || StrayClient.profileKey(event)) {
			onClose();
			return true;
		}
		return super.keyPressed(event);
	}

	@Override
	public boolean charTyped(CharacterEvent event) {
		if (calcFocus != null) {
			if (event.isAllowedChatCharacter()) {
				TextKeys.type(event.codepointAsString(), calcFocus);
			}
			return true;
		}
		if (queryFocused && event.isAllowedChatCharacter()) {
			TextKeys.type(event.codepointAsString(), queryField);
			return true;
		}
		return super.charTyped(event);
	}

	private final TextKeys.Field queryField = new TextKeys.Field("profile-query", () -> query, v -> query = v, 16, raw -> TextKeys.singleLine(raw).trim());

	private record Hit(float x, float y, float w, float h, Runnable click) {
		boolean contains(double mx, double my) {
			return mx >= x && mx <= x + w && my >= y && my <= y + h;
		}
	}

	@FunctionalInterface
	private interface RowDraw {
		void draw(int index, float x, float y, float w);
	}
}
