package dev.stray.client.mining;

import dev.stray.client.combat.OdinClicks;
import dev.stray.client.config.StrayConfig;
import dev.stray.client.item.ItemAppearance;
import dev.stray.client.location.SkyblockLocation;
import dev.stray.client.mixin.AbstractContainerScreenAccessor;
import dev.stray.client.util.Text;
import dev.stray.client.input.MouseButtons;
import dev.stray.client.ui.Theme;
import dev.stray.client.render.GuiDraw;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.Collection;
import java.util.EnumSet;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Digs for you in the Glacite Tunnels' Fossil Excavator: finds the fossil with
 * {@link FossilSolver}, then can spend the charges left on the other tiles. With "Keep digging"
 * it also presses Start Excavator, closes the menu when the charges are gone and left clicks
 * the excavator again, until the Suspicious Scrap runs out or the buttons next to the menu
 * (Stop, Stop after) end it. Closing the menu yourself ends it too.
 */
public final class AutoExcavator {
	private static final String TITLE = "Fossil Excavator";
	private static final Pattern CHARGES = Pattern.compile("Chisel Charges Remaining: (\\d+)");
	private static final Pattern PROGRESS = Pattern.compile("Fossil Excavation Progress: ([\\d.]+)%");
	private static final Collection<FossilSolver.Fossil> ALL = EnumSet.allOf(FossilSolver.Fossil.class);
	private static final long FULL = (1L << FossilSolver.TILES) - 1;
	private static final String MARKED = "lime_stained_glass_pane";
	private static final int HIGHLIGHT = 0x8000C853;

	/** The board has to stay the same this long, so a half-sent one is never read as dug tiles. */
	private static final long SETTLE_MS = 150L;
	/** How long a clicked tile may stay dirt before it is clicked again. */
	private static final long RETRY_MS = 1500L;
	private static final int MAX_RETRIES = 3;
	/** The menu may be reopened between digs; only a longer gap means a new board. */
	private static final int CLOSED_TICKS = 20;

	private static long dirt;
	private static long found;
	/** Undug tiles Hypixel marks with a green pane; these are dug first. */
	private static long marked;
	private static long changedAt;
	private static boolean solved;
	/** Null until the first fossil tile shows its progress. */
	private static Collection<FossilSolver.Fossil> fossils;
	private static int charges = -1;
	private static int target = -1;
	private static String status = "";
	private static int clicked = -1;
	private static int retries;
	private static long lastClick;
	private static long gap;
	private static int closedTicks;

	private static final String SCRAP = "SUSPICIOUS_SCRAP";
	/** Shortest wait before Start Excavator and before reopening: 2 ticks, half a tick early so it lands on that tick. */
	private static final long LOAD_MS = 75L;
	/** How long "Slots not filled!" has to stay before it counts. */
	private static final long UNFILLED_MS = 1000L;
	/** How long the menu may take to open after a click on the excavator. */
	private static final long OPEN_MS = 2500L;
	/** How long to wait for the crosshair to be back on the excavator. */
	private static final long AIM_MS = 10_000L;
	/** The crosshair must hit within this distance of where you clicked the excavator. */
	private static final double AIM_RANGE = 2.5;
	private static final int BUTTON_W = 92;
	private static final int BUTTON_H = 16;

	/** You pressed Stop, or a Stop after ran out: nothing is clicked until you press Start. */
	private static boolean stopped;
	/** Digs left before stopping, the current one included; 0 for no limit, -1 to stop once the menu is closed. */
	private static int stopAfter;
	private static int digs;
	/** This board's charges are used up and it has been counted. */
	private static boolean done;
	private static boolean menuOpen;
	private static long menuSince;
	/** You closed the menu with a key, so it is not opened again. */
	private static boolean userClosed;
	/** Nothing more to do in this menu (out of scrap), until it is opened again. */
	private static boolean idle;
	private static int startSlot = -1;
	private static long unfilledSince;
	private static long lastStart;
	private static int startTries;
	private static int fillTries;
	/** When to click the excavator next; 0 when it is not to be opened. */
	private static long openAt;
	private static long aimSince;
	private static int openTries;
	/** Reopened menus that still showed the finished board. */
	private static int stale;
	private static Vec3 aim;

	private AutoExcavator() {
	}

	public static void init() {
		ScreenEvents.BEFORE_INIT.register((client, screen, scaledWidth, scaledHeight) -> {
			if (screen instanceof AbstractContainerScreen<?>) {
				ScreenEvents.afterExtract(screen).register((opened, graphics, mouseX, mouseY, tickDelta) -> render(opened, graphics, mouseX, mouseY));
				ScreenMouseEvents.allowMouseClick(screen).register((opened, event) -> !press(opened, event));
				ScreenKeyboardEvents.beforeKeyPress(screen).register((opened, event) -> {
					if (event.isEscape() || client.options.keyInventory.matches(event)) {
						userClosed = true;
					}
				});
			}
		});
	}

	/** Another world: forget the board and the run. */
	public static void reset() {
		resetBoard();
		stopped = false;
		stopAfter = 0;
		digs = 0;
		menuOpen = false;
		openAt = 0;
		aim = null;
	}

	private static void resetBoard() {
		done = false;
		stale = 0;
		dirt = 0;
		found = 0;
		marked = 0;
		solved = false;
		fossils = null;
		charges = -1;
		target = -1;
		status = "";
		clicked = -1;
		retries = 0;
		closedTicks = 0;
	}

	public static void tick(Minecraft client) {
		StrayConfig config = StrayConfig.get();
		long now = System.currentTimeMillis();
		if (!config.autoExcavator || !SkyblockLocation.inSkyblock || !isExcavator(client.gui.screen())) {
			target = -1;
			solved = false;
			if (!config.autoExcavator || !SkyblockLocation.inSkyblock || !config.autoExcavatorRepeat) {
				menuOpen = false;
				openAt = 0;
				stopAfter = Math.max(0, stopAfter);
			} else {
				reopen(client, now);
			}
			if (openAt == 0 && dirt != 0 && ++closedTicks > CLOSED_TICKS) {
				resetBoard();
			}
			return;
		}
		closedTicks = 0;
		AbstractContainerScreen<?> screen = (AbstractContainerScreen<?>) client.gui.screen();
		if (!menuOpen) {
			opened(client, now);
		}
		if (!read(screen.getMenu().slots, now)) {
			target = -1;
			solved = false;
			if (startSlot >= 0 && config.autoExcavatorRepeat && !stopped && !idle) {
				start(client, screen, now);
			}
			return;
		}
		if (now - changedAt < SETTLE_MS) {
			return;
		}
		readCharges(screen.getMenu().slots);
		if (!solved) {
			solve();
			solved = true;
		}
		if (stopped) {
			return;
		}
		if (config.autoExcavatorRepeat && (charges == 0 || dirt == 0)) {
			finish();
			if (!stopped && now - Math.max(changedAt, menuSince) >= gap(config.autoExcavatorReopen) && screen.getMenu().getCarried().isEmpty()) {
				client.player.closeContainer();
			}
			return;
		}
		click(screen, now);
	}

	// ---------------------------------------------------------------- keep digging

	private static void opened(Minecraft client, long now) {
		menuOpen = true;
		menuSince = now + LOAD_MS + ThreadLocalRandom.current().nextInt(4) * 50L; // Start is pressed after 2-5 ticks
		userClosed = false;
		idle = false;
		unfilledSince = 0;
		startTries = 0;
		fillTries = 0;
		lastStart = 0;
		if (openAt == 0) {
			// You opened it, so what you look at is the excavator.
			HitResult hit = client.hitResult;
			aim = hit == null || hit.getType() == HitResult.Type.MISS ? null : hit.getLocation();
		} else if (done) {
			stale++;
		}
		openAt = 0;
	}

	/** Presses Start Excavator once the chisel and scrap are in; ends the run when there is no scrap. */
	private static void start(Minecraft client, AbstractContainerScreen<?> screen, long now) {
		if (now < menuSince || now - lastStart < (startTries + fillTries == 0 ? 0 : RETRY_MS) || !screen.getMenu().getCarried().isEmpty()) {
			return;
		}
		List<Slot> slots = screen.getMenu().slots;
		if (!lines(slots.get(startSlot).getItem()).contains("Slots not filled")) {
			unfilledSince = 0;
			if (startTries >= MAX_RETRIES) {
				stop("§cStart Excavator does nothing, stopped.");
				return;
			}
			startTries++;
			lastStart = now;
			OdinClicks.guiClick(screen.getMenu().containerId, startSlot, 0, ContainerInput.CLONE);
			return;
		}
		if (unfilledSince == 0) {
			unfilledSince = now;
		}
		if (now - unfilledSince < UNFILLED_MS) {
			return;
		}
		boolean scrapIn = false;
		boolean chiselIn = false;
		int scrap = -1;
		int chisel = -1;
		for (int i = 0; i < slots.size(); i++) {
			ItemStack stack = slots.get(i).getItem();
			boolean isScrap = SCRAP.equals(OdinClicks.itemId(stack));
			boolean isChisel = !isScrap && OdinClicks.itemId(stack).endsWith("CHISEL");
			if (slots.get(i).container == client.player.getInventory()) {
				scrap = isScrap && scrap < 0 ? i : scrap;
				chisel = isChisel && chisel < 0 ? i : chisel;
			} else {
				scrapIn |= isScrap;
				chiselIn |= isChisel;
			}
		}
		if (!scrapIn && scrap < 0) {
			idle = true;
			stopAfter = 0;
			say("§eOut of Suspicious Scrap §7after §f" + digs(digs) + "§7.");
			digs = 0;
			return;
		}
		int missing = !chiselIn && chisel >= 0 ? chisel : !scrapIn ? scrap : -1;
		if (missing < 0 || fillTries >= MAX_RETRIES) {
			idle = true;
			say("§cPut your chisel and scrap in to keep digging.");
			return;
		}
		fillTries++;
		lastStart = now;
		OdinClicks.guiClick(screen.getMenu().containerId, missing, 0, ContainerInput.QUICK_MOVE);
	}

	/** Counts a used up board once. */
	private static void finish() {
		if (stale >= MAX_RETRIES) {
			stop("§cThe excavator keeps showing the finished dig, stopped.");
			return;
		}
		if (done) {
			return;
		}
		done = true;
		digs++;
		if (stopAfter > 0 && --stopAfter == 0) {
			stopAfter = -1;
			say("§aStopped after §f" + digs(digs) + "§a.");
		}
	}

	/** While the menu is closed: left clicks the excavator again when a dig is done. */
	private static void reopen(Minecraft client, long now) {
		if (menuOpen) {
			menuOpen = false;
			startSlot = -1;
			// The server may close the menu itself with the last charge.
			if (!userClosed && !stopped && !done && (dirt | found) != 0 && (charges == 0 || charges == 1)) {
				finish();
			}
			if (stopAfter < 0) {
				stopped = true;
				stopAfter = 0;
				digs = 0;
			}
			openAt = done && !userClosed && !stopped ? now + LOAD_MS + ThreadLocalRandom.current().nextInt(4) * 50L : 0; // 2-5 ticks
			openTries = 0;
			aimSince = 0;
		}
		if (openAt == 0) {
			return;
		}
		if (client.gui.screen() != null || client.player == null) {
			openAt = 0; // you opened something else
			return;
		}
		if (now < openAt) {
			return;
		}
		if (openTries >= MAX_RETRIES) {
			openAt = 0;
			say("§cThe excavator didn't open, open it to keep digging.");
			return;
		}
		HitResult hit = client.hitResult;
		if (aim == null || hit == null || hit.getType() == HitResult.Type.MISS || hit.getLocation().distanceToSqr(aim) > AIM_RANGE * AIM_RANGE) {
			if (aimSince == 0) {
				aimSince = now;
				say("§eLook at the excavator to keep digging.");
			} else if (now - aimSince > AIM_MS) {
				openAt = 0;
			}
			return;
		}
		aimSince = 0;
		openTries++;
		openAt = now + OPEN_MS;
		OdinClicks.leftClick();
	}

	private static void stop(String why) {
		stopped = true;
		stopAfter = 0;
		openAt = 0;
		say(why);
	}

	/** The wait, up to a fifth longer; the same for one board so it doesn't change every tick. */
	private static long gap(int delay) {
		return delay + Math.floorMod(Long.hashCode(dirt * 31 + found) + digs * 37, delay / 5 + 1);
	}

	private static String digs(int count) {
		return count + (count == 1 ? " dig" : " digs");
	}

	private static void say(String text) {
		Minecraft client = Minecraft.getInstance();
		if (client.player != null) {
			client.player.sendSystemMessage(Component.literal("§bStray §7» " + text));
		}
	}

	private static String lines(ItemStack stack) {
		ItemLore lore = stack.get(DataComponents.LORE);
		return lore == null ? "" : lore.lines().stream().map(line -> Text.strip(line.getString())).collect(Collectors.joining(" "));
	}

	// ---------------------------------------------------------------- the board

	/** False while there is no board to dig: the start menu, or a menu still loading. */
	private static boolean read(List<Slot> slots, long now) {
		if (slots.size() < FossilSolver.TILES) {
			return false;
		}
		startSlot = -1;
		long dirtNow = 0;
		long foundNow = 0;
		long markedNow = 0;
		boolean prior = ItemAppearance.suppress();
		try {
			for (int slot = 0; slot < FossilSolver.TILES; slot++) {
				ItemStack stack = slots.get(slot).getItem();
				if (stack.isEmpty()) {
					continue;
				}
				if (MARKED.equals(BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath()) && lore(stack, CHARGES) >= 0
					&& !Text.strip(stack.getHoverName().getString()).trim().equals("Fossil")) {
					dirtNow |= 1L << slot;
					markedNow |= 1L << slot;
					continue;
				}
				switch (Text.strip(stack.getHoverName().getString()).trim()) {
					case "Start Excavator" -> {
						resetBoard();
						startSlot = slot;
						return false;
					}
					case "Dirt" -> dirtNow |= 1L << slot;
					case "Fossil" -> foundNow |= 1L << slot;
					default -> {
					}
				}
			}
			if ((dirtNow | foundNow) == 0) {
				return false;
			}
			if (dirtNow == dirt && foundNow == found && markedNow == marked) {
				return true;
			}
			// Tiles never turn back into dirt, so more of it means another board.
			if ((dirtNow & ~dirt) != 0) {
				resetBoard();
			}
			dirt = dirtNow;
			found = foundNow;
			marked = markedNow;
			changedAt = now;
			solved = false;
			target = -1;
			readLore(slots);
			return true;
		} finally {
			ItemAppearance.resume(prior);
		}
	}

	private static void readLore(List<Slot> slots) {
		if (fossils == null && found != 0) {
			double progress = lore(slots.get(Long.numberOfTrailingZeros(found)).getItem(), PROGRESS);
			Collection<FossilSolver.Fossil> fitting = FossilSolver.byProgress(Long.bitCount(found), progress);
			if (!fitting.isEmpty()) {
				fossils = fitting;
			}
		}
	}

	/** Read every tick: the tiles can arrive one by one, some still showing the old number. */
	private static void readCharges(List<Slot> slots) {
		int left = (int) lore(slots.get(Long.numberOfTrailingZeros(dirt != 0 ? dirt : found)).getItem(), CHARGES);
		if (left < 0 && charges >= 0 && charges <= 1) {
			left = 0; // the line is gone with the last charge
		}
		if (left != charges) {
			charges = left;
			solved = false;
		}
	}

	/** The number a lore line holds, -1 when no line matches. */
	private static double lore(ItemStack stack, Pattern pattern) {
		ItemLore lore = stack.get(DataComponents.LORE);
		if (lore != null) {
			for (Component line : lore.lines()) {
				Matcher matcher = pattern.matcher(Text.strip(line.getString()));
				if (matcher.find()) {
					try {
						return Double.parseDouble(matcher.group(1));
					} catch (NumberFormatException ignored) {
						return -1;
					}
				}
			}
		}
		return -1;
	}

	private static void solve() {
		if (StrayConfig.get().autoExcavatorFossils) {
			solveFossil();
		} else {
			status = "§eDigging for loot";
			target = dirt == 0 ? -1 : randomTile(dirt);
		}
		if (marked != 0) {
			target = Long.numberOfTrailingZeros(marked);
		}
		if (charges >= 0) {
			status += " §7(" + charges + " charges)";
		}
	}

	private static void solveFossil() {
		FossilSolver.Move move = FossilSolver.next(found, FULL & ~dirt & ~found, fossils == null ? ALL : fossils);
		target = move.slot();
		if (target >= 0) {
			String names = fossils == null ? "" : fossils.stream().map(fossil -> fossil.label).collect(Collectors.joining(" / ")) + ", ";
			status = "§e" + names + move.left() + " possible, §a" + Math.round(move.chance() * 100) + "%";
		} else {
			status = move.left() > 0 ? "§aFossil found" : "§cNo fossil fits";
			if ((StrayConfig.get().autoExcavatorLoot || StrayConfig.get().autoExcavatorRepeat) && dirt != 0) {
				target = randomTile(dirt);
			}
		}
	}

	private static int randomTile(long tiles) {
		for (int skip = ThreadLocalRandom.current().nextInt(Long.bitCount(tiles)); skip > 0; skip--) {
			tiles &= tiles - 1;
		}
		return Long.numberOfTrailingZeros(tiles);
	}

	private static void click(AbstractContainerScreen<?> screen, long now) {
		if (target < 0 || charges == 0 || now - lastClick < gap || !screen.getMenu().getCarried().isEmpty()) {
			return;
		}
		if (target == clicked) {
			if (now - lastClick < RETRY_MS) {
				return;
			}
			if (retries >= MAX_RETRIES) {
				if (StrayConfig.get().autoExcavatorRepeat) {
					stop("§cThe excavator takes no more clicks, stopped.");
				}
				return;
			}
			retries++;
		} else {
			clicked = target;
			retries = 0;
		}
		StrayConfig config = StrayConfig.get();
		OdinClicks.guiClick(screen.getMenu().containerId, target, 0, ContainerInput.CLONE);
		lastClick = now;
		gap = Math.max(100, config.autoExcavatorDelay) + ThreadLocalRandom.current().nextInt(Math.max(0, config.autoExcavatorVariety) + 1);
	}

	// ---------------------------------------------------------------- buttons

	/** Left edge of the buttons: right of the menu. */
	private static int buttonX(AbstractContainerScreen<?> screen) {
		AbstractContainerScreenAccessor access = (AbstractContainerScreenAccessor) screen;
		return Math.min(access.stray$leftPos() + access.stray$imageWidth() + 4, screen.width - BUTTON_W - 2);
	}

	/** Which button is at that point: 0 Stop / Start, 1 Stop after, -1 none. */
	private static int buttonAt(AbstractContainerScreen<?> screen, double x, double y) {
		double dx = x - buttonX(screen);
		double dy = y - ((AbstractContainerScreenAccessor) screen).stray$topPos();
		if (dx < 0 || dx >= BUTTON_W || dy < 0) {
			return -1;
		}
		int row = (int) (dy / (BUTTON_H + 3));
		return row < 2 && dy - row * (BUTTON_H + 3) < BUTTON_H ? row : -1;
	}

	private static boolean buttons(Screen screen) {
		StrayConfig config = StrayConfig.get();
		return config.autoExcavator && config.autoExcavatorRepeat && SkyblockLocation.inSkyblock && isExcavator(screen);
	}

	/** True when the click was on one of the buttons. */
	private static boolean press(Screen screen, MouseButtonEvent event) {
		if (!buttons(screen)) {
			return false;
		}
		int button = buttonAt((AbstractContainerScreen<?>) screen, event.x(), event.y());
		if (button < 0) {
			return false;
		}
		boolean right = MouseButtons.right(event);
		if (!right && !MouseButtons.left(event)) {
			return true;
		}
		if (button == 0) {
			stopped = !stopped;
			if (!stopped) {
				idle = false;
				retries = 0;
				clicked = -1;
				startTries = 0;
				fillTries = 0;
				unfilledSince = 0;
				stale = 0;
			}
		} else {
			int step = event.hasShiftDown() ? 10 : 1;
			stopAfter = Math.max(0, Math.min(999, stopAfter + (right ? -step : step)));
		}
		Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1f));
		return true;
	}

	private static void drawButton(GuiGraphicsExtractor graphics, int x, int y, String label, boolean over) {
		GuiDraw.panel(graphics, x, y, BUTTON_W, BUTTON_H, 3, over ? Theme.CARD_HOVER : Theme.PANEL, Theme.LINE);
		Font font = Minecraft.getInstance().font;
		graphics.text(font, label, x + (BUTTON_W - font.width(label)) / 2, y + 4, 0xFFFFFFFF, false);
	}

	private static void render(Screen screen, GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
		if (buttons(screen)) {
			AbstractContainerScreen<?> menu = (AbstractContainerScreen<?>) screen;
			int x = buttonX(menu);
			int y = ((AbstractContainerScreenAccessor) menu).stray$topPos();
			int over = buttonAt(menu, mouseX, mouseY);
			drawButton(graphics, x, y, stopped ? "§aStart" : "§cStop", over == 0);
			drawButton(graphics, x, y + BUTTON_H + 3, stopAfter < 0 ? "§aClosing" : stopAfter == 0 ? "§7Stop after: off" : stopAfter == 1 ? "§eStop after this" : "§eStop after " + stopAfter, over == 1);
			graphics.text(Minecraft.getInstance().font, "§7" + digs(digs) + " done", x + 2, y + 2 * (BUTTON_H + 3) + 1, 0xFFFFFFFF, true);
		}
		if (status.isEmpty() || !StrayConfig.get().autoExcavator || !isExcavator(screen)) {
			return;
		}
		AbstractContainerScreen<?> container = (AbstractContainerScreen<?>) screen;
		int left = ((AbstractContainerScreenAccessor) container).stray$leftPos();
		int top = ((AbstractContainerScreenAccessor) container).stray$topPos();
		graphics.text(Minecraft.getInstance().font, status, left, top - 11, 0xFFFFFFFF, true);
		if (target >= 0 && target < container.getMenu().slots.size()) {
			Slot slot = container.getMenu().getSlot(target);
			graphics.fill(left + slot.x, top + slot.y, left + slot.x + 16, top + slot.y + 16, HIGHLIGHT);
		}
	}

	private static boolean isExcavator(Screen screen) {
		return screen instanceof AbstractContainerScreen<?> && TITLE.equals(Text.strip(screen.getTitle().getString()).trim());
	}
}
