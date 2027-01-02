package dev.stray.client.editor;

import dev.stray.client.movement.Freecam;
import dev.stray.client.render.GuiDraw;
import dev.stray.client.ui.ClickLook;
import dev.stray.client.ui.MenuFont;
import dev.stray.client.ui.Theme;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.util.Locale;

/** Freecam speed chip, and the editor workspace while it is not taking input (looking around, chat). */
public final class EditorHud {
	private EditorHud() {
	}

	public static void extract(GuiGraphicsExtractor graphics, DeltaTracker delta) {
		Minecraft client = Minecraft.getInstance();
		if (client.player == null) {
			return;
		}
		Font font = client.font;
		if (!WorldEditor.active()) {
			if (Freecam.active()) {
				String text = String.format(Locale.ROOT, "Freecam · %.2f · scroll changes speed", Freecam.speed());
				float w = GuiDraw.smallWidth(font, text) + 14;
				float x = (graphics.guiWidth() - w) / 2f;
				ClickLook.outside(graphics, x, 6, w, 14, 6, Theme.HUD_WINDOW, Theme.HUD_LINE);
				EditorScreen.line(graphics, font, MenuFont.shadowSmall(text), x + 7, 6, 14, Theme.MUTED);
			}
			return;
		}
		WorldEditor.frame(client);
		if (!(client.gui.screen() instanceof EditorScreen)) {
			// Looking around (right mouse) or chat open: keep the workspace on screen.
			EditorScreen.get().drawStatic(graphics);
		}
	}

	/** Item shown for a block (buckets for fluids, a barrier for "air"). */
	public static ItemStack icon(BlockState state) {
		Item item = state.is(Blocks.WATER) ? Items.WATER_BUCKET : state.is(Blocks.LAVA) ? Items.LAVA_BUCKET : state.getBlock().asItem();
		return new ItemStack(item == Items.AIR ? Items.BARRIER : item);
	}

	public static String label(BlockState state) {
		return state.isAir() ? "Air (eraser)" : WorldEditor.name(state);
	}
}
