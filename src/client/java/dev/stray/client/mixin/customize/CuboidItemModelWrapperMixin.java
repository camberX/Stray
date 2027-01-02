package dev.stray.client.mixin.customize;

import com.llamalad7.mixinextras.sugar.Local;
import dev.stray.client.item.custom.CustomItems;
import dev.stray.client.item.custom.ItemTint;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.item.CuboidItemModelWrapper;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
//? if >=26.3 {
import net.minecraft.client.resources.model.geometry.ItemQuads;
//?} else {
/*import net.minecraft.client.resources.model.geometry.QuadCollection;*///?}
import net.minecraft.world.entity.ItemOwner;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Item icons of armor with no dye tint of its own (iron, gold, diamond...): marks the layer so
 * every quad takes the custom color (ItemFeatureRendererMixin), and keys the icon on it. Items with a
 * tint do the same, drawn from a greyscale texture (ItemTint).
 */
@Mixin(CuboidItemModelWrapper.class)
public class CuboidItemModelWrapperMixin {
	//? if >=26.3 {
	@Shadow
	@Final
	private ItemQuads itemQuads;
	//?} else {
	/*@Shadow
	@Final
	private QuadCollection quads;*///?}

	@Inject(method = "update", require = 0, at = @At("TAIL"))
	private void stray$anyArmorTint(ItemStackRenderState state, ItemStack stack, ItemModelResolver resolver, ItemDisplayContext context,
		ClientLevel level, ItemOwner owner, int seed, CallbackInfo ci, @Local ItemStackRenderState.LayerRenderState layer) {
		Integer whole = CustomItems.tint(stack);
		if (whole != null) {
			//? if >=26.3 {
			layer.setQuads(new ItemQuads(ItemTint.grey(itemQuads.all()), ItemTint.grey(itemQuads.solid()), ItemTint.grey(itemQuads.translucent())));
			//?} else {
			/*layer.prepareQuadList().clear();
			layer.prepareQuadList().addAll(ItemTint.grey(quads.getAll()));*///?}
			layer.tintLayers().clear();
			layer.tintLayers().add(CustomItems.TINT_ALL);
			layer.tintLayers().add((int) whole);
			state.appendModelIdentityElement(whole);
			return;
		}
		Integer tint = CustomItems.anyArmorTint(stack);
		if (tint == null || !layer.tintLayers().isEmpty()) {
			return;
		}
		layer.tintLayers().add(CustomItems.TINT_ALL);
		layer.tintLayers().add((int) tint);
		state.appendModelIdentityElement(tint);
	}
}
