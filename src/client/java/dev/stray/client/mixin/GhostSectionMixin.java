package dev.stray.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.stray.client.editor.GhostBlocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunkSection;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * World editor: a section with placed (purely visual) blocks must not count as "only air", or
 * the renderers skip it and never draw them. The real emptiness stays available for the chunk's
 * own bookkeeping (see GhostChunkEmptyMixin).
 */
@Mixin(LevelChunkSection.class)
public abstract class GhostSectionMixin implements GhostBlocks.GhostSection {
	@Shadow
	private short nonEmptyBlockCount;

	@Unique
	private boolean stray$ghost;

	@Unique
	private Object stray$merged;

	@ModifyReturnValue(method = "hasOnlyAir", at = @At("RETURN"))
	private boolean stray$ghostNotEmpty(boolean original) {
		return original && !stray$ghost;
	}

	@Inject(method = "setBlockState(IIILnet/minecraft/world/level/block/state/BlockState;Z)Lnet/minecraft/world/level/block/state/BlockState;", at = @At("HEAD"))
	private void stray$blockChanged(CallbackInfoReturnable<BlockState> cir) {
		stray$merged = null;
	}

	@Inject(method = "read", at = @At("HEAD"))
	private void stray$blocksReplaced(CallbackInfo ci) {
		stray$merged = null;
	}

	@Override
	public Object stray$merged() {
		return stray$merged;
	}

	@Override
	public void stray$setMerged(Object merged) {
		stray$merged = merged;
	}

	@Override
	public boolean stray$ghost() {
		return stray$ghost;
	}

	@Override
	public void stray$setGhost(boolean ghost) {
		stray$ghost = ghost;
	}

	@Override
	public boolean stray$reallyEmpty() {
		return nonEmptyBlockCount == 0;
	}
}
