package dev.stray.client.visual;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.stray.Stray;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;

/** NoammAddons' halo and dragon wings (ported with noamm's permission), on models that carry a {@link NoammCosmetics.Look}. */
public final class NoammLayer extends RenderLayer<AvatarRenderState, PlayerModel> {
	private static final Identifier DRAGON = Identifier.withDefaultNamespace("textures/entity/enderdragon/dragon.png");
	private static final Identifier WHITE = Stray.id("dynamic/noamm_halo");
	private static final int FULL_BRIGHT = 0xF000F0;
	private static boolean textureReady;
	private final Halo halo = new Halo(Halo.bake());
	private final Wings wings = new Wings(Wings.bake());

	public NoammLayer(RenderLayerParent<AvatarRenderState, PlayerModel> parent) {
		super(parent);
	}

	@Override
	public void submit(PoseStack pose, SubmitNodeCollector collector, int light, AvatarRenderState state, float yRot, float xRot) {
		NoammCosmetics.Look look = state instanceof NoammHolder holder ? holder.stray$noamm() : null;
		if (look == null || state.isInvisible || state.isSpectator) {
			return;
		}
		if (look.halo() != null) {
			ensureTexture();
			float bob = (Mth.sin(System.currentTimeMillis() % 2000L / 2000f * Mth.TWO_PI) + 1f) * 0.08f;
			pose.pushPose();
			pose.translate(0f, -0.7f - bob, 0f);
			submit(collector, halo, state, pose, RenderTypes.entitySolid(WHITE), FULL_BRIGHT, look.halo() | 0xFF000000);
			pose.popPose();
		}
		if (look.wings() != null) {
			float scale = 0.2f * look.wings();
			pose.pushPose();
			getParentModel().body.translateAndRotate(pose);
			pose.translate(0f, 0.09f, 0.15f);
			pose.scale(scale, scale, scale);
			submit(collector, wings, state, pose, RenderTypes.entityCutout(DRAGON), light, -1);
			pose.popPose();
		}
	}

	private static void submit(SubmitNodeCollector collector, EntityModel<AvatarRenderState> model, AvatarRenderState state, PoseStack pose, RenderType type, int light, int color) {
		//? if >=26.3 {
		collector.submitModel(model, state, pose, type, light, OverlayTexture.NO_OVERLAY, color, null, 0);
		//?} else {
		/*collector.submitModel(model, state, pose, type, light, OverlayTexture.NO_OVERLAY, color, null, 0, null);*///?}
	}

	private static void ensureTexture() {
		if (textureReady) {
			return;
		}
		textureReady = true;
		NativeImage image = new NativeImage(1, 1, false);
		image.setPixel(0, 0, -1);
		Minecraft.getInstance().getTextureManager().register(WHITE, new DynamicTexture(() -> "stray-noamm-halo", image));
	}

	private static final class Halo extends EntityModel<AvatarRenderState> {
		/** The ring, one box per x, z pair. */
		private static final int[] PIXELS = {
			-2, -6, 1, 5, 0, 5, -1, 5, -2, 5, -2, 4, -3, 4, -4, 4, -4, 3, -5, 3, -5, 2, -5, 1,
			-6, 1, -6, -2, -6, -1, 1, 4, 2, 4, 3, 4, 3, 3, 4, 3, 4, 2, 4, 1, 5, 1, 5, 0, 5, -1,
			5, -2, -6, 0, -5, -2, -5, -3, -5, -4, -4, -4, -4, -5, -3, -5, -2, -5, 4, -2,
			4, -3, 4, -4, 3, -4, 3, -5, 2, -5, 1, -5, 1, -6, 0, -6, -1, -6
		};

		private Halo(ModelPart root) {
			super(root);
		}

		private static ModelPart bake() {
			CubeListBuilder boxes = CubeListBuilder.create();
			for (int i = 0; i < PIXELS.length; i += 2) {
				boxes.addBox(PIXELS[i], 0f, PIXELS[i + 1], 1f, 1f, 1f);
			}
			MeshDefinition mesh = new MeshDefinition();
			mesh.getRoot().addOrReplaceChild("halo", boxes, PartPose.ZERO);
			return LayerDefinition.create(mesh, 16, 16).bakeRoot();
		}
	}

	private static final class Wings extends EntityModel<AvatarRenderState> {
		private final ModelPart right;
		private final ModelPart left;
		private final ModelPart rightTip;
		private final ModelPart leftTip;

		private Wings(ModelPart root) {
			super(root);
			right = root.getChild("right_wing");
			left = root.getChild("left_wing");
			rightTip = right.getChild("tip");
			leftTip = left.getChild("tip");
		}

		@Override
		public void setupAnim(AvatarRenderState state) {
			super.setupAnim(state);
			float phase = state.ageInTicks % 30f / 30f * Mth.TWO_PI;
			right.xRot = -80f * Mth.DEG_TO_RAD - Mth.cos(phase) * 0.2f;
			right.yRot = 20f * Mth.DEG_TO_RAD + Mth.sin(phase) * 0.4f;
			right.zRot = 20f * Mth.DEG_TO_RAD;
			rightTip.zRot = -(Mth.sin(phase + 2f) + 0.5f) * 0.75f;
			left.xRot = right.xRot;
			left.yRot = -right.yRot;
			left.zRot = -right.zRot;
			leftTip.zRot = -rightTip.zRot;
		}

		private static ModelPart bake() {
			MeshDefinition mesh = new MeshDefinition();
			for (int side = -1; side <= 1; side += 2) {
				boolean isLeft = side > 0;
				float x = isLeft ? 0f : -56f;
				PartDefinition wing = mesh.getRoot().addOrReplaceChild(
					isLeft ? "left_wing" : "right_wing",
					CubeListBuilder.create().mirror(isLeft)
						.texOffs(112, 88).addBox(x, -4f, -4f, 56f, 8f, 8f)
						.texOffs(-56, 88).addBox(x, 0f, 2f, 56f, 0f, 56f),
					PartPose.offset(side * 12f, 5f, 2f)
				);
				wing.addOrReplaceChild(
					"tip",
					CubeListBuilder.create().mirror(isLeft)
						.texOffs(112, 136).addBox(x, -2f, -2f, 56f, 4f, 4f)
						.texOffs(-56, 144).addBox(x, 0f, 2f, 56f, 0f, 56f),
					PartPose.offset(side * 56f, 0f, 0f)
				);
			}
			return LayerDefinition.create(mesh, 256, 256).bakeRoot();
		}
	}
}
