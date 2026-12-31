package dev.stray.client.mixin;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Every block that changed in the world, just after it did: from a packet, or one you broke or placed. */
@Mixin(ClientLevel.class)
public abstract class ClientLevelBlocksMixin {
	@Inject(method = "setBlocksDirty", at = @At("HEAD"))
	private void stray$blockChanged(BlockPos pos, BlockState before, BlockState after, CallbackInfo ci) {
		dev.stray.client.render.MiningWorldRenderer.onBlockChanged(pos);
		dev.stray.client.mining.fx.MiningFx.onBlockChanged(pos, before, after);
	}
}
