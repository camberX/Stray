package dev.stray.client.item;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import dev.stray.client.config.StrayConfig;
import dev.stray.client.debug.StrayDebug;
import dev.stray.client.dungeon.DungeonParty.DungeonClass;
import dev.stray.client.dungeon.autoleap.AutoRag;
import dev.stray.client.dungeon.autoleap.LeapRunner;
import dev.stray.client.mixin.ClientInputAccessor;
import dev.stray.client.net.ConnectionPing;
import dev.stray.client.render.GuiDraw;
import dev.stray.client.render.HudLayout;
import dev.stray.client.ui.MenuFont;
import dev.stray.client.util.Chat;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.player.ClientInput;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec2;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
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

	private static void load() {
		setup = new Setup();
		Path path = ChatTrigger.file("hotbar");
		if (!Files.isRegularFile(path)) {
			path = FabricLoader.getInstance().getConfigDir().resolve("NoammAddons").resolve("autoHotbar.json");
		}
		Setup read = ChatTrigger.read("hotbar", path, GSON, Setup.class);
		if (read == null) {
			return;
		}
		if (read.triggers != null) {
			setup.triggers.putAll(read.triggers);
		}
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
		if (read.disabled != null) {
			setup.disabled.addAll(read.disabled);
		}
	}

	public static void save() {
		ChatTrigger.save("hotbar", GSON, setup);
	}

	/** UUID, else SkyBlock ID, else the item name: how an item is recognised in a rule. */
	public static String idOf(ItemStack stack) {
		if (stack == null || stack.isEmpty()) {
			return "";
		}
		String id = ItemIds.uuidOf(stack);
		if (id == null) {
			id = ItemIds.skyblockId(stack);
		}
		return id != null ? id : stack.getHoverName().getString();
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
			int code = codeLength(text, i);
			if (code == 0) {
				out.append(text.charAt(i));
				i++;
			}
			i += code;
		}
		return out.toString();
	}

	/** How long the colour or style code starting at {@code i} is, 0 when there is none. */
	private static int codeLength(String text, int i) {
		char c = text.charAt(i);
		if (c != '§' && c != '&' || i + 1 >= text.length()) {
			return 0;
		}
		char next = text.charAt(i + 1);
		if (next == 'x' || next == 'X') {
			int digits = 0;
			while (digits < 6 && i + 7 < text.length() && Character.digit(text.charAt(i + 2 + digits), 16) >= 0) {
				digits++;
			}
			return digits == 6 ? 8 : 0;
		}
		return Character.digit(next, 16) >= 0 || next >= 'k' && next <= 'o' || next >= 'K' && next <= 'O' || next == 'r' || next == 'R' ? 2 : 0;
	}

	public static void onChat(String plain) {
		if (plain == null) {
			return;
		}
		boolean debug = StrayDebug.enabled("autohotbar");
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
				boolean on = !setup.disabled.contains(entry.getKey()) && ChatTrigger.classFits(setup.classes.get(entry.getKey()));
				if (on || trigger == null) {
					trigger = entry.getKey();
				}
				if (on) {
					break;
				}
			}
		}
		if (trigger == null) {
			if (debug) {
				near(plain);
			}
			return;
		}
		List<Rule> rules = setup.rules.get(trigger);
		String obstacle = !StrayConfig.get().autoHotbar ? "Auto hotbar is off"
			: setup.disabled.contains(trigger) ? "that trigger is switched off"
			: !ChatTrigger.classFits(setup.classes.get(trigger)) ? "it only runs on " + ChatTrigger.classLabel(setup.classes.get(trigger))
			: firedThisWorld.contains(trigger) ? "it already ran in this world (once per world, like NoammAddons)"
			: rules == null || rules.isEmpty() ? "it has no items mapped"
			: null;
		if (obstacle != null) {
			note("\"" + trigger + "\" matched, but " + obstacle + ".");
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
			if (!want.isEmpty() && (got.contains(want) || want.contains(got) && got.length() >= 8)) {
				note("\"" + entry.getKey() + "\" did not match exactly.\n§7  got:     §f" + plain + "\n§7  trigger: §f" + entry.getValue());
				return;
			}
		}
	}

	private static String squash(String text) {
		return text.replaceAll("\\s+", "").toLowerCase(Locale.ROOT);
	}

	private static void note(String text) {
		if (StrayDebug.enabled("autohotbar")) {
			Chat.tell(Chat.line("Auto hotbar", "§f" + text));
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

	public static void lockInput(ClientInput input) {
		if (!locked()) {
			return;
		}
		input.keyPresses = Input.EMPTY;
		((ClientInputAccessor) input).stray$setMoveVector(Vec2.ZERO);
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
			if (!openedByUs && !(config.autoHotbarAutoClose && swappedInInventory)) {
				swappedInInventory = false;
			} else if (doneAt == 0L) {
				doneAt = now;
			} else if (now - doneAt >= CLOSE_AFTER_MS) {
				openedByUs = false;
				swappedInInventory = false;
				doneAt = 0L;
				if (client.gui.screen() instanceof InventoryScreen) {
					player.closeContainer();
				}
			}
			return;
		}
		// A menu is being opened for a pet, wardrobe or loadout swap: a click now would go to the
		// wrong menu. Or a leap is running (its menu can be open without a screen) or next in line.
		if (AutoRag.menuJob() && !(client.gui.screen() instanceof InventoryScreen) || LeapRunner.leaping()
			|| state != State.SWAPPING && client.gui.screen() == null && LeapRunner.wanted()) {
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
			if (++stillTicks < STILL_TICKS) {
				state = State.STOP_MOVING;
				return;
			}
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
		if (now < nextSwapAt || ConnectionPing.get() > 500) {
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
			if (slot.index >= 5 && id.equals(idOf(slot.getItem()))) {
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
		return Math.round(Math.clamp(value, min, max));
	}

	public static void init() {
		ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> {
			if (screen instanceof InventoryScreen) {
				ScreenEvents.afterExtract(screen).register(
					(shown, graphics, mouseX, mouseY, delta) -> extractOverInventory(graphics, shown.width, shown.height));
			}
		});
	}

	// ---------------------------------------------------------------- HUD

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
		HudLayout.apply(graphics, font, HudLayout.Id.AUTO_HOTBAR, () -> GuiDraw.text(graphics, font, MenuFont.look(Component.literal(text)), 0f, 0f, 0xFFFFFFFF, true));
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
