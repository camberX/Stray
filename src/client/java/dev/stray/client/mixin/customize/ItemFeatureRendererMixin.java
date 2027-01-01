package dev.stray.client.mixin.customize;

import dev.stray.client.item.custom.CustomItems;
import net.minecraft.client.renderer.feature.ItemFeatureRenderer;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** A layer marked by CuboidItemModelWrapperMixin: every quad, tinted or not, takes the custom color. */
@Mixin(ItemFeatureRenderer.class)
public class ItemFeatureRendererMixin {
	@Inject(method = "getLayerColorSafe([ILnet/minecraft/client/resources/model/geometry/BakedQuad$MaterialInfo;)I", require = 0, at = @At("HEAD"), cancellable = true)
	private static void stray$tintAll(int[] layers, BakedQuad.MaterialInfo info, CallbackInfoReturnable<Integer> cir) {
		if (layers != null && layers.length == 2 && layers[0] == CustomItems.TINT_ALL) {
			cir.setReturnValue(layers[1]);
		}
	}
}
