package dev.stray.client.item;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import dev.stray.client.config.StrayConfig;
import dev.stray.client.util.MathText;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.network.chat.Component;

import java.util.List;
import java.util.Locale;
import java.util.function.Supplier;

/** /forgecraft add <item> [count] | remove <item> | list | clear: the Forge planner's list. */
public final class ForgeCraftCommands {
	private ForgeCraftCommands() {
	}

	public static LiteralArgumentBuilder<FabricClientCommandSource> command() {
		return ClientCommands.literal("forgecraft")
			.executes(c -> say(c.getSource(), ForgeCraft::list))
			.then(ClientCommands.literal("list").executes(c -> say(c.getSource(), ForgeCraft::list)))
			.then(ClientCommands.literal("clear").executes(c -> say(c.getSource(), ForgeCraft::clear)))
			.then(ClientCommands.literal("add").then(ClientCommands.argument("item", StringArgumentType.greedyString())
				.suggests(suggest(ForgeCraft::forgeNames))
				.executes(c -> say(c.getSource(), () -> add(StringArgumentType.getString(c, "item"))))))
			.then(ClientCommands.literal("remove").then(ClientCommands.argument("item", StringArgumentType.greedyString())
				.suggests(suggest(ForgeCraft::listedNames))
				.executes(c -> say(c.getSource(), () -> ForgeCraft.remove(StringArgumentType.getString(c, "item"))))));
	}

	/** "Refined Mithril 3", "Refined Mithril 5*2" or just the item. */
	private static String add(String raw) {
		MathText.Amount amount = MathText.amount(raw);
		if (amount == null) {
			return ForgeCraft.add(raw.trim(), 1L);
		}
		return ForgeCraft.add(amount.item(), Math.max(1L, Math.min(100_000L, amount.count())));
	}

	private static SuggestionProvider<FabricClientCommandSource> suggest(Supplier<List<String>> names) {
		return (context, builder) -> {
			String typed = builder.getRemaining().toLowerCase(Locale.ROOT);
			for (String name : names.get()) {
				if (name.toLowerCase(Locale.ROOT).startsWith(typed) || name.toLowerCase(Locale.ROOT).contains(typed)) {
					builder.suggest(name);
				}
			}
			return builder.buildFuture();
		};
	}

	private static int say(FabricClientCommandSource source, Supplier<String> action) {
		String said = action.get();
		if (!StrayConfig.get().forgeOn()) {
			said += " §7(The Forge planner HUD is off: turn it on in Mining > Mining HUDs.)";
		}
		source.sendFeedback(Component.literal("§bStray §7» §f" + said));
		return Command.SINGLE_SUCCESS;
	}
}
