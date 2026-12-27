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
import dev.stray.client.profile.ProfileViewer;
import dev.stray.client.render.GuiDraw;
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
	private static final float CHIP_H = 22;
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
		return queryFocused;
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

		StageUi.window(graphics, windowX, windowY, windowW, windowH, appear);
		hits.add(new Hit(windowX, windowY, windowW, windowH, () -> { }));

		drawHeader(graphics, font, localMx, localMy);
		drawRail(graphics, font, localMx, localMy);
		float t = Utils.easeOutCubic(tabAnim);
		float slide = (1f - t) * 8f;
		graphics.pose().pushMatrix();
		graphics.pose().translate(0f, slide);
		drawBody(graphics, font, localMx, Math.round(localMy - slide));
		graphics.pose().popMatrix();
		if (t < 0.999f) {
			// Fades the new tab in by covering it with the window colour.
			GuiDraw.fill(graphics, windowX + RAIL + 2, windowY + 46, windowW - RAIL - 6, windowH - 50, StageUi.fade(SignatureLook.BG, (1f - t) * 0.92f));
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
			List<Component> lines = new ArrayList<>();
			for (String line : tooltip.split("\n")) {
				lines.add(Component.literal(line));
			}
			graphics.setComponentTooltipForNextFrame(font, lines, mouseX, mouseY);
		}
	}

	private void drawHeader(GuiGraphicsExtractor graphics, Font font, int mouseX, int mouseY) {
		float titleX = windowX + 16;
		ProfileViewer.Snapshot snap = ProfileViewer.snapshot();
		ProfileViewer.Profile profile = snap.current();
		StageUi.label(graphics, font, "PROFILE", titleX, windowY + 12, StageUi.MUTED);
		String name = snap.name().isBlank() ? "Skyblock" : snap.name();
		float nameX = titleX + StageUi.labelWidth(font, "PROFILE") + 8;
		if (ironman(profile)) {
			paintItem(graphics, font, new ItemStack(Items.IRON_INGOT), nameX, windowY + 8, 12, false);
			nameX += 14;
		}
		GuiDraw.menu(graphics, font, name, nameX, windowY + 11, StageUi.TEXT);

		float closeW = 18;
		float refreshW = GuiDraw.menuWidth(font, "Reload") + 14;
		float fieldW = 128;
		float x = windowX + windowW - 12 - closeW;
		chip(graphics, font, x, windowY + 7, closeW, mouseX, mouseY, "×", this::onClose);
		x -= refreshW + 2;
		chip(graphics, font, x, windowY + 7, refreshW, mouseX, mouseY, "Reload", this::load);
		x -= fieldW + 6;
		boolean hover = GuiDraw.hovered(mouseX, mouseY, x, windowY + 7, fieldW, 18);
		GuiDraw.roundedFine(graphics, x, windowY + 7, fieldW, 18, StageUi.CONTROL_R, queryFocused || hover ? StageUi.CHIP_HOVER : StageUi.CHIP);
		if (queryFocused) {
			GuiDraw.hairline(graphics, x, windowY + 7, fieldW, 18, StageUi.CONTROL_R, queryFocused ? ACC : SignatureLook.LINE_HOT);
		}
		GuiDraw.icon(graphics, font, MenuFont.SEARCH, x + 7, GuiDraw.middle(windowY + 7, 18) - 1, StageUi.FAINT);
		boolean selected = queryFocused && !query.isBlank() && TextKeys.isSelected(queryField.key());
		String shown = query.isBlank() ? "Search player" : queryFocused && !selected && (System.currentTimeMillis() / 500) % 2 == 0 ? TextKeys.withCaret(queryField, query) : query;
		String clipped = clip(font, shown, fieldW - 30);
		float textY = GuiDraw.middle(windowY + 7, 18);
		if (selected) {
			// Ctrl+A: the whole name is selected; the next key replaces or deletes it.
			GuiDraw.rounded(graphics, x + 19, textY - 2, GuiDraw.menuWidth(font, clipped) + 2, 12, 2f, Theme.withAlpha(ACC, 0x80));
		}
		GuiDraw.menu(graphics, font, clipped, x + 20, textY, query.isBlank() ? StageUi.FAINT : StageUi.TEXT);
		hits.add(new Hit(x, windowY + 7, fieldW, 18, () -> queryFocused = true));

		float chipY = windowY + 32;
		float chipX = windowX + RAIL + 10;
		List<ProfileViewer.Profile> profiles = snap.profiles();
		for (int i = 0; i < profiles.size(); i++) {
			ProfileViewer.Profile next = profiles.get(i);
			String label = next.cuteName().isBlank() ? "#" + (i + 1) : next.cuteName();
			boolean mode = ironman(next);
			float w = GuiDraw.menuWidth(font, label) + 16 + (mode ? 12 : 0);
			boolean on = i == snap.selected();
			boolean over = GuiDraw.hovered(mouseX, mouseY, chipX, chipY, w, 16);
			if (on) {
				GuiDraw.roundedFine(graphics, chipX, chipY, w, 16, StageUi.CONTROL_R, StageUi.TILE_SEL);
				GuiDraw.hairline(graphics, chipX, chipY, w, 16, StageUi.CONTROL_R, ACC);
			} else if (over) {
				GuiDraw.roundedFine(graphics, chipX, chipY, w, 16, StageUi.CONTROL_R, StageUi.CHIP);
			}
			float textX = chipX + 8;
			if (mode) {
				paintItem(graphics, font, new ItemStack(Items.IRON_INGOT), chipX + 5, chipY + 2.5f, 11, false);
				textX += 12;
			}
			GuiDraw.menu(graphics, font, label, textX, GuiDraw.middle(chipY, 16), on ? StageUi.TEXT : StageUi.MUTED);
			if (on && next.selected()) {
				StageUi.dot(graphics, chipX + w - 5, chipY + 4);
			}
			int index = i;
			hits.add(new Hit(chipX, chipY, w, 16, () -> {
				ProfileViewer.select(index);
				tabAnim = 0f;
				listScroll = 0f;
				itemPage = 0;
				wardrobePage = 0;
				selectedPet = -1;
			}));
			chipX += w + 4;
			if (chipX > windowX + windowW - 20) {
				break;
			}
		}
	}

	private void drawRail(GuiGraphicsExtractor graphics, Font font, int mouseX, int mouseY) {
		float x = windowX + 10;
		float y = windowY + 54;
		float w = RAIL - 12;
		float target = y + tab.ordinal() * 25f;
		if (Float.isNaN(railY)) {
			railY = target;
		}
		railY += (target - railY) * (1f - (float) Math.exp(-18f * dt));
		if (Math.abs(target - railY) < 0.2f) {
			railY = target;
		}
		GuiDraw.roundedFine(graphics, x, railY, w, 22, StageUi.CONTROL_R, StageUi.TILE_SEL);
		for (Tab value : Tab.values()) {
			boolean on = tab == value;
			boolean hover = GuiDraw.hovered(mouseX, mouseY, x, y, w, 22);
			if (on) {
				// the sliding pill above marks it
			} else if (hover) {
				GuiDraw.roundedFine(graphics, x, y, w, 22, StageUi.CONTROL_R, 0x0CFFFFFF);
			}
			int color = on ? StageUi.TEXT : hover ? SignatureLook.SOFT : StageUi.MUTED;
			GuiDraw.icon(graphics, font, value.icon, x + 9, GuiDraw.middle(y, 22) - 1, on ? ACC : color);
			GuiDraw.menu(graphics, font, value.label, x + 25, GuiDraw.middle(y, 22), color);
			Tab next = value;
			hits.add(new Hit(x, y, w, 22, () -> {
				if (tab != next) {
					tabAnim = 0f;
					SAVED_SCROLL.put(tab, listScroll);
					listScroll = SAVED_SCROLL.getOrDefault(next, 0f);
				}
				tab = next;
				queryFocused = false;
			}));
			y += 25;
		}
	}

	private void drawBody(GuiGraphicsExtractor graphics, Font font, int mouseX, int mouseY) {
		float x = windowX + RAIL + 8;
		float y = windowY + 52;
		float w = windowW - RAIL - 18;
		float h = windowH - 62;
		GuiDraw.rounded(graphics, x - 4, y - 2, 1, h, 0.5f, 0x0DFFFFFF);
		ProfileViewer.Status status = ProfileViewer.status();
		if (status == ProfileViewer.Status.LOADING) {
			GuiDraw.menu(graphics, font, "Loading " + (query.isBlank() ? "profile" : query) + "...", x + 12, y + 14, StageUi.MUTED);
			return;
		}
		if (status == ProfileViewer.Status.ERROR) {
			GuiDraw.menu(graphics, font, ProfileViewer.error().isBlank() ? "Could not load profile" : ProfileViewer.error(), x + 12, y + 14, Theme.DANGER);
			GuiDraw.menu(graphics, font, "Type a name and press Enter, or click ↻", x + 12, y + 30, StageUi.MUTED);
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
		float pad = 10;
		float innerW = w - pad * 2;
		float innerH = h - pad * 2;
		float playerW = Mth.clamp(innerW * 0.40f, 200f, 300f);
		float sideW = (innerW - playerW - 16f) * 0.5f;
		if (sideW < 150f) {
			playerW = Math.max(180f, innerW * 0.36f);
			sideW = (innerW - playerW - 16f) * 0.5f;
		}
		float leftX = x + pad;
		float playerX = leftX + sideW + 8f;
		float rightX = playerX + playerW + 8f;
		float top = y + pad;

		drawInfoColumn(graphics, font, mouseX, mouseY, leftX, top, sideW, innerH, profile);
		drawPlayerColumn(graphics, font, playerX, top, playerW, innerH, snap, profile);
		drawChipColumn(graphics, font, mouseX, mouseY, rightX, top, sideW, innerH, profile);
	}

	private void drawInfoColumn(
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
		sectionTitle(graphics, font, x, y, w, new ItemStack(Items.WRITABLE_BOOK), "Info");
		float ry = y + 18;
		float row = 22;
		String sb = skyblockLevel(profile);
		infoRow(graphics, font, mouseX, mouseY, x, ry, w, new ItemStack(Items.EXPERIENCE_BOTTLE), "Skyblock", sb,
			"Skyblock level " + sb + "  (" + Math.round(profile.skyblockProgress() * 100f) + "% to next)");
		ry += row;
		infoRow(graphics, font, mouseX, mouseY, x, ry, w, new ItemStack(Items.GOLD_INGOT), "Purse", compact(profile.purse()),
			"Purse  " + prettyCoins(profile.purse()));
		ry += row;
		infoRow(graphics, font, mouseX, mouseY, x, ry, w, new ItemStack(Items.GOLD_BLOCK), "Bank", compact(profile.bank()),
			"Bank  " + prettyCoins(profile.bank()));
		ry += row;
		infoRow(graphics, font, mouseX, mouseY, x, ry, w, new ItemStack(Items.EMERALD), "Networth", compact(profile.networth()),
			"Purse " + prettyCoins(profile.purse())
				+ "\nBank " + prettyCoins(profile.bank())
				+ "\nItems " + prettyCoins(profile.itemWorth())
				+ "\nMarket value of gear, storage, accessories, pets, sacks, and coins.");
		ry += row;
		infoRow(graphics, font, mouseX, mouseY, x, ry, w, new ItemStack(Items.COOKIE), "Cookie", profile.cookie() ? "Active" : "Inactive",
			profile.cookie() ? "Cookie buff is active." : "Cookie buff is inactive.");
		ry += row;
		infoRow(graphics, font, mouseX, mouseY, x, ry, w, new ItemStack(Items.DIAMOND), "Skill avg", trim(profile.skillAverage()),
			"Average of the core skills.");
		ry += row;
		infoRow(graphics, font, mouseX, mouseY, x, ry, w, new ItemStack(Items.SOUL_LANTERN), "Fairy souls", String.valueOf(profile.fairySouls()),
			profile.fairySouls() + " fairy souls collected");
		ry += row;
		infoRow(graphics, font, mouseX, mouseY, x, ry, w, new ItemStack(Items.CHEST), "Secrets", compact(profile.secrets()),
			prettyNumber(profile.secrets()) + " dungeon secrets");
		ry += row;
		if (profile.firstJoin() > 0L) {
			infoRow(graphics, font, mouseX, mouseY, x, ry, w, new ItemStack(Items.CLOCK), "First join", date(profile.firstJoin()),
				datetime(profile.firstJoin()));
			ry += row;
		}
		if (profile.kills() > 0L || profile.deaths() > 0L) {
			infoRow(graphics, font, mouseX, mouseY, x, ry, w, new ItemStack(Items.IRON_SWORD), "K/D", kd(profile),
				prettyNumber(profile.kills()) + " kills / " + prettyNumber(profile.deaths()) + " deaths");
			ry += row;
		}
		if (ry > y + h) {
			return;
		}
	}

	private void drawPlayerColumn(
		GuiGraphicsExtractor graphics,
		Font font,
		float x,
		float y,
		float w,
		float h,
		ProfileViewer.Snapshot snap,
		ProfileViewer.Profile profile
	) {
		float stageH = Math.min(h - 2, w * 1.55f);
		StageUi.floor(graphics, x + w * 0.5f, PlayerPreview.equippedFeet(y + 2, w - 4, stageH - 12, 74f, snap.uuid()), Math.min(64f, w * 0.3f));
		hits.add(new Hit(x, y, w, stageH, () -> rotating = true));
		Component tag = nametag(snap, profile);
		PlayerPreview.Drawn drawn = PlayerPreview.drawEquipped(
			graphics,
			x + 2,
			y + 2,
			w - 4,
			stageH - 12,
			yaw,
			0f,
			new PlayerPreview.View(viewScale, viewCx, viewCy, viewLift),
			gearOf(profile.armor()),
			74f,
			skinOf(snap),
			snap.uuid()
		);
		if (drawn != null) {
			drawNametag(graphics, font, drawn.nameX(), drawn.nameY(), tag, snap);
		} else {
			String name = snap.name().isBlank() ? "?" : snap.name();
			GuiDraw.title(graphics, font, name.substring(0, 1).toUpperCase(Locale.ROOT), x + (w - 12) * 0.5f - 4, y + stageH * 0.38f, ACC);
			NametagRenderer.drawVanilla(graphics, font, x + w * 0.5f, y + stageH * 0.38f + 22, tag);
		}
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

	private void drawChipColumn(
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
		float cy = y;
		sectionTitle(graphics, font, x, cy, w, new ItemStack(Items.DIAMOND_SWORD), "Skills");
		cy += 18;
		cy = skillChips(graphics, font, mouseX, mouseY, x, cy, w, y + h, profile.skills());
		cy += 12;
		if (cy + 32 > y + h) {
			return;
		}
		sectionTitle(graphics, font, x, cy, w, new ItemStack(Items.ROTTEN_FLESH), "Slayers");
		cy += 18;
		slayerChips(graphics, font, mouseX, mouseY, x, cy, w, y + h, profile.slayers());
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
		float left = x + 10;
		float right = x + w - 8;
		float innerW = right - left;
		float top = y + 4;

		// Hero: Catacombs level with its progress to the next level.
		paintItem(graphics, font, sky("GOLD_BONZO_HEAD"), left, top + 1, 22, false);
		StageUi.label(graphics, font, "CATACOMBS", left + 28, top, StageUi.MUTED);
		String level = String.valueOf(dungeon.cata());
		GuiDraw.text(graphics, font, level, left + 28, top + 10, 1.6f, StageUi.TEXT, false);
		float lw = font.width(level) * 1.6f;
		String pct = dungeon.cata() >= 50 ? "max" : Math.round(dungeon.progress() * 100f) + "% to " + (dungeon.cata() + 1);
		GuiDraw.menu(graphics, font, pct, left + 28 + lw + 6, top + 15, StageUi.FAINT);
		float barX = left + 28;
		float barW = Math.max(60f, innerW * 0.42f - 28f);
		GuiDraw.roundedFine(graphics, barX, top + 27, barW, 3, 1.5f, SignatureLook.TRACK);
		float fill = dungeon.cata() >= 50 ? 1f : Mth.clamp(dungeon.progress(), 0f, 1f);
		if (fill > 0.01f) {
			GuiDraw.roundedFine(graphics, barX, top + 27, Math.max(3f, barW * fill), 3, 1.5f, 0xFFE0B04A);
		}

		// Stat tiles to the right of the hero.
		String avg = dungeon.runs() <= 0 ? "—" : trim(dungeon.secrets() / (double) dungeon.runs());
		double classSum = 0;
		for (ProfileViewer.Skill c : dungeon.classes()) {
			classSum += c.level();
		}
		String classAvg = dungeon.classes().isEmpty() ? "—" : trim(classSum / dungeon.classes().size());
		String[][] tiles = {
			{"SECRETS", compact(dungeon.secrets()), prettyNumber(dungeon.secrets()) + " secrets found"},
			{"PER RUN", avg, dungeon.runs() <= 0 ? "No runs yet." : avg + " secrets per completed run"},
			{"RUNS", compact(dungeon.runs()), prettyNumber(dungeon.runs()) + " floor completions"},
			{"CLASS AVG", classAvg, "Average of the five class levels"}
		};
		float tilesX = left + innerW * 0.44f;
		float tileGap = 4f;
		float tileW = (right - tilesX - tileGap * 3) / 4f;
		for (int i = 0; i < tiles.length; i++) {
			float tx = tilesX + i * (tileW + tileGap);
			boolean hover = GuiDraw.hovered(mouseX, mouseY, tx, top, tileW, 32);
			GuiDraw.roundedFine(graphics, tx, top, tileW, 32, StageUi.CONTROL_R, hover ? StageUi.CHIP_HOVER : StageUi.CHIP);
			StageUi.label(graphics, font, tiles[i][0], tx + 7, top + 6, StageUi.FAINT);
			GuiDraw.menu(graphics, font, tiles[i][1], tx + 7, top + 18, StageUi.TEXT);
			if (hover) {
				tooltip = tiles[i][2];
			}
		}

		// Classes: one compact card each, the selected class marked.
		float cy = top + 42;
		List<ProfileViewer.Skill> classes = dungeon.classes();
		int n = Math.max(1, classes.size());
		float gap = 4f;
		float cardW = (innerW - gap * (n - 1)) / n;
		for (int i = 0; i < classes.size(); i++) {
			ProfileViewer.Skill c = classes.get(i);
			float cx = left + i * (cardW + gap);
			boolean selected = c.name().equalsIgnoreCase(dungeon.selectedClass());
			boolean hover = GuiDraw.hovered(mouseX, mouseY, cx, cy, cardW, 30);
			GuiDraw.roundedFine(graphics, cx, cy, cardW, 30, StageUi.CONTROL_R, selected ? StageUi.TILE_SEL : hover ? StageUi.CHIP_HOVER : StageUi.CHIP);
			if (selected) {
				GuiDraw.hairline(graphics, cx, cy, cardW, 30, StageUi.CONTROL_R, ACC);
				StageUi.dot(graphics, cx + cardW - 7, cy + 7);
			}
			paintItem(graphics, font, classIcon(c.name()), cx + 5, cy + 5, 14, false);
			GuiDraw.menu(graphics, font, clip(font, c.name(), cardW - 46), cx + 22, cy + 6, StageUi.MUTED);
			GuiDraw.menu(graphics, font, String.valueOf(c.level()), cx + cardW - 12 - GuiDraw.menuWidth(font, String.valueOf(c.level())), cy + 5, StageUi.TEXT);
			float bw = cardW - 10;
			GuiDraw.roundedFine(graphics, cx + 5, cy + 23, bw, 2.5f, 1.25f, SignatureLook.TRACK);
			float cf = c.level() >= 50 ? 1f : Mth.clamp(c.progress(), 0f, 1f);
			if (cf > 0.01f) {
				GuiDraw.roundedFine(graphics, cx + 5, cy + 23, Math.max(2.5f, bw * cf), 2.5f, 1.25f, selected ? 0xFF3DDC84 : ACC);
			}
			if (hover) {
				tooltip = c.name() + "  " + c.level() + "\n" + prettyNumber((long) c.xp()) + " xp"
					+ (c.level() >= 50 ? "" : "\n" + Math.round(c.progress() * 100f) + "% to " + (c.level() + 1))
					+ (selected ? "\nSelected class" : "");
			}
		}

		// Floors: one mode at a time, as a table with run bars.
		float fy = cy + 40;
		float chipX = left;
		chipX = paneChip(graphics, font, mouseX, mouseY, chipX, fy, "Catacombs", !dungeonMaster, () -> {
			if (dungeonMaster) {
				tabAnim = 0.35f;
			}
			dungeonMaster = false;
		});
		paneChip(graphics, font, mouseX, mouseY, chipX, fy, "Master Mode", dungeonMaster, () -> {
			if (!dungeonMaster) {
				tabAnim = 0.35f;
			}
			dungeonMaster = true;
		});
		fy += 22;
		drawFloors(graphics, font, mouseX, mouseY, left, fy, innerW, y + h - 4, dungeonMaster ? dungeon.master() : dungeon.normal(), dungeonMaster);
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
			GuiDraw.menu(graphics, font, master ? "No Master Mode runs yet." : "No Catacombs runs yet.", x, y + 4, StageUi.MUTED);
			return;
		}
		float colRuns = x + w * 0.30f;
		float colS = x + w * 0.62f;
		float colSPlus = x + w * 0.82f;
		StageUi.label(graphics, font, "FLOOR", x + 4, y, StageUi.FAINT);
		StageUi.label(graphics, font, "RUNS", colRuns, y, StageUi.FAINT);
		StageUi.label(graphics, font, "BEST S", colS, y, StageUi.FAINT);
		StageUi.label(graphics, font, "BEST S+", colSPlus, y, StageUi.FAINT);
		y += 11;
		int most = 1;
		for (ProfileViewer.Floor floor : floors) {
			most = Math.max(most, floor.completions());
		}
		float avail = maxY - y;
		float row = Mth.clamp(avail / Math.max(1, floors.size()), 13f, 18f);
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
			float icon = Math.min(14f, row - 3f);
			paintItem(graphics, font, floorIcon(floor.name(), master), x + 3, fy + (row - 1 - icon) * 0.5f, icon, false);
			GuiDraw.menu(graphics, font, "E".equals(floor.name()) ? "Entrance" : floor.name(), x + 6 + icon, GuiDraw.middle(fy, row - 1), StageUi.TEXT);
			String runs = prettyNumber(floor.completions());
			GuiDraw.menu(graphics, font, runs, colRuns, GuiDraw.middle(fy, row - 1), StageUi.TEXT);
			float barX = colRuns + GuiDraw.menuWidth(font, runs) + 6;
			float barMax = colS - 10 - barX;
			if (barMax > 8 && floor.completions() > 0) {
				GuiDraw.roundedFine(graphics, barX, fy + row * 0.5f - 1.5f, Math.max(2f, barMax * floor.completions() / (float) most), 2.5f, 1.25f, master ? 0xFFE05A5A : 0xFFE0B04A);
			}
			String s = clock(floor.bestS());
			String sp = clock(floor.bestSPlus());
			GuiDraw.menu(graphics, font, s, colS, GuiDraw.middle(fy, row - 1), "—".equals(s) ? StageUi.FAINT : StageUi.MUTED);
			GuiDraw.menu(graphics, font, sp, colSPlus, GuiDraw.middle(fy, row - 1), "—".equals(sp) ? StageUi.FAINT : 0xFFE7B0FF);
		}
	}

	// ---------------------------------------------------------------- Garden and Fishing
	// Portions of this code are from the SkyBlockPv mod: the information shown follows its
	// FarmingScreen and FishingScreen (licence in licenses/skyblockpv/).

	private static final float LINE_H = 13f;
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
		GuiDraw.menu(graphics, font, label, x, y + 2, StageUi.MUTED);
		GuiDraw.menu(graphics, font, value, x + w - GuiDraw.menuWidth(font, value), y + 2, StageUi.TEXT);
		return y + LINE_H;
	}

	private static String outOf(int have, int max) {
		return (have >= max ? "§a" : "§c") + have + "§7/" + max;
	}

	private void drawGarden(GuiGraphicsExtractor graphics, Font font, int mouseX, int mouseY, float x, float y, float w, float h, ProfileViewer.Profile profile) {
		dev.stray.client.profile.GardenFishing.Info info = dev.stray.client.profile.GardenFishing.info(profile.id());
		if (info == null) {
			GuiDraw.menu(graphics, font, "No garden data for this profile.", x + 12, y + 14, StageUi.MUTED);
			return;
		}
		dev.stray.client.profile.GardenFishing.Garden garden = dev.stray.client.profile.GardenFishing.garden(profile.id());
		dev.stray.client.profile.GardenFishing.Jacob jacob = info.jacob();
		float colA = x + 8;
		float wA = (w - 32) * 0.28f;
		float colB = colA + wA + 12;
		float wB = (w - 32) * 0.44f;
		float colC = colB + wB + 12;
		float wC = x + w - 8 - colC;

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
			GuiDraw.menu(graphics, font, "Loading...", colA, cy + 2, StageUi.MUTED);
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
		GuiDraw.menu(graphics, font, "Milestone", c1 - GuiDraw.menuWidth(font, "Milestone") * 0.5f, cy, StageUi.MUTED);
		GuiDraw.menu(graphics, font, "Upgrade", c2 - GuiDraw.menuWidth(font, "Upgrade") * 0.5f, cy, StageUi.MUTED);
		GuiDraw.menu(graphics, font, "Best", c3 - GuiDraw.menuWidth(font, "Best") * 0.5f, cy, StageUi.MUTED);
		GuiDraw.menu(graphics, font, "Brackets", colB + wB - GuiDraw.menuWidth(font, "Brackets"), cy, StageUi.MUTED);
		cy += 12;
		java.util.Map<String, ProfileViewer.Crop> milestones = new java.util.HashMap<>();
		for (ProfileViewer.Crop crop : profile.farming().crops()) {
			milestones.put(crop.name(), crop);
		}
		String[] medalOrder = {"bronze", "silver", "gold", "platinum", "diamond"};
		String[] medalColors = {"§c", "§7", "§6", "§3", "§b"};
		float rowH = Math.min(18f, (y + h - cy - 4) / dev.stray.client.profile.GardenFishing.CROPS.length);
		for (String[] crop : dev.stray.client.profile.GardenFishing.CROPS) {
			dev.stray.client.profile.GardenFishing.CropContests contests = jacob.crops().get(crop[0]);
			ProfileViewer.Crop milestone = milestones.get(cropMilestoneName(crop[1]));
			boolean hover = GuiDraw.hovered(mouseX, mouseY, colB, cy, wB, rowH);
			if (hover) {
				GuiDraw.rounded(graphics, colB - 2, cy, wB + 4, rowH, 3, 0x10FFFFFF);
			}
			paintItem(graphics, font, icon("minecraft:" + crop[2], new ItemStack(Items.WHEAT)), colB, cy + (rowH - 14) * 0.5f, 14, false);
			float ty = GuiDraw.middle(cy, rowH);
			GuiDraw.menu(graphics, font, crop[1], colB + 18, ty, StageUi.TEXT);
			String ms = milestone == null ? "§8-" : String.valueOf(milestone.level());
			GuiDraw.menu(graphics, font, ms, c1 - GuiDraw.menuWidth(font, ms) * 0.5f, ty, StageUi.TEXT);
			String up = garden == null || !garden.ok() ? "§8-" : outOf(garden.cropUpgrades().getOrDefault(crop[0], 0), 9);
			GuiDraw.menu(graphics, font, up, c2 - GuiDraw.menuWidth(font, up) * 0.5f, ty, StageUi.TEXT);
			String pb = contests == null || contests.personalBest() <= 0 ? "§8-" : "§e" + compact(contests.personalBest());
			GuiDraw.menu(graphics, font, pb, c3 - GuiDraw.menuWidth(font, pb) * 0.5f, ty, StageUi.TEXT);
			StringBuilder dots = new StringBuilder();
			for (int i = 0; i < medalOrder.length; i++) {
				boolean got = contests != null && contests.brackets().contains(medalOrder[i]);
				dots.append(medalColors[i]).append(got ? "●" : "◌");
			}
			GuiDraw.menu(graphics, font, dots.toString(), colB + wB - GuiDraw.menuWidth(font, dots.toString()), ty, StageUi.TEXT);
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
			GuiDraw.menu(graphics, font, "Loading...", colC, cy + 2, StageUi.MUTED);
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
			GuiDraw.menu(graphics, font, "No fishing data for this profile.", x + 12, y + 14, StageUi.MUTED);
			return;
		}
		dev.stray.client.profile.GardenFishing.Fishing fishing = info.fishing();
		float colA = x + 8;
		float wA = (w - 32) * 0.25f;
		float colB = colA + wA + 12;
		float wB = (w - 32) * 0.47f;
		float colC = colB + wB + 12;
		float wC = x + w - 8 - colC;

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
			GuiDraw.menu(graphics, font, head, tiersX + tierW * t + (tierW - GuiDraw.menuWidth(font, head)) * 0.5f, cy, StageUi.TEXT);
		}
		cy += 12;
		float rowH = Math.min(16f, (y + h - cy - 4) / dev.stray.client.profile.GardenFishing.TROPHY_FISH.length);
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
			GuiDraw.menu(graphics, font, fish[2] + fish[1], colB + 17, ty, StageUi.TEXT);
			for (int t = 0; t < 4; t++) {
				int n = fishing.caught(fish[0], t);
				String text = n == 0 ? "§8-" : dev.stray.client.profile.GardenFishing.TIER_COLORS[t] + compact(n);
				GuiDraw.menu(graphics, font, text, tiersX + tierW * t + (tierW - GuiDraw.menuWidth(font, text)) * 0.5f, ty, StageUi.TEXT);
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
			GuiDraw.menu(graphics, font, frog[2] + frog[1], colC, GuiDraw.middle(cy, frogRow), StageUi.TEXT);
			for (int t = 0; t < 4; t++) {
				String mark = fishing.frog(frog[0], t) ? dev.stray.client.profile.GardenFishing.TIER_COLORS[t] + "✔" : "§8·";
				GuiDraw.menu(graphics, font, mark, frogX + frogTierW * t + (frogTierW - GuiDraw.menuWidth(font, mark)) * 0.5f, GuiDraw.middle(cy, frogRow), StageUi.TEXT);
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
			GuiDraw.menu(graphics, font, "No fishing gear found", colC, cy + 4, StageUi.MUTED);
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
		float left = x + 8;
		float top = y + 6;
		float barW = (w - 28) / 4f;
		ProfileViewer.Mining mining = profile.mining();
		infoRow(graphics, font, mouseX, mouseY, left, top, barW, new ItemStack(Items.DIAMOND_PICKAXE), "HOTM",
			String.valueOf(mining.hotm()), "Heart of the Mountain " + mining.hotm());
		infoRow(graphics, font, mouseX, mouseY, left + barW + 4, top, barW, new ItemStack(Items.PRISMARINE_CRYSTALS), "Mithril",
			compact(mining.mithril()), prettyNumber(mining.mithril()) + " mithril powder");
		infoRow(graphics, font, mouseX, mouseY, left + (barW + 4) * 2, top, barW, new ItemStack(Items.AMETHYST_SHARD), "Gemstone",
			compact(mining.gemstone()), prettyNumber(mining.gemstone()) + " gemstone powder");
		infoRow(graphics, font, mouseX, mouseY, left + (barW + 4) * 3, top, barW, new ItemStack(Items.BLUE_ICE), "Glacite",
			compact(mining.glacite()), prettyNumber(mining.glacite()) + " glacite powder");
		drawHotmTree(graphics, font, mouseX, mouseY, left, top + 24, w - 16, h - 36, mining);
	}

	private void drawHotmTree(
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
		int cols = HOTM_TREE[0].length;
		float node = Math.min(40f, Math.min((w - 2) / cols, (h - 2) / rows));
		float gridW = cols * node;
		float gridH = rows * node;
		float ox = x + Math.max(0f, (w - gridW) * 0.5f);
		float oy = y + Math.max(0f, (h - gridH) * 0.05f);
		for (int row = 0; row < rows; row++) {
			for (int col = 0; col < cols; col++) {
				String id = HOTM_TREE[row][col];
				if (id == null) {
					continue;
				}
				float nx = ox + col * node;
				float ny = oy + row * node;
				float size = node - 1;
				if (GLASS.equals(id)) {
					continue;
				}
				int level = mining.perk(id, aliasPerk(id));
				boolean on = level > 0;
				boolean hover = GuiDraw.hovered(mouseX, mouseY, nx, ny, size, size);
				ItemStack icon = perkIcon(id, on, level);
				paintItem(graphics, font, icon, nx + 1, ny + 1, Math.max(8f, size - 2f), false);
				if (on && level > 1) {
					String text = String.valueOf(level);
					GuiDraw.menu(graphics, font, text, nx + size - GuiDraw.menuWidth(font, text) - 1, ny + size - 11, StageUi.TEXT);
				}
				if (hover) {
					hoverStack = perkTooltip(id, level, on);
				}
			}
		}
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
			GuiDraw.menu(graphics, font, "No collections on this profile.", x + 12, y + 14, StageUi.MUTED);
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
		float cardH = 52;
		float rowH = cardH + gap;
		float headerH = 22;
		int gold = 0xFFFFAA00;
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
				paintItem(graphics, font, icon, cx + 8, cy + 16, 20, false);
				int nameColor = collection.maxed() ? gold : StageUi.MUTED;
				int valueColor = collection.maxed() ? gold : StageUi.TEXT;
				GuiDraw.menu(graphics, font, clip(font, collection.name(), cardW - 40), cx + 32, cy + 10, nameColor);
				GuiDraw.menu(graphics, font, compact(collection.amount()), cx + 32, cy + 24, valueColor);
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
			GuiDraw.menu(graphics, font, "No pets on this profile.", x + 12, y + 14, StageUi.MUTED);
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
			GuiDraw.menu(graphics, font, clip(font, shown.name(), previewW - 16), px + 10, py + 98, StageUi.TEXT);
			GuiDraw.menu(graphics, font, shown.tier() + "  " + shown.level(), px + 10, py + 114, tierColor(shown.tier()));
			if (shown.active()) {
				GuiDraw.menu(graphics, font, "Active", px + 10, py + 130, ACC);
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
			paintItem(graphics, font, petStack(pet), cx + 5, cy + 4, cell - 16, false);
			GuiDraw.menu(graphics, font, String.valueOf(pet.level()), cx + 5, cy + cell - 14, StageUi.MUTED);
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
			GuiDraw.menu(graphics, font, "Loading shard prices...", x + 12, y + 14, StageUi.MUTED);
			return;
		}
		if (!dev.stray.client.profile.AttributeShards.has(profile.id())) {
			GuiDraw.menu(graphics, font, "No attribute data on this profile.", x + 12, y + 14, StageUi.MUTED);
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
			GuiDraw.menu(graphics, font, stats[i][1], sx + 8, top + 18, i == 0 ? 0xFFFFAA00 : StageUi.TEXT);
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
			GuiDraw.menu(graphics, font, "Every attribute is maxed.", left, top + 4, 0xFFFFAA00);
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
			int costW = GuiDraw.menuWidth(font, cost);
			GuiDraw.menu(graphics, font, clip(font, shard.name(), cardW - costW - 22), bx + 8, by + 7, tierColor(shard.rarity()));
			GuiDraw.menu(graphics, font, cost, bx + cardW - 8 - costW, by + 7, row.maxed() ? 0xFFFFAA00 : StageUi.TEXT);
			String sub = shard.attribute() + "  " + shard.rarity().charAt(0) + shard.rarity().substring(1).toLowerCase(Locale.ROOT);
			GuiDraw.small(graphics, font, clip(font, sub, cardW - 16), bx + 8, by + 20, StageUi.MUTED);
			int have = Math.min(shard.need(), row.used() + row.owned());
			float barW = cardW - 16;
			GuiDraw.roundedFine(graphics, bx + 8, by + 33, barW, 3, 1.5f, SignatureLook.LINE);
			if (have > 0) {
				GuiDraw.roundedFine(graphics, bx + 8, by + 33, Math.max(3f, barW * have / shard.need()), 3, 1.5f, row.maxed() ? 0xFFFFAA00 : ACC);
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
		int gold = 0xFFFFAA00;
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
			GuiDraw.menu(graphics, font, title, left, cursor + 5, priority == 0 ? StageUi.MUTED : StageUi.TEXT);
			String count = done + " / " + (end - start) + " maxed";
			GuiDraw.small(graphics, font, count, left + innerW - GuiDraw.smallWidth(font, count), cursor + 6, done == end - start ? gold : StageUi.MUTED);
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
				GuiDraw.icon(graphics, font, row.maxed() ? MenuFont.CHECK : MenuFont.CROSS, bx + 7, by + cardH / 2f - 8, 1.7f, row.maxed() ? 0xFF3DDC84 : 0xFFFF5555);
				float textX = bx + 28;
				int have = Math.min(shard.need(), row.used() + row.owned());
				String cost = row.maxed() ? "Maxed" : row.priced() ? compact(row.instant()) : "Not on Bazaar";
				String progress = have + " / " + shard.need();
				int costW = GuiDraw.menuWidth(font, cost);
				int progressW = GuiDraw.smallWidth(font, progress);
				float right = bx + cardW - 8;
				GuiDraw.menu(graphics, font, clip(font, shard.name(), right - costW - 8 - textX), textX, by + 7, tierColor(shard.rarity()));
				GuiDraw.menu(graphics, font, cost, right - costW, by + 7, row.maxed() ? gold : StageUi.TEXT);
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
		float w = GuiDraw.menuWidth(font, label) + 14;
		boolean hover = GuiDraw.hovered(mouseX, mouseY, x, y, w, 18);
		if (on || hover) {
			GuiDraw.roundedFine(graphics, x, y, w, 18, StageUi.CONTROL_R, on ? StageUi.TILE_SEL : StageUi.CHIP_HOVER);
		}
		GuiDraw.menu(graphics, font, label, x + 7, GuiDraw.middle(y, 18), on ? StageUi.TEXT : hover ? SignatureLook.SOFT : StageUi.MUTED);
		hits.add(new Hit(x, y, w, 18, click));
		return x + w + 4;
	}

	/** Kuudra clears and best wave per tier, faction reputation, Dojo scores, minibosses and the Matriarch. */
	private void drawKuudra(GuiGraphicsExtractor graphics, Font font, int mouseX, int mouseY, float x, float y, float w, float h, ProfileViewer.Profile profile) {
		dev.stray.client.profile.KuudraData.Info info = dev.stray.client.profile.KuudraData.info(profile.id());
		if (!info.any()) {
			GuiDraw.menu(graphics, font, "No Crimson Isle data on this profile.", x + 12, y + 14, StageUi.MUTED);
			return;
		}
		float pad = 10;
		float left = x + pad;
		float top = y + pad;
		float innerW = w - pad * 2;
		int gold = 0xFFFFAA00;

		sectionTitle(graphics, font, left, top, innerW, new ItemStack(Items.FIRE_CHARGE), "Kuudra");
		String runs = prettyNumber(info.totalClears()) + " runs";
		GuiDraw.menu(graphics, font, runs, left + innerW - GuiDraw.menuWidth(font, runs), top + 3, StageUi.MUTED);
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
			GuiDraw.menu(graphics, font, prettyNumber(info.clears()[i]), tx + 8, top + 18, top1 ? gold : StageUi.TEXT);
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
		if (info.minibosses().isEmpty()) {
			GuiDraw.small(graphics, font, "None killed yet", left + 2, top, StageUi.MUTED);
			top += 14;
		} else {
			for (String boss : info.minibosses()) {
				GuiDraw.menu(graphics, font, clip(font, boss, leftW - 4), left + 2, top, StageUi.TEXT);
				top += 13;
			}
		}
		top += 4;
		GuiDraw.small(graphics, font, "Matriarch: " + info.pearls() + (info.pearls() == 1 ? " pearl" : " pearls") + " last time", left + 2, top, StageUi.MUTED);

		// Dojo.
		float dy = colTop;
		sectionTitle(graphics, font, rx, dy, rightW, new ItemStack(Items.IRON_SWORD), "Dojo");
		String total = prettyNumber(info.dojoTotal()) + " points";
		GuiDraw.menu(graphics, font, total, rx + rightW - GuiDraw.menuWidth(font, total), dy + 3, StageUi.MUTED);
		dy += 20;
		int tests = dev.stray.client.profile.KuudraData.DOJO.length;
		float lineH = 16;
		card(graphics, rx, dy, rightW, tests * lineH + 8, 8, Theme.CARD, LINE);
		dy += 4;
		float timeW = 44;
		for (int i = 0; i < tests; i++) {
			int points = info.dojoPoints()[i];
			String name = dev.stray.client.profile.KuudraData.DOJO[i][1];
			String score = prettyNumber(points);
			String time = clock(info.dojoTimeMs()[i]);
			float my = GuiDraw.middle(dy, lineH);
			GuiDraw.menu(graphics, font, name, rx + 8, my, points > 0 ? StageUi.TEXT : StageUi.MUTED);
			GuiDraw.menu(graphics, font, score, rx + rightW - 8 - timeW - GuiDraw.menuWidth(font, score), my, points >= 1000 ? gold : StageUi.TEXT);
			GuiDraw.menu(graphics, font, time, rx + rightW - 8 - GuiDraw.menuWidth(font, time), my, StageUi.MUTED);
			if (GuiDraw.hovered(mouseX, mouseY, rx, dy, rightW, lineH)) {
				tooltip = name + "\nBest score: " + score + (info.dojoTimeMs()[i] > 0 ? "\nTime: " + time : "");
			}
			dy += lineH;
		}
	}

	/** One faction line with its reputation and a bar against the higher of the two; returns the y after it. */
	private float factionRow(GuiGraphicsExtractor graphics, Font font, float x, float y, float w, String name, double rep, double best, boolean selected, int color) {
		String value = String.format(Locale.ROOT, "%,.0f", rep);
		GuiDraw.menu(graphics, font, name, x + 8, y, selected ? color : StageUi.MUTED);
		GuiDraw.menu(graphics, font, value, x + w - 8 - GuiDraw.menuWidth(font, value), y, selected ? StageUi.TEXT : StageUi.MUTED);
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
			GuiDraw.menu(graphics, font, ProfileViewer.itemsLoading() ? "Loading gear..." : "Gear is hidden or empty.", x + 12, y + 14, StageUi.MUTED);
			return;
		}
		float modelW = Mth.clamp(w * 0.30f, 120f, 190f);
		float rx = x + modelW + 14;
		float rw = x + w - 8 - rx;
		int hovered = -1;

		// Right side first so a hovered wardrobe set can be previewed on the model.
		float cy = y + 4;
		float gap = 2f;
		slot = Mth.clamp((rw - 8 * gap) / 9f, 16f, 26f);
		float step = slot + gap;
		StageUi.label(graphics, font, "WEARING", rx, cy, StageUi.MUTED);
		float eqX = rx + 4 * step + 14;
		StageUi.label(graphics, font, "EQUIPMENT", eqX, cy, StageUi.MUTED);
		cy += 11;
		int[] order = {3, 2, 1, 0};
		for (int i = 0; i < 4; i++) {
			drawSlot(graphics, font, mouseX, mouseY, rx + i * step, cy, profile.armor().at(i < profile.armor().size() ? order[i] : i));
			drawSlot(graphics, font, mouseX, mouseY, eqX + i * step, cy, extras.equipment().at(i));
		}
		cy += slot + 10;

		boolean hasEquipWardrobe = !extras.equipmentWardrobe().vacant();
		boolean showEquip = hasEquipWardrobe && equipPage < 0;
		float tabX = rx;
		tabX = paneChip(graphics, font, mouseX, mouseY, tabX, cy - 2, "Wardrobe", !showEquip, () -> equipPage = 0);
		if (hasEquipWardrobe) {
			tabX = paneChip(graphics, font, mouseX, mouseY, tabX, cy - 2, "Equipment Wardrobe", showEquip, () -> equipPage = -1);
		}
		ProfileViewer.Bag bag = showEquip ? extras.equipmentWardrobe() : extras.wardrobe();
		int pages = Math.max(1, (int) Math.ceil(bag.size() / 36.0));
		wardrobePage = Mth.clamp(wardrobePage, 0, pages - 1);
		if (pages > 1) {
			float px = x + w - 8;
			for (int i = pages - 1; i >= 0; i--) {
				String label = String.valueOf(i + 1);
				float pw = GuiDraw.menuWidth(font, label) + 12;
				px -= pw;
				boolean on = i == wardrobePage;
				boolean over = GuiDraw.hovered(mouseX, mouseY, px, cy - 2, pw, 16);
				if (on || over) {
					GuiDraw.roundedFine(graphics, px, cy - 2, pw, 16, StageUi.CONTROL_R, on ? StageUi.TILE_SEL : StageUi.CHIP);
				}
				GuiDraw.menu(graphics, font, label, px + 6, GuiDraw.middle(cy - 2, 16), on ? StageUi.TEXT : StageUi.MUTED);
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
			GuiDraw.menu(graphics, font, String.valueOf(wardrobePage * 9 + col + 1), sx + (slot - GuiDraw.menuWidth(font, String.valueOf(wardrobePage * 9 + col + 1))) * 0.5f, cy - 11, col == equippedCol ? StageUi.TEXT : StageUi.FAINT);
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
		float stageH = h - 18;
		StageUi.floor(graphics, x + modelW * 0.5f, PlayerPreview.equippedFeet(y + 2, modelW - 4, stageH - 10, 70f, snap.uuid()), Math.min(56f, modelW * 0.34f));
		hits.add(new Hit(x, y, modelW, stageH, () -> rotating = true));
		PlayerPreview.drawEquipped(
			graphics,
			x + 2,
			y + 2,
			modelW - 4,
			stageH - 10,
			yaw,
			0f,
			new PlayerPreview.View(viewScale, viewCx, viewCy, viewLift),
			gear,
			70f,
			skinOf(snap),
			snap.uuid()
		);
		GuiDraw.menu(graphics, font, caption, x + (modelW - GuiDraw.menuWidth(font, caption)) * 0.5f, y + h - 12, StageUi.FAINT);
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
				GuiDraw.menu(graphics, font, "Loading inventory...", x + 12, y + 14, StageUi.MUTED);
			} else {
				GuiDraw.menu(graphics, font, "Inventory is hidden or empty.", x + 12, y + 14, StageUi.MUTED);
			}
			return;
		}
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
			float cw = GuiDraw.menuWidth(font, label) + 14 + 5;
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
				float pw = GuiDraw.menuWidth(font, label) + 12;
				if (px + pw > x + w - 120 && px > x + 8) {
					px = x + 8;
					rowY += 19;
				}
				boolean on = i == itemPage;
				boolean over = GuiDraw.hovered(mouseX, mouseY, px, rowY, pw, 16);
				if (on || over) {
					GuiDraw.roundedFine(graphics, px, rowY, pw, 16, StageUi.CONTROL_R, on ? StageUi.TILE_SEL : StageUi.CHIP);
				}
				GuiDraw.menu(graphics, font, label, px + 6, GuiDraw.middle(rowY, 16), on ? StageUi.TEXT : StageUi.MUTED);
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
			float vx = x + w - 10 - GuiDraw.menuWidth(font, mp);
			GuiDraw.menu(graphics, font, mp, vx, GuiDraw.middle(rowY, 16), 0xFFE7B0FF);
			StageUi.label(graphics, font, "MAGICAL POWER", vx - 6 - StageUi.labelWidth(font, "MAGICAL POWER"), GuiDraw.middle(rowY, 16) + 1, StageUi.MUTED);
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
			GuiDraw.menu(graphics, font, "Nothing in this bag.", gridX, gridY + 6, StageUi.MUTED);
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
		float w = GuiDraw.menuWidth(font, label) + 14;
		boolean over = GuiDraw.hovered(mouseX, mouseY, x, y, w, 16);
		card(graphics, x, y, w, 16, 5, on || over ? Theme.CARD_HOVER : Theme.CARD, on ? ACC : LINE);
		GuiDraw.menu(graphics, font, label, x + 7, GuiDraw.middle(y, 16), on ? ACC : StageUi.TEXT);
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
		paintItem(graphics, font, icon, x, y - 1, 16, false);
		GuiDraw.menu(graphics, font, title, x + 20, y + 3, ACC);
		float lineX = x + 24 + GuiDraw.menuWidth(font, title);
		if (lineX + 12 < x + w) {
			GuiDraw.rounded(graphics, lineX, y + 6, x + w - lineX, 1, 0.5f, LINE);
		}
	}

	private void infoRow(
		GuiGraphicsExtractor graphics,
		Font font,
		int mouseX,
		int mouseY,
		float x,
		float y,
		float w,
		ItemStack icon,
		String label,
		String value,
		String tip
	) {
		boolean hover = GuiDraw.hovered(mouseX, mouseY, x, y, w, 20);
		if (hover) {
			GuiDraw.rounded(graphics, x - 2, y - 1, w + 4, 20, 4, 0x10FFFFFF);
			tooltip = tip == null || tip.isBlank() ? label + "  " + value : tip;
		}
		paintItem(graphics, font, icon, x, y, 18, false);
		GuiDraw.menu(graphics, font, label, x + 22, GuiDraw.middle(y, 18), StageUi.MUTED);
		GuiDraw.menu(graphics, font, value, x + w - GuiDraw.menuWidth(font, value), GuiDraw.middle(y, 18), StageUi.TEXT);
	}

	private float skillChips(
		GuiGraphicsExtractor graphics,
		Font font,
		int mouseX,
		int mouseY,
		float x,
		float y,
		float w,
		float maxY,
		List<ProfileViewer.Skill> skills
	) {
		float cx = x;
		float cy = y;
		for (ProfileViewer.Skill skill : skills) {
			String level = String.valueOf(skill.level());
			float cw = 16 + 4 + GuiDraw.menuWidth(font, level) + 8;
			if (cx + cw > x + w && cx > x) {
				cx = x;
				cy += CHIP_H + 4;
			}
			if (cy + CHIP_H > maxY) {
				return cy;
			}
			boolean hover = GuiDraw.hovered(mouseX, mouseY, cx, cy, cw, CHIP_H);
			card(graphics, cx, cy, cw, CHIP_H, 6, hover ? Theme.CARD_HOVER : Theme.CARD, hover ? ACC : LINE);
			paintItem(graphics, font, skillIcon(skill.name()), cx + 3, cy + 3, 16, false);
			GuiDraw.menu(graphics, font, level, cx + 22, GuiDraw.middle(cy, CHIP_H), StageUi.TEXT);
			if (hover) {
				tooltip = skill.name() + "  " + skill.level() + " / " + skill.cap();
			}
			cx += cw + 5;
		}
		return cy + CHIP_H;
	}

	private float slayerChips(
		GuiGraphicsExtractor graphics,
		Font font,
		int mouseX,
		int mouseY,
		float x,
		float y,
		float w,
		float maxY,
		List<ProfileViewer.Slayer> slayers
	) {
		float cx = x;
		float cy = y;
		for (ProfileViewer.Slayer slayer : slayers) {
			String level = String.valueOf(slayer.level());
			float cw = 16 + 4 + GuiDraw.menuWidth(font, level) + 8;
			if (cx + cw > x + w && cx > x) {
				cx = x;
				cy += CHIP_H + 4;
			}
			if (cy + CHIP_H > maxY) {
				return cy;
			}
			boolean hover = GuiDraw.hovered(mouseX, mouseY, cx, cy, cw, CHIP_H);
			card(graphics, cx, cy, cw, CHIP_H, 6, hover ? Theme.CARD_HOVER : Theme.CARD, hover ? ACC : LINE);
			paintItem(graphics, font, slayerIcon(slayer.name()), cx + 3, cy + 3, 16, false);
			GuiDraw.menu(graphics, font, level, cx + 22, GuiDraw.middle(cy, CHIP_H), StageUi.TEXT);
			if (hover) {
				tooltip = slayer.name() + "  " + slayer.level() + "  " + compact(slayer.xp()) + " xp";
			}
			cx += cw + 5;
		}
		return cy + CHIP_H;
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
		GuiDraw.menu(graphics, font, label, x + (w - GuiDraw.menuWidth(font, label)) * 0.5f, GuiDraw.middle(y, 18), hover ? StageUi.TEXT : StageUi.MUTED);
		hits.add(new Hit(x, y, w, 18, click));
	}

	/** Borderless soft card; selected ones get a faint white edge. */
	private static void card(GuiGraphicsExtractor graphics, float x, float y, float w, float h, float r, int fill, int line) {
		int f = fill == Theme.CARD_HOVER ? StageUi.CHIP_HOVER : fill == Theme.PANEL ? SignatureLook.BG : StageUi.CHIP;
		float radius = Math.min(StageUi.CONTROL_R, Math.min(w, h) * 0.5f);
		float[] b = GuiDraw.snap(graphics, x, y, w, h);
		GuiDraw.roundedFine(graphics, b[0], b[1], b[2], b[3], radius, f);
		GuiDraw.hairline(graphics, b[0], b[1], b[2], b[3], radius, line == ACC ? SignatureLook.LINE_HOT : SignatureLook.LINE);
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

	private static ItemStack perkTooltip(String id, int level, boolean on) {
		ItemStack stack = perkIcon(id, on, level);
		String title = (on ? "§a" : "§c") + perkName(id);
		List<String> lore = new ArrayList<>();
		if (on) {
			int max = perkMax(id);
			lore.add(perkMaxed(id, level) ? "§7Level " + level : "§7Level " + level + "§8/" + max);
		} else {
			lore.add("§cLocked");
		}
		String desc = perkDesc(id);
		if (!desc.isBlank()) {
			lore.add("");
			lore.add("§7" + desc);
		}
		ItemText.fromLegacy(title, lore).apply(stack);
		return stack;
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
		return Map.copyOf(heads);
	}

	private static int tierColor(String tier) {
		return switch (tier == null ? "" : tier.toLowerCase(Locale.ROOT)) {
			case "uncommon" -> 0xFF55FF55;
			case "rare" -> 0xFF5555FF;
			case "epic" -> 0xFFAA00AA;
			case "legendary" -> 0xFFFFAA00;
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

	private static ProfileViewer.Skill skill(ProfileViewer.Profile profile, String name) {
		for (ProfileViewer.Skill skill : profile.skills()) {
			if (name.equals(skill.name())) {
				return skill;
			}
		}
		return new ProfileViewer.Skill(name, 0, 60, 0, 0f);
	}

	private static String skyblockLevel(ProfileViewer.Profile profile) {
		int level = profile.skyblockLevel();
		int progress = Math.max(0, Math.min(99, Math.round(profile.skyblockProgress() * 100f)));
		if (progress <= 0) {
			return String.valueOf(level);
		}
		return level + "." + (progress < 10 ? "0" + progress : String.valueOf(progress));
	}

	private static String kd(ProfileViewer.Profile profile) {
		if (profile.deaths() <= 0L) {
			return compact(profile.kills()) + "/0";
		}
		double ratio = profile.kills() / (double) profile.deaths();
		return compact(profile.kills()) + "/" + compact(profile.deaths()) + "  " + trim(ratio);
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
		if (GuiDraw.menuWidth(font, text) <= max) {
			return text;
		}
		String trimmed = text;
		while (trimmed.length() > 1 && GuiDraw.menuWidth(font, trimmed + "..") > max) {
			trimmed = trimmed.substring(0, trimmed.length() - 1);
		}
		return trimmed + "..";
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubled) {
		double lx = localX(event.x());
		double ly = localY(event.y());
		queryFocused = false;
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
		if (event.isEscape() || (minecraft != null && minecraft.options.keyInventory.matches(event)) || StrayClient.profileKey(event)) {
			onClose();
			return true;
		}
		return super.keyPressed(event);
	}

	@Override
	public boolean charTyped(CharacterEvent event) {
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
