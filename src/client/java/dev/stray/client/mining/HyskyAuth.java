package dev.stray.client.mining;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.stray.Stray;
import dev.stray.client.mixin.MinecraftAccessor;
import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Util;
import net.minecraft.world.entity.player.ProfileKeyPair;
import net.minecraft.world.entity.player.ProfilePublicKey;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.ByteBuffer;
import java.security.PrivateKey;
import java.security.Signature;
import java.time.Duration;
import java.util.Base64;
import java.util.UUID;

/**
 * Minecraft-key handshake used by ws.hysky.de so Crystal Hollows shares can be
 * received. Never publishes waypoints.
 */
final class HyskyAuth {
	private static final String AUTH_URL = "https://hysky.de/api/aaron/authenticate";
	private static final HttpClient HTTP = HttpClient.newBuilder()
		.connectTimeout(Duration.ofSeconds(10))
		.followRedirects(HttpClient.Redirect.NORMAL)
		.build();

	private static volatile String token;
	private static volatile long expiresAt;
	private static volatile boolean refreshing;

	private HyskyAuth() {
	}

	static String token() {
		return token;
	}

	static boolean ready() {
		return token != null && !token.isBlank() && System.currentTimeMillis() < expiresAt - 60_000L;
	}

	/** When the last attempt started; a failed attempt waits a minute before the next. */
	private static long lastAttempt;

	static void refreshIfNeeded() {
		long now = System.currentTimeMillis();
		if (ready() || refreshing || now - lastAttempt < 60_000L) {
			return;
		}
		refreshing = true;
		lastAttempt = now;
		Minecraft client = Minecraft.getInstance();
		// Async: when the key pair is already cached the future is complete, and a plain
		// thenAccept would run the request below on the game thread (up to a 20 s freeze).
		((MinecraftAccessor) client).stray$profileKeys().prepareKeyPair().thenAcceptAsync(optional -> {
			try {
				if (optional.isEmpty() || optional.get().publicKey().data().hasExpired()) {
					return;
				}
				ProfileKeyPair pair = optional.get();
				ProfilePublicKey.Data key = pair.publicKey().data();
				JsonObject signedData = sign(pair.privateKey());
				if (signedData == null) {
					return;
				}
				JsonObject keyPair = new JsonObject();
				keyPair.addProperty("uuid", client.getUser().getProfileId().toString());
				keyPair.addProperty("publicKey", Base64.getMimeEncoder().encodeToString(key.key().getEncoded()));
				keyPair.addProperty("publicKeySignature", Base64.getEncoder().encodeToString(key.keySignature()));
				keyPair.addProperty("expiresAt", key.expiresAt().toEpochMilli());
				JsonObject body = new JsonObject();
				body.add("keyPair", keyPair);
				body.add("signedData", signedData);
				body.addProperty("mod", "skyblocker");
				body.addProperty("minecraftVersion", SharedConstants.getCurrentVersion().name());
				body.addProperty("modVersion", "6.10.2");
				HttpRequest request = HttpRequest.newBuilder(URI.create(AUTH_URL))
					.timeout(Duration.ofSeconds(20))
					.header("Content-Type", "application/json")
					.header("Accept", "application/json")
					.header("User-Agent", userAgent())
					.POST(HttpRequest.BodyPublishers.ofString(body.toString()))
					.build();
				HttpResponse<String> response = HTTP.send(request, HttpResponse.BodyHandlers.ofString());
				if (response.statusCode() / 100 != 2) {
					Stray.LOGGER.warn("Crystal Hollows auth failed HTTP {}", response.statusCode());
					return;
				}
				JsonObject json = JsonParser.parseString(response.body()).getAsJsonObject();
				token = json.get("token").getAsString();
				expiresAt = json.get("expiresAt").getAsLong();
			} catch (Exception e) {
				Stray.LOGGER.warn("Crystal Hollows auth failed", e);
			} finally {
				refreshing = false;
			}
		}, Util.nonCriticalIoPool()).exceptionally(error -> {
			refreshing = false;
			Stray.LOGGER.warn("Crystal Hollows auth failed", error);
			return null;
		});
	}

	static String userAgent() {
		return "Skyblocker/6.10.2 (" + SharedConstants.getCurrentVersion().name() + ")";
	}

	private static JsonObject sign(PrivateKey privateKey) {
		try {
			Signature signature = Signature.getInstance("SHA256withRSA");
			UUID uuid = UUID.randomUUID();
			ByteBuffer buf = ByteBuffer.allocate(16)
				.putLong(uuid.getMostSignificantBits())
				.putLong(uuid.getLeastSignificantBits());
			signature.initSign(privateKey);
			signature.update(buf.array());
			JsonObject signed = new JsonObject();
			signed.addProperty("original", Base64.getEncoder().encodeToString(buf.array()));
			signed.addProperty("signed", Base64.getEncoder().encodeToString(signature.sign()));
			return signed;
		} catch (Exception e) {
			Stray.LOGGER.warn("Crystal Hollows key sign failed", e);
			return null;
		}
	}
}
