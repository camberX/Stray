package dev.stray.client.menu;

import dev.stray.client.config.StrayConfig;
import dev.stray.client.render.GuiDraw;
import dev.stray.client.ui.MenuFont;
import dev.stray.client.ui.ShadowLook;
import dev.stray.client.ui.SignatureLook;
import dev.stray.client.ui.Theme;
import dev.stray.client.util.Chat;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.inventory.Slot;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Experiment solver (Experimentation Table), like SkyHanni's helper: it only shows things and
 * never clicks for you.
 * <ul>
 * <li>Chronomatron: remembers the pattern while it's shown, then outlines the next slot to click
 * and the one after.</li>
 * <li>Ultrasequencer: remembers the numbers while they're shown and keeps them on the slots
 * during your turn, with the next two outlined.</li>
 * <li>Prevent misclicks: during your turn, a click on a wrong colour (Chronomatron) or slot
 * (Ultrasequencer) is dropped.</li>
 * <li>Superpairs: every card revealed stays shown on its slot, tooltip included; known pairs and
 * power-ups get their own colours, matched cards step back.</li>
 * <li>Max clicks alert: once a Chronomatron or Ultrasequencer round passes the most extra
 * Superpairs clicks the chosen stake gives, a sound and a chat line.</li>
 * </ul>
 * Steps aside while Auto Experiments (full edition) plays the same experiment.
 */
public final class ExperimentSolver {
	private static final Pattern ROUND = Pattern.compile("Round: (\\d+)");
	private static final Pattern MAX_CLICKS = Pattern.compile("(?:Chain|Series) of (\\d+)");
	private static final Pattern NUMBER = Pattern.compile("\\d+");

	private static final int NEXT_DEFAULT = 0xE05FD35F;
	private static final int AFTER_DEFAULT = 0xB0F0B030;
	private static final int POWERUP = 0x70E070A0;

	private enum Game {
		NONE, CHRONOMATRON, ULTRASEQUENCER, SUPERPAIRS
	}

	private static Game game = Game.NONE;
	private static int containerId = -1;

	// Chronomatron: the pattern shown this round, the slot glinting last tick, and your progress.
	private static final List<Integer> chronoPattern = new ArrayList<>();
	private static int chronoGlinting = -1;
	private static boolean chronoWatching;
	private static int progress;

	// Ultrasequencer: number (1 first) to slot.
	private static final Map<Integer, Integer> ultraOrder = new HashMap<>();
	private static final Map<Integer, Integer> ultraNumberAt = new HashMap<>();

	// Superpairs: what each slot showed when revealed, and since when it has stayed revealed.
	private static final Map<Integer, ItemStack> pairsSeen = new HashMap<>();
	private static final Map<Integer, String> pairsKey = new HashMap<>();
	private static final Map<Integer, Long> pairsUp = new HashMap<>();

	// Max clicks alert: the stakes offered (slot to max round) and the one picked.
	private static final Map<Integer, Integer> stakes = new HashMap<>();
	private static int maxRound = -1;
	private static boolean alerted;

	private ExperimentSolver() {
	}

	private static boolean on() {
		return StrayConfig.get().experimentSolver;
	}

	/**
	 * Auto Experiments (full edition) plays this game itself: the solver stays out of it. It
	 * plays Chronomatron and Ultrasequencer whenever it's on, Superpairs only with its own
	 * Superpairs option.
	 */
	private static boolean autoPlays(Game game) {
		if (dev.stray.Edition.LEGIT) {
			return false;
		}
		StrayConfig config = StrayConfig.get();
		if (!config.autoExperimentsEnabled) {
			return false;
		}
		return game != Game.SUPERPAIRS || config.autoExperimentsSuperpairs;
	}

	/** Client tick: follows the open experiment. */
	public static void tick(Minecraft client) {
		Screen screen = client.gui.screen();
		if (!on() || !(screen instanceof AbstractContainerScreen<?> container)) {
			reset();
			return;
		}
		String title = ChatFormatting.stripFormatting(screen.getTitle().getString());
		if (title == null) {
			title = "";
		}
		List<Slot> slots = container.getMenu().slots;
		if (title.endsWith("Stakes")) {
			readStakes(slots);
			game = Game.NONE;
			return;
		}
		Game now = title.startsWith("Chronomatron (") ? Game.CHRONOMATRON
			: title.startsWith("Ultrasequencer (") ? Game.ULTRASEQUENCER
			: title.startsWith("Superpairs (") && StrayConfig.get().experimentSuperpairs ? Game.SUPERPAIRS : Game.NONE;
		if (autoPlays(now)) {
			now = Game.NONE;
		}
		if (now != game || container.getMenu().containerId != containerId) {
			clearGame();
			game = now;
			containerId = container.getMenu().containerId;
		}
		if (slots.size() < 54) {
			return;
		}
		switch (game) {
			case CHRONOMATRON -> chronomatron(slots);
			case ULTRASEQUENCER -> ultrasequencer(slots);
			case SUPERPAIRS -> superpairs(slots);
			default -> {
			}
		}
		if (game == Game.CHRONOMATRON || game == Game.ULTRASEQUENCER) {
			maxClicks(client, slots);
		}
	}

	private static void reset() {
		game = Game.NONE;
		containerId = -1;
		clearGame();
	}

	private static void clearGame() {
		chronoPattern.clear();
		chronoGlinting = -1;
		chronoWatching = false;
		progress = 0;
		ultraOrder.clear();
		ultraNumberAt.clear();
		pairsSeen.clear();
		pairsKey.clear();
		pairsUp.clear();
		alerted = false;
	}

	private static String name(ItemStack stack) {
		String name = ChatFormatting.stripFormatting(stack.getHoverName().getString());
		return name == null ? "" : name.trim();
	}

	/** Your turn: slot 49 shows the timer (watch phase: "Remember the pattern!"). */
	private static boolean yourTurn(List<Slot> slots) {
		ItemStack center = slots.get(49).getItem();
		String name = name(center).toLowerCase(Locale.ROOT);
		if (name.contains("timer")) {
			return true;
		}
		if (name.contains("remember")) {
			return false;
		}
		return center.is(Items.GLOWSTONE);
	}

	// ------------------------------------------------------------------ Chronomatron

	private static void chronomatron(List<Slot> slots) {
		if (yourTurn(slots)) {
			chronoWatching = false;
			chronoGlinting = -1;
			return;
		}
		if (!chronoWatching) {
			// A new round is shown: the whole pattern again, one longer.
			chronoWatching = true;
			chronoPattern.clear();
			progress = 0;
		}
		int glinting = -1;
		for (int i = 10; i <= 43; i++) {
			if (slots.get(i).getItem().hasFoil()) {
				glinting = i;
				break;
			}
		}
		if (glinting != -1 && glinting != chronoGlinting) {
			chronoPattern.add(glinting);
		}
		chronoGlinting = glinting;
	}

	// ------------------------------------------------------------------ Ultrasequencer

	private static void ultrasequencer(List<Slot> slots) {
		Map<Integer, Integer> shown = new HashMap<>();
		for (int i = 9; i <= 44; i++) {
			ItemStack stack = slots.get(i).getItem();
			if (!stack.isEmpty() && NUMBER.matcher(name(stack)).matches()) {
				shown.put(stack.getCount(), i);
			}
		}
		if (!shown.isEmpty() && !yourTurn(slots)) {
			// The numbers are on show: a new round (or the same one) to remember.
			if (!shown.equals(ultraOrder)) {
				ultraOrder.clear();
				ultraOrder.putAll(shown);
				ultraNumberAt.clear();
				for (Map.Entry<Integer, Integer> entry : shown.entrySet()) {
					ultraNumberAt.put(entry.getValue(), entry.getKey());
				}
				progress = 0;
			}
		}
	}

	// ------------------------------------------------------------------ Superpairs

	private static boolean hiddenCard(ItemStack stack) {
		return stack.is(Items.STAINED_GLASS.pick(DyeColor.CYAN));
	}

	private static void superpairs(List<Slot> slots) {
		long now = System.currentTimeMillis();
		for (int i = 9; i <= 44; i++) {
			ItemStack stack = slots.get(i).getItem();
			if (stack.isEmpty() || hiddenCard(stack) || stack.is(Items.STAINED_GLASS_PANE.pick(DyeColor.BLACK))) {
				pairsUp.remove(i);
				continue;
			}
			String name = name(stack);
			if (name.isEmpty()) {
				continue;
			}
			pairsSeen.put(i, stack.copy());
			pairsKey.put(i, BuiltInRegistries.ITEM.getKey(stack.getItem()) + "|" + name);
			pairsUp.putIfAbsent(i, now);
		}
	}

	private static boolean powerup(String key) {
		String name = key.substring(key.indexOf('|') + 1).toLowerCase(Locale.ROOT);
		return name.contains("instant find") || name.contains("click") || name.contains("powerup") || name.contains("power-up");
	}

	// ------------------------------------------------------------------ max clicks alert

	private static void readStakes(List<Slot> slots) {
		for (int i = 20; i <= 24 && i < slots.size(); i++) {
			ItemLore lore = slots.get(i).getItem().get(DataComponents.LORE);
			if (lore == null) {
				continue;
			}
			for (Component line : lore.lines()) {
				Matcher m = MAX_CLICKS.matcher(ChatFormatting.stripFormatting(line.getString()));
				if (m.find()) {
					stakes.put(i, Integer.parseInt(m.group(1)));
					break;
				}
			}
		}
	}

	private static void maxClicks(Minecraft client, List<Slot> slots) {
		if (alerted || maxRound < 0 || !StrayConfig.get().experimentMaxClicksAlert) {
			return;
		}
		Matcher m = ROUND.matcher(name(slots.get(4).getItem()));
		if (!m.find()) {
			return;
		}
		int round = Integer.parseInt(m.group(1));
		// Ultrasequencer counts one round earlier (as SkyHanni notes, a Hypixel quirk).
		int limit = game == Game.ULTRASEQUENCER ? maxRound - 1 : maxRound;
		if (round > limit) {
			alerted = true;
			if (client.player != null) {
				client.player.playSound(SoundEvents.NOTE_BLOCK_PLING.value(), 1f, 1.6f);
				client.player.sendSystemMessage(Chat.line("Experiment: §fmax extra Superpairs clicks reached§7, you can stop here."));
			}
		}
	}

	// ------------------------------------------------------------------ clicks

	/**
	 * A slot click in the open screen (before it's sent). Returns true to drop it (a wrong
	 * colour or slot during your turn, with Prevent misclicks on).
	 */
	public static boolean onClick(AbstractContainerScreen<?> screen, Slot slot) {
		if (!on() || slot == null) {
			return false;
		}
		String title = ChatFormatting.stripFormatting(screen.getTitle().getString());
		if (title != null && title.endsWith("Stakes")) {
			Integer max = stakes.get(slot.index);
			if (max != null) {
				maxRound = max;
				alerted = false;
			}
			return false;
		}
		List<Slot> slots = screen.getMenu().slots;
		if (slots.size() < 54 || slot.index < 9 || slot.index > 44 || !yourTurn(slots)) {
			return false;
		}
		boolean prevent = StrayConfig.get().experimentPreventMisclicks;
		if (game == Game.CHRONOMATRON && progress < chronoPattern.size()) {
			ItemStack want = slots.get(chronoPattern.get(progress)).getItem();
			if (slot.getItem().getItem() == want.getItem()) {
				progress++;
				return false;
			}
			return prevent;
		}
		if (game == Game.ULTRASEQUENCER) {
			Integer want = ultraOrder.get(progress + 1);
			if (want == null) {
				return false;
			}
			if (slot.index == want) {
				progress++;
				return false;
			}
			return prevent;
		}
		return false;
	}

	// ------------------------------------------------------------------ drawing

	/** Over a slot, after its item is drawn (slot coordinates are the screen's). */
	public static void drawSlot(AbstractContainerScreen<?> screen, GuiGraphicsExtractor graphics, Slot slot) {
		if (game == Game.NONE || !on() || slot.index < 9 || slot.index > 44 || screen.getMenu().containerId != containerId) {
			return;
		}
		StrayConfig config = StrayConfig.get();
		int x = slot.x;
		int y = slot.y;
		List<Slot> slots = screen.getMenu().slots;
		if (slots.size() < 54) {
			return;
		}
		switch (game) {
			case CHRONOMATRON -> {
				if (!yourTurn(slots)) {
					return;
				}
				if (progress < chronoPattern.size() && chronoPattern.get(progress) == slot.index) {
					tile(graphics, x, y, next(config), true);
				} else if (progress + 1 < chronoPattern.size() && chronoPattern.get(progress + 1) == slot.index) {
					tile(graphics, x, y, after(config), false);
				}
			}
			case ULTRASEQUENCER -> {
				Integer number = ultraNumberAt.get(slot.index);
				if (number == null || number <= progress || !yourTurn(slots)) {
					return;
				}
				tile(graphics, x, y, number == progress + 1 ? next(config) : number == progress + 2 ? after(config) : 0, number == progress + 1);
				Font font = Minecraft.getInstance().font;
				Component text = MenuFont.shadow(String.valueOf(number));
				GuiDraw.text(graphics, font, text, x + (16f - font.width(text)) * 0.5f, y + 4f, 1f, SignatureLook.TEXT, true);
			}
			case SUPERPAIRS -> superpairsSlot(graphics, slot, x, y, config);
			default -> {
			}
		}
	}

	private static void superpairsSlot(GuiGraphicsExtractor graphics, Slot slot, int x, int y, StrayConfig config) {
		String key = pairsKey.get(slot.index);
		if (key == null) {
			return;
		}
		if (!hiddenCard(slot.getItem())) {
			// Revealed and staying revealed: a matched pair, out of play, so it steps back.
			Long since = pairsUp.get(slot.index);
			if (since != null && System.currentTimeMillis() - since > 1400) {
				GuiDraw.roundedFine(graphics, x, y, 16, 16, SignatureLook.CONTROL_R, Theme.withAlpha(SignatureLook.BG, 0x99));
			}
			return;
		}
		// Hidden but seen before: the card stays shown, and its edge says what it's worth now.
		boolean pair = pairCount(key) >= 2;
		tile(graphics, x, y, powerup(key) ? POWERUP : pair ? next(config) : 0, pair);
		ItemStack seen = pairsSeen.get(slot.index);
		if (seen != null) {
			graphics.item(seen, x, y);
			graphics.itemDecorations(Minecraft.getInstance().font, seen, x, y);
		}
	}

	/** The remembered card on a hidden Superpairs slot, or null: its tooltip replaces the "?" one. */
	public static ItemStack remembered(AbstractContainerScreen<?> screen, Slot slot) {
		if (game != Game.SUPERPAIRS || !on() || slot == null || screen.getMenu().containerId != containerId || !hiddenCard(slot.getItem())) {
			return null;
		}
		return pairsSeen.get(slot.index);
	}

	/** Hidden slots remembered with this card. */
	private static int pairCount(String key) {
		Minecraft client = Minecraft.getInstance();
		if (!(client.gui.screen() instanceof AbstractContainerScreen<?> screen)) {
			return 0;
		}
		int count = 0;
		for (Map.Entry<Integer, String> entry : pairsKey.entrySet()) {
			if (entry.getValue().equals(key) && entry.getKey() < screen.getMenu().slots.size()
				&& hiddenCard(screen.getMenu().slots.get(entry.getKey()).getItem())) {
				count++;
			}
		}
		return count;
	}

	/** The next click's colour: the accent, unless it was changed from the default. */
	private static int next(StrayConfig config) {
		return config.experimentNextArgb == NEXT_DEFAULT ? Theme.withAlpha(SignatureLook.accent(), 0xC0) : config.experimentNextArgb;
	}

	/** The click after it: a fainter accent, unless it was changed from the default. */
	private static int after(StrayConfig config) {
		return config.experimentAfterArgb == AFTER_DEFAULT ? Theme.withAlpha(SignatureLook.accent(), 0x58) : config.experimentAfterArgb;
	}

	/** A slot like the terminals' ones: the theme's sunk tile, filled with the colour (0 for none), glowing if it's the one to click. */
	private static void tile(GuiGraphicsExtractor graphics, int x, int y, int argb, boolean glow) {
		float r = SignatureLook.CONTROL_R;
		if (glow) {
			ShadowLook.halo(graphics, x, y, 16, 16, r, 5f, Theme.withAlpha(argb, 0x90));
		}
		GuiDraw.roundedFine(graphics, x, y, 16, 16, r, 0xFF000000 | SignatureLook.PICKED);
		if (argb != 0) {
			GuiDraw.roundedFine(graphics, x, y, 16, 16, r, argb);
		}
		GuiDraw.hairline(graphics, x, y, 16, 16, r, argb == 0 ? SignatureLook.LINE_HOT : 0xFF000000 | argb);
	}
}
