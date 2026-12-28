package dev.stray.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import dev.stray.client.config.StrayConfig;
import dev.stray.client.ui.Theme;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.tooltip.TooltipRenderUtil;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Themed GUIs, "Theme colour tooltip border": the item tooltip's frame is drawn as a one-pixel
 * line in the theme accent in place of vanilla's purple frame sprite. The background is kept.
 */
@Mixin(TooltipRenderUtil.class)
public class TooltipRenderUtilMixin {
	/** The sprites are drawn 3 (padding) + 9 (margin) pixels outside the content box. */
	private static final int SPRITE_OUTSET = 12;
	private static final int PADDING = 3;

	@WrapOperation(
		method = "extractTooltipBackground",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;blitSprite(Lcom/mojang/renderpearl/api/pipeline/RenderPipeline;Lnet/minecraft/resources/Identifier;IIII)V",
			ordinal = 1
		)
	)
	private static void stray$themedFrame(GuiGraphicsExtractor graphics, RenderPipeline pipeline, Identifier sprite, int x, int y, int w, int h, Operation<Void> original) {
		StrayConfig config = StrayConfig.get();
		if (config == null || !config.themedGuisEnabled || !config.themedTooltipBorder) {
			original.call(graphics, pipeline, sprite, x, y, w, h);
			return;
		}
		Theme.refresh();
		int inset = SPRITE_OUTSET - PADDING;
		graphics.outline(x + inset, y + inset, w - 2 * inset, h - 2 * inset, Theme.ACCENT);
	}
}
