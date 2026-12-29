package dev.stray.client.ui;

import net.minecraft.util.Mth;

import dev.stray.Stray;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.Identifier;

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
		private volatile java.lang.ref.WeakReference<Object>[] slots = table(2);

		@SuppressWarnings("unchecked")
		private static java.lang.ref.WeakReference<Object>[] table(int size) {
			return new java.lang.ref.WeakReference[size];
		}

		private static int start(Object atlas, int mask) {
			int hash = System.identityHashCode(atlas);
			return (hash ^ hash >>> 15) & mask;
		}

		public synchronized void add(Object atlas) {
			if (atlas == null || contains(atlas)) {
				return;
			}
			java.util.List<Object> held = new java.util.ArrayList<>();
			held.add(atlas);
			for (java.lang.ref.WeakReference<Object> ref : slots) {
				Object known = ref == null ? null : ref.get();
				if (known != null) {
					held.add(known);
				}
			}
			java.lang.ref.WeakReference<Object>[] next = table(Integer.highestOneBit(held.size()) * 4);
			for (Object known : held) {
				int i = start(known, next.length - 1);
				while (next[i] != null) {
					i = i + 1 & next.length - 1;
				}
				next[i] = new java.lang.ref.WeakReference<>(known);
			}
			slots = next;
		}

		public boolean contains(Object atlas) {
			if (atlas == null) {
				return false;
			}
			java.lang.ref.WeakReference<Object>[] table = slots;
			int mask = table.length - 1;
			for (int i = start(atlas, mask); table[i] != null; i = i + 1 & mask) {
				if (table[i].get() == atlas) {
					return true;
				}
			}
			return false;
		}
	}
	public static final Identifier BODY_ID = Stray.id("nl");
	public static final Identifier SMALL_ID = Stray.id("nl_small");
	public static final Identifier TITLE_ID = Stray.id("nl_title");
	public static final Identifier ICON_ID = Stray.id("nl_icon");
	public static final Identifier UI_ID = Stray.id("ui");
	public static final Identifier UI_SMALL_ID = Stray.id("ui_small");
	public static final Identifier UI_TITLE_ID = Stray.id("ui_title");

	public static final Style BODY = Style.EMPTY.withFont(new FontDescription.Resource(BODY_ID));
	public static final Style SMALL = Style.EMPTY.withFont(new FontDescription.Resource(SMALL_ID));
	public static final Style TITLE = Style.EMPTY.withFont(new FontDescription.Resource(TITLE_ID));
	public static final Style ICON = Style.EMPTY.withFont(new FontDescription.Resource(ICON_ID));
	public static final Style VANILLA = Style.EMPTY.withFont(FontDescription.DEFAULT);

	/**
	 * The same font rasterized at 1x to 6x. Minecraft samples glyphs without
	 * smoothing, so a glyph is only crisp when its texels match screen pixels:
	 * pick the copy for the current GUI scale.
	 */
	private static final Style[][] HYPR_SCALED = new Style[20][6];
	/** uid?'s fonts rasterized at 100 % to 300 % in quarters (uid_d100 ... uid_d300). */
	private static final Style[][] UID_EXACT = new Style[2][9];
	/** Every scaled copy (and the base icon font) mapped to its family, for {@link #crisp}. */
	private static final java.util.Map<FontDescription, Integer> FAMILY = new java.util.HashMap<>();

	static {
		String[] names = {"hypr", "hypr_small", "hypr_title", "nl_icon", "shadow", "shadow_small", "shadow_title", "uid", "uid_bold", "uid_small",
			null, null, null, "uidh", "uidh_small", "uidh_title", "shadow_bold", null, "uidh_bold", "inter"};
		// The nulls are Expressive's old families (removed); the slots stay so the numbers after them do.
		for (int f = 0; f < names.length; f++) {
			if (names[f] == null) {
				continue;
			}
			for (int s = 0; s < 6; s++) {
				FontDescription desc = new FontDescription.Resource(Stray.id(names[f] + "_" + (s + 1)));
				HYPR_SCALED[f][s] = Style.EMPTY.withFont(desc);
				FAMILY.put(desc, f);
			}
		}
		String[] exact = {"uid", "uid_bold"};
		for (int f = 0; f < exact.length; f++) {
			for (int q = 4; q <= 12; q++) {
				FontDescription desc = new FontDescription.Resource(Stray.id(exact[f] + "_d" + (q * 25)));
				UID_EXACT[f][q - 4] = Style.EMPTY.withFont(desc);
				FAMILY.put(desc, 7 + f);
			}
		}
		FAMILY.put(new FontDescription.Resource(ICON_ID), 3);
		FAMILY.put(new FontDescription.Resource(Stray.id("hypr")), 0);
		FAMILY.put(new FontDescription.Resource(Stray.id("hypr_small")), 1);
		FAMILY.put(new FontDescription.Resource(Stray.id("hypr_title")), 2);
		FAMILY.put(new FontDescription.Resource(Stray.id("shadow")), 4);
		FAMILY.put(new FontDescription.Resource(Stray.id("shadow_small")), 5);
		FAMILY.put(new FontDescription.Resource(Stray.id("shadow_title")), 6);
		FAMILY.put(new FontDescription.Resource(Stray.id("uid")), 7);
		FAMILY.put(new FontDescription.Resource(Stray.id("uid_bold")), 8);
		FAMILY.put(new FontDescription.Resource(Stray.id("uid_small")), 9);
		String[] looks = {null, null, null, "uidh", "uidh_small", "uidh_title", "shadow_bold", null, "uidh_bold"};
		for (int i = 0; i < looks.length; i++) {
			if (looks[i] == null) {
				continue;
			}
			FAMILY.put(new FontDescription.Resource(Stray.id(looks[i])), 10 + i);
		}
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
		net.minecraft.client.Minecraft client = net.minecraft.client.Minecraft.getInstance();
		double gui = client == null || client.getWindow() == null ? 2.0 : client.getWindow().getGuiScale();
		// Never a smaller copy than needed: shrinking a sharper glyph (now smoothly sampled) beats
		// blowing up a blurrier one.
		int step = (int) Math.ceil(gui * poseScale - 0.05);
		Style target;
		if (family == 7 || family == 8) {
			// uid?'s 9 px text: the copy rasterized at exactly this scale (100 % to 300 % in
			// quarters), so with its origin on a whole pixel every glyph lands 1:1 and stays sharp.
			int quarter = Mth.clamp((int) Math.round(gui * poseScale * 4.0), 4, 12);
			target = UID_EXACT[family - 7][quarter - 4];
		} else {
			step = Math.max(1, Math.min(6, step));
			target = HYPR_SCALED[family][step - 1];
		}
		if (target.getFont().equals(value.getStyle().getFont())) {
			return value;
		}
		FontDescription font = target.getFont();
		return value.copy().withStyle(style -> style.withFont(font));
	}

	/** True for one plain, uncoloured run of one of Stray's TTF fonts (Google Sans Flex, the icons). */
	public static boolean ttfPlain(Component value) {
		return value != null && value.getSiblings().isEmpty() && value.getStyle().getColor() == null
			&& FAMILY.containsKey(value.getStyle().getFont());
	}

	public static final String[] HUD_FONTS = {"Stray", "Minecraft"};
	/** Minecraft's own letters at the sizes of Stray's body, small and title text. */
	private static final Style[] MC = {mc("mc"), mc("mc_small"), mc("mc_title")};
	private static int hudFontVersion;

	private static Style mc(String name) {
		return Style.EMPTY.withFont(new FontDescription.Resource(Stray.id(name)));
	}

	private static boolean minecraftHud() {
		return dev.stray.client.render.HudChrome.hudText() && dev.stray.client.config.StrayConfig.get().hudFont == 1;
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
		return dev.stray.client.config.StrayConfig.get().hudFont == 1 ? FontDescription.DEFAULT : hyprStyle(titleFamily()).getFont();
	}

	/** HUD text at the game's own text size, in the font picked for the HUD. */
	public static Component hudText(Component value) {
		FontDescription font = hudFont();
		MutableComponent out = Component.empty().withStyle(style -> style.withFont(font));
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
			return MC[family == smallFamily() ? 1 : family == titleFamily() ? 2 : 0];
		}
		net.minecraft.client.Minecraft client = net.minecraft.client.Minecraft.getInstance();
		int scale = 2;
		if (client != null && client.getWindow() != null) {
			scale = (int) Math.round(client.getWindow().getGuiScale());
		}
		scale = Math.max(1, Math.min(6, scale));
		return HYPR_SCALED[family][scale - 1];
	}

	/**
	 * Stray's text font for the look in use: Google Sans Flex (Shadow), DejaVu Sans (uid?) or
	 * Roboto Flex (Expressive); inside the uid? menu its exact 9 px copies.
	 */
	public static int bodyFamily() {
		return 4;
	}

	public static int smallFamily() {
		return 5;
	}

	public static int titleFamily() {
		return 6;
	}

	/** The real bold face for a body family (Shadow, Expressive, uid? HUD), or -1 when it has none. */
	private static int boldOf(int family) {
		return family == 4 ? 16 : family == 13 ? 18 : -1;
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
		if (buf.length() == 0) {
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
		return hyprStyle(bodyFamily());
	}

	/**
	 * HUD overlays drawn in the game's own font (titles, timers) take the look's font in Modern
	 * and Skeet; Minecraft keeps them as they are.
	 */
	public static Component look(Component value) {
		if (value == null) {
			return value;
		}
		net.minecraft.network.chat.FontDescription font = bodyLook().getFont();
		net.minecraft.network.chat.MutableComponent out = Component.empty();
		value.visit((style, part) -> {
			out.append(Component.literal(part).withStyle(style.withFont(font)));
			return java.util.Optional.empty();
		}, Style.EMPTY);
		return realBold(out);
	}

	/** While set, body text (shared setting rows included) is drawn in Inter. */
	public static boolean interBody;

	public static Component shadow(String value) {
		if (interBody) {
			return inter(value);
		}
		return Component.literal(value == null ? "" : value).withStyle(hyprStyle(bodyFamily()));
	}

	/** Text in Inter (inter_1 ... inter_6, picked for the real scale like the other TTF fonts). */
	public static Component inter(String value) {
		return Component.literal(value == null ? "" : value).withStyle(hyprStyle(19));
	}

	public static Component shadowSmall(String value) {
		return Component.literal(value == null ? "" : value).withStyle(hyprStyle(smallFamily()));
	}

	public static Component shadowTitle(String value) {
		return Component.literal(value == null ? "" : value).withStyle(hyprStyle(titleFamily()));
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

	/** uid?: DejaVu Sans at 9 px, the stand-in for Verdana 9. */
	/** 7 for uid?'s regular face, 8 for its bold one, -1 for anything else (one plain run only). */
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
		int out = family == 4 ? 30 : family == 5 ? 31 : family == 6 ? 32 : family == 16 ? 33 : -1;
		if (out == 30 && value.getStyle().isBold()) {
			out = 33;
		}
		String text = value.getString();
		return out > 0 && text.indexOf('\u00A7') < 0 && UidText.covers(out, text) ? out : -1;
	}

	public static int uidFamily(Component value) {
		if (value == null || !value.getSiblings().isEmpty()) {
			return -1;
		}
		Integer family = FAMILY.get(value.getStyle().getFont());
		return family != null && (family == 7 || family == 8) ? family : -1;
	}

	public static Component uid(String value) {
		return Component.literal(value == null ? "" : value).withStyle(hyprStyle(7));
	}

	/** uid?: bold DejaVu Sans at 9 px, for group titles. */
	public static Component uidBold(String value) {
		return Component.literal(value == null ? "" : value).withStyle(hyprStyle(8));
	}

	/** uid?: Tiny5 at 8 px, the stand-in for Small Fonts 7 (slider values, key names). */
	public static Component uidSmall(String value) {
		return Component.literal(value == null ? "" : value).withStyle(hyprStyle(9));
	}
	public static final String MINECRAFT_FAMILY = "Minecraft";
	private static final Style UI_BODY = Style.EMPTY.withFont(new FontDescription.Resource(UI_ID));
	private static final Style UI_SMALL = Style.EMPTY.withFont(new FontDescription.Resource(UI_SMALL_ID));
	private static final Style UI_TITLE = Style.EMPTY.withFont(new FontDescription.Resource(UI_TITLE_ID));

	public static final String GLOBE = "\uE80B";
	public static final String EYE = "\uE8F4";
	public static final String CUBE = "\uE1BD";
	public static final String CHECK = "\uE5CA";
	public static final String CROSS = "\uE5CD";
	public static final String MONITOR = "\uE30C";
	public static final String SIGNAL = "\uE01D";
	public static final String CLOUD = "\uE2BD";
	public static final String SAVE = "\uE161";
	public static final String SETTINGS = "\uE8B8";
	public static final String BELL = "\uE7F4";
	public static final String SEARCH = "\uE8B6";
	public static final String CHEVRON = "\uE5CF";
	public static final String PERSON = "\uE7FD";
	public static final String FLAG = "\uE227";
	public static final String BAG = "\uE8CC";
	public static final String HUD = "\uE871";
	public static final String DISPLAY = "\uE66B";
	public static final String MOB = "\uE91D";
	public static final String LANDSCAPE = "\uE3F7";
	public static final String FLASH = "\uE3E7";
	public static final String SWORD = "\uF889";
	public static final String QUILT = "\uE8CB";
	public static final String BARS = "\uE947";
	public static final String PIN = "\uE55F";
	public static final String DIAMOND = "\uEAD5";
	public static final String AGRICULTURE = "\uEA79";
	public static final String GRAIN = "\uE8EA";
	public static final String HANGER = "\uEF4F";
	public static final String SPEED = "\uE9E1";
	public static final String CATEGORY = "\uE574";
	public static final String PALETTE = "\uE40A";
	public static final String CAT = "\uE0C0";
	public static final String PHISHING = "\uEAD7";

	private static final int LABEL_CACHE = 128;
	private static final String[] LABEL_TEXT = new String[LABEL_CACHE];
	private static final Style[] LABEL_STYLE = new Style[LABEL_CACHE];
	private static final Component[] LABEL_COMPONENT = new Component[LABEL_CACHE];

	private MenuFont() {
	}

	public static boolean minecraftFamily(String family) {
		return family != null && family.equalsIgnoreCase(MINECRAFT_FAMILY);
	}

	public static boolean minecraft() {
		return true;
	}

	public static boolean custom() {
		return false;
	}

	public static Style bodyStyle() {
		if (minecraft()) {
			return VANILLA;
		}
		return custom() ? UI_BODY : BODY;
	}

	public static Style smallStyle() {
		if (minecraft()) {
			return VANILLA;
		}
		return custom() ? UI_SMALL : SMALL;
	}

	public static Style titleStyle() {
		if (minecraft()) {
			return VANILLA;
		}
		return custom() ? UI_TITLE : TITLE;
	}

	/**
	 * Vanilla bitmap letters are ~8px with a heavy stroke, so they read larger
	 * than Nunito at the same em. These sit in the same 16px rows as body/small.
	 */
	private static final float MC_SMALL = 0.56f;
	private static final float LINE = 9.0f;
	private static final float GLYPH = 8.0f;

	public static float smallScale() {
		return minecraft() ? MC_SMALL : 1.0f;
	}

	/** Nunito uses a -1 nudge; scaled vanilla is centered in the 9px line box. */
	public static float menuY(float y, float scale) {
		if (!minecraft()) {
			return y - 1.0f;
		}
		return y + (LINE - GLYPH * scale) * 0.5f;
	}

	public static Component body(String value) {
		return withFallback(value == null ? "" : value, bodyStyle());
	}

	public static Component small(String value) {
		return withFallback(value == null ? "" : value, smallStyle());
	}

	public static Component title(String value) {
		return withFallback(value == null ? "" : value, titleStyle());
	}

	public static Component brand(String value) {
		return Component.literal(value).withStyle(BODY);
	}

	public static Component brandSmall(String value) {
		return Component.literal(value).withStyle(SMALL);
	}

	public static Component vanilla(String value) {
		return withFallback(value == null ? "" : value, VANILLA);
	}

	public static Component vanilla(Component value) {
		return withFallback(value, VANILLA);
	}

	/** {@link #vanilla(Component)}, but parts in a font of their own keep it: icons other mods put in names. */
	public static Component vanillaName(Component value) {
		return withFallback(value, VANILLA, true);
	}

	public static Component applyBody(Component value) {
		return withFallback(value, bodyStyle());
	}

	public static Component icon(String glyph) {
		return Component.literal(glyph).withStyle(ICON);
	}

	private static Component withFallback(String value, Style custom) {
		if (value == null || value.isEmpty()) {
			return Component.empty().withStyle(custom);
		}
		Component cached = labelCacheGet(value, custom);
		if (cached != null) {
			return cached;
		}
		Component made = ascii(value)
			? Component.literal(value).withStyle(custom)
			: applyLegacy(value, custom);
		labelCachePut(value, custom, made);
		return made;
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

	private static Component labelCacheGet(String value, Style style) {
		if (value.length() > 48) {
			return null;
		}
		int slot = labelSlot(value, style);
		if (value.equals(LABEL_TEXT[slot]) && LABEL_STYLE[slot] == style) {
			return LABEL_COMPONENT[slot];
		}
		return null;
	}

	private static void labelCachePut(String value, Style style, Component component) {
		if (value.length() > 48) {
			return;
		}
		int slot = labelSlot(value, style);
		LABEL_TEXT[slot] = value;
		LABEL_STYLE[slot] = style;
		LABEL_COMPONENT[slot] = component;
	}

	private static int labelSlot(String value, Style style) {
		return (value.hashCode() * 31 + System.identityHashCode(style)) & (LABEL_CACHE - 1);
	}

	private static Component withFallback(Component value, Style custom) {
		return withFallback(value, custom, false);
	}

	private static Component withFallback(Component value, Style custom, boolean keepFonts) {
		Component text = value == null ? Component.empty() : value;
		MutableComponent out = Component.empty();
		text.visit((style, string) -> {
			if (string != null && !string.isEmpty()) {
				if (keepFonts && !FontDescription.DEFAULT.equals(style.getFont())) {
					out.append(Component.literal(string).withStyle(style));
					return Optional.empty();
				}
				Style run = style.withFont(custom.getFont());
				out.append(applyLegacy(string, run));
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
		if (value == null || value.isEmpty()) {
			return Component.empty().withStyle(base);
		}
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

	private static Component splitUnicode(String value, Style custom) {
		if (value == null || value.isEmpty()) {
			return Component.empty().withStyle(custom);
		}
		Style fallback = custom.withFont(FontDescription.DEFAULT);
		MutableComponent out = null;
		int i = 0;
		while (i < value.length()) {
			boolean unicode = unicodeGlyph(value.codePointAt(i));
			int start = i;
			i += Character.charCount(value.codePointAt(start));
			while (i < value.length() && unicodeGlyph(value.codePointAt(i)) == unicode) {
				i += Character.charCount(value.codePointAt(i));
			}
			MutableComponent piece = Component.literal(value.substring(start, i)).withStyle(unicode ? fallback : custom);
			out = out == null ? piece : out.append(piece);
		}
		return out == null ? Component.empty().withStyle(custom) : out;
	}

	/** Section sign is a format prefix, not a glyph that needs the vanilla fallback font. */
	private static boolean unicodeGlyph(int cp) {
		return cp > 0x7F && cp != 0xA7;
	}
}
