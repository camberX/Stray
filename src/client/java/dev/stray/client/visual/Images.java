package dev.stray.client.visual;

import com.mojang.blaze3d.platform.NativeImage;
import dev.stray.Stray;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.core.ClientAsset;
import net.minecraft.resources.Identifier;

import java.net.URI;
import java.net.http.HttpRequest;
import java.time.Duration;
import java.util.UUID;

/** Loading pictures and putting them on the GPU, as the cape, skin and wing code needs it. */
final class Images {
	private Images() {
	}

	/** Whether the file starts like a PNG. */
	static boolean isPng(byte[] bytes) {
		return bytes.length >= 8 && (bytes[0] & 0xFF) == 0x89 && bytes[1] == 0x50 && bytes[2] == 0x4E && bytes[3] == 0x47;
	}

	/** Makes {@code image} the texture {@code id}; registering again frees the previous one. */
	static ClientAsset.Texture register(Identifier id, String label, NativeImage image) {
		return register(id, new DynamicTexture(() -> label, image));
	}

	/** One texture per id: registering again frees the one before. */
	static ClientAsset.Texture register(Identifier id, DynamicTexture texture) {
		Minecraft.getInstance().getTextureManager().register(id, texture);
		return new ClientAsset.ResourceTexture(id, id);
	}

	/** One texture id per player. */
	static Identifier playerTexture(String kind, UUID uuid) {
		return Stray.id(kind + "/" + uuid.toString().replace("-", ""));
	}

	/** A GET request until told otherwise. */
	static HttpRequest.Builder request(String url, int timeoutSeconds) {
		return HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(timeoutSeconds)).header("User-Agent", "Stray");
	}
}
