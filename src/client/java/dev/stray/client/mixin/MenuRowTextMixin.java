package dev.stray.client.mixin;

import dev.stray.client.ui.MenuLayouts;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** The rows of Minecraft's lists in Stray's font. */
@Mixin(GuiGraphicsExtractor.class)
public abstract class MenuRowTextMixin {
	@ModifyVariable(method = "text(Lnet/minecraft/client/gui/Font;Lnet/minecraft/util/FormattedCharSequence;IIIZ)V", at = @At("HEAD"), argsOnly = true, ordinal = 0)
	private FormattedCharSequence stray$rowFont(FormattedCharSequence text) {
		return MenuLayouts.inRow() ? MenuLayouts.rowFont(text) : text;
	}

	@ModifyVariable(method = {"text(Lnet/minecraft/client/gui/Font;Lnet/minecraft/network/chat/Component;IIIZ)V", "centeredText(Lnet/minecraft/client/gui/Font;Lnet/minecraft/network/chat/Component;III)V"},
		at = @At("HEAD"), argsOnly = true, ordinal = 0)
	private Component stray$dialogFont(Component text) {
		return MenuLayouts.dialogFont(text);
	}
}
