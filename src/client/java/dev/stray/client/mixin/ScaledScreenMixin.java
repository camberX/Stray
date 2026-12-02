package dev.stray.client.mixin;

import dev.stray.client.ui.MenuScale;
import dev.stray.client.ui.ScaledScreen;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** A {@link ScaledScreen} lays out in Stray's menu units: its width and height are converted on the way in. */
@Mixin(Screen.class)
public abstract class ScaledScreenMixin {
	@ModifyVariable(method = "init(II)V", at = @At("HEAD"), argsOnly = true, ordinal = 0)
	private int stray$initWidth(int width) {
		return (Object) this instanceof ScaledScreen ? MenuScale.screenSize(width) : width;
	}

	@ModifyVariable(method = "init(II)V", at = @At("HEAD"), argsOnly = true, ordinal = 1)
	private int stray$initHeight(int height) {
		return (Object) this instanceof ScaledScreen ? MenuScale.screenSize(height) : height;
	}

	@ModifyVariable(method = "resize(II)V", at = @At("HEAD"), argsOnly = true, ordinal = 0)
	private int stray$resizeWidth(int width) {
		return (Object) this instanceof ScaledScreen ? MenuScale.screenSize(width) : width;
	}

	@ModifyVariable(method = "resize(II)V", at = @At("HEAD"), argsOnly = true, ordinal = 1)
	private int stray$resizeHeight(int height) {
		return (Object) this instanceof ScaledScreen ? MenuScale.screenSize(height) : height;
	}
}
