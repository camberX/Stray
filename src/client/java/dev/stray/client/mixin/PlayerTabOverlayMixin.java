package dev.stray.client.mixin;

import dev.stray.client.visual.NickHider;
import net.minecraft.client.gui.components.PlayerTabOverlay;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(PlayerTabOverlay.class)
public class PlayerTabOverlayMixin {
	@Inject(method = "setFooter", at = @At("HEAD"))
	private void stray$slayerFooter(Component footer, org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) {
		dev.stray.client.slayer.SlayerBosses.onTabFooter(footer);
		dev.stray.client.menu.DungeonStats.onTabFooter(footer);
	}

	@Inject(method = "getNameForDisplay", at = @At("RETURN"), cancellable = true)
	private void stray$nick(PlayerInfo info, CallbackInfoReturnable<Component> cir) {
		cir.setReturnValue(NickHider.rewrite(cir.getReturnValue()));
	}
}
