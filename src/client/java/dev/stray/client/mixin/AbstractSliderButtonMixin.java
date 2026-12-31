package dev.stray.client.mixin;

import dev.stray.client.ui.MenuChrome;
import dev.stray.client.ui.MenuLayouts;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractSliderButton;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AbstractSliderButton.class)
public abstract class AbstractSliderButtonMixin {
	@Shadow
	protected double value;

	@Shadow
	protected abstract void handleCursor(GuiGraphicsExtractor graphics);

	@Inject(method = "extractWidgetRenderState", at = @At("HEAD"), cancellable = true)
	private void stray$slider(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta, CallbackInfo ci) {
		if (!MenuChrome.enabled()) {
			return;
		}
		AbstractSliderButton self = (AbstractSliderButton) (Object) this;
		if (MenuLayouts.active()) {
			MenuLayouts.widget(graphics, self, Math.max(0d, Math.min(1d, value)));
			handleCursor(graphics);
			ci.cancel();
			return;
		}
		MenuChrome.slider(graphics, self, value);
		((AbstractWidgetInvoker) (Object) this).stray$extractScrollingStringOverContents(
			graphics.textRendererForWidget(self, GuiGraphicsExtractor.HoveredTextEffects.NONE),
			MenuChrome.bodyLabel(self.getMessage(), self.active),
			2
		);
		handleCursor(graphics);
		ci.cancel();
	}
}
