package dev.stray.client.debug;

import dev.stray.Edition;
import dev.stray.client.config.StrayConfig;
import dev.stray.client.dungeon.AlignTriggerbot;
import dev.stray.client.dungeon.AutoI4;
import dev.stray.client.dungeon.DevMode;
import dev.stray.client.dungeon.EtherwarpAim;
import dev.stray.client.dungeon.F7Titles;
import dev.stray.client.dungeon.LeapCounter;
import dev.stray.client.dungeon.LeapMenu;
import dev.stray.client.dungeon.TerminalHighlight;
import dev.stray.client.dungeon.WitherEsp;
import dev.stray.client.dungeon.autoleap.AutoLeap;
import dev.stray.client.dungeon.autoleap.AutoRag;
import dev.stray.client.dungeon.autoleap.LeapRunner;
import dev.stray.client.dungeon.autoleap.SwingCheck;
import dev.stray.client.dungeon.map.DungeonMap;
import dev.stray.client.dungeon.map.MapUtils;
import dev.stray.client.dungeon.map.RoomTile;
import dev.stray.client.dungeon.map.Rooms;
import dev.stray.client.dungeon.map.Scanner;
import dev.stray.client.dungeon.terminal.TerminalSession;
import dev.stray.client.location.SkyblockLocation;
import dev.stray.client.net.PacketDebug;
import dev.stray.client.render.overlay.window.Streamproof;
import dev.stray.client.visual.OtherNames;
import dev.stray.client.visual.SkyEditor;
import dev.stray.client.visual.SpaceRoof;
import dev.stray.client.visual.SpaceRoofGpu;
import dev.stray.client.visual.combat.SalvationBeam;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.UnaryOperator;
import java.util.stream.Stream;

/**
 * Every debug tool once, with what it does: the debug menu ({@code ui/DebugScreen}) lists them
 * and the commands ({@link DebugCommands}) run the same ones by id. Switches are off again
 * after a restart. Actions return what to tell the player, or null for nothing.
 */
public final class DebugTools {
	public static final String LOGS = "Chat logs";
	public static final String DUNGEON = "Dungeon";
	public static final String AUTO = "Auto features";
	public static final String ROOF = "Space roof";
	public static final String TOOLS = "Tools";
	public static final List<String> TABS = List.of(LOGS, DUNGEON, AUTO, ROOF, TOOLS);

	/** A button. {@code closes}: the menu closes first, for things that happen in the world or need no screen open. */
	public record Act(String label, boolean closes, boolean confirm, BooleanSupplier picked, UnaryOperator<String> run) {
	}

	public static final class Tool {
		public final String id;
		public final String tab;
		public final String name;
		public final String about;
		/** It can click, swap, leap or chat for you on the server you are on. */
		public boolean server;
		/** The switch; null when the tool only has buttons. */
		public BooleanSupplier on;
		public Function<Boolean, String> set;
		/** What a text field asks for; null without one. */
		public String field;
		/** Things to pick from, given to the buttons like a field's text; null without. */
		public List<String> options;
		public final List<Act> acts = new ArrayList<>();

		private Tool(String id, String tab, String name, String about) {
			this.id = id;
			this.tab = tab;
			this.name = name;
			this.about = about;
		}

		private Tool server() {
			server = true;
			return this;
		}

		private Tool toggle(BooleanSupplier on, Function<Boolean, String> set) {
			this.on = on;
			this.set = set;
			return this;
		}

		/** A switch that can only be flipped: {@code text} is what to say once it is as wanted. */
		private Tool toggle(BooleanSupplier on, Runnable flip, Function<Boolean, String> text) {
			return toggle(on, wanted -> {
				if (on.getAsBoolean() != wanted) {
					flip.run();
				}
				return text.apply(wanted);
			});
		}

		private Tool field(String placeholder) {
			field = placeholder;
			return this;
		}

		private Tool options(List<String> values) {
			options = values;
			return this;
		}

		private Tool add(String label, boolean closes, boolean confirm, BooleanSupplier picked, UnaryOperator<String> run) {
			acts.add(new Act(label, closes, confirm, picked, run));
			return this;
		}

		private Tool act(String label, UnaryOperator<String> run) {
			return add(label, false, false, null, run);
		}

		private Tool closing(String label, UnaryOperator<String> run) {
			return add(label, true, false, null, run);
		}

		private Tool confirmed(String label, UnaryOperator<String> run) {
			return add(label, false, true, null, run);
		}

		private Tool pick(String label, BooleanSupplier picked, UnaryOperator<String> run) {
			return add(label, false, false, picked, run);
		}

		/** Something of it is running: the switch is on, or a choice that acts as a switch. */
		public boolean active() {
			return on != null && on.getAsBoolean();
		}
	}

	private static final Map<String, Tool> ALL = new LinkedHashMap<>();

	private DebugTools() {
	}

	/** Dev mode: not in a tab, the menu shows it on top of all of them. */
	public static final Tool DEV = new Tool("dev", "", "Dev mode", Edition.LEGIT
		? "Dungeon features work anywhere, as if you were on the right floor and phase."
		: "Dungeon features work anywhere, as if you were on the right floor and phase. For your own or test servers.")
		.toggle(DevMode::on, on -> {
			DevMode.set(on);
			return "Dev mode " + state(on) + (on ? ": dungeon features work anywhere." : ".");
		});

	static {
		DEV.server = !Edition.LEGIT;
		logs();
		dungeon();
		if (!Edition.LEGIT) {
			auto();
		}
		roof();
		tools();
	}

	public static List<Tool> all() {
		return List.copyOf(ALL.values());
	}

	/** The tool, or null when this edition doesn't have it. */
	public static Tool get(String id) {
		return "dev".equals(id) ? DEV : ALL.get(id);
	}

	/** The names of everything that is on. */
	public static List<String> active() {
		List<String> names = new ArrayList<>();
		if (DEV.active()) {
			names.add(DEV.name);
		}
		for (Tool tool : ALL.values()) {
			if (tool.active()) {
				names.add(tool.name);
			}
		}
		if (SpaceRoof.hubForced() || SpaceRoof.bossForced() > 0) {
			names.add("Act as if in");
		}
		return names;
	}

	public static void allOff() {
		for (Tool tool : ALL.values()) {
			if (tool.active()) {
				tool.set.apply(false);
			}
		}
		if (SpaceRoof.hubForced()) {
			SpaceRoof.debugHub();
		}
		if (SpaceRoof.bossForced() > 0) {
			SpaceRoof.debugBoss(0);
		}
		if (DEV.active()) {
			DEV.set.apply(false);
		}
	}

	// ------------------------------------------------------------------ the tools

	private static void logs() {
		add("packets", LOGS, "Packets", "Prints every packet you send in chat, except movement and keep-alive. Only looks, never changes anything.")
			.toggle(PacketDebug::enabled, on -> {
				PacketDebug.set(on);
				return "Packet printing " + state(on) + (on ? ": every packet you send (except movement and keep-alive) shows in chat." : ".");
			});
		if (!Edition.LEGIT) {
			flag("autohotbar", "Auto hotbar", "Says when a chat message matches one of your triggers and what it does, or when one almost matches.");
			add("i4", LOGS, "Auto I4", "Prints every rod swap, mask swap and leap, with each check it makes on the device.")
				.toggle(AutoI4::debugOn, AutoI4::toggleDebug, on -> "I4 log " + state(on) + (on ? ". " + AutoI4.status() : "."));
		}
		flag("pest", "Pest cooldown", Edition.LEGIT ? "Says when the pest cooldown jumps by more than 10 seconds."
			: "Shows the next loadout swap and its timer, and says when the cooldown jumps by more than 10 seconds.");
		flag("hotm", "HOTM recorder", "Writes every click and slot change in the Heart of the Mountain menu to a file on your desktop. Open that menu to start.");
		flag("composter", "Composter", "Prints what slots 2 and 7 of the open Composter menu say.");
	}

	private static void dungeon() {
		add("titles", DUNGEON, "F7 titles", "Plays a whole F7 boss fight's titles, about 35 seconds. Turns Dev mode on.")
			.closing("Play", text -> {
				enable(c -> c.f7TitlesEnabled, c -> c.f7TitlesEnabled = true);
				F7Titles.simulate();
				return "Playing an F7 boss fight (about 35 s): crystals, Maxor, Storm and its lightning, all 7 terminals, the gate, Goldor and Necron. Dev mode is on.";
			});
		add("leaped", DUNGEON, "Leaped counter", "Three made-up teammates leap to you one after another.")
			.closing("Play", text -> {
				enable(c -> c.f7TitlesEnabled && c.f7LeapCounter, c -> {
					c.f7TitlesEnabled = true;
					c.f7LeapCounter = true;
				});
				LeapCounter.simulate();
				return "Three teammates leap to you one after another.";
			});
		add("map", DUNGEON, "Map preview", "Shows a sample dungeon on the map. In a real one it also says how far the scan is.")
			.toggle(DungeonMap::previewActive, DebugTools::map);
		add("wither", DUNGEON, "Wither ESP on any wither", "Shows every wither in a singleplayer world, not only the F7 bosses. Turns Wither ESP on.")
			.toggle(WitherEsp::anywhere, on -> {
				if (on) {
					enable(c -> c.witherVisuals.styles() != 0, c -> c.witherVisuals.setOn(true));
				}
				WitherEsp.setAnywhere(on);
				if (on && !Minecraft.getInstance().hasSingleplayerServer()) {
					return "§eOn, but it only works in a singleplayer world.";
				}
				return "Wither ESP on any wither " + state(on) + ".";
			});
		add("highlight", DUNGEON, "Terminal highlight", "Puts four terminals in front of you that only you see. The numbers mark one as done.")
			.toggle(TerminalHighlight::previewActive, on -> {
				if (on) {
					enable(c -> c.terminalHighlight, c -> c.terminalHighlight = true);
				}
				if (TerminalHighlight.previewActive() != on) {
					TerminalHighlight.togglePreview(Minecraft.getInstance());
				}
				boolean now = TerminalHighlight.previewActive();
				return on && !now ? "§cJoin a world first." : "Terminal highlight preview " + state(now) + (now ? ": four terminals in front of you." : ".");
			});
		for (int i = 1; i <= 4; i++) {
			int n = i;
			get("highlight").act(String.valueOf(n), text -> markTerminal(n));
		}
		Tool section = add("section", DUNGEON, "P3 section", "Acts as if P3 is at this section. Turns Dev mode on. Click it again to forget it.");
		for (int i = 1; i <= 5; i++) {
			int n = i;
			section.pick(n == 5 ? "Done" : String.valueOf(n), () -> TerminalHighlight.section() == n, text -> section(TerminalHighlight.section() == n ? 0 : n));
		}
		if (!Edition.LEGIT) {
			Tool terminal = add("terminal", DUNGEON, "Terminal GUI", "Opens a practice terminal with a random board. Nothing is sent to the server.");
			for (String name : TerminalSession.simNames()) {
				terminal.act(terminalName(name), text -> TerminalSession.openSim(name) ? null : "§cCouldn't open it.");
			}
		}
	}

	private static void auto() {
		if (Edition.LEGIT) {
			return;
		}
		leapTest(AUTO);
		add("i4test", AUTO, "I4 test", "A device only you can see lights up 15 blocks south of you. Hold a shortbow and stand still. The shots are real.")
			.server().toggle(AutoI4::testMode, on -> {
				Minecraft client = Minecraft.getInstance();
				if (client.player == null) {
					return "§cJoin a world first.";
				}
				if (on) {
					enable(c -> c.autoI4, c -> c.autoI4 = true);
					AutoI4.startTest(client);
				} else {
					AutoI4.stopTest(client);
				}
				return "I4 test " + state(on) + (on ? ": a device only you see, 15 blocks south, lights up block by block. Hold a shortbow and stand still." : ".");
			});
		add("terror", AUTO, "I4: Terror armor", "Auto I4 aims as if you wear Terror boots: middle column, up and down only.")
			.toggle(AutoI4::terrorForced, AutoI4::toggleTerror, on -> "Auto I4 Terror armor "
				+ (on ? "§aforced on§7: middle column, up and down only." : "§coff§7: back to checking your real armor."));
		add("i4cps", AUTO, "I4: 20 cps", "Auto I4 right clicks every tick the whole time it aims, for test servers that fire by click speed.")
			.server().toggle(AutoI4::cpsOn, AutoI4::toggleCps, on -> "I4 20 cps " + state(on)
				+ (on ? ": right clicks every tick while it aims." : ": one click per shot again."));
		add("aligntest", AUTO, "Align test", "The align triggerbot solves any arrow device within 10 blocks. Build makes one in front of you with commands, which needs cheats or op.")
			.server().toggle(AlignTriggerbot::testMode, on -> {
				if (on) {
					AlignTriggerbot.startTest();
					enable(c -> c.alignTriggerbot, c -> c.alignTriggerbot = true);
				} else {
					AlignTriggerbot.stopTest();
				}
				return "Align test " + state(on) + (on ? ": solves any arrow device within 10 blocks." : ": only the real F7 device again.");
			})
			.closing("Build", text -> {
				Minecraft client = Minecraft.getInstance();
				if (client.player == null) {
					return "§cJoin a world first.";
				}
				AlignTriggerbot.buildTest(client);
				enable(c -> c.alignTriggerbot, c -> c.alignTriggerbot = true);
				return "Align test §aon§7: building an arrow device in front of you (needs cheats or op). Look at an arrow to solve it.";
			});
		add("rag", AUTO, "Auto rag", "Acts as if you just placed your relic: swaps and uses your Ragnarock.")
			.server().closing("Run", text -> {
				AutoRag.simulate();
				return "Auto rag: acting as if you just placed your relic.";
			});
		add("leapto", AUTO, "Leap to a player", "Uses your leap on this player, on any server. Leaps then work outside dungeons until you change worlds.")
			.server().field("Username").closing("Leap", text -> {
				if (text.isBlank()) {
					return "§cType a username first.";
				}
				LeapRunner.debugLeap(text);
				return null;
			});
		add("leaptarget", AUTO, "Auto leap / Fast leap", "Leaps right now the way this target is set up, whatever the boss is doing.")
			.server().options(AutoLeap.targetIds())
			.closing("Auto", target -> error(AutoLeap.debugLeap(target, true)))
			.closing("Fast", target -> error(AutoLeap.debugLeap(target, false)));
		add("menuswap", AUTO, "Menu swap", "Swaps to the SkyBlock Menu in slot 9 and uses it like a leap does, to test against an anticheat.")
			.server().closing("Run", text -> error(MenuSwapTest.start()));
		add("swing", AUTO, "Swing check", "Plays Auto leap's swing on your screen and lists what was sent in the second after.")
			.closing("Run", text -> {
				SwingCheck.start();
				return null;
			});
	}

	private static void roof() {
		add("roof", ROOF, "Status", "Which room the roof thinks you are in and what it drew there.")
			.act("Show", text -> SpaceRoof.describe(Minecraft.getInstance()));
		Tool place = add("roofplace", ROOF, "Act as if in", "Draws the roof as if you were in this boss room or the Dungeon Hub. Click it again to stop.");
		for (int i = 7; i >= 1; i--) {
			int floor = i;
			place.pick("F" + floor, () -> SpaceRoof.bossForced() == floor, text -> SpaceRoof.debugBoss(SpaceRoof.bossForced() == floor ? 0 : floor));
		}
		place.pick("Hub", SpaceRoof::hubForced, text -> SpaceRoof.debugHub());
		add("roofedit", ROOF, "Roof editor", "Fly around in freecam and place roof pieces. Clear removes all of them in the room you are in and can't be undone.")
			.closing("Edit", text -> SkyEditor.toggle(Minecraft.getInstance()))
			.confirmed("Clear", text -> SpaceRoof.clear(Minecraft.getInstance()));
		add("regrow", ROOF, "Grow layers", "Grows the boss room layers to fill the gaps. Off draws them exactly as they were placed.")
			.toggle(SpaceRoof::regrowOn, on -> SpaceRoof.regrowOn() == on ? null : SpaceRoof.toggleRegrow());
		add("stream", ROOF, "Send every frame", "Skips the graphics card's cache, the old way of drawing. Only to compare.")
			.toggle(SpaceRoofGpu::streaming, on -> SpaceRoofGpu.streaming() == on ? null : SpaceRoofGpu.toggleStream());
		add("bench", ROOF, "Speed test", "Measures how long the roof takes to draw. Look at the sky and keep still.")
			.closing("Run", text -> SpaceRoof.bench());
	}

	private static void tools() {
		if (Edition.LEGIT) {
			leapTest(TOOLS);
		}
		add("sim", TOOLS, "Fake chat line", "Shows a line as if the server sent it (& for colors). Only you see it, but features react to it for real.")
			.server().field("Message").closing("Send", text -> {
				if (text.isBlank()) {
					return "§cType a message first.";
				}
				Minecraft client = Minecraft.getInstance();
				client.execute(() -> client.gui.chatListener().handleSystemMessage(Component.literal(text.replace('&', '§')), false));
				return null;
			});
		add("othername", TOOLS, "Hide other names", "Why says what a word was replaced for, Add treats it as a player's name, Nearest checks the player next to you.")
			.field("Name")
			.act("Why", text -> text.isBlank() ? "§cType a name first." : OtherNames.why(text))
			.act("Add", text -> {
				String fake = text.isBlank() ? null : OtherNames.addForTest(text);
				// The real name would be replaced on screen anyway, so only the fake one is shown.
				return (fake == null ? "§cNot a valid name (or yours)." : "Added, it shows as §f" + fake + "§7.")
					+ (StrayConfig.get().hideOtherNames ? "" : " §8(turn on Hide other names)");
			})
			.act("Nearest", text -> OtherNames.describeNearest(Minecraft.getInstance()));
		if (!Edition.LEGIT) {
			add("etherwarp", TOOLS, "Etherwarp aim", "What it sees right now and why it does or doesn't aim.")
				.act("Show", text -> EtherwarpAim.debug());
			add("overlay", TOOLS, "Streamproof overlay", "Shows the overlay's state and tries again if it failed.")
				.act("Retry", text -> {
					String before = Streamproof.status();
					Streamproof.retry();
					return "Streamproof overlay: §f" + before + "§7 (trying again if it was off)";
				});
		}
		add("beam", TOOLS, "Salvation beam", "Shows the beam once, to see how it looks.")
			.closing("Show", text -> SalvationBeam.show() ? null : "§cJoin a world first.");
	}

	private static void leapTest(String tab) {
		add("leaptest", tab, "Leap menu test", "Any chest you open shows as the leap menu, and sent packets print in chat. Clicking a panel clicks that slot in the chest.")
			.server().toggle(LeapMenu::testMode, on -> {
				LeapMenu.setTestMode(on);
				PacketDebug.set(on);
				return "Leap test " + state(on) + (on
					? ": any chest or ender chest you open shows as the leap menu (slots 11, 12, 14, 15, or 0-3 in small menus). Sent packets print in chat."
					: ", packet printing off.");
			});
	}

	// ------------------------------------------------------------------ helpers

	static String markTerminal(int n) {
		return TerminalHighlight.togglePreviewDone(n) ? "Terminal §f" + n + "§7 switched." : "§cTurn Terminal highlight on first.";
	}

	static String section(int n) {
		if (n > 0) {
			DevMode.set(true);
		}
		TerminalHighlight.setSection(n);
		return "P3 section: §f" + sectionName() + "§7" + (n > 0 ? " (Dev mode is on)." : ".");
	}

	static String sectionName() {
		int section = TerminalHighlight.section();
		return section <= 0 ? "unknown (Goldor's first line sets it)" : section >= 5 ? "done" : String.valueOf(section);
	}

	private static String map(boolean on) {
		DungeonMap.setPreview(on);
		if (on) {
			enable(c -> c.dungeonMapEnabled, c -> c.dungeonMapEnabled = true);
		}
		String text = "Map preview " + state(on) + (on ? ": a sample dungeon on the HUD. " : ". ") + "Rooms: " + Rooms.source();
		if (SkyblockLocation.inDungeon) {
			long cells = Stream.of(Scanner.GRID).filter(RoomTile.class::isInstance).count();
			text += ". Scan: §f" + cells + "§7 room cells, " + (Scanner.hasScanned ? "all loaded" : "still waiting for chunks") + ", calibrated " + MapUtils.calibrated;
		}
		return text;
	}

	private static String terminalName(String id) {
		return switch (id) {
			case "redgreen" -> "Red green";
			case "startswith" -> "Starts with";
			default -> Character.toUpperCase(id.charAt(0)) + id.substring(1);
		};
	}

	private static Tool add(String id, String tab, String name, String about) {
		Tool tool = new Tool(id, tab, name, about);
		ALL.put(id, tool);
		return tool;
	}

	private static void flag(String id, String name, String about) {
		add(id, LOGS, name, about).toggle(() -> StrayDebug.enabled(id), on -> {
			StrayDebug.set(id, on);
			return name + " log " + state(on) + (on ? ". " + about : ".");
		});
	}

	/** A test turns its feature on when it is off. */
	private static void enable(Predicate<StrayConfig> on, Consumer<StrayConfig> change) {
		StrayConfig config = StrayConfig.get();
		if (!on.test(config)) {
			change.accept(config);
			config.save();
		}
	}

	private static String error(String why) {
		return why == null ? null : "§c" + why;
	}

	private static String state(boolean on) {
		return on ? "§aon§7" : "§coff§7";
	}
}
