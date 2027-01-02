package dev.stray.client.mixin;

import dev.stray.Edition;
import dev.stray.client.EditionGate;
import dev.stray.client.dungeon.LeapMenu;
import dev.stray.client.dungeon.LeapMenuView;
import dev.stray.client.dungeon.terminal.TerminalSession;
import dev.stray.client.menu.StorageOverlay;
import dev.stray.client.render.TitleBackdrop;
import dev.stray.client.ui.ContainerChrome;
import dev.stray.client.ui.LoadingLook;
import dev.stray.client.ui.MenuChrome;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.GenericMessageScreen;
import net.minecraft.client.gui.screens.LevelLoadingScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Screen.class)
public abstract class ScreenMixin {
	@Shadow public int width;
	@Shadow public int height;

	@Inject(method = "extractRenderStateWithTooltipAndSubtitles", at = @At("HEAD"), cancellable = true)
	private void stray$hideDefaultLoadouts(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta, CallbackInfo ci) {
		Screen self = (Screen) (Object) this;
		if (EditionGate.hideDefaultChest(self)) {
			ci.cancel();
			return;
		}
		dev.stray.client.ui.MenuLayouts.arrange((Screen) (Object) this);
		// A terminal we draw ourselves: skip the whole vanilla chest (background, themed
		// chest, slots, title), not just its contents, so nothing shows behind our window.
		// The leap menu: the same, so the themed chest (its panel and empty slots) and the
		// vanilla dim don't show behind the cards. The leap menu draws its own background.
		if (LeapMenu.isLeapMenu(self)) {
			LeapMenu.updateLeapMenu();
			LeapMenuView.render(graphics, self.width, self.height);
			ci.cancel();
			return;
		}
		if (!Edition.LEGIT && TerminalSession.handles(self)) {
			TerminalSession.render(graphics, self.width, self.height, mouseX, mouseY);
			ci.cancel();
		}
	}

	@Inject(
		method = "extractRenderStateWithTooltipAndSubtitles",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/client/gui/screens/Screen;extractBackground(Lnet/minecraft/client/gui/GuiGraphicsExtractor;IIF)V"
		)
	)
	private void stray$hideVanillaContainer(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta, CallbackInfo ci) {
		ContainerChrome.hideVanilla(ContainerChrome.applies((Screen) (Object) this) || stray$storageOverlay());
	}

	@Inject(
		method = "extractRenderStateWithTooltipAndSubtitles",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/client/gui/screens/Screen;extractBackground(Lnet/minecraft/client/gui/GuiGraphicsExtractor;IIF)V",
			shift = At.Shift.AFTER
		)
	)
	private void stray$containerChrome(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta, CallbackInfo ci) {
		ContainerChrome.hideVanilla(false);
		Screen self = (Screen) (Object) this;
		if (ContainerChrome.applies(self) && !stray$storageOverlay()) {
			ContainerChrome.cover(graphics, self);
		}
		dev.stray.client.ui.MenuLayouts.frame(graphics, self, mouseX, mouseY);
		dev.stray.client.ui.MenuLayouts.drawing(true);
	}

	@Inject(method = "extractRenderStateWithTooltipAndSubtitles", at = @At("RETURN"))
	private void stray$menuDrawn(CallbackInfo ci) {
		dev.stray.client.ui.MenuLayouts.drawing(false);
	}

	/** The storage overlay draws its own windows, so no chest (vanilla or themed) goes behind it. */
	@Unique
	private boolean stray$storageOverlay() {
		return (Object) this instanceof AbstractContainerScreen<?> container
			&& StorageOverlay.handles(container);
	}

	@Inject(method = "extractPanorama", at = @At("HEAD"), cancellable = true)
	private void stray$starfield(GuiGraphicsExtractor graphics, float delta, CallbackInfo ci) {
		Screen self = (Screen) (Object) this;
		if (LoadingLook.applies(self)) {
			LoadingLook.background(graphics, self);
			ci.cancel();
		} else if (MenuChrome.applies(self) && MenuChrome.outOfWorld()) {
			MenuChrome.sky(graphics, width, height);
			ci.cancel();
		}
	}

	@Inject(method = "extractBlurredBackground", at = @At("HEAD"), cancellable = true)
	private void stray$sharpStars(GuiGraphicsExtractor graphics, CallbackInfo ci) {
		// uid? menus have no blur behind them, in the world either.
		if (MenuChrome.applies((Screen) (Object) this)) {
			ci.cancel();
		}
	}

	@Inject(method = "extractMenuBackground(Lnet/minecraft/client/gui/GuiGraphicsExtractor;)V", at = @At("HEAD"), cancellable = true)
	private void stray$headerFooter(GuiGraphicsExtractor graphics, CallbackInfo ci) {
		Screen self = (Screen) (Object) this;
		if (!MenuChrome.applies(self)) {
			return;
		}
		if (LoadingLook.applies(self)) {
			// The game leaves the panorama out while a world is loaded, except on these two.
			if (!MenuChrome.outOfWorld() && !(self instanceof LevelLoadingScreen) && !(self instanceof GenericMessageScreen)) {
				LoadingLook.background(graphics, self);
			}
		} else if (!MenuChrome.outOfWorld()) {
			TitleBackdrop.overWorld(graphics, width, height);
		}
		ci.cancel();
	}

	@Inject(method = "extractMenuBackground(Lnet/minecraft/client/gui/GuiGraphicsExtractor;IIII)V", at = @At("HEAD"), cancellable = true)
	private void stray$noDirt(GuiGraphicsExtractor graphics, int x, int y, int w, int h, CallbackInfo ci) {
		if (MenuChrome.applies((Screen) (Object) this)) {
			ci.cancel();
		}
	}
}
