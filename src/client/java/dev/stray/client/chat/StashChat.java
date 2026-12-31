package dev.stray.client.chat;

import dev.stray.client.config.StrayConfig;
import dev.stray.client.mixin.ChatComponentAccessor;
import dev.stray.client.ui.Theme;
import dev.stray.client.util.Chat;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.chat.GuiMessage;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Collapses Hypixel stash pickup spam into one clickable line.
 * Clicks and hovers are copied from the original {@code CLICK HERE} span.
 */
public final class StashChat {
	private static final Pattern HEADER = Pattern.compile(
		"(?i)you have\\s+([\\d,]+)\\s+(items?|materials?)\\s+stashed away"
	);
	private static final Pattern TYPES = Pattern.compile(
		"(?i)this totals\\s+([\\d,]+)\\s+types? of materials"
	);
	private static final Pattern CLICK = Pattern.compile(
		"(?i)click here\\s+to pick them up"
	);
	private static final long HOLD_MS = 2500L;
	private static final long BLANK_MS = 1000L;

	private static boolean reentry;
	private static Pending pending;
	private static Component heldBlank;
	private static long lastCompactAt;

	private StashChat() {
	}

	/** {@code null} drops this chat line (held for a later compact line). */
	public static Component filter(Component message) {
		if (reentry || message == null || !StrayConfig.get().stashChatCompact) {
			return message;
		}
		String plain = plain(message);
		if (plain.isEmpty()) {
			if (!dropBlank() && heldBlank == null) {
				heldBlank = message;
			}
			return null;
		}
		Matcher header = HEADER.matcher(plain);
		Matcher types = TYPES.matcher(plain);
		boolean hasHeader = header.find();
		boolean hasTypes = types.find();
		boolean hasClick = CLICK.matcher(plain).find();
		if (heldBlank != null) {
			Component blank = heldBlank;
			heldBlank = null;
			if (!hasHeader && !hasTypes && !hasClick) {
				tell(List.of(blank));
			}
		}
		if (hasHeader && hasClick) {
			flushPending();
			return compact(fromHeader(header, hasTypes ? types.group(1) : ""), message);
		}
		if (hasHeader && !hasTypes) {
			flushPending();
			pending = new Pending(fromHeader(header, ""), message, now());
			return null;
		}
		if (pending != null && now() - pending.at <= HOLD_MS) {
			if (hasTypes && !hasHeader && !hasClick) {
				pending.parsed = new Parsed(pending.parsed.count, pending.parsed.materials, types.group(1));
				pending.held.add(message);
				pending.at = now();
				return null;
			}
			if (hasClick) {
				Parsed parsed = pending.parsed;
				pending = null;
				return compact(parsed, message);
			}
		}
		flushPending();
		return message;
	}

	private static void flushPending() {
		if (pending != null) {
			List<Component> held = pending.held;
			pending = null;
			tell(held);
		}
	}

	/** Shows held lines as they came. */
	private static void tell(List<Component> lines) {
		reentry = true;
		try {
			lines.forEach(Chat::tell);
		} finally {
			reentry = false;
		}
	}

	private static Parsed fromHeader(Matcher header, String types) {
		return new Parsed(header.group(1), header.group(2).toLowerCase(Locale.ROOT).startsWith("material"), types);
	}

	private static Component compact(Parsed parsed, Component source) {
		lastCompactAt = now();
		stripTrailingBlanks();
		HoverEvent hover = find(source, Style::getHoverEvent);
		Style plain = Style.EMPTY.withClickEvent(find(source, Style::getClickEvent))
			.withHoverEvent(hover != null ? hover : new HoverEvent.ShowText(Component.literal("Click to pick up your stash")));
		Style bold = plain.withBold(true);
		int countColor = parsed.materials ? 0x55FFFF : 0xFFAA00;
		MutableComponent line = bit("Stash", bold, Theme.ACCENT);
		line.append(bit("  ·  ", plain, Theme.MUTED));
		line.append(bit(parsed.count, bold, countColor));
		line.append(bit(parsed.materials ? " materials" : " items", plain, Theme.TEXT));
		if (parsed.materials && !parsed.types.isBlank()) {
			line.append(bit("  ·  ", plain, Theme.MUTED));
			line.append(bit(parsed.types, plain, countColor));
			line.append(bit(" types", plain, Theme.MUTED));
		}
		line.append(bit("  [PICK UP]", bold, Theme.ACCENT));
		return line;
	}

	private static void stripTrailingBlanks() {
		Minecraft client = Minecraft.getInstance();
		if (client.gui == null) {
			return;
		}
		ChatComponentAccessor access = (ChatComponentAccessor) client.gui.hud.getChat();
		List<GuiMessage> all = access.stray$allMessages();
		boolean removed = false;
		while (!all.isEmpty() && plain(all.getFirst().content()).isEmpty()) {
			all.removeFirst();
			removed = true;
		}
		if (removed) {
			access.stray$refreshTrimmedMessages();
		}
	}

	private static boolean dropBlank() {
		long at = now();
		return pending != null && at - pending.at <= HOLD_MS || lastCompactAt != 0L && at - lastCompactAt <= BLANK_MS;
	}

	private static MutableComponent bit(String text, Style look, int color) {
		return Component.literal(text).withStyle(look.withColor(color & 0xFFFFFF));
	}

	/** The first click or hover event in a message, null when it has none. */
	private static <T> T find(Component node, Function<Style, T> event) {
		T own = event.apply(node.getStyle());
		if (own != null) {
			return own;
		}
		for (Component part : node.toFlatList()) {
			T nested = event.apply(part.getStyle());
			if (nested != null) {
				return nested;
			}
		}
		for (Component child : node.getSiblings()) {
			T nested = find(child, event);
			if (nested != null) {
				return nested;
			}
		}
		return null;
	}

	private static String plain(Component message) {
		String text = ChatFormatting.stripFormatting(message.getString());
		return text == null ? "" : text.replace('\n', ' ').trim();
	}

	private static long now() {
		return System.currentTimeMillis();
	}

	private record Parsed(String count, boolean materials, String types) {
	}

	private static final class Pending {
		private Parsed parsed;
		private final List<Component> held = new ArrayList<>();
		private long at;

		private Pending(Parsed parsed, Component first, long at) {
			this.parsed = parsed;
			this.held.add(first);
			this.at = at;
		}
	}
}
