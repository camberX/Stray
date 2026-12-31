package dev.stray.client.collection;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import dev.stray.client.config.StrayConfig;
import dev.stray.client.util.Chat;
import dev.stray.client.util.MathText;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;

import java.util.List;
import java.util.Locale;
import java.util.OptionalDouble;
import java.util.stream.Collectors;

/** {@code /stray collection <name> [goal]}, {@code /stray collection stop}. */
public final class CollectionCommands {
	private CollectionCommands() {
	}

	public static LiteralArgumentBuilder<FabricClientCommandSource> command() {
		return ClientCommands.literal("collection")
			.executes(context -> status())
			.then(ClientCommands.argument("name", StringArgumentType.greedyString())
				.suggests((context, builder) -> {
					String typed = builder.getRemaining().toLowerCase(Locale.ROOT);
					if ("stop".startsWith(typed)) {
						builder.suggest("stop");
					}
					for (Collections.Entry entry : Collections.all()) {
						if (entry.name().toLowerCase(Locale.ROOT).contains(typed)) {
							builder.suggest(entry.name());
						}
					}
					return builder.buildFuture();
				})
				.executes(context -> run(StringArgumentType.getString(context, "name").trim())));
	}

	private static int status() {
		StrayConfig config = StrayConfig.get();
		Collections.Entry entry = Collections.byId(config.collectionTracked);
		if (entry != null) {
			tell("Tracking §f" + entry.name() + (config.collectionGoal > 0 ? "§7, goal §f" + number(config.collectionGoal) : ""));
		}
		tell("§f/stray collection <name> [goal]§7, for example §f/stray collection wheat 100k§7. Stop with §f/stray collection stop§7.");
		return Command.SINGLE_SUCCESS;
	}

	static int run(String typed) {
		if (typed.equalsIgnoreCase("stop") || typed.equalsIgnoreCase("clear") || typed.equalsIgnoreCase("off")) {
			CollectionTracker.stop();
			tell("Stopped tracking");
			return Command.SINGLE_SUCCESS;
		}
		// Names have spaces too: the longest start that is a collection is the name, the rest is the goal.
		String[] words = typed.split("\\s+");
		for (int count = words.length; count > 0; count--) {
			List<Collections.Entry> found = Collections.find(String.join(" ", List.of(words).subList(0, count)));
			if (found.isEmpty()) {
				continue;
			}
			if (found.size() > 1) {
				tell("Which one? " + found.stream().limit(8).map(entry -> "§f" + entry.name()).collect(Collectors.joining("§7, ")));
				return 0;
			}
			String rest = String.join(" ", List.of(words).subList(count, words.length));
			long goal = 0L;
			if (!rest.isEmpty()) {
				OptionalDouble value = MathText.eval(rest.replace(",", ""));
				if (value.isEmpty() || !(value.getAsDouble() >= 1d) || value.getAsDouble() > 1e15) {
					tell("§f" + rest + "§7 is not a goal. Try a number like §f50000§7, §f100k§7 or §f1.5m§7.");
					return 0;
				}
				goal = Math.round(value.getAsDouble());
			}
			CollectionTracker.track(found.getFirst(), goal);
			tell("Tracking §f" + found.getFirst().name() + (goal > 0 ? "§7, goal §f" + number(goal) : ""));
			if (!CollectionTracker.sackMessagesSeen()) {
				tell("Items that go into your sacks only count live with SkyBlock's sack messages turned on.");
			}
			return Command.SINGLE_SUCCESS;
		}
		tell("There is no collection called §f" + typed);
		return 0;
	}

	private static void tell(String text) {
		Chat.tell(Chat.line("Collection", text));
	}

	private static String number(long value) {
		return String.format(Locale.ROOT, "%,d", value);
	}
}
