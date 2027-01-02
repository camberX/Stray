package dev.stray.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.stray.client.render.NametagRenderer;
import dev.stray.client.visual.ChestHolder;
import dev.stray.client.visual.ChestLayer;
import dev.stray.client.visual.EarsHolder;
import dev.stray.client.visual.EarsLayer;
import dev.stray.client.visual.HeldItemShader;
import dev.stray.client.visual.NoammHolder;
import dev.stray.client.visual.NoammLayer;
import dev.stray.client.visual.PlayerSize;
import dev.stray.client.visual.Schizophrenia;
import dev.stray.client.visual.ShopCape;
import dev.stray.client.visual.ShopChest;
import dev.stray.client.visual.ShopEars;
import dev.stray.client.visual.ShopWings;
import dev.stray.client.visual.WingsHolder;
import dev.stray.client.visual.WingsLayer;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Avatar;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(AvatarRenderer.class)
public class AvatarRendererMixin {
	@Inject(
		method = "extractRenderState(Lnet/minecraft/world/entity/Avatar;Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;F)V",
		at = @At("RETURN")
	)
	private void stray$showCustomCape(Avatar entity, AvatarRenderState state, float tickDelta, CallbackInfo ci) {
		if (entity == null) {
			return;
		}
		PlayerSize.extract(entity, state);
		if (state instanceof NoammHolder noamm) {
			noamm.stray$setNoamm(null);
		}
		if (entity instanceof AbstractClientPlayer player) {
			Schizophrenia.applyPlayer(player, state, tickDelta);
		}
		if (state.skin == null) {
			return;
		}
		state.skin = ShopCape.patch(entity.getUUID(), state.skin);
		if (ShopCape.showing(entity.getUUID())) {
			state.showCape = true;
			ShopCape.seen(entity.getUUID());
		}
		if (state instanceof WingsHolder holder) {
			holder.stray$setWings(ShopWings.get(entity.getUUID()));
		}
		if (state instanceof EarsHolder ears) {
			ears.stray$setEars(ShopEars.get(entity.getUUID()));
		}
		if (state instanceof ChestHolder chest) {
			chest.stray$setChest(ShopChest.has(entity.getUUID()));
			chest.stray$setChestLook(ShopChest.get(entity.getUUID()));
		}
	}

	@Inject(method = "scale(Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;)V", at = @At("HEAD"))
	private void stray$playerSize(AvatarRenderState state, PoseStack pose, CallbackInfo ci) {
		PlayerSize.scale(state, pose);
	}

	@Inject(method = "<init>", at = @At("RETURN"))
	private void stray$addWings(EntityRendererProvider.Context context, boolean slim, CallbackInfo ci) {
		((LivingEntityRendererInvoker) this).stray$addLayer(new WingsLayer((AvatarRenderer<?>) (Object) this));
		((LivingEntityRendererInvoker) this).stray$addLayer(new ChestLayer((AvatarRenderer<?>) (Object) this, context.getEquipmentAssets()));
		((LivingEntityRendererInvoker) this).stray$addLayer(new NoammLayer((AvatarRenderer<?>) (Object) this));
		((LivingEntityRendererInvoker) this).stray$addLayer(new EarsLayer((AvatarRenderer<?>) (Object) this));
	}

	@Inject(method = "shouldShowName(Lnet/minecraft/world/entity/Avatar;D)Z", at = @At("HEAD"), cancellable = true)
	private void stray$hideNametag(Avatar entity, double dist, CallbackInfoReturnable<Boolean> cir) {
		if (NametagRenderer.hidingVanilla(entity)) {
			cir.setReturnValue(false);
		} else if (NametagRenderer.showOwnVanilla(entity)) {
			cir.setReturnValue(true);
		}
	}

	@Redirect(
		method = "renderHand",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/client/renderer/rendertype/RenderTypes;entityTranslucent(Lnet/minecraft/resources/Identifier;)Lnet/minecraft/client/renderer/rendertype/RenderType;"
		)
	)
	private RenderType stray$ghostHand(Identifier texture) {
		return HeldItemShader.wrapArm(RenderTypes.entityTranslucent(texture), texture);
	}

	@Inject(method = "renderHand", at = @At("RETURN"))
	private void stray$ghostHandMask(
		PoseStack pose,
		SubmitNodeCollector collector,
		int light,
		Identifier texture,
		ModelPart part,
		boolean sleeve,
		CallbackInfo ci
	) {
		HeldItemShader.submitArmMask(collector, pose, light, texture, part);
	}
}
