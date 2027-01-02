package dev.stray.client.render;

import dev.stray.client.config.StrayConfig;
import dev.stray.client.ui.SignatureLook;
import dev.stray.client.ui.Theme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

public final class InventoryHudRenderer {
	private static final int SLOT = 18;
	private static final int GAP = 2;
	private static final int PAD = 7;
	private static final int HEAD = 14;
	private static final int COLS = 9;
	private static final EquipmentSlot[] ARMOR = {
		EquipmentSlot.HEAD,
		EquipmentSlot.CHEST,
		EquipmentSlot.LEGS,
		EquipmentSlot.FEET,
		EquipmentSlot.OFFHAND
	};
	private static final String[] ARMOR_MARK = {"H", "C", "L", "B", "O"};

	private InventoryHudRenderer() {
	}

	public static float drawWidth() {
		return metrics().panelW;
	}

	public static float drawHeight() {
		return metrics().panelH;
	}

	public static float defaultX(int guiW, float drawW, String anchor) {
		return switch (anchor) {
			case "top_left", "bottom_left" -> HudLayout.MARGIN;
			default -> guiW - drawW - HudLayout.MARGIN;
		};
	}

	public static float defaultY(int guiH, float drawH, String anchor) {
		return switch (anchor) {
			case "top_left" -> HudLayout.MARGIN + (StrayConfig.get().watermarkEnabled ? WatermarkRenderer.HEIGHT + 8 : 0);
			case "top_right" -> HudLayout.MARGIN;
			// Above the hotbar.
			default -> guiH - drawH - 24;
		};
	}

	static void extract(GuiGraphicsExtractor graphics) {
		StrayConfig config = StrayConfig.get();
		if (VanillaHud.hidden() || !config.inventoryHudEnabled) {
			return;
		}
		Minecraft client = Minecraft.getInstance();
		LocalPlayer player = client.player;
		Inventory inventory = player.getInventory();
		Font font = client.font;
		Metrics layout = metrics();
		int pad = layout.pad;
		HudLayout.begin(graphics, font, HudLayout.Id.INVENTORY);
		try {
			if (config.inventoryHudBlur) {
				HudChrome.panel(graphics, 0, 0, layout.panelW, layout.panelH);
			}
			if (!config.inventoryHudMinimal) {
				GuiDraw.small(graphics, font, "INVENTORY", pad + 4, pad + 1, Theme.ACCENT);
				if (config.inventoryHudCount) {
					HudChrome.right(graphics, font, filledLabel(player, inventory), layout.panelW - pad, pad + 1, Theme.MUTED);
				}
			}
			if (config.inventoryHudArmor) {
				for (int i = 0; i < ARMOR.length; i++) {
					// The offhand stands a slot apart.
					int col = ARMOR[i] == EquipmentSlot.OFFHAND ? i + 1 : i;
					slot(graphics, font, player, player.getItemBySlot(ARMOR[i]), pad + col * (SLOT + GAP), layout.armorY, 100 + i, ARMOR_MARK[i], false);
				}
			}
			for (int row = 0; row < 3; row++) {
				for (int col = 0; col < COLS; col++) {
					int index = 9 + row * COLS + col;
					slot(graphics, font, player, inventory.getItem(index), pad + col * (SLOT + GAP), layout.mainY + row * (SLOT + GAP), index, null, false);
				}
			}
			if (config.inventoryHudHotbar) {
				GuiDraw.hline(graphics, pad, layout.hotbarY - 3, layout.gridW, config.inventoryHudMinimal ? Theme.HUD_LINE_NEUTRAL : Theme.HUD_LINE);
				for (int col = 0; col < COLS; col++) {
					slot(graphics, font, player, inventory.getItem(col), pad + col * (SLOT + GAP), layout.hotbarY, col, null, col == inventory.getSelectedSlot());
				}
			}
		} finally {
			HudLayout.end(graphics);
		}
	}

	private static Metrics metrics() {
		StrayConfig config = StrayConfig.get();
		int pad = config.inventoryHudMinimal ? 2 : PAD;
		int head = config.inventoryHudMinimal ? 0 : HEAD;
		int gridW = COLS * SLOT + (COLS - 1) * GAP;
		int armorY = pad + head;
		int y = armorY;
		if (config.inventoryHudArmor) {
			y += SLOT + 5;
		}
		int mainY = y;
		y += 3 * (SLOT + GAP) - GAP;
		int hotbarY = y + 5;
		if (config.inventoryHudHotbar) {
			y = hotbarY + SLOT;
		}
		return new Metrics(pad * 2 + gridW, y + pad, gridW, pad, armorY, mainY, hotbarY);
	}

	private static void slot(GuiGraphicsExtractor graphics, Font font, LocalPlayer player, ItemStack stack, int x, int y, int seed, String emptyMark, boolean selected) {
		if (!StrayConfig.get().inventoryHudMinimal) {
			SignatureLook.control(graphics, x, y, SLOT, SLOT, false, selected);
		}
		if (!stack.isEmpty()) {
			graphics.item(player, stack, x + 1, y + 1, seed);
			graphics.itemDecorations(font, stack, x + 1, y + 1);
		} else if (emptyMark != null) {
			GuiDraw.small(graphics, font, emptyMark, x + (SLOT - GuiDraw.smallWidth(font, emptyMark)) * 0.5f, y + 4, Theme.OFF);
		}
	}

	private static int filledTick = Integer.MIN_VALUE;
	private static String filledCache = "0/41";

	private static String filledLabel(LocalPlayer player, Inventory inventory) {
		if (player.tickCount == filledTick) {
			return filledCache;
		}
		int filled = 0;
		for (int i = 0; i < 36; i++) {
			if (!inventory.getItem(i).isEmpty()) {
				filled++;
			}
		}
		for (EquipmentSlot slot : ARMOR) {
			if (!player.getItemBySlot(slot).isEmpty()) {
				filled++;
			}
		}

		filledTick = player.tickCount;
		filledCache = filled + "/41";
		return filledCache;
	}

	private record Metrics(int panelW, int panelH, int gridW, int pad, int armorY, int mainY, int hotbarY) {
	}
}
