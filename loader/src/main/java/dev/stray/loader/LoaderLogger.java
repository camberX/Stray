/*
 * Based on NoammAddons Loader by Noamm9 (BSD-3-Clause, see LICENSE-NoammAddons-Loader).
 */
package dev.stray.loader;

import net.fabricmc.loader.impl.util.log.Log;
import net.fabricmc.loader.impl.util.log.LogCategory;

/** Fabric's own log: the game's logger isn't set up yet this early. */
final class LoaderLogger {
	private final String prefix;

	LoaderLogger(String name) {
		this.prefix = "[" + name + "] ";
	}

	void info(String message) {
		Log.info(LogCategory.GENERAL, prefix + message);
	}

	void warn(String message, Throwable exc) {
		Log.warn(LogCategory.GENERAL, prefix + message, exc);
	}

	void error(String message, Throwable exc) {
		Log.error(LogCategory.GENERAL, prefix + message, exc);
	}
}
