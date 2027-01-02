package dev.stray.client.debug;

import dev.stray.Stray;
import dev.stray.client.ui.HudEditorScreen;
import dev.stray.client.ui.StrayScreen;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import org.spongepowered.asm.mixin.MixinEnvironment;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

/**
 * Launch test, run by CI (and scripts/smoke-test.sh) before a build is published: started with
 * {@code -Dstray.smokeTest=true}, it waits for the game to finish loading, initializes every Stray
 * class (so a static initializer that crashes later, like one building an ItemStack too early,
 * fails here instead), opens the Stray menu and the HUD editor (which draws every HUD element
 * with sample data) for a few frames each, joins a test world for ten seconds (ticks, HUDs, world
 * rendering, the inventory screen), then writes {@code smoke-test-result.txt} in the run
 * folder and quits. A crash on the way leaves no "OK" result, so the test fails.
 */
public final class SmokeTest {
	private static final int SETTLE_TICKS = 40;
	private static final int SCREEN_TICKS = 40;
	private static final int WORLD_TICKS = 200;
	private static final int WORLD_TIMEOUT_TICKS = 20 * 120;

	private static int stage;
	private static int ticks;
	private static final List<String> failures = new ArrayList<>();

	private SmokeTest() {
	}

	public static boolean enabled() {
		return Boolean.getBoolean("stray.smokeTest");
	}

	public static void init() {
		if (!enabled()) {
			return;
		}
		Stray.LOGGER.info("[Smoke test] enabled");
		ClientTickEvents.END_CLIENT_TICK.register(SmokeTest::tick);
	}

	private static void tick(Minecraft client) {
		if (stage == 0) {
			// Loading done: no overlay (the resource reload screen) and some screen up.
			if (client.gui.overlay() != null || client.gui.screen() == null) {
				ticks = 0;
				return;
			}
			if (++ticks < SETTLE_TICKS) {
				return;
			}
			Stray.LOGGER.info("[Smoke test] game loaded, applying every mixin");
			try {
				// Loads every class a mixin targets, so a hook into a class that only loads in a
				// world (and would crash there) fails here instead.
				MixinEnvironment.getCurrentEnvironment().audit();
			} catch (Throwable e) {
				fail("mixin audit", e);
			}
			Stray.LOGGER.info("[Smoke test] initializing every Stray class");
			initializeClasses();
			client.gui.setScreen(new StrayScreen());
			next();
		} else if (stage == 1) {
			if (++ticks < SCREEN_TICKS) {
				return;
			}
			Stray.LOGGER.info("[Smoke test] Stray menu drawn, opening the HUD editor");
			client.gui.setScreen(new HudEditorScreen());
			next();
		} else if (stage == 2) {
			if (++ticks < SCREEN_TICKS) {
				return;
			}
			Stray.LOGGER.info("[Smoke test] HUD editor drawn, creating a test world");
			client.gui.setScreen(null);
			createWorld(client);
			next();
		} else if (stage == 3) {
			// Wait for the world, then let it run (ticks, HUDs, world rendering) for a while.
			if (client.level != null && client.player != null) {
				Stray.LOGGER.info("[Smoke test] in the test world");
				next();
			} else if (++ticks > WORLD_TIMEOUT_TICKS) {
				fail("joining the test world", new IllegalStateException("no world after " + ticks + " ticks"));
				finish(client);
			}
		} else if (stage == 4) {
			ticks++;
			if (ticks == WORLD_TICKS / 2) {
				client.gui.setScreen(new InventoryScreen(client.player));
			}
			if (ticks >= WORLD_TICKS) {
				client.gui.setScreen(null);
				finish(client);
			}
		}
	}

	private static void next() {
		stage++;
		ticks = 0;
	}

	private static void createWorld(Minecraft client) {
		String name = "stray-smoke-" + System.currentTimeMillis();
		LevelSettings settings = new LevelSettings(name,
			GameType.CREATIVE, LevelSettings.DifficultySettings.DEFAULT,
			true, WorldDataConfiguration.DEFAULT);
		client.createWorldOpenFlows().createFreshLevel(name, settings,
			WorldOptions.testWorldWithRandomSeed(),
			WorldPresets::createTestWorldDimensions, null);
	}

	/** Loads and initializes every class in the Stray jar except mixins (which can't be loaded directly). */
	private static void initializeClasses() {
		ClassLoader loader = SmokeTest.class.getClassLoader();
		int count = 0;
		for (Path root : FabricLoader.getInstance().getModContainer("stray").orElseThrow().getRootPaths()) {
			try (Stream<Path> files = Files.walk(root)) {
				for (Path file : (Iterable<Path>) files::iterator) {
					String rel = root.relativize(file).toString().replace('\\', '/');
					if (!rel.startsWith("dev/stray/") || !rel.endsWith(".class") || rel.contains("/mixin/")) {
						continue;
					}
					String name = rel.substring(0, rel.length() - ".class".length()).replace('/', '.');
					try {
						Class.forName(name, true, loader);
						count++;
					} catch (ExceptionInInitializerError e) {
						fail("static initializer of " + name + " threw", e.getCause() == null ? e : e.getCause());
					} catch (NoClassDefFoundError e) {
						// A class built against an optional mod that isn't installed: not a Stray bug.
						if (e.getMessage() != null && e.getMessage().replace('/', '.').startsWith("dev.stray")) {
							fail("could not load " + name, e);
						} else {
							Stray.LOGGER.info("[Smoke test] skipped {} (needs {})", name, e.getMessage());
						}
					} catch (Throwable e) {
						if (nativeMissing(e)) {
							// Windows / macOS native code (JNA) that only loads on that system.
							Stray.LOGGER.info("[Smoke test] skipped {} (native library for another system)", name);
						} else {
							fail("could not load " + name, e);
						}
					}
				}
			} catch (IOException e) {
				fail("could not list classes in " + root, e);
			}
		}
		Stray.LOGGER.info("[Smoke test] initialized {} classes", count);
	}

	private static boolean nativeMissing(Throwable error) {
		for (Throwable e = error; e != null; e = e.getCause()) {
			if (e instanceof UnsatisfiedLinkError) {
				return true;
			}
		}
		return false;
	}

	private static void fail(String what, Throwable error) {
		String message = String.valueOf(error).lines().findFirst().orElse("");
		failures.add(what + ": " + message);
		Stray.LOGGER.error("[Smoke test] FAIL " + what, error);
	}

	private static void finish(Minecraft client) {
		String result = failures.isEmpty() ? "OK\n" : "FAIL\n" + String.join("\n", failures) + "\n";
		try {
			Files.writeString(client.gameDirectory.toPath().resolve("smoke-test-result.txt"), result);
		} catch (IOException e) {
			Stray.LOGGER.error("[Smoke test] could not write the result", e);
		}
		Stray.LOGGER.info("[Smoke test] finished: {}", failures.isEmpty() ? "OK" : failures.size() + " failure(s)");
		client.stop();
		stage = 5;
	}
}
