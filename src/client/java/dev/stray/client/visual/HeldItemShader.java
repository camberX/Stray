package dev.stray.client.visual;

import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.renderpearl.api.pipeline.BindGroupLayout;
import com.mojang.renderpearl.api.pipeline.UniformType;
import com.mojang.renderpearl.api.commands.CommandEncoder;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuSampler;
import com.mojang.renderpearl.api.textures.GpuTexture;
//? if >=26.3 {
import com.mojang.renderpearl.backend.opengl.GlStateManager;
import com.mojang.renderpearl.frontend.FrontendCommandEncoder;
import org.lwjgl.opengl.GL11;
//?}
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import dev.stray.Stray;
import dev.stray.client.config.EntityKind;
import dev.stray.client.config.EntityVisuals;
import dev.stray.client.config.StrayConfig;
import dev.stray.client.mixin.RenderPipelinesInvoker;
import dev.stray.client.mixin.RenderSetupAccessor;
import dev.stray.client.mixin.RenderSetupTextureBindingAccessor;
import dev.stray.client.mixin.RenderTypeAccessor;
import dev.stray.client.render.RenderCompat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.AbstractEndPortalRenderer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.feature.ItemFeatureRenderer;
import net.minecraft.client.renderer.StagedVertexBuffer;
import net.minecraft.client.renderer.rendertype.PreparedRenderType;
import net.minecraft.client.renderer.rendertype.RenderSetup;
//? if <26.3 {
/*import net.minecraft.client.renderer.rendertype.OutputTarget;*///?}
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemDisplayContext;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector3fc;
import org.joml.Vector4f;
import org.joml.Vector4fc;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.Set;
import java.util.function.Function;

public final class HeldItemShader {
	private static final Identifier FILL_PIPELINE_ID = Stray.id("pipeline/held_item");
	private static final Identifier ESP_FILL_PIPELINE_ID = Stray.id("pipeline/held_item_esp");
	private static final Identifier MASK_PIPELINE_ID = Stray.id("pipeline/held_item_mask");
	private static final Identifier BLADE_PIPELINE_ID = Stray.id("pipeline/cs2_blade");
	private static final Identifier KNIFE_MASK_PIPELINE_ID = Stray.id("pipeline/cs2_knife_mask");
	private static final Identifier FILL_SHADER_ID = Stray.id("core/held_item");
	private static final Identifier SILHOUETTE_SHADER_ID = Stray.id("post/held_item_silhouette");
	private static final Identifier ROWDIST_SHADER_ID = Stray.id("post/held_item_rowdist");
	private static final Identifier ESP_BLIT_SHADER_ID = Stray.id("post/fill_esp_blit");
	private static final Function<Identifier, RenderType> FILL_TYPES = Util.memoize(HeldItemShader::createFillType);
	private static final Function<Identifier, RenderType> PLAYER_FILL_TYPES = Util.memoize(HeldItemShader::createPlayerFillType);
	private static final Function<Identifier, RenderType> ESP_FILL_TYPES = Util.memoize(HeldItemShader::createEspFillType);
	private static final Function<Identifier, RenderType> MASK_TYPES = Util.memoize(HeldItemShader::createMaskType);
	private static final Function<Identifier, RenderType> BLADE_TYPES = Util.memoize(HeldItemShader::createBladeType);
	private static RenderPipeline bladePipeline;
	private static RenderPipeline knifeMaskPipeline;
	private static RenderPipeline fillPipeline;
	private static RenderPipeline espFillPipeline;
	private static RenderPipeline maskPipeline;
	private static RenderPipeline silhouettePipeline;
	private static RenderPipeline rowDistPipeline;
	private static RenderPipeline espBlitPipeline;
	private static RenderTarget maskTarget;
	private static RenderTarget rowTarget;
	private static RenderTarget espTarget;
	private static boolean maskThisFrame;
	private static boolean playerMaskThisFrame;
	private static boolean playerMaskDepthReady;
	private static boolean espThisFrame;
	private static int playerFillDepth;
	private static boolean handItem;
	private static EntityVisuals fillVisuals;
	private static final EntityKind[] KINDS = EntityKind.values();
	private static final Set<Object> FILL_ITEMS = Collections.newSetFromMap(new IdentityHashMap<>());
	//? if >=26.3 {
	private static final List<OffscreenDraw> MASK_DRAWS = new ArrayList<>();
	private static final List<OffscreenDraw> ESP_DRAWS = new ArrayList<>();
	//?} else {
	/*private static final OutputTarget MASK_OUTPUT = new OutputTarget("stray_held_item_mask", HeldItemShader::maskTarget);
	private static final OutputTarget ESP_OUTPUT = new OutputTarget("stray_fill_esp", HeldItemShader::espTarget);*///?}

	private HeldItemShader() {
	}

	public static boolean active() {
		return StrayConfig.get().heldItemShaderEnabled;
	}

	public static boolean playerFillActive() {
		return StrayConfig.get().anyShader();
	}

	public static boolean appliesFill(ItemDisplayContext context) {
		if (context == null) {
			return false;
		}
		if (context.firstPerson()) {
			return active();
		}
		return playerFill() && (context == ItemDisplayContext.THIRD_PERSON_LEFT_HAND
			|| context == ItemDisplayContext.THIRD_PERSON_RIGHT_HAND);
	}

	public static boolean appliesOutline(ItemDisplayContext context) {
		return active() && context != null && context.firstPerson();
	}

	public static boolean applies(ItemDisplayContext context) {
		return appliesFill(context);
	}

	public static boolean playerFill() {
		return playerFillDepth > 0;
	}

	public static boolean playerFillThroughWalls() {
		EntityVisuals visuals = fill();
		if (visuals != null) {
			return visuals.shaderThroughWalls;
		}
		StrayConfig config = StrayConfig.get();
		return config.playerVisuals.shaderEnabled && config.playerVisuals.shaderThroughWalls
			|| config.mobVisuals.shaderEnabled && config.mobVisuals.shaderThroughWalls
			|| config.starVisuals.shaderEnabled && config.starVisuals.shaderThroughWalls
			|| config.witherVisuals.shaderEnabled && config.witherVisuals.shaderThroughWalls;
	}

	public static boolean shouldFillEntity(Entity entity) {
		if (!playerFillActive() || entity == null || entity.isSpectator()) {
			return false;
		}
		Minecraft client = Minecraft.getInstance();
		if (client.player == null || entity == client.player) {
			return false;
		}
		EntityVisuals visuals = StrayConfig.get().visuals(EntityKind.of(entity));
		return visuals.shaderEnabled && EntityKind.overlay(entity);
	}

	public static boolean shouldFillThroughWalls(Entity entity) {
		if (!shouldFillEntity(entity)) {
			return false;
		}
		return StrayConfig.get().visuals(EntityKind.of(entity)).shaderThroughWalls;
	}

	public static boolean shouldFill(LivingEntityRenderState state) {
		return playerFillActive() && state instanceof FillEspMarker marker && marker.stray$fillEsp();
	}

	public static void markFillItem(Object submit) {
		if (playerFill() && submit != null) {
			FILL_ITEMS.add(submit);
		}
	}

	/** Around a first person item: skulls, chests, shields and tridents are entity models, not item quads. */
	public static void beginItem(ItemDisplayContext context) {
		handItem = appliesOutline(context);
	}

	public static void endItem() {
		handItem = false;
	}

	public static boolean isFillItem(Object submit) {
		return submit != null && !FILL_ITEMS.isEmpty() && FILL_ITEMS.contains(submit);
	}

	public static void pushPlayerFill() {
		pushPlayerFill(null);
	}

	public static void pushPlayerFill(LivingEntityRenderState state) {
		if (state instanceof FillEspMarker marker && marker.stray$fillEsp()) {
			fillVisuals = StrayConfig.get().visuals(marker.stray$fillKind());
		}
		playerFillDepth++;
	}

	public static void popPlayerFill() {
		playerFillDepth = Math.max(0, playerFillDepth - 1);
		if (playerFillDepth == 0) {
			fillVisuals = null;
		}
	}

	private static EntityVisuals fill() {
		return fillVisuals;
	}

	private static EntityVisuals fillOrPlayer() {
		if (fillVisuals != null) {
			return fillVisuals;
		}
		// All of them are drawn at once with one set of colours: players' first, else whoever has it on.
		StrayConfig config = StrayConfig.get();
		for (EntityKind kind : KINDS) {
			if (config.visuals(kind).shaderEnabled) {
				return config.visuals(kind);
			}
		}
		return config.playerVisuals;
	}

	public static boolean isPlayerFillPipeline(RenderPipeline value) {
		return value != null && ESP_FILL_PIPELINE_ID.equals(value.getLocation());
	}

	public static boolean isFillPipeline(RenderPipeline value) {
		if (value == null) {
			return false;
		}
		Identifier location = value.getLocation();
		return FILL_PIPELINE_ID.equals(location) || ESP_FILL_PIPELINE_ID.equals(location) || BLADE_PIPELINE_ID.equals(location);
	}

	public static boolean isMaskPipeline(RenderPipeline value) {
		return value != null && MASK_PIPELINE_ID.equals(value.getLocation());
	}

	public static boolean isPipeline(RenderPipeline value) {
		return isFillPipeline(value) || isMaskPipeline(value);
	}

	public static synchronized void ensureRegistered() {
		if (fillPipeline != null) {
			return;
		}
		fillPipeline = itemPipeline(FILL_PIPELINE_ID, 0.1f, true);
		espFillPipeline = itemPipeline(ESP_FILL_PIPELINE_ID, 0.5f, true, "ESP_FILL");
		maskPipeline = itemPipeline(MASK_PIPELINE_ID, 0.1f, false, "COVERAGE_MASK");
		bladePipeline = bladePipeline();
		knifeMaskPipeline = buildKnifeMaskPipeline();
	}

	/** The held item mask, skinned on the GPU like the CS2 knife it covers. */
	private static RenderPipeline buildKnifeMaskPipeline() {
		return RenderPipelinesInvoker.stray$register(RenderPipeline.builder()
			.withLocation(KNIFE_MASK_PIPELINE_ID)
			.withVertexShader(FILL_SHADER_ID)
			.withFragmentShader(FILL_SHADER_ID)
			.withBindGroupLayout(BindGroupLayouts.GLOBALS)
			.withBindGroupLayout(BindGroupLayouts.PROJECTION)
			.withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS)
			.withBindGroupLayout(BindGroupLayouts.FOG)
			.withBindGroupLayout(BindGroupLayouts.LIGHTING)
			.withBindGroupLayout(BindGroupLayouts.SAMPLER0_SAMPLER1_SAMPLER2)
			.withBindGroupLayout(BindGroupLayout.builder()
				//? if >=26.3 {
				.withUniform("Sampler3", UniformType.COMBINED_IMAGE_SAMPLER)
				.withUniform("Sampler4", UniformType.COMBINED_IMAGE_SAMPLER)
				//?} else {
				/*.withSampler("Sampler3")
				.withSampler("Sampler4")*///?}
				.build())
			.withBindGroupLayout(BindGroupLayout.builder()
				.withUniform("KnifeBones", UniformType.UNIFORM_BUFFER)
				.build())
			.withVertexBinding(0, DefaultVertexFormat.ENTITY)
			.withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
			.withDepthStencilState(DepthStencilState.DEFAULT)
			.withShaderDefine("ALPHA_CUTOUT", 0.1f)
			//? if <26.3 {
			/*.withShaderDefine("PORTAL_LAYERS", 15)*///?}
			.withShaderDefine("COVERAGE_MASK")
			.withShaderDefine("CS2_GPU_SKIN")
			.withColorTargetState(ColorTargetState.DEFAULT)
			.withCull(false)
			.build());
	}

	public static RenderPipeline knifeMaskPipeline() {
		ensureRegistered();
		return knifeMaskPipeline;
	}

	/**
	 * When the held item silhouette is being masked this frame, the mask batch (textures and
	 * the mask color) a CS2 knife with this albedo is drawn into; otherwise {@code null}.
	 */
	public static PreparedRenderType knifeMaskBatch(Identifier albedo) {
		if (!maskThisFrame || albedo == null) {
			return null;
		}
		return maskRenderType(albedo).prepare();
	}

	/** CS2 knife blade: the item fill shader, skinned on the GPU from the KnifeBones buffer. */
	private static RenderPipeline bladePipeline() {
		return RenderPipelinesInvoker.stray$register(RenderPipeline.builder()
			.withLocation(BLADE_PIPELINE_ID)
			.withVertexShader(FILL_SHADER_ID)
			.withFragmentShader(FILL_SHADER_ID)
			.withBindGroupLayout(BindGroupLayouts.GLOBALS)
			.withBindGroupLayout(BindGroupLayouts.PROJECTION)
			.withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS)
			.withBindGroupLayout(BindGroupLayouts.FOG)
			.withBindGroupLayout(BindGroupLayouts.LIGHTING)
			.withBindGroupLayout(BindGroupLayouts.SAMPLER0_SAMPLER1_SAMPLER2)
			.withBindGroupLayout(BindGroupLayout.builder()
				//? if >=26.3 {
				.withUniform("Sampler3", UniformType.COMBINED_IMAGE_SAMPLER)
				.withUniform("Sampler4", UniformType.COMBINED_IMAGE_SAMPLER)
				//?} else {
				/*.withSampler("Sampler3")
				.withSampler("Sampler4")*///?}
				.build())
			.withBindGroupLayout(BindGroupLayout.builder()
				.withUniform("KnifeBones", UniformType.UNIFORM_BUFFER)
				.build())
			.withVertexBinding(0, DefaultVertexFormat.ENTITY)
			.withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
			.withDepthStencilState(DepthStencilState.DEFAULT)
			.withShaderDefine("ALPHA_CUTOUT", 0.1f)
			.withShaderDefine("PORTAL_LAYERS", 15)
			.withShaderDefine("CS2_GPU_SKIN")
			.withColorTargetState(ColorTargetState.DEFAULT)
			.withCull(false)
			.build());
	}

	private static RenderPipeline itemPipeline(Identifier location, float alphaCutout, boolean portal, String... defines) {
		RenderPipeline.Builder builder = RenderPipeline.builder()
			.withLocation(location)
			.withVertexShader(FILL_SHADER_ID)
			.withFragmentShader(FILL_SHADER_ID)
			.withBindGroupLayout(BindGroupLayouts.GLOBALS)
			.withBindGroupLayout(BindGroupLayouts.PROJECTION)
			.withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS)
			.withBindGroupLayout(BindGroupLayouts.FOG)
			.withBindGroupLayout(BindGroupLayouts.LIGHTING)
			.withBindGroupLayout(BindGroupLayouts.SAMPLER0_SAMPLER1_SAMPLER2)
			.withBindGroupLayout(BindGroupLayout.builder()
				//? if >=26.3 {
				.withUniform("Sampler3", UniformType.COMBINED_IMAGE_SAMPLER)
				.withUniform("Sampler4", UniformType.COMBINED_IMAGE_SAMPLER)
				//?} else {
				/*.withSampler("Sampler3")
				.withSampler("Sampler4")*///?}
				.build())
			.withVertexBinding(0, DefaultVertexFormat.ENTITY)
			.withPrimitiveTopology(PrimitiveTopology.QUADS)
			.withDepthStencilState(DepthStencilState.DEFAULT)
			.withShaderDefine("ALPHA_CUTOUT", alphaCutout)
			.withColorTargetState(ColorTargetState.DEFAULT)
			.withCull(false);
		if (portal) {
			builder.withShaderDefine("PORTAL_LAYERS", 15);
		}
		for (String define : defines) {
			builder.withShaderDefine(define);
		}
		return RenderPipelinesInvoker.stray$register(builder.build());
	}

	/** The CS2 knife blade fill: same shader, but its own style and colors (cs2BladeShader*). */
	public static RenderType bladeTypeFor(Identifier texture) {
		return BLADE_TYPES.apply(texture);
	}

	public static boolean isBladePipeline(RenderPipeline value) {
		return value != null && BLADE_PIPELINE_ID.equals(value.getLocation());
	}

	public static RenderType wrap(RenderType original, Iterable<BakedQuad> quads) {
		if (original == null || isPipeline(original.pipeline())) {
			return original;
		}
		Identifier atlas = atlas(original, quads);
		if (playerFill()) {
			return fillType(atlas);
		}
		return FILL_TYPES.apply(atlas);
	}

	public static RenderType wrapPlayerItem(RenderType original, Iterable<BakedQuad> quads) {
		if (original == null || isPipeline(original.pipeline())) {
			return original;
		}
		return fillType(atlas(original, quads));
	}

	public static RenderType wrapSubmitted(RenderType original) {
		if (handItem) {
			return wrapHandModel(original);
		}
		if (!playerFill() || original == null || original.isOutline() || isPipeline(original.pipeline())) {
			return original;
		}
		if (!compatibleLayer(original)) {
			return original;
		}
		Identifier atlas = sampler0(original);
		if (atlas == null) {
			return original;
		}
		return wrapFill(original, atlas);
	}

	private static RenderType wrapHandModel(RenderType original) {
		if (original == null || original.isOutline() || isPipeline(original.pipeline())) {
			return original;
		}
		Identifier texture = sampler0(original);
		// A glint drawn as its own layer has the glint as its texture.
		if (texture == null || texture.getPath().contains("enchanted_glint")) {
			return original;
		}
		return FILL_TYPES.apply(texture);
	}

	public static RenderType wrapArm(RenderType original, Identifier skin) {
		if (!active() || original == null || isPipeline(original.pipeline()) || skin == null) {
			return original;
		}
		return FILL_TYPES.apply(skin);
	}

	public static RenderType wrapFill(RenderType original, Identifier atlas) {
		if (original == null || original.isOutline() || isPipeline(original.pipeline()) || atlas == null) {
			return original;
		}
		return fillType(atlas);
	}

	private static RenderType fillType(Identifier atlas) {
		return playerFillThroughWalls() ? ESP_FILL_TYPES.apply(atlas) : PLAYER_FILL_TYPES.apply(atlas);
	}

	public static void submitArmMask(SubmitNodeCollector collector, PoseStack pose, int light, Identifier skin, ModelPart part) {
		if (!maskThisFrame || collector == null || pose == null || skin == null || part == null) {
			return;
		}
		ensureRegistered();
		collector.submitModelPart(part, pose, MASK_TYPES.apply(skin), light, OverlayTexture.NO_OVERLAY, null);
	}

	/** The mask for a model that was just submitted with the fill, or null when it needs none. */
	public static RenderType modelMask(RenderType original) {
		boolean masked = handItem ? maskThisFrame : playerMaskThisFrame && playerFill();
		if (!masked || original == null || isMaskPipeline(original.pipeline()) || !isFillPipeline(original.pipeline())) {
			return null;
		}
		Identifier atlas = sampler0(original);
		if (atlas == null) {
			return null;
		}
		ensureRegistered();
		return MASK_TYPES.apply(atlas);
	}

	public static void beginFillEsp() {
		FILL_ITEMS.clear();
		espThisFrame = false;
		beginPlayerMask();
		if (!playerFillThroughWalls()) {
			return;
		}
		Minecraft client = Minecraft.getInstance();
		RenderTarget main = client.gameRenderer.mainRenderTarget();
		if (main == null || main.width <= 0 || main.height <= 0) {
			return;
		}
		if (espTarget == null) {
			espTarget = RenderCompat.colorDepthTarget("stray fill esp", main.width, main.height);
		} else if (espTarget.width != main.width || espTarget.height != main.height) {
			espTarget.resize(main.width, main.height);
		}
		if (espTarget.getColorTexture() == null) {
			return;
		}
		CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
		if (espTarget.getDepthTexture() != null) {
			encoder.clearColorAndDepthTextures(espTarget.getColorTexture(), RenderCompat.CLEAR_TRANSPARENT, espTarget.getDepthTexture(), 0.0);
		} else {
			encoder.clearColorTexture(espTarget.getColorTexture(), RenderCompat.CLEAR_TRANSPARENT);
		}
		espThisFrame = true;
	}

	public static void compositeFillEsp() {
		if (!espThisFrame) {
			return;
		}
		espThisFrame = false;
		Minecraft client = Minecraft.getInstance();
		RenderTarget main = client.gameRenderer.mainRenderTarget();
		if (espTarget == null || main == null || espTarget.getColorTextureView() == null || main.getColorTextureView() == null) {
			return;
		}
		ensureEspBlitPipeline();
		GpuSampler nearest = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST);
		CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
		try (RenderPass pass = encoder.createRenderPass(
			() -> "stray fill esp blit",
			main.getColorTextureView(),
			Optional.empty()
		)) {
			//? if >=26.3 {
			pass.setPipeline(RenderSystem.getCompiledPipeline(espBlitPipeline));
			//?} else {
			/*pass.setPipeline(espBlitPipeline);*///?}
			RenderSystem.bindDefaultUniforms(pass);
			//? if >=26.3 {
			pass.setUniform("InSampler", espTarget.getColorTextureView(), nearest);
			//?} else {
			/*pass.bindTexture("InSampler", espTarget.getColorTextureView(), nearest);*///?}
			pass.draw(3, 1, 0, 0);
		}
	}

	public static void beginMask() {
		//? if >=26.3 {
		dev.stray.client.cs2.render.KnifeGpu.clearMasks();
		//?}
		maskThisFrame = false;
		if (!active() || !StrayConfig.get().heldItemShaderSilhouette) {
			return;
		}
		if (!prepareMaskTarget()) {
			return;
		}
		maskThisFrame = true;
	}

	public static void beginPlayerMask() {
		playerMaskThisFrame = false;
		playerMaskDepthReady = false;
		if (!playerFillActive() || !StrayConfig.get().anyShaderSilhouette()) {
			return;
		}
		if (!prepareMaskTarget()) {
			return;
		}
		playerMaskThisFrame = true;
	}

	public static void capturePlayerMaskDepth() {
		if (!playerMaskThisFrame || playerMaskDepthReady || playerFillThroughWalls()) {
			return;
		}
		Minecraft client = Minecraft.getInstance();
		RenderTarget main = client.gameRenderer.mainRenderTarget();
		if (main == null || maskTarget == null || main.getDepthTexture() == null || maskTarget.getDepthTexture() == null) {
			return;
		}
		//? if >=26.3 {
		playerMaskDepthReady = copyDepth(main.getDepthTexture(), maskTarget.getDepthTexture(), maskTarget.width, maskTarget.height);
		//?} else {
		/*copyDepth(main.getDepthTexture(), maskTarget.getDepthTexture(), maskTarget.width, maskTarget.height);
		playerMaskDepthReady = true;*///?}
	}

	//? if >=26.3 {
	/**
	 * World depth has to be snapshotted after opaque terrain and before solid
	 * entities, while the main pass is still open. The frontend encoder refuses
	 * copies in that state. The OpenGL blit uses its own framebuffers, so it can
	 * run here; the pass scissor is put back before the next draw. Vulkan can't
	 * copy inside a render pass at all, so there the mask draws without the
	 * world-depth snapshot (as with "through walls").
	 *
	 * @return whether the depth was copied
	 */
	private static boolean copyDepth(GpuTexture source, GpuTexture destination, int width, int height) {
		CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
		if (!(encoder instanceof FrontendCommandEncoder frontend) || !frontend.isInRenderPass()) {
			encoder.copyTextureToTexture(source, destination, 0, 0, 0, 0, 0, width, height);
			return true;
		}
		if (!frontend.backend().getClass().getName().startsWith("com.mojang.renderpearl.backend.opengl.")) {
			return false;
		}
		boolean scissor = GL11.glIsEnabled(GL11.GL_SCISSOR_TEST);
		int[] box = new int[4];
		if (scissor) {
			GL11.glGetIntegerv(GL11.GL_SCISSOR_BOX, box);
		}
		try {
			frontend.backend().copyTextureToTexture(source, destination, 0, 0, 0, 0, 0, width, height);
		} finally {
			if (scissor) {
				GlStateManager._enableScissorTest();
				GlStateManager._scissorBox(box[0], box[1], box[2], box[3]);
			}
		}
		return true;
	//?} else {
	/*/^* 26.2 opens a render pass per draw, so the depth copy can go through the normal encoder. ^/
	private static void copyDepth(GpuTexture source, GpuTexture destination, int width, int height) {
		RenderSystem.getDevice().createCommandEncoder().copyTextureToTexture(source, destination, 0, 0, 0, 0, 0, width, height);*///?}
	}

	private static boolean prepareMaskTarget() {
		Minecraft client = Minecraft.getInstance();
		RenderTarget main = client.gameRenderer.mainRenderTarget();
		if (main == null || main.width <= 0 || main.height <= 0) {
			return false;
		}
		if (maskTarget == null) {
			maskTarget = RenderCompat.colorDepthTarget("stray held item mask", main.width, main.height);
		} else if (maskTarget.width != main.width || maskTarget.height != main.height) {
			maskTarget.resize(main.width, main.height);
		}
		if (maskTarget.getColorTexture() == null) {
			return false;
		}
		CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
		if (maskTarget.getDepthTexture() != null) {
			encoder.clearColorAndDepthTextures(maskTarget.getColorTexture(), RenderCompat.CLEAR_TRANSPARENT, maskTarget.getDepthTexture(), 0.0);
		} else {
			encoder.clearColorTexture(maskTarget.getColorTexture(), RenderCompat.CLEAR_TRANSPARENT);
		}
		return true;
	}

	public static RenderType maskRenderType(Identifier atlas) {
		ensureRegistered();
		Identifier texture = atlas == null ? TextureAtlas.LOCATION_ITEMS : atlas;
		return MASK_TYPES.apply(texture);
	//? if >=26.3 {
	}

	public static boolean captureOffscreen(PreparedRenderType type, StagedVertexBuffer.ExecuteInfo info) {
		if (type == null || info == null || type.name() == null) {
			return false;
		}
		String name = type.name();
		if (name.startsWith("stray_held_item_mask")) {
			MASK_DRAWS.add(new OffscreenDraw(type, info));
			return true;
		}
		if (name.startsWith("stray_fill_esp")) {
			ESP_DRAWS.add(new OffscreenDraw(type, info));
			return true;
		}
		return false;
	}

	public static void flushOffscreen() {
		drawOffscreen(MASK_DRAWS, maskTarget, true);
		drawOffscreen(ESP_DRAWS, espTarget, false);
	}

	private static void drawOffscreen(List<OffscreenDraw> draws, RenderTarget target, boolean knives) {
		boolean knifeMasks = knives && dev.stray.client.cs2.render.KnifeGpu.hasMasks();
		if (draws.isEmpty() && !knifeMasks) {
			return;
		}
		List<OffscreenDraw> pending = List.copyOf(draws);
		draws.clear();
		if (target == null || target.getColorTextureView() == null) {
			return;
		}
		try (RenderPass pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(
			() -> "stray offscreen",
			target.getColorTextureView(),
			Optional.empty(),
			target.getDepthTextureView(),
			OptionalDouble.empty()
		)) {
			RenderSystem.bindDefaultUniforms(pass);
			for (OffscreenDraw draw : pending) {
				draw.type.drawFromBuffer(draw.info, pass);
			}
			if (knifeMasks) {
				dev.stray.client.cs2.render.KnifeGpu.drawMasks(pass, knifeMaskPipeline());
			}
		}
	}

	private record OffscreenDraw(PreparedRenderType type, StagedVertexBuffer.ExecuteInfo info) {
	//?}
	}

	public static void compositeSilhouette() {
		if (!maskThisFrame) {
			return;
		}
		maskThisFrame = false;
		runSilhouette("stray held item", outlineColorModulator(false), silhouetteThickness(false));
	}

	public static void compositePlayerSilhouette() {
		if (!playerMaskThisFrame) {
			return;
		}
		playerMaskThisFrame = false;
		runSilhouette("stray player fill", outlineColorModulator(true), silhouetteThickness(true));
	}

	public static boolean masking() {
		return maskThisFrame || playerMaskThisFrame;
	}

	private static void runSilhouette(String label, Vector4fc outline, float thickness) {
		Minecraft client = Minecraft.getInstance();
		RenderTarget main = client.gameRenderer.mainRenderTarget();
		if (maskTarget == null || main == null || maskTarget.getColorTextureView() == null || main.getColorTextureView() == null) {
			return;
		}
		if (rowTarget == null) {
			rowTarget = RenderCompat.colorTarget("stray held item row distance", main.width, main.height);
		} else if (rowTarget.width != main.width || rowTarget.height != main.height) {
			rowTarget.resize(main.width, main.height);
		}
		if (rowTarget.getColorTextureView() == null) {
			return;
		}
		ensureSilhouettePipeline();
		// Mapping a UBO is illegal while a RenderPass is open.
		var transforms = RenderSystem.getDynamicUniforms().writeTransform(
			new Matrix4f(),
			new Vector4f(outline),
			new Vector3f(thickness, 0f, 0f),
			new Matrix4f()
		);
		GpuSampler nearest = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST);
		CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
		// The disc dilation is separable: a per-row nearest-distance pass, then a
		// vertical combine. 2 * (2r+1) reads per pixel instead of (2r+1)^2.
		try (RenderPass pass = encoder.createRenderPass(
			() -> label + " row distance",
			rowTarget.getColorTextureView(),
			Optional.empty()
		)) {
			//? if >=26.3 {
			pass.setPipeline(RenderSystem.getCompiledPipeline(rowDistPipeline));
			//?} else {
			/*pass.setPipeline(rowDistPipeline);*///?}
			RenderSystem.bindDefaultUniforms(pass);
			pass.setUniform("DynamicTransforms", transforms);
			//? if >=26.3 {
			pass.setUniform("InSampler", maskTarget.getColorTextureView(), nearest);
			//?} else {
			/*pass.bindTexture("InSampler", maskTarget.getColorTextureView(), nearest);*///?}
			pass.draw(3, 1, 0, 0);
		}
		try (RenderPass pass = encoder.createRenderPass(
			() -> label + " silhouette",
			main.getColorTextureView(),
			Optional.empty()
		)) {
			//? if >=26.3 {
			pass.setPipeline(RenderSystem.getCompiledPipeline(silhouettePipeline));
			//?} else {
			/*pass.setPipeline(silhouettePipeline);*///?}
			RenderSystem.bindDefaultUniforms(pass);
			pass.setUniform("DynamicTransforms", transforms);
			//? if >=26.3 {
			pass.setUniform("InSampler", maskTarget.getColorTextureView(), nearest);
			pass.setUniform("RowSampler", rowTarget.getColorTextureView(), nearest);
			//?} else {
			/*pass.bindTexture("InSampler", maskTarget.getColorTextureView(), nearest);
			pass.bindTexture("RowSampler", rowTarget.getColorTextureView(), nearest);*///?}
			pass.draw(3, 1, 0, 0);
		}
	}

	public static Vector4fc colorModulator() {
		return colorModulator(null);
	}

	public static Vector4fc colorModulator(RenderPipeline pipeline) {
		StrayConfig config = StrayConfig.get();
		if (isBladePipeline(pipeline)) {
			return packColor(config.cs2BladeShaderRgb, config.cs2BladeShaderFill);
		}
		if (playerFillUniforms(pipeline)) {
			EntityVisuals visuals = fillOrPlayer();
			return packColor(visuals.shaderRgb, visuals.shaderFill);
		}
		return packColor(config.heldItemShaderRgb, config.heldItemShaderFill);
	}

	private static Vector4f packColor(int rgb, float fill) {
		return new Vector4f(
			((rgb >> 16) & 0xFF) / 255f,
			((rgb >> 8) & 0xFF) / 255f,
			(rgb & 0xFF) / 255f,
			StrayConfig.clamp(fill, 0.08f, 0.85f)
		);
	}

	public static Vector4fc outlineColorModulator() {
		return outlineColorModulator(playerFill());
	}

	private static Vector4fc outlineColorModulator(boolean playerFill) {
		StrayConfig config = StrayConfig.get();
		int rgb = playerFill ? fillOrPlayer().shaderOutlineRgb : config.heldItemShaderOutlineRgb;
		return new Vector4f(
			((rgb >> 16) & 0xFF) / 255f,
			((rgb >> 8) & 0xFF) / 255f,
			(rgb & 0xFF) / 255f,
			1f
		);
	}

	private static float silhouetteThickness(boolean playerFill) {
		StrayConfig config = StrayConfig.get();
		if (playerFill) {
			return StrayConfig.clamp(fillOrPlayer().shaderOutline, 0.15f, 1.50f);
		}
		return StrayConfig.clamp(config.heldItemShaderOutline, 0.15f, 1.50f);
	}

	public static Vector3fc modelOffset() {
		return modelOffset(null);
	}

	public static Vector3fc modelOffset(RenderPipeline pipeline) {
		StrayConfig config = StrayConfig.get();
		if (isBladePipeline(pipeline)) {
			return new Vector3f(
				StrayConfig.clamp(config.heldItemShaderOutline, 0.15f, 1.50f),
				StrayConfig.clamp(config.cs2BladeShaderSmoke, 0.10f, 1.50f),
				StrayConfig.shaderStyleIndex(config.cs2BladeShaderStyle)
			);
		}
		if (playerFillUniforms(pipeline)) {
			EntityVisuals visuals = fillOrPlayer();
			return new Vector3f(
				StrayConfig.clamp(visuals.shaderOutline, 0.15f, 1.50f),
				StrayConfig.clamp(visuals.shaderSmoke, 0.10f, 1.50f),
				visuals.shaderStyleIndex()
			);
		}
		return new Vector3f(
			StrayConfig.clamp(config.heldItemShaderOutline, 0.15f, 1.50f),
			StrayConfig.clamp(config.heldItemShaderSmoke, 0.10f, 1.50f),
			config.heldItemShaderStyleIndex()
		);
	}

	private static boolean playerFillUniforms(RenderPipeline pipeline) {
		return isPlayerFillPipeline(pipeline) || playerFill();
	}

	//? if <26.3 {
	/*private static RenderTarget maskTarget() {
		return maskTarget;
	}

	private static RenderTarget espTarget() {
		return espTarget;
	}
*///?}
	private static Identifier atlas(RenderType original, Iterable<BakedQuad> quads) {
		Identifier atlas = TextureAtlas.LOCATION_ITEMS;
		if (quads != null) {
			for (BakedQuad quad : quads) {
				var material = quad.materialInfo();
				//? if >=26.3 {
				boolean same = material.itemRenderType() == original || material.itemGlintRenderType() == original
					|| material.itemGlintSpecialRenderType() == original;
				//?} else {
				/*boolean same = material.itemRenderType() == original;*///?}
				if (same) {
					return material.sprite().atlasLocation();
				}
			}
		}
		return atlas;
	}

	private static boolean compatibleLayer(RenderType original) {
		RenderPipeline pipeline = original.pipeline();
		if (pipeline == null) {
			return false;
		}
		Identifier location = pipeline.getLocation();
		if (location != null) {
			String path = location.getPath();
			if (path.contains("glint") || path.contains("crumbling") || path.contains("shadow")
				|| path.contains("text") || path.contains("lines") || path.contains("particle")) {
				return false;
			}
		}
		String name = original.toString();
		if (name.contains("glint")) {
			return false;
		}
		ensureRegistered();
		return pipeline.getVertexFormatBinding(0) == espFillPipeline.getVertexFormatBinding(0)
			&& pipeline.getPrimitiveTopology() == espFillPipeline.getPrimitiveTopology();
	}

	private static Identifier sampler0(RenderType original) {
		RenderSetup setup = ((RenderTypeAccessor) (Object) original).stray$setup();
		if (setup == null) {
			return null;
		}
		var textures = ((RenderSetupAccessor) (Object) setup).stray$textures();
		if (textures == null) {
			return null;
		}
		Object sampler = textures.get("Sampler0");
		if (sampler == null) {
			return null;
		}
		return ((RenderSetupTextureBindingAccessor) sampler).stray$location();
	}

	private static RenderType createFillType(Identifier atlas) {
		ensureRegistered();
		return RenderTypeAccessor.stray$create(
			"stray_held_item",
			RenderSetup.builder(fillPipeline)
				.withTexture("Sampler0", atlas)
				.withTexture("Sampler1", ItemFeatureRenderer.ENCHANTED_GLINT_ITEM)
				.withTexture("Sampler3", AbstractEndPortalRenderer.END_SKY_LOCATION)
				.withTexture("Sampler4", AbstractEndPortalRenderer.END_PORTAL_LOCATION)
				.useLightmap()
				.affectsCrumbling()
				.setOutline(RenderSetup.OutlineProperty.NONE)
				.createRenderSetup()
		);
	}

	private static RenderType createBladeType(Identifier texture) {
		ensureRegistered();
		return RenderType.create(
			"stray_cs2_blade",
			RenderSetup.builder(bladePipeline)
				// Nearest with wrap: the knife's BLADE_CUT reads the same texel to leave these pixels out.
				.withTexture("Sampler0", texture, () -> RenderSystem.getSamplerCache().getRepeat(FilterMode.NEAREST))
				.withTexture("Sampler1", ItemFeatureRenderer.ENCHANTED_GLINT_ITEM)
				.withTexture("Sampler3", AbstractEndPortalRenderer.END_SKY_LOCATION)
				.withTexture("Sampler4", AbstractEndPortalRenderer.END_PORTAL_LOCATION)
				.useLightmap()
				//? if <26.3 {
				/*.setOutputTarget(MASK_OUTPUT)*///?}
				.setOutline(RenderSetup.OutlineProperty.NONE)
				.createRenderSetup()
		);
	}

	private static RenderType createPlayerFillType(Identifier atlas) {
		ensureRegistered();
		return RenderTypeAccessor.stray$create(
			"stray_player_fill",
			RenderSetup.builder(espFillPipeline)
				.withTexture("Sampler0", atlas)
				.withTexture("Sampler1", ItemFeatureRenderer.ENCHANTED_GLINT_ITEM)
				.withTexture("Sampler3", AbstractEndPortalRenderer.END_SKY_LOCATION)
				.withTexture("Sampler4", AbstractEndPortalRenderer.END_PORTAL_LOCATION)
				.useLightmap()
				.affectsCrumbling()
				.setOutline(RenderSetup.OutlineProperty.AFFECTS_OUTLINE)
				.createRenderSetup()
		);
	}

	private static RenderType createEspFillType(Identifier atlas) {
		ensureRegistered();
		return RenderTypeAccessor.stray$create(
			"stray_fill_esp",
			RenderSetup.builder(espFillPipeline)
				.withTexture("Sampler0", atlas)
				.withTexture("Sampler1", ItemFeatureRenderer.ENCHANTED_GLINT_ITEM)
				.withTexture("Sampler3", AbstractEndPortalRenderer.END_SKY_LOCATION)
				.withTexture("Sampler4", AbstractEndPortalRenderer.END_PORTAL_LOCATION)
				.useLightmap()
				.affectsCrumbling()
				//? if <26.3 {
				/*.setOutputTarget(ESP_OUTPUT)*///?}
				.setOutline(RenderSetup.OutlineProperty.AFFECTS_OUTLINE)
				.createRenderSetup()
		);
	}

	private static RenderType createMaskType(Identifier atlas) {
		ensureRegistered();
		return RenderTypeAccessor.stray$create(
			"stray_held_item_mask",
			RenderSetup.builder(maskPipeline)
				.withTexture("Sampler0", atlas)
				.withTexture("Sampler1", ItemFeatureRenderer.ENCHANTED_GLINT_ITEM)
				.withTexture("Sampler3", AbstractEndPortalRenderer.END_SKY_LOCATION)
				.withTexture("Sampler4", AbstractEndPortalRenderer.END_PORTAL_LOCATION)
				.useLightmap()
				//? if <26.3 {
				/*.setOutputTarget(MASK_OUTPUT)*///?}
				.setOutline(RenderSetup.OutlineProperty.NONE)
				.createRenderSetup()
		);
	}

	private static synchronized void ensureSilhouettePipeline() {
		if (silhouettePipeline != null) {
			return;
		}
		rowDistPipeline = RenderCompat.screenQuad(Stray.id("pipeline/held_item_rowdist"), ROWDIST_SHADER_ID)
			.withBindGroupLayout(BindGroupLayouts.IN_SAMPLER)
			.withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS)
			.withColorTargetState(RenderCompat.opaqueTarget())
			.build();
		silhouettePipeline = RenderCompat.screenQuad(Stray.id("pipeline/held_item_silhouette"), SILHOUETTE_SHADER_ID)
			.withBindGroupLayout(BindGroupLayouts.IN_SAMPLER)
			.withBindGroupLayout(RenderCompat.sampler("RowSampler"))
			.withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS)
			.withColorTargetState(new ColorTargetState(BlendFunction.ENTITY_OUTLINE_BLIT))
			.build();
	}

	private static synchronized void ensureEspBlitPipeline() {
		if (espBlitPipeline != null) {
			return;
		}
		espBlitPipeline = RenderCompat.screenQuad(Stray.id("pipeline/fill_esp_blit"), ESP_BLIT_SHADER_ID)
			.withBindGroupLayout(BindGroupLayouts.IN_SAMPLER)
			.withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
			.build();
	}
}
