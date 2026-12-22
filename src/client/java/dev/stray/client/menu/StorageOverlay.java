package dev.stray.client.menu;

import dev.stray.client.config.StrayConfig;
import dev.stray.client.item.StoragePreview;
import dev.stray.client.location.SkyblockLocation;
import dev.stray.client.render.GuiDraw;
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
 * at once in one scrollable window, Stray styled. The open page can be used like the normal
 * menu; clicking another page opens it. Pages show what they held when last opened.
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
		return Math.min(winX, invX);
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
		int end = chestEnd(menu);
		for (int slot = 0; slot < end; slot++) {
			int page = slot >= 9 && slot < 18 ? slot - 9 : slot >= 27 && slot < 45 ? slot - 18 : -1;
			if (page < 0) {
				continue;
			}
			ItemStack stack = menu.slots.get(slot).getItem();
			seen[page] = !stack.isEmpty() && !lockedMarker(stack);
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
		if (GuiDraw.smallWidth(font, text) <= width) {
			return text;
		}
		String cut = text;
		while (!cut.isEmpty() && GuiDraw.smallWidth(font, cut + "...") > width) {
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
		invX = (width - (9 * SLOT + PAD * 2)) / 2;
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

		graphics.fill(0, 0, screen.width, screen.height, 0x90000000);
		GuiDraw.panel(graphics, winX, winY, winW, winH, 6, Theme.HUD_WINDOW, Theme.HUD_LINE, Theme.ACCENT);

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

		ItemStack[] hover = {null};
		graphics.enableScissor(viewX - 1, viewY, viewX + viewW + 1, viewY + viewH);
		if (list.isEmpty()) {
			GuiDraw.small(graphics, font, "Open /storage once to list your pages", viewX + 4, viewY + 4, Theme.MUTED);
		}
		eachPage(list, active, menu, (page, x, y, rows) -> {
			int h = pageHeight(rows);
			if (y + h < viewY || y > viewY + viewH) {
				return;
			}
			boolean isActive = page == active;
			boolean over = inView(mouseX, mouseY) && in(mouseX, mouseY, x, y, PAGE_W, h);
			int line = isActive ? Theme.ACCENT : over ? Theme.withAlpha(Theme.ACCENT, 0x80) : Theme.HUD_LINE;
			GuiDraw.panel(graphics, x, y, PAGE_W, h, 4, over && !isActive ? Theme.HUD_CARD_HOVER : Theme.HUD_CARD, line);
			if (page == renaming) {
				GuiDraw.panel(graphics, x + PAD - 3, y + 1, PAGE_W - PAD * 2 + 6, HEAD - 1, 2, Theme.HUD_WINDOW, Theme.ACCENT);
				dev.stray.client.ui.TextKeys.mark(graphics, NAME_FIELD.key(), x + PAD - 3, y + 1, PAGE_W - PAD * 2 + 6, HEAD - 1);
				String shown = dev.stray.client.ui.TextKeys.shown(NAME_FIELD.key(), draft, true);
				int room = PAGE_W - PAD * 2;
				while (shown.length() > 1 && GuiDraw.smallWidth(font, shown) > room) {
					shown = shown.substring(1); // keep the end (where typing happens) in view
				}
				GuiDraw.small(graphics, font, shown, x + PAD, y + 3, Theme.TEXT);
			} else {
				boolean overName = inView(mouseX, mouseY) && in(mouseX, mouseY, x, y, PAGE_W, HEAD);
				GuiDraw.small(graphics, font, fit(font, name(page), PAGE_W - PAD * 2 - 10), x + PAD, y + 3, isActive ? Theme.ACCENT : Theme.TEXT);
				if (overName) {
					GuiDraw.small(graphics, font, "\u270E", x + PAGE_W - PAD - 6, y + 3, Theme.MUTED);
				}
			}
			if (rows == 0) {
				GuiDraw.small(graphics, font, "Click to load", x + PAD, y + HEAD + 1, Theme.MUTED);
				return;
			}
			List<ItemStack> saved = isActive ? null : StoragePreview.contents(page);
			for (int i = 0; i < rows * 9; i++) {
				int sx = x + PAD + (i % 9) * SLOT;
				int sy = y + HEAD + (i / 9) * SLOT;
				GuiDraw.well(graphics, sx, sy, SLOT, Theme.HUD_TRACK, Theme.HUD_LINE);
				ItemStack stack;
				if (isActive) {
					int index = 9 + i;
					stack = index < chestEnd(menu) ? menu.slots.get(index).getItem() : ItemStack.EMPTY;
				} else {
					stack = saved != null && i < saved.size() ? saved.get(i) : ItemStack.EMPTY;
				}
				boolean slotOver = inView(mouseX, mouseY) && in(mouseX, mouseY, sx, sy, SLOT, SLOT);
				drawStack(graphics, font, stack, sx, sy, slotOver);
				if (slotOver && !stack.isEmpty()) {
					hover[0] = stack;
				}
			}
		});
		graphics.disableScissor();

		if (max > 0) {
			int barX = viewX + viewW + 4;
			GuiDraw.fillSmooth(graphics, barX, viewY, SCROLLBAR, viewH, Theme.HUD_TRACK);
			float knobH = Math.max(16, viewH * viewH / (float) contentHeight);
			float knobY = viewY + (viewH - knobH) * (scroll / max);
			GuiDraw.fillSmooth(graphics, barX, knobY, SCROLLBAR, knobH, Theme.ACCENT);
		}

		// Player inventory.
		int invW = 9 * SLOT + PAD * 2;
		int invH = 4 * SLOT + 4 + PAD * 2;
		GuiDraw.panel(graphics, invX, invY, invW, invH, 6, Theme.HUD_WINDOW, Theme.HUD_LINE, Theme.ACCENT);
		if (client.player != null) {
			Inventory inventory = client.player.getInventory();
			for (int i = 0; i < 36; i++) {
				int[] pos = invSlot(i);
				GuiDraw.well(graphics, pos[0], pos[1], SLOT, Theme.HUD_TRACK, Theme.HUD_LINE);
				ItemStack stack = inventory.getItem(i);
				boolean over = in(mouseX, mouseY, pos[0], pos[1], SLOT, SLOT);
				drawStack(graphics, font, stack, pos[0], pos[1], over);
				if (over && !stack.isEmpty()) {
					hover[0] = stack;
				}
			}
		}

		ItemStack carried = menu.getCarried();
		if (!carried.isEmpty()) {
			graphics.item(carried, mouseX - 8, mouseY - 8);
			graphics.itemDecorations(font, carried, mouseX - 8, mouseY - 8);
		} else if (hover[0] != null) {
			graphics.setTooltipForNextFrame(font, hover[0], mouseX, mouseY);
		}
	}

	private static void drawStack(GuiGraphicsExtractor graphics, Font font, ItemStack stack, int sx, int sy, boolean over) {
		if (stack != null && !stack.isEmpty()) {
			graphics.item(stack, sx + 1, sy + 1);
			graphics.itemDecorations(font, stack, sx + 1, sy + 1);
		}
		if (over) {
			GuiDraw.fillSmooth(graphics, sx + 1, sy + 1, SLOT - 2, SLOT - 2, 0x40FFFFFF);
		}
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
		if (active >= 0 && inView(mx, my)) {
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
		if (button == 1 && inView(mx, my)) {
			int active0 = activePage(screen);
			int[] header = {-1};
			eachPage(pages(active0), active0, screen.getMenu(), (page, x, y, rows) -> {
				if (in(mx, my, x, y, PAGE_W, HEAD)) {
					header[0] = page;
				}
			});
			if (header[0] >= 0) {
				startRename(header[0]);
				return true;
			}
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
		int active = activePage(screen);
		if (button == 0 && inView(mx, my)) {
			int[] target = {-1};
			eachPage(pages(active), active, screen.getMenu(), (page, x, y, rows) -> {
				if (page != active && in(mx, my, x, y, PAGE_W, pageHeight(rows))) {
					target[0] = page;
				}
			});
			if (target[0] >= 0 && Minecraft.getInstance().player != null) {
				int page = target[0];
				String command = page < 9 ? "enderchest " + (page + 1) : "backpack " + (page - 8);
				debug("page {} clicked: sending /{}", page, command);
				Minecraft.getInstance().player.connection.sendCommand(command);
			} else {
				debug("press inside the pages but on no page (pages {})", pages(active));
			}
			return true;
		}
		boolean inside = in(mx, my, winX, winY, winW, winH) || in(mx, my, invX, invY, 9 * SLOT + PAD * 2, 4 * SLOT + 4 + PAD * 2);
		if (!inside && !screen.getMenu().getCarried().isEmpty() && button < 2) {
			click(screen, null, button, ContainerInput.PICKUP);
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
			finishRename(true);
		}
	}
}
