package dev.stray.client.visual;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.stray.Stray;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;

/**
 * Cat ears on the head. They flick now and then, each on its own, bob a little while walking, and
 * fold back while sneaking or getting hurt. They sit on top of helmets and skulls.
 */
public final class EarsLayer extends RenderLayer<AvatarRenderState, PlayerModel> {
	private static final Identifier WHITE = Stray.id("dynamic/ears");
	/** Ticks between two moments an ear may flick, and how long a flick takes. */
	private static final float FLICK_EVERY = 50f;
	private static final float FLICK_TICKS = 9f;
	private static boolean textureReady;

	public EarsLayer(RenderLayerParent<AvatarRenderState, PlayerModel> parent) {
		super(parent);
	}

	@Override
	public void submit(PoseStack pose, SubmitNodeCollector collector, int light, AvatarRenderState state, float yRot, float xRot) {
		if (!(state instanceof EarsHolder holder)) {
			return;
		}
		ShopEars.Ears ears = holder.stray$ears();
		if (ears == null || state.isInvisible || state.isSpectator || state.skin == null) {
			return;
		}
		ensureTexture();
		int fur = ears.fur() == ShopEars.HAIR ? HairColor.of(state.skin.body().texturePath()) : ears.fur();
		int[] colors = {fur, ears.inner(), mix(fur, 0xFFFAF5, 0.78f)};
		int overlay = LivingEntityRenderer.getOverlayCoords(state, 0f);
		float lift = state.wornHeadType != null || !state.headItem.isEmpty() ? 1.5f : state.headEquipment.isEmpty() ? 0f : 1f;
		float back = state.hasRedOverlay ? 1f : state.isCrouching ? 0.75f : 0f;
		float bob = Mth.sin(state.walkAnimationPos * 1.3324f) * Math.min(1f, state.walkAnimationSpeed) * 3f;
		pose.pushPose();
		getParentModel().head.translateAndRotate(pose);
		pose.scale(1f / 16f, 1f / 16f, 1f / 16f);
		for (int side = -1; side <= 1; side += 2) {
			float flick = flick(state.ageInTicks, state.id * 2 + (side + 1) / 2);
			float roll = 11f + bob + flick * 13f + back * 30f;
			float yaw = 16f + flick * 14f + back * 35f;
			pose.pushPose();
			pose.translate(side * 2.35f, -7.75f - lift, -0.4f);
			//? if >=26.3 {
			pose.rotate(Axis.ZP.rotationDegrees(side * roll));
			pose.rotate(Axis.YP.rotationDegrees(-side * yaw));
			pose.rotate(Axis.XP.rotationDegrees(-back * 22f));
			//?} else {
			/*pose.mulPose(Axis.ZP.rotationDegrees(side * roll));
			pose.mulPose(Axis.YP.rotationDegrees(-side * yaw));
			pose.mulPose(Axis.XP.rotationDegrees(-back * 22f));*///?}
			EarsMesh.Face[] faces = EarsMesh.of(ears.style(), side);
			collector.submitCustomGeometry(pose, RenderTypes.entityTranslucent(WHITE), (p, consumer) -> {
				for (EarsMesh.Face face : faces) {
					int color = shade(colors[face.kind()], face.shade());
					float[] at = face.at();
					for (int v = 0; v < 12; v += 3) {
						consumer.addVertex(p, at[v], at[v + 1], at[v + 2])
							.setColor(color)
							.setUv(0.5f, 0.5f)
							.setOverlay(overlay)
							.setLight(light)
							.setNormal(p, face.nx(), face.ny(), face.nz());
					}
				}
			});
			pose.popPose();
		}
		pose.popPose();
	}

	/** -1 to 1: two quick swings that die out, about every fourth time the ear could flick. */
	private static float flick(float age, int ear) {
		float at = age + (ear * 37 & 63);
		int turn = Mth.floor(at / FLICK_EVERY);
		float t = at - turn * FLICK_EVERY;
		int hash = (turn * 31 + ear) * 0x9E3779B9;
		if (t >= FLICK_TICKS || (hash >>> 28 & 3) != 0) {
			return 0f;
		}
		float left = 1f - t / FLICK_TICKS;
		return Mth.sin(t / FLICK_TICKS * Mth.TWO_PI * 2f) * left * left;
	}

	private static int shade(int rgb, float shade) {
		int r = Math.min(255, Math.round((rgb >> 16 & 0xFF) * shade));
		int g = Math.min(255, Math.round((rgb >> 8 & 0xFF) * shade));
		int b = Math.min(255, Math.round((rgb & 0xFF) * shade));
		return 0xFF000000 | r << 16 | g << 8 | b;
	}

	private static int mix(int a, int b, float t) {
		int r = Math.round(Mth.lerp(t, a >> 16 & 0xFF, b >> 16 & 0xFF));
		int g = Math.round(Mth.lerp(t, a >> 8 & 0xFF, b >> 8 & 0xFF));
		int bl = Math.round(Mth.lerp(t, a & 0xFF, b & 0xFF));
		return r << 16 | g << 8 | bl;
	}

	private static void ensureTexture() {
		if (textureReady) {
			return;
		}
		textureReady = true;
		NativeImage image = new NativeImage(1, 1, false);
		image.setPixel(0, 0, 0xFFFFFFFF);
		Minecraft.getInstance().getTextureManager().register(WHITE, new DynamicTexture(() -> "stray-ears", image));
	}
}
