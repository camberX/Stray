package dev.stray.client.media;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.TimeUnit;

final class MediaProcesses {
	private MediaProcesses() {
	}

	/** What a program prints, null when it fails or takes too long. */
	static String run(int timeoutMs, String... command) {
		try {
			Process process = new ProcessBuilder(command)
				.redirectError(ProcessBuilder.Redirect.DISCARD)
				.start();
			String out;
			try (InputStream stream = process.getInputStream()) {
				out = new String(stream.readAllBytes(), StandardCharsets.UTF_8);
			}
			if (!process.waitFor(timeoutMs, TimeUnit.MILLISECONDS)) {
				process.destroyForcibly();
				return null;
			}
			return process.exitValue() == 0 ? out : null;
		} catch (Exception exception) {
			return null;
		}
	}
}
