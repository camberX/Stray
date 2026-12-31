package dev.stray.client.mixin;

import dev.stray.client.ui.MenuLayouts;
import net.minecraft.util.FormattedCharSequence;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Headings, descriptions and messages in Minecraft's menus in Stray's font. */
@Mixin(targets = "net.minecraft.client.gui.GuiGraphicsExtractor$RenderingTextCollector")
public abstract class MenuLinesTextMixin {
	@ModifyVariable(method = "accept(Lnet/minecraft/client/gui/TextAlignment;IILnet/minecraft/client/gui/ActiveTextCollector$Parameters;Lnet/minecraft/util/FormattedCharSequence;)V",
		at = @At("HEAD"), argsOnly = true, ordinal = 0)
	private FormattedCharSequence stray$font(FormattedCharSequence text) {
		return MenuLayouts.rowFont(text);
	}
}
