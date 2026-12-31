package dev.stray.client.menu;

import com.google.gson.JsonObject;
import com.mojang.serialization.Dynamic;
import com.mojang.serialization.JsonOps;
import dev.stray.Stray;
import dev.stray.client.config.StrayConfig;
import dev.stray.client.item.StoragePreview;
import dev.stray.client.location.SkyblockLocation;
import dev.stray.client.mixin.AbstractContainerScreenAccessor;
import dev.stray.client.render.GuiDraw;
import dev.stray.client.ui.Theme;
import dev.stray.client.util.Json;
import dev.stray.client.util.Text;
import dev.stray.client.value.ItemPrices;
import dev.stray.client.value.ItemValue;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemLore;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * Container value: what everything in the open chest or storage page is worth, in a list to the
 * left of it that scrolls. Hovering a row shows what its price is made of. Look only: it reads the
 * items on screen and never clicks or sends anything.
 */
public final class ContainerValue {
	public static final String[] MODES = {"Resale value", "Full cost"};
	private static final Pattern CONTAINERS = Pattern.compile("(?:Large )?Chest|Personal Vault|Chest Storage|Wood Chest\\+.*"
		+ "|Rift Storage.*|Accessory Bag.*|Fishing Bag.*|Potion Bag.*|Quiver.*");
	private static final Pattern MINION = Pattern.compile(".+ Minion (?:[IVX]{1,4}|\\d+)");
	private static final int WIDTH = 170;
	private static final int MIN_WIDTH = 90;
	private static final int ROW = 11;
	private static final int HEAD = 17;
	private static final int FOOT = 16;
	private static final int PAD = 6;
	private static final int BAR = 2;
	private static final long CHECK_MS = 200;

	/** A piece of an item's name in one colour. */
	private record Piece(String text, int color) {
	}

	/** One line: equal items together. */
	private static final class Row {
		private final List<Piece> name;
		private final ItemValue.Result unit;
		private final List<Slot> slots = new ArrayList<>();
		private int count;
		private double total;

		private Row(List<Piece> name, ItemValue.Result unit) {
			this.name = name;
			this.unit = unit;
		}
	}

	private record Valued(int count, ItemValue.Result result, List<Piece> name) {
	}

	private static AbstractContainerScreen<?> shown;
	private static ItemValue.Data usedPrices;
	private static String usedSettings = "";
	private static final Map<ItemStack, Valued> CACHE = new IdentityHashMap<>();
	private static List<Row> rows = List.of();
	private static double total;
	private static int unpriced;
	private static long nextCheck;
	private static float scroll;
	private static float scrollTarget;
	private static boolean pressed;
	/** Where the panel is; width 0 while it isn't drawn. */
	private static int x, y, w, h, listH;

	private ContainerValue() {
	}

	private static boolean applies(AbstractContainerScreen<?> screen) {
		StrayConfig config = StrayConfig.get();
		if (!config.containerValue || !SkyblockLocation.inSkyblock) {
			return false;
		}
		if (!(screen instanceof ContainerScreen)) {
			return screen instanceof InventoryScreen && config.containerValueInventory;
		}
		if (DungeonStats.thaumaturgy(screen)) {
			return false; // its power stones are buttons, not your items
		}
		String title = title(screen);
		return StoragePreview.pageOfTitle(title) >= 0 || CONTAINERS.matcher(title).matches() || MINION.matcher(title).matches();
	}

	private static String title(AbstractContainerScreen<?> screen) {
		return plain(screen.getTitle().getString());
	}

	static String plain(String text) {
		return Text.strip(text).trim();
	}

	// ------------------------------------------------------------------ values

	private static void update(AbstractContainerScreen<?> screen) {
		StrayConfig config = StrayConfig.get();
		ItemValue.Data prices = ItemPrices.get();
		String settings = config.containerValueMode + "|" + config.containerValueNoSoulbound + "|" + config.containerValueNoCosmetics;
		if (screen != shown) {
			shown = screen;
			scroll = scrollTarget = 0;
			CACHE.clear();
			rows = List.of();
			nextCheck = 0;
		}
		if (prices != usedPrices || !settings.equals(usedSettings)) {
			usedPrices = prices;
			usedSettings = settings;
			CACHE.clear();
			nextCheck = 0;
		}
		long now = System.currentTimeMillis();
		if (prices == null || now < nextCheck) {
			return;
		}
		nextCheck = now + CHECK_MS;

		boolean own = screen instanceof InventoryScreen;
		boolean minion = MINION.matcher(title(screen)).matches();
		Map<ItemStack, Valued> kept = new IdentityHashMap<>();
		Map<String, Row> grouped = new LinkedHashMap<>();
		double sum = 0;
		int unknown = 0;
		for (Slot slot : screen.getMenu().slots) {
			if (own != slot.container instanceof Inventory || (minion && slot.getContainerSlot() % 9 == 1)) {
				continue; // a minion's upgrades sit in the second column
			}
			ItemStack stack = slot.getItem();
			if (stack.isEmpty()) {
				continue;
			}
			Valued valued = CACHE.get(stack);
			if (valued == null || valued.count != stack.getCount()) {
				valued = value(prices, stack);
			}
			kept.put(stack, valued);
			if (valued.result == null) {
				continue;
			}
			if (valued.result.total() <= 0) {
				unknown++;
				continue;
			}
			if (valued.result.missingParts()) {
				unknown++; // counted, but for less than it's worth
			}
			long each = Math.round(valued.result.total() / valued.count);
			ItemValue.Result result = valued.result;
			List<Piece> name = valued.name;
			Row row = grouped.computeIfAbsent(name + "|" + each + "|" + result.missingParts(), key -> new Row(name, result));
			row.slots.add(slot);
			row.count += valued.count;
			row.total += result.total();
			sum += result.total();
		}
		CACHE.clear();
		CACHE.putAll(kept);
		List<Row> next = new ArrayList<>(grouped.values());
		next.sort(Comparator.comparingDouble((Row row) -> row.total).reversed());
		rows = next;
		total = sum;
		unpriced = unknown;
	}

	private static Valued value(ItemValue.Data prices, ItemStack stack) {
		Valued nothing = new Valued(stack.getCount(), null, List.of());
		CustomData data = stack.get(DataComponents.CUSTOM_DATA);
		if (data == null || data.isEmpty()) {
			return nothing;
		}
		StrayConfig config = StrayConfig.get();
		JsonObject extra = new Dynamic<>(NbtOps.INSTANCE, data.copyTag()).convert(JsonOps.INSTANCE).getValue().getAsJsonObject();
		JsonObject inner = extra.has("id") ? null : Json.object(extra, "ExtraAttributes");
		if (inner != null) {
			extra = inner;
		}
		boolean soulbound = extra.has("donated_museum");
		String last = "";
		for (Component line : stack.getOrDefault(DataComponents.LORE, ItemLore.EMPTY).lines()) {
			String text = plain(line.getString());
			soulbound |= text.equals("* Soulbound *") || text.equals("* Co-op Soulbound *");
			if (!text.isEmpty()) {
				last = text;
			}
		}
		if (soulbound && config.containerValueNoSoulbound) {
			return nothing;
		}
		String name = plain(stack.getHoverName().getString());
		ItemValue.Result result;
		try {
			result = ItemValue.of(prices, extra, name, last, stack.getCount(), config.containerValueMode, !config.containerValueNoCosmetics);
		} catch (RuntimeException e) {
			// Item data in a shape we don't know: list it as unpriced instead of breaking the menu.
			Stray.LOGGER.warn("Container value: could not read {}", name, e);
			result = new ItemValue.Result(0, List.of(), null, true);
		}
		List<Piece> pieces = pieces(stack.getHoverName());
		if (result != null && result.name() != null) {
			pieces = List.of(new Piece(result.name(), pieces.isEmpty() ? 0 : pieces.getFirst().color()));
		}
		return new Valued(stack.getCount(), result, pieces);
	}

	/** An item's name cut into its colours, from styled text and from old section-sign codes. 0 = no colour set. */
	private static List<Piece> pieces(Component name) {
		List<Piece> out = new ArrayList<>();
		name.visit((style, text) -> {
			int base = color(style);
			int color = base;
			StringBuilder part = new StringBuilder();
			for (int i = 0; i < text.length(); i++) {
				char c = text.charAt(i);
				if (c != '\u00A7' || i + 1 >= text.length()) {
					part.append(c);
					continue;
				}
				ChatFormatting code = ChatFormatting.getByCode(Character.toLowerCase(text.charAt(++i)));
				int next = code == ChatFormatting.RESET ? base : code == null ? 0 : color(Style.EMPTY.applyFormat(code));
				if (code == ChatFormatting.RESET || next != 0) { // bold and the like keep the colour
					addPiece(out, part.toString(), color);
					part.setLength(0);
					color = next;
				}
			}
			addPiece(out, part.toString(), color);
			return Optional.empty();
		}, Style.EMPTY);
		return List.copyOf(out);
	}

	private static int color(Style style) {
		return style.getColor() == null ? 0 : 0xFF000000 | style.getColor().getValue();
	}

	private static void addPiece(List<Piece> out, String text, int color) {
		String shown = out.isEmpty() ? text.stripLeading() : text;
		if (!shown.isEmpty()) {
			out.add(new Piece(shown, color));
		}
	}

	// ------------------------------------------------------------------ drawing

	/** Draws the panel; called while the screen draws, after its slots. */
	public static void extract(AbstractContainerScreen<?> screen, GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
		if (!applies(screen)) {
			w = 0;
			return;
		}
		update(screen);
		boolean overlay = StorageOverlay.handles(screen);
		AbstractContainerScreenAccessor access = (AbstractContainerScreenAccessor) screen;
		int left = overlay ? StorageOverlay.left() : access.stray$leftPos();
		int room = left - 8;
		if (room < MIN_WIDTH) {
			w = 0; // no space beside the container at this GUI scale
			return;
		}
		Theme.refresh();
		Font font = Minecraft.getInstance().font;
		int foot = FOOT + (unpriced > 0 ? 10 : 0);
		int top = overlay ? 10 : access.stray$topPos();
		int maxH = Math.min(overlay ? screen.height - 20 : Math.max(access.stray$imageHeight(), 120), screen.height - top - 4);
		int content = Math.max(1, rows.size()) * ROW;
		listH = Math.max(ROW, Math.min(content, maxH - HEAD - foot));
		w = Math.min(WIDTH, room);
		h = HEAD + listH + foot;
		x = left - w - 4;
		y = top;

		float max = Math.max(0, content - listH);
		scrollTarget = Math.clamp(scrollTarget, 0, max);
		scroll = ease(scroll, scrollTarget);

		GuiDraw.roundedFine(graphics, x, y, w, h, 5, Theme.HUD_WINDOW);
		int inner = w - PAD * 2 - (max > 0 ? BAR + 3 : 0);
		GuiDraw.small(graphics, font, fit(font, "Container value", inner), x + PAD, y + 5, Theme.ACCENT);
		int listY = y + HEAD;
		Row hovered = null;
		if (rows.isEmpty()) {
			String text = usedPrices == null ? "Loading prices" : "Nothing with a price";
			GuiDraw.small(graphics, font, fit(font, text, inner), x + PAD, listY + 2, Theme.MUTED);
		} else if (GuiDraw.scissor(graphics, x, listY, w, listH)) {
			boolean inList = StorageOverlay.in(mouseX, mouseY, x, listY, w, listH);
			for (int i = 0; i < rows.size(); i++) {
				float rowY = listY + i * ROW - scroll;
				if (rowY + ROW <= listY || rowY >= listY + listH) {
					continue;
				}
				Row row = rows.get(i);
				if (inList && mouseY >= rowY && mouseY < rowY + ROW) {
					hovered = row;
					GuiDraw.fill(graphics, x + PAD - 3, rowY, inner + 6, ROW, Theme.HUD_CARD_HOVER);
				}
				String price = coins(row.total);
				float priceW = GuiDraw.smallWidth(font, price);
				String amount = row.count > 1 ? " x" + row.count : "";
				float amountW = amount.isEmpty() ? 0 : GuiDraw.smallWidth(font, amount);
				float end = drawName(graphics, font, row.name, x + PAD, rowY + 2, inner - priceW - amountW - 5);
				if (!amount.isEmpty()) {
					GuiDraw.small(graphics, font, amount, end, rowY + 2, Theme.MUTED);
				}
				GuiDraw.small(graphics, font, price, x + PAD + inner - priceW, rowY + 2, Theme.TEXT);
			}
			GuiDraw.disableScissor(graphics);
		}
		bar(graphics, x + w - PAD - BAR + 2, listY, listH, content, scroll);

		int footY = listY + listH;
		GuiDraw.fill(graphics, x + PAD, footY + 2, w - PAD * 2, 0.5f, Theme.HUD_LINE);
		GuiDraw.small(graphics, font, "Total", x + PAD, footY + 6, Theme.TEXT);
		endingAt(graphics, font, coins(total), x + w - PAD, footY + 6, Theme.ACCENT);
		if (unpriced > 0) {
			String note = unpriced == 1 ? "1 item has no full price" : unpriced + " items have no full price";
			GuiDraw.small(graphics, font, fit(font, note, w - PAD * 2), x + PAD, footY + 16, Theme.MUTED);
		}

		if (hovered != null) {
			if (StrayConfig.get().containerValueOutline && !overlay) {
				outline(graphics, access, hovered);
			}
			breakdown(graphics, font, screen, hovered, mouseX, mouseY);
		}
	}

	/** One frame of a list's scrolling towards where it was scrolled to. */
	static float ease(float scroll, float target) {
		float next = scroll + (target - scroll) * 0.35f;
		return Math.abs(target - next) < 0.5f ? target : next;
	}

	/** The scrollbar of a panel's list; nothing when all of it fits. */
	static void bar(GuiGraphicsExtractor graphics, int barX, int listY, int listH, int content, float scroll) {
		float max = content - listH;
		if (max > 0) {
			float knob = Math.max(10, listH * listH / (float) content);
			GuiDraw.fill(graphics, barX, listY, BAR, listH, Theme.HUD_TRACK);
			GuiDraw.fill(graphics, barX, listY + (listH - knob) * (scroll / max), BAR, knob, Theme.ACCENT);
		}
	}

	/** A small text that ends at {@code right}. */
	static void endingAt(GuiGraphicsExtractor graphics, Font font, String text, float right, float y, int color) {
		GuiDraw.small(graphics, font, text, right - GuiDraw.smallWidth(font, text), y, color);
	}

	/** A label on the left, cut where it would reach the value, and the value on the right. */
	static void line(GuiGraphicsExtractor graphics, Font font, String label, int labelColor, String value, int valueColor, float x, float y, int width) {
		GuiDraw.small(graphics, font, fit(font, label, width - GuiDraw.smallWidth(font, value) - 4), x, y, labelColor);
		endingAt(graphics, font, value, x + width, y, valueColor);
	}

	private static void outline(GuiGraphicsExtractor graphics, AbstractContainerScreenAccessor access, Row row) {
		for (Slot slot : row.slots) {
			int sx = access.stray$leftPos() + slot.x;
			int sy = access.stray$topPos() + slot.y;
			GuiDraw.fill(graphics, sx - 1, sy - 1, 18, 1, Theme.ACCENT);
			GuiDraw.fill(graphics, sx - 1, sy + 16, 18, 1, Theme.ACCENT);
			GuiDraw.fill(graphics, sx - 1, sy, 1, 16, Theme.ACCENT);
			GuiDraw.fill(graphics, sx + 16, sy, 1, 16, Theme.ACCENT);
		}
	}

	/** What one of the row's items is worth, part by part, next to the mouse. */
	private static void breakdown(GuiGraphicsExtractor graphics, Font font, AbstractContainerScreen<?> screen, Row row, int mouseX, int mouseY) {
		List<ItemValue.Part> parts = row.unit.parts();
		float nameW = nameWidth(font, row.name);
		float priceW = GuiDraw.smallWidth(font, coins(row.unit.total()));
		float partW = GuiDraw.smallWidth(font, "Total");
		for (ItemValue.Part part : parts) {
			partW = Math.max(partW, GuiDraw.smallWidth(font, part.name()));
			priceW = Math.max(priceW, GuiDraw.smallWidth(font, partPrice(part)));
		}
		int boxW = (int) Math.ceil(Math.max(nameW, partW + priceW + 12)) + PAD * 2;
		int boxH = 15 + parts.size() * 10 + 15;
		int boxX = Math.max(2, Math.min(mouseX + 10, screen.width - boxW - 2));
		int boxY = Math.max(2, Math.min(mouseY + 8, screen.height - boxH - 2));
		GuiDraw.roundedFine(graphics, boxX, boxY, boxW, boxH, 5, Theme.withAlpha(Theme.HUD_WINDOW, 0xF8));
		drawName(graphics, font, row.name, boxX + PAD, boxY + 5, nameW);
		float lineY = boxY + 16;
		for (ItemValue.Part part : parts) {
			GuiDraw.small(graphics, font, part.name(), boxX + PAD, lineY, Theme.MUTED);
			endingAt(graphics, font, partPrice(part), boxX + boxW - PAD, lineY, part.known() ? Theme.TEXT : Theme.MUTED);
			lineY += 10;
		}
		GuiDraw.fill(graphics, boxX + PAD, lineY, boxW - PAD * 2, 0.5f, Theme.HUD_LINE);
		GuiDraw.small(graphics, font, "Total", boxX + PAD, lineY + 3, Theme.TEXT);
		endingAt(graphics, font, coins(row.unit.total()), boxX + boxW - PAD, lineY + 3, Theme.ACCENT);
	}

	private static float nameWidth(Font font, List<Piece> name) {
		float width = 0;
		for (Piece piece : name) {
			width += GuiDraw.smallWidth(font, piece.text());
		}
		return width;
	}

	/** Draws a name in its colours, cut to {@code max}; returns where it ends. */
	private static float drawName(GuiGraphicsExtractor graphics, Font font, List<Piece> name, float nameX, float nameY, float max) {
		boolean cut = nameWidth(font, name) > max;
		float dots = cut ? GuiDraw.smallWidth(font, "..") : 0;
		float at = nameX;
		for (Piece piece : name) {
			int color = piece.color() == 0 ? Theme.TEXT : piece.color();
			float left = nameX + max - at;
			int width = GuiDraw.smallWidth(font, piece.text());
			if (cut && width > left - dots) {
				// the piece that no longer fits: it ends in dots, the rest is left out
				String shown = piece.text();
				while (!shown.isEmpty() && GuiDraw.smallWidth(font, shown + "..") > left) {
					shown = shown.substring(0, shown.length() - 1);
				}
				shown += "..";
				GuiDraw.small(graphics, font, shown, at, nameY, color);
				return at + GuiDraw.smallWidth(font, shown);
			}
			GuiDraw.small(graphics, font, piece.text(), at, nameY, color);
			at += width;
		}
		return at;
	}

	private static String partPrice(ItemValue.Part part) {
		return part.known() ? coins(part.price()) : "no price";
	}

	static String coins(double value) {
		double size = Math.abs(value);
		if (size >= 999_950_000) {
			return String.format(Locale.ROOT, "%.2fB", value / 1e9);
		}
		if (size >= 999_950) {
			return String.format(Locale.ROOT, "%.1fM", value / 1e6);
		}
		if (size >= 1_000) {
			return String.format(Locale.ROOT, "%.1fk", value / 1e3);
		}
		return String.format(Locale.ROOT, "%.0f", value);
	}

	public static String fit(Font font, String text, int width) {
		return GuiDraw.ellipsize(font, text, width, true);
	}

	// ------------------------------------------------------------------ mouse

	private static boolean over(AbstractContainerScreen<?> screen, double mouseX, double mouseY) {
		return w > 0 && screen == shown && applies(screen) && StorageOverlay.in(mouseX, mouseY, x, y, w, h);
	}

	public static boolean mouseScrolled(AbstractContainerScreen<?> screen, double mouseX, double mouseY, double amount) {
		if (!over(screen, mouseX, mouseY)) {
			return false;
		}
		scrollTarget -= (float) amount * ROW * 2;
		return true;
	}

	/** The panel lies outside the container: without this, a click on it would throw the held item. */
	public static boolean mouseClicked(AbstractContainerScreen<?> screen, double mouseX, double mouseY) {
		pressed = over(screen, mouseX, mouseY);
		return pressed;
	}

	/** The release of a press on the panel; any other release is the menu's own. */
	public static boolean mouseReleased() {
		boolean ours = pressed;
		pressed = false;
		return ours;
	}
}
