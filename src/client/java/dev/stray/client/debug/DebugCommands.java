package dev.stray.client.debug;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import dev.stray.Edition;
import dev.stray.client.dungeon.terminal.TerminalSession;
import dev.stray.client.ui.DebugScreen;
import dev.stray.client.util.Chat;
import dev.stray.client.visual.SpaceRoof;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.commands.SharedSuggestionProvider;

import java.util.List;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * {@code /stray debug} opens the debug menu; the subcommands (and the older {@code /stray
 * packets}, {@code leaptest}, {@code i4test}, {@code aligntest}, {@code beam}) run the same
 * {@link DebugTools} without it.
 */
public final class DebugCommands {
	private DebugCommands() {
	}

	public static void register(LiteralArgumentBuilder<FabricClientCommandSource> root) {
		LiteralArgumentBuilder<FabricClientCommandSource> debug = ClientCommands.literal("debug").executes(context -> {
			Minecraft client = Minecraft.getInstance();
			client.execute(() -> client.gui.setScreen(new DebugScreen(null)));
			return Command.SINGLE_SUCCESS;
		});
		for (DebugTools.Tool tool : DebugTools.all()) {
			if (tool.tab.equals(DebugTools.LOGS)) {
				debug.then(toggle(tool.id, tool.id));
			}
		}
		debug.then(ClientCommands.literal("sim").then(ClientCommands.argument("message", StringArgumentType.greedyString())
			.executes(context -> act(context, "sim", "Send", StringArgumentType.getString(context, "message")))));
		debug.then(dev());
		root.then(debug);

		root.then(toggle("packets", "packets"));
		root.then(toggle("leaptest", "leaptest"));
		root.then(run("beam", "beam", "Show"));
		if (!Edition.LEGIT) {
			root.then(toggle("i4test", "i4test"));
			root.then(toggle("aligntest", "aligntest").then(run("build", "aligntest", "Build")));
		}
	}

	private static LiteralArgumentBuilder<FabricClientCommandSource> dev() {
		LiteralArgumentBuilder<FabricClientCommandSource> node = toggle("dev", "dev");
		node.then(run("titles", "titles", "Play"));
		node.then(toggle("map", "map"));
		node.then(toggle("wither", "wither"));
		node.then(toggle("highlight", "highlight").then(number("number", 1, 4, DebugTools::markTerminal)));
		node.then(say("section", () -> "P3 section: §f" + DebugTools.sectionName()).then(number("number", 0, 5, DebugTools::section)));
		node.then(run("roof", "roof", "Show")
			.then(toggle("regrow", "regrow"))
			.then(toggle("stream", "stream"))
			.then(run("bench", "bench", "Run"))
			.then(run("clear", "roofedit", "Clear"))
			.then(run("hub", "roofplace", "Hub"))
			.then(ClientCommands.literal("boss").then(number("floor", 0, 7, SpaceRoof::debugBoss)))
			// Freecam starts on the next tick, not from inside the command.
			.then(ClientCommands.literal("edit").executes(context -> {
				Minecraft client = Minecraft.getInstance();
				client.execute(() -> act(context, "roofedit", "Edit", ""));
				return Command.SINGLE_SUCCESS;
			})));
		node.then(ClientCommands.literal("othername")
			.then(ClientCommands.literal("why").then(word("word", List::of, "othername", "Why")))
			.then(run("check", "othername", "Nearest"))
			.then(word("name", List::of, "othername", "Add")));
		LiteralArgumentBuilder<FabricClientCommandSource> leap = run("leap", "leaped", "Play");
		if (!Edition.LEGIT) {
			// With a name: a real leap to that player, on any server.
			leap.then(word("player", DebugCommands::onlineNames, "leapto", "Leap"));
			node.then(toggle("terror", "terror"));
			node.then(toggle("i4cps", "i4cps"));
			node.then(run("rag", "rag", "Run"));
			node.then(run("overlay", "overlay", "Retry"));
			node.then(run("etherwarp", "etherwarp", "Show"));
			node.then(run("swing", "swing", "Run"));
			node.then(run("menuswap", "menuswap", "Run"));
			node.then(ClientCommands.literal("autoleap").then(word("target", () -> DebugTools.get("leaptarget").options, "leaptarget", "Auto")));
			node.then(ClientCommands.literal("fastleap").then(word("target", () -> DebugTools.get("leaptarget").options, "leaptarget", "Fast")));
			node.then(ClientCommands.literal("terminal")
				.executes(context -> TerminalSession.openSim("random") ? Command.SINGLE_SUCCESS : 0)
				.then(ClientCommands.argument("name", StringArgumentType.word())
					.suggests((context, builder) -> SharedSuggestionProvider.suggest(TerminalSession.simNames(), builder))
					.executes(context -> tell(context, TerminalSession.openSim(StringArgumentType.getString(context, "name"))
						? null : "§cUnknown terminal. §7Try: " + String.join(", ", TerminalSession.simNames())))));
		}
		node.then(leap);
		return node;
	}

	private static List<String> onlineNames() {
		Minecraft client = Minecraft.getInstance();
		return client.getConnection() == null ? List.of()
			: client.getConnection().getOnlinePlayers().stream().map((PlayerInfo info) -> info.getProfile().name()).toList();
	}

	// ------------------------------------------------------------------ nodes

	private static LiteralArgumentBuilder<FabricClientCommandSource> toggle(String literal, String id) {
		return say(literal, () -> {
			DebugTools.Tool tool = DebugTools.get(id);
			return tool.set.apply(!tool.active());
		});
	}

	private static LiteralArgumentBuilder<FabricClientCommandSource> run(String literal, String id, String button) {
		return ClientCommands.literal(literal).executes(context -> act(context, id, button, ""));
	}

	private static LiteralArgumentBuilder<FabricClientCommandSource> say(String literal, Supplier<String> action) {
		return ClientCommands.literal(literal).executes(context -> tell(context, action.get()));
	}

	private static RequiredArgumentBuilder<FabricClientCommandSource, Integer> number(String name, int min, int max, Function<Integer, String> action) {
		return ClientCommands.argument(name, IntegerArgumentType.integer(min, max))
			.executes(context -> tell(context, action.apply(IntegerArgumentType.getInteger(context, name))));
	}

	private static RequiredArgumentBuilder<FabricClientCommandSource, String> word(String name, Supplier<List<String>> suggestions, String id, String button) {
		return ClientCommands.argument(name, StringArgumentType.word())
			.suggests((context, builder) -> SharedSuggestionProvider.suggest(suggestions.get(), builder))
			.executes(context -> act(context, id, button, StringArgumentType.getString(context, name)));
	}

	private static int act(CommandContext<FabricClientCommandSource> context, String id, String button, String text) {
		for (DebugTools.Act act : DebugTools.get(id).acts) {
			if (act.label().equals(button)) {
				return tell(context, act.run().apply(text));
			}
		}
		return 0;
	}

	private static int tell(CommandContext<FabricClientCommandSource> context, String message) {
		if (message != null && !message.isBlank()) {
			context.getSource().sendFeedback(Chat.line("Debug", message));
		}
		return message != null && message.startsWith("§c") ? 0 : Command.SINGLE_SUCCESS;
	}
}
