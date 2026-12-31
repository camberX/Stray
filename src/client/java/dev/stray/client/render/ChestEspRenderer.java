package dev.stray.client.render;

import dev.stray.client.config.StrayConfig;
import dev.stray.client.mining.ChestEsp;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public final class ChestEspRenderer {
	private ChestEspRenderer() {
	}

	public static void init() {
		LevelRenderEvents.BEFORE_GIZMOS.register(context -> emit());
	}

	private static void emit() {
		Minecraft client = Minecraft.getInstance();
		if (!ChestEsp.active() || client.player == null) {
			return;
		}
		StrayConfig config = StrayConfig.get();
		int rgb = config.chestEspRgb;
		float opacity = StrayConfig.clamp(config.chestEspOpacity, 0.08f, 0.85f);
		int fill = RenderCompat.argb(rgb, opacity);
		int line = RenderCompat.argb(rgb, Math.min(1f, opacity + 0.45f));
		boolean through = config.chestEspThroughWalls;
		GizmoStyle chestStyle = GizmoStyle.strokeAndFill(line, 2.2f, fill);
		GizmoStyle critStyle = GizmoStyle.strokeAndFill(line, 1.6f, fill);

		for (ChestEsp.Mark chest : ChestEsp.get().chests()) {
			RenderCompat.top(Gizmos.cuboid(chest.pos, chestStyle), through);
			if (chest.hasBox) {
				drawDot(chest.boxX, chest.boxY, chest.boxZ, critStyle, through);
			}
		}

		for (ChestEsp.Mark crit : ChestEsp.get().crits()) {
			Vec3 at = crit.hasBox ? crit.box() : new Vec3(crit.x, crit.y, crit.z);
			drawDot(at.x, at.y, at.z, critStyle, through);
		}

		if (!config.chestEspTracers) {
			return;
		}
		Vec3 camera = client.gameRenderer.mainCamera().position();
		ChestEsp.Mark nearest = ChestEsp.get().nearestChest(camera);
		if (nearest == null) {
			return;
		}
		Vec3 from = camera.add(client.player.getViewVector(1.0f).scale(0.4));
		RenderCompat.top(Gizmos.line(from, new Vec3(nearest.x, nearest.y, nearest.z), line, 2.0f), through);
	}

	private static void drawDot(double x, double y, double z, GizmoStyle style, boolean through) {
		RenderCompat.top(Gizmos.cuboid(new AABB(x, y, z, x, y, z).inflate(0.11), style), through);
	}
}
