package dev.stray.client.visual;

import com.mojang.blaze3d.platform.NativeImage;
import dev.stray.Stray;
import dev.stray.client.config.StrayConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.core.ClientAsset;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;
import net.minecraft.world.entity.player.PlayerModelType;
import net.minecraft.world.entity.player.PlayerSkin;
import dev.stray.client.util.FilePicker;

import java.nio.file.Files;
import java.nio.file.Path;

/**
 * A skin only you see: a PNG from disk replaces your own player's skin on this client (nothing
 * is uploaded), with the Steve (wide) or Alex (slim) arm model.
 */
public final class CustomSkin {
	private static final Identifier TEXTURE_ID = Stray.id("skin");
	private static final int MAX_BYTES = 4 * 1024 * 1024;

	private static volatile ClientAsset.Texture asset;
	private static volatile String status = "No skin";
	private static volatile boolean picking;
	private static final Patched PATCHED = new Patched();
	private static int generation;

	private CustomSkin() {
	}

	public static void init() {
		String path = StrayConfig.get().skinPath;
		if (path != null && !path.isBlank()) {
			try {
				load(Path.of(path), false);
			} catch (RuntimeException exception) {
				// A path this system can't use (a config copied from Windows to Linux): skip it.
				Stray.LOGGER.warn("Custom skin: can't use the saved path {}", path, exception);
				status = "Saved skin not found";
			}
		}
	}

	public static String status() {
		return picking ? "Selecting..." : status;
	}

	public static boolean active() {
		return StrayConfig.get().skinEnabled && asset != null;
	}

	/** The own player's skin with the custom texture and arm model swapped in. */
	public static PlayerSkin patch(PlayerSkin skin) {
		return skin == null || !active() ? skin : PATCHED.with(skin, asset, StrayConfig.get().skinSlim);
	}

	/** A skin with another texture and arm model, made again only when one of them changed (it is asked for every render). */
	static final class Patched {
		private PlayerSkin made;
		private PlayerSkin from;
		private ClientAsset.Texture texture;
		private boolean slim;

		PlayerSkin with(PlayerSkin skin, ClientAsset.Texture texture, boolean slim) {
			if (made == null || from != skin || this.texture != texture || this.slim != slim) {
				made = new PlayerSkin(texture, skin.cape(), skin.elytra(), slim ? PlayerModelType.SLIM : PlayerModelType.WIDE, skin.secure());
				from = skin;
				this.texture = texture;
				this.slim = slim;
			}
			return made;
		}
	}

	public static void clear() {
		StrayConfig config = StrayConfig.get();
		config.skinPath = "";
		config.save();
		generation++;
		asset = null;
		status = "No skin";
	}

	public static void pick() {
		if (picking) {
			return;
		}
		picking = true;
		try {
			Minecraft.getInstance().mouseHandler.releaseMouse();
		} catch (Exception ignored) {
		}
		FilePicker.open("Select skin", "PNG skin", "png", picked -> {
			picking = false;
			if (picked != null) {
				load(picked, true);
			}
		}, error -> {
			picking = false;
			status = error;
		});
	}

	private static void load(Path path, boolean save) {
		StrayConfig config = StrayConfig.get();
		config.skinPath = path.toAbsolutePath().toString();
		if (save) {
			config.skinEnabled = true;
			config.save();
		}
		int gen = ++generation;
		status = "Loading...";
		Util.nonCriticalIoPool().execute(() -> {
			NativeImage image = null;
			try {
				if (!Files.isRegularFile(path)) {
					fail(gen, "Missing file");
					return;
				}
				if (Files.size(path) > MAX_BYTES) {
					fail(gen, "Too large");
					return;
				}
				image = NativeImage.read(Files.readAllBytes(path));
				int w = image.getWidth();
				int h = image.getHeight();
				if (w < 64 || w % 64 != 0 || (h != w && h * 2 != w)) {
					image.close();
					fail(gen, "Needs a 64x64 (or 64x32) skin");
					return;
				}
				NativeImage ready = h == w ? image : legacy(image);
				Minecraft.getInstance().execute(() -> {
					if (gen != generation) {
						ready.close();
						return;
					}
					asset = Images.register(TEXTURE_ID, "stray-skin", ready);
					status = path.getFileName() + " (" + ready.getWidth() + "x" + ready.getHeight() + ")";
				});
			} catch (Exception e) {
				if (image != null) {
					image.close();
				}
				fail(gen, "Can't read file");
			}
		});
	}

	/** Old 64x32 skins: copy the right arm and leg over to the left, like Minecraft does. */
	static NativeImage legacy(NativeImage old) {
		int s = old.getWidth() / 64;
		NativeImage out = new NativeImage(old.getWidth(), old.getWidth(), true);
		out.copyFrom(old);
		old.close();
		copy(out, s, 4, 16, 16, 4);
		copy(out, s, 8, 16, 16, 4);
		copy(out, s, 0, 20, 24, 12);
		copy(out, s, 4, 20, 16, 12);
		copy(out, s, 8, 20, 8, 12);
		copy(out, s, 12, 20, 16, 12);
		copy(out, s, 44, 16, -8, 4);
		copy(out, s, 48, 16, -8, 4);
		copy(out, s, 40, 20, 0, 12);
		copy(out, s, 44, 20, -8, 12);
		copy(out, s, 48, 20, -16, 12);
		copy(out, s, 52, 20, -8, 12);
		return out;
	}

	private static void copy(NativeImage img, int s, int x, int y, int dx, int h) {
		img.copyRect(x * s, y * s, dx * s, 32 * s, 4 * s, h * s, true, false);
	}

	private static void fail(int gen, String why) {
		Minecraft.getInstance().execute(() -> {
			if (gen == generation) {
				status = why;
			}
		});
	}
}
