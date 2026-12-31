package dev.stray.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.stray.client.ui.MenuLayouts;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.layouts.LayoutElement;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Options go into their list's row; the game places them around the middle of the screen. */
@Mixin(targets = "net.minecraft.client.gui.components.OptionsList$Entry")
public abstract class OptionsRowMixin {
	@WrapOperation(method = "extractContent", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/components/AbstractWidget;setPosition(II)V"))
	private void stray$inRow(AbstractWidget widget, int x, int y, Operation<Void> original) {
		if (MenuLayouts.arranged()) {
			LayoutElement row = (LayoutElement) this;
			MenuLayouts.option(widget, x, y, row.getX(), row.getWidth());
		} else {
			original.call(widget, x, y);
		}
	}
}
