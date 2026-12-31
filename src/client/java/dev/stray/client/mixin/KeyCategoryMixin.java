package dev.stray.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.stray.client.ui.MenuLayouts;
import net.minecraft.client.gui.components.FocusableTextWidget;
import net.minecraft.client.gui.layouts.LayoutElement;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** The headings in the key list start where the keys do. */
@Mixin(targets = "net.minecraft.client.gui.screens.options.controls.KeyBindsList$CategoryEntry")
public abstract class KeyCategoryMixin {
	@WrapOperation(method = "extractContent", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/components/FocusableTextWidget;setPosition(II)V"))
	private void stray$inRow(FocusableTextWidget widget, int x, int y, Operation<Void> original) {
		original.call(widget, MenuLayouts.arranged() ? ((LayoutElement) this).getX() - 2 : x, y);
	}
}
