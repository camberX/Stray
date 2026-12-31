package dev.stray.client.item;

import com.mojang.serialization.Codec;
import dev.stray.Stray;
import dev.stray.client.config.StrayConfig;
import dev.stray.client.location.SkyblockLocation;
import dev.stray.client.mixin.AbstractContainerScreenAccessor;
import dev.stray.client.render.GuiDraw;
import dev.stray.client.ui.Theme;
import dev.stray.client.util.Text;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.RegistryOps;
import net.minecraft.util.Mth;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * Skyblocker-style storage preview: after you open an Ender Chest page or
 * backpack once, hover it in {@code /storage} to see the last contents.
 */
public final class StoragePreview {
	private static final Pattern ECHEST = Pattern.compile(
		"ender\\s*chests?\\s*(?:\u2726\\s*)?(?:page\\s*)?\\(?\\s*(\\d+)\\s*(?:/\\s*\\d+)?\\s*\\)?",
		Pattern.CASE_INSENSITIVE
	);
	private static final Pattern BACKPACK = Pattern.compile(
		"backpack.*?slot\\s*#?\\s*(\\d+)|backpack\\s*(?:page\\s*)?#?\\s*(\\d+)",
		Pattern.CASE_INSENSITIVE
	);
	private static final Codec<List<ItemStack>> ITEMS = ItemStack.OPTIONAL_CODEC.listOf();
	private static final int PAGES = 27;
	private static final int SLOT = 18;
	private static final int GAP = 1;
	private static final int PAD = 7;
	private static final int HEAD = 16;
	private static final int COLS = 9;
	private static final long SAVE_DELAY_MS = 2000L;
	private static final Pattern CONTROL = Pattern.compile("[\\p{C}]");
	private static final ExecutorService WRITER = Executors.newSingleThreadExecutor(runnable -> {
		Thread thread = new Thread(runnable, "Stray storage preview writer");
		thread.setDaemon(true);
		return thread;
	});

	private static final Page[] pages = new Page[PAGES];
	private static String loadedKey = "";
	private static Path saveDir;
	private static boolean dirty;
	private static final boolean[] dirtyPages = new boolean[PAGES];
	private static long lastChange;

	private StoragePreview() {
	}

	public static void init() {
		ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> {
			if (!(screen instanceof AbstractContainerScreen<?> container)) {
				return;
			}
			ScreenEvents.remove(screen).register(closed -> {
				capture(container, false);
				flush();
			});
			ScreenEvents.afterExtract(screen).register((opened, graphics, mouseX, mouseY, tickDelta) -> {
				int index = previewed(container, ((AbstractContainerScreenAccessor) container).stray$hoveredSlot());
				if (index >= 0) {
					draw(graphics, container, pages[index], index, mouseX, mouseY);
				}
			});
		});
		ClientLifecycleEvents.CLIENT_STOPPING.register(client -> {
			flush();
			WRITER.shutdown();
			try {
				WRITER.awaitTermination(5, TimeUnit.SECONDS);
			} catch (InterruptedException ignored) {
				Thread.currentThread().interrupt();
			}
		});
	}

	public static void tick(Minecraft client) {
		if (client.player == null || !StrayConfig.get().storagePreviewEnabled && !StrayConfig.get().storageOverlay) {
			return;
		}
		if (client.gui.screen() instanceof AbstractContainerScreen<?> container) {
			capture(container, true);
		}
		if (!SkyblockLocation.inSkyblock) {
			return;
		}
		String key = accountKey(client);
		if (!key.equals(loadedKey)) {
			flush();
			loadedKey = key;
			saveDir = FabricLoader.getInstance().getConfigDir()
				.resolve("stray")
				.resolve("storage-preview")
				.resolve(key);
			load();
		}
		// Debounced: clicking around a page used to rewrite every page file
		// on the render thread each tick. Now only changed pages are saved,
		// in the background, once the page has settled (or on close).
		if (dirty && System.currentTimeMillis() - lastChange >= SAVE_DELAY_MS) {
			flush();
		}
	}

	public static boolean hideTooltip(AbstractContainerScreen<?> screen, Slot hovered) {
		return previewed(screen, hovered) >= 0;
	}

	/** The storage page whose preview the hovered slot of /storage shows now, negative when there is none. */
	private static int previewed(AbstractContainerScreen<?> screen, Slot hovered) {
		if (!StrayConfig.get().storagePreviewEnabled || hovered == null || hovered.getItem().isEmpty()
			|| !isOverview(screen.getTitle().getString())
			|| StrayConfig.get().storagePreviewHoldShift && !Minecraft.getInstance().hasShiftDown()) {
			return -1;
		}
		return pageOf(hovered);
	}

	private static void capture(AbstractContainerScreen<?> screen, boolean live) {
		String name = screen.getTitle().getString();
		int index = pageOfTitle(name);
		AbstractContainerMenu menu = screen.getMenu();
		int chest = menu.slots.size() - 36;
		if (index < 0 || chest < 9) {
			return;
		}
		Page prior = pages[index];
		// Cheap check first so an unchanged page costs no copies per tick.
		if (prior != null && sameItems(prior.items, menu, chest)) {
			return;
		}
		List<ItemStack> items = new ArrayList<>(chest);
		int filled = 0;
		for (int i = 0; i < chest; i++) {
			ItemStack stack = menu.slots.get(i).getItem();
			if (stack.isEmpty()) {
				items.add(ItemStack.EMPTY);
			} else {
				items.add(stack.copy());
				filled++;
			}
		}
		if (filled == 0 && (live || prior != null && !prior.empty())) {
			return;
		}
		pages[index] = new Page(name, items);
		dirtyPages[index] = true;
		dirty = true;
		lastChange = System.currentTimeMillis();
	}

	private static boolean sameItems(List<ItemStack> stored, AbstractContainerMenu menu, int chest) {
		if (stored.size() != chest) {
			return false;
		}
		for (int i = 0; i < chest; i++) {
			if (!ItemStack.matches(stored.get(i), menu.slots.get(i).getItem())) {
				return false;
			}
		}
		return true;
	}

	private static void draw(
		GuiGraphicsExtractor graphics,
		Screen screen,
		Page page,
		int index,
		int mouseX,
		int mouseY
	) {
		Minecraft client = Minecraft.getInstance();
		Font font = client.font;
		boolean empty = page == null || page.empty();
		int start = empty ? 9 : Math.min(9, page.items.size());
		int count = empty ? 9 : Math.max(9, page.items.size() - start);
		int rows = Mth.ceil(count / (float) COLS);
		float gridW = COLS * SLOT + (COLS - 1) * GAP;
		float panelW = PAD * 2 + gridW;
		float panelH = PAD + HEAD + rows * (SLOT + GAP) - GAP + PAD + (empty ? 12f : 0f);
		float x = mouseX + 8f;
		if (x + panelW > screen.width - 4f) {
			x = mouseX - panelW - 12f;
		}
		x = Mth.clamp(x, 4f, Math.max(4f, screen.width - panelW - 4f));
		float y = Mth.clamp(mouseY - 16f, 4f, Math.max(4f, screen.height - panelH - 4f));

		GuiDraw.roundedFine(graphics, x, y, panelW, panelH, 6, Theme.HUD_WINDOW);
		String label = displayName(page == null ? "" : page.name, index);
		GuiDraw.small(graphics, font, label, x + PAD, y + PAD - 1, Theme.ACCENT);
		if (empty) {
			GuiDraw.small(graphics, font, "Open this page once", x + PAD, y + PAD + HEAD, Theme.MUTED);
			return;
		}
		String countLabel = page.filled(start) + "/" + count;
		GuiDraw.small(
			graphics,
			font,
			countLabel,
			x + panelW - PAD - GuiDraw.smallWidth(font, countLabel),
			y + PAD - 1,
			Theme.MUTED
		);

		for (int i = 0; i < rows * COLS; i++) {
			int col = i % COLS;
			int row = i / COLS;
			float sx = x + PAD + col * (SLOT + GAP);
			float sy = y + PAD + HEAD + row * (SLOT + GAP);
			ItemStack stack = i < count ? page.items.get(start + i) : ItemStack.EMPTY;
			GuiDraw.well(graphics, sx, sy, SLOT, Theme.HUD_TRACK, Theme.HUD_LINE);
			if (stack.isEmpty()) {
				continue;
			}
			int ix = Math.round(sx + 1f);
			int iy = Math.round(sy + 1f);
			if (client.player == null) {
				graphics.item(stack, ix, iy);
			} else {
				graphics.item(client.player, stack, ix, iy, 200 + i);
			}
			graphics.itemDecorations(font, stack, ix, iy);
		}
	}

	/** A page's last seen contents without Hypixel's top button row, or null if never opened. */
	public static List<ItemStack> contents(int index) {
		Page page = index < 0 || index >= PAGES ? null : pages[index];
		if (page == null || page.items.size() <= 9) {
			return null;
		}
		return page.items.subList(9, page.items.size());
	}

	/** Whether a container title is the /storage overview. */
	public static boolean isOverview(String title) {
		String lower = strip(title).toLowerCase(Locale.ROOT);
		return lower.equals("storage") || lower.startsWith("storage ") || lower.endsWith(" storage");
	}

	private static String displayName(String stored, int index) {
		return !stored.isBlank() ? strip(stored) : index < 9 ? "Ender Chest " + (index + 1) : "Backpack " + (index - 8);
	}

	private static int pageOf(Slot slot) {
		int fromItem = pageFromStack(slot.getItem());
		if (fromItem >= 0) {
			return fromItem;
		}
		int fromIndex = pageFromSlot(slot.getContainerSlot());
		return fromIndex >= 0 ? fromIndex : pageFromSlot(slot.index);
	}

	private static int pageFromStack(ItemStack stack) {
		int page = pageOfTitle(stack.getHoverName().getString());
		Iterator<Component> lore = stack.getOrDefault(DataComponents.LORE, ItemLore.EMPTY).lines().iterator();
		while (page < 0 && lore.hasNext()) {
			page = pageOfTitle(lore.next().getString());
		}
		return page;
	}

	/** Storage page (0-8 ender chest, 9-26 backpack) a container title is, or a negative number. */
	public static int pageOfTitle(String title) {
		String text = strip(title);
		Matcher echest = ECHEST.matcher(text);
		if (echest.find()) {
			return parsePage(echest.group(1), 9) - 1;
		}
		Matcher backpack = BACKPACK.matcher(text);
		if (backpack.find()) {
			int slot = parsePage(backpack.group(1) != null ? backpack.group(1) : backpack.group(2), 18);
			return slot < 0 ? -1 : slot + 8;
		}
		return -1;
	}

	private static int pageFromSlot(int slot) {
		if (slot >= 9 && slot < 18) {
			return slot - 9;
		}
		return slot >= 27 && slot < 45 ? slot - 18 : -1;
	}

	/** The number when it's from 1 to {@code max}, else -1. */
	private static int parsePage(String raw, int max) {
		try {
			int value = Integer.parseInt(raw);
			return value < 1 || value > max ? -1 : value;
		} catch (NumberFormatException ignored) {
			return -1;
		}
	}

	private static String strip(String raw) {
		return CONTROL.matcher(Text.strip(raw)).replaceAll("").trim();
	}

	/**
	 * Pages are saved per Minecraft account (UUID), not per SkyBlock
	 * profile: the profile name came from the tab list, which loads late or
	 * not at all, so pages kept landing in an "unknown" folder or splitting
	 * across profiles.
	 */
	private static String accountKey(Minecraft client) {
		return client.getUser().getProfileId().toString().replace("-", "").toLowerCase(Locale.ROOT);
	}

	private static void load() {
		Arrays.fill(pages, null);
		Arrays.fill(dirtyPages, false);
		RegistryOps<Tag> ops = Files.isDirectory(saveDir) ? ops() : null;
		if (ops == null) {
			return;
		}
		List<Path> legacy = legacyDirs(saveDir);
		boolean migrated = false;
		for (int i = 0; i < PAGES; i++) {
			Path file = saveDir.resolve(i + ".nbt");
			boolean fromLegacy = !Files.isRegularFile(file);
			if (fromLegacy) {
				// Older builds saved under <uuid>/<profile>/; take the most
				// recently written copy of this page from any of them.
				file = newestLegacy(legacy, i);
				if (file == null) {
					continue;
				}
			}
			try {
				CompoundTag tag = NbtIo.read(file);
				Tag items = tag == null ? null : tag.get("items");
				List<ItemStack> stacks = items == null ? List.of() : ITEMS.parse(ops, items).result().orElse(List.of());
				if (!stacks.isEmpty()) {
					pages[i] = new Page(tag.getStringOr("name", ""), List.copyOf(stacks));
					dirtyPages[i] = fromLegacy;
					migrated |= fromLegacy;
				}
			} catch (Exception exception) {
				Stray.LOGGER.warn("Could not read storage preview {}", file.getFileName(), exception);
			}
		}
		dirty = migrated;
		flush();
	}

	private static List<Path> legacyDirs(Path dir) {
		try (Stream<Path> children = Files.list(dir)) {
			return children.filter(Files::isDirectory).toList();
		} catch (IOException exception) {
			return List.of();
		}
	}

	private static Path newestLegacy(List<Path> dirs, int index) {
		Path best = null;
		long bestTime = Long.MIN_VALUE;
		for (Path dir : dirs) {
			Path file = dir.resolve(index + ".nbt");
			if (!Files.isRegularFile(file)) {
				continue;
			}
			try {
				long time = Files.getLastModifiedTime(file).toMillis();
				if (time > bestTime) {
					bestTime = time;
					best = file;
				}
			} catch (IOException ignored) {
			}
		}
		return best;
	}

	private static void flush() {
		if (!dirty || saveDir == null) {
			return;
		}
		RegistryOps<Tag> ops = ops();
		if (ops == null) {
			return;
		}
		Path dir = saveDir;
		Map<Path, CompoundTag> tags = new LinkedHashMap<>();
		for (int i = 0; i < PAGES; i++) {
			Page page = pages[i];
			if (!dirtyPages[i] || page == null) {
				continue;
			}
			dirtyPages[i] = false;
			try {
				Tag items = ITEMS.encodeStart(ops, page.items).result().orElse(null);
				if (items != null) {
					CompoundTag tag = new CompoundTag();
					tag.putString("name", page.name);
					tag.put("items", items);
					tags.put(dir.resolve(i + ".nbt"), tag);
				}
			} catch (Exception exception) {
				Stray.LOGGER.warn("Could not encode storage preview {}", i, exception);
			}
		}
		dirty = false;
		if (tags.isEmpty()) {
			return;
		}
		WRITER.execute(() -> {
			try {
				Files.createDirectories(dir);
			} catch (IOException exception) {
				Stray.LOGGER.warn("Could not create storage preview folder", exception);
				return;
			}
			tags.forEach((file, tag) -> {
				try {
					NbtIo.write(tag, file);
				} catch (Exception exception) {
					Stray.LOGGER.warn("Could not write storage preview {}", file.getFileName(), exception);
				}
			});
		});
	}

	private static RegistryOps<Tag> ops() {
		Minecraft client = Minecraft.getInstance();
		ClientPacketListener connection = client.getConnection();
		RegistryAccess access = client.level != null ? client.level.registryAccess() : connection != null ? connection.registryAccess() : null;
		return access == null ? null : access.createSerializationContext(NbtOps.INSTANCE);
	}

	private record Page(String name, List<ItemStack> items) {
		private boolean empty() {
			return filled(0) == 0;
		}

		/** How many slots from {@code start} on have an item. */
		private int filled(int start) {
			int n = 0;
			for (int i = start; i < items.size(); i++) {
				if (!items.get(i).isEmpty()) {
					n++;
				}
			}
			return n;
		}
	}
}
