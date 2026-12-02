package dev.stray.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.stray.client.ui.MenuScale;
import dev.stray.client.ui.ScaledScreen;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Draws a {@link ScaledScreen} (background, body and tooltips) at Stray's menu size. */
@Mixin(Gui.class)
public abstract class ScaledScreenGuiMixin {
	@WrapOperation(
		method = "extractRenderState(Lnet/minecraft/client/DeltaTracker;ZZ)V",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/screens/Screen;extractRenderStateWithTooltipAndSubtitles(Lnet/minecraft/client/gui/GuiGraphicsExtractor;IIF)V")
	)
	private void stray$scaledScreen(Screen screen, GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta, Operation<Void> original) {
		if (!(screen instanceof ScaledScreen)) {
			original.call(screen, graphics, mouseX, mouseY, delta);
			return;
		}
		float k = MenuScale.wholeUnit();
		graphics.pose().pushMatrix();
		graphics.pose().scale(k, k);
		try {
			original.call(screen, graphics, (int) Math.floor(mouseX / k), (int) Math.floor(mouseY / k), delta);
		} finally {
			graphics.pose().popMatrix();
		}
	}
}
