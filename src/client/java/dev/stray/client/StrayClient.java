package dev.stray.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.brigadier.Command;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import dev.stray.Edition;
import dev.stray.client.casino.CasinoScreen;
import dev.stray.client.chat.ChatFilter;
import dev.stray.client.chat.ChatStacker;
import dev.stray.client.chat.SphinxSolver;
import dev.stray.client.chess.ChessNet;
import dev.stray.client.chess.ChessScreen;
import dev.stray.client.collection.CollectionCommands;
import dev.stray.client.collection.CollectionTracker;
import dev.stray.client.combat.AutoClicker;
import dev.stray.client.combat.AutoClickerCommands;
import dev.stray.client.combat.AutoExperiments;
import dev.stray.client.combat.OdinClicks;
import dev.stray.client.combat.Trajectories;
import dev.stray.client.cs2.Cs2Knives;
import dev.stray.client.debug.DebugCommands;
import dev.stray.client.debug.HotmRecorder;
import dev.stray.client.debug.MenuSwapTest;
import dev.stray.client.debug.SmokeTest;
import dev.stray.client.debug.StrayDebug;
import dev.stray.client.diana.DianaGuess;
import dev.stray.client.dungeon.AlignTriggerbot;
import dev.stray.client.dungeon.AutoI4;
import dev.stray.client.dungeon.DungeonParty;
import dev.stray.client.dungeon.EtherwarpAim;
import dev.stray.client.dungeon.F7Titles;
import dev.stray.client.dungeon.LeapMenu;
import dev.stray.client.dungeon.P3StartTimer;
import dev.stray.client.dungeon.PartyFinderStats;
import dev.stray.client.dungeon.PositionAlertCommands;
import dev.stray.client.dungeon.PositionAlerts;
import dev.stray.client.dungeon.RunSplits;
import dev.stray.client.dungeon.SecretWaypoints;
import dev.stray.client.dungeon.TerminalHighlight;
import dev.stray.client.dungeon.UltimateBlock;
import dev.stray.client.dungeon.WitherDoorEsp;
import dev.stray.client.dungeon.autoleap.AutoLeap;
import dev.stray.client.dungeon.autoleap.F7Phase;
import dev.stray.client.dungeon.autoleap.InstantLeap;
import dev.stray.client.dungeon.autoleap.LeapRunner;
import dev.stray.client.dungeon.m4.M4;
import dev.stray.client.dungeon.m4.M4Features;
import dev.stray.client.dungeon.m4.M4Stats;
import dev.stray.client.dungeon.m4.M4Waypoints;
import dev.stray.client.dungeon.m4.M4World;
import dev.stray.client.dungeon.map.DungeonMap;
import dev.stray.client.dungeon.map.DungeonScore;
import dev.stray.client.dungeon.map.Rooms;
import dev.stray.client.dungeon.terminal.TerminalSession;
import dev.stray.client.editor.EditArea;
import dev.stray.client.editor.EditorScreen;
import dev.stray.client.editor.GhostBlocks;
import dev.stray.client.editor.WorldEditor;
import dev.stray.client.farming.AutoDna;
import dev.stray.client.farming.CropFever;
import dev.stray.client.farming.PestAlert;
import dev.stray.client.farming.PestCooldown;
import dev.stray.client.farming.PestLoadoutSwap;
import dev.stray.client.farming.PestEsp;
import dev.stray.client.farming.GardenPlots;
import dev.stray.client.farming.greenhouse.GreenhousePaste;
import dev.stray.client.hud.PlayerStats;
import dev.stray.client.input.CommandKeys;
import dev.stray.client.input.TextInput;
import dev.stray.client.item.AutoHotbar;
import dev.stray.client.item.AutoLoadout;
import dev.stray.client.item.AutoPet;
import dev.stray.client.item.ForgeCraftCommands;
import dev.stray.client.item.custom.CustomItems;
import dev.stray.client.item.custom.SharedCustomize;
import dev.stray.client.kuudra.Kuudra;
import dev.stray.client.location.RecentLobby;
import dev.stray.client.media.MusicPartyShare;
import dev.stray.client.menu.AutoHarp;
import dev.stray.client.menu.DungeonStats;
import dev.stray.client.menu.ExperimentSolver;
import dev.stray.client.menu.NoCursorReset;
import dev.stray.client.farming.EmptyVacuum;
import dev.stray.client.farming.PestPlotTp;
import dev.stray.client.farming.FarmKeys;
import dev.stray.client.hunting.LassoReel;
import dev.stray.client.farming.ComposterTracker;
import dev.stray.client.account.AccountStore;
import dev.stray.client.config.StrayConfig;
import dev.stray.client.location.SkyblockLocation;
import dev.stray.client.menu.StorageOverlay;
import dev.stray.client.menu.TalismanGuide;
import dev.stray.client.mining.AutoExcavator;
import dev.stray.client.mining.BreakProgress;
import dev.stray.client.mining.CommissionRates;
import dev.stray.client.mining.Commissions;
import dev.stray.client.mining.CompactChestChat;
import dev.stray.client.mining.CorpseEsp;
import dev.stray.client.mining.CorpseProfit;
import dev.stray.client.mining.Crystals;
import dev.stray.client.mining.GemstoneTracker;
import dev.stray.client.mining.HotmPlan;
import dev.stray.client.mining.MineshaftParty;
import dev.stray.client.mining.MiningInfo;
import dev.stray.client.mining.PowderProgress;
import dev.stray.client.mining.fx.MiningFx;
import dev.stray.client.movement.Freecam;
import dev.stray.client.net.ConnectionPing;
import dev.stray.client.net.LiveCommands;
import dev.stray.client.net.SlotGuard;
import dev.stray.client.net.StrayLive;
import dev.stray.client.item.ItemAppearance;
import dev.stray.client.item.ItemIds;
import dev.stray.client.item.ItemStorage;
import dev.stray.client.item.RawmatsCommands;
import dev.stray.client.item.RawmatsTracker;
import dev.stray.client.item.SkyblockItems;
import dev.stray.client.item.StoragePreview;
import dev.stray.client.item.SkyblockProfileApi;
import dev.stray.client.item.SkyblockRecipes;
import dev.stray.client.media.MediaChat;
import dev.stray.client.media.MediaSession;
import dev.stray.client.media.SpotifySmtc;
import dev.stray.client.mining.ChestEsp;
import dev.stray.client.mining.CrystalHollows;
import dev.stray.client.mining.CrystalHollowsRenderer;
import dev.stray.client.mining.CrystalHollowsMap;
import dev.stray.client.mining.MetalDetector;
import dev.stray.client.mining.NucleusAlerts;
import dev.stray.client.mining.ScathaTimer;
import dev.stray.client.movement.AotvSim;
import dev.stray.client.movement.CommandRingCommands;
import dev.stray.client.movement.CommandRings;
import dev.stray.client.pip.PipCapture;
import dev.stray.client.mining.MiningTracker;
import dev.stray.client.mining.TitaniumTracker;
import dev.stray.client.render.BoxWaypoints;
import dev.stray.client.render.PestEspRenderer;
import dev.stray.client.render.ChestEspRenderer;
import dev.stray.client.render.GardenHudRenderer;
import dev.stray.client.render.MiningWorldRenderer;
import dev.stray.client.render.BlockOutlineGlow;
import dev.stray.client.render.EspCommands;
import dev.stray.client.render.MobGlowRenderer;
import dev.stray.client.render.Routes;
import dev.stray.client.render.ScoreboardStrip;
import dev.stray.client.render.StarMobEsp;
import dev.stray.client.render.VanillaHud;
import dev.stray.client.hud.CustomTitle;
import dev.stray.client.search.MarketSearch;
import dev.stray.client.slayer.SlayerAlerts;
import dev.stray.client.slayer.SlayerApi;
import dev.stray.client.slayer.SlayerBosses;
import dev.stray.client.slayer.SlayerData;
import dev.stray.client.slayer.SlayerFx;
import dev.stray.client.slayer.SlayerKills;
import dev.stray.client.slayer.SlayerLevel;
import dev.stray.client.slayer.SlayerProfit;
import dev.stray.client.slayer.SlayerRng;
import dev.stray.client.slayer.SlayerWorld;
import dev.stray.client.ui.AdminScreen;
import dev.stray.client.ui.AutoHotbarScreen;
import dev.stray.client.ui.AutoLoadoutScreen;
import dev.stray.client.ui.AutoPetScreen;
import dev.stray.client.ui.ChatFilterScreen;
import dev.stray.client.ui.CommandKeysScreen;
import dev.stray.client.ui.CommandShortcutScreen;
import dev.stray.client.ui.CrosshairScreen;
import dev.stray.client.ui.CustomTitleScreen;
import dev.stray.client.ui.CommandShortcuts;
import dev.stray.client.ui.CustomizeScreen;
import dev.stray.client.ui.DevTagScreen;
import dev.stray.client.ui.HudEditorScreen;
import dev.stray.client.ui.ItemEditScreen;
import dev.stray.client.ui.LeapOrderScreen;
import dev.stray.client.ui.LoadoutsCommands;
import dev.stray.client.ui.LoadoutSwap;
import dev.stray.client.ui.LoadoutsScreen;
import dev.stray.client.ui.PetsScreen;
import dev.stray.client.ui.ProfileCommands;
import dev.stray.client.ui.ProfileViewerScreen;
import dev.stray.client.ui.VisualWordsScreen;
import dev.stray.client.ui.WardrobeCommands;
import dev.stray.client.ui.WardrobeScreen;
import dev.stray.client.ui.Theme;
import dev.stray.client.ui.UiFontPack;
import dev.stray.client.ui.StrayScreen;
import dev.stray.client.util.Chat;
import dev.stray.client.util.MathText;
import dev.stray.client.util.Text;
import dev.stray.client.visual.ChestFirstPerson;
import dev.stray.client.visual.CustomCape;
import dev.stray.client.visual.CustomSkin;
import dev.stray.client.visual.DevTag;
import dev.stray.client.visual.EndSkyDecor;
import dev.stray.client.visual.Monochrome;
import dev.stray.client.visual.NickSteal;
import dev.stray.client.visual.OtherNames;
import dev.stray.client.visual.Schizophrenia;
import dev.stray.client.visual.ShopCape;
import dev.stray.client.visual.SkyEditor;
import dev.stray.client.visual.SpaceRoof;
import dev.stray.client.visual.combat.KillBurst;
import dev.stray.client.visual.combat.SalvationBeam;
import dev.stray.client.visual.motionblur.MotionBlurShaders;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import net.fabricmc.loader.api.metadata.CustomValue;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLevelEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.function.Function;
import java.util.function.Supplier;

import static com.mojang.brigadier.arguments.IntegerArgumentType.getInteger;
import static com.mojang.brigadier.arguments.IntegerArgumentType.integer;
import static com.mojang.brigadier.arguments.StringArgumentType.getString;
import static com.mojang.brigadier.arguments.StringArgumentType.greedyString;
import static com.mojang.brigadier.arguments.StringArgumentType.word;
import static net.fabricmc.fabric.api.client.command.v2.ClientCommands.argument;
import static net.fabricmc.fabric.api.client.command.v2.ClientCommands.literal;

public final class StrayClient implements ClientModInitializer {
	private static boolean itemAppearancesLoaded;
	private static boolean wasGui;
	private static boolean wasLoadouts;
	private static boolean wasWardrobe;
	private static boolean wasProfile;
	private static boolean wasFreecam;
	private static boolean wasEditor;

	public static boolean loadoutsKey(KeyEvent event) {
		return menuKeyMatches(StrayConfig.get().openLoadoutsKey, event);
	}

	public static boolean wardrobeKey(KeyEvent event) {
		return menuKeyMatches(StrayConfig.get().openWardrobeKey, event);
	}

	public static boolean profileKey(KeyEvent event) {
		return menuKeyMatches(StrayConfig.get().openProfileKey, event);
	}

	public static boolean menuKeyHeld(String keyName) {
		return OdinClicks.isPressed(OdinClicks.parseKey(keyName));
	}

	public static void syncMenuBindEdges() {
		StrayConfig config = StrayConfig.get();
		wasGui = menuKeyHeld(config.openGuiKey);
		wasLoadouts = menuKeyHeld(config.openLoadoutsKey);
		if (!Edition.LEGIT) { LoadoutSwap.syncEdge(); }
		if (!Edition.LEGIT) { EmptyVacuum.syncEdge(); }
		PestPlotTp.syncEdge();
		wasWardrobe = menuKeyHeld(config.openWardrobeKey);
		wasProfile = menuKeyHeld(config.openProfileKey);
		wasFreecam = menuKeyHeld(config.freecamKey);
		wasEditor = menuKeyHeld(config.editorKey);
	}

	public static boolean menuKeyMatches(String keyName, KeyEvent event) {
		if (event == null) {
			return false;
		}
		InputConstants.Key mapped = OdinClicks.parseKey(keyName);
		return OdinClicks.bound(mapped) && mapped.getType() == InputConstants.Type.KEYBOARD && event.key() == mapped.getValue();
	}

	@Override
	public void onInitializeClient() {
		StrayConfig.load();
		ClientLifecycleEvents.CLIENT_STOPPING.register(client -> StrayConfig.flushSave());
		if (!Edition.LEGIT) {
			AccountStore.load();
		}
		Theme.refresh();
		SkyblockItems.load();
		SkyblockRecipes.load();
		RawmatsTracker.init();
		CustomCape.init();
		CustomSkin.init();
		NickSteal.init();
		BlockOutlineGlow.init();
		TerminalHighlight.init();
		BoxWaypoints.init();
		BreakProgress.init();
		PositionAlerts.init();
		Routes.init();
		DianaGuess.init();
		Schizophrenia.init();
		SpaceRoof.init();
		SkyEditor.init();
		if (!Edition.LEGIT) {
			EtherwarpAim.init();
		}
		WorldEditor.init();
		if (!Edition.LEGIT) { CommandRings.init(); }
		KillBurst.init();
		SalvationBeam.init();
		ChestFirstPerson.init();
		if (!Edition.LEGIT) { Trajectories.init(); }
		MiningWorldRenderer.init();
		MiningFx.init();
		CorpseEsp.init();
		ChestEspRenderer.init();
		PestEspRenderer.init();
		SlayerWorld.init();
		SlayerData.load();
		CrystalHollowsRenderer.init();
		M4World.init();
		if (!Edition.LEGIT) {
			AutoHotbar.init();
			AlignTriggerbot.init();
			AutoLeap.init();
			AutoI4.init();
			WitherDoorEsp.init();
			SecretWaypoints.init();
		}
		Rooms.start();
		ClientReceiveMessageEvents.ALLOW_GAME.register((message, overlay) -> {
			String plain = message.getString();
			// The features below only read chat lines, not the action bar.
			String text = overlay ? "" : Text.strip(plain);
			String line = text.trim();
			if (!overlay) {
				DungeonParty.onChat(plain);
				LeapMenu.onChat(plain);
				F7Titles.onChat(plain);
				DungeonScore.onChat(text);
				ScoreboardStrip.onChat(line);
				TerminalHighlight.onChat(plain);
				Kuudra.onChat(line);
				if (!Edition.LEGIT) {
					AlignTriggerbot.onChat(plain);
					F7Phase.onChat(plain);
					LeapRunner.onChat(plain);
					AutoLeap.onChat(plain);
					AutoI4.onChat(plain);
					WitherDoorEsp.onChat(text);
				}
			}
			MetalDetector.onMessage(message, overlay);
			CropFever.onMessage(message, overlay);
			if (!Edition.LEGIT) { PestLoadoutSwap.onMessage(message, overlay); }
			PestCooldown.onMessage(message, overlay);
			PestAlert.onMessage(message, overlay);
			if (!overlay) {
				Commissions.onChat(line);
				Crystals.onChat(line);
				MiningInfo.onChat(line);
				PowderProgress.onChat(line);
				CollectionTracker.onChat(line);
				CorpseProfit.onChat(message);
				CorpseEsp.onChat(line);
				SkyblockProfileApi.onChat(line);
				TalismanGuide.onChat(line);
				DungeonStats.onChat(line);
				HotmRecorder.onChat(line);
			}
			ScathaTimer.onMessage(message, overlay);
			if (overlay) {
				// Dungeon map: secrets found in the current room.
				DungeonMap.onActionBar(plain);
			}
			boolean slayerShow = overlay || SlayerApi.onChat(message);
			// M4 (BirdAddon): bear / bow / boss events from chat, and Hide Messages.
			boolean m4Show = overlay || M4.onChat(text);
			boolean chestShow = CompactChestChat.allowChat(message, overlay);
			boolean sphinxShow = SphinxSolver.allowChat(message, overlay);
			if (!Edition.LEGIT && !overlay && MineshaftParty.onChat(message)) {
				return false;
			}
			return CrystalHollows.allowChat(message, overlay) && chestShow && sphinxShow && slayerShow && m4Show
				&& ChatFilter.allowChat(message, overlay);
		});
		GardenHudRenderer.init();
		EndSkyDecor.init();
		VanillaHud.init();
		MediaSession.init();
		if (!Edition.LEGIT) { AutoExperiments.init(); }
		TextInput.init();
		if (!Edition.LEGIT) { AutoDna.init(); }
		if (!Edition.LEGIT) { AutoExcavator.init(); }
		GardenPlots.init();
		GreenhousePaste.init();
		StoragePreview.init();
		SmokeTest.init();

		ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) -> {
			// /f1-/f7 and /m1-/m7: join that floor, the way NoammAddons' !f / !m party commands do.
			String[] floorNames = {"ONE", "TWO", "THREE", "FOUR", "FIVE", "SIX", "SEVEN"};
			for (int floor = 1; floor <= 7; floor++) {
				String name = floorNames[floor - 1];
				dispatcher.register(literal("f" + floor).executes(context -> joinInstance("CATACOMBS_FLOOR_" + name)));
				dispatcher.register(literal("m" + floor).executes(context -> joinInstance("MASTER_CATACOMBS_FLOOR_" + name)));
			}
			dispatcher.register(ForgeCraftCommands.command());
			dispatcher.register(PositionAlertCommands.command("posalert"));
			dispatcher.register(PositionAlertCommands.command("posmsg"));
			var root = literal("stray").executes(context -> openScreen());
			// /stray hud: move and resize the HUD elements (the HUD editor).
			root.then(literal("hud").executes(context -> open(parent -> new HudEditorScreen())));
			// /stray posalert and posmsg: the same as /posalert and /posmsg (Positions).
			root.then(PositionAlertCommands.command("posalert"));
			root.then(PositionAlertCommands.command("posmsg"));
			// /stray beam: shows the Salvation beam now, to see how it looks.
			root.then(literal("version").executes(context -> say(context.getSource(), "Version §f" + currentVersion())));
			DebugCommands.register(root);
			root.then(leapOrderCommand());
			root.then(literal("waypoint")
				.then(literal("add").executes(waypoints(BoxWaypoints::addHere)))
				.then(literal("restyle").executes(waypoints(BoxWaypoints::restyleNearest)))
				.then(literal("remove").executes(waypoints(BoxWaypoints::removeNearest)))
				.then(literal("clear").executes(waypoints(BoxWaypoints::clear))));
			root.then(routeCommand());
			root.then(literal("waypoints").then(literal("load")
				.executes(routes(c -> "Built-in routes: §e" + String.join("§f, §e", Routes.presetNames()) + "§f. Load one with /stray waypoints load <name>."))
				.then(argument("name", greedyString())
					.suggests((context, builder) -> SharedSuggestionProvider.suggest(Routes.presetNames(), builder))
					.executes(routes(c -> Routes.loadPreset(getString(c, "name")))))));
			root.then(literal("edit").executes(context -> open(parent -> new ItemEditScreen())));
			root.then(literal("casino").executes(context -> open(parent -> new CasinoScreen())));
			root.then(literal("chess").executes(context -> open(parent -> new ChessScreen())));
			root.then(literal("garden").then(GreenhousePaste.command()));
			root.then(GreenhousePaste.command());
			if (!Edition.LEGIT) { root.then(literal("farmkeys").executes(context -> FarmKeys.toggle())); }
			if (!Edition.LEGIT) { root.then(literal("fk").executes(context -> FarmKeys.toggle())); }
			root.then(musicCommand());
			root.then(RawmatsCommands.command());
			root.then(CollectionCommands.command());
			root.then(MarketSearch.command("ah", false));
			root.then(MarketSearch.command("bz", true));
			root.then(literal("calc").then(argument("sum", greedyString()).executes(context -> {
				String sum = getString(context, "sum");
				OptionalDouble value = MathText.eval(sum);
				context.getSource().sendFeedback(Component.literal("§bStray §8» §7" + (value.isPresent()
					? sum + " = §f" + MathText.format(value.getAsDouble())
					: "Can't work that out. Try §f/stray calc 5*64§7: + - * / ^ ( ), and s (64), e (160), k, m, b, t after a number.")));
				return Command.SINGLE_SUCCESS;
			})));
			root.then(EspCommands.command());
			root.then(literal("slayer").executes(context -> {
				for (String line : SlayerApi.debug(Minecraft.getInstance())) {
					context.getSource().sendFeedback(Chat.line("Slayer", line));
				}
				return Command.SINGLE_SUCCESS;
			}));
			if (!Edition.LEGIT) { root.then(LoadoutsCommands.command()); }
			if (!Edition.LEGIT) { root.then(WardrobeCommands.command()); }
			root.then(ProfileCommands.command());
			if (!Edition.LEGIT) { root.then(CommandRingCommands.command()); }
			root.then(literal("shortcuts").executes(context -> CommandShortcuts.open()));
			root.then(literal("crosshair").executes(context -> open(parent -> new CrosshairScreen(null))));
			root.then(literal("words").executes(context -> open(parent -> new VisualWordsScreen(null))));
			root.then(literal("filter").executes(context -> open(parent -> new ChatFilterScreen(null))));
			if (!Edition.LEGIT) {
				// /stray edge: arms edge jump (one jump at the next block edge, then off); again to cancel.
				root.then(literal("edge").executes(context -> {
					StrayConfig config = StrayConfig.get();
					config.edgeJump = !config.edgeJump;
					config.save();
					return say(context.getSource(), "Edge jump " + (config.edgeJump ? "§aarmed§7: jumps at the next edge, then turns off" : "§coff"));
				}));
				// /stray loadout <1-12>: silent swap to that loadout, the same way the pest
				// cooldown's auto loadout does it (hidden menu, click at tick start).
				root.then(literal("loadout")
					.then(argument("slot", integer(1, StrayConfig.LOADOUTS_PER_PAGE)).executes(context -> {
						int slot = getInteger(context, "slot");
						return say(context.getSource(), LoadoutSwap.queue(slot - 1) ? "Swapping to loadout §f" + slot : "§ca loadout swap is already running");
					})));
				// /stray etherwarp reset: start this room's etherwarp route over from point 1.
				root.then(literal("etherwarp").then(literal("reset").executes(context -> {
					EtherwarpAim.resetRoute();
					return say(context.getSource(), "Etherwarp route reset: next is point §f1");
				})).then(literal("edit").executes(context -> {
					// /stray etherwarp edit: toggles edit mode (middle click a block to add or remove a point).
					StrayConfig config = StrayConfig.get();
					config.etherwarpAimEdit = !config.etherwarpAimEdit;
					config.save();
					String text = "Etherwarp edit mode " + (config.etherwarpAimEdit ? "§aon§7: middle click a block to add or remove a point" : "§coff");
					if (config.etherwarpAimEdit && !config.etherwarpAim) {
						text += "\n§7Etherwarp aim itself is off: turn it on in Dungeons, or the points won't be made.";
					}
					return say(context.getSource(), text);
				})));
				root.then(literal("autoloadout").executes(context -> open(AutoLoadoutScreen::new)));
				root.then(literal("autopet").executes(context -> open(AutoPetScreen::new)));
				root.then(literal("autohotbar").executes(context -> open(AutoHotbarScreen::new)));
			}
			root.then(literal("keys").executes(context -> open(CommandKeysScreen::new)));
			if (!Edition.LEGIT) { root.then(literal("freecam").executes(context -> toggleFreecam())); }
			root.then(literal("editor").executes(context -> toggleEditor())
				.then(literal("as").then(argument("floor", word())
					.suggests((context, builder) -> {
						for (String option : new String[] {"f7", "m7", "off"}) {
							builder.suggest(option);
						}
						return builder.buildFuture();
					})
					.executes(context -> say(context.getSource(), EditArea.setAs(getString(context, "floor")))))));
			root.then(literal("titles").executes(context -> CustomTitle.open()));
			root.then(customizeCommand());
			// Only there for the accounts allowed in; stray.gay checks who it really is.
			root.then(literal("admin").requires(source -> DevTag.admin()).executes(context -> open(AdminScreen::new)));
			root.then(literal("devtag").requires(source -> DevTag.mine()).executes(context -> open(DevTagScreen::new)));
			root.then(LiveCommands.irc());
			root.then(stealCommand());
			root.then(PartyFinderStats.command());
			var brand = dispatcher.register(root);
			dispatcher.register(literal("st").redirect(brand));
			dispatcher.register(literal("voidmark").redirect(brand));
			dispatcher.register(literal("eisenmann").redirect(brand));
			var vm = literal("vm").executes(context -> openScreen());
			vm.then(literal("edit").executes(context -> open(parent -> new ItemEditScreen())));
			if (!Edition.LEGIT) { vm.then(literal("farmkeys").executes(context -> FarmKeys.toggle())); }
			if (!Edition.LEGIT) { vm.then(literal("fk").executes(context -> FarmKeys.toggle())); }
			vm.then(musicCommand());
			vm.then(RawmatsCommands.command());
			vm.then(EspCommands.command());
			if (!Edition.LEGIT) { vm.then(LoadoutsCommands.command()); }
			if (!Edition.LEGIT) { vm.then(WardrobeCommands.command()); }
			vm.then(ProfileCommands.command());
			if (!Edition.LEGIT) { vm.then(CommandRingCommands.command()); }
			vm.then(literal("shortcuts").executes(context -> CommandShortcuts.open()));
			vm.then(literal("keys").executes(context -> open(CommandKeysScreen::new)));
			if (!Edition.LEGIT) { vm.then(literal("freecam").executes(context -> toggleFreecam())); }
			vm.then(literal("editor").executes(context -> toggleEditor()));
			vm.then(literal("titles").executes(context -> CustomTitle.open()));
			vm.then(customizeCommand());
			vm.then(LiveCommands.irc());
			vm.then(stealCommand());
			vm.then(PartyFinderStats.command());
			dispatcher.register(vm);
			// M4 (BirdAddon): /m4wp add <class> <start> <end> | remove | export | import | load, and /bearstats.
			dispatcher.register(literal("m4wp")
				.executes(context -> run(() -> M4Stats.message(M4Waypoints.USAGE)))
				.then(literal("add")
					.executes(context -> run(() -> M4Stats.message(M4Waypoints.USAGE)))
					.then(argument("class", word())
						.then(argument("start", word())
							.then(argument("end", word()).executes(context ->
								run(() -> M4Waypoints.add(getString(context, "class"), getString(context, "start"), getString(context, "end"))))))))
				.then(literal("remove").executes(context -> run(M4Waypoints::remove)))
				.then(literal("export").executes(context -> run(M4Waypoints::export)))
				.then(literal("import").executes(context -> run(M4Waypoints::importFromClipboard)))
				.then(literal("load").executes(context -> {
					boolean ok = M4Waypoints.load(true);
					M4Stats.message(ok ? "Loaded BirdAddon's waypoints (config/odin/addons/m4waypoints.json)" : "No BirdAddon waypoint file found");
					return Command.SINGLE_SUCCESS;
				})));
			dispatcher.register(literal("bearstats")
				.then(argument("run", word())
					.then(argument("bear", integer(1, 9)).executes(context ->
						run(() -> M4Stats.showBear(getString(context, "run"), getInteger(context, "bear")))))));
			if (!Edition.LEGIT) {
				dispatcher.register(literal("loadouts").executes(context -> LoadoutsCommands.open()));
				dispatcher.register(literal("loadout").executes(context -> LoadoutsCommands.open()));
				dispatcher.register(literal("ld").executes(context -> LoadoutsCommands.open()));
				dispatcher.register(literal("wardrobe").executes(context -> WardrobeCommands.open()));
				dispatcher.register(literal("wd").executes(context -> WardrobeCommands.open()));
			}
			dispatcher.register(ProfileCommands.command());
			dispatcher.register(ProfileCommands.command("profile"));
			if (!Edition.LEGIT) { dispatcher.register(AutoClickerCommands.command()); }
			dispatcher.register(LiveCommands.irc());
			CommandShortcuts.register(dispatcher);
		});

		ClientTickEvents.START_CLIENT_TICK.register(client -> {
			if (!Edition.LEGIT) {
				SlotGuard.onTickStart();
				MenuSwapTest.onTickStart(client);
				LoadoutSwap.onStart(client);
				EmptyVacuum.onStart(client);
			}
			LassoReel.tick(client);
			if (!Edition.LEGIT) {
				FarmKeys.tick(client);
				EmptyVacuum.afterFarmKeys(client);
				LoadoutSwap.afterFarmKeys(client);
				AutoClicker.tick(client);
				AutoExperiments.tick(client);
			}
			ExperimentSolver.tick(client);
			if (!Edition.LEGIT) { AutoDna.tick(client); }
			if (!Edition.LEGIT) { AutoExcavator.tick(client); }
			if (itemAppearancesLoaded || !ItemIds.componentsReady()) {
				return;
			}
			try {
				ItemAppearance.reload();
				itemAppearancesLoaded = true;
			} catch (RuntimeException ignored) {
			}
		});

		ClientTickEvents.END_CLIENT_TICK.register(CorpseEsp::tick);
		ClientTickEvents.END_CLIENT_TICK.register(CorpseProfit::tick);
		ClientTickEvents.END_CLIENT_TICK.register(HotmRecorder::tick);
		ClientTickEvents.END_CLIENT_TICK.register(ScathaTimer::tick);
		ClientTickEvents.END_CLIENT_TICK.register(ChessNet::tick);
		ClientTickEvents.START_CLIENT_TICK.register(ChatStacker::tick);
		ClientTickEvents.START_CLIENT_TICK.register(MusicPartyShare::tick);
		if (!Edition.LEGIT) {
			ClientTickEvents.START_CLIENT_TICK.register(MineshaftParty::tick);
		}
		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			DungeonParty.tick(client);
			Kuudra.tick(client);
			DungeonStats.tick(client);
			// Dungeon map (read only).
			DungeonMap.tick(client);
			if (!Edition.LEGIT) {
				AlignTriggerbot.tick(client);
				F7Phase.tick(client);
				LeapRunner.tick(client);
				AutoLeap.tick(client);
				AutoI4.tick(client);
				SecretWaypoints.tick(client);
				InstantLeap.tick(client);
				TerminalSession.tick(client);
			}
			F7Titles.tick(client);
			TerminalHighlight.tick(client);
			OtherNames.tick(client);
			Routes.tick(client);
			PestAlert.tick();
			Commissions.tick(client);
			CommissionRates.tick(client);
			CompactChestChat.tick();
			Crystals.tick(client);
			MiningInfo.tick(client);
			HotmPlan.tick(client);
			PowderProgress.tick(client);
			MarketSearch.tick(client);
			CollectionTracker.tick(client);
			PositionAlerts.tick(client);
			SphinxSolver.tick(client);
			DianaGuess.tick(client);
			M4Features.clientTick();
			RunSplits.tick();
			if (!Edition.LEGIT) {
				AutoHotbar.tick(client);
				AutoPet.tick(client);
				AutoLoadout.tick(client);
			}
			if (!LeapMenu.active()) {
				LeapMenu.onContainerClosed();
			}
			pollMenuKeys(client);
			Freecam.tick(client);
			GhostBlocks.tick(client);
			WorldEditor.tick(client);
			CustomItems.tick();
			SharedCustomize.tick(client);
			Cs2Knives.tick(client);
			if (client.level != customizeLevel) {
				customizeLevel = client.level;
				CustomItems.clearWorldCaches();
				SlayerWorld.reset();
			}
			StrayConfig running = StrayConfig.get();
			SpotifySmtc.tick(running.musicHudEnabled && running.spotifyEnabled);
			SkyblockLocation.tick(client);
			RecentLobby.tick(client);
			SlayerApi.tick(client);
			if (SkyblockLocation.inSkyblock) {
				SlayerProfit.tick();
				SlayerRng.tick(client);
				SlayerKills.tick(client);
				SlayerLevel.tick(client);
				SlayerAlerts.tick();
				SlayerBosses.tick(client);
			}
			SlayerWorld.tick(client);
			SlayerFx.tick(client);
			ItemStorage.tick(client);
			StoragePreview.tick(client);
			StorageOverlay.tick(client);
			if (!Edition.LEGIT) { LoadoutsScreen.tickSwap(client); }
			if (!Edition.LEGIT) { WardrobeScreen.tickSwap(client); }
			if (!Edition.LEGIT) { PetsScreen.tick(client); }
			NoCursorReset.tick(client);
			ComposterTracker.tick(client);
			PestCooldown.tick(client);
			StrayDebug.tick(client);
			ConnectionPing.tick(client);
			RawmatsTracker.tick(client);
			MiningTracker.tick(client);
			TitaniumTracker.get().tick(client);
			GemstoneTracker.get().tick(client);
			ChestEsp.get().tick(client);
			PestEsp.tick(client);
			CrystalHollows.tick(client);
			Monochrome.tick();
			Schizophrenia.tick(client);
			SpaceRoof.tick(client);
			CrystalHollowsMap.tick(client);
			MetalDetector.tick(client);
			NucleusAlerts.tick(client);
			if (!Edition.LEGIT) {
				EtherwarpAim.tick(client);
				CommandRings.tick(client);
			}
			PipCapture.tick(client);
			AotvSim.tick();
			ShopCape.tick();
			StrayLive.tick(client);
			UiFontPack.tick(client);
		});

		ClientLevelEvents.AFTER_CLIENT_LEVEL_CHANGE.register((client, level) -> {
			PlayerStats.reset();
			if (!Edition.LEGIT) { FarmKeys.onWorldChange(); }
			MobGlowRenderer.reset();
			StarMobEsp.reset();
			ChestEsp.get().clear();
			PestEsp.reset();
			PestCooldown.reset();
			CropFever.reset();
			ScathaTimer.reset();
			M4.onWorldLoad();
			RunSplits.reset();
			P3StartTimer.reset();
			UltimateBlock.reset();
			if (!Edition.LEGIT) { AutoHarp.reset(); }
			if (!Edition.LEGIT) { AutoHotbar.onWorldChange(); }
			LassoReel.reset();
			if (!Edition.LEGIT) { EmptyVacuum.reset(); }
			PestPlotTp.reset();
			CrystalHollows.onWorldChange();
			MetalDetector.reset();
			ChatStacker.onWorldChange();
			if (!Edition.LEGIT) {
				EtherwarpAim.onWorldChange();
				CommandRings.onWorldChange();
			}
			NucleusAlerts.reset();
		});

		ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> {
			CrystalHollows.onWorldChange();
			MetalDetector.reset();
			ChatStacker.onWorldChange();
			MobGlowRenderer.reset();
			StarMobEsp.reset();
			resetSession();
			SkyblockProfileApi.load();
			ShopCape.onJoin();
			if (!Edition.LEGIT) { CommandRings.onWorldChange(); }
		});

		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
			if (!Edition.LEGIT) { FarmKeys.restore(); }
			SkyblockLocation.reset();
			resetSession();
			if (!Edition.LEGIT) { CommandRings.onWorldChange(); }
			ConnectionPing.reset();
			MiningTracker.reset();
			TitaniumTracker.get().clear();
			GemstoneTracker.get().clear();
			MiningWorldRenderer.onWorldChange();
			CorpseProfit.onWorldChange();
			ChestEsp.get().clear();
			resetGarden();
			MobGlowRenderer.reset();
			StarMobEsp.reset();
			if (!Edition.LEGIT) { LoadoutsScreen.resetPending(); }
			if (!Edition.LEGIT) { WardrobeScreen.resetPending(); }
			MotionBlurShaders.invalidate();
			CrystalHollows.reset();
			CrystalHollowsMap.close();
			MetalDetector.reset();
			StrayLive.disconnect();
		});

		ClientLifecycleEvents.CLIENT_STOPPING.register(client -> {
			if (!Edition.LEGIT) { FarmKeys.restore(); }
			PipCapture.stop();
			StrayLive.disconnect();
		});
	}

	private static void resetSession() {
		if (!Edition.LEGIT) {
			AutoClicker.reset();
			MenuSwapTest.reset();
			AutoExperiments.reset();
			AutoDna.reset();
			AutoExcavator.reset();
		}
		resetGarden();
		ComposterTracker.reset();
	}

	private static void resetGarden() {
		PestEsp.reset();
		PestCooldown.reset();
		CropFever.reset();
		ScathaTimer.reset();
		LassoReel.reset();
		if (!Edition.LEGIT) { EmptyVacuum.reset(); }
		PestPlotTp.reset();
	}

	private static LiteralArgumentBuilder<FabricClientCommandSource> stealCommand() {
		return literal("steal")
			.executes(context -> stealChat(NickSteal.statusLabel()))
			.then(literal("off").executes(context -> {
				NickSteal.stop();
				return stealChat("Stopped stealing.");
			}))
			.then(literal("debug").executes(context -> {
				String seen = NickSteal.lastSeen();
				return stealChat(seen.isEmpty() ? "No chat line with your name seen yet." : "Last line: " + seen);
			}))
			.then(argument("player", word()).executes(context -> {
				String name = getString(context, "player");
				NickSteal.steal(name);
				return stealChat("Stealing " + name + "…");
			}));
	}

	private static int stealChat(String text) {
		Chat.tell(Chat.line(text));
		return Command.SINGLE_SUCCESS;
	}

	private static LiteralArgumentBuilder<FabricClientCommandSource> musicCommand() {
		return literal("music")
			.executes(context -> MediaChat.nowPlaying())
			.then(literal("play").executes(context -> MediaChat.toggle()))
			.then(literal("pause").executes(context -> MediaChat.toggle()))
			.then(literal("next").executes(context -> MediaChat.skip(true)))
			.then(literal("prev").executes(context -> MediaChat.skip(false)))
			.then(literal("np").executes(context -> MediaChat.nowPlaying()));
	}

	private static void pollMenuKeys(Minecraft client) {
		StrayConfig config = StrayConfig.get();
		boolean gui = menuKeyHeld(config.openGuiKey);
		boolean loadouts = menuKeyHeld(config.openLoadoutsKey);
		boolean wardrobe = menuKeyHeld(config.openWardrobeKey);
		boolean profile = menuKeyHeld(config.openProfileKey);
		boolean freecam = menuKeyHeld(config.freecamKey);
		boolean editor = menuKeyHeld(config.editorKey);
		if (!ignoreMenuBinds(client)) {
			if (freecam && !wasFreecam && client.gui.screen() == null) {
				toggleFreecam();
			}
			if (editor && !wasEditor && (client.gui.screen() == null || client.gui.screen() instanceof EditorScreen)) {
				if (client.gui.screen() != null) {
					client.gui.setScreen(null);
				}
				toggleEditor();
			}
			if (gui && !wasGui) {
				handleOpenGui(client);
			}
			if (!Edition.LEGIT && loadouts && !wasLoadouts) {
				if (client.gui.screen() instanceof LoadoutsScreen screen) {
					screen.onClose();
				} else {
					LoadoutsCommands.open();
				}
			}
			if (!Edition.LEGIT && wardrobe && !wasWardrobe) {
				if (client.gui.screen() instanceof WardrobeScreen screen) {
					screen.onClose();
				} else {
					WardrobeCommands.open();
				}
			}
			if (profile && !wasProfile && StrayConfig.get().profileViewerEnabled) {
				if (client.gui.screen() instanceof ProfileViewerScreen screen) {
					screen.onClose();
				} else {
					ProfileCommands.open("");
				}
			}
		}
		wasGui = gui;
		wasLoadouts = loadouts;
		wasWardrobe = wardrobe;
		wasProfile = profile;
		wasFreecam = freecam;
		wasEditor = editor;
		if (!Edition.LEGIT) { EmptyVacuum.poll(client, ignoreMenuBinds(client)); }
		CommandKeys.tick(client, ignoreMenuBinds(client));
		PestPlotTp.poll(client, ignoreMenuBinds(client));
	}

	private static boolean ignoreMenuBinds(Minecraft client) {
		var screen = client.gui.screen();
		if (screen == null) {
			return false;
		}
		if (screen instanceof ChatScreen
			|| screen instanceof StrayScreen stray && stray.shouldIgnoreMenuBinds()
			|| screen instanceof ProfileViewerScreen viewer && viewer.queryFocused()
			|| screen.getFocused() instanceof EditBox
			|| screen instanceof CustomTitleScreen) {
			return true;
		}
		return !(screen instanceof StrayScreen
			|| (!Edition.LEGIT && (screen instanceof LoadoutsScreen || screen instanceof WardrobeScreen))
			|| screen instanceof ProfileViewerScreen
			|| screen instanceof HudEditorScreen
			|| screen instanceof ItemEditScreen
			|| screen instanceof CommandShortcutScreen);
	}

	private static void handleOpenGui(Minecraft client) {
		if (client.gui.screen() instanceof HudEditorScreen) {
			client.gui.setScreen(new StrayScreen());
		} else if (client.gui.screen() instanceof CommandShortcutScreen screen) {
			screen.onClose();
		} else if (client.gui.screen() instanceof StrayScreen screen) {
			screen.requestClose();
		} else if (client.gui.screen() instanceof ItemEditScreen) {
			client.gui.setScreen(null);
		} else {
			openScreen();
		}
	}

	private static int run(Runnable action) {
		action.run();
		return Command.SINGLE_SUCCESS;
	}

	private static int say(FabricClientCommandSource source, String text) {
		source.sendFeedback(Chat.line(text));
		return Command.SINGLE_SUCCESS;
	}

	/** Dev jars from main carry a commit. Release jars carry the mod version. */
	private static String currentVersion() {
		Optional<ModContainer> container = FabricLoader.getInstance().getModContainer("stray");
		String version = container
			.map(mod -> mod.getMetadata().getVersion().getFriendlyString())
			.filter(text -> !text.isBlank())
			.orElse("unknown");
		String sha = custom(container, "stray:sha");
		if (sha.isEmpty()) {
			return "dev".equals(custom(container, "stray:channel")) ? "dev build" : version;
		}
		return "dev build " + (sha.length() <= 7 ? sha : sha.substring(0, 7) + "...");
	}

	private static String custom(Optional<ModContainer> container, String key) {
		CustomValue value = container.map(mod -> mod.getMetadata().getCustomValue(key)).orElse(null);
		if (value == null) {
			return "";
		}
		try {
			String text = value.getAsString();
			return text == null ? "" : text.trim();
		} catch (Exception ignored) {
			return "";
		}
	}

	/** Sends /joininstance for a dungeon floor (the server queues you or your party). */
	private static int joinInstance(String instance) {
		Minecraft client = Minecraft.getInstance();
		if (client.player != null) {
			client.player.connection.sendCommand("joininstance " + instance);
		}
		return Command.SINGLE_SUCCESS;
	}

	/** Opens a screen after the chat screen closes, or that would close it again; {@code screen} gets the one open by then. */
	private static int open(Function<Screen, Screen> screen) {
		Minecraft client = Minecraft.getInstance();
		client.execute(() -> client.gui.setScreen(screen.apply(client.gui.screen())));
		return Command.SINGLE_SUCCESS;
	}

	private static int openScreen() {
		Minecraft client = Minecraft.getInstance();
		client.execute(() -> {
			if (client.gui.screen() instanceof StrayScreen screen) {
				screen.requestClose();
			} else {
				client.gui.setScreen(new StrayScreen());
			}
		});
		return Command.SINGLE_SUCCESS;
	}

	private static Object customizeLevel;

	/** /stray customize [reset]: edit the held item's look (SkyOcean port). */
	private static LiteralArgumentBuilder<FabricClientCommandSource> customizeCommand() {
		return literal("customize")
			.executes(context -> CustomizeScreen.openForHeld())
			.then(literal("reset").executes(context -> CustomizeScreen.resetHeld()));
	}

	private static int toggleFreecam() {
		if (!Edition.LEGIT) {
			Minecraft client = Minecraft.getInstance();
			client.execute(() -> {
				if (WorldEditor.active()) {
					WorldEditor.disable();
				} else {
					Freecam.toggle();
				}
			});
		}
		return Command.SINGLE_SUCCESS;
	}

	private static int toggleEditor() {
		Minecraft client = Minecraft.getInstance();
		client.execute(WorldEditor::toggle);
		return Command.SINGLE_SUCCESS;
	}

	/** /stray route ...: ordered waypoints per island. */
	private static LiteralArgumentBuilder<FabricClientCommandSource> routeCommand() {
		SuggestionProvider<FabricClientCommandSource> names = (context, builder) -> SharedSuggestionProvider.suggest(Routes.routeNames(), builder);
		var route = literal("route").executes(routes(c -> Routes.status()));
		route.then(literal("list").executes(routes(c -> Routes.list())));
		route.then(literal("create").then(argument("name", greedyString())
			.executes(routes(c -> Routes.create(getString(c, "name"))))));
		route.then(literal("select").then(argument("name", greedyString())
			.suggests(names)
			.executes(routes(c -> Routes.select(getString(c, "name"))))));
		route.then(literal("delete").then(argument("name", greedyString())
			.suggests(names)
			.executes(routes(c -> Routes.delete(getString(c, "name"))))));
		route.then(literal("add").executes(routes(c -> Routes.add("", false)))
			.then(argument("label", greedyString())
				.executes(routes(c -> Routes.add(getString(c, "label"), false)))));
		route.then(literal("addlook").executes(routes(c -> Routes.add("", true)))
			.then(argument("label", greedyString())
				.executes(routes(c -> Routes.add(getString(c, "label"), true)))));
		route.then(literal("insert").executes(routes(c -> Routes.insert("", false)))
			.then(argument("label", greedyString())
				.executes(routes(c -> Routes.insert(getString(c, "label"), false)))));
		route.then(literal("remove").executes(routes(c -> Routes.remove(0)))
			.then(argument("point", integer(1))
				.executes(routes(c -> Routes.remove(getInteger(c, "point"))))));
		route.then(literal("move").then(argument("from", integer(1))
			.then(argument("to", integer(1))
				.executes(routes(c -> Routes.move(
					getInteger(c, "from"), getInteger(c, "to")))))));
		route.then(literal("next").executes(routes(c -> Routes.step(1))));
		route.then(literal("back").executes(routes(c -> Routes.step(-1))));
		route.then(literal("skip").executes(routes(c -> Routes.step(1)))
			.then(argument("points", integer(1))
				.executes(routes(c -> Routes.step(getInteger(c, "points"))))));
		route.then(literal("goto").then(argument("point", integer(1))
			.executes(routes(c -> Routes.jump(getInteger(c, "point"))))));
		route.then(literal("reset").executes(routes(c -> Routes.jump(1))));
		route.then(literal("clear").executes(routes(c -> Routes.clearPoints())));
		route.then(literal("edit").executes(routes(c -> Routes.toggleEditing())));
		// Import from the clipboard: SkyHanni/Coleweight, Skyblocker, Skytils V1 or x y z lines.
		route.then(literal("import").executes(routes(c -> Routes.importText(clipboard(), "")))
			.then(argument("name", greedyString())
				.executes(routes(c -> Routes.importText(clipboard(), getString(c, "name"))))));
		return route;
	}

	private static String clipboard() {
		Minecraft client = Minecraft.getInstance();
		return client.keyboardHandler == null ? "" : client.keyboardHandler.getClipboard();
	}

	/** Runs the action and says what happened (and when the feature is off). */
	private static Command<FabricClientCommandSource> routes(Function<CommandContext<FabricClientCommandSource>, String> action) {
		return context -> {
			String said = action.apply(context);
			return say(context.getSource(), "§f" + said + (StrayConfig.get().routes ? "" : " §7(Routes is off: turn it on in World.)"));
		};
	}

	/** {@link #routes} for /stray waypoint. */
	private static Command<FabricClientCommandSource> waypoints(Supplier<String> action) {
		return context -> {
			String said = action.get();
			return say(context.getSource(), "§f" + said + (StrayConfig.get().waypoints ? "" : " Waypoints is off, so they don't show: turn it on in World."));
		};
	}

	/** /stray leaporder: the setup screen, or with one to four names, sets the Custom order. */
	private static LiteralArgumentBuilder<FabricClientCommandSource> leapOrderCommand() {
		RequiredArgumentBuilder<FabricClientCommandSource, String> chain = null;
		for (int i = 4; i >= 1; i--) {
			int count = i;
			var name = argument("player" + i, word())
				.suggests((context, builder) -> {
					for (DungeonParty.Member member : DungeonParty.others()) {
						if (member.name.toLowerCase(Locale.ROOT).startsWith(builder.getRemainingLowerCase())) {
							builder.suggest(member.name);
						}
					}
					return builder.buildFuture();
				})
				.executes(context -> {
					List<String> names = new ArrayList<>();
					for (int k = 1; k <= count; k++) {
						names.add(getString(context, "player" + k));
					}
					StrayConfig config = StrayConfig.get();
					LeapMenu.setCustomOrder(names);
					config.leapSorting = LeapMenu.CUSTOM;
					config.save();
					return say(context.getSource(), "Leap order set to §f" + String.join("§7, §f", names)
						+ (config.leapMenuEnabled ? "" : "\n§7The leap menu itself is off: turn it on in Dungeons."));
				});
			chain = chain == null ? name : name.then(chain);
		}
		return literal("leaporder").executes(context -> open(parent -> new LeapOrderScreen(null))).then(chain);
	}
}
