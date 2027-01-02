package dev.stray.client.farming;

import net.minecraft.world.item.DyeColor;
import com.mojang.blaze3d.platform.InputConstants;
import dev.stray.client.config.StrayConfig;
import dev.stray.client.item.ItemIds;
import dev.stray.client.render.GuiDraw;
import dev.stray.client.ui.Theme;
import dev.stray.client.util.TabList;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

final class GardenPlotsWidget {
	private static final Pattern PLOT_SIZE = Pattern.compile("(\\d+)\\s*(?:x|:)?\\s*(\\d+)?");
	static final int[] PLOT_TO_SLOT = {
		12, 7, 11, 13, 17,
		6, 8, 16, 18, 2,
		10, 14, 22, 1, 3,
		5, 9, 15, 19, 21,
		23, 0, 4, 20, 24
	};
	/** Skyblock ids to pick from, with the vanilla item for ids {@link ItemIds} can't resolve. */
	private static final List<CustomIcon> CUSTOM_ICONS = List.of(
		new CustomIcon("", Items.AIR),
		new CustomIcon("WHEAT", Items.WHEAT),
		new CustomIcon("CARROT_ITEM", Items.CARROT),
		new CustomIcon("POTATO_ITEM", Items.POTATO),
		new CustomIcon("SUGAR_CANE", Items.SUGAR_CANE),
		new CustomIcon("DOUBLE_PLANT", Items.SUNFLOWER),
		new CustomIcon("MOONFLOWER", Items.OPEN_EYEBLOSSOM),
		new CustomIcon("WILD_ROSE", Items.ROSE_BUSH),
		new CustomIcon("NETHER_STALK", Items.NETHER_WART),
		new CustomIcon("RED_MUSHROOM", Items.RED_MUSHROOM),
		new CustomIcon("CACTUS", Items.CACTUS),
		new CustomIcon("MELON", Items.MELON),
		new CustomIcon("PUMPKIN", Items.PUMPKIN),
		new CustomIcon("INK_SACK-3", Items.COCOA_BEANS)
	);
	private static final int WIDTH = 104;
	private static final int HEIGHT = 132;
	private static final int GAP = 4;
	private static final int BARN = 12;
	private static final List<Button> BUTTONS = List.of(
		new Button(7, Items.BOOK, "Desk", "desk"),
		new Button(WIDTH - 49, Items.ENDER_EYE, "Garden spawn", "warp garden"),
		new Button(WIDTH - 27, Items.BED.pick(DyeColor.RED), "Set spawn", "setspawn")
	);

	private Bounds inventory;
	private int x;
	private int y;
	private int hovered = -1;
	private int editing = -1;
	private boolean titleHover;
	private int dragOffX;
	private int dragOffY;
	private boolean dragging;
	private long lastPestRead;
	private final PestSpot[] pests = new PestSpot[25];

	GardenPlotsWidget(Bounds inventory) {
		this.inventory = inventory;
		place();
	}

	void setInventory(Bounds inventory) {
		this.inventory = inventory;
		if (!dragging) {
			place();
		}
	}

	void extract(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
		Minecraft client = Minecraft.getInstance();
		Font font = client.font;
		refreshPests(client);
		hovered = -1;
		titleHover = GuiDraw.hovered(mouseX, mouseY, x + 4, y + 3, WIDTH - 8, 14);
		GuiDraw.roundedFine(graphics, x, y, WIDTH, HEIGHT, 8, Theme.CARD);
		String title = editing >= 0 ? "Custom icon" : "Garden plots";
		GuiDraw.small(graphics, font, title, x + 8, GuiDraw.middle(y + 3, 14), Theme.HEADER);

		ItemStack[] stacks = editing >= 0 ? customStacks() : plotStacks();
		long now = System.currentTimeMillis();
		for (int i = 0; i < 25; i++) {
			int slotX = x + 7 + (i % 5) * 18;
			int slotY = y + 17 + (i / 5) * 18;
			boolean over = GuiDraw.hovered(mouseX, mouseY, slotX, slotY, 18, 18);
			if (over) {
				hovered = i;
				GuiDraw.fill(graphics, slotX, slotY, 18, 18, 0x33FFFFFF);
			}
			ItemStack stack = stacks[i];
			if (!stack.isEmpty()) {
				paintItem(graphics, client.player, stack, slotX + 1, slotY + 1, over && !isGlass(stack) ? 18 : 16);
			}
			if (editing < 0 && pests[i] != null) {
				if ((now & 512) != 0) {
					GuiDraw.border(graphics, slotX + 1, slotY + 1, 16, 16, 0xFFFF5555, 1.2f);
				}
				String number = Integer.toString(pests[i].number());
				int nw = font.width(number);
				graphics.text(font, number, slotX + 18 - nw, slotY + 10, 0xFFFF5555, true);
			}
			if (over) {
				tip(graphics, font, tooltip(stack, i), mouseX, mouseY);
			}
		}

		for (Button button : BUTTONS) {
			boolean over = hoveredButton(mouseX, mouseY, button);
			int bx = x + button.x();
			int by = y + HEIGHT - 24;
			GuiDraw.roundedFine(graphics, bx, by, 20, 20, 4, over ? Theme.CARD_HOVER : Theme.PANEL);
			paintItem(graphics, client.player, new ItemStack(button.icon()), bx + 2, by + 2, 16);
			if (over) {
				tip(graphics, font, List.of(Component.literal(button.label())), mouseX, mouseY);
			}
		}
	}

	boolean mouseClicked(MouseButtonEvent event) {
		int mouseX = (int) event.x();
		int mouseY = (int) event.y();
		if (!GuiDraw.hovered(mouseX, mouseY, x, y, WIDTH, HEIGHT)) {
			return false;
		}
		if (titleHover) {
			if (event.button() == InputConstants.MOUSE_BUTTON_RIGHT && Minecraft.getInstance().hasShiftDown()) {
				StrayConfig config = StrayConfig.get();
				config.gardenPlotsX = 0;
				config.gardenPlotsY = 0;
				config.save();
				place();
				return true;
			}
			if (event.button() == InputConstants.MOUSE_BUTTON_LEFT) {
				dragging = true;
				dragOffX = mouseX - x;
				dragOffY = mouseY - y;
				return true;
			}
		}
		for (Button button : BUTTONS) {
			if (hoveredButton(mouseX, mouseY, button)) {
				command(button.command());
				return true;
			}
		}
		if (hovered < 0) {
			return true;
		}
		if (editing >= 0) {
			GardenPlots.Plot plot = GardenPlots.PLOTS[editing];
			if (plot != null && hovered < CUSTOM_ICONS.size()) {
				GardenPlots.PLOTS[editing] = plot.withCustom(CUSTOM_ICONS.get(hovered).id());
				GardenPlots.save();
			}
			editing = -1;
			return true;
		}
		if (event.button() == InputConstants.MOUSE_BUTTON_RIGHT) {
			if (hovered != BARN && GardenPlots.PLOTS[hovered] != null) {
				editing = hovered;
			}
			return true;
		}
		if (event.button() != InputConstants.MOUSE_BUTTON_LEFT) {
			return true;
		}
		if (StrayConfig.get().gardenPlotsCloseOnClick) {
			Minecraft client = Minecraft.getInstance();
			if (client.gui.screen() != null) {
				client.gui.screen().onClose();
			}
		}
		if (hovered == BARN) {
			command("plottp barn");
			return true;
		}
		GardenPlots.Plot plot = GardenPlots.PLOTS[hovered];
		if (plot != null && !plot.name().isBlank()) {
			command("plottp " + plot.name());
		}
		return true;
	}

	boolean mouseReleased() {
		if (!dragging) {
			return false;
		}
		dragging = false;
		StrayConfig config = StrayConfig.get();
		config.gardenPlotsX = x - inventory.left() - inventory.width() - GAP;
		config.gardenPlotsY = y - inventory.top();
		config.save();
		return true;
	}

	boolean mouseDragged(MouseButtonEvent event) {
		if (!dragging) {
			return false;
		}
		x = Math.max((int) event.x() - dragOffX, inventory.left() + inventory.width() + GAP);
		y = (int) event.y() - dragOffY;
		return true;
	}

	private void place() {
		StrayConfig config = StrayConfig.get();
		x = inventory.left() + inventory.width() + GAP + config.gardenPlotsX;
		y = inventory.top() + config.gardenPlotsY;
	}

	private ItemStack[] plotStacks() {
		ItemStack[] stacks = new ItemStack[25];
		for (int i = 0; i < 25; i++) {
			GardenPlots.Plot plot = GardenPlots.PLOTS[i];
			if (i == BARN) {
				stacks[i] = named(ItemStack.EMPTY, Items.LODESTONE, bold("The Barn", ChatFormatting.GREEN));
			} else if (plot != null) {
				ItemStack icon = resolve(plot.customIcon().isBlank() ? plot.icon() : plot.customIcon());
				stacks[i] = named(icon, Items.WHEAT, bold(plot.name(), ChatFormatting.GREEN));
			} else {
				stacks[i] = ItemStack.EMPTY;
			}
		}
		return stacks;
	}

	private ItemStack[] customStacks() {
		ItemStack[] stacks = new ItemStack[25];
		Arrays.fill(stacks, ItemStack.EMPTY);
		for (int i = 0; i < CUSTOM_ICONS.size(); i++) {
			String id = CUSTOM_ICONS.get(i).id();
			stacks[i] = named(resolve(id), Items.BARRIER, Component.literal(id.isEmpty() ? "None" : id));
		}
		return stacks;
	}

	private List<Component> tooltip(ItemStack stack, int slot) {
		if (editing >= 0) {
			return List.of(stack.isEmpty() ? Component.literal("None") : stack.getHoverName());
		}
		List<Component> lines = new ArrayList<>();
		if (slot == BARN) {
			lines.add(Component.literal("The Barn"));
		} else {
			int plot = 1;
			while (PLOT_TO_SLOT[plot] != slot) {
				plot++;
			}
			lines.add(Component.literal("Plot " + plot + " ")
				.append(stack.isEmpty() ? Component.literal("Empty plot") : stack.getHoverName()));
		}
		if (pests[slot] != null) {
			int count = pests[slot].count();
			lines.add(bold(count > 0 ? count + (count == 1 ? " pest" : " pests") : "Pests", ChatFormatting.RED));
		}
		lines.add(Component.empty());
		lines.add(bold("Click to warp", ChatFormatting.YELLOW));
		if (slot != BARN) {
			lines.add(Component.literal("Right-click to set icon").withStyle(ChatFormatting.GRAY));
		}
		return lines;
	}

	private static Component bold(String text, ChatFormatting color) {
		return Component.literal(text).withStyle(color, ChatFormatting.BOLD);
	}

	private void refreshPests(Minecraft client) {
		long now = System.currentTimeMillis();
		if (now - lastPestRead < 3000) {
			return;
		}
		lastPestRead = now;
		Arrays.fill(pests, null);
		for (PestSpot spot : pestSpots(client)) {
			pests[spot.slot()] = spot;
		}
	}

	/** Plots listed under the pests tab widget. Slot is the garden grid index. */
	static List<PestSpot> pestSpots(Minecraft client) {
		if (client.player == null) {
			return List.of();
		}
		PestSpot[] spots = new PestSpot[25];
		List<PlayerInfo> infos = new ArrayList<>(client.player.connection.getListedOnlinePlayers());
		infos.sort(Comparator.comparingInt((PlayerInfo info) -> -info.getTabListOrder()));
		for (PlayerInfo info : infos) {
			String line = ChatFormatting.stripFormatting(TabList.displayName(info).getString())
				.replace('\u00A0', ' ').trim();
			if (line.regionMatches(true, 0, "Plots:", 0, 6)) {
				for (String part : line.substring(6).split(",")) {
					markPest(spots, part);
				}
			} else if (line.regionMatches(true, 0, "Plot ", 0, 5)) {
				markPest(spots, line.substring(5));
			}
		}
		return Stream.of(spots).filter(Objects::nonNull).toList();
	}

	private static void markPest(PestSpot[] spots, String raw) {
		Matcher match = PLOT_SIZE.matcher(raw);
		if (!match.find()) {
			return;
		}
		int plot;
		int count;
		try {
			plot = Integer.parseInt(match.group(1));
			count = match.group(2) == null ? 0 : Integer.parseInt(match.group(2));
		} catch (NumberFormatException ignored) {
			return;
		}
		if (plot > 0 && plot < PLOT_TO_SLOT.length) {
			int slot = PLOT_TO_SLOT[plot];
			spots[slot] = new PestSpot(plot, slot, spots[slot] == null ? count : Math.max(count, spots[slot].count()));
		}
	}

	record PestSpot(int number, int slot, int count) {
	}

	private boolean hoveredButton(int mouseX, int mouseY, Button button) {
		return GuiDraw.hovered(mouseX, mouseY, x + button.x(), y + HEIGHT - 24, 20, 20);
	}

	private static void paintItem(GuiGraphicsExtractor graphics, LocalPlayer player, ItemStack stack, float x, float y, float size) {
		float scale = size / 16f;
		graphics.pose().pushMatrix();
		graphics.pose().translate(x, y);
		if (scale != 1f) {
			graphics.pose().scale(scale, scale);
		}
		if (player == null) {
			graphics.item(stack, 0, 0);
		} else {
			graphics.item(player, stack, 0, 0, 1);
		}
		graphics.pose().popMatrix();
	}

	private static ItemStack resolve(String id) {
		if (id.isBlank()) {
			return ItemStack.EMPTY;
		}
		ItemIds.Preview preview = ItemIds.resolve(id.startsWith("sb:") || id.startsWith("minecraft:") ? id : "sb:" + id);
		if (preview.stack() != null && !preview.stack().isEmpty()) {
			return preview.stack().copy();
		}
		for (CustomIcon icon : CUSTOM_ICONS) {
			if (icon.id().equals(id)) {
				return new ItemStack(icon.item());
			}
		}
		return ItemStack.EMPTY;
	}

	private static ItemStack named(ItemStack stack, Item fallback, Component name) {
		ItemStack out = stack.isEmpty() ? new ItemStack(fallback) : stack;
		out.set(DataComponents.CUSTOM_NAME, name);
		return out;
	}

	private static boolean isGlass(ItemStack stack) {
		String path = BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath();
		return path.endsWith("glass_pane") || path.endsWith("glass");
	}

	private static void tip(GuiGraphicsExtractor graphics, Font font, List<Component> lines, int mouseX, int mouseY) {
		graphics.setTooltipForNextFrame(font, lines, Optional.empty(), mouseX, mouseY);
	}

	private static void command(String command) {
		Minecraft client = Minecraft.getInstance();
		if (client.player != null) {
			client.player.connection.sendCommand(command);
		}
	}

	private record CustomIcon(String id, Item item) {
	}

	private record Button(int x, Item icon, String label, String command) {
	}

	record Bounds(int left, int top, int width, int height) {
	}
}
