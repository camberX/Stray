package dev.stray.client.mixin;

import dev.stray.Edition;
import dev.stray.client.debug.HotmRecorder;
import dev.stray.client.diana.DianaGuess;
import dev.stray.client.dungeon.SecretWaypoints;
import dev.stray.client.dungeon.autoleap.AutoCrit;
import dev.stray.client.movement.AotvSim;
import dev.stray.client.slayer.SlayerBosses;
import dev.stray.client.visual.combat.HitFlash;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.phys.BlockHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(MultiPlayerGameMode.class)
public class MultiPlayerGameModeMixin {
	/** HOTM debug: log every container click as it is sent. */
	@Inject(method = "handleContainerInput", at = @At("HEAD"))
	private void stray$hotmDebugClick(int containerId, int slot, int button, ContainerInput type, Player player, CallbackInfo ci) {
		HotmRecorder.onClick(containerId, slot, button, type);
	}

	@Inject(method = "attack", at = @At("HEAD"))
	private void stray$slayerAttack(Player player, Entity target, CallbackInfo ci) {
		SlayerBosses.onAttack(target);
		HitFlash.onAttack(target);
	}

	/** Auto Crit (no tick delays): the Death Bow shot leaves right here. */
	@Inject(method = "releaseUsingItem", at = @At("HEAD"))
	private void stray$critBeforeRelease(Player player, CallbackInfo ci) {
		if (!Edition.LEGIT) {
			AutoCrit.beforeRelease(player);
		}
	}

	@Inject(method = "releaseUsingItem", at = @At("RETURN"))
	private void stray$critAfterRelease(Player player, CallbackInfo ci) {
		if (!Edition.LEGIT) {
			AutoCrit.afterRelease((MultiPlayerGameMode) (Object) this);
		}
	}

	@Inject(method = "useItem", at = @At("HEAD"))
	private void stray$slayerDagger(Player player, InteractionHand hand, CallbackInfoReturnable<InteractionResult> cir) {
		SlayerBosses.onUse(player.getItemInHand(hand));
		DianaGuess.onUse();
	}

	@Inject(method = "useItemOn", at = @At("HEAD"))
	private void stray$fairySoulClick(
		LocalPlayer player,
		InteractionHand hand,
		BlockHitResult hit,
		CallbackInfoReturnable<InteractionResult> cir
	) {
		DianaGuess.onUse();
		if (AotvSim.use(Minecraft.getInstance())) {
			cir.setReturnValue(InteractionResult.SUCCESS);
			return;
		}
		if (!Edition.LEGIT) {
			SecretWaypoints.onUse(hit.getBlockPos());
		}
	}
}
