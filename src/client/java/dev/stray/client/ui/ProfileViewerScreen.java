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
import dev.stray.client.item.custom.CustomItems;
import dev.stray.client.mining.PowderProgress;
import dev.stray.client.profile.AttributeShards;
import dev.stray.client.profile.AttributeShards.Row;
import dev.stray.client.profile.AttributeShards.Shard;
import dev.stray.client.profile.DungeonShards;
import dev.stray.client.profile.DungeonXp;
import dev.stray.client.profile.GardenFishing;
import dev.stray.client.profile.KuudraData;
import dev.stray.client.profile.ProfileViewer;
import dev.stray.client.profile.ProfileViewer.Bag;
import dev.stray.client.profile.ProfileViewer.Collection;
import dev.stray.client.profile.ProfileViewer.Crop;
import dev.stray.client.profile.ProfileViewer.Dungeon;
import dev.stray.client.profile.ProfileViewer.Extras;
import dev.stray.client.profile.ProfileViewer.Floor;
import dev.stray.client.profile.ProfileViewer.Loadout;
import dev.stray.client.profile.ProfileViewer.Look;
import dev.stray.client.profile.ProfileViewer.Mining;
import dev.stray.client.profile.ProfileViewer.Pet;
import dev.stray.client.profile.ProfileViewer.Profile;
import dev.stray.client.profile.ProfileViewer.Skill;
import dev.stray.client.profile.ProfileViewer.Slayer;
import dev.stray.client.profile.ProfileViewer.SlotItem;
import dev.stray.client.profile.ProfileViewer.Snapshot;
import dev.stray.client.profile.ProfileViewer.Status;
import dev.stray.client.render.GuiDraw;
import dev.stray.client.render.NametagRenderer;
import dev.stray.client.render.PlayerPreview;
import dev.stray.client.render.TextMetrics;
import dev.stray.client.render.TooltipStyle;
import dev.stray.client.util.Utils;
import dev.stray.client.value.ItemValue;
import dev.stray.client.visual.NickHider;
import dev.stray.client.visual.NoammCosmetics;
import dev.stray.client.visual.ShopCape;
import dev.stray.client.visual.ShopSkin;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.PlayerSkin;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.DyedItemColor;
import net.minecraft.world.item.component.ResolvableProfile;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Date;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import static dev.stray.client.render.GuiDraw.middle;
import static dev.stray.client.ui.StageUi.CONTROL_R;
import static dev.stray.client.ui.StageUi.MUTED;
import static dev.stray.client.ui.StageUi.TEXT;

/**
 * Stray Skyblock profile viewer. Tabs and chrome are ours; the numbers come
 * from the public Hypixel profile host.
 */
public class ProfileViewerScreen extends Screen {
	/** The accent, refreshed each frame. */
	private static int ACC = SignatureLook.accent();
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
	/** The bosses of floor 1 to 7. */
	private static final String[] FLOOR_BOSSES = {"BONZO", "SCARF", "PROFESSOR", "THORN", "LIVID", "SADAN", "NECRON"};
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
	private static final EnumMap<Tab, Float> SAVED_SCROLL = new EnumMap<>(Tab.class);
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
	/** Where the current frame draws, and the mouse in the viewer's own units. */
	private GuiGraphicsExtractor graphics;
	private int pointerX;
	private int pointerY;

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
		AttributeShards.prefetch();
		placed = false;
		appear = 0f;
		closing = false;
		tabAnim = 1f;
		railY = Float.NaN;
		if (ProfileViewer.status() == Status.IDLE || !query.isBlank() && !query.equalsIgnoreCase(ProfileViewer.query())) {
			load();
		} else if (query.isBlank()) {
			query = ProfileViewer.query();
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
		this.graphics = graphics;
		layout();

		GuiDraw.fill(graphics, 0, 0, width, height, Anim.fade(0x8C000000, appear));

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
		pointerX = localMx;
		pointerY = localMy;

		graphics.pose().pushMatrix();
		graphics.pose().translate(cx, cy + lift);
		graphics.pose().scale(scale, scale);
		graphics.pose().translate(-cx, -cy);
		GuiDraw.exactUnits = viewScale;
		try {

		window();
		hit(windowX, windowY, windowW, windowH, () -> { });

		drawHeader();
		drawRail();
		float t = Utils.easeOutCubic(tabAnim);
		float slide = (1f - t) * 8f;
		graphics.pose().pushMatrix();
		graphics.pose().translate(0f, slide);
		// Under the open profile list nothing is hovered.
		pointerX = profileList ? -9999 : localMx;
		pointerY = Math.round(localMy - slide);
		drawBody();
		pointerX = localMx;
		pointerY = localMy;
		graphics.pose().popMatrix();
		if (t < 0.999f) {
			// Fades the new tab in by covering it with the window colour.
			GuiDraw.fill(graphics, windowX + RAIL + 1, windowY + TOP + 1, windowW - RAIL - 2, windowH - TOP - 3, StageUi.fade(SignatureLook.BG, (1f - t) * 0.92f));
		}
		if (profileList) {
			drawProfileList();
		}
		if (ease < 0.999f) {
			roundedFine(windowX, windowY, windowW, windowH, StageUi.R, StageUi.fade(SignatureLook.BG, (1f - ease) * 0.95f));
		}
		} finally {
			GuiDraw.exactUnits = 0f;
		}
		savedTab = tab;
		SAVED_SCROLL.put(tab, listScroll);
		savedPane = paneName;
		savedPage = itemPage;

		graphics.pose().popMatrix();

		if (!hoverStack.isEmpty()) {
			graphics.setTooltipForNextFrame(font, hoverStack, mouseX, mouseY);
		} else if (!tooltip.isBlank()) {
			drawTooltip(tooltip.split("\n"), mouseX, mouseY);
		}
	}

	/** A text tooltip in the menu's look and at the viewer's size: the first line is the title. */
	private void drawTooltip(String[] lines, int mouseX, int mouseY) {
		int w = 0;
		for (String line : lines) {
			w = Math.max(w, inkWidth(line));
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
			TooltipStyle.stray(graphics, 0, 0, w, h, lines.length > 1 ? rowH : 0);
			float ty = 0f;
			for (int i = 0; i < lines.length; i++) {
				ink(lines[i], 0, ty, i == 0 ? TEXT : SignatureLook.SOFT);
				ty += rowH + (i == 0 ? title : 0f);
			}
		} finally {
			GuiDraw.exactUnits = 0f;
			graphics.pose().popMatrix();
		}
	}

	private boolean hovered(float x, float y, float w, float h) {
		return GuiDraw.hovered(pointerX, pointerY, x, y, w, h);
	}

	private void hit(float x, float y, float w, float h, Runnable click) {
		hits.add(new Hit(x, y, w, h, click));
	}

	private void roundedFine(float x, float y, float w, float h, float r, int color) {
		GuiDraw.roundedFine(graphics, x, y, w, h, r, color);
	}

	/** What a tab says instead of its content. */
	private void message(String text, float x, float y) {
		ink(text, x + 12, y + 14, MUTED);
	}

	/** A menu icon in the middle of a row. */
	private void glyph(String glyph, float x, float y, float h, int color) {
		GuiDraw.icon(graphics, font, glyph, x, middle(y, h) - 1, color);
	}

	private void small(String text, float x, float y, int color) {
		GuiDraw.small(graphics, font, text, x, y, color);
	}

	/** Small text that ends at {@code right}. */
	private void smallRight(String text, float right, float y, int color) {
		small(text, right - smallWidth(text), y, color);
	}

	private int smallWidth(String text) {
		return GuiDraw.smallWidth(font, text);
	}

	/** {@link #ink} that ends at {@code right}. */
	private void inkRight(String text, float right, float y, int color) {
		ink(text, right - inkWidth(text), y, color);
	}

	/** {@link #ink} centered in a width. */
	private void inkCentered(String text, float x, float w, float y, int color) {
		ink(text, x + (w - inkWidth(text)) * 0.5f, y, color);
	}

	/** {@link #ink} centered on a point. */
	private void inkAround(String text, float center, float y, int color) {
		ink(text, center - inkWidth(text) * 0.5f, y, color);
	}

	private void big(String text, float x, float y) {
		graphics.pose().pushMatrix();
		graphics.pose().translate(x, y);
		graphics.pose().scale(1.5f, 1.5f);
		ink(text, 0, 0, TEXT);
		graphics.pose().popMatrix();
	}

	/** Keeps the scroll between 0 and what doesn't fit. */
	private void limitScroll(float overflow) {
		listScroll = Mth.clamp(listScroll, 0f, Math.max(0f, overflow));
	}

	private void window() {
		float r = SignatureLook.WINDOW_R;
		ShadowLook.shadow(graphics, windowX, windowY, windowW, windowH, r, 18, Math.round(0x90 * appear));
		SignatureLook.glassBackdrop(graphics, windowX, windowY, windowW, windowH, r, 1f);
		roundedFine(windowX, windowY, windowW, windowH, r, SignatureLook.glassFill(SignatureLook.BG));
		SignatureMenu.accentLine(graphics, windowX, windowY, windowW, TOP - ACCENT);
		GuiDraw.fillSmooth(graphics, windowX, windowY + TOP - GuiDraw.pixel(), windowW, GuiDraw.pixel(), SignatureLook.LINE);
		GuiDraw.fillSmooth(graphics, windowX + RAIL, windowY + TOP, GuiDraw.pixel(), windowH - TOP, SignatureLook.LINE);
		GuiDraw.hairline(graphics, windowX, windowY, windowW, windowH, r, SignatureLook.LINE);
	}

	/** "stray. / Profile / name", the profile dropdown, and on the right the search, reload and close. */
	private void drawHeader() {
		Snapshot snap = ProfileViewer.snapshot();
		float bar = windowY + ACCENT;
		float barH = TOP - ACCENT;
		float cy = bar + (barH - 18) * 0.5f;
		float textY = middle(bar, barH);

		float right = windowX + windowW - 8 - 18;
		headerButton(right, cy, MenuFont.CROSS, "Close", this::onClose);
		float reloadW = inkWidth("Reload") + 12;
		right -= reloadW + 2;
		chip(right, cy, reloadW, "Reload", this::load);
		float fieldW = Math.min(140f, windowW * 0.24f);
		right -= fieldW + 6;
		boolean over = hovered(right, cy, fieldW, 18);
		SignatureLook.field(graphics, right, cy, fieldW, 18, over, queryFocused);
		glyph(MenuFont.SEARCH, right + 6, cy, 18, MUTED);
		boolean selected = queryFocused && !query.isBlank() && TextKeys.isSelected(queryField.key());
		String shown = query.isBlank() ? "Search player" : queryFocused && !selected && (System.currentTimeMillis() / 500) % 2 == 0 ? TextKeys.withCaret(queryField, query) : query;
		String clipped = clip(shown, fieldW - 28);
		float queryY = middle(cy, 18);
		if (selected) {
			// Ctrl+A: the whole name is selected; the next key replaces or deletes it.
			GuiDraw.rounded(graphics, right + 19, queryY - 2, inkWidth(clipped) + 2, 12, 2f, Theme.withAlpha(ACC, 0x80));
		}
		ink(clipped, right + 20, queryY, query.isBlank() ? MUTED : TEXT);
		hit(right, cy, fieldW, 18, () -> queryFocused = true);

		float x = windowX + 12;
		float titleY = TextMetrics.centered(font, MenuFont.shadowTitle("H"), bar, barH);
		GuiDraw.title(graphics, font, "stray", x, titleY, SignatureLook.TEXT);
		x += GuiDraw.titleWidth(font, "stray");
		GuiDraw.title(graphics, font, ".", x, titleY, ACC);
		x += GuiDraw.titleWidth(font, ".") + 8;
		for (String part : new String[] {"/", "Profile", "/"}) {
			ink(part, x, textY, MUTED);
			x += inkWidth(part) + 5;
		}
		String name = clip(snap.name().isBlank() ? "SkyBlock" : snap.name(), Math.max(20f, right - x - 90));
		ink(name, x, textY, TEXT);
		x += inkWidth(name) + 8;

		listX = x;
		listW = 0f;
		if (snap.profiles().isEmpty()) {
			profileList = false;
			return;
		}
		Profile profile = snap.current();
		boolean mode = ironman(profile);
		String label = profileName(snap, snap.selected());
		listW = inkWidth(label) + 26 + (mode ? 13 : 0);
		if (x + listW > right - 4) {
			listW = 0f;
			return;
		}
		boolean hover = hovered(x, cy, listW, 18);
		SignatureLook.control(graphics, x, cy, listW, 18, hover, profileList);
		if (mode) {
			paintItem(new ItemStack(Items.IRON_INGOT), x + 5, cy + 3.5f, 11, false);
		}
		ink(label, x + (mode ? 20 : 7), middle(cy, 18), TEXT);
		glyph(MenuFont.CHEVRON, x + listW - 14, cy, 18, MUTED);
		hit(x, cy, listW, 18, () -> profileList = !profileList);
	}

	private static String profileName(Snapshot snap, int index) {
		String name = snap.profiles().get(index).cuteName();
		return name.isBlank() ? "#" + (index + 1) : name;
	}

	/** The open profile dropdown, over everything else; a click beside it closes it. */
	private void drawProfileList() {
		Snapshot snap = ProfileViewer.snapshot();
		int n = snap.profiles().size();
		if (listW <= 0f) {
			profileList = false;
			return;
		}
		graphics.nextStratum();
		hit(windowX, windowY, windowW, windowH, () -> profileList = false);
		float w = listW;
		for (int i = 0; i < n; i++) {
			w = Math.max(w, inkWidth(profileName(snap, i)) + 40);
		}
		float y = windowY + TOP - 2;
		float row = 18;
		ShadowLook.shadow(graphics, listX, y, w, n * row + 6, CONTROL_R, 10, 0x80);
		roundedFine(listX, y, w, n * row + 6, CONTROL_R, SignatureLook.RAISED);
		GuiDraw.hairline(graphics, listX, y, w, n * row + 6, CONTROL_R, SignatureLook.LINE_HOT);
		for (int i = 0; i < n; i++) {
			float ry = y + 3 + i * row;
			boolean on = i == snap.selected();
			if (hovered(listX, ry, w, row)) {
				roundedFine(listX + 3, ry, w - 6, row, CONTROL_R, SignatureLook.PICKED);
			}
			if (ironman(snap.profiles().get(i))) {
				paintItem(new ItemStack(Items.IRON_INGOT), listX + 6, ry + 3.5f, 11, false);
			}
			ink(profileName(snap, i), listX + 20, middle(ry, row), on ? ACC : TEXT);
			if (snap.profiles().get(i).selected()) {
				// The one they are playing on.
				StageUi.dot(graphics, listX + w - 9, ry + row * 0.5f);
			}
			int index = i;
			hit(listX, ry, w, row, () -> {
				profileList = false;
				ProfileViewer.select(index);
				tabAnim = 0f;
				listScroll = 0f;
				itemPage = 0;
				wardrobePage = 0;
				selectedPet = -1;
				hotmTree = -1;
			});
		}
	}

	private void headerButton(float x, float y, String glyph, String tip, Runnable click) {
		boolean hover = hovered(x, y, 18, 18);
		if (hover) {
			roundedFine(x, y, 18, 18, CONTROL_R, SignatureLook.PICKED);
			tooltip = tip;
		}
		glyph(glyph, x + (18 - GuiDraw.iconWidth(font, glyph)) * 0.5f, y, 18, hover ? TEXT : MUTED);
		hit(x, y, 18, 18, click);
	}

	private void drawRail() {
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
			boolean hover = hovered(x, y, w, rowH);
			int color = on ? TEXT : hover ? SignatureLook.SOFT : soft();
			glyph(value.icon, x + 12, y, rowH, on ? ACC : color);
			ink(value.label, x + 28, middle(y, rowH), color);
			hit(x, y, w, rowH, () -> {
				if (tab != value) {
					tabAnim = 0f;
					SAVED_SCROLL.put(tab, listScroll);
					listScroll = SAVED_SCROLL.getOrDefault(value, 0f);
				}
				tab = value;
				queryFocused = false;
			});
			y += step;
		}
	}

	// ---------------------------------------------------------------- shared pieces

	/** Grey text outside the cards: lighter the more see-through the window is, so it reads over bright ground. */
	private static int soft() {
		return PanelLook.lerp(MUTED, SignatureLook.SOFT, SignatureLook.glass());
	}

	/** The width {@link #ink} draws a text at. */
	private int inkWidth(String text) {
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
	private void ink(String text, float x, float y, int color) {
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
					case 'f' -> TEXT;
					case 'r' -> color;
					default -> now;
				};
				from = i + 2;
				i++;
			}
		}
	}

	private void panel(float x, float y, float w, float h) {
		SignatureLook.control(graphics, x, y, w, h, false, false);
	}

	private void bar(float x, float y, float w, float part, int color) {
		roundedFine(x, y, w, 3, 1.5f, SignatureLook.TRACK);
		if (part > 0.005f) {
			roundedFine(x, y, Math.max(3f, w * Math.min(1f, part)), 3, 1.5f, color);
		}
	}

	/** A bar whose lit part is {@code filled} wide. */
	private void track(float x, float y, float w, float filled, int color) {
		roundedFine(x, y, w, 3, 1.5f, SignatureLook.LINE);
		if (filled > 0) {
			roundedFine(x, y, Math.max(3f, filled), 3, 1.5f, color);
		}
	}

	private void drawBody() {
		float x = windowX + RAIL;
		float y = windowY + TOP;
		float w = windowW - RAIL;
		float h = windowH - TOP;
		Status status = ProfileViewer.status();
		if (status == Status.LOADING) {
			message("Loading " + (query.isBlank() ? "profile" : query) + "...", x, y);
			return;
		}
		if (status == Status.ERROR) {
			ink(ProfileViewer.error(), x + 12, y + 14, Theme.DANGER);
			ink("Type a name and press Enter, or click ↻", x + 12, y + 30, MUTED);
			return;
		}
		Snapshot snap = ProfileViewer.snapshot();
		Profile profile = snap.current();
		switch (tab) {
			case HOME -> drawHome(x, y, w, h, snap, profile);
			case GEAR -> drawGear(x, y, w, h, snap, profile);
			case ITEMS -> drawItems(x, y, w, h, profile);
			case DUNGEONS -> drawDungeons(x, y, w, h, profile);
			case MINING -> drawMining(x, y, w, h, profile);
			case COLLECTIONS -> drawCollections(x, y, w, h, profile);
			case PETS -> drawPets(x, y, w, h, profile);
			case GARDEN -> drawGarden(x, y, w, h, profile);
			case FISHING -> drawFishing(x, y, w, h, profile);
			case KUUDRA -> drawKuudra(x, y, w, h, profile);
			case SHARDS -> drawShards(x, y, w, h, profile);
		}
	}

	private void drawHome(float x, float y, float w, float h, Snapshot snap, Profile profile) {
		float left = x + PAD;
		float top = y + PAD;
		float innerW = w - PAD * 2;
		float bottom = y + h - PAD;

		// The numbers people look for first.
		float tileW = (innerW - GAP * 3) / 4f;
		float tileH = 44;
		int level = profile.skyblockLevel();
		int percent = Math.round(profile.skyblockProgress() * 100f);
		tile(left, top, tileW, tileH, "SkyBlock level", ProfileViewer.levelColor(level) + level, "",
			"SkyBlock level " + skyblockLevel(profile) + "  (" + percent + "% to next)");
		bar(left + 8, top + tileH - 9, tileW - 16, profile.skyblockProgress(), ACC);
		tile(left + tileW + GAP, top, tileW, tileH, "Networth", "§6" + compact(profile.networth()),
			compact(profile.purse()) + " purse, " + compact(profile.bank()) + " bank",
			"Purse " + prettyCoins(profile.purse())
				+ "\nBank " + prettyCoins(profile.bank())
				+ "\nItems " + prettyCoins(profile.itemWorth())
				+ "\nMarket value of gear, storage, accessories, pets, sacks, and coins.");
		Dungeon dungeon = profile.dungeons();
		Skill played = null;
		for (Skill c : dungeon.classes()) {
			if (c.name().equalsIgnoreCase(dungeon.selectedClass())) {
				played = c;
			}
		}
		tile(left + (tileW + GAP) * 2, top, tileW, tileH, "Catacombs", String.valueOf(dungeon.cata()),
			played == null ? "No class picked" : played.name() + " " + played.level(), "Catacombs level " + dungeon.cata());
		tile(left + (tileW + GAP) * 3, top, tileW, tileH, "Skill average", trim(profile.skillAverage()),
			profile.fairySouls() + " fairy souls", "Average of the core skills.");
		top += tileH + GAP;

		// Bottom row.
		float rowH = 34;
		if (bottom - top > 190) {
			float ry = bottom - rowH;
			panel(left, ry, innerW, rowH);
			float cell = innerW / 4f;
			Pet pet = activePet(profile.pets());
			if (pet == null) {
				fact(left + 8, ry, "Active pet", "None", MUTED);
			} else {
				ItemStack stack = petStack(pet);
				paintItem(stack, left + 8, ry + 8, 18, false);
				fact(left + 32, ry, "Active pet", clip(pet.name(), cell - 62) + " " + pet.level(), tierColor(pet.tier()));
				if (hovered(left, ry, cell, rowH)) {
					hoverStack = stack;
				}
			}
			fact(left + cell + 8, ry, "Kills / deaths", compact(profile.kills()) + " / " + compact(profile.deaths()), TEXT);
			if (hovered(left + cell, ry, cell, rowH)) {
				tooltip = prettyNumber(profile.kills()) + " kills / " + prettyNumber(profile.deaths()) + " deaths";
			}
			fact(left + cell * 2 + 8, ry, "First join", profile.firstJoin() > 0L ? date("yyyy.MM.dd", profile.firstJoin()) : "?", TEXT);
			if (profile.firstJoin() > 0L && hovered(left + cell * 2, ry, cell, rowH)) {
				tooltip = date("yyyy.MM.dd HH:mm", profile.firstJoin());
			}
			fact(left + cell * 3 + 8, ry, "Cookie buff", profile.cookie() ? "Active" : "Inactive", profile.cookie() ? GREEN : MUTED);
			bottom = ry - GAP;
		}

		// The player, then skills over slayers.
		float midH = bottom - top;
		float modelW = Mth.clamp(innerW * 0.30f, 110f, 200f);
		panel(left, top, modelW, midH);
		drawPlayer(left, top, modelW, midH, snap, profile.armor());

		float sx = left + modelW + GAP;
		float sw = innerW - modelW - GAP;
		int skillRows = (profile.skills().size() + 2) / 3;
		int slayerRows = (profile.slayers().size() + 2) / 3;
		float head = 24;
		float line = Mth.clamp((midH - GAP - head * 2 - 4) / Math.max(1, skillRows + slayerRows), 16f, 40f);
		float skillsH = head + skillRows * line + 2;
		panel(sx, top, sw, skillsH);
		sectionTitle(sx + 8, top + 6, sw - 16, Items.DIAMOND_SWORD, "Skills");
		float colW = (sw - 16 - 28) / 3f;
		for (int i = 0; i < profile.skills().size(); i++) {
			Skill skill = profile.skills().get(i);
			boolean max = skill.level() >= skill.cap();
			levelRow(sx + 8 + (i % 3) * (colW + 14), top + head + (i / 3) * line, colW, line, skillIcon(skill.name()),
				skill.name(), skill.level(), max ? 1f : skill.progress(), max ? GOLD : ACC,
				skill.name() + "  " + skill.level() + " / " + skill.cap() + "\n" + prettyNumber((long) skill.xp()) + " xp"
					+ (max ? "" : "\n" + toNext(skill.progress(), skill.level())));
		}
		float slayerY = top + skillsH + GAP;
		float slayersH = bottom - slayerY;
		if (slayersH < head + slayerRows * line) {
			return;
		}
		panel(sx, slayerY, sw, slayersH);
		sectionTitle(sx + 8, slayerY + 6, sw - 16, Items.ROTTEN_FLESH, "Slayers");
		for (int i = 0; i < profile.slayers().size(); i++) {
			Slayer slayer = profile.slayers().get(i);
			int[] table = ProfileViewer.slayerTable(slayer.name());
			boolean max = slayer.level() >= table.length;
			float part = 1f;
			String next = "\nMaxed";
			if (!max) {
				double from = slayer.level() == 0 ? 0 : table[slayer.level() - 1];
				double goal = table[slayer.level()];
				part = (float) Mth.clamp((slayer.xp() - from) / Math.max(1, goal - from), 0, 1);
				next = "\n" + prettyNumber((long) (goal - slayer.xp())) + " xp to " + (slayer.level() + 1);
			}
			levelRow(sx + 8 + (i % 3) * (colW + 14), slayerY + head + (i / 3) * line, colW, line, slayerIcon(slayer.name()),
				slayer.name(), slayer.level(), part, max ? GOLD : ACC, slayer.name() + "  " + slayer.level() + "\n" + prettyNumber((long) slayer.xp()) + " xp" + next);
		}
	}

	private static Pet activePet(List<Pet> pets) {
		for (Pet pet : pets) {
			if (pet.active()) {
				return pet;
			}
		}
		return null;
	}

	private static String toNext(float progress, int level) {
		return Math.round(progress * 100f) + "% to " + (level + 1);
	}

	/** A card with a small label, one big value and a line under it. */
	private void tile(float x, float y, float w, float h, String label, String value, String sub, String tip) {
		boolean hover = hovered(x, y, w, h);
		SignatureLook.control(graphics, x, y, w, h, hover, false);
		small(label, x + 8, y + 6, MUTED);
		big(value, x + 8, y + 15);
		if (!sub.isEmpty()) {
			small(GuiDraw.ellipsize(font, sub, w - 16, true), x + 8, y + h - 12, MUTED);
		}
		if (hover) {
			tooltip = tip;
		}
	}

	private void fact(float x, float y, String label, String value, int color) {
		small(label, x, y + 7, MUTED);
		ink(value, x, y + 18, color);
	}

	/** Icon, name and level over a progress bar. */
	private void levelRow(float x, float y, float w, float h, Item icon, String name, int level, float part, int color, String tip) {
		if (hovered(x - 4, y, w + 8, h - 2)) {
			roundedFine(x - 4, y, w + 8, h - 2, CONTROL_R, SignatureLook.PICKED);
			tooltip = tip;
		}
		float cy = y + (h - 2 - 16) * 0.5f;
		paintItem(new ItemStack(icon), x, cy, 16, false);
		String value = String.valueOf(level);
		ink(clip(name, w - 24 - inkWidth(value) - 4), x + 21, cy, MUTED);
		inkRight(value, x + w, cy, TEXT);
		bar(x + 21, cy + 12, w - 21, part, color);
	}

	private void drawPlayer(float x, float y, float w, float h, Snapshot snap, Bag armor) {
		if (drawModel(x, y, w, h, y + 20, h - 32, gearOf(armor), snap) == null) {
			String name = snap.name().isBlank() ? "?" : snap.name();
			GuiDraw.title(graphics, font, name.substring(0, 1).toUpperCase(Locale.ROOT), x + w * 0.5f - 6, y + h * 0.45f, ACC);
		}
		drawNametag(x + w * 0.5f, y + 8, nametag(snap), snap);
	}

	/** The player in a card, standing between {@code modelY} and {@code modelH} below it; dragging the card turns them. */
	private PlayerPreview.Drawn drawModel(float x, float y, float w, float h, float modelY, float modelH, PlayerPreview.Gear gear, Snapshot snap) {
		float size = 110f;
		StageUi.floor(graphics, x + w * 0.5f, PlayerPreview.equippedFeet(modelY, w - 4, modelH, size, snap.uuid()), Math.min(64f, w * 0.3f));
		hit(x, y, w, h, () -> rotating = true);
		return PlayerPreview.drawEquipped(graphics, x + 2, modelY, w - 4, modelH, yaw, 0f,
			new PlayerPreview.View(viewScale, viewCx, viewCy, viewLift), gear, size, skinOf(snap), snap.uuid());
	}

	/** The name over the model, with their NoammAddons badges in front of it. */
	private void drawNametag(float x, float y, Component tag, Snapshot snap) {
		NoammCosmetics.Look noamm = NoammCosmetics.get(snap.uuid());
		List<Identifier> badges = noamm == null ? List.of() : noamm.badges();
		float shift = badges.size() * 11 * 0.5f;
		NametagRenderer.drawVanilla(graphics, font, x + shift, y, tag);
		int left = Math.round(x + shift - font.width(MenuFont.vanilla(tag)) * 0.5f) - 1 - badges.size() * 11;
		for (Identifier badge : badges) {
			graphics.blit(RenderPipelines.GUI_TEXTURED, badge, left, Math.round(y) - 1, 0f, 0f, 10, 10, 1, 1, 1, 1);
			left += 11;
		}
	}

	/** Their skin as others see it: Stray's own skin and cape cosmetics included. */
	private PlayerSkin skinOf(Snapshot snap) {
		UUID uuid = snap.uuid();
		if (uuid == null) {
			return null;
		}
		if (minecraft.player != null && minecraft.player.getUUID().equals(uuid)) {
			return minecraft.player.getSkin();
		}
		String name = snap.name().isBlank() ? "Player" : snap.name();
		boolean textured = !snap.skinValue().isBlank();
		boolean signed = textured && !snap.skinSignature().isBlank();
		GameProfile account = !textured ? new GameProfile(uuid, name) : new GameProfile(uuid, name,
			new PropertyMap(ImmutableMultimap.of("textures", new Property("textures", snap.skinValue(), signed ? snap.skinSignature() : null))));
		PlayerSkin skin = minecraft.getSkinManager().createLookup(account, signed).get();
		if (skin == null) {
			return null;
		}
		ShopCape.lookUp(uuid);
		ShopCape.seen(uuid);
		return ShopCape.patch(uuid, ShopSkin.patch(uuid, skin));
	}

	private void drawDungeons(float x, float y, float w, float h, Profile profile) {
		Dungeon dungeon = profile.dungeons();
		panel(x + PAD, y + PAD, (w - PAD * 2) * 0.42f, 44);
		float left = x + PAD;
		float right = x + w - PAD;
		float innerW = right - left;
		float top = y + PAD;

		// Hero: Catacombs level with its progress to the next level.
		float heroW = innerW * 0.42f;
		paintItem(sky("GOLD_BONZO_HEAD"), left + 8, top + 9, 26, false);
		small("Catacombs", left + 42, top + 6, MUTED);
		boolean cataMax = dungeon.cata() >= 50;
		big(String.valueOf(dungeon.cata()), left + 42, top + 15);
		smallRight(cataMax ? "Maxed" : toNext(dungeon.progress(), dungeon.cata()), left + heroW - 8, top + 20, MUTED);
		bar(left + 42, top + 34, heroW - 50, cataMax ? 1f : dungeon.progress(), GOLD);

		// Stat tiles to the right of the hero.
		String avg = dungeon.runs() <= 0 ? "—" : trim(dungeon.secrets() / (double) dungeon.runs());
		double classSum = 0;
		for (Skill c : dungeon.classes()) {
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
			tile(tilesX + i * (tileW + GAP), top, tileW, 44, tiles[i][0], tiles[i][1], "", tiles[i][2]);
		}

		// Classes: one compact card each, the selected class marked.
		float cy = top + 44 + GAP;
		List<Skill> classes = dungeon.classes();
		int n = Math.max(1, classes.size());
		float cardW = (innerW - GAP * (n - 1)) / n;
		for (int i = 0; i < classes.size(); i++) {
			Skill c = classes.get(i);
			float cx = left + i * (cardW + GAP);
			boolean selected = c.name().equalsIgnoreCase(dungeon.selectedClass());
			boolean hover = hovered(cx, cy, cardW, 34);
			SignatureLook.control(graphics, cx, cy, cardW, 34, hover, selected);
			boolean max = c.level() >= 50;
			paintItem(new ItemStack(classIcon(c.name())), cx + 7, cy + 9, 16, false);
			String lvl = String.valueOf(c.level());
			ink(clip(c.name(), cardW - 38 - inkWidth(lvl)), cx + 28, cy + 8, selected ? TEXT : MUTED);
			inkRight(lvl, cx + cardW - 8, cy + 8, TEXT);
			bar(cx + 28, cy + 22, cardW - 36, max ? 1f : c.progress(), max ? GOLD : ACC);
			if (hover) {
				tooltip = c.name() + "  " + c.level() + "\n" + prettyNumber((long) c.xp()) + " xp"
					+ (max ? "" : "\n" + toNext(c.progress(), c.level()))
					+ (selected ? "\nSelected class" : "");
			}
		}

		// Floors: one mode at a time, as a table with run bars.
		float fy = cy + 34 + GAP;
		panel(left, fy, innerW, y + h - PAD - fy);
		fy += 7;
		float chipX = paneChip(left + 8, fy, "Catacombs", !dungeonMaster && !dungeonCalc, () -> dungeonPane(false, false));
		chipX = paneChip(chipX, fy, "Master Mode", dungeonMaster && !dungeonCalc, () -> dungeonPane(true, false));
		paneChip(chipX, fy, "Calculator", dungeonCalc, () -> dungeonPane(dungeonMaster, true));
		fy += 22;
		if (dungeonCalc) {
			drawCalculator(left + 8, fy + 2, innerW - 16, y + h - PAD - 5, profile);
			return;
		}
		drawFloors(left + 8, fy + 2, innerW - 16, y + h - PAD - 5, dungeonMaster ? dungeon.master() : dungeon.normal(), dungeonMaster);
	}

	private void dungeonPane(boolean master, boolean calc) {
		if (dungeonMaster != master || dungeonCalc != calc) {
			tabAnim = 0.35f;
		}
		dungeonMaster = master;
		dungeonCalc = calc;
	}

	/** Runs of each floor until a Catacombs level and a class level, with the player's own bonuses. */
	private void drawCalculator(float x, float y, float w, float maxY, Profile profile) {
		Dungeon dungeon = profile.dungeons();
		long now = System.currentTimeMillis();
		if (bonus == null || bonusOf != profile || now - bonusAt > 2000L) {
			bonus = DungeonXp.bonus(profile);
			bonusOf = profile;
			bonusAt = now;
		}
		String name = calcClass != null ? calcClass : dungeon.selectedClass();
		Skill skill = null;
		for (Skill c : dungeon.classes()) {
			if (skill == null || c.name().equalsIgnoreCase(name)) {
				skill = c;
			}
		}
		if (skill == null) {
			ink("No dungeon data on this profile.", x, y + 4, MUTED);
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
		float labels = Math.max(inkWidth("Catacombs level"), inkWidth("Event XP boost %")) + 8;
		calcField(x + labels, y, calcCataField, String.valueOf(cataTarget));
		ink("Catacombs level", x, middle(y, 16), TEXT);
		ink(left(cataLeft), x + labels + 44, middle(y, 16), MUTED);
		float second = y + 20;
		calcField(x + labels, second, calcEventField, "0");
		ink("Event XP boost %", x, middle(second, 16), TEXT);
		if (hovered(x, second, labels + 38, 16)) {
			tooltip = "Event XP boost\nExtra dungeon XP from an event or mayor, 30 for +30%\nMultiplies Catacombs XP, adds to the other class bonuses";
		}
		float cx = right;
		for (Skill c : dungeon.classes()) {
			cx = paneChip(cx, y, c.name(), c == skill, () -> calcClass = c.name());
		}
		float classLabel = inkWidth("Berserk level") + 8;
		ink(skill.name() + " level", right, middle(second, 16), TEXT);
		calcField(right + classLabel, second, calcLevelField, String.valueOf(classTarget));
		ink(left(classLeft), right + classLabel + 44, middle(second, 16), MUTED);

		float ty = second + 24;
		float foot = maxY - 11;
		calcTable(x, ty, half, foot, DungeonXp.NORMAL, dungeon.normal(), skill.name(), perk, event, cataLeft, classLeft);
		calcTable(right, ty, half, foot, DungeonXp.MASTER, dungeon.master(), skill.name(), perk, event, cataLeft, classLeft);

		String counted = String.format(Locale.ROOT, "S+ runs, playing %s, with your bonuses: +%s%% Catacombs, +%s%% class. Not counted: the extra XP of the first 5 runs a day.",
			skill.name(), trim(bonus.cata() * 100), trim(bonus.classes(perk) * 100));
		small(GuiDraw.ellipsize(font, counted, w, true), x, foot + 2, MUTED);
		if (hovered(x, foot, w, 11)) {
			List<String> found = bonus.lines(skill.name(), perk);
			tooltip = "Bonuses found on this profile\n" + (found.isEmpty() ? "None" : String.join("\n", found));
		}
	}

	private void calcTable(float x, float y, float w, float maxY, List<DungeonXp.Floor> floors,
			List<Floor> done, String className, int perk, double event, double cataLeft, double classLeft) {
		float cataEnd = x + w * 0.64f;
		float classEnd = x + w - 6;
		small("Floor", x + 4, y, MUTED);
		smallRight("Catacombs runs", cataEnd, y, MUTED);
		smallRight(className + " runs", classEnd, y, MUTED);
		y += 11;
		float row = Mth.clamp((maxY - y) / floors.size(), 13f, 22f);
		for (int i = 0; i < floors.size(); i++) {
			DungeonXp.Floor floor = floors.get(i);
			float fy = y + i * row;
			int completions = 0;
			for (Floor f : done) {
				if (f.name().equals(floor.name())) {
					completions = f.completions();
				}
			}
			boolean hover = hovered(x, fy, w, row - 1);
			if (hover || i % 2 == 0) {
				roundedFine(x, fy, w, row - 1, CONTROL_R, hover ? StageUi.CHIP_HOVER : 0x07FFFFFF);
			}
			if (hover) {
				tooltip = floor.name() + "  " + prettyNumber(completions) + " runs done"
					+ "\nCatacombs XP per run  " + prettyNumber(Math.round(DungeonXp.cata(floor, completions, bonus, event)))
					+ "\n" + className + " XP per run  " + prettyNumber(Math.round(DungeonXp.classes(floor, bonus, perk, event)))
					+ (completions < floor.cap() ? "\nCatacombs XP grows until " + floor.cap() + " runs" : "");
			}
			float icon = Math.min(16f, row - 3f);
			float mid = middle(fy, row - 1);
			paintItem(floorIcon(floor.name()), x + 3, fy + (row - 1 - icon) * 0.5f, icon, false);
			ink(floor.name(), x + 6 + icon, mid, TEXT);
			String cata = cataLeft <= 0 ? "done" : prettyNumber(DungeonXp.cataRuns(floor, completions, bonus, event, cataLeft));
			String cls = classLeft <= 0 ? "done" : prettyNumber(DungeonXp.classRuns(floor, bonus, perk, event, classLeft));
			inkRight(cata, cataEnd, mid, cataLeft <= 0 ? MUTED : GOLD);
			inkRight(cls, classEnd, mid, classLeft <= 0 ? MUTED : TEXT);
		}
	}

	private void calcField(float x, float y, TextKeys.Field field, String placeholder) {
		boolean focus = calcFocus == field;
		String value = field.get().get();
		SignatureLook.field(graphics, x, y, 38, 16, hovered(x, y, 38, 16), focus);
		if (focus) {
			TextKeys.mark(graphics, field.key(), x, y, 38, 16);
		}
		boolean blink = focus && (System.currentTimeMillis() / 500 % 2 == 0 || value.isEmpty());
		String shown = value.isEmpty() && !focus ? placeholder : blink ? TextKeys.shown(field.key(), value, true) : value;
		ink(shown, x + 7, middle(y, 16), value.isEmpty() ? MUTED : TEXT);
		hit(x, y, 38, 16, () -> {
			calcFocus = field;
			TextKeys.select(field);
		});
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

	private void drawFloors(float x, float y, float w, float maxY, List<Floor> floors, boolean master) {
		if (floors.isEmpty()) {
			ink(master ? "No Master Mode runs yet." : "No Catacombs runs yet.", x, y + 4, MUTED);
			return;
		}
		float colRuns = x + w * 0.30f;
		float colS = x + w * 0.62f;
		float colSPlus = x + w * 0.82f;
		small("Floor", x + 4, y, MUTED);
		small("Runs", colRuns, y, MUTED);
		small("Best S", colS, y, MUTED);
		small("Best S+", colSPlus, y, MUTED);
		y += 11;
		int most = 1;
		for (Floor floor : floors) {
			most = Math.max(most, floor.completions());
		}
		float row = Mth.clamp((maxY - y) / floors.size(), 13f, 26f);
		for (int i = 0; i < floors.size(); i++) {
			float fy = y + i * row;
			if (fy + row > maxY + 1) {
				break;
			}
			Floor floor = floors.get(i);
			boolean hover = hovered(x, fy, w, row - 1);
			if (hover || i % 2 == 0) {
				roundedFine(x, fy, w, row - 1, CONTROL_R, hover ? StageUi.CHIP_HOVER : 0x07FFFFFF);
			}
			String runs = prettyNumber(floor.completions());
			String s = clock(floor.bestS());
			String sp = clock(floor.bestSPlus());
			if (hover) {
				tooltip = floor.name() + "  " + runs + " runs\nBest S  " + s + "\nBest S+  " + sp;
			}
			float icon = Math.min(16f, row - 3f);
			float textY = middle(fy, row - 1);
			paintItem(floorIcon(floor.name()), x + 3, fy + (row - 1 - icon) * 0.5f, icon, false);
			ink("E".equals(floor.name()) ? "Entrance" : floor.name(), x + 6 + icon, textY, TEXT);
			ink(runs, colRuns, textY, TEXT);
			float barX = colRuns + inkWidth(runs) + 6;
			float barMax = colS - 10 - barX;
			if (barMax > 8 && floor.completions() > 0) {
				roundedFine(barX, fy + row * 0.5f - 1.5f, Math.max(2f, barMax * floor.completions() / (float) most), 2.5f, 1.25f, master ? 0xFFE05A5A : 0xFFE0B04A);
			}
			ink(s, colS, textY, MUTED);
			ink(sp, colSPlus, textY, "—".equals(sp) ? MUTED : 0xFFE7B0FF);
		}
	}

	// ---------------------------------------------------------------- Garden and Fishing
	// Portions of this code are from the SkyBlockPv mod: the information shown follows its
	// FarmingScreen and FishingScreen (licence in licenses/skyblockpv/).

	private static final float LINE_H = 15f;
	private final Map<String, ItemStack> iconCache = new HashMap<>();

	private ItemStack icon(String query, ItemStack fallback) {
		return iconCache.computeIfAbsent(query, q -> {
			ItemStack stack = ItemIds.resolve(q).stack();
			return stack == null || stack.isEmpty() ? fallback : stack;
		});
	}

	/** Highlights a line of a card while the mouse is on it. */
	private boolean hoveredLine(float x, float y, float w, float h) {
		boolean hover = hovered(x, y, w, h);
		if (hover) {
			GuiDraw.rounded(graphics, x - 2, y, w + 4, h, 3, 0x10FFFFFF);
		}
		return hover;
	}

	/** The inside of a card, filled from the top down. */
	private final class Column {
		private float x;
		private float y;
		private float w;

		/** Draws the card and starts at its top; returns the x for the card beside it. */
		private float start(float cardX, float cardY, float cardW, float cardH) {
			panel(cardX, cardY, cardW, cardH);
			x = cardX + 8;
			y = cardY + 6;
			w = cardW - 16;
			return cardX + (cardW + GAP);
		}

		private void title(Item icon, String title) {
			sectionTitle(x, y, w, icon, title);
			y += 20;
		}

		/** One "Label: value" line; the tooltip (if not null) shows on hover. */
		private void stat(String label, String value, String tip) {
			if (hoveredLine(x, y, w, LINE_H) && tip != null) {
				tooltip = tip;
			}
			ink(label, x, y + 3, MUTED);
			inkRight(value, x + w, y + 3, TEXT);
			y += LINE_H;
		}
	}

	/** The three cards of the Garden and Fishing tabs, side by side. */
	private final Column facts = new Column();
	private final Column table = new Column();
	private final Column side = new Column();

	private void startColumns(float x, float y, float w, float h) {
		float room = w - PAD * 2 - GAP * 2;
		float next = facts.start(x + PAD, y + PAD, room * 0.28f, h - PAD * 2);
		next = table.start(next, y + PAD, room * 0.44f, h - PAD * 2);
		side.start(next, y + PAD, room * (1f - 0.28f - 0.44f), h - PAD * 2);
	}

	private static String outOf(int have, int max) {
		return (have >= max ? "§a" : "§c") + have + "§7/" + max;
	}

	private void drawGarden(float x, float y, float w, float h, Profile profile) {
		GardenFishing.Info info = GardenFishing.info(profile.id());
		if (info == null) {
			message("No garden data for this profile.", x, y);
			return;
		}
		GardenFishing.Garden garden = GardenFishing.garden(profile.id());
		GardenFishing.Jacob jacob = info.jacob();
		startColumns(x, y, w, h);
		y += PAD;
		h -= PAD * 2;

		facts.title(Items.OAK_SIGN, "Information");
		facts.stat("Copper", "§c" + prettyNumber(info.copper()), null);
		if (garden == null) {
			facts.stat("Garden Level", "§7...", "Loading the garden...");
		} else if (garden.ok()) {
			int level = GardenFishing.gardenLevel(garden.xp());
			long[] xp = GardenFishing.GARDEN_XP;
			String tip;
			if (level >= xp.length) {
				tip = "Max level\nTotal xp: " + prettyNumber(garden.xp());
			} else {
				long from = xp[level - 1];
				tip = "To level " + (level + 1) + ": " + prettyNumber(garden.xp() - from) + "/" + prettyNumber(xp[level] - from)
					+ "\nTo max: " + prettyNumber(garden.xp()) + "/" + prettyNumber(xp[xp.length - 1]);
			}
			facts.stat("Garden Level", "§2" + level, tip);
		} else {
			facts.stat("Garden Level", "§c?", "Couldn't load the garden.");
		}
		facts.stat("Contests", "§e" + prettyNumber(jacob.contests()), "Jacob's contests participated in");
		facts.stat("Medals", "§6" + jacob.gold() + "§8/§7" + jacob.silver() + "§8/§c" + jacob.bronze(),
			"Medal inventory\nGold " + jacob.gold() + "\nSilver " + jacob.silver() + "\nBronze " + jacob.bronze());
		facts.stat("Larva Consumed", "§a" + info.larva(), null);
		facts.stat("Farming Level Cap", outOf(jacob.levelCap(), 10), "Anita's farming level cap upgrade");
		facts.stat("Double Drops", outOf(jacob.doubleDrops(), 15), "Anita's extra crop drops upgrade");
		facts.stat("Personal Bests", jacob.personalBests() ? "§aUnlocked" : "§cLocked", null);

		facts.y += 8;
		facts.title(Items.VILLAGER_SPAWN_EGG, "Visitors");
		if (garden == null) {
			ink("Loading...", facts.x, facts.y + 2, MUTED);
		} else if (garden.ok()) {
			facts.stat("Unique Served", "§a" + garden.uniqueServed(), null);
			facts.stat("Offers Accepted", "§a" + prettyNumber(garden.accepted()) + "§7/§a" + prettyNumber(garden.visits()),
				"Offers accepted: " + prettyNumber(garden.accepted()) + "\nTimes visited: " + prettyNumber(garden.visits()));
			facts.stat("Plots", outOf(garden.plots(), 24), null);
			StringBuilder queue = new StringBuilder("Visitor queue");
			for (String visitor : garden.queue()) {
				queue.append("\n").append(GardenFishing.pretty(visitor));
			}
			facts.stat("Queue", "§e" + garden.queue().size(), garden.queue().isEmpty() ? "No visitors waiting" : queue.toString());
		}

		// Crops: milestone, crop upgrade, Jacob's contests
		table.title(Items.WHEAT, "Crops");
		float colB = table.x;
		float wB = table.w;
		float cy = table.y;
		float c1 = colB + wB * 0.42f;
		float c2 = colB + wB * 0.60f;
		float c3 = colB + wB * 0.77f;
		inkAround("Milestone", c1, cy, MUTED);
		inkAround("Upgrade", c2, cy, MUTED);
		inkAround("Best", c3, cy, MUTED);
		inkRight("Brackets", colB + wB, cy, MUTED);
		cy += 12;
		String[] medalOrder = {"bronze", "silver", "gold", "platinum", "diamond"};
		String[] medalColors = {"§c", "§7", "§6", "§3", "§b"};
		float rowH = Math.min(24f, (y + h - cy - 4) / GardenFishing.CROPS.length);
		for (String[] crop : GardenFishing.CROPS) {
			GardenFishing.CropContests contests = jacob.crops().get(crop[0]);
			Crop milestone = profile.crops().get(crop[1]);
			boolean hover = hoveredLine(colB, cy, wB, rowH);
			paintItem(icon("minecraft:" + crop[2], new ItemStack(Items.WHEAT)), colB, cy + (rowH - 14) * 0.5f, 14, false);
			float ty = middle(cy, rowH);
			ink(crop[1], colB + 18, ty, TEXT);
			inkAround(milestone == null ? "§8-" : String.valueOf(milestone.level()), c1, ty, TEXT);
			inkAround(garden == null || !garden.ok() ? "§8-" : outOf(garden.cropUpgrades().getOrDefault(crop[0], 0), 9), c2, ty, TEXT);
			inkAround(contests.personalBest() <= 0 ? "§8-" : "§e" + compact(contests.personalBest()), c3, ty, TEXT);
			StringBuilder dots = new StringBuilder();
			for (int i = 0; i < medalOrder.length; i++) {
				dots.append(medalColors[i]).append(contests.brackets().contains(medalOrder[i]) ? "●" : "◌");
			}
			inkRight(dots.toString(), colB + wB, ty, TEXT);
			if (hover) {
				StringBuilder tip = new StringBuilder(crop[1]);
				if (milestone != null) {
					tip.append("\nMilestone: ").append(milestone.level()).append(" (").append(prettyNumber(milestone.amount())).append(" harvested)");
				}
				tip.append("\nContests participated: ").append(contests.count());
				if (contests.bestPosition() > 0) {
					tip.append("\nHighest position: #").append(contests.bestPosition());
				}
				tip.append("\nPersonal best: ").append(jacob.personalBests() ? prettyNumber(contests.personalBest()) : "Not unlocked");
				for (String medal : medalOrder) {
					Integer n = contests.medals().get(medal);
					if (n != null) {
						tip.append("\n").append(GardenFishing.pretty(medal)).append(" medals: ").append(n);
					}
				}
				tooltip = tip.toString();
			}
			cy += rowH;
		}

		side.title(Items.REDSTONE, "Chips");
		for (String chip : GardenFishing.CHIPS) {
			int level = info.chips().getOrDefault(chip, 0);
			String color = level == 0 ? "§c" : level <= 10 ? "§9" : level <= 15 ? "§5" : "§6";
			side.stat(GardenFishing.pretty(chip), color + level, null);
		}
		side.y += 8;
		side.title(Items.COMPOSTER, "Composter");
		if (garden == null) {
			ink("Loading...", side.x, side.y + 2, MUTED);
		} else if (garden.ok()) {
			for (String upgrade : GardenFishing.COMPOSTER) {
				side.stat(GardenFishing.pretty(upgrade), outOf(garden.composter().getOrDefault(upgrade, 0), 25), null);
			}
		}
	}

	private void drawFishing(float x, float y, float w, float h, Profile profile) {
		GardenFishing.Info info = GardenFishing.info(profile.id());
		if (info == null) {
			message("No fishing data for this profile.", x, y);
			return;
		}
		GardenFishing.Fishing fishing = info.fishing();
		startColumns(x, y, w, h);
		y += PAD;
		h -= PAD * 2;

		facts.title(Items.OAK_SIGN, "Information");
		String last = "§cNever";
		if (fishing.lastCatch().contains("/")) {
			String[] parts = fishing.lastCatch().split("/");
			last = trophyName(parts[0]) + " " + tierLabel(parts[1]);
		}
		facts.stat("Last Catch", last, null);
		facts.stat("Trophy Rank", fishing.trophyRank() == 0 ? "§cNone"
			: GardenFishing.TROPHY_RANKS[fishing.trophyRank()], null);
		for (Map.Entry<String, Integer> perk : fishing.perks().entrySet()) {
			facts.stat(GardenFishing.pretty(perk.getKey()),
				(perk.getValue() > 0 ? "§a" : "§c") + perk.getValue(), "Essence shop perk");
		}
		String dolphin = "§cNone";
		StringBuilder dolphinTip = new StringBuilder("Sea creatures killed: " + prettyNumber(fishing.seaCreatures()));
		for (int i = 0; i < GardenFishing.DOLPHIN_KILLS.length; i++) {
			String name = GardenFishing.DOLPHIN_NAMES[i];
			if (fishing.seaCreatures() >= GardenFishing.DOLPHIN_KILLS[i]) {
				dolphin = name;
			} else {
				name = "§8§m" + name.substring(2);
			}
			dolphinTip.append("\n").append(name).append(" Dolphin §7(").append(prettyNumber(GardenFishing.DOLPHIN_KILLS[i])).append(")");
		}
		facts.stat("Dolphin Pet", dolphin, dolphinTip.toString());

		facts.y += 8;
		facts.title(Items.FISHING_ROD, "Stats");
		int sharks = fishing.sharks();
		String sharkColor = sharks >= 5000 ? "§a" : sharks >= 2500 ? "§e" : sharks >= 1 ? "§c" : "§4";
		facts.stat("Festival Sharks", sharkColor + prettyNumber(Math.min(5000, sharks)) + "§7/5,000",
			"+1 SkyBlock XP per 50 sharks killed\nTotal sharks killed: " + prettyNumber(sharks));
		facts.stat("Sea Creatures", prettyNumber(fishing.seaCreatures()), null);
		facts.stat("Total Catches", prettyNumber(fishing.total()), null);
		facts.stat("Normal Catches", prettyNumber(fishing.normal()), null);
		facts.stat("Treasures Found", prettyNumber(fishing.treasure()), null);
		StringBuilder byTier = new StringBuilder();
		for (int t = 0; t < 4; t++) {
			int n = 0;
			for (String[] fish : GardenFishing.TROPHY_FISH) {
				n += fishing.caught(fish[0], t);
			}
			byTier.append(t == 0 ? "" : "\n").append("Total ").append(tierLabel(GardenFishing.TIERS[t])).append("§r caught: ").append(n);
		}
		facts.stat("Trophy Fish", prettyNumber(fishing.trophyTotal()), byTier.toString());
		int frogTiers = 0;
		for (String[] frog : GardenFishing.TROPHY_FROGS) {
			for (int t = 0; t < 4; t++) {
				frogTiers += fishing.frog(frog[0], t) ? 1 : 0;
			}
		}
		facts.stat("Trophy Frogs", prettyNumber(fishing.frogTotal()),
			"Completed trophy frog tiers: " + frogTiers + "/" + GardenFishing.TROPHY_FROGS.length * 4);

		// Trophy fish: caught per tier
		table.title(Items.TROPICAL_FISH, "Trophy Fish");
		float colB = table.x;
		float wB = table.w;
		float cy = table.y;
		float tierW = wB * 0.12f;
		float tiersX = colB + wB - tierW * 4;
		for (int t = 0; t < 4; t++) {
			// Initials, coloured by tier: the full names don't fit over the count columns.
			inkCentered(GardenFishing.TIER_COLORS[t] + GardenFishing.TIERS[t].charAt(0), tiersX + tierW * t, tierW, cy, TEXT);
		}
		cy += 12;
		float rowH = Math.min(18f, (y + h - cy - 4) / GardenFishing.TROPHY_FISH.length);
		for (String[] fish : GardenFishing.TROPHY_FISH) {
			int best = -1;
			for (int t = 0; t < 4; t++) {
				if (fishing.caught(fish[0], t) > 0) {
					best = t;
				}
			}
			if (hoveredLine(colB, cy, wB, rowH)) {
				StringBuilder tip = new StringBuilder(fish[2] + fish[1] + "\n§7" + fish[3] + "\n");
				tip.append("\nTotal: ").append(fishing.caught(fish[0], -1));
				for (int t = 3; t >= 0; t--) {
					tip.append("\n").append(tierLabel(GardenFishing.TIERS[t])).append("§r: ").append(fishing.caught(fish[0], t));
				}
				tooltip = tip.toString();
			}
			ItemStack stack = best < 0 ? icon("minecraft:gray_dye", new ItemStack(Items.FLINT))
				: icon("sb:" + fish[0] + "_" + GardenFishing.TIERS[best], new ItemStack(Items.TROPICAL_FISH));
			paintItem(stack, colB, cy + (rowH - 13) * 0.5f, 13, false);
			float ty = middle(cy, rowH);
			ink(fish[2] + fish[1], colB + 17, ty, TEXT);
			for (int t = 0; t < 4; t++) {
				int n = fishing.caught(fish[0], t);
				inkCentered(n == 0 ? "§8-" : GardenFishing.TIER_COLORS[t] + compact(n), tiersX + tierW * t, tierW, ty, TEXT);
			}
			cy += rowH;
		}

		// Trophy frogs (lotus fishing): tiers completed
		side.title(Items.LILY_PAD, "Trophy Frogs");
		float colC = side.x;
		float wC = side.w;
		float frogTierW = Math.min(16f, wC * 0.11f);
		float frogX = colC + wC - frogTierW * 4;
		float frogRow = 14f;
		for (String[] frog : GardenFishing.TROPHY_FROGS) {
			if (hoveredLine(colC, side.y, wC, frogRow)) {
				StringBuilder tip = new StringBuilder(frog[2] + frog[1] + "\n§7" + frog[3] + "\n");
				for (int t = 3; t >= 0; t--) {
					tip.append("\n").append(tierLabel(GardenFishing.TIERS[t])).append("§r: ")
						.append(fishing.frog(frog[0], t) ? "§a✔" : "§c✖");
				}
				tip.append("\n\n§7Catch counts per tier aren't provided by Hypixel.");
				tooltip = tip.toString();
			}
			float ty = middle(side.y, frogRow);
			ink(frog[2] + frog[1], colC, ty, TEXT);
			for (int t = 0; t < 4; t++) {
				inkCentered(fishing.frog(frog[0], t) ? GardenFishing.TIER_COLORS[t] + "✔" : "§8·", frogX + frogTierW * t, frogTierW, ty, TEXT);
			}
			side.y += frogRow;
		}

		// Gear: trophy hunter armour and rods anywhere on the profile
		side.y += 8;
		side.title(Items.LEATHER_HELMET, "Gear");
		List<SlotItem> hunter = new ArrayList<>();
		List<SlotItem> rods = new ArrayList<>();
		collectFishingGear(profile, hunter, rods);
		float gx = colC;
		for (SlotItem item : hunter) {
			gx = gearIcon(item, gx, side.y);
		}
		if (!hunter.isEmpty()) {
			gx += 6;
		}
		for (SlotItem item : rods) {
			if (gx + 18 > colC + wC) {
				break;
			}
			gx = gearIcon(item, gx, side.y);
		}
		if (hunter.isEmpty() && rods.isEmpty()) {
			ink("No fishing gear found", colC, side.y + 4, MUTED);
		}
	}

	private float gearIcon(SlotItem item, float x, float y) {
		ItemStack stack = stackOf(item);
		paintItem(stack, x, y, 16, true);
		if (hovered(x, y, 16, 16)) {
			hoverStack = stack;
		}
		return x + 18;
	}

	/** The best trophy hunter armour piece per slot and up to six distinct rods, from every bag. */
	private static void collectFishingGear(Profile profile, List<SlotItem> hunter, List<SlotItem> rods) {
		List<Bag> bags = new ArrayList<>();
		bags.add(profile.armor());
		bags.add(profile.inventory());
		bags.addAll(profile.ender());
		bags.addAll(profile.backpacks());
		bags.add(profile.extras().wardrobe());
		bags.add(profile.extras().fishing());
		bags.add(profile.extras().vault());
		String[] pieces = {"HELMET", "CHESTPLATE", "LEGGINGS", "BOOTS"};
		SlotItem[] best = new SlotItem[4];
		int[] bestTier = {-1, -1, -1, -1};
		Set<String> seenRods = new HashSet<>();
		for (Bag bag : bags) {
			for (SlotItem item : bag.slots()) {
				String id = item.id().toUpperCase(Locale.ROOT);
				id = id.substring(id.indexOf(':') + 1);
				for (int t = 0; t < 4; t++) {
					for (int p = 0; p < 4; p++) {
						if (id.equals(GardenFishing.TIERS[t] + "_HUNTER_" + pieces[p]) && t > bestTier[p]) {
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
		for (SlotItem item : best) {
			if (item != null) {
				hunter.add(item);
			}
		}
	}

	private static String trophyName(String id) {
		for (String[] fish : GardenFishing.TROPHY_FISH) {
			if (fish[0].equalsIgnoreCase(id)) {
				return fish[2] + fish[1];
			}
		}
		return GardenFishing.pretty(id);
	}

	private static String tierLabel(String tier) {
		String key = tier.toUpperCase(Locale.ROOT);
		for (int i = 0; i < 4; i++) {
			if (GardenFishing.TIERS[i].equals(key)) {
				return GardenFishing.TIER_COLORS[i] + GardenFishing.pretty(key);
			}
		}
		return GardenFishing.pretty(key);
	}

	private void drawMining(float x, float y, float w, float h, Profile profile) {
		Mining mining = profile.mining();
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
		panel(treeX, top, treeW, bottom - top);
		float chipX = treeX + 8;
		if (mining.trees().size() > 1) {
			for (int i = 0; i < mining.trees().size(); i++) {
				int index = i;
				chipX = paneChip(chipX, top + 7, clip(mining.trees().get(i).name(), 90), i == mining.tree(), () -> hotmTree = index);
			}
		} else {
			ink("Heart of the Mountain", chipX, middle(top + 7, 16), TEXT);
		}
		inkRight("HotM " + mining.hotm(), treeX + treeW - 8, middle(top + 7, 16), MUTED);
		String shown = drawHotmTree(treeX + 8, top + 30, treeW - 16, bottom - top - 36, mining);

		PowderProgress.Kind[] kinds = PowderProgress.Kind.values();
		long[] powder = {mining.mithril(), mining.gemstone(), mining.glacite()};
		float cy = top;
		for (int i = 0; i < kinds.length; i++) {
			PowderProgress.Kind kind = kinds[i];
			boolean hover = hovered(left, cy, sideW, 46);
			SignatureLook.control(graphics, left, cy, sideW, 46, hover, false);
			String amount = powder[i] >= 1_000_000L ? String.format(Locale.ROOT, "%.2fm", powder[i] / 1_000_000d) : prettyNumber(powder[i]);
			ink(clip(kind.label + " powder", sideW - 22 - inkWidth(amount)), left + 8, cy + 7, kind.color);
			inkRight(amount, left + sideW - 8, cy + 7, TEXT);
			bar(left + 8, cy + 21, sideW - 16, powder[i] / (float) kind.cap, kind.color);
			small("SkyBlock XP", left + 8, cy + 31, MUTED);
			smallRight(kind.skyblockXp(powder[i]) + " / " + kind.skyblockXp(kind.cap), left + sideW - 8, cy + 31, TEXT);
			if (hover) {
				tooltip = prettyNumber(powder[i]) + " " + kind.label.toLowerCase(Locale.ROOT) + " powder earned, spent included\n"
					+ (powder[i] >= kind.cap ? "Gives no more SkyBlock XP" : prettyNumber(kind.cap - powder[i]) + " more until it stops giving SkyBlock XP");
			}
			cy += 46 + GAP;
		}

		float legendH = 4 * 13 + 12;
		float legendY = bottom - legendH;
		if (legendY - GAP - cy > 60) {
			panel(left, legendY, sideW, legendH);
			String[] names = {"Maxed", "Can go higher", "Pickaxe ability", "Locked"};
			int[] colors = {PERK_MAXED, PERK_OPEN, PERK_ABILITY, MUTED};
			for (int i = 0; i < names.length; i++) {
				float ly = legendY + 7 + i * 13;
				roundedFine(left + 8, ly + 1, 7, 7, 1.5f, colors[i]);
				small(names[i], left + 21, ly + 1, TEXT);
			}
		} else {
			legendY = bottom + GAP;
		}
		float perkH = legendY - GAP - cy;
		if (perkH < 40) {
			return;
		}
		panel(left, cy, sideW, perkH);
		int level = mining.perk(shown);
		ink(clip(perkName(shown), sideW - 16), left + 8, cy + 8, TEXT);
		String state = level <= 0 ? "Locked" : pickaxeAbility(shown) ? "Pickaxe ability" : perkMaxed(shown, level) ? "Level " + level + ", maxed" : "Level " + level + " of " + perkMax(shown);
		small(state, left + 8, cy + 21, perkColor(shown, level));
		float ty = cy + 36;
		for (String row : wrap(perkDesc(shown), sideW - 16)) {
			if (ty + 10 > cy + perkH) {
				break;
			}
			small(row, left + 8, ty, SignatureLook.SOFT);
			ty += 11;
		}
	}

	private static final int PERK_MAXED = 0xFF4DE3E8;
	private static final int PERK_OPEN = 0xFF5FDC8C;
	private static final int PERK_ABILITY = 0xFFFFB14D;

	private static int perkColor(String id, int level) {
		return level <= 0 ? MUTED : pickaxeAbility(id) ? PERK_ABILITY : perkMaxed(id, level) ? PERK_MAXED : PERK_OPEN;
	}

	private List<String> wrap(String text, float max) {
		List<String> out = new ArrayList<>();
		String line = "";
		for (String word : text.split(" ")) {
			String longer = line.isEmpty() ? word : line + " " + word;
			if (!line.isEmpty() && smallWidth(longer) > max) {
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
		String id = row < HOTM_TREE.length ? HOTM_TREE[row][col] : null;
		return GLASS.equals(id) ? null : id;
	}

	/**
	 * The tree as the game lays it out, each perk with its icon and level, and lines between
	 * neighbours that light up when both are unlocked. Returns the hovered perk, else the peak.
	 */
	private String drawHotmTree(float x, float y, float w, float h, Mining mining) {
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
				levels[row][col] = id == null ? 0 : mining.perk(id);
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
					if (perkAt(row, col + 1) != null) {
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
			small(tier, x, y + (row + 0.5f) * stepY - 4, rows - row <= mining.hotm() ? TEXT : MUTED);
			for (int col = 1; col <= cols; col++) {
				String id = perkAt(row, col);
				if (id == null) {
					continue;
				}
				int level = levels[row][col];
				float bx = ox + (col - 0.5f) * stepX - boxW * 0.5f;
				float by = y + (row + 0.5f) * stepY - boxH * 0.5f;
				boolean hover = hovered(bx, by, boxW, boxH);
				float[] b = GuiDraw.snap(graphics, bx, by, boxW, boxH);
				int edge = level <= 0 ? hover ? MUTED : SignatureLook.LINE_HOT : perkColor(id, level);
				roundedFine(b[0], b[1], b[2], b[3], CONTROL_R, hover ? SignatureLook.LINE_HOT : SignatureLook.PICKED);
				GuiDraw.hairline(graphics, b[0], b[1], b[2], b[3], CONTROL_R, edge);
				float icon = Math.min(16f, boxH - 4f);
				boolean number = level > 0 && !pickaxeAbility(id) && boxW >= icon + 20;
				String text = String.valueOf(level);
				float textW = number ? inkWidth(text) + 3 : 0;
				float ix = bx + (boxW - icon - textW) * 0.5f;
				paintItem(new ItemStack(perkIcon(id, level)), ix, by + (boxH - icon) * 0.5f, icon, false);
				if (number) {
					ink(text, ix + icon + 3, middle(by, boxH), TEXT);
				}
				if (hover) {
					shown = id;
				}
			}
		}
		return shown;
	}

	private void drawCollections(float x, float y, float w, float h, Profile profile) {
		List<Collection> collections = profile.collections();
		if (collections.isEmpty()) {
			message("No collections on this profile.", x, y);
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
		Map<String, List<Collection>> grouped = new HashMap<>();
		for (Collection collection : collections) {
			grouped.computeIfAbsent(collection.type(), ignored -> new ArrayList<>()).add(collection);
		}
		float totalH = 0f;
		for (String type : ProfileViewer.COLLECTION_TYPES) {
			List<Collection> group = grouped.get(type);
			if (group != null) {
				totalH += headerH + (float) Math.ceil(group.size() / (double) columns) * rowH;
			}
		}
		limitScroll(totalH - gridH);
		boolean clip = GuiDraw.scissor(graphics, left, top, gridW, gridH);
		float cursor = top - listScroll;
		for (String type : ProfileViewer.COLLECTION_TYPES) {
			List<Collection> group = grouped.get(type);
			if (group == null) {
				continue;
			}
			if (cursor + headerH > top && cursor < top + gridH) {
				sectionTitle(left, cursor + 2, gridW, collectionTypeIcon(type), COLLECTION_NAMES.get(type));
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
				Collection collection = group.get(i);
				boolean hover = hovered(cx, cy, cardW, cardH)
					&& hovered(left, top, gridW, gridH);
				card(cx, cy, cardW, cardH, hover, hover);
				ItemStack icon = collectionIcon(collection.id());
				paintItem(icon, cx + 8, cy + 9, 18, false);
				ink(clip(collection.name(), cardW - 40), cx + 32, cy + 8, MUTED);
				ink(compact(collection.amount()), cx + 32, cy + 20, collection.maxed() ? GOLD : TEXT);
				if (hover) {
					hoverStack = icon;
					tooltip = collection.name()
						+ (collection.maxed() ? "  (maxed)" : "")
						+ "\n" + prettyNumber(collection.amount()) + " collected";
				}
			}
			cursor += rowH;
		}
		if (clip) {
			GuiDraw.disableScissor(graphics);
		}
	}

	private void drawPets(float x, float y, float w, float h, Profile profile) {
		List<Pet> pets = profile.pets();
		if (pets.isEmpty()) {
			message("No pets on this profile.", x, y);
			return;
		}
		for (Pet pet : pets) {
			SkyblockLore.request(petLoreId(pet));
		}
		Pet active = activePet(pets);
		Pet shown = selectedPet >= 0 && selectedPet < pets.size() ? pets.get(selectedPet) : active != null ? active : pets.get(0);
		float previewW = 200;
		float pad = 10;
		float px = x + pad;
		float py = y + pad;
		float ph = h - pad * 2;
		card(px, py, previewW, ph, false, false);
		ItemStack icon = petStack(shown);
		paintItem(icon, px + (previewW - 64) * 0.5f, py + 22, 64, false);
		ink(clip(shown.name(), previewW - 16), px + 10, py + 98, TEXT);
		ink(shown.tier() + "  " + shown.level(), px + 10, py + 114, tierColor(shown.tier()));
		if (shown.active()) {
			ink("Active", px + 10, py + 130, ACC);
		}
		if (hovered(px, py, previewW, ph)) {
			hoverStack = icon;
		}

		float gx = px + previewW + 10;
		float gw = w - previewW - pad * 3;
		int cols = Math.max(4, (int) (gw / 44f));
		float cell = Math.min(42f, gw / cols);
		int start = (int) (listScroll / cell) * cols;
		int visible = cols * Math.max(1, (int) (ph / cell));
		limitScroll((float) Math.ceil(pets.size() / (double) cols) * cell - ph);
		for (int i = start; i < pets.size() && i < start + visible; i++) {
			Pet pet = pets.get(i);
			float cx = gx + (i - start) % cols * cell;
			float cy = py + (i - start) / cols * cell;
			boolean on = shown == pet;
			boolean hover = hovered(cx, cy, cell - 3, cell - 3);
			card(cx, cy, cell - 3, cell - 3, on || hover, on);
			roundedFine(cx + 4, cy + cell - 6, cell - 11, 1.5f, 0.75f, tierColor(pet.tier()));
			ItemStack stack = petStack(pet);
			paintItem(stack, cx + 5, cy + 3, cell - 16, false);
			ink(String.valueOf(pet.level()), cx + 5, cy + cell - 17, TEXT);
			if (hover) {
				hoverStack = stack;
			}
			int index = i;
			hit(cx, cy, cell - 3, cell - 3, () -> selectedPet = index);
		}
	}

	private static final String[] SHARD_SORTS = {"Cheapest", "Buy order", "Rarity", "Name"};
	private static final List<String> RARITY_ORDER = List.of("COMMON", "UNCOMMON", "RARE", "EPIC", "LEGENDARY");

	/** Attribute shards: what's maxed, what's left and what finishing each costs on the Bazaar. Left click runs /bz. */
	private void drawShards(float x, float y, float w, float h, Profile profile) {
		List<Row> all = AttributeShards.rows(profile.id());
		if (all == null) {
			message("Loading shard prices...", x, y);
			return;
		}
		if (!AttributeShards.has(profile.id())) {
			message("No attribute data on this profile.", x, y);
			return;
		}
		float viewX = x + 10;
		viewX = toggleChip(viewX, y + 8, "All shards", !shardByClass, () -> { shardByClass = false; listScroll = 0f; });
		toggleChip(viewX, y + 8, "Dungeon priority", shardByClass, () -> { shardByClass = true; listScroll = 0f; });
		y += 24;
		h -= 24;
		if (shardByClass) {
			drawClassShards(x, y, w, h, profile, all);
			return;
		}
		int maxed = 0;
		int started = 0;
		double toFinish = 0;
		for (Row row : all) {
			if (row.maxed()) {
				maxed++;
				continue;
			}
			if (row.used() + row.owned() > 0) {
				started++;
			}
			if (row.priced()) {
				toFinish += row.instant();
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
			card(sx, top, statW, 34, false, false);
			small(stats[i][0], sx + 8, top + 6, MUTED);
			ink(stats[i][1], sx + 8, top + 18, i == 0 ? GOLD : TEXT);
		}
		top += 42;

		// Missing / All, then the sort.
		float cx = left;
		cx = toggleChip(cx, top, "Missing", !shardShowAll, () -> { shardShowAll = false; listScroll = 0f; });
		cx = toggleChip(cx, top, "All", shardShowAll, () -> { shardShowAll = true; listScroll = 0f; });
		cx += 10;
		for (int i = 0; i < SHARD_SORTS.length; i++) {
			int index = i;
			cx = toggleChip(cx, top, SHARD_SORTS[i], shardSort == i, () -> { shardSort = index; listScroll = 0f; });
		}
		smallRight("Left click: /bz", left + innerW, middle(top, 18), MUTED);
		top += 26;

		List<Row> rows = shardView(all);
		if (rows.isEmpty()) {
			ink("Every attribute is maxed.", left, top + 4, GOLD);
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
		limitScroll(totalH - gridH);
		boolean clip = GuiDraw.scissor(graphics, left - 2, top, innerW + 4, gridH);
		for (int i = 0; i < rows.size(); i++) {
			float bx = left + (i % columns) * (cardW + gap);
			float by = top + (i / columns) * rowH - listScroll;
			if (by + cardH < top || by > top + gridH) {
				continue;
			}
			Row row = rows.get(i);
			Shard shard = row.shard();
			boolean hover = hovered(bx, by, cardW, cardH) && hovered(left, top, innerW, gridH);
			card(bx, by, cardW, cardH, hover, hover);
			String cost = cost(row);
			ink(clip(shard.name(), cardW - inkWidth(cost) - 22), bx + 8, by + 7, tierColor(shard.rarity()));
			inkRight(cost, bx + cardW - 8, by + 7, row.maxed() ? GOLD : TEXT);
			String sub = shard.attribute() + "  " + shard.rarity().charAt(0) + shard.rarity().substring(1).toLowerCase(Locale.ROOT);
			small(clip(sub, cardW - 16), bx + 8, by + 20, MUTED);
			int have = Math.min(shard.need(), row.used() + row.owned());
			float barW = cardW - 16;
			track(bx + 8, by + 33, barW, barW * have / shard.need(), row.maxed() ? GOLD : ACC);
			small(have + " / " + shard.need(), bx + 8, by + 39, MUTED);
			if (hover) {
				StringBuilder tip = new StringBuilder(shard.name() + "  (" + shard.attribute() + ")");
				tip.append("\nConsumed ").append(row.used()).append(" of ").append(shard.need());
				tip.append("\n").append(row.owned()).append(" unused in the hunting box");
				if (row.maxed()) {
					tip.append("\nMaxed");
				} else {
					tip.append(leftToBuy(row)).append("\nLeft click: /bz ").append(shard.name());
				}
				tooltip = tip.toString();
			}
			if (!row.maxed()) {
				hit(bx, by, cardW, cardH, () -> openBazaar(shard));
			}
		}
		if (clip) {
			GuiDraw.disableScissor(graphics);
		}
	}

	private static String cost(Row row) {
		return row.maxed() ? "Maxed" : row.priced() ? compact(row.instant()) : "Not on Bazaar";
	}

	/** The tooltip lines on what finishing an attribute still costs. */
	private static String leftToBuy(Row row) {
		return "\n" + row.left() + " to go: " + (row.priced() ? prettyCoins(row.instant()) + " instant buy" : "not enough on the Bazaar")
			+ (Double.isNaN(row.order()) ? "" : "\n" + prettyCoins(row.order()) + " by buy order");
	}

	private void openBazaar(Shard shard) {
		if (minecraft.player != null) {
			minecraft.player.connection.sendCommand("bz " + shard.name());
		}
	}

	/** One line of the dungeon priority list. */
	private record ClassShard(Row row, String effect, int priority) {
	}

	private List<Row> classShardsOf;
	private int classShardsFor = -1;
	private List<ClassShard> classShards = List.of();

	/** The dungeon shards for a class: highest priority first, then missing before maxed, then cheapest. */
	private List<ClassShard> classShards(List<Row> all, int dungeonClass) {
		if (all == classShardsOf && dungeonClass == classShardsFor) {
			return classShards;
		}
		Map<String, Row> byId = new HashMap<>();
		for (Row row : all) {
			byId.put(row.shard().bazaarId(), row);
		}
		List<ClassShard> out = new ArrayList<>();
		for (DungeonShards.Entry entry : DungeonShards.ENTRIES) {
			Row row = byId.get(entry.bazaarId());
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
	private void drawClassShards(float x, float y, float w, float h, Profile profile, List<Row> all) {
		List<String> classes = DungeonShards.CLASSES;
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
			cx = toggleChip(cx, top, classes.get(i), current == i, () -> { shardClass = index; listScroll = 0f; });
		}
		String credit = "Priorities by kix0n";
		if (left + innerW - smallWidth(credit) > cx + 6) {
			smallRight(credit, left + innerW, middle(top, 18), MUTED);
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
		limitScroll(totalH - listH);
		boolean inList = hovered(left, top, innerW, listH);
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
			ink(title, left, cursor + 5, priority == 0 ? MUTED : TEXT);
			smallRight(done + " / " + (end - start) + " maxed", left + innerW, cursor + 6, done == end - start ? GOLD : MUTED);
			cursor += headH;
			for (int i = start; i < end; i++) {
				float bx = left + ((i - start) % columns) * (cardW + gap);
				float by = cursor + ((i - start) / columns) * (cardH + gap);
				if (by + cardH <= top || by >= top + listH) {
					continue;
				}
				ClassShard entry = shards.get(i);
				Row row = entry.row();
				Shard shard = row.shard();
				boolean hover = inList && hovered(bx, by, cardW, cardH);
				card(bx, by, cardW, cardH, hover, hover);
				GuiDraw.icon(graphics, font, row.maxed() ? MenuFont.CHECK : MenuFont.CROSS, bx + 7, by + cardH / 2f - 8, 1.7f, row.maxed() ? GREEN : 0xFFFF6B6B);
				float textX = bx + 28;
				int have = Math.min(shard.need(), row.used() + row.owned());
				String cost = cost(row);
				String progress = have + " / " + shard.need();
				float right = bx + cardW - 8;
				ink(clip(shard.name(), right - inkWidth(cost) - 8 - textX), textX, by + 7, tierColor(shard.rarity()));
				inkRight(cost, right, by + 7, row.maxed() ? GOLD : TEXT);
				small(clip(entry.effect(), right - smallWidth(progress) - 8 - textX), textX, by + 21, MUTED);
				smallRight(progress, right, by + 21, MUTED);
				if (hover) {
					tooltip = shard.name() + "  (" + shard.attribute() + ")\nLevel 10: " + entry.effect()
						+ "\nConsumed " + row.used() + " of " + shard.need() + ", " + row.owned() + " unused in the hunting box"
						+ (row.maxed() ? "" : leftToBuy(row)) + "\nLeft click: /bz " + shard.name();
				}
				// Only the part inside the list, so a card scrolled under the class chips can't take their clicks.
				float hitTop = Math.max(by, top);
				hit(bx, hitTop, cardW, Math.min(by + cardH, top + listH) - hitTop, () -> openBazaar(shard));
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

	private List<Row> shardViewOf;
	private List<Row> shardViewRows = List.of();
	private boolean shardViewAll;
	private int shardViewSort = -1;

	/** The shard cards to show, filtered and sorted; worked out again only when the rows, filter or sort change. */
	private List<Row> shardView(List<Row> all) {
		if (all == shardViewOf && shardViewAll == shardShowAll && shardViewSort == shardSort) {
			return shardViewRows;
		}
		Comparator<Row> order = switch (shardSort) {
			case 1 -> Comparator.comparingDouble(r -> Double.isNaN(r.order()) ? Double.MAX_VALUE : r.order());
			case 2 -> Comparator.comparingInt((Row r) -> -RARITY_ORDER.indexOf(r.shard().rarity()))
				.thenComparingDouble(r -> r.priced() ? r.instant() : Double.MAX_VALUE);
			case 3 -> Comparator.comparing(r -> r.shard().name().toLowerCase(Locale.ROOT));
			default -> Comparator.comparingDouble(r -> r.priced() ? r.instant() : Double.MAX_VALUE);
		};
		shardViewOf = all;
		shardViewAll = shardShowAll;
		shardViewSort = shardSort;
		shardViewRows = all.stream()
			.filter(row -> shardShowAll || !row.maxed())
			.sorted(Comparator.comparing(Row::maxed).thenComparing(order))
			.toList();
		return shardViewRows;
	}

	/** A chip that stays lit while {@code on}; returns the x after it. */
	private float toggleChip(float x, float y, String label, boolean on, Runnable click) {
		return chipButton(x, y, 18, label, on, SignatureLook.SOFT, click) + 4;
	}

	private float chipButton(float x, float y, float h, String label, boolean on, int hoverColor, Runnable click) {
		float w = inkWidth(label) + 14;
		boolean hover = hovered(x, y, w, h);
		SignatureLook.control(graphics, x, y, w, h, hover, on);
		ink(label, x + 7, middle(y, h), on ? TEXT : hover ? hoverColor : MUTED);
		hit(x, y, w, h, click);
		return x + w;
	}

	/** Kuudra clears and best wave per tier, faction reputation, Dojo scores, minibosses and the Matriarch. */
	private void drawKuudra(float x, float y, float w, float h, Profile profile) {
		KuudraData.Info info = KuudraData.info(profile.id());
		if (!info.any()) {
			message("No Crimson Isle data on this profile.", x, y);
			return;
		}
		float left = x + PAD;
		float top = y + PAD;
		float innerW = w - PAD * 2;

		sectionTitle(left, top, innerW, Items.FIRE_CHARGE, "Kuudra");
		inkRight(prettyNumber(info.totalClears()) + " runs", left + innerW, top + 3, MUTED);
		top += 20;

		// One card per tier, the highest one with clears marked.
		int highest = -1;
		for (int i = 0; i < info.clears().length; i++) {
			if (info.clears()[i] > 0) {
				highest = i;
			}
		}
		int tiers = KuudraData.TIERS.length;
		float gap = 6;
		float tierW = (innerW - gap * (tiers - 1)) / tiers;
		float tierH = 46;
		for (int i = 0; i < tiers; i++) {
			float tx = left + i * (tierW + gap);
			boolean top1 = i == highest;
			card(tx, top, tierW, tierH, false, top1);
			small(KuudraData.TIERS[i][1], tx + 8, top + 6, top1 ? 0xFFFF8A6A : MUTED);
			ink(prettyNumber(info.clears()[i]), tx + 8, top + 18, top1 ? GOLD : TEXT);
			int wave = info.bestWave()[i];
			small(wave > 0 ? "Best wave " + wave : "No waves", tx + 8, top + 32, MUTED);
			if (hovered(tx, top, tierW, tierH)) {
				tooltip = KuudraData.TIERS[i][1] + " Kuudra\n" + prettyNumber(info.clears()[i]) + " completions"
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
		sectionTitle(left, top, leftW, Items.BLAZE_ROD, "Faction");
		top += 20;
		float factionH = 46;
		card(left, top, leftW, factionH, false, false);
		double best = Math.max(Math.abs(info.mages()), Math.abs(info.barbarians()));
		top = factionRow(left, top + 6, leftW, "Mages", info.mages(), best, info.faction(), 0xFFB26BFF);
		factionRow(left, top + 2, leftW, "Barbarians", info.barbarians(), best, info.faction(), 0xFFFF6B4A);
		top = colTop + 20 + factionH + 12;

		// Minibosses and the Matriarch.
		sectionTitle(left, top, leftW, Items.MAGMA_CREAM, "Recent minibosses");
		top += 20;
		float bossesH = Math.max(info.minibosses().size() * 13 + 28, y + h - PAD - top);
		panel(left, top, leftW, bossesH);
		float bossH = Mth.clamp((bossesH - 28) / Math.max(1, info.minibosses().size()), 13f, 22f);
		top += 7;
		if (info.minibosses().isEmpty()) {
			small("None killed yet", left + 8, top, MUTED);
			top += 14;
		}
		for (String boss : info.minibosses()) {
			ink(clip(boss, leftW - 16), left + 8, middle(top, bossH), TEXT);
			top += bossH;
		}
		top += 4;
		small("Matriarch: " + info.pearls() + (info.pearls() == 1 ? " pearl" : " pearls") + " last time", left + 8, top, MUTED);

		// Dojo.
		float dy = colTop;
		sectionTitle(rx, dy, rightW, Items.IRON_SWORD, "Dojo");
		inkRight(prettyNumber(info.dojoTotal()) + " points", rx + rightW, dy + 3, MUTED);
		dy += 20;
		int tests = KuudraData.DOJO.length;
		float dojoH = Math.max(tests * 16f + 8, y + h - PAD - dy);
		float lineH = Math.min(26f, (dojoH - 8) / tests);
		card(rx, dy, rightW, dojoH, false, false);
		dy += 4;
		float timeW = 44;
		for (int i = 0; i < tests; i++) {
			int points = info.dojoPoints()[i];
			String name = KuudraData.DOJO[i][1];
			String score = prettyNumber(points);
			String time = clock(info.dojoTimeMs()[i]);
			float my = middle(dy, lineH);
			ink(name, rx + 8, my, points > 0 ? TEXT : MUTED);
			inkRight(score, rx + rightW - 8 - timeW, my, points >= 1000 ? GOLD : TEXT);
			inkRight(time, rx + rightW - 8, my, MUTED);
			if (hovered(rx, dy, rightW, lineH)) {
				tooltip = name + "\nBest score: " + score + (info.dojoTimeMs()[i] > 0 ? "\nTime: " + time : "");
			}
			dy += lineH;
		}
	}

	/** One faction line with its reputation and a bar against the higher of the two; returns the y after it. */
	private float factionRow(float x, float y, float w, String name, double rep, double best, String faction, int color) {
		boolean selected = name.equalsIgnoreCase(faction);
		ink(name, x + 8, y, selected ? color : MUTED);
		inkRight(String.format(Locale.ROOT, "%,.0f", rep), x + w - 8, y, selected ? TEXT : MUTED);
		float barW = w - 16;
		track(x + 8, y + 12, barW, rep > 0 ? (float) (barW * Math.min(1.0, rep / best)) : 0f, selected ? color : MUTED);
		return y + 19;
	}

	private void drawGear(float x, float y, float w, float h, Snapshot snap, Profile profile) {
		Extras extras = profile.extras();
		if (profile.armor().vacant() && extras.vacant()) {
			message(ProfileViewer.itemsLoading() ? "Loading gear..." : "Gear is hidden or empty.", x, y);
			return;
		}
		float modelW = Mth.clamp((w - PAD * 2) * 0.30f, 110f, 200f);
		float modelX = x + PAD;
		panel(modelX, y + PAD, modelW, h - PAD * 2);
		float gearX = modelX + modelW + GAP;
		panel(gearX, y + PAD, x + w - PAD - gearX, h - PAD * 2);
		float rx = gearX + 10;
		float rw = x + w - PAD - 10 - rx;
		int hovered = -1;

		// Right side first so a hovered wardrobe set can be previewed on the model.
		float cy = y + PAD + 9;
		float gap = 4f;
		slot = Mth.clamp(Math.min((rw - 8 * gap) / 9f, (h - 130) / 5f - gap), 16f, 40f);
		float step = slot + gap;
		small("Wearing", rx, cy, MUTED);
		float eqX = rx + 4 * step + 14;
		small("Equipment", eqX, cy, MUTED);
		cy += 11;
		for (int i = 0; i < 4; i++) {
			drawSlot(rx + i * step, cy, profile.armor().at(3 - i));
			drawSlot(eqX + i * step, cy, extras.equipment().at(i));
		}
		cy += slot + 10;

		boolean hasEquipWardrobe = !extras.equipmentWardrobe().vacant();
		boolean showLoadouts = equipPage == -2 && !extras.loadouts().isEmpty();
		boolean showEquip = hasEquipWardrobe && equipPage == -1;
		float tabX = paneChip(rx, cy - 2, "Wardrobe", !showEquip && !showLoadouts, () -> equipPage = 0);
		if (hasEquipWardrobe) {
			tabX = paneChip(tabX, cy - 2, "Equipment Wardrobe", showEquip, () -> equipPage = -1);
		}
		if (!extras.loadouts().isEmpty()) {
			paneChip(tabX, cy - 2, "Loadouts", showLoadouts, () -> {
				equipPage = -2;
				listScroll = 0f;
			});
		}
		if (showLoadouts) {
			Loadout over = drawLoadouts(rx, cy + 22, rw, y + h - PAD - 8 - (cy + 22), profile);
			drawGearModel(modelX, y, modelW, h, snap, over == null ? gearOf(profile.armor()) : loadoutGear(profile, over), over == null ? "Wearing now" : loadoutName(over));
			return;
		}
		Bag bag = showEquip ? extras.equipmentWardrobe() : extras.wardrobe();
		int pages = Math.max(1, (int) Math.ceil(bag.size() / 36.0));
		wardrobePage = Mth.clamp(wardrobePage, 0, pages - 1);
		if (pages > 1) {
			float px = rx + rw;
			for (int i = pages - 1; i >= 0; i--) {
				String label = String.valueOf(i + 1);
				float pw = inkWidth(label) + 12;
				px -= pw;
				int page = i;
				pageChip(px, cy - 2, pw, label, i == wardrobePage, () -> wardrobePage = page);
				px -= 3;
			}
		}
		cy += 30;
		int worn = showEquip ? extras.equipmentSlot() : extras.wardrobeSlot();
		int equippedCol = worn > 0 && (worn - 1) / 9 == wardrobePage ? (worn - 1) % 9 : -1;
		for (int col = 0; col < 9; col++) {
			float sx = rx + col * step;
			float colH = 4 * step - gap;
			boolean over = hovered(sx - 1, cy - 1, slot + 2, colH + 2);
			if (col == equippedCol) {
				roundedFine(sx - 2, cy - 2, slot + 4, colH + 4, CONTROL_R, StageUi.TILE_SEL);
				StageUi.dot(graphics, sx + slot * 0.5f, cy + colH + 6);
			} else if (over) {
				roundedFine(sx - 2, cy - 2, slot + 4, colH + 4, CONTROL_R, 0x0CFFFFFF);
			}
			if (over && !showEquip) {
				hovered = col;
			}
			for (int row = 0; row < 4; row++) {
				SlotItem item = bag.at(wardrobePage * 36 + row * 9 + col);
				if (col == equippedCol && item.empty()) {
					item = showEquip ? extras.equipment().at(row) : profile.armor().at(3 - row);
				}
				drawSlot(sx, cy + row * step, item);
			}
			inkCentered(String.valueOf(wardrobePage * 9 + col + 1), sx, slot, cy - 11, col == equippedCol ? TEXT : MUTED);
		}

		// Model: the hovered wardrobe set, otherwise what they wear now.
		PlayerPreview.Gear gear = gearOf(profile.armor());
		String caption = "Wearing now";
		if (hovered >= 0 && hovered != equippedCol) {
			int base = wardrobePage * 36 + hovered;
			Bag w4 = extras.wardrobe();
			gear = new PlayerPreview.Gear(stackOf(w4.at(base)), stackOf(w4.at(base + 9)), stackOf(w4.at(base + 18)), stackOf(w4.at(base + 27)));
			caption = "Wardrobe slot " + (wardrobePage * 9 + hovered + 1);
		}
		drawGearModel(modelX, y, modelW, h, snap, gear, caption);
	}

	/** One saved set of a wardrobe; what's worn of it isn't in the wardrobe, so that comes from {@code worn}. */
	private static SlotItem setPiece(Bag wardrobe, int set, int row, boolean on, SlotItem worn) {
		SlotItem item = wardrobe.at(set <= 0 ? -1 : (set - 1) / 9 * 36 + row * 9 + (set - 1) % 9);
		return set > 0 && on && item.empty() ? worn : item;
	}

	private static SlotItem loadoutArmor(Profile profile, Loadout loadout, int row) {
		Extras extras = profile.extras();
		return setPiece(extras.wardrobe(), loadout.armor(), row, loadout.armor() == extras.wardrobeSlot(), profile.armor().at(3 - row));
	}

	private static PlayerPreview.Gear loadoutGear(Profile profile, Loadout loadout) {
		return new PlayerPreview.Gear(stackOf(loadoutArmor(profile, loadout, 0)), stackOf(loadoutArmor(profile, loadout, 1)),
			stackOf(loadoutArmor(profile, loadout, 2)), stackOf(loadoutArmor(profile, loadout, 3)));
	}

	private static String loadoutName(Loadout loadout) {
		return loadout.name().isBlank() ? "Loadout " + loadout.id() : loadout.name();
	}

	/** The saved loadouts as cards: armor, equipment and pet, with the power stone and tuning. Returns the hovered one. */
	private Loadout drawLoadouts(float x, float y, float w, float h, Profile profile) {
		List<Loadout> loadouts = profile.extras().loadouts();
		Extras extras = profile.extras();
		int cols = w >= 380f ? 2 : 1;
		float gap = 6f;
		float cardW = (w - gap * (cols - 1)) / cols;
		float size = Mth.clamp((cardW - 16f - 7 * 2f - 2 * 7f) / 9f, 12f, 24f);
		float cardH = size + 29f;
		float totalH = (loadouts.size() + cols - 1) / cols * (cardH + gap) - gap;
		limitScroll(totalH - h);
		int pointer = pointerX;
		if (!hovered(x, y, w, h)) {
			pointerX = -10000;
		}
		Loadout hovered = null;
		float kept = slot;
		slot = size;
		boolean clip = GuiDraw.scissor(graphics, x - 3, y, w + 6, h);
		for (int i = 0; i < loadouts.size(); i++) {
			Loadout loadout = loadouts.get(i);
			float cx = x + i % cols * (cardW + gap);
			float cy = y + i / cols * (cardH + gap) - listScroll;
			if (cy + cardH < y || cy > y + h) {
				continue;
			}
			boolean over = hovered(cx, cy, cardW, cardH);
			if (over) {
				hovered = loadout;
			}
			card(cx, cy, cardW, cardH, over, false);
			List<String> facts = new ArrayList<>();
			if (!loadout.power().isBlank()) {
				facts.add(ItemValue.title(loadout.power()));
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
			String name = clip(loadoutName(loadout), cardW * 0.5f);
			ink(name, cx + 8, cy + 7, TEXT);
			String fact = clip(String.join("  ", facts), cardW - 28 - inkWidth(name));
			inkRight(fact, cx + cardW - 8, cy + 7, MUTED);
			float sx = cx + 8;
			float sy = cy + 21;
			for (int row = 0; row < 4; row++) {
				drawSlot(sx, sy, loadoutArmor(profile, loadout, row));
				sx += size + 2;
			}
			sx += 5;
			for (int row = 0; row < 4; row++) {
				drawSlot(sx, sy, setPiece(extras.equipmentWardrobe(), loadout.equipment(), row,
					loadout.equipment() == extras.equipmentSlot(), extras.equipment().at(row)));
				sx += size + 2;
			}
			sx += 5;
			drawSlot(sx, sy, SlotItem.empty(0));
			for (Pet pet : profile.pets()) {
				if (!loadout.pet().isBlank() && loadout.pet().equals(pet.uid())) {
					ItemStack icon = petStack(pet);
					paintItem(icon, sx + 1.5f, sy + 1.5f, size - 3f, false);
					if (hovered(sx, sy, size, size)) {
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
		pointerX = pointer;
		return hovered;
	}

	/** The Gear page's model column. */
	private void drawGearModel(float modelX, float y, float modelW, float h, Snapshot snap, PlayerPreview.Gear gear, String caption) {
		drawModel(modelX, y + PAD, modelW, h - PAD * 2, y + PAD + 8, h - PAD * 2 - 34, gear, snap);
		inkCentered(caption, modelX, modelW, y + h - PAD - 17, MUTED);
	}

	private void drawItems(float x, float y, float w, float h, Profile profile) {
		if (profile.inventory().vacant() && profile.ender().isEmpty() && profile.backpacks().isEmpty() && profile.extras().vacant()) {
			message(ProfileViewer.itemsLoading() ? "Loading inventory..." : "Inventory is hidden or empty.", x, y);
			return;
		}
		panel(x + PAD, y + PAD, w - PAD * 2, h - PAD * 2);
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
			float cw = inkWidth(label) + 14 + 5;
			if (chipX + cw > x + w - 4) {
				chipX = x + 8;
				chipY += 20;
			}
			chipX = paneChip(chipX, chipY, label, candidate.name().equals(paneName), () -> {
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

		List<Bag> pages = pane.pages();
		boolean accessories = "Accessories".equals(paneName);
		float rowH = 0f;
		if (pages.size() > 1) {
			float px = x + 8;
			for (int i = 0; i < pages.size(); i++) {
				String digits = accessories ? "" : pages.get(i).name().replaceAll("\\D+", "");
				String label = digits.isEmpty() ? String.valueOf(i + 1) : digits;
				float pw = inkWidth(label) + 12;
				if (px + pw > x + w - 120 && px > x + 8) {
					px = x + 8;
					rowY += 19;
				}
				int page = i;
				pageChip(px, rowY, pw, label, i == itemPage, () -> {
					itemPage = page;
					listScroll = 0f;
				});
				px += pw + 3;
			}
			rowH = 20f;
		}
		if (accessories) {
			Extras extras = profile.extras();
			String mp = prettyNumber(extras.magicalPower());
			float vx = x + w - 10 - inkWidth(mp);
			ink(mp, vx, middle(rowY, 16), 0xFFE7B0FF);
			smallRight("Magical power", vx - 6, middle(rowY, 16) + 1, MUTED);
			hit(vx - 90, rowY, x + w - vx + 90, 16, () -> { });
			if (hovered(vx - 90, rowY, x + w - vx + 90, 16)) {
				tooltip = "Magical power " + mp + "\nSelected power: " + (extras.selectedPower().isBlank() ? "none" : ItemValue.title(extras.selectedPower()));
			}
			rowH = 20f;
		}

		Bag bag = pages.get(Math.clamp(itemPage, 0, pages.size() - 1));
		boolean playerInv = "Inventory".equals(paneName);
		boolean armor = playerInv && !profile.armor().vacant();
		int cols = bag.columns();
		int rows = playerInv && bag.size() >= 36 ? 4 : bag.rows();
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
		if (overflow) {
			limitScroll(gridH - availH);
		}
		float gridY = overflow ? top - listScroll : top + Math.max(0f, (availH - gridH) * 0.35f);
		boolean clip = GuiDraw.scissor(graphics, x, top - 1, w, availH + 2);
		if (armor) {
			float armorY = gridY + (gridH - 4 * step + gap) * 0.5f;
			for (int i = 0; i < 4; i++) {
				drawSlot(gridX, armorY + i * step, profile.armor().at(3 - i));
			}
			gridX += slot + armorGap;
		}
		if (playerInv && bag.size() >= 36) {
			drawGrid(gridX, gridY, 9, 3, bag, 9);
			drawGrid(gridX, gridY + 3 * step + hotbarGap - gap, 9, 1, bag, 0);
		} else {
			drawGrid(gridX, gridY, cols, rows, bag, 0);
		}
		if (clip) {
			GuiDraw.disableScissor(graphics);
		}
		if (overflow && !hovered(x, top, w, availH)) {
			hoverStack = ItemStack.EMPTY;
		}
	}

	private record Pane(String name, List<Bag> pages) {
	}

	/** Big bags as pages of {@code size} slots, the way the game pages them. */
	private static List<Bag> split(Bag bag, int size) {
		if (bag.size() <= size) {
			return List.of(bag);
		}
		List<Bag> out = new ArrayList<>();
		for (int start = 0; start < bag.size(); start += size) {
			Bag page = new Bag(bag.name(), bag.columns(), List.copyOf(bag.slots().subList(start, Math.min(bag.size(), start + size))));
			if (!page.vacant() || out.isEmpty()) {
				out.add(page);
			}
		}
		return out;
	}

	private static List<Pane> panes(Profile profile) {
		List<Pane> out = new ArrayList<>();
		out.add(new Pane("Inventory", List.of(profile.inventory())));
		if (!profile.ender().isEmpty()) {
			out.add(new Pane("Ender Chest", profile.ender()));
		}
		if (!profile.backpacks().isEmpty()) {
			out.add(new Pane("Backpacks", profile.backpacks()));
		}
		Extras extras = profile.extras();
		for (Bag bag : List.of(extras.accessories(), extras.vault(), extras.quiver(), extras.potions(), extras.fishing())) {
			if (!bag.vacant()) {
				out.add(new Pane(bag.name(), split(bag, 45)));
			}
		}
		for (Bag bag : extras.other()) {
			out.add(new Pane(bag.name(), List.of(bag)));
		}
		return out;
	}

	private float paneChip(float x, float y, String label, boolean on, Runnable click) {
		return chipButton(x, y, 16, label, on, MUTED, click) + 5;
	}

	/** One number of a row of pages. */
	private void pageChip(float x, float y, float w, String label, boolean on, Runnable click) {
		if (on || hovered(x, y, w, 16)) {
			roundedFine(x, y, w, 16, CONTROL_R, on ? StageUi.TILE_SEL : StageUi.CHIP);
		}
		ink(label, x + 6, middle(y, 16), on ? TEXT : MUTED);
		hit(x, y, w, 16, click);
	}

	private void drawGrid(float x, float y, int cols, int rows, Bag bag, int start) {
		for (int row = 0; row < rows; row++) {
			for (int col = 0; col < cols; col++) {
				drawSlot(x + col * (slot + SLOT_GAP), y + row * (slot + SLOT_GAP), bag.at(start + row * cols + col));
			}
		}
	}

	private void drawSlot(float x, float y, SlotItem item) {
		boolean hover = hovered(x, y, slot, slot);
		card(x, y, slot, slot, hover, hover);
		ItemStack stack = stackOf(item);
		if (stack.isEmpty()) {
			return;
		}
		float pad = Math.max(1f, slot * 0.08f);
		paintItem(stack, x + pad, y + pad, slot - pad * 2f, true);
		if (hover) {
			hoverStack = stack;
		}
	}

	private static ItemStack stackOf(SlotItem item) {
		if (item.empty()) {
			return ItemStack.EMPTY;
		}
		String raw = item.id().trim();
		ItemStack stack = ItemIds.resolve(raw.isEmpty() ? item.name() : raw.contains(":") ? raw : "sb:" + raw).stack();
		if (stack == null || stack.isEmpty()) {
			return ItemStack.EMPTY;
		}
		stack = dressed(stack.copy(), item.look());
		stack.setCount(Math.max(1, item.count()));
		List<String> lore = item.lore();
		String loreId = raw.substring(raw.indexOf(':') + 1);
		if (!lore.isEmpty()) {
			ItemText.fromLegacy(item.name(), lore).apply(stack);
		} else if (!loreId.isBlank()) {
			SkyblockLore.request(loreId);
			ItemText text = SkyblockLore.get(loreId);
			if (text != null && text.present()) {
				text.apply(stack);
			} else if (!item.name().isBlank()) {
				ItemText.fromLegacy(item.name(), List.of()).apply(stack);
			}
		}
		return stack;
	}

	/** Gives an item the dye and skin that player put on it (moving, for animated ones). */
	private static ItemStack dressed(ItemStack stack, Look look) {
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

	private PlayerPreview.Gear gearOf(Bag armor) {
		if (armor.vacant()) {
			return PlayerPreview.Gear.none();
		}
		return new PlayerPreview.Gear(stackOf(armor.at(3)), stackOf(armor.at(2)), stackOf(armor.at(1)), stackOf(armor.at(0)));
	}

	private void sectionTitle(float x, float y, float w, Item icon, String title) {
		paintItem(new ItemStack(icon), x, y - 1, 14, false);
		ink(clip(title, w - 18), x + 18, y + 2, TEXT);
	}

	private void paintItem(ItemStack stack, float x, float y, float size, boolean decorations) {
		if (stack.isEmpty() || size <= 1f) {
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

	private void chip(float x, float y, float w, String label, Runnable click) {
		boolean hover = hovered(x, y, w, 18);
		if (hover) {
			roundedFine(x, y, w, 18, CONTROL_R, StageUi.CHIP_HOVER);
		}
		inkCentered(label, x, w, middle(y, 18), hover ? TEXT : MUTED);
		hit(x, y, w, 18, click);
	}

	/** A raised card, lighter when {@code lit}, with an accent edge when {@code edge}. */
	private void card(float x, float y, float w, float h, boolean lit, boolean edge) {
		float radius = Math.min(CONTROL_R, Math.min(w, h) * 0.5f);
		float[] b = GuiDraw.snap(graphics, x, y, w, h);
		roundedFine(b[0], b[1], b[2], b[3], radius, lit ? StageUi.CHIP_HOVER : StageUi.CHIP);
		GuiDraw.hairline(graphics, b[0], b[1], b[2], b[3], radius, edge ? ACC : SignatureLook.LINE);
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
		if (!closing) {
			closing = true;
			queryFocused = false;
		}
	}

	private void load() {
		listScroll = 0f;
		selectedPet = -1;
		hotmTree = -1;
		profileList = false;
		ProfileViewer.load(query);
	}

	private float localX(double mx) {
		return (float) ((mx - viewCx) / viewScale + viewCx);
	}

	private float localY(double my) {
		return (float) ((my - viewCy - viewLift) / viewScale + viewCy);
	}

	private static Item skillIcon(String name) {
		return switch (name) {
			case "Farming" -> Items.WHEAT;
			case "Mining" -> Items.DIAMOND_PICKAXE;
			case "Combat" -> Items.DIAMOND_SWORD;
			case "Foraging" -> Items.JUNGLE_SAPLING;
			case "Fishing" -> Items.FISHING_ROD;
			case "Enchanting" -> Items.ENCHANTING_TABLE;
			case "Alchemy" -> Items.BREWING_STAND;
			case "Taming" -> Items.BONE;
			case "Carpentry" -> Items.CRAFTING_TABLE;
			case "Runecrafting" -> Items.END_CRYSTAL;
			default -> Items.CAKE;
		};
	}

	private static Item slayerIcon(String name) {
		return switch (name) {
			case "Zombie" -> Items.ROTTEN_FLESH;
			case "Spider" -> Items.SPIDER_EYE;
			case "Wolf" -> Items.BONE;
			case "Enderman" -> Items.ENDER_PEARL;
			case "Blaze" -> Items.BLAZE_ROD;
			default -> Items.REDSTONE;
		};
	}

	private static Item classIcon(String name) {
		return switch (name) {
			case "Healer" -> Items.GOLDEN_APPLE;
			case "Mage" -> Items.BLAZE_ROD;
			case "Berserk" -> Items.DIAMOND_AXE;
			case "Archer" -> Items.BOW;
			default -> Items.DIAMOND_CHESTPLATE;
		};
	}

	private static String perkName(String id) {
		return switch (id) {
			case "special_0" -> "Peak of the Mountain";
			case "mining_speed_2" -> "Speedy Mineman";
			case "mining_fortune_2" -> "Fortunate Mineman";
			case "pickaxe_toss" -> "Pickobulus";
			case "daily_effect" -> "Sky Mall";
			case "random_event" -> "Luck of the Cave";
			case "mining_experience" -> "Seasoned Mineman";
			case "fortunate" -> "Gem Lover";
			case "forge_time" -> "Quick Forge";
			case "gifts_from_the_departed" -> "Gifts from the Departed";
			case "hungry_for_more" -> "Dead Man's Chest";
			default -> ItemValue.title(id);
		};
	}

	private static boolean pickaxeAbility(String id) {
		return switch (id) {
			case "mining_speed_boost", "pickaxe_toss", "maniac_miner", "anomalous_desire", "gemstone_infusion", "sheer_force" -> true;
			default -> false;
		};
	}

	private static int perkMax(String id) {
		return switch (id) {
			case "mole" -> 200;
			case "professional" -> 140;
			case "efficient_miner", "mining_experience", "gifts_from_the_departed", "strong_arm", "steady_hand", "eager_adventurer" -> 100;
			case "random_event", "lonesome_miner" -> 45;
			case "subterranean_fisher" -> 40;
			case "old_school", "fortunate", "forge_time", "surveyor", "metal_head", "blockhead", "great_explorer" -> 20;
			case "special_0", "mining_master" -> 10;
			case "mining_speed_boost", "precision_mining", "pickaxe_toss", "daily_effect", "front_loaded", "daily_grind", "daily_powder",
				"anomalous_desire", "maniac_miner", "gemstone_infusion", "sheer_force", "miners_blessing", "mineshaft_mayhem" -> 1;
			default -> 50;
		};
	}

	private static boolean perkMaxed(String id, int level) {
		return level > 0 && level >= perkMax(id);
	}

	private static Item perkIcon(String id, int level) {
		boolean unlocked = level > 0;
		if ("special_0".equals(id)) {
			return unlocked ? Items.REDSTONE_BLOCK : Items.BEDROCK;
		}
		if (pickaxeAbility(id)) {
			return unlocked ? Items.BLAZE_ROD : Items.COAL_BLOCK;
		}
		return !unlocked ? Items.COAL : perkMaxed(id, level) ? Items.DIAMOND : Items.EMERALD;
	}

	private static String perkDesc(String id) {
		return switch (id) {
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
			case "hungry_for_more" -> "More treasure from Frozen Corpses and chests.";
			case "mining_master" -> "Grants Pristine.";
			case "vanguard_seeker" -> "More Vanguard Corpse Mineshafts.";
			case "sheer_force" -> "Pickaxe Ability: extra Mining Spread.";
			default -> "";
		};
	}

	private static final Map<String, String> COLLECTION_NAMES = ProfileViewer.COLLECTION_TYPES.stream().collect(Collectors.toMap(type -> type, ItemValue::title));

	private static Item collectionTypeIcon(String type) {
		return switch (type) {
			case "FARMING" -> Items.WHEAT;
			case "MINING" -> Items.DIAMOND_PICKAXE;
			case "COMBAT" -> Items.DIAMOND_SWORD;
			case "FORAGING" -> Items.OAK_SAPLING;
			case "FISHING" -> Items.FISHING_ROD;
			case "RIFT" -> Items.ENDER_EYE;
			default -> Items.CHEST;
		};
	}

	private static ItemStack collectionIcon(String id) {
		String raw = id.trim();
		return orPaper(ItemIds.resolve(raw.contains(":") ? raw : "sb:" + raw).stack());
	}

	private static ItemStack orPaper(ItemStack stack) {
		return stack != null && !stack.isEmpty() ? stack : new ItemStack(Items.PAPER);
	}

	private static boolean ironman(Profile profile) {
		return "ironman".equalsIgnoreCase(profile.gameMode());
	}

	private static Component nametag(Snapshot snap) {
		String legacy = snap.taggedName().isBlank() ? "?" : snap.taggedName();
		NoammCosmetics.Look noamm = NoammCosmetics.get(snap.uuid());
		int at = noamm == null || noamm.name() == null || snap.name().isBlank() ? -1 : legacy.lastIndexOf(snap.name());
		if (at < 0) {
			return NickHider.parseLegacy(legacy);
		}
		return Component.empty()
			.append(NickHider.parseLegacy(legacy.substring(0, at)))
			.append(noamm.name())
			.append(NickHider.parseLegacy(legacy.substring(at + snap.name().length())));
	}

	private static ItemStack sky(String id) {
		return orPaper(ItemIds.resolve("sb:" + id).stack());
	}

	/** The head of the boss on a floor ("F7", "M3"), a door for the entrance ("E"). */
	private static ItemStack floorIcon(String floor) {
		if (floor.equals("E")) {
			return new ItemStack(Items.OAK_DOOR);
		}
		String boss = FLOOR_BOSSES[floor.charAt(1) - '1'];
		return sky((floor.startsWith("M") ? "DIAMOND_" : "GOLD_") + boss + "_HEAD");
	}

	private static ItemStack petIcon(Pet pet) {
		String type = petType(pet);
		if (!pet.skin().isBlank()) {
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
			hash = PET_HEADS.getOrDefault(type, "");
		}
		return hash.length() >= 32 ? ItemIds.skull(type, hash) : new ItemStack(Items.PAPER);
	}

	private static String petLoreId(Pet pet) {
		return petType(pet) + ";" + Utils.petTierIndex(pet.tier());
	}

	private static String petType(Pet pet) {
		String type = pet.type().trim().toUpperCase(Locale.ROOT).replace(' ', '_');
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

	private static ItemStack petStack(Pet pet) {
		ItemStack stack = petIcon(pet);
		if (stack.isEmpty()) {
			return stack;
		}
		String loreId = pet.type().trim().toUpperCase(Locale.ROOT) + ";" + Utils.petTierIndex(pet.tier());
		SkyblockPetLore.request();
		SkyblockLore.request(loreId);
		SkyblockLore.Snapshot snapshot = SkyblockLore.snapshot(loreId);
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

	/** The skin of a pet's head by its type, or null. */
	public static String petHead(String type) {
		return PET_HEADS.get(type);
	}

	/** Head textures for the pets the item list has none for. */
	private static final Map<String, String> PET_HEADS = ItemValue.pairs(
		"ARMADILLO", "c1eb6df4736ae24dd12a3d00f91e6e3aa7ade6bbefb0978afef2f0f92461018f",
		"BAT", "382fc3f71b41769376a9e92fe3adbaac3772b999b219c9d6b4680ba9983e527",
		"BLAZE", "b78ef2e4cf2c41a2d14bfde9caff10219f5b1bf5b35a49eb51c6467882cb5f0",
		"CHICKEN", "7f37d524c3eed171ce149887ea1dee4ed399904727d521865688ece3bac75e",
		"HORSE", "36fcd3ec3bc84bafb4123ea479471f9d2f42d8fb9c5f11cf5f4e0d93226",
		"JERRY", "822d8e751c8f2fd4c8942c44bdb2f5ca4d8ae8e575ed3eb34c18a86e93b",
		"OCELOT", "5657cd5c2989ff97570fec4ddcdc6926a68a3393250c1be1f0b114a1db1",
		"PIGMAN", "63d9cb6513f2072e5d4e426d70a5557bc398554c880d4e7b7ec8ef4945eb02f2",
		"RABBIT", "117bffc1972acd7f3b4a8f43b5b6c7534695b8fd62677e0306b2831574b",
		"SHEEP", "64e22a46047d272e89a1cfa13e9734b7e12827e235c2012c1a95962874da0",
		"SILVERFISH", "da91dab8391af5fda54acd2c0b18fbd819b865e1a8f1d623813fa761e924540",
		"WITHER_SKELETON", "f5ec964645a8efac76be2f160d7c9956362f32b6517390c59c3085034f050cff",
		"SKELETON_HORSE", "47effce35132c86ff72bcae77dfbb1d22587e94df3cbc2570ed17cf8973a",
		"WOLF", "dc3dd984bb659849bd52994046964c22725f717e986b12d548fd169367d494",
		"ENDERMAN", "6eab75eaa5c9f2c43a0d23cfdce35f4df632e9815001850377385f7b2f039ce1",
		"PHOENIX", "23aaf7b1a778949696cb99d4f04ad1aa518ceee256c72e5ed65bfa5c2d88d9e",
		"MAGMA_CUBE", "38957d5023c937c4c41aa2412d43410bda23cf79a9f6ab36b76fef2d7c429",
		"FLYING_FISH", "40cd71fbbbbb66c7baf7881f415c64fa84f6504958a57ccdb8589252647ea",
		"BLUE_WHALE", "dab779bbccc849f88273d844e8ca2f3a67a1699cb216c0a11b44326ce2cc20",
		"TIGER", "fc42638744922b5fcf62cd9bf27eeab91b2e72d6c70e86cc5aa3883993e9d84",
		"LION", "38ff473bd52b4db2c06f1ac87fe1367bce7574fac330ffac7956229f82efba1",
		"PARROT", "5df4b3401a4d06ad66ac8b5c4d189618ae617f9c143071c8ac39a563cf4e4208",
		"SNOWMAN", "11136616d8c4a87a54ce78a97b551610c2b2c8f6d410bc38b858f974b113b208",
		"TURTLE", "212b58c841b394863dbcc54de1c2ad2648af8f03e648988c1f9cef0bc20ee23c",
		"BEE", "7e941987e825a24ea7baafab9819344b6c247c75c54a691987cd296bc163c263",
		"ENDER_DRAGON", "aec3ff563290b13ff3bcc36898af7eaa988b6cc18dc254147f58374afe9b21b9",
		"GUARDIAN", "221025434045bda7025b3e514b316a4b770c6faa4ba9adb4be3809526db77f9d",
		"SQUID", "01433be242366af126da434b8735df1eb5b3cb2cede39145974e9c483607bac",
		"GIRAFFE", "176b4e390f2ecdb8a78dc611789ca0af1e7e09229319c3a7aa8209b63b9",
		"ELEPHANT", "7071a76f669db5ed6d32b48bb2dba55d5317d7f45225cb3267ec435cfa514",
		"MONKEY", "13cf8db84807c471d7c6922302261ac1b5a179f96d1191156ecf3e1b1d3ca",
		"SPIDER", "cd541541daaff50896cd258bdbdd4cf80c3ba816735726078bfe393927e57f1",
		"ENDERMITE", "5a1a0831aa03afb4212adcbb24e5dfaa7f476a1173fce259ef75a85855",
		"GHOUL", "87934565bf522f6f4726cdfe127137be11d37c310db34d8c70253392b5ff5b",
		"JELLYFISH", "913f086ccb56323f238ba3489ff2a1a34c0fdceeafc483acff0e5488cfd6c2f1",
		"PIG", "621668ef7cb79dd9c22ce3d1f3f4cb6e2559893b6df4a469514e667c16aa4",
		"ROCK", "cb2b5d48e57577563aca31735519cb622219bc058b1f34648b67b8e71bc0fa",
		"SKELETON", "fca445749251bdd898fb83f667844e38a1dff79a1529f79a42447a0599310ea4",
		"ZOMBIE", "56fc854bb84cf4b7697297973e02b79bc10698460b51a639c60e5e417734e11",
		"DOLPHIN", "cefe7d803a45aa2af1993df2544a28df849a762663719bfefc58bf389ab7f5",
		"BABY_YETI", "ab126814fc3fa846dad934c349628a7a1de5b415021a03ef4211d62514d5",
		"MEGALODON", "a94ae433b301c7fb7c68cba625b0bd36b0b14190f20e34a7c8ee0d9de06d53b9",
		"GOLEM", "89091d79ea0f59ef7ef94d7bba6e5f17f2f7d4572c44f90f76c4819a714",
		"HOUND", "b7c8bef6beb77e29af8627ecdc38d86aa2fea7ccd163dc73c00f9f258f9a1457",
		"TARANTULA", "8300986ed0a04ea79904f6ae53f49ed3a0ff5b1df62bba622ecbd3777f156df8",
		"BLACK_CAT", "e4b45cbaa19fe3d68c856cd3846c03b5f59de81a480eec921ab4fa3cd81317",
		"SPIRIT", "8d9ccc670677d0cebaad4058d6aaf9acfab09abea5d86379a059902f2fe22655",
		"GRIFFIN", "4c27e3cb52a64968e60c861ef1ab84e0a0cb5f07be103ac78da67761731f00c8",
		"MITHRIL_GOLEM", "c1b2dfe8ed5dffc5b1687bc1c249c39de2d8a6c3d90305c95f6d1a1a330a0b1",
		"GRANDMA_WOLF", "4e794274c1bb197ad306540286a7aa952974f5661bccf2b725424f6ed79c7884",
		"RAT", "a8abb471db0ab78703011979dc8b40798a941f3a4dec3ec61cbeec2af8cffe8",
		"BAL", "c469ba2047122e0a2de3c7437ad3dd5d31f1ac2d27abde9f8841e1d92a8c5b75",
		"SCATHA", "df03ad96092f3f789902436709cdf69de6b727c121b3c2daef9ffa1ccaed186c",
		"GOLDEN_DRAGON", "2e9f9b1fc014166cb46a093e5349b2bf6edd201b680d62e48dbf3af9b0459116",
		"AMMONITE", "a074a7bd976fe6aba1624161793be547d54c835cf422243a851ba09d1e650553",
		"BINGO", "d4cd9c707c7092d4759fe2b2b6a713215b6e39919ec4e7afb1ae2b6f8576674c",
		"MOOSHROOM_COW", "2b52841f2fd589e0bc84cbabf9e1c27cb70cac98f8d6b3dd065e55a4dcb70d77",
		"SNAIL", "50a9933a3b10489d38f6950c4e628bfcf9f7a27f8d84666f04f14d5374252972",
		"KUUDRA", "1f0239fb498e5907ede12ab32629ee95f0064574a9ffdff9fc3a1c8e2ec17587",
		"DROPLET_WISP", "b412e70375ec99ee38ae94b30e9b10752d459662b54794dfe66fe6a183c672d3",
		"FROST_WISP", "1d8ad9936d758c5ea30b0b7cc7c67c2bfcea829ecf2425c0b50fc92a26ae23d0",
		"GLACIAL_WISP", "3e2018feebe1a99177b3cb196d4e44521268b4b3eb56e6419cb0253cdbf0456c",
		"SUBZERO_WISP", "7a0eb37e58c942eca4d33ab44e26eb1910c783788510b0a53b6f4d18881e237e",
		"REINDEER", "a2df65c6fd19a58bee38252192ac7ce2cf1dc8632c3547a9228b6b697240d098",
		"RIFT_FERRET", "b6b11399448260185da1d17e54c984515faab6d8585f00972451ec2b43d46f94",
		"FRACTURED_MONTEZUMA_SOUL", "df656c06e8a5cb4692564ee21748bddec9d785d1834284aaa1439601bba47d6b",
		"EERIE", "c3af70c6ff76ba48f24ee8a2063a5b50bbfabf409f4795248a292f8289f47c98",
		"SLUG", "7a79d0fd677b54530961117ef84adc206e2cc5045c1344d61d776bf8ac2fe1ba",
		"OWL", "da3216da54e7368fb40b721239ad95e07ef4f97d93f1c42ff319bab9a53882af",
		"TYRANNOSAURUS", "93f28ec96df59c67e9d2fc2e7e3d055fa31646e4111add9fe26a692801964126",
		"SPINOSAURUS", "d3c9d479471a2f13f22548315159591720992e70c920fef83a901b7186720e3c",
		"GOBLIN", "7309d8dc35a638a04b915a3b15a1452ceeae0d7ea42bcdadb21b03046987515c",
		"ANKYLOSAURUS", "c1aa836b9096c417903299a6c5ab41738c19648ac439fed4bcbe6c32605338dc",
		"PENGUIN", "37534e97f36e5a8335928e171ec99608bee7fb16e260afb301025b3b17eeefc4",
		"MAMMOTH", "6b10715732cd1fd49fa1b6187947c307dd4687105cf033840607f9d6234743ad",
		"MOLE", "727baaafc09978d4bda73e16afdde85ec13b0f95ad989524c5fcaa717cf06b4a",
		"GLACITE_GOLEM", "af132a6593876d3c377d503fd66eca3fb938743251f7b16a9870c60b7388c8a3",
		"COPPER_GOLEM", "3640c1e03b1af816151f27cfd5334414b0cbd2ffead48f3dc03bc177e18948f2",
		"CROW", "c31e7e1c614639bbc95a0d81ff7e5f7f606d9b33115cf2bf2a40cdcbbb531324",
		"FROG", "45852a95928897746012988fbd5dbaa1b70b7a5fb65157016f4ff3f245374c08",
		"HEDGEHOG", "5f5e835c116e8e200e2e06aa593cab8f1a9f8c40e7f005a9c76f12e24f4c6370",
		"HERMIT_CRAB", "26629dfa3fdfef04054024e0156d5e19da5401b1911f59b4bd3982685fe54c2c",
		"JADE_DRAGON", "4099589796de185787ab92c3066d0d0af832ffad7153a42bb2e2d23598e7ea60",
		"MOSQUITO", "52a9fe05bc663efcd12e56a3ccc5ec035bf577b78708548b6f4ffcf1d30eccfe",
		"ORCHID_MANTIS", "36903a9520564c22bc66b05d2161b23e54ff961284e63e684065ae0781c9cd97",
		"PRECURSOR_DRONE", "51aae288ab9d5354fda4e395a36421bd261a9b6213dbb786d7ab39465e479ce9",
		"ROSE_DRAGON", "9b7c3de075a2bb238ef51431206b10d586cb2a5b1cc41fe851cc5f0b02d357c7",
		"SEAL", "3a7728bbf6f53f6c1e3b121778e2c2175f6c27032dbd9a5fb3a0d8747e104f67",
		"SLOTH", "5468537e1e99040b760c83e53096c86870cdcd9285d53300761d0e36ff9e192f",
		"WITCH", "baf818b04d6ae98a69ad8d9463d8d0379921d3eb79222e1c6272f65372d80775"
	);

	private static int tierColor(String tier) {
		return switch (tier == null ? "" : tier.toLowerCase(Locale.ROOT)) {
			case "uncommon" -> 0xFF55FF55;
			case "rare" -> 0xFF8494FF;
			case "epic" -> 0xFFC678FF;
			case "legendary" -> GOLD;
			case "mythic" -> 0xFFFF55FF;
			default -> TEXT;
		};
	}

	private static String clock(int ms) {
		if (ms <= 0) {
			return "—";
		}
		int total = ms / 1000;
		int seconds = total % 60;
		return total / 60 + ":" + (seconds < 10 ? "0" : "") + seconds;
	}

	private static String skyblockLevel(Profile profile) {
		int level = profile.skyblockLevel();
		int progress = Math.min(99, Math.round(profile.skyblockProgress() * 100f));
		return progress <= 0 ? String.valueOf(level) : level + "." + (progress < 10 ? "0" : "") + progress;
	}

	/** A time in seconds or milliseconds, written out. */
	private static String date(String pattern, long raw) {
		return new SimpleDateFormat(pattern).format(new Date(raw < 10_000_000_000L ? raw * 1000L : raw));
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
		return sign + (n == Math.rint(n) ? String.valueOf((long) n) : trim(n));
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

	private String clip(String text, float max) {
		if (inkWidth(text) <= max) {
			return text;
		}
		String trimmed = text;
		while (trimmed.length() > 1 && inkWidth(trimmed + "..") > max) {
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
		if (event.isEscape() || minecraft.options.keyInventory.matches(event) || StrayClient.profileKey(event)) {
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
}
