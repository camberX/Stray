package dev.stray.client.mixin;

import dev.stray.client.menu.StorageOverlay;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Storage overlay input, taken straight from the mouse before the screen (or any other mod's
 * screen hooks) sees it, so nothing in between can swallow a click meant for the overlay.
 */
@Mixin(value = MouseHandler.class, priority = 500)
public abstract class StorageOverlayInputMixin {
	@Inject(method = "onButton", at = @At("HEAD"), cancellable = true)
	private void stray$storageClick(long handle, MouseButtonInfo info, int action, CallbackInfo ci) {
		Minecraft client = Minecraft.getInstance();
		if (!(client.gui.screen() instanceof AbstractContainerScreen<?> screen) || !StorageOverlay.handles(screen)) {
			return;
		}
		if (handle != client.getWindow().handle()) {
			if (action == 1) {
				StorageOverlay.debug("press skipped: event window {} is not the game window {}", handle, client.getWindow().handle());
			}
			return;
		}
		ci.cancel();
		if (action != 1) {
			return; // releases do nothing in the overlay
		}
		MouseHandler mouse = (MouseHandler) (Object) this;
		double x = mouse.getScaledXPos(client.getWindow());
		double y = mouse.getScaledYPos(client.getWindow());
		if (dev.stray.client.menu.ContainerValue.mouseClicked(screen, x, y)) {
			return;
		}
		StorageOverlay.click(screen, new MouseButtonEvent(x, y, info));
	}

	@Inject(method = "onScroll", at = @At("HEAD"), cancellable = true)
	private void stray$storageScroll(long handle, double xOffset, double yOffset, CallbackInfo ci) {
		Minecraft client = Minecraft.getInstance();
		if (client.gui.screen() instanceof AbstractContainerScreen<?> screen && StorageOverlay.handles(screen)
			&& handle == client.getWindow().handle()) {
			ci.cancel();
			MouseHandler mouse = (MouseHandler) (Object) this;
			if (dev.stray.client.menu.ContainerValue.mouseScrolled(screen, mouse.getScaledXPos(client.getWindow()), mouse.getScaledYPos(client.getWindow()), yOffset)) {
				return;
			}
			StorageOverlay.mouseScrolled(yOffset);
		}
	}
}
