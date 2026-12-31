package dev.stray.client.mining.fx;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import dev.stray.Stray;
import net.fabricmc.loader.api.FabricLoader;

import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

/** What the mining effects counted and learned. Not settings, so in a file of its own. */
public final class FxStats {
	/** Procs by size: [1] = 1x up to [5] = 5x and more. */
	public int[] procCounts = new int[6];
	public long procCoins;
	public int gemBreaks;
	/** Gemstones Gemstone Spread broke, how many breaks spread, and the breaks since that is counted. */
	public int spreadGems, spreadProcs, spreadBreaks;
	/** Smallest pristine proc seen, 0 = unknown. */
	public int pristineBase;

	private static final Gson GSON = new GsonBuilder().create();
	private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("stray").resolve("mining-fx").resolve("stats.json");
	private static FxStats instance;

	public static FxStats get() {
		if (instance == null) {
			instance = load();
		}
		return instance;
	}

	private static FxStats load() {
		if (Files.exists(FILE)) {
			try (Reader reader = Files.newBufferedReader(FILE)) {
				FxStats stats = GSON.fromJson(reader, FxStats.class);
				if (stats != null) {
					stats.repair();
					return stats;
				}
			} catch (Exception e) {
				Stray.LOGGER.warn("Could not read {}, starting over", FILE, e);
				try {
					Files.copy(FILE, FILE.resolveSibling("stats.json.broken"), StandardCopyOption.REPLACE_EXISTING);
				} catch (Exception ignored) {
				}
			}
		}
		return new FxStats();
	}

	private void repair() {
		if (procCounts == null || procCounts.length != 6) {
			procCounts = new int[6];
		}
		pristineBase = Math.max(0, pristineBase);
	}

	public static void save() {
		if (instance == null) {
			return;
		}
		try {
			Files.createDirectories(FILE.getParent());
			Path next = FILE.resolveSibling("stats.json.tmp");
			Files.writeString(next, GSON.toJson(instance));
			Files.move(next, FILE, StandardCopyOption.REPLACE_EXISTING);
		} catch (Exception e) {
			Stray.LOGGER.warn("Could not save {}", FILE, e);
		}
	}
}
