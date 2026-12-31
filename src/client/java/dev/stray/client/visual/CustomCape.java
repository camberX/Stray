package dev.stray.client.visual;

import com.mojang.blaze3d.platform.NativeImage;
import dev.stray.Stray;
import dev.stray.client.config.StrayConfig;
import dev.stray.client.ui.CapeCreatorScreen;
import dev.stray.client.util.Chat;
import dev.stray.client.util.FilePicker;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.core.ClientAsset;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;
import net.minecraft.world.entity.player.PlayerSkin;

import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;

public final class CustomCape {
	public enum Status {
		EMPTY, LOADING, READY, ERROR
	}

	private static final Identifier TEXTURE_ID = Stray.id("cape");
	private static final int MAX_BYTES = 2 * 1024 * 1024;
	/** Room under the 2 MB the site and other players accept. */
	private static final int PUBLISH_MAX_BYTES = MAX_BYTES - 64 * 1024;
	private static final int MAX_SRC = 4096;
	private static final HttpClient HTTP = HttpClient.newBuilder()
		.followRedirects(HttpClient.Redirect.NORMAL)
		.connectTimeout(Duration.ofSeconds(8))
		.build();

	private static volatile Status status = Status.EMPTY;
	private static volatile String error = "";
	private static volatile ClientAsset.Texture asset;
	private static volatile CapeAnimation animation;
	private static volatile int texW;
	private static volatile int texH;
	private static volatile int srcW;
	private static volatile int srcH;
	private static volatile boolean fitted;
	private static volatile boolean cropped;
	private static volatile byte[] lastPng = new byte[0];
	private static volatile boolean picking;
	private static int generation;

	private CustomCape() {
	}

	public static void init() {
		StrayConfig config = StrayConfig.get();
		if (config.capePath != null && !config.capePath.isBlank()) {
			try {
				loadPath(Path.of(config.capePath), false);
				return;
			} catch (RuntimeException exception) {
				// A path this system can't use (a config copied from Windows to Linux): skip it.
				Stray.LOGGER.warn("Custom cape: can't use the saved path {}", config.capePath, exception);
			}
		}
		if (config.capeUrl != null && !config.capeUrl.isBlank()) {
			loadUrl(config.capeUrl, false, false);
		}
	}

	public static Status status() {
		return status;
	}

	public static boolean picking() {
		return picking;
	}

	public static String error() {
		return error;
	}

	public static String statusLabel() {
		if (picking) {
			return "Selecting…";
		}
		return switch (status) {
			case EMPTY -> "No cape";
			case LOADING -> "Loading…";
			case READY -> cropped ? "Cropped " + srcW + "×" + srcH : fitted ? "Fitted " + srcW + "×" + srcH : "Template " + srcW + "×" + srcH;
			case ERROR -> error.isBlank() ? "Failed" : error;
		};
	}

	public static Identifier textureId() {
		return asset == null ? null : TEXTURE_ID;
	}

	public static int width() {
		return texW;
	}

	public static int height() {
		return texH;
	}

	public static boolean ready() {
		return status == Status.READY && asset != null;
	}

	public static byte[] png() {
		return lastPng;
	}

	public static PlayerSkin patch(PlayerSkin skin) {
		if (skin == null || !ready()) {
			return skin;
		}
		return new PlayerSkin(skin.body(), asset, skin.elytra(), skin.model(), skin.secure());
	}

	/** Your cape is being drawn: moves it on when it's an animated one. */
	static void seen() {
		CapeAnimation playing = animation;
		if (playing != null) {
			playing.seen();
		}
	}

	public static void applyUrl(String url) {
		if (!ShopCape.allowed()) {
			fail("uuid not whitelisted");
			return;
		}
		loadUrl(url, true, true);
	}

	public static void pickLocal() {
		pickFile(false);
	}

	public static void pickCreate() {
		pickFile(true);
	}

	/**
	 * Wears the picked part of an image.
	 *
	 * @param source the image as a PNG; for a GIF its first frame
	 * @param gif the whole GIF, or null for a still image
	 */
	public static void applyCrop(byte[] source, CapeCrop crop, byte[] gif) {
		if (!ShopCape.allowed()) {
			fail("uuid not whitelisted");
			return;
		}
		if (source == null || crop == null) {
			fail("Bad crop");
			return;
		}
		int gen = ++generation;
		status = Status.LOADING;
		error = "";
		Util.nonCriticalIoPool().execute(() -> {
			if (gif != null) {
				bakeGif(gen, gif, crop);
				return;
			}
			NativeImage image;
			try {
				image = NativeImage.read(source);
			} catch (Exception exception) {
				failOn(gen, "Bad image");
				return;
			}
			int originalW = image.getWidth();
			int originalH = image.getHeight();
			crop.clamp(originalW, originalH);
			NativeImage atlas = null;
			byte[] png = null;
			try {
				// As sharp as the picture allows, then smaller only if the PNG would be
				// over the upload limit.
				int scale = CapeAtlas.wantedScale(image, crop);
				while (true) {
					atlas = CapeAtlas.bakeKeep(image, crop, scale);
					png = encodePng(atlas);
					if (png.length <= PUBLISH_MAX_BYTES || scale <= 4) {
						break;
					}
					atlas.close();
					atlas = null;
					scale = Math.max(4, Math.min(scale - 4, (int) (scale * 0.8f)));
				}
			} catch (Exception exception) {
				if (atlas != null) {
					atlas.close();
				}
				failOn(gen, png == null ? "Can't convert cape" : "Can't save cape");
				return;
			} finally {
				image.close();
			}
			if (png.length > MAX_BYTES) {
				atlas.close();
				failOn(gen, "Cape too big to share");
				return;
			}
			install(gen, atlas, png, originalW, originalH, false, true, true);
		});
	}

	/** {@code crop} null: the GIF is a ready-made cape texture. */
	private static void bakeGif(int gen, byte[] gif, CapeCrop crop) {
		try {
			GifDecoder.GifImage source = CapeGif.open(gif);
			if (crop != null) {
				crop.clamp(source.getWidth(), source.getHeight());
			}
			CapeGif.Baked baked = CapeGif.bake(gif, crop, PUBLISH_MAX_BYTES, CustomCape::encodePng);
			install(gen, baked.atlas(), baked.png(), source.getWidth(), source.getHeight(), false, true, true);
		} catch (Exception exception) {
			Stray.LOGGER.warn("Custom cape: can't use this GIF", exception);
			failOn(gen, "Can't convert GIF");
		}
	}

	private static void pickFile(boolean create) {
		if (!ShopCape.allowed()) {
			fail("uuid not whitelisted");
			return;
		}
		if (picking) {
			return;
		}
		picking = true;
		Minecraft client = Minecraft.getInstance();
		try {
			client.mouseHandler.releaseMouse();
		} catch (Exception ignored) {
		}
		FilePicker.open("Select cape image", "PNG, JPEG or GIF", "png;jpg;jpeg;gif", picked -> {
			picking = false;
			restoreMouse();
			applyPicked(picked == null ? null : picked.toString(), create);
		}, error -> {
			picking = false;
			restoreMouse();
			if (create) {
				tell("The file picker didn't open (" + error + ").");
			} else {
				fail("Can't open file picker");
			}
		});
	}

	/** Files the cape creator accepts; it crops and scales them down, so photos are fine. */
	private static final long CREATE_MAX_BYTES = 40L * 1024 * 1024;
	/** Longest side handed to the creator: plenty for a 10x16 cape face. */
	private static final int CREATE_MAX_SIDE = 2048;

	private static void applyPicked(String selected, boolean create) {
		if (selected == null || selected.isBlank()) {
			return;
		}
		Path path = pickedPath(selected);
		if (path == null) {
			tell("Can't open that file.");
			return;
		}
		// GIFs always go through the creator: only its output can be worn and shared.
		if (!create && !path.toString().toLowerCase(java.util.Locale.ROOT).endsWith(".gif")) {
			loadPath(path, true);
			return;
		}
		Util.nonCriticalIoPool().execute(() -> {
			try {
				if (!Files.isRegularFile(path)) {
					tell("Couldn't find " + path.getFileName() + ".");
					return;
				}
				if (Files.size(path) > CREATE_MAX_BYTES) {
					tell("That image is over 40 MB.");
					return;
				}
				byte[] raw = Files.readAllBytes(path);
				if (CapeGif.isGif(raw)) {
					if (!openGif(generation, raw)) {
						tell("That GIF is too small (at least 16x16).");
					}
					return;
				}
				byte[] bytes = creatorPng(raw);
				if (bytes == null) {
					tell("Couldn't read " + path.getFileName() + ". Use a PNG, JPEG or GIF.");
					return;
				}
				NativeImage image = NativeImage.read(bytes);
				int width = image.getWidth();
				int height = image.getHeight();
				// A ready-made cape texture (only as the original PNG) is worn as is.
				boolean vanilla = bytes == raw && CapeAtlas.isVanillaLayout(width, height);
				image.close();
				if (width < 16 || height < 16) {
					tell("That image is too small (at least 16x16).");
					return;
				}
				Minecraft.getInstance().execute(() -> {
					if (vanilla) {
						loadPath(path, true);
						return;
					}
					Screen parent = Minecraft.getInstance().gui.screen();
					Minecraft.getInstance().gui.setScreen(new CapeCreatorScreen(parent, bytes, null));
				});
			} catch (Exception exception) {
				Stray.LOGGER.warn("Cape creator: could not read {}", path, exception);
				tell("Couldn't read " + path.getFileName() + ".");
			}
		});
	}

	/** Opens the creator on a GIF, or wears it as is when it's a ready-made cape texture. False when it's too small. */
	private static boolean openGif(int gen, byte[] gif) throws java.io.IOException {
		GifDecoder.GifImage image = CapeGif.open(gif);
		int width = image.getWidth();
		int height = image.getHeight();
		if (width < 16 || height < 16) {
			return false;
		}
		boolean vanilla = CapeAtlas.isVanillaLayout(width, height);
		byte[] still = scaledPng(CapeGif.firstFrame(image));
		Minecraft.getInstance().execute(() -> {
			if (gen != generation) {
				return;
			}
			if (vanilla) {
				int wearing = ++generation;
				status = Status.LOADING;
				error = "";
				Util.nonCriticalIoPool().execute(() -> bakeGif(wearing, gif, null));
				return;
			}
			Screen parent = Minecraft.getInstance().gui.screen();
			Minecraft.getInstance().gui.setScreen(new CapeCreatorScreen(parent, still, gif));
		});
		return true;
	}

	/** Dialogs on some desktops hand back a file:// URI instead of a path. */
	private static Path pickedPath(String selected) {
		try {
			String text = selected.trim();
			return text.startsWith("file:") ? Path.of(URI.create(text)) : Path.of(text);
		} catch (RuntimeException exception) {
			Stray.LOGGER.warn("Cape creator: bad path from the file dialog: {}", selected, exception);
			return null;
		}
	}

	/**
	 * PNG bytes the creator can open: small PNGs as they are, anything else (JPEG, big PNGs)
	 * decoded and scaled so the longest side is at most {@link #CREATE_MAX_SIDE}. Null when the
	 * file isn't an image Java can read.
	 */
	private static byte[] creatorPng(byte[] bytes) throws java.io.IOException {
		boolean png = bytes.length >= 8 && (bytes[0] & 0xFF) == 0x89 && bytes[1] == 0x50 && bytes[2] == 0x4E && bytes[3] == 0x47;
		if (png && bytes.length <= MAX_BYTES) {
			try {
				NativeImage image = NativeImage.read(bytes);
				boolean fits = image.getWidth() <= CREATE_MAX_SIDE && image.getHeight() <= CREATE_MAX_SIDE;
				image.close();
				if (fits) {
					return bytes;
				}
			} catch (Exception ignored) {
				// fall through to ImageIO
			}
		}
		java.awt.image.BufferedImage source = javax.imageio.ImageIO.read(new java.io.ByteArrayInputStream(bytes));
		if (source == null) {
			return null;
		}
		return scaledPng(source);
	}

	private static byte[] scaledPng(java.awt.image.BufferedImage source) throws java.io.IOException {
		int w = source.getWidth();
		int h = source.getHeight();
		double scale = Math.min(1.0, (double) CREATE_MAX_SIDE / Math.max(w, h));
		int tw = Math.max(1, (int) Math.round(w * scale));
		int th = Math.max(1, (int) Math.round(h * scale));
		java.awt.image.BufferedImage out = new java.awt.image.BufferedImage(tw, th, java.awt.image.BufferedImage.TYPE_INT_ARGB);
		java.awt.Graphics2D g = out.createGraphics();
		try {
			g.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION, java.awt.RenderingHints.VALUE_INTERPOLATION_BICUBIC);
			g.setRenderingHint(java.awt.RenderingHints.KEY_RENDERING, java.awt.RenderingHints.VALUE_RENDER_QUALITY);
			g.drawImage(source, 0, 0, tw, th, null);
		} finally {
			g.dispose();
		}
		java.io.ByteArrayOutputStream png2 = new java.io.ByteArrayOutputStream();
		javax.imageio.ImageIO.write(out, "png", png2);
		return png2.toByteArray();
	}

	/** Creator problems go to chat: they must not replace the cape you are wearing with an error. */
	private static void tell(String message) {
		Minecraft client = Minecraft.getInstance();
		client.execute(() -> {
			if (client.player != null) {
				client.player.sendSystemMessage(Chat.line("Cape creator: " + message));
			}
		});
	}

	private static void restoreMouse() {
		Minecraft client = Minecraft.getInstance();
		if (client.gui.screen() == null) {
			try {
				client.mouseHandler.grabMouse();
			} catch (Exception ignored) {
			}
		}
	}

	public static void clear() {
		generation++;
		StrayConfig config = StrayConfig.get();
		config.capeUrl = "";
		config.capePath = "";
		drop();
		status = Status.EMPTY;
		error = "";
		lastPng = new byte[0];
		ShopCape.unpublish();
	}

	private static void loadUrl(String url, boolean save, boolean cropIfNeeded) {
		String trimmed = url == null ? "" : url.trim();
		StrayConfig config = StrayConfig.get();
		if (!cropIfNeeded) {
			config.capeUrl = trimmed;
			config.capePath = "";
			if (save) {
				config.save();
			}
		}
		if (trimmed.isEmpty()) {
			drop();
			status = Status.EMPTY;
			error = "";
			return;
		}
		int gen = ++generation;
		if (!cropIfNeeded) {
			status = Status.LOADING;
			error = "";
		}
		Util.nonCriticalIoPool().execute(() -> {
			try {
				URI uri = URI.create(trimmed);
				String scheme = uri.getScheme();
				if (scheme == null || !(scheme.equalsIgnoreCase("http") || scheme.equalsIgnoreCase("https"))) {
					failOn(gen, "Need http(s) URL");
					return;
				}
				HttpRequest request = HttpRequest.newBuilder(uri)
					.timeout(Duration.ofSeconds(10))
					.header("User-Agent", "Stray/1.1")
					.GET()
					.build();
				HttpResponse<InputStream> response = HTTP.send(request, HttpResponse.BodyHandlers.ofInputStream());
				if (response.statusCode() < 200 || response.statusCode() >= 300) {
					failOn(gen, "HTTP " + response.statusCode());
					return;
				}
				byte[] body;
				try (InputStream in = response.body()) {
					body = in == null ? new byte[0] : in.readAllBytes();
				}
				if (CapeGif.isGif(body)) {
					if (body.length > CREATE_MAX_BYTES || !openGif(gen, body)) {
						failOn(gen, "Bad size");
					}
					return;
				}
				if (cropIfNeeded && openCreatorIfNeeded(gen, body)) {
					return;
				}
				if (cropIfNeeded) {
					config.capeUrl = trimmed;
					config.capePath = "";
					if (save) {
						config.save();
					}
				}
				register(gen, body, save);
			} catch (IllegalArgumentException exception) {
				failOn(gen, "Invalid URL");
			} catch (Exception exception) {
				failOn(gen, "Download failed");
			}
		});
	}

	private static void loadPath(Path path, boolean save) {
		StrayConfig config = StrayConfig.get();
		config.capePath = path.toAbsolutePath().toString();
		config.capeUrl = "";
		if (save) {
			config.save();
		}
		int gen = ++generation;
		status = Status.LOADING;
		error = "";
		Util.nonCriticalIoPool().execute(() -> {
			try {
				if (!Files.isRegularFile(path)) {
					failOn(gen, "Missing file");
					return;
				}
				if (Files.size(path) > MAX_BYTES) {
					failOn(gen, "Too large");
					return;
				}
				register(gen, Files.readAllBytes(path), save);
			} catch (Exception exception) {
				failOn(gen, "Can't read file");
			}
		});
	}

	private static void register(int gen, byte[] bytes, boolean publish) {
		if (bytes.length < 8 || bytes.length > MAX_BYTES) {
			failOn(gen, "Bad size");
			return;
		}
		if ((bytes[0] & 0xFF) != 0x89 || bytes[1] != 0x50 || bytes[2] != 0x4E || bytes[3] != 0x47) {
			failOn(gen, "Not a PNG");
			return;
		}
		NativeImage image;
		try {
			image = NativeImage.read(bytes);
		} catch (Exception exception) {
			failOn(gen, "Bad PNG");
			return;
		}
		if (image.getWidth() < 16 || image.getHeight() < 16 || image.getWidth() > MAX_SRC || image.getHeight() > MAX_SRC) {
			image.close();
			failOn(gen, "Bad dimensions");
			return;
		}
		int originalW = image.getWidth();
		int originalH = image.getHeight();
		boolean needsFit = !CapeAtlas.isVanillaLayout(originalW, originalH);
		NativeImage atlas;
		try {
			atlas = CapeAtlas.toAtlas(image);
		} catch (Exception exception) {
			failOn(gen, "Can't convert cape");
			return;
		}
		install(gen, atlas, bytes, originalW, originalH, needsFit, false, publish);
	}

	private static boolean openCreatorIfNeeded(int gen, byte[] bytes) {
		if (bytes.length < 8 || bytes.length > MAX_BYTES) {
			return false;
		}
		NativeImage image;
		try {
			image = NativeImage.read(bytes);
		} catch (Exception exception) {
			return false;
		}
		int width = image.getWidth();
		int height = image.getHeight();
		boolean vanilla = CapeAtlas.isVanillaLayout(width, height);
		image.close();
		if (vanilla || width < 16 || height < 16 || width > MAX_SRC || height > MAX_SRC) {
			return false;
		}
		Minecraft.getInstance().execute(() -> {
			if (gen != generation) {
				return;
			}
			Screen parent = Minecraft.getInstance().gui.screen();
			Minecraft.getInstance().gui.setScreen(new CapeCreatorScreen(parent, bytes, null));
		});
		return true;
	}

	private static void install(
		int gen,
		NativeImage atlas,
		byte[] png,
		int originalW,
		int originalH,
		boolean fittedImage,
		boolean croppedImage,
		boolean publish
	) {
		GifDecoder.GifImage gif = CapeGif.animation(png);
		Minecraft.getInstance().execute(() -> {
			if (gen != generation) {
				atlas.close();
				return;
			}
			try {
				if (croppedImage) {
					Path stored = FabricLoader.getInstance().getConfigDir().resolve("stray-cape.png");
					Files.write(stored, png);
					StrayConfig config = StrayConfig.get();
					config.capePath = stored.toAbsolutePath().toString();
					config.capeUrl = "";
					config.save();
				}
				DynamicTexture texture = new DynamicTexture(() -> "stray-cape", atlas);
				stop();
				Minecraft.getInstance().getTextureManager().register(TEXTURE_ID, texture);
				animation = CapeAnimation.of(gif, texture);
				asset = new ClientAsset.ResourceTexture(TEXTURE_ID, TEXTURE_ID);
				texW = atlas.getWidth();
				texH = atlas.getHeight();
				srcW = originalW;
				srcH = originalH;
				fitted = fittedImage;
				cropped = croppedImage;
				lastPng = png;
				status = Status.READY;
				error = "";
				if (publish) {
					ShopCape.publish(png);
				}
			} catch (Exception exception) {
				atlas.close();
				fail("Register failed");
			}
		});
	}

	private static byte[] encodePng(NativeImage image) throws java.io.IOException {
		Path tmp = Files.createTempFile("stray-cape", ".png");
		try {
			image.writeToFile(tmp);
			return Files.readAllBytes(tmp);
		} finally {
			Files.deleteIfExists(tmp);
		}
	}

	private static void failOn(int gen, String message) {
		Minecraft.getInstance().execute(() -> {
			if (gen == generation) {
				fail(message);
			}
		});
	}

	private static void fail(String message) {
		drop();
		status = Status.ERROR;
		error = message;
	}

	private static void stop() {
		CapeAnimation playing = animation;
		animation = null;
		if (playing != null) {
			playing.close();
		}
	}

	private static void drop() {
		stop();
		asset = null;
		texW = 0;
		texH = 0;
		srcW = 0;
		srcH = 0;
		fitted = false;
		cropped = false;
	}
}
