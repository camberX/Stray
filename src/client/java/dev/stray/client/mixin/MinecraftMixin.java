package dev.stray.client.mixin;

import dev.stray.Edition;
import dev.stray.client.config.StrayConfig;
import dev.stray.client.debug.MenuSwapTest;
import dev.stray.client.dungeon.AlignTriggerbot;
import dev.stray.client.dungeon.AutoI4;
import dev.stray.client.dungeon.EtherwarpAim;
import dev.stray.client.dungeon.UltimateBlock;
import dev.stray.client.dungeon.autoleap.AutoCrit;
import dev.stray.client.dungeon.autoleap.AutoLeap;
import dev.stray.client.dungeon.autoleap.AutoRag;
import dev.stray.client.dungeon.autoleap.LeapRunner;
import dev.stray.client.item.AutoHotbar;
import dev.stray.client.item.AutoLoadout;
import dev.stray.client.item.AutoPet;
import dev.stray.client.kuudra.AutoRend;
import dev.stray.client.kuudra.BuildTriggerbot;
import dev.stray.client.kuudra.SupplyTriggerbot;
import dev.stray.client.movement.AotvSim;
import dev.stray.client.movement.Freecam;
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
		Minecraft client = (Minecraft) (Object) this;
		if (!Edition.LEGIT) {
			AlignTriggerbot.beforeKeybinds(client);
			BuildTriggerbot.beforeKeybinds(client);
			SupplyTriggerbot.beforeKeybinds(client);
			AutoRend.beforeKeybinds(client);
			EtherwarpAim.beforeKeybinds(client);
			AutoLeap.beforeKeybinds(client);
			LeapRunner.beforeKeybinds(client);
			AutoRag.beforeKeybinds(client);
			AutoCrit.beforeKeybinds(client);
			AutoI4.beforeKeybinds(client);
			MenuSwapTest.beforeKeybinds(client);
		}
		Freecam.preKeybinds(client);
		UltimateBlock.beforeKeybinds(client);
		if (!Edition.LEGIT) {
			LoadoutSwap.preKeybinds(client);
			EmptyVacuum.preKeybinds(client);
			AutoHotbar.preKeybinds(client);
		}
	}

	/**
	 * The same moment of the tick as {@link #stray$preKeybinds}, but also with a screen open
	 * (vanilla only handles keys without one): Auto Leap's head click in a shown leap menu.
	 */
	@Inject(method = "tick", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/Gui;tick()V", shift = At.Shift.AFTER))
	private void stray$screenTickStart(CallbackInfo ci) {
		Minecraft client = (Minecraft) (Object) this;
		if (!Edition.LEGIT) {
			LeapRunner.screenStep(client);
			AutoLoadout.step(client);
			AutoPet.step(client);
			AutoRag.screenStep(client);
			AutoI4.screenStep(client);
		}
	}

	/** In freecam the (unmoved) player's crosshair target is meaningless: no block outline for it. */
	@Inject(method = "pick", at = @At("RETURN"))
	private void stray$ghostPickEnd(float partialTicks, CallbackInfo ci) {
		if (Freecam.active()) {
			Minecraft client = (Minecraft) (Object) this;
			client.hitResult = null;
			client.crosshairPickEntity = null;
		}
	}

	@Inject(method = "startUseItem", at = @At("HEAD"), cancellable = true)
	private void stray$aotvSim(CallbackInfo ci) {
		if (!Edition.LEGIT) {
			AutoI4.onUse((Minecraft) (Object) this);
			AutoRend.onUse((Minecraft) (Object) this);
		}
		if (AotvSim.use((Minecraft) (Object) this)) {
			ci.cancel();
		}
	}

	/** Middle-click (pick block) toggles a Stray block mark when that feature is on. */
	@Inject(method = "pickBlockOrEntity", at = @At("HEAD"), cancellable = true)
	private void stray$blockMark(CallbackInfo ci) {
		if (!Edition.LEGIT && EtherwarpAim.onPick((Minecraft) (Object) this)) {
			ci.cancel();
		}
	}

	/**
	 * Push ESP targets into the outline buffer (including holograms). Entities
	 * that already have vanilla GLOWING keep Minecraft's own outline.
	 */
	@Inject(method = "shouldEntityAppearGlowing", at = @At("HEAD"), cancellable = true)
	private void stray$espGlow(Entity entity, CallbackInfoReturnable<Boolean> cir) {
		if (StrayConfig.get().hideVanillaGlow) {
			// Vanilla glow off: an entity glows only when Stray's own glow wants it to.
			cir.setReturnValue(MobGlowRenderer.glowEnabled() && MobGlowRenderer.shouldForceGlow(entity));
		} else if (MobGlowRenderer.glowEnabled() && !MobGlowRenderer.hasVanillaGlow(entity) && MobGlowRenderer.shouldForceGlow(entity)) {
			cir.setReturnValue(true);
		}
	}
}
