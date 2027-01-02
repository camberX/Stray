package dev.stray.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.stray.client.ui.LoadingLook;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/** Connecting to a server in the main menu's style (LoadingLook). */
@Mixin(ConnectScreen.class)
public abstract class ConnectScreenMixin implements LoadingLook.Status {
	@Shadow private Component status;

	@Override
	public Component stray$status() {
		return status;
	}

	@Override
	public float stray$progress() {
		return -1f;
	}

	@WrapOperation(
		method = "extractRenderState",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;centeredText(Lnet/minecraft/client/gui/Font;Lnet/minecraft/network/chat/Component;III)V")
	)
	private void stray$text(GuiGraphicsExtractor graphics, Font font, Component text, int x, int y, int color, Operation<Void> original) {
		if (!LoadingLook.applies((Screen) (Object) this)) {
			original.call(graphics, font, text, x, y, color);
		}
	}
}
