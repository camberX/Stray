package dev.stray.client.mixin;

import dev.stray.client.menu.StorageOverlay;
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
		if (!dev.stray.Edition.LEGIT && handle == client.getWindow().handle() && client.gui.screen() instanceof AbstractContainerScreen<?>
			&& event.isAllowedChatCharacter() && dev.stray.client.mining.HotmPresets.charTyped(event.codepointAsString())) {
			ci.cancel();
			return;
		}
		if (handle == client.getWindow().handle() && client.gui.screen() instanceof AbstractContainerScreen<?> screen
			&& StorageOverlay.handles(screen) && event.isAllowedChatCharacter() && StorageOverlay.charTyped(event.codepointAsString())) {
			ci.cancel();
		}
	}
}
