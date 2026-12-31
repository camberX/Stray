package dev.stray.client.mixin;

import dev.stray.client.menu.StorageOverlay;
import dev.stray.client.mining.HotmPresets;
import net.minecraft.client.KeyboardHandler;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.CharacterEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Typed text for renaming a storage page in the storage overlay. */
@Mixin(KeyboardHandler.class)
public abstract class StorageOverlayCharMixin {
	@Inject(method = "charTyped", at = @At("HEAD"), cancellable = true)
	private void stray$storageName(long handle, CharacterEvent event, CallbackInfo ci) {
		Minecraft client = Minecraft.getInstance();
		if (handle != client.getWindow().handle() || !(client.gui.screen() instanceof AbstractContainerScreen<?> screen)
			|| !event.isAllowedChatCharacter()) {
			return;
		}
		String typed = event.codepointAsString();
		if (HotmPresets.charTyped(typed) || StorageOverlay.handles(screen) && StorageOverlay.charTyped(typed)) {
			ci.cancel();
		}
	}
}
