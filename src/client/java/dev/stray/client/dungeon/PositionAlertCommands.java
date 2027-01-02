package dev.stray.client.dungeon;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import dev.stray.client.util.MathArgument;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import dev.stray.client.config.StrayConfig;
import dev.stray.client.util.Chat;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;

import java.util.List;
import java.util.Locale;
import java.util.function.Supplier;

/**
 * Positions from chat, laid out like Odin's /posmsg. /posalert and /posmsg alone open the menu;
 * /posmsg adds the text as a party message for when you get there, /posalert as a name:
 * <pre>
 * /posalert add in &lt;x1&gt; &lt;y1&gt; &lt;z1&gt; &lt;x2&gt; &lt;y2&gt; &lt;z2&gt; &lt;name&gt;   a box between two corners
 * /posalert add at &lt;x&gt; &lt;y&gt; &lt;z&gt; &lt;radius&gt; &lt;name&gt;            a box around a block
 * /posalert add here &lt;radius&gt; &lt;name&gt;                    a box around where you stand
 * /posalert remove &lt;#n | name&gt;  ·  list  ·  clear
 * </pre>
 */
public final class PositionAlertCommands {
	private PositionAlertCommands() {
	}

	public static LiteralArgumentBuilder<FabricClientCommandSource> command(String name) {
		boolean message = name.equals("posmsg");
		var in = ClientCommands.literal("in").then(coord("x1", 0).then(coord("y1", 1).then(coord("z1", 2)
			.then(coord("x2", 0).then(coord("y2", 1).then(coord("z2", 2).then(nameArg().executes(c -> say(c.getSource(),
				() -> addBox(message, name(c), block(c, "x1"), block(c, "y1"), block(c, "z1"), block(c, "x2"), block(c, "y2"), block(c, "z2")))))))))));
		var at = ClientCommands.literal("at").then(coord("x", 0).then(coord("y", 1).then(coord("z", 2)
			.then(radiusArg().then(nameArg().executes(c -> say(c.getSource(),
				() -> addAround(message, name(c), block(c, "x"), block(c, "y"), block(c, "z"), block(c, "radius")))))))));
		var here = ClientCommands.literal("here").then(radiusArg().then(nameArg().executes(c -> say(c.getSource(),
			() -> addHere(message, name(c), block(c, "radius"))))));
		var remove = ClientCommands.literal("remove").then(ClientCommands.argument("which", StringArgumentType.greedyString())
			.suggests(suggest(PositionAlertCommands::removeSuggestions))
			.executes(c -> say(c.getSource(), () -> remove(StringArgumentType.getString(c, "which")))));
		return ClientCommands.literal(name)
			.executes(c -> open())
			.then(ClientCommands.literal("list").executes(c -> say(c.getSource(), PositionAlertCommands::list)))
			.then(ClientCommands.literal("clear").executes(c -> say(c.getSource(), PositionAlertCommands::clear)))
			.then(ClientCommands.literal("add").then(in).then(at).then(here))
			.then(remove);
	}

	private static int open() {
		// Chat closes itself after the command ran, so the menu opens a moment later.
		Minecraft client = Minecraft.getInstance();
		client.schedule(() -> client.gui.setScreen(new dev.stray.client.ui.PositionsScreen(null)));
		return Command.SINGLE_SUCCESS;
	}

	/** A coordinate, suggesting your own block coordinate on that axis. */
	private static RequiredArgumentBuilder<FabricClientCommandSource, Double> coord(String name, int axis) {
		return ClientCommands.argument(name, MathArgument.number()).suggests((context, builder) -> {
			LocalPlayer player = Minecraft.getInstance().player;
			if (player != null) {
				BlockPos pos = player.blockPosition();
				builder.suggest(axis == 0 ? pos.getX() : axis == 1 ? pos.getY() : pos.getZ());
			}
			return builder.buildFuture();
		});
	}

	private static RequiredArgumentBuilder<FabricClientCommandSource, Double> radiusArg() {
		return ClientCommands.argument("radius", MathArgument.between(0, 64));
	}

	private static RequiredArgumentBuilder<FabricClientCommandSource, String> nameArg() {
		return ClientCommands.argument("name", StringArgumentType.greedyString());
	}

	private static String name(CommandContext<FabricClientCommandSource> c) {
		return StringArgumentType.getString(c, "name").trim();
	}

	private static int block(CommandContext<FabricClientCommandSource> c, String arg) {
		return (int) Math.floor(c.getArgument(arg, Double.class));
	}

	private static String addBox(boolean message, String name, int x1, int y1, int z1, int x2, int y2, int z2) {
		if (name.isEmpty()) {
			return message ? "§cType the message." : "§cGive the position a name.";
		}
		List<PositionAlerts.Area> areas = StrayConfig.get().positionAreas;
		for (PositionAlerts.Area area : areas) {
			if (area.name.trim().equalsIgnoreCase(name)) {
				return "§cThere's already a position called \"" + name + "\". Remove it first.";
			}
		}
		PositionAlerts.Area area = new PositionAlerts.Area();
		area.name = name;
		if (message) {
			area.message = name;
			area.alert = false;
		}
		area.floor = PositionAlerts.floor();
		area.from = x1 + " " + y1 + " " + z1;
		area.to = x2 + " " + y2 + " " + z2;
		areas.add(area);
		StrayConfig.get().save();
		String off = StrayConfig.get().positionAlerts ? "" : " §7(Positions is off: turn it on in Dungeons.)";
		return "Added position #" + areas.size() + " \"" + name + "\": " + area.from + " to " + area.to + "." + off;
	}

	private static String addAround(boolean message, String name, int x, int y, int z, int radius) {
		return addBox(message, name, x - radius, y - radius, z - radius, x + radius, y + radius, z + radius);
	}

	private static String addHere(boolean message, String name, int radius) {
		LocalPlayer player = Minecraft.getInstance().player;
		if (player == null) {
			return "§cNot in a world.";
		}
		BlockPos pos = player.blockPosition();
		return addAround(message, name, pos.getX(), pos.getY(), pos.getZ(), radius);
	}

	private static String list() {
		List<PositionAlerts.Area> areas = StrayConfig.get().positionAreas;
		if (areas.isEmpty()) {
			return "No positions yet. §7/posalert opens the menu to place one.";
		}
		StringBuilder out = new StringBuilder("Positions:");
		for (int i = 0; i < areas.size(); i++) {
			PositionAlerts.Area area = areas.get(i);
			out.append("\n§7").append(i + 1).append(". §f").append(area.name.isBlank() ? "(no name)" : area.name)
				.append(" §7").append(area.from).append(" to ").append(area.to);
		}
		return out.toString();
	}

	private static String clear() {
		int count = StrayConfig.get().positionAreas.size();
		StrayConfig.get().positionAreas.clear();
		StrayConfig.get().save();
		return "Removed all " + count + " position" + (count == 1 ? "" : "s") + ".";
	}

	/** "#2", "#2-Name", "2" or the name. */
	private static String remove(String raw) {
		List<PositionAlerts.Area> areas = StrayConfig.get().positionAreas;
		String input = raw.trim();
		int index = -1;
		String number = input.startsWith("#") ? input.substring(1) : input;
		int dash = number.indexOf('-');
		if (dash > 0) {
			number = number.substring(0, dash);
		}
		try {
			index = Integer.parseInt(number.trim()) - 1;
		} catch (NumberFormatException ignored) {
			for (int i = 0; i < areas.size(); i++) {
				if (areas.get(i).label().trim().equalsIgnoreCase(input)) {
					index = i;
					break;
				}
			}
		}
		if (index < 0 || index >= areas.size()) {
			return "§cNo position \"" + input + "\". §7/posalert list";
		}
		PositionAlerts.Area removed = areas.remove(index);
		StrayConfig.get().save();
		return "Removed position #" + (index + 1) + " \"" + removed.name + "\".";
	}

	private static List<String> removeSuggestions() {
		List<PositionAlerts.Area> areas = StrayConfig.get().positionAreas;
		List<String> out = new java.util.ArrayList<>();
		for (int i = 0; i < areas.size(); i++) {
			out.add("#" + (i + 1) + "-" + areas.get(i).name.trim());
		}
		return out;
	}

	private static SuggestionProvider<FabricClientCommandSource> suggest(Supplier<List<String>> names) {
		return (context, builder) -> {
			String typed = builder.getRemaining().toLowerCase(Locale.ROOT);
			for (String name : names.get()) {
				if (name.toLowerCase(Locale.ROOT).contains(typed)) {
					builder.suggest(name);
				}
			}
			return builder.buildFuture();
		};
	}

	private static int say(FabricClientCommandSource source, Supplier<String> action) {
		source.sendFeedback(Chat.line("§f" + action.get()));
		return Command.SINGLE_SUCCESS;
	}
}
