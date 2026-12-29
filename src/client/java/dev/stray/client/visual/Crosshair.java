package dev.stray.client.visual;

import com.mojang.blaze3d.platform.NativeImage;
import dev.stray.Stray;
import dev.stray.client.config.StrayConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;

import java.nio.ByteBuffer;
import java.util.Base64;
import java.util.zip.DataFormatException;
import java.util.zip.Deflater;
import java.util.zip.Inflater;

/**
 * Your own crosshair, drawn pixel by pixel in the crosshair editor, in place of the game's.
 * It is baked into a texture at its real size on screen, so it stays sharp at every GUI scale.
 */
public final class Crosshair {
	public static final int MIN_SIZE = 5;
	public static final int MAX_SIZE = 33;
	public static final int MAX_SCALE = 10;
	public static final int MAX_OUTLINE = 3;
	private static final String CODE = "SX1:";
	private static final int WHITE = 0xFFFFFFFF;

	public static final String[] PRESETS = {"Cross", "Gap", "Dot", "Circle", "T", "Chevron", "Corners"};

	/** A square drawing with an odd side, so it has a middle pixel. Pixels are ARGB; 0 is empty. */
	public record Design(int size, int[] pixels) {
		public int get(int x, int y) {
			return x < 0 || y < 0 || x >= size || y >= size ? 0 : pixels[y * size + x];
		}

		public void set(int x, int y, int argb) {
			if (x >= 0 && y >= 0 && x < size && y < size) {
				pixels[y * size + x] = argb >>> 24 == 0 ? 0 : argb;
			}
		}

		public Design copy() {
			return new Design(size, pixels.clone());
		}

		/** The same drawing on a canvas of another size, around the same middle. */
		public Design resized(int next) {
			Design out = blank(next);
			int shift = (next - size) / 2;
			for (int y = 0; y < size; y++) {
				for (int x = 0; x < size; x++) {
					out.set(x + shift, y + shift, get(x, y));
				}
			}
			return out;
		}

		public boolean same(Design other) {
			return size == other.size && java.util.Arrays.equals(pixels, other.pixels);
		}

		/** The code it is saved and shared as. */
		public String code() {
			ByteBuffer raw = ByteBuffer.allocate(1 + pixels.length * 4);
			raw.put((byte) size);
			for (int pixel : pixels) {
				raw.putInt(pixel);
			}
			Deflater deflater = new Deflater(Deflater.BEST_COMPRESSION);
			deflater.setInput(raw.array());
			deflater.finish();
			byte[] packed = new byte[raw.capacity() + 64];
			int length = deflater.deflate(packed);
			deflater.end();
			return CODE + Base64.getUrlEncoder().withoutPadding().encodeToString(java.util.Arrays.copyOf(packed, length));
		}
	}

	/** One baked look: its texture and what it was made from. */
	private static final class Baked {
		private final Identifier id;
		private String key = "";
		private int side;

		private Baked(String name) {
			id = Stray.id(name);
		}
	}

	private static final Baked NORMAL = new Baked("crosshair");
	private static final Baked ON_MOB = new Baked("crosshair_mob");
	private static Design design;
	private static String loadedCode;
	private static int revision;

	private Crosshair() {
	}

	// ------------------------------------------------------------------ the drawing

	public static Design design() {
		String code = StrayConfig.get().crosshairDesign;
		if (design == null || !code.equals(loadedCode)) {
			Design parsed = parse(code);
			design = parsed == null ? preset(0, WHITE) : parsed;
			loadedCode = code;
			revision++;
		}
		return design;
	}

	/** Shows and stores {@code next}; the config still has to be saved. */
	public static void set(Design next) {
		design = next.copy();
		loadedCode = design.code();
		StrayConfig.get().crosshairDesign = loadedCode;
		revision++;
	}

	/** A drawing from its code, or null when it isn't one. */
	public static Design parse(String code) {
		if (code == null || !code.strip().startsWith(CODE) || code.length() > 8192) {
			return null;
		}
		Inflater inflater = new Inflater();
		try {
			inflater.setInput(Base64.getUrlDecoder().decode(code.strip().substring(CODE.length())));
			byte[] raw = new byte[1 + MAX_SIZE * MAX_SIZE * 4];
			int length = inflater.inflate(raw);
			int size = raw[0];
			if (length < 1 || size < MIN_SIZE || size > MAX_SIZE || size % 2 == 0 || length != 1 + size * size * 4) {
				return null;
			}
			Design out = blank(size);
			ByteBuffer.wrap(raw, 1, length - 1).asIntBuffer().get(out.pixels);
			return out;
		} catch (IllegalArgumentException | DataFormatException e) {
			return null;
		} finally {
			inflater.end();
		}
	}

	public static Design blank(int size) {
		return new Design(size, new int[size * size]);
	}

	/** One of {@link #PRESETS} in one colour. */
	public static Design preset(int index, int argb) {
		Design out = blank(15);
		int c = 7;
		switch (index) {
			case 1 -> {
				for (int i = 3; i <= 6; i++) {
					cross(out, c, i, argb);
				}
			}
			case 2 -> {
				for (int y = -1; y <= 1; y++) {
					for (int x = -1; x <= 1; x++) {
						out.set(c + x, c + y, argb);
					}
				}
			}
			case 3 -> {
				for (int y = -c; y <= c; y++) {
					for (int x = -c; x <= c; x++) {
						if (Math.round(Math.sqrt(x * x + y * y)) == 5) {
							out.set(c + x, c + y, argb);
						}
					}
				}
				out.set(c, c, argb);
			}
			case 4 -> {
				out.set(c, c, argb);
				for (int i = 2; i <= 5; i++) {
					out.set(c - i, c, argb);
					out.set(c + i, c, argb);
					out.set(c, c + i, argb);
				}
			}
			case 5 -> {
				for (int i = 0; i <= 4; i++) {
					out.set(c - i, c + i, argb);
					out.set(c + i, c + i, argb);
				}
			}
			case 6 -> {
				for (int i = 3; i <= 5; i++) {
					for (int side = 0; side < 4; side++) {
						int sx = side % 2 == 0 ? -1 : 1;
						int sy = side < 2 ? -1 : 1;
						out.set(c + sx * i, c + sy * 5, argb);
						out.set(c + sx * 5, c + sy * i, argb);
					}
				}
				out.set(c, c, argb);
			}
			default -> {
				for (int i = 0; i <= 4; i++) {
					cross(out, c, i, argb);
				}
			}
		}
		return out;
	}

	private static void cross(Design out, int c, int i, int argb) {
		out.set(c - i, c, argb);
		out.set(c + i, c, argb);
		out.set(c, c - i, argb);
		out.set(c, c + i, argb);
	}

	// ------------------------------------------------------------------ drawing it

	/** In place of the game's crosshair, in the middle of the screen. */
	public static void draw(GuiGraphicsExtractor graphics) {
		Minecraft client = Minecraft.getInstance();
		StrayConfig config = StrayConfig.get();
		boolean mob = config.crosshairMob && client.crosshairPickEntity instanceof LivingEntity target
			&& target.isAlive() && !(target instanceof ArmorStand);
		draw(graphics, client.getWindow().getWidth() / 2, client.getWindow().getHeight() / 2, mob);
	}

	/** Around the screen pixel ({@code x}, {@code y}); the pose's own scale is undone. */
	public static void draw(GuiGraphicsExtractor graphics, int x, int y, boolean mob) {
		StrayConfig config = StrayConfig.get();
		Baked baked = mob ? ON_MOB : NORMAL;
		bake(baked, mob);
		float pixel = dev.stray.client.render.GuiDraw.pixel();
		int left = x - baked.side / 2;
		int top = y - baked.side / 2;
		graphics.pose().pushMatrix();
		graphics.pose().identity();
		graphics.pose().scale(pixel, pixel);
		graphics.blit(config.crosshairInvert ? RenderPipelines.CROSSHAIR : RenderPipelines.GUI_TEXTURED, baked.id,
			left, top, 0f, 0f, baked.side, baked.side, baked.side, baked.side, WHITE);
		graphics.pose().popMatrix();
	}

	private static void bake(Baked baked, boolean mob) {
		Design from = design();
		StrayConfig config = StrayConfig.get();
		int scale = config.crosshairScale;
		// Inverting has no black, so an outline would do nothing.
		int outline = config.crosshairInvert ? 0 : config.crosshairOutline;
		String key = revision + "/" + scale + "/" + outline + "/" + config.crosshairOutlineColor + "/" + config.crosshairOpacity + "/"
			+ config.crosshairInvert + "/" + (mob ? config.crosshairMobColor : 0);
		if (key.equals(baked.key)) {
			return;
		}
		int side = from.size * scale + outline * 2;
		NativeImage image = new NativeImage(side, side, true);
		for (int y = 0; y < side; y++) {
			for (int x = 0; x < side; x++) {
				int argb = from.get(Math.floorDiv(x - outline, scale), Math.floorDiv(y - outline, scale));
				if (argb != 0 && mob) {
					argb = argb & 0xFF000000 | config.crosshairMobColor & 0xFFFFFF;
				} else if (argb == 0 && outline > 0 && near(from, x - outline, y - outline, scale, outline)) {
					argb = config.crosshairOutlineColor;
				}
				image.setPixel(x, y, finish(argb, config.crosshairOpacity, config.crosshairInvert));
			}
		}
		// Registering an id again frees the texture it had.
		Minecraft.getInstance().getTextureManager().register(baked.id, new DynamicTexture(() -> "stray-crosshair", image));
		baked.side = side;
		baked.key = key;
	}

	/** Whether a drawn pixel is within {@code reach} screen pixels. */
	private static boolean near(Design from, int x, int y, int scale, int reach) {
		for (int dy = -reach; dy <= reach; dy++) {
			for (int dx = -reach; dx <= reach; dx++) {
				if (from.get(Math.floorDiv(x + dx, scale), Math.floorDiv(y + dy, scale)) != 0) {
					return true;
				}
			}
		}
		return false;
	}

	private static int finish(int argb, float opacity, boolean invert) {
		float alpha = (argb >>> 24) / 255f * opacity;
		if (alpha <= 0f) {
			return 0;
		}
		if (!invert) {
			return Math.round(alpha * 255f) << 24 | argb & 0xFFFFFF;
		}
		// The inverting blend takes its strength from the colour, not from the alpha.
		int r = Math.round((argb >> 16 & 0xFF) * alpha);
		int g = Math.round((argb >> 8 & 0xFF) * alpha);
		int b = Math.round((argb & 0xFF) * alpha);
		return 0xFF000000 | r << 16 | g << 8 | b;
	}
}
