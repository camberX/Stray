package dev.stray.client.mixin;

import dev.stray.client.visual.combat.HitFlashHolder;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(LivingEntityRenderState.class)
public abstract class HitFlashStateMixin implements HitFlashHolder {

	@Unique
	private float stray$hitFlash;

	@Override
	public float stray$hitFlash() {
		return stray$hitFlash;
	}

	@Override
	public void stray$setHitFlash(float flash) {
		stray$hitFlash = flash;
	}
}
