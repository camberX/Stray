package dev.stray.client.mixin;

import dev.stray.client.input.MouseButtons;
import dev.stray.client.farming.AutoDna;
import dev.stray.client.farming.GardenPlots;
import dev.stray.client.item.StoragePreview;
import dev.stray.client.ui.ChestFillers;
import dev.stray.client.ui.ContainerChrome;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AbstractContainerScreen.class)
public class AbstractContainerScreenMixin {
	@Shadow
	protected Slot hoveredSlot;

	@Inject(method = "extractRenderState", at = @At("HEAD"), cancellable = true)
	private void stray$hideLoadoutSwap(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick, CallbackInfo ci) {
		if (dev.stray.client.EditionGate.hideDefaultChest((AbstractContainerScreen<?>) (Object) this)) {
			ci.cancel();
			return;
		}
		AbstractContainerScreen<?> screen = (AbstractContainerScreen<?>) (Object) this;
		if (!dev.stray.Edition.LEGIT) {
			// Auto Harp: click notes on time, checked every frame.
			dev.stray.client.menu.AutoHarp.frame();
		}
		if (dev.stray.client.menu.StorageOverlay.handles(screen)) {
			dev.stray.client.menu.StorageOverlay.render(screen, graphics, mouseX, mouseY);
			dev.stray.client.menu.ContainerValue.extract(screen, graphics, mouseX, mouseY);
			ci.cancel();
			return;
		}
		if (dev.stray.client.dungeon.LeapMenu.isLeapMenu(screen)) {
			dev.stray.client.dungeon.LeapMenu.updateLeapMenu();
			dev.stray.client.dungeon.LeapMenuView.render(graphics, screen.width, screen.height);
			ci.cancel();
			return;
		}
		if (!dev.stray.Edition.LEGIT && dev.stray.client.dungeon.terminal.TerminalSession.handles(screen)) {
			dev.stray.client.dungeon.terminal.TerminalSession.render(graphics, screen.width, screen.height, mouseX, mouseY);
			ci.cancel();
		}
	}

	@Inject(method = "mouseReleased", at = @At("HEAD"), cancellable = true)
	private void stray$terminalRelease(MouseButtonEvent event, CallbackInfoReturnable<Boolean> cir) {
		if (dev.stray.client.menu.ContainerValue.mouseReleased() | dev.stray.client.menu.AuctionTotal.mouseReleased()
			| dev.stray.client.menu.TalismanGuide.mouseReleased() | dev.stray.client.menu.DungeonStatsPanel.mouseReleased()
			| dev.stray.client.mining.HotmPlan.mouseReleased()) {
			cir.setReturnValue(true);
			return;
		}
		if (dev.stray.client.mining.HotmPresets.mouseReleased((AbstractContainerScreen<?>) (Object) this)) {
			cir.setReturnValue(true);
			return;
		}
		if (dev.stray.client.menu.StorageOverlay.handles((AbstractContainerScreen<?>) (Object) this)) {
			cir.setReturnValue(true);
			return;
		}
		if (!dev.stray.Edition.LEGIT && dev.stray.client.dungeon.terminal.TerminalSession.handles((AbstractContainerScreen<?>) (Object) this)) {
			dev.stray.client.dungeon.terminal.TerminalSession.mouseReleased();
			cir.setReturnValue(true);
		}
	}

	@Inject(method = "mouseDragged", at = @At("HEAD"), cancellable = true)
	private void stray$terminalDrag(MouseButtonEvent event, double dx, double dy, CallbackInfoReturnable<Boolean> cir) {
		if (dev.stray.client.mining.HotmPresets.mouseDragged((AbstractContainerScreen<?>) (Object) this, event)) {
			cir.setReturnValue(true);
			return;
		}
		if (dev.stray.client.menu.StorageOverlay.handles((AbstractContainerScreen<?>) (Object) this)) {
			cir.setReturnValue(true);
			return;
		}
		if (!dev.stray.Edition.LEGIT && dev.stray.client.dungeon.terminal.TerminalSession.handles((AbstractContainerScreen<?>) (Object) this)) {
			if (dev.stray.client.input.MouseButtons.left(event)) {
				dev.stray.client.dungeon.terminal.TerminalSession.mouseDragged(event.x(), event.y());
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
		if ((!dev.stray.Edition.LEGIT && AutoDna.shouldBlock(slotId)) || dev.stray.client.slayer.SlayerFx.blockClick((AbstractContainerScreen<?>) (Object) this, slot)
			|| dev.stray.client.menu.ExperimentSolver.onClick((AbstractContainerScreen<?>) (Object) this, slot)) {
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
		if (dev.stray.client.mining.HotmPresets.keyPressed((AbstractContainerScreen<?>) (Object) this, event)) {
			cir.setReturnValue(true);
			return;
		}
		if (dev.stray.client.menu.StorageOverlay.handles((AbstractContainerScreen<?>) (Object) this)
			&& dev.stray.client.menu.StorageOverlay.keyPressed((AbstractContainerScreen<?>) (Object) this, event)) {
			cir.setReturnValue(true);
			return;
		}
		if (!dev.stray.Edition.LEGIT && dev.stray.client.dungeon.terminal.TerminalSession.handles((AbstractContainerScreen<?>) (Object) this)
			&& dev.stray.client.dungeon.terminal.TerminalSession.keyPressed(event)) {
			cir.setReturnValue(true);
			return;
		}
		if (dev.stray.client.dungeon.LeapMenu.isLeapMenu((AbstractContainerScreen<?>) (Object) this)
			&& dev.stray.client.dungeon.LeapMenu.keyPressed(event.key())) {
			cir.setReturnValue(true);
			return;
		}
		if (dev.stray.client.value.LowestBinLore.openSales((AbstractContainerScreen<?>) (Object) this, com.mojang.blaze3d.platform.InputConstants.getKey(event))) {
			cir.setReturnValue(true);
		}
	}

	@Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true)
	private void stray$menuClick(MouseButtonEvent event, boolean doubled, CallbackInfoReturnable<Boolean> cir) {
		if (!dev.stray.client.input.MouseButtons.left(event) && !dev.stray.client.input.MouseButtons.right(event)
			&& dev.stray.client.value.LowestBinLore.openSales((AbstractContainerScreen<?>) (Object) this,
				com.mojang.blaze3d.platform.InputConstants.Type.MOUSE.getOrCreate(event.button()))) {
			cir.setReturnValue(true);
			return;
		}
		if (dev.stray.client.menu.ContainerValue.mouseClicked((AbstractContainerScreen<?>) (Object) this, event.x(), event.y())
			|| dev.stray.client.menu.AuctionTotal.mouseClicked((AbstractContainerScreen<?>) (Object) this, event.x(), event.y())
			|| dev.stray.client.menu.TalismanGuide.mouseClicked((AbstractContainerScreen<?>) (Object) this, event)
			|| dev.stray.client.menu.DungeonStatsPanel.mouseClicked((AbstractContainerScreen<?>) (Object) this, event)
			|| dev.stray.client.mining.HotmPlan.mouseClicked((AbstractContainerScreen<?>) (Object) this, event)) {
			cir.setReturnValue(true);
			return;
		}
		if (dev.stray.client.mining.HotmPresets.mouseClicked((AbstractContainerScreen<?>) (Object) this, event)) {
			cir.setReturnValue(true);
			return;
		}
		if (dev.stray.client.menu.StorageOverlay.handles((AbstractContainerScreen<?>) (Object) this)) {
			// Normally the mouse handler takes the click first; reaching this means it didn't.
			dev.stray.client.menu.StorageOverlay.debug("press reached the screen instead of the mouse handler");
			cir.setReturnValue(dev.stray.client.menu.StorageOverlay.mouseClicked((AbstractContainerScreen<?>) (Object) this, event, doubled));
			return;
		}
		if (!dev.stray.Edition.LEGIT && dev.stray.client.dungeon.terminal.TerminalSession.handles((AbstractContainerScreen<?>) (Object) this)) {
			dev.stray.client.dungeon.terminal.TerminalSession.mouseClicked(event.x(), event.y());
			cir.setReturnValue(true);
			return;
		}
		if (dev.stray.client.dungeon.LeapMenu.isLeapMenu((AbstractContainerScreen<?>) (Object) this)
			&& dev.stray.client.dungeon.LeapMenu.mouseClicked(event.button())) {
			cir.setReturnValue(true);
			return;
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
		dev.stray.client.menu.ExperimentSolver.drawSlot((AbstractContainerScreen<?>) (Object) this, graphics, slot);
		dev.stray.client.mining.Commissions.drawSlot((AbstractContainerScreen<?>) (Object) this, graphics, slot);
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
		if (!ContainerChrome.applies(screen)) {
			return;
		}
		ContainerChrome.hover(graphics, hoveredSlot);
		ci.cancel();
	}

	@Inject(method = "extractTooltip", at = @At("HEAD"), cancellable = true)
	private void stray$containerOverlay(GuiGraphicsExtractor graphics, int mouseX, int mouseY, CallbackInfo ci) {
		AbstractContainerScreen<?> screen = (AbstractContainerScreen<?>) (Object) this;
		GardenPlots.extract(screen, graphics, mouseX, mouseY);
		dev.stray.client.mining.HotmPresets.extract(screen, graphics, mouseX, mouseY);
		dev.stray.client.mining.HotmPlan.extract(screen, graphics, mouseX, mouseY);
		dev.stray.client.menu.ContainerValue.extract(screen, graphics, mouseX, mouseY);
		dev.stray.client.menu.AuctionTotal.extract(screen, graphics);
		dev.stray.client.item.ForgeOwned.extract(screen, graphics);
		dev.stray.client.menu.TalismanGuide.extract(screen, graphics, mouseX, mouseY);
		dev.stray.client.menu.DungeonStatsPanel.extract(screen, graphics, mouseX, mouseY);
		net.minecraft.world.item.ItemStack card = dev.stray.client.menu.ExperimentSolver.remembered(screen, hoveredSlot);
		if (card != null && screen.getMenu().getCarried().isEmpty()) {
			graphics.setTooltipForNextFrame(net.minecraft.client.Minecraft.getInstance().font, card, mouseX, mouseY);
			ci.cancel();
			return;
		}
		if (ChestFillers.hide(hoveredSlot) || StoragePreview.hideTooltip(screen, hoveredSlot)) {
			ci.cancel();
		}
	}

	@Inject(method = "mouseScrolled", at = @At("HEAD"), cancellable = true)
	private void stray$storageScroll(double x, double y, double scrollX, double scrollY, CallbackInfoReturnable<Boolean> cir) {
		if (dev.stray.client.menu.ContainerValue.mouseScrolled((AbstractContainerScreen<?>) (Object) this, x, y, scrollY)
			|| dev.stray.client.menu.TalismanGuide.mouseScrolled((AbstractContainerScreen<?>) (Object) this, x, y, scrollY)
			|| dev.stray.client.menu.DungeonStatsPanel.mouseScrolled((AbstractContainerScreen<?>) (Object) this, x, y, scrollY)) {
			cir.setReturnValue(true);
			return;
		}
		if (dev.stray.client.menu.StorageOverlay.handles((AbstractContainerScreen<?>) (Object) this)) {
			cir.setReturnValue(dev.stray.client.menu.StorageOverlay.mouseScrolled(scrollY));
		}
	}
}
