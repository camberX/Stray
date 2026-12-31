package dev.stray.client.ui;

import com.mojang.blaze3d.platform.InputConstants;
import dev.stray.client.StrayClient;
import dev.stray.client.combat.AutoClicker;
import dev.stray.client.combat.OdinClicks;
import dev.stray.client.config.EntityKind;
import dev.stray.client.config.EntityVisuals;
import dev.stray.client.config.UnloadState;
import dev.stray.client.farming.FarmingHud;
import dev.stray.client.farming.JacobContestTracker;
import dev.stray.client.config.StrayConfig;
import dev.stray.client.input.MouseButtons;
import dev.stray.client.location.SkyblockLocation;
import dev.stray.client.mining.CrystalHollows;
import dev.stray.client.mining.MiningAreas;
import dev.stray.client.mining.MiningTracker;
import dev.stray.client.mining.TitaniumTracker;
import dev.stray.client.net.StrayLive;
import dev.stray.client.render.GlowBlurRadius;
import dev.stray.client.movement.CommandRings;
import dev.stray.client.pip.PipCapture;
import dev.stray.client.render.GuiDraw;
import dev.stray.client.render.HudStats;
import dev.stray.client.render.EspMobPrint;
import dev.stray.client.render.MobCatalog;
import dev.stray.client.render.NametagRenderer;
import dev.stray.client.render.PlayerPreview;
import dev.stray.client.render.Starfield;
import dev.stray.client.util.Chat;
import dev.stray.client.util.Utils;
import dev.stray.client.visual.CustomCape;
import dev.stray.client.visual.NickHider;
import dev.stray.client.visual.NickSteal;
import dev.stray.client.visual.ShopCape;
import dev.stray.client.visual.WorldTint;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.PlayerFaceExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.PlayerSkin;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.DoubleConsumer;

public class StrayScreen extends Screen {
	private static final float MENU_W = 400;
	private static final float MENU_H = 268;
	private static final float SIDEBAR_W = 88;
	private static final float TOOLBAR_H = 22;
	private static final float ROW = 16;
	private static final float COL_GAP = 10;
	private static final float PAD = 8;
	private static final float CARD_PAD = 8;
	private static final float CARD_HEAD = 20;
	private static final float ACTION_W = 54;
	private static final float ICON_SLOT = 14;
	private static final float CATEGORY_ICON = 1.55f;
	private static final float CATEGORY_ICON_LINE = 9.0f;
	private static final float PICKER_W = 132;
	private static final float PICKER_H = 140;
	private static final float PANEL_W = 168;
	private static final float FEATURE_W = 176;
	private static final float SETTINGS_H = 480;
	private static final float FONT_SEARCH_H = 14;
	private static final float FONT_ROW = 16;
	private static final float COG_W = 14;

	private enum Group {
		WORLD("WORLD", "World", MenuFont.GLOBE),
		ESP("VISUALS", "Visuals", MenuFont.EYE),
		COMBAT("COMBAT", "Combat", MenuFont.SWORD),
		HUD("HUD", "HUD", MenuFont.DISPLAY),
		MINING("MINING", "Mining", MenuFont.DIAMOND),
		FARMING("FARMING", "Farming", MenuFont.GRAIN),
		MISC("MISC", "Misc", MenuFont.CATEGORY),
		PLAYER("PLAYER", "Player", MenuFont.PERSON),
		THEME("THEME", "Theme", MenuFont.PALETTE);

		final String label;
		final String caption;
		final String glyph;

		Group(String label, String caption, String glyph) {
			this.label = label;
			this.caption = caption;
			this.glyph = glyph;
		}
	}

	private enum Tab {
		WORLD("Atmosphere", Group.WORLD),
		CAMERA("Camera", Group.WORLD),
		ESP("ESP", Group.ESP),
		PLAYERS("Players", Group.ESP),
		CATALOG("Mobs", Group.ESP),
		STARS("Stars", Group.ESP),
		COMBAT("Combat", Group.COMBAT),
		OVERLAY("Widgets", Group.HUD),
		MEDIA("Media", Group.HUD),
		BARS("Vanilla", Group.HUD),
		MINING("Dwarven", Group.MINING),
		HOLLOWS("Hollows", Group.MINING),
		FARMING("HUD", Group.FARMING),
		GARDEN("Garden", Group.FARMING),
		GREENHOUSE("DNA", Group.FARMING),
		TOOLS("Tools", Group.MISC),
		MENUS("Menus", Group.MISC),
		KEYS("Keys", Group.MISC),
		STATUS("Status", Group.MISC),
		PLAYER("Player", Group.PLAYER),
		SETTINGS("Theme", Group.THEME);

		final String label;
		final Group group;

		Tab(String label, Group group) {
			this.label = label;
			this.group = group;
		}
	}

	enum Feature {
		WORLD("World tint", 4),
		SKY("Skybox", 4),
		FOG("Fog", 5),
		VIEW("Aspect", 3),
		MOTION("Motion blur", 3),
		MONOCHROME("Monochrome", 10),
		SPACE_ROOF("Space roof", 30),
		WAYPOINTS("Waypoints", 11),
		ROUTES("Routes", 8),
		SCHIZOPHRENIA("Schizophrenia", 11),
		HELD_ITEM("Held item", 7),
		FILL("Shader", 8),
		AUTO_CLICKER("Auto clicker", 8),
		AUTO_EXPERIMENTS("Auto experiments", 11),
		EXPERIMENT_SOLVER("Experiment solver", 5),
		MOB("Mob glow", 3),
		STAR("Star mobs", 5),
		STAR_HAZE("Star mob haze", 4),
		BLOCK("Block outline", 1),
		STORAGE_OVERLAY("Storage overlay", 3),
		CONTAINER_VALUE("Container value", 5),
		THEMED_BOSS_BAR("Themed boss bar", 1),
		THEMED_GUIS("Themed GUIs", 6),
		TALISMAN_GUIDE("Talisman guide", 1),
		CHEST("Powder Mining", 6),
		FX_PROCS("Pristine procs", 32),
		FX_TRACKER("Proc tracker", 2),
		RINGS("Command rings", 4),
		LOADOUTS("Loadouts", 13),
		WARDROBE("Wardrobe", 10),
		NUCLEUS("Nucleus alerts", 2),
		WATERMARK("Watermark", 4),
		MUSIC("Music", 4),
		PIP("Picture in picture", 3),
		RAWMATS("Raw mats", 3),
		MINING("Mining HUDs", 24),
		COMMISSIONS("Commissions", 5),
		TITANIUM("Commission ESP", 9),
		CORPSE_ESP("Corpse ESP", 2),
		GEMSTONE("Gemstone ESP", 9),
		CRYSTAL("CH waypoints", 5),
		METAL("Metal detector", 1),
		CH_MAP("CH map", 1),
		FARMING("Yaw / Pitch", 1),
		INVENTORY("Inventory", 5),
		PLOTS("Garden plots", 1),
		PEST("Pest ESP", 6),
		PEST_COOLDOWN("Pest cooldown", 3),
		PEST_ALERT("Pest alert", 7),
		POSITION_ALERTS("Position alerts", 9),
		TERMINALS("Terminal GUI", 15),
		LEAP_MENU("Leap menu", 10),
		LAG_TRACKER("Lag tracker", 4),
		PLAYER_SIZE("Player size", 5),
		HIT_FLASH("Hit flash", 3),
		TRAJECTORIES("Trajectories", 8),
		KILL_BURST("Kill burst", 4),
		SALVATION_BEAM("Salvation beam", 4),
		HIT_SOUNDS("Arrow hit sounds", 5),
		SWING_TRAIL("Swing trail", 4),
		ALIGN_BOT("Align triggerbot", 2),
		AUTO_HARP("Auto harp", 1),
		DIANA("Diana", 3 + 7 + dev.stray.client.diana.DianaWarp.WARPS.length),
		AUTO_I4("Auto I4", 10),
		SECRET_HITBOXES("Hitboxes", 6),
		ETHERWARP_AIM("Etherwarp aim", 1),
		F7_TITLES("F7 titles", 6),
		TERM_HIGHLIGHT("Terminal highlight", 5),
		RUN_SPLITS("Run splits", 4),
		SCOREBOARD("Scoreboard", 2),
		PLAYER_HUD("Player HUD", 6),
		HUD_GLOW("HUD glow", 5),
		DOOR_ESP("Wither door ESP", 11),
		SECRET_WAYPOINTS("Secret waypoints", 11),
		CROSSHAIR("Custom crosshair", 5),
		PARTY_STATS("Party stats", 2),
		AUTO_LEAP("Auto leap", 1),
		AUTO_RAG("Auto rag", 1),
		AUTO_CRIT("Auto crit", 1),
		FAST_LEAP("Fast leap", 1),
		AUTO_HOTBAR("Auto hotbar", 8),
		AUTO_PET("Auto pet", 3),
		AUTO_LOADOUT("Auto loadout", 3),
		SMOOTH_HOTBAR("Smooth hotbar", 1),
		M4_ALL("M4 Features", 0),
		M4_BEAR("Spirit Bear", 6),
		M4_HIGHLIGHT("Mob highlight", 15),
		M4_WAYPOINTS("M4 waypoints", dev.stray.Edition.LEGIT ? 9 : 10),
		M4_STUN("Stun", 5),
		M4_OVERKILL("Overkill", 3),
		M4_TITLES("M4 titles", 9),
		M4_MOBS("Mob counter", 11),
		M4_DECOY("Decoy", dev.stray.Edition.LEGIT ? 5 : 6),
		M4_TAC("Tac", 5),
		M4_HIDE("Hide messages", 9),
		M4_STATS("Extra stats", 3),
		M4_SOUNDS("M4 sounds", 3),
		M4_OPTIMIZER("Render optimizer", 7),
		M4_TRAJ("Trajectories", 4),
		M4_RABBITS("Rabbits", 10),
		DUNGEON_MAP("Dungeon map", dev.stray.Edition.LEGIT ? 8 : 9),
		AUTO_DNA("Auto DNA", 5),
		AUTO_EXCAVATOR("Auto excavator", 6),
		NAMETAGS("Nametags", 6),
		HEALTH("Health bar", 7),
		BOX("2D box", 5),
		ACCENT("Accent", 4),
		PANE("Pane", 2),
		WINDOW("Window", 3),
		SCALE("Menu scale", 2),
		NICK("Nick hider", 2),
		CAPE("Cape", 5),
		COSMETICS("Cosmetics", 2),
		SHORTCUTS("Shortcuts", 2),
		COMMAND_KEYS("Command keys", 2),
		CHAT_FILTER("Chat filter", 2),
		VISUAL_WORDS("Visual words", 3),
		CHAT_STACK("Stack messages", 2),
		CHEST_LOOT("Chest loot", 2),
		SKIN("Client skin", 4),
		SLAYER_HUD("Slayer HUD", 5),
		SLAYER_PROFIT("Profit tracker", 5),
		SLAYER_RNG("RNG meter", 2),
		SLAYER_KILLS("Remaining kills", 4),
		SLAYER_LEVEL("Level progress", 4),
		SLAYER_ALERTS("Slayer alerts", 12),
		SLAYER_ESP("Slayer ESP", 18),
		SLAYER_WOLF("Sven Packmaster", 8),
		SLAYER_VOID("Voidgloom", 7),
		SLAYER_INFERNO("Inferno", 9),
		SLAYER_VAMPIRE("Bloodfiend", 20),
		SLAYER_CLEANUP("Slayer cleanup", 9);

		final String title;
		private final int baseRows;

		Feature(String title, int rows) {
			this.title = title;
			this.baseRows = rows;
		}

		int rows() {
			return dev.stray.Edition.LEGIT ? fullRows() - legitHidden() : fullRows();
		}

		/** Rows Stray Legit leaves out: Through walls, the vacuum keybind, auto loadout. */
		private int legitHidden() {
			return switch (this) {
				case FILL, MOB, STAR, CHEST, CRYSTAL, HEALTH, BOX, NAMETAGS -> 1;
				case GEMSTONE, TITANIUM -> 2;
				case PEST -> 3;
				case LEAP_MENU -> 1;
				case DIANA -> 3;
				case TRAJECTORIES -> 8;
				case COMMISSIONS -> 3;
				case WAYPOINTS -> 1;
				case ROUTES -> 1;
				case PEST_COOLDOWN -> 1 + (StrayConfig.get().pestLoadoutSwap ? 1 : 0);
				default -> 0;
			};
		}

		private int fullRows() {
			if (this == M4_ALL) {
				return m4Rows();
			}
			if (this == LEAP_MENU) {
				return baseRows + (StrayConfig.get().leapSorting == dev.stray.client.dungeon.LeapMenu.CUSTOM ? 1 : 0);
			}
			if (this == TRAJECTORIES) {
				return baseRows + (!dev.stray.Edition.LEGIT && StrayConfig.get().trajectoriesHaze ? 3 : 0);
			}
			if (this == POSITION_ALERTS) {
				return baseRows + 6 * StrayConfig.get().positionAreas.size();
			}
			if (this == PEST_ALERT && "pest-sound".equals(dropdownOpen)) {
				return baseRows + dev.stray.client.farming.PestAlert.SOUND_LABELS.length;
			}
			if (this == PIP && "pip".equals(dropdownOpen)) {
				return baseRows + PipCapture.windowsForMenu().size();
			}
			if (this == MUSIC && "music".equals(dropdownOpen)) {
				return baseRows + StrayConfig.MUSIC_LAYOUTS.length;
			}
			if (this == PEST_COOLDOWN) {
				return baseRows + 1 + (StrayConfig.get().pestLoadoutSwap ? 1 : 0);
			}
			if (this == LOADOUTS) {
				return baseRows + 1 + (StrayConfig.get().loadoutSwapTri ? 1 : 0);
			}
			if (this == BOX && visualsKind == EntityKind.STAR && !dev.stray.Edition.LEGIT) {
				return baseRows + 1 + (StrayConfig.get().starVisuals.boxStreamproof ? 5 : 0);
			}
			if (this == DUNGEON_MAP) {
				StrayConfig c = StrayConfig.get();
				boolean full = !dev.stray.Edition.LEGIT;
				return 33 + (c.dungeonMapInfo ? dev.stray.client.dungeon.map.DungeonScore.ASSUME.length : 0) + (c.dungeonMapStyle == 1 ? 3 : 0) + (full ? 2 : 0) + (full && c.dungeonMapCheater ? 1 : 0) + (c.dungeonMapRoomInfo >= 2 ? 1 : 0)
					+ (c.dungeonMapClassBorders ? 0 : 1) + (c.dungeonMapSelfArrow ? 1 : 0);
			}
			if (this == GEMSTONE) {
				return baseRows + (foldedGroups.contains("gems") ? 0 : dev.stray.client.mining.GemstoneTracker.Gem.values().length);
			}
			if (this == SCOREBOARD) {
				return baseRows + ("scoreboardstyle".equals(dropdownOpen) ? dev.stray.client.render.ScoreboardStrip.STYLES.length : 0)
					+ (StrayConfig.get().scoreboardStyle == 1 ? 2 + ("scoreboardteam".equals(dropdownOpen) ? dev.stray.client.render.ScoreboardStrip.TEAM.length : 0) : 0);
			}
			if (this == SECRET_WAYPOINTS) {
				return baseRows + 2 * Integer.bitCount(StrayConfig.get().secretWaypointTypes);
			}
			if (this == HUD_GLOW) {
				StrayConfig c = StrayConfig.get();
				return baseRows + c.hudGlowMode + (c.hudGlowBreathe || c.hudGlowMode == dev.stray.client.render.HudGlow.TWO ? 1 : 0)
					+ ("hudglow".equals(dropdownOpen) ? dev.stray.client.render.HudGlow.COLORS.length : 0);
			}
			if (this == PLAYER_HUD) {
				int stats = StrayConfig.get().playerHudStats;
				return baseRows + Integer.bitCount(stats) + (stats & 1) + (StrayConfig.get().playerHudBar ? 1 : 0)
					+ (foldedGroups.contains("playerstats") ? 0 : dev.stray.client.render.PlayerHud.LABELS.length)
					+ (foldedGroups.contains("playerhide") ? 0 : dev.stray.client.render.PlayerHud.HIDE.length);
			}
			if (this == TERM_HIGHLIGHT) {
				return baseRows + ("termhighlight".equals(dropdownOpen) ? dev.stray.client.dungeon.TerminalHighlight.STYLES.length : 0);
			}
			if (this == CONTAINER_VALUE) {
				return baseRows + ("containervalue".equals(dropdownOpen) ? dev.stray.client.menu.ContainerValue.MODES.length : 0);
			}
			if (this == AUTO_RAG) {
				return 2 + ("ragmode".equals(dropdownOpen) ? 2 : 0) + ("ragwardrobe".equals(dropdownOpen) ? 19 : 0) + ("ragloadout".equals(dropdownOpen) ? 13 : 0);
			}
			if (this == AUTO_CRIT) {
				return 4 + ("critmode".equals(dropdownOpen) ? 2 : 0) + ("critwardrobe".equals(dropdownOpen) ? 19 : 0) + ("critloadout".equals(dropdownOpen) ? 13 : 0);
			}
			if (this == AUTO_LEAP || this == FAST_LEAP) {
				return leapRows(this == AUTO_LEAP);
			}
			if (this == AUTO_I4) {
				StrayConfig c = StrayConfig.get();
				int rows = 8;
				rows += c.autoI4Humanize ? 2 : 0;
				rows += c.autoI4Rod && c.autoI4Mask ? 1 + ("i4order".equals(dropdownOpen) ? 2 : 0) : 0;
				rows += c.autoI4Leap ? 2 + ("i4leapclass".equals(dropdownOpen) ? 4 : 0) : 0;
				rows += c.autoI4Highlight ? (c.autoI4Accent ? 1 : 2) : 0;
				return rows + 1;
			}
			if (this == SECRET_HITBOXES) {
				StrayConfig config = StrayConfig.get();
				return dev.stray.Edition.LEGIT ? 1 : baseRows + (config.secretHitboxLever ? 1 : 0) + (config.secretHitboxButton ? 1 : 0)
					+ ("hitboxmode".equals(dropdownOpen) ? dev.stray.client.dungeon.SecretHitboxes.MODES.length : 0);
			}
			if (this == NICK) {
				return NickSteal.status() == NickSteal.Status.OFF ? 3 : 4;
			}
			if (this == CAPE) {
				return ShopCape.allowed() ? 5 : 1;
			}
			return baseRows;
		}

		float height() {
			return 22 + rows() * ROW + 10;
		}
	}

	private enum PickerTarget {
		WORLD, SKY, FOG, NODE, THEME, PANE, CONTROL, PILL, MOB, STAR, BLOCK, TITANIUM, CHEST, PEST, HELD_ITEM, HELD_ITEM_OUTLINE, FILL, FILL_OUTLINE, MARKS, PATHS, RINGS, HEALTH_FULL, HEALTH_EMPTY, BOX, SLAYER, TERMINAL, TERM_HIGHLIGHT, UID_ACCENT, SIGNATURE_ACCENT, MONOCHROME, SPACE_ROOF, ARGB_FIELD, HIT_FLASH, KILL_BURST, SWING_TRAIL, TRAJECTORIES, SALVATION, AUTO_I4
	}

	/** Which slayer colour the SLAYER picker edits (see SlayerSettings.color). */
	private static String slayerColorKey = "mini";

	/** Which terminal colour the TERMINAL picker edits (see StrayConfig.terminalColor). */
	private static String terminalColorKey = "solution";

	/** Which ARGB config field the ARGB_FIELD picker edits (a StrayConfig field name). */
	private static String argbFieldKey = "dungeonMapBackground";

	private record SearchEntry(String label, Tab tab, String hint) {
	}

	private static final SearchEntry[] SEARCH = {
		new SearchEntry("World tint", Tab.WORLD, "World"),
		new SearchEntry("Lightmap", Tab.WORLD, "World"),
		new SearchEntry("Shader", Tab.WORLD, "World"),
		new SearchEntry("Skybox tint", Tab.WORLD, "World"),
		new SearchEntry("End sky", Tab.WORLD, "World"),
		new SearchEntry("End skybox", Tab.WORLD, "World"),
		new SearchEntry("Aspect ratio", Tab.CAMERA, "Camera"),
		new SearchEntry("Custom fog", Tab.CAMERA, "Camera"),
		new SearchEntry("Motion blur", Tab.CAMERA, "Camera"),
		new SearchEntry("Velocity blur", Tab.CAMERA, "Camera"),
		new SearchEntry("Frame blending", Tab.CAMERA, "Camera"),
		new SearchEntry("Hybrid blur", Tab.CAMERA, "Camera"),
		new SearchEntry("Accumulation blur", Tab.CAMERA, "Camera"),
		new SearchEntry("1.8 skull hold", Tab.CAMERA, "Camera"),
		new SearchEntry("Skull hold", Tab.CAMERA, "Camera"),
		new SearchEntry("Backwards walk", Tab.CAMERA, "Camera"),
		new SearchEntry("1.8 backwards walk", Tab.CAMERA, "Camera"),
		new SearchEntry("Combat", Tab.COMBAT, "Combat"),
		new SearchEntry("Party stats", Tab.COMBAT, "Combat"),
		new SearchEntry("Auto clicker", Tab.COMBAT, "Combat"),
		new SearchEntry("Command rings", Tab.TOOLS, "Tools"),
		new SearchEntry("Show rings", Tab.TOOLS, "Tools"),
		new SearchEntry("Command ring", Tab.TOOLS, "Tools"),
		new SearchEntry("/stray cmd", Tab.TOOLS, "Tools"),
		new SearchEntry("Movement rings", Tab.TOOLS, "Tools"),
		new SearchEntry("WIP DO NOT USE", Tab.TOOLS, "Tools"),
		new SearchEntry("Movement recorder", Tab.TOOLS, "Tools"),
		new SearchEntry("/stray move", Tab.TOOLS, "Tools"),
		new SearchEntry("AOTV", Tab.TOOLS, "Tools"),
		new SearchEntry("Etherwarp", Tab.TOOLS, "Tools"),
		new SearchEntry("Diamond shovel", Tab.TOOLS, "Tools"),
		new SearchEntry("Autoclicker", Tab.COMBAT, "Combat"),
		new SearchEntry("Terminator", Tab.COMBAT, "Combat"),
		new SearchEntry("Auto experiments", Tab.MENUS, "Misc"),
		new SearchEntry("Superpairs", Tab.MENUS, "Misc"),
		new SearchEntry("Auto superpairs", Tab.MENUS, "Misc"),
		new SearchEntry("Skip books", Tab.MENUS, "Misc"),
		new SearchEntry("Skip Titanic", Tab.MENUS, "Misc"),
		new SearchEntry("Skip XP dyes", Tab.MENUS, "Misc"),
		new SearchEntry("Skip bottles", Tab.MENUS, "Misc"),
		new SearchEntry("Skip Guardian pet", Tab.MENUS, "Misc"),
		new SearchEntry("Guardian pet", Tab.MENUS, "Misc"),
		new SearchEntry("Chronomatron", Tab.MENUS, "Misc"),
		new SearchEntry("Ultrasequencer", Tab.MENUS, "Misc"),
		new SearchEntry("Click delay", Tab.MENUS, "Misc"),
		new SearchEntry("Serum count", Tab.MENUS, "Misc"),
		new SearchEntry("Disabled potions", Tab.MENUS, "Menus"),
		new SearchEntry("Toggle Potion Effects", Tab.MENUS, "Menus"),
		new SearchEntry("Potion effects", Tab.MENUS, "Menus"),
		new SearchEntry("Held item shader", Tab.ESP, "Held item"),
		new SearchEntry("Item shader", Tab.ESP, "Held item"),
		new SearchEntry("Held item outline", Tab.ESP, "Held item"),
		new SearchEntry("Held item outline color", Tab.ESP, "Held item"),
		new SearchEntry("Item smoke", Tab.ESP, "Held item"),
		new SearchEntry("End portal shader", Tab.ESP, "Held item"),
		new SearchEntry("Portal shader", Tab.ESP, "Held item"),
		new SearchEntry("Galaxy shader", Tab.ESP, "Held item"),
		new SearchEntry("Black hole shader", Tab.ESP, "Held item"),
		new SearchEntry("Ghost", Tab.ESP, "Held item"),
		new SearchEntry("Ghost item", Tab.ESP, "Held item"),
		new SearchEntry("Player fill", Tab.PLAYERS, "Shader"),
		new SearchEntry("Player shader", Tab.PLAYERS, "Shader"),
		new SearchEntry("Player fill ESP", Tab.PLAYERS, "Shader"),
		new SearchEntry("Player fill color", Tab.PLAYERS, "Shader"),
		new SearchEntry("Player fill outline", Tab.PLAYERS, "Shader"),
		new SearchEntry("Player fill portal", Tab.PLAYERS, "Shader"),
		new SearchEntry("Player fill outline color", Tab.PLAYERS, "Shader"),
		new SearchEntry("Fill star mobs", Tab.STARS, "Shader"),
		new SearchEntry("Shader star mobs", Tab.STARS, "Shader"),
		new SearchEntry("Star shader", Tab.STARS, "Shader"),
		new SearchEntry("Mob shader", Tab.CATALOG, "Shader"),
		new SearchEntry("Glow ESP", Tab.STARS, "Stars"),
		new SearchEntry("Fill ESP mobs", Tab.PLAYERS, "Shader"),
		new SearchEntry("Shader mobs", Tab.CATALOG, "Shader"),
		new SearchEntry("Fill through walls", Tab.PLAYERS, "Shader"),
		new SearchEntry("Silhouette", Tab.PLAYERS, "Shader"),
		new SearchEntry("Held item silhouette", Tab.ESP, "Held item"),
		new SearchEntry("Mob fill", Tab.PLAYERS, "Players"),
		new SearchEntry("Held fill", Tab.ESP, "Held item"),
		new SearchEntry("Hand fill", Tab.ESP, "Held item"),
		new SearchEntry("Nametag ESP", Tab.PLAYERS, "Players"),
		new SearchEntry("Star mobs", Tab.STARS, "Stars"),
		new SearchEntry("Star mob ESP", Tab.STARS, "Stars"),
		new SearchEntry("Starred mobs", Tab.STARS, "Stars"),
		new SearchEntry("Highlight bats", Tab.STARS, "Stars"),
		new SearchEntry("Highlight fels", Tab.STARS, "Stars"),
		new SearchEntry("Player glow", Tab.PLAYERS, "Players"),
		new SearchEntry("Mob glow", Tab.CATALOG, "Mobs"),
		new SearchEntry("Star glow", Tab.STARS, "Stars"),
		new SearchEntry("Block outline", Tab.ESP, "World"),
		new SearchEntry("Block outline color", Tab.ESP, "World"),
		new SearchEntry("Chest ESP", Tab.HOLLOWS, "Hollows"),
		new SearchEntry("Block marks", Tab.TOOLS, "Tools"),
		new SearchEntry("Middle click waypoint", Tab.TOOLS, "Tools"),
		new SearchEntry("Block waypoint", Tab.TOOLS, "Tools"),
		new SearchEntry("Mark block", Tab.TOOLS, "Tools"),
		new SearchEntry("Fairy souls", Tab.ESP, "World"),
		new SearchEntry("Fairy soul ESP", Tab.ESP, "World"),
		new SearchEntry("Fairy soul tracker", Tab.ESP, "World"),
		new SearchEntry("Chest tracers", Tab.HOLLOWS, "Hollows"),
		new SearchEntry("Mobs", Tab.CATALOG, "Mobs"),
		new SearchEntry("Nametags", Tab.PLAYERS, "Players"),
		new SearchEntry("Nametag style", Tab.PLAYERS, "Players"),
		new SearchEntry("Own nametag", Tab.PLAYERS, "Players"),
		new SearchEntry("Nametag size", Tab.PLAYERS, "Players"),
		new SearchEntry("Nametag opacity", Tab.PLAYERS, "Players"),
		new SearchEntry("Health bar", Tab.PLAYERS, "Players"),
		new SearchEntry("Mob health", Tab.CATALOG, "Mobs"),
		new SearchEntry("Player health", Tab.PLAYERS, "Players"),
		new SearchEntry("Star health", Tab.STARS, "Stars"),
		new SearchEntry("Health side", Tab.PLAYERS, "Players"),
		new SearchEntry("CSGO health", Tab.PLAYERS, "Players"),
		new SearchEntry("Health color", Tab.PLAYERS, "Players"),
		new SearchEntry("2D box", Tab.PLAYERS, "Players"),
		new SearchEntry("Box ESP", Tab.PLAYERS, "Players"),
		new SearchEntry("Mob box", Tab.CATALOG, "Mobs"),
		new SearchEntry("Star box", Tab.STARS, "Stars"),
		new SearchEntry("Mob nametags", Tab.CATALOG, "Mobs"),
		new SearchEntry("Star nametags", Tab.STARS, "Stars"),
		new SearchEntry("Menu scale", Tab.SETTINGS, "Theme"),
		new SearchEntry("HUD opacity", Tab.SETTINGS, "Theme"),
		new SearchEntry("Click GUI style", Tab.MENUS, "Menus"),
		new SearchEntry("GUI style", Tab.MENUS, "Menus"),
		new SearchEntry("Menu stars", Tab.SETTINGS, "Theme"),
		new SearchEntry("HUD stars", Tab.SETTINGS, "Theme"),
		new SearchEntry("Accent outlines", Tab.SETTINGS, "Theme"),
		new SearchEntry("GUI outlines", Tab.SETTINGS, "Theme"),
		new SearchEntry("Keybinds", Tab.KEYS, "Keys"),
		new SearchEntry("Chat peek", Tab.KEYS, "Keys"),
		new SearchEntry("Peek chat", Tab.KEYS, "Keys"),
		new SearchEntry("Command shortcuts", Tab.KEYS, "Keys"),
		new SearchEntry("Shortcuts", Tab.KEYS, "Keys"),
		new SearchEntry("Chat filter", Tab.MENUS, "Menus"),
		new SearchEntry("Compact chat", Tab.MENUS, "Menus"),
		new SearchEntry("Stack messages", Tab.MENUS, "Menus"),
		new SearchEntry("Command alias", Tab.KEYS, "Keys"),
		new SearchEntry("Pass arguments", Tab.KEYS, "Keys"),
		new SearchEntry("Command keys", Tab.KEYS, "Keys"),
		new SearchEntry("Command binds", Tab.KEYS, "Keys"),
		new SearchEntry("Freecam", Tab.KEYS, "Keys"),
		new SearchEntry("World editor", Tab.KEYS, "Keys"),
		new SearchEntry("Build mode", Tab.KEYS, "Keys"),
		new SearchEntry("Ghost blocks", Tab.KEYS, "Keys"),
		new SearchEntry("Shortcut autocomplete", Tab.KEYS, "Keys"),
		new SearchEntry("Slot keys", Tab.MENUS, "Menus"),
		new SearchEntry("Loadout slots", Tab.MENUS, "Menus"),
		new SearchEntry("Wardrobe slots", Tab.MENUS, "Menus"),
		new SearchEntry("1-9", Tab.MENUS, "Menus"),
		new SearchEntry("Open menu", Tab.KEYS, "Keys"),
		new SearchEntry("Menus", Tab.MENUS, "Menus"),
		new SearchEntry("Stray menu", Tab.MENUS, "Menus"),
		new SearchEntry("Array list", Tab.MENUS, "Menus"),
		new SearchEntry("No cursor reset", Tab.MENUS, "Menus"),
		new SearchEntry("Unhook timeout", Tab.MENUS, "Menus"),
		new SearchEntry("Loadouts", Tab.MENUS, "Menus"),
		new SearchEntry("Loadouts menu", Tab.MENUS, "Menus"),
		new SearchEntry("Swap loadouts", Tab.KEYS, "Keys"),
		new SearchEntry("Hide default menu", Tab.MENUS, "Menus"),
		new SearchEntry("Loadout swap", Tab.MENUS, "Menus"),
		new SearchEntry("TriSwap", Tab.MENUS, "Menus"),
		new SearchEntry("Loadouts animation", Tab.MENUS, "Menus"),
		new SearchEntry("Open animation", Tab.MENUS, "Menus"),
		new SearchEntry("Wardrobe", Tab.MENUS, "Menus"),
		new SearchEntry("Wardrobe menu", Tab.MENUS, "Menus"),
		new SearchEntry("Armor Sets", Tab.MENUS, "Menus"),
		new SearchEntry("Profile viewer", Tab.MENUS, "Menus"),
		new SearchEntry("Profile", Tab.MENUS, "Menus"),
		new SearchEntry("/pv", Tab.MENUS, "Menus"),
		new SearchEntry("Storage preview", Tab.MENUS, "Menus"),
		new SearchEntry("Backpack preview", Tab.MENUS, "Menus"),
		new SearchEntry("Ender Chest preview", Tab.MENUS, "Menus"),
		new SearchEntry("Themed GUIs", Tab.MENUS, "Menus"),
		new SearchEntry("Themed chat", Tab.MENUS, "Menus"),
		new SearchEntry("Compact stash", Tab.MENUS, "Menus"),
		new SearchEntry("Stash chat", Tab.MENUS, "Menus"),
		new SearchEntry("Cleaner NPC", Tab.MENUS, "Menus"),
		new SearchEntry("NPC chat", Tab.MENUS, "Menus"),
		new SearchEntry("NPC messages", Tab.MENUS, "Menus"),
		new SearchEntry("Global IRC", Tab.MENUS, "Menus"),
		new SearchEntry("IRC", Tab.MENUS, "Menus"),
		new SearchEntry("Ping spot", Tab.KEYS, "Keys"),
		new SearchEntry("Pickup stash", Tab.MENUS, "Menus"),
		new SearchEntry("Custom chat", Tab.MENUS, "Menus"),
		new SearchEntry("Stray GUIs", Tab.MENUS, "Menus"),
		new SearchEntry("Inventory look", Tab.MENUS, "Menus"),
		new SearchEntry("Chest theme", Tab.MENUS, "Menus"),
		new SearchEntry("Slot outline", Tab.MENUS, "Menus"),
		new SearchEntry("Slot highlight", Tab.MENUS, "Menus"),
		new SearchEntry("Mining HUDs", Tab.MINING, "Mining"),
		new SearchEntry("Crystals", Tab.MINING, "Mining"),
		new SearchEntry("Commission ESP", Tab.MINING, "Mining"),
		new SearchEntry("Gemstone ESP", Tab.MINING, "Mining"),
		new SearchEntry("All areas", Tab.MINING, "Mining"),
		new SearchEntry("Commissions", Tab.MINING, "Mining"),
		new SearchEntry("Pickaxe ability", Tab.MINING, "Mining"),
		new SearchEntry("Ability alert", Tab.MINING, "Mining"),
		new SearchEntry("Farming", Tab.FARMING, "Farming"),
		new SearchEntry("Yaw", Tab.FARMING, "Farming"),
		new SearchEntry("Pitch", Tab.FARMING, "Farming"),
		new SearchEntry("Top down", Tab.FARMING, "Farming"),
		new SearchEntry("Yaw / Pitch", Tab.FARMING, "Farming"),
		new SearchEntry("Farming tool", Tab.FARMING, "Farming"),
		new SearchEntry("Contest prediction", Tab.FARMING, "Farming"),
		new SearchEntry("Crops per second", Tab.FARMING, "Farming"),
		new SearchEntry("Composter overlay", Tab.FARMING, "Farming"),
		new SearchEntry("/recipe", Tab.GARDEN, "Garden"),
		new SearchEntry("/bz", Tab.GARDEN, "Garden"),
		new SearchEntry("Bazaar", Tab.GARDEN, "Garden"),
		new SearchEntry("Garden plots", Tab.GARDEN, "Garden"),
		new SearchEntry("Pest ESP", Tab.GARDEN, "Garden"),
		new SearchEntry("Pest nametag", Tab.GARDEN, "Garden"),
		new SearchEntry("Empty vacuum", Tab.GARDEN, "Garden"),
		new SearchEntry("Pest plot", Tab.GARDEN, "Garden"),
		new SearchEntry("Bag delay", Tab.GARDEN, "Garden"),
		new SearchEntry("Empty Vacuum Bag", Tab.GARDEN, "Garden"),
		new SearchEntry("Pest cooldown", Tab.GARDEN, "Garden"),
		new SearchEntry("Pest alert", Tab.GARDEN, "Garden"),
		new SearchEntry("Crop fever", Tab.GARDEN, "Garden"),
		new SearchEntry("Lasso", Tab.GARDEN, "Garden"),
		new SearchEntry("Reel", Tab.GARDEN, "Garden"),
		new SearchEntry("Swap alert", Tab.GARDEN, "Garden"),
		new SearchEntry("Auto loadout", Tab.GARDEN, "Garden"),
		new SearchEntry("Pest swap", Tab.GARDEN, "Garden"),
		new SearchEntry("Pest cooldown text", Tab.GARDEN, "Garden"),
		new SearchEntry("Garden pests", Tab.GARDEN, "Garden"),
		new SearchEntry("Vacuum", Tab.GARDEN, "Garden"),
		new SearchEntry("Plot widget", Tab.GARDEN, "Garden"),
		new SearchEntry("Configure Plots", Tab.GARDEN, "Garden"),
		new SearchEntry("Auto DNA", Tab.GREENHOUSE, "DNA"),
		new SearchEntry("DNA analyzer", Tab.GREENHOUSE, "DNA"),
		new SearchEntry("Greenhouse DNA", Tab.GREENHOUSE, "DNA"),
		new SearchEntry("Organic Matter", Tab.FARMING, "Farming"),
		new SearchEntry("Composter Fuel", Tab.FARMING, "Farming"),
		new SearchEntry("Watermark", Tab.OVERLAY, "Overlay"),
		new SearchEntry("Custom title", Tab.OVERLAY, "Overlay"),
		new SearchEntry("Music HUD", Tab.MEDIA, "Media"),
		new SearchEntry("Picture in picture", Tab.OVERLAY, "Overlay"),
		new SearchEntry("PiP", Tab.OVERLAY, "Overlay"),
		new SearchEntry("Window capture", Tab.OVERLAY, "Overlay"),
		new SearchEntry("Song Notification", Tab.MEDIA, "Media"),
		new SearchEntry("Song chat", Tab.MEDIA, "Media"),
		new SearchEntry("Now playing chat", Tab.MEDIA, "Media"),
		new SearchEntry("Raw mats", Tab.OVERLAY, "Overlay"),
		new SearchEntry("Remaining materials", Tab.OVERLAY, "Overlay"),
		new SearchEntry("Pickup log", Tab.OVERLAY, "Overlay"),
		new SearchEntry("Skill progress", Tab.OVERLAY, "Overlay"),
		new SearchEntry("Skill HUD", Tab.OVERLAY, "Overlay"),
		new SearchEntry("Skill XP", Tab.OVERLAY, "Overlay"),
		new SearchEntry("Picked up items", Tab.OVERLAY, "Overlay"),
		new SearchEntry("Enchanted materials", Tab.OVERLAY, "Overlay"),
		new SearchEntry("Spotify", Tab.MEDIA, "Media"),
		new SearchEntry("YouTube Music", Tab.MEDIA, "Media"),
		new SearchEntry("Scoreboard", Tab.BARS, "Bars"),
		new SearchEntry("Player HUD", Tab.BARS, "Bars"),
		new SearchEntry("HUD glow", Tab.BARS, "Bars"),
		new SearchEntry("HUD font", Tab.BARS, "Bars"),
		new SearchEntry("Custom crosshair", Tab.BARS, "Bars"),
		new SearchEntry("Boss bar", Tab.BARS, "Bars"),
		new SearchEntry("Effects", Tab.BARS, "Bars"),
		new SearchEntry("Held item", Tab.BARS, "Bars"),
		new SearchEntry("CH map", Tab.HOLLOWS, "Hollows"),
		new SearchEntry("Crystal Hollows map", Tab.HOLLOWS, "Hollows"),
		new SearchEntry("Hollows map", Tab.HOLLOWS, "Hollows"),
		new SearchEntry("Paths", Tab.TOOLS, "Tools"),
		new SearchEntry("Path recorder", Tab.TOOLS, "Tools"),
		new SearchEntry("Movement recording", Tab.TOOLS, "Tools"),
		new SearchEntry("Record route", Tab.TOOLS, "Tools"),
		new SearchEntry("Robot part alert", Tab.HOLLOWS, "Nucleus"),
		new SearchEntry("Automaton parts", Tab.HOLLOWS, "Nucleus"),
		new SearchEntry("Divan tool alert", Tab.HOLLOWS, "Nucleus"),
		new SearchEntry("All tools", Tab.HOLLOWS, "Nucleus"),
		new SearchEntry("Crystal Hollows waypoints", Tab.HOLLOWS, "Hollows"),
		new SearchEntry("CH waypoints", Tab.HOLLOWS, "Hollows"),
		new SearchEntry("Scatha", Tab.HOLLOWS, "Hollows"),
		new SearchEntry("Scatha timer", Tab.HOLLOWS, "Hollows"),
		new SearchEntry("Powder Mining", Tab.HOLLOWS, "Hollows"),
		new SearchEntry("Structure scanner", Tab.HOLLOWS, "Hollows"),
		new SearchEntry("Entrance zones", Tab.HOLLOWS, "Hollows"),
		new SearchEntry("Nucleus waypoints", Tab.HOLLOWS, "Hollows"),
		new SearchEntry("Zone doors", Tab.HOLLOWS, "Hollows"),
		new SearchEntry("Dump coords", Tab.HOLLOWS, "Hollows"),
		new SearchEntry("Jungle Temple", Tab.HOLLOWS, "Hollows"),
		new SearchEntry("Mines of Divan", Tab.HOLLOWS, "Divan"),
		new SearchEntry("Goblin Queen", Tab.HOLLOWS, "Hollows"),
		new SearchEntry("Lost Precursor City", Tab.HOLLOWS, "Hollows"),
		new SearchEntry("Khazad-dum", Tab.HOLLOWS, "Hollows"),
		new SearchEntry("Fairy Grotto", Tab.HOLLOWS, "Hollows"),
		new SearchEntry("Inventory HUD", Tab.OVERLAY, "Overlay"),
		new SearchEntry("Minimal", Tab.OVERLAY, "Overlay"),
		new SearchEntry("Blur", Tab.OVERLAY, "Overlay"),
		new SearchEntry("Item count", Tab.OVERLAY, "Overlay"),
		new SearchEntry("Pane opacity", Tab.SETTINGS, "Theme"),
		new SearchEntry("Control glass", Tab.SETTINGS, "Theme"),
		new SearchEntry("Pills", Tab.SETTINGS, "Theme"),
		new SearchEntry("Pills opacity", Tab.SETTINGS, "Theme"),
		new SearchEntry("Category pills", Tab.SETTINGS, "Theme"),
		new SearchEntry("Feature pills", Tab.SETTINGS, "Theme"),
		new SearchEntry("Menu glass", Tab.SETTINGS, "Theme"),
		new SearchEntry("Frost", Tab.SETTINGS, "Theme"),
		new SearchEntry("Status", Tab.STATUS, "Status"),
		new SearchEntry("FPS", Tab.STATUS, "Status"),
		new SearchEntry("Ping", Tab.STATUS, "Status"),
		new SearchEntry("Hypixel", Tab.STATUS, "Status"),
		new SearchEntry("Nick hider", Tab.PLAYER, "Player"),
		new SearchEntry("Visual words", Tab.PLAYER, "Player"),
		new SearchEntry("Cape", Tab.PLAYER, "Player"),
		new SearchEntry("Cape creator", Tab.PLAYER, "Player"),
		new SearchEntry("Cape shop", Tab.PLAYER, "Player"),
		new SearchEntry("Refresh capes", Tab.PLAYER, "Player")
	};

	private final List<Hit> hits = new ArrayList<>();
	/** Each module's setting names, for the menu search ("opacity" finds Gemstone ESP). */
	private static final java.util.Map<Feature, List<String>> SETTING_LABELS = new java.util.EnumMap<>(Feature.class);
	private static long settingLabelsAt;
	private final Map<String, Float> anims = new HashMap<>();
	private Tab tab = Tab.WORLD;
	private PickerTarget pickerTarget;
	private float pickerHue = 200f;
	private float pickerSat = 0.82f;
	private float pickerVal = 1f;
	private float pickerAlpha = 1f;
	private float pickerX;
	private float pickerY;
	private double lastClickY;
	private boolean settingsOpen;
	private boolean notesOpen;
	private boolean searchOpen;
	private boolean featureOpen;
	private Feature featureId;
	private String fieldScope = "";
	private int bindListen;
	private boolean capeFocused;
	private boolean nickFocused;
	private boolean hexFocused;
	private String hexDraft = "";
	private float hexFieldX;
	private float hexFieldY;
	private float hexFieldW;
	private float hexFieldH = 13f;
	private boolean stealFocused;
	private int pestAlertFocus;
	private boolean pestAlertLive;
	private float pestAlertX;
	private float pestAlertY;
	private float pestAlertW;
	private float pestAlertH;
	private String stealDraft = "";
	private String searchQuery = "";
	private String capeUrlDraft = "";
	/**
	 * The cape field was edited since its last commit. Only then does a commit (closing the
	 * menu, switching tabs) act: this menu's copy of the field can be stale, e.g. after a cape
	 * was set in the cosmetics menu, and an unedited empty copy used to remove that cape.
	 */
	private boolean capeDraftEdited;
	private boolean dragging;
	private boolean moved;
	private double dragOffX;
	private double dragOffY;
	private boolean placed;
	private long lastNs = System.nanoTime();
	private float dt = 0.016f;
	private float appear;
	private static String dropdownOpen;
	/** The {@link #pickGroup} lists that are folded shut; open until clicked. */
	private static final java.util.Set<String> foldedGroups = new java.util.HashSet<>();
	private final java.util.Map<String, Float> dropdownT = new java.util.HashMap<>();
	private final java.util.Map<String, Float> dropdownH = new java.util.HashMap<>();
	private boolean closing;
	private boolean finishedClose;
	private float pageT = 1f;
	private float pageDir = 1f;
	private float navY = -1f;
	private float railNavY = -1f;
	private float tabLineX = -1f;
	private float tabLineW;
	private float settingsT;
	private float notesT;
	private float searchT;
	private float pickerT;
	private float featureT;
	private float settingsX;
	private float settingsY;
	private float notesX;
	private float notesY;
	private float notesH;
	private float notesScroll;
	private float featureX;
	private float featureY;
	private float searchFieldX;
	private float searchFieldW;
	private float capeFieldX;
	private float capeFieldY;
	private float capeFieldW;
	private float nickFieldX;
	private float nickFieldY;
	private float nickFieldW;
	private float stealFieldX;
	private float stealFieldY;
	private float stealFieldW;
	private boolean mobSearchFocused;
	private String mobQuery = "";
	private float mobScroll;
	private float mobListX;
	private float mobListY;
	private float mobListW;
	private float mobListH;
	private float mobFieldX;
	private float mobFieldY;
	private float mobFieldW;
	private boolean ensureMobVisible;
	private float nametagEspScroll;
	private float nametagEspListX;
	private float nametagEspListY;
	private float nametagEspListW;
	private float nametagEspListH;
	private static EntityKind visualsKind = EntityKind.PLAYER;
	private static EntityKind pickerKind = EntityKind.PLAYER;
	private float tabScroll;
	private float tabScrollMax;
	private float pageExtent;
	private float pageClipX;
	private float pageClipY;
	private float pageClipW;
	private float pageClipH;
	private boolean contentHitMode;
	private float previewX;
	private float previewY;
	private float previewW;
	private float previewH;
	private boolean fontPickerOpen;
	private boolean fontSearchFocused;
	private String fontQuery = "";
	private float fontScroll;
	private float fontListX;
	private float fontListY;
	private float fontListW;
	private float fontListH;

	private float windowX;
	private float windowY;
	private float windowW = MENU_W;
	private float windowH = MENU_H;
	private float viewScale = 1f;
	private float viewCx;
	private float viewCy;
	private float viewLift;

	public StrayScreen() {
		super(Component.literal("Stray"));
		tab = parseTab(StrayConfig.get().menuTab);
		String url = StrayConfig.get().capeUrl;
		if (url != null && !url.isBlank()) {
			capeUrlDraft = url;
		} else {
			String path = StrayConfig.get().capePath;
			capeUrlDraft = path == null ? "" : path;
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
		// Keep the world HUD (health bars, 2D boxes) in the previous stratum
		// unblurred. Vanilla menu blur runs on every stratum already extracted.
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
		pestAlertLive = false;
		if (StrayConfig.get().clickGui) {
			tickAnim();
			hits.clear();
			collectSettingLabels(graphics);
			viewScale = 1f;
			viewLift = 0f;
			viewCx = 0f;
			viewCy = 0f;
			if (closing && (SignatureMenu.active() ? SignatureMenu.faded(this) : appear <= 0.02f)) {
				finishClose();
				return;
			}
			if (ClassicMenu.active()) {
				viewScale = ClassicMenu.unit();
			} else if (SignatureMenu.active()) {
				viewScale = SignatureMenu.unit();
			}
			ClickGui.extract(this, graphics, mouseX, mouseY);
			return;
		}
		tickAnim();
		hits.clear();
		if (closing && appear <= 0.02f) {
			finishClose();
			return;
		}
		Font font = minecraft.font;
		layout();

		int dim = Anim.fade(0x14000000, appear);
		GuiDraw.fill(graphics, 0, 0, width, height, dim);

		float scale = (0.92f + 0.08f * appear) * MenuScale.view(windowW, windowH, width, height);
		float lift = (1f - appear) * 12f;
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

		if (controlCenter()) {
			ControlChrome.window(graphics, windowX, windowY, windowW, windowH);
		} else {
			boolean chromeClip = GuiDraw.scissor(graphics, windowX, windowY, windowW, windowH);
			GuiDraw.rounded(graphics, windowX, windowY, windowW, windowH, Theme.WINDOW_RADIUS, Theme.WINDOW);
			GuiDraw.roundLeft(graphics, windowX, windowY, sidebarW(), windowH, Theme.WINDOW_RADIUS, Theme.SIDEBAR);
			Starfield.draw(graphics, windowX + sidebarW(), windowY, windowW - sidebarW(), windowH, Theme.WINDOW_RADIUS, appear);
			GuiDraw.fill(graphics, windowX + sidebarW(), windowY, 1, windowH, Theme.withAlpha(Theme.ACCENT, 90));
			if (chromeClip) {
				GuiDraw.disableScissor(graphics);
			}
		}

		drawSidebar(graphics, font, localMx, localMy);
		drawToolbar(graphics, font, localMx, localMy);
		pageClipX = windowX + sidebarW();
		pageClipY = windowY + toolbarH();
		pageClipW = windowW - sidebarW();
		pageClipH = windowH - toolbarH();
		tabScroll = Mth.clamp(tabScroll, 0f, tabScrollMax);
		pageExtent = pageClipY;
		boolean columnsClip = GuiDraw.scissor(graphics, pageClipX, pageClipY, pageClipW, pageClipH);
		int columnHits = hits.size();
		contentHitMode = true;
		graphics.pose().pushMatrix();
		applyPageTransform(graphics);
		graphics.pose().translate(0f, -tabScroll);
		drawColumns(graphics, font, localMx, Math.round(localMy + tabScroll));
		graphics.pose().popMatrix();
		contentHitMode = false;
		tabScrollMax = Math.max(0f, pageExtent - contentBottom());
		tabScroll = Mth.clamp(tabScroll, 0f, tabScrollMax);
		if (columnsClip) {
			GuiDraw.disableScissor(graphics);
		}
		drawPageScrollbar(graphics);
		if (pageT < 0.86f && hits.size() > columnHits) {
			hits.subList(columnHits, hits.size()).clear();
		}
		if (searchT > 0.02f && !searchQuery.isBlank()) {
			drawSearchResults(graphics, font, localMx, localMy);
		}
		if (featureT > 0.02f && featureId != null) {
			drawFeaturePanel(graphics, font, localMx, localMy);
		}
		if (settingsT > 0.02f && !controlCenter()) {
			drawSettings(graphics, font, localMx, localMy);
		}
		if (notesT > 0.02f) {
			drawNotes(graphics, font, localMx, localMy);
		}
		if (pickerT > 0.02f && pickerTarget != null) {
			drawPicker(graphics, font);
		}
		graphics.pose().popMatrix();
		if (closing || appear < 0.88f) {
			hits.clear();
		}
	}

	private void tickAnim() {
		long now = System.nanoTime();
		dt = Math.min(0.05f, (now - lastNs) / 1_000_000_000f);
		lastNs = now;
		appear = Anim.exp(appear, closing ? 0f : 1f, closing ? 16f : 13f, dt);
		settingsT = Anim.exp(settingsT, settingsOpen ? 1f : 0f, 18f, dt);
		notesT = Anim.exp(notesT, notesOpen ? 1f : 0f, 18f, dt);
		searchT = Anim.exp(searchT, searchOpen ? 1f : 0f, 18f, dt);
		pickerT = Anim.exp(pickerT, pickerTarget != null ? 1f : 0f, 18f, dt);
		featureT = Anim.exp(featureT, featureOpen && featureId != null ? 1f : 0f, 18f, dt);
		pageT = Anim.exp(pageT, 1f, 14f, dt);
	}

	private float anim(String key, float target) {
		float current = anims.getOrDefault(key, target);
		float next = SignatureMenu.drawing() ? SignatureLook.exp(current, target, 16f, dt) : Anim.exp(current, target, 16f, dt);
		anims.put(key, next);
		return next;
	}

	private String rowAnimKey(String label, float x, float y) {
		String name = fieldScope.isEmpty() ? label : fieldScope + "/" + label;
		return name + "@" + Math.round(x) + ":" + Math.round(y);
	}

	private boolean controlCenter() {
		return StrayConfig.get().guiDesignControl();
	}

	private int ink() {
		return controlCenter() ? ControlChrome.cardText() : Theme.TEXT;
	}

	private int fade() {
		return controlCenter() ? ControlChrome.cardMuted() : Theme.MUTED;
	}

	private float menuW() {
		return controlCenter() ? 528f : MENU_W;
	}

	private float menuH() {
		return controlCenter() ? 392f : MENU_H;
	}

	private float sidebarW() {
		return controlCenter() ? ControlChrome.RAIL_INSET * 2f + ControlChrome.RAIL_W : SIDEBAR_W;
	}

	private float toolbarH() {
		return controlCenter() ? 36f : TOOLBAR_H;
	}

	private float pad() {
		return controlCenter() ? 14f : PAD;
	}

	private float cardPad() {
		return controlCenter() ? 14f : CARD_PAD;
	}

	private float cardTop() {
		return controlCenter() ? 9f : 0f;
	}

	private float cardHead() {
		return controlCenter() ? rowH() : CARD_HEAD;
	}

	private float rowH() {
		return controlCenter() ? 20f : ROW;
	}

	private void layout() {
		windowW = Math.min(menuW(), Math.max(1, width - 16));
		windowH = Math.min(menuH(), Math.max(1, height - 16));
		if (!placed) {
			StrayConfig config = StrayConfig.get();
			if (config.menuPlaced) {
				windowX = config.menuX;
				windowY = config.menuY;
			} else {
				windowX = (width - windowW) / 2f;
				windowY = (height - windowH) / 2f;
			}
			placed = true;
		}
		windowX = Mth.clamp(windowX, 4, Math.max(4, width - windowW - 4));
		windowY = Mth.clamp(windowY, 4, Math.max(4, height - windowH - 4));
	}

	private float localX(double mx) {
		return (float) ((mx - viewCx) / viewScale + viewCx);
	}

	private float localY(double my) {
		return (float) ((my - viewCy - viewLift) / viewScale + viewCy);
	}

	private float contentX() {
		return windowX + sidebarW() + pad();
	}

	private float contentW() {
		return windowW - sidebarW() - pad() * 2;
	}

	private float colW() {
		return (contentW() - COL_GAP) / 2f;
	}

	private void drawSidebar(GuiGraphicsExtractor graphics, Font font, int mouseX, int mouseY) {
		if (controlCenter()) {
			drawControlRail(graphics, font, mouseX, mouseY);
			return;
		}
		GuiDraw.title(graphics, font, "STRAY", windowX + 10, windowY + 8, Theme.TEXT);
		GuiDraw.small(graphics, font, "v" + Utils.modVersion(), windowX + 10 + GuiDraw.titleWidth(font, "STRAY") + 3, windowY + 10, Theme.ACCENT);
		GuiDraw.rounded(graphics, windowX + 10, windowY + 20, 16, 2, 1, Theme.ACCENT);
		hits.add(new Hit(windowX, windowY, SIDEBAR_W, 26, mx -> startDrag(mx, lastClickY), true));

		float y = windowY + 28;
		Group last = null;
		float activeY = y;
		float footY = windowY + windowH - 22;
		float[] rowY = new float[Tab.values().length];
		for (Tab value : Tab.values()) {
			if (value == Tab.PLAYER || value == Tab.SETTINGS) {
				continue;
			}
			if (value.group != last) {
				if (groupSize(value.group) > 1) {
					y += 4;
					GuiDraw.small(graphics, font, value.group.label, windowX + 10, y, Theme.HEADER);
					y += 9;
				} else if (last != null) {
					y += 2;
				}
				last = value.group;
			}
			rowY[value.ordinal()] = y;
			if (tab == value) {
				activeY = y;
			}
			hits.add(new Hit(windowX + 6, y, SIDEBAR_W - 12, 16, () -> selectTab(value)));
			y += 16;
		}
		if (tab != Tab.PLAYER) {
			if (navY < 0f) {
				navY = activeY;
			}
			navY = Anim.exp(navY, activeY, 18f, dt);
			GuiDraw.rounded(graphics, windowX + 6, navY, SIDEBAR_W - 12, 16, 8, Theme.NAV_PILL);
		} else {
			navY = -1f;
		}
		for (Tab value : Tab.values()) {
			if (value == Tab.PLAYER || value == Tab.SETTINGS) {
				continue;
			}
			float row = rowY[value.ordinal()];
			boolean on = tab == value;
			boolean hovered = GuiDraw.hovered(mouseX, mouseY, windowX + 6, row, SIDEBAR_W - 12, 16);
			float hover = anim("navh-" + value.name(), hovered && !on ? 1f : 0f);
			if (hover > 0.02f) {
				GuiDraw.rounded(graphics, windowX + 6, row, SIDEBAR_W - 12, 16, 8, Anim.fade(0x18FFFFFF, hover));
			}
			float onT = anim("navon-" + value.name(), on ? 1f : 0f);
			float labelY = GuiDraw.middle(row, 16);
			float iconH = CATEGORY_ICON_LINE * CATEGORY_ICON;
			GuiDraw.icon(
				graphics,
				font,
				tabGlyph(value),
				windowX + 9,
				row + (16 - iconH) * 0.5f,
				CATEGORY_ICON,
				Anim.mix(Theme.ACCENT, Theme.TEXT, onT)
			);
			GuiDraw.menu(graphics, font, value.label, windowX + 27, labelY, Anim.mix(Theme.MUTED, Theme.TEXT, onT));
		}

		GuiDraw.fill(graphics, windowX + 8, footY - 5, SIDEBAR_W - 16, 1, Theme.ACCENT);
		int face = 14;
		int faceX = Math.round(windowX + 10);
		int faceY = Math.round(footY);
		boolean footHover = GuiDraw.hovered(mouseX, mouseY, windowX + 6, footY - 2, SIDEBAR_W - 12, face + 4);
		boolean footOn = tab == Tab.PLAYER;
		if (footOn || footHover) {
			GuiDraw.rounded(graphics, windowX + 6, footY - 2, SIDEBAR_W - 12, face + 4, 6, footOn ? Theme.NAV_PILL : Anim.fade(0x18FFFFFF, 1f));
		}
		PlayerSkin skin = playerSkin();
		if (skin != null && skin.body() != null) {
			ControlChrome.face(graphics, faceX, faceY, face, skin);
		} else {
			GuiDraw.circle(graphics, faceX + face * 0.5f, faceY + face * 0.5f, face * 0.5f, Theme.ACCENT);
		}
		float nameX = windowX + 10 + face + 4;
		GuiDraw.menu(graphics, font, fitName(font, playerName(), (int) (SIDEBAR_W - 18 - face)), nameX, GuiDraw.middle(footY, face), Theme.TEXT);
		hits.add(new Hit(windowX + 6, footY - 2, SIDEBAR_W - 12, face + 4, () -> selectTab(Tab.PLAYER)));
	}

	private void applyPageTransform(GuiGraphicsExtractor graphics) {
		float t = pageT;
		if (t >= 0.995f) {
			return;
		}
		float cx = contentX() + contentW() * 0.5f;
		float cy = windowY + toolbarH() + Math.max(24f, (windowH - toolbarH()) * 0.5f);
		float slide = (1f - t) * 14f * pageDir;
		float lift = (1f - t) * 8f;
		float scale = 0.975f + 0.025f * t;
		graphics.pose().translate(cx + slide, cy + lift);
		graphics.pose().scale(scale, scale);
		graphics.pose().translate(-cx, -cy);
	}

	private void selectTab(Tab value) {
		if (tab != value) {
			pageDir = value.ordinal() > tab.ordinal() ? 1f : -1f;
			pageT = 0f;
			if (tab.group != value.group) {
				tabLineX = -1f;
			}
		}
		tab = value;
		tabScroll = 0f;
		tabScrollMax = 0f;
		pickerTarget = null;
		searchOpen = false;
		featureOpen = false;
		capeFocused = tab == Tab.PLAYER;
		nickFocused = tab == Tab.PLAYER;
		mobSearchFocused = false;
		if (value == Tab.CATALOG) {
			ensureMobVisible = true;
		} else {
			mobFieldX = 0f;
			mobFieldY = 0f;
			mobFieldW = 0f;
			mobListX = 0f;
			mobListY = 0f;
			mobListW = 0f;
			mobListH = 0f;
		}
		if (value != Tab.PLAYERS) {
			nametagEspListX = 0f;
			nametagEspListY = 0f;
			nametagEspListW = 0f;
			nametagEspListH = 0f;
		}
		commitCapeUrl();
		StrayConfig config = StrayConfig.get();
		config.menuTab = value.name();
		config.save();
	}

	private static Tab parseTab(String name) {
		try {
			return Tab.valueOf(StrayConfig.normalizeMenuTab(name));
		} catch (IllegalArgumentException ignored) {
			return Tab.WORLD;
		}
	}

	private void drawMobsTab(GuiGraphicsExtractor graphics, Font font, int mouseX, int mouseY) {
		float left = contentX();
		float top = windowY + toolbarH() + 6;
		float col = colW();
		float right = left + col + COL_GAP;
		float ix = innerX(left);
		float rx = innerX(right);
		float iw = innerW(col);
		StrayConfig config = StrayConfig.get();

		float y;
		if (controlCenter()) {
			y = sectionLabel(graphics, font, left, top, "World");
			y = controlCard(graphics, font, left, y, col, mouseX, mouseY, "Block outline", config.blockOutlineGlow, v -> config.blockOutlineGlow = v, Feature.BLOCK);
			y = sectionLabel(graphics, font, right, top, "Items");
			controlCard(graphics, font, right, y, col, mouseX, mouseY, "Held item", config.heldItemShaderEnabled, v -> config.heldItemShaderEnabled = v, Feature.HELD_ITEM);
			return;
		}
		y = featureCard(graphics, font, left, top, col, cardHeight(3), "World");
		y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Block outline", config.blockOutlineGlow, v -> config.blockOutlineGlow = v, Feature.BLOCK);
		toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Held item", config.heldItemShaderEnabled, v -> config.heldItemShaderEnabled = v, Feature.HELD_ITEM);
	}

	private void drawEntityVisualsTab(
		GuiGraphicsExtractor graphics,
		Font font,
		int mouseX,
		int mouseY,
		float left,
		float right,
		float top,
		float col,
		float ix,
		float rx,
		float iw,
		EntityKind kind
	) {
		visualsKind = kind;
		StrayConfig config = StrayConfig.get();
		EntityVisuals visuals = config.visuals(kind);
		int glowRows = visuals.glowEnabled ? Feature.MOB.rows() + (kind == EntityKind.STAR ? 2 : 0) : 0;
		int tagRows = visuals.nametagsEnabled ? Feature.NAMETAGS.rows() + (kind == EntityKind.PLAYER ? 1 : 0) : 0;

		float y = sectionLabel(graphics, font, left, top, "Overlay");
		float glowH = cardHeight(glowRows);
		float glowInner = featureCard(graphics, font, left, y, col, glowH, "Glow", visuals.glowEnabled, v -> visuals.glowEnabled = v, mouseX, mouseY);
		if (visuals.glowEnabled) {
			fieldScope = Feature.MOB.name();
			drawFeatureFields(graphics, font, mouseX, mouseY, ix, glowInner, iw, Feature.MOB);
			fieldScope = "";
		}
		y = y + glowH + 8;
		y = controlCard(graphics, font, left, y, col, mouseX, mouseY, "Health bar", visuals.healthEnabled, v -> visuals.healthEnabled = v, Feature.HEALTH);
		y = sectionLabel(graphics, font, left, y, "Shader");
		y = controlCard(graphics, font, left, y, col, mouseX, mouseY, "Shader", visuals.shaderEnabled, v -> visuals.shaderEnabled = v, Feature.FILL);

		float ry = sectionLabel(graphics, font, right, top, "Tags");
		float tagH = cardHeight(tagRows);
		float tagInner = featureCard(graphics, font, right, ry, col, tagH, "Nametags", visuals.nametagsEnabled, v -> visuals.nametagsEnabled = v, mouseX, mouseY);
		if (visuals.nametagsEnabled) {
			fieldScope = Feature.NAMETAGS.name();
			if (kind == EntityKind.PLAYER) {
				tagInner = toggle(graphics, font, rx, tagInner, iw, mouseX, mouseY, "Own nametag", config.nametagSelf, v -> config.nametagSelf = v);
			}
			drawFeatureFields(graphics, font, mouseX, mouseY, rx, tagInner, iw, Feature.NAMETAGS);
			fieldScope = "";
		}
		ry = ry + tagH + 8;
		ry = controlCard(graphics, font, right, ry, col, mouseX, mouseY, "2D box", visuals.boxEnabled, v -> visuals.boxEnabled = v, Feature.BOX);

		if (kind == EntityKind.PLAYER) {
			List<String> nametags = config.nametagEspLabels();
			float namesH = Math.max(cardHeight(4), contentBottom() - ry);
			String namesTitle = nametags.isEmpty() ? "Nametag ESP" : "Nametag ESP  " + nametags.size();
			float namesY = featureCard(graphics, font, right, ry, col, namesH, namesTitle);
			drawNametagEspList(graphics, font, rx, namesY, iw, namesH - cardTop() - cardHead() - 4, mouseX, mouseY, true);
		} else if (kind == EntityKind.MOB) {
			float listTop = Math.max(y, ry);
			drawCatalogPanel(graphics, font, mouseX, mouseY, left, listTop, col + COL_GAP + col);
		}
	}

	private void drawCatalogPanel(
		GuiGraphicsExtractor graphics,
		Font font,
		int mouseX,
		int mouseY,
		float x,
		float y,
		float w
	) {
		drawCatalogList(graphics, font, mouseX, mouseY, x, y, w, Math.max(cardHeight(8), contentBottom() - y));
	}

	private void drawCatalogList(
		GuiGraphicsExtractor graphics,
		Font font,
		int mouseX,
		int mouseY,
		float left,
		float top,
		float width,
		float listH
	) {
		StrayConfig config = StrayConfig.get();
		List<MobCatalog.Entry> entries = MobCatalog.filtered(mobQuery);
		float ix = innerX(left);
		float y = top;
		featureCard(graphics, font, left, y, width, listH, entries.isEmpty() ? "Mobs" : "Mobs  " + entries.size());
		float searchY = y + cardTop() + cardHead();
		mobFieldX = ix;
		mobFieldY = searchY;
		mobFieldW = innerW(width);
		boolean hoverSearch = GuiDraw.hovered(mouseX, mouseY, mobFieldX, mobFieldY, mobFieldW, 14);
		ClickLook.panel(graphics, mobFieldX, mobFieldY, mobFieldW, 14, 5, mobSearchFocused || hoverSearch ? Theme.CARD_HOVER : Theme.PANEL, mobSearchFocused ? Theme.ACCENT : Theme.LINE);
		markIf(mobSearchFocused, graphics, mobFieldX, mobFieldY, mobFieldW, 14);
		String shown = mobQuery.isEmpty() && !mobSearchFocused ? "Search mobs..." : caretText(mobQuery, mobSearchFocused);
		GuiDraw.menu(graphics, font, clip(font, shown, (int) mobFieldW - 10), mobFieldX + 5, GuiDraw.middle(mobFieldY, 14), mobQuery.isEmpty() && !mobSearchFocused ? fade() : ink());
		hits.add(new Hit(mobFieldX, mobFieldY, mobFieldW, 14, () -> {
			mobSearchFocused = true;
			capeFocused = false;
			nickFocused = false;
			searchOpen = false;
		}));

		float row = rowH();
		mobListX = ix;
		mobListY = searchY + 18;
		mobListW = mobFieldW;
		mobListH = Math.max(row, listH - cardTop() - cardHead() - 22);
		float contentH = entries.size() * row;
		float maxScroll = Math.max(0f, contentH - mobListH);
		if (ensureMobVisible) {
			for (int i = 0; i < entries.size(); i++) {
				if (config.isMobGlowSelected(entries.get(i).id().toString())) {
					mobScroll = Mth.clamp(i * row - mobListH * 0.4f, 0f, maxScroll);
					break;
				}
			}
			ensureMobVisible = false;
		}
		mobScroll = Mth.clamp(mobScroll, 0f, maxScroll);

		boolean clipped = GuiDraw.scissor(graphics, mobListX, mobListY, mobListW, mobListH);
		if (entries.isEmpty()) {
			GuiDraw.menu(graphics, font, "No matching mobs", mobListX + 2, GuiDraw.middle(mobListY, mobListH), fade());
		} else {
			int first = (int) (mobScroll / row);
			int last = Math.min(entries.size() - 1, first + (int) (mobListH / row) + 1);
			for (int i = first; i <= last; i++) {
				MobCatalog.Entry entry = entries.get(i);
				float iy = mobListY + i * row - mobScroll;
				boolean on = config.isMobGlowSelected(entry.id().toString());
				boolean hover = GuiDraw.hovered(mouseX, mouseY, mobListX, iy, mobListW, row)
					&& GuiDraw.hovered(mouseX, mouseY, mobListX, mobListY, mobListW, mobListH);
				if (on) {
					GuiDraw.rounded(graphics, mobListX - 2, iy, mobListW + 4, row, 5, Theme.CARD_HOVER);
					GuiDraw.rounded(graphics, mobListX - 2, iy + 3, 2, row - 6, 1, Theme.ACCENT);
				} else if (hover) {
					GuiDraw.rounded(graphics, mobListX - 2, iy, mobListW + 4, row, 5, 0x10FFFFFF);
				}
				GuiDraw.menu(graphics, font, clip(font, entry.name(), (int) mobListW - 8), mobListX + 6, GuiDraw.middle(iy, row), on ? ink() : fade());
				float hitY = Math.max(iy, mobListY);
				float hitB = Math.min(iy + row, mobListY + mobListH);
				if (hitB - hitY >= 3f) {
					hits.add(new Hit(mobListX, hitY, mobListW, hitB - hitY, () -> {
						config.toggleMobGlow(entry.id().toString());
						UnloadState.markDirty();
					}));
				}
			}
		}
		if (clipped) {
			GuiDraw.disableScissor(graphics);
		}
		if (maxScroll > 1f) {
			float trackX = left + width - 5;
			float trackY = mobListY;
			float trackH = mobListH;
			GuiDraw.rounded(graphics, trackX, trackY, 2.4f, trackH, 1.2f, Theme.TRACK);
			float thumbH = Math.max(14f, trackH * trackH / (trackH + maxScroll));
			float thumbY = trackY + (mobScroll / maxScroll) * (trackH - thumbH);
			GuiDraw.rounded(graphics, trackX - 0.4f, thumbY, 3.2f, thumbH, 1.6f, Theme.ACCENT);
		}
	}

	private void drawMiningLive(GuiGraphicsExtractor graphics, Font font, float x, float top, float col, float ix, float iw) {
		float y = sectionLabel(graphics, font, x, top, "Live");
		y = featureCard(graphics, font, x, y, col, cardTop() + cardHead() + 54 + cardPad(), "Session");
		var snap = MiningTracker.snapshot();
		GuiDraw.menu(graphics, font, snap.ability(), ix, y + 2, ink());
		GuiDraw.menu(graphics, font, snap.abilityReady() ? "Ready" : snap.abilityLabel(), ix, y + 14, snap.abilityReady() ? Theme.ACCENT : fade());
		String jobs = snap.commissions().isEmpty() ? "No commissions" : snap.commissions().size() + " commission" + (snap.commissions().size() == 1 ? "" : "s");
		GuiDraw.menu(graphics, font, jobs, ix, y + 26, fade());
		String titanium = titaniumLiveLabel();
		int titaniumColor = titanium == null ? fade() : Theme.ACCENT;
		if (titanium == null) {
			titanium = "No titanium job";
		}
		GuiDraw.menu(graphics, font, clip(font, titanium, (int) iw - 4), ix, y + 38, titaniumColor);
	}

	private String titaniumLiveLabel() {
		if (!StrayConfig.get().titaniumEspAll && !MiningTracker.hasTitaniumCommission()) {
			return null;
		}
		MiningAreas.TitaniumFilter filter = TitaniumTracker.filter();
		int count = TitaniumTracker.get().count();
		return filter.unrestricted()
			? count + " titanium"
			: count + " in " + filter.label();
	}

	private void drawFarmingContest(GuiGraphicsExtractor graphics, Font font, float x, float top, float col, float ix, float iw) {
		float y = sectionLabel(graphics, font, x, top, "Contest");
		y = featureCard(graphics, font, x, y, col, cardHeight(5), "Jacob");
		var contest = JacobContestTracker.snapshot();
		if (contest.present()) {
			GuiDraw.menu(graphics, font, clip(font, contest.crop() + "  " + contest.remaining(), (int) iw - 4), ix, y + 2, ink());
			GuiDraw.menu(graphics, font, String.format(Locale.ROOT, "%,d collected", contest.score()), ix, y + 16, fade());
			String projected = contest.projectedRank().name() + "  " + String.format(Locale.ROOT, "%,d", contest.projectedScore());
			GuiDraw.menu(graphics, font, clip(font, projected, (int) iw - 4), ix, y + 30, Theme.ACCENT);
			String details = contest.detailsLine();
			if (!details.isEmpty()) {
				GuiDraw.small(graphics, font, clip(font, details, (int) iw - 4), ix, y + 44, Theme.ACCENT);
			}
			String rate = String.format(Locale.ROOT, "%,.0f/s · %,.0f/update", contest.perSecond(), contest.perUpdate());
			GuiDraw.small(graphics, font, clip(font, rate, (int) iw - 4), ix, y + 56, fade());
			return;
		}
		GuiDraw.menu(graphics, font, "No active Jacob contest", ix, y + 2, fade());
		GuiDraw.small(graphics, font, "Reads the live player-list widget", ix, y + 16, fade());
		if (minecraft.player != null && FarmingHud.holdingTool(minecraft.player)) {
			GuiDraw.menu(graphics, font, "Yaw  " + FarmingHud.yawLabel(minecraft.player), ix, y + 32, ink());
			GuiDraw.menu(graphics, font, "Pitch  " + FarmingHud.pitchLabel(minecraft.player), ix, y + 46, ink());
		}
	}

	private void drawPlayerTab(GuiGraphicsExtractor graphics, Font font, int mouseX, int mouseY) {
		float left = contentX();
		float top = windowY + toolbarH() + 6;
		float col = colW();
		float right = left + col + COL_GAP;
		float ix = innerX(left);
		float iw = innerW(col);
		StrayConfig config = StrayConfig.get();
		float modelH = windowY + windowH - PAD - top;
		featureCard(graphics, font, left, top, col, modelH, "You");
		previewX = ix;
		previewY = top + CARD_HEAD;
		previewW = iw;
		previewH = Math.max(48, modelH - cardTop() - cardHead() - cardPad());
		PlayerPreview.Drawn drawn = PlayerPreview.draw(
			graphics,
			previewX,
			previewY,
			previewW,
			previewH,
			0f,
			0f,
			new PlayerPreview.View(viewScale, viewCx, viewCy, viewLift)
		);
		NickHider.suppress();
		Component tag = config.nickEnabled ? NickHider.formattedNick() : Component.literal(playerName());
		NickHider.resume();
		if (drawn == null) {
			PlayerSkin skin = playerSkin();
			if (skin != null && skin.body() != null) {
				int face = 28;
				int fx = Math.round(previewX + (previewW - face) * 0.5f);
				int fy = Math.round(previewY + previewH * 0.55f - face * 0.5f);
				PlayerFaceExtractor.extractRenderState(graphics, skin, fx, fy, face);
				NametagRenderer.drawVanilla(graphics, font, previewX + previewW * 0.5f, fy - 12, tag);
			} else {
				GuiDraw.menu(graphics, font, "Join a world to preview", previewX + 4, previewY + previewH - 16, Theme.MUTED);
			}
		} else {
			NametagRenderer.drawVanilla(graphics, font, drawn.nameX(), drawn.nameY(), tag);
		}

		float nickH = cardHeight(1) + 56 + 12 + ROW + ROW + (NickSteal.status() == NickSteal.Status.OFF ? 0 : ROW);
		float y = featureCard(graphics, font, right, top, col, nickH, "Nick");
		float rx = innerX(right);
		y = toggle(graphics, font, rx, y, iw, mouseX, mouseY, "Replace my name", config.nickEnabled, v -> config.nickEnabled = v);
		GuiDraw.small(graphics, font, "Chat, tab, scoreboard. Use &6 &l.", rx, y + 1, Theme.MUTED);
		y += 12;
		nickFieldX = rx;
		nickFieldY = y;
		nickFieldW = iw;
		boolean hoverNick = GuiDraw.hovered(mouseX, mouseY, rx, y, iw, 16);
		ClickLook.panel(graphics, rx, y, iw, 16, 5, nickFocused || hoverNick ? Theme.CARD_HOVER : Theme.CARD, nickFocused ? Theme.ACCENT : Theme.LINE);
		markIf(nickFocused, graphics, rx, y, iw, 16);
		NickHider.suppress();
		String raw = config.nick == null ? "" : config.nick;
		String shown = raw.isEmpty() && !nickFocused ? "Nick  (&6Name)" : caretText(raw, nickFocused);
		GuiDraw.menu(graphics, font, clip(font, shown, (int) iw - 12), rx + 5, GuiDraw.middle(y, 16), raw.isEmpty() && !nickFocused ? Theme.MUTED : Theme.TEXT);
		NickHider.resume();
		hits.add(new Hit(rx, y, iw, 16, () -> {
			nickFocused = true;
			stealFocused = false;
			capeFocused = false;
			searchOpen = false;
		}));
		y += 22;
		GuiDraw.rounded(graphics, rx, y, iw, 22, 5, Theme.PANEL);
		NickHider.suppress();
		Component preview = config.nickEnabled || NickSteal.active() ? NickHider.formattedNick() : Component.literal(playerName());
		if (preview.getString().isEmpty()) {
			GuiDraw.menu(graphics, font, "Name hidden", rx + 6, GuiDraw.middle(y, 22), Theme.MUTED);
		} else {
			graphics.pose().pushMatrix();
			graphics.pose().translate(rx + 6, GuiDraw.middle(y, 22));
			graphics.text(font, preview, 0, 0, 0xFFFFFFFF, false);
			graphics.pose().popMatrix();
		}
		NickHider.resume();
		y += 26;

		GuiDraw.small(graphics, font, "Steal a player: skin, cape, name, rank, level.", rx, y + 1, Theme.MUTED);
		y += 12;
		if (!stealFocused) {
			stealDraft = NickSteal.target();
		}
		stealFieldX = rx;
		stealFieldY = y;
		stealFieldW = iw;
		boolean hoverSteal = GuiDraw.hovered(mouseX, mouseY, rx, y, iw, ROW);
		ClickLook.panel(graphics, rx, y, iw, ROW, 5, stealFocused || hoverSteal ? Theme.CARD_HOVER : Theme.CARD, stealFocused ? Theme.ACCENT : Theme.LINE);
		markIf(stealFocused, graphics, rx, y, iw, ROW);
		NickHider.suppress();
		String stealShown = stealDraft.isEmpty() && !stealFocused ? "Username, Enter to steal" : caretText(stealDraft, stealFocused);
		GuiDraw.menu(graphics, font, clip(font, stealShown, (int) iw - 12), rx + 5, GuiDraw.middle(y, ROW), stealDraft.isEmpty() && !stealFocused ? Theme.MUTED : Theme.TEXT);
		NickHider.resume();
		hits.add(new Hit(rx, y, iw, ROW, () -> {
			stealFocused = true;
			nickFocused = false;
			capeFocused = false;
			searchOpen = false;
		}));
		y += ROW;
		NickHider.suppress();
		GuiDraw.small(graphics, font, clip(font, NickSteal.statusLabel(), (int) iw - 4), rx, y + 2, NickSteal.status() == NickSteal.Status.ERROR ? Theme.WARN : Theme.MUTED);
		NickHider.resume();
		y += ROW;
		if (NickSteal.status() != NickSteal.Status.OFF) {
			boolean hoverStop = GuiDraw.hovered(mouseX, mouseY, rx, y, iw, ROW);
			ClickLook.panel(graphics, rx, y + 1, iw, ROW - 2, 5, hoverStop ? Theme.CARD_HOVER : Theme.CARD, Theme.LINE);
			GuiDraw.menu(graphics, font, "Stop stealing", rx + 5, GuiDraw.middle(y, ROW), Theme.TEXT);
			hits.add(new Hit(rx, y, iw, ROW, () -> {
				stealDraft = "";
				NickSteal.stop();
			}));
		}

		drawCapeColumn(graphics, font, mouseX, mouseY, right, top + nickH + 8, col);
	}

	private void commitSteal() {
		String draft = stealDraft.trim();
		if (draft.isEmpty()) {
			if (!NickSteal.target().isEmpty()) {
				NickSteal.stop();
			}
			return;
		}
		if (draft.equalsIgnoreCase(NickSteal.target()) && NickSteal.status() != NickSteal.Status.ERROR) {
			return;
		}
		NickSteal.steal(draft);
	}

	private void drawCapeColumn(GuiGraphicsExtractor graphics, Font font, int mouseX, int mouseY, float right, float top, float col) {
		float rx = innerX(right);
		float iw = innerW(col);
		if (!capeFocused) {
			StrayConfig config = StrayConfig.get();
			if (config.capeUrl != null && !config.capeUrl.isBlank()) {
				capeUrlDraft = config.capeUrl;
			} else if (config.capePath != null && !config.capePath.isBlank()) {
				capeUrlDraft = config.capePath;
			} else if (CustomCape.status() == CustomCape.Status.EMPTY) {
				capeUrlDraft = "";
			}
		}

		float want = ShopCape.allowed() ? cardHeight(6) : cardHeight(3);
		float maxH = windowY + windowH - PAD - top;
		float h = Math.min(want, Math.max(cardHeight(3), maxH));
		float y = featureCard(graphics, font, right, top, col, h, "Cape");
		if (!ShopCape.allowed()) {
			String shop = ShopCape.publishStatus();
			GuiDraw.small(graphics, font, shop.isBlank() ? ShopCape.lockLabel() : shop, rx, y + 2, Theme.WARN);
			y += ROW;
			ClickLook.panel(graphics, rx, y + 1, iw, ROW - 2, 5, Theme.CARD, Theme.LINE);
			GuiDraw.menu(graphics, font, "Cape locked", rx + 5, GuiDraw.middle(y, ROW), Theme.MUTED);
			y += ROW;
			capeRefreshRow(graphics, font, mouseX, mouseY, rx, y, iw);
			return;
		}
		String shop = ShopCape.publishStatus();
		String label = !shop.isBlank() ? shop : CustomCape.statusLabel();
		GuiDraw.small(graphics, font, label, rx, y + 2, CustomCape.status() == CustomCape.Status.ERROR || shop.contains("failed") || shop.contains("not whitelisted") || shop.contains("Need") || shop.contains("Wrong") ? Theme.WARN : Theme.MUTED);
		y += ROW;

		capeFieldX = rx;
		capeFieldY = y;
		capeFieldW = iw;
		boolean hoverField = GuiDraw.hovered(mouseX, mouseY, rx, y, iw, ROW);
		ClickLook.panel(graphics, rx, y, iw, ROW, 4, capeFocused || hoverField ? Theme.CARD_HOVER : Theme.CARD, capeFocused ? Theme.ACCENT : Theme.LINE);
		markIf(capeFocused, graphics, rx, y, iw, ROW);
		NickHider.suppress();
		String shown = capeUrlDraft.isEmpty() && !capeFocused ? "https://...png" : caretText(capeUrlDraft, capeFocused);
		GuiDraw.menu(graphics, font, clip(font, shown, (int) iw - 10), rx + 5, GuiDraw.middle(y, ROW), capeUrlDraft.isEmpty() && !capeFocused ? Theme.MUTED : Theme.TEXT);
		NickHider.resume();
		hits.add(new Hit(rx, y, iw, ROW, () -> {
			capeFocused = true;
			nickFocused = false;
			stealFocused = false;
			searchOpen = false;
		}));
		y += ROW;

		boolean picking = CustomCape.picking();
		boolean hoverFile = !picking && GuiDraw.hovered(mouseX, mouseY, rx, y, iw, ROW);
		ClickLook.panel(graphics, rx, y + 1, iw, ROW - 2, 5, hoverFile ? Theme.CARD_HOVER : Theme.CARD, Theme.LINE);
		GuiDraw.menu(graphics, font, picking ? "Selecting…" : "Local file...", rx + 5, GuiDraw.middle(y, ROW), picking ? Theme.MUTED : Theme.TEXT);
		hits.add(new Hit(rx, y, iw, ROW, CustomCape::pickLocal));
		y += ROW;

		boolean hoverCreate = !picking && GuiDraw.hovered(mouseX, mouseY, rx, y, iw, ROW);
		ClickLook.panel(graphics, rx, y + 1, iw, ROW - 2, 5, hoverCreate ? Theme.CARD_HOVER : Theme.CARD, Theme.LINE);
		GuiDraw.menu(graphics, font, picking ? "Selecting…" : "Create cape...", rx + 5, GuiDraw.middle(y, ROW), picking ? Theme.MUTED : Theme.TEXT);
		hits.add(new Hit(rx, y, iw, ROW, CustomCape::pickCreate));
		y += ROW;

		boolean hoverClear = GuiDraw.hovered(mouseX, mouseY, rx, y, iw, ROW);
		ClickLook.panel(graphics, rx, y + 1, iw, ROW - 2, 5, hoverClear ? Theme.CARD_HOVER : Theme.CARD, Theme.LINE);
		GuiDraw.menu(graphics, font, "Remove cape", rx + 5, GuiDraw.middle(y, ROW), Theme.TEXT);
		hits.add(new Hit(rx, y, iw, ROW, () -> {
			capeUrlDraft = "";
			CustomCape.clear();
		}));
		y += ROW;
		capeRefreshRow(graphics, font, mouseX, mouseY, rx, y, iw);
	}

	private void capeRefreshRow(GuiGraphicsExtractor graphics, Font font, int mouseX, int mouseY, float rx, float y, float iw) {
		boolean ready = ShopCape.refreshReady();
		boolean hover = ready && GuiDraw.hovered(mouseX, mouseY, rx, y, iw, ROW);
		ClickLook.panel(graphics, rx, y + 1, iw, ROW - 2, 5, hover ? Theme.CARD_HOVER : Theme.CARD, Theme.LINE);
		GuiDraw.menu(graphics, font, ShopCape.refreshLabel(), rx + 5, GuiDraw.middle(y, ROW), ready ? Theme.TEXT : Theme.MUTED);
		hits.add(new Hit(rx, y, iw, ROW, ShopCape::refreshAll));
	}

	private void commitCapeUrl() {
		if (!capeDraftEdited || !ShopCape.allowed()) {
			return;
		}
		capeDraftEdited = false;
		String draft = capeUrlDraft.trim();
		StrayConfig config = StrayConfig.get();
		if (draft.isEmpty()) {
			if ((config.capeUrl == null || config.capeUrl.isBlank()) && (config.capePath == null || config.capePath.isBlank())) {
				return;
			}
			CustomCape.clear();
			return;
		}
		if (draft.equals(config.capeUrl) || draft.equals(config.capePath)) {
			return;
		}
		if (draft.startsWith("http://") || draft.startsWith("https://")) {
			CustomCape.applyUrl(draft);
		}
	}

	private String playerName() {
		if (StrayConfig.get().nickEnabled) {
			String nick = NickHider.plainNick();
			if (!nick.isBlank()) {
				return nick;
			}
		}
		String name = minecraft.getGameProfile().name();
		if (name == null || name.isBlank()) {
			return "Player";
		}
		return name;
	}

	private PlayerSkin playerSkin() {
		if (minecraft.player != null) {
			return minecraft.player.getSkin();
		}
		return minecraft.getSkinManager().createLookup(minecraft.getGameProfile(), true).get();
	}

	private static String fitName(Font font, String name, int maxWidth) {
		if (GuiDraw.menuWidth(font, name) <= maxWidth) {
			return name;
		}
		String trimmed = name;
		while (trimmed.length() > 1 && GuiDraw.menuWidth(font, trimmed + "..") > maxWidth) {
			trimmed = trimmed.substring(0, trimmed.length() - 1);
		}
		return trimmed + "..";
	}

	private void drawControlRail(GuiGraphicsExtractor graphics, Font font, int mouseX, int mouseY) {
		float railX = windowX + ControlChrome.RAIL_INSET;
		float railY = windowY + ControlChrome.RAIL_INSET;
		float railW = ControlChrome.RAIL_W;
		float railH = windowH - ControlChrome.RAIL_INSET * 2f;
		ControlChrome.rail(graphics, railX, railY, railW, railH);
		hits.add(new Hit(windowX, windowY, sidebarW(), windowH, mx -> startDrag(mx, lastClickY), true));

		Group[] groups = {
			Group.WORLD, Group.ESP, Group.COMBAT, Group.HUD,
			Group.MINING, Group.FARMING, Group.MISC, Group.THEME
		};
		float top = 8f;
		float markH = 36f;
		float slot = Math.min(36f, (railH - top - markH) / groups.length);
		float iy = railY + top;
		float selectedY = iy;
		for (Group group : groups) {
			if (tab.group == group) {
				selectedY = iy;
			}
			iy += slot;
		}
		if (railNavY < 0f) {
			railNavY = selectedY;
		}
		railNavY = Anim.exp(railNavY, selectedY, 18f, dt);
		float px = railX + 6;
		float py = railNavY + 1;
		float pw = railW - 12;
		float ph = slot - 2;
		float pr = Math.min(11f, ph * 0.5f);
		GuiDraw.rounded(graphics, px, py, pw, ph, pr, ControlChrome.selectedFill());
		ControlChrome.rim(graphics, px, py, pw, ph, pr);

		iy = railY + top;
		for (Group group : groups) {
			boolean on = tab.group == group;
			boolean hover = GuiDraw.hovered(mouseX, mouseY, railX + 4, iy, railW - 8, slot);
			float t = anim("cc-nav-" + group.name(), hover && !on ? 1f : 0f);
			if (t > 0.02f) {
				GuiDraw.rounded(graphics, railX + 6, iy + 1, railW - 12, slot - 2, pr, Anim.fade(ControlChrome.selectedFill(), t * 0.45f));
			}
			String glyph = groupGlyph(group);
			float onT = anim("cc-on-" + group.name(), on ? 1f : 0f);
			int icon = Anim.mix(ControlChrome.muted(), ControlChrome.text(), onT);
			float iconH = CATEGORY_ICON_LINE * CATEGORY_ICON;
			float iconW = GuiDraw.iconWidth(font, glyph, CATEGORY_ICON);
			float capH = 10f;
			float stack = iconH + 1.5f + capH;
			float sy = iy + (slot - stack) * 0.5f;
			GuiDraw.icon(
				graphics,
				font,
				glyph,
				railX + (railW - iconW) * 0.5f,
				sy,
				CATEGORY_ICON,
				icon
			);
			drawRailCaption(graphics, font, group.caption, railX + railW * 0.5f, sy + iconH + 1.5f, railW - 8f, icon);
			hits.add(new Hit(railX + 4, iy, railW - 8, slot, () -> openControlGroup(group)));
			iy += slot;
		}
		drawControlMark(graphics, font, railX, railY + railH - markH, railW);
	}

	private void drawControlMark(GuiGraphicsExtractor graphics, Font font, float railX, float y, float railW) {
		float scale = 1.50f;
		float gw = GuiDraw.iconWidth(font, MenuFont.CAT, scale);
		float gy = y + 4f;
		GuiDraw.icon(
			graphics,
			font,
			MenuFont.CAT,
			railX + (railW - gw) * 0.5f,
			gy,
			scale,
			ControlChrome.accent()
		);
		drawRailCaption(graphics, font, Utils.modVersion(), railX + railW * 0.5f, gy + 9f * scale + 1f, railW - 8f, ControlChrome.accent());
	}

	private static int groupSize(Group group) {
		int count = 0;
		for (Tab value : Tab.values()) {
			if (value.group == group) {
				count++;
			}
		}
		return count;
	}

	private static String groupGlyph(Group group) {
		return group.glyph;
	}

	private static void drawRailCaption(
		GuiGraphicsExtractor graphics,
		Font font,
		String label,
		float centerX,
		float y,
		float maxW,
		int color
	) {
		float scale = MenuFont.smallScale() * 0.94f;
		float width = font.width(MenuFont.small(label)) * scale;
		if (width > maxW && width > 0.5f) {
			scale *= maxW / width;
			width = maxW;
		}
		GuiDraw.text(graphics, font, MenuFont.small(label), centerX - width * 0.5f, MenuFont.menuY(y, scale), scale, color, false);
	}

	private void openControlGroup(Group group) {
		settingsOpen = false;
		notesOpen = false;
		searchOpen = false;
		featureOpen = false;
		fontPickerOpen = false;
		fontSearchFocused = false;
		selectGroup(group);
	}

	private void selectGroup(Group group) {
		if (group == Group.PLAYER) {
			selectTab(Tab.PLAYER);
			return;
		}
		if (tab.group == group) {
			return;
		}
		for (Tab value : Tab.values()) {
			if (value.group == group) {
				selectTab(value);
				return;
			}
		}
	}

	private void drawControlHeader(GuiGraphicsExtractor graphics, Font font, int mouseX, int mouseY) {
		float x = contentX();
		float y = windowY + 10;
		float w = contentW();
		hits.add(new Hit(windowX + sidebarW(), windowY, windowW - sidebarW(), toolbarH(), mx -> startDrag(mx, lastClickY), true));

		float tabX = x;
		float activeX = x;
		float activeW = 0f;
		for (Tab value : Tab.values()) {
			if (value.group != tab.group) {
				continue;
			}
			boolean on = tab == value;
			float textW = GuiDraw.menuWidth(font, value.label);
			float tw = textW + 16;
			float onT = anim("hdr-" + value.name(), on ? 1f : 0f);
			int color = Anim.mix(ControlChrome.muted(), ControlChrome.text(), onT);
			GuiDraw.menu(graphics, font, value.label, tabX, GuiDraw.middle(y, 22), color);
			if (on) {
				activeX = tabX;
				activeW = textW;
			}
			hits.add(new Hit(tabX, y, tw, 22, () -> selectTab(value)));
			tabX += tw + 6;
		}
		if (activeW > 0f) {
			if (tabLineX < 0f) {
				tabLineX = activeX;
				tabLineW = activeW;
			}
			tabLineX = Anim.exp(tabLineX, activeX, 18f, dt);
			tabLineW = Anim.exp(tabLineW, activeW, 18f, dt);
			GuiDraw.rounded(graphics, tabLineX, y + 19, tabLineW, 1.4f, 0.7f, ControlChrome.text());
		}

		float face = 22;
		float faceX = x + w - face;
		float hudX = faceX - 26;
		float bellX = hudX - 24;
		float searchW = 110;
		float searchX = bellX - 8 - searchW;
		searchFieldX = searchX;
		searchFieldW = searchW;
		ControlChrome.search(graphics, searchX, y, searchW, 22);
		markIf(searchOpen, graphics, searchX, y, searchW, 22);
		GuiDraw.icon(graphics, font, MenuFont.SEARCH, searchX + 8, GuiDraw.middle(y, 22), ControlChrome.muted());
		String shown = searchQuery.isEmpty() ? "Search" : caretText(searchQuery, searchOpen);
		GuiDraw.menu(graphics, font, clip(font, shown, (int) searchW - 28), searchX + 22, GuiDraw.middle(y, 22), searchQuery.isEmpty() ? ControlChrome.muted() : ControlChrome.text());
		hits.add(new Hit(searchX, y, searchW, 22, () -> {
			searchOpen = true;
			settingsOpen = false;
			notesOpen = false;
			featureOpen = false;
		}));

		boolean bellHover = GuiDraw.hovered(mouseX, mouseY, bellX, y, 22, 22);
		if (bellHover || notesOpen) {
			GuiDraw.circle(graphics, bellX + 11, y + 11, 10, 0x33FFFFFF);
		}
		drawCenteredIcon(graphics, font, MenuFont.BELL, bellX, y, 22, notesOpen ? ControlChrome.text() : ControlChrome.muted());
		if (ReleaseNotes.unread() && !notesOpen) {
			GuiDraw.circle(graphics, bellX + 16, y + 5, 2.1f, Theme.ACCENT);
		}
		hits.add(new Hit(bellX, y, 22, 22, () -> {
			notesOpen = !notesOpen;
			settingsOpen = false;
			searchOpen = false;
			featureOpen = false;
			if (notesOpen) {
				ReleaseNotes.markSeen();
			}
		}));

		boolean hudHover = GuiDraw.hovered(mouseX, mouseY, hudX, y, 22, 22);
		if (hudHover) {
			GuiDraw.circle(graphics, hudX + 11, y + 11, 10, 0x33FFFFFF);
		}
		drawCenteredIcon(graphics, font, MenuFont.HUD, hudX, y, 22, ControlChrome.text());
		hits.add(new Hit(hudX, y, 22, 22, () -> minecraft.gui.setScreen(new HudEditorScreen())));

		ControlChrome.face(graphics, faceX, y, face, playerSkin());
		hits.add(new Hit(faceX, y, face, 22, () -> {
			settingsOpen = false;
			selectTab(Tab.PLAYER);
		}));
	}

	private static String tabGlyph(Tab value) {
		return switch (value) {
			case WORLD, CAMERA -> MenuFont.GLOBE;
			case COMBAT -> MenuFont.SWORD;
			case ESP, PLAYERS, CATALOG, STARS -> MenuFont.EYE;
			case OVERLAY, MEDIA -> MenuFont.DISPLAY;
			case BARS -> MenuFont.BARS;
			case MINING, HOLLOWS -> MenuFont.DIAMOND;
			case FARMING, GARDEN, GREENHOUSE -> MenuFont.GRAIN;
			case TOOLS -> MenuFont.PIN;
			case MENUS, KEYS -> MenuFont.HANGER;
			case STATUS -> MenuFont.SPEED;
			case PLAYER -> MenuFont.PERSON;
			case SETTINGS -> MenuFont.PALETTE;
		};
	}

	private void drawToolbar(GuiGraphicsExtractor graphics, Font font, int mouseX, int mouseY) {
		if (controlCenter()) {
			drawControlHeader(graphics, font, mouseX, mouseY);
			return;
		}
		float x = contentX();
		float y = windowY + 5;
		float w = contentW();
		GuiDraw.hline(graphics, windowX + SIDEBAR_W + 1, windowY + TOOLBAR_H - 1, windowW - SIDEBAR_W - 1, Theme.LINE);
		hits.add(new Hit(windowX + SIDEBAR_W, windowY, windowW - SIDEBAR_W, TOOLBAR_H, mx -> startDrag(mx, lastClickY), true));

		float labelY = GuiDraw.middle(y, 14);
		boolean hudHover = GuiDraw.hovered(mouseX, mouseY, x, y, ACTION_W, 14);
		ClickLook.panel(graphics, x, y, ACTION_W, 14, 5, hudHover ? Theme.CARD_HOVER : Theme.CARD, Theme.LINE);
		GuiDraw.menu(graphics, font, "HUD", x + (ACTION_W - GuiDraw.menuWidth(font, "HUD")) / 2f, labelY, Theme.TEXT);
		hits.add(new Hit(x, y, ACTION_W, 14, () -> minecraft.gui.setScreen(new HudEditorScreen())));

		float titleX = x + ACTION_W + 8;
		float searchMax = w - ACTION_W - 8 - ICON_SLOT * 3 - 8;
		searchFieldX = titleX;
		searchFieldW = Mth.lerp(searchT, 72, Math.max(72, searchMax));

		if (searchT > 0.08f) {
			ClickLook.panel(graphics, searchFieldX, y, searchFieldW, 14, 5, Theme.CARD_HOVER, Theme.ACCENT);
			markIf(searchOpen, graphics, searchFieldX, y, searchFieldW, 14);
			String shown = searchQuery.isEmpty() ? "Search settings..." : caretText(searchQuery, searchOpen);
			int color = searchQuery.isEmpty() ? Theme.MUTED : Theme.TEXT;
			GuiDraw.menu(graphics, font, clip(font, shown, (int) searchFieldW - 10), searchFieldX + 6, labelY, color);
			hits.add(new Hit(searchFieldX, y, searchFieldW, 14, () -> searchOpen = true));
		} else {
			GuiDraw.menu(graphics, font, tab.label, titleX, labelY, Theme.HEADER);
		}

		float iconX = x + w - ICON_SLOT * 3;
		drawIconButton(graphics, font, mouseX, mouseY, iconX, y, MenuFont.SETTINGS, settingsOpen, () -> {
			settingsOpen = !settingsOpen;
			notesOpen = false;
			searchOpen = false;
			featureOpen = false;
			if (!settingsOpen) {
				fontPickerOpen = false;
				fontSearchFocused = false;
			}
		});
		drawIconButton(graphics, font, mouseX, mouseY, iconX + ICON_SLOT, y, MenuFont.BELL, notesOpen, () -> {
			notesOpen = !notesOpen;
			settingsOpen = false;
			searchOpen = false;
			featureOpen = false;
			fontPickerOpen = false;
			fontSearchFocused = false;
			if (notesOpen) {
				ReleaseNotes.markSeen();
			}
		});
		if (ReleaseNotes.unread() && !notesOpen) {
			GuiDraw.circle(graphics, iconX + ICON_SLOT + ICON_SLOT - 2.5f, y + 3.2f, 2.1f, Theme.ACCENT);
		}
		drawIconButton(graphics, font, mouseX, mouseY, iconX + ICON_SLOT * 2, y, MenuFont.SEARCH, searchOpen, () -> {
			searchOpen = !searchOpen;
			settingsOpen = false;
			notesOpen = false;
			featureOpen = false;
			fontPickerOpen = false;
			fontSearchFocused = false;
			if (!searchOpen) {
				searchQuery = "";
			}
		});
	}

	private void drawIconButton(GuiGraphicsExtractor graphics, Font font, int mouseX, int mouseY, float x, float y, String glyph, boolean active, Runnable click) {
		boolean hover = GuiDraw.hovered(mouseX, mouseY, x, y, ICON_SLOT, 14);
		float t = anim("icon-" + glyph, hover || active ? 1f : 0f);
		if (t > 0.02f) {
			GuiDraw.rounded(graphics, x, y, ICON_SLOT, 14, 4, Anim.fade(Theme.CARD_HOVER, t));
		}
		float iw = GuiDraw.iconWidth(font, glyph);
		GuiDraw.icon(graphics, font, glyph, x + (ICON_SLOT - iw) * 0.5f, GuiDraw.middle(y, 14), active ? Theme.ACCENT : Theme.MUTED);
		hits.add(new Hit(x, y, ICON_SLOT, 14, click));
	}

	private static void drawCenteredIcon(
		GuiGraphicsExtractor graphics,
		Font font,
		String glyph,
		float x,
		float y,
		float size,
		int color
	) {
		float iw = GuiDraw.iconWidth(font, glyph);
		float ih = 9.0f;
		GuiDraw.icon(graphics, font, glyph, x + (size - iw) * 0.5f, y + (size - ih) * 0.5f, color);
	}

	private static String clip(Font font, String value, int maxWidth) {
		if (GuiDraw.menuWidth(font, value) <= maxWidth) {
			return value;
		}
		String trimmed = value;
		while (trimmed.length() > 1 && GuiDraw.menuWidth(font, trimmed + "..") > maxWidth) {
			trimmed = trimmed.substring(0, trimmed.length() - 1);
		}
		return trimmed + "..";
	}

	private void drawSearchResults(GuiGraphicsExtractor graphics, Font font, int mouseX, int mouseY) {
		List<SearchEntry> matches = matches();
		float top = windowY + toolbarH() + 2;
		if (matches.isEmpty()) {
			if (controlCenter()) {
				ControlChrome.sheet(graphics, searchFieldX, top, searchFieldW, 20);
			} else {
				ClickLook.panel(graphics, searchFieldX, top, searchFieldW, 20, 6, Anim.fade(Theme.PANEL, searchT), Theme.LINE);
			}
			GuiDraw.menu(graphics, font, "No matches", searchFieldX + 8, GuiDraw.middle(top, 20), controlCenter() ? ControlChrome.muted() : Theme.MUTED);
			return;
		}
		float h = matches.size() * 16 + 6;
		if (controlCenter()) {
			ControlChrome.sheet(graphics, searchFieldX, top, searchFieldW, h);
		} else {
			ClickLook.panel(graphics, searchFieldX, top, searchFieldW, h, 6, Anim.fade(Theme.PANEL, searchT), Theme.LINE);
		}
		float iy = top + 3;
		for (SearchEntry entry : matches) {
			boolean hover = GuiDraw.hovered(mouseX, mouseY, searchFieldX, iy, searchFieldW, 16);
			if (hover) {
				GuiDraw.rounded(graphics, searchFieldX + 2, iy, searchFieldW - 4, 16, 4, Theme.CARD_HOVER);
			}
			GuiDraw.menu(graphics, font, entry.label, searchFieldX + 8, GuiDraw.middle(iy, 16), hover ? Theme.ACCENT : Theme.TEXT);
			GuiDraw.small(graphics, font, entry.hint, searchFieldX + searchFieldW - GuiDraw.smallWidth(font, entry.hint) - 8, GuiDraw.middle(iy, 16) + 1, Theme.MUTED);
			hits.add(new Hit(searchFieldX, iy, searchFieldW, 16, () -> {
				openSearch(entry);
			}));
			iy += 16;
		}
	}

	private List<SearchEntry> matches() {
		String q = searchQuery.trim().toLowerCase(Locale.ROOT);
		List<SearchEntry> out = new ArrayList<>();
		if (q.isEmpty()) {
			return out;
		}
		for (SearchEntry entry : SEARCH) {
			if (entry.label.toLowerCase(Locale.ROOT).contains(q) || entry.hint.toLowerCase(Locale.ROOT).contains(q) || entry.tab.label.toLowerCase(Locale.ROOT).contains(q)) {
				out.add(entry);
			}
		}
		return out;
	}

	private void openSearch(SearchEntry entry) {
		searchQuery = "";
		searchOpen = false;
		if (entry.tab == Tab.SETTINGS && !controlCenter()) {
			settingsOpen = true;
			notesOpen = false;
			featureOpen = false;
			return;
		}
		selectTab(entry.tab);
	}

	private void drawSettings(GuiGraphicsExtractor graphics, Font font, int mouseX, int mouseY) {
		settingsX = contentX() + contentW() - PANEL_W;
		settingsY = windowY + toolbarH() + 2;
		float sheetH = settingsHeight() * Math.max(0.2f, settingsT);
		if (controlCenter()) {
			ControlChrome.sheet(graphics, settingsX, settingsY, PANEL_W, sheetH);
		} else {
			GuiDraw.sheet(graphics, settingsX, settingsY, PANEL_W, sheetH, 8, Anim.fade(Theme.SHEET, settingsT), Anim.fade(Theme.ACCENT, settingsT));
		}
		if (settingsT < 0.85f) {
			return;
		}
		GuiDraw.menu(graphics, font, "Theme", settingsX + 8, settingsY + 6, Theme.HEADER);
		float y = cycle(graphics, font, settingsX + 8, settingsY + 20, PANEL_W - 16, mouseX, mouseY, "Menu", () -> StrayConfig.get().clickGui ? "Click GUI" : "Stray", () -> {
			StrayConfig config = StrayConfig.get();
			config.clickGui = true;
			UnloadState.markDirty();
		});
		y = colorRow(graphics, font, settingsX + 8, y, PANEL_W - 16, mouseX, mouseY, "Glass", StrayConfig.get().controlPaneRgb, PickerTarget.CONTROL);
		y = colorRow(graphics, font, settingsX + 8, y, PANEL_W - 16, mouseX, mouseY, "Pills", StrayConfig.get().controlPillRgb, PickerTarget.PILL);
		y = slider(graphics, font, settingsX + 8, y, PANEL_W - 16, "Frost", Math.round(StrayConfig.get().controlFrost * 100) + "%", StrayConfig.get().controlFrost, v -> StrayConfig.get().controlFrost = StrayConfig.clamp(v, 0f, 1f));
		GuiDraw.small(graphics, font, "Accent", settingsX + 8, y + 2, controlCenter() ? ControlChrome.muted() : Theme.MUTED);
		y = swatchRow(graphics, mouseX, mouseY, settingsX + 10, y + 14, PANEL_W - 26, Theme.PRESETS, true);
		y = colorRow(graphics, font, settingsX + 8, y, PANEL_W - 16, mouseX, mouseY, "Custom", StrayConfig.get().themeAccentRgb, PickerTarget.THEME);
		GuiDraw.small(graphics, font, "Pane", settingsX + 8, y + 1, Theme.MUTED);
		y = swatchRow(graphics, mouseX, mouseY, settingsX + 10, y + 12, PANEL_W - 26, Theme.PANE_PRESETS, false);
		y = colorRow(graphics, font, settingsX + 8, y, PANEL_W - 16, mouseX, mouseY, "Custom", StrayConfig.get().themePaneRgb, PickerTarget.PANE);
		GuiDraw.small(graphics, font, "Scale", settingsX + 8, y + 1, Theme.MUTED);
		y += 12;
		y = chipRow(graphics, font, settingsX + 8, y, PANEL_W - 16, mouseX, mouseY, MenuScale.LABELS, MenuScale.index(), index -> {
			MenuScale.set(index);
		});
		y = slider(graphics, font, settingsX + 8, y, PANEL_W - 16, "HUD", Math.round(StrayConfig.get().hudOpacity * 100) + "%", (StrayConfig.get().hudOpacity - 0.20f) / 0.80f, v -> {
			StrayConfig.get().hudOpacity = StrayConfig.clamp(0.20f + v * 0.80f, 0.20f, 1f);
			Theme.refresh();
		});
		y = toggle(graphics, font, settingsX + 8, y, PANEL_W - 16, mouseX, mouseY, "Menu stars", StrayConfig.get().menuStarfield, v -> StrayConfig.get().menuStarfield = v);
		y = toggle(graphics, font, settingsX + 8, y, PANEL_W - 16, mouseX, mouseY, "HUD stars", StrayConfig.get().hudStarfield, v -> StrayConfig.get().hudStarfield = v);
		y = toggle(graphics, font, settingsX + 8, y, PANEL_W - 16, mouseX, mouseY, "Accent outlines", StrayConfig.get().accentOutlines, v -> {
			StrayConfig.get().accentOutlines = v;
			Theme.refresh();
		});
		toggle(graphics, font, settingsX + 8, y, PANEL_W - 16, mouseX, mouseY, "Animations", StrayConfig.get().uiAnimations, v -> StrayConfig.get().uiAnimations = v);
	}

	private float settingsHeight() {
		return SETTINGS_H + dropExtra("settings.hud");
	}

	/** Extra height the named dropdowns take up while open (last frame's value). */
	private float dropExtra(String... keys) {
		float sum = 0f;
		for (String key : keys) {
			sum += dropdownH.getOrDefault(key, 0f);
		}
		return sum;
	}

	private List<String> fontMatches() {
		String q = fontQuery.trim().toLowerCase(Locale.ROOT);
		List<String> out = new ArrayList<>();
		if (q.isEmpty() || "nunito".contains(q)) {
			out.add("");
		}
		if (q.isEmpty() || "minecraft".contains(q) || "vanilla".contains(q)) {
			out.add(MenuFont.MINECRAFT_FAMILY);
		}
		for (String family : SystemFonts.families()) {
			if (MenuFont.minecraftFamily(family)) {
				continue;
			}
			if (q.isEmpty() || family.toLowerCase(Locale.ROOT).contains(q)) {
				out.add(family);
			}
		}
		return out;
	}

	private float swatchRow(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float startX, float startY, float maxW, Theme.Swatch[] swatches, boolean accent) {
		float dx = startX;
		float dy = startY;
		float rowEnd = startX + Math.max(16, maxW);
		for (int i = 0; i < swatches.length; i++) {
			Theme.Swatch swatch = swatches[i];
			int current = accent ? StrayConfig.get().themeAccentRgb : StrayConfig.get().themePaneRgb;
			boolean active = (current & 0xFFFFFF) == swatch.rgb();
			boolean hover = GuiDraw.hovered(mouseX, mouseY, dx, dy, 14, 14);
			GuiDraw.rounded(graphics, dx - 1, dy - 1, 16, 16, 4, active || hover ? ink() : fade());
			GuiDraw.rounded(graphics, dx, dy, 14, 14, 3, 0xFF000000 | swatch.rgb());
			hits.add(new Hit(dx, dy, 14, 14, accent ? () -> Theme.applyPreset(swatch) : () -> Theme.applyPanePreset(swatch)));
			dx += 18;
			if (i + 1 < swatches.length && dx + 14 > rowEnd) {
				dx = startX;
				dy += 18;
			}
		}
		return dy + 18;
	}

	private static float swatchBlockH(int count, float maxW) {
		int per = Math.max(1, (int) (maxW / 18f));
		int rows = (count + per - 1) / per;
		return rows * 18f;
	}

	private void drawNotes(GuiGraphicsExtractor graphics, Font font, int mouseX, int mouseY) {
		notesX = contentX() + contentW() - PANEL_W;
		notesY = windowY + toolbarH() + 2;
		notesH = Math.min(windowH - toolbarH() - 10, 210);
		if (controlCenter()) {
			ControlChrome.sheet(graphics, notesX, notesY, PANEL_W, notesH * Math.max(0.2f, notesT));
		} else {
			GuiDraw.sheet(graphics, notesX, notesY, PANEL_W, notesH * Math.max(0.2f, notesT), 8, Anim.fade(Theme.SHEET, notesT), Anim.fade(Theme.ACCENT, notesT));
		}
		if (notesT < 0.85f) {
			return;
		}
		GuiDraw.menu(graphics, font, "What's new", notesX + 8, notesY + 6, Theme.HEADER);
		float listX = notesX + 8;
		float listY = notesY + 20;
		float listW = PANEL_W - 16;
		float listH = notesH - 28;
		float row = 11f;
		float contentH = ReleaseNotes.contentHeight(font, listW, row);
		float maxScroll = Math.max(0f, contentH - listH);
		notesScroll = Mth.clamp(notesScroll, 0f, maxScroll);
		boolean clipped = GuiDraw.scissor(graphics, listX, listY, listW, listH);
		float y = listY - notesScroll;
		float bulletW = GuiDraw.menuWidth(font, "• ");
		float wrapW = Math.max(8f, listW - bulletW);
		for (ReleaseNotes.Entry entry : ReleaseNotes.visible()) {
			GuiDraw.small(graphics, font, entry.version(), listX, y, Theme.ACCENT);
			y += 12;
			for (String line : entry.lines()) {
				List<String> rows = ReleaseNotes.wrapLine(font, line, wrapW);
				for (int i = 0; i < rows.size(); i++) {
					if (i == 0) {
						GuiDraw.menu(graphics, font, "• " + rows.get(i), listX, y, Theme.TEXT);
					} else {
						GuiDraw.menu(graphics, font, rows.get(i), listX + bulletW, y, Theme.TEXT);
					}
					y += row;
				}
			}
			y += 6;
		}
		if (clipped) {
			GuiDraw.disableScissor(graphics);
		}
		hits.add(new Hit(notesX, notesY, PANEL_W, notesH, () -> {
		}));
	}

	private void drawColumns(GuiGraphicsExtractor graphics, Font font, int mouseX, int mouseY) {
		float left = contentX();
		float top = windowY + toolbarH() + 6;
		float col = colW();
		float right = left + col + COL_GAP;
		float ix = innerX(left);
		float rx = innerX(right);
		float iw = innerW(col);
		StrayConfig config = StrayConfig.get();
		if (!controlCenter() && tab == Tab.SETTINGS) {
			selectTab(Tab.WORLD);
		}
		if (controlCenter()) {
			drawControlColumns(graphics, font, mouseX, mouseY, left, right, top, col, ix, rx, iw, config);
			return;
		}

		switch (tab) {
			case WORLD -> {
				float y = featureCard(graphics, font, left, top, col, cardHeight(2), "World");
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "World tint", config.worldTintEnabled, v -> config.worldTintEnabled = v, Feature.WORLD);
				toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Skybox", config.skyTintEnabled, v -> config.skyTintEnabled = v, Feature.SKY);

				y = featureCard(graphics, font, right, top, col, cardHeight(6), "Camera");
				y = toggle(graphics, font, rx, y, iw, mouseX, mouseY, "Fog", config.fogEnabled, v -> config.fogEnabled = v, Feature.FOG);
				y = toggle(graphics, font, rx, y, iw, mouseX, mouseY, "Aspect ratio", config.aspectEnabled, v -> config.aspectEnabled = v, Feature.VIEW);
				y = toggle(graphics, font, rx, y, iw, mouseX, mouseY, "Motion blur", config.motionBlurEnabled, v -> config.motionBlurEnabled = v, Feature.MOTION);
				y = toggle(graphics, font, rx, y, iw, mouseX, mouseY, "1.8 skull hold", config.legacySkullHold, v -> config.legacySkullHold = v);
				y = toggle(graphics, font, rx, y, iw, mouseX, mouseY, "Backwards walk", config.legacyBackwardsWalk, v -> config.legacyBackwardsWalk = v);
				toggle(graphics, font, rx, y, iw, mouseX, mouseY, "Hand-only bobbing", config.handOnlyBobbing, v -> config.handOnlyBobbing = v);
			}
			case COMBAT -> {
				float y = featureCard(graphics, font, left, top, col, cardHeight(1), "Party stats");
				toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Join messages", config.partyFinderStats, v -> config.partyFinderStats = v);

				float clickerH = fitH(top, cardHeight(1 + autoClickerFieldRows()));
				y = featureCard(graphics, font, right, top, col, clickerH, "Auto clicker");
				y = toggle(graphics, font, rx, y, iw, mouseX, mouseY, "Enable", config.autoClickerEnabled, v -> config.autoClickerEnabled = v);
				drawFeatureFields(graphics, font, mouseX, mouseY, rx, y, iw, Feature.AUTO_CLICKER);
			}
			case ESP -> drawMobsTab(graphics, font, mouseX, mouseY);
			case OVERLAY -> {
				float y = featureCard(graphics, font, left, top, col, cardHeight(7), "HUD");
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Watermark", config.watermarkEnabled, v -> config.watermarkEnabled = v, Feature.WATERMARK);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Music", config.musicHudEnabled, v -> config.musicHudEnabled = v, Feature.MUSIC);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Picture in picture", config.pipEnabled, v -> config.pipEnabled = v, Feature.PIP);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Raw mats", config.rawmatsHudEnabled, v -> config.rawmatsHudEnabled = v, Feature.RAWMATS);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Inventory HUD", config.inventoryHudEnabled, v -> config.inventoryHudEnabled = v, Feature.INVENTORY);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Custom title", config.customTitleEnabled, v -> config.customTitleEnabled = v);
				clickRow(graphics, font, ix, y, iw, mouseX, mouseY, "Edit titles", () -> minecraft.gui.setScreen(new CustomTitleScreen(this)));
			}
			case BARS -> {
				float y = featureCard(graphics, font, left, top, col, cardHeight(1) + 28, "Info");
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Scoreboard", config.hudScoreboard, v -> config.hudScoreboard = v);
				GuiDraw.menu(graphics, font, "Move and scale each piece", ix, y + 4, fade());
				GuiDraw.menu(graphics, font, "from the toolbar HUD editor.", ix, y + 16, fade());
			}
			case TOOLS -> {
				float y = featureCard(graphics, font, left, top, col, cardHeight(4), "Tools");
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Command rings", config.commandRingsEnabled, v -> config.commandRingsEnabled = v, Feature.RINGS);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "AOTV sim (singleplayer)", config.aotvSimEnabled, v -> config.aotvSimEnabled = v);
			}
			case MENUS -> {
				float menusH = cardHeight(12);
				float y = featureCard(graphics, font, left, top, col, menusH, "Menus");
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Loadouts", config.loadoutsEnabled, v -> config.loadoutsEnabled = v, Feature.LOADOUTS);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Wardrobe", config.wardrobeEnabled, v -> config.wardrobeEnabled = v, Feature.WARDROBE);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Profile viewer", config.profileViewerEnabled, v -> config.profileViewerEnabled = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Storage preview", config.storagePreviewEnabled, v -> config.storagePreviewEnabled = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Preview needs Shift", config.storagePreviewHoldShift, v -> config.storagePreviewHoldShift = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Themed GUIs", config.themedGuisEnabled, v -> config.themedGuisEnabled = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Themed chat", config.themedChatEnabled, v -> config.themedChatEnabled = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Compact stash chat", config.stashChatCompact, v -> config.stashChatCompact = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Cleaner NPC chat", config.npcChatClean, v -> config.npcChatClean = v);
				toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Open animation", config.loadoutsOpenAnim, v -> config.loadoutsOpenAnim = v);

				float liveH = cardHeight(2);
				y = featureCard(graphics, font, left, top + menusH + 8, col, liveH, "Live");
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Global IRC", config.strayIrcEnabled, v -> config.strayIrcEnabled = v);

				float experimentsH = cardHeight(1 + Feature.AUTO_EXPERIMENTS.rows());
				y = featureCard(graphics, font, left, top + menusH + 8 + liveH + 8, col, experimentsH, "Auto experiments");
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Enable", config.autoExperimentsEnabled, v -> config.autoExperimentsEnabled = v);
				drawFeatureFields(graphics, font, mouseX, mouseY, ix, y, iw, Feature.AUTO_EXPERIMENTS);

				float bindsH = cardHeight(9);
				y = featureCard(graphics, font, right, top, col, bindsH, "Keybinds");
				y = drawMenuKeybinds(graphics, font, rx, y, iw, mouseX, mouseY);
				y = featureCard(graphics, font, right, top + bindsH + 8, col, cardHeight(6), "Commands");
				GuiDraw.menu(graphics, font, "/loadouts  /ld", rx, y + 2, ink());
				GuiDraw.menu(graphics, font, "/wardrobe  /wd", rx, y + 16, ink());
				GuiDraw.menu(graphics, font, "/pv  /profile", rx, y + 30, ink());
				GuiDraw.menu(graphics, font, "/irc users  /st ping", rx, y + 44, ink());
				GuiDraw.menu(graphics, font, dev.stray.client.EditionGate.slotHint() + " equips and closes", rx, y + 58, fade());

				float cursorTop = top + bindsH + 8 + cardHeight(6) + 8;
				y = featureCard(graphics, font, right, cursorTop, col, cardHeight(3), "Cursor");
				drawCursorReset(graphics, font, rx, y, iw, mouseX, mouseY);
			}
			case STATUS -> {
				float y = featureCard(graphics, font, left, top, col, cardHeight(5), "Location");
				y = readout(graphics, font, ix, y, iw, "Hypixel", SkyblockLocation.onHypixel);
				y = readout(graphics, font, ix, y, iw, "Skyblock", SkyblockLocation.inSkyblock);
				y = readout(graphics, font, ix, y, iw, "The End", SkyblockLocation.inTheEnd);
		y = statRow(graphics, font, ix, y, iw, "Lobby", StrayLive.roomId());
				String area = SkyblockLocation.area.isEmpty() ? "Unknown" : SkyblockLocation.area;
				GuiDraw.menu(graphics, font, clip(font, area, (int) iw - 4), ix, GuiDraw.middle(y, ROW), fade());

				y = featureCard(graphics, font, right, top, col, cardHeight(2), "Client");
				y = statRow(graphics, font, rx, y, iw, "FPS", HudStats.fps() + "");
				statRow(graphics, font, rx, y, iw, "Ping", HudStats.pingLabel());
			}
			case MINING -> {
				float y = featureCard(graphics, font, left, top, col, cardHeight(7), "Mining");
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Mining HUD", config.miningHudEnabled, v -> config.miningHudEnabled = v, Feature.MINING);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Commission ESP", config.titaniumEsp, v -> config.titaniumEsp = v, Feature.TITANIUM);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "CH waypoints", config.crystalHollowsWaypoints, v -> config.crystalHollowsWaypoints = v, Feature.CRYSTAL);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Powder Mining", config.powderMiningEnabled, v -> config.powderMiningEnabled = v, Feature.CHEST);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "CH map", config.crystalHollowsMap, v -> config.crystalHollowsMap = v, Feature.CH_MAP);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Robot part alert", config.nucleusAlertParts, v -> config.nucleusAlertParts = v);
				toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Divan tool alert", config.nucleusAlertTools, v -> config.nucleusAlertTools = v);

				y = featureCard(graphics, font, right, top, col, cardTop() + cardHead() + 54 + cardPad(), "Live");
				var snap = MiningTracker.snapshot();
				GuiDraw.menu(graphics, font, snap.ability(), rx, y + 2, ink());
				GuiDraw.menu(graphics, font, snap.abilityReady() ? "Ready" : snap.abilityLabel(), rx, y + 14, snap.abilityReady() ? Theme.ACCENT : fade());
				String jobs = snap.commissions().isEmpty() ? "No commissions" : snap.commissions().size() + " commission" + (snap.commissions().size() == 1 ? "" : "s");
				GuiDraw.menu(graphics, font, jobs, rx, y + 26, fade());
				String titanium = titaniumLiveLabel();
				int titaniumColor = titanium == null ? Theme.MUTED : Theme.ACCENT;
				if (titanium == null) {
					titanium = "No titanium job";
				}
				GuiDraw.menu(graphics, font, clip(font, titanium, (int) iw - 4), rx, y + 38, titaniumColor);
			}
			case FARMING -> {
				float farmingH = cardHeight(5);
				float dnaH = cardHeight(1 + Feature.AUTO_DNA.rows());
				float y = featureCard(graphics, font, left, top, col, farmingH, "Farming");
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Yaw / Pitch", config.farmingYawPitch, v -> config.farmingYawPitch = v, Feature.FARMING);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Composter overlay", config.composterHudEnabled, v -> config.composterHudEnabled = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Garden plots", config.gardenPlotsWidget, v -> config.gardenPlotsWidget = v, Feature.PLOTS);
				toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Pest ESP", config.pestEspEnabled, v -> config.pestEspEnabled = v, Feature.PEST);

				y = featureCard(graphics, font, left, top + farmingH + 8, col, dnaH, "Auto DNA");
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Enable", config.autoDnaEnabled, v -> config.autoDnaEnabled = v);
				drawFeatureFields(graphics, font, mouseX, mouseY, ix, y, iw, Feature.AUTO_DNA);

				y = featureCard(graphics, font, right, top, col, cardHeight(5), "Contest");
				var contest = JacobContestTracker.snapshot();
				if (contest.present()) {
					GuiDraw.menu(graphics, font, clip(font, contest.crop() + "  " + contest.remaining(), (int) iw - 4), rx, y + 2, ink());
					GuiDraw.menu(graphics, font, String.format(Locale.ROOT, "%,d collected", contest.score()), rx, y + 16, fade());
					String projected = contest.projectedRank().name() + "  " + String.format(Locale.ROOT, "%,d", contest.projectedScore());
					GuiDraw.menu(graphics, font, clip(font, projected, (int) iw - 4), rx, y + 30, Theme.ACCENT);
					String details = contest.detailsLine();
					if (!details.isEmpty()) {
						GuiDraw.small(graphics, font, clip(font, details, (int) iw - 4), rx, y + 44, Theme.ACCENT);
					}
					String rate = String.format(Locale.ROOT, "%,.0f/s · %,.0f/update", contest.perSecond(), contest.perUpdate());
					GuiDraw.small(graphics, font, clip(font, rate, (int) iw - 4), rx, y + 56, fade());
				} else {
					GuiDraw.menu(graphics, font, "No active Jacob contest", rx, y + 2, fade());
					GuiDraw.small(graphics, font, "Reads the live player-list widget", rx, y + 16, fade());
					if (minecraft.player != null && FarmingHud.holdingTool(minecraft.player)) {
						GuiDraw.menu(graphics, font, "Yaw  " + FarmingHud.yawLabel(minecraft.player), rx, y + 32, ink());
						GuiDraw.menu(graphics, font, "Pitch  " + FarmingHud.pitchLabel(minecraft.player), rx, y + 46, ink());
					}
				}
			}
			case PLAYER -> drawPlayerTab(graphics, font, mouseX, mouseY);
			case SETTINGS -> drawControlSettings(graphics, font, mouseX, mouseY, left, right, top, col, ix, rx, iw);
			default -> drawControlColumns(graphics, font, mouseX, mouseY, left, right, top, col, ix, rx, iw, config);
		}
	}

	private void drawControlColumns(
		GuiGraphicsExtractor graphics,
		Font font,
		int mouseX,
		int mouseY,
		float left,
		float right,
		float top,
		float col,
		float ix,
		float rx,
		float iw,
		StrayConfig config
	) {
		switch (tab) {
			case WORLD -> {
				float y = sectionLabel(graphics, font, left, top, "Tint");
				y = controlCard(graphics, font, left, y, col, mouseX, mouseY, "World tint", config.worldTintEnabled, v -> config.worldTintEnabled = v, Feature.WORLD);
				controlCard(graphics, font, left, y, col, mouseX, mouseY, "Skybox", config.skyTintEnabled, v -> config.skyTintEnabled = v, Feature.SKY);
			}
			case CAMERA -> {
				float y = sectionLabel(graphics, font, left, top, "Lens");
				y = controlCard(graphics, font, left, y, col, mouseX, mouseY, "Fog", config.fogEnabled, v -> config.fogEnabled = v, Feature.FOG);
				y = controlCard(graphics, font, left, y, col, mouseX, mouseY, "Aspect ratio", config.aspectEnabled, v -> config.aspectEnabled = v, Feature.VIEW);
				y = toggleCard(graphics, font, left, y, col, mouseX, mouseY, "1.8 skull hold", config.legacySkullHold, v -> config.legacySkullHold = v);
				y = toggleCard(graphics, font, left, y, col, mouseX, mouseY, "Backwards walk", config.legacyBackwardsWalk, v -> config.legacyBackwardsWalk = v);
				y = toggleCard(graphics, font, left, y, col, mouseX, mouseY, "Hand-only bobbing", config.handOnlyBobbing, v -> config.handOnlyBobbing = v);
				y = sectionLabel(graphics, font, right, top, "Motion");
				controlCard(graphics, font, right, y, col, mouseX, mouseY, "Motion blur", config.motionBlurEnabled, v -> config.motionBlurEnabled = v, Feature.MOTION);
			}
			case COMBAT -> {
				float y = sectionLabel(graphics, font, left, top, "Party");
				toggleCard(graphics, font, left, y, col, mouseX, mouseY, "Party stats", config.partyFinderStats, v -> config.partyFinderStats = v);

				y = sectionLabel(graphics, font, right, top, "Clicks");
				float clickerH = config.autoClickerEnabled ? fitH(y, cardHeight(autoClickerFieldRows())) : cardHeight(0);
				y = featureCard(graphics, font, right, y, col, clickerH, "Auto clicker", config.autoClickerEnabled, v -> config.autoClickerEnabled = v, mouseX, mouseY);
				if (config.autoClickerEnabled) {
					drawFeatureFields(graphics, font, mouseX, mouseY, rx, y, iw, Feature.AUTO_CLICKER);
				}
			}
			case ESP -> {
				float y = sectionLabel(graphics, font, left, top, "World");
				y = controlCard(graphics, font, left, y, col, mouseX, mouseY, "Block outline", config.blockOutlineGlow, v -> config.blockOutlineGlow = v, Feature.BLOCK);
				y = sectionLabel(graphics, font, right, top, "Items");
				controlCard(graphics, font, right, y, col, mouseX, mouseY, "Held item", config.heldItemShaderEnabled, v -> config.heldItemShaderEnabled = v, Feature.HELD_ITEM);
			}
			case PLAYERS -> drawEntityVisualsTab(graphics, font, mouseX, mouseY, left, right, top, col, ix, rx, iw, EntityKind.PLAYER);
			case CATALOG -> drawEntityVisualsTab(graphics, font, mouseX, mouseY, left, right, top, col, ix, rx, iw, EntityKind.MOB);
			case STARS -> drawEntityVisualsTab(graphics, font, mouseX, mouseY, left, right, top, col, ix, rx, iw, EntityKind.STAR);
			case OVERLAY -> {
				float y = sectionLabel(graphics, font, left, top, "Info");
				y = controlCard(graphics, font, left, y, col, mouseX, mouseY, "Watermark", config.watermarkEnabled, v -> config.watermarkEnabled = v, Feature.WATERMARK);
				y = controlCard(graphics, font, left, y, col, mouseX, mouseY, "Picture in picture", config.pipEnabled, v -> config.pipEnabled = v, Feature.PIP);
				y = controlCard(graphics, font, left, y, col, mouseX, mouseY, "Raw mats", config.rawmatsHudEnabled, v -> config.rawmatsHudEnabled = v, Feature.RAWMATS);
				y = sectionLabel(graphics, font, right, top, "Inventory");
				y = controlCard(graphics, font, right, y, col, mouseX, mouseY, "Inventory HUD", config.inventoryHudEnabled, v -> config.inventoryHudEnabled = v, Feature.INVENTORY);
				featureCard(
					graphics,
					font,
					right,
					y,
					col,
					cardHeight(0),
					"Custom title",
					config.customTitleEnabled,
					v -> config.customTitleEnabled = v,
					mouseX,
					mouseY,
					"Edit",
					() -> minecraft.gui.setScreen(new CustomTitleScreen(this))
				);
			}
			case MEDIA -> {
				float y = sectionLabel(graphics, font, left, top, "Now playing");
				controlCard(graphics, font, left, y, col, mouseX, mouseY, "Music", config.musicHudEnabled, v -> config.musicHudEnabled = v, Feature.MUSIC);
			}
			case BARS -> {
				float y = sectionLabel(graphics, font, left, top, "Vanilla HUD");
				y = featureCard(graphics, font, left, y, col, cardHeight(1) + 28, "Show");
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Scoreboard", config.hudScoreboard, v -> config.hudScoreboard = v);
				GuiDraw.menu(graphics, font, "Move and scale each piece", ix, y + 4, fade());
				GuiDraw.menu(graphics, font, "from the toolbar HUD editor.", ix, y + 16, fade());
			}
			case TOOLS -> {
				float y = sectionLabel(graphics, font, left, top, "World");
				y = controlCard(graphics, font, left, y, col, mouseX, mouseY, "Command rings", config.commandRingsEnabled, v -> config.commandRingsEnabled = v, Feature.RINGS);
				toggleCard(graphics, font, left, y, col, mouseX, mouseY, "AOTV sim (singleplayer)", config.aotvSimEnabled, v -> config.aotvSimEnabled = v);
				y = sectionLabel(graphics, font, right, top, "Routes");
			}
			case MENUS -> {
				float y = sectionLabel(graphics, font, left, top, "Skyblock");
				y = controlCard(graphics, font, left, y, col, mouseX, mouseY, "Loadouts", config.loadoutsEnabled, v -> config.loadoutsEnabled = v, Feature.LOADOUTS);
				y = controlCard(graphics, font, left, y, col, mouseX, mouseY, "Wardrobe", config.wardrobeEnabled, v -> config.wardrobeEnabled = v, Feature.WARDROBE);
				y = toggleCard(graphics, font, left, y, col, mouseX, mouseY, "Global IRC", config.strayIrcEnabled, v -> config.strayIrcEnabled = v);
				y = featureCard(graphics, font, left, y, col, cardHeight(9), "Menus");
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Profile viewer", config.profileViewerEnabled, v -> config.profileViewerEnabled = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Storage preview", config.storagePreviewEnabled, v -> config.storagePreviewEnabled = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Preview needs Shift", config.storagePreviewHoldShift, v -> config.storagePreviewHoldShift = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Themed GUIs", config.themedGuisEnabled, v -> config.themedGuisEnabled = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Themed chat", config.themedChatEnabled, v -> config.themedChatEnabled = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Compact stash chat", config.stashChatCompact, v -> config.stashChatCompact = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Cleaner NPC chat", config.npcChatClean, v -> config.npcChatClean = v);
				toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Open animation", config.loadoutsOpenAnim, v -> config.loadoutsOpenAnim = v);
				float cursorY = sectionLabel(graphics, font, right, top, "Cursor");
				float cursorH = cardHeight(3);
				y = featureCard(graphics, font, right, cursorY, col, cursorH, "No cursor reset");
				drawCursorReset(graphics, font, rx, y, iw, mouseX, mouseY);
				y = sectionLabel(graphics, font, right, cursorY + cursorH + 8, "Experiments");
				float expCardTop = y;
				float expH = cardHeight(config.autoExperimentsEnabled ? Feature.AUTO_EXPERIMENTS.rows() : 0);
				y = featureCard(graphics, font, right, expCardTop, col, expH, "Auto experiments", config.autoExperimentsEnabled, v -> config.autoExperimentsEnabled = v, mouseX, mouseY);
				if (config.autoExperimentsEnabled) {
					drawFeatureFields(graphics, font, mouseX, mouseY, rx, y, iw, Feature.AUTO_EXPERIMENTS);
				}
			}
			case KEYS -> {
				float y = sectionLabel(graphics, font, left, top, "Binds");
				float bindsTop = y;
				y = featureCard(graphics, font, left, y, col, cardHeight(9), "Keybinds");
				drawMenuKeybinds(graphics, font, ix, y, iw, mouseX, mouseY);
				y = featureCard(graphics, font, left, bindsTop + cardHeight(9) + 8, col, cardHeight(3), "Freecam & world editor", null, null, mouseX, mouseY, "Open editor", () -> {
					minecraft.gui.setScreen(null);
					dev.stray.client.EditionGate.openEditor();
				});
				y = bindRow(graphics, font, ix, y, iw, mouseX, mouseY, "Freecam", 16, OdinClicks.parseKey(config.freecamKey));
				y = bindRow(graphics, font, ix, y, iw, mouseX, mouseY, "World editor", 17, OdinClicks.parseKey(config.editorKey));
				GuiDraw.menu(graphics, font, "/stray freecam  ·  /stray editor", ix, GuiDraw.middle(y, ROW), fade());
				float chatY = sectionLabel(graphics, font, right, top, "Chat");
				float commandsH = cardHeight(5);
				y = featureCard(graphics, font, right, chatY, col, commandsH, "Commands");
				GuiDraw.menu(graphics, font, "/loadouts  /ld", rx, y + 2, ink());
				GuiDraw.menu(graphics, font, "/wardrobe  /wd", rx, y + 16, ink());
				GuiDraw.menu(graphics, font, "/pv  /profile", rx, y + 30, ink());
				GuiDraw.menu(graphics, font, "/autoclicker add left", rx, y + 44, ink());
				GuiDraw.menu(graphics, font, dev.stray.client.EditionGate.slotHint() + " equips and closes", rx, y + 58, fade());
				float shortcutsY = chatY + commandsH + 8;
				float shortcutsH = cardHeight(1);
				y = featureCard(
					graphics,
					font,
					right,
					shortcutsY,
					col,
					shortcutsH,
					"Shortcuts",
					null,
					null,
					mouseX,
					mouseY,
					"Edit",
					() -> minecraft.gui.setScreen(new CommandShortcutScreen(this))
				);
				{
					toggle(
						graphics,
						font,
						rx,
						y,
						iw,
						mouseX,
						mouseY,
						"Pass arguments",
						config.commandShortcutsPassArgs,
						v -> config.commandShortcutsPassArgs = v
					);
				}
				float keysY = shortcutsY + shortcutsH + 8;
				int keyCount = config.commandKeys == null ? 0 : config.commandKeys.size();
				y = featureCard(
					graphics,
					font,
					right,
					keysY,
					col,
					cardHeight(1),
					"Command keys",
					null,
					null,
					mouseX,
					mouseY,
					"Edit",
					() -> minecraft.gui.setScreen(new CommandKeysScreen(this))
				);
				{
					GuiDraw.menu(graphics, font, keyCount == 0 ? "No keys yet: Edit to add one" : keyCount + (keyCount == 1 ? " key" : " keys") + " set", rx, GuiDraw.middle(y, ROW), fade());
				}
			}
			case STATUS -> {
				float y = sectionLabel(graphics, font, left, top, "Server");
				y = featureCard(graphics, font, left, y, col, cardHeight(5), "Location");
				y = readout(graphics, font, ix, y, iw, "Hypixel", SkyblockLocation.onHypixel);
				y = readout(graphics, font, ix, y, iw, "Skyblock", SkyblockLocation.inSkyblock);
				y = readout(graphics, font, ix, y, iw, "The End", SkyblockLocation.inTheEnd);
		y = statRow(graphics, font, ix, y, iw, "Lobby", StrayLive.roomId());
				String area = SkyblockLocation.area.isEmpty() ? "Unknown" : SkyblockLocation.area;
				GuiDraw.menu(graphics, font, clip(font, area, (int) iw - 4), ix, GuiDraw.middle(y, ROW), fade());
				y = sectionLabel(graphics, font, right, top, "Client");
				y = featureCard(graphics, font, right, y, col, cardHeight(2), "Performance");
				y = statRow(graphics, font, rx, y, iw, "FPS", HudStats.fps() + "");
				statRow(graphics, font, rx, y, iw, "Ping", HudStats.pingLabel());
			}
			case MINING -> {
				float y = sectionLabel(graphics, font, left, top, "Dwarven mines");
				y = controlCard(graphics, font, left, y, col, mouseX, mouseY, "Mining HUD", config.miningHudEnabled, v -> config.miningHudEnabled = v, Feature.MINING);
				controlCard(graphics, font, left, y, col, mouseX, mouseY, "Commission ESP", config.titaniumEsp, v -> config.titaniumEsp = v, Feature.TITANIUM);
				drawMiningLive(graphics, font, right, top, col, rx, iw);
			}
			case HOLLOWS -> {
				float y = sectionLabel(graphics, font, left, top, "Crystal Hollows");
				y = toggleCard(graphics, font, left, y, col, mouseX, mouseY, "Scatha timer", config.scathaHudEnabled, v -> config.scathaHudEnabled = v);
				y = controlCard(graphics, font, left, y, col, mouseX, mouseY, "CH waypoints", config.crystalHollowsWaypoints, v -> config.crystalHollowsWaypoints = v, Feature.CRYSTAL, "Dump", CrystalHollows::dumpChat);
				y = controlCard(graphics, font, left, y, col, mouseX, mouseY, "CH map", config.crystalHollowsMap, v -> config.crystalHollowsMap = v, Feature.CH_MAP);
				y = controlCard(graphics, font, left, y, col, mouseX, mouseY, "Powder Mining", config.powderMiningEnabled, v -> config.powderMiningEnabled = v, Feature.CHEST);
				y = sectionLabel(graphics, font, right, top, "Mines of Divan");
				y = controlCard(graphics, font, right, y, col, mouseX, mouseY, "Metal detector", config.metalDetectorSolver, v -> config.metalDetectorSolver = v, Feature.METAL);
				y = sectionLabel(graphics, font, right, y, "Nucleus");
				y = featureCard(graphics, font, right, y, col, cardHeight(Feature.NUCLEUS.rows()), "Alerts");
				drawFeatureFields(graphics, font, mouseX, mouseY, rx, y, iw, Feature.NUCLEUS);
			}
			case FARMING -> {
				float y = sectionLabel(graphics, font, left, top, "Overlays");
				y = controlCard(graphics, font, left, y, col, mouseX, mouseY, "Yaw / Pitch", config.farmingYawPitch, v -> config.farmingYawPitch = v, Feature.FARMING);
				toggleCard(graphics, font, left, y, col, mouseX, mouseY, "Composter overlay", config.composterHudEnabled, v -> config.composterHudEnabled = v);
				drawFarmingContest(graphics, font, right, top, col, rx, iw);
			}
			case GARDEN -> {
				float y = sectionLabel(graphics, font, left, top, "Plots");
				y = controlCard(graphics, font, left, y, col, mouseX, mouseY, "Garden plots", config.gardenPlotsWidget, v -> config.gardenPlotsWidget = v, Feature.PLOTS);
				y = sectionLabel(graphics, font, left, y, "Overlays");
				y = toggleCard(graphics, font, left, y, col, mouseX, mouseY, "Crop fever", config.cropFeverHudEnabled, v -> config.cropFeverHudEnabled = v);
				y = sectionLabel(graphics, font, right, top, "Pests");
				y = controlCard(graphics, font, right, y, col, mouseX, mouseY, "Pest ESP", config.pestEspEnabled, v -> config.pestEspEnabled = v, Feature.PEST);
				y = controlCard(graphics, font, right, y, col, mouseX, mouseY, "Pest cooldown", config.pestCooldownHudEnabled, v -> config.pestCooldownHudEnabled = v, Feature.PEST_COOLDOWN);
				y = sectionLabel(graphics, font, right, y, "Hunting");
				toggleCard(graphics, font, right, y, col, mouseX, mouseY, "Lasso", config.lassoDisplay, v -> config.lassoDisplay = v);
			}
			case GREENHOUSE -> {
				float y = sectionLabel(graphics, font, left, top, "Analyzer");
				float dnaH = cardHeight(config.autoDnaEnabled ? Feature.AUTO_DNA.rows() : 0);
				y = featureCard(graphics, font, left, y, col, dnaH, "Auto DNA", config.autoDnaEnabled, v -> config.autoDnaEnabled = v, mouseX, mouseY);
				if (config.autoDnaEnabled) {
					drawFeatureFields(graphics, font, mouseX, mouseY, ix, y, iw, Feature.AUTO_DNA);
				}
			}
			case PLAYER -> drawPlayerTab(graphics, font, mouseX, mouseY);
			case SETTINGS -> drawControlSettings(graphics, font, mouseX, mouseY, left, right, top, col, ix, rx, iw);
			default -> {
			}
		}
	}

	private float controlCard(
		GuiGraphicsExtractor graphics,
		Font font,
		float x,
		float y,
		float w,
		int mouseX,
		int mouseY,
		String title,
		boolean enabled,
		Consumer<Boolean> setter,
		Feature feature
	) {
		return controlCard(graphics, font, x, y, w, mouseX, mouseY, title, enabled, setter, feature, null, null);
	}

	private float controlCard(
		GuiGraphicsExtractor graphics,
		Font font,
		float x,
		float y,
		float w,
		int mouseX,
		int mouseY,
		String title,
		boolean enabled,
		Consumer<Boolean> setter,
		Feature feature,
		String action,
		Runnable onAction
	) {
		float h = cardHeight(enabled ? feature.rows() : 0);
		float iy = featureCard(graphics, font, x, y, w, h, title, enabled, setter, mouseX, mouseY, action, onAction);
		if (enabled) {
			drawFeatureFields(graphics, font, mouseX, mouseY, innerX(x), iy, innerW(w), feature);
		}
		return y + h + 8;
	}

	private float toggleCard(
		GuiGraphicsExtractor graphics,
		Font font,
		float x,
		float y,
		float w,
		int mouseX,
		int mouseY,
		String title,
		boolean enabled,
		Consumer<Boolean> setter
	) {
		float h = cardHeight(0);
		featureCard(graphics, font, x, y, w, h, title, enabled, setter, mouseX, mouseY);
		return y + h + 8;
	}

	private float sectionLabel(GuiGraphicsExtractor graphics, Font font, float x, float y, String title) {
		GuiDraw.small(graphics, font, title.toUpperCase(Locale.ROOT), x + 2, y + 1, ControlChrome.muted());
		GuiDraw.rounded(graphics, x + 2, y + 12, 14, 1.2f, 0.6f, Theme.withAlpha(Theme.ACCENT, 90));
		pageExtent = Math.max(pageExtent, y + 18);
		return y + 18;
	}

	private void drawControlSettings(
		GuiGraphicsExtractor graphics,
		Font font,
		int mouseX,
		int mouseY,
		float left,
		float right,
		float top,
		float col,
		float ix,
		float rx,
		float iw
	) {
		StrayConfig config = StrayConfig.get();
		float y = sectionLabel(graphics, font, left, top, "Window");
		y = featureCard(graphics, font, left, y, col, cardHeight(6), "Control");
		y = cycle(graphics, font, ix, y, iw, mouseX, mouseY, "Menu", () -> config.clickGui ? "Click GUI" : "Stray", () -> {
			config.clickGui = true;
			UnloadState.markDirty();
		});
		y = colorRow(graphics, font, ix, y, iw, mouseX, mouseY, "Glass", config.controlPaneRgb, PickerTarget.CONTROL);
		y = colorRow(graphics, font, ix, y, iw, mouseX, mouseY, "Pills", config.controlPillRgb, PickerTarget.PILL);
		y = slider(graphics, font, ix, y, iw, "Frost", Math.round(config.controlFrost * 100) + "%", config.controlFrost, v -> config.controlFrost = StrayConfig.clamp(v, 0f, 1f));
		y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Menu stars", config.menuStarfield, v -> config.menuStarfield = v);
		toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Animations", config.uiAnimations, v -> config.uiAnimations = v);

		float accentH = cardTop() + cardHead() + 14 + swatchBlockH(Theme.PRESETS.length, iw) + rowH() * 4 + cardPad();
		float lookY = sectionLabel(graphics, font, right, top, "Look");
		y = featureCard(graphics, font, right, lookY, col, accentH, "Accent");
		GuiDraw.small(graphics, font, "Preset", rx, y + 1, ControlChrome.muted());
		y = swatchRow(graphics, mouseX, mouseY, rx + 2, y + 12, iw - 2, Theme.PRESETS, true);
		y = colorRow(graphics, font, rx, y, iw, mouseX, mouseY, "Custom", config.themeAccentRgb, PickerTarget.THEME);
		y = slider(graphics, font, rx, y, iw, "HUD", Math.round(config.hudOpacity * 100) + "%", (config.hudOpacity - 0.20f) / 0.80f, v -> {
			config.hudOpacity = StrayConfig.clamp(0.20f + v * 0.80f, 0.20f, 1f);
			Theme.refresh();
		});
		y = toggle(graphics, font, rx, y, iw, mouseX, mouseY, "HUD stars", config.hudStarfield, v -> config.hudStarfield = v);
		toggle(graphics, font, rx, y, iw, mouseX, mouseY, "Accent outlines", config.accentOutlines, v -> {
			config.accentOutlines = v;
			Theme.refresh();
		});

		float scaleTop = lookY + accentH + 10;
		y = featureCard(graphics, font, right, scaleTop, col, cardHeight(1) + 18, "Scale");
		GuiDraw.small(graphics, font, "Menu", rx, y + 1, ControlChrome.muted());
		y += 12;
		y = chipRow(graphics, font, rx, y, iw, mouseX, mouseY, MenuScale.LABELS, MenuScale.index(), index -> {
			MenuScale.set(index);
		});
	}

	private void drawPageScrollbar(GuiGraphicsExtractor graphics) {
		if (tabScrollMax <= 1f || pageClipH < 24f) {
			return;
		}
		float radius = controlCenter() ? ControlChrome.WINDOW_R : Theme.WINDOW_RADIUS;
		float trackW = 3.2f;
		float rightInset = Math.max(8f, radius * 0.36f);
		float trackX = pageClipX + pageClipW - trackW - rightInset;
		float edgeInset = (pageClipX + pageClipW) - (trackX + trackW);
		float corner = cornerClearance(radius, edgeInset);
		float topPad = 8f;
		float botPad = Math.max(8f, corner + 3f);
		float trackY = pageClipY + topPad;
		float trackH = pageClipH - topPad - botPad;
		if (trackH < 16f) {
			return;
		}
		int track = controlCenter() ? ControlChrome.TRACK : Theme.TRACK;
		GuiDraw.rounded(graphics, trackX, trackY, trackW, trackH, 1.6f, track);
		float thumbH = Math.max(16f, trackH * pageClipH / (pageClipH + tabScrollMax));
		float thumbY = trackY + (tabScrollMax <= 0f ? 0f : tabScroll / tabScrollMax) * (trackH - thumbH);
		GuiDraw.rounded(graphics, trackX, thumbY, trackW, thumbH, 1.6f, Theme.ACCENT);
	}

	private static float cornerClearance(float radius, float edgeInset) {
		float r = Math.max(1f, radius);
		float inset = Mth.clamp(edgeInset, 0.5f, r);
		float inner = r - inset;
		return r - (float) Math.sqrt(Math.max(0f, r * r - inner * inner));
	}

	private boolean pageHover(double mx, double my, float x, float y, float w, float h) {
		if (!GuiDraw.hovered(mx, my, pageClipX, pageClipY, pageClipW, pageClipH)) {
			return false;
		}
		return GuiDraw.hovered(mx, my + tabScroll, x, y, w, h);
	}

	private boolean mobListLive() {
		return mobListH >= 2f && mobListW >= 2f && (tab == Tab.CATALOG || !controlCenter() && tab == Tab.ESP);
	}

	private boolean nametagListLive() {
		return nametagEspListH >= 2f && nametagEspListW >= 2f && (tab == Tab.PLAYERS || !controlCenter() && tab == Tab.ESP);
	}

	private float innerX(float cardX) {
		return cardX + cardPad();
	}

	private float innerW(float cardW) {
		return cardW - cardPad() * 2;
	}

	private float cardHeight(int rows) {
		return cardTop() + cardHead() + rows * rowH() + cardPad();
	}

	private float contentBottom() {
		return windowY + windowH - pad();
	}

	private float fitH(float y, float h) {
		return Math.min(h, Math.max(cardHeight(0), contentBottom() - y));
	}

	private int autoClickerFieldRows() {
		return StrayConfig.get().autoClickerTerminatorOnly ? 6 : 8;
	}

	private void drawNametagEspList(
		GuiGraphicsExtractor graphics,
		Font font,
		float x,
		float y,
		float w,
		float h,
		int mouseX,
		int mouseY,
		boolean scrollable
	) {
		List<String> labels = StrayConfig.get().nametagEspLabels();
		if (labels.isEmpty()) {
			GuiDraw.menu(graphics, font, "No nametag filters", x + 1, GuiDraw.middle(y, ROW), fade());
			GuiDraw.small(graphics, font, "/st esp <text>", x + 1, y + ROW + 1, fade());
			return;
		}
		float scroll = 0f;
		float maxScroll = Math.max(0f, labels.size() * ROW - h);
		if (scrollable) {
			nametagEspListX = x;
			nametagEspListY = y;
			nametagEspListW = w;
			nametagEspListH = h;
			nametagEspScroll = Mth.clamp(nametagEspScroll, 0f, maxScroll);
			scroll = nametagEspScroll;
		}
		boolean clipped = h < labels.size() * ROW && GuiDraw.scissor(graphics, x, y, w, h);
		int first = (int) (scroll / ROW);
		int last = Math.min(labels.size() - 1, first + (int) (h / ROW) + 1);
		for (int i = first; i <= last; i++) {
			String label = labels.get(i);
			float iy = y + i * ROW - scroll;
			boolean rowHover = GuiDraw.hovered(mouseX, mouseY, x, iy, w, ROW)
				&& GuiDraw.hovered(mouseX, mouseY, x, y, w, h);
			float xW = 12f;
			float xX = x + w - xW;
			boolean xHover = GuiDraw.hovered(mouseX, mouseY, xX, iy, xW, ROW)
				&& GuiDraw.hovered(mouseX, mouseY, x, y, w, h);
			if (rowHover && !xHover) {
				GuiDraw.rounded(graphics, x - 2, iy, w + 4, ROW, 5, 0x10FFFFFF);
			}
			if (xHover) {
				GuiDraw.rounded(graphics, xX - 1, iy + 1, xW + 2, ROW - 2, 4, Theme.withAlpha(Theme.WARN, 40));
			}
			GuiDraw.menu(graphics, font, clip(font, label, (int) (w - xW - 8)), x + 1, GuiDraw.middle(iy, ROW), ink());
			GuiDraw.menu(graphics, font, "x", xX + (xW - GuiDraw.menuWidth(font, "x")) * 0.5f, GuiDraw.middle(iy, ROW), xHover ? Theme.WARN : Theme.MUTED);
			float hitY = Math.max(iy, y);
			float hitB = Math.min(iy + ROW, y + h);
			if (hitB - hitY >= 3f) {
				hits.add(new Hit(xX, hitY, xW, hitB - hitY, () -> removeNametagEsp(label)));
			}
		}
		if (clipped) {
			GuiDraw.disableScissor(graphics);
		}
		if (scrollable && maxScroll > 1f) {
			float trackX = x + w + 3;
			float trackH = h;
			GuiDraw.rounded(graphics, trackX, y, 2.4f, trackH, 1.2f, Theme.TRACK);
			float thumbH = Math.max(14f, trackH * trackH / (trackH + maxScroll));
			float thumbY = y + (nametagEspScroll / maxScroll) * (trackH - thumbH);
			GuiDraw.rounded(graphics, trackX - 0.4f, thumbY, 3.2f, thumbH, 1.6f, Theme.ACCENT);
		}
	}

	private void removeNametagEsp(String label) {
		StrayConfig config = StrayConfig.get();
		if (!config.removeNametagEsp(label)) {
			return;
		}
		EspMobPrint.drop(label.toLowerCase(Locale.ROOT));
		config.save();
		UnloadState.markDirty();
	}

	private float featureCard(GuiGraphicsExtractor graphics, Font font, float x, float y, float w, float h, String title) {
		return featureCard(graphics, font, x, y, w, h, title, null, null, 0, 0, null, null);
	}

	private float featureCard(
		GuiGraphicsExtractor graphics,
		Font font,
		float x,
		float y,
		float w,
		float h,
		String title,
		Boolean value,
		Consumer<Boolean> setter,
		int mouseX,
		int mouseY
	) {
		return featureCard(graphics, font, x, y, w, h, title, value, setter, mouseX, mouseY, null, null);
	}

	private float featureCard(
		GuiGraphicsExtractor graphics,
		Font font,
		float x,
		float y,
		float w,
		float h,
		String title,
		Boolean value,
		Consumer<Boolean> setter,
		int mouseX,
		int mouseY,
		String action,
		Runnable onAction
	) {
		if (controlCenter()) {
			ControlChrome.card(graphics, x, y, w, h);
			pageExtent = Math.max(pageExtent, y + h);
			float headY = y + cardTop();
			GuiDraw.menu(graphics, font, title, x + cardPad(), GuiDraw.middle(headY, cardHead()), ControlChrome.cardText());
			float right = x + w - cardPad();
			if (setter != null && value != null) {
				float trackW = 28;
				float trackH = 16;
				float tx = right - trackW;
				float ty = headY + (cardHead() - trackH) * 0.5f;
				float t = anim("tog-card-" + title + "@" + Math.round(x) + ":" + Math.round(y), value ? 1f : 0f);
				ControlChrome.toggle(graphics, tx, ty, trackW, trackH, t);
				hits.add(new Hit(tx - 2, headY, trackW + 4, cardHead(), () -> {
					setter.accept(!value);
					UnloadState.markDirty();
				}));
				right = tx - 6;
			}
			if (action != null && onAction != null) {
				float aw = GuiDraw.menuWidth(font, action) + 10;
				float ah = 16;
				float ax = right - aw;
				float ay = headY + (cardHead() - ah) * 0.5f;
				boolean hover = GuiDraw.hovered(mouseX, mouseY, ax, ay, aw, ah);
				ControlChrome.search(graphics, ax, ay, aw, ah);
				GuiDraw.menu(graphics, font, action, ax + 5, GuiDraw.middle(ay, ah), hover ? Theme.ACCENT : ControlChrome.cardText());
				hits.add(new Hit(ax, headY, aw, cardHead(), onAction));
			}
			return headY + cardHead();
		}
		ClickLook.panel(graphics, x, y, w, h, Math.min(14f, h / 2f), Theme.CARD, Theme.LINE);
		pageExtent = Math.max(pageExtent, y + h);
		GuiDraw.small(graphics, font, title, x + CARD_PAD, y + 5, Theme.HEADER);
		GuiDraw.hline(graphics, x + CARD_PAD, y + 16, w - CARD_PAD * 2, Theme.LINE);
		return y + CARD_HEAD;
	}

	private float clickRow(
		GuiGraphicsExtractor graphics,
		Font font,
		float x,
		float y,
		float w,
		int mouseX,
		int mouseY,
		String label,
		Runnable click
	) {
		float row = rowH();
		boolean hovered = GuiDraw.hovered(mouseX, mouseY, x, y, w, row);
		if (hovered) {
			GuiDraw.rounded(graphics, x - 3, y, w + 6, row, 6, Anim.fade(0x08FFFFFF, 1f));
		}
		GuiDraw.menu(graphics, font, label, x + 1, GuiDraw.middle(y, row), hovered ? Theme.ACCENT : ink());
		hits.add(new Hit(x, y, w, row, click));
		return y + row;
	}

	private float alertLine(GuiGraphicsExtractor graphics, Font font, float x, float y, float w, int mouseX, int mouseY, String label, String value, int focusId) {
		float row = rowH();
		boolean focused = pestAlertFocus == focusId;
		String shown = value == null ? "" : value;
		String text = shown.isEmpty() ? label + caret(focused) : label + "  " + caretText(shown, focused);
		clickField(graphics, font, x, y, w, mouseX, mouseY, text, focused, shown.isEmpty() && !focused, () -> pestAlertFocus = focusId);
		if (!pestAlertLive) {
			pestAlertX = x;
			pestAlertY = y;
			pestAlertW = w;
			pestAlertH = row;
		} else {
			float bottom = Math.max(pestAlertY + pestAlertH, y + row);
			pestAlertX = Math.min(pestAlertX, x);
			pestAlertY = Math.min(pestAlertY, y);
			pestAlertW = Math.max(pestAlertW, w);
			pestAlertH = bottom - pestAlertY;
		}
		pestAlertLive = true;
		return y + row;
	}

	private static final int SWAP_AT_LENGTH = 12;

	/** Keeps digits, one colon and what a sum needs, and updates the parsed seconds. */
	private static void setSwapAt(String value) {
		StrayConfig config = StrayConfig.get();
		String current = value == null ? "" : value;
		StringBuilder kept = new StringBuilder();
		boolean colon = false;
		for (int i = 0; i < current.length() && kept.length() < SWAP_AT_LENGTH; i++) {
			char c = current.charAt(i);
			if (c == ':' && !colon) {
				colon = true;
				kept.append(c);
			} else if (c >= '0' && c <= '9' || "+-*/().xX".indexOf(c) >= 0) {
				kept.append(c);
			}
		}
		config.pestLoadoutAt = kept.toString();
		int parsed = StrayConfig.parsePestClock(config.pestLoadoutAt);
		if (parsed >= 0) {
			config.pestLoadoutAtSeconds = StrayConfig.clamp(parsed, 0, 600);
		}
	}

	private float toggle(GuiGraphicsExtractor graphics, Font font, float x, float y, float w, int mouseX, int mouseY, String label, boolean value, Consumer<Boolean> setter) {
		return toggle(graphics, font, x, y, w, mouseX, mouseY, label, value, setter, null);
	}

	private float toggle(GuiGraphicsExtractor graphics, Font font, float x, float y, float w, int mouseX, int mouseY, String label, boolean value, Consumer<Boolean> setter, Feature feature) {
		if (dev.stray.Edition.LEGIT && "Through walls".equals(label)) {
			// Stray Legit: ESP only draws what you could see anyway.
			return y;
		}
		float row = rowH();
		boolean hovered = GuiDraw.hovered(mouseX, mouseY, x, y, w, row);
		String animKey = rowAnimKey(label, x, y);
		float hover = anim("hov-" + animKey, hovered ? 1f : 0f);
		if (hover > 0.02f) {
			rowHover(graphics, x, y, w, row, hover);
		}
		float labelY = GuiDraw.middle(y, row);
		GuiDraw.menu(graphics, font, label, x + 1, labelY, ink());

		float t = SignatureMenu.drawing() ? SignatureLook.spring("tog-" + fieldScope + animKey, value) : anim("tog-" + animKey, value ? 1f : 0f);
		boolean clickList = StrayConfig.get().clickGui;
		float trackW = clickList ? 18 : controlCenter() ? 28 : 22;
		float trackH = clickList ? 10 : controlCenter() ? 16 : 11;
		float tx = x + w - trackW;
		float ty = y + (row - trackH) / 2f;
		boolean showCog = feature != null && !controlCenter();
		if (showCog) {
			float cogX = tx - COG_W - 2;
			boolean cogOn = featureOpen && featureId == feature;
			boolean cogHover = GuiDraw.hovered(mouseX, mouseY, cogX, y, COG_W, row);
			GuiDraw.icon(graphics, font, MenuFont.SETTINGS, cogX + 1, labelY, cogOn || cogHover ? Theme.ACCENT : fade());
			hits.add(new Hit(cogX, y, COG_W, ROW, () -> openFeature(feature)));
		}
		if (clickList) {
			clickToggle(graphics, tx, ty, trackW, trackH, t);
		} else if (controlCenter()) {
			ControlChrome.toggle(graphics, tx, ty, trackW, trackH, t);
		} else {
			int fill = t > 0.5f ? Theme.ACCENT : Theme.TRACK;
			GuiDraw.pill(graphics, tx, ty, trackW, trackH, fill);
			float knob = tx + 6 + t * (trackW - 12);
			GuiDraw.circle(graphics, knob, ty + trackH / 2f, 4.6f, t > 0.5f ? Theme.TEXT : Theme.OFF);
		}
		if (showCog) {
			hits.add(new Hit(x, y, tx - COG_W - 4 - x, row, () -> {
				setter.accept(!value);
				UnloadState.markDirty();
			}));
			hits.add(new Hit(tx, y, trackW, row, () -> {
				setter.accept(!value);
				UnloadState.markDirty();
			}));
		} else {
			hits.add(new Hit(x, y, w, row, () -> {
				setter.accept(!value);
				UnloadState.markDirty();
			}));
		}
		return y + row;
	}

	/** The faint wash behind a hovered settings row; the Stray menu's matches its own corners. */
	private static void rowHover(GuiGraphicsExtractor graphics, float x, float y, float w, float row, float hover) {
		if (SignatureMenu.drawing()) {
			GuiDraw.roundedFine(graphics, x - 4, y, w + 8, row, SignatureLook.CONTROL_R, Anim.fade(SignatureLook.RAISED, hover));
			return;
		}
		GuiDraw.rounded(graphics, x - 3, y, w + 6, row, 6, Anim.fade(0x08FFFFFF, hover));
	}

	private void clickToggle(GuiGraphicsExtractor graphics, float x, float y, float w, float h, float t) {
		if (SignatureMenu.drawing()) {
			SignatureLook.toggle(graphics, x, y, w, h, t);
			return;
		}

		SignatureLook.toggle(graphics, x, y, w, h, t);
	}

	private void openFeature(Feature feature) {
		if (featureOpen && featureId == feature) {
			featureOpen = false;
			return;
		}
		featureId = feature;
		featureOpen = true;
		bindListen = 0;
		settingsOpen = false;
		notesOpen = false;
		searchOpen = false;
		pickerTarget = null;
	}

	private void drawFeaturePanel(GuiGraphicsExtractor graphics, Font font, int mouseX, int mouseY) {
		Feature feature = featureId;
		if (feature == null) {
			return;
		}
		float h = feature.height();
		featureX = contentX() + contentW() - FEATURE_W;
		featureY = windowY + toolbarH() + 2;
		hits.add(new Hit(featureX, featureY, FEATURE_W, h, () -> {
		}));
		if (controlCenter()) {
			ControlChrome.sheet(graphics, featureX, featureY, FEATURE_W, h * Math.max(0.2f, featureT));
		} else {
			GuiDraw.sheet(graphics, featureX, featureY, FEATURE_W, h * Math.max(0.2f, featureT), 8, Anim.fade(Theme.SHEET, featureT), Anim.fade(Theme.ACCENT, featureT));
		}
		if (featureT < 0.85f) {
			return;
		}
		GuiDraw.menu(graphics, font, feature.title, featureX + 8, featureY + 6, Theme.HEADER);
		drawFeatureFields(graphics, font, mouseX, mouseY, featureX + 8, featureY + 20, FEATURE_W - 16, feature);
	}

	private String accentPresetLabel() {
		int current = StrayConfig.get().themeAccentRgb & 0xFFFFFF;
		for (Theme.Swatch swatch : Theme.PRESETS) {
			if (swatch.rgb() == current) {
				return swatch.name();
			}
		}
		return "Custom";
	}

	private void cycleAccentPreset() {
		int current = StrayConfig.get().themeAccentRgb & 0xFFFFFF;
		Theme.Swatch[] presets = Theme.PRESETS;
		int index = -1;
		for (int i = 0; i < presets.length; i++) {
			if (presets[i].rgb() == current) {
				index = i;
				break;
			}
		}
		Theme.applyPreset(presets[(index + 1) % presets.length]);
	}

	private String panePresetLabel() {
		int current = StrayConfig.get().themePaneRgb & 0xFFFFFF;
		for (Theme.Swatch swatch : Theme.PANE_PRESETS) {
			if (swatch.rgb() == current) {
				return swatch.name();
			}
		}
		return "Custom";
	}

	private void cyclePanePreset() {
		int current = StrayConfig.get().themePaneRgb & 0xFFFFFF;
		Theme.Swatch[] presets = Theme.PANE_PRESETS;
		int index = -1;
		for (int i = 0; i < presets.length; i++) {
			if (presets[i].rgb() == current) {
				index = i;
				break;
			}
		}
		Theme.applyPanePreset(presets[(index + 1) % presets.length]);
	}

	private void drawNickFields(GuiGraphicsExtractor graphics, Font font, int mouseX, int mouseY, float x, float y, float w) {
		StrayConfig config = StrayConfig.get();
		String raw = config.nick == null ? "" : config.nick;
		String shown = raw.isEmpty() && !nickFocused ? "Nick" : caretText(raw, nickFocused);
		y = clickField(graphics, font, x, y, w, mouseX, mouseY, shown, nickFocused, raw.isEmpty() && !nickFocused, () -> {
			nickFocused = true;
			stealFocused = false;
			capeFocused = false;
		});
		nickFieldX = x;
		nickFieldY = y - rowH();
		nickFieldW = w;
		if (!stealFocused) {
			stealDraft = NickSteal.target();
		}
		String stealShown = stealDraft.isEmpty() && !stealFocused ? "Steal name" : caretText(stealDraft, stealFocused);
		y = clickField(graphics, font, x, y, w, mouseX, mouseY, stealShown, stealFocused, stealDraft.isEmpty() && !stealFocused, () -> {
			stealFocused = true;
			nickFocused = false;
			capeFocused = false;
		});
		stealFieldX = x;
		stealFieldY = y - rowH();
		stealFieldW = w;
		if (NickSteal.status() != NickSteal.Status.OFF) {
			y = clickButton(graphics, font, x, y, w, mouseX, mouseY, "Stop stealing", () -> {
				stealDraft = "";
				NickSteal.stop();
			});
		}
		// Works on its own, with or without a nick of your own.
		toggle(graphics, font, x, y, w, mouseX, mouseY, "Hide other names", config.hideOtherNames, v -> config.hideOtherNames = v);
	}

	private void drawCapeFields(GuiGraphicsExtractor graphics, Font font, int mouseX, int mouseY, float x, float y, float w) {
		if (!ShopCape.allowed()) {
			clickButton(graphics, font, x, y, w, mouseX, mouseY, ShopCape.lockLabel(), () -> {
			});
			return;
		}
		if (!capeFocused) {
			StrayConfig config = StrayConfig.get();
			if (config.capeUrl != null && !config.capeUrl.isBlank()) {
				capeUrlDraft = config.capeUrl;
			} else if (config.capePath != null && !config.capePath.isBlank()) {
				capeUrlDraft = config.capePath;
			} else if (CustomCape.status() == CustomCape.Status.EMPTY) {
				capeUrlDraft = "";
			}
		}
		String shown = capeUrlDraft.isEmpty() && !capeFocused ? "https://...png" : caretText(capeUrlDraft, capeFocused);
		y = clickField(graphics, font, x, y, w, mouseX, mouseY, shown, capeFocused, capeUrlDraft.isEmpty() && !capeFocused, () -> {
			capeFocused = true;
			nickFocused = false;
			stealFocused = false;
		});
		capeFieldX = x;
		capeFieldY = y - rowH();
		capeFieldW = w;
		y = clickButton(graphics, font, x, y, w, mouseX, mouseY, CustomCape.picking() ? "Selecting..." : "Local file", CustomCape::pickLocal);
		y = clickButton(graphics, font, x, y, w, mouseX, mouseY, CustomCape.picking() ? "Selecting..." : "Create cape", CustomCape::pickCreate);
		y = clickButton(graphics, font, x, y, w, mouseX, mouseY, "Remove cape", () -> {
			capeUrlDraft = "";
			CustomCape.clear();
		});
		clickButton(graphics, font, x, y, w, mouseX, mouseY, ShopCape.refreshLabel(), ShopCape::refreshAll);
	}

	// ------------------------------------------------------------------ auto / fast leap

	/** Which leap name field is being typed in ("auto:p1"), or the preset field ("preset"). */
	private String leapFocus;

	/** Rows of the Auto Leap / Fast Leap panel; sub-options only show when their parent is on. */
	static int leapRows(boolean auto) {
		if (!dev.stray.Edition.LEGIT) {
			StrayConfig config = StrayConfig.get();
			int rows = 9 + (config.leapClassProfiles ? 1 : 0);
			for (dev.stray.client.dungeon.autoleap.AutoLeap.Target target : dev.stray.client.dungeon.autoleap.AutoLeap.targets()) {
				if (auto ? !target.auto() : !target.fast()) {
					continue;
				}
				if (dev.stray.client.dungeon.autoleap.AutoLeap.isSection(target.id())) {
					continue;
				}
				rows++;
				if ("door".equals(target.id()) && dev.stray.client.dungeon.autoleap.AutoLeap.config("door", auto).on) {
					rows++;
				}
				if ("i4".equals(target.id())) {
					rows++;
				}
			}
			boolean p3 = auto ? config.autoLeapP3 : config.fastLeapP3;
			rows += 1 + (p3 ? 4 + (auto ? 1 + 4 : 0) : 0);
			return rows + 3;
		}
		return 1;
	}

	private void drawLeapPanel(GuiGraphicsExtractor graphics, Font font, float ix, float y, float iw, int mouseX, int mouseY, boolean auto) {
		if (!dev.stray.Edition.LEGIT) {
			StrayConfig config = StrayConfig.get();
			// Class profiles: these settings are kept per class you play and swap with it.
			y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Per-class profiles", config.leapClassProfiles, v -> config.leapClassProfiles = v);
			if (config.leapClassProfiles) {
				y = cycle(graphics, font, ix + 8, y, iw - 8, mouseX, mouseY, "Editing profile", () -> {
					dev.stray.client.dungeon.DungeonParty.DungeonClass active = dev.stray.client.dungeon.autoleap.AutoLeap.activeClassProfile();
					return active == null ? "None yet" : active.label;
				}, () -> {
					leapFocus = null;
					dev.stray.client.dungeon.autoleap.AutoLeap.cycleClassProfile();
				});
			}
			y = cycle(graphics, font, ix, y, iw, mouseX, mouseY, "Leap to", () -> config.leapMode == 1 ? "Player name" : "Class", () -> {
				config.leapMode = config.leapMode == 1 ? 0 : 1;
				leapFocus = null;
			});
			y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Swap back", config.leapSwapBack, v -> config.leapSwapBack = v);
			y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Double leaps", config.leapDouble, v -> config.leapDouble = v);
			y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Show leap menu", config.leapShowMenu, v -> config.leapShowMenu = v);
			y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Swing (client side)", config.leapSwing, v -> config.leapSwing = v);
			y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Notifications", config.leapNotifications, v -> config.leapNotifications = v);
			y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Hide chat message", config.leapHideChat, v -> config.leapHideChat = v);
			y = slider(graphics, font, ix, y, iw, "Wait in menu", config.leapMenuWait + (config.leapMenuWait == 1 ? " tick" : " ticks"), config.leapMenuWait / 20f,
				v -> config.leapMenuWait = snapInt(v * 20f, 0, 20, 1));
			for (dev.stray.client.dungeon.autoleap.AutoLeap.Target target : dev.stray.client.dungeon.autoleap.AutoLeap.targets()) {
				if (auto ? !target.auto() : !target.fast()) {
					continue;
				}
				if (dev.stray.client.dungeon.autoleap.AutoLeap.isSection(target.id())) {
					continue;
				}
				if ("door".equals(target.id())) {
					dev.stray.client.config.LeapTargetConfig door = dev.stray.client.dungeon.autoleap.AutoLeap.config("door", auto);
					y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Door opener", door.on, v -> door.on = v);
					if (door.on) {
						y = toggle(graphics, font, ix + 8, y, iw - 8, mouseX, mouseY, "Stop after Blood opens",
							auto ? config.autoLeapDoorAfterBlood : config.fastLeapDoorAfterBlood,
							v -> {
								if (auto) {
									config.autoLeapDoorAfterBlood = v;
								} else {
									config.fastLeapDoorAfterBlood = v;
								}
							});
					}
					continue;
				}
				y = leapTargetRow(graphics, font, ix, y, iw, mouseX, mouseY, target.label(), target.id(), auto);
				if ("i4".equals(target.id())) {
					y = toggle(graphics, font, ix + 8, y, iw - 8, mouseX, mouseY, "Leap Melody player",
						auto ? config.autoLeapMelody : config.fastLeapMelody,
						v -> {
							if (auto) {
								config.autoLeapMelody = v;
							} else {
								config.fastLeapMelody = v;
							}
						});
				}
			}
			boolean p3 = auto ? config.autoLeapP3 : config.fastLeapP3;
			y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, auto ? "P3 sections" : "P3 section", p3, v -> {
				if (auto) {
					config.autoLeapP3 = v;
				} else {
					config.fastLeapP3 = v;
				}
			});
			if (p3) {
				if (auto) {
					y = toggle(graphics, font, ix + 8, y, iw - 8, mouseX, mouseY, "Wait for the gate", config.autoLeapOnlyGate, v -> config.autoLeapOnlyGate = v);
				}
				for (int s = 1; s <= 4; s++) {
					y = leapTargetRow(graphics, font, ix + 8, y, iw - 8, mouseX, mouseY, "Section " + s, "s" + s, auto);
					if (auto) {
						dev.stray.client.config.LeapTargetConfig target = dev.stray.client.dungeon.autoleap.AutoLeap.config("s" + s, true);
						y = cycle(graphics, font, ix + 16, y, iw - 16, mouseX, mouseY, "Wait for position", () -> {
							String area = target.waitArea == null ? "" : target.waitArea;
							return area.isBlank() ? "Off" : area;
						}, () -> {
							java.util.List<String> names = dev.stray.client.dungeon.PositionAlerts.areaNames();
							String now = target.waitArea == null ? "" : target.waitArea;
							int at = -1;
							for (int i = 0; i < names.size(); i++) {
								if (names.get(i).equalsIgnoreCase(now)) {
									at = i;
								}
							}
							target.waitArea = at + 1 < names.size() ? names.get(at + 1) : "";
						});
					}
				}
			}
			y = leapField(graphics, font, ix, y, iw, mouseX, mouseY, "Preset", "preset",
				() -> config.leapPresetName == null ? "" : config.leapPresetName, v -> config.leapPresetName = v, "name");
			y = clickButton(graphics, font, ix, y, iw, mouseX, mouseY, "Save preset",
				() -> dev.stray.client.dungeon.autoleap.AutoLeap.savePreset(config.leapPresetName));
			clickButton(graphics, font, ix, y, iw, mouseX, mouseY, "Load preset",
				() -> dev.stray.client.dungeon.autoleap.AutoLeap.loadPreset(config.leapPresetName));
		}
	}

	/** One target: a class to cycle through, or a player name to type, by the leap mode. */
	private float leapTargetRow(GuiGraphicsExtractor graphics, Font font, float x, float y, float w, int mouseX, int mouseY, String label, String id, boolean auto) {
		if (!dev.stray.Edition.LEGIT) {
			StrayConfig config = StrayConfig.get();
			dev.stray.client.config.LeapTargetConfig target = dev.stray.client.dungeon.autoleap.AutoLeap.config(id, auto);
			if (config.leapMode == 1) {
				return leapField(graphics, font, x, y, w, mouseX, mouseY, label, (auto ? "auto:" : "fast:") + id,
					() -> target.name == null ? "" : target.name, v -> target.name = v, "off");
			}
			// Read live: uid? steps through the classes to list them in its dropdown.
			return cycle(graphics, font, x, y, w, mouseX, mouseY, label, () -> {
				dev.stray.client.dungeon.DungeonParty.DungeonClass clazz = dev.stray.client.dungeon.autoleap.AutoLeap.classAt(target.clazz);
				return clazz == null ? "Off" : clazz.label;
			}, () -> {
				int next = target.clazz + 1;
				target.clazz = next >= dev.stray.client.dungeon.autoleap.AutoLeap.CLASSES.length ? -1 : next;
			});
		}
		return y;
	}

	/** Label on the left, a small text field on the right. */
	private float leapField(GuiGraphicsExtractor graphics, Font font, float x, float y, float w, int mouseX, int mouseY,
		String label, String key, java.util.function.Supplier<String> get, java.util.function.Consumer<String> set, String placeholder) {
		float row = rowH();
		boolean focused = key.equals(leapFocus);
		float labelY = GuiDraw.middle(y, row);
		GuiDraw.menu(graphics, font, label, x + 1, labelY, ink());
		float fw = Math.min(110f, w * 0.55f);
		float fx = x + w - fw;
		boolean hover = GuiDraw.hovered(mouseX, mouseY, fx, y, fw, row);
		ClickLook.panel(graphics, fx, y + 1, fw, row - 2, 4, focused || hover ? Theme.CARD_HOVER : Theme.CARD, focused ? Theme.ACCENT : Theme.LINE);
		String value = get.get();
		boolean empty = value.isEmpty() && !focused;
		String shown = empty ? placeholder : caretText(value, focused);
		GuiDraw.menu(graphics, font, clip(font, shown, (int) fw - 8), fx + 4, labelY, empty ? fade() : ink());
		hits.add(new Hit(fx, y, fw, row, () -> {
			leapFocus = key;
			leapFieldRef = new TextKeys.Field("leap-" + key, get, set, 16);
		}));
		return y + row;
	}

	private TextKeys.Field leapFieldRef;

	private float clickField(
		GuiGraphicsExtractor graphics,
		Font font,
		float x,
		float y,
		float w,
		int mouseX,
		int mouseY,
		String shown,
		boolean focused,
		boolean placeholder,
		Runnable focus
	) {
		float row = rowH();
		boolean hover = GuiDraw.hovered(mouseX, mouseY, x, y, w, row);
		ClickLook.panel(graphics, x, y + 1, w, row - 2, 4, focused || hover ? Theme.CARD_HOVER : Theme.CARD, focused ? Theme.ACCENT : Theme.LINE);
		markIf(focused, graphics, x, y + 1, w, row - 2);
		GuiDraw.menu(graphics, font, clip(font, shown, (int) w - 8), x + 4, GuiDraw.middle(y, row), placeholder ? fade() : ink());
		hits.add(new Hit(x, y, w, row, focus));
		return y + row;
	}

	/** A Stray chat line for the buttons that act in the world (Monochrome, Waypoints). */
	private static void monoMessage(String text) {
		net.minecraft.client.player.LocalPlayer player = net.minecraft.client.Minecraft.getInstance().player;
		if (player != null) {
			player.sendSystemMessage(Chat.line("§f" + text));
		}
	}

	private float clickButton(GuiGraphicsExtractor graphics, Font font, float x, float y, float w, int mouseX, int mouseY, String label, Runnable action) {
		float row = rowH();
		boolean hover = GuiDraw.hovered(mouseX, mouseY, x, y, w, row);
		ClickLook.panel(graphics, x, y + 1, w, row - 2, 4, hover ? Theme.CARD_HOVER : Theme.CARD, Theme.LINE);
		GuiDraw.menu(graphics, font, clip(font, label, (int) w - 8), x + 4, GuiDraw.middle(y, row), ink());
		hits.add(new Hit(x, y, w, row, action));
		return y + row;
	}

	/** Position alerts: the block you're standing in, as "x y z" (unchanged when not in a world). */
	private static String myPosition(String current) {
		net.minecraft.client.player.LocalPlayer player = net.minecraft.client.Minecraft.getInstance().player;
		if (player == null) {
			return current;
		}
		net.minecraft.core.BlockPos pos = player.blockPosition();
		return pos.getX() + " " + pos.getY() + " " + pos.getZ();
	}

	private void drawSlayerFields(GuiGraphicsExtractor graphics, Font font, int mouseX, int mouseY, float ix, float y, float iw, Feature feature) {
		dev.stray.client.config.SlayerSettings s = StrayConfig.get().slayer;
		switch (feature) {
			case SLAYER_HUD -> {
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Quest progress", s.hudProgress, v -> s.hudProgress = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Boss health", s.hudBoss, v -> s.hudBoss = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Boss phase", s.hudPhase, v -> s.hudPhase = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Fight timer", s.hudTimer, v -> s.hudTimer = v);
				toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Only in slayer area", s.hudAreaOnly, v -> s.hudAreaOnly = v);
			}
			case SLAYER_PROFIT -> {
				y = chipRow(graphics, font, ix, y, iw, mouseX, mouseY, new String[]{"Total", "Session"}, s.profitSession ? 1 : 0, i -> s.profitSession = i == 1);
				y = slider(graphics, font, ix, y, iw, "Item rows", String.valueOf(s.profitRows), (s.profitRows - 1) / 19f, v -> s.profitRows = snapInt(1 + v * 19f, 1, 20, 1));
				y = slider(graphics, font, ix, y, iw, "Hide below", s.profitMinPrice <= 0 ? "Off" : coinsLabel(s.profitMinPrice), s.profitMinPrice / 1_000_000f, v -> s.profitMinPrice = snapInt(v * 1_000_000f, 0, 1_000_000, 10_000));
				y = clickRow(graphics, font, ix, y, iw, mouseX, mouseY, "Reset session", () -> dev.stray.client.slayer.SlayerProfit.reset(false));
				clickRow(graphics, font, ix, y, iw, mouseX, mouseY, "Reset total (this boss)", () -> dev.stray.client.slayer.SlayerProfit.reset(true));
			}
			case SLAYER_RNG -> {
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Hide RNG chat", s.rngHideChat, v -> s.rngHideChat = v);
				toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Warn no item", s.rngWarnEmpty, v -> s.rngWarnEmpty = v);
			}
			case SLAYER_KILLS -> {
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Mob level", s.killsLevel, v -> s.killsLevel = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Mob health", s.killsHealth, v -> s.killsHealth = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "XP per kill", s.killsXp, v -> s.killsXp = v);
				toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Mark overkill", s.killsOverkill, v -> s.killsOverkill = v);
			}
			case SLAYER_LEVEL -> {
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Mayor bonus", s.levelMayor, v -> s.levelMayor = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Time to next level", s.levelTime, v -> s.levelTime = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "XP per boss popup", s.levelGain, v -> s.levelGain = v);
				toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Only in slayer area", s.levelAreaOnly, v -> s.levelAreaOnly = v);
			}
			case SLAYER_ALERTS -> {
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Boss spawn soon", s.spawnSoon, v -> s.spawnSoon = v);
				y = slider(graphics, font, ix, y, iw, "Spawn soon at", s.spawnSoonPercent + "%", (s.spawnSoonPercent - 50) / 49f, v -> s.spawnSoonPercent = snapInt(50 + v * 49f, 50, 99, 1));
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Repeat soon alert", s.spawnSoonRepeat, v -> s.spawnSoonRepeat = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Quest warning", s.questWarning, v -> s.questWarning = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Warning title", s.questWarningTitle, v -> s.questWarningTitle = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Cocoon title", s.cocoonTitle, v -> s.cocoonTitle = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Cocoon sound", s.cocoonSound, v -> s.cocoonSound = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Gummy bear warning", s.gummyWarning, v -> s.gummyWarning = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Time to kill", s.timeToKill, v -> s.timeToKill = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Personal best", s.timePb, v -> s.timePb = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Quest time", s.questTime, v -> s.questTime = v);
				toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Compact messages", s.timeCompact, v -> s.timeCompact = v);
			}
			case SLAYER_ESP -> {
				y = chipRow(graphics, font, ix, y, iw, mouseX, mouseY, new String[]{"Outline", "Box", "Both"}, Math.max(0, Math.min(2, s.espStyle)), i -> s.espStyle = i);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Outline fill", s.outlineFill, v -> s.outlineFill = v);
				int fillLevel = dev.stray.client.slayer.SlayerWorld.fillLevel(s.fillOpacity);
				y = slider(graphics, font, ix, y, iw, "Fill opacity", (20 + 15 * fillLevel) + "%", fillLevel / 3f, v -> s.fillOpacity = 0.2f + 0.15f * Math.round(v * 3f));
				y = slider(graphics, font, ix, y, iw, "Box opacity", Math.round(s.boxOpacity * 100) + "%", (s.boxOpacity - 0.05f) / 0.85f, v -> s.boxOpacity = StrayConfig.clamp(0.05f + v * 0.85f, 0.05f, 0.9f));
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Boss glow", s.bossGlow, v -> s.bossGlow = v);
				y = slayerColor(graphics, font, ix, y, iw, mouseX, mouseY, "Boss color", "boss");
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Mini-boss glow", s.miniHighlight, v -> s.miniHighlight = v);
				y = slayerColor(graphics, font, ix, y, iw, mouseX, mouseY, "Mini-boss color", "mini");
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Mini-boss line", s.miniLine, v -> s.miniLine = v);
				y = slider(graphics, font, ix, y, iw, "Line width", String.valueOf(s.lineWidth), (s.lineWidth - 1) / 9f, v -> s.lineWidth = snapInt(1 + v * 9f, 1, 10, 1));
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Line to boss", s.bossLine, v -> s.bossLine = v);
				y = slayerColor(graphics, font, ix, y, iw, mouseX, mouseY, "Boss line color", "bossLine");
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Drops on ground", s.itemsOnGround, v -> s.itemsOnGround = v);
				y = slider(graphics, font, ix, y, iw, "Drop min price", coinsLabel(s.itemsMinPrice), s.itemsMinPrice / 1_000_000f, v -> s.itemsMinPrice = snapInt(v * 1_000_000f, 0, 1_000_000, 5_000));
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Egg sacs", s.eggSacs, v -> s.eggSacs = v);
				y = slayerColor(graphics, font, ix, y, iw, mouseX, mouseY, "Egg sac color", "eggSac");
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Invincible Tarantula", s.invincible, v -> s.invincible = v);
				slayerColor(graphics, font, ix, y, iw, mouseX, mouseY, "Invincible color", "invincible");
			}
			case SLAYER_WOLF -> {
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Highlight boss", s.wolfHighlight, v -> s.wolfHighlight = v);
				y = slayerColor(graphics, font, ix, y, iw, mouseX, mouseY, "Highlight color", "wolf");
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Line to boss", s.wolfLine, v -> s.wolfLine = v);
				y = slayerColor(graphics, font, ix, y, iw, mouseX, mouseY, "Line color", "wolfLine");
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Bloodfrenzy display", s.frenzyDisplay, v -> s.frenzyDisplay = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Bloodfrenzy alert", s.frenzyAlert, v -> s.frenzyAlert = v);
				y = slider(graphics, font, ix, y, iw, "Alert at", s.frenzyAlertStacks + (s.frenzyAlertStacks == 1 ? " stack" : " stacks"), (s.frenzyAlertStacks - 1) / 19f, v -> s.frenzyAlertStacks = snapInt(1 + v * 19f, 1, 20, 1));
				toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Mute Wolf Repellent", s.muteRepellent, v -> s.muteRepellent = v);
			}
			case SLAYER_VOID -> {
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Beacon highlight", s.beaconHighlight, v -> s.beaconHighlight = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Beacon warning", s.beaconWarning, v -> s.beaconWarning = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Beacon line", s.beaconLine, v -> s.beaconLine = v);
				y = slayerColor(graphics, font, ix, y, iw, mouseX, mouseY, "Beacon color", "beacon");
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Nukekubi skulls", s.skulls, v -> s.skulls = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Line to skulls", s.skullLine, v -> s.skullLine = v);
				toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Hide particles", s.voidHideParticles, v -> s.voidHideParticles = v);
			}
			case SLAYER_INFERNO -> {
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Shield colors", s.shieldColors, v -> s.shieldColors = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Shield text", s.shieldText, v -> s.shieldText = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Dagger helper", s.daggers, v -> s.daggers = v);
				y = chipRow(graphics, font, ix, y, iw, mouseX, mouseY, new String[]{"Twilight first", "Firedust first"}, s.firstDagger, i -> s.firstDagger = i);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Mark boss shield", s.markShield, v -> s.markShield = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Hide dagger chat", s.hideDaggerChat, v -> s.hideDaggerChat = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Fire pits warning", s.firePits, v -> s.firePits = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Fire pillar timer", s.pillar, v -> s.pillar = v);
				toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Clear view", s.clearView, v -> s.clearView = v);
			}
			case SLAYER_VAMPIRE -> {
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Own boss", s.ownBoss, v -> s.ownBoss = v);
				y = slayerColor(graphics, font, ix, y, iw, mouseX, mouseY, "Own color", "own");
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Steak alert", s.ownSteakAlert, v -> s.ownSteakAlert = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Twinclaws title", s.ownTwinclaws, v -> s.ownTwinclaws = v);
				y = slider(graphics, font, ix, y, iw, "Twinclaws delay", s.twinclawsDelay + "ms", s.twinclawsDelay / 1000f, v -> s.twinclawsDelay = snapInt(v * 1000f, 0, 1000, 50));
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Others' bosses (hit)", s.othersBoss, v -> s.othersBoss = v);
				y = slayerColor(graphics, font, ix, y, iw, mouseX, mouseY, "Others color", "others");
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Co-op bosses", s.coopBoss, v -> s.coopBoss = v);
				y = slayerColor(graphics, font, ix, y, iw, mouseX, mouseY, "Co-op color", "coop");
				y = alertLine(graphics, font, ix, y, iw, mouseX, mouseY, "Co-op names", s.coopMembers, 4);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Steak color", s.steakColor, v -> s.steakColor = v);
				y = slayerColor(graphics, font, ix, y, iw, mouseX, mouseY, "Steak highlight", "steak");
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Line to boss", s.bloodLine, v -> s.bloodLine = v);
				y = slayerColor(graphics, font, ix, y, iw, mouseX, mouseY, "Line color", "bloodLine");
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Blood ichors", s.ichor, v -> s.ichor = v);
				y = slayerColor(graphics, font, ix, y, iw, mouseX, mouseY, "Ichor color", "ichor");
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Ichor lines", s.ichorLines, v -> s.ichorLines = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Killer springs", s.spring, v -> s.spring = v);
				y = slayerColor(graphics, font, ix, y, iw, mouseX, mouseY, "Spring color", "spring");
				toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Spring lines", s.springLines, v -> s.springLines = v);
			}
			case SLAYER_CLEANUP -> {
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Hide others' lasers", s.hideOthersLasers, v -> s.hideOthersLasers = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Hide others' heads", s.hideOthersSkulls, v -> s.hideOthersSkulls = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Hide mob names", s.hideMobNames, v -> s.hideMobNames = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Hide white spawn fx", s.hideSpawnWhite, v -> s.hideSpawnWhite = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Hide purple spawn fx", s.hideSpawnPurple, v -> s.hideSpawnPurple = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Hide slayer spawn fx", s.hideSpawnSpecific, v -> s.hideSpawnSpecific = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Hide magma cubes", s.hideIrrelevant, v -> s.hideIrrelevant = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Hide boss damage", s.hideDamageNear, v -> s.hideDamageNear = v);
				toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Block unspawnable", s.blockNotSpawnable, v -> s.blockNotSpawnable = v);
			}
			default -> {
			}
		}
	}

	private static String coinsLabel(long coins) {
		if (coins >= 1_000_000) {
			return String.format(Locale.ROOT, "%.1fM", coins / 1_000_000d);
		}
		if (coins >= 1_000) {
			return String.format(Locale.ROOT, "%.0fk", coins / 1_000d);
		}
		return String.valueOf(coins);
	}

	/** One part of the M4 Features module: its switch and, when it has any, its settings. */
	private record M4Part(String title, Feature feature, java.util.function.Supplier<Boolean> on, Consumer<Boolean> set) {
	}

	private static java.util.List<M4Part> m4Parts() {
		dev.stray.client.dungeon.m4.M4Config m4 = StrayConfig.get().m4;
		return java.util.List.of(
			new M4Part("Spirit Bear", Feature.M4_BEAR, () -> m4.spiritBear, v -> m4.spiritBear = v),
			new M4Part("Boss timer", null, () -> m4.timer, v -> m4.timer = v),
			new M4Part("Mob highlight", Feature.M4_HIGHLIGHT, () -> m4.highlight, v -> m4.highlight = v),
			new M4Part("Waypoints", Feature.M4_WAYPOINTS, () -> m4.waypoints, v -> m4.waypoints = v),
			new M4Part("Stun", Feature.M4_STUN, () -> m4.stun, v -> m4.stun = v),
			new M4Part("Overkill", Feature.M4_OVERKILL, () -> m4.overkill, v -> m4.overkill = v),
			new M4Part("Titles", Feature.M4_TITLES, () -> m4.titles, v -> m4.titles = v),
			new M4Part("Mob counter", Feature.M4_MOBS, () -> m4.mobCounter, v -> m4.mobCounter = v),
			new M4Part("Decoy", Feature.M4_DECOY, () -> m4.decoy, v -> m4.decoy = v),
			new M4Part("Tac", Feature.M4_TAC, () -> m4.tac, v -> m4.tac = v),
			new M4Part("Rabbits", Feature.M4_RABBITS, () -> m4.rabbits, v -> m4.rabbits = v),
			new M4Part("Trajectories", Feature.M4_TRAJ, () -> m4.trajectories, v -> m4.trajectories = v),
			new M4Part("Hide messages", Feature.M4_HIDE, () -> m4.hideMessages, v -> m4.hideMessages = v),
			new M4Part("Sounds", Feature.M4_SOUNDS, () -> m4.sounds, v -> m4.sounds = v),
			new M4Part("Render optimizer", Feature.M4_OPTIMIZER, () -> m4.renderOptimizer, v -> m4.renderOptimizer = v),
			new M4Part("Extra stats", Feature.M4_STATS, () -> m4.extraStats, v -> m4.extraStats = v)
		);
	}

	/** A switch per part, plus the settings of every part that is on. */
	private static int m4Rows() {
		int rows = 0;
		for (M4Part part : m4Parts()) {
			rows++;
			if (part.feature() != null && part.on().get()) {
				rows += part.feature().rows();
			}
		}
		return rows;
	}

	/** The setting names {@code feature}'s panel shows (filled while the menu search has text). */
	static List<String> settingLabels(Feature feature) {
		List<String> labels = feature == null ? null : SETTING_LABELS.get(feature);
		return labels == null ? List.of() : labels;
	}

	/**
	 * While searching: runs every module's settings panel once without drawing (clipped away,
	 * mouse far off, row text recorded instead of drawn) and keeps the label column's text.
	 * Refreshed every few seconds, since rows come and go with other settings.
	 */
	private void collectSettingLabels(GuiGraphicsExtractor graphics) {
		long now = System.currentTimeMillis();
		if (ClickGui.filterText().isBlank() || !SETTING_LABELS.isEmpty() && now - settingLabelsAt < 3000L) {
			return;
		}
		settingLabelsAt = now;
		int hitCount = hits.size();
		EntityKind kind = visualsKind;
		String scope = fieldScope;
		String dropdown = dropdownOpen;
		float labelX = 0f;
		graphics.enableScissor(-20, -20, -19, -19);
		try {
			dropdownOpen = null;
			collectedThisPass.clear();
			for (ClickGui.Mod mod : ClickGui.modules()) {
				collectLabels(graphics, mod.feature(), mod.kind(), labelX);
				// Plain modules have no parts (null), only groups do.
				if (mod.parts() != null) {
					for (ClickGui.Part part : mod.parts()) {
						collectLabels(graphics, part.feature(), part.kind(), labelX);
					}
				}
			}
		} finally {
			GuiDraw.recorder = null;
			graphics.disableScissor();
			visualsKind = kind;
			fieldScope = scope;
			dropdownOpen = dropdown;
			while (hits.size() > hitCount) {
				hits.remove(hits.size() - 1);
			}
		}
	}

	private void collectLabels(GuiGraphicsExtractor graphics, Feature feature, EntityKind kind, float labelX) {
		// A feature can belong to more than one module: once per pass.
		if (feature == null || !collectedThisPass.add(feature)) {
			return;
		}
		List<String> labels = new ArrayList<>();
		GuiDraw.recorder = (text, x) -> {
			String label = text == null ? "" : text.trim();
			// The label column, indented sub-rows included; values sit on the right.
			if (x <= labelX + 24f && label.length() > 1 && !labels.contains(label)) {
				labels.add(label);
			}
		};
		if (kind != null) {
			visualsKind = kind;
		}
		fieldScope = "";
		try {
			drawFeatureFields(graphics, font, -100000, -100000, labelX, 0f, 220f, feature);
		} catch (RuntimeException ignored) {
			// A panel that can't run without its screen state: no labels for it.
		}
		GuiDraw.recorder = null;
		SETTING_LABELS.put(feature, List.copyOf(labels));
	}

	private final java.util.Set<Feature> collectedThisPass = java.util.EnumSet.noneOf(Feature.class);

	private void drawFeatureFields(
		GuiGraphicsExtractor graphics,
		Font font,
		int mouseX,
		int mouseY,
		float ix,
		float y,
		float iw,
		Feature feature
	) {
		StrayConfig config = StrayConfig.get();
		EntityVisuals visuals = config.visuals(visualsKind);
		String previousScope = fieldScope;
		if (fieldScope.isEmpty()) {
			fieldScope = feature.name();
		}
		switch (feature) {
			case WORLD -> {
				y = cycle(graphics, font, ix, y, iw, mouseX, mouseY, "Mode", () -> config.worldTintModeLabel(), config::cycleWorldTintMode);
				y = colorRow(graphics, font, ix, y, iw, mouseX, mouseY, "Color", config.worldTintRgb, PickerTarget.WORLD);
				y = slider(graphics, font, ix, y, iw, "Strength", String.format(Locale.ROOT, "%.0f", config.worldTintStrength * 100), config.worldTintStrength, v -> config.worldTintStrength = v);
				if (config.worldTintUsesLightmap()) {
					hint(graphics, font, ix, y, iw, "Turn fullbright off");
				}
			}
			case SKY -> {
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "End sky", config.endSkybox, v -> config.endSkybox = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Match world", config.matchSkyToWorld, v -> config.matchSkyToWorld = v);
				int skyPreview = config.matchSkyToWorld ? config.worldTintRgb : config.skyTintRgb;
				y = colorRow(graphics, font, ix, y, iw, mouseX, mouseY, "Color", skyPreview, PickerTarget.SKY);
				slider(graphics, font, ix, y, iw, "Strength", String.format(Locale.ROOT, "%.0f", config.skyTintStrength * 100), config.skyTintStrength, v -> config.skyTintStrength = v);
			}
			case FOG -> {
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Match world", config.matchFogToWorld, v -> config.matchFogToWorld = v);
				int fogPreview = config.matchFogToWorld ? config.worldTintRgb : config.fogRgb;
				y = colorRow(graphics, font, ix, y, iw, mouseX, mouseY, "Color", fogPreview, PickerTarget.FOG);
				y = slider(graphics, font, ix, y, iw, "Start", String.format(Locale.ROOT, "%.0f%%", config.fogStart * 100), config.fogStart / 0.95f, v -> config.fogStart = StrayConfig.clamp(v * 0.95f, 0f, 0.95f));
				y = slider(graphics, font, ix, y, iw, "End", String.format(Locale.ROOT, "%.0f%%", config.fogEnd * 100), (config.fogEnd - 0.05f) / 0.95f, v -> config.fogEnd = StrayConfig.clamp(0.05f + v * 0.95f, 0.05f, 1f));
				slider(graphics, font, ix, y, iw, "Density", String.format(Locale.ROOT, "%.0f", config.fogDensity * 100), config.fogDensity, v -> config.fogDensity = v);
			}
			case VIEW -> {
				y = slider(graphics, font, ix, y, iw, "Aspect", aspectLabel(config.aspectRatio), (config.aspectRatio - 0.50f) / 0.70f, v -> config.aspectRatio = StrayConfig.clamp(0.50f + v * 0.70f, 0.50f, 1.20f));
				chipRow(graphics, font, ix, y, iw, mouseX, mouseY, new String[]{"Native", "16:10", "4:3", "5:4"}, aspectChipIndex(config.aspectRatio), index -> {
					float[] values = {1.00f, 0.90f, 0.75f, 0.70f};
					config.aspectEnabled = true;
					config.aspectRatio = values[index];
				});
			}
			case SCHIZOPHRENIA -> {
				y = slider(graphics, font, ix, y, iw, "Range", Math.round(config.schizophreniaRange) + " blocks", (config.schizophreniaRange - 4f) / 124f,
					v -> config.schizophreniaRange = snapInt(4f + v * 124f, 4, 128, 4));
				y = dropdown(graphics, font, ix, y, iw, mouseX, mouseY, "schizo-behaviour", "Behaviour", dev.stray.client.visual.Schizophrenia.BEHAVIOURS,
					Math.floorMod(config.schizophreniaBehaviour, dev.stray.client.visual.Schizophrenia.BEHAVIOURS.length), i -> config.schizophreniaBehaviour = i);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Turn body too", config.schizophreniaBody, v -> config.schizophreniaBody = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Head tilt", config.schizophreniaTilt, v -> config.schizophreniaTilt = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Mobs too", config.schizophreniaMobs, v -> config.schizophreniaMobs = v);
				y = dropdown(graphics, font, ix, y, iw, mouseX, mouseY, "schizo-intensity", "Intensity", dev.stray.client.visual.Schizophrenia.INTENSITIES,
					Math.floorMod(config.schizophreniaIntensity, dev.stray.client.visual.Schizophrenia.INTENSITIES.length), i -> config.schizophreniaIntensity = i);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Whispers", config.schizophreniaWhispers, v -> config.schizophreniaWhispers = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Nametags say your name", config.schizophreniaNametags, v -> config.schizophreniaNametags = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Fake pings", config.schizophreniaPings, v -> config.schizophreniaPings = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Shadow people", config.schizophreniaShadows, v -> config.schizophreniaShadows = v);
				y = clickButton(graphics, font, ix, y, iw, mouseX, mouseY, "Have an episode now", dev.stray.client.visual.Schizophrenia::episodeNow);
			}
			case ROUTES -> {
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Line to next point", config.routesTracer, v -> config.routesTracer = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Show the point after", config.routesShowNext, v -> config.routesShowNext = v);
				if (!dev.stray.Edition.LEGIT) {
					y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Through walls", config.routesThroughWalls, v -> config.routesThroughWalls = v);
				}
				y = slider(graphics, font, ix, y, iw, "Reach radius", String.format(Locale.ROOT, "%.1f", config.routesRadius), (config.routesRadius - 0.5f) / 9.5f,
					v -> config.routesRadius = Math.round((0.5f + v * 9.5f) * 2f) / 2f);
				y = cycle(graphics, font, ix, y, iw, mouseX, mouseY, "Colour", () -> dev.stray.client.render.Routes.COLOR_NAMES[Math.floorMod(config.routesColor, dev.stray.client.render.Routes.COLOR_NAMES.length)],
					() -> config.routesColor = Math.floorMod(config.routesColor + 1, dev.stray.client.render.Routes.COLOR_NAMES.length));
				y = bindRow(graphics, font, ix, y, iw, mouseX, mouseY, "Next point", 30, OdinClicks.parseKey(config.routeNextKey));
				y = bindRow(graphics, font, ix, y, iw, mouseX, mouseY, "Previous point", 31, OdinClicks.parseKey(config.routePrevKey));
				bindRow(graphics, font, ix, y, iw, mouseX, mouseY, "Add point here", 32, OdinClicks.parseKey(config.routeAddKey));
			}
			case WAYPOINTS -> {
				y = slider(graphics, font, ix, y, iw, "Width", String.format(Locale.ROOT, "%.2f", config.waypointWidth), (config.waypointWidth - 0.25f) / 9.75f,
					v -> config.waypointWidth = snapInt(25f + v * 975f, 25, 1000, 25) / 100f);
				y = slider(graphics, font, ix, y, iw, "Height", String.format(Locale.ROOT, "%.2f", config.waypointHeight), (config.waypointHeight - 0.25f) / 19.75f,
					v -> config.waypointHeight = snapInt(25f + v * 1975f, 25, 2000, 25) / 100f);
				y = slider(graphics, font, ix, y, iw, "Outline thickness", config.waypointThickness <= 0f ? "Off" : Math.round(config.waypointThickness) + " px", config.waypointThickness / 10f,
					v -> config.waypointThickness = snapInt(v * 10f, 0, 10, 1));
				y = argbColor(graphics, font, ix, y, iw, mouseX, mouseY, "Outline colour", "waypointOutline");
				y = argbColor(graphics, font, ix, y, iw, mouseX, mouseY, "Fill colour", "waypointFill");
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Centre on block", config.waypointsSnap, v -> config.waypointsSnap = v);
				if (!dev.stray.Edition.LEGIT) {
					y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Through walls", config.waypointsThroughWalls, v -> config.waypointsThroughWalls = v);
				}
				y = clickButton(graphics, font, ix, y, iw, mouseX, mouseY, "Place at my feet", () -> monoMessage(dev.stray.client.render.BoxWaypoints.addHere()));
				y = clickButton(graphics, font, ix, y, iw, mouseX, mouseY, "Restyle nearest", () -> monoMessage(dev.stray.client.render.BoxWaypoints.restyleNearest()));
				y = clickButton(graphics, font, ix, y, iw, mouseX, mouseY, "Remove nearest", () -> monoMessage(dev.stray.client.render.BoxWaypoints.removeNearest()));
				int count = dev.stray.client.render.BoxWaypoints.count();
				clickButton(graphics, font, ix, y, iw, mouseX, mouseY, count == 0 ? "No waypoints here" : "Clear " + count + (count == 1 ? " waypoint" : " waypoints") + " here", () -> monoMessage(dev.stray.client.render.BoxWaypoints.clear()));
			}
			case SPACE_ROOF -> {
				y = dropdown(graphics, font, ix, y, iw, mouseX, mouseY, "space-roof-style", "Style", dev.stray.client.visual.SpaceRoof.STYLES,
					Math.floorMod(config.spaceRoofStyle, dev.stray.client.visual.SpaceRoof.STYLES.length), i -> config.spaceRoofStyle = i);
				y = colorRow(graphics, font, ix, y, iw, mouseX, mouseY, "Colour", config.spaceRoofRgb, PickerTarget.SPACE_ROOF);
				int wallFade = Math.round(config.spaceRoofFade);
				y = slider(graphics, font, ix, y, iw, "Wall fade", wallFade == 0 ? "Off" : wallFade + (wallFade == 1 ? " block" : " blocks"), config.spaceRoofFade / 20f,
					v -> config.spaceRoofFade = snapInt(v * 20f, 0, 20, 1));
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Shooting stars", config.spaceRoofShootingStars, v -> config.spaceRoofShootingStars = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Falling stardust", config.spaceRoofStardust, v -> config.spaceRoofStardust = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Nebula light", config.spaceRoofLight, v -> config.spaceRoofLight = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Glowing seams", config.spaceRoofSeams, v -> config.spaceRoofSeams = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Space cracks", config.spaceRoofCracks, v -> config.spaceRoofCracks = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Rising debris", config.spaceRoofDebris, v -> config.spaceRoofDebris = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Starlit floor", config.spaceRoofReflect, v -> config.spaceRoofReflect = v);
				float strength = StrayConfig.clamp(config.spaceRoofReflectStrength, 0.25f, 3f);
				y = slider(graphics, font, ix, y, iw, "Reflection strength", String.format(java.util.Locale.ROOT, "%.2fx", strength), (strength - 0.25f) / 2.75f,
					v -> config.spaceRoofReflectStrength = 0.25f + snapInt(v * 11f, 0, 11, 1) * 0.25f);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Cosmic haze", config.spaceRoofMist, v -> config.spaceRoofMist = v);
				// Each roof piece's height: moves its sky up or down whole blocks from where it was placed.
				for (String[] piece : dev.stray.client.visual.SpaceRoof.PIECES) {
					String key = piece[0];
					int lift = Math.clamp(config.spaceRoofHeights.getOrDefault(key, 0), -6, 6);
					String text = lift == 0 ? "As placed" : (lift > 0 ? "+" : "") + lift + (Math.abs(lift) == 1 ? " block" : " blocks");
					y = slider(graphics, font, ix, y, iw, piece[1] + " height", text, (lift + 6) / 12f, v -> {
						int set = snapInt(v * 12f, 0, 12, 1) - 6;
						if (set == 0) {
							config.spaceRoofHeights.remove(key);
						} else {
							config.spaceRoofHeights.put(key, set);
						}
					});
				}
			}
			case MONOCHROME -> {
				y = colorRow(graphics, font, ix, y, iw, mouseX, mouseY, "Accent colour", config.monochromeRgb, PickerTarget.MONOCHROME);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Splash", config.monochromeSplash, v -> config.monochromeSplash = v);
				y = dropdown(graphics, font, ix, y, iw, mouseX, mouseY, "mono-splash-hue", "Splash colour", dev.stray.client.visual.Monochrome.SPLASH_LABELS,
					Math.floorMod(config.monochromeSplashHue, dev.stray.client.visual.Monochrome.SPLASH_LABELS.length), i -> config.monochromeSplashHue = i);
				y = slider(graphics, font, ix, y, iw, "Splash range", Math.round(config.monochromeSplashWidth) + "\u00B0", (config.monochromeSplashWidth - 5f) / 85f,
					v -> config.monochromeSplashWidth = snapInt(5f + v * 85f, 5, 90, 1));
				y = slider(graphics, font, ix, y, iw, "Contrast", Math.round(config.monochromeContrast * 100f) + "%", (config.monochromeContrast - 0.5f),
					v -> config.monochromeContrast = snapInt(50f + v * 100f, 50, 150, 5) / 100f);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Usable blocks", config.monochromeUsable, v -> config.monochromeUsable = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Whole screen", config.monochromeScreen, v -> config.monochromeScreen = v);
				net.minecraft.world.level.block.Block looked = dev.stray.client.visual.Monochrome.lookedAt();
				String lookedName = looked == null ? null : dev.stray.client.visual.Monochrome.name(looked);
				y = clickButton(graphics, font, ix, y, iw, mouseX, mouseY, looked == null ? "Look at a block to add it" : "Add " + lookedName, () -> {
					if (looked != null) {
						monoMessage(dev.stray.client.visual.Monochrome.add(looked) ? "Added " + lookedName + "." : lookedName + " is on your list already.");
					}
				});
				y = clickButton(graphics, font, ix, y, iw, mouseX, mouseY, looked == null ? "Look at a block to remove it" : "Remove " + lookedName, () -> {
					if (looked != null) {
						monoMessage(dev.stray.client.visual.Monochrome.remove(looked) ? "Removed " + lookedName + "." : lookedName + " isn't on your list.");
					}
				});
				int count = dev.stray.client.visual.Monochrome.listSize();
				clickButton(graphics, font, ix, y, iw, mouseX, mouseY, count == 0 ? "Your list is empty" : "Clear your list (" + count + (count == 1 ? " block)" : " blocks)"), () -> {
					if (dev.stray.client.visual.Monochrome.listSize() > 0) {
						dev.stray.client.visual.Monochrome.clear();
						monoMessage("Cleared your Monochrome list.");
					}
				});
			}
			case MOTION -> {
				y = cycle(graphics, font, ix, y, iw, mouseX, mouseY, "Algorithm", () -> config.motionBlurAlgorithmLabel(), config::cycleMotionBlurAlgorithm);
				y = slider(graphics, font, ix, y, iw, "Strength", String.format(Locale.ROOT, "%.1f", config.motionBlurStrength), config.motionBlurStrength / 2.0f, v -> config.motionBlurStrength = StrayConfig.clamp(v * 2.0f, 0f, 2f));
				toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Refresh scale", config.motionBlurRefreshScale, v -> config.motionBlurRefreshScale = v);
			}
			case HELD_ITEM -> {
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Silhouette", config.heldItemShaderSilhouette, v -> config.heldItemShaderSilhouette = v);
				y = cycle(graphics, font, ix, y, iw, mouseX, mouseY, "Style", () -> config.heldItemShaderStyleLabel(), config::cycleHeldItemShaderStyle);
				y = colorRow(graphics, font, ix, y, iw, mouseX, mouseY, "Tint", config.heldItemShaderRgb, PickerTarget.HELD_ITEM);
				y = colorRow(graphics, font, ix, y, iw, mouseX, mouseY, "Outline", config.heldItemShaderOutlineRgb, PickerTarget.HELD_ITEM_OUTLINE);
				y = slider(graphics, font, ix, y, iw, "Tint", Math.round(config.heldItemShaderFill * 100) + "%", (config.heldItemShaderFill - 0.08f) / 0.77f, v -> config.heldItemShaderFill = StrayConfig.clamp(0.08f + v * 0.77f, 0.08f, 0.85f));
				y = slider(graphics, font, ix, y, iw, "Thickness", Math.round(config.heldItemShaderOutline * 100) + "%", (config.heldItemShaderOutline - 0.15f) / 1.35f, v -> config.heldItemShaderOutline = StrayConfig.clamp(0.15f + v * 1.35f, 0.15f, 1.50f));
				slider(graphics, font, ix, y, iw, config.heldItemShaderStyleLabel(), Math.round(config.heldItemShaderSmoke * 100) + "%", (config.heldItemShaderSmoke - 0.10f) / 1.40f, v -> config.heldItemShaderSmoke = StrayConfig.clamp(0.10f + v * 1.40f, 0.10f, 1.50f));
			}
			case FILL -> {
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Silhouette", visuals.shaderSilhouette, v -> visuals.shaderSilhouette = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Through walls", visuals.shaderThroughWalls, v -> visuals.shaderThroughWalls = v);
				y = cycle(graphics, font, ix, y, iw, mouseX, mouseY, "Style", () -> visuals.shaderStyleLabel(), visuals::cycleShaderStyle);
				y = colorRow(graphics, font, ix, y, iw, mouseX, mouseY, "Tint", visuals.shaderRgb, PickerTarget.FILL);
				y = colorRow(graphics, font, ix, y, iw, mouseX, mouseY, "Outline", visuals.shaderOutlineRgb, PickerTarget.FILL_OUTLINE);
				y = slider(graphics, font, ix, y, iw, "Tint", Math.round(visuals.shaderFill * 100) + "%", (visuals.shaderFill - 0.08f) / 0.77f, v -> visuals.shaderFill = StrayConfig.clamp(0.08f + v * 0.77f, 0.08f, 0.85f));
				y = slider(graphics, font, ix, y, iw, "Thickness", Math.round(visuals.shaderOutline * 100) + "%", (visuals.shaderOutline - 0.15f) / 1.35f, v -> visuals.shaderOutline = StrayConfig.clamp(0.15f + v * 1.35f, 0.15f, 1.50f));
				slider(graphics, font, ix, y, iw, visuals.shaderStyleLabel(), Math.round(visuals.shaderSmoke * 100) + "%", (visuals.shaderSmoke - 0.10f) / 1.40f, v -> visuals.shaderSmoke = StrayConfig.clamp(0.10f + v * 1.40f, 0.10f, 1.50f));
			}
			case AUTO_CLICKER -> {
				if (!dev.stray.Edition.LEGIT) {
					y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Whitelist only", config.autoClickerWhiteListOnly, v -> config.autoClickerWhiteListOnly = v);
					y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Allow breaking", config.autoClickerAllowBreaking, v -> config.autoClickerAllowBreaking = v);
					y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Block dungeon breaker", config.autoClickerBlockBreaker, v -> config.autoClickerBlockBreaker = v);
					y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Terminator only", config.autoClickerTerminatorOnly, v -> config.autoClickerTerminatorOnly = v);
					if (config.autoClickerTerminatorOnly) {
						y = slider(graphics, font, ix, y, iw, "CPS", cpsLabel(config.autoClickerCps), (config.autoClickerCps - 3.0f) / 12.0f, v -> config.autoClickerCps = snapCps(3.0f + v * 12.0f));
						hint(graphics, font, ix, y, iw, "/autoclicker add left|right");
					} else {
						y = clickerHand(graphics, font, ix, y, iw, mouseX, mouseY, "Left", config.autoClickerEnableLeftClick, v -> config.autoClickerEnableLeftClick = v, config.autoClickerLeftCps, v -> config.autoClickerLeftCps = snapCps(3.0f + v * 12.0f), 1, AutoClicker.leftKey());
						clickerHand(graphics, font, ix, y, iw, mouseX, mouseY, "Right", config.autoClickerEnableRightClick, v -> config.autoClickerEnableRightClick = v, config.autoClickerRightCps, v -> config.autoClickerRightCps = snapCps(3.0f + v * 12.0f), 2, AutoClicker.rightKey());
					}
				}
			}
			case AUTO_EXPERIMENTS -> {
				if (!dev.stray.Edition.LEGIT) {
					y = slider(graphics, font, ix, y, iw, "Click delay", config.autoExperimentsClickDelay + "ms", (config.autoExperimentsClickDelay - 100) / 900f, v -> config.autoExperimentsClickDelay = snapInt(100 + v * 900f, 100, 1000, 10));
					y = slider(graphics, font, ix, y, iw, "Delay variety", config.autoExperimentsDelayVariety + "ms", config.autoExperimentsDelayVariety / 1000f, v -> config.autoExperimentsDelayVariety = snapInt(v * 1000f, 0, 1000, 10));
					y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Auto close", config.autoExperimentsAutoClose, v -> config.autoExperimentsAutoClose = v);
					y = slider(graphics, font, ix, y, iw, "Serum count", String.valueOf(config.autoExperimentsSerumCount), config.autoExperimentsSerumCount / 3f, v -> config.autoExperimentsSerumCount = snapInt(v * 3f, 0, 3, 1));
					y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Get max XP", config.autoExperimentsGetMaxXp, v -> config.autoExperimentsGetMaxXp = v);
					y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Superpairs", config.autoExperimentsSuperpairs, v -> config.autoExperimentsSuperpairs = v);
					y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Skip books", config.superpairsSkipBooks, v -> config.superpairsSkipBooks = v);
					y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Skip Titanic", config.superpairsSkipTitanic, v -> config.superpairsSkipTitanic = v);
					y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Skip XP dyes", config.superpairsSkipXp, v -> config.superpairsSkipXp = v);
					y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Skip bottles", config.superpairsSkipBottles, v -> config.superpairsSkipBottles = v);
					toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Skip Guardian pet", config.superpairsSkipPets, v -> config.superpairsSkipPets = v);
				}
			}
			case EXPERIMENT_SOLVER -> {
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Superpairs memory", config.experimentSuperpairs, v -> config.experimentSuperpairs = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Prevent misclicks", config.experimentPreventMisclicks, v -> config.experimentPreventMisclicks = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Max clicks alert", config.experimentMaxClicksAlert, v -> config.experimentMaxClicksAlert = v);
				y = argbColor(graphics, font, ix, y, iw, mouseX, mouseY, "Next click", "experimentNextArgb");
				argbColor(graphics, font, ix, y, iw, mouseX, mouseY, "Click after", "experimentAfterArgb");
			}
			case MOB -> {
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Through walls", visuals.glowThroughWalls, v -> visuals.glowThroughWalls = v);
				y = slider(graphics, font, ix, y, iw, "Radius", String.format(Locale.ROOT, "%.0f", visuals.glowRadius), (visuals.glowRadius - GlowBlurRadius.MIN) / (GlowBlurRadius.MAX - GlowBlurRadius.MIN), v -> visuals.glowRadius = StrayConfig.clamp(GlowBlurRadius.MIN + v * (GlowBlurRadius.MAX - GlowBlurRadius.MIN), GlowBlurRadius.MIN, GlowBlurRadius.MAX));
				y = colorRow(graphics, font, ix, y, iw, mouseX, mouseY, "Color", visuals.glowRgb, PickerTarget.MOB);
				if (visualsKind == EntityKind.STAR) {
					y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Highlight bats", config.starMobBats, v -> config.starMobBats = v);
					toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Highlight fels", config.starMobFels, v -> config.starMobFels = v);
				}
			}
			case STAR -> {
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Through walls", config.starVisuals.glowThroughWalls, v -> config.starVisuals.glowThroughWalls = v);
				y = slider(graphics, font, ix, y, iw, "Radius", String.format(Locale.ROOT, "%.0f", config.starVisuals.glowRadius), (config.starVisuals.glowRadius - GlowBlurRadius.MIN) / (GlowBlurRadius.MAX - GlowBlurRadius.MIN), v -> config.starVisuals.glowRadius = StrayConfig.clamp(GlowBlurRadius.MIN + v * (GlowBlurRadius.MAX - GlowBlurRadius.MIN), GlowBlurRadius.MIN, GlowBlurRadius.MAX));
				y = colorRow(graphics, font, ix, y, iw, mouseX, mouseY, "Color", config.starVisuals.glowRgb, PickerTarget.STAR);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Highlight bats", config.starMobBats, v -> config.starMobBats = v);
				toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Highlight fels", config.starMobFels, v -> config.starMobFels = v);
			}
			case BLOCK -> {
				colorRow(graphics, font, ix, y, iw, mouseX, mouseY, "Color", config.blockOutlineRgb, PickerTarget.BLOCK);
			}
			case CHEST -> {
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Chest ESP", config.chestEspEnabled, v -> config.chestEspEnabled = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Tracers", config.chestEspTracers, v -> config.chestEspTracers = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Through walls", config.chestEspThroughWalls, v -> config.chestEspThroughWalls = v);
				y = colorRow(graphics, font, ix, y, iw, mouseX, mouseY, "Color", config.chestEspRgb, PickerTarget.CHEST);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Powder per hour HUD", config.powderMiningHud, v -> config.powderMiningHud = v);
				clickAction(graphics, font, ix, y, iw, "Reset per hour", dev.stray.client.mining.PowderProgress::resetRates);
			}
			case FX_PROCS -> {
				y = cycle(graphics, font, ix, y, iw, mouseX, mouseY, "Look", () -> dev.stray.client.mining.fx.PristineFx.LOOKS[config.miningFx.funLook], () -> config.miningFx.funLook = (config.miningFx.funLook + 1) % dev.stray.client.mining.fx.PristineFx.LOOKS.length);
				y = cycle(graphics, font, ix, y, iw, mouseX, mouseY, "Coins", () -> dev.stray.client.mining.fx.PristineFx.COIN_STYLES[config.miningFx.funCoinStyle], () -> config.miningFx.funCoinStyle = (config.miningFx.funCoinStyle + 1) % dev.stray.client.mining.fx.PristineFx.COIN_STYLES.length);
				y = slider(graphics, font, ix, y, iw, "Coin size", config.miningFx.funCoinSize + "%", (config.miningFx.funCoinSize - 50) / 150.0f, v -> config.miningFx.funCoinSize = 50 + Math.round(v * 15.0f) * 10);
				y = slider(graphics, font, ix, y, iw, "Coin hue", config.miningFx.funCoinHue == 0 ? "Gold" : config.miningFx.funCoinHue + "\u00B0", (config.miningFx.funCoinHue - 0) / 350.0f, v -> config.miningFx.funCoinHue = 0 + Math.round(v * 35.0f) * 10);
				y = slider(graphics, font, ix, y, iw, "Coin opacity", config.miningFx.funCoinOpacity + "%", (config.miningFx.funCoinOpacity - 10) / 90.0f, v -> config.miningFx.funCoinOpacity = 10 + Math.round(v * 90));
				y = slider(graphics, font, ix, y, iw, "Gem opacity", config.miningFx.funGemOpacity + "%", (config.miningFx.funGemOpacity - 20) / 80.0f, v -> config.miningFx.funGemOpacity = 20 + Math.round(v * 80));
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Text", config.miningFx.funText, v -> config.miningFx.funText = v);
				y = slider(graphics, font, ix, y, iw, "Text size", config.miningFx.funTextSize + "%", (config.miningFx.funTextSize - 50) / 200.0f, v -> config.miningFx.funTextSize = 50 + Math.round(v * 20.0f) * 10);
				y = slider(graphics, font, ix, y, iw, "Text hue", config.miningFx.funTextHue == 0 ? "Auto" : config.miningFx.funTextHue + "\u00B0", (config.miningFx.funTextHue - 0) / 360.0f, v -> config.miningFx.funTextHue = 0 + Math.round(v * 36.0f) * 10);
				y = cycle(graphics, font, ix, y, iw, mouseX, mouseY, "Rainbow text", () -> dev.stray.client.mining.fx.PristineFx.RAINBOW_MODES[config.miningFx.funRainbow], () -> config.miningFx.funRainbow = (config.miningFx.funRainbow + 1) % dev.stray.client.mining.fx.PristineFx.RAINBOW_MODES.length);
				y = slider(graphics, font, ix, y, iw, "Duration", config.miningFx.funTextDuration + "%", (config.miningFx.funTextDuration - 50) / 250.0f, v -> config.miningFx.funTextDuration = 50 + Math.round(v * 25.0f) * 10);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Sounds", config.miningFx.funSounds, v -> config.miningFx.funSounds = v);
				y = cycle(graphics, font, ix, y, iw, mouseX, mouseY, "Sound style", () -> dev.stray.client.mining.fx.PristineFx.SOUND_PROFILES[config.miningFx.funSoundProfile], () -> config.miningFx.funSoundProfile = (config.miningFx.funSoundProfile + 1) % dev.stray.client.mining.fx.PristineFx.SOUND_PROFILES.length);
				y = cycle(graphics, font, ix, y, iw, mouseX, mouseY, "Your sounds", () -> config.miningFx.funSoundPack.isEmpty() ? "None" : config.miningFx.funSoundPack, () -> config.miningFx.funSoundPack = dev.stray.client.mining.fx.MiningFx.nextPack(config.miningFx.funSoundPack, dev.stray.client.mining.fx.CustomSounds.names()));
				y = slider(graphics, font, ix, y, iw, "Volume", config.miningFx.funVolume + "%", (config.miningFx.funVolume - 0) / 100.0f, v -> config.miningFx.funVolume = 0 + Math.round(v * 100));
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Own break sound", config.miningFx.funBreakSound, v -> config.miningFx.funBreakSound = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Mute glass breaking", config.miningFx.muteGlassBreak, v -> config.miningFx.muteGlassBreak = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Higher in a row", config.miningFx.procPitch, v -> config.miningFx.procPitch = v);
				y = slider(graphics, font, ix, y, iw, "Higher per proc", config.miningFx.procPitchStep + "%", (config.miningFx.procPitchStep - 1) / 24.0f, v -> config.miningFx.procPitchStep = 1 + Math.round(v * 24));
				y = slider(graphics, font, ix, y, iw, "Highest", config.miningFx.procPitchMax + "%", (config.miningFx.procPitchMax - 5) / 95.0f, v -> config.miningFx.procPitchMax = 5 + Math.round(v * 95));
				y = cycle(graphics, font, ix, y, iw, mouseX, mouseY, "In a row means", () -> new String[]{"Within a time", "Every gemstone"}[config.miningFx.procPitchMode], () -> config.miningFx.procPitchMode = (config.miningFx.procPitchMode + 1) % 2);
				y = slider(graphics, font, ix, y, iw, "Within", config.miningFx.procPitchWindow + "s", (config.miningFx.procPitchWindow - 2) / 118.0f, v -> config.miningFx.procPitchWindow = 2 + Math.round(v * 118));
				y = slider(graphics, font, ix, y, iw, "Misses allowed", String.valueOf(config.miningFx.procPitchMisses), (config.miningFx.procPitchMisses - 0) / 10.0f, v -> config.miningFx.procPitchMisses = 0 + Math.round(v * 10));
				y = cycle(graphics, font, ix, y, iw, mouseX, mouseY, "Your pictures", () -> config.miningFx.texturePack.isEmpty() ? "None" : config.miningFx.texturePack, () -> config.miningFx.texturePack = dev.stray.client.mining.fx.MiningFx.nextPack(config.miningFx.texturePack, dev.stray.client.mining.fx.CustomTextures.names()));
				y = slider(graphics, font, ix, y, iw, "Picture detail", config.miningFx.textureDetail + " px", (config.miningFx.textureDetail - 8) / 24.0f, v -> config.miningFx.textureDetail = 8 + Math.round(v * 24));
				y = clickAction(graphics, font, ix, y, iw, "Open sounds folder", () -> dev.stray.client.mining.fx.MiningFx.openFolder(dev.stray.client.mining.fx.CustomSounds.DIR));
				y = clickAction(graphics, font, ix, y, iw, "Open pictures folder", () -> dev.stray.client.mining.fx.MiningFx.openFolder(dev.stray.client.mining.fx.CustomTextures.DIR));
				y = clickAction(graphics, font, ix, y, iw, "Reload your files", () -> dev.stray.client.mining.fx.MiningFx.reloadPacks());
				y = clickAction(graphics, font, ix, y, iw, "Test 1x", () -> dev.stray.client.mining.fx.MiningFx.preview(() -> dev.stray.client.mining.fx.PristineFx.trigger(1, 6_080)));
				y = clickAction(graphics, font, ix, y, iw, "Test 3x", () -> dev.stray.client.mining.fx.MiningFx.preview(() -> dev.stray.client.mining.fx.PristineFx.trigger(3, 18_240)));
				y = clickAction(graphics, font, ix, y, iw, "Test 5x", () -> dev.stray.client.mining.fx.MiningFx.preview(() -> dev.stray.client.mining.fx.PristineFx.trigger(5, 30_400)));
				y = clickAction(graphics, font, ix, y, iw, "Relearn normal size", () -> dev.stray.client.mining.fx.PristineFx.forgetNormal());
			}
			case FX_TRACKER -> {
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Show when empty", config.miningFx.trackerAlways, v -> config.miningFx.trackerAlways = v);
				y = clickAction(graphics, font, ix, y, iw, "Reset counts", () -> dev.stray.client.mining.fx.ProcTracker.reset());
			}
			case RINGS -> {
				if (!dev.stray.Edition.LEGIT) {
					y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Show rings", config.commandRingsRender, v -> config.commandRingsRender = v);
					y = colorRow(graphics, font, ix, y, iw, mouseX, mouseY, "Color", config.commandRingsRgb, PickerTarget.RINGS);
					y = clickRow(graphics, font, ix, y, iw, mouseX, mouseY, CommandRings.count() == 0 ? "Clear rings on " + dev.stray.client.config.IslandSaves.label() : "Clear " + CommandRings.count() + " ring" + (CommandRings.count() == 1 ? "" : "s") + " on " + dev.stray.client.config.IslandSaves.label(), CommandRings::clear);
					GuiDraw.small(graphics, font, "/stray cmd \"warp hub\" 2  ·  saved on this island", ix, y + 2, Theme.MUTED);
				}
			}
			case METAL -> toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Tool title", config.metalDetectorToolTitle, v -> config.metalDetectorToolTitle = v);
			case NUCLEUS -> {
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Robot parts", config.nucleusAlertParts, v -> config.nucleusAlertParts = v);
				toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Divan tools", config.nucleusAlertTools, v -> config.nucleusAlertTools = v);
			}
			case WATERMARK -> {
				// Its style is the theme's (Misc > Look).
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "FPS", config.watermarkFps, v -> config.watermarkFps = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Ping", config.watermarkPing, v -> config.watermarkPing = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Clock", config.watermarkTime, v -> config.watermarkTime = v);
				toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Name", config.watermarkName, v -> config.watermarkName = v);
			}
			case MUSIC -> {
				y = dropdown(graphics, font, ix, y, iw, mouseX, mouseY, "music", "Layout", StrayConfig.MUSIC_LAYOUT_LABELS, config.musicLayoutIndexOf(), i -> config.setMusicLayout(StrayConfig.MUSIC_LAYOUTS[i]));
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Hide when idle", config.musicHideIdle, v -> config.musicHideIdle = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Song Notification", config.musicChatAnnounce, v -> config.musicChatAnnounce = v);
				toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Spotify", config.spotifyEnabled, v -> config.spotifyEnabled = v);
			}
			case PIP -> {
				java.util.List<PipCapture.WindowInfo> windows = PipCapture.windowsForMenu();
				if (windows.isEmpty()) {
					String why = PipCapture.supported() ? "No windows found" : "Windows only";
					y = clickRow(graphics, font, ix, y, iw, mouseX, mouseY, why, PipCapture::cycleWindow);
				} else {
					String[] titles = new String[windows.size()];
					for (int i = 0; i < titles.length; i++) {
						titles[i] = clip(font, windows.get(i).title(), (int) (iw * 0.55f) - 8);
					}
					y = dropdown(graphics, font, ix, y, iw, mouseX, mouseY, "pip", "Window", titles, PipCapture.pickedIndex(windows),
						i -> PipCapture.pick(windows.get(i)));
				}
				y = slider(graphics, font, ix, y, iw, "Capture", config.pipFps + " fps", (config.pipFps - 15) / 45f, v -> config.pipFps = StrayConfig.clamp(15 + Math.round(v * 45f), 15, 60));
				slider(graphics, font, ix, y, iw, "Opacity", Math.round(config.pipOpacity * 100) + "%", config.pipOpacity, v -> config.pipOpacity = StrayConfig.clamp(v, 0.25f, 1f));
			}
			case RAWMATS -> {
				y = cycle(graphics, font, ix, y, iw, mouseX, mouseY, "Materials", () -> config.rawmatsModeLabel(), config::cycleRawmatsMode);
				y = cycle(graphics, font, ix, y, iw, mouseX, mouseY, "Display", () -> config.rawmatsDisplayLabel(), config::cycleRawmatsDisplay);
				toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Count ones you have", config.rawmatsCountOwned, v -> config.rawmatsCountOwned = v);
			}
			case COMMISSIONS -> {
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Highlight completed", config.commissionsHighlight, v -> config.commissionsHighlight = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Update HUD from the menu", config.commissionsHud, v -> config.commissionsHud = v);
				if (!dev.stray.Edition.LEGIT) {
					y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Auto claim", config.commissionsAutoClaim, v -> config.commissionsAutoClaim = v);
					y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Use Royal Pigeon", config.commissionsPigeon, v -> config.commissionsPigeon = v);
					toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Close menu after", config.commissionsClose, v -> config.commissionsClose = v);
				}
			}
			case MINING -> {
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Commissions & ability", config.miningHudEnabled, v -> config.miningHudEnabled = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Ability alert", config.miningAbilityAlert, v -> config.miningAbilityAlert = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Progress in numbers", config.miningHudNumbers, v -> config.miningHudNumbers = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Commissions & XP per hour", config.commissionRates, v -> config.commissionRates = v);
				y = clickAction(graphics, font, ix, y, iw, "Reset per hour", dev.stray.client.mining.CommissionRates::reset);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Powders HUD", config.miningPowders, v -> config.miningPowders = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Forge slots", config.miningForges, v -> config.miningForges = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Star Cult", config.miningStarCult, v -> config.miningStarCult = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Sky Mall", config.miningSkyMall, v -> config.miningSkyMall = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Crystals HUD", config.crystalsHud, v -> config.crystalsHud = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Pickaxe ability timer", config.pickaxeAbilityHud, v -> config.pickaxeAbilityHud = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Drill fuel HUD", config.miningFuel, v -> config.miningFuel = v);
				y = argbColor(graphics, font, ix, y, iw, mouseX, mouseY, "Ready colour", "mineColorReady");
				y = argbColor(graphics, font, ix, y, iw, mouseX, mouseY, "Working colour", "mineColorWorking");
				y = argbColor(graphics, font, ix, y, iw, mouseX, mouseY, "Empty colour", "mineColorEmpty");
				y = argbColor(graphics, font, ix, y, iw, mouseX, mouseY, "Placed colour", "mineColorPlaced");
				y = argbColor(graphics, font, ix, y, iw, mouseX, mouseY, "Found / collected colour", "mineColorFound");
				y = argbColor(graphics, font, ix, y, iw, mouseX, mouseY, "Missing colour", "mineColorMissing");
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Scatha timer", config.scathaHudEnabled, v -> config.scathaHudEnabled = v);
				if (config.scathaHudEnabled) {
					y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Scatha: ready alert", config.scathaAlert, v -> config.scathaAlert = v);
				}
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Forge planner", config.forgeCraftHud, v -> config.forgeCraftHud = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Forge: own recipe only", config.forgeCraftDirect, v -> {
					config.forgeCraftDirect = v;
					dev.stray.client.item.ForgeCraft.refresh();
				});
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "CH map", config.crystalHollowsMap, v -> config.crystalHollowsMap = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "CH map waypoint names", config.crystalHollowsMapLabels, v -> config.crystalHollowsMapLabels = v);
				clickAction(graphics, font, ix, y, iw, "Move HUDs", () -> minecraft.gui.setScreen(new HudEditorScreen()));
			}
			case FARMING -> slider(graphics, font, ix, y, iw, "Scale", Math.round(config.farmingYawPitchScale * 100) + "%", (config.farmingYawPitchScale - 0.50f) / 1.50f, v -> config.farmingYawPitchScale = StrayConfig.clampHudScale(0.50f + v * 1.50f));
			case PLOTS -> toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Close on click", config.gardenPlotsCloseOnClick, v -> config.gardenPlotsCloseOnClick = v);
			case PEST -> {
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Nametag", config.pestEspNametag, v -> config.pestEspNametag = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Through walls", config.pestEspThroughWalls, v -> config.pestEspThroughWalls = v);
				y = colorRow(graphics, font, ix, y, iw, mouseX, mouseY, "Color", config.pestEspRgb, PickerTarget.PEST);
				if (!dev.stray.Edition.LEGIT) {
					y = slider(graphics, font, ix, y, iw, "Bag delay", config.emptyVacuumDelay + " ticks", (config.emptyVacuumDelay - 1) / 9f, v -> config.emptyVacuumDelay = snapInt(1 + v * 9f, 1, 10, 1));
					y = bindRow(graphics, font, ix, y, iw, mouseX, mouseY, "Empty bag", 14, OdinClicks.parseKey(config.emptyVacuumKey));
				}
				bindRow(graphics, font, ix, y, iw, mouseX, mouseY, "Pest plot", 15, OdinClicks.parseKey(config.pestPlotKey));
			}
			case POSITION_ALERTS -> {
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Title", config.positionAlertsTitle, v -> config.positionAlertsTitle = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Chat message", config.positionAlertsChat, v -> config.positionAlertsChat = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Player name instead of class", config.positionAlertsName, v -> config.positionAlertsName = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Show areas", config.positionAreasShow, v -> config.positionAreasShow = v);
				y = cycle(graphics, font, ix, y, iw, mouseX, mouseY, "Style",
					() -> dev.stray.client.dungeon.PositionAlerts.STYLES[Math.floorMod(config.positionAreasStyle, 3)],
					() -> config.positionAreasStyle = Math.floorMod(config.positionAreasStyle + 1, 3));
				y = argbColor(graphics, font, ix, y, iw, mouseX, mouseY, "Colour", "positionAreaColor");
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Light up when occupied", config.positionAreasLight, v -> config.positionAreasLight = v);
				java.util.List<dev.stray.client.dungeon.PositionAlerts.Area> areas = config.positionAreas;
				for (int i = 0; i < areas.size(); i++) {
					dev.stray.client.dungeon.PositionAlerts.Area area = areas.get(i);
					String id = "pos-" + System.identityHashCode(area);
					y = leapField(graphics, font, ix, y, iw, mouseX, mouseY, "Position " + (i + 1), id + "-name", () -> area.name, v -> area.name = v, "Name");
					y = leapField(graphics, font, ix, y, iw, mouseX, mouseY, "  From", id + "-from", () -> area.from, v -> area.from = v, "x y z");
					y = clickAction(graphics, font, ix, y, iw, "  Set From to my position", () -> area.from = myPosition(area.from));
					y = leapField(graphics, font, ix, y, iw, mouseX, mouseY, "  To", id + "-to", () -> area.to, v -> area.to = v, "x y z");
					y = clickAction(graphics, font, ix, y, iw, "  Set To to my position", () -> area.to = myPosition(area.to));
					y = clickAction(graphics, font, ix, y, iw, "  Remove " + (area.name.isBlank() ? "position " + (i + 1) : area.name), () -> areas.remove(area));
				}
				y = clickAction(graphics, font, ix, y, iw, "+ Add position", () -> areas.add(new dev.stray.client.dungeon.PositionAlerts.Area()));
				clickAction(graphics, font, ix, y, iw, "Test alert", dev.stray.client.dungeon.PositionAlerts::test);
			}
			case PEST_ALERT -> {
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Title", config.pestAlertTitle, v -> config.pestAlertTitle = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Sound", config.pestAlertSound, v -> config.pestAlertSound = v);
				y = dropdown(graphics, font, ix, y, iw, mouseX, mouseY, "pest-sound", "Which sound", dev.stray.client.farming.PestAlert.SOUND_LABELS,
					Math.floorMod(config.pestAlertSoundIndex, dev.stray.client.farming.PestAlert.SOUND_LABELS.length), i -> {
						config.pestAlertSoundIndex = i;
						dev.stray.client.farming.PestAlert.play();
					});
				y = slider(graphics, font, ix, y, iw, "Volume", Math.round(config.pestAlertVolume * 100) + "%", config.pestAlertVolume,
					v -> config.pestAlertVolume = Math.round(v * 20f) / 20f);
				y = slider(graphics, font, ix, y, iw, "Pitch", String.format(Locale.ROOT, "%.2f", config.pestAlertPitch), (config.pestAlertPitch - 0.5f) / 1.5f,
					v -> config.pestAlertPitch = Math.round((0.5f + v * 1.5f) * 20f) / 20f);
				y = slider(graphics, font, ix, y, iw, "Repeat", config.pestAlertRepeat + "x", (config.pestAlertRepeat - 1) / 4f,
					v -> config.pestAlertRepeat = snapInt(1 + v * 4f, 1, 5, 1));
				clickAction(graphics, font, ix, y, iw, "Test sound", dev.stray.client.farming.PestAlert::play);
			}
			case PEST_COOLDOWN -> {
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Swap alert", config.pestCooldownTitle, v -> config.pestCooldownTitle = v);
				y = alertLine(graphics, font, ix, y, iw, mouseX, mouseY, "Title", config.pestCooldownAlert, 1);
				y = alertLine(graphics, font, ix, y, iw, mouseX, mouseY, "Subtitle", config.pestCooldownAlertSub, 2);
				if (!dev.stray.Edition.LEGIT) {
					y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Auto loadout", config.pestLoadoutSwap, v -> config.pestLoadoutSwap = v);
				}
				if (!dev.stray.Edition.LEGIT && config.pestLoadoutSwap) {
					String at = config.pestLoadoutAt == null ? "" : config.pestLoadoutAt;
					y = alertLine(graphics, font, ix, y, iw, mouseX, mouseY, "Swap at", at, 3);
				}
			}
			case SLAYER_HUD, SLAYER_PROFIT, SLAYER_RNG, SLAYER_KILLS, SLAYER_LEVEL, SLAYER_ALERTS, SLAYER_ESP, SLAYER_WOLF, SLAYER_VOID, SLAYER_INFERNO, SLAYER_VAMPIRE, SLAYER_CLEANUP ->
				drawSlayerFields(graphics, font, mouseX, mouseY, ix, y, iw, feature);
			case LEAP_MENU -> {
				String[] sorting = dev.stray.client.dungeon.LeapMenu.SORTING;
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Teammate POV", config.leapPov, v -> config.leapPov = v);
				y = dropdown(graphics, font, ix, y, iw, mouseX, mouseY, "leaporder", "Order", sorting,
					Math.floorMod(config.leapSorting, sorting.length), i -> config.leapSorting = i);
				if (config.leapSorting == dev.stray.client.dungeon.LeapMenu.CUSTOM) {
					y = clickAction(graphics, font, ix, y, iw, "Edit order", () -> minecraft.gui.setScreen(new LeapOrderScreen(minecraft.gui.screen())));
				}
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Left click only", config.leapLeftClickOnly, v -> config.leapLeftClickOnly = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Keys 1-4 leap", config.leapKeybinds, v -> config.leapKeybinds = v);
				if (!dev.stray.Edition.LEGIT) {
					// Noamm's instant leap menu: opens before the server's, clicks queue until heads load.
					y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Instant open", config.leapInstant, v -> config.leapInstant = v);
				}
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Announce leap", config.leapAnnounce, v -> config.leapAnnounce = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Tint dead players", config.leapTintDead, v -> config.leapTintDead = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Show last door opener", config.leapShowDoorOpener, v -> config.leapShowDoorOpener = v);
				y = slider(graphics, font, ix, y, iw, "Card size", config.leapScale + "%", (config.leapScale - 50) / 250f, v -> config.leapScale = snapInt(50 + v * 250f, 50, 300, 5));
				slider(graphics, font, ix, y, iw, "Background opacity", config.leapBgOpacity + "%", config.leapBgOpacity / 100f, v -> config.leapBgOpacity = snapInt(v * 100f, 0, 100, 1));
			}
			case LAG_TRACKER -> {
				int ms = LagTrackerUi.ms();
				y = slider(graphics, font, ix, y, iw, "Lag for", String.format(java.util.Locale.ROOT, "%.2fs", ms / 1000f),
					(ms - dev.stray.client.dungeon.LagTracker.MIN_MS) / (float) (dev.stray.client.dungeon.LagTracker.MAX_MS - dev.stray.client.dungeon.LagTracker.MIN_MS),
					v -> config.lagThresholdMs = snapInt(dev.stray.client.dungeon.LagTracker.MIN_MS + v * (dev.stray.client.dungeon.LagTracker.MAX_MS - dev.stray.client.dungeon.LagTracker.MIN_MS),
						dev.stray.client.dungeon.LagTracker.MIN_MS, dev.stray.client.dungeon.LagTracker.MAX_MS, 50));
				y = alertLine(graphics, font, ix, y, iw, mouseX, mouseY, "Message", config.lagMessage, 5);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Only in dungeon runs", config.lagDungeonsOnly, v -> config.lagDungeonsOnly = v);
				toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Time lost at run end", config.lagRunSummary, v -> config.lagRunSummary = v);
			}
			case TRAJECTORIES -> {
				if (!dev.stray.Edition.LEGIT) {
					y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Melee target", config.trajectoriesMelee, v -> config.trajectoriesMelee = v);
					y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Path lines", config.trajectoriesPath, v -> config.trajectoriesPath = v);
					y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Mage beam", config.trajectoriesMageBeam, v -> config.trajectoriesMageBeam = v);
					if (config.trajectoriesMageBeam) {
						y = slider(graphics, font, ix + 8, y, iw - 8, "Beam range", config.trajectoriesMageRange + " blocks", (config.trajectoriesMageRange - 5) / 55f,
							v -> config.trajectoriesMageRange = snapInt(5 + v * 55f, 5, 60, 1));
					}
					y = colorChoice(graphics, font, ix, y, iw, mouseX, mouseY, config.trajectoriesAccent, v -> config.trajectoriesAccent = v, config.trajectoriesRgb, PickerTarget.TRAJECTORIES);
					y = slider(graphics, font, ix, y, iw, "Outline width", config.trajectoriesWidth == 0f ? "Off" : String.format(Locale.ROOT, "%.1f", config.trajectoriesWidth), config.trajectoriesWidth / 8f, v -> config.trajectoriesWidth = Math.round(v * 16f) / 2f);
					y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Blurry haze", config.trajectoriesHaze, v -> config.trajectoriesHaze = v);
					if (config.trajectoriesHaze) {
						y = argbColor(graphics, font, ix, y, iw, mouseX, mouseY, "Haze colour", "trajectoriesHazeColor");
						y = slider(graphics, font, ix, y, iw, "Blur inside", config.trajectoriesHazeBlur == 0f ? "Off" : Math.round(config.trajectoriesHazeBlur * 100f) + "%", config.trajectoriesHazeBlur, v -> config.trajectoriesHazeBlur = Math.round(v * 20f) / 20f);
						slider(graphics, font, ix, y, iw, "Molten haze", config.trajectoriesHazeAmount == 0f ? "Off" : Math.round(config.trajectoriesHazeAmount * 100f) + "%", config.trajectoriesHazeAmount, v -> config.trajectoriesHazeAmount = Math.round(v * 20f) / 20f);
					}
				}
			}
			case HIT_FLASH -> {
				y = slider(graphics, font, ix, y, iw, "Strength", config.hitFlashStrength + "%", (config.hitFlashStrength - 20) / 80f,
					v -> config.hitFlashStrength = snapInt(20 + v * 80f, 20, 100, 5));
				colorChoice(graphics, font, ix, y, iw, mouseX, mouseY, config.hitFlashAccent, v -> config.hitFlashAccent = v, config.hitFlashRgb, PickerTarget.HIT_FLASH);
			}
			case KILL_BURST -> {
				String[] styles = dev.stray.client.visual.combat.KillBurst.STYLES;
				y = dropdown(graphics, font, ix, y, iw, mouseX, mouseY, "killburststyle", "Style", styles,
					Math.floorMod(config.killBurstStyle, styles.length), i -> config.killBurstStyle = i);
				y = slider(graphics, font, ix, y, iw, "Size", config.killBurstSize + "%", (config.killBurstSize - 50) / 150f,
					v -> config.killBurstSize = snapInt(50 + v * 150f, 50, 200, 5));
				colorChoice(graphics, font, ix, y, iw, mouseX, mouseY, config.killBurstAccent, v -> config.killBurstAccent = v, config.killBurstRgb, PickerTarget.KILL_BURST);
			}
			case SALVATION_BEAM -> {
				String[] styles = dev.stray.client.visual.combat.SalvationBeam.STYLES;
				y = dropdown(graphics, font, ix, y, iw, mouseX, mouseY, "beamstyle", "Style", styles,
					Math.floorMod(config.salvationBeamStyle, styles.length), i -> {
						config.salvationBeamStyle = i;
						dev.stray.client.visual.combat.SalvationBeam.show();
					});
				y = slider(graphics, font, ix, y, iw, "Thickness", config.salvationBeamWidth + "%", (config.salvationBeamWidth - 25) / 275f,
					v -> config.salvationBeamWidth = snapInt(25 + v * 275f, 25, 300, 5));
				colorChoice(graphics, font, ix, y, iw, mouseX, mouseY, config.salvationBeamAccent, v -> config.salvationBeamAccent = v, config.salvationBeamRgb, PickerTarget.SALVATION);
			}
			case HIT_SOUNDS -> {
				// Stray's sounds first, then the files in config/stray/hitsounds.
				java.util.List<String> labels = dev.stray.client.visual.combat.HitSoundFiles.labels();
				int builtIn = dev.stray.client.visual.combat.HitSounds.LABELS.length;
				java.util.List<String> files = dev.stray.client.visual.combat.HitSoundFiles.files();
				int picked = config.arrowHitSoundFile != null && files.contains(config.arrowHitSoundFile)
					? builtIn + files.indexOf(config.arrowHitSoundFile)
					: Math.floorMod(config.arrowHitSoundType, builtIn);
				y = dropdown(graphics, font, ix, y, iw, mouseX, mouseY, "hitsound", "Sound", labels.toArray(new String[0]), picked, i -> {
					if (i < builtIn) {
						config.arrowHitSoundType = i;
						config.arrowHitSoundFile = "";
					} else {
						config.arrowHitSoundFile = labels.get(i);
					}
					dev.stray.client.visual.combat.HitSounds.playChosen();
				});
				y = slider(graphics, font, ix, y, iw, "Volume", config.arrowHitVolume + "%", config.arrowHitVolume / 100f,
					v -> config.arrowHitVolume = snapInt(v * 100f, 0, 100, 5));
				y = clickButton(graphics, font, ix, y, iw, mouseX, mouseY, "Play", dev.stray.client.visual.combat.HitSounds::playChosen);
				y = clickButton(graphics, font, ix, y, iw, mouseX, mouseY, "Open hitsounds folder", dev.stray.client.visual.combat.HitSoundFiles::openFolder);
				clickButton(graphics, font, ix, y, iw, mouseX, mouseY, "Refresh (" + files.size() + (files.size() == 1 ? " file)" : " files)"),
					dev.stray.client.visual.combat.HitSoundFiles::refresh);
			}
			case SWING_TRAIL -> {
				y = slider(graphics, font, ix, y, iw, "Length", config.swingTrailLength + "%", (config.swingTrailLength - 50) / 150f,
					v -> config.swingTrailLength = snapInt(50 + v * 150f, 50, 200, 5));
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Glow", config.swingTrailGlow, v -> config.swingTrailGlow = v);
				colorChoice(graphics, font, ix, y, iw, mouseX, mouseY, config.swingTrailAccent, v -> config.swingTrailAccent = v, config.swingTrailRgb, PickerTarget.SWING_TRAIL);
			}
			case PLAYER_SIZE -> {
				String[] who = dev.stray.client.visual.PlayerSize.WHO;
				y = dropdown(graphics, font, ix, y, iw, mouseX, mouseY, "playersizewho", "Players", who,
					Math.floorMod(config.playerSizeWho, who.length), i -> config.playerSizeWho = i);
				float min = dev.stray.client.visual.PlayerSize.MIN;
				float span = dev.stray.client.visual.PlayerSize.MAX - min;
				y = slider(graphics, font, ix, y, iw, "Width", sizeText(config.playerSizeX), (config.playerSizeX - min) / span, v -> config.playerSizeX = snapSize(min + v * span));
				y = slider(graphics, font, ix, y, iw, "Height", sizeText(config.playerSizeY), (config.playerSizeY - min) / span, v -> config.playerSizeY = snapSize(min + v * span));
				y = slider(graphics, font, ix, y, iw, "Depth", sizeText(config.playerSizeZ), (config.playerSizeZ - min) / span, v -> config.playerSizeZ = snapSize(min + v * span));
				toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Upside down", config.playerSizeUpsideDown, v -> config.playerSizeUpsideDown = v);
			}
			case DIANA -> {
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Sphinx solver", config.sphinxSolver, v -> config.sphinxSolver = v);
				if (!dev.stray.Edition.LEGIT) {
					y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Auto answer", config.sphinxAutoAnswer, v -> config.sphinxAutoAnswer = v);
					y = slider(graphics, font, ix, y, iw, "Answer delay", config.sphinxDelayMs == 0 ? "None" : config.sphinxDelayMs + "ms", config.sphinxDelayMs / 1000f,
						v -> config.sphinxDelayMs = snapInt(v * 1000f, 0, 1000, 50));
				}
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Burrow guess", config.dianaGuess, v -> config.dianaGuess = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Line to guess", config.dianaGuessLine, v -> config.dianaGuessLine = v);
				y = bindRow(graphics, font, ix, y, iw, mouseX, mouseY, "Warp key", 33, OdinClicks.parseKey(config.dianaWarpKey));
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Warp title", config.dianaWarpTitle, v -> config.dianaWarpTitle = v);
				if (!dev.stray.Edition.LEGIT) {
					y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Auto warp", config.dianaAutoWarp, v -> config.dianaAutoWarp = v);
				}
				y = slider(graphics, font, ix, y, iw, "Warp difference", config.dianaWarpDiff + " blocks", config.dianaWarpDiff / 60f,
					v -> config.dianaWarpDiff = snapInt(v * 60f, 0, 60, 1));
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Don't warp if close", config.dianaWarpNotClose, v -> config.dianaWarpNotClose = v);
				for (dev.stray.client.diana.DianaWarp.Warp warp : dev.stray.client.diana.DianaWarp.WARPS) {
					String name = warp.name();
					y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Use " + warp.label() + " warp", config.dianaWarps.contains(name), v -> {
						config.dianaWarps.remove(name);
						if (v) {
							config.dianaWarps.add(name);
						}
					});
				}
			}
			case AUTO_HARP -> slider(graphics, font, ix, y, iw, "Timing offset", (config.autoHarpOffset > 0 ? "+" : "") + config.autoHarpOffset + "ms",
				(config.autoHarpOffset + 250) / 500f, v -> config.autoHarpOffset = snapInt(-250 + v * 500f, -250, 250, 5));
			case AUTO_I4 -> {
				y = slider(graphics, font, ix, y, iw, "Attack speed", dev.stray.client.dungeon.AutoI4.attackSpeedLabel(), config.autoI4AttackSpeed / 150f,
					v -> config.autoI4AttackSpeed = snapInt(v * 150f, 0, 150, 1));
				y = slider(graphics, font, ix, y, iw, "Aim speed", config.autoI4AimSpeed + "%", (config.autoI4AimSpeed - 50) / 150f,
					v -> config.autoI4AimSpeed = snapInt(50 + v * 150f, 50, 200, 5));
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Predictions", config.autoI4Predict, v -> config.autoI4Predict = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Hold right click", config.autoI4Hold, v -> config.autoI4Hold = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Humanize", config.autoI4Humanize, v -> config.autoI4Humanize = v);
				if (config.autoI4Humanize) {
					y = slider(graphics, font, ix + 8, y, iw - 8, "Overaim chance", config.autoI4Overaim + "%", config.autoI4Overaim / 100f,
						v -> config.autoI4Overaim = snapInt(v * 100f, 0, 100, 5));
					y = slider(graphics, font, ix + 8, y, iw - 8, "Reaction time", config.autoI4ReactionMs + "ms", config.autoI4ReactionMs / 400f,
						v -> config.autoI4ReactionMs = snapInt(v * 400f, 0, 400, 10));
				}
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Rod swap", config.autoI4Rod, v -> config.autoI4Rod = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Mask swap", config.autoI4Mask, v -> config.autoI4Mask = v);
				if (config.autoI4Rod && config.autoI4Mask) {
					y = dropdown(graphics, font, ix + 8, y, iw - 8, mouseX, mouseY, "i4order", "Swap order", dev.stray.client.dungeon.AutoI4.SWAP_ORDER,
						Math.floorMod(config.autoI4SwapOrder, 2), i -> config.autoI4SwapOrder = i);
				}
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Leap when done", config.autoI4Leap, v -> config.autoI4Leap = v);
				if (config.autoI4Leap) {
					y = toggle(graphics, font, ix + 8, y, iw - 8, mouseX, mouseY, "Leap to melody", config.autoI4LeapMelody, v -> config.autoI4LeapMelody = v);
					y = dropdown(graphics, font, ix + 8, y, iw - 8, mouseX, mouseY, "i4leapclass", "Leap priority", dev.stray.client.dungeon.AutoI4.LEAP_LABELS,
						Math.floorMod(config.autoI4LeapClass, 4), i -> config.autoI4LeapClass = i);
				}
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Highlight blocks", config.autoI4Highlight, v -> config.autoI4Highlight = v);
				if (config.autoI4Highlight) {
					y = colorChoice(graphics, font, ix + 8, y, iw - 8, mouseX, mouseY, config.autoI4Accent, v -> config.autoI4Accent = v, config.autoI4Rgb, PickerTarget.AUTO_I4);
				}
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Chat messages", config.autoI4Chat, v -> config.autoI4Chat = v);
				toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Time in party chat", config.autoI4Party, v -> config.autoI4Party = v);
			}
			case ALIGN_BOT -> {
				y = slider(graphics, font, ix, y, iw, "Delay", config.alignTriggerbotDelay + "ms", (config.alignTriggerbotDelay - 10) / 390f, v -> config.alignTriggerbotDelay = snapInt(10 + v * 390f, 10, 400, 5));
				toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Random spread", config.alignTriggerbotRandom, v -> config.alignTriggerbotRandom = v);
			}
			case SECRET_HITBOXES -> {
				if (!dev.stray.Edition.LEGIT) {
					y = dropdown(graphics, font, ix, y, iw, mouseX, mouseY, "hitboxmode", "Outline", dev.stray.client.dungeon.SecretHitboxes.MODES,
						config.secretHitboxMode, i -> config.secretHitboxMode = i);
					y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Dungeons only", config.secretHitboxesDungeonsOnly, v -> config.secretHitboxesDungeonsOnly = v);
					y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Levers", config.secretHitboxLever, v -> config.secretHitboxLever = v);
					if (config.secretHitboxLever) {
						y = slider(graphics, font, ix + 8, y, iw - 8, "Size", Math.round(config.secretHitboxLeverSize * 16f) + "/16", (config.secretHitboxLeverSize - 0.5f) / 0.5f,
							v -> config.secretHitboxLeverSize = Math.round((0.5f + v * 0.5f) * 16f) / 16f);
					}
					y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Buttons", config.secretHitboxButton, v -> config.secretHitboxButton = v);
					if (config.secretHitboxButton) {
						y = slider(graphics, font, ix + 8, y, iw - 8, "Size", Math.round(config.secretHitboxButtonSize * 16f) + "/16", (config.secretHitboxButtonSize - 0.375f) / 0.625f,
							v -> config.secretHitboxButtonSize = Math.round((0.375f + v * 0.625f) * 16f) / 16f);
					}
					y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Essence and key skulls", config.secretHitboxSkull, v -> config.secretHitboxSkull = v);
					toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Mushrooms", config.secretHitboxMushroom, v -> config.secretHitboxMushroom = v);
				}
			}
			case ETHERWARP_AIM -> {
				if (!dev.stray.Edition.LEGIT) {
					clickAction(graphics, font, ix, y, iw, "Open settings", () -> minecraft.gui.setScreen(new EtherwarpAimScreen(minecraft.gui.screen())));
				}
			}
			case AUTO_RAG -> {
				if (!dev.stray.Edition.LEGIT) {
					y = dropdown(graphics, font, ix, y, iw, mouseX, mouseY, "ragmode", "Swap with", dev.stray.client.dungeon.autoleap.AutoRag.MODES,
						config.autoRagMode, i -> config.autoRagMode = i);
					if (config.autoRagMode == 1) {
						dropdown(graphics, font, ix, y, iw, mouseX, mouseY, "ragloadout", "Loadout", dev.stray.client.dungeon.autoleap.AutoRag.LOADOUTS,
							config.autoRagLoadout, i -> config.autoRagLoadout = i);
					} else {
						dropdown(graphics, font, ix, y, iw, mouseX, mouseY, "ragwardrobe", "Wardrobe set", dev.stray.client.dungeon.autoleap.AutoRag.WARDROBE_SETS,
							config.autoRagWardrobe, i -> config.autoRagWardrobe = i);
					}
				}
			}
			case AUTO_CRIT -> {
				if (!dev.stray.Edition.LEGIT) {
					y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "No tick delays", config.autoCritNoDelay, v -> config.autoCritNoDelay = v, Feature.AUTO_CRIT);
					y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Debug: work anywhere", config.autoCritAnywhere, v -> config.autoCritAnywhere = v, Feature.AUTO_CRIT);
					y = dropdown(graphics, font, ix, y, iw, mouseX, mouseY, "critmode", "Swap with", dev.stray.client.dungeon.autoleap.AutoRag.MODES,
						config.autoCritMode, i -> config.autoCritMode = i);
					if (config.autoCritMode == 1) {
						dropdown(graphics, font, ix, y, iw, mouseX, mouseY, "critloadout", "Loadout", dev.stray.client.dungeon.autoleap.AutoRag.LOADOUTS,
							config.autoCritLoadout, i -> config.autoCritLoadout = i);
					} else {
						dropdown(graphics, font, ix, y, iw, mouseX, mouseY, "critwardrobe", "Monster Hunter set", dev.stray.client.dungeon.autoleap.AutoRag.WARDROBE_SETS,
							config.autoCritWardrobe, i -> config.autoCritWardrobe = i);
					}
				}
			}
			case THEMED_GUIS -> {
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Theme colour tooltip border", config.themedTooltipBorder, v -> config.themedTooltipBorder = v, Feature.THEMED_GUIS);
				y = dropdown(graphics, font, ix, y, iw, mouseX, mouseY, "tooltipstyle", "Tooltip style", dev.stray.client.render.TooltipFrames.LABELS,
					Math.floorMod(config.tooltipStyle, dev.stray.client.render.TooltipFrames.LABELS.length), i -> config.tooltipStyle = i);
				y = dropdown(graphics, font, ix, y, iw, mouseX, mouseY, "tooltipfrom", "Style from rarity", dev.stray.client.render.TooltipStyle.FROM_LABELS,
					Math.floorMod(config.tooltipStyleFrom, dev.stray.client.render.TooltipStyle.FROM_LABELS.length), i -> config.tooltipStyleFrom = i);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Animated style", config.tooltipStyleAnimated, v -> config.tooltipStyleAnimated = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Line under the name", config.tooltipStyleLine, v -> config.tooltipStyleLine = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Centred name", config.tooltipStyleCentered, v -> config.tooltipStyleCentered = v);
			}
			case THEMED_BOSS_BAR -> y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Use the boss's colour", config.themedBossBarBossColor, v -> config.themedBossBarBossColor = v, Feature.THEMED_BOSS_BAR);
			case TALISMAN_GUIDE -> y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Max tiers only", config.talismanGuideMaxTiers, v -> config.talismanGuideMaxTiers = v, Feature.TALISMAN_GUIDE);
			case CONTAINER_VALUE -> {
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "My inventory too", config.containerValueInventory, v -> config.containerValueInventory = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Outline hovered item", config.containerValueOutline, v -> config.containerValueOutline = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Leave out soulbound", config.containerValueNoSoulbound, v -> config.containerValueNoSoulbound = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Leave out cosmetics", config.containerValueNoCosmetics, v -> config.containerValueNoCosmetics = v);
				dropdown(graphics, font, ix, y, iw, mouseX, mouseY, "containervalue", "Value upgrades at", dev.stray.client.menu.ContainerValue.MODES,
					config.containerValueMode, i -> config.containerValueMode = i);
			}
			case STORAGE_OVERLAY -> {
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Big open page", config.storageOverlayBigPage, v -> config.storageOverlayBigPage = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Storage menu slots", config.storageOverlaySlots, v -> config.storageOverlaySlots = v);
				y = slider(graphics, font, ix, y, iw, "Columns", String.valueOf(config.storageOverlayColumns), (config.storageOverlayColumns - 1) / 5f,
					v -> config.storageOverlayColumns = 1 + Math.round(StrayConfig.clamp(v, 0f, 1f) * 5));
			}
			case AUTO_LEAP -> drawLeapPanel(graphics, font, ix, y, iw, mouseX, mouseY, true);
			case FAST_LEAP -> drawLeapPanel(graphics, font, ix, y, iw, mouseX, mouseY, false);
			case PARTY_STATS -> {
				y = clickRow(graphics, font, ix, y, iw, mouseX, mouseY, "Choose stats and pets", () -> minecraft.gui.setScreen(new PartyStatsScreen(minecraft.gui.screen())));
				slider(graphics, font, ix, y, iw, "Card stays", config.partyStatsSeconds + " s", (config.partyStatsSeconds - 3) / 27f, v -> config.partyStatsSeconds = 3 + Math.round(v * 27));
			}
			case CROSSHAIR -> {
				y = clickRow(graphics, font, ix, y, iw, mouseX, mouseY, "Draw crosshair", () -> minecraft.gui.setScreen(new CrosshairScreen(minecraft.gui.screen())));
				int maxScale = dev.stray.client.visual.Crosshair.MAX_SCALE;
				int maxOutline = dev.stray.client.visual.Crosshair.MAX_OUTLINE;
				y = slider(graphics, font, ix, y, iw, "Size", config.crosshairScale + "x", (config.crosshairScale - 1) / (maxScale - 1f), v -> config.crosshairScale = 1 + Math.round(v * (maxScale - 1)));
				y = slider(graphics, font, ix, y, iw, "Opacity", Math.round(config.crosshairOpacity * 100f) + "%", (config.crosshairOpacity - 0.05f) / 0.95f, v -> config.crosshairOpacity = Math.round(5f + v * 95f) / 100f);
				y = slider(graphics, font, ix, y, iw, "Outline", config.crosshairOutline == 0 ? "Off" : config.crosshairOutline + " px", config.crosshairOutline / (float) maxOutline, v -> config.crosshairOutline = Math.round(v * maxOutline));
				toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Invert what's behind it", config.crosshairInvert, v -> config.crosshairInvert = v);
			}
			case STAR_HAZE -> {
				y = argbColor(graphics, font, ix, y, iw, mouseX, mouseY, "Haze color", "starHazeColor");
				y = slider(graphics, font, ix, y, iw, "Blur inside", config.starHazeBlur == 0f ? "Off" : Math.round(config.starHazeBlur * 100f) + "%", config.starHazeBlur, v -> config.starHazeBlur = Math.round(v * 20f) / 20f);
				y = slider(graphics, font, ix, y, iw, "Molten haze", config.starHazeAmount == 0f ? "Off" : Math.round(config.starHazeAmount * 100f) + "%", config.starHazeAmount, v -> config.starHazeAmount = Math.round(v * 20f) / 20f);
				toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Through walls", config.starHazeThroughWalls, v -> config.starHazeThroughWalls = v);
			}
			case DOOR_ESP -> {
				y = argbColor(graphics, font, ix, y, iw, mouseX, mouseY, "Outline without key", "doorEspColor");
				y = argbColor(graphics, font, ix, y, iw, mouseX, mouseY, "Outline with key", "doorEspKeyColor");
				y = argbColor(graphics, font, ix, y, iw, mouseX, mouseY, "Blur without key", "doorEspBlurColor");
				y = argbColor(graphics, font, ix, y, iw, mouseX, mouseY, "Blur with key", "doorEspKeyBlurColor");
				y = slider(graphics, font, ix, y, iw, "Outline width", config.doorEspWidth == 0f ? "Off" : String.format(Locale.ROOT, "%.1f", config.doorEspWidth), config.doorEspWidth / 8f, v -> config.doorEspWidth = Math.round(v * 16f) / 2f);
				y = slider(graphics, font, ix, y, iw, "Blur inside", config.doorEspBlur == 0f ? "Off" : Math.round(config.doorEspBlur * 100f) + "%", config.doorEspBlur, v -> config.doorEspBlur = Math.round(v * 20f) / 20f);
				y = slider(graphics, font, ix, y, iw, "Molten haze", config.doorEspHaze == 0f ? "Off" : Math.round(config.doorEspHaze * 100f) + "%", config.doorEspHaze, v -> config.doorEspHaze = Math.round(v * 20f) / 20f);
				y = slider(graphics, font, ix, y, iw, "Edge glow", config.doorEspTint == 0f ? "Off" : Math.round(config.doorEspTint * 100f) + "%", config.doorEspTint, v -> config.doorEspTint = Math.round(v * 20f) / 20f);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Blood door", config.doorEspBlood, v -> config.doorEspBlood = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Doors not on the map yet", config.doorEspAll, v -> config.doorEspAll = v);
				toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Through walls", config.doorEspThroughWalls, v -> config.doorEspThroughWalls = v);
			}
			case SECRET_WAYPOINTS -> {
				if (!dev.stray.Edition.LEGIT) {
					for (dev.stray.client.dungeon.SecretWaypoints.Type type : dev.stray.client.dungeon.SecretWaypoints.Type.values()) {
						int bit = 1 << type.ordinal();
						y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, type.label, type.on(), v -> config.secretWaypointTypes ^= bit);
						if (type.on()) {
							y = argbColor(graphics, font, ix, y, iw, mouseX, mouseY, type.label + " outline", type.color);
							y = argbColor(graphics, font, ix, y, iw, mouseX, mouseY, type.label + " blur", type.blur);
						}
					}
				}
				y = slider(graphics, font, ix, y, iw, "Outline width", config.secretWaypointWidth == 0f ? "Off" : String.format(Locale.ROOT, "%.1f", config.secretWaypointWidth), config.secretWaypointWidth / 8f, v -> config.secretWaypointWidth = Math.round(v * 16f) / 2f);
				y = slider(graphics, font, ix, y, iw, "Blur inside", config.secretWaypointBlur == 0f ? "Off" : Math.round(config.secretWaypointBlur * 100f) + "%", config.secretWaypointBlur, v -> config.secretWaypointBlur = Math.round(v * 20f) / 20f);
				y = slider(graphics, font, ix, y, iw, "Molten haze", config.secretWaypointHaze == 0f ? "Off" : Math.round(config.secretWaypointHaze * 100f) + "%", config.secretWaypointHaze, v -> config.secretWaypointHaze = Math.round(v * 20f) / 20f);
				y = slider(graphics, font, ix, y, iw, "Edge glow", config.secretWaypointTint == 0f ? "Off" : Math.round(config.secretWaypointTint * 100f) + "%", config.secretWaypointTint, v -> config.secretWaypointTint = Math.round(v * 20f) / 20f);
				toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Through walls", config.secretWaypointThroughWalls, v -> config.secretWaypointThroughWalls = v);
			}
			case HUD_GLOW -> {
				int minSize = dev.stray.client.render.HudGlow.MIN_SIZE;
				int maxSize = dev.stray.client.render.HudGlow.MAX_SIZE;
				boolean two = config.hudGlowMode == dev.stray.client.render.HudGlow.TWO;
				y = dropdown(graphics, font, ix, y, iw, mouseX, mouseY, "hudglow", "Colour", dev.stray.client.render.HudGlow.COLORS,
					config.hudGlowMode, i -> config.hudGlowMode = i);
				if (config.hudGlowMode != 0) {
					y = argbColor(graphics, font, ix, y, iw, mouseX, mouseY, two ? "First colour" : "Glow colour", "hudGlowColor");
				}
				if (two) {
					y = argbColor(graphics, font, ix, y, iw, mouseX, mouseY, "Second colour", "hudGlowColor2");
				}
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Player HUD in its own colours", config.hudGlowStats, v -> config.hudGlowStats = v);
				y = slider(graphics, font, ix, y, iw, "Size", config.hudGlowSize + " px", (config.hudGlowSize - minSize) / (float) (maxSize - minSize), v -> config.hudGlowSize = minSize + Math.round(v * (maxSize - minSize)));
				y = slider(graphics, font, ix, y, iw, "Strength", Math.round(config.hudGlowStrength * 100f) + "%", (config.hudGlowStrength - 0.05f) / 0.95f, v -> config.hudGlowStrength = Math.round(5f + v * 95f) / 100f);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Breathing", config.hudGlowBreathe, v -> config.hudGlowBreathe = v);
				if (config.hudGlowBreathe || two) {
					slider(graphics, font, ix, y, iw, "Speed", String.format(Locale.ROOT, "%.2fx", config.hudGlowSpeed), (config.hudGlowSpeed - 0.25f) / 2.75f, v -> config.hudGlowSpeed = Math.round((0.25f + v * 2.75f) * 20f) / 20f);
				}
			}
			case PLAYER_HUD -> {
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Icons", config.playerHudIcons, v -> config.playerHudIcons = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Bar below", config.playerHudBar, v -> config.playerHudBar = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Show maximum", config.playerHudMax, v -> config.playerHudMax = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Pulse at low health", config.playerHudPulse, v -> config.playerHudPulse = v);
				y = pickGroup(graphics, font, ix, y, iw, mouseX, mouseY, "playerstats", "Stats", dev.stray.client.render.PlayerHud.LABELS,
					i -> (config.playerHudStats & 1 << i) != 0, i -> config.playerHudStats ^= 1 << i);
				for (dev.stray.client.render.PlayerHud.Stat stat : dev.stray.client.render.PlayerHud.Stat.values()) {
					if (!stat.on()) {
						continue;
					}
					y = argbColor(graphics, font, ix, y, iw, mouseX, mouseY, stat.label + " colour", stat.color);
					if (stat == dev.stray.client.render.PlayerHud.Stat.HEALTH) {
						y = argbColor(graphics, font, ix, y, iw, mouseX, mouseY, "Colour above max health", "playerHudOverhealColor");
					}
				}
				if (config.playerHudBar) {
					y = argbColor(graphics, font, ix, y, iw, mouseX, mouseY, "Lost part of the bar", "playerHudLostColor");
				}
				y = pickGroup(graphics, font, ix, y, iw, mouseX, mouseY, "playerhide", "Hide", dev.stray.client.render.PlayerHud.HIDE,
					i -> (config.playerHudHide & 1 << i) != 0, i -> config.playerHudHide ^= 1 << i);
			}
			case SCOREBOARD -> {
				y = dropdown(graphics, font, ix, y, iw, mouseX, mouseY, "scoreboardstyle", "Style", dev.stray.client.render.ScoreboardStrip.STYLES,
					config.scoreboardStyle, i -> config.scoreboardStyle = i);
				if (config.scoreboardStyle == 1) {
					y = dropdown(graphics, font, ix, y, iw, mouseX, mouseY, "scoreboardteam", "Dungeon team", dev.stray.client.render.ScoreboardStrip.TEAM,
						config.scoreboardStripTeam, i -> config.scoreboardStripTeam = i);
					y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Progress line", config.scoreboardStripProgress, v -> config.scoreboardStripProgress = v);
				}
				toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Hide lobby ID", config.hideLobbyId, v -> config.hideLobbyId = v);
			}
			case TERM_HIGHLIGHT -> {
				y = dropdown(graphics, font, ix, y, iw, mouseX, mouseY, "termhighlight", "Style", dev.stray.client.dungeon.TerminalHighlight.STYLES,
					config.terminalHighlightStyle, i -> config.terminalHighlightStyle = i);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Numbers", config.terminalHighlightNumbers, v -> config.terminalHighlightNumbers = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Shadow labels", config.terminalHighlightTags, v -> config.terminalHighlightTags = v);
				y = slider(graphics, font, ix, y, iw, "Tag size", config.terminalLabelScale + "%", (config.terminalLabelScale - 50) / 150f, v -> config.terminalLabelScale = snapInt(50 + v * 150f, 50, 200, 5));
				colorRow(graphics, font, ix, y, iw, mouseX, mouseY, "Color", config.terminalHighlightRgb, PickerTarget.TERM_HIGHLIGHT);
			}
			case M4_ALL -> {
				String outer = fieldScope;
				for (M4Part part : m4Parts()) {
					y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, part.title(), part.on().get(), part.set());
					if (part.feature() != null && part.on().get()) {
						// Each part keeps its own scope: several have a "Decimals" or "Style" row.
						fieldScope = part.feature().name();
						drawFeatureFields(graphics, font, mouseX, mouseY, ix + 8, y, iw - 8, part.feature());
						fieldScope = outer;
						y += part.feature().rows() * rowH();
					}
				}
			}
			case M4_BEAR -> {
				dev.stray.client.dungeon.m4.M4Config m4 = config.m4;
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Splits", m4.bearSplits, v -> m4.bearSplits = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Experimental timer", m4.bearExperimental, v -> m4.bearExperimental = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Show prediction", m4.bearExperimentalRender, v -> m4.bearExperimentalRender = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Smooth line", m4.bearSmoothLine, v -> m4.bearSmoothLine = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Timer in ticks", m4.bearShowTicks, v -> m4.bearShowTicks = v);
				y = slider(graphics, font, ix, y, iw, "Decimals", m4.bearDecimals + "", (m4.bearDecimals - 1) / 1.0f, v -> m4.bearDecimals = snapInt(1 + v * 1f, 1, 2, 1));
			}
			case M4_HIGHLIGHT -> {
				dev.stray.client.dungeon.m4.M4Config m4 = config.m4;
				y = cycle(graphics, font, ix, y, iw, mouseX, mouseY, "Style", () -> dev.stray.client.dungeon.m4.M4Config.STYLES[Math.floorMod(m4.highlightStyle, dev.stray.client.dungeon.m4.M4Config.STYLES.length)], () -> m4.highlightStyle = Math.floorMod(m4.highlightStyle + 1, dev.stray.client.dungeon.m4.M4Config.STYLES.length));
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Hide name tags", m4.highlightHideNametags, v -> m4.highlightHideNametags = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Hide highlighted mobs", m4.highlightHideMobs, v -> m4.highlightHideMobs = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Thorn", m4.highlightThorn, v -> m4.highlightThorn = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Thorn damage flash", m4.highlightThornFlash, v -> m4.highlightThornFlash = v);
				y = slider(graphics, font, ix, y, iw, "Flash ticks", m4.highlightFlashTicks + "", (m4.highlightFlashTicks - 1) / 79.0f, v -> m4.highlightFlashTicks = snapInt(1 + v * 79f, 1, 80, 1));
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Spirit Bear", m4.highlightBear, v -> m4.highlightBear = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Bear only on mage", m4.highlightBearOnlyMage, v -> m4.highlightBearOnlyMage = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "No bear interpolation", m4.highlightBearNoInterpolation, v -> m4.highlightBearNoInterpolation = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Wolves", m4.highlightWolves, v -> m4.highlightWolves = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Bats", m4.highlightBats, v -> m4.highlightBats = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Sheep", m4.highlightSheep, v -> m4.highlightSheep = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Cows", m4.highlightCows, v -> m4.highlightCows = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Chickens", m4.highlightChickens, v -> m4.highlightChickens = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Rabbits", m4.highlightRabbits, v -> m4.highlightRabbits = v);
			}
			case M4_WAYPOINTS -> {
				dev.stray.client.dungeon.m4.M4Config m4 = config.m4;
				y = cycle(graphics, font, ix, y, iw, mouseX, mouseY, "Style", () -> dev.stray.client.dungeon.m4.M4Config.STYLES[Math.floorMod(m4.waypointStyle, dev.stray.client.dungeon.m4.M4Config.STYLES.length)], () -> m4.waypointStyle = Math.floorMod(m4.waypointStyle + 1, dev.stray.client.dungeon.m4.M4Config.STYLES.length));
				if (!dev.stray.Edition.LEGIT) {
					y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Depth", m4.waypointDepth, v -> m4.waypointDepth = v);
				}
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Show on cgm4", m4.waypointsOnCgm4, v -> m4.waypointsOnCgm4 = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Show on M4Miku", m4.waypointsOnM4Miku, v -> m4.waypointsOnM4Miku = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Bear spawn", m4.bearSpawnWaypoint, v -> m4.bearSpawnWaypoint = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Bear spawn only on mage", m4.bearSpawnOnlyMage, v -> m4.bearSpawnOnlyMage = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Only while spawning", m4.bearSpawnOnlyWhenSpawning, v -> m4.bearSpawnOnlyWhenSpawning = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Bear spawn colours", m4.bearSpawnColors, v -> m4.bearSpawnColors = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Bow pickup", m4.bowPickupWaypoint, v -> m4.bowPickupWaypoint = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Bow only on tank", m4.bowPickupOnlyTank, v -> m4.bowPickupOnlyTank = v);
			}
			case M4_STUN -> {
				dev.stray.client.dungeon.m4.M4Config m4 = config.m4;
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "HUD", m4.stunHud, v -> m4.stunHud = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Only on healer", m4.stunOnlyHealer, v -> m4.stunOnlyHealer = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Stun helper", m4.stunHelper, v -> m4.stunHelper = v);
				y = slider(graphics, font, ix, y, iw, "Decimals", m4.stunDecimals + "", (m4.stunDecimals - 1) / 1.0f, v -> m4.stunDecimals = snapInt(1 + v * 1f, 1, 2, 1));
				y = slider(graphics, font, ix, y, iw, "Second stun offset", m4.stunSecondOffset + "", (m4.stunSecondOffset - 0) / 10.0f, v -> m4.stunSecondOffset = snapInt(0 + v * 10f, 0, 10, 1));
			}
			case M4_OVERKILL -> {
				dev.stray.client.dungeon.m4.M4Config m4 = config.m4;
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Hide zero", m4.overkillHideZero, v -> m4.overkillHideZero = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Prefixes", m4.overkillPrefixes, v -> m4.overkillPrefixes = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Compact", m4.overkillCompact, v -> m4.overkillCompact = v);
			}
			case M4_TITLES -> {
				dev.stray.client.dungeon.m4.M4Config m4 = config.m4;
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Hide Hypixel titles", m4.titlesHideDefault, v -> m4.titlesHideDefault = v);
				y = slider(graphics, font, ix, y, iw, "Duration", m4.titleDurationTicks + " ticks", (m4.titleDurationTicks - 1) / 199.0f, v -> m4.titleDurationTicks = snapInt(1 + v * 199f, 1, 200, 1));
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Bow missed", m4.titleMiss, v -> m4.titleMiss = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Bow picked up", m4.titlePickup, v -> m4.titlePickup = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Bow picked up (tank)", m4.titleTankPickup, v -> m4.titleTankPickup = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Shoot the bow", m4.titleDisintegrate, v -> m4.titleDisintegrate = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Stop killing", m4.titleBearTimer, v -> m4.titleBearTimer = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Bear spawned", m4.titleBearSpawned, v -> m4.titleBearSpawned = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Resume killing", m4.titleBearKilled, v -> m4.titleBearKilled = v);
			}
			case M4_MOBS -> {
				dev.stray.client.dungeon.m4.M4Config m4 = config.m4;
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Total", m4.mobTotal, v -> m4.mobTotal = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Cows", m4.mobCows, v -> m4.mobCows = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Sheep", m4.mobSheep, v -> m4.mobSheep = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Chickens", m4.mobChickens, v -> m4.mobChickens = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Bats", m4.mobBats, v -> m4.mobBats = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Wolves", m4.mobWolves, v -> m4.mobWolves = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Rabbits", m4.mobRabbits, v -> m4.mobRabbits = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Under Thorn", m4.mobUnderThorn, v -> m4.mobUnderThorn = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Rabbits in mid", m4.mobRabbitsInMid, v -> m4.mobRabbitsInMid = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Prefixes", m4.mobPrefixes, v -> m4.mobPrefixes = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Compact", m4.mobCompact, v -> m4.mobCompact = v);
			}
			case M4_DECOY -> {
				dev.stray.client.dungeon.m4.M4Config m4 = config.m4;
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Best decoy spot", m4.decoyBestSpot, v -> m4.decoyBestSpot = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Hide after bear 1", m4.decoyHideAfterB1, v -> m4.decoyHideAfterB1 = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Cave spot", m4.decoyCave, v -> m4.decoyCave = v);
				y = cycle(graphics, font, ix, y, iw, mouseX, mouseY, "Style", () -> dev.stray.client.dungeon.m4.M4Config.STYLES[Math.floorMod(m4.decoyStyle, dev.stray.client.dungeon.m4.M4Config.STYLES.length)], () -> m4.decoyStyle = Math.floorMod(m4.decoyStyle + 1, dev.stray.client.dungeon.m4.M4Config.STYLES.length));
				if (!dev.stray.Edition.LEGIT) {
					y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Depth", m4.decoyDepth, v -> m4.decoyDepth = v);
				}
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Only on berserk", m4.decoyOnlyBers, v -> m4.decoyOnlyBers = v);
			}
			case M4_TAC -> {
				dev.stray.client.dungeon.m4.M4Config m4 = config.m4;
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Timer HUD", m4.tacTimer, v -> m4.tacTimer = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Timer outside M4", m4.tacOutsideM4, v -> m4.tacOutsideM4 = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Print tac time", m4.tacPrint, v -> m4.tacPrint = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Print only on tank", m4.tacPrintOnlyTank, v -> m4.tacPrintOnlyTank = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Print to party chat", m4.tacPrintParty, v -> m4.tacPrintParty = v);
			}
			case M4_HIDE -> {
				dev.stray.client.dungeon.m4.M4Config m4 = config.m4;
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Crowd", m4.hideCrowd, v -> m4.hideCrowd = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Thorn", m4.hideThorn, v -> m4.hideThorn = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Sheep explosion", m4.hideSheepExplosion, v -> m4.hideSheepExplosion = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Chicken mines", m4.hideChickenMines, v -> m4.hideChickenMines = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Chicken lightning", m4.hideChickenLightning, v -> m4.hideChickenLightning = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Bear spawn", m4.hideBearSpawn, v -> m4.hideBearSpawn = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Bow drop", m4.hideBowDrop, v -> m4.hideBowDrop = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Bow pickup", m4.hideBowPickup, v -> m4.hideBowPickup = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Bow shot", m4.hideBowShot, v -> m4.hideBowShot = v);
			}
			case M4_STATS -> {
				dev.stray.client.dungeon.m4.M4Config m4 = config.m4;
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Stats menu", m4.extraStatsMenu, v -> m4.extraStatsMenu = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Run time", m4.extraStatsRunTime, v -> m4.extraStatsRunTime = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Last bear breakdown", m4.extraStatsLastBear, v -> m4.extraStatsLastBear = v);
			}
			case M4_SOUNDS -> {
				dev.stray.client.dungeon.m4.M4Config m4 = config.m4;
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Animals", m4.muteAnimals, v -> m4.muteAnimals = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Thorn", m4.muteThorn, v -> m4.muteThorn = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Misc sounds", m4.muteMisc, v -> m4.muteMisc = v);
			}
			case M4_OPTIMIZER -> {
				dev.stray.client.dungeon.m4.M4Config m4 = config.m4;
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Hide particles", m4.hideParticles, v -> m4.hideParticles = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Keep healer circle", m4.keepHealerCircle, v -> m4.keepHealerCircle = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Keep mage beam", m4.keepMageBeam, v -> m4.keepMageBeam = v);
				y = cycle(graphics, font, ix, y, iw, mouseX, mouseY, "NPCs", () -> new String[] {"All", "Relevant only", "None"}[Math.floorMod(m4.npcVisibility, new String[] {"All", "Relevant only", "None"}.length)], () -> m4.npcVisibility = Math.floorMod(m4.npcVisibility + 1, new String[] {"All", "Relevant only", "None"}.length));
				y = cycle(graphics, font, ix, y, iw, mouseX, mouseY, "NPC highlight", () -> new String[] {"None", "Relevant only", "All"}[Math.floorMod(m4.npcHighlight, new String[] {"None", "Relevant only", "All"}.length)], () -> m4.npcHighlight = Math.floorMod(m4.npcHighlight + 1, new String[] {"None", "Relevant only", "All"}.length));
				y = cycle(graphics, font, ix, y, iw, mouseX, mouseY, "NPC style", () -> dev.stray.client.dungeon.m4.M4Config.STYLES[Math.floorMod(m4.npcStyle, dev.stray.client.dungeon.m4.M4Config.STYLES.length)], () -> m4.npcStyle = Math.floorMod(m4.npcStyle + 1, dev.stray.client.dungeon.m4.M4Config.STYLES.length));
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Hide invisible armor stands", m4.hideInvisArmorStands, v -> m4.hideInvisArmorStands = v);
			}
			case M4_TRAJ -> {
				dev.stray.client.dungeon.m4.M4Config m4 = config.m4;
				y = cycle(graphics, font, ix, y, iw, mouseX, mouseY, "Style", () -> dev.stray.client.dungeon.m4.M4Config.STYLES[Math.floorMod(m4.trajectoryStyle, dev.stray.client.dungeon.m4.M4Config.STYLES.length)], () -> m4.trajectoryStyle = Math.floorMod(m4.trajectoryStyle + 1, dev.stray.client.dungeon.m4.M4Config.STYLES.length));
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Cows", m4.trajectoryCows, v -> m4.trajectoryCows = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Sheep", m4.trajectorySheep, v -> m4.trajectorySheep = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Chickens", m4.trajectoryChickens, v -> m4.trajectoryChickens = v);
			}
			case M4_RABBITS -> {
				dev.stray.client.dungeon.m4.M4Config m4 = config.m4;
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Rabbits in hutch", m4.rabbitsInHutch, v -> m4.rabbitsInHutch = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Hide empty hutch", m4.rabbitsHideEmptyHutch, v -> m4.rabbitsHideEmptyHutch = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Countdown HUD", m4.rabbitCountdown, v -> m4.rabbitCountdown = v);
				y = slider(graphics, font, ix, y, iw, "Decimals", m4.rabbitDecimals + "", (m4.rabbitDecimals - 1) / 1.0f, v -> m4.rabbitDecimals = snapInt(1 + v * 1f, 1, 2, 1));
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Show from boss start", m4.rabbitFromStart, v -> m4.rabbitFromStart = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Show after bear 1", m4.rabbitAfterB1, v -> m4.rabbitAfterB1 = v);
				y = slider(graphics, font, ix, y, iw, "Seconds before", m4.rabbitSecondsBefore + "s", (m4.rabbitSecondsBefore - 2) / 5.0f, v -> m4.rabbitSecondsBefore = snapInt(2 + v * 5f, 2, 7, 1));
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Hide zero", m4.rabbitHideZero, v -> m4.rabbitHideZero = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Ground mobs", m4.rabbitGroundMobs, v -> m4.rabbitGroundMobs = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Bats", m4.rabbitBats, v -> m4.rabbitBats = v);
			}
			case SMOOTH_HOTBAR -> slider(graphics, font, ix, y, iw, "Speed", Integer.toString(config.smoothHotbarSpeed), (config.smoothHotbarSpeed - 4) / 36f, v -> config.smoothHotbarSpeed = snapInt(4 + v * 36f, 4, 40, 1));
			case AUTO_HOTBAR -> {
				if (!dev.stray.Edition.LEGIT) {
					y = clickAction(graphics, font, ix, y, iw, "Edit triggers", () -> minecraft.gui.setScreen(new AutoHotbarScreen(minecraft.gui.screen())));
					y = slider(graphics, font, ix, y, iw, "Base delay", config.autoHotbarDelay + "ms", config.autoHotbarDelay / 500f, v -> config.autoHotbarDelay = snapInt(v * 500f, 0, 500, 5));
					y = slider(graphics, font, ix, y, iw, "Random delay", config.autoHotbarJitter + "ms", config.autoHotbarJitter / 100f, v -> config.autoHotbarJitter = snapInt(v * 100f, 0, 100, 1));
					y = slider(graphics, font, ix, y, iw, "Stop delay", config.autoHotbarStopDelay + "ms", config.autoHotbarStopDelay / 500f, v -> config.autoHotbarStopDelay = snapInt(v * 500f, 0, 500, 5));
					y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Swap without inventory", config.autoHotbarNoInventory, v -> config.autoHotbarNoInventory = v);
					y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Open inventory automatically", config.autoHotbarAutoInventory, v -> config.autoHotbarAutoInventory = v);
					y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Close inventory when done", config.autoHotbarAutoClose, v -> config.autoHotbarAutoClose = v);
					toggle(graphics, font, ix, y, iw, mouseX, mouseY, "HUD info", config.autoHotbarHud, v -> config.autoHotbarHud = v);
				}
			}
			case AUTO_LOADOUT -> {
				if (!dev.stray.Edition.LEGIT) {
					y = clickAction(graphics, font, ix, y, iw, "Edit triggers", () -> minecraft.gui.setScreen(new AutoLoadoutScreen(minecraft.gui.screen())));
					y = slider(graphics, font, ix, y, iw, "Base delay", config.autoLoadoutDelay + "ms", config.autoLoadoutDelay / 500f, v -> config.autoLoadoutDelay = snapInt(v * 500f, 0, 500, 5));
					slider(graphics, font, ix, y, iw, "Random delay", config.autoLoadoutJitter + "ms", config.autoLoadoutJitter / 300f, v -> config.autoLoadoutJitter = snapInt(v * 300f, 0, 300, 5));
				}
			}
			case AUTO_PET -> {
				if (!dev.stray.Edition.LEGIT) {
					y = clickAction(graphics, font, ix, y, iw, "Edit triggers", () -> minecraft.gui.setScreen(new AutoPetScreen(minecraft.gui.screen())));
					y = slider(graphics, font, ix, y, iw, "Base delay", config.autoPetDelay + "ms", config.autoPetDelay / 500f, v -> config.autoPetDelay = snapInt(v * 500f, 0, 500, 5));
					slider(graphics, font, ix, y, iw, "Random delay", config.autoPetJitter + "ms", config.autoPetJitter / 300f, v -> config.autoPetJitter = snapInt(v * 300f, 0, 300, 5));
				}
			}
			case RUN_SPLITS -> {
				// Blade Addons' brackets: tick time, or the lag (real minus tick time), or nothing.
				y = cycle(graphics, font, ix, y, iw, mouseX, mouseY, "Brackets",
					() -> config.runSplitsBest ? "Tick time" : config.runSplitsDiff ? "Lag" : "Off", () -> {
						if (config.runSplitsBest) {
							config.runSplitsBest = false;
							config.runSplitsDiff = true;
						} else if (config.runSplitsDiff) {
							config.runSplitsDiff = false;
						} else {
							config.runSplitsBest = true;
						}
					});
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Background", config.runSplitsPanel, v -> config.runSplitsPanel = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Estimated", config.runSplitsEstimated, v -> config.runSplitsEstimated = v);
				clickAction(graphics, font, ix, y, iw, "Reset personal bests", dev.stray.client.dungeon.RunSplits::clearBests);
			}
			case F7_TITLES -> {
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Crystals", config.f7CrystalTitles, v -> config.f7CrystalTitles = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Wither phases", config.f7WitherTitles, v -> config.f7WitherTitles = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Lightning timer", config.f7LightningTimer, v -> config.f7LightningTimer = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Terminal progress", config.f7TerminalTitles, v -> config.f7TerminalTitles = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Leaped", config.f7LeapCounter, v -> config.f7LeapCounter = v);
				toggle(graphics, font, ix, y, iw, mouseX, mouseY, "No backgrounds", config.f7NoBackgrounds, v -> config.f7NoBackgrounds = v);
			}
			case DUNGEON_MAP -> {
				String[] info = {"Checkmarks", "Secrets", "Room names", "Names + secrets", "Secrets + puzzles"};
				String[] names = {"Off", "Holding leap", "Always"};
				if (!dev.stray.Edition.LEGIT) {
					y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Streamproof", config.dungeonMapStreamproof, v -> config.dungeonMapStreamproof = v);
					y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Show unopened rooms", config.dungeonMapCheater, v -> config.dungeonMapCheater = v);
					if (config.dungeonMapCheater) {
						y = slider(graphics, font, ix, y, iw, "Undiscovered tint", config.dungeonMapUndiscoveredTint + "%", config.dungeonMapUndiscoveredTint / 100f, v -> config.dungeonMapUndiscoveredTint = snapInt(v * 100f, 0, 100, 1));
					}
				}
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Info under the map", config.dungeonMapInfo, v -> config.dungeonMapInfo = v);
				if (config.dungeonMapInfo) {
					// What "secrets left for 300 score" counts as done already.
					String[] assume = dev.stray.client.dungeon.map.DungeonScore.ASSUME;
					for (int i = 0; i < assume.length; i++) {
						int bit = 1 << i;
						y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "300 score: count " + assume[i].toLowerCase(Locale.ROOT) + " as done",
							(config.dungeonMapAssume & bit) != 0, v -> config.dungeonMapAssume ^= bit);
					}
				}
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Hide in boss", config.dungeonMapHideInBoss, v -> config.dungeonMapHideInBoss = v);
				y = cycle(graphics, font, ix, y, iw, mouseX, mouseY, "Checkmark style", () -> info[Math.floorMod(config.dungeonMapRoomInfo, info.length)], () -> config.dungeonMapRoomInfo = Math.floorMod(config.dungeonMapRoomInfo + 1, info.length));
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Center checkmark/text", config.dungeonMapCenterText, v -> config.dungeonMapCenterText = v);
				if (config.dungeonMapRoomInfo >= 2) {
					y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Limit room name size", config.dungeonMapLimitNames, v -> config.dungeonMapLimitNames = v);
				}
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Hide blood room text", config.dungeonMapHideBloodText, v -> config.dungeonMapHideBloodText = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Hide unknown room checkmark", config.dungeonMapHideQuestion, v -> config.dungeonMapHideQuestion = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Predict unopened 1x1s", config.dungeonMapPredict, v -> config.dungeonMapPredict = v);
				y = slider(graphics, font, ix, y, iw, "Text scale", config.dungeonMapTextScale + "%", (config.dungeonMapTextScale - 40) / 110f, v -> config.dungeonMapTextScale = snapInt(40 + v * 110f, 40, 150, 10));
				y = slider(graphics, font, ix, y, iw, "Checkmark scale", config.dungeonMapCheckmarkScale + "%", (config.dungeonMapCheckmarkScale - 30) / 120f, v -> config.dungeonMapCheckmarkScale = snapInt(30 + v * 120f, 30, 150, 10));
				y = slider(graphics, font, ix, y, iw, "Door width", String.valueOf(config.dungeonMapDoorWidth), (config.dungeonMapDoorWidth - 6) / 4f, v -> config.dungeonMapDoorWidth = snapInt(6 + v * 4f, 6, 10, 1));
				String[] styles = {"Stray", "NoammAddons"};
				y = cycle(graphics, font, ix, y, iw, mouseX, mouseY, "Style", () -> styles[Math.floorMod(config.dungeonMapStyle, 2)], () -> config.dungeonMapStyle = Math.floorMod(config.dungeonMapStyle + 1, 2));
				if (config.dungeonMapStyle == 1) {
					y = slider(graphics, font, ix, y, iw, "Border thickness", String.valueOf(config.dungeonMapBorderWidth), config.dungeonMapBorderWidth / 5f, v -> config.dungeonMapBorderWidth = snapInt(v * 5f, 0, 5, 1));
					y = argbColor(graphics, font, ix, y, iw, mouseX, mouseY, "Background", "dungeonMapBackground");
					y = argbColor(graphics, font, ix, y, iw, mouseX, mouseY, "Border", "dungeonMapBorderColor");
				}
				y = cycle(graphics, font, ix, y, iw, mouseX, mouseY, "Player names", () -> names[Math.floorMod(config.dungeonMapPlayerNames, names.length)], () -> config.dungeonMapPlayerNames = Math.floorMod(config.dungeonMapPlayerNames + 1, names.length));
				y = slider(graphics, font, ix, y, iw, "Head scale", config.dungeonMapHeadScale + "%", (config.dungeonMapHeadScale - 30) / 120f, v -> config.dungeonMapHeadScale = snapInt(30 + v * 120f, 30, 150, 10));
				y = slider(graphics, font, ix, y, iw, "Name scale", config.dungeonMapNameScale + "%", (config.dungeonMapNameScale - 30) / 120f, v -> config.dungeonMapNameScale = snapInt(30 + v * 120f, 30, 150, 10));
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Animate heads", config.dungeonMapAnimateHeads, v -> config.dungeonMapAnimateHeads = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Class head borders", config.dungeonMapClassBorders, v -> config.dungeonMapClassBorders = v);
				if (!config.dungeonMapClassBorders) {
					y = argbColor(graphics, font, ix, y, iw, mouseX, mouseY, "Head border", "dungeonMapHeadBorder");
				}
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Class name colours", config.dungeonMapClassNames, v -> config.dungeonMapClassNames = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Arrow for yourself", config.dungeonMapSelfArrow, v -> config.dungeonMapSelfArrow = v);
				if (config.dungeonMapSelfArrow) {
					y = argbColor(graphics, font, ix, y, iw, mouseX, mouseY, "Arrow colour", "dungeonMapArrowColor");
				}
				String[][] colors = {
					{"Unopened room", "dungeonMapColorUnopened"}, {"Blood room", "dungeonMapColorBlood"}, {"Fairy room", "dungeonMapColorFairy"},
					{"Rare room", "dungeonMapColorRare"}, {"Miniboss room", "dungeonMapColorMiniboss"}, {"Puzzle room", "dungeonMapColorPuzzle"},
					{"Trap room", "dungeonMapColorTrap"}, {"Normal room", "dungeonMapColorRoom"}, {"Entrance room", "dungeonMapColorEntrance"},
					{"Unopened door", "dungeonMapColorUnopenedDoor"}, {"Blood door", "dungeonMapColorBloodDoor"}, {"Wither door", "dungeonMapColorWitherDoor"},
					{"Opened wither door", "dungeonMapColorOpenWitherDoor"}, {"Normal door", "dungeonMapColorRoomDoor"}, {"Entrance door", "dungeonMapColorEntranceDoor"}
				};
				for (int i = 0; i < colors.length; i++) {
					float next = argbColor(graphics, font, ix, y, iw, mouseX, mouseY, colors[i][0], colors[i][1]);
					if (i < colors.length - 1) {
						y = next;
					}
				}
			}
			case TERMINALS -> {
				y = slider(graphics, font, ix, y, iw, "Scale", config.terminalScale + "%", (config.terminalScale - 50) / 150f, v -> config.terminalScale = snapInt(50 + v * 150f, 50, 200, 5));
				y = slider(graphics, font, ix, y, iw, "First click delay", config.terminalFirstClickDelay + " ticks", config.terminalFirstClickDelay / 8f, v -> config.terminalFirstClickDelay = snapInt(v * 8f, 0, 8, 1));
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Glow", config.terminalGlow, v -> config.terminalGlow = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Click sound", config.terminalClickSound, v -> config.terminalClickSound = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Hide title", config.terminalHideTitle, v -> config.terminalHideTitle = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Numbers: show numbers", config.terminalShowNumbers, v -> config.terminalShowNumbers = v);
				y = terminalColor(graphics, font, ix, y, iw, mouseX, mouseY, "Solution", "solution");
				y = terminalColor(graphics, font, ix, y, iw, mouseX, mouseY, "Numbers: 1st", "first");
				y = terminalColor(graphics, font, ix, y, iw, mouseX, mouseY, "Numbers: 2nd", "second");
				y = terminalColor(graphics, font, ix, y, iw, mouseX, mouseY, "Numbers: 3rd", "third");
				y = terminalColor(graphics, font, ix, y, iw, mouseX, mouseY, "Rubix: +", "plus");
				y = terminalColor(graphics, font, ix, y, iw, mouseX, mouseY, "Rubix: -", "minus");
				y = terminalColor(graphics, font, ix, y, iw, mouseX, mouseY, "Melody: column", "column");
				y = terminalColor(graphics, font, ix, y, iw, mouseX, mouseY, "Melody: marker", "marker");
				terminalColor(graphics, font, ix, y, iw, mouseX, mouseY, "Melody: button", "button");
			}
			case AUTO_DNA -> {
				if (!dev.stray.Edition.LEGIT) {
					y = slider(graphics, font, ix, y, iw, "Click delay", config.autoDnaClickDelay + "ms", (config.autoDnaClickDelay - 100) / 900f, v -> config.autoDnaClickDelay = snapInt(100 + v * 900f, 100, 1000, 10));
					y = slider(graphics, font, ix, y, iw, "Delay variety", config.autoDnaDelayVariety + "ms", config.autoDnaDelayVariety / 1000f, v -> config.autoDnaDelayVariety = snapInt(v * 1000f, 0, 1000, 10));
					y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Allow end columns", config.autoDnaAllowEnds, v -> config.autoDnaAllowEnds = v);
					y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Block close", config.autoDnaBlockClose, v -> config.autoDnaBlockClose = v);
					toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Middle click", config.autoDnaMiddleClick, v -> config.autoDnaMiddleClick = v);
				}
			}
			case AUTO_EXCAVATOR -> {
				if (!dev.stray.Edition.LEGIT) {
					y = slider(graphics, font, ix, y, iw, "Click delay", config.autoExcavatorDelay + "ms", (config.autoExcavatorDelay - 100) / 900f, v -> config.autoExcavatorDelay = snapInt(100 + v * 900f, 100, 1000, 10));
					y = slider(graphics, font, ix, y, iw, "Delay variety", config.autoExcavatorVariety + "ms", config.autoExcavatorVariety / 1000f, v -> config.autoExcavatorVariety = snapInt(v * 1000f, 0, 1000, 10));
					y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Go for fossils", config.autoExcavatorFossils, v -> config.autoExcavatorFossils = v);
					y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Dig for loot after", config.autoExcavatorLoot, v -> config.autoExcavatorLoot = v);
					y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Keep digging", config.autoExcavatorRepeat, v -> config.autoExcavatorRepeat = v);
					slider(graphics, font, ix, y, iw, "Close delay", config.autoExcavatorReopen + "ms", (config.autoExcavatorReopen - 300) / 2700f, v -> config.autoExcavatorReopen = snapInt(300 + v * 2700f, 300, 3000, 50));
				}
			}
			case CORPSE_ESP -> {
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Hide looted", config.corpseEspHideLooted, v -> config.corpseEspHideLooted = v);
				if (!dev.stray.Edition.LEGIT) {
					toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Through walls", config.corpseEspThroughWalls, v -> config.corpseEspThroughWalls = v);
				}
			}
			case TITANIUM -> {
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "All areas", config.titaniumEspAll, v -> config.titaniumEspAll = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Gemstone commissions", config.commissionEspGems, v -> config.commissionEspGems = v);
				y = cycle(graphics, font, ix, y, iw, mouseX, mouseY, "Style", () -> dev.stray.client.render.MiningWorldRenderer.styleLabel(config.titaniumEspStyle), () -> config.titaniumEspStyle = dev.stray.client.render.MiningWorldRenderer.nextStyle(config.titaniumEspStyle));
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Through walls", config.titaniumEspThroughWalls, v -> config.titaniumEspThroughWalls = v);
				y = slider(graphics, font, ix, y, iw, "Range", config.titaniumEspRange + "m", (config.titaniumEspRange - 24) / 56f, v -> config.titaniumEspRange = StrayConfig.clamp(24 + Math.round(v * 56f), 24, 80));
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Gem colours when visible", config.commissionEspGemColors, v -> config.commissionEspGemColors = v);
				y = argbColor(graphics, font, ix, y, iw, mouseX, mouseY, "In range colour", "commissionEspReachColor");
				y = colorRow(graphics, font, ix, y, iw, mouseX, mouseY, "Visible, out of range", config.titaniumEspRgb, PickerTarget.TITANIUM);
				if (!dev.stray.Edition.LEGIT) {
					argbColor(graphics, font, ix, y, iw, mouseX, mouseY, "Behind walls colour", "commissionEspHiddenColor");
				}
			}
			case GEMSTONE -> {
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Through walls", config.gemstoneEspThroughWalls, v -> config.gemstoneEspThroughWalls = v);
				y = cycle(graphics, font, ix, y, iw, mouseX, mouseY, "Style", () -> dev.stray.client.render.MiningWorldRenderer.styleLabel(config.gemstoneEspStyle), () -> config.gemstoneEspStyle = dev.stray.client.render.MiningWorldRenderer.nextStyle(config.gemstoneEspStyle));
				y = slider(graphics, font, ix, y, iw, "Range", config.gemstoneEspRange + "m", (config.gemstoneEspRange - 8) / 56f, v -> config.gemstoneEspRange = StrayConfig.clamp(8 + Math.round(v * 56f), 8, 64));
				y = slider(graphics, font, ix, y, iw, "Opacity", Math.round(config.gemstoneEspOpacity * 100f) + "%", (config.gemstoneEspOpacity - 0.05f) / 0.85f, v -> config.gemstoneEspOpacity = StrayConfig.clamp(0.05f + Math.round(v * 85f) / 100f, 0.05f, 0.9f));
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Gem colours when visible", config.gemstoneEspGemColors, v -> config.gemstoneEspGemColors = v);
				y = argbColor(graphics, font, ix, y, iw, mouseX, mouseY, "In range colour", "gemstoneEspReachColor");
				y = argbColor(graphics, font, ix, y, iw, mouseX, mouseY, "Visible, out of range", "gemstoneEspVisibleColor");
				if (!dev.stray.Edition.LEGIT) {
					y = argbColor(graphics, font, ix, y, iw, mouseX, mouseY, "Behind walls colour", "gemstoneEspHiddenColor");
				}
				dev.stray.client.mining.GemstoneTracker.Gem[] gems = dev.stray.client.mining.GemstoneTracker.Gem.values();
				String[] gemLabels = new String[gems.length];
				for (int i = 0; i < gems.length; i++) {
					gemLabels[i] = gems[i].label;
				}
				pickGroup(graphics, font, ix, y, iw, mouseX, mouseY, "gems", "Gemstones", gemLabels,
					i -> (config.gemstoneEspGems & gems[i].bit()) != 0, i -> config.gemstoneEspGems ^= gems[i].bit());
			}
			case CRYSTAL -> {
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Find in chat", config.crystalHollowsFindChat, v -> config.crystalHollowsFindChat = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Scan structures", config.crystalHollowsScan, v -> config.crystalHollowsScan = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Entrance zones", config.crystalHollowsEntrances, v -> config.crystalHollowsEntrances = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Through walls", config.crystalHollowsThroughWalls, v -> config.crystalHollowsThroughWalls = v);
				clickRow(graphics, font, ix, y, iw, mouseX, mouseY, "Dump coords", CrystalHollows::dumpChat);
			}
			case CH_MAP -> toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Waypoint names", config.crystalHollowsMapLabels, v -> config.crystalHollowsMapLabels = v);
			case INVENTORY -> {
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Minimal", config.inventoryHudMinimal, v -> config.inventoryHudMinimal = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Blur", config.inventoryHudBlur, v -> config.inventoryHudBlur = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Hotbar", config.inventoryHudHotbar, v -> config.inventoryHudHotbar = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Armor", config.inventoryHudArmor, v -> config.inventoryHudArmor = v);
				toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Item count", config.inventoryHudCount, v -> config.inventoryHudCount = v);
			}
			case HEALTH -> {
				y = cycle(graphics, font, ix, y, iw, mouseX, mouseY, "Style", () -> visuals.healthStyleLabel(), visuals::cycleHealthStyle);
				y = cycle(graphics, font, ix, y, iw, mouseX, mouseY, "Side", () -> visuals.healthSideLabel(), visuals::cycleHealthSide);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Through walls", visuals.healthThroughWalls, v -> visuals.healthThroughWalls = v);
				y = slider(graphics, font, ix, y, iw, "Range", visuals.healthRange + "m", (visuals.healthRange - 16) / 80f, v -> visuals.healthRange = StrayConfig.clamp(16 + Math.round(v * 80f), 16, 96));
				y = slider(graphics, font, ix, y, iw, "Width", String.format(java.util.Locale.ROOT, "%.1f", visuals.healthWidth), (visuals.healthWidth - 1f) / 5f, v -> visuals.healthWidth = StrayConfig.clamp(1f + v * 5f, 1f, 6f));
				y = colorRow(graphics, font, ix, y, iw, mouseX, mouseY, "Full", visuals.healthFullRgb, PickerTarget.HEALTH_FULL);
				colorRow(graphics, font, ix, y, iw, mouseX, mouseY, "Empty", visuals.healthEmptyRgb, PickerTarget.HEALTH_EMPTY);
			}
			case BOX -> {
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Through walls", visuals.boxThroughWalls, v -> visuals.boxThroughWalls = v);
				y = slider(graphics, font, ix, y, iw, "Range", visuals.boxRange + "m", (visuals.boxRange - 16) / 80f, v -> visuals.boxRange = StrayConfig.clamp(16 + Math.round(v * 80f), 16, 96));
				y = slider(graphics, font, ix, y, iw, "Line", String.format(java.util.Locale.ROOT, "%.1f", visuals.boxWidth), (visuals.boxWidth - 1f) / 5f, v -> visuals.boxWidth = StrayConfig.clamp(1f + v * 5f, 1f, 6f));
				y = slider(graphics, font, ix, y, iw, "Fill", Math.round(visuals.boxFill * 100) + "%", visuals.boxFill / 0.55f, v -> visuals.boxFill = StrayConfig.clamp(v * 0.55f, 0f, 0.55f));
				float colorEnd = colorRow(graphics, font, ix, y, iw, mouseX, mouseY, "Color", visuals.boxRgb, PickerTarget.BOX);
				if (visualsKind == EntityKind.STAR && !dev.stray.Edition.LEGIT) {
					float sy = toggle(graphics, font, ix, colorEnd, iw, mouseX, mouseY, "Streamproof", visuals.boxStreamproof, v -> visuals.boxStreamproof = v);
					if (visuals.boxStreamproof) {
						sy = cycle(graphics, font, ix, sy, iw, mouseX, mouseY, "Style", () -> visuals.boxStyleLabel(), visuals::cycleBoxStyle);
						sy = toggle(graphics, font, ix, sy, iw, mouseX, mouseY, "Dark outline", visuals.boxOutline, v -> visuals.boxOutline = v);
						sy = toggle(graphics, font, ix, sy, iw, mouseX, mouseY, "Name and health", visuals.boxName, v -> visuals.boxName = v);
						sy = toggle(graphics, font, ix, sy, iw, mouseX, mouseY, "Distance", visuals.boxDistance, v -> visuals.boxDistance = v);
						toggle(graphics, font, ix, sy, iw, mouseX, mouseY, "Tracer", visuals.boxTracer, v -> visuals.boxTracer = v);
					}
				}
			}
			case NAMETAGS -> {
				y = cycle(graphics, font, ix, y, iw, mouseX, mouseY, "Style", () -> visuals.nametagStyleLabel(), visuals::cycleNametagStyle);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Through walls", visuals.nametagThroughWalls, v -> visuals.nametagThroughWalls = v);
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Show distance", visuals.nametagDistance, v -> visuals.nametagDistance = v);
				y = slider(graphics, font, ix, y, iw, "Size", Math.round(visuals.nametagScale * 100) + "%", (visuals.nametagScale - 0.50f) / 1.50f, v -> visuals.nametagScale = StrayConfig.clamp(0.50f + v * 1.50f, 0.50f, 2.00f));
				y = slider(graphics, font, ix, y, iw, "Opacity", Math.round(visuals.nametagOpacity * 100) + "%", (visuals.nametagOpacity - 0.15f) / 0.85f, v -> visuals.nametagOpacity = StrayConfig.clamp(0.15f + v * 0.85f, 0.15f, 1f));
				slider(graphics, font, ix, y, iw, "Range", visuals.nametagRange + "m", (visuals.nametagRange - 64) / 192f, v -> visuals.nametagRange = StrayConfig.clamp(64 + Math.round(v * 192f), 64, 256));
			}
			case LOADOUTS -> {
				if (!dev.stray.Edition.LEGIT) {
					y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Custom GUI", config.loadoutsMenuEnabled, v -> config.loadoutsMenuEnabled = v);
					y = cycle(graphics, font, ix, y, iw, mouseX, mouseY, "Swap A", () -> config.loadoutSwapSlotALabel(), config::cycleLoadoutSwapSlotA);
					y = cycle(graphics, font, ix, y, iw, mouseX, mouseY, "Swap B", () -> config.loadoutSwapSlotBLabel(), config::cycleLoadoutSwapSlotB);
					if (config.loadoutSwapTri) {
						y = cycle(graphics, font, ix, y, iw, mouseX, mouseY, "Swap C", () -> config.loadoutSwapSlotCLabel(), config::cycleLoadoutSwapSlotC);
					}
					y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "TriSwap", config.loadoutSwapTri, v -> config.loadoutSwapTri = v);
					y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Hide default menu", config.loadoutHideDefault, v -> config.loadoutHideDefault = v);
					drawSlotKeybinds(graphics, font, ix, y, iw, mouseX, mouseY);
				}
			}
			case WARDROBE -> {
				if (!dev.stray.Edition.LEGIT) {
					y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Custom GUI", config.wardrobeMenuEnabled, v -> config.wardrobeMenuEnabled = v);
					drawSlotKeybinds(graphics, font, ix, y, iw, mouseX, mouseY);
				}
			}
			case ACCENT -> {
				y = cycle(graphics, font, ix, y, iw, mouseX, mouseY, "Preset", () -> accentPresetLabel(), this::cycleAccentPreset);
				y = colorRow(graphics, font, ix, y, iw, mouseX, mouseY, "Color", config.themeAccentRgb, PickerTarget.THEME);
				// One opacity for every Shadow panel: menus, screens, HUD and chat.
				float opacity = StrayConfig.clamp(config.shadowOpacity, 0.20f, 1f);
				y = slider(graphics, font, ix, y, iw, "Opacity", Math.round(opacity * 100) + "%", (opacity - 0.20f) / 0.80f, v -> {
					config.shadowOpacity = StrayConfig.clamp(0.20f + v * 0.80f, 0.20f, 1f);
					Theme.refresh();
				});
				toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Blur", config.shadowBlur, v -> config.shadowBlur = v);
			}
			case PANE -> {
				y = cycle(graphics, font, ix, y, iw, mouseX, mouseY, "Preset", () -> panePresetLabel(), this::cyclePanePreset);
				colorRow(graphics, font, ix, y, iw, mouseX, mouseY, "Color", config.themePaneRgb, PickerTarget.PANE);
			}
			case WINDOW -> {
				y = colorRow(graphics, font, ix, y, iw, mouseX, mouseY, "Glass", config.controlPaneRgb, PickerTarget.CONTROL);
				y = colorRow(graphics, font, ix, y, iw, mouseX, mouseY, "Pills", config.controlPillRgb, PickerTarget.PILL);
				slider(graphics, font, ix, y, iw, "Frost", Math.round(config.controlFrost * 100) + "%", config.controlFrost, v -> config.controlFrost = StrayConfig.clamp(v, 0f, 1f));
			}
			case SCALE -> chipRow(graphics, font, ix, y, iw, mouseX, mouseY, MenuScale.LABELS, MenuScale.index(), index -> {
				MenuScale.set(index);
			});
			case NICK -> drawNickFields(graphics, font, mouseX, mouseY, ix, y, iw);
			case SHORTCUTS -> {
				y = clickRow(graphics, font, ix, y, iw, mouseX, mouseY, "Edit shortcuts", () -> minecraft.gui.setScreen(new CommandShortcutScreen(minecraft.gui.screen())));
				toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Pass arguments", config.commandShortcutsPassArgs, v -> config.commandShortcutsPassArgs = v);
			}
			case CHAT_STACK -> {
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Only consecutive", config.chatStackConsecutive, v -> config.chatStackConsecutive = v);
				slider(graphics, font, ix, y, iw, "Stack time", config.chatStackSeconds + "s", (config.chatStackSeconds - 1) / 119f,
					v -> config.chatStackSeconds = 1 + Math.round(StrayConfig.clamp(v, 0f, 1f) * 119));
			}
			case CHEST_LOOT -> {
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Hide junk chests", config.compactChestHideJunk, v -> config.compactChestHideJunk = v);
				slider(graphics, font, ix, y, iw, "Below powder", String.format(java.util.Locale.ROOT, "%,d", config.compactChestMinPowder), config.compactChestMinPowder / 10000f,
					v -> config.compactChestMinPowder = Math.round(StrayConfig.clamp(v, 0f, 1f) * 100) * 100);
			}
			case VISUAL_WORDS -> {
				y = clickRow(graphics, font, ix, y, iw, mouseX, mouseY, "Edit words", () -> minecraft.gui.setScreen(new VisualWordsScreen(minecraft.gui.screen())));
				y = toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Match case", config.visualWordsMatchCase, v -> config.visualWordsMatchCase = v);
				toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Whole words only", config.visualWordsWhole, v -> config.visualWordsWhole = v);
			}
			case CHAT_FILTER -> {
				y = clickRow(graphics, font, ix, y, iw, mouseX, mouseY, "Edit filters", () -> minecraft.gui.setScreen(new ChatFilterScreen(minecraft.gui.screen())));
				toggle(graphics, font, ix, y, iw, mouseX, mouseY, "Ignore color codes", config.chatFilterIgnoreColors, v -> config.chatFilterIgnoreColors = v);
			}
			case COMMAND_KEYS -> {
				y = clickRow(graphics, font, ix, y, iw, mouseX, mouseY, "Edit command keys", () -> minecraft.gui.setScreen(new CommandKeysScreen(minecraft.gui.screen())));
				int keyCount = config.commandKeys == null ? 0 : config.commandKeys.size();
				hint(graphics, font, ix, y, iw, keyCount == 0 ? "No keys yet" : keyCount + (keyCount == 1 ? " key" : " keys") + " set · /stray keys");
			}
			case COSMETICS -> {
				y = clickRow(graphics, font, ix, y, iw, mouseX, mouseY, "Open cosmetics", () -> minecraft.gui.setScreen(new CosmeticsScreen(minecraft.gui.screen())));
				hint(graphics, font, ix, y, iw, "Skin, cape, wings, chest · live for Stray users");
			}
			case CAPE -> drawCapeFields(graphics, font, mouseX, mouseY, ix, y, iw);
			case SKIN -> {
				y = hint(graphics, font, ix, y, iw, dev.stray.client.visual.CustomSkin.status());
				y = clickButton(graphics, font, ix, y, iw, mouseX, mouseY, "Choose skin (PNG)", dev.stray.client.visual.CustomSkin::pick);
				y = chipRow(graphics, font, ix, y, iw, mouseX, mouseY, new String[]{"Steve (wide)", "Alex (slim)"}, config.skinSlim ? 1 : 0, i -> config.skinSlim = i == 1);
				clickButton(graphics, font, ix, y, iw, mouseX, mouseY, "Remove skin", dev.stray.client.visual.CustomSkin::clear);
			}
		}
		fieldScope = previousScope;
	}

	private float clickerHand(
		GuiGraphicsExtractor graphics,
		Font font,
		float x,
		float y,
		float w,
		int mouseX,
		int mouseY,
		String label,
		boolean enabled,
		Consumer<Boolean> setEnabled,
		float cps,
		Consumer<Float> setCps,
		int bindWhich,
		InputConstants.Key key
	) {
		float split = Math.min(w * 0.46f, w - 72f);
		toggle(graphics, font, x, y, split, mouseX, mouseY, label, enabled, setEnabled);
		slider(graphics, font, x + split + 4, y, Math.max(48f, w - split - 4), "CPS", cpsLabel(cps), (cps - 3.0f) / 12.0f, setCps);
		return bindRow(graphics, font, x, y + rowH(), w, mouseX, mouseY, "Bind", bindWhich, key);
	}

	private float drawCursorReset(GuiGraphicsExtractor graphics, Font font, float x, float y, float w, int mouseX, int mouseY) {
		StrayConfig config = StrayConfig.get();
		y = toggle(graphics, font, x, y, w, mouseX, mouseY, "No cursor reset", config.noCursorReset, v -> config.noCursorReset = v);
		y = toggle(graphics, font, x, y, w, mouseX, mouseY, "Skip leap menus", config.noCursorResetSkipLeap, v -> config.noCursorResetSkipLeap = v);
		int timeout = Math.round(StrayConfig.clamp(config.noCursorResetTimeout, 0, 1000) / 10f) * 10;
		return slider(graphics, font, x, y, w, "Unhook", timeout + " ms", timeout / 1000f, v -> {
			config.noCursorResetTimeout = Math.round(v * 100f) * 10;
			UnloadState.markDirty();
		});
	}

	private float drawMenuKeybinds(
		GuiGraphicsExtractor graphics,
		Font font,
		float x,
		float y,
		float w,
		int mouseX,
		int mouseY
	) {
		StrayConfig config = StrayConfig.get();
		y = bindRow(graphics, font, x, y, w, mouseX, mouseY, "Open menu", 3, OdinClicks.parseKey(config.openGuiKey));
		y = bindRow(graphics, font, x, y, w, mouseX, mouseY, "Loadouts", 4, OdinClicks.parseKey(config.openLoadoutsKey));
		y = bindRow(graphics, font, x, y, w, mouseX, mouseY, "Swap loadouts", 13, OdinClicks.parseKey(config.loadoutSwapKey));
		y = bindRow(graphics, font, x, y, w, mouseX, mouseY, "Wardrobe", 5, OdinClicks.parseKey(config.openWardrobeKey));
		y = bindRow(graphics, font, x, y, w, mouseX, mouseY, "Profile", 7, OdinClicks.parseKey(config.openProfileKey));
		y = bindRow(graphics, font, x, y, w, mouseX, mouseY, "Chat peek", 11, OdinClicks.parseKey(config.chatPeekKey));
		y = bindRow(graphics, font, x, y, w, mouseX, mouseY, "Empty bag", 14, OdinClicks.parseKey(config.emptyVacuumKey));
		return bindRow(graphics, font, x, y, w, mouseX, mouseY, "Pest plot", 15, OdinClicks.parseKey(config.pestPlotKey));
	}

	private float drawSlotKeybinds(
		GuiGraphicsExtractor graphics,
		Font font,
		float x,
		float y,
		float w,
		int mouseX,
		int mouseY
	) {
		StrayConfig config = StrayConfig.get();
		for (int i = 0; i < 9; i++) {
			y = bindRow(graphics, font, x, y, w, mouseX, mouseY, "Slot " + (i + 1), 20 + i, OdinClicks.parseKey(config.menuSlotKey(i)));
		}
		return y;
	}

	private float bindRow(
		GuiGraphicsExtractor graphics,
		Font font,
		float x,
		float y,
		float w,
		int mouseX,
		int mouseY,
		String label,
		int which,
		InputConstants.Key key
	) {
		float row = rowH();
		boolean listening = bindListen == which;
		String inner = listening ? "..." : OdinClicks.keyLabel(key);
		String value = "[ " + inner + " ]";
		float valueWidth = GuiDraw.menuWidth(font, value);
		float chipW = valueWidth + 8;
		float chipH = Math.min(row - 2f, controlCenter() ? 16f : 14f);
		float chipX = x + w - chipW;
		float chipY = y + (row - chipH) * 0.5f;
		boolean hovered = GuiDraw.hovered(mouseX, mouseY, chipX, y, chipW, row);
		float hot = anim("bind-" + which, hovered || listening ? 1f : 0f);
		if (hot > 0.02f) {
			GuiDraw.rounded(graphics, chipX, chipY, chipW, chipH, 4, Anim.fade(Theme.CARD_HOVER, hot));
		}
		float labelY = GuiDraw.middle(y, row);
		GuiDraw.menu(graphics, font, label, x + 1, labelY, ink());
		GuiDraw.menu(graphics, font, value, chipX + 4, labelY, Theme.ACCENT);
		hits.add(new Hit(chipX, y, chipW, row, () -> bindListen = which));
		return y + row;
	}

	private static String cpsLabel(float cps) {
		return String.format(java.util.Locale.ROOT, "%.1f", cps);
	}

	private static float snapCps(float value) {
		return Math.round(StrayConfig.clamp(value, 3.0f, 15.0f) * 2f) / 2f;
	}

	/** "Use accent colour", and the colour picker under it when that is off. Returns the next y. */
	private float colorChoice(GuiGraphicsExtractor graphics, Font font, float x, float y, float w, int mouseX, int mouseY,
			boolean accent, Consumer<Boolean> setAccent, int rgb, PickerTarget target) {
		y = toggle(graphics, font, x, y, w, mouseX, mouseY, "Use accent colour", accent, setAccent);
		if (!accent) {
			y = colorRow(graphics, font, x, y, w, mouseX, mouseY, "Colour", rgb == 0 ? 0xFF6A3D : rgb, target);
		}
		return y;
	}

	private static String sizeText(float size) {
		return Math.round(size * 100f) + "%";
	}

	/** A player size, on 5 % steps. */
	private static float snapSize(float size) {
		float min = dev.stray.client.visual.PlayerSize.MIN;
		float max = dev.stray.client.visual.PlayerSize.MAX;
		return Math.max(min, Math.min(max, Math.round(size * 20f) / 20f));
	}

	/** The lag tracker's threshold, kept in range. */
	private static final class LagTrackerUi {
		static int ms() {
			return dev.stray.client.dungeon.LagTracker.clampMs(StrayConfig.get().lagThresholdMs);
		}
	}

	private static int snapInt(float value, int min, int max, int step) {
		int snapped = Math.round(value / step) * step;
		return Math.max(min, Math.min(max, snapped));
	}

	private void captureBind(InputConstants.Key key) {
		StrayConfig config = StrayConfig.get();
		String name = OdinClicks.keyName(key);
		switch (bindListen) {
			case 1 -> config.autoClickerLeftKey = name;
			case 2 -> config.autoClickerRightKey = name;
			case 3 -> config.openGuiKey = name;
			case 4 -> config.openLoadoutsKey = name;
			case 5 -> config.openWardrobeKey = name;
			case 7 -> config.openProfileKey = name;
			case 11 -> config.chatPeekKey = name;
			case 13 -> config.loadoutSwapKey = name;
			case 14 -> config.emptyVacuumKey = name;
			case 15 -> config.pestPlotKey = name;
			case 30 -> config.routeNextKey = name;
			case 31 -> config.routePrevKey = name;
			case 32 -> config.routeAddKey = name;
			case 33 -> config.dianaWarpKey = name;
			case 16 -> config.freecamKey = name;
			case 17 -> config.editorKey = name;
			case 20, 21, 22, 23, 24, 25, 26, 27, 28 -> config.setMenuSlotKey(bindListen - 20, name);
		}
		bindListen = 0;
		config.save();
		UnloadState.markDirty();
		StrayClient.syncMenuBindEdges();
	}

	private float cycle(GuiGraphicsExtractor graphics, Font font, float x, float y, float w, int mouseX, int mouseY, String label, java.util.function.Supplier<String> current, Runnable next) {
		if (SignatureMenu.drawing()) {
			// Panels and Stray: never a value that steps on click; the choices open as a dropdown. They're
			// found once, the first time it opens, by stepping through them back to the start.
			String key = "pcyc/" + fieldScope + "/" + label;
			String now = current.get();
			String[] options = uidCycleOptions.get(key);
			if (options == null && key.equals(dropdownOpen)) {
				options = uidProbe(current, next);
				if (options == null) {
					dropdownOpen = null;
				} else {
					uidCycleOptions.put(key, options);
				}
			}
			String[] shown = options != null ? options : new String[] {now};
			int selected = java.util.Arrays.asList(shown).indexOf(now);
			String[] finalOptions = shown;
			return dropdown(graphics, font, x, y, w, mouseX, mouseY, key, label, shown, Math.max(0, selected), index -> {
				if (finalOptions.length < 2) {
					return;
				}
				int from = java.util.Arrays.asList(finalOptions).indexOf(current.get());
				int steps = Math.floorMod(index - Math.max(0, from), finalOptions.length);
				for (int i = 0; i < steps; i++) {
					next.run();
				}
				UnloadState.markDirty();
			});
		}
		String value = current.get();
		float row = rowH();
		boolean hovered = GuiDraw.hovered(mouseX, mouseY, x, y, w, row);
		if (hovered) {
			GuiDraw.rounded(graphics, x - 3, y, w + 6, row, 6, 0x08FFFFFF);
		}
		float labelY = GuiDraw.middle(y, row);
		GuiDraw.menu(graphics, font, label, x + 1, labelY, ink());
		int valueWidth = GuiDraw.menuWidth(font, value);
		GuiDraw.menu(graphics, font, value, x + w - valueWidth, labelY, Theme.ACCENT);
		hits.add(new Hit(x, y, w, row, next));
		return y + row;
	}

	/**
	 * Dropdown: the row shows the current value and a chevron. Clicking it slides
	 * the options open underneath; picking one closes it again.
	 */
	private float dropdown(
		GuiGraphicsExtractor graphics,
		Font font,
		float x,
		float y,
		float w,
		int mouseX,
		int mouseY,
		String key,
		String label,
		String[] options,
		int selected,
		java.util.function.IntConsumer pick
	) {
		float row = rowH();
		boolean open = key.equals(dropdownOpen);
		float t = dropdownT.getOrDefault(key, 0f);
		if (SignatureMenu.drawing()) {
			t = SignatureLook.exp(t, open ? 1f : 0f, 18f, dt);
		} else {
			t = Anim.exp(t, open ? 1f : 0f, 18f, dt);
			if (!StrayConfig.get().uiAnimations) {
				t = open ? 1f : 0f;
			}
		}
		if (t <= 0.001f && !open) {
			dropdownT.remove(key);
		} else {
			dropdownT.put(key, t);
		}
		if (SignatureMenu.drawing()) {
			return signatureDropdown(graphics, font, x, y, w, mouseX, mouseY, key, label, options, selected, pick, row, open, t);
		}
		boolean hovered = GuiDraw.hovered(mouseX, mouseY, x, y, w, row);
		if (hovered || t > 0.01f) {
			GuiDraw.rounded(graphics, x - 3, y, w + 6, row, 6, hovered ? 0x10FFFFFF : 0x08FFFFFF);
		}
		float labelY = GuiDraw.middle(y, row);
		GuiDraw.menu(graphics, font, label, x + 1, labelY, ink());
		String value = selected >= 0 && selected < options.length ? options[selected] : "";
		float chevW = 7f;
		float chevX = x + w - chevW - 1f;
		chevron(graphics, chevX, y + row * 0.5f, chevW, t, Theme.ACCENT);
		int valueWidth = GuiDraw.menuWidth(font, value);
		GuiDraw.menu(graphics, font, value, chevX - 5f - valueWidth, labelY, Theme.ACCENT);
		hits.add(new Hit(x, y, w, row, () -> dropdownOpen = key.equals(dropdownOpen) ? null : key));
		float bottom = y + row;
		if (t <= 0.01f) {
			dropdownH.remove(key);
			return bottom;
		}
		float itemH = Math.max(12f, row - 2f);
		float listH = options.length * itemH + 4f;
		float shownH = listH * t;
		dropdownH.put(key, shownH);
		float listX = x - 3f;
		float listW = w + 6f;
		GuiDraw.rounded(graphics, listX, bottom, listW, shownH, 6, Anim.fade(0x20FFFFFF, t));
		for (int i = 0; i < options.length; i++) {
			float iy = bottom + 2f + i * itemH;
			if (iy + itemH > bottom + shownH + 0.5f) {
				break;
			}
			boolean on = i == selected;
			boolean hot = GuiDraw.hovered(mouseX, mouseY, listX, iy, listW, itemH);
			if (hot) {
				GuiDraw.rounded(graphics, listX + 2f, iy, listW - 4f, itemH, 5, Anim.fade(0x18FFFFFF, t));
			}
			if (on) {
				GuiDraw.circle(graphics, x + 4f, iy + itemH * 0.5f, 1.8f, Anim.fade(Theme.ACCENT, t));
			}
			GuiDraw.menu(graphics, font, options[i], x + 10f, GuiDraw.middle(iy, itemH), Anim.fade(on ? Theme.ACCENT : ink(), t));
			int index = i;
			if (open) {
				hits.add(new Hit(listX, iy, listW, itemH, () -> {
					pick.accept(index);
					dropdownOpen = null;
					Theme.refresh();
					UnloadState.markDirty();
				}));
			}
		}
		return bottom + shownH;
	}

	/**
	 * Stray look: the label on the left, a field with the value and a chevron on the right; the
	 * options drop out of the field in a bordered list as it opens.
	 */
	private float signatureDropdown(GuiGraphicsExtractor graphics, Font font, float x, float y, float w, int mouseX, int mouseY, String key, String label, String[] options, int selected, java.util.function.IntConsumer pick, float row, boolean open, float t) {
		float labelY = GuiDraw.middle(y, row);
		GuiDraw.menu(graphics, font, label, x + 1, labelY, ink());
		String value = selected >= 0 && selected < options.length ? options[selected] : "";
		int widest = 0;
		for (String option : options) {
			widest = Math.max(widest, GuiDraw.menuWidth(font, option));
		}
		float fw = Math.min(w * 0.6f, Math.max(56f, widest + 24f));
		float fx = x + w - fw;
		float fh = Math.min(row - 2f, 14f);
		float fy = y + (row - fh) / 2f;
		boolean hovered = GuiDraw.hovered(mouseX, mouseY, fx, y, fw, row);
		SignatureLook.field(graphics, fx, fy, fw, fh, hovered, open || t > 0.5f);
		GuiDraw.menu(graphics, font, GuiDraw.ellipsize(font, value, fw - 20f, false), fx + 6f, GuiDraw.middle(fy, fh), Theme.TEXT);
		chevron(graphics, fx + fw - 12f, fy + fh * 0.5f, 6f, t, open ? SignatureLook.accent() : Theme.MUTED);
		hits.add(new Hit(fx, y, fw, row, () -> dropdownOpen = key.equals(dropdownOpen) ? null : key));
		float bottom = y + row;
		if (t <= 0.01f) {
			dropdownH.remove(key);
			return bottom;
		}
		float itemH = 13f;
		float listH = options.length * itemH + 4f;
		float shownH = listH * t;
		dropdownH.put(key, shownH + 2f);
		float ly = fy + fh + 2f;
		float was = GuiDraw.alphaScale;
		GuiDraw.alphaScale = was * Math.min(1f, t * 1.4f);
		GuiDraw.roundedFine(graphics, fx, ly, fw, shownH, SignatureLook.CONTROL_R, SignatureLook.RAISED);
		GuiDraw.hairline(graphics, fx, ly, fw, shownH, SignatureLook.CONTROL_R, SignatureLook.LINE);
		for (int i = 0; i < options.length; i++) {
			float iy = ly + 2f + i * itemH;
			if (iy + itemH > ly + shownH + 0.5f) {
				break;
			}
			boolean on = i == selected;
			boolean hot = GuiDraw.hovered(mouseX, mouseY, fx, iy, fw, itemH);
			if (hot) {
				GuiDraw.roundedFine(graphics, fx + 2f, iy, fw - 4f, itemH, 2f, SignatureLook.PICKED);
			}
			GuiDraw.menu(graphics, font, GuiDraw.ellipsize(font, options[i], fw - 12f, false), fx + 6f, GuiDraw.middle(iy, itemH), on ? SignatureLook.accent() : hot ? Theme.TEXT : Theme.MUTED);
			int index = i;
			if (open) {
				hits.add(new Hit(fx, iy, fw, itemH, () -> {
					pick.accept(index);
					dropdownOpen = null;
					Theme.refresh();
					UnloadState.markDirty();
				}));
			}
		}
		GuiDraw.alphaScale = was;
		return bottom + shownH + 2f;
	}

	/**
	 * A list where any number of options can be on: a header that folds it, then a row per option,
	 * with a bar on its left and its name in the accent colour while it is on.
	 */
	private float pickGroup(
		GuiGraphicsExtractor graphics,
		Font font,
		float x,
		float y,
		float w,
		int mouseX,
		int mouseY,
		String key,
		String label,
		String[] options,
		java.util.function.IntPredicate on,
		java.util.function.IntConsumer flip
	) {
		boolean signature = SignatureMenu.drawing();
		// The menu search reads the option names from here, folded or not.
		boolean collecting = GuiDraw.recorder != null;
		boolean open = collecting || !foldedGroups.contains(key);
		float t = collecting ? 1f : anim("group-" + fieldScope + "/" + key, open ? 1f : 0f);
		if (!signature && !StrayConfig.get().uiAnimations) {
			t = open ? 1f : 0f;
		}
		float row = rowH();
		float boxX = x - 3f;
		float boxW = w + 6f;
		float shownH = options.length * row * t;
		float boxH = row + shownH;
		// Does nothing itself: the scroll ends below the lowest hit, so this leaves room for the bottom edge.
		hits.add(new Hit(boxX, y, boxW, boxH + 4f, () -> {
		}));
		int accent = signature ? SignatureLook.accent() : Theme.ACCENT;
		boolean headHot = GuiDraw.hovered(mouseX, mouseY, boxX, y, boxW, row);
		if (signature) {
			GuiDraw.roundedFine(graphics, boxX, y, boxW, boxH, SignatureLook.CONTROL_R, SignatureLook.RAISED);
			GuiDraw.hairline(graphics, boxX, y, boxW, boxH, SignatureLook.CONTROL_R, headHot ? SignatureLook.LINE_HOT : SignatureLook.LINE);
		} else {
			GuiDraw.rounded(graphics, boxX, y, boxW, row + shownH, 6, headHot ? 0x18FFFFFF : 0x10FFFFFF);
		}
		GuiDraw.menu(graphics, font, label, x + 3f, GuiDraw.middle(y, row), ink());
		// A minus while open; folding it turns it into a plus.
		float signX = x + w - 9f;
		float signY = y + row * 0.5f;
		int signColor = headHot ? accent : signature ? Theme.MUTED : fade();
		GuiDraw.stroke(graphics, signX, signY, signX + 6f, signY, 1.2f, signColor);
		if (t < 0.99f) {
			float half = 3f * (1f - t);
			GuiDraw.stroke(graphics, signX + 3f, signY - half, signX + 3f, signY + half, 1.2f, signColor);
		}
		hits.add(new Hit(boxX, y, boxW, row, () -> {
			if (!foldedGroups.remove(key)) {
				foldedGroups.add(key);
			}
		}));
		float top = y + row;
		for (int i = 0; i < options.length; i++) {
			float iy = top + i * row;
			if (iy + row > top + shownH + 0.5f) {
				break;
			}
			boolean hot = GuiDraw.hovered(mouseX, mouseY, boxX, iy, boxW, row);
			if (hot) {
				if (signature) {
					GuiDraw.roundedFine(graphics, boxX + 2f, iy, boxW - 4f, row, 2f, SignatureLook.PICKED);
				} else {
					GuiDraw.rounded(graphics, boxX + 2f, iy, boxW - 4f, row, 5, 0x18FFFFFF);
				}
			}
			boolean picked = on.test(i);
			float p = collecting ? 0f : anim("pick-" + fieldScope + "/" + key + "/" + i, picked ? 1f : 0f);
			if (p > 0.02f) {
				float barH = (row - 4f) * p;
				GuiDraw.fillSmooth(graphics, x + 3f, iy + (row - barH) * 0.5f, 1.5f, barH, Anim.fade(accent, p));
			}
			GuiDraw.menu(graphics, font, options[i], x + 9f, GuiDraw.middle(iy, row), picked ? accent : hot ? ink() : signature ? Theme.MUTED : fade());
			int index = i;
			if (open) {
				hits.add(new Hit(boxX, iy, boxW, row, () -> {
					flip.accept(index);
					UnloadState.markDirty();
				}));
			}
		}
		return top + shownH;
	}

	/** A small V that turns into a ^ as the dropdown opens. */
	private static void chevron(GuiGraphicsExtractor graphics, float x, float cy, float w, float open, int color) {
		float half = w * 0.5f;
		float rise = 1.6f * (1f - 2f * open);
		GuiDraw.stroke(graphics, x, cy - rise, x + half, cy + rise, 1.2f, color);
		GuiDraw.stroke(graphics, x + half, cy + rise, x + w, cy - rise, 1.2f, color);
	}

	private float chipRow(GuiGraphicsExtractor graphics, Font font, float x, float y, float w, int mouseX, int mouseY, String[] labels, int selected, java.util.function.IntConsumer pick) {
		float cx = x;
		float rowY = y;
		for (int i = 0; i < labels.length; i++) {
			float cw = GuiDraw.menuWidth(font, labels[i]) + 10;
			if (cx > x && cx + cw > x + w) {
				cx = x;
				rowY += ROW;
			}
			boolean on = i == selected;
			boolean hover = GuiDraw.hovered(mouseX, mouseY, cx, rowY + 1, cw, ROW - 2);
			if (controlCenter()) {
				GuiDraw.rounded(graphics, cx, rowY + 1, cw, ROW - 2, 7, on ? Theme.ACCENT : hover ? 0x33FFFFFF : ControlChrome.searchFill());
				GuiDraw.menu(graphics, font, labels[i], cx + 5, GuiDraw.middle(rowY, ROW), on ? 0xFFFFFFFF : ink());
			} else {
				ClickLook.panel(graphics, cx, rowY + 1, cw, ROW - 2, 5, on ? Theme.ACCENT : hover ? Theme.CARD_HOVER : Theme.CARD, on ? Theme.ACCENT : Theme.LINE);
				GuiDraw.menu(graphics, font, labels[i], cx + 5, GuiDraw.middle(rowY, ROW), on ? Theme.WINDOW_SOLID : Theme.TEXT);
			}
			int index = i;
			hits.add(new Hit(cx, rowY, cw, ROW, () -> pick.accept(index)));
			cx += cw + 4;
		}
		return rowY + ROW;
	}

	private static int aspectChipIndex(float ratio) {
		if (Math.abs(ratio - 1.00f) < 0.02f) {
			return 0;
		}
		if (Math.abs(ratio - 0.90f) < 0.02f) {
			return 1;
		}
		if (Math.abs(ratio - 0.75f) < 0.02f) {
			return 2;
		}
		if (Math.abs(ratio - 0.70f) < 0.02f) {
			return 3;
		}
		return -1;
	}

	/** The Stray look's value column after a slider's track. */
	private static final float SLIDER_VALUE_W = 40f;

	private float slider(GuiGraphicsExtractor graphics, Font font, float x, float y, float w, String label, String valueText, float progress, Consumer<Float> setter) {
		float row = rowH();
		float labelY = GuiDraw.middle(y, row);
		int valueWidth = GuiDraw.menuWidth(font, valueText);
		float barX;
		float barW;
		if (SignatureMenu.drawing()) {
			// Stray: every track the same length in the same place, the value in a fixed column
			// after it; a label too long for its room is cut.
			barW = Math.max(24f, Math.round(w * 0.42f));
			barX = x + w - SLIDER_VALUE_W - 8f - barW;
			GuiDraw.menu(graphics, font, GuiDraw.ellipsize(font, label, barX - x - 9f, false), x + 1, labelY, ink());
		} else {
			GuiDraw.menu(graphics, font, label, x + 1, labelY, ink());
			barX = x + GuiDraw.menuWidth(font, label) + 8;
			barW = Math.max(24, w - GuiDraw.menuWidth(font, label) - valueWidth - 16);
		}
		GuiDraw.menu(graphics, font, valueText, x + w - valueWidth, labelY, ink());
		float barY = y + row * 0.45f;
		float t = Mth.clamp(progress, 0f, 1f);
		if (SignatureMenu.drawing()) {
			SignatureLook.slider(graphics, barX, y + row * 0.5f, barW, t);
		} else if (controlCenter()) {
			ControlChrome.slider(graphics, barX, barY - 1, barW, 5, t);
		} else {
			GuiDraw.pill(graphics, barX, barY, barW, 3, Theme.TRACK);
			GuiDraw.pill(graphics, barX, barY, Math.max(3, barW * t), 3, Theme.ACCENT);
			GuiDraw.circle(graphics, barX + barW * t, barY + 1.5f, 3.6f, Theme.ACCENT);
		}
		hits.add(new Hit(barX - 2, y, barW + 4, row, mx -> setter.accept(Mth.clamp((float) ((mx - barX) / barW), 0f, 1f)), true));
		return y + row;
	}

	private float argbColor(GuiGraphicsExtractor graphics, Font font, float x, float y, float w, int mouseX, int mouseY, String label, String field) {
		// The swatch shows the opacity of the field the picker is on: this row's while it draws.
		String open = argbFieldKey;
		argbFieldKey = field;
		float bottom = colorRow(graphics, font, x, y, w, mouseX, mouseY, label, StrayConfig.get().argbField(field) & 0xFFFFFF, PickerTarget.ARGB_FIELD, () -> argbFieldKey = field);
		argbFieldKey = open;
		return bottom;
	}

	private float terminalColor(GuiGraphicsExtractor graphics, Font font, float x, float y, float w, int mouseX, int mouseY, String label, String key) {
		return colorRow(graphics, font, x, y, w, mouseX, mouseY, label, StrayConfig.get().terminalColor(key), PickerTarget.TERMINAL, () -> terminalColorKey = key);
	}

	private float slayerColor(GuiGraphicsExtractor graphics, Font font, float x, float y, float w, int mouseX, int mouseY, String label, String key) {
		return colorRow(graphics, font, x, y, w, mouseX, mouseY, label, StrayConfig.get().slayer.color(key), PickerTarget.SLAYER, () -> slayerColorKey = key);
	}

	private float colorRow(GuiGraphicsExtractor graphics, Font font, float x, float y, float w, int mouseX, int mouseY, String label, int rgb, PickerTarget target) {
		return colorRow(graphics, font, x, y, w, mouseX, mouseY, label, rgb, target, null);
	}

	private float colorRow(GuiGraphicsExtractor graphics, Font font, float x, float y, float w, int mouseX, int mouseY, String label, int rgb, PickerTarget target, Runnable before) {
		float row = rowH();
		float labelY = GuiDraw.middle(y, row);
		GuiDraw.menu(graphics, font, label, x + 1, labelY, ink());
		float pw = 18;
		float ph = 10;
		float px = x + w - pw;
		float py = y + (row - ph) / 2f;
		boolean hover = GuiDraw.hovered(mouseX, mouseY, px - 1, y, pw + 2, row);
		int swatch = Theme.withAlpha(rgb, Math.round(readOpacity(target) * 255f));
		GuiDraw.rounded(graphics, px - 1, py - 1, pw + 2, ph + 2, 3, hover ? Theme.ACCENT : Theme.LINE);
		GuiDraw.rounded(graphics, px, py, pw, ph, 2, swatch);
		boolean fromPage = contentHitMode;
		hits.add(new Hit(px - 2, y, pw + 4, row, () -> {
			if (before != null) {
				before.run();
			}
			if (target == PickerTarget.SKY) {
				StrayConfig.get().matchSkyToWorld = false;
			}
			if (target == PickerTarget.FOG) {
				StrayConfig.get().matchFogToWorld = false;
			}
			float pickerAt = y + row + 2;
			if (fromPage) {
				pickerAt -= tabScroll;
			}
			openPicker(target, rgb, px - PICKER_W + pw, pickerAt);
		}));
		return y + row;
	}

	private float readout(GuiGraphicsExtractor graphics, Font font, float x, float y, float w, String label, boolean on) {
		float labelY = GuiDraw.middle(y, ROW);
		GuiDraw.menu(graphics, font, label, x + 1, labelY, ink());
		GuiDraw.menu(graphics, font, on ? "ON" : "OFF", x + w - GuiDraw.menuWidth(font, on ? "ON" : "OFF"), labelY, on ? Theme.ACCENT : fade());
		return y + ROW;
	}

	private float statRow(GuiGraphicsExtractor graphics, Font font, float x, float y, float w, String label, String value) {
		float labelY = GuiDraw.middle(y, ROW);
		GuiDraw.menu(graphics, font, label, x + 1, labelY, ink());
		GuiDraw.menu(graphics, font, value, x + w - GuiDraw.menuWidth(font, value), labelY, Theme.ACCENT);
		return y + ROW;
	}

	private float hint(GuiGraphicsExtractor graphics, Font font, float x, float y, float w, String text) {
		GuiDraw.small(graphics, font, text, x + 1, GuiDraw.middle(y, ROW) + 1, Theme.WARN);
		return y + ROW;
	}

	private void drawPicker(GuiGraphicsExtractor graphics, Font font) {
		float x = pickerX;
		float y = pickerY;
		float w = PICKER_W;
		float h = pickerHeight();
		hexFieldH = 13f;
		if (SignatureMenu.drawing()) {
			float was = GuiDraw.alphaScale;
			GuiDraw.alphaScale = was * pickerT;
			ShadowLook.shadow(graphics, x, y, w, h, SignatureLook.WINDOW_R, 14, 0xB0);
			SignatureLook.panel(graphics, x, y, w, h, 0xFE000000);
			GuiDraw.alphaScale = was;
		} else {
			GuiDraw.sheet(graphics, x, y, w, h, 8, Anim.fade(Theme.SHEET, pickerT), Anim.fade(Theme.ACCENT, pickerT));
		}
		if (pickerT < 0.7f) {
			return;
		}
		GuiDraw.menu(graphics, font, "Color", x + 6, y + 5, Theme.MUTED);

		int current = WorldTint.hsvToRgb(pickerHue, pickerSat, pickerVal);
		int preview = Theme.withAlpha(current, Math.round(sliderToOpacity(pickerTarget, pickerAlpha) * 255f));
		GuiDraw.rounded(graphics, x + w - 22, y + 5, 14, 10, 3, Theme.LINE);
		GuiDraw.rounded(graphics, x + w - 21, y + 6, 12, 8, 2, preview);

		float svX = x + 6;
		float svY = y + 20;
		float svW = w - 12;
		float svH = 68;
		GuiDraw.hsvSquare(graphics, svX, svY, svW, svH, pickerHue);
		float cursorX = svX + pickerSat * svW;
		float cursorY = svY + (1f - pickerVal) * svH;
		GuiDraw.circle(graphics, cursorX, cursorY, 3.6f, 0xFF000000);
		GuiDraw.circle(graphics, cursorX, cursorY, 2.6f, 0xFFFFFFFF);
		GuiDraw.circle(graphics, cursorX, cursorY, 1.6f, 0xFF000000 | current);
		hits.add(new Hit(svX, svY, svW, svH, mx -> {
			pickerSat = Mth.clamp((float) ((mx - svX) / svW), 0f, 1f);
			pickerVal = Mth.clamp(1f - (float) ((lastClickY - svY) / svH), 0f, 1f);
			commitPicker();
		}, true));

		float hueY = svY + svH + 4;
		float hueH = 6;
		GuiDraw.hueBar(graphics, svX, hueY, svW, hueH);
		float hueMark = svX + (pickerHue / 360f) * svW;
		GuiDraw.fill(graphics, hueMark - 1.2f, hueY - 1, 2.4f, hueH + 2, 0xFF000000);
		GuiDraw.fill(graphics, hueMark - 0.5f, hueY - 1, 1f, hueH + 2, 0xFFFFFFFF);
		hits.add(new Hit(svX, hueY, svW, hueH, mx -> {
			pickerHue = Mth.clamp((float) ((mx - svX) / svW) * 360f, 0f, 359f);
			commitPicker();
		}, true));

		float alphaY = hueY + hueH + 4;
		float alphaH = 6;
		GuiDraw.alphaBar(graphics, svX, alphaY, svW, alphaH, current);
		float alphaMark = svX + pickerAlpha * svW;
		GuiDraw.fill(graphics, alphaMark - 1.2f, alphaY - 1, 2.4f, alphaH + 2, 0xFF000000);
		GuiDraw.fill(graphics, alphaMark - 0.5f, alphaY - 1, 1f, alphaH + 2, 0xFFFFFFFF);
		hits.add(new Hit(svX, alphaY, svW, alphaH, mx -> {
			pickerAlpha = Mth.clamp((float) ((mx - svX) / svW), 0f, 1f);
			commitPicker();
		}, true));

		// Hex field: click to select it, Enter or six digits applies a new one.
		float fieldH = 13f;
		float fieldY = y + h - fieldH - 4f;
		String percent = Math.round(sliderToOpacity(pickerTarget, pickerAlpha) * 100f) + "%";
		float percentW = GuiDraw.menuWidth(font, percent);
		float fieldW = w - 12f - percentW - 6f;
		hexFieldX = svX;
		hexFieldY = fieldY;
		hexFieldW = fieldW;
		boolean hexHover = StrayConfig.get().clickGui && GuiDraw.hovered(ClickGui.pointerX(), ClickGui.pointerY(), svX, fieldY, fieldW, fieldH);
		ClickLook.panel(graphics, svX, fieldY, fieldW, fieldH, 4, hexFocused || hexHover ? Theme.CARD_HOVER : Theme.CARD, hexFocused ? Theme.ACCENT : Theme.LINE);
		markIf(hexFocused, graphics, svX, fieldY, fieldW, fieldH);
		String hexShown = hexFocused ? "#" + ((System.currentTimeMillis() / 500L) % 2L == 0L ? TextKeys.withCaret(hexField, hexDraft) : hexDraft) : hex(current);
		GuiDraw.menu(graphics, font, hexShown, svX + 4, GuiDraw.middle(fieldY, fieldH), hexFocused ? Theme.TEXT : Theme.MUTED);
		hits.add(new Hit(svX, fieldY, fieldW, fieldH, () -> {
			// The first click selects the whole code (copy it, or type or paste over it), the next places the caret.
			if (hexFocused) {
				TextKeys.clear();
				return;
			}
			hexFocused = true;
			hexDraft = hex(current).substring(1);
			TextKeys.select(hexField);
		}));
		GuiDraw.menu(graphics, font, percent, x + w - 6 - percentW, GuiDraw.middle(fieldY, fieldH), Theme.MUTED);
	}

	/** Applies the typed hex when it is a full color. Returns true if it was. */
	private boolean commitHex() {
		String digits = hexDraft.startsWith("#") ? hexDraft.substring(1) : hexDraft;
		if (digits.length() == 3) {
			digits = "" + digits.charAt(0) + digits.charAt(0) + digits.charAt(1) + digits.charAt(1) + digits.charAt(2) + digits.charAt(2);
		}
		if (digits.length() != 6 || pickerTarget == null) {
			return false;
		}
		try {
			int rgb = Integer.parseInt(digits, 16);
			float[] hsv = WorldTint.rgbToHsv(rgb);
			pickerHue = hsv[0];
			pickerSat = hsv[1];
			pickerVal = hsv[2];
			commitPicker();
			UnloadState.markDirty();
			return true;
		} catch (NumberFormatException ignored) {
			return false;
		}
	}

	private float pickerHeight() {
		return PICKER_H;
	}

	private float pickerW() {
		return PICKER_W;
	}

	private void openPicker(PickerTarget target, int rgb, float x, float y) {
		pickerKind = visualsKind;
		pickerTarget = target;
		float[] hsv = WorldTint.rgbToHsv(rgb);
		pickerHue = hsv[0];
		pickerSat = hsv[1];
		pickerVal = hsv[2];
		pickerAlpha = opacityToSlider(target);
		float h = pickerHeight();
		if (StrayConfig.get().clickGui) {
			// uid? works in its own pixels; Shadow in GUI units.
			float sw = width;
			float sh = height;
			float pw = pickerW();
			float swatchRight = x + pw;
			float right = swatchRight + 6f;
			float placeX = right + pw <= sw - 4f ? right : x;
			float maxX = Math.max(4f, sw - pw - 4f);
			float maxY = Math.max(4f, sh - h - 4f);
			float placeY = y;
			if (placeY > maxY) {
				float above = y - rowH() - 2f - h;
				placeY = above >= 4f ? above : maxY;
			}
			pickerX = Mth.clamp(placeX, 4f, maxX);
			pickerY = Mth.clamp(placeY, 4f, maxY);
			return;
		}
		pickerX = Mth.clamp(x, windowX + sidebarW() + 4, windowX + windowW - PICKER_W - 4);
		pickerY = Mth.clamp(y, windowY + toolbarH(), windowY + windowH - h - 4);
	}

	private void commitPicker() {
		applyColor(pickerTarget, WorldTint.hsvToRgb(pickerHue, pickerSat, pickerVal));
		writeOpacity(pickerTarget, sliderToOpacity(pickerTarget, pickerAlpha));
	}

	private void applyColor(PickerTarget target, int rgb) {
		StrayConfig config = StrayConfig.get();
		int packed = rgb & 0xFFFFFF;
		switch (target) {
			case WORLD -> config.worldTintRgb = packed;
			case SKY -> config.skyTintRgb = packed;
			case FOG -> config.fogRgb = packed;
			case NODE -> config.colorRgb = packed;
			case MOB -> config.visuals(pickerKind).glowRgb = packed == 0 ? 0x2FB5FF : packed;
			case STAR -> config.starVisuals.glowRgb = packed == 0 ? 0xFFD84A : packed;
			case BLOCK -> config.blockOutlineRgb = packed;
			case TITANIUM -> config.titaniumEspRgb = packed;
			case PEST -> config.pestEspRgb = packed;
			case CHEST -> config.chestEspRgb = packed;
			case HELD_ITEM -> config.heldItemShaderRgb = packed;
			case HELD_ITEM_OUTLINE -> config.heldItemShaderOutlineRgb = packed;
			case FILL -> config.visuals(pickerKind).shaderRgb = packed == 0 ? 0x4FD6EA : packed;
			case FILL_OUTLINE -> config.visuals(pickerKind).shaderOutlineRgb = packed == 0 ? 0x7FEFFF : packed;
			case TERM_HIGHLIGHT -> config.terminalHighlightRgb = packed == 0 ? 0xB57CFF : packed;
			case RINGS -> config.commandRingsRgb = packed == 0 ? 0x2FB5FF : packed;
			case HIT_FLASH -> config.hitFlashRgb = packed == 0 ? 0xFF6A3D : packed;
			case KILL_BURST -> config.killBurstRgb = packed == 0 ? 0xFF6A3D : packed;
			case SWING_TRAIL -> config.swingTrailRgb = packed == 0 ? 0xFF6A3D : packed;
			case TRAJECTORIES -> config.trajectoriesRgb = packed == 0 ? 0xFF6A3D : packed;
			case SALVATION -> config.salvationBeamRgb = packed == 0 ? 0xFF6A3D : packed;
			case AUTO_I4 -> config.autoI4Rgb = packed == 0 ? 0x3DDC84 : packed;
			case HEALTH_FULL -> config.visuals(pickerKind).healthFullRgb = packed == 0 ? 0x17EB17 : packed;
			case HEALTH_EMPTY -> config.visuals(pickerKind).healthEmptyRgb = packed == 0 ? 0xEB1717 : packed;
			case BOX -> config.visuals(pickerKind).boxRgb = packed == 0 ? 0x2FB5FF : packed;
			case SLAYER -> config.slayer.setColor(slayerColorKey, packed == 0 ? 0xFFFFFF : packed);
			case TERMINAL -> config.setTerminalColor(terminalColorKey, packed == 0 ? 0xFFFFFF : packed);
			case ARGB_FIELD -> config.setArgbField(argbFieldKey, (config.argbField(argbFieldKey) & 0xFF000000) | (packed & 0xFFFFFF));
			case THEME -> Theme.applyCustom(packed);
			case UID_ACCENT -> config.uidAccent = packed == 0 ? 0x9FCA2B : packed;
			case MONOCHROME -> config.monochromeRgb = packed == 0 ? 0xE8443A : packed;
			case SPACE_ROOF -> config.spaceRoofRgb = packed == 0 ? 0x6A4CFF : packed;
			case SIGNATURE_ACCENT -> {
				config.signatureAccent = packed == 0 ? SignatureLook.DEFAULT_ACCENT : packed;
				Theme.refresh();
			}
			case PANE -> Theme.applyPane(packed);
			case CONTROL -> {
				config.controlPaneRgb = packed == 0 ? 0x181818 : packed;
				Theme.refresh();
			}
			case PILL -> {
				config.controlPillRgb = packed == 0 ? 0x808080 : packed;
				Theme.refresh();
			}
		}
	}

	private static float opacityMin(PickerTarget target) {
		return switch (target) {
			case CONTROL, PILL -> 0.12f;
			case PANE -> 0.20f;
			case SPACE_ROOF -> 0.20f;
			case MOB, STAR, BLOCK, TERM_HIGHLIGHT -> 0.15f;
			case NODE, HELD_ITEM, FILL, CHEST, TITANIUM, PEST, BOX -> 0.08f;
			case THEME, UID_ACCENT, SIGNATURE_ACCENT, MONOCHROME, HELD_ITEM_OUTLINE, FILL_OUTLINE, MARKS, PATHS, RINGS, HEALTH_FULL, HEALTH_EMPTY, SLAYER, TERMINAL,
				HIT_FLASH, KILL_BURST, SWING_TRAIL, TRAJECTORIES, SALVATION, AUTO_I4 -> 1f;
			default -> 0f;
		};
	}

	private static float opacityMax(PickerTarget target) {
		return switch (target) {
			case CONTROL, PILL -> 0.78f;
			case MOB, STAR, BLOCK, TERM_HIGHLIGHT -> 0.90f;
			case NODE, HELD_ITEM, FILL, CHEST, TITANIUM, PEST, BOX -> 0.85f;
			default -> 1f;
		};
	}

	private static float readOpacity(PickerTarget target) {
		StrayConfig config = StrayConfig.get();
		return switch (target) {
			case CONTROL -> config.controlPaneOpacity;
			case PILL -> config.controlPillOpacity;
			case PANE -> config.themePaneOpacity;
			case MOB -> config.visuals(pickerKind).glowOpacity;
			case STAR -> config.starVisuals.glowOpacity;
			case BLOCK -> config.blockOutlineOpacity;
			case TERM_HIGHLIGHT -> config.terminalHighlightOpacity;
			case NODE -> config.fillOpacity;
			case CHEST -> config.chestEspOpacity;
			case TITANIUM -> config.titaniumEspOpacity;
			case BOX -> config.visuals(pickerKind).boxOpacity;
			case PEST -> config.pestEspOpacity;
			case HELD_ITEM -> config.heldItemShaderFill;
			case FILL -> config.visuals(pickerKind).shaderFill;
			case WORLD -> config.worldTintStrength;
			case SPACE_ROOF -> config.spaceRoofOpacity;
			case SKY -> config.skyTintStrength;
			case FOG -> config.fogDensity;
			case ARGB_FIELD -> (config.argbField(argbFieldKey) >>> 24) / 255f;
			case THEME, UID_ACCENT, SIGNATURE_ACCENT, MONOCHROME, HELD_ITEM_OUTLINE, FILL_OUTLINE, MARKS, PATHS, RINGS, HEALTH_FULL, HEALTH_EMPTY, SLAYER, TERMINAL,
				HIT_FLASH, KILL_BURST, SWING_TRAIL, TRAJECTORIES, SALVATION, AUTO_I4 -> 1f;
		};
	}

	private static void writeOpacity(PickerTarget target, float value) {
		StrayConfig config = StrayConfig.get();
		float clamped = StrayConfig.clamp(value, opacityMin(target), opacityMax(target));
		switch (target) {
			case CONTROL -> config.controlPaneOpacity = clamped;
			case PILL -> config.controlPillOpacity = clamped;
			case PANE -> config.themePaneOpacity = clamped;
			case MOB -> config.visuals(pickerKind).glowOpacity = clamped;
			case STAR -> config.starVisuals.glowOpacity = clamped;
			case BLOCK -> config.blockOutlineOpacity = clamped;
			case TERM_HIGHLIGHT -> config.terminalHighlightOpacity = clamped;
			case NODE -> config.fillOpacity = clamped;
			case CHEST -> config.chestEspOpacity = clamped;
			case TITANIUM -> config.titaniumEspOpacity = clamped;
			case BOX -> config.visuals(pickerKind).boxOpacity = clamped;
			case PEST -> config.pestEspOpacity = clamped;
			case HELD_ITEM -> config.heldItemShaderFill = clamped;
			case FILL -> config.visuals(pickerKind).shaderFill = clamped;
			case WORLD -> config.worldTintStrength = clamped;
			case SPACE_ROOF -> config.spaceRoofOpacity = clamped;
			case SKY -> config.skyTintStrength = clamped;
			case FOG -> config.fogDensity = clamped;
			case ARGB_FIELD -> config.setArgbField(argbFieldKey, (Math.round(clamped * 255f) << 24) | (config.argbField(argbFieldKey) & 0xFFFFFF));
			case THEME, UID_ACCENT, SIGNATURE_ACCENT, MONOCHROME, HELD_ITEM_OUTLINE, FILL_OUTLINE, MARKS, PATHS, RINGS, HEALTH_FULL, HEALTH_EMPTY, SLAYER, TERMINAL -> {
				return;
			}
		}
		if (target == PickerTarget.CONTROL || target == PickerTarget.PILL || target == PickerTarget.PANE) {
			Theme.refresh();
		}
	}

	private static float opacityToSlider(PickerTarget target) {
		float min = opacityMin(target);
		float max = opacityMax(target);
		if (max <= min) {
			return 1f;
		}
		return Mth.clamp((readOpacity(target) - min) / (max - min), 0f, 1f);
	}

	private static float sliderToOpacity(PickerTarget target, float slider) {
		float min = opacityMin(target);
		float max = opacityMax(target);
		if (max <= min) {
			return min;
		}
		return min + Mth.clamp(slider, 0f, 1f) * (max - min);
	}

	private void startDrag(double mx, double my) {
		dragging = true;
		dragOffX = mx - windowX;
		dragOffY = my - windowY;
	}

	private static String aspectLabel(float ratio) {
		if (Math.abs(ratio - 1.00f) < 0.02f) {
			return "Native";
		}
		if (Math.abs(ratio - 0.75f) < 0.02f) {
			return "4:3";
		}
		if (Math.abs(ratio - 0.70f) < 0.02f) {
			return "5:4";
		}
		if (Math.abs(ratio - 0.90f) < 0.02f) {
			return "16:10";
		}
		return Math.round(ratio * 100) + "%";
	}

	private static String hex(int rgb) {
		return String.format(Locale.ROOT, "#%06X", rgb & 0xFFFFFF);
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubled) {
		TextKeys.clear();
		if (bindListen != 0) {
			captureBind(InputConstants.Type.MOUSE.getOrCreate(event.button()));
			return true;
		}
		if (StrayConfig.get().clickGui) {
			double cx = localX(event.x());
			double cy = localY(event.y());
			ClickGui.pointer(cx, cy);
			if (MouseButtons.right(event)) {
				ClickGui.rightClick(cx, cy);
				return true;
			}
		}
		if (!MouseButtons.left(event)) {
			return super.mouseClicked(event, doubled);
		}
		lastClickY = localY(event.y());
		dragging = false;
		double lx = localX(event.x());
		double ly = lastClickY;
		boolean onCape = GuiDraw.hovered(lx, ly, capeFieldX, capeFieldY, capeFieldW, ROW);
		boolean onNick = GuiDraw.hovered(lx, ly, nickFieldX, nickFieldY, nickFieldW, 16);
		if (capeFocused && !onCape) {
			capeFocused = false;
			commitCapeUrl();
		}
		if (nickFocused && !onNick) {
			nickFocused = false;
		}
		// A click on the leap field itself focuses it again through its hit.
		leapFocus = null;
		leapFieldRef = null;
		if (hexFocused && !(pickerTarget != null && GuiDraw.hovered(lx, ly, hexFieldX, hexFieldY, hexFieldW, hexFieldH))) {
			hexFocused = false;
		}
		if (pestAlertFocus != 0 && !(pestAlertLive && GuiDraw.hovered(lx, ly, pestAlertX, pestAlertY, pestAlertW, pestAlertH))) {
			if (pestAlertFocus == 3) {
				StrayConfig.get().commitPestLoadoutAt();
			}
			pestAlertFocus = 0;
		}
		boolean onSteal = GuiDraw.hovered(lx, ly, stealFieldX, stealFieldY, stealFieldW, ROW);
		if (stealFocused && !onSteal) {
			stealFocused = false;
			commitSteal();
		}
		boolean onMobSearch = GuiDraw.hovered(lx, ly, mobFieldX, mobFieldY, mobFieldW, 14);
		if (mobSearchFocused && !onMobSearch) {
			mobSearchFocused = false;
		}
		boolean onFontSearch = fontPickerOpen && GuiDraw.hovered(lx, ly, fontListX, fontListY - FONT_SEARCH_H - 2, fontListW, FONT_SEARCH_H);
		if (fontSearchFocused && !onFontSearch) {
			fontSearchFocused = false;
		}
		if (StrayConfig.get().clickGui && !ClickGui.searchContains(lx, ly)) {
			ClickGui.blurSearch();
		}
		if (StrayConfig.get().clickGui && !ClickGui.mobSearchContains(lx, ly)) {
			ClickGui.blurMobSearch();
		}
		if (StrayConfig.get().clickGui && ClickGui.configFocused() && !ClickGui.configContains(lx, ly)) {
			ClickGui.blurConfig();
		}
		for (int i = hits.size() - 1; i >= 0; i--) {
			Hit hit = hits.get(i);
			if (hit.contains(lx, ly)) {
				hit.click(lx);
				return true;
			}
		}
		if (pickerTarget != null && !GuiDraw.hovered(lx, ly, pickerX, pickerY, pickerW(), pickerHeight())) {
			pickerTarget = null;
			return true;
		}
		if (settingsOpen && !GuiDraw.hovered(lx, ly, settingsX, settingsY, PANEL_W, settingsHeight())) {
			settingsOpen = false;
			fontPickerOpen = false;
			fontSearchFocused = false;
			return true;
		}
		if (notesOpen && !GuiDraw.hovered(lx, ly, notesX, notesY, PANEL_W, notesH)) {
			notesOpen = false;
			return true;
		}
		if (featureOpen && featureId != null && !GuiDraw.hovered(lx, ly, featureX, featureY, FEATURE_W, featureId.height())) {
			featureOpen = false;
			bindListen = 0;
			return true;
		}
		if (searchOpen && !GuiDraw.hovered(lx, ly, searchFieldX, windowY + 5, searchFieldW, 80)) {
			searchOpen = false;
			return true;
		}
		if (StrayConfig.get().clickGui) {
			if (!ClassicMenu.active() && SignatureMenu.press(lx, ly) && doubled) {
				// Double click on the top bar: the window back in the middle.
				SignatureMenu.center();
			}
			return true;
		}
		return super.mouseClicked(event, doubled);
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
		if (MouseButtons.left(event) && StrayConfig.get().clickGui && !ClassicMenu.active() && SignatureMenu.drag(localX(event.x()), localY(event.y()))) {
			return true;
		}
		if (MouseButtons.left(event) && StrayConfig.get().clickGui && ClassicMenu.active() && ClassicMenu.drag(localX(event.x()), localY(event.y()))) {
			return true;
		}

		if (MouseButtons.left(event) && dragging) {
			windowX = localX(event.x()) - (float) dragOffX;
			windowY = localY(event.y()) - (float) dragOffY;
			moved = true;
			return true;
		}
		if (MouseButtons.left(event)) {
			lastClickY = localY(event.y());
			double lx = localX(event.x());
			for (int i = hits.size() - 1; i >= 0; i--) {
				Hit hit = hits.get(i);
				if (hit.drag && hit.contains(lx, lastClickY)) {
					hit.click(lx);
					return true;
				}
			}
		}
		return super.mouseDragged(event, dx, dy);
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent event) {
		ClassicMenu.release();
		SignatureMenu.release();
		if (dragging && moved) {
			persistMenuPosition();
		}
		dragging = false;
		StrayConfig.get().save();
		WorldTint.syncChunkMeshes(minecraft);
		return super.mouseReleased(event);
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
		if (StrayConfig.get().clickGui && ClickGui.scroll(localX(mouseX), localY(mouseY), scrollY)) {
			return true;
		}
		double lx = localX(mouseX);
		double ly = localY(mouseY);
		if (notesOpen && scrollY != 0 && GuiDraw.hovered(lx, ly, notesX, notesY, PANEL_W, notesH)) {
			float maxScroll = Math.max(0f, ReleaseNotes.contentHeight(font, PANEL_W - 16, 11f) - (notesH - 28));
			notesScroll = Mth.clamp(notesScroll - (float) scrollY * 18f, 0f, maxScroll);
			return true;
		}
		if (fontPickerOpen && scrollY != 0 && GuiDraw.hovered(lx, ly, fontListX, fontListY, fontListW, fontListH)) {
			float maxScroll = Math.max(0f, fontMatches().size() * FONT_ROW - fontListH);
			fontScroll = Mth.clamp(fontScroll - (float) scrollY * FONT_ROW * 2.2f, 0f, maxScroll);
			return true;
		}
		if (nametagListLive() && scrollY != 0 && pageHover(lx, ly, nametagEspListX, nametagEspListY, nametagEspListW, nametagEspListH)) {
			float maxScroll = Math.max(0f, StrayConfig.get().nametagEspLabels().size() * ROW - nametagEspListH);
			nametagEspScroll = Mth.clamp(nametagEspScroll - (float) scrollY * ROW * 2.2f, 0f, maxScroll);
			return true;
		}
		if (mobListLive() && scrollY != 0 && pageHover(lx, ly, mobFieldX, mobFieldY, mobListW, mobListY + mobListH - mobFieldY)) {
			List<MobCatalog.Entry> entries = MobCatalog.filtered(mobQuery);
			float row = rowH();
			float maxScroll = Math.max(0f, entries.size() * row - mobListH);
			mobScroll = Mth.clamp(mobScroll - (float) scrollY * row * 2.2f, 0f, maxScroll);
			return true;
		}
		if (scrollY != 0 && tabScrollMax > 0.5f && GuiDraw.hovered(lx, ly, pageClipX, pageClipY, pageClipW, pageClipH)) {
			tabScroll = Mth.clamp(tabScroll - (float) scrollY * 28f, 0f, tabScrollMax);
			return true;
		}
		return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
	}

	private void persistMenuPosition() {
		StrayConfig config = StrayConfig.get();
		config.menuX = windowX;
		config.menuY = windowY;
		config.menuPlaced = true;
		config.menuTab = tab.name();
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (StrayConfig.get().clickGui) {
			ClassicMenu.key(event.key());
			if (ClassicMenu.active() && focusedField() == null && bindListen == 0) {
				if (event.isEscape() && ClassicMenu.escape()) {
					return true;
				}
			}
		}
		if (hexFocused) {
			if (event.isEscape()) {
				hexFocused = false;
				return true;
			}
			if (event.key() == InputConstants.KEY_RETURN || event.key() == InputConstants.KEY_NUMPADENTER) {
				commitHex();
				hexFocused = false;
				return true;
			}
		}
		if (StrayConfig.get().clickGui && ClickGui.configFocused()) {
			if (event.isEscape()) {
				ClickGui.blurConfig();
				return true;
			}
			if (event.key() == InputConstants.KEY_RETURN || event.key() == InputConstants.KEY_NUMPADENTER) {
				SignatureMenu.selectConfig(ClickGui.commitConfig());
				return true;
			}
		}
		if (StrayConfig.get().clickGui && ClickGui.mobSearchFocused() && (event.isEscape() || event.key() == InputConstants.KEY_RETURN)) {
			ClickGui.blurMobSearch();
			return true;
		}
		if (StrayConfig.get().clickGui && ClickGui.searchFocused() && (event.isEscape() || event.key() == InputConstants.KEY_RETURN)) {
			ClickGui.blurSearch();
			return true;
		}
		// Panels: Escape closes the settings window first, then the menu.
		TextKeys.Field field = bindListen != 0 ? null : focusedField();
		if (field != null && TextKeys.key(event, field)) {
			return true;
		}
		if (StrayConfig.get().clickGui && ClickGui.searchFocused()) {
			return true;
		}
		if (bindListen != 0) {
			if (event.key() == InputConstants.KEY_ESCAPE || event.key() == InputConstants.KEY_BACKSPACE) {
				captureBind(InputConstants.UNKNOWN);
				return true;
			}
			if (event.key() == InputConstants.KEY_RETURN) {
				bindListen = 0;
				return true;
			}
			captureBind(InputConstants.Type.KEYBOARD.getOrCreate(event.key()));
			return true;
		}
		if (event.isEscape()) {
			if (leapFocus != null) {
				leapFocus = null;
				leapFieldRef = null;
				return true;
			}
			if (capeFocused) {
				capeFocused = false;
				commitCapeUrl();
				return true;
			}
			if (nickFocused) {
				nickFocused = false;
				return true;
			}
			if (pestAlertFocus != 0) {
				pestAlertFocus = 0;
				return true;
			}
			if (stealFocused) {
				stealFocused = false;
				stealDraft = NickSteal.target();
				return true;
			}
			if (mobSearchFocused) {
				if (!mobQuery.isEmpty()) {
					mobQuery = "";
					mobScroll = 0f;
				} else {
					mobSearchFocused = false;
				}
				return true;
			}
			if (fontSearchFocused) {
				if (!fontQuery.isEmpty()) {
					fontQuery = "";
					fontScroll = 0f;
				} else {
					fontSearchFocused = false;
				}
				return true;
			}
			if (fontPickerOpen) {
				fontPickerOpen = false;
				return true;
			}
			if (searchOpen) {
				searchOpen = false;
				searchQuery = "";
				return true;
			}
			if (settingsOpen) {
				settingsOpen = false;
				fontPickerOpen = false;
				fontSearchFocused = false;
				return true;
			}
			if (notesOpen) {
				notesOpen = false;
				return true;
			}
			if (pickerTarget != null) {
				pickerTarget = null;
				return true;
			}
			if (featureOpen) {
				featureOpen = false;
				return true;
			}
		}
		if (pestAlertFocus != 0 && event.key() == InputConstants.KEY_RETURN) {
			if (pestAlertFocus == 3) {
				StrayConfig.get().commitPestLoadoutAt();
			}
			pestAlertFocus = 0;
			return true;
		}
		if (stealFocused && event.key() == InputConstants.KEY_RETURN) {
			stealFocused = false;
			commitSteal();
			return true;
		}
		if (capeFocused && event.key() == InputConstants.KEY_RETURN) {
			capeFocused = false;
			commitCapeUrl();
			return true;
		}
		if (nickFocused && event.key() == InputConstants.KEY_RETURN) {
			nickFocused = false;
			return true;
		}
		if (event.key() == InputConstants.KEY_F && event.hasControlDownWithQuirk()) {
			if (StrayConfig.get().clickGui) {
				ClickGui.focusSearch();
				return true;
			}
			searchOpen = true;
			settingsOpen = false;
			notesOpen = false;
			featureOpen = false;
			capeFocused = false;
			nickFocused = false;
			stealFocused = false;
			pestAlertFocus = 0;
			mobSearchFocused = false;
			fontPickerOpen = false;
			fontSearchFocused = false;
			return true;
		}
		return super.keyPressed(event);
	}

	@Override
	public boolean charTyped(CharacterEvent event) {
		TextKeys.Field field = bindListen != 0 ? null : focusedField();
		// Panels: typing anywhere searches (nothing to click first).
		if (field != null) {
			if (event.isAllowedChatCharacter()) {
				TextKeys.type(event.codepointAsString(), field);
			}
			return true;
		}
		return super.charTyped(event);
	}

	/** The focused field's text with the caret where it is (moved with the arrow keys). */
	private String caretText(String value, boolean focused) {
		if (!focused) {
			return value;
		}
		TextKeys.Field field = focusedField();
		return field == null ? value + "|" : TextKeys.withCaret(field, value);
	}

	/** The text caret, hidden while the field's whole text is selected. */
	private String caret(boolean focused) {
		if (!focused) {
			return "";
		}
		TextKeys.Field field = focusedField();
		return field != null && TextKeys.isSelected(field.key()) ? "" : "|";
	}

	/** Selection tint on a focused field's box. */
	private void markIf(boolean focused, GuiGraphicsExtractor graphics, float x, float y, float w, float h) {
		TextKeys.Field field = focused ? focusedField() : null;
		if (field != null) {
			TextKeys.mark(graphics, field.key(), x, y, w, h);
		}
	}

	/** The text field that has focus, in the order keys used to be routed. */
	private TextKeys.Field focusedField() {
		StrayConfig config = StrayConfig.get();
		if (leapFocus != null && leapFieldRef != null) {
			return leapFieldRef;
		}
		if (hexFocused) {
			return hexField;
		}
		if (config.clickGui && ClickGui.configFocused()) {
			return ClickGui.CONFIG_FIELD;
		}
		if (config.clickGui && ClickGui.mobSearchFocused()) {
			return ClickGui.MOB_SEARCH_FIELD;
		}
		if (config.clickGui && ClickGui.searchFocused()) {
			return ClickGui.SEARCH_FIELD;
		}
		if (capeFocused) {
			return capeField;
		}
		if (pestAlertFocus == 1) {
			return pestAlertField;
		}
		if (pestAlertFocus == 2) {
			return pestAlertSubField;
		}
		if (pestAlertFocus == 3) {
			return swapAtField;
		}
		if (pestAlertFocus == 4) {
			return coopField;
		}
		if (pestAlertFocus == 5) {
			return lagField;
		}
		if (nickFocused) {
			return nickField;
		}
		if (stealFocused) {
			return stealField;
		}
		if (mobSearchFocused) {
			return mobField;
		}
		if (fontSearchFocused) {
			return fontField;
		}
		if (searchOpen) {
			return searchField;
		}
		return null;
	}

	private final TextKeys.Field hexField = new TextKeys.Field("hex", () -> hexDraft, v -> {
		hexDraft = v;
		if (v.length() == 6) {
			commitHex();
		}
	}, 6, raw -> TextKeys.singleLine(raw).replace("#", "").replaceAll("[^0-9a-fA-F]", "").toUpperCase(Locale.ROOT));
	private final TextKeys.Field capeField = new TextKeys.Field("cape", () -> capeUrlDraft, v -> {
		capeUrlDraft = v;
		capeDraftEdited = true;
	}, 2048, raw -> TextKeys.singleLine(raw).trim());
	private final TextKeys.Field pestAlertField = new TextKeys.Field("pest-alert", () -> StrayConfig.get().pestCooldownAlert, v -> StrayConfig.get().pestCooldownAlert = v, 48);
	private final TextKeys.Field pestAlertSubField = new TextKeys.Field("pest-alert-sub", () -> StrayConfig.get().pestCooldownAlertSub, v -> StrayConfig.get().pestCooldownAlertSub = v, 48);
	private final TextKeys.Field swapAtField = new TextKeys.Field("swap-at", () -> StrayConfig.get().pestLoadoutAt, StrayScreen::setSwapAt, SWAP_AT_LENGTH);
	private final TextKeys.Field lagField = new TextKeys.Field("lag-message", () -> StrayConfig.get().lagMessage, v -> StrayConfig.get().lagMessage = v, 64);
	private final TextKeys.Field coopField = new TextKeys.Field("coop", () -> StrayConfig.get().slayer.coopMembers, v -> StrayConfig.get().slayer.coopMembers = v, 96);
	private final TextKeys.Field nickField = new TextKeys.Field("nick", () -> StrayConfig.get().nick, v -> StrayConfig.get().nick = v, 48);
	private final TextKeys.Field stealField = new TextKeys.Field("steal", () -> stealDraft, v -> stealDraft = v, 16, raw -> TextKeys.singleLine(raw).trim());
	private final TextKeys.Field mobField = new TextKeys.Field("mob-search", () -> mobQuery, v -> {
		mobQuery = v;
		mobScroll = 0f;
	}, 32);
	private final TextKeys.Field fontField = new TextKeys.Field("font-search", () -> fontQuery, v -> {
		fontQuery = v;
		fontScroll = 0f;
	}, 48);
	private final TextKeys.Field searchField = new TextKeys.Field("search", () -> searchQuery, v -> searchQuery = v, 64);

	public boolean shouldIgnoreMenuBinds() {
		return bindListen != 0 || hexFocused || capeFocused || nickFocused || stealFocused || pestAlertFocus != 0 || searchOpen || ClickGui.searchFocused() || ClickGui.mobSearchFocused() || ClickGui.configFocused() || mobSearchFocused || fontSearchFocused;
	}

	public void requestClose() {
		onClose();
	}

	@Override
	public void onClose() {
		if (moved) {
			persistMenuPosition();
		} else {
			StrayConfig.get().menuTab = tab.name();
		}
		StrayConfig.get().save();
		commitCapeUrl();
		if (stealFocused) {
			stealFocused = false;
			commitSteal();
		}
		boolean uidFade = StrayConfig.get().clickGui && SignatureMenu.active() && !ExMotion.reduced();
		if (!closing && (uidFade || (StrayConfig.get().uiAnimations && appear > 0.04f))) {
			closing = true;
			capeFocused = false;
			nickFocused = false;
			return;
		}
		finishClose();
	}

	private void finishClose() {
		if (finishedClose) {
			return;
		}
		finishedClose = true;
		WorldTint.syncChunkMeshes(minecraft);
		super.onClose();
	}

	void clickHit(float x, float y, float w, float h, Runnable click) {
		hits.add(new Hit(x, y, w, h, click));
	}

	void clickListenBind(int which) {
		bindListen = which;
	}

	boolean clickBindListening(int which) {
		return bindListen == which;
	}

	int clickHitMark() {
		return hits.size();
	}

	/** The lowest edge of the click areas added since {@code mark}, or {@code floor} when lower. */
	float clickHitsBottom(int mark, float floor) {
		float bottom = floor;
		for (int i = Math.max(0, mark); i < hits.size(); i++) {
			Hit hit = hits.get(i);
			if (hit.h < 10000f) {
				bottom = Math.max(bottom, hit.y + hit.h);
			}
		}
		return bottom;
	}

	void clickClipHits(int mark, float x, float y, float w, float h) {
		for (int i = hits.size() - 1; i >= mark; i--) {
			Hit hit = hits.get(i);
			if (hit.x + hit.w <= x || hit.x >= x + w || hit.y + hit.h <= y || hit.y >= y + h) {
				hits.remove(i);
			}
		}
	}

	void clickVisuals(EntityKind kind) {
		if (kind == null) {
			return;
		}
		visualsKind = kind;
		pickerKind = kind;
	}

	/**
	 * The menu's own dropdown (as in the watermark settings), for the click GUI.
	 * Returns the y below it, open list included.
	 */
	float clickDropdown(GuiGraphicsExtractor graphics, Font font, float x, float y, float w, String key, String label, String[] options, int selected, java.util.function.IntConsumer pick) {
		return dropdown(graphics, font, x, y, w, (int) Math.round(ClickGui.pointerX()), (int) Math.round(ClickGui.pointerY()), "click/" + key, label, options, selected, pick);
	}

	/** A feature-panel switch row, for click GUI settings that are not a feature panel. */
	float clickToggle(GuiGraphicsExtractor graphics, Font font, float x, float y, float w, String label, boolean value, Runnable flip) {
		return toggle(graphics, font, x, y, w, (int) Math.round(ClickGui.pointerX()), (int) Math.round(ClickGui.pointerY()), label, value, v -> flip.run());
	}

	/** A feature-panel row with the value on the right that steps to the next one when clicked. */
	float clickCycle(GuiGraphicsExtractor graphics, Font font, float x, float y, float w, String label, java.util.function.Supplier<String> value, Runnable next) {
		return cycle(graphics, font, x, y, w, (int) Math.round(ClickGui.pointerX()), (int) Math.round(ClickGui.pointerY()), label, value, next);
	}

	/** A feature-panel row that opens something: the label and a chevron. */
	float clickAction(GuiGraphicsExtractor graphics, Font font, float x, float y, float w, String label, Runnable open) {
		float row = rowH();
		int mouseX = (int) Math.round(ClickGui.pointerX());
		int mouseY = (int) Math.round(ClickGui.pointerY());
		boolean hovered = GuiDraw.hovered(mouseX, mouseY, x, y, w, row);
		float hover = anim("hov-" + rowAnimKey(label, x, y), hovered ? 1f : 0f);
		if (hover > 0.02f) {
			rowHover(graphics, x, y, w, row, hover);
		}
		float labelY = GuiDraw.middle(y, row);
		GuiDraw.menu(graphics, font, label, x + 1, labelY, ink());
		String chevron = "\u203A";
		GuiDraw.menu(graphics, font, chevron, x + w - GuiDraw.menuWidth(font, chevron) - 1, labelY, hovered ? ink() : fade());
		hits.add(new Hit(x, y, w, row, open));
		return y + row;
	}

	/** uid?'s "Menu color" row: its accent, through the colour picker. */
	float clickUidAccent(GuiGraphicsExtractor graphics, Font font, float x, float y, float w) {
		return colorRow(graphics, font, x, y, w, (int) Math.round(ClickGui.pointerX()), (int) Math.round(ClickGui.pointerY()), "Menu color", StrayConfig.get().uidAccent, PickerTarget.UID_ACCENT);
	}

	/** The Stray look's "Accent colour" row, through the colour picker. */
	float clickSignatureAccent(GuiGraphicsExtractor graphics, Font font, float x, float y, float w) {
		return colorRow(graphics, font, x, y, w, (int) Math.round(ClickGui.pointerX()), (int) Math.round(ClickGui.pointerY()), "Accent colour", SignatureLook.accent() & 0xFFFFFF, PickerTarget.SIGNATURE_ACCENT);
	}

	boolean clickClosing() {
		return closing;
	}

	/** A slider row, for click GUI settings outside a feature panel. */
	float clickSlider(GuiGraphicsExtractor graphics, Font font, float x, float y, float w, String label, String value, float progress, Consumer<Float> set) {
		return slider(graphics, font, x, y, w, label, value, progress, set);
	}

	float clickSettingRow() {
		return rowH();
	}

	void clickSettings(GuiGraphicsExtractor graphics, Font font, int mouseX, int mouseY, float x, float y, float w, Feature feature) {
		String previous = fieldScope;
		fieldScope = "click/" + feature.name();
		try {
			drawFeatureFields(graphics, font, mouseX, mouseY, x, y, w, feature);
		} finally {
			fieldScope = previous;
		}
	}

	void clickPicker(GuiGraphicsExtractor graphics, Font font) {
		if (pickerT > 0.02f && pickerTarget != null) {
			drawPicker(graphics, font);
		}
	}

	// ------------------------------------------------------------------ uid? rows
	// Sizes and offsets of the menu uid? copies: a checkbox row is 13 px, a slider 25 (10 with no
	// label), a dropdown 35 (20), a button 28; 5 px between rows. Labels sit 20 px in.

	/** Options a stepping row went through when its dropdown was opened, by key. */
	private final Map<String, String[]> uidCycleOptions = new HashMap<>();

	/** Every value a stepping row goes through, starting at the current one; null when it never comes back. */
	/**
	 * The probe lists the choices from whatever is set now ("8, 9, 1, 2 ..."). Rotate (never
	 * reorder: picking counts steps around the cycle) so the list starts where it naturally
	 * does: at Off / None if there is one, else at the lowest number.
	 */
	private static java.util.List<String> naturalStart(java.util.List<String> seen) {
		int start = -1;
		for (int i = 0; i < seen.size() && start < 0; i++) {
			String v = seen.get(i).trim().toLowerCase(java.util.Locale.ROOT);
			if (v.equals("off") || v.equals("none") || v.equals("disabled") || v.equals("default")) {
				start = i;
			}
		}
		if (start < 0) {
			double low = Double.MAX_VALUE;
			java.util.regex.Pattern number = java.util.regex.Pattern.compile("^-?\\d+(?:\\.\\d+)?");
			for (int i = 0; i < seen.size(); i++) {
				java.util.regex.Matcher m = number.matcher(seen.get(i).trim());
				if (!m.find()) {
					start = -1;
					low = Double.MAX_VALUE;
					break;
				}
				double n = Double.parseDouble(m.group());
				if (n < low) {
					low = n;
					start = i;
				}
			}
		}
		if (start <= 0) {
			return seen;
		}
		java.util.List<String> out = new java.util.ArrayList<>(seen.subList(start, seen.size()));
		out.addAll(seen.subList(0, start));
		return out;
	}

	private static String[] uidProbe(java.util.function.Supplier<String> current, Runnable next) {
		String start = current.get();
		java.util.List<String> seen = new java.util.ArrayList<>();
		seen.add(start);
		for (int i = 0; i < 64; i++) {
			next.run();
			String value = current.get();
			if (java.util.Objects.equals(value, start)) {
				return seen.size() > 1 ? naturalStart(seen).toArray(new String[0]) : null;
			}
			seen.add(value);
		}
		return null;
	}

	private final class Hit {
		final float x, y, w, h;
		final Runnable click;
		final DoubleConsumer dragClick;
		final boolean drag;
		final boolean scrolled;

		Hit(float x, float y, float w, float h, Runnable click) {
			this.x = x;
			this.y = y;
			this.w = w;
			this.h = h;
			this.click = click;
			this.dragClick = null;
			this.drag = false;
			this.scrolled = contentHitMode;
		}

		Hit(float x, float y, float w, float h, DoubleConsumer dragClick, boolean drag) {
			this.x = x;
			this.y = y;
			this.w = w;
			this.h = h;
			this.click = null;
			this.dragClick = dragClick;
			this.drag = drag;
			this.scrolled = contentHitMode;
		}

		boolean contains(double mx, double my) {
			if (scrolled) {
				if (mx < pageClipX || mx > pageClipX + pageClipW || my < pageClipY || my > pageClipY + pageClipH) {
					return false;
				}
				my += tabScroll;
			}
			return mx >= x && mx <= x + w && my >= y && my <= y + h;
		}

		void click(double mx) {
			if (dragClick != null) {
				dragClick.accept(mx);
			} else if (click != null) {
				click.run();
			}
		}
	}
}
