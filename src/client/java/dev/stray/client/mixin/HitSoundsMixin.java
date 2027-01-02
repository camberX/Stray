package dev.stray.client.mixin;

import dev.stray.client.mining.fx.MiningFx;
import dev.stray.client.visual.combat.HitSounds;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundEngine;
import net.minecraft.client.sounds.SoundManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Arrow hit sounds and the mining effects: what the game plays for an arrow hit, a gemstone or a chest. Sound output only. */
@Mixin(SoundManager.class)
public class HitSoundsMixin {
	@Inject(method = "play", at = @At("HEAD"), cancellable = true)
	private void stray$hitSound(SoundInstance sound, CallbackInfoReturnable<SoundEngine.PlayResult> cir) {
		if (HitSounds.replace(sound) || MiningFx.replaces(sound)) {
			cir.setReturnValue(SoundEngine.PlayResult.NOT_STARTED);
		}
	}
}
