package dev.stray.client.mixin;

import dev.stray.client.config.StrayConfig;
import dev.stray.client.location.SkyblockLocation;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.BossHealthOverlay;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Hide boss bar: the bar at the top of the screen is only drawn in a dungeon boss fight. Only the
 * drawing is skipped; the bars are still tracked (Auto Leap and F7 titles read them).
 */
@Mixin(BossHealthOverlay.class)
public class BossHealthOverlayMixin {
	@Inject(method = "extractRenderState", at = @At("HEAD"), cancellable = true)
	private void stray$hideBossBar(GuiGraphicsExtractor graphics, CallbackInfo ci) {
		if (StrayConfig.get().hideBossBar && !(SkyblockLocation.inDungeon && SkyblockLocation.inBoss)) {
			ci.cancel();
		}
	}
}
