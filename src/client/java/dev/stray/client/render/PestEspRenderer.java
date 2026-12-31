package dev.stray.client.render;

import dev.stray.client.config.StrayConfig;
import dev.stray.client.farming.PestEsp;
import dev.stray.client.ui.MenuFont;
import dev.stray.client.util.Sight;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3fc;

import java.util.List;

public final class PestEspRenderer {
	private PestEspRenderer() {
	}

	public static void init() {
		LevelRenderEvents.BEFORE_GIZMOS.register(context -> emit());
	}

	private static void emit() {
		Minecraft client = Minecraft.getInstance();
		if (!PestEsp.active() || client.player == null) {
			return;
		}
		List<PestEsp.Mark> pests = PestEsp.snapshot();
		if (pests.isEmpty()) {
			return;
		}
		StrayConfig config = StrayConfig.get();
		int rgb = config.pestEspRgb;
		float opacity = StrayConfig.clamp(config.pestEspOpacity, 0.08f, 0.85f);
		int fill = RenderCompat.argb(rgb, opacity);
		int line = RenderCompat.argb(rgb, Math.min(1f, opacity + 0.45f));
		GizmoStyle style = GizmoStyle.strokeAndFill(line, 2.0f, fill);
		boolean through = config.pestEspThroughWalls;
		for (PestEsp.Mark pest : pests) {
			RenderCompat.top(Gizmos.cuboid(pest.box(), style), through);
		}
		if (!PestEsp.holdingVacuum(client.player)) {
			return;
		}
		Vec3 camera = client.gameRenderer.mainCamera().position();
		Vec3 from = camera.add(client.player.getViewVector(1.0f).scale(0.4));
		for (PestEsp.Mark pest : pests) {
			RenderCompat.top(Gizmos.line(from, pest.center(), line, 2.0f), through);
		}
	}

	static void extract(GuiGraphicsExtractor graphics) {
		StrayConfig config = StrayConfig.get();
		if (!config.pestEspNametag || !PestEsp.active()) {
			return;
		}
		Minecraft client = Minecraft.getInstance();
		if (client.player == null || client.level == null || client.font == null || client.gui.hud.isHidden()
			|| !client.gameRenderer.mainCamera().isInitialized()) {
			return;
		}
		Vec3 camera = client.gameRenderer.mainCamera().position();
		Vector3fc forward = client.gameRenderer.mainCamera().forwardVector();
		float userScale = StrayConfig.clampHudScale(config.playerVisuals.nametagScale);
		boolean through = config.pestEspThroughWalls;
		Font font = client.font;
		for (PestEsp.Mark pest : PestEsp.snapshot()) {
			if (pest.name() == null || pest.name().isEmpty()) {
				continue;
			}
			Vec3 at = new Vec3(pest.center().x, pest.box().maxY + 0.35, pest.center().z);
			if (!EntityScreenBoxes.facing(at, camera, forward) || !through && Sight.occluded(client, camera, at)) {
				continue;
			}
			Vec3 ndc = client.gameRenderer.projectPointToScreen(at);
			if (ndc.x < -1.2 || ndc.x > 1.2 || ndc.y < -1.2 || ndc.y > 1.2) {
				continue;
			}
			float x = (float) ((ndc.x * 0.5 + 0.5) * graphics.guiWidth());
			float y = (float) ((-ndc.y * 0.5 + 0.5) * graphics.guiHeight());
			float scale = NametagRenderer.distanceScale(at.distanceTo(camera)) * userScale;
			Component text = MenuFont.hudText(pest.name());
			GuiDraw.text(graphics, font, text, x - (float) font.width(text) * scale * 0.5f, y - font.lineHeight * scale, scale, 0xFFFFFFFF, true);
		}
	}

}
