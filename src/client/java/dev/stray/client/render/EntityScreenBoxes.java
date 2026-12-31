package dev.stray.client.render;

import dev.stray.client.util.Sight;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3fc;

/**
 * Shared screen-space AABB used by the health bar and 2D box ESP so both
 * scale to the same on-screen height.
 */
final class EntityScreenBoxes {
	private EntityScreenBoxes() {
	}

	/** A mob's box on screen; null when it is behind you, too small, or hidden and {@code throughWalls} is off. */
	static Box visible(Minecraft client, LivingEntity living, boolean throughWalls, Vec3 camPos, Vector3fc forward, float partial, float guiW, float guiH) {
		Vec3 feet = living.getPosition(partial);
		Vec3 mid = feet.add(0.0, living.getBbHeight() * 0.5, 0.0);
		if (!facing(mid, camPos, forward) || !throughWalls && Sight.occluded(client, camPos, mid)) {
			return null;
		}
		Box box = project(client, boxBounds(living, feet), guiW, guiH);
		return box == null || box.h() < 4f ? null : box;
	}

	static Box project(Minecraft client, AABB box, float guiW, float guiH) {
		float minX = Float.POSITIVE_INFINITY;
		float minY = Float.POSITIVE_INFINITY;
		float maxX = Float.NEGATIVE_INFINITY;
		float maxY = Float.NEGATIVE_INFINITY;
		int hits = 0;
		for (int i = 0; i < 8; i++) {
			double x = (i & 1) == 0 ? box.minX : box.maxX;
			double y = (i & 2) == 0 ? box.minY : box.maxY;
			double z = (i & 4) == 0 ? box.minZ : box.maxZ;
			Vec3 ndc = client.gameRenderer.projectPointToScreen(new Vec3(x, y, z));
			if (ndc.x < -2.0 || ndc.x > 2.0 || ndc.y < -2.0 || ndc.y > 2.0) {
				continue;
			}
			float sx = (float) ((ndc.x * 0.5 + 0.5) * guiW);
			float sy = (float) ((-ndc.y * 0.5 + 0.5) * guiH);
			minX = Math.min(minX, sx);
			maxX = Math.max(maxX, sx);
			minY = Math.min(minY, sy);
			maxY = Math.max(maxY, sy);
			hits++;
		}
		if (hits < 2 || maxX <= minX || maxY <= minY) {
			return null;
		}
		return new Box(minX, minY, maxX - minX, maxY - minY);
	}

	/** Collision AABB grown so a 2D box sits around the model, not inside it. */
	static AABB boxBounds(LivingEntity living, Vec3 feet) {
		double hw = living.getBbWidth() * 0.5 * 1.28;
		double h = living.getBbHeight();
		double extra = Math.max(0.0, h * (1.12 - 1.0));
		return new AABB(
			feet.x - hw,
			feet.y - extra * 0.30,
			feet.z - hw,
			feet.x + hw,
			feet.y + h + extra * 0.70,
			feet.z + hw
		);
	}

	static boolean facing(Vec3 mid, Vec3 camPos, Vector3fc forward) {
		Vec3 rel = mid.subtract(camPos);
		return rel.x * forward.x() + rel.y * forward.y() + rel.z * forward.z() > 0.12;
	}

	record Box(float x, float y, float w, float h) {
	}
}
