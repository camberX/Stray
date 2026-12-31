package dev.stray.client.account;

import com.google.gson.JsonObject;
import net.lenni0451.commons.httpclient.HttpClient;
import net.raphimc.minecraftauth.MinecraftAuth;
import net.raphimc.minecraftauth.java.JavaAuthManager;
import net.raphimc.minecraftauth.java.model.MinecraftProfile;
import net.raphimc.minecraftauth.java.model.MinecraftToken;
import net.raphimc.minecraftauth.java.request.MinecraftProfileRequest;
import net.raphimc.minecraftauth.msa.data.MsaConstants;
import net.raphimc.minecraftauth.msa.data.MsaEnvironment;
import net.raphimc.minecraftauth.msa.model.MsaApplicationConfig;
import net.raphimc.minecraftauth.msa.model.MsaDeviceCode;
import net.raphimc.minecraftauth.msa.model.MsaToken;
import net.raphimc.minecraftauth.msa.service.impl.DeviceCodeMsaAuthService;

import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.function.Consumer;
import java.util.stream.Stream;

/**
 * Microsoft device-code and token refresh, using MinecraftAuth the same way
 * LiquidBounce does — without copying their Kotlin.
 */
final class MicrosoftAuth {
	private static final HttpClient HTTP = MinecraftAuth.createHttpClient("Stray");

	private MicrosoftAuth() {
	}

	static Session loginDeviceCode(Consumer<MsaDeviceCode> onCode) throws Exception {
		return fromManager(JavaAuthManager.create(HTTP).login(
			(http, config, callback) -> new DeviceCodeMsaAuthService(http, config, callback, 300_000),
			onCode
		));
	}

	static Session loginRefreshToken(String refreshToken) throws Exception {
		return refresh(JavaAuthManager.create(HTTP), refreshToken);
	}

	static Session loginRefreshToken(String refreshToken, String clientId, MsaEnvironment environment, String scope) throws Exception {
		MsaApplicationConfig config = new MsaApplicationConfig(clientId, scope).withEnvironment(environment);
		return refresh(JavaAuthManager.create(HTTP).msaApplicationConfig(config), refreshToken);
	}

	private static Session refresh(JavaAuthManager.Builder builder, String refreshToken) throws Exception {
		return fromManager(withRetry(() -> builder.login(refreshToken)));
	}

	static Session loginMsa(PrismAccounts.Candidate candidate) throws Exception {
		String id = candidate.clientId().isBlank() ? MsaConstants.JAVA_TITLE_ID : candidate.clientId();
		boolean title = titleClient(id);
		MsaApplicationConfig config = new MsaApplicationConfig(id, title ? MsaConstants.SCOPE_TITLE_AUTH : MsaConstants.SCOPE_OFFLINE_ACCESS)
			.withEnvironment(title ? MsaEnvironment.LIVE : MsaEnvironment.MICROSOFT_ONLINE_CONSUMERS);
		long expires = candidate.msaExpireMs();
		MsaToken token = new MsaToken(expires <= 0 ? Long.MAX_VALUE : expires, candidate.msaAccess(), candidate.refreshToken());
		return fromManager(withRetry(() -> JavaAuthManager.create(HTTP).msaApplicationConfig(config).login(token)));
	}

	static boolean titleClient(String clientId) {
		return !clientId.contains("-");
	}

	static boolean wrongClientId(Throwable exception) {
		return mentions(exception, "different client id");
	}

	/** Whether the message of the exception or of one of its causes contains one of the texts. */
	private static boolean mentions(Throwable exception, String... texts) {
		for (Throwable cause = exception; cause != null; cause = cause.getCause()) {
			String message = cause.getMessage();
			if (message != null && Stream.of(texts).anyMatch(message.toLowerCase(Locale.ROOT)::contains)) {
				return true;
			}
		}
		return false;
	}

	static Session fromAccessToken(String accessToken) throws Exception {
		MinecraftToken token = new MinecraftToken(Long.MAX_VALUE, "Bearer", accessToken);
		MinecraftProfile profile = withRetry(() -> HTTP.executeAndHandle(new MinecraftProfileRequest(token)));
		return new Session(profile.getName(), profile.getId(), accessToken, null);
	}

	private static <T> T withRetry(Callable<T> call) throws Exception {
		for (int attempt = 0; ; attempt++) {
			try {
				return call.call();
			} catch (Exception exception) {
				if (!mentions(exception, "429", "rate", "too many") || attempt == 3 || wrongClientId(exception)) {
					throw exception;
				}
				Thread.sleep(2_500L * (attempt + 1));
			}
		}
	}

	static Session restore(JsonObject stored) throws Exception {
		return fromManager(JavaAuthManager.fromJson(HTTP, stored));
	}

	private static Session fromManager(JavaAuthManager manager) throws Exception {
		MinecraftToken token = withRetry(() -> manager.getMinecraftToken().getUpToDate());
		MinecraftProfile profile = withRetry(() -> manager.getMinecraftProfile().getUpToDate());
		return new Session(profile.getName(), profile.getId(), token.getToken(), JavaAuthManager.toJson(manager));
	}

	record Session(String name, UUID uuid, String accessToken, JsonObject authManager) {
	}
}
