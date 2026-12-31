package dev.stray.client.item;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import dev.stray.client.config.StrayConfig;
import dev.stray.client.ui.Theme;
import dev.stray.client.util.Chat;
import dev.stray.client.util.MathText;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;

import java.util.List;
import java.util.Locale;
import java.util.Set;

public final class RawmatsCommands {
	private static final Set<String> KEYWORDS = Set.of("clear", "off", "none", "refresh", "raw", "enchanted", "ench");

	private RawmatsCommands() {
	}

	public static LiteralArgumentBuilder<FabricClientCommandSource> command() {
		return ClientCommands.literal("rawmats")
			.executes(context -> trackHeld())
			.then(ClientCommands.argument("id", StringArgumentType.greedyString())
				.suggests(suggest())
				.executes(context -> track(StringArgumentType.getString(context, "id"))));
	}

	private static SuggestionProvider<FabricClientCommandSource> suggest() {
		return (context, builder) -> {
			String remaining = builder.getRemaining();
			String lower = remaining.trim().toLowerCase(Locale.ROOT);
			for (String word : new String[]{"clear", "raw", "enchanted", "refresh"}) {
				if (word.startsWith(lower)) {
					builder.suggest(word);
				}
			}
			if (lower.isEmpty()) {
				return builder.buildFuture();
			}
			List<String> hits;
			if (lower.startsWith("sb:") || lower.startsWith("skyblock:")) {
				hits = ItemIds.suggest(remaining, 40);
			} else {
				hits = ItemIds.suggest("sb:" + remaining.trim(), 40);
				if (hits.isEmpty()) {
					hits = ItemIds.suggest(remaining, 20);
				}
			}
			for (String hit : hits) {
				builder.suggest(hit);
			}
			return builder.buildFuture();
		};
	}

	public static int trackHeld() {
		String id = ItemStorage.idOf(ItemIds.held(Minecraft.getInstance().player));
		if (id == null) {
			Chat.tell(Chat.line(muted("Hold a Skyblock item or type /st rawmats <id> [count].")));
			return 0;
		}
		return track(id);
	}

	public static int track(String query) {
		if (query == null || query.isBlank()) {
			return trackHeld();
		}
		String trimmed = query.trim();
		if (trimmed.equalsIgnoreCase("clear") || trimmed.equalsIgnoreCase("off") || trimmed.equalsIgnoreCase("none")) {
			RawmatsTracker.clear();
			Chat.tell(Chat.tag("Raw mats").append(muted("cleared")));
			return Command.SINGLE_SUCCESS;
		}
		if (trimmed.equalsIgnoreCase("refresh")) {
			SkyblockProfileApi.refresh();
			Chat.tell(Chat.tag("Raw mats").append(muted("refreshing storage")));
			return Command.SINGLE_SUCCESS;
		}
		if (trimmed.equalsIgnoreCase("raw") || trimmed.equalsIgnoreCase("enchanted") || trimmed.equalsIgnoreCase("ench")) {
			StrayConfig config = StrayConfig.get();
			config.rawmatsEnchanted = trimmed.toLowerCase(Locale.ROOT).startsWith("ench");
			config.save();
			Chat.tell(Chat.tag("Raw mats").append(colored(config.rawmatsModeLabel(), Theme.TEXT)));
			return Command.SINGLE_SUCCESS;
		}
		Query parsed = parse(trimmed);
		ItemIds.Preview preview = ItemIds.resolve(parsed.id());
		String id = SkyblockRecipes.normalize(preview.kind() == ItemIds.Kind.SKYBLOCK ? preview.canonical() : parsed.id());
		if (id.isBlank()) {
			Chat.tell(Chat.line(muted("Unknown item. Try sb:HYPERION or hold the item and run /st rawmats.")));
			return 0;
		}
		RawmatsTracker.set(id, parsed.count());
		RawmatsTracker.Snapshot snap = RawmatsTracker.snapshot();
		MutableComponent line = Chat.tag("Raw mats").append(colored(snap.name(), Theme.TEXT));
		if (parsed.count() > 1L) {
			line.append(colored(" ×" + parsed.count(), Theme.ACCENT));
		}
		if (snap.made() > 0L) {
			line.append(muted("  " + snap.made() + " done"));
		}
		line.append(muted(snap.recipe()
			? "  " + StrayConfig.get().rawmatsModeLabel().toLowerCase(Locale.ROOT) + "  " + snap.complete() + "/" + snap.total() + " materials"
			: "  no craft tree, tracking the item itself"));
		Chat.tell(line);
		int shown = 0;
		for (RawmatsTracker.Line row : snap.lines()) {
			if (shown >= 8) {
				Chat.tell(muted("  +" + (snap.lines().size() - shown) + " more on the HUD"));
				break;
			}
			String mark = row.done() ? "done" : row.have() + "/" + row.need();
			Chat.tell(colored("  " + row.name() + "  " + mark, row.done() ? Theme.ACCENT : Theme.TEXT));
			if (row.hasNote()) {
				Chat.tell(muted("    " + row.note()));
			}
			shown++;
		}
		if (!ItemStorage.hasApiStorage() && (!snap.sawEnder() || !snap.sawBackpack() || !snap.sawSacks())) {
			Chat.tell(Chat.line(muted("Ender Chest, backpacks, and sacks load when you join a server or run /st rawmats.")));
		}
		return Command.SINGLE_SUCCESS;
	}

	private static Query parse(String trimmed) {
		MathText.Amount amount = MathText.amount(trimmed);
		if (amount == null || KEYWORDS.contains(amount.item().toLowerCase(Locale.ROOT))) {
			return new Query(trimmed, 1L);
		}
		return new Query(amount.item(), StrayConfig.clampRawmatsCount(amount.count()));
	}

	private record Query(String id, long count) {
	}

	private static MutableComponent muted(String value) {
		return colored(value, Theme.MUTED);
	}

	private static MutableComponent colored(String value, int color) {
		return Component.literal(value).withStyle(Style.EMPTY.withColor(color & 0xFFFFFF));
	}
}
