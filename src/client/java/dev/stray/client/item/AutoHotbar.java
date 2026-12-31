package dev.stray.client.item;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import dev.stray.Stray;
import dev.stray.client.config.StrayConfig;
import dev.stray.client.dungeon.DungeonParty.DungeonClass;
import dev.stray.client.net.ConnectionPing;
import dev.stray.client.render.GuiDraw;
import dev.stray.client.render.HudLayout;
import dev.stray.client.util.Chat;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Auto hotbar, after NoammAddons' AutoHotbar (CC0; removed upstream in April 2026). A chat
 * message you pick (the trigger) moves the items you mapped into their hotbar slots, one
 * swap at a time with a delay. By default it only swaps while your inventory is open: it asks
 * you to open it, or opens and closes it for you if that option is on. "Swap without
 * inventory" works like the original instead: no screen open, input locked while swapping.
 *
 * <p>The setup (triggers and item → slot rules) is kept in {@code config/stray/autohotbar.json},
 * in NoammAddons' format, and NoammAddons' {@code autoHotbar.json} is picked up the first time.
 * Not in Stray Legit.
 */
public final class AutoHotbar {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	/** Ticks of standing still before the first swap. */
	private static final int STILL_TICKS = 10;
	/** How long to wait after the last swap before closing an inventory we opened. */
	private static final long CLOSE_AFTER_MS = 250L;

	public static final class Rule {
		public String id;
		public int hotbarSlot;

		public Rule(String id, int hotbarSlot) {
			this.id = id;
			this.hotbarSlot = hotbarSlot;
		}
	}

	public static final class Setup {
		/** Trigger name → exact chat message. */
		public Map<String, String> triggers = new LinkedHashMap<>();
		/** Trigger name → rules. */
		public Map<String, List<Rule>> rules = new LinkedHashMap<>();
		public Set<String> disabled = new LinkedHashSet<>();
		/** Trigger name → the classes it runs on; no entry for any class. */
		public Map<String, List<DungeonClass>> classes = new LinkedHashMap<>();
	}

	public enum State { IDLE, OPEN_INVENTORY, CLOSE_SCREEN, STOP_MOVING, SWAPPING }

	private static Setup setup;
	private static final ArrayDeque<Rule> queue = new ArrayDeque<>();
	private static final Set<String> firedThisWorld = new HashSet<>();
	private static long nextSwapAt;
	private static int stillTicks;
	private static boolean openedByUs;
	/** A swap happened in the inventory screen, so "Close inventory when done" may close it. */
	private static boolean swappedInInventory;
	private static long doneAt;
	private static State state = State.IDLE;
	/** "Swap without inventory": a swap has started, so input is locked (NoammAddons' isSwapping). */
	private static boolean swapping;
	/** Input stays locked a moment after the last swap, as in NoammAddons. */
	private static long lockUntil;

	private AutoHotbar() {
	}

	// ---------------------------------------------------------------- setup

	public static Setup setup() {
		if (setup == null) {
			load();
		}
		return setup;
	}

	private static Path file() {
		return FabricLoader.getInstance().getConfigDir().resolve("stray").resolve("autohotbar.json");
	}

	private static void load() {
		setup = new Setup();
		Path path = file();
		if (!Files.isRegularFile(path)) {
			path = FabricLoader.getInstance().getConfigDir().resolve("NoammAddons").resolve("autoHotbar.json");
		}
		if (!Files.isRegularFile(path)) {
			return;
		}
		try {
			Setup read = GSON.fromJson(Files.readString(path), Setup.class);
			if (read != null) {
				setup.triggers = read.triggers == null ? new LinkedHashMap<>() : new LinkedHashMap<>(read.triggers);
				setup.rules = new LinkedHashMap<>();
				if (read.rules != null) {
					read.rules.forEach((key, list) -> {
						List<Rule> kept = new ArrayList<>();
						if (list != null) {
							for (Rule rule : list) {
								if (rule != null && rule.id != null && rule.hotbarSlot >= 0 && rule.hotbarSlot < 9) {
									kept.add(rule);
								}
							}
						}
						setup.rules.put(key, kept);
					});
				}
				if (read.classes != null) {
					read.classes.forEach((key, list) -> {
						List<DungeonClass> kept = ChatTrigger.validClasses(list);
						if (!kept.isEmpty()) {
							setup.classes.put(key, kept);
						}
					});
				}
				setup.disabled = read.disabled == null ? new LinkedHashSet<>() : new LinkedHashSet<>(read.disabled);
			}
		} catch (Exception exception) {
			Stray.LOGGER.warn("Could not read the auto hotbar setup", exception);
		}
	}

	public static void save() {
		if (setup == null) {
			return;
		}
		try {
			dev.stray.client.util.SafeFiles.write(file(), GSON.toJson(setup));
		} catch (IOException exception) {
			Stray.LOGGER.warn("Could not save the auto hotbar setup", exception);
		}
	}

	/** UUID, else SkyBlock ID, else the item name: how an item is recognised in a rule. */
	public static String idOf(ItemStack stack) {
		if (stack == null || stack.isEmpty()) {
			return "";
		}
		String uuid = ItemIds.uuidOf(stack);
		if (uuid != null && !uuid.isBlank()) {
			return uuid;
		}
		String id = ItemIds.skyblockId(stack);
		if (id != null && !id.isBlank()) {
			return id;
		}
		return stack.getHoverName().getString();
	}

	// ---------------------------------------------------------------- input

	/**
	 * NoammAddons' {@code removeFormatting}: drops {@code §} and {@code &} colour / style codes,
	 * including hex {@code §x######}, and keeps everything else as is.
	 */
	public static String removeFormatting(String text) {
		if (text == null || text.isEmpty()) {
			return "";
		}
		int len = text.length();
		StringBuilder out = new StringBuilder(len);
		int i = 0;
		while (i < len) {
			char c = text.charAt(i);
			boolean skipped = false;
			if ((c == '§' || c == '&') && i + 1 < len) {
				char next = text.charAt(i + 1);
				if ((next == 'x' || next == 'X') && i + 7 < len) {
					boolean hex = true;
					for (int k = 2; k <= 7; k++) {
						if (Character.digit(text.charAt(i + k), 16) < 0) {
							hex = false;
							break;
						}
					}
					if (hex) {
						i += 8;
						skipped = true;
					}
				}
				if (!skipped && (Character.digit(next, 16) >= 0 || next >= 'k' && next <= 'o' || next >= 'K' && next <= 'O' || next == 'r' || next == 'R')) {
					i += 2;
					skipped = true;
				}
			}
			if (!skipped) {
				out.append(c);
				i++;
			}
		}
		return out.toString();
	}

	public static void onChat(String plain) {
		if (plain == null) {
			return;
		}
		boolean debug = dev.stray.client.debug.StrayDebug.enabled("autohotbar");
		Minecraft client = Minecraft.getInstance();
		LocalPlayer player = client.player;
		if (player == null || !StrayConfig.get().autoHotbar && !debug) {
			return;
		}
		// Several triggers can share a message (one per class): use the first one that's switched on
		// and for your class, and only fall back to another one so debug can say why nothing happened.
		String trigger = null;
		for (Map.Entry<String, String> entry : setup().triggers.entrySet()) {
			if (ChatTrigger.matches(entry.getValue(), plain)) {
				if (!setup.disabled.contains(entry.getKey()) && ChatTrigger.classFits(setup.classes.get(entry.getKey()))) {
					trigger = entry.getKey();
					break;
				}
				if (trigger == null) {
					trigger = entry.getKey();
				}
			}
		}
		if (trigger == null) {
			if (debug) {
				near(plain);
			}
			return;
		}
		if (!StrayConfig.get().autoHotbar) {
			note("\"" + trigger + "\" matched, but Auto hotbar is off.");
			return;
		}
		if (setup.disabled.contains(trigger)) {
			note("\"" + trigger + "\" matched, but that trigger is switched off.");
			return;
		}
		if (!ChatTrigger.classFits(setup.classes.get(trigger))) {
			note("\"" + trigger + "\" matched, but it only runs on " + ChatTrigger.classLabel(setup.classes.get(trigger)) + ".");
			return;
		}
		if (firedThisWorld.contains(trigger)) {
			note("\"" + trigger + "\" matched, but it already ran in this world (once per world, like NoammAddons).");
			return;
		}
		List<Rule> rules = setup.rules.get(trigger);
		if (rules == null || rules.isEmpty()) {
			note("\"" + trigger + "\" matched, but it has no items mapped.");
			return;
		}
		firedThisWorld.add(trigger);
		queue.clear();
		int missing = 0;
		int inPlace = 0;
		for (Rule rule : rules) {
			int at = findSlot(player.inventoryMenu, rule.id);
			if (at < 0) {
				missing++;
			} else if (at == rule.hotbarSlot + 36) {
				inPlace++;
			} else {
				queue.add(rule);
			}
		}
		note("\"" + trigger + "\" matched: " + queue.size() + " to swap, " + inPlace + " already in place, " + missing + " not in your inventory.");
		if (!queue.isEmpty()) {
			nextSwapAt = System.currentTimeMillis() + StrayConfig.get().autoHotbarStopDelay;
			stillTicks = 0;
			doneAt = 0L;
		}
	}

	/** Debug: a message that is almost a trigger (same text ignoring case and spaces, or one inside the other). */
	private static void near(String plain) {
		String got = squash(plain);
		if (got.isEmpty()) {
			return;
		}
		for (Map.Entry<String, String> entry : setup.triggers.entrySet()) {
			String want = squash(entry.getValue());
			if (want.isEmpty()) {
				continue;
			}
			if (got.equals(want) || got.contains(want) || want.contains(got) && got.length() >= 8) {
				note("\"" + entry.getKey() + "\" did not match exactly.\n§7  got:     §f" + plain + "\n§7  trigger: §f" + entry.getValue());
				return;
			}
		}
	}

	private static String squash(String text) {
		return text.replaceAll("\\s+", "").toLowerCase(java.util.Locale.ROOT);
	}

	private static void note(String text) {
		if (!dev.stray.client.debug.StrayDebug.enabled("autohotbar")) {
			return;
		}
		Minecraft client = Minecraft.getInstance();
		if (client.gui != null) {
			client.gui.hud.getChat().addClientSystemMessage(Chat.line("Auto hotbar", "§f" + text));
		}
	}

	/**
	 * "Swap without inventory": while swapping (and 250 ms after) movement, jump, sneak and
	 * sprint are zeroed and attack / use clicks are dropped, like NoammAddons. Held keys are left
	 * alone, so they work again as soon as it is done.
	 */
	public static boolean locked() {
		StrayConfig config = StrayConfig.get();
		return config.autoHotbar && config.autoHotbarNoInventory && (swapping || System.currentTimeMillis() < lockUntil);
	}

	public static void lockInput(net.minecraft.client.player.ClientInput input) {
		if (!locked()) {
			return;
		}
		input.keyPresses = net.minecraft.world.entity.player.Input.EMPTY;
		((dev.stray.client.mixin.ClientInputAccessor) input).stray$setMoveVector(net.minecraft.world.phys.Vec2.ZERO);
	}

	public static void preKeybinds(Minecraft client) {
		if (!locked()) {
			return;
		}
		while (client.options.keyAttack.consumeClick()) {
			// dropped
		}
		while (client.options.keyUse.consumeClick()) {
			// dropped
		}
		if (client.player != null) {
			client.player.setSprinting(false);
		}
	}

	public static void onWorldChange() {
		swapping = false;
		swappedInInventory = false;
		lockUntil = 0L;
		queue.clear();
		firedThisWorld.clear();
		stillTicks = 0;
		openedByUs = false;
		doneAt = 0L;
		state = State.IDLE;
	}

	public static void tick(Minecraft client) {
		LocalPlayer player = client.player;
		StrayConfig config = StrayConfig.get();
		long now = System.currentTimeMillis();
		if (player == null || !config.autoHotbar) {
			queue.clear();
			state = State.IDLE;
			return;
		}
		if (queue.isEmpty()) {
			state = State.IDLE;
			if (swapping) {
				swapping = false;
				lockUntil = now + 250L;
			}
			// Close the inventory a moment after the last swap: the one we opened, or (with
			// "Close inventory when done") the one you opened, if something was swapped in it.
			boolean close = openedByUs || config.autoHotbarAutoClose && swappedInInventory;
			if (close) {
				if (doneAt == 0L) {
					doneAt = now;
				} else if (now - doneAt >= CLOSE_AFTER_MS) {
					openedByUs = false;
					swappedInInventory = false;
					doneAt = 0L;
					if (client.gui.screen() instanceof InventoryScreen) {
						player.closeContainer();
					}
				}
			} else {
				swappedInInventory = false;
			}
			return;
		}
		// A menu is being opened for a pet, wardrobe or loadout swap: a click now would go to the
		// wrong menu.
		if (dev.stray.client.dungeon.autoleap.AutoRag.menuJob() && !(client.gui.screen() instanceof InventoryScreen)) {
			stillTicks = 0;
			nextSwapAt = Math.max(nextSwapAt, now + config.autoHotbarStopDelay);
			return;
		}
		// A leap is running (its menu can be open without a screen), or is next in line.
		if (dev.stray.client.dungeon.autoleap.LeapRunner.leaping()
			|| state != State.SWAPPING && client.gui.screen() == null && dev.stray.client.dungeon.autoleap.LeapRunner.wanted()) {
			stillTicks = 0;
			nextSwapAt = Math.max(nextSwapAt, now + config.autoHotbarStopDelay);
			return;
		}
		// Only "Swap without inventory" waits for you to stand still (as NoammAddons did); swaps
		// in the open inventory go ahead while you move.
		if (config.autoHotbarNoInventory) {
			if (player.getDeltaMovement().horizontalDistanceSqr() > 0.001) {
				stillTicks = 0;
				nextSwapAt = Math.max(nextSwapAt, now + 250L);
				state = State.STOP_MOVING;
				return;
			}
			stillTicks++;
			if (stillTicks < STILL_TICKS) {
				state = State.STOP_MOVING;
				return;
			}
		}
		if (config.autoHotbarNoInventory) {
			// NoammAddons' way: swap with no screen open; any screen makes it wait.
			if (client.gui.screen() != null) {
				stillTicks = 0;
				nextSwapAt = now + config.autoHotbarStopDelay;
				state = State.CLOSE_SCREEN;
				return;
			}
		} else if (!(client.gui.screen() instanceof InventoryScreen)) {
			if (client.gui.screen() == null && config.autoHotbarAutoInventory) {
				client.gui.setScreen(new InventoryScreen(player));
				openedByUs = true;
				nextSwapAt = Math.max(nextSwapAt, now + config.autoHotbarDelay);
				state = State.SWAPPING;
			} else {
				// Another screen (or the option is off): wait until the inventory is open.
				openedByUs = false;
				state = State.OPEN_INVENTORY;
			}
			return;
		}
		state = State.SWAPPING;
		if (now < nextSwapAt) {
			return;
		}
		int ping = ConnectionPing.get();
		if (ping > 500) {
			return;
		}
		Rule rule = queue.removeFirst();
		swapping = config.autoHotbarNoInventory;
		swappedInInventory = !config.autoHotbarNoInventory;
		AbstractContainerMenu menu = player.containerMenu;
		int from = findSlot(menu, rule.id);
		if (from >= 0 && from != rule.hotbarSlot + 36 && client.gameMode != null) {
			client.gameMode.handleContainerInput(menu.containerId, from, rule.hotbarSlot, ContainerInput.SWAP, player);
		}
		nextSwapAt = now + delay(config.autoHotbarDelay, config.autoHotbarDelay + config.autoHotbarJitter);
		if (queue.isEmpty()) {
			doneAt = 0L;
		}
	}

	/** Slot index in the player's inventory menu holding the item (crafting slots skipped). */
	private static int findSlot(AbstractContainerMenu menu, String id) {
		for (Slot slot : menu.slots) {
			if (slot.index < 5) {
				continue;
			}
			if (id.equals(idOf(slot.getItem()))) {
				return slot.index;
			}
		}
		return -1;
	}

	/** Bell-curve delay between {@code min} and {@code max}, as in NoammAddons. */
	private static long delay(int min, int max) {
		if (max <= min) {
			return min;
		}
		double gaussian = ThreadLocalRandom.current().nextGaussian();
		double mean = min + (max - min) / 2.0;
		double value = mean + gaussian * (max - min) / 6.0;
		return Math.round(Math.max(min, Math.min(max, value)));
	}

	public static void init() {
		net.fabricmc.fabric.api.client.screen.v1.ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> {
			if (screen instanceof InventoryScreen) {
				net.fabricmc.fabric.api.client.screen.v1.ScreenEvents.afterExtract(screen).register(
					(shown, graphics, mouseX, mouseY, delta) -> extractOverInventory(graphics, shown.width, shown.height));
			}
		});
	}

	// ---------------------------------------------------------------- HUD

	public static State state() {
		return state;
	}

	/** In the middle of its swaps: Auto Pet waits with opening its menu. */
	public static boolean midSwap() {
		return !queue.isEmpty() && state == State.SWAPPING || locked();
	}

	private static String statusText(boolean example) {
		if (example) {
			return "§bSwapping §f3 left";
		}
		return switch (state) {
			case OPEN_INVENTORY -> "§eOpen your inventory §7(" + queue.size() + " to swap)";
			case CLOSE_SCREEN -> "§eClose the menu §7(" + queue.size() + " to swap)";
			case STOP_MOVING -> "§cStop moving!";
			case SWAPPING -> "§bSwapping §f" + queue.size() + " left";
			default -> "";
		};
	}

	public static boolean hudShown() {
		StrayConfig config = StrayConfig.get();
		return config.autoHotbar && config.autoHotbarHud;
	}

	public static float width(Font font) {
		return font.width(statusText(HudLayout.editorOpen() || state == State.IDLE));
	}

	public static float height() {
		return 9f;
	}

	public static void extract(GuiGraphicsExtractor graphics) {
		Minecraft client = Minecraft.getInstance();
		if (!hudShown() || client.player == null || client.gui.hud.isHidden()) {
			return;
		}
		boolean example = HudLayout.editorOpen();
		String text = statusText(example);
		if (text.isEmpty()) {
			return;
		}
		Font font = client.font;
		HudLayout.apply(graphics, font, HudLayout.Id.AUTO_HOTBAR, () -> GuiDraw.text(graphics, font, dev.stray.client.ui.MenuFont.look(Component.literal(text)), 0f, 0f, 0xFFFFFFFF, true));
	}

	/** Above the inventory while swapping, where the HUD is covered. */
	public static void extractOverInventory(GuiGraphicsExtractor graphics, int width, int height) {
		if (!hudShown() || state != State.SWAPPING) {
			return;
		}
		Font font = Minecraft.getInstance().font;
		String text = statusText(false);
		GuiDraw.text(graphics, font, Component.literal(text), (width - font.width(text)) * 0.5f, height * 0.5f - 100f, 0xFFFFFFFF, true);
	}
}
