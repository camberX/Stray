package dev.stray.client.hud;

import dev.stray.client.location.SkyblockLocation;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;

import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Your SkyBlock stats, read from the action bar as Hypixel sends it. The symbols are matched in
 * both forms: the plain ones and those of Hypixel's own texture pack. Formats from NoammAddons.
 */
public final class PlayerStats {
	// Each one takes the spaces after it along, so removing it leaves no gap.
	private static final Pattern HEALTH = Pattern.compile("([\\d,]+)/([\\d,]+)[❤\uE010](?:\\+[\\d,]+[▁-█]?)? *");
	private static final Pattern DEFENSE = Pattern.compile("([\\d,]+)[❈\uE008](?: Defense)? *");
	private static final Pattern MANA = Pattern.compile("([\\d,]+)/([\\d,]+)[✎\uE003](?: Mana)? *");
	private static final Pattern OVERFLOW = Pattern.compile("([\\d,]+)[ʬ\uE017] *");
	private static final Pattern VITALITY = Pattern.compile("([\\d.,]+)/([\\d.,]+)[♨\uE028](?: Vitality)? *");
	private static final Pattern STACKS = Pattern.compile("([\\d,]+)([ᝐ⁑҉Ѫ⚶]) *");
	private static final Pattern SKILL = Pattern.compile("\\+[\\d,.]+ \\w+ \\(([^)]+)\\) *");
	/** Without a new action bar for this long the numbers are old (another server, a cutscene). */
	private static final long FRESH_NANOS = 10_000_000_000L;

	public static int health;
	public static int maxHealth;
	public static int defense;
	public static int mana;
	public static int maxMana;
	public static int overflow;
	public static int vitality;
	/** 0 while the action bar shows no vitality. */
	public static int maxVitality;
	public static int stacks;
	public static String stackSymbol = "";
	/** "+12.5 Combat (1,234/5,000)", or empty. */
	public static String skill = "";
	/** How far that skill's level is, 0 to 1. */
	public static float skillPart;

	private static long seenAt;
	private static boolean seen;

	private PlayerStats() {
	}

	/** Whether the action bar showed your stats a moment ago. */
	public static boolean fresh() {
		return seen && SkyblockLocation.inSkyblock && System.nanoTime() - seenAt < FRESH_NANOS;
	}

	public static void reset() {
		seen = false;
	}

	public static int effectiveHealth() {
		return (int) (health * (1f + defense / 100f));
	}

	public static int speed() {
		var player = Minecraft.getInstance().player;
		return player == null ? 100 : Math.round(player.getAbilities().getWalkingSpeed() * 1000f);
	}

	/** What {@link #read} may take out of the action bar. */
	public record Hide(boolean health, boolean defense, boolean mana, boolean overflow, boolean vitality, boolean stacks, boolean skill) {
	}

	/**
	 * Reads the stats in an action bar message. Returns it without the ones in {@code hide}
	 * (null hides none), or the message itself when nothing was taken out.
	 */
	public static Component read(Component message, Hide hide) {
		if (message == null || !SkyblockLocation.inSkyblock) {
			return message;
		}
		StringBuilder plain = new StringBuilder();
		message.visit((style, text) -> {
			for (int i = 0; i < text.length(); i++) {
				if (text.charAt(i) == '§' && i + 1 < text.length()) {
					i++;
				} else {
					plain.append(text.charAt(i));
				}
			}
			return Optional.empty();
		}, Style.EMPTY);

		boolean[] drop = new boolean[plain.length()];
		Matcher m = HEALTH.matcher(plain);
		boolean stats = false;
		if (m.find()) {
			stats = true;
			health = number(m.group(1));
			maxHealth = number(m.group(2));
			mark(drop, m, hide != null && hide.health);
		}
		m = MANA.matcher(plain);
		if (m.find()) {
			stats = true;
			mana = number(m.group(1));
			maxMana = number(m.group(2));
			mark(drop, m, hide != null && hide.mana);
		}
		if (!stats) {
			// Something else ("Press Shift to dismount"): the stats stay as they were.
			return message;
		}
		seen = true;
		seenAt = System.nanoTime();
		m = DEFENSE.matcher(plain);
		if (m.find()) {
			// Left alone when missing: the mana cost of an ability takes its place for a moment.
			defense = number(m.group(1));
			mark(drop, m, hide != null && hide.defense);
		}
		m = OVERFLOW.matcher(plain);
		boolean found = m.find();
		overflow = found ? number(m.group(1)) : 0;
		mark(drop, m, found && hide != null && hide.overflow);
		m = VITALITY.matcher(plain);
		found = m.find();
		vitality = found ? number(m.group(1)) : 0;
		maxVitality = found ? number(m.group(2)) : 0;
		mark(drop, m, found && hide != null && hide.vitality);
		m = STACKS.matcher(plain);
		found = m.find();
		stacks = found ? number(m.group(1)) : 0;
		stackSymbol = found ? m.group(2) : "";
		mark(drop, m, found && hide != null && hide.stacks);
		m = SKILL.matcher(plain);
		found = m.find();
		skill = found ? m.group().trim() : "";
		skillPart = found ? part(m.group(1)) : 0f;
		mark(drop, m, found && hide != null && hide.skill);
		return without(message, plain, drop);
	}

	private static void mark(boolean[] drop, Matcher m, boolean on) {
		if (on) {
			java.util.Arrays.fill(drop, m.start(), m.end(), true);
		}
	}

	/** The message without the dropped characters, its colours and styles kept. */
	private static Component without(Component message, CharSequence plain, boolean[] drop) {
		boolean any = false;
		for (boolean one : drop) {
			any |= one;
		}
		if (!any) {
			return message;
		}
		// Spaces left over at either end would push the rest off centre.
		for (int i = 0; i < drop.length && (drop[i] || plain.charAt(i) == ' '); i++) {
			drop[i] = true;
		}
		for (int i = drop.length - 1; i >= 0 && (drop[i] || plain.charAt(i) == ' '); i--) {
			drop[i] = true;
		}
		MutableComponent out = Component.empty();
		int[] at = {0};
		message.visit((style, text) -> {
			StringBuilder kept = new StringBuilder();
			for (int i = 0; i < text.length(); i++) {
				char c = text.charAt(i);
				if (c == '§' && i + 1 < text.length()) {
					kept.append(c).append(text.charAt(++i));
				} else if (!drop[at[0]++]) {
					kept.append(c);
				}
			}
			out.append(Component.literal(kept.toString()).setStyle(style));
			return Optional.empty();
		}, Style.EMPTY);
		return out;
	}

	/** "1,234/5,000" or "45.2%" as 0 to 1; a maxed skill's lone number counts as full. */
	private static float part(String progress) {
		int slash = progress.indexOf('/');
		if (slash > 0) {
			double need = decimal(progress.substring(slash + 1));
			return need <= 0 ? 1f : (float) Math.min(1.0, decimal(progress.substring(0, slash)) / need);
		}
		return progress.endsWith("%") ? (float) Math.min(1.0, decimal(progress) / 100.0) : 1f;
	}

	private static int number(String text) {
		return (int) Math.min(Integer.MAX_VALUE, decimal(text));
	}

	private static double decimal(String text) {
		String digits = text.replaceAll("[^\\d.]", "");
		double scale = switch (text.isEmpty() ? ' ' : Character.toLowerCase(text.charAt(text.length() - 1))) {
			case 'k' -> 1_000.0;
			case 'm' -> 1_000_000.0;
			case 'b' -> 1_000_000_000.0;
			default -> 1.0;
		};
		try {
			return Double.parseDouble(digits) * scale;
		} catch (NumberFormatException e) {
			return 0.0;
		}
	}
}
