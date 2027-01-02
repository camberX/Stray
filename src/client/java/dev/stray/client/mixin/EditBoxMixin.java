package dev.stray.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import dev.stray.client.ui.ChatChrome;
import dev.stray.client.ui.MenuChrome;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(EditBox.class)
public abstract class EditBoxMixin {
	@Shadow
	private String suggestion;

	@Inject(method = "extractWidgetRenderState", at = @At("HEAD"))
	private void stray$field(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta, CallbackInfo ci) {
		EditBox self = (EditBox) (Object) this;
		if (!self.isVisible()) {
			return;
		}
		if (ChatChrome.enabled()) {
			if (Minecraft.getInstance().gui.screen() instanceof ChatScreen) {
				ChatChrome.ghost(suggestion);
				return;
			}
		}
		if (!MenuChrome.enabled() || !self.isBordered()) {
			return;
		}
		if (dev.stray.client.ui.MenuLayouts.active()) {
			dev.stray.client.ui.MenuLayouts.field(graphics, self);
			return;
		}
		MenuChrome.field(graphics, self);
	}

	@WrapOperation(
		method = "extractWidgetRenderState",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;blitSprite(Lcom/mojang/renderpearl/api/pipeline/RenderPipeline;Lnet/minecraft/resources/Identifier;IIII)V"
		)
	)
	private void stray$skipVanillaBorder(
		GuiGraphicsExtractor graphics,
		RenderPipeline pipeline,
		Identifier sprite,
		int x,
		int y,
		int w,
		int h,
		Operation<Void> original
	) {
		if (!MenuChrome.enabled()) {
			original.call(graphics, pipeline, sprite, x, y, w, h);
		}
	}
}
