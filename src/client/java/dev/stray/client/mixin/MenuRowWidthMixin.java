package dev.stray.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.stray.client.ui.MenuLayouts;
import net.minecraft.client.gui.components.AbstractSelectionList;
import net.minecraft.client.gui.components.OptionsList;
import net.minecraft.client.gui.screens.multiplayer.ServerSelectionList;
import net.minecraft.client.gui.screens.options.controls.KeyBindsList;
import net.minecraft.client.gui.screens.packs.TransferableSelectionList;
import net.minecraft.client.gui.screens.worldselection.WorldSelectionList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** The rows of Minecraft's lists, as wide as the main menu style's layout has room for. */
@Mixin(value = {OptionsList.class, KeyBindsList.class, WorldSelectionList.class, ServerSelectionList.class, TransferableSelectionList.class},
	targets = "net.minecraft.client.gui.screens.options.LanguageSelectScreen$LanguageSelectionList")
public abstract class MenuRowWidthMixin {
	@ModifyReturnValue(method = "getRowWidth", at = @At("RETURN"))
	private int stray$rowWidth(int made) {
		return MenuLayouts.rowWidth((AbstractSelectionList<?>) (Object) this, made);
	}
}
