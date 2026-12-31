package dev.stray.client.menu;

import dev.stray.client.config.StrayConfig;
import dev.stray.client.item.StoragePreview;
import dev.stray.client.location.SkyblockLocation;
import dev.stray.client.render.GuiDraw;
import dev.stray.client.ui.SignatureLook;
import dev.stray.client.ui.Theme;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.item.DyeColor;

/**
 * Storage overlay: opening /storage, an ender chest page or a backpack shows every storage page
 * at once in one scrollable window that looks like the themed GUIs. The open page can be used like the normal
 * menu; clicking another page opens it. Pages show what they held when last opened. Optionally
 * the open page also shows big in the middle of the screen, over the dimmed list.
 * Beside the inventory are the slots of the storage menu itself, to open a page with one click
 * and, while that menu is open, to put backpacks in and take them out.
 */
public final class StorageOverlay {
	private static final int PAGES = 27;
	private static final int SLOT = 18;
	private static final int PAD = 6;
	private static final int GAP = 6;
	private static final int HEAD = 13;
	private static final int PAGE_W = 9 * SLOT + PAD * 2;
	private static final int SCROLLBAR = 4;

	/** Pages the /storage overview showed as unlocked (null until seen this session). */
	private static boolean[] unlocked;
	private static float scroll;
	private static float scrollTarget;
	private static int contentHeight;
	private static int centerOn = -1;
	private static AbstractContainerScreen<?> lastScreen;

	/** Layout of the frame being drawn, reused by clicks. */
	private static int winX, winY, winW, winH, viewX, viewY, viewW, viewH, columns, invX, invY;
	private static final int INV_W = 9 * SLOT + PAD * 2;
	private static final int INV_H = 4 * SLOT + 4 + PAD * 2;
	/** The storage menu's slots: left edge of their panel, or -1 while not shown. */
	private static int slotsX = -1;
	/** What the storage menu showed for each page when last open (null until seen this session). */
	private static ItemStack[] menuItems;

	private static final float BIG_SCALE = 2f;
	private static final long BIG_MS = 160L;
	/** The open page shown big, as last drawn; used by clicks. */
	private static boolean bigShown;
	private static float bigX, bigY, bigScale;
	private static int bigH;
	/** Page the big view is for, when it opened, and whether it was clicked away. */
	private static int bigPage = -1;
	private static long bigSince;
	private static boolean bigDismissed;

	private StorageOverlay() {
	}

	/** Debug line in the game log, for working out why the overlay misbehaves on someone's setup. */
	public static void debug(String message, Object... args) {
		StringBuilder out = new StringBuilder("[Storage overlay] ");
		int from = 0;
		int arg = 0;
		for (int at = message.indexOf("{}"); at >= 0; at = message.indexOf("{}", from)) {
			out.append(message, from, at).append(arg < args.length ? String.valueOf(args[arg++]) : "{}");
			from = at + 2;
		}
		out.append(message.substring(from));
		dev.stray.Stray.LOGGER.info(out.toString());
	}

	/** Whether a title looks like a storage menu at all (for logging why one was not taken over). */
	private static boolean storageLike(String title) {
		String lower = title.toLowerCase(java.util.Locale.ROOT);
		return lower.contains("ender chest") || lower.contains("backpack") || lower.contains("storage");
	}

	/** Why a storage-looking container is or isn't taken over, as one log line. */
	public static String why(AbstractContainerScreen<?> screen) {
		String title = screen.getTitle().getString();
		StringBuilder raw = new StringBuilder();
		for (char c : title.toCharArray()) {
			raw.append(c < 0x20 || c > 0x7E ? String.format("\\u%04x", (int) c) : String.valueOf(c));
		}
		return "title='" + raw + "' class=" + screen.getClass().getName() + " enabled=" + StrayConfig.get().storageOverlay
			+ " inSkyblock=" + SkyblockLocation.inSkyblock + " chestScreen=" + (screen instanceof ContainerScreen)
			+ " overview=" + StoragePreview.isOverview(title) + " page=" + StoragePreview.pageOfTitle(title)
			+ " slots=" + screen.getMenu().slots.size() + " handled=" + handles(screen);
	}

	private static Object lastSeen;

	/** Whether this container is a storage menu the overlay takes over. */
	public static boolean handles(AbstractContainerScreen<?> screen) {
		if (!StrayConfig.get().storageOverlay || !SkyblockLocation.inSkyblock || !(screen instanceof ContainerScreen)) {
			return false;
		}
		String title = screen.getTitle().getString();
		return StoragePreview.isOverview(title) || StoragePreview.pageOfTitle(title) >= 0;
	}

	/** Left edge of the overlay's window. */
	static int left() {
		int left = Math.min(winX, invX);
		return slotsX < 0 ? left : Math.min(left, slotsX);
	}

	private static int activePage(AbstractContainerScreen<?> screen) {
		return StoragePreview.pageOfTitle(screen.getTitle().getString());
	}

	private static int chestEnd(AbstractContainerMenu menu) {
		return Math.max(0, menu.slots.size() - 36);
	}

	/** Pages to list: unlocked ones (from the overview) plus any with saved contents. */
	private static List<Integer> pages(int active) {
		List<Integer> list = new ArrayList<>();
		for (int i = 0; i < PAGES; i++) {
			boolean known = unlocked != null ? unlocked[i] : false;
			if (known || i == active || StoragePreview.contents(i) != null) {
				list.add(i);
			}
		}
		return list;
	}

	private static void readOverview(AbstractContainerScreen<?> screen) {
		AbstractContainerMenu menu = screen.getMenu();
		boolean[] seen = new boolean[PAGES];
		ItemStack[] items = new ItemStack[PAGES];
		boolean any = false;
		int end = chestEnd(menu);
		for (int slot = 0; slot < end; slot++) {
			int page = slot >= 9 && slot < 18 ? slot - 9 : slot >= 27 && slot < 45 ? slot - 18 : -1;
			if (page < 0) {
				continue;
			}
			ItemStack stack = menu.slots.get(slot).getItem();
			seen[page] = !stack.isEmpty() && !lockedMarker(stack);
			items[page] = stack.copy();
			any |= !stack.isEmpty();
		}
		if (any) { // not while the menu is still filling
			menuItems = items;
		}
		unlocked = seen;
	}

	private static boolean lockedMarker(ItemStack stack) {
		return stack.is(Blocks.STAINED_GLASS_PANE.pick(DyeColor.RED).asItem())
			|| stack.is(Blocks.STAINED_GLASS_PANE.pick(DyeColor.BROWN).asItem())
			|| stack.getHoverName().getString().toLowerCase(java.util.Locale.ROOT).matches(".*\\b(locked|empty)\\b.*");
	}

	private static String defaultName(int page) {
		return page < 9 ? "Ender Chest " + (page + 1) : "Backpack " + (page - 8);
	}

	private static String name(int page) {
		String custom = StrayConfig.get().storageNames.get(Integer.toString(page));
		return custom == null || custom.isBlank() ? defaultName(page) : custom;
	}

	/** Page whose name is being edited, or -1. */
	private static int renaming = -1;
	private static String draft = "";
	private static final dev.stray.client.ui.TextKeys.Field NAME_FIELD = new dev.stray.client.ui.TextKeys.Field(
		"storage-name", () -> draft, value -> draft = value, 32);

	private static void startRename(int page) {
		renaming = page;
		draft = name(page);
		dev.stray.client.ui.TextKeys.clear();
		//? if >=26.3 {
		// SDL only sends typed characters while text input is started.
		Minecraft.getInstance().textInputManager().startTextInput(NAME_FIELD);
		//?}
	}

	private static void finishRename(boolean save) {
		if (renaming < 0) {
			return;
		}
		if (save) {
			String value = draft.strip();
			if (value.isEmpty() || value.equals(defaultName(renaming))) {
				StrayConfig.get().storageNames.remove(Integer.toString(renaming));
			} else {
				StrayConfig.get().storageNames.put(Integer.toString(renaming), value);
			}
			StrayConfig.get().save();
		}
		renaming = -1;
		draft = "";
		dev.stray.client.ui.TextKeys.clear();
		//? if >=26.3 {
		Minecraft.getInstance().textInputManager().stopTextInput(NAME_FIELD);
		//?}
	}

	/** Typed text while renaming a page. */
	public static boolean charTyped(String typed) {
		if (renaming < 0) {
			return false;
		}
		dev.stray.client.ui.TextKeys.type(typed, NAME_FIELD);
		return true;
	}

	private static String fit(Font font, String text, int width) {
		if (font.width(text) <= width) {
			return text;
		}
		String cut = text;
		while (!cut.isEmpty() && font.width(cut + "...") > width) {
			cut = cut.substring(0, cut.length() - 1);
		}
		return cut + "...";
	}

	/** Rows of slots a page shows. */
	private static int rows(int page, int active, AbstractContainerMenu menu) {
		if (page == active) {
			return Math.max(1, (chestEnd(menu) - 9) / 9);
		}
		List<ItemStack> items = StoragePreview.contents(page);
		return items == null ? 0 : Math.max(1, (items.size() + 8) / 9);
	}

	private static int pageHeight(int rows) {
		return rows == 0 ? HEAD + 14 : HEAD + rows * SLOT + PAD;
	}

	private static void layout(int width, int height) {
		int cols = Math.max(1, StrayConfig.get().storageOverlayColumns);
		while (cols > 1 && cols * PAGE_W + (cols - 1) * GAP + PAD * 2 + SCROLLBAR + 4 > width - 16) {
			cols--;
		}
		columns = cols;
		viewW = cols * PAGE_W + (cols - 1) * GAP;
		winW = viewW + PAD * 2 + SCROLLBAR + 4;
		int invH = 4 * SLOT + 4 + PAD * 2;
		winH = Math.max(80, Math.min(height - invH - 24, 340));
		winX = (width - winW) / 2;
		winY = Math.max(6, (height - winH - invH - 6) / 2);
		viewX = winX + PAD;
		viewY = winY + PAD;
		viewH = winH - PAD * 2;
		invX = (width - INV_W) / 2;
		slotsX = -1;
		int both = INV_W * 2 + GAP;
		if (StrayConfig.get().storageOverlaySlots && both <= width - 8) {
			// The inventory stays in the middle if there is room beside it.
			slotsX = invX - GAP - INV_W;
			if (slotsX < 4) {
				slotsX = (width - both) / 2;
				invX = slotsX + INV_W + GAP;
			}
		}
		invY = winY + winH + 6;
	}

	/** Calls back for every listed page with its box; returns the total height. */
	private interface PageVisitor {
		void visit(int page, int x, int y, int rows);
	}

	private static int eachPage(List<Integer> list, int active, AbstractContainerMenu menu, PageVisitor visitor) {
		int y = 0;
		for (int start = 0; start < list.size(); start += columns) {
			int rowH = 0;
			for (int c = 0; c < columns && start + c < list.size(); c++) {
				int page = list.get(start + c);
				int rows = rows(page, active, menu);
				rowH = Math.max(rowH, pageHeight(rows));
				if (visitor != null) {
					visitor.visit(page, viewX + c * (PAGE_W + GAP), viewY + y - Math.round(scroll), rows);
				}
			}
			y += rowH + GAP;
		}
		return Math.max(0, y - GAP);
	}

	/** Works out where the big page is this frame: it grows from its place in the list to the middle. */
	private static void layoutBig(AbstractContainerScreen<?> screen, List<Integer> list, int active) {
		if (active != bigPage) {
			bigPage = active;
			bigSince = System.currentTimeMillis();
			bigDismissed = false;
		}
		bigShown = StrayConfig.get().storageOverlayBigPage && active >= 0 && !bigDismissed;
		if (!bigShown) {
			return;
		}
		AbstractContainerMenu menu = screen.getMenu();
		bigH = pageHeight(rows(active, active, menu));
		float room = invY - 6 - 6;
		float fit = Math.min(BIG_SCALE, Math.min(room / bigH, (screen.width - 16f) / PAGE_W));
		// Whole screen pixels per pixel of the page, so items stay crisp.
		float gui = Math.max(1, Minecraft.getInstance().getWindow().getGuiScale());
		float target = Math.max(1f, (float) Math.floor(fit * gui) / gui);
		float toX = Math.round((screen.width - PAGE_W * target) / 2f);
		float toY = Math.round(Math.max(6f, Math.min((screen.height - bigH * target) / 2f, invY - 6 - bigH * target)));
		float t = Math.min(1f, (System.currentTimeMillis() - bigSince) / (float) BIG_MS);
		float ease = 1f - (1f - t) * (1f - t) * (1f - t);
		float[] from = {toX, toY};
		eachPage(list, active, menu, (page, x, y, rows) -> {
			if (page == active) {
				from[0] = x;
				from[1] = Math.max(viewY - bigH, Math.min(viewY + viewH, y));
			}
		});
		bigScale = 1f + (target - 1f) * ease;
		bigX = from[0] + (toX - from[0]) * ease;
		bigY = from[1] + (toY - from[1]) * ease;
	}

	private static boolean inBig(double mx, double my) {
		return bigShown && mx >= bigX && mx < bigX + PAGE_W * bigScale && my >= bigY && my < bigY + bigH * bigScale;
	}

	/** One page: its name and its slots. Returns the hovered item, or null. */
	private static ItemStack drawPage(GuiGraphicsExtractor graphics, Font font, AbstractContainerMenu menu, int page, boolean isActive,
			int x, int y, int rows, double mx, double my, boolean canRename, boolean inList) {
		int h = pageHeight(rows);
		boolean over = in(mx, my, x, y, PAGE_W, h);
		// Only an edge, no fill: the slots sit on the window itself, like in a themed chest.
		if (over && !isActive) {
			GuiDraw.roundedFine(graphics, x, y, PAGE_W, h, SignatureLook.CONTROL_R, 0x0AFFFFFF);
		}
		// Square corners get plain lines: at GUI scale 1 a 1 px radius loses three of the sides.
		int edge = isActive ? SignatureLook.accent() : over ? SignatureLook.LINE_HOT : SignatureLook.LINE;
		if (SignatureLook.CONTROL_R < 2f) {
			GuiDraw.hairline(graphics, x, y, PAGE_W, h, 0f, edge);
		} else {
			float[] box = GuiDraw.snap(graphics, x, y, PAGE_W, h);
			dev.stray.client.render.RoundRect.outline(graphics, box[0], box[1], box[2], box[3], SignatureLook.CONTROL_R, edge, edge);
		}
		if (page == renaming && canRename) {
			SignatureLook.field(graphics, x + PAD - 3, y + 1, PAGE_W - PAD * 2 + 6, HEAD - 1, false, true);
			dev.stray.client.ui.TextKeys.mark(graphics, NAME_FIELD.key(), x + PAD - 3, y + 1, PAGE_W - PAD * 2 + 6, HEAD - 1);
			String shown = dev.stray.client.ui.TextKeys.shown(NAME_FIELD.key(), draft, true);
			int room = PAGE_W - PAD * 2;
			while (shown.length() > 1 && GuiDraw.smallWidth(font, shown) > room) {
				shown = shown.substring(1); // keep the end (where typing happens) in view
			}
			GuiDraw.small(graphics, font, shown, x + PAD, y + 3, SignatureLook.TEXT);
		} else {
			boolean overName = in(mx, my, x, y, PAGE_W, HEAD);
			// The game's font, like the title of a themed chest.
			GuiDraw.text(graphics, font, fit(font, name(page), PAGE_W - PAD * 2 - 10), x + PAD, y + 4,
				isActive ? SignatureLook.accent() : over ? SignatureLook.TEXT : SignatureLook.MUTED, false);
			if (overName) {
				GuiDraw.small(graphics, font, "\u270E", x + PAGE_W - PAD - 6, y + 3, SignatureLook.MUTED);
			}
		}
		if (rows == 0) {
			GuiDraw.text(graphics, font, "Click to load", x + PAD, y + HEAD + 1, SignatureLook.MUTED, false);
			return null;
		}
		ItemStack hovered = null;
		List<ItemStack> saved = isActive ? null : StoragePreview.contents(page);
		// Rows scrolled out of the list are left out (the big page has its own place, so all of it shows).
		int from = 0;
		int to = rows;
		if (inList) {
			from = Math.max(0, Math.floorDiv(viewY - y - HEAD, SLOT));
			to = Math.min(rows, Math.floorDiv(viewY + viewH - y - HEAD - 1, SLOT) + 1);
			if (to <= from) {
				return null;
			}
		}
		int[] slots = new int[(to - from) * 9 * 2];
		for (int i = from * 9; i < to * 9; i++) {
			slots[(i - from * 9) * 2] = x + PAD + (i % 9) * SLOT;
			slots[(i - from * 9) * 2 + 1] = y + HEAD + (i / 9) * SLOT;
		}
		drawSlots(graphics, slots);
		Stacks stacks = stacks(slots);
		for (int i = from * 9; i < to * 9; i++) {
			int cell = i - from * 9;
			int sx = slots[cell * 2];
			int sy = slots[cell * 2 + 1];
			ItemStack stack;
			if (isActive) {
				int index = 9 + i;
				stack = index < chestEnd(menu) ? menu.slots.get(index).getItem() : ItemStack.EMPTY;
			} else {
				stack = saved != null && i < saved.size() ? saved.get(i) : ItemStack.EMPTY;
			}
			boolean slotOver = in(mx, my, sx, sy, SLOT, SLOT);
			stacks.items[cell] = stack;
			if (slotOver) {
				stacks.over = cell;
				if (!stack.isEmpty()) {
					hovered = stack;
				}
			}
		}
		return hovered;
	}

	public static void render(AbstractContainerScreen<?> screen, GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
		Minecraft client = Minecraft.getInstance();
		Font font = client.font;
		AbstractContainerMenu menu = screen.getMenu();
		String title = screen.getTitle().getString();
		if (StoragePreview.isOverview(title)) {
			readOverview(screen);
		}
		int active = activePage(screen);
		boolean fresh = screen != lastScreen;
		if (fresh) {
			if (lastScreen == null) {
				centerOn = active;
			}
			lastScreen = screen;
		}
		layout(screen.width, screen.height);
		List<Integer> list = pages(active);
		if (fresh) {
			debug("showing: {} | active page {} | pages {} | screen {}x{} guiScale {} | window {},{} {}x{} view {},{} {}x{} cols {} | inventory at {},{}",
				why(screen), active, list, screen.width, screen.height, client.getWindow().getGuiScale(),
				winX, winY, winW, winH, viewX, viewY, viewW, viewH, columns, invX, invY);
		}

		waiting.clear();
		nextTurn();
		Theme.refresh();
		SignatureLook.window(graphics, invX, invY, INV_W, INV_H, 1f);
		if (slotsX >= 0) {
			SignatureLook.window(graphics, slotsX, invY, INV_W, INV_H, 1f);
		}
		SignatureLook.window(graphics, winX, winY, winW, winH, 1f);

		contentHeight = eachPage(list, active, menu, null);
		if (centerOn >= 0) {
			int want = centerOn;
			centerOn = -1;
			int[] found = {-1};
			float old = scroll;
			scroll = 0;
			eachPage(list, active, menu, (page, x, y, rows) -> {
				if (page == want) {
					found[0] = y - viewY;
				}
			});
			scroll = old;
			if (found[0] >= 0) {
				scrollTarget = scroll = found[0];
			}
		}
		float max = Math.max(0, contentHeight - viewH);
		scrollTarget = Math.max(0, Math.min(max, scrollTarget));
		scroll += (scrollTarget - scroll) * 0.35f;
		if (Math.abs(scrollTarget - scroll) < 0.5f) {
			scroll = scrollTarget;
		}

		layoutBig(screen, list, active);
		boolean overBig = inBig(mouseX, mouseY);
		boolean overList = !overBig && inView(mouseX, mouseY);
		double listX = overList ? mouseX : -1e6;
		double listY = overList ? mouseY : -1e6;

		ItemStack[] hover = {null};
		graphics.enableScissor(viewX - 1, viewY, viewX + viewW + 1, viewY + viewH);
		if (list.isEmpty()) {
			GuiDraw.text(graphics, font, "Open /storage once to list your pages", viewX + 4, viewY + 4, SignatureLook.MUTED, false);
		}
		eachPage(list, active, menu, (page, x, y, rows) -> {
			int h = pageHeight(rows);
			if (y + h < viewY || y > viewY + viewH) {
				return;
			}
			ItemStack hovered = drawPage(graphics, font, menu, page, page == active, x, y, rows, listX, listY, !bigShown, true);
			if (hovered != null) {
				hover[0] = hovered;
			}
		});
		drawStacks(graphics, font);
		graphics.disableScissor();

		if (max > 0) {
			int barX = viewX + viewW + 4;
			GuiDraw.roundedFine(graphics, barX, viewY, SCROLLBAR, viewH, SCROLLBAR / 2f, SignatureLook.TRACK);
			float knobH = Math.max(16, viewH * viewH / (float) contentHeight);
			float knobY = viewY + (viewH - knobH) * (scroll / max);
			GuiDraw.roundedFine(graphics, barX, knobY, SCROLLBAR, knobH, SCROLLBAR / 2f, SignatureLook.accent());
		}

		if (bigShown) {
			graphics.nextStratum(); // over the list's items
			GuiDraw.roundedFine(graphics, winX, winY, winW, winH, SignatureLook.WINDOW_R, 0x90000000);
		}

		// Player inventory.
		if (client.player != null) {
			Inventory inventory = client.player.getInventory();
			int[] slots = new int[36 * 2];
			for (int i = 0; i < 36; i++) {
				System.arraycopy(invSlot(i), 0, slots, i * 2, 2);
			}
			drawSlots(graphics, slots);
			Stacks stacks = stacks(slots);
			for (int i = 0; i < 36; i++) {
				int[] pos = invSlot(i);
				ItemStack stack = inventory.getItem(i);
				boolean over = !overBig && in(mouseX, mouseY, pos[0], pos[1], SLOT, SLOT);
				stacks.items[i] = stack;
				if (over) {
					stacks.over = i;
					if (!stack.isEmpty()) {
						hover[0] = stack;
					}
				}
			}
		}

		ItemStack inMenu = drawMenuSlots(graphics, font, menu, active, overBig ? -1e6 : mouseX, overBig ? -1e6 : mouseY);
		if (inMenu != null) {
			hover[0] = inMenu;
		}
		drawStacks(graphics, font);

		if (bigShown) {
			graphics.nextStratum();
			graphics.pose().pushMatrix();
			graphics.pose().translate(bigX, bigY);
			graphics.pose().scale(bigScale, bigScale);
			float units = GuiDraw.exactUnits;
			GuiDraw.exactUnits = bigScale; // sharp text at this size
			try {
				SignatureLook.window(graphics, 0, 0, PAGE_W, bigH, 1f);
				ItemStack hovered = drawPage(graphics, font, menu, active, true, 0, 0, rows(active, active, menu),
					(mouseX - bigX) / bigScale, (mouseY - bigY) / bigScale, true, false);
				drawStacks(graphics, font);
				if (hovered != null) {
					hover[0] = hovered;
				}
			} finally {
				GuiDraw.exactUnits = units;
				graphics.pose().popMatrix();
			}
			graphics.nextStratum();
		}

		ItemStack carried = menu.getCarried();
		if (!carried.isEmpty()) {
			graphics.item(carried, mouseX - 8, mouseY - 8);
			graphics.itemDecorations(font, carried, mouseX - 8, mouseY - 8);
		} else if (hover[0] != null) {
			graphics.setTooltipForNextFrame(font, hover[0], mouseX, mouseY);
		}
	}

	/** Where page {@code page} is in the storage menu. */
	private static int menuSlot(int page) {
		return page < 9 ? page + 9 : page + 18;
	}

	/** Screen position of a page's slot in the panel: ender chests in the first row, backpacks below. */
	private static int[] menuSlotPos(int page) {
		return new int[] {slotsX + PAD + (page % 9) * SLOT, invY + HEAD + 2 + (page / 9) * SLOT + (page < 9 ? 0 : 4)};
	}

	/** The page whose slot in the panel is under the mouse, or -1. */
	private static int menuPageAt(double mx, double my) {
		if (slotsX < 0 || inBig(mx, my)) {
			return -1;
		}
		for (int page = 0; page < PAGES; page++) {
			int[] pos = menuSlotPos(page);
			if (in(mx, my, pos[0], pos[1], SLOT, SLOT)) {
				return page;
			}
		}
		return -1;
	}

	/** The storage menu's slots; returns the hovered item, or null. */
	private static ItemStack drawMenuSlots(GuiGraphicsExtractor graphics, Font font, AbstractContainerMenu menu, int active, double mx, double my) {
		if (slotsX < 0) {
			return null;
		}
		int over = menuPageAt(mx, my);
		GuiDraw.text(graphics, font, over < 0 ? "Storage" : fit(font, name(over), INV_W - PAD * 2), slotsX + PAD, invY + 5, over < 0 ? SignatureLook.MUTED : SignatureLook.accent(), false);
		ItemStack hovered = null;
		int[] slots = new int[PAGES * 2];
		for (int page = 0; page < PAGES; page++) {
			System.arraycopy(menuSlotPos(page), 0, slots, page * 2, 2);
		}
		drawSlots(graphics, slots);
		Stacks stacks = stacks(slots);
		for (int page = 0; page < PAGES; page++) {
			int[] pos = menuSlotPos(page);
			if (page == active) {
				GuiDraw.hairline(graphics, pos[0] + 1, pos[1] + 1, SLOT - 2, SLOT - 2, SignatureLook.CONTROL_R, SignatureLook.accent());
			}
			ItemStack stack = menuItem(menu, active, page);
			if (stack.isEmpty()) {
				String number = Integer.toString(page < 9 ? page + 1 : page - 8);
				GuiDraw.small(graphics, font, number, pos[0] + (SLOT - GuiDraw.smallWidth(font, number)) / 2f, pos[1] + 5, SignatureLook.MUTED);
			}
			stacks.items[page] = stack;
			if (page == over) {
				stacks.over = page;
				if (!stack.isEmpty()) {
					hovered = stack;
				}
			}
		}
		return hovered;
	}

	/** A page's item in the storage menu: the real one while that is open, else as last seen. */
	private static ItemStack menuItem(AbstractContainerMenu menu, int active, int page) {
		if (active < 0) {
			int slot = menuSlot(page);
			return slot < chestEnd(menu) ? menu.slots.get(slot).getItem() : ItemStack.EMPTY;
		}
		return menuItems == null || menuItems[page] == null ? ItemStack.EMPTY : menuItems[page];
	}

	/**
	 * In the storage menu a click goes to the real slot (open, put in, take out). From a page only
	 * opening another works directly; for the rest it goes to the storage menu first.
	 */
	private static void clickMenuSlot(AbstractContainerScreen<?> screen, int page, int button, boolean shift) {
		AbstractContainerMenu menu = screen.getMenu();
		int active = activePage(screen);
		if (active < 0) {
			int slot = menuSlot(page);
			if (slot < chestEnd(menu) && button < 2) {
				click(screen, menu.slots.get(slot), button, shift ? ContainerInput.QUICK_MOVE : ContainerInput.PICKUP);
			}
			return;
		}
		ItemStack seen = menuItem(menu, active, page);
		boolean there = seen.isEmpty() ? StoragePreview.contents(page) != null : !lockedMarker(seen);
		if (button == 0 && there) {
			if (page != active) {
				openPage(page);
			}
		} else if (button < 2 && Minecraft.getInstance().player != null) {
			debug("slot of page {} clicked: sending /storage", page);
			Minecraft.getInstance().player.connection.sendCommand("storage");
		}
	}

	private static void openPage(int page) {
		if (Minecraft.getInstance().player == null) {
			return;
		}
		String command = page < 9 ? "enderchest " + (page + 1) : "backpack " + (page - 8);
		debug("page {} clicked: sending /{}", page, command);
		Minecraft.getInstance().player.connection.sendCommand(command);
	}

	/** Empty slots as the themed GUIs draw them: 16 px cards with a gap around them. {@code slots}: x and y of each. */
	private static void drawSlots(GuiGraphicsExtractor graphics, int[] slots) {
		int[] cards = new int[slots.length];
		for (int i = 0; i < slots.length; i++) {
			cards[i] = slots[i] + 1;
		}
		dev.stray.client.render.RoundRect.cards(graphics, cards, SLOT - 2, SignatureLook.CONTROL_R, SignatureLook.RAISED, SignatureLook.LINE);
	}

	/** Items waiting for {@link #drawStacks}: one group per page, with the x and y of each slot. */
	private static final class Stacks {
		private final int[] slots;
		private final ItemStack[] items;
		/** The slot under the mouse, or -1. */
		private int over = -1;

		private Stacks(int[] slots) {
			this.slots = slots;
			this.items = new ItemStack[slots.length / 2];
		}
	}

	/** Enchanted items are drawn again about 30 times a second here, in this many turns spread over the frames. */
	private static final int TURNS = 16;
	private static final long TURN_NANOS = 1_000_000_000L / 30L / TURNS;
	private static boolean takingTurns;
	private static long turn;
	/** How many turns came up since the last frame. */
	private static long turnsDue;

	private static void nextTurn() {
		long now = System.nanoTime() / TURN_NANOS;
		turnsDue = takingTurns ? now - turn : TURNS;
		turn = now;
		takingTurns = true;
	}

	/** Whether an animated item's cached icon is due to be drawn again; always while the overlay is closed. */
	public static boolean animateNow(Object item) {
		return !takingTurns || Math.floorMod(turn - item.hashCode(), (long) TURNS) < turnsDue;
	}

	private static final List<Stacks> waiting = new ArrayList<>();

	private static Stacks stacks(int[] slots) {
		Stacks group = new Stacks(slots);
		waiting.add(group);
		return group;
	}

	/**
	 * Draws the waiting items, then everything on top of them. The GUI compares each item with all
	 * others in its layer to see if they overlap, so every group gets layers of its own; keeping
	 * items and what's on them apart still lets the GPU draw each kind in one go.
	 */
	private static void drawStacks(GuiGraphicsExtractor graphics, Font font) {
		for (Stacks group : waiting) {
			graphics.nextStratum();
			for (int i = 0; i < group.items.length; i++) {
				ItemStack stack = group.items[i];
				if (stack != null && !stack.isEmpty()) {
					graphics.item(stack, group.slots[i * 2] + 1, group.slots[i * 2 + 1] + 1);
				}
			}
		}
		for (Stacks group : waiting) {
			graphics.nextStratum();
			for (int i = 0; i < group.items.length; i++) {
				int sx = group.slots[i * 2] + 1;
				int sy = group.slots[i * 2 + 1] + 1;
				ItemStack stack = group.items[i];
				if (stack != null && !stack.isEmpty()) {
					graphics.itemDecorations(font, stack, sx, sy);
				}
				if (i == group.over) {
					GuiDraw.roundedFine(graphics, sx, sy, SLOT - 2, SLOT - 2, SignatureLook.CONTROL_R, 0x1EFFFFFF);
					GuiDraw.hairline(graphics, sx, sy, SLOT - 2, SLOT - 2, SignatureLook.CONTROL_R, SignatureLook.accent());
				}
			}
		}
		waiting.clear();
	}

	/** Screen position of player inventory slot i (0-8 hotbar, 9-35 main). */
	private static int[] invSlot(int i) {
		int x = invX + PAD + (i % 9) * SLOT;
		int y = i < 9 ? invY + PAD + 3 * SLOT + 4 : invY + PAD + (i / 9 - 1) * SLOT;
		return new int[] {x, y};
	}

	private static boolean in(double mx, double my, int x, int y, int w, int h) {
		return mx >= x && mx < x + w && my >= y && my < y + h;
	}

	private static boolean inView(double mx, double my) {
		return in(mx, my, viewX, viewY, viewW, viewH);
	}

	/** The real menu slot under the mouse (open page or player inventory), or null. */
	private static Slot slotAt(AbstractContainerScreen<?> screen, double mx, double my) {
		AbstractContainerMenu menu = screen.getMenu();
		int active = activePage(screen);
		Slot[] hit = {null};
		int menuPage = active < 0 ? menuPageAt(mx, my) : -1;
		if (menuPage >= 0) {
			return menuSlot(menuPage) < chestEnd(menu) ? menu.slots.get(menuSlot(menuPage)) : null;
		}
		if (inBig(mx, my)) {
			int col = (int) Math.floor(((mx - bigX) / bigScale - PAD) / SLOT);
			int row = (int) Math.floor(((my - bigY) / bigScale - HEAD) / SLOT);
			int index = 9 + row * 9 + col;
			boolean onSlot = col >= 0 && col < 9 && row >= 0 && row < rows(active, active, menu);
			return onSlot && index < chestEnd(menu) ? menu.slots.get(index) : null;
		}
		// While a page is big, its copy in the list behind is only a picture.
		if (active >= 0 && !bigShown && inView(mx, my)) {
			eachPage(pages(active), active, menu, (page, x, y, rows) -> {
				if (page != active) {
					return;
				}
				for (int i = 0; i < rows * 9; i++) {
					int sx = x + PAD + (i % 9) * SLOT;
					int sy = y + HEAD + (i / 9) * SLOT;
					if (in(mx, my, sx, sy, SLOT, SLOT) && 9 + i < chestEnd(menu)) {
						hit[0] = menu.slots.get(9 + i);
					}
				}
			});
		}
		if (hit[0] != null) {
			return hit[0];
		}
		for (int i = 0; i < 36; i++) {
			int[] pos = invSlot(i);
			if (in(mx, my, pos[0], pos[1], SLOT, SLOT)) {
				for (Slot slot : menu.slots) {
					if (slot.container instanceof Inventory && slot.getContainerSlot() == i) {
						return slot;
					}
				}
			}
		}
		return null;
	}

	private static void click(AbstractContainerScreen<?> screen, Slot slot, int button, ContainerInput type) {
		Minecraft client = Minecraft.getInstance();
		if (client.gameMode == null || client.player == null) {
			return;
		}
		debug("click: container {} slot {} button {} {}", screen.getMenu().containerId, slot == null ? -999 : slot.index, button, type);
		client.gameMode.handleContainerInput(screen.getMenu().containerId, slot == null ? -999 : slot.index, button, type, client.player);
	}

	private static long lastClickAt;
	private static int lastClickButton = -1;
	private static double lastClickX, lastClickY;

	/** A mouse press from the input handler; works out double clicks itself. */
	public static void click(AbstractContainerScreen<?> screen, MouseButtonEvent event) {
		long now = System.currentTimeMillis();
		boolean doubled = event.button() == lastClickButton && now - lastClickAt < 250
			&& Math.abs(event.x() - lastClickX) < 4 && Math.abs(event.y() - lastClickY) < 4;
		lastClickAt = now;
		lastClickButton = event.button();
		lastClickX = event.x();
		lastClickY = event.y();
		mouseClicked(screen, event, doubled);
	}

	public static boolean mouseClicked(AbstractContainerScreen<?> screen, MouseButtonEvent event, boolean doubled) {
		double mx = event.x();
		double my = event.y();
		int button = dev.stray.client.input.MouseButtons.containerButton(event);
		if (button < 0 || button > 2) {
			debug("press at {},{} ignored: button {}", mx, my, button);
			return true;
		}
		boolean shift = event.hasShiftDown();
		if (renaming >= 0) {
			finishRename(true);
		}
		if (inBig(mx, my) && System.currentTimeMillis() - bigSince < BIG_MS) {
			return true; // still growing: a double click on a page shouldn't grab an item from it
		}
		if (button == 1 && inBig(mx, my) && (my - bigY) / bigScale < HEAD) {
			startRename(activePage(screen));
			return true;
		}
		if (button == 1 && !inBig(mx, my) && inView(mx, my)) {
			int active0 = activePage(screen);
			int[] header = {-1};
			eachPage(pages(active0), active0, screen.getMenu(), (page, x, y, rows) -> {
				if (in(mx, my, x, y, PAGE_W, HEAD) && !(bigShown && page == active0)) {
					header[0] = page;
				}
			});
			if (header[0] >= 0) {
				startRename(header[0]);
				return true;
			}
		}
		int menuPage = menuPageAt(mx, my);
		if (menuPage >= 0) {
			clickMenuSlot(screen, menuPage, button, shift);
			return true;
		}
		Slot slot = slotAt(screen, mx, my);
		debug("press at {},{} button {} shift {} doubled {} -> slot {} | view {},{} {}x{} scroll {}", Math.round(mx), Math.round(my), button, shift, doubled,
			slot == null ? "none" : slot.index + (slot.container instanceof Inventory ? " (inventory " + slot.getContainerSlot() + ")" : ""),
			viewX, viewY, viewW, viewH, Math.round(scroll));
		if (slot != null) {
			if (button == 2) {
				click(screen, slot, 2, ContainerInput.CLONE);
			} else if (doubled && button == 0 && !screen.getMenu().getCarried().isEmpty()) {
				click(screen, slot, 0, ContainerInput.PICKUP_ALL);
			} else {
				click(screen, slot, button, shift ? ContainerInput.QUICK_MOVE : ContainerInput.PICKUP);
			}
			return true;
		}
		if (inBig(mx, my)) {
			return true; // its name or border
		}
		int active = activePage(screen);
		if (button == 0 && inView(mx, my)) {
			int[] target = {-1};
			boolean[] onActive = {false};
			eachPage(pages(active), active, screen.getMenu(), (page, x, y, rows) -> {
				if (page != active && in(mx, my, x, y, PAGE_W, pageHeight(rows))) {
					target[0] = page;
				}
				if (page == active && in(mx, my, x, y, PAGE_W, pageHeight(rows))) {
					onActive[0] = true;
				}
			});
			if (target[0] >= 0) {
				openPage(target[0]);
			} else if (bigShown) {
				bigDismissed = true;
			} else if (onActive[0] && bigDismissed) {
				bigDismissed = false;
				bigSince = System.currentTimeMillis();
			} else {
				debug("press inside the pages but on no page (pages {})", pages(active));
			}
			return true;
		}
		boolean inside = in(mx, my, winX, winY, winW, winH) || in(mx, my, invX, invY, INV_W, INV_H)
			|| slotsX >= 0 && in(mx, my, slotsX, invY, INV_W, INV_H);
		if (!inside && !screen.getMenu().getCarried().isEmpty() && button < 2) {
			click(screen, null, button, ContainerInput.PICKUP);
		} else if (!inside && button == 0) {
			bigDismissed = true;
		}
		return true;
	}

	public static boolean mouseScrolled(double amount) {
		scrollTarget -= (float) amount * 30f;
		return true;
	}

	/** Number keys swap with the hotbar and Q drops, for the slot under the mouse. */
	public static boolean keyPressed(AbstractContainerScreen<?> screen, KeyEvent event) {
		if (renaming >= 0) {
			if (event.isEscape()) {
				finishRename(false);
			} else if (event.isConfirmation()) {
				finishRename(true);
			} else {
				dev.stray.client.ui.TextKeys.key(event, NAME_FIELD);
			}
			return true; // nothing else (closing, hotbar keys) while typing a name
		}
		Minecraft client = Minecraft.getInstance();
		double mx = client.mouseHandler.getScaledXPos(client.getWindow());
		double my = client.mouseHandler.getScaledYPos(client.getWindow());
		Slot slot = slotAt(screen, mx, my);
		if (slot == null) {
			return false;
		}
		for (int i = 0; i < 9; i++) {
			if (client.options.keyHotbarSlots[i].matches(event)) {
				click(screen, slot, i, ContainerInput.SWAP);
				return true;
			}
		}
		if (client.options.keyDrop.matches(event)) {
			click(screen, slot, event.hasControlDown() ? 1 : 0, ContainerInput.THROW);
			return true;
		}
		return false;
	}

	/** Notices the storage menu closing for good (not just switching page), to re-centre next time. */
	public static void tick(Minecraft client) {
		Object current = client.gui.screen();
		if (current != lastSeen) {
			lastSeen = current;
			if (current instanceof AbstractContainerScreen<?> container && storageLike(container.getTitle().getString()) && !handles(container)) {
				debug("not taken over: {}", why(container));
			}
		}
		if (lastScreen != null && !(client.gui.screen() instanceof AbstractContainerScreen<?> open && handles(open))) {
			lastScreen = null;
			takingTurns = false;
			bigPage = -1;
			bigShown = false;
			finishRename(true);
		}
	}
}
