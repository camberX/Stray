package dev.stray.client.mixin;

import dev.stray.client.render.NametagRenderer;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.world.entity.Avatar;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Where Stray draws a player's name itself: takes the finished vanilla nametag, with whatever
 * other mods put on it, and leaves none for the game to draw. The high priority runs this after them.
 */
@Mixin(value = AvatarRenderer.class, priority = 2000)
public class AvatarNameTagMixin {
	@Inject(
		method = "extractRenderState(Lnet/minecraft/world/entity/Avatar;Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;F)V",
		at = @At("TAIL")
	)
	private void stray$takeName(Avatar entity, AvatarRenderState state, float tickDelta, CallbackInfo ci) {
		if (NametagRenderer.hidingVanilla(entity)) {
			NametagRenderer.takeName(entity, state.nameTag);
			state.nameTag = null;
		}
	}
}
