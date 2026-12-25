package dev.stray.client.mining;

import dev.stray.client.combat.OdinClicks;
import dev.stray.client.config.StrayConfig;
import dev.stray.client.item.ItemAppearance;
import dev.stray.client.location.SkyblockLocation;
import dev.stray.client.mixin.AbstractContainerScreenAccessor;
import dev.stray.client.util.Text;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;

import java.util.Collection;
import java.util.EnumSet;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Digs for you in the Glacite Tunnels' Fossil Excavator: finds the fossil with
 * {@link FossilSolver}, then can spend the charges left on the other tiles. It only plays a
 * board you started; it never puts scrap in or presses Start Excavator.
 */
public final class AutoExcavator {
	private static final String TITLE = "Fossil Excavator";
	private static final Pattern CHARGES = Pattern.compile("Chisel Charges Remaining: (\\d+)");
	private static final Pattern PROGRESS = Pattern.compile("Fossil Excavation Progress: ([\\d.]+)%");
	private static final Collection<FossilSolver.Fossil> ALL = EnumSet.allOf(FossilSolver.Fossil.class);
	private static final long FULL = (1L << FossilSolver.TILES) - 1;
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

	private AutoExcavator() {
	}

	public static void init() {
		ScreenEvents.BEFORE_INIT.register((client, screen, scaledWidth, scaledHeight) -> {
			if (screen instanceof AbstractContainerScreen<?>) {
				ScreenEvents.afterExtract(screen).register((opened, graphics, mouseX, mouseY, tickDelta) -> render(opened, graphics));
			}
		});
	}

	public static void reset() {
		dirt = 0;
		found = 0;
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
		if (!StrayConfig.get().autoExcavator || !SkyblockLocation.inSkyblock || !isExcavator(client.gui.screen())) {
			target = -1;
			solved = false;
			if (dirt != 0 && ++closedTicks > CLOSED_TICKS) {
				reset();
			}
			return;
		}
		closedTicks = 0;
		AbstractContainerScreen<?> screen = (AbstractContainerScreen<?>) client.gui.screen();
		long now = System.currentTimeMillis();
		if (!read(screen.getMenu().slots, now)) {
			target = -1;
			solved = false;
			return;
		}
		if (now - changedAt < SETTLE_MS) {
			return;
		}
		if (!solved) {
			solve();
			solved = true;
		}
		click(screen, now);
	}

	/** False while there is no board to dig: the start menu, or a menu still loading. */
	private static boolean read(List<Slot> slots, long now) {
		if (slots.size() < FossilSolver.TILES) {
			return false;
		}
		long dirtNow = 0;
		long foundNow = 0;
		boolean prior = ItemAppearance.suppress();
		try {
			for (int slot = 0; slot < FossilSolver.TILES; slot++) {
				ItemStack stack = slots.get(slot).getItem();
				if (stack.isEmpty()) {
					continue;
				}
				switch (Text.strip(stack.getHoverName().getString()).trim()) {
					case "Start Excavator" -> {
						reset();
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
			if (dirtNow == dirt && foundNow == found) {
				return true;
			}
			// Tiles never turn back into dirt, so more of it means another board.
			if ((dirtNow & ~dirt) != 0) {
				reset();
			}
			dirt = dirtNow;
			found = foundNow;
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
		double left = lore(slots.get(Long.numberOfTrailingZeros(dirt != 0 ? dirt : found)).getItem(), CHARGES);
		charges = (int) left;
		if (fossils == null && found != 0) {
			double progress = lore(slots.get(Long.numberOfTrailingZeros(found)).getItem(), PROGRESS);
			Collection<FossilSolver.Fossil> fitting = FossilSolver.byProgress(Long.bitCount(found), progress);
			if (!fitting.isEmpty()) {
				fossils = fitting;
			}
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
		FossilSolver.Move move = FossilSolver.next(found, FULL & ~dirt & ~found, fossils == null ? ALL : fossils);
		target = move.slot();
		if (target >= 0) {
			String names = fossils == null ? "" : fossils.stream().map(fossil -> fossil.label).collect(Collectors.joining(" / ")) + ", ";
			status = "§e" + names + move.left() + " possible, §a" + Math.round(move.chance() * 100) + "%";
		} else {
			status = move.left() > 0 ? "§aFossil found" : "§cNo fossil fits";
			if (StrayConfig.get().autoExcavatorLoot && dirt != 0) {
				target = randomTile(dirt);
			}
		}
		if (charges >= 0) {
			status += " §7(" + charges + " charges)";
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
			if (now - lastClick < RETRY_MS || retries >= MAX_RETRIES) {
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

	private static void render(Screen screen, GuiGraphicsExtractor graphics) {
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
