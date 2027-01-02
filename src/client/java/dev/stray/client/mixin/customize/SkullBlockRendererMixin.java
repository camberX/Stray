package dev.stray.client.mixin.customize;

import dev.stray.client.item.custom.ItemTint;
import net.minecraft.client.renderer.blockentity.SkullBlockRenderer;
import net.minecraft.client.renderer.rendertype.RenderType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** A tinted head (item or worn) is drawn from a greyscale copy of its skin. */
@Mixin(SkullBlockRenderer.class)
public class SkullBlockRendererMixin {
	@ModifyVariable(method = "submitSkull", require = 0, at = @At("HEAD"), argsOnly = true)
	private static RenderType stray$greySkin(RenderType original) {
		return ItemTint.skull(original);
	}
}
