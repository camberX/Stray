package dev.stray.client.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.stray.client.visual.VisualWords;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import org.spongepowered.asm.mixin.Mixin;

/** What you type is shown as you type it, not as visual words. */
@Mixin(EditBox.class)
public class VisualWordsEditBoxMixin {
	@WrapMethod(method = "extractWidgetRenderState")
	private void stray$realText(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta, Operation<Void> original) {
		VisualWords.pause();
		try {
			original.call(graphics, mouseX, mouseY, delta);
		} finally {
			VisualWords.resume();
		}
	}
}
