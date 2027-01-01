package dev.stray.client.mixin.customize;

import com.llamalad7.mixinextras.sugar.Local;
import dev.stray.client.item.custom.CustomItems;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.item.CuboidItemModelWrapper;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.world.entity.ItemOwner;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Item icons of armor with no dye tint of its own (iron, gold, diamond...): marks the layer so
 * every quad takes the custom color (ItemFeatureRendererMixin), and keys the icon on it.
 */
@Mixin(CuboidItemModelWrapper.class)
public class CuboidItemModelWrapperMixin {
	@Inject(method = "update", require = 0, at = @At("TAIL"))
	private void stray$anyArmorTint(ItemStackRenderState state, ItemStack stack, ItemModelResolver resolver, ItemDisplayContext context,
		ClientLevel level, ItemOwner owner, int seed, CallbackInfo ci, @Local ItemStackRenderState.LayerRenderState layer) {
		Integer tint = CustomItems.anyArmorTint(stack);
		if (tint == null || !layer.tintLayers().isEmpty()) {
			return;
		}
		layer.tintLayers().add(CustomItems.TINT_ALL);
		layer.tintLayers().add((int) tint);
		state.appendModelIdentityElement(tint);
	}
}
