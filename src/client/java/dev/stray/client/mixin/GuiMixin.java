package dev.stray.client.mixin;

import dev.stray.client.render.VanillaHud;
import dev.stray.client.ui.ChatPeek;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.Hud;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Hud.class)
public class GuiMixin {
	@org.spongepowered.asm.mixin.Shadow
	@org.spongepowered.asm.mixin.Final
	private static net.minecraft.resources.Identifier HOTBAR_SELECTION_SPRITE;

	@org.spongepowered.asm.mixin.Shadow
	@org.spongepowered.asm.mixin.Final
	private static net.minecraft.resources.Identifier CROSSHAIR_SPRITE;

	/** Custom crosshair: yours instead of the game's; the attack indicator under it stays. */
	@com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation(
		method = "extractCrosshair",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;blitSprite(Lcom/mojang/renderpearl/api/pipeline/RenderPipeline;Lnet/minecraft/resources/Identifier;IIII)V"
		)
	)
	private void stray$crosshair(
		GuiGraphicsExtractor graphics,
		com.mojang.renderpearl.api.pipeline.RenderPipeline pipeline,
		net.minecraft.resources.Identifier sprite,
		int x,
		int y,
		int width,
		int height,
		com.llamalad7.mixinextras.injector.wrapoperation.Operation<Void> original
	) {
		if (sprite == CROSSHAIR_SPRITE && dev.stray.client.config.StrayConfig.get().crosshairEnabled) {
			dev.stray.client.visual.Crosshair.draw(graphics);
			return;
		}
		original.call(graphics, pipeline, sprite, x, y, width, height);
	}

	/** Smooth hotbar: the selection box is drawn shifted towards the slot it is gliding from. */
	@com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation(
		method = "extractItemHotbar",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;blitSprite(Lcom/mojang/renderpearl/api/pipeline/RenderPipeline;Lnet/minecraft/resources/Identifier;IIII)V"
		)
	)
	private void stray$smoothHotbar(
		GuiGraphicsExtractor graphics,
		com.mojang.renderpearl.api.pipeline.RenderPipeline pipeline,
		net.minecraft.resources.Identifier sprite,
		int x,
		int y,
		int width,
		int height,
		com.llamalad7.mixinextras.injector.wrapoperation.Operation<Void> original
	) {
		net.minecraft.client.Minecraft client = net.minecraft.client.Minecraft.getInstance();
		if (sprite != HOTBAR_SELECTION_SPRITE || client.player == null) {
			original.call(graphics, pipeline, sprite, x, y, width, height);
			return;
		}
		float offset = dev.stray.client.render.SmoothHotbar.offset(client.player.getInventory().getSelectedSlot());
		if (offset == 0f) {
			original.call(graphics, pipeline, sprite, x, y, width, height);
			return;
		}
		graphics.pose().pushMatrix();
		graphics.pose().translate(offset, 0f);
		try {
			original.call(graphics, pipeline, sprite, x, y, width, height);
		} finally {
			graphics.pose().popMatrix();
		}
	}

	/** Themed hotbar: Stray draws the hotbar in the theme's look instead. */
	@Inject(method = "extractItemHotbar", at = @At("HEAD"), cancellable = true)
	private void stray$themedHotbar(GuiGraphicsExtractor graphics, DeltaTracker delta, CallbackInfo ci) {
		if (dev.stray.client.render.ThemedHotbar.active()) {
			dev.stray.client.render.ThemedHotbar.draw(graphics, delta, net.minecraft.client.Minecraft.getInstance().player);
			ci.cancel();
		}
	}

	/** Themed hotbar: its own XP bar replaces vanilla's (the locator and jump bars stay). */
	@com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation(
		method = "extractHotbarAndDecorations",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/contextualbar/ContextualBar;extractBackground(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Lnet/minecraft/client/DeltaTracker;)V")
	)
	private void stray$themedXpBack(net.minecraft.client.gui.contextualbar.ContextualBar bar, GuiGraphicsExtractor graphics, DeltaTracker delta,
		com.llamalad7.mixinextras.injector.wrapoperation.Operation<Void> original) {
		if (bar instanceof net.minecraft.client.gui.contextualbar.ExperienceBar && dev.stray.client.render.ThemedHotbar.active()) {
			return;
		}
		original.call(bar, graphics, delta);
	}

	@com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation(
		method = "extractHotbarAndDecorations",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/contextualbar/ContextualBar;extractRenderState(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Lnet/minecraft/client/DeltaTracker;)V")
	)
	private void stray$themedXp(net.minecraft.client.gui.contextualbar.ContextualBar bar, GuiGraphicsExtractor graphics, DeltaTracker delta,
		com.llamalad7.mixinextras.injector.wrapoperation.Operation<Void> original) {
		if (bar instanceof net.minecraft.client.gui.contextualbar.ExperienceBar && dev.stray.client.render.ThemedHotbar.active()) {
			return;
		}
		original.call(bar, graphics, delta);
	}

	@com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation(
		method = "extractHotbarAndDecorations",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/contextualbar/ContextualBar;extractExperienceLevel(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Lnet/minecraft/client/gui/Font;I)V")
	)
	private void stray$themedLevel(GuiGraphicsExtractor graphics, net.minecraft.client.gui.Font font, int level,
		com.llamalad7.mixinextras.injector.wrapoperation.Operation<Void> original) {
		if (dev.stray.client.render.ThemedHotbar.active()) {
			return;
		}
		original.call(graphics, font, level);
	}

	/** Player HUD: reads your stats from the action bar, and takes out the ones it shows itself. */
	@org.spongepowered.asm.mixin.injection.ModifyVariable(method = "setOverlayMessage", at = @At("HEAD"), argsOnly = true)
	private Component stray$playerStats(Component message) {
		return dev.stray.client.render.PlayerHud.onActionBar(message);
	}

	@Inject(method = "extractHearts", at = @At("HEAD"), cancellable = true)
	private void stray$hideHearts(CallbackInfo ci) {
		if (dev.stray.client.render.PlayerHud.hides(dev.stray.client.render.PlayerHud.HIDE_HEARTS)) {
			ci.cancel();
		}
	}

	/** No absorption hearts: taken out where the rows are counted, so the armor moves down too. */
	@com.llamalad7.mixinextras.injector.ModifyExpressionValue(
		method = "extractPlayerHealth",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/player/Player;getAbsorptionAmount()F")
	)
	private float stray$hideAbsorption(float amount) {
		return dev.stray.client.render.PlayerHud.hides(dev.stray.client.render.PlayerHud.HIDE_ABSORPTION) ? 0f : amount;
	}

	@Inject(method = "extractArmor", at = @At("HEAD"), cancellable = true)
	private static void stray$hideArmor(CallbackInfo ci) {
		if (dev.stray.client.render.PlayerHud.hides(dev.stray.client.render.PlayerHud.HIDE_ARMOR)) {
			ci.cancel();
		}
	}

	@Inject(method = "extractFood", at = @At("HEAD"), cancellable = true)
	private void stray$hideFood(CallbackInfo ci) {
		if (dev.stray.client.render.PlayerHud.hides(dev.stray.client.render.PlayerHud.HIDE_FOOD)) {
			ci.cancel();
		}
	}

	@Inject(method = "extractAirBubbles", at = @At("HEAD"), cancellable = true)
	private void stray$hideAir(CallbackInfo ci) {
		if (dev.stray.client.render.PlayerHud.hides(dev.stray.client.render.PlayerHud.HIDE_AIR)) {
			ci.cancel();
		}
	}

	@Inject(method = "setTitle", at = @At("HEAD"), cancellable = true)
	private void stray$slayerTitle(Component title, CallbackInfo ci) {
		if (!dev.stray.client.slayer.SlayerBosses.onTitle(title) || !dev.stray.client.dungeon.F7Titles.onTitle(title)) {
			ci.cancel();
		}
	}

	@Inject(method = "setSubtitle", at = @At("HEAD"), cancellable = true)
	private void stray$f7Subtitle(Component subtitle, CallbackInfo ci) {
		if (!dev.stray.client.dungeon.F7Titles.onSubtitle(subtitle)) {
			ci.cancel();
		}
	}

	@ModifyArg(
		method = "extractChat",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/client/gui/components/ChatComponent;extractRenderState(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Lnet/minecraft/client/gui/Font;IIILnet/minecraft/client/gui/components/ChatComponent$DisplayMode;Z)V"
		),
		index = 5
	)
	private ChatComponent.DisplayMode stray$peekChat(ChatComponent.DisplayMode mode) {
		return ChatPeek.holding() ? ChatComponent.DisplayMode.FOREGROUND : mode;
	}

	@Inject(method = "extractScoreboardSidebar", at = @At("HEAD"), cancellable = true)
	private void stray$skipScoreboard(GuiGraphicsExtractor graphics, DeltaTracker delta, CallbackInfo ci) {
		if (VanillaHud.customScoreboard()) {
			ci.cancel();
		}
	}
}
