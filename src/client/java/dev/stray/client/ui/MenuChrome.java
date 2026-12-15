package dev.stray.client.ui;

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
		// Minecraft: vanilla screens stay exactly as the game draws them.
		if (screen == null || (dev.stray.client.config.StrayConfig.get() != null && !dev.stray.client.config.StrayConfig.get().strayButtons)) {
			return false;
		}
		if (screen instanceof StrayTitleScreen
			|| screen instanceof StrayScreen
			|| screen instanceof ItemEditScreen
			|| screen instanceof HudEditorScreen
			|| screen instanceof CapeCreatorScreen
			|| dev.stray.client.EditionGate.loadoutsScreen(screen)
			|| screen instanceof CommandShortcutScreen
			|| screen instanceof CustomTitleScreen) {
			return false;
		}
		if (screen.isInGameUi() || screen instanceof AbstractContainerScreen || screen instanceof ChatScreen) {
			return false;
		}
		return true;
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
		// Panels and Stray: no frost, the world simply dimmed.
		GuiDraw.fill(graphics, 0, 0, width, height, 0x99000000);
		return;
		// Skeet: no frost, just the world darkened like the cheat menus do.
	}

	public static Component bodyLabel(Component message, boolean active) {
		Theme.refresh();
		int color = (active ? Theme.TEXT : Theme.MUTED) & 0xFFFFFF;
		return message.copy().withStyle(MenuFont.bodyLook().withColor(color));
	}

	public static Component titleLabel(Component message) {
		Theme.refresh();
		return message.copy().withStyle(MenuFont.bodyLook().withColor(Theme.HEADER & 0xFFFFFF));
	}

	public static void button(GuiGraphicsExtractor graphics, AbstractWidget widget) {
		Theme.refresh();
		float alpha = widget.getAlpha();
		boolean hover = widget.active && widget.isHoveredOrFocused();
		look(graphics, widget.getX(), widget.getY(), widget.getWidth(), widget.getHeight(), hover, widget.active, alpha, false);
	}

	public static void field(GuiGraphicsExtractor graphics, AbstractWidget widget) {
		float alpha = widget.getAlpha();
		boolean focus = widget.isFocused();
		look(graphics, widget.getX(), widget.getY(), widget.getWidth(), widget.getHeight(), widget.isHovered(), true, alpha, true);
		if (focus) {
			GuiDraw.alphaScale = alpha;
			GuiDraw.hairline(graphics, widget.getX(), widget.getY(), widget.getWidth(), widget.getHeight(), Math.min(4f, widget.getHeight() * 0.5f), Theme.ACCENT);
			GuiDraw.alphaScale = 1f;
		}
	}

	public static void slider(GuiGraphicsExtractor graphics, AbstractWidget widget, double value) {
		float alpha = widget.getAlpha();
		int x = widget.getX();
		int y = widget.getY();
		int w = widget.getWidth();
		int h = widget.getHeight();
		boolean hover = widget.active && widget.isHoveredOrFocused();
		float tv = (float) Math.max(0d, Math.min(1d, value));
		// Stray: the button box, a hairline track along the bottom, accent up to the value, a light notch.
		look(graphics, x, y, w, h, hover, widget.active, alpha, false);
		GuiDraw.alphaScale = alpha;
		float tw = w - 8f;
		GuiDraw.fillSmooth(graphics, x + 4f, y + h - 4f, tw, 1.5f, SignatureLook.TRACK);
		GuiDraw.fillSmooth(graphics, x + 4f, y + h - 4f, tw * tv, 1.5f, SignatureLook.accent());
		GuiDraw.fillSmooth(graphics, x + 4f + (tw - 2f) * tv, y + 3f, 2f, h - 6f, SignatureLook.TEXT);
		GuiDraw.alphaScale = 1f;
		return;
	}

	/** A button box in the look in use, for screens that draw their own (the theme picker). */
	public static void box(GuiGraphicsExtractor graphics, float x, float y, float w, float h, boolean hover, boolean active) {
		look(graphics, x, y, w, h, hover, active, 1f, false);
	}

	/** A vanilla button, field or slider box in the look in use. */
	private static void look(GuiGraphicsExtractor graphics, float x, float y, float w, float h, boolean hover, boolean active, float alpha, boolean field) {
		GuiDraw.alphaScale = alpha;
		try {
			float r = Math.min(SignatureLook.CONTROL_R, h * 0.5f);
			GuiDraw.roundedFine(graphics, x, y, w, h, r, !active || field ? SignatureLook.BG : hover ? SignatureLook.PICKED : SignatureLook.RAISED);
			GuiDraw.hairline(graphics, x, y, w, h, r, hover && active ? SignatureLook.LINE_HOT : SignatureLook.LINE);
			return;

		} finally {
			GuiDraw.alphaScale = 1f;
		}
	}

	public static void listSeparators(GuiGraphicsExtractor graphics, int x, int y, int w, int bottom) {
		// None in any look: lists sit in their panel.
	}

	public static void selection(GuiGraphicsExtractor graphics, int x, int y, int w, int h) {
		GuiDraw.fillSmooth(graphics, x, y, w, h, SignatureLook.PICKED);
		GuiDraw.fillSmooth(graphics, x + 1f, y + 2f, 1.5f, Math.max(1f, h - 4f), SignatureLook.accent());
		return;
	}

	public static void scrollbar(GuiGraphicsExtractor graphics, int x, int y, int w, int h, int thumbY, int thumbH, boolean active) {
		if (active && thumbH > 0) {
			GuiDraw.roundedFine(graphics, x + 1, thumbY, Math.max(2, w - 2), thumbH, 1f, SignatureLook.LINE_HOT);
		}
		return;
	}

}
