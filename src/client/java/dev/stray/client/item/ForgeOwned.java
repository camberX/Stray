package dev.stray.client.item;

import dev.stray.client.config.StrayConfig;
import dev.stray.client.location.SkyblockLocation;
import dev.stray.client.mining.MiningInfo;
import dev.stray.client.mixin.AbstractContainerScreenAccessor;
import dev.stray.client.render.GuiDraw;
import dev.stray.client.ui.ClickLook;
import dev.stray.client.ui.ContainerChrome;
import dev.stray.client.ui.SignatureLook;
import dev.stray.client.ui.Theme;
import dev.stray.client.util.Text;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.time.format.TextStyle;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Forge recipes: how many of each ingredient you have, in the tooltip. Only what the forge can
 * take counts, so your inventory and sacks, not the ender chest or backpacks.
 *
 * <p>The forge's menus list a recipe in the lore ({@code Items Required}, then lines like
 * {@code Enchanted Obsidian x16}). Where the ingredients are items of their own (Confirm Process
 * and the recipe menus), a panel beside the menu lists them all, and their tooltips get the count
 * too. Look only: it never clicks.
 */
public final class ForgeOwned {
	private static final Pattern INGREDIENT = Pattern.compile("(.+?)(?:\\s+x([\\d,]+))?");

	private ForgeOwned() {
	}

	/** The tooltip with your counts and the finish time in it, or null to leave it as it is. */
	public static List<Component> withOwned(ItemStack stack, List<Component> lines) {
		List<Component> counted = withCounts(stack, lines);
		List<Component> timed = withFinishTime(stack, counted == null ? lines : counted);
		return timed == null ? counted : timed;
	}

	private static List<Component> withCounts(ItemStack stack, List<Component> lines) {
		if (!StrayConfig.get().forgeOwned || !SkyblockLocation.inSkyblock || stack == null || stack.isEmpty() || lines == null) {
			return null;
		}
		Minecraft client = Minecraft.getInstance();
		if (client.player == null || !client.isSameThread() || !(client.gui.screen() instanceof ContainerScreen screen)) {
			return null;
		}
		int header = header(lines);
		if (header >= 0) {
			return withCounts(lines, header, client.player);
		}
		if (showsRecipe(screen)) {
			String id = idOf(stack);
			long need = id == null ? 0L : needed(screen, stack, id);
			if (need > 0L) {
				List<Component> out = new ArrayList<>(lines);
				out.add(Component.empty());
				out.add(count(Component.literal("You have: ").withStyle(ChatFormatting.GRAY), owned(client.player, id, need), need));
				unknownSacks(out, out.size());
				return out;
			}
		}
		return null;
	}

	// ------------------------------------------------------------------ when it is done

	private static final Pattern TIME = Pattern.compile("(Time Remaining|Duration): (\\d.*)");

	/**
	 * Behind {@code Time Remaining: 13h 51m 40s} the time on your clock when that slot is done, and behind
	 * a recipe's {@code Duration: 7h} when it would be if you started it now.
	 */
	private static List<Component> withFinishTime(ItemStack stack, List<Component> lines) {
		if (!StrayConfig.get().forgeOwned || !SkyblockLocation.inSkyblock || stack == null || stack.isEmpty() || lines == null) {
			return null;
		}
		Minecraft client = Minecraft.getInstance();
		if (client.player == null || !client.isSameThread() || !(client.gui.screen() instanceof ContainerScreen screen)) {
			return null;
		}
		boolean forge = plain(screen.getTitle()).equals("The Forge");
		if (!forge && header(lines) < 0) {
			return null;
		}
		for (int i = 0; i < lines.size(); i++) {
			Matcher matcher = TIME.matcher(plain(lines.get(i)));
			if (!matcher.matches() || forge != matcher.group(1).startsWith("Time")) {
				continue;
			}
			long left = MiningInfo.durationMs(matcher.group(2));
			if (left <= 0L) {
				return null;
			}
			long now = System.currentTimeMillis();
			long at = now + left;
			if (forge) {
				// The text can be older than now; the menu was read when it was new.
				long known = MiningInfo.forgeReadyAt(slotOf(screen, stack) - 9, plain(stack.getHoverName()));
				at = known > 0L && Math.abs(known - at) < 5 * 60_000L ? known : at;
			}
			List<Component> out = new ArrayList<>(lines);
			out.set(i, Component.empty().append(lines.get(i)).append(Component.literal(" - ").withStyle(ChatFormatting.DARK_GRAY))
				.append(Component.literal(clock(at, now)).withStyle(ChatFormatting.YELLOW)));
			return out;
		}
		return null;
	}

	private static int slotOf(ContainerScreen screen, ItemStack stack) {
		for (Slot slot : screen.getMenu().slots) {
			if (slot.getItem() == stack) {
				return slot.index;
			}
		}
		return -1;
	}

	/** Java goes by the language alone, but Linux has a setting of its own for how times are written. */
	private static final Locale TIME_LOCALE = timeLocale();

	private static Locale timeLocale() {
		for (String name : new String[]{"LC_ALL", "LC_TIME"}) {
			String value = System.getenv(name);
			Matcher matcher = Pattern.compile("([a-z]{2,3})_([A-Z]{2}).*").matcher(value == null ? "" : value);
			if (matcher.matches()) {
				return Locale.of(matcher.group(1), matcher.group(2));
			}
		}
		return Locale.getDefault(Locale.Category.FORMAT);
	}

	/** "18:05", "tomorrow 06:32" or "Sat 14:10", in the computer's time zone and way of writing the time. */
	static String clock(long at, long now) {
		ZoneId zone = ZoneId.systemDefault();
		ZonedDateTime done = Instant.ofEpochMilli(at).atZone(zone);
		long days = ChronoUnit.DAYS.between(Instant.ofEpochMilli(now).atZone(zone).toLocalDate(), done.toLocalDate());
		String time = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(TIME_LOCALE).format(done).replace('\u202F', ' ');
		if (days <= 0L) {
			return time;
		}
		String day = days == 1L ? "tomorrow" : days < 7L ? done.getDayOfWeek().getDisplayName(TextStyle.SHORT, Locale.ENGLISH)
			: DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH).format(done);
		return day + " " + time;
	}

	/** The line {@code Items Required} of a forge recipe, or -1. Garden visitors have one too, but no duration. */
	private static int header(List<Component> lines) {
		int header = -1;
		for (int i = 0; i < lines.size(); i++) {
			String text = plain(lines.get(i));
			if (header < 0 && (text.equals("Items Required") || text.equals("Items Required:"))) {
				header = i;
			} else if (header >= 0 && text.startsWith("Duration")) {
				return header;
			}
		}
		return -1;
	}

	private static List<Component> withCounts(List<Component> lines, int header, Player player) {
		List<Component> out = new ArrayList<>(lines);
		boolean any = false;
		int i = header + 1;
		for (; i < out.size(); i++) {
			String text = plain(out.get(i));
			if (text.isEmpty() || text.startsWith("Duration")) {
				break;
			}
			Matcher matcher = INGREDIENT.matcher(text);
			String id = matcher.matches() ? SackLive.idOf(matcher.group(1)) : null;
			if (id == null) {
				// Coins, or something Stray doesn't know.
				continue;
			}
			long need = matcher.group(2) == null ? 1L : Text.count(matcher.group(2));
			MutableComponent line = Component.empty().append(out.get(i)).append(Component.literal(" - have ").withStyle(ChatFormatting.DARK_GRAY));
			out.set(i, count(line, owned(player, SkyblockRecipes.normalize(id), need), need));
			any = true;
		}
		if (!any) {
			return null;
		}
		unknownSacks(out, i);
		return out;
	}

	/** What you have of an ingredient, and how many of those are built into a drill. */
	private record Owned(long count, long inDrill) {
	}

	/** The parts new drills are made from: a recipe asking for them doesn't upgrade the one in your drill. */
	private static final java.util.Set<String> BASE_PARTS = java.util.Set.of("DRILL_ENGINE", "FUEL_TANK");

	/** Upgrading a drill part takes the one before it, which is usually still in the drill. */
	private static Owned owned(Player player, String id, long need) {
		long have = ItemStorage.usable(player).getOrDefault(id, 0L);
		long built = have >= need || BASE_PARTS.contains(id) ? 0L : Math.min(need - have, ItemStorage.inDrills(player).getOrDefault(id, 0L));
		return new Owned(have + built, built);
	}

	private static MutableComponent count(MutableComponent line, Owned have, long need) {
		line.append(Component.literal(String.format(Locale.ROOT, "%,d", have.count)).withStyle(have.count >= need ? ChatFormatting.GREEN : ChatFormatting.RED));
		return have.inDrill == 0L ? line : line.append(Component.literal(" (in your drill)").withStyle(ChatFormatting.GRAY));
	}

	private static void unknownSacks(List<Component> out, int at) {
		if (!ItemStorage.sawSacks()) {
			out.add(at, Component.literal("Sacks not counted yet: open them once.").withStyle(ChatFormatting.DARK_GRAY));
		}
	}

	/** How many of id the forge recipe on screen takes; 0 when it isn't one of its ingredients. */
	private static long needed(ContainerScreen screen, ItemStack hovered, String id) {
		SkyblockRecipes.load();
		List<Slot> slots = screen.getMenu().slots;
		for (int i = 0; i < slots.size() - 36; i++) {
			ItemStack other = slots.get(i).getItem();
			if (other.isEmpty() || other == hovered) {
				continue;
			}
			String made = idOf(other);
			SkyblockRecipes.Recipe recipe = made == null || made.equals(id) ? null : SkyblockRecipes.get(made);
			if (recipe != null && "forge".equals(recipe.type()) && recipe.ingredients().containsKey(id)) {
				return recipe.ingredients().get(id);
			}
		}
		return 0L;
	}

	private static boolean showsRecipe(ContainerScreen screen) {
		String title = plain(screen.getTitle());
		return title.equals("Confirm Process") || title.endsWith(" Recipe");
	}

	// ------------------------------------------------------------------ the panel

	private static final int PAD = 11;
	private static final int SLOT = 16;
	private static final int ROW = 20;
	private static final int LINE = 12;
	private static final int MIN_WIDTH = 84;
	private static ContainerScreen shown;
	private static SkyblockRecipes.Recipe recipe;
	private static List<Row> rows = List.of();
	private static long nextCheck;

	/** Every ingredient of the forge recipe on screen, beside the menu. */
	public static void extract(AbstractContainerScreen<?> screen, GuiGraphicsExtractor graphics) {
		Minecraft client = Minecraft.getInstance();
		if (!StrayConfig.get().forgeOwned || !SkyblockLocation.inSkyblock || client.player == null
			|| !(screen instanceof ContainerScreen menu) || !showsRecipe(menu)) {
			shown = null;
			return;
		}
		long now = System.currentTimeMillis();
		if (menu != shown || now >= nextCheck) {
			shown = menu;
			nextCheck = now + 200L;
			recipe = recipeOn(menu);
			rows = recipe == null ? List.of() : rowsOf(recipe, menu);
		}
		if (recipe == null) {
			return;
		}
		List<Owned> owned = rows.stream().map(row -> owned(client.player, row.id, row.need)).toList();
		Theme.refresh();
		Font font = client.font;
		String title = "You have";
		// Only while the sacks are still missing from the counts.
		String note = ItemStorage.sawSacks() ? "" : "Open your sacks once";
		int widest = Math.max(font.width(title), font.width(note));
		for (int i = 0; i < rows.size(); i++) {
			Row row = rows.get(i);
			widest = Math.max(widest, SLOT + 4 + Math.max(font.width(row.name), font.width(number(owned.get(i).count) + need(row, owned.get(i)))));
		}
		// Sized and framed like the menu beside it, themed or not.
		boolean themed = ContainerChrome.applies(screen);
		int margin = ContainerChrome.margin(screen);
		AbstractContainerScreenAccessor access = (AbstractContainerScreenAccessor) screen;
		int left = access.stray$leftPos() - margin;
		int right = access.stray$leftPos() + access.stray$imageWidth() + margin;
		boolean onLeft = left - 8 >= widest + PAD * 2 || left >= screen.width - right;
		int room = (onLeft ? left : screen.width - right) - 8;
		if (room < MIN_WIDTH) {
			return; // no space beside the menu at this GUI scale
		}
		int w = Math.min(widest + PAD * 2, room);
		int h = PAD + LINE + rows.size() * ROW - (ROW - SLOT) + (note.isEmpty() ? 0 : LINE + 2) + PAD;
		int x = onLeft ? left - w - 4 : right + 4;
		int y = access.stray$topPos() - margin;
		if (themed) {
			ClickLook.solid(graphics, x, y, w, h, ClickLook.PANEL, StrayConfig.get().accentOutlines ? Theme.ACCENT : ClickLook.OUTLINE);
		} else {
			GuiDraw.panel(graphics, x, y, w, h, 5, Theme.HUD_WINDOW, Theme.HUD_LINE, Theme.ACCENT);
		}
		int label = themed ? SignatureLook.MUTED : Theme.MUTED;
		graphics.text(font, title, x + PAD, y + PAD, label, false);
		int rowY = y + PAD + LINE;
		int textX = x + PAD + SLOT + 4;
		for (int i = 0; i < rows.size(); i++) {
			Row row = rows.get(i);
			ClickLook.solid(graphics, x + PAD, rowY, SLOT, SLOT, ClickLook.FILL, ClickLook.OUTLINE);
			graphics.item(row.icon, x + PAD, rowY);
			long have = owned.get(i).count;
			String count = number(have);
			graphics.text(font, fit(font, row.name, x + w - PAD - textX), textX, rowY, Theme.TEXT, false);
			graphics.text(font, count, textX, rowY + 9, have >= row.need ? ENOUGH : MISSING, false);
			graphics.text(font, need(row, owned.get(i)), textX + font.width(count), rowY + 9, label, false);
			rowY += ROW;
		}
		if (!note.isEmpty()) {
			graphics.text(font, fit(font, note, w - PAD * 2), x + PAD, rowY + 2, label, false);
		}
	}

	private record Row(String id, String name, ItemStack icon, long need) {
	}

	private static List<Row> rowsOf(SkyblockRecipes.Recipe recipe, ContainerScreen screen) {
		// The menu and your inventory have the real items; anything else gets Stray's icon for it.
		Map<String, ItemStack> seen = new java.util.HashMap<>();
		for (Slot slot : screen.getMenu().slots) {
			String id = slot.getItem().isEmpty() ? null : idOf(slot.getItem());
			if (id != null) {
				seen.putIfAbsent(id, slot.getItem());
			}
		}
		List<Row> out = new ArrayList<>();
		for (Map.Entry<String, Long> entry : recipe.ingredients().entrySet()) {
			String id = entry.getKey();
			if (!"SKYBLOCK_COIN".equals(id)) {
				out.add(new Row(id, RawmatsTracker.nameOf(id), seen.containsKey(id) ? seen.get(id) : ForgeCraft.iconOf(id), entry.getValue()));
			}
		}
		out.sort(java.util.Comparator.comparing(Row::name));
		return out;
	}

	private static String number(long value) {
		return String.format(Locale.ROOT, "%,d", value);
	}

	private static String need(Row row, Owned have) {
		return " / " + number(row.need) + (have.inDrill > 0L ? " in your drill" : "");
	}

	private static final int ENOUGH = 0xFF55FF55;
	private static final int MISSING = 0xFFFF5555;

	private static String fit(Font font, String text, int width) {
		if (font.width(text) <= width) {
			return text;
		}
		String cut = text;
		while (!cut.isEmpty() && font.width(cut + "...") > width) {
			cut = cut.substring(0, cut.length() - 1);
		}
		return cut.stripTrailing() + "...";
	}

	/** The forge recipe whose result and at least one ingredient are in the menu, or null. */
	private static SkyblockRecipes.Recipe recipeOn(ContainerScreen screen) {
		SkyblockRecipes.load();
		java.util.Set<String> ids = new java.util.LinkedHashSet<>();
		List<Slot> slots = screen.getMenu().slots;
		for (int i = 0; i < slots.size() - 36; i++) {
			ItemStack stack = slots.get(i).getItem();
			String id = stack.isEmpty() ? null : idOf(stack);
			if (id != null) {
				ids.add(id);
			}
		}
		for (String id : ids) {
			SkyblockRecipes.Recipe made = SkyblockRecipes.get(id);
			if (made != null && "forge".equals(made.type()) && made.ingredients().keySet().stream().anyMatch(ids::contains)) {
				return made;
			}
		}
		return null;
	}

	private static String idOf(ItemStack stack) {
		String id = ItemIds.skyblockId(stack);
		if (id == null) {
			Component name = stack.get(DataComponents.CUSTOM_NAME);
			id = name == null ? null : SackLive.idOf(plain(name));
		}
		return id == null ? null : SkyblockRecipes.normalize(id);
	}

	private static String plain(Component text) {
		return Text.strip(text.getString()).trim();
	}
}
