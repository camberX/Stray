package dev.stray.client.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.stray.Stray;
import dev.stray.client.render.GlowBlurRadius;
import dev.stray.client.render.MobCatalog;
import dev.stray.client.hud.CustomTitle;
import dev.stray.client.ui.CommandShortcuts;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;

public final class StrayConfig {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static final Path PATH = FabricLoader.getInstance().getConfigDir().resolve("stray.json");
	private static final Path LEGACY_PATH = FabricLoader.getInstance().getConfigDir().resolve("voidmark.json");
	private static StrayConfig instance = new StrayConfig();
	private static final long SAVE_DELAY_MS = 750;
	private static final java.util.concurrent.atomic.AtomicBoolean SAVE_QUEUED = new java.util.concurrent.atomic.AtomicBoolean();
	private static final java.util.concurrent.ScheduledExecutorService SAVER = java.util.concurrent.Executors.newSingleThreadScheduledExecutor(runnable -> {
		Thread thread = new Thread(runnable, "Stray config save");
		thread.setDaemon(true);
		return thread;
	});
	public boolean boxOutline = false;
	public boolean throughWalls = false;
	public float fillOpacity = 0.32f;
	public int colorRgb = 0x2FB5FF;
	public boolean worldTintEnabled = false;
	/** Waypoints: boxes placed at your feet. These are the size and colours new ones get. */
	public boolean waypoints = false;
	public float waypointWidth = 1f;
	public float waypointHeight = 2f;
	/** Outline thickness in pixels; 0 draws no outline. */
	public float waypointThickness = 2f;
	public int waypointOutline = 0xFFFF6A3D;
	public int waypointFill = 0x40FF6A3D;
	public boolean waypointsSnap = false;
	public boolean waypointsThroughWalls = false;
	/** Schizophrenia: other players' heads turn to stare at you (on your screen only). */
	public boolean schizophrenia = false;
	public float schizophreniaRange = 32f;
	public boolean schizophreniaBody = false;
	/** Index into Schizophrenia.BEHAVIOURS: 0 look away when watched, 1 always stare, 2 late notice. */
	public int schizophreniaBehaviour = 0;
	/** Index into Schizophrenia.INTENSITIES: how often episodes happen. */
	public int schizophreniaIntensity = 0;
	public boolean schizophreniaTilt = false;
	public boolean schizophreniaMobs = false;
	public boolean schizophreniaWhispers = false;
	public boolean schizophreniaNametags = false;
	public boolean schizophreniaPings = false;
	public boolean schizophreniaShadows = false;
	/** Monochrome: blocks in black and white, splash hue and marked blocks in the accent. */
	public boolean monochrome = false;
	public int monochromeRgb = 0xE8443A;
	/** Space Roof: dungeon room ceilings show a night sky. */
	public boolean spaceRoof = false;
	public int spaceRoofRgb = 0x6A4CFF;
	public float spaceRoofOpacity = 1f;
	/** Blocks from the walls over which the sky fades back to the bricks. */
	public float spaceRoofFade = 4f;
	public boolean spaceRoofShootingStars = false;
	/** Glowing specks drifting down out of the sky. */
	public boolean spaceRoofStardust = false;
	/** The blocks under the sky: lit in its colour, glowing seams, cracks into space, stone bits rising into it. */
	public boolean spaceRoofLight = false;
	public boolean spaceRoofSeams = false;
	public boolean spaceRoofCracks = false;
	public boolean spaceRoofDebris = false;
	/** The floors under the sky: reflecting it, and a haze in the sky's colour. */
	public boolean spaceRoofReflect = false;
	public boolean spaceRoofMist = false;
	/** Index into SpaceRoof.STYLES: 0 space, 1 aurora, 2 under the sea, 3 storm, 4 northern lights. */
	public int spaceRoofStyle = 0;
	/** Starlit floor: how strong the reflection is (1 = as made). */
	public float spaceRoofReflectStrength = 1f;
	/** Blocks each roof piece's sky is moved up (+) or down (-) from where it was placed, by piece name. */
	public java.util.Map<String, Integer> spaceRoofHeights = new java.util.LinkedHashMap<>();
	/** Footstep ripples: a ring of light spreading from every step people take. */
	public boolean monochromeSplash = true;
	/** Index into Monochrome.SPLASH_LABELS: 0 is the accent's own hue. */
	public int monochromeSplashHue = 0;
	/** Degrees either side of the splash hue that still count. */
	public float monochromeSplashWidth = 25f;
	public float monochromeContrast = 1f;
	public boolean monochromeUsable = true;
	/** Also the finished frame: items, GUI, mobs, sky and every resource pack texture. */
	public boolean monochromeScreen = false;
	/** Your own blocks to accent, as block ids (minecraft:oak_planks). */
	public java.util.List<String> monochromeBlocks = new java.util.ArrayList<>();
	public int worldTintRgb = 0x2FB5FF;
	public float worldTintStrength = 0.70f;
	public String worldTintMode = "shader";
	public boolean skyTintEnabled = false;
	public int skyTintRgb = 0x1B4F8A;
	public float skyTintStrength = 0.70f;
	public boolean matchSkyToWorld = false;
	public boolean endSkybox = false;
	public boolean fogEnabled = false;
	public int fogRgb = 0x8EC8FF;
	public float fogStart = 0.12f;
	public float fogEnd = 0.72f;
	public float fogDensity = 1.0f;
	public boolean fogDensityInitialized = false;
	public boolean matchFogToWorld = false;
	public boolean aspectEnabled = false;
	public float aspectRatio = 1.0f;
	public boolean motionBlurEnabled = false;
	public boolean motionBlurRefreshScale = true;
	public float motionBlurStrength = 1.0f;
	public String motionBlurAlgorithm = "velocity";
	public int themeAccentRgb = 0x2FB5FF;
	public int themePaneRgb = 0x0B0E14;
	public String themePreset = "cyan";
	public boolean uiAnimations = false;
	/** uid? menu fade in / out and page switch, in ms (0 = none). */
	public int uidAnimMs = 0;
	/** uid? window size in menu units, 0 = the default 660 x 560. */
	public int uidWidth = 0;
	public int uidHeight = 0;
	public boolean watermarkEnabled = false;
	public boolean watermarkFps = false;
	public boolean watermarkPing = false;
	public boolean watermarkTime = false;
	public boolean watermarkName = false;
	public String watermarkStyle = "shadow";
	/**
	 * The look of everything Stray draws: "minecraft", "panels" (Modern) or "uid" (Skeet).
	 * The menu, the HUD, Stray's screens and the vanilla menus all follow it.
	 */
	public String theme = "signature";
	public boolean win98Dark = false;
	/** False until the first-boot picker has been answered. */
	public boolean themeChosen = false;
	/** Stray's title screen in place of Minecraft's. On by default (asked for). */
	public boolean strayMainMenu = true;
	/** Vanilla buttons, sliders, fields and menu backgrounds in the Stray look. On by default (asked for). */
	public boolean strayButtons = true;
	public boolean classicMenu = false;
	/** The main menu background: an index into TitleBackdrop.BACKGROUNDS (Light rain, Horizon grid, Molten haze, Panorama). */
	public int mainMenuBackground = 0;
	/** How the main menu comes in when it opens: an index into StrayTitleScreen.ANIMATIONS (Off, Fade, Rise, Cascade). */
	public int mainMenuAnimation = 3;
	/** The main menu's layout: an index into StrayTitleScreen.LAYOUTS (Window, Molten, Cards). */
	public int mainMenuLayout = 0;
	/** Configs (ConfigStore): the one loaded or saved last, and what loading one changes. */
	public String loadedConfig = "";
	public boolean configLoadHud = true;
	public boolean configLoadBinds = false;
	public boolean configLoadPins = false;
	/** Modern and Minecraft: no springs or entrances in the menu (everything jumps to its end). */
	public boolean exReduceMotion = false;
	/** uid? watermark: the menu's blue-pink-yellow bar along the top. */
	public boolean watermarkUidBar = false;
	/** uid?: the colour strip along the top of HUD panels (music player, inventory, map...). */
	public boolean uidBarHud = false;
	/** uid?: the colour strip along the top of Stray's screens and the themed vanilla menus. */
	public boolean uidBarScreens = false;
	/** CS2 knives (local build only): read from the player's own CS2 install. */
	public boolean cs2KnifeEnabled = false;
	public String cs2Path = "";
	public String cs2Knife = "weapon_knife_karambit";
	public String cs2Finish = "";
	public int cs2Seed = 0;
	public float cs2Wear = 0.01f;
	/** "swords" (swords and axes), "held" (whatever is in the main hand) or "empty" (empty main hand). */
	public String cs2ApplyTo = "swords";
	public boolean cs2BladeShader = false;
	/** The knife blade shader has its own look, separate from the held item shader. */
	public String cs2BladeShaderStyle = "galaxy";
	public int cs2BladeShaderRgb = 0xB46CFF;
	public float cs2BladeShaderFill = 0.40f;
	public float cs2BladeShaderSmoke = 0.60f;
	/** Moves the whole first-person viewmodel (arm and knife): right, up, distance (blocks). */
	public float[] cs2ViewOffset = {0f, 0f, 0f};
	/** Per sword: each sword (by its UUID, else its item id) can have its own knife and skin. */
	public boolean cs2PerSword = false;
	public java.util.Map<String, Cs2Skin> cs2SwordSkins = new java.util.HashMap<>();
	public Cs2Skin cs2DefaultSkin;
	/** Which sword's skin the knife fields hold (per-sword mode), so a restart stores it back to the right sword. */
	public String cs2ActiveSword;
	public String cs2ActiveSwordItem;

	/** One knife choice: knife, finish, seed and float. */
	public static final class Cs2Skin {
		public String knife;
		public String finish;
		public int seed;
		public float wear;

		public Cs2Skin() {
		}

		public Cs2Skin(String knife, String finish, int seed, float wear) {
			this.knife = knife;
			this.finish = finish;
			this.seed = seed;
			this.wear = wear;
		}

		@Override
		public boolean equals(Object o) {
			return o instanceof Cs2Skin s && java.util.Objects.equals(knife, s.knife) && java.util.Objects.equals(finish, s.finish)
				&& seed == s.seed && Float.compare(wear, s.wear) == 0;
		}

		@Override
		public int hashCode() {
			return java.util.Objects.hash(knife, finish, seed, wear);
		}
	}
	public boolean cs2Animations = true;
	public String cs2InspectKey = "key.keyboard.g";
	/** Per knife grip tweak: x y z (blocks), pitch yaw roll (degrees), scale. */
	public java.util.Map<String, float[]> cs2Grip = new java.util.HashMap<>();
	/** HUD elements drawn without their background panel. */
	public java.util.List<String> hudNoBackground = new java.util.ArrayList<>();
	/** "stray" or "hypr": look of themed chat. */
	public float hyprFloatX = -1f;
	public float hyprFloatY = -1f;
	public boolean musicHudEnabled = false;
	public boolean pipEnabled = false;
	public String pipWindowId = "";
	public String pipWindowTitle = "";
	public int pipFps = 60;
	public float pipOpacity = 1.0f;
	public String musicHudLayout = "card";
	public boolean musicHideIdle = false;
	public boolean musicChatAnnounce = false;
	public boolean musicChatOffDefault = false;
	/** Sends each new song to party chat (MusicPartyShare). */
	public boolean musicPartyShare = false;
	public boolean spotifyEnabled = false;
	public int musicApiPort = 0;
	public String musicApiToken = "";
	public String spotifyRefreshToken = "";
	public String spotifyAccessToken = "";
	public boolean rawmatsHudEnabled = false;
	/** Mining HUD: when each forge slot is done, as "epoch-ms item", once the exact time was seen. */
	public java.util.TreeMap<Integer, String> forgeReadyAt = new java.util.TreeMap<>();
	/** Forge recipes: how many of each ingredient you have in your inventory and sacks (ForgeOwned). */
	public boolean forgeOwned = false;
	/** Forge planner: the panel, and the forge items on it (SkyBlock id to count). */
	public boolean forgeCraftHud = false;
	/** Forge planner: only the goal's own recipe, earlier forge steps are not broken down. */
	public boolean forgeCraftDirect = false;
	/** Mining HUD: commissions and HOTM XP per hour under the commissions. */
	public boolean commissionRates = true;
	public java.util.LinkedHashMap<String, Long> forgeCraftGoals = new java.util.LinkedHashMap<>();
	public boolean miningHudEnabled = false;
	public boolean miningAbilityAlert = false;
	/** Mining HUDs: the one switch for every mining HUD; each still has its own toggle. */
	public boolean miningHuds = false;
	/** Crystal overlay: which Crystal Hollows crystals you have. */
	public boolean crystalsHud = true;
	public boolean pickaxeAbilityHud = false;
	/** Seconds each pickaxe ability lasts, learned from its "expired" message. */
	public java.util.Map<String, Integer> pickaxeAbilityDurations = new java.util.LinkedHashMap<>();
	/** The same in server ticks. Used first; the seconds are only for abilities not timed in ticks yet. */
	public java.util.Map<String, Integer> pickaxeAbilityTicks = new java.util.LinkedHashMap<>();
	/** Custom storage page names (page index 0-8 ender chest, 9-26 backpack). */
	public java.util.Map<String, String> storageNames = new java.util.LinkedHashMap<>();
	/** HOTM helper: presets beside the HOTM menu; the picked one marks what to unlock, upgrade or toggle. Look only. */
	public boolean hotmHelper = false;
	/** The preset the HOTM helper shows, or null. */
	public String hotmHelperPreset = null;
	/** HotM optimizer: writes the best level for the picked activity on each perk in the HOTM menu. Look only. */
	public boolean hotmOptimizer = false;
	public String hotmPlanActivity = "DWARVEN_COMMISSIONS";
	public String hotmPlanGem = "RUBY";
	public boolean hotmPlanRebuild = false;
	/** Mining stats without the tree (speed, fortune, spread, pristine, gemstone, ore, metal fortune); -1 = not read yet. */
	public double[] hotmStats = {-1, -1, -1, -1, -1, -1, -1};
	/** Scatha timer: title and sound when the worm spawn cooldown is over. */
	public boolean scathaAlert = true;
	/** Where the HOTM presets panel was dragged to, relative to its default spot. */
	public int hotmPanelDx = 0;
	public int hotmPanelDy = 0;
	/** HOTM presets: name -> perk -> "level:enabled" (level -1 = locked, enabled 1/0/?). */
	public java.util.Map<String, java.util.Map<String, String>> hotmPresets = new java.util.LinkedHashMap<>();
	public HudSlot slotPickaxeAbility = new HudSlot();
	public boolean miningPowders = true;
	public boolean miningForges = true;
	public boolean miningStarCult = true;
	public boolean miningSkyMall = true;
	public boolean miningFuel = true;
	public boolean breakProgress = false;
	/** Break progress: HUD with ticks broken / ticks the block takes at your Mining Speed. */
	public boolean positionAlerts = false;
	public boolean positionAlertsTitle = true;
	public boolean positionAlertsChat = true;
	public boolean positionAlertsName = false;
	public boolean positionAreasShow = true;
	public int positionAreasStyle = 2;
	public int positionAreaColor = 0x80FFFF55;
	public boolean positionAreasLight = true;
	public java.util.List<dev.stray.client.dungeon.PositionAlerts.Area> positionAreas = new java.util.ArrayList<>();
	public int mineColorReady = 0xFF55FF55;
	public int mineColorWorking = 0xFFFFFF55;
	public int mineColorEmpty = 0xFFAAAAAA;
	public int mineColorPlaced = 0xFF55FFFF;
	public int mineColorFound = 0xFF55FF55;
	public int mineColorMissing = 0xFFFF5555;
	/** Mining HUD: commission progress as "6/15" where the amount is known, instead of percent. */
	public boolean miningHudNumbers = false;
	/** What the mining panel leaves out, one bit per entry of MiningHudRenderer.PARTS (some of them have their own field). */
	public int miningHudHide = 0;
	/** Commissions: the Commissions menu, highlight, HUD sync and auto claim (full edition). */
	public boolean commissions = false;
	/** Auto Harp (full edition): plays Melody's Harp / a Personal Harp (HateFrance). */
	public boolean autoHarp = false;
	/** Auto Harp: ms added to the ping compensation; positive clicks later. */
	public int autoHarpOffset = 0;
	/** Mining islands: the boxed treasure chest message as one line, rewards in the hover. */
	public boolean compactChestChat = false;
	/** Don't show a chest whose powder is below compactChestMinPowder and whose other loot is only junk (rough/flawed gems, oil barrels, essence and the common Crystal Hollows drops, see CompactChestChat.JUNK). */
	public boolean compactChestHideJunk = false;
	public int compactChestMinPowder = 1000;
	/** Sphinx solver (SBO): the right answer in green, click to answer; auto answer is full edition. */
	public boolean sphinxSolver = true;
	public boolean sphinxAutoAnswer = false;
	/** Diana module: the Mythological Ritual features (Sphinx solver for now). */
	public boolean diana = false;
	/** Auto answer: wait this long after the answers appear (0 = right away). */
	public int sphinxDelayMs = 0;
	/** Diana: burrow guess from the spade's lava trail (SBO). */
	public boolean dianaGuess = true;
	public boolean dianaGuessLine = true;
	public String dianaWarpKey = "key.keyboard.unknown";
	public boolean dianaWarpTitle = true;
	public boolean dianaAutoWarp = false;
	/** A warp has to save this many blocks over flying. */
	public int dianaWarpDiff = 22;
	public boolean dianaWarpNotClose = true;
	/** Unlocked warps to use besides /warp hub. */
	public java.util.List<String> dianaWarps = new java.util.ArrayList<>(java.util.List.of("wizard", "da", "castle"));
	public boolean commissionsHighlight = true;
	public boolean commissionsHud = true;
	public boolean commissionsAutoClaim = false;
	/** Auto claim: use a Royal Pigeon from the hotbar when a commission completes. */
	public boolean commissionsPigeon = false;
	/** Close the menu after claiming when the pigeon opened it. */
	public boolean commissionsClose = true;
	public boolean farmingYawPitch = false;
	public float farmingYawPitchScale = 1.00f;
	public boolean autoDnaEnabled = false;
	public int autoDnaClickDelay = 200;
	public int autoDnaDelayVariety = 50;
	public boolean autoDnaAllowEnds = true;
	public boolean autoDnaBlockClose = true;
	public boolean autoDnaMiddleClick = false;
	/** Fossil Excavator (full edition): digs for you until the fossil is out. */
	public boolean autoExcavator = false;
	public int autoExcavatorDelay = 250;
	public int autoExcavatorVariety = 100;
	/** Look for the fossil; off digs random tiles instead (green ones first either way). */
	public boolean autoExcavatorFossils = true;
	/** Spend the charges left after the fossil on the other tiles. */
	public boolean autoExcavatorLoot = true;
	/** Start, close and reopen the excavator until the Suspicious Scrap runs out. */
	public boolean autoExcavatorRepeat = true;
	/** Wait between the last charge and closing the menu. */
	public int autoExcavatorReopen = 700;
	public boolean gardenPlotsWidget = false;
	public boolean gardenPlotsCloseOnClick = false;
	public int gardenPlotsX = 0;
	public int gardenPlotsY = 0;
	public boolean pestEspEnabled = false;
	public boolean pestEspThroughWalls = false;
	public boolean pestEspNametag = true;
	public int pestEspRgb = 0xB62F00;
	public float pestEspOpacity = 0.38f;
	public boolean pestCooldownHudEnabled = false;
	public boolean cropFeverHudEnabled = false;
	/** Greenhouse growth stage timer, read from the Crop Diagnostics menu. */
	public long greenhouseNextStageAt = 0L;
	public boolean greenhouseStageNotified = true;
	public boolean pestCooldownTitle = true;
	/** Pest alert: a title and a sound when pests spawn. */
	public boolean pestAlert = false;
	public boolean pestAlertTitle = true;
	public boolean pestAlertSound = true;
	/** Index into PestAlert.SOUND_LABELS. */
	public int pestAlertSoundIndex = 0;
	public float pestAlertVolume = 1f;
	public float pestAlertPitch = 1f;
	/** How many times the sound plays (1 to 5). */
	public int pestAlertRepeat = 1;
	public boolean pestLoadoutSwap = false;
	public int pestLoadoutLead = 3;
	/** When the pest cooldown timer hits this, Auto loadout equips the spawn set. {@code 2:48}. */
	public String pestLoadoutAt = "0:03";
	/** Parsed seconds for {@link #pestLoadoutAt}. Kept while the text box is half typed. */
	public int pestLoadoutAtSeconds = 3;
	public String pestCooldownAlert = "Swap armor";
	public String pestCooldownAlertSub = "5s left";
	public boolean customTitleEnabled = false;
	public String customTitleTrigger = "";
	public String customTitleText = "";
	public java.util.List<CustomTitleRule> customTitles = new java.util.ArrayList<>();
	public boolean lassoDisplay = false;
	public boolean composterHudEnabled = false;
	public boolean composterUpgradesKnown = false;
	public String composterProfile = "";
	public int composterSpeed = 0;
	public int composterMultiDrop = 0;
	public int composterFuelCap = 0;
	public int composterOrganicMatterCap = 0;
	public int composterCostReduction = 0;
	public long composterMaxOrganic = 0;
	public long composterMaxFuel = 0;
	public boolean crystalHollowsWaypoints = false;
	public boolean crystalHollowsFindChat = false;
	public boolean crystalHollowsThroughWalls = false;
	public boolean crystalHollowsEntrances = false;
	public boolean crystalHollowsRubyRoute = false;
	public boolean powderMiningEnabled = false;
	/** Powder Mining: HUD with powder per hour and what is left until powder stops giving SkyBlock XP. */
	public boolean powderMiningHud = false;
	/** Collection tracker HUD: the collection and goal (0: none) set with /stray collection. */
	public boolean collectionHud = false;
	public String collectionTracked = "";
	public long collectionGoal = 0L;
	/** Last known amounts by "profile:collection", for players whose API hides them. */
	public java.util.Map<String, Long> collectionTotals = new java.util.HashMap<>();
	public boolean crystalHollowsScan = true;
	public boolean crystalHollowsMap = false;
	public boolean scathaHudEnabled = false;
	public boolean crystalHollowsMapLabels = true;
	/** Mines of Divan: marks the treasure from the metal detector's distance. */
	public boolean metalDetectorSolver = false;
	public boolean metalDetectorToolTitle = false;
	public boolean titaniumEsp = false;
	public boolean titaniumEspThroughWalls = false;
	/** Corpse ESP (Glacite Mineshafts). */
	public boolean corpseEsp = false;
	public boolean corpseEspThroughWalls = true;
	public boolean corpseEspHideLooted = false;
	/** Mineshaft party: asks the party who is ready when you enter a mineshaft, then warps them in. */
	public boolean mineshaftParty = false;
	/** Answering a mineshaft party by itself: 0 off, 1 with the keys below, 2 always. */
	public int mineshaftReady = 0;
	public int mineshaftKeysTungsten = 1;
	public int mineshaftKeysUmber = 1;
	public int mineshaftKeysSkeleton = 0;
	/** Corpse profit: a chat line per looted corpse and a running total. */
	public boolean corpseProfit = false;
	public boolean corpseProfitChat = true;
	public boolean corpseProfitHud = true;
	/** An index into CorpseProfit.PRICES. */
	public int corpseProfitPrice = 0;
	/** The HUD counts this session instead of all time. */
	public boolean corpseProfitSession = true;
	public int corpseProfitRows = 5;
	public java.util.Map<String, dev.stray.client.mining.CorpseProfit.Totals> corpseProfitData = new java.util.HashMap<>();
	public boolean titaniumEspAll = false;
	/** Commission ESP: also show the gemstones an unfinished "… Gemstone Collector" commission needs. */
	public boolean commissionEspGems = true;
	public boolean gemstoneEsp = false;
	public boolean gemstoneEspThroughWalls = false;
	/** Bit per {@code GemstoneTracker.Gem}; all twelve by default. */
	public int gemstoneEspGems = 0xFFF;
	/** Gemstone ESP: only the gemstones an unfinished commission asks for, instead of the picked ones. */
	public boolean gemstoneEspCommission = false;
	public int gemstoneEspRange = 32;
	public float gemstoneEspOpacity = 0.32f;
	/** 0 fill + outline, 1 fill, 2 outline, 3 haze. */
	public int gemstoneEspStyle = 3;
	/** Saved since haze is the look both mining ESPs start with. */
	public boolean miningEspHaze = true;
	/** Commission ESP: titanium you can mine from where you stand, and behind walls; the rest is {@link #titaniumEspRgb}. */
	public int commissionEspReachColor = 0xFF55FFFF;
	public int commissionEspHiddenColor = 0xFFFF5555;
	public int titaniumEspStyle = 3;
	public boolean chestEspEnabled = false;
	public boolean chestEspTracers = false;
	public boolean chestEspThroughWalls = false;
	public boolean commandRingsEnabled = false;
	public boolean commandRingsRender = true;
	public int commandRingsRgb = 0x2FB5FF;
	public boolean aotvSimEnabled = false;
	public boolean commandShortcutsEnabled = false;
	public boolean commandShortcutsPassArgs = true;
	/** Chat filter (Blade Addons): game messages that fully match one of these regexes are hidden. */
	public boolean chatFilterEnabled = true;
	public boolean chatFilterIgnoreColors = false;
	public java.util.List<String> chatFilters = new java.util.ArrayList<>();
	public java.util.List<CommandShortcut> commandShortcuts = new java.util.ArrayList<>();
	/** Command keys: press the key in game, the command runs. */
	public boolean commandKeysEnabled = false;
	public java.util.List<CommandKey> commandKeys = new java.util.ArrayList<>();
	/** Freecam: flight speed in blocks per tick, and the toggle key. */
	public float freecamSpeed = 1.0f;
	public String freecamKey = "key.keyboard.unknown";
	/** World editor: toggle key, show/hide the edits, the 9-slot block palette and the brush size. */
	public String editorKey = "key.keyboard.unknown";
	public boolean editorShowEdits = true;
	/**
	 * Off Hypixel only: edit this server as if it were a dungeon floor ("dungeon_f7"), so the
	 * edits show there on Hypixel. Empty = the server's own edits.
	 */
	public String editorAreaAs = "";
	/** /st customize: the dyes and head skins of the armor you wear are shown to other Stray users. */
	public boolean customizeShare = false;
	public java.util.List<String> editorPalette = new java.util.ArrayList<>();
	public int editorBrush = 2;
	public boolean nucleusAlertParts = false;
	public boolean nucleusAlertTools = false;
	public String openGuiKey = "key.keyboard.right.shift";
	public String openLoadoutsKey = "key.keyboard.unknown";
	public String loadoutSwapKey = "key.keyboard.unknown";
	public String emptyVacuumKey = "key.keyboard.unknown";
	public String pestPlotKey = "key.keyboard.unknown";
	/** Routes: ordered waypoints per island (Waypointer-style). */
	public boolean routes = false;
	public boolean routesTracer = true;
	public boolean routesThroughWalls = false;
	public boolean routesShowNext = true;
	/** Blocks from a point's centre at which it counts as reached. */
	public float routesRadius = 3f;
	/** Index into Routes.COLORS. */
	public int routesColor = 0;
	public String routeNextKey = "key.keyboard.unknown";
	public String routePrevKey = "key.keyboard.unknown";
	public String routeAddKey = "key.keyboard.unknown";
	public int emptyVacuumDelay = 4;
	public int loadoutSwapSlotA = 1;
	public int loadoutSwapSlotB = 2;
	public int loadoutSwapSlotC = 3;
	public boolean loadoutSwapTri = false;
	/** Next index in the TriSwap cycle when the equipped loadout is unknown. */
	public int loadoutSwapCursor = 0;
	public boolean loadoutSwapNextIsB = false;
	public boolean loadoutHideDefault = true;
	public String openWardrobeKey = "key.keyboard.unknown";
	public String openProfileKey = "key.keyboard.unknown";
	public String chatPeekKey = "key.keyboard.unknown";
	public String[] menuSlotKeys = defaultMenuSlotKeys();
	public int chestEspRgb = 0xF4C14E;
	public float chestEspOpacity = 0.34f;
	public boolean clickGui = true;
	/** Click GUI chrome: always {@code shadow} now; kept so old configs load. */
	public String clickGuiStyle = "shadow";
	/** uid? menu: DPI scale (0 = auto, 1 = 100 % ... 5 = 200 %) and its accent colour. */
	public int uidDpi = 0;
	public int uidAccent = 0x9FCA2B;
	/** The Stray look's accent colour (RGB). */
	public int signatureAccent = 0xFF6A3D;
	/** How opaque every Shadow panel is (menus, screens, HUD, chat), 0.2 to 1. */
	public float shadowOpacity = 0.78f;
	/** Frosted blur behind every Shadow panel (menus, screens, HUD, chat). */
	public boolean shadowBlur = false;
	/** Stray look: how see-through its windows are (0 solid .. 100), with the frost blur behind. */
	public int strayGlass = 0;
	/** Click GUI layout: 0 the window, 1 a panel per category (like NoammAddons). */
	public int strayLayout = 0;
	/** The list layout's panels by category: x, y, and 1 when folded. */
	public java.util.Map<String, int[]> strayListPanels = new java.util.HashMap<>();
	/** Your own chest cosmetic also in first person (seen when you look down). Only on your screen. */
	public boolean chestFirstPerson = false;
	/** Stray look: theme (SignatureLook.THEMES), corners (Sharp, Soft, Round), density (Compact, Normal, Roomy). */
	public int strayTheme = 0;
	public int strayCorners = 1;
	public int strayDensity = 1;
	public boolean partyFinderStats = false;
	/** Where the stats show: 0 on screen, 1 chat, 2 both. */
	public int partyStatsMode = 2;
	/** PartyFinderStats.Stat names that are left out. */
	public java.util.List<String> partyStatsHidden = new java.util.ArrayList<>(java.util.List.of("BLOOD", "POWER", "ARROW"));
	/** Pet types that are always listed, in red when the player doesn't have one. */
	public java.util.List<String> partyStatsPets = new java.util.ArrayList<>(java.util.List.of("GOLDEN_DRAGON", "ENDER_DRAGON", "SPIRIT"));
	public boolean partyStatsOtherPets = true;
	/** Seconds the card stays on screen. */
	public int partyStatsSeconds = 10;
	/** Custom Spirit Leap menu (NoammAddons' leap logic, Stray's look). */
	public boolean leapMenuEnabled = false;
	/** Each panel shows what that teammate sees. */
	public boolean leapPov = false;
	public int leapSorting = 0;
	/** The leap menu's Custom order: player names, first panel first. */
	public java.util.List<String> leapOrder = new java.util.ArrayList<>();
	public boolean leapLeftClickOnly = false;
	public boolean leapKeybinds = false;
	/**
	 * Instant leap menu (full edition): opens on your client the moment you use a leap, before the
	 * server's menu arrives; a click before the heads load is queued (Noamm's leap-menu change).
	 */
	public boolean leapInstant = false;
	public boolean leapAnnounce = false;
	public String leapMessage = "Leaping to {name}";
	/** Server lag tracker: a party message when the server stops for this long, and the time lost at the end of a run. */
	public boolean lagTracker = false;
	public int lagThresholdMs = 1000;
	public String lagMessage = "Server lagged for {time}s";
	public boolean lagDungeonsOnly = true;
	public boolean lagRunSummary = true;
	/** Player size (client side): who, width, height, depth, upside down. */
	/** Combat visuals: hit flash, kill burst, swing trail (client side). */
	/** Trajectories (full edition): outline the mobs your arrows (or your melee) would hit. */
	public boolean trajectories = false;
	public boolean trajectoriesMelee = true;
	/** Draw the arrows' flight as lines, not only the outlines. */
	public boolean trajectoriesPath = false;
	/** Mage beam prediction: as Mage in a dungeon with a sword, and how far the beam reaches. */
	public boolean trajectoriesMageBeam = true;
	public int trajectoriesMageRange = 40;
	public boolean trajectoriesAccent = true;
	public int trajectoriesRgb = 0xFF6A3D;
	/** The world blurred inside the boxes, with a colour of its own (by its opacity). */
	public boolean trajectoriesHaze = false;
	public int trajectoriesHazeColor = 0x40FF6A3D;
	/** Blur and molten swirls inside the box, 0 to 1. */
	public float trajectoriesHazeBlur = 0.6f;
	public float trajectoriesHazeAmount = 0.25f;
	public float trajectoriesWidth = 2.5f;
	/** Hide the glow the server gives entities (Stray's own glow still shows). */
	public boolean hideVanillaGlow = false;
	public boolean hitFlash = false;
	public boolean hitFlashAccent = true;
	public int hitFlashRgb = 0xFF6A3D;
	public int killBurstStyle = 0;
	public boolean killBurstAccent = true;
	public int killBurstRgb = 0xFF6A3D;
	public boolean swingTrailAccent = true;
	public int swingTrailRgb = 0xFF6A3D;
	/** Salvation beam: drawn when the Terminator's Salvation goes off. */
	public boolean salvationBeam = false;
	public boolean salvationBeamAccent = true;
	public int salvationBeamRgb = 0xFF6A3D;
	/** An index into SalvationBeam.STYLES, and the thickness in %. */
	public int salvationBeamStyle = 0;
	public int salvationBeamWidth = 100;
	/** Arrow hit sounds: an index into HitSounds.LABELS, and the volume in %. */
	public boolean arrowHitSound = false;
	public int arrowHitSoundType = 0;
	public int arrowHitVolume = 80;
	/** Your own hit sound: a file name in config/stray/hitsounds, "" for Stray's own. */
	public String arrowHitSoundFile = "";
	public int hitFlashStrength = 70;
	public boolean killBurst = false;
	public int killBurstSize = 100;
	public boolean swingTrail = false;
	public int swingTrailLength = 100;
	public boolean swingTrailGlow = false;
	public boolean playerSize = false;
	public int playerSizeWho = 0;
	public float playerSizeX = 1f;
	public float playerSizeY = 1f;
	public float playerSizeZ = 1f;
	public boolean playerSizeUpsideDown = false;
	public boolean leapTintDead = true;
	public boolean leapShowDoorOpener = false;
	public int leapScale = 100;
	/** Leap menu backdrop darkness, 0-100 (69 is the old fixed look). */
	public int leapBgOpacity = 69;
	/** Auto I4 (full edition): shoots the F7 fourth device, rod and mask swap, leap (NoammAddons). */
	public boolean autoI4 = false;
	/** Bonus Attack Speed the aim is paced by when the tab list does not show it. */
	public int autoI4AttackSpeed = 100;
	/** Aim speed in percent of the pace the attack speed gives. */
	public int autoI4AimSpeed = 100;
	public boolean autoI4Predict = true;
	/** Keeps right click held for the whole device; off = one click per block. */
	public boolean autoI4Hold = true;
	public boolean autoI4Humanize = true;
	/** Chance in percent that a turn goes past the target and comes back. */
	public int autoI4Overaim = 40;
	/** How long before it reacts to a block lighting up, in ms (each reaction varies by 25 %). */
	public int autoI4ReactionMs = 160;
	public boolean autoI4Rod = true;
	public boolean autoI4Mask = true;
	public int autoI4SwapOrder = 0;
	public boolean autoI4Leap = true;
	public boolean autoI4LeapMelody = true;
	public int autoI4LeapClass = 0;
	public boolean autoI4Highlight = true;
	public boolean autoI4Accent = true;
	public int autoI4Rgb = 0x3DDC84;
	public boolean autoI4Chat = true;
	public boolean autoI4Party = false;
	/** F7 arrow align: right clicks the arrow you look at until it points the right way. */
	public boolean alignTriggerbot = false;
	/** Kuudra: when the ballista is built, sends this command (default: 32 toxic arrow poison from your sacks). */
	public boolean kuudraGfs = false;
	public String kuudraGfsCommand = "gfs toxic arrow poison 32";
	/** Kuudra build (full edition): left clicks while you sneak at an unfinished pile. */
	public boolean kuudraBuildTriggerbot = false;
	public int kuudraBuildDelay = 100;
	/** Kuudra supplies (full edition): reels the rod in when the hook is in a crate's pull circle, then throws it again. */
	public boolean kuudraSupplyTriggerbot = false;
	public int kuudraSupplyRecastDelay = 250;
	/** Kuudra (full edition): after you throw the Bonemerang, sword right click, loadout, then the Rend bow's left click. */
	public boolean kuudraAutoRend = false;
	/** Server ticks from the throw to the rend (the bone's hit on its way back). */
	public int kuudraAutoRendTicks = 21;
	/** 0 off, 1 the first katana, 2-10 hotbar slot 1-9. */
	public int kuudraAutoRendSword = 1;
	/** 0 = off. */
	public int kuudraAutoRendLoadout = 0;
	public int alignTriggerbotDelay = 150;
	/** Secret hitboxes (full edition): bigger levers, buttons, secret skulls and mushrooms to aim at. */
	public boolean secretHitboxes = false;
	public boolean secretHitboxesDungeonsOnly = true;
	/** Outline: 0 the bigger box, 1 the normal one, 2 the normal one only while really on the block. */
	public int secretHitboxMode = 1;
	public boolean secretHitboxLever = true;
	public float secretHitboxLeverSize = 1f;
	public boolean secretHitboxButton = true;
	public float secretHitboxButtonSize = 1f;
	public boolean secretHitboxSkull = true;
	public boolean secretHitboxMushroom = true;
	public boolean etherwarpAim = false;
	public boolean etherwarpAimAssist = true;
	public boolean etherwarpAimEdit = false;
	public int etherwarpAimSpeed = 40;
	public float etherwarpAimRange = 10.0f;
	public int etherwarpAimDelay = 60;
	public int etherwarpAimRgb = 0xB57CFF;
	public int etherwarpAimNextRgb = 0x52E08A;
	public int etherwarpAimAlpha = 0x40;
	public int etherwarpAimNextAlpha = 0x60;
	public boolean etherwarpAimNextTwo = false;
	public boolean etherwarpAimAutoSwap = false;
	public boolean etherwarpAimSwapBack = true;
	public int etherwarpAimSwapBackTicks = 1;
	public boolean etherwarpAimNumbers = true;
	public boolean etherwarpAimOnlyHolding = false;
	public boolean etherwarpAimCircle = false;
	public int etherwarpAimCircleFill = 0x20;
	public int etherwarpAimCircleRim = 1;
	public boolean etherwarpAimHideDone = true;
	/** 0 outline + fill, 1 outline, 2 glow + fill, 3 glow. */
	public int etherwarpAimStyle = 0;
	public boolean terminalGuiEnabled = false;
	public int terminalScale = 100;
	/** Space between the slots and around the grid, in pixels at 100% scale. */
	public float terminalGap = 3f;
	public float terminalPadding = 9f;
	public int terminalFirstClickDelay = 7;
	public boolean terminalClickSound = true;
	public boolean terminalGlow = true;
	public boolean terminalShowNumbers = false;
	/** Leaves out the terminal name at the top; the window shrinks to the grid. */
	public boolean terminalHideTitle = false;
	public int terminalSolutionRgb = 0x6EE7B7;
	public int terminalFirstRgb = 0x6EE7B7;
	public int terminalSecondRgb = 0xFCD34D;
	public int terminalThirdRgb = 0xFB7185;
	public int terminalRubixPlusRgb = 0x60A5FA;
	public int terminalRubixMinusRgb = 0xFB7185;
	public int terminalMelodyColumnRgb = 0xE879F9;
	public int terminalMelodyMarkerRgb = 0xFB923C;
	public int terminalMelodyButtonRgb = 0x6EE7B7;

	/** Terminal GUI colours by name (RGB), for the settings picker and the GUI. */
	public int terminalColor(String key) {
		return switch (key) {
			case "first" -> terminalFirstRgb;
			case "second" -> terminalSecondRgb;
			case "third" -> terminalThirdRgb;
			case "plus" -> terminalRubixPlusRgb;
			case "minus" -> terminalRubixMinusRgb;
			case "column" -> terminalMelodyColumnRgb;
			case "marker" -> terminalMelodyMarkerRgb;
			case "button" -> terminalMelodyButtonRgb;
			default -> terminalSolutionRgb;
		} & 0xFFFFFF;
	}

	public void setTerminalColor(String key, int rgb) {
		rgb &= 0xFFFFFF;
		switch (key) {
			case "first" -> terminalFirstRgb = rgb;
			case "second" -> terminalSecondRgb = rgb;
			case "third" -> terminalThirdRgb = rgb;
			case "plus" -> terminalRubixPlusRgb = rgb;
			case "minus" -> terminalRubixMinusRgb = rgb;
			case "column" -> terminalMelodyColumnRgb = rgb;
			case "marker" -> terminalMelodyMarkerRgb = rgb;
			case "button" -> terminalMelodyButtonRgb = rgb;
			default -> terminalSolutionRgb = rgb;
		}
	}
	public boolean f7TitlesEnabled = false;
	/** Bonzo / Spirit Mask and Phoenix Pet cooldowns (NoammAddons, Zyryon look). */
	/** F7/M7: 3 second server-tick countdown from Storm's death to P3 (Blade Addons). */
	public boolean p3StartTimer = false;
	/** The countdown fades from the first colour (or the accent) to the second. */
	public boolean p3StartAccent = true;
	public int p3StartColor = 0xFF19CEFE;
	public int p3StartEndColor = 0xFF4BE08A;
	/** An index into P3StartTimer.FORMATS. */
	public int p3StartFormat = 0;
	/** Under the number; empty for none. */
	public String p3StartLabel = "P3 start";
	public boolean p3StartSound = false;
	/** Archer on F7/M7: no ultimate in the boss fight before Storm's first lightning (UltimateBlock). */
	public boolean archerUltBlock = false;
	/** Dungeon run splits HUD (NoammAddons' timings) with personal bests. */
	public boolean runSplits = false;
	public boolean runSplitsBest = true;
	public boolean runSplitsDiff = true;
	public boolean runSplitsEstimated = true;
	/** A see-through black panel behind the splits (Blade Addons draws none). */
	public boolean runSplitsPanel = false;
	/** Auto hotbar (NoammAddons): chat triggers move mapped items into hotbar slots. Not in Stray Legit. */
	public boolean autoHotbar = false;
	public int autoHotbarDelay = 100;
	public int autoHotbarJitter = 50;
	public int autoHotbarStopDelay = 200;
	public boolean autoHotbarHud = true;
	public boolean autoHotbarAutoInventory = false;
	/** Close the inventory after the swaps when you opened it yourself. */
	public boolean autoHotbarAutoClose = false;
	/** Swap with no screen open, like NoammAddons did (movement locked while swapping). */
	public boolean autoHotbarNoInventory = false;
	/** Auto pet: chat triggers swap to a pet through /pets. Not in Stray Legit. */
	public boolean autoPet = false;
	public int autoPetDelay = 150;
	public int autoPetJitter = 100;
	/** Auto loadout: chat triggers swap to a loadout through /loadouts. Not in Stray Legit. */
	public boolean autoLoadout = false;
	public int autoLoadoutDelay = 150;
	public int autoLoadoutJitter = 100;
	/** M4 (Thorn) features from BirdAddon. */
	/** Pristine procs and the proc tracker (dev.stray.client.mining.fx). */
	public dev.stray.client.mining.fx.FxConfig miningFx = new dev.stray.client.mining.fx.FxConfig();
	public dev.stray.client.dungeon.m4.M4Config m4 = new dev.stray.client.dungeon.m4.M4Config();
	public boolean f7CrystalTitles = true;
	public boolean f7WitherTitles = true;
	public boolean f7LightningTimer = true;
	public boolean f7TerminalTitles = true;
	/** Leaped: who has leaped to your P3 spot, as heads and names. */
	public boolean f7LeapCounter = false;
	/** F7 titles without their dark cards (text with a shadow instead). */
	public boolean f7NoBackgrounds = false;
	/** F7 phase 3: glow on the terminals of the current section that are not done yet. */
	public boolean terminalHighlight = false;
	/** 0 glow on the command block, 1 only the outline of the armor stand's hitbox. */
	public int terminalHighlightStyle = 0;
	public boolean terminalHighlightNumbers = true;
	/** Replaces Hypixel's "Inactive Terminal"/"Inactive" stand labels with one Shadow tag each. */
	public boolean terminalHighlightTags = false;
	/** Size of the highlight's tags (numbers and labels), in percent. */
	public int terminalLabelScale = 100;
	public int terminalHighlightRgb = 0xB57CFF;
	public float terminalHighlightOpacity = 0.6f;
	public boolean alignTriggerbotRandom = true;
	/** Dungeon map (NoammAddons' map, ported with noamm's permission). */
	public boolean dungeonMapEnabled = false;
	/** Draws the map in the streamproof overlay instead of the game frame. */
	public boolean dungeonMapStreamproof = false;
	/** Full edition only: shows rooms you have not opened yet, from the loaded world. */
	public boolean dungeonMapCheater = false;
	public boolean dungeonMapHideInBoss = false;
	/** 0 Stray (Shadow panel), 1 NoammAddons (flat background and border). */
	public int dungeonMapStyle = 0;
	/** Secrets, crypts, score, deaths and bonus kills under the map. */
	public boolean dungeonMapInfo = false;
	/** Score parts taken as done for "secrets left for 300": bits, see DungeonScore.ASSUME. */
	public int dungeonMapAssume = 3;
	/** Wither door ESP. */
	public boolean doorEsp = false;
	public boolean doorEspBlood = true;
	/** Every door of the run instead of the ones the map shows. */
	public boolean doorEspAll = false;
	public boolean doorEspThroughWalls = true;
	public int doorEspColor = 0xFFFF5555;
	public int doorEspKeyColor = 0xFF55FF7F;
	/** Colour in the blur, by its opacity. */
	public int doorEspBlurColor = 0x40FF5555;
	public int doorEspKeyBlurColor = 0x4055FF7F;
	/** Blur inside the box, 0 to 1. */
	public float doorEspBlur = 0.6f;
	/** Colour glowing in from the edges, 0 to 1. */
	public float doorEspTint = 0f;
	/** Molten swirls moving in the blur, 0 to 1. */
	public float doorEspHaze = 0.25f;
	public float doorEspWidth = 2.5f;
	/** Secret waypoints. */
	public boolean secretWaypoints = false;
	public boolean secretWaypointThroughWalls = true;
	/** Kinds shown: bits, see SecretWaypoints.Type. */
	public int secretWaypointTypes = 0x3F;
	public float secretWaypointBlur = 0.6f;
	public float secretWaypointTint = 0f;
	public float secretWaypointHaze = 0.25f;
	public float secretWaypointWidth = 2f;
	public int secretColorChest = 0xFFFF55FF;
	public int secretColorItem = 0xFF5BC0EB;
	public int secretColorBat = 0xFF55FF55;
	public int secretColorEssence = 0xFFB9A6FF;
	public int secretColorKey = 0xFFFF5555;
	public int secretColorLever = 0xFFFFE14D;
	public int secretBlurChest = 0x40FF55FF;
	public int secretBlurItem = 0x405BC0EB;
	public int secretBlurBat = 0x4055FF55;
	public int secretBlurEssence = 0x40B9A6FF;
	public int secretBlurKey = 0x40FF5555;
	public int secretBlurLever = 0x40FFE14D;
	/** The HUD's font: 0 Stray's, 1 Minecraft's (see MenuFont.hudFont). */
	public int hudFont = 0;
	/** 0 checkmarks, 1 secrets, 2 room names, 3 names + secrets, 4 secrets + puzzle names. */
	public int dungeonMapRoomInfo = 0;
	public boolean dungeonMapCenterText = true;
	public boolean dungeonMapHideBloodText = false;
	public boolean dungeonMapHideQuestion = false;
	public boolean dungeonMapLimitNames = true;
	public boolean dungeonMapPredict = true;
	/** Percent. */
	public int dungeonMapTextScale = 100;
	public int dungeonMapCheckmarkScale = 100;
	public int dungeonMapDoorWidth = 6;
	public int dungeonMapBorderWidth = 1;
	public int dungeonMapBackground = 0x32FFFFFF;
	public int dungeonMapBorderColor = 0xFFFFFFFF;
	public int dungeonMapUndiscoveredTint = 50;
	public int dungeonMapColorUndiscovered = 0xFF000000;
	/** 0 off, 1 while holding a leap, 2 always. */
	public int dungeonMapPlayerNames = 0;
	public int dungeonMapHeadScale = 100;
	public int dungeonMapNameScale = 50;
	public boolean dungeonMapAnimateHeads = true;
	public int dungeonMapHeadBorder = 0xFF000000;
	public boolean dungeonMapClassBorders = false;
	public boolean dungeonMapClassNames = false;
	/** Your own marker as NoammAddons' arrow instead of your head. */
	public boolean dungeonMapSelfArrow = false;
	public int dungeonMapArrowColor = 0xFF00FF00;
	public int dungeonMapColorUnopened = 0xFF414141;
	public int dungeonMapColorBlood = 0xFFFF0000;
	public int dungeonMapColorFairy = 0xFFF27FA5;
	public int dungeonMapColorRare = 0xFFB2B2B2;
	public int dungeonMapColorMiniboss = 0xFFE5E533;
	public int dungeonMapColorPuzzle = 0xFFB24CD8;
	public int dungeonMapColorTrap = 0xFFD87F33;
	public int dungeonMapColorRoom = 0xFF72431B;
	public int dungeonMapColorEntrance = 0xFF007C00;
	public int dungeonMapColorUnopenedDoor = 0xFF414141;
	public int dungeonMapColorBloodDoor = 0xFFFF0000;
	public int dungeonMapColorWitherDoor = 0xFF101010;
	public int dungeonMapColorRoomDoor = 0xFF72431B;
	public int dungeonMapColorOpenWitherDoor = 0xFF72431B;
	public int dungeonMapColorEntranceDoor = 0xFF007C00;
	/** Features pinned to the top of the Stray look's click GUI, by name. */
	public java.util.List<String> pinnedFeatures = new java.util.ArrayList<>();
	/** Loadouts module: swap keys and, with Custom GUI (loadoutsMenuEnabled), Stray's menu. */
	public boolean loadoutsEnabled = false;
	public boolean loadoutsMenuEnabled = true;
	public boolean noCursorReset = false;
	public int noCursorResetTimeout = 150;
	/** No cursor reset leaves Spirit Leap and "Teleport to Player" menus alone. */
	public boolean noCursorResetSkipLeap = true;
	public boolean loadoutsOpenAnim = false;
	/** Wardrobe module; Custom GUI (wardrobeMenuEnabled) is its menu. */
	public boolean wardrobeEnabled = false;
	public boolean wardrobeMenuEnabled = true;
	public boolean profileViewerEnabled = false;
	public boolean storagePreviewEnabled = false;
	public boolean storagePreviewHoldShift = false;
	public boolean storageOverlay = false;
	public int storageOverlayColumns = 3;
	/** The open storage page also shows big in the middle of the screen. */
	public boolean storageOverlayBigPage = false;
	/** Storage overlay: the storage menu's own ender chest and backpack slots, beside the inventory. */
	public boolean storageOverlaySlots = true;
	/** Container value: what the open chest or storage page is worth (ContainerValue). */
	/** Lowest BIN of the hovered item at the bottom of its lore (exact match, else the recent sales average). */
	public boolean lowestBinLore = false;
	public String pastSalesKey = "key.keyboard.h";
	public boolean containerValue = false;
	/** Beside your own auctions: the coins you'd claim if all of them sold (AuctionTotal). */
	public boolean auctionTotal = false;
	/** Your pets as cards in place of Hypixel's pets menu (PetsScreen). */
	public boolean petsMenu = false;
	/** The search window in place of the auction house and bazaar search signs (MarketSearch). */
	public boolean marketSearch = false;
	public java.util.List<String> marketRecentAuction = new java.util.ArrayList<>();
	public java.util.List<String> marketRecentBazaar = new java.util.ArrayList<>();
	/** Beside the accessory bag: missing accessories and upgrades with their BIN (TalismanGuide). */
	public boolean talismanGuide = false;
	/** Only the last step of every upgrade line, not the ones on the way there. */
	public boolean talismanGuideMaxTiers = false;
	/** Beside the Accessory Bag Thaumaturgy and Stats Tuning menus: your speed in a dungeon (DungeonStats). */
	public boolean dungeonStats = false;
	public int dungeonStatsFloor = 1;
	/** Level of the Wisdom blessings to count with, and the one of the last run. */
	public int dungeonStatsWisdom = 10;
	public int dungeonStatsLastWisdom = 0;
	/** Speed the Berserk class gave in the last run; -1 before one. */
	public int dungeonStatsBerserk = -1;
	/** Level of the Dungeon Potion you last drank. */
	public int dungeonStatsPotionLevel = 7;
	/** Whether a Jellyfish was out for it; null until seen. */
	public Boolean dungeonStatsJellyfish = null;
	/** Real and calculated speed at the start of the last run. */
	public int[] dungeonStatsCheck = {};
	public boolean containerValueInventory = false;
	public boolean containerValueOutline = false;
	public boolean containerValueNoSoulbound = false;
	public boolean containerValueNoCosmetics = false;
	/** 0 = resale value, 1 = full cost (ItemValue). */
	public int containerValueMode = 0;
	public boolean themedGuisEnabled = false;
	/** Themed GUIs: draw the item tooltip border in the theme accent instead of vanilla purple. */
	public boolean themedTooltipBorder = false;
	/** Themed GUIs: the frame of item tooltips, a number of {@code TooltipFrames} (0 = the game's own). */
	public int tooltipStyle = 0;
	/** Lowest rarity that gets it: 0 every tooltip (also menu buttons, which have none), 1 common, 2 uncommon and so on. */
	public int tooltipStyleMin = 0;
	public boolean tooltipStyleAnimated = true;
	/** A line under the item's name. */
	public boolean tooltipStyleLine = true;
	public boolean tooltipStyleCentered = false;
	public boolean themedChatEnabled = false;
	/** Typing bar: 0 grows with the text, 1 as wide as the chat, 2 the whole screen. */
	public int chatBar = 0;
	/** How long a new message takes to slide in, in milliseconds; 0 is instant. */
	public int chatSlideMs = 400;
	public boolean chatTinted = false;
	public int chatTint = 0x406A4CFF;
	public boolean stashChatCompact = false;
	public boolean npcChatClean = false;
	/** Compact chat: stack repeated messages like Patcher (only consecutive ones, within this many seconds). */
	public boolean chatStack = false;
	public boolean chatStackConsecutive = false;
	public int chatStackSeconds = 60;
	public boolean strayIrcEnabled = false;
	/** Chess: board colours (0 accent, 1 green, 2 wood, 3 grey) and how it plays. */
	public int chessBoard = 0;
	public boolean chessDots = true;
	public boolean chessPremoves = true;
	public boolean chessAutoQueen = false;
	public boolean chessSounds = true;
	public boolean chessChat = true;
	/** Tells you in chat when a Stray user challenges you. */
	public boolean chessInvites = true;
	/** Clicks per second. 1 to 20, in steps of 0.5. */
	public boolean autoClickerEnabled = false;
	public boolean autoClickerWhiteListOnly = false;
	public boolean autoClickerAllowBreaking = false;
	public boolean autoClickerBlockBreaker = false;
	public boolean autoClickerTerminatorOnly = false;
	public float autoClickerCps = 5.0f;
	public boolean autoClickerEnableLeftClick = false;
	public boolean autoClickerEnableRightClick = false;
	public float autoClickerLeftCps = 5.0f;
	public float autoClickerRightCps = 5.0f;
	public String autoClickerLeftKey = "key.keyboard.unknown";
	public String autoClickerRightKey = "key.keyboard.unknown";
	public java.util.List<String> autoClickerLeftWhitelist = new java.util.ArrayList<>();
	public java.util.List<String> autoClickerRightWhitelist = new java.util.ArrayList<>();
	public boolean experimentSolver = false;
	public boolean experimentSuperpairs = true;
	public boolean experimentPreventMisclicks = true;
	public boolean experimentMaxClicksAlert = true;
	public int experimentNextArgb = 0xE05FD35F;
	public int experimentAfterArgb = 0xB0F0B030;
	public boolean autoExperimentsEnabled = false;
	public int autoExperimentsClickDelay = 200;
	public int autoExperimentsDelayVariety = 50;
	public boolean autoExperimentsAutoClose = false;
	public int autoExperimentsSerumCount = 0;
	public boolean autoExperimentsGetMaxXp = false;
	public boolean autoExperimentsSuperpairs = false;
	public boolean superpairsSkipBooks = false;
	public boolean superpairsSkipTitanic = false;
	public boolean superpairsSkipXp = false;
	public boolean superpairsSkipBottles = false;
	public boolean superpairsSkipPets = false;
	public boolean legacySkullHold = false;
	public boolean legacyBackwardsWalk = false;
	/** View bobbing moves only the hand, never the camera. */
	public boolean handOnlyBobbing = false;
	public boolean heldItemShaderEnabled = false;
	public int heldItemShaderRgb = 0x4FD6EA;
	public int heldItemShaderOutlineRgb = liftedOutlineRgb(0x4FD6EA);
	public float heldItemShaderFill = 0.32f;
	public float heldItemShaderOutline = 0.90f;
	public float heldItemShaderSmoke = 0.55f;
	public String heldItemShaderStyle = "smoke";
	public boolean heldItemShaderSilhouette = true;
	public boolean playerFillEsp = false;
	public boolean playerFillThroughWalls = false;
	public boolean playerFillMobs = false;
	public boolean playerFillStarMobs = false;
	public boolean playerFillSilhouette = true;
	public int playerFillRgb = 0x4FD6EA;
	public int playerFillOutlineRgb = liftedOutlineRgb(0x4FD6EA);
	public float playerFillFill = 0.32f;
	public float playerFillOutline = 0.90f;
	public float playerFillSmoke = 0.55f;
	public String playerFillStyle = "smoke";
	public int titaniumEspRange = 48;
	public int titaniumEspRgb = 0xE8ECF2;
	public float titaniumEspOpacity = 0.38f;
	public boolean rawmatsEnchanted = false;
	public boolean rawmatsRemaining = false;
	/** Raw mats: finished ones of the tracked item you already have count toward the goal. */
	public boolean rawmatsCountOwned = true;
	public String rawmatsItemId = "";
	public long rawmatsCount = 1L;
	/** How many of the tracked item were crafted since tracking it. */
	public long rawmatsMade = 0L;
	public boolean inventoryHudEnabled = false;
	public boolean inventoryHudHotbar = false;
	public boolean inventoryHudArmor = false;
	public boolean inventoryHudCount = false;
	public boolean inventoryHudMinimal = false;
	public boolean inventoryHudBlur = true;
	/** The hotbar selection box glides to the new slot instead of snapping. */
	public boolean smoothHotbar = false;
	/** Holding right click with a sword shows the 1.7 block pose. Visual only. */
	public boolean fakeSwordBlock = false;
	/** The hotbar, XP bar and level drawn in the theme's look (Shadow, uid?, Expressive). */
	public boolean themedHotbar = false;
	/** Auto / Fast Leap: a phone-style notification for each leap (and why one failed). */
	public boolean leapNotifications = false;
	/** Auto / Fast Leap: don't put "Stray » Leaping to ..." and the other leap notes in chat. */
	public boolean leapHideChat = false;
	/** Jump at the edge of a block while walking (/stray edge). Not in Stray Legit. */
	public boolean edgeJump = false;
	/** How fast it glides (higher is quicker). */
	public int smoothHotbarSpeed = 18;
	public boolean hudScoreboard = false;
	/** 0 the box, 1 the top strip. */
	public int scoreboardStyle = 0;
	/** What the box leaves out, one bit per entry of render.ScoreboardHide.LABELS. */
	public int scoreboardHide = 0;
	/** Top strip, teammates in a dungeon: 0 class tags, 1 tags and health, 2 off. */
	public int scoreboardStripTeam = 0;
	public boolean scoreboardStripProgress = true;
	/** Your own crosshair in place of the game's (see visual.Crosshair). */
	public boolean crosshairEnabled = false;
	/** The drawing as a code; empty is a plain cross. */
	public String crosshairDesign = "";
	/** Screen pixels per drawn pixel. */
	public int crosshairScale = 3;
	public float crosshairOpacity = 1f;
	/** Outline width in screen pixels; 0 is none. */
	public int crosshairOutline = 1;
	public int crosshairOutlineColor = 0xB0000000;
	/** Inverts what is behind it, as the game's crosshair does. */
	public boolean crosshairInvert = false;
	/** Another colour while you look at a mob or player in reach. */
	public boolean crosshairMob = false;
	public int crosshairMobColor = 0xFF5555;
	/** A glow behind the HUD elements (see render.HudGlow). */
	public boolean hudGlow = false;
	/** Elements without it, by name. */
	public java.util.List<String> hudNoGlow = new java.util.ArrayList<>();
	/** 0 the accent, 1 a colour, 2 fading between two. */
	public int hudGlowMode = 0;
	public int hudGlowColor = 0xFFFF6A3D;
	public int hudGlowColor2 = 0xFF8A5CFF;
	/** How far it reaches, in GUI pixels. */
	public int hudGlowSize = 12;
	public float hudGlowStrength = 0.6f;
	public boolean hudGlowBreathe = false;
	public float hudGlowSpeed = 1f;
	/** The player HUD's stats glow in their own colours. */
	public boolean hudGlowStats = true;
	/** Player HUD: SkyBlock stats as single elements. */
	public boolean playerHudEnabled = false;
	/** One bit per PlayerHud.Stat; everything but effective HP and speed at first. */
	public int playerHudStats = 0b110011111;
	/** One bit per PlayerHud.Stat drawn on a panel. */
	public int playerHudBackground = 0;
	/** One bit per entry of PlayerHud.HIDE. */
	public int playerHudHide = 1;
	public boolean playerHudIcons = true;
	public boolean playerHudBar = true;
	public boolean playerHudMax = true;
	public boolean playerHudPulse = true;
	public int playerHudHealthColor = 0xFFFF7A7E;
	public int playerHudOverhealColor = 0xFFF5C542;
	/** What a hit just took, on the bar. */
	public int playerHudLostColor = 0xFFEBE8E2;
	public int playerHudDefenseColor = 0xFF7BD88F;
	public int playerHudManaColor = 0xFF7CC0FF;
	public int playerHudOverflowColor = 0xFF35C9BB;
	public int playerHudVitalityColor = 0xFFE0605A;
	public int playerHudEffectiveColor = 0xFF5FB97C;
	public int playerHudSpeedColor = 0xFFEBE8E2;
	public int playerHudStacksColor = 0xFFF0A13C;
	public int playerHudSkillColor = 0xFF5FD0D6;
	/** Where each stat sits, by PlayerHud.Stat name. */
	public java.util.Map<String, HudSlot> playerHudSlots = new java.util.HashMap<>();
	/** Hides the lobby id after the date on the SkyBlock scoreboard (vanilla and Stray's). */
	public boolean hideLobbyId = false;
	/** Joining a server you were on in the last recentLobbyMinutes says "Recent Server" in chat with when you last joined it. */
	public boolean recentLobby = false;
	public int recentLobbyMinutes = 10;
	/** Hides the boss bar at the top of the screen except in a dungeon boss fight. */
	public boolean hideBossBar = false;
	public boolean themedBossBar = false;
	public boolean themedBossBarBossColor = false;
	/** Shows every other player under a made-up name (client side). */
	public boolean hideOtherNames = false;
	/** Auto Leap (full edition): leaps on F7 events. Fast Leap: left click the leap to leap. */
	public boolean autoLeap = false;
	public boolean autoRag = false;
	/** Auto rag: wardrobe set to equip after Ender Dragon, 0 = off. */
	public int autoRagWardrobe = 0;
	/** Auto rag: 0 = wardrobe set during the cast, 1 = loadout after it. */
	public int autoRagMode = 0;
	/** Auto rag: loadout to equip after CASTING (loadout mode), 0 = off. */
	public int autoRagLoadout = 0;
	/** Auto Crit (full edition): M7 P2, after a Death Bow shot, armor swap then a wither blade. */
	public boolean autoCrit = false;
	/** Auto Crit: 0 = wardrobe set, 1 = loadout. */
	public int autoCritMode = 0;
	/** Auto Crit: Monster Hunter wardrobe set, 0 = off. */
	public int autoCritWardrobe = 0;
	/** Auto Crit: loadout (loadout mode), 0 = off. */
	public int autoCritLoadout = 0;
	/** Auto Crit debug: works anywhere, not only in M7 P2. */
	public boolean autoCritAnywhere = false;
	/** Auto Crit: blade and armor command right as the shot is let go, no tick waits. */
	public boolean autoCritNoDelay = false;
	public boolean fastLeap = false;
	/** 0 = by class, 1 = by player name. */
	public int leapMode = 0;
	public boolean leapSwapBack = false;
	/**
	 * Double leaps (quoi's way): Spirit Leap and InfiniLeap each keep their own cooldown, and
	 * the leap uses whichever in the hotbar is ready soonest, InfiniLeap when both are.
	 */
	public boolean leapDouble = false;
	/** Auto / Fast Leap open the leap menu as the normal screen instead of silently. */
	public boolean leapShowMenu = false;
	/** Auto / Fast Leap swing your arm on your screen when they use the leap (nothing is sent). */
	public boolean leapSwing = false;
	/** Auto / Fast Leap: extra ticks to wait in the leap menu before clicking (0 = the first tick). */
	public int leapMenuWait = 0;
	public boolean autoLeapP3 = false;
	public boolean fastLeapP3 = false;
	/** P3: wait for the section's gate (or the Core) too, not just its tasks. */
	public boolean autoLeapOnlyGate = false;
	/** Door opener leaps stop once the Blood door is open. */
	public boolean autoLeapDoorAfterBlood = false;
	public boolean fastLeapDoorAfterBlood = false;
	/** I4 leap goes to whoever last posted Melody progress in party chat. */
	public boolean autoLeapMelody = false;
	public boolean fastLeapMelody = false;
	public java.util.Map<String, LeapTargetConfig> autoLeapTargets = new java.util.LinkedHashMap<>();
	public java.util.Map<String, LeapTargetConfig> fastLeapTargets = new java.util.LinkedHashMap<>();
	public java.util.Map<String, LeapPreset> leapPresets = new java.util.LinkedHashMap<>();
	public String leapPresetName = "";
	/**
	 * Class profiles: one set of leap settings (class or name targets alike) per class you play,
	 * loaded by itself when your own dungeon class changes.
	 */
	public boolean leapClassProfiles = false;
	/** Your class's label ("Mage") to its saved leap settings. */
	public java.util.Map<String, LeapPreset> leapClassPresets = new java.util.LinkedHashMap<>();
	/** The class whose profile the live leap settings belong to; empty before the first one. */
	public String leapClassActive = "";
	public HudSlot slotHotbar = new HudSlot();
	public HudSlot slotHealth = new HudSlot();
	public HudSlot slotHunger = new HudSlot();
	public HudSlot slotArmor = new HudSlot();
	public HudSlot slotAir = new HudSlot();
	public HudSlot slotExperience = new HudSlot();
	public HudSlot slotMount = new HudSlot();
	public HudSlot slotScoreboard = new HudSlot();
	public HudSlot slotScoreboardStrip = new HudSlot();
	public HudSlot slotGardenPest = new HudSlot();
	public HudSlot slotGardenFever = new HudSlot();
	public HudSlot slotScatha = new HudSlot();
	public HudSlot slotDungeonMap = new HudSlot();
	public HudSlot slotF7Title = new HudSlot();
	public HudSlot slotF7Lightning = new HudSlot();
	public HudSlot slotF7Terminal = new HudSlot();
	public HudSlot slotF7Leaped = new HudSlot();
	public HudSlot slotRunSplits = new HudSlot();
	public HudSlot slotP3Start = new HudSlot();
	public HudSlot slotForgeCraft = new HudSlot();
	public HudSlot slotFuel = new HudSlot();
	public HudSlot slotCrystals = new HudSlot();
	public HudSlot slotPowders = new HudSlot();
	public HudSlot slotPowderMining = new HudSlot();
	public HudSlot slotProcTracker = new HudSlot();
	public HudSlot slotCollection = new HudSlot();
	public HudSlot slotCorpseProfit = new HudSlot();
	public HudSlot slotAutoHotbar = new HudSlot();
	public HudSlot slotM4Timer = new HudSlot();
	public HudSlot slotM4Bear = new HudSlot();
	public HudSlot slotM4Splits = new HudSlot();
	public HudSlot slotM4Stun = new HudSlot();
	public HudSlot slotM4Tac = new HudSlot();
	public HudSlot slotM4Rabbits = new HudSlot();
	public HudSlot slotM4Overkill = new HudSlot();
	public HudSlot slotM4Mobs = new HudSlot();
	public HudSlot slotSlayer = new HudSlot();
	public HudSlot slotSlayerProfit = new HudSlot();
	public HudSlot slotSlayerRng = new HudSlot();
	public HudSlot slotSlayerKills = new HudSlot();
	public HudSlot slotSlayerDagger = new HudSlot();
	public HudSlot slotSlayerPillar = new HudSlot();
	public HudSlot slotSlayerFrenzy = new HudSlot();
	public HudSlot slotSlayerLevel = new HudSlot();
	public HudSlot slotPartyStats = new HudSlot();
	/** Slayer features (ported from SkyHanni). */
	public SlayerSettings slayer = new SlayerSettings();
	public String inventoryHudAnchor = "bottom_right";
	public float inventoryHudScale = 1.0f;
	public float hudWatermarkScale = 1.0f;
	public float hudMusicScale = 1.0f;
	public float hudPipScale = 1.0f;
	public float hudRawmatsScale = 1.0f;
	public float hudMiningScale = 1.0f;
	public float hudComposterScale = 1.0f;
	public float hudCrystalMapScale = 1.0f;
	public float hudInventoryX = -1f;
	public float hudInventoryY = -1f;
	public float hudWatermarkX = -1f;
	public float hudWatermarkY = -1f;
	public float hudMusicX = -1f;
	public float hudMusicY = -1f;
	public float hudPipX = -1f;
	public float hudPipY = -1f;
	public float hudRawmatsX = -1f;
	public float hudRawmatsY = -1f;
	public float hudMiningX = -1f;
	public float hudMiningY = -1f;
	public float hudComposterX = -1f;
	public float hudComposterY = -1f;
	public float hudCrystalMapX = -1f;
	public float hudCrystalMapY = -1f;
	public float menuX = -1f;
	public float menuY = -1f;
	public boolean menuPlaced = false;
	public String menuTab = "WORLD";
	public String changelogSeen = "";
	public float themePaneOpacity = 0.90f;
	public float hudOpacity = 0.90f;
	public String capeUrl = "";
	public String capePath = "";
	/** Client-side skin: a PNG on disk shown as your own skin, only on this client. */
	public boolean skinEnabled = false;
	public String skinPath = "";
	public boolean skinSlim = false;
	/** Your own text in place of other text, wherever it is drawn. */
	public boolean visualWordsEnabled = false;
	public boolean visualWordsMatchCase = false;
	public boolean visualWordsWhole = false;
	public java.util.List<VisualWord> visualWords = new java.util.ArrayList<>();
	public boolean nickEnabled = false;
	public String nick = "";
	public String nickStealTarget = "";
	public EntityVisuals playerVisuals = new EntityVisuals();
	public EntityVisuals mobVisuals = new EntityVisuals();
	public EntityVisuals starVisuals = starProfile();
	/** The floor 7 withers. */
	public EntityVisuals witherVisuals = witherProfile();
	public boolean nametagsEnabled = false;
	public boolean nametagSelf = false;
	/** Your own head tag (and name) above you in third person, even with Own nametag off. */
	public boolean ownHeadTag = true;
	public boolean nametagThroughWalls = false;
	public boolean nametagDistance = false;
	public String nametagStyle = "custom";
	public int nametagRange = 128;
	public float nametagScale = 1.0f;
	public float nametagOpacity = 1.0f;
	public boolean healthBarEnabled = false;
	public boolean healthBarPlayers = false;
	public boolean healthBarThroughWalls = false;
	public String healthBarSide = "right";
	public String healthBarStyle = "stray";
	public int healthBarFullRgb = 0x17EB17;
	public int healthBarEmptyRgb = 0xEB1717;
	public int healthBarRange = 48;
	public float healthBarWidth = 3f;
	public boolean boxEspEnabled = false;
	public boolean boxEspPlayers = false;
	public boolean boxEspThroughWalls = false;
	public int boxEspRange = 48;
	public int boxEspRgb = 0x2FB5FF;
	public float boxEspOpacity = 0.90f;
	public float boxEspFill = 0.12f;
	public float boxEspWidth = 2f;
	/** Size of every Stray menu on top of the window-height sizing: an index into MenuScale.LABELS, 100 % by default. */
	public int guiScale = 2;
	/** Set once guiScale counts the 85 % and 90 % steps. */
	public boolean guiScaleV2;
	public boolean menuStarfield = false;
	public boolean hudStarfield = false;
	public boolean accentOutlines = false;
	public int controlPaneRgb = 0x181818;
	public int controlPillRgb = 0x808080;
	public float controlPaneOpacity = 0.64f;
	public float controlPillOpacity = 0.17f;
	public float controlFrost = 0.62f;
	public boolean controlPaletteV2;
	public boolean featureTogglesOffV1;
	public String uiFont = "Minecraft";
	public boolean mobGlowEnabled = false;
	public boolean starMobEsp = false;
	public boolean starMobBats = false;
	public boolean starMobFels = false;
	public boolean starMobThroughWalls = false;
	public float starMobRadius = GlowBlurRadius.DEFAULT;
	public float starMobOpacity = 0.58f;
	public int starMobRgb = 0xFFD84A;
	public boolean mobGlowThroughWalls = false;
	public boolean blockOutlineGlow = false;
	public float blockOutlineOpacity = 0.58f;
	public int blockOutlineRgb = 0x2FB5FF;
	public String mobGlowId = "";
	public String mobGlowName = "";
	public java.util.List<String> mobGlowNames = new java.util.ArrayList<>();
	public java.util.List<String> mobGlowIds = new java.util.ArrayList<>();
	public float mobGlowRadius = GlowBlurRadius.DEFAULT;
	public float mobGlowOpacity = 0.58f;
	public int mobGlowRgb = 0x2FB5FF;
	public java.util.List<ItemSkin> itemSkins = new java.util.ArrayList<>();

	private StrayConfig() {
	}

	private static EntityVisuals starProfile() {
		EntityVisuals visuals = new EntityVisuals();
		visuals.glowRgb = 0xFFD84A;
		visuals.hazeColor = 0x59FFD84A;
		visuals.hazeOutline = 0xFFFFD84A;
		return visuals;
	}

	private static EntityVisuals witherProfile() {
		EntityVisuals visuals = new EntityVisuals();
		visuals.glowRgb = 0xFF5555;
		visuals.hazeColor = 0x59FF5555;
		visuals.hazeOutline = 0xFFFF5555;
		visuals.shaderRgb = 0xFF5555;
		visuals.shaderOutlineRgb = liftedOutlineRgb(0xFF5555);
		visuals.boxRgb = 0xFF5555;
		visuals.boxRange = 96;
		visuals.setThroughWalls(true);
		return visuals;
	}

	/** The star mobs' haze used to have fields of its own (up to 1.6.22). */
	private void migrateStarHaze(com.google.gson.JsonObject json) {
		starVisuals.hazeEnabled = json.has("starHaze") && json.get("starHaze").getAsBoolean();
		starVisuals.hazeThroughWalls = json.has("starHazeThroughWalls") && json.get("starHazeThroughWalls").getAsBoolean();
		starVisuals.hazeColor = json.has("starHazeColor") ? json.get("starHazeColor").getAsInt() : 0x59FFD84A;
		starVisuals.hazeOutline = 0xFF000000 | starVisuals.hazeColor;
		starVisuals.hazeBlur = json.has("starHazeBlur") ? json.get("starHazeBlur").getAsFloat() : 0.4f;
		starVisuals.hazeAmount = json.has("starHazeAmount") ? json.get("starHazeAmount").getAsFloat() : 0.5f;
	}

	private void migrateLegacyVisuals() {
		copyNametags(playerVisuals, nametagsEnabled, nametagThroughWalls, nametagDistance, nametagStyle, nametagRange, nametagScale, nametagOpacity);
		copyHealth(playerVisuals, healthBarEnabled && healthBarPlayers);
		copyHealth(mobVisuals, healthBarEnabled);
		copyBox(playerVisuals, boxEspEnabled && boxEspPlayers);
		copyBox(mobVisuals, boxEspEnabled);
		mobVisuals.glowEnabled = mobGlowEnabled;
		mobVisuals.glowThroughWalls = mobGlowThroughWalls;
		mobVisuals.glowRadius = mobGlowRadius;
		mobVisuals.glowOpacity = mobGlowOpacity;
		mobVisuals.glowRgb = mobGlowRgb;
		starVisuals.glowEnabled = starMobEsp;
		starVisuals.glowThroughWalls = starMobThroughWalls;
		starVisuals.glowRadius = starMobRadius;
		starVisuals.glowOpacity = starMobOpacity;
		starVisuals.glowRgb = starMobRgb == 0 ? 0xFFD84A : starMobRgb;
		copyShader(playerVisuals, playerFillEsp);
		copyShader(mobVisuals, playerFillMobs && playerFillEsp);
		copyShader(starVisuals, playerFillStarMobs);
	}

	private void migrateShaderVisuals() {
		copyShader(playerVisuals, playerFillEsp);
		copyShader(mobVisuals, playerFillMobs && playerFillEsp);
		copyShader(starVisuals, playerFillStarMobs);
	}

	private void copyShader(EntityVisuals visuals, boolean enabled) {
		visuals.shaderEnabled = enabled;
		visuals.shaderThroughWalls = playerFillThroughWalls;
		visuals.shaderSilhouette = playerFillSilhouette;
		visuals.shaderRgb = playerFillRgb;
		visuals.shaderOutlineRgb = playerFillOutlineRgb;
		visuals.shaderFill = playerFillFill;
		visuals.shaderOutline = playerFillOutline;
		visuals.shaderSmoke = playerFillSmoke;
		visuals.shaderStyle = playerFillStyle;
	}

	private void copyNametags(
		EntityVisuals visuals,
		boolean enabled,
		boolean through,
		boolean distance,
		String style,
		int range,
		float scale,
		float opacity
	) {
		visuals.nametagsEnabled = enabled;
		visuals.nametagThroughWalls = through;
		visuals.nametagDistance = distance;
		visuals.nametagStyle = style;
		visuals.nametagRange = range;
		visuals.nametagScale = scale;
		visuals.nametagOpacity = opacity;
	}

	private void copyHealth(EntityVisuals visuals, boolean enabled) {
		visuals.healthEnabled = enabled;
		visuals.healthThroughWalls = healthBarThroughWalls;
		visuals.healthSide = healthBarSide;
		visuals.healthStyle = healthBarStyle;
		visuals.healthFullRgb = healthBarFullRgb;
		visuals.healthEmptyRgb = healthBarEmptyRgb;
		visuals.healthRange = healthBarRange;
		visuals.healthWidth = healthBarWidth;
	}

	private void copyBox(EntityVisuals visuals, boolean enabled) {
		visuals.boxEnabled = enabled;
		visuals.boxThroughWalls = boxEspThroughWalls;
		visuals.boxRange = boxEspRange;
		visuals.boxRgb = boxEspRgb;
		visuals.boxOpacity = boxEspOpacity;
		visuals.boxFill = boxEspFill;
		visuals.boxWidth = boxEspWidth;
	}

	void syncLegacyVisuals() {
		if (playerVisuals == null || mobVisuals == null || starVisuals == null) {
			return;
		}
		nametagsEnabled = playerVisuals.nametagsEnabled;
		nametagThroughWalls = playerVisuals.nametagThroughWalls;
		nametagDistance = playerVisuals.nametagDistance;
		nametagStyle = playerVisuals.nametagStyle;
		nametagRange = playerVisuals.nametagRange;
		nametagScale = playerVisuals.nametagScale;
		nametagOpacity = playerVisuals.nametagOpacity;
		healthBarEnabled = anyHealth();
		healthBarPlayers = playerVisuals.healthEnabled;
		healthBarThroughWalls = playerVisuals.healthThroughWalls || mobVisuals.healthThroughWalls || starVisuals.healthThroughWalls;
		healthBarSide = playerVisuals.healthSide;
		healthBarStyle = playerVisuals.healthStyle;
		healthBarFullRgb = playerVisuals.healthFullRgb;
		healthBarEmptyRgb = playerVisuals.healthEmptyRgb;
		healthBarRange = playerVisuals.healthRange;
		healthBarWidth = playerVisuals.healthWidth;
		boxEspEnabled = anyBox();
		boxEspPlayers = playerVisuals.boxEnabled;
		boxEspThroughWalls = playerVisuals.boxThroughWalls || mobVisuals.boxThroughWalls || starVisuals.boxThroughWalls;
		boxEspRange = playerVisuals.boxRange;
		boxEspRgb = playerVisuals.boxRgb;
		boxEspOpacity = playerVisuals.boxOpacity;
		boxEspFill = playerVisuals.boxFill;
		boxEspWidth = playerVisuals.boxWidth;
		mobGlowEnabled = mobVisuals.glowEnabled;
		mobGlowThroughWalls = mobVisuals.glowThroughWalls;
		mobGlowRadius = mobVisuals.glowRadius;
		mobGlowOpacity = mobVisuals.glowOpacity;
		mobGlowRgb = mobVisuals.glowRgb;
		starMobEsp = starVisuals.glowEnabled;
		starMobThroughWalls = starVisuals.glowThroughWalls;
		starMobRadius = starVisuals.glowRadius;
		starMobOpacity = starVisuals.glowOpacity;
		starMobRgb = starVisuals.glowRgb;
		playerFillEsp = playerVisuals.shaderEnabled;
		playerFillMobs = mobVisuals.shaderEnabled;
		playerFillStarMobs = starVisuals.shaderEnabled;
		playerFillThroughWalls = playerVisuals.shaderThroughWalls
			|| mobVisuals.shaderThroughWalls
			|| starVisuals.shaderThroughWalls;
		playerFillSilhouette = playerVisuals.shaderSilhouette
			|| mobVisuals.shaderSilhouette
			|| starVisuals.shaderSilhouette;
		playerFillRgb = playerVisuals.shaderRgb;
		playerFillOutlineRgb = playerVisuals.shaderOutlineRgb;
		playerFillFill = playerVisuals.shaderFill;
		playerFillOutline = playerVisuals.shaderOutline;
		playerFillSmoke = playerVisuals.shaderSmoke;
		playerFillStyle = playerVisuals.shaderStyle;
	}

	public void normalizeMobGlowIds() {
		mobGlowIds = new java.util.ArrayList<>(MobCatalog.normalizeIds(mobGlowIds));
		mobGlowId = mobGlowIds.isEmpty() ? "" : mobGlowIds.get(0);
	}

	public boolean isMobGlowSelected(String id) {
		String key = MobCatalog.canonical(id);
		if (key == null || key.isEmpty()) {
			return false;
		}
		for (String selected : mobGlowIds) {
			if (key.equals(MobCatalog.canonical(selected))) {
				return true;
			}
		}
		return false;
	}

	/** Toggle a catalog id. Selecting a type while glow is off also turns glow on. */
	public void toggleMobGlow(String id) {
		String key = MobCatalog.canonical(id);
		if (key == null || key.isEmpty()) {
			return;
		}
		java.util.List<String> next = new java.util.ArrayList<>(MobCatalog.normalizeIds(mobGlowIds));
		if (next.contains(key)) {
			next.remove(key);
		} else {
			next.add(key);
			if (!mobVisuals.glowEnabled) {
				mobVisuals.glowEnabled = true;
			}
			if (!mobGlowEnabled) {
				mobGlowEnabled = true;
			}
		}
		mobGlowIds = next;
		mobGlowId = next.isEmpty() ? "" : next.get(0);
	}

	public java.util.List<String> nametagEspLabels() {
		normalizeNametagEsp();
		return mobGlowNames;
	}

	public java.util.List<String> nametagEspNeedles() {
		java.util.List<String> needles = new java.util.ArrayList<>();
		for (String label : nametagEspLabels()) {
			needles.add(label.toLowerCase(java.util.Locale.ROOT));
		}
		return needles;
	}

	public boolean addNametagEsp(String raw) {
		String label = raw == null ? "" : raw.trim();
		if (label.isEmpty()) {
			return false;
		}
		normalizeNametagEsp();
		for (String existing : mobGlowNames) {
			if (existing.equalsIgnoreCase(label)) {
				return false;
			}
		}
		if (mobGlowNames.size() >= 24) {
			mobGlowNames.remove(0);
		}
		mobGlowNames.add(label);
		if (!mobVisuals.glowEnabled) {
			mobVisuals.glowEnabled = true;
		}
		mobGlowEnabled = true;
		syncNametagEsp();
		return true;
	}

	public boolean removeNametagEsp(String raw) {
		String label = raw == null ? "" : raw.trim();
		if (label.isEmpty()) {
			return false;
		}
		normalizeNametagEsp();
		boolean removed = mobGlowNames.removeIf(existing -> existing.equalsIgnoreCase(label));
		if (removed) {
			syncNametagEsp();
		}
		return removed;
	}

	public void clearNametagEsp() {
		if (mobGlowNames == null) {
			mobGlowNames = new java.util.ArrayList<>();
		} else {
			mobGlowNames.clear();
		}
		syncNametagEsp();
	}

	public void normalizeNametagEsp() {
		java.util.List<String> next = new java.util.ArrayList<>();
		java.util.Set<String> seen = new java.util.HashSet<>();
		if (mobGlowNames != null) {
			for (String raw : mobGlowNames) {
				String label = raw == null ? "" : raw.trim();
				if (label.isEmpty()) {
					continue;
				}
				String key = label.toLowerCase(java.util.Locale.ROOT);
				if (seen.add(key)) {
					next.add(label);
				}
			}
		}
		if (next.isEmpty() && mobGlowName != null && !mobGlowName.isBlank()) {
			next.add(mobGlowName.trim());
		}
		mobGlowNames = next;
		syncNametagEsp();
	}

	private void syncNametagEsp() {
		if (mobGlowNames == null) {
			mobGlowNames = new java.util.ArrayList<>();
		}
		mobGlowName = mobGlowNames.isEmpty() ? "" : mobGlowNames.get(0);
	}

	public static StrayConfig get() {
		return instance;
	}

	public static void load() {
		Path path = Files.isRegularFile(PATH) ? PATH : LEGACY_PATH;
		if (!Files.isRegularFile(path)) {
			instance.saveNow();
			return;
		}

		try (Reader reader = Files.newBufferedReader(path)) {
			JsonObject json = JsonParser.parseReader(reader).getAsJsonObject();
			boolean[] resave = {false};
			StrayConfig loaded = decode(json, resave);
			if (loaded != null) {
				instance = loaded;
				instance.applyEdition();
				if (resave[0] || !path.equals(PATH)) {
					instance.saveNow();
				}
			}
		} catch (Exception exception) {
			Stray.LOGGER.warn("Could not read stray.json, using defaults (the old file is kept as stray.json.bad)", exception);
			dev.stray.client.util.SafeFiles.keepBroken(path);
			instance = new StrayConfig();
		}
		instance.applyEdition();
	}

	/**
	 * A config from its JSON with every default, clamp and migration that loading stray.json
	 * applies; {@code resave[0]} turns true when the result differs from the JSON. Null for JSON
	 * that isn't a config.
	 */
	public static StrayConfig decode(JsonObject json, boolean[] resave) {
		boolean dropCapeServerUrl = json.remove("capeServerUrl") != null;
		StrayConfig loaded = GSON.fromJson(json, StrayConfig.class);
		if (loaded == null) {
			return null;
		}
		{
				loaded.fillOpacity = clamp(loaded.fillOpacity, 0.08f, 0.85f);
				loaded.worldTintStrength = clamp(loaded.worldTintStrength, 0f, 1f);
				loaded.worldTintMode = normalizeWorldTintMode(loaded.worldTintMode);
				loaded.skyTintStrength = clamp(loaded.skyTintStrength, 0f, 1f);
				// Was tooltipStyleFrom with "common" as the default, which left out every menu button.
				if (!json.has("tooltipStyleMin") && json.has("tooltipStyleFrom") && json.get("tooltipStyleFrom").getAsInt() > 1) {
					loaded.tooltipStyleMin = json.get("tooltipStyleFrom").getAsInt();
				}
				if (!json.has("endSkybox")) {
					loaded.endSkybox = false;
				}
				if (!json.has("fogStart")) {
					loaded.fogStart = 0.12f;
				}
				if (!json.has("fogEnd")) {
					loaded.fogEnd = 0.72f;
				}
				loaded.fogStart = clamp(loaded.fogStart, 0f, 0.95f);
				loaded.fogEnd = clamp(loaded.fogEnd, 0.05f, 1f);
				if (!json.has("fogDensity") || !loaded.fogDensityInitialized && loaded.fogDensity <= 0f) {
					loaded.fogDensity = 1f;
				}
				loaded.fogDensity = clamp(loaded.fogDensity, 0f, 1f);
				loaded.fogDensityInitialized = true;
				loaded.aspectRatio = clamp(loaded.aspectRatio, 0.50f, 1.20f);
				loaded.motionBlurStrength = clamp(loaded.motionBlurStrength, 0f, 2f);
				loaded.motionBlurAlgorithm = normalizeMotionBlurAlgorithm(loaded.motionBlurAlgorithm);
				boolean legacyTheme = loaded.themePreset == null || loaded.themePreset.isBlank();
				if (legacyTheme) {
					loaded.themeAccentRgb = 0x2FB5FF;
					loaded.themePaneRgb = 0x0B0E14;
					loaded.themePreset = "cyan";
					loaded.uiAnimations = false;
				} else {
					loaded.themeAccentRgb = loaded.themeAccentRgb & 0xFFFFFF;
					if (loaded.themeAccentRgb == 0) {
						loaded.themeAccentRgb = 0x2FB5FF;
					}
					loaded.themePaneRgb = loaded.themePaneRgb & 0xFFFFFF;
					if (loaded.themePaneRgb == 0) {
						loaded.themePaneRgb = 0x0B0E14;
					}
				}
				if (loaded.capeUrl == null) {
					loaded.capeUrl = "";
				}
				if (loaded.nick == null) {
					loaded.nick = "";
				}
				if (loaded.nickStealTarget == null) {
					loaded.nickStealTarget = "";
				}
				if (loaded.changelogSeen == null) {
					loaded.changelogSeen = "";
				}
				loaded.nametagRange = clamp(loaded.nametagRange <= 0 ? 128 : loaded.nametagRange, 64, 256);
				if (loaded.healthBarSide == null) {
					loaded.healthBarSide = "right";
				}
				loaded.healthBarSide = normalizeHealthBarSide(loaded.healthBarSide);
				loaded.healthBarStyle = normalizeHealthBarStyle(loaded.healthBarStyle);
				loaded.healthBarFullRgb = loaded.healthBarFullRgb & 0xFFFFFF;
				if (!json.has("healthBarFullRgb") || loaded.healthBarFullRgb == 0) {
					loaded.healthBarFullRgb = 0x17EB17;
				}
				loaded.healthBarEmptyRgb = loaded.healthBarEmptyRgb & 0xFFFFFF;
				if (!json.has("healthBarEmptyRgb") || loaded.healthBarEmptyRgb == 0) {
					loaded.healthBarEmptyRgb = 0xEB1717;
				}
				loaded.healthBarRange = clamp(loaded.healthBarRange <= 0 ? 48 : loaded.healthBarRange, 16, 96);
				loaded.healthBarWidth = clamp(loaded.healthBarWidth <= 0f ? 3f : loaded.healthBarWidth, 1f, 6f);
				if (!json.has("boxEspEnabled")) {
					loaded.boxEspEnabled = false;
				}
				if (!json.has("boxEspPlayers")) {
					loaded.boxEspPlayers = false;
				}
				if (!json.has("boxEspThroughWalls")) {
					loaded.boxEspThroughWalls = false;
				}
				loaded.boxEspRange = clamp(loaded.boxEspRange <= 0 ? 48 : loaded.boxEspRange, 16, 96);
				loaded.boxEspRgb = loaded.boxEspRgb & 0xFFFFFF;
				if (!json.has("boxEspRgb") || loaded.boxEspRgb == 0) {
					loaded.boxEspRgb = 0x2FB5FF;
				}
				loaded.boxEspOpacity = clamp(loaded.boxEspOpacity <= 0f ? 0.90f : loaded.boxEspOpacity, 0.15f, 1f);
				loaded.boxEspFill = clamp(loaded.boxEspFill < 0f ? 0.12f : loaded.boxEspFill, 0f, 0.55f);
				loaded.boxEspWidth = clamp(loaded.boxEspWidth <= 0f ? 2f : loaded.boxEspWidth, 1f, 6f);
				if (!json.has("healthBarEnabled")) {
					loaded.healthBarEnabled = false;
				}
				if (!json.has("healthBarPlayers")) {
					loaded.healthBarPlayers = false;
				}
				if (!json.has("healthBarThroughWalls")) {
					loaded.healthBarThroughWalls = false;
				}
				loaded.nametagScale = clampHudScale(loaded.nametagScale);
				loaded.nametagOpacity = loaded.nametagOpacity <= 0f ? 1.0f : clamp(loaded.nametagOpacity, 0.15f, 1f);
				loaded.nametagStyle = normalizeNametagStyle(loaded.nametagStyle);
				if (!loaded.guiScaleV2) {
					if (json.has("guiScale") && loaded.guiScale >= 2) {
						loaded.guiScale += 2;
					} else if (!json.has("guiScale")) {
						loaded.guiScale = 2;
					}
					loaded.guiScaleV2 = true;
					resave[0] = true;
				}
				if (!json.has("controlPaletteV2")) {
					loaded.controlPaneRgb = 0x181818;
					loaded.controlPillRgb = 0x808080;
					loaded.controlPaneOpacity = 0.64f;
					loaded.controlPillOpacity = 0.17f;
					loaded.controlPaletteV2 = true;
				} else {
					if (loaded.controlPaneRgb == 0) {
						loaded.controlPaneRgb = 0x181818;
					}
					if (loaded.controlPillRgb == 0) {
						loaded.controlPillRgb = 0x808080;
					}
					loaded.controlPaneOpacity = clamp(loaded.controlPaneOpacity, 0.12f, 0.78f);
					loaded.controlPillOpacity = clamp(loaded.controlPillOpacity, 0.12f, 0.78f);
				}
				loaded.controlFrost = json.has("controlFrost")
					? clamp(loaded.controlFrost, 0f, 1f)
					: 0.62f;
				loaded.chatBar = clamp(loaded.chatBar, 0, 2);
				loaded.chatSlideMs = clamp(loaded.chatSlideMs, 0, 1000);
				loaded.strayGlass = Math.max(0, Math.min(100, loaded.strayGlass));
				loaded.strayLayout = Math.max(0, Math.min(1, loaded.strayLayout));
				if (loaded.strayListPanels == null) {
					loaded.strayListPanels = new java.util.HashMap<>();
				}
				loaded.strayTheme = Math.max(0, Math.min(5, loaded.strayTheme));
				loaded.strayCorners = Math.max(0, Math.min(2, loaded.strayCorners));
				loaded.strayDensity = Math.max(0, Math.min(2, loaded.strayDensity));
				loaded.uiFont = "Minecraft";
				if (!json.has("featureTogglesOffV1")) {
					loaded.boxOutline = false;
					loaded.throughWalls = false;
					loaded.matchSkyToWorld = false;
					loaded.uiAnimations = false;
					loaded.spotifyEnabled = false;
					loaded.titaniumEspThroughWalls = false;
					loaded.chestEspTracers = false;
					loaded.chestEspThroughWalls = false;
					loaded.loadoutsOpenAnim = false;
					loaded.profileViewerEnabled = false;
					loaded.autoClickerBlockBreaker = false;
					loaded.autoClickerTerminatorOnly = false;
					loaded.autoClickerEnableLeftClick = false;
					loaded.autoClickerEnableRightClick = false;
					loaded.autoExperimentsAutoClose = false;
					loaded.playerFillThroughWalls = false;
					loaded.playerFillMobs = false;
					loaded.inventoryHudHotbar = false;
					loaded.inventoryHudArmor = false;
					loaded.inventoryHudCount = false;
					loaded.hudScoreboard = false;
					loaded.starMobBats = false;
					loaded.starMobThroughWalls = false;
					loaded.mobGlowThroughWalls = false;
					loaded.featureTogglesOffV1 = true;
				}
				if (loaded.mobGlowName == null) {
					loaded.mobGlowName = "";
				}
				if (loaded.mobGlowNames == null) {
					loaded.mobGlowNames = new java.util.ArrayList<>();
				}
				loaded.normalizeNametagEsp();
				if (loaded.mobGlowIds == null) {
					loaded.mobGlowIds = new java.util.ArrayList<>();
				}
				if (loaded.mobGlowIds.isEmpty() && loaded.mobGlowId != null && !loaded.mobGlowId.isBlank()) {
					loaded.mobGlowIds.add(loaded.mobGlowId);
				}
				loaded.normalizeMobGlowIds();
				loaded.mobGlowRadius = clamp(loaded.mobGlowRadius <= 0f ? GlowBlurRadius.DEFAULT : loaded.mobGlowRadius, GlowBlurRadius.MIN, GlowBlurRadius.MAX);
				loaded.mobGlowOpacity = clamp(loaded.mobGlowOpacity <= 0f ? 0.58f : loaded.mobGlowOpacity, 0.15f, 0.90f);
				loaded.mobGlowRgb = loaded.mobGlowRgb & 0xFFFFFF;
				if (loaded.mobGlowRgb == 0) {
					loaded.mobGlowRgb = 0x2FB5FF;
				}
				loaded.starMobRadius = clamp(loaded.starMobRadius <= 0f ? GlowBlurRadius.DEFAULT : loaded.starMobRadius, GlowBlurRadius.MIN, GlowBlurRadius.MAX);
				loaded.starMobOpacity = clamp(loaded.starMobOpacity <= 0f ? 0.58f : loaded.starMobOpacity, 0.15f, 0.90f);
				loaded.starMobRgb = loaded.starMobRgb & 0xFFFFFF;
				if (loaded.starMobRgb == 0) {
					loaded.starMobRgb = 0xFFD84A;
				}
				loaded.blockOutlineOpacity = clamp(loaded.blockOutlineOpacity <= 0f ? 0.58f : loaded.blockOutlineOpacity, 0.15f, 0.90f);
				loaded.blockOutlineRgb = loaded.blockOutlineRgb & 0xFFFFFF;
				if (loaded.blockOutlineRgb == 0) {
					loaded.blockOutlineRgb = 0x2FB5FF;
				}
				loaded.gemstoneEspRange = clamp(loaded.gemstoneEspRange <= 0 ? 32 : loaded.gemstoneEspRange, 8, 64);
				loaded.gemstoneEspGems &= 0xFFF;
				if (!json.has("miningEspHaze")) {
					// The old default look; a style that was picked stays.
					loaded.gemstoneEspStyle = loaded.gemstoneEspStyle == 0 ? 3 : loaded.gemstoneEspStyle;
					loaded.titaniumEspStyle = loaded.titaniumEspStyle == 0 ? 3 : loaded.titaniumEspStyle;
				}
				loaded.gemstoneEspOpacity = json.has("gemstoneEspOpacity") ? clamp(loaded.gemstoneEspOpacity, 0.05f, 0.9f) : 0.32f;
				loaded.titaniumEspRange = clamp(loaded.titaniumEspRange <= 0 ? 48 : loaded.titaniumEspRange, 24, 80);
				loaded.titaniumEspRgb = loaded.titaniumEspRgb & 0xFFFFFF;
				if (loaded.titaniumEspRgb == 0) {
					loaded.titaniumEspRgb = 0xE8ECF2;
				}
				loaded.titaniumEspOpacity = json.has("titaniumEspOpacity")
					? clamp(loaded.titaniumEspOpacity, 0.08f, 0.85f)
					: 0.38f;
				if (!json.has("chestEspEnabled")) {
					loaded.chestEspEnabled = false;
				}
				if (!json.has("chestEspTracers")) {
					loaded.chestEspTracers = false;
				}
				if (!json.has("chestEspThroughWalls")) {
					loaded.chestEspThroughWalls = false;
				}
				if (!json.has("commandRingsEnabled")) {
					loaded.commandRingsEnabled = false;
				}
				if (!json.has("commandRingsRender")) {
					loaded.commandRingsRender = true;
				}
				if (!json.has("commandRingsRgb") || (loaded.commandRingsRgb & 0xFFFFFF) == 0) {
					loaded.commandRingsRgb = 0x2FB5FF;
				}
				if (!json.has("commandShortcutsEnabled")) {
					loaded.commandShortcutsEnabled = false;
				}
				if (!json.has("commandShortcutsPassArgs")) {
					loaded.commandShortcutsPassArgs = true;
				}
				if (loaded.commandKeys == null) {
					loaded.commandKeys = new java.util.ArrayList<>();
				}
				loaded.freecamSpeed = json.has("freecamSpeed") ? clamp(loaded.freecamSpeed <= 0f ? 1.0f : loaded.freecamSpeed, 0.05f, 8.0f) : 1.0f;
				loaded.freecamKey = blankKey(loaded.freecamKey, "key.keyboard.unknown");
				loaded.editorKey = blankKey(loaded.editorKey, "key.keyboard.unknown");
				if (!json.has("editorShowEdits")) {
					loaded.editorShowEdits = true;
				}
				if (loaded.editorPalette == null) {
					loaded.editorPalette = new java.util.ArrayList<>();
				}
				loaded.editorBrush = json.has("editorBrush") ? Math.max(0, Math.min(8, loaded.editorBrush)) : 2;
				if (loaded.commandShortcuts == null) {
					loaded.commandShortcuts = new java.util.ArrayList<>();
				}
				CommandShortcuts.normalize(loaded);
				dev.stray.client.visual.VisualWords.normalize(loaded);
				if (!json.has("nucleusAlertParts")) {
					loaded.nucleusAlertParts = false;
				}
				if (!json.has("nucleusAlertTools")) {
					loaded.nucleusAlertTools = false;
				}
				loaded.chestEspRgb = loaded.chestEspRgb & 0xFFFFFF;
				if (loaded.chestEspRgb == 0) {
					loaded.chestEspRgb = 0xF4C14E;
				}
				loaded.chestEspOpacity = json.has("chestEspOpacity")
					? clamp(loaded.chestEspOpacity, 0.08f, 0.85f)
					: 0.34f;
				if (loaded.itemSkins == null) {
					loaded.itemSkins = new java.util.ArrayList<>();
				}
				if (loaded.rawmatsItemId == null) {
					loaded.rawmatsItemId = "";
				}
				loaded.rawmatsCount = clampRawmatsCount(loaded.rawmatsCount);
				loaded.rawmatsMade = Math.clamp(loaded.rawmatsMade, 0L, loaded.rawmatsCount);
				loaded.musicHudLayout = normalizeMusicLayout(loaded.musicHudLayout);
				loaded.watermarkStyle = normalizeWatermarkStyle(loaded.watermarkStyle);
				if (loaded.musicApiToken == null) {
					loaded.musicApiToken = "";
				}
				if (!json.has("musicChatOffDefault")) {
					loaded.musicChatAnnounce = false;
					loaded.musicChatOffDefault = true;
				}
				if (!json.has("spotifyEnabled")) {
					loaded.spotifyEnabled = false;
				}
				if (loaded.spotifyRefreshToken == null) {
					loaded.spotifyRefreshToken = "";
				}
				if (loaded.spotifyAccessToken == null) {
					loaded.spotifyAccessToken = "";
				}
				loaded.uiFont = "Minecraft";
				if (!json.has("autoClickerEnabled")) {
					loaded.autoClickerEnabled = false;
				}
				if (!json.has("autoExperimentsEnabled")) {
					loaded.autoExperimentsEnabled = false;
				}
				if (!json.has("autoExperimentsSuperpairs")) {
					loaded.autoExperimentsSuperpairs = false;
				}
				if (!json.has("superpairsSkipBooks")) {
					loaded.superpairsSkipBooks = false;
					loaded.superpairsSkipTitanic = false;
					loaded.superpairsSkipXp = false;
					loaded.superpairsSkipBottles = false;
				}
				if (!json.has("superpairsSkipPets")) {
					loaded.superpairsSkipPets = false;
				}
				loaded.autoClickerCps = json.has("autoClickerCps")
					? clamp(loaded.autoClickerCps, 3.0f, 15.0f)
					: 5.0f;
				loaded.autoClickerLeftCps = json.has("autoClickerLeftCps")
					? clamp(loaded.autoClickerLeftCps, 3.0f, 15.0f)
					: 5.0f;
				loaded.autoClickerRightCps = json.has("autoClickerRightCps")
					? clamp(loaded.autoClickerRightCps, 3.0f, 15.0f)
					: 5.0f;
				if (loaded.autoClickerLeftKey == null || loaded.autoClickerLeftKey.isBlank()) {
					loaded.autoClickerLeftKey = "key.keyboard.unknown";
				}
				if (loaded.autoClickerRightKey == null || loaded.autoClickerRightKey.isBlank()) {
					loaded.autoClickerRightKey = "key.keyboard.unknown";
				}
				loaded.openGuiKey = blankKey(loaded.openGuiKey, "key.keyboard.right.shift");
				loaded.openLoadoutsKey = blankKey(loaded.openLoadoutsKey, "key.keyboard.unknown");
				loaded.loadoutSwapKey = blankKey(loaded.loadoutSwapKey, "key.keyboard.unknown");
				// Custom GUI became a setting: the module is on for anyone who used the menu or the swap key.
				if (!json.has("loadoutsEnabled")) {
					loaded.loadoutsEnabled = json.has("loadoutsMenuEnabled") && loaded.loadoutsMenuEnabled
						|| !"key.keyboard.unknown".equals(loaded.loadoutSwapKey);
					if (!json.has("loadoutsMenuEnabled")) {
						loaded.loadoutsMenuEnabled = true;
					}
				}
				if (!json.has("wardrobeEnabled")) {
					loaded.wardrobeEnabled = json.has("wardrobeMenuEnabled") && loaded.wardrobeMenuEnabled;
					if (!json.has("wardrobeMenuEnabled")) {
						loaded.wardrobeMenuEnabled = true;
					}
				}
				loaded.emptyVacuumKey = blankKey(loaded.emptyVacuumKey, "key.keyboard.unknown");
				loaded.pestPlotKey = blankKey(loaded.pestPlotKey, "key.keyboard.unknown");
				loaded.dianaWarpKey = blankKey(loaded.dianaWarpKey, "key.keyboard.unknown");
				if (loaded.dianaWarps == null) {
					loaded.dianaWarps = new java.util.ArrayList<>(java.util.List.of("wizard", "da", "castle"));
				}
				if (!json.has("emptyVacuumDelay")) {
					loaded.emptyVacuumDelay = 4;
				}
				loaded.emptyVacuumDelay = clamp(loaded.emptyVacuumDelay, 1, 10);
				loaded.loadoutSwapSlotA = clampLoadoutSwapSlot(loaded.loadoutSwapSlotA);
				loaded.loadoutSwapSlotB = clampLoadoutSwapSlot(loaded.loadoutSwapSlotB);
				if (!json.has("loadoutSwapSlotC")) {
					loaded.loadoutSwapSlotC = 3;
				}
				loaded.loadoutSwapSlotC = clampLoadoutSwapSlot(loaded.loadoutSwapSlotC);
				// Space roof's first default (95%) let the brick edges show through the sky.
				if (loaded.spaceRoofOpacity == 0.95f) {
					loaded.spaceRoofOpacity = 1f;
				}
				if (!json.has("loadoutSwapTri")) {
					loaded.loadoutSwapTri = false;
				}
				if (!json.has("loadoutSwapCursor")) {
					loaded.loadoutSwapCursor = 0;
				}
				loaded.loadoutSwapCursor = Math.max(0, loaded.loadoutSwapCursor);
				if (!json.has("loadoutHideDefault")) {
					loaded.loadoutHideDefault = true;
				}
				loaded.openWardrobeKey = blankKey(loaded.openWardrobeKey, "key.keyboard.unknown");
				loaded.openProfileKey = blankKey(loaded.openProfileKey, "key.keyboard.unknown");
				loaded.pastSalesKey = blankKey(loaded.pastSalesKey, "key.keyboard.h");
				loaded.chatPeekKey = blankKey(loaded.chatPeekKey, "key.keyboard.unknown");
				loaded.menuSlotKeys = normalizeMenuSlotKeys(loaded.menuSlotKeys);
				if (!json.has("profileViewerEnabled")) {
					loaded.profileViewerEnabled = false;
				}
				if (!json.has("storagePreviewEnabled")) {
					loaded.storagePreviewEnabled = false;
				}
				if (!json.has("storagePreviewHoldShift")) {
					loaded.storagePreviewHoldShift = false;
				}
				// The Stray menu is gone: the click GUI is the menu.
				loaded.clickGui = true;
				if (!json.has("themeChosen")) {
					loaded.themeChosen = false;
				}
				loaded.theme = normalizeTheme(json.has("theme") ? loaded.theme : loaded.clickGuiStyle);
				loaded.clickGuiStyle = loaded.theme;
				loaded.watermarkStyle = loaded.theme;
				loaded.uidDpi = Math.max(0, Math.min(5, loaded.uidDpi));
				if (loaded.pinnedFeatures == null) {
					loaded.pinnedFeatures = new java.util.ArrayList<>();
				}
				loaded.noCursorResetTimeout = json.has("noCursorResetTimeout")
					? Math.round(clamp(loaded.noCursorResetTimeout, 0, 1000) / 10f) * 10
					: 150;
				if (!json.has("themedChatEnabled")) {
					loaded.themedChatEnabled = false;
				}
				if (!json.has("pipEnabled")) {
					loaded.pipEnabled = false;
				}
				if (!json.has("pipFps") || loaded.pipFps < 30) {
					loaded.pipFps = 60;
				}
				loaded.pipFps = clamp(loaded.pipFps, 15, 60);
				loaded.pipOpacity = clamp(loaded.pipOpacity, 0.25f, 1f);
				if (loaded.pipWindowId == null) {
					loaded.pipWindowId = "";
				}
				if (loaded.pipWindowTitle == null) {
					loaded.pipWindowTitle = "";
				}
				if (!json.has("stashChatCompact")) {
					loaded.stashChatCompact = false;
				}
				if (!json.has("npcChatClean")) {
					loaded.npcChatClean = false;
				}
				if (!json.has("crystalHollowsScan")) {
					loaded.crystalHollowsScan = true;
				}
				if (!json.has("powderMiningEnabled")) {
					loaded.powderMiningEnabled = loaded.chestEspEnabled;
				}
				if (loaded.autoClickerLeftWhitelist == null) {
					loaded.autoClickerLeftWhitelist = new java.util.ArrayList<>();
				}
				if (loaded.autoClickerRightWhitelist == null) {
					loaded.autoClickerRightWhitelist = new java.util.ArrayList<>();
				}
				loaded.autoExperimentsClickDelay = json.has("autoExperimentsClickDelay")
					? Math.round(clamp(loaded.autoExperimentsClickDelay, 100, 1000))
					: 200;
				loaded.autoExperimentsDelayVariety = json.has("autoExperimentsDelayVariety")
					? Math.round(clamp(loaded.autoExperimentsDelayVariety, 0, 1000))
					: 50;
				loaded.autoExperimentsSerumCount = json.has("autoExperimentsSerumCount")
					? Math.round(clamp(loaded.autoExperimentsSerumCount, 0, 3))
					: 0;
				if (!json.has("legacySkullHold")) {
					loaded.legacySkullHold = false;
				}
				if (!json.has("legacyBackwardsWalk")) {
					loaded.legacyBackwardsWalk = false;
				}
				if (!json.has("signatureAccent") || (loaded.signatureAccent & 0xFFFFFF) == 0) {
					loaded.signatureAccent = 0xFF6A3D;
				}
				if (!json.has("waypoints")) {
					loaded.waypoints = false;
				}
				if (!json.has("monochrome")) {
					loaded.monochrome = false;
				}
				if (loaded.monochromeBlocks == null) {
					loaded.monochromeBlocks = new java.util.ArrayList<>();
				}
				if (!json.has("handOnlyBobbing")) {
					loaded.handOnlyBobbing = false;
				}
				if (!json.has("accentOutlines")) {
					loaded.accentOutlines = false;
				}
				if (!json.has("heldItemShaderEnabled")) {
					loaded.heldItemShaderEnabled = false;
				}
				if (!json.has("playerFillEsp")) {
					loaded.playerFillEsp = false;
				}
				if (!json.has("playerFillThroughWalls")) {
					loaded.playerFillThroughWalls = false;
				}
				if (!json.has("playerFillMobs")) {
					loaded.playerFillMobs = false;
				}
				if (!json.has("playerFillStarMobs")) {
					loaded.playerFillStarMobs = false;
				}
				if (!json.has("heldItemShaderSilhouette")) {
					loaded.heldItemShaderSilhouette = true;
				}
				if (!json.has("playerFillSilhouette")) {
					loaded.playerFillSilhouette = true;
				}
				loaded.heldItemShaderFill = json.has("heldItemShaderFill")
					? clamp(loaded.heldItemShaderFill, 0.08f, 0.85f)
					: 0.32f;
				loaded.heldItemShaderOutline = json.has("heldItemShaderOutline")
					? clamp(loaded.heldItemShaderOutline, 0.15f, 1.50f)
					: 0.90f;
				loaded.heldItemShaderSmoke = json.has("heldItemShaderSmoke")
					? clamp(loaded.heldItemShaderSmoke, 0.10f, 1.50f)
					: 0.55f;
				loaded.heldItemShaderStyle = normalizeHeldItemShaderStyle(loaded.heldItemShaderStyle);
				loaded.heldItemShaderRgb = loaded.heldItemShaderRgb & 0xFFFFFF;
				if (loaded.heldItemShaderRgb == 0) {
					loaded.heldItemShaderRgb = 0x4FD6EA;
				}
				loaded.heldItemShaderOutlineRgb = loaded.heldItemShaderOutlineRgb & 0xFFFFFF;
				if (!json.has("heldItemShaderOutlineRgb") || loaded.heldItemShaderOutlineRgb == 0) {
					loaded.heldItemShaderOutlineRgb = liftedOutlineRgb(loaded.heldItemShaderRgb);
				}
				loaded.playerFillRgb = loaded.playerFillRgb & 0xFFFFFF;
				if (!json.has("playerFillRgb") || loaded.playerFillRgb == 0) {
					loaded.playerFillRgb = loaded.heldItemShaderRgb == 0 ? 0x4FD6EA : loaded.heldItemShaderRgb & 0xFFFFFF;
				}
				loaded.playerFillOutlineRgb = loaded.playerFillOutlineRgb & 0xFFFFFF;
				if (!json.has("playerFillOutlineRgb") || loaded.playerFillOutlineRgb == 0) {
					loaded.playerFillOutlineRgb = liftedOutlineRgb(loaded.playerFillRgb);
				}
				loaded.playerFillFill = json.has("playerFillFill")
					? clamp(loaded.playerFillFill, 0.08f, 0.85f)
					: loaded.heldItemShaderFill;
				loaded.playerFillOutline = json.has("playerFillOutline")
					? clamp(loaded.playerFillOutline, 0.15f, 1.50f)
					: loaded.heldItemShaderOutline;
				loaded.playerFillSmoke = json.has("playerFillSmoke")
					? clamp(loaded.playerFillSmoke, 0.10f, 1.50f)
					: loaded.heldItemShaderSmoke;
				loaded.playerFillStyle = json.has("playerFillStyle")
					? normalizeHeldItemShaderStyle(loaded.playerFillStyle)
					: loaded.heldItemShaderStyle;
				loaded.musicApiPort = loaded.musicApiPort < 0 || loaded.musicApiPort > 65535
					? 0
					: loaded.musicApiPort;
				loaded.menuTab = normalizeMenuTab(loaded.menuTab);
				loaded.inventoryHudAnchor = normalizeInventoryHudAnchor(loaded.inventoryHudAnchor);
				loaded.inventoryHudScale = clampHudScale(loaded.inventoryHudScale);
				if (!json.has("inventoryHudBlur")) {
					loaded.inventoryHudBlur = true;
				}
				loaded.hudWatermarkScale = clampHudScale(loaded.hudWatermarkScale);
				loaded.hudMusicScale = clampHudScale(loaded.hudMusicScale);
				loaded.hudPipScale = clampHudScale(loaded.hudPipScale);
				loaded.hudRawmatsScale = clampHudScale(loaded.hudRawmatsScale);
				loaded.hudMiningScale = clampHudScale(loaded.hudMiningScale);
				loaded.hudComposterScale = json.has("hudComposterScale")
					? clampHudScale(loaded.hudComposterScale)
					: 1.00f;
				loaded.hudCrystalMapScale = json.has("hudCrystalMapScale")
					? clampHudScale(loaded.hudCrystalMapScale)
					: 1.00f;
				loaded.composterSpeed = clamp(loaded.composterSpeed, 0, 25);
				loaded.composterMultiDrop = clamp(loaded.composterMultiDrop, 0, 25);
				loaded.composterFuelCap = clamp(loaded.composterFuelCap, 0, 25);
				loaded.composterOrganicMatterCap = clamp(loaded.composterOrganicMatterCap, 0, 25);
				loaded.composterCostReduction = clamp(loaded.composterCostReduction, 0, 25);
				loaded.composterMaxOrganic = Math.max(0L, loaded.composterMaxOrganic);
				loaded.composterMaxFuel = Math.max(0L, loaded.composterMaxFuel);
				if (!json.has("farmingYawPitch")) {
					loaded.farmingYawPitch = false;
				}
				loaded.farmingYawPitchScale = json.has("farmingYawPitchScale")
					? clampHudScale(loaded.farmingYawPitchScale)
					: 1.00f;
				if (!json.has("autoDnaEnabled")) {
					loaded.autoDnaEnabled = false;
				}
				loaded.autoDnaClickDelay = json.has("autoDnaClickDelay")
					? Math.round(clamp(loaded.autoDnaClickDelay, 100, 1000))
					: 200;
				loaded.autoDnaDelayVariety = json.has("autoDnaDelayVariety")
					? Math.round(clamp(loaded.autoDnaDelayVariety, 0, 1000))
					: 50;
				loaded.autoExcavatorDelay = Math.round(clamp(loaded.autoExcavatorDelay, 100, 1000));
				loaded.autoExcavatorVariety = Math.round(clamp(loaded.autoExcavatorVariety, 0, 1000));
				loaded.autoExcavatorReopen = Math.round(clamp(loaded.autoExcavatorReopen, 300, 3000));
				if (!json.has("autoDnaAllowEnds")) {
					loaded.autoDnaAllowEnds = true;
				}
				if (!json.has("autoDnaBlockClose")) {
					loaded.autoDnaBlockClose = true;
				}
				if (!json.has("gardenPlotsWidget")) {
					loaded.gardenPlotsWidget = false;
				}
				if (!json.has("gardenPlotsCloseOnClick")) {
					loaded.gardenPlotsCloseOnClick = false;
				}
				if (!json.has("pestEspEnabled")) {
					loaded.pestEspEnabled = false;
				}
				if (!json.has("pestEspNametag")) {
					loaded.pestEspNametag = true;
				}
				if (!json.has("pestCooldownHudEnabled")) {
					loaded.pestCooldownHudEnabled = false;
				}
				if (!json.has("pestCooldownTitle")) {
					loaded.pestCooldownTitle = true;
				}
				if (!json.has("pestLoadoutSwap")) {
					loaded.pestLoadoutSwap = false;
				}
				if (!json.has("pestLoadoutLead")) {
					loaded.pestLoadoutLead = 3;
				}
				loaded.pestLoadoutLead = clamp(loaded.pestLoadoutLead, 0, 30);
				if (!json.has("pestLoadoutAt") || loaded.pestLoadoutAt == null || loaded.pestLoadoutAt.isBlank()) {
					loaded.pestLoadoutAtSeconds = loaded.pestLoadoutLead;
					loaded.pestLoadoutAt = formatPestClock(loaded.pestLoadoutLead);
				} else {
					int parsed = parsePestClock(loaded.pestLoadoutAt);
					if (parsed < 0) {
						loaded.pestLoadoutAtSeconds = 3;
						loaded.pestLoadoutAt = "0:03";
					} else {
						loaded.pestLoadoutAtSeconds = clamp(parsed, 0, 600);
						loaded.pestLoadoutAt = formatPestClock(loaded.pestLoadoutAtSeconds);
					}
				}
				if (loaded.customTitleTrigger == null) {
					loaded.customTitleTrigger = "";
				}
				if (loaded.customTitleText == null) {
					loaded.customTitleText = "";
				}
				if (loaded.customTitles == null) {
					loaded.customTitles = new java.util.ArrayList<>();
				}
				if (loaded.customTitles.isEmpty() && !loaded.customTitleTrigger.isBlank() && !loaded.customTitleText.isBlank()) {
					CustomTitleRule migrated = new CustomTitleRule();
					migrated.trigger = loaded.customTitleTrigger;
					migrated.title = loaded.customTitleText;
					loaded.customTitles.add(migrated);
				}
				loaded.customTitleTrigger = "";
				loaded.customTitleText = "";
				CustomTitle.normalize(loaded);
				boolean oldAlert = loaded.pestCooldownAlert == null || loaded.pestCooldownAlert.isBlank() || "Pest cooldown".equals(loaded.pestCooldownAlert);
				boolean oldAlertSub = loaded.pestCooldownAlertSub == null || loaded.pestCooldownAlertSub.isBlank() || "2:00 left".equals(loaded.pestCooldownAlertSub);
				if (!json.has("pestCooldownAlert") || loaded.pestCooldownAlert == null || loaded.pestCooldownAlert.isBlank() || (oldAlert && oldAlertSub)) {
					loaded.pestCooldownAlert = "Swap armor";
				}
				if (!json.has("pestCooldownAlertSub") || loaded.pestCooldownAlertSub == null || loaded.pestCooldownAlertSub.isBlank() || "2:00 left".equals(loaded.pestCooldownAlertSub)) {
					loaded.pestCooldownAlertSub = "5s left";
				}
				loaded.pestEspRgb = loaded.pestEspRgb & 0xFFFFFF;
				if (loaded.pestEspRgb == 0) {
					loaded.pestEspRgb = 0xB62F00;
				}
				loaded.pestEspOpacity = json.has("pestEspOpacity")
					? clamp(loaded.pestEspOpacity, 0.08f, 0.85f)
					: 0.38f;
				loaded.slotHotbar = hudSlot(loaded.slotHotbar);
				loaded.slotHealth = hudSlot(loaded.slotHealth);
				loaded.slotHunger = hudSlot(loaded.slotHunger);
				loaded.slotArmor = hudSlot(loaded.slotArmor);
				loaded.slotAir = hudSlot(loaded.slotAir);
				loaded.slotExperience = hudSlot(loaded.slotExperience);
				loaded.slotMount = hudSlot(loaded.slotMount);
				loaded.slotScoreboard = hudSlot(loaded.slotScoreboard);
				loaded.slotScoreboardStrip = hudSlot(loaded.slotScoreboardStrip);
				loaded.hudFont = clamp(loaded.hudFont, 0, 1);
				loaded.trajectoriesHazeBlur = clamp(loaded.trajectoriesHazeBlur, 0f, 1f);
				loaded.trajectoriesHazeAmount = clamp(loaded.trajectoriesHazeAmount, 0f, 1f);
				loaded.trajectoriesWidth = clamp(loaded.trajectoriesWidth, 0f, 8f);
				loaded.doorEspBlur = clamp(loaded.doorEspBlur, 0f, 1f);
				loaded.doorEspTint = clamp(loaded.doorEspTint, 0f, 1f);
				loaded.doorEspHaze = clamp(loaded.doorEspHaze, 0f, 1f);
				loaded.secretWaypointHaze = clamp(loaded.secretWaypointHaze, 0f, 1f);
				loaded.doorEspWidth = clamp(loaded.doorEspWidth, 0f, 8f);
				loaded.secretWaypointBlur = clamp(loaded.secretWaypointBlur, 0f, 1f);
				loaded.secretWaypointTint = clamp(loaded.secretWaypointTint, 0f, 1f);
				loaded.secretWaypointWidth = clamp(loaded.secretWaypointWidth, 0f, 8f);
				if (loaded.hudNoGlow == null) {
					loaded.hudNoGlow = new java.util.ArrayList<>();
				}
				loaded.hudGlowMode = clamp(loaded.hudGlowMode, 0, dev.stray.client.render.HudGlow.COLORS.length - 1);
				loaded.hudGlowSize = clamp(loaded.hudGlowSize, dev.stray.client.render.HudGlow.MIN_SIZE, dev.stray.client.render.HudGlow.MAX_SIZE);
				loaded.hudGlowStrength = clamp(loaded.hudGlowStrength, 0.05f, 1f);
				loaded.hudGlowSpeed = clamp(loaded.hudGlowSpeed, 0.25f, 3f);
				if (loaded.crosshairDesign == null) {
					loaded.crosshairDesign = "";
				}
				loaded.crosshairScale = clamp(loaded.crosshairScale, 1, dev.stray.client.visual.Crosshair.MAX_SCALE);
				loaded.crosshairOutline = clamp(loaded.crosshairOutline, 0, dev.stray.client.visual.Crosshair.MAX_OUTLINE);
				loaded.crosshairOpacity = clamp(loaded.crosshairOpacity, 0.05f, 1f);
				if (loaded.playerHudSlots == null) {
					loaded.playerHudSlots = new java.util.HashMap<>();
				}
				loaded.playerHudSlots.replaceAll((stat, slot) -> hudSlot(slot));
				loaded.scoreboardStyle = Math.max(0, Math.min(1, loaded.scoreboardStyle));
				loaded.scoreboardStripTeam = Math.max(0, Math.min(2, loaded.scoreboardStripTeam));
				loaded.slotGardenPest = hudSlot(loaded.slotGardenPest);
				loaded.slotGardenFever = hudSlot(loaded.slotGardenFever);
				loaded.slotScatha = hudSlot(loaded.slotScatha);
				loaded.slotDungeonMap = hudSlot(loaded.slotDungeonMap);
				loaded.slotF7Title = hudSlot(loaded.slotF7Title);
				loaded.slotF7Lightning = hudSlot(loaded.slotF7Lightning);
				loaded.slotF7Terminal = hudSlot(loaded.slotF7Terminal);
				loaded.slotF7Leaped = hudSlot(loaded.slotF7Leaped);
				loaded.slotRunSplits = hudSlot(loaded.slotRunSplits);
				loaded.slotP3Start = hudSlot(loaded.slotP3Start);
				if (loaded.p3StartLabel == null) {
					loaded.p3StartLabel = "";
				}
				loaded.slotForgeCraft = hudSlot(loaded.slotForgeCraft);
				loaded.slotFuel = hudSlot(loaded.slotFuel);
				loaded.slotCrystals = hudSlot(loaded.slotCrystals);
				loaded.slotPowders = hudSlot(loaded.slotPowders);
				loaded.slotPowderMining = hudSlot(loaded.slotPowderMining);
				loaded.slotProcTracker = hudSlot(loaded.slotProcTracker);
				loaded.slotCollection = hudSlot(loaded.slotCollection);
				loaded.slotCorpseProfit = hudSlot(loaded.slotCorpseProfit);
				if (loaded.corpseProfitData == null) {
					loaded.corpseProfitData = new java.util.HashMap<>();
				}
				loaded.corpseProfitData.values().removeIf(totals -> totals == null || totals.items == null);
				loaded.collectionTracked = loaded.collectionTracked == null ? "" : loaded.collectionTracked;
				if (loaded.marketRecentAuction == null) {
					loaded.marketRecentAuction = new java.util.ArrayList<>();
				}
				if (loaded.marketRecentBazaar == null) {
					loaded.marketRecentBazaar = new java.util.ArrayList<>();
				}
				if (loaded.collectionTotals == null) {
					loaded.collectionTotals = new java.util.HashMap<>();
				}
				loaded.slotPickaxeAbility = hudSlot(loaded.slotPickaxeAbility);
				if (loaded.hotmPresets == null) {
					loaded.hotmPresets = new java.util.LinkedHashMap<>();
				}
				loaded.hotmPresets.values().removeIf(java.util.Objects::isNull);
				if (loaded.hotmStats == null || loaded.hotmStats.length != 7) {
					loaded.hotmStats = new double[] {-1, -1, -1, -1, -1, -1, -1};
				}
				if (!json.has("hotmHelper") && json.has("autoHotm")) {
					loaded.hotmHelper = json.get("autoHotm").getAsBoolean();
				}
				if (loaded.storageNames == null) {
					loaded.storageNames = new java.util.LinkedHashMap<>();
				}
				if (loaded.pickaxeAbilityDurations == null) {
					loaded.pickaxeAbilityDurations = new java.util.LinkedHashMap<>();
				}
				if (loaded.pickaxeAbilityTicks == null) {
					loaded.pickaxeAbilityTicks = new java.util.LinkedHashMap<>();
				}
				if (loaded.positionAreas == null) {
					loaded.positionAreas = new java.util.ArrayList<>();
				}
				loaded.positionAreas.removeIf(java.util.Objects::isNull);
				for (dev.stray.client.dungeon.PositionAlerts.Area area : loaded.positionAreas) {
					area.name = area.name == null ? "" : area.name;
					area.from = area.from == null ? "" : area.from;
					area.to = area.to == null ? "" : area.to;
					area.message = area.message == null ? "" : area.message;
				}
				loaded.pinnedFeatures.replaceAll(name -> "Position alerts".equals(name) ? "Positions" : name);
				if (!json.has("miningHuds")) {
					// Mining HUDs became one module: on if any of them was on.
					loaded.miningHuds = loaded.miningHudEnabled || loaded.scathaHudEnabled || loaded.forgeCraftHud || loaded.crystalHollowsMap;
				}
				if (!json.has("diana")) {
					// The Sphinx solver moved into the Diana module.
					loaded.diana = loaded.sphinxSolver;
					loaded.sphinxSolver = true;
				}
				if (loaded.forgeCraftGoals == null) {
					loaded.forgeCraftGoals = new java.util.LinkedHashMap<>();
				}
				loaded.slotAutoHotbar = hudSlot(loaded.slotAutoHotbar);
				loaded.slotM4Timer = hudSlot(loaded.slotM4Timer);
				loaded.slotM4Bear = hudSlot(loaded.slotM4Bear);
				loaded.slotM4Splits = hudSlot(loaded.slotM4Splits);
				loaded.slotM4Stun = hudSlot(loaded.slotM4Stun);
				loaded.slotM4Tac = hudSlot(loaded.slotM4Tac);
				loaded.slotM4Rabbits = hudSlot(loaded.slotM4Rabbits);
				loaded.slotM4Overkill = hudSlot(loaded.slotM4Overkill);
				loaded.slotM4Mobs = hudSlot(loaded.slotM4Mobs);
				if (loaded.forgeReadyAt == null) {
					loaded.forgeReadyAt = new java.util.TreeMap<>();
				}
				if (loaded.miningFx == null) {
					loaded.miningFx = new dev.stray.client.mining.fx.FxConfig();
				}
				loaded.miningFx.clamp();
				if (loaded.m4 == null) {
					loaded.m4 = new dev.stray.client.dungeon.m4.M4Config();
				}
				if (!loaded.m4.enabledMigrated) {
					// Before "M4 Features" each M4 feature was its own module: keep them running if any was on.
					dev.stray.client.dungeon.m4.M4Config m = loaded.m4;
					m.enabled = m.spiritBear || m.highlight || m.waypoints || m.timer || m.stun || m.overkill || m.titles || m.mobCounter
						|| m.decoy || m.tac || m.hideMessages || m.extraStats || m.sounds || m.renderOptimizer || m.trajectories || m.rabbits;
					m.enabledMigrated = true;
				}
				// Hand-edited values outside what the sliders allow would stall the clicks.
				loaded.terminalFirstClickDelay = Math.max(0, Math.min(8, loaded.terminalFirstClickDelay));
				loaded.terminalScale = Math.max(50, Math.min(200, loaded.terminalScale));
				loaded.leapMenuWait = Math.max(0, Math.min(20, loaded.leapMenuWait));
				loaded.terminalHighlightStyle = Math.max(0, Math.min(1, loaded.terminalHighlightStyle));
				loaded.secretHitboxMode = Math.max(0, Math.min(2, loaded.secretHitboxMode));
				loaded.secretHitboxLeverSize = Math.max(0.5f, Math.min(1f, loaded.secretHitboxLeverSize));
				loaded.secretHitboxButtonSize = Math.max(0.375f, Math.min(1f, loaded.secretHitboxButtonSize));
				loaded.etherwarpAimSpeed = Math.max(1, Math.min(100, loaded.etherwarpAimSpeed));
				loaded.etherwarpAimRange = Math.max(0.5f, Math.min(180f, loaded.etherwarpAimRange));
				loaded.etherwarpAimDelay = Math.max(0, Math.min(300, loaded.etherwarpAimDelay));
				if ((loaded.etherwarpAimRgb & 0xFFFFFF) == 0) {
					loaded.etherwarpAimRgb = 0xB57CFF;
				}
				loaded.etherwarpAimAlpha = Math.max(0, Math.min(255, loaded.etherwarpAimAlpha));
				loaded.etherwarpAimSwapBackTicks = Math.max(1, Math.min(20, loaded.etherwarpAimSwapBackTicks));
				loaded.etherwarpAimStyle = Math.max(0, Math.min(3, loaded.etherwarpAimStyle));
				loaded.etherwarpAimNextAlpha = Math.max(0, Math.min(255, loaded.etherwarpAimNextAlpha));
				if ((loaded.etherwarpAimNextRgb & 0xFFFFFF) == 0) {
					loaded.etherwarpAimNextRgb = 0x52E08A;
				}
				loaded.alignTriggerbotDelay = Math.max(10, Math.min(400, loaded.alignTriggerbotDelay));
				loaded.autoI4AttackSpeed = Math.max(0, Math.min(150, loaded.autoI4AttackSpeed));
				loaded.autoI4AimSpeed = Math.max(50, Math.min(200, loaded.autoI4AimSpeed));
				loaded.autoI4Overaim = Math.max(0, Math.min(100, loaded.autoI4Overaim));
				loaded.autoI4ReactionMs = Math.max(0, Math.min(400, loaded.autoI4ReactionMs));
				loaded.dungeonMapRoomInfo = Math.floorMod(loaded.dungeonMapRoomInfo, 5);
				loaded.dungeonMapStyle = Math.floorMod(loaded.dungeonMapStyle, 2);
				loaded.uidAnimMs = clamp(loaded.uidAnimMs, 0, 600);
				loaded.dungeonMapPlayerNames = Math.floorMod(loaded.dungeonMapPlayerNames, 3);
				loaded.dungeonMapTextScale = clamp(loaded.dungeonMapTextScale, 40, 150);
				loaded.dungeonMapCheckmarkScale = clamp(loaded.dungeonMapCheckmarkScale, 30, 150);
				loaded.dungeonMapDoorWidth = clamp(loaded.dungeonMapDoorWidth, 6, 10);
				loaded.dungeonMapBorderWidth = clamp(loaded.dungeonMapBorderWidth, 0, 5);
				loaded.dungeonMapUndiscoveredTint = clamp(loaded.dungeonMapUndiscoveredTint, 0, 100);
				loaded.dungeonMapHeadScale = clamp(loaded.dungeonMapHeadScale, 30, 150);
				loaded.dungeonMapNameScale = clamp(loaded.dungeonMapNameScale, 30, 150);
				loaded.slotSlayer = hudSlot(loaded.slotSlayer);
				loaded.slotSlayerProfit = hudSlot(loaded.slotSlayerProfit);
				loaded.slotSlayerRng = hudSlot(loaded.slotSlayerRng);
				loaded.slotSlayerKills = hudSlot(loaded.slotSlayerKills);
				loaded.slotSlayerDagger = hudSlot(loaded.slotSlayerDagger);
				loaded.slotSlayerPillar = hudSlot(loaded.slotSlayerPillar);
				loaded.slotSlayerFrenzy = hudSlot(loaded.slotSlayerFrenzy);
				loaded.slotSlayerLevel = hudSlot(loaded.slotSlayerLevel);
				loaded.slotPartyStats = hudSlot(loaded.slotPartyStats);
				loaded.partyStatsMode = Math.clamp(loaded.partyStatsMode, 0, 2);
				loaded.partyStatsSeconds = Math.clamp(loaded.partyStatsSeconds, 3, 30);
				if (loaded.slayer == null) {
					loaded.slayer = new SlayerSettings();
				}
				loaded.shadowOpacity = json.has("shadowOpacity") ? clamp(loaded.shadowOpacity, 0.20f, 1f) : 0.78f;
				loaded.themePaneOpacity = loaded.themePaneOpacity <= 0f
					? 0.90f
					: clamp(loaded.themePaneOpacity, 0.20f, 1f);
				loaded.hudOpacity = loaded.hudOpacity <= 0f
					? 0.90f
					: clamp(loaded.hudOpacity, 0.20f, 1f);
				if (loaded.playerVisuals == null) {
					loaded.playerVisuals = new EntityVisuals();
				}
				if (loaded.mobVisuals == null) {
					loaded.mobVisuals = new EntityVisuals();
				}
				if (loaded.starVisuals == null) {
					loaded.starVisuals = starProfile();
				}
				if (!json.has("playerVisuals")) {
					loaded.migrateLegacyVisuals();
				} else if (!json.getAsJsonObject("playerVisuals").has("shaderEnabled")) {
					loaded.migrateShaderVisuals();
				}
				if (loaded.witherVisuals == null) {
					loaded.witherVisuals = witherProfile();
				}
				if (!json.has("starVisuals") || !json.get("starVisuals").isJsonObject() || !json.getAsJsonObject("starVisuals").has("hazeEnabled")) {
					loaded.migrateStarHaze(json);
				}
				loaded.playerVisuals.clamp();
				loaded.witherVisuals.clamp();
				loaded.mobVisuals.clamp();
				loaded.starVisuals.clamp();
				loaded.syncLegacyVisuals();
				resave[0] |= dropCapeServerUrl;
		}
		return loaded;
	}

	/** Swaps in another config (a saved one being loaded) and writes it to stray.json. */
	public static void replace(StrayConfig next) {
		instance = next;
		instance.applyEdition();
		instance.saveNow();
	}

	/** This config as JSON, the way stray.json stores it. */
	public JsonObject toJson() {
		return GSON.toJsonTree(this).getAsJsonObject();
	}

	/**
	 * Stray Legit: ESP never draws through walls, and features the legit build leaves out stay
	 * off even in a config copied from the full build.
	 */
	void applyEdition() {
		if (!dev.stray.Edition.LEGIT) {
			return;
		}
		throughWalls = false;
		pestEspThroughWalls = false;
		crystalHollowsThroughWalls = false;
		titaniumEspThroughWalls = false;
		corpseEspThroughWalls = false;
		gemstoneEspThroughWalls = false;
		chestEspThroughWalls = false;
		playerFillThroughWalls = false;
		nametagThroughWalls = false;
		healthBarThroughWalls = false;
		boxEspThroughWalls = false;
		starMobThroughWalls = false;
		mobGlowThroughWalls = false;
		for (EntityVisuals visuals : new EntityVisuals[] {playerVisuals, mobVisuals, starVisuals, witherVisuals}) {
			if (visuals != null) {
				visuals.glowThroughWalls = false;
				visuals.nametagThroughWalls = false;
				visuals.healthThroughWalls = false;
				visuals.boxThroughWalls = false;
				visuals.shaderThroughWalls = false;
				visuals.hazeThroughWalls = false;
				visuals.hazeEnabled = false;
			}
		}
		autoClickerEnabled = false;
		autoExperimentsEnabled = false;
		autoDnaEnabled = false;
		autoExcavator = false;
		pestLoadoutSwap = false;
		loadoutsEnabled = false;
		wardrobeEnabled = false;
		commandRingsEnabled = false;
	}

	/**
	 * Saves soon instead of right away. Many callers save after each chat line,
	 * pickup or toggle; serialising the whole config and writing the file every
	 * time stalled the render thread. Calls within the delay share one write,
	 * and anything still pending is written when the game closes.
	 */
	public void save() {
		if (SAVE_QUEUED.compareAndSet(false, true)) {
			SAVER.schedule(() -> {
				net.minecraft.client.Minecraft client = net.minecraft.client.Minecraft.getInstance();
				if (client == null) {
					flushSave();
				} else {
					client.execute(StrayConfig::flushSave);
				}
			}, SAVE_DELAY_MS, java.util.concurrent.TimeUnit.MILLISECONDS);
		}
	}

	/** Writes now if a save is waiting (called on game close and before reading the file back). */
	public static void flushSave() {
		if (SAVE_QUEUED.getAndSet(false)) {
			instance.saveNow();
		}
	}

	/** Writes the config file immediately on the calling thread. */
	public void saveNow() {
		SAVE_QUEUED.set(false);
		try {
			if (playerVisuals != null) {
				playerVisuals.clamp();
			}
			if (mobVisuals != null) {
				mobVisuals.clamp();
			}
			if (witherVisuals != null) {
				witherVisuals.clamp();
			}
			if (starVisuals != null) {
				starVisuals.clamp();
			}
			syncLegacyVisuals();
			dev.stray.client.util.SafeFiles.write(PATH, GSON.toJson(this));
		} catch (IOException exception) {
			Stray.LOGGER.warn("Could not write stray.json", exception);
		}
	}

	public boolean worldTintUsesLightmap() {
		return "lightmap".equalsIgnoreCase(worldTintMode);
	}

	public void cycleWorldTintMode() {
		worldTintMode = worldTintUsesLightmap() ? "shader" : "lightmap";
	}

	public String worldTintModeLabel() {
		return worldTintUsesLightmap() ? "Lightmap" : "Shader";
	}

	public void cycleRawmatsMode() {
		rawmatsEnchanted = !rawmatsEnchanted;
	}

	public String rawmatsModeLabel() {
		return rawmatsEnchanted ? "Enchanted" : "Raw";
	}

	public void cycleRawmatsDisplay() {
		rawmatsRemaining = !rawmatsRemaining;
	}

	public String rawmatsDisplayLabel() {
		return rawmatsRemaining ? "Remaining" : "Percent";
	}

	public static long clampRawmatsCount(long count) {
		if (count < 1L) {
			return 1L;
		}
		return Math.min(count, 999_999L);
	}

	private static String normalizeWatermarkStyle(String style) {
		return normalizeTheme(style);
	}

	/** One of the looks (Minecraft, Modern = "panels", Skeet = "uid"); anything else, the removed Shadow and Expressive included, is Minecraft. */
	public boolean fuelOn() {
		return miningHuds && miningFuel;
	}

	public boolean pickaxeAbilityOn() {
		return miningHuds && pickaxeAbilityHud;
	}

	public boolean powderHudOn() {
		return powderMiningEnabled && powderMiningHud;
	}

	public boolean powdersOn() {
		return miningHuds && miningPowders;
	}

	public boolean crystalsOn() {
		return miningHuds && crystalsHud;
	}

	public boolean miningHudOn() {
		return miningHuds && miningHudEnabled;
	}

	public boolean scathaOn() {
		return miningHuds && scathaHudEnabled;
	}

	public boolean forgeOn() {
		return miningHuds && forgeCraftHud;
	}

	public boolean chMapOn() {
		return miningHuds && crystalHollowsMap;
	}

	public static String normalizeTheme(String style) {
		return "signature";
	}

	public static final String[] MUSIC_LAYOUTS = {"card", "compact", "poster", "dock", "bar"};
	public static final String[] MUSIC_LAYOUT_LABELS = {"Card", "Compact", "Poster", "Dock", "Bar"};

	public int musicLayoutIndexOf() {
		return musicLayoutIndex();
	}

	public void setMusicLayout(String layout) {
		musicHudLayout = normalizeMusicLayout(layout);
	}

	private int musicLayoutIndex() {
		String current = normalizeMusicLayout(musicHudLayout);
		for (int i = 0; i < MUSIC_LAYOUTS.length; i++) {
			if (MUSIC_LAYOUTS[i].equals(current)) {
				return i;
			}
		}
		return 0;
	}

	public static String normalizeMusicLayout(String value) {
		if (value == null) {
			return "card";
		}
		String key = value.trim().toLowerCase(java.util.Locale.ROOT);
		for (String layout : MUSIC_LAYOUTS) {
			if (layout.equals(key)) {
				return layout;
			}
		}
		if ("stacked".equals(key) || "cover".equals(key)) {
			return "poster";
		}
		if ("thin".equals(key) || "banner".equals(key)) {
			return "dock";
		}
		if ("mini".equals(key) || "small".equals(key)) {
			return "compact";
		}
		return "card";
	}

	public EntityVisuals visuals(EntityKind kind) {
		return switch (kind) {
			case PLAYER -> playerVisuals;
			case MOB -> mobVisuals;
			case STAR -> starVisuals;
			case WITHER -> witherVisuals;
		};
	}

	public boolean anyGlow() {
		return playerVisuals.outlined() || mobVisuals.outlined() || starVisuals.outlined() || witherVisuals.outlined();
	}

	public boolean anyHaze() {
		return playerVisuals.hazed() || mobVisuals.hazed() || starVisuals.hazed() || witherVisuals.hazed();
	}

	public boolean anyHealth() {
		return playerVisuals.healthEnabled || mobVisuals.healthEnabled || starVisuals.healthEnabled;
	}

	public boolean anyBox() {
		return playerVisuals.boxEnabled || mobVisuals.boxEnabled || starVisuals.boxEnabled || witherVisuals.boxEnabled;
	}

	public boolean anyShader() {
		return playerVisuals.shaderEnabled || mobVisuals.shaderEnabled || starVisuals.shaderEnabled || witherVisuals.shaderEnabled;
	}

	public boolean anyShaderSilhouette() {
		return playerVisuals.shaderEnabled && playerVisuals.shaderSilhouette
			|| mobVisuals.shaderEnabled && mobVisuals.shaderSilhouette
			|| starVisuals.shaderEnabled && starVisuals.shaderSilhouette
			|| witherVisuals.shaderEnabled && witherVisuals.shaderSilhouette;
	}


	public static String normalizeHealthBarSide(String side) {
		return "left".equalsIgnoreCase(side) ? "left" : "right";
	}

	public static String normalizeHealthBarStyle(String style) {
		if (style == null) {
			return "stray";
		}
		String key = style.trim().toLowerCase();
		if (key.equals("csgo") || key.equals("cs") || key.equals("source")) {
			return "csgo";
		}
		return "stray";
	}

	public enum MotionBlurAlgorithm {
		VELOCITY_BASED,
		FRAME_BLENDING,
		HYBRID_BLENDING,
		ACCUMULATION_MAX,
		ACCUMULATION_MIX
	}

	private static final String[] MOTION_BLUR_IDS = {
		"velocity", "blend", "hybrid", "accum_max", "accum_mix"
	};
	private static final String[] MOTION_BLUR_LABELS = {
		"Velocity", "Blend", "Hybrid", "Accum max", "Accum mix"
	};

	public MotionBlurAlgorithm motionBlurAlgorithm() {
		return switch (normalizeMotionBlurAlgorithm(motionBlurAlgorithm)) {
			case "blend" -> MotionBlurAlgorithm.FRAME_BLENDING;
			case "hybrid" -> MotionBlurAlgorithm.HYBRID_BLENDING;
			case "accum_max" -> MotionBlurAlgorithm.ACCUMULATION_MAX;
			case "accum_mix" -> MotionBlurAlgorithm.ACCUMULATION_MIX;
			default -> MotionBlurAlgorithm.VELOCITY_BASED;
		};
	}

	public boolean motionBlurUsesVelocity() {
		MotionBlurAlgorithm algorithm = motionBlurAlgorithm();
		return algorithm == MotionBlurAlgorithm.VELOCITY_BASED || algorithm == MotionBlurAlgorithm.HYBRID_BLENDING;
	}

	public boolean motionBlurAllowsRefreshScale() {
		return motionBlurAlgorithm() == MotionBlurAlgorithm.VELOCITY_BASED;
	}

	public void cycleMotionBlurAlgorithm() {
		int index = 0;
		String current = normalizeMotionBlurAlgorithm(motionBlurAlgorithm);
		for (int i = 0; i < MOTION_BLUR_IDS.length; i++) {
			if (MOTION_BLUR_IDS[i].equals(current)) {
				index = i;
				break;
			}
		}
		motionBlurAlgorithm = MOTION_BLUR_IDS[(index + 1) % MOTION_BLUR_IDS.length];
	}

	public String motionBlurAlgorithmLabel() {
		String current = normalizeMotionBlurAlgorithm(motionBlurAlgorithm);
		for (int i = 0; i < MOTION_BLUR_IDS.length; i++) {
			if (MOTION_BLUR_IDS[i].equals(current)) {
				return MOTION_BLUR_LABELS[i];
			}
		}
		return MOTION_BLUR_LABELS[0];
	}

	public static String normalizeMotionBlurAlgorithm(String value) {
		if (value == null) {
			return "velocity";
		}
		return switch (value.toLowerCase()) {
			case "blend", "frame", "frame_blending", "frame-blending" -> "blend";
			case "hybrid", "hybrid_blending", "hybrid-blending" -> "hybrid";
			case "accum_max", "accumulation_max", "max" -> "accum_max";
			case "accum_mix", "accumulation_mix", "mix" -> "accum_mix";
			default -> "velocity";
		};
	}

	public void cycleHeldItemShaderStyle() {
		heldItemShaderStyle = nextShaderStyle(heldItemShaderStyle);
	}

	public String heldItemShaderStyleLabel() {
		return shaderStyleLabel(heldItemShaderStyle);
	}

	public float heldItemShaderStyleIndex() {
		return shaderStyleIndex(heldItemShaderStyle);
	}

	public static String nextShaderStyle(String style) {
		return switch (normalizeHeldItemShaderStyle(style)) {
			case "stars" -> "portal";
			case "portal" -> "galaxy";
			case "galaxy" -> "smoke";
			default -> "stars";
		};
	}

	public static String shaderStyleLabel(String style) {
		return switch (normalizeHeldItemShaderStyle(style)) {
			case "stars" -> "Stars";
			case "portal" -> "Portal";
			case "galaxy" -> "Galaxy";
			default -> "Smoke";
		};
	}

	public static float shaderStyleIndex(String style) {
		return switch (normalizeHeldItemShaderStyle(style)) {
			case "stars" -> 1f;
			case "portal" -> 2f;
			case "galaxy" -> 3f;
			default -> 0f;
		};
	}

	public static String normalizeHeldItemShaderStyle(String style) {
		if (style == null) {
			return "smoke";
		}
		return switch (style.toLowerCase(java.util.Locale.ROOT)) {
			case "stars", "star", "starry", "sky" -> "stars";
			case "portal", "end", "end_portal", "endportal", "end portal" -> "portal";
			case "galaxy", "milky", "milkyway", "milky way", "blackhole", "black hole" -> "galaxy";
			default -> "smoke";
		};
	}

	public static String normalizeNametagStyle(String style) {
		return "vanilla".equalsIgnoreCase(style) ? "vanilla" : "custom";
	}

	public static String normalizeInventoryHudAnchor(String anchor) {
		if (anchor == null) {
			return "bottom_right";
		}
		return switch (anchor) {
			case "top_left", "top_right", "bottom_left", "bottom_right" -> anchor;
			default -> "bottom_right";
		};
	}

	public void cycleLoadoutSwapSlotA() {
		loadoutSwapSlotA = clampLoadoutSwapSlot(loadoutSwapSlotA) % LOADOUTS_PER_PAGE + 1;
		save();
	}

	public void cycleLoadoutSwapSlotB() {
		loadoutSwapSlotB = clampLoadoutSwapSlot(loadoutSwapSlotB) % LOADOUTS_PER_PAGE + 1;
		save();
	}

	public void cycleLoadoutSwapSlotC() {
		loadoutSwapSlotC = clampLoadoutSwapSlot(loadoutSwapSlotC) % LOADOUTS_PER_PAGE + 1;
		save();
	}

	public String loadoutSwapSlotALabel() {
		return String.valueOf(clampLoadoutSwapSlot(loadoutSwapSlotA));
	}

	public String loadoutSwapSlotBLabel() {
		return String.valueOf(clampLoadoutSwapSlot(loadoutSwapSlotB));
	}

	public String loadoutSwapSlotCLabel() {
		return String.valueOf(clampLoadoutSwapSlot(loadoutSwapSlotC));
	}

	/** Seconds left on the pest cooldown when Auto loadout equips the spawn set. */
	public int spawnSwapSeconds() {
		int parsed = parsePestClock(pestLoadoutAt);
		if (parsed >= 0) {
			return clamp(parsed, 0, 600);
		}
		return clamp(pestLoadoutAtSeconds, 0, 600);
	}

	/** {@code 2:48} or a plain number of seconds. {@code -1} when the text is incomplete. */
	public static int parsePestClock(String text) {
		if (text == null) {
			return -1;
		}
		String trimmed = text.trim();
		if (trimmed.isEmpty()) {
			return -1;
		}
		int colon = trimmed.indexOf(':');
		try {
			if (colon < 0) {
				int seconds = pestNumber(trimmed);
				return seconds < 0 ? -1 : seconds;
			}
			if (trimmed.indexOf(':', colon + 1) >= 0) {
				return -1;
			}
			String minutesText = trimmed.substring(0, colon);
			String secondsText = trimmed.substring(colon + 1);
			if (minutesText.isEmpty() || secondsText.isEmpty()) {
				return -1;
			}
			int minutes = pestNumber(minutesText);
			int seconds = pestNumber(secondsText);
			if (minutes < 0 || seconds < 0 || seconds >= 60) {
				return -1;
			}
			return minutes * 60 + seconds;
		} catch (NumberFormatException ignored) {
			return -1;
		}
	}

	/** A number of the clock, which can be a sum; -1 when it isn't complete. */
	private static int pestNumber(String text) {
		return (int) Math.max(-1, Math.min(6000, dev.stray.client.util.MathText.whole(text, false, -1)));
	}

	public static String formatPestClock(int totalSeconds) {
		int clamped = clamp(totalSeconds, 0, 600);
		return (clamped / 60) + ":" + String.format(Locale.ROOT, "%02d", clamped % 60);
	}

	public void commitPestLoadoutAt() {
		int parsed = parsePestClock(pestLoadoutAt);
		if (parsed < 0) {
			pestLoadoutAt = formatPestClock(pestLoadoutAtSeconds);
			return;
		}
		pestLoadoutAtSeconds = clamp(parsed, 0, 600);
		pestLoadoutAt = formatPestClock(pestLoadoutAtSeconds);
	}

	/** Loadouts on one page of Hypixel's menu. */
	public static final int LOADOUTS_PER_PAGE = 12;

	public static int clampLoadoutSwapSlot(int slot) {
		return slot < 1 || slot > LOADOUTS_PER_PAGE ? 1 : slot;
	}

	public static String[] defaultMenuSlotKeys() {
		// The keys along the number row: 1 to 9, then 0, - and = for the last three loadouts.
		String[] keys = new String[LOADOUTS_PER_PAGE];
		for (int i = 0; i < 9; i++) {
			keys[i] = "key.keyboard." + (i + 1);
		}
		keys[9] = "key.keyboard.0";
		keys[10] = "key.keyboard.minus";
		keys[11] = "key.keyboard.equal";
		return keys;
	}

	public static String[] normalizeMenuSlotKeys(String[] raw) {
		String[] keys = defaultMenuSlotKeys();
		if (raw == null) {
			return keys;
		}
		for (int i = 0; i < keys.length && i < raw.length; i++) {
			if (raw[i] != null && !raw[i].isBlank()) {
				keys[i] = raw[i].trim();
			}
		}
		return keys;
	}

	public String menuSlotKey(int index) {
		String[] keys = normalizeMenuSlotKeys(menuSlotKeys);
		if (index < 0 || index >= keys.length) {
			return "key.keyboard.unknown";
		}
		return keys[index];
	}

	public void setMenuSlotKey(int index, String name) {
		menuSlotKeys = normalizeMenuSlotKeys(menuSlotKeys);
		if (index < 0 || index >= menuSlotKeys.length) {
			return;
		}
		menuSlotKeys[index] = name == null || name.isBlank() ? "key.keyboard.unknown" : name;
	}

	public static String normalizeWorldTintMode(String mode) {
		return "lightmap".equalsIgnoreCase(mode) ? "lightmap" : "shader";
	}

	public static String normalizeMenuTab(String tab) {
		if (tab == null || tab.isBlank()) {
			return "WORLD";
		}
		String name = tab.trim().toUpperCase(java.util.Locale.ROOT);
		return switch (name) {
			case "WORLD", "ATMOSPHERE", "SKY", "TINT" -> "WORLD";
			case "CAMERA", "VIEW", "FOG", "MOTION" -> "CAMERA";
			case "AMBIENCE", "WEATHER", "TIME", "RAIN", "SNOW", "THUNDER", "PRECIPITATION" -> "AMBIENCE";
			case "COMBAT", "HITSOUND", "ASSIST", "TRIGGERBOT", "AUTOCLICKER" -> "COMBAT";
			case "ESP", "VISUALS", "GLOW", "WORLD_ESP", "ITEMS", "HELDITEM", "SHADER" -> "ESP";
			case "PLAYERS", "NAMETAGS", "FILL", "PLAYER_VISUALS" -> "PLAYERS";
			case "CATALOG", "MOBS", "MOB_VISUALS" -> "CATALOG";
			case "STARS", "STAR", "STAR_MOBS", "STAR_VISUALS" -> "STARS";
			case "OVERLAY", "DISPLAY", "INVENTORY", "WIDGETS" -> "OVERLAY";
			case "MEDIA", "MUSIC" -> "MEDIA";
			case "BARS", "VANILLA", "HUD" -> "BARS";
			case "NODES", "MARKERS" -> "NODES";
			case "MINING", "DWARVEN" -> "MINING";
			case "HOLLOWS", "CH", "DIVAN" -> "HOLLOWS";
			case "FARMING", "YAW", "PITCH" -> "FARMING";
			case "GARDEN", "PEST", "PLOTS", "VISITOR", "HOE", "MILESTONE", "SHOPPING" -> "GARDEN";
			case "GREENHOUSE", "DNA", "AUTODNA" -> "GREENHOUSE";
			case "TOOLS", "RINGS", "PATHS", "MARKS", "COMMANDRINGS", "PATHRECORDER", "BLOCKMARKS" -> "TOOLS";
			case "MENUS", "LOADOUTS", "WARDROBE", "MISC", "AUTOEXPERIMENTS" -> "MENUS";
			case "KEYS", "KEYBINDS", "BINDS" -> "KEYS";
			case "STATUS" -> "STATUS";
			case "PLAYER", "NICK", "CAPE" -> "PLAYER";
			case "SETTINGS", "THEME" -> "SETTINGS";
			default -> "WORLD";
		};
	}

	public static int liftedOutlineRgb(int fillRgb) {
		int rgb = fillRgb & 0xFFFFFF;
		int r = (rgb >> 16) & 0xFF;
		int g = (rgb >> 8) & 0xFF;
		int b = rgb & 0xFF;
		r = Math.min(255, r + Math.round((255 - r) * 0.62f));
		g = Math.min(255, g + Math.round((255 - g) * 0.62f));
		b = Math.min(255, b + Math.round((255 - b) * 0.62f));
		return (r << 16) | (g << 8) | b;
	}

	public static float clampHudScale(float value) {
		if (value <= 0f) {
			return 1.0f;
		}
		return clamp(value, 0.50f, 2.00f);
	}

	public static HudSlot hudSlot(HudSlot slot) {
		if (slot == null) {
			return new HudSlot();
		}
		slot.scale = clampHudScale(slot.scale);
		return slot;
	}

	/** An int ARGB colour field by name (the menu's generic colour picker), or "STAR.haze" for an entity's. */
	public int argbField(String name) {
		int dot = name.indexOf('.');
		if (dot > 0) {
			return visuals(EntityKind.valueOf(name.substring(0, dot))).color(name.substring(dot + 1));
		}
		try {
			return StrayConfig.class.getField(name).getInt(this);
		} catch (ReflectiveOperationException | RuntimeException e) {
			return 0xFFFFFFFF;
		}
	}

	public void setArgbField(String name, int argb) {
		int dot = name.indexOf('.');
		if (dot > 0) {
			visuals(EntityKind.valueOf(name.substring(0, dot))).setColor(name.substring(dot + 1), argb);
			return;
		}
		try {
			StrayConfig.class.getField(name).setInt(this, argb);
		} catch (ReflectiveOperationException | RuntimeException ignored) {
		}
	}

	public static int clamp(int value, int min, int max) {
		return Math.max(min, Math.min(max, value));
	}

	private static String blankKey(String value, String fallback) {
		return value == null || value.isBlank() ? fallback : value;
	}

	public static float clamp(float value, float min, float max) {
		return Math.max(min, Math.min(max, value));
	}


	public static final class HudSlot {
		public float x = -1f;
		public float y = -1f;
		public float scale = 1f;
		/** The screen (in GUI pixels) and the element's size when it was placed; 0 in older configs. */
		public int screenW;
		public int screenH;
		public float w;
		public float h;
	}

	public static final class CommandKey {
		/** InputConstants key name, e.g. key.keyboard.g or key.mouse.4. */
		public String key = "";
		public String command = "";
	}

	public static final class VisualWord {
		public String from = "";
		/** Shown instead, with & colour codes; empty hides the text. */
		public String to = "";
	}

	public static final class CommandShortcut {
		public String alias = "";
		public String command = "";
	}

	public static final class CustomTitleRule {
		public String trigger = "";
		public String title = "";
	}

	public static final class ItemSkin {
		public String key = "";
		public String displayId = "";
		public String originalId = "";
		public int slot = 0;
		public boolean offhand = false;
		public String nameJson = "";
		public String itemNameJson = "";
		public String loreJson = "";
		public boolean maxed = false;
	}
}
