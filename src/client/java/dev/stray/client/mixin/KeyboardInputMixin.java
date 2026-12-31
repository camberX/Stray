package dev.stray.client.mixin;

import dev.stray.Edition;
import dev.stray.client.item.AutoHotbar;
import dev.stray.client.movement.EdgeJump;
import dev.stray.client.movement.Freecam;
import net.minecraft.client.player.ClientInput;
import net.minecraft.client.player.KeyboardInput;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(KeyboardInput.class)
public abstract class KeyboardInputMixin extends ClientInput {
	@Inject(method = "tick", at = @At("RETURN"))
	private void stray$replayMove(CallbackInfo ci) {
		if (Freecam.active()) {
			Freecam.applyInput(this);
			return;
		}
		if (!Edition.LEGIT) {
			EdgeJump.applyInput(this);
			AutoHotbar.lockInput(this);
		}
	}
}
