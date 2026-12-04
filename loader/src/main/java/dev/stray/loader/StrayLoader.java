/*
 * Based on NoammAddons Loader by Noamm9 (BSD-3-Clause, see LICENSE-NoammAddons-Loader).
 */
package dev.stray.loader;

import net.fabricmc.loader.api.LanguageAdapter;
import net.fabricmc.loader.api.LanguageAdapterException;
import net.fabricmc.loader.api.ModContainer;
import net.fabricmc.loader.impl.FabricLoaderImpl;
import net.fabricmc.loader.impl.gui.FabricGuiEntry;

import java.io.IOException;
import java.io.InputStream;
import java.util.Properties;

/**
 * Downloads the newest Stray release for this Minecraft version and edition, then loads it as if
 * it were in the mods folder. Registered as a language adapter because that is the earliest point
 * Fabric runs mod code, before mixins and entrypoints.
 */
public final class StrayLoader implements LanguageAdapter {
	static final String NAME = "Stray-Loader";
	static final String MOD_ID = "stray";
	static final String STUB_KEY = "stray-loader:stub";
	static final LoaderLogger LOGGER = new LoaderLogger(NAME);

	public StrayLoader() {
		long start = System.currentTimeMillis();
		try {
			load();
		} catch (LoaderException e) {
			crash(e.getMessage(), e.getCause() != null ? e.getCause() : e);
		} catch (Throwable t) {
			crash("Failed to load Stray into Fabric Loader " + FabricLoaderImpl.VERSION, t);
		}
		LOGGER.info("finished in %sms".formatted(System.currentTimeMillis() - start));
	}

	private static void crash(String message, Throwable t) {
		LOGGER.error(message, t);
		var provider = FabricLoaderImpl.INSTANCE.tryGetGameProvider();
		if (provider == null || !provider.displayCrash(t, message)) {
			FabricGuiEntry.displayError(message, t, true);
		}
		System.exit(1);
	}

	private static void load() throws Exception {
		var fabric = FabricLoaderImpl.INSTANCE;
		if (fabric.isDevelopmentEnvironment()) {
			return;
		}
		var installed = fabric.getModContainer(MOD_ID);
		if (installed.isPresent() && !isStub(installed.get())) {
			throw new LoaderException("Stray is already in the mods folder. Remove the Stray jar: the loader downloads Stray itself.");
		}
		String minecraft = fabric.getModContainer("minecraft")
			.map(mod -> mod.getMetadata().getVersion().getFriendlyString())
			.orElseThrow(() -> new LoaderException("Minecraft isn't loaded"));
		var props = properties();
		boolean legit = "legit".equals(props.getProperty("edition", "full").trim());
		boolean dev = "dev".equals(props.getProperty("channel", "release").trim());
		var jar = new ReleaseCache(fabric.getConfigDir().resolve("stray").resolve("loader"), minecraft, legit, dev).resolve();
		if (jar == null) {
			throw new LoaderException("Couldn't download Stray" + (legit ? " Legit" : "") + (dev ? " (dev build)" : "") + " for Minecraft " + minecraft
				+ ". Check your internet connection, or whether a Stray " + (dev ? "dev build" : "release") + " for " + minecraft + " is out.");
		}
		new ModInjector(fabric).inject(jar);
	}

	/** The edition (full or legit), set when the loader is built. */
	private static Properties properties() {
		var props = new Properties();
		try (InputStream in = StrayLoader.class.getResourceAsStream("/stray-loader.properties")) {
			if (in != null) {
				props.load(in);
			}
		} catch (IOException e) {
			LOGGER.warn("Could not read stray-loader.properties", e);
		}
		return props;
	}

	static boolean isStub(ModContainer mod) {
		return mod.getMetadata().containsCustomValue(STUB_KEY);
	}

	@Override
	public <T> T create(ModContainer mod, String value, Class<T> type) throws LanguageAdapterException {
		throw new LanguageAdapterException(NAME + " is not a real language adapter");
	}

	static final class LoaderException extends Exception {
		LoaderException(String message) {
			super(message);
		}

		LoaderException(String message, Throwable cause) {
			super(message, cause);
		}
	}
}
