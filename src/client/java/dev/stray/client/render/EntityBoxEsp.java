package dev.stray.client.render;

import dev.stray.Edition;
import dev.stray.client.config.EntityKind;
import dev.stray.client.config.EntityVisuals;
import dev.stray.client.config.StrayConfig;
import dev.stray.client.ui.Theme;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3fc;

/**
 * Screen-space 2D box ESP. Uses the same AABB projection as the health bar
 * so the box and bar stay the same size on screen.
 */
public final class EntityBoxEsp {
	private EntityBoxEsp() {
	}

	static void extract(GuiGraphicsExtractor graphics, DeltaTracker delta) {
		Minecraft client = Minecraft.getInstance();
		StrayConfig config = StrayConfig.get();
		if (client.player == null || client.level == null || client.gui.hud.isHidden() || !config.anyBox()) {
			return;
		}
		Camera camera = client.gameRenderer.mainCamera();
		if (!camera.isInitialized()) {
			return;
		}
		Vec3 camPos = camera.position();
		Vector3fc forward = camera.forwardVector();
		float partial = delta.getGameTimeDeltaPartialTick(true);
		float guiW = graphics.guiWidth();
		float guiH = graphics.guiHeight();
		float guiScale = (float) client.getWindow().getGuiScale();
		for (Entity entity : client.level.entitiesForRendering()) {
			if (!(entity instanceof LivingEntity living)) {
				continue;
			}
			EntityVisuals visuals = config.visuals(EntityKind.of(living));
			if (!visuals.boxEnabled || !include(client, living, visuals, camPos)) {
				continue;
			}
			if (!Edition.LEGIT && visuals.boxStreamproof && EntityKind.of(living) == EntityKind.STAR) {
				// Drawn in the streamproof overlay instead (StarMobOverlay).
				continue;
			}
			EntityScreenBoxes.Box box = EntityScreenBoxes.visible(client, living, visuals.boxThroughWalls, camPos, forward, partial, guiW, guiH);
			if (box == null) {
				continue;
			}
			int line = Theme.withAlpha(visuals.boxRgb, Math.round(visuals.boxOpacity * 255f));
			int fill = Theme.withAlpha(visuals.boxRgb, Math.round(visuals.boxFill * 255f));
			draw(graphics, box, line, fill, visuals.boxWidth, guiScale);
		}
	}

	static boolean include(Minecraft client, LivingEntity living, EntityVisuals visuals, Vec3 camPos) {
		return !living.isRemoved() && !living.isDeadOrDying() && !(living instanceof ArmorStand)
			&& !living.isInvisibleTo(client.player) && living != client.player
			&& EntityKind.overlay(living)
			&& living.distanceToSqr(camPos) <= visuals.boxRange * (double) visuals.boxRange;
	}

	private static void draw(
		GuiGraphicsExtractor graphics,
		EntityScreenBoxes.Box box,
		int line,
		int fill,
		float width,
		float guiScale
	) {
		float t = Mth.clamp(width, 1f, 6f) / Math.max(1f, guiScale);
		if ((fill >>> 24) != 0 && box.w() > t * 2f && box.h() > t * 2f) {
			GuiDraw.fillSmooth(graphics, box.x() + t, box.y() + t, box.w() - t * 2f, box.h() - t * 2f, fill);
		}
		GuiDraw.borderSmooth(graphics, box.x(), box.y(), box.w(), box.h(), line, t);
	}
}
