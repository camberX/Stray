package dev.stray.client.render.overlay.window;

import com.mojang.blaze3d.platform.NativeImage;
import dev.stray.client.render.overlay.Canvas;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
import org.joml.Matrix3x2fStack;
import org.joml.Vector2f;
import org.lwjgl.BufferUtils;
import org.lwjgl.stb.STBImage;
import org.lwjgl.stb.STBTTAlignedQuad;
import org.lwjgl.stb.STBTTPackContext;
import org.lwjgl.stb.STBTTPackedchar;
import org.lwjgl.system.MemoryStack;

import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.FloatBuffer;
import java.nio.IntBuffer;
import java.util.HashMap;
import java.util.Map;

import static org.lwjgl.opengl.GL33C.*;
import static org.lwjgl.stb.STBTruetype.*;

/**
 * The overlay window's own little 2D renderer (GL 3.3 core in its own context, so it works
 * whether the game itself runs on OpenGL or Vulkan). Textures it needs (checkmarks, player
 * skins) are copied in from the CPU side. Premultiplied alpha, since compositors expect that.
 */
final class OverlayGl implements Canvas {
	private static final int FLOATS = 8;
	private static final int MAX_VERTS = 6 * 4096;
	/** The font texture's side, and the pixels an em takes in it. */
	private static final int ATLAS = 1024;
	private static final float ATLAS_EM = 48f;
	/** GUI units per em: close to the game font's size. */
	private static final float TEXT_EM = 9.5f;
	private static final float BASELINE = 7f;
	private static final int FIRST = 32;
	private static final int COUNT = 224;

	private int program;
	private int vao;
	private int vbo;
	private int uScreen;
	private int uMode;
	private int uScreenSize;
	private int uRr;
	private int uRp;
	private int samplerNearest;
	private int samplerLinear;
	private final FloatBuffer verts = BufferUtils.createFloatBuffer(MAX_VERTS * FLOATS);
	private int count;
	private int mode = -1;
	private int texture;
	private boolean linear;
	private final Matrix3x2fStack pose = new Matrix3x2fStack(32);
	private final Map<Identifier, Integer> own = new HashMap<>();
	/** Skin copies: which game texture object each was made from, so a newly downloaded skin replaces it. */
	private final Map<Identifier, Object> sources = new HashMap<>();
	private final Map<Identifier, Long> retryAt = new HashMap<>();
	private int fontTexture;
	private STBTTPackedchar.Buffer chars;

	private final Vector2f tmp = new Vector2f();

	void init() {
		String vs = """
			#version 330 core
			layout(location = 0) in vec2 pos;
			layout(location = 1) in vec2 uv;
			layout(location = 2) in vec4 col;
			uniform vec2 screen;
			out vec2 vUv;
			out vec4 vCol;
			void main() {
				vUv = uv;
				vCol = col;
				gl_Position = vec4(pos.x / screen.x * 2.0 - 1.0, 1.0 - pos.y / screen.y * 2.0, 0.0, 1.0);
			}
			""";
		String fs = """
			#version 330 core
			in vec2 vUv;
			in vec4 vCol;
			uniform sampler2D tex;
			uniform int mode;
			uniform vec2 screenSize;
			uniform vec4 rr;
			uniform vec3 rp;
			out vec4 outColor;
			void main() {
				vec4 c = vCol;
				if (mode == 1) {
					vec4 t = texture(tex, vUv);
					c *= t;
				} else if (mode == 2) {
					c.a *= texture(tex, vUv).r;
				} else if (mode == 3) {
					// Rounded rect by distance: rr = centre and half size, rp = radius, feather, ring width.
					vec2 p = vec2(gl_FragCoord.x, screenSize.y - gl_FragCoord.y) - rr.xy;
					vec2 q = abs(p) - rr.zw + rp.x;
					float d = length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - rp.x;
					float a = rp.z > 0.0 ? clamp(rp.z - abs(d + rp.z * 0.5) + 0.5 - rp.z * 0.5, 0.0, 1.0) : clamp(0.5 - d / rp.y, 0.0, 1.0);
					c.a *= a;
				}
				outColor = vec4(c.rgb * c.a, c.a);
			}
			""";
		program = glCreateProgram();
		int v = shader(GL_VERTEX_SHADER, vs);
		int f = shader(GL_FRAGMENT_SHADER, fs);
		glAttachShader(program, v);
		glAttachShader(program, f);
		glLinkProgram(program);
		if (glGetProgrami(program, GL_LINK_STATUS) == 0) {
			throw new IllegalStateException("overlay shader link: " + glGetProgramInfoLog(program));
		}
		glDeleteShader(v);
		glDeleteShader(f);
		uScreen = glGetUniformLocation(program, "screen");
		uMode = glGetUniformLocation(program, "mode");
		uScreenSize = glGetUniformLocation(program, "screenSize");
		uRr = glGetUniformLocation(program, "rr");
		uRp = glGetUniformLocation(program, "rp");
		vao = glGenVertexArrays();
		vbo = glGenBuffers();
		glBindVertexArray(vao);
		glBindBuffer(GL_ARRAY_BUFFER, vbo);
		glBufferData(GL_ARRAY_BUFFER, (long) MAX_VERTS * FLOATS * 4, GL_STREAM_DRAW);
		glVertexAttribPointer(0, 2, GL_FLOAT, false, FLOATS * 4, 0);
		glVertexAttribPointer(1, 2, GL_FLOAT, false, FLOATS * 4, 8);
		glVertexAttribPointer(2, 4, GL_FLOAT, false, FLOATS * 4, 16);
		glEnableVertexAttribArray(0);
		glEnableVertexAttribArray(1);
		glEnableVertexAttribArray(2);
		samplerNearest = sampler(GL_NEAREST, GL_NEAREST);
		samplerLinear = sampler(GL_LINEAR_MIPMAP_LINEAR, GL_LINEAR);
		glUseProgram(program);
		glUniform1i(glGetUniformLocation(program, "tex"), 0);
		bakeFont();
	}

	private static int sampler(int min, int mag) {
		int s = glGenSamplers();
		glSamplerParameteri(s, GL_TEXTURE_MIN_FILTER, min);
		glSamplerParameteri(s, GL_TEXTURE_MAG_FILTER, mag);
		glSamplerParameteri(s, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE);
		glSamplerParameteri(s, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE);
		return s;
	}

	private static int shader(int type, String source) {
		int id = glCreateShader(type);
		glShaderSource(id, source);
		glCompileShader(id);
		if (glGetShaderi(id, GL_COMPILE_STATUS) == 0) {
			throw new IllegalStateException("overlay shader: " + glGetShaderInfoLog(id));
		}
		return id;
	}

	private static ByteBuffer resource(String path) throws IOException {
		try (InputStream in = OverlayGl.class.getResourceAsStream(path)) {
			if (in == null) {
				throw new IllegalStateException("missing " + path);
			}
			return buffer(in);
		}
	}

	private static ByteBuffer buffer(InputStream in) throws IOException {
		byte[] bytes = in.readAllBytes();
		return BufferUtils.createByteBuffer(bytes.length).put(bytes).flip();
	}

	private void bakeFont() {
		try {
			ByteBuffer ttf = resource("/assets/stray/font/googlesansflex_medium.ttf");
			ByteBuffer bitmap = BufferUtils.createByteBuffer(ATLAS * ATLAS);
			chars = STBTTPackedchar.malloc(COUNT);
			try (STBTTPackContext pack = STBTTPackContext.malloc()) {
				stbtt_PackBegin(pack, bitmap, ATLAS, ATLAS, 0, 2, 0L);
				stbtt_PackSetOversampling(pack, 2, 2);
				stbtt_PackFontRange(pack, ttf, 0, ATLAS_EM, FIRST, chars);
				stbtt_PackEnd(pack);
			}
			fontTexture = glGenTextures();
			glBindTexture(GL_TEXTURE_2D, fontTexture);
			glPixelStorei(GL_UNPACK_ALIGNMENT, 1);
			glTexImage2D(GL_TEXTURE_2D, 0, GL_R8, ATLAS, ATLAS, 0, GL_RED, GL_UNSIGNED_BYTE, bitmap);
			glGenerateMipmap(GL_TEXTURE_2D);
		} catch (Exception e) {
			chars = null;
		}
	}

	/** A texture of ours (checkmarks) or a copy of one of the game's (skins). */
	private int textureFor(Identifier id) {
		int known = own.getOrDefault(id, -1);
		if ("stray".equals(id.getNamespace())) {
			if (known >= 0) {
				return known;
			}
			int tex = 0;
			try {
				tex = upload(resource("/assets/stray/" + id.getPath()));
			} catch (Exception ignored) {
			}
			own.put(id, tex);
			return tex;
		}
		AbstractTexture texture;
		try {
			texture = Minecraft.getInstance().getTextureManager().getTexture(id);
		} catch (RuntimeException e) {
			texture = null;
		}
		// 0 is one that couldn't be read, tried again after a while.
		long now = System.currentTimeMillis();
		if (known >= 0 && sources.get(id) == texture && (known > 0 || now < retryAt.getOrDefault(id, 0L))) {
			return known;
		}
		int tex = 0;
		try {
			if (texture instanceof DynamicTexture dynamic && dynamic.getPixels() != null) {
				tex = upload(dynamic.getPixels());
			} else {
				try (InputStream in = Minecraft.getInstance().getResourceManager().open(id)) {
					tex = upload(buffer(in));
				}
			}
		} catch (Exception ignored) {
		}
		if (known > 0) {
			glDeleteTextures(known);
		}
		own.put(id, tex);
		sources.put(id, texture);
		retryAt.put(id, now + 1000L);
		return tex;
	}

	private static int upload(ByteBuffer png) {
		try (MemoryStack stack = MemoryStack.stackPush()) {
			IntBuffer w = stack.mallocInt(1);
			IntBuffer h = stack.mallocInt(1);
			IntBuffer c = stack.mallocInt(1);
			ByteBuffer pixels = STBImage.stbi_load_from_memory(png, w, h, c, 4);
			if (pixels == null) {
				return 0;
			}
			int tex = upload(pixels, w.get(0), h.get(0));
			STBImage.stbi_image_free(pixels);
			return tex;
		}
	}

	private static int upload(NativeImage image) {
		int w = image.getWidth();
		int h = image.getHeight();
		// ABGR ints are R, G, B, A bytes in little-endian memory: plain RGBA.
		ByteBuffer buf = BufferUtils.createByteBuffer(w * h * 4);
		buf.asIntBuffer().put(image.getPixelsABGR());
		return upload(buf, w, h);
	}

	private static int upload(ByteBuffer rgba, int w, int h) {
		int tex = glGenTextures();
		glBindTexture(GL_TEXTURE_2D, tex);
		glPixelStorei(GL_UNPACK_ALIGNMENT, 4);
		glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA8, w, h, 0, GL_RGBA, GL_UNSIGNED_BYTE, rgba);
		glGenerateMipmap(GL_TEXTURE_2D);
		return tex;
	}

	void begin(int width, int height, float scale) {

		glViewport(0, 0, width, height);
		glDisable(GL_DEPTH_TEST);
		glDisable(GL_CULL_FACE);
		glDisable(GL_SCISSOR_TEST);
		glEnable(GL_BLEND);
		glBlendFunc(GL_ONE, GL_ONE_MINUS_SRC_ALPHA);
		glClearColor(0f, 0f, 0f, 0f);
		glClear(GL_COLOR_BUFFER_BIT);
		glUseProgram(program);
		glUniform2f(uScreen, width, height);
		glUniform2f(uScreenSize, width, height);
		glBindVertexArray(vao);
		glBindBuffer(GL_ARRAY_BUFFER, vbo);
		glActiveTexture(GL_TEXTURE0);
		pose.clear();
		pose.scale(scale);
		mode = -1;
		count = 0;
	}

	private void state(int newMode, int tex, boolean lin) {
		if (newMode != mode || tex != texture || lin != linear || count + 6 > MAX_VERTS) {
			flush();
			mode = newMode;
			texture = tex;
			linear = lin;
		}
	}

	/** Draws what is still waiting: at the end of a frame, or when the state changes. */
	void flush() {
		if (count == 0) {
			return;
		}
		verts.flip();
		glBufferSubData(GL_ARRAY_BUFFER, 0, verts);
		glUniform1i(uMode, mode);
		if (mode != 0) {
			glBindTexture(GL_TEXTURE_2D, texture);
			glBindSampler(0, linear ? samplerLinear : samplerNearest);
		}
		glDrawArrays(GL_TRIANGLES, 0, count);
		verts.clear();
		count = 0;
	}

	private void vertex(float x, float y, float u, float v, int argb) {
		pose.transformPosition(x, y, tmp);
		verts.put(tmp.x).put(tmp.y).put(u).put(v)
			.put(((argb >> 16) & 0xFF) / 255f).put(((argb >> 8) & 0xFF) / 255f).put((argb & 0xFF) / 255f).put((argb >>> 24) / 255f);
		count++;
	}

	private void quad(float x0, float y0, float x1, float y1, float u0, float v0, float u1, float v1, int argb) {
		vertex(x0, y0, u0, v0, argb);
		vertex(x0, y1, u0, v1, argb);
		vertex(x1, y1, u1, v1, argb);
		vertex(x0, y0, u0, v0, argb);
		vertex(x1, y1, u1, v1, argb);
		vertex(x1, y0, u1, v0, argb);
	}

	@Override
	public void push() {
		pose.pushMatrix();
	}

	@Override
	public void pop() {
		pose.popMatrix();
	}

	@Override
	public void translate(float x, float y) {
		pose.translate(x, y);
	}

	@Override
	public void scale(float s) {
		pose.scale(s);
	}

	@Override
	public void rotate(float radians) {
		pose.rotate(radians);
	}

	@Override
	public void fill(float x, float y, float w, float h, int argb) {
		if (w <= 0 || h <= 0 || (argb >>> 24) == 0) {
			return;
		}
		state(0, 0, false);
		quad(x, y, x + w, y + h, 0, 0, 0, 0, argb);
	}

	/** One rounded-rect pass (its own draw call; a map panel needs three). */
	private void rounded(float x, float y, float w, float h, float radius, float feather, float ring, int argb) {
		if ((argb >>> 24) == 0 || w <= 0 || h <= 0) {
			return;
		}
		flush();
		Vector2f a = pose.transformPosition(x, y, new Vector2f());
		Vector2f b = pose.transformPosition(x + w, y + h, new Vector2f());
		float scale = Math.abs(b.x - a.x) / w;
		float hw = Math.abs(b.x - a.x) * 0.5f;
		float hh = Math.abs(b.y - a.y) * 0.5f;
		float cx = (a.x + b.x) * 0.5f;
		float cy = (a.y + b.y) * 0.5f;
		float r = Math.min(radius * scale, Math.min(hw, hh));
		float f = Math.max(1f, feather * scale);
		glUniform4f(uRr, cx, cy, hw, hh);
		glUniform3f(uRp, r, f, ring);
		mode = 3;
		float pad = f + 2f;
		pose.pushMatrix();
		pose.identity();
		quad(cx - hw - pad, cy - hh - pad, cx + hw + pad, cy + hh + pad, 0, 0, 0, 0, argb);
		pose.popMatrix();
		flush();
		mode = -1;
	}

	@Override
	public void panel(float x, float y, float w, float h, float radius, int fill, int edge) {
		// Shadow's look: a soft shadow under it, the translucent black, a 1 px hairline edge.
		rounded(x, y + 1.5f, w, h, radius, 10f, 0f, 0x60000000);
		// No frosted blur behind it out here, so it needs to be more solid to read the same.
		int alpha = Math.max(fill >>> 24, 0xE6);
		rounded(x, y, w, h, radius, 0.01f, 0f, (alpha << 24) | (fill & 0xFFFFFF));
		rounded(x, y, w, h, radius, 0.01f, 1f, edge);
	}

	@Override
	public void texture(Identifier id, float x, float y, float w, float h, float u, float v, float regionW, float regionH, float texW, float texH, int tint) {
		int tex = textureFor(id);
		if (tex == 0) {
			return;
		}
		boolean lin = "stray".equals(id.getNamespace()) && regionW > 16;
		state(1, tex, lin);
		quad(x, y, x + w, y + h, u / texW, v / texH, (u + regionW) / texW, (v + regionH) / texH, tint);
	}

	@Override
	public void line(float x0, float y0, float x1, float y1, float width, int argb) {
		float dx = x1 - x0;
		float dy = y1 - y0;
		float len = (float) Math.sqrt(dx * dx + dy * dy);
		if (len < 1.0E-4f) {
			return;
		}
		float nx = -dy / len * width * 0.5f;
		float ny = dx / len * width * 0.5f;
		state(0, 0, false);
		vertex(x0 + nx, y0 + ny, 0, 0, argb);
		vertex(x0 - nx, y0 - ny, 0, 0, argb);
		vertex(x1 - nx, y1 - ny, 0, 0, argb);
		vertex(x0 + nx, y0 + ny, 0, 0, argb);
		vertex(x1 - nx, y1 - ny, 0, 0, argb);
		vertex(x1 + nx, y1 + ny, 0, 0, argb);
	}

	@Override
	public void text(String text, float x, float y, int argb, boolean shadow) {
		if (shadow) {
			int dark = (argb & 0xFF000000) | ((argb & 0xFCFCFC) >> 2);
			glyphs(text, x + 0.75f, y + 0.75f, dark, true);
		}
		glyphs(text, x, y, argb, false);
	}

	private void glyphs(String text, float x, float y, int argb, boolean shadow) {
		if (chars == null || text == null) {
			return;
		}
		state(2, fontTexture, true);
		float s = TEXT_EM / ATLAS_EM;
		pose.pushMatrix();
		pose.translate(x, y);
		pose.scale(s);
		int color = argb;
		try (MemoryStack stack = MemoryStack.stackPush()) {
			FloatBuffer px = stack.floats(0f);
			// Baseline where the game font has it (7 units down), so text sits like vanilla text.
			FloatBuffer py = stack.floats(BASELINE / s);
			STBTTAlignedQuad q = STBTTAlignedQuad.malloc(stack);
			for (int i = 0; i < text.length(); i++) {
				char ch = text.charAt(i);
				if (ch == '§' && i + 1 < text.length()) {
					char format = Character.toLowerCase(text.charAt(++i));
					int code = "0123456789abcdef".indexOf(format);
					if (code >= 0) {
						color = (argb & 0xFF000000) | (shadow ? (CODES[code] & 0xFCFCFC) >> 2 : CODES[code]);
					} else if (format == 'r') {
						color = argb;
					}
					continue;
				}
				stbtt_GetPackedQuad(chars, ATLAS, ATLAS, glyph(ch), px, py, q, false);
				if (count + 6 > MAX_VERTS) {
					flush();
				}
				quad(q.x0(), q.y0(), q.x1(), q.y1(), q.s0(), q.t0(), q.s1(), q.t1(), color);
			}
		}
		pose.popMatrix();
	}

	/** The character's place in the baked font: a question mark for one it doesn't have. */
	private static int glyph(char ch) {
		int index = ch - FIRST;
		return index >= 0 && index < COUNT ? index : '?' - FIRST;
	}

	/** Needs no GL context, so the game thread can ask while it records a frame. */
	@Override
	public float width(String text) {
		if (chars == null || text == null) {
			return 0f;
		}
		float w = 0f;
		for (int i = 0; i < text.length(); i++) {
			char ch = text.charAt(i);
			if (ch == '§') {
				i++;
			} else {
				w += chars.get(glyph(ch)).xadvance();
			}
		}
		return w * TEXT_EM / ATLAS_EM;
	}
}
