package dev.stray.client.mixin;

import dev.stray.client.ui.MenuLayouts;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.Hud;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** No hotbar, crosshair or HUD behind the pause menu and Options: they'd show between the buttons. */
@Mixin(Hud.class)
public abstract class MenuHudMixin {
	@Inject(method = "extractRenderState", at = @At("HEAD"), cancellable = true)
	private void stray$behindMenu(GuiGraphicsExtractor graphics, DeltaTracker delta, CallbackInfo ci) {
		if (MenuLayouts.hidesHud()) {
			ci.cancel();
		}
	}
}
