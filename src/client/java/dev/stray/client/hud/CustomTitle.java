package dev.stray.client.hud;

import com.mojang.brigadier.Command;
import dev.stray.client.config.StrayConfig;
import dev.stray.client.ui.CustomTitleScreen;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Shows a configured title when a configured snippet appears in chat.
 * Title text accepts {@code &} and {@code §} formatting codes, plus {@code &#RRGGBB}.
 */
public final class CustomTitle {
	public static final int MAX = 48;
	public static final int MAX_TEXT = 96;

	private CustomTitle() {
	}

	public static void onChat(Component message) {
		StrayConfig config = StrayConfig.get();
		if (message == null || !config.customTitleEnabled || config.customTitles == null) {
			return;
		}
		String raw = message.getString();
		if (raw.isBlank()) {
			return;
		}
		String hay = ChatFormatting.stripFormatting(raw).toLowerCase(Locale.ROOT);
		for (StrayConfig.CustomTitleRule rule : config.customTitles) {
			if (rule == null || rule.title == null || rule.title.isBlank()) {
				continue;
			}
			String needle = needle(rule.trigger);
			if (!needle.isEmpty() && hay.contains(needle)) {
				StrayTitle.show(parse(rule.title), Component.empty(), 5000);
				return;
			}
		}
	}

	public static int open() {
		Minecraft client = Minecraft.getInstance();
		client.execute(() -> {
			if (client.gui.screen() instanceof CustomTitleScreen open) {
				open.onClose();
			} else {
				client.gui.setScreen(new CustomTitleScreen(client.gui.screen()));
			}
		});
		return Command.SINGLE_SUCCESS;
	}

	public static boolean upsert(String triggerRaw, String titleRaw, int editingIndex) {
		String trigger = clip(triggerRaw);
		String title = clip(titleRaw);
		if (trigger.isEmpty() || title.isEmpty()) {
			return false;
		}
		StrayConfig config = StrayConfig.get();
		normalize(config);
		boolean editing = editingIndex >= 0 && editingIndex < config.customTitles.size();
		String key = needle(trigger);
		for (int i = 0; i < config.customTitles.size(); i++) {
			StrayConfig.CustomTitleRule same = config.customTitles.get(i);
			if (i != editingIndex && key.equals(needle(same.trigger))) {
				same.title = title;
				if (editing) {
					config.customTitles.remove(editingIndex);
				}
				config.save();
				return true;
			}
		}
		if (!editing && config.customTitles.size() >= MAX) {
			return false;
		}
		StrayConfig.CustomTitleRule row = editing ? config.customTitles.get(editingIndex) : new StrayConfig.CustomTitleRule();
		row.trigger = trigger;
		row.title = title;
		if (!editing) {
			config.customTitles.add(row);
		}
		config.save();
		return true;
	}

	public static boolean remove(int index) {
		StrayConfig config = StrayConfig.get();
		normalize(config);
		if (index < 0 || index >= config.customTitles.size()) {
			return false;
		}
		config.customTitles.remove(index);
		config.save();
		return true;
	}

	public static void normalize(StrayConfig config) {
		List<StrayConfig.CustomTitleRule> next = new ArrayList<>();
		Set<String> seen = new HashSet<>();
		if (config.customTitles != null) {
			for (StrayConfig.CustomTitleRule row : config.customTitles) {
				if (row == null) {
					continue;
				}
				String trigger = clip(row.trigger);
				String title = clip(row.title);
				if (trigger.isEmpty() || title.isEmpty() || !seen.add(needle(trigger))) {
					continue;
				}
				row.trigger = trigger;
				row.title = title;
				next.add(row);
				if (next.size() >= MAX) {
					break;
				}
			}
		}
		config.customTitles = next;
	}

	private static String needle(String trigger) {
		if (trigger == null) {
			return "";
		}
		String stripped = ChatFormatting.stripFormatting(trigger.replace('&', '\u00A7'));
		return stripped == null ? "" : stripped.toLowerCase(Locale.ROOT);
	}

	private static String clip(String raw) {
		String value = raw == null ? "" : raw.replace('\n', ' ').replace('\r', ' ').trim();
		return value.length() > MAX_TEXT ? value.substring(0, MAX_TEXT) : value;
	}

	public static Component parse(String raw) {
		if (raw == null || raw.isEmpty()) {
			return Component.empty();
		}
		MutableComponent root = Component.empty();
		Style style = Style.EMPTY;
		StringBuilder buffer = new StringBuilder();
		for (int i = 0; i < raw.length(); i++) {
			char current = raw.charAt(i);
			if ((current == '&' || current == '\u00A7') && i + 1 < raw.length()) {
				char next = raw.charAt(i + 1);
				if (next == '#' && i + 7 < raw.length()) {
					Integer rgb = hex(raw.substring(i + 2, i + 8));
					if (rgb != null) {
						flush(root, buffer, style);
						style = style.withColor(rgb);
						i += 7;
						continue;
					}
				}
				ChatFormatting formatting = ChatFormatting.getByCode(Character.toLowerCase(next));
				if (formatting != null) {
					flush(root, buffer, style);
					style = formatting == ChatFormatting.RESET ? Style.EMPTY : style.applyFormat(formatting);
					i++;
					continue;
				}
				if (next == current) {
					buffer.append(current);
					i++;
					continue;
				}
			}
			buffer.append(current);
		}
		flush(root, buffer, style);
		return root;
	}

	private static void flush(MutableComponent root, StringBuilder buffer, Style style) {
		if (!buffer.isEmpty()) {
			root.append(Component.literal(buffer.toString()).withStyle(style));
			buffer.setLength(0);
		}
	}

	private static Integer hex(String text) {
		for (int i = 0; i < text.length(); i++) {
			if (!HexFormat.isHexDigit(text.charAt(i))) {
				return null;
			}
		}
		return Integer.parseInt(text, 16);
	}
}
