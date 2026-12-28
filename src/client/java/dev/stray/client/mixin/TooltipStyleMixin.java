package dev.stray.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.stray.client.render.TooltipStyle;
import java.util.List;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Themed GUIs, "Tooltip style": see {@link TooltipStyle}. */
@Mixin(GuiGraphicsExtractor.class)
public class TooltipStyleMixin {
	@WrapOperation(method = "tooltip", at = @At(value = "INVOKE",
		target = "Lnet/minecraft/client/gui/screens/inventory/tooltip/TooltipRenderUtil;extractTooltipBackground(Lnet/minecraft/client/gui/GuiGraphicsExtractor;IIIILnet/minecraft/resources/Identifier;)V"))
	private void stray$frame(GuiGraphicsExtractor graphics, int x, int y, int w, int h, Identifier sprite, Operation<Void> original,
		@Local(argsOnly = true) Font font, @Local(argsOnly = true) List<ClientTooltipComponent> lines) {
		if (!TooltipStyle.draw(graphics, font, lines, x, y, w, h)) {
			original.call(graphics, x, y, w, h, sprite);
		}
	}

	@WrapOperation(method = "tooltip", at = @At(value = "INVOKE",
		target = "Lnet/minecraft/client/gui/screens/inventory/tooltip/ClientTooltipComponent;extractText(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Lnet/minecraft/client/gui/Font;II)V"))
	private void stray$name(ClientTooltipComponent line, GuiGraphicsExtractor graphics, Font font, int x, int y, Operation<Void> original,
		@Local(argsOnly = true) List<ClientTooltipComponent> lines) {
		original.call(line, graphics, font, line == lines.get(0) ? x + TooltipStyle.nameShift(font, lines) : x, y);
	}
}
