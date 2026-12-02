package dev.stray.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.stray.client.ui.MenuScale;
import dev.stray.client.ui.ScaledScreen;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/** Hands a {@link ScaledScreen} the mouse in its own units. */
@Mixin(MouseHandler.class)
public abstract class ScaledScreenMouseMixin {
	@Unique
	private static MouseButtonEvent stray$scaled(MouseButtonEvent event) {
		float k = MenuScale.wholeUnit();
		return new MouseButtonEvent(event.x() / k, event.y() / k, event.buttonInfo());
	}

	@WrapOperation(method = "onButton", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/screens/Screen;mouseClicked(Lnet/minecraft/client/input/MouseButtonEvent;Z)Z"))
	private boolean stray$clicked(Screen screen, MouseButtonEvent event, boolean doubleClick, Operation<Boolean> original) {
		return original.call(screen, screen instanceof ScaledScreen ? stray$scaled(event) : event, doubleClick);
	}

	@WrapOperation(method = "onButton", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/screens/Screen;mouseReleased(Lnet/minecraft/client/input/MouseButtonEvent;)Z"))
	private boolean stray$released(Screen screen, MouseButtonEvent event, Operation<Boolean> original) {
		return original.call(screen, screen instanceof ScaledScreen ? stray$scaled(event) : event);
	}

	@WrapOperation(method = "onScroll", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/screens/Screen;mouseScrolled(DDDD)Z"))
	private boolean stray$scrolled(Screen screen, double x, double y, double h, double v, Operation<Boolean> original) {
		if (screen instanceof ScaledScreen) {
			float k = MenuScale.wholeUnit();
			x /= k;
			y /= k;
		}
		return original.call(screen, x, y, h, v);
	}

	@WrapOperation(method = "handleAccumulatedMovement", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/screens/Screen;mouseMoved(DD)V"))
	private void stray$moved(Screen screen, double x, double y, Operation<Void> original) {
		if (screen instanceof ScaledScreen) {
			float k = MenuScale.wholeUnit();
			x /= k;
			y /= k;
		}
		original.call(screen, x, y);
	}

	@WrapOperation(method = "handleAccumulatedMovement", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/screens/Screen;mouseDragged(Lnet/minecraft/client/input/MouseButtonEvent;DD)Z"))
	private boolean stray$dragged(Screen screen, MouseButtonEvent event, double dx, double dy, Operation<Boolean> original) {
		if (!(screen instanceof ScaledScreen)) {
			return original.call(screen, event, dx, dy);
		}
		float k = MenuScale.wholeUnit();
		return original.call(screen, stray$scaled(event), dx / k, dy / k);
	}
}
