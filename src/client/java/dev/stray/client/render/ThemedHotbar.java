package dev.stray.client.render;

import dev.stray.client.config.StrayConfig;
import dev.stray.client.ui.MenuFont;
import dev.stray.client.ui.SignatureLook;
import dev.stray.client.ui.Theme;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/**
 * The hotbar, its XP bar and level drawn in the theme's look instead of vanilla's sprites:
 * <ul>
 * <li>Modern: flat grey slots, the picked one outlined in the accent; XP is a thin accent line
 * along the bottom and the level the number in the accent above.</li>
 * <li>Skeet: the watermark's banded frame around square slots; its colour strip is the XP bar
 * (full colour up to your progress, grey after); the level in a small box above.</li>
 * </ul>
 * Minecraft keeps the game's own hotbar.
 * Items, counts, durability and the pick-up "pop" are vanilla's; the picked slot glides with
 * the smooth hotbar. Hearts, food and armour stay vanilla, above it.
 */
public final class ThemedHotbar {

	private static final float SLOT = 18f;
	private static final float PITCH = 20f;
	private static final int PANEL = 0xF0000000;

	private ThemedHotbar() {
	}

	public static boolean active() {
		StrayConfig config = StrayConfig.get();
		Minecraft client = Minecraft.getInstance();
		// Minecraft: the game's own hotbar, untouched.
		return config.themedHotbar && client.player != null && client.gameMode != null
			&& !client.player.isSpectator();
	}

	public static void draw(GuiGraphicsExtractor graphics, DeltaTracker delta, Player player) {
		Theme.refresh();
		Font font = Minecraft.getInstance().font;
		// The Stray look's near-black and hairlines, marked with the accent.
		int accent = SignatureLook.accent();
		float pad = 3f;
		float w = 9 * PITCH - (PITCH - SLOT) + pad * 2f;
		float h = SLOT + pad * 2f + 2f;
		float x = Math.round(graphics.guiWidth() / 2f - w / 2f);
		float y = graphics.guiHeight() - h - 1f;
		SignatureLook.panel(graphics, x, y, w, h, PANEL);
		// Where the picked slot is drawn: the smooth hotbar's glide, in slot steps.
		int selected = player.getInventory().getSelectedSlot();
		float sel = selected + SmoothHotbar.offset(selected) / 20f;
		for (int i = 0; i < 9; i++) {
			GuiDraw.roundedFine(graphics, x + pad + i * PITCH, y + pad, SLOT, SLOT, 3f, SignatureLook.RAISED);
		}
		float sx = x + pad + sel * PITCH;
		GuiDraw.roundedFine(graphics, sx, y + pad, SLOT, SLOT, 3f, SignatureLook.PICKED);
		GuiDraw.hairline(graphics, sx, y + pad, SLOT, SLOT, 3f, accent);
		for (int i = 0; i < 9; i++) {
			slot(graphics, delta, player, player.getInventory().getItem(i), x + pad + 1f + i * PITCH, y + pad + 1f, i + 1);
		}
		// XP: one thin accent line along the bottom, grey after your progress.
		float lx = x + pad;
		float lw = w - pad * 2f;
		float ly = y + h - 2.5f;
		MultiPlayerGameMode mode = Minecraft.getInstance().gameMode;
		boolean experience = mode != null && mode.hasExperience();
		float p = experience ? Math.max(0f, Math.min(1f, player.experienceProgress)) : 0f;
		GuiDraw.fillSmooth(graphics, lx, ly, lw, 1f, SignatureLook.LINE);
		if (p > 0f) {
			GuiDraw.fillSmooth(graphics, lx, ly, lw * p, 1f, accent);
		}
		int level = player.experienceLevel;
		if (experience && level > 0) {
			Component text = StrayConfig.get().hudFont == 1 ? MenuFont.hudText(Integer.toString(level)) : MenuFont.shadow(Integer.toString(level));
			float tw = font.width(text);
			float lvx = Math.round(graphics.guiWidth() / 2f - tw / 2f);
			float ty = y - 9f;
			GuiDraw.text(graphics, font, text, lvx + 1f, ty + 1f, 0xFF000000, false);
			GuiDraw.text(graphics, font, text, lvx, ty, accent, false);
		}
		offhand(graphics, delta, player, x, y, w, h);
	}

	/** The offhand in a tile of the look, on the side vanilla puts it. */
	private static void offhand(GuiGraphicsExtractor graphics, DeltaTracker delta, Player player, float x, float y, float w, float h) {
		ItemStack offhand = player.getOffhandItem();
		if (offhand.isEmpty()) {
			return;
		}
		float size = Math.min(h, SLOT + 6f);
		float oy = y + h - size;
		float ox = player.getMainArm().getOpposite() == HumanoidArm.LEFT ? x - size - 4f : x + w + 4f;
		SignatureLook.panel(graphics, ox, oy, size, size, PANEL);
		slot(graphics, delta, player, offhand, ox + (size - 16f) / 2f, oy + (size - 16f) / 2f, 10);
	}

	/** One item as vanilla draws it: the pick-up squash, the item, its count and durability. */
	private static void slot(GuiGraphicsExtractor graphics, DeltaTracker delta, Player player, ItemStack stack, float x, float y, int seed) {
		if (stack.isEmpty()) {
			return;
		}
		Font font = Minecraft.getInstance().font;
		graphics.pose().pushMatrix();
		graphics.pose().translate(x - Math.round(x), y - Math.round(y));
		int ix = Math.round(x);
		int iy = Math.round(y);
		float pop = stack.getPopTime() - delta.getGameTimeDeltaPartialTick(false);
		if (pop > 0f) {
			float squeeze = 1f + pop / 5f;
			graphics.pose().translate(ix + 8, iy + 12);
			graphics.pose().scale(1f / squeeze, (squeeze + 1f) / 2f);
			graphics.pose().translate(-(ix + 8), -(iy + 12));
		}
		graphics.item(player, stack, ix, iy, seed);
		graphics.pose().popMatrix();
		graphics.pose().pushMatrix();
		graphics.pose().translate(x - ix, y - iy);
		graphics.itemDecorations(font, stack, ix, iy);
		graphics.pose().popMatrix();
	}
}
