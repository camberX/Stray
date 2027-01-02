package dev.stray.client.mixin.customize;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.stray.client.item.custom.HeadTint;
import dev.stray.client.item.custom.ItemTint;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.layers.CustomHeadLayer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Worn heads take their item's tint. */
@Mixin(CustomHeadLayer.class)
public class CustomHeadLayerMixin {
	private static final String SUBMIT = "submit(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;ILnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;FF)V";

	@Inject(method = SUBMIT, require = 0, at = @At("HEAD"))
	private void stray$beginTint(PoseStack pose, SubmitNodeCollector collector, int light, LivingEntityRenderState state, float yaw, float pitch, CallbackInfo ci) {
		ItemTint.beginModel(((HeadTint) state).stray$headTint());
	}

	@Inject(method = SUBMIT, require = 0, at = @At("RETURN"))
	private void stray$endTint(PoseStack pose, SubmitNodeCollector collector, int light, LivingEntityRenderState state, float yaw, float pitch, CallbackInfo ci) {
		ItemTint.endModel();
	}
}
