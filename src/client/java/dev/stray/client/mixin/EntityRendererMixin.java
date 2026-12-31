package dev.stray.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.stray.client.config.EntityKind;
import dev.stray.client.render.MobGlowRenderer;
import dev.stray.client.render.NametagRenderer;
import dev.stray.client.visual.FillEspMarker;
import dev.stray.client.visual.HeldItemShader;
import dev.stray.client.visual.NickHider;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(EntityRenderer.class)
public class EntityRendererMixin {
	/**
	 * Bypass frustum culling for fill ESP and for glow that should show
	 * through walls, so those entities still submit when occluded.
	 */
	@Inject(method = "affectedByCulling", at = @At("HEAD"), cancellable = true)
	private void stray$disableCulling(Entity entity, CallbackInfoReturnable<Boolean> cir) {
		if (!HeldItemShader.playerFillActive() && !MobGlowRenderer.glowEnabled()) {
			return;
		}
		if (HeldItemShader.shouldFillThroughWalls(entity)) {
			cir.setReturnValue(false);
			return;
		}
		if (MobGlowRenderer.shouldBypassCulling(entity)) {
			cir.setReturnValue(false);
		}
	}

	@Inject(
		method = "extractRenderState(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/client/renderer/entity/state/EntityRenderState;F)V",
		at = @At("RETURN")
	)
	private void stray$nickTag(Entity entity, EntityRenderState state, float tickDelta, CallbackInfo ci) {
		if (state instanceof FillEspMarker marker) {
			boolean fill = HeldItemShader.shouldFillEntity(entity);
			marker.stray$setFillEsp(fill);
			if (fill) {
				marker.stray$setFillKind(EntityKind.of(entity));
			}
		}
		if (MobGlowRenderer.glowEnabled()) {
			int glow = MobGlowRenderer.outlineColor(entity);
			if (glow != 0 && (!MobGlowRenderer.hasVanillaGlow(entity) || dev.stray.client.config.StrayConfig.get().hideVanillaGlow)) {
				state.outlineColor = glow;
				if (!dev.stray.Edition.LEGIT && MobGlowRenderer.hazed(glow)) {
					dev.stray.client.render.GlowBoxModels.add(entity, tickDelta, glow);
				}
			}
		}
		MobGlowRenderer.outlined(state.outlineColor);
		if (NametagRenderer.hidingVanilla(entity)) {
			// A player's name goes on to other mods, then AvatarNameTagMixin takes it.
			state.nameTag = entity instanceof net.minecraft.world.entity.Avatar ? entity.getDisplayName() : null;
			state.scoreText = null;
			return;
		}
		if (state.nameTag != null) {
			state.nameTag = NickHider.rewrite(state.nameTag);
		}
	}

	@Inject(method = "shouldShowName(Lnet/minecraft/world/entity/Entity;D)Z", at = @At("HEAD"), cancellable = true)
	private void stray$hideName(Entity entity, double dist, CallbackInfoReturnable<Boolean> cir) {
		if (NametagRenderer.hidingVanilla(entity)) {
			cir.setReturnValue(false);
		}
	}

	@Inject(
		method = "submitNameDisplay(Lnet/minecraft/client/renderer/entity/state/EntityRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/level/CameraRenderState;I)V",
		at = @At("HEAD"),
		cancellable = true
	)
	private void stray$hideNameDisplay(
		EntityRenderState state,
		PoseStack pose,
		SubmitNodeCollector collector,
		CameraRenderState camera,
		int yOffset,
		CallbackInfo ci
	) {
		if (NametagRenderer.hidingVanillaState(state)) {
			ci.cancel();
		}
	}
}
