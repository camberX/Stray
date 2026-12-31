package dev.stray.client.item;

import dev.stray.client.util.Text;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Sack pickups never enter the inventory. Chat is
 * {@code [Sacks] +345 items. (Last 2s.)}; hover has the real lines
 * {@code +345 Coal (Mining Sack, …)}. Compacting is
 * {@code +8 items, -1,417 items} with added and removed hover rows.
 * Every message covers the time since the one before it, so they never overlap
 * and each row is exactly what changed in the sacks.
 */
public final class SackLive {
	private static final Pattern CHUNK = Pattern.compile("([+-])\\s*([\\d,]+)\\s+([^-+]+?)(?=\\s*[+-]\\s*[\\d,]|$)");
	private static final Pattern MOVED = Pattern.compile(
		"(?i)moved\\s+(?:([\\d,]+)x?\\s+)?(.+?)\\s+to your sacks"
	);
	private SackLive() {
	}

	public static void onChat(Component message) {
		// The packet handler runs twice per message: on the network thread, which
		// only passes it on, and then on the game thread. Count it once.
		Minecraft client = Minecraft.getInstance();
		if (client != null && !client.isSameThread()) {
			return;
		}
		if (message == null) {
			return;
		}
		String text = plain(message);
		if (text.isEmpty() || !isSackLine(text) && !MOVED.matcher(text).find()) {
			return;
		}
		List<Change> changes = isSackLine(text)
			? parseDeltas(hoverText(message))
			: parseMoved(text);
		if (isSackLine(text) && !changes.isEmpty()) {
			Map<String, Long> rows = new LinkedHashMap<>();
			for (Change change : changes) {
				rows.merge(change.name, change.delta, Long::sum);
			}
			dev.stray.client.collection.CollectionTracker.onSacks(rows, text);
		}
		if (changes.isEmpty() || ItemStorage.sackScreenOpen()) {
			return;
		}
		apply(changes, isSackLine(text));
	}

	private static void apply(List<Change> changes, boolean sackMessage) {
		SkyblockItems.load();
		SkyblockRecipes.load();
		Map<String, Long> net = new LinkedHashMap<>();
		Set<String> removed = new HashSet<>();
		for (Change change : changes) {
			String id = idOf(change.name);
			if (id == null) {
				continue;
			}
			net.merge(id, change.delta, Long::sum);
			if (change.delta < 0L) {
				removed.add(SkyblockRecipes.normalize(id));
			}
		}
		if (sackMessage) {
			ItemStorage.settleSupercrafts(removed);
		}
		for (Map.Entry<String, Long> entry : net.entrySet()) {
			long delta = entry.getValue();
			ItemStorage.applySackDelta(entry.getKey(), delta);
			// With removed rows a gain can be loot changing form, which is not profit.
			if (delta > 0L && removed.isEmpty()) {
				dev.stray.client.slayer.SlayerProfit.onSackGain(entry.getKey(), delta);
			}
		}
	}

	/** Gemstone rows put the stat symbol before the name: {@code ✧ Rough Topaz Gemstone}. */
	static String idOf(String name) {
		String id = SkyblockItems.idFromName(name);
		if (id != null) {
			return id;
		}
		int start = 0;
		while (start < name.length() && !Character.isLetterOrDigit(name.charAt(start))) {
			start++;
		}
		return start == 0 ? null : SkyblockItems.idFromName(name.substring(start));
	}

	private static boolean isSackLine(String text) {
		String lower = text.toLowerCase(Locale.ROOT);
		return lower.contains("[sacks]")
			|| lower.contains("sacks »")
			|| lower.contains("sacks >")
			|| lower.contains("sacks:");
	}

	private static List<Change> parseMoved(String text) {
		Matcher matcher = MOVED.matcher(text);
		List<Change> out = new ArrayList<>();
		if (matcher.find()) {
			long amount = matcher.group(1) == null ? 1L : Text.count(matcher.group(1));
			String name = cleanName(matcher.group(2));
			if (amount > 0L && !skipName(name)) {
				out.add(new Change(name, amount));
			}
		}
		return out;
	}

	private static List<Change> parseDeltas(String text) {
		if (text == null || text.isBlank()) {
			return List.of();
		}
		List<Change> out = new ArrayList<>();
		for (String raw : text.split("\\R")) {
			String line = Text.strip(raw).replaceAll("\\([^)]*\\)", " ").trim();
			if (line.isEmpty()) {
				continue;
			}
			Matcher matcher = CHUNK.matcher(line);
			while (matcher.find()) {
				String name = cleanName(matcher.group(3));
				if (skipName(name)) {
					continue;
				}
				long amount = Text.count(matcher.group(2));
				if (amount == 0L) {
					continue;
				}
				if ("-".equals(matcher.group(1))) {
					amount = -amount;
				}
				out.add(new Change(name, amount));
			}
		}
		return out;
	}

	private static boolean skipName(String name) {
		if (name.isEmpty()) {
			return true;
		}
		String lower = name.toLowerCase(Locale.ROOT);
		return lower.equals("item")
			|| lower.equals("items")
			|| lower.startsWith("item")
			|| lower.startsWith("from ")
			|| lower.startsWith("added ")
			|| lower.startsWith("removed ")
			|| lower.startsWith("this message")
			|| lower.startsWith("last ");
	}

	private static String cleanName(String raw) {
		if (raw == null) {
			return "";
		}
		String name = Text.strip(raw).trim();
		name = name.replaceAll("(?i)\\s*\\([^)]*\\)\\s*$", "");
		name = Text.collapse(name).trim();
		return name;
	}

	private static String plain(Component message) {
		if (message == null) {
			return "";
		}
		String text = ChatFormatting.stripFormatting(message.getString());
		return text == null ? "" : text.trim();
	}

	private static String hoverText(Component message) {
		StringBuilder out = new StringBuilder();
		collectHover(message, out);
		return out.toString();
	}

	private static void collectHover(Component node, StringBuilder out) {
		if (node == null) {
			return;
		}
		appendHover(node.getStyle().getHoverEvent(), out);
		for (Component part : node.toFlatList()) {
			appendHover(part.getStyle().getHoverEvent(), out);
		}
		for (Component child : node.getSiblings()) {
			collectHover(child, out);
		}
	}

	private static void appendHover(HoverEvent event, StringBuilder out) {
		if (!(event instanceof HoverEvent.ShowText show)) {
			return;
		}
		String text = plain(show.value());
		if (text.isEmpty() || out.toString().contains(text)) {
			return;
		}
		if (!out.isEmpty()) {
			out.append('\n');
		}
		out.append(text);
	}

	private record Change(String name, long delta) {
	}
}
