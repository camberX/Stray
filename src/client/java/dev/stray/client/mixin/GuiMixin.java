package dev.stray.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import dev.stray.client.config.StrayConfig;
import dev.stray.client.dungeon.F7Titles;
import dev.stray.client.render.PlayerHud;
import dev.stray.client.render.SmoothHotbar;
import dev.stray.client.render.ThemedHotbar;
import dev.stray.client.render.VanillaHud;
import dev.stray.client.slayer.SlayerBosses;
import dev.stray.client.ui.ChatPeek;
import dev.stray.client.visual.Crosshair;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.Hud;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.gui.contextualbar.ContextualBar;
import net.minecraft.client.gui.contextualbar.ExperienceBar;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Hud.class)
public class GuiMixin {
	@Shadow
	@Final
	private static Identifier HOTBAR_SELECTION_SPRITE;

	@Shadow
	@Final
	private static Identifier CROSSHAIR_SPRITE;

	/** Custom crosshair: yours instead of the game's; the attack indicator under it stays. */
	@WrapOperation(
		method = "extractCrosshair",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;blitSprite(Lcom/mojang/renderpearl/api/pipeline/RenderPipeline;Lnet/minecraft/resources/Identifier;IIII)V"
		)
	)
	private void stray$crosshair(
		GuiGraphicsExtractor graphics,
		RenderPipeline pipeline,
		Identifier sprite,
		int x,
		int y,
		int width,
		int height,
		Operation<Void> original
	) {
		if (sprite == CROSSHAIR_SPRITE && StrayConfig.get().crosshairEnabled) {
			Crosshair.draw(graphics);
			return;
		}
		original.call(graphics, pipeline, sprite, x, y, width, height);
	}

	/** Smooth hotbar: the selection box is drawn shifted towards the slot it is gliding from. */
	@WrapOperation(
		method = "extractItemHotbar",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;blitSprite(Lcom/mojang/renderpearl/api/pipeline/RenderPipeline;Lnet/minecraft/resources/Identifier;IIII)V"
		)
	)
	private void stray$smoothHotbar(
		GuiGraphicsExtractor graphics,
		RenderPipeline pipeline,
		Identifier sprite,
		int x,
		int y,
		int width,
		int height,
		Operation<Void> original
	) {
		LocalPlayer player = Minecraft.getInstance().player;
		float offset = sprite == HOTBAR_SELECTION_SPRITE && player != null ? SmoothHotbar.offset(player.getInventory().getSelectedSlot()) : 0f;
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
		if (ThemedHotbar.active()) {
			ThemedHotbar.draw(graphics, delta, Minecraft.getInstance().player);
			ci.cancel();
		}
	}

	/** Themed hotbar: its own XP bar replaces vanilla's (the locator and jump bars stay). */
	@WrapOperation(
		method = "extractHotbarAndDecorations",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/contextualbar/ContextualBar;extractBackground(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Lnet/minecraft/client/DeltaTracker;)V")
	)
	private void stray$themedXpBack(ContextualBar bar, GuiGraphicsExtractor graphics, DeltaTracker delta,
		Operation<Void> original) {
		if (!(bar instanceof ExperienceBar) || !ThemedHotbar.active()) {
			original.call(bar, graphics, delta);
		}
	}

	@WrapOperation(
		method = "extractHotbarAndDecorations",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/contextualbar/ContextualBar;extractRenderState(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Lnet/minecraft/client/DeltaTracker;)V")
	)
	private void stray$themedXp(ContextualBar bar, GuiGraphicsExtractor graphics, DeltaTracker delta,
		Operation<Void> original) {
		if (!(bar instanceof ExperienceBar) || !ThemedHotbar.active()) {
			original.call(bar, graphics, delta);
		}
	}

	@WrapOperation(
		method = "extractHotbarAndDecorations",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/contextualbar/ContextualBar;extractExperienceLevel(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Lnet/minecraft/client/gui/Font;I)V")
	)
	private void stray$themedLevel(GuiGraphicsExtractor graphics, Font font, int level,
		Operation<Void> original) {
		if (!ThemedHotbar.active()) {
			original.call(graphics, font, level);
		}
	}

	/** Player HUD: reads your stats from the action bar, and takes out the ones it shows itself. */
	@ModifyVariable(method = "setOverlayMessage", at = @At("HEAD"), argsOnly = true)
	private Component stray$playerStats(Component message) {
		return PlayerHud.onActionBar(message);
	}

	@Inject(method = "extractHearts", at = @At("HEAD"), cancellable = true)
	private void stray$hideHearts(CallbackInfo ci) {
		if (PlayerHud.hides(PlayerHud.HIDE_HEARTS)) {
			ci.cancel();
		}
	}

	/** No absorption hearts: taken out where the rows are counted, so the armor moves down too. */
	@ModifyExpressionValue(
		method = "extractPlayerHealth",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/player/Player;getAbsorptionAmount()F")
	)
	private float stray$hideAbsorption(float amount) {
		return PlayerHud.hides(PlayerHud.HIDE_ABSORPTION) ? 0f : amount;
	}

	@Inject(method = "extractArmor", at = @At("HEAD"), cancellable = true)
	private static void stray$hideArmor(CallbackInfo ci) {
		if (PlayerHud.hides(PlayerHud.HIDE_ARMOR)) {
			ci.cancel();
		}
	}

	@Inject(method = "extractFood", at = @At("HEAD"), cancellable = true)
	private void stray$hideFood(CallbackInfo ci) {
		if (PlayerHud.hides(PlayerHud.HIDE_FOOD)) {
			ci.cancel();
		}
	}

	@Inject(method = "extractAirBubbles", at = @At("HEAD"), cancellable = true)
	private void stray$hideAir(CallbackInfo ci) {
		if (PlayerHud.hides(PlayerHud.HIDE_AIR)) {
			ci.cancel();
		}
	}

	@Inject(method = "setTitle", at = @At("HEAD"), cancellable = true)
	private void stray$slayerTitle(Component title, CallbackInfo ci) {
		if (!SlayerBosses.onTitle(title) || !F7Titles.onTitle(title)) {
			ci.cancel();
		}
	}

	@Inject(method = "setSubtitle", at = @At("HEAD"), cancellable = true)
	private void stray$f7Subtitle(Component subtitle, CallbackInfo ci) {
		if (!F7Titles.onSubtitle(subtitle)) {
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
