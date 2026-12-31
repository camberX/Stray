package dev.stray.client.ui;

import dev.stray.client.config.StrayConfig;
import dev.stray.client.mixin.AbstractContainerScreenAccessor;
import dev.stray.client.mixin.InventoryScreenAccessor;
import dev.stray.client.render.GuiDraw;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.inventory.Slot;

/**
 * Optional Stray look for vanilla and Hypixel container screens (chests, inventory, …).
 */
public final class ContainerChrome {
	private static final int SLOT = 16;
	private static final int PAD = 8;
	private static final int VANILLA_LABEL = 0xFF404040;
	private static final int PLAYER_X1 = 26;
	private static final int PLAYER_Y1 = 8;
	private static final int PLAYER_X2 = 75;
	private static final int PLAYER_Y2 = 78;
	private static final int PLAYER_SCALE = 30;

	private static boolean hideVanilla;

	private ContainerChrome() {
	}

	public static boolean enabled() {
		return StrayConfig.get().themedGuisEnabled;
	}

	public static boolean applies(Screen screen) {
		return enabled() && screen instanceof AbstractContainerScreen<?>;
	}

	/** How far the themed frame sticks out past the container. */
	public static int margin(Screen screen) {
		return applies(screen) ? PAD : 0;
	}

	public static void hideVanilla(boolean hide) {
		hideVanilla = hide;
	}

	public static boolean hideVanilla() {
		return hideVanilla;
	}

	public static void cover(GuiGraphicsExtractor graphics, Screen screen) {
		if (!(screen instanceof AbstractContainerScreen<?> container)) {
			return;
		}
		Theme.refresh();
		AbstractContainerScreenAccessor box = (AbstractContainerScreenAccessor) container;
		float x = box.stray$leftPos() - PAD;
		float y = box.stray$topPos() - PAD;
		float w = box.stray$imageWidth() + PAD * 2;
		float h = box.stray$imageHeight() + PAD * 2;
		int stroke = StrayConfig.get().accentOutlines ? Theme.ACCENT : ClickLook.OUTLINE;
		ClickLook.solid(graphics, x, y, w, h, ClickLook.PANEL, stroke);
		int left = box.stray$leftPos();
		int top = box.stray$topPos();
		float[] slots = new float[container.getMenu().slots.size() * 4];
		int count = 0;
		for (Slot slot : container.getMenu().slots) {
			if (slot == null || !slot.isActive() || ChestFillers.hide(slot)) {
				continue;
			}
			int at = count++ * 4;
			slots[at] = left + slot.x;
			slots[at + 1] = top + slot.y;
			slots[at + 2] = SLOT;
			slots[at + 3] = SLOT;
		}
		GuiDraw.cards(graphics, slots, count, SignatureLook.CONTROL_R, SignatureLook.RAISED, SignatureLook.LINE);
		player(graphics, container, box);
	}

	public static void hover(GuiGraphicsExtractor graphics, Slot hovered) {
		if (hovered == null || !hovered.isHighlightable() || ChestFillers.hide(hovered)) {
			return;
		}
		Theme.refresh();
		float x = hovered.x;
		float y = hovered.y;
		GuiDraw.roundedFine(graphics, x, y, SLOT, SLOT, SignatureLook.CONTROL_R, 0x1EFFFFFF);
		GuiDraw.hairline(graphics, x, y, SLOT, SLOT, SignatureLook.CONTROL_R, SignatureLook.accent());
	}

	public static int labelColor(int color) {
		if (!appliesCurrent()) {
			return color;
		}
		int rgb = color | 0xFF000000;
		if (rgb != VANILLA_LABEL) {
			return color;
		}
		Theme.refresh();
		return SignatureLook.MUTED;
	}

	private static void player(
		GuiGraphicsExtractor graphics,
		AbstractContainerScreen<?> container,
		AbstractContainerScreenAccessor box
	) {
		if (!(container instanceof InventoryScreen inventory)) {
			return;
		}
		Minecraft client = Minecraft.getInstance();
		LocalPlayer player = client == null ? null : client.player;
		if (player == null) {
			return;
		}
		int left = box.stray$leftPos();
		int top = box.stray$topPos();
		InventoryScreenAccessor mouse = (InventoryScreenAccessor) inventory;
		InventoryScreen.extractEntityInInventoryFollowsMouse(
			graphics,
			left + PLAYER_X1,
			top + PLAYER_Y1,
			left + PLAYER_X2,
			top + PLAYER_Y2,
			PLAYER_SCALE,
			0.0625f,
			mouse.stray$xMouse(),
			mouse.stray$yMouse(),
			player
		);
	}

	private static boolean appliesCurrent() {
		Minecraft client = Minecraft.getInstance();
		return client != null && applies(client.gui.screen());
	}
}
