package dev.stray.client.ui;

import dev.stray.client.config.StrayConfig;
import dev.stray.client.render.HudChrome;
import net.minecraft.client.Minecraft;

import dev.stray.Stray;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.Identifier;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.List;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

public final class MenuFont {
	/** Glyph atlases of Stray's TTF fonts, sampled smoothly (see GlyphRenderStateMixin). */
	public static final Atlases SMOOTH_ATLASES = new Atlases();

	/**
	 * Checked for every glyph drawn, and there can be hundreds of atlases (one or more per font and
	 * size): a lock-free snapshot, looked up by identity hash. Atlases are still held weakly.
	 */
	public static final class Atlases {
		/** Open addressing: a power of two, at most half full; an empty slot ends a search. */
		private volatile WeakReference<Object>[] slots = table(2);

		@SuppressWarnings("unchecked")
		private static WeakReference<Object>[] table(int size) {
			return new WeakReference[size];
		}

		private static int start(Object atlas, int mask) {
			int hash = System.identityHashCode(atlas);
			return (hash ^ hash >>> 15) & mask;
		}

		public synchronized void add(Object atlas) {
			if (atlas == null || contains(atlas)) {
				return;
			}
			List<Object> held = new ArrayList<>();
			held.add(atlas);
			for (WeakReference<Object> ref : slots) {
				Object known = ref == null ? null : ref.get();
				if (known != null) {
					held.add(known);
				}
			}
			WeakReference<Object>[] next = table(Integer.highestOneBit(held.size()) * 4);
			for (Object known : held) {
				int i = start(known, next.length - 1);
				while (next[i] != null) {
					i = i + 1 & next.length - 1;
				}
				next[i] = new WeakReference<>(known);
			}
			slots = next;
		}

		public boolean contains(Object atlas) {
			if (atlas == null) {
				return false;
			}
			WeakReference<Object>[] table = slots;
			int mask = table.length - 1;
			for (int i = start(atlas, mask); table[i] != null; i = i + 1 & mask) {
				if (table[i].get() == atlas) {
					return true;
				}
			}
			return false;
		}
	}
	public static final Identifier TITLE_ID = Stray.id("nl_title");

	private static final Style BODY = style("nl");
	public static final Style ICON = style("nl_icon");
	public static final Style VANILLA = Style.EMPTY.withFont(FontDescription.DEFAULT);

	/**
	 * The same font rasterized at 1x to 6x. Minecraft samples glyphs without
	 * smoothing, so a glyph is only crisp when its texels match screen pixels:
	 * pick the copy for the current GUI scale.
	 */
	private static final Style[][] HYPR_SCALED = new Style[20][6];
	/** Every scaled copy (and the base icon font) mapped to its family, for {@link #crisp}. */
	private static final Map<FontDescription, Integer> FAMILY = new HashMap<>();
	/** "inter" in {@link #HYPR_SCALED}, only ever drawn through {@link #inter}. */
	private static final int INTER = 19;

	static {
		String[] names = {null, null, null, "nl_icon", "shadow", "shadow_small", "shadow_title", null, null, null,
			null, null, null, null, null, null, "shadow_bold", null, null, "inter"};
		// The nulls are removed looks' families; the slots stay so the numbers after them do.
		for (int f = 0; f < names.length; f++) {
			if (names[f] == null) {
				continue;
			}
			for (int s = 0; s < 6; s++) {
				HYPR_SCALED[f][s] = style(names[f] + "_" + (s + 1));
				FAMILY.put(HYPR_SCALED[f][s].getFont(), f);
			}
			if (f != INTER) {
				FAMILY.put(style(names[f]).getFont(), f);
			}
		}
	}

	private static Style style(String name) {
		return Style.EMPTY.withFont(new FontDescription.Resource(Stray.id(name)));
	}

	/**
	 * Swaps a TTF label to the copy rasterized for where it actually lands:
	 * GUI scale times whatever the pose scales it by (HUD element scale, title
	 * scale). Text drawn at 70% then still maps glyph texels 1:1 to pixels.
	 */
	public static Component crisp(Component value, float poseScale) {
		if (value == null) {
			return null;
		}
		Integer family = FAMILY.get(value.getStyle().getFont());
		if (family == null) {
			return value;
		}
		Minecraft client = Minecraft.getInstance();
		double gui = client == null || client.getWindow() == null ? 2.0 : client.getWindow().getGuiScale();
		// Never a smaller copy than needed: shrinking a sharper glyph (now smoothly sampled) beats
		// blowing up a blurrier one.
		int step = (int) Math.ceil(gui * poseScale - 0.05);
		Style target = HYPR_SCALED[family][Math.clamp(step, 1, 6) - 1];
		FontDescription font = target.getFont();
		return font.equals(value.getStyle().getFont()) ? value : value.copy().withStyle(style -> style.withFont(font));
	}

	/** True for one plain, uncoloured run of one of Stray's TTF fonts (Google Sans Flex, the icons). */
	public static boolean ttfPlain(Component value) {
		return value != null && value.getSiblings().isEmpty() && value.getStyle().getColor() == null
			&& FAMILY.containsKey(value.getStyle().getFont());
	}

	public static final String[] HUD_FONTS = {"Stray", "Minecraft"};
	/** Minecraft's own letters at the sizes of Stray's body, small and title text. */
	private static final Style[] MC = {style("mc"), style("mc_small"), style("mc_title")};
	private static int hudFontVersion;

	private static boolean minecraftHud() {
		return HudChrome.hudText() && StrayConfig.get().hudFont == 1;
	}

	/** Goes up when the HUD font changes: text cut or measured before is out of date then. */
	public static int hudFontVersion() {
		return hudFontVersion;
	}

	public static void hudFontChanged() {
		hudFontVersion++;
	}

	/** Font of HUD text at the game's own text size (player HUD, map, splits, timers). */
	public static FontDescription hudFont() {
		return StrayConfig.get().hudFont == 1 ? FontDescription.DEFAULT : hyprStyle(TITLE_FAMILY).getFont();
	}

	/** HUD text at the game's own text size, in the font picked for the HUD. */
	public static Component hudText(Component value) {
		FontDescription font = hudFont();
		return inFont(Component.empty().withStyle(style -> style.withFont(font)), value, font);
	}

	private static Component inFont(MutableComponent out, Component value, FontDescription font) {
		value.visit((style, part) -> {
			out.append(Component.literal(part).withStyle(style.withFont(font)));
			return Optional.empty();
		}, Style.EMPTY);
		return out;
	}

	public static Component hudText(String value) {
		return Component.literal(value == null ? "" : value).withStyle(style -> style.withFont(hudFont()));
	}

	public static Style hyprStyle(int family) {
		if (minecraftHud() && family != 3) {
			return MC[family == SMALL_FAMILY ? 1 : family == TITLE_FAMILY ? 2 : 0];
		}
		Minecraft client = Minecraft.getInstance();
		int scale = client == null || client.getWindow() == null ? 2 : (int) Math.round(client.getWindow().getGuiScale());
		return HYPR_SCALED[family][Math.clamp(scale, 1, 6) - 1];
	}

	/** Stray's text font, Google Sans Flex, at its three sizes. */
	private static final int BODY_FAMILY = 4;
	private static final int SMALL_FAMILY = 5;
	private static final int TITLE_FAMILY = 6;

	/** The real bold face for a body family, or -1 when it has none. */
	private static int boldOf(int family) {
		return family == 4 ? 16 : -1;
	}

	/**
	 * Bold runs of a theme's body font moved to that font's real bold face. Vanilla fakes bold by
	 * drawing the text again a unit to the side, which suits the pixel font but doubles the strokes
	 * of a smooth one (hollow-looking titles on the scoreboard). {@code §l} codes in the text count.
	 */
	public static Component realBold(Component value) {
		if (value == null) {
			return null;
		}
		MutableComponent out = Component.empty();
		boolean[] changed = {false};
		value.visit((style, part) -> {
			Style st = style;
			StringBuilder buf = new StringBuilder();
			for (int i = 0; i < part.length(); i++) {
				char c = part.charAt(i);
				if (c == '§' && i + 1 < part.length()) {
					ChatFormatting fmt = ChatFormatting.getByCode(Character.toLowerCase(part.charAt(i + 1)));
					if (fmt != null) {
						boldRun(out, buf, st, changed);
						st = fmt == ChatFormatting.RESET ? Style.EMPTY.withFont(style.getFont()) : st.applyFormat(fmt);
						i++;
						continue;
					}
				}
				buf.append(c);
			}
			boldRun(out, buf, st, changed);
			return Optional.empty();
		}, Style.EMPTY);
		return changed[0] ? out : value;
	}

	private static void boldRun(MutableComponent out, StringBuilder buf, Style style, boolean[] changed) {
		if (buf.isEmpty()) {
			return;
		}
		Style st = style;
		Integer family = st.isBold() ? FAMILY.get(st.getFont()) : null;
		int bold = family == null ? -1 : boldOf(family);
		if (bold >= 0) {
			st = st.withBold(false).withFont(hyprStyle(bold).getFont());
			changed[0] = true;
		}
		out.append(Component.literal(buf.toString()).withStyle(st));
		buf.setLength(0);
	}

	/** The look's body text style (what HUD text and vanilla button labels use). */
	public static Style bodyLook() {
		return hyprStyle(BODY_FAMILY);
	}

	/**
	 * HUD overlays drawn in the game's own font (titles, timers) take the look's font in Modern
	 * and Skeet; Minecraft keeps them as they are.
	 */
	public static Component look(Component value) {
		return value == null ? null : realBold(inFont(Component.empty(), value, bodyLook().getFont()));
	}

	/** While set, body text (shared setting rows included) is drawn in Inter. */
	public static boolean interBody;

	public static Component shadow(String value) {
		return text(value, interBody ? INTER : BODY_FAMILY);
	}

	/** Text in Inter (inter_1 ... inter_6, picked for the real scale like the other TTF fonts). */
	public static Component inter(String value) {
		return text(value, INTER);
	}

	public static Component shadowSmall(String value) {
		return text(value, SMALL_FAMILY);
	}

	public static Component shadowTitle(String value) {
		return text(value, TITLE_FAMILY);
	}

	private static Component text(String value, int family) {
		return Component.literal(value == null ? "" : value).withStyle(hyprStyle(family));
	}

	/** Text in the game's own font (Minecraft look): no font of Stray's on it or any part of it. */
	public static boolean isVanilla(Component value) {
		if (value == null || !FontDescription.DEFAULT.equals(value.getStyle().getFont())) {
			return false;
		}
		for (Component part : value.getSiblings()) {
			if (!isVanilla(part)) {
				return false;
			}
		}
		return true;
	}

	/**
	 * The Panels menu's FreeType family for one plain run of Shadow's text (body, small, title,
	 * bold), or -1: drawn by {@link UidText} so it lands 1:1 on screen pixels at any menu scale.
	 */
	public static int panelFamily(Component value) {
		if (value == null || !value.getSiblings().isEmpty()) {
			return -1;
		}
		Integer family = FAMILY.get(value.getStyle().getFont());
		if (family == null) {
			return -1;
		}
		int out = switch (family) {
			case BODY_FAMILY -> value.getStyle().isBold() ? 33 : 30;
			case SMALL_FAMILY -> 31;
			case TITLE_FAMILY -> 32;
			case 16 -> 33;
			default -> -1;
		};
		String text = value.getString();
		return out > 0 && text.indexOf('\u00A7') < 0 && UidText.covers(out, text) ? out : -1;
	}

	public static final String CUBE = "\uE1BD";
	public static final String CHECK = "\uE5CA";
	public static final String CROSS = "\uE5CD";
	public static final String SETTINGS = "\uE8B8";
	public static final String BELL = "\uE7F4";
	public static final String SEARCH = "\uE8B6";
	public static final String CHEVRON = "\uE5CF";
	public static final String PERSON = "\uE7FD";
	public static final String BAG = "\uE8CC";
	public static final String HUD = "\uE871";
	public static final String DISPLAY = "\uE66B";
	public static final String FLASH = "\uE3E7";
	public static final String SWORD = "\uF889";
	public static final String BARS = "\uE947";
	public static final String DIAMOND = "\uEAD5";
	public static final String AGRICULTURE = "\uEA79";
	public static final String HANGER = "\uEF4F";
	public static final String SPEED = "\uE9E1";
	public static final String CATEGORY = "\uE574";
	public static final String PALETTE = "\uE40A";
	public static final String CAT = "\uE0C0";
	public static final String PHISHING = "\uEAD7";

	private static final int LABEL_CACHE = 128;
	private static final String[] LABEL_TEXT = new String[LABEL_CACHE];
	private static final Component[] LABEL_COMPONENT = new Component[LABEL_CACHE];

	private MenuFont() {
	}

	public static Component body(String value) {
		return vanilla(value);
	}

	public static Component brand(String value) {
		return Component.literal(value).withStyle(BODY);
	}

	public static Component vanilla(String value) {
		if (value == null || value.isEmpty()) {
			return Component.empty().withStyle(VANILLA);
		}
		int slot = value.length() > 48 ? -1 : value.hashCode() & (LABEL_CACHE - 1);
		if (slot >= 0 && value.equals(LABEL_TEXT[slot])) {
			return LABEL_COMPONENT[slot];
		}
		Component made = ascii(value)
			? Component.literal(value).withStyle(VANILLA)
			: applyLegacy(value, VANILLA);
		if (slot >= 0) {
			LABEL_TEXT[slot] = value;
			LABEL_COMPONENT[slot] = made;
		}
		return made;
	}

	public static Component vanilla(Component value) {
		return vanilla(value, false);
	}

	/** {@link #vanilla(Component)}, but parts in a font of their own keep it: icons other mods put in names. */
	public static Component vanillaName(Component value) {
		return vanilla(value, true);
	}

	public static Component applyBody(Component value) {
		return vanilla(value);
	}

	public static Component icon(String glyph) {
		return Component.literal(glyph).withStyle(ICON);
	}

	private static boolean ascii(String value) {
		for (int i = 0; i < value.length(); i++) {
			char c = value.charAt(i);
			if (c == '§' || c > 0x7F) {
				return false;
			}
		}
		return true;
	}

	private static Component vanilla(Component value, boolean keepFonts) {
		MutableComponent out = Component.empty();
		if (value == null) {
			return out;
		}
		value.visit((style, string) -> {
			if (string != null && !string.isEmpty()) {
				out.append(keepFonts && !FontDescription.DEFAULT.equals(style.getFont())
					? Component.literal(string).withStyle(style)
					: applyLegacy(string, style.withFont(FontDescription.DEFAULT)));
			}
			return Optional.empty();
		}, Style.EMPTY);
		return out;
	}

	/**
	 * Hypixel nametags are often one literal with {@code §8[level] §bname §7♲}.
	 * Component drawing does not parse those codes, and {@link #splitUnicode}
	 * used to peel {@code §} (U+00A7) onto its own run so {@code 8}, {@code b},
	 * and {@code 7} drew as letters.
	 */
	private static Component applyLegacy(String value, Style base) {
		if (value.indexOf('§') < 0) {
			return splitUnicode(value, base);
		}
		MutableComponent root = Component.empty();
		Style style = base;
		StringBuilder buf = new StringBuilder();
		int i = 0;
		while (i < value.length()) {
			char c = value.charAt(i);
			if (c == '§' && i + 1 < value.length()) {
				char next = value.charAt(i + 1);
				if (next == '§') {
					buf.append('§');
					i += 2;
					continue;
				}
				ChatFormatting fmt = ChatFormatting.getByCode(Character.toLowerCase(next));
				if (fmt != null) {
					flushLegacy(root, buf, style);
					style = fmt == ChatFormatting.RESET
						? Style.EMPTY.withFont(base.getFont())
						: style.applyFormat(fmt);
					i += 2;
					continue;
				}
			}
			buf.append(c);
			i++;
		}
		flushLegacy(root, buf, style);
		return root;
	}

	private static void flushLegacy(MutableComponent root, StringBuilder buf, Style style) {
		if (buf.isEmpty()) {
			return;
		}
		root.append(splitUnicode(buf.toString(), style));
		buf.setLength(0);
	}

	/** {@code value} (not empty) with every run of ASCII and of other characters as a piece of its own. */
	private static Component splitUnicode(String value, Style custom) {
		MutableComponent out = null;
		int i = 0;
		while (i < value.length()) {
			boolean unicode = unicodeGlyph(value.codePointAt(i));
			int start = i;
			i += Character.charCount(value.codePointAt(start));
			while (i < value.length() && unicodeGlyph(value.codePointAt(i)) == unicode) {
				i += Character.charCount(value.codePointAt(i));
			}
			MutableComponent piece = Component.literal(value.substring(start, i)).withStyle(custom);
			out = out == null ? piece : out.append(piece);
		}
		return out;
	}

	/** Section sign is a format prefix, not a glyph. */
	private static boolean unicodeGlyph(int cp) {
		return cp > 0x7F && cp != 0xA7;
	}
}
