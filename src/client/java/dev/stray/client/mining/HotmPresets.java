package dev.stray.client.mining;

import dev.stray.client.config.StrayConfig;
import dev.stray.client.mixin.AbstractContainerScreenAccessor;
import dev.stray.client.render.GuiDraw;
import dev.stray.client.ui.TextKeys;
import dev.stray.client.ui.Theme;
import dev.stray.client.util.Text;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Auto HOTM tree: saves the perks of your Heart of the Mountain tree as named presets and
 * clicks a preset back in (unlock, upgrade, enable/disable), from buttons beside the HOTM menu.
 * Perks are read from the menu itself, scrolling through every page of the tree.
 */
public final class HotmPresets {
	private static final String TITLE = "Heart of the Mountain";
	private static final Pattern LEVEL = Pattern.compile("^Level (\\d+)");
	private static final Pattern LOCKED = Pattern.compile("^(Requires .*|Click to unlock!|.*Mountain!)$");
	/** Ticks to wait after unlocking a perk, and after an upgrade or toggle. */
	private static final int UNLOCK_DELAY = 5;
	private static final int UPGRADE_DELAY = 2;
	/** Ticks between throttle checks (open the Chest item, go back). */
	private static final int PROBE_TICKS = 40;
	/** Clicks on one perk that may go unanswered before it is skipped (no powder, no tokens). */
	private static final int MAX_TRIES = 3;
	private static final int PANEL_W = 170;
	private static final int ROW = 14;

	private enum Mode { IDLE, SAVE, APPLY }

	private static Mode mode = Mode.IDLE;
	private static String presetName = "";
	private static Map<String, String> target = Map.of();
	private static final Map<String, Perk> collected = new LinkedHashMap<>();
	private static int wait;
	/** Waiting for the page to change after a scroll click. */
	private static String pageBefore;
	private static int pageWait;
	private static boolean down = true;
	private static int legs;
	private static boolean actedThisLeg;
	private static int actions;
	/** Level we expect once the server answers our upgrade clicks, per perk. */
	private static final Map<String, Integer> tries = new HashMap<>();
	private static String status = "";

	private static boolean naming;
	private static String draft = "";
	private static final TextKeys.Field NAME_FIELD = new TextKeys.Field("hotm-preset", () -> draft, value -> draft = value, 24);

	private HotmPresets() {
	}

	/** One perk as the menu shows it. */
	record Perk(String name, Slot slot, boolean unlocked, int level, Boolean enabled, boolean upgradable,
				int toggleButton, boolean ability, boolean canUnlock) {
		String saved() {
			return (unlocked ? level : -1) + ":" + (enabled == null ? "?" : enabled ? "1" : "0");
		}
	}

	/** True while a preset is being read or applied. */
	public static boolean running() {
		return mode != Mode.IDLE;
	}

	public static boolean handles(AbstractContainerScreen<?> screen) {
		return StrayConfig.get().autoHotm && screen != null
			&& Text.strip(screen.getTitle().getString()).trim().equals(TITLE);
	}

	// ------------------------------------------------------------------ reading

	private static List<Perk> perks(AbstractContainerMenu menu) {
		List<Perk> out = new ArrayList<>();
		int end = Math.max(0, menu.slots.size() - 36);
		for (int i = 0; i < end; i++) {
			Perk perk = perk(menu.slots.get(i));
			if (perk != null) {
				out.add(perk);
			}
		}
		return out;
	}

	private static Perk perk(Slot slot) {
		ItemStack stack = slot.getItem();
		if (stack.isEmpty()) {
			return null;
		}
		String name = Text.strip(stack.getHoverName().getString()).trim();
		if (name.isEmpty() || name.contains("Heart of the Mountain") || name.startsWith("Tier ")
			|| name.startsWith("Scroll ") || name.equals("Go Back") || name.equals("Close")) {
			return null;
		}
		ItemLore lore = stack.get(DataComponents.LORE);
		if (lore == null || lore.lines().isEmpty()) {
			return null;
		}
		List<String> lines = new ArrayList<>();
		for (Component line : lore.lines()) {
			lines.add(Text.strip(line.getString()).trim());
		}
		int level = -1;
		for (String line : lines) {
			Matcher matcher = LEVEL.matcher(line);
			if (matcher.find()) {
				level = Integer.parseInt(matcher.group(1));
				break;
			}
		}
		String last = lines.get(lines.size() - 1);
		boolean locked = LOCKED.matcher(last).matches();
		Boolean enabled = null;
		int toggle = 1;
		boolean ability = false;
		boolean cost = false;
		for (String line : lines) {
			String key = line.toUpperCase(java.util.Locale.ROOT);
			if (key.equals("ENABLED") || key.equals("SELECTED")) {
				enabled = true;
				ability |= key.equals("SELECTED");
			} else if (key.equals("DISABLED")) {
				enabled = false;
			} else if (key.equals("CLICK TO SELECT!")) {
				enabled = false;
				ability = true;
				toggle = 0;
			}
			if (key.contains("TO ENABLE") || key.contains("TO DISABLE")) {
				toggle = key.startsWith("RIGHT") ? 1 : 0;
			}
			if (key.equals("COST")) {
				cost = true;
			}
		}
		if (level < 0 && !locked && enabled == null) {
			return null; // not a perk
		}
		if (locked) {
			// Only "Click to unlock!" can be unlocked now; "Requires <perk>" needs that perk first.
			return new Perk(name, slot, false, 0, null, false, toggle, ability, last.equals("Click to unlock!"));
		}
		return new Perk(name, slot, true, Math.max(level, 0), enabled, cost, toggle, ability, false);
	}

	private static Slot named(AbstractContainerMenu menu, String name) {
		int end = Math.max(0, menu.slots.size() - 36);
		for (int i = 0; i < end; i++) {
			ItemStack stack = menu.slots.get(i).getItem();
			if (!stack.isEmpty() && Text.strip(stack.getHoverName().getString()).trim().equals(name)) {
				return menu.slots.get(i);
			}
		}
		return null;
	}

	private static String page(AbstractContainerMenu menu) {
		StringBuilder out = new StringBuilder();
		int end = Math.max(0, menu.slots.size() - 36);
		for (int i = 0; i < end; i++) {
			ItemStack stack = menu.slots.get(i).getItem();
			out.append(stack.isEmpty() ? "" : stack.getHoverName().getString()).append('|');
		}
		return out.toString();
	}

	// ------------------------------------------------------------------ running

	public static void tick(Minecraft client) {
		if (mode == Mode.IDLE) {
			return;
		}
		if (probing && client.player != null && client.gameMode != null
			&& client.gui.screen() instanceof AbstractContainerScreen<?> any) {
			probe(client, any);
			return;
		}
		if (!(client.gui.screen() instanceof AbstractContainerScreen<?> screen) || !handles(screen) || client.player == null || client.gameMode == null) {
			stop("Stopped: the HOTM menu was closed.");
			return;
		}
		AbstractContainerMenu menu = screen.getMenu();
		if (wait > 0) {
			wait--;
			return;
		}
		if (awaitingReopen(client, menu)) {
			return;
		}
		if (pageBefore != null) {
			// Waiting for the next page after scrolling.
			if (page(menu).equals(pageBefore) && ++pageWait < 20) {
				return;
			}
			pageBefore = null;
			wait = 2; // let the rest of the page arrive
			return;
		}
		if (mode == Mode.SAVE) {
			saveStep(client, menu);
		} else {
			applyStep(client, menu);
		}
	}

	private static void saveStep(Minecraft client, AbstractContainerMenu menu) {
		for (Perk perk : perks(menu)) {
			collected.put(perk.name, perk);
		}
		status = "Reading tree... " + collected.size() + " perks";
		if (scroll(client, menu)) {
			return;
		}
		if (legs >= 1) {
			Map<String, String> preset = new LinkedHashMap<>();
			for (Perk perk : collected.values()) {
				preset.put(perk.name, perk.saved());
			}
			StrayConfig.get().hotmPresets.put(presetName, preset);
			StrayConfig.get().save();
			long unlocked = collected.values().stream().filter(Perk::unlocked).count();
			finish("Saved preset §f" + presetName + "§7 (" + unlocked + " perks).");
			return;
		}
		legs++;
		down = !down;
	}

	private static void applyStep(Minecraft client, AbstractContainerMenu menu) {
		List<Perk> page = perks(menu);
		boolean waiting = false;
		// Lower tiers sit lower in the menu: work bottom up so a perk's neighbour is unlocked first.
		for (int i = page.size() - 1; i >= 0; i--) {
			Perk perk = page.get(i);
			String want = target.get(perk.name);
			if (want == null || tries.getOrDefault(perk.name, 0) >= MAX_TRIES) {
				continue;
			}
			String[] parts = want.split(":");
			int wantLevel = parse(parts[0]);
			String wantEnabled = parts.length > 1 ? parts[1] : "?";
			if (wantLevel < 0) {
				continue; // locked in the preset: nothing to do
			}
			int now = client.player.tickCount;
			String state = state(perk);
			Sent sent = inFlight.get(perk.name);
			if (sent != null) {
				if (!state.equals(sent.before)) {
					inFlight.remove(perk.name); // the menu shows the change: answered
					tries.remove(perk.name);
					if (sent.shift && perk.level - sent.level > 10) {
						noShift.add(perk.name); // never risk another oversized shift-click
					}
				} else if (now - sent.tick < ANSWER_TICKS) {
					waiting = true;
					continue; // one click at a time per perk: wait for the menu before clicking it again
				} else {
					inFlight.remove(perk.name);
					if (sent.shift) {
						noShift.add(perk.name); // 10 at once didn't go through: one at a time from here
					} else if (!throttledSince(sent.tick)) {
						tries.merge(perk.name, 1, Integer::sum);
					}
					if (tries.getOrDefault(perk.name, 0) >= MAX_TRIES) {
						continue;
					}
				}
			}
			if (perk.unlocked) {
				blocked.remove(perk.name);
			}
			if (!perk.unlocked) {
				if (!perk.canUnlock) {
					blocked.add(perk.name);
					continue; // needs a neighbour (or a HOTM tier) first; picked up on a later pass
				}
				click(client, menu, perk, 0, "unlock", ContainerInput.PICKUP, state, false);
				wait = UNLOCK_DELAY;
				return;
			}
			int level = perk.level;
			if (level < wantLevel && perk.upgradable) {
				// Shift-click upgrades 10 levels at once, when 10 or more are left to go.
				boolean ten = wantLevel - level >= 10 && !noShift.contains(perk.name);
				click(client, menu, perk, 0, ten ? "upgrade x10" : "upgrade", ten ? ContainerInput.QUICK_MOVE : ContainerInput.PICKUP, state, ten);
				wait = UPGRADE_DELAY;
				return;
			}
			if (perk.enabled != null && !"?".equals(wantEnabled) && perk.enabled != "1".equals(wantEnabled)
				&& (level >= wantLevel || !perk.upgradable)) {
				boolean wantOn = "1".equals(wantEnabled);
				if (perk.ability && !wantOn) {
					continue; // selecting another ability deselects this one
				}
				click(client, menu, perk, perk.toggleButton, "toggle", ContainerInput.PICKUP, state, false);
				wait = UPGRADE_DELAY;
				return;
			}
		}
		if (waiting) {
			wait = 1; // a click on this page is still unanswered: don't scroll away yet
			return;
		}
		if (scroll(client, menu)) {
			return;
		}
		if (legs >= 1 && !actedThisLeg && inFlight.isEmpty()) {
			finish(report(menu));
			return;
		}
		legs++;
		actedThisLeg = false;
		down = !down;
	}

	/** A click waiting for the menu to show its result. */
	private record Sent(String before, int level, int tick, boolean shift) {
	}

	private static final Map<String, Sent> inFlight = new HashMap<>();
	/** Ticks to wait for the menu to answer a click before trying that perk again. */
	private static final int ANSWER_TICKS = 40;
	private static int throttledTick = Integer.MIN_VALUE;

	private static String state(Perk perk) {
		return perk.unlocked + "/" + perk.level + "/" + perk.enabled;
	}

	private static boolean throttledSince(int tick) {
		return throttledTick != Integer.MIN_VALUE && throttledTick >= tick - 2;
	}


	/** Preset perks still locked because they need another perk or HOTM tier first. */
	private static final java.util.Set<String> blocked = new java.util.LinkedHashSet<>();
	private static final java.util.Set<String> noShift = new java.util.HashSet<>();

	private static void click(Minecraft client, AbstractContainerMenu menu, Perk perk, int button, String what, ContainerInput type, String before, boolean shift) {
		client.gameMode.handleContainerInput(menu.containerId, perk.slot.index, button, type, client.player);
		inFlight.put(perk.name, new Sent(before, perk.level, client.player.tickCount, shift));
		awaitReopen(client, menu);
		lastClicked = perk.name;
		actions++;
		actedThisLeg = true;
		status = "Applying " + presetName + ": " + what + " " + perk.name;
	}

	/** Scrolls one page in the current direction. False at the end of the tree. */
	private static boolean scroll(Minecraft client, AbstractContainerMenu menu) {
		Slot arrow = named(menu, down ? "Scroll Down" : "Scroll Up");
		if (arrow == null) {
			return false;
		}
		pageBefore = page(menu);
		pageWait = 0;
		client.gameMode.handleContainerInput(menu.containerId, arrow.index, 0, ContainerInput.PICKUP, client.player);
		awaitReopen(client, menu);
		lastClicked = "";
		wait = UPGRADE_DELAY;
		return true;
	}

	/**
	 * Hypixel reopens the whole menu (new container id, slots briefly empty) after every click,
	 * and clicks sent to the old one are lost. So after each click nothing else is clicked until
	 * the new menu is there and filled in (or 2 seconds pass: the click was dropped).
	 */
	private static int awaitId = -1;
	private static int awaitTick;
	private static String lastClicked = "";

	private static void awaitReopen(Minecraft client, AbstractContainerMenu menu) {
		awaitId = menu.containerId;
		awaitTick = client.player.tickCount;
	}

	/** True while still waiting for the menu to reopen after the last click. */
	private static boolean awaitingReopen(Minecraft client, AbstractContainerMenu menu) {
		if (awaitId == -1) {
			return false;
		}
		boolean timedOut = client.player.tickCount - awaitTick >= ANSWER_TICKS;
		if (!timedOut && (menu.containerId == awaitId || !filled(menu))) {
			return true;
		}
		awaitId = -1;
		return false;
	}

	private static boolean filled(AbstractContainerMenu menu) {
		int end = Math.max(0, menu.slots.size() - 36);
		int items = 0;
		for (int i = 0; i < end; i++) {
			if (!menu.slots.get(i).getItem().isEmpty()) {
				items++;
			}
		}
		return items >= Math.min(20, end / 2);
	}

	private static String report(AbstractContainerMenu menu) {
		int skipped = 0;
		for (Map.Entry<String, Integer> entry : tries.entrySet()) {
			if (entry.getValue() >= MAX_TRIES) {
				skipped++;
			}
		}
		String text = "Applied §f" + presetName + "§7 (" + actions + " clicks).";
		if (!blocked.isEmpty()) {
			text += " §e" + blocked.size() + " perk" + (blocked.size() == 1 ? "" : "s") + " can't be unlocked yet (" + String.join(", ", blocked) + ").";
		}
		if (skipped > 0) {
			text += " §e" + skipped + " perk" + (skipped == 1 ? "" : "s") + " couldn't be changed (not enough powder or tokens?).";
		}
		return text;
	}

	private static void start(Mode next, String name) {
		mode = next;
		presetName = name;
		collected.clear();
		tries.clear();
		noShift.clear();
		inFlight.clear();
		throttledTick = Integer.MIN_VALUE;
		probing = false;
		returning = false;
		awaitId = -1;
		lastClicked = "";
		blocked.clear();
		wait = 0;
		pageBefore = null;
		legs = 0;
		actions = 0;
		actedThisLeg = false;
		down = true;
		status = next == Mode.SAVE ? "Reading tree..." : "Applying " + name + "...";
		if (next == Mode.APPLY) {
			target = new HashMap<>(StrayConfig.get().hotmPresets.getOrDefault(name, Map.of()));
		}
	}

	private static void finish(String message) {
		mode = Mode.IDLE;
		status = "";
		chat(message);
	}

	private static void stop(String message) {
		if (mode != Mode.IDLE) {
			finish(message);
		}
	}

	private static int parse(String value) {
		try {
			return Integer.parseInt(value.trim());
		} catch (NumberFormatException exception) {
			return -1;
		}
	}

	private static void chat(String message) {
		Minecraft client = Minecraft.getInstance();
		if (client.player != null) {
			client.player.sendSystemMessage(Component.literal("§bStray §8» §7" + message));
		}
	}

	// ------------------------------------------------------------------ panel

	private static int[] panel(AbstractContainerScreen<?> screen) {
		AbstractContainerScreenAccessor access = (AbstractContainerScreenAccessor) screen;
		int left = access.stray$leftPos();
		int x = left - PANEL_W - 6;
		if (x < 4) {
			x = left + access.stray$imageWidth() + 6;
		}
		StrayConfig config = StrayConfig.get();
		x += config.hotmPanelDx;
		int y = access.stray$topPos() + config.hotmPanelDy;
		// keep it on screen
		x = Math.max(0, Math.min(x, screen.width - PANEL_W));
		y = Math.max(0, Math.min(y, screen.height - 20));
		return new int[] {x, y};
	}

	/** Dragging the panel by its title bar: mouse offset into the panel, or null. */
	private static double[] grab;
	private static int[] panelAt;

	public static boolean mouseDragged(AbstractContainerScreen<?> screen, MouseButtonEvent event) {
		if (grab == null || !handles(screen)) {
			return false;
		}
		StrayConfig config = StrayConfig.get();
		int[] now = panel(screen);
		config.hotmPanelDx += (int) Math.round(event.x() - grab[0]) - now[0];
		config.hotmPanelDy += (int) Math.round(event.y() - grab[1]) - now[1];
		return true;
	}

	public static boolean mouseReleased(AbstractContainerScreen<?> screen) {
		if (grab == null) {
			return false;
		}
		grab = null;
		StrayConfig.get().save();
		return true;
	}

	/** {@code right} runs on right-click (null: same as left). */
	private record Button(float x, float y, float w, float h, Runnable action, Runnable right) {
		boolean over(double mx, double my) {
			return mx >= x && mx < x + w && my >= y && my < y + h;
		}
	}

	private static final List<Button> BUTTONS = new ArrayList<>();

	public static void extract(AbstractContainerScreen<?> screen, GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
		BUTTONS.clear();
		panelAt = null;
		if (!handles(screen)) {
			if (naming) {
				endNaming(false);
			}
			return;
		}
		Font font = Minecraft.getInstance().font;
		int[] at = panel(screen);
		panelAt = at;
		float x = at[0];
		float y = at[1];
		Map<String, Map<String, String>> presets = StrayConfig.get().hotmPresets;
		List<String> statusLines = mode != Mode.IDLE ? wrap(font, status, PANEL_W - 12) : List.of();
		int rows = mode != Mode.IDLE ? 1 : presets.size() + 1;
		float h = 18 + rows * (ROW + 2) + statusLines.size() * 10 + (mode == Mode.IDLE && !presets.isEmpty() ? 11 : 0) + 4;
		GuiDraw.panel(graphics, x, y, PANEL_W, h, 5, Theme.HUD_WINDOW, Theme.HUD_LINE, Theme.ACCENT);
		GuiDraw.small(graphics, font, "HOTM presets", x + 6, y + 5, Theme.ACCENT);
		boolean overTitle = mouseX >= x && mouseX < x + PANEL_W && mouseY >= y && mouseY < y + 15;
		GuiDraw.small(graphics, font, "\u2725", x + PANEL_W - 12, y + 5, grab != null || overTitle ? Theme.ACCENT : Theme.MUTED);
		float ry = y + 17;
		float rw = PANEL_W - 12;
		if (mode != Mode.IDLE) {
			for (String line : statusLines) {
				GuiDraw.small(graphics, font, line, x + 6, ry + 1, Theme.TEXT);
				ry += 10;
			}
			ry += 2;
			button(graphics, font, x + 6, ry, rw, "Stop", mouseX, mouseY, () -> stop("Stopped."));
			return;
		}
		if (!presets.isEmpty()) {
			GuiDraw.small(graphics, font, "Click: apply \u00b7 Right-click: re-read", x + 6, ry, Theme.MUTED);
			ry += 11;
		}
		for (String name : new ArrayList<>(presets.keySet())) {
			button(graphics, font, x + 6, ry, rw - ROW - 2, name, mouseX, mouseY, () -> start(Mode.APPLY, name), () -> start(Mode.SAVE, name));
			button(graphics, font, x + 6 + rw - ROW, ry, ROW, "\u2715", mouseX, mouseY, () -> {
				StrayConfig.get().hotmPresets.remove(name);
				StrayConfig.get().save();
			});
			ry += ROW + 2;
		}
		if (naming) {
			GuiDraw.panel(graphics, x + 6, ry, rw, ROW, 3, Theme.HUD_CARD, Theme.ACCENT);
			TextKeys.mark(graphics, NAME_FIELD.key(), x + 8, ry + 1, rw - 4, ROW - 2);
			String shown = TextKeys.shown(NAME_FIELD.key(), draft, true);
			if (draft.isEmpty()) {
				GuiDraw.small(graphics, font, "Name, then Enter", x + 9, ry + 3, Theme.MUTED);
			}
			GuiDraw.small(graphics, font, fit(font, shown, (int) rw - 6), x + 9, ry + 3, Theme.TEXT);
		} else {
			button(graphics, font, x + 6, ry, rw, "+ Save current tree", mouseX, mouseY, HotmPresets::startNaming);
		}
	}

	private static void button(GuiGraphicsExtractor graphics, Font font, float x, float y, float w, String label, int mouseX, int mouseY, Runnable action) {
		button(graphics, font, x, y, w, label, mouseX, mouseY, action, null);
	}

	private static void button(GuiGraphicsExtractor graphics, Font font, float x, float y, float w, String label, int mouseX, int mouseY, Runnable action, Runnable right) {
		Button button = new Button(x, y, w, ROW, action, right);
		BUTTONS.add(button);
		boolean over = button.over(mouseX, mouseY);
		GuiDraw.panel(graphics, x, y, w, ROW, 3, over ? Theme.HUD_CARD_HOVER : Theme.HUD_CARD, over ? Theme.ACCENT : Theme.HUD_LINE);
		String shown = fit(font, label, (int) w - 6);
		GuiDraw.small(graphics, font, shown, x + (w - GuiDraw.smallWidth(font, shown)) / 2f, y + 3, Theme.TEXT);
	}

	/** Word-wraps {@code text} to {@code width}, at most 3 lines. */
	private static List<String> wrap(Font font, String text, int width) {
		List<String> lines = new ArrayList<>();
		StringBuilder line = new StringBuilder();
		for (String word : text.split(" ")) {
			String next = line.isEmpty() ? word : line + " " + word;
			if (!line.isEmpty() && GuiDraw.smallWidth(font, next) > width) {
				lines.add(line.toString());
				line = new StringBuilder(word);
			} else {
				line = new StringBuilder(next);
			}
		}
		if (!line.isEmpty()) {
			lines.add(line.toString());
		}
		if (lines.size() > 3) {
			lines = new ArrayList<>(lines.subList(0, 3));
			lines.set(2, fit(font, lines.get(2) + " ...", width));
		}
		for (int i = 0; i < lines.size(); i++) {
			lines.set(i, fit(font, lines.get(i), width));
		}
		return lines;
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

	public static boolean mouseClicked(AbstractContainerScreen<?> screen, MouseButtonEvent event) {
		if (!handles(screen)) {
			return false;
		}
		if (panelAt != null && event.x() >= panelAt[0] && event.x() < panelAt[0] + PANEL_W
			&& event.y() >= panelAt[1] && event.y() < panelAt[1] + 15) {
			if (naming) {
				endNaming(true);
			}
			grab = new double[] {event.x() - panelAt[0], event.y() - panelAt[1]};
			return true;
		}
		for (Button button : List.copyOf(BUTTONS)) {
			if (button.over(event.x(), event.y())) {
				if (naming) {
					endNaming(false);
				}
				(button.right != null && dev.stray.client.input.MouseButtons.right(event) ? button.right : button.action).run();
				return true;
			}
		}
		if (naming) {
			endNaming(true);
		}
		// No clicking the tree by hand while a preset is being read or applied.
		return mode != Mode.IDLE;
	}

	private static void startNaming() {
		naming = true;
		draft = "";
		TextKeys.clear();
		//? if >=26.3 {
		Minecraft.getInstance().textInputManager().startTextInput(NAME_FIELD);
		//?}
	}

	private static void endNaming(boolean save) {
		if (!naming) {
			return;
		}
		naming = false;
		String name = draft.strip();
		draft = "";
		TextKeys.clear();
		//? if >=26.3 {
		Minecraft.getInstance().textInputManager().stopTextInput(NAME_FIELD);
		//?}
		if (save && !name.isEmpty()) {
			start(Mode.SAVE, name);
		}
	}

	public static boolean keyPressed(AbstractContainerScreen<?> screen, KeyEvent event) {
		if (!naming || !handles(screen)) {
			return false;
		}
		if (event.isEscape()) {
			endNaming(false);
		} else if (event.isConfirmation()) {
			endNaming(true);
		} else {
			TextKeys.key(event, NAME_FIELD);
		}
		return true;
	}

	private static boolean probing;
	private static boolean returning;
	private static int probeTick;

	/**
	 * While throttled: every 2 seconds click the HOTM menu's Chest item. If a new menu opens, the
	 * throttle is over: click its back arrow and carry on once the HOTM menu is back.
	 */
	private static void probe(Minecraft client, AbstractContainerScreen<?> screen) {
		AbstractContainerMenu menu = screen.getMenu();
		boolean onHotm = Text.strip(screen.getTitle().getString()).trim().equals(TITLE);
		int now = client.player.tickCount;
		if (onHotm && returning) {
			probing = false;
			returning = false;
			pageBefore = null;
			wait = 2;
			status = "Applying " + presetName + "...";
			return;
		}
		if (now - probeTick < PROBE_TICKS) {
			return;
		}
		probeTick = now;
		if (onHotm) {
			Slot chest = named(menu, "Heart of the Mountain Slot");
			if (chest == null) {
				chest = itemSlot(menu, net.minecraft.world.item.Items.CHEST);
			}
			if (chest == null) {
				probing = false; // nothing to test with: just carry on after the pause
				return;
			}
			client.gameMode.handleContainerInput(menu.containerId, chest.index, 0, ContainerInput.PICKUP, client.player);
			status = "Throttled: checking every 2s...";
		} else {
			Slot back = named(menu, "Go Back");
			if (back == null) {
				back = itemSlot(menu, net.minecraft.world.item.Items.ARROW);
			}
			if (back == null) {
				stop("Stopped: couldn't find the way back to the HOTM menu.");
				return;
			}
			client.gameMode.handleContainerInput(menu.containerId, back.index, 0, ContainerInput.PICKUP, client.player);
			returning = true;
			status = "Not throttled anymore: going back...";
		}
	}

	private static Slot itemSlot(AbstractContainerMenu menu, net.minecraft.world.item.Item item) {
		int end = Math.max(0, menu.slots.size() - 36);
		for (int i = 0; i < end; i++) {
			if (menu.slots.get(i).getItem().is(item)) {
				return menu.slots.get(i);
			}
		}
		return null;
	}

	/** Hypixel: "This menu has been throttled! Please slow down..." */
	public static void onChat(String plain) {
		if (mode == Mode.IDLE || plain == null) {
			return;
		}
		// "You must reach Tier 9 before unlocking this!" / "You must first unlock X before unlocking this!"
		if (plain.startsWith("You must") && plain.contains("before unlocking this")) {
			if (!lastClicked.isEmpty()) {
				blocked.add(lastClicked);
				tries.put(lastClicked, MAX_TRIES); // don't ask again this run
				inFlight.remove(lastClicked);
				awaitId = -1; // refused: the menu isn't reopened
			}
			return;
		}
		if (!plain.contains("This menu has been throttled")) {
			return;
		}
		awaitId = -1;
		// Clicks in flight may have been dropped: they time out without counting as a failed try.
		Minecraft client = Minecraft.getInstance();
		throttledTick = client.player == null ? 0 : client.player.tickCount;
		if (!probing) {
			probing = true;
			returning = false;
			probeTick = throttledTick; // first check in 2 seconds
		}
		status = "Throttled: checking every 2s...";
	}

	public static boolean charTyped(String typed) {
		if (!naming) {
			return false;
		}
		TextKeys.type(typed, NAME_FIELD);
		return true;
	}
}
