package dev.stray.client.ui;

import com.mojang.blaze3d.platform.NativeImage;
import dev.stray.Stray;
import dev.stray.client.render.GuiDraw;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
import org.joml.Matrix3x2f;
import org.joml.Vector2f;
import org.lwjgl.BufferUtils;
import org.lwjgl.PointerBuffer;
import org.lwjgl.util.freetype.FT_Bitmap;
import org.lwjgl.util.freetype.FT_Face;
import org.lwjgl.util.freetype.FT_GlyphSlot;
import org.lwjgl.util.freetype.FreeType;
import org.lwjgl.system.MemoryStack;

import java.io.InputStream;
import java.nio.ByteBuffer;
import java.util.HashMap;
import java.util.Map;

/**
 * uid?'s 9 px text the way a desktop draws it: FreeType with the font's own hinting at the
 * exact pixel size, whole-pixel advances, every glyph placed on a whole screen pixel and
 * sampled 1:1, instead of the game's font path (unhinted fractional advances, smoothed atlas).
 */
public final class UidText {
	private static final int ATLAS = 1024;
	/** Light text on dark looks thin without a little gamma, as browsers also apply. */
	private static final float GAMMA = 1.3f;
	private static final int[] LUT = new int[256];
	private static long library;
	private static final Face[] FACES = new Face[2];
	private static boolean failed;

	static {
		for (int i = 0; i < 256; i++) {
			LUT[i] = Math.round((float) Math.pow(i / 255.0, 1.0 / GAMMA) * 255f);
		}
	}

	private record Glyph(int u, int v, int w, int h, int left, int top, int advance) {
	}

	private static final class Face {
		ByteBuffer data;
		FT_Face face;
		final Map<Integer, Atlas> sizes = new HashMap<>();
	}

	private static final class Atlas {
		int px;
		int face;
		Identifier id;
		NativeImage image;
		DynamicTexture texture;
		int penX = 1;
		int penY = 1;
		int rowH;
		boolean dirty;
		final Map<Integer, Glyph> glyphs = new HashMap<>();
	}

	private UidText() {
	}

	/** Usable at all (FreeType and the fonts loaded). */
	public static boolean ready() {
		if (!failed && library == 0L) {
			failed = !load();
		}
		return !failed;
	}

	private static boolean load() {
		try (MemoryStack stack = MemoryStack.stackPush()) {
			PointerBuffer lib = stack.mallocPointer(1);
			if (FreeType.FT_Init_FreeType(lib) != 0) {
				return false;
			}
			library = lib.get(0);
			String[] files = {"googlesansflex_medium.ttf", "googlesansflex_bold.ttf"};
			for (int i = 0; i < files.length; i++) {
				Face f = new Face();
				try (InputStream in = UidText.class.getResourceAsStream("/assets/stray/font/" + files[i])) {
					byte[] bytes = in.readAllBytes();
					f.data = BufferUtils.createByteBuffer(bytes.length);
					f.data.put(bytes).flip();
				}
				PointerBuffer facePtr = stack.mallocPointer(1);
				if (FreeType.FT_New_Memory_Face(library, f.data, 0L, facePtr) != 0) {
					return false;
				}
				f.face = FT_Face.create(facePtr.get(0));
				FACES[i] = f;
			}
			return true;
		} catch (Throwable t) {
			return false;
		}
	}

	/** Which face a family uses. The families are Google Sans Flex: 30 body, 31 small, 32 title, 33 bold. */
	private static int face(int family) {
		return family == 33 ? 1 : 0;
	}

	/**
	 * The family's size in units, a touch larger than Shadow's fonts in the game (sizes are line
	 * heights, ascender to descender, not em sizes).
	 */
	private static float em(int family) {
		float height = family == 31 ? 6.25f : family == 32 ? 9f : 7.5f;
		FT_Face f = FACES[face(family)].face;
		return height * f.units_per_EM() / Math.max(1f, f.ascender() - f.descender());
	}

	private static Atlas atlas(int family, double scale) {
		int face = face(family);
		Face f = FACES[face];
		int px = Math.max(6, (int) Math.round(em(family) * scale));
		Atlas a = f.sizes.get(px);
		if (a == null) {
			a = new Atlas();
			a.px = px;
			FreeType.FT_Set_Pixel_Sizes(f.face, 0, px);
			a.image = new NativeImage(ATLAS, ATLAS, true);
			a.id = Stray.id("dynamic/uid_text_" + face + "_" + px);
			a.face = face;
			a.texture = new DynamicTexture(() -> "Stray uid text", a.image);
			Minecraft.getInstance().getTextureManager().register(a.id, a.texture);
			f.sizes.put(px, a);
		}
		return a;
	}

	private static Glyph glyph(int family, Atlas a, int codepoint) {
		Glyph g = a.glyphs.get(codepoint);
		if (g == null) {
			g = rasterize(family, a, codepoint);
			a.glyphs.put(codepoint, g);
		}
		return g;
	}

	private static Glyph rasterize(int family, Atlas a, int codepoint) {
		FT_Face face = FACES[a.face].face;
		FreeType.FT_Set_Pixel_Sizes(face, 0, a.px);
		int index = FreeType.FT_Get_Char_Index(face, codepoint);
		// FT_LOAD_RENDER with the default (full) hinting: DejaVu's own bytecode hints.
		if (index == 0 || FreeType.FT_Load_Glyph(face, index, FreeType.FT_LOAD_RENDER) != 0) {
			return new Glyph(0, 0, 0, 0, 0, 0, (int) Math.round(a.px * 0.32));
		}
		FT_GlyphSlot slot = face.glyph();
		FT_Bitmap bitmap = slot.bitmap();
		int w = bitmap.width();
		int h = bitmap.rows();
		int advance = (int) Math.round(slot.advance().x() / 64.0);
		if (family == 31 && codepoint == ' ') {
			// Hinting rounds the small font's space down, which left words touching at low GUI scales.
			advance = Math.max(advance, Math.round(a.px * 0.3f));
		}
		if (w == 0 || h == 0) {
			return new Glyph(0, 0, 0, 0, 0, 0, advance);
		}
		if (a.penX + w + 1 > ATLAS) {
			a.penX = 1;
			a.penY += a.rowH + 1;
			a.rowH = 0;
		}
		if (a.penY + h + 1 > ATLAS) {
			// Full (never with menu text); start over rather than draw garbage.
			a.glyphs.clear();
			a.penX = 1;
			a.penY = 1;
			a.rowH = 0;
		}
		int pitch = bitmap.pitch();
		ByteBuffer buf = bitmap.buffer(Math.abs(pitch) * h);
		for (int y = 0; y < h; y++) {
			for (int x = 0; x < w; x++) {
				int alpha = LUT[buf.get(y * pitch + x) & 0xFF];
				// ABGR: white with the coverage as alpha (tinted by the draw colour).
				a.image.setPixelABGR(a.penX + x, a.penY + y, (alpha << 24) | 0xFFFFFF);
			}
		}
		Glyph g = new Glyph(a.penX, a.penY, w, h, slot.bitmap_left(), slot.bitmap_top(), advance);
		a.penX += w + 1;
		a.rowH = Math.max(a.rowH, h);
		a.dirty = true;
		return g;
	}

	/** True when the family's face has every character of {@code text} (else draw it the game's way). */
	public static boolean covers(int family, String text) {
		if (!ready() || text == null) {
			return false;
		}
		FT_Face face = FACES[face(family)].face;
		for (int i = 0; i < text.length(); ) {
			int cp = text.codePointAt(i);
			i += Character.charCount(cp);
			if (cp != ' ' && FreeType.FT_Get_Char_Index(face, cp) == 0) {
				return false;
			}
		}
		return true;
	}

	/** Width in units of {@code scale} screen pixels. */
	public static float width(int family, String text, double scale) {
		if (text == null || text.isEmpty() || !ready()) {
			return 0f;
		}
		Atlas a = atlas(family, scale);
		int px = 0;
		for (int i = 0; i < text.length(); ) {
			int cp = text.codePointAt(i);
			i += Character.charCount(cp);
			px += glyph(family, a, cp).advance;
		}
		return (float) (px / scale);
	}

	/**
	 * Draws with the capitals centred on {@code midY} (pose units), rasterized for {@code scale}
	 * screen pixels per pose unit: the Panels menu's text, sharp at any menu scale.
	 */
	public static void drawMid(GuiGraphicsExtractor graphics, int family, String text, float x, float midY, int color, double scale) {
		if (text == null || text.isEmpty() || !ready()) {
			return;
		}
		Atlas a = atlas(family, scale);
		double gui = Minecraft.getInstance().getWindow().getGuiScale();
		Vector2f origin = graphics.pose().transformPosition(x, midY, new Vector2f());
		int cap = glyph(family, a, 'H').top;
		emit(graphics, family, a, text, (int) Math.round(origin.x * gui), (int) Math.round(origin.y * gui + cap / 2.0), color, gui);
	}

	private static void emit(GuiGraphicsExtractor graphics, int family, Atlas a, String text, int penX, int baseline, int color, double gui) {
		// Collect first so newly rasterized glyphs are uploaded before they're drawn.
		Glyph[] glyphs = new Glyph[text.codePointCount(0, text.length())];
		int k = 0;
		for (int i = 0; i < text.length(); ) {
			int cp = text.codePointAt(i);
			i += Character.charCount(cp);
			glyphs[k++] = glyph(family, a, cp);
		}
		if (a.dirty) {
			a.texture.upload();
			a.dirty = false;
		}
		// The whole string as one GUI element: a blit per glyph made every glyph its own element,
		// and each new element is checked for overlap against the ones already placed, so a menu
		// full of text cost hundreds of FPS.
		float inv = (float) (1.0 / gui);
		Matrix3x2f pose = new Matrix3x2f().scale(inv, inv);
		int count = 0;
		for (Glyph g : glyphs) {
			if (g.w > 0) {
				count++;
			}
		}
		if (count == 0) {
			return;
		}
		float[] quads = new float[count * 8];
		int q = 0;
		for (Glyph g : glyphs) {
			if (g.w > 0) {
				int gx = penX + g.left;
				int gy = baseline - g.top;
				quads[q++] = gx;
				quads[q++] = gy;
				quads[q++] = gx + g.w;
				quads[q++] = gy + g.h;
				quads[q++] = g.u / (float) ATLAS;
				quads[q++] = g.v / (float) ATLAS;
				quads[q++] = (g.u + g.w) / (float) ATLAS;
				quads[q++] = (g.v + g.h) / (float) ATLAS;
			}
			penX += g.advance;
		}
		GuiDraw.quads(graphics, a.id, pose, quads, count, color);
	}
}
