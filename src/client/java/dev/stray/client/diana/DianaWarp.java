package dev.stray.client.diana;

import dev.stray.client.StrayClient;
import dev.stray.client.config.StrayConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.Vec3;

/**
 * The hub warp closest to the burrow guess, ported from SBO's WaypointManager.getClosestWarp (SBO-Kotlin,
 * Apache-2.0; licence in licenses/sbo). A warp is only picked when it saves at least "Warp difference"
 * blocks over flying there, and (with "Don't warp if close") neither you nor the warp is within 60 blocks
 * of the guess. The warp key sends it; Auto warp (full edition) sends it as soon as the guess appears.
 */
public final class DianaWarp {
	/** Name, position, tie priority (lower wins) and the extra blocks it needs to be worth it. */
	public record Warp(String name, String label, Vec3 pos, int priority, int extraBlocks) {
	}

	public static final Warp HUB = new Warp("hub", "Hub", new Vec3(0.5, 77.0, -0.5), 0, 0);
	public static final Warp[] WARPS = {
		new Warp("castle", "Castle", new Vec3(-250.0, 130.0, 45.0), 1, 0),
		new Warp("wizard", "Wizard", new Vec3(44.5, 119.0, 93.5), 2, 0),
		new Warp("da", "Dark Auction", new Vec3(91.5, 75.0, 173.5), 3, 0),
		new Warp("stonks", "Stonks", new Vec3(-36.5, 70.0, -81.5), 4, 0),
		new Warp("taylor", "Taylor", new Vec3(29.5, 73.0, -41.5), 5, 0),
		new Warp("museum", "Museum", new Vec3(29.5, 72.0, 1.5), 6, 0),
		new Warp("crypt", "Crypt", new Vec3(-160.5, 62.0, -106.5), 7, 10),
	};
	private static final double CLOSE = 60.0;

	private static String warp;
	private static boolean keyHeld;
	private static long lastWarpAt;
	private static boolean autoPending;

	private DianaWarp() {
	}

	/** The warp for the current guess, or null. */
	public static String warpName() {
		return warp;
	}

	static void onNewGuess() {
		update();
		StrayConfig config = StrayConfig.get();
		if (warp != null && config.dianaWarpTitle) {
			Minecraft client = Minecraft.getInstance();
			client.gui.hud.setTimes(0, 25, 5);
			client.gui.hud.setTitle(Component.literal("§d" + labelOf(warp)));
			client.gui.hud.setSubtitle(Component.literal("§7Warp is closer to the burrow"));
		}
		autoPending = !dev.stray.Edition.LEGIT && config.dianaAutoWarp && warp != null;
	}

	static void tick(Minecraft client) {
		StrayConfig config = StrayConfig.get();
		if (client.player == null || !config.diana || !config.dianaGuess) {
			warp = null;
			keyHeld = false;
			return;
		}
		if (client.player.tickCount % 5 == 0) {
			update();
		}
		boolean held = StrayClient.menuKeyHeld(config.dianaWarpKey);
		if (held && !keyHeld) {
			if (warp != null) {
				send(client, warp);
			} else if (DianaGuess.guess() != null) {
				DianaGuess.tell("§7No warp is closer than flying to the guess.");
			}
		}
		keyHeld = held;
		if (autoPending) {
			autoPending = false;
			if (warp != null) {
				send(client, warp);
			}
		}
	}

	private static void send(Minecraft client, String name) {
		long now = System.currentTimeMillis();
		if (now - lastWarpAt < 500L || client.player == null || !DianaGuess.inHub()) {
			return;
		}
		lastWarpAt = now;
		client.player.connection.sendCommand("warp " + name);
		warp = null;
	}

	private static void update() {
		BlockPos guess = DianaGuess.guess();
		Minecraft client = Minecraft.getInstance();
		if (guess == null || client.player == null || !DianaGuess.inHub()) {
			warp = null;
			return;
		}
		warp = finalWarp(Vec3.atCenterOf(guess), client.player.position());
	}

	/** Following the warp chain: after warping, a warp may still be closer; up to 10 steps. */
	private static String finalWarp(Vec3 target, Vec3 from) {
		String last = null;
		Vec3 at = from;
		for (int i = 0; i < 10; i++) {
			Warp next = closest(target, at);
			if (next == null) {
				return last;
			}
			if (next.name().equals(last)) {
				return last;
			}
			last = next.name();
			at = next.pos();
		}
		return last;
	}

	private static Warp closest(Vec3 target, Vec3 player) {
		StrayConfig config = StrayConfig.get();
		Warp best = null;
		double bestDist = Double.MAX_VALUE;
		for (int i = -1; i < WARPS.length; i++) {
			Warp w = i < 0 ? HUB : WARPS[i];
			if (i >= 0 && !allowed(config, w.name())) {
				continue;
			}
			double d = target.distanceTo(w.pos());
			if (best == null || d < bestDist || d == bestDist && w.priority() < best.priority()) {
				best = w;
				bestDist = d;
			}
		}
		if (best == null) {
			return null;
		}
		double playerDist = target.distanceTo(player);
		boolean worthIt = playerDist > bestDist + config.dianaWarpDiff + best.extraBlocks();
		boolean far = !config.dianaWarpNotClose || playerDist > CLOSE && player.distanceTo(best.pos()) > CLOSE;
		return worthIt && far ? best : null;
	}

	public static boolean allowed(StrayConfig config, String name) {
		return config.dianaWarps.contains(name);
	}

	private static String labelOf(String name) {
		if (HUB.name().equals(name)) {
			return HUB.label();
		}
		for (Warp w : WARPS) {
			if (w.name().equals(name)) {
				return w.label();
			}
		}
		return name;
	}
}
