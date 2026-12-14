package dev.stray.client.mining;

import dev.stray.client.config.StrayConfig;
import dev.stray.client.mixin.MultiPlayerGameModeAccessor;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.gizmos.TextGizmo;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Break progress: the block you're mining shows how far it's broken, in percent. Uses the
 * client's own progress (vanilla breaking) or, on SkyBlock where the server runs mining, the
 * crack stage the server sends for that block (in 10% steps), whichever is further.
 */
public final class BreakProgress {
	private static BlockPos serverPos;
	private static int serverStage = -1;
	private static long serverAt;

	private BreakProgress() {
	}

	public static void init() {
		LevelRenderEvents.BEFORE_GIZMOS.register(context -> draw());
	}

	/** ClientboundBlockDestructionPacket: stage 0..9, anything else clears it. */
	public static void onDestruction(BlockPos pos, int stage) {
		Minecraft client = Minecraft.getInstance();
		if (!(client.hitResult instanceof BlockHitResult hit) || !hit.getBlockPos().equals(pos)) {
			return;
		}
		serverPos = pos.immutable();
		serverStage = stage >= 0 && stage <= 9 ? stage : -1;
		serverAt = System.currentTimeMillis();
	}

	private static float progress(Minecraft client, BlockPos pos) {
		float own = 0f;
		if (client.gameMode != null && client.gameMode.isDestroying()
			&& client.gameMode instanceof MultiPlayerGameModeAccessor access && pos.equals(access.stray$destroyBlockPos())) {
			own = access.stray$destroyProgress();
		}
		float server = 0f;
		if (serverStage >= 0 && pos.equals(serverPos) && System.currentTimeMillis() - serverAt < 1500) {
			server = (serverStage + 1) / 10f;
		}
		return Math.min(1f, Math.max(own, server));
	}

	private static void draw() {
		Minecraft client = Minecraft.getInstance();
		if (!StrayConfig.get().breakProgress || client.player == null || client.gui.hud.isHidden()) {
			return;
		}
		if (client.hitResult == null || client.hitResult.getType() != HitResult.Type.BLOCK || !(client.hitResult instanceof BlockHitResult hit)) {
			return;
		}
		BlockPos pos = hit.getBlockPos();
		float progress = progress(client, pos);
		if (progress <= 0f) {
			return;
		}
		int percent = Math.round(progress * 100f);
		int color = progress < 0.5f ? 0xFFFFFF55 : progress < 0.9f ? 0xFFFFAA00 : 0xFF55FF55;
		// Just off the face you're looking at, so the number sits on the block.
		Vec3 at = Vec3.atCenterOf(pos).add(hit.getDirection().getUnitVec3().scale(0.52));
		Gizmos.billboardText(percent + "%", at, TextGizmo.Style.forColorAndCentered(color).withScale(0.55f)).setAlwaysOnTop();
	}
}
