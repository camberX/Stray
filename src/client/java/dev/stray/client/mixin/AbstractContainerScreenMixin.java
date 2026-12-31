package dev.stray.client.mixin;

import dev.stray.Edition;
import dev.stray.client.EditionGate;
import dev.stray.client.dungeon.LeapMenu;
import dev.stray.client.dungeon.LeapMenuView;
import dev.stray.client.dungeon.terminal.TerminalSession;
import dev.stray.client.input.MouseButtons;
import dev.stray.client.farming.AutoDna;
import dev.stray.client.farming.GardenPlots;
import dev.stray.client.item.ForgeOwned;
import dev.stray.client.item.StoragePreview;
import dev.stray.client.menu.AuctionTotal;
import dev.stray.client.menu.AutoHarp;
import dev.stray.client.menu.ContainerValue;
import dev.stray.client.menu.DungeonStatsPanel;
import dev.stray.client.menu.ExperimentSolver;
import dev.stray.client.menu.StorageOverlay;
import dev.stray.client.menu.TalismanGuide;
import dev.stray.client.mining.Commissions;
import dev.stray.client.mining.HotmPlan;
import dev.stray.client.mining.HotmPresets;
import dev.stray.client.slayer.SlayerFx;
import dev.stray.client.ui.ChestFillers;
import dev.stray.client.ui.ContainerChrome;
import dev.stray.client.value.LowestBinLore;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import com.mojang.blaze3d.platform.InputConstants;

@Mixin(AbstractContainerScreen.class)
public class AbstractContainerScreenMixin {
	@Shadow
	protected Slot hoveredSlot;

	@Inject(method = "extractRenderState", at = @At("HEAD"), cancellable = true)
	private void stray$hideLoadoutSwap(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick, CallbackInfo ci) {
		AbstractContainerScreen<?> screen = (AbstractContainerScreen<?>) (Object) this;
		if (EditionGate.hideDefaultChest(screen)) {
			ci.cancel();
			return;
		}
		if (!Edition.LEGIT) {
			// Auto Harp: click notes on time, checked every frame.
			AutoHarp.frame();
		}
		if (StorageOverlay.handles(screen)) {
			StorageOverlay.render(screen, graphics, mouseX, mouseY);
			ContainerValue.extract(screen, graphics, mouseX, mouseY);
			ci.cancel();
			return;
		}
		if (LeapMenu.isLeapMenu(screen)) {
			LeapMenu.updateLeapMenu();
			LeapMenuView.render(graphics, screen.width, screen.height);
			ci.cancel();
			return;
		}
		if (!Edition.LEGIT && TerminalSession.handles(screen)) {
			TerminalSession.render(graphics, screen.width, screen.height, mouseX, mouseY);
			ci.cancel();
		}
	}

	@Inject(method = "mouseReleased", at = @At("HEAD"), cancellable = true)
	private void stray$terminalRelease(MouseButtonEvent event, CallbackInfoReturnable<Boolean> cir) {
		AbstractContainerScreen<?> screen = (AbstractContainerScreen<?>) (Object) this;
		if (ContainerValue.mouseReleased() | AuctionTotal.mouseReleased() | TalismanGuide.mouseReleased()
			| DungeonStatsPanel.mouseReleased() | HotmPlan.mouseReleased()
			|| HotmPresets.mouseReleased(screen) || StorageOverlay.handles(screen)) {
			cir.setReturnValue(true);
			return;
		}
		if (!Edition.LEGIT && TerminalSession.handles(screen)) {
			TerminalSession.mouseReleased();
			cir.setReturnValue(true);
		}
	}

	@Inject(method = "mouseDragged", at = @At("HEAD"), cancellable = true)
	private void stray$terminalDrag(MouseButtonEvent event, double dx, double dy, CallbackInfoReturnable<Boolean> cir) {
		AbstractContainerScreen<?> screen = (AbstractContainerScreen<?>) (Object) this;
		if (HotmPresets.mouseDragged(screen, event) || StorageOverlay.handles(screen)) {
			cir.setReturnValue(true);
			return;
		}
		if (!Edition.LEGIT && TerminalSession.handles(screen)) {
			if (MouseButtons.left(event)) {
				TerminalSession.mouseDragged(event.x(), event.y());
			}
			cir.setReturnValue(true);
		}
	}

	@Inject(
		method = "slotClicked(Lnet/minecraft/world/inventory/Slot;IILnet/minecraft/world/inventory/ContainerInput;)V",
		at = @At("HEAD"),
		cancellable = true
	)
	private void stray$blockDnaClose(Slot slot, int slotId, int button, ContainerInput type, CallbackInfo ci) {
		AbstractContainerScreen<?> screen = (AbstractContainerScreen<?>) (Object) this;
		if ((!Edition.LEGIT && AutoDna.shouldBlock(slotId)) || SlayerFx.blockClick(screen, slot) || ExperimentSolver.onClick(screen, slot)) {
			ci.cancel();
		}
	}

	/** Themed GUIs hide Hypixel's black filler panes; they can't be clicked either (any button, number keys, drop). */
	@Inject(
		method = "slotClicked(Lnet/minecraft/world/inventory/Slot;IILnet/minecraft/world/inventory/ContainerInput;)V",
		at = @At("HEAD"),
		cancellable = true
	)
	private void stray$noFillerClick(Slot slot, int slotId, int button, ContainerInput type, CallbackInfo ci) {
		if (ContainerChrome.applies((AbstractContainerScreen<?>) (Object) this) && ChestFillers.hide(slot)) {
			ci.cancel();
		}
	}

	@Inject(method = "keyPressed", at = @At("HEAD"), cancellable = true)
	private void stray$bookCombineEnter(KeyEvent event, CallbackInfoReturnable<Boolean> cir) {
		AbstractContainerScreen<?> screen = (AbstractContainerScreen<?>) (Object) this;
		if (HotmPresets.keyPressed(screen, event)
			|| StorageOverlay.handles(screen) && StorageOverlay.keyPressed(screen, event)
			|| !Edition.LEGIT && TerminalSession.handles(screen) && TerminalSession.keyPressed(event)
			|| LeapMenu.isLeapMenu(screen) && LeapMenu.keyPressed(event.key())
			|| LowestBinLore.openSales(screen, InputConstants.getKey(event))) {
			cir.setReturnValue(true);
		}
	}

	@Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true)
	private void stray$menuClick(MouseButtonEvent event, boolean doubled, CallbackInfoReturnable<Boolean> cir) {
		AbstractContainerScreen<?> screen = (AbstractContainerScreen<?>) (Object) this;
		if (!MouseButtons.left(event) && !MouseButtons.right(event) && LowestBinLore.openSales(screen, InputConstants.Type.MOUSE.getOrCreate(event.button()))
			|| ContainerValue.mouseClicked(screen, event.x(), event.y())
			|| AuctionTotal.mouseClicked(screen, event.x(), event.y())
			|| TalismanGuide.mouseClicked(screen, event)
			|| DungeonStatsPanel.mouseClicked(screen, event)
			|| HotmPlan.mouseClicked(screen, event)
			|| HotmPresets.mouseClicked(screen, event)) {
			cir.setReturnValue(true);
			return;
		}
		if (StorageOverlay.handles(screen)) {
			// Normally the mouse handler takes the click first; reaching this means it didn't.
			StorageOverlay.debug("press reached the screen instead of the mouse handler");
			cir.setReturnValue(StorageOverlay.mouseClicked(screen, event, doubled));
			return;
		}
		if (!Edition.LEGIT && TerminalSession.handles(screen)) {
			TerminalSession.mouseClicked(event.x(), event.y());
			cir.setReturnValue(true);
			return;
		}
		if (LeapMenu.isLeapMenu(screen) && LeapMenu.mouseClicked(event.button())) {
			cir.setReturnValue(true);
		}
	}

	@Inject(method = "extractSlot", at = @At("HEAD"), cancellable = true)
	private void stray$hideBlackGlass(GuiGraphicsExtractor graphics, Slot slot, int mouseX, int mouseY, CallbackInfo ci) {
		if (ChestFillers.hide(slot)) {
			ci.cancel();
		}
	}

	@Inject(method = "extractSlot", at = @At("TAIL"))
	private void stray$experimentSolver(GuiGraphicsExtractor graphics, Slot slot, int mouseX, int mouseY, CallbackInfo ci) {
		ExperimentSolver.drawSlot((AbstractContainerScreen<?>) (Object) this, graphics, slot);
		Commissions.drawSlot((AbstractContainerScreen<?>) (Object) this, graphics, slot);
	}

	@Inject(method = "extractSlotHighlightBack", at = @At("HEAD"), cancellable = true)
	private void stray$noHoverFill(GuiGraphicsExtractor graphics, CallbackInfo ci) {
		if (ContainerChrome.applies((AbstractContainerScreen<?>) (Object) this) || ChestFillers.hide(hoveredSlot)) {
			ci.cancel();
		}
	}

	@Inject(method = "extractSlotHighlightFront", at = @At("HEAD"), cancellable = true)
	private void stray$hoverOutline(GuiGraphicsExtractor graphics, CallbackInfo ci) {
		AbstractContainerScreen<?> screen = (AbstractContainerScreen<?>) (Object) this;
		if (ContainerChrome.applies(screen)) {
			ContainerChrome.hover(graphics, hoveredSlot);
			ci.cancel();
		}
	}

	@Inject(method = "extractTooltip", at = @At("HEAD"), cancellable = true)
	private void stray$containerOverlay(GuiGraphicsExtractor graphics, int mouseX, int mouseY, CallbackInfo ci) {
		AbstractContainerScreen<?> screen = (AbstractContainerScreen<?>) (Object) this;
		GardenPlots.extract(screen, graphics, mouseX, mouseY);
		HotmPresets.extract(screen, graphics, mouseX, mouseY);
		HotmPlan.extract(screen, graphics, mouseX, mouseY);
		ContainerValue.extract(screen, graphics, mouseX, mouseY);
		AuctionTotal.extract(screen, graphics);
		ForgeOwned.extract(screen, graphics);
		TalismanGuide.extract(screen, graphics, mouseX, mouseY);
		DungeonStatsPanel.extract(screen, graphics, mouseX, mouseY);
		ItemStack card = ExperimentSolver.remembered(screen, hoveredSlot);
		if (card != null && screen.getMenu().getCarried().isEmpty()) {
			graphics.setTooltipForNextFrame(Minecraft.getInstance().font, card, mouseX, mouseY);
			ci.cancel();
			return;
		}
		if (ChestFillers.hide(hoveredSlot) || StoragePreview.hideTooltip(screen, hoveredSlot)) {
			ci.cancel();
		}
	}

	@Inject(method = "mouseScrolled", at = @At("HEAD"), cancellable = true)
	private void stray$storageScroll(double x, double y, double scrollX, double scrollY, CallbackInfoReturnable<Boolean> cir) {
		AbstractContainerScreen<?> screen = (AbstractContainerScreen<?>) (Object) this;
		if (ContainerValue.mouseScrolled(screen, x, y, scrollY) || TalismanGuide.mouseScrolled(screen, x, y, scrollY)
			|| DungeonStatsPanel.mouseScrolled(screen, x, y, scrollY)) {
			cir.setReturnValue(true);
		} else if (StorageOverlay.handles(screen)) {
			cir.setReturnValue(StorageOverlay.mouseScrolled(scrollY));
		}
	}
}
