package dev.stray.client.mixin;

import dev.stray.client.movement.AotvSim;
import dev.stray.client.render.MobGlowRenderer;
import dev.stray.client.farming.EmptyVacuum;
import dev.stray.client.ui.LoadoutSwap;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Minecraft.class)
public class MinecraftMixin {
	/**
	 * Same place vanilla left-click is handled, before this tick's movement
	 * packet is sent.
	 */
	@Inject(method = "handleKeybinds", at = @At("HEAD"))
	private void stray$preKeybinds(CallbackInfo ci) {
		if (!dev.stray.Edition.LEGIT) {
			dev.stray.client.dungeon.AlignTriggerbot.beforeKeybinds((Minecraft) (Object) this);
			dev.stray.client.kuudra.BuildTriggerbot.beforeKeybinds((Minecraft) (Object) this);
			dev.stray.client.kuudra.SupplyTriggerbot.beforeKeybinds((Minecraft) (Object) this);
			dev.stray.client.kuudra.AutoRend.beforeKeybinds((Minecraft) (Object) this);
			dev.stray.client.dungeon.EtherwarpAim.beforeKeybinds((Minecraft) (Object) this);
			dev.stray.client.dungeon.autoleap.AutoLeap.beforeKeybinds((Minecraft) (Object) this);
			dev.stray.client.dungeon.autoleap.LeapRunner.beforeKeybinds((Minecraft) (Object) this);
			dev.stray.client.dungeon.autoleap.AutoRag.beforeKeybinds((Minecraft) (Object) this);
			dev.stray.client.dungeon.autoleap.AutoCrit.beforeKeybinds((Minecraft) (Object) this);
			dev.stray.client.dungeon.AutoI4.beforeKeybinds((Minecraft) (Object) this);
			dev.stray.client.debug.MenuSwapTest.beforeKeybinds((Minecraft) (Object) this);
		}
		Minecraft client = (Minecraft) (Object) this;
		dev.stray.client.movement.Freecam.preKeybinds(client);
		dev.stray.client.dungeon.UltimateBlock.beforeKeybinds(client);
		if (!dev.stray.Edition.LEGIT) {
			LoadoutSwap.preKeybinds(client);
			EmptyVacuum.preKeybinds(client);
			dev.stray.client.item.AutoHotbar.preKeybinds(client);
		}
	}

	/**
	 * The same moment of the tick as {@link #stray$preKeybinds}, but also with a screen open
	 * (vanilla only handles keys without one): Auto Leap's head click in a shown leap menu.
	 */
	@Inject(method = "tick", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/Gui;tick()V", shift = At.Shift.AFTER))
	private void stray$screenTickStart(CallbackInfo ci) {
		if (!dev.stray.Edition.LEGIT) {
			dev.stray.client.dungeon.autoleap.LeapRunner.screenStep((Minecraft) (Object) this);
			dev.stray.client.item.AutoLoadout.step((Minecraft) (Object) this);
			dev.stray.client.item.AutoPet.step((Minecraft) (Object) this);
			dev.stray.client.dungeon.autoleap.AutoRag.screenStep((Minecraft) (Object) this);
			dev.stray.client.dungeon.AutoI4.screenStep((Minecraft) (Object) this);
		}
	}

	/** In freecam the (unmoved) player's crosshair target is meaningless: no block outline for it. */
	@Inject(method = "pick", at = @At("RETURN"))
	private void stray$ghostPickEnd(float partialTicks, CallbackInfo ci) {
		if (dev.stray.client.movement.Freecam.active()) {
			Minecraft client = (Minecraft) (Object) this;
			client.hitResult = null;
			client.crosshairPickEntity = null;
		}
	}

	@Inject(method = "startUseItem", at = @At("HEAD"), cancellable = true)
	private void stray$aotvSim(CallbackInfo ci) {
		if (!dev.stray.Edition.LEGIT) {
			dev.stray.client.dungeon.AutoI4.onUse((Minecraft) (Object) this);
			dev.stray.client.kuudra.AutoRend.onUse((Minecraft) (Object) this);
		}
		if (AotvSim.use((Minecraft) (Object) this)) {
			ci.cancel();
		}
	}

	/** Middle-click (pick block) toggles a Stray block mark when that feature is on. */
	@Inject(method = "pickBlockOrEntity", at = @At("HEAD"), cancellable = true)
	private void stray$blockMark(CallbackInfo ci) {
		if (!dev.stray.Edition.LEGIT) {
			if (dev.stray.client.dungeon.EtherwarpAim.onPick((Minecraft) (Object) this)) {
				ci.cancel();
				return;
			}
		}
	}

	/**
	 * Push ESP targets into the outline buffer (including holograms). Entities
	 * that already have vanilla GLOWING keep Minecraft's own outline.
	 */
	@Inject(method = "shouldEntityAppearGlowing", at = @At("HEAD"), cancellable = true)
	private void stray$espGlow(Entity entity, CallbackInfoReturnable<Boolean> cir) {
		if (dev.stray.client.config.StrayConfig.get().hideVanillaGlow) {
			// Vanilla glow off: an entity glows only when Stray's own glow wants it to.
			cir.setReturnValue(MobGlowRenderer.glowEnabled() && MobGlowRenderer.shouldForceGlow(entity));
			return;
		}
		if (!MobGlowRenderer.glowEnabled() || MobGlowRenderer.hasVanillaGlow(entity)) {
			return;
		}
		if (MobGlowRenderer.shouldForceGlow(entity)) {
			cir.setReturnValue(true);
		}
	}
}
