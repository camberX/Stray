package dev.stray.client.combat;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import dev.stray.client.config.StrayConfig;
import dev.stray.client.util.Chat;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.client.Minecraft;

import java.util.List;
import java.util.function.ToIntFunction;

/**
 * OdinClient /autoclicker add|remove|clear|list, using the same held() key.
 */
public final class AutoClickerCommands {
	private AutoClickerCommands() {
	}

	public static LiteralArgumentBuilder<FabricClientCommandSource> command() {
		return ClientCommands.literal("autoclicker")
			.then(sides("add", left -> edit(left, true)))
			.then(sides("remove", left -> edit(left, false)))
			.then(sides("clear", left -> clear(left, !left))
				.then(ClientCommands.literal("all").executes(context -> clear(true, true))))
			.then(ClientCommands.literal("list").executes(context -> list()));
	}

	/** {@code name left} and {@code name right}; the action gets whether it was left. */
	private static LiteralArgumentBuilder<FabricClientCommandSource> sides(String name, ToIntFunction<Boolean> action) {
		return ClientCommands.literal(name)
			.then(ClientCommands.literal("left").executes(context -> action.applyAsInt(true)))
			.then(ClientCommands.literal("right").executes(context -> action.applyAsInt(false)));
	}

	private static int edit(boolean left, boolean add) {
		String item = OdinClicks.held();
		if (item == null) {
			tell(add ? "Hold an item to whitelist." : "Hold an item to remove from whitelist.");
			return 0;
		}
		StrayConfig config = StrayConfig.get();
		List<String> whitelist = left ? config.autoClickerLeftWhitelist : config.autoClickerRightWhitelist;
		String name = " the " + (left ? "left" : "right") + " whitelist.";
		if (whitelist.contains(item) == add) {
			tell("\"" + item + "\" " + (add ? "is already in" : "isn't in") + name);
			return Command.SINGLE_SUCCESS;
		}
		if (add) {
			whitelist.add(item);
		} else {
			whitelist.remove(item);
		}
		config.save();
		tell((add ? "Added \"" : "Removed \"") + item + (add ? "\" to" : "\" from") + name);
		return Command.SINGLE_SUCCESS;
	}

	private static int clear(boolean left, boolean right) {
		if (left) {
			StrayConfig.get().autoClickerLeftWhitelist.clear();
		}
		if (right) {
			StrayConfig.get().autoClickerRightWhitelist.clear();
		}
		StrayConfig.get().save();
		tell(left && right ? "All whitelists cleared." : left ? "Left whitelist cleared." : "Right whitelist cleared.");
		return Command.SINGLE_SUCCESS;
	}

	private static int list() {
		String left = String.join(", ", StrayConfig.get().autoClickerLeftWhitelist);
		String right = String.join(", ", StrayConfig.get().autoClickerRightWhitelist);
		tell("Autoclicker whitelist:");
		tell("Left: " + (left.isEmpty() ? "empty" : left));
		tell("--------------------");
		tell("Right: " + (right.isEmpty() ? "empty" : right));
		return Command.SINGLE_SUCCESS;
	}

	private static void tell(String text) {
		Minecraft client = Minecraft.getInstance();
		if (client.player != null) {
			client.player.sendSystemMessage(Chat.line(text));
		}
	}
}
