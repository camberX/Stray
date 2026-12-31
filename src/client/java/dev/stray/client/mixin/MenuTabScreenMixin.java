package dev.stray.client.mixin;

import dev.stray.client.render.TitleBackdrop;
import dev.stray.client.ui.MenuChrome;
import dev.stray.client.ui.MenuLayouts;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.achievement.StatsScreen;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The screens with tabs draw a background of their own; they get the other menus' dimmed one. */
@Mixin({StatsScreen.class, CreateWorldScreen.class})
public abstract class MenuTabScreenMixin {
	@Inject(method = "extractMenuBackground(Lnet/minecraft/client/gui/GuiGraphicsExtractor;)V", at = @At("HEAD"), cancellable = true)
	private void stray$background(GuiGraphicsExtractor graphics, CallbackInfo ci) {
		if (!MenuLayouts.active()) {
			return;
		}
		if (!MenuChrome.outOfWorld()) {
			Screen self = (Screen) (Object) this;
			TitleBackdrop.overWorld(graphics, self.width, self.height);
		}
		ci.cancel();
	}
}
