package dev.stray.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.brigadier.Command;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import dev.stray.client.combat.AutoClicker;
import dev.stray.client.combat.AutoClickerCommands;
import dev.stray.client.combat.AutoExperiments;
import dev.stray.client.combat.OdinClicks;
import dev.stray.client.debug.StrayDebug;
import dev.stray.client.dungeon.PartyFinderStats;
import dev.stray.client.farming.AutoDna;
import dev.stray.client.farming.CropFever;
import dev.stray.client.farming.PestCooldown;
import dev.stray.client.farming.PestLoadoutSwap;
import dev.stray.client.farming.PestEsp;
import dev.stray.client.farming.GardenPlots;
import dev.stray.client.farming.greenhouse.GreenhousePaste;
import dev.stray.client.menu.NoCursorReset;
import dev.stray.client.farming.EmptyVacuum;
import dev.stray.client.farming.PestPlotTp;
import dev.stray.client.farming.FarmKeys;
import dev.stray.client.hunting.LassoReel;
import dev.stray.client.farming.FarmingHud;
import dev.stray.client.farming.ComposterTracker;
import dev.stray.client.farming.JacobContestTracker;
import dev.stray.client.account.AccountStore;
import dev.stray.client.config.StrayConfig;
import dev.stray.client.location.SkyblockLocation;
import dev.stray.client.net.ConnectionPing;
import dev.stray.client.net.LiveCommands;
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
import dev.stray.client.mining.NucleusAlerts;
import dev.stray.client.mining.ScathaTimer;
import dev.stray.client.movement.AotvSim;
import dev.stray.client.movement.CommandRingCommands;
import dev.stray.client.movement.CommandRings;
import dev.stray.client.movement.PathWalker;
import dev.stray.client.pip.PipCapture;
import dev.stray.client.mining.MiningTracker;
import dev.stray.client.mining.TitaniumTracker;
import dev.stray.client.render.PestEspRenderer;
import dev.stray.client.render.ChestEspRenderer;
import dev.stray.client.render.ComposterHudRenderer;
import dev.stray.client.render.GardenHudRenderer;
import dev.stray.client.render.InventoryHudRenderer;
import dev.stray.client.render.MusicHudRenderer;
import dev.stray.client.render.PipHudRenderer;
import dev.stray.client.render.EntityHealthBars;
import dev.stray.client.render.NametagRenderer;
import dev.stray.client.render.RawmatsHudRenderer;
import dev.stray.client.render.MiningHudRenderer;
import dev.stray.client.render.MiningWorldRenderer;
import dev.stray.client.render.BlockOutlineGlow;
import dev.stray.client.render.EspCommands;
import dev.stray.client.render.MobGlowRenderer;
import dev.stray.client.render.StarMobEsp;
import dev.stray.client.render.VanillaHud;
import dev.stray.client.render.WatermarkRenderer;
import dev.stray.client.hud.CustomTitle;
import dev.stray.client.ui.CommandShortcutScreen;
import dev.stray.client.ui.CustomTitleScreen;
import dev.stray.client.ui.CommandShortcuts;
import dev.stray.client.ui.HudEditorScreen;
import dev.stray.client.ui.ItemEditScreen;
import dev.stray.client.ui.LoadoutsCommands;
import dev.stray.client.ui.LoadoutSwap;
import dev.stray.client.ui.LoadoutsScreen;
import dev.stray.client.ui.ProfileCommands;
import dev.stray.client.ui.ProfileViewerScreen;
import dev.stray.client.ui.WardrobeCommands;
import dev.stray.client.ui.WardrobeScreen;
import dev.stray.client.ui.Theme;
import dev.stray.client.ui.UiFontPack;
import dev.stray.client.ui.StrayScreen;
import dev.stray.client.util.Chat;
import dev.stray.client.visual.CustomCape;
import dev.stray.client.visual.EndSkyDecor;
import dev.stray.client.visual.NickSteal;
import dev.stray.client.visual.ShopCape;
import dev.stray.client.visual.motionblur.MotionBlurShaders;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import net.fabricmc.loader.api.metadata.CustomValue;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLevelEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;

import java.util.Optional;

public final class StrayClient implements ClientModInitializer {
	private static boolean itemAppearancesLoaded;
	private static boolean wasGui;
	private static boolean wasLoadouts;
	private static boolean wasLoadoutSwap;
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

	public static boolean strayHotkeys(Minecraft client) {
		return client != null && client.gui.screen() == null;
	}

	public static boolean menuKeyHeld(String keyName) {
		return OdinClicks.isPressed(OdinClicks.parseKey(keyName));
	}

	public static void syncMenuBindEdges() {
		StrayConfig config = StrayConfig.get();
		wasGui = menuKeyHeld(config.openGuiKey);
		wasLoadouts = menuKeyHeld(config.openLoadoutsKey);
		wasLoadoutSwap = menuKeyHeld(config.loadoutSwapKey);
		if (!dev.stray.Edition.LEGIT) { LoadoutSwap.syncEdge(); }
		if (!dev.stray.Edition.LEGIT) { EmptyVacuum.syncEdge(); }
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
		if (!OdinClicks.bound(mapped) || mapped.getType() != InputConstants.Type.KEYBOARD) {
			return false;
		}
		return event.key() == mapped.getValue();
	}

	@Override
	public void onInitializeClient() {
		StrayConfig.load();
		net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents.CLIENT_STOPPING.register(client -> StrayConfig.flushSave());
		if (!dev.stray.Edition.LEGIT) {
			AccountStore.load();
		}
		Theme.refresh();
		SkyblockItems.load();
		SkyblockRecipes.load();
		RawmatsTracker.init();
		CustomCape.init();
		dev.stray.client.visual.CustomSkin.init();
		NickSteal.init();
		MobGlowRenderer.init();
		BlockOutlineGlow.init();
		dev.stray.client.dungeon.TerminalHighlight.init();
		dev.stray.client.render.BoxWaypoints.init();
		dev.stray.client.mining.BreakProgress.init();
		dev.stray.client.dungeon.PositionAlerts.init();
		dev.stray.client.render.Routes.init();
		dev.stray.client.diana.DianaGuess.init();
		dev.stray.client.visual.Schizophrenia.init();
		dev.stray.client.visual.SpaceRoof.init();
		dev.stray.client.visual.SkyEditor.init();
		if (!dev.stray.Edition.LEGIT) {
			dev.stray.client.dungeon.EtherwarpAim.init();
		}
		dev.stray.client.editor.WorldEditor.init();
		StrayLive.init();
		if (!dev.stray.Edition.LEGIT) { PathWalker.init(); }
		if (!dev.stray.Edition.LEGIT) { CommandRings.init(); }
		dev.stray.client.visual.combat.KillBurst.init();
		dev.stray.client.visual.combat.SalvationBeam.init();
		dev.stray.client.visual.ChestFirstPerson.init();
		if (!dev.stray.Edition.LEGIT) { dev.stray.client.combat.Trajectories.init(); }
		MiningWorldRenderer.init();
		dev.stray.client.mining.CorpseEsp.init();
		ChestEspRenderer.init();
		PestEspRenderer.init();
		dev.stray.client.slayer.SlayerWorld.init();
		dev.stray.client.slayer.SlayerData.load();
		CrystalHollowsRenderer.init();
		dev.stray.client.dungeon.m4.M4World.init();
		if (!dev.stray.Edition.LEGIT) { dev.stray.client.item.AutoHotbar.init(); }
		if (!dev.stray.Edition.LEGIT) { dev.stray.client.dungeon.AlignTriggerbot.init(); }
		if (!dev.stray.Edition.LEGIT) { dev.stray.client.dungeon.autoleap.AutoLeap.init(); }
		if (!dev.stray.Edition.LEGIT) { dev.stray.client.dungeon.AutoI4.init(); }
		if (!dev.stray.Edition.LEGIT) {
			dev.stray.client.dungeon.WitherDoorEsp.init();
			dev.stray.client.dungeon.SecretWaypoints.init();
		}
		dev.stray.client.dungeon.map.Rooms.start();
		ClientReceiveMessageEvents.ALLOW_GAME.register((message, overlay) -> {
			if (!overlay) {
				String plain = message.getString();
				dev.stray.client.dungeon.DungeonParty.onChat(plain);
				dev.stray.client.dungeon.LeapMenu.onChat(plain);
				dev.stray.client.dungeon.F7Titles.onChat(plain);
				dev.stray.client.dungeon.map.DungeonScore.onChat(dev.stray.client.util.Text.strip(plain));
				dev.stray.client.render.ScoreboardStrip.onChat(dev.stray.client.util.Text.strip(plain).trim());
				dev.stray.client.dungeon.TerminalHighlight.onChat(plain);
				dev.stray.client.kuudra.Kuudra.onChat(dev.stray.client.util.Text.strip(plain).trim());
				if (!dev.stray.Edition.LEGIT) {
					dev.stray.client.dungeon.AlignTriggerbot.onChat(plain);
					dev.stray.client.dungeon.autoleap.F7Phase.onChat(plain);
					dev.stray.client.dungeon.autoleap.LeapRunner.onChat(plain);
					dev.stray.client.dungeon.autoleap.AutoLeap.onChat(plain);
					dev.stray.client.dungeon.AutoI4.onChat(plain);
					dev.stray.client.dungeon.WitherDoorEsp.onChat(dev.stray.client.util.Text.strip(plain));
				}
			}
			CropFever.onMessage(message, overlay);
			if (!dev.stray.Edition.LEGIT) { PestLoadoutSwap.onMessage(message, overlay); }
			PestCooldown.onMessage(message, overlay);
			dev.stray.client.farming.PestAlert.onMessage(message, overlay);
			if (!overlay) {
				dev.stray.client.mining.Commissions.onChat(dev.stray.client.util.Text.strip(message.getString()).trim());
				dev.stray.client.mining.Crystals.onChat(dev.stray.client.util.Text.strip(message.getString()).trim());
				dev.stray.client.mining.MiningInfo.onChat(dev.stray.client.util.Text.strip(message.getString()).trim());
				dev.stray.client.mining.CorpseEsp.onChat(dev.stray.client.util.Text.strip(message.getString()).trim());
				SkyblockProfileApi.onChat(dev.stray.client.util.Text.strip(message.getString()).trim());
				dev.stray.client.menu.TalismanGuide.onChat(dev.stray.client.util.Text.strip(message.getString()).trim());
				dev.stray.client.debug.HotmRecorder.onChat(dev.stray.client.util.Text.strip(message.getString()).trim());
			}
			ScathaTimer.onMessage(message, overlay);
			if (overlay) {
				// Dungeon map: secrets found in the current room.
				dev.stray.client.dungeon.map.DungeonMap.onActionBar(message.getString());
			}
			boolean slayerShow = overlay || dev.stray.client.slayer.SlayerApi.onChat(message);
			// M4 (BirdAddon): bear / bow / boss events from chat, and Hide Messages.
			boolean m4Show = overlay || dev.stray.client.dungeon.m4.M4.onChat(dev.stray.client.util.Text.strip(message.getString()));
			boolean chestShow = dev.stray.client.mining.CompactChestChat.allowChat(message, overlay);
			boolean sphinxShow = dev.stray.client.chat.SphinxSolver.allowChat(message, overlay);
			return CrystalHollows.allowChat(message, overlay) && chestShow && sphinxShow && slayerShow && m4Show
				&& dev.stray.client.chat.ChatFilter.allowChat(message, overlay);
		});
		FarmingHud.init();
		ComposterHudRenderer.init();
		GardenHudRenderer.init();
		WatermarkRenderer.init();
		InventoryHudRenderer.init();
		MusicHudRenderer.init();
		PipHudRenderer.init();
		RawmatsHudRenderer.init();
		MiningHudRenderer.init();
		NametagRenderer.init();
		EntityHealthBars.init();
		EndSkyDecor.init();
		VanillaHud.init();
		MediaSession.init();
		if (!dev.stray.Edition.LEGIT) { AutoExperiments.init(); }
		dev.stray.client.input.TextInput.init();
		if (!dev.stray.Edition.LEGIT) { AutoDna.init(); }
		if (!dev.stray.Edition.LEGIT) { dev.stray.client.mining.AutoExcavator.init(); }
		GardenPlots.init();
		GreenhousePaste.init();
		StoragePreview.init();
		dev.stray.client.debug.SmokeTest.init();

		ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) -> {
			// /f1-/f7 and /m1-/m7: join that floor, the way NoammAddons' !f / !m party commands do.
			String[] floorNames = {"ONE", "TWO", "THREE", "FOUR", "FIVE", "SIX", "SEVEN"};
			for (int floor = 1; floor <= 7; floor++) {
				String name = floorNames[floor - 1];
				dispatcher.register(ClientCommands.literal("f" + floor).executes(context -> joinInstance("CATACOMBS_FLOOR_" + name)));
				dispatcher.register(ClientCommands.literal("m" + floor).executes(context -> joinInstance("MASTER_CATACOMBS_FLOOR_" + name)));
			}
			dispatcher.register(dev.stray.client.item.ForgeCraftCommands.command());
			dispatcher.register(dev.stray.client.dungeon.PositionAlertCommands.command("posalert"));
			var root = ClientCommands.literal("stray").executes(context -> openScreen());
			// /stray hud: move and resize the HUD elements (the HUD editor).
			root.then(ClientCommands.literal("hud").executes(context -> openHudEditor()));
			// /stray posalert: the same as /posalert (Position alerts areas).
			root.then(dev.stray.client.dungeon.PositionAlertCommands.command("posalert"));
			// /stray beam: shows the Salvation beam now, to see how it looks.
			root.then(ClientCommands.literal("beam").executes(context -> {
				if (!dev.stray.client.visual.combat.SalvationBeam.show()) {
					context.getSource().sendFeedback(Chat.line("Join a world first."));
				}
				return Command.SINGLE_SUCCESS;
			}));
			root.then(ClientCommands.literal("version").executes(context -> {
				reportVersion(context.getSource());
				return Command.SINGLE_SUCCESS;
			}));
			root.then(StrayDebug.command());
			root.then(ClientCommands.literal("packets").executes(context -> {
				boolean on = !dev.stray.client.net.PacketDebug.enabled();
				dev.stray.client.net.PacketDebug.set(on);
				context.getSource().sendFeedback(Chat.line("Packet printing " + (on ? "§aon" : "§coff")
					+ "§7: every packet you send (except movement and keep-alive) is shown in chat."));
				return Command.SINGLE_SUCCESS;
			}));
			root.then(leapOrderCommand());
			root.then(ClientCommands.literal("leaptest").executes(context -> {
				boolean on = !dev.stray.client.dungeon.LeapMenu.testMode();
				dev.stray.client.dungeon.LeapMenu.setTestMode(on);
				dev.stray.client.net.PacketDebug.set(on);
				context.getSource().sendFeedback(Chat.line(on
					? "Leap test §aon§7: any chest or ender chest you open shows as the leap menu (panels = slots 11, 12, 14, 15, or 0-3 in small menus). Sent packets print in chat. Run again to stop."
					: "Leap test §coff§7, packet printing off."));
				return Command.SINGLE_SUCCESS;
			}));
			if (!dev.stray.Edition.LEGIT) {
				root.then(ClientCommands.literal("i4test").executes(context -> {
					Minecraft client = Minecraft.getInstance();
					if (client.player == null) {
						return 0;
					}
					if (dev.stray.client.dungeon.AutoI4.testMode()) {
						dev.stray.client.dungeon.AutoI4.stopTest(client);
						context.getSource().sendFeedback(Chat.line("I4 test §coff§7."));
						return Command.SINGLE_SUCCESS;
					}
					if (!StrayConfig.get().autoI4) {
						StrayConfig.get().autoI4 = true;
						StrayConfig.get().save();
					}
					dev.stray.client.dungeon.AutoI4.startTest(client);
					context.getSource().sendFeedback(Chat.line("I4 test §aon§7: a client-only device 15 blocks south of you lights up block by block. Hold a bow (shortbow) and stand still. Run again to stop."));
					return Command.SINGLE_SUCCESS;
				}));
				root.then(ClientCommands.literal("aligntest")
					.executes(context -> {
						if (dev.stray.client.dungeon.AlignTriggerbot.testMode()) {
							dev.stray.client.dungeon.AlignTriggerbot.stopTest();
							context.getSource().sendFeedback(Chat.line("Align test §coff§7. The triggerbot only works on the real F7 device again."));
							return Command.SINGLE_SUCCESS;
						}
						dev.stray.client.dungeon.AlignTriggerbot.startTest();
						enableAlign();
						context.getSource().sendFeedback(Chat.line("Align test §aon§7: no dungeon checks, solves any arrow device within 10 blocks. §8/stray aligntest build§7 builds one (needs cheats or op). Run again to stop."));
						return Command.SINGLE_SUCCESS;
					})
					.then(ClientCommands.literal("build").executes(context -> {
						Minecraft client = Minecraft.getInstance();
						if (client.player == null) {
							return 0;
						}
						dev.stray.client.dungeon.AlignTriggerbot.buildTest(client);
						enableAlign();
						context.getSource().sendFeedback(Chat.line("Align test §aon§7: building an arrow device in front of you (needs cheats or op). Look at an arrow to solve it. §8/stray aligntest§7 to stop."));
						return Command.SINGLE_SUCCESS;
					})));
			}
			root.then(ClientCommands.literal("waypoint")
				.then(ClientCommands.literal("add").executes(context -> waypointCommand(context.getSource(), dev.stray.client.render.BoxWaypoints::addHere)))
				.then(ClientCommands.literal("restyle").executes(context -> waypointCommand(context.getSource(), dev.stray.client.render.BoxWaypoints::restyleNearest)))
				.then(ClientCommands.literal("remove").executes(context -> waypointCommand(context.getSource(), dev.stray.client.render.BoxWaypoints::removeNearest)))
				.then(ClientCommands.literal("clear").executes(context -> waypointCommand(context.getSource(), dev.stray.client.render.BoxWaypoints::clear))));
			root.then(routeCommand());
			root.then(ClientCommands.literal("waypoints").then(ClientCommands.literal("load")
				.executes(c -> routeSay(c.getSource(), "Built-in routes: §e" + String.join("§f, §e", dev.stray.client.render.Routes.presetNames()) + "§f. Load one with /stray waypoints load <name>."))
				.then(ClientCommands.argument("name", StringArgumentType.greedyString())
					.suggests((context, builder) -> net.minecraft.commands.SharedSuggestionProvider.suggest(dev.stray.client.render.Routes.presetNames(), builder))
					.executes(c -> routeSay(c.getSource(), dev.stray.client.render.Routes.loadPreset(StringArgumentType.getString(c, "name")))))));
			root.then(ClientCommands.literal("debug").then(debugDev())
				// Noamm's /na sim: a chat line as if the server sent it (Goldor's line on a P3 sim server).
				.then(ClientCommands.literal("sim").then(ClientCommands.argument("message", com.mojang.brigadier.arguments.StringArgumentType.greedyString()).executes(context -> {
					String text = com.mojang.brigadier.arguments.StringArgumentType.getString(context, "message").replace('&', '§');
					Minecraft client = Minecraft.getInstance();
					client.execute(() -> client.gui.chatListener().handleSystemMessage(Component.literal(text), false));
					return Command.SINGLE_SUCCESS;
				})))
				.then(ClientCommands.literal("i4").executes(context -> {
					if (dev.stray.Edition.LEGIT) {
						return 0;
					}
					boolean on = dev.stray.client.dungeon.AutoI4.toggleDebug();
					context.getSource().sendFeedback(Chat.line("I4 debug " + (on ? "§aon§7: rod swap, mask swap and leap print here. With §f/stray debug dev§7 on, Auto I4 works on a P3 sim server; §f/stray debug sim [BOSS] Goldor: Who dares trespass into my domain?§7 starts the timings." : "§coff§7.")));
					if (on) {
						context.getSource().sendFeedback(Chat.line("I4", dev.stray.client.dungeon.AutoI4.status()));
					}
					return Command.SINGLE_SUCCESS;
				})));
			root.then(ClientCommands.literal("edit").executes(context -> openItemEdit()));
			root.then(ClientCommands.literal("casino").executes(context -> {
				Minecraft client = Minecraft.getInstance();
				client.execute(() -> client.gui.setScreen(new dev.stray.client.casino.CasinoScreen()));
				return Command.SINGLE_SUCCESS;
			}));
			root.then(ClientCommands.literal("garden").then(GreenhousePaste.command()));
			root.then(GreenhousePaste.command());
			if (!dev.stray.Edition.LEGIT) { root.then(ClientCommands.literal("farmkeys").executes(context -> FarmKeys.toggle())); }
			if (!dev.stray.Edition.LEGIT) { root.then(ClientCommands.literal("fk").executes(context -> FarmKeys.toggle())); }
			root.then(musicCommand());
			root.then(RawmatsCommands.command());
			root.then(ClientCommands.literal("calc").then(ClientCommands.argument("sum", com.mojang.brigadier.arguments.StringArgumentType.greedyString()).executes(context -> {
				String sum = com.mojang.brigadier.arguments.StringArgumentType.getString(context, "sum");
				java.util.OptionalDouble value = dev.stray.client.util.MathText.eval(sum);
				context.getSource().sendFeedback(Component.literal("§bStray §8» §7" + (value.isPresent()
					? sum + " = §f" + dev.stray.client.util.MathText.format(value.getAsDouble())
					: "Can't work that out. Try §f/stray calc 5*64§7: + - * / ^ ( ), and s (64), e (160), k, m, b, t after a number.")));
				return Command.SINGLE_SUCCESS;
			})));
			root.then(EspCommands.command());
			root.then(ClientCommands.literal("slayer").executes(context -> {
				for (String line : dev.stray.client.slayer.SlayerApi.debug(Minecraft.getInstance())) {
					context.getSource().sendFeedback(Chat.line("Slayer", line));
				}
				return Command.SINGLE_SUCCESS;
			}));
			if (!dev.stray.Edition.LEGIT) { root.then(LoadoutsCommands.command()); }
			if (!dev.stray.Edition.LEGIT) { root.then(WardrobeCommands.command()); }
			root.then(ProfileCommands.command());
			if (!dev.stray.Edition.LEGIT) { root.then(CommandRingCommands.command()); }
			root.then(ClientCommands.literal("shortcuts").executes(context -> CommandShortcuts.open()));
			root.then(ClientCommands.literal("crosshair").executes(context -> {
				Minecraft client = Minecraft.getInstance();
				client.execute(() -> client.gui.setScreen(new dev.stray.client.ui.CrosshairScreen(null)));
				return Command.SINGLE_SUCCESS;
			}));
			root.then(ClientCommands.literal("words").executes(context -> {
				Minecraft client = Minecraft.getInstance();
				client.execute(() -> client.gui.setScreen(new dev.stray.client.ui.VisualWordsScreen(null)));
				return Command.SINGLE_SUCCESS;
			}));
			root.then(ClientCommands.literal("filter").executes(context -> {
				Minecraft client = Minecraft.getInstance();
				client.execute(() -> client.gui.setScreen(new dev.stray.client.ui.ChatFilterScreen(null)));
				return Command.SINGLE_SUCCESS;
			}));
			if (!dev.stray.Edition.LEGIT) {
				// /stray edge: arms edge jump (one jump at the next block edge, then off); again to cancel.
				root.then(ClientCommands.literal("edge").executes(context -> {
					StrayConfig config = StrayConfig.get();
					config.edgeJump = !config.edgeJump;
					config.save();
					context.getSource().sendFeedback(Chat.line("Edge jump " + (config.edgeJump ? "§aarmed§7: jumps at the next edge, then turns off" : "§coff")));
					return Command.SINGLE_SUCCESS;
				}));
				// /stray loadout <1-9>: silent swap to that loadout, the same way the pest
				// cooldown's auto loadout does it (hidden menu, click at tick start).
				root.then(ClientCommands.literal("loadout")
					.then(ClientCommands.argument("slot", com.mojang.brigadier.arguments.IntegerArgumentType.integer(1, 9)).executes(context -> {
						int slot = com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(context, "slot");
						if (LoadoutSwap.queue(slot - 1)) {
							context.getSource().sendFeedback(Chat.line("Swapping to loadout §f" + slot));
						} else {
							context.getSource().sendFeedback(Chat.line("§ca loadout swap is already running"));
						}
						return Command.SINGLE_SUCCESS;
					})));
				// /stray etherwarp reset: start this room's etherwarp route over from point 1.
				root.then(ClientCommands.literal("etherwarp").then(ClientCommands.literal("reset").executes(context -> {
					dev.stray.client.dungeon.EtherwarpAim.resetRoute();
					context.getSource().sendFeedback(Chat.line("Etherwarp route reset: next is point §f1"));
					return Command.SINGLE_SUCCESS;
				})).then(ClientCommands.literal("edit").executes(context -> {
					// /stray etherwarp edit: toggles edit mode (middle click a block to add or remove a point).
					StrayConfig config = StrayConfig.get();
					config.etherwarpAimEdit = !config.etherwarpAimEdit;
					config.save();
					String text = "Etherwarp edit mode " + (config.etherwarpAimEdit ? "§aon§7: middle click a block to add or remove a point" : "§coff");
					if (config.etherwarpAimEdit && !config.etherwarpAim) {
						text += "\n§7Etherwarp aim itself is off: turn it on in Dungeons, or the points won't be made.";
					}
					context.getSource().sendFeedback(Chat.line(text));
					return Command.SINGLE_SUCCESS;
				})));
				root.then(ClientCommands.literal("autoloadout").executes(context -> {
					Minecraft mc = Minecraft.getInstance();
					mc.execute(() -> mc.gui.setScreen(new dev.stray.client.ui.AutoLoadoutScreen(mc.gui.screen())));
					return Command.SINGLE_SUCCESS;
				}));
				root.then(ClientCommands.literal("autopet").executes(context -> {
					Minecraft mc = Minecraft.getInstance();
					mc.execute(() -> mc.gui.setScreen(new dev.stray.client.ui.AutoPetScreen(mc.gui.screen())));
					return Command.SINGLE_SUCCESS;
				}));
				root.then(ClientCommands.literal("autohotbar").executes(context -> {
					Minecraft mc = Minecraft.getInstance();
					mc.execute(() -> mc.gui.setScreen(new dev.stray.client.ui.AutoHotbarScreen(mc.gui.screen())));
					return Command.SINGLE_SUCCESS;
				}));
			}
			root.then(ClientCommands.literal("keys").executes(context -> openCommandKeys()));
			if (!dev.stray.Edition.LEGIT) { root.then(ClientCommands.literal("freecam").executes(context -> toggleFreecam())); }
			root.then(ClientCommands.literal("editor").executes(context -> toggleEditor())
				.then(ClientCommands.literal("as").then(ClientCommands.argument("floor", StringArgumentType.word())
					.suggests((context, builder) -> {
						for (String option : new String[] {"f7", "m7", "off"}) {
							builder.suggest(option);
						}
						return builder.buildFuture();
					})
					.executes(context -> {
						context.getSource().sendFeedback(Chat.line(dev.stray.client.editor.EditArea.setAs(StringArgumentType.getString(context, "floor"))));
						return Command.SINGLE_SUCCESS;
					}))));
			root.then(ClientCommands.literal("titles").executes(context -> CustomTitle.open()));
			root.then(customizeCommand());
			// Only there on the owner's account; stray.gay checks who it really is.
			root.then(ClientCommands.literal("admin").requires(source -> dev.stray.client.visual.DevTag.mine()).executes(context -> {
				Minecraft mc = Minecraft.getInstance();
				mc.execute(() -> mc.gui.setScreen(new dev.stray.client.ui.AdminScreen(mc.gui.screen())));
				return Command.SINGLE_SUCCESS;
			}));
			root.then(ClientCommands.literal("devtag").requires(source -> dev.stray.client.visual.DevTag.mine()).executes(context -> {
				Minecraft mc = Minecraft.getInstance();
				mc.execute(() -> mc.gui.setScreen(new dev.stray.client.ui.DevTagScreen(mc.gui.screen())));
				return Command.SINGLE_SUCCESS;
			}));
			root.then(LiveCommands.irc());
			root.then(stealCommand());
			root.then(PartyFinderStats.command());
			var brand = dispatcher.register(root);
			dispatcher.register(ClientCommands.literal("st").redirect(brand));
			dispatcher.register(ClientCommands.literal("voidmark").redirect(brand));
			dispatcher.register(ClientCommands.literal("eisenmann").redirect(brand));
			var vm = ClientCommands.literal("vm").executes(context -> openScreen());
			vm.then(ClientCommands.literal("edit").executes(context -> openItemEdit()));
			if (!dev.stray.Edition.LEGIT) { vm.then(ClientCommands.literal("farmkeys").executes(context -> FarmKeys.toggle())); }
			if (!dev.stray.Edition.LEGIT) { vm.then(ClientCommands.literal("fk").executes(context -> FarmKeys.toggle())); }
			vm.then(musicCommand());
			vm.then(RawmatsCommands.command());
			vm.then(EspCommands.command());
			if (!dev.stray.Edition.LEGIT) { vm.then(LoadoutsCommands.command()); }
			if (!dev.stray.Edition.LEGIT) { vm.then(WardrobeCommands.command()); }
			vm.then(ProfileCommands.command());
			if (!dev.stray.Edition.LEGIT) { vm.then(CommandRingCommands.command()); }
			vm.then(ClientCommands.literal("shortcuts").executes(context -> CommandShortcuts.open()));
			vm.then(ClientCommands.literal("keys").executes(context -> openCommandKeys()));
			if (!dev.stray.Edition.LEGIT) { vm.then(ClientCommands.literal("freecam").executes(context -> toggleFreecam())); }
			vm.then(ClientCommands.literal("editor").executes(context -> toggleEditor()));
			vm.then(ClientCommands.literal("titles").executes(context -> CustomTitle.open()));
			vm.then(customizeCommand());
			vm.then(LiveCommands.irc());
			vm.then(stealCommand());
			vm.then(PartyFinderStats.command());
			dispatcher.register(vm);
			// M4 (BirdAddon): /m4wp add <class> <start> <end> | remove | export | import | load, and /bearstats.
			dispatcher.register(ClientCommands.literal("m4wp")
				.executes(context -> {
					dev.stray.client.dungeon.m4.M4Stats.message(dev.stray.client.dungeon.m4.M4Waypoints.USAGE);
					return Command.SINGLE_SUCCESS;
				})
				.then(ClientCommands.literal("add")
					.executes(context -> {
						dev.stray.client.dungeon.m4.M4Stats.message(dev.stray.client.dungeon.m4.M4Waypoints.USAGE);
						return Command.SINGLE_SUCCESS;
					})
					.then(ClientCommands.argument("class", StringArgumentType.word())
						.then(ClientCommands.argument("start", StringArgumentType.word())
							.then(ClientCommands.argument("end", StringArgumentType.word()).executes(context -> {
								dev.stray.client.dungeon.m4.M4Waypoints.add(
									StringArgumentType.getString(context, "class"),
									StringArgumentType.getString(context, "start"),
									StringArgumentType.getString(context, "end"));
								return Command.SINGLE_SUCCESS;
							})))))
				.then(ClientCommands.literal("remove").executes(context -> {
					dev.stray.client.dungeon.m4.M4Waypoints.remove();
					return Command.SINGLE_SUCCESS;
				}))
				.then(ClientCommands.literal("export").executes(context -> {
					dev.stray.client.dungeon.m4.M4Waypoints.export();
					return Command.SINGLE_SUCCESS;
				}))
				.then(ClientCommands.literal("import").executes(context -> {
					dev.stray.client.dungeon.m4.M4Waypoints.importFromClipboard();
					return Command.SINGLE_SUCCESS;
				}))
				.then(ClientCommands.literal("load").executes(context -> {
					boolean ok = dev.stray.client.dungeon.m4.M4Waypoints.load(true);
					dev.stray.client.dungeon.m4.M4Stats.message(ok ? "Loaded BirdAddon's waypoints (config/odin/addons/m4waypoints.json)" : "No BirdAddon waypoint file found");
					return Command.SINGLE_SUCCESS;
				})));
			dispatcher.register(ClientCommands.literal("bearstats")
				.then(ClientCommands.argument("run", StringArgumentType.word())
					.then(ClientCommands.argument("bear", com.mojang.brigadier.arguments.IntegerArgumentType.integer(1, 9)).executes(context -> {
						dev.stray.client.dungeon.m4.M4Stats.showBear(
							StringArgumentType.getString(context, "run"),
							com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(context, "bear"));
						return Command.SINGLE_SUCCESS;
					}))));
			if (!dev.stray.Edition.LEGIT) { dispatcher.register(ClientCommands.literal("loadouts").executes(context -> LoadoutsCommands.open())); }
			if (!dev.stray.Edition.LEGIT) { dispatcher.register(ClientCommands.literal("loadout").executes(context -> LoadoutsCommands.open())); }
			if (!dev.stray.Edition.LEGIT) { dispatcher.register(ClientCommands.literal("ld").executes(context -> LoadoutsCommands.open())); }
			if (!dev.stray.Edition.LEGIT) { dispatcher.register(ClientCommands.literal("wardrobe").executes(context -> WardrobeCommands.open())); }
			if (!dev.stray.Edition.LEGIT) { dispatcher.register(ClientCommands.literal("wd").executes(context -> WardrobeCommands.open())); }
			dispatcher.register(ProfileCommands.command());
			dispatcher.register(ProfileCommands.command("profile"));
			if (!dev.stray.Edition.LEGIT) { dispatcher.register(AutoClickerCommands.command()); }
			dispatcher.register(LiveCommands.irc());
			CommandShortcuts.register(dispatcher);
		});

		ClientTickEvents.START_CLIENT_TICK.register(client -> {
			if (!dev.stray.Edition.LEGIT) { dev.stray.client.net.SlotGuard.onTickStart(); }
			if (!dev.stray.Edition.LEGIT) { dev.stray.client.debug.MenuSwapTest.onTickStart(client); }
			if (!dev.stray.Edition.LEGIT) { LoadoutSwap.onStart(client); }
			if (!dev.stray.Edition.LEGIT) { EmptyVacuum.onStart(client); }
			LassoReel.tick(client);
			if (!dev.stray.Edition.LEGIT) { FarmKeys.tick(client); }
			if (!dev.stray.Edition.LEGIT) { EmptyVacuum.afterFarmKeys(client); }
			if (!dev.stray.Edition.LEGIT) { LoadoutSwap.afterFarmKeys(client); }
			if (!dev.stray.Edition.LEGIT) { AutoClicker.tick(client); }
			if (!dev.stray.Edition.LEGIT) { AutoExperiments.tick(client); }
			dev.stray.client.menu.ExperimentSolver.tick(client);
			if (!dev.stray.Edition.LEGIT) { AutoDna.tick(client); }
			if (!dev.stray.Edition.LEGIT) { dev.stray.client.mining.AutoExcavator.tick(client); }
			if (itemAppearancesLoaded) {
				return;
			}
			if (!ItemIds.componentsReady()) {
				return;
			}
			try {
				ItemAppearance.reload();
				itemAppearancesLoaded = true;
			} catch (RuntimeException ignored) {
			}
		});

		ClientTickEvents.END_CLIENT_TICK.register(dev.stray.client.mining.CorpseEsp::tick);
		ClientTickEvents.END_CLIENT_TICK.register(dev.stray.client.debug.HotmRecorder::tick);
		ClientTickEvents.END_CLIENT_TICK.register(ScathaTimer::tick);
		ClientTickEvents.START_CLIENT_TICK.register(dev.stray.client.chat.ChatStacker::tick);
		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			dev.stray.client.dungeon.DungeonParty.tick(client);
			dev.stray.client.kuudra.Kuudra.tick(client);
			// Dungeon map (read only).
			dev.stray.client.dungeon.map.DungeonMap.tick(client);
			if (!dev.stray.Edition.LEGIT) { dev.stray.client.dungeon.AlignTriggerbot.tick(client); }
			if (!dev.stray.Edition.LEGIT) {
				dev.stray.client.dungeon.autoleap.F7Phase.tick(client);
				dev.stray.client.dungeon.autoleap.LeapRunner.tick(client);
				dev.stray.client.dungeon.autoleap.AutoLeap.tick(client);
				dev.stray.client.dungeon.AutoI4.tick(client);
				dev.stray.client.dungeon.SecretWaypoints.tick(client);
				dev.stray.client.dungeon.autoleap.InstantLeap.tick(client);
			}
			if (!dev.stray.Edition.LEGIT) { dev.stray.client.dungeon.terminal.TerminalSession.tick(client); }
			dev.stray.client.dungeon.F7Titles.tick(client);
			dev.stray.client.dungeon.TerminalHighlight.tick(client);
			dev.stray.client.visual.OtherNames.tick(client);
			dev.stray.client.render.Routes.tick(client);
			dev.stray.client.farming.PestAlert.tick();
			dev.stray.client.mining.Commissions.tick(client);
			dev.stray.client.mining.CommissionRates.tick(client);
			dev.stray.client.mining.CompactChestChat.tick();
			dev.stray.client.mining.Crystals.tick(client);
			dev.stray.client.mining.MiningInfo.tick(client);
			dev.stray.client.dungeon.PositionAlerts.tick(client);
			dev.stray.client.chat.SphinxSolver.tick(client);
			dev.stray.client.diana.DianaGuess.tick(client);
			dev.stray.client.dungeon.m4.M4Features.clientTick();
			dev.stray.client.dungeon.RunSplits.tick();
			if (!dev.stray.Edition.LEGIT) { dev.stray.client.item.AutoHotbar.tick(client); }
			if (!dev.stray.Edition.LEGIT) { dev.stray.client.item.AutoPet.tick(client); }
			if (!dev.stray.Edition.LEGIT) { dev.stray.client.item.AutoLoadout.tick(client); }
			if (!dev.stray.client.dungeon.LeapMenu.active()) {
				dev.stray.client.dungeon.LeapMenu.onContainerClosed();
			}
			pollMenuKeys(client);
			dev.stray.client.movement.Freecam.tick(client);
			dev.stray.client.editor.GhostBlocks.visible(() -> dev.stray.client.editor.GhostBlocks.tick(client));
			dev.stray.client.editor.WorldEditor.tick(client);
			dev.stray.client.item.custom.CustomItems.tick();
			dev.stray.client.item.custom.SharedCustomize.tick(client);
			dev.stray.client.cs2.Cs2Knives.tick(client);
			if (client.level != customizeLevel) {
				customizeLevel = client.level;
				dev.stray.client.item.custom.CustomItems.clearWorldCaches();
				dev.stray.client.slayer.SlayerWorld.reset();
			}
			StrayConfig running = StrayConfig.get();
			SpotifySmtc.tick(running.musicHudEnabled && running.spotifyEnabled);
			SkyblockLocation.tick(client);
			dev.stray.client.location.RecentLobby.tick(client);
			dev.stray.client.slayer.SlayerApi.tick(client);
			if (SkyblockLocation.inSkyblock) {
				dev.stray.client.slayer.SlayerProfit.tick();
				dev.stray.client.slayer.SlayerRng.tick(client);
				dev.stray.client.slayer.SlayerKills.tick(client);
				dev.stray.client.slayer.SlayerLevel.tick(client);
				dev.stray.client.slayer.SlayerAlerts.tick();
				dev.stray.client.slayer.SlayerBosses.tick(client);
			}
			dev.stray.client.slayer.SlayerWorld.tick(client);
			dev.stray.client.slayer.SlayerFx.tick(client);
			ItemStorage.tick(client);
			StoragePreview.tick(client);
			dev.stray.client.menu.StorageOverlay.tick(client);
			if (!dev.stray.Edition.LEGIT) { LoadoutsScreen.tickSwap(client); }
			if (!dev.stray.Edition.LEGIT) { WardrobeScreen.tickSwap(client); }
			NoCursorReset.tick(client);
			JacobContestTracker.tick(client);
			ComposterTracker.tick(client);
			PestCooldown.tick(client);
			StrayDebug.tick(client);
			ConnectionPing.tick(client);
			RawmatsTracker.tick(client);
			MiningTracker.tick(client);
			TitaniumTracker.get().tick(client);
			dev.stray.client.mining.GemstoneTracker.get().tick(client);
			ChestEsp.get().tick(client);
			PestEsp.tick(client);
			CrystalHollows.tick(client);
			dev.stray.client.visual.Monochrome.tick();
			dev.stray.client.visual.Schizophrenia.tick(client);
			dev.stray.client.visual.SpaceRoof.tick(client);
			CrystalHollowsMap.tick(client);
			NucleusAlerts.tick(client);
			if (!dev.stray.Edition.LEGIT) {
				dev.stray.client.dungeon.EtherwarpAim.tick(client);
			}
			if (!dev.stray.Edition.LEGIT) { CommandRings.tick(client); }
			if (!dev.stray.Edition.LEGIT) { PathWalker.tick(client); }
			PipCapture.tick(client);
			AotvSim.tick();
			ShopCape.tick();
			StrayLive.tick(client);
			UiFontPack.tick(client);
		});

		ClientLevelEvents.AFTER_CLIENT_LEVEL_CHANGE.register((client, level) -> {
			dev.stray.client.hud.PlayerStats.reset();
			if (!dev.stray.Edition.LEGIT) { FarmKeys.onWorldChange(); }
			MobGlowRenderer.reset();
			StarMobEsp.reset();
			ChestEsp.get().clear();
			PestEsp.reset();
			PestCooldown.reset();
			CropFever.reset();
			ScathaTimer.reset();
			dev.stray.client.dungeon.m4.M4.onWorldLoad();
			dev.stray.client.dungeon.RunSplits.reset();
			dev.stray.client.dungeon.P3StartTimer.reset();
			if (!dev.stray.Edition.LEGIT) { dev.stray.client.menu.AutoHarp.reset(); }
			if (!dev.stray.Edition.LEGIT) { dev.stray.client.item.AutoHotbar.onWorldChange(); }
			LassoReel.reset();
			if (!dev.stray.Edition.LEGIT) { EmptyVacuum.reset(); }
			PestPlotTp.reset();
			CrystalHollows.onWorldChange();
			dev.stray.client.chat.ChatStacker.onWorldChange();
			if (!dev.stray.Edition.LEGIT) { dev.stray.client.dungeon.EtherwarpAim.onWorldChange(); }
			if (!dev.stray.Edition.LEGIT) { CommandRings.onWorldChange(); }
			if (!dev.stray.Edition.LEGIT) { PathWalker.stop(false); }
			NucleusAlerts.reset();
		});

		ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> {
			CrystalHollows.onWorldChange();
			dev.stray.client.chat.ChatStacker.onWorldChange();
			MobGlowRenderer.reset();
			StarMobEsp.reset();
			if (!dev.stray.Edition.LEGIT) { AutoClicker.reset(); }
			if (!dev.stray.Edition.LEGIT) { dev.stray.client.debug.MenuSwapTest.reset(); }
			if (!dev.stray.Edition.LEGIT) { AutoExperiments.reset(); }
			if (!dev.stray.Edition.LEGIT) { AutoDna.reset(); }
			if (!dev.stray.Edition.LEGIT) { dev.stray.client.mining.AutoExcavator.reset(); }
			PestEsp.reset();
			PestCooldown.reset();
			CropFever.reset();
			ScathaTimer.reset();
			LassoReel.reset();
			if (!dev.stray.Edition.LEGIT) { EmptyVacuum.reset(); }
			PestPlotTp.reset();
			JacobContestTracker.reset();
			ComposterTracker.reset();
			SkyblockProfileApi.load();
			ShopCape.onJoin();
			if (!dev.stray.Edition.LEGIT) { CommandRings.onWorldChange(); }
		});

		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
			if (!dev.stray.Edition.LEGIT) { FarmKeys.restore(); }
			SkyblockLocation.reset();
			if (!dev.stray.Edition.LEGIT) { AutoClicker.reset(); }
			if (!dev.stray.Edition.LEGIT) { dev.stray.client.debug.MenuSwapTest.reset(); }
			if (!dev.stray.Edition.LEGIT) { AutoExperiments.reset(); }
			if (!dev.stray.Edition.LEGIT) { AutoDna.reset(); }
			if (!dev.stray.Edition.LEGIT) { dev.stray.client.mining.AutoExcavator.reset(); }
			PestEsp.reset();
			PestCooldown.reset();
			CropFever.reset();
			ScathaTimer.reset();
			LassoReel.reset();
			if (!dev.stray.Edition.LEGIT) { EmptyVacuum.reset(); }
			PestPlotTp.reset();
			JacobContestTracker.reset();
			ComposterTracker.reset();
			if (!dev.stray.Edition.LEGIT) { CommandRings.onWorldChange(); }
			ConnectionPing.reset();
			MiningTracker.reset();
			TitaniumTracker.get().clear();
			dev.stray.client.mining.GemstoneTracker.get().clear();
			dev.stray.client.render.MiningWorldRenderer.onWorldChange();
			ChestEsp.get().clear();
			PestEsp.reset();
			PestCooldown.reset();
			CropFever.reset();
			ScathaTimer.reset();
			LassoReel.reset();
			if (!dev.stray.Edition.LEGIT) { EmptyVacuum.reset(); }
			PestPlotTp.reset();
			MobGlowRenderer.reset();
			StarMobEsp.reset();
			if (!dev.stray.Edition.LEGIT) { LoadoutsScreen.resetPending(); }
			if (!dev.stray.Edition.LEGIT) { WardrobeScreen.resetPending(); }
			MotionBlurShaders.invalidate();
			CrystalHollows.reset();
			CrystalHollowsMap.close();
			StrayLive.disconnect();
		});

		ClientLifecycleEvents.CLIENT_STOPPING.register(client -> {
			if (!dev.stray.Edition.LEGIT) { FarmKeys.restore(); }
			PipCapture.stop();
			StrayLive.disconnect();
		});
	}

	private static LiteralArgumentBuilder<FabricClientCommandSource> stealCommand() {
		return ClientCommands.literal("steal")
			.executes(context -> {
				stealChat(NickSteal.statusLabel());
				return Command.SINGLE_SUCCESS;
			})
			.then(ClientCommands.literal("off").executes(context -> {
				NickSteal.stop();
				stealChat("Stopped stealing.");
				return Command.SINGLE_SUCCESS;
			}))
			.then(ClientCommands.literal("debug").executes(context -> {
				String seen = NickSteal.lastSeen();
				stealChat(seen.isEmpty() ? "No chat line with your name seen yet." : "Last line: " + seen);
				return Command.SINGLE_SUCCESS;
			}))
			.then(ClientCommands.argument("player", StringArgumentType.word()).executes(context -> {
				String name = StringArgumentType.getString(context, "player");
				NickSteal.steal(name);
				stealChat("Stealing " + name + "…");
				return Command.SINGLE_SUCCESS;
			}));
	}

	private static void stealChat(String text) {
		Minecraft client = Minecraft.getInstance();
		if (client.gui != null) {
			client.gui.hud.getChat().addClientSystemMessage(Chat.line(text));
		}
	}

	private static LiteralArgumentBuilder<FabricClientCommandSource> musicCommand() {
		return ClientCommands.literal("music")
			.executes(context -> MediaChat.nowPlaying())
			.then(ClientCommands.literal("play").executes(context -> MediaChat.toggle()))
			.then(ClientCommands.literal("pause").executes(context -> MediaChat.toggle()))
			.then(ClientCommands.literal("next").executes(context -> MediaChat.skip(true)))
			.then(ClientCommands.literal("prev").executes(context -> MediaChat.skip(false)))
			.then(ClientCommands.literal("np").executes(context -> MediaChat.nowPlaying()));
	}

	private static void pollMenuKeys(Minecraft client) {
		StrayConfig config = StrayConfig.get();
		boolean gui = menuKeyHeld(config.openGuiKey);
		boolean loadouts = menuKeyHeld(config.openLoadoutsKey);
		boolean swapLoadout = menuKeyHeld(config.loadoutSwapKey);
		boolean wardrobe = menuKeyHeld(config.openWardrobeKey);
		boolean profile = menuKeyHeld(config.openProfileKey);
		boolean freecam = menuKeyHeld(config.freecamKey);
		boolean editor = menuKeyHeld(config.editorKey);
		if (!ignoreMenuBinds(client)) {
			if (freecam && !wasFreecam && client.gui.screen() == null) {
				if (!dev.stray.Edition.LEGIT) { toggleFreecam(); }
			}
			if (editor && !wasEditor && (client.gui.screen() == null || client.gui.screen() instanceof dev.stray.client.editor.EditorScreen)) {
				if (client.gui.screen() != null) {
					client.gui.setScreen(null);
				}
				toggleEditor();
			}
			if (gui && !wasGui) {
				handleOpenGui(client);
			}
			if (!dev.stray.Edition.LEGIT && loadouts && !wasLoadouts) {
				if (client.gui.screen() instanceof LoadoutsScreen screen) {
					screen.onClose();
				} else {
					if (!dev.stray.Edition.LEGIT) { LoadoutsCommands.open(); }
				}
			}
			if (!dev.stray.Edition.LEGIT && wardrobe && !wasWardrobe) {
				if (client.gui.screen() instanceof WardrobeScreen screen) {
					screen.onClose();
				} else {
					if (!dev.stray.Edition.LEGIT) { WardrobeCommands.open(); }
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
		wasLoadoutSwap = swapLoadout;
		wasWardrobe = wardrobe;
		wasProfile = profile;
		wasFreecam = freecam;
		wasEditor = editor;
		if (!dev.stray.Edition.LEGIT) { EmptyVacuum.poll(client, ignoreMenuBinds(client)); }
		dev.stray.client.input.CommandKeys.tick(client, ignoreMenuBinds(client));
		PestPlotTp.poll(client, ignoreMenuBinds(client));
	}

	private static boolean ignoreMenuBinds(Minecraft client) {
		var screen = client.gui.screen();
		if (screen == null) {
			return false;
		}
		if (screen instanceof ChatScreen) {
			return true;
		}
		if (screen instanceof StrayScreen stray && stray.shouldIgnoreMenuBinds()) {
			return true;
		}
		if (screen instanceof ProfileViewerScreen viewer && viewer.queryFocused()) {
			return true;
		}
		if (screen.getFocused() instanceof EditBox) {
			return true;
		}
		if (screen instanceof CustomTitleScreen) {
			return true;
		}
		return !(screen instanceof StrayScreen
			|| (!dev.stray.Edition.LEGIT && (screen instanceof LoadoutsScreen || screen instanceof WardrobeScreen))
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

	private static void reportVersion(FabricClientCommandSource source) {
		source.sendFeedback(Chat.line("Version §f" + currentVersion()));
	}

	/** Dev jars from main carry a commit. Release jars carry the mod version. */
	private static String currentVersion() {
		Optional<ModContainer> container = FabricLoader.getInstance().getModContainer("stray");
		String version = container
			.map(mod -> mod.getMetadata().getVersion().getFriendlyString())
			.filter(text -> !text.isBlank())
			.orElse("unknown");
		String channel = custom(container, "stray:channel");
		String sha = custom(container, "stray:sha");
		if (!"dev".equals(channel) && sha.isEmpty()) {
			return version;
		}
		if (sha.isEmpty()) {
			return "dev build";
		}
		String shortSha = sha.length() <= 7 ? sha : sha.substring(0, 7);
		return "dev build " + shortSha + (sha.length() > 7 ? "..." : "");
	}

	private static String custom(Optional<ModContainer> container, String key) {
		if (container.isEmpty()) {
			return "";
		}
		CustomValue value = container.get().getMetadata().getCustomValue(key);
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

	private static int openHudEditor() {
		Minecraft client = Minecraft.getInstance();
		// After the chat screen closes, or it would close the editor again.
		client.execute(() -> client.gui.setScreen(new dev.stray.client.ui.HudEditorScreen()));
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
	private static com.mojang.brigadier.builder.LiteralArgumentBuilder<net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource> customizeCommand() {
		return ClientCommands.literal("customize")
			.executes(context -> dev.stray.client.ui.CustomizeScreen.openForHeld())
			.then(ClientCommands.literal("reset").executes(context -> dev.stray.client.ui.CustomizeScreen.resetHeld()));
	}

	private static int toggleFreecam() {
		if (!dev.stray.Edition.LEGIT) {
			Minecraft client = Minecraft.getInstance();
			client.execute(() -> {
				if (dev.stray.client.editor.WorldEditor.active()) {
					dev.stray.client.editor.WorldEditor.disable();
				} else {
					dev.stray.client.movement.Freecam.toggle();
				}
			});
		}
		return Command.SINGLE_SUCCESS;
	}

	private static int toggleEditor() {
		Minecraft client = Minecraft.getInstance();
		client.execute(dev.stray.client.editor.WorldEditor::toggle);
		return Command.SINGLE_SUCCESS;
	}

	private static int openCommandKeys() {
		Minecraft client = Minecraft.getInstance();
		client.execute(() -> client.gui.setScreen(new dev.stray.client.ui.CommandKeysScreen(client.gui.screen())));
		return Command.SINGLE_SUCCESS;
	}

	/** /stray debug dev: test the F7 extras (terminals, titles, dungeon map) outside a real dungeon. */
	private static LiteralArgumentBuilder<FabricClientCommandSource> debugDev() {
		LiteralArgumentBuilder<FabricClientCommandSource> node = ClientCommands.literal("dev").executes(context -> {
			boolean on = !dev.stray.client.dungeon.DevMode.on();
			dev.stray.client.dungeon.DevMode.set(on);
			context.getSource().sendFeedback(Chat.line("Dev mode " + (on ? "§aon§7: F7 titles" + (dev.stray.Edition.LEGIT ? "" : " and terminal GUIs") + " work outside dungeons (e.g. your own server)." : "§coff§7.")
				+ " §8/stray debug dev " + (dev.stray.Edition.LEGIT ? "titles" : "terminal <name>, titles, rag") + ", leap, map, highlight, section <1-4>"));
			return Command.SINGLE_SUCCESS;
		});
		node.then(ClientCommands.literal("titles").executes(context -> {
			if (!StrayConfig.get().f7TitlesEnabled) {
				StrayConfig.get().f7TitlesEnabled = true;
				StrayConfig.get().save();
			}
			dev.stray.client.dungeon.F7Titles.simulate();
			context.getSource().sendFeedback(Chat.line("Simulating an F7 boss fight (about 35 s): crystals, Maxor, Storm and its lightning, all 7 terminals, the gate, Goldor and Necron. Dev mode is on."));
			return Command.SINGLE_SUCCESS;
		}));
		if (!dev.stray.Edition.LEGIT) {
			node.then(ClientCommands.literal("terror").executes(context -> {
				boolean on = dev.stray.client.dungeon.AutoI4.toggleTerror();
				context.getSource().sendFeedback(Chat.line("Auto I4 Terror armor " + (on
					? "§aforced on§7: it aims as if you wear Terror boots (middle column, up and down only)."
					: "§coff§7: back to checking your real armor.")));
				return Command.SINGLE_SUCCESS;
			}));
			node.then(ClientCommands.literal("i4cps").executes(context -> {
				boolean on = dev.stray.client.dungeon.AutoI4.toggleCps();
				context.getSource().sendFeedback(Chat.line("I4 cps mode " + (on
					? "§aon§7: right clicks every tick (20 cps) the whole time it aims, while moving too. A lit block moves on after two clicks on it; a prediction is held until something lights up."
					: "§coff§7: one click per shot again.")));
				return Command.SINGLE_SUCCESS;
			}));
			node.then(ClientCommands.literal("rag").executes(context -> {
				context.getSource().sendFeedback(Chat.line("Auto Rag: acting as if you just placed your relic."));
				dev.stray.client.dungeon.autoleap.AutoRag.simulate();
				return Command.SINGLE_SUCCESS;
			}));
		}
		node.then(ClientCommands.literal("roof").executes(context -> {
			context.getSource().sendFeedback(Chat.line("Space roof", dev.stray.client.visual.SpaceRoof.describe(Minecraft.getInstance())
				+ " §8/stray debug dev roof edit, clear, boss <floor>"));
			return Command.SINGLE_SUCCESS;
		}).then(ClientCommands.literal("regrow").executes(context -> {
			context.getSource().sendFeedback(Chat.line("Space roof", dev.stray.client.visual.SpaceRoof.toggleRegrow()));
			return 1;
		})).then(ClientCommands.literal("bench").executes(context -> {
			context.getSource().sendFeedback(Chat.line("Space roof", dev.stray.client.visual.SpaceRoof.bench()));
			return 1;
		})).then(ClientCommands.literal("stream").executes(context -> {
			context.getSource().sendFeedback(Chat.line("Space roof", dev.stray.client.visual.SpaceRoofGpu.toggleStream()));
			return 1;
		})).then(ClientCommands.literal("clear").executes(context -> {
			context.getSource().sendFeedback(Chat.line("Space roof", dev.stray.client.visual.SpaceRoof.clear(Minecraft.getInstance())));
			return Command.SINGLE_SUCCESS;
		})).then(ClientCommands.literal("boss").then(ClientCommands.argument("floor", com.mojang.brigadier.arguments.IntegerArgumentType.integer(0, 7)).executes(context -> {
			context.getSource().sendFeedback(Chat.line("Space roof", dev.stray.client.visual.SpaceRoof.debugBoss(
				com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(context, "floor"))));
			return Command.SINGLE_SUCCESS;
		}))).then(ClientCommands.literal("hub").executes(context -> {
			context.getSource().sendFeedback(Chat.line("Space roof", dev.stray.client.visual.SpaceRoof.debugHub()));
			return Command.SINGLE_SUCCESS;
		})).then(ClientCommands.literal("edit").executes(context -> {
			Minecraft client = Minecraft.getInstance();
			// Freecam starts on the next tick, not from inside the command.
			client.execute(() -> client.player.sendSystemMessage(Chat.line("Space roof", dev.stray.client.visual.SkyEditor.toggle(client))));
			return Command.SINGLE_SUCCESS;
		})));
		node.then(ClientCommands.literal("leap").executes(context -> {
			StrayConfig config = StrayConfig.get();
			if (!config.f7TitlesEnabled || !config.f7LeapCounter) {
				config.f7TitlesEnabled = true;
				config.f7LeapCounter = true;
				config.save();
			}
			dev.stray.client.dungeon.LeapCounter.simulate();
			context.getSource().sendFeedback(Chat.line("Simulating Leaped: three teammates leap to you one after another."));
			return Command.SINGLE_SUCCESS;
		}));
		node.then(ClientCommands.literal("map").executes(context -> {
			boolean on = !dev.stray.client.dungeon.map.DungeonMap.previewActive();
			dev.stray.client.dungeon.map.DungeonMap.setPreview(on);
			if (on && !StrayConfig.get().dungeonMapEnabled) {
				StrayConfig.get().dungeonMapEnabled = true;
				StrayConfig.get().save();
			}
			String rooms = dev.stray.client.dungeon.map.Rooms.source();
			context.getSource().sendFeedback(Chat.line("Map preview " + (on ? "§aon§7: a sample dungeon on the HUD. " : "§coff§7. ") + "Rooms: " + rooms));
			if (dev.stray.client.location.SkyblockLocation.inDungeon) {
				int cells = 0;
				for (dev.stray.client.dungeon.map.Tile tile : dev.stray.client.dungeon.map.Scanner.GRID) {
					if (tile instanceof dev.stray.client.dungeon.map.RoomTile) {
						cells++;
					}
				}
				context.getSource().sendFeedback(Chat.line("Scan: §f" + cells + "§7 room cells, "
					+ (dev.stray.client.dungeon.map.Scanner.hasScanned ? "all loaded" : "still waiting for chunks")
					+ ", calibrated " + dev.stray.client.dungeon.map.MapUtils.calibrated));
			}
			return Command.SINGLE_SUCCESS;
		}));
		if (!dev.stray.Edition.LEGIT) {
			// /stray debug dev overlay: the streamproof overlay window's state (and a fresh try after a failure).
			node.then(ClientCommands.literal("overlay").executes(context -> {
				String before = dev.stray.client.render.overlay.window.Streamproof.status();
				dev.stray.client.render.overlay.window.Streamproof.retry();
				context.getSource().sendFeedback(Chat.line("Streamproof overlay: §f" + before + "§7 (trying again if it was off)"));
				return Command.SINGLE_SUCCESS;
			}));
		}
		if (!dev.stray.Edition.LEGIT) {
			// /stray debug dev screen <name>: opens a submenu directly, for checking how it looks.
			node.then(ClientCommands.literal("etherwarp").executes(context -> {
				context.getSource().sendFeedback(Chat.line(dev.stray.client.dungeon.EtherwarpAim.debug()));
				return Command.SINGLE_SUCCESS;
			}));
			node.then(ClientCommands.literal("screen").then(ClientCommands.argument("name", com.mojang.brigadier.arguments.StringArgumentType.word())
				.suggests((context, builder) -> {
					for (String name : new String[] {"autohotbar", "autopet", "keys", "shortcuts", "titles", "blockmark", "itemedit", "account", "cosmetics", "cape", "filter"}) {
						builder.suggest(name);
					}
					return builder.buildFuture();
				})
				.executes(context -> {
					String name = com.mojang.brigadier.arguments.StringArgumentType.getString(context, "name");
					Minecraft client = Minecraft.getInstance();
					client.execute(() -> {
						net.minecraft.client.gui.screens.Screen screen = switch (name) {
							case "autohotbar" -> new dev.stray.client.ui.AutoHotbarScreen(null);
							case "autopet" -> new dev.stray.client.ui.AutoPetScreen(null);
							case "etherwarp" -> new dev.stray.client.ui.EtherwarpAimScreen(null);
							case "routes" -> new dev.stray.client.ui.EtherwarpRoutesScreen(null);
							case "keys" -> new dev.stray.client.ui.CommandKeysScreen(null);
							case "shortcuts" -> new dev.stray.client.ui.CommandShortcutScreen(null);
							case "words" -> new dev.stray.client.ui.VisualWordsScreen(null);
							case "filter" -> new dev.stray.client.ui.ChatFilterScreen(null);
							case "titles" -> new dev.stray.client.ui.CustomTitleScreen(null);
							case "itemedit" -> new dev.stray.client.ui.ItemEditScreen();
							case "account" -> new dev.stray.client.ui.AccountScreen(null);
							case "cosmetics" -> new dev.stray.client.ui.CosmeticsScreen(null);
							default -> null;
						};
						if (screen != null) {
							client.gui.setScreen(screen);
						}
					});
					return Command.SINGLE_SUCCESS;
				})));
		}
		node.then(ClientCommands.literal("othername")
			.then(ClientCommands.literal("why").then(ClientCommands.argument("word", com.mojang.brigadier.arguments.StringArgumentType.word()).executes(context -> {
				String word = com.mojang.brigadier.arguments.StringArgumentType.getString(context, "word");
				context.getSource().sendFeedback(Chat.line(dev.stray.client.visual.OtherNames.why(word)));
				return Command.SINGLE_SUCCESS;
			})))
			.then(ClientCommands.literal("check").executes(context -> {
				context.getSource().sendFeedback(Chat.line(dev.stray.client.visual.OtherNames.describeNearest(Minecraft.getInstance())));
				return Command.SINGLE_SUCCESS;
			}))
			.then(ClientCommands.argument("name", com.mojang.brigadier.arguments.StringArgumentType.word()).executes(context -> {
				String name = com.mojang.brigadier.arguments.StringArgumentType.getString(context, "name");
				String fake = dev.stray.client.visual.OtherNames.addForTest(name);
				// The real name would be replaced on screen anyway, so only the fake one is shown.
				context.getSource().sendFeedback(Chat.line((fake == null ? "Not a valid name (or yours)." : "Added, it shows as \u00A7f" + fake)
					+ (StrayConfig.get().hideOtherNames ? "" : " \u00A78(turn on Hide other names)")));
				return Command.SINGLE_SUCCESS;
			})));
		node.then(ClientCommands.literal("highlight")
			.executes(context -> {
				if (!StrayConfig.get().terminalHighlight) {
					StrayConfig.get().terminalHighlight = true;
					StrayConfig.get().save();
				}
				boolean on = dev.stray.client.dungeon.TerminalHighlight.togglePreview(Minecraft.getInstance());
				context.getSource().sendFeedback(Chat.line("Terminal highlight preview " + (on
					? "§aon§7: four terminals in front of you. §8/stray debug dev highlight <1-4>§7 marks one done."
					: "§coff§7.")));
				return Command.SINGLE_SUCCESS;
			})
			.then(ClientCommands.argument("number", com.mojang.brigadier.arguments.IntegerArgumentType.integer(1, 4)).executes(context -> {
				int n = com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(context, "number");
				if (!dev.stray.client.dungeon.TerminalHighlight.togglePreviewDone(n)) {
					context.getSource().sendFeedback(Chat.line("§cNo preview. §7Run §f/stray debug dev highlight§7 first."));
					return 0;
				}
				context.getSource().sendFeedback(Chat.line("Toggled terminal §f" + n + "§7."));
				return Command.SINGLE_SUCCESS;
			})));
		node.then(ClientCommands.literal("section")
			.executes(context -> {
				context.getSource().sendFeedback(Chat.line("P3 section: §f" + sectionName(dev.stray.client.dungeon.TerminalHighlight.section())));
				return Command.SINGLE_SUCCESS;
			})
			.then(ClientCommands.argument("number", com.mojang.brigadier.arguments.IntegerArgumentType.integer(0, 5)).executes(context -> {
				int n = com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(context, "number");
				if (!dev.stray.client.dungeon.DevMode.on()) {
					dev.stray.client.dungeon.DevMode.set(true);
				}
				dev.stray.client.dungeon.TerminalHighlight.setSection(n);
				context.getSource().sendFeedback(Chat.line("P3 section set to §f" + sectionName(n) + "§7 (dev mode on)."));
				return Command.SINGLE_SUCCESS;
			})));
		if (!dev.stray.Edition.LEGIT) {
			com.mojang.brigadier.builder.RequiredArgumentBuilder<FabricClientCommandSource, String> name = ClientCommands.argument("name", StringArgumentType.word())
				.suggests((context, builder) -> {
					for (String option : dev.stray.client.dungeon.terminal.TerminalSession.simNames()) {
						builder.suggest(option);
					}
					return builder.buildFuture();
				})
				.executes(context -> {
					String which = StringArgumentType.getString(context, "name");
					if (!dev.stray.client.dungeon.terminal.TerminalSession.openSim(which)) {
						context.getSource().sendFeedback(Chat.line("§cUnknown terminal. §7Try: " + String.join(", ", dev.stray.client.dungeon.terminal.TerminalSession.simNames())));
						return 0;
					}
					return Command.SINGLE_SUCCESS;
				});
			node.then(ClientCommands.literal("terminal")
				.executes(context -> dev.stray.client.dungeon.terminal.TerminalSession.openSim("random") ? Command.SINGLE_SUCCESS : 0)
				.then(name));
		}
		if (!dev.stray.Edition.LEGIT) {
			// Auto Leap's client side swing, with a report of what was sent in the second after.
			node.then(ClientCommands.literal("swing").executes(context -> {
				dev.stray.client.dungeon.autoleap.SwingCheck.start();
				return Command.SINGLE_SUCCESS;
			}));
			// The leap's swap-and-use, on the SkyBlock Menu in slot 9: for anticheat tests.
			node.then(ClientCommands.literal("menuswap").executes(context -> {
				String why = dev.stray.client.debug.MenuSwapTest.start();
				if (why != null) {
					context.getSource().sendFeedback(Chat.line("§c" + why));
					return 0;
				}
				return Command.SINGLE_SUCCESS;
			}));
			// Leap tests on any server (a test server with an alt): no dungeon or party needed.
			node.then(ClientCommands.literal("leap")
				.then(ClientCommands.argument("player", StringArgumentType.word())
					.suggests((context, builder) -> {
						Minecraft mc = Minecraft.getInstance();
						if (mc.getConnection() != null) {
							for (net.minecraft.client.multiplayer.PlayerInfo info : mc.getConnection().getOnlinePlayers()) {
								builder.suggest(info.getProfile().name());
							}
						}
						return builder.buildFuture();
					})
					.executes(context -> {
						dev.stray.client.dungeon.autoleap.LeapRunner.debugLeap(StringArgumentType.getString(context, "player"));
						return Command.SINGLE_SUCCESS;
					})));
			for (String mode : new String[] {"autoleap", "fastleap"}) {
				boolean auto = mode.equals("autoleap");
				node.then(ClientCommands.literal(mode)
					.then(ClientCommands.argument("target", StringArgumentType.word())
						.suggests((context, builder) -> {
							for (String id : dev.stray.client.dungeon.autoleap.AutoLeap.targetIds()) {
								builder.suggest(id);
							}
							return builder.buildFuture();
						})
						.executes(context -> {
							String why = dev.stray.client.dungeon.autoleap.AutoLeap.debugLeap(StringArgumentType.getString(context, "target"), auto);
							if (why != null) {
								context.getSource().sendFeedback(Chat.line("§c" + why));
								return 0;
							}
							return Command.SINGLE_SUCCESS;
						})));
			}
		}
		return node;
	}

	private static String sectionName(int section) {
		return section <= 0 ? "unknown (Goldor's first line sets it)" : section >= 5 ? "done" : String.valueOf(section);
	}

	private static void enableAlign() {
		if (!StrayConfig.get().alignTriggerbot) {
			StrayConfig.get().alignTriggerbot = true;
			StrayConfig.get().save();
		}
	}

	/** /stray waypoint ...: runs the action and says what happened (and when the feature is off). */
	/** /stray route ...: ordered waypoints per island. */
	private static com.mojang.brigadier.builder.LiteralArgumentBuilder<FabricClientCommandSource> routeCommand() {
		var route = ClientCommands.literal("route").executes(c -> routeSay(c.getSource(), dev.stray.client.render.Routes.status()));
		route.then(ClientCommands.literal("list").executes(c -> routeSay(c.getSource(), dev.stray.client.render.Routes.list())));
		route.then(ClientCommands.literal("create").then(ClientCommands.argument("name", StringArgumentType.greedyString())
			.executes(c -> routeSay(c.getSource(), dev.stray.client.render.Routes.create(StringArgumentType.getString(c, "name"))))));
		route.then(ClientCommands.literal("select").then(ClientCommands.argument("name", StringArgumentType.greedyString())
			.suggests((context, builder) -> net.minecraft.commands.SharedSuggestionProvider.suggest(dev.stray.client.render.Routes.routeNames(), builder))
			.executes(c -> routeSay(c.getSource(), dev.stray.client.render.Routes.select(StringArgumentType.getString(c, "name"))))));
		route.then(ClientCommands.literal("delete").then(ClientCommands.argument("name", StringArgumentType.greedyString())
			.suggests((context, builder) -> net.minecraft.commands.SharedSuggestionProvider.suggest(dev.stray.client.render.Routes.routeNames(), builder))
			.executes(c -> routeSay(c.getSource(), dev.stray.client.render.Routes.delete(StringArgumentType.getString(c, "name"))))));
		route.then(ClientCommands.literal("add").executes(c -> routeSay(c.getSource(), dev.stray.client.render.Routes.add("", false)))
			.then(ClientCommands.argument("label", StringArgumentType.greedyString())
				.executes(c -> routeSay(c.getSource(), dev.stray.client.render.Routes.add(StringArgumentType.getString(c, "label"), false)))));
		route.then(ClientCommands.literal("addlook").executes(c -> routeSay(c.getSource(), dev.stray.client.render.Routes.add("", true)))
			.then(ClientCommands.argument("label", StringArgumentType.greedyString())
				.executes(c -> routeSay(c.getSource(), dev.stray.client.render.Routes.add(StringArgumentType.getString(c, "label"), true)))));
		route.then(ClientCommands.literal("insert").executes(c -> routeSay(c.getSource(), dev.stray.client.render.Routes.insert("", false)))
			.then(ClientCommands.argument("label", StringArgumentType.greedyString())
				.executes(c -> routeSay(c.getSource(), dev.stray.client.render.Routes.insert(StringArgumentType.getString(c, "label"), false)))));
		route.then(ClientCommands.literal("remove").executes(c -> routeSay(c.getSource(), dev.stray.client.render.Routes.remove(0)))
			.then(ClientCommands.argument("point", com.mojang.brigadier.arguments.IntegerArgumentType.integer(1))
				.executes(c -> routeSay(c.getSource(), dev.stray.client.render.Routes.remove(com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(c, "point"))))));
		route.then(ClientCommands.literal("move").then(ClientCommands.argument("from", com.mojang.brigadier.arguments.IntegerArgumentType.integer(1))
			.then(ClientCommands.argument("to", com.mojang.brigadier.arguments.IntegerArgumentType.integer(1))
				.executes(c -> routeSay(c.getSource(), dev.stray.client.render.Routes.move(
					com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(c, "from"), com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(c, "to")))))));
		route.then(ClientCommands.literal("next").executes(c -> routeSay(c.getSource(), dev.stray.client.render.Routes.step(1))));
		route.then(ClientCommands.literal("back").executes(c -> routeSay(c.getSource(), dev.stray.client.render.Routes.step(-1))));
		route.then(ClientCommands.literal("skip").executes(c -> routeSay(c.getSource(), dev.stray.client.render.Routes.step(1)))
			.then(ClientCommands.argument("points", com.mojang.brigadier.arguments.IntegerArgumentType.integer(1))
				.executes(c -> routeSay(c.getSource(), dev.stray.client.render.Routes.step(com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(c, "points"))))));
		route.then(ClientCommands.literal("goto").then(ClientCommands.argument("point", com.mojang.brigadier.arguments.IntegerArgumentType.integer(1))
			.executes(c -> routeSay(c.getSource(), dev.stray.client.render.Routes.jump(com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(c, "point"))))));
		route.then(ClientCommands.literal("reset").executes(c -> routeSay(c.getSource(), dev.stray.client.render.Routes.jump(1))));
		route.then(ClientCommands.literal("clear").executes(c -> routeSay(c.getSource(), dev.stray.client.render.Routes.clearPoints())));
		route.then(ClientCommands.literal("edit").executes(c -> routeSay(c.getSource(), dev.stray.client.render.Routes.toggleEditing())));
		// Import from the clipboard: SkyHanni/Coleweight, Skyblocker, Skytils V1 or x y z lines.
		route.then(ClientCommands.literal("import").executes(c -> routeSay(c.getSource(), dev.stray.client.render.Routes.importText(clipboard(), "")))
			.then(ClientCommands.argument("name", StringArgumentType.greedyString())
				.executes(c -> routeSay(c.getSource(), dev.stray.client.render.Routes.importText(clipboard(), StringArgumentType.getString(c, "name"))))));
		return route;
	}

	private static String clipboard() {
		Minecraft client = Minecraft.getInstance();
		return client.keyboardHandler == null ? "" : client.keyboardHandler.getClipboard();
	}

	private static int routeSay(FabricClientCommandSource source, String said) {
		if (!StrayConfig.get().routes) {
			said += " §7(Routes is off: turn it on in World.)";
		}
		source.sendFeedback(Chat.line("§f" + said));
		return Command.SINGLE_SUCCESS;
	}

	private static int waypointCommand(FabricClientCommandSource source, java.util.function.Supplier<String> action) {
		String said = action.get();
		if (!StrayConfig.get().waypoints) {
			said += " Waypoints is off, so they don't show: turn it on in World.";
		}
		source.sendFeedback(Chat.line("§f" + said));
		return Command.SINGLE_SUCCESS;
	}

	private static int openItemEdit() {
		Minecraft client = Minecraft.getInstance();
		client.execute(() -> client.gui.setScreen(new ItemEditScreen()));
		return Command.SINGLE_SUCCESS;
	}

	/** /stray leaporder: the setup screen, or with one to four names, sets the Custom order. */
	private static com.mojang.brigadier.builder.LiteralArgumentBuilder<net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource> leapOrderCommand() {
		com.mojang.brigadier.builder.RequiredArgumentBuilder<net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource, String> chain = null;
		for (int i = 4; i >= 1; i--) {
			int count = i;
			var name = ClientCommands.argument("player" + i, StringArgumentType.word())
				.suggests((context, builder) -> {
					for (dev.stray.client.dungeon.DungeonParty.Member member : dev.stray.client.dungeon.DungeonParty.others()) {
						if (member.name.toLowerCase(java.util.Locale.ROOT).startsWith(builder.getRemainingLowerCase())) {
							builder.suggest(member.name);
						}
					}
					return builder.buildFuture();
				})
				.executes(context -> {
					java.util.List<String> names = new java.util.ArrayList<>();
					for (int k = 1; k <= count; k++) {
						names.add(StringArgumentType.getString(context, "player" + k));
					}
					StrayConfig config = StrayConfig.get();
					dev.stray.client.dungeon.LeapMenu.setCustomOrder(names);
					config.leapSorting = dev.stray.client.dungeon.LeapMenu.CUSTOM;
					config.save();
					context.getSource().sendFeedback(Chat.line("Leap order set to §f" + String.join("§7, §f", names)
						+ (config.leapMenuEnabled ? "" : "\n§7The leap menu itself is off: turn it on in Dungeons.")));
					return Command.SINGLE_SUCCESS;
				});
			chain = chain == null ? name : name.then(chain);
		}
		return ClientCommands.literal("leaporder").executes(context -> {
			Minecraft client = Minecraft.getInstance();
			client.execute(() -> client.gui.setScreen(new dev.stray.client.ui.LeapOrderScreen(null)));
			return Command.SINGLE_SUCCESS;
		}).then(chain);
	}
}
