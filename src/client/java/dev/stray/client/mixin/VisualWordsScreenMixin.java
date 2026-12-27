package dev.stray.client.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.stray.client.ui.StrayScreen;
import dev.stray.client.ui.SubScreen;
import dev.stray.client.visual.VisualWords;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;

/** Stray's own menus (the word editor too) show their real text, not visual words. */
@Mixin(Screen.class)
public class VisualWordsScreenMixin {
	@WrapMethod(method = "extractRenderStateWithTooltipAndSubtitles")
	private void stray$realText(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta, Operation<Void> original) {
		Object self = this;
		if (!(self instanceof StrayScreen) && !(self instanceof SubScreen)) {
			original.call(graphics, mouseX, mouseY, delta);
			return;
		}
		VisualWords.pause();
		try {
			original.call(graphics, mouseX, mouseY, delta);
		} finally {
			VisualWords.resume();
		}
	}
}
