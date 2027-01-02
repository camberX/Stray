package dev.stray.client.ui;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.tree.CommandNode;
import dev.stray.client.config.StrayConfig;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.client.Minecraft;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** Chat aliases: `/hub extra` can become `/warp garden extra` when pass-args is on. */
public final class CommandShortcuts {
	public static final int MAX = 48;
	public static final int MAX_ALIAS = 32;
	public static final int MAX_COMMAND = 256;

	private static final Set<String> REGISTERED = new HashSet<>();
	private static Field childrenField;
	private static Field literalsField;
	private static boolean sending;

	private CommandShortcuts() {
	}

	public static void register(CommandDispatcher<FabricClientCommandSource> dispatcher) {
		REGISTERED.clear();
		apply(dispatcher, false);
	}

	public static void sync() {
		CommandDispatcher<FabricClientCommandSource> dispatcher = ClientCommands.getActiveDispatcher();
		if (dispatcher != null) {
			apply(dispatcher, true);
		}
	}

	private static void apply(CommandDispatcher<FabricClientCommandSource> dispatcher, boolean refresh) {
		Set<String> desired = desiredAliases();
		REGISTERED.removeIf(name -> {
			if (desired.contains(name)) {
				return false;
			}
			removeChild(dispatcher.getRoot(), name);
			return true;
		});
		for (String name : desired) {
			if (REGISTERED.contains(name) || dispatcher.getRoot().getChild(name) != null) {
				continue;
			}
			REGISTERED.add(name);
			dispatcher.register(
				ClientCommands.literal(name)
					.executes(context -> runAlias(name, ""))
					.then(ClientCommands.argument("args", StringArgumentType.greedyString())
						.executes(context -> runAlias(name, StringArgumentType.getString(context, "args"))))
			);
		}
		if (refresh) {
			try {
				ClientCommands.refreshCommandCompletions();
			} catch (IllegalStateException ignored) {
			}
		}
	}

	private static Set<String> desiredAliases() {
		Set<String> names = new HashSet<>();
		for (StrayConfig.CommandShortcut row : StrayConfig.get().commandShortcuts) {
			names.add(registrationName(row.alias));
		}
		names.remove("");
		return names;
	}

	public static boolean handleTyped(String raw) {
		if (sending) {
			return false;
		}
		String message = raw == null ? "" : raw.trim();
		if (message.startsWith("/")) {
			message = message.substring(1).trim();
		}
		if (message.isEmpty()) {
			return false;
		}
		String alias = firstWord(message);
		return runAlias(alias.toLowerCase(Locale.ROOT), message.substring(alias.length()).trim()) == Command.SINGLE_SUCCESS;
	}

	private static String firstWord(String value) {
		for (int i = 0; i < value.length(); i++) {
			if (Character.isWhitespace(value.charAt(i))) {
				return value.substring(0, i);
			}
		}
		return value;
	}

	public static int open() {
		Minecraft client = Minecraft.getInstance();
		client.execute(() -> {
			if (client.gui.screen() instanceof CommandShortcutScreen screen) {
				screen.onClose();
			} else {
				client.gui.setScreen(new CommandShortcutScreen(client.gui.screen()));
			}
		});
		return Command.SINGLE_SUCCESS;
	}

	private static StrayConfig.CommandShortcut find(StrayConfig config, String alias) {
		String key = normalizeAlias(alias).toLowerCase(Locale.ROOT);
		for (StrayConfig.CommandShortcut row : config.commandShortcuts) {
			if (key.equals(normalizeAlias(row.alias).toLowerCase(Locale.ROOT))) {
				return row;
			}
		}
		return null;
	}

	public static boolean upsert(String aliasRaw, String commandRaw) {
		String alias = normalizeAlias(aliasRaw);
		String command = normalizeCommand(commandRaw);
		if (alias.isEmpty() || command.isEmpty()) {
			return false;
		}
		StrayConfig config = StrayConfig.get();
		normalize(config);
		StrayConfig.CommandShortcut row = find(config, alias);
		if (row == null) {
			if (config.commandShortcuts.size() >= MAX) {
				return false;
			}
			row = new StrayConfig.CommandShortcut();
			row.alias = alias;
			config.commandShortcuts.add(row);
		}
		row.command = command;
		config.save();
		sync();
		return true;
	}

	public static void remove(int index) {
		StrayConfig config = StrayConfig.get();
		normalize(config);
		if (index < config.commandShortcuts.size()) {
			config.commandShortcuts.remove(index);
			config.save();
			sync();
		}
	}

	public static void normalize(StrayConfig config) {
		List<StrayConfig.CommandShortcut> next = new ArrayList<>();
		Set<String> seen = new HashSet<>();
		if (config.commandShortcuts != null) {
			for (StrayConfig.CommandShortcut row : config.commandShortcuts) {
				if (row == null) {
					continue;
				}
				String alias = normalizeAlias(row.alias);
				String command = normalizeCommand(row.command);
				if (alias.isEmpty() || command.isEmpty() || next.size() >= MAX || !seen.add(alias.toLowerCase(Locale.ROOT))) {
					continue;
				}
				row.alias = alias;
				row.command = command;
				next.add(row);
			}
		}
		config.commandShortcuts = next;
	}

	public static String normalizeAlias(String raw) {
		String value = firstWord(stripSlash(raw));
		return value.length() > MAX_ALIAS ? value.substring(0, MAX_ALIAS) : value;
	}

	public static String normalizeCommand(String raw) {
		String value = stripSlash(raw);
		return value.length() > MAX_COMMAND ? value.substring(0, MAX_COMMAND) : value;
	}

	private static int runAlias(String alias, String args) {
		if (sending) {
			return 0;
		}
		StrayConfig config = StrayConfig.get();
		StrayConfig.CommandShortcut match = find(config, alias);
		if (match == null) {
			return 0;
		}
		String expanded = normalizeCommand(match.command);
		if (expanded.isEmpty()) {
			return 0;
		}
		if (config.commandShortcutsPassArgs && !args.isBlank()) {
			expanded = expanded + " " + args.trim();
		}
		return send(expanded) ? Command.SINGLE_SUCCESS : 0;
	}

	private static String registrationName(String alias) {
		String name = normalizeAlias(alias).toLowerCase(Locale.ROOT);
		return name.matches("[a-z0-9_.+-]+") ? name : "";
	}

	@SuppressWarnings("unchecked")
	private static void removeChild(CommandNode<?> root, String name) {
		try {
			if (childrenField == null) {
				childrenField = CommandNode.class.getDeclaredField("children");
				literalsField = CommandNode.class.getDeclaredField("literals");
				childrenField.setAccessible(true);
				literalsField.setAccessible(true);
			}
			((Map<String, ?>) childrenField.get(root)).remove(name);
			((Map<String, ?>) literalsField.get(root)).remove(name);
		} catch (ReflectiveOperationException ignored) {
		}
	}

	private static String stripSlash(String raw) {
		String value = raw == null ? "" : raw.replace('\n', ' ').replace('\r', ' ').trim();
		while (value.startsWith("/")) {
			value = value.substring(1).trim();
		}
		return value;
	}

	private static boolean send(String command) {
		Minecraft client = Minecraft.getInstance();
		if (client.player == null || client.player.connection == null) {
			return false;
		}
		sending = true;
		try {
			client.player.connection.sendCommand(command);
			return true;
		} catch (RuntimeException ignored) {
			return false;
		} finally {
			sending = false;
		}
	}
}
