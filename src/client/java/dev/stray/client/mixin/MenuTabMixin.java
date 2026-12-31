package dev.stray.client.mixin;

import dev.stray.client.ui.MenuLayouts;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.TabButton;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The tabs of Statistics and Create New World in the main menu's style. */
@Mixin(targets = "net.minecraft.client.gui.components.tabs.MenuTabBar$MenuTabButton")
public abstract class MenuTabMixin {
	@Inject(method = "extractWidgetRenderState", at = @At("HEAD"), cancellable = true)
	private void stray$tab(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta, CallbackInfo ci) {
		if (MenuLayouts.active()) {
			MenuLayouts.tab(graphics, (TabButton) (Object) this);
			ci.cancel();
		}
	}
}
