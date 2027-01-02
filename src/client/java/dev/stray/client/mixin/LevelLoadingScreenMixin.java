package dev.stray.client.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.stray.client.ui.LoadingLook;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.LevelLoadingScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.LevelLoadTracker;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.progress.ChunkLoadStatusView;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/** "Loading terrain" in the main menu's style (LoadingLook), through portals too. */
@Mixin(LevelLoadingScreen.class)
public abstract class LevelLoadingScreenMixin implements LoadingLook.Status {
	@Shadow private LevelLoadTracker loadTracker;
	@Shadow private float smoothedProgress;
	@Shadow @org.spongepowered.asm.mixin.Final private static Component DOWNLOADING_TERRAIN_TEXT;

	@Override
	public Component stray$status() {
		return DOWNLOADING_TERRAIN_TEXT;
	}

	@Override
	public float stray$progress() {
		return loadTracker.hasProgress() ? smoothedProgress : -1f;
	}

	@WrapMethod(method = "extractBackground")
	private void stray$background(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta, Operation<Void> original) {
		if (LoadingLook.applies((Screen) (Object) this)) {
			LoadingLook.background(graphics, (Screen) (Object) this);
		} else {
			original.call(graphics, mouseX, mouseY, delta);
		}
	}

	@WrapOperation(
		method = "extractRenderState",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/screens/LevelLoadingScreen;extractChunksForRendering(Lnet/minecraft/client/gui/GuiGraphicsExtractor;IIIILnet/minecraft/server/level/progress/ChunkLoadStatusView;)V")
	)
	private void stray$chunks(GuiGraphicsExtractor graphics, int x, int y, int size, int gap, ChunkLoadStatusView view, Operation<Void> original) {
		if (!LoadingLook.applies((Screen) (Object) this)) {
			original.call(graphics, x, y, size, gap, view);
		}
	}

	@WrapOperation(
		method = "extractRenderState",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;centeredText(Lnet/minecraft/client/gui/Font;Lnet/minecraft/network/chat/Component;III)V")
	)
	private void stray$text(GuiGraphicsExtractor graphics, Font font, Component text, int x, int y, int color, Operation<Void> original) {
		if (!LoadingLook.applies((Screen) (Object) this)) {
			original.call(graphics, font, text, x, y, color);
		}
	}

	@WrapOperation(
		method = "extractRenderState",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/screens/LevelLoadingScreen;drawProgressBar(Lnet/minecraft/client/gui/GuiGraphicsExtractor;IIIIF)V")
	)
	private void stray$bar(LevelLoadingScreen self, GuiGraphicsExtractor graphics, int x, int y, int w, int h, float progress, Operation<Void> original) {
		if (!LoadingLook.applies((Screen) (Object) this)) {
			original.call(self, graphics, x, y, w, h, progress);
		}
	}
}
