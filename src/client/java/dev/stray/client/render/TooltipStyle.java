package dev.stray.client.render;

import dev.stray.client.config.StrayConfig;
import dev.stray.client.mixin.ClientTextTooltipAccessor;
import dev.stray.client.ui.ShadowLook;
import dev.stray.client.ui.SignatureLook;
import dev.stray.client.ui.Theme;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.network.chat.TextColor;

/**
 * Themed GUIs, "Tooltip style": item tooltips in one of the {@link TooltipFrames}, in the colour of
 * the item's rarity. The rarity is read from the tooltip's own text, so it works wherever an item
 * is shown. The idea comes from Legendary Tooltips by Grend; the frames are Stray's own.
 */
public final class TooltipStyle {
	/** Lowest first; what {@link StrayConfig#tooltipStyleMin} counts in (0 = every tooltip, 1 = the first of these). */
	private static final String[] RARITIES = {"COMMON", "UNCOMMON", "RARE", "EPIC", "LEGENDARY", "MYTHIC", "DIVINE", "SPECIAL", "VERY SPECIAL", "ULTIMATE", "SUPREME", "ADMIN"};
	private static final int[] COLORS = {0xFFFFFF, 0x55FF55, 0x5555FF, 0xAA00AA, 0xFFAA00, 0xFF55FF, 0x55FFFF, 0xFF5555, 0xFF5555, 0xAA0000, 0xAA0000, 0xAA0000};
	private static final int[] BY_RARITY = {TooltipFrames.SIMPLE, TooltipFrames.VERDANT, TooltipFrames.FROST, TooltipFrames.ARCANE, TooltipFrames.REGAL,
		TooltipFrames.BLOSSOM, TooltipFrames.CELESTIAL, TooltipFrames.INFERNAL, TooltipFrames.INFERNAL, TooltipFrames.INFERNAL, TooltipFrames.INFERNAL, TooltipFrames.CIRCUIT};
	public static final String[] FROM_LABELS = {"Every tooltip", "Common", "Uncommon", "Rare", "Epic", "Legendary", "Mythic", "Divine", "Special"};
	/** A rarity line: all capitals, with a stray letter on both sides if the item is recombobulated. */
	private static final Pattern RARITY_LINE = Pattern.compile("^(?:\\S )?(?:SHINY )?(VERY SPECIAL|SPECIAL|ULTIMATE|SUPREME|ADMIN|DIVINE|MYTHIC|LEGENDARY|EPIC|RARE|UNCOMMON|COMMON)(?: [A-Z' -]+)?(?: \\(ID [A-Z0-9]+\\))?(?: \\S)?$");

	/** Collects a frame's rectangles, to draw them in one go. */
	private static final class Rects implements TooltipFrames.Canvas {
		private int[] data = new int[6 * 512];
		private int count;

		@Override
		public void fill(int x0, int y0, int x1, int y1, int argb) {
			gradient(x0, y0, x1, y1, argb, argb);
		}

		@Override
		public void gradient(int x0, int y0, int x1, int y1, int top, int bottom) {
			if (x1 <= x0 || y1 <= y0) {
				return;
			}
			int at = count++ * 6;
			if (at == data.length) {
				data = java.util.Arrays.copyOf(data, at * 2);
			}
			data[at] = x0;
			data[at + 1] = y0;
			data[at + 2] = x1;
			data[at + 3] = y1;
			data[at + 4] = top;
			data[at + 5] = bottom;
		}
	}

	private TooltipStyle() {
	}

	private static boolean on(StrayConfig config) {
		return config != null && config.themedGuisEnabled && config.tooltipStyle != TooltipFrames.VANILLA;
	}

	/** Draws background and frame; false if this tooltip keeps the game's own. */
	public static boolean draw(GuiGraphicsExtractor graphics, Font font, List<ClientTooltipComponent> lines, int x, int y, int w, int h) {
		StrayConfig config = StrayConfig.get();
		int rarity = on(config) ? rarity(lines) : -1;
		if (!styled(config, rarity)) {
			return false;
		}
		int style = Math.floorMod(config.tooltipStyle, TooltipFrames.LABELS.length);
		if (style == TooltipFrames.BY_RARITY) {
			style = rarity < 0 ? TooltipFrames.SIMPLE : BY_RARITY[rarity];
		}
		int separator = config.tooltipStyleLine && lines.size() > 1 ? lines.get(0).getHeight(font) : 0;
		if (style == TooltipFrames.STRAY) {
			stray(graphics, x, y, w, h, separator);
			return true;
		}
		int rgb;
		if (config.themedTooltipBorder) {
			Theme.refresh();
			rgb = Theme.ACCENT & 0xFFFFFF;
		} else {
			rgb = rarity < 0 ? nameColor(lines) : COLORS[rarity];
		}
		double time = config.tooltipStyleAnimated ? System.nanoTime() / 1.0e9 % 100_000 : 2.3;
		Rects rects = new Rects();
		TooltipFrames.draw(rects, style, x, y, w, h, rgb, time, separator);
		GuiDraw.rects(graphics, rects.data, rects.count);
		return true;
	}

	/** The menu's look: its background and Glass blur, outlined in the accent colour. */
	public static void stray(GuiGraphicsExtractor graphics, float x, float y, float w, float h, float separator) {
		float pad = TooltipFrames.PAD;
		float r = SignatureLook.CONTROL_R;
		float[] s = GuiDraw.snap(graphics, x - pad, y - pad, w + pad * 2f, h + pad * 2f);
		ShadowLook.shadow(graphics, s[0], s[1], s[2], s[3], r, 10, 0x80);
		// The first frame of a tooltip may have no blur yet: solid then, so the text stays readable.
		int fill = GuiFrostBlur.ready() ? SignatureLook.glassFill(SignatureLook.BG) : SignatureLook.BG;
		SignatureLook.glassBackdrop(graphics, s[0], s[1], s[2], s[3], r, 1f);
		GuiDraw.roundedFine(graphics, s[0], s[1], s[2], s[3], r, fill);
		if (separator > 0) {
			GuiDraw.fillSmooth(graphics, x, y + separator, w, GuiDraw.pixel(), SignatureLook.LINE_HOT);
		}
		GuiDraw.hairline(graphics, s[0], s[1], s[2], s[3], r, SignatureLook.accent());
	}

	/** How far to move the name to the right to centre it. */
	public static int nameShift(Font font, List<ClientTooltipComponent> lines) {
		StrayConfig config = StrayConfig.get();
		if (!on(config) || !config.tooltipStyleCentered || lines.size() < 2 || !styled(config, rarity(lines))) {
			return 0;
		}
		int width = 0;
		for (ClientTooltipComponent line : lines) {
			width = Math.max(width, line.getWidth(font));
		}
		return (width - lines.get(0).getWidth(font)) / 2;
	}

	private static boolean styled(StrayConfig config, int rarity) {
		return on(config) && (config.tooltipStyleMin <= 0 || rarity >= config.tooltipStyleMin - 1);
	}

	/** Index in {@link #RARITIES}, or -1. */
	private static int rarity(List<ClientTooltipComponent> lines) {
		for (int i = lines.size() - 1; i > 0; i--) {
			String text = text(lines.get(i));
			if (text.length() < 4 || text.length() > 60) {
				continue;
			}
			Matcher matcher = RARITY_LINE.matcher(text.strip());
			if (matcher.matches()) {
				for (int r = 0; r < RARITIES.length; r++) {
					if (RARITIES[r].equals(matcher.group(1))) {
						return r;
					}
				}
			}
		}
		// Pets in menus carry it only in the colour of their name.
		if (!lines.isEmpty() && text(lines.get(0)).contains("[Lvl ")) {
			int color = nameColor(lines);
			for (int r = 0; r < COLORS.length; r++) {
				if (COLORS[r] == color) {
					return r;
				}
			}
		}
		return -1;
	}

	private static String text(ClientTooltipComponent line) {
		if (!(line instanceof ClientTextTooltipAccessor text)) {
			return "";
		}
		StringBuilder out = new StringBuilder();
		text.stray$text().accept((index, style, codePoint) -> {
			out.appendCodePoint(codePoint);
			return true;
		});
		return out.toString();
	}

	/** The colour of the last letter of the name (what comes before it may be a level or a star). */
	private static int nameColor(List<ClientTooltipComponent> lines) {
		int[] found = {0xFFFFFF};
		if (!lines.isEmpty() && lines.get(0) instanceof ClientTextTooltipAccessor text) {
			text.stray$text().accept((index, style, codePoint) -> {
				TextColor color = style.getColor();
				if (Character.isLetter(codePoint)) {
					found[0] = color == null ? 0xFFFFFF : color.getValue() & 0xFFFFFF;
				}
				return true;
			});
		}
		return found[0];
	}
}
