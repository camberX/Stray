package dev.stray.client.visual;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.stray.client.config.StrayConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.world.entity.Avatar;
import net.minecraft.world.phys.Vec3;

/**
 * Player size: makes players wider, taller, deeper or upside down, client side only. The scale
 * follows NoammAddons' custom cosmetic sizes (used with permission): a negative height turns
 * the model over, moved down by twice the height so it stands where it was, and the nametag
 * moves with the height.
 */
public final class PlayerSize {
	/** Whose model is resized, in the order of the settings' dropdown. */
	public static final String[] WHO = {"Only me", "Everyone", "Everyone but me"};
	public static final float MIN = 0.1f;
	public static final float MAX = 3f;

	private PlayerSize() {
	}

	/** Gives the render state its size (or none), before it is drawn. */
	public static void extract(Avatar entity, AvatarRenderState state) {
		if (!(state instanceof PlayerSizeHolder holder)) {
			return;
		}
		float[] size = sizeFor(entity);
		holder.stray$setSize(size);
		if (size != null && state.nameTagAttachment != null) {
			Vec3 at = state.nameTagAttachment;
			state.nameTagAttachment = new Vec3(at.x, at.y * Math.abs(size[1]), at.z);
		}
	}

	/** Scales the model, at the start of the renderer's own scale. */
	public static void scale(AvatarRenderState state, PoseStack pose) {
		if (!(state instanceof PlayerSizeHolder holder)) {
			return;
		}
		float[] size = holder.stray$size();
		if (size == null) {
			return;
		}
		if (size[1] < 0f) {
			pose.translate(0f, size[1] * 2f, 0f);
		}
		pose.scale(size[0], size[1], size[2]);
	}

	private static float[] sizeFor(Avatar entity) {
		StrayConfig config = StrayConfig.get();
		if (config == null || !config.playerSize || entity == null) {
			return null;
		}
		Minecraft client = Minecraft.getInstance();
		boolean self = client.player != null && entity.getUUID().equals(client.player.getUUID());
		int who = Math.floorMod(config.playerSizeWho, WHO.length);
		if ((who == 0 && !self) || (who == 2 && self)) {
			return null;
		}
		float x = clamp(config.playerSizeX);
		float y = clamp(config.playerSizeY) * (config.playerSizeUpsideDown ? -1f : 1f);
		float z = clamp(config.playerSizeZ);
		if (x == 1f && y == 1f && z == 1f) {
			return null;
		}
		return new float[] {x, y, z};
	}

	private static float clamp(float v) {
		return Float.isFinite(v) ? Math.max(MIN, Math.min(MAX, v)) : 1f;
	}
}
