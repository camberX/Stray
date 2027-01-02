package dev.stray.client.ui;

import dev.stray.Edition;
import dev.stray.client.config.ConfigStore;
import dev.stray.client.config.EntityKind;
import dev.stray.client.config.SlayerSettings;
import dev.stray.client.config.StrayConfig;
import dev.stray.client.render.TitleBackdrop;
import dev.stray.client.ui.StrayScreen.Feature;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

import static java.util.Map.entry;

/**
 * The click GUI's modules, categories and per-module settings. {@link PanelMenu} and {@link UidMenu} draw the
 * menu itself; this class holds what it shows and the settings widgets it reuses.
 */
public final class ClickGui {
	static final String[] ORDER = {"Dungeons", "Slayer", "Combat", "Mining", "Farming", "World", "ESP", "Mobs", "HUD", "Chat", "Menus", "Player", "Keys", "Configs", "Client"};
	static final int[] BIND_WHICH = Edition.LEGIT
		? new int[] {3, 7, 11, 17}
		: new int[] {3, 4, 13, 5, 7, 11, 14, 16, 17};
	static final String[] BIND_LABEL = Edition.LEGIT
		? new String[] {"Open menu", "Profile", "Chat peek", "World editor"}
		: new String[] {"Open menu", "Loadouts", "Swap loadouts", "Wardrobe", "Profile", "Chat peek", "Empty bag", "Freecam", "World editor"};

	private static double pointerX;
	private static double pointerY;
	private static String searchQuery = "";
	private static boolean searchFocused;
	private static final float[] searchBox = new float[4];
	private static String mobQuery = "";
	private static boolean mobSearchFocused;
	private static final float[] mobSearchBox = new float[4];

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

	static final TextKeys.Field CONFIG_FIELD = new TextKeys.Field("click-config-name", () -> configName, v -> configName = v, ConfigStore.MAX_NAME);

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
		setBox(configBox, x, y, w, h);
	}

	static boolean configContains(double x, double y) {
		return contains(configBox, x, y);
	}

	/** Puts a config's name in the field to rename it. */
	static void startRename(String name) {
		configRenaming = name;
		configName = name;
		focusConfig();
	}

	/** Save (or rename) with what the field says; returns the config's name when it worked. */
	static String commitConfig() {
		String name = ConfigStore.clean(configName);
		String from = configRenaming;
		String error = from != null ? ConfigStore.rename(from, name) : ConfigStore.save(name);
		if (error != null) {
			note(error, true);
			return null;
		}
		note((from != null ? "Renamed to " : "Saved ") + name, false);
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
		return contains(mobSearchBox, x, y);
	}

	static String mobQuery() {
		return mobQuery;
	}

	static void mobSearchBox(float x, float y, float w, float h) {
		setBox(mobSearchBox, x, y, w, h);
	}

	static boolean searchContains(double x, double y) {
		return contains(searchBox, x, y);
	}

	static void rightClick(double x, double y) {
		if (ClassicMenu.active()) {
			ClassicMenu.rightClick(x, y);
			return;
		}
		SignatureMenu.rightClick(x, y);
	}

	static boolean scroll(double x, double y, double wheel) {
		if (ClassicMenu.active()) {
			return ClassicMenu.scroll(x, y, wheel);
		}
		return SignatureMenu.scroll(x, y, wheel);
	}

	// ------------------------------------------------------------------ settings that are not a feature's

	private static final String CUSTOMIZE = "Customize item";
	private static final String CS2 = "CS2 knife";
	static final String HUD_LOOK = "Look";
	private static final String CUSTOM_TITLE = "Custom title";
	private static final String NO_CURSOR_RESET = "No cursor reset";
	private static final String[] LAYOUTS = {"Window", "List"};
	private static final int[] TIMEOUTS = {50, 100, 150, 300, 500, 1000};

	/** Rows of the modules below that draw their own settings, 0 for all others. */
	private static int ownRows(Mod mod) {
		return switch (mod.name) {
			case CUSTOM_TITLE, CS2 -> 1;
			case CUSTOMIZE, NO_CURSOR_RESET -> 2;
			case HUD_LOOK -> 10;
			default -> 0;
		};
	}

	private static void drawOwnRows(StrayScreen screen, Mod mod) {
		switch (mod.name) {
			case CUSTOM_TITLE -> screen.screenAction("Edit title", CustomTitleScreen::new);
			case CS2 -> screen.screenAction("Choose knife & skin", Cs2KnifeScreen::new);
			case CUSTOMIZE -> {
				screen.clickAction("Edit held item", CustomizeScreen::openForHeld);
				screen.clickAction("Reset held item", CustomizeScreen::resetHeld);
			}
			case NO_CURSOR_RESET -> {
				screen.toggle("Skip leap menus", StrayConfig.get().noCursorResetSkipLeap, v -> StrayConfig.get().noCursorResetSkipLeap = !StrayConfig.get().noCursorResetSkipLeap);
				screen.cycle("Timeout", () -> StrayConfig.get().noCursorResetTimeout + "ms", () -> {
					int now = StrayConfig.get().noCursorResetTimeout;
					int next = TIMEOUTS[0];
					for (int i = 0; i < TIMEOUTS.length; i++) {
						if (TIMEOUTS[i] == now) {
							next = TIMEOUTS[(i + 1) % TIMEOUTS.length];
						}
					}
					StrayConfig.get().noCursorResetTimeout = next;
				});
			}
			case HUD_LOOK -> drawLook(screen);
			default -> {
			}
		}
	}

	private static void drawLook(StrayScreen screen) {
		StrayConfig config = StrayConfig.get();
		// Every Stray menu's size, on top of the window-height sizing (MenuScale).
		screen.dropdown("click/gui-scale", "GUI scale", MenuScale.LABELS, MenuScale.index(), MenuScale::set);
		screen.dropdown("click/stray-layout", "Layout", LAYOUTS, Math.max(0, Math.min(1, config.strayLayout)), i -> StrayConfig.get().strayLayout = i);
		screen.dropdown("click/stray-theme", "Theme", SignatureLook.THEMES, config.strayTheme, SignatureLook::theme);
		screen.accentRow();
		screen.dropdown("click/stray-corners", "Corners", SignatureLook.CORNERS, config.strayCorners, i -> {
			StrayConfig.get().strayCorners = i;
			SignatureLook.sync();
		});
		screen.dropdown("click/hud-font", "HUD font", MenuFont.HUD_FONTS, config.hudFont, i -> {
			StrayConfig.get().hudFont = i;
			MenuFont.hudFontChanged();
		});
		screen.dropdown("click/stray-density", "Density", SignatureLook.DENSITIES, config.strayDensity, i -> StrayConfig.get().strayDensity = i);
		// The window rising in, the gliding marker, rows coming in, springy switches: all off.
		screen.toggle("Reduce motion", config.exReduceMotion, v -> StrayConfig.get().exReduceMotion = !StrayConfig.get().exReduceMotion);
		// See-through windows with the world frosted behind them; 0 is solid.
		screen.stepSlider("Glass", config.strayGlass == 0 ? "Off" : config.strayGlass + "%", config.strayGlass, 0, 100, 5, i -> StrayConfig.get().strayGlass = i);
		screen.dropdown("click/main-menu-layout", "Main menu", StrayTitleScreen.LAYOUTS,
			Math.max(0, Math.min(StrayTitleScreen.LAYOUTS.length - 1, config.mainMenuLayout)), StrayTitleScreen::pickLayout);
		screen.dropdown("click/main-menu-bg", "Main menu background", TitleBackdrop.BACKGROUNDS,
			Math.max(0, Math.min(TitleBackdrop.BACKGROUNDS.length - 1, config.mainMenuBackground)), i -> StrayConfig.get().mainMenuBackground = i);
		screen.dropdown("click/main-menu-anim", "Main menu animation", StrayTitleScreen.ANIMATIONS,
			Math.max(0, Math.min(StrayTitleScreen.ANIMATIONS.length - 1, config.mainMenuAnimation)), i -> StrayConfig.get().mainMenuAnimation = i);
		screen.clickAction("HUD Editor", () -> Minecraft.getInstance().gui.setScreen(new HudEditorScreen()));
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
	}

	public static String display(String label) {
		if (label == null || label.isEmpty()) {
			return "";
		}
		StringBuilder out = new StringBuilder(label.length());
		boolean cap = true;
		for (int i = 0; i < label.length(); i++) {
			char c = label.charAt(i);
			out.append(cap && Character.isLetter(c) ? Character.toUpperCase(c) : c);
			cap = Character.isWhitespace(c);
		}
		return out.toString();
	}

	static String bindKey(int which) {
		StrayConfig config = StrayConfig.get();
		return switch (which) {
			case 1 -> config.autoClickerLeftKey;
			case 2 -> config.autoClickerRightKey;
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
			case 33 -> config.dianaWarpKey;
			case 16 -> config.freecamKey;
			case 17 -> config.editorKey;
			default -> which >= StrayScreen.SLOT_BIND ? config.menuSlotKey(which - StrayScreen.SLOT_BIND) : "";
		};
	}

	private static void setBox(float[] box, float x, float y, float w, float h) {
		box[0] = x;
		box[1] = y;
		box[2] = w;
		box[3] = h;
	}

	private static boolean contains(float[] box, double x, double y) {
		return x >= box[0] && y >= box[1] && x < box[0] + box[2] && y < box[1] + box[3];
	}

	static String filterText() {
		return searchQuery;
	}

	static void searchBox(float x, float y, float w, float h) {
		setBox(searchBox, x, y, w, h);
	}

	static double pointerX() {
		return pointerX;
	}

	static double pointerY() {
		return pointerY;
	}

	private static final Map<String, String> DESCRIPTIONS = Map.ofEntries(
		entry("Star mobs", "Shows starred dungeon mobs: a glow, a haze that fills the mob, or a box."),
		entry("Players", "Shows other players with a glow, a fill or a box, plus nametags and health bars."),
		entry("Mobs", "Shows the mobs you pick in the Mobs category with a glow, a fill or a box, plus nametags and health bars."),
		entry("Metal detector", "Marks the treasure in the Mines of Divan. Hold the metal detector and stand still for a moment; if several spots fit, stand still somewhere else to narrow it down."),
		entry("Nucleus alerts", "Alerts for the Nucleus robot parts and the Mines of Divan tools."),
		entry("Garden HUD", "Garden info on your HUD: the composter and crop fever."),
		entry("Pests", "Highlights pests, alerts you when they spawn and shows when the next one can."),
		entry("Hotbar", "A smooth slot change and the hotbar in Stray's look."),
		entry("1.8 animations", "Sword blocking, skull holding, the backwards walk turn and hand-only bobbing the 1.8 way."),
		entry("Slayer HUD", "Your slayer quest, boss health, bosses to the next level, profit, RNG meter and remaining kills."),
		entry("Boss helpers", "Helpers for Sven Packmaster (T5), Voidgloom Seraph, Inferno Demonlord and Riftstalker Bloodfiend."),
		entry("World tint", "Tints the world's lighting in a colour of your choice."),
		entry("Skybox", "Recolours the sky, or swaps in the End sky."),
		entry("Fog", "Custom fog colour and distance."),
		entry("Aspect", "Stretches the view to another aspect ratio, like 4:3."),
		entry("Motion blur", "Blurs the screen while you move and turn."),
		entry("Schizophrenia", "Players near you stare at you, and now and then you hear and see things that are not there. Only on your screen."),
		entry("Waypoints", "Boxes you place where you stand: the bottom at your feet, your own width, height, outline and colours. Saved per island."),
		entry("Experiment solver", "Shows the next clicks in Chronomatron and Ultrasequencer, remembers Superpairs cards and can block wrong clicks. It never clicks for you, and steps aside while Auto experiments plays."),
		entry("Space roof", "Every dungeon boss room and the Dungeon Hub get a night sky in your colour under their ceilings, fading back to the bricks at the edges. Only the look changes: the ceiling is still there."),
		entry("Monochrome", "Blocks in black and white. Things in the splash colour, usable blocks and your own list stay in the accent colour, with their texture and lighting. Whole screen does items, menus and mobs too."),
		entry("CS2 knife", "Replaces your sword with a CS2 knife, with skins, inspect and swing animations."),
		entry("Held item", "A shader on the item in your hand."),
		entry("Block outline", "A glowing outline on the block you look at."),
		entry("Auto clicker", "Clicks for you while you hold the bind."),
		entry("Kuudra GFS", "Kuudra: when the ballista is built, runs /gfs toxic arrow poison 32 to fill up from your sacks."),
		entry("Build triggerbot", "Kuudra build: while you sneak next to an unfinished pile, it left clicks for you."),
		entry("Supply triggerbot", "Kuudra supplies: when your rod's hook is in range of a supply, it reels in and throws the rod out again."),
		entry("Auto rend (WIP)", "Kuudra: after you throw the Bonemerang, it right clicks your sword, swaps the loadout, then rends with your Rend bow as the bone hits on its way back. Changing slot yourself stops it."),
		entry("Auto crit", "M7 P2: when you let go of a Death Bow shot, swaps to a wither blade in your hotbar, then 1 tick later equips your Monster Hunter wardrobe set (or loadout) No tick delays: both right as the shot is let go."),
		entry("Auto rag", "M7 P5: after placing your relic, swaps to your Ragnarock and casts it once your crosshair is free, with Golden Dragon and your wardrobe set during the cast and Ender Dragon after, or your loadout after. Hotbar keys and scrolling are ignored until it says CASTING."),
		entry("Party stats", "Shows the stats of whoever joins from the party finder, on a card and in chat: Catacombs, secrets, pets, armor and more. Pick what shows and which pets matter to you."),
		entry("Auto leap", "F7/M7: leaps to the teammate you pick when a boss moment happens (crushes, P3 sections, I4, relic...). Silent menu, every step at tick start. Ported from quoi by jcnlk, used with permission."),
		entry("Fast leap", "F7/M7: while holding a Spirit Leap, left click leaps to the teammate set for where you are in the fight. Ported from quoi by jcnlk, used with permission."),
		entry("Etherwarp aim", "Sneak with an etherwarp item: the crosshair is pulled to your points for the room and it right clicks when it is on one. Edit mode: middle click a block to add or remove a point."),
		entry("Terminal GUI", "F7 terminals in a clean window in the theme's look: only the slots left to click light up, and a click anywhere on one goes to that slot. Try it with /stray debug dev terminal."),
		entry("Wither door ESP", "A box with the world blurred inside it on closed wither and blood doors, in one colour without the key and another with it. Shows the doors your map shows, or all of them."),
		entry("Secret waypoints", "NoammAddons' secret waypoints as boxes with the world blurred inside: every secret of the room you are in that you have not taken yet, each kind in its own colour."),
		entry("Terminal highlight", "F7 phase 3: a glow on the command block of every terminal in your section that is not done yet, with its number above it. The Stand hitbox style only boxes the terminal's armor stand."),
		entry("Auto hotbar", "A chat message you pick moves your mapped items into their hotbar slots. Swaps while your inventory is open (it can open and close it for you), or with Swap without inventory like NoammAddons did. Not in Stray Legit."),
		entry("Auto pet", "A chat message you pick swaps to the pet you chose for it: opens /pets, clicks the pet and closes the menu. Open your pets menu once so it knows your pets. Not in Stray Legit."),
		entry("Auto loadout", "A chat message you pick swaps to the loadout you chose for it: opens /loadouts, clicks the loadout and closes the menu. Waits its turn with Auto pet, Auto leap and Auto hotbar. Not in Stray Legit."),
		entry("Run splits", "Dungeon splits HUD timed like NoammAddons: blood, portal, boss entry and each boss phase, in real time with the server-tick time in brackets and the lag, plus Overall and Estimated."),
		entry("F7 titles", "Short titles in the F7 boss: crystals, wither phases, Storm's lightning timer and who did which terminal. Also shown over the leap menu."),
		entry("Auto I4", "F7 fourth device, from NoammAddons: aims at each lit emerald and shoots it with your shortbow, pre-aims the predicted next one, then rod swap, mask swap and a leap on Noamm's timings. The aim glides at a steady speed set by your Attack Speed: even the longest move takes about one shot, so more Attack Speed is a faster sweep, and Aim speed scales it. It is read from the tab list when shown there, otherwise from the slider. Hold right click keeps the button down the whole time and times the shots by aiming; off, it clicks once per block. With Terror armor it aims only at the middle column, moving up and down. /stray i4test to try it anywhere."),
		entry("Align triggerbot", "F7 arrow align: while you look at an arrow that is not right yet, it right clicks it with your delay until it is. Before phase 3 the first arrow you click stops one short so the device is not done early; after Goldor's first line it finishes that one too. Clicks go through the normal use key."),
		entry("M4 Features", "Everything for the Thorn fight in one place: Spirit Bear timers and splits, mob highlight, waypoints, stun, titles, counters, decoy, tac, rabbits and clean-up. From BirdAddon."),
		entry("Dungeon map", "NoammAddons' dungeon map in the theme's look: rooms, doors, checkmarks or names, and where your teammates are. Move and scale it in the HUD editor."),
		entry("Trajectories", "Outlines the mobs your arrows would hit: all three Terminator arrows, shortbows at full power, other bows at their draw. As Mage in a dungeon with a sword, every mob your beam would pass through. Otherwise the mob in reach under your crosshair. Only draws. Blurry haze blurs the inside of the box in a colour of its own."),
		entry("Salvation beam", "A beam in your colour when the Terminator's Salvation goes off: a bright core, a spiral around it and rings running out. Visual only."),
		entry("Arrow hit sounds", "Swaps the arrow hit sound for one of Stray's own (bubble pop, soft click, chime, muted thud) or your own .wav or .mp3 from config/stray/hitsounds. Only your speakers change."),
		entry("Hide vanilla glow", "Hides the glowing outline the server puts on players and mobs. Stray's own glow still shows, in its own colour."),
		entry("Hit flash", "A hit mob flashes in your accent colour and fades back smoothly, instead of the red tint. Visual only."),
		entry("Kill burst", "When a mob dies, rings and shards burst out of it in your accent colour. Visual only."),
		entry("Swing trail", "A thin ribbon in your accent colour follows your blade while you swing, in first person. It only draws; your swing is untouched."),
		entry("Lag tracker", "Tells your party when the server stops for longer than you pick ({time} in the message is the seconds), and how much time the run lost to lag when it ends."),
		entry("Player size", "Makes players wider, taller, deeper or upside down, like NoammAddons' custom sizes. Client side, only you see it."),
		entry("Leap menu", "Spirit Leap as four big panels, optionally showing what each teammate sees. Leap logic from NoammAddons."),
		entry("Watermark", "The Stray watermark in a corner of the screen."),
		entry("Music", "What is playing right now, with controls. Can share each new song in party chat."),
		entry("Picture in picture", "A small second view of the world."),
		entry("Raw mats", "Tracks raw materials you gather. Set it with /st rawmats <item> [count]; the count can be a sum like 5*64. Count ones you have takes finished ones you already own off the goal."),
		entry("Pristine procs", "Coins and gems burst out of the block on a PRISTINE proc, with what it is worth. Sounds get higher with procs in a row. Your own sounds and pictures can be used. From Kamie's GlassAddons."),
		entry("Proc tracker", "How often each size of PRISTINE proc and Gemstone Spread happen, gemstones mined and what the procs were worth. From Kamie's GlassAddons."),
		entry("Forge recipes", "Shows how many of each forge ingredient you have: in the tooltip of every recipe, and in a panel beside the one you picked. Forge times also show when they are done on your clock. Counts your inventory and sacks only, not the ender chest or backpacks."),
		entry("Inventory", "Your inventory on the HUD."),
		entry("Custom title", "Changes the game window's title."),
		entry("Scoreboard", "Stray's restyled sidebar, as a box or as a slim strip at the top of the screen. The box can hide the title, the website link, the date and more."),
		entry("Custom crosshair", "Your own crosshair in place of the game's: draw it pixel by pixel, with size, opacity, outline and mirroring. Also /stray crosshair."),
		entry("HUD glow", "A soft glow behind Stray's HUD elements, with your own colour, size and strength. Turn it off for single elements in the HUD editor."),
		entry("Player HUD", "Your SkyBlock stats as single elements: health, defense, mana, overflow, vitality, effective HP, speed, armor stacks and skill XP. Place and scale each one in the HUD editor."),
		entry("Recent lobby", "Joining a server you were on in the last 10 minutes says so in chat, with its id and how long ago you last joined it."),
		entry("Hide lobby ID", "Hides the lobby id after the date on the SkyBlock scoreboard, with or without Stray's scoreboard."),
		entry("Hide boss bar", "Hides the boss bar at the top of the screen, except in a dungeon boss fight."),
		entry("Positions", "Position alerts and position messages: boxes you place in a boss room. A title and/or chat line says \"Mage is at <name>\" when a teammate gets to one, and your own party message is sent when you do. Open Edit positions, /posalert or /posmsg to place them, also outside a run."),
		entry("Break progress", "Shows on the block you're mining how far it's broken, in percent."),
		entry("Mineshaft party", "Chats and warps by itself, which Hypixel does not allow: use at your own risk. In a Glacite Mineshaft it asks the party who is ready and warps them in once all said r. Saying p in party chat makes you leave and get invited back."),
		entry("Corpse profit", "Glacite Mineshafts: what each corpse you loot was worth, minus its key, in chat (hover it for the loot) and as a running total on your HUD."),
		entry("Mining HUDs", "Every mining HUD in one place: commissions and ability cooldown, Scatha timer, Forge planner (/forgecraft), crystals, and the Crystal Hollows map. Pick which ones show in its settings."),
		entry("Commission ESP", "Highlights the titanium and gemstones your open commissions need."),
		entry("Corpse ESP", "Glacite Mineshafts: boxes and labels on every Lapis, Tungsten, Umber and Vanguard corpse, by type; greyed out once you loot it."),
		entry("Gemstone ESP", "Highlights the gemstones you pick, each in its own colour. \"Only for my commission\" shows just the ones your unfinished commissions ask for, like Onyx for the Onyx Gemstone Collector in the Glacite Tunnels. It reads the Commissions widget in the tab list."),
		entry("CH waypoints", "Waypoints for the Crystal Hollows."),
		entry("Commissions", "Highlights finished commissions in the Commissions menu and updates the mining HUD from it; auto claim with a 2-3 tick delay (full edition)."),
		entry("Routes", "Ordered waypoints per island: follow them in order with a line to the next one. /stray route to make and edit them."),
		entry("Powder Mining", "Highlights powder chests. The HUD shows powder per hour and what is left until powder stops giving SkyBlock XP."),
		entry("Yaw / Pitch", "Shows your yaw and pitch for farming."),
		entry("Garden plots", "A quick plot overview on the Garden."),
		entry("Lasso", "Shows the lasso's pull bar and reels in for you."),
		entry("Auto excavator", "Fossil Excavator: digs the tile most likely to hold the fossil until it is out, then spends the charges left on loot. Turn off Go for fossils to only dig random tiles. Keep digging also starts, closes and reopens it until you are out of Suspicious Scrap. Stop and Stop after are next to the menu."),
		entry("Auto DNA", "Solves the DNA puzzle."),
		entry("Experiments", "Solves the experimentation table."),
		entry("Diana", "Mythological Ritual: the Sphinx solver (the right answer in green, click any answer to send it; Auto answer sends it for you in the full edition). From SBO."),
		entry("HOTM helper", "Look only, it never clicks. Record your Heart of the Mountain tree as named presets (scroll through the tree while recording), pick one, and every perk that differs is marked in the menu: U to unlock, the level to upgrade to, On/Off to toggle, ! when it is higher than the preset. The panel lists everything left to do."),
		entry("Shortcuts", "Your own short commands: /alias runs any command you set. Also /stray shortcuts."),
		entry("Command keys", "Bind a key or mouse button to run a command. Also /stray keys."),
		entry("Auto harp", "Plays the song on Melody's Harp or a Personal Harp, timed to your ping. From HateFrance."),
		entry("Loadouts", "Equipment loadouts: swap keys (Swap A/B/C) and, with Custom GUI, a cleaner loadouts menu with slot keys."),
		entry("Wardrobe", "Wardrobe: with Custom GUI, a cleaner wardrobe menu with slot keys."),
		entry("Profile viewer", "Look at anyone's SkyBlock profile."),
		entry("Themed boss bar", "Draws the boss bars in Stray's style."),
		entry("Storage overlay", "Shows every ender chest and backpack page at once when you open storage. Right-click a page name to rename it. Storage menu slots shows the menu's own ender chest and backpack slots beside your inventory, to open a page or put backpacks in. Big open page shows the page you pick large in the middle; click beside it to put it away."),
		entry("Lowest BIN", "Adds the cheapest BIN on the auction house to the bottom of an item's lore, matched on enchants, stars, skins, gems, recombs and pet level. With no exact match it shows the average of recent sales instead. Prices from Coflnet, cached for 5 minutes. Look only."),
		entry("Auction total", "Beside your Manage Auctions menu: the coins you'd claim if all your auctions sold, after the claim tax, with what is ready to claim and what is still listed. Expired auctions aren't counted, co-op ones are listed apart. Look only."),
		entry("Talisman guide", "Beside your accessory bag: missing accessories, upgrades and recombobulators left, with the lowest BIN and the magical power each gives, best value first. Flip through every page of the bag once and it knows what you have, no API needed. Max tiers only leaves out the steps on the way to the best one. Click a row to search the auction house for it."),
		entry("Container value", "What everything in the open chest, ender chest, backpack or bag is worth, in a list on its left you can scroll. Counts enchants, stars, gems, drill and rod parts, skins, dyes, runes, and pets by XP, held item and skin. Hover a row for its breakdown. Look only."),
		entry("Storage preview", "Preview storage pages without opening them."),
		entry("Themed GUIs", "Stray's look for chest menus, and styles for item tooltips."),
		entry("Themed chat", "Stray's look for chat, with a typing bar that grows as you type, your own message speed and a tint."),
		entry("Compact chat", "Shorter chat. Stack messages: a repeated message replaces the old copy and counts up (2), (3)..., like Patcher. Stash pickups: stash spam in one line. NPC chat: shorter NPC lines. Chest loot: the boxed chest-loot message as one line with the rewards in its hover; Hide junk chests leaves out chests below a powder amount whose other loot is only junk: rough/flawed gemstones, oil barrels, gold/diamond essence, Treasurite, Wishing Compass, Ascension Rope, Sludge Juice, Yoggie or goblin eggs."),
		entry("Chat filter", "Hide chat messages that fully match one of your regexes (Blade Addons). Also /stray filter."),
		entry("No cursor reset", "Keeps the cursor where it was between menus."),
		entry("Global IRC", "Chat with other Stray users."),
		entry("Command rings", "Rings on the ground that run a command when you walk in."),
		entry("Main menu", "Stray's title screen in place of Minecraft's. Pick its layout (Window, Molten, Cards), its background and how it comes in (Off, Fade, Slide, Cascade) in Look."),
		entry("Button textures", "Minecraft's buttons, sliders, text fields and menu backgrounds in the Stray look."),
		entry(HUD_LOOK, "Menu size, layout (one window or a panel per category), theme, accent colour, corners, density, motion, glass (menus and HUD panels), the HUD font and the main menu's layout, background and animation."),
		entry("Customize item", "Rename, recolor and restyle your items, client side."),
		entry("Visual words", "Shows your own text in place of any text: chat, items, menus, the scoreboard, nametags, titles. Color codes work (&6). Also /stray words. Client side."),
		entry("Nick hider", "Shows a different name for you, and can show every other player under a made-up name too: chat, tab, nametags, scoreboard, titles, the leap menu. Client side."),
		entry("Skin", "A skin only you see, from a PNG on your computer."),
		entry("Slayer alerts", "Boss soon, wrong quest, cocoon, kill times and personal bests."),
		entry("Slayer ESP", "Highlights your boss, mini-bosses, egg sacs and valuable drops."),
		entry("Wither ESP", "Shows Maxor, Storm, Goldor and Necron in the floor 7 boss fight."),
		entry("Block archer ultimate", "Playing archer on F7 or M7: the drop key does not use your ultimate in the boss fight until Storm's first lightning. Explosive Shot (Ctrl + drop) still works."),
		entry("Collection tracker", "HUD with one of your collections, counting live. Pick it with /stray collection <name> [goal]. With a goal it also shows what is left, the rate per hour and the time to go. Items that go into your sacks only count live with SkyBlock's sack messages turned on."),
		entry("HotM optimizer", "Look only, it never clicks. In the Heart of the Mountain menu, pick what you want to do (commissions, gemstones, gold, powder and more) and every perk worth leveling shows the level to go for with the powder you have. Scroll through the tree once so it can be read. For your real stats, hold your drill and open your SkyBlock stats once, or show them in the tab list."),
		entry("Pets menu", "Your pets as cards with their level and progress in place of Hypixel's pets menu, your summoned pet turning on its card. Type to search the page. Every click is that click in Hypixel's menu. Not in Stray Legit."),
		entry("Auction and bazaar search", "A search window in place of the sign: suggestions with prices while you type, click one to search it. Stars, master stars and max level pets can be set any time and are added to what you click. /stray ah and /stray bz open it anywhere, which needs a Booster Cookie."),
		entry("Dungeon speed", "Beside the Accessory Bag Thaumaturgy and Stats Tuning menus: your speed at the start of a dungeon and with blessings. The panel says which Hypixel menus to open once so it can read your speed."),
		entry("Slayer cleanup", "Hides clutter while you slay, such as the lasers and flying heads of other people's Voidglooms. Yours always stay.")
	);

	/** One line on what a module does, shown under its settings. */
	static String description(Mod mod) {
		return mod == null ? "" : DESCRIPTIONS.getOrDefault(mod.name, "");
	}

	static boolean moduleHasSettings(Mod mod) {
		return mod.feature != null || mod.parts != null || ownRows(mod) > 0;
	}

	static float moduleSettingsHeight(StrayScreen screen, Mod mod) {
		int rows = mod.feature != null ? mod.feature.rows() : mod.parts != null ? partRows(mod.parts) : ownRows(mod);
		return rows * StrayScreen.ROW_H;
	}

	static void drawModuleSettings(StrayScreen screen, GuiGraphicsExtractor graphics, Font font, int mouseX, int mouseY, Mod mod, float x, float y, float w) {
		if (mod.feature != null) {
			screen.clickSettings(x, y, w, mod.feature);
			return;
		}
		screen.rowsAt(x, y, w);
		if (mod.parts == null) {
			drawOwnRows(screen, mod);
			return;
		}
		for (Part part : mod.parts) {
			boolean on = part.on.getAsBoolean();
			screen.toggle(part.label, on, v -> part.set.accept(!part.on.getAsBoolean()));
			if (on && part.feature != null) {
				screen.clickVisuals(part.kind);
				screen.partSettings(part.feature, "click/" + part.feature.name());
			}
		}
	}

	/** Modules Stray Legit leaves out: they automate input or are the loadouts / wardrobe menus. */
	private static final Set<String> LEGIT_REMOVED = Set.of(
		"Auto clicker", "Experiments", "Loadouts", "Wardrobe", "Pets menu", "Auto DNA",
		"Command rings", "Movement rings", "Align triggerbot", "Auto I4", "Wither door ESP", "Secret waypoints", "Terminal GUI", "Hitboxes", "Etherwarp aim", "Auto leap", "Fast leap", "Auto rag", "Auto crit",
		"Build triggerbot", "Supply triggerbot", "Auto rend (WIP)", "Auto excavator", "Mineshaft party",
		"Auto harp", "Auto hotbar", "Auto pet", "Auto loadout", "Trajectories"
	);

	/**
	 * The module list is the same until the config object is swapped (load, reset): its entries
	 * only hold getters and setters on that object. Built once per config instead of on every
	 * call (the ArrayList HUD asks ten times a second).
	 */
	private static List<Mod> modulesCache;
	private static StrayConfig modulesFor;
	private static SlayerSettings modulesSlayer;

	static List<Mod> modules() {
		StrayConfig config = StrayConfig.get();
		if (modulesCache == null || modulesFor != config || modulesSlayer != config.slayer) {
			List<Mod> all = new ArrayList<>(allModules());
			if (Edition.LEGIT) {
				all.removeIf(mod -> LEGIT_REMOVED.contains(mod.name));
			}
			modulesFor = config;
			modulesSlayer = config.slayer;
			modulesCache = Collections.unmodifiableList(all);
		}
		return modulesCache;
	}

	private static List<Mod> allModules() {
		StrayConfig config = StrayConfig.get();
		SlayerSettings s = config.slayer;
		return List.of(
			mod("Leap menu", "Dungeons", Feature.LEAP_MENU, () -> config.leapMenuEnabled, v -> config.leapMenuEnabled = v),
			mod("Positions", "Dungeons", Feature.POSITION_ALERTS, () -> config.positionAlerts, v -> config.positionAlerts = v),
			mod("Lag tracker", "Dungeons", Feature.LAG_TRACKER, () -> config.lagTracker, v -> config.lagTracker = v),
			mod("Terminal GUI", "Dungeons", Feature.TERMINALS, () -> config.terminalGuiEnabled, v -> config.terminalGuiEnabled = v),
			mod("Dungeon map", "Dungeons", Feature.DUNGEON_MAP, () -> config.dungeonMapEnabled, v -> config.dungeonMapEnabled = v),
			mod("F7 titles", "Dungeons", Feature.F7_TITLES, () -> config.f7TitlesEnabled, v -> config.f7TitlesEnabled = v),
			mod("Run splits", "Dungeons", Feature.RUN_SPLITS, () -> config.runSplits, v -> config.runSplits = v),
			mod("Terminal highlight", "Dungeons", Feature.TERM_HIGHLIGHT, () -> config.terminalHighlight, v -> config.terminalHighlight = v),
			mod("Block archer ultimate", "Dungeons", null, () -> config.archerUltBlock, v -> config.archerUltBlock = v),
			mod("P3 start timer", "Dungeons", Feature.P3_START, () -> config.p3StartTimer, v -> config.p3StartTimer = v),
			mod("Align triggerbot", "Dungeons", Feature.ALIGN_BOT, () -> config.alignTriggerbot, v -> config.alignTriggerbot = v),
			mod("Auto I4", "Dungeons", Feature.AUTO_I4, () -> config.autoI4, v -> config.autoI4 = v),
			mod("Hitboxes", "Dungeons", Feature.SECRET_HITBOXES, () -> config.secretHitboxes, v -> config.secretHitboxes = v),
			mod("Etherwarp aim", "Dungeons", Feature.ETHERWARP_AIM, () -> config.etherwarpAim, v -> config.etherwarpAim = v),
			mod("Auto leap", "Dungeons", Feature.AUTO_LEAP, () -> config.autoLeap, v -> config.autoLeap = v),
			mod("Fast leap", "Dungeons", Feature.FAST_LEAP, () -> config.fastLeap, v -> config.fastLeap = v),
			mod("Auto rag", "Dungeons", Feature.AUTO_RAG, () -> config.autoRag, v -> config.autoRag = v),
			mod("Auto crit", "Dungeons", Feature.AUTO_CRIT, () -> config.autoCrit, v -> config.autoCrit = v),
			mod("Party stats", "Dungeons", Feature.PARTY_STATS, () -> config.partyFinderStats, v -> config.partyFinderStats = v),

			mod("Star mobs", "Dungeons", Feature.STAR_ESP, () -> config.starVisuals.styles() != 0, config.starVisuals::setOn),
			mod("Wither ESP", "Dungeons", Feature.WITHER_ESP, () -> config.witherVisuals.styles() != 0, config.witherVisuals::setOn),
			mod("Wither door ESP", "Dungeons", Feature.DOOR_ESP, () -> config.doorEsp, v -> config.doorEsp = v),
			mod("Secret waypoints", "Dungeons", Feature.SECRET_WAYPOINTS, () -> config.secretWaypoints, v -> config.secretWaypoints = v),
			mod("Dungeon speed", "Dungeons", null, () -> config.dungeonStats, v -> config.dungeonStats = v),
			mod("M4 Features", "Dungeons", Feature.M4_ALL, () -> config.m4.enabled, v -> config.m4.enabled = v),

			group("Slayer HUD", "Slayer",
				part("Quest and boss", Feature.SLAYER_HUD, () -> s.hud, v -> s.hud = v),
				part("Level progress", Feature.SLAYER_LEVEL, () -> s.level, v -> s.level = v),
				part("Profit", Feature.SLAYER_PROFIT, () -> s.profit, v -> s.profit = v),
				part("RNG meter", Feature.SLAYER_RNG, () -> s.rng, v -> s.rng = v),
				part("Remaining kills", Feature.SLAYER_KILLS, () -> s.kills, v -> s.kills = v)),
			mod("Slayer alerts", "Slayer", Feature.SLAYER_ALERTS, () -> s.alerts, v -> s.alerts = v),
			mod("Slayer ESP", "Slayer", Feature.SLAYER_ESP, () -> s.esp, v -> s.esp = v),
			group("Boss helpers", "Slayer",
				part("Sven Packmaster", Feature.SLAYER_WOLF, () -> s.wolf, v -> s.wolf = v),
				part("Voidgloom", Feature.SLAYER_VOID, () -> s.voidgloom, v -> s.voidgloom = v),
				part("Inferno", Feature.SLAYER_INFERNO, () -> s.inferno, v -> s.inferno = v),
				part("Bloodfiend", Feature.SLAYER_VAMPIRE, () -> s.bloodfiend, v -> s.bloodfiend = v)),
			mod("Slayer cleanup", "Slayer", Feature.SLAYER_CLEANUP, () -> s.cleanup, v -> s.cleanup = v),

			// Every mining HUD in one module; each still has its own toggle in its settings.
			mod("Mining HUDs", "Mining", Feature.MINING, () -> config.miningHuds, v -> config.miningHuds = v),
			mod("Forge recipes", "Mining", null, () -> config.forgeOwned, v -> config.forgeOwned = v),
			mod("HOTM helper", "Mining", null, () -> config.hotmHelper, v -> config.hotmHelper = v),
			mod("HotM optimizer", "Mining", null, () -> config.hotmOptimizer, v -> config.hotmOptimizer = v),
			mod("Break progress", "Mining", null, () -> config.breakProgress, v -> config.breakProgress = v),
			mod("Commissions", "Mining", Feature.COMMISSIONS, () -> config.commissions, v -> config.commissions = v),
			mod("Auto excavator", "Mining", Feature.AUTO_EXCAVATOR, () -> config.autoExcavator, v -> config.autoExcavator = v),
			mod("CH waypoints", "Mining", Feature.CRYSTAL, () -> config.crystalHollowsWaypoints, v -> config.crystalHollowsWaypoints = v),
			mod("Commission ESP", "Mining", Feature.TITANIUM, () -> config.titaniumEsp, v -> config.titaniumEsp = v),
			mod("Gemstone ESP", "Mining", Feature.GEMSTONE, () -> config.gemstoneEsp, v -> config.gemstoneEsp = v),
			mod("Corpse ESP", "Mining", Feature.CORPSE_ESP, () -> config.corpseEsp, v -> config.corpseEsp = v),
			mod("Corpse profit", "Mining", Feature.CORPSE_PROFIT, () -> config.corpseProfit, v -> config.corpseProfit = v),
			mod("Mineshaft party", "Mining", Feature.MINESHAFT_PARTY, () -> config.mineshaftParty, v -> config.mineshaftParty = v),
			mod("Powder Mining", "Mining", Feature.CHEST, () -> config.powderMiningEnabled, v -> config.powderMiningEnabled = v),
			mod("Pristine procs", "Mining", Feature.FX_PROCS, () -> config.miningFx.funPristine, v -> config.miningFx.funPristine = v),
			mod("Proc tracker", "Mining", Feature.FX_TRACKER, () -> config.miningFx.trackerHud, v -> config.miningFx.trackerHud = v),
			mod("Metal detector", "Mining", Feature.METAL, () -> config.metalDetectorSolver, v -> config.metalDetectorSolver = v),
			group("Nucleus alerts", "Mining",
				part("Robot parts", null, () -> config.nucleusAlertParts, v -> config.nucleusAlertParts = v),
				part("Divan tools", null, () -> config.nucleusAlertTools, v -> config.nucleusAlertTools = v)),

			mod("Yaw / Pitch", "Farming", Feature.FARMING, () -> config.farmingYawPitch, v -> config.farmingYawPitch = v),
			group("Garden HUD", "Farming",
				part("Composter", null, () -> config.composterHudEnabled, v -> config.composterHudEnabled = v),
				part("Crop fever", null, () -> config.cropFeverHudEnabled, v -> config.cropFeverHudEnabled = v)),
			mod("Garden plots", "Farming", Feature.PLOTS, () -> config.gardenPlotsWidget, v -> config.gardenPlotsWidget = v),
			group("Pests", "Farming",
				part("ESP", Feature.PEST, () -> config.pestEspEnabled, v -> config.pestEspEnabled = v),
				part("Alert", Feature.PEST_ALERT, () -> config.pestAlert, v -> config.pestAlert = v),
				part("Cooldown", Feature.PEST_COOLDOWN, () -> config.pestCooldownHudEnabled, v -> config.pestCooldownHudEnabled = v)),
			mod("Auto DNA", "Farming", Feature.AUTO_DNA, () -> config.autoDnaEnabled, v -> config.autoDnaEnabled = v),

			mod("Lasso", "Farming", null, () -> config.lassoDisplay, v -> config.lassoDisplay = v),

			mod("Kuudra GFS", "Combat", null, () -> config.kuudraGfs, v -> config.kuudraGfs = v),
			mod("Build triggerbot", "Combat", null, () -> config.kuudraBuildTriggerbot, v -> config.kuudraBuildTriggerbot = v),
			mod("Supply triggerbot", "Combat", null, () -> config.kuudraSupplyTriggerbot, v -> config.kuudraSupplyTriggerbot = v),
			mod("Auto rend (WIP)", "Combat", Feature.AUTO_REND, () -> config.kuudraAutoRend, v -> config.kuudraAutoRend = v),
			mod("Diana", "Combat", Feature.DIANA, () -> config.diana, v -> config.diana = v),
			mod("World tint", "World", Feature.WORLD, () -> config.worldTintEnabled, v -> config.worldTintEnabled = v),
			mod("Skybox", "World", Feature.SKY, () -> config.skyTintEnabled, v -> config.skyTintEnabled = v),
			mod("Fog", "World", Feature.FOG, () -> config.fogEnabled, v -> config.fogEnabled = v),
			mod("Aspect", "World", Feature.VIEW, () -> config.aspectEnabled, v -> config.aspectEnabled = v),
			mod("Waypoints", "World", Feature.WAYPOINTS, () -> config.waypoints, v -> config.waypoints = v),
			mod("Routes", "World", Feature.ROUTES, () -> config.routes, v -> config.routes = v),
			mod("Schizophrenia", "World", Feature.SCHIZOPHRENIA, () -> config.schizophrenia, v -> config.schizophrenia = v),
			mod("Space roof", "World", Feature.SPACE_ROOF, () -> config.spaceRoof, v -> config.spaceRoof = v),
			mod("Monochrome", "World", Feature.MONOCHROME, () -> config.monochrome, v -> config.monochrome = v),
			mod("Motion blur", "World", Feature.MOTION, () -> config.motionBlurEnabled, v -> config.motionBlurEnabled = v),
			mod("Block outline", "World", Feature.BLOCK, () -> config.blockOutlineGlow, v -> config.blockOutlineGlow = v),
			group("Hotbar", "HUD",
				part("Smooth slot change", Feature.SMOOTH_HOTBAR, () -> config.smoothHotbar, v -> config.smoothHotbar = v),
				part("Themed", null, () -> config.themedHotbar, v -> config.themedHotbar = v)),
			mod("Command rings", "World", Feature.RINGS, () -> config.commandRingsEnabled, v -> config.commandRingsEnabled = v),

			group("Players", "ESP",
				part("ESP", Feature.PLAYER_ESP, EntityKind.PLAYER, () -> config.playerVisuals.styles() != 0, config.playerVisuals::setOn),
				part("Nametags", Feature.NAMETAGS, EntityKind.PLAYER, () -> config.playerVisuals.nametagsEnabled, v -> config.playerVisuals.nametagsEnabled = v),
				part("Own nametag", null, () -> config.nametagSelf, v -> config.nametagSelf = v),
				part("Health bar", Feature.HEALTH, EntityKind.PLAYER, () -> config.playerVisuals.healthEnabled, v -> config.playerVisuals.healthEnabled = v)),
			group("Mobs", "ESP",
				part("ESP", Feature.MOB_ESP, EntityKind.MOB, () -> config.mobVisuals.styles() != 0, config.mobVisuals::setOn),
				part("Nametags", Feature.NAMETAGS, EntityKind.MOB, () -> config.mobVisuals.nametagsEnabled, v -> config.mobVisuals.nametagsEnabled = v),
				part("Health bar", Feature.HEALTH, EntityKind.MOB, () -> config.mobVisuals.healthEnabled, v -> config.mobVisuals.healthEnabled = v)),

			mod("Watermark", "HUD", Feature.WATERMARK, () -> config.watermarkEnabled, v -> config.watermarkEnabled = v),
			mod("Music", "HUD", Feature.MUSIC, () -> config.musicHudEnabled, v -> config.musicHudEnabled = v),
			mod("Picture in picture", "HUD", Feature.PIP, () -> config.pipEnabled, v -> config.pipEnabled = v),
			mod("Collection tracker", "HUD", null, () -> config.collectionHud, v -> config.collectionHud = v),
			mod("Raw mats", "HUD", Feature.RAWMATS, () -> config.rawmatsHudEnabled, v -> config.rawmatsHudEnabled = v),
			mod("Inventory", "HUD", Feature.INVENTORY, () -> config.inventoryHudEnabled, v -> config.inventoryHudEnabled = v),
			mod("Scoreboard", "HUD", Feature.SCOREBOARD, () -> config.hudScoreboard, v -> config.hudScoreboard = v),
			mod("Custom crosshair", "HUD", Feature.CROSSHAIR, () -> config.crosshairEnabled, v -> config.crosshairEnabled = v),
			mod("HUD glow", "HUD", Feature.HUD_GLOW, () -> config.hudGlow, v -> config.hudGlow = v),
			mod("Player HUD", "HUD", Feature.PLAYER_HUD, () -> config.playerHudEnabled, v -> config.playerHudEnabled = v),
			mod("Hide lobby ID", "HUD", null, () -> config.hideLobbyId, v -> config.hideLobbyId = v),
			mod("Recent lobby", "HUD", null, () -> config.recentLobby, v -> config.recentLobby = v),
			mod("Themed boss bar", "HUD", Feature.THEMED_BOSS_BAR, () -> config.themedBossBar, v -> config.themedBossBar = v),
			mod("Hide boss bar", "HUD", null, () -> config.hideBossBar, v -> config.hideBossBar = v),

			mod("Themed chat", "Chat", Feature.THEMED_CHAT, () -> config.themedChatEnabled, v -> config.themedChatEnabled = v),
			mod("Chat filter", "Chat", Feature.CHAT_FILTER, () -> config.chatFilterEnabled, v -> config.chatFilterEnabled = v),
			group("Compact chat", "Chat",
				part("Stack messages", Feature.CHAT_STACK, () -> config.chatStack, v -> config.chatStack = v),
				part("Stash pickups", null, () -> config.stashChatCompact, v -> config.stashChatCompact = v),
				part("NPC chat", null, () -> config.npcChatClean, v -> config.npcChatClean = v),
				part("Chest loot", Feature.CHEST_LOOT, () -> config.compactChestChat, v -> config.compactChestChat = v)),
			mod("Global IRC", "Chat", null, () -> config.strayIrcEnabled, v -> config.strayIrcEnabled = v),

			mod("Experiments", "Menus", Feature.AUTO_EXPERIMENTS, () -> config.autoExperimentsEnabled, v -> config.autoExperimentsEnabled = v),
			mod("Experiment solver", "Menus", Feature.EXPERIMENT_SOLVER, () -> config.experimentSolver, v -> config.experimentSolver = v),
			mod("Loadouts", "Menus", Feature.LOADOUTS, () -> config.loadoutsEnabled, v -> config.loadoutsEnabled = v),
			mod("Wardrobe", "Menus", Feature.WARDROBE, () -> config.wardrobeEnabled, v -> config.wardrobeEnabled = v),
			mod("Profile viewer", "Menus", null, () -> config.profileViewerEnabled, v -> config.profileViewerEnabled = v),
			mod("Pets menu", "Menus", null, () -> config.petsMenu, v -> config.petsMenu = v),
			mod("Storage overlay", "Menus", Feature.STORAGE_OVERLAY, () -> config.storageOverlay, v -> config.storageOverlay = v),
			mod("Lowest BIN", "Menus", Feature.LOWEST_BIN, () -> config.lowestBinLore, v -> config.lowestBinLore = v),
			mod("Container value", "Menus", Feature.CONTAINER_VALUE, () -> config.containerValue, v -> config.containerValue = v),
			mod("Auction total", "Menus", null, () -> config.auctionTotal, v -> config.auctionTotal = v),
			mod("Auction and bazaar search", "Menus", null, () -> config.marketSearch, v -> config.marketSearch = v),
			mod("Talisman guide", "Menus", Feature.TALISMAN_GUIDE, () -> config.talismanGuide, v -> config.talismanGuide = v),
			mod("Storage preview", "Menus", null, () -> config.storagePreviewEnabled, v -> config.storagePreviewEnabled = v),
			mod("Themed GUIs", "Menus", Feature.THEMED_GUIS, () -> config.themedGuisEnabled, v -> config.themedGuisEnabled = v),
			mod("No cursor reset", "Menus", null, () -> config.noCursorReset, v -> config.noCursorReset = v),

			mod("Auto harp", "Menus", Feature.AUTO_HARP, () -> config.autoHarp, v -> config.autoHarp = v),
			mod("Auto hotbar", "Player", Feature.AUTO_HOTBAR, () -> config.autoHotbar, v -> config.autoHotbar = v),
			mod("Auto pet", "Player", Feature.AUTO_PET, () -> config.autoPet, v -> config.autoPet = v),
			mod("Auto loadout", "Player", Feature.AUTO_LOADOUT, () -> config.autoLoadout, v -> config.autoLoadout = v),
			hold(CUSTOMIZE, "Player", null),
			hold("Cosmetics", "Player", Feature.COSMETICS),
			mod("Nick hider", "Player", Feature.NICK, () -> config.nickEnabled, v -> config.nickEnabled = v),
			mod("Visual words", "Player", Feature.VISUAL_WORDS, () -> config.visualWordsEnabled, v -> config.visualWordsEnabled = v),
			mod("Skin", "Player", Feature.SKIN, () -> config.skinEnabled, v -> config.skinEnabled = v),
			mod("Player size", "Player", Feature.PLAYER_SIZE, () -> config.playerSize, v -> config.playerSize = v),
			mod("Held item", "Player", Feature.HELD_ITEM, () -> config.heldItemShaderEnabled, v -> config.heldItemShaderEnabled = v),
			mod(CS2, "Player", null, () -> config.cs2KnifeEnabled, v -> config.cs2KnifeEnabled = v),
			group("1.8 animations", "Player",
				part("Sword block", null, () -> config.fakeSwordBlock, v -> config.fakeSwordBlock = v),
				part("Skull hold", null, () -> config.legacySkullHold, v -> config.legacySkullHold = v),
				part("Backwards walk", null, () -> config.legacyBackwardsWalk, v -> config.legacyBackwardsWalk = v),
				part("Hand-only bobbing", null, () -> config.handOnlyBobbing, v -> config.handOnlyBobbing = v)),
			mod("Trajectories", "Combat", Feature.TRAJECTORIES, () -> config.trajectories, v -> config.trajectories = v),
			mod("Salvation beam", "Combat", Feature.SALVATION_BEAM, () -> config.salvationBeam, v -> config.salvationBeam = v),
			mod("Arrow hit sounds", "Combat", Feature.HIT_SOUNDS, () -> config.arrowHitSound, v -> config.arrowHitSound = v),
			mod("Swing trail", "Player", Feature.SWING_TRAIL, () -> config.swingTrail, v -> config.swingTrail = v),
			mod("Hide vanilla glow", "ESP", null, () -> config.hideVanillaGlow, v -> config.hideVanillaGlow = v),
			mod("Hit flash", "Combat", Feature.HIT_FLASH, () -> config.hitFlash, v -> config.hitFlash = v),
			mod("Kill burst", "Combat", Feature.KILL_BURST, () -> config.killBurst, v -> config.killBurst = v),
			mod("Auto clicker", "Combat", Feature.AUTO_CLICKER, () -> config.autoClickerEnabled, v -> config.autoClickerEnabled = v),

			hold("Shortcuts", "Client", Feature.SHORTCUTS),
			hold("Command keys", "Client", Feature.COMMAND_KEYS),
			hold(HUD_LOOK, "Client", null),
			mod("Main menu", "Client", null, () -> config.strayMainMenu, v -> config.strayMainMenu = v),
			mod("Button textures", "Client", null, () -> config.strayButtons, v -> config.strayButtons = v),
			mod("Custom title", "Client", null, () -> config.customTitleEnabled, v -> config.customTitleEnabled = v)
		);
	}

	private static Mod mod(String name, String column, Feature feature, BooleanSupplier on, Consumer<Boolean> set) {
		return new Mod(name, column, feature, on, set, false, null);
	}

	/** A module that has settings but no switch. */
	private static Mod hold(String name, String column, Feature feature) {
		return new Mod(name, column, feature, () -> true, v -> {
		}, true, null);
	}

	record Mod(String name, String column, Feature feature, BooleanSupplier on, Consumer<Boolean> set, boolean hold, List<Part> parts) {
	}

	/** One switch inside a grouped module, with that feature's settings under it while it's on. */
	record Part(String label, Feature feature, EntityKind kind, BooleanSupplier on, Consumer<Boolean> set) {
	}

	static Part part(String label, Feature feature, BooleanSupplier on, Consumer<Boolean> set) {
		return part(label, feature, null, on, set);
	}

	private static Part part(String label, Feature feature, EntityKind kind, BooleanSupplier on, Consumer<Boolean> set) {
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
				if (part.on.getAsBoolean()) {
					return true;
				}
			}
			return false;
		};
		Consumer<Boolean> set = v -> {
			if (v) {
				list.get(0).set.accept(true);
			} else {
				for (Part part : list) {
					part.set.accept(false);
				}
			}
		};
		return new Mod(name, column, null, on, set, false, list);
	}

	/** A switch per part, plus the settings of every part that is on. */
	static int partRows(List<Part> parts) {
		int rows = parts.size();
		for (Part part : parts) {
			if (part.feature != null && part.on.getAsBoolean()) {
				rows += part.feature.rows();
			}
		}
		return rows;
	}
}
