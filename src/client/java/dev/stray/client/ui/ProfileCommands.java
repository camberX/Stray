package dev.stray.client.ui;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import dev.stray.client.config.StrayConfig;
import dev.stray.client.dungeon.DungeonParty;
import dev.stray.client.location.SkyblockLocation;
import dev.stray.client.util.Chat;
import dev.stray.client.visual.NickHider;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.util.StringUtil;
import net.minecraft.world.entity.player.Player;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class ProfileCommands {
	private ProfileCommands() {
	}

	public static LiteralArgumentBuilder<FabricClientCommandSource> command() {
		return command("pv");
	}

	public static LiteralArgumentBuilder<FabricClientCommandSource> command(String literal) {
		return ClientCommands.literal(literal)
			.executes(context -> open(""))
			.then(ClientCommands.argument("player", StringArgumentType.greedyString())
				.suggests((context, builder) -> {
					String typed = builder.getRemaining().toLowerCase(Locale.ROOT);
					for (String name : knownNames()) {
						if (name.toLowerCase(Locale.ROOT).startsWith(typed)) {
							builder.suggest(name);
						}
					}
					return builder.buildFuture();
				})
				.executes(context -> open(StringArgumentType.getString(context, "player"))));
	}

	private static final Pattern MC_NAME = Pattern.compile("[A-Za-z0-9_]{3,16}");
	/** SkyBlock tab lines: "[392] Name ♲", "[280] ◆ [MVP+] Name". */
	private static final Pattern TAB_LINE = Pattern.compile(
		"^\\[\\d{1,3}\\] (?:\\S{1,2} )?(?:\\[[^\\]]{1,24}\\] )*([A-Za-z0-9_]{3,16})\\b");

	/**
	 * Names for tab completion: you, your party, the players around you and the tab list (on
	 * SkyBlock the names are read from its lines, since its entries are not the real players).
	 */
	public static List<String> knownNames() {
		Minecraft client = Minecraft.getInstance();
		Set<String> names = new LinkedHashSet<>();
		names.add(NickHider.realName());
		for (DungeonParty.Member member : DungeonParty.all()) {
			names.add(member.name);
		}
		if (client.level != null) {
			for (Player player : client.level.players()) {
				if (player.getUUID().version() == 4 || !SkyblockLocation.onHypixel) {
					names.add(player.getGameProfile().name());
				}
			}
		}
		if (client.getConnection() != null) {
			for (PlayerInfo info : client.getConnection().getOnlinePlayers()) {
				if (info.getProfile().id().version() == 4 || !SkyblockLocation.onHypixel) {
					names.add(info.getProfile().name());
				}
				if (info.getTabListDisplayName() != null) {
					Matcher m = TAB_LINE.matcher(StringUtil.stripColor(info.getTabListDisplayName().getString()).trim());
					if (m.find()) {
						names.add(m.group(1));
					}
				}
			}
		}
		names.removeIf(name -> name == null || !MC_NAME.matcher(name).matches());
		List<String> sorted = new ArrayList<>(names);
		sorted.sort(String.CASE_INSENSITIVE_ORDER);
		return sorted;
	}

	public static boolean handleTyped(String raw) {
		if (!StrayConfig.get().profileViewerEnabled) {
			return false;
		}
		String message = raw == null ? "" : raw.trim();
		if (message.startsWith("/")) {
			message = message.substring(1).trim();
		}
		String cmd = firstWord(message).toLowerCase(Locale.ROOT);
		if (!"pv".equals(cmd) && !"profile".equals(cmd)) {
			return false;
		}
		open(firstWord(message.substring(cmd.length()).trim()));
		return true;
	}

	private static String firstWord(String text) {
		int end = 0;
		while (end < text.length() && !Character.isWhitespace(text.charAt(end))) {
			end++;
		}
		return text.substring(0, end);
	}

	public static int open(String name) {
		Minecraft client = Minecraft.getInstance();
		if (name == null || name.isBlank()) {
			// No name: your own profile, not whoever you looked up last.
			name = NickHider.realName();
		}
		String target = name;
		if (!StrayConfig.get().profileViewerEnabled) {
			client.gui.hud.getChat().addClientSystemMessage(Chat.line("Turn on Profile viewer in Menus."));
			return 0;
		}
		client.execute(() -> {
			if (client.gui.screen() instanceof ProfileViewerScreen screen) {
				screen.lookup(target);
			} else {
				client.gui.setScreen(new ProfileViewerScreen(target));
			}
		});
		return Command.SINGLE_SUCCESS;
	}
}
