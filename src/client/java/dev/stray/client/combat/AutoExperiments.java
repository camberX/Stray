package dev.stray.client.combat;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.DyeColor;
import dev.stray.client.config.StrayConfig;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundContainerSetSlotPacket;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * OdinClient AutoExperiments.kt, including Ultrasequencer's inverted nextClick.
 */
public final class AutoExperiments {
	private static final Pattern DIGITS = Pattern.compile("\\d+");
	private static ExperimentHandler handler;
	private static long lastClick;

	private AutoExperiments() {
	}

	public static void init() {
		ScreenEvents.BEFORE_INIT.register((client, screen, scaledWidth, scaledHeight) -> {
			ScreenMouseEvents.allowMouseClick(screen).register((opened, event) -> !blockMouse(opened));
			ScreenMouseEvents.allowMouseRelease(screen).register((opened, event) -> !blockMouse(opened));
		});
	}

	public static void reset() {
		handler = null;
		lastClick = 0;
	}

	public static void onOpen(Screen screen) {
		if (screen == null || !StrayConfig.get().autoExperimentsEnabled) {
			return;
		}
		String title = screen.getTitle().getString();
		if (title.startsWith("Chronomatron (")) {
			handler = new ChronomatronHandler();
		} else if (title.startsWith("Ultrasequencer (")) {
			handler = new UltrasequencerHandler();
		} else if (title.startsWith("Superpairs (") && StrayConfig.get().autoExperimentsSuperpairs) {
			handler = new SuperpairsHandler();
		} else {
			handler = null;
		}
	}

	public static boolean blockMouse(Screen screen) {
		return handler != null && screen instanceof AbstractContainerScreen<?> && StrayConfig.get().autoExperimentsEnabled;
	}

	public static void onPacket(Packet<?> packet) {
		if (StrayConfig.get().autoExperimentsEnabled && handler != null && packet instanceof ClientboundContainerSetSlotPacket) {
			handler.onSlotUpdate();
		}
	}

	public static void tick(Minecraft client) {
		ExperimentHandler current = handler;
		long now = System.currentTimeMillis();
		if (!StrayConfig.get().autoExperimentsEnabled || current == null
			|| !(client.gui.screen() instanceof AbstractContainerScreen<?> screen) || now - lastClick < delay()) {
			return;
		}

		Integer slotId = current.nextClick();
		if (slotId != null) {
			OdinClicks.guiClick(screen.getMenu().containerId, slotId, 0, ContainerInput.CLONE);
			lastClick = now;
		}

		if (!StrayConfig.get().autoExperimentsAutoClose || !current.shouldClose()) {
			return;
		}
		if (client.player != null) {
			client.player.closeContainer();
		}
		handler = null;
	}

	private static long delay() {
		StrayConfig config = StrayConfig.get();
		int variety = config.autoExperimentsDelayVariety;
		return config.autoExperimentsClickDelay + (variety <= 0 ? 0 : (int) (Math.random() * (variety + 1)));
	}

	/** The slots of the open menu, none when there isn't one. */
	private static List<Slot> slots() {
		return Minecraft.getInstance().gui.screen() instanceof AbstractContainerScreen<?> screen ? screen.getMenu().slots : List.of();
	}

	private static abstract class ExperimentHandler {
		protected int clicks;
		protected boolean hasData;

		abstract void onSlotUpdate();

		abstract Integer nextClick();

		/** Whether the experiment is far enough to close it. */
		boolean shouldClose() {
			return false;
		}
	}

	private static final class ChronomatronHandler extends ExperimentHandler {
		private final List<Integer> order = new ArrayList<>();
		private int lastAddedSlot = -1;
		private boolean close;

		@Override
		void onSlotUpdate() {
			List<Slot> slots = slots();
			if (slots.size() <= 49) {
				return;
			}
			ItemStack center = slots.get(49).getItem();

			if (
				lastAddedSlot != -1 &&
				center.getItem() == Items.GLOWSTONE &&
				!OdinClicks.hasGlint(slots.get(lastAddedSlot).getItem())
			) {
				int serum = StrayConfig.get().autoExperimentsSerumCount;
				close = order.size() > (StrayConfig.get().autoExperimentsGetMaxXp ? 15 : 11 - serum);
				hasData = false;
				return;
			}

			if (hasData || center.getItem() != Items.CLOCK) {
				return;
			}

			for (Slot slot : slots) {
				if (slot.index >= 10 && slot.index <= 43 && OdinClicks.hasGlint(slot.getItem())) {
					order.add(slot.index);
					lastAddedSlot = slot.index;
					hasData = true;
					clicks = 0;
					return;
				}
			}
		}

		@Override
		Integer nextClick() {
			return hasData && clicks < order.size() ? order.get(clicks++) : null;
		}

		@Override
		boolean shouldClose() {
			return close && clicks >= order.size();
		}
	}

	private static final class UltrasequencerHandler extends ExperimentHandler {
		private final ConcurrentHashMap<Integer, Integer> order = new ConcurrentHashMap<>();

		@Override
		void onSlotUpdate() {
			List<Slot> slots = slots();
			if (slots.size() <= 49) {
				return;
			}
			ItemStack center = slots.get(49).getItem();

			if (center.getItem() == Items.CLOCK) {
				hasData = false;
				return;
			}

			if (hasData || center.getItem() != Items.GLOWSTONE) {
				return;
			}

			order.clear();

			for (Slot slot : slots) {
				if (slot.index >= 9 && slot.index <= 44
					&& DIGITS.matcher(OdinClicks.noControlCodes(slot.getItem().getHoverName().getString())).matches()) {
					order.put(slot.getItem().getCount() - 1, slot.index);
				}
			}

			hasData = true;
			clicks = 0;
		}

		@Override
		Integer nextClick() {
			return !hasData ? order.get(clicks++) : null;
		}

		@Override
		boolean shouldClose() {
			int serum = StrayConfig.get().autoExperimentsSerumCount;
			return order.size() > (StrayConfig.get().autoExperimentsGetMaxXp ? 20 : 9 - serum);
		}
	}

	/**
	 * Superpairs memory game. Hidden cards are cyan stained glass; after the first
	 * pick the other hidden cards are renamed "Click a second button!". Every
	 * reveal is remembered, so a card seen once is paired the moment its twin
	 * turns up. Books beat Titanic bottles beat Enchanting XP dyes, and within XP
	 * the biggest number wins.
	 */
	private static final class SuperpairsHandler extends ExperimentHandler {
		private static final long SETTLE_MS = 260;
		private static final long PERMANENT_MS = 1400;
		private static final Pattern XP = Pattern.compile("([\\d,.]+)\\s*([kKmMbB])?\\s+Enchanting Exp", Pattern.CASE_INSENSITIVE);
		private static final Pattern ROMAN = Pattern.compile("\\b(X|IX|VIII|VII|VI|V|IV|III|II|I)$");
		private static final List<String> NUMERALS = List.of("I", "II", "III", "IV", "V", "VI", "VII", "VIII", "IX", "X");
		private static final Pattern PET = Pattern.compile("\\[lvl \\d+]\\s*guardian|\\bguardian\\b");

		private final Map<Integer, String> memory = new HashMap<>();
		private final Map<Integer, Long> revealedSince = new HashMap<>();
		private final Set<Integer> settled = new HashSet<>();
		private final Random random = new Random();
		private long lastUpdate = System.currentTimeMillis();
		private long lastOwnClick;

		@Override
		void onSlotUpdate() {
			lastUpdate = System.currentTimeMillis();
		}

		@Override
		Integer nextClick() {
			long now = System.currentTimeMillis();
			List<Slot> slots = slots();
			if (now - lastUpdate < SETTLE_MS || now - lastOwnClick < SETTLE_MS || slots.size() < 45) {
				return null;
			}

			List<Integer> hidden = new ArrayList<>();
			Map<Integer, String> revealed = new HashMap<>();
			boolean secondPending = false;
			for (int index = 9; index <= 44; index++) {
				ItemStack stack = slots.get(index).getItem();
				if (stack.isEmpty() || stack.is(Items.STAINED_GLASS_PANE.pick(DyeColor.BLACK))) {
					continue;
				}
				String name = OdinClicks.noControlCodes(stack.getHoverName().getString()).trim();
				if (stack.is(Items.STAINED_GLASS.pick(DyeColor.CYAN))) {
					hidden.add(index);
					secondPending |= name.toLowerCase(Locale.ROOT).contains("second");
					revealedSince.remove(index);
					continue;
				}
				if (name.isEmpty()) {
					continue;
				}
				String key = BuiltInRegistries.ITEM.getKey(stack.getItem()) + "|" + name;
				revealed.put(index, key);
				memory.put(index, key);
				revealedSince.putIfAbsent(index, now);
			}
			if (hidden.isEmpty()) {
				return null;
			}

			// Cards that stayed face-up long enough are claimed pairs or spent power-ups.
			boolean transientReveal = false;
			for (Map.Entry<Integer, Long> entry : revealedSince.entrySet()) {
				if (settled.contains(entry.getKey())) {
					continue;
				}
				if (now - entry.getValue() >= PERMANENT_MS) {
					settled.add(entry.getKey());
				} else if (!secondPending) {
					transientReveal = true;
				}
			}
			if (transientReveal) {
				return null;
			}

			Integer choice = secondPending ? secondPick(revealed, hidden) : firstPick(hidden);
			if (choice != null) {
				lastOwnClick = now;
			}
			return choice;
		}

		private Integer secondPick(Map<Integer, String> revealed, List<Integer> hidden) {
			String want = null;
			for (Map.Entry<Integer, String> entry : revealed.entrySet()) {
				if (!settled.contains(entry.getKey())) {
					want = entry.getValue();
					break;
				}
			}
			if (want != null && !skipped(want)) {
				for (int slot : hidden) {
					if (want.equals(memory.get(slot))) {
						return slot;
					}
				}
			}
			return explore(hidden);
		}

		private Integer firstPick(List<Integer> hidden) {
			Map<String, List<Integer>> known = new HashMap<>();
			for (int slot : hidden) {
				String key = memory.get(slot);
				if (key != null && category(key) != Category.POWERUP && !skipped(key)) {
					known.computeIfAbsent(key, ignored -> new ArrayList<>()).add(slot);
				}
			}
			List<Integer> best = null;
			long bestScore = Long.MIN_VALUE;
			for (Map.Entry<String, List<Integer>> entry : known.entrySet()) {
				long score = score(entry.getKey());
				if (entry.getValue().size() >= 2 && score > bestScore) {
					bestScore = score;
					best = entry.getValue();
				}
			}
			return best != null ? best.getFirst() : explore(hidden);
		}

		/** Prefer cards never seen, then known cards we still care about, then anything. */
		private Integer explore(List<Integer> hidden) {
			List<Integer> unknown = new ArrayList<>();
			List<Integer> wanted = new ArrayList<>();
			for (int slot : hidden) {
				String key = memory.get(slot);
				if (key == null) {
					unknown.add(slot);
				} else if (!skipped(key)) {
					wanted.add(slot);
				}
			}
			List<Integer> pool = !unknown.isEmpty() ? unknown : !wanted.isEmpty() ? wanted : hidden;
			return pool.get(random.nextInt(pool.size()));
		}

		private static boolean skipped(String key) {
			StrayConfig config = StrayConfig.get();
			return switch (category(key)) {
				case BOOK -> config.superpairsSkipBooks;
				case TITANIC -> config.superpairsSkipTitanic;
				case XP -> config.superpairsSkipXp;
				case BOTTLE -> config.superpairsSkipBottles;
				case PET -> config.superpairsSkipPets;
				default -> false;
			};
		}

		private enum Category {
			BOOK, TITANIC, PET, XP, BOTTLE, POWERUP, OTHER
		}

		private static Category category(String key) {
			int split = key.indexOf('|');
			String id = key.substring(0, split);
			String lower = key.substring(split + 1).toLowerCase(Locale.ROOT);
			if (lower.contains("instant find") || lower.contains("click") || lower.contains("powerup") || lower.contains("power-up")) {
				return Category.POWERUP;
			}
			if (id.endsWith("enchanted_book")) {
				return Category.BOOK;
			}
			if (lower.contains("titanic")) {
				return Category.TITANIC;
			}
			if (PET.matcher(lower).find()) {
				return Category.PET;
			}
			if (XP.matcher(lower).find()) {
				return Category.XP;
			}
			if (lower.contains("experience bottle") || lower.contains("bottle o' enchanting") || lower.contains("colossal")) {
				return Category.BOTTLE;
			}
			return Category.OTHER;
		}

		private static long score(String key) {
			String name = key.substring(key.indexOf('|') + 1);
			String lower = name.toLowerCase(Locale.ROOT);
			Category category = category(key);
			return switch (category) {
				case BOOK -> 4_000_000_000L + roman(name) * 1_000_000L;
				case TITANIC -> 3_000_000_000L;
				case PET -> 2_500_000_000L;
				case XP -> 1_000_000_000L + experience(name);
				default -> lower.contains("colossal") ? 900_000_000L
					: lower.contains("grand experience") ? 500_000_000L
					: category == Category.BOTTLE ? 200_000_000L : 100_000_000L;
			};
		}

		/** The amount in "120k Enchanting Exp", 0 when it can't be read. */
		private static long experience(String name) {
			Matcher xp = XP.matcher(name);
			if (!xp.find()) {
				return 0;
			}
			double unit = switch (xp.group(2) == null ? "" : xp.group(2).toLowerCase(Locale.ROOT)) {
				case "k" -> 1_000;
				case "m" -> 1_000_000;
				case "b" -> 1_000_000_000;
				default -> 1;
			};
			try {
				return (long) (Double.parseDouble(xp.group(1).replace(",", "")) * unit);
			} catch (NumberFormatException ignored) {
				return 0;
			}
		}

		private static int roman(String name) {
			Matcher matcher = ROMAN.matcher(name.trim());
			return matcher.find() ? NUMERALS.indexOf(matcher.group(1)) + 1 : 0;
		}
	}
}
