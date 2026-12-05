package dev.stray.client.mixin;

import dev.stray.client.visual.combat.HitFlash;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Hit flash: the flash strength per mob, and the overlay column it picks. Visual only. */
@Mixin(LivingEntityRenderer.class)
public abstract class HitFlashRendererMixin {
	@Inject(
		method = "extractRenderState(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;F)V",
		at = @At("RETURN")
	)
	private void stray$hitFlash(LivingEntity entity, LivingEntityRenderState state, float partialTick, CallbackInfo ci) {
		HitFlash.extract(entity, state, partialTick);
	}

	@Inject(method = "getOverlayCoords(Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;F)I", at = @At("HEAD"), cancellable = true)
	private static void stray$hitFlashOverlay(LivingEntityRenderState state, float whiteProgress, CallbackInfoReturnable<Integer> cir) {
		if (HitFlash.enabled()) {
			cir.setReturnValue(HitFlash.overlay(state, whiteProgress));
		}
	}
}
