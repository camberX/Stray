package dev.stray.client.visual;

import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Players with the cat ears cosmetic; keyed by UUID. Granted from the shop desk, styled by the player in Cosmetics. */
public final class ShopEars {
	public enum Style {
		CAT, FLUFFY, FLOPPY;

		static Style parse(String raw) {
			if (raw == null || raw.isBlank()) {
				return null;
			}
			try {
				return Style.valueOf(raw.trim().toUpperCase(Locale.ROOT));
			} catch (IllegalArgumentException ignored) {
				return null;
			}
		}
	}

	/** The fur takes the color of the player's hair. */
	public static final int HAIR = -1;
	public static final int INNER = 0xFF9FB6;

	/** Colors are RGB; fur can be {@link #HAIR}. */
	public record Ears(Style style, int fur, int inner) {
	}

	private static final Map<UUID, Ears> EARS = new ConcurrentHashMap<>();

	private ShopEars() {
	}

	/** A blank or unknown style takes the ears off; a blank fur color matches the hair. */
	public static void set(UUID uuid, String style, String fur, String inner) {
		if (uuid == null) {
			return;
		}
		Style parsed = Style.parse(style);
		if (parsed == null) {
			EARS.remove(uuid);
		} else {
			EARS.put(uuid, new Ears(parsed, rgb(fur, HAIR), rgb(inner, INNER)));
		}
	}

	public static Ears get(UUID uuid) {
		return uuid == null ? null : EARS.get(uuid);
	}

	private static int rgb(String hex, int fallback) {
		return hex != null && hex.matches("(?i)#?[0-9a-f]{6}") ? Integer.parseInt(hex.replace("#", ""), 16) : fallback;
	}
}
