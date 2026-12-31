package dev.stray.client.mixin;

import dev.stray.client.ui.MenuChrome;
import dev.stray.client.ui.MenuLayouts;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractSelectionList;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.layouts.LayoutElement;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AbstractSelectionList.class)
public abstract class AbstractSelectionListMixin {
	@Inject(method = "extractListSeparators", at = @At("HEAD"), cancellable = true)
	private void stray$separators(GuiGraphicsExtractor graphics, CallbackInfo ci) {
		if (!MenuChrome.enabled()) {
			return;
		}
		AbstractWidget self = (AbstractWidget) (Object) this;
		MenuChrome.listSeparators(graphics, self.getX(), self.getY(), self.getWidth(), self.getBottom());
		ci.cancel();
	}

	@Inject(method = "extractListBackground", at = @At("HEAD"), cancellable = true)
	private void stray$noListDirt(GuiGraphicsExtractor graphics, CallbackInfo ci) {
		if (MenuChrome.enabled()) {
			ci.cancel();
		}
	}

	@Shadow
	protected abstract boolean entriesCanBeSelected();

	@Inject(method = "extractItem", at = @At("HEAD"))
	private void stray$row(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta, @Coerce Object entry, CallbackInfo ci) {
		AbstractSelectionList<?> self = (AbstractSelectionList<?>) (Object) this;
		MenuLayouts.rowText(self, true);
		if (!MenuLayouts.active() || !entriesCanBeSelected()) {
			return;
		}
		LayoutElement row = (LayoutElement) entry;
		boolean over = self.isMouseOver(mouseX, mouseY) && mouseX >= row.getX() && mouseX < row.getX() + row.getWidth()
			&& mouseY >= row.getY() && mouseY < row.getY() + row.getHeight();
		MenuLayouts.row(graphics, self, entry, row.getX(), row.getY(), row.getWidth(), row.getHeight(), self.getSelected() == entry, over);
	}

	@Inject(method = "extractItem", at = @At("RETURN"))
	private void stray$rowEnd(CallbackInfo ci) {
		MenuLayouts.rowText((AbstractSelectionList<?>) (Object) this, false);
	}

	@Inject(method = "extractSelection", at = @At("HEAD"), cancellable = true)
	private void stray$selection(CallbackInfo ci) {
		if (MenuLayouts.active()) {
			ci.cancel();
		}
	}
}
