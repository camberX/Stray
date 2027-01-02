package dev.stray.client.ui;

import dev.stray.Stray;
import dev.stray.client.config.EntityKind;
import dev.stray.client.config.StrayConfig;
import dev.stray.client.config.UnloadState;
import dev.stray.client.render.GuiDraw;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/**
 * The click GUI's modules, categories and per-module settings. {@link PanelMenu} and {@link UidMenu} draw the
 * menu itself; this class holds what it shows and the settings widgets it reuses.
 */
public final class ClickGui {
	private static final float CARD_R = 4f;
	static final String[] ORDER = {"Dungeons", "Slayer", "Combat", "Mining", "Farming", "World", "ESP", "Mobs", "HUD", "Chat", "Menus", "Player", "Keys", "Configs", "Client"};
	static final int[] BIND_WHICH = dev.stray.Edition.LEGIT
		? new int[] {3, 7, 11, 17}
		: new int[] {3, 4, 13, 5, 7, 11, 14, 16, 17};
	static final String[] BIND_LABEL = dev.stray.Edition.LEGIT
		? new String[] {"Open menu", "Profile", "Chat peek", "World editor"}
		: new String[] {"Open menu", "Loadouts", "Swap loadouts", "Wardrobe", "Profile", "Chat peek", "Empty bag", "Freecam", "World editor"};
	/** Command list under the key binds. */
	static final String[] COMMAND_LINES = dev.stray.Edition.LEGIT
		? new String[] {"/pv  /profile"}
		: new String[] {"/loadouts  /ld", "/wardrobe  /wd", "/pv  /profile", "/autoclicker add left", ""};

	private static double pointerX;
	private static double pointerY;
	private static String searchQuery = "";
	private static boolean searchFocused;
	private static float searchX;
	private static float searchY;
	private static float searchW;
	private static float searchH;
	private static String mobQuery = "";
	private static boolean mobSearchFocused;
	private static float mobSearchX;
	private static float mobSearchY;
	private static float mobSearchW;
	private static float mobSearchH;

	private ClickGui() {
	}

	static void pointer(double x, double y) {
		pointerX = x;
		pointerY = y;
	}

	static void extract(StrayScreen screen, GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
		Font font = Minecraft.getInstance().font;
		pointer(mouseX, mouseY);
		if (ClassicMenu.active()) {
			ClassicMenu.draw(screen, graphics, font, mouseX, mouseY);
			return;
		}
		SignatureMenu.draw(screen, graphics, font, mouseX, mouseY);
	}

	static boolean searchFocused() {
		return searchFocused;
	}

	static void focusSearch() {
		searchFocused = true;
		mobSearchFocused = false;
		configFocused = false;
	}

	static void blurSearch() {
		searchFocused = false;
	}

	static void clearSearch() {
		searchQuery = "";
		searchFocused = false;
	}

	static boolean mobSearchFocused() {
		return mobSearchFocused;
	}

	static void focusMobSearch() {
		mobSearchFocused = true;
		searchFocused = false;
	}

	static void blurMobSearch() {
		mobSearchFocused = false;
	}

	// ------------------------------------------------------------------ configs name field

	private static String configName = "";
	private static boolean configFocused;
	/** The config being renamed through the name field, or null when the field names a new one. */
	private static String configRenaming;
	private static final float[] configBox = new float[4];
	private static String configNote = "";
	private static boolean configNoteBad;
	private static long configNoteAt;

	static final TextKeys.Field CONFIG_FIELD = new TextKeys.Field("click-config-name", () -> configName, v -> configName = v, dev.stray.client.config.ConfigStore.MAX_NAME);

	static String configName() {
		return configName;
	}

	static boolean configFocused() {
		return configFocused;
	}

	static String configRenaming() {
		return configRenaming;
	}

	static void focusConfig() {
		configFocused = true;
		searchFocused = false;
		mobSearchFocused = false;
	}

	/** Leaves the field; a rename that wasn't confirmed is dropped. */
	static void blurConfig() {
		configFocused = false;
		if (configRenaming != null) {
			configRenaming = null;
			configName = "";
		}
	}

	static void configBox(float x, float y, float w, float h) {
		configBox[0] = x;
		configBox[1] = y;
		configBox[2] = w;
		configBox[3] = h;
	}

	static boolean configContains(double x, double y) {
		return contains(x, y, configBox[0], configBox[1], configBox[2], configBox[3]);
	}

	/** Puts a config's name in the field to rename it. */
	static void startRename(String name) {
		configRenaming = name;
		configName = name;
		focusConfig();
	}

	/** Save (or rename) with what the field says; returns the config's name when it worked. */
	static String commitConfig() {
		String name = dev.stray.client.config.ConfigStore.clean(configName);
		String error;
		if (configRenaming != null) {
			String from = configRenaming;
			error = dev.stray.client.config.ConfigStore.rename(from, name);
			note(error == null ? "Renamed to " + name : error, error != null);
		} else {
			error = dev.stray.client.config.ConfigStore.save(name);
			note(error == null ? "Saved " + name : error, error != null);
		}
		if (error != null) {
			return null;
		}
		configRenaming = null;
		configName = "";
		configFocused = false;
		return name;
	}

	/** A short line under a config's buttons: what just happened, for a few seconds. */
	static void note(String text, boolean bad) {
		configNote = text == null ? "" : text;
		configNoteBad = bad;
		configNoteAt = System.currentTimeMillis();
	}

	static String configNote() {
		return System.currentTimeMillis() - configNoteAt < 4000L ? configNote : "";
	}

	static boolean configNoteBad() {
		return configNoteBad;
	}

	static final TextKeys.Field SEARCH_FIELD = new TextKeys.Field("click-search", () -> searchQuery, v -> searchQuery = v, 32);
	static final TextKeys.Field MOB_SEARCH_FIELD = new TextKeys.Field("click-mob-search", () -> mobQuery, v -> mobQuery = v, 32);

	static boolean mobSearchContains(double x, double y) {
		return contains(x, y, mobSearchX, mobSearchY, mobSearchW, mobSearchH);
	}

	static String mobQuery() {
		return mobQuery;
	}

	static void mobSearchBox(float x, float y, float w, float h) {
		mobSearchX = x;
		mobSearchY = y;
		mobSearchW = w;
		mobSearchH = h;
	}

	static boolean searchContains(double x, double y) {
		return contains(x, y, searchX, searchY, searchW, searchH);
	}

	static void rightClick(double x, double y) {
		if (ClassicMenu.active()) {
			ClassicMenu.rightClick(x, y);
			return;
		}
		if (SignatureMenu.active()) {
			SignatureMenu.rightClick(x, y);
			return;
		}
	}

	static boolean scroll(double x, double y, double wheel) {
		if (ClassicMenu.active()) {
			return ClassicMenu.scroll(x, y, wheel);
		}
		return SignatureMenu.scroll(x, y, wheel);
	}

	/** The next row's y: uid? rows have their own heights, the other styles step by a row. */
	private static float next(float drawn, float y) {
		return SignatureMenu.drawing() ? drawn : y + stride();
	}

	public static int colorOf(String name) {
		int hash = name.hashCode();
		float hue = ((hash & 0xFFFF) % 360) / 360f;
		int rgb = hsb(hue, 0.62f, 1f);
		return 0xFF000000 | rgb;
	}

	private static void drawHud(StrayScreen screen, GuiGraphicsExtractor graphics, Font font, float x, float y, float w) {
		StrayConfig config = StrayConfig.get();
		// Every Stray menu's size, on top of the window-height sizing (MenuScale).
		y = screen.clickDropdown(graphics, font, x, y, w, "gui-scale", "GUI scale", MenuScale.LABELS, MenuScale.index(), MenuScale::set);
		y = screen.clickDropdown(graphics, font, x, y, w, "stray-layout", "Layout", LAYOUTS, Math.max(0, Math.min(1, config.strayLayout)), i -> {
			StrayConfig.get().strayLayout = i;
			UnloadState.markDirty();
		});
		y = screen.clickDropdown(graphics, font, x, y, w, "stray-theme", "Theme", SignatureLook.THEMES, config.strayTheme, SignatureLook::theme);
		y = screen.clickSignatureAccent(graphics, font, x, y, w);
		y = screen.clickDropdown(graphics, font, x, y, w, "stray-corners", "Corners", SignatureLook.CORNERS, config.strayCorners, i -> {
			StrayConfig.get().strayCorners = i;
			UnloadState.markDirty();
			SignatureLook.sync();
		});
		y = screen.clickDropdown(graphics, font, x, y, w, "hud-font", "HUD font", MenuFont.HUD_FONTS, config.hudFont, i -> {
			StrayConfig.get().hudFont = i;
			UnloadState.markDirty();
			MenuFont.hudFontChanged();
		});
		y = screen.clickDropdown(graphics, font, x, y, w, "stray-density", "Density", SignatureLook.DENSITIES, config.strayDensity, i -> {
			StrayConfig.get().strayDensity = i;
			UnloadState.markDirty();
		});
		// The window rising in, the gliding marker, rows coming in, springy switches: all off.
		y = next(screen.clickToggle(graphics, font, x, y, w, "Reduce motion", config.exReduceMotion, () -> {
			StrayConfig.get().exReduceMotion = !StrayConfig.get().exReduceMotion;
			UnloadState.markDirty();
		}), y);
		// See-through windows with the world frosted behind them; 0 is solid.
		int glass = config.strayGlass;
		y = screen.clickSlider(graphics, font, x, y, w, "Glass", glass == 0 ? "Off" : glass + "%", glass / 100f, v -> {
			StrayConfig.get().strayGlass = Math.round(v * 20f) * 5;
			UnloadState.markDirty();
		});
		y = screen.clickDropdown(graphics, font, x, y, w, "main-menu-layout", "Main menu", StrayTitleScreen.LAYOUTS,
			Math.max(0, Math.min(StrayTitleScreen.LAYOUTS.length - 1, config.mainMenuLayout)), i -> {
				StrayTitleScreen.pickLayout(i);
				UnloadState.markDirty();
			});
		y = screen.clickDropdown(graphics, font, x, y, w, "main-menu-bg", "Main menu background", dev.stray.client.render.TitleBackdrop.BACKGROUNDS,
			Math.max(0, Math.min(dev.stray.client.render.TitleBackdrop.BACKGROUNDS.length - 1, config.mainMenuBackground)), i -> {
				StrayConfig.get().mainMenuBackground = i;
				UnloadState.markDirty();
			});
		y = screen.clickDropdown(graphics, font, x, y, w, "main-menu-anim", "Main menu animation", StrayTitleScreen.ANIMATIONS,
			Math.max(0, Math.min(StrayTitleScreen.ANIMATIONS.length - 1, config.mainMenuAnimation)), i -> {
				StrayConfig.get().mainMenuAnimation = i;
				UnloadState.markDirty();
			});
		drawButton(screen, graphics, font, x, y, w, "HUD Editor", () -> Minecraft.getInstance().gui.setScreen(new HudEditorScreen()));
	}

	/** Boolean subsetting: the same row and switch the feature panels use. */
	private static float drawChoice(StrayScreen screen, GuiGraphicsExtractor graphics, Font font, float x, float y, float w, String label, boolean on, Runnable pick) {
		return screen.clickToggle(graphics, font, x, y, w, label, on, pick);
	}

	/** Action row: label and a chevron, as in the feature panels. */
	private static float drawButton(StrayScreen screen, GuiGraphicsExtractor graphics, Font font, float x, float y, float w, String label, Runnable pick) {
		return screen.clickAction(graphics, font, x, y, w, label, pick);
	}

	static final String CUSTOMIZE = "Customize item";
	static final String CS2 = "CS2 knife";
	static final String HUD_LOOK = "Look";
	static final String[] LAYOUTS = {"Window", "List"};
	static final String LEAP = "Leap menu";
	static final String ALIGN = "Align triggerbot";
	static final String TERMINALS = "Terminal GUI";
	static final String TITLES = "F7 titles";
	static final String ETHERWARP_AIM = "Etherwarp aim";
	static final String AUTO_LEAP = "Auto leap";
	static final String FAST_LEAP = "Fast leap";
	static final String AUTO_RAG = "Auto rag";
	static final String AUTO_CRIT = "Auto crit";
	static final String MAP = "Dungeon map";

	/** CS2 knives (local build): pick the knife, finish, seed and wear. */
	private static void drawCs2(StrayScreen screen, GuiGraphicsExtractor graphics, Font font, float x, float y, float w) {
		drawButton(screen, graphics, font, x, y, w, "Choose knife & skin", () -> {
			Minecraft client = Minecraft.getInstance();
			client.gui.setScreen(new Cs2KnifeScreen(client.gui.screen()));
		});
	}

	/** Item customization: open the editor for the held item, or reset it. */
	private static void drawCustomize(StrayScreen screen, GuiGraphicsExtractor graphics, Font font, float x, float y, float w) {
		float below = drawButton(screen, graphics, font, x, y, w, "Edit held item", CustomizeScreen::openForHeld);
		drawButton(screen, graphics, font, x, next(below, y), w, "Reset held item", CustomizeScreen::resetHeld);
	}

	private static final int[] TIMEOUTS = {50, 100, 150, 300, 500, 1000};

	private static void drawTimeout(StrayScreen screen, GuiGraphicsExtractor graphics, Font font, float x, float y, float w) {
		y = next(drawChoice(screen, graphics, font, x, y, w, "Skip leap menus", StrayConfig.get().noCursorResetSkipLeap, () -> {
			StrayConfig.get().noCursorResetSkipLeap = !StrayConfig.get().noCursorResetSkipLeap;
			UnloadState.markDirty();
		}), y);
		int current = StrayConfig.get().noCursorResetTimeout;
		screen.clickCycle(graphics, font, x, y, w, "Timeout", () -> StrayConfig.get().noCursorResetTimeout + "ms", () -> {
			int now = StrayConfig.get().noCursorResetTimeout;
			int next = TIMEOUTS[0];
			for (int i = 0; i < TIMEOUTS.length; i++) {
				if (TIMEOUTS[i] == now) {
					next = TIMEOUTS[(i + 1) % TIMEOUTS.length];
				}
			}
			StrayConfig.get().noCursorResetTimeout = next;
			UnloadState.markDirty();
		});
	}

	/** Features switched on right now (the menu's status line, saved configs). */
	public static int featuresOn() {
		int on = 0;
		for (Mod mod : modules()) {
			if (!mod.hold() && mod.on().getAsBoolean()) {
				on++;
			}
		}
		return on;
	}

	static void toggle(Mod mod) {
		mod.set.accept(!mod.on.getAsBoolean());
		UnloadState.markDirty();
	}

	private static float stackH(int count) {
		return Math.max(0, count) * stride();
	}

	private static float settingsFull(StrayScreen screen, Mod mod) {
		if (mod.parts != null) {
			return groupHeight(screen, mod);
		}
		if (CUSTOMIZE.equals(mod.name)) {
			return stackH(2);
		}
		if (CS2.equals(mod.name)) {
			return stackH(1);
		}
		if (mod.menuStyle) {
			if (HUD_LOOK.equals(mod.name)) {
				return stackH(10);
			}
			return stackH(1);
		}
		if (mod.timeout) {
			return stackH(2);
		}
		if (mod.feature == null) {
			return 0f;
		}
		return mod.feature.rows() * screen.clickSettingRow();
	}

	public static String display(String label) {
		if (label == null || label.isEmpty()) {
			return "";
		}
		StringBuilder out = new StringBuilder(label.length());
		boolean cap = true;
		for (int i = 0; i < label.length(); i++) {
			char c = label.charAt(i);
			if (Character.isWhitespace(c)) {
				cap = true;
				out.append(c);
				continue;
			}
			if (cap && Character.isLetter(c)) {
				out.append(Character.toUpperCase(c));
			} else {
				out.append(c);
			}
			cap = false;
		}
		return out.toString();
	}

	static String bindKey(int which) {
		StrayConfig config = StrayConfig.get();
		return switch (which) {
			case 3 -> config.openGuiKey;
			case 4 -> config.openLoadoutsKey;
			case 5 -> config.openWardrobeKey;
			case 7 -> config.openProfileKey;
			case 11 -> config.chatPeekKey;
			case 35 -> config.pastSalesKey;
			case 13 -> config.loadoutSwapKey;
			case 14 -> config.emptyVacuumKey;
			case 15 -> config.pestPlotKey;
			case 30 -> config.routeNextKey;
			case 31 -> config.routePrevKey;
			case 32 -> config.routeAddKey;
			case 16 -> config.freecamKey;
			case 17 -> config.editorKey;
			default -> "";
		};
	}

	/** Row height of the feature panels, refreshed whenever settings are measured or drawn. */
	private static float rowH = 16f;

	private static float stride() {
		return rowH;
	}

	private static void card(GuiGraphicsExtractor graphics, float x, float y, float w, float h, int fill) {
		card(graphics, x, y, w, h, fill, 1f);
	}

	private static void card(GuiGraphicsExtractor graphics, float x, float y, float w, float h, int fill, float shine) {
		float r = Math.min(CARD_R, Math.min(w, h) * 0.5f);
		ControlChrome.lens(graphics, x, y, w, h, r, shine);
		if ((fill & 0xFF000000) != 0) {
			GuiDraw.roundedFine(graphics, x, y, w, h, r, fill);
		}
	}

	private static boolean contains(double x, double y, float rx, float ry, float rw, float rh) {
		return x >= rx && y >= ry && x < rx + rw && y < ry + rh;
	}

	private static int hsb(float hue, float sat, float bri) {
		int sector = (int) (hue * 6f);
		float f = hue * 6f - sector;
		float p = bri * (1f - sat);
		float q = bri * (1f - f * sat);
		float t = bri * (1f - (1f - f) * sat);
		float r;
		float g;
		float b;
		switch (sector % 6) {
			case 0 -> { r = bri; g = t; b = p; }
			case 1 -> { r = q; g = bri; b = p; }
			case 2 -> { r = p; g = bri; b = t; }
			case 3 -> { r = p; g = q; b = bri; }
			case 4 -> { r = t; g = p; b = bri; }
			default -> { r = bri; g = p; b = q; }
		}
		return (Math.round(r * 255f) << 16) | (Math.round(g * 255f) << 8) | Math.round(b * 255f);
	}

	static String filterText() {
		return searchQuery;
	}

	static void searchBox(float x, float y, float w, float h) {
		searchX = x;
		searchY = y;
		searchW = w;
		searchH = h;
	}

	static double pointerX() {
		return pointerX;
	}

	static double pointerY() {
		return pointerY;
	}

	private static final java.util.Map<String, String> DESCRIPTIONS = java.util.Map.ofEntries(
		java.util.Map.entry("Star mobs", "Shows starred dungeon mobs: a glow, a haze that fills the mob, or a box."),
		java.util.Map.entry("Players", "Shows other players with a glow, a fill or a box, plus nametags and health bars."),
		java.util.Map.entry("Mobs", "Shows the mobs you pick in the Mobs category with a glow, a fill or a box, plus nametags and health bars."),
		java.util.Map.entry("Metal detector", "Marks the treasure in the Mines of Divan. Hold the metal detector and stand still for a moment; if several spots fit, stand still somewhere else to narrow it down."),
		java.util.Map.entry("Nucleus alerts", "Alerts for the Nucleus robot parts and the Mines of Divan tools."),
		java.util.Map.entry("Garden HUD", "Garden info on your HUD: the composter and crop fever."),
		java.util.Map.entry("Pests", "Highlights pests, alerts you when they spawn and shows when the next one can."),
		java.util.Map.entry("Hotbar", "A smooth slot change and the hotbar in Stray's look."),
		java.util.Map.entry("1.8 animations", "Sword blocking, skull holding, the backwards walk turn and hand-only bobbing the 1.8 way."),
		java.util.Map.entry("Slayer HUD", "Your slayer quest, boss health, bosses to the next level, profit, RNG meter and remaining kills."),
		java.util.Map.entry("Boss helpers", "Helpers for Sven Packmaster (T5), Voidgloom Seraph, Inferno Demonlord and Riftstalker Bloodfiend."),
		java.util.Map.entry("World tint", "Tints the world's lighting in a colour of your choice."),
		java.util.Map.entry("Skybox", "Recolours the sky, or swaps in the End sky."),
		java.util.Map.entry("Fog", "Custom fog colour and distance."),
		java.util.Map.entry("Aspect", "Stretches the view to another aspect ratio, like 4:3."),
		java.util.Map.entry("Motion blur", "Blurs the screen while you move and turn."),
		java.util.Map.entry("Schizophrenia", "Players near you stare at you, and now and then you hear and see things that are not there. Only on your screen."),
		java.util.Map.entry("Waypoints", "Boxes you place where you stand: the bottom at your feet, your own width, height, outline and colours. Saved per island."),
		java.util.Map.entry("Experiment solver", "Shows the next clicks in Chronomatron and Ultrasequencer, remembers Superpairs cards and can block wrong clicks. It never clicks for you, and steps aside while Auto experiments plays."),
		java.util.Map.entry("Space roof", "Every dungeon boss room and the Dungeon Hub get a night sky in your colour under their ceilings, fading back to the bricks at the edges. Only the look changes: the ceiling is still there."),
		java.util.Map.entry("Monochrome", "Blocks in black and white. Things in the splash colour, usable blocks and your own list stay in the accent colour, with their texture and lighting. Whole screen does items, menus and mobs too."),
		java.util.Map.entry("CS2 knife", "Replaces your sword with a CS2 knife, with skins, inspect and swing animations."),
		java.util.Map.entry("Held item", "A shader on the item in your hand."),
		java.util.Map.entry("Block outline", "A glowing outline on the block you look at."),
		java.util.Map.entry("Auto clicker", "Clicks for you while you hold the bind."),
		java.util.Map.entry("Kuudra GFS", "Kuudra: when the ballista is built, runs /gfs toxic arrow poison 32 to fill up from your sacks."),
		java.util.Map.entry("Build triggerbot", "Kuudra build: while you sneak next to an unfinished pile, it left clicks for you."),
		java.util.Map.entry("Supply triggerbot", "Kuudra supplies: when your rod's hook is in range of a supply, it reels in and throws the rod out again."),
		java.util.Map.entry(AUTO_CRIT, "M7 P2: when you let go of a Death Bow shot, swaps to a wither blade in your hotbar, then 1 tick later equips your Monster Hunter wardrobe set (or loadout) No tick delays: both right as the shot is let go."),
		java.util.Map.entry(AUTO_RAG, "M7 P5: after placing your relic, swaps to your Ragnarock and casts it once your crosshair is free, with Golden Dragon and your wardrobe set during the cast and Ender Dragon after, or your loadout after. Hotbar keys and scrolling are ignored until it says CASTING."),
		java.util.Map.entry("Party stats", "Shows the stats of whoever joins from the party finder, on a card and in chat: Catacombs, secrets, pets, armor and more. Pick what shows and which pets matter to you."),
		java.util.Map.entry("Auto leap", "F7/M7: leaps to the teammate you pick when a boss moment happens (crushes, P3 sections, I4, relic...). Silent menu, every step at tick start. Ported from quoi by jcnlk, used with permission."),
		java.util.Map.entry("Fast leap", "F7/M7: while holding a Spirit Leap, left click leaps to the teammate set for where you are in the fight. Ported from quoi by jcnlk, used with permission."),
		java.util.Map.entry("Etherwarp aim", "Sneak with an etherwarp item: the crosshair is pulled to your points for the room and it right clicks when it is on one. Edit mode: middle click a block to add or remove a point."),
		java.util.Map.entry("Terminal GUI", "F7 terminals in a clean window in the theme's look: only the slots left to click light up, and a click anywhere on one goes to that slot. Try it with /stray debug dev terminal."),
		java.util.Map.entry("Wither ESP", "Shows Maxor, Storm, Goldor and Necron in the floor 7 boss fight."),
		java.util.Map.entry("Wither door ESP", "A box with the world blurred inside it on closed wither and blood doors, in one colour without the key and another with it. Shows the doors your map shows, or all of them."),
		java.util.Map.entry("Secret waypoints", "NoammAddons' secret waypoints as boxes with the world blurred inside: every secret of the room you are in that you have not taken yet, each kind in its own colour."),
		java.util.Map.entry("Terminal highlight", "F7 phase 3: a glow on the command block of every terminal in your section that is not done yet, with its number above it. The Stand hitbox style only boxes the terminal's armor stand."),
		java.util.Map.entry("Auto hotbar", "A chat message you pick moves your mapped items into their hotbar slots. Swaps while your inventory is open (it can open and close it for you), or with Swap without inventory like NoammAddons did. Not in Stray Legit."),
		java.util.Map.entry("Auto pet", "A chat message you pick swaps to the pet you chose for it: opens /pets, clicks the pet and closes the menu. Open your pets menu once so it knows your pets. Not in Stray Legit."),
		java.util.Map.entry("Auto loadout", "A chat message you pick swaps to the loadout you chose for it: opens /loadouts, clicks the loadout and closes the menu. Waits its turn with Auto pet, Auto leap and Auto hotbar. Not in Stray Legit."),
		java.util.Map.entry("Run splits", "Dungeon splits HUD timed like NoammAddons: blood, portal, boss entry and each boss phase, in real time with the server-tick time in brackets and the lag, plus Overall and Estimated."),
		java.util.Map.entry("Block archer ultimate", "Playing archer on F7 or M7: the drop key does not use your ultimate in the boss fight until Storm's first lightning. Explosive Shot (Ctrl + drop) still works."),
		java.util.Map.entry("F7 titles", "Short titles in the F7 boss: crystals, wither phases, Storm's lightning timer and who did which terminal. Also shown over the leap menu."),
		java.util.Map.entry("Auto I4", "F7 fourth device, from NoammAddons: aims at each lit emerald and shoots it with your shortbow, pre-aims the predicted next one, then rod swap, mask swap and a leap on Noamm's timings. The aim glides at a steady speed set by your Attack Speed: even the longest move takes about one shot, so more Attack Speed is a faster sweep, and Aim speed scales it. It is read from the tab list when shown there, otherwise from the slider. Hold right click keeps the button down the whole time and times the shots by aiming; off, it clicks once per block. With Terror armor it aims only at the middle column, moving up and down. /stray i4test to try it anywhere."),
		java.util.Map.entry("Align triggerbot", "F7 arrow align: while you look at an arrow that is not right yet, it right clicks it with your delay until it is. Before phase 3 the first arrow you click stops one short so the device is not done early; after Goldor's first line it finishes that one too. Clicks go through the normal use key."),
		java.util.Map.entry("M4 Features", "Everything for the Thorn fight in one place: Spirit Bear timers and splits, mob highlight, waypoints, stun, titles, counters, decoy, tac, rabbits and clean-up. From BirdAddon."),
		java.util.Map.entry("Dungeon map", "NoammAddons' dungeon map in the theme's look: rooms, doors, checkmarks or names, and where your teammates are. Move and scale it in the HUD editor."),
		java.util.Map.entry("Trajectories", "Outlines the mobs your arrows would hit: all three Terminator arrows, shortbows at full power, other bows at their draw. As Mage in a dungeon with a sword, every mob your beam would pass through. Otherwise the mob in reach under your crosshair. Only draws. Blurry haze blurs the inside of the box in a colour of its own."),
		java.util.Map.entry("Salvation beam", "A beam in your colour when the Terminator's Salvation goes off: a bright core, a spiral around it and rings running out. Visual only."),
		java.util.Map.entry("Arrow hit sounds", "Swaps the arrow hit sound for one of Stray's own (bubble pop, soft click, chime, muted thud) or your own .wav or .mp3 from config/stray/hitsounds. Only your speakers change."),
		java.util.Map.entry("Hide vanilla glow", "Hides the glowing outline the server puts on players and mobs. Stray's own glow still shows, in its own colour."),
		java.util.Map.entry("Hit flash", "A hit mob flashes in your accent colour and fades back smoothly, instead of the red tint. Visual only."),
		java.util.Map.entry("Kill burst", "When a mob dies, rings and shards burst out of it in your accent colour. Visual only."),
		java.util.Map.entry("Swing trail", "A thin ribbon in your accent colour follows your blade while you swing, in first person. It only draws; your swing is untouched."),
		java.util.Map.entry("Lag tracker", "Tells your party when the server stops for longer than you pick ({time} in the message is the seconds), and how much time the run lost to lag when it ends."),
		java.util.Map.entry("Player size", "Makes players wider, taller, deeper or upside down, like NoammAddons' custom sizes. Client side, only you see it."),
		java.util.Map.entry("Leap menu", "Spirit Leap as four big panels, optionally showing what each teammate sees. Leap logic from NoammAddons."),
		java.util.Map.entry("Watermark", "The Stray watermark in a corner of the screen."),
		java.util.Map.entry("Music", "What is playing right now, with controls. Can share each new song in party chat."),
		java.util.Map.entry("Picture in picture", "A small second view of the world."),
		java.util.Map.entry("Collection tracker", "HUD with one of your collections, counting live. Pick it with /stray collection <name> [goal]. With a goal it also shows what is left, the rate per hour and the time to go. Items that go into your sacks only count live with SkyBlock's sack messages turned on."),
		java.util.Map.entry("Raw mats", "Tracks raw materials you gather. Set it with /st rawmats <item> [count]; the count can be a sum like 5*64. Count ones you have takes finished ones you already own off the goal."),
		java.util.Map.entry("Pristine procs", "Coins and gems burst out of the block on a PRISTINE proc, with what it is worth. Sounds get higher with procs in a row. Your own sounds and pictures can be used. From Kamie's GlassAddons."),
		java.util.Map.entry("Proc tracker", "How often each size of PRISTINE proc and Gemstone Spread happen, gemstones mined and what the procs were worth. From Kamie's GlassAddons."),
		java.util.Map.entry("Forge recipes", "Shows how many of each forge ingredient you have: in the tooltip of every recipe, and in a panel beside the one you picked. Forge times also show when they are done on your clock. Counts your inventory and sacks only, not the ender chest or backpacks."),
		java.util.Map.entry("Forge planner", "Forge items you want (/forgecraft add <item> [count], where the count can be a sum like 5*2) broken down into the materials you need, with what you have, and each forge step with its forge time."),
		java.util.Map.entry("Inventory", "Your inventory on the HUD."),
		java.util.Map.entry("Custom title", "Changes the game window's title."),
		java.util.Map.entry("Scoreboard", "Stray's restyled sidebar, as a box or as a slim strip at the top of the screen. The box can hide the title, the website link, the date and more."),
		java.util.Map.entry("Custom crosshair", "Your own crosshair in place of the game's: draw it pixel by pixel, with size, opacity, outline and mirroring. Also /stray crosshair."),
		java.util.Map.entry("HUD glow", "A soft glow behind Stray's HUD elements, with your own colour, size and strength. Turn it off for single elements in the HUD editor."),
		java.util.Map.entry("Player HUD", "Your SkyBlock stats as single elements: health, defense, mana, overflow, vitality, effective HP, speed, armor stacks and skill XP. Place and scale each one in the HUD editor."),
		java.util.Map.entry("Recent lobby", "Joining a server you were on in the last 10 minutes says so in chat, with its id and how long ago you last joined it."),
		java.util.Map.entry("Hide lobby ID", "Hides the lobby id after the date on the SkyBlock scoreboard, with or without Stray's scoreboard."),
		java.util.Map.entry("Hide boss bar", "Hides the boss bar at the top of the screen, except in a dungeon boss fight."),
		java.util.Map.entry("Positions", "Position alerts and position messages: boxes you place in a boss room. A title and/or chat line says \"Mage is at <name>\" when a teammate gets to one, and your own party message is sent when you do. Open Edit positions, /posalert or /posmsg to place them, also outside a run."),
		java.util.Map.entry("Break progress", "Shows on the block you're mining how far it's broken, in percent."),
		java.util.Map.entry("Mining HUDs", "Every mining HUD in one place: commissions and ability cooldown, Scatha timer, Forge planner (/forgecraft), crystals, and the Crystal Hollows map. Pick which ones show in its settings."),
		java.util.Map.entry("Commission ESP", "Highlights the titanium and gemstones your open commissions need."),
		java.util.Map.entry("Corpse ESP", "Glacite Mineshafts: boxes and labels on every Lapis, Tungsten, Umber and Vanguard corpse, by type; greyed out once you loot it."),
		java.util.Map.entry("Gemstone ESP", "Highlights the gemstones you pick, each in its own colour. \"Only for my commission\" shows just the ones your unfinished commissions ask for, like Onyx for the Onyx Gemstone Collector in the Glacite Tunnels. It reads the Commissions widget in the tab list."),
		java.util.Map.entry("CH waypoints", "Waypoints for the Crystal Hollows."),
		java.util.Map.entry("Commissions", "Highlights finished commissions in the Commissions menu and updates the mining HUD from it; auto claim with a 2-3 tick delay (full edition)."),
		java.util.Map.entry("Routes", "Ordered waypoints per island: follow them in order with a line to the next one. /stray route to make and edit them."),
		java.util.Map.entry("Powder Mining", "Highlights powder chests. The HUD shows powder per hour and what is left until powder stops giving SkyBlock XP."),
		java.util.Map.entry("CH map", "A map of the Crystal Hollows."),
		java.util.Map.entry("Scatha timer", "Times Scatha and worm spawns."),
		java.util.Map.entry("Yaw / Pitch", "Shows your yaw and pitch for farming."),
		java.util.Map.entry("Garden plots", "A quick plot overview on the Garden."),
		java.util.Map.entry("Lasso", "Shows the lasso's pull bar and reels in for you."),
		java.util.Map.entry("Auto excavator", "Fossil Excavator: digs the tile most likely to hold the fossil until it is out, then spends the charges left on loot. Turn off Go for fossils to only dig random tiles. Keep digging also starts, closes and reopens it until you are out of Suspicious Scrap. Stop and Stop after are next to the menu."),
		java.util.Map.entry("Auto DNA", "Solves the DNA puzzle."),
		java.util.Map.entry("Experiments", "Solves the experimentation table."),
		java.util.Map.entry("Diana", "Mythological Ritual: the Sphinx solver (the right answer in green, click any answer to send it; Auto answer sends it for you in the full edition). From SBO."),
		java.util.Map.entry("HOTM helper", "Look only, it never clicks. Record your Heart of the Mountain tree as named presets (scroll through the tree while recording), pick one, and every perk that differs is marked in the menu: U to unlock, the level to upgrade to, On/Off to toggle, ! when it is higher than the preset. The panel lists everything left to do."),
		java.util.Map.entry("HotM optimizer", "Look only, it never clicks. In the Heart of the Mountain menu, pick what you want to do (commissions, gemstones, gold, powder and more) and every perk worth leveling shows the level to go for with the powder you have. Scroll through the tree once so it can be read. For your real stats, hold your drill and open your SkyBlock stats once, or show them in the tab list."),
		java.util.Map.entry("Shortcuts", "Your own short commands: /alias runs any command you set. Also /stray shortcuts."),
		java.util.Map.entry("Command keys", "Bind a key or mouse button to run a command. Also /stray keys."),
		java.util.Map.entry("Auto harp", "Plays the song on Melody's Harp or a Personal Harp, timed to your ping. From HateFrance."),
		java.util.Map.entry("Loadouts", "Equipment loadouts: swap keys (Swap A/B/C) and, with Custom GUI, a cleaner loadouts menu with slot keys."),
		java.util.Map.entry("Wardrobe", "Wardrobe: with Custom GUI, a cleaner wardrobe menu with slot keys."),
		java.util.Map.entry("Profile viewer", "Look at anyone's SkyBlock profile."),
		java.util.Map.entry("Themed boss bar", "Draws the boss bars in Stray's style."),
		java.util.Map.entry("Pets menu", "Your pets as cards with their level and progress in place of Hypixel's pets menu, your summoned pet turning on its card. Type to search the page. Every click is that click in Hypixel's menu. Not in Stray Legit."),
		java.util.Map.entry("Storage overlay", "Shows every ender chest and backpack page at once when you open storage. Right-click a page name to rename it. Storage menu slots shows the menu's own ender chest and backpack slots beside your inventory, to open a page or put backpacks in. Big open page shows the page you pick large in the middle; click beside it to put it away."),
		java.util.Map.entry("Lowest BIN", "Adds the cheapest BIN on the auction house to the bottom of an item's lore, matched on enchants, stars, skins, gems, recombs and pet level. With no exact match it shows the average of recent sales instead. Prices from Coflnet, cached for 5 minutes. Look only."),
		java.util.Map.entry("Auction total", "Beside your Manage Auctions menu: the coins you'd claim if all your auctions sold, after the claim tax, with what is ready to claim and what is still listed. Expired auctions aren't counted, co-op ones are listed apart. Look only."),
		java.util.Map.entry("Auction and bazaar search", "A search window in place of the sign: suggestions with prices while you type, click one to search it. Stars, master stars and max level pets can be set any time and are added to what you click. /stray ah and /stray bz open it anywhere, which needs a Booster Cookie."),
		java.util.Map.entry("Talisman guide", "Beside your accessory bag: missing accessories, upgrades and recombobulators left, with the lowest BIN and the magical power each gives, best value first. Flip through every page of the bag once and it knows what you have, no API needed. Max tiers only leaves out the steps on the way to the best one. Click a row to search the auction house for it."),
		java.util.Map.entry("Dungeon speed", "Beside the Accessory Bag Thaumaturgy and Stats Tuning menus: your speed at the start of a dungeon and with blessings. The panel says which Hypixel menus to open once so it can read your speed."),
		java.util.Map.entry("Container value", "What everything in the open chest, ender chest, backpack or bag is worth, in a list on its left you can scroll. Counts enchants, stars, gems, drill and rod parts, skins, dyes, runes, and pets by XP, held item and skin. Hover a row for its breakdown. Look only."),
		java.util.Map.entry("Storage preview", "Preview storage pages without opening them."),
		java.util.Map.entry("Themed GUIs", "Stray's look for chest menus, and styles for item tooltips."),
		java.util.Map.entry("Themed chat", "Stray's look for chat, with a typing bar that grows as you type, your own message speed and a tint."),
		java.util.Map.entry("Compact chat", "Shorter chat. Stack messages: a repeated message replaces the old copy and counts up (2), (3)..., like Patcher. Stash pickups: stash spam in one line. NPC chat: shorter NPC lines. Chest loot: the boxed chest-loot message as one line with the rewards in its hover; Hide junk chests leaves out chests below a powder amount whose other loot is only junk: rough/flawed gemstones, oil barrels, gold/diamond essence, Treasurite, Wishing Compass, Ascension Rope, Sludge Juice, Yoggie or goblin eggs."),
		java.util.Map.entry("Chat filter", "Hide chat messages that fully match one of your regexes (Blade Addons). Also /stray filter."),
		java.util.Map.entry("No cursor reset", "Keeps the cursor where it was between menus."),
		java.util.Map.entry("Global IRC", "Chat with other Stray users."),
		java.util.Map.entry("Command rings", "Rings on the ground that run a command when you walk in."),
		java.util.Map.entry("Movement rings", "Movement guide rings (unfinished)."),
		java.util.Map.entry("Accent", "The accent colour of every Stray menu, the title screen background and the outlines."),
		java.util.Map.entry("Main menu", "Stray's title screen in place of Minecraft's. Pick its layout (Window, Molten, Cards), its background and how it comes in (Off, Fade, Slide, Cascade) in Look."),
		java.util.Map.entry("Button textures", "Minecraft's buttons, sliders, text fields and menu backgrounds in the Stray look."),
		java.util.Map.entry(HUD_LOOK, "Menu size, layout (one window or a panel per category), theme, accent colour, corners, density, motion, glass (menus and HUD panels), the HUD font and the main menu's layout, background and animation."),
		java.util.Map.entry("Customize item", "Rename and restyle your items, client side."),
		java.util.Map.entry("Visual words", "Shows your own text in place of any text: chat, items, menus, the scoreboard, nametags, titles. Color codes work (&6). Also /stray words. Client side."),
		java.util.Map.entry("Nick hider", "Shows a different name for you, and can show every other player under a made-up name too: chat, tab, nametags, scoreboard, titles, the leap menu. Client side."),
		java.util.Map.entry("Skin", "A skin only you see, from a PNG on your computer."),
		java.util.Map.entry("Slayer alerts", "Boss soon, wrong quest, cocoon, kill times and personal bests."),
		java.util.Map.entry("Slayer ESP", "Highlights your boss, mini-bosses, egg sacs and valuable drops."),
		java.util.Map.entry("Slayer cleanup", "Hides clutter while you slay, such as the lasers and flying heads of other people's Voidglooms. Yours always stay.")
	);

	/** One line on what a module does, shown under its settings. */
	static String description(Mod mod) {
		return mod == null ? "" : DESCRIPTIONS.getOrDefault(mod.name, "");
	}

	static boolean moduleHasSettings(Mod mod) {
		return mod.feature != null
			|| mod.parts != null
			|| mod.timeout
			|| mod.menuStyle
			|| CUSTOMIZE.equals(mod.name)
			|| CS2.equals(mod.name)
			|| "Custom title".equals(mod.name);
	}

	static float moduleSettingsHeight(StrayScreen screen, Mod mod) {
		rowH = screen.clickSettingRow();
		if ("Custom title".equals(mod.name)) {
			return stride();
		}
		return settingsFull(screen, mod);
	}

	static void drawModuleSettings(
		StrayScreen screen,
		GuiGraphicsExtractor graphics,
		Font font,
		int mouseX,
		int mouseY,
		Mod mod,
		float x,
		float y,
		float w
	) {
		rowH = screen.clickSettingRow();
		if ("Custom title".equals(mod.name)) {
			drawButton(screen, graphics, font, x, y, w, "Edit title", () -> {
				Minecraft client = Minecraft.getInstance();
				if (client != null) {
					client.gui.setScreen(new CustomTitleScreen(client.gui.screen()));
				}
			});
			return;
		}
		if (CUSTOMIZE.equals(mod.name)) {
			drawCustomize(screen, graphics, font, x, y, w);
			return;
		}
		if (CS2.equals(mod.name)) {
			drawCs2(screen, graphics, font, x, y, w);
			return;
		}
		if (mod.menuStyle) {
			drawHud(screen, graphics, font, x, y, w);
			return;
		}
		if (mod.timeout) {
			drawTimeout(screen, graphics, font, x, y, w);
			return;
		}
		if (mod.parts != null) {
			drawGroup(screen, graphics, font, mouseX, mouseY, mod, x, y, w);
			return;
		}
		if (mod.feature != null) {
			screen.clickVisuals(mod.kind);
			screen.clickSettings(graphics, font, mouseX, mouseY, x, y, w, mod.feature);
		}
	}

	/** Modules Stray Legit leaves out: they automate input or are the loadouts / wardrobe menus. */
	private static final java.util.Set<String> LEGIT_REMOVED = java.util.Set.of(
		"Auto clicker", "Experiments", "Loadouts", "Wardrobe", "Pets menu", "Auto DNA",
		"Command rings", "Movement rings", "Align triggerbot", "Auto I4", "Wither door ESP", "Secret waypoints", "Terminal GUI", "Hitboxes", "Etherwarp aim", "Auto leap", "Fast leap", "Auto rag", "Auto crit",
		"Build triggerbot", "Supply triggerbot", "Auto excavator"
	);

	/**
	 * The module list is the same until the config object is swapped (load, reset): its entries
	 * only hold getters and setters on that object. Built once per config instead of on every
	 * call (the ArrayList HUD asks ten times a second).
	 */
	private static List<Mod> modulesCache;
	private static StrayConfig modulesFor;
	private static Object modulesSlayer;

	private static String modulesLook = "";

	static List<Mod> modules() {
		StrayConfig config = StrayConfig.get();
		List<Mod> cached = modulesCache;
		String look = Looks.current();
		if (cached != null && modulesFor == config && modulesSlayer == config.slayer && look.equals(modulesLook)) {
			return cached;
		}
		List<Mod> all = allModules();
		// Shadow's accent, opacity and blur don't exist in the other themes; theirs are on Look.
		all.removeIf(mod -> "Accent".equals(mod.name));
		if (dev.stray.Edition.LEGIT) {
			List<Mod> kept = new ArrayList<>(all.size());
			for (Mod mod : all) {
				if (!LEGIT_REMOVED.contains(mod.name)) {
					kept.add(mod);
				}
			}
			all = kept;
		}
		all = java.util.Collections.unmodifiableList(all);
		modulesFor = config;
		modulesSlayer = config.slayer;
		modulesLook = look;
		modulesCache = all;
		return all;
	}

	private static List<Mod> allModules() {
		StrayConfig config = StrayConfig.get();
		List<Mod> mods = new ArrayList<>();
		mods.add(mod(LEAP, "Dungeons", StrayScreen.Feature.LEAP_MENU, null, () -> config.leapMenuEnabled, v -> config.leapMenuEnabled = v, true, false));
		mods.add(mod("Positions", "Dungeons", StrayScreen.Feature.POSITION_ALERTS, null, () -> config.positionAlerts, v -> config.positionAlerts = v, true, false));
		mods.add(mod("Lag tracker", "Dungeons", StrayScreen.Feature.LAG_TRACKER, null, () -> config.lagTracker, v -> config.lagTracker = v, true, false));
		mods.add(mod(TERMINALS, "Dungeons", StrayScreen.Feature.TERMINALS, null, () -> config.terminalGuiEnabled, v -> config.terminalGuiEnabled = v, true, false));
		mods.add(mod(MAP, "Dungeons", StrayScreen.Feature.DUNGEON_MAP, null, () -> config.dungeonMapEnabled, v -> config.dungeonMapEnabled = v, true, false));
		mods.add(mod(TITLES, "Dungeons", StrayScreen.Feature.F7_TITLES, null, () -> config.f7TitlesEnabled, v -> config.f7TitlesEnabled = v, true, false));
		mods.add(mod("Run splits", "Dungeons", StrayScreen.Feature.RUN_SPLITS, null, () -> config.runSplits, v -> config.runSplits = v, true, false));
		mods.add(mod("Terminal highlight", "Dungeons", StrayScreen.Feature.TERM_HIGHLIGHT, null, () -> config.terminalHighlight, v -> config.terminalHighlight = v, true, false));
		mods.add(mod("Block archer ultimate", "Dungeons", null, null, () -> config.archerUltBlock, v -> config.archerUltBlock = v, true, false));
		mods.add(mod("P3 start timer", "Dungeons", StrayScreen.Feature.P3_START, null, () -> config.p3StartTimer, v -> config.p3StartTimer = v, true, false));
		mods.add(mod(ALIGN, "Dungeons", StrayScreen.Feature.ALIGN_BOT, null, () -> config.alignTriggerbot, v -> config.alignTriggerbot = v, true, false));
		mods.add(mod("Auto I4", "Dungeons", StrayScreen.Feature.AUTO_I4, null, () -> config.autoI4, v -> config.autoI4 = v, true, false));
		mods.add(mod("Hitboxes", "Dungeons", StrayScreen.Feature.SECRET_HITBOXES, null, () -> config.secretHitboxes, v -> config.secretHitboxes = v, true, false));
		mods.add(mod(ETHERWARP_AIM, "Dungeons", StrayScreen.Feature.ETHERWARP_AIM, null, () -> config.etherwarpAim, v -> config.etherwarpAim = v, true, false));
		mods.add(mod(AUTO_LEAP, "Dungeons", StrayScreen.Feature.AUTO_LEAP, null, () -> config.autoLeap, v -> config.autoLeap = v, true, false));
		mods.add(mod(FAST_LEAP, "Dungeons", StrayScreen.Feature.FAST_LEAP, null, () -> config.fastLeap, v -> config.fastLeap = v, true, false));
		mods.add(mod(AUTO_RAG, "Dungeons", StrayScreen.Feature.AUTO_RAG, null, () -> config.autoRag, v -> config.autoRag = v, true, false));
		mods.add(mod(AUTO_CRIT, "Dungeons", StrayScreen.Feature.AUTO_CRIT, null, () -> config.autoCrit, v -> config.autoCrit = v, true, false));
		mods.add(mod("Party stats", "Dungeons", StrayScreen.Feature.PARTY_STATS, null, () -> config.partyFinderStats, v -> config.partyFinderStats = v, true, false));

		mods.add(mod("M4 Features", "Dungeons", StrayScreen.Feature.M4_ALL, null, () -> config.m4.enabled, v -> config.m4.enabled = v, true, false));

		addSlayer(mods, config);

		// Every mining HUD in one module; each still has its own toggle in its settings.
		mods.add(mod("Mining HUDs", "Mining", StrayScreen.Feature.MINING, null, () -> config.miningHuds, v -> config.miningHuds = v, true, false));
		mods.add(mod("Forge recipes", "Mining", null, null, () -> config.forgeOwned, v -> config.forgeOwned = v, true, false));
		mods.add(mod("HOTM helper", "Mining", null, null, () -> config.hotmHelper, v -> config.hotmHelper = v, true, false));
		mods.add(mod("HotM optimizer", "Mining", null, null, () -> config.hotmOptimizer, v -> config.hotmOptimizer = v, true, false));
		mods.add(mod("Break progress", "Mining", null, null, () -> config.breakProgress, v -> config.breakProgress = v, true, false));
		mods.add(mod("Commissions", "Mining", StrayScreen.Feature.COMMISSIONS, null, () -> config.commissions, v -> config.commissions = v, true, false));
		mods.add(mod("Auto excavator", "Mining", StrayScreen.Feature.AUTO_EXCAVATOR, null, () -> config.autoExcavator, v -> config.autoExcavator = v, true, false));
		mods.add(mod("CH waypoints", "Mining", StrayScreen.Feature.CRYSTAL, null, () -> config.crystalHollowsWaypoints, v -> config.crystalHollowsWaypoints = v, true, false));
		mods.add(mod("Powder Mining", "Mining", StrayScreen.Feature.CHEST, null, () -> config.powderMiningEnabled, v -> config.powderMiningEnabled = v, true, false));
		mods.add(mod("Pristine procs", "Mining", StrayScreen.Feature.FX_PROCS, null, () -> config.miningFx.funPristine, v -> config.miningFx.funPristine = v, true, false));
		mods.add(mod("Proc tracker", "Mining", StrayScreen.Feature.FX_TRACKER, null, () -> config.miningFx.trackerHud, v -> config.miningFx.trackerHud = v, true, false));
		mods.add(mod("Metal detector", "Mining", StrayScreen.Feature.METAL, null, () -> config.metalDetectorSolver, v -> config.metalDetectorSolver = v, true, false));
		mods.add(group("Nucleus alerts", "Mining",
			part("Robot parts", null, null, () -> config.nucleusAlertParts, v -> config.nucleusAlertParts = v),
			part("Divan tools", null, null, () -> config.nucleusAlertTools, v -> config.nucleusAlertTools = v)));

		mods.add(mod("Yaw / Pitch", "Farming", StrayScreen.Feature.FARMING, null, () -> config.farmingYawPitch, v -> config.farmingYawPitch = v, true, false));
		mods.add(group("Garden HUD", "Farming",
			part("Composter", null, null, () -> config.composterHudEnabled, v -> config.composterHudEnabled = v),
			part("Crop fever", null, null, () -> config.cropFeverHudEnabled, v -> config.cropFeverHudEnabled = v)));
		mods.add(mod("Garden plots", "Farming", StrayScreen.Feature.PLOTS, null, () -> config.gardenPlotsWidget, v -> config.gardenPlotsWidget = v, true, false));
		mods.add(group("Pests", "Farming",
			part("ESP", StrayScreen.Feature.PEST, null, () -> config.pestEspEnabled, v -> config.pestEspEnabled = v),
			part("Alert", StrayScreen.Feature.PEST_ALERT, null, () -> config.pestAlert, v -> config.pestAlert = v),
			part("Cooldown", StrayScreen.Feature.PEST_COOLDOWN, null, () -> config.pestCooldownHudEnabled, v -> config.pestCooldownHudEnabled = v)));
		mods.add(mod("Auto DNA", "Farming", StrayScreen.Feature.AUTO_DNA, null, () -> config.autoDnaEnabled, v -> config.autoDnaEnabled = v, true, false));

		mods.add(mod("Lasso", "Farming", null, null, () -> config.lassoDisplay, v -> config.lassoDisplay = v, true, false));

		mods.add(mod("Kuudra GFS", "Combat", null, null, () -> config.kuudraGfs, v -> config.kuudraGfs = v, true, false));
		mods.add(mod("Build triggerbot", "Combat", null, null, () -> config.kuudraBuildTriggerbot, v -> config.kuudraBuildTriggerbot = v, true, false));
		mods.add(mod("Supply triggerbot", "Combat", null, null, () -> config.kuudraSupplyTriggerbot, v -> config.kuudraSupplyTriggerbot = v, true, false));
		mods.add(mod("Diana", "Combat", StrayScreen.Feature.DIANA, null, () -> config.diana, v -> config.diana = v, true, false));
		mods.add(mod("World tint", "World", StrayScreen.Feature.WORLD, null, () -> config.worldTintEnabled, v -> config.worldTintEnabled = v, true, false));
		mods.add(mod("Skybox", "World", StrayScreen.Feature.SKY, null, () -> config.skyTintEnabled, v -> config.skyTintEnabled = v, true, false));
		mods.add(mod("Fog", "World", StrayScreen.Feature.FOG, null, () -> config.fogEnabled, v -> config.fogEnabled = v, true, false));
		mods.add(mod("Aspect", "World", StrayScreen.Feature.VIEW, null, () -> config.aspectEnabled, v -> config.aspectEnabled = v, true, false));
		mods.add(mod("Waypoints", "World", StrayScreen.Feature.WAYPOINTS, null, () -> config.waypoints, v -> config.waypoints = v, true, false));
		mods.add(mod("Routes", "World", StrayScreen.Feature.ROUTES, null, () -> config.routes, v -> config.routes = v, true, false));
		mods.add(mod("Schizophrenia", "World", StrayScreen.Feature.SCHIZOPHRENIA, null, () -> config.schizophrenia, v -> config.schizophrenia = v, true, false));
		mods.add(mod("Space roof", "World", StrayScreen.Feature.SPACE_ROOF, null, () -> config.spaceRoof, v -> config.spaceRoof = v, true, false));
		mods.add(mod("Monochrome", "World", StrayScreen.Feature.MONOCHROME, null, () -> config.monochrome, v -> config.monochrome = v, true, false));
		mods.add(mod("Motion blur", "World", StrayScreen.Feature.MOTION, null, () -> config.motionBlurEnabled, v -> config.motionBlurEnabled = v, true, false));
		mods.add(mod("Block outline", "World", StrayScreen.Feature.BLOCK, null, () -> config.blockOutlineGlow, v -> config.blockOutlineGlow = v, true, false));
		mods.add(group("Hotbar", "HUD",
			part("Smooth slot change", StrayScreen.Feature.SMOOTH_HOTBAR, null, () -> config.smoothHotbar, v -> config.smoothHotbar = v),
			part("Themed", null, null, () -> config.themedHotbar, v -> config.themedHotbar = v)));
		mods.add(mod("Held item", "World", StrayScreen.Feature.HELD_ITEM, null, () -> config.heldItemShaderEnabled, v -> config.heldItemShaderEnabled = v, true, false));
		mods.add(mod(CS2, "World", null, null, () -> config.cs2KnifeEnabled, v -> config.cs2KnifeEnabled = v, true, false));
		mods.add(group("1.8 animations", "World",
			part("Sword block", null, null, () -> config.fakeSwordBlock, v -> config.fakeSwordBlock = v),
			part("Skull hold", null, null, () -> config.legacySkullHold, v -> config.legacySkullHold = v),
			part("Backwards walk", null, null, () -> config.legacyBackwardsWalk, v -> config.legacyBackwardsWalk = v),
			part("Hand-only bobbing", null, null, () -> config.handOnlyBobbing, v -> config.handOnlyBobbing = v)));
		mods.add(mod("Command rings", "World", StrayScreen.Feature.RINGS, null, () -> config.commandRingsEnabled, v -> config.commandRingsEnabled = v, true, false));

		mods.add(group("Players", "ESP",
			part("ESP", StrayScreen.Feature.PLAYER_ESP, EntityKind.PLAYER, () -> config.playerVisuals.styles() != 0, config.playerVisuals::setOn),
			part("Nametags", StrayScreen.Feature.NAMETAGS, EntityKind.PLAYER, () -> config.playerVisuals.nametagsEnabled, v -> config.playerVisuals.nametagsEnabled = v),
			part("Own nametag", null, null, () -> config.nametagSelf, v -> config.nametagSelf = v),
			part("Health bar", StrayScreen.Feature.HEALTH, EntityKind.PLAYER, () -> config.playerVisuals.healthEnabled, v -> config.playerVisuals.healthEnabled = v)));
		mods.add(group("Mobs", "ESP",
			part("ESP", StrayScreen.Feature.MOB_ESP, EntityKind.MOB, () -> config.mobVisuals.styles() != 0, config.mobVisuals::setOn),
			part("Nametags", StrayScreen.Feature.NAMETAGS, EntityKind.MOB, () -> config.mobVisuals.nametagsEnabled, v -> config.mobVisuals.nametagsEnabled = v),
			part("Health bar", StrayScreen.Feature.HEALTH, EntityKind.MOB, () -> config.mobVisuals.healthEnabled, v -> config.mobVisuals.healthEnabled = v)));
		mods.add(mod("Star mobs", "ESP", StrayScreen.Feature.STAR_ESP, null, () -> config.starVisuals.styles() != 0, config.starVisuals::setOn, true, false));
		mods.add(mod("Wither ESP", "ESP", StrayScreen.Feature.WITHER_ESP, null, () -> config.witherVisuals.styles() != 0, config.witherVisuals::setOn, true, false));
		mods.add(mod("Wither door ESP", "ESP", StrayScreen.Feature.DOOR_ESP, null, () -> config.doorEsp, v -> config.doorEsp = v, true, false));
		mods.add(mod("Secret waypoints", "ESP", StrayScreen.Feature.SECRET_WAYPOINTS, null, () -> config.secretWaypoints, v -> config.secretWaypoints = v, true, false));
		mods.add(mod("Commission ESP", "ESP", StrayScreen.Feature.TITANIUM, null, () -> config.titaniumEsp, v -> config.titaniumEsp = v, true, false));
		mods.add(mod("Corpse ESP", "ESP", StrayScreen.Feature.CORPSE_ESP, null, () -> config.corpseEsp, v -> config.corpseEsp = v, true, false));
		mods.add(mod("Gemstone ESP", "ESP", StrayScreen.Feature.GEMSTONE, null, () -> config.gemstoneEsp, v -> config.gemstoneEsp = v, true, false));

		mods.add(mod("Watermark", "HUD", StrayScreen.Feature.WATERMARK, null, () -> config.watermarkEnabled, v -> config.watermarkEnabled = v, true, false));
		mods.add(mod("Music", "HUD", StrayScreen.Feature.MUSIC, null, () -> config.musicHudEnabled, v -> config.musicHudEnabled = v, true, false));
		mods.add(mod("Picture in picture", "HUD", StrayScreen.Feature.PIP, null, () -> config.pipEnabled, v -> config.pipEnabled = v, true, false));
		mods.add(mod("Collection tracker", "HUD", null, null, () -> config.collectionHud, v -> config.collectionHud = v, true, false));
		mods.add(mod("Raw mats", "HUD", StrayScreen.Feature.RAWMATS, null, () -> config.rawmatsHudEnabled, v -> config.rawmatsHudEnabled = v, true, false));
		mods.add(mod("Inventory", "HUD", StrayScreen.Feature.INVENTORY, null, () -> config.inventoryHudEnabled, v -> config.inventoryHudEnabled = v, true, false));
		mods.add(mod("Custom title", "HUD", null, null, () -> config.customTitleEnabled, v -> config.customTitleEnabled = v, false, false));
		mods.add(mod("Scoreboard", "HUD", StrayScreen.Feature.SCOREBOARD, null, () -> config.hudScoreboard, v -> config.hudScoreboard = v, true, false));
		mods.add(mod("Custom crosshair", "HUD", StrayScreen.Feature.CROSSHAIR, null, () -> config.crosshairEnabled, v -> config.crosshairEnabled = v, true, false));
		mods.add(mod("HUD glow", "HUD", StrayScreen.Feature.HUD_GLOW, null, () -> config.hudGlow, v -> config.hudGlow = v, true, false));
		mods.add(mod("Player HUD", "HUD", StrayScreen.Feature.PLAYER_HUD, null, () -> config.playerHudEnabled, v -> config.playerHudEnabled = v, true, false));
		mods.add(mod("Hide lobby ID", "HUD", null, null, () -> config.hideLobbyId, v -> config.hideLobbyId = v, true, false));
		mods.add(mod("Recent lobby", "HUD", null, null, () -> config.recentLobby, v -> config.recentLobby = v, true, false));
		mods.add(mod("Themed boss bar", "HUD", StrayScreen.Feature.THEMED_BOSS_BAR, null, () -> config.themedBossBar, v -> config.themedBossBar = v, true, false));
		mods.add(mod("Hide boss bar", "HUD", null, null, () -> config.hideBossBar, v -> config.hideBossBar = v, true, false));

		mods.add(mod("Themed chat", "Chat", StrayScreen.Feature.THEMED_CHAT, null, () -> config.themedChatEnabled, v -> config.themedChatEnabled = v, true, false));
		mods.add(mod("Chat filter", "Chat", StrayScreen.Feature.CHAT_FILTER, null, () -> config.chatFilterEnabled, v -> config.chatFilterEnabled = v, true, false));
		mods.add(group("Compact chat", "Chat",
			part("Stack messages", StrayScreen.Feature.CHAT_STACK, null, () -> config.chatStack, v -> config.chatStack = v),
			part("Stash pickups", null, null, () -> config.stashChatCompact, v -> config.stashChatCompact = v),
			part("NPC chat", null, null, () -> config.npcChatClean, v -> config.npcChatClean = v),
			part("Chest loot", StrayScreen.Feature.CHEST_LOOT, null, () -> config.compactChestChat, v -> config.compactChestChat = v)));
		mods.add(mod("Global IRC", "Chat", null, null, () -> config.strayIrcEnabled, v -> config.strayIrcEnabled = v, true, false));

		mods.add(mod("Experiments", "Menus", StrayScreen.Feature.AUTO_EXPERIMENTS, null, () -> config.autoExperimentsEnabled, v -> config.autoExperimentsEnabled = v, true, false));
		mods.add(mod("Experiment solver", "Menus", StrayScreen.Feature.EXPERIMENT_SOLVER, null, () -> config.experimentSolver, v -> config.experimentSolver = v, true, false));
		mods.add(mod("Loadouts", "Menus", StrayScreen.Feature.LOADOUTS, null, () -> config.loadoutsEnabled, v -> config.loadoutsEnabled = v, true, false));
		mods.add(mod("Wardrobe", "Menus", StrayScreen.Feature.WARDROBE, null, () -> config.wardrobeEnabled, v -> config.wardrobeEnabled = v, true, false));
		mods.add(mod("Profile viewer", "Menus", null, null, () -> config.profileViewerEnabled, v -> config.profileViewerEnabled = v, true, false));
		mods.add(mod("Pets menu", "Menus", null, null, () -> config.petsMenu, v -> config.petsMenu = v, true, false));
		mods.add(mod("Storage overlay", "Menus", StrayScreen.Feature.STORAGE_OVERLAY, null, () -> config.storageOverlay, v -> config.storageOverlay = v, true, false));
		mods.add(mod("Lowest BIN", "Menus", StrayScreen.Feature.LOWEST_BIN, null, () -> config.lowestBinLore, v -> config.lowestBinLore = v, true, false));
		mods.add(mod("Container value", "Menus", StrayScreen.Feature.CONTAINER_VALUE, null, () -> config.containerValue, v -> config.containerValue = v, true, false));
		mods.add(mod("Auction total", "Menus", null, null, () -> config.auctionTotal, v -> config.auctionTotal = v, true, false));
		mods.add(mod("Auction and bazaar search", "Menus", null, null, () -> config.marketSearch, v -> config.marketSearch = v, true, false));
		mods.add(mod("Talisman guide", "Menus", StrayScreen.Feature.TALISMAN_GUIDE, null, () -> config.talismanGuide, v -> config.talismanGuide = v, true, false));
		mods.add(mod("Dungeon speed", "Menus", null, null, () -> config.dungeonStats, v -> config.dungeonStats = v, true, false));
		mods.add(mod("Storage preview", "Menus", null, null, () -> config.storagePreviewEnabled, v -> config.storagePreviewEnabled = v, true, false));
		mods.add(mod("Themed GUIs", "Menus", StrayScreen.Feature.THEMED_GUIS, null, () -> config.themedGuisEnabled, v -> config.themedGuisEnabled = v, true, false));
		mods.add(mod("No cursor reset", "Menus", null, null, () -> config.noCursorReset, v -> config.noCursorReset = v, true, true));

		if (!dev.stray.Edition.LEGIT) {
			mods.add(mod("Auto harp", "Menus", StrayScreen.Feature.AUTO_HARP, null, () -> config.autoHarp, v -> config.autoHarp = v, true, false));
			mods.add(mod("Auto hotbar", "Player", StrayScreen.Feature.AUTO_HOTBAR, null, () -> config.autoHotbar, v -> config.autoHotbar = v, true, false));
			mods.add(mod("Auto pet", "Player", StrayScreen.Feature.AUTO_PET, null, () -> config.autoPet, v -> config.autoPet = v, true, false));
			mods.add(mod("Auto loadout", "Player", StrayScreen.Feature.AUTO_LOADOUT, null, () -> config.autoLoadout, v -> config.autoLoadout = v, true, false));
		}
		mods.add(new Mod(CUSTOMIZE, "Player", null, null, () -> true, v -> { }, false, false, false, true, null));
		mods.add(hold("Cosmetics", "Player", StrayScreen.Feature.COSMETICS));
		mods.add(mod("Nick hider", "Player", StrayScreen.Feature.NICK, null, () -> config.nickEnabled, v -> config.nickEnabled = v, true, false));
		mods.add(mod("Visual words", "Player", StrayScreen.Feature.VISUAL_WORDS, null, () -> config.visualWordsEnabled, v -> config.visualWordsEnabled = v, true, false));
		mods.add(mod("Skin", "Player", StrayScreen.Feature.SKIN, null, () -> config.skinEnabled, v -> config.skinEnabled = v, true, false));
		mods.add(mod("Player size", "Player", StrayScreen.Feature.PLAYER_SIZE, null, () -> config.playerSize, v -> config.playerSize = v, true, false));
		if (!dev.stray.Edition.LEGIT) {
			mods.add(mod("Trajectories", "Player", StrayScreen.Feature.TRAJECTORIES, null, () -> config.trajectories, v -> config.trajectories = v, true, false));
		}
		mods.add(mod("Salvation beam", "Player", StrayScreen.Feature.SALVATION_BEAM, null, () -> config.salvationBeam, v -> config.salvationBeam = v, true, false));
		mods.add(mod("Arrow hit sounds", "Player", StrayScreen.Feature.HIT_SOUNDS, null, () -> config.arrowHitSound, v -> config.arrowHitSound = v, true, false));
		mods.add(mod("Swing trail", "Player", StrayScreen.Feature.SWING_TRAIL, null, () -> config.swingTrail, v -> config.swingTrail = v, true, false));
		mods.add(mod("Hide vanilla glow", "ESP", null, null, () -> config.hideVanillaGlow, v -> config.hideVanillaGlow = v, true, false));
		mods.add(mod("Hit flash", "Player", StrayScreen.Feature.HIT_FLASH, null, () -> config.hitFlash, v -> config.hitFlash = v, true, false));
		mods.add(mod("Kill burst", "Player", StrayScreen.Feature.KILL_BURST, null, () -> config.killBurst, v -> config.killBurst = v, true, false));
		mods.add(mod("Auto clicker", "Player", StrayScreen.Feature.AUTO_CLICKER, null, () -> config.autoClickerEnabled, v -> config.autoClickerEnabled = v, true, false));

		mods.add(hold("Accent", "Client", StrayScreen.Feature.ACCENT));
		mods.add(hold("Shortcuts", "Client", StrayScreen.Feature.SHORTCUTS));
		mods.add(hold("Command keys", "Client", StrayScreen.Feature.COMMAND_KEYS));
		mods.add(new Mod(HUD_LOOK, "Client", null, null, () -> true, v -> { }, false, false, true, true, null));
		mods.add(mod("Main menu", "Client", null, null, () -> config.strayMainMenu, v -> config.strayMainMenu = v, true, false));
		mods.add(mod("Button textures", "Client", null, null, () -> config.strayButtons, v -> config.strayButtons = v, true, false));
		return mods;
	}

	private static void addSlayer(List<Mod> mods, StrayConfig config) {
		var s = config.slayer;
		mods.add(group("Slayer HUD", "Slayer",
			part("Quest and boss", StrayScreen.Feature.SLAYER_HUD, null, () -> s.hud, v -> s.hud = v),
			part("Level progress", StrayScreen.Feature.SLAYER_LEVEL, null, () -> s.level, v -> s.level = v),
			part("Profit", StrayScreen.Feature.SLAYER_PROFIT, null, () -> s.profit, v -> s.profit = v),
			part("RNG meter", StrayScreen.Feature.SLAYER_RNG, null, () -> s.rng, v -> s.rng = v),
			part("Remaining kills", StrayScreen.Feature.SLAYER_KILLS, null, () -> s.kills, v -> s.kills = v)));
		mods.add(mod("Slayer alerts", "Slayer", StrayScreen.Feature.SLAYER_ALERTS, null, () -> s.alerts, v -> s.alerts = v, true, false));
		mods.add(mod("Slayer ESP", "Slayer", StrayScreen.Feature.SLAYER_ESP, null, () -> s.esp, v -> s.esp = v, true, false));
		mods.add(group("Boss helpers", "Slayer",
			part("Sven Packmaster", StrayScreen.Feature.SLAYER_WOLF, null, () -> s.wolf, v -> s.wolf = v),
			part("Voidgloom", StrayScreen.Feature.SLAYER_VOID, null, () -> s.voidgloom, v -> s.voidgloom = v),
			part("Inferno", StrayScreen.Feature.SLAYER_INFERNO, null, () -> s.inferno, v -> s.inferno = v),
			part("Bloodfiend", StrayScreen.Feature.SLAYER_VAMPIRE, null, () -> s.bloodfiend, v -> s.bloodfiend = v)));
		mods.add(mod("Slayer cleanup", "Slayer", StrayScreen.Feature.SLAYER_CLEANUP, null, () -> s.cleanup, v -> s.cleanup = v, true, false));
	}

	private static Mod mod(
		String name,
		String column,
		StrayScreen.Feature feature,
		EntityKind kind,
		BooleanSupplier on,
		Consumer<Boolean> set,
		boolean list,
		boolean timeout
	) {
		return mod(name, column, feature, kind, on, set, list, timeout, false);
	}

	private static Mod mod(
		String name,
		String column,
		StrayScreen.Feature feature,
		EntityKind kind,
		BooleanSupplier on,
		Consumer<Boolean> set,
		boolean list,
		boolean timeout,
		boolean menuStyle
	) {
		return new Mod(name, column, feature, kind, on, set, list, timeout, menuStyle, false, null);
	}

	private static Mod hold(String name, String column, StrayScreen.Feature feature) {
		return hold(name, column, feature, () -> true);
	}

	private static Mod hold(String name, String column, StrayScreen.Feature feature, BooleanSupplier on) {
		return new Mod(name, column, feature, null, on, v -> {
		}, false, false, false, true, null);
	}

	record Mod(
		String name,
		String column,
		StrayScreen.Feature feature,
		EntityKind kind,
		BooleanSupplier on,
		Consumer<Boolean> set,
		boolean list,
		boolean timeout,
		boolean menuStyle,
		boolean hold,
		List<Part> parts
	) {
	}

	/** One switch inside a grouped module, with that feature's settings under it while it's on. */
	record Part(String label, StrayScreen.Feature feature, EntityKind kind, BooleanSupplier on, Consumer<Boolean> set) {
	}

	private static Part part(String label, StrayScreen.Feature feature, EntityKind kind, BooleanSupplier on, Consumer<Boolean> set) {
		return new Part(label, feature, kind, on, set);
	}

	/**
	 * Several related features as one module. It counts as on while any part is; switching it off
	 * turns every part off, switching it on turns on the first part.
	 */
	private static Mod group(String name, String column, Part... parts) {
		List<Part> list = List.of(parts);
		BooleanSupplier on = () -> {
			for (Part part : list) {
				if (part.on().getAsBoolean()) {
					return true;
				}
			}
			return false;
		};
		Consumer<Boolean> set = v -> {
			if (v) {
				list.get(0).set().accept(true);
			} else {
				for (Part part : list) {
					part.set().accept(false);
				}
			}
		};
		return new Mod(name, column, null, null, on, set, true, false, false, false, list);
	}

	/** Indent of a part's own settings under its switch. */
	private static final float PART_INDENT = 8f;

	private static float groupHeight(StrayScreen screen, Mod mod) {
		int rows = 0;
		for (Part part : mod.parts()) {
			rows++;
			if (part.feature() != null && part.on().getAsBoolean()) {
				rows += part.feature().rows();
			}
		}
		return rows * screen.clickSettingRow();
	}

	private static void drawGroup(StrayScreen screen, GuiGraphicsExtractor graphics, Font font, int mouseX, int mouseY, Mod mod, float x, float y, float w) {
		for (Part part : mod.parts()) {
			boolean on = part.on().getAsBoolean();
			y = drawChoice(screen, graphics, font, x, y, w, part.label(), on, () -> {
				part.set().accept(!part.on().getAsBoolean());
				UnloadState.markDirty();
			});
			if (on && part.feature() != null) {
				screen.clickVisuals(part.kind());
				screen.clickSettings(graphics, font, mouseX, mouseY, x + PART_INDENT, y, w - PART_INDENT, part.feature());
				y += part.feature().rows() * screen.clickSettingRow();
			}
		}
	}
}
