package dev.stray.client.item.custom;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.textures.FilterMode;
import dev.stray.Stray;
import dev.stray.client.mixin.customize.SpriteContentsAccessor;
import dev.stray.client.visual.HeldItemShader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.blockentity.SkullBlockRenderer;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.resources.Identifier;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Recolors whole items (/stray customize, Tint). Multiplying a color over the texture would turn a
 * diamond sword tinted red nearly black, so a tinted item is drawn from a greyscale copy of its
 * texture (heads: of their skin): same place in a texture as big as the atlas, so the model's UVs (and the glint made
 * from them) stay as they are, drawn with the game's own item render types.
 */
public final class ItemTint {
	private static final String PREFIX = "item_tint/";
	/** How far a dark texture is brightened at most, so its shading doesn't turn to noise. */
	private static final float MAX_GAIN = 4f;

	private static final Map<Identifier, Grey> GREYS = new HashMap<>();
	private static final Map<List<BakedQuad>, List<BakedQuad>> QUADS = new IdentityHashMap<>();

	private static final Map<Identifier, Optional<Identifier>> SKINS = new HashMap<>();

	/** The color for item models that aren't made of quads (heads, shields...) while one is submitted. */
	private static int model = -1;

	private ItemTint() {
	}

	/** The greyscale copy of one atlas; only the sprites of tinted items are ever written. */
	private static final class Grey extends AbstractTexture {
		final Identifier id;
		final int width;
		final int height;
		final Map<Identifier, SpriteContents> written = new HashMap<>();

		Grey(Identifier id, int width, int height) {
			this.id = id;
			this.width = width;
			this.height = height;
			var device = RenderSystem.getDevice();
			this.texture = device.createTexture("stray item tint", 5, GpuFormat.RGBA8_UNORM, width, height, 1, 1);
			this.textureView = device.createTextureView(this.texture);
			this.sampler = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST);
		}
	}

	/** The same quads, drawn from the greyscale copy of their texture. */
	public static List<BakedQuad> grey(List<BakedQuad> quads) {
		if (quads.isEmpty()) {
			return quads;
		}
		List<BakedQuad> made = QUADS.get(quads);
		if (made != null) {
			return made;
		}
		List<BakedQuad> out = new ArrayList<>(quads.size());
		Map<BakedQuad.MaterialInfo, BakedQuad.MaterialInfo> materials = new IdentityHashMap<>();
		for (BakedQuad quad : quads) {
			out.add(new BakedQuad(quad.position0(), quad.position1(), quad.position2(), quad.position3(),
				quad.packedUV0(), quad.packedUV1(), quad.packedUV2(), quad.packedUV3(), quad.direction(),
				materials.computeIfAbsent(quad.materialInfo(), ItemTint::grey)));
		}
		out = List.copyOf(out);
		QUADS.put(quads, out);
		return out;
	}

	private static BakedQuad.MaterialInfo grey(BakedQuad.MaterialInfo info) {
		Identifier id = write(info.sprite());
		boolean translucent = info.layer() == ChunkSectionLayer.TRANSLUCENT;
		return new BakedQuad.MaterialInfo(info.sprite(), info.layer(),
			translucent ? RenderTypes.itemTranslucent(id) : RenderTypes.itemCutout(id),
			//? if >=26.3 {
			translucent ? RenderTypes.itemTranslucentGlint(id) : RenderTypes.itemCutoutGlint(id),
			translucent ? RenderTypes.itemTranslucentGlintSpecial(id) : RenderTypes.itemCutoutGlintSpecial(id),
			info.tintIndex(), info.shadeDirectionOverride(), info.lightEmission());
			//?} else {
			/*info.tintIndex(), info.shade(), info.lightEmission());*///?}
	}

	/** Puts the sprite into its atlas' greyscale copy and returns that texture. */
	private static Identifier write(TextureAtlasSprite sprite) {
		SpriteContents contents = sprite.contents();
		int width = Math.round(contents.width() / (sprite.getU1() - sprite.getU0()));
		int height = Math.round(contents.height() / (sprite.getV1() - sprite.getV0()));
		Identifier atlas = sprite.atlasLocation();
		Grey grey = GREYS.get(atlas);
		SpriteContents before = grey == null ? null : grey.written.get(contents.name());
		if (grey == null || grey.width != width || grey.height != height || before != null && before != contents) {
			// First use, or the resource packs were reloaded: every sprite may have moved.
			Identifier id = Stray.id(PREFIX + atlas.getNamespace() + "/" + atlas.getPath());
			grey = new Grey(id, width, height);
			QUADS.clear();
			GREYS.put(atlas, grey);
			Minecraft.getInstance().getTextureManager().register(id, grey);
		}
		if (grey.written.put(contents.name(), contents) == null) {
			try (NativeImage image = image(((SpriteContentsAccessor) contents).stray$image(), contents.width(), contents.height(), contents.height())) {
				RenderSystem.getDevice().createCommandEncoder().writeToTexture(grey.getTexture(), image, 0, 0,
					Math.round(sprite.getU0() * width), Math.round(sprite.getV0() * height));
			}
		}
		return grey.id;
	}

	/** While a tinted head is submitted: its render type with a greyscale copy of the skin. */
	public static RenderType skull(RenderType original) {
		Identifier skin = model == -1 || original == null ? null : HeldItemShader.sampler0(original);
		if (skin == null || isGrey(skin)) {
			return original;
		}
		Identifier grey = SKINS.computeIfAbsent(skin, ItemTint::greySkin).orElse(null);
		if (grey == null) {
			return original;
		}
		//? if >=26.3 {
		if (original == SkullBlockRenderer.getPlayerSkinRenderTypeCutout(skin)) {
			return SkullBlockRenderer.getPlayerSkinRenderTypeCutout(grey);
		}
		//?}
		return SkullBlockRenderer.getPlayerSkinRenderType(grey);
	}

	/** Empty when the skin's pixels can't be read: then the tint goes over the skin as it is. */
	private static Optional<Identifier> greySkin(Identifier skin) {
		Minecraft client = Minecraft.getInstance();
		try {
			NativeImage grey;
			if (client.getTextureManager().getTexture(skin) instanceof DynamicTexture texture && texture.getPixels() != null) {
				grey = skinImage(texture.getPixels());
			} else {
				try (InputStream in = client.getResourceManager().open(skin); NativeImage source = NativeImage.read(in)) {
					grey = skinImage(source);
				}
			}
			Identifier id = Stray.id(PREFIX + skin.getNamespace() + "/" + skin.getPath());
			client.getTextureManager().register(id, new DynamicTexture(() -> "stray head tint", grey));
			return Optional.of(id);
		} catch (Exception exception) {
			Stray.LOGGER.debug("No greyscale copy of skin {}", skin, exception);
			return Optional.empty();
		}
	}

	/** Only the head, the top 16 of 64 rows, decides how bright the copy gets. */
	private static NativeImage skinImage(NativeImage skin) {
		return image(skin, skin.getWidth(), skin.getHeight(), Math.min(skin.getHeight(), skin.getWidth() / 4));
	}

	/** The shading alone, the brightest parts of the first {@code rows} near white (of an animated sprite: its first frame). */
	private static NativeImage image(NativeImage source, int width, int height, int rows) {
		int[] shades = new int[256];
		int total = 0;
		for (int y = 0; y < rows; y++) {
			for (int x = 0; x < width; x++) {
				int argb = source.getPixel(x, y);
				if (argb >>> 24 > 25) {
					shades[shade(argb)]++;
					total++;
				}
			}
		}
		// The brightest 5 percent may clip: one white highlight shouldn't keep the rest dark.
		int white = 255;
		for (int above = shades[255]; white > 1 && above <= total / 20; above += shades[white]) {
			white--;
		}
		float gain = Math.min(MAX_GAIN, 255f / white);
		NativeImage out = new NativeImage(width, height, false);
		for (int y = 0; y < height; y++) {
			for (int x = 0; x < width; x++) {
				int argb = source.getPixel(x, y);
				int grey = Math.min(255, Math.round(shade(argb) * gain));
				out.setPixel(x, y, argb & 0xFF000000 | grey * 0x010101);
			}
		}
		return out;
	}

	/** Between brightness and the strongest channel, so strong blues and reds don't go dark. */
	private static int shade(int argb) {
		int r = argb >> 16 & 0xFF;
		int g = argb >> 8 & 0xFF;
		int b = argb & 0xFF;
		return Math.round((Math.max(r, Math.max(g, b)) + 0.299f * r + 0.587f * g + 0.114f * b) / 2f);
	}

	public static boolean isGrey(Identifier texture) {
		return texture != null && Stray.MOD_ID.equals(texture.getNamespace()) && texture.getPath().startsWith(PREFIX);
	}

	public static void beginModel(int argb) {
		model = argb;
	}

	public static void endModel() {
		model = -1;
	}

	/** The color a model is drawn with: the tint of the item it belongs to, else its own. */
	public static int model(int argb) {
		return model == -1 || argb != -1 ? argb : model;
	}
}
