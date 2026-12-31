package dev.stray.client.farming;

import dev.stray.client.util.Text;
import dev.stray.client.combat.OdinClicks;
import dev.stray.client.config.StrayConfig;
import dev.stray.client.farming.DnaAnalyzerSolver.Color;
import dev.stray.client.farming.DnaAnalyzerSolver.Solution;
import dev.stray.client.item.ItemAppearance;
import dev.stray.client.mixin.AbstractContainerScreenAccessor;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundContainerSetContentPacket;
import net.minecraft.network.protocol.game.ClientboundContainerSetSlotPacket;
import net.minecraft.network.protocol.game.ClientboundOpenScreenPacket;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * Auto-clicks the next SkyHanni DNA analyzer swap in Crop Analyzer menus
 * whose window title is the mutation name plus {@code DNA}, e.g.
 * {@code Ashwreath DNA} or {@code All-in Aloe DNA}.
 */
public final class AutoDna {
	private static final int HIGHLIGHT = 0x8000C853;
	private static final int CLOSE_SLOT = 49;
	private static final int FIRST_SLOT = 9;
	private static final int LAST_SLOT = 44;
	private static final int INFO_SLOT = 4;

	private static boolean inInventory;
	private static String packetTitle = "";
	private static boolean fakeInventory;
	private static Solution board = Solution.none();
	private static String boardKey = "";
	private static int pendingA = -1;
	private static int pendingB = -1;
	private static boolean clickedFirst;
	private static boolean waitingForUpdate;
	private static long lastClick;

	private AutoDna() {
	}

	public static void init() {
		ScreenEvents.BEFORE_INIT.register((client, screen, scaledWidth, scaledHeight) -> {
			if (screen instanceof AbstractContainerScreen<?> container) {
				ScreenEvents.afterExtract(screen).register((opened, graphics, mouseX, mouseY, tickDelta) ->
					afterRender(container, graphics)
				);
			}
		});
	}

	public static void reset() {
		inInventory = false;
		packetTitle = "";
		resetBoard();
	}

	private static void resetBoard() {
		fakeInventory = false;
		board = Solution.none();
		boardKey = "";
		clearPending();
	}

	public static void onOpen(Screen screen) {
		if (screen == null) {
			reset();
			return;
		}
		inInventory = isDnaInventory(screen);
		resetBoard();
		if (inInventory) {
			Minecraft.getInstance().execute(AutoDna::readBoard);
		}
	}

	public static void onPacket(Packet<?> packet) {
		if (packet instanceof ClientboundOpenScreenPacket open) {
			packetTitle = plain(open.getTitle());
			inInventory = isDnaTitle(packetTitle);
			resetBoard();
		} else if (!(packet instanceof ClientboundContainerSetSlotPacket
			|| packet instanceof ClientboundContainerSetContentPacket)) {
			return;
		}
		Minecraft.getInstance().execute(AutoDna::readBoard);
	}

	public static boolean shouldBlock(int slotId) {
		return enabled() && StrayConfig.get().autoDnaBlockClose && slotId == CLOSE_SLOT;
	}

	public static void tick(Minecraft client) {
		if (!(client.gui.screen() instanceof AbstractContainerScreen<?> screen)) {
			return;
		}
		if (!inInventory || waitingForUpdate) {
			readBoard();
		}
		if (!enabled() || waitingForUpdate || pendingA < 0 || pendingB < 0) {
			return;
		}
		if (clickedFirst || screen.getMenu().getCarried().isEmpty()) {
			clickIfReady(screen);
		}
	}

	private static void clickIfReady(AbstractContainerScreen<?> screen) {
		long now = System.currentTimeMillis();
		if (now - lastClick < delay()) {
			return;
		}
		ContainerInput type = StrayConfig.get().autoDnaMiddleClick
			? ContainerInput.CLONE
			: ContainerInput.PICKUP;
		OdinClicks.guiClick(screen.getMenu().containerId, clickedFirst ? pendingB : pendingA, 0, type);
		lastClick = now;
		if (clickedFirst) {
			pendingA = -1;
			pendingB = -1;
			waitingForUpdate = true;
		}
		clickedFirst = !clickedFirst;
	}

	private static void readBoard() {
		Minecraft client = Minecraft.getInstance();
		if (!(client.gui.screen() instanceof AbstractContainerScreen<?> screen)) {
			return;
		}
		if (!isDnaInventory(screen)) {
			if (inInventory) {
				reset();
			}
			return;
		}
		inInventory = true;
		List<Slot> slots = screen.getMenu().slots;
		if (pendingA >= 0 && pendingB >= 0 && !waitingForUpdate
			|| slots.size() <= LAST_SLOT
			|| !screen.getMenu().getCarried().isEmpty()) {
			return;
		}

		Color[][] columns = new Color[DnaAnalyzerSolver.COLUMNS][DnaAnalyzerSolver.ROWS];
		boolean empty = false;
		boolean unknown = false;
		for (int slotId = FIRST_SLOT; slotId <= LAST_SLOT; slotId++) {
			ItemStack stack = slots.get(slotId).getItem();
			if (stack == null || stack.isEmpty()) {
				empty = true;
				continue;
			}
			Color color = colorOf(stack);
			unknown |= color == null;
			columns[slotId % 9][slotId / 9 - 1] = color;
		}
		if (empty) {
			return;
		}
		fakeInventory = unknown;
		if (unknown) {
			board = Solution.none();
			clearPending();
			return;
		}

		for (Color[] column : columns) {
			if (new HashSet<>(List.of(column)).size() != column.length) {
				return;
			}
		}
		String key = Arrays.deepToString(columns);
		if (waitingForUpdate && key.equals(boardKey)) {
			return;
		}
		boardKey = key;
		waitingForUpdate = false;
		board = DnaAnalyzerSolver.solve(columns, StrayConfig.get().autoDnaAllowEnds);
		armNextSwap();
	}

	private static void armNextSwap() {
		pendingA = -1;
		pendingB = -1;
		clickedFirst = false;
		if (board.reachable() && !board.swaps().isEmpty()) {
			DnaAnalyzerSolver.Swap next = board.swaps().getLast();
			pendingA = next.a().slot();
			pendingB = next.b().slot();
		}
	}

	private static void afterRender(AbstractContainerScreen<?> screen, GuiGraphicsExtractor graphics) {
		if (enabled()) {
			highlight(graphics, screen, pendingA);
			highlight(graphics, screen, pendingB);
		}
	}

	private static void highlight(GuiGraphicsExtractor graphics, AbstractContainerScreen<?> screen, int slotId) {
		if (slotId < 0 || slotId >= screen.getMenu().slots.size()) {
			return;
		}
		Slot slot = screen.getMenu().getSlot(slotId);
		int x = ((AbstractContainerScreenAccessor) screen).stray$leftPos() + slot.x;
		int y = ((AbstractContainerScreenAccessor) screen).stray$topPos() + slot.y;
		graphics.fill(x, y, x + 16, y + 16, HIGHLIGHT);
	}

	private static void clearPending() {
		pendingA = -1;
		pendingB = -1;
		clickedFirst = false;
		waitingForUpdate = false;
		lastClick = 0;
	}

	private static boolean enabled() {
		return StrayConfig.get().autoDnaEnabled && inInventory && !fakeInventory;
	}

	private static long delay() {
		StrayConfig config = StrayConfig.get();
		int extra = config.autoDnaDelayVariety <= 0
			? 0
			: (int) (Math.random() * (config.autoDnaDelayVariety + 1));
		return (long) config.autoDnaClickDelay + extra;
	}

	private static boolean isDnaInventory(Screen screen) {
		if (isDnaTitle(plain(screen.getTitle())) || isDnaTitle(packetTitle)) {
			return true;
		}
		if (!(screen instanceof AbstractContainerScreen<?> container) || container.getMenu().slots.size() <= INFO_SLOT) {
			return false;
		}
		boolean prior = ItemAppearance.suppress();
		try {
			return isDnaTitle(plain(container.getMenu().slots.get(INFO_SLOT).getItem().getHoverName()));
		} finally {
			ItemAppearance.resume(prior);
		}
	}

	private static boolean isDnaTitle(String plain) {
		String folded = plain.toLowerCase(Locale.ROOT);
		return folded.endsWith(" dna") && folded.length() > 4
			&& !folded.contains("shard") && !folded.contains("ultimate");
	}

	private static Color colorOf(ItemStack stack) {
		boolean prior = ItemAppearance.suppress();
		try {
			Component hover = stack.getHoverName();
			Color color = colorOfName(hover, stack);
			Component custom = stack.get(DataComponents.CUSTOM_NAME);
			return color == null && custom != hover ? colorOfName(custom, stack) : color;
		} finally {
			ItemAppearance.resume(prior);
		}
	}

	private static Color colorOfName(Component hover, ItemStack stack) {
		if (hover == null) {
			return null;
		}
		String name = plain(hover);
		boolean dna = inInventory || name.toUpperCase(Locale.ROOT).contains("DNA");
		if (dna) {
			Color fromCode = firstLegacyColor(toLegacy(hover));
			Color styled = fromCode != null ? fromCode : firstColor(hover);
			if (styled != null) {
				return styled;
			}
		}
		Color named = colorWord(name);
		return named == null && dna
			? colorWord(BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath())
			: named;
	}

	private static Color colorWord(String plain) {
		String folded = plain.toLowerCase(Locale.ROOT);
		if (folded.contains("red")) {
			return Color.RED;
		}
		if (folded.contains("yellow") || folded.contains("gold") || folded.contains("orange")) {
			return Color.YELLOW;
		}
		if (folded.contains("blue") || folded.contains("cyan") || folded.contains("aqua")) {
			return Color.BLUE;
		}
		return folded.contains("green") || folded.contains("lime") ? Color.GREEN : null;
	}

	private static String toLegacy(Component component) {
		StringBuilder out = new StringBuilder();
		component.visit((style, text) -> {
			ChatFormatting formatting = text.isEmpty() ? null : formattingOf(style);
			if (formatting != null) {
				out.append(formatting);
			}
			out.append(text);
			return Optional.empty();
		}, Style.EMPTY);
		return out.toString().replaceAll("§r(§[0-9a-f])", "$1");
	}

	private static Color firstColor(Component component) {
		return component.visit(
			(style, text) -> text.isEmpty() ? Optional.empty() : Optional.ofNullable(colorOf(formattingOf(style))),
			Style.EMPTY
		).orElse(null);
	}

	private static Color firstLegacyColor(String legacy) {
		String rest = legacy.replaceFirst("^(?:§[fFrR7])+", "");
		while (rest.length() >= 2 && rest.charAt(0) == '\u00A7') {
			char code = Character.toLowerCase(rest.charAt(1));
			Color color = colorOf(ChatFormatting.getByCode(code));
			if (color != null) {
				return color;
			}
			if ("klmnor".indexOf(code) < 0) {
				break;
			}
			rest = rest.substring(2);
		}
		return null;
	}

	private static ChatFormatting formattingOf(Style style) {
		TextColor color = style.getColor();
		if (color == null) {
			return null;
		}
		ChatFormatting named = namedColor(color.serialize());
		return named != null ? named : nearestNamed(color.getValue());
	}

	private static ChatFormatting namedColor(String serialized) {
		if (serialized == null || serialized.isEmpty() || serialized.charAt(0) == '#') {
			return null;
		}
		String key = serialized.toUpperCase(Locale.ROOT);
		for (ChatFormatting formatting : ChatFormatting.values()) {
			if (formatting.name().equals(key) && TextColor.fromLegacyFormat(formatting) != null) {
				return formatting;
			}
		}
		return null;
	}

	private static ChatFormatting nearestNamed(int rgb) {
		int best = Integer.MAX_VALUE;
		ChatFormatting found = null;
		for (ChatFormatting formatting : ChatFormatting.values()) {
			TextColor color = TextColor.fromLegacyFormat(formatting);
			if (color == null) {
				continue;
			}
			int value = color.getValue();
			int dr = ((rgb >> 16) & 0xFF) - ((value >> 16) & 0xFF);
			int dg = ((rgb >> 8) & 0xFF) - ((value >> 8) & 0xFF);
			int db = (rgb & 0xFF) - (value & 0xFF);
			int dist = dr * dr + dg * dg + db * db;
			if (dist < best) {
				best = dist;
				found = formatting;
			}
		}
		return best <= 48 * 48 * 3 ? found : null;
	}

	private static Color colorOf(ChatFormatting formatting) {
		if (formatting == null) {
			return null;
		}
		return switch (formatting) {
			case RED, DARK_RED -> Color.RED;
			case YELLOW, GOLD -> Color.YELLOW;
			case BLUE, DARK_BLUE, AQUA, DARK_AQUA -> Color.BLUE;
			case GREEN, DARK_GREEN -> Color.GREEN;
			default -> null;
		};
	}

	private static String plain(Component component) {
		if (component == null) {
			return "";
		}
		StringBuilder visited = new StringBuilder();
		component.visit((style, text) -> {
			visited.append(text);
			return Optional.empty();
		}, Style.EMPTY);
		String fromVisit = plain(visited.toString());
		String fromGet = plain(component.getString());
		return fromVisit.isEmpty()
			|| !fromVisit.toLowerCase(Locale.ROOT).contains("dna") && fromGet.toLowerCase(Locale.ROOT).contains("dna")
			? fromGet
			: fromVisit;
	}

	private static String plain(String value) {
		if (value == null || value.isEmpty()) {
			return "";
		}
		String text = ChatFormatting.stripFormatting(value);
		if (text == null) {
			text = value;
		}
		return Text.collapse(Text.strip(text)
			.replace('\u00A0', ' ')
			.replace('\u202F', ' '))
			.trim();
	}
}
