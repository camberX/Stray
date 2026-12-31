package dev.stray.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.stray.client.ui.MenuLayouts;
//? if >=26.3 {
import net.minecraft.client.gui.components.FocusableTextWidget;
//?} else {
/*import net.minecraft.client.gui.components.StringWidget;*///?}
import net.minecraft.client.gui.layouts.LayoutElement;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** The headings in Minecraft's option lists start where the options do. */
@Mixin(targets = "net.minecraft.client.gui.components.OptionsList$HeaderEntry")
public abstract class OptionsHeaderMixin {
	//? if >=26.3 {
	@WrapOperation(method = "extractContent", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/components/FocusableTextWidget;setPosition(II)V"))
	private void stray$inRow(FocusableTextWidget widget, int x, int y, Operation<Void> original) {
		//?} else {
	/*@WrapOperation(method = "extractContent", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/components/StringWidget;setPosition(II)V"))
	private void stray$inRow(StringWidget widget, int x, int y, Operation<Void> original) {*///?}
		original.call(widget, MenuLayouts.arranged() ? ((LayoutElement) this).getX() : x, y);
	}
}
