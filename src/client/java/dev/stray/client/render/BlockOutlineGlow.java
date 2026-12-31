package dev.stray.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.stray.client.config.StrayConfig;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.BlockOutlineRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Draws the hovered block into the entity-outline buffer so it gets the same
 * silhouette glow as ESP. When no mobs are glowing, the post blur stays small
 * so looking at a block does not run the full ESP kernel.
 */
public final class BlockOutlineGlow {
	private static final Identifier WHITE = Identifier.fromNamespaceAndPath("minecraft", "textures/block/white_concrete.png");
	/** The corners of a box's six sides; bits 0, 1 and 2 are the far side of x, y and z. */
	private static final int[] FACES = {
		0, 1, 5, 4,
		2, 6, 7, 3,
		0, 2, 3, 1,
		4, 5, 7, 6,
		0, 4, 6, 2,
		1, 3, 7, 5
	};
	private static volatile boolean cheapBlur;

	private BlockOutlineGlow() {
	}

	public static void init() {
		LevelRenderEvents.AFTER_BLOCK_OUTLINE_EXTRACTION.register((context, hit) -> {
			if (PovCapture.capturing()) {
				return;
			}
			boolean active = active(context.levelState().blockOutlineRenderState);
			cheapBlur = active && !context.levelState().shouldShowEntityOutlines;
			if (active) {
				context.levelState().shouldShowEntityOutlines = true;
				MobGlowRenderer.outlined(-1);
			}
		});
		LevelRenderEvents.BEFORE_BLOCK_OUTLINE.register((context, outline) -> !PovCapture.capturing() && !active(outline));
		LevelRenderEvents.COLLECT_SUBMITS.register(context -> {
			BlockOutlineRenderState outline = context.levelState().blockOutlineRenderState;
			if (PovCapture.capturing() || !active(outline) || context.poseStack() == null) {
				return;
			}
			Vec3 camera = context.levelState().cameraRenderState.pos;
			BlockPos pos = outline.pos();
			double ox = pos.getX() - camera.x;
			double oy = pos.getY() - camera.y;
			double oz = pos.getZ() - camera.z;
			VoxelShape shape = outline.shape();
			int color = color();
			context.submitNodeCollector().submitCustomGeometry(context.poseStack(), RenderTypes.outline(WHITE), (pose, consumer) ->
				shape.forAllBoxes((x0, y0, z0, x1, y1, z1) -> emitBox(
					consumer,
					pose,
					color,
					(float) (ox + x0),
					(float) (oy + y0),
					(float) (oz + z0),
					(float) (ox + x1),
					(float) (oy + y1),
					(float) (oz + z1)
				))
			);
		});
	}

	public static boolean enabled() {
		return StrayConfig.get().blockOutlineGlow;
	}

	public static boolean cheapBlur() {
		return cheapBlur;
	}

	private static boolean active(BlockOutlineRenderState outline) {
		return enabled() && outline != null && outline.shape() != null && !outline.shape().isEmpty();
	}

	public static int color() {
		StrayConfig config = StrayConfig.get();
		return RenderCompat.argb(config.blockOutlineRgb, StrayConfig.clamp(config.blockOutlineOpacity, 0.15f, 0.90f));
	}

	public static void emitBox(
		VertexConsumer consumer,
		PoseStack.Pose pose,
		int color,
		float x0,
		float y0,
		float z0,
		float x1,
		float y1,
		float z1
	) {
		for (int i = 0; i < FACES.length; i++) {
			int corner = FACES[i];
			int at = i & 3;
			consumer.addVertex(pose, (corner & 1) == 0 ? x0 : x1, (corner & 2) == 0 ? y0 : y1, (corner & 4) == 0 ? z0 : z1)
				.setUv(at == 1 || at == 2 ? 1f : 0f, at >= 2 ? 1f : 0f)
				.setColor(color);
		}
	}
}
