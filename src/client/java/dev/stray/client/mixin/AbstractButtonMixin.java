package dev.stray.client.mixin;

import dev.stray.client.ui.MenuChrome;
import dev.stray.client.ui.MenuLayouts;
import net.minecraft.client.gui.ActiveTextCollector;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.AbstractWidget;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AbstractButton.class)
public abstract class AbstractButtonMixin {
	@Inject(method = "extractDefaultSprite", at = @At("HEAD"), cancellable = true)
	private void stray$button(GuiGraphicsExtractor graphics, CallbackInfo ci) {
		if (!MenuChrome.enabled()) {
			return;
		}
		AbstractWidget self = (AbstractWidget) (Object) this;
		if (MenuLayouts.active()) {
			MenuLayouts.widget(graphics, self, -1);
		} else {
			MenuChrome.button(graphics, self);
		}
		ci.cancel();
	}

	@Inject(method = "extractDefaultLabel", at = @At("HEAD"), cancellable = true)
	private void stray$label(ActiveTextCollector collector, CallbackInfo ci) {
		if (!MenuChrome.enabled()) {
			return;
		}
		AbstractWidget self = (AbstractWidget) (Object) this;
		if (MenuLayouts.active() && !MenuLayouts.iconOnly(self)) {
			// Drawn with its box.
			ci.cancel();
			return;
		}
		((AbstractWidgetInvoker) (Object) this).stray$extractScrollingStringOverContents(
			collector,
			MenuChrome.bodyLabel(self.getMessage(), self.active),
			2
		);
		ci.cancel();
	}
}
