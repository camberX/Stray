package dev.stray.client.mixin;

import dev.stray.client.ui.MenuChrome;
import dev.stray.client.ui.MenuLayouts;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractScrollArea;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A thin scrollbar in Minecraft's menus. */
@Mixin(AbstractScrollArea.class)
public abstract class MenuScrollbarMixin {
	@Shadow
	protected abstract boolean scrollable();

	@Shadow
	protected abstract int scrollerHeight();

	@Shadow
	protected abstract int scrollBarX();

	@Shadow
	public abstract int scrollBarY();

	@Shadow
	public abstract int scrollbarWidth();

	@Inject(method = "extractScrollbar", at = @At("HEAD"), cancellable = true)
	private void stray$scrollbar(GuiGraphicsExtractor graphics, int mouseX, int mouseY, CallbackInfo ci) {
		if (!MenuLayouts.active()) {
			return;
		}
		MenuChrome.scrollbar(graphics, scrollBarX(), 0, scrollbarWidth(), 0, scrollBarY(), scrollerHeight(), scrollable());
		ci.cancel();
	}
}
