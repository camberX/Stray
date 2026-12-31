package dev.stray.client.ui;

import dev.stray.client.render.GuiDraw;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

/**
 * The slim bar along the bottom of the screen that the wardrobe and loadouts share: title and page
 * on the left, one tile per set, the buttons on the right, and a card with the player above it.
 */
final class OutfitBar {
	static final float TILE_H = 46f;
	static final float ARROW = 12f;
	static final float CARD_H = 146f;
	private static final float GAP = 3f;
	private static final float PAD = 5f;
	/** The title on the left and the buttons on the right take the same room, so the tiles sit in the middle. */
	private static final float SIDE = 58f;
	private static final float LIFT = 7f;
	/** Space under the bar. */
	private static final float EDGE = 8f;
	private static final float SIZE = 1.2f;

	final float tileW;
	/** All the tiles' height, over every row. */
	final float tilesH;
	final float w;
	/** Bar, card and the space between them. */
	final float height;
	final float scale;
	/** Top left before scaling around the centre: the bar floats just above the screen's lower edge, its top on a whole GUI pixel. */
	final float x;
	final float y;
	private final int perRow;
	private final float barH;
	/** The bar's top on screen. */
	private final int screenTop;

	OutfitBar(int tiles, int perRow, float tileW, int screenW, int screenH) {
		this.perRow = perRow;
		this.tileW = tileW;
		int columns = Math.min(tiles, perRow);
		int rows = (tiles + perRow - 1) / perRow;
		tilesH = rows * TILE_H + (rows - 1) * GAP;
		barH = tilesH + PAD * 2;
		height = CARD_H + LIFT + barH;
		w = PAD * 2 + SIDE * 2 + ARROW * 2 + GAP * (columns + 3) + columns * tileW;
		scale = MenuScale.view(w, height + EDGE, screenW, screenH, SIZE);
		screenTop = (int) Math.floor(screenH - (barH + EDGE) * scale);
		x = (screenW - w) * 0.5f;
		y = screenTop + barH * scale - height * scale * 0.5f - height * 0.5f;
	}

	private float barY() {
		return y + CARD_H + LIFT;
	}

	float tileX(int index) {
		return x + PAD + SIDE + GAP + ARROW + GAP + index % perRow * (tileW + GAP);
	}

	float tileY(int index) {
		return barY() + PAD + index / perRow * (TILE_H + GAP);
	}

	float prevX() {
		return x + PAD + SIDE + GAP;
	}

	float nextX() {
		return x + w - PAD - SIDE - GAP - ARROW;
	}

	/** The card's left edge, centred over a tile but kept within the bar. */
	float cardX(float cardW, int index) {
		float want = tileX(index) + (tileW - cardW) * 0.5f;
		return Math.max(x, Math.min(want, x + w - cardW));
	}

	void draw(GuiGraphicsExtractor graphics, Font font, String title, String page) {
		float by = barY();
		StageUi.dock(graphics, x, by, w, barH);
		GuiDraw.fillSmooth(graphics, x + StageUi.R, by, w - StageUi.R * 2f, 1.5f, SignatureLook.accent());
		GuiDraw.menu(graphics, font, title, x + PAD + 5, by + (page.isBlank() ? barH * 0.5f - 4 : barH * 0.5f - 10), StageUi.TEXT);
		if (!page.isBlank()) {
			GuiDraw.menu(graphics, font, page, x + PAD + 5, by + barH * 0.5f + 3, SignatureLook.SOFT);
		}
	}

	/** A page arrow; faint when there is no page that way. */
	void arrow(GuiGraphicsExtractor graphics, Font font, float x, float y, boolean next, boolean live, boolean hover) {
		if (hover) {
			SignatureLook.control(graphics, x, y, ARROW, tilesH, true, false);
		}
		String glyph = next ? "›" : "‹";
		float scale = 1.6f;
		GuiDraw.text(graphics, font, glyph, x + (ARROW - font.width(glyph) * scale) * 0.5f + 0.5f, y + (tilesH - 9f * scale) * 0.5f, scale,
			!live ? SignatureLook.LINE_HOT : hover ? StageUi.TEXT : SignatureLook.SOFT, false);
	}

	/** Where to put a tile's tooltip so it ends above the bar instead of over the tiles next to it. */
	int tooltipY(ItemStack stack, int mouseY) {
		int lines = net.minecraft.client.gui.screens.Screen.getTooltipFromItem(net.minecraft.client.Minecraft.getInstance(), stack).size();
		// The game draws it 12 above the point it's given, with 10 a line.
		return Math.min(mouseY, Math.max(16, screenTop - lines * 10 + 2));
	}

	/** Where the two buttons on the right sit: {x, y, w, h} of "Vanilla", then of "Close". */
	float[][] buttons() {
		float bx = x + w - PAD - SIDE + 4;
		float by = barY() + PAD;
		float h = (tilesH - 4) * 0.5f;
		return new float[][] {{bx, by, SIDE - 4, h}, {bx, by + h + 4, SIDE - 4, h}};
	}

	static void button(GuiGraphicsExtractor graphics, Font font, float[] box, String label, boolean hover) {
		SignatureLook.control(graphics, box[0], box[1], box[2], box[3], hover, false);
		GuiDraw.menu(graphics, font, label, box[0] + (box[2] - GuiDraw.menuWidth(font, label)) * 0.5f, GuiDraw.middle(box[1], box[3]), hover ? StageUi.TEXT : SignatureLook.SOFT);
	}

	/** One set: its key in the corner, its name at the bottom; the caller draws the items in between. */
	void tile(GuiGraphicsExtractor graphics, Font font, float x, float y, String key, String name, boolean worn, boolean hover, boolean empty) {
		SignatureLook.control(graphics, x, y, tileW, TILE_H, hover, worn);
		if (key != null) {
			ink(graphics, font, key, x + 4, y + 3, 1f, worn ? SignatureLook.accent() : SignatureLook.SOFT);
		}
		float room = tileW - 5;
		// The name as big as fits, then cut off.
		float size = Math.max(1f, Math.min(1.25f, room / Math.max(1f, GuiDraw.menuWidth(font, name))));
		String shown = clip(font, name, room / size);
		ink(graphics, font, shown, x + (tileW - GuiDraw.menuWidth(font, shown) * size) * 0.5f, y + TILE_H - 4 - 9 * size, size, empty ? StageUi.MUTED : StageUi.TEXT);
	}

	/** Menu text at a size. */
	static void ink(GuiGraphicsExtractor graphics, Font font, String text, float x, float y, float size, int color) {
		graphics.pose().pushMatrix();
		graphics.pose().translate(x, y);
		graphics.pose().scale(size, size);
		GuiDraw.menu(graphics, font, text, 0, 0, color);
		graphics.pose().popMatrix();
	}

	static String clip(Font font, String text, float maxW) {
		if (GuiDraw.menuWidth(font, text) <= maxW) {
			return text;
		}
		String cut = text;
		while (cut.length() > 1 && GuiDraw.menuWidth(font, cut + "…") > maxW) {
			cut = cut.substring(0, cut.length() - 1);
		}
		return cut.trim() + "…";
	}

	/** "Ancient Storm's Chestplate ✪✪✪✪✪" becomes "Storm": no reforge, piece, stars or symbols. */
	static String armorName(ItemStack stack) {
		String name = stack.getHoverName().getString()
			.replaceAll("(?i)\\s*\\b(helmet|chestplate|tunic|leggings|pants|trousers|boots|shoes|slippers|hat|hood|crown|mask)\\b.*$", "")
			.replaceAll("[^\\p{L}\\p{N}' -]+", "").trim();
		CustomData data = stack.get(DataComponents.CUSTOM_DATA);
		int space = name.indexOf(' ');
		if (space > 0 && data != null && data.copyTag().contains("modifier")) {
			name = name.substring(space + 1).trim();
		}
		return name.replaceAll("'s?$", "");
	}
}
