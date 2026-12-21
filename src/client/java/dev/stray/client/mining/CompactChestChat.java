package dev.stray.client.mining;

import dev.stray.client.config.StrayConfig;
import dev.stray.client.util.Text;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Compact treasure chest messages in the mining islands: the boxed "CHEST LOCKPICKED" /
 * "LOOT CHEST COLLECTED" block (a line of 64 ▬ above and below, rewards indented by four
 * spaces) becomes one line, "Chest Lockpicked! +97 Gemstone Powder", with every reward in its
 * hover. Any other boxed message is put back as it was.
 */
public final class CompactChestChat {
	private static final Pattern WRAPPER = Pattern.compile("^▬{64}$");
	private static final Pattern POWDER = Pattern.compile("^(Gemstone|Mithril|Glacite) Powder(?: x([\\d,]+))?$");
	/** Loot that doesn't count against "Hide junk chests". Gemstone lines start with the gem's symbol ("❤ Rough Ruby Gemstone"). */
	private static final Pattern JUNK = Pattern.compile("^(?:[^A-Za-z0-9\\s]+ )?(?:(?:Rough|Flawed) [A-Za-z]+ Gemstone|Oil Barrel|Treasurite|Wishing Compass|Ascension Rope|Sludge Juice|Yoggie|(?:[A-Za-z]+ )?Goblin Egg|(?:Gold|Diamond) Essence)(?: x[\\d,]+)?$");
	/** Give up on a block that never closes and show it as it came. */
	private static final long TIMEOUT_MS = 2000;

	private static final List<Component> BUFFER = new ArrayList<>();
	private static boolean open;
	private static long openedAt;

	private CompactChestChat() {
	}

	/** False hides the line (it's held, then shown compact or as it was). */
	public static boolean allowChat(Component message, boolean overlay) {
		if (overlay || message == null || !StrayConfig.get().compactChestChat || !MiningTracker.inMiningIsland()) {
			if (open) {
				flushOriginal();
			}
			return true;
		}
		String plain = Text.strip(message.getString()).trim();
		if (WRAPPER.matcher(plain).matches()) {
			BUFFER.add(message);
			if (!open) {
				open = true;
				openedAt = System.currentTimeMillis();
			} else {
				open = false;
				flush();
			}
			return false;
		}
		if (!open) {
			return true;
		}
		BUFFER.add(message);
		if (BUFFER.size() > 24) {
			flushOriginal();
		}
		return false;
	}

	/** A block that never closed (another message cut in, or Hypixel changed it): show it as it came. */
	public static void tick() {
		if (open && System.currentTimeMillis() - openedAt > TIMEOUT_MS) {
			flushOriginal();
		}
	}

	private static void flush() {
		String title = "";
		List<Component> rewards = new ArrayList<>();
		for (Component line : BUFFER) {
			String raw = Text.strip(line.getString());
			String plain = raw.trim();
			if (plain.isEmpty() || WRAPPER.matcher(plain).matches() || plain.equalsIgnoreCase("REWARDS")) {
				continue;
			}
			if (raw.startsWith("    ")) {
				rewards.add(line);
			} else if (title.isEmpty()) {
				title = plain;
			}
		}
		String headline = switch (title.toUpperCase(Locale.ROOT)) {
			case "CHEST LOCKPICKED" -> "§6Chest Lockpicked!";
			case "LOOT CHEST COLLECTED" -> "§5Loot Chest Collected!";
			default -> null;
		};
		if (headline == null || rewards.isEmpty()) {
			flushOriginal();
			return;
		}
		// The powder is the headline reward; without any, the first reward.
		String gain = null;
		int powder = 0;
		boolean junkOnly = true;
		for (Component reward : rewards) {
			String text = Text.strip(reward.getString()).trim();
			Matcher pm = POWDER.matcher(text);
			if (pm.matches()) {
				powder += pm.group(2) == null ? 1 : Integer.parseInt(pm.group(2).replace(",", ""));
			} else if (!JUNK.matcher(text).matches()) {
				junkOnly = false;
			}
		}
		StrayConfig config = StrayConfig.get();
		if (config.compactChestHideJunk && junkOnly && powder < config.compactChestMinPowder) {
			BUFFER.clear();
			return;
		}
		for (Component reward : rewards) {
			Matcher m = POWDER.matcher(Text.strip(reward.getString()).trim());
			if (m.matches()) {
				String color = switch (m.group(1)) {
					case "Gemstone" -> "§d";
					case "Mithril" -> "§2";
					default -> "§b";
				};
				gain = color + "+" + (m.group(2) == null ? "1" : m.group(2)) + " " + m.group(1) + " Powder";
				break;
			}
		}
		MutableComponent hover = Component.literal(headline.replace("!", "")).append(Component.literal("\n"));
		for (Component reward : rewards) {
			hover.append(Component.literal("\n")).append(trimmed(reward));
		}
		MutableComponent line = Component.literal(headline + " ");
		if (gain != null) {
			line.append(Component.literal(gain));
		} else {
			line.append(trimmed(rewards.get(0)));
		}
		int others = rewards.size() - 1;
		if (others > 0) {
			line.append(Component.literal(" §8(+" + others + " more)"));
		}
		Component shown = line.withStyle(Style.EMPTY.withHoverEvent(new HoverEvent.ShowText(hover)));
		BUFFER.clear();
		add(shown);
	}

	/** A reward line without the four-space indent. */
	private static Component trimmed(Component reward) {
		MutableComponent out = Component.empty();
		boolean[] leading = {true};
		reward.visit((style, part) -> {
			String text = leading[0] ? part.stripLeading() : part;
			if (!text.isEmpty()) {
				leading[0] = false;
				out.append(Component.literal(text).withStyle(style));
			}
			return java.util.Optional.empty();
		}, Style.EMPTY);
		return out;
	}

	private static void flushOriginal() {
		open = false;
		List<Component> lines = new ArrayList<>(BUFFER);
		BUFFER.clear();
		for (Component line : lines) {
			add(line);
		}
	}

	private static void add(Component line) {
		Minecraft client = Minecraft.getInstance();
		if (client.gui != null) {
			client.gui.hud.getChat().addClientSystemMessage(line);
		}
	}
}
