/*
 * Based on NoammAddons Loader by Noamm9 (BSD-3-Clause, see LICENSE-NoammAddons-Loader).
 */
package dev.stray.loader;

import java.io.IOException;
import java.io.OutputStream;
import java.io.StringReader;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.HexFormat;
import java.util.Map;
import java.util.Properties;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.zip.ZipFile;

import net.fabricmc.loader.impl.lib.gson.JsonReader;

/**
 * The downloaded Stray jar in config/stray/loader. On each launch it asks GitHub for the newest
 * release and downloads its jar only when it changed; if GitHub can't be reached the jar from
 * last time is used.
 */
final class ReleaseCache {
	private static final String RELEASES_URL = "https://api.github.com/repos/camberX/Stray/releases?per_page=20";
	/** Dev builds: what CI publishes on every push (info, then the jar), as the in-game updater used. */
	private static final String DEV_INFO_URL = "https://stray.gay/api/mod/dev?mc=";
	private static final String DEV_JAR_URL = "https://stray.gay/download/dev?mc=";
	private static final int DOWNLOAD_TIMEOUT = 90;

	private final Path dir;
	private final String minecraft;
	private final boolean legit;
	private final boolean dev;
	private final Path jar;
	private final Path info;
	/** What the dev build URLs end with. */
	private final String devQuery;

	ReleaseCache(Path dir, String minecraft, boolean legit, boolean dev) {
		this.dir = dir;
		this.minecraft = minecraft;
		this.legit = legit;
		this.dev = dev;
		String name = (legit ? "Stray-Legit-" : "Stray-") + (dev ? "Dev-" : "") + minecraft + ".jar";
		this.jar = dir.resolve(name);
		this.devQuery = minecraft + (legit ? "&edition=legit" : "");
		this.info = dir.resolve("loader" + (legit ? "-legit" : "") + (dev ? "-dev" : "") + ".properties");
	}

	private static HttpRequest request(String url, int timeoutSeconds, String accept) {
		return HttpRequest.newBuilder(URI.create(url))
			.timeout(Duration.ofSeconds(timeoutSeconds))
			.header("User-Agent", StrayLoader.NAME)
			.header("Accept", accept)
			.build();
	}

	private static String sha256(Path file) throws IOException, NoSuchAlgorithmException {
		var digest = MessageDigest.getInstance("SHA-256");
		try (var in = new DigestInputStream(Files.newInputStream(file), digest)) {
			in.transferTo(OutputStream.nullOutputStream());
		}
		return HexFormat.of().formatHex(digest.digest());
	}

	Path resolve() {
		var client = HttpClient.newBuilder()
			.connectTimeout(Duration.ofSeconds(5))
			.followRedirects(HttpClient.Redirect.NORMAL)
			.build();
		try {
			update(client);
		} catch (Exception e) {
			StrayLoader.LOGGER.warn("Update check failed, using the downloaded Stray", e);
		} finally {
			client.close();
		}
		return Files.isRegularFile(jar) ? jar : null;
	}

	private void update(HttpClient client) throws IOException, InterruptedException, NoSuchAlgorithmException {
		if (dev) {
			updateDev(client);
			return;
		}
		var release = Release.newest(fetch(client, RELEASES_URL, "application/vnd.github+json"), minecraft, legit);
		if (release == null) {
			throw new IOException("No Stray" + (legit ? " Legit" : "") + " release has a jar for Minecraft " + minecraft);
		}
		var props = cachedInfo();
		if (props != null && release.sha256().equalsIgnoreCase(props.getProperty("sha256", ""))) {
			StrayLoader.LOGGER.info("%s is up to date (%s)".formatted(jar.getFileName(), release.tag()));
			return;
		}
		StrayLoader.LOGGER.info("Downloading %s (%s)".formatted(release.name(), release.tag()));
		long start = System.currentTimeMillis();
		download(client, release.url(), release.name(), tmp -> {
			var expected = release.sha256();
			var actual = sha256(tmp);
			if (!actual.equalsIgnoreCase(expected)) {
				throw new IOException("Checksum mismatch for " + release.name() + ": expected " + expected + ", got " + actual);
			}
		});
		writeInfo("tag", release.tag(), "sha256", release.sha256());
		StrayLoader.LOGGER.info("Finished downloading in %sms".formatted(System.currentTimeMillis() - start));
	}

	/**
	 * The newest Actions build: its commit comes from the dev info; the jar is downloaded only
	 * when that commit differs from the one downloaded last time.
	 */
	@SuppressWarnings("unchecked")
	private void updateDev(HttpClient client) throws IOException, InterruptedException, NoSuchAlgorithmException {
		var json = (Map<String, Object>) Release.read(new JsonReader(new StringReader(fetch(client, DEV_INFO_URL + devQuery, "application/json"))));
		String sha = json == null || json.get("sha") == null ? "" : json.get("sha").toString().trim();
		if (sha.isEmpty()) {
			throw new IOException("No Stray" + (legit ? " Legit" : "") + " dev build for Minecraft " + minecraft);
		}
		String label = sha.substring(0, Math.min(7, sha.length()));
		var props = cachedInfo();
		if (props != null && sha.equals(props.getProperty("sha"))) {
			StrayLoader.LOGGER.info("%s is up to date (dev build %s)".formatted(jar.getFileName(), label));
			return;
		}
		StrayLoader.LOGGER.info("Downloading the Stray dev build %s".formatted(label));
		long start = System.currentTimeMillis();
		download(client, DEV_JAR_URL + devQuery, "the dev build", tmp -> {
			// No checksum is published for dev builds: at least make sure it's a Fabric mod jar.
			try (var zip = new ZipFile(tmp.toFile())) {
				if (zip.getEntry("fabric.mod.json") == null) {
					throw new IOException("The downloaded dev build isn't a mod jar");
				}
			}
		});
		writeInfo("sha", sha);
		StrayLoader.LOGGER.info("Finished downloading in %sms".formatted(System.currentTimeMillis() - start));
	}

	private static String fetch(HttpClient client, String url, String accept) throws IOException, InterruptedException {
		var response = client.send(request(url, 10, accept), HttpResponse.BodyHandlers.ofString());
		if (response.statusCode() != 200) {
			throw new IOException("HTTP " + response.statusCode() + " from " + url);
		}
		return response.body();
	}

	/** What is known about the downloaded jar, null when there is none for this Minecraft version. */
	private Properties cachedInfo() {
		var props = readInfo();
		return props != null && Files.isRegularFile(jar) && minecraft.equals(props.getProperty("mc")) ? props : null;
	}

	private Properties readInfo() {
		if (!Files.isRegularFile(info)) {
			return null;
		}
		var props = new Properties();
		try (var reader = Files.newBufferedReader(info)) {
			props.load(reader);
			return props;
		} catch (IOException | RuntimeException e) {
			StrayLoader.LOGGER.warn("Could not read " + info, e);
			return null;
		}
	}

	private interface Check {
		/** Throws when the downloaded file isn't what it should be. */
		void run(Path file) throws IOException, NoSuchAlgorithmException;
	}

	/** Downloads a jar next to {@link #jar}, checks it and moves it there. */
	private void download(HttpClient client, String url, String name, Check check) throws IOException, InterruptedException, NoSuchAlgorithmException {
		Files.createDirectories(dir);
		var tmp = jar.resolveSibling(jar.getFileName() + ".tmp");
		try {
			var future = client.sendAsync(request(url, DOWNLOAD_TIMEOUT, "application/octet-stream"), HttpResponse.BodyHandlers.ofFile(tmp));
			HttpResponse<Path> response;
			try {
				response = future.get(DOWNLOAD_TIMEOUT, TimeUnit.SECONDS);
			} catch (ExecutionException | TimeoutException e) {
				future.cancel(true);
				throw new IOException("Failed to download " + name, e);
			}
			if (response.statusCode() != 200) {
				throw new IOException("HTTP " + response.statusCode() + " downloading " + name);
			}
			check.run(tmp);
			Files.move(tmp, jar, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
		} finally {
			Files.deleteIfExists(tmp);
		}
	}

	/** Remembers the downloaded jar: {@code entries} are pairs of a key and its value. */
	private void writeInfo(String... entries) throws IOException {
		var props = new Properties();
		for (int i = 0; i < entries.length; i += 2) {
			props.setProperty(entries[i], entries[i + 1]);
		}
		props.setProperty("mc", minecraft);
		var tmp = info.resolveSibling(info.getFileName() + ".tmp");
		try (var writer = Files.newBufferedWriter(tmp)) {
			props.store(writer, StrayLoader.NAME);
		}
		Files.move(tmp, info, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
	}
}
