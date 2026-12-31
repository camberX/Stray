package dev.stray.client.ui;

import dev.stray.client.EditionGate;
import dev.stray.client.config.StrayConfig;
import dev.stray.client.render.GuiDraw;
import dev.stray.client.render.TitleBackdrop;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;

/**
 * Stray look for vanilla menus (world list, server list, options, pause, …).
 * Inventory, chat, and Stray's own screens stay as they are.
 */
public final class MenuChrome {
	private MenuChrome() {
	}

	public static boolean enabled() {
		Minecraft client = Minecraft.getInstance();
		return client != null && applies(client.gui.screen());
	}

	public static boolean applies(Screen screen) {
		if (screen == null || !StrayConfig.get().strayButtons) {
			return false;
		}
		return !(screen instanceof StrayTitleScreen
			|| screen instanceof StrayScreen
			|| screen instanceof ItemEditScreen
			|| screen instanceof HudEditorScreen
			|| screen instanceof CapeCreatorScreen
			|| EditionGate.loadoutsScreen(screen)
			|| screen instanceof CommandShortcutScreen
			|| screen instanceof CustomTitleScreen
			|| screen.isInGameUi()
			|| screen instanceof AbstractContainerScreen
			|| screen instanceof ChatScreen);
	}

	public static boolean outOfWorld() {
		Minecraft client = Minecraft.getInstance();
		return client != null && client.level == null;
	}

	public static void sky(GuiGraphicsExtractor graphics, int width, int height) {
		if (outOfWorld()) {
			TitleBackdrop.draw(graphics, width, height);
			return;
		}
		Theme.refresh();
		// No frost, the world simply dimmed.
		GuiDraw.fill(graphics, 0, 0, width, height, 0x99000000);
	}

	public static Component bodyLabel(Component message, boolean active) {
		Theme.refresh();
		return label(message, active ? Theme.TEXT : Theme.MUTED);
	}

	public static Component titleLabel(Component message) {
		Theme.refresh();
		return label(message, Theme.HEADER);
	}

	private static Component label(Component message, int color) {
		return message.copy().withStyle(MenuFont.bodyLook().withColor(color & 0xFFFFFF));
	}

	public static void button(GuiGraphicsExtractor graphics, AbstractWidget widget) {
		Theme.refresh();
		look(graphics, widget, widget.active && widget.isHoveredOrFocused(), widget.active, false);
	}

	public static void field(GuiGraphicsExtractor graphics, AbstractWidget widget) {
		look(graphics, widget, widget.isHovered(), true, true);
		if (widget.isFocused()) {
			GuiDraw.alphaScale = widget.getAlpha();
			GuiDraw.hairline(graphics, widget.getX(), widget.getY(), widget.getWidth(), widget.getHeight(), Math.min(4f, widget.getHeight() * 0.5f), Theme.ACCENT);
			GuiDraw.alphaScale = 1f;
		}
	}

	public static void slider(GuiGraphicsExtractor graphics, AbstractWidget widget, double value) {
		int x = widget.getX();
		int y = widget.getY();
		int w = widget.getWidth();
		int h = widget.getHeight();
		float tv = (float) Math.max(0d, Math.min(1d, value));
		// Stray: the button box, a hairline track along the bottom, accent up to the value, a light notch.
		look(graphics, widget, widget.active && widget.isHoveredOrFocused(), widget.active, false);
		GuiDraw.alphaScale = widget.getAlpha();
		float tw = w - 8f;
		GuiDraw.fillSmooth(graphics, x + 4f, y + h - 4f, tw, 1.5f, SignatureLook.TRACK);
		GuiDraw.fillSmooth(graphics, x + 4f, y + h - 4f, tw * tv, 1.5f, SignatureLook.accent());
		GuiDraw.fillSmooth(graphics, x + 4f + (tw - 2f) * tv, y + 3f, 2f, h - 6f, SignatureLook.TEXT);
		GuiDraw.alphaScale = 1f;
	}

	/** A vanilla button, field or slider box in the look in use. */
	private static void look(GuiGraphicsExtractor graphics, AbstractWidget widget, boolean hover, boolean active, boolean field) {
		float x = widget.getX();
		float y = widget.getY();
		float w = widget.getWidth();
		float h = widget.getHeight();
		GuiDraw.alphaScale = widget.getAlpha();
		try {
			float r = Math.min(SignatureLook.CONTROL_R, h * 0.5f);
			GuiDraw.roundedFine(graphics, x, y, w, h, r, !active || field ? SignatureLook.BG : hover ? SignatureLook.PICKED : SignatureLook.RAISED);
			GuiDraw.hairline(graphics, x, y, w, h, r, hover && active ? SignatureLook.LINE_HOT : SignatureLook.LINE);
		} finally {
			GuiDraw.alphaScale = 1f;
		}
	}

	public static void listSeparators(GuiGraphicsExtractor graphics, int x, int y, int w, int bottom) {
		// None in any look: lists sit in their panel.
	}
}
