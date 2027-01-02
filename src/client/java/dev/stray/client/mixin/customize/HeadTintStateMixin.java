package dev.stray.client.mixin.customize;

import dev.stray.client.item.custom.HeadTint;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(LivingEntityRenderState.class)
public class HeadTintStateMixin implements HeadTint {
	@Unique
	private int stray$headTint = -1;

	@Override
	public int stray$headTint() {
		return stray$headTint;
	}

	@Override
	public void stray$headTint(int argb) {
		stray$headTint = argb;
	}
}
