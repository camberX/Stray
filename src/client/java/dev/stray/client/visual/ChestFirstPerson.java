package dev.stray.client.visual;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.stray.client.config.StrayConfig;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.phys.Vec3;

/**
 * Your own chest cosmetic in first person: the game doesn't draw your body there, so this draws
 * only the chest, where it sits on your model, and you see it when you look down. Visual only,
 * on your screen.
 */
public final class ChestFirstPerson {
	/** How far the body is drawn behind the eyes, in blocks. */
	private static final float BACK = 0.22f;

	private ChestFirstPerson() {
	}

	/**
	 * The torso (skin and jacket layer) under the chest, so it sits on something. Drawn later than
	 * submitted, so the body's pose of this frame is kept and put back around the draw.
	 */
	private static void torso(PoseStack pose, SubmitNodeCollector collector, EntityModel<?> model, AvatarRenderState state) {
		if (!(model instanceof HumanoidModel<?> humanoid) || state.skin == null) {
			return;
		}
		ModelPart body = humanoid.body;
		PartPose now = body.storePose();
		int light = state.lightCoords;
		collector.submitCustomGeometry(pose, RenderTypes.entityTranslucent(state.skin.body().texturePath()), (last, consumer) -> {
			PartPose was = body.storePose();
			boolean visible = body.visible;
			body.loadPose(now);
			body.visible = true;
			PoseStack stack = new PoseStack();
			stack.last().set(last);
			body.render(stack, consumer, light, OverlayTexture.NO_OVERLAY);
			body.loadPose(was);
			body.visible = visible;
		});
	}

	public static void init() {
		LevelRenderEvents.COLLECT_SUBMITS.register(context -> {
			if (context.poseStack() != null) {
				draw(context.poseStack(), context.submitNodeCollector(), context.levelState().cameraRenderState.pos);
			}
		});
	}

	@SuppressWarnings({"unchecked", "rawtypes"})
	private static void draw(PoseStack pose, SubmitNodeCollector collector, Vec3 camera) {
		StrayConfig config = StrayConfig.get();
		Minecraft client = Minecraft.getInstance();
		LocalPlayer player = client.player;
		if (!config.chestFirstPerson || player == null || !client.options.getCameraType().isFirstPerson()
			|| player.isSpectator() || player.isInvisible() || player.getPose() != Pose.STANDING && player.getPose() != Pose.CROUCHING) {
			return;
		}
		EntityRenderer renderer = client.getEntityRenderDispatcher().getRenderer(player);
		ChestLayer layer = ChestLayer.of(renderer);
		if (layer == null || !(renderer instanceof LivingEntityRenderer living)) {
			return;
		}
		float partial = client.getDeltaTracker().getGameTimeDeltaPartialTick(true);
		Object made = renderer.createRenderState(player, partial);
		if (!(made instanceof AvatarRenderState state) || !(state instanceof ChestHolder holder) || !holder.stray$chest()) {
			return;
		}
		living.getModel().setupAnim(state);
		pose.pushPose();
		// Where LivingEntityRenderer puts the model: at the feet, turned with the body, flipped.
		pose.translate(state.x - camera.x, state.y - camera.y, state.z - camera.z);
		pose.scale(state.scale, state.scale, state.scale);
		//? if >=26.3 {
		pose.rotate(Axis.YP.rotationDegrees(180f - state.bodyRot));
		//?} else {
		/*pose.mulPose(Axis.YP.rotationDegrees(180f - state.bodyRot));*///?}
		pose.scale(-1f, -1f, 1f);
		pose.scale(0.9375f, 0.9375f, 0.9375f);
		pose.translate(0f, -1.501f, 0f);
		// The body sits back from the eyes, as in first-person body mods: otherwise the camera
		// is inside the chest and it fills the screen.
		pose.translate(0f, 0f, BACK);
		torso(pose, collector, living.getModel(), state);
		layer.submit(pose, collector, state.lightCoords, state, state.yRot, state.xRot);
		pose.popPose();
	}
}
