package dev.stray.client.chat;

import dev.stray.client.config.StrayConfig;
import dev.stray.client.mixin.ChatComponentAccessor;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.multiplayer.chat.GuiMessage;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.Style;

import java.text.DecimalFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Message stacking, behaving like Patcher's Compact Chat on 1.8.9 (rewritten for 26.x, not
 * copied): when a message equal to a recent one arrives, the old copy is taken out of chat and
 * the new one gets a grey " (2)", " (3)"... counter. Equal means the same text (a leading
 * timestamp ignored) with the same colours, formatting, hover and click. Blank lines and divider
 * lines (-----, =====, ▬▬▬▬▬) are never stacked, and a divider sent within 2 ticks of a removed
 * copy goes with it. Stacking stops once a message hasn't repeated for the stack time; with
 * "Only consecutive" only a repeat of the newest message stacks.
 */
public final class ChatStacker {
	private static final String TIMESTAMP = "^(?:\\[\\d\\d:\\d\\d(:\\d\\d)?(?: AM| PM|)]|<\\d\\d:\\d\\d>) ";
	/** Patcher searched the newest 100 messages. */
	private static final int SEARCH = 100;
	private static final DecimalFormat COUNT = new DecimalFormat("#,###");

	private static final Map<Integer, Entry> ENTRIES = new HashMap<>();
	private static final Map<Integer, Set<GuiMessage>> MESSAGES = new HashMap<>();
	private static int currentHash = -1;
	private static boolean tracking;
	private static int ticks;

	private ChatStacker() {
	}

	/**
	 * Before a message is added: returns the message to show, with a counter when an older copy
	 * was taken out of chat.
	 */
	public static Component beforeAdd(ChatComponent chat, Component message) {
		tracking = false;
		StrayConfig config = StrayConfig.get();
		if (!config.chatStack || message == null) {
			return message;
		}
		String clean = clean(message.getString()).trim();
		if (clean.isEmpty() || isDivider(clean)) {
			return message;
		}
		currentHash = hash(message);
		tracking = true;
		long now = System.currentTimeMillis();
		Entry entry = ENTRIES.get(currentHash);
		if (entry == null || now - entry.lastSeen > stackMillis(config)) {
			ENTRIES.put(currentHash, new Entry(1, now));
			return message;
		}
		if (!delete(chat, currentHash, config.chatStackConsecutive)) {
			ENTRIES.put(currentHash, new Entry(1, now));
			return message;
		}
		entry.count++;
		entry.lastSeen = now;
		return message.copy().append(Component.literal(" (" + COUNT.format(entry.count) + ")").withStyle(ChatFormatting.GRAY));
	}

	/** After the message is added: remembers its chat entry so the next copy can remove it. */
	public static void afterAdd(ChatComponent chat) {
		if (tracking && currentHash != -1) {
			List<GuiMessage> all = ((ChatComponentAccessor) chat).stray$allMessages();
			if (!all.isEmpty()) {
				MESSAGES.computeIfAbsent(currentHash, key -> Collections.newSetFromMap(new IdentityHashMap<>())).add(all.get(0));
			}
		}
		tracking = false;
		currentHash = -1;
	}

	/** Every 12000 ticks, forgets messages that are past the stack time, as Patcher did. */
	public static void tick(Minecraft client) {
		if (ticks++ < 12000) {
			return;
		}
		ticks = 0;
		long now = System.currentTimeMillis();
		long limit = stackMillis(StrayConfig.get());
		ENTRIES.entrySet().removeIf(entry -> {
			if (now - entry.getValue().lastSeen > limit) {
				MESSAGES.remove(entry.getKey());
				return true;
			}
			return false;
		});
	}

	public static void onWorldChange() {
		ticks = 0;
	}

	private static long stackMillis(StrayConfig config) {
		return Math.max(1, Math.min(120, config.chatStackSeconds)) * 1000L;
	}

	private static boolean delete(ChatComponent chat, int hash, boolean consecutive) {
		Set<GuiMessage> toRemove = MESSAGES.remove(hash);
		if (toRemove == null || toRemove.isEmpty()) {
			return false;
		}
		ChatComponentAccessor access = (ChatComponentAccessor) chat;
		List<GuiMessage> all = access.stray$allMessages();
		boolean removed = false;
		for (int index = 0; index < all.size() && index < SEARCH; index++) {
			GuiMessage message = all.get(index);
			if (toRemove.contains(message)) {
				removed = true;
				all.remove(index);
				index--;
				if (index < 0 || index >= all.size()) {
					continue;
				}
				index = removeDividers(all, index, message);
			} else if (consecutive) {
				break;
			}
		}
		if (removed) {
			access.stray$refreshTrimmedMessages();
		}
		return removed;
	}

	/** Removes a divider line right next to a removed message when it came within 2 ticks of it. */
	private static int removeDividers(List<GuiMessage> all, int index, GuiMessage removed) {
		GuiMessage before = all.get(index);
		if (isDivider(clean(before.content().getString())) && Math.abs(removed.addedTime() - before.addedTime()) <= 2) {
			all.remove(index);
		}
		if (index >= all.size()) {
			return index;
		}
		GuiMessage after = all.get(index);
		if (isDivider(clean(after.content().getString())) && Math.abs(removed.addedTime() - after.addedTime()) <= 2) {
			all.remove(index);
		}
		return index - 1;
	}

	private static int hash(Component component) {
		List<Integer> siblings = new ArrayList<>();
		for (Component sibling : component.getSiblings()) {
			siblings.add(hash(sibling));
		}
		String text = component.getString().replaceAll(TIMESTAMP, "").trim();
		return Objects.hash(text, siblings, styleHash(component.getStyle()));
	}

	private static int styleHash(Style style) {
		HoverEvent hover = style.getHoverEvent();
		HoverEvent.Action action = null;
		int hoverHash = 0;
		if (hover != null) {
			action = hover.action();
			hoverHash = hover instanceof HoverEvent.ShowText text ? hash(text.value()) : hover.hashCode();
		}
		return Objects.hash(style.getColor(), style.isBold(), style.isItalic(), style.isUnderlined(),
			style.isStrikethrough(), style.isObfuscated(), action, hoverHash, style.getClickEvent(), style.getInsertion());
	}

	private static boolean isDivider(String clean) {
		clean = clean.replaceAll(TIMESTAMP, "").trim();
		if (clean.length() < 5) {
			return false;
		}
		for (int i = 0; i < clean.length(); i++) {
			char c = clean.charAt(i);
			if (c != '-' && c != '=' && c != '\u25AC') {
				return false;
			}
		}
		return true;
	}

	private static String clean(String text) {
		return text.replaceAll("(?i)\u00A7.", "");
	}

	private static final class Entry {
		int count;
		long lastSeen;

		Entry(int count, long lastSeen) {
			this.count = count;
			this.lastSeen = lastSeen;
		}
	}
}
