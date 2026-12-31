package dev.stray.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.stray.client.item.custom.CustomItems;
import dev.stray.client.item.custom.SharedCustomize;
import dev.stray.client.visual.LegacyBackwardsWalk;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LivingEntity.class)
public class LivingEntityMixin {
	@Shadow
	public float yBodyRot;

	/** Customized armor keeps its custom look when Hypixel re-sends it for animated dyes. */
	@Inject(method = "setItemSlot", at = @At("HEAD"), require = 0)
	private void stray$keepCustomized(EquipmentSlot slot, ItemStack stack, CallbackInfo ci) {
		LivingEntity self = (LivingEntity) (Object) this;
		if (self == Minecraft.getInstance().player) {
			CustomItems.inherit(self.getItemBySlot(slot), stack);
		} else if (self instanceof Player player && self.level().isClientSide()) {
			// Another Stray user's shared /st customize look on what they wear.
			SharedCustomize.changed(player, slot, stack);
		}
	}

	@WrapOperation(method = "tick", at = @At(value = "INVOKE", target = "Lnet/minecraft/util/Mth;abs(F)F"))
	private float stray$rotateBackwardsWalking(float value, Operation<Float> original) {
		return LegacyBackwardsWalk.enabled() ? 0.0F : original.call(value);
	}

	@WrapOperation(method = "tickHeadTurn", at = @At(value = "INVOKE", target = "Ljava/lang/Math;abs(F)F"))
	private float stray$backwardsWalkingHeadRotation(float value, Operation<Float> original) {
		if (!LegacyBackwardsWalk.enabled()) {
			return original.call(value);
		}
		float rotation = Mth.clamp(value, -75.0F, 75.0F);
		this.yBodyRot = ((LivingEntity) (Object) this).getYRot() - rotation;
		if (Math.abs(rotation) > 50.0F) {
			this.yBodyRot += rotation * 0.2F;
		}
		return Float.MIN_VALUE;
	}
}
