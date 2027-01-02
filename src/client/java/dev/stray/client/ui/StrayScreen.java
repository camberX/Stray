package dev.stray.client.ui;

import com.mojang.blaze3d.platform.InputConstants;
import dev.stray.Edition;
import dev.stray.client.StrayClient;
import dev.stray.client.combat.OdinClicks;
import dev.stray.client.config.EntityKind;
import dev.stray.client.config.EntityVisuals;
import dev.stray.client.config.IslandSaves;
import dev.stray.client.config.LeapTargetConfig;
import dev.stray.client.config.SlayerSettings;
import dev.stray.client.config.StrayConfig;
import dev.stray.client.diana.DianaWarp;
import dev.stray.client.dungeon.AutoI4;
import dev.stray.client.dungeon.DungeonParty;
import dev.stray.client.dungeon.LagTracker;
import dev.stray.client.dungeon.LeapMenu;
import dev.stray.client.dungeon.P3StartTimer;
import dev.stray.client.dungeon.PositionAlerts;
import dev.stray.client.dungeon.RunSplits;
import dev.stray.client.dungeon.SecretHitboxes;
import dev.stray.client.dungeon.TerminalHighlight;
import dev.stray.client.dungeon.autoleap.AutoLeap;
import dev.stray.client.dungeon.autoleap.AutoRag;
import dev.stray.client.dungeon.m4.M4Config;
import dev.stray.client.dungeon.map.DungeonScore;
import dev.stray.client.farming.PestAlert;
import dev.stray.client.input.MouseButtons;
import dev.stray.client.item.ForgeCraft;
import dev.stray.client.kuudra.AutoRend;
import dev.stray.client.menu.ContainerValue;
import dev.stray.client.mining.CommissionRates;
import dev.stray.client.mining.CorpseProfit;
import dev.stray.client.mining.CrystalHollows;
import dev.stray.client.mining.PowderProgress;
import dev.stray.client.mining.fx.CustomSounds;
import dev.stray.client.mining.fx.CustomTextures;
import dev.stray.client.mining.fx.FxConfig;
import dev.stray.client.mining.fx.MiningFx;
import dev.stray.client.mining.fx.PristineFx;
import dev.stray.client.mining.fx.ProcTracker;
import dev.stray.client.movement.CommandRings;
import dev.stray.client.pip.PipCapture;
import dev.stray.client.render.BoxWaypoints;
import dev.stray.client.render.GuiDraw;
import dev.stray.client.render.HudGlow;
import dev.stray.client.render.MiningHudRenderer;
import dev.stray.client.render.PlayerHud;
import dev.stray.client.render.Routes;
import dev.stray.client.render.ScoreboardHide;
import dev.stray.client.render.ScoreboardStrip;
import dev.stray.client.render.TooltipFrames;
import dev.stray.client.render.TooltipStyle;
import dev.stray.client.slayer.SlayerProfit;
import dev.stray.client.util.Chat;
import dev.stray.client.visual.Crosshair;
import dev.stray.client.visual.CustomSkin;
import dev.stray.client.visual.Monochrome;
import dev.stray.client.visual.NickSteal;
import dev.stray.client.visual.PlayerSize;
import dev.stray.client.visual.Schizophrenia;
import dev.stray.client.visual.SpaceRoof;
import dev.stray.client.visual.WorldTint;
import dev.stray.client.visual.combat.HitSoundFiles;
import dev.stray.client.visual.combat.HitSounds;
import dev.stray.client.visual.combat.KillBurst;
import dev.stray.client.visual.combat.SalvationBeam;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Block;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.DoubleConsumer;
import java.util.function.Function;
import java.util.function.IntConsumer;
import java.util.function.IntPredicate;
import java.util.function.ObjIntConsumer;
import java.util.function.Supplier;
import java.util.function.ToDoubleFunction;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** The menu's screen: input, the settings rows and panels every feature shows, and the colour picker. */
public class StrayScreen extends Screen {
	/** Height of a settings row. */
	static final float ROW_H = 20f;
	/** Height of hints and chips. */
	private static final float SMALL_ROW_H = 16f;
	private static final float PICKER_W = 132;
	private static final float PICKER_H = 140;
	private static final int SWAP_AT_LENGTH = 12;
	/** The Stray look's value column after a slider's track. */
	private static final float SLIDER_VALUE_W = 40f;
	private static final float[] ASPECTS = {1.00f, 0.90f, 0.75f, 0.70f};
	private static final String[] ASPECT_LABELS = {"Native", "16:10", "4:3", "5:4"};
	private static final String[] NPC_VISIBILITY = {"All", "Relevant only", "None"};
	private static final String[] NPC_HIGHLIGHT = {"None", "Relevant only", "All"};
	private static final String[] PITCH_MODES = {"Within a time", "Every gemstone"};

	/** A feature's settings panel, with how many rows it has. */
	enum Feature {
		WORLD(4),
		SKY(4),
		FOG(5),
		VIEW(3),
		MOTION(3),
		MONOCHROME(10),
		SPACE_ROOF(30),
		WAYPOINTS(11, 1),
		ROUTES(8, 1),
		SCHIZOPHRENIA(11),
		HELD_ITEM(7),
		AUTO_CLICKER(8),
		AUTO_EXPERIMENTS(11),
		EXPERIMENT_SOLVER(5),
		PLAYER_ESP(0),
		MOB_ESP(0),
		STAR_ESP(0),
		WITHER_ESP(0),
		BLOCK(1),
		STORAGE_OVERLAY(3),
		CONTAINER_VALUE(5),
		THEMED_BOSS_BAR(1),
		THEMED_GUIS(6),
		TALISMAN_GUIDE(1),
		LOWEST_BIN(1),
		CHEST(6, 1),
		FX_PROCS(32),
		FX_TRACKER(2),
		RINGS(4),
		LOADOUTS(17),
		WARDROBE(10),
		WATERMARK(4),
		MUSIC(5),
		PIP(3),
		RAWMATS(3),
		MINING(24),
		COMMISSIONS(5, 3),
		TITANIUM(0),
		CORPSE_ESP(2),
		CORPSE_PROFIT(7),
		MINESHAFT_PARTY(1),
		GEMSTONE(0),
		CRYSTAL(5, 1),
		METAL(1),
		FARMING(1),
		INVENTORY(5),
		PLOTS(1),
		PEST(6, 3),
		PEST_COOLDOWN(4, 1),
		PEST_ALERT(7),
		POSITION_ALERTS(8),
		TERMINALS(17),
		LEAP_MENU(10, 1),
		LAG_TRACKER(4),
		P3_START(6),
		PLAYER_SIZE(5),
		HIT_FLASH(3),
		TRAJECTORIES(8),
		KILL_BURST(4),
		SALVATION_BEAM(4),
		HIT_SOUNDS(5),
		SWING_TRAIL(4),
		ALIGN_BOT(2),
		AUTO_HARP(1),
		DIANA(3 + 7 + DianaWarp.WARPS.length, 3),
		AUTO_I4(9),
		SECRET_HITBOXES(6),
		ETHERWARP_AIM(1),
		F7_TITLES(6),
		TERM_HIGHLIGHT(5),
		RUN_SPLITS(4),
		SCOREBOARD(2),
		PLAYER_HUD(6),
		HUD_GLOW(5),
		DOOR_ESP(0),
		SECRET_WAYPOINTS(0),
		CROSSHAIR(5),
		PARTY_STATS(2),
		AUTO_LEAP(0),
		AUTO_RAG(2),
		AUTO_CRIT(4),
		AUTO_REND(3),
		FAST_LEAP(0),
		AUTO_HOTBAR(8),
		AUTO_PET(3),
		AUTO_LOADOUT(3),
		SMOOTH_HOTBAR(1),
		M4_ALL(0),
		M4_BEAR(6),
		M4_HIGHLIGHT(15),
		M4_WAYPOINTS(10, 1),
		M4_STUN(5),
		M4_OVERKILL(3),
		M4_TITLES(9),
		M4_MOBS(11),
		M4_DECOY(6, 1),
		M4_TAC(5),
		M4_HIDE(9),
		M4_STATS(3),
		M4_SOUNDS(3),
		M4_OPTIMIZER(7),
		M4_TRAJ(4),
		M4_RABBITS(10),
		DUNGEON_MAP(35, 2),
		AUTO_DNA(5),
		AUTO_EXCAVATOR(6),
		NAMETAGS(6, 1),
		HEALTH(7, 1),
		NICK(3),
		COSMETICS(2),
		SHORTCUTS(2),
		COMMAND_KEYS(2),
		THEMED_CHAT(4),
		CHAT_FILTER(2),
		VISUAL_WORDS(3),
		CHAT_STACK(2),
		CHEST_LOOT(2),
		SKIN(4),
		SLAYER_HUD(5),
		SLAYER_PROFIT(5),
		SLAYER_RNG(2),
		SLAYER_KILLS(4),
		SLAYER_LEVEL(4),
		SLAYER_ALERTS(12),
		SLAYER_ESP(0),
		SLAYER_WOLF(8),
		SLAYER_VOID(7),
		SLAYER_INFERNO(9),
		SLAYER_VAMPIRE(20),
		SLAYER_CLEANUP(9);

		private final int baseRows;

		Feature(int rows) {
			this.baseRows = rows;
		}

		/** {@code legitHidden} of the rows are left out in Stray Legit: Through walls, the vacuum keybind, auto loadout. */
		Feature(int rows, int legitHidden) {
			this(Edition.LEGIT ? rows - legitHidden : rows);
		}

		int rows() {
			StrayConfig c = StrayConfig.get();
			int esp = EspSettings.rows(this);
			return esp >= 0 ? esp : baseRows + switch (this) {
				case M4_ALL -> ClickGui.partRows(m4Parts());
				case MINESHAFT_PARTY -> c.mineshaftReady == 1 ? 3 : 0;
				case LEAP_MENU -> c.leapSorting == LeapMenu.CUSTOM ? 1 : 0;
				case TRAJECTORIES -> c.trajectoriesHaze ? 3 : 0;
				case PEST_ALERT -> openRows("pest-sound", PestAlert.SOUND_LABELS.length);
				case PIP -> "pip".equals(dropdownOpen) ? PipCapture.windowsForMenu().size() : 0;
				case MUSIC -> openRows("music", StrayConfig.MUSIC_LAYOUTS.length);
				case PEST_COOLDOWN -> !Edition.LEGIT && c.pestLoadoutSwap ? 1 : 0;
				case LOADOUTS -> c.loadoutSwapTri ? 1 : 0;
				case DUNGEON_MAP -> (c.dungeonMapInfo ? DungeonScore.ASSUME.length : 0) + (c.dungeonMapStyle == 1 ? 3 : 0) + (!Edition.LEGIT && c.dungeonMapCheater ? 1 : 0)
					+ (c.dungeonMapRoomInfo >= 2 ? 1 : 0) + (c.dungeonMapClassBorders ? 0 : 1) + (c.dungeonMapSelfArrow ? 1 : 0);
				case SCOREBOARD -> openRows("scoreboardstyle", ScoreboardStrip.STYLES.length)
					+ (c.scoreboardStyle == 0 ? 1 + (folded("scoreboardhide") ? 0 : ScoreboardHide.LABELS.length) : 0)
					+ (c.scoreboardStyle == 1 ? 2 + openRows("scoreboardteam", ScoreboardStrip.TEAM.length) : 0);
				case HUD_GLOW -> c.hudGlowMode + (c.hudGlowBreathe || c.hudGlowMode == HudGlow.TWO ? 1 : 0) + openRows("hudglow", HudGlow.COLORS.length);
				case PLAYER_HUD -> Integer.bitCount(c.playerHudStats) + (c.playerHudStats & 1) + (c.playerHudBar ? 1 : 0)
					+ (folded("playerstats") ? 0 : PlayerHud.LABELS.length)
					+ (folded("playerhide") ? 0 : PlayerHud.HIDE.length);
				case TERM_HIGHLIGHT -> openRows("termhighlight", TerminalHighlight.STYLES.length);
				case CONTAINER_VALUE -> openRows("containervalue", ContainerValue.MODES.length);
				case AUTO_RAG -> openRows("ragmode", 2) + openRows("ragwardrobe", 19) + openRows("ragloadout", 13);
				case AUTO_REND -> openRows("rendsword", 11) + openRows("rendloadout", 13);
				case AUTO_CRIT -> openRows("critmode", 2) + openRows("critwardrobe", 19) + openRows("critloadout", 13);
				case AUTO_LEAP, FAST_LEAP -> leapRows(this == AUTO_LEAP);
				case AUTO_I4 -> (c.autoI4Humanize ? 2 : 0)
					+ (c.autoI4Rod && c.autoI4Mask ? 1 + openRows("i4order", 2) : 0)
					+ (c.autoI4Leap ? 2 + openRows("i4leapclass", 4) : 0)
					+ (!c.autoI4Highlight ? 0 : c.autoI4Accent ? 1 : 2);
				case SECRET_HITBOXES -> Edition.LEGIT ? 0 : (c.secretHitboxLever ? 1 : 0) + (c.secretHitboxButton ? 1 : 0) + openRows("hitboxmode", SecretHitboxes.MODES.length);
				case NICK -> NickSteal.status() == NickSteal.Status.OFF ? 0 : 1;
				default -> 0;
			};
		}

		/** The rows a dropdown's list takes while it is open. */
		private static int openRows(String key, int options) {
			return dropdownOpen(key) ? options : 0;
		}
	}

	/** What the colour picker edits: where its colour and, for some, its opacity are kept. */
	enum PickerTarget {
		WORLD((c, rgb) -> c.worldTintRgb = rgb, 0f, 1f, c -> c.worldTintStrength, (c, v) -> c.worldTintStrength = v),
		SKY((c, rgb) -> c.skyTintRgb = rgb, 0f, 1f, c -> c.skyTintStrength, (c, v) -> c.skyTintStrength = v),
		FOG((c, rgb) -> c.fogRgb = rgb, 0f, 1f, c -> c.fogDensity, (c, v) -> c.fogDensity = v),
		BLOCK((c, rgb) -> c.blockOutlineRgb = rgb, 0.15f, 0.90f, c -> c.blockOutlineOpacity, (c, v) -> c.blockOutlineOpacity = v),
		TERM_HIGHLIGHT(0xB57CFF, (c, rgb) -> c.terminalHighlightRgb = rgb, 0.15f, 0.90f, c -> c.terminalHighlightOpacity, (c, v) -> c.terminalHighlightOpacity = v),
		TITANIUM((c, rgb) -> c.titaniumEspRgb = rgb, 0.08f, 0.85f, c -> c.titaniumEspOpacity, (c, v) -> c.titaniumEspOpacity = v),
		CHEST((c, rgb) -> c.chestEspRgb = rgb, 0.08f, 0.85f, c -> c.chestEspOpacity, (c, v) -> c.chestEspOpacity = v),
		PEST((c, rgb) -> c.pestEspRgb = rgb, 0.08f, 0.85f, c -> c.pestEspOpacity, (c, v) -> c.pestEspOpacity = v),
		HELD_ITEM((c, rgb) -> c.heldItemShaderRgb = rgb, 0.08f, 0.85f, c -> c.heldItemShaderFill, (c, v) -> c.heldItemShaderFill = v),
		SPACE_ROOF(0x6A4CFF, (c, rgb) -> c.spaceRoofRgb = rgb, 0.20f, 1f, c -> c.spaceRoofOpacity, (c, v) -> c.spaceRoofOpacity = v),
		ARGB_FIELD((c, rgb) -> c.setArgbField(argbFieldKey, (c.argbField(argbFieldKey) & 0xFF000000) | rgb), 0f, 1f,
			c -> (c.argbField(argbFieldKey) >>> 24) / 255f,
			(c, v) -> c.setArgbField(argbFieldKey, (Math.round(v * 255f) << 24) | (c.argbField(argbFieldKey) & 0xFFFFFF))),
		HELD_ITEM_OUTLINE(0, (c, rgb) -> c.heldItemShaderOutlineRgb = rgb),
		RINGS(0x2FB5FF, (c, rgb) -> c.commandRingsRgb = rgb),
		HEALTH_FULL(0x17EB17, (c, rgb) -> c.visuals(pickerKind).healthFullRgb = rgb),
		HEALTH_EMPTY(0xEB1717, (c, rgb) -> c.visuals(pickerKind).healthEmptyRgb = rgb),
		SLAYER(0xFFFFFF, (c, rgb) -> c.slayer.setColor(slayerColorKey, rgb)),
		TERMINAL(0xFFFFFF, (c, rgb) -> c.setTerminalColor(terminalColorKey, rgb)),
		MONOCHROME(0xE8443A, (c, rgb) -> c.monochromeRgb = rgb),
		HIT_FLASH(0xFF6A3D, (c, rgb) -> c.hitFlashRgb = rgb),
		KILL_BURST(0xFF6A3D, (c, rgb) -> c.killBurstRgb = rgb),
		SWING_TRAIL(0xFF6A3D, (c, rgb) -> c.swingTrailRgb = rgb),
		TRAJECTORIES(0xFF6A3D, (c, rgb) -> c.trajectoriesRgb = rgb),
		SALVATION(0xFF6A3D, (c, rgb) -> c.salvationBeamRgb = rgb),
		AUTO_I4(0x3DDC84, (c, rgb) -> c.autoI4Rgb = rgb),
		SIGNATURE_ACCENT(SignatureLook.DEFAULT_ACCENT, (c, rgb) -> {
			c.signatureAccent = rgb;
			Theme.refresh();
		});

		/** Stored in place of pure black (0 keeps black). */
		final int black;
		final ObjIntConsumer<StrayConfig> color;
		final float min;
		final float max;
		final ToDoubleFunction<StrayConfig> opacity;
		/** Null when the colour is always solid. */
		final BiConsumer<StrayConfig, Float> setOpacity;

		PickerTarget(int black, ObjIntConsumer<StrayConfig> color) {
			this(black, color, 1f, 1f, c -> 1f, null);
		}

		PickerTarget(ObjIntConsumer<StrayConfig> color, float min, float max, ToDoubleFunction<StrayConfig> opacity, BiConsumer<StrayConfig, Float> setOpacity) {
			this(0, color, min, max, opacity, setOpacity);
		}

		PickerTarget(int black, ObjIntConsumer<StrayConfig> color, float min, float max, ToDoubleFunction<StrayConfig> opacity, BiConsumer<StrayConfig, Float> setOpacity) {
			this.black = black;
			this.color = color;
			this.min = min;
			this.max = max;
			this.opacity = opacity;
			this.setOpacity = setOpacity;
		}

		float opacity() {
			return (float) opacity.applyAsDouble(StrayConfig.get());
		}

		/** The opacity at {@code slider} (0 to 1) of the picker's opacity bar. */
		float opacityAt(float slider) {
			return max <= min ? min : min + Mth.clamp(slider, 0f, 1f) * (max - min);
		}

		float slider() {
			return max <= min ? 1f : Mth.clamp((opacity() - min) / (max - min), 0f, 1f);
		}
	}

	/** Which slayer colour the SLAYER picker edits (see SlayerSettings.color). */
	private static String slayerColorKey = "mini";

	/** Which terminal colour the TERMINAL picker edits (see StrayConfig.terminalColor). */
	private static String terminalColorKey = "solution";

	/** Which ARGB config field the ARGB_FIELD picker edits (a StrayConfig field name). */
	private static String argbFieldKey = "dungeonMapBackground";

	private final List<Hit> hits = new ArrayList<>();
	/** Each module's setting names, for the menu search ("opacity" finds Gemstone ESP). */
	private static final Map<Feature, List<String>> SETTING_LABELS = new EnumMap<>(Feature.class);
	private static long settingLabelsAt;
	private final Set<Feature> collectedThisPass = EnumSet.noneOf(Feature.class);
	private final Map<String, Float> anims = new HashMap<>();
	private static String dropdownOpen;
	/** The {@link #pickGroup} lists that are folded shut; open until clicked. */
	private static final Set<String> foldedGroups = new HashSet<>();
	private final Map<String, Float> dropdownT = new HashMap<>();
	/** Options a stepping row went through when its dropdown was opened, by key. */
	private final Map<String, String[]> cycleOptions = new HashMap<>();
	private static EntityKind visualsKind = EntityKind.PLAYER;
	private static EntityKind pickerKind = EntityKind.PLAYER;

	/** This frame's graphics, and where the next settings row goes: every row helper draws there and moves rowY below it. */
	private GuiGraphicsExtractor graphics;
	private float rowX;
	private float rowY;
	private float rowW;
	/** The panel's edge and width, which {@link #indent} counts from. */
	private float panelX;
	private float panelW;
	private int mouseX;
	private int mouseY;
	/** The track {@link #sliderTrack} drew last. */
	private float trackX;
	private float trackW;

	private PickerTarget pickerTarget;
	private float pickerHue = 200f;
	private float pickerSat = 0.82f;
	private float pickerVal = 1f;
	private float pickerAlpha = 1f;
	private float pickerX;
	private float pickerY;
	private float pickerT;
	private double lastClickY;
	private String fieldScope = "";
	private int bindListen;
	/** {@link #bindListen} of the first loadout / wardrobe slot key; the other slots follow. */
	static final int SLOT_BIND = 100;

	// The text fields: what is typed in and the box (x, y, w, h) that keeps the focus.
	private boolean nickFocused;
	private final float[] nickBox = new float[4];
	private boolean stealFocused;
	private String stealDraft = "";
	private final float[] stealBox = new float[4];
	private boolean hexFocused;
	private String hexDraft = "";
	private final float[] hexBox = new float[4];
	/** The focused {@link #alertLine} (its field's place in {@link #alertFields} plus one), 0 for none. */
	private int alertFocus;
	private boolean alertLive;
	private final float[] alertBox = new float[4];

	private long lastNs = System.nanoTime();
	private float dt = 0.016f;
	private float appear;
	private boolean closing;
	private boolean finishedClose;
	private float viewScale = 1f;

	public StrayScreen() {
		super(Component.literal("Stray"));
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
		this.graphics = graphics;
		alertLive = false;
		if (StrayConfig.get().clickGui) {
			tickAnim();
			hits.clear();
			collectSettingLabels();
			viewScale = 1f;
			if (closing && SignatureMenu.faded(this)) {
				finishClose();
				return;
			}
			if (ClassicMenu.active()) {
				viewScale = ClassicMenu.unit();
			} else if (SignatureMenu.active()) {
				viewScale = SignatureMenu.unit();
			}
			ClickGui.extract(this, graphics, mouseX, mouseY);
		}
	}

	private void tickAnim() {
		long now = System.nanoTime();
		dt = Math.min(0.05f, (now - lastNs) / 1_000_000_000f);
		lastNs = now;
		appear = Anim.exp(appear, closing ? 0f : 1f, closing ? 16f : 13f, dt);
		pickerT = Anim.exp(pickerT, pickerTarget != null ? 1f : 0f, 18f, dt);
	}

	private float approach(float current, float target, float speed) {
		return SignatureMenu.drawing() ? SignatureLook.exp(current, target, speed, dt) : Anim.exp(current, target, speed, dt);
	}

	private float anim(String key, float target) {
		float next = approach(anims.getOrDefault(key, target), target, 16f);
		anims.put(key, next);
		return next;
	}

	private String rowAnimKey(String label) {
		String name = fieldScope.isEmpty() ? label : fieldScope + "/" + label;
		return name + "@" + Math.round(rowX) + ":" + Math.round(rowY);
	}

	private static int ink() {
		return ControlChrome.cardText();
	}

	private static int fade() {
		return ControlChrome.cardMuted();
	}

	private float localX(double mx) {
		return (float) (mx / viewScale);
	}

	private float localY(double my) {
		return (float) (my / viewScale);
	}

	// ------------------------------------------------------------------ settings rows

	/** Starts a panel: the rows drawn next go below each other from here. */
	void rowsAt(float x, float y, float w) {
		mouseX = (int) Math.round(ClickGui.pointerX());
		mouseY = (int) Math.round(ClickGui.pointerY());
		panel(x, y, w);
	}

	private void panel(float x, float y, float w) {
		panelX = x;
		panelW = w;
		rowY = y;
		indent(0f);
	}

	/** Moves the rows after this in from the panel's edge. */
	private void indent(float by) {
		rowX = panelX + by;
		rowW = panelW - by;
	}

	/** A part's own settings, indented under its switch. */
	void partSettings(Feature feature, String scope) {
		String outer = fieldScope;
		float x = panelX;
		float y = rowY;
		float w = panelW;
		fieldScope = scope;
		panel(x + 8, y, w - 8);
		drawFeatureFields(feature);
		fieldScope = outer;
		panel(x, y + feature.rows() * ROW_H, w);
	}

	private boolean hovered(float x, float y, float w, float h) {
		return GuiDraw.hovered(mouseX, mouseY, x, y, w, h);
	}

	private float labelY() {
		return GuiDraw.middle(rowY, ROW_H);
	}

	private void rowLabel(String label) {
		GuiDraw.menu(graphics, font, label, rowX + 1, labelY(), ink());
	}

	private static String format(String pattern, Object... args) {
		return String.format(Locale.ROOT, pattern, args);
	}

	static String percent(float value) {
		return Math.round(value * 100f) + "%";
	}

	private static String option(String[] options, int index) {
		return options[Math.floorMod(index, options.length)];
	}

	private static int nextOption(String[] options, int index) {
		return Math.floorMod(index + 1, options.length);
	}

	/** A row that runs {@code click}. */
	private void clickRow(String label, Runnable click) {
		boolean hovered = hovered(rowX, rowY, rowW, ROW_H);
		if (hovered) {
			GuiDraw.rounded(graphics, rowX - 3, rowY, rowW + 6, ROW_H, 6, 0x08FFFFFF);
		}
		GuiDraw.menu(graphics, font, label, rowX + 1, labelY(), hovered ? Theme.ACCENT : ink());
		rowHit(click);
	}

	/** A {@link #clickRow} that opens a screen on top of this one. */
	private void screenRow(String label, Function<Screen, Screen> screen) {
		clickRow(label, () -> minecraft.gui.setScreen(screen.apply(minecraft.gui.screen())));
	}

	/** A {@link #clickAction} that opens a screen on top of this one. */
	void screenAction(String label, Function<Screen, Screen> screen) {
		clickAction(label, () -> minecraft.gui.setScreen(screen.apply(minecraft.gui.screen())));
	}

	/** Makes the whole row clickable and goes on to the next one. */
	private void rowHit(Runnable click) {
		clickHit(rowX, rowY, rowW, ROW_H, click);
		rowY += ROW_H;
	}

	private void alertLine(String label, String value, int focusId) {
		boolean focused = alertFocus == focusId;
		String shown = value == null ? "" : value;
		String text = shown.isEmpty() ? label + caret(focused) : label + "  " + caretText(shown, focused);
		if (!alertLive) {
			setBox(alertBox, rowX, rowY, rowW, ROW_H);
		} else {
			float bottom = Math.max(alertBox[1] + alertBox[3], rowY + ROW_H);
			float top = Math.min(alertBox[1], rowY);
			setBox(alertBox, Math.min(alertBox[0], rowX), top, Math.max(alertBox[2], rowW), bottom - top);
		}
		alertLive = true;
		clickField(text, focused, shown.isEmpty() && !focused, () -> alertFocus = focusId);
	}

	private static void setBox(float[] box, float x, float y, float w, float h) {
		box[0] = x;
		box[1] = y;
		box[2] = w;
		box[3] = h;
	}

	private static boolean inBox(float[] box, double mx, double my) {
		return GuiDraw.hovered(mx, my, box[0], box[1], box[2], box[3]);
	}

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

	void toggle(String label, boolean value, Consumer<Boolean> setter) {
		if (Edition.LEGIT && "Through walls".equals(label)) {
			// Stray Legit: ESP only draws what you could see anyway.
			return;
		}
		String animKey = rowAnimKey(label);
		hoverLabel(label, animKey);
		float t = SignatureMenu.drawing() ? SignatureLook.spring("tog-" + fieldScope + animKey, value) : anim("tog-" + animKey, value ? 1f : 0f);
		SignatureLook.toggle(graphics, rowX + rowW - 18, rowY + (ROW_H - 10) / 2f, 18, 10, t);
		rowHit(() -> setter.accept(!value));
	}

	/** The label with a faint wash behind the row while hovered; the Stray menu's matches its own corners. */
	private boolean hoverLabel(String label, String animKey) {
		boolean hovered = hovered(rowX, rowY, rowW, ROW_H);
		float hover = anim("hov-" + animKey, hovered ? 1f : 0f);
		if (hover > 0.02f) {
			if (SignatureMenu.drawing()) {
				GuiDraw.roundedFine(graphics, rowX - 4, rowY, rowW + 8, ROW_H, SignatureLook.CONTROL_R, Anim.fade(SignatureLook.RAISED, hover));
			} else {
				GuiDraw.rounded(graphics, rowX - 3, rowY, rowW + 6, ROW_H, 6, Anim.fade(0x08FFFFFF, hover));
			}
		}
		rowLabel(label);
		return hovered;
	}

	private void drawNickFields() {
		StrayConfig config = StrayConfig.get();
		textField(nickBox, config.nick == null ? "" : config.nick, "Nick", nickFocused, () -> {
			nickFocused = true;
			stealFocused = false;
		});
		if (!stealFocused) {
			stealDraft = NickSteal.target();
		}
		textField(stealBox, stealDraft, "Steal name", stealFocused, () -> {
			stealFocused = true;
			nickFocused = false;
		});
		if (NickSteal.status() != NickSteal.Status.OFF) {
			clickButton("Stop stealing", () -> {
				stealDraft = "";
				NickSteal.stop();
			});
		}
		// Works on its own, with or without a nick of your own.
		toggle("Hide other names", config.hideOtherNames, v -> config.hideOtherNames = v);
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

	// ------------------------------------------------------------------ auto / fast leap

	/** Which leap name field is being typed in ("auto:p1"), or the preset field ("preset"). */
	private String leapFocus;

	/** Rows of the Auto Leap / Fast Leap panel; sub-options only show when their parent is on. */
	private static int leapRows(boolean auto) {
		if (!Edition.LEGIT) {
			StrayConfig config = StrayConfig.get();
			int rows = 13 + (config.leapClassProfiles ? 1 : 0);
			for (AutoLeap.Target target : AutoLeap.targets()) {
				// The P3 sections have their rows under P3 sections.
				if ((auto ? target.auto() : target.fast()) && !AutoLeap.isSection(target.id())) {
					rows++;
					if ("i4".equals(target.id()) || "door".equals(target.id()) && AutoLeap.config("door", auto).on) {
						rows++;
					}
				}
			}
			if (auto ? config.autoLeapP3 : config.fastLeapP3) {
				rows += auto ? 9 : 4;
			}
			return rows;
		}
		return 1;
	}

	private void drawLeapPanel(boolean auto) {
		if (!Edition.LEGIT) {
			StrayConfig config = StrayConfig.get();
			// Class profiles: these settings are kept per class you play and swap with it.
			toggle("Per-class profiles", config.leapClassProfiles, v -> config.leapClassProfiles = v);
			if (config.leapClassProfiles) {
				indent(8f);
				cycle("Editing profile", () -> {
					DungeonParty.DungeonClass active = AutoLeap.activeClassProfile();
					return active == null ? "None yet" : active.label;
				}, () -> {
					leapFocus = null;
					AutoLeap.cycleClassProfile();
				});
				indent(0f);
			}
			cycle("Leap to", () -> config.leapMode == 1 ? "Player name" : "Class", () -> {
				config.leapMode = config.leapMode == 1 ? 0 : 1;
				leapFocus = null;
			});
			toggle("Swap back", config.leapSwapBack, v -> config.leapSwapBack = v);
			toggle("Double leaps", config.leapDouble, v -> config.leapDouble = v);
			toggle("Show leap menu", config.leapShowMenu, v -> config.leapShowMenu = v);
			toggle("Swing (client side)", config.leapSwing, v -> config.leapSwing = v);
			toggle("Notifications", config.leapNotifications, v -> config.leapNotifications = v);
			toggle("Hide chat message", config.leapHideChat, v -> config.leapHideChat = v);
			slider("Wait in menu", config.leapMenuWait + (config.leapMenuWait == 1 ? " tick" : " ticks"), config.leapMenuWait, 0, 20, 1, v -> config.leapMenuWait = v);
			for (AutoLeap.Target target : AutoLeap.targets()) {
				if (!(auto ? target.auto() : target.fast()) || AutoLeap.isSection(target.id())) {
					continue;
				}
				if ("door".equals(target.id())) {
					LeapTargetConfig door = AutoLeap.config("door", auto);
					toggle("Door opener", door.on, v -> door.on = v);
					if (door.on) {
						indent(8f);
						toggle("Stop after Blood opens", auto ? config.autoLeapDoorAfterBlood : config.fastLeapDoorAfterBlood, auto ? v -> config.autoLeapDoorAfterBlood = v : v -> config.fastLeapDoorAfterBlood = v);
						indent(0f);
					}
					continue;
				}
				leapTargetRow(target.label(), target.id(), auto);
				if ("i4".equals(target.id())) {
					indent(8f);
					toggle("Leap Melody player", auto ? config.autoLeapMelody : config.fastLeapMelody, auto ? v -> config.autoLeapMelody = v : v -> config.fastLeapMelody = v);
					indent(0f);
				}
			}
			boolean p3 = auto ? config.autoLeapP3 : config.fastLeapP3;
			toggle(auto ? "P3 sections" : "P3 section", p3, auto ? v -> config.autoLeapP3 = v : v -> config.fastLeapP3 = v);
			if (p3) {
				if (auto) {
					indent(8f);
					toggle("Wait for the gate", config.autoLeapOnlyGate, v -> config.autoLeapOnlyGate = v);
					indent(0f);
				}
				for (int s = 1; s <= 4; s++) {
					indent(8f);
					leapTargetRow("Section " + s, "s" + s, auto);
					if (auto) {
						LeapTargetConfig target = AutoLeap.config("s" + s, true);
						indent(16f);
						cycle("Wait for position", () -> {
							String area = target.waitArea == null ? "" : target.waitArea;
							return area.isBlank() ? "Off" : area;
						}, () -> {
							List<String> names = PositionAlerts.areaNames();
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
				indent(0f);
			}
			leapField("Preset", "preset", () -> config.leapPresetName == null ? "" : config.leapPresetName, v -> config.leapPresetName = v, "name");
			clickButton("Save preset", () -> AutoLeap.savePreset(config.leapPresetName));
			clickButton("Load preset", () -> AutoLeap.loadPreset(config.leapPresetName));
		}
	}

	/** One target: a class to cycle through, or a player name to type, by the leap mode. */
	private void leapTargetRow(String label, String id, boolean auto) {
		if (!Edition.LEGIT) {
			LeapTargetConfig target = AutoLeap.config(id, auto);
			if (StrayConfig.get().leapMode == 1) {
				leapField(label, (auto ? "auto:" : "fast:") + id, () -> target.name == null ? "" : target.name, v -> target.name = v, "off");
				return;
			}
			// Read live: the row steps through the classes to list them in its dropdown.
			cycle(label, () -> {
				DungeonParty.DungeonClass clazz = AutoLeap.classAt(target.clazz);
				return clazz == null ? "Off" : clazz.label;
			}, () -> {
				int next = target.clazz + 1;
				target.clazz = next >= AutoLeap.CLASSES.length ? -1 : next;
			});
		}
	}

	/** Label on the left, a small text field on the right. */
	private void leapField(String label, String key, Supplier<String> get, Consumer<String> set, String placeholder) {
		boolean focused = key.equals(leapFocus);
		rowLabel(label);
		float fw = Math.min(110f, rowW * 0.55f);
		float fx = rowX + rowW - fw;
		boolean hover = hovered(fx, rowY, fw, ROW_H);
		fieldPanel(fx, rowY + 1, fw, ROW_H - 2, focused, hover);
		String value = get.get();
		boolean empty = value.isEmpty() && !focused;
		String shown = empty ? placeholder : caretText(value, focused);
		GuiDraw.menu(graphics, font, clip(shown, (int) fw - 8), fx + 4, labelY(), empty ? fade() : ink());
		clickHit(fx, rowY, fw, ROW_H, () -> {
			leapFocus = key;
			leapFieldRef = new TextKeys.Field("leap-" + key, get, set, 16);
		});
		rowY += ROW_H;
	}

	private TextKeys.Field leapFieldRef;

	private void fieldPanel(float x, float y, float w, float h, boolean focused, boolean hover) {
		ClickLook.panel(graphics, x, y, w, h, 4, focused || hover ? Theme.CARD_HOVER : Theme.CARD, focused ? Theme.ACCENT : Theme.LINE);
	}

	/** A text field over the whole row; a click outside {@code box} takes its focus. */
	private void textField(float[] box, String value, String placeholder, boolean focused, Runnable focus) {
		boolean empty = value.isEmpty() && !focused;
		clickField(empty ? placeholder : caretText(value, focused), focused, empty, focus);
		setBox(box, rowX, rowY - ROW_H, rowW, 16);
	}

	private void clickField(String shown, boolean focused, boolean placeholder, Runnable focus) {
		fieldPanel(rowX, rowY + 1, rowW, ROW_H - 2, focused, hovered(rowX, rowY, rowW, ROW_H));
		markIf(focused, rowX, rowY + 1, rowW, ROW_H - 2);
		GuiDraw.menu(graphics, font, clip(shown, (int) rowW - 8), rowX + 4, labelY(), placeholder ? fade() : ink());
		rowHit(focus);
	}

	private void clickButton(String label, Runnable action) {
		clickField(label, false, false, action);
	}

	/** A Stray chat line for the buttons that act in the world (Monochrome, Waypoints). */
	private static void monoMessage(String text) {
		LocalPlayer player = Minecraft.getInstance().player;
		if (player != null) {
			player.sendSystemMessage(Chat.line("§f" + text));
		}
	}

	private String clip(String value, int maxWidth) {
		if (GuiDraw.menuWidth(font, value) <= maxWidth) {
			return value;
		}
		String trimmed = value;
		while (trimmed.length() > 1 && GuiDraw.menuWidth(font, trimmed + "..") > maxWidth) {
			trimmed = trimmed.substring(0, trimmed.length() - 1);
		}
		return trimmed + "..";
	}

	private void drawSlayerFields(Feature feature) {
		SlayerSettings s = StrayConfig.get().slayer;
		switch (feature) {
			case SLAYER_HUD -> {
				toggle("Quest progress", s.hudProgress, v -> s.hudProgress = v);
				toggle("Boss health", s.hudBoss, v -> s.hudBoss = v);
				toggle("Boss phase", s.hudPhase, v -> s.hudPhase = v);
				toggle("Fight timer", s.hudTimer, v -> s.hudTimer = v);
				toggle("Only in slayer area", s.hudAreaOnly, v -> s.hudAreaOnly = v);
			}
			case SLAYER_PROFIT -> {
				chipRow(new String[]{"Total", "Session"}, s.profitSession ? 1 : 0, i -> s.profitSession = i == 1);
				slider("Item rows", String.valueOf(s.profitRows), s.profitRows, 1, 20, 1, v -> s.profitRows = v);
				slider("Hide below", s.profitMinPrice <= 0 ? "Off" : coinsLabel(s.profitMinPrice), s.profitMinPrice, 0, 1_000_000, 10_000, v -> s.profitMinPrice = v);
				clickRow("Reset session", () -> SlayerProfit.reset(false));
				clickRow("Reset total (this boss)", () -> SlayerProfit.reset(true));
			}
			case SLAYER_RNG -> {
				toggle("Hide RNG chat", s.rngHideChat, v -> s.rngHideChat = v);
				toggle("Warn no item", s.rngWarnEmpty, v -> s.rngWarnEmpty = v);
			}
			case SLAYER_KILLS -> {
				toggle("Mob level", s.killsLevel, v -> s.killsLevel = v);
				toggle("Mob health", s.killsHealth, v -> s.killsHealth = v);
				toggle("XP per kill", s.killsXp, v -> s.killsXp = v);
				toggle("Mark overkill", s.killsOverkill, v -> s.killsOverkill = v);
			}
			case SLAYER_LEVEL -> {
				toggle("Mayor bonus", s.levelMayor, v -> s.levelMayor = v);
				toggle("Time to next level", s.levelTime, v -> s.levelTime = v);
				toggle("XP per boss popup", s.levelGain, v -> s.levelGain = v);
				toggle("Only in slayer area", s.levelAreaOnly, v -> s.levelAreaOnly = v);
			}
			case SLAYER_ALERTS -> {
				toggle("Boss spawn soon", s.spawnSoon, v -> s.spawnSoon = v);
				slider("Spawn soon at", s.spawnSoonPercent + "%", s.spawnSoonPercent, 50, 99, 1, v -> s.spawnSoonPercent = v);
				toggle("Repeat soon alert", s.spawnSoonRepeat, v -> s.spawnSoonRepeat = v);
				toggle("Quest warning", s.questWarning, v -> s.questWarning = v);
				toggle("Warning title", s.questWarningTitle, v -> s.questWarningTitle = v);
				toggle("Cocoon title", s.cocoonTitle, v -> s.cocoonTitle = v);
				toggle("Cocoon sound", s.cocoonSound, v -> s.cocoonSound = v);
				toggle("Gummy bear warning", s.gummyWarning, v -> s.gummyWarning = v);
				toggle("Time to kill", s.timeToKill, v -> s.timeToKill = v);
				toggle("Personal best", s.timePb, v -> s.timePb = v);
				toggle("Quest time", s.questTime, v -> s.questTime = v);
				toggle("Compact messages", s.timeCompact, v -> s.timeCompact = v);
			}

			case SLAYER_WOLF -> {
				toggle("Highlight boss", s.wolfHighlight, v -> s.wolfHighlight = v);
				slayerColor("Highlight color", "wolf");
				toggle("Line to boss", s.wolfLine, v -> s.wolfLine = v);
				slayerColor("Line color", "wolfLine");
				toggle("Bloodfrenzy display", s.frenzyDisplay, v -> s.frenzyDisplay = v);
				toggle("Bloodfrenzy alert", s.frenzyAlert, v -> s.frenzyAlert = v);
				slider("Alert at", s.frenzyAlertStacks + (s.frenzyAlertStacks == 1 ? " stack" : " stacks"), s.frenzyAlertStacks, 1, 20, 1, v -> s.frenzyAlertStacks = v);
				toggle("Mute Wolf Repellent", s.muteRepellent, v -> s.muteRepellent = v);
			}
			case SLAYER_VOID -> {
				toggle("Beacon highlight", s.beaconHighlight, v -> s.beaconHighlight = v);
				toggle("Beacon warning", s.beaconWarning, v -> s.beaconWarning = v);
				toggle("Beacon line", s.beaconLine, v -> s.beaconLine = v);
				slayerColor("Beacon color", "beacon");
				toggle("Nukekubi skulls", s.skulls, v -> s.skulls = v);
				toggle("Line to skulls", s.skullLine, v -> s.skullLine = v);
				toggle("Hide particles", s.voidHideParticles, v -> s.voidHideParticles = v);
			}
			case SLAYER_INFERNO -> {
				toggle("Shield colors", s.shieldColors, v -> s.shieldColors = v);
				toggle("Shield text", s.shieldText, v -> s.shieldText = v);
				toggle("Dagger helper", s.daggers, v -> s.daggers = v);
				chipRow(new String[]{"Twilight first", "Firedust first"}, s.firstDagger, i -> s.firstDagger = i);
				toggle("Mark boss shield", s.markShield, v -> s.markShield = v);
				toggle("Hide dagger chat", s.hideDaggerChat, v -> s.hideDaggerChat = v);
				toggle("Fire pits warning", s.firePits, v -> s.firePits = v);
				toggle("Fire pillar timer", s.pillar, v -> s.pillar = v);
				toggle("Clear view", s.clearView, v -> s.clearView = v);
			}
			case SLAYER_VAMPIRE -> {
				toggle("Own boss", s.ownBoss, v -> s.ownBoss = v);
				slayerColor("Own color", "own");
				toggle("Steak alert", s.ownSteakAlert, v -> s.ownSteakAlert = v);
				toggle("Twinclaws title", s.ownTwinclaws, v -> s.ownTwinclaws = v);
				slider("Twinclaws delay", s.twinclawsDelay + "ms", s.twinclawsDelay, 0, 1000, 50, v -> s.twinclawsDelay = v);
				toggle("Others' bosses (hit)", s.othersBoss, v -> s.othersBoss = v);
				slayerColor("Others color", "others");
				toggle("Co-op bosses", s.coopBoss, v -> s.coopBoss = v);
				slayerColor("Co-op color", "coop");
				alertLine("Co-op names", s.coopMembers, 4);
				toggle("Steak color", s.steakColor, v -> s.steakColor = v);
				slayerColor("Steak highlight", "steak");
				toggle("Line to boss", s.bloodLine, v -> s.bloodLine = v);
				slayerColor("Line color", "bloodLine");
				toggle("Blood ichors", s.ichor, v -> s.ichor = v);
				slayerColor("Ichor color", "ichor");
				toggle("Ichor lines", s.ichorLines, v -> s.ichorLines = v);
				toggle("Killer springs", s.spring, v -> s.spring = v);
				slayerColor("Spring color", "spring");
				toggle("Spring lines", s.springLines, v -> s.springLines = v);
			}
			case SLAYER_CLEANUP -> {
				toggle("Hide others' lasers", s.hideOthersLasers, v -> s.hideOthersLasers = v);
				toggle("Hide others' heads", s.hideOthersSkulls, v -> s.hideOthersSkulls = v);
				toggle("Hide mob names", s.hideMobNames, v -> s.hideMobNames = v);
				toggle("Hide white spawn fx", s.hideSpawnWhite, v -> s.hideSpawnWhite = v);
				toggle("Hide purple spawn fx", s.hideSpawnPurple, v -> s.hideSpawnPurple = v);
				toggle("Hide slayer spawn fx", s.hideSpawnSpecific, v -> s.hideSpawnSpecific = v);
				toggle("Hide magma cubes", s.hideIrrelevant, v -> s.hideIrrelevant = v);
				toggle("Hide boss damage", s.hideDamageNear, v -> s.hideDamageNear = v);
				toggle("Block unspawnable", s.blockNotSpawnable, v -> s.blockNotSpawnable = v);
			}
			default -> {
			}
		}
	}

	static String coinsLabel(long coins) {
		if (coins >= 1_000_000) {
			return format("%.1fM", coins / 1_000_000d);
		}
		if (coins >= 1_000) {
			return format("%.0fk", coins / 1_000d);
		}
		return String.valueOf(coins);
	}

	private static List<ClickGui.Part> m4Parts() {
		M4Config m4 = StrayConfig.get().m4;
		return List.of(
			ClickGui.part("Spirit Bear", Feature.M4_BEAR, () -> m4.spiritBear, v -> m4.spiritBear = v),
			ClickGui.part("Boss timer", null, () -> m4.timer, v -> m4.timer = v),
			ClickGui.part("Mob highlight", Feature.M4_HIGHLIGHT, () -> m4.highlight, v -> m4.highlight = v),
			ClickGui.part("Waypoints", Feature.M4_WAYPOINTS, () -> m4.waypoints, v -> m4.waypoints = v),
			ClickGui.part("Stun", Feature.M4_STUN, () -> m4.stun, v -> m4.stun = v),
			ClickGui.part("Overkill", Feature.M4_OVERKILL, () -> m4.overkill, v -> m4.overkill = v),
			ClickGui.part("Titles", Feature.M4_TITLES, () -> m4.titles, v -> m4.titles = v),
			ClickGui.part("Mob counter", Feature.M4_MOBS, () -> m4.mobCounter, v -> m4.mobCounter = v),
			ClickGui.part("Decoy", Feature.M4_DECOY, () -> m4.decoy, v -> m4.decoy = v),
			ClickGui.part("Tac", Feature.M4_TAC, () -> m4.tac, v -> m4.tac = v),
			ClickGui.part("Rabbits", Feature.M4_RABBITS, () -> m4.rabbits, v -> m4.rabbits = v),
			ClickGui.part("Trajectories", Feature.M4_TRAJ, () -> m4.trajectories, v -> m4.trajectories = v),
			ClickGui.part("Hide messages", Feature.M4_HIDE, () -> m4.hideMessages, v -> m4.hideMessages = v),
			ClickGui.part("Sounds", Feature.M4_SOUNDS, () -> m4.sounds, v -> m4.sounds = v),
			ClickGui.part("Render optimizer", Feature.M4_OPTIMIZER, () -> m4.renderOptimizer, v -> m4.renderOptimizer = v),
			ClickGui.part("Extra stats", Feature.M4_STATS, () -> m4.extraStats, v -> m4.extraStats = v)
		);
	}

	/** The setting names {@code feature}'s panel shows (filled while the menu search has text). */
	static List<String> settingLabels(Feature feature) {
		return feature == null ? List.of() : SETTING_LABELS.getOrDefault(feature, List.of());
	}

	/**
	 * While searching: runs every module's settings panel once without drawing (clipped away,
	 * mouse far off, row text recorded instead of drawn) and keeps the label column's text.
	 * Refreshed every few seconds, since rows come and go with other settings.
	 */
	private void collectSettingLabels() {
		long now = System.currentTimeMillis();
		if (ClickGui.filterText().isBlank() || !SETTING_LABELS.isEmpty() && now - settingLabelsAt < 3000L) {
			return;
		}
		settingLabelsAt = now;
		int hitCount = hits.size();
		EntityKind kind = visualsKind;
		String scope = fieldScope;
		String dropdown = dropdownOpen;
		graphics.enableScissor(-20, -20, -19, -19);
		try {
			dropdownOpen = null;
			collectedThisPass.clear();
			for (ClickGui.Mod mod : ClickGui.modules()) {
				collectLabels(mod.feature(), null);
				// Plain modules have no parts (null), only groups do.
				if (mod.parts() != null) {
					for (ClickGui.Part part : mod.parts()) {
						collectLabels(part.feature(), part.kind());
					}
				}
			}
		} finally {
			GuiDraw.recorder = null;
			graphics.disableScissor();
			visualsKind = kind;
			fieldScope = scope;
			dropdownOpen = dropdown;
			hits.subList(hitCount, hits.size()).clear();
		}
	}

	private void collectLabels(Feature feature, EntityKind kind) {
		// A feature can belong to more than one module: once per pass.
		if (feature == null || !collectedThisPass.add(feature)) {
			return;
		}
		List<String> labels = new ArrayList<>();
		GuiDraw.recorder = (text, x) -> {
			String label = text == null ? "" : text.trim();
			// The label column, indented sub-rows included; values sit on the right.
			if (x <= 24f && label.length() > 1 && !labels.contains(label)) {
				labels.add(label);
			}
		};
		if (kind != null) {
			visualsKind = kind;
		}
		fieldScope = feature.name();
		try {
			mouseX = -100000;
			mouseY = -100000;
			panel(0f, 0f, 220f);
			drawFeatureFields(feature);
		} catch (RuntimeException ignored) {
			// A panel that can't run without its screen state: no labels for it.
		}
		GuiDraw.recorder = null;
		SETTING_LABELS.put(feature, List.copyOf(labels));
	}

	private void drawFeatureFields(Feature feature) {
		if (EspSettings.draw(feature, this)) {
			return;
		}
		StrayConfig config = StrayConfig.get();
		EntityVisuals visuals = config.visuals(visualsKind);
		M4Config m4 = config.m4;
		FxConfig fx = config.miningFx;
		switch (feature) {
			case WORLD -> {
				cycle("Mode", config::worldTintModeLabel, config::cycleWorldTintMode);
				colorRow("Color", config.worldTintRgb, PickerTarget.WORLD);
				slider("Strength", format("%.0f", config.worldTintStrength * 100), config.worldTintStrength, v -> config.worldTintStrength = v);
				if (config.worldTintUsesLightmap()) {
					hint("Turn fullbright off");
				}
			}
			case SKY -> {
				toggle("End sky", config.endSkybox, v -> config.endSkybox = v);
				toggle("Match world", config.matchSkyToWorld, v -> config.matchSkyToWorld = v);
				colorRow("Color", config.matchSkyToWorld ? config.worldTintRgb : config.skyTintRgb, PickerTarget.SKY);
				slider("Strength", format("%.0f", config.skyTintStrength * 100), config.skyTintStrength, v -> config.skyTintStrength = v);
			}
			case FOG -> {
				toggle("Match world", config.matchFogToWorld, v -> config.matchFogToWorld = v);
				colorRow("Color", config.matchFogToWorld ? config.worldTintRgb : config.fogRgb, PickerTarget.FOG);
				rangeSlider("Start", format("%.0f%%", config.fogStart * 100), config.fogStart, 0f, 0.95f, v -> config.fogStart = v);
				rangeSlider("End", format("%.0f%%", config.fogEnd * 100), config.fogEnd, 0.05f, 1f, v -> config.fogEnd = v);
				slider("Density", format("%.0f", config.fogDensity * 100), config.fogDensity, v -> config.fogDensity = v);
			}
			case VIEW -> {
				slider("Aspect", aspectLabel(config.aspectRatio), (config.aspectRatio - 0.50f) / 0.70f, v -> config.aspectRatio = StrayConfig.clamp(0.50f + v * 0.70f, 0.50f, 1.20f));
				chipRow(ASPECT_LABELS, aspectChipIndex(config.aspectRatio), index -> {
					config.aspectEnabled = true;
					config.aspectRatio = ASPECTS[index];
				});
			}
			case SCHIZOPHRENIA -> {
				slider("Range", Math.round(config.schizophreniaRange) + " blocks", config.schizophreniaRange, 4, 128, 4, v -> config.schizophreniaRange = v);
				choiceRow("schizo-behaviour", "Behaviour", Schizophrenia.BEHAVIOURS, config.schizophreniaBehaviour, i -> config.schizophreniaBehaviour = i);
				toggle("Turn body too", config.schizophreniaBody, v -> config.schizophreniaBody = v);
				toggle("Head tilt", config.schizophreniaTilt, v -> config.schizophreniaTilt = v);
				toggle("Mobs too", config.schizophreniaMobs, v -> config.schizophreniaMobs = v);
				choiceRow("schizo-intensity", "Intensity", Schizophrenia.INTENSITIES, config.schizophreniaIntensity, i -> config.schizophreniaIntensity = i);
				toggle("Whispers", config.schizophreniaWhispers, v -> config.schizophreniaWhispers = v);
				toggle("Nametags say your name", config.schizophreniaNametags, v -> config.schizophreniaNametags = v);
				toggle("Fake pings", config.schizophreniaPings, v -> config.schizophreniaPings = v);
				toggle("Shadow people", config.schizophreniaShadows, v -> config.schizophreniaShadows = v);
				clickButton("Have an episode now", Schizophrenia::episodeNow);
			}
			case ROUTES -> {
				toggle("Line to next point", config.routesTracer, v -> config.routesTracer = v);
				toggle("Show the point after", config.routesShowNext, v -> config.routesShowNext = v);
				toggle("Through walls", config.routesThroughWalls, v -> config.routesThroughWalls = v);
				slider("Reach radius", format("%.1f", config.routesRadius), (config.routesRadius - 0.5f) / 9.5f, v -> config.routesRadius = Math.round((0.5f + v * 9.5f) * 2f) / 2f);
				cycle("Colour", () -> option(Routes.COLOR_NAMES, config.routesColor), () -> config.routesColor = nextOption(Routes.COLOR_NAMES, config.routesColor));
				bindRow("Next point", 30);
				bindRow("Previous point", 31);
				bindRow("Add point here", 32);
			}
			case WAYPOINTS -> {
				slider("Width", format("%.2f", config.waypointWidth), (config.waypointWidth - 0.25f) / 9.75f, v -> config.waypointWidth = snapInt(25f + v * 975f, 25, 1000, 25) / 100f);
				slider("Height", format("%.2f", config.waypointHeight), (config.waypointHeight - 0.25f) / 19.75f, v -> config.waypointHeight = snapInt(25f + v * 1975f, 25, 2000, 25) / 100f);
				slider("Outline thickness", config.waypointThickness <= 0f ? "Off" : Math.round(config.waypointThickness) + " px", config.waypointThickness, 0, 10, 1, v -> config.waypointThickness = v);
				argbColor("Outline colour", "waypointOutline");
				argbColor("Fill colour", "waypointFill");
				toggle("Centre on block", config.waypointsSnap, v -> config.waypointsSnap = v);
				toggle("Through walls", config.waypointsThroughWalls, v -> config.waypointsThroughWalls = v);
				clickButton("Place at my feet", () -> monoMessage(BoxWaypoints.addHere()));
				clickButton("Restyle nearest", () -> monoMessage(BoxWaypoints.restyleNearest()));
				clickButton("Remove nearest", () -> monoMessage(BoxWaypoints.removeNearest()));
				int count = BoxWaypoints.count();
				clickButton(count == 0 ? "No waypoints here" : "Clear " + count + (count == 1 ? " waypoint" : " waypoints") + " here", () -> monoMessage(BoxWaypoints.clear()));
			}
			case SPACE_ROOF -> {
				choiceRow("space-roof-style", "Style", SpaceRoof.STYLES, config.spaceRoofStyle, i -> config.spaceRoofStyle = i);
				colorRow("Colour", config.spaceRoofRgb, PickerTarget.SPACE_ROOF);
				int wallFade = Math.round(config.spaceRoofFade);
				slider("Wall fade", wallFade == 0 ? "Off" : wallFade + (wallFade == 1 ? " block" : " blocks"), config.spaceRoofFade, 0, 20, 1, v -> config.spaceRoofFade = v);
				toggle("Shooting stars", config.spaceRoofShootingStars, v -> config.spaceRoofShootingStars = v);
				toggle("Falling stardust", config.spaceRoofStardust, v -> config.spaceRoofStardust = v);
				toggle("Nebula light", config.spaceRoofLight, v -> config.spaceRoofLight = v);
				toggle("Glowing seams", config.spaceRoofSeams, v -> config.spaceRoofSeams = v);
				toggle("Space cracks", config.spaceRoofCracks, v -> config.spaceRoofCracks = v);
				toggle("Rising debris", config.spaceRoofDebris, v -> config.spaceRoofDebris = v);
				toggle("Starlit floor", config.spaceRoofReflect, v -> config.spaceRoofReflect = v);
				float strength = StrayConfig.clamp(config.spaceRoofReflectStrength, 0.25f, 3f);
				slider("Reflection strength", format("%.2fx", strength), (strength - 0.25f) / 2.75f, v -> config.spaceRoofReflectStrength = 0.25f + snapInt(v * 11f, 0, 11, 1) * 0.25f);
				toggle("Cosmic haze", config.spaceRoofMist, v -> config.spaceRoofMist = v);
				// Each roof piece's height: moves its sky up or down whole blocks from where it was placed.
				for (String[] piece : SpaceRoof.PIECES) {
					String key = piece[0];
					int lift = Math.clamp(config.spaceRoofHeights.getOrDefault(key, 0), -6, 6);
					String text = lift == 0 ? "As placed" : (lift > 0 ? "+" : "") + lift + (Math.abs(lift) == 1 ? " block" : " blocks");
					slider(piece[1] + " height", text, (lift + 6) / 12f, v -> {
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
				colorRow("Accent colour", config.monochromeRgb, PickerTarget.MONOCHROME);
				toggle("Splash", config.monochromeSplash, v -> config.monochromeSplash = v);
				choiceRow("mono-splash-hue", "Splash colour", Monochrome.SPLASH_LABELS, config.monochromeSplashHue, i -> config.monochromeSplashHue = i);
				slider("Splash range", Math.round(config.monochromeSplashWidth) + "\u00B0", config.monochromeSplashWidth, 5, 90, 1, v -> config.monochromeSplashWidth = v);
				slider("Contrast", percent(config.monochromeContrast), (config.monochromeContrast - 0.5f), v -> config.monochromeContrast = snapInt(50f + v * 100f, 50, 150, 5) / 100f);
				toggle("Usable blocks", config.monochromeUsable, v -> config.monochromeUsable = v);
				toggle("Whole screen", config.monochromeScreen, v -> config.monochromeScreen = v);
				Block looked = Monochrome.lookedAt();
				String lookedName = looked == null ? null : Monochrome.name(looked);
				clickButton(looked == null ? "Look at a block to add it" : "Add " + lookedName, () -> {
					if (looked != null) {
						monoMessage(Monochrome.add(looked) ? "Added " + lookedName + "." : lookedName + " is on your list already.");
					}
				});
				clickButton(looked == null ? "Look at a block to remove it" : "Remove " + lookedName, () -> {
					if (looked != null) {
						monoMessage(Monochrome.remove(looked) ? "Removed " + lookedName + "." : lookedName + " isn't on your list.");
					}
				});
				int count = Monochrome.listSize();
				clickButton(count == 0 ? "Your list is empty" : "Clear your list (" + count + (count == 1 ? " block)" : " blocks)"), () -> {
					if (Monochrome.listSize() > 0) {
						Monochrome.clear();
						monoMessage("Cleared your Monochrome list.");
					}
				});
			}
			case MOTION -> {
				cycle("Algorithm", config::motionBlurAlgorithmLabel, config::cycleMotionBlurAlgorithm);
				rangeSlider("Strength", format("%.1f", config.motionBlurStrength), config.motionBlurStrength, 0f, 2f, v -> config.motionBlurStrength = v);
				toggle("Refresh scale", config.motionBlurRefreshScale, v -> config.motionBlurRefreshScale = v);
			}
			case HELD_ITEM -> {
				toggle("Silhouette", config.heldItemShaderSilhouette, v -> config.heldItemShaderSilhouette = v);
				cycle("Style", config::heldItemShaderStyleLabel, config::cycleHeldItemShaderStyle);
				colorRow("Tint", config.heldItemShaderRgb, PickerTarget.HELD_ITEM);
				colorRow("Outline", config.heldItemShaderOutlineRgb, PickerTarget.HELD_ITEM_OUTLINE);
				slider("Tint", percent(config.heldItemShaderFill), (config.heldItemShaderFill - 0.08f) / 0.77f, v -> config.heldItemShaderFill = StrayConfig.clamp(0.08f + v * 0.77f, 0.08f, 0.85f));
				rangeSlider("Thickness", percent(config.heldItemShaderOutline), config.heldItemShaderOutline, 0.15f, 1.50f, v -> config.heldItemShaderOutline = v);
				rangeSlider(config.heldItemShaderStyleLabel(), percent(config.heldItemShaderSmoke), config.heldItemShaderSmoke, 0.10f, 1.50f, v -> config.heldItemShaderSmoke = v);
			}

			case AUTO_CLICKER -> {
				if (!Edition.LEGIT) {
					toggle("Whitelist only", config.autoClickerWhiteListOnly, v -> config.autoClickerWhiteListOnly = v);
					toggle("Allow breaking", config.autoClickerAllowBreaking, v -> config.autoClickerAllowBreaking = v);
					toggle("Block dungeon breaker", config.autoClickerBlockBreaker, v -> config.autoClickerBlockBreaker = v);
					toggle("Terminator only", config.autoClickerTerminatorOnly, v -> config.autoClickerTerminatorOnly = v);
					if (config.autoClickerTerminatorOnly) {
						cpsSlider(config.autoClickerCps, v -> config.autoClickerCps = v);
						hint("/autoclicker add left|right");
					} else {
						clickerHand("Left", config.autoClickerEnableLeftClick, v -> config.autoClickerEnableLeftClick = v, config.autoClickerLeftCps, v -> config.autoClickerLeftCps = v, 1);
						clickerHand("Right", config.autoClickerEnableRightClick, v -> config.autoClickerEnableRightClick = v, config.autoClickerRightCps, v -> config.autoClickerRightCps = v, 2);
					}
				}
			}
			case AUTO_EXPERIMENTS -> {
				if (!Edition.LEGIT) {
					slider("Click delay", config.autoExperimentsClickDelay + "ms", config.autoExperimentsClickDelay, 100, 1000, 10, v -> config.autoExperimentsClickDelay = v);
					slider("Delay variety", config.autoExperimentsDelayVariety + "ms", config.autoExperimentsDelayVariety, 0, 1000, 10, v -> config.autoExperimentsDelayVariety = v);
					toggle("Auto close", config.autoExperimentsAutoClose, v -> config.autoExperimentsAutoClose = v);
					slider("Serum count", String.valueOf(config.autoExperimentsSerumCount), config.autoExperimentsSerumCount, 0, 3, 1, v -> config.autoExperimentsSerumCount = v);
					toggle("Get max XP", config.autoExperimentsGetMaxXp, v -> config.autoExperimentsGetMaxXp = v);
					toggle("Superpairs", config.autoExperimentsSuperpairs, v -> config.autoExperimentsSuperpairs = v);
					toggle("Skip books", config.superpairsSkipBooks, v -> config.superpairsSkipBooks = v);
					toggle("Skip Titanic", config.superpairsSkipTitanic, v -> config.superpairsSkipTitanic = v);
					toggle("Skip XP dyes", config.superpairsSkipXp, v -> config.superpairsSkipXp = v);
					toggle("Skip bottles", config.superpairsSkipBottles, v -> config.superpairsSkipBottles = v);
					toggle("Skip Guardian pet", config.superpairsSkipPets, v -> config.superpairsSkipPets = v);
				}
			}
			case EXPERIMENT_SOLVER -> {
				toggle("Superpairs memory", config.experimentSuperpairs, v -> config.experimentSuperpairs = v);
				toggle("Prevent misclicks", config.experimentPreventMisclicks, v -> config.experimentPreventMisclicks = v);
				toggle("Max clicks alert", config.experimentMaxClicksAlert, v -> config.experimentMaxClicksAlert = v);
				argbColor("Next click", "experimentNextArgb");
				argbColor("Click after", "experimentAfterArgb");
			}

			case BLOCK -> colorRow("Color", config.blockOutlineRgb, PickerTarget.BLOCK);
			case CHEST -> {
				toggle("Chest ESP", config.chestEspEnabled, v -> config.chestEspEnabled = v);
				toggle("Tracers", config.chestEspTracers, v -> config.chestEspTracers = v);
				toggle("Through walls", config.chestEspThroughWalls, v -> config.chestEspThroughWalls = v);
				colorRow("Color", config.chestEspRgb, PickerTarget.CHEST);
				toggle("Powder per hour HUD", config.powderMiningHud, v -> config.powderMiningHud = v);
				clickAction("Reset per hour", PowderProgress::resetRates);
			}
			case FX_PROCS -> {
				cycle("Look", () -> option(PristineFx.LOOKS, fx.funLook), () -> fx.funLook = nextOption(PristineFx.LOOKS, fx.funLook));
				cycle("Coins", () -> option(PristineFx.COIN_STYLES, fx.funCoinStyle), () -> fx.funCoinStyle = nextOption(PristineFx.COIN_STYLES, fx.funCoinStyle));
				stepSlider("Coin size", fx.funCoinSize + "%", fx.funCoinSize, 50, 200, 10, v -> fx.funCoinSize = v);
				stepSlider("Coin hue", fx.funCoinHue == 0 ? "Gold" : fx.funCoinHue + "\u00B0", fx.funCoinHue, 0, 350, 10, v -> fx.funCoinHue = v);
				stepSlider("Coin opacity", fx.funCoinOpacity + "%", fx.funCoinOpacity, 10, 100, 1, v -> fx.funCoinOpacity = v);
				stepSlider("Gem opacity", fx.funGemOpacity + "%", fx.funGemOpacity, 20, 100, 1, v -> fx.funGemOpacity = v);
				toggle("Text", fx.funText, v -> fx.funText = v);
				stepSlider("Text size", fx.funTextSize + "%", fx.funTextSize, 50, 250, 10, v -> fx.funTextSize = v);
				stepSlider("Text hue", fx.funTextHue == 0 ? "Auto" : fx.funTextHue + "\u00B0", fx.funTextHue, 0, 360, 10, v -> fx.funTextHue = v);
				cycle("Rainbow text", () -> option(PristineFx.RAINBOW_MODES, fx.funRainbow), () -> fx.funRainbow = nextOption(PristineFx.RAINBOW_MODES, fx.funRainbow));
				stepSlider("Duration", fx.funTextDuration + "%", fx.funTextDuration, 50, 300, 10, v -> fx.funTextDuration = v);
				toggle("Sounds", fx.funSounds, v -> fx.funSounds = v);
				cycle("Sound style", () -> option(PristineFx.SOUND_PROFILES, fx.funSoundProfile), () -> fx.funSoundProfile = nextOption(PristineFx.SOUND_PROFILES, fx.funSoundProfile));
				cycle("Your sounds", () -> fx.funSoundPack.isEmpty() ? "None" : fx.funSoundPack, () -> fx.funSoundPack = MiningFx.nextPack(fx.funSoundPack, CustomSounds.names()));
				stepSlider("Volume", fx.funVolume + "%", fx.funVolume, 0, 100, 1, v -> fx.funVolume = v);
				toggle("Own break sound", fx.funBreakSound, v -> fx.funBreakSound = v);
				toggle("Mute glass breaking", fx.muteGlassBreak, v -> fx.muteGlassBreak = v);
				toggle("Higher in a row", fx.procPitch, v -> fx.procPitch = v);
				stepSlider("Higher per proc", fx.procPitchStep + "%", fx.procPitchStep, 1, 25, 1, v -> fx.procPitchStep = v);
				stepSlider("Highest", fx.procPitchMax + "%", fx.procPitchMax, 5, 100, 1, v -> fx.procPitchMax = v);
				cycle("In a row means", () -> option(PITCH_MODES, fx.procPitchMode), () -> fx.procPitchMode = nextOption(PITCH_MODES, fx.procPitchMode));
				stepSlider("Within", fx.procPitchWindow + "s", fx.procPitchWindow, 2, 120, 1, v -> fx.procPitchWindow = v);
				stepSlider("Misses allowed", String.valueOf(fx.procPitchMisses), fx.procPitchMisses, 0, 10, 1, v -> fx.procPitchMisses = v);
				cycle("Your pictures", () -> fx.texturePack.isEmpty() ? "None" : fx.texturePack, () -> fx.texturePack = MiningFx.nextPack(fx.texturePack, CustomTextures.names()));
				stepSlider("Picture detail", fx.textureDetail + " px", fx.textureDetail, 8, 32, 1, v -> fx.textureDetail = v);
				clickAction("Open sounds folder", () -> MiningFx.openFolder(CustomSounds.DIR));
				clickAction("Open pictures folder", () -> MiningFx.openFolder(CustomTextures.DIR));
				clickAction("Reload your files", MiningFx::reloadPacks);
				clickAction("Test 1x", () -> MiningFx.preview(() -> PristineFx.trigger(1, 6_080)));
				clickAction("Test 3x", () -> MiningFx.preview(() -> PristineFx.trigger(3, 18_240)));
				clickAction("Test 5x", () -> MiningFx.preview(() -> PristineFx.trigger(5, 30_400)));
				clickAction("Relearn normal size", PristineFx::forgetNormal);
			}
			case FX_TRACKER -> {
				toggle("Show when empty", fx.trackerAlways, v -> fx.trackerAlways = v);
				clickAction("Reset counts", ProcTracker::reset);
			}
			case RINGS -> {
				if (!Edition.LEGIT) {
					toggle("Show rings", config.commandRingsRender, v -> config.commandRingsRender = v);
					colorRow("Color", config.commandRingsRgb, PickerTarget.RINGS);
					int rings = CommandRings.count();
					clickRow("Clear " + (rings == 0 ? "rings" : rings + " ring" + (rings == 1 ? "" : "s")) + " on " + IslandSaves.label(), CommandRings::clear);
					GuiDraw.small(graphics, font, "/stray cmd \"warp hub\" 2  ·  saved on this island", rowX, rowY + 2, Theme.MUTED);
				}
			}
			case METAL -> toggle("Tool title", config.metalDetectorToolTitle, v -> config.metalDetectorToolTitle = v);
			case WATERMARK -> {
				// Its style is the theme's (Misc > Look).
				toggle("FPS", config.watermarkFps, v -> config.watermarkFps = v);
				toggle("Ping", config.watermarkPing, v -> config.watermarkPing = v);
				toggle("Clock", config.watermarkTime, v -> config.watermarkTime = v);
				toggle("Name", config.watermarkName, v -> config.watermarkName = v);
			}
			case MUSIC -> {
				dropdown("music", "Layout", StrayConfig.MUSIC_LAYOUT_LABELS, config.musicLayoutIndexOf(), i -> config.setMusicLayout(StrayConfig.MUSIC_LAYOUTS[i]));
				toggle("Hide when idle", config.musicHideIdle, v -> config.musicHideIdle = v);
				toggle("Song Notification", config.musicChatAnnounce, v -> config.musicChatAnnounce = v);
				toggle("Share in party chat", config.musicPartyShare, v -> config.musicPartyShare = v);
				toggle("Spotify", config.spotifyEnabled, v -> config.spotifyEnabled = v);
			}
			case PIP -> {
				List<PipCapture.WindowInfo> windows = PipCapture.windowsForMenu();
				if (windows.isEmpty()) {
					clickRow(PipCapture.supported() ? "No windows found" : "Windows only", PipCapture::cycleWindow);
				} else {
					String[] titles = new String[windows.size()];
					for (int i = 0; i < titles.length; i++) {
						titles[i] = clip(windows.get(i).title(), (int) (rowW * 0.55f) - 8);
					}
					dropdown("pip", "Window", titles, PipCapture.pickedIndex(windows), i -> PipCapture.pick(windows.get(i)));
				}
				stepSlider("Capture", config.pipFps + " fps", config.pipFps, 15, 60, 1, v -> config.pipFps = v);
				slider("Opacity", percent(config.pipOpacity), config.pipOpacity, v -> config.pipOpacity = StrayConfig.clamp(v, 0.25f, 1f));
			}
			case RAWMATS -> {
				cycle("Materials", config::rawmatsModeLabel, config::cycleRawmatsMode);
				cycle("Display", config::rawmatsDisplayLabel, config::cycleRawmatsDisplay);
				toggle("Count ones you have", config.rawmatsCountOwned, v -> config.rawmatsCountOwned = v);
			}
			case COMMISSIONS -> {
				toggle("Highlight completed", config.commissionsHighlight, v -> config.commissionsHighlight = v);
				toggle("Update HUD from the menu", config.commissionsHud, v -> config.commissionsHud = v);
				if (!Edition.LEGIT) {
					toggle("Auto claim", config.commissionsAutoClaim, v -> config.commissionsAutoClaim = v);
					toggle("Use Royal Pigeon", config.commissionsPigeon, v -> config.commissionsPigeon = v);
					toggle("Close menu after", config.commissionsClose, v -> config.commissionsClose = v);
				}
			}
			case MINING -> {
				toggle("Mining panel", config.miningHudEnabled, v -> config.miningHudEnabled = v);
				pickGroup("mininghide", "Hide in the panel", MiningHudRenderer.PARTS, MiningHudRenderer::hidden, MiningHudRenderer::flip);
				toggle("Ability alert", config.miningAbilityAlert, v -> config.miningAbilityAlert = v);
				toggle("Progress in numbers", config.miningHudNumbers, v -> config.miningHudNumbers = v);
				clickAction("Reset per hour", CommissionRates::reset);
				toggle("Powders HUD", config.miningPowders, v -> config.miningPowders = v);
				toggle("Crystals HUD", config.crystalsHud, v -> config.crystalsHud = v);
				toggle("Pickaxe ability timer", config.pickaxeAbilityHud, v -> config.pickaxeAbilityHud = v);
				toggle("Drill fuel HUD", config.miningFuel, v -> config.miningFuel = v);
				argbColor("Ready colour", "mineColorReady");
				argbColor("Working colour", "mineColorWorking");
				argbColor("Empty colour", "mineColorEmpty");
				argbColor("Placed colour", "mineColorPlaced");
				argbColor("Found / collected colour", "mineColorFound");
				argbColor("Missing colour", "mineColorMissing");
				toggle("Scatha timer", config.scathaHudEnabled, v -> config.scathaHudEnabled = v);
				if (config.scathaHudEnabled) {
					toggle("Scatha: ready alert", config.scathaAlert, v -> config.scathaAlert = v);
				}
				toggle("Forge planner", config.forgeCraftHud, v -> config.forgeCraftHud = v);
				toggle("Forge: own recipe only", config.forgeCraftDirect, v -> {
					config.forgeCraftDirect = v;
					ForgeCraft.refresh();
				});
				toggle("CH map", config.crystalHollowsMap, v -> config.crystalHollowsMap = v);
				toggle("CH map waypoint names", config.crystalHollowsMapLabels, v -> config.crystalHollowsMapLabels = v);
				clickAction("Move HUDs", () -> minecraft.gui.setScreen(new HudEditorScreen()));
			}
			case FARMING -> slider("Scale", percent(config.farmingYawPitchScale), (config.farmingYawPitchScale - 0.50f) / 1.50f, v -> config.farmingYawPitchScale = StrayConfig.clampHudScale(0.50f + v * 1.50f));
			case PLOTS -> toggle("Close on click", config.gardenPlotsCloseOnClick, v -> config.gardenPlotsCloseOnClick = v);
			case PEST -> {
				toggle("Nametag", config.pestEspNametag, v -> config.pestEspNametag = v);
				toggle("Through walls", config.pestEspThroughWalls, v -> config.pestEspThroughWalls = v);
				colorRow("Color", config.pestEspRgb, PickerTarget.PEST);
				if (!Edition.LEGIT) {
					slider("Bag delay", config.emptyVacuumDelay + " ticks", config.emptyVacuumDelay, 1, 10, 1, v -> config.emptyVacuumDelay = v);
					bindRow("Empty bag", 14);
				}
				bindRow("Pest plot", 15);
			}
			case POSITION_ALERTS -> {
				clickRow("Edit positions", () -> minecraft.gui.setScreen(new PositionsScreen(this)));
				toggle("Alert as a title", config.positionAlertsTitle, v -> config.positionAlertsTitle = v);
				toggle("Alert in chat", config.positionAlertsChat, v -> config.positionAlertsChat = v);
				toggle("Player name instead of class", config.positionAlertsName, v -> config.positionAlertsName = v);
				toggle("Show areas", config.positionAreasShow, v -> config.positionAreasShow = v);
				cycle("Style", () -> option(PositionAlerts.STYLES, config.positionAreasStyle), () -> config.positionAreasStyle = nextOption(PositionAlerts.STYLES, config.positionAreasStyle));
				argbColor("Colour", "positionAreaColor");
				toggle("Light up when occupied", config.positionAreasLight, v -> config.positionAreasLight = v);
			}
			case PEST_ALERT -> {
				toggle("Title", config.pestAlertTitle, v -> config.pestAlertTitle = v);
				toggle("Sound", config.pestAlertSound, v -> config.pestAlertSound = v);
				choiceRow("pest-sound", "Which sound", PestAlert.SOUND_LABELS, config.pestAlertSoundIndex, i -> {
					config.pestAlertSoundIndex = i;
					PestAlert.play();
				});
				slider("Volume", percent(config.pestAlertVolume), config.pestAlertVolume, v -> config.pestAlertVolume = Math.round(v * 20f) / 20f);
				slider("Pitch", format("%.2f", config.pestAlertPitch), (config.pestAlertPitch - 0.5f) / 1.5f, v -> config.pestAlertPitch = Math.round((0.5f + v * 1.5f) * 20f) / 20f);
				slider("Repeat", config.pestAlertRepeat + "x", config.pestAlertRepeat, 1, 5, 1, v -> config.pestAlertRepeat = v);
				clickAction("Test sound", PestAlert::play);
			}
			case PEST_COOLDOWN -> {
				toggle("Swap alert", config.pestCooldownTitle, v -> config.pestCooldownTitle = v);
				alertLine("Title", config.pestCooldownAlert, 1);
				alertLine("Subtitle", config.pestCooldownAlertSub, 2);
				if (!Edition.LEGIT) {
					toggle("Auto loadout", config.pestLoadoutSwap, v -> config.pestLoadoutSwap = v);
					if (config.pestLoadoutSwap) {
						alertLine("Swap at", config.pestLoadoutAt, 3);
					}
				}
			}
			case SLAYER_HUD, SLAYER_PROFIT, SLAYER_RNG, SLAYER_KILLS, SLAYER_LEVEL, SLAYER_ALERTS, SLAYER_ESP, SLAYER_WOLF, SLAYER_VOID, SLAYER_INFERNO, SLAYER_VAMPIRE, SLAYER_CLEANUP ->
				drawSlayerFields(feature);
			case LEAP_MENU -> {
				toggle("Teammate POV", config.leapPov, v -> config.leapPov = v);
				choiceRow("leaporder", "Order", LeapMenu.SORTING, config.leapSorting, i -> config.leapSorting = i);
				if (config.leapSorting == LeapMenu.CUSTOM) {
					screenAction("Edit order", LeapOrderScreen::new);
				}
				toggle("Left click only", config.leapLeftClickOnly, v -> config.leapLeftClickOnly = v);
				toggle("Keys 1-4 leap", config.leapKeybinds, v -> config.leapKeybinds = v);
				if (!Edition.LEGIT) {
					// Noamm's instant leap menu: opens before the server's, clicks queue until heads load.
					toggle("Instant open", config.leapInstant, v -> config.leapInstant = v);
				}
				toggle("Announce leap", config.leapAnnounce, v -> config.leapAnnounce = v);
				toggle("Tint dead players", config.leapTintDead, v -> config.leapTintDead = v);
				toggle("Show last door opener", config.leapShowDoorOpener, v -> config.leapShowDoorOpener = v);
				slider("Card size", config.leapScale + "%", config.leapScale, 50, 300, 5, v -> config.leapScale = v);
				slider("Background opacity", config.leapBgOpacity + "%", config.leapBgOpacity, 0, 100, 1, v -> config.leapBgOpacity = v);
			}
			case P3_START -> {
				leapField("Label", "p3-label", () -> config.p3StartLabel, v -> config.p3StartLabel = v, "None");
				dropdown("p3-format", "Time", P3StartTimer.FORMATS, StrayConfig.clamp(config.p3StartFormat, 0, P3StartTimer.FORMATS.length - 1), i -> config.p3StartFormat = i);
				toggle("Start in the accent colour", config.p3StartAccent, v -> config.p3StartAccent = v);
				if (!config.p3StartAccent) {
					argbColor("Start colour", "p3StartColor");
				}
				argbColor("End colour", "p3StartEndColor");
				toggle("Tick in the last second", config.p3StartSound, v -> config.p3StartSound = v);
			}

			case LAG_TRACKER -> {
				int ms = LagTracker.clampMs(config.lagThresholdMs);
				slider("Lag for", format("%.2fs", ms / 1000f), ms, LagTracker.MIN_MS, LagTracker.MAX_MS, 50, v -> config.lagThresholdMs = v);
				alertLine("Message", config.lagMessage, 5);
				toggle("Only in dungeon runs", config.lagDungeonsOnly, v -> config.lagDungeonsOnly = v);
				toggle("Time lost at run end", config.lagRunSummary, v -> config.lagRunSummary = v);
			}
			case TRAJECTORIES -> {
				if (!Edition.LEGIT) {
					toggle("Melee target", config.trajectoriesMelee, v -> config.trajectoriesMelee = v);
					toggle("Path lines", config.trajectoriesPath, v -> config.trajectoriesPath = v);
					toggle("Mage beam", config.trajectoriesMageBeam, v -> config.trajectoriesMageBeam = v);
					if (config.trajectoriesMageBeam) {
						indent(8f);
						slider("Beam range", config.trajectoriesMageRange + " blocks", config.trajectoriesMageRange, 5, 60, 1, v -> config.trajectoriesMageRange = v);
						indent(0f);
					}
					colorChoice(config.trajectoriesAccent, v -> config.trajectoriesAccent = v, config.trajectoriesRgb, PickerTarget.TRAJECTORIES);
					widthSlider(config.trajectoriesWidth, v -> config.trajectoriesWidth = v);
					toggle("Blurry haze", config.trajectoriesHaze, v -> config.trajectoriesHaze = v);
					if (config.trajectoriesHaze) {
						argbColor("Haze colour", "trajectoriesHazeColor");
						amountSlider("Blur inside", config.trajectoriesHazeBlur, v -> config.trajectoriesHazeBlur = v);
						amountSlider("Molten haze", config.trajectoriesHazeAmount, v -> config.trajectoriesHazeAmount = v);
					}
				}
			}
			case HIT_FLASH -> {
				slider("Strength", config.hitFlashStrength + "%", config.hitFlashStrength, 20, 100, 5, v -> config.hitFlashStrength = v);
				colorChoice(config.hitFlashAccent, v -> config.hitFlashAccent = v, config.hitFlashRgb, PickerTarget.HIT_FLASH);
			}
			case KILL_BURST -> {
				choiceRow("killburststyle", "Style", KillBurst.STYLES, config.killBurstStyle, i -> config.killBurstStyle = i);
				slider("Size", config.killBurstSize + "%", config.killBurstSize, 50, 200, 5, v -> config.killBurstSize = v);
				colorChoice(config.killBurstAccent, v -> config.killBurstAccent = v, config.killBurstRgb, PickerTarget.KILL_BURST);
			}
			case SALVATION_BEAM -> {
				choiceRow("beamstyle", "Style", SalvationBeam.STYLES, config.salvationBeamStyle, i -> {
					config.salvationBeamStyle = i;
					SalvationBeam.show();
				});
				slider("Thickness", config.salvationBeamWidth + "%", config.salvationBeamWidth, 25, 300, 5, v -> config.salvationBeamWidth = v);
				colorChoice(config.salvationBeamAccent, v -> config.salvationBeamAccent = v, config.salvationBeamRgb, PickerTarget.SALVATION);
			}
			case HIT_SOUNDS -> {
				// Stray's sounds first, then the files in config/stray/hitsounds.
				List<String> labels = HitSoundFiles.labels();
				int builtIn = HitSounds.LABELS.length;
				List<String> files = HitSoundFiles.files();
				int picked = config.arrowHitSoundFile != null && files.contains(config.arrowHitSoundFile)
					? builtIn + files.indexOf(config.arrowHitSoundFile)
					: Math.floorMod(config.arrowHitSoundType, builtIn);
				dropdown("hitsound", "Sound", labels.toArray(new String[0]), picked, i -> {
					if (i < builtIn) {
						config.arrowHitSoundType = i;
						config.arrowHitSoundFile = "";
					} else {
						config.arrowHitSoundFile = labels.get(i);
					}
					HitSounds.playChosen();
				});
				slider("Volume", config.arrowHitVolume + "%", config.arrowHitVolume, 0, 100, 5, v -> config.arrowHitVolume = v);
				clickButton("Play", HitSounds::playChosen);
				clickButton("Open hitsounds folder", HitSoundFiles::openFolder);
				clickButton("Refresh (" + files.size() + (files.size() == 1 ? " file)" : " files)"), HitSoundFiles::refresh);
			}
			case SWING_TRAIL -> {
				slider("Length", config.swingTrailLength + "%", config.swingTrailLength, 50, 200, 5, v -> config.swingTrailLength = v);
				toggle("Glow", config.swingTrailGlow, v -> config.swingTrailGlow = v);
				colorChoice(config.swingTrailAccent, v -> config.swingTrailAccent = v, config.swingTrailRgb, PickerTarget.SWING_TRAIL);
			}
			case PLAYER_SIZE -> {
				choiceRow("playersizewho", "Players", PlayerSize.WHO, config.playerSizeWho, i -> config.playerSizeWho = i);
				sizeSlider("Width", config.playerSizeX, v -> config.playerSizeX = v);
				sizeSlider("Height", config.playerSizeY, v -> config.playerSizeY = v);
				sizeSlider("Depth", config.playerSizeZ, v -> config.playerSizeZ = v);
				toggle("Upside down", config.playerSizeUpsideDown, v -> config.playerSizeUpsideDown = v);
			}
			case DIANA -> {
				toggle("Sphinx solver", config.sphinxSolver, v -> config.sphinxSolver = v);
				if (!Edition.LEGIT) {
					toggle("Auto answer", config.sphinxAutoAnswer, v -> config.sphinxAutoAnswer = v);
					slider("Answer delay", config.sphinxDelayMs == 0 ? "None" : config.sphinxDelayMs + "ms", config.sphinxDelayMs, 0, 1000, 50, v -> config.sphinxDelayMs = v);
				}
				toggle("Burrow guess", config.dianaGuess, v -> config.dianaGuess = v);
				toggle("Line to guess", config.dianaGuessLine, v -> config.dianaGuessLine = v);
				bindRow("Warp key", 33);
				toggle("Warp title", config.dianaWarpTitle, v -> config.dianaWarpTitle = v);
				if (!Edition.LEGIT) {
					toggle("Auto warp", config.dianaAutoWarp, v -> config.dianaAutoWarp = v);
				}
				slider("Warp difference", config.dianaWarpDiff + " blocks", config.dianaWarpDiff, 0, 60, 1, v -> config.dianaWarpDiff = v);
				toggle("Don't warp if close", config.dianaWarpNotClose, v -> config.dianaWarpNotClose = v);
				for (DianaWarp.Warp warp : DianaWarp.WARPS) {
					String name = warp.name();
					toggle("Use " + warp.label() + " warp", config.dianaWarps.contains(name), v -> {
						config.dianaWarps.remove(name);
						if (v) {
							config.dianaWarps.add(name);
						}
					});
				}
			}
			case AUTO_HARP -> slider("Timing offset", (config.autoHarpOffset > 0 ? "+" : "") + config.autoHarpOffset + "ms", config.autoHarpOffset, -250, 250, 5, v -> config.autoHarpOffset = v);
			case AUTO_I4 -> {
				slider("Attack speed", AutoI4.attackSpeedLabel(), config.autoI4AttackSpeed, 0, 150, 1, v -> config.autoI4AttackSpeed = v);
				slider("Aim speed", config.autoI4AimSpeed + "%", config.autoI4AimSpeed, 50, 200, 5, v -> config.autoI4AimSpeed = v);
				toggle("Predictions", config.autoI4Predict, v -> config.autoI4Predict = v);
				toggle("Hold right click", config.autoI4Hold, v -> config.autoI4Hold = v);
				toggle("Humanize", config.autoI4Humanize, v -> config.autoI4Humanize = v);
				if (config.autoI4Humanize) {
					indent(8f);
					slider("Overaim chance", config.autoI4Overaim + "%", config.autoI4Overaim, 0, 100, 5, v -> config.autoI4Overaim = v);
					slider("Reaction time", config.autoI4ReactionMs + "ms", config.autoI4ReactionMs, 0, 400, 10, v -> config.autoI4ReactionMs = v);
					indent(0f);
				}
				toggle("Rod swap", config.autoI4Rod, v -> config.autoI4Rod = v);
				toggle("Mask swap", config.autoI4Mask, v -> config.autoI4Mask = v);
				if (config.autoI4Rod && config.autoI4Mask) {
					indent(8f);
					choiceRow("i4order", "Swap order", AutoI4.SWAP_ORDER, config.autoI4SwapOrder, i -> config.autoI4SwapOrder = i);
					indent(0f);
				}
				toggle("Leap when done", config.autoI4Leap, v -> config.autoI4Leap = v);
				if (config.autoI4Leap) {
					indent(8f);
					toggle("Leap to melody", config.autoI4LeapMelody, v -> config.autoI4LeapMelody = v);
					choiceRow("i4leapclass", "Leap priority", AutoI4.LEAP_LABELS, config.autoI4LeapClass, i -> config.autoI4LeapClass = i);
					indent(0f);
				}
				toggle("Highlight blocks", config.autoI4Highlight, v -> config.autoI4Highlight = v);
				if (config.autoI4Highlight) {
					indent(8f);
					colorChoice(config.autoI4Accent, v -> config.autoI4Accent = v, config.autoI4Rgb, PickerTarget.AUTO_I4);
					indent(0f);
				}
				toggle("Chat messages", config.autoI4Chat, v -> config.autoI4Chat = v);
				toggle("Time in party chat", config.autoI4Party, v -> config.autoI4Party = v);
			}
			case ALIGN_BOT -> {
				slider("Delay", config.alignTriggerbotDelay + "ms", config.alignTriggerbotDelay, 10, 400, 5, v -> config.alignTriggerbotDelay = v);
				toggle("Random spread", config.alignTriggerbotRandom, v -> config.alignTriggerbotRandom = v);
			}
			case SECRET_HITBOXES -> {
				if (!Edition.LEGIT) {
					dropdown("hitboxmode", "Outline", SecretHitboxes.MODES, config.secretHitboxMode, i -> config.secretHitboxMode = i);
					toggle("Dungeons only", config.secretHitboxesDungeonsOnly, v -> config.secretHitboxesDungeonsOnly = v);
					toggle("Levers", config.secretHitboxLever, v -> config.secretHitboxLever = v);
					if (config.secretHitboxLever) {
						indent(8f);
						slider("Size", Math.round(config.secretHitboxLeverSize * 16f) + "/16", (config.secretHitboxLeverSize - 0.5f) / 0.5f, v -> config.secretHitboxLeverSize = Math.round((0.5f + v * 0.5f) * 16f) / 16f);
						indent(0f);
					}
					toggle("Buttons", config.secretHitboxButton, v -> config.secretHitboxButton = v);
					if (config.secretHitboxButton) {
						indent(8f);
						slider("Size", Math.round(config.secretHitboxButtonSize * 16f) + "/16", (config.secretHitboxButtonSize - 0.375f) / 0.625f, v -> config.secretHitboxButtonSize = Math.round((0.375f + v * 0.625f) * 16f) / 16f);
						indent(0f);
					}
					toggle("Essence and key skulls", config.secretHitboxSkull, v -> config.secretHitboxSkull = v);
					toggle("Mushrooms", config.secretHitboxMushroom, v -> config.secretHitboxMushroom = v);
				}
			}
			case ETHERWARP_AIM -> {
				if (!Edition.LEGIT) {
					screenAction("Open settings", EtherwarpAimScreen::new);
				}
			}
			case AUTO_RAG -> {
				if (!Edition.LEGIT) {
					dropdown("ragmode", "Swap with", AutoRag.MODES, config.autoRagMode, i -> config.autoRagMode = i);
					if (config.autoRagMode == 1) {
						dropdown("ragloadout", "Loadout", AutoRag.LOADOUTS, config.autoRagLoadout, i -> config.autoRagLoadout = i);
					} else {
						dropdown("ragwardrobe", "Wardrobe set", AutoRag.WARDROBE_SETS, config.autoRagWardrobe, i -> config.autoRagWardrobe = i);
					}
				}
			}
			case AUTO_REND -> {
				if (!Edition.LEGIT) {
					slider("Rend after the throw", config.kuudraAutoRendTicks + " ticks", config.kuudraAutoRendTicks, 15, 30, 1, v -> config.kuudraAutoRendTicks = v);
					dropdown("rendsword", "Sword right click", AutoRend.SWORDS, config.kuudraAutoRendSword, i -> config.kuudraAutoRendSword = i);
					dropdown("rendloadout", "Loadout", AutoRag.LOADOUTS, config.kuudraAutoRendLoadout, i -> config.kuudraAutoRendLoadout = i);
				}
			}
			case AUTO_CRIT -> {
				if (!Edition.LEGIT) {
					toggle("No tick delays", config.autoCritNoDelay, v -> config.autoCritNoDelay = v);
					toggle("Debug: work anywhere", config.autoCritAnywhere, v -> config.autoCritAnywhere = v);
					dropdown("critmode", "Swap with", AutoRag.MODES, config.autoCritMode, i -> config.autoCritMode = i);
					if (config.autoCritMode == 1) {
						dropdown("critloadout", "Loadout", AutoRag.LOADOUTS, config.autoCritLoadout, i -> config.autoCritLoadout = i);
					} else {
						dropdown("critwardrobe", "Monster Hunter set", AutoRag.WARDROBE_SETS, config.autoCritWardrobe, i -> config.autoCritWardrobe = i);
					}
				}
			}
			case THEMED_GUIS -> {
				toggle("Theme colour tooltip border", config.themedTooltipBorder, v -> config.themedTooltipBorder = v);
				choiceRow("tooltipstyle", "Tooltip style", TooltipFrames.LABELS, config.tooltipStyle, i -> config.tooltipStyle = i);
				choiceRow("tooltipfrom", "Style from rarity", TooltipStyle.FROM_LABELS, config.tooltipStyleMin, i -> config.tooltipStyleMin = i);
				toggle("Animated style", config.tooltipStyleAnimated, v -> config.tooltipStyleAnimated = v);
				toggle("Line under the name", config.tooltipStyleLine, v -> config.tooltipStyleLine = v);
				toggle("Centred name", config.tooltipStyleCentered, v -> config.tooltipStyleCentered = v);
			}
			case THEMED_BOSS_BAR -> toggle("Use the boss's colour", config.themedBossBarBossColor, v -> config.themedBossBarBossColor = v);
			case LOWEST_BIN -> bindRow("Past sales key", 35);
			case TALISMAN_GUIDE -> toggle("Max tiers only", config.talismanGuideMaxTiers, v -> config.talismanGuideMaxTiers = v);
			case CONTAINER_VALUE -> {
				toggle("My inventory too", config.containerValueInventory, v -> config.containerValueInventory = v);
				toggle("Outline hovered item", config.containerValueOutline, v -> config.containerValueOutline = v);
				toggle("Leave out soulbound", config.containerValueNoSoulbound, v -> config.containerValueNoSoulbound = v);
				toggle("Leave out cosmetics", config.containerValueNoCosmetics, v -> config.containerValueNoCosmetics = v);
				dropdown("containervalue", "Value upgrades at", ContainerValue.MODES, config.containerValueMode, i -> config.containerValueMode = i);
			}
			case STORAGE_OVERLAY -> {
				toggle("Big open page", config.storageOverlayBigPage, v -> config.storageOverlayBigPage = v);
				toggle("Storage menu slots", config.storageOverlaySlots, v -> config.storageOverlaySlots = v);
				stepSlider("Columns", String.valueOf(config.storageOverlayColumns), config.storageOverlayColumns, 1, 6, 1, v -> config.storageOverlayColumns = v);
			}
			case AUTO_LEAP -> drawLeapPanel(true);
			case FAST_LEAP -> drawLeapPanel(false);
			case PARTY_STATS -> {
				screenRow("Choose stats and pets", PartyStatsScreen::new);
				stepSlider("Card stays", config.partyStatsSeconds + " s", config.partyStatsSeconds, 3, 30, 1, v -> config.partyStatsSeconds = v);
			}
			case CROSSHAIR -> {
				screenRow("Draw crosshair", CrosshairScreen::new);
				stepSlider("Size", config.crosshairScale + "x", config.crosshairScale, 1, Crosshair.MAX_SCALE, 1, v -> config.crosshairScale = v);
				slider("Opacity", percent(config.crosshairOpacity), (config.crosshairOpacity - 0.05f) / 0.95f, v -> config.crosshairOpacity = Math.round(5f + v * 95f) / 100f);
				stepSlider("Outline", config.crosshairOutline == 0 ? "Off" : config.crosshairOutline + " px", config.crosshairOutline, 0, Crosshair.MAX_OUTLINE, 1, v -> config.crosshairOutline = v);
				toggle("Invert what's behind it", config.crosshairInvert, v -> config.crosshairInvert = v);
			}



			case HUD_GLOW -> {
				boolean two = config.hudGlowMode == HudGlow.TWO;
				dropdown("hudglow", "Colour", HudGlow.COLORS, config.hudGlowMode, i -> config.hudGlowMode = i);
				if (config.hudGlowMode != 0) {
					argbColor(two ? "First colour" : "Glow colour", "hudGlowColor");
				}
				if (two) {
					argbColor("Second colour", "hudGlowColor2");
				}
				toggle("Player HUD in its own colours", config.hudGlowStats, v -> config.hudGlowStats = v);
				stepSlider("Size", config.hudGlowSize + " px", config.hudGlowSize, HudGlow.MIN_SIZE, HudGlow.MAX_SIZE, 1, v -> config.hudGlowSize = v);
				slider("Strength", percent(config.hudGlowStrength), (config.hudGlowStrength - 0.05f) / 0.95f, v -> config.hudGlowStrength = Math.round(5f + v * 95f) / 100f);
				toggle("Breathing", config.hudGlowBreathe, v -> config.hudGlowBreathe = v);
				if (config.hudGlowBreathe || two) {
					slider("Speed", format("%.2fx", config.hudGlowSpeed), (config.hudGlowSpeed - 0.25f) / 2.75f, v -> config.hudGlowSpeed = Math.round((0.25f + v * 2.75f) * 20f) / 20f);
				}
			}
			case PLAYER_HUD -> {
				toggle("Icons", config.playerHudIcons, v -> config.playerHudIcons = v);
				toggle("Bar below", config.playerHudBar, v -> config.playerHudBar = v);
				toggle("Show maximum", config.playerHudMax, v -> config.playerHudMax = v);
				toggle("Pulse at low health", config.playerHudPulse, v -> config.playerHudPulse = v);
				pickGroup("playerstats", "Stats", PlayerHud.LABELS,
					i -> (config.playerHudStats & 1 << i) != 0, i -> config.playerHudStats ^= 1 << i);
				for (PlayerHud.Stat stat : PlayerHud.Stat.values()) {
					if (stat.on()) {
						argbColor(stat.label + " colour", stat.color);
						if (stat == PlayerHud.Stat.HEALTH) {
							argbColor("Colour above max health", "playerHudOverhealColor");
						}
					}
				}
				if (config.playerHudBar) {
					argbColor("Lost part of the bar", "playerHudLostColor");
				}
				pickGroup("playerhide", "Hide", PlayerHud.HIDE,
					i -> (config.playerHudHide & 1 << i) != 0, i -> config.playerHudHide ^= 1 << i);
			}
			case SCOREBOARD -> {
				dropdown("scoreboardstyle", "Style", ScoreboardStrip.STYLES, config.scoreboardStyle, i -> config.scoreboardStyle = i);
				if (config.scoreboardStyle == 1) {
					dropdown("scoreboardteam", "Dungeon team", ScoreboardStrip.TEAM, config.scoreboardStripTeam, i -> config.scoreboardStripTeam = i);
					toggle("Progress line", config.scoreboardStripProgress, v -> config.scoreboardStripProgress = v);
				}
				toggle("Hide lobby ID", config.hideLobbyId, v -> config.hideLobbyId = v);
				if (config.scoreboardStyle == 0) {
					pickGroup("scoreboardhide", "Hide", ScoreboardHide.LABELS, i -> (config.scoreboardHide & 1 << i) != 0, i -> config.scoreboardHide ^= 1 << i);
				}
			}
			case TERM_HIGHLIGHT -> {
				dropdown("termhighlight", "Style", TerminalHighlight.STYLES, config.terminalHighlightStyle, i -> config.terminalHighlightStyle = i);
				toggle("Numbers", config.terminalHighlightNumbers, v -> config.terminalHighlightNumbers = v);
				toggle("Shadow labels", config.terminalHighlightTags, v -> config.terminalHighlightTags = v);
				slider("Tag size", config.terminalLabelScale + "%", config.terminalLabelScale, 50, 200, 5, v -> config.terminalLabelScale = v);
				colorRow("Color", config.terminalHighlightRgb, PickerTarget.TERM_HIGHLIGHT);
			}
			case M4_ALL -> {
				for (ClickGui.Part part : m4Parts()) {
					boolean on = part.on().getAsBoolean();
					toggle(part.label(), on, part.set());
					if (on && part.feature() != null) {
						// Each part keeps its own scope: several have a "Decimals" or "Style" row.
						partSettings(part.feature(), part.feature().name());
					}
				}
			}
			case M4_BEAR -> {
				toggle("Splits", m4.bearSplits, v -> m4.bearSplits = v);
				toggle("Experimental timer", m4.bearExperimental, v -> m4.bearExperimental = v);
				toggle("Show prediction", m4.bearExperimentalRender, v -> m4.bearExperimentalRender = v);
				toggle("Smooth line", m4.bearSmoothLine, v -> m4.bearSmoothLine = v);
				toggle("Timer in ticks", m4.bearShowTicks, v -> m4.bearShowTicks = v);
				slider("Decimals", m4.bearDecimals + "", m4.bearDecimals, 1, 2, 1, v -> m4.bearDecimals = v);
			}
			case M4_HIGHLIGHT -> {
				cycle("Style", () -> option(M4Config.STYLES, m4.highlightStyle), () -> m4.highlightStyle = nextOption(M4Config.STYLES, m4.highlightStyle));
				toggle("Hide name tags", m4.highlightHideNametags, v -> m4.highlightHideNametags = v);
				toggle("Hide highlighted mobs", m4.highlightHideMobs, v -> m4.highlightHideMobs = v);
				toggle("Thorn", m4.highlightThorn, v -> m4.highlightThorn = v);
				toggle("Thorn damage flash", m4.highlightThornFlash, v -> m4.highlightThornFlash = v);
				slider("Flash ticks", m4.highlightFlashTicks + "", m4.highlightFlashTicks, 1, 80, 1, v -> m4.highlightFlashTicks = v);
				toggle("Spirit Bear", m4.highlightBear, v -> m4.highlightBear = v);
				toggle("Bear only on mage", m4.highlightBearOnlyMage, v -> m4.highlightBearOnlyMage = v);
				toggle("No bear interpolation", m4.highlightBearNoInterpolation, v -> m4.highlightBearNoInterpolation = v);
				toggle("Wolves", m4.highlightWolves, v -> m4.highlightWolves = v);
				toggle("Bats", m4.highlightBats, v -> m4.highlightBats = v);
				toggle("Sheep", m4.highlightSheep, v -> m4.highlightSheep = v);
				toggle("Cows", m4.highlightCows, v -> m4.highlightCows = v);
				toggle("Chickens", m4.highlightChickens, v -> m4.highlightChickens = v);
				toggle("Rabbits", m4.highlightRabbits, v -> m4.highlightRabbits = v);
			}
			case M4_WAYPOINTS -> {
				cycle("Style", () -> option(M4Config.STYLES, m4.waypointStyle), () -> m4.waypointStyle = nextOption(M4Config.STYLES, m4.waypointStyle));
				if (!Edition.LEGIT) {
					toggle("Depth", m4.waypointDepth, v -> m4.waypointDepth = v);
				}
				toggle("Show on cgm4", m4.waypointsOnCgm4, v -> m4.waypointsOnCgm4 = v);
				toggle("Show on M4Miku", m4.waypointsOnM4Miku, v -> m4.waypointsOnM4Miku = v);
				toggle("Bear spawn", m4.bearSpawnWaypoint, v -> m4.bearSpawnWaypoint = v);
				toggle("Bear spawn only on mage", m4.bearSpawnOnlyMage, v -> m4.bearSpawnOnlyMage = v);
				toggle("Only while spawning", m4.bearSpawnOnlyWhenSpawning, v -> m4.bearSpawnOnlyWhenSpawning = v);
				toggle("Bear spawn colours", m4.bearSpawnColors, v -> m4.bearSpawnColors = v);
				toggle("Bow pickup", m4.bowPickupWaypoint, v -> m4.bowPickupWaypoint = v);
				toggle("Bow only on tank", m4.bowPickupOnlyTank, v -> m4.bowPickupOnlyTank = v);
			}
			case M4_STUN -> {
				toggle("HUD", m4.stunHud, v -> m4.stunHud = v);
				toggle("Only on healer", m4.stunOnlyHealer, v -> m4.stunOnlyHealer = v);
				toggle("Stun helper", m4.stunHelper, v -> m4.stunHelper = v);
				slider("Decimals", m4.stunDecimals + "", m4.stunDecimals, 1, 2, 1, v -> m4.stunDecimals = v);
				slider("Second stun offset", m4.stunSecondOffset + "", m4.stunSecondOffset, 0, 10, 1, v -> m4.stunSecondOffset = v);
			}
			case M4_OVERKILL -> {
				toggle("Hide zero", m4.overkillHideZero, v -> m4.overkillHideZero = v);
				toggle("Prefixes", m4.overkillPrefixes, v -> m4.overkillPrefixes = v);
				toggle("Compact", m4.overkillCompact, v -> m4.overkillCompact = v);
			}
			case M4_TITLES -> {
				toggle("Hide Hypixel titles", m4.titlesHideDefault, v -> m4.titlesHideDefault = v);
				slider("Duration", m4.titleDurationTicks + " ticks", m4.titleDurationTicks, 1, 200, 1, v -> m4.titleDurationTicks = v);
				toggle("Bow missed", m4.titleMiss, v -> m4.titleMiss = v);
				toggle("Bow picked up", m4.titlePickup, v -> m4.titlePickup = v);
				toggle("Bow picked up (tank)", m4.titleTankPickup, v -> m4.titleTankPickup = v);
				toggle("Shoot the bow", m4.titleDisintegrate, v -> m4.titleDisintegrate = v);
				toggle("Stop killing", m4.titleBearTimer, v -> m4.titleBearTimer = v);
				toggle("Bear spawned", m4.titleBearSpawned, v -> m4.titleBearSpawned = v);
				toggle("Resume killing", m4.titleBearKilled, v -> m4.titleBearKilled = v);
			}
			case M4_MOBS -> {
				toggle("Total", m4.mobTotal, v -> m4.mobTotal = v);
				toggle("Cows", m4.mobCows, v -> m4.mobCows = v);
				toggle("Sheep", m4.mobSheep, v -> m4.mobSheep = v);
				toggle("Chickens", m4.mobChickens, v -> m4.mobChickens = v);
				toggle("Bats", m4.mobBats, v -> m4.mobBats = v);
				toggle("Wolves", m4.mobWolves, v -> m4.mobWolves = v);
				toggle("Rabbits", m4.mobRabbits, v -> m4.mobRabbits = v);
				toggle("Under Thorn", m4.mobUnderThorn, v -> m4.mobUnderThorn = v);
				toggle("Rabbits in mid", m4.mobRabbitsInMid, v -> m4.mobRabbitsInMid = v);
				toggle("Prefixes", m4.mobPrefixes, v -> m4.mobPrefixes = v);
				toggle("Compact", m4.mobCompact, v -> m4.mobCompact = v);
			}
			case M4_DECOY -> {
				toggle("Best decoy spot", m4.decoyBestSpot, v -> m4.decoyBestSpot = v);
				toggle("Hide after bear 1", m4.decoyHideAfterB1, v -> m4.decoyHideAfterB1 = v);
				toggle("Cave spot", m4.decoyCave, v -> m4.decoyCave = v);
				cycle("Style", () -> option(M4Config.STYLES, m4.decoyStyle), () -> m4.decoyStyle = nextOption(M4Config.STYLES, m4.decoyStyle));
				if (!Edition.LEGIT) {
					toggle("Depth", m4.decoyDepth, v -> m4.decoyDepth = v);
				}
				toggle("Only on berserk", m4.decoyOnlyBers, v -> m4.decoyOnlyBers = v);
			}
			case M4_TAC -> {
				toggle("Timer HUD", m4.tacTimer, v -> m4.tacTimer = v);
				toggle("Timer outside M4", m4.tacOutsideM4, v -> m4.tacOutsideM4 = v);
				toggle("Print tac time", m4.tacPrint, v -> m4.tacPrint = v);
				toggle("Print only on tank", m4.tacPrintOnlyTank, v -> m4.tacPrintOnlyTank = v);
				toggle("Print to party chat", m4.tacPrintParty, v -> m4.tacPrintParty = v);
			}
			case M4_HIDE -> {
				toggle("Crowd", m4.hideCrowd, v -> m4.hideCrowd = v);
				toggle("Thorn", m4.hideThorn, v -> m4.hideThorn = v);
				toggle("Sheep explosion", m4.hideSheepExplosion, v -> m4.hideSheepExplosion = v);
				toggle("Chicken mines", m4.hideChickenMines, v -> m4.hideChickenMines = v);
				toggle("Chicken lightning", m4.hideChickenLightning, v -> m4.hideChickenLightning = v);
				toggle("Bear spawn", m4.hideBearSpawn, v -> m4.hideBearSpawn = v);
				toggle("Bow drop", m4.hideBowDrop, v -> m4.hideBowDrop = v);
				toggle("Bow pickup", m4.hideBowPickup, v -> m4.hideBowPickup = v);
				toggle("Bow shot", m4.hideBowShot, v -> m4.hideBowShot = v);
			}
			case M4_STATS -> {
				toggle("Stats menu", m4.extraStatsMenu, v -> m4.extraStatsMenu = v);
				toggle("Run time", m4.extraStatsRunTime, v -> m4.extraStatsRunTime = v);
				toggle("Last bear breakdown", m4.extraStatsLastBear, v -> m4.extraStatsLastBear = v);
			}
			case M4_SOUNDS -> {
				toggle("Animals", m4.muteAnimals, v -> m4.muteAnimals = v);
				toggle("Thorn", m4.muteThorn, v -> m4.muteThorn = v);
				toggle("Misc sounds", m4.muteMisc, v -> m4.muteMisc = v);
			}
			case M4_OPTIMIZER -> {
				toggle("Hide particles", m4.hideParticles, v -> m4.hideParticles = v);
				toggle("Keep healer circle", m4.keepHealerCircle, v -> m4.keepHealerCircle = v);
				toggle("Keep mage beam", m4.keepMageBeam, v -> m4.keepMageBeam = v);
				cycle("NPCs", () -> option(NPC_VISIBILITY, m4.npcVisibility), () -> m4.npcVisibility = nextOption(NPC_VISIBILITY, m4.npcVisibility));
				cycle("NPC highlight", () -> option(NPC_HIGHLIGHT, m4.npcHighlight), () -> m4.npcHighlight = nextOption(NPC_HIGHLIGHT, m4.npcHighlight));
				cycle("NPC style", () -> option(M4Config.STYLES, m4.npcStyle), () -> m4.npcStyle = nextOption(M4Config.STYLES, m4.npcStyle));
				toggle("Hide invisible armor stands", m4.hideInvisArmorStands, v -> m4.hideInvisArmorStands = v);
			}
			case M4_TRAJ -> {
				cycle("Style", () -> option(M4Config.STYLES, m4.trajectoryStyle), () -> m4.trajectoryStyle = nextOption(M4Config.STYLES, m4.trajectoryStyle));
				toggle("Cows", m4.trajectoryCows, v -> m4.trajectoryCows = v);
				toggle("Sheep", m4.trajectorySheep, v -> m4.trajectorySheep = v);
				toggle("Chickens", m4.trajectoryChickens, v -> m4.trajectoryChickens = v);
			}
			case M4_RABBITS -> {
				toggle("Rabbits in hutch", m4.rabbitsInHutch, v -> m4.rabbitsInHutch = v);
				toggle("Hide empty hutch", m4.rabbitsHideEmptyHutch, v -> m4.rabbitsHideEmptyHutch = v);
				toggle("Countdown HUD", m4.rabbitCountdown, v -> m4.rabbitCountdown = v);
				slider("Decimals", m4.rabbitDecimals + "", m4.rabbitDecimals, 1, 2, 1, v -> m4.rabbitDecimals = v);
				toggle("Show from boss start", m4.rabbitFromStart, v -> m4.rabbitFromStart = v);
				toggle("Show after bear 1", m4.rabbitAfterB1, v -> m4.rabbitAfterB1 = v);
				slider("Seconds before", m4.rabbitSecondsBefore + "s", m4.rabbitSecondsBefore, 2, 7, 1, v -> m4.rabbitSecondsBefore = v);
				toggle("Hide zero", m4.rabbitHideZero, v -> m4.rabbitHideZero = v);
				toggle("Ground mobs", m4.rabbitGroundMobs, v -> m4.rabbitGroundMobs = v);
				toggle("Bats", m4.rabbitBats, v -> m4.rabbitBats = v);
			}
			case SMOOTH_HOTBAR -> slider("Speed", Integer.toString(config.smoothHotbarSpeed), config.smoothHotbarSpeed, 4, 40, 1, v -> config.smoothHotbarSpeed = v);
			case AUTO_HOTBAR -> {
				if (!Edition.LEGIT) {
					screenAction("Edit triggers", AutoHotbarScreen::new);
					slider("Base delay", config.autoHotbarDelay + "ms", config.autoHotbarDelay, 0, 500, 5, v -> config.autoHotbarDelay = v);
					slider("Random delay", config.autoHotbarJitter + "ms", config.autoHotbarJitter, 0, 100, 1, v -> config.autoHotbarJitter = v);
					slider("Stop delay", config.autoHotbarStopDelay + "ms", config.autoHotbarStopDelay, 0, 500, 5, v -> config.autoHotbarStopDelay = v);
					toggle("Swap without inventory", config.autoHotbarNoInventory, v -> config.autoHotbarNoInventory = v);
					toggle("Open inventory automatically", config.autoHotbarAutoInventory, v -> config.autoHotbarAutoInventory = v);
					toggle("Close inventory when done", config.autoHotbarAutoClose, v -> config.autoHotbarAutoClose = v);
					toggle("HUD info", config.autoHotbarHud, v -> config.autoHotbarHud = v);
				}
			}
			case AUTO_LOADOUT -> {
				if (!Edition.LEGIT) {
					screenAction("Edit triggers", AutoLoadoutScreen::new);
					slider("Base delay", config.autoLoadoutDelay + "ms", config.autoLoadoutDelay, 0, 500, 5, v -> config.autoLoadoutDelay = v);
					slider("Random delay", config.autoLoadoutJitter + "ms", config.autoLoadoutJitter, 0, 300, 5, v -> config.autoLoadoutJitter = v);
				}
			}
			case AUTO_PET -> {
				if (!Edition.LEGIT) {
					screenAction("Edit triggers", AutoPetScreen::new);
					slider("Base delay", config.autoPetDelay + "ms", config.autoPetDelay, 0, 500, 5, v -> config.autoPetDelay = v);
					slider("Random delay", config.autoPetJitter + "ms", config.autoPetJitter, 0, 300, 5, v -> config.autoPetJitter = v);
				}
			}
			case RUN_SPLITS -> {
				// Blade Addons' brackets: tick time, or the lag (real minus tick time), or nothing.
				cycle("Brackets",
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
				toggle("Background", config.runSplitsPanel, v -> config.runSplitsPanel = v);
				toggle("Estimated", config.runSplitsEstimated, v -> config.runSplitsEstimated = v);
				clickAction("Reset personal bests", RunSplits::clearBests);
			}
			case F7_TITLES -> {
				toggle("Crystals", config.f7CrystalTitles, v -> config.f7CrystalTitles = v);
				toggle("Wither phases", config.f7WitherTitles, v -> config.f7WitherTitles = v);
				toggle("Lightning timer", config.f7LightningTimer, v -> config.f7LightningTimer = v);
				toggle("Terminal progress", config.f7TerminalTitles, v -> config.f7TerminalTitles = v);
				toggle("Leaped", config.f7LeapCounter, v -> config.f7LeapCounter = v);
				toggle("No backgrounds", config.f7NoBackgrounds, v -> config.f7NoBackgrounds = v);
			}
			case DUNGEON_MAP -> {
				String[] info = {"Checkmarks", "Secrets", "Room names", "Names + secrets", "Secrets + puzzles"};
				String[] names = {"Off", "Holding leap", "Always"};
				if (!Edition.LEGIT) {
					toggle("Streamproof", config.dungeonMapStreamproof, v -> config.dungeonMapStreamproof = v);
					toggle("Show unopened rooms", config.dungeonMapCheater, v -> config.dungeonMapCheater = v);
					if (config.dungeonMapCheater) {
						slider("Undiscovered tint", config.dungeonMapUndiscoveredTint + "%", config.dungeonMapUndiscoveredTint, 0, 100, 1, v -> config.dungeonMapUndiscoveredTint = v);
					}
				}
				toggle("Info under the map", config.dungeonMapInfo, v -> config.dungeonMapInfo = v);
				if (config.dungeonMapInfo) {
					// What "secrets left for 300 score" counts as done already.
					String[] assume = DungeonScore.ASSUME;
					for (int i = 0; i < assume.length; i++) {
						int bit = 1 << i;
						toggle("300 score: count " + assume[i].toLowerCase(Locale.ROOT) + " as done",
							(config.dungeonMapAssume & bit) != 0, v -> config.dungeonMapAssume ^= bit);
					}
				}
				toggle("Hide in boss", config.dungeonMapHideInBoss, v -> config.dungeonMapHideInBoss = v);
				cycle("Checkmark style", () -> option(info, config.dungeonMapRoomInfo), () -> config.dungeonMapRoomInfo = nextOption(info, config.dungeonMapRoomInfo));
				toggle("Center checkmark/text", config.dungeonMapCenterText, v -> config.dungeonMapCenterText = v);
				if (config.dungeonMapRoomInfo >= 2) {
					toggle("Limit room name size", config.dungeonMapLimitNames, v -> config.dungeonMapLimitNames = v);
				}
				toggle("Hide blood room text", config.dungeonMapHideBloodText, v -> config.dungeonMapHideBloodText = v);
				toggle("Hide unknown room checkmark", config.dungeonMapHideQuestion, v -> config.dungeonMapHideQuestion = v);
				toggle("Predict unopened 1x1s", config.dungeonMapPredict, v -> config.dungeonMapPredict = v);
				slider("Text scale", config.dungeonMapTextScale + "%", config.dungeonMapTextScale, 40, 150, 10, v -> config.dungeonMapTextScale = v);
				slider("Checkmark scale", config.dungeonMapCheckmarkScale + "%", config.dungeonMapCheckmarkScale, 30, 150, 10, v -> config.dungeonMapCheckmarkScale = v);
				slider("Door width", String.valueOf(config.dungeonMapDoorWidth), config.dungeonMapDoorWidth, 6, 10, 1, v -> config.dungeonMapDoorWidth = v);
				String[] styles = {"Stray", "NoammAddons"};
				cycle("Style", () -> option(styles, config.dungeonMapStyle), () -> config.dungeonMapStyle = nextOption(styles, config.dungeonMapStyle));
				if (config.dungeonMapStyle == 1) {
					slider("Border thickness", String.valueOf(config.dungeonMapBorderWidth), config.dungeonMapBorderWidth, 0, 5, 1, v -> config.dungeonMapBorderWidth = v);
					argbColor("Background", "dungeonMapBackground");
					argbColor("Border", "dungeonMapBorderColor");
				}
				cycle("Player names", () -> option(names, config.dungeonMapPlayerNames), () -> config.dungeonMapPlayerNames = nextOption(names, config.dungeonMapPlayerNames));
				slider("Head scale", config.dungeonMapHeadScale + "%", config.dungeonMapHeadScale, 30, 150, 10, v -> config.dungeonMapHeadScale = v);
				slider("Name scale", config.dungeonMapNameScale + "%", config.dungeonMapNameScale, 30, 150, 10, v -> config.dungeonMapNameScale = v);
				toggle("Animate heads", config.dungeonMapAnimateHeads, v -> config.dungeonMapAnimateHeads = v);
				toggle("Class head borders", config.dungeonMapClassBorders, v -> config.dungeonMapClassBorders = v);
				if (!config.dungeonMapClassBorders) {
					argbColor("Head border", "dungeonMapHeadBorder");
				}
				toggle("Class name colours", config.dungeonMapClassNames, v -> config.dungeonMapClassNames = v);
				toggle("Arrow for yourself", config.dungeonMapSelfArrow, v -> config.dungeonMapSelfArrow = v);
				if (config.dungeonMapSelfArrow) {
					argbColor("Arrow colour", "dungeonMapArrowColor");
				}
				String[][] colors = {
					{"Unopened room", "dungeonMapColorUnopened"}, {"Blood room", "dungeonMapColorBlood"}, {"Fairy room", "dungeonMapColorFairy"},
					{"Rare room", "dungeonMapColorRare"}, {"Miniboss room", "dungeonMapColorMiniboss"}, {"Puzzle room", "dungeonMapColorPuzzle"},
					{"Trap room", "dungeonMapColorTrap"}, {"Normal room", "dungeonMapColorRoom"}, {"Entrance room", "dungeonMapColorEntrance"},
					{"Unopened door", "dungeonMapColorUnopenedDoor"}, {"Blood door", "dungeonMapColorBloodDoor"}, {"Wither door", "dungeonMapColorWitherDoor"},
					{"Opened wither door", "dungeonMapColorOpenWitherDoor"}, {"Normal door", "dungeonMapColorRoomDoor"}, {"Entrance door", "dungeonMapColorEntranceDoor"}
				};
				for (String[] color : colors) {
					argbColor(color[0], color[1]);
				}
			}
			case TERMINALS -> {
				slider("Scale", config.terminalScale + "%", config.terminalScale, 50, 200, 5, v -> config.terminalScale = v);
				slider("Slot gap", String.format(Locale.ROOT, "%.1fpx", config.terminalGap), config.terminalGap / 8f, v -> config.terminalGap = Math.round(v * 16f) / 2f);
				slider("Padding", String.format(Locale.ROOT, "%.1fpx", config.terminalPadding), config.terminalPadding / 12f, v -> config.terminalPadding = Math.round(v * 24f) / 2f);
				slider("First click delay", config.terminalFirstClickDelay + " ticks", config.terminalFirstClickDelay, 0, 8, 1, v -> config.terminalFirstClickDelay = v);
				toggle("Glow", config.terminalGlow, v -> config.terminalGlow = v);
				toggle("Click sound", config.terminalClickSound, v -> config.terminalClickSound = v);
				toggle("Hide title", config.terminalHideTitle, v -> config.terminalHideTitle = v);
				toggle("Numbers: show numbers", config.terminalShowNumbers, v -> config.terminalShowNumbers = v);
				terminalColor("Solution", "solution");
				terminalColor("Numbers: 1st", "first");
				terminalColor("Numbers: 2nd", "second");
				terminalColor("Numbers: 3rd", "third");
				terminalColor("Rubix: +", "plus");
				terminalColor("Rubix: -", "minus");
				terminalColor("Melody: column", "column");
				terminalColor("Melody: marker", "marker");
				terminalColor("Melody: button", "button");
			}
			case AUTO_DNA -> {
				if (!Edition.LEGIT) {
					slider("Click delay", config.autoDnaClickDelay + "ms", config.autoDnaClickDelay, 100, 1000, 10, v -> config.autoDnaClickDelay = v);
					slider("Delay variety", config.autoDnaDelayVariety + "ms", config.autoDnaDelayVariety, 0, 1000, 10, v -> config.autoDnaDelayVariety = v);
					toggle("Allow end columns", config.autoDnaAllowEnds, v -> config.autoDnaAllowEnds = v);
					toggle("Block close", config.autoDnaBlockClose, v -> config.autoDnaBlockClose = v);
					toggle("Middle click", config.autoDnaMiddleClick, v -> config.autoDnaMiddleClick = v);
				}
			}
			case AUTO_EXCAVATOR -> {
				if (!Edition.LEGIT) {
					slider("Click delay", config.autoExcavatorDelay + "ms", config.autoExcavatorDelay, 100, 1000, 10, v -> config.autoExcavatorDelay = v);
					slider("Delay variety", config.autoExcavatorVariety + "ms", config.autoExcavatorVariety, 0, 1000, 10, v -> config.autoExcavatorVariety = v);
					toggle("Go for fossils", config.autoExcavatorFossils, v -> config.autoExcavatorFossils = v);
					toggle("Dig for loot after", config.autoExcavatorLoot, v -> config.autoExcavatorLoot = v);
					toggle("Keep digging", config.autoExcavatorRepeat, v -> config.autoExcavatorRepeat = v);
					slider("Close delay", config.autoExcavatorReopen + "ms", config.autoExcavatorReopen, 300, 3000, 50, v -> config.autoExcavatorReopen = v);
				}
			}
			case MINESHAFT_PARTY -> {
				dropdown("shaftready", "Auto ready", new String[]{"Off", "With enough keys", "Always"}, Math.clamp(config.mineshaftReady, 0, 2), i -> config.mineshaftReady = i);
				if (config.mineshaftReady == 1) {
					slider("Tungsten Keys", String.valueOf(config.mineshaftKeysTungsten), config.mineshaftKeysTungsten, 0, 10, 1, v -> config.mineshaftKeysTungsten = v);
					slider("Umber Keys", String.valueOf(config.mineshaftKeysUmber), config.mineshaftKeysUmber, 0, 10, 1, v -> config.mineshaftKeysUmber = v);
					slider("Skeleton Keys (Vanguard)", String.valueOf(config.mineshaftKeysSkeleton), config.mineshaftKeysSkeleton, 0, 10, 1, v -> config.mineshaftKeysSkeleton = v);
				}
			}

			case CORPSE_PROFIT -> {
				toggle("Chat message", config.corpseProfitChat, v -> config.corpseProfitChat = v);
				dropdown("corpseprice", "Loot price", CorpseProfit.PRICES, config.corpseProfitPrice == 1 ? 1 : 0, i -> {
					config.corpseProfitPrice = i;
					CorpseProfit.refresh();
				});
				toggle("HUD", config.corpseProfitHud, v -> config.corpseProfitHud = v);
				if (config.corpseProfitHud) {
					dropdown("corpsecount", "HUD counts", new String[]{"All time", "This session"}, config.corpseProfitSession ? 1 : 0, i -> {
						config.corpseProfitSession = i == 1;
						CorpseProfit.refresh();
					});
					slider("Item rows", String.valueOf(config.corpseProfitRows), config.corpseProfitRows, 0, 12, 1, v -> config.corpseProfitRows = v);
				}
				clickRow("Reset session", () -> CorpseProfit.reset(false));
				clickRow("Reset all time", () -> CorpseProfit.reset(true));
			}
			case CORPSE_ESP -> {
				toggle("Hide looted", config.corpseEspHideLooted, v -> config.corpseEspHideLooted = v);
				toggle("Through walls", config.corpseEspThroughWalls, v -> config.corpseEspThroughWalls = v);
			}


			case CRYSTAL -> {
				toggle("Find in chat", config.crystalHollowsFindChat, v -> config.crystalHollowsFindChat = v);
				toggle("Scan structures", config.crystalHollowsScan, v -> config.crystalHollowsScan = v);
				toggle("Entrance zones", config.crystalHollowsEntrances, v -> config.crystalHollowsEntrances = v);
				toggle("Through walls", config.crystalHollowsThroughWalls, v -> config.crystalHollowsThroughWalls = v);
				clickRow("Dump coords", CrystalHollows::dumpChat);
			}
			case INVENTORY -> {
				toggle("Minimal", config.inventoryHudMinimal, v -> config.inventoryHudMinimal = v);
				toggle("Blur", config.inventoryHudBlur, v -> config.inventoryHudBlur = v);
				toggle("Hotbar", config.inventoryHudHotbar, v -> config.inventoryHudHotbar = v);
				toggle("Armor", config.inventoryHudArmor, v -> config.inventoryHudArmor = v);
				toggle("Item count", config.inventoryHudCount, v -> config.inventoryHudCount = v);
			}
			case HEALTH -> {
				cycle("Style", visuals::healthStyleLabel, visuals::cycleHealthStyle);
				cycle("Side", visuals::healthSideLabel, visuals::cycleHealthSide);
				toggle("Through walls", visuals.healthThroughWalls, v -> visuals.healthThroughWalls = v);
				stepSlider("Range", visuals.healthRange + "m", visuals.healthRange, 16, 96, 1, v -> visuals.healthRange = v);
				rangeSlider("Width", format("%.1f", visuals.healthWidth), visuals.healthWidth, 1f, 6f, v -> visuals.healthWidth = v);
				colorRow("Full", visuals.healthFullRgb, PickerTarget.HEALTH_FULL);
				colorRow("Empty", visuals.healthEmptyRgb, PickerTarget.HEALTH_EMPTY);
			}

			case NAMETAGS -> {
				cycle("Style", visuals::nametagStyleLabel, visuals::cycleNametagStyle);
				toggle("Through walls", visuals.nametagThroughWalls, v -> visuals.nametagThroughWalls = v);
				toggle("Show distance", visuals.nametagDistance, v -> visuals.nametagDistance = v);
				rangeSlider("Size", percent(visuals.nametagScale), visuals.nametagScale, 0.50f, 2.00f, v -> visuals.nametagScale = v);
				rangeSlider("Opacity", percent(visuals.nametagOpacity), visuals.nametagOpacity, 0.15f, 1f, v -> visuals.nametagOpacity = v);
				stepSlider("Range", visuals.nametagRange + "m", visuals.nametagRange, 64, 256, 1, v -> visuals.nametagRange = v);
			}
			case LOADOUTS -> {
				if (!Edition.LEGIT) {
					toggle("Custom GUI", config.loadoutsMenuEnabled, v -> config.loadoutsMenuEnabled = v);
					cycle("Swap A", config::loadoutSwapSlotALabel, config::cycleLoadoutSwapSlotA);
					cycle("Swap B", config::loadoutSwapSlotBLabel, config::cycleLoadoutSwapSlotB);
					if (config.loadoutSwapTri) {
						cycle("Swap C", config::loadoutSwapSlotCLabel, config::cycleLoadoutSwapSlotC);
					}
					toggle("TriSwap", config.loadoutSwapTri, v -> config.loadoutSwapTri = v);
					toggle("Hide default menu", config.loadoutHideDefault, v -> config.loadoutHideDefault = v);
					drawSlotKeybinds(StrayConfig.LOADOUTS_PER_PAGE);
				}
			}
			case WARDROBE -> {
				if (!Edition.LEGIT) {
					toggle("Custom GUI", config.wardrobeMenuEnabled, v -> config.wardrobeMenuEnabled = v);
					drawSlotKeybinds(9);
				}
			}
			case NICK -> drawNickFields();
			case SHORTCUTS -> {
				screenRow("Edit shortcuts", CommandShortcutScreen::new);
				toggle("Pass arguments", config.commandShortcutsPassArgs, v -> config.commandShortcutsPassArgs = v);
			}
			case THEMED_CHAT -> {
				dropdown("chat-bar", "Typing bar", ChatChrome.BARS, config.chatBar, i -> config.chatBar = i);
				slider("Message slide time", config.chatSlideMs == 0 ? "Instant" : String.format(Locale.ROOT, "%.2fs", config.chatSlideMs / 1000f),
					config.chatSlideMs / 1000f, v -> config.chatSlideMs = Math.round(v * 20) * 50);
				toggle("Tint", config.chatTinted, v -> config.chatTinted = v);
				if (config.chatTinted) {
					argbColor("Tint colour", "chatTint");
				}
			}

			case CHAT_STACK -> {
				toggle("Only consecutive", config.chatStackConsecutive, v -> config.chatStackConsecutive = v);
				stepSlider("Stack time", config.chatStackSeconds + "s", config.chatStackSeconds, 1, 120, 1, v -> config.chatStackSeconds = v);
			}
			case CHEST_LOOT -> {
				toggle("Hide junk chests", config.compactChestHideJunk, v -> config.compactChestHideJunk = v);
				stepSlider("Below powder", format("%,d", config.compactChestMinPowder), config.compactChestMinPowder, 0, 10000, 100, v -> config.compactChestMinPowder = v);
			}
			case VISUAL_WORDS -> {
				screenRow("Edit words", VisualWordsScreen::new);
				toggle("Match case", config.visualWordsMatchCase, v -> config.visualWordsMatchCase = v);
				toggle("Whole words only", config.visualWordsWhole, v -> config.visualWordsWhole = v);
			}
			case CHAT_FILTER -> {
				screenRow("Edit filters", ChatFilterScreen::new);
				toggle("Ignore color codes", config.chatFilterIgnoreColors, v -> config.chatFilterIgnoreColors = v);
			}
			case COMMAND_KEYS -> {
				screenRow("Edit command keys", CommandKeysScreen::new);
				int keyCount = config.commandKeys == null ? 0 : config.commandKeys.size();
				hint(keyCount == 0 ? "No keys yet" : keyCount + (keyCount == 1 ? " key" : " keys") + " set · /stray keys");
			}
			case COSMETICS -> {
				screenRow("Open cosmetics", CosmeticsScreen::new);
				hint("Skin, cape, wings, chest · live for Stray users");
			}
			case SKIN -> {
				hint(CustomSkin.status());
				clickButton("Choose skin (PNG)", CustomSkin::pick);
				chipRow(new String[]{"Steve (wide)", "Alex (slim)"}, config.skinSlim ? 1 : 0, i -> config.skinSlim = i == 1);
				clickButton("Remove skin", CustomSkin::clear);
			}
		}
	}

	/** One mouse button of the auto clicker: its switch and speed side by side, its bind below. */
	private void clickerHand(String label, boolean enabled, Consumer<Boolean> setEnabled, float cps, Consumer<Float> setCps, int bindWhich) {
		float x = rowX;
		float y = rowY;
		float w = rowW;
		float split = Math.min(w * 0.46f, w - 72f);
		rowW = split;
		toggle(label, enabled, setEnabled);
		rowX = x + split + 4;
		rowY = y;
		rowW = Math.max(48f, w - split - 4);
		cpsSlider(cps, setCps);
		rowX = x;
		rowW = w;
		bindRow("Bind", bindWhich);
	}

	private void cpsSlider(float cps, Consumer<Float> set) {
		sliderTrack("CPS", format("%.1f", cps), (cps - 3.0f) / 12.0f);
		float x = trackX;
		float w = trackW;
		sliderHit(mx -> set.accept(Math.round(StrayConfig.clamp(3.0f + along(mx, x, w) * 12.0f, 3.0f, 15.0f) * 2f) / 2f));
	}

	private void drawSlotKeybinds(int count) {
		for (int i = 0; i < count; i++) {
			bindRow("Slot " + (i + 1), SLOT_BIND + i);
		}
	}

	private void bindRow(String label, int which) {
		boolean listening = bindListen == which;
		String value = "[ " + (listening ? "..." : OdinClicks.keyLabel(OdinClicks.parseKey(ClickGui.bindKey(which)))) + " ]";
		float chipW = GuiDraw.menuWidth(font, value) + 8;
		float chipH = 16f;
		float chipX = rowX + rowW - chipW;
		boolean hovered = hovered(chipX, rowY, chipW, ROW_H);
		float hot = anim("bind-" + which, hovered || listening ? 1f : 0f);
		if (hot > 0.02f) {
			GuiDraw.rounded(graphics, chipX, rowY + (ROW_H - chipH) * 0.5f, chipW, chipH, 4, Anim.fade(Theme.CARD_HOVER, hot));
		}
		rowLabel(label);
		GuiDraw.menu(graphics, font, value, chipX + 4, labelY(), Theme.ACCENT);
		clickHit(chipX, rowY, chipW, ROW_H, () -> bindListen = which);
		rowY += ROW_H;
	}

	/** "Use accent colour", and the colour picker under it when that is off. */
	private void colorChoice(boolean accent, Consumer<Boolean> setAccent, int rgb, PickerTarget target) {
		toggle("Use accent colour", accent, setAccent);
		if (!accent) {
			colorRow("Colour", rgb == 0 ? 0xFF6A3D : rgb, target);
		}
	}

	/** A player size, on 5 % steps. */
	private void sizeSlider(String label, float size, Consumer<Float> set) {
		float min = PlayerSize.MIN;
		float max = PlayerSize.MAX;
		sliderTrack(label, percent(size), (size - min) / (max - min));
		float x = trackX;
		float w = trackW;
		sliderHit(mx -> set.accept(Math.max(min, Math.min(max, Math.round((min + along(mx, x, w) * (max - min)) * 20f) / 20f))));
	}

	static int snapInt(float value, int min, int max, int step) {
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
			case 35 -> config.pastSalesKey = name;
			case 13 -> config.loadoutSwapKey = name;
			case 14 -> config.emptyVacuumKey = name;
			case 15 -> config.pestPlotKey = name;
			case 30 -> config.routeNextKey = name;
			case 31 -> config.routePrevKey = name;
			case 32 -> config.routeAddKey = name;
			case 33 -> config.dianaWarpKey = name;
			case 16 -> config.freecamKey = name;
			case 17 -> config.editorKey = name;
			default -> {
				if (bindListen >= SLOT_BIND) {
					config.setMenuSlotKey(bindListen - SLOT_BIND, name);
				}
			}
		}
		bindListen = 0;
		config.save();
		StrayClient.syncMenuBindEdges();
	}

	/** A row with the value on the right that steps to the next one when clicked. */
	void cycle(String label, Supplier<String> current, Runnable next) {
		String now = current.get();
		if (SignatureMenu.drawing()) {
			// Panels and Stray: never a value that steps on click; the choices open as a dropdown. They're
			// found once, the first time it opens, by stepping through them back to the start.
			String key = "pcyc/" + fieldScope + "/" + label;
			String[] options = cycleOptions.get(key);
			if (options == null && key.equals(dropdownOpen)) {
				options = probeOptions(current, next);
				if (options == null) {
					dropdownOpen = null;
				} else {
					cycleOptions.put(key, options);
				}
			}
			String[] shown = options != null ? options : new String[] {now};
			dropdown(key, label, shown, Math.max(0, Arrays.asList(shown).indexOf(now)), index -> {
				if (shown.length < 2) {
					return;
				}
				int from = Arrays.asList(shown).indexOf(current.get());
				int steps = Math.floorMod(index - Math.max(0, from), shown.length);
				for (int i = 0; i < steps; i++) {
					next.run();
				}
			});
			return;
		}
		if (hovered(rowX, rowY, rowW, ROW_H)) {
			GuiDraw.rounded(graphics, rowX - 3, rowY, rowW + 6, ROW_H, 6, 0x08FFFFFF);
		}
		rowLabel(label);
		GuiDraw.menu(graphics, font, now, rowX + rowW - GuiDraw.menuWidth(font, now), labelY(), Theme.ACCENT);
		rowHit(next);
	}

	/** A {@link #dropdown} over a stored index that may be out of range: it wraps around. */
	private void choiceRow(String key, String label, String[] options, int index, IntConsumer pick) {
		dropdown(key, label, options, Math.floorMod(index, options.length), pick);
	}

	/**
	 * Dropdown: the row shows the current value and a chevron. Clicking it slides
	 * the options open underneath; picking one closes it again.
	 */
	void dropdown(String key, String label, String[] options, int selected, IntConsumer pick) {
		boolean open = key.equals(dropdownOpen);
		float t = approach(dropdownT.getOrDefault(key, 0f), open ? 1f : 0f, 18f);
		if (t <= 0.001f && !open) {
			dropdownT.remove(key);
		} else {
			dropdownT.put(key, t);
		}
		String value = selected >= 0 && selected < options.length ? options[selected] : "";
		if (SignatureMenu.drawing()) {
			signatureDropdown(key, label, options, value, selected, pick, open, t);
			return;
		}
		boolean hovered = hovered(rowX, rowY, rowW, ROW_H);
		if (hovered || t > 0.01f) {
			GuiDraw.rounded(graphics, rowX - 3, rowY, rowW + 6, ROW_H, 6, hovered ? 0x10FFFFFF : 0x08FFFFFF);
		}
		rowLabel(label);
		float chevW = 7f;
		float chevX = rowX + rowW - chevW - 1f;
		chevron(chevX, rowY + ROW_H * 0.5f, chevW, t, Theme.ACCENT);
		GuiDraw.menu(graphics, font, value, chevX - 5f - GuiDraw.menuWidth(font, value), labelY(), Theme.ACCENT);
		rowHit(() -> dropdownOpen = key.equals(dropdownOpen) ? null : key);
		if (t <= 0.01f) {
			return;
		}
		float itemH = ROW_H - 2f;
		float shownH = (options.length * itemH + 4f) * t;
		float listX = rowX - 3f;
		float listW = rowW + 6f;
		GuiDraw.rounded(graphics, listX, rowY, listW, shownH, 6, Anim.fade(0x20FFFFFF, t));
		for (int i = 0; i < options.length; i++) {
			float iy = rowY + 2f + i * itemH;
			if (iy + itemH > rowY + shownH + 0.5f) {
				break;
			}
			boolean on = i == selected;
			if (hovered(listX, iy, listW, itemH)) {
				GuiDraw.rounded(graphics, listX + 2f, iy, listW - 4f, itemH, 5, Anim.fade(0x18FFFFFF, t));
			}
			if (on) {
				GuiDraw.circle(graphics, rowX + 4f, iy + itemH * 0.5f, 1.8f, Anim.fade(Theme.ACCENT, t));
			}
			GuiDraw.menu(graphics, font, options[i], rowX + 10f, GuiDraw.middle(iy, itemH), Anim.fade(on ? Theme.ACCENT : ink(), t));
			if (open) {
				optionHit(listX, iy, listW, itemH, i, pick);
			}
		}
		rowY += shownH;
	}

	private void optionHit(float x, float y, float w, float h, int index, IntConsumer pick) {
		clickHit(x, y, w, h, () -> {
			pick.accept(index);
			dropdownOpen = null;
			Theme.refresh();
		});
	}

	/**
	 * Stray look: the label on the left, a field with the value and a chevron on the right; the
	 * options drop out of the field in a bordered list as it opens.
	 */
	private void signatureDropdown(String key, String label, String[] options, String value, int selected, IntConsumer pick, boolean open, float t) {
		rowLabel(label);
		int widest = 0;
		for (String option : options) {
			widest = Math.max(widest, GuiDraw.menuWidth(font, option));
		}
		float fw = Math.min(rowW * 0.6f, Math.max(56f, widest + 24f));
		float fx = rowX + rowW - fw;
		float fh = 14f;
		float fy = rowY + (ROW_H - fh) / 2f;
		SignatureLook.field(graphics, fx, fy, fw, fh, hovered(fx, rowY, fw, ROW_H), open || t > 0.5f);
		GuiDraw.menu(graphics, font, GuiDraw.ellipsize(font, value, fw - 20f, false), fx + 6f, GuiDraw.middle(fy, fh), Theme.TEXT);
		chevron(fx + fw - 12f, fy + fh * 0.5f, 6f, t, open ? SignatureLook.accent() : Theme.MUTED);
		clickHit(fx, rowY, fw, ROW_H, () -> dropdownOpen = key.equals(dropdownOpen) ? null : key);
		rowY += ROW_H;
		if (t <= 0.01f) {
			return;
		}
		float itemH = 13f;
		float shownH = (options.length * itemH + 4f) * t;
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
			boolean hot = hovered(fx, iy, fw, itemH);
			if (hot) {
				GuiDraw.roundedFine(graphics, fx + 2f, iy, fw - 4f, itemH, 2f, SignatureLook.PICKED);
			}
			GuiDraw.menu(graphics, font, GuiDraw.ellipsize(font, options[i], fw - 12f, false), fx + 6f, GuiDraw.middle(iy, itemH), i == selected ? SignatureLook.accent() : hot ? Theme.TEXT : Theme.MUTED);
			if (open) {
				optionHit(fx, iy, fw, itemH, i, pick);
			}
		}
		GuiDraw.alphaScale = was;
		rowY = rowY + shownH + 2f;
	}

	static boolean dropdownOpen(String key) {
		return key.equals(dropdownOpen);
	}

	static boolean folded(String key) {
		return foldedGroups.contains(key);
	}

	/** A quiet row that shows or hides the rows below it. */
	void foldRow(String label, boolean open, Runnable flip) {
		boolean hot = hovered(rowX, rowY, rowW, ROW_H);
		float t = anim("fold-" + fieldScope + "/" + label, open ? 1f : 0f);
		int color = hot ? ink() : SignatureMenu.drawing() ? Theme.MUTED : fade();
		GuiDraw.menu(graphics, font, label, rowX + 1f, labelY(), color);
		chevron(rowX + rowW - 8f, rowY + ROW_H * 0.5f, 7f, t, color);
		rowHit(flip);
	}

	/**
	 * A list where any number of options can be on: a header that folds it, then a row per option,
	 * with a bar on its left and its name in the accent colour while it is on.
	 */
	void pickGroup(String key, String label, String[] options, IntPredicate on, IntConsumer flip) {
		boolean signature = SignatureMenu.drawing();
		// The menu search reads the option names from here, folded or not.
		boolean collecting = GuiDraw.recorder != null;
		boolean open = collecting || !foldedGroups.contains(key);
		float t = collecting ? 1f : anim("group-" + fieldScope + "/" + key, open ? 1f : 0f);
		float boxX = rowX - 3f;
		float boxW = rowW + 6f;
		float shownH = options.length * ROW_H * t;
		float boxH = ROW_H + shownH;
		// Does nothing itself: the scroll ends below the lowest hit, so this leaves room for the bottom edge.
		clickHit(boxX, rowY, boxW, boxH + 4f, null);
		int accent = signature ? SignatureLook.accent() : Theme.ACCENT;
		int muted = signature ? Theme.MUTED : fade();
		boolean headHot = hovered(boxX, rowY, boxW, ROW_H);
		if (signature) {
			GuiDraw.roundedFine(graphics, boxX, rowY, boxW, boxH, SignatureLook.CONTROL_R, SignatureLook.RAISED);
			GuiDraw.hairline(graphics, boxX, rowY, boxW, boxH, SignatureLook.CONTROL_R, headHot ? SignatureLook.LINE_HOT : SignatureLook.LINE);
		} else {
			GuiDraw.rounded(graphics, boxX, rowY, boxW, boxH, 6, headHot ? 0x18FFFFFF : 0x10FFFFFF);
		}
		GuiDraw.menu(graphics, font, label, rowX + 3f, labelY(), ink());
		// A minus while open; folding it turns it into a plus.
		float signX = rowX + rowW - 9f;
		float signY = rowY + ROW_H * 0.5f;
		int signColor = headHot ? accent : muted;
		GuiDraw.stroke(graphics, signX, signY, signX + 6f, signY, 1.2f, signColor);
		if (t < 0.99f) {
			float half = 3f * (1f - t);
			GuiDraw.stroke(graphics, signX + 3f, signY - half, signX + 3f, signY + half, 1.2f, signColor);
		}
		clickHit(boxX, rowY, boxW, ROW_H, () -> {
			if (!foldedGroups.remove(key)) {
				foldedGroups.add(key);
			}
		});
		rowY += ROW_H;
		for (int i = 0; i < options.length; i++) {
			float iy = rowY + i * ROW_H;
			if (iy + ROW_H > rowY + shownH + 0.5f) {
				break;
			}
			boolean hot = hovered(boxX, iy, boxW, ROW_H);
			if (hot && signature) {
				GuiDraw.roundedFine(graphics, boxX + 2f, iy, boxW - 4f, ROW_H, 2f, SignatureLook.PICKED);
			} else if (hot) {
				GuiDraw.rounded(graphics, boxX + 2f, iy, boxW - 4f, ROW_H, 5, 0x18FFFFFF);
			}
			boolean picked = on.test(i);
			float p = collecting ? 0f : anim("pick-" + fieldScope + "/" + key + "/" + i, picked ? 1f : 0f);
			if (p > 0.02f) {
				float barH = (ROW_H - 4f) * p;
				GuiDraw.fillSmooth(graphics, rowX + 3f, iy + (ROW_H - barH) * 0.5f, 1.5f, barH, Anim.fade(accent, p));
			}
			GuiDraw.menu(graphics, font, options[i], rowX + 9f, GuiDraw.middle(iy, ROW_H), picked ? accent : hot ? ink() : muted);
			int index = i;
			if (open) {
				clickHit(boxX, iy, boxW, ROW_H, () -> flip.accept(index));
			}
		}
		rowY += shownH;
	}

	/** A small V that turns into a ^ as the dropdown opens. */
	private void chevron(float x, float cy, float w, float open, int color) {
		float half = w * 0.5f;
		float rise = 1.6f * (1f - 2f * open);
		GuiDraw.stroke(graphics, x, cy - rise, x + half, cy + rise, 1.2f, color);
		GuiDraw.stroke(graphics, x + half, cy + rise, x + w, cy - rise, 1.2f, color);
	}

	private void chipRow(String[] labels, int selected, IntConsumer pick) {
		float cx = rowX;
		for (int i = 0; i < labels.length; i++) {
			float cw = GuiDraw.menuWidth(font, labels[i]) + 10;
			if (cx > rowX && cx + cw > rowX + rowW) {
				cx = rowX;
				rowY += SMALL_ROW_H;
			}
			boolean on = i == selected;
			boolean hover = hovered(cx, rowY + 1, cw, SMALL_ROW_H - 2);
			GuiDraw.rounded(graphics, cx, rowY + 1, cw, SMALL_ROW_H - 2, 7, on ? Theme.ACCENT : hover ? 0x33FFFFFF : ControlChrome.searchFill());
			GuiDraw.menu(graphics, font, labels[i], cx + 5, GuiDraw.middle(rowY, SMALL_ROW_H), on ? 0xFFFFFFFF : ink());
			int index = i;
			clickHit(cx, rowY, cw, SMALL_ROW_H, () -> pick.accept(index));
			cx += cw + 4;
		}
		rowY += SMALL_ROW_H;
	}

	/** Which aspect chip {@code ratio} is, -1 for none. */
	private static int aspectChipIndex(float ratio) {
		for (int i = 0; i < ASPECTS.length; i++) {
			if (Math.abs(ratio - ASPECTS[i]) < 0.02f) {
				return i;
			}
		}
		return -1;
	}

	private static String aspectLabel(float ratio) {
		int chip = aspectChipIndex(ratio);
		return chip < 0 ? Math.round(ratio * 100) + "%" : ASPECT_LABELS[chip];
	}



	/** A slider that hands {@code set} how far along it is, 0 to 1. */
	void slider(String label, String value, float progress, Consumer<Float> set) {
		sliderTrack(label, value, progress);
		float x = trackX;
		float w = trackW;
		sliderHit(mx -> set.accept(along(mx, x, w)));
	}

	/** A slider over whole numbers, snapped to multiples of {@code step}. */
	void slider(String label, String text, float value, int min, int max, int step, IntConsumer set) {
		float span = max - min;
		sliderTrack(label, text, (value - min) / span);
		float x = trackX;
		float w = trackW;
		sliderHit(mx -> set.accept(snapInt(min + along(mx, x, w) * span, min, max, step)));
	}

	/** A slider over whole numbers in steps counted from {@code min}. */
	void stepSlider(String label, String text, int value, int min, int max, int step, IntConsumer set) {
		sliderTrack(label, text, (value - min) / (float) (max - min));
		float x = trackX;
		float w = trackW;
		sliderHit(mx -> set.accept(min + Math.round(along(mx, x, w) * ((max - min) / step)) * step));
	}

	void rangeSlider(String label, String text, float value, float min, float max, Consumer<Float> set) {
		sliderTrack(label, text, (value - min) / (max - min));
		float x = trackX;
		float w = trackW;
		sliderHit(mx -> set.accept(StrayConfig.clamp(min + along(mx, x, w) * (max - min), min, max)));
	}

	/** 0 to 100 % on 5 % steps, "Off" at 0. */
	void amountSlider(String label, float value, Consumer<Float> set) {
		sliderTrack(label, value == 0f ? "Off" : percent(value), value);
		float x = trackX;
		float w = trackW;
		sliderHit(mx -> set.accept(Math.round(along(mx, x, w) * 20f) / 20f));
	}

	/** An outline's width: 0 to 8 in halves, "Off" at 0. */
	void widthSlider(float value, Consumer<Float> set) {
		sliderTrack("Outline width", value == 0f ? "Off" : format("%.1f", value), value / 8f);
		float x = trackX;
		float w = trackW;
		sliderHit(mx -> set.accept(Math.round(along(mx, x, w) * 16f) / 2f));
	}

	/** Draws a slider row; {@link #trackX} and {@link #trackW} are its track afterwards. */
	private void sliderTrack(String label, String value, float progress) {
		boolean signature = SignatureMenu.drawing();
		int valueWidth = GuiDraw.menuWidth(font, value);
		if (signature) {
			// Stray: every track the same length in the same place, the value in a fixed column
			// after it; a label too long for its room is cut.
			trackW = Math.max(24f, Math.round(rowW * 0.42f));
			trackX = rowX + rowW - SLIDER_VALUE_W - 8f - trackW;
			rowLabel(GuiDraw.ellipsize(font, label, trackX - rowX - 9f, false));
		} else {
			rowLabel(label);
			trackX = rowX + GuiDraw.menuWidth(font, label) + 8;
			trackW = Math.max(24, rowW - GuiDraw.menuWidth(font, label) - valueWidth - 16);
		}
		GuiDraw.menu(graphics, font, value, rowX + rowW - valueWidth, labelY(), ink());
		float t = Mth.clamp(progress, 0f, 1f);
		if (signature) {
			SignatureLook.slider(graphics, trackX, rowY + ROW_H * 0.5f, trackW, t);
		} else {
			ControlChrome.slider(graphics, trackX, rowY + ROW_H * 0.45f - 1, trackW, 5, t);
		}
	}

	private void sliderHit(DoubleConsumer drag) {
		dragHit(trackX - 2, rowY, trackW + 4, ROW_H, drag);
		rowY += ROW_H;
	}

	/** How far {@code at} is along a bar, 0 to 1. */
	private static float along(double at, float start, float length) {
		return Mth.clamp((float) ((at - start) / length), 0f, 1f);
	}

	void argbColor(String label, String field) {
		// The swatch shows the opacity of the field the picker is on: this row's while it draws.
		String open = argbFieldKey;
		argbFieldKey = field;
		colorRow(label, StrayConfig.get().argbField(field) & 0xFFFFFF, PickerTarget.ARGB_FIELD, () -> argbFieldKey = field);
		argbFieldKey = open;
	}

	private void terminalColor(String label, String key) {
		colorRow(label, StrayConfig.get().terminalColor(key), PickerTarget.TERMINAL, () -> terminalColorKey = key);
	}

	void slayerColor(String label, String key) {
		colorRow(label, StrayConfig.get().slayer.color(key), PickerTarget.SLAYER, () -> slayerColorKey = key);
	}

	void colorRow(String label, int rgb, PickerTarget target) {
		colorRow(label, rgb, target, null);
	}

	private void colorRow(String label, int rgb, PickerTarget target, Runnable before) {
		rowLabel(label);
		float pw = 18;
		float ph = 10;
		float px = rowX + rowW - pw;
		float y = rowY;
		float py = y + (ROW_H - ph) / 2f;
		boolean hover = hovered(px - 1, y, pw + 2, ROW_H);
		int swatch = Theme.withAlpha(rgb, Math.round(target.opacity() * 255f));
		GuiDraw.rounded(graphics, px - 1, py - 1, pw + 2, ph + 2, 3, hover ? Theme.ACCENT : Theme.LINE);
		GuiDraw.rounded(graphics, px, py, pw, ph, 2, swatch);
		clickHit(px - 2, y, pw + 4, ROW_H, () -> {
			if (before != null) {
				before.run();
			}
			if (target == PickerTarget.SKY) {
				StrayConfig.get().matchSkyToWorld = false;
			}
			if (target == PickerTarget.FOG) {
				StrayConfig.get().matchFogToWorld = false;
			}
			openPicker(target, rgb, px - PICKER_W + pw, y + ROW_H + 2);
		});
		rowY += ROW_H;
	}

	private void hint(String text) {
		GuiDraw.small(graphics, font, text, rowX + 1, GuiDraw.middle(rowY, SMALL_ROW_H) + 1, Theme.WARN);
		rowY += SMALL_ROW_H;
	}

	// ------------------------------------------------------------------ colour picker

	private void drawPicker() {
		float x = pickerX;
		float y = pickerY;
		float w = PICKER_W;
		float h = PICKER_H;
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
		float opacity = pickerTarget.opacityAt(pickerAlpha);
		GuiDraw.rounded(graphics, x + w - 22, y + 5, 14, 10, 3, Theme.LINE);
		GuiDraw.rounded(graphics, x + w - 21, y + 6, 12, 8, 2, Theme.withAlpha(current, Math.round(opacity * 255f)));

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
		dragHit(svX, svY, svW, svH, mx -> {
			pickerSat = along(mx, svX, svW);
			pickerVal = Mth.clamp(1f - (float) ((lastClickY - svY) / svH), 0f, 1f);
			commitPicker();
		});

		float barH = 6;
		float hueY = svY + svH + 4;
		GuiDraw.hueBar(graphics, svX, hueY, svW, barH);
		barMark(svX + (pickerHue / 360f) * svW, hueY, barH);
		dragHit(svX, hueY, svW, barH, mx -> {
			pickerHue = Mth.clamp((float) ((mx - svX) / svW) * 360f, 0f, 359f);
			commitPicker();
		});

		float alphaY = hueY + barH + 4;
		GuiDraw.alphaBar(graphics, svX, alphaY, svW, barH, current);
		barMark(svX + pickerAlpha * svW, alphaY, barH);
		dragHit(svX, alphaY, svW, barH, mx -> {
			pickerAlpha = along(mx, svX, svW);
			commitPicker();
		});

		// Hex field: click to select it, Enter or six digits applies a new one.
		float fieldH = 13f;
		float fieldY = y + h - fieldH - 4f;
		String percent = percent(opacity);
		float percentW = GuiDraw.menuWidth(font, percent);
		float fieldW = w - 12f - percentW - 6f;
		setBox(hexBox, svX, fieldY, fieldW, fieldH);
		fieldPanel(svX, fieldY, fieldW, fieldH, hexFocused, GuiDraw.hovered(ClickGui.pointerX(), ClickGui.pointerY(), svX, fieldY, fieldW, fieldH));
		markIf(hexFocused, svX, fieldY, fieldW, fieldH);
		String hexShown = hexFocused ? "#" + ((System.currentTimeMillis() / 500L) % 2L == 0L ? TextKeys.withCaret(hexField, hexDraft) : hexDraft) : hex(current);
		float textY = GuiDraw.middle(fieldY, fieldH);
		GuiDraw.menu(graphics, font, hexShown, svX + 4, textY, hexFocused ? Theme.TEXT : Theme.MUTED);
		clickHit(svX, fieldY, fieldW, fieldH, () -> {
			// The first click selects the whole code (copy it, or type or paste over it), the next places the caret.
			if (hexFocused) {
				TextKeys.clear();
				return;
			}
			hexFocused = true;
			hexDraft = hex(current).substring(1);
			TextKeys.select(hexField);
		});
		GuiDraw.menu(graphics, font, percent, x + w - 6 - percentW, textY, Theme.MUTED);
	}

	/** The marker on the picker's hue and opacity bars. */
	private void barMark(float x, float y, float h) {
		GuiDraw.fill(graphics, x - 1.2f, y - 1, 2.4f, h + 2, 0xFF000000);
		GuiDraw.fill(graphics, x - 0.5f, y - 1, 1f, h + 2, 0xFFFFFFFF);
	}

	/** Applies the typed hex when it is a full color. */
	private void commitHex() {
		String digits = hexDraft.startsWith("#") ? hexDraft.substring(1) : hexDraft;
		if (digits.length() == 3) {
			digits = "" + digits.charAt(0) + digits.charAt(0) + digits.charAt(1) + digits.charAt(1) + digits.charAt(2) + digits.charAt(2);
		}
		if (digits.length() != 6 || pickerTarget == null) {
			return;
		}
		try {
			setPickerColor(Integer.parseInt(digits, 16));
			commitPicker();
		} catch (NumberFormatException ignored) {
		}
	}

	private void setPickerColor(int rgb) {
		float[] hsv = WorldTint.rgbToHsv(rgb);
		pickerHue = hsv[0];
		pickerSat = hsv[1];
		pickerVal = hsv[2];
	}

	private void openPicker(PickerTarget target, int rgb, float x, float y) {
		pickerKind = visualsKind;
		pickerTarget = target;
		setPickerColor(rgb);
		pickerAlpha = target.slider();
		// Beside the swatch when there is room, and above it near the bottom.
		float right = x + PICKER_W + 6f;
		float maxX = Math.max(4f, width - PICKER_W - 4f);
		float maxY = Math.max(4f, height - PICKER_H - 4f);
		float placeY = y;
		if (placeY > maxY) {
			float above = y - ROW_H - 2f - PICKER_H;
			placeY = above >= 4f ? above : maxY;
		}
		pickerX = Mth.clamp(right + PICKER_W <= width - 4f ? right : x, 4f, maxX);
		pickerY = Mth.clamp(placeY, 4f, maxY);
	}

	private void commitPicker() {
		StrayConfig config = StrayConfig.get();
		PickerTarget target = pickerTarget;
		int rgb = WorldTint.hsvToRgb(pickerHue, pickerSat, pickerVal) & 0xFFFFFF;
		target.color.accept(config, rgb == 0 ? target.black : rgb);
		if (target.setOpacity != null) {
			target.setOpacity.accept(config, StrayConfig.clamp(target.opacityAt(pickerAlpha), target.min, target.max));
		}
	}

	private static String hex(int rgb) {
		return format("#%06X", rgb & 0xFFFFFF);
	}

	// ------------------------------------------------------------------ input

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubled) {
		TextKeys.clear();
		if (bindListen != 0) {
			captureBind(InputConstants.Type.MOUSE.getOrCreate(event.button()));
			return true;
		}
		double lx = localX(event.x());
		double ly = localY(event.y());
		ClickGui.pointer(lx, ly);
		if (MouseButtons.right(event)) {
			ClickGui.rightClick(lx, ly);
			return true;
		}
		if (!MouseButtons.left(event)) {
			return super.mouseClicked(event, doubled);
		}
		lastClickY = ly;
		if (nickFocused && !inBox(nickBox, lx, ly)) {
			nickFocused = false;
		}
		// A click on the leap field itself focuses it again through its hit.
		leapFocus = null;
		leapFieldRef = null;
		if (hexFocused && !(pickerTarget != null && inBox(hexBox, lx, ly))) {
			hexFocused = false;
		}
		if (alertFocus != 0 && !(alertLive && inBox(alertBox, lx, ly))) {
			commitAlert();
		}
		if (stealFocused && !inBox(stealBox, lx, ly)) {
			stealFocused = false;
			commitSteal();
		}
		if (!ClickGui.searchContains(lx, ly)) {
			ClickGui.blurSearch();
		}
		if (!ClickGui.mobSearchContains(lx, ly)) {
			ClickGui.blurMobSearch();
		}
		if (ClickGui.configFocused() && !ClickGui.configContains(lx, ly)) {
			ClickGui.blurConfig();
		}
		for (int i = hits.size() - 1; i >= 0; i--) {
			Hit hit = hits.get(i);
			if (hit.contains(lx, ly)) {
				hit.click(lx);
				return true;
			}
		}
		if (pickerTarget != null && !GuiDraw.hovered(lx, ly, pickerX, pickerY, PICKER_W, PICKER_H)) {
			pickerTarget = null;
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

	/** Leaves the focused alert line; the swap time is put in its usual form. */
	private void commitAlert() {
		if (alertFocus == 3) {
			StrayConfig.get().commitPestLoadoutAt();
		}
		alertFocus = 0;
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
		if (MouseButtons.left(event) && StrayConfig.get().clickGui && !ClassicMenu.active() && SignatureMenu.drag(localX(event.x()), localY(event.y()))) {
			return true;
		}
		if (MouseButtons.left(event) && StrayConfig.get().clickGui && ClassicMenu.active() && ClassicMenu.drag(localX(event.x()), localY(event.y()))) {
			return true;
		}

		if (MouseButtons.left(event)) {
			lastClickY = localY(event.y());
			double lx = localX(event.x());
			for (int i = hits.size() - 1; i >= 0; i--) {
				Hit hit = hits.get(i);
				if (hit.drag != null && hit.contains(lx, lastClickY)) {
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
		StrayConfig.get().save();
		WorldTint.syncChunkMeshes(minecraft);
		return super.mouseReleased(event);
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
		return ClickGui.scroll(localX(mouseX), localY(mouseY), scrollY) || super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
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
		boolean escape = event.isEscape();
		boolean enter = event.key() == InputConstants.KEY_RETURN;
		boolean anyEnter = enter || event.key() == InputConstants.KEY_NUMPADENTER;
		if (hexFocused && (escape || anyEnter)) {
			if (!escape) {
				commitHex();
			}
			hexFocused = false;
			return true;
		}
		if (ClickGui.configFocused()) {
			if (escape) {
				ClickGui.blurConfig();
				return true;
			}
			if (anyEnter) {
				SignatureMenu.selectConfig(ClickGui.commitConfig());
				return true;
			}
		}
		if (ClickGui.mobSearchFocused() && (escape || enter)) {
			ClickGui.blurMobSearch();
			return true;
		}
		if (ClickGui.searchFocused() && (escape || enter)) {
			ClickGui.blurSearch();
			return true;
		}
		TextKeys.Field field = bindListen != 0 ? null : focusedField();
		if (field != null && TextKeys.key(event, field)) {
			return true;
		}
		if (ClickGui.searchFocused()) {
			return true;
		}
		if (bindListen != 0) {
			if (enter) {
				bindListen = 0;
			} else {
				boolean unbind = event.key() == InputConstants.KEY_ESCAPE || event.key() == InputConstants.KEY_BACKSPACE;
				captureBind(unbind ? InputConstants.UNKNOWN : InputConstants.Type.KEYBOARD.getOrCreate(event.key()));
			}
			return true;
		}
		if (escape) {
			if (leapFocus != null) {
				leapFocus = null;
				leapFieldRef = null;
				return true;
			}
			if (nickFocused) {
				nickFocused = false;
				return true;
			}
			if (alertFocus != 0) {
				alertFocus = 0;
				return true;
			}
			if (stealFocused) {
				stealFocused = false;
				stealDraft = NickSteal.target();
				return true;
			}
			if (pickerTarget != null) {
				pickerTarget = null;
				return true;
			}
		}
		if (enter && alertFocus != 0) {
			commitAlert();
			return true;
		}
		if (enter && stealFocused) {
			stealFocused = false;
			commitSteal();
			return true;
		}
		if (enter && nickFocused) {
			nickFocused = false;
			return true;
		}
		if (event.key() == InputConstants.KEY_F && event.hasControlDownWithQuirk()) {
			ClickGui.focusSearch();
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
	private void markIf(boolean focused, float x, float y, float w, float h) {
		TextKeys.Field field = focused ? focusedField() : null;
		if (field != null) {
			TextKeys.mark(graphics, field.key(), x, y, w, h);
		}
	}

	/** The text field that has focus, in the order keys used to be routed. */
	private TextKeys.Field focusedField() {
		if (leapFocus != null && leapFieldRef != null) {
			return leapFieldRef;
		}
		if (hexFocused) {
			return hexField;
		}
		if (ClickGui.configFocused()) {
			return ClickGui.CONFIG_FIELD;
		}
		if (ClickGui.mobSearchFocused()) {
			return ClickGui.MOB_SEARCH_FIELD;
		}
		if (ClickGui.searchFocused()) {
			return ClickGui.SEARCH_FIELD;
		}
		if (alertFocus != 0) {
			return alertFields[alertFocus - 1];
		}
		return nickFocused ? nickField : stealFocused ? stealField : null;
	}

	private final TextKeys.Field hexField = new TextKeys.Field("hex", () -> hexDraft, v -> {
		hexDraft = v;
		if (v.length() == 6) {
			commitHex();
		}
	}, 6, raw -> TextKeys.singleLine(raw).replace("#", "").replaceAll("[^0-9a-fA-F]", "").toUpperCase(Locale.ROOT));
	/** The {@link #alertLine} fields, by focus id from 1. */
	private final TextKeys.Field[] alertFields = {
		new TextKeys.Field("pest-alert", () -> StrayConfig.get().pestCooldownAlert, v -> StrayConfig.get().pestCooldownAlert = v, 48),
		new TextKeys.Field("pest-alert-sub", () -> StrayConfig.get().pestCooldownAlertSub, v -> StrayConfig.get().pestCooldownAlertSub = v, 48),
		new TextKeys.Field("swap-at", () -> StrayConfig.get().pestLoadoutAt, StrayScreen::setSwapAt, SWAP_AT_LENGTH),
		new TextKeys.Field("coop", () -> StrayConfig.get().slayer.coopMembers, v -> StrayConfig.get().slayer.coopMembers = v, 96),
		new TextKeys.Field("lag-message", () -> StrayConfig.get().lagMessage, v -> StrayConfig.get().lagMessage = v, 64)
	};
	private final TextKeys.Field nickField = new TextKeys.Field("nick", () -> StrayConfig.get().nick, v -> StrayConfig.get().nick = v, 48);
	private final TextKeys.Field stealField = new TextKeys.Field("steal", () -> stealDraft, v -> stealDraft = v, 16, raw -> TextKeys.singleLine(raw).trim());

	public boolean shouldIgnoreMenuBinds() {
		return bindListen != 0 || hexFocused || nickFocused || stealFocused || alertFocus != 0 || ClickGui.searchFocused() || ClickGui.mobSearchFocused() || ClickGui.configFocused();
	}

	public void requestClose() {
		onClose();
	}

	@Override
	public void onClose() {
		StrayConfig.get().save();
		if (stealFocused) {
			stealFocused = false;
			commitSteal();
		}
		if (!closing && (!ExMotion.reduced() || StrayConfig.get().uiAnimations && appear > 0.04f)) {
			closing = true;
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

	// ------------------------------------------------------------------ for the menus

	/** A click area; a null {@code click} only takes the click. */
	void clickHit(float x, float y, float w, float h, Runnable click) {
		hits.add(new Hit(x, y, w, h, click, null));
	}

	private void dragHit(float x, float y, float w, float h, DoubleConsumer drag) {
		hits.add(new Hit(x, y, w, h, null, drag));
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
		if (kind != null) {
			visualsKind = kind;
			pickerKind = kind;
		}
	}

	/** A feature-panel switch row, for click GUI settings that are not a feature panel. Returns the next row's y. */
	float clickToggle(GuiGraphicsExtractor graphics, Font font, float x, float y, float w, String label, boolean value, Runnable flip) {
		rowsAt(x, y, w);
		toggle(label, value, v -> flip.run());
		return rowY;
	}

	/** A feature-panel row that opens something: the label and a chevron. Returns the next row's y. */
	float clickAction(GuiGraphicsExtractor graphics, Font font, float x, float y, float w, String label, Runnable open) {
		rowsAt(x, y, w);
		clickAction(label, open);
		return rowY;
	}

	void clickAction(String label, Runnable open) {
		boolean hovered = hoverLabel(label, rowAnimKey(label));
		String chevron = "\u203A";
		GuiDraw.menu(graphics, font, chevron, rowX + rowW - GuiDraw.menuWidth(font, chevron) - 1, labelY(), hovered ? ink() : fade());
		rowHit(open);
	}

	/** The Stray look's "Accent colour" row, through the colour picker. */
	void accentRow() {
		colorRow("Accent colour", SignatureLook.accent() & 0xFFFFFF, PickerTarget.SIGNATURE_ACCENT);
	}

	boolean clickClosing() {
		return closing;
	}

	void clickSettings(float x, float y, float w, Feature feature) {
		rowsAt(x, y, w);
		String previous = fieldScope;
		fieldScope = "click/" + feature.name();
		drawFeatureFields(feature);
		fieldScope = previous;
	}

	void clickPicker(GuiGraphicsExtractor graphics, Font font) {
		if (pickerT > 0.02f && pickerTarget != null) {
			drawPicker();
		}
	}

	/**
	 * The probe lists the choices from whatever is set now ("8, 9, 1, 2 ..."). Rotate (never
	 * reorder: picking counts steps around the cycle) so the list starts where it naturally
	 * does: at Off / None if there is one, else at the lowest number.
	 */
	private static List<String> naturalStart(List<String> seen) {
		int start = -1;
		for (int i = 0; i < seen.size() && start < 0; i++) {
			String v = seen.get(i).trim().toLowerCase(Locale.ROOT);
			if (v.equals("off") || v.equals("none") || v.equals("disabled") || v.equals("default")) {
				start = i;
			}
		}
		if (start < 0) {
			double low = Double.MAX_VALUE;
			Pattern number = Pattern.compile("^-?\\d+(?:\\.\\d+)?");
			for (int i = 0; i < seen.size(); i++) {
				Matcher m = number.matcher(seen.get(i).trim());
				if (!m.find()) {
					return seen;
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
		List<String> out = new ArrayList<>(seen.subList(start, seen.size()));
		out.addAll(seen.subList(0, start));
		return out;
	}

	/** Every value a stepping row goes through; null when it never comes back to the current one. */
	private static String[] probeOptions(Supplier<String> current, Runnable next) {
		String start = current.get();
		List<String> seen = new ArrayList<>();
		seen.add(start);
		for (int i = 0; i < 64; i++) {
			next.run();
			String value = current.get();
			if (Objects.equals(value, start)) {
				return seen.size() > 1 ? naturalStart(seen).toArray(new String[0]) : null;
			}
			seen.add(value);
		}
		return null;
	}

	private record Hit(float x, float y, float w, float h, Runnable click, DoubleConsumer drag) {
		boolean contains(double mx, double my) {
			return GuiDraw.hovered(mx, my, x, y, w, h);
		}

		void click(double mx) {
			if (drag != null) {
				drag.accept(mx);
			} else if (click != null) {
				click.run();
			}
		}
	}
}
