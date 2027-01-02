package dev.stray.client.render;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import dev.stray.client.config.StrayConfig;
import dev.stray.client.ui.Theme;
import dev.stray.client.util.Chat;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

import java.util.List;
import java.util.Locale;

public final class EspCommands {
	private EspCommands() {
	}

	public static LiteralArgumentBuilder<FabricClientCommandSource> command() {
		return ClientCommands.literal("esp")
			.executes(context -> status())
			.then(ClientCommands.argument("nametag", StringArgumentType.greedyString())
				.executes(context -> set(StringArgumentType.getString(context, "nametag"))));
	}

	private static int status() {
		StrayConfig config = StrayConfig.get();
		List<String> labels = config.nametagEspLabels();
		if (labels.isEmpty()) {
			Chat.tell(Chat.line(muted("Glow ESP nametags that contain a word: /st esp <text>. Add more than one. /st esp clear turns them all off.")));
			return Command.SINGLE_SUCCESS;
		}
		Chat.tell(Chat.tag("ESP")
			.append(muted("glowing nametags containing "))
			.append(bright(String.join(", ", labels))));
		int learned = 0;
		for (String label : labels) {
			learned += EspMobPrint.learned(label.toLowerCase(Locale.ROOT));
		}
		if (learned > 0) {
			Chat.tell(Chat.line(muted("Learned " + learned + " look" + (learned == 1 ? "" : "s") + " from named mobs — copies glow at render distance.")));
		}
		return Command.SINGLE_SUCCESS;
	}

	private static int set(String query) {
		String trimmed = query == null ? "" : query.trim();
		StrayConfig config = StrayConfig.get();
		if (trimmed.isEmpty() || trimmed.equalsIgnoreCase("clear") || trimmed.equalsIgnoreCase("off") || trimmed.equalsIgnoreCase("none")) {
			config.clearNametagEsp();
			EspMobPrint.clear();
			config.save();
			Chat.tell(Chat.tag("ESP")
				.append(muted("nametag filters cleared")));
			return Command.SINGLE_SUCCESS;
		}
		if (trimmed.toLowerCase(Locale.ROOT).startsWith("clear ")) {
			String drop = trimmed.substring(6).trim();
			if (config.removeNametagEsp(drop)) {
				EspMobPrint.drop(drop.toLowerCase(Locale.ROOT));
				config.save();
				Chat.tell(Chat.tag("ESP")
					.append(muted("removed "))
					.append(bright(drop)));
			} else {
				Chat.tell(Chat.line(muted("No nametag ESP named " + drop + ".")));
			}
			return Command.SINGLE_SUCCESS;
		}
		if (!config.addNametagEsp(trimmed)) {
			Chat.tell(Chat.tag("ESP")
				.append(muted("already glowing "))
				.append(bright(trimmed)));
			return Command.SINGLE_SUCCESS;
		}
		config.save();
		int nearby = MobGlowRenderer.nearbyCount();
		MutableComponent line = Chat.tag("ESP").append(muted("added ")).append(bright(trimmed));
		List<String> labels = config.nametagEspLabels();
		if (labels.size() > 1) {
			line.append(muted("  " + labels.size() + " filters"));
		}
		if (nearby > 0) {
			line.append(muted("  " + nearby + " nearby"));
		}
		Chat.tell(line);
		if (EspMobPrint.learned(trimmed.toLowerCase(Locale.ROOT)) == 0) {
			Chat.tell(Chat.line(muted("Walk up to one named mob in this world. Stray copies its type and armor, then forgets the look when you change worlds.")));
		}
		return Command.SINGLE_SUCCESS;
	}

	private static MutableComponent muted(String value) {
		return Component.literal(value).withColor(Theme.MUTED & 0xFFFFFF);
	}

	private static MutableComponent bright(String value) {
		return Component.literal(value).withColor(Theme.TEXT & 0xFFFFFF);
	}

}
