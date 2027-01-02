package dev.stray.client.mixin.customize;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.stray.client.item.custom.CustomItems;
import dev.stray.client.item.custom.ItemTint;
import it.unimi.dsi.fastutil.ints.IntList;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.special.SpecialModelRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** While a tinted item's model is submitted, its parts take the tint (SubmitNodeCollectionMixin). */
@Mixin(ItemStackRenderState.LayerRenderState.class)
public class LayerRenderStateMixin {
	@Shadow
	private IntList tintLayers;
	@Shadow
	private SpecialModelRenderer<Object> specialRenderer;

	@Inject(method = "submit", at = @At("HEAD"))
	private void stray$beginTint(PoseStack pose, SubmitNodeCollector collector, int light, int overlay, int outline, CallbackInfo ci) {
		if (specialRenderer != null && tintLayers != null && tintLayers.size() == 2 && tintLayers.getInt(0) == CustomItems.TINT_ALL) {
			ItemTint.beginModel(tintLayers.getInt(1));
		}
	}

	@Inject(method = "submit", at = @At("RETURN"))
	private void stray$endTint(PoseStack pose, SubmitNodeCollector collector, int light, int overlay, int outline, CallbackInfo ci) {
		ItemTint.endModel();
	}
}
