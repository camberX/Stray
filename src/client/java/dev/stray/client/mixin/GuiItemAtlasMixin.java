package dev.stray.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import dev.stray.client.menu.StorageOverlay;
import net.minecraft.client.gui.render.GuiItemAtlas;
import net.minecraft.client.renderer.item.TrackingItemStackRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Item icons in the GUI are cached, but an animated one (any enchanted item) is drawn again every
 * frame, each in a GPU pass of its own. The storage overlay shows hundreds, so there they take turns.
 */
@Mixin(GuiItemAtlas.class)
public abstract class GuiItemAtlasMixin {
	@ModifyExpressionValue(
		method = "getOrUpdate",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/item/TrackingItemStackRenderState;isAnimated()Z")
	)
	private boolean stray$takeTurns(boolean animated, @Local(argsOnly = true) TrackingItemStackRenderState item) {
		return animated && StorageOverlay.animateNow(item.getModelIdentity());
	}
}
