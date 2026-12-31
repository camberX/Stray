package dev.stray.client.visual;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.stray.Stray;
import dev.stray.client.render.GuiDraw;
import dev.stray.client.render.TextMetrics;
import dev.stray.client.ui.Anim;
import dev.stray.client.ui.MenuFont;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.Style;
import net.minecraft.util.Mth;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * tolecat's own title above their name: text, font, colours, animation and a symbol on each side.
 * It is edited in the game ({@code DevTagScreen}), kept on stray.gay and drawn by everyone's Stray.
 */
public final class DevTag {
	public static final UUID OWNER = UUID.fromString("dcaa8cce-51f1-4bda-a20e-3da8211c74ca");
	/** Who else may open the admin panel: ripbombdefuse. stray.gay has the list that counts. */
	private static final java.util.Set<UUID> ADMINS = java.util.Set.of(UUID.fromString("a016dd22-eb6c-4017-a168-3b103d8f7662"));
	public static final int MAX_TEXT = 32;
	public static final int MAX_COLORS = 6;
	/** No colour of its own: a symbol then takes the title's colours. */
	public static final int SAME = -1;

	/** Font id (as stored) to its name in the editor. */
	public static final Map<String, String> FONTS = new LinkedHashMap<>();
	/** Animation id (as stored) to its name in the editor. */
	public static final Map<String, String> ANIMS = new LinkedHashMap<>();
	/** Stray's icons, written as :name: on either side of the title. */
	public static final Map<String, String> ICONS = new LinkedHashMap<>();

	private static final float ICON = 10f;
	private static final float GAP = 3f;
	private static final Style NUNITO = Style.EMPTY.withFont(new FontDescription.Resource(MenuFont.TITLE_ID));
	private static final Style MONO = Style.EMPTY.withFont(new FontDescription.Resource(Stray.id("anonymous_pro")));
	private static final String GLITCH = "#%&/<>?!*+=$@01";

	static {
		FONTS.put("stray", "Stray bold");
		FONTS.put("medium", "Stray");
		FONTS.put("inter", "Inter");
		FONTS.put("nunito", "Nunito");
		FONTS.put("mono", "Mono");
		FONTS.put("dejavu", "DejaVu");
		FONTS.put("dejavu_bold", "DejaVu bold");
		FONTS.put("pixel", "Pixel");
		FONTS.put("minecraft", "Minecraft");

		ANIMS.put("none", "None");
		ANIMS.put("shine", "Shine");
		ANIMS.put("flow", "Flow");
		ANIMS.put("rainbow", "Rainbow");
		ANIMS.put("pulse", "Pulse");
		ANIMS.put("wave", "Wave");
		ANIMS.put("typing", "Typing");
		ANIMS.put("glitch", "Glitch");

		ICONS.put("cat", MenuFont.CAT);
		ICONS.put("code", "\uE86F");
		ICONS.put("terminal", "\uEB8E");
		ICONS.put("bug", "\uE868");
		ICONS.put("paw", "\uE91D");
		ICONS.put("bolt", "\uEA0B");
		ICONS.put("fire", "\uEF55");
		ICONS.put("star", "\uE838");
		ICONS.put("sparkle", "\uE65F");
		ICONS.put("heart", "\uE87D");
		ICONS.put("diamond", "\uEAD5");
		ICONS.put("verified", "\uEF76");
		ICONS.put("shield", "\uE9E0");
		ICONS.put("swords", "\uF889");
		ICONS.put("rocket", "\uEB9B");
		ICONS.put("moon", "\uEF44");
		ICONS.put("snow", "\uEB3B");
		ICONS.put("leaf", "\uEA35");
		ICONS.put("music", "\uE405");
		ICONS.put("eye", "\uE8F4");
		ICONS.put("dice", "\uEB40");
	}

	/** Everything the title is made of. */
	public static final class Look {
		public String text = "Stray - Dev";
		public String font = "stray";
		public List<Integer> colors = new ArrayList<>(List.of(0xE6D4FF, 0x9466FF));
		public String anim = "shine";
		public float speed = 1f;
		public String left = ":cat:";
		public int leftRgb = 0xFFA24D;
		public String right = ":code:";
		public int rightRgb = SAME;

		public Look copy() {
			return read(write());
		}

		public JsonObject write() {
			JsonObject json = new JsonObject();
			json.addProperty("text", text);
			json.addProperty("font", font);
			JsonArray list = new JsonArray();
			for (int rgb : colors) {
				list.add(hex(rgb));
			}
			json.add("colors", list);
			json.addProperty("anim", anim);
			json.addProperty("speed", speed);
			json.addProperty("left", left);
			json.addProperty("leftRgb", leftRgb == SAME ? "" : hex(leftRgb));
			json.addProperty("right", right);
			json.addProperty("rightRgb", rightRgb == SAME ? "" : hex(rightRgb));
			return json;
		}

		static Look read(JsonObject json) {
			Look look = new Look();
			look.text = string(json, "text");
			look.font = FONTS.containsKey(string(json, "font")) ? string(json, "font") : "stray";
			look.colors = new ArrayList<>();
			if (json.has("colors") && json.get("colors").isJsonArray()) {
				for (JsonElement element : json.getAsJsonArray("colors")) {
					int rgb = rgb(element.getAsString());
					if (rgb != SAME && look.colors.size() < MAX_COLORS) {
						look.colors.add(rgb);
					}
				}
			}
			if (look.colors.isEmpty()) {
				look.colors.add(0xFFFFFF);
			}
			look.anim = ANIMS.containsKey(string(json, "anim")) ? string(json, "anim") : "none";
			look.speed = json.has("speed") ? Mth.clamp(json.get("speed").getAsFloat(), 0.25f, 3f) : 1f;
			look.left = string(json, "left");
			look.leftRgb = rgb(string(json, "leftRgb"));
			look.right = string(json, "right");
			look.rightRgb = rgb(string(json, "rightRgb"));
			return look;
		}
	}

	private static Look saved = new Look();
	private static Component title = Component.literal(saved.text);

	private DevTag() {
	}

	/** The title as everyone sees it now; {@link Look#copy} it to change it. */
	public static Look saved() {
		return saved;
	}

	/** What stray.gay has for the owner; null is the standard title. Call on the game thread. */
	public static void set(JsonObject json) {
		Look next = null;
		try {
			next = json == null ? new Look() : Look.read(json);
		} catch (RuntimeException exception) {
			Stray.LOGGER.debug("Bad dev title", exception);
		}
		if (next != null && !next.text.isBlank()) {
			saved = next;
			title = Component.literal(next.text);
		}
	}

	/** Stands for the title where head tags are plain text; {@link #draw} draws the real one. */
	public static Component title() {
		return title;
	}

	public static boolean is(Component value) {
		return value == title;
	}

	// ------------------------------------------------------------------ drawing

	/** A character or symbol: how it is drawn and how wide it is. */
	private record Cell(Component glyph, float scale, float middle, float width) {
	}

	public static float width(Font font, Look look) {
		float w = 0f;
		for (Cell cell : cells(font, look.text, look.font)) {
			w += cell.width;
		}
		return w + sideWidth(font, look.left) + sideWidth(font, look.right);
	}

	private static float sideWidth(Font font, String side) {
		float w = 0f;
		for (Cell cell : side(font, side)) {
			w += cell.width;
		}
		return w == 0f ? 0f : w + GAP;
	}

	/** Draws the title from {@code x} with the middle of its capitals at {@code midY}. */
	public static void draw(GuiGraphicsExtractor graphics, Font font, Look look, float x, float midY, float alpha) {
		double time = System.currentTimeMillis() / 1000.0 * look.speed;
		List<Cell> left = side(font, look.left);
		List<Cell> text = cells(font, look.text, look.font);
		List<Cell> right = side(font, look.right);
		int count = text.size();
		int typed = count;
		if ("typing".equals(look.anim)) {
			// Types out, stays a while, then starts over.
			typed = Math.min(count, (int) (time * 8.0 % (count + 20)));
		}
		for (Cell cell : left) {
			drawCell(graphics, font, cell, x, midY, sideColor(look, look.leftRgb, 0f, time), alpha);
			x += cell.width;
		}
		x += left.isEmpty() ? 0f : GAP;
		for (int i = 0; i < count; i++) {
			Cell cell = text.get(i);
			float at = (i + 1.5f) / (count + 2f);
			float dy = 0f;
			int color = color(look, at, time);
			if ("wave".equals(look.anim)) {
				dy = (float) Math.sin(time * 5.0 - i * 0.6) * 1.3f;
			} else if ("glitch".equals(look.anim)) {
				// Now and then a few characters flip to another one for a moment.
				int step = (int) (time * 12.0 % 36000.0);
				int roll = Math.floorMod(new java.util.Random(step * 31L + i * 7919L).nextInt(), 100);
				boolean burst = step % 18 < 4;
				if (burst && roll < 35 && !cell.glyph.getString().isBlank()) {
					Cell odd = cell(font, GLITCH.charAt(roll % GLITCH.length()), look.font);
					drawCell(graphics, font, odd, x + (cell.width - odd.width) * 0.5f, midY + (roll % 3 - 1) * 0.6f, mix(color, 0xFFFFFF, 0.5f), alpha);
					x += cell.width;
					continue;
				}
			}
			if (i < typed) {
				drawCell(graphics, font, cell, x, midY + dy, color, alpha);
			}
			x += cell.width;
		}
		x += right.isEmpty() ? 0f : GAP;
		for (Cell cell : right) {
			drawCell(graphics, font, cell, x, midY, sideColor(look, look.rightRgb, 1f, time), alpha);
			x += cell.width;
		}
	}

	private static void drawCell(GuiGraphicsExtractor graphics, Font font, Cell cell, float x, float midY, int rgb, float alpha) {
		GuiDraw.text(graphics, font, cell.glyph, x, midY - cell.middle * cell.scale, cell.scale, Anim.fade(0xFF000000 | rgb, alpha), false);
	}

	private static List<Cell> cells(Font font, String text, String fontId) {
		List<Cell> out = new ArrayList<>();
		text.codePoints().filter(DevTag::drawn).forEach(cp -> out.add(cell(font, cp, fontId)));
		return out;
	}

	/** Emoji joiners and style selectors have no picture of their own. */
	private static boolean drawn(int cp) {
		return cp != 0x200D && (cp < 0xFE00 || cp > 0xFE0F) && !Character.isISOControl(cp);
	}

	private static Cell cell(Font font, int cp, String fontId) {
		if (cp >= 0x2190) {
			return symbol(font, cp);
		}
		Style style = switch (fontId) {
			case "medium" -> MenuFont.hyprStyle(4);
			case "inter" -> MenuFont.hyprStyle(19);
			case "nunito" -> NUNITO;
			case "mono" -> MONO;
			case "dejavu" -> MenuFont.hyprStyle(7);
			case "dejavu_bold" -> MenuFont.hyprStyle(8);
			case "pixel" -> MenuFont.hyprStyle(9);
			case "minecraft" -> MenuFont.VANILLA;
			default -> MenuFont.hyprStyle(16);
		};
		// Each font has its own size; these bring their capitals to about the same height. Never
		// exactly 1, which would snap every character to whole pixels.
		float scale = switch (fontId) {
			case "nunito", "mono", "pixel" -> 1.15f;
			case "dejavu", "dejavu_bold", "minecraft" -> 1.002f;
			default -> 1.4f;
		};
		Component glyph = Component.literal(Character.toString(cp)).withStyle(style);
		return new Cell(glyph, scale, TextMetrics.capMiddle(font, style), font.getSplitter().stringWidth(glyph) * scale);
	}

	/** Symbols and emojis come from the game's own font and are centred by themselves. */
	private static Cell symbol(Font font, int cp) {
		Component glyph = Component.literal(Character.toString(cp)).withStyle(MenuFont.VANILLA);
		return new Cell(glyph, 1.1f, -TextMetrics.centered(font, glyph, 0f, 0f), font.getSplitter().stringWidth(glyph) * 1.1f);
	}

	private static List<Cell> side(Font font, String side) {
		if (side == null || side.isBlank()) {
			return List.of();
		}
		String icon = iconOf(side);
		if (icon != null) {
			// Icon glyphs are 8 units square, from the top of the line down.
			float middle = "code".equals(side.substring(1, side.length() - 1)) ? 3.36f : 4f;
			return List.of(new Cell(MenuFont.icon(icon), ICON / 8f, middle, ICON));
		}
		return cells(font, side, "stray");
	}

	/** The icon glyph a side names (":cat:"), or null. */
	public static String iconOf(String side) {
		return side != null && side.length() > 2 && side.startsWith(":") && side.endsWith(":") ? ICONS.get(side.substring(1, side.length() - 1)) : null;
	}

	// ------------------------------------------------------------------ colours

	private static int sideColor(Look look, int own, float at, double time) {
		if (own == SAME) {
			return color(look, at, time);
		}
		return "shine".equals(look.anim) ? shine(own, at, time) : own;
	}

	/** The colour at 0 (left symbol) to 1 (right symbol). */
	private static int color(Look look, float at, double time) {
		return switch (look.anim) {
			case "shine" -> shine(gradient(look.colors, at, false), at, time);
			case "flow" -> gradient(look.colors, (float) Mth.positiveModulo(at - time * 0.35, 1.0), true);
			case "rainbow" -> WorldTint.hsvToRgb((float) Mth.positiveModulo(at * 270.0 - time * 120.0, 360.0), 0.65f, 1f);
			case "pulse" -> mix(gradient(look.colors, at, false), 0xFFFFFF, (float) (0.5 + 0.5 * Math.sin(time * 3.0)) * 0.55f);
			default -> gradient(look.colors, at, false);
		};
	}

	/** A white shine that crosses every 3 seconds. */
	private static int shine(int rgb, float at, double time) {
		float shine = (float) (time % 3.0 / 3.0) * 2.6f - 0.3f;
		float glow = Math.max(0f, 1f - Math.abs(at - shine) / 0.22f);
		return mix(rgb, 0xFFFFFF, glow * 0.85f);
	}

	private static int gradient(List<Integer> colors, float at, boolean loop) {
		int stops = colors.size();
		if (stops == 1) {
			return colors.get(0);
		}
		float t = loop ? Mth.positiveModulo(at, 1f) * stops : Mth.clamp(at, 0f, 1f) * (stops - 1);
		int from = Math.min((int) t, stops - 1);
		return mix(colors.get(from), colors.get((from + 1) % stops), from == stops - 1 && !loop ? 0f : t - from);
	}

	private static int mix(int a, int b, float t) {
		int red = Math.round(Mth.lerp(t, a >> 16 & 0xFF, b >> 16 & 0xFF));
		int green = Math.round(Mth.lerp(t, a >> 8 & 0xFF, b >> 8 & 0xFF));
		int blue = Math.round(Mth.lerp(t, a & 0xFF, b & 0xFF));
		return red << 16 | green << 8 | blue;
	}

	public static String hex(int rgb) {
		return String.format(Locale.ROOT, "%06X", rgb & 0xFFFFFF);
	}

	/** "FFA24D" or "#ffa24d" as a colour, {@link #SAME} for anything else. */
	public static int rgb(String hex) {
		String raw = hex == null ? "" : hex.trim().replace("#", "");
		return raw.matches("[0-9a-fA-F]{6}") ? Integer.parseInt(raw, 16) : SAME;
	}

	private static String string(JsonObject json, String key) {
		JsonElement value = json.get(key);
		return value != null && value.isJsonPrimitive() ? value.getAsString() : "";
	}

	/** Whether this account may open the admin panel. Only hides the command: stray.gay checks for real. */
	public static boolean admin() {
		var user = Minecraft.getInstance().getUser();
		return user != null && (OWNER.equals(user.getProfileId()) || ADMINS.contains(user.getProfileId()));
	}

	/** Whether this game runs on the owner's account. Only hides buttons: stray.gay checks for real. */
	public static boolean mine() {
		var user = Minecraft.getInstance().getUser();
		return user != null && OWNER.equals(user.getProfileId());
	}
}
