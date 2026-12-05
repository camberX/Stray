package dev.stray.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.stray.client.visual.combat.SwingTrail;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Swing trail: the pose of the main-hand item at the start of its submit, after every mod has
 * moved, turned or scaled it. Reads only.
 */
@Mixin(ItemStackRenderState.class)
public class ItemStackSwingTrailMixin {
	@Inject(method = "submit", at = @At("HEAD"), require = 0)
	private void stray$swingTrailPose(PoseStack pose, SubmitNodeCollector collector, int light, int overlay, int outline, CallbackInfo ci) {
		SwingTrail.onItemSubmit(pose);
	}
}
