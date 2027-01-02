package dev.stray.client.mixin.customize;

import com.llamalad7.mixinextras.sugar.Local;
import dev.stray.client.item.custom.CustomItems;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.item.SpecialModelWrapper;
import net.minecraft.world.entity.ItemOwner;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Items drawn as a model (heads, shields, tridents...): notes the item's tint for LayerRenderStateMixin. */
@Mixin(SpecialModelWrapper.class)
public class SpecialModelWrapperMixin {
	@Inject(method = "update", require = 0, at = @At("TAIL"))
	private void stray$tint(ItemStackRenderState state, ItemStack stack, ItemModelResolver resolver, ItemDisplayContext context,
		ClientLevel level, ItemOwner owner, int seed, CallbackInfo ci, @Local ItemStackRenderState.LayerRenderState layer) {
		Integer tint = CustomItems.tint(stack);
		if (tint != null) {
			layer.tintLayers().clear();
			layer.tintLayers().add(CustomItems.TINT_ALL);
			layer.tintLayers().add((int) tint);
			state.appendModelIdentityElement(tint);
		}
	}
}
