package dev.stray.client.mixin;

import dev.stray.client.visual.VisualWords;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.util.FormattedCharSequence;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Visual words: text is measured and wrapped as it will be drawn (drawing goes through NickHider's hooks). */
@Mixin(Font.class)
public abstract class VisualWordsFontMixin {
	@Inject(method = "width(Ljava/lang/String;)I", at = @At("HEAD"), cancellable = true)
	private void stray$wordsWidth(String text, CallbackInfoReturnable<Integer> cir) {
		FormattedCharSequence shown = VisualWords.find(text);
		if (shown != null) {
			cir.setReturnValue(((Font) (Object) this).width(shown));
		}
	}

	@ModifyVariable(method = "width(Lnet/minecraft/network/chat/FormattedText;)I", at = @At("HEAD"), argsOnly = true, ordinal = 0)
	private FormattedText stray$wordsWidthText(FormattedText text) {
		return VisualWords.rewrite(text);
	}

	@ModifyVariable(method = "split(Lnet/minecraft/network/chat/FormattedText;I)Ljava/util/List;", at = @At("HEAD"), argsOnly = true, ordinal = 0)
	private FormattedText stray$wordsSplit(FormattedText text) {
		return VisualWords.rewrite(text);
	}

	@Inject(
		method = "prepareText(Ljava/lang/String;FFIZI)Lnet/minecraft/client/gui/Font$PreparedText;",
		at = @At("HEAD"),
		cancellable = true
	)
	private void stray$wordsPrepare(String text, float x, float y, int color, boolean shadow, int background, CallbackInfoReturnable<Font.PreparedText> cir) {
		FormattedCharSequence shown = VisualWords.find(text);
		if (shown != null) {
			cir.setReturnValue(((Font) (Object) this).prepareText(shown, x, y, color, shadow, false, background));
		}
	}
}
