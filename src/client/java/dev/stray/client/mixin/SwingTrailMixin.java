package dev.stray.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.stray.client.visual.combat.SwingTrail;
//? if >=26.3 {
import net.minecraft.client.renderer.FirstPersonHandsAndItemsRenderer;
import net.minecraft.client.renderer.state.level.FirstPersonHandsAndItemsRenderState;
import net.minecraft.client.renderer.state.level.PlayerRenderState;
//?} else {
/*import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;*///?}
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Swing trail: tells {@link SwingTrail} the main-hand item is about to be drawn (its pose is read
 * a step later, in ItemStackSwingTrailMixin, after other mods moved it). Watches
 * only; nothing about the swing or the item changes.
 */
//? if >=26.3 {
@Mixin(FirstPersonHandsAndItemsRenderer.class)
//?} else {
/*@Mixin(ItemInHandRenderer.class)*///?}
public class SwingTrailMixin {
	@Inject(
		method = "submitArmWithItem",
		at = @At(
			value = "INVOKE",
			//? if >=26.3 {
			target = "Lnet/minecraft/client/renderer/item/ItemStackRenderState;submit(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;III)V"
			//?} else {
			/*target = "Lnet/minecraft/client/renderer/ItemInHandRenderer;renderItem(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemDisplayContext;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;I)V"*///?}
		),
		require = 0
	)
	private void stray$swingTrail(
		//? if >=26.3 {
		PlayerRenderState playerState,
		FirstPersonHandsAndItemsRenderState hands,
		float partialTick,
		//?} else {
		/*AbstractClientPlayer player,
		float tickDelta,*///?}
		float pitch,
		InteractionHand hand,
		float swingProgress,
		ItemStack itemStack,
		float equippedProgress,
		PoseStack poseStack,
		SubmitNodeCollector collector,
		int light,
		CallbackInfo ci
	) {
		if (hand != InteractionHand.MAIN_HAND || itemStack == null || itemStack.isEmpty()) {
			return;
		}
		//? if >=26.3 {
		HumanoidArm arm = playerState.avatarRenderState == null ? HumanoidArm.RIGHT : playerState.avatarRenderState.mainArm;
		//?} else {
		/*HumanoidArm arm = player.getMainArm();*///?}
		SwingTrail.expect(collector, swingProgress, arm == HumanoidArm.LEFT, itemStack);
	}
}
